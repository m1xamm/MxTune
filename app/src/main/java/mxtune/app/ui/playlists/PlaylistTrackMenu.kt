package mxtune.app.ui.playlists

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import mxtune.app.theme.motionTween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import dev.chrisbanes.haze.HazeState
import mxtune.app.ui.interfaceGlass
import kotlinx.coroutines.launch
import mxtune.app.R
import mxtune.app.ui.player.GlassMenuCorner
import mxtune.app.ui.player.GlassMenuGlassAlpha
import mxtune.app.ui.player.GlassMenuMorphDurationMs
import mxtune.app.ui.player.GlassMenuPadding
import mxtune.app.ui.player.GlassMenuRow
import mxtune.app.ui.player.GlassMenuRowHeight
import mxtune.app.ui.player.GlassMenuScrimDark
import mxtune.app.ui.player.GlassMenuScrimLight
import mxtune.app.ui.player.GlassMenuSeam
import mxtune.app.ui.player.GlassMenuSwoopEasing
import mxtune.app.ui.player.GlassMenuWidth
import kotlin.math.roundToInt

internal data class TrackMenuEntry(
    val label: String,
    val iconRes: Int,
    val destructive: Boolean = false,
    val enabled: Boolean = true,
    val selected: Boolean = false,
    val onClick: () -> Unit,
)

@Composable
internal fun PlaylistTrackMenu(
    anchor: Rect,
    entries: List<TrackMenuEntry>,
    hazeState: HazeState,
    singleChoice: Boolean = false,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.surface.luminance() < 0.5f
    val density = LocalDensity.current
    val rowHeight = if (singleChoice) {
        val lineHeight = MaterialTheme.typography.bodyLarge.lineHeight
        maxOf(GlassMenuRowHeight, with(density) { lineHeight.toDp() } * 2 + 8.dp)
    } else {
        GlassMenuRowHeight
    }
    val scope = rememberCoroutineScope()
    var expanded by remember { mutableStateOf(false) }
    val morph = remember { Animatable(0f) }
    val animation = motionTween<Float>(GlassMenuMorphDurationMs, easing = GlassMenuSwoopEasing)
    val scrimInteraction = remember { MutableInteractionSource() }
    val panelInteraction = remember { MutableInteractionSource() }

    fun close(after: (() -> Unit)?) {
        if (!expanded) return
        expanded = false
        scope.launch {
            morph.animateTo(0f, animation)
            onDismiss()
            after?.invoke()
        }
    }

    LaunchedEffect(Unit) {
        expanded = true
        morph.animateTo(1f, animation)
    }
    BackHandler { close(null) }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val rootWidthPx = constraints.maxWidth.toFloat()
        val rootHeightPx = constraints.maxHeight.toFloat()
        val finalWidthPx = if (singleChoice) {
            with(density) { 280.dp.toPx() }.coerceAtMost(rootWidthPx)
        } else {
            with(density) { GlassMenuWidth.toPx() }
        }
        val finalHeightPx =
            with(density) {
                (
                    GlassMenuPadding * 2 +
                        rowHeight * entries.size +
                        GlassMenuSeam * (entries.size - 1).coerceAtLeast(0)
                    ).toPx()
            }
        val maxLeft = (rootWidthPx - finalWidthPx).coerceAtLeast(0f)
        val finalLeft = (anchor.right - finalWidthPx).coerceIn(0f, maxLeft)
        val maxTop = (rootHeightPx - finalHeightPx).coerceAtLeast(0f)
        val finalTop = anchor.top.coerceIn(0f, maxTop)
        val p = morph.value.coerceIn(0f, 1f)
        val left = lerp(anchor.left, finalLeft, p)
        val top = lerp(anchor.top, finalTop, p)
        val right = lerp(anchor.right, finalLeft + finalWidthPx, p)
        val bottom = lerp(anchor.bottom, finalTop + finalHeightPx, p)
        val widthPx = (right - left).coerceAtLeast(1f)
        val heightPx = (bottom - top).coerceAtLeast(1f)
        val cornerPx = with(density) { lerp(20f, GlassMenuCorner.value, p).dp.toPx() }
        val shape = RoundedCornerShape(with(density) { cornerPx.toDp() })
        val buttonBackground = scheme.onSurface.copy(alpha = 0.1f)
        val glassBackground = scheme.surface.copy(alpha = GlassMenuGlassAlpha)
        val background = lerpColor(buttonBackground, glassBackground, p)
        val contentAlpha = ((p - 0.75f) / 0.25f).coerceIn(0f, 1f)
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(
                        Color.Black.copy(
                            alpha = (if (dark) GlassMenuScrimDark else GlassMenuScrimLight) * p,
                        ),
                    )
                    .clickable(
                        interactionSource = scrimInteraction,
                        indication = null,
                        enabled = expanded,
                        onClick = { close(null) },
                    ),
        ) {
            Box(
                modifier =
                    Modifier
                        .offset { IntOffset(left.roundToInt(), top.roundToInt()) }
                        .size(
                            with(density) { widthPx.toDp() },
                            with(density) { heightPx.toDp() },
                        )
                        .clip(shape)
                        .then(
                            if (p > 0.001f) {
                                Modifier.interfaceGlass(hazeState)
                            } else {
                                Modifier
                            },
                        )
                        .background(background)
                        .clickable(
                            interactionSource = panelInteraction,
                            indication = null,
                            onClick = {},
                        ),
            ) {
                if (contentAlpha > 0f) {
                    Column(
                        modifier =
                            Modifier
                                .requiredSize(
                                    with(density) { finalWidthPx.toDp() },
                                    with(density) { finalHeightPx.toDp() },
                                )
                                .graphicsLayer {
                                    val scale = minOf(widthPx / finalWidthPx, heightPx / finalHeightPx, 1f)
                                    scaleX = scale
                                    scaleY = scale
                                    alpha = contentAlpha
                                }
                                .padding(GlassMenuPadding),
                        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(GlassMenuSeam),
                    ) {
                        entries.forEachIndexed { index, entry ->
                            GlassMenuRow(
                                label = entry.label,
                                iconRes = entry.iconRes,
                                trailingRes = if (entry.selected) R.drawable.ic_check else null,
                                selected = entry.selected,
                                modifier = if (singleChoice) Modifier.semantics { selected = entry.selected } else Modifier,
                                first = index == 0,
                                last = index == entries.lastIndex,
                                enabled = entry.enabled,
                                tint = if (entry.destructive) scheme.error else null,
                                rowHeight = rowHeight,
                                labelMaxLines = if (singleChoice) 2 else 1,
                                onClick = { close(entry.onClick) },
                            )
                        }
                    }
                }
            }
        }
    }
}
