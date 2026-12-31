package mxtune.app.backup

import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import mxtune.app.data.Track
import mxtune.app.search.RemoteTrack
import mxtune.app.search.SearchFilters
import mxtune.app.search.SearchSource
import mxtune.app.search.SourceSession
import mxtune.app.search.normalizeIdentity
import mxtune.app.search.rankTracks

internal data class Matches(val tracks: List<RemoteTrack>, val failed: Boolean = false)

private sealed interface Lookup {
    data class Download(val id: Long?) : Lookup
    data class Review(val candidates: List<RemoteTrack>) : Lookup
    data object Unavailable : Lookup
    data object Missing : Lookup
}

internal data class RestoreResult(
    val lists: Map<String?, List<Long>>,
    val local: Int,
    val downloaded: Int,
    val missing: List<Song>,
    val failed: List<Song>,
    val skipped: List<Song>,
)

private const val ToleranceMs = 2000L

private fun identity(title: String, artist: String) = normalizeIdentity(title) to normalizeIdentity(artist)

private fun Song.matches(title: String, artist: String, duration: Long): Boolean =
    duration > 0 && durationMs > 0 && abs(durationMs - duration) <= ToleranceMs &&
        identity(this.title, this.artist) == identity(title, artist)

internal fun Song.exact(candidates: List<RemoteTrack>): RemoteTrack? {
    if (normalizeIdentity(title).isBlank() || normalizeIdentity(artist).isBlank()) return null
    return candidates.singleOrNull { matches(it.title, it.artist, it.durationMs) }
}

internal suspend fun findMatches(song: Song): Matches = withContext(Dispatchers.Default) {
    val query = "${song.artist} ${song.title}".trim()
    val chunks = SearchSource.entries.map { source ->
        async(Dispatchers.IO) {
            val session = SourceSession(source)
            session.start(query)
            session.drainTracks()
        }
    }.awaitAll()
    val tracks = chunks.flatMap { it.items }.distinctBy { it.key }
    val exact = tracks.filter { song.matches(it.title, it.artist, it.durationMs) }
    val title = normalizeIdentity(song.title)
    val artist = normalizeIdentity(song.artist)
    val words = title.split(' ').toSet()
    val similar = tracks.filter {
        val candidate = normalizeIdentity(it.title)
        candidate.isNotBlank() && title.isNotBlank() &&
            (candidate == title || title.length >= 4 && candidate.contains(title) ||
                candidate.length >= 4 && title.contains(candidate) ||
                artist.isNotBlank() && artist == normalizeIdentity(it.artist) &&
                candidate.split(' ').any { word -> word.length > 2 && word in words })
    }
    val ranked = rankTracks(similar, query, SearchFilters(), emptySet())
    Matches((exact + ranked).distinctBy { it.key }.take(5), chunks.all { it.error })
}

internal suspend fun restoreMusic(
    file: BackupFile,
    device: List<Track>,
    search: suspend (Song) -> Matches,
    download: suspend (RemoteTrack) -> Long?,
    choose: suspend (Song, List<RemoteTrack>) -> RemoteTrack?,
    progress: (Int, Int) -> Unit,
): RestoreResult {
    val songs = withContext(Dispatchers.Default) { file.songs.distinct() }
    val ids = withContext(Dispatchers.Default) {
        val byName = device.groupBy { identity(it.title, it.artist) }
        val found = mutableMapOf<Song, Long>()
        for (song in songs) {
            currentCoroutineContext().ensureActive()
            val key = identity(song.title, song.artist)
            val existing = byName[key]?.firstOrNull {
                if (key.first.isBlank() || song.durationMs == 0L || it.durationMs == 0L) {
                    song.title == it.title && song.artist == it.artist && song.durationMs == it.durationMs
                } else abs(song.durationMs - it.durationMs) <= ToleranceMs
            }
            if (existing != null) found[song] = existing.id
        }
        found
    }
    val local = ids.size
    val missing = mutableListOf<Song>()
    val failed = mutableListOf<Song>()
    val skipped = mutableListOf<Song>()
    val choices = mutableListOf<Pair<Song, List<RemoteTrack>>>()
    val total = songs.size
    var done = local
    progress(done, total)

    fun record(song: Song, id: Long?) {
        if (id == null) failed.add(song) else ids[song] = id
    }

    for (batch in songs.filterNot(ids::containsKey).chunked(2)) {
        coroutineScope {
            val pending = batch.map { song ->
                async {
                    val matches = search(song)
                    currentCoroutineContext().ensureActive()
                    val target = song.exact(matches.tracks)
                    when {
                        target != null -> Lookup.Download(download(target))
                        matches.tracks.isNotEmpty() -> Lookup.Review(matches.tracks)
                        matches.failed -> Lookup.Unavailable
                        else -> Lookup.Missing
                    }
                }
            }
            for ((index, task) in pending.withIndex()) {
                val song = batch[index]
                when (val lookup = task.await()) {
                    is Lookup.Download -> record(song, lookup.id)
                    is Lookup.Review -> choices.add(song to lookup.candidates)
                    Lookup.Unavailable -> failed.add(song)
                    Lookup.Missing -> missing.add(song)
                }
                progress(++done, total)
            }
        }
    }
    for ((song, candidates) in choices) {
        val selected = choose(song, candidates)
        if (selected == null) skipped.add(song) else record(song, download(selected))
    }
    val lists = withContext(Dispatchers.Default) { file.resolved(ids) }
    return RestoreResult(lists, local, ids.size - local, missing, failed, skipped)
}
