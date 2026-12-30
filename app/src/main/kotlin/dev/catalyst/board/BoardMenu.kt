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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal enum class BoardTask(val title: String, val success: String) {
    Export("Export as PNG", "Board image saved."),
    Backup("Back up board", "Backup saved."),
    Restore("Restore backup", "Board restored."),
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
        AlertDialog(
            onDismissRequest = close,
            title = { Text("Board", fontWeight = FontWeight.SemiBold) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    val ideas = if (board.ideas.size == 1) "1 idea" else "${board.ideas.size} ideas"
                    val links = if (board.links.size == 1) "1 link" else "${board.links.size} links"
                    Text("$ideas  /  $links", color = MaterialTheme.colorScheme.onSurface.copy(.7f))
                    val groups = board.ideas.mapNotNull { it.cluster }.distinct().sorted()
                    if (groups.isNotEmpty()) {
                        Text("Zoom to cluster", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 16.dp))
                        groups.forEach { name ->
                            TextButton({ close(); model.focusCluster(name) }) { Text(name) }
                        }
                    }
                    HorizontalDivider(Modifier.padding(vertical = 12.dp))
                    for (task in BoardTask.entries) {
                        TextButton(
                            onClick = {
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
                            },
                            enabled = task == BoardTask.Restore || board.ideas.isNotEmpty(),
                            modifier = Modifier.testTag(task.name),
                        ) { Text(task.title, fontSize = 16.sp) }
                    }
                    Text("PNG shows the board as a picture. A backup includes full notes, photos and audio. Keep the ZIP private. It isn’t encrypted.")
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
