package mxtune.app.player

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import mxtune.app.history.ListeningHistory
import kotlin.math.PI
import kotlin.math.sin

internal fun overlapDurationMs(seconds: Int, durationMs: Long, speed: Float, nextDurationMs: Long): Long {
    if (durationMs <= 0 || nextDurationMs <= 0 || speed <= 0f) return 0L
    return minOf(seconds * 1000L, (durationMs / (2.0 * speed)).toLong(), nextDurationMs / 2)
        .coerceAtLeast(0L)
}

internal fun fadeGain(progress: Float): Float = sin(progress.coerceIn(0f, 1f) * PI / 2).toFloat()

@UnstableApi
internal class PlaybackDeck(
    val player: ExoPlayer,
    val visualizer: VisualizerAudioProcessor,
    history: ListeningHistory,
) {
    val tracker = ListeningTracker(player, history)

    fun release() {
        tracker.release()
        player.release()
    }
}

@UnstableApi
internal class PlaybackTransitions(
    context: Context,
    private val createPlayer: () -> PlaybackDeck,
    private val switchPlayer: (Player) -> Unit,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val handler = Handler(Looper.getMainLooper())
    private val preferences = PlaybackPreferences.get(context).state
    private var settings = preferences.value
    private var active = createPlayer()
    private val player get() = active.player
    private var incoming: PlaybackDeck? = null
    private var outgoing: PlaybackDeck? = null
    private var overlapStart = 0L
    private var overlapLength = 0L
    private var preloadFailed = false
    private var volume = 1f
    private var sleepGain = 1f
    private var sleepEnd = false
    private var sleepWake = false
    private val outputVolume get() = volume * sleepGain
    private var gain = 1f
    private var ramp: Ramp? = null
    private val update = Runnable { tick() }
    private val headphones = HeadphoneResume(context, handler) {
        if (settings.resumeHeadphones && player.playbackState == Player.STATE_READY &&
            !player.playWhenReady && player.playbackSuppressionReason == Player.PLAYBACK_SUPPRESSION_REASON_NONE &&
            player.currentMediaItem != null && player.playerError == null
        ) setPlaying(true)
    }

    private data class Ramp(val from: Float, val playing: Boolean, var startMs: Long? = null)

    private inner class SessionPlayer(source: ExoPlayer) : ForwardingPlayer(source) {
        override fun play() = setPlaying(true)
        override fun pause() = setPlaying(false)
        override fun setPlayWhenReady(playWhenReady: Boolean) = setPlaying(playWhenReady)
        override fun setVolume(value: Float) {
            this@PlaybackTransitions.volume = value.coerceIn(0f, 1f)
            schedule()
        }

        override fun getVolume(): Float = this@PlaybackTransitions.volume
    }

    val sessionPlayer: Player get() = SessionPlayer(player)

    private val listener = object : Player.Listener {
        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (sleepEnd && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) SleepTimer.cancel()
        }

        override fun onTimelineChanged(timeline: Timeline, reason: Int) {
            if (reason == Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED) discardPreload()
        }

        override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
            discardPreload()
            endOverlap()
            headphones.cancel()
        }

        override fun onEvents(source: Player, events: Player.Events) {
            if (source !== player) return
            if (events.contains(Player.EVENT_PLAY_WHEN_READY_CHANGED)) headphones.cancel()
            if (events.containsAny(Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED, Player.EVENT_REPEAT_MODE_CHANGED)) {
                discardPreload()
            }
            if (events.containsAny(
                    Player.EVENT_PLAY_WHEN_READY_CHANGED, Player.EVENT_PLAYBACK_STATE_CHANGED,
                    Player.EVENT_IS_PLAYING_CHANGED, Player.EVENT_PLAYBACK_SUPPRESSION_REASON_CHANGED,
                    Player.EVENT_PLAYER_ERROR,
                ) && !player.isPlaying
            ) {
                discardPreload()
                endOverlap()
                if (!player.playWhenReady || player.playbackState == Player.STATE_IDLE ||
                    player.playbackState == Player.STATE_ENDED
                ) {
                    ramp = null
                    gain = 1f
                    player.volume = outputVolume
                }
            }
            if (events.containsAny(
                    Player.EVENT_IS_PLAYING_CHANGED, Player.EVENT_PLAY_WHEN_READY_CHANGED,
                    Player.EVENT_POSITION_DISCONTINUITY, Player.EVENT_PLAYBACK_PARAMETERS_CHANGED,
                    Player.EVENT_REPEAT_MODE_CHANGED, Player.EVENT_TIMELINE_CHANGED,
                    Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED, Player.EVENT_PLAYBACK_STATE_CHANGED,
                )
            ) {
                if (sleepEnd && player.playbackState == Player.STATE_ENDED) {
                    player.pause()
                    SleepTimer.cancel()
                } else {
                    SleepTimer.refresh()
                }
                schedule()
            }
        }
    }

    init {
        player.configureMusicOutput(settings.pauseDisconnect, settings.pauseOnDuck)
        player.addListener(listener)
        SleepTimer.attach(player, ::applySleep)
        headphones.enabled = settings.resumeHeadphones
        scope.launch {
            preferences.collect { value ->
                val previous = settings
                settings = value
                headphones.enabled = value.resumeHeadphones
                if (previous.pauseOnDuck != value.pauseOnDuck) {
                    if (player.isPlaying) player.setAudioAttributes(player.audioAttributes, false)
                    player.configureMusicOutput(value.pauseDisconnect, value.pauseOnDuck)
                } else if (previous.pauseDisconnect != value.pauseDisconnect) {
                    player.setHandleAudioBecomingNoisy(value.pauseDisconnect)
                }
                if (!value.crossfade) {
                    discardPreload()
                    endOverlap()
                }
                if (!value.smoothPause && ramp != null) setPlaying(ramp?.playing == true)
                if (previous != value) {
                    SleepTimer.refresh()
                    schedule()
                }
            }
        }
    }

    private fun applySleep(level: Float, stopAtEnd: Boolean) {
        if (sleepWake != SleepTimer.active) {
            sleepWake = SleepTimer.active
            player.setWakeMode(if (sleepWake) C.WAKE_MODE_LOCAL else C.WAKE_MODE_NONE)
        }
        if (sleepGain == level && sleepEnd == stopAtEnd) return
        sleepGain = level
        if (sleepEnd != stopAtEnd) {
            sleepEnd = stopAtEnd
            player.setPauseAtEndOfMediaItems(stopAtEnd)
            if (stopAtEnd) discardPreload()
        }
        schedule()
    }

    private fun setPlaying(playing: Boolean) {
        headphones.cancel()
        if (!settings.smoothPause || !playing && !player.isPlaying) {
            ramp = null
            gain = 1f
            player.playWhenReady = playing
            if (outgoing == null) player.volume = outputVolume
            return
        }
        if (playing == (ramp?.playing ?: player.playWhenReady)) return
        if (playing && !player.playWhenReady) {
            gain = 0f
            player.volume = 0f
            player.play()
        }
        ramp = Ramp(gain, playing)
        schedule()
    }

    private fun schedule(delayMs: Long = 0L) {
        handler.removeCallbacks(update)
        handler.postDelayed(update, delayMs)
    }

    private fun tick() {
        val now = SystemClock.elapsedRealtime()
        ramp?.let {
            if (it.playing && !player.isPlaying) return
            val start = it.startMs ?: now.also { time -> it.startMs = time }
            val progress = ((now - start) / 240f).coerceIn(0f, 1f)
            gain = if (it.playing) it.from + (1f - it.from) * fadeGain(progress) else it.from * fadeGain(1f - progress)
            if (progress == 1f) {
                ramp = null
                if (!it.playing) {
                    player.volume = 0f
                    player.pause()
                    return
                }
            }
        }
        val previous = outgoing?.player
        if (previous != null) {
            val fraction = (now - overlapStart).toFloat() / overlapLength
            if (fraction < 1f && previous.isPlaying && player.isPlaying) {
                previous.volume = outputVolume * gain * fadeGain(1f - fraction)
                player.volume = outputVolume * gain * fadeGain(fraction)
                schedule(16L)
                return
            }
            endOverlap()
        }
        player.volume = outputVolume * gain
        if (ramp != null) schedule(16L)
        else if (!sleepEnd && settings.crossfade && player.isPlaying && !preloadFailed) checkTransition()
    }

    private fun checkTransition() {
        val index = player.nextMediaItemIndex
        val duration = player.duration
        if (index == C.INDEX_UNSET || index == player.currentMediaItemIndex ||
            player.repeatMode == Player.REPEAT_MODE_ONE || duration <= 0L || !player.isCurrentMediaItemSeekable
        ) return
        val speed = player.playbackParameters.speed
        val remaining = ((duration - player.currentPosition) / speed.toDouble()).toLong()
        val maximum = overlapDurationMs(settings.seconds, duration, speed, Long.MAX_VALUE)
        if (maximum < 200L || remaining < 200L) {
            discardPreload()
            return
        }
        if (remaining > maximum + 2000L) {
            schedule(remaining - maximum - 2000L)
            return
        }
        val next = incoming ?: prepareNext(index)
        if (next.player.playerError != null || next.player.currentMediaItemIndex != index) {
            discardPreload()
            preloadFailed = true
            return
        }
        val overlap = overlapDurationMs(settings.seconds, duration, speed, next.player.duration)
        when {
            next.player.playbackState != Player.STATE_READY -> schedule(60L)
            overlap < 200L -> discardPreload()
            remaining > overlap -> schedule(remaining - overlap)
            else -> startOverlap(next, remaining)
        }
    }

    private fun prepareNext(index: Int): PlaybackDeck {
        val next = createPlayer()
        incoming = next
        next.visualizer.publishing = false
        next.player.configureMusicOutput(handleFocus = false, pauseOnDuck = settings.pauseOnDuck)
        next.player.volume = 0f
        next.player.repeatMode = player.repeatMode
        next.player.setMediaItems(List(player.mediaItemCount) { player.getMediaItemAt(it) }, index, 0L)
        next.player.prepare()
        return next
    }

    private fun startOverlap(next: PlaybackDeck, remaining: Long) {
        player.removeListener(listener)
        player.setPauseAtEndOfMediaItems(true)
        player.setAudioAttributes(player.audioAttributes, false)
        active.visualizer.publishing = false
        active.tracker.fadeOut()
        outgoing = active
        incoming = null
        active = next
        sleepWake = false
        active.visualizer.publishing = true
        player.configureMusicOutput(settings.pauseDisconnect, settings.pauseOnDuck)
        player.play()
        player.addListener(listener)
        SleepTimer.attach(player, ::applySleep)
        switchPlayer(sessionPlayer)
        overlapStart = SystemClock.elapsedRealtime()
        overlapLength = remaining
        schedule(16L)
    }

    private fun discardPreload() {
        incoming?.release()
        incoming = null
        preloadFailed = false
    }

    private fun endOverlap() {
        val previous = outgoing ?: return
        outgoing = null
        previous.player.volume = 0f
        player.volume = outputVolume * gain
        previous.release()
    }

    fun release() {
        SleepTimer.detach()
        scope.cancel()
        headphones.enabled = false
        handler.removeCallbacks(update)
        player.removeListener(listener)
        discardPreload()
        endOverlap()
        active.release()
    }
}
