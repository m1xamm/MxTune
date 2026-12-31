package mxtune.app.player

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Test

class PreviewTasksTest {
    @Test
    fun reselectingTrackIgnoresFirstRequest() = runBlocking {
        val tasks = PreviewTasks(this)
        val waiting = CompletableDeferred<Unit>()
        val events = mutableListOf<String>()
        for (track in listOf("a-old", "b")) {
            tasks.resolve {
                waiting.await()
                events += track
            }
            yield()
        }
        tasks.resolve { events += "a-new" }
        waiting.complete(Unit)
        yield()
        assertEquals(listOf("a-new"), events)
    }

    @Test
    fun stopCancelsPendingSourceAndTicker() = runBlocking {
        val tasks = PreviewTasks(this)
        val waiting = CompletableDeferred<Unit>()
        tasks.resolve {
            waiting.await()
            error("Playback after stop")
        }
        tasks.watchPosition(true) { error("Tick after stop") }
        yield()
        tasks.stop()
        waiting.complete(Unit)
        yield()
    }
}
