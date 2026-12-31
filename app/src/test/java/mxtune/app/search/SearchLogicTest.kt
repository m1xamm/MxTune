package mxtune.app.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType

class SearchLogicTest {
    private fun track(
        key: String,
        source: SearchSource = SearchSource.SoundCloud,
        durationMs: Long = 180_000L,
        coverUrl: String? = "https://cover",
    ) = RemoteTrack(
        key = key,
        source = source,
        title = key,
        artist = "artist",
        durationMs = durationMs,
        coverUrl = coverUrl,
        pageUrl = "https://page/$key",
    )

    @Test
    fun soundCloudGoPlusPreviewsAreHidden() {
        val item =
            StreamInfoItem(0, "https://soundcloud.com/a/b", "Title", StreamType.AUDIO_STREAM).apply {
                duration = 30
                uploaderName = "Artist"
            }
        assertNull(mapStreamTrack(item, SearchSource.SoundCloud))
        assertEquals("Title", mapStreamTrack(item, SearchSource.Bandcamp)?.title)
        item.duration = 31
        assertEquals("Title", mapStreamTrack(item, SearchSource.SoundCloud)?.title)
    }

    @Test
    fun durationStopsGrowCoarserAfterTenMinutes() {
        assertEquals(25, DurationStopsSeconds.size)
        assertEquals(0, stopSeconds(0))
        assertEquals(600, stopSeconds(20))
        assertEquals(900, stopSeconds(21))
        assertEquals(1800, stopSeconds(24))
        for (index in 1..20) {
            assertEquals(30, DurationStopsSeconds[index] - DurationStopsSeconds[index - 1])
        }
        for (index in 22..24) {
            assertEquals(300, DurationStopsSeconds[index] - DurationStopsSeconds[index - 1])
        }
    }

    @Test
    fun defaultDurationRangeIsOneToTenMinutes() {
        assertEquals(60, stopSeconds(DefaultMinStop))
        assertEquals(600, stopSeconds(DefaultMaxStop))
    }

    @Test
    fun downloadedTracksAreShownByDefault() {
        assertFalse(SearchFilters().hideDownloaded)
        assertFalse(SearchFilters().onlyWithCover)
        assertFalse(SearchFilters().durationEnabled)
    }

    @Test
    fun hideDownloadedUsesSnapshotOnly() {
        val tracks = listOf(track("a"), track("b"))
        val filtered =
            filterTracks(
                tracks,
                SearchFilters(hideDownloaded = true),
                hiddenKeys = setOf("a"),
            )
        assertEquals(listOf("b"), filtered.map { it.key })
    }

    @Test
    fun hideDownloadedCanBeTurnedOff() {
        val tracks = listOf(track("a"), track("b"))
        val filtered =
            filterTracks(
                tracks,
                SearchFilters(hideDownloaded = false),
                hiddenKeys = setOf("a"),
            )
        assertEquals(listOf("a", "b"), filtered.map { it.key })
    }

    @Test
    fun sourceFilterKeepsOnlySelectedSources() {
        val tracks =
            listOf(
                track("b", SearchSource.SoundCloud),
                track("c", SearchSource.Bandcamp),
            )
        val filtered =
            filterTracks(
                tracks,
                SearchFilters(sources = setOf(SearchSource.Bandcamp)),
                hiddenKeys = emptySet(),
            )
        assertEquals(listOf("c"), filtered.map { it.key })
    }

    @Test
    fun durationFilterIsInclusiveAndDropsUnknown() {
        val tracks =
            listOf(
                track("short", durationMs = 59_999L),
                track("min", durationMs = 60_000L),
                track("max", durationMs = 600_000L),
                track("long", durationMs = 600_001L),
                track("unknown", durationMs = 0L),
            )
        val filtered =
            filterTracks(
                tracks,
                SearchFilters(durationEnabled = true),
                hiddenKeys = emptySet(),
            )
        assertEquals(listOf("min", "max"), filtered.map { it.key })
    }

    @Test
    fun durationFilterIsIgnoredWhenDisabled() {
        val tracks = listOf(track("short", durationMs = 1_000L), track("long", durationMs = 3_600_000L))
        val filtered =
            filterTracks(tracks, SearchFilters(durationEnabled = false), hiddenKeys = emptySet())
        assertEquals(tracks, filtered)
    }

