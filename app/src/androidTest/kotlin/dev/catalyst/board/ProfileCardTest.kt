package dev.catalyst.board

import android.content.Context
import android.graphics.BitmapFactory
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Test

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
