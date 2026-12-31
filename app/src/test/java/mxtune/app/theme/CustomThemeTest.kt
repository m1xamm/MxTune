package mxtune.app.theme

import androidx.compose.ui.graphics.toArgb
import com.materialkolor.hct.Hct
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomThemeTest {
    @Test
    fun seedsDrivePalette() {
        val theme =
            CustomTheme(
                id = "t",
                name = "Test",
                dark = true,
                primaryHue = 120f,
                primaryChroma = 70f,
                secondaryHue = 240f,
                secondaryChroma = 50f,
                tertiaryHue = 30f,
                tertiaryChroma = 60f,
            )
        val scheme = buildCustomThemeScheme(theme)
        val primaryHue = Hct.fromInt(scheme.primary).hue
        val primaryDiff = kotlin.math.abs(primaryHue - 120.0)
        assertTrue(primaryDiff < 25.0 || primaryDiff > 335.0)
        val tertiaryHue = Hct.fromInt(scheme.tertiary).hue
        val tertiaryDiff = kotlin.math.abs(tertiaryHue - 30.0)
        assertTrue(tertiaryDiff < 25.0 || tertiaryDiff > 335.0)
    }

    @Test
    fun surfaceToneChangesSurfaceLightness() {
        val base = CustomTheme(id = "t", name = "Test", dark = false, surfaceTone = 0f)
        val light = CustomTheme(id = "t", name = "Test", dark = false, surfaceTone = 1f)
        val darker = Hct.fromInt(buildCustomThemeColorScheme(base).background.toArgb()).tone
        val lighter = Hct.fromInt(buildCustomThemeColorScheme(light).background.toArgb()).tone
        assertTrue(darker < lighter - 2.0)
    }

    @Test
    fun normalizeClampsAndSortsGradient() {
        val stops =
            listOf(
                GradientStop(0.8f, 0xFF000000.toInt()),
                GradientStop(-1f, 0xFFFFFFFF.toInt()),
                GradientStop(2f, 0xFFFF0000.toInt()),
            )
        val normalized =
            normalizeCustomTheme(
                CustomTheme(
                    id = "t",
                    name = "  ",
                    dark = false,
                    gradient = CustomGradient(stops = stops, angle = 400f, strength = 2f),
                ),
            )
        assertEquals(listOf(0f, 0.8f, 1f), normalized.gradient.stops.map { it.position })
        assertTrue(normalized.gradient.angle in 0f..360f)
        assertEquals(1f, normalized.gradient.strength)
        assertTrue(normalized.name.isNotBlank())
    }

    @Test
    fun customHueRotationRespectsRange() {
        val continuous =
            ThemeColorEffect.HueRotation(
                phase = androidx.compose.runtime.mutableStateOf(0.5f),
                continuous = true,
            )
        assertEquals(180f, hueEffectDegrees(continuous, 0.5f))

        val limited =
            ThemeColorEffect.HueRotation(
                phase = androidx.compose.runtime.mutableStateOf(0.5f),
                sweepDegrees = 90f,
                continuous = false,
            )
        assertEquals(0f, hueEffectDegrees(limited, 0f))
        assertEquals(90f, hueEffectDegrees(limited, 0.5f))
        assertEquals(0f, hueEffectDegrees(limited, 1f))
    }

    @Test
    fun saturationPulseStartsAtBaseAndPulses() {
        val pulse =
            ThemeColorEffect.SaturationPulse(
                phase = androidx.compose.runtime.mutableStateOf(0f),
                range = 1f,
            )
        assertEquals(1f, saturationEffectFactor(pulse, 0f))
        assertTrue(saturationEffectFactor(pulse, 0.5f) > 1.2f)
        assertEquals(1f, saturationEffectFactor(pulse, 1f))
    }
}
