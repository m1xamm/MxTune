package mxtune.app.ui.search

import mxtune.app.ui.movingBlur
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import mxtune.app.theme.motionTween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import mxtune.app.R
import mxtune.app.player.PreviewPlayer
import mxtune.app.search.DownloadState
import mxtune.app.search.RemoteTrack
import mxtune.app.search.SearchCategory
import mxtune.app.search.SearchController
import mxtune.app.search.SearchPage
import mxtune.app.ui.ClusterPosition
import mxtune.app.ui.MxPullRefreshBox
import mxtune.app.ui.NavTransition
import mxtune.app.ui.PressHaptics
import mxtune.app.ui.PushPopLayers
import mxtune.app.ui.TransitionPage
import mxtune.app.ui.pageMotion
import mxtune.app.ui.topbar.TopBarContent
import mxtune.app.ui.rememberClickHaptics

private val SearchFieldHeight = 40.dp
private val SearchSwoopEasing = androidx.compose.animation.core.CubicBezierEasing(0.85f, 0f, 0.15f, 1f)

private enum class ContentKind { Loading, Idle, Empty, Error, List }

private data class SearchDisplay(
    val category: SearchCategory,
    val kind: ContentKind,
)

@Composable
fun SearchScreen(
    controller: SearchController,
    previewPlayer: PreviewPlayer,
    active: Boolean,
    previewExpanded: Boolean,
    transition: NavTransition<SearchPage?>,
    topBar: (SearchPage?) -> TopBarContent,
    onExpandPreview: (RemoteTrack, Rect?, Rect?, PreviewOrigin) -> Unit,
    onDownloadReady: ((RemoteTrack) -> Unit) -> Unit = {},
) {
    val context = LocalContext.current
    val cardSpec = pageMotion
    val downloads = controller.downloads
    val downloaded by downloads.downloaded.collectAsState()
    val states by downloads.states.collectAsState()
    val clickHaptic = rememberClickHaptics()
    val tracksListState = rememberLazyListState()
    val artistsListState = rememberLazyListState()
    val albumsListState = rememberLazyListState()
    val pageListStates = remember { mutableMapOf<String, LazyListState>() }
    val pageKey = controller.currentPage?.key
    val pageListState =
        remember(pageKey) {
            pageKey?.let { pageListStates.getOrPut(it) { LazyListState() } } ?: LazyListState()
        }
    val downloadFailedText = stringResource(R.string.search_download_failed)
    val permissionDeniedText = stringResource(R.string.search_storage_permission)
    val stopPreview: () -> Unit = { previewPlayer.stop() }

    LaunchedEffect(active) {
        if (active) {
            controller.onEnterSearch()
        } else if (!previewExpanded) {
            previewPlayer.stop()
        }
    }

    LaunchedEffect(active, controller.query.isBlank(), controller.currentPage) {
        if (active && controller.query.isBlank() && controller.currentPage == null) {
            controller.ensureRecommendations()
        }
    }

    LaunchedEffect(controller.query) {
        if (!previewExpanded && previewPlayer.key != null) previewPlayer.stop()
    }

    LaunchedEffect(controller.currentPage) {
        if (!previewExpanded) previewPlayer.stop()
    }

    LaunchedEffect(controller.category) {
        if (!previewExpanded) previewPlayer.stop()
    }

    LaunchedEffect(controller.currentPage) {
        val page = controller.currentPage
        if (page != transition.current) {
            val push = controller.navDirection >= 0
            transition.navigateTo(
                target = page,
                enterFromRight = push,
                incomingOnTop = push,
                spec = cardSpec,
                cardExit = !push,
            )
        }
    }

    PredictiveBackHandler(enabled = active && controller.currentPage != null) { events ->
        val page = controller.currentPage ?: return@PredictiveBackHandler
        val parent = controller.pageStack.dropLast(1).lastOrNull()
        val token = transition.beginBack(page, parent, incomingOnTop = false)
        var committed = false
        try {
            events.collect { transition.seekBack(it) }
            committed = true
        } catch (_: CancellationException) {
            committed = false
        }
        if (!transition.isToken(token)) return@PredictiveBackHandler
        transition.finishBack(token, committed, cardSpec) {
            stopPreview()
            controller.closePage()
        }
    }
    BackHandler(
        enabled =
            active &&
                controller.currentPage != null &&
                Build.VERSION.SDK_INT < 34,
    ) {
        stopPreview()
        controller.closePage()
    }

    val displayedTracks =
        when (val page = controller.currentPage) {
            is SearchPage.Artist -> controller.artistStates[page.key]?.tracks.orEmpty()
            is SearchPage.Album -> controller.albumStates[page.key]?.tracks.orEmpty()
            SearchPage.Recommendations -> controller.visibleRecommendations
            null ->
                when {
                    controller.query.isBlank() -> controller.visibleRecommendations
                    controller.category == SearchCategory.Tracks -> controller.visibleResults
                    else -> emptyList()
                }
        }
    LaunchedEffect(displayedTracks, previewExpanded) {
        if (previewExpanded) return@LaunchedEffect
        val key = previewPlayer.key ?: return@LaunchedEffect
        if (displayedTracks.none { it.key == key }) previewPlayer.stop()
    }

    val activeListState =
        when {
            controller.currentPage != null -> pageListState
            controller.category == SearchCategory.Tracks -> tracksListState
            controller.category == SearchCategory.Artists -> artistsListState
            else -> albumsListState
        }
    val usesListViewportCheck =
        controller.currentPage != null ||
            (controller.query.isNotBlank() && controller.category == SearchCategory.Tracks)
    LaunchedEffect(activeListState, previewPlayer.key, usesListViewportCheck, previewExpanded) {
        if (previewExpanded) return@LaunchedEffect
        val key = previewPlayer.key ?: return@LaunchedEffect
        if (!usesListViewportCheck) return@LaunchedEffect
        snapshotFlow { activeListState.layoutInfo.visibleItemsInfo.any { info -> info.key == key } }
            .collect { visible ->
                if (!visible && previewPlayer.key == key) previewPlayer.stop()
            }
    }

    var failedSeen by remember { mutableStateOf(emptySet<String>()) }
    LaunchedEffect(states) {
        val failedNow = states.filterValues { it is DownloadState.Failed }.keys
        if ((failedNow - failedSeen).isNotEmpty()) {
            Toast.makeText(context, downloadFailedText, Toast.LENGTH_SHORT).show()
        }
        failedSeen = failedNow
    }

    var pendingPermissionTrack by remember { mutableStateOf<RemoteTrack?>(null) }
    val permissionLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            val pending = pendingPermissionTrack
            pendingPermissionTrack = null
            if (granted && pending != null) {
                downloads.download(pending, controller.targetPlaylist)
            } else if (!granted) {
                Toast.makeText(context, permissionDeniedText, Toast.LENGTH_SHORT).show()
            }
        }

    val startDownload: (RemoteTrack) -> Unit = { track ->
        clickHaptic()
        if (
            Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
                    PackageManager.PERMISSION_GRANTED
        ) {
            pendingPermissionTrack = track
            permissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            downloads.download(track, controller.targetPlaylist)
        }
    }

    SideEffect { onDownloadReady(startDownload) }

    val playTrack: (RemoteTrack) -> Unit = { track ->
        clickHaptic()
        if (previewPlayer.key == track.key) {
            previewPlayer.toggle()
        } else {
            previewPlayer.playTrack(track, downloads.downloaded.value[track.key])
        }
    }

    val openTrackPlayer: (RemoteTrack, Rect?, Rect?, PreviewOrigin) -> Unit = { track, cardBounds, artBounds, origin ->
        if (previewPlayer.key != track.key) {
            previewPlayer.playTrack(track, downloads.downloaded.value[track.key])
        } else if (!previewPlayer.isPlaying && !previewPlayer.isLoading) {
            previewPlayer.toggle()
        }
        onExpandPreview(track, cardBounds, artBounds, origin)
    }

    val previewKey = previewPlayer.key
    val previewPlaying = previewPlayer.isPlaying
    val previewLoading = previewPlayer.isLoading

    PushPopLayers(
        transition,
        Modifier.fillMaxSize(),
        layerBackground = if (transition.active) MaterialTheme.colorScheme.surfaceDim else MaterialTheme.colorScheme.surfaceContainer,
        contentKey = { it?.key.orEmpty() },
    ) { page ->
        TransitionPage(if (transition.active) topBar(page) else null) {
            if (page == null) {
                SearchRootContent(
                    controller = controller,
                    previewKey = previewKey,
                    previewPlaying = previewPlaying,
                    previewLoading = previewLoading,
                    states = states,
                    downloaded = downloaded,
                    tracksListState = tracksListState,
                    artistsListState = artistsListState,
                    albumsListState = albumsListState,
                    onPlay = playTrack,
                    onDownload = startDownload,
                    onOpenPreview = openTrackPlayer,
                    onStopPreview = stopPreview,
                )
            } else {
                val listState =
                    remember(page.key) {
                        pageListStates.getOrPut(page.key) { LazyListState() }
                    }
                SearchPageBody(
                    page = page,
                    controller = controller,
                    listState = listState,
                    previewKey = previewKey,
                    previewPlaying = previewPlaying,
                    previewLoading = previewLoading,
                    states = states,
                    downloaded = downloaded,
                    onPlay = playTrack,
                    onDownload = startDownload,
                    onOpenPreview = openTrackPlayer,
                )
            }
        }
    }
}

