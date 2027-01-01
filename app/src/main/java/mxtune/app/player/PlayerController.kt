package mxtune.app.player

import android.content.ComponentName
import android.content.Context
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.referentialEqualityPolicy
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import mxtune.app.data.PlaylistStore
import mxtune.app.data.Track
import mxtune.app.sharing.IrohTrackReference
import kotlin.math.abs
import kotlin.math.roundToInt

internal fun removalTargetId(
    queue: List<Track>,
    removedIndex: Int,
    wasCurrent: Boolean,
    currentId: Long?,
    plannedNextId: Long?,
): Long? {
    if (removedIndex !in queue.indices) return null
    val remaining = queue.filterIndexed { index, _ -> index != removedIndex }
    if (remaining.isEmpty()) return null
    return when {
        wasCurrent ->
            plannedNextId?.takeIf { id -> remaining.any { it.id == id } }
                ?: remaining.getOrNull((removedIndex - 1).coerceAtLeast(0))?.id
        else -> currentId?.takeIf { id -> remaining.any { it.id == id } }
    } ?: remaining.first().id
}

internal enum class SharedPlaybackFailure { Connection, Closed, TrackUnavailable, Audio }

internal data class SharedPlaybackIssue(val failure: SharedPlaybackFailure, val positionMs: Long)

class PlayerController private constructor(context: Context) : SpeedTarget {
    companion object {
        const val SpeedMin = 0.25f
        const val SpeedMax = 3f
        const val SpeedStep = 0.05f
        private const val HistoryLimit = 100
        private const val PruneBatch = 16
        private const val CheckpointIntervalMs = 3_000L

        private var instance: PlayerController? = null

        internal fun get(context: Context): PlayerController =
            instance ?: PlayerController(context).also { instance = it }
    }

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("player", Context.MODE_PRIVATE)
    private val options = PlaybackPreferences.get(appContext).state
    private val playlists = PlaylistStore(appContext)
    private val savedOrder = appContext.getSharedPreferences("playback_order", Context.MODE_PRIVATE)
    private val recent = ArrayDeque<Long>()
    private var checkpointId: Long? = null
    internal var libraryTracks: List<Track> = emptyList()
    internal var activePlaylist by mutableStateOf(playlists.loadActivePlaylist().takeIf { options.value.saveQueue })
        private set
    internal var continuation by mutableStateOf(
        savedOrder.getString("continuation", null)?.takeIf { options.value.saveQueue && activePlaylist == null }
            ?.split(',')?.mapNotNull(String::toLongOrNull)
    )
        private set
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var controller: MediaController? = null
    private var connection: ListenableFuture<MediaController>? = null
    private var pendingPlay = false
    private var finishingId: Long? = null
    private var lastCheckpoint = 0L
    private val interruptedPositions = linkedMapOf<Long, Long>()
    private var queue by mutableStateOf<List<Track>>(emptyList())
    private var seekHoldUntil = 0L
    private val playlistMap = mutableListOf<Int>()
    private var currentP = -1
    private var currentCycleEndP = -1
    private val futureCycleEnds = ArrayDeque<Int>()
    private val visitedIds = mutableSetOf<Long>()
    private val historyIds = ArrayDeque<Long>()

    var isPlaying by mutableStateOf(false)
        private set
    var repeatMode by mutableStateOf(prefs.getInt("repeat_mode", Player.REPEAT_MODE_ALL))
        private set
    var shuffleEnabled by mutableStateOf(prefs.getBoolean("shuffle", false))
        private set
    var positionMs by mutableLongStateOf(0L)
        private set
    var durationMs by mutableLongStateOf(0L)
        private set
    var currentIndex by mutableStateOf(-1)
        private set
    var hasLoadedMedia by mutableStateOf(false)
        private set
    internal var sharedPlaylistTitle by mutableStateOf<String?>(null)
        private set
    internal var sharedPlaybackIssue by mutableStateOf<SharedPlaybackIssue?>(null, referentialEqualityPolicy())
        private set
    override var speed by mutableFloatStateOf(1f)
        private set
    override var changeTone by mutableStateOf(false)
        private set
    var audioLevels by mutableStateOf(FloatArray(VisualizerAudioProcessor.BandCount) { 0.12f })
        private set

