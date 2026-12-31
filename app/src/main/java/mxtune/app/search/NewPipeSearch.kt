package mxtune.app.search

import java.text.Normalizer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.Image
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.channel.ChannelInfoItem
import org.schabi.newpipe.extractor.linkhandler.SearchQueryHandler
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType

data class SourceChunk(
    val items: List<RemoteTrack>,
    val hasMore: Boolean,
    val error: Boolean = false,
)

data class ArtistChunk(
    val items: List<RemoteArtist>,
    val hasMore: Boolean,
    val error: Boolean = false,
)

data class AlbumChunk(
    val items: List<RemoteAlbum>,
    val hasMore: Boolean,
    val error: Boolean = false,
)

private const val ItemsPerChunk = 15
private const val MaxPagesPerFetch = 3
private const val SoundCloudPreviewDurationMs = 30_000L
private val ArtistTitleSeparator = Regex("\\s+[-–—]\\s+")
private val TrailingBracket = Regex("""^(.*?)\s*[(\[{]([^)\]}]+)[)\]}]$""")
private val TitleByArtist = Regex("^(.*?)\\s+by\\s+(.+)$", RegexOption.IGNORE_CASE)
private val AudioExtension = Regex("\\.(mp3|m4a|wav|flac|ogg)$", RegexOption.IGNORE_CASE)
private val UploaderTagPrefix = Regex("""^[^\p{L}\p{N}]*[\[(][^\])]*[\])]\s*""")
private val LeadingTagWithRest = Regex("""^[^\p{L}\p{N}]*[\[(]([^\])]*)[\])]\s*(.+)$""")
private val AnimationWords =
    Regex(
        "(?<![\\p{L}\\p{N}])(animation|animated|animatic|анимация|аниматик)(?![\\p{L}\\p{N}])",
        RegexOption.IGNORE_CASE,
    )

internal fun bestThumbnail(images: List<Image>?): String? {
    val list = images.orEmpty().filter { it.url.isNotBlank() }
    if (list.isEmpty()) return null
    return list.maxByOrNull { image ->
        val width = if (image.width > 0) image.width else 0
        val height = if (image.height > 0) image.height else 0
        width.toLong() * height
    }?.url
}

private fun splitArtistDescriptor(
    artist: String,
    query: String,
): Pair<String, String> {
    if (query.isBlank() || sharedTokenCount(artist, query) == 0) return artist to ""
    val words = artist.split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (words.size <= 1) return artist to ""
    val cut = words.indexOfFirst { sharedTokenCount(it, query) == 0 }
    if (cut <= 0) return artist to ""
    return words.take(cut).joinToString(" ") to words.drop(cut).joinToString(" ")
}

private fun cleanStyledText(text: String): String {
    val hasMathAlnum =
        text.codePoints().anyMatch { code -> code in 0x1D400..0x1D7FF }
    return if (hasMathAlnum) Normalizer.normalize(text, Normalizer.Form.NFKD) else text
}

private fun splitOuterByQueryPhrase(
    outer: String,
    query: String,
): Pair<String, String>? {
    val words = outer.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (words.size < 3) return null
    val queryWords = queryTokens(query).map { normalizeIdentity(it) }
    if (queryWords.size < 2) return null
    val normalizedWords = words.map { normalizeIdentity(it) }
    var bestStart = -1
    var bestEnd = -1
    for (start in words.indices) {
        for (end in start + 1 until words.size) {
            val slice = normalizedWords.subList(start, end + 1)
            if (slice.size >= words.size) continue
            val index = indexOfSlice(queryWords, slice)
            if (index >= 0 && slice.size > bestEnd - bestStart) {
                bestStart = start
                bestEnd = end
            }
        }
    }
    if (bestStart < 0) return null
    val artist = words.subList(bestStart, bestEnd + 1).joinToString(" ")
    val rest =
        (words.subList(0, bestStart) + words.subList(bestEnd + 1, words.size))
            .joinToString(" ")
            .trim()
    if (rest.isEmpty() || artist.isEmpty()) return null
    return displayArtist(artist) to rest
}

