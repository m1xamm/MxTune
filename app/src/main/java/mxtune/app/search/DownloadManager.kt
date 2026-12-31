package mxtune.app.search

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import mxtune.app.data.PlaylistStore
import mxtune.app.data.Track
import mxtune.app.sharing.SharedTrackDownloader

sealed interface DownloadState {
    data object Resolving : DownloadState

    data class Downloading(val progress: Float?) : DownloadState

    data object Saving : DownloadState

    data object Failed : DownloadState
}

class DownloadManager(
    context: Context,
    private val playlists: PlaylistStore,
) {
    private val appContext = context.applicationContext
    private val prefs = SearchPrefs(appContext)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val active = mutableMapOf<String, Job>()
    private val permits = Semaphore(2)

    private val _states = MutableStateFlow<Map<String, DownloadState>>(emptyMap())
    val states: StateFlow<Map<String, DownloadState>> = _states.asStateFlow()

    private val _downloaded = MutableStateFlow(prefs.downloaded())
    val downloaded: StateFlow<Map<String, Long>> = _downloaded.asStateFlow()

    var onLibraryChanged: () -> Unit = {}

    init {
        scope.launch {
            val snapshot = _downloaded.value
            if (snapshot.isEmpty()) return@launch
            val stale = withContext(Dispatchers.IO) {
                staleDownloads(snapshot, ::canReadLibrary, ::queryExistingIds)
            }
            if (stale.isEmpty()) return@launch
            val current = _downloaded.value
            val updated = current.withoutStaleDownloads(stale)
            if (updated.size == current.size) return@launch
            _downloaded.value = updated
            prefs.saveDownloaded(updated)
        }
    }

    private fun canReadLibrary(): Boolean {
        val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        if (appContext.checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED) return false
        val state = Environment.getExternalStorageState()
        if (state != Environment.MEDIA_MOUNTED && state != Environment.MEDIA_MOUNTED_READ_ONLY) return false
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
            MediaStore.VOLUME_EXTERNAL_PRIMARY in MediaStore.getExternalVolumeNames(appContext)
    }

    private fun queryExistingIds(ids: List<Long>): Set<Long>? {
        val column = MediaStore.Audio.Media._ID
        return appContext.contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            arrayOf(column),
            "$column IN (${ids.joinToString(",") { "?" }})",
            ids.map { it.toString() }.toTypedArray(),
            null,
        )?.use { cursor ->
            if (cursor.extras.getBoolean(DocumentsContract.EXTRA_LOADING)) return null
            val found = HashSet<Long>()
            while (cursor.moveToNext()) found.add(cursor.getLong(0))
            found.takeIf { it.size == cursor.count }
        }
    }

    fun download(track: RemoteTrack, targetPlaylist: String?) {
        start(track.key, targetPlaylist) { update ->
            TrackDownloader.download(
                context = appContext,
                track = track,
                onPhase = update,
                onProgress = { update(DownloadState.Downloading(it)) },
            )
        }
    }

    internal suspend fun downloadForRestore(track: RemoteTrack): Long? {
        val key = track.key
        val existing = active[key]
        if (existing == null) download(track, null)
        val job = active[key]
        try {
            job?.join()
        } catch (error: CancellationException) {
            if (existing == null && _states.value[key] != DownloadState.Saving) job?.cancel()
            throw error
        }
        return _downloaded.value[key]
    }

    internal fun downloadShared(track: Track) {
        val key = track.streamUri?.toString() ?: return
        start(key, null) { update -> SharedTrackDownloader.download(appContext, track, update) }
    }

    internal fun cancelShared(track: Track) {
        val key = track.streamUri?.toString() ?: return
        if (_states.value[key] != DownloadState.Saving) active[key]?.cancel()
    }

    private fun start(key: String, targetPlaylist: String?, download: suspend ((DownloadState) -> Unit) -> Long) {
        if (key in active || key in _downloaded.value) return
        setState(key, DownloadState.Resolving)
        val job = scope.launch(start = CoroutineStart.LAZY) {
            try {
                val id =
                    withContext(Dispatchers.IO) {
                        permits.withPermit {
                            download { setState(key, it) }
                        }
                    }
                val updated = _downloaded.value + (key to id)
                _downloaded.value = updated
                prefs.saveDownloaded(updated)
                if (targetPlaylist != null) playlists.addTracks(targetPlaylist, listOf(id))
                _states.update { it - key }
                onLibraryChanged()
            } catch (_: TimeoutCancellationException) {
                setState(key, DownloadState.Failed)
            } catch (error: CancellationException) {
                _states.update { it - key }
                throw error
            } catch (_: Exception) {
                setState(key, DownloadState.Failed)
            } finally {
                active.remove(key)
            }
        }
        active[key] = job
        job.start()
    }

    private fun setState(key: String, state: DownloadState) {
        _states.update { it + (key to state) }
    }

    fun release() {
        scope.cancel()
    }
}

internal suspend fun staleDownloads(
    snapshot: Map<String, Long>,
    canRead: () -> Boolean,
    query: (List<Long>) -> Set<Long>?,
): Map<String, Long> {
    try {
        if (snapshot.isEmpty() || !canRead()) return emptyMap()
        val missing = snapshot.values.toMutableSet()
        for (ids in missing.chunked(500)) {
            currentCoroutineContext().ensureActive()
            missing.removeAll(query(ids) ?: return emptyMap())
        }
        if (missing.isEmpty() || !canRead()) return emptyMap()
        return snapshot.filterValues { it in missing }
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        return emptyMap()
    }
}

internal fun Map<String, Long>.withoutStaleDownloads(stale: Map<String, Long>): Map<String, Long> =
    filterNot { (key, id) -> stale[key] == id }
