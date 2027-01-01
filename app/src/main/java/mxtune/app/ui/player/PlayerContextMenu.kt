package mxtune.app.ui.player

import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.wrapContentSize
import kotlinx.coroutines.CancellationException
import mxtune.app.player.SleepTimer
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import mxtune.app.theme.motionTween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import dev.chrisbanes.haze.HazeState
import mxtune.app.ui.interfaceGlass
import mxtune.app.R
import mxtune.app.data.Playlist
import mxtune.app.data.PlaylistStore
import mxtune.app.data.Track
import mxtune.app.data.TrackDetails
import mxtune.app.data.loadTrackDetails
import mxtune.app.ui.DialogButtonPosition
import mxtune.app.ui.MxDialog
import mxtune.app.ui.MxDialogButton
import kotlin.math.roundToInt

private enum class PlayerMenuPage { Main, Playlists, Details, Sleep }

private val PlayerMenuWidth = 264.dp
private val MenuButtonCorner = 20.dp
private val InfoRowHeight = 72.dp
private val InfoRowCount = 10
private const val MaxPlaylistRows = 5

@Composable
internal fun PlayerContextMenu(
    open: Boolean,
    anchor: Rect?,
    track: Track?,
    store: PlaylistStore,
    hazeState: HazeState,
    dark: Boolean,
    onDismiss: () -> Unit,
    onPlaylistsChanged: () -> Unit,
    onShare: (Track) -> Unit,
    onExport: (Track) -> Unit,
    onDelete: (Track) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val scrimInteraction = remember { MutableInteractionSource() }
    val panelInteraction = remember { MutableInteractionSource() }
    var page by remember { mutableStateOf(PlayerMenuPage.Main) }
    var expanded by remember { mutableStateOf(false) }
    var started by remember { mutableStateOf(false) }
    var initialMinutes by remember { mutableStateOf<Int?>(null) }
    val expansion = remember { Animatable(0f) }
    LaunchedEffect(expanded, open) {
        if (!open) expanded = false
        expansion.animateTo(if (expanded && open) 1f else 0f, motionTween(430))
        if (started) {
            started = false
            onDismiss()
        }
    }
    var playlists by remember { mutableStateOf(emptyList<Playlist>()) }
    var showCreate by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    var details by remember(track?.id) { mutableStateOf<TrackDetails?>(null) }
    val morph by
        animateFloatAsState(
            targetValue = if (open) 1f else 0f,
            animationSpec = motionTween(GlassMenuMorphDurationMs, easing = GlassMenuSwoopEasing),
            label = "player-context-menu-morph",
        )

    LaunchedEffect(open) {
        if (open) {
            page = PlayerMenuPage.Main
            initialMinutes = null
            showCreate = false
            newName = ""
        }
    }
    LaunchedEffect(page, open) {
        if (open && page == PlayerMenuPage.Playlists) playlists = store.load()
    }
    LaunchedEffect(page, track?.id) {
        val current = track
        if (page == PlayerMenuPage.Details && current != null && details == null) {
            details = loadTrackDetails(context, current)
        }
    }
    BackHandler(enabled = open && !expanded) {
        if (page != PlayerMenuPage.Main) page = PlayerMenuPage.Main else onDismiss()
    }
    PredictiveBackHandler(enabled = open && expanded) { events ->
        try {
            events.collect { expansion.snapTo(1f - it.progress * 0.75f) }
            expanded = false
        } catch (_: CancellationException) {
            expansion.animateTo(1f, motionTween(220))
        }
    }

    if (!open && morph <= 0.001f) return
    val anchorRect = anchor ?: return
    BoxWithConstraints(modifier.fillMaxSize()) {
        val mainHeight =
            GlassMenuPadding * 2 +
                (GlassMenuRowHeight * 6 + GlassMenuSeam * 5) +
                GlassMenuGap +
                GlassMenuRowHeight
        val playlistRowCount = if (track != null) playlists.size else 0
        val visiblePlaylistRows = playlistRowCount.coerceIn(0, MaxPlaylistRows)
        val playlistListHeight =
            if (visiblePlaylistRows > 0) {
                GlassMenuRowHeight * visiblePlaylistRows +
                    GlassMenuSeam * (visiblePlaylistRows - 1)
            } else {
                0.dp
            }
        val playlistsHeight =
            GlassMenuPadding * 2 +
                GlassMenuRowHeight +
                GlassMenuGap +
                playlistListHeight +
                (if (visiblePlaylistRows > 0) GlassMenuGap else 0.dp) +
                GlassMenuRowHeight
        val detailsHeight =
            GlassMenuPadding * 2 +
                GlassMenuRowHeight +
                GlassMenuGap +
                InfoRowHeight * InfoRowCount +
                GlassMenuSeam * (InfoRowCount - 1)
        val targetHeightDp =
            when (page) {
                PlayerMenuPage.Main -> mainHeight
                PlayerMenuPage.Playlists -> playlistsHeight
                PlayerMenuPage.Details -> detailsHeight
                PlayerMenuPage.Sleep -> sleepMenuHeight
            }
        val availableHeightPx =
            (constraints.maxHeight - anchorRect.top - with(density) { 12.dp.toPx() })
                .coerceAtLeast(anchorRect.height)
        val targetHeightPx =
            minOf(with(density) { targetHeightDp.toPx() }, availableHeightPx)
        val animatedHeightPx by
            animateFloatAsState(
                targetValue = targetHeightPx,
                animationSpec = motionTween(GlassMenuMorphDurationMs, easing = GlassMenuSwoopEasing),
                label = "player-context-menu-height",
            )
        val menuWidthPx = with(density) { PlayerMenuWidth.toPx() }
        val reveal = expansion.value
        val fullWidth = maxWidth
        val fullHeight = maxHeight
        val baseWidth = lerp(anchorRect.width, menuWidthPx, morph)
        val panelWidthPx = lerp(baseWidth, constraints.maxWidth.toFloat(), reveal)
        val panelHeightPx = lerp(lerp(anchorRect.height, animatedHeightPx, morph), constraints.maxHeight.toFloat(), reveal)
        val panelLeftPx = lerp(anchorRect.right - baseWidth, 0f, reveal)
        val panelTopPx = lerp(anchorRect.top, 0f, reveal)
        val cornerPx =
            with(density) {
                lerp(MenuButtonCorner.value, GlassMenuCorner.value, morph).dp.toPx()
            }
        val shape = RoundedCornerShape(with(density) { (cornerPx * (1f - reveal)).toDp() })
        val buttonBackground = scheme.onSurface.copy(alpha = 0.1f)
        val glassBackground = scheme.surface.copy(alpha = GlassMenuGlassAlpha)
        val background = lerpColor(lerpColor(buttonBackground, glassBackground, morph), scheme.surface, reveal)
        val contentAlpha = ((morph - 0.75f) / 0.25f).coerceIn(0f, 1f) * (1f - reveal * 3f).coerceAtLeast(0f)

        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(
                        Color.Black.copy(
                            alpha = (if (dark) GlassMenuScrimDark else GlassMenuScrimLight) * morph,
                        ),
                    )
                    .clickable(
                        interactionSource = scrimInteraction,
                        indication = null,
                        enabled = open,
                        onClick = { if (expanded) expanded = false else onDismiss() },
                    ),
        ) {
            Box(
                modifier =
                    Modifier
                        .offset { IntOffset(panelLeftPx.roundToInt(), panelTopPx.roundToInt()) }
                        .size(
                            with(density) { panelWidthPx.toDp() },
                            with(density) { panelHeightPx.toDp() },
                        )
                        .clip(shape)
                        .then(
                            if (morph > 0.001f && reveal < 1f) {
                                Modifier.interfaceGlass(hazeState)
                            } else {
                                Modifier
                            },
                        )
                        .background(background)
                        .clickable(
                            interactionSource = panelInteraction,
                            indication = null,
                            onClick = {},
                        ),
            ) {
                if (contentAlpha > 0f) {
                    Box(Modifier.fillMaxSize().alpha(contentAlpha)) {
                        Crossfade(
                            targetState = page,
                            animationSpec = motionTween(170),
                            label = "player-context-menu-page",
                            modifier = Modifier.fillMaxSize(),
                        ) { current ->
                            when (current) {
                                PlayerMenuPage.Main ->
                                    PlayerMenuMain(
                                        track = track,
                                        onShare = {
                                            val currentTrack = track
                                            if (currentTrack != null) {
                                                onDismiss()
                                                onShare(currentTrack)
                                            }
                                        },
                                        onPlaylists = {
                                            page = PlayerMenuPage.Playlists
                                        },
                                        onDetails = {
                                            page = PlayerMenuPage.Details
                                        },
                                        onSleep = { page = PlayerMenuPage.Sleep },
                                        onOpenSettings = {
                                            onDismiss()
                                            onOpenSettings()
                                        },
                                        onExport = {
                                            val currentTrack = track
                                            if (currentTrack != null) {
                                                onDismiss()
                                                onExport(currentTrack)
                                            }
                                        },
                                        onDelete = {
                                            val currentTrack = track
                                            if (currentTrack != null) {
                                                onDismiss()
                                                onDelete(currentTrack)
                                            }
                                        },
                                    )
                                PlayerMenuPage.Sleep ->
                                    SleepTimerMenu(
                                        chosen = initialMinutes,
                                        onChoose = { initialMinutes = it },
                                        onBack = { page = PlayerMenuPage.Main },
                                        onDismiss = onDismiss,
                                        onAdvanced = { expanded = true },
                                    )
                                PlayerMenuPage.Playlists ->
                                    PlayerMenuPlaylists(
                                        playlists = playlists,
                                        track = track,
                                        onBack = { page = PlayerMenuPage.Main },
                                        onToggle = { playlist ->
                                            val currentTrack = track
                                            if (currentTrack != null) {
                                                if (currentTrack.id in playlist.trackIds) {
                                                    store.removeTracks(playlist.name, listOf(currentTrack.id))
                                                } else {
                                                    store.addTracks(playlist.name, listOf(currentTrack.id))
                                                }
                                                playlists = store.load()
                                                onPlaylistsChanged()
                                            }
                                        },
                                        onCreate = {
                                            newName = ""
                                            showCreate = true
                                        },
                                    )
                                PlayerMenuPage.Details ->
                                    PlayerMenuDetails(
                                        track = track,
                                        details = details,
                                        onBack = { page = PlayerMenuPage.Main },
                                    )
                            }
                        }
                    }
                }
                if (reveal > 0f) {
                    Box(
                        Modifier.wrapContentSize(Alignment.TopStart, unbounded = true)
                            .requiredSize(fullWidth, fullHeight)
                            .alpha(((reveal - 0.25f) / 0.75f).coerceIn(0f, 1f)),
                    ) {
                        SleepTimerScreen(
                            initialMinutes = initialMinutes,
                            onBack = { expanded = false },
                            onStarted = {
                                started = true
                                expanded = false
                            },
                        )
                    }
                }
            }
        }
    }

    if (showCreate) {
        val trimmedName = newName.trim()
        val nameTaken = trimmedName.isNotEmpty() && playlists.any { it.name == trimmedName }
        MxDialog(
            title = stringResource(R.string.playlist_dialog_title),
            onDismissRequest = {
                showCreate = false
                newName = ""
            },
            content = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.playlist_dialog_hint)) },
                    isError = nameTaken,
                    supportingText =
                        if (nameTaken) {
                            { Text(stringResource(R.string.playlist_name_taken)) }
                        } else {
                            null
                        },
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            buttons = {
                MxDialogButton(
                    label = stringResource(R.string.action_cancel),
                    position = DialogButtonPosition.Start,
                    onClick = {
                        showCreate = false
                        newName = ""
                    },
                )
                MxDialogButton(
                    label = stringResource(R.string.action_create),
                    position = DialogButtonPosition.End,
                    enabled = trimmedName.isNotEmpty() && !nameTaken,
                    contentColor = MaterialTheme.colorScheme.primary,
                    onClick = {
                        val currentTrack = track
                        if (currentTrack != null && store.create(trimmedName)) {
                            store.addTracks(trimmedName, listOf(currentTrack.id))
                            playlists = store.load()
                            onPlaylistsChanged()
                        }
                        newName = ""
                        showCreate = false
                    },
                )
            },
        )
    }
}

