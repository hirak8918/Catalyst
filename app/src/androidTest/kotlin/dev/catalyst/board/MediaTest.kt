package dev.catalyst.board

import android.content.Context
import android.graphics.Bitmap
import android.media.ExifInterface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.graphics.createBitmap
import androidx.test.core.app.ApplicationProvider
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

class MediaTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @get:Rule val compose = createComposeRule()

    @Test
    fun photoIsUprightSampledAndIndependentOfOriginal() {
        val source = File.createTempFile("photo", ".jpg", context.cacheDir)
        val name = try {
            source.outputStream().use {
                check(createBitmap(3200, 800).compress(Bitmap.CompressFormat.JPEG, 90, it))
            }
            ExifInterface(source.path).apply {
                setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
                setAttribute(ExifInterface.TAG_ARTIST, "Private metadata")
                saveAttributes()
            }
            normalizePhoto(context, source)
        } finally {
            source.delete()
        }
        val file = File(context.filesDir, "media/$name")
        try {
            val image = checkNotNull(loadPhoto(context, name, 2048))
            assertEquals(400, image.width)
            assertEquals(1600, image.height)
            assertNull(ExifInterface(file.path).getAttribute(ExifInterface.TAG_ARTIST))
            assertEquals(200, loadPhoto(context, name, 384)?.height)
            assertNull(loadPhoto(context, "../media/$name", 384))
        } finally {
            file.delete()
        }
    }

    @Test
    fun attachmentRemovalPreservesOtherEditsAndRequiresVoiceConfirmation() {
        val original = Idea(1, "Idea", "", 0, 0f, 0f, 0f, 1, 1, photo = "a.jpg", voice = "b.m4a")
        val note = mutableStateOf(original)
        compose.setContent { CatalystTheme { MediaEditor(note.value) { note.value = it } } }
        compose.onNodeWithTag("photo").performClick()
        compose.onNodeWithTag("removePhoto").performClick()
        compose.runOnIdle { note.value = note.value.copy(body = "A new thought") }
        compose.onNodeWithTag("removeVoice").performClick()
        compose.onNodeWithText("Cancel").performClick()
        compose.runOnIdle { assertEquals(original.voice, note.value.voice) }
        compose.onNodeWithTag("removeVoice").performClick()
        compose.onNodeWithText("Remove").performClick()
        compose.runOnIdle {
            assertEquals(original.copy(photo = null, voice = null, body = "A new thought"), note.value)
        }
    }

    @Test
    fun invalidVoiceDoesNotLeaveSessionPlaying() {
        compose.runOnIdle {
            var error: String? = null
            val session = VoiceSession(context, { error("No recording expected") }, { error = it })
            session.play("../outside.m4a")
            check(!session.playing && !session.recording && error != null)
            session.stop()
        }
    }
}
