package mxtune.app.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.ColorMatrix as AndroidColorMatrix
import android.graphics.ColorMatrixColorFilter as AndroidColorMatrixColorFilter
import android.graphics.RenderEffect as AndroidRenderEffect
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.materialkolor.dynamiccolor.ColorSpec
import com.materialkolor.hct.Hct
import com.materialkolor.palettes.TonalPalette
import com.materialkolor.scheme.DynamicScheme
import com.materialkolor.scheme.Variant
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private val LightColors =
    lightColorScheme(
        primary = Color(0xFF5D5D68),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFE2E1E8),
        onPrimaryContainer = Color(0xFF1A1B20),
        secondaryContainer = Color(0xFFE4E2E6),
        onSecondaryContainer = Color(0xFF1B1B1F),
        background = Color(0xFFDBD9DE),
        onBackground = Color(0xFF1A1B20),
        surface = Color(0xFFFAF9FC),
        onSurface = Color(0xFF1A1B20),
        surfaceVariant = Color(0xFFE3E1E6),
        onSurfaceVariant = Color(0xFF46464F),
        outline = Color(0xFF777680),
        outlineVariant = Color(0xFFC7C5D0),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFF7F5FB),
        surfaceContainer = Color(0xFFEAE8EF),
        surfaceContainerHigh = Color(0xFFF3F1F7),
        surfaceContainerHighest = Color(0xFFFFFFFF),
    )

