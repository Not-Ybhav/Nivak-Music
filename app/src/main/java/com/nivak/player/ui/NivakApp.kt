package com.nivak.player.ui

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.nivak.player.CrashLogStore
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.nivak.player.ui.addons.AddonViewModel
import com.nivak.player.ui.addons.AddonsSettingsScreen
import com.nivak.player.ui.ytmusic.OnlineArtistPageScreen
import com.nivak.player.ui.ytmusic.OnlinePlaylistPageScreen
import com.nivak.player.ui.ytmusic.YtMusicLoginScreen
import com.nivak.player.ui.components.AddToPlaylistBottomSheet
import com.nivak.player.ui.components.ContextMenuAction
import com.nivak.player.ui.components.FluidBottomNavBar
import com.nivak.player.ui.components.NavTabItem
import com.nivak.player.ui.components.NivakContextMenu
import com.nivak.player.ui.components.SongInfoDialog
import com.nivak.player.ui.home.HomeScreen
import com.nivak.player.ui.home.HomeViewModel
import com.nivak.player.ui.library.LibraryScreen
import com.nivak.player.ui.library.LibraryViewModel
import com.nivak.player.ui.library.SongCollectionScreen
import com.nivak.player.ui.onboarding.OnboardingScreen
import com.nivak.player.ui.player.FullPlayerScreen
import com.nivak.player.ui.player.PlayerActions
import com.nivak.player.ui.player.PlayerSettings
import com.nivak.player.ui.search.SearchScreen
import com.nivak.player.ui.search.SearchViewModel
import com.nivak.player.ui.settings.SettingsScreen
import com.nivak.player.ui.settings.SettingsViewModel
import com.nivak.player.ui.theme.NivakFloatingPopupPill
import com.nivak.player.ui.theme.NivakMotion
import com.nivak.player.ui.theme.NivakTheme
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val BottomTabs = listOf(
    NavTabItem("home", "Home", Icons.Rounded.Home),
    NavTabItem("search", "Search", Icons.Rounded.Search),
    NavTabItem("library", "Library", Icons.Rounded.LibraryMusic)
)

private fun tabOrder(route: String?): Int = when (route) {
    "home" -> 0
    "search" -> 1
    "library" -> 2
    else -> 3
}

