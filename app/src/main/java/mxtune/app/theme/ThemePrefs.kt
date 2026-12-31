package mxtune.app.theme

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

class ThemePrefs(private val context: Context) {
    private val prefs = context.getSharedPreferences("theme", Context.MODE_PRIVATE)

    fun load(): ThemeSettings {
        val defaults = ThemeSettings()
        val mode =
            ThemeMode.entries.firstOrNull { it.storageKey == prefs.getString(KEY_MODE, null) }
                ?: defaults.mode
        val colorTheme =
            ColorTheme.entries.firstOrNull {
                it.storageKey == prefs.getString(KEY_COLOR_THEME, null)
            } ?: defaults.colorTheme
        val customThemes = parseCustomThemes(prefs.getString(KEY_CUSTOM_THEMES, null))
        val selectedCustomThemeId =
            prefs
                .getString(KEY_SELECTED_CUSTOM_THEME, null)
                ?.takeIf { id -> customThemes.any { it.id == id } }
        return ThemeSettings(
            mode = mode,
            accentHue = prefs.getFloat(KEY_HUE, defaults.accentHue),
            accentBrightness = prefs.getFloat(KEY_BRIGHTNESS, defaults.accentBrightness),
            amoled = prefs.getBoolean(KEY_AMOLED, defaults.amoled),
            dynamicColor = prefs.getBoolean(KEY_DYNAMIC, defaults.dynamicColor),
            colorTheme = colorTheme,
            rainbowSpeed = prefs.getFloat(KEY_RAINBOW_SPEED, defaults.rainbowSpeed),
            auroraSpeed = prefs.getFloat(KEY_AURORA_SPEED, defaults.auroraSpeed),
            customThemes = customThemes,
            selectedCustomThemeId = selectedCustomThemeId,
            font = loadFontSettings(),
        )
    }

    fun save(settings: ThemeSettings) {
        val editor =
            prefs
                .edit()
                .putString(KEY_MODE, settings.mode.storageKey)
                .putFloat(KEY_HUE, settings.accentHue)
                .putFloat(KEY_BRIGHTNESS, settings.accentBrightness)
                .putBoolean(KEY_AMOLED, settings.amoled)
                .putBoolean(KEY_DYNAMIC, settings.dynamicColor)
                .putString(KEY_COLOR_THEME, settings.colorTheme.storageKey)
                .putFloat(KEY_RAINBOW_SPEED, settings.rainbowSpeed)
                .putFloat(KEY_AURORA_SPEED, settings.auroraSpeed)
                .putString(KEY_CUSTOM_THEMES, customThemesToJson(settings.customThemes))
                .putString(KEY_FONT_PRESET, settings.font.preset.storageKey)
                .putInt(KEY_FONT_SIZE, settings.font.sizePercent)
                .putInt(KEY_FONT_WEIGHT, settings.font.weightOffset)
                .putInt(KEY_FONT_LETTER_SPACING, settings.font.letterSpacingPercent)
                .putInt(KEY_FONT_LINE_HEIGHT, settings.font.lineHeightPercent)
                .putString(KEY_FONT_FILE_ID, settings.font.imported?.id)
                .putString(KEY_FONT_FILE_NAME, settings.font.imported?.name)
        val selectedId = settings.selectedCustomThemeId
        if (selectedId == null) {
            editor.remove(KEY_SELECTED_CUSTOM_THEME)
        } else {
            editor.putString(KEY_SELECTED_CUSTOM_THEME, selectedId)
        }
        editor.apply()
    }

