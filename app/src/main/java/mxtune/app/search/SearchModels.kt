package mxtune.app.search

import androidx.annotation.StringRes
import java.text.Normalizer
import kotlin.math.abs
import mxtune.app.R

enum class SearchSource(
    @param:StringRes val labelRes: Int,
    val key: String,
) {
    YouTube(R.string.source_youtube, "youtube"),
    SoundCloud(R.string.source_soundcloud, "soundcloud"),
    Bandcamp(R.string.source_bandcamp, "bandcamp"),
}

enum class SearchCategory(
    @param:StringRes val labelRes: Int,
    val key: String,
) {
    Tracks(R.string.search_section_tracks, "tracks"),
    Artists(R.string.search_section_artists, "artists"),
    Albums(R.string.search_section_albums, "albums"),
}

data class RemoteTrack(
    val key: String,
    val source: SearchSource,
    val title: String,
    val artist: String,
    val durationMs: Long,
    val coverUrl: String?,
    val pageUrl: String,
    val album: String? = null,
    val official: Boolean = false,
)

data class RemoteArtist(
    val key: String,
    val source: SearchSource,
    val name: String,
    val url: String,
    val avatarUrl: String?,
)

data class RemoteAlbum(
    val key: String,
    val source: SearchSource,
    val name: String,
    val artist: String,
    val url: String,
    val coverUrl: String?,
    val trackCount: Long = 0L,
)

data class AudioSource(
    val url: String,
    val format: String,
    val mimeType: String,
    val hls: Boolean = false,
)

sealed interface SearchPage {
    val key: String

    data class Artist(val artist: RemoteArtist) : SearchPage {
        override val key: String
            get() = "artist:${artist.key}"
    }

    data class Album(val album: RemoteAlbum) : SearchPage {
        override val key: String
            get() = "album:${album.key}"
    }

    data object Recommendations : SearchPage {
        override val key: String
            get() = "recommendations"
    }
}

data class SearchFilters(
    val hideDownloaded: Boolean = false,
    val sources: Set<SearchSource> = SearchSource.entries.toSet(),
    val durationEnabled: Boolean = false,
    val durationMinStop: Int = DefaultMinStop,
    val durationMaxStop: Int = DefaultMaxStop,
    val onlyWithCover: Boolean = false,
)

val DurationStopsSeconds: List<Int> =
    (0..20).map { it * 30 } + listOf(15, 20, 25, 30).map { it * 60 }

const val DefaultMinStop = 2
const val DefaultMaxStop = 20

fun stopSeconds(index: Int): Int =
    DurationStopsSeconds[index.coerceIn(0, DurationStopsSeconds.lastIndex)]

fun formatDuration(ms: Long): String {
    val totalSeconds = (ms / 1000).coerceAtLeast(0)
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return if (minutes >= 60) {
        "%d:%02d:%02d".format(minutes / 60, minutes % 60, seconds)
    } else {
        "%d:%02d".format(minutes, seconds)
    }
}

fun formatStop(seconds: Int): String = formatDuration(seconds * 1000L)

fun filterTracks(
    tracks: List<RemoteTrack>,
    filters: SearchFilters,
    hiddenKeys: Set<String>,
): List<RemoteTrack> =
    tracks.filter { track ->
        if (track.source !in filters.sources) return@filter false
        if (filters.hideDownloaded && track.key in hiddenKeys) return@filter false
        if (filters.onlyWithCover && track.coverUrl == null) return@filter false
        if (filters.durationEnabled) {
            val minMs = stopSeconds(filters.durationMinStop) * 1000L
            val maxMs = stopSeconds(filters.durationMaxStop) * 1000L
            if (track.durationMs <= 0 || track.durationMs < minMs || track.durationMs > maxMs) {
                return@filter false
            }
        }
        true
    }

fun filterArtists(
    artists: List<RemoteArtist>,
    filters: SearchFilters,
): List<RemoteArtist> =
    artists.filter { artist ->
        artist.source in filters.sources &&
            (!filters.onlyWithCover || artist.avatarUrl != null)
    }

fun filterAlbums(
    albums: List<RemoteAlbum>,
    filters: SearchFilters,
): List<RemoteAlbum> =
    albums.filter { album ->
        album.source in filters.sources &&
            (!filters.onlyWithCover || album.coverUrl != null)
    }

private val NonAlnum = Regex("[^\\p{L}\\p{N}]+")
private val Diacritics = Regex("\\p{M}+")

