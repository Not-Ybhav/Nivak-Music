package com.nivak.player.data.repository

import android.content.Context
import com.nivak.player.data.ytmusic.YtMusicItem
import com.nivak.player.data.ytmusic.YtMusicItemKind
import com.nivak.player.domain.model.ArtistGrouping
import com.nivak.player.domain.model.Song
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

data class RecentPlayedSongRecord(
    val song: Song,
    val lastPlayedAtMs: Long = 0L
)

data class RecentPlayedCollectionRecord(
    val key: String,
    val title: String,
    val subtitle: String = "",
    val artworkUrl: String? = null,
    val isAlbum: Boolean = false,
    val browseId: String? = null,
    val localPlaylistId: Long? = null,
    val albumKey: String? = null,
    val isOnline: Boolean = true,
    val lastPlayedAtMs: Long = 0L
)

data class RecentPlayedArtistRecord(
    val key: String,
    val name: String,
    val artworkUrl: String? = null,
    val browseId: String? = null,
    val isOnline: Boolean = false,
    val lastPlayedAtMs: Long = 0L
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
    val recentPlayedSongs: List<RecentPlayedSongRecord> = emptyList(),
    val recentPlayedPlaylists: List<RecentPlayedCollectionRecord> = emptyList(),
    val recentPlayedAlbums: List<RecentPlayedCollectionRecord> = emptyList(),
    val recentPlayedArtists: List<RecentPlayedArtistRecord> = emptyList(),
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
                        recentPlayedSongs = (current.recentPlayedSongs + loaded.recentPlayedSongs)
                            .distinctBy { trackDedupeKey(it.song.title, it.song.artist).ifBlank { it.song.id.toString() } }
                            .sortedByDescending { it.lastPlayedAtMs }
                            .take(40),
                        recentPlayedPlaylists = (current.recentPlayedPlaylists + loaded.recentPlayedPlaylists)
                            .distinctBy { it.key.lowercase() }
                            .sortedByDescending { it.lastPlayedAtMs }
                            .take(25),
                        recentPlayedAlbums = (current.recentPlayedAlbums + loaded.recentPlayedAlbums)
                            .distinctBy { it.key.lowercase() }
                            .sortedByDescending { it.lastPlayedAtMs }
                            .take(25),
                        recentPlayedArtists = (current.recentPlayedArtists + loaded.recentPlayedArtists)
                            .distinctBy { it.key.lowercase() }
                            .sortedByDescending { it.lastPlayedAtMs }
                            .take(25),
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

    fun recordArtistPlay(
        artistName: String,
        artworkUrl: String? = null,
        browseId: String? = null,
        isOnline: Boolean = false
    ) {
        val cleanName = ArtistGrouping.stripFeaturedCredits(artistName).trim().ifBlank { artistName.trim() }
        val key = ArtistGrouping.normalizeKey(cleanName)
        if (key.isBlank() || key == "unknown artist") return
        val now = System.currentTimeMillis()
        updateAndPersist { cur ->
            val prev = cur.artistStats[key] ?: LibraryPlayStat()
            val existingArtist = cur.recentPlayedArtists.firstOrNull { it.key == key }
            val nextRecord = RecentPlayedArtistRecord(
                key = key,
                name = cleanName,
                artworkUrl = artworkUrl?.takeIf { it.isNotBlank() } ?: existingArtist?.artworkUrl,
                browseId = browseId?.takeIf { it.isNotBlank() } ?: existingArtist?.browseId,
                isOnline = isOnline || (existingArtist?.isOnline == true),
                lastPlayedAtMs = now
            )
            val nextRecentArtists = (listOf(nextRecord) + cur.recentPlayedArtists.filterNot { it.key == key }).take(25)
            cur.copy(
                artistStats = cur.artistStats + (
                    key to LibraryPlayStat(
                        playCount = prev.playCount + 1,
                        lastPlayedAtMs = now
                    )
                ),
                recentPlayedArtists = nextRecentArtists
            )
        }
    }

    fun recordSongPlay(song: Song) {
        if (song.title.isBlank()) return
        val now = System.currentTimeMillis()
        val dedupe = trackDedupeKey(song.title, song.artist).ifBlank { song.id.toString() }
        val updatedSong = song.copy(lastPlayedAt = now)
        updateAndPersist { cur ->
            val filteredSongs = cur.recentPlayedSongs.filterNot {
                it.song.id == song.id ||
                    trackDedupeKey(it.song.title, it.song.artist) == dedupe
            }
            val nextSongs = (listOf(RecentPlayedSongRecord(updatedSong, now)) + filteredSongs).take(40)

            val rawAlbum = song.album.trim()
            val shouldRecordAlbum = rawAlbum.isNotBlank() &&
                !rawAlbum.equals("YouTube Music", ignoreCase = true) &&
                !rawAlbum.equals("Unknown Album", ignoreCase = true) &&
                !rawAlbum.equals("Telegram", ignoreCase = true)
            val nextAlbums = if (shouldRecordAlbum) {
                val albArtist = song.albumArtist.ifBlank { song.artist }.trim()
                val albKey = if (song.id > 0L) {
                    "local_alb:${FuzzySearchEngine.normalize(rawAlbum)}::${FuzzySearchEngine.normalize(albArtist)}"
                } else {
                    "online_alb:${FuzzySearchEngine.normalize(rawAlbum)}::${FuzzySearchEngine.normalize(albArtist)}"
                }
                val existingAlb = cur.recentPlayedAlbums.firstOrNull { it.key == albKey }
                val rec = RecentPlayedCollectionRecord(
                    key = albKey,
                    title = rawAlbum,
                    subtitle = albArtist.ifBlank { "Album" },
                    artworkUrl = song.artworkUri?.takeIf { it.isNotBlank() } ?: existingAlb?.artworkUrl,
                    isAlbum = true,
                    browseId = existingAlb?.browseId,
                    localPlaylistId = null,
                    albumKey = if (song.id > 0L) "${song.album}||${song.albumArtist}" else existingAlb?.albumKey,
                    isOnline = song.id < 0L || (existingAlb?.isOnline == true && existingAlb.browseId != null),
                    lastPlayedAtMs = now
                )
                (listOf(rec) + cur.recentPlayedAlbums.filterNot { it.key == albKey }).take(25)
            } else {
                cur.recentPlayedAlbums
            }

            cur.copy(
                recentPlayedSongs = nextSongs,
                recentPlayedAlbums = nextAlbums
            )
        }
        if (song.artist.isNotBlank()) {
            recordArtistPlay(
                artistName = song.artist,
                artworkUrl = song.artworkUri,
                isOnline = song.id < 0L
            )
        }
    }

    fun recordPlaylistOpenOrPlay(
        key: String,
        title: String,
        subtitle: String = "",
        artworkUrl: String? = null,
        browseId: String? = null,
        localPlaylistId: Long? = null,
        isOnline: Boolean = true
    ) {
        if (key.isBlank() || title.isBlank()) return
        val now = System.currentTimeMillis()
        updateAndPersist { cur ->
            val prevStat = cur.playlistStats[key] ?: LibraryPlayStat()
            val existing = cur.recentPlayedPlaylists.firstOrNull { it.key.equals(key, ignoreCase = true) }
            val rec = RecentPlayedCollectionRecord(
                key = key,
                title = title.trim(),
                subtitle = subtitle.trim().ifBlank { existing?.subtitle.orEmpty() },
                artworkUrl = artworkUrl?.takeIf { it.isNotBlank() } ?: existing?.artworkUrl,
                isAlbum = false,
                browseId = browseId?.takeIf { it.isNotBlank() } ?: existing?.browseId,
                localPlaylistId = localPlaylistId ?: existing?.localPlaylistId,
                albumKey = null,
                isOnline = isOnline,
                lastPlayedAtMs = now
            )
            cur.copy(
                playlistStats = cur.playlistStats + (key to LibraryPlayStat(prevStat.playCount + 1, now)),
                recentPlayedPlaylists = (listOf(rec) + cur.recentPlayedPlaylists.filterNot {
                    it.key.equals(key, ignoreCase = true)
                }).take(25)
            )
        }
    }

    fun recordAlbumOpenOrPlay(
        key: String,
        title: String,
        artist: String = "",
        artworkUrl: String? = null,
        browseId: String? = null,
        albumKey: String? = null,
        isOnline: Boolean = true
    ) {
        if (key.isBlank() || title.isBlank()) return
        val now = System.currentTimeMillis()
        updateAndPersist { cur ->
            val existing = cur.recentPlayedAlbums.firstOrNull { it.key.equals(key, ignoreCase = true) }
            val rec = RecentPlayedCollectionRecord(
                key = key,
                title = title.trim(),
                subtitle = artist.trim().ifBlank { existing?.subtitle.orEmpty().ifBlank { "Album" } },
                artworkUrl = artworkUrl?.takeIf { it.isNotBlank() } ?: existing?.artworkUrl,
                isAlbum = true,
                browseId = browseId?.takeIf { it.isNotBlank() } ?: existing?.browseId,
                localPlaylistId = null,
                albumKey = albumKey?.takeIf { it.isNotBlank() } ?: existing?.albumKey,
                isOnline = isOnline,
                lastPlayedAtMs = now
            )
            cur.copy(
                recentPlayedAlbums = (listOf(rec) + cur.recentPlayedAlbums.filterNot {
                    it.key.equals(key, ignoreCase = true)
                }).take(25)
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
                recentPlayedSongs = parseRecentSongs(root.optJSONArray("recentPlayedSongs")),
                recentPlayedPlaylists = parseRecentCollections(root.optJSONArray("recentPlayedPlaylists")),
                recentPlayedAlbums = parseRecentCollections(root.optJSONArray("recentPlayedAlbums")),
                recentPlayedArtists = parseRecentArtists(root.optJSONArray("recentPlayedArtists")),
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
                .put("recentPlayedSongs", recentSongsToJson(snap.recentPlayedSongs))
                .put("recentPlayedPlaylists", recentCollectionsToJson(snap.recentPlayedPlaylists))
                .put("recentPlayedAlbums", recentCollectionsToJson(snap.recentPlayedAlbums))
                .put("recentPlayedArtists", recentArtistsToJson(snap.recentPlayedArtists))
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

    private fun recentSongsToJson(records: List<RecentPlayedSongRecord>): JSONArray = JSONArray().apply {
        records.forEach { rec ->
            val s = rec.song
            put(
                JSONObject()
                    .put("id", s.id)
                    .put("title", s.title)
                    .put("artist", s.artist)
                    .put("album", s.album)
                    .put("albumArtist", s.albumArtist)
                    .put("albumId", s.albumId)
                    .put("genre", s.genre)
                    .put("year", s.year)
                    .put("trackNumber", s.trackNumber)
                    .put("durationMs", s.durationMs)
                    .put("contentUri", s.contentUri)
                    .put("artworkUri", s.artworkUri ?: "")
                    .put("filePath", s.filePath)
                    .put("folderPath", s.folderPath)
                    .put("folderName", s.folderName)
                    .put("fileSizeBytes", s.fileSizeBytes)
                    .put("dateAddedSec", s.dateAddedSec)
                    .put("isLossless", s.isLossless)
                    .put("codec", s.codec)
                    .put("bitrateKbps", s.bitrateKbps)
                    .put("sampleRateHz", s.sampleRateHz)
                    .put("bitDepth", s.bitDepth)
                    .put("lastPlayedAtMs", rec.lastPlayedAtMs)
            )
        }
    }

    private fun parseRecentSongs(arr: JSONArray?): List<RecentPlayedSongRecord> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val title = o.optString("title")
                val uri = o.optString("contentUri")
                if (title.isBlank() || uri.isBlank()) continue
                val playedAt = o.optLong("lastPlayedAtMs", 0L)
                val id = o.optLong("id", 0L)
                val filePath = o.optString("filePath", uri)
                val song = Song(
                    id = id,
                    title = title,
                    artist = o.optString("artist", "Unknown Artist"),
                    album = o.optString("album", ""),
                    albumArtist = o.optString("albumArtist", ""),
                    albumId = o.optLong("albumId", 0L),
                    genre = o.optString("genre", ""),
                    year = o.optInt("year", 0),
                    trackNumber = o.optInt("trackNumber", 0),
                    durationMs = o.optLong("durationMs", 0L),
                    contentUri = uri,
                    artworkUri = o.optString("artworkUri").takeIf { it.isNotBlank() },
                    filePath = filePath,
                    folderPath = o.optString("folderPath", filePath),
                    folderName = o.optString("folderName", if (id < 0L) "Online" else "Local"),
                    fileSizeBytes = o.optLong("fileSizeBytes", 0L),
                    dateAddedSec = o.optLong("dateAddedSec", playedAt / 1000L),
                    codec = o.optString("codec", ""),
                    bitrateKbps = o.optInt("bitrateKbps", 0),
                    sampleRateHz = o.optInt("sampleRateHz", 0),
                    bitDepth = o.optInt("bitDepth", 16),
                    isLossless = o.optBoolean("isLossless", false),
                    lastPlayedAt = playedAt
                )
                add(RecentPlayedSongRecord(song = song, lastPlayedAtMs = playedAt))
            }
        }
    }

    private fun recentCollectionsToJson(records: List<RecentPlayedCollectionRecord>): JSONArray = JSONArray().apply {
        records.forEach { rec ->
            put(
                JSONObject()
                    .put("key", rec.key)
                    .put("title", rec.title)
                    .put("subtitle", rec.subtitle)
                    .put("artworkUrl", rec.artworkUrl ?: "")
                    .put("isAlbum", rec.isAlbum)
                    .put("browseId", rec.browseId ?: "")
                    .put("localPlaylistId", rec.localPlaylistId ?: -1L)
                    .put("albumKey", rec.albumKey ?: "")
                    .put("isOnline", rec.isOnline)
                    .put("lastPlayedAtMs", rec.lastPlayedAtMs)
            )
        }
    }

    private fun parseRecentCollections(arr: JSONArray?): List<RecentPlayedCollectionRecord> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val key = o.optString("key")
                val title = o.optString("title")
                if (key.isBlank() || title.isBlank()) continue
                val localPlId = o.optLong("localPlaylistId", -1L).takeIf { it > 0L }
                add(
                    RecentPlayedCollectionRecord(
                        key = key,
                        title = title,
                        subtitle = o.optString("subtitle", ""),
                        artworkUrl = o.optString("artworkUrl").takeIf { it.isNotBlank() },
                        isAlbum = o.optBoolean("isAlbum", false),
                        browseId = o.optString("browseId").takeIf { it.isNotBlank() },
                        localPlaylistId = localPlId,
                        albumKey = o.optString("albumKey").takeIf { it.isNotBlank() },
                        isOnline = o.optBoolean("isOnline", true),
                        lastPlayedAtMs = o.optLong("lastPlayedAtMs", 0L)
                    )
                )
            }
        }
    }

    private fun recentArtistsToJson(records: List<RecentPlayedArtistRecord>): JSONArray = JSONArray().apply {
        records.forEach { rec ->
            put(
                JSONObject()
                    .put("key", rec.key)
                    .put("name", rec.name)
                    .put("artworkUrl", rec.artworkUrl ?: "")
                    .put("browseId", rec.browseId ?: "")
                    .put("isOnline", rec.isOnline)
                    .put("lastPlayedAtMs", rec.lastPlayedAtMs)
            )
        }
    }

    private fun parseRecentArtists(arr: JSONArray?): List<RecentPlayedArtistRecord> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val key = o.optString("key")
                val name = o.optString("name")
                if (key.isBlank() || name.isBlank()) continue
                add(
                    RecentPlayedArtistRecord(
                        key = key,
                        name = name,
                        artworkUrl = o.optString("artworkUrl").takeIf { it.isNotBlank() },
                        browseId = o.optString("browseId").takeIf { it.isNotBlank() },
                        isOnline = o.optBoolean("isOnline", false),
                        lastPlayedAtMs = o.optLong("lastPlayedAtMs", 0L)
                    )
                )
            }
        }
    }

    companion object {
        fun trackDedupeKey(title: String, artist: String): String {
            val t = FuzzySearchEngine.normalize(title)
            val a = FuzzySearchEngine.normalize(ArtistGrouping.stripFeaturedCredits(artist))
            return "$t::$a"
        }
    }
}
