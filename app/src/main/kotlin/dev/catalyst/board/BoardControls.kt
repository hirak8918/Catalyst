package dev.catalyst.board

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal enum class Mark(val commands: String) {
    Search("M17 10.5 A6.5 6.5 0 1 1 4 10.5 A6.5 6.5 0 1 1 17 10.5 M15 15L21 21"),
    Fit("M3 9V4H8 M16 4H21V9 M21 15V20H16 M8 20H3V15 M8 9H16V15H8Z"),
    Plus("M4 12H20 M12 4V20"),
    Check("M4 12L9 17L20 6"),
    Back("M20 12H4 M11 5L4 12L11 19"),
    Next("M9 5L16 12L9 19"),
    Close("M5 5L19 19 M19 5L5 19"),
    Delete("M3.5 6H20.5 M8.5 6V3H15.5V6 M5.5 6L7 21H17L18.5 6 M10 10V17 M14 10V17"),
    Connect("M8 15L16 9 M9 17 A3 3 0 1 1 3 17 A3 3 0 1 1 9 17 M21 7 A3 3 0 1 1 15 7 A3 3 0 1 1 21 7"),
}

@Composable
internal fun Symbol(mark: Mark, color: Color = LocalContentColor.current, size: Dp = 24.dp) {
    val path = remember(mark) { PathParser().parsePathString(mark.commands).toPath() }
    Canvas(Modifier.size(size)) {
        scale(this.size.width / 24f, pivot = Offset.Zero) {
            drawPath(path, color, style = Stroke(2.1f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

@Composable
internal fun Modifier.action(onClick: () -> Unit, enabled: Boolean = true): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val focused by source.collectIsFocusedAsState()
    val scale by animateFloatAsState(
        if (pressed) .96f else 1f,
        tween(if (pressed) 75 else 140, easing = snap),
        label = "Press",
    )
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
        alpha = if (enabled) 1f else .45f
    }.then(if (focused) Modifier.border(2.dp, Color(0xffed6744), RoundedCornerShape(4.dp)) else Modifier)
        .clickable(interactionSource = source, indication = null, role = Role.Button, enabled = enabled, onClick = onClick)
}

@Composable
internal fun MarkButton(
    mark: Mark,
    label: String,
    tag: String,
    onClick: () -> Unit,
    color: Color = cream,
) {
    Box(
        Modifier.size(48.dp).testTag(tag).semantics { contentDescription = label }.action(onClick),
        contentAlignment = Alignment.Center,
    ) {
        Symbol(mark, color)
    }
}

@Composable
internal fun LabelButton(
    label: String,
    tag: String,
    onClick: () -> Unit,
    mark: Mark? = null,
    enabled: Boolean = true,
    color: Color = yellow,
    foreground: Color = ink,
    large: Boolean = false,
) {
    val shape = RoundedCornerShape(4.dp)
    Row(
        Modifier
            .testTag(tag)
            .heightIn(min = if (large) 58.dp else 48.dp)
            .action(onClick, enabled)
            .drawBehind {
                drawRoundRect(Color(0x99000000), Offset(2.dp.toPx(), 4.dp.toPx()), size, CornerRadius(4.dp.toPx()))
            }
            .background(color, shape)
            .border(1.dp, if (large) cream.copy(.6f) else ink.copy(.2f), shape)
            .padding(horizontal = if (large) 28.dp else 13.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (large) 10.dp else 6.dp),
    ) {
        if (mark != null) Symbol(mark, foreground, if (large) 25.dp else 20.dp)
        Text(label, color = foreground, fontFamily = typewriter, fontSize = if (large) 20.sp else 16.sp)
    }
}

@Composable
fun BoardHeader(onSearch: () -> Unit, onOverview: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().padding(start = 18.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Canvas(Modifier.size(32.dp)) {
            val scarlet = Color(0xfff45340)
            val points = listOf(
                Offset(size.width * .16f, size.height * .77f),
                Offset(size.width * .37f, size.height * .16f),
                Offset(size.width * .84f, size.height * .64f),
            )
            for (i in points.indices) {
                drawLine(scarlet, points[i], points[(i + 1) % points.size], 2.5.dp.toPx())
            }
            for (point in points) {
                drawCircle(scarlet, 5.3.dp.toPx(), point)
                drawCircle(ink, 2.dp.toPx(), point)
            }
        }
        Text(
            "CATALYST",
            modifier = Modifier.weight(1f).padding(start = 9.dp).semantics { heading() },
            color = cream,
            fontFamily = headline,
            fontSize = with(LocalDensity.current) { 30.dp.toSp() },
            letterSpacing = 1.sp,
            maxLines = 1,
        )
        MarkButton(Mark.Fit, "Board overview", "overview", onOverview)
        MarkButton(Mark.Search, "Search ideas", "search", onSearch)
    }
}

@Composable
fun AddIdea(onAdd: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier, contentAlignment = Alignment.Center) {
        LabelButton("Add Idea", "add", onAdd, mark = Mark.Plus, large = true)
    }
}

@Composable
fun ConnectBar(source: Idea, onFinish: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.padding(horizontal = 12.dp).widthIn(max = 520.dp).fillMaxWidth()
            .paper(cream).padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                source.title.ifBlank { source.body }.take(80),
                color = ink,
                fontFamily = typewriter,
                fontSize = 17.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text("Tap ideas to connect", color = ink, fontSize = 14.sp, lineHeight = 17.sp)
        }
        LabelButton("Done", "finish", onFinish, color = red, foreground = Color.White)
    }
}

@Composable
fun EmptyBoard(modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val compact = maxHeight < 255.dp
        val showSketch = maxHeight >= 158.dp
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 24.dp),
        ) {
            if (showSketch) EmptySketch(if (compact) 122.dp else 230.dp)
            Text(
                "Every investigation\nstarts with one idea.",
                color = cream,
                fontFamily = typewriter,
                fontSize = 20.sp,
                lineHeight = 26.sp,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun EmptySketch(width: Dp) {
    Canvas(Modifier.width(width).aspectRatio(230f / 142f)) {
        scale(size.width / 230f, pivot = Offset.Zero) {
            val thread = Color(0xffe64236)
            val corners = listOf(Offset(52f, 37f), Offset(167f, 20f), Offset(132f, 88f))
            val papers = listOf(paperColors[0], paperColors[3], cream)
            for (i in corners.indices) {
                val pin = corners[i]
                rotate(listOf(-11f, 9f, -4f)[i], pin) {
                    val origin = pin - Offset(37f, 11f)
                    val sheet = Size(74f, 63f)
                    drawRect(Color(0x55000000), origin + Offset(3f, 5f), sheet)
                    drawRect(papers[i], origin, sheet)
                    for (j in 0..2) {
                        val start = origin + Offset(10f, 26f + j * 9)
                        val end = start + Offset(if (j == 2) 34f else 51f, 0f)
                        drawLine(ink.copy(.38f), start, end, if (j == 0) 3.5f else 2f)
                    }
                }
            }
            for (i in corners.indices) {
                val from = corners[i]
                val to = corners[(i + 1) % corners.size]
                val path = Path().apply {
                    moveTo(from.x, from.y)
                    quadraticTo((from.x + to.x) / 2, (from.y + to.y) / 2 + 7f, to.x, to.y)
                }
                drawPath(path, thread, style = Stroke(2.6f))
            }
            for (pin in corners) drawPin(pin, 5.8f)
        }
    }
}
