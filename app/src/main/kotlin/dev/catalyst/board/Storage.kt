package dev.catalyst.board

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase
import java.io.Closeable
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// Keep even a full note of multibyte text within Android's SQLite cursor window.
const val MAX_CLUSTER = 60
const val MAX_TITLE = 512
const val MAX_BODY = 200_000

data class Idea(
    val id: Long,
    val title: String,
    val body: String,
    val color: Int,
    val x: Float,
    val y: Float,
    val rotation: Float,
    val createdAt: Long,
    val updatedAt: Long,
    val photo: String? = null,
    val voice: String? = null,
    val cluster: String? = null,
)

internal val Idea.hasContent get() = title.isNotBlank() || body.isNotBlank() || photo != null || voice != null
internal val Idea.displayName get() = title.ifBlank {
    body.trimStart().take(100).substringBefore('\n').ifBlank { if (photo != null) "Photo" else "Voice note" }
}

data class Link(val a: Long, val b: Long) {
    init {
        require(a < b) { "A thread needs two different IDs in ascending order" }
    }

    companion object {
        fun between(first: Long, second: Long) = Link(minOf(first, second), maxOf(first, second))
    }
}

data class Camera(val x: Float = 0f, val y: Float = 0f, val zoom: Float = 1f)

data class Board(
    val ideas: List<Idea> = emptyList(),
    val links: Set<Link> = emptySet(),
    val camera: Camera = Camera(),
)

fun searchIdeas(ideas: List<Idea>, query: String): List<Idea> {
    val term = query.trim()
    return if (term.isEmpty()) ideas else ideas.filter {
        it.title.contains(term, true) || it.body.contains(term, true) || it.cluster?.contains(term, true) == true
    }
}

const val MAX_BOARD_NAME = 60
internal const val FIRST_BOARD = "My board"

data class MapIdea(
    val id: Long, val title: String, val color: Int, val cluster: String?, val x: Float, val y: Float, val updatedAt: Long = 0,
)

data class BoardSummary(val id: Long, val name: String, val ideas: List<MapIdea>, val links: Set<Link>) {
    val updatedAt: Long get() = ideas.maxOfOrNull { it.updatedAt } ?: 0
}

internal data class WorkspaceData(val activeId: Long, val board: Board, val summaries: List<BoardSummary>)

@Entity(tableName = "boards")
internal data class SavedBoard(
    @PrimaryKey val id: Long,
    val name: String,
    val active: Boolean = true,
    @Embedded val camera: Camera = Camera(),
)

// Note IDs are local to a board, including IDs inside previously exported backups.
@Entity(
    tableName = "board_ideas",
    primaryKeys = ["boardId", "id"],
    foreignKeys = [ForeignKey(SavedBoard::class, ["id"], ["boardId"], onDelete = ForeignKey.CASCADE)],
)
internal data class SavedIdea(val boardId: Long, @Embedded val idea: Idea)

