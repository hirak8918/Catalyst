package dev.catalyst.board

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.dp

// Batch small papers on one surface, without text layouts, shadows, individual
// render layers or animators. The separate semantic targets share one transform.
@Composable
internal fun Miniatures(
    ideas: List<Idea>,
    camera: State<Camera>,
    drag: State<PaperDrag?>,
    source: Long?,
    focused: Long?,
    neighbors: Set<Long>,
    onTap: (Long) -> Unit,
    onMove: (Long, Float, Float) -> Unit,
) {
    val resources = LocalResources.current
    val palette = canvasPalette()
    val accent = MaterialTheme.colorScheme.primary
    val background = MaterialTheme.colorScheme.background
    val foregrounds = remember(palette) { palette.map { if (it.luminance() > .4f) ink.toArgb() else cream.toArgb() } }
    val anchor = source ?: focused
    val title = remember(resources) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = resources.getFont(R.font.space_medium)
            fontVariationSettings = "'wght' 600"
        }
    }
    Canvas(Modifier.fillMaxSize()) {
        val cam = camera.value
        val unit = density * cam.zoom
        val paper = Size(PAPER_WIDTH * unit, PAPER_HEIGHT * unit)
        val moving = drag.value
        title.textSize = 29 * unit
        fun drawPaper(idea: Idea, delta: Offset) {
            val mid = center + (idea.position + delta - cam.origin) * unit
            val top = mid - Offset(paper.width / 2, paper.height / 2)
            rotate(idea.rotation, mid) {
                val dimmed = anchor != null && idea.id != anchor && idea.id !in neighbors && idea.id != moving?.id
                val opacity = if (!dimmed) 1f else if (source != null) .82f else .44f
                if (idea.id == anchor) {
                    drawRect(background, top, paper, style = Stroke(16f * unit))
                    drawRect(accent, top, paper, style = Stroke(9f * unit))
                }
                drawRect(palette[idea.color], top, paper, alpha = opacity)
                if (paper.width >= 42.dp.toPx()) {
                    title.color = foregrounds[idea.color]
                    title.alpha = (opacity * 255).toInt()
                    val text = idea.displayName
                    val end = title.breakText(text, 0, minOf(text.length, 18), true, paper.width - 24 * unit, null)
                    drawContext.canvas.nativeCanvas.drawText(
                        text, 0, end, top.x + 12 * unit, top.y + 84 * unit, title,
                    )
                }
            }
        }
        for (idea in ideas) if (idea.id != moving?.id) drawPaper(idea, Offset.Zero)
        if (moving != null) ideas.find { it.id == moving.id }?.let { drawPaper(it, moving.delta) }
    }
    val origin = remember(ideas) { camera.value.origin }
    Box(
        Modifier.fillMaxSize().graphicsLayer {
            val cam = camera.value
            translationX = (origin.x - cam.x) * density * cam.zoom
            translationY = (origin.y - cam.y) * density * cam.zoom
            scaleX = cam.zoom
            scaleY = cam.zoom
        },
        contentAlignment = Alignment.Center,
    ) {
        for (idea in ideas) {
            Spacer(
                Modifier.absoluteOffset((idea.x - origin.x).dp, (idea.y - origin.y).dp)
                    .requiredSize(PAPER_WIDTH.dp, PAPER_HEIGHT.dp)
                    .paperSemantics(idea, source != null, source == idea.id || idea.id in neighbors, onTap, onMove)
            )
        }
    }
}
