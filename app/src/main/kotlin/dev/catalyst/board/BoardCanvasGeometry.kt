package dev.catalyst.board

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

data class BoardAction(val sequence: Long, val targetId: Long?, val targetZoom: Float? = null, val cluster: String? = null)

internal const val PAPER_WIDTH = 170f
internal const val PAPER_HEIGHT = 150f
internal const val PIN_Y = 12f
private const val MAX_ZOOM = 3.5f

internal val Camera.origin get() = Offset(x, y)
internal val Idea.position get() = Offset(x, y)

private fun Offset.rotated(degrees: Float): Offset {
    val angle = Math.toRadians(degrees.toDouble())
    val c = cos(angle).toFloat()
    val s = sin(angle).toFloat()
    return Offset(x * c - y * s, x * s + y * c)
}

internal val Idea.pin get() = position + Offset(0f, PIN_Y - PAPER_HEIGHT / 2).rotated(rotation)

internal fun Idea.contains(point: Offset): Boolean {
    val local = (point - position).rotated(-rotation)
    return abs(local.x) <= PAPER_WIDTH / 2 && abs(local.y) <= PAPER_HEIGHT / 2
}

// All inputs are in dp relative to the viewport center. Preserve the world point
// beneath the old centroid even when zooming and panning at once or hitting a limit.
internal fun Camera.transformed(focus: Offset, pan: Offset, factor: Float): Camera {
    val scale = (zoom * factor).coerceIn(min(zoom, .025f), MAX_ZOOM)
    val center = origin + (focus / zoom - (focus + pan) / scale)
    return Camera(center.x, center.y, scale)
}

internal fun BoardAction.destination(ideas: List<Idea>, viewport: Size): Camera? {
    if (ideas.isEmpty() || viewport.minDimension <= 0f) return null
    val width = (viewport.width - 40f).coerceAtLeast(1f)
    val height = (viewport.height - 40f).coerceAtLeast(1f)
    // Leave room for the slight paper rotations and the bottom shadow.
    val w = PAPER_WIDTH + 10f
    val h = PAPER_HEIGHT + 12f
    if (targetId != null) {
        val idea = ideas.find { it.id == targetId } ?: return null
        val scale = targetZoom ?: minOf(1.55f, width / w, height / h)
        return Camera(idea.x, idea.y, scale.coerceIn(.001f, MAX_ZOOM))
    }
    val group = if (cluster == null) ideas else ideas.filter { it.cluster == cluster }.ifEmpty { return null }
    val left = group.minOf { it.x }
    val top = group.minOf { it.y }
    val right = group.maxOf { it.x }
    val bottom = group.maxOf { it.y }
    val pad = if (group.any { it.cluster != null }) 60f else 0f
    val zoom = minOf(1.25f, width / (right - left + w + pad), height / (bottom - top + h + pad))
    return Camera((left + right) / 2, (top + bottom) / 2, zoom)
}
