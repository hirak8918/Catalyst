package dev.catalyst.board

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.*

internal data class MapPoint(val board: BoardSummary, val idea: MapIdea?, val position: Offset, val degree: Int)
internal data class IdeaMap(val points: List<MapPoint>, val threads: List<Pair<Offset, Offset>>)

// Each red hub represents a board. Only real idea links contribute to degree.
internal fun ideaMap(boards: List<BoardSummary>): IdeaMap {
    val points = mutableListOf<MapPoint>()
    val edges = mutableListOf<Pair<Offset, Offset>>()
    val cols = ceil(sqrt(boards.size.toFloat())).toInt().coerceAtLeast(1)
    val rows = (boards.size + cols - 1) / cols
    boards.forEachIndexed { index, board ->
        val row = index / cols
        val rowSize = min(cols, boards.size - row * cols)
        val center = Offset((index % cols + .5f) / rowSize, (row + .5f) / rows)
        val hub = if (board.ideas.isEmpty()) center else center + Offset(0f, -.055f / rows)
        points.add(MapPoint(board, null, hub, 0))
        val degree = mutableMapOf<Long, Int>()
        for ((a, b) in board.links) {
            degree[a] = (degree[a] ?: 0) + 1
            degree[b] = (degree[b] ?: 0) + 1
        }
        val sorted = board.ideas.sortedWith(compareBy({ it.cluster }, { it.id }))
        val positions = mutableMapOf<Long, Offset>()
        sorted.forEachIndexed { i, idea ->
            val angle = if (sorted.size <= 8) 2 * PI * i / sorted.size - .92 else i * 2.39996
            val radius = if (sorted.size <= 8) .35f + (i % 2) * .06f
                else .1f + .34f * sqrt((i + 1f) / sorted.size)
            val pos = center + Offset(cos(angle).toFloat() / rowSize, sin(angle).toFloat() / rows) * radius
            positions[idea.id] = pos
            points.add(MapPoint(board, idea, pos, degree[idea.id] ?: 0))
        }
        for ((a, b) in board.links) {
            val start = positions[a] ?: continue
            val end = positions[b] ?: continue
            edges.add(start to end)
        }
    }
    return IdeaMap(points, edges)
}

@Composable
internal fun BoardMiniMap(board: BoardSummary, fg: Color) {
    val area = Modifier.fillMaxWidth().height(100.dp)
    if (board.ideas.isEmpty()) {
        Box(area, contentAlignment = Alignment.Center) {
            Text("Empty canvas", color = fg.copy(.72f), fontSize = 14.sp)
        }
        return
    }
    // Preserve the user's spatial arrangement without loading any photo or note bodies.
    val positions = remember(board.ideas) { board.ideas.associate { it.id to Offset(it.x, it.y) } }
    Canvas(area) {
        val left = positions.values.minOf { it.x }
        val top = positions.values.minOf { it.y }
        val extent = Offset(positions.values.maxOf { it.x } - left, positions.values.maxOf { it.y } - top)
        val origin = Offset(left, top) + extent / 2f
        val margin = 10.dp.toPx()
        val scale = minOf((size.width - margin) / (extent.x + PAPER_WIDTH),
            (size.height - margin) / (extent.y + PAPER_HEIGHT), 36.dp.toPx() / PAPER_WIDTH)
        val width = (PAPER_WIDTH * scale).coerceAtLeast(3.dp.toPx())
        val paper = Size(width, width * PAPER_HEIGHT / PAPER_WIDTH)
        val radius = CornerRadius(width * .13f)
        fun at(point: Offset) = center + (point - origin) * scale
        for ((a, b) in board.links) {
            val start = positions[a] ?: continue
            val end = positions[b] ?: continue
            drawLine(signal, at(start), at(end), 1.25.dp.toPx())
        }
        for (idea in board.ideas) {
            val corner = at(positions.getValue(idea.id)) - Offset(paper.width / 2, paper.height / 2)
            drawRoundRect(paperColors[idea.color], corner, paper, radius)
            drawRoundRect(ink.copy(.45f), corner, paper, radius, style = Stroke(.8.dp.toPx()))
        }
    }
}