    @Test
    fun coverFilterDropsTracksWithoutCover() {
        val tracks = listOf(track("a", coverUrl = null), track("b", coverUrl = "https://c"))
        val filtered =
            filterTracks(tracks, SearchFilters(onlyWithCover = true), hiddenKeys = emptySet())
        assertEquals(listOf("b"), filtered.map { it.key })
    }

    @Test
    fun interleaveRoundRobinsChunks() {
        val merged =
            interleave(
                listOf(
                    listOf(track("s1"), track("s2")),
                    listOf(track("b1")),
                    emptyList(),
                ),
            )
        assertEquals(listOf("s1", "b1", "s2"), merged.map { it.key })
    }

    @Test
    fun interleaveKeepsAllItems() {
        val chunks =
            listOf(
                listOf(track("a"), track("b")),
                listOf(track("c"), track("d"), track("e")),
            )
        val merged = interleave(chunks)
        assertEquals(5, merged.size)
        assertEquals(setOf("a", "b", "c", "d", "e"), merged.map { it.key }.toSet())
    }

    @Test
    fun formatDurationHandlesMinutesAndHours() {
        assertEquals("0:00", formatDuration(0))
        assertEquals("1:05", formatDuration(65_000))
        assertEquals("1:00:00", formatDuration(3_600_000))
        assertEquals("0:00", formatDuration(-500))
    }

    @Test
    fun formatStopUsesDurationFormat() {
        assertEquals("0:30", formatStop(30))
        assertEquals("10:00", formatStop(600))
        assertEquals("30:00", formatStop(1800))
    }

    @Test
    fun sanitizeFileNameStripsForbiddenCharacters() {
        assertEquals("Artist - Title", sanitizeFileName("  Title  ", "Artist"))
        assertEquals("d e f g - a b c", sanitizeFileName("a/b:c", "d\\e?f|g"))
        assertEquals("track", sanitizeFileName("   ", "***"))
        assertEquals(120, sanitizeFileName("x".repeat(200), "").length)
    }

    @Test
    fun artistFilterUsesSourcesAndCover() {
        val artists =
            listOf(
                RemoteArtist("a", SearchSource.SoundCloud, "A", "https://a", "https://avatar"),
                RemoteArtist("b", SearchSource.Bandcamp, "B", "https://b", null),
                RemoteArtist("c", SearchSource.SoundCloud, "C", "https://c", null),
            )
        val filtered =
            filterArtists(
                artists,
                SearchFilters(sources = setOf(SearchSource.SoundCloud), onlyWithCover = true),
            )
        assertEquals(listOf("a"), filtered.map { it.key })
    }

    @Test
    fun albumFilterUsesSourcesAndCover() {
        val albums =
            listOf(
                RemoteAlbum("a", SearchSource.SoundCloud, "A", "X", "https://a", "https://cover"),
                RemoteAlbum("b", SearchSource.Bandcamp, "B", "Y", "https://b", null),
                RemoteAlbum("c", SearchSource.Bandcamp, "C", "Z", "https://c", "https://c2"),
            )
        val filtered =
            filterAlbums(
                albums,
                SearchFilters(sources = setOf(SearchSource.Bandcamp), onlyWithCover = true),
            )
        assertEquals(listOf("c"), filtered.map { it.key })
    }

    @Test
    fun trackIdentityNormalizesPunctuationAndCase() {
        val a = track("a", source = SearchSource.SoundCloud)
        val identity = trackIdentity(a.copy(title = "  Hello, World! ", artist = "The Artist"))
        assertEquals("hello world|the artist", identity)
        assertEquals("hello world", normalizeIdentity("Hello,   WORLD!"))
    }

    @Test
    fun genreMappingHandlesRussianAndSkipsUnknown() {
        assertEquals("rock", mapGenreToQuery("Рок"))
        assertEquals("hip hop", mapGenreToQuery("Хип-хоп"))
        assertEquals("lofi", mapGenreToQuery("Lo-Fi"))
        assertEquals("jazz", mapGenreToQuery("jazz"))
        assertEquals(null, mapGenreToQuery("Unknown"))
        assertEquals(null, mapGenreToQuery("музыка"))
        assertEquals(null, mapGenreToQuery("   "))
        assertEquals("synthwave", mapGenreToQuery("Synthwave"))
    }

