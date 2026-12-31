@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package mxtune.app.ui.search

import mxtune.app.ui.movingBlur
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.distinctUntilChanged
import mxtune.app.R
import mxtune.app.search.DownloadState
import mxtune.app.search.RemoteTrack
import mxtune.app.search.SearchController
import mxtune.app.search.SearchPage
import mxtune.app.ui.ClusterPosition
import mxtune.app.ui.MxPullRefreshBox

@Composable
internal fun ArtistPageContent(
    page: SearchPage.Artist,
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
    val state = controller.artistStates[page.key]
    when {
        state == null || state.loading ->
            Box(Modifier.fillMaxSize()) { SearchLoadingIndicator() }
        state.error -> SearchErrorState(onRetry = { controller.retryCurrentPage() })
        state.albums.isEmpty() && state.tracks.isEmpty() ->
            SearchStateBadge(
                iconRes = R.drawable.ic_nav_search,
                text = stringResource(R.string.search_no_results),
            )
        else ->
            MxPullRefreshBox(
                isRefreshing = state.refreshing,
                onRefresh = { controller.refreshCurrentPage() },
                modifier = Modifier.fillMaxSize(),
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize().movingBlur(),
                    contentPadding = PaddingValues(bottom = SearchListBottomPadding),
                    verticalArrangement = Arrangement.spacedBy(SearchRowSeam),
                ) {
                    if (state.albums.isNotEmpty()) {
                        item(key = "artist-albums-header") {
                            Text(
                                text = stringResource(R.string.search_section_albums),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier =
                                    Modifier.padding(
                                        start = SearchSidePadding,
                                        end = SearchSidePadding,
                                        top = SearchTopPadding,
                                        bottom = 10.dp,
                                    ),
                            )
                        }
                        item(key = "artist-albums-row") {
                            LazyRow(
                                modifier = Modifier.fillMaxWidth(),
                                contentPadding = PaddingValues(horizontal = SearchSidePadding),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(state.albums, key = { it.key }) { album ->
                                    SearchAlbumCard(
                                        album = album,
                                        onClick = { controller.openAlbum(album) },
                                    )
                                }
                            }
                        }
                    }
                    if (state.tracks.isNotEmpty()) {
                        item(key = "artist-tracks-header") {
                            Text(
                                text = stringResource(R.string.search_section_tracks),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier =
                                    Modifier.padding(
                                        start = SearchSidePadding,
                                        end = SearchSidePadding,
                                        top = if (state.albums.isEmpty()) SearchTopPadding else 8.dp,
                                        bottom = 10.dp,
                                    ),
                            )
                        }
                        itemsIndexed(state.tracks, key = { _, track -> track.key }) { index, track ->
                            val position = clusterPosition(index, state.tracks.size)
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
                                modifier = Modifier.padding(horizontal = SearchSidePadding),
                            )
                        }
                        if (state.tracksHasMore) {
                            item(key = "artist-show-more") {
                                Box(
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = SearchSidePadding, vertical = 8.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    SearchPillButton(
                                        label = stringResource(R.string.search_show_more),
                                        loading = state.loadingMore,
                                        onClick = { controller.loadMoreCurrentPage() },
                                    )
                                }
                            }
                        }
                    }
                }
            }
    }
}

@Composable
internal fun AlbumPageContent(
    page: SearchPage.Album,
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
    val state = controller.albumStates[page.key]
    when {
        state == null || state.loading ->
            Box(Modifier.fillMaxSize()) { SearchLoadingIndicator() }
        state.error -> SearchErrorState(onRetry = { controller.retryCurrentPage() })
        state.tracks.isEmpty() && !state.hasMore ->
            SearchStateBadge(
                iconRes = R.drawable.ic_nav_search,
                text = stringResource(R.string.search_no_results),
            )
        else ->
            MxPullRefreshBox(
                isRefreshing = state.refreshing,
                onRefresh = { controller.refreshCurrentPage() },
                modifier = Modifier.fillMaxSize(),
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize().movingBlur(),
                    contentPadding =
                        PaddingValues(
                            start = SearchSidePadding,
                            end = SearchSidePadding,
                            top = SearchTopPadding,
                            bottom = SearchListBottomPadding,
                        ),
                    verticalArrangement = Arrangement.spacedBy(SearchRowSeam),
                ) {
                    itemsIndexed(state.tracks, key = { _, track -> track.key }) { index, track ->
                        val position = clusterPosition(index, state.tracks.size)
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
                        )
                    }
                    if (state.hasMore) {
                        item(key = "album-show-more") {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                SearchPillButton(
                                    label = stringResource(R.string.search_show_more),
                                    loading = state.loadingMore,
                                    onClick = { controller.loadMoreCurrentPage() },
                                )
                            }
                        }
                    }
                }
            }
    }
}

@Composable
internal fun RecommendationsPageContent(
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
    val visible = controller.visibleRecommendations
    LaunchedEffect(listState) {
        snapshotFlow {
                val last = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
                val total = controller.visibleRecommendations.size
                total > 0 && last >= total - 4
            }
            .distinctUntilChanged()
            .collect { nearEnd ->
                if (nearEnd) controller.loadMoreRecommendations()
            }
    }
    when {
        controller.recommendationsLoading && controller.recommendations.isEmpty() ->
            Box(Modifier.fillMaxSize()) { SearchLoadingIndicator() }
        visible.isEmpty() ->
            SearchStateBadge(
                iconRes = R.drawable.ic_nav_search,
                text = stringResource(R.string.search_no_results),
            )
        else ->
            MxPullRefreshBox(
                isRefreshing = controller.recommendationsLoading && controller.recommendations.isNotEmpty(),
                onRefresh = { controller.ensureRecommendations(refresh = true) },
                modifier = Modifier.fillMaxSize(),
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize().movingBlur(),
                    contentPadding =
                        PaddingValues(
                            start = SearchSidePadding,
                            end = SearchSidePadding,
                            top = SearchTopPadding,
                            bottom = SearchListBottomPadding,
                        ),
                    verticalArrangement = Arrangement.spacedBy(SearchRowSeam),
                ) {
                    itemsIndexed(visible, key = { _, track -> track.key }) { index, track ->
                        val position = clusterPosition(index, visible.size)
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
                        )
                    }
                    if (controller.loadingMoreRecommendations) {
                        item(key = "recommendations-loading") {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                LoadingIndicator(
                                    modifier = Modifier.size(24.dp),
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }
            }
    }
}

private fun clusterPosition(index: Int, total: Int): ClusterPosition =
    when {
        total <= 1 -> ClusterPosition.Single
        index == 0 -> ClusterPosition.Top
        index == total - 1 -> ClusterPosition.Bottom
        else -> ClusterPosition.Middle
    }
