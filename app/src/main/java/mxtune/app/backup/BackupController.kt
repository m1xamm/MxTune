package mxtune.app.backup

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mxtune.app.R
import mxtune.app.data.FAVORITES_PLAYLIST_KEY
import mxtune.app.data.LibraryPreferences
import mxtune.app.data.MusicLibrary
import mxtune.app.data.PlaylistStore
import mxtune.app.data.Track
import mxtune.app.history.ListeningHistory
import mxtune.app.search.DownloadManager
import mxtune.app.search.RemoteTrack

internal data class BackupProgress(val title: Int, val done: Int = 0, val total: Int = 0)

internal data class TrackChoice(
    val song: Song,
    val candidates: List<RemoteTrack>,
    val response: CompletableDeferred<RemoteTrack?>,
)

internal class BackupController(
    private val context: Context,
    private val scope: CoroutineScope,
    private val store: PlaylistStore,
    private val downloads: DownloadManager,
    private val onRestored: (Boolean) -> Unit,
) {
    private var job: Job? = null
    var source by mutableStateOf<BackupFile?>(null)
        private set
    var progress by mutableStateOf<BackupProgress?>(null)
        private set
    var choice by mutableStateOf<TrackChoice?>(null)
        private set
    var result by mutableStateOf<RestoreResult?>(null)
        private set
    var message by mutableStateOf<Int?>(null)
        private set

    suspend fun snapshot(tracks: List<Track>) = withContext(Dispatchers.Default) {
        musicSnapshot(
            tracks, store.load(), store.loadFavorites(),
            store.loadBuiltInOrder(null), store.loadBuiltInOrder(FAVORITES_PLAYLIST_KEY),
        )
    }

    fun reset() {
        if (progress != null) return
        source = null
        result = null
        message = null
    }

    fun cancel() {
        job?.cancel()
    }

    private fun runOperation(title: Int, error: Int, operation: suspend () -> Unit) {
        if (progress != null) return
        message = null
        progress = BackupProgress(title)
        job = scope.launch {
            try {
                operation()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                message = error
            } finally {
                choice = null
                progress = null
            }
        }
    }

    fun save(uri: Uri, snapshot: BackupFile?, settings: Boolean, names: Set<String?>, statistics: Boolean) =
        runOperation(R.string.backup_saving, R.string.backup_save_error) {
            val listens = if (statistics) ListeningHistory.get(context).exportListens() else null
            withContext(Dispatchers.IO) {
                val music = snapshot?.select(false, names) ?: BackupFile(null, emptyList(), emptyList())
                val file = music.copy(
                    settings = if (settings) captureSettings(context) else null,
                    listens = listens,
                )
                val output = context.contentResolver.openOutputStream(uri, "wt") ?: throw IOException()
                output.use { file.writeTo(it) }
            }
            message = R.string.backup_saved
        }

    fun open(uri: Uri) = runOperation(R.string.backup_reading, R.string.backup_read_error) {
        source = withContext(Dispatchers.IO) {
            val input = context.contentResolver.openInputStream(uri) ?: throw IOException()
            input.use(::readBackup)
        }
    }

    fun restore(settings: Boolean, names: Set<String?>, statistics: Boolean) {
        val backup = source ?: return
        runOperation(R.string.backup_restoring, R.string.backup_restore_error) {
            val file = withContext(Dispatchers.Default) { backup.select(settings, names, statistics) }
            val device = if (file.songs.isEmpty()) emptyList() else withContext(Dispatchers.IO) {
                val library = MusicLibrary(context)
                val filters = LibraryPreferences(context).read()
                library.scan().partition(filters::visible).let { (shown, hidden) ->
                    (shown + hidden).map { it.track }
                }
            }
            val restored = restoreMusic(
                file, device, ::findMatches, downloads::downloadForRestore,
                choose = { song, candidates ->
                    val request = TrackChoice(song, candidates, CompletableDeferred())
                    choice = request
                    val selected = request.response.await()
                    choice = null
                    selected
                },
                progress = { done, total -> progress = BackupProgress(R.string.backup_restoring, done, total) },
            )
            currentCoroutineContext().ensureActive()
            file.settings?.let { restoreSettings(context, it) }
            if (restored.lists.isNotEmpty()) store.restoreLists(restored.lists)
            file.listens?.let { ListeningHistory.get(context).restoreListens(it) }
            onRestored(file.settings != null)
            source = null
            result = restored
        }
    }
}
