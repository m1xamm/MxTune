package mxtune.app.ui.playlists

import android.os.SystemClock
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.roundToInt

private const val Step = 360f / 12
private const val DegreesPerRadian = 57.29578f

internal class PlaylistSpinner(private val scope: CoroutineScope, private val tick: () -> Unit) {
    var angle by mutableFloatStateOf(0f)
        private set
    private var motion: Job? = null
    private var lastTick = 0L

    fun stop() {
        motion?.cancel()
    }

    fun start(spec: AnimationSpec<Float>) {
        stop()
        motion = scope.launch {
            animate(angle, angle + Step, animationSpec = spec) { value, _ -> angle = value }
        }
    }

    fun rotateTo(value: Float) {
        if ((angle / Step).roundToInt() != (value / Step).roundToInt()) {
            val now = SystemClock.uptimeMillis()
            if (now - lastTick >= 45) {
                tick()
                lastTick = now
            }
        }
        angle = value
    }

    fun fling(velocity: Float) {
        if (!velocity.isFinite() || abs(velocity) < 18f) return
        stop()
        motion = scope.launch {
            AnimationState(angle, velocity.coerceIn(-1440f, 1440f)).animateDecay(
                exponentialDecay(frictionMultiplier = 0.65f, absVelocityThreshold = 5f),
            ) { rotateTo(value) }
        }
    }
}

internal fun Modifier.spinPlaylistShape(spinner: PlaylistSpinner): Modifier = pointerInput(spinner) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        val center = Offset(size.width / 2f, size.height / 2f)
        val origin = down.position - center
        val radius = origin.getDistance()
        if (radius !in center.x * 0.75f..center.x) return@awaitEachGesture
        spinner.stop()
        val tracker = VelocityTracker()
        tracker.addPosition(down.uptimeMillis, Offset(spinner.angle, 0f))
        var previous = origin
        var dragging = false
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val change = event.changes.singleOrNull() ?: break
            if (change.id != down.id || change.isConsumed) break
            if (!change.pressed) {
                if (dragging) {
                    change.consume()
                    tracker.addPosition(change.uptimeMillis, Offset(spinner.angle, 0f))
                    spinner.fling(tracker.calculateVelocity().x)
                }
                break
            }
            val current = change.position - center
            if (!dragging) {
                if ((current - origin).getDistance() < viewConfiguration.touchSlop) continue
                if (abs(origin.cross(current)) < abs(origin.dot(current - origin))) break
                dragging = true
            }
            change.consume()
            if (current.getDistance() < center.x * 0.25f) break
            val delta = atan2(previous.cross(current), previous.dot(current)) * DegreesPerRadian
            spinner.rotateTo(spinner.angle + delta)
            tracker.addPosition(change.uptimeMillis, Offset(spinner.angle, 0f))
            previous = current
        }
    }
}

private fun Offset.cross(other: Offset) = x * other.y - y * other.x
private fun Offset.dot(other: Offset) = x * other.x + y * other.y
