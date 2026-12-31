package mxtune.app.player

import mxtune.app.history.ListenThreshold
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ListeningCounterTest {
    @Test
    fun changingThresholdKeepsCoverageAndAnAlreadyQualifiedListen() {
        val pass = ListeningCounter(ListenThreshold.Full, 0, 0, 120_000)
        assertNull(pass.sample(40_000, 40_000))
        pass.threshold = ListenThreshold.Half
        assertEquals(60_000L, pass.sample(60_000, 60_000))
        pass.threshold = ListenThreshold.Full
        assertEquals(68_000L, pass.sample(68_000, 68_000, playing = false))
    }

    @Test
    fun pausesAndBufferingDoNotAdvanceTheClock() {
        val pass = ListeningCounter(ListenThreshold.ThirtySeconds, 0, 0, 90_000)
        assertNull(pass.sample(20_000, 20_000, playing = false))
        assertNull(pass.sample(120_000, 20_000))
        assertNull(pass.sample(129_999, 29_999))
        assertEquals(30_000L, pass.sample(130_000, 30_000))
    }

    @Test
    fun activePlaybackCheckpointsAreCumulativeAndPauseFlushesOnce() {
        val pass = ListeningCounter(ListenThreshold.ThirtySeconds, 0, 0, 180_000)
        assertEquals(30_000L, pass.sample(30_000, 30_000))
        assertNull(pass.sample(44_999, 44_999))
        assertEquals(45_000L, pass.sample(45_000, 45_000))
        assertEquals(47_000L, pass.sample(47_000, 47_000, playing = false))
        assertNull(pass.sample(50_000, 47_000, playing = false))
    }

    @Test
    fun fastPlaybackUsesMediaCoverageForHalfButRealTimeForStatistics() {
        val pass = ListeningCounter(ListenThreshold.Half, 0, 0, 120_000)
        assertNull(pass.sample(29_999, 59_998))
        assertEquals(30_000L, pass.sample(30_000, 60_000))
        val timed = ListeningCounter(ListenThreshold.ThirtySeconds, 0, 0, 120_000)
        assertNull(timed.sample(15_000, 30_000))
        assertEquals(30_000L, timed.sample(30_000, 60_000))
    }

    @Test
    fun seeksAndReplayedSegmentsDoNotCountTowardsHalfTwice() {
        val pass = ListeningCounter(ListenThreshold.Half, 0, 0, 120_000)
        assertNull(pass.sample(20_000, 0, beforeSeekMs = 20_000))
        assertNull(pass.sample(40_000, 80_000, beforeSeekMs = 20_000))
        assertNull(pass.sample(79_999, 119_999))
        assertEquals(80_000L, pass.sample(80_000, 120_000, playing = false, completed = true))
    }

    @Test
    fun fullThresholdRequiresCompletionWithoutSkippedSections() {
        val skipped = ListeningCounter(ListenThreshold.Full, 0, 0, 120_000)
        assertNull(skipped.sample(5_000, 115_000, beforeSeekMs = 5_000))
        assertNull(skipped.sample(10_000, 120_000, playing = false, completed = true))
        val resumed = ListeningCounter(ListenThreshold.Full, 0, 60_000, 120_000)
        assertNull(resumed.sample(60_000, 120_000, playing = false, completed = true))
        val complete = ListeningCounter(ListenThreshold.Full, 0, 25, 120_000)
        assertNull(complete.sample(119_900, 119_925))
        assertEquals(119_975L, complete.sample(119_975, 120_000, playing = false, completed = true))
    }

    @Test
    fun naturalCompletionCountsShortTracksWithInitiallyUnknownDuration() {
        val pass = ListeningCounter(ListenThreshold.ThirtySeconds, 0, 0, -1)
        assertNull(pass.sample(5_000, 5_000))
        assertEquals(10_000L, pass.sample(10_000, 10_000, durationMs = 10_000, playing = false, completed = true))
    }

    @Test
    fun fadingTailCompletesTrackButOverlapTimeBelongsToIncomingTrack() {
        val pass = ListeningCounter(ListenThreshold.Full, 0, 0, 60_000)
        assertNull(pass.sample(55_000, 55_000))
        assertNull(pass.sample(59_000, 59_000, fadingOut = true))
        assertEquals(
            55_000L,
            pass.sample(60_000, 59_950, playing = false, completed = true, fadingOut = true),
        )
    }
}