    private val listener =
        object : Player.Listener {
            override fun onIsPlayingChanged(isPlayingNow: Boolean) {
                isPlaying = isPlayingNow
                if (isPlayingNow) rememberRecent()
                val c = controller
                if (c != null && hasLoadedMedia && SystemClock.uptimeMillis() >= seekHoldUntil) {
                    positionMs = c.currentPosition.coerceAtLeast(0L)
                }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val c = controller ?: return
                if (!hasLoadedMedia || mediaItem == null) return
                sharedPlaybackIssue = null
                val p = c.currentMediaItemIndex
                if (p in playlistMap.indices) {
                    val q = playlistMap[p]
                    val expectedId = queue.getOrNull(q)?.id?.toString()
                    if (expectedId != mediaItem.mediaId) {
                        val matched = queue.indexOfFirst { it.id.toString() == mediaItem.mediaId }
                        if (matched >= 0) {
                            currentIndex = matched
                            val nearest =
                                playlistMap.indices
                                    .filter { playlistMap[it] == matched }
                                    .minByOrNull { abs(it - p) }
                            if (nearest != null) currentP = nearest
                        }
                    } else {
                        currentP = p
                        currentIndex = q
                    }
                }
                if (currentIndex in queue.indices) {
                    recordTrack(currentIndex)
                    if (c.isPlaying) rememberRecent()
                    if (shuffleEnabled) {
                        advanceCycleBounds()
                        appendFutureCycles(c)
                        pruneHistory(c)
                    }
                }
                durationMs = c.duration.takeIf { it > 0 } ?: currentTrack?.durationMs ?: 0L
                positionMs = c.currentPosition.coerceAtLeast(0L)
                if (reason != Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED) {
                    resetSpeed()
                }
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO ||
                    reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT
                ) {
                    currentTrack?.let { interruptedPositions.remove(it.id) }
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                val c = controller ?: return
                if (!hasLoadedMedia) return
                durationMs = c.duration.takeIf { it > 0 } ?: currentTrack?.durationMs ?: 0L
                if (playbackState == Player.STATE_ENDED) {
                    positionMs = durationMs
                    if (finishingId != null) {
                        syncLibraryQueue(queue.filterNot { it.id == finishingId }, false)
                    } else if (c.playWhenReady && repeatMode == Player.REPEAT_MODE_OFF &&
                        options.value.continueLibrary && sharedPlaylistTitle == null
                    ) {
                        continueFromLibrary()
                    }
                }
            }

            override fun onEvents(player: Player, events: Player.Events) {
                if (events.containsAny(
                        Player.EVENT_MEDIA_ITEM_TRANSITION,
                        Player.EVENT_POSITION_DISCONTINUITY,
                        Player.EVENT_PLAY_WHEN_READY_CHANGED,
                        Player.EVENT_IS_PLAYING_CHANGED,
                        Player.EVENT_PLAYBACK_STATE_CHANGED,
                    )
                ) savePlaybackPosition()
            }

            override fun onPlayerError(error: PlaybackException) {
                if (currentTrack?.streamUri == null) return
                val failure = when (error.errorCode) {
                    PlaybackException.ERROR_CODE_IO_NO_PERMISSION -> SharedPlaybackFailure.Closed
                    PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND -> SharedPlaybackFailure.TrackUnavailable
                    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT -> SharedPlaybackFailure.Connection
                    else -> SharedPlaybackFailure.Audio
                }
                sharedPlaybackIssue = SharedPlaybackIssue(failure, controller?.currentPosition?.coerceAtLeast(0L) ?: positionMs)
            }
        }

    private fun connect() {
        if (connection != null) return
        val token = SessionToken(appContext, ComponentName(appContext, PlaybackService::class.java))
        val future = MediaController.Builder(appContext, token)
            .setListener(object : MediaController.Listener {
                override fun onDisconnected(disconnected: MediaController) {
                    if (controller !== disconnected) return
                    controller = null
                    connection = null
                    hasLoadedMedia = false
                    isPlaying = false
                }
            })
            .buildAsync()
        connection = future
        future.addListener(
            {
                val connected = runCatching { future.get() }.getOrNull()
                if (connected == null) {
                    connection = null
                } else {
                    controller = connected
                    connected.addListener(listener)
                    connected.shuffleModeEnabled = false
                    connected.repeatMode = appliedRepeatMode()
                    applyPlaybackParameters()
                    if (pendingPlay) {
                        pendingPlay = false
                        startPlay(connected)
                    }
                }
            },
            ContextCompat.getMainExecutor(appContext),
        )
    }

    init {
        SleepTimer.initialize(appContext, this)
        scope.launch {
            var previous = options.value
            options.collect { value ->
                if (value.rememberPosition != previous.rememberPosition) {
                    interruptedPositions.clear()
                    if (!value.rememberPosition) prefs.edit().remove("last_local_position_ms").apply()
                }
                if (value.saveQueue != previous.saveQueue) {
                    persistSource()
                    if (!value.saveQueue) savedOrder.edit().remove("cycle").apply()
                }
                if (!value.saveQueue && !value.rememberPosition) prefs.edit().remove("last_local_track_id").apply()
                if (value.avoidRecent != previous.avoidRecent && shuffleEnabled) refreshShuffle()
                if (previous.saveQueue != value.saveQueue || previous.rememberPosition != value.rememberPosition) {
                    checkpointId = null
                    savePlaybackPosition()
                }
                previous = value
            }
        }
        scope.launch {
            snapshotFlow { currentTrack?.id }.collectLatest { id ->
                val finished = finishingId ?: return@collectLatest
                if (id != finished) {
                    finishingId = null
                    setQueueOrder(queue.filterNot { it.id == finished })
                    controller?.repeatMode = appliedRepeatMode()
                }
            }
        }
        scope.launch {
            snapshotFlow { hasLoadedMedia && isPlaying }.collectLatest { playing ->
                if (!playing) return@collectLatest
                while (true) {
                    val c = controller ?: break
                    if (SystemClock.uptimeMillis() >= seekHoldUntil) {
                        positionMs = c.currentPosition.coerceAtLeast(0L)
                    }
                    if (SystemClock.uptimeMillis() - lastCheckpoint >= CheckpointIntervalMs) {
                        savePlaybackPosition()
                    }
                    delay(100)
                }
            }
        }
    }