@Composable
private fun SearchRootContent(
    controller: SearchController,
    previewKey: String?,
    previewPlaying: Boolean,
    previewLoading: Boolean,
    states: Map<String, DownloadState>,
    downloaded: Map<String, Long>,
    tracksListState: LazyListState,
    artistsListState: LazyListState,
    albumsListState: LazyListState,
    onPlay: (RemoteTrack) -> Unit,
    onDownload: (RemoteTrack) -> Unit,
    onOpenPreview: (RemoteTrack, Rect?, Rect?, PreviewOrigin) -> Unit,
    onStopPreview: () -> Unit,
) {
    val hasQuery = controller.query.isNotBlank()
    Column(Modifier.fillMaxSize()) {
        SearchField(
            query = controller.query,
            onQueryChange = {
                onStopPreview()
                controller.updateQuery(it)
            },
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(
                        start = SearchSidePadding,
                        end = SearchSidePadding,
                        top = SearchTopPadding,
                    ),
        )
        AnimatedVisibility(
            visible = hasQuery,
            enter = expandVertically(motionTween(220, easing = SearchSwoopEasing)) + fadeIn(motionTween(180)),
            exit = shrinkVertically(motionTween(200, easing = SearchSwoopEasing)) + fadeOut(motionTween(140)),
        ) {
            Column {
                Spacer(Modifier.height(8.dp))
                SearchCategoryGroup(
                    selected = controller.category,
                    onSelect = { category ->
                        if (category != controller.category) {
                            onStopPreview()
                            controller.selectCategory(category)
                        }
                    },
                    modifier = Modifier.padding(horizontal = SearchSidePadding),
                )
                Spacer(Modifier.height(8.dp))
            }
        }
        if (!hasQuery) Spacer(Modifier.height(16.dp))
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (hasQuery) {
                SearchCategoryContent(
                    controller = controller,
                    previewKey = previewKey,
                    previewPlaying = previewPlaying,
                    previewLoading = previewLoading,
                    states = states,
                    downloaded = downloaded,
                    tracksListState = tracksListState,
                    artistsListState = artistsListState,
                    albumsListState = albumsListState,
                    onPlay = onPlay,
                    onDownload = onDownload,
                    onOpenPreview = onOpenPreview,
                )
            } else {
                EmptySearchContent(
                    controller = controller,
                    previewKey = previewKey,
                    previewPlaying = previewPlaying,
                    previewLoading = previewLoading,
                    states = states,
                    downloaded = downloaded,
                    onPlay = onPlay,
                    onDownload = onDownload,
                    onOpenPreview = onOpenPreview,
                    onStopPreview = onStopPreview,
                )
            }
        }
    }
}