fun normalizeIdentity(value: String): String =
    Normalizer.normalize(value, Normalizer.Form.NFKD)
        .replace(Diacritics, "")
        .lowercase()
        .replace('ё', 'е')
        .replace(NonAlnum, " ")
        .trim()

fun trackIdentity(track: RemoteTrack): String =
    "${normalizeIdentity(track.title)}|${normalizeIdentity(track.artist)}"

private val UploaderFromBy = Regex("^from\\s+(.+?)\\s+by\\s+(.+)$", RegexOption.IGNORE_CASE)

fun parseBandcampUploader(uploader: String): Pair<String?, String>? {
    val match = UploaderFromBy.matchEntire(uploader.trim()) ?: return null
    val album = match.groupValues[1].trim().takeIf { it.isNotEmpty() }
    val artist = match.groupValues[2].trim().takeIf { it.isNotEmpty() } ?: return null
    return album to artist
}

private val QueryStopWords =
    setOf(
        "official",
        "audio",
        "song",
        "track",
        "music",
        "video",
        "lyrics",
        "original",
        "mp3",
        "песня",
        "трек",
        "музыка",
        "видео",
        "клип",
        "официальный",
        "оригинал",
        "слушать",
        "онлайн",
    )

private val CyrillicToLatin =
    mapOf(
        'а' to "a",
        'б' to "b",
        'в' to "v",
        'г' to "g",
        'д' to "d",
        'е' to "e",
        'ё' to "e",
        'ж' to "zh",
        'з' to "z",
        'и' to "i",
        'й' to "y",
        'к' to "k",
        'л' to "l",
        'м' to "m",
        'н' to "n",
        'о' to "o",
        'п' to "p",
        'р' to "r",
        'с' to "s",
        'т' to "t",
        'у' to "u",
        'ф' to "f",
        'х' to "kh",
        'ц' to "ts",
        'ч' to "ch",
        'ш' to "sh",
        'щ' to "shch",
        'ъ' to "",
        'ы' to "y",
        'ь' to "",
        'э' to "e",
        'ю' to "yu",
        'я' to "ya",
        'і' to "i",
        'ї' to "yi",
        'є' to "ye",
        'ґ' to "g",
    )

private fun transliterate(value: String): String =
    buildString(value.length) {
            value.forEach { char ->
                val mapped = CyrillicToLatin[char]
                if (mapped != null) append(mapped) else append(char)
            }
        }
        .replace(NonAlnum, " ")
        .trim()

private fun textTokens(normalized: String): Set<String> {
    if (normalized.isEmpty()) return emptySet()
    val tokens = HashSet<String>()
    normalized.split(" ").filterTo(tokens) { it.isNotEmpty() }
    transliterate(normalized).split(" ").filterTo(tokens) { it.isNotEmpty() }
    return tokens
}

private fun tokenVariants(token: String): List<String> {
    val translit = transliterate(token)
    return if (translit.isNotEmpty() && translit != token) listOf(token, translit) else listOf(token)
}

private fun editDistanceAtMost(
    a: String,
    b: String,
    limit: Int,
): Boolean {
    if (abs(a.length - b.length) > limit) return false
    var twoBack: IntArray? = null
    var previous = IntArray(b.length + 1) { it }
    for (i in 1..a.length) {
        val current = IntArray(b.length + 1)
        current[0] = i
        var rowMin = i
        for (j in 1..b.length) {
            val cost = if (a[i - 1] == b[j - 1]) 0 else 1
            var value = minOf(previous[j] + 1, current[j - 1] + 1, previous[j - 1] + cost)
            if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) {
                value = minOf(value, twoBack!![j - 2] + 1)
            }
            current[j] = value
            if (value < rowMin) rowMin = value
        }
        if (rowMin > limit) return false
        twoBack = previous
        previous = current
    }
    return previous[b.length] <= limit
}

private fun tokenMatches(
    queryToken: String,
    textToken: String,
): Boolean {
    if (queryToken == textToken) return true
    if (queryToken.length >= 3 && textToken.startsWith(queryToken)) return true
    if (textToken.length >= 3 && queryToken.startsWith(textToken)) return true
    val longest = maxOf(queryToken.length, textToken.length)
    if (longest >= 4 && queryToken.first() == textToken.first()) {
        val limit = if (longest >= 8) 2 else 1
        return editDistanceAtMost(queryToken, textToken, limit)
    }
    return false
}

