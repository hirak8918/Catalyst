package dev.catalyst.board

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.graphics.createBitmap
import androidx.test.core.app.ApplicationProvider
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.file.Files

class LinkPreviewUiTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun youtubeUsesOnlyVideoIdAndRestoresThumbnailOffline() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val cache = Files.createTempDirectory(context.cacheDir.toPath(), "preview-").toFile()
        val link = "https://youtu.be/M7lc1UVf-VE?si=example".toHttpUrl()
        val calls = mutableListOf<HttpUrl>()
        val image = ByteArrayOutputStream().apply {
            createBitmap(480, 360).compress(Bitmap.CompressFormat.JPEG, 90, this)
        }.toByteArray()
        try {
            val preview = PreviewFile(cache, link).load { url, _, _ ->
                calls.add(url)
                val data = when (url.host) {
                    "www.youtube.com" -> """{"title":"Demo video","author_name":"Demo channel"}""".toByteArray()
                    else -> image
                }
                url to data
            }
            assertEquals("Demo video", preview?.title)
            assertEquals(2, calls.size)
            assertEquals("/oembed", calls.first().encodedPath)
            assertEquals("https://www.youtube.com/watch?v=M7lc1UVf-VE", calls.first().queryParameter("url"))
            assertEquals("https://i.ytimg.com/vi/M7lc1UVf-VE/hqdefault.jpg", calls.last().toString())
            val restored = PreviewFile(cache, link).read()
            assertEquals("Demo channel", restored?.description)
            assertEquals(480, restored?.image?.width)
            assertNull(PreviewFile(cache, "https://example.org/other".toHttpUrl()).read())
        } finally {
            cache.deleteRecursively()
        }
    }

    @Test
    fun showsOfflineDetailsAndOpensOnlyTheCurrentUrlOnTap() {
        val link = mutableStateOf("https://example.org/a-fresh-idea?key=private")
        val opened = mutableListOf<String>()
        val browser = object : UriHandler {
            override fun openUri(uri: String) { opened.add(uri) }
        }
        compose.setContent {
            CompositionLocalProvider(LocalUriHandler provides browser) { LinkPreview(link.value) }
        }
        compose.onNodeWithText("example.org").assertIsDisplayed()
        compose.onNodeWithText("a fresh idea").assertIsDisplayed()
        compose.onNodeWithTag("loadPreview").assertDoesNotExist()
        compose.runOnIdle { link.value = "http://example.com/new-note" }
        compose.onNodeWithTag("loadPreview").assertDoesNotExist()
        compose.onNodeWithText("new note").assertIsDisplayed()
        compose.onNodeWithTag("openLink").performClick()
        compose.runOnIdle { assertEquals(listOf(link.value), opened) }
    }
}
