@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package mxtune.app.ui.nav

import mxtune.app.theme.pressTarget
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import mxtune.app.theme.motionTween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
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
internal const val MiniUndoDuration = 5000L
internal val MiniExpandedHeight = 64.dp
private val MiniTouchHeight = 48.dp
private val MiniPadding = 8.dp
private val MiniGap = 8.dp
private val MiniCoverSize = 40.dp
private val MiniRingSize = 40.dp
private val MiniPlayIconSize = 24.dp
internal val MiniWidth = MiniPadding * 2 + MiniCoverSize + MiniGap + MiniRingSize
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
    gestures: MiniGestures = MiniGestures(),
    feedback: MiniGestureFeedback = remember { MiniGestureFeedback() },
    gestureTarget: Any? = null,
    favorite: Boolean = false,
    onFavorite: (() -> Unit)? = null,
    undoUntil: Long = 0L,
    onUndo: () -> Unit = {},
) {
    val openLabel = stringResource(R.string.mini_open)
    val hideLabel = stringResource(R.string.mini_hide)
    val previousLabel = stringResource(R.string.action_previous)
    val nextLabel = stringResource(R.string.action_next)
    val vibrateClick = rememberClickHaptics()
    val vibrateTick = rememberTickHaptics()
    val currentOpenDrag by rememberUpdatedState(onOpenDrag)
    val currentEndOpen by rememberUpdatedState(onOpenDragEnd)
    val actions = mapOf(
        MiniAction.Open to onOpen,
        MiniAction.Hide to onClose,
        MiniAction.Previous to onPrevious,
        MiniAction.Next to onNext,
        MiniAction.PlayPause to onPlayPause,
        MiniAction.Favorite to onFavorite,
    )
    val currentActions by rememberUpdatedState(actions)
    val undoing = undoUntil > 0L
    val currentUndoing by rememberUpdatedState(undoing)
    val swipe = if (preview) Modifier else Modifier.miniInput(
        settings = gestures,
        feedback = feedback,
        returnSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        target = gestureTarget,
        canOpenDrag = onOpenDrag != null,
        available = { !currentUndoing && currentActions[it] != null },
        perform = { currentActions[it]?.invoke() },
        openDrag = { currentOpenDrag?.invoke(it) },
        endOpen = { currentEndOpen(it) },
        tick = vibrateTick,
        click = vibrateClick,
    )
    val tapTarget = if (preview) Modifier else Modifier.miniTapTarget(feedback)
    val insideHint = if (gestures.inside) feedback.hint else null
    val contentVisibility by animateFloatAsState(
        targetValue = if (insideHint == null && !undoing) 1f else 0f,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "mini-controls-visibility",
    )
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
                        translationX = feedback.offset.x
                        translationY = feedback.offset.y
                        val hint = feedback.hint
                        alpha = when {
                            replacedByMorph() -> 0f
                            hint?.action == MiniAction.Hide -> 1f - 0.25f * hint.fraction
                            else -> 1f
                        }
                    }
                    .then(if (glassShape == null) Modifier else Modifier.navbarGlass(hazeState, appearance, glassShape))
                    .then(if (preview || undoing) Modifier else Modifier.semantics {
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
            if (!undoing || contentVisibility > 0f) Row(
                modifier = Modifier.fillMaxWidth().height(MiniHeight).padding(horizontal = MiniPadding)
                    .then(if (undoing) Modifier.clearAndSetSemantics {} else Modifier)
                    .graphicsLayer {
                        alpha = contentVisibility
                        scaleX = 0.9f + 0.1f * contentVisibility
                        scaleY = scaleX
                    },
                horizontalArrangement = Arrangement.spacedBy(MiniGap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MiniCover(
                    label = openLabel,
                    art = art,
                    onBounds = onCoverBounds,
                    modifier = tapTarget,
                    vibrate = gestures.vibrate,
                    onClick = onOpen,
                )
                AnimatedVisibility(
                    visible = expanded,
                    modifier = Modifier.weight(1f, fill = false),
                    enter = fadeIn(),
                    exit = fadeOut(),
                ) {
                    Column(
                        Modifier.fillMaxWidth().heightIn(min = MiniTouchHeight).then(tapTarget)
                            .clickable(onClickLabel = openLabel, onClick = onOpen),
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
                    MiniSkipButton(expanded, R.drawable.ic_skip_previous, R.string.action_previous, onPrevious, preview, gestures.vibrate)
                    MiniPlayButton(
                        isPlaying = isPlaying,
                        loading = loading,
                        progress = progress,
                        expanded = expanded,
                        preview = preview,
                        vibrate = gestures.vibrate,
                        onClick = onPlayPause,
                    )
                    MiniSkipButton(expanded, R.drawable.ic_skip_next, R.string.action_next, onNext, preview, gestures.vibrate)
                }
            }
            if (gestures.inside) {
                MiniGestureHint(insideHint, gestures, isPlaying, favorite, expanded && gestures.text)
            }
            AnimatedVisibility(
                visible = undoing,
                enter = fadeIn(MaterialTheme.motionScheme.fastEffectsSpec()) +
                    androidx.compose.animation.scaleIn(MaterialTheme.motionScheme.fastSpatialSpec(), initialScale = 0.82f),
                exit = fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()),
            ) {
                MiniUndo(undoUntil, expanded, onUndo)
            }
        }
    }
}

