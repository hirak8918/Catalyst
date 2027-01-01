package dev.catalyst.board

import android.text.format.DateUtils
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlinx.coroutines.delay

internal enum class Page(val mark: Mark) {
    Canvas(Mark.Canvas), Boards(Mark.Cluster), Profile(Mark.Profile)
}

@Composable
internal fun AddIdeaButton(enabled: Boolean, add: () -> Unit) {
    Box(Modifier.size(56.dp).testTag("add").semantics { contentDescription = "Add idea" }
        .action(add, enabled).shadow(4.dp, CircleShape).background(red), contentAlignment = Alignment.Center) {
        Symbol(Mark.Plus, Color.White, 28.dp)
    }
}

@Composable
internal fun NavigationPill(page: Page, enabled: Boolean, select: (Page) -> Unit) {
    val position = animateFloatAsState(page.ordinal.toFloat(),
        spring(dampingRatio = 1f, stiffness = 680f, visibilityThreshold = .002f), label = "Selected tab")
    Box(Modifier.padding(horizontal = 16.dp, vertical = 12.dp).widthIn(max = 348.dp).fillMaxWidth()
        .shadow(6.dp, CircleShape).background(ink).padding(5.dp).selectableGroup()) {
        Row(Modifier.fillMaxWidth()) {
            for (tab in Page.entries) {
                TabLabel(tab, false, position, Modifier.weight(1f).clip(CircleShape)
                    .testTag("tab${tab.name}").selectable(page == tab, enabled, Role.Tab) { select(tab) })
            }
        }
        // Clip a second, purely visual row so labels stay legible halfway between tabs.
        // Read the animation only while drawing. The tab geometry and hit targets never move.
        Row(Modifier.matchParentSize().clearAndSetSemantics {}.graphicsLayer().drawWithCache {
            val slot = size.width / Page.entries.size
            val window = Path()
            val radius = CornerRadius(size.height / 2)
            onDrawWithContent {
                val left = if (layoutDirection == LayoutDirection.Ltr) slot * position.value
                    else size.width - slot * (position.value + 1)
                window.rewind()
                window.addRoundRect(RoundRect(left, 0f, left + slot, size.height, radius))
                clipPath(window) {
                    drawRect(cream)
                    this@onDrawWithContent.drawContent()
                }
            }
        }) {
            for (tab in Page.entries) TabLabel(tab, true, position, Modifier.weight(1f))
        }
    }
}

