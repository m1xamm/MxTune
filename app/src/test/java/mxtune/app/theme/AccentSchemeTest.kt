package mxtune.app.theme

import com.materialkolor.hct.Hct
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AccentSchemeTest {
    @Test
    fun brightnessControlsAccentChroma() {
        val muted = buildAccentScheme(ThemeSettings(accentBrightness = 0f, dynamicColor = false), dark = true)
        val bright = buildAccentScheme(ThemeSettings(accentBrightness = 1f, dynamicColor = false), dark = true)
        assertTrue(Hct.fromInt(bright.primary).chroma > Hct.fromInt(muted.primary).chroma + 20.0)
        assertTrue(
            Hct.fromInt(bright.surfaceContainerHigh).chroma >
                Hct.fromInt(muted.surfaceContainerHigh).chroma + 2.0,
        )
    }

    @Test
    fun coverHueDrivesPrimaryHue() {
        val scheme = buildHueScheme(hue = 60f, brightness = 0.66f, dark = true)
        val primaryHue = Hct.fromInt(scheme.primary).hue
        val diff = kotlin.math.abs(primaryHue - 60f)
        assertTrue(diff < 20f || diff > 340f)
    }

    @Test
    fun darkAndLightKeepTextContrast() {
        val dark = buildAccentScheme(ThemeSettings(dynamicColor = false), dark = true)
        val light = buildAccentScheme(ThemeSettings(dynamicColor = false), dark = false)
        assertTrue(Hct.fromInt(dark.primary).tone > Hct.fromInt(dark.surface).tone + 35.0)
        assertTrue(Hct.fromInt(light.primary).tone < Hct.fromInt(light.surface).tone - 30.0)
    }

    @Test
    fun monochromeRemovesChroma() {
        val scheme = buildThemeScheme(ColorTheme.Monochrome, hue = 200f, brightness = 1f, dark = true)
        assertTrue(Integer.toHexString(scheme.primary), scheme.primary.isGray())
        assertTrue(Integer.toHexString(scheme.tertiary), scheme.tertiary.isGray())
        assertTrue(Integer.toHexString(scheme.surfaceContainerHigh), scheme.surfaceContainerHigh.isGray())
    }

    private fun Int.isGray(): Boolean {
        val red = (this shr 16) and 0xFF
        val green = (this shr 8) and 0xFF
        val blue = this and 0xFF
        return red == green && green == blue
    }

    @Test
    fun animatedHueDrivesPaletteHue() {
        val rainbow =
            buildThemeScheme(
                theme = ColorTheme.Rainbow,
                hue = 0f,
                brightness = 0.66f,
                dark = true,
                animatedHue = 120f,
            )
        val diff = kotlin.math.abs(Hct.fromInt(rainbow.primary).hue - 120f)
        assertTrue(diff < 20f || diff > 340f)
    }

    @Test
    fun synthwaveKeepsDuotoneHue() {
        val synthwave =
            buildThemeScheme(ColorTheme.Synthwave, hue = 40f, brightness = 0.8f, dark = true)
        val primaryHue = Hct.fromInt(synthwave.primary).hue
        val primaryDiff = kotlin.math.abs(primaryHue - 330f)
        assertTrue(primaryDiff < 25f || primaryDiff > 335f)
        val tertiaryHue = Hct.fromInt(synthwave.tertiary).hue
        val tertiaryDiff = kotlin.math.abs(tertiaryHue - 190f)
        assertTrue(tertiaryDiff < 25f || tertiaryDiff > 335f)
    }

    @Test
    fun speedScalesAnimationDuration() {
        assertEquals(10_000, themeAnimationDurationMs(ColorTheme.Rainbow, 1f))
        assertEquals(5_000, themeAnimationDurationMs(ColorTheme.Rainbow, 2f))
        assertEquals(16_000, themeAnimationDurationMs(ColorTheme.Aurora, 1f))
        assertEquals(0, themeAnimationDurationMs(ColorTheme.Monochrome, 1f))
    }
}