@Composable
private fun EmptySearchContent(
    controller: SearchController,
    previewKey: String?,
    previewPlaying: Boolean,
    previewLoading: Boolean,
    states: Map<String, DownloadState>,
    downloaded: Map<String, Long>,
    onPlay: (RemoteTrack) -> Unit,
    onDownload: (RemoteTrack) -> Unit,
    onOpenPreview: (RemoteTrack, Rect?, Rect?, PreviewOrigin) -> Unit,
    onStopPreview: () -> Unit,
) {
    val recs = controller.visibleRecommendations
    when {
        recs.isNotEmpty() ->
            RecommendationSection(
                tracks = recs,
                previewKey = previewKey,
                previewPlaying = previewPlaying,
                previewLoading = previewLoading,
                states = states,
                downloaded = downloaded,
                onPlay = onPlay,
                onDownload = onDownload,
                onShowAll = { controller.openRecommendations() },
                onOpenTrack = onOpenPreview,
                onScrollStart = onStopPreview,
                modifier = Modifier.fillMaxSize(),
            )
        controller.recommendationsLoading ->
            RecommendationLoading(Modifier.fillMaxSize())
        else ->
            SearchStateBadge(
                iconRes = R.drawable.ic_nav_search,
                text = stringResource(R.string.search_empty_hint),
            )
    }
}

