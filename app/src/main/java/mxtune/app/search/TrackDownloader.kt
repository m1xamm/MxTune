package mxtune.app.search

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.media.MediaCodec
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.MediaScannerConnection
import android.media.MediaExtractor
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.RandomAccessFile
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request
import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.FieldKey
import org.jaudiotagger.tag.TagOptionSingleton
import org.jaudiotagger.tag.images.ArtworkFactory

internal data class DownloadRange(val start: Long, val end: Long) {
    val size get() = end - start + 1
    val header get() = "bytes=$start-$end"

    fun responseTotal(value: String?): Long? {
        val match = contentRange.matchEntire(value?.trim() ?: return null) ?: return null
        val (first, last, total) = match.destructured
        if (first.toLongOrNull() != start || last.toLongOrNull() != end) return null
        return total.toLongOrNull()?.takeIf { it > end }
    }

    companion object {
        private val contentRange = Regex("""bytes (\d+)-(\d+)/(\d+)""", RegexOption.IGNORE_CASE)

        fun hls(spec: String, previousEnd: Long): DownloadRange {
            val length = spec.substringBefore('@').toLongOrNull() ?: throw IOException("Invalid range length")
            val offset = if ('@' in spec) {
                spec.substringAfter('@').toLongOrNull() ?: throw IOException("Invalid range offset")
            } else previousEnd
            if (offset < 0 || length <= 0 || length > Long.MAX_VALUE - offset) throw IOException("Invalid range")
            return DownloadRange(offset, offset + length - 1)
        }
    }
}

internal fun wholeResponseLength(status: Int, range: String?, length: Long, expected: Long? = null): Long? {
    val size = length.takeIf { it >= 0 } ?: expected
    if (size == 0L || expected != null && size != expected) throw IOException("Unexpected response length")
    if (status == 200 && range == null) return size
    if (status == 206 && size != null && DownloadRange(0, size - 1).responseTotal(range) == size) return size
    throw IOException("Expected a complete response, got HTTP $status")
}

internal class DownloadProgress(private val total: Long, private val publish: (Float) -> Unit) {
    private var done = 0L
    private var last = -1

    @Synchronized
    fun advance(amount: Long) {
        if (amount <= 0 || amount > total - done) throw IOException("Invalid download size")
        done += amount
        val percent = if (done == total) 100 else (done.toDouble() * 100 / total).toInt().coerceAtMost(99)
        if (percent > last) {
            last = percent
            publish(percent / 100f)
        }
    }
}

internal suspend fun InputStream.copyDownload(
    expected: Long?,
    progress: DownloadProgress?,
    write: (ByteArray, Int, Int) -> Unit,
) {
    val context = currentCoroutineContext()
    val buffer = ByteArray(128 * 1024)
    var written = 0L
    while (true) {
        context.ensureActive()
        val count = read(buffer)
        if (count < 0) break
        if (count == 0 || expected != null && count > expected - written) throw IOException("Invalid response size")
        context.ensureActive()
        write(buffer, 0, count)
        written += count
        progress?.advance(count.toLong())
    }
    if (written == 0L || expected != null && written != expected) throw IOException("Incomplete response")
}

internal suspend fun downloadParts(count: Int, workers: Int, transfer: suspend (Int) -> Unit) = coroutineScope {
    require(workers > 0)
    val next = AtomicInteger()
    repeat(minOf(count, workers)) {
        launch(Dispatchers.IO) {
            while (isActive) {
                val index = next.getAndIncrement()
                if (index >= count) break
                transfer(index)
            }
        }
    }
}

object TrackDownloader {
    private const val FolderName = "MxTune"
    private const val BufferSize = 128 * 1024
    private const val ParallelWorkers = 6

