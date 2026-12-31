package mxtune.app.ui.settings

import android.os.SystemClock
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateTo
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.floor
import kotlin.math.round
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import mxtune.app.R
import mxtune.app.theme.Effects
import mxtune.app.theme.pressTarget

private const val DegreesPerRadian = 57.29578f

internal class LogoDrag(private val start: Offset, private val radius: Float) {
    private val hub = radius * 0.25f
    private var previous = start
    private var rotation = 0f
    private var axis: Offset? = null

    fun move(next: Offset): Float {
        if (start.getDistance() < hub) {
            val delta = next - start
            val direction = axis ?: if (abs(delta.x) > abs(delta.y)) Offset(1f, 0f) else Offset(0f, -1f)
            axis = direction
            return (delta.x * direction.x + delta.y * direction.y) / radius * DegreesPerRadian
        }
        val cross = previous.x * next.y - previous.y * next.x
        val dot = previous.x * next.x + previous.y * next.y
        val nearCenter = minOf(previous.getDistance(), next.getDistance()) < hub ||
            (dot < 0f && abs(cross) < hub * (next - previous).getDistance())
        val radians = atan2(cross, if (nearCenter) maxOf(dot, hub * hub) else dot)
        previous = next
        rotation += radians * DegreesPerRadian
        return rotation
    }
}

internal fun logoFlingSpeed(swipe: Float, coast: Float, durationMs: Long): Float {
    if (!swipe.isFinite() || abs(swipe) < 45f) return 0f
    val retained = if (swipe * coast > 0f) coast * (1f - durationMs / 400f).coerceIn(0f, 1f) else 0f
    return (swipe + retained).coerceIn(-1800f, 1800f)
}

@Composable
internal fun SpinningAppLogo() {
    val motion = Effects.motion
    val view = LocalView.current
    var angle by remember { mutableFloatStateOf(0f) }
    var held by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        if (held) pressTarget(0.94f) else 1f, MaterialTheme.motionScheme.fastSpatialSpec(),
    )
    Box(
        modifier = Modifier.size(96.dp)
            .pointerInput(motion, view) {
                coroutineScope {
                    val durationScale = coroutineContext[MotionDurationScale]
                    val radius = minOf(size.width, size.height) / 2f
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val decay = exponentialDecay<Float>(frictionMultiplier = 0.24f, absVelocityThreshold = 10f)
                    var spinning: Job? = null
                    var speed = 0f
                    var lastTick = 0L
                    fun rotate(previous: Float, next: Float) {
                        angle = next % 360f
                        if (floor(previous / 45f) == floor(next / 45f)) return
                        val now = SystemClock.uptimeMillis()
                        if (now - lastTick >= 65L) {
                            lastTick = now
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        }
                    }
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val start = down.position - center
                        if (start.getDistance() > radius) return@awaitEachGesture
                        val coast = speed
                        spinning?.cancel()
                        speed = 0f
                        held = true
                        down.consume()
                        val tracker = VelocityTracker()
                        tracker.addPosition(down.uptimeMillis, Offset.Zero)
                        val initial = angle
                        val drag = LogoDrag(start, radius)
                        var lastTime = down.uptimeMillis
                        var dragged = false
                        var previousAngle = initial
                        var velocity = 0f
                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.singleOrNull() ?: break
                                if (change.id != down.id || change.isConsumed) break
                                if (!change.pressed) {
                                    change.consume()
                                    if (dragged && change.uptimeMillis - lastTime <= 80L) {
                                        velocity = logoFlingSpeed(
                                            tracker.calculateVelocity().x, coast, change.uptimeMillis - down.uptimeMillis,
                                        )
                                    }
                                    break
                                }
                                val next = change.position - center
                                change.consume()
                                if (!dragged && (next - start).getDistance() < viewConfiguration.touchSlop) continue
                                dragged = true
                                val rotation = drag.move(next)
                                val nextAngle = initial + rotation
                                rotate(previousAngle, nextAngle)
                                previousAngle = nextAngle
                                lastTime = change.uptimeMillis
                                tracker.addPosition(lastTime, Offset(rotation, 0f))
                            }
                        } finally {
                            held = false
                        }
                        if (!motion.enabled || durationScale?.scaleFactor == 0f) {
                            angle = 0f
                        } else if (velocity != 0f || angle != 0f) {
                            spinning = launch {
                                if (velocity != 0f) {
                                    var previous = angle
                                    AnimationState(previous, velocity).animateDecay(decay) {
                                        rotate(previous, value)
                                        previous = value
                                        speed = this.velocity
                                    }
                                }
                                speed = 0f
                                val target = round(angle / 360f) * 360f
                                AnimationState(angle).animateTo(
                                    target, motion.timed(230, 0, FastOutSlowInEasing),
                                ) { angle = value }
                                angle = 0f
                            }
                        }
                    }
                }
            }
            .graphicsLayer {
                rotationZ = angle
                scaleX = scale
                scaleY = scale
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.requiredSize(144.dp), MaterialTheme.colorScheme.primary)
        Icon(painterResource(R.drawable.ic_stat_mxtune), null, Modifier.size(56.dp), MaterialTheme.colorScheme.onPrimary)
    }
}
