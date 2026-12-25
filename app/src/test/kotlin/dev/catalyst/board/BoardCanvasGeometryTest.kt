package dev.catalyst.board

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class BoardCanvasGeometryTest {
    private val idea = Idea(1, "Press", "", 0, 25f, -30f, 0f, 1, 1)

    @Test fun clusterFocusFitsMembersAndIgnoresOtherIdeas() {
        val ideas = listOf(idea.copy(cluster = "Studio"), idea.copy(id = 2, x = 225f, cluster = "Studio"),
            idea.copy(id = 3, x = 8000f))
        val focus = BoardAction(1, null, cluster = "Studio").destination(ideas, Size(400f, 500f))!!
        assertEquals(Offset(125f, -30f), focus.origin)
        assertTrue(focus.zoom in .75f..1f)
        assertTrue(idea.copy(title = "", voice = "clip.m4a").hasContent)
        assertFalse(idea.copy(title = "", cluster = "Studio").hasContent)
    }

    @Test fun pinchPreservesAnchorWhilePanningIncludingAtZoomLimits() {
        val from = Camera(810f, -230f, .65f)
        val focus = Offset(88f, -102f)
        val pan = Offset(-41f, 39f)
        val anchor = from.origin + focus / from.zoom
        for (factor in listOf(.001f, .65f, 1f, 1.2f, 10f)) {
            val to = from.transformed(focus, pan, factor)
            val projection = (anchor - to.origin) * to.zoom
            assertEquals(focus.x + pan.x, projection.x, .001f)
            assertEquals(focus.y + pan.y, projection.y, .001f)
            assertTrue(to.zoom in .025f..3.5f)
        }
    }

    @Test fun rotationAffectsBothHitTestingAndThreadAnchors() {
        assertEquals(Offset(25f, -93f), idea.pin)
        val turned = idea.copy(rotation = 90f)
        assertEquals(88f, turned.pin.x, .001f)
        assertEquals(-30f, turned.pin.y, .001f)
        val edge = idea.position + Offset(80f, 0f)
        assertTrue(idea.contains(edge))
        assertFalse(turned.contains(edge))
        assertTrue(turned.contains(turned.pin))
    }

    @Test fun overviewFitsAllPapersEvenWhenVeryFarApart() {
        val spread = listOf(idea, idea.copy(id = 2, x = -100_000f, y = 600f))
        val viewport = Size(320f, 390f)
        val overview = BoardAction(1, null).destination(spread, viewport)!!
        for (paper in spread) {
            assertTrue((abs(paper.x - overview.x) + PAPER_WIDTH / 2) * overview.zoom <= viewport.width / 2 - 19)
            assertTrue((abs(paper.y - overview.y) + PAPER_HEIGHT / 2) * overview.zoom <= viewport.height / 2 - 19)
        }
        assertEquals(1.25f, BoardAction(1, null).destination(listOf(idea), viewport)!!.zoom)
    }

    @Test fun searchCentersAndRespectsExplicitPlacementZoom() {
        val viewport = Size(410f, 580f)
        val search = BoardAction(1, 1).destination(listOf(idea), viewport)!!
        assertEquals(idea.position, search.origin)
        assertTrue(search.zoom > 1f)
        val placed = BoardAction(2, 1, .7f).destination(listOf(idea), viewport)
        assertEquals(Camera(idea.x, idea.y, .7f), placed)
    }
}