@Composable
private fun SearchCategoryContent(
    controller: SearchController,
    previewKey: String?,
    previewPlaying: Boolean,
    previewLoading: Boolean,
    states: Map<String, DownloadState>,
    downloaded: Map<String, Long>,
    tracksListState: LazyListState,
    artistsListState: LazyListState,
    albumsListState: LazyListState,
    onPlay: (RemoteTrack) -> Unit,
    onDownload: (RemoteTrack) -> Unit,
    onOpenPreview: (RemoteTrack, Rect?, Rect?, PreviewOrigin) -> Unit,
) {
    val category = controller.category
    val visibleTracks = controller.visibleResults
    val visibleArtists = controller.visibleArtists
    val visibleAlbums = controller.visibleAlbums
    val rawEmpty =
        when (category) {
            SearchCategory.Tracks -> controller.results.isEmpty()
            SearchCategory.Artists -> controller.artistResults.isEmpty()
            SearchCategory.Albums -> controller.albumResults.isEmpty()
        }
    val visibleEmpty =
        when (category) {
            SearchCategory.Tracks -> visibleTracks.isEmpty()
            SearchCategory.Artists -> visibleArtists.isEmpty()
            SearchCategory.Albums -> visibleAlbums.isEmpty()
        }
    val hasMore =
        when (category) {
            SearchCategory.Tracks -> controller.hasMoreTracks
            SearchCategory.Artists -> controller.hasMoreArtists
            SearchCategory.Albums -> controller.hasMoreAlbums
        }
    val kind =
        when {
            controller.searching -> ContentKind.Loading
            !controller.searched -> ContentKind.Idle
            visibleEmpty && !hasMore ->
                if (rawEmpty && controller.anySourceFailed) ContentKind.Error else ContentKind.Empty
            else -> ContentKind.List
        }
    AnimatedContent(
        targetState = SearchDisplay(category, kind),
        transitionSpec = {
            fadeIn(motionTween(200)) togetherWith fadeOut(motionTween(120))
        },
        contentKey = { it },
        label = "search-category-content",
        modifier = Modifier.fillMaxSize(),
    ) { display ->
        when (display.kind) {
            ContentKind.Loading ->
                Box(Modifier.fillMaxSize()) { SearchLoadingIndicator() }
            ContentKind.Idle -> Box(Modifier.fillMaxSize())
            ContentKind.Empty ->
                SearchStateBadge(
                    iconRes = R.drawable.ic_nav_search,
                    text = stringResource(R.string.search_no_results),
                )
            ContentKind.Error -> SearchErrorState(onRetry = { controller.retry() })
            ContentKind.List ->
                MxPullRefreshBox(
                    isRefreshing = controller.refreshing,
                    onRefresh = { controller.refresh() },
                    modifier = Modifier.fillMaxSize(),
                ) {
                    when (display.category) {
                        SearchCategory.Tracks ->
                            TracksListContent(
                                controller = controller,
                                list = controller.visibleResults,
                                hasMore = controller.hasMoreTracks,
                                listState = tracksListState,
                                previewKey = previewKey,
                                previewPlaying = previewPlaying,
                                previewLoading = previewLoading,
                                states = states,
                                downloaded = downloaded,
                                onPlay = onPlay,
                                onDownload = onDownload,
                                onOpenPreview = onOpenPreview,
                            )
                        SearchCategory.Artists ->
                            ArtistsListContent(
                                controller = controller,
                                list = controller.visibleArtists,
                                hasMore = controller.hasMoreArtists,
                                listState = artistsListState,
                            )
                        SearchCategory.Albums ->
                            AlbumsListContent(
                                controller = controller,
                                list = controller.visibleAlbums,
                                hasMore = controller.hasMoreAlbums,
                                listState = albumsListState,
                            )
                    }
                }
        }
    }
}

