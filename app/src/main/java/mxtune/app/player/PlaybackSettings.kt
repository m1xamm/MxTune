package mxtune.app.player

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

internal data class PlaybackSettings(
    val crossfade: Boolean = false,
    val seconds: Int = 5,
    val smoothPause: Boolean = false,
    val rememberPosition: Boolean = true,
    val resumeHeadphones: Boolean = false,
    val pauseDisconnect: Boolean = true,
    val pauseOnDuck: Boolean = false,
    val saveQueue: Boolean = true,
    val continueLibrary: Boolean = false,
    val avoidRecent: Boolean = false,
)

internal class PlaybackPreferences private constructor(context: Context) {
    companion object {
        private var instance: PlaybackPreferences? = null

        @Synchronized
        fun get(context: Context): PlaybackPreferences =
            instance ?: PlaybackPreferences(context.applicationContext).also { instance = it }
    }

    private val prefs = context.getSharedPreferences("playback_settings", Context.MODE_PRIVATE)
    private fun read() =
        PlaybackSettings(
            crossfade = prefs.getBoolean("crossfade", false),
            seconds = prefs.getInt("seconds", 5).coerceIn(1, 12),
            smoothPause = prefs.getBoolean("smooth_pause", false),
            rememberPosition = prefs.getBoolean("remember_position", true),
            resumeHeadphones = prefs.getBoolean("resume_headphones", false),
            pauseDisconnect = prefs.getBoolean("pause_disconnect", true),
            pauseOnDuck = prefs.getBoolean("pause_on_duck", false),
            saveQueue = prefs.getBoolean("save_queue", true),
            continueLibrary = prefs.getBoolean("continue_library", false),
            avoidRecent = prefs.getBoolean("avoid_recent", false),
        )
    private val settings = MutableStateFlow(read())
    val state: StateFlow<PlaybackSettings> = settings

    fun reload() {
        settings.value = read()
    }

    fun update(value: PlaybackSettings) {
        if (value == settings.value) return
        prefs.edit()
            .putBoolean("crossfade", value.crossfade)
            .putInt("seconds", value.seconds)
            .putBoolean("smooth_pause", value.smoothPause)
            .putBoolean("remember_position", value.rememberPosition)
            .putBoolean("resume_headphones", value.resumeHeadphones)
            .putBoolean("pause_disconnect", value.pauseDisconnect)
            .putBoolean("pause_on_duck", value.pauseOnDuck)
            .putBoolean("save_queue", value.saveQueue)
            .putBoolean("continue_library", value.continueLibrary)
            .putBoolean("avoid_recent", value.avoidRecent)
            .apply()
        settings.value = value
    }
}
