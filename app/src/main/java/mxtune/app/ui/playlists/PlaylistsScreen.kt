package mxtune.app.ui.playlists

import mxtune.app.ui.movingBlur
import mxtune.app.ui.coverParallax
import mxtune.app.theme.pressTarget
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import mxtune.app.theme.motionSpring
import mxtune.app.theme.motionTween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.core.content.FileProvider
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.CancellationException
import mxtune.app.R
import mxtune.app.theme.GradientArea
import mxtune.app.theme.themedBackground
import mxtune.app.data.FAVORITES_PLAYLIST_KEY
import mxtune.app.ui.LibraryState
import mxtune.app.data.Playlist
import mxtune.app.data.PlaylistSort
import mxtune.app.data.PlaylistStore
import mxtune.app.data.Track
import mxtune.app.data.applyTrackOrder
import mxtune.app.data.buildM3u
import mxtune.app.data.filterLibraryTracks
import mxtune.app.data.writeM3u
import mxtune.app.data.m3uFileName
import mxtune.app.player.PlayerController
import mxtune.app.sharing.ALL_TRACKS_SHARE_KEY
import mxtune.app.sharing.ReceivedPlaylist
import mxtune.app.sharing.ReceivedPlaylistStatus
import mxtune.app.sharing.playbackTracks
import mxtune.app.ui.ClusterMorphShape
import mxtune.app.ui.ClusterPosition
import mxtune.app.ui.ClusterRow
import mxtune.app.ui.DialogButtonPosition
import mxtune.app.ui.CardBlur
import mxtune.app.ui.LocalOverlayHost
import mxtune.app.ui.MxDialog
import mxtune.app.ui.MxDialogButton
import mxtune.app.ui.NavTransition
import mxtune.app.ui.PressHaptics
import mxtune.app.ui.PushPopLayers
import mxtune.app.ui.SheetCorner
import mxtune.app.ui.TrackArtwork
import mxtune.app.ui.nav.LocalMiniPlayerBottomSpace
import mxtune.app.ui.rememberClickHaptics
import mxtune.app.ui.topbar.MxTopBar
import mxtune.app.ui.topbar.MxTopBarAction
import mxtune.app.ui.topbar.TopBarContent
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import kotlin.math.exp
import kotlin.math.roundToInt

private val SeamGap = 2.dp
private val ArtworkCorner = 12.dp
private val SelectMarkSize = 40.dp
private val ListBottomPadding = 96.dp
private val PlayingBarCount = 5
private val RowToolSize = 48.dp
private val RowHandleHitZone = 64.dp
private val TrackDragEdgeZone = 72.dp
private val TrackDragMaxScrollSpeed = 900.dp
private val TrackRowInnerCorner = 4.dp
private val TrackRowOuterCorner = 20.dp
private const val TrackDragLongPressMs = 250L
private const val TrackDragSettleMs = 220
private const val TrackRowMorphMs = 220

private class TrackRowMorphShape(
    private val topOuter: Float,
    private val bottomOuter: Float,
    private val pill: Float,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val inner = with(density) { TrackRowInnerCorner.toPx() }
        val outer = with(density) { TrackRowOuterCorner.toPx() }
        val full = minOf(size.width, size.height) * 0.5f
        val pillFraction = pill.coerceIn(0f, 1f)
        val topBase = inner + (outer - inner) * topOuter.coerceIn(0f, 1f)
        val bottomBase = inner + (outer - inner) * bottomOuter.coerceIn(0f, 1f)
        val top = topBase + (full - topBase) * pillFraction
        val bottom = bottomBase + (full - bottomBase) * pillFraction
        return Outline.Rounded(
            RoundRect(
                rect = Rect(0f, 0f, size.width, size.height),
                topLeft = CornerRadius(top),
                topRight = CornerRadius(top),
                bottomRight = CornerRadius(bottom),
                bottomLeft = CornerRadius(bottom),
            ),
        )
    }
}

private sealed interface PlaylistMenuTarget {
    val anchor: Rect

    data class Tracks(override val anchor: Rect) : PlaylistMenuTarget

    data class Playlists(override val anchor: Rect) : PlaylistMenuTarget

    data class Sort(override val anchor: Rect) : PlaylistMenuTarget
}

internal data class PlaylistSharePage(val id: String, val name: String)

@Composable
private fun PlaylistBackFrame(bar: TopBarContent?, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        if (bar != null) {
            MxTopBar(title = bar.title, leftAction = bar.leftAction, rightActions = bar.rightActions)
        }
        val sheet = if (bar == null) Modifier else Modifier
            .clip(RoundedCornerShape(topStart = SheetCorner, topEnd = SheetCorner))
            .themedBackground(MaterialTheme.colorScheme.surfaceContainer, GradientArea.Surfaces)
            .padding(16.dp)
        Box(Modifier.fillMaxWidth().weight(1f).then(sheet)) { content() }
    }
}

@Composable
private fun PlaylistPages(
    shareTransition: NavTransition<PlaylistSharePage?>,
    browsingTransition: NavTransition<Boolean>,
    rootBar: TopBarContent?,
    browsingBar: TopBarContent?,
    shareBar: TopBarContent?,
    playlists: List<Playlist>,
    modifier: Modifier,
    content: @Composable (Boolean) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val background = if (rootBar != null) scheme.surfaceDim else scheme.surfaceContainer
    PushPopLayers(
        shareTransition,
        modifier,
        layerBackground = background,
        backPreviewBlur = CardBlur,
        contentKey = { it?.id.orEmpty() },
    ) { page ->
        if (page == null) {
            PushPopLayers(
                browsingTransition,
                Modifier.fillMaxSize(),
                layerBackground = background,
                backPreviewBlur = CardBlur,
                contentKey = { it },
            ) { details ->
                PlaylistBackFrame(if (details) browsingBar else rootBar) { content(details) }
            }
        } else {
            PlaylistBackFrame(shareBar) {
                PlaylistShareScreen(page, playlists, ListBottomPadding + LocalMiniPlayerBottomSpace.current)
            }
        }
    }
}

