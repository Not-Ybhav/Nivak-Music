package com.nivak.player.ui.library

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.qualifiers.ApplicationContext
import com.nivak.player.data.addons.AddonDownloadManager
import com.nivak.player.data.addons.AddonDownloadStatus
import com.nivak.player.data.addons.BitChordParser
import com.nivak.player.data.preferences.SettingsDataStore
import com.nivak.player.data.repository.ImportedPlaylistStore
import com.nivak.player.data.repository.MusicRepository
import com.nivak.player.data.repository.OnlineLibrarySnapshot
import com.nivak.player.data.repository.OnlineLibraryStore
import com.nivak.player.data.repository.PlaylistRepository
import com.nivak.player.data.repository.PlaylistSyncManager
import com.nivak.player.data.sources.SourceManager
import com.nivak.player.data.spotify.ImportLanguagePreference
import com.nivak.player.data.spotify.SpotifyFetchException
import com.nivak.player.data.spotify.SpotifyPlaylistImporter
import com.nivak.player.data.spotify.SpotifyTrackItem
import com.nivak.player.data.spotify.YtPlaylistPrivacy
import com.nivak.player.data.streaming.TelegramPlaylistStore
import com.nivak.player.data.ytmusic.OnlineSearchFilter
import com.nivak.player.data.ytmusic.YouTubePlaylistImporter
import com.nivak.player.data.ytmusic.YtMusicAuthStore
import com.nivak.player.data.ytmusic.YtMusicClient
import com.nivak.player.data.ytmusic.YtMusicFeedCache
import com.nivak.player.data.ytmusic.YtMusicItem
import com.nivak.player.data.ytmusic.YtMusicItemKind
import com.nivak.player.domain.model.Album
import com.nivak.player.domain.model.Artist
import com.nivak.player.domain.model.ArtistGrouping
import com.nivak.player.domain.model.FolderItem
import com.nivak.player.domain.model.LibraryFilter
import com.nivak.player.domain.model.LibrarySort
import com.nivak.player.domain.model.Playlist
import com.nivak.player.domain.model.Song
import com.nivak.player.domain.search.FuzzySearchEngine
import com.nivak.player.player.PlaybackController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import kotlin.math.abs

enum class LibraryMode(val label: String) {
    ONLINE("Online"),
    LOCAL("Local")
}

enum class LibrarySectionType(val title: String) {
    NIVAK_PLAYLISTS("Nivak Playlists"),
    YT_MUSIC_PLAYLISTS("YT Music Playlists"),
    SPOTIFY_PLAYLISTS("Spotify Playlists"),
    ALBUMS("Albums"),
    ARTISTS("Artists")
}

enum class LibraryViewLayout {
    LIST,
    GRID
}

enum class LibraryDetailSort(val label: String) {
    RECENTS("Recents"),
    MOST_PLAYED("Most played"),
    ALPHABETICAL("A–Z")
}

data class LibraryPlaylistCard(
    val stableKey: String,
    val statKey: String,
    val title: String,
    val subtitle: String,
    val artworkUrl: String?,
    val songCount: Int,
    val totalPlays: Int,
    val lastPlayedAtMs: Long,
    val createdAtMs: Long,
    val isOffline: Boolean,
    val canDelete: Boolean = false,
    val localPlaylist: Playlist? = null,
    val ytItem: YtMusicItem? = null,
    val spotifyPlaylistId: String? = null
)

data class LibraryAlbumCard(
    val stableKey: String,
    val title: String,
    val subtitle: String,
    val artworkUrl: String?,
    val songCount: Int,
    val totalPlays: Int,
    val latestAddedSec: Long,
    val localAlbum: Album? = null,
    val ytItem: YtMusicItem? = null
)

data class LibraryArtistCard(
    val stableKey: String,
    val name: String,
    val subtitle: String,
    val artworkUrl: String?,
    val songCount: Int,
    val totalPlays: Int,
    val lastPlayedAtMs: Long,
    val isSubscribed: Boolean,
    val localArtist: Artist? = null,
    val ytItem: YtMusicItem? = null
)

data class LibrarySectionsUiState(
    val mode: LibraryMode = LibraryMode.ONLINE,
    val likedSongs: List<Song> = emptyList(),
    val downloadedSongs: List<Song> = emptyList(),
    val nivakPlaylists: List<LibraryPlaylistCard> = emptyList(),
    val ytMusicPlaylists: List<LibraryPlaylistCard> = emptyList(),
    val spotifyPlaylists: List<LibraryPlaylistCard> = emptyList(),
    val albums: List<LibraryAlbumCard> = emptyList(),
    val artists: List<LibraryArtistCard> = emptyList()
)

