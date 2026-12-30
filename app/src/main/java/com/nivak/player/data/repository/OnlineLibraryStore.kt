package com.nivak.player.data.repository

import android.content.Context
import com.nivak.player.data.ytmusic.YtMusicItem
import com.nivak.player.data.ytmusic.YtMusicItemKind
import com.nivak.player.domain.model.ArtistGrouping
import com.nivak.player.domain.search.FuzzySearchEngine
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

data class LibraryPlayStat(
    val playCount: Int = 0,
    val lastPlayedAtMs: Long = 0L
)

data class SpotifySavedPlaylistRecord(
    val id: String,
    val name: String,
    val ownerName: String = "",
    val trackCount: Int = 0,
    val artworkUrl: String? = null,
    val ytBrowseId: String? = null,
    val createdAtMs: Long = System.currentTimeMillis()
)

data class OnlineLibrarySnapshot(
    val onlineLikedSongs: List<YtMusicItem> = emptyList(),
    val spotifyLikedSongs: List<YtMusicItem> = emptyList(),
    val ytLibraryAlbums: List<YtMusicItem> = emptyList(),
    val ytSubscribedArtists: List<YtMusicItem> = emptyList(),
    val localSubscribedArtists: List<YtMusicItem> = emptyList(),
    val spotifyPlaylists: List<SpotifySavedPlaylistRecord> = emptyList(),
    val playlistStats: Map<String, LibraryPlayStat> = emptyMap(),
    val artistStats: Map<String, LibraryPlayStat> = emptyMap(),
    val hiddenOnlineAlbumKeys: Set<String> = emptySet(),
    val hiddenOnlineArtistKeys: Set<String> = emptySet(),
    val preferredModeName: String = "ONLINE"
)

/**
 * Thread-safe, disk-cached store backing Nivak's redesigned Online/Local Library:
 *  - Persists Nivak online likes & artist subscriptions
 *  - Caches YT Music library albums & subscribed artists for instant tab switches
 *  - Caches optional Spotify liked tracks & Spotify-imported/saved playlists
 *  - Records playlist & artist play frequency and recency across both local and online sessions
 */
