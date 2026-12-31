package mxtune.app.theme

import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

internal class ActiveThemeGradient(
    val gradient: CustomGradient,
    val shiftPhase: State<Float>?,
    val shiftAmplitude: Float,
)

internal val LocalThemeGradient = staticCompositionLocalOf<ActiveThemeGradient?> { null }

@Composable
internal fun Modifier.themedBackground(color: Color, area: GradientArea): Modifier {
    val active = LocalThemeGradient.current
    if (active == null || area !in active.gradient.areas) return this.background(color)
    val adapt = area == GradientArea.Accents
    return this.then(
        Modifier.drawWithCache {
            val shift =
                active.shiftPhase?.value?.let { phase ->
                    sin(phase * 2.0 * PI).toFloat() * active.shiftAmplitude
                } ?: 0f
            val brush =
                customGradientBrush(
                    gradient = active.gradient,
                    baseColor = color,
                    size = size,
                    shiftFraction = shift,
                    adaptToBaseLuminance = adapt,
                )
            onDrawBehind {
                if (brush != null) drawRect(brush = brush) else drawRect(color)
            }
        },
    )
}

@Composable
internal fun Modifier.customThemedBackground(
    theme: CustomTheme,
    color: Color,
    area: GradientArea,
): Modifier {
    if (area !in theme.gradient.areas) return this.background(color)
    val adapt = area == GradientArea.Accents
    return this.then(
        Modifier.drawWithCache {
            val brush =
                customGradientBrush(
                    gradient = theme.gradient,
                    baseColor = color,
                    size = size,
                    adaptToBaseLuminance = adapt,
                )
            onDrawBehind {
                if (brush != null) drawRect(brush = brush) else drawRect(color)
            }
        },
    )
}

private fun DrawScope.drawThemedGradient(
    active: ActiveThemeGradient,
    baseColor: Color,
    size: Size,
    adaptToBaseLuminance: Boolean,
) {
    val gradient = active.gradient
    val shift =
        active.shiftPhase?.value?.let { phase ->
            sin(phase * 2.0 * PI).toFloat() * active.shiftAmplitude
        } ?: 0f
    drawCustomGradient(
        gradient = gradient,
        baseColor = baseColor,
        size = size,
        shiftFraction = shift,
        adaptToBaseLuminance = adaptToBaseLuminance,
    )
}

internal fun DrawScope.drawCustomGradient(
    gradient: CustomGradient,
    baseColor: Color,
    size: Size,
    shiftFraction: Float = 0f,
    adaptToBaseLuminance: Boolean = false,
) {
    val brush =
        customGradientBrush(
            gradient = gradient,
            baseColor = baseColor,
            size = size,
            shiftFraction = shiftFraction,
            adaptToBaseLuminance = adaptToBaseLuminance,
        )
    if (brush != null) {
        drawRect(brush = brush)
    } else {
        drawRect(baseColor)
    }
}

internal fun customGradientBrush(
    gradient: CustomGradient,
    baseColor: Color,
    size: Size,
    shiftFraction: Float = 0f,
    adaptToBaseLuminance: Boolean = false,
): Brush? {
    val strength = gradient.strength.coerceIn(0f, 1f)
    val stops = gradient.stops.sortedBy { it.position }
    if (stops.size < MinGradientStops || strength <= 0f) return null
    val colors =
        if (adaptToBaseLuminance) {
            val baseLuminance = baseColor.luminance().coerceAtLeast(0.02f)
            stops.map { stop ->
                val raw = Color(stop.colorArgb)
                val luminance = raw.luminance()
                val adapted =
                    if (luminance < 0.02f) {
                        Color(baseLuminance, baseLuminance, baseLuminance, raw.alpha)
                    } else {
                        val scale = (baseLuminance / luminance).coerceIn(0f, 8f)
                        Color(
                            red = (raw.red * scale).coerceIn(0f, 1f),
                            green = (raw.green * scale).coerceIn(0f, 1f),
                            blue = (raw.blue * scale).coerceIn(0f, 1f),
                            alpha = raw.alpha,
                        )
                    }
                lerp(baseColor, adapted, strength)
            }
        } else {
            stops.map { lerp(baseColor, Color(it.colorArgb), strength) }
        }
    val positions = stops.map { it.position.coerceIn(0f, 1f) }
    val radians = gradient.angle * PI / 180.0
    val dx = cos(radians).toFloat()
    val dy = sin(radians).toFloat()
    val span = abs(size.width * dx) + abs(size.height * dy)
    if (span <= 0f) return null
    val shift = shiftFraction * span
    val centerX = size.width / 2f + dx * shift
    val centerY = size.height / 2f + dy * shift
    val half = span / 2f
    val start = Offset(centerX - dx * half, centerY - dy * half)
    val end = Offset(centerX + dx * half, centerY + dy * half)
    val colorStops = Array(stops.size) { index -> positions[index] to colors[index] }
    return Brush.linearGradient(
        colorStops = colorStops,
        start = start,
        end = end,
    )
}

internal fun customThemeSwatchColors(theme: CustomTheme): List<Color> {
    val gradient = theme.gradient
    if (gradient.areas.isNotEmpty() && gradient.stops.size >= MinGradientStops) {
        val sorted = gradient.stops.sortedBy { it.position }
        val sampled =
            if (sorted.size <= 4) {
                sorted.map { Color(it.colorArgb) }
            } else {
                listOf(
                    Color(sorted.first().colorArgb),
                    Color(sorted[sorted.size / 3].colorArgb),
                    Color(sorted[sorted.size * 2 / 3].colorArgb),
                    Color(sorted.last().colorArgb),
                )
            }
        return sampled
    }
    val scheme = buildCustomThemeScheme(theme)
    val primaryTone = if (theme.dark) 80 else 55
    val secondaryTone = if (theme.dark) 72 else 48
    val tertiaryTone = if (theme.dark) 76 else 52
    return listOf(
        Color(scheme.primaryPalette.tone(primaryTone)),
        Color(scheme.secondaryPalette.tone(secondaryTone)),
        Color(scheme.tertiaryPalette.tone(tertiaryTone)),
        Color(scheme.primaryPalette.tone(primaryTone)),
    )
}
