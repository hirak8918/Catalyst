package dev.catalyst.board

import kotlin.math.abs
import kotlin.math.min

// Search outwards from the current view in staggered rows, leaving room for pins and shadows.
internal fun Board.freeSpot(near: Idea? = null): Pair<Float, Float> {
    fun free(x: Float, y: Float) = ideas.none { abs(it.x - x) < 192 && abs(it.y - y) < 175 }

    if (near == null && free(camera.x, camera.y)) return camera.x to camera.y
    // Keep the first papers grouped around one anchor as overview recenters.
    val anchor = near ?: ideas.first { abs(it.x - camera.x) < 192 && abs(it.y - camera.y) < 175 }
    val cx = anchor.x
    val cy = anchor.y
    if (near != null && free(cx + 104, cy + 220)) return cx + 104 to cy + 220
    for ((dx, dy) in listOf(-119 to -222, 116 to -184, -109 to 190, 126 to 222)) {
        if (free(cx + dx, cy + dy)) return cx + dx to cy + dy
    }
    var ring = 1
    while (true) {
        for (row in -ring..ring) {
            for (column in -ring..ring) {
                if (abs(row) != ring && abs(column) != ring) continue
                val shifted = abs(row) % 2 == 1
                if (shifted && column == ring) continue
                val x = cx + column * 236f + if (shifted) 118 else 0
                val y = cy + row * 207f + if (column < 0) -10 else 10
                if (free(x, y)) return x to y
            }
        }
        ring++
    }
}

internal fun Camera.contains(idea: Idea, width: Float, height: Float): Boolean =
    (abs(x - idea.x) + 95) * zoom < width / 2 &&
        (abs(y - idea.y) + 86) * zoom < height / 2

internal fun Board.fitsNearby(width: Float, height: Float): Boolean {
    if (ideas.isEmpty()) return true
    val dx = ideas.maxOf { it.x } - ideas.minOf { it.x } + 215
    val dy = ideas.maxOf { it.y } - ideas.minOf { it.y } + 195
    return min(width / dx, height / dy) >= .60f
}
