package mxtune.app.ui

import mxtune.app.theme.pressTarget
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import mxtune.app.theme.motionSpring
import mxtune.app.theme.motionTween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.dp
import mxtune.app.player.ProgressAppearance
import mxtune.app.player.ProgressThumbShape
import mxtune.app.player.ProgressTrack
import mxtune.app.theme.GradientArea
import mxtune.app.player.ProgressThumb
import mxtune.app.theme.LocalThemeGradient
import mxtune.app.theme.customGradientBrush
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin

private val TWO_PI = (2.0 * PI).toFloat()
private const val WaveTravelSpeed = 3.5f

private fun ProgressThumb.width(barWidth: Float, shapeWidth: Float, customWidth: Float): Float =
    when (this) {
        ProgressThumb.Bar -> barWidth
        ProgressThumb.Custom -> customWidth
        else -> shapeWidth
    }

internal fun DrawScope.drawProgressThumb(
    thumb: ProgressThumb,
    brush: Brush,
    center: Offset,
    barWidth: Float = 4.dp.toPx(),
    shapeWidth: Float = 12.dp.toPx(),
    customThumb: ProgressThumbShape = ProgressThumbShape(),
    customWidth: Float = customThumb.widthDp.dp.toPx(),
) {
    val width = thumb.width(barWidth, shapeWidth, customWidth)
    val radius = width / 2f
    when (thumb) {
        ProgressThumb.Bar, ProgressThumb.Square, ProgressThumb.Custom -> {
            val height = when (thumb) {
                ProgressThumb.Bar -> 18.dp.toPx()
                ProgressThumb.Custom -> customThumb.heightDp.dp.toPx()
                else -> width
            }
            val corner = when (thumb) {
                ProgressThumb.Bar -> radius
                ProgressThumb.Custom -> minOf(width, height) * customThumb.cornerPercent / 200f
                else -> 2.dp.toPx()
            }
            drawRoundRect(
                brush = brush,
                topLeft = Offset(center.x - radius, center.y - height / 2f),
                size = Size(width, height),
                cornerRadius = CornerRadius(corner),
            )
        }
        ProgressThumb.Circle -> drawCircle(brush, radius, center)
        ProgressThumb.Diamond -> drawPath(
            path = Path().apply {
                moveTo(center.x, center.y - radius)
                lineTo(center.x + radius, center.y)
                lineTo(center.x, center.y + radius)
                lineTo(center.x - radius, center.y)
                close()
            },
            brush = brush,
        )
        ProgressThumb.Triangle -> drawPath(
            path = Path().apply {
                moveTo(center.x, center.y - radius)
                lineTo(center.x + radius, center.y + radius)
                lineTo(center.x - radius, center.y + radius)
                close()
            },
            brush = brush,
        )
    }
}

