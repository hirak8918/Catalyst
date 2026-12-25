package dev.catalyst.board

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.media.MediaCodec
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import androidx.core.graphics.createBitmap
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.nio.ByteBuffer
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BoardFilesTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val archive = File.createTempFile("board", ".zip", context.cacheDir)
    private val uri = Uri.fromFile(archive)
    private val media = mutableListOf<File>()

    @After
    fun cleanUp() {
        media.forEach { it.delete() }
        archive.delete()
    }

    private fun example(): Board {
        val photo = newMediaFile(context, "jpg").also { media.add(it) }
        val image = createBitmap(40, 80)
        image.eraseColor(Color.GREEN)
        photo.outputStream().use { check(image.compress(Bitmap.CompressFormat.JPEG, 95, it)) }
        image.recycle()
        val first = Idea(1, "", "", 0, -140f, 0f, 0f, 1, 2, photo = photo.name, cluster = "Scenes")
        val second = Idea(2, "A sketch", "📌".repeat(MAX_BODY / 2), 2, 140f, 0f, 2.5f, 3, 4, cluster = "Scenes")
        return Board(listOf(first, second), setOf(Link(1, 2)), Camera(-2000f, 1024f, 3f))
    }

    @Test
    fun roundTripPreservesNotesAndCreatesIndependentAttachments() = runBlocking<Unit> {
        val original = example()
        BoardFiles.backup(context, original, uri)
        val restored = BoardFiles.restore(context, uri)
        val restoredPhoto = File(media.first().parentFile, requireNotNull(restored.ideas.first().photo))
        media.add(restoredPhoto)
        assertNotEquals(media.first(), restoredPhoto)
        assertArrayEquals(media.first().readBytes(), restoredPhoto.readBytes())
        val notes = original.ideas.map { if (it.photo == null) it else it.copy(photo = restoredPhoto.name) }
        assertEquals(original.copy(ideas = notes), restored)
    }

    @Test
    fun audioOnlyNoteKeepsItsRecording() = runBlocking<Unit> {
        val voice = newMediaFile(context, "m4a").also { media.add(it) }
        // A short AAC-LC silence fixture, without requesting microphone access.
        val format = MediaFormat.createAudioFormat("audio/mp4a-latm", 44100, 1)
        format.setByteBuffer("csd-0", ByteBuffer.wrap(byteArrayOf(0x12, 0x08)))
        val silence = ByteBuffer.wrap(byteArrayOf(0x01, 0x18, 0x20, 0x07))
        val muxer = MediaMuxer(voice.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        try {
            val track = muxer.addTrack(format)
            muxer.start()
            repeat(10) { index ->
                val info = MediaCodec.BufferInfo().apply {
                    set(0, silence.capacity(), index * 23_220L, MediaCodec.BUFFER_FLAG_KEY_FRAME)
                }
                muxer.writeSampleData(track, silence, info)
            }
            muxer.stop()
        } finally {
            muxer.release()
        }
        val note = Idea(1, "", "", 0, 0f, 0f, 0f, 1, 2, voice = voice.name)
        BoardFiles.backup(context, Board(listOf(note)), uri)
        val restored = BoardFiles.restore(context, uri).ideas.single()
        val file = File(voice.parentFile, requireNotNull(restored.voice)).also { media.add(it) }
        assertNotEquals(voice, file)
        assertArrayEquals(voice.readBytes(), file.readBytes())
    }

    @Test
    fun rejectsInvalidArchiveAndDoesNotReplaceExistingMedia() = runBlocking<Unit> {
        val original = example()
        val source = media.first()
        val originalFiles = source.parentFile!!.list()!!.toSet()
        val bytes = source.readBytes()
        BoardFiles.backup(context, original, uri)
        val manifest = ZipFile(archive).use { zip ->
            zip.getInputStream(zip.entries().nextElement()).use { it.readBytes() }
        }
        for (path in listOf("media/1.jpg", "media/unexpected.jpg")) {
            ZipOutputStream(archive.outputStream()).use { zip ->
                zip.putNextEntry(ZipEntry("catalyst/board-v1.bin"))
                zip.write(manifest)
                zip.putNextEntry(ZipEntry(path))
                zip.write(byteArrayOf(1, 2, 3))
            }
            assertTrue(runCatching { BoardFiles.restore(context, uri) }.isFailure)
            assertEquals(originalFiles, source.parentFile!!.list()!!.toSet())
            assertArrayEquals(bytes, source.readBytes())
        }
    }

    @Test
    fun exportsTheEntireBoardIncludingPhotoAndThreadOutsideViewport() = runBlocking<Unit> {
        val board = example()
        BoardFiles.export(context, board, uri)
        val bitmap = checkNotNull(BitmapFactory.decodeFile(archive.path))
        try {
            assertTrue(bitmap.width > bitmap.height)
            val photo = bitmap.getPixel(bitmap.width / 4, bitmap.height / 2)
            assertTrue(Color.green(photo) > 220 && Color.red(photo) < 40)
            val center = bitmap.width / 2
            assertTrue((0 until bitmap.height).any { row ->
                val pixel = bitmap.getPixel(center, row)
                Color.red(pixel) - Color.green(pixel) > 60
            })
        } finally {
            bitmap.recycle()
        }
    }
}
