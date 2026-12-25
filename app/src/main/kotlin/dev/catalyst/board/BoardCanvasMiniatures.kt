package dev.catalyst.board

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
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
    onTap: (Long) -> Unit,
    onMove: (Long, Float, Float) -> Unit,
) {
    val resources = LocalResources.current
    val title = remember(resources) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ink.toArgb()
            typeface = resources.getFont(R.font.space_medium)
            fontVariationSettings = "'wght' 600"
        }
    }
    Canvas(Modifier.fillMaxSize()) {
        val cam = camera.value
        val unit = density * cam.zoom
        val paper = Size(PAPER_WIDTH * unit, PAPER_HEIGHT * unit)
        val moving = drag.value
        title.textSize = 17 * unit
        fun drawPaper(idea: Idea, delta: Offset) {
            val mid = center + (idea.position + delta - cam.origin) * unit
            val top = mid - Offset(paper.width / 2, paper.height / 2)
            rotate(idea.rotation, mid) {
                if (idea.id == source || idea.id == focused) {
                    drawRect(cream, top, paper, style = Stroke(16f * unit))
                    drawRect(red, top, paper, style = Stroke(9f * unit))
                }
                drawRect(paperColors[idea.color], top, paper)
                if (cam.zoom >= .18f) {
                    val text = idea.displayName
                    val end = title.breakText(text, 0, minOf(text.length, 18), true, paper.width - 24 * unit, null)
                    drawContext.canvas.nativeCanvas.drawText(
                        text, 0, end, top.x + 12 * unit, top.y + 45 * unit, title,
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
                    .paperSemantics(idea, source != null, source == idea.id, onTap, onMove)
            )
        }
    }
}
