package dev.catalyst.board

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.FileProvider
import androidx.core.graphics.createBitmap
import java.io.File

internal const val CARD_W = 1080
internal const val CARD_H = 1260

// All cards use the same dot grid, independent of zoom and board contents.
private val grid = FloatArray(28 * 22 * 2) { i ->
    if (i % 2 == 0) 44f + (i / 2 % 28) * 36 else 184f + (i / 2 / 28) * 36
}

internal data class MapView(val zoom: Float = 1f, val pan: Offset = Offset.Zero) {
    fun project(position: Offset) = Offset(540f, 543f) + pan +
        Offset((position.x - .5f) * 920, (position.y - .5f) * 694) * zoom

    fun move(factor: Float, delta: Offset): MapView {
        val z = (zoom * factor).coerceIn(1f, 6f)
        val offset = pan * (z / zoom) + delta
        val mx = 460f * (z - 1f)
        val my = 347f * (z - 1f)
        return MapView(z, Offset(offset.x.coerceIn(-mx, mx), offset.y.coerceIn(-my, my)))
    }
}

internal class ProfileCard(context: Context, boards: List<BoardSummary>) {
    val graph = ideaMap(boards)
    private val hubs = graph.points.filter { it.idea == null }.associateBy { it.board.id }
    private val labelOrder = hubs.values + graph.points.filter { it.idea != null }
    private val logo = requireNotNull(context.getDrawable(R.drawable.ivory_fold)).mutate()
    private val face = context.resources.getFont(R.font.space_medium)
    val ideas = boards.sumOf { it.ideas.size }
    val links = boards.sumOf { it.links.size }
    val count = boards.size
    private val white = cream.toArgb()
    private val accent = signal.toArgb()

    // Only the chosen display name is public. Board and idea labels stay in the app.
    fun drawShared(canvas: Canvas, displayName: String) =
        draw(canvas, labels = false, displayName = displayName)

    fun draw(canvas: Canvas, labels: Boolean, displayName: String, view: MapView = MapView()) {
        canvas.drawColor(ink.toArgb())
        val p = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = face }
        fun text(value: String, x: Float, y: Float, size: Float, color: Int = white, weight: Int = 600) {
            p.color = color
            p.textSize = size
            p.fontVariationSettings = "'wght' $weight"
            canvas.drawText(value, x, y, p)
        }
        logo.setBounds(67, 63, 135, 126)
        logo.draw(canvas)
        if (displayName.isBlank()) {
            text("CATALYST", 155f, 119f, 62f, weight = 700)
        } else {
            p.textSize = 68f
            p.fontVariationSettings = "'wght' 700"
            val size = (68f * 785 / p.measureText(displayName)).coerceIn(35f, 68f)
            p.textSize = size
            val name = TextUtils.ellipsize(displayName, p, 790f, TextUtils.TruncateAt.END)
            text(name.toString(), 165f, 101f, size, weight = 700)
            text("CATALYST", 167f, 148f, 32f, 0xffc8c8c9.toInt())
        }
        p.color = accent
        canvas.drawCircle(998f, 96f, 17f, p)
        p.color = 0x35ffffff
        p.strokeWidth = 4f
        p.strokeCap = Paint.Cap.ROUND
        canvas.drawPoints(grid, p)
        p.strokeCap = Paint.Cap.BUTT
        if (graph.points.isEmpty()) {
            p.textAlign = Paint.Align.CENTER
            text("No boards yet", 540f, 568f, 48f)
            p.textAlign = Paint.Align.LEFT
        }
        canvas.save()
        canvas.clipRect(0, 165, CARD_W, 966)
        p.strokeWidth = 3f
        p.color = 0x65ffffff
        for (point in graph.points) {
            val from = view.project(hubs.getValue(point.board.id).position)
            val to = view.project(point.position)
            canvas.drawLine(from.x, from.y, to.x, to.y, p)
        }
        p.strokeWidth = 5f
        p.color = accent
        for ((a, b) in graph.threads) {
            val from = view.project(a)
            val to = view.project(b)
            canvas.drawLine(from.x, from.y, to.x, to.y, p)
        }
        val scale = (28f / graph.points.size.coerceAtLeast(28)).let { (kotlin.math.sqrt(it) * view.zoom).coerceIn(.1f, 1f) }
        for (point in graph.points) {
            val pos = view.project(point.position)
            val hub = point.idea == null
            val radius = (if (hub) 30f else 13f + 3f * point.degree.coerceAtMost(4)) * scale
            p.color = ink.toArgb()
            canvas.drawCircle(pos.x, pos.y, radius + 8 * scale, p)
            p.color = if (hub) accent else white
            canvas.drawCircle(pos.x, pos.y, radius, p)
        }
        if (labels) {
            val occupied = mutableListOf<RectF>()
            p.textAlign = Paint.Align.CENTER
            p.textSize = 35f
            p.fontVariationSettings = "'wght' 500"
            for (node in labelOrder.asSequence().filter {
                val pos = view.project(it.position)
                pos.x in 0f..1080f && pos.y in 165f..880f
            }.take(20)) {
                val pos = view.project(node.position)
                val label = node.idea?.let { it.title.ifBlank { "Idea " + it.id } } ?: node.board.name
                val title = TextUtils.ellipsize(label, p, 295f, TextUtils.TruncateAt.END).toString()
                val half = p.measureText(title) / 2 + 14
                val x = pos.x.coerceIn(half + 16, CARD_W - half - 16)
                val y = pos.y + 76f
                val rect = RectF(x - half, y - 36, x + half, y + 14)
                if (occupied.any { RectF.intersects(it, rect) } ||
                    graph.points.any { val other = view.project(it.position); rect.contains(other.x, other.y) }) continue
                occupied += rect
                p.color = ink.toArgb()
                canvas.drawRoundRect(rect, 18f, 18f, p)
                text(title, x, y, 35f, if (node.idea == null) accent else white, 500)
            }
        }
        canvas.restore()
        p.color = 0x45ffffff
        p.strokeWidth = 2f
        canvas.drawLine(65f, 975f, 1015f, 975f, p)
        p.textAlign = Paint.Align.CENTER
        fun metric(x: Float, value: Int, label: String) {
            text(value.toString(), x, 1115f, if (value < 10000) 112f else 70f, weight = 700)
            text(if (value == 1) label.removeSuffix("s") else label, x, 1180f, 40f, 0xffc8c8c9.toInt(), 500)
        }
        metric(212f, ideas, "Ideas")
        metric(540f, count, "Boards")
        metric(868f, links, "Links")
    }
}

internal fun profilePng(context: Context, boards: List<BoardSummary>, displayName: String): android.net.Uri {
    val dir = File(context.cacheDir, "profile").apply { mkdirs() }
    dir.listFiles()?.filter { it.lastModified() < System.currentTimeMillis() - 86_400_000L }?.forEach { it.delete() }
    val file = File.createTempFile("Catalyst-", ".png", dir)
    val bitmap = createBitmap(CARD_W, CARD_H)
    try {
        ProfileCard(context, boards).drawShared(Canvas(bitmap), displayName)
        file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        return FileProvider.getUriForFile(context, context.packageName + ".files", file)
    } catch (e: Exception) {
        file.delete()
        throw e
    } finally {
        bitmap.recycle()
    }
}
