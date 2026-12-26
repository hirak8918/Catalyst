package dev.catalyst.board

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File

// Owned by the visible editor only. Never record in the background.
internal class VoiceSession(
    private val context: Context,
    private val onSaved: (String) -> Unit,
    private val onError: (String) -> Unit,
) {
    private var player by mutableStateOf<MediaPlayer?>(null)
    private var recorder by mutableStateOf<MediaRecorder?>(null)
    private lateinit var output: File
    private var started = 0L
    val recording get() = recorder != null
    val playing get() = player != null
    val elapsedSeconds get() = (SystemClock.elapsedRealtime() - started) / 1000

    // Reading the peak resets the measurement window, so sample it only in the meter.
    fun peakAmplitude(): Int = try {
        recorder?.maxAmplitude ?: 0
    } catch (_: RuntimeException) {
        // A recorder error can precede its asynchronous error callback.
        0
    }

    @Suppress("DEPRECATION")
    fun record() {
        if (recording || playing) return
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            onError("Microphone access is off. Allow it in app settings to record.")
            return
        }
        try {
            output = newMediaFile(context, "m4a")
            val capture = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else MediaRecorder()
            recorder = capture
            capture.setAudioSource(MediaRecorder.AudioSource.MIC)
            capture.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            capture.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            capture.setAudioSamplingRate(44100)
            capture.setAudioChannels(1)
            capture.setAudioEncodingBitRate(64000)
            capture.setOutputFile(output.path)
            capture.setMaxDuration(30 * 60 * 1000)
            capture.setOnInfoListener { sender, what, _ ->
                if (sender === recorder && what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) {
                    stop(limitReached = true)
                }
            }
            capture.setOnErrorListener { sender, _, _ ->
                if (sender === recorder) {
                    stop(discard = true)
                    onError("Recording interrupted. Check your microphone and storage.")
                }
            }
            capture.prepare()
            capture.start()
            started = SystemClock.elapsedRealtime()
        } catch (_: Exception) {
            stop(discard = true)
            onError("Couldn’t start recording. Check your microphone and storage.")
        }
    }

    fun play(name: String) {
        if (recording || playing) return
        try {
            require(name == File(name).name && name.endsWith(".m4a"))
            val audio = MediaPlayer()
            player = audio
            started = SystemClock.elapsedRealtime()
            audio.setOnErrorListener { sender, _, _ ->
                if (sender === player) {
                    stop()
                    onError("Couldn’t play this voice note.")
                }
                true
            }
            audio.setOnCompletionListener { sender -> if (sender === player) stop() }
            audio.setOnPreparedListener { sender ->
                if (sender === player) {
                    try {
                        sender.start()
                    } catch (_: IllegalStateException) {
                        stop()
                        onError("Couldn’t play this voice note.")
                    }
                }
            }
            audio.setDataSource(File(context.filesDir, "media/$name").path)
            audio.prepareAsync()
        } catch (_: Exception) {
            stop()
            onError("Couldn’t play this voice note.")
        }
    }

    fun stop(discard: Boolean = false, limitReached: Boolean = false) {
        player?.release()
        player = null
        val capture = recorder ?: return
        recorder = null
        // MediaRecorder rejects a clip stopped before the first AAC sample was written.
        val stopped = try {
            if (!discard) capture.stop()
            !discard
        } catch (_: IllegalStateException) {
            // Some devices have already stopped by the time the duration callback arrives.
            limitReached
        } catch (_: RuntimeException) {
            false
        } finally {
            capture.release()
        }
        if (stopped && output.length() > 0) {
            onSaved(output.name)
        } else {
            output.delete()
            if (!discard) onError("No audio saved. Try recording for a little longer.")
        }
    }
}
