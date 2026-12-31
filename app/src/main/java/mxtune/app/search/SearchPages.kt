package mxtune.app.search

import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.channel.ChannelInfo
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabInfo
import org.schabi.newpipe.extractor.linkhandler.ListLinkHandler
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem

data class ArtistPageState(
    val loading: Boolean = true,
    val error: Boolean = false,
    val albums: List<RemoteAlbum> = emptyList(),
    val tracks: List<RemoteTrack> = emptyList(),
    val tracksTab: ListLinkHandler? = null,
    val tracksNextPage: Page? = null,
    val tracksHasMore: Boolean = false,
    val loadingMore: Boolean = false,
    val refreshing: Boolean = false,
)

data class AlbumPageState(
    val loading: Boolean = true,
    val error: Boolean = false,
    val tracks: List<RemoteTrack> = emptyList(),
    val nextPage: Page? = null,
    val hasMore: Boolean = false,
    val loadingMore: Boolean = false,
    val refreshing: Boolean = false,
)

object SearchPages {
    suspend fun loadArtistPage(artist: RemoteArtist): ArtistPageState =
        withContext(Dispatchers.IO) {
            runCatching {
                    NewPipeEngine.init()
                    val service = NewPipeEngine.service(artist.source)
                    val info =
                        runCatching { ChannelInfo.getInfo(service, artist.url) }
                            .getOrElse { error ->
                                if (artist.source == SearchSource.Bandcamp) {
                                    return@withContext loadBandcampFallback(artist)
                                }
                                throw error
                            }
                    val tabs = info.tabs.orEmpty()
                    val tracksTab =
                        tabs.firstOrNull { tab ->
                            val url = tab.url
                            url.endsWith("/tracks") || url.endsWith("/videos")
                        }
                    val albumTabs =
                        tabs.filter { tab ->
                            val url = tab.url
                            url.endsWith("/albums") ||
                                url.endsWith("/sets") ||
                                url.endsWith("/album") ||
                                url.endsWith("/playlists")
                        }
                    coroutineScope {
                        val tracksDeferred =
                            async {
                                tracksTab?.let { tab ->
                                    runCatching {
                                            val tabInfo =
                                                ChannelTabInfo.getInfo(service, tab)
                                            val tracks =
                                                buildList {
                                                    val seen = HashSet<String>()
                                                    tabInfo.relatedItems
                                                        .filterIsInstance<StreamInfoItem>()
                                                        .forEach { item ->
                                                            mapStreamTrack(item, artist.source, artist.name)?.let { track ->
                                                                val filled =
                                                                    track.copy(
                                                                        artist =
                                                                            track.artist.ifBlank {
                                                                                artist.name
                                                                            },
                                                                        album = track.album,
                                                                    )
                                                                if (seen.add(filled.key)) add(filled)
                                                            }
                                                        }
                                                }
                                            val next =
                                                tabInfo.nextPage?.takeIf {
                                                    !it.url.isNullOrBlank()
                                                }
                                            tracks to next
                                        }
                                        .getOrNull()
                                }
                            }
                        val albumsDeferred =
                            async {
                                val seen = HashSet<String>()
                                val albums = mutableListOf<RemoteAlbum>()
                                albumTabs.forEach { tab ->
                                    val tabInfo =
                                        runCatching { ChannelTabInfo.getInfo(service, tab) }
                                            .getOrNull() ?: return@forEach
                                    tabInfo.relatedItems
                                        .filterIsInstance<org.schabi.newpipe.extractor.playlist.PlaylistInfoItem>()
                                        .forEach { item ->
                                            runCatching { mapAlbumItem(item, artist.source) }
                                                .getOrNull()
                                                ?.let { album ->
                                                    if (seen.add(album.key)) albums.add(album)
                                                }
                                        }
                                }
                                albums.take(30)
                            }
                        val trackResult = tracksDeferred.await()
                        val albums = albumsDeferred.await()
                        ArtistPageState(
                            loading = false,
                            albums = albums,
                            tracks = trackResult?.first.orEmpty(),
                            tracksTab = tracksTab,
                            tracksNextPage = trackResult?.second,
                            tracksHasMore = trackResult?.second != null,
                        )
                    }
                }
                .getOrElse { ArtistPageState(loading = false, error = true) }
        }

