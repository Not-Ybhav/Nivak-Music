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
import com.nivak.player.data.ytmusic.YtMusicArtistShelf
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
import com.nivak.player.data.ytmusic.YtMusicSuggestionsResult
import com.nivak.player.domain.model.Song
import com.nivak.player.player.PlaybackController
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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
    private val sourceManager: com.nivak.player.data.sources.SourceManager,
    private val onlineLibraryStore: com.nivak.player.data.repository.OnlineLibraryStore,
    private val spotifyCanvasRepository: com.nivak.player.data.canvas.SpotifyCanvasRepository,
    private val spotifyPlaylistImporter: com.nivak.player.data.spotify.SpotifyPlaylistImporter,
    private val playlistSyncManager: com.nivak.player.data.repository.PlaylistSyncManager,
    private val playlistRepository: com.nivak.player.data.repository.PlaylistRepository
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

    val directStreamFromAddons: StateFlow<Boolean> = settingsDataStore.settings
        .map { it.directStreamFromAddons }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    private val _liveToleranceSec = MutableStateFlow<Int?>(null)
    private var tolerancePersistJob: Job? = null

    val trackLengthToleranceSec: StateFlow<Int> = combine(
        settingsDataStore.settings.map { it.addonTrackLengthToleranceSec },
        _liveToleranceSec
    ) { persisted, live -> live ?: persisted }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 5)

    val hideVideoSongs: StateFlow<Boolean> = settingsDataStore.settings
        .map { it.hideVideoSongs }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val podcastsEnabled: StateFlow<Boolean> = settingsDataStore.settings
        .map { it.podcastsEnabled }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val _ytHomeShelves = MutableStateFlow<List<YtMusicHomeShelf>>(emptyList())
    val ytHomeShelves: StateFlow<List<YtMusicHomeShelf>> =
        combine(_ytHomeShelves, hideVideoSongs, podcastsEnabled) { shelves, hide, podcasts ->
            ytMusicClient.filterShelves(shelves, hide, podcasts)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _ytMoods = MutableStateFlow<List<YtMusicMood>>(emptyList())
    val ytMoods: StateFlow<List<YtMusicMood>> = _ytMoods.asStateFlow()

    private val _ytLikedSongs = MutableStateFlow<List<YtMusicItem>>(emptyList())
    val ytLikedSongs: StateFlow<List<YtMusicItem>> =
        combine(_ytLikedSongs, hideVideoSongs, podcastsEnabled) { songs, hide, podcasts ->
            songs.mapNotNull { it.resolveAudioOnly(hide, podcasts) }.distinctBy { it.id }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _ytPlaylists = MutableStateFlow<List<YtMusicItem>>(emptyList())
    val ytPlaylists: StateFlow<List<YtMusicItem>> = _ytPlaylists.asStateFlow()

    val editableYtPlaylists: StateFlow<List<YtMusicItem>> = combine(
        _ytPlaylists,
        ytSession,
        playlistSyncManager.links
    ) { list, session, links ->
        if (!session.isSignedIn) emptyList()
        else {
            val linkedYtIds = links.values.map { it.ytPlaylistId.removePrefix("VL") }.toSet()
            list.filter { item ->
                val bid = (item.browseId ?: item.id).uppercase()
                val cleanId = bid.removePrefix("VL")
                val titleLower = item.title.trim().lowercase()
                val isSystem = bid == "VLLM" || bid == "LM" || bid == "VLLD" ||
                    titleLower == "liked music" || titleLower == "liked songs" || titleLower == "your likes"
                !isSystem && item.isEditable && cleanId !in linkedYtIds
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _showYtLogin = MutableStateFlow(false)
    val showYtLogin: StateFlow<Boolean> = _showYtLogin.asStateFlow()

    private val _onlineCollection = MutableStateFlow<OnlineCollectionState?>(null)
    val onlineCollection: StateFlow<OnlineCollectionState?> = _onlineCollection.asStateFlow()

    sealed interface OnlineOverlayPage {
        val stackKey: String
        data class Playlist(val page: YtMusicCollectionPage) : OnlineOverlayPage {
            override val stackKey: String get() = "pl:${page.browseId}"
        }
        data class Artist(val page: YtMusicArtistPage) : OnlineOverlayPage {
            override val stackKey: String get() = "art:${page.browseId.ifBlank { page.name.lowercase() }}"
        }
        data class ShelfDetail(
            val id: String,
            val title: String,
            val artistName: String,
            val items: List<YtMusicItem>,
            val browseId: String? = null,
            val params: String? = null,
            val accentArtworkUrl: String? = null
        ) : OnlineOverlayPage {
            override val stackKey: String get() = "shelf:$id"
        }
    }

    private val _onlinePageStack = MutableStateFlow<List<OnlineOverlayPage>>(emptyList())

    val topOnlinePage: StateFlow<OnlineOverlayPage?> =
        combine(_onlinePageStack, hideVideoSongs, podcastsEnabled) { stack, hide, podcasts ->
            when (val top = stack.lastOrNull()) {
                is OnlineOverlayPage.Playlist -> OnlineOverlayPage.Playlist(
                    ytMusicClient.filterCollectionPage(top.page, hide, podcasts)
                )
                is OnlineOverlayPage.Artist -> OnlineOverlayPage.Artist(
                    ytMusicClient.filterArtistPage(top.page, hide, podcasts)
                )
                is OnlineOverlayPage.ShelfDetail -> if (hide || !podcasts) {
                    top.copy(
                        items = top.items.mapNotNull { it.resolveAudioOnly(hide, podcasts) }
                            .distinctBy { "${it.kind}_${it.id}_${it.browseId}" }
                    )
                } else {
                    top
                }
                null -> null
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val onlinePlaylistPage: StateFlow<YtMusicCollectionPage?> = topOnlinePage
        .map { (it as? OnlineOverlayPage.Playlist)?.page }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val onlineArtistPage: StateFlow<YtMusicArtistPage?> = topOnlinePage
        .map { (it as? OnlineOverlayPage.Artist)?.page }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val _isLoadingOnlinePage = MutableStateFlow(false)
    val isLoadingOnlinePage: StateFlow<Boolean> = _isLoadingOnlinePage.asStateFlow()

    private val _ytMenuSong = MutableStateFlow<YtMusicItem?>(null)
    val ytMenuSong: StateFlow<YtMusicItem?> = _ytMenuSong.asStateFlow()

    private val _onlineSearchFilter = MutableStateFlow(OnlineSearchFilter.ALL)
    val onlineSearchFilter: StateFlow<OnlineSearchFilter> = _onlineSearchFilter.asStateFlow()

    private val _ytSearchResults = MutableStateFlow(YtMusicSearchResponse())
    val ytSearchResults: StateFlow<YtMusicSearchResponse> =
        combine(_ytSearchResults, hideVideoSongs, podcastsEnabled) { res, hide, podcasts ->
            if (!hide && podcasts) res
            else {
                val filteredSongs = res.songs.mapNotNull { it.resolveAudioOnly(hide, podcasts) }.distinctBy { it.id }
                val filteredPodcasts = if (podcasts) {
                    res.podcasts.mapNotNull { it.resolveAudioOnly(hide, true) }.distinctBy { it.browseId ?: it.id }
                } else {
                    emptyList()
                }
                val filteredTop = res.topResult?.resolveAudioOnly(hide, podcasts)
                    ?: filteredSongs.firstOrNull()
                    ?: res.artists.firstOrNull()
                    ?: res.albums.firstOrNull()
                    ?: res.playlists.firstOrNull()
                    ?: filteredPodcasts.firstOrNull()
                res.copy(topResult = filteredTop, songs = filteredSongs, podcasts = filteredPodcasts)
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), YtMusicSearchResponse())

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

    private val _isLoadingHomeFeed = MutableStateFlow(true)
    val isLoadingHomeFeed: StateFlow<Boolean> = _isLoadingHomeFeed.asStateFlow()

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

    private val _searchEntitySuggestions = MutableStateFlow<List<YtMusicItem>>(emptyList())
    val searchEntitySuggestions: StateFlow<List<YtMusicItem>> = _searchEntitySuggestions.asStateFlow()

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
    private var lastYoutubeSearchQuery: String = ""
    private var lastCompletedYtQuery: String = ""

    private fun currentFeedSessionKey(s: YtMusicSession = ytMusicAuthStore.currentSession()): String =
        if (s.isSignedIn) "signed:${s.accountHandle.ifBlank { s.cookie.take(24) }}" else "anon"

    init {
        // Load cached feed off the main thread first, then refresh live feed in the background
        viewModelScope.launch {
            val initialSession = withContext(Dispatchers.IO) { ytMusicAuthStore.currentSession() }
            val sessionKey = currentFeedSessionKey(initialSession)
            lastFeedSessionKey = sessionKey
            val cachedFeed = withContext(Dispatchers.IO) { ytMusicFeedCache.load() }
            if (cachedFeed.signedInKey == sessionKey) {
                if (cachedFeed.homeShelves.isNotEmpty() && _ytHomeShelves.value.isEmpty()) {
                    _ytHomeShelves.value = cachedFeed.homeShelves
                }
                if (cachedFeed.moods.isNotEmpty() && _ytMoods.value.isEmpty()) {
                    _ytMoods.value = cachedFeed.moods
                }
                if (cachedFeed.likedSongs.isNotEmpty() && _ytLikedSongs.value.isEmpty()) {
                    _ytLikedSongs.value = cachedFeed.likedSongs
                }
                if (cachedFeed.playlists.isNotEmpty() && _ytPlaylists.value.isEmpty()) {
                    _ytPlaylists.value = cachedFeed.playlists
                }
            }
            if (_ytHomeShelves.value.isNotEmpty()) {
                _isLoadingHomeFeed.value = false
            }
            refreshYtMusicAccountAndFeed()
        }

        // Re-run active YouTube search & suggestions when Hide Video Songs setting changes
        viewModelScope.launch {
            var firstEmit = true
            hideVideoSongs.collect {
                if (firstEmit) {
                    firstEmit = false
                    return@collect
                }
                val q = lastYoutubeSearchQuery.trim()
                if (q.isNotBlank() && _searchSection.value == SearchSection.YOUTUBE) {
                    searchOnline(q, immediate = true)
                }
            }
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
        viewModelScope.launch {
            ytMusicAuthStore.session.collect { s ->
                val newKey = currentFeedSessionKey(s)
                if (newKey != lastFeedSessionKey) {
                    lastFeedSessionKey = newKey
                    refreshYtMusicAccountAndFeed()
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
        onlineLibraryStore.clearYtSessionData()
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
            if (_ytHomeShelves.value.isEmpty()) _isLoadingHomeFeed.value = true
            try {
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
                val libAlbumsDef = async {
                    if (signedIn) runCatching { ytMusicClient.fetchLibraryAlbums() }.getOrDefault(emptyList()) else emptyList()
                }
                val libArtistsDef = async {
                    if (signedIn) runCatching { ytMusicClient.fetchLibraryArtists() }.getOrDefault(emptyList()) else emptyList()
                }
                val spotifyLibDef = async {
                    runCatching { spotifyCanvasRepository.fetchUserLibraryIfEnabled() }.getOrNull()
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
                if (moods.isNotEmpty()) {
                    _ytMoods.value = moods
                    val enrichedMoods = runCatching { ytMusicClient.enrichMoodArtworks(moods) }.getOrDefault(moods)
                    if (enrichedMoods.isNotEmpty()) _ytMoods.value = enrichedMoods
                }

                if (signedIn) {
                    accountDef.await()?.let { info ->
                        ytMusicAuthStore.updateAccountDetails(info.name, info.handle, info.avatarUrl)
                    }
                    val liked = likedDef.await()
                    if (liked.isNotEmpty() || _ytLikedSongs.value.isEmpty()) _ytLikedSongs.value = liked
                    val playlists = playlistsDef.await()
                    if (playlists.isNotEmpty() || _ytPlaylists.value.isEmpty()) _ytPlaylists.value = playlists
                    onlineLibraryStore.updateYtLibraryCache(
                        albums = libAlbumsDef.await(),
                        subscribedArtists = libArtistsDef.await()
                    )
                    playlistSyncManager.flushPendingOps()
                }

                spotifyLibDef.await()?.let { (spLiked, spPlaylists) ->
                    onlineLibraryStore.updateSpotifyLibraryCache(spLiked, spPlaylists)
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
            } finally {
                _isLoadingHomeFeed.value = false
            }
        }
    }

    private fun pushOnlinePage(page: OnlineOverlayPage) {
        _onlinePageStack.update { stack ->
            val top = stack.lastOrNull()
            if (top != null && top.stackKey == page.stackKey) {
                stack.dropLast(1) + page
            } else {
                stack + page
            }
        }
    }

    private fun updatePlaylistInStack(browseId: String, transform: (YtMusicCollectionPage) -> YtMusicCollectionPage) {
        _onlinePageStack.update { stack ->
            stack.map { entry ->
                if (entry is OnlineOverlayPage.Playlist && entry.page.browseId == browseId) {
                    OnlineOverlayPage.Playlist(transform(entry.page))
                } else entry
            }
        }
    }

    private fun updateArtistInStack(matchKey: String, transform: (YtMusicArtistPage) -> YtMusicArtistPage) {
        _onlinePageStack.update { stack ->
            stack.map { entry ->
                if (entry is OnlineOverlayPage.Artist && entry.stackKey == matchKey) {
                    OnlineOverlayPage.Artist(transform(entry.page))
                } else entry
            }
        }
    }

    private fun topPlaylistPage(): YtMusicCollectionPage? =
        (_onlinePageStack.value.lastOrNull() as? OnlineOverlayPage.Playlist)?.page

    fun popOnlinePage() {
        _onlinePageStack.update { if (it.isNotEmpty()) it.dropLast(1) else emptyList() }
    }

    fun dismissOnlinePlaylistPage() = popOnlinePage()
    fun dismissOnlineArtistPage() = popOnlinePage()
    fun dismissAllOnlinePages() { _onlinePageStack.value = emptyList() }

    fun openArtistShelfDetail(shelf: YtMusicArtistShelf, artistName: String, bannerUrl: String?) {
        val shelfId = "${artistName.lowercase()}_${shelf.title.lowercase()}"
        val overlay = OnlineOverlayPage.ShelfDetail(
            id = shelfId,
            title = shelf.title,
            artistName = artistName,
            items = shelf.items,
            browseId = shelf.browseId,
            params = shelf.params,
            accentArtworkUrl = bannerUrl ?: shelf.items.firstOrNull()?.artworkUrl
        )
        pushOnlinePage(overlay)
        val bid = shelf.browseId
        if (!bid.isNullOrBlank()) {
            _isLoadingOnlinePage.value = false
            viewModelScope.launch {
                val expanded = ytMusicClient.fetchBrowseItems(bid, shelf.params)
                if (expanded.isNotEmpty()) {
                    _onlinePageStack.update { stack ->
                        stack.map { entry ->
                            if (entry is OnlineOverlayPage.ShelfDetail && entry.id == shelfId) {
                                val merged = (entry.items + expanded).distinctBy { "${it.kind}_${it.id}_${it.browseId}" }
                                entry.copy(items = merged)
                            } else entry
                        }
                    }
                }
            }
        }
    }

    fun openYtMood(mood: YtMusicMood) {
        val shelfId = "mood_${mood.title}"
        val fallbackBid = mood.browseId.ifBlank { mood.title }
        pushOnlinePage(
            OnlineOverlayPage.ShelfDetail(
                id = shelfId,
                title = mood.title,
                artistName = "Find Your Mood",
                items = emptyList(),
                accentArtworkUrl = mood.artworkUrl
            )
        )
        _isLoadingOnlinePage.value = true
        viewModelScope.launch {
            val catalogue = ytMusicClient.fetchMoodCatalogue(mood, hideVideoSongs = hideVideoSongs.value)
            val hasCollections = catalogue.any { it.kind != YtMusicItemKind.SONG }
            val heroArt = mood.artworkUrl ?: catalogue.firstOrNull { !it.artworkUrl.isNullOrBlank() }?.artworkUrl
            if (hasCollections || catalogue.isEmpty()) {
                _onlinePageStack.update { stack ->
                    stack.map { entry ->
                        if (entry is OnlineOverlayPage.ShelfDetail && entry.id == shelfId) {
                            entry.copy(items = catalogue, accentArtworkUrl = heroArt)
                        } else {
                            entry
                        }
                    }
                }
            } else {
                _onlinePageStack.update { stack ->
                    stack.map { entry ->
                        if (entry is OnlineOverlayPage.ShelfDetail && entry.id == shelfId) {
                            OnlineOverlayPage.Playlist(
                                YtMusicCollectionPage(
                                    browseId = fallbackBid,
                                    title = mood.title,
                                    subtitle = "Mood & Genre • YouTube Music",
                                    artworkUrl = heroArt,
                                    tracks = catalogue
                                )
                            )
                        } else {
                            entry
                        }
                    }
                }
            }
            _isLoadingOnlinePage.value = false
        }
    }

    fun openYtCollection(item: YtMusicItem) {
        val browseId = item.browseId ?: item.id
        if (item.kind == YtMusicItemKind.ARTIST || browseId.startsWith("UC")) {
            onlineLibraryStore.recordArtistPlay(
                artistName = item.title,
                artworkUrl = item.artworkUrl,
                browseId = browseId,
                isOnline = true
            )
            val placeholder = YtMusicArtistPage(
                browseId = browseId,
                name = item.title,
                bannerUrl = item.artworkUrl
            )
            val key = OnlineOverlayPage.Artist(placeholder).stackKey
            pushOnlinePage(OnlineOverlayPage.Artist(placeholder))
            _isLoadingOnlinePage.value = true
            viewModelScope.launch {
                val page = ytMusicClient.fetchArtistPage(browseId, fallbackName = item.title, fallbackBanner = item.artworkUrl)
                val effectiveSub = page.isSubscribed || onlineLibraryStore.isArtistSubscribed(page.browseId, page.name)
                updateArtistInStack(key) { page.copy(isSubscribed = effectiveSub) }
                _isLoadingOnlinePage.value = false
            }
            return
        }
        if (item.kind == YtMusicItemKind.ALBUM) {
            onlineLibraryStore.recordAlbumOpenOrPlay(
                key = "yt:$browseId",
                title = item.title,
                artist = item.artist.ifBlank { item.subtitle },
                artworkUrl = item.artworkUrl,
                browseId = browseId,
                albumKey = null,
                isOnline = true
            )
        } else {
            onlineLibraryStore.recordPlaylistOpenOrPlay(
                key = "yt:$browseId",
                title = item.title,
                subtitle = item.subtitle.ifBlank { item.artist },
                artworkUrl = item.artworkUrl,
                browseId = browseId,
                localPlaylistId = null,
                isOnline = true
            )
        }
        pushOnlinePage(
            OnlineOverlayPage.Playlist(
                YtMusicCollectionPage(
                    browseId = browseId,
                    title = item.title,
                    artist = item.artist,
                    subtitle = item.subtitle,
                    artworkUrl = item.artworkUrl,
                    isAlbum = item.kind == YtMusicItemKind.ALBUM
                )
            )
        )
        _isLoadingOnlinePage.value = true
        viewModelScope.launch {
            val page = ytMusicClient.fetchCollectionPage(
                browseId = browseId,
                fallbackTitle = item.title,
                fallbackSubtitle = item.subtitle,
                fallbackArtwork = item.artworkUrl,
                requireAuth = ytSession.value.isSignedIn
            )
            val cleanBid = browseId.removePrefix("VL")
            val isOwnedEditable = !page.isAlbum && (
                page.isEditable ||
                    cleanBid in playlistSyncManager.syncedYtBrowseIds() ||
                    editableYtPlaylists.value.any { (it.browseId ?: it.id).removePrefix("VL") == cleanBid }
                )
            var finalPage = page.copy(isEditable = isOwnedEditable)
            if (isOwnedEditable && finalPage.suggestedTracks.isEmpty()) {
                val seededSuggestions = fetchFallbackOnlineSuggestions(finalPage)
                if (seededSuggestions.isNotEmpty()) {
                    finalPage = finalPage.copy(suggestedTracks = seededSuggestions)
                }
            }
            updatePlaylistInStack(browseId) { finalPage }
            _isLoadingOnlinePage.value = false
        }
    }

    private suspend fun fetchFallbackOnlineSuggestions(page: YtMusicCollectionPage): List<YtMusicItem> {
        val existingIds = page.tracks.mapTo(HashSet()) { it.id }
        val pool = mutableListOf<YtMusicItem>()
        for (seed in page.tracks.take(2)) {
            if (seed.id.length == 11) {
                val upNext = runCatching {
                    ytMusicClient.fetchWatchQueue(seed.id, playlistId = "RDAMVM${seed.id}").tracks
                }.getOrDefault(emptyList())
                pool.addAll(upNext)
            }
        }
        if (pool.size < 8) {
            val q = page.title.trim().takeIf {
                it.isNotBlank() && !it.equals("New playlist", true) && !it.equals("Playlist", true)
            } ?: "top hits"
            val searched = runCatching {
                ytMusicClient.search(q, OnlineSearchFilter.SONGS, hideVideoSongs = hideVideoSongs.value).songs
            }.getOrDefault(emptyList())
            pool.addAll(searched)
        }
        return pool
            .mapNotNull { it.resolveAudioOnly(hideVideoSongs.value) }
            .filter { it.id.isNotBlank() && it.id !in existingIds }
            .distinctBy { it.id }
            .take(15)
    }

    fun addSuggestionToOnlinePlaylist(track: YtMusicItem) {
        val page = topPlaylistPage() ?: return
        val updatedTracks = if (page.tracks.any { it.id == track.id }) page.tracks else page.tracks + track
        val updatedSuggestions = page.suggestedTracks.filterNot { it.id == track.id }
        updatePlaylistInStack(page.browseId) {
            it.copy(tracks = updatedTracks, suggestedTracks = updatedSuggestions)
        }
        playlistSyncManager.enqueueAddSong(-1L, placeholderSongFor(track), directYtPlaylistId = page.browseId)
        onlineLibraryStore.recordPlaylistUpdated("yt:${page.browseId}")
        onlineLibraryStore.recordPlaylistUpdated("yt:${page.browseId.removePrefix("VL")}")
        playbackController.showStatusMessage("Added ${track.title} to ${page.title}")
    }

    fun dismissSuggestionFromOnlinePlaylist(track: YtMusicItem) {
        val page = topPlaylistPage() ?: return
        updatePlaylistInStack(page.browseId) {
            it.copy(suggestedTracks = it.suggestedTracks.filterNot { s -> s.id == track.id })
        }
    }

    fun refreshOnlinePlaylistSuggestions() {
        val page = topPlaylistPage() ?: return
        viewModelScope.launch {
            val refreshed = fetchFallbackOnlineSuggestions(page)
                .filterNot { cand -> page.suggestedTracks.any { it.id == cand.id } }
            val fallback = if (refreshed.isNotEmpty()) refreshed else fetchFallbackOnlineSuggestions(page)
            updatePlaylistInStack(page.browseId) { it.copy(suggestedTracks = fallback) }
        }
    }

    fun openYtArtistByName(name: String) {
        val primaryName = name.split(",", "&", "feat.", "ft.").firstOrNull()?.trim().orEmpty().ifBlank { name.trim() }
        if (primaryName.isBlank()) return
        val placeholder = YtMusicArtistPage(browseId = "", name = primaryName)
        val key = OnlineOverlayPage.Artist(placeholder).stackKey
        pushOnlinePage(OnlineOverlayPage.Artist(placeholder))
        _isLoadingOnlinePage.value = true
        viewModelScope.launch {
            val hit = ytMusicClient.search(primaryName, OnlineSearchFilter.ARTISTS).artists.firstOrNull()
            val bid = hit?.browseId ?: hit?.id
            if (!bid.isNullOrBlank()) {
                val page = ytMusicClient.fetchArtistPage(bid, fallbackName = primaryName, fallbackBanner = hit?.artworkUrl)
                onlineLibraryStore.recordArtistPlay(
                    artistName = page.name,
                    artworkUrl = page.bannerUrl ?: hit?.artworkUrl,
                    browseId = page.browseId,
                    isOnline = true
                )
                val effectiveSub = page.isSubscribed || onlineLibraryStore.isArtistSubscribed(page.browseId, page.name)
                _onlinePageStack.update { stack ->
                    stack.map { entry ->
                        if (entry is OnlineOverlayPage.Artist && entry.stackKey == key) {
                            OnlineOverlayPage.Artist(page.copy(isSubscribed = effectiveSub))
                        } else entry
                    }
                }
            }
            _isLoadingOnlinePage.value = false
        }
    }

    fun openYtAlbumByName(albumTitle: String, artistName: String = "") {
        val cleanAlbum = albumTitle.trim()
        if (cleanAlbum.isBlank()) return
        val primaryArtist = artistName.split(",", "&", "feat.", "ft.").firstOrNull()?.trim().orEmpty()
        val query = "$cleanAlbum $primaryArtist".trim()
        val placeholderId = "search_album_${cleanAlbum.lowercase()}_${primaryArtist.lowercase()}"
        val placeholder = YtMusicCollectionPage(
            browseId = placeholderId,
            title = cleanAlbum,
            artist = primaryArtist,
            subtitle = if (primaryArtist.isNotBlank()) "Album • $primaryArtist" else "Album",
            isAlbum = true
        )
        pushOnlinePage(OnlineOverlayPage.Playlist(placeholder))
        _isLoadingOnlinePage.value = true
        viewModelScope.launch {
            val hit = ytMusicClient.search(query, OnlineSearchFilter.ALBUMS).albums.firstOrNull()
                ?: ytMusicClient.search(cleanAlbum, OnlineSearchFilter.ALBUMS).albums.firstOrNull()
            val bid = hit?.browseId ?: hit?.id
            if (!bid.isNullOrBlank()) {
                val loaded = ytMusicClient.fetchCollectionPage(
                    browseId = bid,
                    fallbackTitle = hit?.title ?: cleanAlbum,
                    fallbackArtwork = hit?.artworkUrl
                ).copy(isAlbum = true)
                _onlinePageStack.update { stack ->
                    stack.map { entry ->
                        if (entry is OnlineOverlayPage.Playlist && entry.page.browseId == placeholderId) {
                            OnlineOverlayPage.Playlist(loaded)
                        } else entry
                    }
                }
            } else {
                playbackController.showStatusMessage("Album \"$cleanAlbum\" not found online")
            }
            _isLoadingOnlinePage.value = false
        }
    }

    fun playOnlineTrackByQuery(title: String, artist: String, fallbackArtworkUrl: String? = null) {
        val q = "$title $artist".trim()
        if (q.isBlank()) return
        viewModelScope.launch {
            val hit = ytMusicClient.search(q, OnlineSearchFilter.SONGS).songs.firstOrNull()
                ?: ytMusicClient.search(title, OnlineSearchFilter.SONGS).songs.firstOrNull()
            if (hit != null) {
                playYtMusicItem(
                    if (hit.artworkUrl.isNullOrBlank() && !fallbackArtworkUrl.isNullOrBlank()) {
                        hit.copy(artworkUrl = fallbackArtworkUrl)
                    } else hit
                )
            } else {
                playbackController.showStatusMessage("Couldn't find \"$title\" to play")
            }
        }
    }

    fun openYtSongMenuByQuery(title: String, artist: String, fallbackArtworkUrl: String? = null) {
        val q = "$title $artist".trim()
        if (q.isBlank()) return
        viewModelScope.launch {
            val hit = ytMusicClient.search(q, OnlineSearchFilter.SONGS).songs.firstOrNull()
                ?: ytMusicClient.search(title, OnlineSearchFilter.SONGS).songs.firstOrNull()
            if (hit != null) {
                openYtSongMenu(
                    if (hit.artworkUrl.isNullOrBlank() && !fallbackArtworkUrl.isNullOrBlank()) {
                        hit.copy(artworkUrl = fallbackArtworkUrl)
                    } else hit
                )
            } else {
                playbackController.showStatusMessage("Couldn't load options for \"$title\"")
            }
        }
    }

    fun toggleArtistSubscription(page: YtMusicArtistPage) {
        val nextSub = !(page.isSubscribed || onlineLibraryStore.isArtistSubscribed(page.browseId, page.name))
        val artistItem = YtMusicItem(
            id = page.browseId.ifBlank { page.name },
            title = page.name,
            subtitle = if (nextSub) "Subscribed" else "Artist",
            artist = page.name,
            artworkUrl = page.bannerUrl,
            kind = YtMusicItemKind.ARTIST,
            browseId = page.browseId.takeIf { it.isNotBlank() }
        )
        onlineLibraryStore.toggleArtistSubscription(artistItem, nextSub)
        _onlinePageStack.update { stack ->
            stack.map { entry ->
                if (entry is OnlineOverlayPage.Artist && entry.page.name == page.name) {
                    OnlineOverlayPage.Artist(entry.page.copy(isSubscribed = nextSub))
                } else entry
            }
        }
        playbackController.showStatusMessage(if (nextSub) "Subscribed to ${page.name}" else "Unsubscribed from ${page.name}")
        if (page.browseId.startsWith("UC")) {
            viewModelScope.launch { ytMusicClient.subscribeChannel(page.browseId, nextSub) }
        }
    }

    fun openYtLikedSongs() {
        val bid = "VLLM"
        pushOnlinePage(
            OnlineOverlayPage.Playlist(
                YtMusicCollectionPage(
                    browseId = bid,
                    title = "Liked Songs",
                    artist = ytSession.value.accountName.ifBlank { "YouTube Music" },
                    subtitle = "Synced from your Google account",
                    artworkUrl = _ytLikedSongs.value.firstOrNull()?.artworkUrl,
                    tracks = _ytLikedSongs.value
                )
            )
        )
        _isLoadingOnlinePage.value = _ytLikedSongs.value.isEmpty()
        viewModelScope.launch {
            val tracks = ytMusicClient.fetchLikedSongs()
            _ytLikedSongs.value = tracks
            updatePlaylistInStack(bid) {
                it.copy(
                    artworkUrl = tracks.firstOrNull()?.artworkUrl ?: it.artworkUrl,
                    tracks = tracks
                )
            }
            _isLoadingOnlinePage.value = false
        }
    }

    fun isSpotifyImportedPlaylist(browseId: String): Boolean {
        if (browseId.startsWith("spotify_pl_")) return true
        val clean = browseId.removePrefix("VL")
        return onlineLibraryStore.snapshot.value.spotifyPlaylists.any {
            it.ytBrowseId?.removePrefix("VL") == clean
        }
    }

    suspend fun searchFixMatchCandidates(query: String): List<YtMusicItem> {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return emptyList()
        val allowVideos = !hideVideoSongs.value
        return runCatching {
            val songRes = ytMusicClient.search(trimmed, OnlineSearchFilter.SONGS, hideVideoSongs = false).songs.take(10)
            if (songRes.isNotEmpty() || !allowVideos) {
                songRes
            } else {
                ytMusicClient.search(trimmed, OnlineSearchFilter.ALL, hideVideoSongs = false).songs.take(10)
            }
        }.getOrDefault(emptyList())
    }

    fun fixOnlinePlaylistTrackMatch(oldTrack: YtMusicItem, replacement: YtMusicItem) {
        val page = topPlaylistPage() ?: return
        val idx = page.tracks.indexOfFirst { it === oldTrack || (it.id == oldTrack.id && it.setVideoId == oldTrack.setVideoId) }
        if (idx < 0) return
        val updated = page.tracks.toMutableList()
        updated[idx] = replacement
        updatePlaylistInStack(page.browseId) { it.copy(tracks = updated) }

        if (page.isEditable && !page.browseId.startsWith("spotify_pl_")) {
            viewModelScope.launch {
                val bid = page.browseId
                playlistSyncManager.enqueueRemoveSong(
                    localPlaylistId = -1L,
                    song = placeholderSongFor(oldTrack),
                    directYtPlaylistId = bid,
                    explicitSetVideoId = oldTrack.setVideoId
                )
                playlistSyncManager.enqueueAddSong(-1L, placeholderSongFor(replacement), directYtPlaylistId = bid)
                val clean = bid.removePrefix("VL")
                onlineLibraryStore.recordPlaylistUpdated("yt:VL$clean")
                onlineLibraryStore.recordPlaylistUpdated("yt:$clean")
            }
        }
        playbackController.showStatusMessage("Updated match to ${replacement.title}")
    }

    fun renameOnlinePlaylist(newName: String) {
        val page = topPlaylistPage() ?: return
        val trimmed = newName.trim()
        if (trimmed.isBlank()) return
        updatePlaylistInStack(page.browseId) { it.copy(title = trimmed) }
        _ytPlaylists.update { list ->
            list.map {
                val bid = (it.browseId ?: it.id).removePrefix("VL")
                if (bid == page.browseId.removePrefix("VL")) it.copy(title = trimmed) else it
            }
        }
        playlistSyncManager.enqueueRenamePlaylist(-1L, trimmed, directYtPlaylistId = page.browseId)
        playbackController.showStatusMessage("Renamed playlist to \"$trimmed\"")
    }

    fun removeTrackFromOnlinePlaylist(track: YtMusicItem) {
        val page = topPlaylistPage() ?: return
        updatePlaylistInStack(page.browseId) {
            it.copy(
                tracks = it.tracks.filterNot { tr -> tr.id == track.id && (track.setVideoId == null || tr.setVideoId == track.setVideoId) }
            )
        }
        playlistSyncManager.enqueueRemoveSong(
            localPlaylistId = -1L,
            song = placeholderSongFor(track),
            directYtPlaylistId = page.browseId,
            explicitSetVideoId = track.setVideoId
        )
        playbackController.showStatusMessage("Removed ${track.title} from playlist")
    }

    fun moveTrackInOnlinePlaylist(fromIndex: Int, toIndex: Int) {
        val page = topPlaylistPage() ?: return
        val list = page.tracks.toMutableList()
        if (fromIndex !in list.indices || toIndex !in list.indices || fromIndex == toIndex) return
        val moved = list.removeAt(fromIndex)
        list.add(toIndex, moved)
        val successor = list.getOrNull(toIndex + 1)
        updatePlaylistInStack(page.browseId) { it.copy(tracks = list) }
        playlistSyncManager.enqueueMoveSong(
            localPlaylistId = -1L,
            movedSong = placeholderSongFor(moved),
            successorSong = successor?.let(::placeholderSongFor),
            directYtPlaylistId = page.browseId,
            explicitMovedSetId = moved.setVideoId,
            explicitSuccessorSetId = successor?.setVideoId
        )
    }

    fun deleteOnlinePlaylistConfirmed() {
        val page = topPlaylistPage() ?: return
        val bid = page.browseId
        popOnlinePage()
        if (bid.startsWith("spotify_pl_")) {
            val spId = bid.removePrefix("spotify_pl_")
            onlineLibraryStore.removeSpotifyPlaylistRecord(spId)
            playbackController.showStatusMessage("Removed \"${page.title}\" from library")
            return
        }
        viewModelScope.launch {
            val ok = playlistSyncManager.deleteRemotePlaylistConfirmed(ytPlaylistId = bid)
            if (ok) {
                val clean = bid.removePrefix("VL")
                _ytPlaylists.update { list -> list.filterNot { (it.browseId ?: it.id).removePrefix("VL") == clean } }
                onlineLibraryStore.removeSpotifyPlaylistRecord(clean)
                playbackController.showStatusMessage("Deleted \"${page.title}\" from YouTube Music")
            } else {
                playbackController.showStatusMessage("Could not delete \"${page.title}\" from YouTube Music")
            }
        }
    }

    suspend fun enableOnlinePlaylistCollaboration(): com.nivak.player.data.ytmusic.YtCollaborationResult {
        val page = topPlaylistPage()
            ?: return com.nivak.player.data.ytmusic.YtCollaborationResult(false, errorMessage = "Playlist not found")
        val res = ytMusicClient.enablePlaylistCollaboration(page.browseId)
        if (res.success) {
            updatePlaylistInStack(page.browseId) { it.copy(isCollaborative = true) }
            playbackController.showStatusMessage("Collaboration enabled for \"${page.title}\"")
        }
        return res
    }

    suspend fun disableOnlinePlaylistCollaboration(): Boolean {
        val page = topPlaylistPage() ?: return false
        val ok = ytMusicClient.disablePlaylistCollaboration(page.browseId)
        if (ok) {
            updatePlaylistInStack(page.browseId) { it.copy(isCollaborative = false, collaboratorsText = null) }
            playbackController.showStatusMessage("Closed contributions for \"${page.title}\"")
        }
        return ok
    }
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
        val resolved = item.resolveAudioOnly(hideVideoSongs.value) ?: item
        val song = placeholderSongFor(resolved)
        playbackController.registerYtMetadata(song.id, resolved)
        playbackController.playNext(song)
        playbackController.showStatusMessage("Playing next: ${resolved.title}")
    }

    fun addToQueueYtItem(item: YtMusicItem) {
        val resolved = item.resolveAudioOnly(hideVideoSongs.value) ?: item
        val song = placeholderSongFor(resolved)
        playbackController.registerYtMetadata(song.id, resolved)
        playbackController.addToQueue(song)
        playbackController.showStatusMessage("Added to queue: ${resolved.title}")
    }

    fun playNextCollectionOnline(
        item: YtMusicItem?,
        spotifyPlaylistId: String?,
        title: String,
        fallbackArt: String?
    ) {
        enqueueCollectionOnline(item, spotifyPlaylistId, title, fallbackArt, playNext = true)
    }

    fun addToQueueCollectionOnline(
        item: YtMusicItem?,
        spotifyPlaylistId: String?,
        title: String,
        fallbackArt: String?
    ) {
        enqueueCollectionOnline(item, spotifyPlaylistId, title, fallbackArt, playNext = false)
    }

    private fun enqueueCollectionOnline(
        item: YtMusicItem?,
        spotifyPlaylistId: String?,
        title: String,
        fallbackArt: String?,
        playNext: Boolean
    ) {
        viewModelScope.launch {
            playbackController.showStatusMessage("Loading $title…")
            val rawTracks: List<YtMusicItem> = when {
                item?.kind == YtMusicItemKind.ARTIST -> {
                    val bid = (item.browseId ?: item.id).takeIf { it.startsWith("UC") }
                        ?: ytMusicClient.search(item.title, OnlineSearchFilter.ARTISTS).artists.firstOrNull()?.let { it.browseId ?: it.id }
                    if (!bid.isNullOrBlank()) {
                        ytMusicClient.fetchArtistPage(bid, fallbackName = item.title, fallbackBanner = fallbackArt).topSongs
                    } else emptyList()
                }
                item != null -> {
                    val bid = (item.browseId ?: item.id).trim()
                    if (bid.isNotBlank()) {
                        ytMusicClient.fetchCollectionTracks(bid, requireAuth = ytSession.value.isSignedIn)
                    } else emptyList()
                }
                !spotifyPlaylistId.isNullOrBlank() -> {
                    runCatching {
                        spotifyPlaylistImporter.fetchPublicPlaylist("https://open.spotify.com/playlist/$spotifyPlaylistId")
                    }.getOrNull()?.tracks?.mapNotNull { t ->
                        ytMusicClient.search("${t.title} ${t.primaryArtist}", OnlineSearchFilter.SONGS).songs.firstOrNull()
                    }.orEmpty()
                }
                else -> emptyList()
            }.mapNotNull { it.resolveAudioOnly(hideVideoSongs.value) }

            if (rawTracks.isEmpty()) {
                playbackController.showStatusMessage("Could not load tracks for $title")
                return@launch
            }
            val songs = rawTracks.map { yt ->
                placeholderSongFor(yt).also { s -> playbackController.registerYtMetadata(s.id, yt) }
            }
            if (playbackController.uiState.value.currentSong == null) {
                playbackController.playSong(songs.first(), songs, isCollection = true)
            } else if (playNext) {
                songs.asReversed().forEach { playbackController.playNext(it) }
                playbackController.showStatusMessage("Playing $title next (${songs.size} tracks)")
            } else {
                songs.forEach { playbackController.addToQueue(it) }
                playbackController.showStatusMessage("Added $title to queue (${songs.size} tracks)")
            }
        }
    }

    fun toggleLikeYtItem(item: YtMusicItem) {
        val song = placeholderSongFor(item)
        val currentlyLiked = item.id in _likedOnlineKeys.value || song.isLiked ||
            onlineLibraryStore.snapshot.value.onlineLikedSongs.any { it.id == item.id }
        val nextLiked = !currentlyLiked
        _likedOnlineKeys.value = if (nextLiked) _likedOnlineKeys.value + item.id else _likedOnlineKeys.value - item.id
        onlineLibraryStore.recordOnlineLike(item, nextLiked)
        playbackController.registerYtMetadata(song.id, item)
        viewModelScope.launch { ytMusicClient.rateVideo(item.id, nextLiked) }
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

    fun downloadAllYtItems(
        items: List<YtMusicItem>,
        collectionTitle: String = "",
        collectionArtwork: String? = null,
        isAlbum: Boolean = false
    ) {
        if (items.isEmpty()) return
        viewModelScope.launch {
            items.forEach { item ->
                downloadManager.enqueueTrack(
                    AddonSearchTrack(
                        addonId = "",
                        addonName = "YouTube Music",
                        trackId = item.id,
                        title = item.title,
                        artist = item.artist,
                        album = item.album.ifBlank { if (isAlbum) collectionTitle else "" },
                        durationSec = item.durationSec,
                        artworkUrl = item.artworkUrl ?: collectionArtwork
                    ),
                    targetPlaylistId = null
                )
            }
            playbackController.showStatusMessage(
                "Queued ${items.size} tracks to Downloads"
            )
        }
    }

    fun playYtTrackWithList(track: YtMusicItem, list: List<YtMusicItem>) {
        val hideVideos = hideVideoSongs.value
        val resolvedTrack = track.resolveAudioOnly(hideVideos) ?: track
        val filteredItems = list.mapNotNull { it.resolveAudioOnly(hideVideos) }
            .let { items ->
                if (items.any { it.id == resolvedTrack.id }) items
                else listOf(resolvedTrack) + items
            }
            .distinctBy { it.id }
        val songs = filteredItems.map { item ->
            val song = placeholderSongFor(item)
            playbackController.registerYtMetadata(song.id, item)
            song
        }
        val activeSong = songs.firstOrNull { it.contentUri.endsWith("/${resolvedTrack.id}") }
            ?: placeholderSongFor(resolvedTrack).also { playbackController.registerYtMetadata(it.id, resolvedTrack) }

        playbackController.setUpgradingQuality(false)
        // Playlists & albums play in exact order first, never overwriting user Play Next / Add to Queue items
        playbackController.playSong(
            song = activeSong,
            queue = songs.ifEmpty { listOf(activeSong) },
            isCollection = true,
            preserveUserQueue = true
        )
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

    fun setDirectStreamFromAddons(enabled: Boolean) {
        viewModelScope.launch {
            settingsDataStore.setDirectStreamFromAddons(enabled && addons.value.isNotEmpty())
        }
    }

    fun setTrackLengthToleranceSec(seconds: Int) {
        val clamped = seconds.coerceIn(1, 20)
        _liveToleranceSec.value = clamped
        tolerancePersistJob?.cancel()
        tolerancePersistJob = viewModelScope.launch {
            kotlinx.coroutines.delay(140L)
            settingsDataStore.setAddonTrackLengthToleranceSec(clamped)
            _liveToleranceSec.value = null
        }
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
                    addonClient.clearAddonCooldown(res.data.id)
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
            addons.value.forEach {
                addonClient.clearAddonCooldown(it.id)
                addonRepository.refreshHealth(it.id)
            }
            _isBusy.value = false
            _statusMessage.value = "Refreshed all addon statuses"
        }
    }

    fun toggleAddonEnabled(addonId: String, enabled: Boolean) {
        addonClient.clearAddonCooldown(addonId)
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
        if (clean.isEmpty() || _searchSection.value == SearchSection.LIBRARY || !hasNetworkConnection()) {
            _searchSuggestions.value = emptyList()
            _searchEntitySuggestions.value = emptyList()
            return
        }
        suggestJob = viewModelScope.launch {
            delay(120L)
            if (sSeq != suggestSeq.get()) return@launch
            val fetched = runCatching {
                ytMusicClient.fetchSearchSuggestionsWithEntities(
                    clean,
                    hideVideoSongs = hideVideoSongs.value,
                    podcastsEnabled = podcastsEnabled.value
                )
            }.getOrDefault(YtMusicSuggestionsResult())
            if (sSeq != suggestSeq.get()) return@launch
            _searchSuggestions.value = fetched.queries
            _searchEntitySuggestions.value = fetched.entities
        }
    }

    fun searchOnline(query: String, immediate: Boolean = false) {
        activeSearchCancelFlag.set(true)
        onlineSearchJob?.cancel()
        suggestJob?.cancel()
        val seq = searchSeq.incrementAndGet()
        val clean = query.trim()
        lastYoutubeSearchQuery = clean
        if (clean.isBlank()) {
            _searchSuggestions.value = emptyList()
            _searchEntitySuggestions.value = emptyList()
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
        val hideVideos = hideVideoSongs.value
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
                if (!clean.equals(lastCompletedYtQuery, ignoreCase = true)) {
                    _ytSearchResults.value = YtMusicSearchResponse()
                }
                _ytSearchError.value = SearchErrorState.NONE
                val ytSearchAttempt = sourceManager.searchBuiltIn(
                    clean,
                    filter,
                    hideVideoSongs = hideVideos,
                    podcastsEnabled = podcastsEnabled.value
                )
                if (seq != searchSeq.get() || cancelFlag.get()) return@launch
                ytSearchAttempt.onSuccess { res ->
                    lastCompletedYtQuery = clean
                    _ytSearchResults.value = YtMusicSearchResponse(
                        topResult = res.topResult,
                        songs = res.songs,
                        artists = res.artists,
                        albums = res.albums,
                        playlists = res.playlists,
                        podcasts = res.podcasts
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
        val useDirectAddon = directStreamFromAddons.value && enabledAddons.isNotEmpty()
        val ytVideoId = (videoIdForRadio?.takeIf { it.matches(Regex("""^[A-Za-z0-9_-]{11}$""")) }
            ?: track.trackId.takeIf { it.matches(Regex("""^[A-Za-z0-9_-]{11}$""")) })

        // Default (Direct stream from addons = OFF): ALWAYS start YT Music standard quality first
        // so playback starts immediately, while Hi-Res addon fetching & replacement run in background.
        if (!useDirectAddon && !ytVideoId.isNullOrBlank()) {
            startInstantYtPlayback(track = track, ytVideoId = ytVideoId)
            return
        }

        if (_isResolvingStream.value) return
        playbackController.setUpgradingQuality(false)

        viewModelScope.launch {
            _isResolvingStream.value = true
            if (!useDirectAddon) {
                val matchedVid = ytMusicClient.findVideoId(track.title, track.artist)
                if (!matchedVid.isNullOrBlank()) {
                    _isResolvingStream.value = false
                    startInstantYtPlayback(track = track, ytVideoId = matchedVid)
                    return@launch
                }
            }

            val startRes = if (useDirectAddon) {
                val addonRes = addonClient.resolveFastestBestStream(
                    orderedAddons = enabledAddons,
                    track = track,
                    toleranceSec = trackLengthToleranceSec.value
                )
                if (addonRes is AddonResult.Success) addonRes
                else addonClient.resolveDirectYtMusicStream(track)
            } else {
                val direct = addonClient.resolveDirectYtMusicStream(track)
                if (direct is AddonResult.Success) {
                    direct
                } else if (enabledAddons.isNotEmpty()) {
                    addonClient.resolveFastestBestStream(
                        orderedAddons = enabledAddons,
                        track = track,
                        toleranceSec = trackLengthToleranceSec.value
                    )
                } else direct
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

    private fun startInstantYtPlayback(track: AddonSearchTrack, ytVideoId: String) {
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
        val ytItem = YtMusicItem(
            id = ytVideoId,
            title = track.title,
            subtitle = track.artist,
            artist = track.artist,
            album = track.album,
            artworkUrl = highArtwork,
            durationSec = track.durationSec,
            kind = YtMusicItemKind.SONG,
            musicVideoType = YtMusicClient.MUSIC_VIDEO_TYPE_ATV
        )
        playbackController.playOnlineSongWithRadio(instantSong, ytItem)
    }

    fun playYtMusicItem(item: YtMusicItem) {
        when (item.kind) {
            YtMusicItemKind.SONG -> {
                val enabledAddons = addons.value.filter { it.enabled && !it.requiresBitChordAuth }
                val useDirectAddon = directStreamFromAddons.value && enabledAddons.isNotEmpty()
                if (useDirectAddon && !item.id.startsWith("spotify:")) {
                    streamTrack(
                        AddonSearchTrack(
                            addonId = "",
                            addonName = "YouTube Music",
                            trackId = item.id,
                            title = item.title,
                            artist = item.artist,
                            album = item.album,
                            durationSec = item.durationSec,
                            artworkUrl = item.artworkUrl
                        ),
                        videoIdForRadio = item.id
                    )
                    return
                }
                if (item.id.startsWith("spotify:")) {
                    viewModelScope.launch {
                        val vid = ytMusicClient.findVideoId(item.title, item.artist)
                        if (vid.isNullOrBlank()) {
                            playbackController.showStatusMessage("Could not find stream for ${item.title}")
                            return@launch
                        }
                        val ytResolved = item.copy(
                            id = vid,
                            musicVideoType = YtMusicClient.MUSIC_VIDEO_TYPE_ATV
                        )
                        playbackController.setUpgradingQuality(false)
                        playbackController.playOnlineSongWithRadio(placeholderSongFor(ytResolved), ytResolved)
                    }
                    return
                }
                val resolved = item.resolveAudioOnly(hideVideoSongs.value) ?: item
                val song = placeholderSongFor(resolved)
                playbackController.setUpgradingQuality(false)
                playbackController.playOnlineSongWithRadio(song, resolved)
            }
            YtMusicItemKind.ARTIST, YtMusicItemKind.ALBUM, YtMusicItemKind.PLAYLIST, YtMusicItemKind.PODCAST -> {
                openYtCollection(item)
            }
        }
    }

    fun playMergedLibraryList(targetSong: Song, list: List<Song>) {
        if (!targetSong.contentUri.startsWith("spotify-track://")) {
            val ytSongs = list.filter { !it.contentUri.startsWith("spotify-track://") }
            playbackController.playSong(
                song = targetSong,
                queue = ytSongs.ifEmpty { listOf(targetSong) },
                isCollection = true,
                preserveUserQueue = true
            )
            return
        }
        viewModelScope.launch {
            playbackController.showStatusMessage("Resolving ${targetSong.title}…")
            val vid = ytMusicClient.findVideoId(targetSong.title, targetSong.artist)
            if (vid.isNullOrBlank()) {
                playbackController.showStatusMessage("Could not stream ${targetSong.title}")
                return@launch
            }
            val resolvedSong = targetSong.copy(
                contentUri = com.nivak.player.data.sources.SourceManager.lazyStreamUri(vid),
                filePath = "ytmusic://$vid",
                folderPath = "ytmusic://$vid"
            )
            val cleanedQueue = list.map { if (it.id == targetSong.id) resolvedSong else it }
                .filter { !it.contentUri.startsWith("spotify-track://") }
            playbackController.playSong(
                song = resolvedSong,
                queue = cleanedQueue.ifEmpty { listOf(resolvedSong) },
                isCollection = true,
                preserveUserQueue = true
            )
        }
    }

    fun openSpotifySavedPlaylist(spotifyPlaylistId: String, title: String, artworkUrl: String?) {
        val bid = "spotify_pl_$spotifyPlaylistId"
        pushOnlinePage(
            OnlineOverlayPage.Playlist(
                YtMusicCollectionPage(
                    browseId = bid,
                    title = title,
                    subtitle = "Spotify Playlist",
                    artworkUrl = artworkUrl
                )
            )
        )
        _isLoadingOnlinePage.value = true
        viewModelScope.launch {
            val fetched = runCatching {
                spotifyPlaylistImporter.fetchPublicPlaylist("https://open.spotify.com/playlist/$spotifyPlaylistId")
            }.getOrNull()
            if (fetched != null) {
                val tracks = fetched.tracks.mapIndexed { idx, t ->
                    YtMusicItem(
                        id = "spotify:${spotifyPlaylistId}_$idx",
                        title = t.title,
                        subtitle = t.artistSummary,
                        artist = t.artistSummary,
                        album = t.album,
                        artworkUrl = t.coverUrl ?: artworkUrl,
                        durationSec = (t.durationMs / 1000L).toInt(),
                        kind = YtMusicItemKind.SONG,
                        musicVideoType = YtMusicClient.MUSIC_VIDEO_TYPE_ATV
                    )
                }
                updatePlaylistInStack(bid) {
                    it.copy(
                        artworkUrl = fetched.coverUrl ?: artworkUrl,
                        tracks = tracks,
                        subtitle = "Spotify • ${tracks.size} tracks"
                    )
                }
            }
            _isLoadingOnlinePage.value = false
        }
    }

    private fun enqueueYtMusicRadio(title: String, artist: String, knownVideoId: String?) {
        viewModelScope.launch {
            val vid = knownVideoId?.takeIf { it.isNotBlank() } ?: ytMusicClient.findVideoId(title, artist) ?: return@launch
            val res = ytMusicClient.fetchWatchQueue(videoId = vid, playlistId = "RDAMVM$vid")
            val hideVideos = hideVideoSongs.value
            val radioItems = res.tracks.filterNot { it.id == vid }
                .mapNotNull { it.resolveAudioOnly(hideVideos) }
            if (radioItems.isEmpty()) return@launch
            val placeholderSongs = radioItems.map { item ->
                val song = placeholderSongFor(item)
                playbackController.registerYtMetadata(song.id, item)
                song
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

    val onlineLibrarySnapshot = onlineLibraryStore.snapshot

    fun isAlbumSaved(page: YtMusicCollectionPage): Boolean {
        if (!page.isAlbum) return false
        return onlineLibraryStore.isAlbumSaved(page.browseId, page.title, page.artist)
    }

    fun toggleSaveAlbum(page: YtMusicCollectionPage) {
        if (!page.isAlbum) return
        val currentlySaved = onlineLibraryStore.isAlbumSaved(page.browseId, page.title, page.artist)
        val item = YtMusicItem(
            id = page.browseId,
            title = page.title,
            subtitle = page.subtitle.ifBlank { page.artist.ifBlank { "Album" } },
            artist = page.artist,
            album = page.title,
            artworkUrl = page.artworkUrl,
            kind = YtMusicItemKind.ALBUM,
            browseId = page.browseId
        )
        onlineLibraryStore.setAlbumSaved(item, !currentlySaved)
        playbackController.showStatusMessage(
            if (!currentlySaved) "Added \"${page.title}\" to Albums"
            else "Removed \"${page.title}\" from Albums"
        )
    }
}