private fun indexOfSlice(
    source: List<String>,
    target: List<String>,
): Int {
    if (target.isEmpty() || target.size > source.size) return -1
    for (i in 0..source.size - target.size) {
        var matches = true
        for (j in target.indices) {
            if (source[i + j] != target[j]) {
                matches = false
                break
            }
        }
        if (matches) return i
    }
    return -1
}

private fun displayArtist(artist: String): String =
    if (artist.none { it.isUpperCase() }) {
        artist.split(" ").joinToString(" ") { word ->
            word.replaceFirstChar { char -> char.titlecase() }
        }
    } else {
        artist
    }

private fun appendDescriptor(
    title: String,
    descriptor: String,
): String {
    if (descriptor.isEmpty()) return title
    return when {
        descriptor.startsWith("(") ||
            descriptor.startsWith("[") ||
            descriptor.startsWith("{") ||
            descriptor.startsWith("//") -> "$title $descriptor"
        else -> "$title ($descriptor)"
    }
}

private fun stripLeadingTags(
    title: String,
    query: String,
): String {
    var current = title
    while (true) {
        val match = LeadingTagWithRest.matchEntire(current) ?: return current
        val tag = match.groupValues[1].trim()
        val rest = match.groupValues[2].trim()
        if (rest.isEmpty()) return current
        if (variantGroupsIn(tag).isNotEmpty()) return current
        if (sharedTokenCount(tag, query) > 0) return current
        current = rest
    }
}

internal fun parseSongTitle(
    title: String,
    query: String,
): Pair<String, String>? {
    val cleaned = title.replace('_', ' ').replace(Regex("\\s+"), " ").trim()
    val match = ArtistTitleSeparator.find(cleaned)
    if (match == null) {
        val bracket = TrailingBracket.matchEntire(cleaned)
        if (bracket != null) {
            val outer = bracket.groupValues[1].trim()
            val inner = bracket.groupValues[2].trim()
            if (outer.isEmpty() || inner.isEmpty()) return null
            if (inner.any { it.isDigit() }) return null
            if (variantGroupsIn(inner).isNotEmpty()) {
                val phrase = splitOuterByQueryPhrase(outer, query) ?: return null
                return phrase.first to appendDescriptor(phrase.second, "($inner)")
            }
            if (sharedTokenCount(outer, query) == 0 || sharedTokenCount(inner, query) == 0) return null
            return displayArtist(inner) to outer
        }
        val byMatch = TitleByArtist.matchEntire(cleaned) ?: return null
        val song = byMatch.groupValues[1].trim()
        val artist = byMatch.groupValues[2].trim()
        if (song.isEmpty() || artist.isEmpty()) return null
        if (artist.any { it.isDigit() } || artist.split(" ").size < 2) return null
        if (sharedTokenCount(song, query) == 0 || sharedTokenCount(artist, query) == 0) return null
        return displayArtist(artist) to song
    }
    val left = cleaned.substring(0, match.range.first).trim()
    val right = cleaned.substring(match.range.last + 1).trim()
    if (left.isEmpty() || right.isEmpty()) return null
    val bracketIndex = right.indexOfFirst { it == '(' || it == '[' }
    val slashIndex = right.indexOf("//")
    val cutIndex = listOf(bracketIndex, slashIndex).filter { it >= 0 }.minOrNull()
    val rightBase = if (cutIndex != null) right.substring(0, cutIndex).trim() else right
    val rightSuffix = if (cutIndex != null) right.substring(cutIndex).trim() else ""
    if (rightBase.isEmpty()) return null
    val leftScore = sharedTokenCount(left, query)
    val rightScore = sharedTokenCount(rightBase, query)
    val artistOnRight =
        rightScore > leftScore && (leftScore > 0 || rightScore >= 2)
    return if (artistOnRight) {
        val (artist, descriptor) = splitArtistDescriptor(rightBase, query)
        val extra = listOf(descriptor, rightSuffix).filter { it.isNotEmpty() }.joinToString(" ")
        displayArtist(artist) to appendDescriptor(left, extra)
    } else {
        val (artist, descriptor) = splitArtistDescriptor(left, query)
        displayArtist(artist) to appendDescriptor(right, descriptor)
    }
}

