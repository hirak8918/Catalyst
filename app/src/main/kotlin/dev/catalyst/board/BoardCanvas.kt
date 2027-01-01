package dev.catalyst.board

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.zIndex
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.pow

@Composable
fun InvestigationBoard(
    board: Board,
    source: Long?,
    action: BoardAction?,
    onCamera: (Camera) -> Unit,
    onMove: (Long, Float, Float) -> Unit,
    onTap: (Long) -> Unit,
    modifier: Modifier = Modifier,
    onHandled: () -> Unit = {},
    camera: State<Camera> = rememberUpdatedState(board.camera),
) {
    // Bring a search match or a moved paper forward even in a perfectly aligned
    // stack. Use the same order for drawing and picking, without changing IDs.
    var front by remember { mutableStateOf<Long?>(null) }
    val ordered = remember(board.ideas, front) {
        if (front == null) board.ideas else board.ideas.sortedBy { it.id == front }
    }
    val current by rememberUpdatedState(board.copy(ideas = ordered))
    val updateCamera by rememberUpdatedState(onCamera)
    val move by rememberUpdatedState(onMove)
    val tap by rememberUpdatedState(onTap)
    val drag = remember { mutableStateOf<PaperDrag?>(null) }
    val lifted by remember { derivedStateOf { drag.value?.id } }
    var pressed by remember { mutableStateOf<Long?>(null) }
    var focused by remember { mutableStateOf<Long?>(null) }
    var viewport by remember { mutableStateOf(Size.Zero) }
    var navigation by remember { mutableStateOf<Job?>(null) }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current.density

    fun stopNavigation() {
        navigation?.cancel()
        focused = null
    }

    fun moveTo(id: Long, x: Float, y: Float) {
        front = id
        move(id, x, y)
    }

    LaunchedEffect(action, viewport == Size.Zero) {
        if (action == null || viewport == Size.Zero) return@LaunchedEffect
        stopNavigation()
        front = action.targetId
        val target = action.destination(board.ideas, viewport)
        if (target != null) {
            val from = camera.value
            navigation = scope.launch {
                focused = action.targetId
                animate(0f, 1f, animationSpec = tween(245, easing = snap)) { t, _ ->
                    // Travel in screen space so a distant target never moves away during zoom.
                    val zoom = from.zoom * (target.zoom / from.zoom).pow(t)
                    val center = target.origin + (from.origin - target.origin) * ((1f - t) * from.zoom / zoom)
                    updateCamera(Camera(center.x, center.y, zoom))
                }
                updateCamera(target)
                if (action.targetId != null) delay(1250)
                focused = null
            }
        }
        onHandled()
    }

    Box(
        modifier.fillMaxSize().clipToBounds().testTag("board")
            .onSizeChanged { viewport = it.toSize() / density }
            .semantics {
                contentDescription = "Idea board"
                customActions = listOf("Zoom in" to 1.5f, "Zoom out" to .67f).map { (label, factor) ->
                    CustomAccessibilityAction(label) {
                        stopNavigation()
                        updateCamera(camera.value.transformed(Offset.Zero, Offset.Zero, factor))
                        true
                    }
                }
            }
            .pointerInput(Unit) {
                boardGestures(
                    board = { current.copy(camera = camera.value) },
                    onDown = { stopNavigation() },
                    onPress = { pressed = it },
                    onDrag = {
                        if (it != null && drag.value == null) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        drag.value = it
                    },
                    onCamera = { updateCamera(it) },
                    onMove = ::moveTo,
                    onTap = { tap(it) },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        val pins = remember(board.ideas) { board.ideas.associate { it.id to it.pin } }
        ClusterRegions(board.ideas, camera, drag)
        val anchor = source ?: focused ?: lifted
        val neighbors = remember(anchor, board.links) {
            if (anchor == null) emptySet() else buildSet {
                for (link in board.links) when (anchor) {
                    link.a -> add(link.b)
                    link.b -> add(link.a)
                }
            }
        }
        Threads(board.links, pins, camera, drag, anchor)

        // Recompose the set of papers only at viewport boundaries. Panning and
        // zooming within it only update the individual graphics layers.
        val visible by remember(ordered, camera, viewport) {
            derivedStateOf(structuralEqualityPolicy()) {
                val cam = camera.value
                val halfWidth = viewport.width / (2 * cam.zoom) + 110f
                val halfHeight = viewport.height / (2 * cam.zoom) + 100f
                ordered.filter { abs(it.x - cam.x) < halfWidth && abs(it.y - cam.y) < halfHeight }
            }
        }
        // Use the apparent size of each card, independent of the size of the board.
        val detail by remember(camera) {
            derivedStateOf {
                val width = PAPER_WIDTH * camera.value.zoom
                when {
                    width < 56f -> PaperDetail.Miniature
                    width < 108f -> PaperDetail.Compact
                    else -> PaperDetail.Full
                }
            }
        }
        if (detail == PaperDetail.Miniature) {
            Miniatures(visible, camera, drag, source, anchor, neighbors, onTap, onMove)
        } else visible.forEach { idea ->
            key(idea.id) {
                ProjectedPaper(
                    idea, camera, drag,
                    pressed = idea.id == pressed,
                    lifted = idea.id == lifted,
                    compact = detail == PaperDetail.Compact,
                    highlighted = idea.id == anchor,
                    neighbor = idea.id in neighbors,
                    dimmed = anchor != null && idea.id != anchor && idea.id !in neighbors,
                    connecting = source != null,
                    onTap = onTap,
                    onMove = onMove,
                )
            }
        }
    }
}

private enum class PaperDetail { Miniature, Compact, Full }

@Composable
private fun ProjectedPaper(
    idea: Idea,
    camera: State<Camera>,
    drag: State<PaperDrag?>,
    pressed: Boolean,
    lifted: Boolean,
    compact: Boolean,
    highlighted: Boolean,
    neighbor: Boolean,
    dimmed: Boolean,
    connecting: Boolean,
    onTap: (Long) -> Unit,
    onMove: (Long, Float, Float) -> Unit,
) {
    val pin = remember(idea) { idea.pin }
    val feedback by animateFloatAsState(
        when {
            lifted -> 1.055f
            pressed -> .97f
            else -> 1f
        },
        tween(140, easing = snap),
        label = "Paper pickup",
    )
    val opacity by animateFloatAsState(
        if (dimmed && !lifted && !pressed) {
            // In connect mode, unrelated papers remain available as targets.
            if (connecting) .82f else .44f
        } else 1f,
        tween(140, easing = snap), label = "Connection emphasis",
    )
    val modifier = Modifier
        .zIndex(if (lifted) 1f else 0f)
        .graphicsLayer {
            val cam = camera.value
            val delta = if (lifted) drag.value?.delta ?: Offset.Zero else Offset.Zero
            val projected = (pin + delta - cam.origin) * (density * cam.zoom)
            transformOrigin = TransformOrigin(.5f, PIN_Y / PAPER_HEIGHT)
            translationX = projected.x
            translationY = projected.y + (PAPER_HEIGHT / 2 - PIN_Y) * density
            rotationZ = idea.rotation
            alpha = opacity
            scaleX = cam.zoom * feedback
            scaleY = scaleX
        }
        .requiredSize(PAPER_WIDTH.dp, PAPER_HEIGHT.dp)
        .paperSemantics(idea, connecting, highlighted || neighbor, onTap, onMove)
    if (compact) CompactPaper(idea, highlighted || lifted, modifier)
    else StickyPaper(idea, highlighted, lifted, modifier)
}

internal fun Modifier.paperSemantics(
    idea: Idea,
    connecting: Boolean,
    highlighted: Boolean,
    onTap: (Long) -> Unit,
    onMove: (Long, Float, Float) -> Unit,
) = clearAndSetSemantics {
    testTag = "idea${idea.id}"
    role = Role.Button
    contentDescription = idea.displayName + (idea.cluster?.let { ", group $it" } ?: "")
    if (connecting) selected = highlighted
    onClick(label = if (connecting) "Connect idea" else "Edit idea") {
        onTap(idea.id)
        true
    }
    fun nudge(label: String, dx: Float, dy: Float) = CustomAccessibilityAction(label) {
        onMove(idea.id, idea.x + dx, idea.y + dy)
        true
    }
    customActions = listOf(
        nudge("Move left", -32f, 0f), nudge("Move right", 32f, 0f),
        nudge("Move up", 0f, -32f), nudge("Move down", 0f, 32f),
    )
}

@Composable
private fun Threads(
    links: Set<Link>,
    pins: Map<Long, Offset>,
    camera: State<Camera>,
    drag: State<PaperDrag?>,
    source: Long?,
) {
    var previous by remember { mutableStateOf(links) }
    var added by remember { mutableStateOf(emptySet<Link>()) }
    var origin by remember { mutableStateOf<Long?>(null) }
    val progress = remember { Animatable(1f) }
    LaunchedEffect(links) {
        added = links - previous
        previous = links
        if (added.isNotEmpty()) {
            origin = source
            progress.snapTo(0f)
            progress.animateTo(1f, tween(165, easing = snap))
            added = emptySet()
        }
    }

    val thread = MaterialTheme.colorScheme.primary
    Canvas(Modifier.fillMaxSize()) {
        val cam = camera.value
        val unit = density * cam.zoom
        val fiber = (2f * unit).coerceAtLeast(1.3f)
        val moving = drag.value
        fun anchor(id: Long): Offset? {
            val point = pins[id] ?: return null
            val offset = if (moving?.id == id) moving.delta else Offset.Zero
            return center + (point + offset - cam.origin) * unit
        }
        for (link in links) {
            val fromSecond = link.b == origin
            val start = anchor(if (fromSecond) link.b else link.a) ?: continue
            var end = anchor(if (fromSecond) link.a else link.b) ?: continue
            if (minOf(start.x, end.x) > size.width + fiber || maxOf(start.x, end.x) < -fiber ||
                minOf(start.y, end.y) > size.height + fiber || maxOf(start.y, end.y) < -16 * unit
            ) continue
            if (link in added) end = start + (end - start) * progress.value
            val active = source == link.a || source == link.b
            val tint = if (source == null || active) thread else thread.copy(alpha = .2f)
            drawLine(tint, start, end, if (active) fiber * 1.5f else fiber)
        }
    }
}
