@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package mxtune.app.ui.nav

import mxtune.app.theme.pressTarget
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import mxtune.app.theme.motionTween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import mxtune.app.R
import mxtune.app.ui.PressHaptics
import mxtune.app.ui.rememberClickHaptics
import mxtune.app.ui.rememberTickHaptics
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

internal val MiniHeight = 56.dp
internal val MiniExpandedHeight = 64.dp
private val MiniTouchHeight = 48.dp
private val MiniPadding = 8.dp
private val MiniGap = 8.dp
private val MiniCoverSize = 40.dp
private val MiniRingSize = 40.dp
private val MiniPlayIconSize = 24.dp
internal val MiniWidth = MiniPadding * 2 + MiniCoverSize + MiniGap + MiniRingSize
private val MiniSwipeDistance = 32.dp
private val MiniFlingDistance = 14.dp
private val MiniFlingVelocity = 650.dp
private val MiniSwipeShift = 14.dp
private val MiniWaveAmplitude = 1.4.dp
private const val MiniWaveCycles = 8
private const val TWO_PI = (2.0 * PI).toFloat()
private val MiniWaveTravelSpeed = TWO_PI

@Composable
internal fun MxMiniPlayer(
    hazeState: HazeState,
    isPlaying: Boolean,
    loading: Boolean,
    progress: Float,
    art: @Composable () -> Unit,
    onBounds: (Rect) -> Unit,
    onCoverBounds: (Rect) -> Unit,
    onOpen: () -> Unit,
    onPlayPause: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    expanded: Boolean = false,
    title: String = "",
    artist: String = "",
    onPrevious: (() -> Unit)? = null,
    onNext: (() -> Unit)? = null,
    preview: Boolean = false,
    appearance: NavbarAppearance = NavbarAppearance(),
    glassShape: Shape? = CircleShape,
    replacedByMorph: () -> Boolean = { false },
    onOpenDrag: ((Float) -> Unit)? = null,
    onOpenDragEnd: (Boolean) -> Unit = {},
) {
    val openLabel = stringResource(R.string.mini_open)
    val hideLabel = stringResource(R.string.mini_hide)
    val previousLabel = stringResource(R.string.action_previous)
    val nextLabel = stringResource(R.string.action_next)
    val vibrateClick = rememberClickHaptics()
    val vibrateTick = rememberTickHaptics()
    val scope = rememberCoroutineScope()
    val currentOnOpen by rememberUpdatedState(onOpen)
    val currentOnOpenDrag by rememberUpdatedState(onOpenDrag)
    val currentOnOpenDragEnd by rememberUpdatedState(onOpenDragEnd)
    val currentOnClose by rememberUpdatedState(onClose)
    val currentOnPrevious by rememberUpdatedState(onPrevious)
    val currentOnNext by rememberUpdatedState(onNext)
    val returnSpec = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    val shiftLimitPx = with(LocalDensity.current) { MiniSwipeShift.toPx() }
    val swipeDistancePx = with(LocalDensity.current) { MiniSwipeDistance.toPx() }
    var swipeOffset by remember { mutableStateOf(Offset.Zero) }
    val swipe = if (preview) Modifier else Modifier.pointerInput(swipeDistancePx, returnSpec) {
        val flingDistance = MiniFlingDistance.toPx()
        val flingVelocity = MiniFlingVelocity.toPx()
        val tracker = VelocityTracker()
        var settle: Job? = null
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            var horizontal = false
            var distance = 0f
            val slop = awaitTouchSlopOrCancellation(down.id) { change, over ->
                horizontal = abs(over.x) > abs(over.y)
                if (!horizontal || currentOnPrevious != null || currentOnNext != null) {
                    distance = if (horizontal) over.x else over.y
                    change.consume()
                }
            } ?: return@awaitEachGesture

            settle?.cancel()
            tracker.resetTracking()
            val openingDrag = !horizontal && distance < 0f && currentOnOpenDrag != null
            var armed = false
            fun updateSwipe() {
                swipeOffset = when {
                    openingDrag -> Offset.Zero
                    horizontal -> Offset(distance, 0f)
                    else -> Offset(0f, distance)
                }
                if (openingDrag) currentOnOpenDrag?.invoke((-distance).coerceAtLeast(0f))
                val available = !horizontal || if (distance < 0f) currentOnNext != null else currentOnPrevious != null
                val reached = available && (!openingDrag || distance < 0f) && abs(distance) >= swipeDistancePx
                if (reached && !armed) vibrateTick()
                armed = reached
            }
            updateSwipe()
            tracker.addPosition(slop.uptimeMillis, if (horizontal) Offset(distance, 0f) else Offset(0f, distance))
            val released = try {
                drag(slop.id) { change ->
                    val delta = change.positionChange()
                    distance += if (horizontal) delta.x else delta.y
                    updateSwipe()
                    tracker.addPosition(
                        change.uptimeMillis,
                        if (horizontal) Offset(distance, 0f) else Offset(0f, distance),
                    )
                    change.consume()
                }
            } catch (cancelled: CancellationException) {
                if (openingDrag) currentOnOpenDragEnd(false)
                throw cancelled
            }
            currentEvent.changes.firstOrNull { it.id == slop.id }?.let { up ->
                tracker.addPosition(up.uptimeMillis, if (horizontal) Offset(distance, 0f) else Offset(0f, distance))
            }
            val velocity = tracker.calculateVelocity()
            val speed = if (horizontal) velocity.x else velocity.y
            val commit = released && (
                armed || (abs(distance) >= flingDistance && abs(speed) >= flingVelocity && distance * speed > 0f)
            )
            if (openingDrag) {
                val open = commit && distance < 0f
                if (open) vibrateClick()
                currentOnOpenDragEnd(open)
                return@awaitEachGesture
            }
            val action = if (!commit) null else when {
                horizontal && distance < 0f -> currentOnNext
                horizontal -> currentOnPrevious
                distance < 0f -> currentOnOpen
                else -> currentOnClose
            }
            if (action != null) {
                vibrateClick()
                action()
            }
            val start = swipeOffset
            val hidesPlayer = action != null && !horizontal && distance > 0f
            if (!hidesPlayer) {
                settle = scope.launch {
                    animate(1f, 0f, animationSpec = returnSpec) { remaining, _ ->
                        swipeOffset = start * remaining
                    }
                }
            }
        }
    }
    Box(
        modifier =
            modifier
                .width(MiniWidth)
                .height(MiniHeight)
                .onGloballyPositioned { onBounds(it.boundsInRoot()) }
                .then(swipe),
    ) {
        Box(
            modifier =
                Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        translationX = (swipeOffset.x * 0.35f).coerceIn(-shiftLimitPx, shiftLimitPx)
                        translationY = (swipeOffset.y * 0.4f).coerceIn(0f, shiftLimitPx)
                        val dismissFraction = (swipeOffset.y / swipeDistancePx).coerceIn(0f, 1f)
                        alpha = if (replacedByMorph()) {
                            0f
                        } else {
                            1f - 0.25f * dismissFraction
                        }
                    }
                    .then(if (glassShape == null) Modifier else Modifier.navbarGlass(hazeState, appearance, glassShape))
                    .then(if (preview) Modifier else Modifier.semantics {
                        customActions = buildList {
                            if (!expanded) {
                                onPrevious?.let { previous ->
                                    add(CustomAccessibilityAction(previousLabel) {
                                        previous()
                                        true
                                    })
                                }
                                onNext?.let { next ->
                                    add(CustomAccessibilityAction(nextLabel) {
                                        next()
                                        true
                                    })
                                }
                            }
                            add(CustomAccessibilityAction(hideLabel) {
                                onClose()
                                true
                            })
                        }
                    }),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().height(MiniHeight).padding(horizontal = MiniPadding),
                horizontalArrangement = Arrangement.spacedBy(MiniGap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MiniCover(
                    label = openLabel,
                    art = art,
                    onBounds = onCoverBounds,
                    onClick = onOpen,
                )
                AnimatedVisibility(
                    visible = expanded,
                    modifier = Modifier.weight(1f, fill = false),
                    enter = fadeIn(),
                    exit = fadeOut(),
                ) {
                    Column(
                        Modifier.fillMaxWidth().heightIn(min = MiniTouchHeight).clickable(onClickLabel = openLabel, onClick = onOpen),
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            title,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            artist,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MiniSkipButton(expanded, R.drawable.ic_skip_previous, R.string.action_previous, onPrevious, preview)
                    MiniPlayButton(
                        isPlaying = isPlaying,
                        loading = loading,
                        progress = progress,
                        expanded = expanded,
                        preview = preview,
                        onClick = onPlayPause,
                    )
                    MiniSkipButton(expanded, R.drawable.ic_skip_next, R.string.action_next, onNext, preview)
                }
            }
        }
    }
}

