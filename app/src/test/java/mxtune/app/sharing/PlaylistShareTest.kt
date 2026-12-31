package mxtune.app.sharing

import java.io.IOException
import java.util.UUID
import mxtune.app.data.Playlist
import mxtune.app.data.PlaylistSnapshot
import mxtune.app.data.mergeTrackIds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistShareTest {
    private val target = PlaylistShareTarget("a".repeat(64), UUID(0, 1))

    @Test
    fun playbackIdsSurviveReorderingAndDifferAcrossShares() {
        val first = SharedPlaybackIds(target)
        val reopened = SharedPlaybackIds(target.copy())
        val second = SharedPlaybackIds(target.copy(shareId = UUID(0, 2)))
        val otherHost = SharedPlaybackIds(target.copy(endpointId = "b".repeat(64)))
        val tracks = (0L..5000L).toList() + Long.MAX_VALUE
        val ids = tracks.map { first[it] }
        assertEquals(ids.reversed(), tracks.reversed().map { reopened[it] })
        assertEquals(tracks.size, ids.toSet().size)
        assertTrue(ids.all { it < 0 })
        assertTrue(tracks.all { first[it] != second[it] && first[it] != otherHost[it] })
    }

    @Test
    fun catalogKeepsFirstOccurrenceAndNormalizesUnknownDuration() {
        val track = SharedPlaylistTrack(1L, "А", "", 0)
        val other = track.copy(id = 2L, durationMs = 100)
        val catalog = SharedPlaylist("mix", listOf(track.copy(durationMs = -1), other, track))
        val bytes = PlaylistShareProtocol.encodePlaylist(catalog)
        assertEquals(listOf(track, other), PlaylistShareProtocol.decodePlaylist(bytes).tracks)
        assertThrows(IOException::class.java) { PlaylistShareProtocol.decodePlaylist(bytes.copyOf(bytes.size - 1)) }
        assertThrows(IOException::class.java) { PlaylistShareProtocol.decodePlaylist(bytes + 0.toByte()) }
        val invalid = catalog.copy(tracks = listOf(track.copy(id = -1)))
        assertThrows(IOException::class.java) {
            PlaylistShareProtocol.decodePlaylist(PlaylistShareProtocol.encodePlaylist(invalid))
        }
    }

    @Test
    fun accessChecksReuseUnchangedContentButSeeRemovalImmediately() {
        var parses = 0
        val snapshot = PlaylistSnapshot { raw ->
            parses++
            Playlist("mix", raw.split(",").map(String::toLong))
        }
        val playlist = snapshot.read("1,2,3")
        repeat(1000) {
            assertSame(playlist, snapshot.read("1,2,3"))
            assertTrue(2L in playlist.memberIds)
        }
        assertEquals(1, parses)
        assertFalse(2L in snapshot.read("1,3").memberIds)
        assertTrue(2L in snapshot.read("1,2,3").memberIds)
        assertEquals(3, parses)
    }

    @Test
    fun bulkAddPreservesOrderWithoutAddingDuplicates() {
        val existing = listOf(9L, 1L, 2L)
        assertSame(existing, mergeTrackIds(existing, listOf(1L, 2L)))
        assertEquals(existing + listOf(4L, 3L), mergeTrackIds(existing, listOf(4L, 4L, 1L, 3L)))
        assertEquals((1L..30000L).toList(), mergeTrackIds((1L..20000L).toList(), 10000L..30000L))
    }
}