internal fun mapStreamTrack(
    item: StreamInfoItem,
    source: SearchSource,
    query: String = "",
): RemoteTrack? {
    val type = runCatching { item.streamType }.getOrNull()
    if (
        type == StreamType.LIVE_STREAM ||
            type == StreamType.AUDIO_LIVE_STREAM ||
            type == StreamType.POST_LIVE_STREAM
    ) {
        return null
    }
    if (runCatching { item.isShortFormContent }.getOrDefault(false)) return null
    val rawTitle = item.name?.trim().orEmpty()
    val url = item.url?.trim().orEmpty()
    if (rawTitle.isEmpty() || url.isEmpty()) return null
    if (AnimationWords.containsMatchIn(rawTitle)) return null
    val displayTitle = cleanStyledText(rawTitle)
    val cleanedTitle =
        if (source == SearchSource.SoundCloud) {
            val normalized =
                displayTitle
                    .replace('_', ' ')
                    .replace(AudioExtension, "")
                    .replace(Regex("\\s+"), " ")
                    .trim()
            stripLeadingTags(normalized, query)
        } else {
            if (source == SearchSource.YouTube) stripLeadingTags(displayTitle, query) else displayTitle
        }
    val parsedTitle =
        if (source != SearchSource.Bandcamp) parseSongTitle(cleanedTitle, query) else null
    val title = parsedTitle?.second ?: cleanedTitle
    val durationMs = if (item.duration > 0) item.duration * 1000L else 0L
    if (source == SearchSource.SoundCloud && durationMs == SoundCloudPreviewDurationMs) return null
    val rawUploader = item.uploaderName?.trim().orEmpty()
    val hadTagPrefix = UploaderTagPrefix.containsMatchIn(rawUploader)
    val strippedUploader = rawUploader.replace(UploaderTagPrefix, "").trim()
    val topic = source == SearchSource.YouTube && rawUploader.endsWith(" - Topic", ignoreCase = true)
    val uploader =
        when {
            topic -> rawUploader.dropLast(" - Topic".length).trim()
            hadTagPrefix -> displayArtist(strippedUploader)
            else -> rawUploader
        }
    val parsed = parseBandcampUploader(rawUploader)
    return RemoteTrack(
        key = "${source.key}:$url",
        source = source,
        title = title,
        artist = parsed?.second ?: parsedTitle?.first ?: uploader,
        durationMs = durationMs,
        coverUrl = bestThumbnail(item.thumbnails),
        pageUrl = url,
        album = parsed?.first,
        official = topic,
    )
}

internal fun mapArtistItem(item: ChannelInfoItem, source: SearchSource): RemoteArtist? {
    val name = item.name?.trim().orEmpty()
    val url = item.url?.trim().orEmpty()
    if (name.isEmpty() || url.isEmpty()) return null
    return RemoteArtist(
        key = "${source.key}:$url",
        source = source,
        name = name,
        url = url,
        avatarUrl = bestThumbnail(item.thumbnails),
    )
}

internal fun mapAlbumItem(item: PlaylistInfoItem, source: SearchSource): RemoteAlbum? {
    val name = item.name?.trim().orEmpty()
    val url = item.url?.trim().orEmpty()
    if (name.isEmpty() || url.isEmpty()) return null
    return RemoteAlbum(
        key = "${source.key}:$url",
        source = source,
        name = name,
        artist = item.uploaderName?.trim().orEmpty(),
        url = url,
        coverUrl = bestThumbnail(item.thumbnails),
        trackCount = item.streamCount.coerceAtLeast(0L),
    )
}