@Composable
private fun MiniSkipButton(visible: Boolean, icon: Int, label: Int, action: (() -> Unit)?, preview: Boolean) {
    AnimatedVisibility(
        visible = visible,
        enter = (if (preview) expandHorizontally(motionTween(PreviewTrackMotionMillis, easing = FastOutSlowInEasing))
            else expandHorizontally()) + fadeIn(),
        exit = (if (preview) shrinkHorizontally(motionTween(PreviewTrackMotionMillis, easing = FastOutSlowInEasing))
            else shrinkHorizontally()) + fadeOut(),
    ) {
        val interaction = remember { MutableInteractionSource() }
        PressHaptics(interaction)
        IconButton(
            onClick = { action?.invoke() },
            enabled = action != null,
            modifier = Modifier.size(MiniTouchHeight),
            interactionSource = interaction,
        ) {
            Icon(
                painter = painterResource(icon),
                contentDescription = stringResource(label),
                modifier = Modifier.size(MiniPlayIconSize),
                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = if (action == null) 0.38f else 1f),
            )
        }
    }
}

@Composable
private fun MiniCover(
    label: String,
    art: @Composable () -> Unit,
    onBounds: (Rect) -> Unit,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    PressHaptics(interactionSource)
    val scale by
        animateFloatAsState(
            targetValue = if (pressed) pressTarget(0.92f) else 1f,
            animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
            label = "mini-cover-press",
        )
    Box(
        modifier =
            Modifier
                .width(MiniCoverSize)
                .height(MiniTouchHeight)
                .semantics { contentDescription = label }
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClickLabel = label,
                    onClick = onClick,
                ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier =
                Modifier
                    .size(MiniCoverSize)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    }
                    .clip(CircleShape)
                    .onGloballyPositioned { onBounds(it.boundsInRoot()) },
        ) {
            art()
        }
    }
}