    suspend fun download(
        context: Context,
        track: RemoteTrack,
        onPhase: (DownloadState) -> Unit,
        onProgress: (Float?) -> Unit,
    ): Long {
        NewPipeEngine.init()
        val dir = File(context.cacheDir, "search_downloads").apply { mkdirs() }
        val token = UUID.randomUUID().toString()
        onPhase(DownloadState.Downloading(null))
        val fetched = fetchAudio(track, dir, token, onProgress)
        val ext = fetched.ext
        val mime = fetched.mime
        val sourceForTag = fetched.file
        val tagged = File(dir, "$token-tagged.$ext")
        var cover: File? = null
        try {
            currentCoroutineContext().ensureActive()
            cover = runCatching { fetchCover(dir, "$token-cover", track.coverUrl) }.getOrNull()
            currentCoroutineContext().ensureActive()
            val useTagged =
                if (ext.equals("m4a", true) || ext.equals("mp4", true)) {
                    runCatching {
                            Mp4Tagger.writeTagged(
                                input = sourceForTag,
                                output = tagged,
                                title = track.title,
                                artist = track.artist,
                                cover = cover,
                            )
                        }
                        .getOrDefault(false)
                } else {
                    runCatching {
                            sourceForTag.copyTo(tagged, overwrite = true)
                            tagFile(tagged, track.title, track.artist, cover)
                        }
                        .getOrDefault(false)
                }
            val finalFile = if (useTagged) tagged else sourceForTag
            currentCoroutineContext().ensureActive()
            onPhase(DownloadState.Saving)
            val baseName = sanitizeFileName(track.title, track.artist)
            return saveToLibrary(context, finalFile, baseName, ext, mime, track.title, track.artist)
        } finally {
            fetched.temps.forEach { it.delete() }
            tagged.delete()
            cover?.delete()
        }
    }

    private data class AudioFetch(
        val file: File,
        val ext: String,
        val mime: String,
        val temps: List<File>,
    )

    private suspend fun fetchAudio(
        track: RemoteTrack,
        dir: File,
        token: String,
        onProgress: (Float?) -> Unit,
    ): AudioFetch {
        var attempt = 0
        while (true) {
            currentCoroutineContext().ensureActive()
            val audio = NewPipeEngine.resolveAudio(track)
            currentCoroutineContext().ensureActive()
            val ext = audio.format.filter { it.isLetterOrDigit() }.take(8).ifEmpty { "m4a" }
            val mime = mimeFor(ext, audio.mimeType)
            val raw = File(dir, "$token-raw.$ext")
            val remuxed = File(dir, "$token-remux.$ext")
            try {
                raw.delete()
                remuxed.delete()
                val source =
                    if (audio.hls) {
                        downloadHls(audio.url, raw, onProgress)
                        val remuxedOk = runCatching { remuxHls(raw, remuxed) }.isSuccess
                        if (remuxedOk) remuxed else raw
                    } else {
                        downloadToFile(audio.url, raw, onProgress)
                        raw
                    }
                return AudioFetch(source, ext, mime, listOf(raw, remuxed))
            } catch (error: Exception) {
                raw.delete()
                remuxed.delete()
                if (error is CancellationException || attempt >= 2) throw error
                attempt++
                NewPipeEngine.invalidateAudio(track.key)
                delay(300L * attempt)
            }
        }
    }

    private data class HlsSegment(
        val uri: String,
        val range: DownloadRange?,
    )