@Composable
internal fun PlaylistsScreen(
    library: LibraryState,
    player: PlayerController,
    favoriteIds: Set<Long>,
    revision: Int = 0,
    onTitleChange: (String?) -> Unit,
    activePlaylist: String?,
    onPlaylistSelected: (String?) -> Unit,
    selection: Set<Long>,
    onSelectionChange: (Set<Long>) -> Unit,
    onTopBarActions: (MxTopBarAction?, List<MxTopBarAction>?) -> Unit,
    hazeState: HazeState,
    receivedEntries: List<ReceivedPlaylist>,
    receivedOpenRequest: String?,
    onReceivedOpenConsumed: () -> Unit,
    onReceivedRemove: (String) -> Unit,
    externalPickFor: String? = null,
    onExternalPickConsumed: () -> Unit = {},
    searchActive: Boolean = false,
    searchQuery: String = "",
    onSearchActiveChange: (Boolean) -> Unit = {},
    onSearchQueryChange: (String) -> Unit = {},
    onOpenPlayer: (Rect?, Rect?) -> Unit = { _, _ -> },
    topBarActionBounds: Rect? = null,
    browsingTransition: NavTransition<Boolean>,
    shareTransition: NavTransition<PlaylistSharePage?>,
    backPreview: Boolean,
    active: Boolean,
    rootTitle: String,
    updatesAction: MxTopBarAction,
    onTopBarSpecs: (TopBarContent, TopBarContent?) -> Unit,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val spatialSpec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    val sharingPage = shareTransition.current
    val sharingLayerVisible = sharingPage != null || shareTransition.active
    val scope = rememberCoroutineScope()
    val store = remember { PlaylistStore(context) }
    val overlayHost = LocalOverlayHost.current
    val permission = library.permission
    val granted = library.granted
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { library.refresh() }
    val tracks = library.tracks.orEmpty()
    var playlists by remember { mutableStateOf(store.load()) }
    var sortMode by remember { mutableStateOf(store.loadSort()) }
    var allTracksOpen by rememberSaveable { mutableStateOf(false) }
    var favoritesOpen by rememberSaveable { mutableStateOf(false) }
    var openPlaylist by rememberSaveable { mutableStateOf<String?>(null) }
    var pickForPlaylist by rememberSaveable { mutableStateOf<String?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var showCreate by rememberSaveable { mutableStateOf(false) }
    var createFromSelection by remember { mutableStateOf(false) }
    var newName by rememberSaveable { mutableStateOf("") }
    var playlistSelection by remember { mutableStateOf<Set<String>>(emptySet()) }
    var sortButtonBounds by remember { mutableStateOf<Rect?>(null) }
    var renamePlaylist by remember { mutableStateOf<String?>(null) }
    var renameValue by remember { mutableStateOf("") }
    var deleteTargets by remember { mutableStateOf<List<String>>(emptyList()) }
    var deleteTrackRequest by remember { mutableStateOf<Pair<Set<Long>, Boolean>?>(null) }
    var pendingTrackDeleteIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var pendingExport by remember { mutableStateOf<Pair<String, String>?>(null) }
    var exportIsTracks by remember { mutableStateOf(false) }
    var playlistMenu by remember { mutableStateOf<PlaylistMenuTarget?>(null) }
    var allTracksOrder by remember { mutableStateOf(store.loadBuiltInOrder(null)) }
    var favoritesOrder by remember { mutableStateOf(store.loadBuiltInOrder(FAVORITES_PLAYLIST_KEY)) }
    LaunchedEffect(revision) {
        if (revision > 0) {
            playlists = store.load()
            allTracksOrder = store.loadBuiltInOrder(null)
            favoritesOrder = store.loadBuiltInOrder(FAVORITES_PLAYLIST_KEY)
        }
    }
    val exportLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("audio/x-mpegurl")) { uri ->
            val payload = pendingExport
            pendingExport = null
            if (uri != null && payload != null) {
                val exportingTracks = exportIsTracks
                scope.launch {
                    val saved = writeM3u(payload.second) { context.contentResolver.openOutputStream(uri) }
                    val message = when {
                        !saved -> R.string.playlist_export_failed
                        exportingTracks -> R.string.tracks_exported
                        else -> R.string.playlist_exported
                    }
                    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                }
            }
        }
    val deleteFilesLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
            val ids = pendingTrackDeleteIds
            pendingTrackDeleteIds = emptySet()
            if (result.resultCode == Activity.RESULT_OK && ids.isNotEmpty()) {
                store.removeTrackIds(ids)
                playlists = store.load()
                onSelectionChange(emptySet())
                library.refresh()
            }
        }

    val allTracksTitle = stringResource(R.string.playlists_all_tracks)
    val favoritesTitle = stringResource(R.string.playlists_favorites)
    val pickTitle = stringResource(R.string.playlist_pick_title)
    val addTracksLabel = stringResource(R.string.playlist_add_tracks)
    val createLabel = stringResource(R.string.playlists_create)
    val closeLabel = stringResource(R.string.action_close)
    val sortLabel = stringResource(R.string.playlists_sort)
    val actionsLabel = stringResource(R.string.playlist_actions)
    val searchLabel = stringResource(R.string.nav_search)
    val selectAllLabel = stringResource(R.string.playlists_select_all)
    val clearSelectionLabel = stringResource(R.string.playlists_clear_selection)
    val exitSelectionLabel = stringResource(R.string.action_exit_selection)
    val selectionCountText = stringResource(R.string.selection_count, playlistSelection.size)
    val trackSelectionCountText = stringResource(R.string.selection_count, selection.size)
    val trackActionsTitle = stringResource(R.string.track_actions_title)
    var openedReceivedId by rememberSaveable { mutableStateOf<String?>(null) }
    var closedReceivedId by rememberSaveable { mutableStateOf<String?>(null) }
    val openedReceived = receivedEntries.firstOrNull { it.id == openedReceivedId }
    val defaultName = stringResource(R.string.received_playlist_default)
    val titlePattern = stringResource(R.string.received_playlist_name)
    val occupiedNames = playlists.mapTo(mutableSetOf()) { it.name.lowercase() }
    val receivedTitles = receivedEntries.associate { entry ->
        val title = titlePattern.format(entry.name.ifBlank { defaultName }, entry.nickname)
        var candidate = title
        var number = 2
        while (!occupiedNames.add(candidate.lowercase())) {
            candidate = "$title ($number)"
            number++
        }
        entry.id to candidate
    }
    val openedPlaylist = playlists.firstOrNull { it.name == openPlaylist }
    val picking = pickForPlaylist != null
    val browsing = openedReceived != null || allTracksOpen || favoritesOpen || openedPlaylist != null || picking
    val viewingPlaylist = openedPlaylist != null && !allTracksOpen && !favoritesOpen && !picking
    val tracksById = remember(tracks) { tracks.associateBy { it.id } }
    val favoritesTracks =
        remember(tracks, favoriteIds, favoritesOrder) {
            applyTrackOrder(tracks.filter { it.id in favoriteIds }, favoritesOrder)
        }
    val allTracksOrdered = remember(tracks, allTracksOrder) { applyTrackOrder(tracks, allTracksOrder) }
    val queue =
        when {
            picking -> tracks
            favoritesOpen -> favoritesTracks
            allTracksOpen -> allTracksOrdered
            openedPlaylist != null -> remember(openedPlaylist.trackIds, tracksById) {
                openedPlaylist.trackIds.mapNotNull { tracksById[it] }
            }
            else -> tracks
        }
    val displayedQueue =
        remember(queue, searchQuery, searchActive) {
            if (searchActive) filterLibraryTracks(queue, searchQuery) else queue
        }
    val sortedPlaylists =
        remember(playlists, sortMode, tracksById) {
            val visible = playlists.map { playlist ->
                playlist.copy(trackIds = playlist.trackIds.filter { it in tracksById })
            }
            when (sortMode) {
                PlaylistSort.NameAsc -> visible.sortedBy { it.name.lowercase() }
                PlaylistSort.NameDesc -> visible.sortedByDescending { it.name.lowercase() }
                PlaylistSort.TrackCount -> visible.sortedByDescending { it.trackIds.size }
                null -> visible
            }
        }
    val playlistSelectionMode = playlistSelection.isNotEmpty()
    val trackSelectionMode = selection.isNotEmpty()
    val selectedTracks = remember(queue, selection) {
        if (selection.isEmpty()) emptyList() else queue.filter { it.id in selection }
    }
    val selectedPlaylists = remember(sortedPlaylists, playlistSelection) {
        if (playlistSelection.isEmpty()) emptyList() else sortedPlaylists.filter { it.name in playlistSelection }
    }
    val mergeTarget =
        run {
            val firstIndex = sortedPlaylists.indexOfFirst { it.name in playlistSelection }
            if (firstIndex > 0) sortedPlaylists[firstIndex - 1] else null
        }

    val clearBrowsingFlags: () -> Unit = {
        openedReceivedId = null
        onSelectionChange(emptySet())
        onSearchActiveChange(false)
        onSearchQueryChange("")
        if (favoritesOpen) favoritesOpen = false
        if (allTracksOpen) allTracksOpen = false
        if (openedPlaylist != null) {
            openPlaylist = null
            if (pickForPlaylist != null) pickForPlaylist = null
        }
    }
    val closeBrowsing: () -> Unit = {
        if (browsing) {
            browsingTransition.navigateTo(
                target = false,
                enterFromRight = false,
                incomingOnTop = false,
                spec = spatialSpec,
                onDone = clearBrowsingFlags,
            )
        } else {
            clearBrowsingFlags()
        }
    }
    fun openReceived(entry: ReceivedPlaylist) {
        if (entry.status == ReceivedPlaylistStatus.Closed) {
            closedReceivedId = entry.id
            return
        }
        if (sharingPage != null || shareTransition.active) shareTransition.snap(null)
        clearBrowsingFlags()
        playlistSelection = emptySet()
        pickForPlaylist = null
        openedReceivedId = entry.id
        if (!browsingTransition.current) {
            browsingTransition.navigateTo(
                target = true, enterFromRight = true, incomingOnTop = true, spec = spatialSpec,
            )
        } else if (browsingTransition.active) {
            browsingTransition.snap(true)
        }
    }
    LaunchedEffect(active, receivedOpenRequest, receivedEntries) {
        if (active && receivedOpenRequest != null) {
            receivedEntries.firstOrNull { it.id == receivedOpenRequest }?.let(::openReceived)
            onReceivedOpenConsumed()
        }
    }
    val closedReceived = receivedEntries.firstOrNull { it.id == closedReceivedId }
    if (closedReceived != null) {
        ClosedPlaylistDialog(
            receivedTitles.getValue(closedReceived.id),
            onKeep = { closedReceivedId = null },
            onRemove = {
                closedReceivedId = null
                if (openedReceivedId == closedReceived.id) {
                    browsingTransition.snap(false)
                    clearBrowsingFlags()
                }
                onReceivedRemove(closedReceived.id)
            },
        )
    }
    val shareLabel = stringResource(R.string.playlist_share)
    val closeSharing: () -> Unit = {
        shareTransition.navigateTo(null, enterFromRight = false, incomingOnTop = false, spec = spatialSpec)
    }
    val playlistTitle =
        when {
            openedReceived != null -> receivedTitles[openedReceived.id]
            trackSelectionMode -> trackSelectionCountText
            playlistSelectionMode -> selectionCountText
            picking -> pickTitle
            favoritesOpen -> favoritesTitle
            allTracksOpen -> allTracksTitle
            else -> openedPlaylist?.name
        }
    val moreTracksAction =
        MxTopBarAction(R.drawable.ic_more_vert, actionsLabel) {
            playlistMenu =
                PlaylistMenuTarget.Tracks(topBarActionBounds ?: Rect(0f, 0f, 1f, 1f))
        }
    val morePlaylistsAction =
        MxTopBarAction(R.drawable.ic_more_vert, actionsLabel) {
            playlistMenu =
                PlaylistMenuTarget.Playlists(topBarActionBounds ?: Rect(0f, 0f, 1f, 1f))
        }
    val searchAction =
        MxTopBarAction(R.drawable.ic_nav_search, searchLabel) {
            onSearchActiveChange(true)
        }
    val addTracksAction =
        MxTopBarAction(R.drawable.ic_add, addTracksLabel) {
            openedPlaylist?.let { playlist ->
                pickForPlaylist = playlist.name
                onSelectionChange(emptySet())
            }
        }
    val shareAction =
        MxTopBarAction(R.drawable.ic_share, shareLabel) {
            val page = when {
                allTracksOpen -> PlaylistSharePage(ALL_TRACKS_SHARE_KEY, allTracksTitle)
                favoritesOpen -> PlaylistSharePage(FAVORITES_PLAYLIST_KEY, favoritesTitle)
                else -> openedPlaylist?.let { PlaylistSharePage(it.id, it.name) }
            }
            if (page != null) {
                shareTransition.navigateTo(
                    page,
                    enterFromRight = true,
                    incomingOnTop = true,
                    spec = spatialSpec,
                )
            }
        }
    val sortAction =
        MxTopBarAction(R.drawable.ic_sort, sortLabel, onBounds = { sortButtonBounds = it }) {
            sortButtonBounds?.let { playlistMenu = PlaylistMenuTarget.Sort(it) }
        }
    val createAction =
        MxTopBarAction(R.drawable.ic_add, createLabel) {
            createFromSelection = false
            newName = ""
            showCreate = true
        }
    val playlistLeftAction =
        when {
            openedReceived != null -> MxTopBarAction(R.drawable.ic_close, closeLabel) { closeBrowsing() }
            trackSelectionMode ->
                MxTopBarAction(R.drawable.ic_close, exitSelectionLabel) {
                    onSelectionChange(emptySet())
                }
            playlistSelectionMode ->
                MxTopBarAction(R.drawable.ic_close, exitSelectionLabel) {
                    playlistSelection = emptySet()
                }
            picking ->
                MxTopBarAction(R.drawable.ic_close, closeLabel) {
                    pickForPlaylist = null
                }
            openedPlaylist != null && !allTracksOpen && !favoritesOpen ->
                MxTopBarAction(R.drawable.ic_close, closeLabel) { closeBrowsing() }
            favoritesOpen -> MxTopBarAction(R.drawable.ic_close, closeLabel) { closeBrowsing() }
            allTracksOpen -> MxTopBarAction(R.drawable.ic_close, closeLabel) { closeBrowsing() }
            else -> null
        }
    val playlistRightActions =
        when {
            openedReceived != null -> emptyList()
            trackSelectionMode -> listOf(moreTracksAction)
            playlistSelectionMode -> listOf(morePlaylistsAction)
            picking -> listOf(moreTracksAction)
            openedPlaylist != null && !allTracksOpen && !favoritesOpen ->
                listOf(searchAction, addTracksAction, shareAction)
            favoritesOpen || allTracksOpen -> listOf(searchAction, shareAction)
            else -> listOf(sortAction, createAction)
        }
    val rootLeftAction =
        if (playlistSelectionMode) {
            MxTopBarAction(R.drawable.ic_close, exitSelectionLabel) {
                playlistSelection = emptySet()
            }
        } else {
            updatesAction
        }
    val rootRightActions =
        if (playlistSelectionMode) {
            listOf(morePlaylistsAction)
        } else {
            listOf(sortAction, createAction)
        }
    val rootSpec =
        TopBarContent(
            title = if (playlistSelectionMode) selectionCountText else rootTitle,
            leftAction = rootLeftAction,
            rightActions = rootRightActions,
        )
    val browsingSpec =
        if (browsing) {
            TopBarContent(
                title = playlistTitle ?: rootTitle,
                leftAction = playlistLeftAction ?: rootLeftAction,
                rightActions = playlistRightActions,
            )
        } else {
            null
        }

    val shareSpec = sharingPage?.let {
        TopBarContent(
            title = shareLabel,
            leftAction = MxTopBarAction(R.drawable.ic_close, closeLabel) { closeSharing() },
            rightActions = emptyList(),
        )
    }
    val currentTitle = shareSpec?.title ?: playlistTitle
    val currentLeftAction = shareSpec?.leftAction ?: playlistLeftAction
    val currentRightActions = shareSpec?.rightActions ?: playlistRightActions

    LaunchedEffect(Unit) {
        if (!granted) launcher.launch(permission)
        if (browsing != browsingTransition.current && !browsingTransition.active) {
            browsingTransition.snap(browsing)
        }
    }
    LaunchedEffect(externalPickFor) {
        val target = externalPickFor ?: return@LaunchedEffect
        allTracksOpen = false
        favoritesOpen = false
        openPlaylist = target
        pickForPlaylist = target
        onSelectionChange(emptySet())
        onExternalPickConsumed()
        if (!browsingTransition.current && !browsingTransition.active) {
            browsingTransition.navigateTo(
                target = true,
                enterFromRight = true,
                incomingOnTop = true,
                spec = spatialSpec,
            )
        }
    }
    LaunchedEffect(allTracksOpen, favoritesOpen, openedPlaylist?.name, picking) {
        val inTrackList =
            !picking && (allTracksOpen || favoritesOpen || openedPlaylist != null)
        if (!inTrackList) {
            onSearchActiveChange(false)
            onSearchQueryChange("")
        }
    }
    LaunchedEffect(
        currentTitle,
        currentLeftAction?.iconRes,
        currentLeftAction?.label,
        currentRightActions.map { it.iconRes to it.label },
    ) {
        onTitleChange(currentTitle)
        onTopBarActions(currentLeftAction, currentRightActions)
    }
    LaunchedEffect(
        browsing,
        playlistSelectionMode,
        trackSelectionMode,
        picking,
        favoritesOpen,
        allTracksOpen,
        openedPlaylist?.name,
        sharingPage,
        currentTitle,
        selectionCountText,
        trackSelectionCountText,
        rootTitle,
        updatesAction.label,
        updatesAction.showBadge,
        addTracksLabel,
        createLabel,
        closeLabel,
        sortLabel,
        actionsLabel,
        searchLabel,
        exitSelectionLabel,
    ) {
        onTopBarSpecs(rootSpec, browsingSpec)
    }
    val canPopBrowsing =
        browsing && !sharingLayerVisible && !searchActive && !playlistSelectionMode && !trackSelectionMode && !picking
    PredictiveBackHandler(enabled = active && sharingPage != null) { events ->
        val token = shareTransition.beginBack(sharingPage, null, incomingOnTop = false)
        var committed = false
        try {
            events.collect { shareTransition.seekBack(it) }
            committed = true
        } catch (_: CancellationException) {
            committed = false
        }
        if (!shareTransition.isToken(token)) return@PredictiveBackHandler
        shareTransition.finishBack(token, committed, spatialSpec) {
            onTitleChange(playlistTitle)
            onTopBarActions(playlistLeftAction, playlistRightActions)
        }
    }
    BackHandler(enabled = active && sharingPage != null && Build.VERSION.SDK_INT < 34) { closeSharing() }
    PredictiveBackHandler(enabled = active && canPopBrowsing) { events ->
        val token = browsingTransition.beginBack(true, false, incomingOnTop = false)
        var committed = false
        try {
            events.collect { browsingTransition.seekBack(it) }
            committed = true
        } catch (_: CancellationException) {
            committed = false
        }
        if (!browsingTransition.isToken(token)) return@PredictiveBackHandler
        browsingTransition.finishBack(token, committed, spatialSpec) {
            clearBrowsingFlags()
            onTitleChange(null)
            onTopBarActions(null, rootRightActions)
        }
    }
    BackHandler(
        enabled =
            active &&
                canPopBrowsing &&
                Build.VERSION.SDK_INT < 34,
    ) {
        closeBrowsing()
    }
    BackHandler(
        enabled =
            active &&
                (searchActive || playlistSelectionMode || trackSelectionMode || picking),
    ) {
        when {
            searchActive -> {
                onSearchActiveChange(false)
                onSearchQueryChange("")
            }
            playlistSelectionMode -> playlistSelection = emptySet()
            trackSelectionMode -> onSelectionChange(emptySet())
            picking -> pickForPlaylist = null
        }
    }
    LaunchedEffect(playlistMenu) {
        val target = playlistMenu
        if (target == null) {
            overlayHost.content = null
            return@LaunchedEffect
        }
        overlayHost.content = {
            when (target) {
                is PlaylistMenuTarget.Sort -> {
                    val entries = PlaylistSort.entries.map { mode ->
                        val labelRes = when (mode) {
                            PlaylistSort.NameAsc -> R.string.playlists_sort_name_asc
                            PlaylistSort.NameDesc -> R.string.playlists_sort_name_desc
                            PlaylistSort.TrackCount -> R.string.playlists_sort_count
                        }
                        TrackMenuEntry(
                            label = stringResource(labelRes),
                            iconRes = if (mode == PlaylistSort.TrackCount) R.drawable.ic_nav_playlists else R.drawable.ic_sort,
                            selected = sortMode == mode,
                        ) {
                            sortMode = mode
                            store.saveSort(mode)
                        }
                    }
                    PlaylistTrackMenu(
                        anchor = target.anchor,
                        entries = entries,
                        hazeState = hazeState,
                        singleChoice = true,
                        onDismiss = { if (playlistMenu == target) playlistMenu = null },
                    )
                }
                is PlaylistMenuTarget.Tracks -> {
                    val sourceName =
                        when {
                            favoritesOpen -> favoritesTitle
                            viewingPlaylist -> openedPlaylist?.name ?: allTracksTitle
                            else -> allTracksTitle
                        }
                    val selectedIds = selectedTracks.map { it.id }.toSet()
                    val hasSelection = selectedTracks.isNotEmpty()
                    PlaylistTrackMenu(
                        anchor = target.anchor,
                        entries =
                            listOf(
                                TrackMenuEntry(
                                    label = stringResource(R.string.selection_add),
                                    iconRes = R.drawable.ic_playlist_add,
                                    enabled = hasSelection,
                                ) {
                                    if (picking) {
                                        val targetPlaylist = pickForPlaylist
                                        if (targetPlaylist != null) {
                                            store.addTracks(targetPlaylist, selectedIds)
                                            playlists = store.load()
                                            onSelectionChange(emptySet())
                                            pickForPlaylist = null
                                            allTracksOpen = false
                                        }
                                    } else if (playlists.isEmpty()) {
                                        createFromSelection = true
                                        newName = ""
                                        showCreate = true
                                    } else {
                                        showAddDialog = true
                                    }
                                },
                                TrackMenuEntry(
                                    label = stringResource(R.string.playlist_export),
                                    iconRes = R.drawable.ic_download,
                                    enabled = hasSelection,
                                ) {
                                    val content = buildM3u(listOf(sourceName to selectedTracks))
                                    val fileName = m3uFileName(listOf(sourceName))
                                    exportIsTracks = true
                                    pendingExport = fileName to content
                                    onSelectionChange(emptySet())
                                    exportLauncher.launch(fileName)
                                },
                                TrackMenuEntry(
                                    label = stringResource(R.string.playlist_share),
                                    iconRes = R.drawable.ic_share,
                                    enabled = hasSelection,
                                ) {
                                    val content = buildM3u(listOf(sourceName to selectedTracks))
                                    scope.launch { sharePlaylistFile(context, m3uFileName(listOf(sourceName)), content) }
                                    onSelectionChange(emptySet())
                                },
                                TrackMenuEntry(
                                    label = stringResource(R.string.playlist_delete),
                                    iconRes = R.drawable.ic_delete,
                                    destructive = true,
                                    enabled = hasSelection,
                                ) {
                                    deleteTrackRequest = selectedIds to viewingPlaylist
                                },
                            ),
                        hazeState = hazeState,
                        onDismiss = { if (playlistMenu == target) playlistMenu = null },
                    )
                }
                is PlaylistMenuTarget.Playlists -> {
                    val hasSelection = selectedPlaylists.isNotEmpty()
                    PlaylistTrackMenu(
                        anchor = target.anchor,
                        entries =
                            listOf(
                                TrackMenuEntry(
                                    label = stringResource(R.string.playlist_rename),
                                    iconRes = R.drawable.ic_edit,
                                    enabled = selectedPlaylists.size == 1,
                                ) {
                                    val targetName = selectedPlaylists.singleOrNull()?.name
                                    if (targetName != null) {
                                        playlistSelection = emptySet()
                                        renamePlaylist = targetName
                                        renameValue = targetName
                                    }
                                },
                                TrackMenuEntry(
                                    label = stringResource(R.string.playlist_export),
                                    iconRes = R.drawable.ic_download,
                                    enabled = hasSelection,
                                ) {
                                    val names = selectedPlaylists.map { it.name }
                                    val content =
                                        buildM3u(
                                            selectedPlaylists.map { playlist ->
                                                playlist.name to playlist.trackIds.mapNotNull { tracksById[it] }
                                            },
                                        )
                                    val fileName = m3uFileName(names)
                                    exportIsTracks = false
                                    pendingExport = fileName to content
                                    playlistSelection = emptySet()
                                    exportLauncher.launch(fileName)
                                },
                                TrackMenuEntry(
                                    label = stringResource(R.string.playlist_merge_upper),
                                    iconRes = R.drawable.ic_merge,
                                    enabled = mergeTarget != null && hasSelection,
                                ) {
                                    val mergeInto = mergeTarget
                                    if (mergeInto != null) {
                                        val sources = selectedPlaylists.map { it.name }
                                        store.mergeInto(mergeInto.name, sources)
                                        if (activePlaylist != null && activePlaylist in sources) {
                                            onPlaylistSelected(mergeInto.name)
                                        }
                                        playlists = store.load()
                                        playlistSelection = emptySet()
                                    }
                                },
                                TrackMenuEntry(
                                    label = stringResource(R.string.playlist_delete),
                                    iconRes = R.drawable.ic_delete,
                                    destructive = true,
                                    enabled = hasSelection,
                                ) {
                                    deleteTargets = selectedPlaylists.map { it.name }
                                    playlistSelection = emptySet()
                                },
                            ),
                        hazeState = hazeState,
                        onDismiss = { if (playlistMenu == target) playlistMenu = null },
                    )
                }
            }
        }
    }
    DisposableEffect(Unit) {
        onDispose { overlayHost.content = null }
    }

    Box(Modifier.fillMaxSize()) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(if (backPreview) 0.dp else 16.dp),
        ) {
            if (!granted && receivedEntries.isEmpty()) {
                PermissionRow(onGrant = { launcher.launch(permission) })
            } else {
                PlaylistPages(
                    shareTransition,
                    browsingTransition,
                    rootSpec.takeIf { backPreview },
                    browsingSpec.takeIf { backPreview },
                    shareSpec.takeIf { backPreview },
                    sortedPlaylists,
                    Modifier.weight(1f).fillMaxWidth(),
                ) { showBrowsing ->
                    if (showBrowsing && openedReceived != null) {
                        val queue = remember(openedReceived.target, openedReceived.tracks, tracks) {
                            openedReceived.playbackTracks(tracks)
                        }
                        ReceivedPlaylistTracks(
                            entry = openedReceived,
                            tracks = queue,
                            bottomPadding = ListBottomPadding + LocalMiniPlayerBottomSpace.current,
                            onClosed = { closedReceivedId = openedReceived.id },
                            onPlay = { index, card, art ->
                                if (queue.getOrNull(index)?.uri == player.currentTrack?.uri && player.tracks == queue) {
                                    if (!player.isPlaying) player.toggle()
                                } else {
                                    player.playShared(queue, index, receivedTitles.getValue(openedReceived.id))
                                }
                                onOpenPlayer(card, art)
                            },
                        )
                    } else if (showBrowsing) {
                        Column(Modifier.fillMaxSize()) {
                            AnimatedVisibility(
                                visible = trackSelectionMode || picking,
                            enter =
                                expandVertically(
                                    expandFrom = Alignment.Top,
                                    animationSpec =
                                        motionSpring(
                                            dampingRatio = Spring.DampingRatioNoBouncy,
                                            stiffness = Spring.StiffnessMediumLow,
                                        ),
                                ) + fadeIn(motionTween(160)),
                            exit =
                                shrinkVertically(
                                    shrinkTowards = Alignment.Top,
                                    animationSpec = motionTween(180, easing = FastOutSlowInEasing),
                                ) + fadeOut(motionTween(140)),
                        ) {
                            Column {
                                PlaylistSelectionActions(
                                    selectAllEnabled =
                                        displayedQueue.isNotEmpty() &&
                                            displayedQueue.any { it.id !in selection },
                                    clearEnabled = selection.isNotEmpty(),
                                    selectAllLabel = selectAllLabel,
                                    clearLabel = clearSelectionLabel,
                                    onSelectAll = {
                                        onSelectionChange(
                                            selection + displayedQueue.map { it.id }.toSet(),
                                        )
                                    },
                                    onClear = { onSelectionChange(emptySet()) },
                                )
                                Spacer(Modifier.height(12.dp))
                            }
                        }
                        TracksBrowser(
                            tracks = displayedQueue,
                            emptyRes =
                                when {
                                    searchActive && searchQuery.isNotBlank() ->
                                        R.string.search_no_results
                                    favoritesOpen -> R.string.favorites_empty
                                    openedPlaylist != null && !allTracksOpen && !picking ->
                                        R.string.playlist_empty
                                    else -> R.string.playlists_empty_tracks
                                },
                            selection = selection,
                            forceSelectionMode = picking,
                            showTools = !picking,
                            reorderEnabled = searchQuery.isBlank() && !picking,
                            currentTrackId = player.currentTrack?.id,
                            isPlaying = player.isPlaying,
                            levels = { player.audioLevels },
                            onRowTap = { track, card, art ->
                                val originalIndex = queue.indexOfFirst { it.id == track.id }
                                if (originalIndex >= 0) {
                                    val sameQueue =
                                        player.tracks.isNotEmpty() &&
                                            player.tracks.map { it.id }.toSet() ==
                                            queue.map { it.id }.toSet()
                                    val source = if (favoritesOpen) FAVORITES_PLAYLIST_KEY else openedPlaylist?.name
                                    onPlaylistSelected(source)
                                    if (sameQueue) {
                                        player.setQueueOrder(queue)
                                        if (player.currentTrack?.id != track.id) player.playAt(originalIndex)
                                        else if (!player.isPlaying) player.toggle()
                                    } else {
                                        player.play(queue, originalIndex)
                                    }
                                    onOpenPlayer(card, art)
                                }
                            },
                            onCoverTap = { track ->
                                if (player.currentTrack?.id == track.id) player.toggle()
                            },
                            onSelect = { id ->
                                onSelectionChange(if (id in selection) selection - id else selection + id)
                            },
                            onStartSelection = { id -> onSelectionChange(selection + id) },
                            onReorder = { reordered ->
                                val source = if (favoritesOpen) FAVORITES_PLAYLIST_KEY else openedPlaylist?.name
                                val ids = reordered.map { it.id }
                                store.reorderTracks(source, ids)
                                when (source) {
                                    null -> allTracksOrder = ids
                                    FAVORITES_PLAYLIST_KEY -> favoritesOrder = ids
                                    else -> playlists = store.load()
                                }
                                if (source == activePlaylist && player.sharedPlaylistTitle == null) {
                                    player.setQueueOrder(reordered)
                                }
                            },
                            modifier = Modifier.weight(1f),
                        )
                        }
                    } else {
                        Column(Modifier.fillMaxSize()) {
                            AnimatedVisibility(
                                visible = playlistSelectionMode,
                            enter =
                                expandVertically(
                                    expandFrom = Alignment.Top,
                                    animationSpec =
                                        motionSpring(
                                            dampingRatio = Spring.DampingRatioNoBouncy,
                                            stiffness = Spring.StiffnessMediumLow,
                                        ),
                                ) + fadeIn(motionTween(160)),
                            exit =
                                shrinkVertically(
                                    shrinkTowards = Alignment.Top,
                                    animationSpec = motionTween(180, easing = FastOutSlowInEasing),
                                ) + fadeOut(motionTween(140)),
                        ) {
                            Column {
                                PlaylistSelectionActions(
                                    selectAllEnabled = playlistSelection.size < playlists.size,
                                    clearEnabled = playlistSelection.isNotEmpty(),
                                    selectAllLabel = selectAllLabel,
                                    clearLabel = clearSelectionLabel,
                                    onSelectAll = { playlistSelection = playlists.map { it.name }.toSet() },
                                    onClear = { playlistSelection = emptySet() },
                                )
                                Spacer(Modifier.height(12.dp))
                            }
                        }
                        PlaylistsList(
                            playlists = sortedPlaylists,
                            receivedEntries = receivedEntries,
                            receivedTitles = receivedTitles,
                            onOpenReceived = ::openReceived,
                            trackCount = tracks.size,
                            favoriteCount = favoritesTracks.size,
                            playlistSelection = playlistSelection,
                            onAllTracks = {
                                playlistSelection = emptySet()
                                pickForPlaylist = null
                                openPlaylist = null
                                allTracksOpen = true
                                favoritesOpen = false
                                browsingTransition.navigateTo(
                                    target = true,
                                    enterFromRight = true,
                                    incomingOnTop = true,
                                    spec = spatialSpec,
                                )
                            },
                            onFavorites = {
                                playlistSelection = emptySet()
                                pickForPlaylist = null
                                openPlaylist = null
                                allTracksOpen = false
                                favoritesOpen = true
                                browsingTransition.navigateTo(
                                    target = true,
                                    enterFromRight = true,
                                    incomingOnTop = true,
                                    spec = spatialSpec,
                                )
                            },
                            onOpenPlaylist = { name ->
                                allTracksOpen = false
                                favoritesOpen = false
                                pickForPlaylist = null
                                openPlaylist = name
                                browsingTransition.navigateTo(
                                    target = true,
                                    enterFromRight = true,
                                    incomingOnTop = true,
                                    spec = spatialSpec,
                                )
                            },
                            onTogglePlaylist = { name ->
                                playlistSelection =
                                    if (name in playlistSelection) {
                                        playlistSelection - name
                                    } else {
                                        playlistSelection + name
                                    }
                            },
                            onStartPlaylistSelection = { name ->
                                playlistSelection = playlistSelection + name
                            },
                            modifier = Modifier.weight(1f),
                        )
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AddToPlaylistDialog(
            playlists = playlists,
            onPick = { name ->
                store.addTracks(name, selection)
                playlists = store.load()
                onSelectionChange(emptySet())
                showAddDialog = false
            },
            onCreate = {
                showAddDialog = false
                createFromSelection = true
                newName = ""
                showCreate = true
            },
            onDismiss = { showAddDialog = false },
        )
    }

    if (showCreate) {
        val trimmedName = newName.trim()
        val nameTaken = trimmedName.isNotEmpty() && playlists.any { it.name == trimmedName }
        MxDialog(
            title = stringResource(R.string.playlist_dialog_title),
            onDismissRequest = {
                showCreate = false
                createFromSelection = false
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
                        createFromSelection = false
                        newName = ""
                    },
                )
                MxDialogButton(
                    label = stringResource(R.string.action_create),
                    position = DialogButtonPosition.End,
                    enabled = trimmedName.isNotEmpty() && !nameTaken,
                    contentColor = MaterialTheme.colorScheme.primary,
                    onClick = {
                        if (store.create(trimmedName)) {
                            if (createFromSelection) {
                                store.addTracks(trimmedName, selection)
                                onSelectionChange(emptySet())
                            }
                            playlists = store.load()
                            newName = ""
                            createFromSelection = false
                            showCreate = false
                        }
                    },
                )
            },
        )
    }

    renamePlaylist?.let { oldName ->
        val trimmedName = renameValue.trim()
        val nameTaken =
            trimmedName.isNotEmpty() && trimmedName != oldName && playlists.any { it.name == trimmedName }
        MxDialog(
            title = stringResource(R.string.playlist_rename_title),
            onDismissRequest = {
                renamePlaylist = null
                renameValue = ""
            },
            content = {
                OutlinedTextField(
                    value = renameValue,
                    onValueChange = { renameValue = it },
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
                        renamePlaylist = null
                        renameValue = ""
                    },
                )
                MxDialogButton(
                    label = stringResource(R.string.action_save),
                    position = DialogButtonPosition.End,
                    enabled = trimmedName.isNotEmpty() && !nameTaken && trimmedName != oldName,
                    contentColor = MaterialTheme.colorScheme.primary,
                    onClick = {
                        if (store.rename(oldName, trimmedName)) {
                            if (activePlaylist == oldName) onPlaylistSelected(trimmedName)
                            playlists = store.load()
                            renamePlaylist = null
                            renameValue = ""
                        }
                    },
                )
            },
        )
    }

    if (deleteTargets.isNotEmpty()) {
        val multiple = deleteTargets.size > 1
        MxDialog(
            title =
                stringResource(
                    if (multiple) R.string.playlist_delete_multiple_title else R.string.playlist_delete_title,
                ),
            onDismissRequest = { deleteTargets = emptyList() },
            content = {
                Text(
                    text =
                        if (multiple) {
                            stringResource(R.string.playlist_delete_multiple_message, deleteTargets.size)
                        } else {
                            stringResource(R.string.playlist_delete_message, deleteTargets.first())
                        },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            buttons = {
                MxDialogButton(
                    label = stringResource(R.string.action_cancel),
                    position = DialogButtonPosition.Start,
                    onClick = { deleteTargets = emptyList() },
                )
                MxDialogButton(
                    label = stringResource(R.string.playlist_delete),
                    position = DialogButtonPosition.End,
                    contentColor = MaterialTheme.colorScheme.error,
                    onClick = {
                        val targets = deleteTargets
                        targets.forEach { store.delete(it) }
                        if (activePlaylist in targets) onPlaylistSelected(null)
                        if (openPlaylist in targets) openPlaylist = null
                        if (pickForPlaylist in targets) pickForPlaylist = null
                        playlists = store.load()
                        deleteTargets = emptyList()
                    },
                )
            },
        )
    }

    deleteTrackRequest?.let { (ids, fromPlaylist) ->
        val single = ids.size == 1
        val messageRes =
            when {
                fromPlaylist && single -> R.string.track_delete_playlist_message_one
                fromPlaylist -> R.string.track_delete_playlist_message_many
                single -> R.string.track_delete_files_message_one
                else -> R.string.track_delete_files_message_many
            }
        MxDialog(
            title =
                stringResource(
                    when {
                        fromPlaylist && single -> R.string.track_delete_playlist_title_one
                        fromPlaylist -> R.string.track_delete_playlist_title
                        single -> R.string.track_delete_files_title_one
                        else -> R.string.track_delete_files_title
                    },
                ),
            onDismissRequest = { deleteTrackRequest = null },
            content = {
                Text(
                    text =
                        if (ids.size == 1) {
                            stringResource(messageRes)
                        } else {
                            stringResource(messageRes, ids.size)
                        },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            buttons = {
                MxDialogButton(
                    label = stringResource(R.string.action_cancel),
                    position = DialogButtonPosition.Start,
                    onClick = { deleteTrackRequest = null },
                )
                MxDialogButton(
                    label = stringResource(R.string.playlist_delete),
                    position = DialogButtonPosition.End,
                    contentColor = MaterialTheme.colorScheme.error,
                    onClick = {
                        deleteTrackRequest = null
                        if (fromPlaylist) {
                            openedPlaylist?.let { store.removeTracks(it.name, ids) }
                            playlists = store.load()
                            onSelectionChange(emptySet())
                        } else {
                            val uris = ids.mapNotNull { tracksById[it]?.uri }
                            if (uris.isNotEmpty()) {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                    pendingTrackDeleteIds = ids
                                    val pendingIntent =
                                        MediaStore.createDeleteRequest(context.contentResolver, uris)
                                    deleteFilesLauncher.launch(
                                        IntentSenderRequest.Builder(pendingIntent.intentSender).build(),
                                    )
                                } else {
                                    val failed = mutableSetOf<Long>()
                                    ids.forEach { id ->
                                        val uri = tracksById[id]?.uri
                                        if (uri != null) {
                                            val deleted =
                                                runCatching {
                                                    context.contentResolver.delete(uri, null, null) > 0
                                                }.getOrDefault(false)
                                            if (!deleted) failed += id
                                        }
                                    }
                                    val deletedIds = ids - failed
                                    if (deletedIds.isNotEmpty()) {
                                        store.removeTrackIds(deletedIds)
                                        playlists = store.load()
                                        onSelectionChange(emptySet())
                                        library.refresh()
                                    }
                                }
                            }
                        }
                    },
                )
            },
        )
    }
}

@Composable
private fun PlaylistSelectionActions(
    selectAllEnabled: Boolean,
    clearEnabled: Boolean,
    selectAllLabel: String,
    clearLabel: String,
    onSelectAll: () -> Unit,
    onClear: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().height(40.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        SelectionGroupButton(
            label = selectAllLabel,
            enabled = selectAllEnabled,
            first = true,
            last = false,
            onClick = onSelectAll,
            modifier = Modifier.weight(1f),
        )
        SelectionGroupButton(
            label = clearLabel,
            enabled = clearEnabled,
            first = false,
            last = true,
            onClick = onClear,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun SelectionGroupButton(
    label: String,
    enabled: Boolean,
    first: Boolean,
    last: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    if (enabled) PressHaptics(interactionSource)
    val pressScale by
        animateFloatAsState(
            targetValue = if (pressed && enabled) pressTarget(0.97f) else 1f,
            animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
            label = "playlist-selection-action-press",
        )
    val outer = 20.dp
    val inner = 4.dp
    val shape =
        RoundedCornerShape(
            topStart = if (first) outer else inner,
            bottomStart = if (first) outer else inner,
            topEnd = if (last) outer else inner,
            bottomEnd = if (last) outer else inner,
        )
    val contentColor =
        if (enabled) {
            MaterialTheme.colorScheme.onSurface
        } else {
            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
        }
    Box(
        modifier =
            modifier
                .graphicsLayer {
                    scaleX = pressScale
                    scaleY = pressScale
                }
                .height(40.dp)
                .clip(shape)
                .themedBackground(
                    MaterialTheme.colorScheme.surfaceContainerHighest,
                    GradientArea.Surfaces,
                )
                .clickable(
                    interactionSource = interactionSource,
                    indication = LocalIndication.current,
                    enabled = enabled,
                    onClick = onClick,
                ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun PermissionRow(onGrant: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    PressHaptics(interactionSource)
    ClusterRow(position = ClusterPosition.Single) {
        Text(
            text = stringResource(R.string.playlists_permission),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        TextButton(
            onClick = onGrant,
            interactionSource = interactionSource,
        ) {
            Text(stringResource(R.string.playlists_grant))
        }
    }
}

@Composable
private fun PlaylistsList(
    playlists: List<Playlist>,
    receivedEntries: List<ReceivedPlaylist>,
    receivedTitles: Map<String, String>,
    onOpenReceived: (ReceivedPlaylist) -> Unit,
    trackCount: Int,
    favoriteCount: Int,
    playlistSelection: Set<String>,
    onAllTracks: () -> Unit,
    onFavorites: () -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onTogglePlaylist: (String) -> Unit,
    onStartPlaylistSelection: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val selectionMode = playlistSelection.isNotEmpty()
    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(SeamGap),
        contentPadding = PaddingValues(bottom = ListBottomPadding + LocalMiniPlayerBottomSpace.current),
    ) {
        item(key = "all") {
            ClusterRow(
                position = ClusterPosition.Top,
                onClick = onAllTracks,
            ) {
                RowIcon(iconRes = R.drawable.ic_nav_playlists)
                Spacer(Modifier.width(12.dp))
                Text(
                    text = stringResource(R.string.playlists_all_tracks),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = trackCount.toString(),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item(key = "favorites") {
            ClusterRow(
                position = ClusterPosition.Bottom,
                onClick = onFavorites,
            ) {
                RowIcon(iconRes = R.drawable.ic_favorite)
                Spacer(Modifier.width(12.dp))
                Text(
                    text = stringResource(R.string.playlists_favorites),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = favoriteCount.toString(),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item(key = "gap") {
            Spacer(Modifier.height(8.dp))
        }
        itemsIndexed(playlists, key = { _, playlist -> "playlist:${playlist.name}" }) { index, playlist ->
            val selected = playlist.name in playlistSelection
            val position =
                when {
                    playlists.size == 1 -> ClusterPosition.Single
                    index == 0 -> ClusterPosition.Top
                    index == playlists.lastIndex -> ClusterPosition.Bottom
                    else -> ClusterPosition.Middle
                }
            val container by
                animateColorAsState(
                    targetValue =
                        if (selectionMode && selected) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                    animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
                    label = "playlist-row-container",
                )
            val shapeProgress by
                animateFloatAsState(
                    targetValue = if (selectionMode && selected) 1f else 0f,
                    animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
                    label = "playlist-row-shape",
                )
            val shape = remember(position, shapeProgress) { ClusterMorphShape(position, shapeProgress) }
            ClusterRow(
                position = position,
                shape = shape,
                containerColor = container,
                onClick = {
                    if (selectionMode) onTogglePlaylist(playlist.name) else onOpenPlaylist(playlist.name)
                },
                onLongClick = {
                    if (selectionMode) onTogglePlaylist(playlist.name) else onStartPlaylistSelection(playlist.name)
                },
            ) {
                if (selectionMode) {
                    SelectionMark(selected = selected)
                } else {
                    RowIcon(iconRes = R.drawable.ic_nav_playlists)
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    text = playlist.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = playlist.trackIds.size.toString(),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        receivedPlaylistItems(receivedEntries, receivedTitles, !selectionMode, onOpenReceived)
    }
}

@Composable
private fun TracksBrowser(
    tracks: List<Track>,
    emptyRes: Int,
    selection: Set<Long>,
    forceSelectionMode: Boolean,
    showTools: Boolean,
    reorderEnabled: Boolean,
    currentTrackId: Long?,
    isPlaying: Boolean,
    levels: () -> FloatArray,
    onRowTap: (Track, Rect?, Rect?) -> Unit,
    onCoverTap: (Track) -> Unit,
    onSelect: (Long) -> Unit,
    onStartSelection: (Long) -> Unit,
    onReorder: (List<Track>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val selectionMode = forceSelectionMode || selection.isNotEmpty()
    val showRowTools = selectionMode && showTools
    val canReorder = showRowTools && reorderEnabled && tracks.size > 1
    val density = LocalDensity.current
    val listState = rememberLazyListState()
    val dragHaptic = rememberClickHaptics()
    val scope = rememberCoroutineScope()
    val seamPx = with(density) { SeamGap.toPx() }
    val edgeZonePx = with(density) { TrackDragEdgeZone.toPx() }
    val maxScrollPx = with(density) { TrackDragMaxScrollSpeed.toPx() }
    val handleHitZonePx = with(density) { RowHandleHitZone.toPx() }
    var draggingId by remember { mutableStateOf<Long?>(null) }
    var dragFrom by remember { mutableStateOf(-1) }
    var dragTo by remember { mutableStateOf(-1) }
    var dragTop by remember { mutableFloatStateOf(0f) }
    var dragRowHeightPx by remember { mutableFloatStateOf(0f) }
    var dragSettling by remember { mutableStateOf(false) }
    val latestTracks by rememberUpdatedState(tracks)
    val latestOnReorder by rememberUpdatedState(onReorder)

    LaunchedEffect(showRowTools) {
        if (!showRowTools) {
            draggingId = null
            dragFrom = -1
            dragTo = -1
            dragSettling = false
        }
    }

    fun pitch(): Float = (dragRowHeightPx + seamPx).coerceAtLeast(1f)

    fun targetIndexFor(top: Float): Int {
        val current = latestTracks
        if (current.isEmpty()) return 0
        val visible = listState.layoutInfo.visibleItemsInfo
        val center = top + dragRowHeightPx / 2f
        val direct = visible.firstOrNull { center >= it.offset && center < it.offset + it.size }
        if (direct != null) return direct.index.coerceIn(0, current.lastIndex)
        val first = visible.firstOrNull() ?: return dragTo.coerceIn(0, current.lastIndex)
        val slot = first.index + ((center - first.offset) / pitch()).toInt()
        return slot.coerceIn(0, current.lastIndex)
    }

    LaunchedEffect(draggingId, dragSettling) {
        if (draggingId == null || dragSettling) return@LaunchedEffect
        var lastFrame = 0L
        while (true) {
            withFrameNanos { frame ->
                val dt =
                    if (lastFrame == 0L) {
                        0f
                    } else {
                        ((frame - lastFrame) / 1_000_000_000f).coerceAtMost(0.032f)
                    }
                lastFrame = frame
                if (dt > 0f) {
                    val viewport = listState.layoutInfo.viewportSize.height.toFloat()
                    if (viewport > dragRowHeightPx) {
                        val top = dragTop
                        val bottom = top + dragRowHeightPx
                        val speed =
                            when {
                                top < edgeZonePx ->
                                    -maxScrollPx * ((edgeZonePx - top) / edgeZonePx).coerceIn(0f, 1f)
                                bottom > viewport - edgeZonePx ->
                                    maxScrollPx *
                                        ((bottom - (viewport - edgeZonePx)) / edgeZonePx).coerceIn(0f, 1f)
                                else -> 0f
                            }
                        if (speed != 0f) listState.dispatchRawDelta(speed * dt)
                    }
                    dragTo = targetIndexFor(dragTop)
                }
            }
        }
    }

    Column(modifier) {
        if (tracks.isEmpty()) {
            ClusterRow(position = ClusterPosition.Single) {
                Text(
                    text = stringResource(emptyRes),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            Box(
                modifier =
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .pointerInput(handleHitZonePx, showRowTools, canReorder) {
                            if (!showRowTools || !canReorder) return@pointerInput
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                if (down.position.x < size.width - handleHitZonePx) {
                                    return@awaitEachGesture
                                }
                                val rowInfo =
                                    listState.layoutInfo.visibleItemsInfo.firstOrNull {
                                        down.position.y >= it.offset &&
                                            down.position.y < it.offset + it.size
                                    } ?: return@awaitEachGesture
                                val trackId =
                                    latestTracks.getOrNull(rowInfo.index)?.id
                                        ?: return@awaitEachGesture
                                val slop = viewConfiguration.touchSlop
                                val waitResult =
                                    withTimeoutOrNull(TrackDragLongPressMs) {
                                        while (true) {
                                            val event = awaitPointerEvent()
                                            val change =
                                                event.changes.firstOrNull { it.id == down.id } ?: break
                                            if (!change.pressed) break
                                            if ((change.position - down.position).getDistance() > slop) break
                                        }
                                        true
                                    }
                                if (waitResult != null) return@awaitEachGesture
                                dragHaptic()
                                down.consume()
                                val from = latestTracks.indexOfFirst { it.id == trackId }
                                val info =
                                    listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == from }
                                if (from < 0 || info == null) return@awaitEachGesture
                                draggingId = trackId
                                dragFrom = from
                                dragTo = from
                                dragTop = info.offset.toFloat()
                                dragRowHeightPx = info.size.toFloat()
                                var finished = false
                                var lastY = down.position.y
                                try {
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val change =
                                            event.changes.firstOrNull { it.id == down.id } ?: break
                                        val deltaY = change.position.y - lastY
                                        lastY = change.position.y
                                        change.consume()
                                        if (!change.pressed) {
                                            finished = true
                                            val dragged = draggingId
                                            if (dragged != null) {
                                                val to = dragTo
                                                val visibleTarget =
                                                    listState.layoutInfo.visibleItemsInfo.firstOrNull {
                                                        it.index == to
                                                    }
                                                val viewport =
                                                    listState.layoutInfo.viewportSize.height.toFloat()
                                                val maxTop =
                                                    (viewport - dragRowHeightPx).coerceAtLeast(0f)
                                                val targetTop =
                                                    (visibleTarget?.offset?.toFloat() ?: dragTop)
                                                        .coerceIn(0f, maxTop)
                                                dragSettling = true
                                                scope.launch {
                                                    animate(
                                                        initialValue = dragTop,
                                                        targetValue = targetTop,
                                                        animationSpec =
                                                            motionTween(
                                                                TrackDragSettleMs,
                                                                easing = FastOutSlowInEasing,
                                                            ),
                                                    ) { value, _ ->
                                                        dragTop = value
                                                    }
                                                    val current = latestTracks
                                                    val fromNow =
                                                        current.indexOfFirst { it.id == dragged }
                                                    val order =
                                                        if (fromNow >= 0) {
                                                            val target =
                                                                dragTo.coerceIn(0, current.lastIndex)
                                                            if (fromNow != target) {
                                                                current
                                                                    .toMutableList()
                                                                    .also {
                                                                        it.add(target, it.removeAt(fromNow))
                                                                    }
                                                                    .toList()
                                                            } else {
                                                                null
                                                            }
                                                        } else {
                                                            null
                                                        }
                                                    draggingId = null
                                                    dragFrom = -1
                                                    dragTo = -1
                                                    dragSettling = false
                                                    if (order != null) latestOnReorder(order)
                                                }
                                            } else {
                                                draggingId = null
                                                dragFrom = -1
                                                dragTo = -1
                                            }
                                            break
                                        }
                                        if (deltaY != 0f) {
                                            val viewport =
                                                listState.layoutInfo.viewportSize.height.toFloat()
                                            val maxTop =
                                                (viewport - dragRowHeightPx).coerceAtLeast(0f)
                                            dragTop = (dragTop + deltaY).coerceIn(0f, maxTop)
                                            dragTo = targetIndexFor(dragTop)
                                        }
                                    }
                                } finally {
                                    if (!finished) {
                                        draggingId = null
                                        dragFrom = -1
                                        dragTo = -1
                                    }
                                }
                            }
                        },
            ) {
                val pitchPx = (dragRowHeightPx + seamPx).coerceAtLeast(1f)
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize().movingBlur(),
                    userScrollEnabled = draggingId == null,
                    verticalArrangement = Arrangement.spacedBy(SeamGap),
                    contentPadding = PaddingValues(bottom = ListBottomPadding + LocalMiniPlayerBottomSpace.current),
                ) {
                    itemsIndexed(tracks, key = { _, track -> track.id }) { index, track ->
                        val playing = track.id == currentTrackId
                        val dragging = track.id == draggingId
                        val visualIndex =
                            when {
                                draggingId == null || dragFrom < 0 -> index
                                dragFrom < index && index <= dragTo -> index - 1
                                dragTo <= index && index < dragFrom -> index + 1
                                else -> index
                            }
                        val landingIndex = if (dragging) dragTo.coerceAtLeast(0) else visualIndex
                        val position =
                            when {
                                tracks.size == 1 -> ClusterPosition.Single
                                landingIndex <= 0 -> ClusterPosition.Top
                                landingIndex >= tracks.lastIndex -> ClusterPosition.Bottom
                                else -> ClusterPosition.Middle
                            }
                        val shift =
                            when {
                                draggingId == null || index == dragFrom -> 0f
                                dragFrom >= 0 && dragTo > dragFrom && index in (dragFrom + 1)..dragTo ->
                                    -pitchPx
                                dragFrom >= 0 && dragTo < dragFrom && index in dragTo until dragFrom ->
                                    pitchPx
                                else -> 0f
                            }
                        TrackRow(
                            track = track,
                            position = position,
                            selectionMode = selectionMode,
                            selected = track.id in selection,
                            playing = playing,
                            isPlaying = isPlaying,
                            levels = levels,
                            showRowTools = showRowTools,
                            canDrag = canReorder,
                            hidden = dragging,
                            shiftPx = shift,
                            onCardClick = { card, art ->
                                if (selectionMode) onSelect(track.id) else onRowTap(track, card, art)
                            },
                            onCoverClick = { onCoverTap(track) },
                            onLongClick = { onStartSelection(track.id) },
                        )
                    }
                }
                val draggedTrack = draggingId?.let { id -> tracks.firstOrNull { it.id == id } }
                if (draggedTrack != null) {
                    val heightDp = with(density) { dragRowHeightPx.toDp() }
                    val sourcePosition =
                        when {
                            tracks.size == 1 -> ClusterPosition.Single
                            dragFrom <= 0 -> ClusterPosition.Top
                            dragFrom >= tracks.lastIndex -> ClusterPosition.Bottom
                            else -> ClusterPosition.Middle
                        }
                    val settlePosition =
                        when {
                            tracks.size == 1 -> ClusterPosition.Single
                            dragTo <= 0 -> ClusterPosition.Top
                            dragTo >= tracks.lastIndex -> ClusterPosition.Bottom
                            else -> ClusterPosition.Middle
                        }
                    Box(
                        modifier =
                            Modifier
                                .align(Alignment.TopStart)
                                .offset { IntOffset(0, dragTop.roundToInt()) }
                                .fillMaxWidth()
                                .height(heightDp)
                                .zIndex(2f),
                    ) {
                        FloatingTrackRow(
                            track = draggedTrack,
                            selected = draggedTrack.id in selection,
                            sourcePosition = sourcePosition,
                            settling = dragSettling,
                            targetPosition = settlePosition,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TrackRow(
    track: Track,
    position: ClusterPosition,
    selectionMode: Boolean,
    selected: Boolean,
    playing: Boolean,
    isPlaying: Boolean,
    levels: () -> FloatArray,
    showRowTools: Boolean,
    canDrag: Boolean,
    hidden: Boolean,
    shiftPx: Float,
    onCardClick: (Rect?, Rect?) -> Unit,
    onCoverClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    var rowBounds by remember { mutableStateOf<Rect?>(null) }
    var artBounds by remember { mutableStateOf<Rect?>(null) }
    val coverInteraction = remember { MutableInteractionSource() }
    val handleInteraction = remember { MutableInteractionSource() }
    PressHaptics(coverInteraction)
    val animatedShift by
        animateFloatAsState(
            targetValue = shiftPx,
            animationSpec = motionTween(160, easing = FastOutSlowInEasing),
            label = "track-row-shift",
        )
    val container by
        animateColorAsState(
            targetValue =
                if (selected) {
                    MaterialTheme.colorScheme.secondaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
            animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
            label = "track-row-container",
        )
    val titleColor by
        animateColorAsState(
            targetValue =
                if (playing) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
            label = "track-title-color",
        )
    val pillProgress by
        animateFloatAsState(
            targetValue = if (selectionMode && selected) 1f else 0f,
            animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
            label = "track-row-pill",
        )
    val topOuterTarget =
        if (position == ClusterPosition.Top || position == ClusterPosition.Single) 1f else 0f
    val bottomOuterTarget =
        if (position == ClusterPosition.Bottom || position == ClusterPosition.Single) 1f else 0f
    val topOuter by
        animateFloatAsState(
            targetValue = topOuterTarget,
            animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
            label = "track-row-top-corner",
        )
    val bottomOuter by
        animateFloatAsState(
            targetValue = bottomOuterTarget,
            animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
            label = "track-row-bottom-corner",
        )
    val rowShape =
        remember(topOuter, bottomOuter, pillProgress) {
            TrackRowMorphShape(topOuter, bottomOuter, pillProgress)
        }
    ClusterRow(
        position = position,
        shape = rowShape,
        modifier =
            Modifier
                .onGloballyPositioned { rowBounds = it.boundsInRoot() }
                .graphicsLayer {
                    alpha = if (hidden) 0f else 1f
                    translationY = animatedShift
                },
        containerColor = container,
        onClick = { onCardClick(rowBounds, artBounds) },
        onLongClick = onLongClick,
    ) {
        if (selectionMode) {
            SelectionMark(selected = selected)
        } else {
            Box(
                modifier =
                    Modifier
                        .size(SelectMarkSize)
                        .onGloballyPositioned { artBounds = it.boundsInRoot() }
                        .clip(RoundedCornerShape(ArtworkCorner)),
                contentAlignment = Alignment.Center,
            ) {
                TrackArtwork(
                    track = track,
                    modifier = Modifier.fillMaxSize().coverParallax(),
                    iconSize = 24.dp,
                )
                if (playing) {
                    Box(
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.38f))
                                .clickable(
                                    interactionSource = coverInteraction,
                                    indication = null,
                                    onClick = onCoverClick,
                                ),
                        contentAlignment = Alignment.Center,
                    ) {
                        AnimatedContent(
                            targetState = isPlaying,
                            transitionSpec = {
                                (fadeIn(motionTween(150)) + scaleIn(initialScale = 0.8f)) togetherWith
                                    (fadeOut(motionTween(100)) + scaleOut(targetScale = 0.8f))
                            },
                            label = "track-cover-glyph",
                            contentAlignment = Alignment.Center,
                        ) { playingNow ->
                            Icon(
                                painter =
                                    painterResource(
                                        if (playingNow) R.drawable.ic_pause else R.drawable.ic_play_arrow,
                                    ),
                                contentDescription =
                                    stringResource(
                                        if (playingNow) R.string.action_pause else R.string.action_play,
                                    ),
                                tint = Color.White,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleMedium,
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text =
                    track.artist.ifBlank { stringResource(R.string.artist_unknown) },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (showRowTools) {
            Box(
                modifier =
                    Modifier
                        .size(RowToolSize)
                        .clip(CircleShape)
                        .clickable(
                            interactionSource = handleInteraction,
                            indication = null,
                            onClick = {},
                        ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_drag_handle),
                    contentDescription = stringResource(R.string.queue_drag_handle),
                    tint =
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(
                            alpha = if (canDrag) 1f else 0.38f,
                        ),
                    modifier = Modifier.size(24.dp),
                )
            }
        } else {
            Spacer(Modifier.width(12.dp))
            AnimatedContent(
                targetState = playing,
                transitionSpec = {
                    (fadeIn(motionTween(180)) + scaleIn(initialScale = 0.8f)) togetherWith
                        (fadeOut(motionTween(120)) + scaleOut(targetScale = 0.8f))
                },
                label = "track-trailing",
                contentAlignment = Alignment.Center,
            ) { isCurrent ->
                if (isCurrent) {
                    PlayingIndicator(playing = isPlaying, levels = levels)
                } else {
                    Text(
                        text = formatDuration(track.durationMs),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun FloatingTrackRow(
    track: Track,
    selected: Boolean,
    sourcePosition: ClusterPosition,
    settling: Boolean,
    targetPosition: ClusterPosition,
) {
    val scheme = MaterialTheme.colorScheme
    var started by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { started = true }
    val sourceTop =
        if (sourcePosition == ClusterPosition.Top || sourcePosition == ClusterPosition.Single) 1f else 0f
    val sourceBottom =
        if (sourcePosition == ClusterPosition.Bottom || sourcePosition == ClusterPosition.Single) 1f else 0f
    val settleTop =
        if (targetPosition == ClusterPosition.Top || targetPosition == ClusterPosition.Single) 1f else 0f
    val settleBottom =
        if (targetPosition == ClusterPosition.Bottom || targetPosition == ClusterPosition.Single) 1f else 0f
    val morphSpec = motionTween<Float>(TrackRowMorphMs, easing = FastOutSlowInEasing)
    val pillTarget =
        when {
            selected -> 1f
            settling -> 0f
            started -> 1f
            else -> 0f
        }
    val pillProgress by
        animateFloatAsState(
            targetValue = pillTarget,
            animationSpec = morphSpec,
            label = "floating-row-pill",
        )
    val topOuter by
        animateFloatAsState(
            targetValue = if (settling) settleTop else sourceTop,
            animationSpec = morphSpec,
            label = "floating-row-top-corner",
        )
    val bottomOuter by
        animateFloatAsState(
            targetValue = if (settling) settleBottom else sourceBottom,
            animationSpec = morphSpec,
            label = "floating-row-bottom-corner",
        )
    val elevation by
        animateDpAsState(
            targetValue = if (settling) 0.dp else 6.dp,
            animationSpec = motionTween(TrackRowMorphMs),
            label = "floating-row-elevation",
        )
    val shape =
        remember(pillProgress, topOuter, bottomOuter) {
            TrackRowMorphShape(topOuter, bottomOuter, pillProgress)
        }
    Row(
        modifier =
            Modifier
                .fillMaxSize()
                .shadow(elevation, shape)
                .clip(shape)
                .background(scheme.surfaceContainerHighest)
                .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SelectionMark(selected = selected)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleMedium,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = track.artist.ifBlank { stringResource(R.string.artist_unknown) },
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box(
            modifier = Modifier.size(RowToolSize),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_drag_handle),
                contentDescription = null,
                tint = scheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

@Composable
private fun PlayingIndicator(playing: Boolean, levels: () -> FloatArray) {
    val color by
        animateColorAsState(
            targetValue =
                if (playing) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
            label = "playing-indicator-color",
        )
    val description = stringResource(R.string.track_playing)
    val bars = remember { List(PlayingBarCount) { mutableFloatStateOf(0.12f) } }
    val latestLevels by rememberUpdatedState(levels)
    LaunchedEffect(playing) {
        if (!playing) return@LaunchedEffect
        var previousFrame = 0L
        while (true) {
            withFrameNanos { frameTime ->
                val dt =
                    if (previousFrame == 0L) {
                        0f
                    } else {
                        ((frameTime - previousFrame) / 1_000_000_000f).coerceAtMost(0.05f)
                    }
                previousFrame = frameTime
                if (dt > 0f) {
                    val target = latestLevels()
                    val factor = 1f - exp(-dt * 22f)
                    bars.forEachIndexed { index, state ->
                        val goal = target.getOrElse(index) { 0.12f }.coerceIn(0.06f, 1f)
                        state.floatValue += (goal - state.floatValue) * factor
                    }
                }
            }
        }
    }
    Canvas(
        modifier =
            Modifier
                .size(24.dp)
                .semantics { contentDescription = description },
    ) {
        val barWidth = 2.5.dp.toPx()
        val gap = (size.width - barWidth * PlayingBarCount) / (PlayingBarCount - 1)
        val maxHeight = size.height * 0.8f
        val centerY = size.height / 2f
        bars.forEachIndexed { index, state ->
            val fraction = (0.18f + 0.82f * state.floatValue).coerceIn(0.12f, 1f)
            val height = maxHeight * fraction
            val left = index * (barWidth + gap)
            drawRoundRect(
                color = color,
                topLeft = Offset(left, centerY - height / 2f),
                size = Size(barWidth, height),
                cornerRadius = CornerRadius(barWidth / 2f),
            )
        }
    }
}

@Composable
private fun SelectionMark(selected: Boolean) {
    val scale by
        animateFloatAsState(
            targetValue = if (selected) 1f else 0.86f,
            animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
            label = "selection-mark-scale",
        )
    val markColor by
        animateColorAsState(
            targetValue =
                if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)
                },
            animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
            label = "selection-mark-color",
        )
    val contentColor by
        animateColorAsState(
            targetValue =
                if (selected) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
            label = "selection-mark-content",
        )
    Box(
        modifier =
            Modifier
                .size(SelectMarkSize)
                .scale(scale)
                .clip(CircleShape)
                .background(markColor),
        contentAlignment = Alignment.Center,
    ) {
        Crossfade(
            targetState = selected,
            animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
            label = "selection-mark-icon",
        ) { checked ->
            Icon(
                painter =
                    painterResource(
                        if (checked) R.drawable.ic_check else R.drawable.ic_radio_button_unchecked,
                    ),
                contentDescription =
                    stringResource(
                        if (checked) R.string.selection_selected else R.string.selection_unselected,
                    ),
                modifier = Modifier.size(20.dp),
                tint = contentColor,
            )
        }
    }
}

@Composable
private fun AddToPlaylistDialog(
    playlists: List<Playlist>,
    onPick: (String) -> Unit,
    onCreate: () -> Unit,
    onDismiss: () -> Unit,
) {
    MxDialog(
        title = stringResource(R.string.selection_add_title),
        onDismissRequest = onDismiss,
        content = {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                playlists.forEach { playlist ->
                    DialogRow(
                        label = playlist.name,
                        onClick = { onPick(playlist.name) },
                    )
                }
                DialogRow(
                    label = stringResource(R.string.playlists_create),
                    color = MaterialTheme.colorScheme.primary,
                    onClick = onCreate,
                )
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
private fun DialogRow(
    label: String,
    color: Color = MaterialTheme.colorScheme.onSurface,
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
            label = "dialog-row-press",
        )
    val background by
        animateColorAsState(
            targetValue =
                if (pressed) {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                } else {
                    Color.Transparent
                },
            animationSpec = motionTween(150),
            label = "dialog-row-background",
        )
    Row(
        modifier =
            Modifier
                .graphicsLayer {
                    scaleX = pressScale
                    scaleY = pressScale
                }
                .fillMaxWidth()
                .clip(RoundedCornerShape(ArtworkCorner))
                .background(background)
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
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun RowIcon(iconRes: Int) {
    Box(
        modifier =
            Modifier
                .size(SelectMarkSize)
                .clip(RoundedCornerShape(ArtworkCorner))
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface,
        )
    }
}

private suspend fun sharePlaylistFile(context: Context, fileName: String, content: String) {
    val dir = File(context.cacheDir, "exports")
    val file = File(dir, fileName)
    val saved = writeM3u(content) {
        dir.mkdirs()
        file.outputStream()
    }
    if (!saved) {
        Toast.makeText(context, R.string.playlist_export_failed, Toast.LENGTH_SHORT).show()
        return
    }
    runCatching {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val send =
            Intent(Intent.ACTION_SEND).apply {
                type = "audio/x-mpegurl"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        context.startActivity(Intent.createChooser(send, context.getString(R.string.playlist_share_title)))
    }
}

private fun formatDuration(durationMs: Long): String {
    val totalSeconds = (durationMs / 1000).coerceAtLeast(0)
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%d:%02d".format(minutes, seconds)
}