@Composable
private fun PlayerMenuMain(
    track: Track?,
    onSleep: () -> Unit,
    onShare: () -> Unit,
    onPlaylists: () -> Unit,
    onDetails: () -> Unit,
    onExport: () -> Unit,
    onDelete: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val hasTrack = track != null
    Column(Modifier.fillMaxSize().padding(GlassMenuPadding).verticalScroll(rememberScrollState())) {
        Column(verticalArrangement = Arrangement.spacedBy(GlassMenuSeam)) {
            GlassMenuRow(
                label = stringResource(R.string.playlist_share),
                iconRes = R.drawable.ic_share,
                first = true,
                last = false,
                enabled = hasTrack,
                onClick = onShare,
            )
            GlassMenuRow(
                label = stringResource(R.string.selection_add),
                iconRes = R.drawable.ic_playlist_add,
                first = false,
                last = false,
                enabled = hasTrack,
                onClick = onPlaylists,
            )
            GlassMenuRow(
                label = stringResource(R.string.track_details),
                iconRes = R.drawable.ic_info,
                first = false,
                last = false,
                enabled = hasTrack,
                onClick = onDetails,
            )
            GlassMenuRow(
                label = stringResource(R.string.track_export),
                iconRes = R.drawable.ic_download,
                first = false,
                last = false,
                enabled = hasTrack,
                onClick = onExport,
            )
            GlassMenuRow(
                label = sleepMenuLabel(),
                iconRes = R.drawable.ic_bedtime,
                first = false,
                last = false,
                selected = SleepTimer.active,
                morphOnPress = true,
                onClick = onSleep,
            )
            GlassMenuRow(
                label = stringResource(R.string.player_settings),
                iconRes = R.drawable.ic_nav_settings,
                first = false,
                last = true,
                onClick = onOpenSettings,
            )
        }
        Spacer(Modifier.height(GlassMenuGap))
        GlassMenuRow(
            label = stringResource(R.string.playlist_delete),
            iconRes = R.drawable.ic_delete,
            first = true,
            last = true,
            enabled = hasTrack,
            tint = MaterialTheme.colorScheme.error,
            onClick = onDelete,
        )
    }
}

