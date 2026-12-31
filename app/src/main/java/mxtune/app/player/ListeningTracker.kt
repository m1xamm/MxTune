package mxtune.app.player

import android.os.Handler
import android.os.SystemClock
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import java.util.UUID
import mxtune.app.history.ListeningHistory
import mxtune.app.history.RecentListen

internal class ListeningTracker(
    private val player: Player,
    private val history: ListeningHistory,
) : Player.Listener, ListeningHistory.Observer {
    private class Session(val item: MediaItem, val counter: ListeningCounter) {
        val startedAt = System.currentTimeMillis()
        val id = UUID.randomUUID().toString()
    }

    private var current: Session? = null
    private var fadingOut = false
    private var transition: Int? = null
    private var beforeSeek: Long? = null
    private val handler = Handler(player.applicationLooper)
    private val tick = Runnable { sample() }

    init {
        player.addListener(this)
        history.observeSessions(this)
    }

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        transition = reason
    }

    override fun onPositionDiscontinuity(
        oldPosition: Player.PositionInfo,
        newPosition: Player.PositionInfo,
        reason: Int,
    ) {
        beforeSeek = oldPosition.positionMs
    }

    override fun onEvents(player: Player, events: Player.Events) {
        if (events.containsAny(
                Player.EVENT_MEDIA_ITEM_TRANSITION, Player.EVENT_POSITION_DISCONTINUITY,
                Player.EVENT_IS_PLAYING_CHANGED, Player.EVENT_PLAYBACK_STATE_CHANGED,
                Player.EVENT_TIMELINE_CHANGED,
            )
        ) {
            sample()
            transition = null
            beforeSeek = null
        }
    }

    private fun sample(releasing: Boolean = false) {
        handler.removeCallbacks(tick)
        val options = history.options.value
        if (!options.recording) return
        val now = SystemClock.elapsedRealtime()
        val item = player.currentMediaItem
        val position = player.currentPosition
        val ended = player.playbackState == Player.STATE_ENDED
        val playing = !releasing && player.isPlaying
        val automatic = transition == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO ||
            transition == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT
        current?.let { session ->
            session.counter.threshold = options.threshold
            val changed = automatic || transition == Player.MEDIA_ITEM_TRANSITION_REASON_SEEK ||
                item?.mediaId != session.item.mediaId
            val listened = session.counter.sample(
                nowMs = now,
                positionMs = if (changed) beforeSeek ?: 0L else position,
                durationMs = if (changed) 0L else player.duration,
                playing = playing && !changed,
                beforeSeekMs = beforeSeek,
                completed = automatic || ended || fadingOut && !playing,
                fadingOut = fadingOut,
            )
            if (listened != null) {
                val metadata = session.item.mediaMetadata
                history.record(
                    session.id,
                    RecentListen(
                        metadata.title?.toString().orEmpty(),
                        metadata.artist?.toString().orEmpty(),
                        session.startedAt,
                        listened,
                    ),
                )
            }
            if (changed || ended || releasing) current = null
        }
        if (playing && item != null) {
            if (current == null && !fadingOut) {
                current = Session(item, ListeningCounter(options.threshold, now, position, player.duration))
            }
            handler.postDelayed(tick, 1_000L)
        }
    }

    fun fadeOut() {
        sample()
        fadingOut = true
    }

    fun release() {
        history.stopObserving(this)
        player.removeListener(this)
        finishSession()
    }

    override fun finishSession() = sample(releasing = true)

    override fun startSession() = sample()
}