@Composable
private fun MiniUndo(until: Long, expanded: Boolean, onUndo: () -> Unit) {
    val label = stringResource(R.string.queue_undo)
    val interaction = remember { MutableInteractionSource() }
    val remaining = remember { mutableFloatStateOf(1f) }
    LaunchedEffect(until) {
        if (until == 0L) return@LaunchedEffect
        do {
            remaining.floatValue = ((until - android.os.SystemClock.elapsedRealtime()) / MiniUndoDuration.toFloat()).coerceIn(0f, 1f)
            withFrameNanos { }
        } while (remaining.floatValue > 0f)
    }
    Row(
        Modifier.fillMaxSize().clip(CircleShape)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, enabled = until != 0L, onClick = onUndo),
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(MiniRingSize), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(
                progress = { remaining.floatValue },
                modifier = Modifier.fillMaxSize().clearAndSetSemantics {},
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                strokeWidth = 4.dp,
            )
            Icon(painterResource(R.drawable.ic_undo), if (expanded) null else label,
                Modifier.size(24.dp), tint = MaterialTheme.colorScheme.onSurface)
        }
        if (expanded) Text(label, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun MiniSkipButton(visible: Boolean, icon: Int, label: Int, action: (() -> Unit)?, preview: Boolean, vibrate: Boolean) {
    AnimatedVisibility(
        visible = visible,
        enter = (if (preview) expandHorizontally(motionTween(PreviewTrackMotionMillis, easing = FastOutSlowInEasing))
            else expandHorizontally()) + fadeIn(),
        exit = (if (preview) shrinkHorizontally(motionTween(PreviewTrackMotionMillis, easing = FastOutSlowInEasing))
            else shrinkHorizontally()) + fadeOut(),
    ) {
        val interaction = remember { MutableInteractionSource() }
        if (vibrate) PressHaptics(interaction)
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
    modifier: Modifier,
    vibrate: Boolean,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    if (vibrate) PressHaptics(interactionSource)
    val scale by
        animateFloatAsState(
            targetValue = if (pressed) pressTarget(0.92f) else 1f,
            animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
            label = "mini-cover-press",
        )
    Box(
        modifier =
            modifier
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
    vibrate: Boolean,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val touchWidth by animateDpAsState(
        targetValue = if (expanded) MiniTouchHeight else MiniRingSize,
        animationSpec = if (preview) motionTween(PreviewTrackMotionMillis, easing = FastOutSlowInEasing)
            else MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "mini-play-width",
    )
    if (vibrate) PressHaptics(interactionSource)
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
    val playLabel = stringResource(if (isPlaying) R.string.action_pause else R.string.action_play)
    Box(
        modifier =
            Modifier
                .width(touchWidth)
                .height(MiniTouchHeight)
                .semantics { contentDescription = playLabel }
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
            Crossfade(
                targetState = isPlaying,
                animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
                label = "mini-play-icon",
            ) { playing ->
                Icon(
                    painter = painterResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play_arrow),
                    contentDescription = null,
                    modifier = Modifier.size(MiniPlayIconSize),
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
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
