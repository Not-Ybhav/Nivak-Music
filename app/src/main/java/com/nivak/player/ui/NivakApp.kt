package com.nivak.player.ui

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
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
import com.nivak.player.ui.addons.AddonFormatPickerSheet
import com.nivak.player.ui.addons.AddonOnlineAlbumSheet
import com.nivak.player.ui.addons.AddonViewModel
import com.nivak.player.ui.addons.AddonsSettingsScreen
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
    mainViewModel: MainViewModel = hiltViewModel()
) {
    val loadedSettings by mainViewModel.loadedSettings.collectAsState()
    val settings by mainViewModel.settings.collectAsState()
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

        var isPlayerExpanded by remember { mutableStateOf(false) }
        var isMiniPlayerExpanded by remember { mutableStateOf(false) }

        val homeViewModel: HomeViewModel = hiltViewModel()
        val searchViewModel: SearchViewModel = hiltViewModel()
        val libraryViewModel: LibraryViewModel = hiltViewModel()
        val settingsViewModel: SettingsViewModel = hiltViewModel()
        val addonViewModel: AddonViewModel = hiltViewModel()
        val formatPickerTarget by addonViewModel.formatPickerTarget.collectAsState()
        val albumModalState by addonViewModel.albumModalState.collectAsState()

        val allSongs by mainViewModel.allSongs.collectAsState()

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

        Box(modifier = Modifier.fillMaxSize()) {
                Scaffold(
                    containerColor = MaterialTheme.colorScheme.background,
                    bottomBar = {
                        Column(modifier = Modifier.navigationBarsPadding()) {
                            FluidBottomNavBar(
                                tabs = BottomTabs,
                                selectedIndex = selectedTabIndex,
                                playbackState = playbackState,
                                onExpandPlayer = { isPlayerExpanded = true },
                                onPlayPause = mainViewModel::togglePlayPause,
                                onNext = mainViewModel::skipNext,
                                onPrevious = mainViewModel::skipPrevious,
                                onToggleLike = {
                                    playbackState.currentSong?.id?.let(mainViewModel::toggleLike)
                                },
                                isMusicExpanded = isMiniPlayerExpanded,
                                onMusicExpandedChange = { isMiniPlayerExpanded = it },
                                onSelectTab = { tab ->
                                    // Always close expanded player & collapse expanded MiniPlayer on tab tap
                                    isPlayerExpanded = false
                                    isMiniPlayerExpanded = false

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
                            .statusBarsPadding()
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
                                onOpenArtist = { artist -> navController.navigate("artist/${Uri.encode(artist)}") },
                                onOpenMix = { mix -> navController.navigate("mix/${Uri.encode(mix.id)}") },
                                onOpenSettings = { navController.navigate("settings") },
                                onRescan = { mainViewModel.triggerLibraryScan(forceFull = false) }
                            )
                        }

                        composable("search") {
                            val query by searchViewModel.query.collectAsState()
                            val results by searchViewModel.results.collectAsState()
                            val isSearching by searchViewModel.isSearching.collectAsState()
                            val recent by searchViewModel.recentSearches.collectAsState()
                            val recommended by searchViewModel.recommendedQueries.collectAsState()
                            val onlineMode by addonViewModel.onlineSearchMode.collectAsState()
                            val onlineResults by addonViewModel.onlineResults.collectAsState()
                            val isSearchingOnline by addonViewModel.isSearchingOnline.collectAsState()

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
                                onlineMode = onlineMode,
                                onOnlineModeChange = addonViewModel::setOnlineSearchMode,
                                onlineResults = onlineResults,
                                isSearchingOnline = isSearchingOnline,
                                onSearchOnline = addonViewModel::searchOnline,
                                onSelectOnlineTrack = addonViewModel::openTrackFormatPicker,
                                onOpenOnlineAlbum = addonViewModel::openOnlineAlbum,
                                onDownloadOnlineAlbum = addonViewModel::downloadAlbumDirectly,
                                onOpenAddonsSettings = { navController.navigate("settings") }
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
                                onOpenFolder = { fld -> navController.navigate("folder/${Uri.encode(fld.path)}/${Uri.encode(fld.name)}") }
                            )
                        }

                        composable("settings") {
                            val st by settingsViewModel.settings.collectAsState()
                            val flds by settingsViewModel.folders.collectAsState()
                            val prog by settingsViewModel.scanProgress.collectAsState()
                            val eq by settingsViewModel.eqInfo.collectAsState()
                            val tgState by settingsViewModel.telegramUiState.collectAsState()

                            SettingsScreen(
                                settings = st,
                                folders = flds,
                                scanProgress = prog,
                                eqInfo = eq,
                                onBack = { navController.popBackStack() },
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
                                onDefaultLibraryTabChange = settingsViewModel::setDefaultLibraryTab,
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
                                    val registries by addonViewModel.registries.collectAsState()
                                    val installed by addonViewModel.installedAddons.collectAsState()
                                    val dlTasks by addonViewModel.downloadTasks.collectAsState()
                                    val dlLabel by addonViewModel.downloadDirLabel.collectAsState()
                                    val busy by addonViewModel.isBusy.collectAsState()
                                    val instId by addonViewModel.installingId.collectAsState()
                                    val msg by addonViewModel.statusMessage.collectAsState()
                                    AddonsSettingsScreen(
                                        registries = registries,
                                        installedAddons = installed,
                                        downloadTasks = dlTasks,
                                        downloadDirLabel = dlLabel,
                                        isBusy = busy,
                                        installingId = instId,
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
                                        onAddSourceUrl = addonViewModel::addSourceUrl,
                                        onAddSpotiFlacPreset = addonViewModel::addSpotiFlacPreset,
                                        onRefreshRegistry = addonViewModel::refreshRegistry,
                                        onRemoveRegistry = addonViewModel::removeRegistry,
                                        onInstallEntry = addonViewModel::installRegistryEntry,
                                        onToggleAddonEnabled = addonViewModel::toggleAddonEnabled,
                                        onSaveAddonConfig = addonViewModel::saveAddonConfig,
                                        onRunAddonAction = addonViewModel::runAddonAction,
                                        onUninstallAddon = addonViewModel::uninstallAddon,
                                        onPickDownloadFolder = addonViewModel::setCustomDownloadFolder,
                                        onResetDownloadFolder = addonViewModel::resetDownloadFolder,
                                        onCancelDownload = addonViewModel::cancelDownload,
                                        onRetryDownload = addonViewModel::retryDownload,
                                        onClearFinishedDownloads = addonViewModel::clearFinishedDownloads,
                                        onDismissStatus = addonViewModel::clearStatusMessage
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
                                onSongMore = mainViewModel::openSongOptionsMenu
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
                                onSongMore = mainViewModel::openSongOptionsMenu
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
                                onSongMore = mainViewModel::openSongOptionsMenu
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
                                onSongMore = mainViewModel::openSongOptionsMenu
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
                                onSongMore = mainViewModel::openSongOptionsMenu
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
                                onSongMore = mainViewModel::openSongOptionsMenu
                            )
                        }
                    }
                }

                // Expandable Full Player overlay with smooth jelly-spring slide & fade (crash-free)
                AnimatedVisibility(
                    visible = isPlayerExpanded && playbackState.currentSong != null,
                    enter = slideInVertically(NivakMotion.JellySpringOffset) { it / 2 } + fadeIn(tween(240)),
                    exit = slideOutVertically(tween(240)) { it / 2 } + fadeOut(tween(180)),
                    modifier = Modifier.align(Alignment.BottomCenter)
                ) {
                    val playerSettings = remember(settings) {
                        PlayerSettings(
                            playerTheme = settings.playerTheme,
                            lyricsStyle = settings.lyricsStyle,
                            lyricsBackgroundMode = settings.lyricsBackgroundMode,
                            progressBarStyle = settings.progressBarStyle,
                            musicChangeTransition = settings.musicChangeTransition,
                            animatedArtworkEnabled = settings.animatedArtworkEnabled,
                            blurUnfocusedLyrics = settings.blurUnfocusedLyrics,
                            lyricsOffsetMs = settings.lyricsOffsetMs,
                            reducedEffects = settings.reducedEffects,
                            liveBackground = settings.liveBackground,
                            wordSyncEnabled = settings.wordSyncedLyrics,
                            autoMixEnabled = settings.autoMixEnabled
                        )
                    }
                    val playerActions = remember(mainViewModel, navController) {
                        PlayerActions(
                            onSelectPlayerTheme = mainViewModel::setPlayerTheme,
                            onToggleAutoMix = {
                                mainViewModel.setAutoMixEnabled(!mainViewModel.settings.value.autoMixEnabled)
                            },
                            onSelectLyricsStyle = mainViewModel::setLyricsStyle,
                            onSelectLyricsBackgroundMode = mainViewModel::setLyricsBackgroundMode,
                            onAdjustLyricsOffsetMs = mainViewModel::setLyricsOffsetMs,
                            onMinimize = { isPlayerExpanded = false },
                            onPlayPause = mainViewModel::togglePlayPause,
                            onNext = mainViewModel::skipNext,
                            onPrevious = mainViewModel::skipPrevious,
                            onSeekTo = mainViewModel::seekTo,
                            onToggleShuffle = mainViewModel::toggleShuffle,
                            onCycleRepeat = mainViewModel::cycleRepeatMode,
                            onSetRepeatMode = mainViewModel::setRepeatMode,
                            onToggleLike = mainViewModel::toggleLike,
                            onPlayNext = mainViewModel::playNext,
                            onAddToQueue = mainViewModel::addToQueue,
                            onAddToPlaylist = mainViewModel::openAddToPlaylistSheet,
                            onShowSongInfo = mainViewModel::openSongInfo,
                            onGoToArtist = { artist -> navController.navigate("artist/${Uri.encode(artist)}") },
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
                            onSongDeletedFromSystem = mainViewModel::removeSongAfterSystemDelete,
                            onDeleteSongLegacy = mainViewModel::deleteSongLegacy,
                            onShowMessage = mainViewModel::showMessage
                        )
                    }
                    FullPlayerScreen(
                        playbackState = playbackState,
                        lyrics = lyrics,
                        settings = playerSettings,
                        actions = playerActions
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

                albumModalState?.let { state ->
                    AddonOnlineAlbumSheet(
                        state = state,
                        onDownloadWholeAlbum = {
                            state.details?.let { details ->
                                addonViewModel.openAlbumFormatPicker(state.addon, details)
                            }
                        },
                        onSelectTrack = addonViewModel::openTrackFormatPicker,
                        onDismiss = addonViewModel::dismissAlbumModal
                    )
                }

                formatPickerTarget?.let { target ->
                    AddonFormatPickerSheet(
                        target = target,
                        onSelectFormat = addonViewModel::confirmFormatAndDownload,
                        onDismiss = addonViewModel::dismissFormatPicker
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
