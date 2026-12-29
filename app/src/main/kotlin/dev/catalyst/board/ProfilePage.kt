package dev.catalyst.board

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import androidx.core.graphics.withScale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun ProfilePage(boards: List<BoardSummary>, checkUpdates: () -> Unit, modifier: Modifier,
                         scroll: LazyListState, open: (Long, Long?) -> Unit) {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("profile", Context.MODE_PRIVATE) }
    var name by remember(prefs) { mutableStateOf(prefs.getString("name", "").orEmpty()) }
    var editing by rememberSaveable { mutableStateOf(false) }
    if (editing) {
        var draft by rememberSaveable { mutableStateOf(name) }
        AlertDialog(onDismissRequest = { editing = false }, title = { Text("Profile name") },
            text = {
                OutlinedTextField(draft, { if (it.length <= 32) draft = it.replace(Regex("[\\r\\n]"), " ") },
                    modifier = Modifier.testTag("profileName"), label = { Text("Display name") },
                    singleLine = true, supportingText = { Text("Shown on shared cards. Leave blank to hide it.") })
            },
            confirmButton = {
                TextButton({
                    name = draft.trim()
                    prefs.edit { putString("name", name) }
                    editing = false
                }, modifier = Modifier.testTag("saveProfileName")) { Text("Save") }
            },
            dismissButton = { TextButton({ editing = false }) { Text("Cancel") } })
    }
    val card = remember(boards, context) { ProfileCard(context, boards) }
    val scope = rememberCoroutineScope()
    var sharing by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
    LazyColumn(modifier.widthIn(max = 490.dp).fillMaxWidth().padding(horizontal = 20.dp),
        state = scroll, verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 10.dp)) {
        item {
            PageTitle("Profile") {
                LabelButton("Share PNG", "shareProfile", {
                    sharing = true
                    failed = false
                    scope.launch {
                        try {
                            val uri = withContext(Dispatchers.IO) { profilePng(context, boards, name) }
                            val send = Intent(Intent.ACTION_SEND).setType("image/png")
                                .putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            context.startActivity(Intent.createChooser(send, "Share profile"))
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            failed = true
                        } finally {
                            sharing = false
                        }
                    }
                }, Mark.Share, enabled = !sharing, color = ink, foreground = cream)
            }
            if (failed) Text("Couldn’t share the profile. Try again.", color = red)
            Canvas(Modifier.fillMaxWidth().aspectRatio(CARD_W.toFloat() / CARD_H)
                .clip(RoundedCornerShape(26.dp)).testTag("profileMap")
                .semantics {
                    contentDescription = (if (name.isBlank()) "" else "$name. ") +
                        "Catalyst. Ideas ${card.ideas}, boards ${card.count}, links ${card.links}"
                }
                .pointerInput(card) {
                    detectTapGestures { tap ->
                        val location = tap * (CARD_W.toFloat() / size.width)
                        val closest = card.graph.points.minByOrNull { (it.onCard - location).getDistanceSquared() }
                            ?: return@detectTapGestures
                        val delta = location - closest.onCard
                        if (delta.getDistance() <= 68 || (delta.y in 32f..96f && kotlin.math.abs(delta.x) < 120)) {
                            open(closest.board.id, closest.idea?.id)
                        }
                    }
                }) {
                drawIntoCanvas { canvas ->
                    canvas.nativeCanvas.withScale(size.width / CARD_W, size.height / CARD_H, 0f, 0f) {
                        card.draw(this, labels = true, displayName = name)
                    }
                }
            }
            Row(Modifier.fillMaxWidth().testTag("editProfileName").action({ editing = true }, !sharing)
                .heightIn(min = 48.dp).padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Symbol(Mark.Edit, red, 18.dp)
                Text(if (name.isBlank()) "Add profile name" else "Edit profile name",
                    color = ink, fontWeight = FontWeight.SemiBold)
            }
        }
        item {
            Row(Modifier.fillMaxWidth().paper(cream).testTag("checkUpdates").action(checkUpdates).padding(16.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Symbol(Mark.Update, ink, 20.dp)
                Text("Check for updates", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                Text("v$version", color = ink.copy(.7f), fontSize = 14.sp)
            }
        }
        item {
            val openRepository = rememberOpenRepository()
            Row(Modifier.fillMaxWidth().paper(cream).testTag("github").action(openRepository).padding(16.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Symbol(Mark.Star, red, 20.dp)
                Text("Star Catalyst on GitHub", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                Symbol(Mark.Next, ink, 18.dp)
            }
        }
        if (boards.isNotEmpty()) {
            item { Text("Jump to a board", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = ink) }
            items(boards, key = { it.id }) { board ->
                Row(Modifier.fillMaxWidth().paper(cream).action({ open(board.id, null) }).padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Symbol(Mark.Cluster, red, 20.dp)
                    Text(board.name, Modifier.weight(1f), fontWeight = FontWeight.SemiBold,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(board.ideas.size.toString(), color = ink.copy(.7f))
                    Symbol(Mark.Next, ink, 18.dp)
                }
            }
        }
    }
}
