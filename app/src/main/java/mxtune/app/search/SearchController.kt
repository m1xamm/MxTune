package mxtune.app.search

import android.content.Context
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mxtune.app.data.PlaylistStore

private const val InitialTrackLimit = 45

class SearchController(
    context: Context,
    private val playlists: PlaylistStore,
    val downloads: DownloadManager,
) {
    private val appContext = context.applicationContext
    private val prefs = SearchPrefs(context)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var searchJob: Job? = null
    private var moreJob: Job? = null
    private var recJob: Job? = null
    private var sessions: List<SourceSession> = emptyList()
    private val seenTracks = HashSet<String>()
    private val seenArtists = HashSet<String>()
    private val seenAlbums = HashSet<String>()

    var query by mutableStateOf("")
        private set
    var category by mutableStateOf(SearchCategory.Tracks)
        private set
    var filters by mutableStateOf(SearchFilters())
        private set
    var results by mutableStateOf<List<RemoteTrack>>(emptyList())
        private set
    var artistResults by mutableStateOf<List<RemoteArtist>>(emptyList())
        private set
    var albumResults by mutableStateOf<List<RemoteAlbum>>(emptyList())
        private set
    var hiddenSnapshot by mutableStateOf(downloads.downloaded.value.keys)
        private set
    var hasMoreTracks by mutableStateOf(false)
        private set
    var hasMoreArtists by mutableStateOf(false)
        private set
    var hasMoreAlbums by mutableStateOf(false)
        private set
    var searching by mutableStateOf(false)
        private set
    var refreshing by mutableStateOf(false)
        private set
    var loadingMore by mutableStateOf(false)
        private set
    var anySourceFailed by mutableStateOf(false)
        private set
    var searched by mutableStateOf(false)
        private set
    var targetPlaylist by mutableStateOf(prefs.targetPlaylist()?.takeIf { playlists.exists(it) })
        private set

    var pageStack by mutableStateOf<List<SearchPage>>(emptyList())
        private set
    var navDirection by mutableIntStateOf(1)
        private set
    val artistStates = mutableStateMapOf<String, ArtistPageState>()
    val albumStates = mutableStateMapOf<String, AlbumPageState>()

    var recommendations by mutableStateOf<List<RemoteTrack>>(emptyList())
        private set
    var recommendationsLoading by mutableStateOf(false)
        private set
    var recommendationsLoaded by mutableStateOf(false)
        private set
    var hiddenRecommendationSnapshot by mutableStateOf(downloads.downloaded.value.keys)
        private set
    var loadingMoreRecommendations by mutableStateOf(false)
        private set
    var recommendationsHasMore by mutableStateOf(false)
        private set
    private var recommendationsDownloadedCount = -1
    private var recommendationsNextBatch = 0
    private var recMoreJob: Job? = null

    init {
        if (prefs.targetPlaylist() != targetPlaylist) prefs.saveTargetPlaylist(targetPlaylist)
    }

    val currentPage: SearchPage?
        get() = pageStack.lastOrNull()

    val hasMore: Boolean
        get() =
            when (category) {
                SearchCategory.Tracks -> hasMoreTracks
                SearchCategory.Artists -> hasMoreArtists
                SearchCategory.Albums -> hasMoreAlbums
            }

    val visibleResults by derivedStateOf { rankTracks(results, query, filters, hiddenSnapshot) }

    val visibleArtists by derivedStateOf { filterArtists(artistResults, filters) }

    val visibleAlbums by derivedStateOf { filterAlbums(albumResults, filters) }

    val visibleRecommendations by derivedStateOf { filterTracks(recommendations, filters, hiddenRecommendationSnapshot) }

    fun updateQuery(value: String) {
        if (value == query) return
        query = value
        searchJob?.cancel()
        moreJob?.cancel()
        loadingMore = false
        refreshing = false
        results = emptyList()
        artistResults = emptyList()
        albumResults = emptyList()
        hasMoreTracks = false
        hasMoreArtists = false
        hasMoreAlbums = false
        anySourceFailed = false
        searched = false
        seenTracks.clear()
        seenArtists.clear()
        seenAlbums.clear()
        sessions = emptyList()
        if (value.isBlank()) {
            searching = false
            return
        }
        searching = true
        searchJob =
            scope.launch {
                delay(400)
                performSearch(value)
            }
    }

    fun retry() {
        val value = query
        if (value.isBlank() || searching) return
        searchJob?.cancel()
        moreJob?.cancel()
        loadingMore = false
        refreshing = false
        results = emptyList()
        artistResults = emptyList()
        albumResults = emptyList()
        hasMoreTracks = false
        hasMoreArtists = false
        hasMoreAlbums = false
        anySourceFailed = false
        searched = false
        seenTracks.clear()
        seenArtists.clear()
        seenAlbums.clear()
        sessions = emptyList()
        searching = true
        searchJob = scope.launch { performSearch(value) }
    }

    fun refresh() {
        val value = query
        if (value.isBlank() || refreshing || searching) return
        searchJob?.cancel()
        moreJob?.cancel()
        loadingMore = false
        refreshing = true
        searchJob =
            scope.launch {
                try {
                    performSearch(value)
                } finally {
                    refreshing = false
                }
            }
    }

    private suspend fun performSearch(value: String) {
        hiddenSnapshot = downloads.downloaded.value.keys
        val newSessions = SearchSource.entries.map { SourceSession(it) }
        val trackChunks =
            coroutineScope {
                newSessions
                    .map { session ->
                        async(Dispatchers.IO) {
                            session.start(value)
                            session.nextTracks(InitialTrackLimit)
                        }
                    }
                    .awaitAll()
            }
        if (query != value) return
        sessions = newSessions
        seenTracks.clear()
        seenArtists.clear()
        seenAlbums.clear()
        val artistChunks = newSessions.map { it.drainArtists() }
        val albumChunks = newSessions.map { it.drainAlbums() }
        results =
            interleave(
                trackChunks.map { chunk -> chunk.items.filter { seenTracks.add(it.key) } },
            )
        artistResults =
            interleaveArtists(
                artistChunks.map { chunk -> chunk.items.filter { seenArtists.add(it.key) } },
            )
        albumResults =
            interleaveAlbums(
                albumChunks.map { chunk -> chunk.items.filter { seenAlbums.add(it.key) } },
            )
        anySourceFailed =
            trackChunks.any { it.error } ||
                artistChunks.any { it.error } ||
                albumChunks.any { it.error }
        hasMoreTracks = trackChunks.any { it.hasMore }
        hasMoreArtists = artistChunks.any { it.hasMore }
        hasMoreAlbums = albumChunks.any { it.hasMore }
        searching = false
        searched = true
    }

    fun selectCategory(value: SearchCategory) {
        category = value
    }

    fun loadMore() {
        if (loadingMore || searching || refreshing || !hasMore) return
        loadingMore = true
        val value = query
        val activeCategory = category
        val current = sessions
        moreJob =
            scope.launch {
                when (activeCategory) {
                    SearchCategory.Tracks -> {
                        val chunks =
                            current.map { session -> async(Dispatchers.IO) { session.nextTracks() } }
                                .awaitAll()
                        if (query != value) return@launch
                        val newItems =
                            interleave(chunks.map { chunk -> chunk.items.filter { seenTracks.add(it.key) } })
                        results = results + newItems
                        hasMoreTracks = chunks.any { it.hasMore }
                        anySourceFailed = anySourceFailed || chunks.any { it.error }
                    }
                    SearchCategory.Artists -> {
                        val chunks =
                            current.map { session -> async(Dispatchers.IO) { session.nextArtists() } }
                                .awaitAll()
                        if (query != value) return@launch
                        val newItems =
                            interleaveArtists(
                                chunks.map { chunk -> chunk.items.filter { seenArtists.add(it.key) } },
                            )
                        artistResults = artistResults + newItems
                        hasMoreArtists = chunks.any { it.hasMore }
                        anySourceFailed = anySourceFailed || chunks.any { it.error }
                    }
                    SearchCategory.Albums -> {
                        val chunks =
                            current.map { session -> async(Dispatchers.IO) { session.nextAlbums() } }
                                .awaitAll()
                        if (query != value) return@launch
                        val newItems =
                            interleaveAlbums(
                                chunks.map { chunk -> chunk.items.filter { seenAlbums.add(it.key) } },
                            )
                        albumResults = albumResults + newItems
                        hasMoreAlbums = chunks.any { it.hasMore }
                        anySourceFailed = anySourceFailed || chunks.any { it.error }
                    }
                }
                loadingMore = false
            }
    }

    fun openArtist(artist: RemoteArtist) {
        push(SearchPage.Artist(artist))
        ensureArtistLoaded(artist)
    }

    fun openAlbum(album: RemoteAlbum) {
        push(SearchPage.Album(album))
        ensureAlbumLoaded(album)
    }

    fun openRecommendations() {
        push(SearchPage.Recommendations)
    }

    private fun push(page: SearchPage) {
        navDirection = 1
        pageStack = pageStack + page
    }

    fun closePage() {
        if (pageStack.isNotEmpty()) {
            navDirection = -1
            pageStack = pageStack.dropLast(1)
        }
    }

    private fun ensureArtistLoaded(artist: RemoteArtist) {
        val key = SearchPage.Artist(artist).key
        val existing = artistStates[key]
        if (existing != null && (existing.loading || !existing.error)) return
        artistStates[key] = ArtistPageState(loading = true)
        scope.launch {
            val loaded = SearchPages.loadArtistPage(artist)
            artistStates[key] = loaded
        }
    }

    private fun ensureAlbumLoaded(album: RemoteAlbum) {
        val key = SearchPage.Album(album).key
        val existing = albumStates[key]
        if (existing != null && (existing.loading || !existing.error)) return
        albumStates[key] = AlbumPageState(loading = true)
        scope.launch {
            val loaded = SearchPages.loadAlbumPage(album)
            albumStates[key] = loaded
        }
    }

    fun retryCurrentPage() {
        when (val page = currentPage) {
            is SearchPage.Artist -> {
                if (artistStates[page.key]?.loading == true) return
                ensureArtistLoaded(page.artist)
            }
            is SearchPage.Album -> {
                if (albumStates[page.key]?.loading == true) return
                ensureAlbumLoaded(page.album)
            }
            SearchPage.Recommendations -> ensureRecommendations(refresh = true)
            null -> Unit
        }
    }

    fun refreshCurrentPage() {
        when (val page = currentPage) {
            is SearchPage.Artist -> {
                val state = artistStates[page.key] ?: return
                if (state.loading || state.refreshing || state.loadingMore) return
                artistStates[page.key] = state.copy(refreshing = true)
                scope.launch {
                    artistStates[page.key] = SearchPages.loadArtistPage(page.artist)
                }
            }
            is SearchPage.Album -> {
                val state = albumStates[page.key] ?: return
                if (state.loading || state.refreshing || state.loadingMore) return
                albumStates[page.key] = state.copy(refreshing = true)
                scope.launch {
                    albumStates[page.key] = SearchPages.loadAlbumPage(page.album)
                }
            }
            SearchPage.Recommendations -> ensureRecommendations(refresh = true)
            null -> Unit
        }
    }

    fun loadMoreCurrentPage() {
        when (val page = currentPage) {
            is SearchPage.Artist -> {
                val state = artistStates[page.key] ?: return
                val tab = state.tracksTab ?: return
                val next = state.tracksNextPage ?: return
                if (state.loading || state.refreshing || state.loadingMore) return
                artistStates[page.key] = state.copy(loadingMore = true)
                scope.launch {
                    val result = SearchPages.loadMoreArtistTracks(page.artist, tab, next)
                    val latest = artistStates[page.key] ?: state
                    if (result == null) {
                        artistStates[page.key] = latest.copy(loadingMore = false)
                    } else {
                        val known = latest.tracks.mapTo(HashSet()) { it.key }
                        val added = result.first.filter { known.add(it.key) }
                        artistStates[page.key] =
                            latest.copy(
                                tracks = latest.tracks + added,
                                tracksNextPage = result.second,
                                tracksHasMore = result.second != null,
                                loadingMore = false,
                            )
                    }
                }
            }
            is SearchPage.Album -> {
                val state = albumStates[page.key] ?: return
                val next = state.nextPage ?: return
                if (state.loading || state.refreshing || state.loadingMore) return
                albumStates[page.key] = state.copy(loadingMore = true)
                scope.launch {
                    val result = SearchPages.loadMoreAlbumTracks(page.album, next)
                    val latest = albumStates[page.key] ?: state
                    if (result == null) {
                        albumStates[page.key] = latest.copy(loadingMore = false)
                    } else {
                        val known = latest.tracks.mapTo(HashSet()) { it.key }
                        val added = result.first.filter { known.add(it.key) }
                        albumStates[page.key] =
                            latest.copy(
                                tracks = latest.tracks + added,
                                nextPage = result.second,
                                hasMore = result.second != null,
                                loadingMore = false,
                            )
                    }
                }
            }
            SearchPage.Recommendations, null -> Unit
        }
    }

    fun ensureRecommendations(refresh: Boolean = false) {
        if (recJob?.isActive == true) {
            if (!refresh) return
            recJob?.cancel()
        }
        if (refresh) {
            recMoreJob?.cancel()
            loadingMoreRecommendations = false
            recommendationsNextBatch = 0
        }
        val currentCount = downloads.downloaded.value.size
        if (!refresh && recommendationsLoaded) {
            if (recommendationsDownloadedCount == currentCount) return
            return ensureRecommendations(refresh = true)
        }
        recommendationsDownloadedCount = currentCount
        hiddenRecommendationSnapshot = downloads.downloaded.value.keys
        val sources = filters.sources
        val excluded = downloads.downloaded.value.keys
        recommendationsLoading = true
        recJob =
            scope.launch {
                val built =
                    try {
                        withContext(Dispatchers.IO) {
                            RecommendationEngine.buildRecommendations(appContext, excluded, sources)
                        }
                    } catch (error: CancellationException) {
                        throw error
                    } catch (_: Exception) {
                        emptyList()
                    }
                recommendations = built
                recommendationsLoaded = true
                recommendationsLoading = false
                recommendationsNextBatch = 1
                recommendationsHasMore = built.isNotEmpty()
            }
    }

    fun loadMoreRecommendations() {
        if (recommendationsLoading || loadingMoreRecommendations || !recommendationsHasMore) return
        if (recJob?.isActive == true || recommendations.isEmpty()) return
        loadingMoreRecommendations = true
        val batch = recommendationsNextBatch
        val sources = filters.sources
        val excluded = downloads.downloaded.value.keys + recommendations.map { it.key }
        recMoreJob =
            scope.launch {
                val built =
                    try {
                        withContext(Dispatchers.IO) {
                            RecommendationEngine.buildRecommendations(
                                context = appContext,
                                excludeKeys = excluded,
                                sources = sources,
                                batch = batch,
                            )
                        }
                    } catch (error: CancellationException) {
                        throw error
                    } catch (_: Exception) {
                        emptyList()
                    }
                if (built.isEmpty()) {
                    recommendationsHasMore = false
                } else {
                    val known = recommendations.mapTo(HashSet()) { it.key }
                    val added = built.filter { known.add(it.key) }
                    if (added.isEmpty()) {
                        recommendationsHasMore = false
                    } else {
                        recommendations = recommendations + added
                        recommendationsNextBatch = batch + 1
                    }
                }
                loadingMoreRecommendations = false
            }
    }

    fun refreshRecommendationsIfLoaded() {
        if (recommendationsLoaded) ensureRecommendations(refresh = true)
        else if (query.isBlank() && currentPage == null) ensureRecommendations()
    }

    fun onEnterSearch() {
        validateTargetPlaylist()
        hiddenSnapshot = downloads.downloaded.value.keys
        ensureRecommendations()
    }

    private fun validateTargetPlaylist() {
        val name = targetPlaylist
        if (name != null && !playlists.exists(name)) {
            targetPlaylist = null
            prefs.saveTargetPlaylist(null)
        }
    }

    fun chooseTarget(name: String?) {
        targetPlaylist = name
        prefs.saveTargetPlaylist(name)
    }

    fun toggleHideDownloaded() {
        filters = filters.copy(hideDownloaded = !filters.hideDownloaded)
    }

    fun toggleSource(source: SearchSource) {
        val next = filters.sources.toMutableSet()
        if (!next.add(source)) next.remove(source)
        filters = filters.copy(sources = next)
    }

    fun setDurationEnabled(enabled: Boolean) {
        filters = filters.copy(durationEnabled = enabled)
    }

    fun setDurationRange(minStop: Int, maxStop: Int) {
        val safeMin = minStop.coerceIn(0, DurationStopsSeconds.lastIndex)
        val safeMax = maxStop.coerceIn(0, DurationStopsSeconds.lastIndex)
        filters =
            filters.copy(
                durationMinStop = minOf(safeMin, safeMax),
                durationMaxStop = maxOf(safeMin, safeMax),
            )
    }

    fun toggleOnlyWithCover() {
        filters = filters.copy(onlyWithCover = !filters.onlyWithCover)
    }

    fun release() {
        scope.cancel()
    }

    private fun interleaveArtists(chunks: List<List<RemoteArtist>>): List<RemoteArtist> {
        val result = mutableListOf<RemoteArtist>()
        var index = 0
        var added = true
        while (added) {
            added = false
            chunks.forEach { chunk ->
                if (index < chunk.size) {
                    result.add(chunk[index])
                    added = true
                }
            }
            index++
        }
        return result
    }

    private fun interleaveAlbums(chunks: List<List<RemoteAlbum>>): List<RemoteAlbum> {
        val result = mutableListOf<RemoteAlbum>()
        var index = 0
        var added = true
        while (added) {
            added = false
            chunks.forEach { chunk ->
                if (index < chunk.size) {
                    result.add(chunk[index])
                    added = true
                }
            }
            index++
        }
        return result
    }
}
