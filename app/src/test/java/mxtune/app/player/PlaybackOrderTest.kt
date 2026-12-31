package mxtune.app.player

import mxtune.app.data.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackOrderTest {
    private val library = (1L..20L).map { Track(it, "", "", 180000L) }

    @Test
    fun preservesPreviousDefaults() {
        val settings = PlaybackSettings()
        assertTrue(settings.saveQueue && settings.rememberPosition && settings.pauseDisconnect)
        assertFalse(settings.crossfade || settings.smoothPause || settings.continueLibrary ||
            settings.resumeHeadphones || settings.avoidRecent || settings.pauseOnDuck)
    }

    @Test
    fun defersRecentWithoutLosingTracks() {
        assertEquals(listOf(3L, 5L, 2L, 4L, 1L),
            listOf(1L, 3L, 2L, 4L, 5L).deferRecent(listOf(2L, 4L, 1L)) { it })
        assertEquals(listOf(2L, 1L), listOf(1L, 2L).deferRecent(listOf(2L, 1L)) { it })
    }

    @Test
    fun continuationSkipsPreviousTrackAndHandlesEmptyLibrary() {
        assertTrue(nextLibraryQueue(emptyList(), 1L, emptyList()).isEmpty())
        assertTrue(nextLibraryQueue(library.take(1), 1L, emptyList()).isEmpty())
        repeat(100) {
            val next = nextLibraryQueue(library, 3L, listOf(1L, 2L))
            assertEquals(library.toSet(), next.toSet())
            assertEquals(listOf(1L, 2L, 3L), next.takeLast(3).map { it.id })
        }
    }

    @Test
    fun restoresShuffleByIdEvenAfterReorderOrRemoval() {
        assertEquals(SavedCycle(listOf(1, 2, 0), 1),
            restoreCycle(library.take(3).reversed(), 1L, "2,4|1,7,3"))
        assertEquals(SavedCycle(listOf(0), 0), restoreCycle(library, 1L, "|1"))
        assertNull(restoreCycle(library, 2L, "2|1,3"))
        assertNull(restoreCycle(library, 1L, ""))
    }
}