private fun tokenIn(
    variants: List<String>,
    tokens: Set<String>,
): Boolean = variants.any { variant -> tokens.any { tokenMatches(variant, it) } }

internal fun sharedTokenCount(
    text: String,
    query: String,
): Int {
    val tokens = queryTokens(query)
    if (tokens.isEmpty()) return 0
    val tokensInText = textTokens(normalizeIdentity(text))
    return tokens.count { tokenIn(tokenVariants(it), tokensInText) }
}

private val VariantGroups: List<Pair<String, List<String>>> =
    listOf(
        "slowed" to listOf("slowed", "slowed down", "slowed reverb"),
        "sped" to listOf("sped up", "speed up", "spedup"),
        "distorted" to listOf("distorted", "distortion"),
        "bass" to listOf("bass boosted", "bass boost", "bassboost"),
        "reverb" to listOf("reverb"),
        "looped" to listOf("loop", "looped"),
        "nightcore" to listOf("nightcore"),
        "8d" to listOf("8d", "8d audio"),
        "muffled" to listOf("muffled"),
        "edit" to listOf("edit", "mashup", "nuke edit"),
        "remix" to listOf("remix", "rmx"),
        "cover" to listOf("cover", "tribute"),
        "live" to listOf("live", "concert", "live at"),
        "instrumental" to listOf("instrumental", "karaoke", "backing track"),
        "acoustic" to listOf("acoustic"),
        "demo" to listOf("demo"),
        "practice" to listOf("practice", "rehearsal"),
        "best part" to listOf("best part", "best parts"),
        "animation" to listOf("animation", "animated", "animatic"),
        "midi" to listOf("midi"),
    )

private val VariantTerm =
    Regex(
        "(?<![\\p{L}\\p{N}])(" +
            VariantGroups
                .flatMap { it.second }
                .asSequence()
                .distinct()
                .sortedByDescending { it.length }
                .joinToString("|") { Regex.escape(it) } +
            ")(?![\\p{L}\\p{N}])",
        RegexOption.IGNORE_CASE,
    )

internal fun queryTokens(query: String): List<String> {
    val all = normalizeIdentity(query).split(" ").filter { it.isNotEmpty() }
    val meaningful = all.filter { it !in QueryStopWords }
    return (meaningful.ifEmpty { all }).distinct()
}

private fun sourcePriority(source: SearchSource): Int =
    when (source) {
        SearchSource.Bandcamp -> 0
        SearchSource.YouTube -> 1
        SearchSource.SoundCloud -> 2
    }

private val VariantPhrases = VariantGroups.map { (group, terms) ->
    group to terms.map { " ${normalizeIdentity(it)} " }
}

internal fun variantGroupsIn(text: String): Set<String> {
    val padded = " ${normalizeIdentity(text)} "
    return VariantPhrases.mapNotNullTo(HashSet()) { (group, terms) ->
        if (terms.any { padded.contains(it) }) group else null
    }
}

private fun baseTitleForIdentity(title: String): String {
    val beforeDescriptor = title.substringBefore("//")
    val bracketIndex =
        listOf(beforeDescriptor.indexOf('('), beforeDescriptor.indexOf('['), beforeDescriptor.indexOf('{'))
            .filter { it >= 0 }
            .minOrNull()
    val core =
        if (bracketIndex != null && bracketIndex > 0) {
            beforeDescriptor.substring(0, bracketIndex)
        } else {
            beforeDescriptor
        }
    val variantMatch = VariantTerm.find(core)
    val withoutVariant =
        if (variantMatch != null && variantMatch.range.first > 0) {
            core.substring(0, variantMatch.range.first)
        } else {
            core
        }
    return normalizeIdentity(withoutVariant).ifEmpty { normalizeIdentity(title) }
}

private fun trackDedupeKey(track: RemoteTrack): String =
    "${baseTitleForIdentity(track.title)}|${normalizeIdentity(track.artist)}"

