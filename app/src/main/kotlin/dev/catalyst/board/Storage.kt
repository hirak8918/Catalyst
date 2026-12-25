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
import androidx.room.withTransaction
import java.io.Closeable
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// Keep even a full note of multibyte text within Android's SQLite cursor window.
const val MAX_CLUSTER = 60
const val MAX_TITLE = 512
const val MAX_BODY = 200_000

@Entity(tableName = "ideas")
data class Idea(
    @PrimaryKey val id: Long,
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
    body.take(100).ifBlank { if (photo != null) "Photo" else "Voice note" }
}

@Entity(
    tableName = "links",
    primaryKeys = ["a", "b"],
    foreignKeys = [
        ForeignKey(Idea::class, ["id"], ["a"], onDelete = ForeignKey.CASCADE),
        ForeignKey(Idea::class, ["id"], ["b"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("b")],
)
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
    return if (term.isEmpty()) ideas else ideas.filter { it.title.contains(term, ignoreCase = true) }
}

@Entity(tableName = "viewport")
internal data class Viewport(@Embedded val camera: Camera, @PrimaryKey val id: Int = 1)

@Dao
internal interface BoardDao {
    @Query("SELECT * FROM ideas ORDER BY createdAt, id")
    suspend fun ideas(): List<Idea>

    @Query("SELECT * FROM links")
    suspend fun links(): List<Link>

    @Query("SELECT * FROM viewport WHERE id = 1")
    suspend fun viewport(): Viewport?

    // REPLACE deletes the old row, which would also delete all its threads.
    @Upsert
    suspend fun save(idea: Idea)

    @Query("UPDATE ideas SET x = :x, y = :y, updatedAt = :updatedAt WHERE id = :id")
    suspend fun move(id: Long, x: Float, y: Float, updatedAt: Long)

    @Query("DELETE FROM ideas WHERE id = :id")
    suspend fun delete(id: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun connect(link: Link)

    @Query("DELETE FROM ideas")
    suspend fun clear()

    @Delete
    suspend fun disconnect(link: Link)

    @Upsert
    suspend fun saveViewport(viewport: Viewport)
}

@Database(entities = [Idea::class, Link::class, Viewport::class], version = 2,
    autoMigrations = [AutoMigration(from = 1, to = 2)])
internal abstract class CatalystDatabase : RoomDatabase() {
    abstract fun boardDao(): BoardDao
}

class BoardStore(context: Context, name: String = "catalyst.db") : Closeable {
    private val media = if (name == "catalyst.db") File(context.filesDir, "media") else null
    private val db = Room.databaseBuilder(context.applicationContext, CatalystDatabase::class.java, name).build()
    private val dao = db.boardDao()

    suspend fun load(): Board = db.withTransaction {
        Board(dao.ideas(), dao.links().toSet(), dao.viewport()?.camera ?: Camera())
    }

    suspend fun save(idea: Idea) {
        require(idea.hasContent && idea.color in paperColors.indices)
        require(idea.cluster == null || (idea.cluster.isNotBlank() && idea.cluster.length <= MAX_CLUSTER))
        require(idea.title.length <= MAX_TITLE && idea.body.length <= MAX_BODY)
        require(idea.x.isFinite() && idea.y.isFinite() && idea.rotation.isFinite())
        dao.save(idea)
    }

    suspend fun move(id: Long, x: Float, y: Float, updatedAt: Long) {
        require(x.isFinite() && y.isFinite())
        dao.move(id, x, y, updatedAt)
    }

    suspend fun delete(id: Long) = dao.delete(id)
    suspend fun connect(link: Link) = dao.connect(link)
    suspend fun disconnect(link: Link) = dao.disconnect(link)

    suspend fun saveCamera(camera: Camera) {
        require(camera.x.isFinite() && camera.y.isFinite() && camera.zoom.isFinite() && camera.zoom > 0)
        dao.saveViewport(Viewport(camera))
    }

    suspend fun replace(board: Board) = db.withTransaction {
        dao.clear()
        board.ideas.forEach { save(it) }
        board.links.forEach { connect(it) }
        saveCamera(board.camera)
    }

    // Only sweep after loading committed data. A grace period protects imports in progress.
    internal suspend fun cleanMedia(board: Board) = withContext(Dispatchers.IO) {
        val used = board.ideas.flatMap { listOfNotNull(it.photo, it.voice) }.toSet()
        val cutoff = System.currentTimeMillis() - 86_400_000L
        media?.listFiles()?.forEach {
            if (it.name !in used && it.lastModified() < cutoff && it.isFile) it.delete()
        }
    }

    override fun close() = db.close()
}
