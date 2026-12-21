package dev.catalyst.board

import androidx.compose.ui.geometry.Size
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlacementTest {
    @Test fun freeAreaStartsAtViewportCenterRegardlessOfZoom() {
        val far = Board(camera = Camera(1500f, -500f, .25f))
        assertEquals(1500f to -500f, far.freeSpot())
    }

    @Test fun newPapersLeaveSpaceForExistingPapersAsTheBoardRecenters() {
        var board = Board()
        repeat(100) {
            val (x, y) = board.freeSpot()
            assertTrue(board.ideas.none { abs(it.x - x) < 192 && abs(it.y - y) < 175 })
            val paper = Idea(it.toLong(), "Paper", "", 0, x, y, 0f, 0, 0)
            val ideas = board.ideas + paper
            val overview = BoardAction(1, null).destination(ideas, Size(390f, 620f))!!
            board = Board(ideas, camera = overview)
            if (it < 5) assertTrue(board.fitsNearby(390f, 620f))
        }
    }
}
