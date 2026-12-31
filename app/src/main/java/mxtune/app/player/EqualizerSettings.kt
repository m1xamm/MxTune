package mxtune.app.player

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign

internal val bandFrequencies = listOf(31, 63, 125, 250, 500, 1000, 2000, 4000, 8000, 16000)
internal val toneRanges = listOf(0..2, 3..6, 7..9)
internal const val MaxGainSteps = 24
internal const val MaxToneLevel = 6
private const val StepsPerToneLevel = MaxGainSteps / MaxToneLevel

internal data class EqualizerCurve(val steps: List<Int> = List(bandFrequencies.size) { 0 }) {
    init {
        require(steps.size == bandFrequencies.size && steps.all { it in -MaxGainSteps..MaxGainSteps })
    }

    fun level(range: IntRange) = range.map { steps[it] }.average().roundToInt()

    fun toneLevel(range: IntRange): Int {
        val total = range.sumOf { steps[it] }
        return total.sign * (abs(total).toFloat() / (range.count() * StepsPerToneLevel)).roundToInt()
    }

    fun adjustTone(range: IntRange, level: Int): EqualizerCurve {
        val target = level.coerceIn(-MaxToneLevel, MaxToneLevel)
        if (target == toneLevel(range)) return this
        return adjust(range, target * StepsPerToneLevel)
    }

    fun adjust(range: IntRange, value: Int): EqualizerCurve {
        val delta = value.coerceIn(-MaxGainSteps, MaxGainSteps) - level(range)
        if (delta == 0) return this
        val changed = steps.toMutableList()
        var remaining = delta * range.count()
        while (remaining != 0) {
            val before = remaining
            for (i in range) {
                if (remaining == 0) break
                val step = if (remaining > 0) 1 else -1
                if (changed[i] + step in -MaxGainSteps..MaxGainSteps) {
                    changed[i] += step
                    remaining -= step
                }
            }
            if (before == remaining) break
        }
        return EqualizerCurve(changed)
    }
}

internal data class EqualizerSettings(
    val enabled: Boolean = false,
    val fine: Boolean = false,
    val curve: EqualizerCurve = EqualizerCurve(),
    val presets: Map<String, EqualizerCurve> = emptyMap(),
    val selectedName: String? = null,
)

internal class SoundPreferences private constructor(context: Context) {
    companion object {
        private var instance: SoundPreferences? = null

        @Synchronized
        fun get(context: Context) =
            instance ?: SoundPreferences(context.applicationContext).also { instance = it }
    }

    private val prefs = context.getSharedPreferences("sound", Context.MODE_PRIVATE)
    private fun read() =
        EqualizerSettings(
            enabled = prefs.getBoolean("enabled", false),
            fine = prefs.getBoolean("fine", false),
            selectedName = prefs.getString("selected", null),
            curve = decode(prefs.getString("curve", null)) ?: EqualizerCurve(),
            presets = buildMap {
                val entries = runCatching { JSONArray(prefs.getString("presets", "[]")) }.getOrNull()
                if (entries != null) for (i in 0 until entries.length()) {
                    val entry = entries.optJSONArray(i) ?: continue
                    val name = entry.optString(0).trim()
                    if (name.isNotEmpty()) put(name, decode(entry.optString(1)) ?: continue)
                }
            },
        )
    private val settings = MutableStateFlow(read())
    val state: StateFlow<EqualizerSettings> = settings
    @Volatile
    var preview: EqualizerCurve? = null
        private set

    val activeCurve: EqualizerCurve?
        get() = preview ?: settings.value.run { if (enabled) curve else null }

    fun reload() {
        preview = null
        settings.value = read()
    }

    private fun decode(raw: String?) = raw?.let {
        runCatching { EqualizerCurve(it.split(',').map(String::toInt)) }.getOrNull()
    }

    fun preview(curve: EqualizerCurve) {
        preview = curve
        if (!settings.value.enabled) settings.value = settings.value.copy(enabled = true)
    }

    fun finishDrag() {
        val curve = preview ?: return
        save(settings.value.copy(enabled = true, curve = curve, selectedName = null))
        preview = null
    }

    fun save(value: EqualizerSettings) {
        val editor = prefs.edit()
        if (value.presets != settings.value.presets) {
            val entries = JSONArray()
            for ((name, curve) in value.presets) {
                entries.put(JSONArray().put(name).put(curve.steps.joinToString(",")))
            }
            editor.putString("presets", entries.toString())
        }
        settings.value = value
        editor.putBoolean("enabled", value.enabled)
            .putBoolean("fine", value.fine)
            .putString("selected", value.selectedName)
            .putString("curve", value.curve.steps.joinToString(","))
            .apply()
    }
}
