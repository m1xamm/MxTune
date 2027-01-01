package mxtune.app.ui.nav

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import mxtune.app.R
import mxtune.app.ui.interfaceGlass
import kotlin.math.roundToInt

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
    val hint = feedback.hint ?: return
    if (bounds == null || (settings.inside && !hint.opening)) return
    MiniGestureHint(
        hint, settings, playing, favorite, settings.text && (!settings.inside || expanded),
        Modifier.layout { measurable, constraints ->
            val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
            val margin = 8.dp.roundToPx()
            val x = (bounds.center.x - placeable.width / 2f).roundToInt()
                .coerceIn(margin, (constraints.maxWidth - placeable.width - margin).coerceAtLeast(margin))
            val y = if (settings.inside) (bounds.center.y - placeable.height / 2f).roundToInt()
                else bounds.top.roundToInt() - placeable.height - margin
            layout(placeable.width, placeable.height) { placeable.place(x, y.coerceAtLeast(0)) }
        }.clip(CircleShape).interfaceGlass(haze),
        floating = true,
    )
}

@Composable
internal fun MiniGestureHint(
    hint: MiniHint,
    settings: MiniGestures,
    playing: Boolean,
    favorite: Boolean,
    showText: Boolean,
    modifier: Modifier = Modifier,
    floating: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val (fill, foreground) = when (settings.color) {
        MiniHintColor.Primary -> colors.primary to colors.onPrimary
        MiniHintColor.Secondary -> colors.secondary to colors.onSecondary
        MiniHintColor.Neutral -> colors.inverseSurface to colors.inverseOnSurface
    }
    val ready = hint.fraction >= 1f
    val ink = if (ready) foreground else colors.onSurface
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
    Row(
        modifier.widthIn(max = 296.dp).clip(CircleShape)
            .background(when {
                ready -> fill
                floating -> colors.surfaceContainerHigh.copy(alpha = 0.72f)
                else -> colors.surfaceContainerHigh
            })
            .drawBehind {
                if (!ready) drawRect(
                    lerp(colors.surfaceContainerHigh, fill, 0.22f),
                    size = Size(size.width * hint.fraction, size.height),
                )
            }
            .heightIn(min = (settings.size + 16).dp)
            .padding(horizontal = if (showText) 14.dp else 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painterResource(icon), if (showText) null else label,
            Modifier.size(settings.size.dp).rotate(if (hint.action == MiniAction.Open) 180f else 0f),
            tint = ink,
        )
        if (showText) Text(label, color = ink, style = MaterialTheme.typography.labelLarge,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
