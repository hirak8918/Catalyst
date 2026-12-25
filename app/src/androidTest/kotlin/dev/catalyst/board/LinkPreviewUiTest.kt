package dev.catalyst.board

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class LinkPreviewUiTest {
    @get:Rule val compose = createComposeRule()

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
        compose.onNodeWithTag("loadPreview").assertIsDisplayed()
        compose.runOnIdle { link.value = "http://example.com/new-note" }
        compose.onNodeWithTag("loadPreview").assertDoesNotExist()
        compose.onNodeWithText("new note").assertIsDisplayed()
        compose.onNodeWithTag("openLink").performClick()
        compose.runOnIdle { assertEquals(listOf(link.value), opened) }
    }
}
