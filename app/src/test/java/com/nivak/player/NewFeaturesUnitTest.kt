package com.nivak.player

import com.nivak.player.data.backup.BackupAndRestoreRepository
import com.nivak.player.data.backup.BackupCategory
import com.nivak.player.data.ytmusic.OnlineSearchFilter
import com.nivak.player.data.ytmusic.YouTubePlaylistImporter
import com.nivak.player.data.ytmusic.YtMusicClient
import com.nivak.player.data.ytmusic.YtMusicHomeShelf
import com.nivak.player.data.ytmusic.YtMusicItem
import com.nivak.player.data.ytmusic.YtMusicItemKind
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NewFeaturesUnitTest {

    @Test
    fun csvRoundTripHandlesCommasQuotesAndMultiline() {
        val original = listOf("PLAYLIST", "local_1", "Chill, \"Lo-Fi\" & More", "Line 1\nLine 2", "42")
        val encoded = BackupAndRestoreRepository.encodeCsvRow(original)
        val parsed = BackupAndRestoreRepository.parseCsvRecords(encoded)
        assertEquals(1, parsed.size)
        assertEquals(original, parsed.first())
    }

    @Test
    fun inspectBackupCsvDetectsCategoriesAndCounts() {
        val csv = buildString {
            appendLine("#NIVAK_BACKUP_V1,exported_at=1700000000000,app_version=1.2.3")
            appendLine("section,key,val1,val2,val3,val4,val5,val6,val7")
            appendLine("SETTING,theme_mode,STRING,DARK")
            appendLine("PLAYLIST,local_1,Favorites,,1234,false")
            appendLine("PLAYLIST_TRACK,local_1,vid1,Track One,Artist A,Album A,180000,,ytmusic://vid1")
            appendLine("LIKED_SONG,vid1,Track One,Artist A,Album A,,180,ytmusic://vid1")
            appendLine("ADDON,a1,Lossless Addon,https://example.com,true,HI_RES,true,false,1.0")
            appendLine("ONLINE_ARTIST,UC123,Artist A,Artist,")
        }
        val info = BackupAndRestoreRepository.inspectBackupCsv(csv)
        assertTrue(info.isValid)
        assertFalse(info.isStandalonePlaylistCsv)
        assertEquals(1700000000000L, info.exportedAtMs)
        assertEquals(
            setOf(
                BackupCategory.APP_SETTINGS,
                BackupCategory.PLAYLISTS,
                BackupCategory.LIKED_SONGS,
                BackupCategory.SOURCES_AND_ADDONS,
                BackupCategory.ONLINE_LIBRARY
            ),
            info.availableCategories
        )
        assertEquals(1, info.categoryCounts[BackupCategory.PLAYLISTS])
        assertEquals(1, info.categoryCounts[BackupCategory.LIKED_SONGS])
    }

    @Test
    fun inspectBackupCsvRecognizesStandalonePlaylistCsv() {
        val csv = "Title,Artist\nBlinding Lights,The Weeknd\nLevitating,Dua Lipa\n"
        val info = BackupAndRestoreRepository.inspectBackupCsv(csv)
        assertTrue(info.isValid)
        assertTrue(info.isStandalonePlaylistCsv)
        assertEquals(setOf(BackupCategory.PLAYLISTS), info.availableCategories)
        assertEquals(2, info.categoryCounts[BackupCategory.PLAYLISTS])
    }

    @Test
    fun youtubePlaylistLinkExtractsStandardAndCollaborativeInvites() {
        val standard = YouTubePlaylistImporter.extractPlaylistLink(
            "https://music.youtube.com/playlist?list=PLFgquLnL59alCl_2TQvOiD5Vgm1hCaGSI"
        )
        assertNotNull(standard)
        assertEquals("PLFgquLnL59alCl_2TQvOiD5Vgm1hCaGSI", standard!!.playlistId)
        assertEquals("VLPLFgquLnL59alCl_2TQvOiD5Vgm1hCaGSI", standard.browseId)
        assertFalse(standard.isCollaborativeInvite)

        val collab = YouTubePlaylistImporter.extractPlaylistLink(
            "https://music.youtube.com/playlist?list=PL1234567890ABCDEF&jct=kM9wXdRj2p8v_qL3sHBkTz"
        )
        assertNotNull(collab)
        assertTrue(collab!!.isCollaborativeInvite)
        assertEquals("kM9wXdRj2p8v_qL3sHBkTz", collab.joinToken)

        assertNull(YouTubePlaylistImporter.extractPlaylistLink("https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M"))
        assertNull(YouTubePlaylistImporter.extractPlaylistLink("not a link"))
    }

    @Test
    fun podcastGatingAndHumanDurationWorkCorrectly() {
        assertFalse(OnlineSearchFilter.PODCASTS in OnlineSearchFilter.availableFilters(podcastsEnabled = false))
        assertTrue(OnlineSearchFilter.PODCASTS in OnlineSearchFilter.availableFilters(podcastsEnabled = true))

        assertEquals(2 * 3600 + 43 * 60, YtMusicClient.parseHumanDurationSec("2 hr 43 min"))
        assertEquals(45 * 60, YtMusicClient.parseHumanDurationSec("45 min"))
        assertEquals(3910, YtMusicClient.parseHumanDurationSec("1:05:10"))

        val show = YtMusicItem(
            id = "MPSPP_123",
            browseId = "MPSPP_123",
            title = "Tech Podcast",
            subtitle = "Podcast",
            kind = YtMusicItemKind.PODCAST
        )
        val ep = YtMusicItem(
            id = "epVid123456",
            title = "Episode 1",
            subtitle = "Tech Podcast",
            kind = YtMusicItemKind.SONG,
            musicVideoType = YtMusicClient.MUSIC_VIDEO_TYPE_PODCAST_EPISODE
        )
        val music = YtMusicItem(
            id = "musVid12345",
            title = "Music Track",
            subtitle = "Artist",
            kind = YtMusicItemKind.SONG,
            musicVideoType = YtMusicClient.MUSIC_VIDEO_TYPE_ATV
        )
        val shelves = listOf(
            YtMusicHomeShelf("Podcasts", listOf(show, ep)),
            YtMusicHomeShelf("Quick picks", listOf(music, ep))
        )

        val disabled = YtMusicClient.filterShelvesStatic(shelves, hideVideoSongs = false, podcastsEnabled = false)
        assertEquals(1, disabled.size)
        assertEquals(listOf("musVid12345"), disabled.first().items.map { it.id })

        val enabled = YtMusicClient.filterShelvesStatic(shelves, hideVideoSongs = false, podcastsEnabled = true)
        assertEquals(2, enabled.size)
        assertEquals(listOf("MPSPP_123", "epVid123456"), enabled.first().items.map { it.id })
    }

    @Test
    fun collaborationPayloadsMatchInnertubeSchema() {
        val enableBody = YtMusicClient.buildCollaborationEditBody("VLPLabc123", enable = true, setPrivacyUnlisted = true)
        assertEquals("PLabc123", enableBody.getString("playlistId"))
        val actions = enableBody.getJSONArray("actions")
        assertEquals(2, actions.length())
        assertEquals("ACTION_SET_PLAYLIST_PRIVACY", actions.getJSONObject(0).getString("action"))
        assertEquals("UNLISTED", actions.getJSONObject(0).getString("playlistPrivacy"))
        assertEquals("ACTION_CREATE_COLLABORATION_INVITE_LINK", actions.getJSONObject(1).getString("action"))

        val disableBody = YtMusicClient.buildCollaborationEditBody("VLPLabc123", enable = false)
        assertEquals("ACTION_SET_CLOSED_TO_CONTRIBUTIONS", disableBody.getJSONArray("actions").getJSONObject(0).getString("action"))
        assertTrue(disableBody.getJSONArray("actions").getJSONObject(0).getBoolean("closedToContributions"))

        val joinBody = YtMusicClient.buildJoinCollaborationBody("VLPLabc123", "token123")
        assertEquals("PLabc123", joinBody.getString("playlistId"))
        val joinAction = joinBody.getJSONArray("actions").getJSONObject(0)
        assertEquals("ACTION_JOIN_COLLABORATION", joinAction.getString("action"))
        assertEquals("token123", joinAction.getString("joinCollaborationToken"))
    }

    @Test
    fun primaryPlaylistShelfIgnoresSuggestionsAndRelatedShelves() {
        val playlistShelf = JSONObject().put("contents", JSONArray().put(JSONObject().put("id", "actual1")))
        val suggestionsShelf = JSONObject()
            .put("title", JSONObject().put("runs", JSONArray().put(JSONObject().put("text", "Suggestions"))))
            .put("contents", JSONArray().put(JSONObject().put("id", "sug1")))
        val respWithPlaylistAndSuggestions = JSONObject().put(
            "contents",
            JSONObject().put(
                "twoColumnBrowseResultsRenderer",
                JSONObject().put(
                    "secondaryContents",
                    JSONObject().put(
                        "sectionListRenderer",
                        JSONObject()
                            .put(
                                "contents",
                                JSONArray()
                                    .put(JSONObject().put("musicShelfRenderer", suggestionsShelf))
                                    .put(JSONObject().put("musicPlaylistShelfRenderer", playlistShelf))
                            )
                            .put(
                                "continuations",
                                JSONArray().put(
                                    JSONObject().put("nextContinuationData", JSONObject().put("continuation", "sug_token"))
                                )
                            )
                    )
                )
            )
        )
        val picked = YtMusicClient.findPrimaryPlaylistShelf(respWithPlaylistAndSuggestions)
        assertNotNull(picked)
        assertEquals("actual1", picked!!.getJSONArray("contents").getJSONObject(0).getString("id"))

        val suggestionsOnlyResp = JSONObject().put(
            "contents",
            JSONObject().put("musicShelfRenderer", suggestionsShelf)
        )
        assertNull(YtMusicClient.findPrimaryPlaylistShelf(suggestionsOnlyResp))
    }
}