    val currentTrack: Track?
        get() = queue.getOrNull(currentIndex)

    val queueSize: Int
        get() = queue.size

    val tracks: List<Track>
        get() = queue

    internal suspend fun observeAudioLevels() {
        snapshotFlow { isPlaying }.collectLatest { playing ->
            if (!playing) return@collectLatest
            while (true) {
                audioLevels = AudioLevels.levels
                delay(16)
            }
        }
    }

    internal fun selectPlaylist(name: String?) {
        activePlaylist = name
        continuation = null
        persistSource()
    }

    private fun persistSource() {
        val save = options.value.saveQueue
        playlists.saveActivePlaylist(activePlaylist.takeIf { save })
        savedOrder.edit().putString("continuation", continuation?.takeIf { save }?.joinToString(",")).apply()
    }

    private fun continueFromLibrary() {
        val id = currentTrack?.id ?: return
        val tracks = nextLibraryQueue(libraryTracks, id, recentIds())
        if (tracks.isEmpty()) return
        activePlaylist = null
        continuation = tracks.map { it.id }
        persistSource()
        playQueue(tracks, 0, null)
    }

    private fun rememberRecent() {
        val id = currentTrack?.id ?: return
        if (recent.lastOrNull() == id) return
        recent.remove(id)
        recent.addLast(id)
        if (recent.size > RecentTrackLimit) recent.removeFirst()
    }

    private fun recentIds() = if (options.value.avoidRecent) recent.toList() else emptyList()

    internal fun shuffledQueue(): List<Track> {
        val shuffled = shuffleQueue(queue)
        if (!options.value.avoidRecent || currentIndex !in queue.indices) return shuffled
        val current = queue[currentIndex]
        return listOf(current) + shuffled.filterNot { it.id == current.id }.deferRecent(recentIds()) { it.id }
    }

    fun showTracks(tracks: List<Track>) {
        val savedId = prefs.getLong("last_local_track_id", Long.MIN_VALUE)
            .takeIf { options.value.saveQueue || options.value.rememberPosition }
        val index = tracks.indexOfFirst { it.id == (currentTrack?.id ?: savedId) }.coerceAtLeast(0)
        val track = tracks.getOrNull(index) ?: return
        val restoredPosition = when {
            track.id == currentTrack?.id -> positionMs
            currentTrack == null && track.id == savedId && options.value.rememberPosition ->
                prefs.getLong("last_local_position_ms", 0L)
            else -> 0L
        }
        val restoredCycle = if (shuffleEnabled && options.value.saveQueue && currentTrack == null && track.id == savedId) {
            restoreCycle(tracks, track.id, savedOrder.getString("cycle", null).orEmpty())
        } else null
        clear()
        queue = tracks
        currentIndex = index
        positionMs = restoredPosition.coerceIn(0L, track.durationMs.coerceAtLeast(0L))
        durationMs = track.durationMs.coerceAtLeast(0L)
        recordTrack(index)
        if (restoredCycle != null) {
            playlistMap.addAll(restoredCycle.indices)
            currentP = restoredCycle.position
            currentCycleEndP = playlistMap.lastIndex
            playlistMap.take(currentP).forEach { visitedIds.add(queue[it].id) }
            appendFutureCycles(null)
        } else if (shuffleEnabled) {
            buildShufflePlan(index, emptyList())
        } else {
            buildSequentialPlan(index)
        }
    }

    fun clear() {
        checkpointId = null
        finishingId = null
        sharedPlaylistTitle = null
        sharedPlaybackIssue = null
        queue = emptyList()
        currentIndex = -1
        positionMs = 0L
        durationMs = 0L
        isPlaying = false
        hasLoadedMedia = false
        pendingPlay = false
        interruptedPositions.clear()
        playlistMap.clear()
        currentP = -1
        currentCycleEndP = -1
        futureCycleEnds.clear()
        visitedIds.clear()
        historyIds.clear()
        resetSpeed()
        audioLevels = FloatArray(VisualizerAudioProcessor.BandCount) { 0.12f }
        controller?.run {
            stop()
            clearMediaItems()
        }
    }

    fun play(tracks: List<Track>, index: Int) = playQueue(tracks, index, null)

    internal fun playShared(tracks: List<Track>, index: Int, title: String) =
        playQueue(tracks, index, title)

    private fun playQueue(tracks: List<Track>, index: Int, sharedTitle: String?) {
        if (index !in tracks.indices) return
        checkpointId = null
        val track = tracks[index]
        val nextPosition = if (track.id == currentTrack?.id) positionMs else 0L
        interruptedPositions.clear()
        finishingId = null
        sharedPlaylistTitle = sharedTitle
        sharedPlaybackIssue = null
        queue = tracks
        currentIndex = index
        durationMs = track.durationMs.coerceAtLeast(0L)
        positionMs = nextPosition
        resetSpeed()
        audioLevels = FloatArray(VisualizerAudioProcessor.BandCount) { 0.12f }
        visitedIds.clear()
        historyIds.clear()
        recordTrack(index)
        if (shuffleEnabled) {
            buildShufflePlan(index, emptyList())
        } else {
            buildSequentialPlan(index)
        }
        val c = controller
        if (c != null) {
            startPlay(c)
        } else {
            requestPlay()
        }
    }

