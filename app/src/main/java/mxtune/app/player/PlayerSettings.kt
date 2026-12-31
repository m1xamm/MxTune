package mxtune.app.player

import android.content.Context

enum class PlayerColorSource(val storageKey: String) {
    Cover("cover"),
    Theme("theme"),
    Custom("custom"),
}

enum class ProgressThumb(val storageKey: String) {
    Bar("bar"),
    Circle("circle"),
    Square("square"),
    Diamond("diamond"),
    Triangle("triangle"),
    Custom("custom"),
}

enum class ProgressTrack(val storageKey: String) {
    Wave("wave"),
    Flat("flat"),
    Segmented("segmented"),
}

data class ProgressThumbShape(
    val widthDp: Int = 8,
    val heightDp: Int = 18,
    val cornerPercent: Int = 75,
)

data class ProgressAppearance(
    val thumb: ProgressThumb = ProgressThumb.Bar,
    val showThumb: Boolean = true,
    val customThumb: ProgressThumbShape = ProgressThumbShape(),
    val track: ProgressTrack = ProgressTrack.Wave,
    val thicknessDp: Int = 4,
    val waveStrength: Float = 1f,
    val wavelengthDp: Int = 24,
) {
    val activeWaveStrength get() = if (track == ProgressTrack.Wave) waveStrength else 0f
}

data class LyricsAppearance(
    val centered: Boolean = false,
    val fontSizeSp: Int = 22,
    val spacingPercent: Int = 100,
)

data class PlayerSettings(
    val colorSource: PlayerColorSource = PlayerColorSource.Cover,
    val hue: Float = 170f,
    val followThemeBrightness: Boolean = true,
    val brightness: Float = 0.66f,
    val progress: ProgressAppearance = ProgressAppearance(),
    val lyrics: LyricsAppearance = LyricsAppearance(),
)

class PlayerPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("player_appearance", Context.MODE_PRIVATE)

    fun load(): PlayerSettings {
        val defaults = PlayerSettings()
        val progress = defaults.progress
        val sourceKey = prefs.getString("color_source", null)
        val thumbKey = prefs.getString("progress_thumb", null)
        val trackKey = prefs.getString("progress_track", null)
        val waveStrength = prefs.getFloat("wave_strength", progress.waveStrength).coerceIn(0f, 2f)
        val legacyColor = if (prefs.getBoolean("cover_color", true)) PlayerColorSource.Cover else PlayerColorSource.Theme
        val legacyTrack = if (waveStrength > 0f) ProgressTrack.Wave else ProgressTrack.Flat
        return PlayerSettings(
            colorSource = PlayerColorSource.entries.firstOrNull { it.storageKey == sourceKey } ?: legacyColor,
            hue = prefs.getFloat("player_hue", defaults.hue).coerceIn(0f, 359f),
            followThemeBrightness = prefs.getBoolean("follow_theme_brightness", defaults.followThemeBrightness),
            brightness = prefs.getFloat("brightness", defaults.brightness).coerceIn(0f, 1f),
            progress = ProgressAppearance(
                thumb = ProgressThumb.entries.firstOrNull { it.storageKey == thumbKey } ?: progress.thumb,
                showThumb = prefs.getBoolean("show_thumb", thumbKey != "hidden"),
                customThumb = ProgressThumbShape(
                    widthDp = prefs.getInt("thumb_width", progress.customThumb.widthDp).coerceIn(3, 20),
                    heightDp = prefs.getInt("thumb_height", progress.customThumb.heightDp).coerceIn(6, 20),
                    cornerPercent = prefs.getInt("thumb_corner", progress.customThumb.cornerPercent).coerceIn(0, 100),
                ),
                track = ProgressTrack.entries.firstOrNull { it.storageKey == trackKey } ?: legacyTrack,
                thicknessDp = prefs.getInt("track_thickness", progress.thicknessDp).coerceIn(2, 8),
                waveStrength = waveStrength.takeIf { it > 0f } ?: progress.waveStrength,
                wavelengthDp = prefs.getInt("wavelength", progress.wavelengthDp).coerceIn(12, 48),
            ),
            lyrics = LyricsAppearance(
                centered = prefs.getBoolean("centered_lyrics", defaults.lyrics.centered),
                fontSizeSp = prefs.getInt("lyrics_font_size", defaults.lyrics.fontSizeSp).coerceIn(16, 34),
                spacingPercent = prefs.getInt("lyrics_spacing", defaults.lyrics.spacingPercent).coerceIn(80, 150),
            ),
        )
    }

    fun save(settings: PlayerSettings) {
        val progress = settings.progress
        prefs.edit()
            .putString("color_source", settings.colorSource.storageKey)
            .putFloat("player_hue", settings.hue)
            .putBoolean("follow_theme_brightness", settings.followThemeBrightness)
            .putFloat("brightness", settings.brightness)
            .putString("progress_thumb", progress.thumb.storageKey)
            .putBoolean("show_thumb", progress.showThumb)
            .putInt("thumb_width", progress.customThumb.widthDp)
            .putInt("thumb_height", progress.customThumb.heightDp)
            .putInt("thumb_corner", progress.customThumb.cornerPercent)
            .putString("progress_track", progress.track.storageKey)
            .putInt("track_thickness", progress.thicknessDp)
            .putFloat("wave_strength", progress.waveStrength)
            .putInt("wavelength", progress.wavelengthDp)
            .putBoolean("centered_lyrics", settings.lyrics.centered)
            .putInt("lyrics_font_size", settings.lyrics.fontSizeSp)
            .putInt("lyrics_spacing", settings.lyrics.spacingPercent)
            .apply()
    }
}