    private fun loadFontSettings(): FontSettings {
        val defaults = FontSettings()
        val id = prefs.getString(KEY_FONT_FILE_ID, null)
        val name = prefs.getString(KEY_FONT_FILE_NAME, null)
        val imported = if (id != null && name != null) {
            ImportedFont(id, name).takeIf { ImportedFontStore(context).file(it).isFile }
        } else {
            null
        }
        val preset = FontPreset.entries.firstOrNull { it.storageKey == prefs.getString(KEY_FONT_PRESET, null) }
        return FontSettings(
            preset = preset?.takeUnless { it == FontPreset.Imported && imported == null } ?: defaults.preset,
            sizePercent = prefs.getInt(KEY_FONT_SIZE, defaults.sizePercent).coerceIn(FontSettings.SizeRange),
            weightOffset = prefs.getInt(KEY_FONT_WEIGHT, defaults.weightOffset).coerceIn(FontSettings.WeightRange),
            letterSpacingPercent = prefs.getInt(KEY_FONT_LETTER_SPACING, defaults.letterSpacingPercent)
                .coerceIn(FontSettings.LetterSpacingRange),
            lineHeightPercent = prefs.getInt(KEY_FONT_LINE_HEIGHT, defaults.lineHeightPercent)
                .coerceIn(FontSettings.LineHeightRange),
            imported = imported,
        )
    }

    private fun customThemesToJson(themes: List<CustomTheme>): String =
        JSONArray().apply { themes.forEach { put(customThemeToJson(it)) } }.toString()

    private fun customThemeToJson(theme: CustomTheme): JSONObject =
        JSONObject().apply {
            put("id", theme.id)
            put("name", theme.name)
            put("dark", theme.dark)
            put("primaryHue", theme.primaryHue.toDouble())
            put("primaryChroma", theme.primaryChroma.toDouble())
            put("secondaryHue", theme.secondaryHue.toDouble())
            put("secondaryChroma", theme.secondaryChroma.toDouble())
            put("tertiaryHue", theme.tertiaryHue.toDouble())
            put("tertiaryChroma", theme.tertiaryChroma.toDouble())
            put("neutralHue", theme.neutralHue.toDouble())
            put("neutralChroma", theme.neutralChroma.toDouble())
            put("surfaceTone", theme.surfaceTone.toDouble())
            put("contrast", theme.contrast.toDouble())
            put(
                "gradient",
                JSONObject().apply {
                    put(
                        "areas",
                        JSONArray().apply {
                            theme.gradient.areas.forEach { put(it.storageKey) }
                        },
                    )
                    put(
                        "stops",
                        JSONArray().apply {
                            theme.gradient.stops.forEach { stop ->
                                put(
                                    JSONObject().apply {
                                        put("position", stop.position.toDouble())
                                        put("color", stop.colorArgb)
                                    },
                                )
                            }
                        },
                    )
                    put("angle", theme.gradient.angle.toDouble())
                    put("strength", theme.gradient.strength.toDouble())
                },
            )
            put(
                "animation",
                JSONObject().apply {
                    put("enabled", theme.animation.enabled)
                    put("type", theme.animation.type.storageKey)
                    put("speed", theme.animation.speed.toDouble())
                    put("range", theme.animation.range.toDouble())
                },
            )
        }

