package mxtune.app.ui.home

import mxtune.app.theme.pressTarget
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import mxtune.app.theme.motionSpring
import mxtune.app.theme.motionTween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import mxtune.app.R
import mxtune.app.theme.GradientArea
import mxtune.app.theme.themedBackground
import mxtune.app.data.FAVORITES_PLAYLIST_KEY
import mxtune.app.data.Playlist
import mxtune.app.data.PlaylistStore
import mxtune.app.data.Track
import mxtune.app.player.PlayerController
import mxtune.app.player.ProgressAppearance
import mxtune.app.ui.DialogButtonPosition
import mxtune.app.ui.MxDialog
import mxtune.app.ui.MxDialogButton
import mxtune.app.ui.MxIconButton
import mxtune.app.ui.PressHaptics
import mxtune.app.ui.TrackArtwork
import mxtune.app.ui.WavyProgress
import mxtune.app.ui.history.StatisticsCard
import mxtune.app.ui.history.StatisticsMorph
import mxtune.app.ui.nav.LocalMiniPlayerBottomSpace

private val ClusterCorner = 20.dp
private val SeamCorner = 4.dp
private val SeamGap = 2.dp
private val CoverSize = 104.dp
private val CoverCorner = 20.dp
private val ButtonHeight = 40.dp
private val ButtonGap = 2.dp
private val PillCorner = 20.dp
private val WideCorner = 12.dp
private val PressedCorner = 8.dp
private const val CenterWeight = 1.5f
private const val PressedWeight = 1.15f
private const val SiblingWeight = 0.9f

private val TopSegmentShape =
    RoundedCornerShape(
        topStart = ClusterCorner,
        topEnd = ClusterCorner,
        bottomStart = SeamCorner,
        bottomEnd = SeamCorner,
    )

private fun buttonSpring() =
    motionSpring<Float>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 700f)

@Composable
internal fun HomeScreen(
    player: PlayerController,
    progressAppearance: ProgressAppearance,
    activePlaylist: String?,
    revision: Int,
    onPlaylistSelected: (String?) -> Unit,
    onOpenPlayer: () -> Unit,
    statistics: StatisticsMorph,
    onCardBounds: (Rect) -> Unit,
    onArtBounds: (Rect) -> Unit,
    onInfoBounds: (Rect) -> Unit,
    onSeekBounds: (Rect) -> Unit,
    onControlsBounds: (Rect) -> Unit,
) {
    val context = LocalContext.current
    val store = remember { PlaylistStore(context) }
    val favoritesTitle = stringResource(R.string.playlists_favorites)
    val activeTitle =
        when (activePlaylist) {
            null -> stringResource(R.string.playlists_all_tracks)
            FAVORITES_PLAYLIST_KEY -> favoritesTitle
            else -> activePlaylist.orEmpty()
        }
    var showPicker by rememberSaveable { mutableStateOf(false) }
    var playlists by remember { mutableStateOf<List<Playlist>>(emptyList()) }

    LaunchedEffect(revision) { playlists = store.load() }
    LaunchedEffect(showPicker) {
        if (showPicker) playlists = store.load()
    }
    LaunchedEffect(playlists, activePlaylist) {
        if (
            activePlaylist != null &&
                activePlaylist != FAVORITES_PLAYLIST_KEY &&
                playlists.isNotEmpty() &&
                playlists.none { it.name == activePlaylist }
        ) {
            onPlaylistSelected(null)
        }
    }
    val playingSharedTrack = player.currentTrack?.streamUri != null

    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 16.dp),
    ) {
        ActivePlaylistSegment(
            name = player.sharedPlaylistTitle ?: activeTitle,
            onPick = { showPicker = true },
        )
        Spacer(Modifier.height(SeamGap))
        ActiveTrackSegment(
            track = player.currentTrack,
            progressAppearance = progressAppearance,
            isPlaying = player.isPlaying,
            positionMs = player.positionMs,
            durationMs = player.durationMs,
            onToggle = player::toggle,
            onPrevious = player::previous,
            onNext = player::next,
            onSeek = player::seekToFraction,
            level = { player.audioLevels.maxOrNull() ?: 0f },
            onOpen = onOpenPlayer,
            onCardBounds = onCardBounds,
            onArtBounds = onArtBounds,
            onInfoBounds = onInfoBounds,
            onSeekBounds = onSeekBounds,
            onControlsBounds = onControlsBounds,
        )
        Spacer(Modifier.height(SeamGap))
        StatisticsCard(statistics)
        Spacer(Modifier.height(96.dp + LocalMiniPlayerBottomSpace.current))
    }

    if (showPicker) {
        ActivePlaylistDialog(
            playlists = playlists,
            activePlaylist = activePlaylist,
            onSelect = {
                if (playingSharedTrack) player.clear()
                onPlaylistSelected(it)
                showPicker = false
            },
            onDismiss = { showPicker = false },
        )
    }
}

