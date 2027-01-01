package dev.catalyst.board

import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp

@Composable
internal fun ClusterPicker(current: String?, names: List<String>, choose: (String?) -> Unit) {
    var editing by rememberSaveable { mutableStateOf(false) }
    var input by rememberSaveable { mutableStateOf("") }
    val focus = LocalFocusManager.current
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("cluster")
        .action({ focus.clearFocus(); input = ""; editing = true }), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Symbol(Mark.Fit, cream.copy(.75f), 20.dp)
        Text(current?.let { "Group · $it" } ?: "Group on this board", color = cream.copy(.8f), modifier = Modifier.weight(1f),
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        Symbol(Mark.Next, cream, 18.dp)
    }
    if (!editing) return
    fun select(name: String?) {
        editing = false
        choose(name)
    }
    fun assign() {
        val name = input.trim()
        if (name.isNotEmpty()) select(names.find { it.equals(name, true) } ?: name)
    }
    AlertDialog(
        onDismissRequest = { editing = false },
        title = { Text("Group on this board") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Group related ideas in a named area on your board.")
                OutlinedTextField(input, { if (it.length <= MAX_CLUSTER) input = it },
                    Modifier.fillMaxWidth().padding(vertical = 12.dp).testTag("clusterName"),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { assign() }),
                    singleLine = true, label = { Text("New group name") })
                names.forEach { name ->
                    TextButton({ select(name) }, Modifier.fillMaxWidth()) {
                        Text(name, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurface)
                        if (current == name) Symbol(Mark.Check, MaterialTheme.colorScheme.primary)
                    }
                }
                if (current != null) TextButton({ select(null) }) { Text("Remove from group") }
            }
        },
        confirmButton = {
            Button(
                { assign() },
                Modifier.testTag("setCluster"), enabled = input.isNotBlank(),
            ) { Text("Assign") }
        },
        dismissButton = { TextButton({ editing = false }) { Text("Cancel") } },
    )
}

@Composable
internal fun ClusterRegions(ideas: List<Idea>, camera: State<Camera>, drag: State<PaperDrag?>) {
    val groups = remember(ideas) { ideas.filter { it.cluster != null }.groupBy { it.cluster!! } }
    if (groups.isEmpty()) return
    val resources = LocalResources.current
    val foreground = MaterialTheme.colorScheme.onBackground
    val label = remember(resources, foreground) { TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
        color = foreground.toArgb()
        typeface = resources.getFont(R.font.space_medium)
    } }
    Canvas(Modifier.fillMaxSize()) {
        val cam = camera.value
        val unit = density * cam.zoom
        val moving = drag.value
        label.textSize = (15 * unit).coerceIn(12.dp.toPx(), 22.dp.toPx())
        val labelSpace = maxOf(34 * unit, label.textSize * 1.7f)
        groups.forEach { (name, members) ->
            fun Idea.at() = if (id == moving?.id) position + moving.delta else position
            val left = members.minOf { it.at().x } - PAPER_WIDTH / 2 - 12
            val right = members.maxOf { it.at().x } + PAPER_WIDTH / 2 + 12
            val top = members.minOf { it.at().y } - PAPER_HEIGHT / 2 - labelSpace / unit
            val bottom = members.maxOf { it.at().y } + PAPER_HEIGHT / 2 + 12
            val start = center + (Offset(left, top) - cam.origin) * unit
            val area = Size((right - left) * unit, (bottom - top) * unit)
            if (start.x > size.width || start.y > size.height ||
                start.x + area.width < 0f || start.y + area.height < 0f) return@forEach
            val radius = CornerRadius(20 * unit)
            drawRoundRect(foreground.copy(.065f), start, area, radius)
            drawRoundRect(foreground.copy(.22f), start, area, radius, style = Stroke(unit))
            if (area.width < 42.dp.toPx() || start.y + labelSpace < 0f) return@forEach
            val text = TextUtils.ellipsize(name, label, area.width - 32 * unit, TextUtils.TruncateAt.END)
            val baseline = start.y + (labelSpace - label.ascent() - label.descent()) / 2
            drawContext.canvas.nativeCanvas.drawText(text.toString(), start.x + 16 * unit, baseline, label)
        }
    }
}
