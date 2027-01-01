package dev.catalyst.board

import android.os.Bundle
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.runtime.SideEffect
import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.core.content.edit
import kotlinx.coroutines.delay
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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel

enum class Capture { Text, Photo, Voice }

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
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("profile", Context.MODE_PRIVATE) }
    LifecycleResumeEffect(prefs) {
        recordStarUsage(prefs)
        onPauseOrDispose {}
    }
    val systemDark = isSystemInDarkTheme()
    var dark by remember(systemDark) { mutableStateOf(prefs.getBoolean("dark", systemDark)) }
    CatalystTheme(dark) {
        Box(Modifier.fillMaxSize()) {
            BoardSurface()
            val updater: UpdateViewModel = viewModel()
            val board = model.content
            if (board != null) {
                Workspace(model, board, updater, dark) {
                    dark = !dark
                    prefs.edit { putBoolean("dark", dark) }
                }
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
private fun Workspace(model: BoardViewModel, board: Board, updater: UpdateViewModel, dark: Boolean, toggleDark: () -> Unit) {
    var page by rememberSaveable { mutableStateOf(Page.Canvas) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var menu by rememberSaveable { mutableStateOf(false) }
    val source = model.source?.let { id -> board.ideas.find { it.id == id } }
    val draft = model.draft
    val covered = draft != null || searching
    var capture by rememberSaveable { mutableStateOf(Capture.Text) }
    var quick by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("profile", Context.MODE_PRIVATE) }
    val activity = LocalActivity.current
    LaunchedEffect(activity, covered, dark, quick) {
        activity?.window?.let {
            val bars = WindowCompat.getInsetsController(it, it.decorView)
            bars.isAppearanceLightStatusBars = (!covered || quick) && !dark
            bars.isAppearanceLightNavigationBars = (!covered || quick) && !dark
        }
    }
    val density = LocalDensity.current.density
    val haptics = LocalHapticFeedback.current

    BackHandler(enabled = page != Page.Canvas) { page = Page.Canvas }
    BackHandler(enabled = source != null && !covered) { model.finishConnecting() }
    val boardScroll = rememberLazyGridState()
    val profileScroll = rememberLazyListState()
    // Keep one active page and a stationary dock. A rapid switch abandons
    // the previous motion without retaining its map, input handlers or dialogs.
    var previousPage by remember { mutableStateOf(page) }
    val direction = remember(page) { page.ordinal.compareTo(previousPage.ordinal) }
    SideEffect { previousPage = page }
    val layoutDirection = LocalLayoutDirection.current
    val arrival = remember(page) { Animatable(if (direction == 0) 1f else 0f) }
    LaunchedEffect(page) {
        if (arrival.value < 1f) arrival.animateTo(1f, tween(190, easing = snap))
    }
    Column(
        Modifier.fillMaxSize()
            .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))
            .then(if (covered) Modifier.clearAndSetSemantics {} else Modifier),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.weight(1f).fillMaxWidth().graphicsLayer {
            val remaining = 1f - arrival.value
            alpha = 1f - .48f * remaining
            val sign = if (layoutDirection == LayoutDirection.Rtl) -direction else direction
            translationX = sign * 14.dp.toPx() * remaining
        }, horizontalAlignment = Alignment.CenterHorizontally) {
            if (model.switching) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            } else when (page) {
                Page.Boards -> BoardsPage(model.boards, model.activeBoardId, Modifier.weight(1f), boardScroll,
                    create = { model.createBoard(it); page = Page.Canvas },
                    open = { model.openBoard(it); page = Page.Canvas })
                Page.Profile -> ProfilePage(model.boards, updater::check, Modifier.weight(1f), profileScroll,
                    dark, toggleDark, findIdea = { searching = true },
                    inviteBlocked = covered || model.busy || model.error != null || updater.status != null,
                    showInvite = model.boards.any { it.links.isNotEmpty() } || prefs.getBoolean("exportedBoard", false)) { id, idea ->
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
                            EmptyBoard(onAdd = { quick = it == Capture.Text; capture = it; model.add() })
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
                                camera = model.cameraState,
                            )
                        }
                    }
                    if (source == null) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(Modifier.weight(1f)) {
                                board.ideas.singleOrNull()?.let { only ->
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text("Hold to move · Pinch to zoom", style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onBackground.copy(.76f))
                                        LabelButton("Related idea", "relatedIdea", { model.addRelated(only.id) },
                                            Mark.Connect, !model.busy, MaterialTheme.colorScheme.onBackground,
                                            MaterialTheme.colorScheme.background)
                                    }
                                }
                            }
                            AddIdeaButton(!model.busy, model::add)
                        }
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
        if (quick) QuickThought(draft, model::change, onFinish = {
            quick = false
            if (draft.hasContent) haptics.performHapticFeedback(HapticFeedbackType.Confirm)
            model.closeEditor()
        }, onMore = {
            capture = it
            quick = false
        }) else IdeaEditor(
            idea = draft,
            isNew = model.isNew,
            boards = model.boards,
            activeBoardId = model.activeBoardId,
            copyToBoard = model.copyToBoard,
            canChooseBoard = model.canChooseBoard,
            onChooseBoard = model::chooseBoard,
            linked = linked,
            clusters = remember(board.ideas) { board.ideas.mapNotNull { it.cluster }.distinct().sorted() },
            onChange = model::change,
            onClose = closeWithPreview(draft) {
                capture = Capture.Text
                if (draft.hasContent && model.isNew) haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                model.closeEditor()
            },
            capture = capture,
            onCaptureHandled = { capture = Capture.Text },
            onRelated = { model.addRelated(draft.id) },
            canConnect = board.ideas.any { it.id != draft.id },
            onDelete = model::delete,
            onConnect = model::startConnecting,
            onRemove = model::removeLink,
            onOpen = model::tap,
        )
    }
    if (searching) {
        IdeaSearch(model, page == Page.Profile, onClose = { searching = false }, onPick = { hit ->
            searching = false
            page = Page.Canvas
            model.openBoard(hit.boardId, hit.ideaId)
        })
    }
    // A deferred invitation can return on the canvas, even without another Profile visit.
    if (page == Page.Canvas) {
        StarPrompt(reminderOnly = true, blocked = covered || menu || source != null ||
            model.switching || model.busy || model.error != null || model.fileMessage != null ||
            model.lastConnection != null || updater.status != null)
    }
    val last = model.lastConnection
    if (last != null && !covered && !menu && page == Page.Canvas && !model.busy) {
        val accessibility = LocalAccessibilityManager.current
        val notice = remember(last) { Animatable(0f) }
        LaunchedEffect(notice) { notice.animateTo(1f, tween(165, easing = snap)) }
        LaunchedEffect(last) {
            delay(accessibility?.calculateRecommendedTimeoutMillis(5000L, containsText = true, containsControls = true) ?: 5000L)
            model.clearUndo()
        }
        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars).padding(horizontal = 16.dp, vertical = 68.dp),
            contentAlignment = Alignment.TopCenter) {
            Snackbar(modifier = Modifier.graphicsLayer {
                alpha = notice.value
                translationY = -10.dp.toPx() * (1f - notice.value)
            }, action = {
                TextButton(onClick = model::undoConnection, modifier = Modifier.testTag("undoLink")) {
                    Text("Undo", color = MaterialTheme.colorScheme.inversePrimary)
                }
            }) { Text("Ideas connected") }
        }
    }
}
