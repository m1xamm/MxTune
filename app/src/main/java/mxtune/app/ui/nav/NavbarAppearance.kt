package mxtune.app.ui.nav

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur
import dev.chrisbanes.haze.blur.materials.HazeMaterials
import mxtune.app.theme.Effects
import kotlin.math.abs

internal const val MaxNavbarBlurDp = 48

internal data class NavbarAppearance(
    val transparency: Int? = null,
    val blurDp: Int = 24,
    val brightness: Int = 50,
    val shadow: Boolean = true,
    val outline: Boolean = false,
) {
    fun transparencyFor(surface: Color): Int = transparency ?: if (surface.luminance() >= 0.5f) 65 else 45
}

@Composable
internal fun Modifier.navbarGlass(
    hazeState: HazeState,
    appearance: NavbarAppearance,
    shape: Shape = CircleShape,
): Modifier {
    val scheme = MaterialTheme.colorScheme
    val adjustment = (appearance.brightness - 50) / 50f
    val surface = lerp(
        scheme.surface,
        if (adjustment < 0f) Color.Black else Color.White,
        abs(adjustment) * 0.32f,
    )
    val tint = surface.copy(alpha = 1f - appearance.transparencyFor(scheme.surface) / 100f)
    val glass =
        if (!Effects.blur.enabled || appearance.blurDp == 0 || tint.alpha == 1f) {
            Modifier.background(surface)
        } else {
            Modifier.hazeBlur(
                input = HazeInput.Sources(hazeState),
                style = HazeMaterials.ultraThin(containerColor = surface).then {
                    blurRadius(appearance.blurDp.dp)
                    if (appearance.transparency != null || appearance.brightness != 50) {
                        val tintEffect = HazeColorEffect.tint(tint)
                        colorEffects(listOf(tintEffect))
                        fallbackColorEffect(tintEffect)
                    }
                },
            )
        }
    return then(if (appearance.shadow) Modifier.shadow(6.dp, shape) else Modifier)
        .clip(shape)
        .then(glass)
        .then(if (appearance.outline) Modifier.border(1.dp, scheme.outlineVariant, shape) else Modifier)
}