@Composable
private fun ActivePlaylistDialog(
    playlists: List<Playlist>,
    activePlaylist: String?,
    onSelect: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    MxDialog(
        title = stringResource(R.string.active_playlist_dialog_title),
        onDismissRequest = onDismiss,
        content = {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                PlaylistOption(
                    label = stringResource(R.string.playlists_all_tracks),
                    selected = activePlaylist == null,
                    onClick = { onSelect(null) },
                )
                PlaylistOption(
                    label = stringResource(R.string.playlists_favorites),
                    selected = activePlaylist == FAVORITES_PLAYLIST_KEY,
                    onClick = { onSelect(FAVORITES_PLAYLIST_KEY) },
                )
                playlists.forEach { playlist ->
                    PlaylistOption(
                        label = playlist.name,
                        selected = activePlaylist == playlist.name,
                        onClick = { onSelect(playlist.name) },
                    )
                }
            }
        },
        buttons = {
            MxDialogButton(
                label = stringResource(R.string.action_cancel),
                position = DialogButtonPosition.Single,
                onClick = onDismiss,
            )
        },
    )
}

@Composable
private fun PlaylistOption(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    PressHaptics(interactionSource)
    val pressScale by
        animateFloatAsState(
            targetValue = if (pressed) pressTarget(0.985f) else 1f,
            animationSpec =
                motionSpring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = 650f,
                ),
            label = "playlist-option-press",
        )
    val container by
        animateColorAsState(
            targetValue =
                when {
                    selected -> MaterialTheme.colorScheme.secondaryContainer
                    pressed -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                    else -> Color.Transparent
                },
            animationSpec = motionTween(170),
            label = "playlist-option-container",
        )
    Row(
        modifier =
            Modifier
                .graphicsLayer {
                    scaleX = pressScale
                    scaleY = pressScale
                }
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(container)
                .clickable(
                    interactionSource = interactionSource,
                    indication = LocalIndication.current,
                    onClick = onClick,
                )
                .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        AnimatedVisibility(
            visible = selected,
            enter =
                fadeIn(motionTween(140)) +
                    scaleIn(
                        initialScale = 0.7f,
                        animationSpec = motionTween(160, easing = FastOutSlowInEasing),
                    ),
            exit =
                fadeOut(motionTween(100)) +
                    scaleOut(
                        targetScale = 0.7f,
                        animationSpec = motionTween(120, easing = FastOutSlowInEasing),
                    ),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.width(8.dp))
                Icon(
                    painter = painterResource(R.drawable.ic_check),
                    contentDescription = stringResource(R.string.playlist_selected),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
private fun ActivePlaylistSegment(
    name: String,
    onPick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    PressHaptics(interactionSource)
    val pressScale by
        animateFloatAsState(
            targetValue = if (pressed) pressTarget(0.99f) else 1f,
            animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
            label = "active-playlist-press",
        )
    val container by
        animateColorAsState(
            targetValue =
                if (pressed) {
                    MaterialTheme.colorScheme.surfaceContainerHighest
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
            animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
            label = "active-playlist-container",
        )
    Row(
        modifier =
            modifier
                .graphicsLayer {
                    scaleX = pressScale
                    scaleY = pressScale
                }
                .fillMaxWidth()
                .clip(TopSegmentShape)
                .themedBackground(container, GradientArea.Surfaces)
                .clickable(
                    interactionSource = interactionSource,
                    indication = LocalIndication.current,
                    onClick = onPick,
                )
                .padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier =
                Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_nav_playlists),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
            )
        }
        Spacer(Modifier.width(12.dp))
        Text(
            text = name,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        MxIconButton(
            iconRes = R.drawable.ic_swap_horiz,
            label = stringResource(R.string.action_change_playlist),
            onClick = onPick,
        )
    }
}

@Composable
internal fun ActiveTrackSegment(
    track: Track?,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    onToggle: () -> Unit,
    onPrevious: (() -> Unit)?,
    onNext: (() -> Unit)?,
    onSeek: (Float) -> Unit,
    level: () -> Float,
    onOpen: (() -> Unit)? = null,
    onCardBounds: (Rect) -> Unit = {},
    onArtBounds: (Rect) -> Unit = {},
    onInfoBounds: (Rect) -> Unit = {},
    onSeekBounds: (Rect) -> Unit = {},
    onControlsBounds: (Rect) -> Unit = {},
    modifier: Modifier = Modifier,
    progressAppearance: ProgressAppearance,
    sampleTitle: String? = null,
) {
    val progress = if (durationMs > 0L) positionMs.toFloat() / durationMs else 0f
    val enabled = track != null || sampleTitle != null
    val shape = RoundedCornerShape(if (onOpen == null) ClusterCorner else SeamCorner)

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(shape)
                .themedBackground(
                    MaterialTheme.colorScheme.surfaceContainerHigh,
                    GradientArea.Surfaces,
                )
                .then(if (onOpen != null) Modifier.clickable(enabled = track != null, onClick = onOpen) else Modifier)
                .onGloballyPositioned { coordinates ->
                    val position = coordinates.positionInRoot()
                    val size = coordinates.size
                    onCardBounds(
                        Rect(
                            left = position.x,
                            top = position.y,
                            right = position.x + size.width,
                            bottom = position.y + size.height,
                        ),
                    )
                }
                .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TrackArtwork(
                track = track,
                modifier =
                    Modifier
                        .size(CoverSize)
                        .clip(RoundedCornerShape(CoverCorner))
                        .onGloballyPositioned { coordinates ->
                            val position = coordinates.positionInRoot()
                            val size = coordinates.size
                            onArtBounds(
                                Rect(
                                    left = position.x,
                                    top = position.y,
                                    right = position.x + size.width,
                                    bottom = position.y + size.height,
                                ),
                            )
                        },
            )
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Box(
                    Modifier.onGloballyPositioned { coordinates ->
                        val position = coordinates.positionInRoot()
                        val size = coordinates.size
                        onInfoBounds(
                            Rect(
                                left = position.x,
                                top = position.y,
                                right = position.x + size.width,
                                bottom = position.y + size.height,
                            ),
                        )
                    },
                ) {
                AnimatedContent(
                    targetState = track,
                    transitionSpec = {
                        fadeIn(motionTween(220)) togetherWith fadeOut(motionTween(140))
                    },
                    label = "active-track-info",
                    contentAlignment = Alignment.CenterStart,
                ) { animatedTrack ->
                    Column {
                        Text(
                            text = animatedTrack?.title ?: sampleTitle ?: stringResource(R.string.track_nothing_playing),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = if (animatedTrack == null) 2 else 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (animatedTrack != null || sampleTitle == null) Text(
                            text =
                                animatedTrack?.artist?.ifBlank { stringResource(R.string.artist_unknown) }
                                    ?: stringResource(R.string.track_pick_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = if (animatedTrack == null) 2 else 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                }
                Spacer(Modifier.height(10.dp))
                TrackActions(
                    playing = isPlaying,
                    enabled = enabled,
                    onTogglePlay = onToggle,
                    onPrevious = onPrevious,
                    onNext = onNext,
                    modifier =
                        Modifier.onGloballyPositioned { coordinates ->
                            val position = coordinates.positionInRoot()
                            val size = coordinates.size
                            onControlsBounds(
                                Rect(
                                    left = position.x,
                                    top = position.y,
                                    right = position.x + size.width,
                                    bottom = position.y + size.height,
                                ),
                            )
                        },
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        WavyProgress(
            progress = progress,
            playing = isPlaying,
            durationMs = durationMs,
            onSeek = onSeek.takeIf { enabled },
            level = level,
            appearance = progressAppearance,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .alpha(if (enabled) 1f else 0.38f)
                    .onGloballyPositioned { coordinates ->
                        val position = coordinates.positionInRoot()
                        val size = coordinates.size
                        onSeekBounds(
                            Rect(
                                left = position.x,
                                top = position.y,
                                right = position.x + size.width,
                                bottom = position.y + size.height,
                            ),
                        )
                    },
        )
    }
}

@Composable
internal fun TrackActions(
    playing: Boolean,
    enabled: Boolean,
    onTogglePlay: () -> Unit,
    onPrevious: (() -> Unit)?,
    onNext: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    var pressedIndex by remember { mutableIntStateOf(-1) }

    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .alpha(if (enabled) 1f else 0.38f),
        horizontalArrangement = Arrangement.spacedBy(ButtonGap),
    ) {
        TrackActionButton(
            index = 0,
            pressedIndex = pressedIndex,
            playing = playing,
            enabled = enabled && onPrevious != null,
            iconRes = R.drawable.ic_skip_previous,
            label = stringResource(R.string.action_previous),
            onClick = onPrevious ?: {},
            emphasized = false,
            onPressedChange = { pressed -> pressedIndex = if (pressed) 0 else -1 },
        )
        TrackActionButton(
            index = 1,
            pressedIndex = pressedIndex,
            playing = playing,
            enabled = enabled,
            iconRes = if (playing) R.drawable.ic_pause else R.drawable.ic_play_arrow,
            label = stringResource(if (playing) R.string.action_pause else R.string.action_play),
            onClick = onTogglePlay,
            emphasized = true,
            onPressedChange = { pressed -> pressedIndex = if (pressed) 1 else -1 },
        )
        TrackActionButton(
            index = 2,
            pressedIndex = pressedIndex,
            playing = playing,
            enabled = enabled && onNext != null,
            iconRes = R.drawable.ic_skip_next,
            label = stringResource(R.string.action_next),
            onClick = onNext ?: {},
            emphasized = false,
            onPressedChange = { pressed -> pressedIndex = if (pressed) 2 else -1 },
        )
    }
}

@Composable
private fun RowScope.TrackActionButton(
    index: Int,
    pressedIndex: Int,
    playing: Boolean,
    enabled: Boolean,
    iconRes: Int,
    label: String,
    onClick: () -> Unit,
    emphasized: Boolean,
    onPressedChange: (Boolean) -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    LaunchedEffect(pressed) { onPressedChange(pressed) }
    PressHaptics(interactionSource)

    val targetWeight =
        (if (playing && index == 1) CenterWeight else 1f) *
            when {
                pressed -> PressedWeight
                pressedIndex >= 0 -> SiblingWeight
                else -> 1f
            }
    val slotWeight by
        animateFloatAsState(
            targetValue = targetWeight,
            animationSpec = buttonSpring(),
            label = "track-button-weight",
        )
    val cornerTarget =
        when {
            pressed -> PressedCorner
            playing && index == 1 -> WideCorner
            else -> PillCorner
        }
    val corner by
        animateDpAsState(
            targetValue = cornerTarget,
            animationSpec = motionSpring(stiffness = 700f),
            label = "track-button-shape",
        )
    val container by
        animateColorAsState(
            targetValue =
                if (emphasized) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = if (pressed) 0.16f else 0.1f)
                },
            label = "track-button-container",
        )
    val content =
        if (emphasized) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    val iconScale by
        animateFloatAsState(
            targetValue = if (pressed) pressTarget(0.86f) else 1f,
            animationSpec = buttonSpring(),
            label = "track-button-icon-scale",
        )

    Box(
        modifier =
            Modifier
                .weight(slotWeight)
                .height(ButtonHeight)
                .clip(RoundedCornerShape(corner))
                .then(
                    if (emphasized) {
                        Modifier.themedBackground(container, GradientArea.Accents)
                    } else {
                        Modifier.background(container)
                    },
                )
                .clickable(
                    enabled = enabled,
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onClick,
                ),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = iconRes,
            transitionSpec = {
                (fadeIn(motionTween(160)) + scaleIn(initialScale = 0.82f)) togetherWith
                    (fadeOut(motionTween(120)) + scaleOut(targetScale = 0.82f))
            },
            label = "track-button-icon",
            modifier =
                Modifier.graphicsLayer {
                    scaleX = iconScale
                    scaleY = iconScale
                },
        ) { res ->
            Icon(
                painter = painterResource(res),
                contentDescription = label,
                tint = content,
            )
        }
    }
}
