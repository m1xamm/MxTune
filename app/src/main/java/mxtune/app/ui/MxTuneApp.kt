package mxtune.app.ui

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import mxtune.app.theme.motionSpring
import mxtune.app.theme.motionTween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.referentialEqualityPolicy
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mxtune.app.R
import mxtune.app.backup.BackupController
import mxtune.app.player.PlayerPrefs
import mxtune.app.theme.ThemePrefs
import mxtune.app.ui.nav.NavbarPrefs
import mxtune.app.data.FAVORITES_PLAYLIST_KEY
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import mxtune.app.data.PlaylistStore
import mxtune.app.sharing.IrohTrackReference
import mxtune.app.sharing.PlaylistInvitation
import mxtune.app.sharing.ReceivedPlaylistStatus
import mxtune.app.sharing.ReceivedPlaylists
import mxtune.app.ui.playlists.PlaylistInvitationDialog
import mxtune.app.data.Track
import mxtune.app.data.applyTrackOrder
import mxtune.app.player.PlayerController
import mxtune.app.player.PreviewPlayer
import mxtune.app.player.SharedPlaybackFailure
import mxtune.app.player.SharedPlaybackIssue
import mxtune.app.ui.player.copyTrackTo
import mxtune.app.ui.player.exportFileName
import mxtune.app.theme.GradientArea
import mxtune.app.theme.themedBackground
import mxtune.app.ui.home.HomeScreen
import mxtune.app.ui.history.StatisticsMorph
import mxtune.app.ui.history.StatisticsOverlay
import mxtune.app.ui.nav.ActiveTrackSettings
import mxtune.app.ui.nav.ExpandedMiniPlayerBottomSpace
import mxtune.app.ui.nav.LocalMiniPlayerBottomSpace
import mxtune.app.ui.nav.MainTab
import mxtune.app.ui.nav.MiniPlayerPosition
import mxtune.app.ui.nav.MiniGestures
import mxtune.app.ui.nav.MiniGestureFeedback
import mxtune.app.ui.nav.FloatingMiniHint
import mxtune.app.ui.nav.MxBottomNav
import mxtune.app.ui.nav.MxMiniPlayer
import mxtune.app.ui.nav.NavbarAppearance
import mxtune.app.ui.nav.NavbarLayoutSettings
import mxtune.app.ui.nav.NavbarStyle
import mxtune.app.ui.player.PlayerMorphOverlay
import mxtune.app.ui.player.MiniMorphSurface
import mxtune.app.search.DownloadManager
import mxtune.app.search.DownloadState
import mxtune.app.search.SearchController
import mxtune.app.search.SearchPage
import mxtune.app.search.RemoteTrack
import mxtune.app.ui.playlists.PlaylistSharePage
import mxtune.app.ui.playlists.PlaylistsScreen
import mxtune.app.ui.search.SearchContextMenu
import mxtune.app.ui.search.PreviewOrigin
import mxtune.app.ui.search.RemoteArtwork
import mxtune.app.ui.search.SearchScreen
import mxtune.app.theme.ThemeSettings
import mxtune.app.player.PlayerSettings
import mxtune.app.ui.settings.SettingsPage
import mxtune.app.ui.settings.SettingsScreen
import mxtune.app.ui.settings.AppUpdateSheet
import mxtune.app.ui.settings.rememberAppUpdates
import mxtune.app.ui.topbar.MxTopBar
import mxtune.app.ui.topbar.MxTopBarAction
import mxtune.app.ui.topbar.TopBarContent

internal val SheetCorner = 24.dp
internal val pageMotion get() = motionSpring<Float>(dampingRatio = 0.9f, stiffness = 650f)

@Composable
internal fun TransitionPage(
    bar: TopBarContent?,
    contentModifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        if (bar != null) {
            MxTopBar(
                title = bar.title,
                subtitle = bar.subtitle,
                leftAction = bar.leftAction,
                rightActions = bar.rightActions,
            )
        }
        val sheet = if (bar == null) Modifier else Modifier
            .clip(RoundedCornerShape(topStart = SheetCorner, topEnd = SheetCorner))
            .themedBackground(MaterialTheme.colorScheme.surfaceContainer, GradientArea.Surfaces)
        Box(Modifier.fillMaxWidth().weight(1f).then(sheet).then(contentModifier)) { content() }
    }
}

private val SwoopEasing = CubicBezierEasing(0.85f, 0f, 0.15f, 1f)
private const val PlayerMorphDurationMs = 560

internal fun playerMorphSpec(distance: Float = 1f) =
    motionTween<Float>(
        (PlayerMorphDurationMs * distance.coerceIn(0f, 1f)).toInt().coerceAtLeast(180),
        easing = SwoopEasing,
    )

@Composable
private fun PlayerTouchBlocker(allowChildDrags: Boolean = false, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().then(if (allowChildDrags) Modifier else Modifier.blockPlayerTouches())) {
        if (allowChildDrags) Box(Modifier.matchParentSize().blockPlayerTouches())
        content()
    }
}

private fun Modifier.blockPlayerTouches(): Modifier = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) {
            awaitPointerEvent().changes.forEach { it.consume() }
        }
    }
}

