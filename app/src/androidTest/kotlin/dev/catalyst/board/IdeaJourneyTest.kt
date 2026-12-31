package dev.catalyst.board

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.core.content.edit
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
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasTestTag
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
    private val preferences = context.getSharedPreferences("profile", Context.MODE_PRIVATE)
    private val seenBefore = preferences.getBoolean("starPromptSeen", false)
    private val daysBefore = preferences.getInt("starDaysLeft", 0)
    private val lastDayBefore = preferences.getLong("starLastDay", 0)
    private val opened = mutableListOf<String>()
    private val browser = object : UriHandler {
        override fun openUri(uri: String) { opened.add(uri) }
    }

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(object : ExternalResource() {
        override fun before() {
            preferences.edit {
                putBoolean("starPromptSeen", true)
                remove("starDaysLeft")
                remove("starLastDay")
            }
        }

        override fun after() {
            preferences.edit {
                putBoolean("starPromptSeen", seenBefore)
                if (daysBefore > 0) {
                    putInt("starDaysLeft", daysBefore)
                    putLong("starLastDay", lastDayBefore)
                } else {
                    remove("starDaysLeft")
                    remove("starLastDay")
                }
            }
            reader.close()
            context.deleteDatabase(name)
        }
    }).around(compose)

    private fun start() {
        compose.setContent {
            val model = viewModel<BoardViewModel> { BoardViewModel(BoardStore(context, name), createSavedStateHandle()) }
            CompositionLocalProvider(LocalUriHandler provides browser) { CatalystApp(model) }
        }
        compose.waitUntil(10_000) { compose.onAllNodesWithTag("add").fetchSemanticsNodes().isNotEmpty() }
    }

    private fun node(tag: String) = compose.onNodeWithTag(tag)
    private fun awaitTag(tag: String) {
        compose.waitUntil(8000) { compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun scrollTo(tag: String) {
        node("profileList").performScrollToNode(hasTestTag(tag))
    }

    private fun click(tag: String) = node(tag).performClick()

    @Test
    fun starInviteOpensOnlyTheProjectOnExplicitTap() {
        preferences.edit { remove("starPromptSeen") }
        runBlocking { reader.save(Idea(1, "Scene", "", 0, 0f, 0f, 0f, 1, 1)) }
        runBlocking {
            reader.save(Idea(2, "Other", "", 0, 0f, 200f, 0f, 2, 2))
            reader.connect(Link(1, 2))
        }
        start()
        compose.onNodeWithText("Enjoying Catalyst?").assertDoesNotExist()
        click("tabProfile")
        node("starInvite").assertIsDisplayed()
        compose.onNodeWithText("Enjoying Catalyst?").assertIsDisplayed()
        assertTrue(opened.isEmpty())
        compose.onNodeWithText("Open GitHub").performClick()
        compose.onNodeWithText("Enjoying Catalyst?").assertDoesNotExist()
        assertEquals(listOf("https://github.com/hirak8918/Catalyst"), opened)
        assertTrue(preferences.getBoolean("starPromptSeen", false))
    }

    @Test
    fun noInviteOnEmptyCanvasAndProfileLinkStillWorks() {
        preferences.edit { remove("starPromptSeen") }
        start()
        compose.onNodeWithText("Enjoying Catalyst?").assertDoesNotExist()
        assertTrue(!preferences.getBoolean("starPromptSeen", false))
        click("tabProfile")
        scrollTo("github")
        node("github").performScrollTo().performClick()
        assertEquals(listOf("https://github.com/hirak8918/Catalyst"), opened)
        assertTrue(preferences.getBoolean("starPromptSeen", false))
    }

    @Test
    fun deferredInvitationReturnsOnCanvasWithoutReopeningProfile() {
        preferences.edit {
            remove("starPromptSeen")
            putInt("starDaysLeft", 1)
            putLong("starLastDay", java.time.LocalDate.now().toEpochDay() - 1)
        }
        start()
        node("starInvite").assertIsDisplayed()
        click("starLater")
        node("starInvite").assertDoesNotExist()
        click("tabProfile")
        node("starInvite").assertDoesNotExist()
    }

    @Test
    fun invitationWaitsForMilestoneAndDecliningPersists() {
        preferences.edit { remove("starPromptSeen") }
        val session = mutableStateOf(0)
        val blocked = mutableStateOf(true)
        compose.setContent {
            CompositionLocalProvider(LocalUriHandler provides browser) {
                androidx.compose.runtime.key(session.value) { StarPrompt(blocked.value) }
            }
        }
        val invite = compose.onNodeWithText("No thanks")
        invite.assertDoesNotExist()
        compose.runOnIdle { blocked.value = false }
        invite.assertIsDisplayed()
        invite.performClick()
        invite.assertDoesNotExist()
        compose.runOnIdle { session.value++ }
        invite.assertDoesNotExist()
        assertTrue(opened.isEmpty())
    }

    @Test
    fun laterWaitsForThreeDistinctDaysOfUseAndRespectsBlockingDialogs() {
        preferences.edit { remove("starPromptSeen") }
        val blocked = mutableStateOf(false)
        compose.setContent { StarPrompt(blocked.value) }
        click("starLater")
        node("starInvite").assertDoesNotExist()
        val day = preferences.getLong("starLastDay", 0)
        assertTrue(day > 0)
        compose.runOnIdle {
            for (offset in listOf(0L, 0L, 1L, 1L, 9L)) recordStarUsage(preferences, day + offset)
        }
        node("starInvite").assertDoesNotExist()
        compose.runOnIdle { blocked.value = true }
        compose.runOnIdle { recordStarUsage(preferences, day + 10) }
        node("starInvite").assertDoesNotExist()
        compose.runOnIdle { blocked.value = false }
        node("starInvite").assertIsDisplayed()
        click("starLater")
        compose.runOnIdle { for (offset in 1L..3L) recordStarUsage(preferences, day + offset) }
        node("starInvite").assertIsDisplayed()
        compose.onNodeWithText("No thanks").performClick()
        node("starInvite").assertDoesNotExist()
    }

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
        node("editProfileName").assertIsDisplayed().performClick()
        node("profileName").performTextReplacement("Alex")
        click("saveProfileName")
        click("tabBoards")
        click("tabProfile")
        node("profileMap").assertContentDescriptionEquals("Alex. Catalyst. Ideas 1, boards 1, links 0")
        click("shareProfile")
        click("editShareName")
        node("profileName").performTextReplacement(original)
        click("saveProfileName")
        awaitTag("sharePreview")
        compose.onNodeWithText("Cancel").performClick()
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
    fun editorCanChooseANewOrExistingBoardWithoutDuplicatingADraft() {
        start()
        click("add")
        node("chooseBoard").performScrollTo().performClick()
        node("newBoardName").performTextInput("Scripts")
        click("assignBoard")
        compose.waitUntil(8000) { runBlocking { reader.workspace().summaries.singleOrNull()?.name == "Scripts" } }
        awaitTag("body")
        node("body").performTextInput("A late train")
        click("save")
        persisted { it.ideas.size == 1 }
        click("tabBoards")
        click("createBoard")
        node("boardName").performTextInput("Sound")
        click("confirmCreate")
        awaitTag("add")
        click("add")
        node("body").performTextInput("Radio")
        persisted { it.ideas.singleOrNull()?.body == "Radio" }
        node("chooseBoard").performScrollTo().performClick()
        click("pickBoard1")
        click("assignBoard")
        persisted { it.ideas.size == 2 }
        awaitTag("save")
        click("save")
        runBlocking {
            assertEquals(setOf("A late train", "Radio"), reader.load().ideas.map { it.body }.toSet())
            assertTrue(reader.otherIdeas(2).isEmpty())
        }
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
        compose.onNodeWithText("Remove from group").performClick()
        click("save")
        persisted { it.ideas.last().cluster == null }
    }

    @Test
    fun blankInputAndAutosaveWithoutDone() {
        start()
        node("add").assertIsDisplayed().performClick()
        val tooLong = "x".repeat(MAX_TITLE + 1)
        node("body").assertIsFocused()
        node("title").performTextReplacement(tooLong)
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
        awaitTag("result2")
        node("result2").assertIsDisplayed()
        node("query").performTextReplacement("GhThO")
        val target = ideas[3]
        awaitTag("result${target.id}")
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
    fun relatedDraftAndUndoKeepBothIdeas() {
        start()
        click("emptyWrite")
        node("body").performTextInput("Night train")
        node("connect").assertDoesNotExist()
        click("save")
        click("relatedIdea")
        click("closeEditor")
        assertEquals(1, runBlocking { reader.load() }.ideas.size)
        click("idea1")
        click("related")
        node("body").performTextInput("Station lights")
        click("save")
        val pair = persisted { it.ideas.size == 2 && it.links == setOf(Link(1, 2)) }
        assertTrue(pair.ideas.first().y != pair.ideas.last().y)
        click("undoLink")
        persisted { it.ideas.size == 2 && it.links.isEmpty() }
        click("idea1")
        click("connect")
        click("idea2")
        click("undoLink")
        click("finish")
        persisted { it.ideas.size == 2 && it.links.isEmpty() }
    }

    @Test
    fun profileSearchCrossesBoardsAndPreviewIsOptional() {
        runBlocking {
            reader.save(Idea(1, "First", "Platform at midnight", 0, 0f, 0f, 0f, 1, 1))
            reader.workspace(create = "Scripts")
            reader.save(Idea(1, "Second", "Opening scene", 0, 0f, 0f, 0f, 2, 2))
        }
        start()
        click("tabProfile")
        click("shareProfile")
        awaitTag("sharePreview")
        node("sharePreview").assertIsDisplayed()
        compose.onNodeWithText("Cancel").performClick()
        scrollTo("darkMode")
        click("darkMode")
        click("darkMode")
        scrollTo("findIdea")
        click("findIdea")
        node("query").performTextInput("midnight")
        awaitTag("result1-1")
        click("result1-1")
        compose.waitUntil(8000) { compose.onAllNodesWithTag("idea1").fetchSemanticsNodes().isNotEmpty() &&
            runBlocking { reader.load().ideas.firstOrNull()?.title == "First" } }
        node("idea1").assertContentDescriptionContains("First")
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
