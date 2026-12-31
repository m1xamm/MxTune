package mxtune.app.data

import java.io.OutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal suspend fun writeM3u(content: String, open: () -> OutputStream?): Boolean =
    withContext(Dispatchers.IO) {
        try {
            val output = open() ?: return@withContext false
            output.bufferedWriter(Charsets.UTF_8).use { it.write(content) }
            true
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            false
        }
    }

fun buildM3u(entries: List<Pair<String, List<Track>>>): String =
    buildString {
        appendLine("#EXTM3U")
        entries.forEach { (name, tracks) ->
            appendLine("#PLAYLIST:$name")
            tracks.forEach { track ->
                val artist = track.artist.trim()
                val title = track.title.trim()
                val display = if (artist.isEmpty()) title else "$artist - $title"
                appendLine("#EXTINF:${(track.durationMs / 1000).coerceAtLeast(0)},$display")
                appendLine(track.path.ifBlank { track.uri.toString() })
            }
        }
    }

fun m3uFileName(playlistNames: List<String>): String {
    if (playlistNames.size == 1) {
        val safe = playlistNames.first().replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().ifEmpty { "playlist" }
        return "$safe.m3u"
    }
    return "playlists.m3u"
}
