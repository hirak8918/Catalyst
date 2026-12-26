package dev.catalyst.board

import android.app.Application
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit

private val day = TimeUnit.DAYS.toMillis(1)

internal sealed interface UpdateStatus {
    data object Checking : UpdateStatus
    data object Current : UpdateStatus
    data class Available(val release: UpdateRelease) : UpdateStatus
    data class Downloading(val percent: Int) : UpdateStatus
    data class Ready(val file: File, val autoOpen: Boolean) : UpdateStatus
    data class Failure(val message: String) : UpdateStatus
}

class UpdateViewModel(private val app: Application) : AndroidViewModel(app) {
    internal var status by mutableStateOf<UpdateStatus?>(null)
        private set
    private var task: Job? = null
    private val prefs = app.getSharedPreferences("updates", Context.MODE_PRIVATE)

    internal fun onResume() {
        if (app.packageName.endsWith(".debug") || status != null || task?.isActive == true) return
        val since = System.currentTimeMillis() - prefs.getLong("checked", 0)
        if (since !in 0L until day) request()
    }

    fun check() {
        status = UpdateStatus.Checking
        if (task?.isActive != true) request()
    }

    private fun request() {
        task = viewModelScope.launch {
            prefs.edit { putLong("checked", System.currentTimeMillis()) }
            try {
                val release = withContext(Dispatchers.IO) {
                    val now = System.currentTimeMillis()
                    File(app.cacheDir, "updates").listFiles()?.forEach { file ->
                        if (now - file.lastModified() >= day) file.delete()
                    }
                    latestRelease(app)
                }
                if (release != null) status = UpdateStatus.Available(release)
                else if (status == UpdateStatus.Checking) status = UpdateStatus.Current
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Opening an offline board must never surface a connection error.
                if (status == UpdateStatus.Checking) status = UpdateStatus.Failure("Couldn’t check GitHub for updates.")
            }
        }
    }

    internal fun download(release: UpdateRelease) {
        task = viewModelScope.launch {
            status = UpdateStatus.Downloading(0)
            try {
                val file = withContext(Dispatchers.IO) {
                    downloadUpdate(app, release) { percent ->
                        withContext(Dispatchers.Main.immediate) { status = UpdateStatus.Downloading(percent) }
                    }
                }
                status = UpdateStatus.Ready(file, autoOpen = true)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                status = UpdateStatus.Failure("Couldn’t download or verify this update. Nothing was installed.")
            }
        }
    }

    internal fun installationRequested(ready: UpdateStatus.Ready) {
        status = ready.copy(autoOpen = false)
    }

    internal fun installFailed() {
        status = UpdateStatus.Failure("Couldn’t open the Android installer. Check your install permission and try again.")
    }

    internal fun dismiss() {
        task?.cancel()
        status = null
    }
}

@Composable
internal fun UpdateDialogs(model: UpdateViewModel) {
    LifecycleResumeEffect(model) {
        model.onResume()
        onPauseOrDispose {}
    }
    val status = model.status ?: return
    if (status is UpdateStatus.Ready) {
        InstallUpdate(model, status)
    } else {
        UpdatePrompt(status, model::download, model::check, model::dismiss)
    }
}

@Composable
internal fun UpdatePrompt(
    status: UpdateStatus, download: (UpdateRelease) -> Unit, retry: () -> Unit, dismiss: () -> Unit,
) {
    val title = when (status) {
        UpdateStatus.Checking -> "Checking for updates"
        UpdateStatus.Current -> "Catalyst is up to date"
        is UpdateStatus.Available -> "Update available"
        is UpdateStatus.Downloading -> if (status.percent == 100) "Verifying update" else "Downloading update"
        is UpdateStatus.Failure -> "Update unavailable"
        is UpdateStatus.Ready -> return
    }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(title, fontWeight = FontWeight.SemiBold) },
        text = {
            when (status) {
                UpdateStatus.Checking -> LinearProgressIndicator(Modifier.fillMaxWidth())
                is UpdateStatus.Available -> {
                    val release = status.release
                    Column(Modifier.heightIn(max = 310.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        val size = "%.1f".format(release.size / 1_000_000.0)
                        Text("Catalyst ${release.version} · $size MB", fontWeight = FontWeight.SemiBold)
                        if (release.notes.isNotBlank()) Text(release.notes)
                    }
                }
                is UpdateStatus.Downloading -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("${status.percent}%")
                    LinearProgressIndicator(progress = { status.percent / 100f }, modifier = Modifier.fillMaxWidth())
                }
                is UpdateStatus.Failure -> Text(status.message)
                else -> Unit
            }
        },
        confirmButton = {
            when (status) {
                is UpdateStatus.Available -> TextButton({ download(status.release) }, Modifier.testTag("updateNow")) {
                    Text("Update now")
                }
                is UpdateStatus.Failure -> TextButton(retry) { Text("Try again") }
                UpdateStatus.Current -> TextButton(dismiss) { Text("OK") }
                else -> Unit
            }
        },
        dismissButton = {
            if (status != UpdateStatus.Current) TextButton(dismiss) {
                Text(when (status) {
                    is UpdateStatus.Available -> "Later"
                    is UpdateStatus.Failure -> "Close"
                    else -> "Cancel"
                })
            }
        },
    )
}

@Composable
private fun InstallUpdate(model: UpdateViewModel, ready: UpdateStatus.Ready) {
    val context = LocalContext.current
    fun install() {
        model.installationRequested(ready)
        try {
            check(ready.file.isFile)
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", ready.file)
            context.startActivity(Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
        } catch (_: RuntimeException) {
            model.installFailed()
        }
    }
    var allowed by remember { mutableStateOf(context.packageManager.canRequestPackageInstalls()) }
    val settings = rememberLauncherForActivityResult(StartActivityForResult()) {
        allowed = context.packageManager.canRequestPackageInstalls()
        if (allowed) install()
    }
    LifecycleResumeEffect(ready) {
        allowed = context.packageManager.canRequestPackageInstalls()
        if (ready.autoOpen) {
            if (allowed) install() else model.installationRequested(ready)
        }
        onPauseOrDispose {}
    }
    AlertDialog(
        onDismissRequest = model::dismiss,
        title = { Text("Update ready", fontWeight = FontWeight.SemiBold) },
        text = {
            Text(if (allowed) "Android will ask you to confirm the update."
                else "Allow installs from Catalyst in Android settings, then return here to finish the update.")
        },
        confirmButton = {
            TextButton({
                if (allowed) install() else try {
                    settings.launch(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        "package:${context.packageName}".toUri()))
                } catch (_: RuntimeException) {
                    model.installFailed()
                }
            }) { Text(if (allowed) "Install" else "Open settings") }
        },
        dismissButton = { TextButton(model::dismiss) { Text("Later") } },
    )
}
