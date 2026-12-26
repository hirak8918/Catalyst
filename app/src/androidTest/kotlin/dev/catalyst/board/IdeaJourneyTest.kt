package dev.catalyst.board

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertContentDescriptionContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.test.core.app.ApplicationProvider
import kotlin.math.abs
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain

class IdeaJourneyTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val name = "journey-${System.nanoTime()}.db"
    private val compose = createComposeRule()
    private val reader = BoardStore(context, name)

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(object : ExternalResource() {
        override fun after() {
            reader.close()
            context.deleteDatabase(name)
        }
    }).around(compose)

    private fun start() {
        compose.setContent {
            val model = viewModel<BoardViewModel> { BoardViewModel(BoardStore(context, name), createSavedStateHandle()) }
            CatalystApp(model)
        }
        compose.waitUntil(10_000) { compose.onAllNodesWithTag("add").fetchSemanticsNodes().isNotEmpty() }
    }

    private fun node(tag: String) = compose.onNodeWithTag(tag)
    private fun click(tag: String) = node(tag).performClick()

    // Read through a second connection to distinguish autosave from local editor state.
    private fun persisted(check: (Board) -> Boolean): Board {
        var snapshot = Board()
        compose.waitUntil(8_000) {
            snapshot = runBlocking { reader.load() }
            check(snapshot)
        }
        return snapshot
    }

    @Test
    fun trailingAddAndStableDockDuringRapidSwitches() {
        start()
        fun targets() = Page.entries.map { node("tab${it.name}").fetchSemanticsNode().boundsInRoot }
        val dock = targets()
        val add = node("add").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val trailing = dock.last()
        if (trailing.center.x > dock.first().center.x) assertTrue(add.left > dock[1].right)
        else assertTrue(add.right < dock[1].left)
        assertTrue(add.bottom < trailing.top)
        compose.mainClock.autoAdvance = false
        try {
            for (tab in listOf("tabProfile", "tabBoards", "tabCanvas")) {
                click(tab)
                compose.mainClock.advanceTimeBy(64)
                node(tab).assertIsSelected()
                assertEquals(dock, targets())
            }
        } finally {
            compose.mainClock.autoAdvance = true
        }
        click("add")
        node("title").assertIsDisplayed()
    }

    @Test
    fun boardsAndProfileFollowNavigation() {
        start()
        compose.onNodeWithText("Add your first idea").assertIsDisplayed()
        click("tabBoards")
        click("createBoard")
        node("confirmCreate").assertIsNotEnabled()
        node("boardName").performTextInput("Studio")
        click("confirmCreate")
        compose.waitUntil(10_000) { compose.onAllNodesWithTag("boardName").fetchSemanticsNodes().isEmpty() &&
            compose.onAllNodesWithTag("overview").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Studio").assertIsDisplayed()
        click("add")
        node("title").performTextInput("Secret title")
        click("save")
        click("tabProfile")
        node("profileMap").assertContentDescriptionContains("Ideas 1, boards 1, links 0", substring = true)
        val original = context.getSharedPreferences("profile", Context.MODE_PRIVATE).getString("name", "").orEmpty()
        click("editProfileName")
        node("profileName").performTextReplacement("Alex")
        click("saveProfileName")
        click("tabBoards")
        click("tabProfile")
        node("profileMap").assertContentDescriptionEquals("Alex. Catalyst. Ideas 1, boards 1, links 0")
        click("editProfileName")
        node("profileName").performTextReplacement(original)
        click("saveProfileName")
        node("shareProfile").assertIsDisplayed()
        click("tabBoards")
        click("createBoard")
        node("boardName").performTextInput("studio")
        node("confirmCreate").assertIsNotEnabled()
        compose.onNodeWithText("Cancel").performClick()
        click("board1")
        node("idea1").assertIsDisplayed()
    }

    @Test
    fun assignSelectAndRemoveCluster() {
        runBlocking {
            reader.save(Idea(1, "Scene", "", 0, 0f, 0f, 0f, 1, 1))
            reader.save(Idea(2, "Sound", "", 0, 0f, 180f, 0f, 2, 2))
        }
        start()
        click("idea1")
        node("cluster").performScrollTo().performClick()
        node("clusterName").performTextInput("Film")
        click("setCluster")
        click("save")
        persisted { it.ideas.first().cluster == "Film" }
        click("idea2")
        node("cluster").performScrollTo().performClick()
        compose.onNodeWithText("Film").performClick()
        click("save")
        persisted { it.ideas.all { note -> note.cluster == "Film" } }
        click("menu")
        compose.onNodeWithText("Film").performClick()
        click("idea2")
        node("cluster").performScrollTo().performClick()
        compose.onNodeWithText("Remove from cluster").performClick()
        click("save")
        persisted { it.ideas.last().cluster == null }
    }

    @Test
    fun blankInputAndAutosaveWithoutDone() {
        start()
        node("add").assertIsDisplayed().performClick()
        val tooLong = "x".repeat(MAX_TITLE + 1)
        node("title").assertIsFocused().performTextReplacement(tooLong)
        node("save").assertIsNotEnabled()
        node("title").performTextReplacement("   ")
        node("save").assertIsNotEnabled()
        click("closeEditor")
        assertEquals(Board(), runBlocking { reader.load() })

        click("add")
        node("body").performTextInput("A single line ✍")
        val saved = persisted { it.ideas.singleOrNull()?.body == "A single line ✍" }.ideas.single()
        click("closeEditor")
        click("idea${saved.id}")
        node("title").performTextInput("Draft")
        node("title").performTextReplacement(tooLong)
        node("title").assertTextContains("Draft")
        repeat(5) { node("body").performTextReplacement("Revision $it") }
        persisted { it.ideas.singleOrNull()?.let { idea -> idea.title == "Draft" && idea.body == "Revision 4" } == true }
        click("closeEditor")
        click("idea${saved.id}")
        node("title").assertTextContains("Draft")
        node("body").assertTextContains("Revision 4")
    }

    @Test
    fun captureFiveDifferentPapersAndNavigateByTitle() {
        start()
        val drafts = listOf(
            "Midnight train" to "",
            "" to "An untitled clue",
            "Visitor log" to "Look closer…\n".repeat(400),
            "Lighthouse" to "Keys, notes & a map 🗝",
            "Lost letter" to "Follow the postmark",
        )
        drafts.forEachIndexed { index, (title, body) ->
            click("add")
            if (title.isNotEmpty()) node("title").performTextInput(title)
            if (body.isNotEmpty()) node("body").performTextInput(body)
            click("color${(index + 1) % 5}")
            click("save")
        }
        val ideas = persisted { it.ideas.size == drafts.size && it.ideas.last().color == 0 }.ideas
        assertEquals(drafts, ideas.map { it.title to it.body })
        assertEquals(listOf(1, 2, 3, 4, 0), ideas.map { it.color })

        click("overview")
        click("search")
        node("query").performTextInput("untitled clue")
        node("noResults").assertIsDisplayed()
        node("query").performTextReplacement("GhThO")
        val target = ideas[3]
        node("result${target.id}").assertIsDisplayed().performClick()
        node("query").assertDoesNotExist()
        persisted {
            abs(it.camera.x - target.x) < 1f && abs(it.camera.y - target.y) < 1f && it.camera.zoom > 1f
        }
        click("idea${target.id}")
        node("title").assertTextContains("Lighthouse")
        node("body").assertTextContains("Keys, notes & a map 🗝")
    }

    @Test
    fun createTriangleRemoveAThreadAndDeleteConnectedIdea() {
        runBlocking {
            val a = Idea(1, "A", "", 0, 0f, -100f, 2f, 1, 1)
            reader.save(a)
            reader.save(a.copy(id = 2, title = "B", x = -100f, y = 100f))
            reader.save(a.copy(id = 3, title = "C", x = 100f, y = 100f))
        }
        start()
        click("overview")
        click("idea1")
        click("connect")
        click("idea1")
        click("idea2")
        click("idea2")
        click("idea3")
        click("finish")
        persisted { it.links == setOf(Link(1, 2), Link(1, 3)) }

        click("idea2")
        click("connect")
        click("idea3")
        click("finish")
        persisted { it.links == setOf(Link(1, 2), Link(1, 3), Link(2, 3)) }
        click("idea1")
        click("remove3")
        persisted { it.links == setOf(Link(1, 2), Link(2, 3)) }
        click("delete")
        click("cancelDelete")
        node("title").assertTextContains("A")
        click("delete")
        click("confirmDelete")
        val remaining = persisted { it.ideas.size == 2 }
        assertEquals(setOf(Link(2, 3)), remaining.links)
        assertEquals(listOf(2L, 3L), remaining.ideas.map { it.id })
    }
}
