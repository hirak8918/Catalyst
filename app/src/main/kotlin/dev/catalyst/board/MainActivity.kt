package dev.catalyst.board

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.core.view.WindowCompat
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.light(0, 0), SystemBarStyle.light(0, 0))
        setContent {
            val app = LocalContext.current.applicationContext
            CatalystApp(viewModel { BoardViewModel(BoardStore(app), createSavedStateHandle()) })
        }
    }
}

@Composable
fun CatalystApp(model: BoardViewModel) {
    LifecycleResumeEffect(model) { onPauseOrDispose { model.flush() } }
    CatalystTheme {
        Box(Modifier.fillMaxSize()) {
            BoardSurface()
            val updater: UpdateViewModel = viewModel()
            val board = model.board
            if (board != null) {
                Workspace(model, board, updater)
                if (model.draft == null && !model.busy && model.error == null) UpdateDialogs(updater)
            }
            model.error?.let { message ->
                AlertDialog(
                    onDismissRequest = {},
                    title = { Text("Board unavailable") },
                    text = { Text(message) },
                    confirmButton = { TextButton(onClick = model::retry) { Text("Retry") } },
                )
            }
        }
    }
}

@Composable
private fun Workspace(model: BoardViewModel, board: Board, updater: UpdateViewModel) {
    var page by rememberSaveable { mutableStateOf(Page.Canvas) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var menu by rememberSaveable { mutableStateOf(false) }
    val source = model.source?.let { id -> board.ideas.find { it.id == id } }
    val draft = model.draft
    val covered = draft != null || searching
    // Decide once at launch so saving a note never interrupts the editing session.
    val offerStar = rememberSaveable {
        page == Page.Canvas && !covered && !menu && source == null &&
            model.boards.any { it.ideas.isNotEmpty() }
    }
    if (offerStar) {
        StarPrompt(blocked = updater.status != null || model.error != null || model.busy)
    }
    val activity = LocalActivity.current
    LaunchedEffect(activity, covered) {
        activity?.window?.let {
            val bars = WindowCompat.getInsetsController(it, it.decorView)
            bars.isAppearanceLightStatusBars = !covered
            bars.isAppearanceLightNavigationBars = !covered
        }
    }
    val density = LocalDensity.current.density
    val haptics = LocalHapticFeedback.current

    BackHandler(enabled = page != Page.Canvas) { page = Page.Canvas }
    BackHandler(enabled = source != null && !covered) { model.finishConnecting() }
    val boardScroll = rememberLazyGridState()
    val profileScroll = rememberLazyListState()
    Column(
        Modifier.fillMaxSize()
            .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))
            .then(if (covered) Modifier.clearAndSetSemantics {} else Modifier),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (model.switching) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        } else when (page) {
            Page.Boards -> BoardsPage(model.boards, model.activeBoardId, Modifier.weight(1f), boardScroll,
                create = { model.createBoard(it); page = Page.Canvas },
                open = { model.openBoard(it); page = Page.Canvas })
            Page.Profile -> ProfilePage(model.boards, updater::check, Modifier.weight(1f), profileScroll) { id, idea ->
                model.openBoard(id, idea)
                page = Page.Canvas
            }
            Page.Canvas -> {
                BoardHeader(model.activeBoardName,
                    onSearch = { searching = true }, onOverview = model::overview,
                    onMenu = { model.finishConnecting(); menu = true })
                Box(Modifier.weight(1f).fillMaxWidth().onSizeChanged {
                    model.viewport(it.width / density, it.height / density)
                }) {
                    if (board.ideas.isEmpty()) {
                        EmptyBoard()
                    } else key(model.generation) {
                        InvestigationBoard(
                            board, source?.id, model.action, model::camera, model::move,
                            onTap = { id ->
                                val before = model.board?.links
                                model.tap(id)
                                if (before !== model.board?.links) {
                                    haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                                }
                            },
                            modifier = Modifier.fillMaxSize(),
                            onHandled = model::handled,
                        )
                    }
                }
                if (source == null) {
                    Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp), contentAlignment = Alignment.CenterEnd) {
                        AddIdeaButton(!model.busy, model::add)
                    }
                }
            }
        }
        if (source != null) {
            ConnectBar(source, model::finishConnecting, Modifier.padding(top = 8.dp, bottom = 16.dp))
        } else {
            NavigationPill(page, !model.switching && !model.busy) { page = it }
        }
    }

    BoardMenu(model, board, menu) { menu = false }
    if (draft != null) key(draft.id) {
        val linked = remember(board.ideas, board.links, draft.id) {
            board.ideas.filter { it.id != draft.id && Link.between(it.id, draft.id) in board.links }
        }
        IdeaEditor(
            idea = draft,
            isNew = model.isNew,
            linked = linked,
            clusters = remember(board.ideas) { board.ideas.mapNotNull { it.cluster }.distinct().sorted() },
            onChange = model::change,
            onClose = closeWithPreview(draft, model::closeEditor),
            onDelete = model::delete,
            onConnect = model::startConnecting,
            onRemove = model::removeLink,
            onOpen = model::tap,
        )
    }
    if (searching) {
        IdeaSearch(board.ideas, onClose = { searching = false }, onPick = {
            searching = false
            model.locate(it)
        })
    }
}