fun rankTracks(
    tracks: List<RemoteTrack>,
    query: String,
    filters: SearchFilters,
    hiddenKeys: Set<String>,
): List<RemoteTrack> {
    val filtered = filterTracks(tracks, filters, hiddenKeys)
    if (filtered.isEmpty()) return filtered
    val tokens = queryTokens(query)
    if (tokens.isEmpty()) return filtered
    val askedGroups = variantGroupsIn(query)
    val asksVariants = askedGroups.isNotEmpty()
    val queryVariants = tokens.map(::tokenVariants)
    val normalizedQuery = tokens.joinToString(" ")
    val compactQuery = normalizedQuery.replace(" ", "")

    data class Scored(
        val track: RemoteTrack,
        val score: Int,
        val index: Int,
    )

    val scored =
        filtered.mapIndexedNotNull { index, track ->
            val artistNorm = normalizeIdentity(track.artist)
            val titleNorm = normalizeIdentity(track.title)
            val albumNorm = normalizeIdentity(track.album.orEmpty())
            val artistTokens = textTokens(artistNorm)
            val titleTokens = textTokens(titleNorm)
            val albumTokens = textTokens(albumNorm)
            var artistCoverage = 0
            var titleCoverage = 0
            var albumCoverage = 0
            for (queryToken in queryVariants) {
                val artistMatch = tokenIn(queryToken, artistTokens)
                val titleMatch = tokenIn(queryToken, titleTokens)
                val albumMatch = tokenIn(queryToken, albumTokens)
                if (!artistMatch && !titleMatch && !albumMatch) return@mapIndexedNotNull null
                if (artistMatch) artistCoverage++
                if (titleMatch) titleCoverage++
                if (albumMatch) albumCoverage++
            }
            val variants =
                variantGroupsIn(listOfNotNull(track.title, track.album).joinToString(" "))
            val hasVariant = variants.isNotEmpty()
            var score =
                artistCoverage * 120 + titleCoverage * 90 + albumCoverage * 20
            if (normalizedQuery.isNotEmpty() && " $titleNorm ".contains(" $normalizedQuery ")) {
                score += 70
            }
            if (titleNorm == normalizedQuery) {
                score += 70
            } else if (!hasVariant && baseTitleForIdentity(track.title) == normalizedQuery) {
                score += 45
            }
            val compactText = "$titleNorm $artistNorm $albumNorm".replace(" ", "")
            if (compactQuery.length >= 4 && compactText.contains(compactQuery)) score += 25
            if (!asksVariants) {
                val extraTitleWords = titleNorm
                    .split(" ")
                    .filter { it.isNotEmpty() && it !in QueryStopWords }
                    .distinct()
                    .count { word ->
                        val variantsOfWord =
                            listOf(word, transliterate(word)).filter { it.isNotEmpty() }
                        queryVariants.none { queryToken ->
                            queryToken.any { q ->
                                variantsOfWord.any { tokenMatches(q, it) }
                            }
                        }
                    }
                score -= extraTitleWords * 35
            }
            if (track.official) score += 35
            if (track.source == SearchSource.Bandcamp && artistCoverage > 0) score += 45
            if (hasVariant) {
                if (asksVariants) {
                    if (variants.any { it in askedGroups }) score += 80 else score -= 20
                } else {
                    score -= 100
                }
            }
            Scored(track, score, index)
        }

    val sorted =
        scored.sortedWith(
            compareByDescending<Scored> { it.score }
                .thenBy { sourcePriority(it.track.source) }
                .thenBy { it.index },
        )
    val seen = HashSet<String>()
    val result = mutableListOf<RemoteTrack>()
    for (item in sorted) {
        if (seen.add(trackDedupeKey(item.track))) result.add(item.track)
    }
    return result
}

fun interleave(chunks: List<List<RemoteTrack>>): List<RemoteTrack> {
    val result = mutableListOf<RemoteTrack>()
    var index = 0
    var added = true
    while (added) {
        added = false
        chunks.forEach { chunk ->
            if (index < chunk.size) {
                result.add(chunk[index])
                added = true
            }
        }
        index++
    }
    return result
}

fun sanitizeFileName(title: String, artist: String): String {
    val raw =
        listOf(artist, title)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString(" - ")
            .ifEmpty { "track" }
    val cleaned =
        raw
            .map { char ->
                if (char.isISOControl() || char in "\\/:*?\"<>|") ' ' else char
            }
            .joinToString("")
            .replace(Regex("\\s+"), " ")
            .trim()
            .trim('.')
    var result = cleaned.take(120).trim().ifEmpty { "track" }
    while (result.toByteArray(Charsets.UTF_8).size > 150 && result.isNotEmpty()) {
        result = result.dropLast(1).trim()
    }
    return result.ifEmpty { "track" }
}
