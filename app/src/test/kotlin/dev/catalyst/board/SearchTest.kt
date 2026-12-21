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
    fun queryMatchesPartialTitlesOnlyIgnoringCaseAndOuterSpaces() {
        assertEquals(listOf(first, third), searchIdeas(ideas, "  AFÉ "))
        assertEquals(listOf(first), searchIdeas(ideas, "% ☕"))
        assertEquals(emptyList<Idea>(), searchIdeas(ideas, "unknown"))
        assertEquals(ideas, searchIdeas(ideas, " \n"))
    }

    @Test
    fun sameThreadInEitherDirectionAndNoSelfLinks() {
        assertEquals(Link(2, 3), Link.between(3, 2))
        assertThrows(IllegalArgumentException::class.java) { Link.between(3, 3) }
        assertThrows(IllegalArgumentException::class.java) { Link(3, 2) }
    }
}