class SourceSession(
    private val source: SearchSource,
) {
    private val trackBuffer = ArrayDeque<RemoteTrack>()
    private val artistBuffer = ArrayDeque<RemoteArtist>()
    private val albumBuffer = ArrayDeque<RemoteAlbum>()
    private val seen = HashSet<String>()
    private var queryHandler: SearchQueryHandler? = null
    private var nextPage: Page? = null
    private var failed = false
    private var searchQuery = ""

    suspend fun start(query: String): Boolean =
        withContext(Dispatchers.IO) {
            try {
                NewPipeEngine.init()
                searchQuery = query
                val service = NewPipeEngine.service(source)
                val filters = if (source == SearchSource.YouTube) listOf("music_songs") else emptyList()
                val handler = service.searchQHFactory.fromQuery(query, filters, "")
                queryHandler = handler
                val info = SearchInfo.getInfo(service, handler)
                currentCoroutineContext().ensureActive()
                enqueue(info.relatedItems)
                nextPage = info.nextPage?.takeIf { !it.url.isNullOrBlank() }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                failed = true
            }
            failed
        }

    fun drainTracks(limit: Int = ItemsPerChunk): SourceChunk {
        val items = mutableListOf<RemoteTrack>()
        while (items.size < limit && trackBuffer.isNotEmpty()) items.add(trackBuffer.removeFirst())
        return SourceChunk(items, hasMore = !failed && (trackBuffer.isNotEmpty() || nextPage != null), error = failed)
    }

    fun drainArtists(limit: Int = ItemsPerChunk): ArtistChunk {
        val items = mutableListOf<RemoteArtist>()
        while (items.size < limit && artistBuffer.isNotEmpty()) items.add(artistBuffer.removeFirst())
        return ArtistChunk(items, hasMore = !failed && (artistBuffer.isNotEmpty() || nextPage != null), error = failed)
    }

    fun drainAlbums(limit: Int = ItemsPerChunk): AlbumChunk {
        val items = mutableListOf<RemoteAlbum>()
        while (items.size < limit && albumBuffer.isNotEmpty()) items.add(albumBuffer.removeFirst())
        return AlbumChunk(items, hasMore = !failed && (albumBuffer.isNotEmpty() || nextPage != null), error = failed)
    }

    suspend fun nextTracks(limit: Int = ItemsPerChunk): SourceChunk =
        withContext(Dispatchers.IO) {
            fetchUntil(limit) { trackBuffer.size }
            drainTracks(limit)
        }

    suspend fun nextArtists(limit: Int = ItemsPerChunk): ArtistChunk =
        withContext(Dispatchers.IO) {
            fetchUntil(limit) { artistBuffer.size }
            drainArtists(limit)
        }

    suspend fun nextAlbums(limit: Int = ItemsPerChunk): AlbumChunk =
        withContext(Dispatchers.IO) {
            fetchUntil(limit) { albumBuffer.size }
            drainAlbums(limit)
        }

    private suspend fun fetchUntil(limit: Int, bufferSize: () -> Int) {
        if (failed) return
        var fetched = 0
        while (bufferSize() < limit && nextPage != null && fetched < MaxPagesPerFetch) {
            currentCoroutineContext().ensureActive()
            try {
                fetchNext()
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                failed = true
                nextPage = null
                break
            }
            fetched++
        }
    }

    private suspend fun fetchNext() {
        val page = nextPage ?: return
        val service = NewPipeEngine.service(source)
        val handler = queryHandler ?: error("Search not started")
        val more = SearchInfo.getMoreItems(service, handler, page)
        currentCoroutineContext().ensureActive()
        enqueue(more.items)
        val following = more.nextPage
        nextPage =
            if (following == null || following.url.isNullOrBlank() || following.url == page.url) {
                null
            } else {
                following
            }
    }

    private fun enqueue(items: List<*>) {
        items.forEach { item ->
            when (item) {
                is StreamInfoItem ->
                    mapStreamTrack(item, source, searchQuery)?.let { track ->
                        if (seen.add(track.key)) trackBuffer.addLast(track)
                    }
                is ChannelInfoItem ->
                    mapArtistItem(item, source)?.let { artist ->
                        if (seen.add(artist.key)) artistBuffer.addLast(artist)
                    }
                is PlaylistInfoItem ->
                    mapAlbumItem(item, source)?.let { album ->
                        if (seen.add(album.key)) albumBuffer.addLast(album)
                    }
            }
        }
    }
}