@Composable
private fun TracksListContent(
    controller: SearchController,
    list: List<RemoteTrack>,
    hasMore: Boolean,
    listState: LazyListState,
    previewKey: String?,
    previewPlaying: Boolean,
    previewLoading: Boolean,
    states: Map<String, DownloadState>,
    downloaded: Map<String, Long>,
    onPlay: (RemoteTrack) -> Unit,
    onDownload: (RemoteTrack) -> Unit,
    onOpenPreview: (RemoteTrack, Rect?, Rect?, PreviewOrigin) -> Unit,
) {
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().movingBlur(),
        contentPadding =
            PaddingValues(
                start = SearchSidePadding,
                end = SearchSidePadding,
                bottom = SearchListBottomPadding,
            ),
        verticalArrangement = Arrangement.spacedBy(SearchRowSeam),
    ) {
        if (controller.anySourceFailed) {
            item(key = "partial-error") { PartialErrorNotice() }
        }
        if (list.isEmpty()) {
            item(key = "no-results") { NoResultsNotice() }
        }
        itemsIndexed(list, key = { _, track -> track.key }) { index, track ->
            val position = clusterPosition(index, list.size)
            val current = previewKey == track.key
            SearchTrackRow(
                track = track,
                position = position,
                isPlaying = current && previewPlaying,
                isLoading = current && previewLoading,
                downloadState = states[track.key],
                isDownloaded = track.key in downloaded,
                onPlay = { onPlay(track) },
                onDownload = { onDownload(track) },
                onOpen = { card, art, origin -> onOpenPreview(track, card, art, origin) },
                modifier = searchItemAnimation(),
            )
        }
        if (hasMore) {
            item(key = "show-more") {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    SearchPillButton(
                        label = stringResource(R.string.search_show_more),
                        loading = controller.loadingMore,
                        onClick = { controller.loadMore() },
                    )
                }
            }
        }
    }
}

@Composable
private fun ArtistsListContent(
    controller: SearchController,
    list: List<mxtune.app.search.RemoteArtist>,
    hasMore: Boolean,
    listState: LazyListState,
) {
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding =
            PaddingValues(
                start = SearchSidePadding,
                end = SearchSidePadding,
                bottom = SearchListBottomPadding,
            ),
        verticalArrangement = Arrangement.spacedBy(SearchRowSeam),
    ) {
        if (controller.anySourceFailed) {
            item(key = "partial-error") { PartialErrorNotice() }
        }
        if (list.isEmpty()) {
            item(key = "no-results") { NoResultsNotice() }
        }
        itemsIndexed(list, key = { _, artist -> artist.key }) { index, artist ->
            SearchArtistRow(
                artist = artist,
                position = clusterPosition(index, list.size),
                onClick = { controller.openArtist(artist) },
                modifier = searchItemAnimation(),
            )
        }
        if (hasMore) {
            item(key = "show-more") {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    SearchPillButton(
                        label = stringResource(R.string.search_show_more),
                        loading = controller.loadingMore,
                        onClick = { controller.loadMore() },
                    )
                }
            }
        }
    }
}

