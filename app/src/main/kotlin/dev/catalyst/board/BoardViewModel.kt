package dev.catalyst.board

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class BoardViewModel(
    private val store: BoardStore,
    private val state: SavedStateHandle,
) : ViewModel() {
    // The workspace observes card changes. Camera gestures only invalidate the
    // canvas layers and visibility calculations, even during a long pinch.
    internal var content by mutableStateOf<Board?>(null)
        private set
    private val viewportCamera = mutableStateOf(Camera())
    internal val cameraState: androidx.compose.runtime.State<Camera> get() = viewportCamera
    var board: Board?
        get() = content?.let { if (it.camera == viewportCamera.value) it else it.copy(camera = viewportCamera.value) }
        private set(value) {
            content = value
            if (value != null) viewportCamera.value = value.camera
        }
    var activeBoardId by mutableLongStateOf(1L)
        private set
    var switching by mutableStateOf(false)
        private set
    private var directory by mutableStateOf<List<BoardSummary>>(emptyList())
    val activeBoardName: String? get() = directory.firstOrNull { it.id == activeBoardId }?.name

    // The active board may have pending writes, so reflect its in-memory edits immediately.
    val boards: List<BoardSummary> by derivedStateOf {
        val current = content ?: return@derivedStateOf emptyList()
        directory.map { summary ->
            if (summary.id != activeBoardId) summary else summary.copy(
                ideas = current.ideas.map { MapIdea(it.id, it.displayName, it.color, it.cluster, it.x, it.y, it.updatedAt) },
                links = current.links,
            )
        }
    }
    var draft by mutableStateOf<Idea?>(null)
        private set
    var isNew by mutableStateOf(false)
        private set
    var source by mutableStateOf<Long?>(null)
        private set
    var action by mutableStateOf<BoardAction?>(null)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    var busy by mutableStateOf(false)
        private set
    var fileMessage by mutableStateOf<String?>(null)
        private set
    var generation by mutableIntStateOf(0)
        private set
    var lastConnection by mutableStateOf<Link?>(null)
        private set
    private var relatedTo: Long? = null
        set(value) {
            field = value
            state["relatedTo"] = value
        }

    private var sequence = 0L
    private var width = 360f
    private var height = 580f
    private var editJob: Job? = null
    private var cameraJob: Job? = null
    private var lastCamera = Camera()

    // Drain operations in order even when the Activity finishes while a save is in flight.
    private val writes = Channel<suspend () -> Unit>(Channel.UNLIMITED)
    private val retries = Channel<Unit>(Channel.CONFLATED)

    init {
        CoroutineScope(Dispatchers.Main.immediate).launch {
            try {
                for (write in writes) {
                    while (true) {
                        try {
                            write()
                            break
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Log.e("Catalyst", "Database operation failed", e)
                            error = if (board == null) "Couldn't open the board." else
                                "Changes aren't saved. Check your storage and try again."
                            if (retries.receiveCatching().isClosed) return@launch
                            error = null
                        }
                    }
                }
            } finally {
                store.close()
            }
        }
        enqueue {
            val data = store.workspace()
            store.cleanMedia()
            showWorkspace(data)
            val saved = data.board
            if ((state.get<Long>("boardId") ?: 1L) != activeBoardId) {
                edit(null)
                finishConnecting()
                return@enqueue
            }
            draft = saved.ideas.find { it.id == state.get<Long>("editor") }
            isNew = draft != null && state.get<Boolean>("new") == true
            source = saved.ideas.find { it.id == state.get<Long>("source") }?.id
            // A new, blank editor can outlive the process while the system photo picker is open.
            if (draft == null && state.get<Boolean>("new") == true) {
                createDraft(saved.ideas.find { it.id == state.get<Long>("relatedTo") })
            }
        }
    }

    private fun enqueue(write: suspend () -> Unit) {
        writes.trySend(write)
    }

    fun retry() { retries.trySend(Unit) }

    private fun showWorkspace(data: WorkspaceData) {
        lastConnection = null
        activeBoardId = data.activeId
        directory = data.summaries
        lastCamera = data.board.camera
        board = data.board
        action = null
        generation++
    }

    fun createBoard(name: String) {
        val clean = name.trim()
        if (clean.isBlank() || clean.length > MAX_BOARD_NAME || boards.any { it.name.equals(clean, true) }) return
        selectBoard(create = clean)
    }

    fun openBoard(id: Long, ideaId: Long? = null) {
        if (boards.none { it.id == id }) return
        selectBoard(id = id, ideaId = ideaId)
    }

    private fun selectBoard(id: Long? = null, create: String? = null, ideaId: Long? = null) {
        if (board == null || switching || busy || draft != null) return
        finishConnecting()
        flush()
        if (id == activeBoardId) {
            if (ideaId != null) locate(ideaId)
            return
        }
        // The same FIFO as autosave drains the old board before changing the write target.
        switching = true
        enqueue {
            showWorkspace(store.workspace(id, create))
            state["boardId"] = activeBoardId
            if (ideaId != null) locate(ideaId)
            switching = false
        }
    }

    private fun ensureFirstBoard() {
        if (directory.isEmpty()) {
            directory = listOf(BoardSummary(activeBoardId, FIRST_BOARD, emptyList(), emptySet()))
        }
    }

    fun viewport(w: Float, h: Float) {
        width = w
        height = h
    }

    fun camera(next: Camera) {
        if (busy || switching || directory.isEmpty() || content == null || viewportCamera.value == next) return
        viewportCamera.value = next
        cameraJob?.cancel()
        cameraJob = viewModelScope.launch {
            delay(150)
            saveCamera()
        }
    }

    private fun saveCamera() {
        val next = viewportCamera.value
        if (content != null && next != lastCamera) {
            lastCamera = next
            enqueue { store.saveCamera(next) }
        }
    }

    fun add() = createDraft(null)

    fun addRelated(id: Long) {
        if (draft?.id == id && draft?.hasContent == true) closeEditor()
        val parent = board?.ideas?.find { it.id == id } ?: return
        createDraft(parent)
    }

    // Existing cards and linked drafts belong to their graph. Adding one elsewhere
    // creates a distinct card, while a new unlinked idea has only one destination.
    internal val copyToBoard: Boolean
        get() {
            val note = draft ?: return false
            return !isNew || (note.hasContent && (relatedTo != null ||
                content?.links?.any { it.a == note.id || it.b == note.id } == true))
        }

    internal val canChooseBoard: Boolean
        get() {
            val note = draft ?: return false
            return note.hasContent || (isNew && content?.ideas?.none { it.id == note.id } == true)
        }

    internal fun chooseBoard(target: Long?, create: String?) {
        val note = draft ?: return
        if (busy || switching || !canChooseBoard) return
        if ((target == null) == (create == null)) return
        if (target != null && (target == activeBoardId || directory.none { it.id == target })) return
        if (create != null && (create.isBlank() || create.length > MAX_BOARD_NAME ||
                create != create.trim() || directory.any { it.name.equals(create, true) })) return
        val copy = copyToBoard
        flush()
        val moveFrom = if (!copy && note.hasContent) activeBoardId else null
        val saved = draft ?: return
        edit(null)
        switching = true
        enqueue {
            val (workspace, selected) = store.assignBoard(saved, target, create, moveFrom)
            showWorkspace(workspace)
            edit(selected, creating = true)
            switching = false
        }
    }

    private fun createDraft(parent: Idea?) {
        val current = board ?: return
        if (busy || switching || draft != null || source != null) return
        val (x, y) = current.freeSpot(parent)
        val id = (current.ideas.maxOfOrNull { it.id } ?: 0L) + 1
        val now = System.currentTimeMillis()
        edit(Idea(id, "", "", 0, x, y, 0f, now, now), true)
        relatedTo = parent?.id
    }

    private fun edit(idea: Idea?, creating: Boolean = false) {
        relatedTo = null
        if (idea != null) lastConnection = null
        draft = idea
        isNew = creating
        state["boardId"] = activeBoardId
        state["editor"] = idea?.id
        state["new"] = creating
    }

    fun change(next: Idea) {
        if (draft?.id != next.id) return
        val mediaChanged = draft?.photo != next.photo || draft?.voice != next.voice
        draft = next
        editJob?.cancel()
        if (mediaChanged) {
            saveDraft()
            return
        }
        editJob = viewModelScope.launch {
            delay(220)
            saveDraft()
        }
    }

    private fun saveDraft() {
        val idea = draft ?: return
        val current = board ?: return
        if (!idea.hasContent) return
        val old = current.ideas.find { it.id == idea.id }
        if (old == idea) return
        val saved = idea.copy(updatedAt = System.currentTimeMillis())
        ensureFirstBoard()
        draft = saved
        val parent = relatedTo
        val thread = parent?.let { Link.between(it, saved.id) }
        if (thread != null) {
            lastConnection = thread
            relatedTo = null
        }
        board = current.copy(links = if (thread == null) current.links else current.links + thread,
            ideas = if (old == null) current.ideas + saved else
            current.ideas.map { if (it.id == saved.id) saved else it })
        enqueue { store.save(saved, parent) }
    }

    fun closeEditor() {
        val note = draft ?: return
        if (isNew && !note.hasContent) {
            delete()
            return
        }
        flush()
        val current = board ?: return
        if (isNew && (!current.camera.contains(note, width, height) || current.camera.zoom < .55f)) {
            if (current.fitsNearby(width, height)) overview()
            else action = BoardAction(++sequence, note.id, current.camera.zoom.coerceIn(.85f, 1.25f))
        }
        edit(null)
    }

    fun tap(id: Long) {
        if (busy || switching) return
        val current = board ?: return
        val target = current.ideas.find { it.id == id } ?: return
        val from = source
        if (from == null) {
            if (draft != null) closeEditor()
            edit(target)
        } else if (from != id) {
            val link = Link.between(from, id)
            if (link in current.links) return
            board = current.copy(links = current.links + link)
            lastConnection = link
            enqueue { store.connect(link) }
        }
    }

    fun startConnecting() {
        val note = draft ?: return
        if (!note.hasContent || board?.ideas?.none { it.id != note.id } != false) return
        closeEditor()
        source = note.id
        state["source"] = note.id
        overview()
    }

    fun finishConnecting() {
        source = null
        state.remove<Long>("source")
    }

    fun removeLink(id: Long) {
        val from = draft?.id ?: return
        if (from == id) return
        unlink(Link.between(from, id))
    }

    fun clearUndo() { lastConnection = null }

    fun undoConnection() {
        if (busy || switching) return
        lastConnection?.let { unlink(it) }
    }

    private fun unlink(link: Link) {
        val current = board ?: return
        if (lastConnection == link) lastConnection = null
        if (link !in current.links) return
        board = current.copy(links = current.links - link)
        enqueue { store.disconnect(link) }
    }

    fun delete() {
        val id = draft?.id ?: return
        val current = board ?: return
        editJob?.cancel()
        lastConnection = null
        edit(null)
        if (current.ideas.none { it.id == id }) return
        val remaining = current.ideas.filterNot { it.id == id }
        board = current.copy(
            ideas = remaining,
            links = current.links.filterTo(mutableSetOf()) { it.a != id && it.b != id },
        )
        enqueue { store.delete(id) }
        if (remaining.isEmpty()) camera(Camera())
    }

    fun move(id: Long, x: Float, y: Float) {
        if (busy || switching) return
        val current = board ?: return
        val now = System.currentTimeMillis()
        board = current.copy(ideas = current.ideas.map {
            if (it.id == id) it.copy(x = x, y = y, updatedAt = now) else it
        })
        enqueue { store.move(id, x, y, now) }
    }

    internal fun transfer(context: Context, task: BoardTask, uri: Uri) {
        if (busy || switching || draft != null || source != null) return
        val snapshot = board ?: return
        lastConnection = null
        flush()
        busy = true
        enqueue {
            try {
                require(uri.scheme == "content")
                when (task) {
                    BoardTask.Export -> {
                        BoardFiles.export(context, snapshot, uri)
                        context.getSharedPreferences("profile", Context.MODE_PRIVATE).edit()
                            .putBoolean("exportedBoard", true).apply()
                    }
                    BoardTask.Backup -> BoardFiles.backup(context, snapshot, uri)
                    BoardTask.Restore -> {
                        val restored = BoardFiles.restore(context, uri)
                        store.replace(restored)
                        ensureFirstBoard()
                        lastCamera = restored.camera
                        action = null
                        generation++
                        board = restored
                    }
                }
                fileMessage = task.success
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("Catalyst", "$task failed: ${e.javaClass.simpleName} at " +
                    e.stackTrace.firstOrNull { it.className.startsWith("dev.catalyst.") })
                fileMessage = if (task == BoardTask.Restore)
                    "Restore failed. Check the backup and available space. Your board is unchanged."
                else "Couldn’t save the file. Check the destination and available space."
            } finally {
                busy = false
            }
        }
    }

    fun dismissMessage() { fileMessage = null }

    internal suspend fun search(query: String, all: Boolean): List<SearchHit> {
        val id = activeBoardId
        val current = board?.ideas.orEmpty()
        val others = if (all) directory.filter { it.id != id } else emptyList()
        val name = activeBoardName ?: FIRST_BOARD
        return kotlinx.coroutines.withContext(Dispatchers.Default) {
            buildList {
                addAll(searchBoard(id, name, current, query))
                for (other in others) {
                    addAll(searchBoard(other.id, other.name, store.otherIdeas(other.id), query))
                }
            }
        }
    }

    fun focusCluster(name: String) { action = BoardAction(++sequence, null, cluster = name) }
    fun overview() { action = BoardAction(++sequence, null) }
    fun locate(id: Long) { action = BoardAction(++sequence, id) }
    fun handled() { action = null }

    fun flush() {
        editJob?.cancel()
        cameraJob?.cancel()
        saveDraft()
        saveCamera()
    }

    override fun onCleared() {
        flush()
        writes.close()
        retries.close()
    }
}
