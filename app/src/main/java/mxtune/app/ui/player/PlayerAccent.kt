package mxtune.app.ui.player

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import com.materialkolor.hct.Hct
import com.materialkolor.quantize.QuantizerCelebi
import com.materialkolor.score.Score
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import mxtune.app.data.AlbumArt
import mxtune.app.data.Track
import mxtune.app.player.PlayerColorSource
import mxtune.app.player.PlayerSettings
import mxtune.app.theme.LocalThemeGradient
import mxtune.app.theme.LocalThemeColorEffect
import mxtune.app.theme.buildCoverColorScheme
import mxtune.app.theme.themeColorEffect

@Composable
fun rememberTrackAccent(track: Track?): Color? {
    val context = LocalContext.current
    val artworkUri = track?.uri
    val state =
        produceState<Color?>(initialValue = null, artworkUri) {
            val artwork = artworkUri?.let { AlbumArt.load(context, it) }
            value =
                if (artwork == null) {
                    Color.Transparent
                } else {
                    withContext(Dispatchers.Default) { seedColorOf(artwork.asAndroidBitmap()) }
                }
        }
    return state.value
}

@Composable
internal fun rememberPlayerTintScheme(
    track: Track?,
    settings: PlayerSettings,
    themeBrightness: Float,
    sampleSeed: Color? = null,
): ColorScheme? {
    val seed = rememberTrackAccent(track.takeIf { settings.colorSource == PlayerColorSource.Cover })
    val tint = when (settings.colorSource) {
        PlayerColorSource.Cover -> if (track == null) sampleSeed else seed
        PlayerColorSource.Theme -> null
        PlayerColorSource.Custom -> remember(settings.hue) { playerHueSeed(settings.hue) }
    }
    val brightness = if (settings.followThemeBrightness) themeBrightness else settings.brightness
    return rememberPlayerTintScheme(tint, brightness)
}

@Composable
internal fun rememberPlayerTintScheme(tint: Color?, brightness: Float): ColorScheme? {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    return remember(tint, brightness, dark) {
        tint?.let { buildCoverColorScheme(it, brightness, dark) }
    }
}

@Composable
internal fun rememberPlayerThemeScheme(settings: PlayerSettings): ColorScheme {
    val theme = MaterialTheme.colorScheme
    return remember(theme, settings.followThemeBrightness, settings.brightness) {
        if (settings.followThemeBrightness) theme else theme.withPlayerBrightness(settings.brightness)
    }
}

@Composable
internal fun PlayerPaletteTheme(
    scheme: ColorScheme,
    tinted: Boolean,
    content: @Composable () -> Unit,
) {
    val gradient = if (tinted) null else LocalThemeGradient.current
    val colorEffect = LocalThemeColorEffect.current
    CompositionLocalProvider(
        LocalThemeGradient provides gradient,
        LocalThemeColorEffect provides if (tinted) null else colorEffect,
    ) {
        MaterialTheme(colorScheme = scheme) {
            if (tinted && colorEffect != null) {
                Box(Modifier.themeColorEffect(colorEffect, inverse = true)) { content() }
            } else {
                content()
            }
        }
    }
}

internal fun playerHueSeed(hue: Float): Color = Color(Hct.from(hue.toDouble(), 80.0, 52.0).toInt())

private fun Color.withPlayerBrightness(brightness: Float): Color {
    val hct = Hct.fromInt(toArgb())
    val factor = 0.2 + 1.2 * brightness
    return Color(Hct.from(hct.hue, hct.chroma * factor, hct.tone).toInt()).copy(alpha = alpha)
}

internal fun ColorScheme.withPlayerBrightness(brightness: Float): ColorScheme = copy(
    primary = primary.withPlayerBrightness(brightness),
    primaryContainer = primaryContainer.withPlayerBrightness(brightness),
    secondary = secondary.withPlayerBrightness(brightness),
    secondaryContainer = secondaryContainer.withPlayerBrightness(brightness),
    tertiary = tertiary.withPlayerBrightness(brightness),
    tertiaryContainer = tertiaryContainer.withPlayerBrightness(brightness),
    background = background.withPlayerBrightness(brightness),
    surface = surface.withPlayerBrightness(brightness),
    surfaceVariant = surfaceVariant.withPlayerBrightness(brightness),
    surfaceBright = surfaceBright.withPlayerBrightness(brightness),
    surfaceDim = surfaceDim.withPlayerBrightness(brightness),
    surfaceContainer = surfaceContainer.withPlayerBrightness(brightness),
    surfaceContainerLow = surfaceContainerLow.withPlayerBrightness(brightness),
    surfaceContainerLowest = surfaceContainerLowest.withPlayerBrightness(brightness),
    surfaceContainerHigh = surfaceContainerHigh.withPlayerBrightness(brightness),
    surfaceContainerHighest = surfaceContainerHighest.withPlayerBrightness(brightness),
)

private fun seedColorOf(bitmap: Bitmap): Color {
    val maxSample = 48
    val step = (maxOf(bitmap.width, bitmap.height) / maxSample).coerceAtLeast(1)
    val pixels = ArrayList<Int>(maxSample * maxSample)
    var y = 0
    while (y < bitmap.height) {
        var x = 0
        while (x < bitmap.width) {
            val pixel = bitmap.getPixel(x, y)
            if (((pixel ushr 24) and 0xFF) > 128) {
                pixels.add(pixel or 0xFF000000.toInt())
            }
            x += step
        }
        y += step
    }
    if (pixels.isEmpty()) return Color.Transparent
    val quantized = QuantizerCelebi.quantize(pixels.toIntArray(), 64)
    val filtered = Score.score(quantized, desired = 1, fallbackColorArgb = null, filter = true)
    val ranked =
        if (filtered.isNotEmpty()) {
            filtered
        } else {
            Score.score(quantized, desired = 1, fallbackColorArgb = null, filter = false)
        }
    val argb = ranked.firstOrNull() ?: pixels.first()
    return Color(argb)
}
