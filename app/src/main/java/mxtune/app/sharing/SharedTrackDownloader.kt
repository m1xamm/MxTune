package mxtune.app.sharing

import android.content.Context
import android.media.MediaMetadataRetriever
import android.webkit.MimeTypeMap
import computer.iroh.IrohAndroid
import java.io.File
import java.io.IOException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import mxtune.app.data.Track
import mxtune.app.search.DownloadState
import mxtune.app.search.TrackDownloader
import mxtune.app.search.sanitizeFileName

internal object SharedTrackDownloader {
    suspend fun download(
        context: Context,
        track: Track,
        setState: (DownloadState) -> Unit,
    ): Long {
        val reference = IrohTrackReference.fromUri(track.streamUri) ?: throw IOException("Missing shared track")
        val temporary = File.createTempFile("shared-audio-", ".part", context.cacheDir)
        try {
            IrohAndroid.installAndroidContext(context)
            val peer = IrohPlaylistTransport.bind()
            try {
                peer.readTrack(reference.target, reference.trackId) { stream ->
                    var written = 0L
                    var lastPercent = -1
                    setState(DownloadState.Downloading(0f.takeIf { stream.length > 0 }))
                    temporary.outputStream().buffered().use { output ->
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val chunk = stream.read()
                            if (chunk.isEmpty()) break
                            output.write(chunk)
                            written += chunk.size
                            if (stream.length > 0) {
                                val percent = (written.toDouble() * 100 / stream.length).toInt().coerceIn(0, 100)
                                if (percent != lastPercent) {
                                    lastPercent = percent
                                    setState(DownloadState.Downloading(percent / 100f))
                                }
                            }
                        }
                    }
                    if (written == 0L || stream.length >= 0 && written != stream.length) {
                        throw IOException("Incomplete shared audio")
                    }
                }
            } finally {
                peer.shutdown()
            }
            val metadata = MediaMetadataRetriever()
            val mime = try {
                metadata.setDataSource(temporary.absolutePath)
                if (metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) != "yes") {
                    throw IOException("Shared file contains no audio")
                }
                metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE)
                    ?: throw IOException("Unknown shared audio format")
            } finally {
                metadata.release()
            }
            val extension = when (mime) {
                "audio/mpeg" -> "mp3"
                "audio/mp4", "video/mp4" -> "m4a"
                "audio/aac", "audio/aac-adts" -> "aac"
                "audio/wav", "audio/x-wav" -> "wav"
                "audio/flac", "audio/x-flac" -> "flac"
                "audio/ogg", "application/ogg" -> "ogg"
                else -> MimeTypeMap.getSingleton().getExtensionFromMimeType(mime)
                    ?: throw IOException("Unsupported shared audio container")
            }
            currentCoroutineContext().ensureActive()
            setState(DownloadState.Saving)
            currentCoroutineContext().ensureActive()
            return TrackDownloader.saveToLibrary(
                context, temporary, sanitizeFileName(track.title, track.artist), extension,
                if (extension == "m4a") "audio/mp4" else mime, track.title, track.artist,
                stageLegacyFile = true,
            )
        } finally {
            temporary.delete()
        }
    }
}
