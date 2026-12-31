package mxtune.app.search

import java.util.concurrent.TimeUnit
import okhttp3.Dispatcher
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem

internal class AudioSourceCache(
    private val capacity: Int = 256,
    private val now: () -> Long = System::nanoTime,
) {
    private data class Entry(val audio: AudioSource, val created: Long)
    private val entries = LinkedHashMap<String, Entry>(16, 0.75f, true)
    private val ttl = TimeUnit.MINUTES.toNanos(30)

    @Synchronized
    operator fun get(key: String): AudioSource? {
        val entry = entries[key] ?: return null
        if (now() - entry.created < ttl) return entry.audio
        entries.remove(key)
        return null
    }

    @Synchronized
    operator fun set(key: String, value: AudioSource) {
        entries[key] = Entry(value, now())
        if (entries.size > capacity) entries.remove(entries.keys.first())
    }

    @Synchronized
    fun remove(key: String) {
        entries.remove(key)
    }

    @Synchronized
    fun clear() = entries.clear()
}

object NewPipeEngine {
    const val UserAgent =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .dispatcher(
                Dispatcher().apply {
                    maxRequests = 24
                    maxRequestsPerHost = 8
                },
            )
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    private val cache = AudioSourceCache()

    @Synchronized
    fun init() {
        if (initialized) return
        NewPipe.init(OkHttpDownloader(client))
        initialized = true
    }

    private var initialized = false

    fun service(source: SearchSource) =
        when (source) {
            SearchSource.YouTube -> ServiceList.YouTube
            SearchSource.SoundCloud -> ServiceList.SoundCloud
            SearchSource.Bandcamp -> ServiceList.Bandcamp
        }

    private val coverIdPattern = Regex("""(?:/vi(?:_webp)?/|[?&]v=)([A-Za-z0-9_-]{11})""")

    fun highResCoverUrls(url: String?): List<String> {
        if (url.isNullOrBlank()) return emptyList()
        if (
            !url.contains("ytimg.com") &&
                !url.contains("youtube.com") &&
                !url.contains("youtu.be")
        ) {
            return listOf(url)
        }
        val id = coverIdPattern.find(url)?.groupValues?.getOrNull(1) ?: return listOf(url)
        val urls = mutableListOf<String>()
        listOf("maxresdefault", "sddefault", "hqdefault").forEach { name ->
            val candidate = "https://i.ytimg.com/vi/$id/$name.jpg"
            if (candidate != url) urls += candidate
        }
        urls += url
        return urls.distinct()
    }

    fun resolveAudio(track: RemoteTrack): AudioSource {
        cache[track.key]?.let { return it }
        val source =
            runCatching { resolveDirect(track) }.getOrNull()
                ?: resolveYouTubeFallback(track)
        cache[track.key] = source
        return source
    }

    private fun resolveDirect(track: RemoteTrack): AudioSource {
        init()
        val info = StreamInfo.getInfo(track.pageUrl)
        val streams =
            info.audioStreams.filter {
                (it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP && it.content.isNotBlank()) ||
                    (it.deliveryMethod == DeliveryMethod.HLS &&
                        it.content.isNotBlank() &&
                        it.format?.suffix?.lowercase() == "m4a")
            }
        val best =
            streams
                .filter { it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP }
                .sortedWith(compareBy({ formatPriority(it) }, { -it.averageBitrate }))
                .firstOrNull()
                ?: streams
                    .filter { it.deliveryMethod == DeliveryMethod.HLS }
                    .sortedByDescending { it.averageBitrate }
                    .firstOrNull()
                ?: throw IllegalStateException("No playable audio stream")
        return AudioSource(
            url = best.content,
            format = best.format?.suffix ?: "m4a",
            mimeType = best.format?.mimeType ?: "audio/mp4",
            hls = best.deliveryMethod == DeliveryMethod.HLS,
        )
    }

    private fun resolveYouTubeFallback(track: RemoteTrack): AudioSource {
        init()
        val query =
            listOf(track.title, track.artist).filter { it.isNotBlank() }.joinToString(" ")
        if (query.isBlank()) throw IllegalStateException("No playable audio stream")
        val service = ServiceList.YouTube
        val handler = service.searchQHFactory.fromQuery(query, listOf("music_songs"), "")
        val info =
            runCatching { SearchInfo.getInfo(service, handler) }.getOrNull()
                ?: throw IllegalStateException("No playable audio stream")
        val candidates =
            info.relatedItems
                .filterIsInstance<StreamInfoItem>()
                .mapNotNull { mapStreamTrack(it, SearchSource.YouTube, query) }
                .filter { it.pageUrl != track.pageUrl }
                .take(8)
        for (candidate in candidates) {
            val found = runCatching { resolveDirect(candidate) }.getOrNull()
            if (found != null) return found
        }
        throw IllegalStateException("No playable audio stream")
    }

    private fun formatPriority(stream: AudioStream): Int =
        when (stream.format?.name?.lowercase()) {
            "m4a" -> 0
            "mp3" -> 1
            else -> 2
        }

    fun invalidateAudio(key: String) {
        cache.remove(key)
    }

    fun clearAudioCache() {
        cache.clear()
    }

    private class OkHttpDownloader(
        private val client: OkHttpClient,
    ) : Downloader() {
        override fun execute(request: Request): Response {
            val builder =
                okhttp3.Request.Builder()
                    .url(request.url())
                    .header("User-Agent", UserAgent)
            val method = request.httpMethod()
            val data = request.dataToSend()
            val body = data?.toRequestBody("application/octet-stream".toMediaTypeOrNull())
            builder.method(method, body)
            request.headers().forEach { (name, values) ->
                builder.removeHeader(name)
                values.forEach { builder.addHeader(name, it) }
            }
            client.newCall(builder.build()).execute().use { response ->
                if (response.code == 429) {
                    throw ReCaptchaException("reCaptcha Challenge requested", request.url())
                }
                val bodyText = response.body?.string().orEmpty()
                return Response(
                    response.code,
                    response.message,
                    response.headers.toMultimap(),
                    bodyText,
                    response.request.url.toString(),
                )
            }
        }
    }
}
