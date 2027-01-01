package dev.catalyst.board

import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Size
import androidx.test.core.app.ActivityScenario
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.sin
import kotlin.math.sqrt

class BoardCanvasLoadTest {
    private fun connectedBoard(count: Int): Board {
        val cols = ceil(sqrt(count * .6)).toInt()
        val ideas = List(count) { i ->
            Idea(
                i.toLong(), "Idea $i", "Collect an observation and follow the next thread.",
                i % 5, i % cols * 230f, i / cols * 205f, (i % 7) - 3f, 0, 0,
            )
        }
        val links = buildSet {
            for (i in 1L until count.toLong()) {
                if (i % cols != 0L) add(Link(i - 1, i))
                if (i >= cols) add(Link(i - cols, i))
            }
        }
        return Board(ideas, links)
    }

    // Drive the actual viewport on real vsync, outside the Compose test clock.
    // These intervals measure update cadence, not GPU presentation or a device guarantee.
    @Test fun panAndZoomConnectedBoards() {
        val finished = CountDownLatch(1)
        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.setContent {
                    var board by remember { mutableStateOf(Board()) }
                    val camera = remember { mutableStateOf(Camera()) }
                    CatalystTheme {
                        BoardSurface()
                        InvestigationBoard(board, null, null, {}, { _, _, _ -> }, {}, camera = camera)
                    }
                    LaunchedEffect(Unit) {
                        for (count in listOf(10, 50, 100, 500)) {
                            val data = connectedBoard(count)
                            val overview = BoardAction(0, null).destination(data.ideas, Size(400f, 690f))!!
                            board = data
                            camera.value = overview
                            repeat(10) { withFrameNanos { } }
                            val intervals = LongArray(60)
                            var previous = withFrameNanos { it }
                            for (i in intervals.indices) {
                                val wave = sin(i * PI / 30).toFloat()
                                camera.value = overview.copy(
                                    x = overview.x + 20 * wave / overview.zoom,
                                    zoom = overview.zoom * (1f + .18f * wave),
                                )
                                val now = withFrameNanos { it }
                                intervals[i] = now - previous
                                previous = now
                            }
                            intervals.sort()
                            val runtime = Runtime.getRuntime()
                            val heapMb = (runtime.totalMemory() - runtime.freeMemory()) / (1024 * 1024)
                            val rate = 1e9 / intervals.average()
                            Log.i("CatalystPerf", "ideas=$count links=${data.links.size} " +
                                "updates/s=$rate p95_ms=${intervals[56] / 1e6} used_heap_MiB=$heapMb")
                        }
                        finished.countDown()
                    }
                }
            }
            assertTrue("Board stopped responding during pan and zoom", finished.await(120, TimeUnit.SECONDS))
        }
    }
}