    private suspend fun loadBandcampFallback(artist: RemoteArtist): ArtistPageState {
        val service = NewPipeEngine.service(SearchSource.Bandcamp)
        val handler = service.searchQHFactory.fromQuery(artist.name, emptyList(), "")
        val info = SearchInfo.getInfo(service, handler)
        val host = runCatching { Uri.parse(artist.url).host?.lowercase() }.getOrNull()
        val albums = mutableListOf<RemoteAlbum>()
        val albumsSeen = HashSet<String>()
        val tracks = mutableListOf<RemoteTrack>()
        val tracksSeen = HashSet<String>()
        fun matches(url: String?): Boolean =
            host != null && runCatching { Uri.parse(url).host?.lowercase() == host }.getOrDefault(false)
        fun collect(items: List<*>) {
            items.forEach { item ->
                when (item) {
                    is PlaylistInfoItem ->
                        if (matches(item.url)) {
                            mapAlbumItem(item, SearchSource.Bandcamp)?.let { album ->
                                if (albumsSeen.add(album.key) && albums.size < 30) albums.add(album)
                            }
                        }
                    is StreamInfoItem ->
                        if (matches(item.url)) {
                            mapStreamTrack(item, SearchSource.Bandcamp, artist.name)?.let { track ->
                                val filled =
                                    track.copy(
                                        artist = track.artist.ifBlank { artist.name },
                                    )
                                if (tracksSeen.add(filled.key)) tracks.add(filled)
                            }
                        }
                }
            }
        }
        collect(info.relatedItems)
        val next = info.nextPage?.takeIf { !it.url.isNullOrBlank() }
        if (next != null && albums.size < 5) {
            runCatching {
                    val more = SearchInfo.getMoreItems(service, handler, next)
                    collect(more.items)
                }
                .onFailure { }
        }
        return ArtistPageState(
            loading = false,
            albums = albums,
            tracks = tracks,
            tracksHasMore = false,
        )
    }

    suspend fun loadMoreArtistTracks(
        artist: RemoteArtist,
        tab: ListLinkHandler,
        page: Page,
    ): Pair<List<RemoteTrack>, Page?>? =
        withContext(Dispatchers.IO) {
            runCatching {
                    val service = NewPipeEngine.service(artist.source)
                    val more = ChannelTabInfo.getMoreItems(service, tab, page)
                    val seen = HashSet<String>()
                    val tracks =
                        buildList {
                            more.items.filterIsInstance<StreamInfoItem>().forEach { item ->
                                mapStreamTrack(item, artist.source, artist.name)?.let { track ->
                                    val filled =
                                        track.copy(
                                            artist = track.artist.ifBlank { artist.name },
                                        )
                                    if (seen.add(filled.key)) add(filled)
                                }
                            }
                        }
                    val next = more.nextPage?.takeIf { !it.url.isNullOrBlank() }
                    tracks to next
                }
                .getOrNull()
        }

    suspend fun loadAlbumPage(album: RemoteAlbum): AlbumPageState =
        withContext(Dispatchers.IO) {
            runCatching {
                    NewPipeEngine.init()
                    val service = NewPipeEngine.service(album.source)
                    val info = PlaylistInfo.getInfo(service, album.url)
                    val seen = HashSet<String>()
                    val tracks =
                        buildList {
                            info.relatedItems.forEach { item ->
                                mapStreamTrack(item, album.source, album.artist)?.let { track ->
                                    val filled =
                                        track.copy(
                                            artist = track.artist.ifBlank { album.artist },
                                            album = track.album ?: album.name,
                                        )
                                    if (seen.add(filled.key)) add(filled)
                                }
                            }
                        }
                    val next = info.nextPage?.takeIf { !it.url.isNullOrBlank() }
                    AlbumPageState(
                        loading = false,
                        tracks = tracks,
                        nextPage = next,
                        hasMore = next != null,
                    )
                }
                .getOrElse { AlbumPageState(loading = false, error = true) }
        }

    suspend fun loadMoreAlbumTracks(
        album: RemoteAlbum,
        page: Page,
    ): Pair<List<RemoteTrack>, Page?>? =
        withContext(Dispatchers.IO) {
            runCatching {
                    val service = NewPipeEngine.service(album.source)
                    val more = PlaylistInfo.getMoreItems(service, album.url, page)
                    val seen = HashSet<String>()
                    val tracks =
                        buildList {
                            more.items.forEach { item ->
                                mapStreamTrack(item, album.source, album.artist)?.let { track ->
                                    val filled =
                                        track.copy(
                                            artist = track.artist.ifBlank { album.artist },
                                            album = track.album ?: album.name,
                                        )
                                    if (seen.add(filled.key)) add(filled)
                                }
                            }
                        }
                    val next = more.nextPage?.takeIf { !it.url.isNullOrBlank() }
                    tracks to next
                }
                .getOrNull()
        }
}