    @Test
    fun seedQueriesInterleaveArtistsAndGenres() {
        val seeds =
            buildSeedQueries(
                artists = listOf("M83", "", "Unknown", "M83", "Mokka"),
                genres = listOf("Rock", "Lo-Fi"),
                limit = 4,
            )
        assertEquals(listOf("M83", "rock", "Mokka", "lofi"), seeds)
    }

    @Test
    fun stylizedSingleLetterArtistIsNotUsedAsSeed() {
        assertFalse(isUsableArtistSeed("_N_A_S_T_Y_A"))
        assertFalse(isUsableArtistSeed("N A S T Y A"))
        assertTrue(isUsableArtistSeed("Lemon Demon"))
        assertTrue(isUsableArtistSeed("Nastya"))
        val seeds = buildSeedRequests(listOf("_N_A_S_T_Y_A"), listOf("Rock"))
        assertEquals(listOf(RecommendationSeed("rock", artistSeed = false)), seeds)
    }

    @Test
    fun seedQueriesRespectLimit() {
        val seeds =
            buildSeedQueries(
                artists = listOf("A", "B", "C"),
                genres = listOf("Rock", "Jazz", "Pop"),
                limit = 3,
            )
        assertEquals(3, seeds.size)
        assertEquals(listOf("A", "rock", "B"), seeds)
    }

    @Test
    fun seedQueriesEmptyWhenNothingUsable() {
        assertEquals(emptyList<String>(), buildSeedQueries(listOf("", "Unknown"), listOf("Unknown")))
    }

    @Test
    fun recommendationBatchesRotateSeedsAndDeepenPages() {
        val first = planRecommendationBatch(emptyList(), emptyList(), 0)
        val second = planRecommendationBatch(emptyList(), emptyList(), 1)
        val wrapped = planRecommendationBatch(emptyList(), emptyList(), 5)
        assertEquals(listOf("lofi", "electronic", "indie", "hip hop"), first.seeds.map { it.query })
        assertTrue(first.seeds != second.seeds)
        assertEquals(0, first.depth)
        assertEquals(1, wrapped.depth)
        assertEquals(first.seeds, wrapped.seeds)
    }

    @Test
    fun parsesBandcampUploaderIntoAlbumAndArtist() {
        assertEquals(
            "Dinosaurchestra" to "Lemon Demon",
            parseBandcampUploader("from Dinosaurchestra by Lemon Demon"),
        )
        assertEquals(
            "Closed Casket For My Dignity" to "Ryder Thomas",
            parseBandcampUploader("FROM Closed Casket For My Dignity BY Ryder Thomas"),
        )
        assertEquals(null, parseBandcampUploader("Lemon Demon"))
        assertEquals(null, parseBandcampUploader(""))
    }

    private fun lemonTracks(): List<RemoteTrack> =
        listOf(
            RemoteTrack(
                key = "bc-official",
                source = SearchSource.Bandcamp,
                title = "Fine",
                artist = "Lemon Demon",
                durationMs = 0L,
                coverUrl = "https://cover",
                pageUrl = "https://lemondemon.bandcamp.com/track/fine-2",
                album = "Dinosaurchestra",
            ),
            RemoteTrack(
                key = "bc-live",
                source = SearchSource.Bandcamp,
                title = "Fine",
                artist = "Lemon Demon",
                durationMs = 0L,
                coverUrl = "https://cover",
                pageUrl = "https://lemondemon.bandcamp.com/track/fine",
                album = "Live (Only Not)",
            ),
            RemoteTrack(
                key = "bc-cover",
                source = SearchSource.Bandcamp,
                title = "Fine (Lemon Demon Cover)",
                artist = "Ryder Thomas",
                durationMs = 0L,
                coverUrl = null,
                pageUrl = "https://ryliethomas.bandcamp.com/track/fine-lemon-demon-cover",
                album = "Closed Casket For My Dignity",
            ),
            RemoteTrack(
                key = "sc-reupload",
                source = SearchSource.SoundCloud,
                title = "Lemon Demon - Fine",
                artist = "User 109.7",
                durationMs = 265_000L,
                coverUrl = "https://cover",
                pageUrl = "https://soundcloud.com/user109-7/lemon_demon-fine",
            ),
            RemoteTrack(
                key = "sc-slowed",
                source = SearchSource.SoundCloud,
                title = "fine - Lemon Demon (distorted + best parts looped + slowed)",
                artist = "snowzyzz",
                durationMs = 136_000L,
                coverUrl = "https://cover",
                pageUrl = "https://soundcloud.com/snowzyzz/fine-lemon-demon-distorted",
            ),
            RemoteTrack(
                key = "bc-funkytown",
                source = SearchSource.Bandcamp,
                title = "Funkytown",
                artist = "Lemon Demon",
                durationMs = 0L,
                coverUrl = "https://cover",
                pageUrl = "https://needlejuice.bandcamp.com/track/funkytown",
                album = "Needlejustice",
            ),
        )