private val DarkColors =
    darkColorScheme(
        primary = Color(0xFFC6C5D0),
        onPrimary = Color(0xFF2F3036),
        primaryContainer = Color(0xFF46464F),
        onPrimaryContainer = Color(0xFFE2E1E8),
        secondaryContainer = Color(0xFF46464A),
        onSecondaryContainer = Color(0xFFE4E2E6),
        background = Color(0xFF1B1B1F),
        onBackground = Color(0xFFE4E2E6),
        surface = Color(0xFF1B1B1F),
        onSurface = Color(0xFFE4E2E6),
        surfaceVariant = Color(0xFF46464F),
        onSurfaceVariant = Color(0xFFC7C5D0),
        outline = Color(0xFF91909A),
        outlineVariant = Color(0xFF46464F),
        surfaceContainerLowest = Color(0xFF0E0E11),
        surfaceContainerLow = Color(0xFF1B1B1F),
        surfaceContainer = Color(0xFF1F1F23),
        surfaceContainerHigh = Color(0xFF2A2A2F),
        surfaceContainerHighest = Color(0xFF35353A),
    )

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MxTuneTheme(
    settings: ThemeSettings = ThemeSettings(),
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val usesSystemColors =
        settings.dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val storedCustomTheme =
        settings.customThemes.firstOrNull { it.id == settings.selectedCustomThemeId }
    val customTheme = if (!usesSystemColors) storedCustomTheme else null
    val darkTheme =
        if (customTheme != null) {
            customTheme.dark
        } else {
            when (settings.mode) {
                ThemeMode.System -> isSystemInDarkTheme()
                ThemeMode.Light -> false
                ThemeMode.Dark -> true
            }
        }
    val presetAnimatedTheme =
        if (customTheme == null && !usesSystemColors) {
            settings.colorTheme.takeIf {
                it == ColorTheme.Rainbow || it == ColorTheme.Aurora
            }
        } else {
            null
        }
    val customAnimation =
        if (customTheme != null) customTheme.animation.takeIf { it.enabled } else null
    val hasGradient =
        customTheme != null &&
            customTheme.gradient.areas.isNotEmpty() &&
            customTheme.gradient.stops.size >= MinGradientStops
    val animationNeeded =
        presetAnimatedTheme != null ||
            (customAnimation != null &&
                (customAnimation.type != CustomAnimationType.GradientShift || hasGradient))
    val animationDuration =
        when {
            presetAnimatedTheme != null -> {
                val speed =
                    if (presetAnimatedTheme == ColorTheme.Rainbow) {
                        settings.rainbowSpeed
                    } else {
                        settings.auroraSpeed
                    }
                themeAnimationDurationMs(presetAnimatedTheme, speed)
            }
            customAnimation != null -> customAnimationDurationMs(customAnimation.speed)
            else -> null
        }
    val phase =
        if (animationNeeded && animationDuration != null) {
            themeAnimationPhase(animationDuration)
        } else {
            null
        }
    val effectSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val schemeHue =
        if (presetAnimatedTheme != null && phase != null) {
            if (effectSupported) {
                animatedBaseHue(presetAnimatedTheme)
            } else {
                val derivedHue =
                    remember(presetAnimatedTheme, phase) {
                        derivedStateOf {
                            val raw =
                                animatedBaseHue(presetAnimatedTheme) +
                                    animatedThemeRotationDegrees(presetAnimatedTheme, phase.value)
                            (raw * 4f).roundToInt() / 4f % 360f
                        }
                    }
                derivedHue.value
            }
        } else {
            0f
        }
    val colorEffect =
        if (phase != null && effectSupported) {
            when {
                presetAnimatedTheme != null ->
                    ThemeColorEffect.HueRotation(
                        phase = phase,
                        presetTheme = presetAnimatedTheme,
                    )
                customAnimation != null && customTheme != null ->
                    when (customAnimation.type) {
                        CustomAnimationType.HueRotation ->
                            ThemeColorEffect.HueRotation(
                                phase = phase,
                                sweepDegrees = customAnimation.range * 360f,
                                continuous = customAnimation.range >= 0.995f,
                            )
                        CustomAnimationType.SaturationPulse ->
                            ThemeColorEffect.SaturationPulse(
                                phase = phase,
                                range = customAnimation.range,
                            )
                        CustomAnimationType.GradientShift -> null
                    }
                else -> null
            }
        } else {
            null
        }
    val activeGradient =
        if (customTheme != null && hasGradient) {
            val shiftPhase =
                if (customAnimation?.type == CustomAnimationType.GradientShift) phase else null
            remember(customTheme.gradient, shiftPhase, customAnimation?.range) {
                ActiveThemeGradient(
                    gradient = customTheme.gradient,
                    shiftPhase = shiftPhase,
                    shiftAmplitude = (customAnimation?.range ?: 0f) * 0.35f,
                )
            }
        } else {
            null
        }
    val colorScheme =
        remember(context, settings, darkTheme, schemeHue, customTheme) {
            resolveColorScheme(context, settings, darkTheme, schemeHue, customTheme)
        }
    val view = LocalView.current
    SideEffect {
        if (!view.isInEditMode) {
            val window = view.context.findActivity()?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
        }
    }
    CompositionLocalProvider(
        LocalThemeColorEffect provides colorEffect,
        LocalThemeGradient provides activeGradient,
    ) {
        val motion = Effects.motion
        MaterialExpressiveTheme(
            motionScheme = remember(motion) { InterfaceMotion(motion) },
            colorScheme = colorScheme,
            typography = rememberFontTypography(settings.font),
        ) {
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .themeColorEffect(colorEffect, inverse = false),
            ) {
                content()
            }
        }
    }
}

