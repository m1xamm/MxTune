package mxtune.app.player

import android.content.Context
import android.content.SharedPreferences
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.Player
import java.time.Duration
import java.time.ZonedDateTime

internal enum class SleepMode { Duration, Clock, Track, Playlist }

internal data class SleepSettings(
    val mode: SleepMode = SleepMode.Duration,
    val minutes: Int = 30,
    val hour: Int = 23,
    val minute: Int = 0,
    val fadeSeconds: Int = 10,
    val pauseWithMusic: Boolean = false,
    val showCountdown: Boolean = false,
    val finishTrack: Boolean = false,
    val remember: Boolean = true,
    val shake: Boolean = false,
    val shakeMinutes: Int = 10,
    val sensitivity: Int = 2,
) {
    val timed get() = mode == SleepMode.Duration || mode == SleepMode.Clock

    fun durationMs(now: ZonedDateTime): Long {
        if (mode != SleepMode.Clock) return minutes * 60_000L
        val target = now.toLocalTime().withHour(hour).withMinute(minute).withSecond(0).withNano(0)
        val today = now.toLocalDate().atTime(target).atZone(now.zone)
        val next = if (today.isAfter(now)) today else now.toLocalDate().plusDays(1).atTime(target).atZone(now.zone)
        return Duration.between(now, next).toMillis()
    }
}

internal class SleepCountdown(private var remaining: Long, private var last: Long) {
    private var running = false

    fun update(now: Long, run: Boolean): Long {
        if (running) remaining = (remaining - (now - last)).coerceAtLeast(0L)
        last = now
        running = run
        return remaining
    }

    fun extend(minutes: Int) {
        remaining += minutes * 60_000L
    }
}

internal fun sleepGain(remainingMs: Long, fadeMs: Long): Float =
    if (fadeMs <= 0 || remainingMs >= fadeMs) 1f else fadeGain(remainingMs.toFloat() / fadeMs)

internal fun repeatedTrackEndMs(duration: Long, target: Long): Long =
    if (duration <= 0L || target <= 0L) 0L else ((target - 1L) / duration + 1L) * duration

internal class ShakeDetector {
    private var first = -1L
    private var last = -1L
    private var armed = true

    fun detect(timeMs: Long, accelerationSquared: Float, sensitivity: Int): Boolean {
        if (accelerationSquared < 14f * 14f) armed = true
        val threshold = when (sensitivity) {
            1 -> 28f
            3 -> 17f
            else -> 22f
        }
        if (!armed || accelerationSquared < threshold * threshold || last >= 0 && timeMs - last < 3000) return false
        armed = false
        if (first < 0 || timeMs - first > 700) {
            first = timeMs
            return false
        }
        if (timeMs - first < 80) return false
        last = timeMs
        first = -1L
        return true
    }
}

internal object SleepTimer : SensorEventListener {
    var settings by mutableStateOf(SleepSettings())
        private set
    var active by mutableStateOf(false)
        private set
    var remainingMs by mutableLongStateOf(0L)
        private set
    var finishing by mutableStateOf(false)
        private set

    val playlist get() = active && settings.mode == SleepMode.Playlist
    private lateinit var controller: PlayerController
    private lateinit var prefs: SharedPreferences
    private var sensors: SensorManager? = null
    private var detector = ShakeDetector()
    private val handler = Handler(Looper.getMainLooper())
    private val tick = Runnable { update() }
    private var countdown = SleepCountdown(0, 0)
    private var fadeMs = 0L
    private var clampFade = false
    private var queuedMs: Long? = null
    private var player: Player? = null
    private var apply: ((Float, Boolean) -> Unit)? = null

    fun initialize(context: Context, controller: PlayerController) {
        this.controller = controller
        sensors = context.getSystemService(SensorManager::class.java)
        prefs = context.getSharedPreferences("sleep_timer", Context.MODE_PRIVATE)
        val defaults = SleepSettings()
        settings = SleepSettings(
            mode = SleepMode.entries.find { it.name == prefs.getString("mode", null) } ?: defaults.mode,
            minutes = prefs.getInt("minutes", defaults.minutes),
            hour = prefs.getInt("hour", defaults.hour),
            minute = prefs.getInt("minute", defaults.minute),
            fadeSeconds = prefs.getInt("fadeSeconds", defaults.fadeSeconds),
            pauseWithMusic = prefs.getBoolean("pauseWithMusic", defaults.pauseWithMusic),
            showCountdown = prefs.getBoolean("showCountdown", defaults.showCountdown),
            finishTrack = prefs.getBoolean("finishTrack", defaults.finishTrack),
            remember = prefs.getBoolean("remember", defaults.remember),
            shake = prefs.getBoolean("shake", defaults.shake),
            shakeMinutes = prefs.getInt("shakeMinutes", defaults.shakeMinutes),
            sensitivity = prefs.getInt("sensitivity", defaults.sensitivity),
        )
    }