@Composable
private fun PlayerMenuPlaylists(
    playlists: List<Playlist>,
    track: Track?,
    onBack: () -> Unit,
    onToggle: (Playlist) -> Unit,
    onCreate: () -> Unit,
) {
    Column(Modifier.fillMaxSize().padding(GlassMenuPadding)) {
        GlassMenuRow(
            label = stringResource(R.string.search_back),
            iconRes = R.drawable.ic_arrow_back,
            first = true,
            last = true,
            onClick = onBack,
        )
        Spacer(Modifier.height(GlassMenuGap))
        if (playlists.isNotEmpty() && track != null) {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(GlassMenuSeam),
            ) {
                playlists.forEachIndexed { index, playlist ->
                    val selected = track.id in playlist.trackIds
                    GlassMenuRow(
                        label = playlist.name,
                        iconRes = R.drawable.ic_nav_playlists,
                        first = index == 0,
                        last = index == playlists.lastIndex,
                        selected = selected,
                        trailingRes = if (selected) R.drawable.ic_check else null,
                        onClick = { onToggle(playlist) },
                    )
                }
            }
            Spacer(Modifier.height(GlassMenuGap))
        }
        GlassMenuRow(
            label = stringResource(R.string.playlists_create),
            iconRes = R.drawable.ic_add,
            first = true,
            last = true,
            onClick = onCreate,
        )
    }
}

