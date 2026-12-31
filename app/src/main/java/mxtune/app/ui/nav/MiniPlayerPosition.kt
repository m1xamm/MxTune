package mxtune.app.ui.nav

import android.content.Context
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.unit.dp
import mxtune.app.R

internal enum class MiniPlayerPosition(val labelRes: Int, val bias: Float) {
    Left(R.string.navbar_track_left, -1f),
    Right(R.string.navbar_track_right, 1f),
    Above(R.string.navbar_track_above, 0f),
}

internal enum class MiniPlayerStyle(val labelRes: Int) {
    Separate(R.string.navbar_style_separate),
    Unified(R.string.navbar_style_unified),
    Cluster(R.string.navbar_style_cluster),
}

internal data class ActiveTrackSettings(
    val position: MiniPlayerPosition = MiniPlayerPosition.Right,
    val style: MiniPlayerStyle = MiniPlayerStyle.Separate,
)

internal val LocalMiniPlayerBottomSpace = compositionLocalOf { 0.dp }

internal class NavbarPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("navbar", Context.MODE_PRIVATE)

    fun loadLayout(): NavbarLayoutSettings {
        if (!prefs.getBoolean("compact_capsule_defaults", false)) {
            val edited = prefs.edit().putBoolean("compact_capsule_defaults", true)
            val defaults = NavbarStyle.Capsule.defaults
            if (prefs.getInt("layout_Capsule_height", -1) == 68) edited.putInt("layout_Capsule_height", defaults.heightDp)
            if (prefs.getInt("layout_Capsule_width", -1) == 92) edited.putInt("layout_Capsule_width", defaults.width)
            edited.apply()
        }
        val name = prefs.getString("navbar_style", null)
        val style = NavbarStyle.entries.firstOrNull { it.name == name } ?: NavbarStyle.Modern
        val profiles = NavbarStyle.entries.associateWith { variant ->
            val prefix = "layout_${variant.name}_"
            val defaults = variant.defaults
            val motion = prefs.getString(prefix + "motion", null)
            val spacing = prefs.getInt(prefix + "spacing", defaults.spacingDp).coerceIn(variant.spacingRange)
            NavbarStyleOptions(
                heightDp = prefs.getInt(prefix + "height", defaults.heightDp).coerceIn(variant.heightRange),
                width = prefs.getInt(prefix + "width", defaults.width).coerceIn(variant.widthRange),
                spacingDp = spacing,
                bottomDp = prefs.getInt(prefix + "bottom", defaults.bottomDp).coerceIn(variant.bottomRange),
                motion = NavbarSelectionMotion.entries.firstOrNull { it.name == motion } ?: defaults.motion,
                indicatorVerticalInsetDp = if (variant == NavbarStyle.Capsule) {
                    prefs.getInt(prefix + "indicator_vertical_inset", spacing).coerceIn(CapsuleIndicatorVerticalInsetRange)
                } else defaults.indicatorVerticalInsetDp,
                indicatorRounding = if (variant == NavbarStyle.Capsule) {
                    prefs.getInt(prefix + "indicator_rounding", defaults.indicatorRounding).coerceIn(CapsuleIndicatorRoundingRange)
                } else defaults.indicatorRounding,
            )
        }.filter { (variant, dimensions) -> dimensions != variant.defaults }
        return NavbarLayoutSettings(style, profiles)
    }

    fun saveLayout(settings: NavbarLayoutSettings) {
        val edited = prefs.edit().putString("navbar_style", settings.style.name)
        val prefix = "layout_${settings.style.name}_"
        val current = settings.options
        edited.putInt(prefix + "height", current.heightDp)
            .putInt(prefix + "width", current.width)
            .putInt(prefix + "spacing", current.spacingDp)
            .putInt(prefix + "bottom", current.bottomDp)
            .putString(prefix + "motion", current.motion.name)
        if (settings.style == NavbarStyle.Capsule) {
            edited.putInt(prefix + "indicator_vertical_inset", current.indicatorVerticalInsetDp)
                .putInt(prefix + "indicator_rounding", current.indicatorRounding)
        }
        edited.apply()
    }

    fun loadActiveTrack(): ActiveTrackSettings {
        val defaults = ActiveTrackSettings()
        val position = prefs.getString("active_track_position", null)
        val style = prefs.getString("active_track_style", null)
        return ActiveTrackSettings(
            position = MiniPlayerPosition.entries.firstOrNull { it.name == position } ?: defaults.position,
            style = MiniPlayerStyle.entries.firstOrNull { it.name == style } ?: defaults.style,
        )
    }

    fun saveActiveTrack(settings: ActiveTrackSettings) {
        prefs.edit()
            .putString("active_track_position", settings.position.name)
            .putString("active_track_style", settings.style.name)
            .apply()
    }

    fun loadAppearance(): NavbarAppearance {
        val defaults = NavbarAppearance()
        return NavbarAppearance(
            transparency = prefs.getInt("glass_transparency", -1).takeIf { it in 0..100 },
            blurDp = prefs.getInt("glass_blur_dp", defaults.blurDp).coerceIn(0, MaxNavbarBlurDp),
            brightness = prefs.getInt("glass_brightness", defaults.brightness).coerceIn(0, 100),
            shadow = prefs.getBoolean("glass_shadow", defaults.shadow),
            outline = prefs.getBoolean("glass_outline", defaults.outline),
        )
    }

    fun saveAppearance(appearance: NavbarAppearance) {
        prefs.edit()
            .putInt("glass_transparency", appearance.transparency ?: -1)
            .putInt("glass_blur_dp", appearance.blurDp)
            .putInt("glass_brightness", appearance.brightness)
            .putBoolean("glass_shadow", appearance.shadow)
            .putBoolean("glass_outline", appearance.outline)
            .apply()
    }
}
