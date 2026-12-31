package mxtune.app.ui

import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.hazeBlur
import dev.chrisbanes.haze.blur.materials.HazeMaterials
import dev.chrisbanes.haze.hazeSource
import mxtune.app.theme.BlurTarget
import mxtune.app.theme.Effects

internal fun Modifier.interfaceSource(state: HazeState): Modifier =
    if (Effects.blur.enabled) hazeSource(state) else this

@Composable
internal fun Modifier.interfaceGlass(state: HazeState, target: BlurTarget = BlurTarget.Menus): Modifier {
    val radius = Effects.blur.radius(target)
    return if (radius == 0) background(MaterialTheme.colorScheme.surfaceContainerHigh)
    else hazeBlur(
        input = HazeInput.Sources(state),
        style = HazeMaterials.ultraThin().then { blurRadius(radius.dp) },
    )
}