@Composable
fun NivakApp(
    mainViewModel: MainViewModel = hiltViewModel(),
    openAnnouncementsNonce: Int = 0
) {
    val loadedSettings by mainViewModel.loadedSettings.collectAsState()
    val settings by mainViewModel.settings.collectAsState()
    val spotifyCanvasAuth by mainViewModel.spotifyCanvasAuth.collectAsState()
    val updateUiState by mainViewModel.updateUiState.collectAsState()
    val announcementsUiState by mainViewModel.announcementsUiState.collectAsState()
    val playbackState by mainViewModel.playbackState.collectAsState()
    val playlists by mainViewModel.playlists.collectAsState()
    val scanProgress by mainViewModel.scanProgress.collectAsState()
    val lyrics by mainViewModel.lyrics.collectAsState()
    val songForPlaylist by mainViewModel.songForPlaylistSheet.collectAsState()
    val songForInfo by mainViewModel.songForInfoDialog.collectAsState()
    val songForOptionsMenu by mainViewModel.songForOptionsMenu.collectAsState()

    // Auto-dismiss floating glass popup pill after 2.4s
    LaunchedEffect(playbackState.statusMessage) {
        if (!playbackState.statusMessage.isNullOrBlank()) {
            delay(2400L)
            mainViewModel.clearMessage()
        }
    }

    // Apply or release locked maximum display refresh rate immediately when toggled
    val hostContext = LocalContext.current
    LaunchedEffect(settings.forceMaxRefreshRate, hostContext) {
        var ctx = hostContext
        while (ctx is android.content.ContextWrapper && ctx !is android.app.Activity) {
            ctx = ctx.baseContext
        }
        val activity = ctx as? android.app.Activity ?: return@LaunchedEffect
        val window = activity.window ?: return@LaunchedEffect
        runCatching {
            val lp = window.attributes
            if (settings.forceMaxRefreshRate) {
                val display = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                    activity.display
                } else {
                    @Suppress("DEPRECATION")
                    activity.windowManager.defaultDisplay
                }
                if (display != null) {
                    val cur = display.mode
                    val best = display.supportedModes
                        .filter { it.physicalWidth == cur.physicalWidth && it.physicalHeight == cur.physicalHeight }
                        .maxByOrNull { it.refreshRate }
                        ?: display.supportedModes.maxByOrNull { it.refreshRate }
                    if (best != null) {
                        lp.preferredDisplayModeId = best.modeId
                        lp.preferredRefreshRate = best.refreshRate
                    }
                }
            } else {
                lp.preferredDisplayModeId = 0
                lp.preferredRefreshRate = 0f
            }
            window.attributes = lp
        }
    }

    NivakTheme(
        themeMode = settings.themeMode,
        colorProfile = settings.colorProfile,
        dynamicColor = settings.dynamicColor,
        hapticsEnabled = settings.hapticsEnabled
    ) {
        if (loadedSettings == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
            )
            return@NivakTheme
        }

        if (!settings.onboardingCompleted) {
            OnboardingScreen(
                onFinished = { name, audioGranted ->
                    mainViewModel.completeOnboarding(name, onTriggerScan = audioGranted)
                }
            )
            return@NivakTheme
        }

        val navController = rememberNavController()
        val navBackStackEntry by navController.currentBackStackEntryAsState()
        val currentRoute = navBackStackEntry?.destination?.route
        val coroutineScope = rememberCoroutineScope()

        val homeListState = rememberLazyListState()
        val searchListState = rememberLazyListState()
        val libraryListState = rememberLazyListState()

        var isPlayerExpandedTarget by remember { mutableStateOf(false) }
        val playerExpandAnim = remember { Animatable(0f) }
        var playerExpandJob by remember { mutableStateOf<Job?>(null) }
        val playerExpandSpring = remember {
            spring<Float>(dampingRatio = 0.86f, stiffness = 360f, visibilityThreshold = 0.001f)
        }
        val animatePlayerExpanded: (Boolean, Float) -> Unit = { expanded, initialVelocity ->
            isPlayerExpandedTarget = expanded
            playerExpandJob?.cancel()
            playerExpandJob = coroutineScope.launch {
                playerExpandAnim.animateTo(
                    targetValue = if (expanded) 1f else 0f,
                    animationSpec = playerExpandSpring,
                    initialVelocity = initialVelocity
                )
            }
        }
        LaunchedEffect(playbackState.currentSong?.id) {
            if (playbackState.currentSong == null) {
                isPlayerExpandedTarget = false
                playerExpandJob?.cancel()
                playerExpandAnim.snapTo(0f)
            }
        }

        var rootSizePx by remember { mutableStateOf(IntSize.Zero) }
        var miniPlayerBoundsInRoot by remember { mutableStateOf(Rect.Zero) }
        var isMiniPlayerExpanded by remember { mutableStateOf(false) }
        var searchFocusTrigger by remember { mutableIntStateOf(0) }
        var lastSearchTapMs by remember { mutableLongStateOf(0L) }

        val homeViewModel: HomeViewModel = hiltViewModel()
        val searchViewModel: SearchViewModel = hiltViewModel()
        val libraryViewModel: LibraryViewModel = hiltViewModel()
        val settingsViewModel: SettingsViewModel = hiltViewModel()
        val addonViewModel: AddonViewModel = hiltViewModel()
        val addonDownloadTasks by addonViewModel.downloadTasks.collectAsState()
        val ytSession by addonViewModel.ytSession.collectAsState()
        val ytHomeShelves by addonViewModel.ytHomeShelves.collectAsState()
        val ytMoods by addonViewModel.ytMoods.collectAsState()
        val ytPlaylists by addonViewModel.ytPlaylists.collectAsState()
        val showYtLogin by addonViewModel.showYtLogin.collectAsState()
        val onlinePlaylistPage by addonViewModel.onlinePlaylistPage.collectAsState()
        val onlineArtistPage by addonViewModel.onlineArtistPage.collectAsState()
        val isLoadingOnlinePage by addonViewModel.isLoadingOnlinePage.collectAsState()
        val ytMenuSong by addonViewModel.ytMenuSong.collectAsState()
        val downloadingKeys = remember(addonDownloadTasks) {
            addonDownloadTasks
                .filter {
                    it.status == com.nivak.player.data.addons.AddonDownloadStatus.QUEUED ||
                        it.status == com.nivak.player.data.addons.AddonDownloadStatus.DOWNLOADING
                }
                .map { it.songKey }
                .toSet()
        }
        val downloadedKeys = remember(addonDownloadTasks) {
            addonDownloadTasks
                .filter { it.status == com.nivak.player.data.addons.AddonDownloadStatus.COMPLETED }
                .map { it.songKey }
                .toSet()
        }

        val allSongs by mainViewModel.allSongs.collectAsState()

        LaunchedEffect(openAnnouncementsNonce) {
            if (openAnnouncementsNonce > 0 && currentRoute != "settings") {
                navController.navigate("settings") {
                    launchSingleTop = true
                }
            }
        }

        // Keep selected tab index accurate even on nested routes
        val selectedTabIndex = when {
            currentRoute == "search" -> 1
            currentRoute == "library" -> 2
            else -> 0
        }

        // Auto-collapse expanded navigation-bar MiniPlayer as soon as the user starts scrolling
        val activeListState = when (currentRoute) {
            "search" -> searchListState
            "library" -> libraryListState
            else -> homeListState
        }
        LaunchedEffect(activeListState, isMiniPlayerExpanded) {
            if (!isMiniPlayerExpanded) return@LaunchedEffect
            snapshotFlow { activeListState.isScrollInProgress }
                .distinctUntilChanged()
                .collect { scrolling ->
                    if (scrolling) isMiniPlayerExpanded = false
                }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { rootSizePx = it }
        ) {
                Scaffold(
                    containerColor = MaterialTheme.colorScheme.background,
                    bottomBar = {
                        Column(modifier = Modifier.navigationBarsPadding()) {
                            FluidBottomNavBar(
                                tabs = BottomTabs,
                                selectedIndex = selectedTabIndex,
                                playbackState = playbackState,
                                onExpandPlayer = { animatePlayerExpanded(true, 0f) },
                                onPlayPause = mainViewModel::togglePlayPause,
                                onNext = mainViewModel::skipNext,
                                onPrevious = mainViewModel::skipPrevious,
                                onToggleLike = {
                                    playbackState.currentSong?.id?.let(mainViewModel::toggleLike)
                                },
                                isMusicExpanded = isMiniPlayerExpanded,
                                onMusicExpandedChange = { isMiniPlayerExpanded = it },
                                onMiniPlayerBoundsChanged = { miniPlayerBoundsInRoot = it },
                                onSelectTab = { tab ->
                                    // Always close overlays, expanded player & expanded MiniPlayer on tab tap
                                    addonViewModel.dismissOnlinePlaylistPage()
                                    addonViewModel.dismissOnlineArtistPage()
                                    animatePlayerExpanded(false, 0f)
                                    isMiniPlayerExpanded = false

                                    if (tab.route == "search") {
                                        val now = android.os.SystemClock.elapsedRealtime()
                                        if (now - lastSearchTapMs <= 420L) {
                                            searchFocusTrigger++
                                            lastSearchTapMs = 0L
                                        } else {
                                            lastSearchTapMs = now
                                        }
                                    } else {
                                        lastSearchTapMs = 0L
                                    }

                                    if (currentRoute == tab.route) {
                                        // Smooth scroll-to-top when re-tapping the active tab
                                        coroutineScope.launch {
                                            when (tab.route) {
                                                "home" -> homeListState.animateScrollToItem(0)
                                                "search" -> searchListState.animateScrollToItem(0)
                                                "library" -> libraryListState.animateScrollToItem(0)
                                            }
                                        }
                                    } else if (tab.route == "home") {
                                        // Guarantee Home button ALWAYS returns cleanly to Home
                                        val popped = navController.popBackStack("home", inclusive = false)
                                        if (!popped) {
                                            navController.navigate("home") {
                                                popUpTo(0) { inclusive = true }
                                                launchSingleTop = true
                                            }
                                        }
                                    } else {
                                        navController.navigate(tab.route) {
                                            popUpTo("home") {
                                                saveState = true
                                            }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    }
                                }
                            )
                        }
                    }
                ) { innerPadding ->
                    Box(modifier = Modifier.fillMaxSize()) {
                    NavHost(
                        navController = navController,
                        startDestination = "home",
                        enterTransition = {
                            val from = tabOrder(initialState.destination.route)
                            val to = tabOrder(targetState.destination.route)
                            val dir = if (to >= from) 1 else -1
                            slideInHorizontally(tween(260, easing = NivakMotion.FluidEasing)) { dir * it / 8 } + fadeIn(tween(210))
                        },
                        exitTransition = {
                            val from = tabOrder(initialState.destination.route)
                            val to = tabOrder(targetState.destination.route)
                            val dir = if (to >= from) -1 else 1
                            slideOutHorizontally(tween(220, easing = NivakMotion.FluidEasing)) { dir * it / 10 } + fadeOut(tween(150))
                        },
                        popEnterTransition = {
                            slideInHorizontally(tween(250, easing = NivakMotion.FluidEasing)) { -it / 10 } + fadeIn(tween(200))
                        },
                        popExitTransition = {
                            slideOutHorizontally(tween(220, easing = NivakMotion.FluidEasing)) { it / 8 } + fadeOut(tween(150))
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(bottom = innerPadding.calculateBottomPadding() * 0.0f)
                    ) {
                        composable("home") {
                            val speedDial by homeViewModel.speedDial.collectAsState()
                            val topPicks by homeViewModel.topPicks.collectAsState()
                            val mixes by homeViewModel.mixes.collectAsState()
                            val favArtists by homeViewModel.favoriteArtists.collectAsState()
                            val recentlyPlayed by homeViewModel.recentlyPlayed.collectAsState()
                            val recentlyAdded by homeViewModel.recentlyAdded.collectAsState()

                            HomeScreen(
                                userName = settings.userName,
                                allSongs = allSongs,
                                speedDial = speedDial,
                                topPicks = topPicks,
                                mixes = mixes,
                                favoriteArtists = favArtists,
                                recentlyPlayed = recentlyPlayed,
                                recentlyAdded = recentlyAdded,
                                scanProgress = scanProgress,
                                listState = homeListState,
                                // Playing a song smoothly updates the floating Mini Player instead of hijacking full screen!
                                onPlaySong = { song, queue ->
                                    mainViewModel.playSong(song, queue)
                                },
                                onSongMore = mainViewModel::openSongOptionsMenu,
                                onTogglePin = mainViewModel::togglePin,
                                onDiceClick = { mainViewModel.playRandomSong() },
                                onOpenArtist = { artist -> addonViewModel.openYtArtistByName(artist) },
                                onOpenMix = { mix -> navController.navigate("mix/${Uri.encode(mix.id)}") },
                                onOpenSettings = { navController.navigate("settings") },
                                onRescan = {
                                    mainViewModel.triggerLibraryScan(forceFull = false)
                                    addonViewModel.refreshYtMusicAccountAndFeed()
                                },
                                modifier = Modifier.statusBarsPadding(),
                                showSpeedDial = settings.showSpeedDial,
                                ytSignedIn = ytSession.isSignedIn,
                                ytAvatarUrl = ytSession.accountAvatarUrl,
                                ytHomeShelves = ytHomeShelves,
                                ytMoods = ytMoods,
                                ytPlaylists = ytPlaylists,
                                onOpenYtLogin = addonViewModel::openYtLogin,
                                onOpenYtLiked = addonViewModel::openYtLikedSongs,
                                onPlayYtItem = addonViewModel::playYtMusicItem,
                                onYtSongLongPress = addonViewModel::openYtSongMenu,
                                onOpenYtMood = addonViewModel::openYtMood,
                                unreadBadgeCount = announcementsUiState.unreadCount + if (updateUiState.isUpdateAvailable) 1 else 0
                            )
                        }

                        composable("search") {
                            val query by searchViewModel.query.collectAsState()
                            val results by searchViewModel.results.collectAsState()
                            val isSearching by searchViewModel.isSearching.collectAsState()
                            val recent by searchViewModel.recentSearches.collectAsState()
                            val recommended by searchViewModel.recommendedQueries.collectAsState()
                            val searchSection by addonViewModel.searchSection.collectAsState()
                            val searchSuggestions by addonViewModel.searchSuggestions.collectAsState()
                            val ytSearchError by addonViewModel.ytSearchError.collectAsState()
                            val addonSearchError by addonViewModel.addonSearchError.collectAsState()
                            val onlineResults by addonViewModel.onlineResults.collectAsState()
                            val isSearchingOnline by addonViewModel.isSearchingOnline.collectAsState()
                            val onlineFilter by addonViewModel.onlineSearchFilter.collectAsState()
                            val ytSearchResults by addonViewModel.ytSearchResults.collectAsState()
                            val likedOnlineKeys by addonViewModel.likedOnlineKeys.collectAsState()

                            SearchScreen(
                                query = query,
                                results = results,
                                isSearching = isSearching,
                                recentSearches = recent,
                                recommendedQueries = recommended,
                                currentSongId = playbackState.currentSong?.id,
                                listState = searchListState,
                                onQueryChange = searchViewModel::onQueryChange,
                                onSubmitQuery = searchViewModel::submitQuery,
                                onDeleteRecent = searchViewModel::deleteRecent,
                                onClearRecent = searchViewModel::clearRecent,
                                onPlaySong = { song, queue ->
                                    mainViewModel.playSong(song, queue)
                                },
                                onOpenArtist = { artist -> navController.navigate("artist/${Uri.encode(artist.name)}") },
                                onOpenAlbum = { album -> navController.navigate("album/${Uri.encode(album.key)}") },
                                onOpenPlaylist = { playlist -> navController.navigate("playlist/${playlist.id}/${Uri.encode(playlist.name)}") },
                                onSongMore = mainViewModel::openSongOptionsMenu,
                                onToggleLikeLocalSong = { s -> mainViewModel.toggleLike(s.id) },
                                onPlayNextLocalSong = mainViewModel::playNext,
                                onAddToQueueLocalSong = mainViewModel::addToQueue,
                                onAddToPlaylistLocalSong = mainViewModel::openAddToPlaylistSheet,
                                modifier = Modifier.statusBarsPadding(),
                                searchSection = searchSection,
                                onSearchSectionChange = { sec -> addonViewModel.setSearchSection(sec, query) },
                                searchFocusTrigger = searchFocusTrigger,
                                searchSuggestions = searchSuggestions,
                                ytSearchError = ytSearchError,
                                addonSearchError = addonSearchError,
                                onRetryOnlineSearch = { addonViewModel.searchOnline(query, immediate = true) },
                                onlineResults = onlineResults,
                                isSearchingOnline = isSearchingOnline,
                                onSearchOnline = addonViewModel::searchOnline,
                                onStreamOnlineTrack = addonViewModel::streamTrack,
                                onDownloadOnlineTrack = addonViewModel::downloadTrack,
                                onOpenAddonsSettings = { navController.navigate("settings") },
                                onlineSearchFilter = onlineFilter,
                                onSelectOnlineFilter = { filter -> addonViewModel.setOnlineSearchFilter(filter, query) },
                                ytSearchResults = ytSearchResults,
                                likedOnlineKeys = likedOnlineKeys,
                                onPlayYtItem = addonViewModel::playYtMusicItem,
                                onDownloadYtItem = addonViewModel::downloadYtItem,
                                onToggleLikeYtItem = addonViewModel::toggleLikeYtItem,
                                onPlayNextYtItem = addonViewModel::playNextYtItem,
                                onAddToQueueYtItem = addonViewModel::addToQueueYtItem,
                                onAddToPlaylistYtItem = { item ->
                                    mainViewModel.openAddToPlaylistSheet(addonViewModel.placeholderSongFor(item))
                                },
                                onToggleLikeAddonTrack = addonViewModel::toggleLikeAddonTrack,
                                onPlayNextAddonTrack = addonViewModel::playNextAddonTrack,
                                onAddToQueueAddonTrack = addonViewModel::addToQueueAddonTrack,
                                onAddToPlaylistAddonTrack = { track ->
                                    mainViewModel.openAddToPlaylistSheet(addonViewModel.placeholderSongForTrack(track))
                                }
                            )
                        }

                        composable("library") {
                            val filter by libraryViewModel.selectedFilter.collectAsState()
                            val sort by libraryViewModel.selectedSort.collectAsState()
                            val liked by libraryViewModel.likedSongs.collectAsState()
                            val favorites by libraryViewModel.favoriteSongs.collectAsState()
                            val libPlaylists by libraryViewModel.playlists.collectAsState()
                            val albums by libraryViewModel.albums.collectAsState()
                            val artists by libraryViewModel.artists.collectAsState()
                            val folders by libraryViewModel.folders.collectAsState()
                            val allFolders by libraryViewModel.allFolders.collectAsState()
                            val isScanning by libraryViewModel.isScanning.collectAsState()

                            LibraryScreen(
                                selectedFilter = filter,
                                selectedSort = sort,
                                likedSongs = liked,
                                favoriteSongs = favorites,
                                playlists = libPlaylists,
                                albums = albums,
                                artists = artists,
                                folders = folders,
                                allFolders = allFolders,
                                isScanning = isScanning,
                                listState = libraryListState,
                                onSelectFilter = libraryViewModel::selectFilter,
                                onSelectSort = libraryViewModel::selectSort,
                                onCreatePlaylist = libraryViewModel::createPlaylist,
                                onDeletePlaylist = libraryViewModel::deletePlaylist,
                                onToggleFolderExclusion = libraryViewModel::toggleFolderExclusion,
                                onRescanFolders = libraryViewModel::rescanLibrary,
                                onOpenLiked = { navController.navigate("auto/liked") },
                                onOpenFavorites = { navController.navigate("auto/favorites") },
                                onOpenPlaylist = { pl -> navController.navigate("playlist/${pl.id}/${Uri.encode(pl.name)}") },
                                onOpenAlbum = { alb -> navController.navigate("album/${Uri.encode(alb.key)}") },
                                onOpenArtist = { art -> navController.navigate("artist/${Uri.encode(art.name)}") },
                                onOpenFolder = { fld -> navController.navigate("folder/${Uri.encode(fld.path)}/${Uri.encode(fld.name)}") },
                                modifier = Modifier.statusBarsPadding(),
                                ytSignedIn = ytSession.isSignedIn,
                                ytLikedCount = addonViewModel.ytLikedSongs.collectAsState().value.size,
                                ytPlaylists = ytPlaylists,
                                onOpenYtLiked = addonViewModel::openYtLikedSongs,
                                onOpenYtPlaylist = addonViewModel::playYtMusicItem
                            )
                        }

                        composable("settings") {
                            val st by settingsViewModel.settings.collectAsState()
                            val flds by settingsViewModel.folders.collectAsState()
                            val prog by settingsViewModel.scanProgress.collectAsState()
                            val eq by settingsViewModel.eqInfo.collectAsState()
                            val tgState by settingsViewModel.telegramUiState.collectAsState()
                            val scAuth by settingsViewModel.spotifyCanvasAuth.collectAsState()
                            val updState by settingsViewModel.updateUiState.collectAsState()
                            val annState by settingsViewModel.announcementsUiState.collectAsState()

                            SettingsScreen(
                                settings = st,
                                folders = flds,
                                scanProgress = prog,
                                eqInfo = eq,
                                openAnnouncementsNonce = openAnnouncementsNonce,
                                updateUiState = updState,
                                onCheckForUpdates = settingsViewModel::checkForUpdates,
                                onSelectUpdateAsset = settingsViewModel::selectUpdateAsset,
                                onDownloadAndVerifyUpdate = settingsViewModel::downloadAndVerifyUpdate,
                                onInstallVerifiedUpdate = settingsViewModel::installVerifiedUpdate,
                                onRefreshInstallPermission = settingsViewModel::refreshInstallPermission,
                                announcementsUiState = annState,
                                onCheckAnnouncements = settingsViewModel::checkAnnouncements,
                                onMarkAnnouncementRead = settingsViewModel::markAnnouncementRead,
                                onMarkAllAnnouncementsRead = settingsViewModel::markAllAnnouncementsRead,
                                onBack = { navController.popBackStack() },
                                modifier = Modifier.statusBarsPadding(),
                                onRefreshEq = settingsViewModel::refreshEqualizer,
                                onUpdateName = settingsViewModel::updateUserName,
                                onRescan = settingsViewModel::rescanLibrary,
                                onToggleFolderExclusion = settingsViewModel::toggleFolderExclusion,
                                onThemeModeChange = settingsViewModel::setThemeMode,
                                onColorProfileChange = settingsViewModel::setColorProfile,
                                onPlayerThemeChange = settingsViewModel::setPlayerTheme,
                                onLyricsStyleChange = settingsViewModel::setLyricsStyle,
                                onLyricsBackgroundModeChange = settingsViewModel::setLyricsBackgroundMode,
                                onProgressBarStyleChange = settingsViewModel::setProgressBarStyle,
                                onAnimatedArtworkChange = settingsViewModel::setAnimatedArtworkEnabled,
                                onAnimatedArtistCanvasChange = settingsViewModel::setAnimatedArtistCanvasEnabled,
                                onAnimatedArtworkMobileDataChange = settingsViewModel::setAnimatedArtworkOnMobileData,
                                spotifyCanvasAuth = scAuth,
                                onSpotifyCanvasDisabledChange = settingsViewModel::setSpotifyCanvasDisabled,
                                onSpotifyCanvasPrioritizeChange = settingsViewModel::setSpotifyCanvasPrioritize,
                                onSpotifyCanvasAutoHideChange = settingsViewModel::setSpotifyCanvasAutoHideControls,
                                onSaveSpotifySpDc = settingsViewModel::saveSpotifySpDc,
                                onRemoveSpotifySpDc = settingsViewModel::removeSpotifySpDc,
                                onMusicTransitionChange = settingsViewModel::setMusicChangeTransition,
                                onDynamicColorChange = settingsViewModel::setDynamicColor,
                                onReducedEffectsChange = settingsViewModel::setReducedEffects,
                                onLinearProgressChange = settingsViewModel::setLinearProgressBar,
                                onLiveBackgroundChange = settingsViewModel::setLiveBackground,
                                onBlurUnfocusedLyricsChange = settingsViewModel::setBlurUnfocusedLyrics,
                                onSaveLyricsSources = settingsViewModel::saveLyricsSources,
                                onAutoMixEnabledChange = settingsViewModel::setAutoMixEnabled,
                                onAutoMixStyleChange = settingsViewModel::setAutoMixStyle,
                                onGaplessChange = settingsViewModel::setGaplessPlayback,
                                onCrossfadeChange = settingsViewModel::setCrossfadeSeconds,
                                onEqualizerEnabledChange = settingsViewModel::setEqualizerEnabled,
                                onSelectEqPreset = settingsViewModel::selectEqualizerPreset,
                                onChangeEqBand = settingsViewModel::setEqualizerBand,
                                onBassBoostChange = settingsViewModel::setBassBoost,
                                onVirtualizerChange = settingsViewModel::setVirtualizer,
                                onLrclibEnabledChange = settingsViewModel::setLrclibEnabled,
                                onWordSyncedLyricsChange = settingsViewModel::setWordSyncedLyrics,
                                onClearLyricsCache = settingsViewModel::clearLyricsCache,
                                onHapticsChange = settingsViewModel::setHapticsEnabled,
                                onForceMaxRefreshRateChange = settingsViewModel::setForceMaxRefreshRate,
                                onShowSpeedDialChange = settingsViewModel::setShowSpeedDial,
                                onDefaultLibraryTabChange = settingsViewModel::setDefaultLibraryTab,
                                ytAccountLabel = ytSession.accountName,
                                ytAccountHandle = ytSession.accountHandle,
                                ytAvatarUrl = ytSession.accountAvatarUrl,
                                ytSignedIn = ytSession.isSignedIn,
                                onOpenYtLogin = addonViewModel::openYtLogin,
                                onSignOutYt = addonViewModel::signOutYtMusic,
                                telegramUiState = tgState,
                                onTelegramEnabledChange = settingsViewModel::setTelegramEnabled,
                                onTelegramQualityChange = settingsViewModel::setTelegramQualityPrefs,
                                onSaveTelegramCredentials = settingsViewModel::saveAndConnectTelegram,
                                onSaveTelegramConfigOnly = settingsViewModel::saveTelegramConfigOnly,
                                onSubmitTelegramPhone = settingsViewModel::submitTelegramPhone,
                                onSubmitTelegramCode = settingsViewModel::submitTelegramCode,
                                onSubmitTelegramPassword = settingsViewModel::submitTelegramPassword,
                                onLoadTelegramChats = settingsViewModel::loadTelegramChats,
                                onOpenPublicTelegramChannel = settingsViewModel::openPublicTelegramChannel,
                                onScanTelegramChat = settingsViewModel::scanTelegramChat,
                                onPlayTelegramTrack = settingsViewModel::playTelegramTrack,
                                onClearTelegramCache = settingsViewModel::clearTelegramCache,
                                onLogOutTelegram = settingsViewModel::logOutTelegram,
                                addonsPageContent = { onAddonsBack ->
                                    val addons by addonViewModel.addons.collectAsState()
                                    val dlTasks by addonViewModel.downloadTasks.collectAsState()
                                    val dlLabel by addonViewModel.downloadDirLabel.collectAsState()
                                    val defaultAddonSearch by addonViewModel.defaultToAddonSearch.collectAsState()
                                    val toleranceSec by addonViewModel.trackLengthToleranceSec.collectAsState()
                                    val builtInYtMusic by addonViewModel.builtInYtMusicEnabled.collectAsState()
                                    val busy by addonViewModel.isBusy.collectAsState()
                                    val testing by addonViewModel.isTestingConnection.collectAsState()
                                    val testResult by addonViewModel.connectionTestResult.collectAsState()
                                    val msg by addonViewModel.statusMessage.collectAsState()
                                    AddonsSettingsScreen(
                                        addons = addons,
                                        downloadTasks = dlTasks,
                                        downloadDirLabel = dlLabel,
                                        defaultToAddonSearch = defaultAddonSearch,
                                        trackLengthToleranceSec = toleranceSec,
                                        builtInYtMusicEnabled = builtInYtMusic,
                                        isBusy = busy,
                                        isTestingConnection = testing,
                                        connectionTestResult = testResult,
                                        statusMessage = msg,
                                        onBack = onAddonsBack,
                                        onOpenOnlineSearch = {
                                            addonViewModel.setOnlineSearchMode(true)
                                            navController.navigate("search") {
                                                popUpTo("home") { saveState = true }
                                                launchSingleTop = true
                                                restoreState = true
                                            }
                                        },
                                        onTestConnection = addonViewModel::testConnection,
                                        onClearConnectionTest = addonViewModel::clearConnectionTestResult,
                                        onAddOrUpdateAddon = addonViewModel::addOrUpdateAddon,
                                        onRefreshAllHealth = addonViewModel::refreshAllHealth,
                                        onToggleAddonEnabled = addonViewModel::toggleAddonEnabled,
                                        onUpdateAddonQuality = addonViewModel::updateAddonQuality,
                                        onMoveAddon = addonViewModel::moveAddon,
                                        onRemoveAddon = addonViewModel::removeAddon,
                                        onToggleBuiltInYtMusic = addonViewModel::setBuiltInYtMusicEnabled,
                                        onToggleDefaultToAddonSearch = addonViewModel::setDefaultToAddonSearch,
                                        onChangeTrackLengthTolerance = addonViewModel::setTrackLengthToleranceSec,
                                        onPickDownloadFolder = addonViewModel::setCustomDownloadFolder,
                                        onResetDownloadFolder = addonViewModel::resetDownloadFolder,
                                        onCancelDownload = addonViewModel::cancelDownload,
                                        onRetryDownload = addonViewModel::retryDownload,
                                        onClearFinishedDownloads = addonViewModel::clearFinishedDownloads,
                                        onDismissStatus = addonViewModel::clearStatusMessage,
                                        ytSession = ytSession,
                                        onOpenYtLogin = addonViewModel::openYtLogin,
                                        onRefreshYtFeed = addonViewModel::refreshYtMusicAccountAndFeed,
                                        onSignOutYt = addonViewModel::signOutYtMusic
                                    )
                                }
                            )
                        }

                        composable("auto/liked") {
                            val liked by libraryViewModel.likedSongs.collectAsState()
                            SongCollectionScreen(
                                title = "Liked Music",
                                subtitle = "${liked.size} liked tracks",
                                artworkUri = null,
                                songs = liked,
                                currentSongId = playbackState.currentSong?.id,
                                onBack = { navController.popBackStack() },
                                onPlayAll = { list -> mainViewModel.playSong(list.first(), list) },
                                onShufflePlay = { list -> val sh = list.shuffled(); mainViewModel.playSong(sh.first(), sh) },
                                onPlaySong = { s, q -> mainViewModel.playSong(s, q) },
                                onToggleLike = mainViewModel::toggleLike,
                                onSongMore = mainViewModel::openSongOptionsMenu,
                                isArtistHeader = true,
                                animatedArtistCanvasEnabled = settings.animatedArtistCanvasEnabled,
                                animatedArtworkOnMobileData = settings.animatedArtworkOnMobileData
                            )
                        }

                        composable("auto/favorites") {
                            val favorites by libraryViewModel.favoriteSongs.collectAsState()
                            SongCollectionScreen(
                                title = "Favorites",
                                subtitle = "${favorites.size} pinned & top tracks",
                                artworkUri = null,
                                songs = favorites,
                                currentSongId = playbackState.currentSong?.id,
                                onBack = { navController.popBackStack() },
                                onPlayAll = { list -> mainViewModel.playSong(list.first(), list) },
                                onShufflePlay = { list -> val sh = list.shuffled(); mainViewModel.playSong(sh.first(), sh) },
                                onPlaySong = { s, q -> mainViewModel.playSong(s, q) },
                                onToggleLike = mainViewModel::toggleLike,
                                onSongMore = mainViewModel::openSongOptionsMenu,
                                isArtistHeader = true,
                                animatedArtistCanvasEnabled = settings.animatedArtistCanvasEnabled,
                                animatedArtworkOnMobileData = settings.animatedArtworkOnMobileData
                            )
                        }

                        composable(
                            route = "playlist/{id}/{name}",
                            arguments = listOf(
                                navArgument("id") { type = NavType.LongType },
                                navArgument("name") { type = NavType.StringType }
                            )
                        ) { entry ->
                            val id = entry.arguments?.getLong("id") ?: 0L
                            val name = entry.arguments?.getString("name") ?: "Playlist"
                            val playlistObj by remember(id) { libraryViewModel.observePlaylist(id) }
                                .collectAsState(initial = null)
                            val songs by remember(id) { libraryViewModel.songsForPlaylist(id) }
                                .collectAsState(initial = emptyList())
                            SongCollectionScreen(
                                title = playlistObj?.name ?: name,
                                subtitle = "${songs.size} tracks",
                                artworkUri = playlistObj?.coverUri ?: playlistObj?.fallbackArtworkUri,
                                songs = songs,
                                currentSongId = playbackState.currentSong?.id,
                                onBack = { navController.popBackStack() },
                                onPlayAll = { list -> mainViewModel.playSong(list.first(), list) },
                                onShufflePlay = { list -> val sh = list.shuffled(); mainViewModel.playSong(sh.first(), sh) },
                                onPlaySong = { s, q -> mainViewModel.playSong(s, q) },
                                onToggleLike = mainViewModel::toggleLike,
                                onSongMore = mainViewModel::openSongOptionsMenu,
                                onChangeCover = if (id >= 0L) { uri -> mainViewModel.updatePlaylistCover(id, uri.toString()) } else null
                            )
                        }

                        composable(
                            route = "album/{key}",
                            arguments = listOf(navArgument("key") { type = NavType.StringType })
                        ) { entry ->
                            val key = Uri.decode(entry.arguments?.getString("key").orEmpty())
                            val allAlbums by libraryViewModel.albums.collectAsState()
                            val albumObj = remember(allAlbums, key) { allAlbums.firstOrNull { it.key == key } }
                            val songs by remember(key) { libraryViewModel.songsForAlbum(key) }
                                .collectAsState(initial = emptyList())
                            val title = albumObj?.title ?: key.substringBefore("||").ifBlank { "Album" }
                            val artist = albumObj?.artist ?: songs.firstOrNull()?.albumArtist?.ifBlank { songs.first().artist } ?: key.substringAfter("||", "")
                            SongCollectionScreen(
                                title = title,
                                subtitle = "$artist • ${songs.size} ${if (songs.size == 1) "track" else "tracks"}",
                                artworkUri = albumObj?.artworkUri ?: songs.firstOrNull { it.artworkUri != null }?.artworkUri,
                                songs = songs,
                                currentSongId = playbackState.currentSong?.id,
                                onBack = { navController.popBackStack() },
                                onPlayAll = { list -> mainViewModel.playSong(list.first(), list) },
                                onShufflePlay = { list -> val sh = list.shuffled(); mainViewModel.playSong(sh.first(), sh) },
                                onPlaySong = { s, q -> mainViewModel.playSong(s, q) },
                                onToggleLike = mainViewModel::toggleLike,
                                onSongMore = mainViewModel::openSongOptionsMenu,
                                isArtistHeader = true,
                                animatedArtistCanvasEnabled = settings.animatedArtistCanvasEnabled,
                                animatedArtworkOnMobileData = settings.animatedArtworkOnMobileData
                            )
                        }

                        composable(
                            route = "artist/{name}",
                            arguments = listOf(navArgument("name") { type = NavType.StringType })
                        ) { entry ->
                            val name = Uri.decode(entry.arguments?.getString("name").orEmpty())
                            val songs by remember(name) { libraryViewModel.songsForArtist(name) }
                                .collectAsState(initial = emptyList())
                            SongCollectionScreen(
                                title = name.ifBlank { "Artist" },
                                subtitle = "${songs.size} tracks",
                                artworkUri = songs.firstOrNull { it.artworkUri != null }?.artworkUri,
                                songs = songs,
                                currentSongId = playbackState.currentSong?.id,
                                onBack = { navController.popBackStack() },
                                onPlayAll = { list -> mainViewModel.playSong(list.first(), list) },
                                onShufflePlay = { list -> val sh = list.shuffled(); mainViewModel.playSong(sh.first(), sh) },
                                onPlaySong = { s, q -> mainViewModel.playSong(s, q) },
                                onToggleLike = mainViewModel::toggleLike,
                                onSongMore = mainViewModel::openSongOptionsMenu,
                                isArtistHeader = true,
                                animatedArtistCanvasEnabled = settings.animatedArtistCanvasEnabled,
                                animatedArtworkOnMobileData = settings.animatedArtworkOnMobileData
                            )
                        }

                        composable(
                            route = "folder/{path}/{name}",
                            arguments = listOf(
                                navArgument("path") { type = NavType.StringType },
                                navArgument("name") { type = NavType.StringType }
                            )
                        ) { entry ->
                            val path = Uri.decode(entry.arguments?.getString("path").orEmpty())
                            val name = Uri.decode(entry.arguments?.getString("name").orEmpty())
                            val songs by remember(path) { libraryViewModel.songsForFolder(path) }
                                .collectAsState(initial = emptyList())
                            SongCollectionScreen(
                                title = name.ifBlank { "Folder" },
                                subtitle = "${songs.size} tracks • $path",
                                artworkUri = songs.firstOrNull { it.artworkUri != null }?.artworkUri,
                                songs = songs,
                                currentSongId = playbackState.currentSong?.id,
                                onBack = { navController.popBackStack() },
                                onPlayAll = { list -> mainViewModel.playSong(list.first(), list) },
                                onShufflePlay = { list -> val sh = list.shuffled(); mainViewModel.playSong(sh.first(), sh) },
                                onPlaySong = { s, q -> mainViewModel.playSong(s, q) },
                                onToggleLike = mainViewModel::toggleLike,
                                onSongMore = mainViewModel::openSongOptionsMenu,
                                isArtistHeader = true,
                                animatedArtistCanvasEnabled = settings.animatedArtistCanvasEnabled,
                                animatedArtworkOnMobileData = settings.animatedArtworkOnMobileData
                            )
                        }

                        composable(
                            route = "mix/{id}",
                            arguments = listOf(navArgument("id") { type = NavType.StringType })
                        ) { entry ->
                            val id = Uri.decode(entry.arguments?.getString("id").orEmpty())
                            val mixes by homeViewModel.mixes.collectAsState()
                            val mix = mixes.firstOrNull { it.id == id }
                            val mixSongs = remember(mix, allSongs) {
                                val idOrder = mix?.songIds.orEmpty()
                                val byId = allSongs.associateBy { it.id }
                                idOrder.mapNotNull { byId[it] }
                            }
                            SongCollectionScreen(
                                title = mix?.title ?: "Mix",
                                subtitle = mix?.subtitle ?: "${mixSongs.size} tracks",
                                artworkUri = mix?.artworkUri,
                                songs = mixSongs,
                                currentSongId = playbackState.currentSong?.id,
                                onBack = { navController.popBackStack() },
                                onPlayAll = { list -> mainViewModel.playSong(list.first(), list) },
                                onShufflePlay = { list -> val sh = list.shuffled(); mainViewModel.playSong(sh.first(), sh) },
                                onPlaySong = { s, q -> mainViewModel.playSong(s, q) },
                                onToggleLike = mainViewModel::toggleLike,
                                onSongMore = mainViewModel::openSongOptionsMenu,
                                isArtistHeader = true,
                                animatedArtistCanvasEnabled = settings.animatedArtistCanvasEnabled,
                                animatedArtworkOnMobileData = settings.animatedArtworkOnMobileData
                            )
                        }
                    }

                    // Render Playlist & Artist pages UNDER the MiniPlayer / Bottom NavBar so the MiniPlayer remains accessible everywhere!
                    onlinePlaylistPage?.let { plPage ->
                        OnlinePlaylistPageScreen(
                            page = plPage,
                            isLoading = isLoadingOnlinePage,
                            onBack = addonViewModel::dismissOnlinePlaylistPage,
                            onPlayTrack = addonViewModel::playYtTrackWithList,
                            onShufflePlay = { list ->
                                if (list.isNotEmpty()) {
                                    val sh = list.shuffled()
                                    addonViewModel.playYtTrackWithList(sh.first(), sh)
                                }
                            },
                            onPlayNext = addonViewModel::playNextYtItem,
                            onAddToQueue = addonViewModel::addToQueueYtItem,
                            onDownloadTrack = addonViewModel::downloadYtItem,
                            onDownloadAll = addonViewModel::downloadAllYtItems,
                            onShareUrl = addonViewModel::shareUrl,
                            onOpenArtist = { artistName ->
                                addonViewModel.dismissOnlinePlaylistPage()
                                addonViewModel.openYtArtistByName(artistName)
                            },
                            onLikeTrack = { track -> mainViewModel.showMessage("Saved ${track.title}") }
                        )
                    }

                    onlineArtistPage?.let { arPage ->
                        OnlineArtistPageScreen(
                            page = arPage,
                            isLoading = isLoadingOnlinePage,
                            userAvatarUrl = ytSession.accountAvatarUrl,
                            onBack = addonViewModel::dismissOnlineArtistPage,
                            onPlayTrack = addonViewModel::playYtTrackWithList,
                            onShufflePlay = { list ->
                                if (list.isNotEmpty()) {
                                    val sh = list.shuffled()
                                    addonViewModel.playYtTrackWithList(sh.first(), sh)
                                }
                            },
                            onPlayNext = addonViewModel::playNextYtItem,
                            onAddToQueue = addonViewModel::addToQueueYtItem,
                            onDownloadTrack = addonViewModel::downloadYtItem,
                            onOpenItem = { item ->
                                addonViewModel.dismissOnlineArtistPage()
                                addonViewModel.playYtMusicItem(item)
                            },
                            onShareUrl = addonViewModel::shareUrl,
                            onLikeTrack = { track -> mainViewModel.showMessage("Saved ${track.title}") },
                            animatedArtistCanvasEnabled = settings.animatedArtistCanvasEnabled,
                            animatedArtworkOnMobileData = settings.animatedArtworkOnMobileData
                        )
                    }
                    }
                }

                // Interactive Full Player morph: follows downward drag 1:1, rounds corners, fades, and morphs into MiniPlayer
                val expandProgress = playerExpandAnim.value.coerceIn(0f, 1f)
                if (playbackState.currentSong != null && (isPlayerExpandedTarget || expandProgress > 0.003f)) {
                    val density = LocalDensity.current
                    val rootW = rootSizePx.width.toFloat().coerceAtLeast(1f)
                    val rootH = rootSizePx.height.toFloat().coerceAtLeast(1f)
                    val dragTravelPx = (rootH * 0.56f).coerceAtLeast(300f)
                    val fallbackOrbPx = with(density) { 62.dp.toPx() }
                    val fallbackMarginPx = with(density) { 14.dp.toPx() }
                    val targetRect = if (miniPlayerBoundsInRoot.width > 8f && miniPlayerBoundsInRoot.height > 8f) {
                        miniPlayerBoundsInRoot
                    } else {
                        Rect(
                            left = (rootW - fallbackMarginPx - fallbackOrbPx).coerceAtLeast(0f),
                            top = (rootH - fallbackMarginPx - fallbackOrbPx).coerceAtLeast(0f),
                            right = (rootW - fallbackMarginPx).coerceAtLeast(fallbackOrbPx),
                            bottom = (rootH - fallbackMarginPx).coerceAtLeast(fallbackOrbPx)
                        )
                    }

                    val endScaleX = (targetRect.width / rootW).coerceIn(0.10f, 0.90f)
                    val endScaleY = (targetRect.height / rootH).coerceIn(0.06f, 0.90f)
                    val endScale = ((endScaleX + endScaleY) * 0.5f).coerceIn(0.10f, 0.42f)
                    val currentScale = endScale + (1f - endScale) * expandProgress
                    val tx = (targetRect.center.x - rootW * 0.5f) * (1f - expandProgress)
                    val ty = (targetRect.center.y - rootH * 0.5f) * (1f - expandProgress)
                    val screenCornerDp = 31f * (1f - expandProgress)
                    val unscaledCorner = (screenCornerDp / currentScale.coerceAtLeast(0.10f)).dp
                    val playerAlpha = ((expandProgress - 0.03f) / 0.25f).coerceIn(0f, 1f)
                    val backdropAlpha = (expandProgress * 0.44f).coerceIn(0f, 0.44f)
                    val latestDragTravelPx by rememberUpdatedState(dragTravelPx)

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = backdropAlpha))
                    )

                    val presetNames = remember(
                        playbackState.audioPipeline.audioSessionId,
                        settings.equalizerEnabled
                    ) { mainViewModel.getEqualizerPresetNames() }
                    val playerSettings = remember(settings, spotifyCanvasAuth, downloadingKeys, downloadedKeys, presetNames) {
                        PlayerSettings(
                            playerTheme = settings.playerTheme,
                            lyricsStyle = settings.lyricsStyle,
                            lyricsBackgroundMode = settings.lyricsBackgroundMode,
                            progressBarStyle = settings.progressBarStyle,
                            musicChangeTransition = settings.musicChangeTransition,
                            animatedArtworkEnabled = settings.animatedArtworkEnabled,
                            animatedArtworkOnMobileData = settings.animatedArtworkOnMobileData,
                            spotifyCanvasEnabled = !settings.spotifyCanvasDisabled && spotifyCanvasAuth.hasCookie,
                            spotifyCanvasPrioritize = settings.spotifyCanvasPrioritize,
                            spotifyCanvasAutoHideControls = settings.spotifyCanvasAutoHideControls,
                            blurUnfocusedLyrics = settings.blurUnfocusedLyrics,
                            lyricsOffsetMs = settings.lyricsOffsetMs,
                            reducedEffects = settings.reducedEffects,
                            liveBackground = settings.liveBackground,
                            wordSyncEnabled = settings.wordSyncedLyrics,
                            autoMixEnabled = settings.autoMixEnabled,
                            dspSettings = settings,
                            equalizerPresetNames = presetNames,
                            downloadingSongKeys = downloadingKeys,
                            downloadedSongKeys = downloadedKeys
                        )
                    }
                    val playerActions = remember(mainViewModel, addonViewModel, navController) {
                        PlayerActions(
                            onSelectPlayerTheme = mainViewModel::setPlayerTheme,
                            onToggleAutoMix = {
                                mainViewModel.setAutoMixEnabled(!mainViewModel.settings.value.autoMixEnabled)
                            },
                            onSelectLyricsStyle = mainViewModel::setLyricsStyle,
                            onSelectLyricsBackgroundMode = mainViewModel::setLyricsBackgroundMode,
                            onAdjustLyricsOffsetMs = mainViewModel::setLyricsOffsetMs,
                            onMinimize = { animatePlayerExpanded(false, 0f) },
                            onMinimizeDragDelta = { dy ->
                                playerExpandJob?.cancel()
                                isPlayerExpandedTarget = false
                                val nextFrac = (playerExpandAnim.value - dy / latestDragTravelPx).coerceIn(0f, 1f)
                                coroutineScope.launch(start = CoroutineStart.UNDISPATCHED) {
                                    playerExpandAnim.snapTo(nextFrac)
                                }
                            },
                            onMinimizeDragEnd = { velocityY ->
                                val shouldMinimize = playerExpandAnim.value < 0.72f || velocityY > 850f
                                val initVel = (-velocityY / latestDragTravelPx).coerceIn(-6f, 6f)
                                animatePlayerExpanded(!shouldMinimize, initVel)
                            },
                            onPlayPause = mainViewModel::togglePlayPause,
                            onNext = mainViewModel::skipNext,
                            onPrevious = mainViewModel::skipPrevious,
                            onSeekTo = mainViewModel::seekTo,
                            onToggleShuffle = mainViewModel::toggleShuffle,
                            onCycleRepeat = mainViewModel::cycleRepeatMode,
                            onSetRepeatMode = mainViewModel::setRepeatMode,
                            onToggleLike = mainViewModel::toggleLike,
                            onDownloadCurrentSong = addonViewModel::downloadCurrentSong,
                            onRevertToOriginalStream = mainViewModel::revertCurrentToOriginalStream,
                            onRevertToOriginalThumbnail = mainViewModel::revertToOriginalThumbnail,
                            onPlayNext = mainViewModel::playNext,
                            onAddToQueue = mainViewModel::addToQueue,
                            onAddToPlaylist = mainViewModel::openAddToPlaylistSheet,
                            onShowSongInfo = mainViewModel::openSongInfo,
                            onGoToArtist = { artist ->
                                val isOnline = mainViewModel.playbackState.value.currentSong?.id?.let { it < 0L } == true
                                if (isOnline) {
                                    addonViewModel.openYtArtistByName(artist)
                                } else {
                                    navController.navigate("artist/${Uri.encode(artist)}")
                                }
                            },
                            onGoToAlbum = { key -> navController.navigate("album/${Uri.encode(key)}") },
                            onMoveQueueItem = mainViewModel::moveQueueItem,
                            onRemoveQueueItem = mainViewModel::removeQueueItem,
                            onClearQueue = mainViewModel::clearQueueExceptCurrent,
                            onTapQueueIndex = mainViewModel::playAtIndex,
                            onStartSleepTimerMinutes = mainViewModel::startSleepTimerMinutes,
                            onSetSleepTimerEndOfTrack = mainViewModel::setSleepTimerEndOfTrack,
                            onCancelSleepTimer = mainViewModel::cancelSleepTimer,
                            onImportLrc = mainViewModel::importLrcForCurrentSong,
                            onRefreshLyricsFromLrcLib = mainViewModel::refreshLyricsFromLrcLib,
                            onSelectLyricsSource = mainViewModel::selectLyricsSource,
                            onSelectAudioOutputDevice = mainViewModel::selectAudioOutputDevice,
                            onSongDeletedFromSystem = mainViewModel::removeSongAfterSystemDelete,
                            onDeleteSongLegacy = mainViewModel::deleteSongLegacy,
                            onShowMessage = mainViewModel::showMessage
                        )
                    }
                    FullPlayerScreen(
                        playbackState = playbackState,
                        lyrics = lyrics,
                        settings = playerSettings,
                        actions = playerActions,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = currentScale
                                scaleY = currentScale
                                translationX = tx
                                translationY = ty
                                alpha = playerAlpha
                                if (unscaledCorner > 0.5.dp) {
                                    shape = RoundedCornerShape(unscaledCorner)
                                    clip = true
                                }
                            }
                    )
                }

                // Dynamic-Island-inspired floating glass popup toast at the top
                NivakFloatingPopupPill(
                    message = playbackState.statusMessage,
                    accentColor = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(top = 6.dp)
                )

                songForOptionsMenu?.let { song ->
                    val optionsActions = remember(song) {
                        listOf(
                            ContextMenuAction(
                                label = "Play next",
                                icon = Icons.AutoMirrored.Rounded.PlaylistPlay,
                                onClick = { mainViewModel.playNext(song) }
                            ),
                            ContextMenuAction(
                                label = "Add to queue",
                                icon = Icons.AutoMirrored.Rounded.QueueMusic,
                                onClick = { mainViewModel.addToQueue(song) }
                            ),
                            ContextMenuAction(
                                label = "Add to playlist",
                                icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                                dividerBefore = true,
                                onClick = { mainViewModel.openAddToPlaylistSheet(song) }
                            ),
                            ContextMenuAction(
                                label = if (song.isLiked) "Remove from Liked" else "Like song",
                                icon = if (song.isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                onClick = { mainViewModel.toggleLike(song.id) }
                            ),
                            ContextMenuAction(
                                label = if (song.isPinned) "Unpin from Speed Dial" else "Pin to Speed Dial",
                                icon = Icons.Rounded.PushPin,
                                onClick = { mainViewModel.togglePin(song.id) }
                            ),
                            ContextMenuAction(
                                label = "Song info",
                                icon = Icons.Rounded.Info,
                                dividerBefore = true,
                                onClick = { mainViewModel.openSongInfo(song) }
                            )
                        )
                    }
                    NivakContextMenu(
                        expanded = true,
                        onDismiss = mainViewModel::dismissSongOptionsMenu,
                        actions = optionsActions,
                        title = song.title
                    )
                }

                songForPlaylist?.let { song ->
                    AddToPlaylistBottomSheet(
                        song = song,
                        playlists = playlists,
                        onDismiss = mainViewModel::dismissAddToPlaylistSheet,
                        onAddToPlaylist = { playlistId -> mainViewModel.addSongToPlaylist(playlistId, song.id) },
                        onCreateNewPlaylist = { name, coverUri -> mainViewModel.createPlaylistAndAddSong(name, coverUri, song.id) }
                    )
                }

                ytMenuSong?.let { item ->
                    androidx.activity.compose.BackHandler { addonViewModel.dismissYtSongMenu() }
                    NivakContextMenu(
                        expanded = true,
                        onDismiss = addonViewModel::dismissYtSongMenu,
                        title = item.title,
                        actions = listOf(
                            ContextMenuAction("Play next", Icons.AutoMirrored.Rounded.PlaylistPlay) {
                                addonViewModel.playNextYtItem(item)
                            },
                            ContextMenuAction("Add to queue", Icons.AutoMirrored.Rounded.QueueMusic) {
                                addonViewModel.addToQueueYtItem(item)
                            },
                            ContextMenuAction("Add to playlist", Icons.AutoMirrored.Rounded.PlaylistAdd, dividerBefore = true) {
                                mainViewModel.showMessage("Added ${item.title}")
                            },
                            ContextMenuAction("Like", Icons.Rounded.FavoriteBorder) {
                                mainViewModel.showMessage("Liked ${item.title}")
                            },
                            ContextMenuAction("Download", Icons.Rounded.Download, dividerBefore = true) {
                                addonViewModel.downloadYtItem(item)
                            },
                            ContextMenuAction("Share", Icons.Rounded.Share) {
                                addonViewModel.shareUrl(item.title, "https://music.youtube.com/watch?v=${item.id}")
                            }
                        )
                    )
                }

                if (showYtLogin) {
                    YtMusicLoginScreen(
                        onCaptured = addonViewModel::onYtSessionCaptured,
                        onClose = addonViewModel::closeYtLogin
                    )
                }
        }

        songForInfo?.let { song ->
            SongInfoDialog(song = song, onDismiss = mainViewModel::dismissSongInfo)
        }

        val appContext = LocalContext.current
        val clipboard = LocalClipboardManager.current
        var pendingCrashLog by remember { mutableStateOf(CrashLogStore.read(appContext)) }
        pendingCrashLog?.let { logText ->
            AlertDialog(
                onDismissRequest = {
                    CrashLogStore.clear(appContext)
                    pendingCrashLog = null
                },
                title = { Text("Previous Crash Log") },
                text = {
                    Text(
                        text = logText,
                        fontSize = 11.sp,
                        modifier = Modifier.verticalScroll(rememberScrollState())
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        clipboard.setText(AnnotatedString(logText))
                        CrashLogStore.clear(appContext)
                        pendingCrashLog = null
                    }) { Text("Copy & Close") }
                },
                dismissButton = {
                    TextButton(onClick = {
                        CrashLogStore.clear(appContext)
                        pendingCrashLog = null
                    }) { Text("Dismiss") }
                }
            )
        }
    }
}
