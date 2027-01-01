@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package mxtune.app.ui.nav

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import mxtune.app.R
import mxtune.app.ui.interfaceGlass
import kotlin.math.roundToInt
import kotlin.math.sin

private data class HintFrame(val hint: MiniHint, val playing: Boolean, val favorite: Boolean, val bounds: Rect?)

@Composable
internal fun FloatingMiniHint(
    feedback: MiniGestureFeedback,
    settings: MiniGestures,
    bounds: Rect?,
    haze: HazeState,
    playing: Boolean,
    favorite: Boolean,
    expanded: Boolean,
) {
    val hint = feedback.hint?.takeIf { bounds != null && (!settings.inside || it.opening) }
    MiniGestureHint(hint, settings, playing, favorite, settings.text && (!settings.inside || expanded), bounds, haze)
}

private fun Modifier.anchorHint(bounds: Rect, inside: Boolean) = layout { measurable, constraints ->
    val margin = 8.dp.roundToPx()
    val maxWidth = (constraints.maxWidth - 2 * margin).coerceAtLeast(0)
    val child = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0, maxWidth = maxWidth))
    val x = (bounds.center.x - child.width / 2f).roundToInt()
        .coerceIn(margin, (constraints.maxWidth - child.width - margin).coerceAtLeast(margin))
    val y = if (inside) (bounds.center.y - child.height / 2f).roundToInt()
        else bounds.top.roundToInt() - child.height - margin
    layout(child.width, child.height) { child.place(x, y.coerceAtLeast(0)) }
}

@Composable
internal fun MiniGestureHint(
    current: MiniHint?,
    settings: MiniGestures,
    playing: Boolean,
    favorite: Boolean,
    showText: Boolean,
    bounds: Rect? = null,
    haze: HazeState? = null,
) {
    val motion = MaterialTheme.motionScheme
    val visibility = updateTransition(current != null, label = "mini-hint")
    val spatial by visibility.animateFloat(
        transitionSpec = { if (targetState) motion.defaultSpatialSpec() else motion.fastSpatialSpec() },
        label = "mini-hint-reveal",
    ) { if (it) 1f else 0f }
    val opacity by visibility.animateFloat(
        transitionSpec = { if (targetState) motion.fastEffectsSpec() else motion.defaultEffectsSpec() },
        label = "mini-hint-opacity",
    ) { if (it) 1f else 0f }
    var last by remember { mutableStateOf<HintFrame?>(null) }
    val frame = if (current != null) {
        HintFrame(current, playing, favorite, bounds).also { next -> SideEffect { last = next } }
    } else {
        if (opacity <= 0f) return
        last ?: return
    }
    val anchor = frame.bounds
    val position = if (anchor != null) Modifier.anchorHint(anchor, settings.inside) else Modifier
    HintSurface(
        frame, settings, showText, haze,
        position.graphicsLayer {
            alpha = opacity.coerceIn(0f, 1f)
            scaleX = 0.78f + spatial * 0.22f
            scaleY = scaleX
            if (!settings.inside) translationY = (1f - spatial) * 10.dp.toPx()
        },
        reveal = { ((spatial - 0.12f) / 0.88f).coerceIn(0f, 1f) },
    )
}

@Composable
private fun HintSurface(
    frame: HintFrame,
    settings: MiniGestures,
    showText: Boolean,
    haze: HazeState?,
    modifier: Modifier,
    reveal: () -> Float,
) {
    val (hint, playing, favorite) = frame
    val colors = MaterialTheme.colorScheme
    val (fill, foreground) = when (settings.color) {
        MiniHintColor.Primary -> colors.primary to colors.onPrimary
        MiniHintColor.Secondary -> colors.secondary to colors.onSecondary
        MiniHintColor.Neutral -> colors.inverseSurface to colors.inverseOnSurface
    }
    val ready = hint.fraction >= 1f
    val effect = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    val confirmation = remember(hint.action) { Animatable(0f) }
    LaunchedEffect(ready, confirmation) {
        confirmation.animateTo(if (ready) 1f else 0f, effect)
    }
    val label = stringResource(when (hint.action) {
        MiniAction.PlayPause -> if (playing) R.string.action_pause else R.string.action_play
        MiniAction.Favorite -> if (favorite) R.string.action_unfavorite else R.string.action_favorite
        else -> hint.action.label
    })
    val icon = when {
        hint.action == MiniAction.PlayPause && playing -> R.drawable.ic_pause
        hint.action == MiniAction.Favorite && !favorite -> R.drawable.ic_favorite_border
        else -> hint.action.icon
    }
    val surface = if (haze != null) colors.surfaceContainerHigh.copy(alpha = 0.72f) else colors.surfaceContainerHigh
    val progress = lerp(colors.surfaceContainerHigh, fill, 0.22f)
    val mask = remember { Path() }
    Box(
        modifier.widthIn(max = 296.dp)
            .clip(CircleShape)
            .then(if (haze == null) Modifier else Modifier.interfaceGlass(haze))
            .drawBehind {
                drawRect(surface)
                val width = size.width * hint.fraction
                val start = if (layoutDirection == LayoutDirection.Ltr) 0f else size.width - width
                drawRect(progress, Offset(start, 0f), Size(width, size.height))
            }
            .layout { measurable, constraints ->
                val child = measurable.measure(constraints)
                val fraction = if (showText) reveal() else 1f
                val width = child.height + (child.width - child.height) * fraction
                layout(width.roundToInt().coerceIn(constraints.minWidth, child.width), child.height) {
                    child.placeRelative(-(6.dp.toPx() * (1f - fraction)).roundToInt(), 0)
                }
            },
    ) {
        @Composable
        fun Content(ink: Color, layer: Modifier) {
            Row(
                layer.heightIn(min = (settings.size + 16).dp)
                    .padding(horizontal = if (showText) 14.dp else 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painterResource(icon), if (showText) null else label,
                    Modifier.size(settings.size.dp).graphicsLayer {
                        val pulse = sin(confirmation.value * Math.PI).toFloat()
                        scaleX = 1f + 0.16f * pulse
                        scaleY = scaleX
                    }.rotate(if (hint.action == MiniAction.Open) 180f else 0f),
                    tint = ink,
                )
                if (showText) Text(
                    label, color = ink, style = MaterialTheme.typography.labelLarge,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.graphicsLayer { alpha = ((reveal() - 0.25f) / 0.75f).coerceIn(0f, 1f) },
                )
            }
        }
        Content(colors.onSurface, Modifier)
        Content(foreground, Modifier.clearAndSetSemantics {}.drawWithContent {
            val amount = confirmation.value.coerceIn(0f, 1f)
            if (amount <= 0f) return@drawWithContent
            if (amount >= 1f) {
                drawRect(fill)
                drawContent()
            } else {
                val start = if (layoutDirection == LayoutDirection.Ltr) size.height / 2 else size.width - size.height / 2
                mask.reset()
                mask.addOval(Rect(Offset(start, size.height / 2), size.width * amount))
                clipPath(mask) {
                    drawRect(fill)
                    this@drawWithContent.drawContent()
                }
            }
        })
    }
}