    fun attach(player: Player, apply: (Float, Boolean) -> Unit) {
        this.player = player
        this.apply = apply
        refresh()
    }

    fun detach() {
        player = null
        apply = null
        cancel()
    }

    fun start(settings: SleepSettings) {
        val wasPlaylist = playlist
        this.settings = settings
        val editor = prefs.edit().clear().putBoolean("remember", settings.remember)
        if (settings.remember) {
            editor.putString("mode", settings.mode.name)
                .putInt("minutes", settings.minutes)
                .putInt("hour", settings.hour)
                .putInt("minute", settings.minute)
                .putInt("fadeSeconds", settings.fadeSeconds)
                .putBoolean("pauseWithMusic", settings.pauseWithMusic)
                .putBoolean("showCountdown", settings.showCountdown)
                .putBoolean("finishTrack", settings.finishTrack)
                .putBoolean("shake", settings.shake)
                .putInt("shakeMinutes", settings.shakeMinutes)
                .putInt("sensitivity", settings.sensitivity)
        }
        editor.apply()
        val duration = settings.durationMs(ZonedDateTime.now())
        countdown = SleepCountdown(duration, SystemClock.elapsedRealtime())
        fadeMs = settings.fadeSeconds * 1000L
        if (settings.timed && !settings.finishTrack) fadeMs = minOf(fadeMs, duration)
        clampFade = !settings.timed
        active = true
        finishing = false
        if (wasPlaylist != playlist) controller.syncSleepRepeat()
        sensors?.unregisterListener(this)
        if (settings.shake && settings.timed) {
            detector = ShakeDetector()
            sensors?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let {
                sensors?.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME, handler)
            }
        }
        refresh()
    }

    fun cancel() {
        if (!active) return
        val wasPlaylist = playlist
        active = false
        finishing = false
        remainingMs = 0
        sensors?.unregisterListener(this)
        handler.removeCallbacks(tick)
        apply?.invoke(1f, false)
        if (wasPlaylist) controller.syncSleepRepeat()
        if (!settings.remember) settings = SleepSettings(remember = false)
    }

    fun refresh() {
        queuedMs = null
        update()
    }

    private fun update() {
        if (!active) return
        handler.removeCallbacks(tick)
        val source = player?.takeIf { it.currentMediaItem != null }
        val playing = source?.isPlaying == true
        val run = !settings.pauseWithMusic || playing
        val timeLeft = countdown.update(SystemClock.elapsedRealtime(), run)
        val position = source?.currentPosition ?: controller.positionMs
        val duration = source?.duration?.takeIf { it > 0 } ?: controller.durationMs
        val speed = source?.playbackParameters?.speed ?: controller.speed
        val trackLeft = ((duration - position).coerceAtLeast(0L) / speed.toDouble()).toLong()
        val index = source?.currentMediaItemIndex
        val lastTrack = playlist && controller.isLastSleepTrack(index)
        val waitForEnd = settings.timed && settings.finishTrack && (playing || finishing)
        val finish = waitForEnd && timeLeft <= trackLeft
        if (settings.timed && timeLeft == 0L && !finish) {
            cancel()
            source?.pause()
            return
        }
        finishing = finish && timeLeft == 0L
        val stopAtEnd = settings.mode == SleepMode.Track || lastTrack || finish
        val left = when {
            stopAtEnd -> trackLeft
            playlist || waitForEnd -> {
                val target = if (playlist) null else timeLeft - trackLeft
                val after = queuedMs ?: controller.remainingSleepQueueMs(index, speed, target).also { queuedMs = it }
                maxOf(target ?: 0L, after) + trackLeft
            }
            else -> timeLeft
        }
        val displayed = if (settings.timed && !finishing) timeLeft else left
        remainingMs = (displayed + 999L) / 1000L * 1000L
        val unknown = !settings.timed && duration <= 0L
        if (clampFade && !unknown && left > 0L) {
            fadeMs = minOf(fadeMs, left)
            clampFade = false
        }
        val gain = if (unknown) 1f else sleepGain(left, fadeMs)
        apply?.invoke(gain, stopAtEnd)
        val interval = when {
            !playing && (!settings.timed || !run || finishing) -> return
            gain < 1f && playing -> (fadeMs / 500L).coerceIn(32L, 500L)
            else -> 1000L
        }
        val next = if (settings.timed && !finishing) minOf(interval, timeLeft) else interval
        handler.postDelayed(tick, next.coerceAtLeast(1L))
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (!active || !settings.shake || !settings.timed) return
        val (x, y, z) = event.values
        if (detector.detect(event.timestamp / 1_000_000L, x * x + y * y + z * z, settings.sensitivity)) {
            countdown.extend(settings.shakeMinutes)
            finishing = false
            refresh()
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
