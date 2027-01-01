package mxtune.app.ui.player

import mxtune.app.theme.pressTarget
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import mxtune.app.theme.motionSpring
import mxtune.app.theme.motionTween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import mxtune.app.ui.PressHaptics

internal val GlassMenuWidth = 240.dp
internal val GlassMenuPadding = 12.dp
internal val GlassMenuRowHeight = 48.dp
internal val GlassMenuGap = 8.dp
internal val GlassMenuSeam = 2.dp
internal val GlassMenuCorner = 24.dp
internal val GlassMenuOuterCorner = 20.dp
internal val GlassMenuInnerCorner = 4.dp
internal const val GlassMenuGlassAlpha = 0.32f
internal const val GlassMenuScrimDark = 0.26f
internal const val GlassMenuScrimLight = 0.16f
internal const val GlassMenuMorphDurationMs = 320
internal val GlassMenuSwoopEasing = CubicBezierEasing(0.85f, 0f, 0.15f, 1f)

@Composable
internal fun glassMenuRowColor(): Color {
    val scheme = MaterialTheme.colorScheme
    return if (scheme.surfaceContainerHighest.luminance() < 0.5f) {
        scheme.surfaceContainerHigh
    } else {
        scheme.surfaceContainerLow
    }
}

@Composable
internal fun GlassMenuRow(
    label: String,
    first: Boolean,
    last: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconRes: Int? = null,
    trailingRes: Int? = null,
    selected: Boolean = false,
    enabled: Boolean = true,
    tint: Color? = null,
    rowHeight: Dp = GlassMenuRowHeight,
    labelMaxLines: Int = 1,
    morphOnPress: Boolean = false,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    PressHaptics(interactionSource)
    val pressScale by
        animateFloatAsState(
            targetValue = if (pressed && enabled) pressTarget(0.985f) else 1f,
            animationSpec =
                motionSpring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = 650f,
                ),
            label = "glass-menu-row-press",
        )
    val scheme = MaterialTheme.colorScheme
    val selection by
        animateFloatAsState(
            targetValue = if (selected) 1f else 0f,
            animationSpec = motionTween(170),
            label = "glass-menu-row-selection",
        )
    val container by
        animateColorAsState(
            targetValue =
                if (selected) {
                    scheme.primary
                } else {
                    glassMenuRowColor().copy(alpha = 0.6f)
                },
            animationSpec = motionTween(170),
            label = "glass-menu-row-container",
        )
    val contentColor by
        animateColorAsState(
            targetValue = tint ?: if (selected) scheme.onPrimary else scheme.onSurface,
            animationSpec = motionTween(170),
            label = "glass-menu-row-content",
        )
    val outerCorner by animateDpAsState(
        if (morphOnPress && pressed && enabled) 12.dp else GlassMenuOuterCorner,
        animationSpec = motionTween(160),
    )
    val innerCorner by animateDpAsState(
        if (morphOnPress && pressed && enabled) 8.dp else GlassMenuInnerCorner,
        animationSpec = motionTween(160),
    )
    val outer = outerCorner.value
    val inner = innerCorner.value
    val pill = rowHeight.value / 2f
    val topStart = if (first) outer else inner
    val topEnd = if (first) outer else inner
    val bottomStart = if (last) outer else inner
    val bottomEnd = if (last) outer else inner
    val shape =
        RoundedCornerShape(
            topStart = (topStart + (pill - topStart) * selection).dp,
            topEnd = (topEnd + (pill - topEnd) * selection).dp,
            bottomStart = (bottomStart + (pill - bottomStart) * selection).dp,
            bottomEnd = (bottomEnd + (pill - bottomEnd) * selection).dp,
        )
    Row(
        modifier =
            modifier
                .graphicsLayer {
                    scaleX = pressScale
                    scaleY = pressScale
                }
                .fillMaxWidth()
                .height(rowHeight)
                .alpha(if (enabled) 1f else 0.38f)
                .clip(shape)
                .background(container)
                .clickable(
                    enabled = enabled,
                    interactionSource = interactionSource,
                    indication = LocalIndication.current,
                    onClick = onClick,
                )
                .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (iconRes != null) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(24.dp),
            )
            Spacer(Modifier.width(12.dp))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = contentColor,
            maxLines = labelMaxLines,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (trailingRes != null) {
            Icon(
                painter = painterResource(trailingRes),
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}
