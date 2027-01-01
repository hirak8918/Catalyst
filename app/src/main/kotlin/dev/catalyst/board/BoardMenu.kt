package dev.catalyst.board

import android.content.ActivityNotFoundException
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal enum class BoardTask(val title: String, val success: String, val mark: Mark, val detail: String) {
    Export("Export as PNG", "Board image saved.", Mark.Photo, "Save the whole canvas as an image."),
    Backup("Back up board", "Backup saved.", Mark.Share, "Includes notes and media. Keep the unencrypted ZIP private."),
    Restore("Restore backup", "Board restored.", Mark.Update, "Replace this board from a ZIP."),
}

@Composable
internal fun BoardMenu(model: BoardViewModel, board: Board, visible: Boolean, close: () -> Unit) {
    val context = LocalContext.current
    var pending by rememberSaveable { mutableStateOf<Uri?>(null) }
    fun send(task: BoardTask, uri: Uri?) {
        if (uri != null) model.transfer(context.applicationContext, task, uri)
    }
    val export = rememberLauncherForActivityResult(CreateDocument("image/png")) { send(BoardTask.Export, it) }
    val backup = rememberLauncherForActivityResult(CreateDocument("application/zip")) { send(BoardTask.Backup, it) }
    val restore = rememberLauncherForActivityResult(OpenDocument()) { pending = it }
    if (visible) {
        val colors = MaterialTheme.colorScheme
        val groups = remember(board.ideas) { board.ideas.mapNotNull { it.cluster }.distinct().sorted() }
        fun launch(task: BoardTask) {
            close()
            try {
                when (task) {
                    BoardTask.Export -> export.launch("Catalyst.png")
                    BoardTask.Backup -> backup.launch("Catalyst-backup.zip")
                    BoardTask.Restore -> restore.launch(arrayOf("*/*"))
                }
            } catch (_: ActivityNotFoundException) {
                Toast.makeText(context, "No file picker available.", Toast.LENGTH_LONG).show()
            }
        }
        AlertDialog(
            onDismissRequest = close,
            title = {
                Text(model.activeBoardName ?: "Board", fontWeight = FontWeight.SemiBold,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
            },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    val ideas = if (board.ideas.size == 1) "1 idea" else "${board.ideas.size} ideas"
                    val links = if (board.links.size == 1) "1 link" else "${board.links.size} links"
                    Text("$ideas  ·  $links", color = colors.onSurfaceVariant, modifier = Modifier.padding(bottom = 8.dp))
                    for (task in BoardTask.entries) {
                        val enabled = task == BoardTask.Restore || board.ideas.isNotEmpty()
                        Row(Modifier.fillMaxWidth().testTag(task.name).action({ launch(task) }, enabled)
                            .padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Symbol(task.mark, colors.primary, 22.dp)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(task.title, color = colors.onSurface, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                                Text(task.detail, color = colors.onSurfaceVariant)
                            }
                        }
                    }
                    if (groups.isNotEmpty()) {
                        HorizontalDivider(Modifier.padding(vertical = 12.dp))
                        Text("Zoom to group", fontWeight = FontWeight.SemiBold)
                        groups.forEach { name ->
                            Row(Modifier.fillMaxWidth().action({ close(); model.focusCluster(name) })
                                .heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(name, color = colors.onSurface, modifier = Modifier.weight(1f))
                                Symbol(Mark.Next, colors.primary, 18.dp)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(close) { Text("Close") } },
        )
    }
    pending?.let { uri ->
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text("Replace this board?") },
            text = { Text("Restoring replaces your current ideas, links and attachments. Back up this board first if you want to keep it.") },
            confirmButton = {
                TextButton({ pending = null; send(BoardTask.Restore, uri) }) { Text("Replace board") }
            },
            dismissButton = { TextButton({ pending = null }) { Text("Cancel") } },
        )
    }
    if (model.busy && model.error == null) {
        AlertDialog(onDismissRequest = {}, title = { Text("Working on your file…") },
            text = { LinearProgressIndicator() }, confirmButton = {})
    }
    model.fileMessage?.let { message ->
        AlertDialog(onDismissRequest = model::dismissMessage, text = { Text(message) },
            confirmButton = { TextButton(model::dismissMessage) { Text("OK") } })
    }
}
