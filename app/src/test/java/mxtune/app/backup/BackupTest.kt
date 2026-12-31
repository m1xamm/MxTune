package mxtune.app.backup

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.util.zip.GZIPOutputStream
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.CompletableDeferred
import mxtune.app.data.FAVORITES_PLAYLIST_KEY
import mxtune.app.data.Playlist
import mxtune.app.data.Track
import mxtune.app.history.ListenRecord
import mxtune.app.search.RemoteTrack
import mxtune.app.search.SearchSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupTest {
    private val tracks = listOf(
        Track(10, "Утро", "А", 72000, "/private/test.mp3"),
        Track(20, "Вечер", "Б", 83000),
        Track(30, "Ночь", "В", 94000),
    )
    private val settings = mapOf(
        "theme" to mapOf("dynamic" to true, "font_size" to 105, "accent_hue" to 11.5f, "mode" to "dark"),
        "sound" to mapOf("presets" to "х".repeat(40000)),
    )
    private val listens = listOf(
        ListenRecord("session-1", "Ночь", "В", 1000L, 60000L),
        ListenRecord("session-2", "Утро", "А", 2000L, 30000L),
    )
    private val file = musicSnapshot(
        tracks, listOf(Playlist("Мои", listOf(30, 10)), Playlist("Ещё", listOf(10, 20))),
        setOf(20, 30), listOf(30, 20, 10), listOf(20, 30),
    ).copy(settings = settings, listens = listens)

    private fun encode(backup: BackupFile) = ByteArrayOutputStream().also { backup.writeTo(it) }.toByteArray()
    private fun roundTrip(backup: BackupFile) = readBackup(encode(backup).inputStream())

    @Test
    fun fullRoundTripPreservesOrderAndLargeSettings() {
        assertEquals(file, roundTrip(file))
        assertEquals(listOf("Ночь", "Вечер", "Утро"), file.songs.map { it.title })
    }

    @Test
    fun largePlaylistRoundTrip() {
        val songs = List(10000) { Song("Трек $it", "Исполнитель", 120000L) }
        val large = BackupFile(null, songs, listOf(SongList(null, songs.indices.toList())))
        assertEquals(large, roundTrip(large))
    }

    @Test
    fun cancellationDoesNotSavePartialResults() = runBlocking {
        val started = CompletableDeferred<Unit>()
        var completed = false
        val task = launch {
            restoreMusic(
                file, emptyList(),
                search = { started.complete(Unit); awaitCancellation() },
                download = { error("Unexpected download") },
                choose = { _, _ -> error("Unexpected choice") },
                progress = { _, _ -> },
            )
            completed = true
        }
        started.await()
        task.cancelAndJoin()
        assertTrue(task.isCancelled && !completed)
    }

    @Test
    fun settingsOnlyHasNoSongData() {
        val selected = roundTrip(file.select(true, emptySet()))
        assertEquals(settings, selected.settings)
        assertTrue(selected.lists.isEmpty() && selected.songs.isEmpty())
        assertNull(selected.listens)
    }

    @Test
    fun statisticsOnlyHasNoSongData() {
        val selected = roundTrip(file.select(false, emptySet(), includeListens = true))
        assertEquals(listens, selected.listens)
        assertNull(selected.settings)
        assertTrue(selected.lists.isEmpty() && selected.songs.isEmpty())
    }

    @Test
    fun statisticsCanBeExcludedFromSelection() {
        val selected = roundTrip(file.select(true, setOf("Мои"), includeListens = false))
        assertNull(selected.listens)
        assertEquals(settings, selected.settings)
    }

    @Test
    fun readsVersionOneBackupWithoutStatistics() {
        val out = ByteArrayOutputStream()
        DataOutputStream(GZIPOutputStream(out)).use { data ->
            data.writeUTF("MxTune")
            data.writeInt(1)
            data.writeBoolean(false)
            data.writeInt(0)
            data.writeInt(1)
            data.writeUTF("")
            data.writeInt(0)
        }
        val backup = readBackup(out.toByteArray().inputStream())
        assertEquals(BackupFile(null, emptyList(), listOf(SongList(null, emptyList()))), backup)
    }

    @Test
    fun invalidListensAreRejected() {
        val base = BackupFile(null, emptyList(), listOf(SongList(null, emptyList())), listens)
        assertTrue(runCatching { roundTrip(base.copy(listens = listOf(listens.first().copy(sessionId = "")))) }.isFailure)
        assertTrue(runCatching { roundTrip(base.copy(listens = listOf(listens.first(), listens.first()))) }.isFailure)
        assertTrue(runCatching { roundTrip(base.copy(listens = listOf(listens.first().copy(listenedMs = 0)))) }.isFailure)
    }

    @Test
    fun playlistOnlyDoesNotLeakOtherSongs() {
        val selected = roundTrip(file.select(false, setOf("Мои")))
        assertNull(selected.settings)
        assertEquals(listOf("Ночь", "Утро"), selected.songs.map { it.title })
        assertEquals(listOf(SongList("Мои", listOf(0, 1))), selected.lists)
    }

    @Test
    fun favoriteAndPlaylistSelectionsShareSongsAndKeepOrder() {
        val selected = roundTrip(file.select(false, setOf(FAVORITES_PLAYLIST_KEY, "Мои")))
        assertEquals(3, selected.songs.size)
        assertEquals(listOf(0, 1), selected.lists.first().indices)
        assertEquals(listOf(1, 2), selected.lists.last().indices)
        val subset = selected.select(false, setOf(FAVORITES_PLAYLIST_KEY))
        assertEquals(listOf("Вечер", "Ночь"), subset.songs.map { it.title })
    }

    @Test
    fun allTracksDoesNotImplyAllPlaylists() {
        val selected = roundTrip(file.select(false, setOf(null, "Ещё")))
        assertEquals(3, selected.songs.size)
        assertEquals(listOf(null, "Ещё"), selected.lists.map { it.name })
    }

    @Test
    fun corruptFilesAndInvalidReferencesAreRejected() {
        val bytes = encode(file)
        assertTrue(runCatching { readBackup(bytes.copyOf(bytes.size - 3).inputStream()) }.isFailure)
        bytes[bytes.lastIndex - 6] = (bytes[bytes.lastIndex - 6].toInt() xor 1).toByte()
        assertTrue(runCatching { readBackup(bytes.inputStream()) }.isFailure)
        assertTrue(runCatching { roundTrip(file.copy(lists = listOf(SongList("X", listOf(5))))) }.isFailure)
        assertTrue(runCatching { roundTrip(file.copy(settings = mapOf("player" to mapOf("id" to 1)))) }.isFailure)
    }

    @Test
    fun mergeIsRepeatableAndKeepsExistingPlaylistId() {
        val old = Playlist("А", listOf(4, 9))
        val additions = mapOf("А" to listOf(9L, 7L), "Б" to listOf(8L), null to listOf(2L))
        val merged = mergePlaylists(listOf(old), additions)
        assertEquals(2, merged.size)
        assertEquals(old.copy(trackIds = listOf(4, 9, 7)), merged.first())
        assertEquals(merged, mergePlaylists(merged, additions))
    }

    private fun remote(song: Song) = RemoteTrack(
        song.title, SearchSource.Bandcamp, song.title, song.artist, song.durationMs, null, "",
    )

    @Test
    fun ambiguousIncompleteOrWrongVersionDoesNotAutoDownload() {
        val song = file.songs.first()
        val match = remote(song)
        assertEquals(match, song.exact(listOf(match)))
        assertNull(song.exact(listOf(match.copy(durationMs = song.durationMs + 2001))))
        assertNull(song.exact(listOf(match.copy(title = "${song.title} live"))))
        assertNull(song.exact(listOf(match, match.copy(key = "2"))))
        assertNull(song.copy(artist = "").exact(listOf(match.copy(artist = ""))))
    }

    @Test
    fun restorationUsesNewLocalIdsAndOnlyDownloadsMissingSongsOnce() = runBlocking {
        val searches = mutableListOf<String>()
        val downloads = mutableListOf<String>()
        val result = restoreMusic(
            file, listOf(tracks.first().copy(id = 80, durationMs = 71900)),
            search = { song ->
                searches.add(song.title)
                Matches(listOf(remote(song)))
            },
            download = { track ->
                downloads.add(track.title)
                if (track.title == "Ночь") 50 else 60
            },
            choose = { _, _ -> error("Unexpected manual choice") },
            progress = { _, _ -> },
        )
        assertEquals(2, searches.size)
        assertEquals(2, downloads.size)
        assertEquals(listOf(50L, 60L, 80L), result.lists[null])
        assertEquals(listOf(60L, 50L), result.lists[FAVORITES_PLAYLIST_KEY])
        assertEquals(listOf(50L, 80L), result.lists["Мои"])
        assertEquals(1, result.local)
        assertEquals(2, result.downloaded)
    }

    @Test
    fun separatesMissingFailedAndManualSelection() = runBlocking {
        val result = restoreMusic(
            file, emptyList(),
            search = { song ->
                when (song.title) {
                    "Ночь" -> Matches(emptyList())
                    "Утро" -> Matches(emptyList(), failed = true)
                    else -> Matches(listOf(remote(song).copy(artist = "Другой")))
                }
            },
            download = { 99L },
            choose = { _, choices -> choices.single() },
            progress = { _, _ -> },
        )
        assertEquals("Ночь", result.missing.single().title)
        assertEquals("Утро", result.failed.single().title)
        assertEquals(listOf(99L), result.lists["Ещё"])
        assertEquals(1, result.downloaded)
    }
}
