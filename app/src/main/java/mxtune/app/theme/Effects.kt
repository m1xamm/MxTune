package mxtune.app.theme

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.roundToInt
import kotlin.math.sqrt

internal data class Curve(val x1: Float, val y1: Float, val x2: Float, val y2: Float) {
    val easing = CubicBezierEasing(x1, y1, x2, y2)
}

internal enum class MotionPreset(val curve: Curve?) {
    Original(Curve(0.4f, 0f, 0.2f, 1f)),
    Smooth(Curve(0.45f, 0f, 0.55f, 1f)),
    Quick(Curve(0.1f, 0.85f, 0.2f, 1f)),
    Elastic(Curve(0.28f, 0.85f, 0.35f, 1.35f)),
    Linear(Curve(0.33f, 0.33f, 0.67f, 0.67f)),
    Custom(null),
}

internal data class MotionSettings(
    val enabled: Boolean = true,
    val speed: Int = 100,
    val preset: MotionPreset = MotionPreset.Original,
    val custom: Curve = Curve(0.22f, 0.65f, 0.35f, 1f),
) {
    val curve get() = preset.curve ?: custom
    val factor get() = speed / 100f
    fun duration(ms: Int) = if (enabled) (ms / factor).roundToInt() else 0
    private val bounded = Easing { fraction ->
        val value = curve.easing.transform(fraction)
        when {
            value > 1f -> 1f - (value - 1f) * 0.35f
            value < 0f -> -value * 0.35f
            else -> value
        }
    }
    fun <T> timed(ms: Int, delay: Int, easing: Easing, overshoot: Boolean = false) =
        tween<T>(
            duration(ms),
            duration(delay),
            when {
                preset == MotionPreset.Original -> easing
                overshoot -> curve.easing
                else -> bounded
            },
        )

    fun <T> physical(spec: FiniteAnimationSpec<T>, ms: Int, overshoot: Boolean = false): FiniteAnimationSpec<T> = when {
        !enabled || preset != MotionPreset.Original -> timed(ms, 0, FastOutSlowInEasing, overshoot)
        speed == 100 || spec !is SpringSpec -> spec
        else -> spring(spec.dampingRatio, spec.stiffness * factor * factor, spec.visibilityThreshold)
    }
}

internal class InterfaceMotion(private val settings: MotionSettings) : MotionScheme {
    private val base = MotionScheme.expressive()
    override fun <T> fastSpatialSpec() = settings.physical(base.fastSpatialSpec<T>(), 180)
    override fun <T> defaultSpatialSpec() = settings.physical(base.defaultSpatialSpec<T>(), 350)
    override fun <T> slowSpatialSpec() = settings.physical(base.slowSpatialSpec<T>(), 500)
    override fun <T> fastEffectsSpec() = settings.physical(base.fastEffectsSpec<T>(), 130)
    override fun <T> defaultEffectsSpec() = settings.physical(base.defaultEffectsSpec<T>(), 220)
    override fun <T> slowEffectsSpec() = settings.physical(base.slowEffectsSpec<T>(), 340)
}

internal fun <T> motionTween(
    durationMillis: Int,
    delayMillis: Int = 0,
    easing: Easing = FastOutSlowInEasing,
    overshoot: Boolean = false,
) = Effects.motion.timed<T>(durationMillis, delayMillis, easing, overshoot)

internal fun <T> motionSpring(
    dampingRatio: Float = Spring.DampingRatioNoBouncy,
    stiffness: Float = Spring.StiffnessMedium,
    overshoot: Boolean = false,
): FiniteAnimationSpec<T> = Effects.motion.physical(
    spring(dampingRatio, stiffness),
    (8200f / sqrt(stiffness)).roundToInt().coerceIn(150, 520),
    overshoot,
)

internal enum class BlurTarget { Menus, Sheets, Transitions, Player, Switches }

internal data class BlurSettings(
    val enabled: Boolean = true,
    val detailed: Boolean = false,
    val navbar: Int = 24,
    val radii: Map<BlurTarget, Int> = emptyMap(),
) {
    fun value(target: BlurTarget) = if (detailed) radii[target] ?: navbar else navbar
    fun radius(target: BlurTarget) = if (enabled) value(target) else 0
    fun withDetail(on: Boolean) = copy(
        detailed = on,
        radii = if (on) BlurTarget.entries.associateWith { radii[it] ?: navbar } else radii,
    )
}

internal data class VisualEffect(val enabled: Boolean = false, val strength: Int = 50)
internal data class DetailSettings(
    val motionBlur: VisualEffect = VisualEffect(),
    val parallax: VisualEffect = VisualEffect(),
    val press: VisualEffect = VisualEffect(enabled = true),
)

internal fun pressTarget(original: Float): Float {
    val effect = Effects.details.press
    return if (effect.enabled) 1f - (1f - original) * effect.strength / 50f else 1f
}

internal object Effects {
    private lateinit var prefs: SharedPreferences
    var motion by mutableStateOf(MotionSettings())
        private set
    var blur by mutableStateOf(BlurSettings())
        private set
    var details by mutableStateOf(DetailSettings())
        private set

    fun load(context: Context, navbar: Int) {
        prefs = context.getSharedPreferences("effects", Context.MODE_PRIVATE)
        val defaults = MotionSettings().custom
        fun point(key: String, default: Float, min: Float, max: Float) =
            prefs.getFloat(key, default).takeIf { it.isFinite() }?.coerceIn(min, max) ?: default
        motion = MotionSettings(
            prefs.getBoolean("animate", true),
            prefs.getInt("speed", 100).coerceIn(50, 200),
            MotionPreset.entries.find { it.name == prefs.getString("preset", null) } ?: MotionPreset.Original,
            Curve(
                point("x1", defaults.x1, 0f, 1f), point("y1", defaults.y1, -0.4f, 1.4f),
                point("x2", defaults.x2, 0f, 1f), point("y2", defaults.y2, -0.4f, 1.4f),
            ),
        )
        blur = BlurSettings(
            prefs.getBoolean("blur", true),
            prefs.getBoolean("detail", false),
            navbar,
            BlurTarget.entries.filter { prefs.contains(it.name) }.associateWith {
                prefs.getInt(it.name, navbar).coerceIn(0, 48)
            },
        )
        fun effect(key: String, enabled: Boolean = false) = VisualEffect(
            prefs.getBoolean(key, enabled), prefs.getInt(key + "_strength", 50).coerceIn(1, 100),
        )
        details = DetailSettings(effect("motion_blur"), effect("parallax"), effect("press", true))
    }

    fun update(value: MotionSettings) {
        motion = value
        prefs.edit().putBoolean("animate", value.enabled).putInt("speed", value.speed)
            .putString("preset", value.preset.name)
            .putFloat("x1", value.custom.x1).putFloat("y1", value.custom.y1)
            .putFloat("x2", value.custom.x2).putFloat("y2", value.custom.y2).apply()
    }

    fun update(value: BlurSettings) {
        blur = value
        val editor = prefs.edit().putBoolean("blur", value.enabled).putBoolean("detail", value.detailed)
        BlurTarget.entries.forEach { target ->
            val radius = value.radii[target]
            if (radius == null) editor.remove(target.name) else editor.putInt(target.name, radius)
        }
        editor.apply()
    }

    fun update(value: DetailSettings) {
        details = value
        val editor = prefs.edit()
        fun save(key: String, effect: VisualEffect) {
            editor.putBoolean(key, effect.enabled).putInt(key + "_strength", effect.strength)
        }
        save("motion_blur", value.motionBlur)
        save("parallax", value.parallax)
        save("press", value.press)
        editor.apply()
    }
}
