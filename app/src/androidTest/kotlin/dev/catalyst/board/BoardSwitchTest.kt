package dev.catalyst.board

import android.content.Context
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain

class BoardSwitchTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val name = "switch-${System.nanoTime()}.db"
    private val ui = createComposeRule()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(object : ExternalResource() {
        override fun after() {
            context.deleteDatabase(name)
        }
    }).around(ui)

    @Test
    fun immediateSwitchFlushesDraftAndCameraBeforeReusingIdeaId() {
        lateinit var model: BoardViewModel
        ui.setContent {
            model = viewModel { BoardViewModel(BoardStore(context, name), createSavedStateHandle()) }
        }
        ui.waitUntil(10_000) { model.board != null }
        val camera = Camera(22f, 37f, 1.3f)
        ui.runOnIdle {
            model.camera(camera)
            model.add()
            model.closeEditor()
            assertTrue(model.boards.isEmpty())
            model.add()
            model.change(model.draft!!.copy(title = "Field recording"))
            model.closeEditor()
            model.camera(camera)
            assertEquals("My board", model.activeBoardName)
            model.createBoard("  Album cover  ")
        }
        ui.waitUntil(10_000) { !model.switching }
        ui.runOnIdle {
            assertEquals(Board(), model.board)
            assertEquals("Album cover", model.activeBoardName)
            model.add()
            model.change(model.draft!!.copy(title = "Lettering"))
            model.closeEditor()
            assertEquals(listOf("Field recording", "Lettering"), model.boards.map { it.ideas.single().title })
            val first = model.boards.first()
            model.openBoard(first.id, first.ideas.single().id)
        }
        ui.waitUntil(10_000) { !model.switching }
        ui.runOnIdle {
            assertEquals(camera, model.board!!.camera)
            assertEquals("Field recording", model.board!!.ideas.single().title)
            assertEquals(1L, model.action?.targetId)
            assertEquals("Lettering", model.boards.last().ideas.single().title)
        }
    }
}
