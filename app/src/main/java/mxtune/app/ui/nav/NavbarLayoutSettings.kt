package mxtune.app.ui.nav

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import mxtune.app.R

internal enum class NavbarSelectionMotion(val labelRes: Int) {
    Appear(R.string.navbar_motion_appear),
    Flow(R.string.navbar_motion_flow),
}

internal val CapsuleIndicatorVerticalInsetRange = 2..14
internal val CapsuleIndicatorRoundingRange = 0..100

internal data class NavbarStyleOptions(
    val heightDp: Int,
    val width: Int,
    val spacingDp: Int,
    val bottomDp: Int,
    val motion: NavbarSelectionMotion = NavbarSelectionMotion.Appear,
    val indicatorVerticalInsetDp: Int = 4,
    val indicatorRounding: Int = 100,
)

internal enum class NavbarStyle(
    val labelRes: Int,
    val defaults: NavbarStyleOptions,
    val widthLabelRes: Int,
    val spacingLabelRes: Int,
    val widthRange: IntRange,
    val spacingRange: IntRange,
) {
    Modern(
        R.string.navbar_layout_modern,
        NavbarStyleOptions(heightDp = 56, width = 0, spacingDp = 4, bottomDp = 8),
        R.string.navbar_extra_width,
        R.string.navbar_tab_spacing,
        0..48,
        2..16,
    ),
    Docked(
        R.string.navbar_layout_docked,
        NavbarStyleOptions(heightDp = 64, width = 100, spacingDp = 4, bottomDp = 0),
        R.string.navbar_row_width,
        R.string.navbar_label_spacing,
        70..100,
        2..10,
    ),
    Floating(
        R.string.navbar_layout_floating,
        NavbarStyleOptions(heightDp = 64, width = 94, spacingDp = 4, bottomDp = 8),
        R.string.navbar_width,
        R.string.navbar_label_spacing,
        65..100,
        2..10,
    ),
    Capsule(
        R.string.navbar_layout_capsule,
        NavbarStyleOptions(heightDp = 60, width = 82, spacingDp = 4, bottomDp = 10, motion = NavbarSelectionMotion.Flow),
        R.string.navbar_width,
        R.string.navbar_indicator_horizontal_inset,
        65..100,
        2..16,
    );

    val heightRange: IntRange get() = defaults.heightDp..(if (this == Capsule) 92 else defaults.heightDp + 24)
    val bottomRange: IntRange get() = if (this == Docked) 0..0 else 0..28
}

internal data class NavbarLayoutSettings(
    val style: NavbarStyle = NavbarStyle.Modern,
    val profiles: Map<NavbarStyle, NavbarStyleOptions> = emptyMap(),
) {
    val options: NavbarStyleOptions get() = profiles[style] ?: style.defaults
    val topPadding: Dp get() = if (style == NavbarStyle.Docked) 0.dp else NavVerticalPadding
    val bottomPadding: Dp get() = options.bottomDp.dp

    fun withOptions(value: NavbarStyleOptions): NavbarLayoutSettings =
        copy(profiles = if (value == style.defaults) profiles - style else profiles + (style to value))

    fun floatingWidth(availableWidth: Dp): Dp =
        (availableWidth - 32.dp).coerceIn(0.dp, 448.dp) * (options.width / 100f)

    fun effectivePosition(
        requested: MiniPlayerPosition,
        miniStyle: MiniPlayerStyle,
        availableWidth: Dp,
    ): MiniPlayerPosition {
        if (style == NavbarStyle.Docked) return MiniPlayerPosition.Above
        if (style == NavbarStyle.Modern || requested == MiniPlayerPosition.Above) return requested
        val seam = if (miniStyle == MiniPlayerStyle.Unified) 0.dp else 2.dp
        val neededWidth = floatingWidth(availableWidth) + MiniWidth + seam + 32.dp
        return if (neededWidth <= availableWidth) requested else MiniPlayerPosition.Above
    }
}
