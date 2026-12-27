package com.nivak.player

import com.nivak.player.data.ytmusic.OnlineSearchFilter
import com.nivak.player.data.ytmusic.SearchRankingEngine
import com.nivak.player.data.ytmusic.YtMusicArtistPage
import com.nivak.player.data.ytmusic.YtMusicArtistShelf
import com.nivak.player.data.ytmusic.YtMusicAuthStore
import com.nivak.player.data.ytmusic.YtMusicClient
import com.nivak.player.data.ytmusic.YtMusicHomeShelf
import com.nivak.player.data.ytmusic.YtMusicItem
import com.nivak.player.data.ytmusic.YtMusicItemKind
import com.nivak.player.data.ytmusic.YtMusicSession
import com.nivak.player.domain.model.AppSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assume.assumeTrue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class YtMusicQueueAndFilterTest {

    private fun testClient(): YtMusicClient {
        val unsafeClass = Class.forName("sun.misc.Unsafe")
        val f = unsafeClass.getDeclaredField("theUnsafe").apply { isAccessible = true }
        val unsafe = f.get(null)
        val inst = unsafeClass.getMethod("allocateInstance", Class::class.java)
            .invoke(unsafe, YtMusicAuthStore::class.java) as YtMusicAuthStore
        val flow = MutableStateFlow(YtMusicSession())
        YtMusicAuthStore::class.java.getDeclaredField("_session").apply { isAccessible = true }.set(inst, flow)
        YtMusicAuthStore::class.java.getDeclaredField("session").apply { isAccessible = true }.set(inst, flow)
        return YtMusicClient(inst)
    }

    @Test
    fun `hideVideoSongs defaults to false in AppSettings`() {
        assertFalse(AppSettings().hideVideoSongs)
    }

    @Test
    fun `resolveAudioOnly swaps OMV video for ATV counterpart and hides standalone videos`() {
        val atvTrack = YtMusicItem(
            id = "atv11111111",
            title = "Song Audio",
            subtitle = "Artist",
            artist = "Artist",
            musicVideoType = YtMusicClient.MUSIC_VIDEO_TYPE_ATV
        )
        val omvWithCounterpart = YtMusicItem(
            id = "omv22222222",
            title = "Song Video",
            subtitle = "Artist",
            artist = "Artist",
            album = "Test Album",
            musicVideoType = "MUSIC_VIDEO_TYPE_OMV",
            counterpart = atvTrack
        )
        val ugcNoCounterpart = YtMusicItem(
            id = "ugc33333333",
            title = "Live Clip",
            subtitle = "Artist",
            artist = "Artist",
            musicVideoType = "MUSIC_VIDEO_TYPE_UGC"
        )
        val artistItem = YtMusicItem(
            id = "UC1234",
            title = "Artist",
            subtitle = "Artist",
            kind = YtMusicItemKind.ARTIST,
            browseId = "UC1234"
        )

        assertEquals("atv11111111", atvTrack.resolveAudioOnly(true)?.id)
        val swapped = omvWithCounterpart.resolveAudioOnly(true)
        assertNotNull(swapped)
        assertEquals("atv11111111", swapped?.id)
        assertEquals("Test Album", swapped?.album)
        assertNull(ugcNoCounterpart.resolveAudioOnly(true))
        assertEquals("UC1234", artistItem.resolveAudioOnly(true)?.id)
        assertEquals("ugc33333333", ugcNoCounterpart.resolveAudioOnly(false)?.id)
    }

    @Test
    fun `filterShelves and filterArtistPage remove video sections and preserve audio counterparts`() {
        val client = testClient()
        val atv = YtMusicItem(id = "atv1", title = "A", subtitle = "X", artist = "X", musicVideoType = YtMusicClient.MUSIC_VIDEO_TYPE_ATV)
        val omvNoCp = YtMusicItem(id = "omv1", title = "V1", subtitle = "X", artist = "X", musicVideoType = "MUSIC_VIDEO_TYPE_OMV")
        val omvWithCp = YtMusicItem(
            id = "omv2",
            title = "V2",
            subtitle = "X",
            artist = "X",
            musicVideoType = "MUSIC_VIDEO_TYPE_OMV",
            counterpart = YtMusicItem(id = "atv2", title = "A2", subtitle = "X", artist = "X", musicVideoType = YtMusicClient.MUSIC_VIDEO_TYPE_ATV)
        )
        val album = YtMusicItem(id = "MPRE1", title = "Album", subtitle = "2025", kind = YtMusicItemKind.ALBUM, browseId = "MPRE1")

        val shelves = listOf(
            YtMusicHomeShelf("Quick picks", listOf(atv, omvNoCp, omvWithCp), isSongList = true),
            YtMusicHomeShelf("Videos", listOf(omvNoCp), isSongList = true),
            YtMusicHomeShelf("Albums", listOf(album), isSongList = false)
        )

        val filtered = client.filterShelves(shelves, hideVideoSongs = true)
        assertEquals(2, filtered.size)
        assertEquals("Quick picks", filtered[0].title)
        assertEquals(listOf("atv1", "atv2"), filtered[0].items.map { it.id })
        assertEquals("Albums", filtered[1].title)

        val artistPage = YtMusicArtistPage(
            browseId = "UC1",
            name = "Artist",
            topSongs = listOf(atv, omvNoCp, omvWithCp),
            shelves = listOf(
                YtMusicArtistShelf("Albums", listOf(album), isSongList = false),
                YtMusicArtistShelf("Videos", listOf(omvWithCp), isSongList = true)
            )
        )
        val filteredArtist = client.filterArtistPage(artistPage, hideVideoSongs = true)
        assertEquals(listOf("atv1", "atv2"), filteredArtist.topSongs.map { it.id })
        assertEquals(1, filteredArtist.shelves.size)
        assertEquals("Albums", filteredArtist.shelves.first().title)
    }

    @Test
    fun `parseViewCount parses B M K and plain view and play counts`() {
        assertEquals(792_000_000L, YtMusicClient.parseViewCount("Song • Doja Cat & The Weeknd • 792.0M views"))
        assertEquals(1_200_000_000L, YtMusicClient.parseViewCount("1.2B plays"))
        assertEquals(450_000L, YtMusicClient.parseViewCount("450K views"))
        assertEquals(0L, YtMusicClient.parseViewCount("Song • Indie Artist • 3:12"))
    }

    @Test
    fun `parseSearchResponse preserves YouTube Music order filters Top Card sub-items and parses multi-artist col2 plays`() {
        val client = testClient()
        val songsJson = JSONObject().put(
            "contents",
            JSONObject().put(
                "musicShelfRenderer",
                JSONObject().put(
                    "title", JSONObject().put("runs", JSONArray().put(JSONObject().put("text", "Songs")))
                ).put(
                    "contents",
                    JSONArray()
                        .put(responsiveSongJson("vid_first", "You Right", "Doja Cat & The Weeknd", "Planet Her", "3:07", "792M plays"))
                        .put(responsiveSongJson("vid_second", "You Right (Extended)", "Doja Cat & The Weeknd", "Planet Her (Deluxe)", "4:07", "792M plays"))
                        .put(responsiveSongJson("vid_third", "Night Changes (Slowed)", "Chill Bill, Slowed Tunes & Twilight", "Night Changes", "4:32", "4.9K plays"))
                )
            )
        )
        val allJson = JSONObject().put(
            "contents",
            JSONObject().put(
                "sectionListRenderer",
                JSONObject().put(
                    "contents",
                    JSONArray()
                        .put(
                            JSONObject().put(
                                "musicCardShelfRenderer",
                                JSONObject()
                                    .put("title", JSONObject().put("runs", JSONArray().put(JSONObject().put("text", "You Right (Official Video)"))))
                                    .put("subtitle", JSONObject().put("runs", JSONArray().put(JSONObject().put("text", "Video • Doja Cat & The Weeknd • 422M views • 3:10"))))
                                    .put(
                                        "onTap",
                                        JSONObject().put(
                                            "watchEndpoint",
                                            JSONObject()
                                                .put("videoId", "JXgV1rXUoME")
                                                .put(
                                                    "watchEndpointMusicSupportedConfigs",
                                                    JSONObject().put(
                                                        "watchEndpointMusicConfig",
                                                        JSONObject().put("musicVideoType", "MUSIC_VIDEO_TYPE_OMV")
                                                    )
                                                )
                                        )
                                    )
                                    .put(
                                        "contents",
                                        JSONArray().put(
                                            responsiveSongJson("slowed_sub_item", "you right (slowed + reverb)", "Blissful Mind", "Single", "2:46", "22M views")
                                        )
                                    )
                            )
                        )
                )
            )
        )

        val unhidden = client.parseSearchResponse(
            filter = OnlineSearchFilter.ALL,
            resp = allJson,
            songsFilterResp = songsJson,
            hideVideoSongs = false
        )
        // Obsidian top-match picks higher-popularity ATV studio hit (792M) over lower-view video card (422M),
        // while keeping sub-card slowed items excluded and preserving col2 play counts + multi-artist formatting.
        assertEquals("vid_first", unhidden.topResult?.id)
        assertEquals("Doja Cat & The Weeknd", unhidden.topResult?.artist)
        assertEquals(listOf("vid_first", "vid_second", "vid_third"), unhidden.songs.map { it.id })
        assertTrue(unhidden.songs.none { it.id == "slowed_sub_item" })
        assertEquals("Doja Cat & The Weeknd", unhidden.songs[0].artist)
        assertEquals(792_000_000L, unhidden.songs[0].viewCount)
        assertEquals("Chill Bill, Slowed Tunes & Twilight", unhidden.songs[2].artist)

        val hidden = client.parseSearchResponse(
            filter = OnlineSearchFilter.ALL,
            resp = allJson,
            songsFilterResp = songsJson,
            hideVideoSongs = true
        )
        // With OMV Top Card hidden, topResult falls back cleanly to #1 official ATV song
        assertEquals("vid_first", hidden.topResult?.id)
        assertEquals("Doja Cat & The Weeknd", hidden.topResult?.artist)
    }

    @Test
    fun `four flagship search queries return well-known originals in top 3`() {
        val client = testClient()
        data class FlagshipCase(val query: String, val expectedTitle: String, val expectedArtists: List<String>, val id: String, val secondTitle: String, val secondId: String)
        val cases = listOf(
            FlagshipCase("blinding lights", "Blinding Lights", listOf("The Weeknd"), "J7p4bzqLvCw", "Blinding Lights (Slowed)", "slow_bl"),
            FlagshipCase("you right", "You Right", listOf("Doja Cat", "The Weeknd"), "fdrjPRnTYC0", "You Right (Extended)", "HEhRynvVA94"),
            FlagshipCase("night changes", "Night Changes", listOf("One Direction"), "8BiLurrzFRw", "Night Changes (Karaoke Version)", "kar_nc"),
            FlagshipCase("harleys in hawaii", "Harleys In Hawaii", listOf("Katy Perry"), "EO4_qL7GCHQ", "Harleys In Hawaii (Jazz)", "jazz_hh")
        )
        cases.forEach { tc ->
            val songsResp = JSONObject().put(
                "contents",
                JSONObject().put(
                    "musicShelfRenderer",
                    JSONObject().put(
                        "contents",
                        JSONArray()
                            .put(responsiveSongJson(tc.id, tc.expectedTitle, tc.expectedArtists.joinToString(" & "), tc.expectedTitle, "3:20", "900M plays"))
                            .put(responsiveSongJson(tc.secondId, tc.secondTitle, "Other Artist", tc.expectedTitle, "3:40", "10K plays"))
                    )
                )
            )
            val parsed = client.parseSearchResponse(
                filter = OnlineSearchFilter.SONGS,
                resp = songsResp,
                songsFilterResp = null,
                hideVideoSongs = false
            )
            val top3 = parsed.songs.take(3)
            val matched = top3.firstOrNull { item ->
                item.id == tc.id &&
                    item.title.equals(tc.expectedTitle, ignoreCase = true) &&
                    tc.expectedArtists.all { artist -> item.artist.contains(artist, ignoreCase = true) }
            }
            assertNotNull("Expected ${tc.expectedTitle} in top 3 for '${tc.query}', got ${top3.map { it.title + " by " + it.artist }}", matched)
        }
    }

    @Test
    fun `obsidian SearchRankingEngine demotes unsolicited covers and slowed versions below high-view official hits`() {
        val cover = YtMusicItem(
            id = "vid_cov",
            title = "Blinding Lights",
            subtitle = "Popsounds Division • 459K plays",
            artist = "Popsounds Division",
            album = "Pop Commute",
            durationSec = 200,
            kind = YtMusicItemKind.SONG,
            musicVideoType = YtMusicClient.MUSIC_VIDEO_TYPE_ATV,
            viewCount = 459_000L
        )
        val unrelated = YtMusicItem(
            id = "vid_starboy",
            title = "Starboy (feat. Daft Punk)",
            subtitle = "The Weeknd • Starboy • 4.2B plays",
            artist = "The Weeknd",
            album = "Starboy",
            albumId = "MPREb_starboy",
            durationSec = 231,
            kind = YtMusicItemKind.SONG,
            musicVideoType = YtMusicClient.MUSIC_VIDEO_TYPE_ATV,
            viewCount = 4_200_000_000L
        )
        val slowed = YtMusicItem(
            id = "vid_slowed",
            title = "Blinding Lights (Slowed + Reverb)",
            subtitle = "LoFi Guy • 20M plays",
            artist = "LoFi Guy",
            durationSec = 240,
            kind = YtMusicItemKind.SONG,
            musicVideoType = YtMusicClient.MUSIC_VIDEO_TYPE_ATV,
            viewCount = 20_000_000L
        )
        val official = YtMusicItem(
            id = "J7p4bzqLvCw",
            title = "Blinding Lights",
            subtitle = "The Weeknd • Blinding Lights • 3.7B plays",
            artist = "The Weeknd",
            album = "Blinding Lights",
            albumId = "MPREb_4U7yfKKFZLv",
            durationSec = 202,
            kind = YtMusicItemKind.SONG,
            musicVideoType = YtMusicClient.MUSIC_VIDEO_TYPE_ATV,
            viewCount = 3_700_000_000L
        )

        val ranked = SearchRankingEngine.rankSongs(listOf(cover, unrelated, slowed, official), "blinding lights")
        assertEquals("J7p4bzqLvCw", ranked.first().id)

        // Even if YT Music's Top Card returned a derivative or unrelated song, Obsidian's top-match resolver picks exact official hit
        val client = testClient()
        val intent = SearchRankingEngine.analyzeQuery("blinding lights")
        val resolved = client.selectObsidianTopMatch(
            query = "blinding lights",
            intent = intent,
            explicitTop = unrelated,
            rankedSongs = ranked,
            artists = emptyList(),
            albums = emptyList(),
            playlists = emptyList()
        )
        assertEquals("J7p4bzqLvCw", resolved?.id)
    }

    @Test
    fun `live search integration returns well-known originals in top 3 for all six queries`() = runBlocking {
        assumeTrue("Run with -DliveNetworkTests=true", java.lang.Boolean.getBoolean("liveNetworkTests"))
        val client = testClient()
        data class LiveCase(val query: String, val expectedTitle: String, val expectedArtists: List<String>)
        val cases = listOf(
            LiveCase("blinding lights", "Blinding Lights", listOf("The Weeknd")),
            LiveCase("you right", "You Right", listOf("Doja Cat", "The Weeknd")),
            LiveCase("night changes", "Night Changes", listOf("One Direction")),
            LiveCase("harleys in hawaii", "Harleys In Hawaii", listOf("Katy Perry")),
            LiveCase("ashke", "Ashke", listOf("Karan Aujla")),
            LiveCase("woman", "Woman", listOf("Doja Cat")),
            LiveCase("flashing lights", "Flashing Lights", listOf("Kanye West")),
            LiveCase("reflections", "Reflections", listOf("The Neighbourhood"))
        )
        cases.forEach { tc ->
            val allRes = client.search(tc.query, OnlineSearchFilter.ALL, hideVideoSongs = true)
            assertNotNull("Expected Top Result for '${tc.query}'", allRes.topResult)
            assertTrue(
                "Expected Top Result to match '${tc.expectedTitle}' for '${tc.query}', got '${allRes.topResult?.title} — ${allRes.topResult?.artist}'",
                allRes.topResult!!.title.contains(tc.expectedTitle, ignoreCase = true)
            )
            val allTop3 = allRes.songs.take(3)
            val allMatch = allTop3.any { item ->
                item.title.contains(tc.expectedTitle, ignoreCase = true) &&
                    tc.expectedArtists.all { a -> item.artist.contains(a, ignoreCase = true) }
            }
            assertTrue(
                "Expected '${tc.expectedTitle}' by ${tc.expectedArtists} in ALL top 3 for '${tc.query}', got ${allTop3.map { "${it.title} — ${it.artist}" }}",
                allMatch
            )

            val songsRes = client.search(tc.query, OnlineSearchFilter.SONGS, hideVideoSongs = false)
            val songsTop3 = songsRes.songs.take(3)
            val songsMatch = songsTop3.any { item ->
                item.title.contains(tc.expectedTitle, ignoreCase = true) &&
                    tc.expectedArtists.all { a -> item.artist.contains(a, ignoreCase = true) }
            }
            assertTrue(
                "Expected '${tc.expectedTitle}' by ${tc.expectedArtists} in SONGS top 3 for '${tc.query}', got ${songsTop3.map { "${it.title} — ${it.artist}" }}",
                songsMatch
            )
        }
    }

    private fun responsiveSongJson(
        videoId: String,
        title: String,
        artist: String,
        album: String,
        duration: String,
        plays: String
    ): JSONObject = JSONObject().put(
        "musicResponsiveListItemRenderer",
        JSONObject()
            .put(
                "flexColumns",
                JSONArray()
                    .put(
                        JSONObject().put(
                            "musicResponsiveListItemFlexColumnRenderer",
                            JSONObject().put("text", JSONObject().put("runs", JSONArray().put(JSONObject().put("text", title))))
                        )
                    )
                    .put(
                        JSONObject().put(
                            "musicResponsiveListItemFlexColumnRenderer",
                            JSONObject().put(
                                "text",
                                JSONObject().put(
                                    "runs",
                                    JSONArray()
                                        .put(JSONObject().put("text", artist))
                                        .put(JSONObject().put("text", " • "))
                                        .put(JSONObject().put("text", album))
                                        .put(JSONObject().put("text", " • "))
                                        .put(JSONObject().put("text", duration))
                                )
                            )
                        )
                    )
                    .put(
                        JSONObject().put(
                            "musicResponsiveListItemFlexColumnRenderer",
                            JSONObject().put("text", JSONObject().put("runs", JSONArray().put(JSONObject().put("text", plays))))
                        )
                    )
            )
            .put(
                "overlay",
                JSONObject().put(
                    "musicItemThumbnailOverlayRenderer",
                    JSONObject().put(
                        "content",
                        JSONObject().put(
                            "musicPlayButtonRenderer",
                            JSONObject().put(
                                "playNavigationEndpoint",
                                JSONObject().put(
                                    "watchEndpoint",
                                    JSONObject()
                                        .put("videoId", videoId)
                                        .put(
                                            "watchEndpointMusicSupportedConfigs",
                                            JSONObject().put(
                                                "watchEndpointMusicConfig",
                                                JSONObject().put("musicVideoType", YtMusicClient.MUSIC_VIDEO_TYPE_ATV)
                                            )
                                        )
                                )
                            )
                        )
                    )
                )
            )
    )
}
