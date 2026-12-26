package dev.catalyst.board

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal enum class Page(val mark: Mark) {
    Canvas(Mark.Canvas), Boards(Mark.Cluster), Profile(Mark.Profile)
}

@Composable
internal fun NavigationPill(page: Page, enabled: Boolean, add: () -> Unit, select: (Page) -> Unit) {
    Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp).widthIn(max = 420.dp).fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).shadow(6.dp, CircleShape).background(ink).padding(5.dp).selectableGroup()) {
            for (tab in Page.entries) {
                val active = page == tab
                val fill by animateColorAsState(if (active) cream else Color.Transparent, label = "Tab")
                Column(Modifier.weight(1f).clip(CircleShape).background(fill)
                    .testTag("tab${tab.name}").selectable(active, enabled, Role.Tab) { select(tab) }
                    .heightIn(min = 56.dp).padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center) {
                    Symbol(tab.mark, if (active) red else cream, 20.dp)
                    Text(tab.name, color = if (active) ink else cream, fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp, lineHeight = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        if (page == Page.Canvas) {
            Box(Modifier.size(62.dp).testTag("add").semantics { contentDescription = "Add idea" }
                .action(add, enabled).shadow(5.dp, CircleShape).background(red), contentAlignment = Alignment.Center) {
                Symbol(Mark.Plus, Color.White, 30.dp)
            }
        }
    }
}

@Composable
internal fun PageTitle(label: String, action: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f).semantics { heading() }, color = ink,
            fontSize = 34.sp, lineHeight = 39.sp, fontWeight = FontWeight.Bold)
        action()
    }
}

@Composable
internal fun BoardsPage(boards: List<BoardSummary>, active: Long, modifier: Modifier,
                        create: (String) -> Unit, open: (Long) -> Unit) {
    var creating by rememberSaveable { mutableStateOf(false) }
    Column(modifier.widthIn(max = 800.dp).fillMaxWidth().padding(horizontal = 20.dp)) {
        PageTitle("Boards") {
            if (boards.isNotEmpty()) CreateButton { creating = true }
        }
        if (boards.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(Modifier.background(field, RoundedCornerShape(24.dp)).padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Symbol(Mark.Cluster, red, 48.dp)
                    Text("You don’t have any boards yet.", fontSize = 22.sp, lineHeight = 28.sp,
                        fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                    CreateButton { creating = true }
                }
            }
        } else {
            LazyVerticalGrid(GridCells.Adaptive(152.dp), contentPadding = PaddingValues(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(boards, key = { it.id }) { board ->
                    val selected = active == board.id
                    val fg = if (selected) cream else ink
                    Column(Modifier.testTag("board${board.id}").semantics { this.selected = selected }
                        .action({ open(board.id) }).paper(if (selected) ink else cream).padding(14.dp)) {
                        BoardMiniMap(board, fg)
                        Text(board.name, maxLines = 2, overflow = TextOverflow.Ellipsis, color = fg,
                            fontWeight = FontWeight.Bold, fontSize = 19.sp, lineHeight = 23.sp)
                        val count = board.ideas.size
                        Text(if (count == 1) "1 idea" else "$count ideas", color = fg.copy(.72f), fontSize = 14.sp)
                    }
                }
            }
        }
    }
    if (creating) {
        var name by rememberSaveable { mutableStateOf("") }
        val duplicate = boards.any { it.name.equals(name.trim(), ignoreCase = true) }
        AlertDialog(onDismissRequest = { creating = false }, title = { Text("New board") },
            text = {
                OutlinedTextField(name, { if (it.length <= MAX_BOARD_NAME) name = it },
                    modifier = Modifier.testTag("boardName"), label = { Text("Board name") },
                    singleLine = true, isError = duplicate,
                    supportingText = { if (duplicate) Text("This name is already in use.") })
            },
            confirmButton = {
                TextButton({ creating = false; create(name.trim()) }, enabled = name.isNotBlank() && !duplicate,
                    modifier = Modifier.testTag("confirmCreate")) { Text("Create") }
            },
            dismissButton = { TextButton({ creating = false }) { Text("Cancel") } })
    }
}

@Composable
private fun CreateButton(onClick: () -> Unit) {
    LabelButton("Create", "createBoard", onClick, Mark.Plus, color = ink, foreground = cream)
}