@Singleton
class OnlineLibraryStore @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val file: File by lazy { File(context.filesDir, "online_library_store.json") }
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _snapshot = MutableStateFlow(OnlineLibrarySnapshot())
    val snapshot: StateFlow<OnlineLibrarySnapshot> = _snapshot.asStateFlow()

    init {
        ioScope.launch {
            val loaded = loadFromDisk()
            if (loaded != OnlineLibrarySnapshot()) {
                _snapshot.update { current ->
                    // Merge any in-memory updates accumulated during cold launch
                    OnlineLibrarySnapshot(
                        onlineLikedSongs = (current.onlineLikedSongs + loaded.onlineLikedSongs).distinctBy { it.id },
                        spotifyLikedSongs = current.spotifyLikedSongs.ifEmpty { loaded.spotifyLikedSongs },
                        ytLibraryAlbums = current.ytLibraryAlbums.ifEmpty { loaded.ytLibraryAlbums },
                        ytSubscribedArtists = current.ytSubscribedArtists.ifEmpty { loaded.ytSubscribedArtists },
                        localSubscribedArtists = (current.localSubscribedArtists + loaded.localSubscribedArtists)
                            .distinctBy { ArtistGrouping.normalizeKey(it.title) },
                        spotifyPlaylists = (current.spotifyPlaylists + loaded.spotifyPlaylists).distinctBy { it.id },
                        playlistStats = loaded.playlistStats + current.playlistStats,
                        artistStats = loaded.artistStats + current.artistStats,
                        hiddenOnlineAlbumKeys = current.hiddenOnlineAlbumKeys + loaded.hiddenOnlineAlbumKeys,
                        hiddenOnlineArtistKeys = current.hiddenOnlineArtistKeys + loaded.hiddenOnlineArtistKeys,
                        preferredModeName = current.preferredModeName.ifBlank { loaded.preferredModeName }
                    )
                }
            }
        }
    }

    fun setPreferredMode(modeName: String) {
        updateAndPersist { it.copy(preferredModeName = modeName) }
    }

    fun recordOnlineLike(item: YtMusicItem, liked: Boolean) {
        updateAndPersist { cur ->
            val clean = cur.onlineLikedSongs.filterNot {
                it.id == item.id ||
                    trackDedupeKey(it.title, it.artist) == trackDedupeKey(item.title, item.artist)
            }
            val next = if (liked) listOf(item) + clean else clean
            cur.copy(onlineLikedSongs = next)
        }
    }

    fun recordPlaylistPlay(playlistKey: String) {
        if (playlistKey.isBlank()) return
        val now = System.currentTimeMillis()
        updateAndPersist { cur ->
            val prev = cur.playlistStats[playlistKey] ?: LibraryPlayStat()
            cur.copy(
                playlistStats = cur.playlistStats + (
                    playlistKey to LibraryPlayStat(
                        playCount = prev.playCount + 1,
                        lastPlayedAtMs = now
                    )
                )
            )
        }
    }

    /** Marks a playlist as having just received a newly added/updated song so it moves first in Library. */
    fun recordPlaylistUpdated(playlistKey: String) {
        if (playlistKey.isBlank()) return
        val now = System.currentTimeMillis()
        updateAndPersist { cur ->
            val prev = cur.playlistStats[playlistKey] ?: LibraryPlayStat()
            cur.copy(
                playlistStats = cur.playlistStats + (
                    playlistKey to LibraryPlayStat(
                        playCount = prev.playCount,
                        lastPlayedAtMs = maxOf(prev.lastPlayedAtMs, now)
                    )
                )
            )
        }
    }

    fun recordArtistPlay(artistName: String) {
        val key = ArtistGrouping.normalizeKey(ArtistGrouping.stripFeaturedCredits(artistName))
        if (key.isBlank() || key == "unknown artist") return
        val now = System.currentTimeMillis()
        updateAndPersist { cur ->
            val prev = cur.artistStats[key] ?: LibraryPlayStat()
            cur.copy(
                artistStats = cur.artistStats + (
                    key to LibraryPlayStat(
                        playCount = prev.playCount + 1,
                        lastPlayedAtMs = now
                    )
                )
            )
        }
    }

    fun toggleArtistSubscription(artist: YtMusicItem, subscribed: Boolean) {
        val norm = ArtistGrouping.normalizeKey(artist.title)
        if (norm.isBlank()) return
        updateAndPersist { cur ->
            val nextLocal = if (subscribed) {
                val clean = cur.localSubscribedArtists.filterNot {
                    ArtistGrouping.normalizeKey(it.title) == norm ||
                        (!artist.browseId.isNullOrBlank() && it.browseId == artist.browseId)
                }
                listOf(artist.copy(kind = YtMusicItemKind.ARTIST)) + clean
            } else {
                cur.localSubscribedArtists.filterNot {
                    ArtistGrouping.normalizeKey(it.title) == norm ||
                        (!artist.browseId.isNullOrBlank() && it.browseId == artist.browseId)
                }
            }
            val nextYt = if (subscribed) {
                cur.ytSubscribedArtists
            } else {
                cur.ytSubscribedArtists.filterNot {
                    ArtistGrouping.normalizeKey(it.title) == norm ||
                        (!artist.browseId.isNullOrBlank() && it.browseId == artist.browseId)
                }
            }
            cur.copy(
                localSubscribedArtists = nextLocal,
                ytSubscribedArtists = nextYt,
                hiddenOnlineArtistKeys = if (subscribed) cur.hiddenOnlineArtistKeys - norm else cur.hiddenOnlineArtistKeys
            )
        }
    }

    fun hideOnlineAlbum(albumKey: String) {
        val clean = albumKey.trim().lowercase()
        if (clean.isBlank()) return
        updateAndPersist { cur ->
            cur.copy(hiddenOnlineAlbumKeys = cur.hiddenOnlineAlbumKeys + clean)
        }
    }

    fun isAlbumSaved(browseId: String, title: String, artist: String): Boolean {
        val cleanId = browseId.trim().lowercase()
        val normTitle = FuzzySearchEngine.normalize(title)
        val normArtist = FuzzySearchEngine.normalize(artist)
        return _snapshot.value.ytLibraryAlbums.any { alb ->
            val albId = (alb.browseId ?: alb.id).trim().lowercase()
            (cleanId.isNotBlank() && albId == cleanId) ||
                (normTitle.isNotBlank() &&
                    FuzzySearchEngine.normalize(alb.title) == normTitle &&
                    (normArtist.isBlank() || FuzzySearchEngine.normalize(alb.artist) == normArtist))
        }
    }

    fun setAlbumSaved(album: YtMusicItem, saved: Boolean) {
        val cleanId = (album.browseId ?: album.id).trim().lowercase()
        val normTitle = FuzzySearchEngine.normalize(album.title)
        val normArtist = FuzzySearchEngine.normalize(album.artist)
        val onlineKey = "$normTitle::$normArtist"
        val titleOnlyKey = "$normTitle::"
        val stableKeyLower = "yt_alb_${album.browseId ?: album.id}".lowercase()
        updateAndPersist { cur ->
            val filtered = cur.ytLibraryAlbums.filterNot { alb ->
                val albId = (alb.browseId ?: alb.id).trim().lowercase()
                (cleanId.isNotBlank() && albId == cleanId) ||
                    (normTitle.isNotBlank() &&
                        FuzzySearchEngine.normalize(alb.title) == normTitle &&
                        (normArtist.isBlank() || FuzzySearchEngine.normalize(alb.artist) == normArtist))
            }
            if (saved) {
                cur.copy(
                    ytLibraryAlbums = listOf(album) + filtered,
                    hiddenOnlineAlbumKeys = cur.hiddenOnlineAlbumKeys - onlineKey - titleOnlyKey - stableKeyLower
                )
            } else {
                cur.copy(
                    ytLibraryAlbums = filtered,
                    hiddenOnlineAlbumKeys = cur.hiddenOnlineAlbumKeys
                )
            }
        }
    }

    fun removeOnlineArtist(artistKey: String, browseId: String? = null) {
        val norm = ArtistGrouping.normalizeKey(artistKey).ifBlank { artistKey.trim().lowercase() }
        if (norm.isBlank()) return
        updateAndPersist { cur ->
            val nextLocal = cur.localSubscribedArtists.filterNot {
                ArtistGrouping.normalizeKey(it.title) == norm ||
                    (!browseId.isNullOrBlank() && it.browseId == browseId)
            }
            val nextYt = cur.ytSubscribedArtists.filterNot {
                ArtistGrouping.normalizeKey(it.title) == norm ||
                    (!browseId.isNullOrBlank() && it.browseId == browseId)
            }
            cur.copy(
                localSubscribedArtists = nextLocal,
                ytSubscribedArtists = nextYt,
                hiddenOnlineArtistKeys = cur.hiddenOnlineArtistKeys + norm
            )
        }
    }

    fun isArtistSubscribed(browseId: String?, name: String): Boolean {
        val cur = _snapshot.value
        val norm = ArtistGrouping.normalizeKey(name)
        val combined = cur.localSubscribedArtists + cur.ytSubscribedArtists
        return combined.any {
            (!browseId.isNullOrBlank() && (it.browseId == browseId || it.id == browseId)) ||
                (norm.isNotBlank() && ArtistGrouping.normalizeKey(it.title) == norm)
        }
    }

    fun markYtPlaylistAsSpotifyImported(
        browseId: String,
        name: String,
        artworkUrl: String?,
        trackCount: Int
    ) {
        if (browseId.isBlank()) return
        val cleanId = browseId.removePrefix("VL")
        val normalizedBrowse = if (browseId.startsWith("VL")) browseId else "VL$cleanId"
        val rec = SpotifySavedPlaylistRecord(
            id = "yt_sp_$cleanId",
            name = name,
            ownerName = "Spotify → YT Music",
            trackCount = trackCount,
            artworkUrl = artworkUrl,
            ytBrowseId = normalizedBrowse,
            createdAtMs = System.currentTimeMillis()
        )
        updateAndPersist { cur ->
            val filtered = cur.spotifyPlaylists.filterNot { it.id == rec.id || it.ytBrowseId == normalizedBrowse }
            cur.copy(spotifyPlaylists = listOf(rec) + filtered)
        }
    }

    fun updateYtLibraryCache(
        albums: List<YtMusicItem>,
        subscribedArtists: List<YtMusicItem>
    ) {
        updateAndPersist { cur ->
            cur.copy(
                ytLibraryAlbums = albums.ifEmpty { cur.ytLibraryAlbums },
                ytSubscribedArtists = subscribedArtists.ifEmpty { cur.ytSubscribedArtists }
            )
        }
    }

    fun updateSpotifyLibraryCache(
        likedTracks: List<YtMusicItem>,
        playlists: List<SpotifySavedPlaylistRecord>
    ) {
        updateAndPersist { cur ->
            // Preserve Spotify -> YT Music import markers alongside user's Spotify saved playlists
            val ytImported = cur.spotifyPlaylists.filter { !it.ytBrowseId.isNullOrBlank() }
            val mergedPlaylists = (ytImported + playlists).distinctBy { it.id }
            cur.copy(
                spotifyLikedSongs = likedTracks.ifEmpty { cur.spotifyLikedSongs },
                spotifyPlaylists = mergedPlaylists
            )
        }
    }

    fun clearYtSessionData() {
        updateAndPersist { cur ->
            cur.copy(
                ytLibraryAlbums = emptyList(),
                ytSubscribedArtists = emptyList()
            )
        }
    }

    fun removeSpotifyPlaylistRecord(idOrBrowseId: String) {
        val clean = idOrBrowseId.trim().removePrefix("VL").removePrefix("spotify_pl_").removePrefix("sp_")
        if (clean.isBlank()) return
        updateAndPersist { cur ->
            cur.copy(
                spotifyPlaylists = cur.spotifyPlaylists.filterNot { rec ->
                    val rId = rec.id.removePrefix("sp_").removePrefix("yt_sp_")
                    val rBrowse = rec.ytBrowseId?.removePrefix("VL").orEmpty()
                    rId == clean || rec.id == idOrBrowseId || rBrowse == clean
                }
            )
        }
    }

    fun mergeRestoredOnlineLibrary(
        artists: List<YtMusicItem>,
        albums: List<YtMusicItem>,
        playlistStats: Map<String, LibraryPlayStat>
    ) {
        if (artists.isEmpty() && albums.isEmpty() && playlistStats.isEmpty()) return
        updateAndPersist { cur ->
            val mergedArtists = (cur.localSubscribedArtists + artists)
                .distinctBy { (it.browseId ?: ArtistGrouping.normalizeKey(it.title)).lowercase() }
            val mergedAlbums = (cur.ytLibraryAlbums + albums)
                .distinctBy { (it.browseId ?: it.id).lowercase() }
            val mergedStats = cur.playlistStats.toMutableMap()
            playlistStats.forEach { (k, v) ->
                val prev = mergedStats[k]
                mergedStats[k] = if (prev == null) v else LibraryPlayStat(
                    playCount = maxOf(prev.playCount, v.playCount),
                    lastPlayedAtMs = maxOf(prev.lastPlayedAtMs, v.lastPlayedAtMs)
                )
            }
            cur.copy(
                localSubscribedArtists = mergedArtists,
                ytLibraryAlbums = mergedAlbums,
                playlistStats = mergedStats
            )
        }
    }

    private fun updateAndPersist(transform: (OnlineLibrarySnapshot) -> OnlineLibrarySnapshot) {
        var nextSnapshot: OnlineLibrarySnapshot? = null
        _snapshot.update { cur ->
            val next = transform(cur)
            nextSnapshot = next
            next
        }
        nextSnapshot?.let { snap ->
            ioScope.launch { saveToDisk(snap) }
        }
    }

    private fun loadFromDisk(): OnlineLibrarySnapshot {
        return runCatching {
            if (!file.exists() || file.length() == 0L) return OnlineLibrarySnapshot()
            val root = JSONObject(file.readText(Charsets.UTF_8))
            val spArr = root.optJSONArray("spotifyPlaylists") ?: JSONArray()
            val spList = buildList {
                for (i in 0 until spArr.length()) {
                    val o = spArr.optJSONObject(i) ?: continue
                    val id = o.optString("id")
                    val name = o.optString("name")
                    if (id.isNotBlank() && name.isNotBlank()) {
                        add(
                            SpotifySavedPlaylistRecord(
                                id = id,
                                name = name,
                                ownerName = o.optString("ownerName"),
                                trackCount = o.optInt("trackCount", 0),
                                artworkUrl = o.optString("artworkUrl").takeIf { it.isNotBlank() },
                                ytBrowseId = o.optString("ytBrowseId").takeIf { it.isNotBlank() },
                                createdAtMs = o.optLong("createdAtMs", 0L)
                            )
                        )
                    }
                }
            }
            OnlineLibrarySnapshot(
                onlineLikedSongs = parseItems(root.optJSONArray("onlineLikedSongs")),
                spotifyLikedSongs = parseItems(root.optJSONArray("spotifyLikedSongs")),
                ytLibraryAlbums = parseItems(root.optJSONArray("ytLibraryAlbums")),
                ytSubscribedArtists = parseItems(root.optJSONArray("ytSubscribedArtists")),
                localSubscribedArtists = parseItems(root.optJSONArray("localSubscribedArtists")),
                spotifyPlaylists = spList,
                playlistStats = parseStats(root.optJSONObject("playlistStats")),
                artistStats = parseStats(root.optJSONObject("artistStats")),
                hiddenOnlineAlbumKeys = parseStringSet(root.optJSONArray("hiddenOnlineAlbumKeys")),
                hiddenOnlineArtistKeys = parseStringSet(root.optJSONArray("hiddenOnlineArtistKeys")),
                preferredModeName = root.optString("preferredModeName", "ONLINE").ifBlank { "ONLINE" }
            )
        }.getOrDefault(OnlineLibrarySnapshot())
    }

    private fun saveToDisk(snap: OnlineLibrarySnapshot) {
        runCatching {
            val root = JSONObject()
                .put("onlineLikedSongs", itemsToJson(snap.onlineLikedSongs))
                .put("spotifyLikedSongs", itemsToJson(snap.spotifyLikedSongs))
                .put("ytLibraryAlbums", itemsToJson(snap.ytLibraryAlbums))
                .put("ytSubscribedArtists", itemsToJson(snap.ytSubscribedArtists))
                .put("localSubscribedArtists", itemsToJson(snap.localSubscribedArtists))
                .put("spotifyPlaylists", JSONArray().apply {
                    snap.spotifyPlaylists.forEach { p ->
                        put(
                            JSONObject()
                                .put("id", p.id)
                                .put("name", p.name)
                                .put("ownerName", p.ownerName)
                                .put("trackCount", p.trackCount)
                                .put("artworkUrl", p.artworkUrl ?: "")
                                .put("ytBrowseId", p.ytBrowseId ?: "")
                                .put("createdAtMs", p.createdAtMs)
                        )
                    }
                })
                .put("playlistStats", statsToJson(snap.playlistStats))
                .put("artistStats", statsToJson(snap.artistStats))
                .put("hiddenOnlineAlbumKeys", JSONArray(snap.hiddenOnlineAlbumKeys.toList()))
                .put("hiddenOnlineArtistKeys", JSONArray(snap.hiddenOnlineArtistKeys.toList()))
                .put("preferredModeName", snap.preferredModeName)
            file.writeText(root.toString(), Charsets.UTF_8)
        }
    }

    private fun itemsToJson(items: List<YtMusicItem>): JSONArray = JSONArray().apply {
        items.forEach { item ->
            put(
                JSONObject()
                    .put("id", item.id)
                    .put("title", item.title)
                    .put("subtitle", item.subtitle)
                    .put("artist", item.artist)
                    .put("album", item.album)
                    .put("artworkUrl", item.artworkUrl ?: "")
                    .put("durationSec", item.durationSec)
                    .put("kind", item.kind.name)
                    .put("browseId", item.browseId ?: "")
                    .put("playlistId", item.playlistId ?: "")
                    .put("musicVideoType", item.musicVideoType ?: "")
            )
        }
    }

    private fun parseItems(arr: JSONArray?): List<YtMusicItem> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("id")
                val title = o.optString("title")
                if (id.isBlank() || title.isBlank()) continue
                val kind = runCatching { YtMusicItemKind.valueOf(o.optString("kind")) }
                    .getOrDefault(YtMusicItemKind.SONG)
                add(
                    YtMusicItem(
                        id = id,
                        title = title,
                        subtitle = o.optString("subtitle"),
                        artist = o.optString("artist"),
                        album = o.optString("album"),
                        artworkUrl = o.optString("artworkUrl").takeIf { it.isNotBlank() },
                        durationSec = o.optInt("durationSec", 0),
                        kind = kind,
                        browseId = o.optString("browseId").takeIf { it.isNotBlank() },
                        playlistId = o.optString("playlistId").takeIf { it.isNotBlank() },
                        musicVideoType = o.optString("musicVideoType").takeIf { it.isNotBlank() }
                    )
                )
            }
        }
    }

    private fun statsToJson(map: Map<String, LibraryPlayStat>): JSONObject = JSONObject().apply {
        map.forEach { (k, v) ->
            put(k, JSONObject().put("playCount", v.playCount).put("lastPlayedAtMs", v.lastPlayedAtMs))
        }
    }

    private fun parseStats(obj: JSONObject?): Map<String, LibraryPlayStat> {
        if (obj == null) return emptyMap()
        val out = LinkedHashMap<String, LibraryPlayStat>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val v = obj.optJSONObject(k) ?: continue
            out[k] = LibraryPlayStat(
                playCount = v.optInt("playCount", 0),
                lastPlayedAtMs = v.optLong("lastPlayedAtMs", 0L)
            )
        }
        return out
    }

    private fun parseStringSet(arr: JSONArray?): Set<String> {
        if (arr == null) return emptySet()
        val out = LinkedHashSet<String>()
        for (i in 0 until arr.length()) {
            val v = arr.optString(i).trim()
            if (v.isNotBlank()) out.add(v)
        }
        return out
    }

    companion object {
        fun trackDedupeKey(title: String, artist: String): String {
            val t = FuzzySearchEngine.normalize(title)
            val a = FuzzySearchEngine.normalize(ArtistGrouping.stripFeaturedCredits(artist))
            return "$t::$a"
        }
    }
}
