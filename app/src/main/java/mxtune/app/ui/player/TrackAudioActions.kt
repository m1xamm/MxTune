package mxtune.app.ui.player

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import mxtune.app.R
import mxtune.app.data.Track

internal fun shareTrackAudio(context: Context, track: Track) {
    val uri = track.uri
    val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull() ?: "audio/*"
    val send =
        Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newUri(context.contentResolver, track.title, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    runCatching {
        context.startActivity(Intent.createChooser(send, context.getString(R.string.track_share_title)))
    }
}

internal fun exportFileName(context: Context, track: Track): String {
    val extension = track.path.substringAfterLast('.', "").lowercase()
    val safeExtension =
        extension.takeIf { value ->
            value.length in 1..8 && value.all { it.isLetterOrDigit() }
        }
    val suffix =
        if (safeExtension != null) {
            ".$safeExtension"
        } else {
            when (runCatching { context.contentResolver.getType(track.uri) }.getOrNull()) {
                "audio/mpeg" -> ".mp3"
                "audio/mp4", "audio/m4a", "audio/x-m4a" -> ".m4a"
                "audio/flac" -> ".flac"
                "audio/ogg", "audio/opus" -> ".ogg"
                "audio/wav", "audio/x-wav" -> ".wav"
                "audio/aac" -> ".aac"
                else -> ".mp3"
            }
        }
    val base =
        listOf(track.artist.trim(), track.title.trim())
            .filter { it.isNotEmpty() }
            .joinToString(" - ")
            .ifBlank { "track" }
    val safe =
        base.replace(Regex("[\\\\/:*?\"<>|\\u0000-\\u001f]"), "_")
            .trim()
            .take(80)
    return safe + suffix
}

internal suspend fun copyTrackTo(context: Context, track: Track, target: Uri): Boolean =
    withContext(Dispatchers.IO) {
        try {
            val input = context.contentResolver.openInputStream(track.uri) ?: return@withContext false
            input.use { source ->
                val output = context.contentResolver.openOutputStream(target) ?: return@withContext false
                output.use { destination -> source.copyTo(destination) }
            }
            true
        } catch (_: Exception) {
            false
        }
    }
