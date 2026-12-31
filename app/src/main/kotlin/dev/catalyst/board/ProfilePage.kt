package dev.catalyst.board

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Button
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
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
import kotlinx.coroutines.withContext

@Composable
internal fun ProfilePage(boards: List<BoardSummary>, checkUpdates: () -> Unit, modifier: Modifier,
                         scroll: LazyListState, dark: Boolean, toggleDark: () -> Unit,
                         findIdea: () -> Unit, inviteBlocked: Boolean, showInvite: Boolean,
                         open: (Long, Long?) -> Unit) {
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
    var preview by rememberSaveable { mutableStateOf(false) }
    if (preview && !editing) SharePreview(boards, name, edit = { editing = true }) { preview = false }
    StarPrompt(blocked = !showInvite || inviteBlocked || editing || preview)
    val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
    val colors = MaterialTheme.colorScheme
    val recent = remember(boards) { boards.sortedByDescending { it.updatedAt }.take(3) }
    LazyColumn(modifier.testTag("profileList").widthIn(max = 490.dp).fillMaxWidth().padding(horizontal = 20.dp),
        state = scroll, verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 10.dp)) {
        item {
            PageTitle("Profile") {
                LabelButton("Share card", "shareProfile", { preview = true }, Mark.Share,
                    color = colors.onSurface, foreground = colors.surface)
            }
            Row(Modifier.fillMaxWidth().testTag("editProfileName").paper(colors.surface)
                .action({ editing = true }).padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(40.dp).background(colors.primary, CircleShape), contentAlignment = Alignment.Center) {
                    Symbol(if (name.isBlank()) Mark.Plus else Mark.Edit, colors.onPrimary, 22.dp)
                }
                Column(Modifier.weight(1f)) {
                    Text(if (name.isBlank()) "Add name" else "Edit name", color = colors.onSurface,
                        fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Text(if (name.isBlank()) "Show your name on shared cards" else name,
                        color = colors.onSurface.copy(.75f), fontSize = 14.sp, lineHeight = 18.sp,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Symbol(Mark.Next, colors.onSurface, 18.dp)
            }
        }
        item { InteractiveMap(card, name, open) }
        item {
            Row(Modifier.fillMaxWidth().paper(colors.surface).testTag("findIdea").action(findIdea)
                .heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Symbol(Mark.Search, colors.primary, 20.dp)
                Text("Find an idea", color = colors.onSurface, fontWeight = FontWeight.SemiBold)
            }
        }
        if (recent.isNotEmpty()) {
            item {
                Text("Recent boards", Modifier.padding(top = 6.dp).semantics { heading() },
                    fontSize = 20.sp, fontWeight = FontWeight.Bold, color = colors.onBackground)
            }
            items(recent, key = { it.id }) { board ->
                Row(Modifier.fillMaxWidth().paper(colors.surface).action({ open(board.id, null) }).padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Symbol(Mark.Cluster, colors.primary, 20.dp)
                    Text(board.name, Modifier.weight(1f), fontWeight = FontWeight.SemiBold, color = colors.onSurface,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(board.ideas.size.toString(), color = colors.onSurface.copy(.75f))
                    Symbol(Mark.Next, colors.onSurface, 18.dp)
                }
            }
        }
        item {
            Text("Settings", Modifier.padding(top = 6.dp).semantics { heading() },
                fontSize = 20.sp, fontWeight = FontWeight.Bold, color = colors.onBackground)
        }
        item {
            Row(Modifier.fillMaxWidth().paper(colors.surface).testTag("darkMode")
                .toggleable(dark, role = Role.Switch) { toggleDark() }.padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Dark mode", Modifier.weight(1f), color = colors.onSurface, fontWeight = FontWeight.SemiBold)
                Switch(checked = dark, onCheckedChange = null)
            }
        }
        item {
            Row(Modifier.fillMaxWidth().paper(colors.surface).testTag("checkUpdates").action(checkUpdates).padding(16.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Symbol(Mark.Update, colors.onSurface, 20.dp)
                Text("Check for updates", Modifier.weight(1f), color = colors.onSurface, fontWeight = FontWeight.SemiBold)
                Text("v$version", color = colors.onSurface.copy(.75f), fontSize = 14.sp)
            }
        }
        item { RepositoryLink() }
    }
}

@Composable
private fun InteractiveMap(card: ProfileCard, name: String, open: (Long, Long?) -> Unit) {
    var view by remember(card) { mutableStateOf(MapView()) }
    var unit by remember { mutableFloatStateOf(1f) }
    val transform = rememberTransformableState { zoom, pan, _ -> view = view.move(zoom, pan / unit) }
    val currentOpen by rememberUpdatedState(open)
    val colors = MaterialTheme.colorScheme
    Canvas(Modifier.fillMaxWidth().aspectRatio(CARD_W.toFloat() / CARD_H)
        .clip(RoundedCornerShape(26.dp)).testTag("profileMap")
        .onSizeChanged { unit = it.width.coerceAtLeast(1).toFloat() / CARD_W }
        .semantics {
            contentDescription = (if (name.isBlank()) "" else "$name. ") +
                "Catalyst. Ideas ${card.ideas}, boards ${card.count}, links ${card.links}"
        }
        .transformable(state = transform, canPan = { view.zoom > 1f })
        .pointerInput(card) {
            detectTapGestures { tap ->
                val location = tap / unit
                if (location.y !in 165f..966f) return@detectTapGestures
                val radius = 24.dp.toPx() / unit
                val closest = card.graph.points.minByOrNull {
                    (view.project(it.position) - location).getDistanceSquared()
                } ?: return@detectTapGestures
                val delta = location - view.project(closest.position)
                if (delta.getDistance() <= radius || (delta.y in 32f..96f && kotlin.math.abs(delta.x) < 120)) {
                    currentOpen(closest.board.id, closest.idea?.id)
                }
            }
        }) {
        drawIntoCanvas { canvas ->
            canvas.nativeCanvas.withScale(unit, unit, 0f, 0f) {
                card.draw(this, labels = true, displayName = name, view = view)
            }
        }
    }
    if (card.ideas > 0) {
        if (view.zoom > 1f) {
            TextButton({ view = MapView() }, Modifier.testTag("resetMap")) { Text("Reset map") }
        } else {
            Text("Tap a dot to open · Pinch to zoom", Modifier.fillMaxWidth().padding(top = 8.dp),
                color = colors.onBackground.copy(.76f), fontSize = 14.sp, lineHeight = 19.sp)
        }
    }
}

@Composable
private fun SharePreview(boards: List<BoardSummary>, name: String, edit: () -> Unit, close: () -> Unit) {
    val context = LocalContext.current
    var preview by remember { mutableStateOf<Pair<Uri, ImageBitmap>?>(null) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(boards, name) {
        try {
            preview = withContext(Dispatchers.IO) {
                val uri = profilePng(context, boards, name)
                val bitmap = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                uri to checkNotNull(bitmap).asImageBitmap()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            failed = true
        }
    }
    AlertDialog(onDismissRequest = close, title = { Text("Share card") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TextButton(edit, Modifier.testTag("editShareName")) {
                    Symbol(if (name.isBlank()) Mark.Plus else Mark.Edit, size = 18.dp)
                    Spacer(Modifier.width(6.dp))
                    Text(if (name.isBlank()) "Add name" else "Edit name")
                }
                val bitmap = preview?.second
                if (bitmap != null) Image(bitmap, "Shared profile card", Modifier.fillMaxWidth()
                    .aspectRatio(CARD_W.toFloat() / CARD_H).testTag("sharePreview"))
                else if (!failed) Text("Preparing card…")
                if (failed) Text("Couldn’t share the card. Try again.", color = MaterialTheme.colorScheme.error)
                Text(if (name.isBlank()) "Only your map and totals are shared. Board names and idea titles stay private."
                    else "Only your display name, map and totals are shared. Board names and idea titles stay private.")
            }
        },
        confirmButton = {
            Button({
                val uri = preview?.first ?: return@Button
                try {
                    val send = Intent(Intent.ACTION_SEND).setType("image/png")
                        .putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    context.startActivity(Intent.createChooser(send, "Share profile"))
                    close()
                } catch (_: RuntimeException) {
                    failed = true
                }
            }, Modifier.testTag("confirmShare"), enabled = preview != null) { Text("Share PNG") }
        },
        dismissButton = { TextButton(close) { Text("Cancel") } })
}
