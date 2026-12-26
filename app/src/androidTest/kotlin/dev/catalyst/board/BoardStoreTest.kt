package dev.catalyst.board

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import android.util.Log
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlin.system.measureNanoTime
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BoardStoreTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val database = "store-test-${System.nanoTime()}.db"

    private fun open() = BoardStore(context, database)

    private fun legacyBoard(populated: Boolean) {
        context.openOrCreateDatabase(database, Context.MODE_PRIVATE, null).use { sql ->
            sql.execSQL("""CREATE TABLE ideas(id INTEGER PRIMARY KEY NOT NULL, title TEXT NOT NULL,
                body TEXT NOT NULL, color INTEGER NOT NULL, x REAL NOT NULL, y REAL NOT NULL,
                rotation REAL NOT NULL, createdAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL,
                photo TEXT, voice TEXT, cluster TEXT)""")
            sql.execSQL("""CREATE TABLE links(a INTEGER NOT NULL REFERENCES ideas(id) ON DELETE CASCADE,
                b INTEGER NOT NULL REFERENCES ideas(id) ON DELETE CASCADE, PRIMARY KEY(a,b))""")
            sql.execSQL("CREATE INDEX index_links_b ON links(b)")
            sql.execSQL("CREATE TABLE viewport(id INTEGER PRIMARY KEY NOT NULL, x REAL NOT NULL, y REAL NOT NULL, zoom REAL NOT NULL)")
            sql.execSQL("INSERT INTO viewport VALUES (1,12,44,0.75)")
            if (populated) {
                sql.execSQL("""INSERT INTO ideas VALUES
                    (1,'Photo','',1,0,1,2,1,1,'image.jpg',NULL,'Field'),
                    (2,'Audio','',0,100,200,-2,2,2,NULL,'audio.m4a','Field')""")
                sql.execSQL("INSERT INTO links VALUES (1,2)")
            }
            sql.version = 2
        }
    }

    @Test
    fun emptyLegacyCanvasDoesNotCountAsABoardAndExplicitEmptyBoardPersists() = runBlocking<Unit> {
        legacyBoard(populated = false)
        open().use { store ->
            assertTrue(store.workspace().summaries.isEmpty())
            assertEquals(Board(), store.load())
            store.workspace(create = "Sketches")
            for (bad in listOf("sketches", "  ", "x".repeat(MAX_BOARD_NAME + 1))) {
                assertTrue(runCatching { store.workspace(create = bad) }.isFailure)
            }
        }
        open().use { store ->
            assertEquals("Sketches", store.workspace().summaries.single().name)
            assertEquals(Board(), store.load())
        }
    }

    @Test
    fun lateAutosaveFromPreviousActivityStaysOnItsOwnBoard() = runBlocking<Unit> {
        open().use { first ->
            first.workspace(create = "First")
            first.save(idea(1))
            open().use { second ->
                second.workspace(create = "Second")
                second.save(idea(1).copy(title = "Other"))
                first.save(idea(1).copy(title = "Late edit"))
                assertEquals("Other", second.load().ideas.single().title)
                assertEquals("Late edit", second.workspace(id = 1).board.ideas.single().title)
            }
        }
    }

    @Test
    fun boardSwitchAndRestoreIsolateLinksCameraAndMediaAcrossUpgrade() = runBlocking<Unit> {
        legacyBoard(populated = true)
        val old = Board(
            listOf(
                Idea(1, "Photo", "", 1, 0f, 1f, 2f, 1, 1, photo = "image.jpg", cluster = "Field"),
                Idea(2, "Audio", "", 0, 100f, 200f, -2f, 2, 2, voice = "audio.m4a", cluster = "Field"),
            ),
            setOf(Link(1, 2)), Camera(12f, 44f, .75f),
        )
        val next = Board(listOf(idea(1), idea(2)), setOf(Link(1, 2)), Camera(4f, 5f, 2f))
        open().use { store ->
            assertEquals(old, store.load())
            val second = store.workspace(create = "Sketches")
            assertEquals(2L, second.activeId)
            assertEquals(Board(), second.board)
            val prior = second.summaries.first()
            assertEquals("My board", prior.name)
            assertEquals(listOf("Photo", "Audio"), prior.ideas.map { it.title })
            assertEquals(old.links, prior.links)
            store.save(idea(1))
            // The other board's idea #2 cannot satisfy the same foreign key on this one.
            assertTrue(runCatching { store.connect(Link(1, 2)) }.isFailure)
            store.replace(next)
            assertTrue(runCatching { store.replace(next.copy(ideas = listOf(idea(1)))) }.isFailure)
            assertEquals(next, store.load())

            val media = File(context.cacheDir, database + "-media")
            check(media.mkdir())
            try {
                val files = listOf("image.jpg", "audio.m4a", "old.jpg").map { File(media, it) }
                files.forEach { check(it.createNewFile() && it.setLastModified(1L)) }
                store.cleanMedia(media)
                assertEquals(listOf(true, true, false), files.map { it.exists() })
            } finally {
                media.deleteRecursively()
            }
        }
        open().use { store ->
            assertEquals(2L, store.workspace().activeId)
            assertEquals(next, store.load())
            store.delete(1)
            assertTrue(store.load().links.isEmpty())
            assertEquals(old, store.workspace(id = 1).board)
        }
        open().use { store ->
            assertEquals(old, store.load())
            assertEquals(listOf(idea(2)), store.workspace(id = 2).board.ideas)
        }
    }

    @Test
    fun upgradeKeepsNotesLinksAndCameraAndFailedRestoreRollsBack() = runBlocking<Unit> {
        context.openOrCreateDatabase(database, Context.MODE_PRIVATE, null).use { sql ->
            sql.execSQL("CREATE TABLE ideas(id INTEGER PRIMARY KEY NOT NULL, title TEXT NOT NULL, body TEXT NOT NULL, color INTEGER NOT NULL, x REAL NOT NULL, y REAL NOT NULL, rotation REAL NOT NULL, createdAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL)")
            sql.execSQL("CREATE TABLE links(a INTEGER NOT NULL REFERENCES ideas(id) ON DELETE CASCADE, b INTEGER NOT NULL REFERENCES ideas(id) ON DELETE CASCADE, PRIMARY KEY(a,b))")
            sql.execSQL("CREATE INDEX index_links_b ON links(b)")
            sql.execSQL("CREATE TABLE viewport(id INTEGER PRIMARY KEY NOT NULL, x REAL NOT NULL, y REAL NOT NULL, zoom REAL NOT NULL)")
            sql.execSQL("INSERT INTO ideas VALUES (1,'One','Draft',1,0,1,2,1,1),(2,'Two','',0,100,200,-2,2,2)")
            sql.execSQL("INSERT INTO links VALUES (1,2)")
            sql.execSQL("INSERT INTO viewport VALUES (1,12,44,0.75)")
            sql.version = 1
        }
        open().use { store ->
            val prior = store.load()
            assertEquals(listOf("One", "Two"), prior.ideas.map { it.title })
            assertEquals(Camera(12f, 44f, .75f), prior.camera)
            assertEquals(setOf(Link(1, 2)), prior.links)
            assertTrue(prior.ideas.all { it.photo == null && it.voice == null && it.cluster == null })
            val updated = prior.copy(ideas = listOf(idea(4).copy(title = "", body = "", photo = "pic.jpg", cluster = "Film")))
            assertTrue(runCatching { store.replace(updated) }.isFailure)
            assertEquals(prior, store.load())
            store.replace(updated.copy(links = emptySet()))
            assertEquals(updated.copy(links = emptySet()), store.load())
        }
    }

    @After
    fun cleanUp() {
        context.deleteDatabase(database)
    }

    private fun idea(id: Long) = Idea(
        id, "Field note #$id", "Look for a connection to earlier observations.", (id % 5).toInt(),
        (id % 20) * 200f, (id / 20) * 180f, -2.5f, id, id,
    )

    @Test
    fun reopenRestoresEditsPositionsLinksAndViewport() = runBlocking<Unit> {
        val moved = idea(1).copy(title = "Sketch #1", body = "", x = -451.5f, y = 305f, updatedAt = 20)
        val edited = idea(2).copy(title = "", body = "✒".repeat(MAX_BODY), color = 4, updatedAt = 15)
        val camera = Camera(-250.5f, 90f, 0.65f)
        val links = setOf(Link(1, 2), Link(1, 3), Link(2, 3))
        open().use { store ->
            assertEquals(Board(), store.load())
            for (id in 1L..3L) store.save(idea(id))
            for (link in links) store.connect(link)
            store.connect(Link.between(3, 2))
            store.save(moved.copy(x = 0f, y = 0f, updatedAt = 10))
            store.move(1, moved.x, moved.y, moved.updatedAt)
            store.save(edited)
            store.saveCamera(Camera())
            store.saveCamera(camera)
        }
        open().use { store ->
            assertEquals(Board(listOf(moved, edited, idea(3)), links, camera), store.load())
            store.disconnect(Link(1, 3))
            assertEquals(links - Link(1, 3), store.load().links)
            store.connect(Link(1, 3))
            store.delete(2)
            assertEquals(Board(listOf(moved, idea(3)), setOf(Link(1, 3)), camera), store.load())
        }
    }

    @Test
    fun rejectsDanglingLinksEmptyEditsAndInvalidGeometry() = runBlocking<Unit> {
        open().use { store ->
            val original = idea(1)
            store.save(original)
            val orphan = runCatching { store.connect(Link(1, 2)) }.exceptionOrNull()
            assertTrue("Expected a foreign key violation, got $orphan", orphan is SQLiteConstraintException)
            assertTrue(runCatching { store.save(original.copy(title = " ", body = "\n")) }.isFailure)
            assertTrue(runCatching { store.save(original.copy(body = "a".repeat(MAX_BODY + 1))) }.isFailure)
            assertTrue(runCatching { store.saveCamera(Camera(zoom = 0f)) }.isFailure)
            assertTrue(runCatching { store.move(1, Float.NaN, 0f, 10) }.isFailure)
            assertEquals(Board(listOf(original)), store.load())
        }
    }

    @Test
    fun measureConnectedBoards() = runBlocking<Unit> {
        open().use { store ->
            var size = 0L
            for (count in listOf(10L, 50L, 100L, 500L)) {
                val writes = measureNanoTime {
                    for (id in (size + 1)..count) {
                        store.save(idea(id))
                        if (id > 1) store.connect(Link(id - 1, id))
                        if (id > 2) store.connect(Link(id - 2, id))
                    }
                }
                val board = store.load()
                assertEquals(count, board.ideas.size.toLong())
                assertEquals(count * 2 - 3, board.links.size.toLong())
                val reads = List(9) { measureNanoTime { store.load() } }
                val searches = List(101) {
                    val term = if (it % 2 == 0) "NOTE #$count" else "no match"
                    val started = System.nanoTime()
                    val found = searchIdeas(board.ideas, term)
                    val time = System.nanoTime() - started
                    assertEquals(if (it % 2 == 0) 1 else 0, found.size)
                    time
                }
                Log.i(
                    "CatalystPerf",
                    "notes=$count links=${board.links.size} add_${count - size}_ms=${writes / 1e6} " +
                        "median_load_ms=${reads.sorted()[4] / 1e6} median_search_ms=${searches.sorted()[50] / 1e6}",
                )
                size = count
            }
        }
    }
}
