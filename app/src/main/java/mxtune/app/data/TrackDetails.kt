package mxtune.app.data

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class TrackDetails(
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val format: String,
    val bitrateKbps: Int?,
    val sampleRateHz: Int?,
    val channels: Int?,
    val sizeBytes: Long?,
    val path: String,
)

suspend fun loadTrackDetails(context: Context, track: Track): TrackDetails =
    withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        var metaTitle: String? = null
        var metaArtist: String? = null
        var metaAlbum: String? = null
        var metaDuration: Long? = null
        var metaBitrate: Int? = null
        val retriever = MediaMetadataRetriever()
        try {
            val opened = runCatching { retriever.setDataSource(context, track.uri) }.isSuccess
            if (opened) {
                fun meta(key: Int): String? =
                    runCatching { retriever.extractMetadata(key) }
                        .getOrNull()
                        ?.trim()
                        ?.takeIf { it.isNotEmpty() }
                metaTitle = meta(MediaMetadataRetriever.METADATA_KEY_TITLE)
                metaArtist = meta(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                metaAlbum = meta(MediaMetadataRetriever.METADATA_KEY_ALBUM)
                metaDuration = meta(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                metaBitrate = meta(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toIntOrNull()
            }
        } finally {
            runCatching { retriever.release() }
        }

        var storeAlbum: String? = null
        var storeSize: Long? = null
        runCatching {
            resolver
                .query(
                    track.uri,
                    arrayOf(MediaStore.Audio.Media.ALBUM, MediaStore.Audio.Media.SIZE),
                    null,
                    null,
                    null,
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val albumIndex = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM)
                        if (albumIndex >= 0) {
                            val value = cursor.getString(albumIndex)?.trim()
                            if (!value.isNullOrEmpty() && value != MediaStore.UNKNOWN_STRING) {
                                storeAlbum = value
                            }
                        }
                        val sizeIndex = cursor.getColumnIndex(MediaStore.Audio.Media.SIZE)
                        if (sizeIndex >= 0) {
                            val size = cursor.getLong(sizeIndex)
                            if (size > 0L) storeSize = size
                        }
                    }
                }
        }

        var trackMime: String? = null
        var sampleRate: Int? = null
        var channels: Int? = null
        var formatBitrate: Int? = null
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(context, track.uri, null)
            for (index in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(index)
                val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                if (!mime.startsWith("audio/")) continue
                trackMime = mime
                if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                    sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE).takeIf { it > 0 }
                }
                if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                    channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT).takeIf { it > 0 }
                }
                if (format.containsKey(MediaFormat.KEY_BIT_RATE)) {
                    formatBitrate = format.getInteger(MediaFormat.KEY_BIT_RATE).takeIf { it > 0 }
                }
                break
            }
        } catch (_: Exception) {
        } finally {
            runCatching { extractor.release() }
        }

        val mime = trackMime ?: runCatching { resolver.getType(track.uri) }.getOrNull()
        val extension = track.path.substringAfterLast('.', "").lowercase()
        val pathExtension =
            extension.takeIf { value ->
                value.length in 1..8 && value.all { it.isLetterOrDigit() }
            }
        val format =
            when {
                pathExtension != null -> pathExtension.uppercase()
                mime != null -> formatLabel(mime)
                else -> ""
            }
        val rawBitrate = formatBitrate ?: metaBitrate
        val bitrateKbps =
            rawBitrate
                ?.takeIf { it > 0 }
                ?.let { ((it + 500) / 1000).takeIf { value -> value > 0 } }
        val sizeBytes =
            storeSize
                ?: runCatching { File(track.path).length() }.getOrNull()?.takeIf { it > 0L }
        TrackDetails(
            title = metaTitle.orEmpty(),
            artist = metaArtist.orEmpty(),
            album = metaAlbum?.takeIf { it != MediaStore.UNKNOWN_STRING } ?: storeAlbum.orEmpty(),
            durationMs = metaDuration?.takeIf { it > 0L } ?: 0L,
            format = format,
            bitrateKbps = bitrateKbps,
            sampleRateHz = sampleRate,
            channels = channels,
            sizeBytes = sizeBytes,
            path = track.path,
        )
    }

private fun formatLabel(mime: String): String =
    when (mime.lowercase()) {
        "audio/mpeg" -> "MP3"
        "audio/mp4", "audio/m4a", "audio/x-m4a" -> "M4A"
        "audio/flac" -> "FLAC"
        "audio/ogg", "audio/vorbis" -> "OGG"
        "audio/opus" -> "OPUS"
        "audio/wav", "audio/x-wav" -> "WAV"
        "audio/aac" -> "AAC"
        else -> mime.substringAfter('/').uppercase()
    }
