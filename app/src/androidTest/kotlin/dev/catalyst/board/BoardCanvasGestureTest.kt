package dev.catalyst.board

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class BoardCanvasGestureTest {
    @get:Rule val ui = createComposeRule()
    private val first = Idea(1, "North", "First clue", 0, 0f, 0f, -2f, 1, 1)
    private val second = first.copy(id = 2, title = "South", y = 190f, color = 2)
    private var board by mutableStateOf(Board(listOf(first, second), setOf(Link(1, 2))))
    private var action by mutableStateOf<BoardAction?>(null)
    private var density = 1f
    private var holdMillis = 0L
    private val taps = mutableListOf<Long>()
    private val moves = mutableListOf<Long>()

    private fun showBoard() {
        ui.setContent {
            density = LocalDensity.current.density
            holdMillis = LocalViewConfiguration.current.longPressTimeoutMillis + 100L
            CatalystTheme {
                InvestigationBoard(
                    board, null, action,
                    onCamera = { board = board.copy(camera = it) },
                    onMove = { id, x, y ->
                        moves += id
                        board = board.copy(ideas = board.ideas.map { if (it.id == id) it.copy(x = x, y = y) else it })
                    },
                    onTap = { taps += it },
                    onHandled = { action = null },
                )
            }
        }
    }

    @Test fun tapOpensButEarlyMotionOverPaperPansInsteadOfDragging() {
        showBoard()
        val surface = ui.onNodeWithTag("board")
        surface.performTouchInput { click(center) }
        surface.performTouchInput {
            down(center)
            moveBy(Offset(48f * density, 0f))
            up()
        }
        ui.runOnIdle {
            assertEquals(listOf(1L), taps)
            assertTrue(moves.isEmpty())
            assertTrue(board.camera.x < -20f)
            assertEquals(first, board.ideas.first())
        }
    }

    @Test fun twoFingerZoomInAndOutUsesOffCenterFocalPointAndSuppressesTap() {
        showBoard()
        val surface = ui.onNodeWithTag("board")
        fun pinch(from: Float, to: Float) = surface.performTouchInput {
            val focal = center + Offset(25f, -20f) * density
            val start = Offset(from * density, 0f)
            val end = Offset(to * density, 0f)
            down(0, focal - start)
            down(1, focal + start)
            updatePointerTo(0, focal - end)
            updatePointerTo(1, focal + end)
            move()
            up(1)
            up(0)
        }
        pinch(32f, 64f)
        ui.runOnIdle {
            assertEquals(2f, board.camera.zoom, .02f)
            assertEquals(12.5f, board.camera.x, .5f)
            assertEquals(-10f, board.camera.y, .5f)
        }
        pinch(64f, 32f)
        ui.runOnIdle {
            assertEquals(1f, board.camera.zoom, .02f)
            assertEquals(0f, board.camera.x, .5f)
            assertTrue(moves.isEmpty() && taps.isEmpty())
        }
    }

    @Test fun draggingConnectedPapersAtHalfZoomTracksTheFirstFingerOnly() {
        board = board.copy(camera = Camera(0f, 95f, .5f))
        showBoard()
        for (id in 1L..2L) {
            ui.onNodeWithTag("board").performTouchInput {
                val start = center + Offset(0f, if (id == 1L) -47.5f else 47.5f) * density
                down(0, start)
                advanceEventTime(holdMillis)
                moveTo(0, start + Offset(10f, 0f) * density)
                down(1, center)
                moveTo(0, start + Offset(45f, 0f) * density)
                up(0)
                up(1)
            }
        }
        ui.runOnIdle {
            assertEquals(listOf(1L, 2L), moves)
            assertTrue(taps.isEmpty())
            assertEquals(Camera(0f, 95f, .5f), board.camera)
            board.ideas.forEach { assertEquals(90f, it.x, .5f) }
            assertEquals(setOf(Link(1, 2)), board.links)
        }
    }

    @Test fun searchBringsCoveredPaperToTheFront() {
        board = board.copy(ideas = listOf(first, second.copy(y = 0f)))
        action = BoardAction(1, first.id)
        showBoard()
        ui.onNodeWithTag("board").performTouchInput { click(center) }
        ui.runOnIdle {
            assertEquals(listOf(first.id), taps)
            assertTrue(board.camera.zoom > 1f)
        }
    }

    @Test fun distantMiniatureKeepsItsSemanticTargetAndTouchPosition() {
        val grid = List(25) { i ->
            first.copy(id = i.toLong(), x = (i % 5 - 2) * 220f, y = (i / 5 - 2) * 200f)
        }
        board = Board(grid, camera = Camera(zoom = .2f))
        showBoard()
        ui.onNodeWithTag("idea14").assertIsDisplayed()
        ui.onNodeWithTag("board").performTouchInput { click(center + Offset(88f * density, 0f)) }
        ui.runOnIdle { assertEquals(listOf(14L), taps) }
    }
}