@HiltViewModel
class LibraryViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val musicRepository: MusicRepository,
    private val playlistRepository: PlaylistRepository,
    private val settingsDataStore: SettingsDataStore,
    private val telegramPlaylistStore: TelegramPlaylistStore,
    private val importedPlaylistStore: ImportedPlaylistStore,
    private val spotifyPlaylistImporter: SpotifyPlaylistImporter,
    private val youTubePlaylistImporter: YouTubePlaylistImporter,
    private val ytMusicClient: YtMusicClient,
    private val ytMusicAuthStore: YtMusicAuthStore,
    private val ytMusicFeedCache: YtMusicFeedCache,
    private val onlineLibraryStore: OnlineLibraryStore,
    private val downloadManager: AddonDownloadManager,
    private val playlistSyncManager: PlaylistSyncManager,
    private val playbackController: PlaybackController
) : ViewModel() {

    private val _selectedFilter = MutableStateFlow(LibraryFilter.PLAYLISTS)
    val selectedFilter: StateFlow<LibraryFilter> = _selectedFilter.asStateFlow()

    private val _libraryMode = MutableStateFlow(LibraryMode.ONLINE)
    val libraryMode: StateFlow<LibraryMode> = _libraryMode.asStateFlow()

    private val _detailSection = MutableStateFlow<LibrarySectionType?>(null)
    val detailSection: StateFlow<LibrarySectionType?> = _detailSection.asStateFlow()

    private val _detailSort = MutableStateFlow(LibraryDetailSort.RECENTS)
    val detailSort: StateFlow<LibraryDetailSort> = _detailSort.asStateFlow()

    private val _detailLayout = MutableStateFlow(LibraryViewLayout.LIST)
    val detailLayout: StateFlow<LibraryViewLayout> = _detailLayout.asStateFlow()

    private val _detailQuery = MutableStateFlow("")
    val detailQuery: StateFlow<String> = _detailQuery.asStateFlow()

    private val _selectedSort = MutableStateFlow(LibrarySort.RECENT)
    val selectedSort: StateFlow<LibrarySort> = _selectedSort.asStateFlow()

    private var spotifyImportJob: Job? = null
    private val _spotifyImportState = MutableStateFlow(SpotifyImportUiState())
    val spotifyImportState: StateFlow<SpotifyImportUiState> = _spotifyImportState.asStateFlow()

    private var youtubeImportJob: Job? = null
    private val _youtubeImportState = MutableStateFlow(YouTubeImportUiState())
    val youtubeImportState: StateFlow<YouTubeImportUiState> = _youtubeImportState.asStateFlow()

    init {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            SpotifyPlaylistImporter.clearStaleMatchCacheIfNeeded(context)
        }
        viewModelScope.launch {
            settingsDataStore.settings
                .map { it.defaultLibraryTab }
                .distinctUntilChanged()
                .collect { defaultTab -> _selectedFilter.value = defaultTab }
        }
        viewModelScope.launch {
            onlineLibraryStore.snapshot
                .map { it.preferredModeName }
                .distinctUntilChanged()
                .collect { modeName ->
                    _libraryMode.value = runCatching { LibraryMode.valueOf(modeName) }
                        .getOrDefault(LibraryMode.ONLINE)
                }
        }
    }

    val allSongs: StateFlow<List<Song>> = musicRepository.allSongs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val likedSongs: StateFlow<List<Song>> = musicRepository.likedSongs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val favoriteSongs: StateFlow<List<Song>> = musicRepository.favoriteSongs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val playlists: StateFlow<List<Playlist>> = combine(
        playlistRepository.playlists,
        telegramPlaylistStore.playlistsFlow,
        importedPlaylistStore.playlistsFlow,
        _selectedSort
    ) { localList, tgList, importedList, sort ->
        val merged = (localList + tgList + importedList).distinctBy { it.id }
        when (sort) {
            LibrarySort.RECENT -> merged.sortedByDescending { it.createdAt }
            LibrarySort.ALPHABETICAL -> merged.sortedBy { it.name.lowercase() }
            LibrarySort.MOST_PLAYED -> merged.sortedByDescending { it.totalPlays }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val albums: StateFlow<List<Album>> = combine(
        musicRepository.albums,
        _selectedSort
    ) { list, sort ->
        when (sort) {
            LibrarySort.RECENT -> list.sortedByDescending { it.latestAddedSec }
            LibrarySort.ALPHABETICAL -> list.sortedBy { it.title.lowercase() }
            LibrarySort.MOST_PLAYED -> list.sortedByDescending { it.totalPlays }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val artists: StateFlow<List<Artist>> = combine(
        musicRepository.artists,
        _selectedSort
    ) { list, sort ->
        when (sort) {
            LibrarySort.RECENT -> list.sortedByDescending { it.latestAddedSec }
            LibrarySort.ALPHABETICAL -> list.sortedBy { it.name.lowercase() }
            LibrarySort.MOST_PLAYED -> list.sortedByDescending { it.totalPlays }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val folders: StateFlow<List<FolderItem>> = combine(
        musicRepository.allFolders,
        _selectedSort
    ) { list, sort ->
        val active = list.filter { !it.isExcluded }
        when (sort) {
            LibrarySort.RECENT -> active.sortedByDescending { it.songCount }
            LibrarySort.ALPHABETICAL -> active.sortedBy { it.name.lowercase() }
            LibrarySort.MOST_PLAYED -> active.sortedByDescending { it.totalPlays }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allFolders: StateFlow<List<FolderItem>> = combine(
        musicRepository.allFolders,
        _selectedSort
    ) { list, sort ->
        val sorted = when (sort) {
            LibrarySort.RECENT -> list.sortedByDescending { it.songCount }
            LibrarySort.ALPHABETICAL -> list.sortedBy { it.name.lowercase() }
            LibrarySort.MOST_PLAYED -> list.sortedByDescending { it.totalPlays }
        }
        sorted.sortedBy { it.isExcluded }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val isScanning: StateFlow<Boolean> = musicRepository.scanProgress
        .map { it.isScanning }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    private val localInputsFlow = combine(
        musicRepository.allSongs,
        musicRepository.likedSongs,
        musicRepository.albums,
        musicRepository.artists
    ) { songs, likes, albs, arts ->
        LocalLibraryInputs(songs, likes, albs, arts)
    }

    private val playlistInputsFlow = combine(
        playlistRepository.playlists,
        telegramPlaylistStore.playlistsFlow,
        importedPlaylistStore.recordsFlow,
        downloadManager.tasks,
        settingsDataStore.settings
    ) { nivak, tg, importedRecords, dlTasks, settings ->
        PlaylistLibraryInputs(
            nivakPlaylists = nivak,
            telegramPlaylists = tg,
            importedRecords = importedRecords,
            completedDownloadKeys = dlTasks
                .filter { it.status == AddonDownloadStatus.COMPLETED }
                .map { OnlineLibraryStore.trackDedupeKey(it.title, it.artist) }
                .toSet(),
            customDownloadDirLabel = settings.addonDownloadDirLabel,
            hideVideoSongs = settings.hideVideoSongs
        )
    }

    private val onlineInputsFlow = combine(
        ytMusicFeedCache.liveFeed,
        onlineLibraryStore.snapshot,
        ytMusicAuthStore.session
    ) { feed, storeSnap, session ->
        OnlineLibraryInputs(
            ytSignedIn = session.isSignedIn,
            ytLiked = feed.likedSongs,
            ytPlaylists = feed.playlists,
            store = storeSnap
        )
    }

    /**
     * Unified, cached Library section state built off the main thread for both
     * **Online** (Nivak + YouTube Music + Spotify) and **Local** (offline/downloaded only) modes.
     */
    val sectionsState: StateFlow<LibrarySectionsUiState> = combine(
        _libraryMode,
        localInputsFlow,
        playlistInputsFlow,
        onlineInputsFlow
    ) { mode, local, plInputs, online ->
        buildSectionsState(mode, local, plInputs, online)
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), LibrarySectionsUiState())

    val onlineLikedSongs: StateFlow<List<Song>> = combine(
        localInputsFlow,
        playlistInputsFlow,
        onlineInputsFlow
    ) { local, plInputs, online ->
        buildMergedLikedSongs(local, online, plInputs.hideVideoSongs, localOnly = false)
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val localOfflineLikedSongs: StateFlow<List<Song>> = combine(
        localInputsFlow,
        playlistInputsFlow,
        onlineInputsFlow
    ) { local, plInputs, online ->
        buildMergedLikedSongs(local, online, plInputs.hideVideoSongs, localOnly = true)
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val downloadedSongs: StateFlow<List<Song>> = combine(
        localInputsFlow,
        playlistInputsFlow
    ) { local, plInputs ->
        computeDownloadedSongs(local.songs, plInputs)
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private fun buildSectionsState(
        mode: LibraryMode,
        local: LocalLibraryInputs,
        plInputs: PlaylistLibraryInputs,
        online: OnlineLibraryInputs
    ): LibrarySectionsUiState {
        val store = online.store
        val playlistStats = store.playlistStats
        val artistStats = store.artistStats
        val isLocalOnly = mode == LibraryMode.LOCAL

        // 1. Liked Songs & Downloads
        val likedList = buildMergedLikedSongs(
            local = local,
            online = online,
            hideVideoSongs = plInputs.hideVideoSongs,
            localOnly = isLocalOnly
        )
        val downloads = computeDownloadedSongs(local.songs, plInputs)

        // Local lookup helpers for matching online playlists to offline availability
        val localTrackKeys = local.songs.mapTo(HashSet(local.songs.size)) {
            OnlineLibraryStore.trackDedupeKey(it.title, it.artist)
        }

        // 2. Nivak Playlists (sorted recently played & most played first)
        val rawNivak = if (isLocalOnly) {
            plInputs.nivakPlaylists
        } else {
            plInputs.nivakPlaylists + plInputs.telegramPlaylists
        }
        val nivakCards = rawNivak.map { pl ->
            val statKey = "local:${pl.id}"
            val st = playlistStats[statKey]
            LibraryPlaylistCard(
                stableKey = "nivak_${pl.id}",
                statKey = statKey,
                title = pl.name,
                subtitle = "Playlist • ${pl.songCount} ${if (pl.songCount == 1) "track" else "tracks"}",
                artworkUrl = pl.coverUri ?: pl.fallbackArtworkUri,
                songCount = pl.songCount,
                totalPlays = pl.totalPlays + (st?.playCount ?: 0),
                lastPlayedAtMs = st?.lastPlayedAtMs ?: 0L,
                createdAtMs = pl.createdAt,
                isOffline = pl.id >= 0L,
                canDelete = true,
                localPlaylist = pl
            )
        }.sortPlaylistsRecentsAndPlays()

        // Exclude auto Liked Music AND Spotify-imported YT playlists from YT Music Playlists section
        val spotifyYtIds = store.spotifyPlaylists.mapNotNull { it.ytBrowseId?.removePrefix("VL") }.toSet()

        // 3. YT Music Playlists
        val ytCards = if (!isLocalOnly && online.ytSignedIn) {
            online.ytPlaylists.filterNot { pl ->
                val bid = (pl.browseId ?: pl.id).uppercase()
                val rawCleanId = bid.removePrefix("VL")
                val t = pl.title.trim().lowercase()
                bid == "VLLM" || bid == "LM" || bid == "VLLD" ||
                    t == "liked music" || t == "liked songs" || t == "your likes" ||
                    rawCleanId in spotifyYtIds
            }.map { item ->
                val browseId = item.browseId ?: item.id
                val cleanBid = browseId.removePrefix("VL")
                val statKey = "yt:$browseId"
                val st = listOfNotNull(
                    playlistStats["yt:$browseId"],
                    playlistStats["yt:$cleanBid"],
                    playlistStats["yt:VL$cleanBid"]
                ).maxByOrNull { it.lastPlayedAtMs }
                LibraryPlaylistCard(
                    stableKey = "yt_${browseId}",
                    statKey = statKey,
                    title = item.title,
                    subtitle = item.subtitle.ifBlank { "YouTube Music" },
                    artworkUrl = item.artworkUrl,
                    songCount = 0,
                    totalPlays = st?.playCount ?: 0,
                    lastPlayedAtMs = st?.lastPlayedAtMs ?: 0L,
                    createdAtMs = 0L,
                    isOffline = false,
                    ytItem = item
                )
            }.sortPlaylistsRecentsAndPlays()
        } else {
            emptyList()
        }

        // 4. Spotify Playlists (Imported offline records + Spotify-imported YT playlists + saved Spotify playlists)
        val spotifyCards = buildList {
            plInputs.importedRecords.forEach { rec ->
                val matchingLocalCount = rec.tracks.count {
                    OnlineLibraryStore.trackDedupeKey(it.title, it.artist) in localTrackKeys
                }
                if (!isLocalOnly || matchingLocalCount > 0) {
                    val pl = rec.toPlaylist()
                    val statKey = "local:${pl.id}"
                    val st = playlistStats[statKey]
                    add(
                        LibraryPlaylistCard(
                            stableKey = "sp_imp_${pl.id}",
                            statKey = statKey,
                            title = pl.name,
                            subtitle = if (isLocalOnly) {
                                "Spotify • $matchingLocalCount offline"
                            } else {
                                "Spotify • ${pl.songCount} ${if (pl.songCount == 1) "track" else "tracks"}"
                            },
                            artworkUrl = pl.coverUri ?: pl.fallbackArtworkUri,
                            songCount = if (isLocalOnly) matchingLocalCount else pl.songCount,
                            totalPlays = pl.totalPlays + (st?.playCount ?: 0),
                            lastPlayedAtMs = st?.lastPlayedAtMs ?: 0L,
                            createdAtMs = pl.createdAt,
                            isOffline = matchingLocalCount > 0,
                            canDelete = true,
                            localPlaylist = pl
                        )
                    )
                }
            }
            if (!isLocalOnly) {
                store.spotifyPlaylists.forEach { sp ->
                    val matchingYt = sp.ytBrowseId?.let { ytBid ->
                        val targetClean = ytBid.removePrefix("VL")
                        online.ytPlaylists.firstOrNull { (it.browseId ?: it.id).removePrefix("VL") == targetClean }
                    }
                    val browseId = matchingYt?.browseId ?: sp.ytBrowseId
                    val cleanBid = browseId?.removePrefix("VL")
                    val statKey = if (browseId != null) "yt:$browseId" else "sp:${sp.id}"
                    val st = if (cleanBid != null) {
                        listOfNotNull(
                            playlistStats["yt:$browseId"],
                            playlistStats["yt:$cleanBid"],
                            playlistStats["yt:VL$cleanBid"]
                        ).maxByOrNull { it.lastPlayedAtMs }
                    } else {
                        playlistStats[statKey]
                    }
                    add(
                        LibraryPlaylistCard(
                            stableKey = "sp_${sp.id}",
                            statKey = statKey,
                            title = matchingYt?.title ?: sp.name,
                            subtitle = buildString {
                                append(sp.ownerName.ifBlank { "Spotify" })
                                val count = sp.trackCount
                                if (count > 0) append(" • $count tracks")
                            },
                            artworkUrl = matchingYt?.artworkUrl ?: sp.artworkUrl,
                            songCount = sp.trackCount,
                            totalPlays = st?.playCount ?: 0,
                            lastPlayedAtMs = st?.lastPlayedAtMs ?: 0L,
                            createdAtMs = sp.createdAtMs,
                            isOffline = false,
                            ytItem = matchingYt ?: sp.ytBrowseId?.let {
                                YtMusicItem(
                                    id = it,
                                    title = sp.name,
                                    subtitle = sp.ownerName,
                                    artworkUrl = sp.artworkUrl,
                                    kind = YtMusicItemKind.PLAYLIST,
                                    browseId = it
                                )
                            },
                            spotifyPlaylistId = if (sp.ytBrowseId == null) sp.id.removePrefix("sp_") else null
                        )
                    )
                }
            }
        }.distinctBy { it.title.trim().lowercase() + "::" + (it.ytItem?.browseId ?: it.spotifyPlaylistId ?: it.localPlaylist?.id) }
            .sortPlaylistsRecentsAndPlays()

        // 5. Albums & Artists only include non-downloaded local device tracks (downloaded songs live solely in Downloads,
        //    except album downloads which explicitly create a dedicated playlist).
        val downloadIds = downloads.map { it.id }.toHashSet()
        val nonDownloadSongs = local.songs.filterNot { it.id in downloadIds }
        val nonDownloadAlbums = ArtistGrouping.groupSongsByAlbum(nonDownloadSongs)
        val nonDownloadArtists = ArtistGrouping.groupSongsByArtist(nonDownloadSongs).map { (artistName, tracks) ->
            val normName = ArtistGrouping.normalizeKey(artistName)
            val bestArtwork = tracks
                .firstOrNull { it.artworkUri != null && ArtistGrouping.normalizeKey(ArtistGrouping.stripFeaturedCredits(it.artist)) == normName }
                ?.artworkUri
                ?: tracks.firstOrNull { it.artworkUri != null }?.artworkUri
            Artist(
                name = artistName,
                songCount = tracks.size,
                albumCount = tracks.map { ArtistGrouping.normalizeKey(it.album) }.distinct().size,
                artworkUri = bestArtwork,
                totalPlays = tracks.sumOf { it.playCount },
                latestAddedSec = tracks.maxOfOrNull { it.dateAddedSec } ?: 0L
            )
        }

        // 5. Albums (Online merges Local non-downloaded + YT Library Albums without duplicates; Local shows only device albums)
        val hiddenAlbums = if (!isLocalOnly) store.hiddenOnlineAlbumKeys else emptySet()
        val albumMap = LinkedHashMap<String, LibraryAlbumCard>()
        nonDownloadAlbums.forEach { alb ->
            val key = albumOnlineKey(alb.title, alb.artist)
            val titleOnlyKey = albumOnlineKey(alb.title, "")
            val isHidden = !isLocalOnly && (
                key in hiddenAlbums ||
                    titleOnlyKey in hiddenAlbums ||
                    "loc_alb_${alb.key}".lowercase() in hiddenAlbums
                )
            if (!isHidden) {
                albumMap[key] = LibraryAlbumCard(
                    stableKey = "loc_alb_${alb.key}",
                    title = alb.title,
                    subtitle = buildString {
                        append(alb.artist.ifBlank { "Album" })
                        if (alb.year > 0) append(" • ${alb.year}")
                    },
                    artworkUrl = alb.artworkUri,
                    songCount = alb.songCount,
                    totalPlays = alb.totalPlays,
                    latestAddedSec = alb.latestAddedSec,
                    localAlbum = alb
                )
            }
        }
        if (!isLocalOnly && online.ytSignedIn) {
            // Show YouTube Music's "Liked Music" playlist inside Albums when signed in with Google
            val ytLikedPl = online.ytPlaylists.firstOrNull { pl ->
                val bid = (pl.browseId ?: pl.id).uppercase()
                bid == "VLLM" || bid == "LM" || pl.title.trim().equals("Liked Music", ignoreCase = true)
            }
            val likedArtwork = ytLikedPl?.artworkUrl
                ?: online.ytLiked.firstOrNull { !it.artworkUrl.isNullOrBlank() }?.artworkUrl
            val likedItem = ytLikedPl ?: com.nivak.player.data.ytmusic.YtMusicItem(
                id = "VLLM",
                browseId = "VLLM",
                title = "Liked Music",
                subtitle = if (online.ytLiked.isNotEmpty()) {
                    "YouTube Music • ${online.ytLiked.size} songs"
                } else {
                    "YouTube Music • Liked playlist"
                },
                artworkUrl = likedArtwork,
                kind = com.nivak.player.data.ytmusic.YtMusicItemKind.PLAYLIST
            )
            val likedHidden = "yt_alb_vllm" in hiddenAlbums ||
                "yt_alb_lm" in hiddenAlbums ||
                albumOnlineKey("Liked Music", "") in hiddenAlbums
            if (!likedHidden && (ytLikedPl != null || online.ytLiked.isNotEmpty())) {
                val stat = playlistStats["yt:VLLM"] ?: playlistStats["yt:LM"]
                albumMap["yt_liked_music_playlist"] = LibraryAlbumCard(
                    stableKey = "yt_alb_VLLM",
                    title = likedItem.title.ifBlank { "Liked Music" },
                    subtitle = if (online.ytLiked.isNotEmpty()) {
                        "Liked playlist • ${online.ytLiked.size} songs"
                    } else {
                        likedItem.subtitle.ifBlank { "YouTube Music • Liked playlist" }
                    },
                    artworkUrl = likedArtwork,
                    songCount = online.ytLiked.size,
                    totalPlays = (stat?.playCount ?: 0) + 10_000,
                    latestAddedSec = stat?.lastPlayedAtMs?.div(1000L) ?: (System.currentTimeMillis() / 1000L),
                    ytItem = likedItem
                )
            }

            store.ytLibraryAlbums.forEach { ytAlb ->
                val key = albumOnlineKey(ytAlb.title, ytAlb.artist)
                val titleOnlyKey = albumOnlineKey(ytAlb.title, "")
                val stableKey = "yt_alb_${ytAlb.browseId ?: ytAlb.id}"
                val isHidden = key in hiddenAlbums ||
                    titleOnlyKey in hiddenAlbums ||
                    stableKey.lowercase() in hiddenAlbums
                if (key !in albumMap && !isHidden) {
                    albumMap[key] = LibraryAlbumCard(
                        stableKey = stableKey,
                        title = ytAlb.title,
                        subtitle = ytAlb.subtitle.ifBlank { ytAlb.artist.ifBlank { "Album" } },
                        artworkUrl = ytAlb.artworkUrl,
                        songCount = 0,
                        totalPlays = 0,
                        latestAddedSec = 0L,
                        ytItem = ytAlb
                    )
                }
            }
        }
        val albumCards = albumMap.values.sortedWith(
            compareByDescending<LibraryAlbumCard> { it.totalPlays }
                .thenByDescending { it.latestAddedSec }
                .thenBy { it.title.lowercase() }
        )

        // 6. Artists (Subscribed artists + most played first!)
        val hiddenArtists = if (!isLocalOnly) store.hiddenOnlineArtistKeys else emptySet()
        val subscribedCombined = store.localSubscribedArtists +
            if (!isLocalOnly && online.ytSignedIn) store.ytSubscribedArtists else emptyList()
        val subscribedByNorm = LinkedHashMap<String, YtMusicItem>()
        subscribedCombined.forEach { item ->
            val n = ArtistGrouping.normalizeKey(item.title)
            if (n.isNotBlank() && n != "unknown artist" && n !in hiddenArtists) {
                subscribedByNorm.putIfAbsent(n, item)
            }
        }

        val artistMap = LinkedHashMap<String, LibraryArtistCard>()
        nonDownloadArtists
            .filter { !it.name.equals("Unknown Artist", ignoreCase = true) }
            .forEach { art ->
                val norm = ArtistGrouping.normalizeKey(art.name)
                if (!isLocalOnly && norm in hiddenArtists) return@forEach
                val onlineStat = artistStats[norm]
                val subYt = subscribedByNorm[norm]
                val isSub = subYt != null
                val combinedPlays = art.totalPlays + (onlineStat?.playCount ?: 0)
                artistMap[norm] = LibraryArtistCard(
                    stableKey = "art_$norm",
                    name = art.name,
                    subtitle = buildString {
                        if (isSub) append("Subscribed • ")
                        append("${art.songCount} ${if (art.songCount == 1) "song" else "songs"}")
                    },
                    artworkUrl = art.artworkUri ?: subYt?.artworkUrl,
                    songCount = art.songCount,
                    totalPlays = combinedPlays,
                    lastPlayedAtMs = onlineStat?.lastPlayedAtMs ?: 0L,
                    isSubscribed = isSub,
                    localArtist = art,
                    ytItem = if (!isLocalOnly) subYt else null
                )
            }

        if (!isLocalOnly) {
            subscribedByNorm.forEach { (norm, ytArt) ->
                if (norm !in artistMap && norm !in hiddenArtists) {
                    val onlineStat = artistStats[norm]
                    artistMap[norm] = LibraryArtistCard(
                        stableKey = "yt_art_$norm",
                        name = ytArt.title,
                        subtitle = "Subscribed artist",
                        artworkUrl = ytArt.artworkUrl,
                        songCount = 0,
                        totalPlays = onlineStat?.playCount ?: 0,
                        lastPlayedAtMs = onlineStat?.lastPlayedAtMs ?: 0L,
                        isSubscribed = true,
                        ytItem = ytArt
                    )
                }
            }
        }

        val artistCards = artistMap.values.sortedWith(
            compareByDescending<LibraryArtistCard> { it.isSubscribed }
                .thenByDescending { it.totalPlays }
                .thenByDescending { it.lastPlayedAtMs }
                .thenByDescending { it.songCount }
                .thenBy { it.name.lowercase() }
        )

        return LibrarySectionsUiState(
            mode = mode,
            likedSongs = likedList,
            downloadedSongs = downloads,
            nivakPlaylists = nivakCards,
            ytMusicPlaylists = ytCards,
            spotifyPlaylists = spotifyCards,
            albums = albumCards,
            artists = artistCards
        )
    }

    private fun buildMergedLikedSongs(
        local: LocalLibraryInputs,
        online: OnlineLibraryInputs,
        hideVideoSongs: Boolean,
        localOnly: Boolean
    ): List<Song> {
        val localByKey = LinkedHashMap<String, Song>(local.songs.size)
        local.songs.forEach { s ->
            localByKey.putIfAbsent(OnlineLibraryStore.trackDedupeKey(s.title, s.artist), s)
        }

        val seenVideoIds = HashSet<String>()
        val seenTrackKeys = HashSet<String>()
        val merged = mutableListOf<Song>()

        // 1. Local Nivak DB liked songs
        local.likedSongs.forEach { s ->
            val key = OnlineLibraryStore.trackDedupeKey(s.title, s.artist)
            if (seenTrackKeys.add(key)) {
                merged.add(s)
            }
        }

        // Helper for online likes (Nivak online likes, YT Music VLLM, Spotify saved tracks)
        fun collectOnlineItems(items: List<YtMusicItem>) {
            for (raw in items) {
                val resolved = raw.resolveAudioOnly(hideVideoSongs) ?: raw
                val key = OnlineLibraryStore.trackDedupeKey(resolved.title, resolved.artist)
                val vid = resolved.id.takeIf { it.length == 11 }
                if (vid != null && vid in seenVideoIds) continue
                if (key in seenTrackKeys) continue

                val localMatch = localByKey[key]
                if (localOnly) {
                    if (localMatch != null) {
                        seenTrackKeys.add(key)
                        if (vid != null) seenVideoIds.add(vid)
                        merged.add(localMatch.copy(isLiked = true))
                    }
                } else {
                    seenTrackKeys.add(key)
                    if (vid != null) seenVideoIds.add(vid)
                    merged.add(
                        localMatch?.copy(isLiked = true) ?: ytItemToLikedSong(resolved)
                    )
                }
            }
        }

        collectOnlineItems(online.store.onlineLikedSongs)
        if (online.ytSignedIn) collectOnlineItems(online.ytLiked)
        collectOnlineItems(online.store.spotifyLikedSongs)

        return merged
    }

    private fun computeDownloadedSongs(
        allSongs: List<Song>,
        plInputs: PlaylistLibraryInputs
    ): List<Song> {
        val dirLabel = plInputs.customDownloadDirLabel.trim()
        return allSongs.filter { s ->
            val path = "${s.filePath} ${s.folderPath} ${s.folderName}"
            path.contains("NivakDownloads", ignoreCase = true) ||
                (dirLabel.isNotBlank() && s.folderPath.contains(dirLabel, ignoreCase = true)) ||
                s.folderName.equals("Downloads", ignoreCase = true) ||
                s.folderPath.contains("/Download", ignoreCase = true) ||
                OnlineLibraryStore.trackDedupeKey(s.title, s.artist) in plInputs.completedDownloadKeys
        }.sortedByDescending { it.dateAddedSec }
    }

    private fun ytItemToLikedSong(item: YtMusicItem): Song {
        val stableId = -((abs("liked:${item.id}".hashCode().toLong()) % 700_000_000L) + 300_000_000L)
        val isSpotifyStub = item.id.startsWith("spotify:")
        val uri = if (isSpotifyStub) "spotify-track://${item.id.removePrefix("spotify:")}" else SourceManager.lazyStreamUri(item.id)
        return Song(
            id = stableId,
            title = item.title,
            artist = item.artist.ifBlank { "Unknown Artist" },
            album = item.album.ifBlank { "Liked Music" },
            albumArtist = item.artist.ifBlank { "Unknown Artist" },
            albumId = stableId,
            genre = "",
            year = 0,
            trackNumber = 0,
            durationMs = item.durationSec * 1000L,
            contentUri = uri,
            artworkUri = BitChordParser.upgradeArtworkUrl(item.artworkUrl) ?: item.artworkUrl,
            filePath = if (isSpotifyStub) uri else "ytmusic://${item.id}",
            folderPath = if (isSpotifyStub) uri else "ytmusic://${item.id}",
            folderName = if (isSpotifyStub) "Spotify" else "YouTube Music",
            fileSizeBytes = 0L,
            dateAddedSec = System.currentTimeMillis() / 1000L,
            codec = "OPUS",
            bitrateKbps = 128,
            sampleRateHz = 48000,
            bitDepth = 16,
            isLossless = false,
            isLiked = true
        )
    }

    private fun List<LibraryPlaylistCard>.sortPlaylistsRecentsAndPlays(): List<LibraryPlaylistCard> =
        sortedWith(
            compareByDescending<LibraryPlaylistCard> { it.lastPlayedAtMs }
                .thenByDescending { it.totalPlays }
                .thenByDescending { it.createdAtMs }
                .thenBy { it.title.lowercase() }
        )

    fun setLibraryMode(mode: LibraryMode) {
        _libraryMode.value = mode
        onlineLibraryStore.setPreferredMode(mode.name)
    }

    fun openSectionDetail(section: LibrarySectionType) {
        _detailQuery.value = ""
        _detailSection.value = section
    }

    fun closeSectionDetail() {
        _detailQuery.value = ""
        _detailSection.value = null
    }

    fun setDetailSort(sort: LibraryDetailSort) {
        _detailSort.value = sort
    }

    fun toggleDetailLayout() {
        _detailLayout.value = if (_detailLayout.value == LibraryViewLayout.LIST) {
            LibraryViewLayout.GRID
        } else {
            LibraryViewLayout.LIST
        }
    }

    fun setDetailQuery(query: String) {
        _detailQuery.value = query
    }

    fun recordPlaylistOpened(statKey: String) {
        onlineLibraryStore.recordPlaylistPlay(statKey)
    }

    fun selectFilter(filter: LibraryFilter) {
        _selectedFilter.value = filter
    }

    fun selectSort(sort: LibrarySort) {
        _selectedSort.value = sort
    }

    fun createPlaylist(
        name: String,
        coverUri: String?,
        syncWithYtMusic: Boolean = true,
        privacy: YtPlaylistPrivacy = YtPlaylistPrivacy.PRIVATE,
        onYtSyncedCreated: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val id = playlistRepository.createPlaylist(name, coverUri)
            if (syncWithYtMusic && ytMusicAuthStore.currentSession().isSignedIn) {
                val remoteId = playlistSyncManager.createSyncedRemotePlaylist(id, name, privacy)
                if (remoteId != null) {
                    onYtSyncedCreated()
                }
            }
        }
    }

    fun isPlaylistSyncedWithYt(playlistId: Long): Boolean =
        playlistSyncManager.isSyncedPlaylist(playlistId)

    fun renamePlaylist(playlistId: Long, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isBlank()) return
        viewModelScope.launch {
            playlistRepository.renamePlaylist(playlistId, trimmed)
            playlistSyncManager.enqueueRenamePlaylist(playlistId, trimmed)
        }
    }

    fun reorderPlaylistSong(playlistId: Long, fromIndex: Int, toIndex: Int, orderedSongs: List<Song>) {
        if (fromIndex == toIndex || fromIndex !in orderedSongs.indices || toIndex !in orderedSongs.indices) return
        viewModelScope.launch {
            val movedSong = orderedSongs[fromIndex]
            val reordered = orderedSongs.toMutableList().apply {
                val item = removeAt(fromIndex)
                add(toIndex, item)
            }
            val successor = reordered.getOrNull(toIndex + 1)
            playlistRepository.reorderSong(playlistId, fromIndex, toIndex)
            playlistSyncManager.enqueueMoveSong(playlistId, movedSong, successor)
        }
    }

    fun removeSongFromPlaylist(playlistId: Long, song: Song) {
        viewModelScope.launch {
            when {
                importedPlaylistStore.isImportedPlaylist(playlistId) -> {
                    importedPlaylistStore.removeSongFromPlaylist(playlistId, song.id)
                }
                !telegramPlaylistStore.isTelegramPlaylist(playlistId) -> {
                    playlistRepository.removeSongFromPlaylist(playlistId, song.id)
                    playlistSyncManager.enqueueRemoveSong(playlistId, song)
                }
            }
        }
    }

    fun deletePlaylist(playlistId: Long, deleteRemoteYtToo: Boolean = false, onYtDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            when {
                importedPlaylistStore.isImportedPlaylist(playlistId) -> {
                    importedPlaylistStore.deletePlaylist(playlistId)
                }
                telegramPlaylistStore.isTelegramPlaylist(playlistId) -> {
                    telegramPlaylistStore.removePlaylist(playlistId)
                }
                else -> {
                    if (deleteRemoteYtToo) {
                        playlistSyncManager.deleteRemotePlaylistConfirmed(localPlaylistId = playlistId)
                        onYtDeleted()
                    } else {
                        playlistSyncManager.unlinkLocalPlaylist(playlistId)
                    }
                    playlistRepository.deletePlaylist(playlistId)
                }
            }
        }
    }

    fun deleteYtPlaylistConfirmed(browseId: String, onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            val clean = browseId.removePrefix("VL")
            val ok = playlistSyncManager.deleteRemotePlaylistConfirmed(ytPlaylistId = browseId)
            onlineLibraryStore.removeSpotifyPlaylistRecord(clean)
            if (ok) onDeleted()
        }
    }

    fun deletePlaylistCard(
        card: LibraryPlaylistCard,
        deleteRemoteYtToo: Boolean,
        onYtDeleted: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val localPl = card.localPlaylist
            if (localPl != null) {
                deletePlaylist(localPl.id, deleteRemoteYtToo = deleteRemoteYtToo, onYtDeleted = onYtDeleted)
            }
            val spId = card.spotifyPlaylistId
            if (!spId.isNullOrBlank()) {
                onlineLibraryStore.removeSpotifyPlaylistRecord(spId)
            }
            val ytItem = card.ytItem
            if (ytItem != null) {
                val bid = (ytItem.browseId ?: ytItem.id).trim()
                val clean = bid.removePrefix("VL")
                onlineLibraryStore.removeSpotifyPlaylistRecord(clean)
                if (deleteRemoteYtToo && bid.isNotBlank()) {
                    val ok = playlistSyncManager.deleteRemotePlaylistConfirmed(ytPlaylistId = bid)
                    if (ok) onYtDeleted()
                }
            }
        }
    }

    fun removeSongFromPlaylist(playlistId: Long, songId: Long) {
        viewModelScope.launch {
            when {
                importedPlaylistStore.isImportedPlaylist(playlistId) -> {
                    importedPlaylistStore.removeSongFromPlaylist(playlistId, songId)
                }
                !telegramPlaylistStore.isTelegramPlaylist(playlistId) -> {
                    playlistRepository.removeSongFromPlaylist(playlistId, songId)
                }
            }
        }
    }

    fun songsForPlaylist(playlistId: Long): Flow<List<Song>> =
        when {
            importedPlaylistStore.isImportedPlaylist(playlistId) -> {
                importedPlaylistStore.observeSongsForPlaylist(playlistId)
            }
            telegramPlaylistStore.isTelegramPlaylist(playlistId) -> {
                telegramPlaylistStore.observeSongsForPlaylist(playlistId)
            }
            else -> {
                playlistRepository.observeSongsInPlaylist(playlistId)
            }
        }

    fun observePlaylist(playlistId: Long): Flow<Playlist?> =
        when {
            importedPlaylistStore.isImportedPlaylist(playlistId) -> {
                importedPlaylistStore.observePlaylist(playlistId)
            }
            telegramPlaylistStore.isTelegramPlaylist(playlistId) -> {
                telegramPlaylistStore.observePlaylist(playlistId)
            }
            else -> {
                playlistRepository.observePlaylist(playlistId)
            }
        }

    fun updatePlaylistCover(playlistId: Long, coverUri: String?) {
        viewModelScope.launch {
            if (importedPlaylistStore.isImportedPlaylist(playlistId)) {
                importedPlaylistStore.updatePlaylistCover(playlistId, coverUri)
            } else {
                playlistRepository.updatePlaylistCover(playlistId, coverUri)
            }
        }
    }

    /**
     * Loads up to 15 relevant track suggestions for a user-created playlist (from YT Music
     * playlist suggestions if synced, YT Music Up Next radio seeded by playlist tracks,
     * playlist-title song search, or local library fallback when offline).
     */
    suspend fun loadPlaylistSuggestions(
        playlistId: Long,
        playlistTitle: String,
        currentSongs: List<Song>,
        excludedKeys: Set<String> = emptySet()
    ): List<YtMusicItem> = withContext(kotlinx.coroutines.Dispatchers.IO) {
        val existingVids = currentSongs.mapNotNullTo(HashSet()) { s ->
            when {
                s.filePath.startsWith("ytmusic://") -> s.filePath.removePrefix("ytmusic://").takeIf { it.isNotBlank() }
                s.contentUri.startsWith("nivak-stream://ytmusic/") -> s.contentUri.removePrefix("nivak-stream://ytmusic/").takeIf { it.isNotBlank() }
                else -> null
            }
        }
        val existingSigs = currentSongs.mapTo(HashSet()) { s ->
            "${FuzzySearchEngine.normalize(s.title)}::${FuzzySearchEngine.normalize(s.artist)}"
        }

        fun isExcluded(item: YtMusicItem): Boolean {
            if (item.kind != YtMusicItemKind.SONG || item.id.isBlank()) return true
            if (item.id in existingVids) return true
            val sig = "${FuzzySearchEngine.normalize(item.title)}::${FuzzySearchEngine.normalize(item.artist)}"
            if (sig in existingSigs) return true
            if (item.id in excludedKeys || sig in excludedKeys) return true
            return false
        }

        val hideVideos = settingsDataStore.settings.first().hideVideoSongs
        val pool = mutableListOf<YtMusicItem>()

        // 1. If synced with YT Music, fetch YT Music's own playlist suggestions first
        val linkedYtId = playlistSyncManager.linkedYtPlaylistId(playlistId)
        if (!linkedYtId.isNullOrBlank()) {
            val ytPage = runCatching {
                ytMusicClient.fetchCollectionPage(
                    browseId = linkedYtId,
                    requireAuth = ytMusicAuthStore.currentSession().isSignedIn,
                    followContinuations = false
                )
            }.getOrNull()
            ytPage?.suggestedTracks?.let(pool::addAll)
        }

        // 2. Seed YT Music Up Next radio from up to 2 tracks currently in the playlist
        if (pool.size < 10 && currentSongs.isNotEmpty()) {
            for (seedSong in currentSongs.take(2)) {
                val vid = when {
                    seedSong.filePath.startsWith("ytmusic://") -> seedSong.filePath.removePrefix("ytmusic://")
                    seedSong.contentUri.startsWith("nivak-stream://ytmusic/") -> seedSong.contentUri.removePrefix("nivak-stream://ytmusic/")
                    else -> runCatching { ytMusicClient.findVideoId(seedSong.title, seedSong.artist) }.getOrNull()
                }?.takeIf { it.length == 11 } ?: continue

                val upNext = runCatching {
                    ytMusicClient.fetchWatchQueue(videoId = vid, playlistId = "RDAMVM$vid").tracks
                }.getOrDefault(emptyList())
                pool.addAll(upNext)
                if (pool.size >= 16) break
            }
        }

        // 3. If playlist is new/empty or needs more suggestions, query Songs by playlist title
        if (pool.size < 8) {
            val cleanTitle = playlistTitle.trim()
            val query = if (cleanTitle.isNotBlank() &&
                !cleanTitle.equals("New playlist", true) &&
                !cleanTitle.equals("My Playlist", true) &&
                !cleanTitle.equals("Playlist", true)
            ) {
                cleanTitle
            } else {
                "top hits"
            }
            val searched = runCatching {
                ytMusicClient.search(query, OnlineSearchFilter.SONGS, hideVideoSongs = hideVideos).songs
            }.getOrDefault(emptyList())
            pool.addAll(searched)
        }

        val resolvedOnline = pool
            .mapNotNull { it.resolveAudioOnly(hideVideos) }
            .filterNot(::isExcluded)
            .distinctBy { "${FuzzySearchEngine.normalize(it.title)}::${FuzzySearchEngine.normalize(it.artist)}" }
            .take(15)

        if (resolvedOnline.isNotEmpty()) return@withContext resolvedOnline

        // 4. Offline fallback using local tracks not already inside this playlist
        val localAll = musicRepository.allSongs.first()
        localAll
            .filter { s ->
                val sig = "${FuzzySearchEngine.normalize(s.title)}::${FuzzySearchEngine.normalize(s.artist)}"
                sig !in existingSigs && sig !in excludedKeys && s.id.toString() !in excludedKeys
            }
            .take(12)
            .map { s ->
                YtMusicItem(
                    id = s.id.toString(),
                    title = s.title,
                    subtitle = s.artist,
                    artist = s.artist,
                    album = s.album,
                    artworkUrl = s.artworkUri,
                    durationSec = (s.durationMs / 1000L).toInt(),
                    kind = YtMusicItemKind.SONG,
                    browseId = "local_song:${s.id}"
                )
            }
    }

    fun addSuggestedItemToPlaylist(playlistId: Long, suggestion: YtMusicItem) {
        viewModelScope.launch {
            val localId = suggestion.browseId?.takeIf { it.startsWith("local_song:") }
                ?.removePrefix("local_song:")?.toLongOrNull()
            val song = if (localId != null) {
                musicRepository.getSongById(localId)
            } else {
                val stableId = -((abs("ytmusic:${suggestion.id}".hashCode().toLong()) % 900_000_000L) + 20_000_000L)
                Song(
                    id = stableId,
                    title = suggestion.title,
                    artist = suggestion.artist.ifBlank { "Unknown Artist" },
                    album = suggestion.album.ifBlank { "YouTube Music" },
                    albumArtist = suggestion.artist.ifBlank { "Unknown Artist" },
                    albumId = stableId,
                    genre = "",
                    year = 0,
                    trackNumber = 0,
                    durationMs = suggestion.durationSec * 1000L,
                    contentUri = SourceManager.lazyStreamUri(suggestion.id),
                    artworkUri = BitChordParser.upgradeArtworkUrl(suggestion.artworkUrl) ?: suggestion.artworkUrl,
                    filePath = "ytmusic://${suggestion.id}",
                    folderPath = "ytmusic://${suggestion.id}",
                    folderName = "YouTube Music",
                    fileSizeBytes = 0L,
                    dateAddedSec = System.currentTimeMillis() / 1000L,
                    codec = "OPUS",
                    bitrateKbps = 128,
                    sampleRateHz = 48000,
                    bitDepth = 16,
                    isLossless = false
                ).also { musicRepository.upsertOnlineSong(it) }
            } ?: return@launch

            playlistRepository.addSongToPlaylist(playlistId, song.id)
            onlineLibraryStore.recordPlaylistUpdated("local:$playlistId")
            playlistSyncManager.linkedYtPlaylistId(playlistId)?.let { ytId ->
                val clean = ytId.removePrefix("VL")
                onlineLibraryStore.recordPlaylistUpdated("yt:VL$clean")
                onlineLibraryStore.recordPlaylistUpdated("yt:$clean")
            }
            playlistSyncManager.enqueueAddSong(playlistId, song)
            playbackController.showStatusMessage("Added ${suggestion.title} to playlist")
        }
    }

    fun isImportedPlaylist(playlistId: Long): Boolean =
        importedPlaylistStore.isImportedPlaylist(playlistId)

    suspend fun searchFixMatchCandidates(query: String): List<YtMusicItem> {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return emptyList()
        val allowVideos = !settingsDataStore.settings.first().hideVideoSongs
        return runCatching {
            val songRes = ytMusicClient.search(trimmed, OnlineSearchFilter.SONGS, hideVideoSongs = false).songs.take(10)
            if (songRes.isNotEmpty() || !allowVideos) {
                songRes
            } else {
                ytMusicClient.search(trimmed, OnlineSearchFilter.ALL, hideVideoSongs = false).songs.take(10)
            }
        }.getOrDefault(emptyList())
    }

    fun fixImportedSongMatch(playlistId: Long, oldSong: Song, replacement: YtMusicItem) {
        viewModelScope.launch {
            if (importedPlaylistStore.isImportedPlaylist(playlistId)) {
                val oldVid = oldSong.filePath.removePrefix("ytmusic://").takeIf { it.isNotBlank() }
                importedPlaylistStore.replaceTrackInPlaylist(playlistId, oldSong.id, oldVid, replacement)
                onlineLibraryStore.recordPlaylistUpdated("local:$playlistId")
            }
        }
    }

    fun startSpotifyImport(
        link: String,
        languagePref: ImportLanguagePreference,
        manualLanguage: String,
        privacy: YtPlaylistPrivacy,
        onYtPlaylistCreated: () -> Unit = {}
    ) {
        spotifyImportJob?.cancel()
        spotifyImportJob = viewModelScope.launch {
            SpotifyPlaylistImporter.clearStaleMatchCacheIfNeeded(context)
            val allowVideos = !settingsDataStore.settings.first().hideVideoSongs
            _spotifyImportState.value = SpotifyImportUiState(
                phase = SpotifyImportPhase.FETCHING_PLAYLIST,
                selectedPrivacy = privacy
            )
            try {
                val playlistData = spotifyPlaylistImporter.fetchPublicPlaylist(link)
                val tracks = playlistData.tracks
                if (tracks.isEmpty()) {
                    _spotifyImportState.value = SpotifyImportUiState(
                        phase = SpotifyImportPhase.ERROR,
                        selectedPrivacy = privacy,
                        errorMessage = "This Spotify playlist contains no tracks or is private."
                    )
                    return@launch
                }

                _spotifyImportState.value = SpotifyImportUiState(
                    phase = SpotifyImportPhase.MATCHING_TRACKS,
                    playlistTitle = playlistData.title,
                    totalTracks = tracks.size,
                    processedTracks = 0,
                    matchedCount = 0,
                    selectedPrivacy = privacy
                )

                val outcomeSlots = arrayOfNulls<SpotifyPlaylistImporter.SpotifyMatchOutcome?>(tracks.size)
                val processedCounter = AtomicInteger(0)
                val matchedCounter = AtomicInteger(0)
                val semaphore = Semaphore(4)

                coroutineScope {
                    tracks.mapIndexed { idx, track ->
                        async(Dispatchers.IO) {
                            semaphore.withPermit {
                                val outcome = spotifyPlaylistImporter.matchTrackWithCandidates(
                                    track = track,
                                    languagePref = languagePref,
                                    manualLanguage = manualLanguage,
                                    allowVideos = allowVideos
                                )
                                outcomeSlots[idx] = outcome
                                val processed = processedCounter.incrementAndGet()
                                val matched = if (outcome.matched != null) {
                                    matchedCounter.incrementAndGet()
                                } else {
                                    matchedCounter.get()
                                }
                                _spotifyImportState.update { st ->
                                    if (st.phase == SpotifyImportPhase.MATCHING_TRACKS) {
                                        st.copy(processedTracks = processed, matchedCount = matched)
                                    } else {
                                        st
                                    }
                                }
                            }
                        }
                    }.awaitAll()
                }

                val matchedOrdered = ArrayList<YtMusicItem>(tracks.size)
                val unmatchedOrdered = ArrayList<SpotifyTrackItem>()
                val unmatchedCandidates = ArrayList<UnmatchedTrackCandidates>()
                for (i in tracks.indices) {
                    val outcome = outcomeSlots[i]
                    val m = outcome?.matched
                    if (m != null) {
                        matchedOrdered.add(m)
                    } else {
                        unmatchedOrdered.add(tracks[i])
                        unmatchedCandidates.add(
                            UnmatchedTrackCandidates(
                                track = tracks[i],
                                candidates = outcome?.candidates.orEmpty()
                            )
                        )
                    }
                }

                if (matchedOrdered.isEmpty() && unmatchedCandidates.isEmpty()) {
                    _spotifyImportState.value = SpotifyImportUiState(
                        phase = SpotifyImportPhase.ERROR,
                        playlistTitle = playlistData.title,
                        totalTracks = tracks.size,
                        processedTracks = tracks.size,
                        matchedCount = 0,
                        unmatchedTracks = unmatchedOrdered,
                        unmatchedWithCandidates = unmatchedCandidates,
                        selectedPrivacy = privacy,
                        errorMessage = "Could not match any tracks from \"${playlistData.title}\" on YouTube Music."
                    )
                    return@launch
                }

                _spotifyImportState.update {
                    it.copy(
                        phase = SpotifyImportPhase.SAVING_PLAYLIST,
                        processedTracks = tracks.size,
                        matchedCount = matchedOrdered.size
                    )
                }

                val signedIn = ytMusicAuthStore.session.value.isSignedIn
                val savedToYt: Boolean
                var savedLocalId: Long? = null
                var savedYtBrowseId: String? = null
                if (signedIn) {
                    val createdPlaylistId = ytMusicClient.createPlaylist(
                        title = playlistData.title,
                        privacyStatus = privacy.apiValue
                    ) ?: throw SpotifyFetchException.NetworkError(
                        "Failed to create playlist on YouTube Music. Please check your connection or sign in again."
                    )
                    if (matchedOrdered.isNotEmpty()) {
                        val added = ytMusicClient.addVideosToPlaylist(
                            playlistId = createdPlaylistId,
                            videoIds = matchedOrdered.map { it.id }
                        )
                        if (!added) {
                            throw SpotifyFetchException.NetworkError(
                                "Created \"${playlistData.title}\" on YouTube Music, but some tracks failed to add."
                            )
                        }
                    }
                    onlineLibraryStore.markYtPlaylistAsSpotifyImported(
                        browseId = createdPlaylistId,
                        name = playlistData.title,
                        artworkUrl = playlistData.coverUrl,
                        trackCount = matchedOrdered.size
                    )
                    val cleanCreated = createdPlaylistId.removePrefix("VL")
                    onlineLibraryStore.recordPlaylistUpdated("yt:VL$cleanCreated")
                    onlineLibraryStore.recordPlaylistUpdated("yt:$cleanCreated")
                    savedToYt = true
                    savedYtBrowseId = createdPlaylistId
                    onYtPlaylistCreated()
                } else {
                    val localPid = importedPlaylistStore.saveImportedPlaylist(
                        name = playlistData.title,
                        coverUri = playlistData.coverUrl,
                        matchedTracks = matchedOrdered
                    )
                    onlineLibraryStore.recordPlaylistUpdated("local:$localPid")
                    savedLocalId = localPid
                    savedToYt = false
                }

                _spotifyImportState.value = SpotifyImportUiState(
                    phase = SpotifyImportPhase.COMPLETED,
                    playlistTitle = playlistData.title,
                    totalTracks = tracks.size,
                    processedTracks = tracks.size,
                    matchedCount = matchedOrdered.size,
                    savedToYtMusic = savedToYt,
                    savedLocalPlaylistId = savedLocalId,
                    savedYtBrowseId = savedYtBrowseId,
                    selectedPrivacy = privacy,
                    unmatchedTracks = unmatchedOrdered,
                    unmatchedWithCandidates = unmatchedCandidates
                )
            } catch (_: CancellationException) {
                if (_spotifyImportState.value.isRunning) {
                    _spotifyImportState.value = SpotifyImportUiState()
                }
            } catch (e: SpotifyFetchException) {
                _spotifyImportState.value = SpotifyImportUiState(
                    phase = SpotifyImportPhase.ERROR,
                    selectedPrivacy = privacy,
                    errorMessage = e.message ?: "Failed to import Spotify playlist."
                )
            } catch (e: Exception) {
                _spotifyImportState.value = SpotifyImportUiState(
                    phase = SpotifyImportPhase.ERROR,
                    selectedPrivacy = privacy,
                    errorMessage = e.message?.takeIf { it.isNotBlank() }
                        ?: "Unexpected error while importing Spotify playlist."
                )
            }
        }
    }

    fun chooseUnmatchedCandidate(
        track: SpotifyTrackItem,
        candidate: YtMusicItem,
        onYtPlaylistUpdated: () -> Unit = {}
    ) {
        val state = _spotifyImportState.value
        if (state.phase != SpotifyImportPhase.COMPLETED) return
        viewModelScope.launch {
            if (state.savedToYtMusic && !state.savedYtBrowseId.isNullOrBlank()) {
                val ok = ytMusicClient.addVideosToPlaylist(state.savedYtBrowseId, listOf(candidate.id))
                if (!ok) return@launch
                val cleanBid = state.savedYtBrowseId.removePrefix("VL")
                onlineLibraryStore.recordPlaylistUpdated("yt:VL$cleanBid")
                onlineLibraryStore.recordPlaylistUpdated("yt:$cleanBid")
                onYtPlaylistUpdated()
            } else if (state.savedLocalPlaylistId != null) {
                importedPlaylistStore.appendTrackToPlaylist(state.savedLocalPlaylistId, candidate)
                onlineLibraryStore.recordPlaylistUpdated("local:${state.savedLocalPlaylistId}")
            } else {
                return@launch
            }
            _spotifyImportState.update { st ->
                st.copy(
                    matchedCount = st.matchedCount + 1,
                    unmatchedTracks = st.unmatchedTracks.filterNot { it === track || (it.title == track.title && it.artistSummary == track.artistSummary) },
                    unmatchedWithCandidates = st.unmatchedWithCandidates.filterNot { it.track === track || (it.track.title == track.title && it.track.artistSummary == track.artistSummary) }
                )
            }
        }
    }

    fun cancelSpotifyImport() {
        spotifyImportJob?.cancel()
        spotifyImportJob = null
        _spotifyImportState.value = SpotifyImportUiState()
    }

    fun resetSpotifyImport() {
        if (!_spotifyImportState.value.isRunning) {
            _spotifyImportState.value = SpotifyImportUiState()
        }
    }

    fun startYouTubeImport(
        link: String,
        privacy: YtPlaylistPrivacy,
        joinIfCollaborative: Boolean = true,
        onYtPlaylistUpdated: () -> Unit = {}
    ) {
        if (_youtubeImportState.value.isRunning) return
        youtubeImportJob?.cancel()
        youtubeImportJob = viewModelScope.launch {
            _youtubeImportState.value = YouTubeImportUiState(
                phase = YouTubeImportPhase.FETCHING,
                selectedPrivacy = privacy
            )
            try {
                val parsed = YouTubePlaylistImporter.extractPlaylistLink(link)
                    ?: throw IllegalArgumentException("Paste a valid YouTube or YouTube Music playlist link.")
                val signedIn = ytMusicAuthStore.currentSession().isSignedIn

                if (joinIfCollaborative && !parsed.joinToken.isNullOrBlank() && signedIn) {
                    _youtubeImportState.update { it.copy(phase = YouTubeImportPhase.SAVING) }
                    val joined = ytMusicClient.joinCollaborativePlaylist(parsed.playlistId, parsed.joinToken)
                    if (!joined) {
                        throw IllegalStateException("Could not join collaborative playlist. The invite link may have expired or collaboration is closed.")
                    }
                    val page = runCatching {
                        ytMusicClient.fetchCollectionPage(parsed.browseId, requireAuth = true, followContinuations = false)
                    }.getOrNull()
                    onlineLibraryStore.recordPlaylistUpdated("yt:VL${parsed.playlistId}")
                    onlineLibraryStore.recordPlaylistUpdated("yt:${parsed.playlistId}")
                    onYtPlaylistUpdated()
                    _youtubeImportState.value = YouTubeImportUiState(
                        phase = YouTubeImportPhase.COMPLETED,
                        playlistTitle = page?.title?.ifBlank { "Collaborative Playlist" } ?: "Collaborative Playlist",
                        trackCount = page?.tracks?.size ?: 0,
                        joinedCollaboration = true,
                        savedToYtMusic = true,
                        selectedPrivacy = privacy
                    )
                    return@launch
                }

                val fetched = youTubePlaylistImporter.fetchPlaylistForImport(link)
                _youtubeImportState.update {
                    it.copy(
                        phase = YouTubeImportPhase.SAVING,
                        playlistTitle = fetched.title,
                        trackCount = fetched.tracks.size
                    )
                }

                val savedYt = if (signedIn) {
                    val createdId = ytMusicClient.createPlaylist(title = fetched.title, privacyStatus = privacy.apiValue)
                        ?: throw IllegalStateException("Failed to create playlist on YouTube Music.")
                    val videoIds = fetched.tracks.map { it.id }.filter { it.isNotBlank() }
                    val ok = if (videoIds.isEmpty()) true else ytMusicClient.addVideosToPlaylist(createdId, videoIds)
                    if (!ok) {
                        throw IllegalStateException("Created \"${fetched.title}\", but failed to add some tracks.")
                    }
                    val clean = createdId.removePrefix("VL")
                    onlineLibraryStore.recordPlaylistUpdated("yt:VL$clean")
                    onlineLibraryStore.recordPlaylistUpdated("yt:$clean")
                    onYtPlaylistUpdated()
                    true
                } else {
                    val localPid = importedPlaylistStore.saveImportedPlaylist(
                        name = fetched.title,
                        coverUri = fetched.coverUrl,
                        matchedTracks = fetched.tracks
                    )
                    onlineLibraryStore.recordPlaylistUpdated("local:$localPid")
                    false
                }

                _youtubeImportState.value = YouTubeImportUiState(
                    phase = YouTubeImportPhase.COMPLETED,
                    playlistTitle = fetched.title,
                    trackCount = fetched.tracks.size,
                    joinedCollaboration = false,
                    savedToYtMusic = savedYt,
                    selectedPrivacy = privacy
                )
            } catch (_: CancellationException) {
                if (_youtubeImportState.value.isRunning) {
                    _youtubeImportState.value = YouTubeImportUiState()
                }
            } catch (e: Exception) {
                _youtubeImportState.value = YouTubeImportUiState(
                    phase = YouTubeImportPhase.ERROR,
                    selectedPrivacy = privacy,
                    errorMessage = e.message?.takeIf { it.isNotBlank() } ?: "Could not import YouTube playlist."
                )
            }
        }
    }

    fun cancelYouTubeImport() {
        youtubeImportJob?.cancel()
        youtubeImportJob = null
        _youtubeImportState.value = YouTubeImportUiState()
    }

    fun resetYouTubeImport() {
        if (!_youtubeImportState.value.isRunning) {
            _youtubeImportState.value = YouTubeImportUiState()
        }
    }

    fun toggleFolderExclusion(folderPath: String, exclude: Boolean) {
        viewModelScope.launch {
            settingsDataStore.toggleExcludedFolder(folderPath, exclude)
        }
    }

    fun rescanLibrary() {
        viewModelScope.launch {
            val selected = settingsDataStore.settings.first().localMusicFolders
            if (selected.isEmpty()) {
                return@launch
            }
            musicRepository.scanLibrary(forceFullRescan = false)
        }
    }

    fun songsForAlbum(albumKey: String): Flow<List<Song>> = musicRepository.allSongs.map { list ->
        ArtistGrouping.songsForAlbum(list, albumKey).sortedBy { it.trackNumber }
    }

    fun songsForArtist(artistName: String): Flow<List<Song>> = musicRepository.allSongs.map { list ->
        ArtistGrouping.songsForArtist(list, artistName).sortedByDescending { it.playCount }
    }

    fun songsForFolder(folderPath: String): Flow<List<Song>> = musicRepository.allSongs.map { list ->
        list.filter { it.folderPath == folderPath }.sortedBy { it.title.lowercase() }
    }

    fun removeOnlineAlbumCard(card: LibraryAlbumCard) {
        card.localAlbum?.let { onlineLibraryStore.hideOnlineAlbum(albumOnlineKey(it.title, it.artist)) }
        card.ytItem?.let { onlineLibraryStore.hideOnlineAlbum(albumOnlineKey(it.title, it.artist)) }
        onlineLibraryStore.hideOnlineAlbum(albumOnlineKey(card.title, ""))
        onlineLibraryStore.hideOnlineAlbum(card.stableKey)
        playbackController.showStatusMessage("Removed \"${card.title}\"")
    }

    fun removeOnlineArtistCard(card: LibraryArtistCard) {
        onlineLibraryStore.removeOnlineArtist(card.name, card.ytItem?.browseId)
        playbackController.showStatusMessage("Removed \"${card.name}\"")
    }

    suspend fun localSongsForAlbumCard(card: LibraryAlbumCard): List<Song> {
        val all = musicRepository.allSongs.first()
        val downloadIds = sectionsState.value.downloadedSongs.map { it.id }.toHashSet()
        val nonDownloads = all.filterNot { it.id in downloadIds }
        val alb = card.localAlbum
        return if (alb != null) {
            ArtistGrouping.songsForAlbum(nonDownloads, alb.key)
                .ifEmpty { ArtistGrouping.songsForAlbum(all, alb.key) }
        } else {
            val targetTitle = FuzzySearchEngine.normalize(card.title)
            nonDownloads.filter { FuzzySearchEngine.normalize(it.album) == targetTitle }
        }
    }

    suspend fun localSongsForArtistCard(card: LibraryArtistCard): List<Song> {
        val all = musicRepository.allSongs.first()
        val downloadIds = sectionsState.value.downloadedSongs.map { it.id }.toHashSet()
        val nonDownloads = all.filterNot { it.id in downloadIds }
        return ArtistGrouping.songsForArtist(nonDownloads, card.name)
            .ifEmpty { ArtistGrouping.songsForArtist(all, card.name) }
    }

    fun onLocalSongsDeletedFromSystem(songIds: List<Long>, label: String) {
        viewModelScope.launch {
            songIds.forEach { id ->
                playbackController.onSongDeleted(id)
                musicRepository.removeSongRecord(id)
            }
            playbackController.showStatusMessage("Deleted $label")
        }
    }

    fun deleteLocalSongsLegacy(songs: List<Song>, label: String) {
        viewModelScope.launch {
            var deletedCount = 0
            songs.forEach { song ->
                if (musicRepository.deleteSongFromDeviceLegacy(song)) {
                    deletedCount++
                    playbackController.onSongDeleted(song.id)
                }
            }
            playbackController.showStatusMessage(
                if (deletedCount > 0) "Deleted $label" else "Unable to delete files"
            )
        }
    }

    private fun albumOnlineKey(title: String, artist: String): String =
        "${FuzzySearchEngine.normalize(title)}::${FuzzySearchEngine.normalize(artist)}"

    private data class LocalLibraryInputs(
        val songs: List<Song>,
        val likedSongs: List<Song>,
        val albums: List<Album>,
        val artists: List<Artist>
    )

    private data class PlaylistLibraryInputs(
        val nivakPlaylists: List<Playlist>,
        val telegramPlaylists: List<Playlist>,
        val importedRecords: List<com.nivak.player.data.repository.ImportedPlaylistRecord>,
        val completedDownloadKeys: Set<String>,
        val customDownloadDirLabel: String,
        val hideVideoSongs: Boolean
    )

    private data class OnlineLibraryInputs(
        val ytSignedIn: Boolean,
        val ytLiked: List<YtMusicItem>,
        val ytPlaylists: List<YtMusicItem>,
        val store: OnlineLibrarySnapshot
    )
}