@Composable
fun WavyProgress(
    progress: Float,
    playing: Boolean,
    modifier: Modifier = Modifier,
    durationMs: Long = 0L,
    onSeek: ((Float) -> Unit)? = null,
    level: () -> Float = { 0f },
    appearance: ProgressAppearance = ProgressAppearance(),
) {
    val thumb = appearance.thumb
    val waveStrength = appearance.activeWaveStrength
    val waveLevel by
        animateFloatAsState(
            targetValue = if (playing) 1f else 0f,
            animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
            label = "wavy-progress-level",
        )
    val wavePhase = remember { mutableFloatStateOf(0f) }
    val displayProgress = remember { mutableFloatStateOf(progress.coerceIn(0f, 1f)) }
    val smoothedLevel = remember { mutableFloatStateOf(0f) }
    val pendingSeekFraction = remember { mutableFloatStateOf(-1f) }
    val pendingSeekStart = remember { mutableLongStateOf(0L) }
    val latestProgress by rememberUpdatedState(progress.coerceIn(0f, 1f))
    val latestDuration by rememberUpdatedState(durationMs)
    val latestLevel by rememberUpdatedState(level)
    val latestWaveStrength by rememberUpdatedState(waveStrength)
    val latestOnSeek by rememberUpdatedState(onSeek)
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    var pressed by remember { mutableStateOf(false) }
    val haptic = rememberClickHaptics()
    val scope = rememberCoroutineScope()
    val seekAnimationToken = remember { intArrayOf(0) }
    val seekTolerance =
        if (durationMs > 0L) {
            (400f / durationMs).coerceIn(0.002f, 0.01f)
        } else {
            0.005f
        }

    LaunchedEffect(playing) {
        if (playing) return@LaunchedEffect
        pendingSeekFraction.floatValue = -1f
        snapshotFlow { latestProgress }.collect { target ->
            if (dragFraction != null) {
                displayProgress.floatValue = target
                return@collect
            }
            val start = displayProgress.floatValue
            if (abs(target - start) <= 0.001f) {
                displayProgress.floatValue = target
            } else {
                animate(
                    initialValue = start,
                    targetValue = target,
                    animationSpec = motionTween(220, easing = FastOutSlowInEasing),
                ) { value, _ ->
                    if (dragFraction == null) displayProgress.floatValue = value
                }
            }
        }
    }
    LaunchedEffect(playing) {
        if (!playing) return@LaunchedEffect
        var previousFrame = 0L
        var lastExternal = -1f
        while (true) {
            withFrameNanos { frameTime ->
                val dt =
                    if (previousFrame == 0L) {
                        0f
                    } else {
                        ((frameTime - previousFrame) / 1_000_000_000f).coerceAtMost(0.05f)
                    }
                previousFrame = frameTime
                if (dt > 0f && latestWaveStrength > 0f) {
                    wavePhase.floatValue = (wavePhase.floatValue + dt * WaveTravelSpeed) % TWO_PI
                    val targetLevel = latestLevel().coerceIn(0f, 1f)
                    smoothedLevel.floatValue +=
                        (targetLevel - smoothedLevel.floatValue) * (1f - exp(-dt * 18f))
                }
                if (dragFraction == null && dt > 0f) {
                    val external = latestProgress
                    val current = displayProgress.floatValue
                    val duration = latestDuration
                    val tolerance =
                        if (duration > 0L) {
                            (400f / duration).coerceIn(0.002f, 0.01f)
                        } else {
                            seekTolerance
                        }
                    val pending = pendingSeekFraction.floatValue
                    if (pending >= 0f) {
                        val elapsed = (frameTime - pendingSeekStart.longValue) / 1_000_000_000f
                        if (abs(external - pending) <= tolerance && elapsed > 0.016f) {
                            displayProgress.floatValue = external
                            pendingSeekFraction.floatValue = -1f
                            lastExternal = external
                        } else if (elapsed > 0.5f) {
                            pendingSeekFraction.floatValue = -1f
                            lastExternal = external
                        } else if (duration > 0L) {
                            displayProgress.floatValue =
                                (pending + elapsed * 1000f / duration).coerceIn(0f, 1f)
                        }
                    } else {
                        val changed = external != lastExternal
                        val jump =
                            if (lastExternal < 0f) {
                                abs(external - current) > tolerance
                            } else {
                                external < lastExternal - tolerance ||
                                    abs(external - current) > tolerance
                            }
                        when {
                            changed && jump ->
                                displayProgress.floatValue =
                                    (current + (external - current) * (1f - exp(-dt * 16f)))
                                        .coerceIn(0f, 1f)
                            abs(external - current) > tolerance && duration > 0L ->
                                displayProgress.floatValue =
                                    (current + (external - current) * (1f - exp(-dt * 16f)))
                                        .coerceIn(0f, 1f)
                            duration > 0L ->
                                displayProgress.floatValue =
                                    (current + dt * 1000f / duration).coerceIn(0f, 1f)
                            changed ->
                                displayProgress.floatValue =
                                    (current + (external - current) * (1f - exp(-dt * 16f)))
                                        .coerceIn(0f, 1f)
                        }
                        if (changed) lastExternal = external
                    }
                }
            }
        }
    }

    val trackColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.22f)
    val activeColor =
        if (MaterialTheme.colorScheme.surfaceContainerHighest.luminance() < 0.5f) {
            MaterialTheme.colorScheme.primary
        } else {
            lerp(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.onSurface, 0.18f)
        }
    val accentGradient =
        LocalThemeGradient.current?.takeIf { GradientArea.Accents in it.gradient.areas }
    val seekModifier =
        if (onSeek != null) {
            Modifier.semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(progress.coerceIn(0f, 1f), 0f..1f)
                setProgress { fraction ->
                    onSeek(fraction.coerceIn(0f, 1f))
                    true
                }
            }.pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    haptic()
                    pressed = true
                    try {
                        val token = ++seekAnimationToken[0]
                        val width = size.width.coerceAtLeast(1)
                        val downFraction = (down.position.x / width).coerceIn(0f, 1f)
                        val startX = down.position.x
                        var dragging = false
                        var lastFraction = downFraction
                        down.consume()
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            val fraction = (change.position.x / width).coerceIn(0f, 1f)
                            if (!dragging && abs(change.position.x - startX) > viewConfiguration.touchSlop) {
                                dragging = true
                            }
                            if (dragging) {
                                lastFraction = fraction
                                dragFraction = fraction
                                displayProgress.floatValue = fraction
                                change.consume()
                            }
                        }
                        pressed = false
                        if (dragging) {
                            if (seekAnimationToken[0] == token) {
                                dragFraction = null
                                pendingSeekFraction.floatValue = lastFraction
                                pendingSeekStart.longValue = System.nanoTime()
                                latestOnSeek?.invoke(lastFraction)
                            }
                        } else {
                            val start = displayProgress.floatValue
                            if (abs(downFraction - start) > 0.001f) {
                                dragFraction = start
                                scope.launch {
                                    animate(
                                        initialValue = start,
                                        targetValue = downFraction,
                                        animationSpec = motionTween(200, easing = FastOutSlowInEasing),
                                    ) { value, _ ->
                                        if (seekAnimationToken[0] == token) {
                                            displayProgress.floatValue = value
                                            dragFraction = value
                                        }
                                    }
                                    if (seekAnimationToken[0] == token) {
                                        pendingSeekFraction.floatValue = downFraction
                                        pendingSeekStart.longValue = System.nanoTime()
                                        dragFraction = null
                                        latestOnSeek?.invoke(downFraction)
                                    }
                                }
                            } else {
                                pendingSeekFraction.floatValue = downFraction
                                pendingSeekStart.longValue = System.nanoTime()
                                dragFraction = null
                                latestOnSeek?.invoke(downFraction)
                            }
                        }
                    } finally {
                        pressed = false
                    }
                }
            }
        } else {
            Modifier
        }
    val handleWidthDp by
        animateDpAsState(
            targetValue = if (pressed) 2.dp else 4.dp,
            animationSpec =
                motionSpring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = 900f,
                ),
            label = "wavy-progress-thumb",
        )

    Canvas(modifier.fillMaxWidth().height(20.dp).then(seekModifier)) {
        val shownProgress = (dragFraction ?: displayProgress.floatValue).coerceIn(0f, 1f)
        val centerY = size.height / 2f
        val trackThickness = appearance.thicknessDp.dp.toPx()
        val shapeWidth = if (pressed) 10.dp.toPx() else 12.dp.toPx()
        val customWidth = appearance.customThumb.widthDp.dp.toPx() * if (pressed) pressTarget(0.85f) else 1f
        val handleWidth = thumb.width(handleWidthDp.toPx(), shapeWidth, customWidth).coerceAtMost(size.width)
        val handleHalf = handleWidth / 2f
        val handleGap = 3.dp.toPx()
        val thumbCenter = size.width * shownProgress
        val showHandle = appearance.showThumb && (onSeek != null || thumbCenter > 0f)
        val handleCenter =
            if (showHandle && onSeek != null) {
                thumbCenter.coerceIn(handleHalf, size.width - handleHalf)
            } else {
                thumbCenter
            }
        val activeEnd = if (showHandle) (handleCenter - handleHalf - handleGap).coerceAtLeast(0f) else thumbCenter
        val inactiveStart =
            if (!showHandle) {
                thumbCenter
            } else {
                (handleCenter + handleHalf + handleGap).coerceAtMost(size.width)
            }
        val activeBrush =
            accentGradient?.let { active ->
                val shift =
                    active.shiftPhase?.value?.let { phase ->
                        sin(phase * 2.0 * PI).toFloat() * active.shiftAmplitude
                    } ?: 0f
                customGradientBrush(
                    gradient = active.gradient,
                    baseColor = activeColor,
                    size = size,
                    shiftFraction = shift,
                    adaptToBaseLuminance = true,
                )
            } ?: SolidColor(activeColor)
        val dashLength = 9.dp.toPx()
        val dashGap = trackThickness + 3.dp.toPx()
        val segmented = appearance.track == ProgressTrack.Segmented

        if (inactiveStart < size.width) {
            drawLine(
                color = trackColor,
                start = Offset(inactiveStart, centerY),
                end = Offset(size.width, centerY),
                strokeWidth = trackThickness,
                cap = StrokeCap.Round,
                pathEffect = if (segmented) PathEffect.dashPathEffect(floatArrayOf(dashLength, dashGap), inactiveStart) else null,
            )
        }
        if (showHandle) {
            drawProgressThumb(
                thumb = thumb,
                brush = activeBrush,
                center = Offset(handleCenter, centerY),
                barWidth = handleWidthDp.toPx(),
                shapeWidth = shapeWidth,
                customThumb = appearance.customThumb,
                customWidth = customWidth,
            )
        }
        if (activeEnd <= 0f) return@Canvas

        val wavelength = appearance.wavelengthDp.dp.toPx()
        val envelope = ((activeEnd - 10.dp.toPx()) / wavelength).coerceIn(0f, 1f)
        val boost = 0.62f + 0.38f * smoothedLevel.floatValue
        val amplitude = 1.9.dp.toPx() * waveLevel * envelope * boost * waveStrength
        if (amplitude < 0.05f) {
            drawLine(
                brush = activeBrush,
                start = Offset(0f, centerY),
                end = Offset(activeEnd, centerY),
                strokeWidth = trackThickness,
                cap = StrokeCap.Round,
                pathEffect = if (segmented) PathEffect.dashPathEffect(floatArrayOf(dashLength, dashGap), 0f) else null,
            )
        } else {
            val phase = wavePhase.floatValue
            val path = Path()
            path.moveTo(0f, centerY)
            val step = 0.75.dp.toPx()
            var x = 0f
            while (x < activeEnd) {
                val angle = (x / wavelength) * TWO_PI - phase
                path.lineTo(x, centerY + sin(angle) * amplitude)
                x += step
            }
            val lastAngle = (activeEnd / wavelength) * TWO_PI - phase
            path.lineTo(activeEnd, centerY + sin(lastAngle) * amplitude)
            val strokeStyle =
                Stroke(
                    width = trackThickness,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                )
            drawPath(path = path, brush = activeBrush, style = strokeStyle)
        }
    }
}
