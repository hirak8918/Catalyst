package dev.catalyst.board

import android.Manifest
import android.content.ActivityNotFoundException
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.LifecycleResumeEffect
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
internal fun MediaEditor(idea: Idea, onChange: (Idea) -> Unit) = key(idea.id) {
    val context = LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current
    val current by rememberUpdatedState(idea)
    val update by rememberUpdatedState(onChange)
    fun message(text: String) = Toast.makeText(context, text, Toast.LENGTH_LONG).show()
    val session = remember {
        VoiceSession(context, { name -> update(current.copy(voice = name)) }, ::message)
    }
    LifecycleResumeEffect(session) { onPauseOrDispose { session.stop() } }
    val microphone = rememberLauncherForActivityResult(RequestPermission()) { granted ->
        if (granted) session.record() else message("Allow microphone access to record a voice note.")
    }
    var pending by rememberSaveable { mutableStateOf<Uri?>(null) }
    var preview by rememberSaveable { mutableStateOf(false) }
    var removeVoice by rememberSaveable { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(PickVisualMedia()) { pending = it }
    val picked = pending
    if (picked != null) {
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text("Adding photo…") },
            confirmButton = { TextButton(onClick = { pending = null }) { Text("Cancel") } },
        )
        LaunchedEffect(picked) {
            try {
                val name = withContext(Dispatchers.IO) { importPhoto(context, picked) }
                update(current.copy(photo = name))
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                message("Couldn’t import this photo. Try another image under 64 MB.")
            }
            pending = null
        }
    }
    fun pick() {
        session.stop()
        keyboard?.hide()
        try {
            picker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
        } catch (_: ActivityNotFoundException) {
            message("No photo picker available on this device.")
        }
    }

    Row(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val photo = idea.photo
        MediaButton(
            Modifier.weight(1f), "photo", Mark.Photo, if (photo == null) "Photo" else "View photo",
        ) {
            if (photo == null) pick() else preview = true
        }
        val voice = idea.voice
        when {
            session.playing -> MediaButton(Modifier.weight(1f), "voice", Mark.Stop, "Stop " + elapsed(session)) {
                session.stop()
            }
            voice == null -> MediaButton(Modifier.weight(1f), "voice", Mark.Mic, "Voice note") {
                keyboard?.hide()
                microphone.launch(Manifest.permission.RECORD_AUDIO)
            }
            else -> MediaButton(Modifier.weight(1f), "voice", Mark.Play, "Play") { session.play(voice) }
        }
        if (voice != null) {
            MarkButton(Mark.Close, "Remove voice note", "removeVoice", {
                session.stop()
                removeVoice = true
            })
        }
    }
    idea.photo?.let { name ->
        Photo(name, Modifier.fillMaxWidth().height(192.dp).clip(RoundedCornerShape(16.dp))
            .background(cream.copy(.06f)).action({ preview = true }), 768, ContentScale.Fit)
        Spacer(Modifier.height(10.dp))
        if (preview) {
            Dialog(onDismissRequest = { preview = false }) {
                Column(Modifier.background(ink, RoundedCornerShape(20.dp)).padding(12.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        MarkButton(Mark.Close, "Close photo", "closePhoto", { preview = false })
                    }
                    Photo(name, Modifier.weight(1f, fill = false).fillMaxWidth(), 2048, ContentScale.Fit)
                    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        TextButton(onClick = { preview = false; pick() }) { Text("Replace", color = cream) }
                        TextButton(modifier = Modifier.testTag("removePhoto"), onClick = {
                            preview = false
                            update(current.copy(photo = null))
                        }) { Text("Remove photo", color = cream) }
                    }
                }
            }
        }
    }
    if (removeVoice) {
        AlertDialog(
            onDismissRequest = { removeVoice = false },
            title = { Text("Remove this voice note?") },
            dismissButton = { TextButton(onClick = { removeVoice = false }) { Text("Cancel") } },
            confirmButton = {
                TextButton(onClick = {
                    removeVoice = false
                    update(current.copy(voice = null))
                }) { Text("Remove") }
            },
        )
    }
    if (session.recording) {
        AlertDialog(
            onDismissRequest = { session.stop() },
            title = { Text("Recording " + elapsed(session), fontWeight = FontWeight.SemiBold) },
            text = { Text("Stops and saves when you leave the app or reach 30 minutes.") },
            confirmButton = {
                TextButton(modifier = Modifier.testTag("saveVoice"), onClick = { session.stop() }) {
                    Symbol(Mark.Stop, red, 18.dp)
                    Text(" Stop & save")
                }
            },
            dismissButton = {
                TextButton(modifier = Modifier.testTag("discardVoice"), onClick = { session.stop(discard = true) }) {
                    Text("Discard")
                }
            },
        )
    }
}

@Composable
private fun elapsed(session: VoiceSession): String {
    var seconds by remember { mutableLongStateOf(0L) }
    LaunchedEffect(session) {
        while (true) {
            seconds = session.elapsedSeconds
            delay(1000)
        }
    }
    return String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60)
}

@Composable
private fun MediaButton(modifier: Modifier, tag: String, mark: Mark, label: String, onClick: () -> Unit) {
    Row(
        modifier.heightIn(min = 48.dp).testTag(tag).action(onClick)
            .background(cream.copy(.1f), RoundedCornerShape(24.dp)).padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        Symbol(mark, cream, 19.dp)
        Text(label, color = cream, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
    }
}