    override fun changeSpeed(value: Float) {
        val next = quantizeSpeed(value)
        if (next == speed) return
        speed = next
        applyPlaybackParameters()
    }

    override fun updateChangeTone(enabled: Boolean) {
        if (changeTone == enabled) return
        changeTone = enabled
        applyPlaybackParameters()
    }

    private fun quantizeSpeed(value: Float): Float =
        (value.coerceIn(SpeedMin, SpeedMax) * 20f).roundToInt() / 20f

    private fun resetSpeed() {
        speed = 1f
        changeTone = false
        applyPlaybackParameters()
    }

    private fun applyPlaybackParameters() {
        val c = controller ?: return
        c.playbackParameters = PlaybackParameters(speed, if (changeTone) speed else 1f)
    }

    private fun mediaItems(tracks: List<Track>): List<MediaItem> =
        tracks.map { track ->
            val playbackUri = track.streamLocalTrackId?.let { id ->
                track.streamUri?.buildUpon()
                    ?.appendQueryParameter(IrohTrackReference.LocalTrackQuery, id.toString())
                    ?.build()
            } ?: track.uri
            MediaItem.Builder()
                .setUri(playbackUri)
                .setMediaId(track.id.toString())
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(track.title)
                        .setArtist(track.artist)
                        .setArtworkUri(track.uri.takeIf { track.streamUri == null })
                        .build(),
                )
                .build()
        }

    private fun appliedRepeatMode(): Int =
        if (SleepTimer.playlist ||
            finishingId != null && (queue.size == 1 || repeatMode == Player.REPEAT_MODE_ONE) ||
            shuffleEnabled && repeatMode != Player.REPEAT_MODE_ONE
        ) {
            Player.REPEAT_MODE_OFF
        } else {
            repeatMode
        }

    internal fun syncSleepRepeat() {
        controller?.repeatMode = appliedRepeatMode()
    }

    internal fun isLastSleepTrack(index: Int?): Boolean =
        (index ?: currentP) >= currentCycleEndP

    internal fun remainingSleepQueueMs(index: Int?, speed: Float, untilMs: Long? = null): Long {
        val start = index ?: currentP
        if (start !in playlistMap.indices || currentCycleEndP !in playlistMap.indices) return 0L
        val playback = options.value
        var previous = queue[playlistMap[start]].durationMs
        if (untilMs != null && (repeatMode == Player.REPEAT_MODE_ONE ||
                repeatMode == Player.REPEAT_MODE_ALL && queue.size == 1)
        ) return repeatedTrackEndMs(previous, untilMs)
        val wrap = untilMs != null && repeatMode == Player.REPEAT_MODE_ALL
        val count = if (wrap) playlistMap.size else currentCycleEndP - start
        var total = 0L
        for (step in 1..count) {
            val position = (start + step) % playlistMap.size
            val duration = queue[playlistMap[position]].durationMs.coerceAtLeast(0L)
            total += duration
            if (playback.crossfade) {
                val rate = if (step == 1) speed else 1f
                val overlap = overlapDurationMs(playback.seconds, previous, rate, duration)
                if (overlap >= 200L) total -= overlap
            }
            if (untilMs != null && total >= untilMs) return total
            previous = duration
        }
        return total
    }

    private fun recordTrack(index: Int) {
        val id = queue.getOrNull(index)?.id ?: return
        visitedIds.add(id)
        if (historyIds.lastOrNull() != id) {
            historyIds.addLast(id)
            while (historyIds.size > HistoryLimit) historyIds.removeFirst()
        }
    }

    private fun buildSequentialPlan(index: Int) {
        checkpointId = null
        playlistMap.clear()
        playlistMap.addAll(queue.indices)
        currentP = index.coerceIn(0, (queue.size - 1).coerceAtLeast(0))
        currentCycleEndP = queue.lastIndex
        futureCycleEnds.clear()
    }

    private fun buildShufflePlan(index: Int, prefixIds: List<Long>) {
        checkpointId = null
        val n = queue.size
        if (n == 0 || index !in 0 until n) {
            playlistMap.clear()
            currentP = -1
            currentCycleEndP = -1
            futureCycleEnds.clear()
            return
        }
        val indexById = HashMap<Long, Int>(n * 2)
        queue.forEachIndexed { i, track -> indexById[track.id] = i }
        val prefix = prefixIds.takeLast(HistoryLimit).mapNotNull { indexById[it] }
        val remaining =
            queue.indices.filter { it != index && queue[it].id !in visitedIds }.shuffled().toMutableList()
        val cycle =
            if (remaining.isEmpty()) {
                queue.indices.filter { it != index }.shuffled().toMutableList()
            } else {
                remaining
            }
        playlistMap.clear()
        playlistMap.addAll(prefix)
        playlistMap.add(index)
        playlistMap.addAll(cycle.deferRecent(recentIds()) { queue[it].id })
        currentP = prefix.size
        currentCycleEndP = playlistMap.lastIndex
        futureCycleEnds.clear()
        appendFutureCycles(null)
    }

    private fun refreshShuffle() {
        if (currentP !in playlistMap.indices || currentCycleEndP !in playlistMap.indices) return
        val from = currentP + 1
        val remaining = playlistMap.subList(from, currentCycleEndP + 1).shuffled()
        playlistMap.subList(from, playlistMap.size).clear()
        playlistMap.addAll(remaining.deferRecent(recentIds()) { queue[it].id })
        futureCycleEnds.clear()
        appendFutureCycles(null)
        controller?.takeIf { hasLoadedMedia }?.let { c ->
            c.replaceMediaItems(from, c.mediaItemCount, mediaItems(playlistMap.drop(from).map { queue[it] }))
        }
        checkpointId = null
        savePlaybackPosition()
    }

    private fun appendShuffleCyclePlan(): List<Int> {
        val n = queue.size
        if (n == 0) return emptyList()
        val lastId = playlistMap.lastOrNull()?.let { queue.getOrNull(it)?.id }
        val previous = if (options.value.avoidRecent) {
            recentIds() + playlistMap.takeLast(RecentTrackLimit).map { queue[it].id }
        } else emptyList()
        val perm = queue.indices.shuffled().deferRecent(previous) { queue[it].id }.toMutableList()
        if (perm.size > 1 && queue[perm[0]].id == lastId) {
            val first = perm[0]
            perm[0] = perm[1]
            perm[1] = first
        }
        playlistMap.addAll(perm)
        val end = playlistMap.lastIndex
        if (currentCycleEndP < 0) {
            currentCycleEndP = end
        } else {
            futureCycleEnds.addLast(end)
        }
        return perm
    }

    private fun appendFutureCycles(c: MediaController?) {
        if (!shuffleEnabled || repeatMode != Player.REPEAT_MODE_ALL) return
        val n = queue.size
        if (n == 0 || currentP !in playlistMap.indices) return
        var future = playlistMap.size - 1 - currentP
        val added = mutableListOf<Int>()
        while (future < n) {
            added.addAll(appendShuffleCyclePlan())
            val newFuture = playlistMap.size - 1 - currentP
            if (newFuture <= future) break
            future = newFuture
        }
        if (added.isNotEmpty() && c != null && hasLoadedMedia) {
            c.addMediaItems(mediaItems(added.map { queue[it] }))
        }
    }

    private fun trimFutureCycles(c: MediaController?) {
        if (currentCycleEndP < 0 || currentCycleEndP >= playlistMap.lastIndex) return
        val from = currentCycleEndP + 1
        val oldSize = playlistMap.size
        playlistMap.subList(from, oldSize).clear()
        futureCycleEnds.clear()
        if (c != null && hasLoadedMedia) {
            c.removeMediaItems(from, oldSize)
        }
    }

    private fun advanceCycleBounds() {
        while (currentCycleEndP >= 0 && currentP > currentCycleEndP && futureCycleEnds.isNotEmpty()) {
            currentCycleEndP = futureCycleEnds.removeFirst()
        }
    }

    private fun pruneHistory(c: MediaController) {
        if (!shuffleEnabled) return
        val excess = currentP - HistoryLimit
        if (excess < PruneBatch || excess >= playlistMap.size) return
        playlistMap.subList(0, excess).clear()
        currentP -= excess
        if (currentCycleEndP >= 0) currentCycleEndP -= excess
        val shifted = ArrayDeque<Int>()
        futureCycleEnds.forEach { shifted.addLast(it - excess) }
        futureCycleEnds.clear()
        futureCycleEnds.addAll(shifted)
        c.removeMediaItems(0, excess)
    }

    private fun rebuildLoadedPlaylist(
        c: MediaController,
        positionMs: Long,
        playWhenReady: Boolean,
    ) {
        if (playlistMap.isEmpty()) return
        val items = mediaItems(playlistMap.map { queue[it] })
        val startP = currentP.coerceIn(0, playlistMap.lastIndex)
        c.shuffleModeEnabled = false
        c.repeatMode = appliedRepeatMode()
        seekHoldUntil = SystemClock.uptimeMillis() + 250
        c.setMediaItems(items, startP, positionMs.coerceAtLeast(0L))
        c.prepare()
        if (playWhenReady) c.play() else c.pause()
    }

    private fun ensurePlanValid() {
        if (queue.isEmpty()) {
            playlistMap.clear()
            currentP = -1
            currentCycleEndP = -1
            futureCycleEnds.clear()
            return
        }
        if (currentIndex !in queue.indices) currentIndex = 0
        if (currentP !in playlistMap.indices || playlistMap[currentP] != currentIndex) {
            recordTrack(currentIndex)
            if (shuffleEnabled) {
                val prefix =
                    if (historyIds.lastOrNull() == queue[currentIndex].id) {
                        historyIds.dropLast(1)
                    } else {
                        historyIds.toList()
                    }
                buildShufflePlan(currentIndex, prefix)
            } else {
                buildSequentialPlan(currentIndex)
            }
        }
    }

    private fun requestPlay() {
        pendingPlay = true
        connect()
    }

    private fun startPlay(c: MediaController) {
        ensurePlanValid()
        if (queue.isEmpty()) return
        hasLoadedMedia = true
        rebuildLoadedPlaylist(c, positionMs, true)
    }

    fun playAt(index: Int) {
        val tracks = queue
        if (index !in tracks.indices) return
        if (index == currentIndex) {
            toggle()
            return
        }
        val track = tracks[index]
        val c = controller
        rememberInterruptedPosition()
        positionMs = interruptedPositions.remove(track.id) ?: 0L
        resetSpeed()
        durationMs = track.durationMs.coerceAtLeast(0L)
        audioLevels = FloatArray(VisualizerAudioProcessor.BandCount) { 0.12f }
        if (shuffleEnabled) {
            val prefix = historyIds.toList()
            visitedIds.add(track.id)
            buildShufflePlan(index, prefix)
            currentIndex = index
            recordTrack(index)
            if (c == null) {
                requestPlay()
                return
            }
            if (!hasLoadedMedia) {
                startPlay(c)
                return
            }
            rebuildLoadedPlaylist(c, positionMs, true)
            return
        }
        buildSequentialPlan(index)
        currentIndex = index
        recordTrack(index)
        if (c == null) {
            requestPlay()
            return
        }
        if (!hasLoadedMedia || c.playbackState == Player.STATE_IDLE) {
            startPlay(c)
            return
        }
        seekHoldUntil = SystemClock.uptimeMillis() + 250
        c.seekTo(index, positionMs)
        c.play()
    }

    internal fun syncLibraryQueue(tracks: List<Track>, filtered: Boolean) {
        val current = currentTrack
        val finish = filtered && current != null && (isPlaying || controller?.playWhenReady == true)
        finishingId = current?.id?.takeIf { finish }
        when {
            finish && current != null -> {
                val visible = tracks.mapTo(hashSetOf()) { it.id }
                val before = queue.take(currentIndex).count { it.id in visible }
                setQueueOrder(tracks.toMutableList().apply { add(before.coerceAtMost(size), current) })
            }
            tracks.isEmpty() -> clear()
            tracks.any { it.id == current?.id } -> setQueueOrder(tracks)
            else -> showTracks(tracks)
        }
        controller?.repeatMode = appliedRepeatMode()
    }

    fun setQueueOrder(tracks: List<Track>) {
        if (tracks == queue) return
        val currentId = currentTrack?.id
        val targetIndex = tracks.indexOfFirst { it.id == currentId }
        if (targetIndex < 0) return
        val c = controller
        val nextIds = tracks.mapTo(HashSet()) { it.id }
        val sameTracks = tracks.size == queue.size && queue.all { it.id in nextIds }
        interruptedPositions.keys.retainAll(nextIds)
        if (shuffleEnabled) {
            queue = tracks
            if (targetIndex >= 0) currentIndex = targetIndex
            if (currentIndex in tracks.indices) {
                visitedIds.add(tracks[currentIndex].id)
                val prefix =
                    if (historyIds.lastOrNull() == tracks[currentIndex].id) {
                        historyIds.dropLast(1)
                    } else {
                        historyIds.toList()
                    }
                buildShufflePlan(currentIndex, prefix)
                if (c != null && hasLoadedMedia) {
                    rebuildLoadedPlaylist(c, c.currentPosition.coerceAtLeast(0L), c.playWhenReady)
                }
            }
            return
        }
        val canMoveItems = c != null && hasLoadedMedia && sameTracks && c.mediaItemCount == queue.size
        if (c != null && canMoveItems) {
            moveQueueItems(queue, tracks, c::moveMediaItem)
        }
        queue = tracks
        currentIndex = targetIndex
        buildSequentialPlan(currentIndex)
        if (c != null && hasLoadedMedia && !canMoveItems) {
            rebuildLoadedPlaylist(c, c.currentPosition.coerceAtLeast(0L), c.playWhenReady)
        }
    }

    fun removeTrack(id: Long) {
        val index = queue.indexOfFirst { it.id == id }
        if (index < 0) return
        interruptedPositions.remove(id)
        val c = controller
        val currentId = currentTrack?.id
        val wasCurrent = currentId == id
        val wasPlaying = if (c != null && hasLoadedMedia) c.playWhenReady else isPlaying
        val savedPosition = if (c != null && hasLoadedMedia) c.currentPosition.coerceAtLeast(0L) else positionMs
        val nextId =
            if (wasCurrent) {
                if (shuffleEnabled) {
                    peekNextTrack()?.takeIf { it.id != id }?.id
                } else {
                    queue.getOrNull(index + 1)?.id
                }
            } else {
                null
            }
        val newQueue = queue.filterNot { it.id == id }
        if (newQueue.isEmpty()) {
            clear()
            return
        }
        val targetId = removalTargetId(queue, index, wasCurrent, currentId, nextId)
        val targetIndex = newQueue.indexOfFirst { it.id == targetId }.coerceAtLeast(0)
        val playAfter = if (wasCurrent) wasPlaying && nextId != null else wasPlaying
        queue = newQueue
        currentIndex = targetIndex
        visitedIds.remove(id)
        historyIds.removeAll { it == id }
        if (shuffleEnabled) {
            val prefix =
                if (historyIds.lastOrNull() == newQueue[targetIndex].id) {
                    historyIds.dropLast(1)
                } else {
                    historyIds.toList()
                }
            buildShufflePlan(targetIndex, prefix)
        } else {
            buildSequentialPlan(targetIndex)
        }
        recordTrack(targetIndex)
        if (wasCurrent) {
            positionMs = 0L
            durationMs = newQueue[targetIndex].durationMs.coerceAtLeast(0L)
            if (!playAfter) isPlaying = false
        }
        if (c != null && hasLoadedMedia) {
            rebuildLoadedPlaylist(c, if (wasCurrent) 0L else savedPosition, playAfter)
        } else if (!wasCurrent) {
            positionMs = savedPosition
        }
    }

    internal fun pause() {
        pendingPlay = false
        controller?.pause()
    }

    fun toggle() {
        val c = controller
        if (c == null) {
            if (queue.isNotEmpty()) requestPlay()
            return
        }
        sharedPlaybackIssue?.let {
            if (it.failure == SharedPlaybackFailure.Connection) retrySharedPlayback()
            return
        }
        if (!hasLoadedMedia) {
            startPlay(c)
            return
        }
        when {
            c.playWhenReady && (c.playbackState == Player.STATE_READY || c.playbackState == Player.STATE_BUFFERING) -> c.pause()
            c.playbackState == Player.STATE_ENDED -> {
                c.seekTo(0L)
                positionMs = 0L
                c.play()
            }
            c.playbackState == Player.STATE_IDLE -> {
                c.prepare()
                c.play()
            }
            else -> c.play()
        }
    }

    internal fun retrySharedPlayback() {
        val issue = sharedPlaybackIssue ?: return
        val c = controller ?: return
        sharedPlaybackIssue = null
        c.seekTo(issue.positionMs)
        c.prepare()
        c.play()
    }

    internal fun stopUnavailableSharedTrack(failure: SharedPlaybackFailure) {
        val c = controller ?: return
        if (currentTrack?.streamUri == null || sharedPlaybackIssue?.failure == failure) return
        sharedPlaybackIssue = SharedPlaybackIssue(failure, c.currentPosition.coerceAtLeast(0L))
        c.pause()
        c.stop()
    }

    fun changeRepeatMode(mode: Int) {
        val next =
            when (mode) {
                Player.REPEAT_MODE_OFF, Player.REPEAT_MODE_ONE -> mode
                else -> Player.REPEAT_MODE_ALL
            }
        if (repeatMode == next) return
        repeatMode = next
        prefs.edit().putInt("repeat_mode", next).apply()
        val c = controller
        if (c != null) {
            c.repeatMode = appliedRepeatMode()
            if (shuffleEnabled && queue.isNotEmpty()) {
                if (next == Player.REPEAT_MODE_ALL) {
                    appendFutureCycles(c)
                } else {
                    trimFutureCycles(c)
                }
            }
        } else if (shuffleEnabled && queue.isNotEmpty()) {
            if (next == Player.REPEAT_MODE_ALL) appendFutureCycles(null) else trimFutureCycles(null)
        }
    }

    fun cycleRepeat() {
        changeRepeatMode(nextRepeatMode(repeatMode))
    }

    fun changeShuffleEnabled(enabled: Boolean) {
        if (shuffleEnabled == enabled) return
        shuffleEnabled = enabled
        prefs.edit().putBoolean("shuffle", enabled).apply()
        if (queue.isEmpty()) return
        if (currentIndex !in queue.indices) return
        recordTrack(currentIndex)
        if (enabled) {
            val prefix =
                if (historyIds.lastOrNull() == queue[currentIndex].id) {
                    historyIds.dropLast(1)
                } else {
                    historyIds.toList()
                }
            buildShufflePlan(currentIndex, prefix)
        } else {
            buildSequentialPlan(currentIndex)
        }
        val c = controller
        if (c != null && hasLoadedMedia) {
            rebuildLoadedPlaylist(c, c.currentPosition.coerceAtLeast(0L), c.playWhenReady)
        }
    }

    fun toggleShuffle() {
        changeShuffleEnabled(!shuffleEnabled)
    }

    private fun previewNextIndex(): Int {
        if (queue.isEmpty()) return -1
        if (!shuffleEnabled) {
            return stepIndex(currentIndex, queue.size, 1, repeatMode == Player.REPEAT_MODE_ALL)
        }
        val nextP = currentP + 1
        if (nextP !in playlistMap.indices) return -1
        if (repeatMode != Player.REPEAT_MODE_ALL && nextP > currentCycleEndP) return -1
        return playlistMap[nextP]
    }

    private fun previewPreviousIndex(): Int {
        if (queue.isEmpty()) return -1
        if (!shuffleEnabled) {
            return stepIndex(currentIndex, queue.size, -1, repeatMode == Player.REPEAT_MODE_ALL)
        }
        val prevP = currentP - 1
        if (prevP !in playlistMap.indices) return -1
        return playlistMap[prevP]
    }

    fun peekNextTrack(): Track? = queue.getOrNull(previewNextIndex())

    fun peekPreviousTrack(): Track? = queue.getOrNull(previewPreviousIndex())

    private fun resolveNextP(): Int {
        if (queue.isEmpty()) return -1
        if (!shuffleEnabled) {
            return stepIndex(currentIndex, queue.size, 1, repeatMode == Player.REPEAT_MODE_ALL)
        }
        val c = controller
        if (repeatMode == Player.REPEAT_MODE_ALL && currentP + 1 >= playlistMap.size) {
            appendFutureCycles(c)
        }
        val nextP = currentP + 1
        return when {
            nextP !in playlistMap.indices -> -1
            repeatMode == Player.REPEAT_MODE_ALL -> nextP
            nextP <= currentCycleEndP -> nextP
            else -> -1
        }
    }

    private fun moveTo(targetP: Int, targetIndex: Int) {
        val track = queue[targetIndex]
        if (targetIndex != currentIndex) rememberInterruptedPosition()
        val nextPosition = interruptedPositions.remove(track.id) ?: 0L
        resetSpeed()
        val c = controller
        currentIndex = targetIndex
        currentP = targetP
        recordTrack(targetIndex)
        if (shuffleEnabled) advanceCycleBounds()
        positionMs = nextPosition
        durationMs = track.durationMs.coerceAtLeast(0L)
        if (c == null || !hasLoadedMedia) return
        seekHoldUntil = SystemClock.uptimeMillis() + 250
        val recover = sharedPlaybackIssue != null || c.playerError != null
        c.seekTo(targetP, nextPosition)
        if (recover) {
            c.prepare()
            c.play()
        }
    }

    private fun rememberInterruptedPosition() {
        if (!options.value.rememberPosition) return
        val track = currentTrack ?: return
        val c = controller
        val position = when {
            c == null || !hasLoadedMedia -> positionMs
            c.playbackState == Player.STATE_ENDED -> 0L
            else -> c.currentPosition.coerceAtLeast(0L)
        }
        interruptedPositions.remove(track.id)
        if (position > 0) {
            interruptedPositions[track.id] = position
            if (interruptedPositions.size > HistoryLimit) {
                interruptedPositions.remove(interruptedPositions.keys.first())
            }
        }
    }

    fun next() {
        val targetP = resolveNextP()
        if (targetP < 0) return
        val targetIndex = if (shuffleEnabled) playlistMap[targetP] else targetP
        if (targetIndex !in queue.indices) return
        moveTo(targetP, targetIndex)
    }

    fun previous() {
        if (queue.isEmpty()) return
        val targetP: Int
        val targetIndex: Int
        if (shuffleEnabled) {
            val prevP = currentP - 1
            if (prevP !in playlistMap.indices) return
            targetP = prevP
            targetIndex = playlistMap[prevP]
        } else {
            val target = stepIndex(currentIndex, queue.size, -1, repeatMode == Player.REPEAT_MODE_ALL)
            if (target !in queue.indices) return
            targetP = target
            targetIndex = target
        }
        if (targetIndex !in queue.indices) return
        moveTo(targetP, targetIndex)
    }

    fun seekToFraction(fraction: Float) {
        val c = controller ?: return
        if (!hasLoadedMedia) return
        val total = c.duration
        if (total <= 0L) return
        val target = (total * fraction.coerceIn(0f, 1f)).toLong()
        c.seekTo(target)
        positionMs = target
        seekHoldUntil = SystemClock.uptimeMillis() + 250
    }

    internal fun savePlaybackPosition() {
        val track = currentTrack?.takeIf { it.streamUri == null } ?: return
        val c = controller?.takeIf { hasLoadedMedia } ?: return
        if (c.currentMediaItem?.mediaId != track.id.toString()) return
        val position = if (c.playbackState == Player.STATE_ENDED) 0L else c.currentPosition.coerceAtLeast(0L)
        lastCheckpoint = SystemClock.uptimeMillis()
        val settings = options.value
        if (!settings.saveQueue && !settings.rememberPosition) return
        if (settings.saveQueue && checkpointId != track.id) {
            val cycle = if (shuffleEnabled && currentP in 0..currentCycleEndP && currentCycleEndP < playlistMap.size) {
                val prefix = playlistMap.subList(0, currentP).joinToString(",") { queue[it].id.toString() }
                val remaining = playlistMap.subList(currentP, currentCycleEndP + 1).joinToString(",") { queue[it].id.toString() }
                "$prefix|$remaining"
            } else null
            savedOrder.edit().putString("cycle", cycle).apply()
            checkpointId = track.id
        }
        val editor = prefs.edit().putLong("last_local_track_id", track.id)
        if (settings.rememberPosition) editor.putLong("last_local_position_ms", position)
        editor.apply()
    }
}
