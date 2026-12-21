package dev.catalyst.board

import android.util.Log
import androidx.compose.runtime.getValue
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
import kotlin.random.Random

class BoardViewModel(
    private val store: BoardStore,
    private val state: SavedStateHandle,
) : ViewModel() {
    var board by mutableStateOf<Board?>(null)
        private set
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
            val saved = store.load()
            lastCamera = saved.camera
            board = saved
            draft = saved.ideas.find { it.id == state.get<Long>("editor") }
            isNew = draft != null && state.get<Boolean>("new") == true
            source = saved.ideas.find { it.id == state.get<Long>("source") }?.id
        }
    }

    private fun enqueue(write: suspend () -> Unit) {
        writes.trySend(write)
    }

    fun retry() { retries.trySend(Unit) }

    fun viewport(w: Float, h: Float) {
        width = w
        height = h
    }

    fun camera(next: Camera) {
        val current = board ?: return
        if (next == current.camera) return
        board = current.copy(camera = next)
        cameraJob?.cancel()
        cameraJob = viewModelScope.launch {
            delay(150)
            saveCamera()
        }
    }

    private fun saveCamera() {
        val next = board?.camera ?: return
        if (next != lastCamera) {
            lastCamera = next
            enqueue { store.saveCamera(next) }
        }
    }

    fun add() {
        val current = board ?: return
        if (draft != null || source != null) return
        val (x, y) = current.freeSpot()
        val id = (current.ideas.maxOfOrNull { it.id } ?: 0L) + 1
        val now = System.currentTimeMillis()
        val tilt = (1.2f + Random.nextFloat() * 2.3f) * if (id % 2 == 1L) -1 else 1
        edit(Idea(id, "", "", current.ideas.size % paperColors.size, x, y, tilt, now, now), true)
    }

    private fun edit(idea: Idea?, creating: Boolean = false) {
        draft = idea
        isNew = creating
        state["editor"] = idea?.id
        state["new"] = creating
    }

    fun change(next: Idea) {
        if (draft?.id != next.id) return
        draft = next
        editJob?.cancel()
        editJob = viewModelScope.launch {
            delay(220)
            saveDraft()
        }
    }

    private fun saveDraft() {
        val idea = draft ?: return
        val current = board ?: return
        if (idea.title.isBlank() && idea.body.isBlank()) return
        val old = current.ideas.find { it.id == idea.id }
        if (old == idea) return
        val saved = idea.copy(updatedAt = System.currentTimeMillis())
        draft = saved
        board = current.copy(ideas = if (old == null) current.ideas + saved else
            current.ideas.map { if (it.id == saved.id) saved else it })
        enqueue { store.save(saved) }
    }

    fun closeEditor() {
        val note = draft ?: return
        if (isNew && note.title.isBlank() && note.body.isBlank()) {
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
            enqueue { store.connect(link) }
        }
    }

    fun startConnecting() {
        val note = draft ?: return
        if (note.title.isBlank() && note.body.isBlank()) return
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
        val current = board ?: return
        if (from == id) return
        val link = Link.between(from, id)
        board = current.copy(links = current.links - link)
        enqueue { store.disconnect(link) }
    }

    fun delete() {
        val id = draft?.id ?: return
        val current = board ?: return
        editJob?.cancel()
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
        val current = board ?: return
        val now = System.currentTimeMillis()
        board = current.copy(ideas = current.ideas.map {
            if (it.id == id) it.copy(x = x, y = y, updatedAt = now) else it
        })
        enqueue { store.move(id, x, y, now) }
    }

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
