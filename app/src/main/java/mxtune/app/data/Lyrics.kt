package mxtune.app.data

import android.content.Context
import java.io.File
import java.io.FileInputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class LyricLine(
    val timeMs: Long,
    val text: String,
)

const val LyricWordStepMs = 420L
const val LyricWordFadeMs = 160L

internal fun activeLyricIndex(lines: List<LyricLine>, positionMs: Long): Int {
    var low = 0
    var high = lines.size
    while (low < high) {
        val middle = (low + high) ushr 1
        if (lines[middle].timeMs <= positionMs) low = middle + 1 else high = middle
    }
    return low - 1
}

internal fun interpolatedLyricPosition(anchorMs: Long, elapsedNs: Long, speed: Float): Long =
    anchorMs + (elapsedNs.coerceAtLeast(0L) / 1_000_000.0 * speed).toLong()

private val LyricTokenRegex =
    Regex(
        "([\\u3040-\\u30FF\\u3400-\\u4DBF\\u4E00-\\u9FFF\\uAC00-\\uD7AF\\uF900-\\uFAFF])|" +
            "([^\\s\\u3040-\\u30FF\\u3400-\\u4DBF\\u4E00-\\u9FFF\\uAC00-\\uD7AF\\uF900-\\uFAFF]+)",
    )

internal fun lyricTokenRanges(text: String): List<IntRange> =
    LyricTokenRegex.findAll(text).map { it.range }.toList()

internal fun lyricWordStarts(
    lineStartMs: Long,
    nextStartMs: Long?,
    wordCount: Int,
): List<Long> {
    if (wordCount <= 0) return emptyList()
    val available = ((nextStartMs ?: (lineStartMs + wordCount * LyricWordStepMs)) - lineStartMs).coerceAtLeast(1L)
    val usable = (available - LyricWordFadeMs).coerceAtLeast(1L)
    val sweep = minOf(usable, wordCount * LyricWordStepMs)
    val step = sweep.toFloat() / wordCount
    return List(wordCount) { index -> lineStartMs + (index * step).toLong() }
}

sealed interface Lyrics {
    data class Synced(val lines: List<LyricLine>) : Lyrics

    data class Plain(val lines: List<String>) : Lyrics
}

object LrcParser {
    private val TimeTag = Regex("""\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]""")
    private val OffsetTag = Regex("""^\[offset:\s*([+-]?\d+)]$""", RegexOption.IGNORE_CASE)

    fun parse(text: String): List<LyricLine> {
        var offset = 0L
        val entries = mutableListOf<Pair<Long, String>>()
        text.lineSequence().forEach { rawLine ->
            val line = rawLine.trim().trim('\uFEFF')
            if (line.isEmpty()) return@forEach
            OffsetTag.matchEntire(line)?.let {
                offset = it.groupValues[1].toLongOrNull() ?: 0L
                return@forEach
            }
            val matches = TimeTag.findAll(line).toList()
            if (matches.isEmpty()) return@forEach
            val content = TimeTag.replace(line, "").trim()
            if (content.isEmpty()) return@forEach
            matches.forEach { match ->
                val minutes = match.groupValues[1].toLong()
                val seconds = match.groupValues[2].toLong()
                val fraction = match.groupValues[3]
                val millis =
                    when (fraction.length) {
                        0 -> 0L
                        1 -> (fraction.toLongOrNull() ?: 0L) * 100
                        2 -> (fraction.toLongOrNull() ?: 0L) * 10
                        else -> fraction.take(3).toLongOrNull() ?: 0L
                    }
                entries += ((minutes * 60 + seconds) * 1000 + millis) to content
            }
        }
        if (entries.isEmpty()) return emptyList()
        return entries
            .sortedWith(compareBy { it.first })
            .map { (time, content) -> LyricLine((time - offset).coerceAtLeast(0L), content) }
    }

    fun format(lines: List<LyricLine>): String =
        lines.joinToString("\n") { line ->
            val minutes = line.timeMs / 60000
            val seconds = (line.timeMs % 60000) / 1000
            "[%02d:%02d.%03d]%s".format(Locale.ROOT, minutes, seconds, line.timeMs % 1000, line.text)
        }
}

class LyricsRepository(private val context: Context) {

    suspend fun load(track: Track): Lyrics? =
        withContext(Dispatchers.IO) {
            readCache(track.id)?.let { return@withContext it }
            val embedded = runCatching { readEmbedded(track) }.getOrNull()?.let(::parseRaw)
            if (embedded != null) {
                writeCache(track.id, embedded)
                return@withContext embedded
            }
            val remote = fetchLrclib(track) ?: fetchLyricsOvh(track)
            if (remote != null) writeCache(track.id, remote)
            remote
        }

    private fun readEmbedded(track: Track): String? {
        val descriptor = context.contentResolver.openFileDescriptor(track.uri, "r") ?: return null
        descriptor.use { pfd ->
            val channel = FileInputStream(pfd.fileDescriptor).channel
            return EmbeddedLyrics.read(channel)
        }
    }