    private fun parseCustomThemes(raw: String?): List<CustomTheme> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
                val array = JSONArray(raw)
                (0 until array.length()).mapNotNull { index ->
                    array.optJSONObject(index)?.let { parseCustomTheme(it) }
                }
            }
            .getOrDefault(emptyList())
    }

    private fun parseCustomTheme(json: JSONObject): CustomTheme? {
        val id = json.optString("id").takeIf { it.isNotBlank() } ?: return null
        val defaults = CustomTheme(id = id, name = "", dark = json.optBoolean("dark", false))
        val gradientJson = json.optJSONObject("gradient")
        val animationJson = json.optJSONObject("animation")
        val areas =
            gradientJson
                ?.optJSONArray("areas")
                ?.let { array ->
                    (0 until array.length()).mapNotNull { index ->
                        val key = array.optString(index)
                        GradientArea.entries.firstOrNull { it.storageKey == key }
                    }.toSet()
                } ?: emptySet()
        val stops =
            gradientJson
                ?.optJSONArray("stops")
                ?.let { array ->
                    (0 until array.length()).mapNotNull { index ->
                        array.optJSONObject(index)?.let { stopJson ->
                            GradientStop(
                                position = stopJson.optDouble("position", 0.0).toFloat(),
                                colorArgb = stopJson.optInt("color", 0xFF6750A4.toInt()),
                            )
                        }
                    }
                }
                ?.takeIf { it.size >= MinGradientStops } ?: defaultGradientStops()
        val animationType =
            CustomAnimationType.entries.firstOrNull {
                it.storageKey == animationJson?.optString("type")
            } ?: defaults.animation.type
        val theme =
            defaults.copy(
                name = json.optString("name", defaults.name),
                primaryHue = json.optDouble("primaryHue", defaults.primaryHue.toDouble()).toFloat(),
                primaryChroma =
                    json.optDouble("primaryChroma", defaults.primaryChroma.toDouble()).toFloat(),
                secondaryHue = json.optDouble("secondaryHue", defaults.secondaryHue.toDouble()).toFloat(),
                secondaryChroma =
                    json.optDouble("secondaryChroma", defaults.secondaryChroma.toDouble()).toFloat(),
                tertiaryHue = json.optDouble("tertiaryHue", defaults.tertiaryHue.toDouble()).toFloat(),
                tertiaryChroma =
                    json.optDouble("tertiaryChroma", defaults.tertiaryChroma.toDouble()).toFloat(),
                neutralHue = json.optDouble("neutralHue", defaults.neutralHue.toDouble()).toFloat(),
                neutralChroma =
                    json.optDouble("neutralChroma", defaults.neutralChroma.toDouble()).toFloat(),
                surfaceTone =
                    json.optDouble("surfaceTone", defaults.surfaceTone.toDouble()).toFloat(),
                contrast = json.optDouble("contrast", defaults.contrast.toDouble()).toFloat(),
                gradient =
                    CustomGradient(
                        areas = areas,
                        stops = stops,
                        angle =
                            gradientJson
                                ?.optDouble("angle", defaults.gradient.angle.toDouble())
                                ?.toFloat() ?: defaults.gradient.angle,
                        strength =
                            gradientJson
                                ?.optDouble("strength", defaults.gradient.strength.toDouble())
                                ?.toFloat() ?: defaults.gradient.strength,
                    ),
                animation =
                    CustomAnimation(
                        enabled = animationJson?.optBoolean("enabled", false) ?: false,
                        type = animationType,
                        speed =
                            animationJson
                                ?.optDouble("speed", defaults.animation.speed.toDouble())
                                ?.toFloat() ?: defaults.animation.speed,
                        range =
                            animationJson
                                ?.optDouble("range", defaults.animation.range.toDouble())
                                ?.toFloat() ?: defaults.animation.range,
                    ),
            )
        return normalizeCustomTheme(theme)
    }

    private companion object {
        const val KEY_MODE = "mode"
        const val KEY_HUE = "accent_hue"
        const val KEY_BRIGHTNESS = "accent_brightness"
        const val KEY_AMOLED = "amoled"
        const val KEY_DYNAMIC = "dynamic"
        const val KEY_COLOR_THEME = "color_theme"
        const val KEY_RAINBOW_SPEED = "rainbow_speed"
        const val KEY_AURORA_SPEED = "aurora_speed"
        const val KEY_CUSTOM_THEMES = "custom_themes"
        const val KEY_SELECTED_CUSTOM_THEME = "selected_custom_theme"
        const val KEY_FONT_PRESET = "font_preset"
        const val KEY_FONT_SIZE = "font_size"
        const val KEY_FONT_WEIGHT = "font_weight"
        const val KEY_FONT_LETTER_SPACING = "font_letter_spacing"
        const val KEY_FONT_LINE_HEIGHT = "font_line_height"
        const val KEY_FONT_FILE_ID = "font_file_id"
        const val KEY_FONT_FILE_NAME = "font_file_name"
    }
}