@Composable
private fun themeAnimationPhase(durationMs: Int): State<Float> {
    val transition = rememberInfiniteTransition(label = "theme-animation")
    return transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec =
            infiniteRepeatable(
                animation = tween(durationMillis = durationMs, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
        label = "theme-animation-phase",
    )
}

internal fun customAnimationDurationMs(speed: Float): Int =
    (10_000f / speed.coerceIn(0.25f, 4f)).roundToInt().coerceAtLeast(100)

private fun animatedBaseHue(theme: ColorTheme): Float =
    when (theme) {
        ColorTheme.Aurora -> 125f
        else -> 0f
    }

internal fun animatedThemeRotationDegrees(theme: ColorTheme, phase: Float): Float =
    when (theme) {
        ColorTheme.Rainbow -> phase * 360f
        ColorTheme.Aurora ->
            ((1.0 - cos(phase * 2.0 * PI)) / 2.0).toFloat() * 100f
        else -> 0f
    }

internal sealed interface ThemeColorEffect {
    val phase: State<Float>

    data class HueRotation(
        override val phase: State<Float>,
        val presetTheme: ColorTheme? = null,
        val sweepDegrees: Float = 360f,
        val continuous: Boolean = true,
    ) : ThemeColorEffect

    data class SaturationPulse(
        override val phase: State<Float>,
        val range: Float,
    ) : ThemeColorEffect
}

internal val LocalThemeColorEffect = staticCompositionLocalOf<ThemeColorEffect?> { null }

internal fun hueEffectDegrees(effect: ThemeColorEffect.HueRotation, phaseValue: Float): Float =
    when {
        effect.presetTheme != null -> animatedThemeRotationDegrees(effect.presetTheme, phaseValue)
        effect.continuous -> phaseValue * 360f
        else -> (1f - abs(2f * phaseValue - 1f)) * effect.sweepDegrees
    }

internal fun saturationEffectFactor(effect: ThemeColorEffect.SaturationPulse, phaseValue: Float): Float {
    val wave = (1.0 - cos(phaseValue * 2.0 * PI)) / 2.0
    return 1f + effect.range.coerceIn(0f, 1f) * 0.65f * wave.toFloat()
}

internal fun Modifier.themeColorEffect(effect: ThemeColorEffect?, inverse: Boolean): Modifier {
    if (effect == null) return this
    return graphicsLayer {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            renderEffect =
                when (effect) {
                    is ThemeColorEffect.HueRotation -> {
                        val degrees = hueEffectDegrees(effect, effect.phase.value)
                        HueRenderEffectCache.get(if (inverse) -degrees else degrees)
                    }
                    is ThemeColorEffect.SaturationPulse -> {
                        val factor = saturationEffectFactor(effect, effect.phase.value)
                        SaturationRenderEffectCache.get(if (inverse) 1f / factor else factor)
                    }
                }
        }
    }
}

private object HueRenderEffectCache {
    private const val StepsPerDegree = 4
    private const val FullCircleSteps = 360 * StepsPerDegree
    private val cache = HashMap<Int, androidx.compose.ui.graphics.RenderEffect>()

    @RequiresApi(Build.VERSION_CODES.S)
    fun get(degrees: Float): androidx.compose.ui.graphics.RenderEffect {
        val raw = (degrees * StepsPerDegree).roundToInt()
        val step = ((raw % FullCircleSteps) + FullCircleSteps) % FullCircleSteps
        return cache.getOrPut(step) { hueRenderEffect(step / StepsPerDegree.toFloat()) }
    }
}

private object SaturationRenderEffectCache {
    private val cache = HashMap<Int, androidx.compose.ui.graphics.RenderEffect>()

    @RequiresApi(Build.VERSION_CODES.S)
    fun get(factor: Float): androidx.compose.ui.graphics.RenderEffect {
        val key = (factor.coerceIn(0.2f, 3f) * 100f).roundToInt()
        return cache.getOrPut(key) { saturationRenderEffect(key / 100f) }
    }
}

@RequiresApi(Build.VERSION_CODES.S)
private fun hueRenderEffect(degrees: Float): androidx.compose.ui.graphics.RenderEffect {
    val radians = degrees * PI / 180.0
    val cosine = cos(radians).toFloat()
    val sine = sin(radians).toFloat()
    val matrix =
        AndroidColorMatrix(
            floatArrayOf(
                0.213f + cosine * 0.787f - sine * 0.213f,
                0.715f - cosine * 0.715f - sine * 0.715f,
                0.072f - cosine * 0.072f + sine * 0.928f,
                0f,
                0f,
                0.213f - cosine * 0.213f + sine * 0.143f,
                0.715f + cosine * 0.285f + sine * 0.140f,
                0.072f - cosine * 0.072f - sine * 0.283f,
                0f,
                0f,
                0.213f - cosine * 0.213f - sine * 0.787f,
                0.715f - cosine * 0.715f + sine * 0.715f,
                0.072f + cosine * 0.928f + sine * 0.072f,
                0f,
                0f,
                0f,
                0f,
                0f,
                1f,
                0f,
            ),
        )
    return AndroidRenderEffect
        .createColorFilterEffect(AndroidColorMatrixColorFilter(matrix))
        .asComposeRenderEffect()
}

