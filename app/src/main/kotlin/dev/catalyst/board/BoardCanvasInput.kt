package dev.catalyst.board

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerInputScope

internal data class PaperDrag(val id: Long, val delta: Offset)

// One recognizer arbitrates the entire gesture. Before pickup a second finger
// starts a pinch. After pickup only the original pointer can move the paper.
internal suspend fun PointerInputScope.boardGestures(
    board: () -> Board,
    onDown: () -> Unit,
    onPress: (Long?) -> Unit,
    onDrag: (PaperDrag?) -> Unit,
    onCamera: (Camera) -> Unit,
    onMove: (Long, Float, Float) -> Unit,
    onTap: (Long) -> Unit,
) {
    awaitEachGesture {
        val down = awaitFirstDown()
        down.consume()
        onDown()
        val start = board()
        var camera = start.camera
        val center = Offset(size.width / 2f, size.height / 2f)
        val point = camera.origin + (down.position - center) / (density * camera.zoom)
        val hit = start.ideas.lastOrNull { it.contains(point) }
        onPress(hit?.id)

        var panning = false
        var dragging = false
        val deadline = down.uptimeMillis + viewConfiguration.longPressTimeoutMillis
        var remaining = viewConfiguration.longPressTimeoutMillis
        try {
            while (true) {
                val pending = !dragging && !panning && hit != null
                val event = if (pending) {
                    withTimeoutOrNull(remaining) { awaitPointerEvent() }
                } else {
                    awaitPointerEvent()
                }
                val pointer = event?.changes?.firstOrNull { it.id == down.id }
                if (pending) {
                    remaining = deadline - (pointer?.uptimeMillis ?: deadline)
                    if (remaining <= 0) {
                        dragging = true
                        onPress(null)
                        onDrag(PaperDrag(hit.id, Offset.Zero))
                    }
                }
                if (event == null) continue
                if (event.changes.any { it.isConsumed }) break

                if (dragging && hit != null) {
                    if (pointer == null) break
                    val delta = (pointer.position - down.position) / (density * camera.zoom)
                    onDrag(PaperDrag(hit.id, delta))
                    if (!pointer.pressed) {
                        if (delta != Offset.Zero) {
                            onMove(hit.id, hit.x + delta.x, hit.y + delta.y)
                        }
                        break
                    }
                } else {
                    val multiple = event.changes.size > 1
                    val travel = (pointer?.position ?: down.position) - down.position
                    if (!panning && (multiple || travel.getDistance() > viewConfiguration.touchSlop)) {
                        panning = true
                        onPress(null)
                    }
                    if (event.changes.none { it.pressed }) {
                        if (!panning && hit != null) onTap(hit.id)
                        break
                    }
                    if (panning) {
                        val focus = event.calculateCentroid(useCurrent = false)
                        val pan = event.calculatePan()
                        val zoom = event.calculateZoom()
                        if (pan != Offset.Zero || zoom != 1f) {
                            camera = camera.transformed((focus - center) / density, pan / density, zoom)
                            onCamera(camera)
                        }
                    }
                }
                event.changes.forEach { it.consume() }
            }
        } finally {
            onDrag(null)
            onPress(null)
        }
    }
}
