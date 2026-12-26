package dev.catalyst.board

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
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
    val graph = remember(board) { ideaMap(listOf(board)) }
    Canvas(Modifier.fillMaxWidth().height(100.dp)) {
        fun at(p: Offset) = Offset(p.x * size.width, p.y * size.height * .92f)
        for ((a, b) in graph.threads) drawLine(fg.copy(.6f), at(a), at(b), 1.25.dp.toPx())
        val hub = at(graph.points.first().position)
        for (point in graph.points) {
            if (point.idea == null) continue
            val p = at(point.position)
            drawLine(fg.copy(.25f), hub, p, 1.dp.toPx())
            drawCircle(fg, (3 + point.degree.coerceAtMost(5) * .6f).dp.toPx(), p)
        }
        drawCircle(signal, 6.dp.toPx(), hub)
    }
}