@RequiresApi(Build.VERSION_CODES.S)
private fun saturationRenderEffect(factor: Float): androidx.compose.ui.graphics.RenderEffect {
    val matrix = AndroidColorMatrix().apply { setSaturation(factor) }
    return AndroidRenderEffect
        .createColorFilterEffect(AndroidColorMatrixColorFilter(matrix))
        .asComposeRenderEffect()
}

internal fun themeAnimationDurationMs(theme: ColorTheme, speed: Float): Int {
    val base =
        when (theme) {
            ColorTheme.Rainbow -> 10_000f
            ColorTheme.Aurora -> 16_000f
            else -> return 0
        }
    return (base / speed.coerceIn(0.25f, 4f)).roundToInt().coerceAtLeast(100)
}

internal fun accentChroma(brightness: Float): Double =
    6.0 + 94.0 * brightness.coerceIn(0f, 1f)

internal fun neutralChroma(brightness: Float): Double =
    1.0 + 13.0 * brightness.coerceIn(0f, 1f)

internal fun buildAccentScheme(settings: ThemeSettings, dark: Boolean): DynamicScheme =
    buildHueScheme(settings.accentHue, settings.accentBrightness, dark)

internal fun buildThemeScheme(
    theme: ColorTheme,
    hue: Float,
    brightness: Float,
    dark: Boolean,
    animatedHue: Float = hue,
): DynamicScheme =
    when (theme) {
        ColorTheme.Default -> buildHueScheme(hue, brightness, dark)
        ColorTheme.Monochrome -> monochromeScheme(dark)
        ColorTheme.Rainbow, ColorTheme.Aurora -> buildAnimatedScheme(animatedHue, brightness, dark)
        ColorTheme.Expressive -> buildExpressiveScheme(hue, brightness, dark)
        ColorTheme.Fruit -> buildFruitScheme(hue, brightness, dark)
        ColorTheme.Contrast -> buildHueScheme(hue, brightness, dark, contrastLevel = 1.0)
        ColorTheme.Synthwave -> buildSynthwaveScheme(brightness, dark)
    }

internal fun buildHueScheme(
    hue: Float,
    brightness: Float,
    dark: Boolean,
    contrastLevel: Double = 0.0,
): DynamicScheme {
    val amount = brightness.coerceIn(0f, 1f)
    return paletteScheme(
        dark = dark,
        variant = Variant.TONAL_SPOT,
        primaryHue = hue,
        primaryChroma = accentChroma(amount),
        secondaryHue = hue,
        secondaryChroma = 4.0 + 44.0 * amount,
        tertiaryHue = hue + 60f,
        tertiaryChroma = 6.0 + 66.0 * amount,
        neutralHue = hue,
        neutralChroma = neutralChroma(amount),
        neutralVariantHue = hue,
        neutralVariantChroma = 2.0 + 22.0 * amount,
        contrastLevel = contrastLevel,
    )
}

private fun buildAnimatedScheme(hue: Float, brightness: Float, dark: Boolean): DynamicScheme {
    val amount = brightness.coerceIn(0f, 1f)
    return paletteScheme(
        dark = dark,
        variant = Variant.RAINBOW,
        primaryHue = hue,
        primaryChroma = accentChroma(amount),
        secondaryHue = hue,
        secondaryChroma = 6.0 + 44.0 * amount,
        tertiaryHue = hue + 60f,
        tertiaryChroma = 8.0 + 66.0 * amount,
        neutralHue = hue,
        neutralChroma = 2.0 + 22.0 * amount,
        neutralVariantHue = hue,
        neutralVariantChroma = 3.0 + 30.0 * amount,
    )
}