    private suspend fun downloadHls(playlistUrl: String, target: File, onProgress: (Float?) -> Unit) {
        var currentUrl = playlistUrl
        var playlist = fetchText(currentUrl)
        var depth = 0
        while (playlist.lineSequence().any { it.trim().startsWith("#EXT-X-STREAM-INF") } && depth < 2) {
            var bestBandwidth = -1
            var bestUri: String? = null
            var pendingBandwidth = -1
            playlist.lines().map { it.trim() }.forEach { line ->
                if (line.startsWith("#EXT-X-STREAM-INF")) {
                    pendingBandwidth =
                        Regex("BANDWIDTH=(\\d+)")
                            .find(line)
                            ?.groupValues
                            ?.getOrNull(1)
                            ?.toIntOrNull() ?: 0
                } else if (line.isNotEmpty() && !line.startsWith("#") && pendingBandwidth >= 0) {
                    if (pendingBandwidth > bestBandwidth) {
                        bestBandwidth = pendingBandwidth
                        bestUri = line
                    }
                    pendingBandwidth = -1
                }
            }
            val chosen = bestUri ?: throw IOException("Empty HLS master playlist")
            val base = currentUrl.toHttpUrlOrNull()
            currentUrl = base?.resolve(chosen)?.toString() ?: chosen
            playlist = fetchText(currentUrl)
            depth++
        }
        if (!playlist.contains("#EXTM3U")) throw IOException("Invalid HLS playlist")
        val lines = playlist.lines().map { it.trim() }
        if (lines.any { it.startsWith("#EXT-X-KEY") }) throw IOException("Encrypted HLS is not supported")
        val mapLine = lines.firstOrNull { it.startsWith("#EXT-X-MAP:") } ?: throw IOException("Missing HLS init segment")
        val initUri =
            Regex("URI=\"([^\"]+)\"").find(mapLine)?.groupValues?.getOrNull(1)
                ?: throw IOException("Missing HLS init URI")
        val initRange =
            Regex("BYTERANGE=\"([^\"]+)\"")
                .find(mapLine)
                ?.groupValues
                ?.getOrNull(1)
                ?.let { DownloadRange.hls(it, 0L) }
        val segments = mutableListOf<HlsSegment>()
        var pendingRange: DownloadRange? = null
        var previousEnd = 0L
        lines.forEach { line ->
            if (line.startsWith("#EXT-X-BYTERANGE:")) {
                val parsed = DownloadRange.hls(line.substringAfter(":").trim(), previousEnd)
                pendingRange = parsed
                previousEnd = parsed.end + 1
            } else if (line.isNotEmpty() && !line.startsWith("#")) {
                segments.add(HlsSegment(line, pendingRange))
                pendingRange = null
            }
        }
        if (segments.isEmpty()) throw IOException("Empty HLS playlist")
        val base = currentUrl.toHttpUrlOrNull()
        fun resolve(uri: String): String = base?.resolve(uri)?.toString() ?: uri
        val dir = target.parentFile ?: throw IOException("Missing target directory")
        val prefix = "${target.name}.part"
        val initPart = File(dir, "$prefix-init")
        val segmentParts = List(segments.size) { File(dir, "$prefix-$it") }
        val tempFiles = ArrayList<File>(1 + segments.size).apply {
            add(initPart)
            addAll(segmentParts)
        }
        try {
            fetchToFile(resolve(initUri), initRange, initPart)
            val progress = DownloadProgress(segments.size.toLong(), onProgress)
            downloadParts(segments.size, ParallelWorkers) { index ->
                val segment = segments[index]
                fetchToFile(resolve(segment.uri), segment.range, segmentParts[index])
                progress.advance(1)
            }
            target.outputStream().buffered(BufferSize).use { output ->
                initPart.inputStream().buffered(BufferSize).use { it.copyTo(output, BufferSize) }
                segmentParts.forEach { part ->
                    currentCoroutineContext().ensureActive()
                    part.inputStream().buffered(BufferSize).use { it.copyTo(output, BufferSize) }
                }
            }
        } finally {
            tempFiles.forEach { it.delete() }
        }
    }

    private fun fetchText(url: String): String {
        val request = Request.Builder().url(url).header("User-Agent", NewPipeEngine.UserAgent).build()
        NewPipeEngine.client.newCall(request).execute().use { response ->
            val body = response.body ?: throw IOException("Empty playlist")
            val size = wholeResponseLength(response.code, response.header("Content-Range"), body.contentLength())
            val limit = 8L * 1024 * 1024
            if (size != null && size > limit || body.source().request(limit + 1)) throw IOException("Playlist too large")
            return body.string()
        }
    }

