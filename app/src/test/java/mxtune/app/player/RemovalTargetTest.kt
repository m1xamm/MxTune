package mxtune.app.player

import mxtune.app.data.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RemovalTargetTest {
    private val tracks =
        listOf(
            Track(1L, "one", "", 1000L),
            Track(2L, "two", "", 2000L),
            Track(3L, "three", "", 3000L),
        )

    @Test
    fun removingCurrentPlaysNext() {
        assertEquals(2L, removalTargetId(tracks, 0, true, 1L, 2L))
    }

    @Test
    fun removingCurrentLastFallsBackToPrevious() {
        assertEquals(2L, removalTargetId(tracks, 2, true, 3L, null))
    }

    @Test
    fun removingOtherTrackKeepsCurrent() {
        assertEquals(3L, removalTargetId(tracks, 0, false, 3L, null))
    }

    @Test
    fun removingOnlyTrackHasNoTarget() {
        assertNull(removalTargetId(tracks.take(1), 0, true, 1L, null))
    }
}