@Composable
private fun TabLabel(tab: Page, active: Boolean, position: State<Float>, modifier: Modifier) {
    Column(modifier.heightIn(min = 56.dp).padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        // Both clipped layers follow the indicator without changing tab hit targets.
        Symbol(tab.mark, if (active) red else cream, 20.dp, Modifier.graphicsLayer {
            val amount = 1f - abs(position.value - tab.ordinal).coerceAtMost(1f)
            translationY = -1.dp.toPx() * amount
            scaleX = 1f + .12f * amount
            scaleY = scaleX
        })
        Text(tab.name, color = if (active) ink else cream, fontWeight = FontWeight.SemiBold,
            fontSize = 13.sp, lineHeight = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun PageTitle(label: String, action: @Composable () -> Unit) {
    val color = MaterialTheme.colorScheme.onBackground
    val title: @Composable () -> Unit = {
        Text(label, Modifier.semantics { heading() }, color = color,
            fontSize = 34.sp, lineHeight = 39.sp, fontWeight = FontWeight.Bold)
    }
    val header = Modifier.fillMaxWidth().padding(vertical = 12.dp)
    if (LocalDensity.current.fontScale > 1.25f) {
        Column(header, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            title()
            action()
        }
    } else {
        Row(header, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            title()
            action()
        }
    }
}

@Composable
internal fun BoardsPage(boards: List<BoardSummary>, active: Long, modifier: Modifier,
                        scroll: LazyGridState, create: (String) -> Unit, open: (Long) -> Unit) {
    var creating by rememberSaveable { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Column(modifier.widthIn(max = 800.dp).fillMaxWidth().padding(horizontal = 20.dp)) {
        PageTitle("Boards") {
            if (boards.isNotEmpty()) CreateButton { creating = true }
        }
        if (boards.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(Modifier.background(colors.background, RoundedCornerShape(24.dp)).padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Symbol(Mark.Cluster, colors.primary, 48.dp)
                    Text("You don’t have any boards yet.", color = colors.onBackground, fontSize = 22.sp, lineHeight = 28.sp,
                        fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                    CreateButton { creating = true }
                }
            }
        } else {
            val recent = remember(boards) { boards.sortedByDescending { it.updatedAt } }
            val now by produceState(System.currentTimeMillis(), recent) {
                while (true) {
                    value = System.currentTimeMillis()
                    delay(DateUtils.MINUTE_IN_MILLIS)
                }
            }
            val cell = if (LocalDensity.current.fontScale > 1.25f) 240.dp else 152.dp
            LazyVerticalGrid(GridCells.Adaptive(cell), state = scroll, contentPadding = PaddingValues(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(recent, key = { it.id }) { board ->
                    val selected = active == board.id
                    val fg = if (selected) colors.surface else colors.onSurface
                    Column(Modifier.testTag("board${board.id}").semantics { this.selected = selected }
                        .action({ open(board.id) }).paper(if (selected) colors.onSurface else colors.surface).padding(14.dp)) {
                        if (selected) Row(Modifier.heightIn(min = 24.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Symbol(Mark.Check, fg, 16.dp)
                            Text("Current", fontSize = 13.sp, color = fg, fontWeight = FontWeight.SemiBold)
                        } else Spacer(Modifier.height(24.dp))
                        BoardMiniMap(board, fg)
                        Text(board.name, maxLines = 2, overflow = TextOverflow.Ellipsis, color = fg,
                            fontWeight = FontWeight.Bold, fontSize = 19.sp, lineHeight = 23.sp)
                        val count = board.ideas.size
                        Text(if (count == 1) "1 idea" else "$count ideas", color = fg.copy(.72f), fontSize = 14.sp)
                        val updated = board.updatedAt
                        val time = when {
                            updated <= 0 -> ""
                            now - updated < DateUtils.MINUTE_IN_MILLIS -> "Just now"
                            else -> DateUtils.getRelativeTimeSpanString(updated, now, DateUtils.MINUTE_IN_MILLIS).toString()
                        }
                        Text(time, color = fg.copy(.78f), fontSize = 13.sp, lineHeight = 18.sp)
                    }
                }
            }
        }
    }
    if (creating) {
        var name by rememberSaveable { mutableStateOf("") }
        val duplicate = boards.any { it.name.equals(name.trim(), ignoreCase = true) }
        val valid = name.isNotBlank() && !duplicate
        fun submit() {
            if (!valid) return
            creating = false
            create(name.trim())
        }
        AlertDialog(onDismissRequest = { creating = false }, title = { Text("New board") },
            text = {
                val field = remember { FocusRequester() }
                LaunchedEffect(field) { field.requestFocus() }
                OutlinedTextField(name, { if (it.length <= MAX_BOARD_NAME) name = it },
                    modifier = Modifier.fillMaxWidth().testTag("boardName").focusRequester(field), label = { Text("Board name") },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    singleLine = true, isError = duplicate,
                    supportingText = if (duplicate) ({ Text("This name is already in use.") }) else null)
            },
            confirmButton = {
                Button({ submit() }, enabled = valid,
                    modifier = Modifier.testTag("confirmCreate")) { Text("Create") }
            },
            dismissButton = { TextButton({ creating = false }) { Text("Cancel") } })
    }
}

@Composable
private fun CreateButton(onClick: () -> Unit) {
    LabelButton("Create", "createBoard", onClick, Mark.Plus, color = MaterialTheme.colorScheme.onSurface,
        foreground = MaterialTheme.colorScheme.surface)
}