    private fun parseRaw(raw: String): Lyrics? {
        val cleaned = raw.trim().trim('\uFEFF')
        if (cleaned.isEmpty()) return null
        val synced = LrcParser.parse(cleaned)
        if (synced.isNotEmpty()) return Lyrics.Synced(synced)
        val lines =
            cleaned.lines()
                .map { it.trim() }
                .dropWhile { it.isEmpty() }
                .dropLastWhile { it.isEmpty() }
        if (lines.isEmpty()) return null
        return Lyrics.Plain(lines)
    }

    private fun cacheDir(): File = File(context.filesDir, "lyrics").apply { mkdirs() }

    private fun readCache(id: Long): Lyrics? {
        val dir = cacheDir()
        val lrcFile = File(dir, "$id.lrc")
        if (lrcFile.isFile) {
            val parsed = runCatching { LrcParser.parse(lrcFile.readText()) }.getOrNull()
            if (!parsed.isNullOrEmpty()) return Lyrics.Synced(parsed)
        }
        val textFile = File(dir, "$id.txt")
        if (textFile.isFile) {
            val raw = runCatching { textFile.readText() }.getOrNull()
            if (raw != null) parseRaw(raw)?.let { return it }
        }
        return null
    }

    private fun writeCache(id: Long, lyrics: Lyrics) {
        val dir = cacheDir()
        val lrcFile = File(dir, "$id.lrc")
        val textFile = File(dir, "$id.txt")
        runCatching {
            when (lyrics) {
                is Lyrics.Synced -> {
                    textFile.delete()
                    lrcFile.writeText(LrcParser.format(lyrics.lines))
                }
                is Lyrics.Plain -> {
                    lrcFile.delete()
                    textFile.writeText(lyrics.lines.joinToString("\n"))
                }
            }
        }
    }

    private fun fetchLrclib(track: Track): Lyrics? {
        val title = track.title.trim()
        if (title.isEmpty()) return null
        val artist = track.artist.trim()
        val durationSec = (track.durationMs / 1000L).takeIf { it > 0L }
        val getUrl =
            buildString {
                append("https://lrclib.net/api/get?track_name=").append(encode(title))
                if (artist.isNotEmpty()) append("&artist_name=").append(encode(artist))
                if (durationSec != null) append("&duration=").append(durationSec)
            }
        httpGet(getUrl)?.let { body ->
            val item = runCatching { JSONObject(body) }.getOrNull()
            if (item != null) parseLrclib(item)?.let { return it }
        }
        val query = listOf(artist, title).filter { it.isNotEmpty() }.joinToString(" ")
        if (query.isEmpty()) return null
        val body = httpGet("https://lrclib.net/api/search?q=${encode(query)}") ?: return null
        val array = runCatching { JSONArray(body) }.getOrNull() ?: return null
        var best: Lyrics? = null
        var bestScore = Int.MIN_VALUE
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val parsed = parseLrclib(item) ?: continue
            val itemDuration = item.optLong("duration", -1L)
            val matchesDuration =
                durationSec != null && itemDuration > 0L && abs(itemDuration - durationSec) <= 3L
            val score = (if (parsed is Lyrics.Synced) 2 else 0) + (if (matchesDuration) 2 else 0)
            if (score > bestScore) {
                bestScore = score
                best = parsed
            }
        }
        return best
    }

    private fun parseLrclib(item: JSONObject): Lyrics? {
        if (item.optBoolean("instrumental", false)) return null
        val syncedRaw = if (item.isNull("syncedLyrics")) null else item.optString("syncedLyrics")
        if (!syncedRaw.isNullOrBlank()) {
            val lines = LrcParser.parse(syncedRaw)
            if (lines.isNotEmpty()) return Lyrics.Synced(lines)
        }
        val plainRaw = if (item.isNull("plainLyrics")) null else item.optString("plainLyrics")
        if (!plainRaw.isNullOrBlank()) return parseRaw(plainRaw)
        return null
    }

    private fun fetchLyricsOvh(track: Track): Lyrics? {
        val artist = track.artist.trim()
        val title = track.title.trim()
        if (artist.isEmpty() || title.isEmpty()) return null
        val body = httpGet("https://api.lyrics.ovh/v1/${encode(artist)}/${encode(title)}") ?: return null
        val json = runCatching { JSONObject(body) }.getOrNull() ?: return null
        val raw = if (json.isNull("lyrics")) null else json.optString("lyrics")
        return raw?.let(::parseRaw)
    }

    private fun httpGet(url: String): String? {
        val connection =
            runCatching { URL(url).openConnection() as HttpURLConnection }.getOrNull() ?: return null
        return try {
            connection.connectTimeout = 8000
            connection.readTimeout = 8000
            connection.requestMethod = "GET"
            connection.setRequestProperty(
                "User-Agent",
                "MxTune/0.1.0 (https://github.com/m1xamm/MxTune)",
            )
            connection.setRequestProperty("Accept", "application/json")
            if (connection.responseCode !in 200..299) return null
            connection.inputStream.bufferedReader().use { it.readText() }
        } catch (_: Exception) {
            null
        } finally {
            connection.disconnect()
        }
    }

    private fun encode(value: String): String =
        URLEncoder.encode(value, Charsets.UTF_8.name()).replace("+", "%20")
}
