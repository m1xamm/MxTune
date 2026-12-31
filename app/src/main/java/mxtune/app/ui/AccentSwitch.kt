@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package mxtune.app.ui

import mxtune.app.theme.BlurTarget
import mxtune.app.theme.Effects
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import mxtune.app.theme.motionTween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.hazeBlur
import mxtune.app.theme.GradientArea
import mxtune.app.theme.LocalThemeGradient
import mxtune.app.theme.customGradientBrush
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

private val TrackWidth = 52.dp
private val TrackHeight = 32.dp
private val ThumbStart = 16.dp
private val ThumbTravel = 20.dp
private val TrackBlurPadding = 12.dp
private val SwitchEasing = CubicBezierEasing(0.85f, 0f, 0.15f, 1f)
private val SwitchMotion get() = motionTween<Float>(250, easing = SwitchEasing)
private val ThumbLiftMotion get() = motionTween<Float>(180, easing = SwitchEasing)

@Composable
fun AccentSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    tapOnSwitch: Boolean = true,
    surroundColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    if (tapOnSwitch) PressHaptics(interaction)
    val vibrateTick by rememberUpdatedState(rememberTickHaptics())
    val currentChecked by rememberUpdatedState(checked)
    val updateChecked by rememberUpdatedState(onCheckedChange)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    var progress by remember { mutableFloatStateOf(if (checked) 1f else 0f) }
    var dragging by remember { mutableStateOf(false) }
    var held by remember { mutableStateOf(false) }
    var releaseCount by remember { mutableIntStateOf(0) }
    LaunchedEffect(checked, dragging, releaseCount) {
        val target = if (checked) 1f else 0f
        if (!dragging && progress != target) {
            animate(progress, target, animationSpec = SwitchMotion) { value, _ ->
                if (!dragging) progress = value
            }
        }
    }
    val lift by animateFloatAsState(
        targetValue = if (held || dragging) 1f else 0f,
        animationSpec = ThumbLiftMotion,
        label = "accent-switch-thumb-lift",
    )
    val thumbHaze = remember { HazeState() }
    val radius = Effects.blur.radius(BlurTarget.Switches)
    val blurStyle = remember(surroundColor, radius) {
        HazeBlurStyle {
            blurRadius(radius.coerceAtLeast(1).dp)
            backgroundColor(surroundColor)
            noiseFactor(0f)
        }
    }
    val gradient = LocalThemeGradient.current?.takeIf { GradientArea.Accents in it.gradient.areas }
    val toggleModifier =
        if (tapOnSwitch) {
            Modifier.toggleable(
                value = checked,
                interactionSource = interaction,
                indication = null,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
        } else {
            Modifier
        }
    Box(
        modifier =
            modifier
                .minimumInteractiveComponentSize()
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        held = true
                        try {
                            waitForUpOrCancellation()
                        } finally {
                            held = false
                        }
                    }
                }
                .pointerInput(rtl) {
                    val direction = if (rtl) -1f else 1f
                    val travel = ThumbTravel.toPx()
                    var dragStart = 0f
                    var initialProgress = 0f
                    detectDragGestures(
                        orientationLock = Orientation.Horizontal,
                        onDragStart = { down, _, _ ->
                            dragStart = down.position.x
                            initialProgress = progress
                            dragging = true
                        },
                        onDragCancel = {
                            dragging = false
                            releaseCount++
                        },
                        onDragEnd = {
                            val next = progress >= 0.5f
                            if (next != currentChecked) updateChecked(next)
                            dragging = false
                            releaseCount++
                        },
                    ) { change, _ ->
                        val distance = direction * (change.position.x - dragStart)
                        val next = (initialProgress + distance / travel).coerceIn(0f, 1f)
                        if (next != progress && (next == 0f || next == 1f)) vibrateTick()
                        progress = next
                    }
                }
                .then(toggleModifier),
        contentAlignment = Alignment.Center,
    ) {
        val thumbSize = (16.dp + 8.dp * progress) * (1f - lift) + 40.dp * lift
        val thumbColor = lerp(scheme.outline, scheme.onPrimary, progress)
        val thumbTint = if (radius == 0) thumbColor else thumbColor.copy(alpha = 1f - 0.58f * lift)
        Box(Modifier.size(width = TrackWidth, height = TrackHeight)) {
            Canvas(
                Modifier
                    .align(Alignment.Center)
                    .requiredSize(TrackWidth + TrackBlurPadding * 2, TrackHeight + TrackBlurPadding * 2)
                    .interfaceSource(thumbHaze),
            ) {
                inset(TrackBlurPadding.toPx()) {
                    val radius = CornerRadius(size.height / 2f)
                    val idle = scheme.surfaceContainerHighest
                    val base = lerp(idle, scheme.primary, progress)
                    drawRoundRect(color = base, cornerRadius = radius)
                    if (gradient != null && progress > 0f) {
                        val shift =
                            gradient.shiftPhase?.value?.let { phase ->
                                sin(phase * 2.0 * PI).toFloat() * gradient.shiftAmplitude
                            } ?: 0f
                        val brush =
                            customGradientBrush(
                                gradient = gradient.gradient,
                                baseColor = base,
                                size = size,
                                shiftFraction = shift,
                                adaptToBaseLuminance = true,
                            )
                        if (brush != null) {
                            drawRoundRect(brush = brush, cornerRadius = radius, alpha = progress)
                        }
                    }
                    if (progress < 1f) {
                        drawRoundRect(
                            color = scheme.outline,
                            cornerRadius = radius,
                            style = Stroke(width = 2.dp.toPx()),
                            alpha = 1f - progress,
                        )
                    }
                }
            }
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .offset {
                        val left = ThumbStart + ThumbTravel * progress - thumbSize / 2f
                        IntOffset(left.toPx().roundToInt(), 0)
                    }
                    .requiredSize(thumbSize)
                    .clip(CircleShape)
                    .then(
                        if (radius > 0 && lift > 0f) {
                            Modifier.hazeBlur(input = HazeInput.Sources(thumbHaze), style = blurStyle)
                        } else {
                            Modifier
                        },
                    )
                    .background(thumbTint),
            )
        }
    }
}
