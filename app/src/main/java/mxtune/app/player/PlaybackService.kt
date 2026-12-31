package mxtune.app.player

import android.content.Context
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import mxtune.app.R
import mxtune.app.history.ListeningHistory
import mxtune.app.sharing.IrohTrackReadException
import mxtune.app.sharing.PlaylistAudioDataSource

internal fun ExoPlayer.configureMusicOutput(
    pauseDisconnect: Boolean = true,
    pauseOnDuck: Boolean = false,
    handleFocus: Boolean = true,
) {
    setAudioAttributes(
        AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(if (pauseOnDuck) C.AUDIO_CONTENT_TYPE_SPEECH else C.AUDIO_CONTENT_TYPE_MUSIC)
            .build(),
        handleFocus,
    )
    setHandleAudioBecomingNoisy(pauseDisconnect && handleFocus)
}

@UnstableApi
class PlaybackService : MediaSessionService() {
    private var mediaSession: MediaSession? = null
    private lateinit var bitmapLoader: AppBitmapLoader
    private lateinit var transitions: PlaybackTransitions

    private fun createPlayer(): PlaybackDeck {
        val visualizerProcessor = VisualizerAudioProcessor()
        val equalizer = EqualizerProcessor(SoundPreferences.get(this))
        val renderersFactory =
            object : DefaultRenderersFactory(this) {
                override fun buildAudioSink(
                    context: Context,
                    enableFloatOutput: Boolean,
                    enableAudioTrackPlaybackParams: Boolean,
                ): AudioSink =
                    DefaultAudioSink.Builder(context)
                        .setAudioProcessors(arrayOf(equalizer, visualizerProcessor))
                        .build()
            }
        val mediaSources = DefaultMediaSourceFactory(DataSource.Factory { PlaylistAudioDataSource(this) })
            .setLoadErrorHandlingPolicy(object : DefaultLoadErrorHandlingPolicy() {
                override fun getRetryDelayMsFor(loadErrorInfo: LoadErrorHandlingPolicy.LoadErrorInfo): Long =
                    if (loadErrorInfo.exception is IrohTrackReadException) C.TIME_UNSET
                    else super.getRetryDelayMsFor(loadErrorInfo)
            })
        return PlaybackDeck(
            ExoPlayer.Builder(this, renderersFactory).setMediaSourceFactory(mediaSources).build(),
            visualizerProcessor,
            ListeningHistory.get(this),
        )
    }

    override fun onCreate() {
        super.onCreate()
        val prefs = getSharedPreferences("player", MODE_PRIVATE)
        val savedRepeat = prefs.getInt("repeat_mode", Player.REPEAT_MODE_ALL)
        val savedShuffle = prefs.getBoolean("shuffle", false)
        transitions = PlaybackTransitions(this, ::createPlayer) { mediaSession?.setPlayer(it) }
        val player = transitions.sessionPlayer
        player.repeatMode =
            if (savedShuffle && savedRepeat != Player.REPEAT_MODE_ONE) Player.REPEAT_MODE_OFF else savedRepeat
        player.shuffleModeEnabled = false
        val notificationProvider =
            DefaultMediaNotificationProvider.Builder(this)
                .setChannelId("playback")
                .setChannelName(R.string.playback_channel)
                .build()
        notificationProvider.setSmallIcon(R.drawable.ic_stat_mxtune)
        setMediaNotificationProvider(notificationProvider)
        bitmapLoader = AppBitmapLoader(applicationContext)
        mediaSession =
            MediaSession.Builder(this, player)
                .setBitmapLoader(bitmapLoader)
                .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onDestroy() {
        mediaSession?.release()
        mediaSession = null
        transitions.release()
        bitmapLoader.close()
        super.onDestroy()
    }
}
