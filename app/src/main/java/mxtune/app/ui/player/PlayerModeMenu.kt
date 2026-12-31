package mxtune.app.ui.player

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import mxtune.app.theme.motionTween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.media3.common.Player
import dev.chrisbanes.haze.HazeState
import mxtune.app.ui.interfaceGlass
import mxtune.app.R
import mxtune.app.player.PlayerController
import kotlin.math.roundToInt

internal enum class PlayerModeMenu { Shuffle, Repeat }

@Composable
internal fun PlayerModeMenu(
    menu: PlayerModeMenu,
    open: Boolean,
    player: PlayerController,
    buttonRectPx: Rect,
    menuLeftPx: Float,
    menuBottomPx: Float,
    dark: Boolean,
    hazeState: HazeState,
    onDismiss: () -> Unit,
    onClosed: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val scheme = MaterialTheme.colorScheme
    val rowCount = if (menu == PlayerModeMenu.Repeat) 3 else 2
    val menuHeight = GlassMenuPadding * 2 + GlassMenuRowHeight * rowCount + GlassMenuSeam * (rowCount - 1)
    val menuHeightPx = with(density) { menuHeight.toPx() }
    val menuWidthPx = with(density) { GlassMenuWidth.toPx() }
    val morph = remember { Animatable(0f) }
    val latestOnClosed by rememberUpdatedState(onClosed)
    LaunchedEffect(open) {
        morph.animateTo(
            targetValue = if (open) 1f else 0f,
            animationSpec = motionTween(GlassMenuMorphDurationMs, easing = GlassMenuSwoopEasing),
        )
        if (!open) latestOnClosed()
    }
    BackHandler(enabled = open) { onDismiss() }
    val t = morph.value
    val menuRect =
        Rect(
            left = menuLeftPx,
            top = menuBottomPx - menuHeightPx,
            right = menuLeftPx + menuWidthPx,
            bottom = menuBottomPx,
        )
    val panelRect =
        Rect(
            left = lerp(buttonRectPx.left, menuRect.left, t),
            top = lerp(buttonRectPx.top, menuRect.top, t),
            right = lerp(buttonRectPx.right, menuRect.right, t),
            bottom = lerp(buttonRectPx.bottom, menuRect.bottom, t),
        )
    val panelWidthDp = with(density) { panelRect.width.toDp() }
    val panelHeightDp = with(density) { panelRect.height.toDp() }
    val cornerPx = with(density) { lerp(SmallActionSize.value / 2f, GlassMenuCorner.value, t).dp.toPx() }
    val shape = RoundedCornerShape(with(density) { cornerPx.toDp() })
    val buttonBackground = scheme.onSurface.copy(alpha = 0.12f)
    val glassBackground = scheme.surface.copy(alpha = GlassMenuGlassAlpha)
    val panelColor = if (t > 0f) lerpColor(buttonBackground, glassBackground, t) else buttonBackground
    val iconAlpha = ((0.75f - t) / 0.4f).coerceIn(0f, 1f)
    val contentAlpha = ((t - 0.75f) / 0.25f).coerceIn(0f, 1f)
    val scrimInteraction = remember { MutableInteractionSource() }
    val panelInteraction = remember { MutableInteractionSource() }

    Box(modifier.fillMaxSize()) {
        if (t > 0.001f || open) {
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .background(
                            Color.Black.copy(
                                alpha = (if (dark) GlassMenuScrimDark else GlassMenuScrimLight) * t,
                            ),
                        )
                        .clickable(
                            interactionSource = scrimInteraction,
                            indication = null,
                            enabled = open,
                            onClick = onDismiss,
                        ),
            )
        }
        Box(
            modifier =
                Modifier
                    .offset { IntOffset(panelRect.left.roundToInt(), panelRect.top.roundToInt()) }
                    .size(panelWidthDp, panelHeightDp)
                    .clip(shape)
                    .then(
                        if (t > 0.001f) {
                            Modifier.interfaceGlass(hazeState)
                        } else {
                            Modifier
                        },
                    )
                    .background(panelColor)
                    .clickable(
                        interactionSource = panelInteraction,
                        indication = null,
                        onClick = {},
                    ),
        ) {
            if (iconAlpha > 0f) {
                Box(
                    modifier = Modifier.fillMaxSize().alpha(iconAlpha),
                    contentAlignment = Alignment.Center,
                ) {
                    ModeButtonFace(menu = menu, player = player)
                }
            }
            if (contentAlpha > 0f) {
                Box(Modifier.fillMaxSize().alpha(contentAlpha).padding(GlassMenuPadding)) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(GlassMenuSeam),
                    ) {
                        if (menu == PlayerModeMenu.Repeat) {
                            ModeMenuRow(
                                label = stringResource(R.string.repeat_off),
                                selected = player.repeatMode == Player.REPEAT_MODE_OFF,
                                first = true,
                                last = false,
                                onClick = {
                                    player.changeRepeatMode(Player.REPEAT_MODE_OFF)
                                    onDismiss()
                                },
                            )
                            ModeMenuRow(
                                label = stringResource(R.string.repeat_playlist),
                                selected = player.repeatMode == Player.REPEAT_MODE_ALL,
                                first = false,
                                last = false,
                                onClick = {
                                    player.changeRepeatMode(Player.REPEAT_MODE_ALL)
                                    onDismiss()
                                },
                            )
                            ModeMenuRow(
                                label = stringResource(R.string.repeat_track),
                                selected = player.repeatMode == Player.REPEAT_MODE_ONE,
                                first = false,
                                last = true,
                                onClick = {
                                    player.changeRepeatMode(Player.REPEAT_MODE_ONE)
                                    onDismiss()
                                },
                            )
                        } else {
                            ModeMenuRow(
                                label = stringResource(R.string.shuffle_off),
                                selected = !player.shuffleEnabled,
                                first = true,
                                last = false,
                                onClick = {
                                    player.changeShuffleEnabled(false)
                                    onDismiss()
                                },
                            )
                            ModeMenuRow(
                                label = stringResource(R.string.shuffle_on),
                                selected = player.shuffleEnabled,
                                first = false,
                                last = true,
                                onClick = {
                                    player.changeShuffleEnabled(true)
                                    onDismiss()
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ModeButtonFace(
    menu: PlayerModeMenu,
    player: PlayerController,
) {
    val scheme = MaterialTheme.colorScheme
    val shuffle = menu == PlayerModeMenu.Shuffle
    val active =
        if (shuffle) {
            player.shuffleEnabled
        } else {
            player.repeatMode != Player.REPEAT_MODE_OFF
        }
    val iconRes =
        if (shuffle) {
            R.drawable.ic_shuffle
        } else if (player.repeatMode == Player.REPEAT_MODE_ONE) {
            R.drawable.ic_repeat_one
        } else {
            R.drawable.ic_repeat
        }
    Box(Modifier.size(24.dp)) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = if (active) scheme.primary else scheme.onSurface,
            modifier = Modifier.size(24.dp),
        )
        Box(
            modifier =
                Modifier
                    .align(Alignment.TopCenter)
                    .offset(y = 26.dp)
                    .size(4.dp)
                    .alpha(if (active) 1f else 0f)
                    .clip(CircleShape)
                    .background(scheme.primary),
        )
    }
}

@Composable
private fun ModeMenuRow(
    label: String,
    selected: Boolean,
    first: Boolean,
    last: Boolean,
    onClick: () -> Unit,
) {
    GlassMenuRow(
        label = label,
        selected = selected,
        first = first,
        last = last,
        onClick = onClick,
        trailingRes = if (selected) R.drawable.ic_check else null,
    )
}
