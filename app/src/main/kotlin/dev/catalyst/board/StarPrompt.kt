package dev.catalyst.board

import android.content.Context
import android.content.SharedPreferences
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.edit
import java.time.LocalDate

private const val SEEN = "starPromptSeen"
private const val DAYS_LEFT = "starDaysLeft"
private const val LAST_DAY = "starLastDay"

// Only count days on which Catalyst actually resumes after a user chooses Star later.
internal fun recordStarUsage(prefs: SharedPreferences, today: Long = LocalDate.now().toEpochDay()) {
    val days = prefs.getInt(DAYS_LEFT, 0)
    if (days <= 0 || today <= prefs.getLong(LAST_DAY, today)) return
    prefs.edit {
        if (days == 1) {
            // A stored zero distinguishes a due reminder from a first invitation.
            putInt(DAYS_LEFT, 0)
            remove(LAST_DAY)
        } else {
            putInt(DAYS_LEFT, days - 1)
            putLong(LAST_DAY, today)
        }
    }
}

private fun SharedPreferences.stopInvitations() = edit {
    putBoolean(SEEN, true)
    remove(DAYS_LEFT)
    remove(LAST_DAY)
}

@Composable
private fun rememberOpenRepository(): () -> Unit {
    val browser = LocalUriHandler.current
    val context = LocalContext.current
    return remember(browser, context) {
        {
            try {
                browser.openUri(repositoryUrl)
                context.getSharedPreferences("profile", Context.MODE_PRIVATE).stopInvitations()
            } catch (e: RuntimeException) {
                if (e !is IllegalArgumentException && e !is SecurityException) throw e
                Toast.makeText(context, "Couldn’t open GitHub. Try again from Profile.", Toast.LENGTH_LONG).show()
            }
        }
    }
}

@Composable
internal fun RepositoryLink() {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().paper(colors.surface).testTag("github").action(rememberOpenRepository()).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Symbol(Mark.Star, colors.primary, 20.dp)
        Text("Star Catalyst on GitHub", Modifier.weight(1f), color = colors.onSurface, fontWeight = FontWeight.SemiBold)
        Symbol(Mark.Next, colors.onSurface, 18.dp)
    }
}

@Composable
internal fun StarPrompt(blocked: Boolean, reminderOnly: Boolean = false) {
    if (blocked) return
    val prefs = LocalContext.current.getSharedPreferences("profile", Context.MODE_PRIVATE)
    fun eligible() = !prefs.getBoolean(SEEN, false) && prefs.getInt(DAYS_LEFT, 0) == 0 &&
        (!reminderOnly || prefs.contains(DAYS_LEFT))
    var visible by remember(prefs) { mutableStateOf(eligible()) }
    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> visible = eligible() }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        visible = eligible()
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    if (!visible) return
    val later = {
        prefs.edit {
            putInt(DAYS_LEFT, 3)
            putLong(LAST_DAY, LocalDate.now().toEpochDay())
        }
    }
    val colors = MaterialTheme.colorScheme
    // Capture the host URI handler before Dialog creates its own Android window.
    val openRepository = rememberOpenRepository()
    Dialog(onDismissRequest = later) {
        Surface(Modifier.testTag("starInvite"), shape = RoundedCornerShape(26.dp)) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Image(painterResource(R.drawable.star_invitation), null,
                    Modifier.widthIn(max = 168.dp).fillMaxWidth().aspectRatio(456f / 438f)
                        .clip(RoundedCornerShape(16.dp)))
                Text("Enjoying Catalyst?", textAlign = TextAlign.Center,
                    fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 27.sp)
                Text("Star the project on GitHub to help others discover it.",
                    textAlign = TextAlign.Center, color = colors.onSurface.copy(.8f))
                Button(openRepository, Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("openGithub")) {
                    Symbol(Mark.Star, colors.onPrimary, 20.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("Open GitHub")
                }
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    TextButton({ prefs.stopInvitations() }) { Text("No thanks", color = colors.onSurface.copy(.78f)) }
                    TextButton(later, Modifier.testTag("starLater")) { Text("Star later") }
                }
            }
        }
    }
}
