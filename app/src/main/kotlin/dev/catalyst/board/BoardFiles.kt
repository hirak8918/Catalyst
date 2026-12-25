package dev.catalyst.board

import android.content.Context
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal object BoardFiles {
    private const val MANIFEST = "catalyst/board-v1.bin"
    private const val MAX_IDEAS = 10_000
    private const val MAX_LINKS = 100_000
    private const val MAX_TEXT_BYTES = 16 * 1024 * 1024
    private const val MAX_ATTACHMENT = 20L * 1024 * 1024
    private const val MAX_MEDIA = 1024L * 1024 * 1024

    suspend fun export(context: Context, board: Board, uri: Uri) = withContext(Dispatchers.IO) {
        output(context, uri).use { exportBoard(context, board, it) }
    }

    private fun output(context: Context, uri: Uri) =
        checkNotNull(context.contentResolver.openOutputStream(uri, "wt")).buffered()

    suspend fun backup(context: Context, board: Board, uri: Uri) = withContext(Dispatchers.IO) {
        board.validate()
        // Reject oversized text before opening (and truncating) the destination.
        var textBytes = 0L
        for (note in board.ideas) {
            for (value in listOfNotNull(note.title, note.body, note.cluster)) {
                textBytes += value.encodeToByteArray(throwOnInvalidSequence = true).size
            }
            require(textBytes <= MAX_TEXT_BYTES)
        }
        val files = board.media(context)
        var total = 0L
        for ((_, file) in files) {
            require(file.length() in 1..MAX_ATTACHMENT)
            total += file.length()
            require(total <= MAX_MEDIA)
            validateAttachment(file)
        }
        ZipOutputStream(output(context, uri)).use { zip ->
            zip.putNextEntry(ZipEntry(MANIFEST))
            DataOutputStream(zip.buffered()).apply {
                writeBoard(board)
                flush()
            }
            for ((path, file) in files) {
                zip.putNextEntry(ZipEntry(path))
                file.inputStream().use { check(it.copyTo(zip) == file.length()) }
            }
        }
    }

    // Only the expected sequential entries are accepted. No ZIP path or original
    // filename ever becomes a destination, even when restoring our own backup.
    suspend fun restore(context: Context, uri: Uri): Board = withContext(Dispatchers.IO) {
        val created = mutableListOf<File>()
        try {
            ZipInputStream(checkNotNull(context.contentResolver.openInputStream(uri)).buffered()).use { zip ->
                require(zip.nextEntry?.name == MANIFEST)
                val board = DataInputStream(zip.buffered()).readBoard(context)
                board.validate()
                var total = 0L
                val buffer = ByteArray(32 * 1024)
                for ((path, file) in board.media(context)) {
                    require(zip.nextEntry?.name == path)
                    check(file.createNewFile())
                    created.add(file)
                    var size = 0L
                    file.outputStream().use { out ->
                        while (true) {
                            val n = zip.read(buffer)
                            if (n == -1) break
                            size += n
                            total += n
                            require(size <= MAX_ATTACHMENT && total <= MAX_MEDIA)
                            out.write(buffer, 0, n)
                        }
                    }
                    validateAttachment(file)
                }
                require(zip.nextEntry == null)
                board
            }
        } catch (failure: Throwable) {
            created.forEach { it.delete() }
            throw failure
        }
    }

    private fun Board.media(context: Context): List<Pair<String, File>> = buildList {
        val directory = File(context.filesDir, "media")
        for (idea in ideas) {
            fun attach(name: String, extension: String) {
                require(name == File(name).name && name.endsWith(extension))
                add("media/" + idea.id + extension to File(directory, name))
            }
            idea.photo?.let { attach(it, ".jpg") }
            idea.voice?.let { attach(it, ".m4a") }
        }
    }

    private fun validateAttachment(file: File) {
        if (file.extension == "jpg") {
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, options)
            require(options.outMimeType == "image/jpeg" && options.outWidth in 1..2048 && options.outHeight in 1..2048)
        } else {
            val metadata = MediaMetadataRetriever()
            try {
                metadata.setDataSource(file.path)
                require(metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes")
                val duration = metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                // Leave room for the final AAC frame after the 30 minute recorder cutoff.
                require(duration != null && duration in 1..1_801_000L)
            } finally {
                metadata.release()
            }
        }
    }

    private fun Board.validate() {
        require(ideas.size <= MAX_IDEAS && links.size <= MAX_LINKS)
        require(abs(camera.x) <= 1e8f && abs(camera.y) <= 1e8f && camera.zoom in 1e-9f..4f)
        val ids = mutableSetOf<Long>()
        for (note in ideas) {
            require(note.id in 1 until Long.MAX_VALUE && ids.add(note.id))
            require(note.hasContent && note.title.length <= MAX_TITLE && note.body.length <= MAX_BODY)
            require(note.color in paperColors.indices && abs(note.rotation) <= 360f)
            require(abs(note.x) <= 1e8f && abs(note.y) <= 1e8f)
            require(note.cluster == null || (note.cluster.isNotBlank() && note.cluster.length <= MAX_CLUSTER))
        }
        require(links.all { it.a in ids && it.b in ids })
    }

    // Binary v1 uses big-endian scalars and length-prefixed UTF-8. DataOutput.writeUTF
    // rejects strings larger than 65535 encoded bytes.
    private fun DataOutputStream.writeBoard(board: Board) {
        fun text(value: String) {
            val bytes = value.encodeToByteArray()
            writeInt(bytes.size)
            write(bytes)
        }
        writeFloat(board.camera.x)
        writeFloat(board.camera.y)
        writeFloat(board.camera.zoom)
        writeInt(board.ideas.size)
        for (note in board.ideas) {
            writeLong(note.id)
            text(note.title)
            text(note.body)
            writeInt(note.color)
            writeFloat(note.x)
            writeFloat(note.y)
            writeFloat(note.rotation)
            writeLong(note.createdAt)
            writeLong(note.updatedAt)
            writeBoolean(note.photo != null)
            writeBoolean(note.voice != null)
            text(note.cluster.orEmpty())
        }
        writeInt(board.links.size)
        for (link in board.links) {
            writeLong(link.a)
            writeLong(link.b)
        }
    }

    private fun DataInputStream.readBoard(context: Context): Board {
        var remaining = MAX_TEXT_BYTES
        fun text(limit: Int): String {
            val length = readInt()
            require(length in 0..minOf(limit * 3, remaining))
            remaining -= length
            val bytes = ByteArray(length)
            readFully(bytes)
            return bytes.decodeToString(throwOnInvalidSequence = true).also { require(it.length <= limit) }
        }
        fun mediaName(extension: String) = if (readBoolean()) newMediaFile(context, extension).name else null
        val camera = Camera(readFloat(), readFloat(), readFloat())
        val count = readInt()
        require(count in 0..MAX_IDEAS)
        val notes = List(count) {
            Idea(
                readLong(), text(MAX_TITLE), text(MAX_BODY), readInt(), readFloat(), readFloat(),
                readFloat(), readLong(), readLong(), photo = mediaName("jpg"), voice = mediaName("m4a"),
                cluster = text(MAX_CLUSTER).ifEmpty { null },
            )
        }
        val linkCount = readInt()
        require(linkCount in 0..MAX_LINKS)
        val links = mutableSetOf<Link>()
        repeat(linkCount) { require(links.add(Link(readLong(), readLong()))) }
        require(read() == -1)
        return Board(notes, links, camera)
    }
}
