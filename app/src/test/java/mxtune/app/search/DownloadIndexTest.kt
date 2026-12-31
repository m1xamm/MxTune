package mxtune.app.search

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadIndexTest {
    private val snapshot = mapOf("first" to 1L, "second" to 2L, "alias" to 2L)

    @Test
    fun inaccessibleLibrarySkipsQueries() = runBlocking {
        val stale = staleDownloads(snapshot, { false }) { throw AssertionError("Unexpected query") }
        assertTrue(stale.isEmpty())
    }

    @Test
    fun accessLostDuringReadKeepsIndex() = runBlocking {
        var readable = true
        val stale = staleDownloads(snapshot, { readable }) {
            readable = false
            setOf(1L)
        }
        assertTrue(stale.isEmpty())
    }

    @Test
    fun missingCursorOrProviderFailureKeepsIndex() = runBlocking {
        assertTrue(staleDownloads(snapshot, { true }) { null }.isEmpty())
        assertTrue(staleDownloads(snapshot, { true }) { throw SecurityException() }.isEmpty())
        assertTrue(staleDownloads(snapshot, { true }) { throw IllegalStateException() }.isEmpty())
    }

    @Test
    fun incompleteBatchDiscardsEarlierFindings() = runBlocking {
        val large = (1L..1200L).associateBy { it.toString() }
        var batches = 0
        val stale = staleDownloads(large, { true }) {
            batches++
            if (batches == 1) emptySet() else null
        }
        assertEquals(2, batches)
        assertTrue(stale.isEmpty())
    }

    @Test
    fun completeReadRemovesOnlyUnchangedMissingEntries() = runBlocking {
        val stale = staleDownloads(snapshot, { true }) {
            assertEquals(listOf(1L, 2L), it)
            setOf(1L)
        }
        assertEquals(mapOf("second" to 2L, "alias" to 2L), stale)
        val current = snapshot + mapOf("second" to 3L, "new" to 2L)
        assertEquals(mapOf("first" to 1L, "second" to 3L, "new" to 2L), current.withoutStaleDownloads(stale))
    }

    @Test
    fun successfulEmptyReadMarksAllEntriesStale() = runBlocking {
        assertEquals(snapshot, staleDownloads(snapshot, { true }) { emptySet() })
    }

    @Test(expected = CancellationException::class)
    fun cancellationPropagates() {
        runBlocking { staleDownloads(snapshot, { true }) { throw CancellationException() } }
    }
}
