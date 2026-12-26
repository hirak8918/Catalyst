package dev.catalyst.board

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal fun newMediaFile(context: Context, extension: String): File {
    val directory = File(context.filesDir, "media")
    check(directory.isDirectory || directory.mkdirs())
    return File(directory, "${UUID.randomUUID()}.$extension")
}

private fun sample(file: File, maxSide: Int): Bitmap? {
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, options)
    val side = maxOf(options.outWidth, options.outHeight)
    if (side !in 1..65_536 || maxSide <= 0) return null
    options.inJustDecodeBounds = false
    options.inSampleSize = 1
    while (side > maxSide * options.inSampleSize) options.inSampleSize *= 2
    return BitmapFactory.decodeFile(file.path, options)
}

internal fun loadPhoto(context: Context, name: String, maxSide: Int): Bitmap? {
    if (name != File(name).name || !name.endsWith(".jpg")) return null
    return sample(File(context.filesDir, "media/$name"), maxSide)
}

internal fun importPhoto(context: Context, uri: Uri): String {
    require(uri.scheme == "content")
    val temp = File.createTempFile("picker", ".tmp", context.cacheDir)
    try {
        // A provider can return a non-seekable stream. Use a single bounded local copy.
        checkNotNull(context.contentResolver.openInputStream(uri)).use { input ->
            temp.outputStream().use { out ->
                val buffer = ByteArray(32 * 1024)
                var total = 0
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                    require(total <= 64 * 1024 * 1024)
                    out.write(buffer, 0, count)
                }
            }
        }
        return normalizePhoto(context, temp)
    } finally {
        temp.delete()
    }
}

// Store an upright JPEG so the board, export and restore agree, without copying GPS metadata.
internal fun normalizePhoto(context: Context, source: File): String {
    val raw = checkNotNull(sample(source, 2048))
    val orientation = ExifInterface(source.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)
    val transform = Matrix().apply {
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> setScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> setScale(1f, -1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> setRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_90 -> setRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_270 -> setRotate(-90f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { setRotate(90f); postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_TRANSVERSE -> { setRotate(-90f); postScale(-1f, 1f) }
        }
    }
    val image = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, transform, true)
    val file = newMediaFile(context, "jpg")
    try {
        file.outputStream().use { check(image.compress(Bitmap.CompressFormat.JPEG, 90, it)) }
        return file.name
    } catch (e: Exception) {
        file.delete()
        throw e
    } finally {
        image.recycle()
        if (image !== raw) raw.recycle()
    }
}

// Media names are unique and files are immutable. Only keep board-size thumbnails.
private const val pinSize = 384
private val thumbnails = object : LruCache<String, Bitmap>(6 * 1024 * 1024) {
    override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
}

@Composable
internal fun PinPhoto(name: String, modifier: Modifier) {
    Photo(name, modifier, pinSize, ContentScale.Crop)
}

@Composable
internal fun Photo(name: String, modifier: Modifier, maxSide: Int, scale: ContentScale) = key(name) {
    val context = LocalContext.current
    val cached = if (maxSide == pinSize) thumbnails.get(name) else null
    val photo by produceState<Result<Bitmap>?>(cached?.let { Result.success(it) }, maxSide) {
        if (cached == null) value = withContext(Dispatchers.IO) {
            runCatching {
                val bitmap = checkNotNull(loadPhoto(context, name, maxSide))
                if (maxSide == pinSize) thumbnails.put(name, bitmap)
                bitmap
            }
        }
    }
    val image = photo?.getOrNull()
    if (image == null) {
        Box(modifier, contentAlignment = Alignment.Center) {
            if (photo?.isFailure == true && scale == ContentScale.Fit) {
                Text("Photo unavailable", color = cream)
            } else {
                Symbol(Mark.Photo, cream.copy(alpha = .55f))
            }
        }
    } else {
        Image(image.asImageBitmap(), "Pinned photo", modifier, contentScale = scale)
    }
}