private fun buildExpressiveScheme(hue: Float, brightness: Float, dark: Boolean): DynamicScheme {
    val amount = brightness.coerceIn(0f, 1f)
    return paletteScheme(
        dark = dark,
        variant = Variant.EXPRESSIVE,
        primaryHue = hue,
        primaryChroma = accentChroma(amount),
        secondaryHue = hue + 105f,
        secondaryChroma = 10.0 + 48.0 * amount,
        tertiaryHue = hue + 285f,
        tertiaryChroma = 12.0 + 72.0 * amount,
        neutralHue = hue,
        neutralChroma = 2.0 + 14.0 * amount,
        neutralVariantHue = hue + 30f,
        neutralVariantChroma = 4.0 + 22.0 * amount,
    )
}

private fun buildFruitScheme(hue: Float, brightness: Float, dark: Boolean): DynamicScheme {
    val amount = brightness.coerceIn(0f, 1f)
    return paletteScheme(
        dark = dark,
        variant = Variant.FRUIT_SALAD,
        primaryHue = hue,
        primaryChroma = accentChroma(amount),
        secondaryHue = hue + 120f,
        secondaryChroma = 8.0 + 56.0 * amount,
        tertiaryHue = hue + 240f,
        tertiaryChroma = 8.0 + 60.0 * amount,
        neutralHue = hue,
        neutralChroma = neutralChroma(amount),
        neutralVariantHue = hue,
        neutralVariantChroma = 2.0 + 22.0 * amount,
    )
}

private fun buildSynthwaveScheme(brightness: Float, dark: Boolean): DynamicScheme {
    val amount = brightness.coerceIn(0f, 1f)
    return paletteScheme(
        dark = dark,
        variant = Variant.EXPRESSIVE,
        primaryHue = 330f,
        primaryChroma = 18.0 + 72.0 * amount,
        secondaryHue = 275f,
        secondaryChroma = 12.0 + 42.0 * amount,
        tertiaryHue = 190f,
        tertiaryChroma = 16.0 + 70.0 * amount,
        neutralHue = 270f,
        neutralChroma = 3.0 + 16.0 * amount,
        neutralVariantHue = 285f,
        neutralVariantChroma = 4.0 + 20.0 * amount,
    )
}

private fun monochromeScheme(dark: Boolean): DynamicScheme =
    paletteScheme(
        dark = dark,
        variant = Variant.TONAL_SPOT,
        primaryHue = 0f,
        primaryChroma = 0.0,
        secondaryHue = 0f,
        secondaryChroma = 0.0,
        tertiaryHue = 0f,
        tertiaryChroma = 0.0,
        neutralHue = 0f,
        neutralChroma = 0.0,
        neutralVariantHue = 0f,
        neutralVariantChroma = 0.0,
    )

private fun paletteScheme(
    dark: Boolean,
    variant: Variant,
    primaryHue: Float,
    primaryChroma: Double,
    secondaryHue: Float,
    secondaryChroma: Double,
    tertiaryHue: Float,
    tertiaryChroma: Double,
    neutralHue: Float,
    neutralChroma: Double,
    neutralVariantHue: Float,
    neutralVariantChroma: Double,
    contrastLevel: Double = 0.0,
): DynamicScheme =
    DynamicScheme(
        sourceColorHct =
            Hct.from(
                wrapHue(primaryHue),
                primaryChroma.coerceIn(0.0, 100.0),
                50.0,
            ),
        variant = variant,
        isDark = dark,
        contrastLevel = contrastLevel,
        primaryPalette =
            TonalPalette.fromHueAndChroma(wrapHue(primaryHue), primaryChroma.coerceIn(0.0, 100.0)),
        secondaryPalette =
            TonalPalette.fromHueAndChroma(
                wrapHue(secondaryHue),
                secondaryChroma.coerceIn(0.0, 100.0),
            ),
        tertiaryPalette =
            TonalPalette.fromHueAndChroma(
                wrapHue(tertiaryHue),
                tertiaryChroma.coerceIn(0.0, 100.0),
            ),
        neutralPalette =
            TonalPalette.fromHueAndChroma(
                wrapHue(neutralHue),
                neutralChroma.coerceIn(0.0, 100.0),
            ),
        neutralVariantPalette =
            TonalPalette.fromHueAndChroma(
                wrapHue(neutralVariantHue),
                neutralVariantChroma.coerceIn(0.0, 100.0),
            ),
        specVersion = ColorSpec.SpecVersion.SPEC_2021,
    )

