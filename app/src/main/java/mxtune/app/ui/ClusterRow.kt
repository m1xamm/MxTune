package mxtune.app.ui

import mxtune.app.theme.pressTarget
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import mxtune.app.theme.GradientArea
import mxtune.app.theme.themedBackground
import kotlin.math.min

enum class ClusterPosition { Single, Top, Middle, Bottom }

private val OuterCorner = 20.dp
private val InnerCorner = 4.dp
private val RowMinHeight = 56.dp

fun clusterShape(position: ClusterPosition): Shape =
    when (position) {
        ClusterPosition.Single -> RoundedCornerShape(OuterCorner)
        ClusterPosition.Top ->
            RoundedCornerShape(
                topStart = OuterCorner,
                topEnd = OuterCorner,
                bottomEnd = InnerCorner,
                bottomStart = InnerCorner,
            )
        ClusterPosition.Middle -> RoundedCornerShape(InnerCorner)
        ClusterPosition.Bottom ->
            RoundedCornerShape(
                topStart = InnerCorner,
                topEnd = InnerCorner,
                bottomEnd = OuterCorner,
                bottomStart = OuterCorner,
            )
    }

class ClusterMorphShape(
    private val position: ClusterPosition,
    private val progress: Float,
    private val outerCorner: Dp = OuterCorner,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val fraction = progress.coerceIn(0f, 1f)
        val full = min(size.width, size.height) * 0.5f
        val outerRadius = with(density) { outerCorner.toPx() }
        val outer = outerRadius + (full - outerRadius) * fraction
        val inner = with(density) { InnerCorner.toPx() } + (full - with(density) { InnerCorner.toPx() }) * fraction
        val topStart = if (position == ClusterPosition.Top || position == ClusterPosition.Single) outer else inner
        val topEnd = topStart
        val bottomStart = if (position == ClusterPosition.Bottom || position == ClusterPosition.Single) outer else inner
        val bottomEnd = bottomStart
        return Outline.Rounded(
            RoundRect(
                rect = Rect(0f, 0f, size.width, size.height),
                topLeft = CornerRadius(topStart),
                topRight = CornerRadius(topEnd),
                bottomRight = CornerRadius(bottomEnd),
                bottomLeft = CornerRadius(bottomStart),
            ),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ClusterRow(
    position: ClusterPosition,
    modifier: Modifier = Modifier,
    shape: Shape? = null,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    content: @Composable RowScope.() -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    if (onClick != null) PressHaptics(interactionSource)
    val pressScale by
        animateFloatAsState(
            targetValue = if (pressed && onClick != null) pressTarget(0.99f) else 1f,
            animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
            label = "cluster-row-press",
        )
    val clipShape = shape ?: clusterShape(position)
    val containerBackground =
        if (containerColor == MaterialTheme.colorScheme.surfaceContainerHigh) {
            Modifier.themedBackground(containerColor, GradientArea.Surfaces)
        } else {
            Modifier.background(containerColor)
        }
    var rowModifier =
        modifier
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .fillMaxWidth()
            .clip(clipShape)
            .then(containerBackground)
    if (onClick != null) {
        rowModifier =
            rowModifier.combinedClickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onLongClick = onLongClick,
                onClick = onClick,
            )
    }
    Row(
        modifier = rowModifier.padding(horizontal = 16.dp, vertical = 8.dp).heightIn(min = RowMinHeight),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}
