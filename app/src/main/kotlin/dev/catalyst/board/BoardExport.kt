package dev.catalyst.board

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withSave
import androidx.core.graphics.withTranslation
import java.io.OutputStream
import kotlin.math.ceil
import kotlin.math.sqrt

// Render the whole board independently of the current viewport. Keep the output
// bitmap under 24 MiB even on a board with thousands of cards.
internal fun exportBoard(context: Context, board: Board, out: OutputStream) {
    require(board.ideas.isNotEmpty())
    val bounds = board.ideas.bounds().apply { inset(-54f, -54f) }
    val w = bounds.width()
    val h = bounds.height()
    val scale = minOf(4f, 4096f / maxOf(w, h), sqrt(6_000_000f / (w * h)))
    val bitmap = createBitmap(ceil(w * scale).toInt(), ceil(h * scale).toInt())
    try {
        val canvas = Canvas(bitmap)
        canvas.drawColor(field.toArgb())
        canvas.scale(scale, scale)
        canvas.translate(-bounds.left, -bounds.top)

        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val face = context.resources.getFont(R.font.space_medium)
        board.ideas.groupBy { it.cluster }.forEach { (name, members) ->
            if (name == null) return@forEach
            val region = members.bounds().apply {
                inset(-12f, -12f)
                top -= 22f
            }
            paint.color = ink.copy(alpha = .075f).toArgb()
            canvas.drawRoundRect(region, 20f, 20f, paint)
            paint.typeface = Typeface.MONOSPACE
            paint.color = ink.toArgb()
            paint.textSize = 12f
            val label = TextUtils.ellipsize(name, paint, region.width() - 32, TextUtils.TruncateAt.END)
            canvas.drawText(label.toString(), region.left + 16f, region.top + 21f, paint)
        }
        val pins = board.ideas.associate { it.id to it.pin }
        paint.color = red.toArgb()
        paint.strokeWidth = 2f
        for (link in board.links) {
            val a = pins.getValue(link.a)
            val b = pins.getValue(link.b)
            canvas.drawLine(a.x, a.y, b.x, b.y, paint)
        }
        for (idea in board.ideas) canvas.withSave {
            translate(idea.x, idea.y)
            rotate(idea.rotation)
            translate(-PAPER_WIDTH / 2, -PAPER_HEIGHT / 2)
            drawCard(context, idea, face, paint)
        }
        check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out))
    } finally {
        bitmap.recycle()
    }
}

private fun List<Idea>.bounds() = RectF(
    minOf { it.x } - PAPER_WIDTH / 2, minOf { it.y } - PAPER_HEIGHT / 2,
    maxOf { it.x } + PAPER_WIDTH / 2, maxOf { it.y } + PAPER_HEIGHT / 2,
)

private fun Canvas.drawCard(context: Context, idea: Idea, face: Typeface, paint: TextPaint) {
    paint.color = paperColors[idea.color].toArgb()
    drawRoundRect(0f, 0f, PAPER_WIDTH, PAPER_HEIGHT, 14f, 14f, paint)
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = 1f
    paint.color = ink.copy(alpha = .16f).toArgb()
    drawRoundRect(0f, 0f, PAPER_WIDTH, PAPER_HEIGHT, 14f, 14f, paint)
    paint.style = Paint.Style.FILL

    val width = PAPER_WIDTH - 20f
    var top = 10f
    val bottom = PAPER_HEIGHT - if (idea.voice != null) 25f else 9f
    paint.color = ink.toArgb()
    fun label(value: String, y: Float) {
        paint.typeface = Typeface.MONOSPACE
        paint.textSize = 11f
        val text = TextUtils.ellipsize(value, paint, width, TextUtils.TruncateAt.END)
        drawText(text.toString(), 10f, y, paint)
    }
    if (idea.photo != null) {
        val photo = checkNotNull(loadPhoto(context, idea.photo, 768))
        val caption = idea.title.ifBlank { idea.body.take(120) }
        val height = bottom - top - if (caption.isBlank()) 0f else 23f
        val ratio = maxOf(width / photo.width, height / photo.height)
        val frame = RectF(10f, top, 10f + width, top + height)
        withSave {
            clipPath(Path().apply { addRoundRect(frame, 8f, 8f, Path.Direction.CW) })
            translate(frame.centerX(), frame.centerY())
            scale(ratio, ratio)
            drawBitmap(photo, -photo.width / 2f, -photo.height / 2f, paint)
        }
        photo.recycle()
        paint.typeface = face
        paint.textSize = 15f
        val text = TextUtils.ellipsize(caption, paint, width, TextUtils.TruncateAt.END)
        drawText(text.toString(), 10f, bottom - 3f, paint)
    } else {
        val host = idea.webLink()?.substringAfter("://")?.substringBefore('/')
        label(host ?: "N° " + idea.id.toString().padStart(2, '0'), 21f)
        top = 29f
        paint.typeface = face
        fun paragraph(value: String, size: Float, maxLines: Int) {
            if (value.isBlank()) return
            paint.textSize = size
            val lines = minOf(maxLines, ((bottom - top) / paint.fontSpacing).toInt())
            if (lines < 1) return
            val layout = StaticLayout.Builder.obtain(value, 0, value.length, paint, width.toInt())
                .setIncludePad(false).setMaxLines(lines).setEllipsize(TextUtils.TruncateAt.END).build()
            withTranslation(10f, top) { layout.draw(this) }
            top += layout.height + 4f
        }
        paragraph(idea.title, 18f, if (idea.body.isBlank()) 4 else 2)
        paragraph(idea.body.take(500), 14f, 5)
    }
    if (idea.voice != null) label("VOICE NOTE", PAPER_HEIGHT - 10f)
}
