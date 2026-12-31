package mxtune.app.data

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtworkRequestsTest {
    @Test
    fun samplingBoundsLongestSideAndKeepsSmallImages() {
        assertEquals(1, artworkSampleSize(128, 512, 512))
        assertEquals(2, artworkSampleSize(1024, 300, 512))
        assertEquals(4, artworkSampleSize(600, 1025, 512))
        assertEquals(8, artworkSampleSize(4000, 4000, 512))
        assertEquals(1 shl 22, artworkSampleSize(Int.MAX_VALUE, 1, 512))
    }

    @Test
    fun concurrentReadersReuseResultAndRespectConcurrencyLimit() = runBlocking {
        val requests = ArtworkRequests<Int>(3)
        val results = mutableMapOf<Int, Int>()
        var loads = 0
        var peak = 0
        var running = 0
        val values = List(200) { index ->
            async {
                val key = index % 10
                requests.run(key) {
                    results[key] ?: run {
                        loads++
                        running++
                        peak = maxOf(running, peak)
                        yield()
                        running--
                        results[key] = key
                        key
                    }
                }
            }
        }.awaitAll()
        assertEquals(10, loads)
        assertEquals(3, peak)
        assertTrue(values.withIndex().all { it.index % 10 == it.value })
    }

    @Test(timeout = 3000)
    fun cancellingWaiterAndOwnerReleasesKeyAndPermit() = runBlocking {
        val requests = ArtworkRequests<String>(1)
        val blocked = CompletableDeferred<Unit>()
        val owner = launch { requests.run("a") { blocked.await() } }
        yield()
        val waiter = launch { requests.run("a") { error("Cancelled") } }
        val next = async { requests.run("a") { 42 } }
        yield()
        waiter.cancelAndJoin()
        owner.cancelAndJoin()
        assertEquals(42, next.await())
        assertEquals(43, requests.run("b") { 43 })
    }
}