    @Test
    fun rankingShowsAllMatchesWithBestOriginalFirst() {
        val ranked =
            rankTracks(
                tracks = lemonTracks(),
                query = "fine lemon demon",
                filters = SearchFilters(),
                hiddenKeys = emptySet(),
            )
        assertEquals("bc-official", ranked.first().key)
        assertEquals("Dinosaurchestra", ranked.first().album)
        assertTrue("sc-reupload" in ranked.map { it.key })
        assertTrue("sc-slowed" in ranked.map { it.key })
    }

    @Test
    fun rankingDoesNotDropWrongAuthorAndDedupesSong() {
        val ranked =
            rankTracks(
                tracks = lemonTracks(),
                query = "lemon demon",
                filters = SearchFilters(),
                hiddenKeys = emptySet(),
            )
        assertEquals("bc-official", ranked.first().key)
        assertTrue("bc-funkytown" in ranked.map { it.key })
        assertTrue("sc-reupload" in ranked.map { it.key })
        assertEquals(1, ranked.count { it.key == "bc-official" || it.key == "bc-live" })
    }

    @Test
    fun variantQueryRanksSlowedVersionFirst() {
        val ranked =
            rankTracks(
                tracks = lemonTracks(),
                query = "fine lemon demon slowed",
                filters = SearchFilters(),
                hiddenKeys = emptySet(),
            )
        assertEquals("sc-slowed", ranked.first().key)
    }

    @Test
    fun rankingIgnoresNoiseWordsAndKeepsExactTitleFirst() {
        val ranked =
            rankTracks(
                tracks = lemonTracks(),
                query = "fine official audio",
                filters = SearchFilters(),
                hiddenKeys = emptySet(),
            )
        assertEquals("bc-official", ranked.first().key)
        assertTrue(ranked.none { it.key == "bc-funkytown" })
    }

    @Test
    fun unrelatedPartialMatchesAreHidden() {
        val tracks =
            listOf(
                RemoteTrack(
                    key = "junk",
                    source = SearchSource.Bandcamp,
                    title = "Demon Angel Face",
                    artist = "Dani Fine",
                    durationMs = 0L,
                    coverUrl = null,
                    pageUrl = "https://page/junk",
                    album = "Halloweenie P",
                ),
                RemoteTrack(
                    key = "official",
                    source = SearchSource.Bandcamp,
                    title = "Fine",
                    artist = "Lemon Demon",
                    durationMs = 0L,
                    coverUrl = null,
                    pageUrl = "https://page/official",
                    album = "Dinosaurchestra",
                ),
            )
        val ranked = rankTracks(tracks, "lemon demon fine", SearchFilters(), emptySet())
        assertEquals(listOf("official"), ranked.map { it.key })
    }

    @Test
    fun rankingMatchesTransliteratedQuery() {
        val tracks =
            listOf(
                RemoteTrack(
                    key = "fine",
                    source = SearchSource.YouTube,
                    title = "Fine",
                    artist = "Lemon Demon",
                    durationMs = 180_000L,
                    coverUrl = "https://cover",
                    pageUrl = "https://page/fine",
                ),
                RemoteTrack(
                    key = "kino",
                    source = SearchSource.YouTube,
                    title = "Группа крови",
                    artist = "Кино",
                    durationMs = 180_000L,
                    coverUrl = "https://cover",
                    pageUrl = "https://page/kino",
                ),
            )
        val ranked = rankTracks(tracks, "kino", SearchFilters(), emptySet())
        assertEquals(listOf("kino"), ranked.map { it.key })
    }

