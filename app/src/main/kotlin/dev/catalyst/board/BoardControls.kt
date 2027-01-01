package dev.catalyst.board

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.res.painterResource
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
    Edit("M4 16L17 3L21 7L8 20L3 21Z M14 6L18 10"),
    Canvas("M3 4H14V15H3Z M18 9H21V20H10V19 M6 8H11 M6 11H9"),
    Profile("M16 7 A4 4 0 1 1 8 7 A4 4 0 1 1 16 7 M4 21V19Q4 14 12 14Q20 14 20 19V21Z"),
    Share("M4 14V20H20V14 M12 15V3 M7 8L12 3L17 8"),
    Update("M3 10 A9 9 0 1 1 5 18 M3 4V10H9"),
    Star("M12 2L15 8.5L22 9.3L16.8 14.2L18.2 21.5L12 18L5.8 21.5L7.2 14.2L2 9.3L9 8.5Z"),
    Photo("M3 4H21V20H3Z M3 16L8 11L13 16L16 13L21 18 M17 9A1.5 1.5 0 1 1 14 9A1.5 1.5 0 1 1 17 9"),
    Mic("M9 5A3 3 0 0 1 15 5V11A3 3 0 0 1 9 11Z M5 10V11A7 7 0 0 0 19 11V10 M12 18V22"),
    Play("M6 4L20 12L6 20Z"),
    Stop("M5 5H19V19H5Z"),
    Menu("M4 7H20M4 12H20M4 17H20"),
    Cluster("M3 3H10V10H3Z M14 3H21V10H14Z M3 14H10V21H3Z M14 14H21V21H14Z"),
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
internal fun Symbol(mark: Mark, color: Color = LocalContentColor.current, size: Dp = 24.dp, modifier: Modifier = Modifier) {
    val path = remember(mark) { PathParser().parsePathString(mark.commands).toPath() }
    Canvas(modifier.size(size)) {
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
        tween(if (pressed) 75 else 165, easing = snap),
        label = "Press",
    )
    val opacity by animateFloatAsState(if (enabled) 1f else .45f, tween(160), label = "Enabled")
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
        alpha = opacity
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
    color: Color = cream,
    foreground: Color = ink,
    large: Boolean = false,
) {
    val shape = RoundedCornerShape(50)
    Row(
        Modifier
            .testTag(tag)
            .heightIn(min = if (large) 58.dp else 48.dp)
            .action(onClick, enabled)
            .background(color, shape)
            .border(1.dp, ink.copy(.12f), shape)
            .padding(horizontal = if (large) 28.dp else 13.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (large) 10.dp else 6.dp),
    ) {
        if (mark != null) Symbol(mark, foreground, if (large) 25.dp else 20.dp)
        Text(label, color = foreground, fontWeight = FontWeight.SemiBold, fontSize = if (large) 18.sp else 16.sp)
    }
}

@Composable
fun BoardHeader(name: String?, onSearch: () -> Unit, onOverview: () -> Unit, onMenu: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().background(colors.background).padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(painterResource(R.drawable.ivory_fold), null, Modifier.size(26.dp), colorFilter = ColorFilter.tint(colors.onBackground))
        Text(
            name ?: "CATALYST",
            modifier = Modifier.weight(1f).padding(start = 8.dp).semantics { heading() },
            color = colors.onBackground,
            fontWeight = FontWeight.Bold,
            fontSize = if (name == null) 23.sp else 21.sp,
            overflow = TextOverflow.Ellipsis,
            maxLines = 1,
        )
        MarkButton(Mark.Fit, "Board overview", "overview", onOverview, colors.onBackground)
        MarkButton(Mark.Search, "Search ideas", "search", onSearch, colors.onBackground)
        MarkButton(Mark.Menu, "Board and files", "menu", onMenu, colors.onBackground)
    }
}

@Composable
fun ConnectBar(source: Idea, onFinish: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier.padding(horizontal = 12.dp).widthIn(max = 520.dp).fillMaxWidth()
            .paper(colors.surface).padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                source.displayName.take(80),
                color = colors.onSurface,
                fontWeight = FontWeight.SemiBold,
                fontSize = 17.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text("Tap ideas to connect", color = colors.onSurface, fontSize = 14.sp, lineHeight = 17.sp)
        }
        LabelButton("Done", "finish", onFinish, color = red, foreground = Color.White)
    }
}

@Composable
fun EmptyBoard(onAdd: (Capture) -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Box(modifier.fillMaxSize().padding(horizontal = 20.dp), contentAlignment = Alignment.Center) {
        Column(
            Modifier.widthIn(max = 370.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                .background(colors.surface, RoundedCornerShape(24.dp))
                .border(1.dp, colors.onSurface.copy(.12f), RoundedCornerShape(24.dp)).padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("Add your first idea", Modifier.semantics { heading() }, color = colors.onSurface,
                fontWeight = FontWeight.Bold, fontSize = 25.sp, lineHeight = 31.sp, textAlign = TextAlign.Center)
            CaptureButton(Modifier.fillMaxWidth(), Capture.Text, Mark.Edit, "Write an idea", onAdd)
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                if (maxWidth < 224.dp * LocalDensity.current.fontScale) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        CaptureButton(Modifier.fillMaxWidth(), Capture.Photo, Mark.Photo, "Photo", onAdd)
                        CaptureButton(Modifier.fillMaxWidth(), Capture.Voice, Mark.Mic, "Voice", onAdd)
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CaptureButton(Modifier.weight(1f), Capture.Photo, Mark.Photo, "Photo", onAdd)
                        CaptureButton(Modifier.weight(1f), Capture.Voice, Mark.Mic, "Voice", onAdd)
                    }
                }
            }
        }
    }
}

@Composable
private fun CaptureButton(modifier: Modifier, mode: Capture, mark: Mark, label: String, onAdd: (Capture) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val primary = mode == Capture.Text
    val foreground = if (primary) colors.onPrimary else colors.onSurface
    Row(modifier.heightIn(min = 52.dp).testTag(if (primary) "emptyWrite" else "empty$mode")
        .action({ onAdd(mode) })
        .background(if (primary) colors.primary else foreground.copy(.07f), RoundedCornerShape(26.dp))
        .padding(vertical = 10.dp, horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically) {
        Symbol(mark, foreground, 20.dp)
        Text(label, color = foreground, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
    }
}
