package dev.catalyst.board

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class ProfilePreviewTest {
    @get:Rule val ui = createComposeRule()

    @Test
    fun openingAndCancellingPreviewNeverCreatesAPng() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val directory = File(context.cacheDir, "profile")
        fun exports() = directory.listFiles().orEmpty().map { it.name }.toSet()
        val before = exports()
        ui.setContent {
            ProfilePage(emptyList(), {}, Modifier, rememberLazyListState(), false, {}, {},
                inviteBlocked = false, showInvite = false, open = { _, _ -> })
        }
        repeat(2) {
            ui.onNodeWithTag("shareProfile").performClick()
            ui.onNodeWithTag("sharePreview").assertIsDisplayed()
            ui.onNodeWithText("Cancel").performClick()
            ui.waitForIdle()
            assertEquals(before, exports())
        }
    }
}

class ProfileCardTest {
    @Test
    fun repeatedIdeaIdsStayOnTheirOwnBoardAndSharedPngOmitsNames() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val a = MapIdea(1, "Private idea", 1, null, 0f, 0f)
        val first = BoardSummary(1, "Draft", listOf(a, a.copy(id = 2)), setOf(Link(1, 2)))
        val second = BoardSummary(2, "Other", listOf(a), emptySet())
        val graph = ideaMap(listOf(first, second))
        assertEquals(5, graph.points.size)
        assertEquals(1, graph.threads.size)
        val firstPoints = graph.points.filter { it.board.id == 1L }.map { it.position }
        assertTrue(graph.threads.single().toList().all { it in firstPoints })
        fun png(boards: List<BoardSummary>, name: String = "Alex"): ByteArray {
            val uri = profilePng(context, boards, name)
            return context.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
        }
        val shared = png(listOf(first, second))
        assertFalse(shared.contentEquals(png(listOf(first, second), "")))
        assertArrayEquals(shared, png(listOf(first.copy(name = "Other name"),
            second.copy(ideas = listOf(a.copy(title = "Another title"))))))
        val bitmap = BitmapFactory.decodeByteArray(shared, 0, shared.size)
        assertEquals(1080, bitmap.width)
        assertEquals(1260, bitmap.height)
        bitmap.recycle()
    }
}