private fun wrapHue(hue: Float): Double {
    val wrapped = (hue % 360f + 360f) % 360f
    return wrapped.toDouble()
}

internal fun themeSwatchColors(theme: ColorTheme, hue: Float, brightness: Float): List<Color> {
    val amount = brightness.coerceIn(0f, 1f)
    val chroma = accentChroma(amount)
    return when (theme) {
        ColorTheme.Rainbow ->
            listOf(0f, 90f, 180f, 270f).map { offset ->
                Color(Hct.from(wrapHue(offset), chroma, 64.0).toInt())
            }
        ColorTheme.Aurora ->
            listOf(125f, 180f, 230f, 285f).map { stop ->
                Color(Hct.from(wrapHue(stop), chroma, 64.0).toInt())
            }
        ColorTheme.Monochrome ->
            listOf(22.0, 45.0, 68.0, 90.0).map { tone ->
                Color(Hct.from(0.0, 0.0, tone).toInt())
            }
        ColorTheme.Synthwave ->
            listOf(
                Color(Hct.from(330.0, 18.0 + 72.0 * amount, 66.0).toInt()),
                Color(Hct.from(275.0, 12.0 + 42.0 * amount, 46.0).toInt()),
                Color(Hct.from(190.0, 16.0 + 70.0 * amount, 66.0).toInt()),
            )
        ColorTheme.Contrast -> {
            val scheme = buildThemeScheme(theme, hue, brightness, dark = false)
            listOf(
                Color(Hct.from(0.0, 0.0, 10.0).toInt()),
                Color(Hct.from(0.0, 0.0, 98.0).toInt()),
                Color(scheme.primaryPalette.tone(55)),
            )
        }
        else -> {
            val scheme = buildThemeScheme(theme, hue, brightness, dark = false)
            listOf(
                Color(scheme.primaryPalette.tone(84)),
                Color(scheme.secondaryPalette.tone(70)),
                Color(scheme.tertiaryPalette.tone(60)),
                Color(scheme.primaryPalette.tone(48)),
            )
        }
    }
}

internal fun buildCoverColorScheme(seed: Color, brightness: Float, dark: Boolean): ColorScheme? {
    if (seed.alpha == 0f) return null
    val seedHct = Hct.fromInt(seed.toArgb())
    if (seedHct.chroma < 6.0) return null
    val dynamicScheme = buildHueScheme(seedHct.hue.toFloat(), brightness, dark)
    val mapped = dynamicScheme.toColorScheme()
    return if (dark) mapped else lightAccentSurfaces(mapped, dynamicScheme)
}

internal fun buildCustomThemeColorScheme(theme: CustomTheme): ColorScheme {
    val dynamicScheme = buildCustomThemeScheme(theme)
    val mapped = dynamicScheme.toColorScheme()
    return customSurfaceScheme(mapped, dynamicScheme, theme.dark, theme.surfaceTone)
}

internal fun buildCustomThemeScheme(theme: CustomTheme): DynamicScheme =
    paletteScheme(
        dark = theme.dark,
        variant = Variant.TONAL_SPOT,
        primaryHue = theme.primaryHue,
        primaryChroma = theme.primaryChroma.toDouble(),
        secondaryHue = theme.secondaryHue,
        secondaryChroma = theme.secondaryChroma.toDouble(),
        tertiaryHue = theme.tertiaryHue,
        tertiaryChroma = theme.tertiaryChroma.toDouble(),
        neutralHue = theme.neutralHue,
        neutralChroma = theme.neutralChroma.toDouble(),
        neutralVariantHue = theme.neutralHue,
        neutralVariantChroma = theme.neutralChroma.toDouble() * 1.5 + 2.0,
        contrastLevel = theme.contrast.toDouble(),
    )

