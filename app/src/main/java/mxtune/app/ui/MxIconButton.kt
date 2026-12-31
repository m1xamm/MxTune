@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package mxtune.app.ui

import mxtune.app.theme.pressTarget
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.toPath
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph

private val ButtonRoundCorner = 20.dp
private val ButtonPressedCorner = 8.dp

private class MorphShape(
    private val morph: Morph,
    private val progress: () -> Float,
) : Shape {
    private val path = Path()
    private val matrix = Matrix()

    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        matrix.reset()
        matrix.scale(size.width, size.height)
        morph.toPath(progress(), path)
        path.transform(matrix)
        return Outline.Generic(path)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MxIconButton(
    iconRes: Int,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    emphasized: Boolean = false,
    morphOnPress: Boolean = false,
    animateIconChange: Boolean = true,
    iconModifier: Modifier = Modifier,
    refreshMorphOutline: Boolean = false,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    PressHaptics(interactionSource)
    val pressScale by
        animateFloatAsState(
            targetValue = if (pressed) pressTarget(0.92f) else 1f,
            animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
            label = "icon-button-press",
        )

    val shape: Shape =
        if (morphOnPress) {
            val progress by
                animateFloatAsState(
                    targetValue = if (pressed) 1f else 0f,
                    animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
                    label = "icon-button-morph",
                )
            val morph = remember { Morph(MaterialShapes.Circle, MaterialShapes.Square) }
            if (refreshMorphOutline) {
                val fraction = progress.coerceIn(0f, 1f)
                remember(morph, fraction) { MorphShape(morph) { fraction } }
            } else {
                remember(morph) { MorphShape(morph) { progress } }
            }
        } else {
            val cornerRadius by
                animateDpAsState(
                    targetValue = if (pressed) ButtonPressedCorner else ButtonRoundCorner,
                    animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
                    label = "icon-button-shape",
                )
            RoundedCornerShape(cornerRadius)
        }

    FilledTonalIconButton(
        onClick = onClick,
        modifier =
            modifier.graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            },
        shape = shape,
        colors =
            if (emphasized) {
                IconButtonDefaults.filledIconButtonColors()
            } else {
                IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f),
                    contentColor = MaterialTheme.colorScheme.onSurface,
                )
            },
        interactionSource = interactionSource,
    ) {
        if (animateIconChange) {
            Crossfade(
                targetState = iconRes,
                animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
                label = "icon-button-icon",
                modifier = iconModifier,
            ) { res ->
                Icon(
                    painter = painterResource(res),
                    contentDescription = label,
                )
            }
        } else {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = label,
                modifier = iconModifier,
            )
        }
    }
}
