@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package mxtune.app.theme

import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import mxtune.app.R
import java.io.File

private val Nunito = FontFamily(
    Font(R.font.nunito_medium, FontWeight.Light),
    Font(R.font.nunito_semibold, FontWeight.Normal),
    Font(R.font.nunito_semibold, FontWeight.Medium),
    Font(R.font.nunito_bold, FontWeight.SemiBold),
    Font(R.font.nunito_bold, FontWeight.Bold),
)

private val Inter = FontFamily(
    (100..900 step 100).map { weight ->
        Font(
            R.font.inter_variable,
            weight = FontWeight(weight),
            variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
        )
    },
)

private val BaseTypography = Typography()

internal val DefaultFontTypography = buildFontTypography(FontSettings(), Nunito)

internal fun FontPreset.family(imported: FontFamily?): FontFamily = when (this) {
    FontPreset.Nunito -> Nunito
    FontPreset.Regular -> Inter
    FontPreset.Serif -> FontFamily.Serif
    FontPreset.Monospace -> FontFamily.Monospace
    FontPreset.Imported -> imported ?: Nunito
    FontPreset.System -> FontFamily.Default
}

@Composable
internal fun rememberImportedFont(font: ImportedFont?): FontFamily? {
    val context = LocalContext.current
    return remember(context, font) {
        font?.let { importedFamily(ImportedFontStore(context).file(it)) }
    }
}

@Composable
internal fun rememberFontTypography(settings: FontSettings): Typography {
    val imported = rememberImportedFont(settings.imported.takeIf { settings.preset == FontPreset.Imported })
    return remember(settings, imported) { buildFontTypography(settings, settings.preset.family(imported)) }
}

private fun importedFamily(file: File): FontFamily? = runCatching {
    val typeface = Typeface.Builder(file).build() ?: return null
    val paint = Paint().apply { this.typeface = typeface }
    if (paint.setFontVariationSettings("'wght' 500")) {
        FontFamily((100..900 step 100).map { Font(file, FontWeight(it)) })
    } else {
        val weight = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) typeface.weight else 400
        FontFamily(Font(file, FontWeight(weight)))
    }
}.getOrNull()

private fun buildFontTypography(settings: FontSettings, family: FontFamily): Typography {
    val scale = settings.sizePercent / 100f
    val lineHeightScale = settings.lineHeightPercent / 100f
    val tracking = settings.letterSpacingPercent / 100f
    fun TextStyle.adjusted(): TextStyle = copy(
        fontFamily = family,
        fontSize = fontSize * scale,
        fontWeight = FontWeight(((fontWeight ?: FontWeight.Normal).weight + settings.weightOffset * 100).coerceIn(100, 900)),
        lineHeight = lineHeight * (scale * lineHeightScale),
        letterSpacing = (letterSpacing.value * scale + fontSize.value * scale * tracking).sp,
    )
    return with(BaseTypography) {
        copy(
            displayLarge = displayLarge.adjusted(),
            displayMedium = displayMedium.adjusted(),
            displaySmall = displaySmall.adjusted(),
            headlineLarge = headlineLarge.adjusted(),
            headlineMedium = headlineMedium.adjusted(),
            headlineSmall = headlineSmall.adjusted(),
            titleLarge = titleLarge.adjusted(),
            titleMedium = titleMedium.adjusted(),
            titleSmall = titleSmall.adjusted(),
            bodyLarge = bodyLarge.adjusted(),
            bodyMedium = bodyMedium.adjusted(),
            bodySmall = bodySmall.adjusted(),
            labelLarge = labelLarge.adjusted(),
            labelMedium = labelMedium.adjusted(),
            labelSmall = labelSmall.adjusted(),
            displayLargeEmphasized = displayLargeEmphasized.adjusted(),
            displayMediumEmphasized = displayMediumEmphasized.adjusted(),
            displaySmallEmphasized = displaySmallEmphasized.adjusted(),
            headlineLargeEmphasized = headlineLargeEmphasized.adjusted(),
            headlineMediumEmphasized = headlineMediumEmphasized.adjusted(),
            headlineSmallEmphasized = headlineSmallEmphasized.adjusted(),
            titleLargeEmphasized = titleLargeEmphasized.adjusted(),
            titleMediumEmphasized = titleMediumEmphasized.adjusted(),
            titleSmallEmphasized = titleSmallEmphasized.adjusted(),
            bodyLargeEmphasized = bodyLargeEmphasized.adjusted(),
            bodyMediumEmphasized = bodyMediumEmphasized.adjusted(),
            bodySmallEmphasized = bodySmallEmphasized.adjusted(),
            labelLargeEmphasized = labelLargeEmphasized.adjusted(),
            labelMediumEmphasized = labelMediumEmphasized.adjusted(),
            labelSmallEmphasized = labelSmallEmphasized.adjusted(),
        )
    }
}
