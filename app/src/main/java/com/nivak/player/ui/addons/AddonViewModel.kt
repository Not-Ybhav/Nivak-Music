package com.nivak.player.ui.addons

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nivak.player.data.addons.AddonClient
import com.nivak.player.data.addons.AddonConnectionResult
import com.nivak.player.data.addons.AddonDownloadManager
import com.nivak.player.data.addons.AddonDownloadTask
import com.nivak.player.data.addons.AddonRepository
import com.nivak.player.data.addons.AddonResult
import com.nivak.player.data.addons.AddonSearchResults
import com.nivak.player.data.addons.AddonSearchTrack
import com.nivak.player.data.addons.BitChordAddon
import com.nivak.player.data.addons.BitChordParser
import com.nivak.player.data.preferences.SettingsDataStore
import com.nivak.player.data.ytmusic.CachedYtMusicFeed
import com.nivak.player.data.ytmusic.OnlineSearchFilter
import com.nivak.player.data.ytmusic.YtMusicArtistPage
import com.nivak.player.data.ytmusic.YtMusicAuthStore
import com.nivak.player.data.ytmusic.YtMusicClient
import com.nivak.player.data.ytmusic.YtMusicCollectionPage
import com.nivak.player.data.ytmusic.YtMusicFeedCache
import com.nivak.player.data.ytmusic.YtMusicHomeShelf
import com.nivak.player.data.ytmusic.YtMusicItem
import com.nivak.player.data.ytmusic.YtMusicItemKind
import com.nivak.player.data.ytmusic.YtMusicMood
import com.nivak.player.data.ytmusic.YtMusicSearchResponse
import com.nivak.player.data.ytmusic.YtMusicSession
import com.nivak.player.domain.model.Song
import com.nivak.player.player.PlaybackController
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import kotlin.math.abs

data class OnlineCollectionState(
    val title: String,
    val subtitle: String,
    val artworkUrl: String?,
    val tracks: List<YtMusicItem> = emptyList(),
    val isLoading: Boolean = true
)

enum class SearchSection(val label: String) {
    YOUTUBE("YouTube"),
    LIBRARY("Library"),
    ADDONS("Addons")
}

enum class SearchErrorState {
    NONE,
    NO_INTERNET,
    SERVER_ERROR
}

