package com.nivak.player

import com.nivak.player.data.repository.BaseImportedPlaylistStorage
import com.nivak.player.data.spotify.BitChordTrackMatcher
import com.nivak.player.data.spotify.ImportLanguagePreference
import com.nivak.player.data.spotify.SpotifyPlaylistImporter
import com.nivak.player.data.spotify.SpotifyTrackItem
import com.nivak.player.data.ytmusic.YtMusicAuthStore
import com.nivak.player.data.ytmusic.YtMusicClient
import com.nivak.player.data.ytmusic.YtMusicItem
import com.nivak.player.data.ytmusic.YtMusicItemKind
import com.nivak.player.data.ytmusic.YtMusicSession
import com.nivak.player.domain.search.FuzzySearchEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assume.assumeTrue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class SpotifyImporterTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun parsePlaylistId_handlesUrlsUrisAndRejectsInvalidLinks() {
        assertEquals(
            "37i9dQZF1DXcBWIGoYBM5M",
            SpotifyPlaylistImporter.parsePlaylistId("https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M?si=abc123")
        )
        assertEquals(
            "37i9dQZF1DXcBWIGoYBM5M",
            SpotifyPlaylistImporter.parsePlaylistId("https://open.spotify.com/intl-en/playlist/37i9dQZF1DXcBWIGoYBM5M")
        )
        assertEquals(
            "37i9dQZF1DXcBWIGoYBM5M",
            SpotifyPlaylistImporter.parsePlaylistId("https://open.spotify.com/embed/playlist/37i9dQZF1DXcBWIGoYBM5M")
        )
        assertEquals(
            "37i9dQZF1DXcBWIGoYBM5M",
            SpotifyPlaylistImporter.parsePlaylistId("spotify:playlist:37i9dQZF1DXcBWIGoYBM5M")
        )
        assertNull(SpotifyPlaylistImporter.parsePlaylistId("https://open.spotify.com/track/4cOdK2wGLETKBW3PvgPWqT"))
        assertNull(SpotifyPlaylistImporter.parsePlaylistId("not a link"))

        assertTrue(SpotifyPlaylistImporter.isValidPlaylistInput("https://spotify.link/XyZ123AbC"))
        assertTrue(SpotifyPlaylistImporter.isValidPlaylistInput("https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M"))
        assertFalse(SpotifyPlaylistImporter.isValidPlaylistInput("https://open.spotify.com/album/1234567890"))
    }

    @Test
    fun parseEmbedNextData_extractsAnonymousTokenAndTracks() {
        val html = """
            <html><head></head><body>
            <script id="__NEXT_DATA__" type="application/json">
            {
              "props": {
                "pageProps": {
                  "state": {
                    "settings": {
                      "session": {
                        "accessToken": "anon_tok_123",
                        "clientId": "cid_999"
                      }
                    },
                    "data": {
                      "entity": {
                        "name": "Late Night Drive",
                        "total": 142,
                        "coverArt": {
                          "sources": [
                            {"url": "https://i.scdn.co/small.jpg", "width": 64},
                            {"url": "https://i.scdn.co/large.jpg", "width": 640}
                          ]
                        },
                        "trackList": [
                          {"title": "Midnight City", "subtitle": "M83", "duration": 243000},
                          {"title": "Nightcall", "subtitle": "Kavinsky", "duration": 258000}
                        ]
                      }
                    }
                  }
                }
              }
            }
            </script>
            </body></html>
        """.trimIndent()

        val nextJson = SpotifyPlaylistImporter.extractNextDataJson(html)
        assertNotNull(nextJson)
        val parsed = SpotifyPlaylistImporter.parseEmbedNextData("37i9dQZF1DXcBWIGoYBM5M", nextJson!!)
        assertEquals("anon_tok_123", parsed.accessToken)
        assertEquals("cid_999", parsed.clientId)
        assertEquals("Late Night Drive", parsed.title)
        assertEquals("https://i.scdn.co/large.jpg", parsed.coverUrl)
        assertEquals(142, parsed.totalTracks)
        assertEquals(2, parsed.tracks.size)
        assertEquals("Midnight City", parsed.tracks[0].title)
        assertEquals(listOf("M83"), parsed.tracks[0].artists)
    }

    @Test
    fun parsePathfinderPlaylistResponse_extractsFullPageTracksAndNotFound() {
        val json = """
            {
              "data": {
                "playlistV2": {
                  "__typename": "Playlist",
                  "name": "South Beats",
                  "images": {
                    "items": [
                      {
                        "sources": [
                          {"url": "https://i.scdn.co/cover_300.jpg", "width": 300},
                          {"url": "https://i.scdn.co/cover_640.jpg", "width": 640}
                        ]
                      }
                    ]
                  },
                  "content": {
                    "totalCount": 120,
                    "items": [
                      {
                        "itemV2": {
                          "data": {
                            "__typename": "Track",
                            "name": "Arabic Kuthu",
                            "duration": {"totalMilliseconds": 280000},
                            "artists": {
                              "items": [
                                {"profile": {"name": "Anirudh Ravichander"}},
                                {"profile": {"name": "Jonita Gandhi"}}
                              ]
                            },
                            "albumOfTrack": {
                              "name": "Beast",
                              "coverArt": {
                                "sources": [{"url": "https://i.scdn.co/beast.jpg", "width": 640}]
                              }
                            }
                          }
                        }
                      }
                    ]
                  }
                }
              }
            }
        """.trimIndent()

        val outcome = SpotifyPlaylistImporter.parsePathfinderPlaylistResponse("pl1234567890", json)
        assertFalse(outcome.isNotFoundOrPrivate)
        assertFalse(outcome.isPersistedQueryNotFound)
        val data = outcome.data!!
        assertEquals("South Beats", data.title)
        assertEquals("https://i.scdn.co/cover_640.jpg", data.coverUrl)
        assertEquals(120, data.totalTracks)
        assertEquals(1, data.tracks.size)
        assertEquals("Arabic Kuthu", data.tracks[0].title)
        assertEquals(listOf("Anirudh Ravichander", "Jonita Gandhi"), data.tracks[0].artists)
        assertEquals("Beast", data.tracks[0].album)
        assertEquals(280000L, data.tracks[0].durationMs)

        val privateJson = """{"data":{"playlistV2":{"__typename":"NotFound"}}}"""
        val privateOutcome = SpotifyPlaylistImporter.parsePathfinderPlaylistResponse("pl1234567890", privateJson)
        assertTrue(privateOutcome.isNotFoundOrPrivate)
    }

    @Test
    fun pickBestYtMatch_prefersLanguageMatchesDurationAndRejectsCoversRemixes() {
        val track = SpotifyTrackItem(
            title = "Vennilave Vennilave",
            artists = listOf("A.R. Rahman", "Hariharan"),
            album = "Minsara Kanavu",
            durationMs = 310_000L
        )
        val remix = YtMusicItem(
            id = "vid_remix",
            title = "Vennilave Vennilave (Lo-Fi Remix)",
            subtitle = "DJ Cover Artist • 5:10",
            artist = "DJ Cover Artist",
            durationSec = 310,
            kind = YtMusicItemKind.SONG
        )
        val teluguVersion = YtMusicItem(
            id = "vid_te",
            title = "Vennela Vennela",
            subtitle = "A.R. Rahman • Merupu Kalalu (Telugu)",
            artist = "A.R. Rahman",
            album = "Merupu Kalalu Telugu",
            durationSec = 311,
            kind = YtMusicItemKind.SONG
        )
        val tamilOriginal = YtMusicItem(
            id = "vid_ta",
            title = "Vennilave Vennilave",
            subtitle = "A.R. Rahman, Hariharan • Minsara Kanavu Tamil",
            artist = "A.R. Rahman, Hariharan",
            album = "Minsara Kanavu Tamil",
            durationSec = 309,
            kind = YtMusicItemKind.SONG
        )

        val picked = SpotifyPlaylistImporter.pickBestYtMatch(
            track = track,
            candidates = listOf(remix, teluguVersion, tamilOriginal),
            langHint = "tamil",
            queriedWithLang = true
        )
        assertEquals("vid_ta", picked?.id)

        // When only a cover/remix exists for a clean original song, reject it rather than picking a mismatch
        val cleanTrack = SpotifyTrackItem(
            title = "Shape of You",
            artists = listOf("Ed Sheeran"),
            durationMs = 233_000L
        )
        val acousticCoverOnly = YtMusicItem(
            id = "vid_cover",
            title = "Shape of You (Acoustic Cover)",
            subtitle = "Random Singer",
            artist = "Random Singer",
            durationSec = 233,
            kind = YtMusicItemKind.SONG
        )
        assertNull(
            SpotifyPlaylistImporter.pickBestYtMatch(
                track = cleanTrack,
                candidates = listOf(acousticCoverOnly),
                langHint = null,
                queriedWithLang = false
            )
        )

        // Reject wrong-artist same-title tracks when runtime isn't an exact <=2s override, and >30s duration gaps
        val sameTitleWrongArtist = YtMusicItem(
            id = "vid_wrong_artist",
            title = "Shape of You",
            subtitle = "Unrelated Bedroom Singer",
            artist = "Unrelated Bedroom Singer",
            durationSec = 240,
            kind = YtMusicItemKind.SONG
        )
        val wrongDurationRightArtist = YtMusicItem(
            id = "vid_wrong_dur",
            title = "Shape of You",
            subtitle = "Ed Sheeran • 7:20",
            artist = "Ed Sheeran",
            durationSec = 440,
            kind = YtMusicItemKind.SONG
        )
        assertNull(
            SpotifyPlaylistImporter.pickBestYtMatch(
                track = cleanTrack,
                candidates = listOf(sameTitleWrongArtist, wrongDurationRightArtist),
                langHint = null,
                queriedWithLang = false
            )
        )

        // BitChord TrackMatcher accepts film packaging "(From ...)" and partial duet credits ("Atif Aslam" in "Atif Aslam, Tulsi Kumar")
        val filmSpotifyTrack = SpotifyTrackItem(
            title = "Paniyon Sa (From \"Satyamev Jayate\")",
            artists = listOf("Atif Aslam"),
            album = "Satyamev Jayate",
            durationMs = 237_000L
        )
        val duetYtHit = YtMusicItem(
            id = "vid_paniyon",
            title = "Paniyon Sa",
            subtitle = "Atif Aslam, Tulsi Kumar • 3:56",
            artist = "Atif Aslam, Tulsi Kumar",
            album = "Satyamev Jayate",
            durationSec = 236,
            kind = YtMusicItemKind.SONG,
            musicVideoType = YtMusicClient.MUSIC_VIDEO_TYPE_ATV
        )
        assertEquals(
            "vid_paniyon",
            BitChordTrackMatcher.best(
                listOf(duetYtHit),
                BitChordTrackMatcher.Target(
                    title = filmSpotifyTrack.title,
                    artist = filmSpotifyTrack.artistSummary,
                    durationSec = 237,
                    album = filmSpotifyTrack.album
                )
            )?.id
        )
    }

    @Test
    fun baseImportedPlaylistStorage_persistsReloadsAndRemovesTracksInOrder() = runTest {
        val file = File(tempFolder.root, "imported_playlists.json")
        val storage = BaseImportedPlaylistStorage(file)

        val tracks = listOf(
            YtMusicItem(
                id = "yt_1",
                title = "Track One",
                subtitle = "Artist A",
                artist = "Artist A",
                album = "Album A",
                durationSec = 200,
                artworkUrl = "https://img.example/1.jpg"
            ),
            YtMusicItem(
                id = "yt_2",
                title = "Track Two",
                subtitle = "Artist B",
                artist = "Artist B",
                album = "Album B",
                durationSec = 215,
                artworkUrl = "https://img.example/2.jpg"
            )
        )

        val pid = storage.saveImportedPlaylist("Road Trip", "https://img.example/cover.jpg", tracks)
        assertTrue(storage.isImportedPlaylist(pid))

        // Reload from fresh instance reading disk JSON
        val reloaded = BaseImportedPlaylistStorage(file)
        val playlists = reloaded.playlistsFlow.first()
        assertEquals(1, playlists.size)
        assertEquals("Road Trip", playlists[0].name)
        assertEquals(2, playlists[0].songCount)

        val loadedSongs = reloaded.observeSongsForPlaylist(pid).first()
        assertEquals(listOf("Track One", "Track Two"), loadedSongs.map { it.title })

        reloaded.removeSongFromPlaylist(pid, loadedSongs[0].id)
        val afterRemove = reloaded.observeSongsForPlaylist(pid).first()
        assertEquals(listOf("Track Two"), afterRemove.map { it.title })

        reloaded.deletePlaylist(pid)
        assertTrue(reloaded.playlistsFlow.first().isEmpty())
    }

    @Test
    fun fuzzySearchEngine_preservesHindiAndPunjabiCombiningMarks() {
        assertEquals("तेरे वास्ते", FuzzySearchEngine.normalize("तेरे वास्ते!"))
        assertEquals("ਲਾਹੌਰ ਗੁਰੂ ਰੰਧਾਵਾ", FuzzySearchEngine.normalize("ਲਾਹੌਰ - ਗੁਰੂ ਰੰਧਾਵਾ"))
        assertEquals("केसरिया तेरा इश्क़", FuzzySearchEngine.normalize("केसरिया (तेरा इश्क़)"))
    }

    @Test
    fun pathfinderAndEmbedParsers_extractExplicitFlagAndArtists() {
        val pathfinderJson = """
            {
              "data": {
                "playlistV2": {
                  "__typename": "Playlist",
                  "name": "Desi Mix",
                  "content": {
                    "totalCount": 1,
                    "items": [
                      {
                        "itemV2": {
                          "data": {
                            "__typename": "Track",
                            "name": "Brown Munde (feat. Gurinder Gill)",
                            "contentRating": {"label": "EXPLICIT"},
                            "duration": {"totalMilliseconds": 254000},
                            "artists": {
                              "items": [
                                {"profile": {"name": "AP Dhillon"}},
                                {"profile": {"name": "Gurinder Gill"}},
                                {"profile": {"name": "Shinda Kahlon"}}
                              ]
                            },
                            "albumOfTrack": {
                              "name": "Not By Chance",
                              "coverArt": {"sources": [{"url": "https://i.scdn.co/bm.jpg", "width": 640}]}
                            }
                          }
                        }
                      }
                    ]
                  }
                }
              }
            }
        """.trimIndent()
        val res = SpotifyPlaylistImporter.parsePathfinderPlaylistResponse("pl_test", pathfinderJson)
        val t = res.data!!.tracks.single()
        assertTrue(t.isExplicit)
        assertEquals(listOf("AP Dhillon", "Gurinder Gill", "Shinda Kahlon"), t.artists)
        assertEquals("Not By Chance", t.album)
        assertEquals(254000L, t.durationMs)
    }

    @Test
    fun scoreAndRankYtMatches_scoresExplicitAlbumHindiAndReturnsCandidatesWhenUnsure() {
        val hindiTrack = SpotifyTrackItem(
            title = "तेरे वास्ते",
            artists = listOf("Varun Jain", "Sachin-Jigar"),
            album = "Zara Hatke Zara Bachke",
            durationMs = 189_000L,
            isExplicit = false
        )
        val wrongCover = YtMusicItem(
            id = "vid_cov",
            title = "तेरे वास्ते (Slowed + Reverb Lofi)",
            subtitle = "Lofi Studio",
            artist = "Lofi Studio",
            durationSec = 220,
            kind = YtMusicItemKind.SONG
        )
        val exactHindi = YtMusicItem(
            id = "vid_hi",
            title = "तेरे वास्ते",
            subtitle = "Varun Jain, Sachin-Jigar • Zara Hatke Zara Bachke",
            artist = "Varun Jain, Sachin-Jigar",
            album = "Zara Hatke Zara Bachke",
            durationSec = 190,
            kind = YtMusicItemKind.SONG
        )
        val hindiOutcome = SpotifyPlaylistImporter.scoreAndRankYtMatches(
            track = hindiTrack,
            candidates = listOf(wrongCover, exactHindi),
            langHint = "hindi",
            queriedWithLang = true
        )
        assertEquals("vid_hi", hindiOutcome.matched?.id)

        // When uncertain (e.g. only cover/live versions exist), matched is null AND top candidates are still returned for selection
        val unsureTrack = SpotifyTrackItem(
            title = "Obsessed",
            artists = listOf("Riar Saab"),
            durationMs = 190_000L
        )
        val liveCand = YtMusicItem(
            id = "vid_live",
            title = "Obsessed (Live Version)",
            subtitle = "Riar Saab",
            artist = "Riar Saab",
            durationSec = 192,
            kind = YtMusicItemKind.SONG
        )
        val karaokeCand = YtMusicItem(
            id = "vid_karaoke",
            title = "Obsessed (Karaoke)",
            subtitle = "Karaoke Tracks",
            artist = "Karaoke Tracks",
            durationSec = 190,
            kind = YtMusicItemKind.SONG
        )
        val unsureOutcome = SpotifyPlaylistImporter.scoreAndRankYtMatches(
            track = unsureTrack,
            candidates = listOf(liveCand, karaokeCand),
            langHint = null,
            queriedWithLang = false
        )
        assertNull(unsureOutcome.matched)
        assertFalse(unsureOutcome.candidates.isEmpty())
        assertEquals("vid_live", unsureOutcome.candidates.first().id)
    }

    @Test
    fun scoreAndRankYtMatches_followsBitChordTrackMatcherRulesAndScoresCorrectly() {
        val spTrack = SpotifyTrackItem(
            title = "You Right (Album Version)",
            artists = listOf("Doja Cat", "The Weeknd"),
            album = "Planet Her",
            durationMs = 186_000L
        )
        val severeDurationMismatch = YtMusicItem(
            id = "vid_dur_off",
            title = "You Right",
            subtitle = "Doja Cat, The Weeknd • Planet Her",
            artist = "Doja Cat, The Weeknd",
            album = "Planet Her",
            durationSec = 260, // 74s off (>30s BitChord limit)
            kind = YtMusicItemKind.SONG,
            musicVideoType = "MUSIC_VIDEO_TYPE_ATV"
        )
        val partialCreditDuet = YtMusicItem(
            id = "vid_partial_artist",
            title = "You Right",
            subtitle = "Doja Cat • Planet Her",
            artist = "Doja Cat",
            album = "Planet Her",
            durationSec = 186,
            kind = YtMusicItemKind.SONG,
            musicVideoType = "MUSIC_VIDEO_TYPE_ATV"
        )
        val remixCandidate = YtMusicItem(
            id = "vid_remix_block",
            title = "You Right Remix",
            subtitle = "Doja Cat, The Weeknd",
            artist = "Doja Cat, The Weeknd",
            durationSec = 186,
            kind = YtMusicItemKind.SONG
        )
        val fullExactCreditMatch = YtMusicItem(
            id = "vid_exact",
            title = "You Right",
            subtitle = "Doja Cat, The Weeknd • Planet Her",
            artist = "Doja Cat, The Weeknd",
            album = "Planet Her",
            durationSec = 187, // 1s diff + exact credit + album
            kind = YtMusicItemKind.SONG,
            musicVideoType = "MUSIC_VIDEO_TYPE_ATV"
        )

        // Exact credit match beats partial credit match, and remix/severe duration miss are excluded
        val outcome = SpotifyPlaylistImporter.scoreAndRankYtMatches(
            track = spTrack,
            candidates = listOf(severeDurationMismatch, remixCandidate, partialCreditDuet, fullExactCreditMatch),
            langHint = null,
            queriedWithLang = false
        )
        assertEquals("vid_exact", outcome.matched?.id)

        // Even with fallback off, genuine partial duet credit still matches (no false 90%-Jaccard rejection!)
        val duetOutcome = SpotifyPlaylistImporter.scoreAndRankYtMatches(
            track = spTrack,
            candidates = listOf(severeDurationMismatch, remixCandidate, partialCreditDuet),
            langHint = null,
            queriedWithLang = false,
            allowFirstHitFallback = false
        )
        assertEquals("vid_partial_artist", duetOutcome.matched?.id)
    }

    @Test
    fun scoreAndRankYtMatches_rejectsTributeCoversSlowedSpeedUpAndLiveVariants() {
        val spTrack = SpotifyTrackItem(
            title = "Night Changes",
            artists = listOf("One Direction"),
            album = "FOUR (Deluxe)",
            durationMs = 227_000L
        )
        val karaokeTribute = YtMusicItem(
            id = "vid_tribute",
            title = "Night Changes (Originally Performed by One Direction)",
            subtitle = "Karaoke SESH • 3:47",
            artist = "Karaoke SESH",
            album = "Night Changes (Karaoke Versions)",
            durationSec = 227,
            kind = YtMusicItemKind.SONG,
            musicVideoType = YtMusicClient.MUSIC_VIDEO_TYPE_ATV
        )
        val slowedCover = YtMusicItem(
            id = "vid_slow",
            title = "Night Changes (Slowed)",
            subtitle = "One Direction Cover • 4:32",
            artist = "Chill Bill",
            album = "Night Changes",
            durationSec = 272,
            kind = YtMusicItemKind.SONG,
            musicVideoType = YtMusicClient.MUSIC_VIDEO_TYPE_ATV
        )
        val speedUp = YtMusicItem(
            id = "vid_speed",
            title = "Night Changes (Speed Up)",
            subtitle = "One Direction • 3:47",
            artist = "One Direction",
            album = "Night Changes",
            durationSec = 227,
            kind = YtMusicItemKind.SONG,
            musicVideoType = YtMusicClient.MUSIC_VIDEO_TYPE_ATV
        )
        val liveStage = YtMusicItem(
            id = "vid_live",
            title = "Night Changes (Live)",
            subtitle = "One Direction • 3:47",
            artist = "One Direction",
            album = "Live Tour",
            durationSec = 227,
            kind = YtMusicItemKind.SONG,
            musicVideoType = YtMusicClient.MUSIC_VIDEO_TYPE_ATV
        )
        // Even with exact duration & cover mentioning artist in subtitle, uncertain/variant songs must NEVER auto-add
        val blockedOutcome = SpotifyPlaylistImporter.scoreAndRankYtMatches(
            track = spTrack,
            candidates = listOf(karaokeTribute, slowedCover, speedUp, liveStage),
            langHint = null,
            queriedWithLang = false
        )
        assertNull(blockedOutcome.matched)
        assertTrue(blockedOutcome.candidates.isNotEmpty())
    }

    @Test
    fun liveSpotifyMatcherAndPlaylistFetchWorkEndToEnd() = runBlocking {
        assumeTrue("Run with -DliveNetworkTests=true", java.lang.Boolean.getBoolean("liveNetworkTests"))
        val unsafeClass = Class.forName("sun.misc.Unsafe")
        val f = unsafeClass.getDeclaredField("theUnsafe").apply { isAccessible = true }
        val unsafe = f.get(null)
        val authStore = unsafeClass.getMethod("allocateInstance", Class::class.java)
            .invoke(unsafe, YtMusicAuthStore::class.java) as YtMusicAuthStore
        val flow = MutableStateFlow(YtMusicSession())
        YtMusicAuthStore::class.java.getDeclaredField("_session").apply { isAccessible = true }.set(authStore, flow)
        YtMusicAuthStore::class.java.getDeclaredField("session").apply { isAccessible = true }.set(authStore, flow)
        val importer = SpotifyPlaylistImporter(YtMusicClient(authStore))

        val playlist = importer.fetchPublicPlaylist("https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M")
        assertTrue("Expected fetched tracks from Spotify playlist, got ${playlist.tracks.size}", playlist.tracks.isNotEmpty())

        val checks = listOf(
            SpotifyTrackItem("Blinding Lights", listOf("The Weeknd"), "After Hours", 200_000L),
            SpotifyTrackItem("You Right", listOf("Doja Cat", "The Weeknd"), "Planet Her", 186_000L),
            SpotifyTrackItem("Night Changes", listOf("One Direction"), "FOUR (Deluxe)", 227_000L),
            SpotifyTrackItem("Harleys In Hawaii", listOf("Katy Perry"), "Smile", 186_000L)
        )
        checks.forEach { sp ->
            val outcome = importer.matchTrackWithCandidates(
                track = sp,
                languagePref = ImportLanguagePreference.NO_PREFERENCE,
                manualLanguage = "",
                allowVideos = false
            )
            assertNotNull("Expected match for ${sp.title}, got candidates=${outcome.candidates.map { "${it.title} / ${it.artist} / ${it.durationSec}s" }}", outcome.matched)
            assertEquals(sp.title.lowercase(), outcome.matched!!.title.lowercase())
        }
    }
}
