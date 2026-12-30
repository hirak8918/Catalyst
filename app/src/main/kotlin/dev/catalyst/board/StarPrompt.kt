package dev.catalyst.board

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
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
    val openRepository = rememberOpenRepository()
    val colors = MaterialTheme.colorScheme
    val card = Modifier.fillMaxWidth().paper(colors.surface)
    if (blocked || !visible) {
        Row(card.testTag("github").action(openRepository).padding(16.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Symbol(Mark.Star, colors.primary, 20.dp)
            Text("Star Catalyst on GitHub", Modifier.weight(1f), color = colors.onSurface, fontWeight = FontWeight.SemiBold)
            Symbol(Mark.Next, colors.onSurface, 18.dp)
        }
        return
    }
    Column(card.testTag("starInvite").padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Symbol(Mark.Star, colors.primary, 20.dp)
            Text("Enjoying Catalyst?", color = colors.onSurface, fontWeight = FontWeight.Bold)
        }
        Text("Star the project on GitHub to help others discover it.", color = colors.onSurface)
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
            TextButton(onClick = { context.markInviteSeen(); visible = false }) {
                Text("No thanks", color = colors.onSurface)
            }
            Button(onClick = { openRepository(); visible = false }, modifier = Modifier.testTag("github")) {
                Text("Open GitHub")
            }
        }
    }
}