@HiltViewModel
class AddonViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val addonRepository: AddonRepository,
    private val addonClient: AddonClient,
    private val downloadManager: AddonDownloadManager,
    private val settingsDataStore: SettingsDataStore,
    private val playbackController: PlaybackController,
    private val ytMusicAuthStore: YtMusicAuthStore,
    private val ytMusicClient: YtMusicClient,
    private val ytMusicFeedCache: YtMusicFeedCache,
    private val sourceManager: com.nivak.player.data.sources.SourceManager
) : ViewModel() {

    val addons: StateFlow<List<BitChordAddon>> = addonRepository.addons
    val downloadTasks: StateFlow<List<AddonDownloadTask>> = downloadManager.tasks
    val ytSession: StateFlow<YtMusicSession> = ytMusicAuthStore.session

    val builtInYtMusicEnabled: StateFlow<Boolean> = settingsDataStore.settings
        .map { it.builtInYtMusicEnabled }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val downloadDirLabel: StateFlow<String> = settingsDataStore.settings
        .map { it.addonDownloadDirLabel }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")

    val defaultToAddonSearch: StateFlow<Boolean> = settingsDataStore.settings
        .map { it.defaultToAddonSearch }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val trackLengthToleranceSec: StateFlow<Int> = settingsDataStore.settings
        .map { it.addonTrackLengthToleranceSec }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 5)

    private val _ytHomeShelves = MutableStateFlow<List<YtMusicHomeShelf>>(emptyList())
    val ytHomeShelves: StateFlow<List<YtMusicHomeShelf>> = _ytHomeShelves.asStateFlow()

    private val _ytMoods = MutableStateFlow<List<YtMusicMood>>(emptyList())
    val ytMoods: StateFlow<List<YtMusicMood>> = _ytMoods.asStateFlow()

    private val _ytLikedSongs = MutableStateFlow<List<YtMusicItem>>(emptyList())
    val ytLikedSongs: StateFlow<List<YtMusicItem>> = _ytLikedSongs.asStateFlow()

    private val _ytPlaylists = MutableStateFlow<List<YtMusicItem>>(emptyList())
    val ytPlaylists: StateFlow<List<YtMusicItem>> = _ytPlaylists.asStateFlow()

    private val _showYtLogin = MutableStateFlow(false)
    val showYtLogin: StateFlow<Boolean> = _showYtLogin.asStateFlow()

    private val _onlineCollection = MutableStateFlow<OnlineCollectionState?>(null)
    val onlineCollection: StateFlow<OnlineCollectionState?> = _onlineCollection.asStateFlow()

    private val _onlinePlaylistPage = MutableStateFlow<YtMusicCollectionPage?>(null)
    val onlinePlaylistPage: StateFlow<YtMusicCollectionPage?> = _onlinePlaylistPage.asStateFlow()

    private val _onlineArtistPage = MutableStateFlow<YtMusicArtistPage?>(null)
    val onlineArtistPage: StateFlow<YtMusicArtistPage?> = _onlineArtistPage.asStateFlow()

    private val _isLoadingOnlinePage = MutableStateFlow(false)
    val isLoadingOnlinePage: StateFlow<Boolean> = _isLoadingOnlinePage.asStateFlow()

    private val _ytMenuSong = MutableStateFlow<YtMusicItem?>(null)
    val ytMenuSong: StateFlow<YtMusicItem?> = _ytMenuSong.asStateFlow()

    private val _onlineSearchFilter = MutableStateFlow(OnlineSearchFilter.ALL)
    val onlineSearchFilter: StateFlow<OnlineSearchFilter> = _onlineSearchFilter.asStateFlow()

    private val _ytSearchResults = MutableStateFlow(YtMusicSearchResponse())
    val ytSearchResults: StateFlow<YtMusicSearchResponse> = _ytSearchResults.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _isTestingConnection = MutableStateFlow(false)
    val isTestingConnection: StateFlow<Boolean> = _isTestingConnection.asStateFlow()

    private val _connectionTestResult = MutableStateFlow<AddonConnectionResult?>(null)
    val connectionTestResult: StateFlow<AddonConnectionResult?> = _connectionTestResult.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _isSearchingOnline = MutableStateFlow(false)
    val isSearchingOnline: StateFlow<Boolean> = _isSearchingOnline.asStateFlow()

    private val _isResolvingStream = MutableStateFlow(false)
    val isResolvingStream: StateFlow<Boolean> = _isResolvingStream.asStateFlow()

    private val _onlineResults = MutableStateFlow(AddonSearchResults())
    val onlineResults: StateFlow<AddonSearchResults> = _onlineResults.asStateFlow()

    private val _onlineSearchMode = MutableStateFlow(true)
    val onlineSearchMode: StateFlow<Boolean> = _onlineSearchMode.asStateFlow()

    private val _searchSection = MutableStateFlow(SearchSection.YOUTUBE)
    val searchSection: StateFlow<SearchSection> = _searchSection.asStateFlow()

    private val _searchSuggestions = MutableStateFlow<List<String>>(emptyList())
    val searchSuggestions: StateFlow<List<String>> = _searchSuggestions.asStateFlow()

    private val _ytSearchError = MutableStateFlow(SearchErrorState.NONE)
    val ytSearchError: StateFlow<SearchErrorState> = _ytSearchError.asStateFlow()

    private val _addonSearchError = MutableStateFlow(SearchErrorState.NONE)
    val addonSearchError: StateFlow<SearchErrorState> = _addonSearchError.asStateFlow()

    private val _likedOnlineKeys = MutableStateFlow<Set<String>>(emptySet())
    val likedOnlineKeys: StateFlow<Set<String>> = _likedOnlineKeys.asStateFlow()

    private var onlineSearchJob: Job? = null
    private var suggestJob: Job? = null
    private var feedRefreshJob: Job? = null
    private val searchSeq = AtomicLong(0L)
    private val suggestSeq = AtomicLong(0L)
    private var activeSearchCancelFlag = AtomicBoolean(false)
    private var appliedDefaultSearchMode = false
    private var lastFeedSessionKey: String = ""

    private fun currentFeedSessionKey(s: YtMusicSession = ytMusicAuthStore.session.value): String =
        if (s.isSignedIn) "signed:${s.accountHandle.ifBlank { s.cookie.take(24) }}" else "anon"

    init {
        val initialSession = ytMusicAuthStore.session.value
        val sessionKey = currentFeedSessionKey(initialSession)
        lastFeedSessionKey = sessionKey
        val cachedFeed = ytMusicFeedCache.load()
        if (cachedFeed.signedInKey == sessionKey) {
            if (cachedFeed.homeShelves.isNotEmpty()) _ytHomeShelves.value = cachedFeed.homeShelves
            if (cachedFeed.moods.isNotEmpty()) _ytMoods.value = cachedFeed.moods
            if (cachedFeed.likedSongs.isNotEmpty()) _ytLikedSongs.value = cachedFeed.likedSongs
            if (cachedFeed.playlists.isNotEmpty()) _ytPlaylists.value = cachedFeed.playlists
        }

        viewModelScope.launch {
            settingsDataStore.settings.collect { settings ->
                if (!appliedDefaultSearchMode) {
                    appliedDefaultSearchMode = true
                    if (settings.defaultToAddonSearch) {
                        _searchSection.value = SearchSection.ADDONS
                        _onlineSearchMode.value = true
                    } else {
                        _searchSection.value = SearchSection.YOUTUBE
                        _onlineSearchMode.value = true
                    }
                }
            }
        }
        // Fetch YouTube Music Home & Moods immediately (works anonymously and upgrades once signed in)
        refreshYtMusicAccountAndFeed()
        viewModelScope.launch {
            ytMusicAuthStore.session.collect { s ->
                val newKey = currentFeedSessionKey(s)
                if (newKey != lastFeedSessionKey) {
                    lastFeedSessionKey = newKey
                    if (s.isSignedIn) {
                        refreshYtMusicAccountAndFeed()
                    }
                }
            }
        }
    }

    // ── YouTube Music Optional Google Sign-In & Feeds ──

    fun openYtLogin() {
        _showYtLogin.value = true
    }

    fun closeYtLogin() {
        _showYtLogin.value = false
    }

    fun onYtSessionCaptured(session: YtMusicSession) {
        _showYtLogin.value = false
        ytMusicAuthStore.saveSession(session)
        lastFeedSessionKey = currentFeedSessionKey(session)
        playbackController.showStatusMessage("Signed in to YouTube Music!")
        refreshYtMusicAccountAndFeed()
    }

    fun signOutYtMusic() {
        ytMusicAuthStore.signOut()
        ytMusicFeedCache.clear()
        lastFeedSessionKey = "anon"
        _ytHomeShelves.value = emptyList()
        _ytLikedSongs.value = emptyList()
        _ytPlaylists.value = emptyList()
        playbackController.showStatusMessage("Signed out of YouTube Music")
        refreshYtMusicAccountAndFeed()
    }

    fun refreshYtMusicAccountAndFeed() {
        feedRefreshJob?.cancel()
        feedRefreshJob = viewModelScope.launch {
            val signedIn = ytSession.value.isSignedIn
            val sessionKey = currentFeedSessionKey()
            coroutineScope {
                val accountDef = async {
                    if (signedIn) runCatching { ytMusicClient.fetchAccountInfo() }.getOrNull() else null
                }
                val likedDef = async {
                    if (signedIn) runCatching { ytMusicClient.fetchLikedSongs() }.getOrDefault(emptyList()) else emptyList()
                }
                val playlistsDef = async {
                    if (signedIn) runCatching { ytMusicClient.fetchPlaylists() }.getOrDefault(emptyList()) else emptyList()
                }
                val shelvesDef = async {
                    val first = runCatching { ytMusicClient.fetchHomeShelves() }.getOrDefault(emptyList())
                    if (first.isNotEmpty()) first
                    else {
                        delay(500L)
                        runCatching { ytMusicClient.fetchHomeShelves() }.getOrDefault(emptyList())
                    }
                }
                val moodsDef = async { runCatching { ytMusicClient.fetchMoods() }.getOrDefault(emptyList()) }

                val shelves = shelvesDef.await()
                if (shelves.isNotEmpty()) _ytHomeShelves.value = shelves

                val moods = moodsDef.await()
                if (moods.isNotEmpty()) _ytMoods.value = moods

                if (signedIn) {
                    accountDef.await()?.let { info ->
                        ytMusicAuthStore.updateAccountDetails(info.name, info.handle, info.avatarUrl)
                    }
                    val liked = likedDef.await()
                    if (liked.isNotEmpty() || _ytLikedSongs.value.isEmpty()) _ytLikedSongs.value = liked
                    val playlists = playlistsDef.await()
                    if (playlists.isNotEmpty() || _ytPlaylists.value.isEmpty()) _ytPlaylists.value = playlists
                }

                if (_ytHomeShelves.value.isNotEmpty() || _ytMoods.value.isNotEmpty() || _ytPlaylists.value.isNotEmpty()) {
                    ytMusicFeedCache.save(
                        CachedYtMusicFeed(
                            signedInKey = sessionKey,
                            homeShelves = _ytHomeShelves.value,
                            moods = _ytMoods.value,
                            likedSongs = _ytLikedSongs.value,
                            playlists = _ytPlaylists.value
                        )
                    )
                }
            }
        }
    }

    fun openYtMood(mood: YtMusicMood) {
        _onlinePlaylistPage.value = YtMusicCollectionPage(
            browseId = mood.browseId.ifBlank { mood.title },
            title = mood.title,
            subtitle = "Mood & Genre • YouTube Music"
        )
        _isLoadingOnlinePage.value = true
        viewModelScope.launch {
            val tracks = ytMusicClient.fetchMoodTracks(mood)
            _onlinePlaylistPage.value = _onlinePlaylistPage.value?.copy(
                artworkUrl = tracks.firstOrNull()?.artworkUrl,
                tracks = tracks
            )
            _isLoadingOnlinePage.value = false
        }
    }

    fun openYtCollection(item: YtMusicItem) {
        val browseId = item.browseId ?: item.id
        if (item.kind == YtMusicItemKind.ARTIST || browseId.startsWith("UC")) {
            _onlineArtistPage.value = YtMusicArtistPage(
                browseId = browseId,
                name = item.title,
                bannerUrl = item.artworkUrl
            )
            _isLoadingOnlinePage.value = true
            viewModelScope.launch {
                val page = ytMusicClient.fetchArtistPage(browseId, fallbackName = item.title, fallbackBanner = item.artworkUrl)
                _onlineArtistPage.value = page
                _isLoadingOnlinePage.value = false
            }
            return
        }
        _onlinePlaylistPage.value = YtMusicCollectionPage(
            browseId = browseId,
            title = item.title,
            artist = item.artist,
            subtitle = item.subtitle,
            artworkUrl = item.artworkUrl,
            isAlbum = item.kind == YtMusicItemKind.ALBUM
        )
        _isLoadingOnlinePage.value = true
        viewModelScope.launch {
            val page = ytMusicClient.fetchCollectionPage(
                browseId = browseId,
                fallbackTitle = item.title,
                fallbackSubtitle = item.subtitle,
                fallbackArtwork = item.artworkUrl
            )
            _onlinePlaylistPage.value = page
            _isLoadingOnlinePage.value = false
        }
    }

    fun openYtArtistByName(name: String) {
        val primaryName = name.split(",", "&", "feat.", "ft.").firstOrNull()?.trim().orEmpty().ifBlank { name.trim() }
        if (primaryName.isBlank()) return
        _onlineArtistPage.value = YtMusicArtistPage(browseId = "", name = primaryName)
        _isLoadingOnlinePage.value = true
        viewModelScope.launch {
            val hit = ytMusicClient.search(primaryName, OnlineSearchFilter.ARTISTS).artists.firstOrNull()
            val bid = hit?.browseId ?: hit?.id
            if (!bid.isNullOrBlank()) {
                _onlineArtistPage.value = ytMusicClient.fetchArtistPage(bid, fallbackName = primaryName, fallbackBanner = hit?.artworkUrl)
            }
            _isLoadingOnlinePage.value = false
        }
    }

    fun openYtLikedSongs() {
        _onlinePlaylistPage.value = YtMusicCollectionPage(
            browseId = "VLLM",
            title = "Liked Songs",
            artist = ytSession.value.accountName.ifBlank { "YouTube Music" },
            subtitle = "Synced from your Google account",
            artworkUrl = _ytLikedSongs.value.firstOrNull()?.artworkUrl,
            tracks = _ytLikedSongs.value
        )
        _isLoadingOnlinePage.value = _ytLikedSongs.value.isEmpty()
        viewModelScope.launch {
            val tracks = ytMusicClient.fetchLikedSongs()
            _ytLikedSongs.value = tracks
            _onlinePlaylistPage.value = _onlinePlaylistPage.value?.copy(
                artworkUrl = tracks.firstOrNull()?.artworkUrl ?: _onlinePlaylistPage.value?.artworkUrl,
                tracks = tracks
            )
            _isLoadingOnlinePage.value = false
        }
    }

    fun dismissOnlinePlaylistPage() { _onlinePlaylistPage.value = null }
    fun dismissOnlineArtistPage() { _onlineArtistPage.value = null }
    fun openYtSongMenu(item: YtMusicItem) { _ytMenuSong.value = item }
    fun dismissYtSongMenu() { _ytMenuSong.value = null }

    fun shareUrl(title: String, url: String) {
        runCatching {
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, title)
                putExtra(Intent.EXTRA_TEXT, "$title — $url")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(Intent.createChooser(send, "Share $title").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    fun playNextYtItem(item: YtMusicItem) {
        playbackController.playNext(placeholderSongFor(item))
        playbackController.showStatusMessage("Playing next: ${item.title}")
    }

    fun addToQueueYtItem(item: YtMusicItem) {
        playbackController.addToQueue(placeholderSongFor(item))
        playbackController.showStatusMessage("Added to queue: ${item.title}")
    }

    fun toggleLikeYtItem(item: YtMusicItem) {
        val song = placeholderSongFor(item)
        val currentlyLiked = item.id in _likedOnlineKeys.value || song.isLiked
        val nextLiked = !currentlyLiked
        _likedOnlineKeys.value = if (nextLiked) _likedOnlineKeys.value + item.id else _likedOnlineKeys.value - item.id
        playbackController.toggleLikeSong(song.id)
        playbackController.showStatusMessage(if (nextLiked) "Liked ${item.title}" else "Removed like: ${item.title}")
    }

    fun toggleLikeAddonTrack(track: AddonSearchTrack) {
        val song = placeholderSongForTrack(track)
        val key = "${track.addonId}:${track.trackId}"
        val currentlyLiked = key in _likedOnlineKeys.value
        val nextLiked = !currentlyLiked
        _likedOnlineKeys.value = if (nextLiked) _likedOnlineKeys.value + key else _likedOnlineKeys.value - key
        playbackController.toggleLikeSong(song.id)
        playbackController.showStatusMessage(if (nextLiked) "Liked ${track.title}" else "Removed like: ${track.title}")
    }

    fun playNextAddonTrack(track: AddonSearchTrack) {
        playbackController.playNext(placeholderSongForTrack(track))
        playbackController.showStatusMessage("Playing next: ${track.title}")
    }

    fun addToQueueAddonTrack(track: AddonSearchTrack) {
        playbackController.addToQueue(placeholderSongForTrack(track))
        playbackController.showStatusMessage("Added to queue: ${track.title}")
    }

    fun downloadAllYtItems(items: List<YtMusicItem>) {
        items.forEach { downloadYtItem(it) }
        playbackController.showStatusMessage("Queued ${items.size} tracks for download")
    }

    fun playYtTrackWithList(track: YtMusicItem, list: List<YtMusicItem>) {
        val stableId = -((abs("ytmusic:${track.id}".hashCode().toLong()) % 900_000_000L) + 20_000_000L)
        val highArtwork = BitChordParser.upgradeArtworkUrl(track.artworkUrl) ?: track.artworkUrl
        val instantSong = Song(
            id = stableId,
            title = track.title,
            artist = track.artist.ifBlank { "Unknown Artist" },
            album = track.album.ifBlank { "YouTube Music" },
            albumArtist = track.artist.ifBlank { "Unknown Artist" },
            albumId = stableId,
            genre = "",
            year = 0,
            trackNumber = 0,
            durationMs = track.durationSec * 1000L,
            contentUri = com.nivak.player.data.sources.SourceManager.lazyStreamUri(track.id),
            artworkUri = highArtwork,
            filePath = "ytmusic://${track.id}",
            folderPath = "ytmusic://${track.id}",
            folderName = "YouTube Music",
            fileSizeBytes = 0L,
            dateAddedSec = System.currentTimeMillis() / 1000L,
            codec = "OPUS",
            bitrateKbps = 128,
            sampleRateHz = 48000,
            bitDepth = 16,
            isLossless = false
        )
        val after = list.dropWhile { it.id != track.id }.drop(1).take(30).map(::placeholderSongFor)
        playbackController.setUpgradingQuality(false)
        playbackController.playSong(instantSong, listOf(instantSong) + after)
        if (after.isEmpty()) {
            enqueueYtMusicRadio(track.title, track.artist, track.id)
        }
    }

    fun placeholderSongFor(item: YtMusicItem): Song {
        val stableId = -((abs("ytmusic:${item.id}".hashCode().toLong()) % 900_000_000L) + 20_000_000L)
        return Song(
            id = stableId,
            title = item.title,
            artist = item.artist.ifBlank { "Unknown Artist" },
            album = item.album.ifBlank { "YouTube Music" },
            albumArtist = item.artist.ifBlank { "Unknown Artist" },
            albumId = stableId,
            genre = "",
            year = 0,
            trackNumber = 0,
            durationMs = item.durationSec * 1000L,
            contentUri = com.nivak.player.data.sources.SourceManager.lazyStreamUri(item.id),
            artworkUri = BitChordParser.upgradeArtworkUrl(item.artworkUrl) ?: item.artworkUrl,
            filePath = "ytmusic://${item.id}",
            folderPath = "ytmusic://${item.id}",
            folderName = "YouTube Music",
            fileSizeBytes = 0L,
            dateAddedSec = System.currentTimeMillis() / 1000L,
            codec = "OPUS",
            bitrateKbps = 128,
            sampleRateHz = 48000,
            bitDepth = 16,
            isLossless = false
        )
    }

    fun placeholderSongForTrack(track: AddonSearchTrack): Song {
        val stableId = -((abs("${track.addonId}:${track.trackId}".hashCode().toLong()) % 900_000_000L) + 10_000L)
        return Song(
            id = stableId,
            title = track.title,
            artist = track.artist.ifBlank { "Unknown Artist" },
            album = track.album.ifBlank { track.addonName.ifBlank { "Online" } },
            albumArtist = track.artist.ifBlank { "Unknown Artist" },
            albumId = stableId,
            genre = "",
            year = 0,
            trackNumber = 0,
            durationMs = track.durationMs,
            contentUri = track.streamUrl ?: "bitchord://${track.addonId}/${track.trackId}",
            artworkUri = BitChordParser.upgradeArtworkUrl(track.artworkUrl) ?: track.artworkUrl,
            filePath = "bitchord://${track.addonId}/${track.trackId}",
            folderPath = BitChordParser.encodeSongRef(track.addonId, track.trackId),
            folderName = track.addonName.ifBlank { "Addon" },
            fileSizeBytes = 0L,
            dateAddedSec = System.currentTimeMillis() / 1000L,
            codec = track.format.ifBlank { if (track.isLossless) "FLAC" else "STREAM" }.uppercase(),
            bitrateKbps = 0,
            sampleRateHz = 0,
            bitDepth = 0,
            isLossless = track.isLossless
        )
    }

    fun dismissOnlineCollection() {
        _onlineCollection.value = null
    }

    // ── Addon Management ──

    fun setOnlineSearchMode(enabled: Boolean) {
        _onlineSearchMode.value = enabled
        _searchSection.value = if (enabled) {
            if (_searchSection.value == SearchSection.ADDONS) SearchSection.ADDONS else SearchSection.YOUTUBE
        } else SearchSection.LIBRARY
    }

    fun setSearchSection(section: SearchSection, currentQuery: String) {
        _searchSection.value = section
        _onlineSearchMode.value = section != SearchSection.LIBRARY
        if (currentQuery.isNotBlank() && section != SearchSection.LIBRARY) {
            searchOnline(currentQuery, immediate = true)
        }
    }

    fun setOnlineSearchFilter(filter: OnlineSearchFilter, currentQuery: String) {
        _onlineSearchFilter.value = filter
        if (currentQuery.isNotBlank() && _searchSection.value == SearchSection.YOUTUBE) {
            searchOnline(currentQuery, immediate = true)
        }
    }

    fun setDefaultToAddonSearch(enabled: Boolean) {
        viewModelScope.launch {
            settingsDataStore.setDefaultToAddonSearch(enabled)
            if (enabled) _onlineSearchMode.value = true
        }
    }

    fun setTrackLengthToleranceSec(seconds: Int) {
        viewModelScope.launch { settingsDataStore.setAddonTrackLengthToleranceSec(seconds) }
    }

    fun setBuiltInYtMusicEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsDataStore.setBuiltInYtMusicEnabled(enabled)
            _statusMessage.value = if (enabled) "YouTube Music source enabled" else "YouTube Music source disabled"
        }
    }

    fun clearStatusMessage() { _statusMessage.value = null }
    fun clearConnectionTestResult() { _connectionTestResult.value = null }

    fun testConnection(rawUrl: String) {
        if (rawUrl.isBlank()) {
            _connectionTestResult.value = AddonConnectionResult(
                isOnline = false,
                baseUrl = "",
                message = "Paste a Nivak addon URL first."
            )
            return
        }
        viewModelScope.launch {
            _isTestingConnection.value = true
            _connectionTestResult.value = null
            _connectionTestResult.value = addonRepository.testConnection(rawUrl)
            _isTestingConnection.value = false
        }
    }

    fun addOrUpdateAddon(rawUrl: String, customName: String = "", existingId: String? = null) {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank()) {
            _statusMessage.value = "Enter a Nivak addon URL."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            when (val res = addonRepository.addOrUpdateAddon(trimmed, customName, existingId)) {
                is AddonResult.Success -> {
                    val label = if (res.data.healthStatus.name == "ONLINE") {
                        "Added ${res.data.displayName} (${res.data.healthMessage})"
                    } else {
                        "Saved ${res.data.displayName} — ${res.data.healthMessage}"
                    }
                    _statusMessage.value = label
                    playbackController.showStatusMessage(label)
                }
                is AddonResult.Error -> _statusMessage.value = res.message
            }
            _isBusy.value = false
        }
    }

    fun refreshAllHealth() {
        viewModelScope.launch {
            _isBusy.value = true
            addons.value.forEach { addonRepository.refreshHealth(it.id) }
            _isBusy.value = false
            _statusMessage.value = "Refreshed all addon statuses"
        }
    }

    fun toggleAddonEnabled(addonId: String, enabled: Boolean) {
        viewModelScope.launch { addonRepository.toggleEnabled(addonId, enabled) }
    }

    fun updateAddonQuality(addonId: String, qualityValue: String) {
        viewModelScope.launch {
            addonRepository.updateQuality(addonId, qualityValue)
            _statusMessage.value = "Quality updated to $qualityValue"
        }
    }

    fun moveAddon(addonId: String, delta: Int) {
        viewModelScope.launch { addonRepository.moveAddon(addonId, delta) }
    }

    fun removeAddon(addonId: String) {
        viewModelScope.launch {
            addonRepository.removeAddon(addonId)
            _statusMessage.value = "Addon removed"
        }
    }

    fun setCustomDownloadFolder(treeUri: Uri) {
        runCatching {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            context.contentResolver.takePersistableUriPermission(treeUri, flags)
        }
        val doc = runCatching { DocumentFile.fromTreeUri(context, treeUri) }.getOrNull()
        val label = doc?.name?.takeIf { it.isNotBlank() }
            ?: treeUri.lastPathSegment?.substringAfter(':').orEmpty().ifBlank { "Custom Folder" }
        viewModelScope.launch {
            settingsDataStore.setAddonDownloadDir(treeUri.toString(), label)
            _statusMessage.value = "Downloads folder set to $label"
            playbackController.showStatusMessage("Downloads: $label")
        }
    }

    fun resetDownloadFolder() {
        viewModelScope.launch {
            settingsDataStore.setAddonDownloadDir("", "")
            _statusMessage.value = "Using default Music/NivakDownloads"
        }
    }

    private fun hasNetworkConnection(): Boolean {
        val cm = runCatching { context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager }.getOrNull()
            ?: return true
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    // ── Online Search (YouTube | Addons + Live Autocomplete Suggestions) ──

    fun updateSuggestions(query: String) {
        suggestJob?.cancel()
        val sSeq = suggestSeq.incrementAndGet()
        val clean = query.trim()
        if (clean.length < 2 || _searchSection.value == SearchSection.LIBRARY || !hasNetworkConnection()) {
            _searchSuggestions.value = emptyList()
            return
        }
        suggestJob = viewModelScope.launch {
            delay(180L)
            if (sSeq != suggestSeq.get()) return@launch
            val fetched = runCatching { ytMusicClient.fetchSearchSuggestions(clean) }.getOrDefault(emptyList())
            if (sSeq != suggestSeq.get()) return@launch
            _searchSuggestions.value = fetched
        }
    }

    fun searchOnline(query: String, immediate: Boolean = false) {
        activeSearchCancelFlag.set(true)
        onlineSearchJob?.cancel()
        val seq = searchSeq.incrementAndGet()
        val clean = query.trim()
        updateSuggestions(clean)
        if (clean.isBlank()) {
            _isSearchingOnline.value = false
            _ytSearchError.value = SearchErrorState.NONE
            _addonSearchError.value = SearchErrorState.NONE
            _onlineResults.value = AddonSearchResults()
            _ytSearchResults.value = YtMusicSearchResponse()
            return
        }

        val section = _searchSection.value
        if (section == SearchSection.LIBRARY) return

        val cancelFlag = AtomicBoolean(false)
        activeSearchCancelFlag = cancelFlag
        val filter = _onlineSearchFilter.value
        onlineSearchJob = viewModelScope.launch {
            if (!immediate) delay(280L)
            if (seq != searchSeq.get() || cancelFlag.get()) return@launch

            if (!hasNetworkConnection()) {
                _isSearchingOnline.value = false
                if (section == SearchSection.YOUTUBE) {
                    _ytSearchError.value = SearchErrorState.NO_INTERNET
                    _ytSearchResults.value = YtMusicSearchResponse()
                } else {
                    _addonSearchError.value = SearchErrorState.NO_INTERNET
                    _onlineResults.value = AddonSearchResults()
                }
                return@launch
            }

            _isSearchingOnline.value = true
            if (section == SearchSection.YOUTUBE) {
                _ytSearchError.value = SearchErrorState.NONE
                val ytSearchAttempt = sourceManager.searchBuiltIn(clean, filter)
                if (seq != searchSeq.get() || cancelFlag.get()) return@launch
                ytSearchAttempt.onSuccess { res ->
                    _ytSearchResults.value = YtMusicSearchResponse(
                        topResult = res.topResult,
                        songs = res.songs,
                        artists = res.artists,
                        albums = res.albums,
                        playlists = res.playlists
                    )
                    _ytSearchError.value = SearchErrorState.NONE
                }.onFailure { err ->
                    _ytSearchResults.value = YtMusicSearchResponse()
                    val isNetErr = !hasNetworkConnection() ||
                        err is java.net.UnknownHostException ||
                        err is java.net.ConnectException ||
                        err is java.net.SocketTimeoutException ||
                        err is com.nivak.player.data.sources.MusicSourceException.Network
                    _ytSearchError.value = if (isNetErr) SearchErrorState.NO_INTERNET else SearchErrorState.SERVER_ERROR
                }
            } else if (section == SearchSection.ADDONS) {
                _addonSearchError.value = SearchErrorState.NONE
                val addonRes = runCatching {
                    addonClient.searchAll(addons.value, clean, cancelFlag = cancelFlag)
                }.getOrDefault(AddonSearchResults())
                if (seq != searchSeq.get() || cancelFlag.get()) return@launch
                // Smart fuzzy re-rank & deduplicate addon tracks ("lalu" == "laalu")
                val rankedTracks = addonRes.tracks
                    .distinctBy { "${com.nivak.player.domain.search.FuzzySearchEngine.normalize(it.title)}:${com.nivak.player.domain.search.FuzzySearchEngine.normalize(it.artist)}:${it.addonId}" }
                    .sortedByDescending {
                        com.nivak.player.domain.search.FuzzySearchEngine.scoreTextPair(
                            rawQuery = clean,
                            title = it.title,
                            subtitle = it.artist
                        ) + (if (it.isHiRes) 8.0 else if (it.isLossless) 4.0 else 0.0)
                    }
                _onlineResults.value = addonRes.copy(tracks = rankedTracks)
                if (rankedTracks.isEmpty() && !hasNetworkConnection()) {
                    _addonSearchError.value = SearchErrorState.NO_INTERNET
                }
            }
            _isSearchingOnline.value = false
        }
    }

    // ── Playback: Instant Start + Background Hi-Res Upgrade + YT Music Radio Queue ──

    fun streamTrack(track: AddonSearchTrack, videoIdForRadio: String? = null) {
        val enabledAddons = addons.value.filter { it.enabled && !it.requiresBitChordAuth }
        val isDirectAddonPick = track.addonId.isNotBlank() && enabledAddons.any { it.id == track.addonId }
        val ytVideoId = (videoIdForRadio?.takeIf { it.matches(Regex("""^[A-Za-z0-9_-]{11}$""")) }
            ?: track.trackId.takeIf { it.matches(Regex("""^[A-Za-z0-9_-]{11}$""")) })

        // Instant zero-wait start for YouTube Music tracks: start playback immediately via lazy URI
        // while ExoPlayer buffers & addon Hi-Res lookup runs concurrently in the background!
        if (!isDirectAddonPick && !ytVideoId.isNullOrBlank()) {
            playbackController.setUpgradingQuality(false)
            val stableId = -((abs("ytmusic:$ytVideoId".hashCode().toLong()) % 900_000_000L) + 20_000_000L)
            val highArtwork = BitChordParser.upgradeArtworkUrl(track.artworkUrl) ?: track.artworkUrl
            val instantSong = Song(
                id = stableId,
                title = track.title,
                artist = track.artist.ifBlank { "Unknown Artist" },
                album = track.album.ifBlank { "YouTube Music" },
                albumArtist = track.artist.ifBlank { "Unknown Artist" },
                albumId = stableId,
                genre = "",
                year = 0,
                trackNumber = 0,
                durationMs = track.durationSec * 1000L,
                contentUri = com.nivak.player.data.sources.SourceManager.lazyStreamUri(ytVideoId),
                artworkUri = highArtwork,
                filePath = "ytmusic://$ytVideoId",
                folderPath = "ytmusic://$ytVideoId",
                folderName = "YouTube Music",
                fileSizeBytes = 0L,
                dateAddedSec = System.currentTimeMillis() / 1000L,
                codec = "OPUS",
                bitrateKbps = 128,
                sampleRateHz = 48000,
                bitDepth = 16,
                isLossless = false
            )
            playbackController.playSong(instantSong, listOf(instantSong))
            enqueueYtMusicRadio(track.title, track.artist, ytVideoId)
            return
        }

        if (_isResolvingStream.value) return
        playbackController.setUpgradingQuality(false)

        viewModelScope.launch {
            _isResolvingStream.value = true
            val startRes = if (isDirectAddonPick) {
                addonClient.resolveFastestBestStream(
                    orderedAddons = addons.value,
                    track = track,
                    toleranceSec = trackLengthToleranceSec.value
                )
            } else {
                val direct = addonClient.resolveDirectYtMusicStream(track)
                if (direct is AddonResult.Success) {
                    direct
                } else {
                    addonClient.resolveFastestBestStream(
                        orderedAddons = addons.value,
                        track = track,
                        toleranceSec = trackLengthToleranceSec.value
                    )
                }
            }

            when (startRes) {
                is AddonResult.Success -> {
                    val (matchedTrack, stream) = startRes.data
                    val initialSong = BitChordParser.toStreamSong(matchedTrack, stream)
                    playbackController.playSong(initialSong, listOf(initialSong))
                    if (stream.isLossless) {
                        val q = stream.qualitySummary.ifBlank { stream.addonName }
                        playbackController.showStatusMessage("Streaming from ${stream.addonName} • $q")
                    }
                    // Extract Up Next / radio queue directly from YouTube Music in the background
                    enqueueYtMusicRadio(track.title, track.artist, videoIdForRadio ?: matchedTrack.trackId.takeIf { matchedTrack.addonId == "ytmusic" })
                }
                is AddonResult.Error -> {
                    playbackController.setUpgradingQuality(false)
                    playbackController.showStatusMessage(startRes.message)
                }
            }
            _isResolvingStream.value = false
        }
    }

    fun playYtMusicItem(item: YtMusicItem) {
        when (item.kind) {
            YtMusicItemKind.SONG -> {
                val track = AddonSearchTrack(
                    addonId = "",
                    addonName = "YouTube Music",
                    trackId = item.id,
                    title = item.title,
                    artist = item.artist,
                    album = item.album,
                    durationSec = item.durationSec,
                    artworkUrl = item.artworkUrl
                )
                streamTrack(track, videoIdForRadio = item.id)
            }
            YtMusicItemKind.ARTIST, YtMusicItemKind.ALBUM, YtMusicItemKind.PLAYLIST -> {
                openYtCollection(item)
            }
        }
    }

    private fun enqueueYtMusicRadio(title: String, artist: String, knownVideoId: String?) {
        viewModelScope.launch {
            val vid = knownVideoId?.takeIf { it.isNotBlank() } ?: ytMusicClient.findVideoId(title, artist) ?: return@launch
            val radioItems = ytMusicClient.fetchUpNextQueue(vid)
            if (radioItems.isEmpty()) return@launch
            val placeholderSongs = radioItems.map { item ->
                val stableId = -((abs("ytmusic:${item.id}".hashCode().toLong()) % 900_000_000L) + 20_000_000L)
                Song(
                    id = stableId,
                    title = item.title,
                    artist = item.artist,
                    album = item.album.ifBlank { "Up Next" },
                    albumArtist = item.artist,
                    albumId = stableId,
                    genre = "",
                    year = 0,
                    trackNumber = 0,
                    durationMs = item.durationSec * 1000L,
                    contentUri = "ytmusic://${item.id}",
                    artworkUri = BitChordParser.upgradeArtworkUrl(item.artworkUrl) ?: item.artworkUrl,
                    filePath = "ytmusic://${item.id}",
                    folderPath = "ytmusic://${item.id}",
                    folderName = "YouTube Music",
                    fileSizeBytes = 0L,
                    dateAddedSec = System.currentTimeMillis() / 1000L,
                    codec = "STREAM",
                    bitrateKbps = 0,
                    sampleRateHz = 0,
                    bitDepth = 0,
                    isLossless = false
                )
            }
            playbackController.appendRadioQueue(placeholderSongs)
        }
    }

    fun downloadTrack(track: AddonSearchTrack) {
        downloadManager.enqueueTrack(track)
        playbackController.showStatusMessage("Downloading ${track.title} (highest quality)…")
    }

    fun downloadYtItem(item: YtMusicItem) {
        downloadTrack(
            AddonSearchTrack(
                addonId = "",
                addonName = "YouTube Music",
                trackId = item.id,
                title = item.title,
                artist = item.artist,
                album = item.album,
                durationSec = item.durationSec,
                artworkUrl = item.artworkUrl
            )
        )
    }

    fun downloadCurrentSong(song: Song) {
        val ref = BitChordParser.decodeSongRef(song.folderPath)
        val track = if (ref != null) {
            AddonSearchTrack(
                addonId = ref.first,
                addonName = song.folderName.ifBlank { "Addon" },
                trackId = ref.second,
                title = song.title,
                artist = song.artist,
                album = song.album,
                durationSec = (song.durationMs / 1000L).toInt(),
                artworkUrl = song.artworkUri,
                format = song.codec
            )
        } else if (song.folderPath.startsWith("ytmusic://")) {
            AddonSearchTrack(
                addonId = "",
                addonName = "YouTube Music",
                trackId = song.folderPath.removePrefix("ytmusic://"),
                title = song.title,
                artist = song.artist,
                album = song.album,
                durationSec = (song.durationMs / 1000L).toInt(),
                artworkUrl = song.artworkUri
            )
        } else return
        downloadManager.enqueueTrack(track)
        playbackController.showStatusMessage("Downloading ${song.title} in highest quality…")
    }

    fun cancelDownload(taskId: String) = downloadManager.cancelTask(taskId)
    fun retryDownload(taskId: String) = downloadManager.retryTask(taskId)
    fun clearFinishedDownloads() = downloadManager.clearFinished()
}
