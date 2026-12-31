package mxtune.app.search

import android.content.Context
import android.provider.MediaStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import mxtune.app.data.MusicLibrary

private val CuratedGenreQueries =
    listOf("lofi", "electronic", "indie", "hip-hop", "jazz", "ambient")

private val CuratedRecommendationQueries =
    listOf(
        "lofi",
        "electronic",
        "indie",
        "hip hop",
        "jazz",
        "ambient",
        "rock",
        "pop",
        "classical",
        "metal",
        "blues",
        "reggae",
        "country",
        "folk",
        "funk",
        "soul",
        "soundtrack",
        "dance",
        "techno",
        "house",
    )

private const val MinRecommendationDurationMs = 45_000L
private const val MaxRecommendationCandidates = 18
private const val RecommendationSeedsPerBatch = 4
private const val MaxLibrarySeeds = 24

private val GenreQueryMap =
    mapOf(
        "rock" to "rock",
        "рок" to "rock",
        "pop" to "pop",
        "поп" to "pop",
        "jazz" to "jazz",
        "джаз" to "jazz",
        "electronic" to "electronic",
        "электроника" to "electronic",
        "electronica" to "electronic",
        "edm" to "electronic",
        "dance" to "dance",
        "танцевальная" to "dance",
        "techno" to "techno",
        "texno" to "techno",
        "house" to "house",
        "hip-hop" to "hip hop",
        "hip hop" to "hip hop",
        "хип-хоп" to "hip hop",
        "rap" to "rap",
        "рэп" to "hip hop",
        "classical" to "classical",
        "классика" to "classical",
        "ambient" to "ambient",
        "эмбиент" to "ambient",
        "lo-fi" to "lofi",
        "lofi" to "lofi",
        "lo fi" to "lofi",
        "indie" to "indie",
        "инди" to "indie",
        "metal" to "metal",
        "метал" to "metal",
        "blues" to "blues",
        "блюз" to "blues",
        "reggae" to "reggae",
        "регги" to "reggae",
        "country" to "country",
        "кантри" to "country",
        "folk" to "folk",
        "фолк" to "folk",
        "funk" to "funk",
        "фанк" to "funk",
        "soul" to "soul",
        "соул" to "soul",
        "soundtrack" to "soundtrack",
        "саундтрек" to "soundtrack",
    )

internal data class RecommendationSeed(
    val query: String,
    val artistSeed: Boolean,
)

internal fun mapGenreToQuery(genre: String): String? {
    val normalized = genre.trim().lowercase().replace(Regex("\\s+"), " ")
    if (normalized.isEmpty()) return null
    if (normalized == "unknown" || normalized == "other" || normalized == "музыка") return null
    return GenreQueryMap[normalized] ?: normalized.takeIf { it.length <= 32 }
}

internal fun isUsableArtistSeed(artist: String): Boolean {
    val tokens = normalizeIdentity(artist).split(" ").filter { it.isNotEmpty() }
    if (tokens.isEmpty()) return false
    if (tokens.size > 2 && tokens.all { it.length == 1 }) return false
    return true
}

internal fun buildSeedRequests(
    artists: List<String>,
    genres: List<String>,
    limit: Int = 4,
): List<RecommendationSeed> {
    val artistQueries =
        artists
            .map { it.trim() }
            .filter {
                it.isNotEmpty() &&
                    !it.equals("unknown", true) &&
                    !it.equals("<unknown>", true) &&
                    !it.equals("неизвестный исполнитель", true) &&
                    isUsableArtistSeed(it)
            }
            .distinctBy { normalizeIdentity(it) }
    val genreQueries =
        genres.mapNotNull { mapGenreToQuery(it) }.distinctBy { normalizeIdentity(it) }
    val result = mutableListOf<RecommendationSeed>()
    val seen = HashSet<String>()
    var index = 0
    while (result.size < limit && (index < artistQueries.size || index < genreQueries.size)) {
        if (index < artistQueries.size) {
            val candidate = artistQueries[index]
            if (seen.add(normalizeIdentity(candidate))) {
                result.add(RecommendationSeed(candidate, artistSeed = true))
            }
        }
        if (result.size < limit && index < genreQueries.size) {
            val candidate = genreQueries[index]
            if (seen.add(normalizeIdentity(candidate))) {
                result.add(RecommendationSeed(candidate, artistSeed = false))
            }
        }
        index++
    }
    return result
}

internal fun buildSeedQueries(
    artists: List<String>,
    genres: List<String>,
    limit: Int = 4,
): List<String> = buildSeedRequests(artists, genres, limit).map { it.query }

internal data class RecommendationBatch(
    val seeds: List<RecommendationSeed>,
    val depth: Int,
)

internal fun planRecommendationBatch(
    artists: List<String>,
    genres: List<String>,
    batch: Int,
): RecommendationBatch {
    val librarySeeds = buildSeedRequests(artists, genres, limit = MaxLibrarySeeds)
    val curatedSeeds = CuratedRecommendationQueries.map { RecommendationSeed(it, artistSeed = false) }
    val pool = (librarySeeds + curatedSeeds).distinctBy { normalizeIdentity(it.query) }
    val chunks =
        pool.chunked(RecommendationSeedsPerBatch).ifEmpty {
            listOf(CuratedGenreQueries.take(4).map { RecommendationSeed(it, artistSeed = false) })
        }
    val safeBatch = batch.coerceAtLeast(0)
    return RecommendationBatch(
        seeds = chunks[safeBatch % chunks.size],
        depth = safeBatch / chunks.size,
    )
}

