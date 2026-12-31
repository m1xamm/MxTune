package mxtune.app.data

import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryIoTest {
    @Test
    fun providerFailureIsDistinctFromEmptyLibrary() {
        assertEquals(emptyList<Track>(), runBlocking { readTrackSnapshot { emptyList() } })
        assertThrows(IOException::class.java) { runBlocking { readTrackSnapshot { null } } }
        assertThrows(IOException::class.java) { runBlocking { readTrackSnapshot { throw SecurityException() } } }
        assertThrows(CancellationException::class.java) {
            runBlocking { readTrackSnapshot { throw CancellationException() } }
        }
    }

    @Test
    fun filtersKeepLibraryOrderAndIgnoreCase() {
        val tracks = listOf(Track(3, "Весна", "А", 0), Track(1, "Б", "вЕсНа", 0), Track(2, "В", "", 0))
        assertSame(tracks, filterLibraryTracks(tracks, "   "))
        assertEquals(tracks.take(2), filterLibraryTracks(tracks, " ВЕСНа "))
        assertTrue(filterLibraryTracks(tracks, "empty").isEmpty())
    }

    @Test
    fun exportFailsOnMissingStreamOrCloseError() = runBlocking {
        assertFalse(writeM3u("data") { null })
        assertFalse(writeM3u("data") { throw SecurityException() })
        val output = object : ByteArrayOutputStream() {
            override fun close() = throw IOException()
        }
        assertFalse(writeM3u("data") { output })
    }

    @Test
    fun exportWritesExactUtf8Content() = runBlocking {
        val tracks = listOf(Track(1, "Весна", "А", 2500, "a.mp3"))
        val output = ByteArrayOutputStream()
        assertTrue(writeM3u(buildM3u(listOf("Музыка" to tracks))) { output })
        assertEquals("#EXTM3U\n#PLAYLIST:Музыка\n#EXTINF:2,А - Весна\na.mp3\n", output.toString("UTF-8"))
    }
}