@Composable
private fun PlayerMenuDetails(
    track: Track?,
    details: TrackDetails?,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    Column(Modifier.fillMaxSize().padding(GlassMenuPadding)) {
        GlassMenuRow(
            label = stringResource(R.string.search_back),
            iconRes = R.drawable.ic_arrow_back,
            first = true,
            last = true,
            onClick = onBack,
        )
        Spacer(Modifier.height(GlassMenuGap))
        if (track == null) {
            Box(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.track_detail_empty),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else if (details == null) {
            Box(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.track_detail_loading),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            val empty = stringResource(R.string.track_detail_empty)
            val title = track.title.ifBlank { details.title.ifBlank { empty } }
            val artist =
                track.artist.ifBlank {
                    details.artist.ifBlank { stringResource(R.string.artist_unknown) }
                }
            val album = details.album.ifBlank { empty }
            val durationMs = track.durationMs.takeIf { it > 0L } ?: details.durationMs
            val format = details.format.ifBlank { empty }
            val bitrate =
                details.bitrateKbps?.let { stringResource(R.string.track_detail_bitrate_value, it) }
                    ?: empty
            val sampleRate =
                details.sampleRateHz?.let {
                    stringResource(R.string.track_detail_sample_rate_value, formatSampleRate(it))
                } ?: empty
            val channels =
                when (val count = details.channels) {
                    1 -> stringResource(R.string.track_detail_channels_mono)
                    2 -> stringResource(R.string.track_detail_channels_stereo)
                    null -> empty
                    else -> stringResource(R.string.track_detail_channels_value, count)
                }
            val size =
                details.sizeBytes?.let { Formatter.formatShortFileSize(context, it) } ?: empty
            val path = track.path.ifBlank { empty }
            val rows =
                listOf(
                    stringResource(R.string.track_detail_title) to title,
                    stringResource(R.string.track_detail_artist) to artist,
                    stringResource(R.string.track_detail_album) to album,
                    stringResource(R.string.track_detail_duration) to formatDetailDuration(durationMs),
                    stringResource(R.string.track_detail_format) to format,
                    stringResource(R.string.track_detail_bitrate) to bitrate,
                    stringResource(R.string.track_detail_sample_rate) to sampleRate,
                    stringResource(R.string.track_detail_channels) to channels,
                    stringResource(R.string.track_detail_size) to size,
                    stringResource(R.string.track_detail_path) to path,
                )
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(GlassMenuSeam),
            ) {
                rows.forEachIndexed { index, (label, value) ->
                    GlassMenuInfoRow(
                        label = label,
                        value = value,
                        first = index == 0,
                        last = index == rows.lastIndex,
                    )
                }
            }
        }
    }
}

@Composable
private fun GlassMenuInfoRow(
    label: String,
    value: String,
    first: Boolean,
    last: Boolean,
) {
    val outer = GlassMenuOuterCorner.value
    val inner = GlassMenuInnerCorner.value
    val shape =
        RoundedCornerShape(
            topStart = (if (first) outer else inner).dp,
            topEnd = (if (first) outer else inner).dp,
            bottomStart = (if (last) outer else inner).dp,
            bottomEnd = (if (last) outer else inner).dp,
        )
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(InfoRowHeight)
                .clip(shape)
                .background(glassMenuRowColor().copy(alpha = 0.6f))
                .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun formatSampleRate(hz: Int): String {
    val whole = hz / 1000
    val tenthsRaw = ((hz % 1000) + 50) / 100
    val wholeRounded = if (tenthsRaw >= 10) whole + 1 else whole
    val tenths = if (tenthsRaw >= 10) 0 else tenthsRaw
    return if (tenths == 0) wholeRounded.toString() else "$wholeRounded,$tenths"
}

private fun formatDetailDuration(durationMs: Long): String {
    val totalSeconds = (durationMs / 1000).coerceAtLeast(0)
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%d:%02d".format(minutes, seconds)
    }
}