@Composable
private fun MiniPlayButton(
    isPlaying: Boolean,
    loading: Boolean,
    progress: Float,
    expanded: Boolean,
    preview: Boolean,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val touchWidth by animateDpAsState(
        targetValue = if (expanded) MiniTouchHeight else MiniRingSize,
        animationSpec = if (preview) motionTween(PreviewTrackMotionMillis, easing = FastOutSlowInEasing)
            else MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "mini-play-width",
    )
    PressHaptics(interactionSource)
    val pressScale by
        animateFloatAsState(
            targetValue = if (pressed) pressTarget(0.86f) else 1f,
            animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
            label = "mini-play-press",
        )
    val waveLevel by
        animateFloatAsState(
            targetValue = if (isPlaying) 1f else 0f,
            animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
            label = "mini-wave-level",
        )
    val wavePhase = remember { mutableFloatStateOf(0f) }
    val displayProgress = remember { mutableFloatStateOf(progress.coerceIn(0f, 1f)) }
    val latestProgress by rememberUpdatedState(progress.coerceIn(0f, 1f))
    LaunchedEffect(progress, isPlaying) {
        if (!isPlaying) displayProgress.floatValue = progress.coerceIn(0f, 1f)
    }
    LaunchedEffect(isPlaying) {
        if (!isPlaying) return@LaunchedEffect
        var previousFrame = 0L
        while (true) {
            withFrameNanos { frameTime ->
                val dt =
                    if (previousFrame == 0L) {
                        0f
                    } else {
                        ((frameTime - previousFrame) / 1_000_000_000f).coerceAtMost(0.05f)
                    }
                previousFrame = frameTime
                wavePhase.floatValue =
                    (wavePhase.floatValue + dt * MiniWaveTravelSpeed) % TWO_PI
                if (dt > 0f) {
                    val external = latestProgress
                    val current = displayProgress.floatValue
                    displayProgress.floatValue =
                        if (abs(external - current) > 0.08f) {
                            external
                        } else {
                            (current + (external - current) * (1f - exp(-dt * 16f)))
                                .coerceIn(0f, 1f)
                        }
                }
            }
        }
    }
    val activeColor = MaterialTheme.colorScheme.primary
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val activePath = remember { Path() }
    val trackPath = remember { Path() }
    val iconAnimation = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    val iconScale = remember { Animatable(1f) }
    var previousPlaying by remember { mutableStateOf(isPlaying) }
    LaunchedEffect(isPlaying) {
        if (isPlaying != previousPlaying) {
            previousPlaying = isPlaying
            iconScale.snapTo(0.6f)
            iconScale.animateTo(1f, iconAnimation)
        }
    }
    val playLabel = stringResource(if (isPlaying) R.string.action_pause else R.string.action_play)
    Box(
        modifier =
            Modifier
                .width(touchWidth)
                .height(MiniTouchHeight)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClickLabel = playLabel,
                    onClick = onClick,
                ),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(MiniRingSize), contentAlignment = Alignment.Center) {
            if (loading) {
                CircularWavyProgressIndicator(
                    modifier = Modifier.size(MiniRingSize),
                    color = activeColor,
                    trackColor = trackColor,
                )
            } else {
                Canvas(Modifier.fillMaxSize()) {
                    val shownProgress = displayProgress.floatValue.coerceIn(0f, 1f)
                    val strokeWidth = 4.dp.toPx()
                    val maxAmplitude = MiniWaveAmplitude.toPx()
                    val radius = (minOf(size.width, size.height) - strokeWidth) / 2f - maxAmplitude
                    val stroke =
                        Stroke(
                            width = strokeWidth,
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round,
                        )
                    val gapDegrees =
                        (strokeWidth + 4.dp.toPx()) / (2f * PI.toFloat() * radius) * 360f
                    val center = size.center
                    if (shownProgress > 0.001f) {
                        val sweep = shownProgress * 360f
                        activePath.waveArc(
                            center = center,
                            radius = radius,
                            amplitude = maxAmplitude * waveLevel,
                            startDegrees = 270f,
                            sweepDegrees = sweep,
                            phase = wavePhase.floatValue,
                        )
                        drawPath(activePath, activeColor, style = stroke)
                        val trackSweep = 360f - sweep - gapDegrees * 2f
                        if (trackSweep > 1f) {
                            trackPath.waveArc(
                                center = center,
                                radius = radius,
                                amplitude = 0f,
                                startDegrees = 270f + sweep + gapDegrees,
                                sweepDegrees = trackSweep,
                                phase = 0f,
                            )
                            drawPath(trackPath, trackColor, style = stroke)
                        }
                    } else {
                        trackPath.waveArc(
                            center = center,
                            radius = radius,
                            amplitude = 0f,
                            startDegrees = 270f + gapDegrees,
                            sweepDegrees = 360f - gapDegrees * 2f,
                            phase = 0f,
                        )
                        drawPath(trackPath, trackColor, style = stroke)
                    }
                }
            }
            Icon(
                painter =
                    painterResource(
                        if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play_arrow,
                    ),
                contentDescription = playLabel,
                modifier =
                    Modifier
                        .size(MiniPlayIconSize)
                        .graphicsLayer {
                            scaleX = pressScale * iconScale.value
                            scaleY = pressScale * iconScale.value
                        },
                tint = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

private fun Path.waveArc(
    center: Offset,
    radius: Float,
    amplitude: Float,
    startDegrees: Float,
    sweepDegrees: Float,
    phase: Float,
) {
    rewind()
    val steps = maxOf(2, ceil(abs(sweepDegrees) / 2f).toInt())
    for (i in 0..steps) {
        val angle = startDegrees + sweepDegrees * (i.toFloat() / steps)
        val radians = angle * PI.toFloat() / 180f
        val r = radius + sin(radians * MiniWaveCycles - phase) * amplitude
        val x = center.x + cos(radians) * r
        val y = center.y + sin(radians) * r
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
}