@Entity(
    tableName = "board_links",
    primaryKeys = ["boardId", "a", "b"],
    foreignKeys = [
        ForeignKey(SavedIdea::class, ["boardId", "id"], ["boardId", "a"], onDelete = ForeignKey.CASCADE),
        ForeignKey(SavedIdea::class, ["boardId", "id"], ["boardId", "b"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("boardId", "b")],
)
internal data class SavedLink(val boardId: Long, @Embedded val link: Link)

internal data class SummaryIdea(val boardId: Long, @Embedded val idea: MapIdea)

@Dao
internal interface BoardDao {
    @Query("SELECT * FROM boards ORDER BY id")
    suspend fun boards(): List<SavedBoard>

    @Query("SELECT * FROM boards WHERE active = 1 LIMIT 1")
    suspend fun active(): SavedBoard?

    @Query("UPDATE boards SET active = (id = :id)")
    suspend fun select(id: Long)

    @Insert
    suspend fun create(board: SavedBoard)

    @Query("SELECT id, title, body, color, x, y, rotation, createdAt, updatedAt, photo, voice, cluster FROM board_ideas WHERE boardId = :boardId ORDER BY createdAt, id")
    suspend fun ideas(boardId: Long): List<Idea>

    @Query("SELECT a,b FROM board_links WHERE boardId = :boardId")
    suspend fun links(boardId: Long): List<Link>

    @Query("SELECT boardId, id, CASE WHEN trim(title) = '' THEN substr(body, 1, 72) ELSE title END AS title, color, cluster, x, y, updatedAt FROM board_ideas WHERE boardId != :active ORDER BY boardId, createdAt, id")
    suspend fun mapIdeas(active: Long): List<SummaryIdea>

    @Query("SELECT * FROM board_links WHERE boardId != :active")
    suspend fun mapLinks(active: Long): List<SavedLink>

    @Query("SELECT photo FROM board_ideas WHERE photo IS NOT NULL UNION SELECT voice FROM board_ideas WHERE voice IS NOT NULL")
    suspend fun attachments(): List<String>

    // REPLACE deletes the old row, which would also delete all its threads.
    @Upsert
    suspend fun save(idea: SavedIdea)

    @Query("UPDATE board_ideas SET x = :x, y = :y, updatedAt = :updatedAt WHERE boardId = :boardId AND id = :id")
    suspend fun move(boardId: Long, id: Long, x: Float, y: Float, updatedAt: Long)

    @Query("DELETE FROM board_ideas WHERE boardId = :boardId AND id = :id")
    suspend fun delete(boardId: Long, id: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun connect(link: SavedLink)

    @Query("DELETE FROM board_ideas WHERE boardId = :boardId")
    suspend fun clear(boardId: Long)

    @Delete
    suspend fun disconnect(link: SavedLink)

    @Query("UPDATE boards SET x = :x, y = :y, zoom = :zoom WHERE id = :id")
    suspend fun saveCamera(id: Long, x: Float, y: Float, zoom: Float)
}

private val multipleBoards = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("""CREATE TABLE boards (
            id INTEGER NOT NULL PRIMARY KEY, name TEXT NOT NULL, active INTEGER NOT NULL,
            x REAL NOT NULL, y REAL NOT NULL, zoom REAL NOT NULL)""")
        db.execSQL("""CREATE TABLE board_ideas (
            boardId INTEGER NOT NULL, id INTEGER NOT NULL, title TEXT NOT NULL, body TEXT NOT NULL,
            color INTEGER NOT NULL, x REAL NOT NULL, y REAL NOT NULL, rotation REAL NOT NULL,
            createdAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL, photo TEXT, voice TEXT, cluster TEXT,
            PRIMARY KEY(boardId,id), FOREIGN KEY(boardId) REFERENCES boards(id) ON DELETE CASCADE)""")
        db.execSQL("""CREATE TABLE board_links (
            boardId INTEGER NOT NULL, a INTEGER NOT NULL, b INTEGER NOT NULL, PRIMARY KEY(boardId,a,b),
            FOREIGN KEY(boardId,a) REFERENCES board_ideas(boardId,id) ON DELETE CASCADE,
            FOREIGN KEY(boardId,b) REFERENCES board_ideas(boardId,id) ON DELETE CASCADE)""")
        db.execSQL("CREATE INDEX index_board_links_boardId_b ON board_links(boardId,b)")
        // An empty legacy canvas should still offer the user their first board.
        db.execSQL("""INSERT INTO boards SELECT 1, 'My board', 1,
            COALESCE((SELECT x FROM viewport WHERE id = 1),0),
            COALESCE((SELECT y FROM viewport WHERE id = 1),0),
            COALESCE((SELECT zoom FROM viewport WHERE id = 1),1) WHERE EXISTS(SELECT 1 FROM ideas)""")
        db.execSQL("""INSERT INTO board_ideas SELECT 1, id, title, body, color, x, y, rotation,
            createdAt, updatedAt, photo, voice, cluster FROM ideas""")
        db.execSQL("INSERT INTO board_links SELECT 1, a, b FROM links")
        db.execSQL("DROP TABLE links")
        db.execSQL("DROP TABLE ideas")
        db.execSQL("DROP TABLE viewport")
    }
}

@Database(entities = [SavedBoard::class, SavedIdea::class, SavedLink::class], version = 3,
    autoMigrations = [AutoMigration(from = 1, to = 2)])
internal abstract class CatalystDatabase : RoomDatabase() {
    abstract fun boardDao(): BoardDao
}

class BoardStore(context: Context, name: String = "catalyst.db") : Closeable {
    private val media = if (name == "catalyst.db") File(context.filesDir, "media") else null
    private val db = Room.databaseBuilder(context.applicationContext, CatalystDatabase::class.java, name)
        .addMigrations(multipleBoards).build()
    private val dao = db.boardDao()
    // A draining editor can outlive its Activity. Keep its writes pinned to that
    // workspace even if a new Activity selects a different board in the meantime.
    private var writeTarget: Long? = null

    private suspend fun read(row: SavedBoard?): Board = if (row == null) Board() else
        Board(dao.ideas(row.id), dao.links(row.id).toSet(), row.camera)

    internal suspend fun otherIdeas(boardId: Long): List<Idea> = dao.ideas(boardId)

    suspend fun load(): Board = db.withTransaction { read(dao.active()) }

    internal suspend fun workspace(id: Long? = null, create: String? = null): WorkspaceData =
        db.withTransaction { selectWorkspace(id, create) }
            .also { writeTarget = if (it.summaries.isEmpty()) null else it.activeId }

    private suspend fun selectWorkspace(id: Long?, create: String?): WorkspaceData {
        val rows = dao.boards().toMutableList()
        val selected = when {
            create != null -> {
                require(create.isNotBlank() && create.length <= MAX_BOARD_NAME && create == create.trim())
                require(rows.none { it.name.equals(create, ignoreCase = true) })
                val row = SavedBoard((rows.lastOrNull()?.id ?: 0) + 1, create)
                dao.create(row)
                rows.add(row)
                row
            }
            id != null -> rows.first { it.id == id }
            else -> rows.firstOrNull { it.active }
        } ?: return WorkspaceData(1, Board(), emptyList())
        if (create != null || id != null) dao.select(selected.id)
        // Never bring inactive note bodies or media into memory for the profile.
        val ideas = dao.mapIdeas(selected.id).groupBy({ it.boardId }, { it.idea })
        val links = dao.mapLinks(selected.id).groupBy({ it.boardId }, { it.link })
        val summaries = rows.map {
            BoardSummary(it.id, it.name, ideas[it.id].orEmpty(), links[it.id].orEmpty().toSet())
        }
        return WorkspaceData(selected.id, read(selected), summaries)
    }

    // Draft autosave may have already written a row on the source board. Relocate it
    // atomically with the target selection so a failed write never loses the source.
    internal suspend fun assignBoard(
        draft: Idea, target: Long?, create: String?, moveFrom: Long?,
    ): Pair<WorkspaceData, Idea> = db.withTransaction {
        require((target == null) != (create == null))
        if (moveFrom != null) {
            require(moveFrom != target && draft.hasContent)
            require(dao.links(moveFrom).none { it.a == draft.id || it.b == draft.id })
            dao.delete(moveFrom, draft.id)
        }
        val data = selectWorkspace(target, create)
        val board = data.board
        val (x, y) = board.freeSpot()
        val next = draft.copy(
            id = (board.ideas.maxOfOrNull { it.id } ?: 0L) + 1,
            x = x, y = y, updatedAt = System.currentTimeMillis(),
        )
        if (!next.hasContent) return@withTransaction data to next
        save(data.activeId, next)
        data.copy(board = board.copy(ideas = board.ideas + next)) to next
    }.also { writeTarget = it.first.activeId }

    private suspend fun mutate(change: suspend (Long) -> Unit) {
        writeTarget = db.withTransaction {
            val id = writeTarget ?: dao.active()?.id ?: 1L.also { dao.create(SavedBoard(it, FIRST_BOARD)) }
            change(id)
            id
        }
    }

    private suspend fun save(boardId: Long, idea: Idea) {
        require(idea.hasContent && idea.color in paperColors.indices)
        require(idea.cluster == null || (idea.cluster.isNotBlank() && idea.cluster.length <= MAX_CLUSTER))
        require(idea.title.length <= MAX_TITLE && idea.body.length <= MAX_BODY)
        require(idea.x.isFinite() && idea.y.isFinite() && idea.rotation.isFinite())
        dao.save(SavedIdea(boardId, idea))
    }

    suspend fun save(idea: Idea, relatedTo: Long? = null) = mutate { id ->
        save(id, idea)
        // An idea and its initial thread must survive an interrupted save together.
        if (relatedTo != null) dao.connect(SavedLink(id, Link.between(relatedTo, idea.id)))
    }

    suspend fun move(id: Long, x: Float, y: Float, updatedAt: Long) = mutate {
        require(x.isFinite() && y.isFinite())
        dao.move(it, id, x, y, updatedAt)
    }

    suspend fun delete(id: Long) = mutate { dao.delete(it, id) }
    suspend fun connect(link: Link) = mutate { dao.connect(SavedLink(it, link)) }
    suspend fun disconnect(link: Link) = mutate { dao.disconnect(SavedLink(it, link)) }

    private suspend fun saveCamera(boardId: Long, camera: Camera) {
        require(camera.x.isFinite() && camera.y.isFinite() && camera.zoom.isFinite() && camera.zoom > 0)
        dao.saveCamera(boardId, camera.x, camera.y, camera.zoom)
    }

    suspend fun saveCamera(camera: Camera) = mutate { saveCamera(it, camera) }

    suspend fun replace(board: Board) = mutate { id ->
        dao.clear(id)
        board.ideas.forEach { save(id, it) }
        board.links.forEach { dao.connect(SavedLink(id, it)) }
        saveCamera(id, board.camera)
    }

    // Protect media on every board. A grace period protects imports in progress.
    internal suspend fun cleanMedia(directory: File? = media) = withContext(Dispatchers.IO) {
        if (directory == null) return@withContext
        val used = dao.attachments().toSet()
        val cutoff = System.currentTimeMillis() - 86_400_000L
        directory.listFiles()?.forEach {
            if (it.name !in used && it.lastModified() < cutoff && it.isFile) it.delete()
        }
    }

    override fun close() = db.close()
}
