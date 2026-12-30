package dev.catalyst.board

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class SearchTest {
    private val first = Idea(1, "Café 100% ☕", "", 0, 0f, 0f, 0f, 1, 1)
    private val second = first.copy(id = 2, title = "", body = "Café")
    private val third = first.copy(id = 3, title = "Quiet cafés")
    private val ideas = listOf(first, second, third)

    @Test
    fun queryMatchesTitlesAndBodiesIgnoringCaseAndOuterSpaces() {
        assertEquals(ideas, searchIdeas(ideas, "  AFÉ "))
        assertEquals(listOf(first), searchIdeas(ideas, "% ☕"))
        assertEquals(emptyList<Idea>(), searchIdeas(ideas, "unknown"))
        assertEquals(ideas, searchIdeas(ideas, " \n"))
    }

    @Test
    fun matchesClustersAndLinkDomainsAndReturnsContext() {
        val item = second.copy(body = "x".repeat(700) + " https://catalyst.example/film", cluster = "Fieldwork")
        assertEquals(listOf(item), searchIdeas(listOf(item), "WORK"))
        val hit = searchBoard(7, "Studio", listOf(item), "EXAMPLE").single()
        assertEquals(7L, hit.boardId)
        assertEquals(true, hit.detail.contains("catalyst.example"))
    }

    @Test
    fun shortNotesKeepTheWholeFirstLineAroundAMatch() {
        val note = first.copy(body = "Collect sounds from the train station at midnight.")
        assertEquals(note.body, searchBoard(2, "Studio", listOf(note), "midnight").single().detail)
    }

    @Test
    fun sameThreadInEitherDirectionAndNoSelfLinks() {
        assertEquals(Link(2, 3), Link.between(3, 2))
        assertThrows(IllegalArgumentException::class.java) { Link.between(3, 3) }
        assertThrows(IllegalArgumentException::class.java) { Link(3, 2) }
    }
}
