package mxtune.app.backup

import android.content.Context
import java.io.DataInputStream
import java.io.DataOutputStream
import mxtune.app.history.HistoryOptions
import mxtune.app.history.HistoryPeriod
import mxtune.app.history.ListenThreshold
import mxtune.app.history.ListeningHistory
import mxtune.app.player.PlaybackPreferences
import mxtune.app.player.SoundPreferences
import mxtune.app.theme.BlurTarget
import mxtune.app.theme.Effects
import mxtune.app.ui.nav.NavbarPrefs
import mxtune.app.ui.nav.NavbarStyle

private enum class Field { Flag, Number, Decimal, Text }

private fun fields(flags: String = "", numbers: String = "", decimals: String = "", text: String = "") =
    buildMap {
        fun add(keys: String, type: Field) {
            for (key in keys.split(' ')) if (key.isNotEmpty()) put(key, type)
        }
        add(flags, Field.Flag)
        add(numbers, Field.Number)
        add(decimals, Field.Decimal)
        add(text, Field.Text)
    }

private val sections = mapOf(
    "theme" to fields(
        flags = "amoled dynamic",
        numbers = "font_size font_weight font_letter_spacing font_line_height",
        decimals = "accent_hue accent_brightness rainbow_speed aurora_speed",
        text = "mode color_theme custom_themes selected_custom_theme font_preset",
    ),
    "player_appearance" to fields(
        flags = "cover_color follow_theme_brightness show_thumb centered_lyrics",
        numbers = "thumb_width thumb_height thumb_corner track_thickness wavelength lyrics_font_size lyrics_spacing",
        decimals = "player_hue brightness wave_strength",
        text = "color_source progress_thumb progress_track",
    ),
    "navbar" to fields(
        flags = "compact_capsule_defaults glass_shadow glass_outline",
        numbers = "glass_transparency glass_blur_dp glass_brightness layout_Capsule_indicator_vertical_inset layout_Capsule_indicator_rounding",
        text = "navbar_style active_track_position active_track_style",
    ) + buildMap {
        for (style in NavbarStyle.entries) {
            val prefix = "layout_${style.name}_"
            for (key in listOf("height", "width", "spacing", "bottom")) put(prefix + key, Field.Number)
            put(prefix + "motion", Field.Text)
        }
    },
    "effects" to fields(
        flags = "animate blur detail motion_blur parallax press",
        numbers = "speed motion_blur_strength parallax_strength press_strength",
        decimals = "x1 y1 x2 y2",
        text = "preset",
    ) + BlurTarget.entries.associate { it.name to Field.Number },
    "playback_settings" to fields(
        flags = "crossfade smooth_pause remember_position resume_headphones pause_disconnect pause_on_duck save_queue continue_library avoid_recent",
        numbers = "seconds",
    ),
    "sound" to fields(flags = "enabled fine", text = "selected curve presets"),
    "history_options" to fields(flags = "enabled private", text = "retention threshold"),
    "library_filters" to fields(flags = "all_audio automatic", numbers = "minimum"),
    "playlists" to fields(numbers = "playlist_sort"),
)

internal fun captureSettings(context: Context) = sections.mapValues { (section, keys) ->
    val values = context.getSharedPreferences(section, Context.MODE_PRIVATE).all
    buildMap { for (key in keys.keys) values[key]?.let { put(key, it) } }
}

private const val MaxTextBytes = 2 * 1024 * 1024

internal fun DataOutputStream.writeSettings(settings: Map<String, Map<String, Any>>) {
    writeInt(settings.size)
    for ((section, values) in settings) {
        val keys = sections.getValue(section)
        writeUTF(section)
        writeInt(values.size)
        for ((key, value) in values) {
            writeUTF(key)
            when (keys.getValue(key)) {
                Field.Flag -> writeBoolean(value as Boolean)
                Field.Number -> writeInt(value as Int)
                Field.Decimal -> writeFloat(value as Float)
                Field.Text -> {
                    val bytes = (value as String).toByteArray()
                    require(bytes.size <= MaxTextBytes)
                    writeInt(bytes.size)
                    write(bytes)
                }
            }
        }
    }
}

internal fun DataInputStream.readSettings(): Map<String, Map<String, Any>> = buildMap {
    repeat(readInt().also { require(it in 0..sections.size) }) {
        val section = readUTF()
        val keys = sections.getValue(section)
        require(section !in this)
        put(section, buildMap {
            repeat(readInt().also { require(it in 0..keys.size) }) {
                val key = readUTF()
                require(key !in this)
                val value = when (keys.getValue(key)) {
                    Field.Flag -> readBoolean()
                    Field.Number -> readInt()
                    Field.Decimal -> readFloat().also { require(it.isFinite() && it in -360f..360f) }
                    Field.Text -> {
                        val length = readInt()
                        require(length in 0..minOf(MaxTextBytes, available()))
                        val text = ByteArray(length).also { readFully(it) }.decodeToString(throwOnInvalidSequence = true)
                        require(text.none { it < ' ' && it !in "\t\n\r" })
                        text
                    }
                }
                put(key, value)
            }
        })
    }
}

internal fun restoreSettings(context: Context, settings: Map<String, Map<String, Any>>) {
    for ((section, values) in settings) {
        if (section == "history_options") {
            ListeningHistory.get(context).update(
                HistoryOptions(
                    enabled = values["enabled"] as? Boolean ?: true,
                    privateMode = values["private"] as? Boolean ?: false,
                    retention = HistoryPeriod.entries.find { it.name == values["retention"] } ?: HistoryPeriod.All,
                    threshold = ListenThreshold.entries.find { it.name == values["threshold"] } ?: ListenThreshold.ThirtySeconds,
                ),
            )
            continue
        }
        val editor = context.getSharedPreferences(section, Context.MODE_PRIVATE).edit()
        for (key in sections.getValue(section).keys) {
            when (val value = values[key]) {
                null -> editor.remove(key)
                is Boolean -> editor.putBoolean(key, value)
                is Int -> editor.putInt(key, value)
                is Float -> editor.putFloat(key, value)
                is String -> editor.putString(key, value)
            }
        }
        editor.apply()
    }
    Effects.load(context, NavbarPrefs(context).loadAppearance().blurDp)
    PlaybackPreferences.get(context).reload()
    SoundPreferences.get(context).reload()
}
