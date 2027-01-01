package mxtune.app.ui.nav

import android.os.SystemClock
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animate
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal data class MiniHint(
    val action: MiniAction,
    val fraction: Float,
    val swipe: MiniGesture? = null,
)

internal class MiniGestureFeedback {
    private var shown by mutableStateOf<MiniHint?>(null)
    var hint: MiniHint?
        get() = shown
        set(value) {
            shown = value?.takeUnless { it.action == MiniAction.Open }
        }
    var lastSwipe: MiniGesture? = null
    var offset by mutableStateOf(Offset.Zero)
    var tapTime = -1L
}

internal fun Modifier.miniTapTarget(feedback: MiniGestureFeedback) = pointerInput(feedback) {
    awaitEachGesture {
        feedback.tapTime = awaitFirstDown(false, PointerEventPass.Initial).uptimeMillis
    }
}

internal fun Modifier.miniInput(
    settings: MiniGestures,
    feedback: MiniGestureFeedback,
    returnSpec: FiniteAnimationSpec<Float>,
    target: Any?,
    canOpenDrag: Boolean,
    available: (MiniAction) -> Boolean,
    perform: (MiniAction) -> Unit,
    openDrag: (Float) -> Unit,
    endOpen: (Boolean) -> Unit,
    tick: () -> Unit,
    click: () -> Unit,
) = pointerInput(settings, feedback, target, canOpenDrag, returnSpec) {
    coroutineScope {
        var single: Job? = null
        var settle: Job? = null
        var lastUp = -1L
        var opening = false
        val double = settings[MiniGesture.DoubleTap]
        val hold = settings[MiniGesture.Hold]
        val tracker = VelocityTracker()
        try {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val tapTarget = feedback.tapTime == down.uptimeMillis
                val hasDouble = tapTarget && available(double.action)
                val second = hasDouble && single?.isActive == true && down.uptimeMillis - lastUp in 0..double.threshold.toLong()
                single?.cancel()
                settle?.cancel()
                feedback.lastSwipe = null
                feedback.hint = null
                feedback.offset = Offset.Zero
                val canHold = tapTarget && !second && available(hold.action)
                if (second) feedback.hint = MiniHint(double.action, 1f)
                val timer = if (canHold) launch {
                    delay(120)
                    while (true) {
                        val fraction = ((SystemClock.uptimeMillis() - down.uptimeMillis) / hold.threshold.toFloat()).coerceIn(0f, 1f)
                        feedback.hint = MiniHint(hold.action, fraction)
                        if (fraction >= 1f) {
                            if (settings.vibrate) tick()
                            break
                        }
                        withFrameNanos { }
                    }
                } else null
                var direction: MiniGesture? = null
                var distance = 0f
                var reached = false
                var armed = false
                var released = false
                var upTime = 0L
                tracker.resetTracking()
                tracker.addPosition(down.uptimeMillis, down.position)
                try {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.changes.size != 1) {
                            event.changes.forEach { it.consume() }
                            break
                        }
                        val change = event.changes.single()
                        if (change.id != down.id || change.isConsumed) break
                        val delta = change.position - down.position
                        val elapsed = change.uptimeMillis - down.uptimeMillis
                        tracker.addPosition(change.uptimeMillis, change.position)
                        if (direction == null && delta.getDistance() > viewConfiguration.touchSlop) {
                            timer?.cancel()
                            if (second || (canHold && elapsed >= hold.threshold)) {
                                change.consume()
                                break
                            }
                            direction = MiniGesture.direction(delta.x, delta.y)
                            feedback.lastSwipe = direction
                            feedback.hint = null
                        }
                        val swipe = direction
                        if (swipe != null) {
                            change.consume()
                            val binding = settings[swipe]
                            if (!available(binding.action)) break
                            distance = swipe.distance(delta.x, delta.y).coerceAtLeast(0f)
                            val progress = (distance / density / binding.threshold).coerceIn(0f, 1f)
                            opening = swipe == MiniGesture.Up && binding.action == MiniAction.Open && canOpenDrag
                            if (opening) {
                                openDrag(distance)
                            } else {
                                val shift = progress * settings.shift * density
                                feedback.offset = Offset(swipe.distance(shift, 0f), swipe.distance(0f, shift))
                            }
                            feedback.hint = MiniHint(binding.action, progress, swipe)
                            if (!armed && progress >= 1f && settings.vibrate) tick()
                            armed = progress >= 1f
                            reached = reached || armed
                        }
                        if (!change.pressed) {
                            released = true
                            upTime = change.uptimeMillis
                            if (second || hasDouble || (canHold && elapsed >= hold.threshold)) change.consume()
                            break
                        }
                    }
                } finally {
                    timer?.cancel()
                    feedback.hint = null
                }
                val swipe = direction
                val action = when {
                    !released -> null
                    swipe != null -> {
                        val velocity = tracker.calculateVelocity()
                        val speed = swipe.distance(velocity.x, velocity.y) / density
                        val binding = settings[swipe]
                        binding.action.takeIf { binding.triggers(distance / density, speed, settings.fast, reached) }
                    }
                    second -> double.action
                    canHold && upTime - down.uptimeMillis >= hold.threshold -> hold.action
                    hasDouble -> {
                        lastUp = upTime
                        single = launch {
                            delay(double.threshold.toLong())
                            perform(MiniAction.Open)
                        }
                        null
                    }
                    else -> null
                }
                if (action != null && settings.vibrate) click()
                if (opening) {
                    opening = false
                    endOpen(action == MiniAction.Open)
                } else if (action != null) {
                    perform(action)
                }
                val start = feedback.offset
                if (start != Offset.Zero) settle = launch {
                    animate(1f, 0f, animationSpec = returnSpec) { remaining, _ ->
                        feedback.offset = start * remaining
                    }
                }
            }
        } finally {
            if (opening) endOpen(false)
            feedback.offset = Offset.Zero
            feedback.hint = null
        }
    }
}