    @Test
    fun rankingToleratesTyposAndPartialWords() {
        val tracks =
            listOf(
                RemoteTrack(
                    key = "other",
                    source = SearchSource.SoundCloud,
                    title = "Funkytown",
                    artist = "Lemon Demon",
                    durationMs = 180_000L,
                    coverUrl = "https://cover",
                    pageUrl = "https://page/other",
                ),
                RemoteTrack(
                    key = "match",
                    source = SearchSource.SoundCloud,
                    title = "Fine",
                    artist = "Lemon Demon",
                    durationMs = 180_000L,
                    coverUrl = "https://cover",
                    pageUrl = "https://page/match",
                ),
            )
        val ranked = rankTracks(tracks, "leomn demon fine", SearchFilters(), emptySet())
        assertEquals("match", ranked.first().key)
    }

    @Test
    fun titlePrefixBecomesCleanArtistAndTitle() {
        val item =
            StreamInfoItem(0, "https://soundcloud.com/user109-7/fine", "Lemon Demon - Fine", StreamType.AUDIO_STREAM)
                .apply {
                    duration = 265
                    uploaderName = "User 109.7"
                }
        val track = mapStreamTrack(item, SearchSource.SoundCloud, "lemon demon fine")
        assertEquals("Lemon Demon", track?.artist)
        assertEquals("Fine", track?.title)
    }

    @Test
    fun underscoreTitleIsCleanedAndParsed() {
        val item =
            StreamInfoItem(0, "https://soundcloud.com/x/fine", "Lemon_Demon_-_Fine", StreamType.AUDIO_STREAM)
                .apply {
                    duration = 265
                    uploaderName = "Some user"
                }
        val track = mapStreamTrack(item, SearchSource.SoundCloud, "lemon demon fine")
        assertEquals("Lemon Demon", track?.artist)
        assertEquals("Fine", track?.title)
    }

    @Test
    fun reversedTitleKeepsVariantSuffixOutOfArtist() {
        val item =
            StreamInfoItem(0, "https://soundcloud.com/x/fine", "Fine - Lemon Demon (Slowed + Bass Boosted)", StreamType.AUDIO_STREAM)
                .apply {
                    duration = 136
                    uploaderName = "Some user"
                }
        val track = mapStreamTrack(item, SearchSource.SoundCloud, "fine lemon demon slowed")
        assertEquals("Lemon Demon", track?.artist)
        assertEquals("Fine (Slowed + Bass Boosted)", track?.title)
    }

    @Test
    fun artistDescriptorAfterDashIsTrimmed() {
        val item =
            StreamInfoItem(
                0,
                "https://soundcloud.com/x/fine",
                "Fine - Lemon Demon HEAVILY distorted + slowed + best parts looped",
                StreamType.AUDIO_STREAM,
            ).apply {
                duration = 136
                uploaderName = "snowzyzz"
            }
        val track = mapStreamTrack(item, SearchSource.SoundCloud, "lemon demon fine slowed")
        assertEquals("Lemon Demon", track?.artist)
        assertTrue(track?.title?.startsWith("Fine") == true)
    }

    @Test
    fun bracketArtistIsMovedToArtistField() {
        val item =
            StreamInfoItem(0, "https://soundcloud.com/x/fine", "Fine (lemon demon)", StreamType.AUDIO_STREAM)
                .apply {
                    duration = 265
                    uploaderName = "javab34n"
                }
        val track = mapStreamTrack(item, SearchSource.SoundCloud, "lemon demon fine")
        assertEquals("Lemon Demon", track?.artist)
        assertEquals("Fine", track?.title)
    }

    @Test
    fun leadingTagIsStrippedBeforeArtistParse() {
        val item =
            StreamInfoItem(
                0,
                "https://soundcloud.com/x/fine",
                "[light is on the way, we'll be having a fun time] lemon demon - fine (\uFFFCsped up-nightcore)",
                StreamType.AUDIO_STREAM,
            ).apply {
                duration = 200
                uploaderName = "канал в лапках=^?^="
            }
        val track = mapStreamTrack(item, SearchSource.SoundCloud, "lemon demon fine")
        assertEquals("Lemon Demon", track?.artist)
        assertEquals("fine (\uFFFCsped up-nightcore)", track?.title)
    }

    @Test
    fun styledVariantTitlePullsArtistFromQueryPhrase() {
        val styled = "\uD835\uDC39\uD835\uDC56\uD835\uDC5B\uD835\uDC52 Lemon Demon (Slowed)"
        val item =
            StreamInfoItem(0, "https://soundcloud.com/x/fine", styled, StreamType.AUDIO_STREAM)
                .apply {
                    duration = 339
                    uploaderName = "notabcaresaboutit"
                }
        val track = mapStreamTrack(item, SearchSource.SoundCloud, "lemon demon fine")
        assertEquals("Lemon Demon", track?.artist)
        assertEquals("Fine (Slowed)", track?.title)
    }

