package dev.catalyst.board

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
internal fun IdeaBoardPicker(
    boards: List<BoardSummary>,
    activeBoardId: Long,
    copyToBoard: Boolean,
    enabled: Boolean,
    onChooseBoard: (Long?, String?) -> Unit,
) {
    val current = boards.firstOrNull { it.id == activeBoardId }?.name ?: FIRST_BOARD
    var open by rememberSaveable { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    Row(
        Modifier.fillMaxWidth().testTag("chooseBoard").action({ focus.clearFocus(); open = true }, enabled)
            .heightIn(min = 56.dp).padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Symbol(Mark.Cluster, cream, 20.dp)
        Column(Modifier.weight(1f)) {
            Text("Add to a board", color = cream, fontWeight = FontWeight.SemiBold)
            Text(current, color = cream.copy(.72f), style = MaterialTheme.typography.bodyMedium,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Symbol(Mark.Next, cream, 18.dp)
    }
    if (!open || !enabled) return
    var name by rememberSaveable { mutableStateOf("") }
    var target by rememberSaveable { mutableStateOf<Long?>(null) }
    val trimmed = name.trim()
    val duplicate = current.equals(trimmed, true) || boards.any { it.name.equals(trimmed, true) }
    val canChoose = if (target != null) boards.any { it.id == target && it.id != activeBoardId }
        else trimmed.isNotEmpty() && !duplicate
    fun assign() {
        if (!canChoose) return
        open = false
        onChooseBoard(target, trimmed.ifEmpty { null })
    }
    AlertDialog(
        onDismissRequest = { open = false },
        title = { Text("Add to a board") },
        text = {
            val inputFocus = LocalFocusManager.current
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(if (copyToBoard) "The original and its connections stay on $current."
                    else "Currently on $current. Choose a board or create one.")
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        if (it.length <= MAX_BOARD_NAME) {
                            name = it
                            target = null
                        }
                    },
                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp).testTag("newBoardName"),
                    label = { Text("New board name") },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { assign() }),
                    singleLine = true,
                    isError = duplicate,
                    supportingText = if (duplicate) ({ Text("This name is already in use.") }) else null,
                )
                for (board in boards) {
                    if (board.id == activeBoardId) continue
                    val chosen = board.id == target
                    val colors = MaterialTheme.colorScheme
                    val tint by animateColorAsState(
                        if (chosen) colors.primary.copy(alpha = .12f) else Color.Transparent,
                        tween(160), label = "Selected board",
                    )
                    Row(
                        Modifier.fillMaxWidth().testTag("pickBoard${board.id}").semantics { selected = chosen }
                            .action({ inputFocus.clearFocus(); name = ""; target = board.id })
                            .background(tint, RoundedCornerShape(14.dp))
                            .heightIn(min = 48.dp).padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Symbol(Mark.Cluster, colors.onSurface, 20.dp)
                        Text(board.name, Modifier.weight(1f), color = colors.onSurface)
                        if (chosen) Symbol(Mark.Check, colors.primary) else Spacer(Modifier.width(24.dp))
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { assign() },
                enabled = canChoose,
                modifier = Modifier.testTag("assignBoard"),
            ) { Text(if (copyToBoard) "Add a copy" else if (target == null) "Create board" else "Add to board") }
        },
        dismissButton = { TextButton({ open = false }) { Text("Cancel") } },
    )
}