private fun customSurfaceScheme(
    scheme: ColorScheme,
    dynamic: DynamicScheme,
    dark: Boolean,
    surfaceTone: Float,
): ColorScheme {
    val shift = (surfaceTone.coerceIn(0f, 1f) - 0.5f) * 12f
    val palette = dynamic.neutralPalette
    val variant = dynamic.neutralVariantPalette
    return if (!dark) {
        val bg = (88f + shift).coerceIn(80f, 94f)
        scheme.copy(
            background = Color(palette.tone(bg.roundToInt().coerceIn(0, 100))),
            surfaceDim = Color(palette.tone(bg.roundToInt().coerceIn(0, 100))),
            surface = Color(palette.tone((bg + 10f).roundToInt().coerceIn(0, 100))),
            surfaceBright = Color(palette.tone((bg + 11f).roundToInt().coerceIn(0, 100))),
            surfaceContainerLowest = Color(palette.tone(100)),
            surfaceContainerLow = Color(palette.tone((bg + 9f).roundToInt().coerceIn(0, 100))),
            surfaceContainer = Color(palette.tone((bg + 5f).roundToInt().coerceIn(0, 100))),
            surfaceContainerHigh = Color(palette.tone((bg + 8f).roundToInt().coerceIn(0, 100))),
            surfaceContainerHighest = Color(palette.tone((bg + 11f).roundToInt().coerceIn(0, 100))),
            surfaceVariant = Color(variant.tone((bg + 2f).roundToInt().coerceIn(0, 100))),
        )
    } else {
        val base = (6f + shift).coerceIn(2f, 13f)
        scheme.copy(
            background = Color(palette.tone(base.roundToInt().coerceIn(0, 100))),
            surface = Color(palette.tone(base.roundToInt().coerceIn(0, 100))),
            surfaceDim = Color(palette.tone(base.roundToInt().coerceIn(0, 100))),
            surfaceContainerLowest = Color(palette.tone((base - 2f).roundToInt().coerceIn(0, 100))),
            surfaceContainerLow = Color(palette.tone((base + 4f).roundToInt().coerceIn(0, 100))),
            surfaceContainer = Color(palette.tone((base + 6f).roundToInt().coerceIn(0, 100))),
            surfaceContainerHigh = Color(palette.tone((base + 11f).roundToInt().coerceIn(0, 100))),
            surfaceContainerHighest = Color(palette.tone((base + 16f).roundToInt().coerceIn(0, 100))),
            surfaceBright = Color(palette.tone((base + 18f).roundToInt().coerceIn(0, 100))),
            surfaceVariant = Color(variant.tone((base + 24f).roundToInt().coerceIn(0, 100))),
        )
    }
}

private fun resolveColorScheme(
    context: Context,
    settings: ThemeSettings,
    darkTheme: Boolean,
    animatedHue: Float,
    customTheme: CustomTheme?,
): ColorScheme {
    val useDynamic = settings.dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val base =
        when {
            useDynamic ->
                if (darkTheme) {
                    dynamicDarkColorScheme(context)
                } else {
                    lightSurfaces(dynamicLightColorScheme(context))
                }
            customTheme != null -> buildCustomThemeColorScheme(customTheme)
            else -> {
                val dynamicScheme =
                    buildThemeScheme(
                        theme = settings.colorTheme,
                        hue = settings.accentHue,
                        brightness = settings.accentBrightness,
                        dark = darkTheme,
                        animatedHue = animatedHue,
                    )
                val mapped = dynamicScheme.toColorScheme()
                if (darkTheme) mapped else lightAccentSurfaces(mapped, dynamicScheme)
            }
        }
    return if (darkTheme && settings.amoled) amoledScheme(base) else base
}

