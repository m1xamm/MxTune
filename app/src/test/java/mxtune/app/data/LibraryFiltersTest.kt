package mxtune.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryFiltersTest {
    private val filters = LibraryFilters(setOf("/primary/Music"))
    private fun file(
        id: Long,
        path: String = "/primary/Music/Album",
        music: Boolean = true,
        duration: Long = 60000L,
        title: String = "Song",
        artist: String = "Artist",
    ) = LibraryEntry(Track(id, title, artist, duration, "$path/$id.mp3"), 1024, music)

    @Test
    fun foldersMatchAtBoundariesAndExclusionsAlwaysWin() {
        val selection = filters.copy(excluded = setOf("/primary/Music/Voice"))
        assertTrue(selection.visible(file(1)))
        assertTrue(selection.visible(file(2, "/primary/Music")))
        assertFalse(selection.visible(file(3, "/primary/Music2")))
        assertFalse(selection.visible(file(4, "/primary/Music/Voice/2026")))
        assertTrue(selection.visible(file(5, "/primary/Music/Voiceover")))
        assertFalse(selection.visible(file(6, "/card/Music")))
        assertTrue(selection.copy(wholeDevice = true).visible(file(7, "/card/Music")))
        assertFalse(selection.copy(wholeDevice = true).visible(file(8, "/primary/Music/Voice")))
    }

    @Test
    fun publicLibraryCannotGrowBeyondMusicOrExposeHiddenFiles() {
        val expanded = filters.copy(wholeDevice = true, allAudio = true, hidden = setOf(5))
        val root = "/primary/Music"
        assertTrue(expanded.shareable(file(1), root))
        assertFalse(expanded.shareable(file(2, "/primary/Recordings"), root))
        assertFalse(expanded.shareable(file(3, music = false), root))
        assertFalse(expanded.shareable(file(4, "/primary/Music2"), root))
        assertFalse(expanded.shareable(file(5), null))
        assertFalse(expanded.shareable(file(5), root))
        assertTrue(expanded.shareable(file(6, "/primary/Downloads"), null))
    }

    @Test
    fun savedOrderKeepsHiddenSlotsWhenVisibleTracksMove() {
        val ids = listOf(3L, 2L, 4L)
        val order = mergeTrackIds(listOf(2L, 1L, 3L), ids)
        assertEquals(listOf(3L, 1L, 2L, 4L), reorderVisibleTracks(order, ids))
    }

    @Test
    fun audioAndDurationAreIndependent() {
        val recording = file(1, music = false)
        assertFalse(filters.visible(recording))
        val all = filters.copy(allAudio = true, minimumSeconds = 60)
        assertTrue(all.visible(recording))
        assertFalse(all.visible(file(2, duration = 59999)))
        assertTrue(filters.visible(file(3, duration = 0)))
    }

    @Test
    fun duplicatesRespectBothTagsAndInclusiveDurationWindow() {
        val entries = listOf(
            file(1), file(2, title = "  SONG ", artist = "aRtist", duration = 62000),
            file(3, duration = 64001), file(4, artist = "Cover"), file(5, title = "Other"),
            file(6, duration = 0), file(7, duration = 0),
        )
        assertEquals(listOf(entries.take(2)), duplicateGroups(entries))
        val chain = entries.take(2) + file(8, duration = 63000)
        assertEquals(listOf(chain.take(2), chain.takeLast(2)), duplicateGroups(chain))
    }

    @Test
    fun hidingNeverChangesMembershipAndStatsCountOnlyVisibleFiles() {
        val entries = listOf(file(1), file(2), file(3, music = false), file(4, "/Downloads"))
        val hidden = filters.copy(hidden = setOf(1L))
        assertEquals(LibraryStats(1, 60000, 1024, 1), libraryStats(entries, hidden))
        assertTrue(duplicateGroups(entries.filter(hidden::visible)).isEmpty())
        assertEquals(LibraryStats(2, 120000, 2048, 0), libraryStats(entries, filters))
        assertEquals(listOf(1L, 2L), entries.filter(filters::visible).map { it.track.id })
    }
}