@Composable
private fun AlbumsListContent(
    controller: SearchController,
    list: List<mxtune.app.search.RemoteAlbum>,
    hasMore: Boolean,
    listState: LazyListState,
) {
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding =
            PaddingValues(
                start = SearchSidePadding,
                end = SearchSidePadding,
                bottom = SearchListBottomPadding,
            ),
        verticalArrangement = Arrangement.spacedBy(SearchRowSeam),
    ) {
        if (controller.anySourceFailed) {
            item(key = "partial-error") { PartialErrorNotice() }
        }
        if (list.isEmpty()) {
            item(key = "no-results") { NoResultsNotice() }
        }
        itemsIndexed(list, key = { _, album -> album.key }) { index, album ->
            SearchAlbumRow(
                album = album,
                position = clusterPosition(index, list.size),
                onClick = { controller.openAlbum(album) },
                modifier = searchItemAnimation(),
            )
        }
        if (hasMore) {
            item(key = "show-more") {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    SearchPillButton(
                        label = stringResource(R.string.search_show_more),
                        loading = controller.loadingMore,
                        onClick = { controller.loadMore() },
                    )
                }
            }
        }
    }
}

@Composable
private fun PartialErrorNotice() {
    Text(
        text = stringResource(R.string.search_partial_error),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
    )
}

@Composable
private fun NoResultsNotice() {
    Text(
        text = stringResource(R.string.search_no_results),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
    )
}

@Composable
private fun SearchPageBody(
    page: SearchPage,
    controller: SearchController,
    listState: LazyListState,
    previewKey: String?,
    previewPlaying: Boolean,
    previewLoading: Boolean,
    states: Map<String, DownloadState>,
    downloaded: Map<String, Long>,
    onPlay: (RemoteTrack) -> Unit,
    onDownload: (RemoteTrack) -> Unit,
    onOpenPreview: (RemoteTrack, Rect?, Rect?, PreviewOrigin) -> Unit,
) {
    when (page) {
        is SearchPage.Artist ->
            ArtistPageContent(
                page = page,
                controller = controller,
                listState = listState,
                previewKey = previewKey,
                previewPlaying = previewPlaying,
                previewLoading = previewLoading,
                states = states,
                downloaded = downloaded,
                onPlay = onPlay,
                onDownload = onDownload,
                onOpenPreview = onOpenPreview,
            )
        is SearchPage.Album ->
            AlbumPageContent(
                page = page,
                controller = controller,
                listState = listState,
                previewKey = previewKey,
                previewPlaying = previewPlaying,
                previewLoading = previewLoading,
                states = states,
                downloaded = downloaded,
                onPlay = onPlay,
                onDownload = onDownload,
                onOpenPreview = onOpenPreview,
            )
        SearchPage.Recommendations ->
            RecommendationsPageContent(
                controller = controller,
                listState = listState,
                previewKey = previewKey,
                previewPlaying = previewPlaying,
                previewLoading = previewLoading,
                states = states,
                downloaded = downloaded,
                onPlay = onPlay,
                onDownload = onDownload,
                onOpenPreview = onOpenPreview,
            )
    }
}

@Composable
private fun SearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    BasicTextField(
        value = query,
        onValueChange = onQueryChange,
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = scheme.onSurface),
        cursorBrush = SolidColor(scheme.primary),
        modifier = modifier.height(SearchFieldHeight),
        decorationBox = { innerTextField ->
            Row(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(20.dp))
                        .background(scheme.surfaceContainerHigh)
                        .padding(start = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_nav_search),
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) {
                        Text(
                            text = stringResource(R.string.search_hint),
                            style = MaterialTheme.typography.bodyLarge,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    innerTextField()
                }
                if (query.isNotEmpty()) {
                    val interactionSource = remember { MutableInteractionSource() }
                    PressHaptics(interactionSource)
                    Box(
                        modifier =
                            Modifier
                                .size(SearchFieldHeight)
                                .clip(CircleShape)
                                .clickable(
                                    interactionSource = interactionSource,
                                    indication = null,
                                    onClick = { onQueryChange("") },
                                ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_close),
                            contentDescription = stringResource(R.string.search_clear),
                            tint = scheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        },
    )
}

private fun clusterPosition(index: Int, total: Int): ClusterPosition =
    when {
        total <= 1 -> ClusterPosition.Single
        index == 0 -> ClusterPosition.Top
        index == total - 1 -> ClusterPosition.Bottom
        else -> ClusterPosition.Middle
    }