    private suspend fun fetchToFile(url: String, range: DownloadRange?, target: File) {
        val builder =
            Request.Builder()
                .url(url)
                .header("User-Agent", NewPipeEngine.UserAgent)
                .header("Accept-Encoding", "identity")
        if (range != null) builder.header("Range", range.header)
        NewPipeEngine.client.newCall(builder.build()).execute().use { response ->
            val body = response.body ?: throw IOException("Empty segment")
            val header = response.header("Content-Range")
            val expected = if (range == null) {
                wholeResponseLength(response.code, header, body.contentLength())
            } else {
                if (response.code != 206 || range.responseTotal(header) == null) throw IOException("Unexpected segment range")
                range.size
            }
            body.byteStream().use { input ->
                target.outputStream().buffered(BufferSize).use { output ->
                    input.copyDownload(expected, null, output::write)
                }
            }
        }
    }

    private fun remuxHls(input: File, output: File) {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(input.absolutePath)
            var trackIndex = -1
            var format: MediaFormat? = null
            for (index in 0 until extractor.trackCount) {
                val candidate = extractor.getTrackFormat(index)
                val mime = candidate.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    trackIndex = index
                    format = candidate
                    break
                }
            }
            val trackFormat = format ?: throw IOException("No audio track in HLS stream")
            if (trackIndex < 0) throw IOException("No audio track in HLS stream")
            extractor.selectTrack(trackIndex)
            val maxInput = runCatching { trackFormat.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE) }.getOrDefault(0)
            val capacity = maxInput.coerceIn(256 * 1024, 2 * 1024 * 1024)
            val buffer = java.nio.ByteBuffer.allocateDirect(capacity)
            val info = MediaCodec.BufferInfo()
            val muxer = MediaMuxer(output.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            try {
                val outTrack = muxer.addTrack(trackFormat)
                muxer.start()
                while (true) {
                    buffer.clear()
                    val size = extractor.readSampleData(buffer, 0)
                    if (size < 0) break
                    info.offset = 0
                    info.size = size
                    info.presentationTimeUs = extractor.sampleTime
                    info.flags = extractor.sampleFlags and MediaCodec.BUFFER_FLAG_KEY_FRAME
                    muxer.writeSampleData(outTrack, buffer, info)
                    if (!extractor.advance()) break
                }
                muxer.stop()
            } finally {
                runCatching { muxer.release() }
            }
        } finally {
            extractor.release()
        }
    }

    private suspend fun downloadToFile(url: String, target: File, onProgress: (Float?) -> Unit) {
        val total = probeRangeTotal(url)
        if (total != null && total > 512 * 1024) {
            try {
                downloadRanged(url, target, total, onProgress)
                return
            } catch (_: IOException) {
                target.delete()
            }
        }
        currentCoroutineContext().ensureActive()
        downloadSequential(url, target, total, onProgress)
    }

    private fun probeRangeTotal(url: String): Long? =
        runCatching {
                val request =
                    Request.Builder()
                        .url(url)
                        .header("User-Agent", NewPipeEngine.UserAgent)
                        .header("Accept-Encoding", "identity")
                        .header("Range", "bytes=0-0")
                        .build()
                NewPipeEngine.client.newCall(request).execute().use { response ->
                    if (response.code != 206) return@use null
                    DownloadRange(0, 0).responseTotal(response.header("Content-Range"))
                }
            }
            .getOrNull()

    private suspend fun downloadRanged(
        url: String,
        target: File,
        total: Long,
        onProgress: (Float?) -> Unit,
    ) {
        val workers = ParallelWorkers
        val chunk = (total - 1) / workers + 1
        val progress = DownloadProgress(total, onProgress)
        RandomAccessFile(target, "rw").use { it.setLength(total) }
        downloadParts(workers, workers) { index ->
            val start = index * chunk
            if (start < total) {
                val end = start + minOf(total - start, chunk) - 1
                downloadRange(url, start, end, target, total, progress)
            }
        }
    }

    private suspend fun downloadRange(
        url: String,
        start: Long,
        end: Long,
        target: File,
        total: Long,
        progress: DownloadProgress,
    ) {
        val request =
            Request.Builder()
                .url(url)
                .header("User-Agent", NewPipeEngine.UserAgent)
                .header("Accept-Encoding", "identity")
                .header("Range", "bytes=$start-$end")
                .build()
        NewPipeEngine.client.newCall(request).execute().use { response ->
            if (response.code != 206) throw IOException("HTTP ${response.code}")
            if (DownloadRange(start, end).responseTotal(response.header("Content-Range")) != total) {
                throw IOException("Unexpected download range")
            }
            val body = response.body ?: throw IOException("Empty response")
            RandomAccessFile(target, "rw").use { file ->
                file.seek(start)
                body.byteStream().use { input ->
                    input.copyDownload(end - start + 1, progress, file::write)
                }
            }
        }
    }

    private suspend fun downloadSequential(url: String, target: File, expected: Long?, onProgress: (Float?) -> Unit) {
        val request = Request.Builder().url(url).header("User-Agent", NewPipeEngine.UserAgent)
            .header("Accept-Encoding", "identity").build()
        NewPipeEngine.client.newCall(request).execute().use { response ->
            val body = response.body ?: throw IOException("Empty response")
            val total = wholeResponseLength(response.code, response.header("Content-Range"), body.contentLength(), expected)
            val progress = total?.let { DownloadProgress(it, onProgress) }
            body.byteStream().use { input ->
                target.outputStream().buffered(BufferSize).use { output ->
                    input.copyDownload(total, progress, output::write)
                }
            }
        }
    }

    private fun fetchCover(dir: File, token: String, url: String?): File? {
        if (url.isNullOrBlank()) return null
        for (candidate in NewPipeEngine.highResCoverUrls(url)) {
            val file =
                runCatching {
                        val request =
                            Request.Builder()
                                .url(candidate)
                                .header("User-Agent", NewPipeEngine.UserAgent)
                                .build()
                        NewPipeEngine.client.newCall(request).execute().use { response ->
                            if (!response.isSuccessful) return@use null
                            val body = response.body ?: return@use null
                            val bytes = body.coverBytes() ?: return@use null
                            val png =
                                bytes.size > 4 &&
                                    bytes[0] == 0x89.toByte() &&
                                    bytes[1] == 0x50.toByte()
                            val file = File(dir, if (png) "$token.png" else "$token.jpg")
                            file.writeBytes(bytes)
                            file
                        }
                    }
                    .getOrNull()
            if (file != null) return file
        }
        return null
    }

    private fun tagFile(file: File, title: String, artist: String, cover: File?): Boolean {
        if (file.extension.lowercase() !in setOf("m4a", "mp3", "flac", "ogg", "wav")) return false
        TagOptionSingleton.getInstance().isAndroid = true
        val audio = AudioFileIO.read(file)
        val tag = audio.tagOrCreateAndSetDefault
        tag.setField(FieldKey.TITLE, title.trim().take(200))
        if (artist.isNotBlank()) tag.setField(FieldKey.ARTIST, artist.trim().take(200))
        if (cover != null && cover.length() > 0L) {
            runCatching {
                val artwork = ArtworkFactory.createArtworkFromFile(cover)
                artwork.description = "Cover"
                artwork.pictureType = 3
                tag.setField(artwork)
            }
        }
        audio.commit()
        return true
    }

    private fun mimeFor(ext: String, fallback: String): String =
        when (ext.lowercase()) {
            "m4a", "mp4" -> "audio/mp4"
            "mp3" -> "audio/mpeg"
            else -> fallback.ifBlank { "audio/*" }
        }

    internal fun saveToLibrary(
        context: Context,
        source: File,
        baseName: String,
        ext: String,
        mime: String,
        title: String,
        artist: String,
        stageLegacyFile: Boolean = false,
    ): Long {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val relativePath = "${Environment.DIRECTORY_MUSIC}/$FolderName/"
            val displayName = uniqueDisplayName(resolver, collection, relativePath, baseName, ext)
            val values =
                ContentValues().apply {
                    put(MediaStore.Audio.Media.DISPLAY_NAME, displayName)
                    put(MediaStore.Audio.Media.MIME_TYPE, mime)
                    put(MediaStore.Audio.Media.RELATIVE_PATH, relativePath)
                    put(MediaStore.Audio.Media.IS_PENDING, 1)
                    put(MediaStore.Audio.Media.TITLE, title.trim())
                    if (artist.isNotBlank()) put(MediaStore.Audio.Media.ARTIST, artist.trim())
                }
            val uri = resolver.insert(collection, values) ?: throw IOException("MediaStore insert failed")
            try {
                resolver.openOutputStream(uri, "w").use { output ->
                    if (output == null) throw IOException("Cannot open output stream")
                    source.inputStream().use { input -> input.copyTo(output) }
                }
                val finish =
                    ContentValues().apply {
                        put(MediaStore.Audio.Media.IS_PENDING, 0)
                    }
                if (resolver.update(uri, finish, null, null) != 1) throw IOException("MediaStore publish failed")
                return ContentUris.parseId(uri)
            } catch (error: Exception) {
                runCatching { resolver.delete(uri, null, null) }
                throw error
            }
        }
        val dir =
            File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), FolderName)
                .apply { mkdirs() }
        val target = uniqueLegacyFile(dir, baseName, ext)
        if (stageLegacyFile) {
            val staging = File.createTempFile(".mxtune-", ".part", dir)
            try {
                source.copyTo(staging, overwrite = true)
                java.nio.file.Files.move(staging.toPath(), target.toPath())
            } finally {
                staging.delete()
            }
        } else {
            source.copyTo(target, overwrite = false)
        }
        val scanned = CompletableDeferred<Long>()
        MediaScannerConnection.scanFile(context, arrayOf(target.absolutePath), arrayOf(mime)) { _, uri ->
            if (uri != null) scanned.complete(ContentUris.parseId(uri)) else scanned.complete(-1L)
        }
        val id = runBlocking { withTimeoutOrNull(15_000L) { scanned.await() } } ?: -1L
        if (id <= 0L) {
            target.delete()
            throw IOException("Media scan failed")
        }
        return id
    }

    private fun uniqueDisplayName(
        resolver: android.content.ContentResolver,
        collection: android.net.Uri,
        relativePath: String,
        baseName: String,
        ext: String,
    ): String {
        val existing = HashSet<String>()
        runCatching {
            resolver
                .query(
                    collection,
                    arrayOf(MediaStore.Audio.Media.DISPLAY_NAME),
                    "${MediaStore.Audio.Media.RELATIVE_PATH} = ?",
                    arrayOf(relativePath),
                    null,
                )
                ?.use { cursor ->
                    while (cursor.moveToNext()) {
                        cursor.getString(0)?.let { existing.add(it.lowercase()) }
                    }
                }
        }
        val first = "$baseName.$ext"
        if (first.lowercase() !in existing) return first
        var index = 2
        while (true) {
            val candidate = "$baseName ($index).$ext"
            if (candidate.lowercase() !in existing) return candidate
            index++
        }
    }

    private fun uniqueLegacyFile(dir: File, baseName: String, ext: String): File {
        val first = File(dir, "$baseName.$ext")
        if (!first.exists()) return first
        var index = 2
        while (true) {
            val candidate = File(dir, "$baseName ($index).$ext")
            if (!candidate.exists()) return candidate
            index++
        }
    }
}