@Composable
internal fun MxTuneApp(
    playlistInvitation: PlaylistInvitation? = null,
    onPlaylistInvitationHandled: () -> Unit = {},
    themeSettings: ThemeSettings = ThemeSettings(),
    onThemeSettingsChange: (ThemeSettings) -> Unit = {},
    playerSettings: PlayerSettings = PlayerSettings(),
    onPlayerSettingsChange: (PlayerSettings) -> Unit = {},
    activeTrackSettings: ActiveTrackSettings = ActiveTrackSettings(),
    onActiveTrackSettingsChange: (ActiveTrackSettings) -> Unit = {},
    navbarAppearance: NavbarAppearance = NavbarAppearance(),
    onNavbarAppearanceChange: (NavbarAppearance) -> Unit = {},
    navbarLayout: NavbarLayoutSettings = NavbarLayoutSettings(),
    onNavbarLayoutChange: (NavbarLayoutSettings) -> Unit = {},
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val player = remember { PlayerController.get(context) }
    val store = remember { PlaylistStore(context) }
    val receivedPlaylists = remember { ReceivedPlaylists(context.applicationContext) }
    val receivedEntries by receivedPlaylists.entries.collectAsState()
    var receivedOpenRequest by remember { mutableStateOf<String?>(null) }
    var playlistRevision by remember { mutableIntStateOf(0) }
    val library = rememberLibraryState()
    val downloadManager =
        remember {
            DownloadManager(context, store).apply {
                onLibraryChanged = {
                    library.refresh()
                    playlistRevision++
                }
            }
        }
    val searchController = remember { SearchController(context, store, downloadManager) }
    val previewPlayer = remember { PreviewPlayer(context) }
    val previewDownloadAction = remember { mutableStateOf<((RemoteTrack) -> Unit)?>(null) }
    val downloadedTracks by downloadManager.downloaded.collectAsState()
    val downloadStates by downloadManager.states.collectAsState()
    val sharedDownloadKey = player.currentTrack?.streamUri?.toString()
    val sharedDownloadState = sharedDownloadKey?.let(downloadStates::get)
    var pendingSharedDownload by remember { mutableStateOf<Track?>(null) }
    val sharedDownloadPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val track = pendingSharedDownload
        pendingSharedDownload = null
        if (granted && track != null) downloadManager.downloadShared(track)
    }
    LaunchedEffect(sharedDownloadKey, sharedDownloadState) {
        if (sharedDownloadKey != null && sharedDownloadState == DownloadState.Failed) {
            Toast.makeText(context, R.string.search_download_failed, Toast.LENGTH_SHORT).show()
        }
    }
    val startSharedDownload: (Track) -> Unit = { track ->
        val permission = Manifest.permission.WRITE_EXTERNAL_STORAGE
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P &&
            ContextCompat.checkSelfPermission(context, permission) != PackageManager.PERMISSION_GRANTED
        ) {
            pendingSharedDownload = track
            sharedDownloadPermission.launch(permission)
        } else {
            downloadManager.downloadShared(track)
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            previewPlayer.release()
            downloadManager.release()
            searchController.release()
        }
    }

    var selectedTab by remember { mutableStateOf(MainTab.Home) }
    var playerExpanded by remember { mutableStateOf(false) }
    var previewExpanded by remember { mutableStateOf(false) }
    var miniHidden by remember { mutableStateOf(false) }
    val miniPrefs = remember { context.getSharedPreferences("navbar", android.content.Context.MODE_PRIVATE) }
    var miniGestures by remember { mutableStateOf(MiniGestures.load(miniPrefs)) }
    val miniFeedback = remember { MiniGestureFeedback() }
    var hiddenTrack by remember { mutableStateOf<Long?>(null) }
    var resumeTrack by remember { mutableStateOf(false) }
    var showIdleMini by remember { mutableStateOf(false) }
    var overlayPreviewMode by remember { mutableStateOf(false) }
    var previewCardBounds by remember { mutableStateOf<Rect?>(null) }
    var previewArtBounds by remember { mutableStateOf<Rect?>(null) }
    var previewOrigin by remember { mutableStateOf<PreviewOrigin?>(null) }
    var lastPreviewError by remember { mutableIntStateOf(0) }
    val settingsLayer = rememberNavTransition(false)
    val settingsStack = rememberNavTransition(SettingsPage.Main)
    val statistics = remember { StatisticsMorph() }
    val playerSettingsLayer = rememberNavTransition(false)
    val playerSettingsStack = rememberNavTransition(SettingsPage.Player)
    var settingsSearching by remember { mutableStateOf(false) }
    var settingsSearchQuery by remember { mutableStateOf("") }
    val closeSettingsSearch: () -> Unit = {
        settingsSearching = false
        settingsSearchQuery = ""
    }
    var editingCustomThemeId by remember { mutableStateOf<String?>(null) }
    val searchTransition = rememberNavTransition<SearchPage?>(null)
    val playlistsTransition = rememberNavTransition(false)
    val playlistShareTransition = rememberNavTransition<PlaylistSharePage?>(null)
    val playlistTransitionActive = selectedTab == MainTab.Playlists &&
        (playlistsTransition.active || playlistShareTransition.active)
    val pageTransitionActive = playlistTransitionActive ||
        (selectedTab == MainTab.Search && searchTransition.active)
    val activePlaylist = player.activePlaylist
    var favoriteIds by remember { mutableStateOf(store.loadFavorites()) }
    var externalPickPlaylist by remember { mutableStateOf<String?>(null) }
    val selectPlaylist: (String?) -> Unit = player::selectPlaylist
    val home = selectedTab == MainTab.Home
    val localTracks = library.tracks
    val shared = player.currentTrack?.streamUri != null
    val continuation = player.continuation
    LaunchedEffect(localTracks, home, activePlaylist, continuation, shared, if (home) favoriteIds else null, if (home) playlistRevision else 0) {
        if (localTracks == null || shared) return@LaunchedEffect
        player.libraryTracks = localTracks
        val tracks = when (val source = activePlaylist) {
            null -> applyTrackOrder(localTracks, continuation ?: store.loadBuiltInOrder(null))
            FAVORITES_PLAYLIST_KEY -> applyTrackOrder(
                localTracks.filter { it.id in favoriteIds },
                store.loadBuiltInOrder(source),
            )
            else -> {
                val ids = store.load().firstOrNull { it.name == source }?.trackIds ?: return@LaunchedEffect
                val byId = localTracks.associateBy { it.id }
                ids.mapNotNull(byId::get)
            }
        }
        val id = player.currentTrack?.id
        val filtered = id != null && localTracks.none { it.id == id } && library.entries.orEmpty().any { it.track.id == id }
        player.syncLibraryQueue(tracks, filtered)
    }
    val toggleFavorite: (Long) -> Unit = { id ->
        val updated = if (id in favoriteIds) favoriteIds - id else favoriteIds + id
        favoriteIds = updated
        store.saveFavorites(updated)
    }
    val playerPlaylistTitle = player.sharedPlaylistTitle ?:
        when (activePlaylist) {
            null -> stringResource(R.string.playlists_all_tracks)
            FAVORITES_PLAYLIST_KEY -> stringResource(R.string.playlists_favorites)
            else -> activePlaylist.orEmpty()
        }
    val editablePlaylist = activePlaylist?.takeIf {
        it != FAVORITES_PLAYLIST_KEY && player.currentTrack?.streamUri == null
    }
    var playlistsTitle by remember { mutableStateOf<String?>(null) }
    var playlistsLeftAction by remember { mutableStateOf<MxTopBarAction?>(null) }
    var playlistsRightActions by remember { mutableStateOf<List<MxTopBarAction>?>(null) }
    var playlistsActionBounds by remember { mutableStateOf<Rect?>(null) }
    var playlistsSearching by remember { mutableStateOf(false) }
    var playlistsSearchQuery by remember { mutableStateOf("") }
    var selection by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var searchMenuOpen by remember { mutableStateOf(false) }
    var searchMenuAnchor by remember { mutableStateOf<Rect?>(null) }
    val navHazeState = remember { HazeState() }
    val backdropHazeState = remember { HazeState() }
    val overlayHost = remember { OverlayHost() }
    val cardSpec = pageMotion

    val morph = remember { Animatable(0f) }
    val morphVisible by remember { derivedStateOf { morph.value > 0f } }
    var miniOpeningDrag by remember { mutableStateOf(false) }
    var miniOpeningProgress by remember { mutableFloatStateOf(0f) }
    var miniOpeningSettle by remember { mutableStateOf<Job?>(null) }
    var miniOriginSurface by remember { mutableStateOf<MiniMorphSurface?>(null) }
    var miniSurfaceShape by remember { mutableStateOf<Shape?>(null) }
    var headerCollapse by remember { mutableFloatStateOf(0f) }
    var headerClosing by remember { mutableStateOf(false) }
    var headerSettle by remember { mutableStateOf<Job?>(null) }
    val collapseFromHeader by remember { derivedStateOf { headerCollapse > 0f || headerClosing } }
    val preview = remember { mutableFloatStateOf(0f) }
    var previewOffsetX by remember { mutableFloatStateOf(0f) }
    var previewOffsetY by remember { mutableFloatStateOf(0f) }
    val scope = rememberCoroutineScope()
    val backup = remember {
        BackupController(context.applicationContext, scope, store, downloadManager) { restoredSettings ->
            if (restoredSettings) {
                val navbar = NavbarPrefs(context)
                onThemeSettingsChange(ThemePrefs(context).load())
                onPlayerSettingsChange(PlayerPrefs(context).load())
                onActiveTrackSettingsChange(navbar.loadActiveTrack())
                onNavbarAppearanceChange(navbar.loadAppearance())
                onNavbarLayoutChange(navbar.loadLayout())
                library.update(library.preferences.read())
            }
            favoriteIds = store.loadFavorites()
            playlistRevision++
            library.refresh()
        }
    }
    var pendingExportTrack by remember { mutableStateOf<Track?>(null) }
    var pendingDeleteTrack by remember { mutableStateOf<Track?>(null) }
    val completeTrackDelete: (Long) -> Unit = { id ->
        store.removeTrackIds(listOf(id))
        favoriteIds = store.loadFavorites()
        playlistRevision++
        library.refresh()
        player.removeTrack(id)
        if (player.queueSize == 0) playerExpanded = false
    }
    val exportTrackLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("audio/*")) { uri ->
            val track = pendingExportTrack
            pendingExportTrack = null
            if (uri != null && track != null) {
                scope.launch {
                    val ok = copyTrackTo(context, track, uri)
                    val message =
                        context.getString(
                            if (ok) R.string.track_exported else R.string.track_export_failed,
                        )
                    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                }
            }
        }
    val deleteTrackLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
            val target = pendingDeleteTrack
            pendingDeleteTrack = null
            if (result.resultCode == Activity.RESULT_OK && target != null) {
                completeTrackDelete(target.id)
            }
        }
    val exportTrack: (Track) -> Unit = { track ->
        pendingExportTrack = track
        exportTrackLauncher.launch(exportFileName(context, track))
    }
    val deleteTrack: (Track) -> Unit = { track ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            pendingDeleteTrack = track
            val launched =
                runCatching {
                    val pendingIntent =
                        MediaStore.createDeleteRequest(context.contentResolver, listOf(track.uri))
                    deleteTrackLauncher.launch(
                        IntentSenderRequest.Builder(pendingIntent.intentSender).build(),
                    )
                }
            if (launched.isFailure) pendingDeleteTrack = null
        } else {
            scope.launch {
                val deleted =
                    withContext(Dispatchers.IO) {
                        runCatching {
                            context.contentResolver.delete(track.uri, null, null) > 0
                        }.getOrDefault(false)
                    }
                if (deleted) completeTrackDelete(track.id)
            }
        }
    }
    val backGestureToken = remember { intArrayOf(0) }
    var cardBounds by remember { mutableStateOf<Rect?>(null) }
    var cardArtBounds by remember { mutableStateOf<Rect?>(null) }
    var cardInfoBounds by remember { mutableStateOf<Rect?>(null) }
    var cardSeekBounds by remember { mutableStateOf<Rect?>(null) }
    var cardControlsBounds by remember { mutableStateOf<Rect?>(null) }
    var miniArtBounds by remember { mutableStateOf<Rect?>(null) }
    var miniBounds by remember { mutableStateOf<Rect?>(null) }
    var morphCardBounds by remember { mutableStateOf<Rect?>(null) }
    var morphArtBounds by remember { mutableStateOf<Rect?>(null) }
    var morphInfoBounds by remember { mutableStateOf<Rect?>(null) }
    var morphSeekBounds by remember { mutableStateOf<Rect?>(null) }
    var morphControlsBounds by remember { mutableStateOf<Rect?>(null) }
    var morphFromMini by remember { mutableStateOf(false) }
    var rootSize by remember { mutableStateOf(IntSize.Zero) }

    val overlayVisible = playerExpanded || previewExpanded
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { player.savePlaybackPosition() }
    LaunchedEffect(lifecycle, player) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { player.observeAudioLevels() }
    }
    val playingSharedTrack = IrohTrackReference.fromUri(player.currentTrack?.streamUri)
    val sharedPlaylist = receivedEntries.firstOrNull { it.target == playingSharedTrack?.target }
    val receivedIds = if (selectedTab == MainTab.Playlists) {
        receivedEntries.mapTo(mutableSetOf()) { it.id }
    } else {
        setOfNotNull(sharedPlaylist?.id)
    }
    LaunchedEffect(lifecycle, receivedIds) {
        if (receivedIds.isNotEmpty()) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    receivedPlaylists.refresh(receivedIds)
                    delay(20_000)
                }
            }
        }
    }
    LaunchedEffect(playingSharedTrack, sharedPlaylist) {
        val reference = playingSharedTrack ?: return@LaunchedEffect
        val playlist = sharedPlaylist ?: return@LaunchedEffect
        when {
            playlist.status == ReceivedPlaylistStatus.Closed ->
                player.stopUnavailableSharedTrack(SharedPlaybackFailure.Closed)
            playlist.status == ReceivedPlaylistStatus.Available && playlist.tracks.none { it.id == reference.trackId } ->
                player.stopUnavailableSharedTrack(SharedPlaybackFailure.TrackUnavailable)
            else -> Unit
        }
    }
    var dismissedPlaybackIssue by remember { mutableStateOf<SharedPlaybackIssue?>(null, referentialEqualityPolicy()) }
    val playbackIssue = player.sharedPlaybackIssue
    if (playbackIssue != null && playbackIssue !== dismissedPlaybackIssue && playlistInvitation == null) {
        val canRetry = playbackIssue.failure == SharedPlaybackFailure.Connection
        val dismiss = { dismissedPlaybackIssue = playbackIssue }
        MxDialog(
            title = stringResource(when (playbackIssue.failure) {
                SharedPlaybackFailure.Connection -> R.string.shared_playback_connection_lost
                SharedPlaybackFailure.Closed -> R.string.received_playlist_closed
                SharedPlaybackFailure.TrackUnavailable -> R.string.shared_playback_track_unavailable
                SharedPlaybackFailure.Audio -> R.string.shared_playback_audio_error
            }),
            onDismissRequest = dismiss,
            buttons = {
                MxDialogButton(
                    stringResource(R.string.action_close),
                    if (canRetry) DialogButtonPosition.Start else DialogButtonPosition.Single,
                    dismiss,
                )
                if (canRetry) {
                    MxDialogButton(stringResource(R.string.search_retry), DialogButtonPosition.End, player::retrySharedPlayback)
                }
            },
        )
    }
    fun openInvitation(invitation: PlaylistInvitation) {
        statistics.dismiss()
        receivedOpenRequest = receivedPlaylists.add(invitation).id
        selectedTab = MainTab.Playlists
        settingsLayer.snap(false)
        playerSettingsLayer.snap(false)
        previewExpanded = false
        playerExpanded = false
        onPlaylistInvitationHandled()
    }
    if (playlistInvitation != null) {
        val existing = receivedEntries.any { it.target == playlistInvitation.target }
        if (existing) {
            LaunchedEffect(playlistInvitation) { openInvitation(playlistInvitation) }
        } else {
            PlaylistInvitationDialog(
                playlistInvitation.nickname,
                onDismiss = onPlaylistInvitationHandled,
                onAdd = { openInvitation(playlistInvitation) },
            )
        }
    }
    val settingsOnPlayer = playerSettingsLayer.current || playerSettingsLayer.active
    val backSettingsLayer = if (settingsOnPlayer) playerSettingsLayer else settingsLayer
    val backSettingsStack = if (settingsOnPlayer) playerSettingsStack else settingsStack
    val backSettingsRoot = if (settingsOnPlayer) SettingsPage.Player else SettingsPage.Main
    val settingsBackEnabled = backSettingsLayer.current && (settingsOnPlayer || !overlayVisible)
    fun backFromSettingsPage(
        page: SettingsPage,
        layer: NavTransition<Boolean>,
        stack: NavTransition<SettingsPage>,
        root: SettingsPage,
    ) {
        if (page != stack.current) return
        val parent = page.parent
        if (page == root || parent == null) {
            layer.navigateTo(
                target = false,
                enterFromRight = false,
                incomingOnTop = false,
                spec = cardSpec,
                cardExit = true,
                onDone = { stack.snap(root) },
            )
        } else {
            stack.navigateTo(
                target = parent,
                enterFromRight = false,
                incomingOnTop = false,
                spec = cardSpec,
                cardExit = true,
            )
        }
    }
    LaunchedEffect(player.isPlaying, player.currentTrack?.id, previewPlayer.key) {
        if (player.isPlaying) {
            miniHidden = false
            if (previewPlayer.miniHidden) previewPlayer.stop()
        }
        if (player.isPlaying || hiddenTrack != player.currentTrack?.id || previewPlayer.key != null) hiddenTrack = null
    }
    LaunchedEffect(hiddenTrack, previewPlayer.miniHidden) {
        if (hiddenTrack != null || previewPlayer.miniHidden) {
            delay(5000)
            hiddenTrack = null
            if (previewPlayer.miniHidden) previewPlayer.stop()
        }
    }
    val playbackFailedText = stringResource(R.string.search_playback_failed)
    LaunchedEffect(previewPlayer.errorEvents) {
        if (previewPlayer.errorEvents > lastPreviewError) {
            lastPreviewError = previewPlayer.errorEvents
            Toast.makeText(context, playbackFailedText, Toast.LENGTH_SHORT).show()
            if (previewExpanded) previewExpanded = false
        }
    }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(overlayVisible) {
        if (overlayVisible) {
            if (selectedTab == MainTab.Playlists && playlistsSearching) {
                focusManager.clearFocus()
                keyboard?.hide()
            }
            val dragProgress = if (miniOpeningDrag) miniOpeningProgress else 0f
            if (miniOpeningDrag) {
                miniOpeningSettle?.cancel()
                morph.snapTo(dragProgress)
                miniOpeningDrag = false
                miniOpeningProgress = 0f
            }
            if (preview.floatValue != 0f) {
                val start = preview.floatValue
                launch {
                    animate(start, 0f, animationSpec = motionTween(220, easing = SwoopEasing)) { value, _ ->
                        preview.floatValue = value
                    }
                }
            }
            morph.animateTo(
                targetValue = 1f,
                animationSpec = playerMorphSpec(1f - dragProgress),
            )
        } else {
            if (headerCollapse > 0f) {
                headerSettle?.cancel()
                headerClosing = true
                morph.snapTo(1f - headerCollapse)
                headerCollapse = 0f
            }
            val closingPreview = preview.floatValue
            val closingX = previewOffsetX
            val closingY = previewOffsetY
            val closingSpec = if (morphFromMini || headerClosing) playerMorphSpec(morph.value) else playerMorphSpec()
            coroutineScope {
                if (closingPreview != 0f) {
                    launch {
                        animate(
                            closingPreview,
                            0f,
                            animationSpec = closingSpec,
                        ) { value, _ ->
                            preview.floatValue = value
                        }
                    }
                }
                if (closingX != 0f) {
                    launch {
                        animate(
                            closingX,
                            0f,
                            animationSpec = closingSpec,
                        ) { value, _ ->
                            previewOffsetX = value
                        }
                    }
                }
                if (closingY != 0f) {
                    launch {
                        animate(
                            closingY,
                            0f,
                            animationSpec = closingSpec,
                        ) { value, _ ->
                            previewOffsetY = value
                        }
                    }
                }
                morph.animateTo(
                    targetValue = 0f,
                    animationSpec = closingSpec,
                )
            }
            preview.floatValue = 0f
            previewOffsetX = 0f
            previewOffsetY = 0f
            overlayPreviewMode = false
            previewCardBounds = null
            previewArtBounds = null
            previewOrigin = null
            morphFromMini = false
            miniOriginSurface = null
            headerClosing = false
        }
    }
    PredictiveBackHandler(enabled = overlayVisible && !playerSettingsLayer.current) { events ->
        val token = ++backGestureToken[0]
        val gesture = BackPreview()
        var committed = false
        try {
            events.collect { event ->
                gesture.update(event)
                val offset = backPreviewOffset(
                    gesture.progress,
                    gesture.fromRight,
                    gesture.verticalDrag,
                    rootSize.width.toFloat(),
                    rootSize.height.toFloat(),
                    density,
                )
                previewOffsetX = offset.x
                previewOffsetY = offset.y
                preview.floatValue = gesture.progress
            }
            committed = true
        } catch (_: CancellationException) {
            committed = false
        }
        if (backGestureToken[0] != token) return@PredictiveBackHandler
        if (committed) {
            if (previewExpanded) previewExpanded = false else playerExpanded = false
        } else {
            val from = preview.floatValue
            val fromX = previewOffsetX
            val fromY = previewOffsetY
            scope.launch {
                animate(1f, 0f, animationSpec = BackCancelSpec) { remaining, _ ->
                    if (backGestureToken[0] == token) {
                        preview.floatValue = from * remaining
                        previewOffsetX = fromX * remaining
                        previewOffsetY = fromY * remaining
                    }
                }
            }
        }
    }
    BackHandler(enabled = overlayVisible && !playerSettingsLayer.current && Build.VERSION.SDK_INT < 34) {
        if (previewExpanded) previewExpanded = false else playerExpanded = false
    }
    PredictiveBackHandler(enabled = settingsBackEnabled && !settingsSearching) { events ->
        val page = backSettingsStack.current
        val parent = page.parent
        val closeLayer = page == backSettingsRoot || parent == null
        val token =
            if (closeLayer) {
                backSettingsLayer.beginBack(true, false, incomingOnTop = false)
            } else {
                backSettingsStack.beginBack(page, requireNotNull(parent), incomingOnTop = false)
            }
        var committed = false
        try {
            events.collect { event ->
                if (closeLayer) {
                    backSettingsLayer.seekBack(event)
                } else {
                    backSettingsStack.seekBack(event)
                }
            }
            committed = true
        } catch (_: CancellationException) {
            committed = false
        }
        if (closeLayer) {
            if (!backSettingsLayer.isToken(token)) return@PredictiveBackHandler
            backSettingsLayer.finishBack(token, committed, cardSpec) {
                backSettingsStack.snap(backSettingsRoot)
            }
        } else {
            if (!backSettingsStack.isToken(token)) return@PredictiveBackHandler
            backSettingsStack.finishBack(token, committed, cardSpec)
        }
    }
    BackHandler(
        enabled = settingsBackEnabled && !settingsSearching && Build.VERSION.SDK_INT < 34,
    ) {
        backFromSettingsPage(backSettingsStack.current, backSettingsLayer, backSettingsStack, backSettingsRoot)
    }
    BackHandler(
        enabled = settingsBackEnabled && settingsSearching,
        onBack = closeSettingsSearch,
    )
    BackHandler(
        enabled =
            !overlayVisible &&
                !settingsLayer.current &&
                selectedTab != MainTab.Home &&
                !(selectedTab == MainTab.Search && searchTransition.current != null) &&
                !(selectedTab == MainTab.Playlists && playlistsLeftAction != null),
    ) {
        selectedTab = MainTab.Home
    }
    LaunchedEffect(selectedTab) {
        if (selectedTab != MainTab.Playlists) {
            playlistShareTransition.snap(null)
            playlistsTitle = null
            selection = emptySet()
            playlistsSearching = false
            playlistsSearchQuery = ""
        }
    }
    val updates = rememberAppUpdates()
    val updateOffer = updates.offer
    val updateLabel = if (updateOffer == null) stringResource(R.string.update_title) else {
        stringResource(R.string.update_available_badge, updateOffer.apk.version)
    }
    val updatesAction = MxTopBarAction(
        R.drawable.ic_download,
        updateLabel,
        showBadge = updateOffer != null,
        onClick = updates::open,
    )
    val settingsLabel = stringResource(R.string.nav_settings)
    val searchMenuLabel = stringResource(R.string.search_menu)
    val searchBackLabel = stringResource(R.string.search_back)
    val searchRecommendationsLabel = stringResource(R.string.search_recommendations)
    val searchTabLabel = stringResource(R.string.nav_search)
    val settingsSearchLabel = stringResource(R.string.settings_search_hint)
    val searchPage = if (selectedTab == MainTab.Search) searchTransition.current else null
    val searchMenuAction =
        MxTopBarAction(
            R.drawable.ic_more_vert,
            searchMenuLabel,
        ) {
            searchMenuOpen = !searchMenuOpen
        }
    val settingsAction = MxTopBarAction(R.drawable.ic_nav_settings, settingsLabel) {
        if (settingsLayer.current) return@MxTopBarAction
        settingsStack.snap(SettingsPage.Main)
        settingsLayer.navigateTo(
            target = true,
            enterFromRight = true,
            incomingOnTop = true,
            spec = cardSpec,
        )
    }
    val settingsSearchAction = MxTopBarAction(R.drawable.ic_nav_search, settingsSearchLabel) { settingsSearching = true }
    val searchSpecOf: (SearchPage?) -> TopBarContent = { page ->
        val title =
            when (page) {
                is SearchPage.Artist -> page.artist.name
                is SearchPage.Album -> page.album.name
                SearchPage.Recommendations -> searchRecommendationsLabel
                null -> searchTabLabel
            }
        val subtitle =
            (page as? SearchPage.Album)?.album?.artist?.takeIf { it.isNotBlank() }
        TopBarContent(
            title = title,
            subtitle = subtitle,
            leftAction =
                if (page != null) {
                    MxTopBarAction(R.drawable.ic_arrow_back, searchBackLabel) {
                        searchController.closePage()
                    }
                } else {
                    updatesAction
                },
            rightActions = if (page == null) listOf(searchMenuAction) else emptyList(),
        )
    }
    val searchTopBar = searchSpecOf(searchPage)
    val baseTitle =
        if (selectedTab == MainTab.Search) {
            searchTopBar.title
        } else {
            when {
                selectedTab == MainTab.Home -> stringResource(R.string.app_name)
                selectedTab == MainTab.Playlists && playlistsTitle != null ->
                    playlistsTitle.orEmpty()
                else -> stringResource(selectedTab.labelRes)
            }
        }
    val baseSubtitle = if (selectedTab == MainTab.Search) searchTopBar.subtitle else null
    val baseLeftAction =
        if (selectedTab == MainTab.Search) {
            searchTopBar.leftAction
        } else if (selectedTab == MainTab.Playlists && playlistsLeftAction != null) {
            playlistsLeftAction!!
        } else {
            updatesAction
        }
    val baseRightActions =
        if (selectedTab == MainTab.Search) {
            searchTopBar.rightActions
        } else if (selectedTab == MainTab.Playlists) {
            playlistsRightActions.orEmpty()
        } else {
            listOf(settingsAction)
        }
    LaunchedEffect(selectedTab, playerExpanded, searchPage, settingsLayer.current) {
        if (
            selectedTab != MainTab.Search ||
                playerExpanded ||
                searchPage != null ||
                settingsLayer.current
        ) {
            searchMenuOpen = false
        }
    }
    val previewActive = selectedTab == MainTab.Search && previewPlayer.track != null && !previewPlayer.miniHidden
    val miniFavorite = !previewActive && player.currentTrack?.id in favoriteIds
    val hasMainTrack = player.currentTrack != null
    val mainActive = hasMainTrack && (player.hasLoadedMedia || showIdleMini) && !miniHidden
    val miniVisible = previewActive || mainActive || (collapseFromHeader && hasMainTrack && !overlayPreviewMode)
    val navInsets = WindowInsets.navigationBars
    val layoutDirection = LocalLayoutDirection.current
    val horizontalInset = navInsets.getLeft(density, layoutDirection) + navInsets.getRight(density, layoutDirection)
    val navbarAvailableWidth = with(density) { (rootSize.width - horizontalInset).coerceAtLeast(0).toDp() }
    val effectiveMiniPosition = navbarLayout.effectivePosition(
        activeTrackSettings.position,
        activeTrackSettings.style,
        navbarAvailableWidth,
    )
    val defaultNavbarDimensions = NavbarStyle.Modern.defaults
    val navbarExtraSpace = (
        navbarLayout.options.heightDp + navbarLayout.options.bottomDp -
            defaultNavbarDimensions.heightDp - defaultNavbarDimensions.bottomDp
        ).coerceAtLeast(0).dp
    val miniSourceColors = MaterialTheme.colorScheme
    val miniBrightness = (navbarAppearance.brightness - 50) / 50f
    val miniTint = lerp(
        miniSourceColors.surface,
        if (miniBrightness < 0f) Color.Black else Color.White,
        kotlin.math.abs(miniBrightness) * 0.32f,
    ).copy(alpha = 1f - navbarAppearance.transparencyFor(miniSourceColors.surface) / 100f)
    val miniSurfaceColor = miniTint.compositeOver(miniSourceColors.surfaceContainer)
    fun captureMiniOrigin(isPreview: Boolean, shape: Shape?) {
        val rect = miniArtBounds
        val container = miniBounds ?: rect
        morphFromMini = true
        miniOriginSurface = MiniMorphSurface(shape, miniSurfaceColor)
        overlayPreviewMode = isPreview
        if (isPreview) {
            previewCardBounds = container
            previewArtBounds = rect
            previewOrigin = null
        } else {
            morphCardBounds = container
            morphArtBounds = rect
            morphInfoBounds = null
            morphSeekBounds = null
            morphControlsBounds = null
        }
    }
    val miniPlayer: @Composable (Shape?) -> Unit = { glassShape ->
        val isPreview = previewActive
        val isPlaying = if (isPreview) previewPlayer.isPlaying else player.isPlaying
        val loading = isPreview && previewPlayer.isLoading
        val position = if (isPreview) previewPlayer.positionMs else player.positionMs
        val duration = if (isPreview) previewPlayer.durationMs else player.durationMs
        val progress = if (duration > 0L) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
        MxMiniPlayer(
            hazeState = navHazeState,
            appearance = navbarAppearance,
            glassShape = glassShape,
            isPlaying = isPlaying,
            loading = loading,
            progress = progress,
            replacedByMorph = {
                (morphFromMini || collapseFromHeader) &&
                    (if (miniOpeningDrag) miniOpeningProgress else morph.value) > 0f
            },
            expanded = effectiveMiniPosition == MiniPlayerPosition.Above,
            title = (if (isPreview) previewPlayer.track?.title else player.currentTrack?.title).orEmpty(),
            artist = (if (isPreview) previewPlayer.track?.artist else player.currentTrack?.artist)
                ?.takeIf { it.isNotBlank() } ?: stringResource(R.string.artist_unknown),
            onPrevious = if (isPreview) null else player::previous,
            onNext = if (isPreview) null else player::next,
            gestures = miniGestures,
            feedback = miniFeedback,
            gestureTarget = if (isPreview) previewPlayer.key else player.currentTrack?.id,
            favorite = miniFavorite,
            onFavorite = player.currentTrack?.takeIf { !isPreview && it.streamUri == null }?.let { track ->
                { toggleFavorite(track.id) }
            },
            art = {
                if (isPreview) {
                    RemoteArtwork(
                        url = previewPlayer.track?.coverUrl,
                        modifier = Modifier.fillMaxSize(),
                        iconSize = 12.dp,
                    )
                } else {
                    TrackArtwork(
                        track = player.currentTrack,
                        modifier = Modifier.fillMaxSize(),
                        iconSize = 12.dp,
                    )
                }
            },
            onBounds = {
                miniBounds = it
                miniSurfaceShape = glassShape
            },
            onCoverBounds = { miniArtBounds = it },
            onOpen = {
                captureMiniOrigin(isPreview, glassShape)
                if (isPreview) previewExpanded = true else playerExpanded = true
            },
            onOpenDrag = drag@{ distance ->
                val origin = miniBounds ?: return@drag
                if (overlayVisible || morph.value > 0f) return@drag
                if (!miniOpeningDrag && distance > 0f) {
                    miniOpeningSettle?.cancel()
                    captureMiniOrigin(isPreview, glassShape)
                    miniOpeningDrag = true
                }
                if (miniOpeningDrag) {
                    miniOpeningProgress = (distance / origin.top.coerceAtLeast(1f)).coerceIn(0f, 0.99f)
                }
            },
            onOpenDragEnd = end@{ commit ->
                if (!miniOpeningDrag) return@end
                if (commit && miniOpeningProgress > 0f) {
                    if (overlayPreviewMode) previewExpanded = true else playerExpanded = true
                } else {
                    miniOpeningSettle?.cancel()
                    miniOpeningSettle = scope.launch {
                        animate(miniOpeningProgress, 0f, animationSpec = BackCancelSpec) { value, _ ->
                            miniOpeningProgress = value
                        }
                        miniOpeningDrag = false
                        morphFromMini = false
                        miniOriginSurface = null
                        overlayPreviewMode = false
                    }
                }
            },
            onPlayPause = {
                if (isPreview) previewPlayer.toggle() else player.toggle()
            },
            onClose = {
                if (isPreview) {
                    previewPlayer.hideMini()
                } else {
                    if (previewPlayer.miniHidden) previewPlayer.stop()
                    hiddenTrack = player.currentTrack?.id
                    resumeTrack = player.isPlaying
                    player.pause()
                    miniHidden = true
                }
            },
        )
    }
    val settingsContent: @Composable (NavTransition<Boolean>, NavTransition<SettingsPage>, SettingsPage) -> Unit =
        { layer, stack, root ->
            PushPopLayers(
                transition = stack,
                modifier = Modifier.fillMaxSize(),
                layerBackground = MaterialTheme.colorScheme.surfaceDim,
                contentKey = { it },
            ) { page ->
                val pageSearching = settingsSearching && stack === backSettingsStack && page == stack.current
                val backAction = if (page != SettingsPage.Main || root != SettingsPage.Main) {
                    MxTopBarAction(R.drawable.ic_arrow_back, searchBackLabel) {
                        backFromSettingsPage(page, layer, stack, root)
                    }
                } else {
                    updatesAction
                }
                val pageSearchQuery = if (pageSearching) settingsSearchQuery else ""
                Column(Modifier.fillMaxSize()) {
                    MxTopBar(
                        title = stringResource(
                            when (page) {
                                SettingsPage.History -> R.string.history_title
                                SettingsPage.Backup -> R.string.backup_title
                                else -> page.labelRes
                            },
                        ),
                        leftAction = backAction,
                        rightActions = emptyList(),
                        searchActive = pageSearching,
                        searchQuery = pageSearchQuery,
                        onSearchQueryChange = { settingsSearchQuery = it },
                        onSearchClose = closeSettingsSearch,
                        morphingSearchAction = if (page == SettingsPage.Language) {
                            settingsSearchAction.copy(label = stringResource(R.string.language_search_hint))
                        } else {
                            settingsSearchAction
                        },
                    )
                    Box(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .clip(
                                    RoundedCornerShape(
                                        topStart = SheetCorner,
                                        topEnd = SheetCorner,
                                    ),
                                )
                                .themedBackground(
                                    MaterialTheme.colorScheme.surfaceContainer,
                                    GradientArea.Surfaces,
                                )
                                .imePadding(),
                    ) {
                        SettingsScreen(
                            library = library,
                            backup = backup,
                            page = page,
                            onUpdates = updates::open,
                            updateVersion = updateOffer?.apk?.version,
                            onNavigate = navigate@{ target ->
                                if (page != stack.current) return@navigate
                                if (pageSearching) {
                                    closeSettingsSearch()
                                    if (target == page) return@navigate
                                    if (target == SettingsPage.CustomTheme) editingCustomThemeId = null
                                }
                                stack.navigateTo(
                                    target = target,
                                    enterFromRight = true,
                                    incomingOnTop = true,
                                    spec = cardSpec,
                                )
                            },
                            themeSettings = themeSettings,
                            onThemeSettingsChange = onThemeSettingsChange,
                            playerSettings = playerSettings,
                            onPlayerSettingsChange = onPlayerSettingsChange,
                            currentTrack = player.currentTrack,
                            activeTrackSettings = activeTrackSettings,
                            miniGestures = miniGestures,
                            onMiniGesturesChange = {
                                miniGestures = it
                                it.save(miniPrefs)
                            },
                            onActiveTrackSettingsChange = onActiveTrackSettingsChange,
                            navbarAppearance = navbarAppearance,
                            onNavbarAppearanceChange = onNavbarAppearanceChange,
                            navbarLayout = navbarLayout,
                            onNavbarLayoutChange = onNavbarLayoutChange,
                            navbarAvailableWidth = navbarAvailableWidth,
                            searchQuery = pageSearchQuery,
                            onLanguageSelected = if (pageSearching) closeSettingsSearch else null,
                            editingCustomThemeId = editingCustomThemeId,
                            onEditCustomTheme = { themeId ->
                                editingCustomThemeId = themeId
                                stack.navigateTo(
                                    target = SettingsPage.CustomTheme,
                                    enterFromRight = true,
                                    incomingOnTop = true,
                                    spec = cardSpec,
                                )
                            },
                            onCloseCustomThemeEditor = {
                                stack.navigateTo(
                                    target = SettingsPage.Colors,
                                    enterFromRight = false,
                                    incomingOnTop = false,
                                    spec = cardSpec,
                                    cardExit = true,
                                )
                            },
                        )
                    }
                }
            }
        }
    CompositionLocalProvider(
        LocalOverlayHost provides overlayHost,
        LocalMiniPlayerBottomSpace provides
            (navbarExtraSpace + if (miniVisible && effectiveMiniPosition == MiniPlayerPosition.Above) {
                ExpandedMiniPlayerBottomSpace
            } else 0.dp),
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .themedBackground(MaterialTheme.colorScheme.surfaceDim, GradientArea.Background)
                    .onGloballyPositioned { rootSize = it.size },
        ) {
            Box(Modifier.fillMaxSize().interfaceSource(backdropHazeState)) {
                Box(Modifier.fillMaxSize().interfaceSource(navHazeState)) {
                    PushPopLayers(
                        settingsLayer,
                        Modifier.fillMaxSize(),
                        layerBackground = MaterialTheme.colorScheme.surfaceDim,
                        contentKey = { it },
                    ) { showSettings ->
                        if (showSettings) {
                            settingsContent(settingsLayer, settingsStack, SettingsPage.Main)
                        } else {
                            Column(Modifier.fillMaxSize()) {
                                if (!pageTransitionActive) {
                                    MxTopBar(
                                        title = baseTitle,
                                        subtitle = baseSubtitle,
                                        leftAction = baseLeftAction,
                                        rightActions = baseRightActions,
                                        onRightActionBounds = { bounds ->
                                            if (selectedTab == MainTab.Search) searchMenuAnchor = bounds
                                            if (selectedTab == MainTab.Playlists) {
                                                playlistsActionBounds = bounds
                                            }
                                        },
                                        searchActive = selectedTab == MainTab.Playlists && playlistsSearching,
                                        searchQuery = playlistsSearchQuery,
                                        searchHint = stringResource(R.string.search_hint),
                                        onSearchQueryChange = { playlistsSearchQuery = it },
                                        onSearchClose = {
                                            playlistsSearching = false
                                            playlistsSearchQuery = ""
                                        },
                                    )
                                }
                                val sheet = if (pageTransitionActive) Modifier else Modifier
                                    .clip(RoundedCornerShape(topStart = SheetCorner, topEnd = SheetCorner))
                                    .themedBackground(MaterialTheme.colorScheme.surfaceContainer, GradientArea.Surfaces)
                                Box(
                                    modifier = Modifier.fillMaxWidth().weight(1f).then(sheet).imePadding(),
                                ) {
                                    AnimatedContent(
                                        targetState = selectedTab,
                                        transitionSpec = {
                                            val direction =
                                                if (targetState.ordinal > initialState.ordinal) 1 else -1
                                            slideInHorizontally(
                                                animationSpec =
                                                    motionSpring(
                                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                                        stiffness = Spring.StiffnessMediumLow,
                                                        overshoot = true,
                                                    ),
                                            ) { width -> direction * width } +
                                                fadeIn(motionTween(220, easing = FastOutSlowInEasing)) togetherWith
                                                slideOutHorizontally(
                                                    animationSpec =
                                                        motionSpring(
                                                            dampingRatio = Spring.DampingRatioNoBouncy,
                                                            stiffness = Spring.StiffnessMediumLow,
                                                            overshoot = true,
                                                        ),
                                                ) { width -> -direction * width } +
                                                    fadeOut(motionTween(160, easing = FastOutSlowInEasing))
                                        },
                                        label = "main-tabs",
                                    ) { tab ->
                                        Box(Modifier.fillMaxSize().movingBlur(horizontal = true)) {
                                            when (tab) {
                                                MainTab.Home ->
                                                    HomeScreen(
                                                        player = player,
                                                        progressAppearance = playerSettings.progress,
                                                        activePlaylist = activePlaylist,
                                                        revision = playlistRevision,
                                                        onPlaylistSelected = selectPlaylist,
                                                        statistics = statistics,
                                                        onOpenPlayer = {
                                                            morphCardBounds = cardBounds
                                                            morphArtBounds = cardArtBounds
                                                            morphInfoBounds = cardInfoBounds
                                                            morphSeekBounds = cardSeekBounds
                                                            morphControlsBounds = cardControlsBounds
                                                            morphFromMini = false
                                                            playerExpanded = true
                                                        },
                                                        onCardBounds = { cardBounds = it },
                                                        onArtBounds = { cardArtBounds = it },
                                                        onInfoBounds = { cardInfoBounds = it },
                                                        onSeekBounds = { cardSeekBounds = it },
                                                        onControlsBounds = { cardControlsBounds = it },
                                                    )
                                                MainTab.Playlists ->
                                                    PlaylistsScreen(
                                                        library = library,
                                                        player = player,
                                                        favoriteIds = favoriteIds,
                                                        revision = playlistRevision,
                                                        onTitleChange = { playlistsTitle = it },
                                                        activePlaylist = activePlaylist,
                                                        onPlaylistSelected = selectPlaylist,
                                                        selection = selection,
                                                        onSelectionChange = { selection = it },
                                                        onTopBarActions = { left, right ->
                                                            playlistsLeftAction = left
                                                            playlistsRightActions = right
                                                        },
                                                        hazeState = navHazeState,
                                                        receivedEntries = receivedEntries,
                                                        receivedOpenRequest = receivedOpenRequest,
                                                        onReceivedOpenConsumed = { receivedOpenRequest = null },
                                                        onReceivedRemove = receivedPlaylists::remove,
                                                        externalPickFor = externalPickPlaylist,
                                                        onExternalPickConsumed = { externalPickPlaylist = null },
                                                        searchActive = playlistsSearching,
                                                        searchQuery = playlistsSearchQuery,
                                                        onSearchActiveChange = { playlistsSearching = it },
                                                        onSearchQueryChange = { playlistsSearchQuery = it },
                                                        onOpenPlayer = { card, art ->
                                                            morphCardBounds = card
                                                            morphArtBounds = art
                                                            morphInfoBounds = null
                                                            morphSeekBounds = null
                                                            morphControlsBounds = null
                                                            morphFromMini = false
                                                            overlayPreviewMode = false
                                                            playerExpanded = true
                                                        },
                                                        topBarActionBounds = playlistsActionBounds,
                                                        browsingTransition = playlistsTransition,
                                                        shareTransition = playlistShareTransition,
                                                        transitionActive = playlistTransitionActive,
                                                        active =
                                                            selectedTab == MainTab.Playlists &&
                                                                !settingsLayer.current &&
                                                                !overlayVisible,
                                                        rootTitle = stringResource(R.string.nav_playlists),
                                                        updatesAction = updatesAction,
                                                    )
                                                MainTab.Search ->
                                                    SearchScreen(
                                                        controller = searchController,
                                                        previewPlayer = previewPlayer,
                                                        active =
                                                            selectedTab == MainTab.Search &&
                                                                !playerExpanded &&
                                                                !previewExpanded &&
                                                                !settingsLayer.current,
                                                        previewExpanded = previewExpanded && selectedTab == MainTab.Search,
                                                        transition = searchTransition,
                                                        topBar = searchSpecOf,
                                                        onExpandPreview = { _, card, art, origin ->
                                                            previewCardBounds = card
                                                            previewArtBounds = art
                                                            previewOrigin = origin
                                                            morphFromMini = false
                                                            overlayPreviewMode = true
                                                            previewExpanded = true
                                                        },
                                                        onDownloadReady = { previewDownloadAction.value = it },
                                                    )
                                                MainTab.Settings -> Box(Modifier.fillMaxSize())
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                MxBottomNav(
                    selected = if (settingsLayer.current) MainTab.Settings else selectedTab,
                    onSelect = { tab ->
                        if (settingsLayer.current) {
                            closeSettingsSearch()
                            settingsLayer.snap(false)
                            settingsStack.snap(SettingsPage.Main)
                        }
                        selectedTab = tab
                    },
                    hazeState = navHazeState,
                    modifier = Modifier.align(Alignment.BottomCenter),
                    miniPlayer = miniPlayer,
                    miniVisible = miniVisible,
                    miniPosition = effectiveMiniPosition,
                    miniStyle = activeTrackSettings.style,
                    appearance = navbarAppearance,
                    navbarLayout = navbarLayout,
                )
            }
            SearchContextMenu(
                open =
                    searchMenuOpen &&
                        selectedTab == MainTab.Search &&
                        !playerExpanded &&
                        !previewExpanded &&
                        !settingsLayer.current &&
                        searchController.currentPage == null,
                anchor = searchMenuAnchor,
                controller = searchController,
                store = store,
                hazeState = navHazeState,
                onDismiss = { searchMenuOpen = false },
            )
            if (statistics.visible) {
                PlayerTouchBlocker(allowChildDrags = true) {
                    StatisticsOverlay(statistics, backdropHazeState, backEnabled = !overlayVisible)
                }
            }
            if (overlayVisible || morphVisible || miniOpeningDrag) {
                val previewOverlay = overlayPreviewMode
                val previewKey = previewPlayer.track?.key
                PlayerTouchBlocker(allowChildDrags = true) {
                    val progress = morph.value
                    val closing = !overlayVisible && !miniOpeningDrag
                    val returningToMini = collapseFromHeader || (closing && morphFromMini)
                    val miniSurface = if (returningToMini) {
                        if (miniBounds == null) null else MiniMorphSurface(miniSurfaceShape, miniSurfaceColor)
                    } else if (morphFromMini) {
                        miniOriginSurface
                    } else {
                        null
                    }
                    val sourceCard = if (previewOverlay) previewCardBounds else morphCardBounds
                    val sourceArt = if (previewOverlay) previewArtBounds else morphArtBounds
                    val canSwipeHeader = overlayVisible && progress >= 0.999f && preview.floatValue == 0f &&
                        (if (previewOverlay) previewActive else hasMainTrack) && !playerSettingsLayer.current
                    val playerProgress = if (miniOpeningDrag) {
                        miniOpeningProgress
                    } else if (miniBounds != null) {
                        minOf(progress, 1f - headerCollapse)
                    } else {
                        progress
                    }
                    PlayerMorphOverlay(
                        progress = playerProgress,
                        closing = closing,
                        preview = preview,
                        previewOffsetX = previewOffsetX,
                        previewOffsetY = previewOffsetY,
                        backdropHazeState = backdropHazeState,
                        cardBounds = if (returningToMini) miniBounds ?: sourceCard else sourceCard,
                        cardArtBounds = if (returningToMini) miniArtBounds ?: sourceArt else sourceArt,
                        cardInfoBounds = if (previewOverlay || collapseFromHeader) null else morphInfoBounds,
                        cardSeekBounds = if (previewOverlay || collapseFromHeader) null else morphSeekBounds,
                        cardControlsBounds = if (previewOverlay || collapseFromHeader) null else morphControlsBounds,
                        fromMini = morphFromMini || collapseFromHeader,
                        miniSurface = miniSurface,
                        collapseFromHeader = collapseFromHeader,
                        onHeaderDrag = if (canSwipeHeader) {
                            { delta ->
                                headerSettle?.cancel()
                                val travel = (miniBounds?.top ?: rootSize.height.toFloat()).coerceAtLeast(1f)
                                headerCollapse = (headerCollapse + delta / travel).coerceIn(0f, 0.94f)
                            }
                        } else {
                            null
                        },
                        onHeaderDragEnd = { commit ->
                            if (commit && headerCollapse > 0f) {
                                headerClosing = true
                                if (previewOverlay) {
                                    previewExpanded = false
                                } else {
                                    miniHidden = false
                                    showIdleMini = !player.hasLoadedMedia
                                    playerExpanded = false
                                }
                            } else {
                                headerSettle?.cancel()
                                headerSettle = scope.launch {
                                    animate(headerCollapse, 0f, animationSpec = BackCancelSpec) { value, _ ->
                                        headerCollapse = value
                                    }
                                }
                            }
                        },
                        previewOrigin = if (previewOverlay) previewOrigin else null,
                        rootSize = rootSize,
                        themeSettings = themeSettings,
                        playerSettings = playerSettings,
                        player = player,
                        store = store,
                        favoriteIds = favoriteIds,
                        onToggleFavorite = toggleFavorite,
                        playlistName = playerPlaylistTitle,
                        canAddToPlaylist = editablePlaylist != null,
                        onAddTracks = {
                            val target = editablePlaylist
                            if (target != null) {
                                externalPickPlaylist = target
                                playerExpanded = false
                                selectedTab = MainTab.Playlists
                            }
                        },
                        onQueueOrderChange = { ids ->
                            if (player.sharedPlaylistTitle == null) {
                                store.reorderTracks(activePlaylist, ids)
                                if (continuation != null) player.selectPlaylist(activePlaylist)
                                playlistRevision++
                            }
                        },
                        onPlaylistsChanged = { playlistRevision++ },
                        onExportTrack = exportTrack,
                        onDeleteTrack = deleteTrack,
                        onOpenPlayerSettings = {
                            closeSettingsSearch()
                            playerSettingsStack.snap(SettingsPage.Player)
                            playerSettingsLayer.navigateTo(
                                target = true,
                                enterFromRight = true,
                                incomingOnTop = true,
                                spec = cardSpec,
                            )
                        },
                        onClose = { if (previewOverlay) previewExpanded = false else playerExpanded = false },
                        previewPlayer = if (previewOverlay) previewPlayer else null,
                        previewDownloadState =
                            if (previewOverlay) previewKey?.let { downloadStates[it] } else null,
                        previewDownloaded =
                            previewOverlay && previewKey != null && previewKey in downloadedTracks,
                        onPreviewDownload = {
                            previewPlayer.track?.let { track -> previewDownloadAction.value?.invoke(track) }
                        },
                        sharedDownloadState = sharedDownloadState,
                        sharedDownloaded = sharedDownloadKey != null && sharedDownloadKey in downloadedTracks,
                        onSharedDownload = startSharedDownload,
                        onCancelSharedDownload = downloadManager::cancelShared,
                    )
                }
            }
            FloatingMiniHint(
                miniFeedback, miniGestures, miniBounds, navHazeState,
                if (previewActive) previewPlayer.isPlaying else player.isPlaying,
                miniFavorite, effectiveMiniPosition == MiniPlayerPosition.Above,
            )
            if ((hiddenTrack != null || previewPlayer.miniHidden) && !overlayVisible && !miniOpeningDrag) {
                Snackbar(
                    modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding()
                        .padding(horizontal = 16.dp)
                        .padding(bottom = (navbarLayout.options.heightDp + navbarLayout.options.bottomDp + 12).dp +
                            if (miniVisible && effectiveMiniPosition == MiniPlayerPosition.Above) ExpandedMiniPlayerBottomSpace else 0.dp),
                    shape = RoundedCornerShape(24.dp),
                    action = {
                        TextButton(onClick = {
                            if (previewPlayer.miniHidden) {
                                previewPlayer.restoreMini()
                            } else if (hiddenTrack != null && hiddenTrack == player.currentTrack?.id) {
                                miniHidden = false
                                hiddenTrack = null
                                if (resumeTrack && !player.isPlaying) player.toggle()
                            }
                        }) {
                            Text(stringResource(R.string.queue_undo), color = MaterialTheme.colorScheme.inversePrimary)
                        }
                    },
                ) { Text(stringResource(R.string.mini_hidden)) }
            }
            if (settingsOnPlayer) {
                PlayerTouchBlocker {
                    PushPopLayers(
                        transition = playerSettingsLayer,
                        modifier = Modifier.fillMaxSize(),
                        contentKey = { it },
                    ) { showSettings ->
                        if (showSettings) {
                            settingsContent(playerSettingsLayer, playerSettingsStack, SettingsPage.Player)
                        }
                    }
                }
            }
            Box(Modifier.fillMaxSize().zIndex(10f)) {
                overlayHost.content?.invoke()
            }
            if (updates.sheetOpen) {
                Box(Modifier.fillMaxSize().zIndex(11f)) {
                    AppUpdateSheet(updates, backdropHazeState)
                }
            }
        }
    }
}
