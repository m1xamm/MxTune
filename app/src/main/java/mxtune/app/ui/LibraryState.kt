package mxtune.app.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mxtune.app.R
import mxtune.app.data.LibraryEntry
import mxtune.app.data.LibraryFilters
import mxtune.app.data.LibraryPreferences
import mxtune.app.data.MusicLibrary
import mxtune.app.data.Track

internal class LibraryState(private val context: Context) {
    val preferences = LibraryPreferences(context)
    private val library = MusicLibrary(context)
    val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }
    var filters by mutableStateOf(preferences.read())
        private set
    var granted by mutableStateOf(hasAccess())
        private set
    var entries by mutableStateOf<List<LibraryEntry>?>(null)
        private set
    var tracks by mutableStateOf<List<Track>?>(null)
        private set
    var lastScan by mutableLongStateOf(0L)
        private set
    var scanning by mutableStateOf(false)
        private set
    var request by mutableIntStateOf(0)
        private set

    private fun hasAccess() = ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    fun update(value: LibraryFilters) {
        if (filters == value) return
        preferences.save(value)
        filters = value
    }

    fun refresh() {
        granted = hasAccess()
        if (!granted) {
            entries = null
            tracks = null
            lastScan = 0L
        }
        request++
    }

    suspend fun scan() {
        if (!granted) return
        scanning = true
        try {
            entries = library.scan()
            lastScan = System.currentTimeMillis()
        } catch (_: IOException) {
            Toast.makeText(context, R.string.library_read_failed, Toast.LENGTH_SHORT).show()
        } finally {
            scanning = false
        }
    }

    suspend fun applyFilters() {
        val snapshot = entries ?: return
        val settings = filters
        tracks = withContext(Dispatchers.Default) {
            snapshot.mapNotNull { if (settings.visible(it)) it.track else null }
        }
    }

    suspend fun observe(lifecycle: Lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            if (hasAccess() != granted || filters.automatic && lastScan > 0) refresh()
            if (!granted || !filters.automatic) return@repeatOnLifecycle
            val resolver = context.contentResolver
            var pending: kotlinx.coroutines.Job? = null
            val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) {
                    pending?.cancel()
                    pending = launch {
                        delay(450)
                        refresh()
                    }
                }
            }
            resolver.registerContentObserver(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, true, observer)
            try {
                awaitCancellation()
            } finally {
                resolver.unregisterContentObserver(observer)
            }
        }
    }
}

@Composable
internal fun rememberLibraryState(): LibraryState {
    val context = LocalContext.current.applicationContext
    val state = remember(context) { LibraryState(context) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(state, lifecycle, state.filters.automatic, state.granted) { state.observe(lifecycle) }
    LaunchedEffect(state, state.request) { state.scan() }
    LaunchedEffect(state.entries, state.filters) {
        if (state.filters.minimumSeconds > 0) delay(180)
        state.applyFilters()
    }
    return state
}
