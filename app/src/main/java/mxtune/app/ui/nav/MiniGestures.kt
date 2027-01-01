package mxtune.app.ui.nav

import android.content.SharedPreferences
import mxtune.app.R
import kotlin.math.abs

internal enum class MiniAction(val label: Int, val icon: Int) {
    Open(R.string.mini_open, R.drawable.ic_expand_more),
    Hide(R.string.mini_hide, R.drawable.ic_close),
    Previous(R.string.action_previous, R.drawable.ic_skip_previous),
    Next(R.string.action_next, R.drawable.ic_skip_next),
    PlayPause(R.string.mini_play_pause, R.drawable.ic_play_arrow),
    Favorite(R.string.mini_favorite, R.drawable.ic_favorite),
    Off(R.string.mini_off, R.drawable.ic_close),
}

internal data class MiniBinding(val action: MiniAction, val threshold: Int)

internal enum class MiniGesture(
    val label: Int,
    val default: MiniBinding,
    val range: IntRange = 16..96,
) {
    Left(R.string.mini_left, MiniBinding(MiniAction.Previous, 32)),
    Right(R.string.mini_right, MiniBinding(MiniAction.Next, 32)),
    Up(R.string.mini_up, MiniBinding(MiniAction.Open, 32)),
    Down(R.string.mini_down, MiniBinding(MiniAction.Hide, 32)),
    DoubleTap(R.string.mini_double, MiniBinding(MiniAction.Off, 250), 150..400),
    Hold(R.string.mini_hold, MiniBinding(MiniAction.Off, 500), 300..1000);

    val swipe get() = this != DoubleTap && this != Hold

    fun distance(x: Float, y: Float) = when (this) {
        Left -> -x
        Right -> x
        Up -> -y
        Down -> y
        else -> 0f
    }

    companion object {
        fun direction(x: Float, y: Float): MiniGesture =
            if (abs(x) > abs(y)) {
                if (x < 0) Left else Right
            } else if (y < 0) Up else Down
    }
}

internal enum class MiniHintColor(val label: Int) {
    Primary(R.string.mini_primary),
    Secondary(R.string.mini_secondary),
    Neutral(R.string.mini_neutral),
}

internal data class MiniGestures(
    val bindings: Map<MiniGesture, MiniBinding> = MiniGesture.entries.associateWith { it.default },
    val fast: Boolean = true,
    val vibrate: Boolean = true,
    val inside: Boolean = false,
    val text: Boolean = true,
    val color: MiniHintColor = MiniHintColor.Primary,
    val size: Int = 24,
    val shift: Int = 14,
) {
    operator fun get(gesture: MiniGesture) = bindings.getValue(gesture)

    fun bind(gesture: MiniGesture, binding: MiniBinding) =
        copy(bindings = bindings + (gesture to binding.copy(threshold = binding.threshold.coerceIn(gesture.range))))

    fun save(prefs: SharedPreferences) {
        val edit = prefs.edit().putBoolean("mini_swipe_defaults_v2", true)
        for ((gesture, binding) in bindings) {
            edit.putString("mini_action_${gesture.name}", binding.action.name)
            edit.putInt("mini_threshold_${gesture.name}", binding.threshold)
        }
        edit.putBoolean("mini_fast", fast).putBoolean("mini_vibrate", vibrate)
            .putBoolean("mini_inside", inside).putBoolean("mini_text", text)
            .putString("mini_color", color.name).putInt("mini_size", size)
            .putInt("mini_shift", shift).apply()
    }

    companion object {
        fun load(prefs: SharedPreferences): MiniGestures {
            val defaults = MiniGestures()
            val color = prefs.getString("mini_color", null)
            val settings = MiniGestures(
                bindings = MiniGesture.entries.associateWith { gesture ->
                    val name = prefs.getString("mini_action_${gesture.name}", null)
                    MiniBinding(
                        MiniAction.entries.find { it.name == name } ?: gesture.default.action,
                        prefs.getInt("mini_threshold_${gesture.name}", gesture.default.threshold).coerceIn(gesture.range),
                    )
                },
                fast = prefs.getBoolean("mini_fast", defaults.fast),
                vibrate = prefs.getBoolean("mini_vibrate", defaults.vibrate),
                inside = prefs.getBoolean("mini_inside", defaults.inside),
                text = prefs.getBoolean("mini_text", defaults.text),
                color = MiniHintColor.entries.find { it.name == color } ?: defaults.color,
                size = prefs.getInt("mini_size", defaults.size).coerceIn(18, 32),
                shift = prefs.getInt("mini_shift", defaults.shift).coerceIn(0, 24),
            )
            if (prefs.getBoolean("mini_swipe_defaults_v2", false)) return settings
            return settings.migrateSwipeDefaults().also { it.save(prefs) }
        }
    }

    fun migrateSwipeDefaults(): MiniGestures {
        val left = this[MiniGesture.Left]
        val right = this[MiniGesture.Right]
        if (left.action != MiniAction.Next || right.action != MiniAction.Previous) return this
        return bind(MiniGesture.Left, left.copy(action = MiniAction.Previous))
            .bind(MiniGesture.Right, right.copy(action = MiniAction.Next))
    }
}

internal fun MiniBinding.triggers(distance: Float, speed: Float, fast: Boolean, reachedBefore: Boolean): Boolean =
    action != MiniAction.Off && (distance >= threshold ||
        (fast && action != MiniAction.Hide && !reachedBefore && distance >= 14f && speed >= 650f))
