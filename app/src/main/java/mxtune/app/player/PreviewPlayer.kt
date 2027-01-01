package mxtune.app.player

import android.content.ContentUris
import android.content.Context
import android.os.SystemClock
import android.provider.MediaStore
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mxtune.app.search.NewPipeEngine
import mxtune.app.search.RemoteTrack
import kotlin.math.roundToInt

internal class PreviewTasks(private val scope: CoroutineScope) {
    private var source: Job? = null
    private var ticker: Job? = null

    fun resolve(block: suspend () -> Unit) {
        source?.cancel()
        source = scope.launch { block() }
    }

    fun watchPosition(playing: Boolean, update: () -> Unit) {
        ticker?.cancel()
        ticker = if (playing) scope.launch {
            while (isActive) {
                delay(100)
                update()
            }
        } else null
    }

    fun stop() {
        source?.cancel()
        source = null
        ticker?.cancel()
        ticker = null
    }
}

class PreviewPlayer(context: Context) : SpeedTarget {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val tasks = PreviewTasks(scope)
    private val exo = ExoPlayer.Builder(appContext).build()
    private var seekHoldUntil = 0L
    var miniHidden by mutableStateOf(false)
        private set
    private var resumeOnUndo = false

    var key by mutableStateOf<String?>(null)
        private set
    var track by mutableStateOf<RemoteTrack?>(null)
        private set
    var isPlaying by mutableStateOf(false)
        private set
    var isLoading by mutableStateOf(false)
        private set
    var positionMs by mutableLongStateOf(0L)
        private set
    var durationMs by mutableLongStateOf(0L)
        private set
    override var speed by mutableFloatStateOf(1f)
        private set
    override var changeTone by mutableStateOf(false)
        private set
    var errorEvents by mutableIntStateOf(0)
        private set

    private val listener =
        object : Player.Listener {
            override fun onIsPlayingChanged(isPlayingNow: Boolean) {
                isPlaying = isPlayingNow
                updatePosition()
                tasks.watchPosition(isPlayingNow, ::updatePosition)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                isLoading = key != null && playbackState == Player.STATE_BUFFERING
                durationMs = exo.duration.coerceAtLeast(0L)
                if (playbackState == Player.STATE_ENDED) {
                    isPlaying = false
                    positionMs = durationMs
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                val failedKey = key ?: return
                NewPipeEngine.invalidateAudio(failedKey)
                reset()
                errorEvents++
            }
        }

    init {
        exo.configureMusicOutput()
        exo.addListener(listener)
    }

    private fun updatePosition() {
        durationMs = exo.duration.coerceAtLeast(0L)
        if (SystemClock.uptimeMillis() >= seekHoldUntil) {
            positionMs = exo.currentPosition.coerceAtLeast(0L)
        }
    }

    fun playTrack(track: RemoteTrack, localId: Long?) {
        reset()
        key = track.key
        this.track = track
        isLoading = true
        speed = 1f
        changeTone = false
        applySpeed()
        tasks.resolve {
            val mediaItem =
                try {
                    if (localId != null) {
                        MediaItem.fromUri(
                            ContentUris.withAppendedId(
                                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                                localId,
                            ),
                        )
                    } else {
                        val audio = withContext(Dispatchers.IO) { NewPipeEngine.resolveAudio(track) }
                        MediaItem.Builder()
                            .setUri(audio.url)
                            .setMimeType(if (audio.hls) MimeTypes.APPLICATION_M3U8 else audio.mimeType)
                            .build()
                    }
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    null
                }
            if (key != track.key) return@resolve
            if (mediaItem == null) {
                reset()
                errorEvents++
                return@resolve
            }
            exo.setMediaItem(mediaItem)
            exo.prepare()
            exo.playWhenReady = !miniHidden
        }
    }

    internal fun hideMini() {
        resumeOnUndo = exo.playWhenReady || (isLoading && exo.playbackState == Player.STATE_IDLE)
        miniHidden = true
        exo.pause()
    }

    internal fun restoreMini() {
        if (!miniHidden) return
        miniHidden = false
        if (resumeOnUndo) exo.play()
    }

    fun toggle() {
        miniHidden = false
        if (track == null) return
        when {
            exo.isPlaying -> exo.pause()
            exo.playbackState == Player.STATE_ENDED -> {
                exo.seekTo(0L)
                positionMs = 0L
                exo.play()
            }
            exo.playbackState != Player.STATE_IDLE -> exo.play()
        }
    }

    fun seekToFraction(fraction: Float) {
        val total = exo.duration
        if (total <= 0L) return
        val target = (total * fraction.coerceIn(0f, 1f)).toLong()
        exo.seekTo(target)
        positionMs = target
        seekHoldUntil = SystemClock.uptimeMillis() + 250
    }

    override fun changeSpeed(value: Float) {
        val next = quantizeSpeed(value)
        if (next == speed) return
        speed = next
        applySpeed()
    }

    override fun updateChangeTone(enabled: Boolean) {
        if (changeTone == enabled) return
        changeTone = enabled
        applySpeed()
    }

    private fun quantizeSpeed(value: Float): Float =
        (value.coerceIn(PlayerController.SpeedMin, PlayerController.SpeedMax) * 20f).roundToInt() / 20f

    private fun applySpeed() {
        exo.playbackParameters = PlaybackParameters(speed, if (changeTone) speed else 1f)
    }

    fun stop() {
        reset()
    }

    private fun reset() {
        miniHidden = false
        tasks.stop()
        seekHoldUntil = 0L
        key = null
        track = null
        isPlaying = false
        isLoading = false
        positionMs = 0L
        durationMs = 0L
        speed = 1f
        changeTone = false
        exo.stop()
        exo.clearMediaItems()
        applySpeed()
    }

    fun release() {
        tasks.stop()
        scope.cancel()
        exo.removeListener(listener)
        exo.release()
    }
}