object RecommendationEngine {
    private val requests = Semaphore(4)

    internal suspend fun <T> request(block: suspend () -> T): T? = requests.withPermit {
        currentCoroutineContext().ensureActive()
        try {
            block()
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            null
        }
    }

    suspend fun buildRecommendations(
        context: Context,
        excludeKeys: Set<String>,
        sources: Set<SearchSource>,
        limit: Int = 12,
        batch: Int = 0,
    ): List<RemoteTrack> =
        withContext(Dispatchers.IO) {
            val library = MusicLibrary(context.applicationContext).loadTracksOrNull().orEmpty()
            val libraryIds = library.map { it.id }.toSet()
            val genres = loadLibraryGenres(context.applicationContext, libraryIds)
            val artists =
                library
                    .map { it.artist.trim() }
                    .filter { it.isNotBlank() }
                    .distinctBy { normalizeIdentity(it) }
            val localIdentities =
                library
                    .map { "${normalizeIdentity(it.title)}|${normalizeIdentity(it.artist)}" }
                    .toSet()
            val activeSources =
                SearchSource.entries.filter { it in sources }.ifEmpty { SearchSource.entries }

            suspend fun fetch(
                seeds: List<RecommendationSeed>,
                depth: Int,
            ): List<RemoteTrack> {
                if (seeds.isEmpty()) return emptyList()
                val chunks =
                    coroutineScope {
                        seeds
                            .flatMap { seed ->
                                activeSources.map { source ->
                                    async(Dispatchers.IO) {
                                        request {
                                            val session = SourceSession(source)
                                            session.start(seed.query)
                                            val raw =
                                                buildList {
                                                    addAll(session.drainTracks().items)
                                                    repeat(depth) {
                                                        addAll(session.nextTracks().items)
                                                    }
                                                }
                                            rankTracks(
                                                tracks = raw,
                                                query = seed.query,
                                                filters =
                                                    SearchFilters(
                                                        hideDownloaded = false,
                                                        sources = setOf(source),
                                                    ),
                                                hiddenKeys = emptySet(),
                                            )
                                        }.orEmpty()
                                    }
                                }
                            }
                            .awaitAll()
                    }
                val merged = interleave(chunks)
                val acceptable = merged.filter { track ->
                    track.key !in excludeKeys &&
                        trackIdentity(track) !in localIdentities &&
                        track.durationMs !in 1 until MinRecommendationDurationMs
                }
                val picked = mutableListOf<RemoteTrack>()
                val seenKeys = HashSet<String>()
                val seenIdentities = HashSet<String>()
                val ordered = acceptable.filter { it.coverUrl != null } + acceptable.filter { it.coverUrl == null }
                for (track in ordered) {
                    if (seenKeys.add(track.key) && seenIdentities.add(trackIdentity(track))) {
                        picked.add(track)
                        if (picked.size >= MaxRecommendationCandidates) break
                    }
                }
                if (picked.isEmpty()) return emptyList()
                val validated =
                    coroutineScope {
                        picked
                            .map { track ->
                                async(Dispatchers.IO) {
                                    val audio = request { NewPipeEngine.resolveAudio(track) }
                                    (audio != null) to track
                                }
                            }
                            .awaitAll()
                    }
                return validated.filter { it.first }.map { it.second }.take(limit)
            }

            val plan = planRecommendationBatch(artists, genres, batch)
            val built = fetch(plan.seeds, plan.depth)
            if (built.isNotEmpty()) return@withContext built
            if (batch > 0) return@withContext emptyList()
            fetch(CuratedGenreQueries.take(4).map { RecommendationSeed(it, artistSeed = false) }, 0)
        }

    private fun loadLibraryGenres(
        context: Context,
        libraryIds: Set<Long>,
    ): List<String> {
        if (libraryIds.isEmpty()) return emptyList()
        return runCatching {
            val resolver = context.contentResolver
            val genres = mutableListOf<String>()
            resolver
                .query(
                    MediaStore.Audio.Genres.EXTERNAL_CONTENT_URI,
                    arrayOf(MediaStore.Audio.Genres._ID, MediaStore.Audio.Genres.NAME),
                    null,
                    null,
                    null,
                )
                ?.use { cursor ->
                    val idColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Genres._ID)
                    val nameColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Genres.NAME)
                    while (cursor.moveToNext()) {
                        val genreId = cursor.getLong(idColumn)
                        val name = cursor.getString(nameColumn)?.trim().orEmpty()
                        if (name.isEmpty()) continue
                        val membersUri =
                            MediaStore.Audio.Genres.Members.getContentUri("external", genreId)
                        val belongs =
                            resolver
                                .query(
                                    membersUri,
                                    arrayOf(MediaStore.Audio.Media._ID),
                                    null,
                                    null,
                                    null,
                                )
                                ?.use { members ->
                                    var found = false
                                    while (members.moveToNext()) {
                                        if (members.getLong(0) in libraryIds) {
                                            found = true
                                            break
                                        }
                                    }
                                    found
                                } ?: false
                        if (belongs) genres.add(name)
                    }
                }
            genres.distinct()
        }.getOrDefault(emptyList())
    }
}