private fun DynamicScheme.toColorScheme(): ColorScheme {
    val base = if (isDark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = Color(primary),
        onPrimary = Color(onPrimary),
        primaryContainer = Color(primaryContainer),
        onPrimaryContainer = Color(onPrimaryContainer),
        inversePrimary = Color(inversePrimary),
        secondary = Color(secondary),
        onSecondary = Color(onSecondary),
        secondaryContainer = Color(secondaryContainer),
        onSecondaryContainer = Color(onSecondaryContainer),
        tertiary = Color(tertiary),
        onTertiary = Color(onTertiary),
        tertiaryContainer = Color(tertiaryContainer),
        onTertiaryContainer = Color(onTertiaryContainer),
        background = Color(background),
        onBackground = Color(onBackground),
        surface = Color(surface),
        onSurface = Color(onSurface),
        surfaceVariant = Color(surfaceVariant),
        onSurfaceVariant = Color(onSurfaceVariant),
        surfaceTint = Color(surfaceTint),
        inverseSurface = Color(inverseSurface),
        inverseOnSurface = Color(inverseOnSurface),
        error = Color(error),
        onError = Color(onError),
        errorContainer = Color(errorContainer),
        onErrorContainer = Color(onErrorContainer),
        outline = Color(outline),
        outlineVariant = Color(outlineVariant),
        scrim = Color(scrim),
        surfaceBright = Color(surfaceBright),
        surfaceContainer = Color(surfaceContainer),
        surfaceContainerHigh = Color(surfaceContainerHigh),
        surfaceContainerHighest = Color(surfaceContainerHighest),
        surfaceContainerLow = Color(surfaceContainerLow),
        surfaceContainerLowest = Color(surfaceContainerLowest),
        surfaceDim = Color(surfaceDim),
        primaryFixed = Color(primaryFixed),
        primaryFixedDim = Color(primaryFixedDim),
        onPrimaryFixed = Color(onPrimaryFixed),
        onPrimaryFixedVariant = Color(onPrimaryFixedVariant),
        secondaryFixed = Color(secondaryFixed),
        secondaryFixedDim = Color(secondaryFixedDim),
        onSecondaryFixed = Color(onSecondaryFixed),
        onSecondaryFixedVariant = Color(onSecondaryFixedVariant),
        tertiaryFixed = Color(tertiaryFixed),
        tertiaryFixedDim = Color(tertiaryFixedDim),
        onTertiaryFixed = Color(onTertiaryFixed),
        onTertiaryFixedVariant = Color(onTertiaryFixedVariant),
    )
}

private fun lightAccentSurfaces(scheme: ColorScheme, dynamic: DynamicScheme): ColorScheme =
    scheme.copy(
        background = Color(dynamic.neutralPalette.tone(88)),
        surfaceDim = Color(dynamic.neutralPalette.tone(88)),
        surface = Color(dynamic.neutralPalette.tone(98)),
        surfaceBright = Color(dynamic.neutralPalette.tone(99)),
        surfaceContainerLowest = Color(dynamic.neutralPalette.tone(100)),
        surfaceContainerLow = Color(dynamic.neutralPalette.tone(97)),
        surfaceContainer = Color(dynamic.neutralPalette.tone(93)),
        surfaceContainerHigh = Color(dynamic.neutralPalette.tone(96)),
        surfaceContainerHighest = Color(dynamic.neutralPalette.tone(99)),
        surfaceVariant = Color(dynamic.neutralVariantPalette.tone(90)),
    )

private fun amoledScheme(scheme: ColorScheme): ColorScheme =
    scheme.copy(
        background = Color.Black,
        surface = Color.Black,
        surfaceDim = Color.Black,
        surfaceContainerLowest = Color.Black,
        surfaceContainerLow = Color(0xFF060606),
        surfaceContainer = Color.Black,
        surfaceContainerHigh = Color(0xFF141414),
        surfaceContainerHighest = Color(0xFF1E1E1E),
        surfaceBright = Color(0xFF242424),
        surfaceVariant = Color(0xFF1A1A1A),
    )

private fun lightSurfaces(scheme: ColorScheme): ColorScheme =
    scheme.copy(
        background = scheme.surfaceDim,
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFF7F5FB),
        surfaceContainer = Color(0xFFEAE8EF),
        surfaceContainerHigh = Color(0xFFF3F1F7),
        surfaceContainerHighest = Color(0xFFFFFFFF),
    )

private fun Context.findActivity(): Activity? {
    var current = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return current as? Activity
}