    @Test
    fun titleByArtistIsParsed() {
        val item =
            StreamInfoItem(0, "https://soundcloud.com/x/fine", "Fine by lemon demon", StreamType.AUDIO_STREAM)
                .apply {
                    duration = 256
                    uploaderName = "Catz!"
                }
        val track = mapStreamTrack(item, SearchSource.SoundCloud, "lemon demon fine")
        assertEquals("Lemon Demon", track?.artist)
        assertEquals("Fine", track?.title)
    }

    @Test
    fun uploaderTagPrefixIsRemoved() {
        val item =
            StreamInfoItem(0, "https://soundcloud.com/x/fine", "fine (sped up-nightcore)", StreamType.AUDIO_STREAM)
                .apply {
                    duration = 200
                    uploaderName = "\u200B[light is on the way, we'll be having a fun time] lemon demon"
                }
        val track = mapStreamTrack(item, SearchSource.SoundCloud, "lemon demon fine")
        assertEquals("Lemon Demon", track?.artist)
    }

    @Test
    fun standByMeTitleIsNotSplitIntoArtist() {
        val item =
            StreamInfoItem(0, "https://soundcloud.com/x/stand", "Stand by Me", StreamType.AUDIO_STREAM)
                .apply {
                    duration = 180
                    uploaderName = "Ben E. King"
                }
        val track = mapStreamTrack(item, SearchSource.SoundCloud, "stand by me")
        assertEquals("Ben E. King", track?.artist)
        assertEquals("Stand by Me", track?.title)
    }

    @Test
    fun animationVideosAreHidden() {
        val item =
            StreamInfoItem(0, "https://soundcloud.com/x/fine-animation", "Lemon Demon - Fine (Animation)", StreamType.VIDEO_STREAM)
                .apply {
                    duration = 145
                    uploaderName = "Bandit Cat"
                }
        assertNull(mapStreamTrack(item, SearchSource.SoundCloud, "lemon demon fine"))
    }

    @Test
    fun parsedUploadsOfSameSongCollapseToOneTrack() {
        val scItem =
            StreamInfoItem(0, "https://soundcloud.com/user109-7/fine", "Lemon Demon - Fine", StreamType.AUDIO_STREAM)
                .apply {
                    duration = 265
                    uploaderName = "User 109.7"
                }
        val scTrack = mapStreamTrack(scItem, SearchSource.SoundCloud, "lemon demon fine")
        val ytTrack =
            RemoteTrack(
                key = "youtube:fine",
                source = SearchSource.YouTube,
                title = "Fine",
                artist = "Lemon Demon",
                durationMs = 280_000L,
                coverUrl = "https://cover",
                pageUrl = "https://youtube.com/watch?v=x",
            )
        val ranked =
            rankTracks(
                listOfNotNull(scTrack, ytTrack),
                "lemon demon fine",
                SearchFilters(),
                emptySet(),
            )
        assertEquals(1, ranked.size)
        assertEquals("Fine", ranked.first().title)
        assertEquals("Lemon Demon", ranked.first().artist)
    }

    @Test
    fun youtubeTopicUploaderBecomesArtistName() {
        val item =
            StreamInfoItem(0, "https://www.youtube.com/watch?v=x", "Fine", StreamType.VIDEO_STREAM)
                .apply {
                    duration = 180
                    uploaderName = "Lemon Demon - Topic"
                }
        val track = mapStreamTrack(item, SearchSource.YouTube)
        assertEquals("Lemon Demon", track?.artist)
        assertEquals(true, track?.official)
    }

    @Test
    fun cyrillicFileNameStaysWithinByteLimit() {
        val name = sanitizeFileName("я".repeat(200), "Тест")
        assertTrue(name.toByteArray(Charsets.UTF_8).size <= 150)
        assertTrue(name.isNotEmpty())
    }

    @Test
    fun sanitizeFileNameTrimsDotsAndControlCharacters() {
        val cleaned = sanitizeFileName("..name\u0001...", "\n")
        assertFalse(cleaned.contains("/"))
        assertTrue(cleaned == "name")
    }
}
