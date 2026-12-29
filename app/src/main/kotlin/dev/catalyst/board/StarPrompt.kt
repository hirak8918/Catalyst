package dev.catalyst.board

import android.content.Context
import android.widget.Toast
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.edit

private fun Context.markInviteSeen() {
    getSharedPreferences("profile", Context.MODE_PRIVATE).edit { putBoolean("starPromptSeen", true) }
}

@Composable
internal fun rememberOpenRepository(): () -> Unit {
    val browser = LocalUriHandler.current
    val context = LocalContext.current
    return remember(browser, context) {
        {
            try {
                browser.openUri(repositoryUrl)
                // Someone who already followed the Profile link doesn't need an invitation.
                context.markInviteSeen()
            } catch (e: RuntimeException) {
                if (e !is IllegalArgumentException && e !is SecurityException) throw e
                Toast.makeText(context, "Couldn’t open GitHub. Try again from Profile.", Toast.LENGTH_LONG).show()
            }
        }
    }
}

@Composable
internal fun StarPrompt(blocked: Boolean) {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("profile", Context.MODE_PRIVATE) }
    var visible by rememberSaveable { mutableStateOf(!prefs.getBoolean("starPromptSeen", false)) }
    if (!visible) return
    if (blocked) {
        // Give updates and errors priority, without queuing another dialog behind them.
        LaunchedEffect(Unit) { visible = false }
        return
    }
    LaunchedEffect(Unit) { context.markInviteSeen() }
    val openRepository = rememberOpenRepository()
    AlertDialog(
        onDismissRequest = { visible = false },
        icon = { Symbol(Mark.Star, red, 32.dp) },
        title = { Text("Enjoying Catalyst?", fontWeight = FontWeight.Bold) },
        text = { Text("A star helps others discover Catalyst. Open the project on GitHub and tap Star to support it.") },
        confirmButton = {
            Button(onClick = { visible = false; openRepository() }) { Text("Open GitHub") }
        },
        dismissButton = { TextButton(onClick = { visible = false }) { Text("No thanks", color = ink) } },
    )
}
