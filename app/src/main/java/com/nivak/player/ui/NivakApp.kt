package com.nivak.player.ui

import android.net.Uri
import com.nivak.player.data.stats.TopStatAlbum
import com.nivak.player.data.stats.TopStatArtist
import com.nivak.player.domain.model.ArtistGrouping
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlin.math.roundToInt
import androidx.hilt.navigation.compose.hiltViewModel
import com.nivak.player.CrashLogStore
import com.nivak.player.domain.model.Song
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
import com.nivak.player.ui.ytmusic.OnlineShelfDetailScreen
import com.nivak.player.ui.ytmusic.YtMusicLoginScreen
import com.nivak.player.ui.components.AddToPlaylistBottomSheet
import com.nivak.player.ui.components.AlbumArt
import com.nivak.player.ui.components.ContextMenuAction
import com.nivak.player.ui.components.FluidBottomNavBar
import com.nivak.player.ui.components.LocalNivakHazeState
import com.nivak.player.ui.components.LocalNivakOverlayPortal
import com.nivak.player.ui.components.NavTabItem
import com.nivak.player.ui.components.NivakContextMenu
import com.nivak.player.ui.components.NivakOverlayPortalHost
import com.nivak.player.ui.components.NivakOverlayPortalState
import com.nivak.player.ui.components.nivakBackdropSource
import dev.chrisbanes.haze.HazeState
import com.nivak.player.ui.components.NivakModernIcons
import com.nivak.player.ui.components.SongInfoDialog
import com.nivak.player.ui.home.HomeScreen
import com.nivak.player.ui.home.HomeViewModel
import com.nivak.player.ui.library.LibraryScreen
import com.nivak.player.ui.library.LibraryViewModel
import com.nivak.player.ui.library.SongCollectionScreen
import com.nivak.player.ui.onboarding.OnboardingScreen
import com.nivak.player.ui.player.FullPlayerScreen
import com.nivak.player.ui.player.LocalPlaybackPositionFlow
import com.nivak.player.ui.player.LocalPlayerExpandProgress
import com.nivak.player.ui.player.LocalPlayerExpandProgressProvider
import com.nivak.player.ui.player.LocalPlayerMorphAnchors
import com.nivak.player.ui.player.PlayerActions
import com.nivak.player.ui.player.PlayerMorphAnchors
import com.nivak.player.ui.player.PlayerSettings
import com.nivak.player.ui.search.SearchScreen
import com.nivak.player.ui.search.SearchViewModel
import com.nivak.player.ui.settings.SettingsScreen
import com.nivak.player.ui.settings.SettingsViewModel
import com.nivak.player.ui.theme.AnimatedPlayPauseGlyph
import com.nivak.player.ui.theme.CoverFlightRegistry
import com.nivak.player.ui.theme.LocalAppAnimatedScope
import com.nivak.player.ui.theme.LocalPrefersReducedMotion
import com.nivak.player.ui.theme.LocalStableStatusBarTopDp
import com.nivak.player.ui.theme.NivakFloatingPopupPill
import com.nivak.player.domain.model.AppThemeMode
import com.nivak.player.ui.theme.NivakMotion
import com.nivak.player.ui.theme.NivakTheme
import com.nivak.player.ui.theme.rememberArtworkPalette4
import com.nivak.player.ui.theme.rememberStableStatusBarTopDp
import com.nivak.player.ui.theme.stableStatusBarsPadding
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val BottomTabs = listOf(
    NavTabItem("home", "Home", Icons.Rounded.Home),
    NavTabItem("search", "Search", Icons.Rounded.Search),
    NavTabItem("library", "Library", Icons.Rounded.LibraryMusic)
)

private class MorphExpandShape(
    private val progressProvider: () -> Float,
    private val maxCorner: Dp = 36.dp
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val p = progressProvider().coerceIn(0f, 1f)
        val rPx = with(density) { maxCorner.toPx() } * (1f - p)
        return if (rPx <= 0.5f) {
            Outline.Rectangle(size.toRect())
        } else {
            Outline.Rounded(RoundRect(0f, 0f, size.width, size.height, CornerRadius(rPx, rPx)))
        }
    }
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
    val listenTogetherState by mainViewModel.listenTogetherState.collectAsState()
    val socialState by mainViewModel.socialState.collectAsState()
    val statsTimeRange by mainViewModel.statsTimeRange.collectAsState()
    val listeningStatsSummary by mainViewModel.listeningStatsSummary.collectAsState()
    val allTimeStatsSummary by mainViewModel.allTimeStatsSummary.collectAsState()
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

    val hasCustomBg = settings.customBackgroundImageUri.isNotBlank()
    val currentArtworkUri = playbackState.currentSong?.artworkUri
    val isDarkTheme = settings.themeMode != AppThemeMode.LIGHT
    val dynamicSongPalette = rememberArtworkPalette4(
        artworkUri = if (settings.dynamicSongTheme) currentArtworkUri else null,
        fallbackColors = emptyList(),
        isDark = isDarkTheme
    )
    val customBgPalette = rememberArtworkPalette4(
        artworkUri = if (hasCustomBg && settings.colorFromCustomBg && !settings.dynamicSongTheme) {
            settings.customBackgroundImageUri
        } else null,
        fallbackColors = emptyList(),
        isDark = isDarkTheme
    )

    val useCustomColor = hasCustomBg && settings.colorFromCustomBg && !settings.dynamicSongTheme
    val activePalette = when {
        settings.dynamicSongTheme && !currentArtworkUri.isNullOrBlank() -> dynamicSongPalette
        useCustomColor -> customBgPalette
        else -> emptyList()
    }

    NivakTheme(
        themeMode = settings.themeMode,
        pureBlack = settings.pureBlackDark,
        colorProfile = settings.colorProfile,
        dynamicColor = settings.dynamicSongTheme || useCustomColor,
        songPalette = activePalette,
        hapticsEnabled = settings.hapticsEnabled,
        reducedEffects = settings.reducedEffects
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
                onFinished = { name, _ ->
                    // Never auto-scan the whole device on install; users add folders in Settings > Local music
                    mainViewModel.completeOnboarding(name, onTriggerScan = false)
                }
            )
            return@NivakTheme
        }

        val prefersReducedMotion = LocalPrefersReducedMotion.current
        val navController = rememberNavController()
        val navBackStackEntry by navController.currentBackStackEntryAsState()
        val currentRoute = navBackStackEntry?.destination?.route
        val coroutineScope = rememberCoroutineScope()

        var activeTabIndex by rememberSaveable { mutableIntStateOf(0) }
        var previousTabIndex by remember { mutableIntStateOf(0) }
        var visitedTabs by remember { mutableStateOf(setOf(0)) }

        LaunchedEffect(currentRoute, activeTabIndex) {
            com.nivak.player.util.AppLogger.log("Nav", "route=${currentRoute ?: "tabs"} tab=$activeTabIndex")
        }

        val homeListState = rememberLazyListState()
        val searchListState = rememberLazyListState()
        val libraryListState = rememberLazyListState()

        var isPlayerExpandedTarget by remember { mutableStateOf(false) }
        val playerExpandAnim = remember { Animatable(0f) }
        var playerExpandJob by remember { mutableStateOf<Job?>(null) }
        val expandProgressProvider = remember(playerExpandAnim) {
            { playerExpandAnim.value.coerceIn(0f, 1f) }
        }
        val isPlayerOverlayVisible by remember {
            derivedStateOf { isPlayerExpandedTarget || playerExpandAnim.value > 0.002f }
        }
        val playerExpandShape = remember(expandProgressProvider) {
            MorphExpandShape(progressProvider = expandProgressProvider)
        }
        var hasWarmPlayer by remember { mutableStateOf(false) }
        LaunchedEffect(isPlayerOverlayVisible, playbackState.currentSong?.id) {
            if (playbackState.currentSong == null) {
                hasWarmPlayer = false
            } else if (isPlayerOverlayVisible) {
                hasWarmPlayer = true
            }
        }
        val animatePlayerExpanded: (Boolean, Float) -> Unit = { expanded, initialVelocity ->
            isPlayerExpandedTarget = expanded
            playerExpandJob?.cancel()
            playerExpandJob = coroutineScope.launch {
                if (prefersReducedMotion) {
                    playerExpandAnim.snapTo(if (expanded) 1f else 0f)
                } else {
                    playerExpandAnim.animateTo(
                        targetValue = if (expanded) 1f else 0f,
                        animationSpec = NivakMotion.PlayerSpring,
                        initialVelocity = initialVelocity
                    )
                }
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
        val addonViewModel: AddonViewModel = hiltViewModel()
        val isLoadingHomeFeed by addonViewModel.isLoadingHomeFeed.collectAsState()
        val addonDownloadTasks by addonViewModel.downloadTasks.collectAsState()
        val ytSession by addonViewModel.ytSession.collectAsState()
        val ytHomeShelves by addonViewModel.ytHomeShelves.collectAsState()
        val ytMoods by addonViewModel.ytMoods.collectAsState()
        val ytPlaylists by addonViewModel.ytPlaylists.collectAsState()
        val showYtLogin by addonViewModel.showYtLogin.collectAsState()
        val topOnlinePage by addonViewModel.topOnlinePage.collectAsState()
        val onlinePlaylistPage by addonViewModel.onlinePlaylistPage.collectAsState()
        val onlineArtistPage by addonViewModel.onlineArtistPage.collectAsState()
        val isLoadingOnlinePage by addonViewModel.isLoadingOnlinePage.collectAsState()
        val ytMenuSong by addonViewModel.ytMenuSong.collectAsState()
        val editableYtPlaylists by addonViewModel.editableYtPlaylists.collectAsState()
        val syncedLocalPlaylistIds by mainViewModel.syncedLocalPlaylistIds.collectAsState()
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
        val openArtistUniversal: (String, Boolean) -> Unit = { artistName, preferOnline ->
            val primaryArtist = artistName.split(",", "&", "feat.", "ft.").firstOrNull()?.trim().orEmpty().ifBlank { artistName.trim() }
            if (primaryArtist.isNotBlank()) {
                animatePlayerExpanded(false, 0f)
                val targetNorm = ArtistGrouping.normalizeKey(primaryArtist)
                val localExists = !preferOnline && allSongs.any { s ->
                    s.id > 0L && (
                        ArtistGrouping.normalizeKey(s.artist) == targetNorm ||
                            s.artist.split(",", "&").any { part ->
                                ArtistGrouping.normalizeKey(part) == targetNorm
                            }
                        )
                }
                if (localExists) {
                    navController.navigate("artist/${Uri.encode(primaryArtist)}") { launchSingleTop = true }
                } else {
                    addonViewModel.openYtArtistByName(primaryArtist)
                }
            }
        }
        val openAlbumUniversal: (String, String, Song?) -> Unit = { albumTitle, artistName, hintSong ->
            val cleanAlbum = albumTitle.trim()
            if (cleanAlbum.isNotBlank()) {
                animatePlayerExpanded(false, 0f)
                val matchedLocal = hintSong?.takeIf { it.id > 0L && it.album.isNotBlank() }
                    ?: allSongs.firstOrNull { s ->
                        s.id > 0L && s.album.equals(cleanAlbum, ignoreCase = true) &&
                            (artistName.isBlank() || s.artist.contains(artistName, ignoreCase = true) || s.albumArtist.contains(artistName, ignoreCase = true))
                    }
                    ?: allSongs.firstOrNull { s -> s.id > 0L && s.album.equals(cleanAlbum, ignoreCase = true) }
                if (matchedLocal != null) {
                    val key = ArtistGrouping.groupSongsByAlbum(allSongs.filter { it.id > 0L })
                        .firstOrNull { alb ->
                            alb.title.equals(matchedLocal.album.trim(), ignoreCase = true) &&
                                (artistName.isBlank() || alb.artist.contains(artistName, ignoreCase = true))
                        }?.key ?: ArtistGrouping.albumKey(matchedLocal)
                    navController.navigate("album/${Uri.encode(key)}") { launchSingleTop = true }
                } else {
                    addonViewModel.openYtAlbumByName(cleanAlbum, artistName)
                }
            }
        }

        val isCollectionRoute = currentRoute?.startsWith("playlist/") == true ||
            currentRoute?.startsWith("album/") == true ||
            currentRoute?.startsWith("artist/") == true ||
            currentRoute?.startsWith("mix/") == true ||
            currentRoute?.startsWith("auto/") == true ||
            currentRoute?.startsWith("folder/") == true
        val isHomeTab = (currentRoute == "tabs_root" || currentRoute == null) && activeTabIndex == 0
        val shouldHideStatusBar = settings.hideStatusBar && (
            isHomeTab ||
                isPlayerOverlayVisible ||
                topOnlinePage != null ||
                isCollectionRoute
            )
        LaunchedEffect(shouldHideStatusBar, hostContext) {
            var ctx = hostContext
            while (ctx is android.content.ContextWrapper && ctx !is android.app.Activity) {
                ctx = ctx.baseContext
            }
            val activity = ctx as? android.app.Activity ?: return@LaunchedEffect
            val window = activity.window ?: return@LaunchedEffect
            val insetsController = WindowCompat.getInsetsController(window, window.decorView)
            insetsController.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (shouldHideStatusBar) {
                insetsController.hide(WindowInsetsCompat.Type.statusBars())
            } else {
                insetsController.show(WindowInsetsCompat.Type.statusBars())
            }
        }

        var initialSettingsDest by remember {
            mutableStateOf(com.nivak.player.ui.settings.SettingsDestination.MAIN)
        }
        var settingsDestNonce by remember { mutableStateOf(0) }
        val openSettingsDestination: (com.nivak.player.ui.settings.SettingsDestination) -> Unit = { dest ->
            initialSettingsDest = dest
            settingsDestNonce++
            navController.navigate("settings") {
                launchSingleTop = true
            }
        }
        LaunchedEffect(openAnnouncementsNonce) {
            if (openAnnouncementsNonce > 0 && currentRoute != "settings") {
                navController.navigate("settings") {
                    launchSingleTop = true
                }
            }
        }

        val switchToTab: (Int) -> Unit = { targetIdx ->
            if (targetIdx != activeTabIndex) {
                previousTabIndex = activeTabIndex
                activeTabIndex = targetIdx
            }
            visitedTabs = visitedTabs + targetIdx
            if (currentRoute != "tabs_root") {
                navController.popBackStack("tabs_root", inclusive = false)
            }
        }

        // Handle hardware Back from Search / Library tabs smoothly back to Home before exiting
        BackHandler(enabled = currentRoute == "tabs_root" && activeTabIndex != 0 && !isPlayerOverlayVisible && topOnlinePage == null) {
            switchToTab(0)
        }

        // Auto-collapse expanded navigation-bar MiniPlayer as soon as the user starts scrolling
        val activeListState = when (activeTabIndex) {
            1 -> searchListState
            2 -> libraryListState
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

        val stableStatusTop = rememberStableStatusBarTopDp()
        val startupRandomBg = remember {
            com.nivak.player.domain.model.HomeBackgroundStyle.entries
                .filter { it != com.nivak.player.domain.model.HomeBackgroundStyle.OFF }
                .randomOrNull() ?: com.nivak.player.domain.model.HomeBackgroundStyle.PARTICLES
        }
        val effectiveHomeBgStyle = if (hasCustomBg) {
            com.nivak.player.domain.model.HomeBackgroundStyle.OFF
        } else if (settings.randomBackgroundOnStartup) {
            startupRandomBg
        } else {
            settings.homeBackgroundStyle
        }
        val hasGlobalAmbientBg = hasCustomBg ||
            effectiveHomeBgStyle != com.nivak.player.domain.model.HomeBackgroundStyle.OFF

        val rootHazeState = remember { HazeState() }
        val overlayPortal = remember { NivakOverlayPortalState() }

        CompositionLocalProvider(
            LocalPlaybackPositionFlow provides mainViewModel.playbackPositionState,
            LocalStableStatusBarTopDp provides stableStatusTop,
            com.nivak.player.ui.theme.LocalHasGlobalAmbientBg provides hasGlobalAmbientBg,
            LocalNivakHazeState provides rootHazeState,
            LocalNivakOverlayPortal provides overlayPortal
        ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .onSizeChanged { rootSizePx = it }
        ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .nivakBackdropSource(rootHazeState)
                ) {
                if (hasCustomBg) {
                    com.nivak.player.ui.home.CustomFixedBackgroundImage(
                        imageUri = settings.customBackgroundImageUri,
                        blurLevel = settings.customBackgroundBlurLevel,
                        isDark = isDarkTheme,
                        modifier = Modifier.matchParentSize()
                    )
                } else if (hasGlobalAmbientBg) {
                    com.nivak.player.ui.home.HomeScreenBackground(
                        style = effectiveHomeBgStyle,
                        brightness = settings.homeBackgroundBrightness,
                        parallaxEnabled = settings.homeBackgroundParallaxEnabled,
                        isPaused = isPlayerOverlayVisible,
                        modifier = Modifier.matchParentSize()
                    )
                }
                Scaffold(
                    containerColor = if (hasGlobalAmbientBg) Color.Transparent else MaterialTheme.colorScheme.background,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            alpha = if (expandProgressProvider() >= 0.999f) 0f else 1f
                        }
                        .then(if (isPlayerExpandedTarget) Modifier.clearAndSetSemantics {} else Modifier),
                    bottomBar = {
                        Column(modifier = Modifier.navigationBarsPadding()) {
                            FluidBottomNavBar(
                                tabs = BottomTabs,
                                selectedIndex = activeTabIndex,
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
                                externalExpandProgressProvider = expandProgressProvider,
                                onSelectTab = { tab ->
                                    addonViewModel.dismissAllOnlinePages()
                                    animatePlayerExpanded(false, 0f)
                                    isMiniPlayerExpanded = false

                                    val targetIdx = when (tab.route) {
                                        "search" -> 1
                                        "library" -> 2
                                        else -> 0
                                    }

                                    if (targetIdx == 1) {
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

                                    if (currentRoute == "tabs_root" && activeTabIndex == targetIdx) {
                                        coroutineScope.launch {
                                            when (targetIdx) {
                                                0 -> homeListState.animateScrollToItem(0)
                                                1 -> searchListState.animateScrollToItem(0)
                                                2 -> libraryListState.animateScrollToItem(0)
                                            }
                                        }
                                    } else {
                                        switchToTab(targetIdx)
                                    }
                                }
                            )
                        }
                    }
                ) { innerPadding ->
                    Box(modifier = Modifier.fillMaxSize()) {
                    NavHost(
                        navController = navController,
                        startDestination = "tabs_root",
                        enterTransition = {
                            if (prefersReducedMotion) fadeIn(tween(80))
                            else scaleIn(
                                initialScale = 0.88f,
                                animationSpec = tween(NivakMotion.PageMs, easing = NivakMotion.FluidEasing)
                            ) + fadeIn(tween(NivakMotion.PageMs - 40, easing = NivakMotion.FluidEasing))
                        },
                        exitTransition = {
                            if (prefersReducedMotion) fadeOut(tween(80))
                            else scaleOut(
                                targetScale = 0.95f,
                                animationSpec = tween(NivakMotion.PageMs, easing = NivakMotion.FluidEasing)
                            ) + fadeOut(tween(NivakMotion.PageMs - 60, easing = NivakMotion.FluidEasing))
                        },
                        popEnterTransition = {
                            if (prefersReducedMotion) fadeIn(tween(80))
                            else scaleIn(
                                initialScale = 0.95f,
                                animationSpec = tween(NivakMotion.PageMs, easing = NivakMotion.FluidEasing)
                            ) + fadeIn(tween(NivakMotion.PageMs - 40, easing = NivakMotion.FluidEasing))
                        },
                        popExitTransition = {
                            if (prefersReducedMotion) fadeOut(tween(80))
                            else scaleOut(
                                targetScale = 0.88f,
                                animationSpec = tween(NivakMotion.PageMs, easing = NivakMotion.FluidEasing)
                            ) + fadeOut(tween(NivakMotion.PageMs - 60, easing = NivakMotion.FluidEasing))
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(bottom = innerPadding.calculateBottomPadding() * 0.0f)
                    ) {
                        composable("tabs_root") {
                            CompositionLocalProvider(LocalAppAnimatedScope provides this) {
                                Box(modifier = Modifier.fillMaxSize()) {
                                    // Tab 0: Home (always warm on launch)
                                    PersistentTabSlot(
                                        tabIndex = 0,
                                        activeTabIndex = activeTabIndex,
                                        previousTabIndex = previousTabIndex,
                                        prefersReducedMotion = prefersReducedMotion
                                    ) {
                                        val speedDial by homeViewModel.speedDial.collectAsState()
                                        val topPicks by homeViewModel.topPicks.collectAsState()
                                        val mixes by homeViewModel.mixes.collectAsState()
                                        val favArtists by homeViewModel.favoriteArtists.collectAsState()
                                        val topAlbums by homeViewModel.topAlbums.collectAsState()
                                        val recentlyPlayed by homeViewModel.recentlyPlayed.collectAsState()
                                        val recentlyPlayedPlaylists by homeViewModel.recentlyPlayedPlaylists.collectAsState()
                                        val recentlyPlayedAlbums by homeViewModel.recentlyPlayedAlbums.collectAsState()
                                        val recentlyPlayedArtists by homeViewModel.recentlyPlayedArtists.collectAsState()
                                        val recentlyAdded by homeViewModel.recentlyAdded.collectAsState()
                                        val homeLocalPlaylists by homeViewModel.playlists.collectAsState()

                                        HomeScreen(
                                            userName = settings.userName,
                                            allSongs = allSongs,
                                            speedDial = speedDial,
                                            topPicks = topPicks,
                                            mixes = mixes,
                                            favoriteArtists = favArtists,
                                            topAlbums = topAlbums,
                                            recentlyPlayed = recentlyPlayed,
                                            recentlyPlayedPlaylists = recentlyPlayedPlaylists,
                                            recentlyPlayedAlbums = recentlyPlayedAlbums,
                                            recentlyPlayedArtists = recentlyPlayedArtists,
                                            recentlyAdded = recentlyAdded,
                                            scanProgress = scanProgress,
                                            listState = homeListState,
                                            onPlaySong = { song, queue ->
                                                mainViewModel.playSong(song, queue)
                                            },
                                            onSongMore = mainViewModel::openSongOptionsMenu,
                                            onTogglePin = mainViewModel::togglePin,
                                            onDiceClick = { mainViewModel.playRandomSong() },
                                            onOpenArtist = { artist -> addonViewModel.openYtArtistByName(artist) },
                                            onOpenAlbum = { albumKey ->
                                                homeViewModel.recordLocalAlbumOpened(albumKey)
                                                navController.navigate("album/${Uri.encode(albumKey)}")
                                            },
                                            onOpenMix = { mix -> navController.navigate("mix/${Uri.encode(mix.id)}") },
                                            onOpenSettings = { navController.navigate("settings") },
                                            onRescan = {
                                                mainViewModel.triggerLibraryScan(forceFull = false)
                                                addonViewModel.refreshYtMusicAccountAndFeed()
                                            },
                                            modifier = Modifier,
                                            transitionBlur = settings.transitionBlur,
                                            showSpeedDial = settings.showSpeedDial,
                                            homeSectionOrder = settings.homeSectionOrder,
                                            hiddenHomeSections = settings.hiddenHomeSections,
                                            hideRecents = settings.hideRecents,
                                            hideVideosFromHome = settings.hideVideosFromHome,
                                            hideTopPicks = settings.hideTopPicks,
                                            hideFindYourMood = settings.hideFindYourMood,
                                            hideCategoryChips = settings.hideCategoryChips,
                                            ytSignedIn = ytSession.isSignedIn,
                                            ytAvatarUrl = ytSession.accountAvatarUrl,
                                            ytHomeShelves = ytHomeShelves,
                                            ytMoods = ytMoods,
                                            ytPlaylists = ytPlaylists,
                                            localPlaylists = homeLocalPlaylists,
                                            isLoadingHomeFeed = isLoadingHomeFeed,
                                            onOpenYtLogin = addonViewModel::openYtLogin,
                                            onOpenYtLiked = addonViewModel::openYtLikedSongs,
                                            onOpenLiked = {
                                                if (ytSession.isSignedIn) {
                                                    addonViewModel.openYtLikedSongs()
                                                } else {
                                                    navController.navigate("auto/liked")
                                                }
                                            },
                                            onOpenLocalPlaylist = { pl ->
                                                homeViewModel.recordLocalPlaylistOpened(pl)
                                                val sk = Uri.encode("cover_home_pl_${pl.id}")
                                                navController.navigate("playlist/${pl.id}/${Uri.encode(pl.name)}?sharedKey=$sk")
                                            },
                                            onPlayYtItem = addonViewModel::playYtMusicItem,
                                            onYtSongLongPress = addonViewModel::openYtSongMenu,
                                            onOpenYtMood = addonViewModel::openYtMood,
                                            unreadBadgeCount = announcementsUiState.unreadCount + if (updateUiState.isUpdateAvailable) 1 else 0,
                                            isInListenTogetherRoom = listenTogetherState.isInRoom,
                                            hasListenTogetherUnreadTag = listenTogetherState.hasUnreadMention || socialState.pendingRoomInvites.isNotEmpty(),
                                            onOpenListenTogether = {
                                                navController.navigate("listen_together") { launchSingleTop = true }
                                            },
                                            friendsUnreadCount = socialState.unreadSocialDotCount,
                                            onOpenFriends = {
                                                navController.navigate("friends") { launchSingleTop = true }
                                            },
                                            currentPlayingSongId = playbackState.currentSong?.id,
                                            quickPicksDisplayMode = settings.quickPicksDisplayMode,
                                            richCarouselCards = settings.richCarouselCards,
                                            homeBackgroundStyle = effectiveHomeBgStyle,
                                            homeBackgroundBrightness = settings.homeBackgroundBrightness
                                        )
                                    }

                                    // Tab 1: Search (hydrated once visited, then retained seamlessly)
                                    if (1 in visitedTabs) {
                                        PersistentTabSlot(
                                            tabIndex = 1,
                                            activeTabIndex = activeTabIndex,
                                            previousTabIndex = previousTabIndex,
                                            prefersReducedMotion = prefersReducedMotion
                                        ) {
                                            val searchViewModel: SearchViewModel = hiltViewModel()
                                            val rootSettingsOwner = remember(navController) { navController.getBackStackEntry("tabs_root") }
                                            val sharedSettingsViewModel: SettingsViewModel = hiltViewModel(rootSettingsOwner)
                                            val st by sharedSettingsViewModel.settings.collectAsState()
                                            val addonsList by addonViewModel.addons.collectAsState()
                                            val searchSettingsCallbacks = remember(sharedSettingsViewModel, addonViewModel) {
                                                com.nivak.player.ui.settings.SettingsSearchCallbacks(
                                                    onDynamicColorChange = sharedSettingsViewModel::setDynamicColor,
                                                    onReducedEffectsChange = sharedSettingsViewModel::setReducedEffects,
                                                    onForceMaxRefreshRateChange = sharedSettingsViewModel::setForceMaxRefreshRate,
                                                    onHideStatusBarChange = sharedSettingsViewModel::setHideStatusBar,
                                                    onHapticsChange = sharedSettingsViewModel::setHapticsEnabled,
                                                    onAnimatedArtworkChange = sharedSettingsViewModel::setAnimatedArtworkEnabled,
                                                    onAnimatedArtistCanvasChange = sharedSettingsViewModel::setAnimatedArtistCanvasEnabled,
                                                    onAnimatedArtworkMobileDataChange = sharedSettingsViewModel::setAnimatedArtworkOnMobileData,
                                                    onLiveBackgroundChange = sharedSettingsViewModel::setLiveBackground,
                                                    onLrclibEnabledChange = sharedSettingsViewModel::setLrclibEnabled,
                                                    onBlurUnfocusedLyricsChange = sharedSettingsViewModel::setBlurUnfocusedLyrics,
                                                    onLoudnessNormalizationChange = sharedSettingsViewModel::setLoudnessNormalization,
                                                    onLoudnessDisableOnSpeakerChange = sharedSettingsViewModel::setLoudnessDisableOnSpeaker,
                                                    onAutoMixEnabledChange = sharedSettingsViewModel::setAutoMixEnabled,
                                                    onAutoMixMixAlbumTracksChange = sharedSettingsViewModel::setAutoMixMixAlbumTracks,
                                                    onAutoMixMiniPlayerArtTransitionChange = sharedSettingsViewModel::setAutoMixMiniPlayerArtTransition,
                                                    onSkipSilenceChange = sharedSettingsViewModel::setSkipSilence,
                                                    onSmartTrackBufferingChange = sharedSettingsViewModel::setSmartTrackBuffering,
                                                    onFadeOutBeforePausingChange = sharedSettingsViewModel::setFadeOutBeforePausing,
                                                    onAutoPlayOnBluetoothChange = sharedSettingsViewModel::setAutoPlayOnBluetoothConnection,
                                                    onAllowPlaybackDuringCallChange = sharedSettingsViewModel::setAllowPlaybackDuringCall,
                                                    onGaplessChange = sharedSettingsViewModel::setGaplessPlayback,
                                                    onEqualizerEnabledChange = sharedSettingsViewModel::setEqualizerEnabled,
                                                    onShowSpeedDialChange = sharedSettingsViewModel::setShowSpeedDial,
                                                    onReplaceMusicVideosChange = sharedSettingsViewModel::setReplaceMusicVideosWithTracks,
                                                    onPodcastsEnabledChange = sharedSettingsViewModel::setPodcastsEnabled,
                                                    onHideRecentsChange = sharedSettingsViewModel::setHideRecents,
                                                    onHideVideosFromHomeChange = sharedSettingsViewModel::setHideVideosFromHome,
                                                    onHideTopPicksChange = sharedSettingsViewModel::setHideTopPicks,
                                                    onHideFindYourMoodChange = sharedSettingsViewModel::setHideFindYourMood,
                                                    onHideCategoryChipsChange = sharedSettingsViewModel::setHideCategoryChips,
                                                    onSquareVideoThumbnailsChange = sharedSettingsViewModel::setSquareVideoThumbnails,
                                                    onDownloadOverWifiOnlyChange = sharedSettingsViewModel::setDownloadOverWifiOnly,
                                                    onKeepPlaylistsUpdatedChange = sharedSettingsViewModel::setKeepPlaylistsUpdated,
                                                    onDownloadLikedSongsChange = sharedSettingsViewModel::setDownloadLikedSongs,
                                                    onFilterNonMusicAudioChange = sharedSettingsViewModel::setFilterNonMusicAudio,
                                                    onTelegramEnabledChange = sharedSettingsViewModel::setTelegramEnabled,
                                                    onDefaultToAddonSearchChange = addonViewModel::setDefaultToAddonSearch,
                                                    onDirectStreamFromAddonsChange = addonViewModel::setDirectStreamFromAddons,
                                                    onDiscordRpcEnabledChange = sharedSettingsViewModel::setDiscordRpcEnabled,
                                                    onLastfmEnabledChange = sharedSettingsViewModel::setLastfmEnabled
                                                )
                                            }
                                            val query by searchViewModel.query.collectAsState()
                                            val results by searchViewModel.results.collectAsState()
                                            val isSearching by searchViewModel.isSearching.collectAsState()
                                            val recent by searchViewModel.recentSearches.collectAsState()
                                            val recentItems by searchViewModel.recentSearchItems.collectAsState()
                                            val searchSection by addonViewModel.searchSection.collectAsState()
                                            val searchSuggestions by addonViewModel.searchSuggestions.collectAsState()
                                            val searchEntitySuggestions by addonViewModel.searchEntitySuggestions.collectAsState()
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
                                                recentSearchItems = recentItems,
                                                currentSongId = playbackState.currentSong?.id,
                                                listState = searchListState,
                                                onQueryChange = searchViewModel::onQueryChange,
                                                onSubmitQuery = searchViewModel::submitQuery,
                                                onSaveRecentMeta = searchViewModel::submitQueryWithMeta,
                                                onDeleteRecent = searchViewModel::deleteRecent,
                                                onClearRecent = searchViewModel::clearRecent,
                                                onPlaySong = { song, queue ->
                                                    mainViewModel.playSong(song, queue)
                                                },
                                                onOpenArtist = { artist ->
                                                    val sk = Uri.encode("cover_search_art_${artist.name.lowercase()}")
                                                    navController.navigate("artist/${Uri.encode(artist.name)}?sharedKey=$sk")
                                                },
                                                onOpenAlbum = { album ->
                                                    val sk = Uri.encode("cover_search_alb_${album.key}")
                                                    navController.navigate("album/${Uri.encode(album.key)}?sharedKey=$sk")
                                                },
                                                onOpenPlaylist = { playlist ->
                                                    val sk = Uri.encode("cover_search_pl_${playlist.id}")
                                                    navController.navigate("playlist/${playlist.id}/${Uri.encode(playlist.name)}?sharedKey=$sk")
                                                },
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
                                                searchEntitySuggestions = searchEntitySuggestions,
                                                ytSearchError = ytSearchError,
                                                addonSearchError = addonSearchError,
                                                onRetryOnlineSearch = { addonViewModel.searchOnline(query, immediate = true) },
                                                onUpdateSuggestions = addonViewModel::updateSuggestions,
                                                onlineResults = onlineResults,
                                                isSearchingOnline = isSearchingOnline,
                                                onSearchOnline = { q -> addonViewModel.searchOnline(q, immediate = true) },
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
                                                },
                                                settings = st,
                                                settingsSearchCallbacks = searchSettingsCallbacks,
                                                hasAddons = addonsList.isNotEmpty(),
                                                onOpenSettingsDestination = openSettingsDestination,
                                                isInListenTogetherRoom = listenTogetherState.isInRoom,
                                                onSuggestYtItemToRoom = { item ->
                                                    mainViewModel.suggestSongToListenTogether(
                                                        addonViewModel.placeholderSongFor(item),
                                                        item.id
                                                    )
                                                },
                                                onSuggestAddonTrackToRoom = { track ->
                                                    mainViewModel.suggestSongToListenTogether(
                                                        addonViewModel.placeholderSongForTrack(track)
                                                    )
                                                },
                                                onSuggestLocalSongToRoom = { song ->
                                                    mainViewModel.suggestSongToListenTogether(song)
                                                },
                                                onViewArtistByName = { artistName ->
                                                    openArtistUniversal(artistName, false)
                                                },
                                                onViewAlbumByName = { albumName, artistName ->
                                                    openAlbumUniversal(albumName, artistName, null)
                                                },
                                                onViewLocalAlbumOfSong = { song ->
                                                    openAlbumUniversal(song.album, song.albumArtist.ifBlank { song.artist }, song)
                                                },
                                                podcastsEnabled = settings.podcastsEnabled
                                            )
                                        }
                                    }

                                    // Tab 2: Library (hydrated once visited, then retained seamlessly)
                                    if (2 in visitedTabs) {
                                        PersistentTabSlot(
                                            tabIndex = 2,
                                            activeTabIndex = activeTabIndex,
                                            previousTabIndex = previousTabIndex,
                                            prefersReducedMotion = prefersReducedMotion
                                        ) {
                                            val libraryViewModel: LibraryViewModel = hiltViewModel()
                                            val sectionsState by libraryViewModel.sectionsState.collectAsState()
                                            val selectedMode by libraryViewModel.libraryMode.collectAsState()
                                            val detailSection by libraryViewModel.detailSection.collectAsState()
                                            val detailSort by libraryViewModel.detailSort.collectAsState()
                                            val detailLayout by libraryViewModel.detailLayout.collectAsState()
                                            val detailQuery by libraryViewModel.detailQuery.collectAsState()
                                            val allFolders by libraryViewModel.allFolders.collectAsState()
                                            val isScanning by libraryViewModel.isScanning.collectAsState()
                                            val spotifyImportState by libraryViewModel.spotifyImportState.collectAsState()
                                            val youtubeImportState by libraryViewModel.youtubeImportState.collectAsState()

                                            LibraryScreen(
                                                sectionsState = sectionsState,
                                                selectedMode = selectedMode,
                                                detailSection = detailSection,
                                                detailSort = detailSort,
                                                detailLayout = detailLayout,
                                                detailQuery = detailQuery,
                                                allFolders = allFolders,
                                                isScanning = isScanning,
                                                onlineListState = libraryListState,
                                                onSelectMode = libraryViewModel::setLibraryMode,
                                                onOpenDetailSection = libraryViewModel::openSectionDetail,
                                                onCloseDetailSection = libraryViewModel::closeSectionDetail,
                                                onSelectDetailSort = libraryViewModel::setDetailSort,
                                                onToggleDetailLayout = libraryViewModel::toggleDetailLayout,
                                                onDetailQueryChange = libraryViewModel::setDetailQuery,
                                                onCreatePlaylist = { name, coverUri, syncYt, privacy ->
                                                    libraryViewModel.createPlaylist(
                                                        name = name,
                                                        coverUri = coverUri,
                                                        syncWithYtMusic = syncYt,
                                                        privacy = privacy,
                                                        onYtSyncedCreated = { addonViewModel.refreshYtMusicAccountAndFeed() }
                                                    )
                                                },
                                                onDeletePlaylist = { pid, deleteRemote ->
                                                    libraryViewModel.deletePlaylist(
                                                        playlistId = pid,
                                                        deleteRemoteYtToo = deleteRemote,
                                                        onYtDeleted = { addonViewModel.refreshYtMusicAccountAndFeed() }
                                                    )
                                                },
                                                onDeletePlaylistCard = { card, deleteRemote ->
                                                    libraryViewModel.deletePlaylistCard(
                                                        card = card,
                                                        deleteRemoteYtToo = deleteRemote,
                                                        onYtDeleted = { addonViewModel.refreshYtMusicAccountAndFeed() }
                                                    )
                                                },
                                                isPlaylistSyncedWithYt = libraryViewModel::isPlaylistSyncedWithYt,
                                                onToggleFolderExclusion = libraryViewModel::toggleFolderExclusion,
                                                onRescanFolders = libraryViewModel::rescanLibrary,
                                                onOpenLiked = { navController.navigate("auto/liked") },
                                                onOpenDownloads = { navController.navigate("auto/downloads") },
                                                onOpenPlaylistCard = { card ->
                                                    libraryViewModel.recordPlaylistOpened(card.statKey)
                                                    when {
                                                        card.localPlaylist != null -> {
                                                            val pl = card.localPlaylist
                                                            val sk = Uri.encode("cover_lib_pl_${pl.id}")
                                                            navController.navigate("playlist/${pl.id}/${Uri.encode(pl.name)}?sharedKey=$sk")
                                                        }
                                                        card.ytItem != null -> addonViewModel.playYtMusicItem(card.ytItem)
                                                        card.spotifyPlaylistId != null -> addonViewModel.openSpotifySavedPlaylist(
                                                            spotifyPlaylistId = card.spotifyPlaylistId,
                                                            title = card.title,
                                                            artworkUrl = card.artworkUrl
                                                        )
                                                    }
                                                },
                                                onOpenAlbumCard = { card ->
                                                    if (selectedMode == com.nivak.player.ui.library.LibraryMode.LOCAL || card.ytItem == null) {
                                                        card.localAlbum?.let { alb ->
                                                            val sk = Uri.encode("cover_lib_alb_${alb.key}")
                                                            navController.navigate("album/${Uri.encode(alb.key)}?sharedKey=$sk")
                                                        }
                                                    } else {
                                                        addonViewModel.openYtCollection(card.ytItem)
                                                    }
                                                },
                                                onOpenArtistCard = { card ->
                                                    if (selectedMode == com.nivak.player.ui.library.LibraryMode.LOCAL) {
                                                        val sk = Uri.encode("cover_lib_art_${card.name.lowercase()}")
                                                        navController.navigate("artist/${Uri.encode(card.name)}?sharedKey=$sk")
                                                    } else if (card.ytItem != null) {
                                                        addonViewModel.openYtCollection(card.ytItem)
                                                    } else {
                                                        addonViewModel.openYtArtistByName(card.name)
                                                    }
                                                },
                                                onPlayNextPlaylistCard = { card ->
                                                    when {
                                                        card.localPlaylist != null -> coroutineScope.launch {
                                                            val list = libraryViewModel.songsForPlaylist(card.localPlaylist.id).first()
                                                            mainViewModel.playNextList(list, card.title)
                                                        }
                                                        else -> addonViewModel.playNextCollectionOnline(
                                                            item = card.ytItem,
                                                            spotifyPlaylistId = card.spotifyPlaylistId,
                                                            title = card.title,
                                                            fallbackArt = card.artworkUrl
                                                        )
                                                    }
                                                },
                                                onAddToQueuePlaylistCard = { card ->
                                                    when {
                                                        card.localPlaylist != null -> coroutineScope.launch {
                                                            val list = libraryViewModel.songsForPlaylist(card.localPlaylist.id).first()
                                                            mainViewModel.addListToQueue(list, card.title)
                                                        }
                                                        else -> addonViewModel.addToQueueCollectionOnline(
                                                            item = card.ytItem,
                                                            spotifyPlaylistId = card.spotifyPlaylistId,
                                                            title = card.title,
                                                            fallbackArt = card.artworkUrl
                                                        )
                                                    }
                                                },
                                                onPlayNextAlbumCard = { card ->
                                                    if (selectedMode == com.nivak.player.ui.library.LibraryMode.LOCAL || card.ytItem == null) {
                                                        card.localAlbum?.let { alb ->
                                                            coroutineScope.launch {
                                                                val list = libraryViewModel.songsForAlbum(alb.key).first()
                                                                mainViewModel.playNextList(list, card.title)
                                                            }
                                                        }
                                                    } else {
                                                        addonViewModel.playNextCollectionOnline(
                                                            item = card.ytItem,
                                                            spotifyPlaylistId = null,
                                                            title = card.title,
                                                            fallbackArt = card.artworkUrl
                                                        )
                                                    }
                                                },
                                                onAddToQueueAlbumCard = { card ->
                                                    if (selectedMode == com.nivak.player.ui.library.LibraryMode.LOCAL || card.ytItem == null) {
                                                        card.localAlbum?.let { alb ->
                                                            coroutineScope.launch {
                                                                val list = libraryViewModel.songsForAlbum(alb.key).first()
                                                                mainViewModel.addListToQueue(list, card.title)
                                                            }
                                                        }
                                                    } else {
                                                        addonViewModel.addToQueueCollectionOnline(
                                                            item = card.ytItem,
                                                            spotifyPlaylistId = null,
                                                            title = card.title,
                                                            fallbackArt = card.artworkUrl
                                                        )
                                                    }
                                                },
                                                onPlayNextArtistCard = { card ->
                                                    if (selectedMode == com.nivak.player.ui.library.LibraryMode.LOCAL) {
                                                        coroutineScope.launch {
                                                            val list = libraryViewModel.songsForArtist(card.name).first()
                                                            mainViewModel.playNextList(list, card.name)
                                                        }
                                                    } else {
                                                        val artistItem = card.ytItem ?: com.nivak.player.data.ytmusic.YtMusicItem(
                                                            id = card.name,
                                                            title = card.name,
                                                            subtitle = "Artist",
                                                            artist = card.name,
                                                            artworkUrl = card.artworkUrl,
                                                            kind = com.nivak.player.data.ytmusic.YtMusicItemKind.ARTIST
                                                        )
                                                        addonViewModel.playNextCollectionOnline(
                                                            item = artistItem,
                                                            spotifyPlaylistId = null,
                                                            title = card.name,
                                                            fallbackArt = card.artworkUrl
                                                        )
                                                    }
                                                },
                                                onAddToQueueArtistCard = { card ->
                                                    if (selectedMode == com.nivak.player.ui.library.LibraryMode.LOCAL) {
                                                        coroutineScope.launch {
                                                            val list = libraryViewModel.songsForArtist(card.name).first()
                                                            mainViewModel.addListToQueue(list, card.name)
                                                        }
                                                    } else {
                                                        val artistItem = card.ytItem ?: com.nivak.player.data.ytmusic.YtMusicItem(
                                                            id = card.name,
                                                            title = card.name,
                                                            subtitle = "Artist",
                                                            artist = card.name,
                                                            artworkUrl = card.artworkUrl,
                                                            kind = com.nivak.player.data.ytmusic.YtMusicItemKind.ARTIST
                                                        )
                                                        addonViewModel.addToQueueCollectionOnline(
                                                            item = artistItem,
                                                            spotifyPlaylistId = null,
                                                            title = card.name,
                                                            fallbackArt = card.artworkUrl
                                                        )
                                                    }
                                                },
                                                onRemoveOnlineAlbumCard = libraryViewModel::removeOnlineAlbumCard,
                                                onRemoveOnlineArtistCard = libraryViewModel::removeOnlineArtistCard,
                                                onLoadLocalSongsForAlbumCard = libraryViewModel::localSongsForAlbumCard,
                                                onLoadLocalSongsForArtistCard = libraryViewModel::localSongsForArtistCard,
                                                onLocalSongsDeletedFromSystem = libraryViewModel::onLocalSongsDeletedFromSystem,
                                                onDeleteLocalSongsLegacy = libraryViewModel::deleteLocalSongsLegacy,
                                                onOpenFolder = { fld ->
                                                    navController.navigate("folder/${Uri.encode(fld.path)}/${Uri.encode(fld.name)}")
                                                },
                                                modifier = Modifier.statusBarsPadding(),
                                                ytSignedIn = ytSession.isSignedIn,
                                                spotifyImportState = spotifyImportState,
                                                onStartSpotifyImport = { link, langPref, manualLang, privacy ->
                                                    libraryViewModel.startSpotifyImport(
                                                        link = link,
                                                        languagePref = langPref,
                                                        manualLanguage = manualLang,
                                                        privacy = privacy,
                                                        onYtPlaylistCreated = { addonViewModel.refreshYtMusicAccountAndFeed() }
                                                    )
                                                },
                                                onChooseUnmatchedCandidate = { track, cand ->
                                                    libraryViewModel.chooseUnmatchedCandidate(
                                                        track = track,
                                                        candidate = cand,
                                                        onYtPlaylistUpdated = { addonViewModel.refreshYtMusicAccountAndFeed() }
                                                    )
                                                },
                                                onCancelSpotifyImport = libraryViewModel::cancelSpotifyImport,
                                                onResetSpotifyImport = libraryViewModel::resetSpotifyImport,
                                                youtubeImportState = youtubeImportState,
                                                onStartYouTubeImport = { link, privacy, joinCollab ->
                                                    libraryViewModel.startYouTubeImport(
                                                        link = link,
                                                        privacy = privacy,
                                                        joinIfCollaborative = joinCollab,
                                                        onYtPlaylistUpdated = { addonViewModel.refreshYtMusicAccountAndFeed() }
                                                    )
                                                },
                                                onCancelYouTubeImport = libraryViewModel::cancelYouTubeImport,
                                                onResetYouTubeImport = libraryViewModel::resetYouTubeImport,
                                                statsSummary = allTimeStatsSummary,
                                                onOpenListeningStats = { section ->
                                                    navController.navigate("listening_stats?section=${section.name}") { launchSingleTop = true }
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        composable("friends") {
                            com.nivak.player.ui.friends.FriendsScreen(
                                state = socialState,
                                onSelectTab = mainViewModel::selectFriendsTab,
                                onSearchById = mainViewModel::searchFriendById,
                                onClearSearch = mainViewModel::clearFriendSearch,
                                onSendFriendRequest = mainViewModel::sendFriendRequest,
                                onAcceptFriendRequest = mainViewModel::acceptFriendRequest,
                                onDeclineFriendRequest = mainViewModel::declineFriendRequest,
                                onCancelOutgoingRequest = mainViewModel::cancelOutgoingFriendRequest,
                                onRemoveFriend = mainViewModel::removeFriend,
                                onSetStatus = mainViewModel::setSocialStatusMode,
                                onPlayFriendTrack = { np -> mainViewModel.playFriendTrack(np) },
                                onJoinRoomInvite = { inv ->
                                    mainViewModel.joinListenTogetherFromInvite(inv)
                                    navController.navigate("listen_together") { launchSingleTop = true }
                                },
                                onDismissRoomInvite = mainViewModel::dismissListenTogetherInvite,
                                onLookupProfile = mainViewModel::lookupChatSenderProfile,
                                onOpenProfileSettings = {
                                    openSettingsDestination(com.nivak.player.ui.settings.SettingsDestination.PROFILE)
                                },
                                onClearBanner = mainViewModel::clearSocialBanner,
                                onShowMessage = mainViewModel::showMessage,
                                onBack = { navController.popBackStack() },
                                modifier = Modifier.statusBarsPadding()
                            )
                        }

                        composable(
                            route = "listening_stats?section={section}",
                            arguments = listOf(navArgument("section") { defaultValue = "TOP" })
                        ) { backStackEntry ->
                            val rawSec = backStackEntry.arguments?.getString("section") ?: "TOP"
                            val initialSection = runCatching {
                                com.nivak.player.ui.stats.StatsJumpSection.valueOf(rawSec)
                            }.getOrDefault(com.nivak.player.ui.stats.StatsJumpSection.TOP)
                            com.nivak.player.ui.stats.ListeningStatsScreen(
                                summary = listeningStatsSummary,
                                selectedRange = statsTimeRange,
                                initialSection = initialSection,
                                onSelectRange = mainViewModel::setStatsTimeRange,
                                onReplayStoryOpened = mainViewModel::onReplayStoryOpened,
                                onPlayStorySlideTrack = mainViewModel::playReplayStoryTrack,
                                onSetStoryPaused = mainViewModel::setReplayStoryPaused,
                                onSetStoryMuted = mainViewModel::setReplayStoryMuted,
                                onReplayStoryClosed = mainViewModel::onReplayStoryClosed,
                                onSaveReplayImage = mainViewModel::saveReplayImageToGallery,
                                onShareReplayImage = mainViewModel::renderReplayShareUri,
                                onSongClick = { statSong ->
                                    val match = allSongs.firstOrNull { s ->
                                        s.title.equals(statSong.title, ignoreCase = true) &&
                                            (statSong.artist.isBlank() || s.artist.contains(statSong.artist, ignoreCase = true))
                                    }
                                    if (match != null) {
                                        mainViewModel.playSong(match, allSongs)
                                    } else {
                                        addonViewModel.playOnlineTrackByQuery(statSong.title, statSong.artist, statSong.artworkUrl)
                                    }
                                },
                                onSongLongClick = { statSong ->
                                    val match = allSongs.firstOrNull { s ->
                                        s.title.equals(statSong.title, ignoreCase = true) &&
                                            (statSong.artist.isBlank() || s.artist.contains(statSong.artist, ignoreCase = true))
                                    }
                                    if (match != null) {
                                        mainViewModel.openSongOptionsMenu(match)
                                    } else {
                                        addonViewModel.openYtSongMenuByQuery(statSong.title, statSong.artist, statSong.artworkUrl)
                                    }
                                },
                                onArtistClick = { statArtist ->
                                    openArtistUniversal(statArtist.name, false)
                                },
                                onAlbumClick = { statAlbum ->
                                    openAlbumUniversal(statAlbum.album, statAlbum.artist, null)
                                },
                                onShowMessage = mainViewModel::showMessage,
                                onBack = { navController.popBackStack() },
                                modifier = Modifier.statusBarsPadding()
                            )
                        }

                        composable("listen_together") {
                            val ltActions = remember(mainViewModel) {
                                com.nivak.player.ui.listentogether.ListenTogetherActions(
                                    onUpdateProfile = mainViewModel::setListenTogetherProfile,
                                    onCreateRoom = mainViewModel::createListenTogetherRoom,
                                    onJoinRoom = mainViewModel::joinListenTogetherRoom,
                                    onJoinFromInvite = mainViewModel::joinListenTogetherFromInvite,
                                    onDismissInvite = mainViewModel::dismissListenTogetherInvite,
                                    onInviteFriend = mainViewModel::inviteFriendToListenTogetherRoom,
                                    onRejoinLastRoom = mainViewModel::rejoinListenTogetherRoom,
                                    onCancelApprovalWait = mainViewModel::cancelListenTogetherApprovalWait,
                                    onLeaveRoom = mainViewModel::leaveListenTogetherRoom,
                                    onToggleSyncStart = mainViewModel::toggleListenTogetherSyncStart,
                                    onToggleRequireApproval = mainViewModel::toggleListenTogetherRequireApproval,
                                    onStartWithoutWaiting = mainViewModel::startListenTogetherWithoutWaiting,
                                    onApproveJoinRequest = mainViewModel::approveListenTogetherJoinRequest,
                                    onRejectJoinRequest = mainViewModel::rejectListenTogetherJoinRequest,
                                    onKickMember = mainViewModel::kickListenTogetherMember,
                                    onBlockMember = mainViewModel::blockListenTogetherMember,
                                    onTransferHost = mainViewModel::transferListenTogetherHost,
                                    onAcceptSuggestion = mainViewModel::acceptListenTogetherSuggestion,
                                    onDeclineSuggestion = mainViewModel::declineListenTogetherSuggestion,
                                    onSendMessage = mainViewModel::sendListenTogetherMessage,
                                    onAcceptChatTrack = mainViewModel::acceptListenTogetherChatTrack,
                                    onSelectRoomTab = mainViewModel::selectListenTogetherRoomTab,
                                    onSetScreenVisible = mainViewModel::setListenTogetherScreenVisible,
                                    onSearchTracksToSuggest = mainViewModel::searchListenTogetherRecommendSongs,
                                    onSuggestTrack = mainViewModel::suggestTrackDirectlyToRoom,
                                    onToggleGuestLocalPause = mainViewModel::toggleListenTogetherGuestLocalPause,
                                    onResyncGuest = mainViewModel::resyncListenTogetherGuest,
                                    onSetBluetoothOffsetMs = mainViewModel::setListenTogetherBluetoothOffsetMs,
                                    onClearMessage = mainViewModel::clearListenTogetherMessage,
                                    onOpenFullPlayer = {
                                        navController.popBackStack("tabs_root", inclusive = false)
                                        animatePlayerExpanded(true, 0f)
                                    },
                                    onLookupUserProfile = mainViewModel::lookupChatSenderProfile,
                                    onAddFriend = { profile ->
                                        mainViewModel.sendFriendRequest(profile.friendId, profile)
                                    },
                                    onRemoveFriend = mainViewModel::removeFriend,
                                    onShowMessage = mainViewModel::showMessage
                                )
                            }
                            com.nivak.player.ui.listentogether.ListenTogetherScreen(
                                state = listenTogetherState,
                                socialState = socialState,
                                defaultDisplayName = settings.userName,
                                currentSongArtworkUrl = playbackState.currentSong?.artworkUri,
                                actions = ltActions,
                                onBack = { navController.popBackStack() },
                                modifier = Modifier.statusBarsPadding()
                            )
                        }

                        composable("settings") {
                            val rootSettingsOwner = remember(navController) { navController.getBackStackEntry("tabs_root") }
                            val settingsViewModel: SettingsViewModel = hiltViewModel(rootSettingsOwner)
                            val st by settingsViewModel.settings.collectAsState()
                            val addonsList by addonViewModel.addons.collectAsState()
                            val flds by settingsViewModel.folders.collectAsState()
                            val prog by settingsViewModel.scanProgress.collectAsState()
                            val eq by settingsViewModel.eqInfo.collectAsState()
                            val tgState by settingsViewModel.telegramUiState.collectAsState()
                            val scAuth by settingsViewModel.spotifyCanvasAuth.collectAsState()
                            val updState by settingsViewModel.updateUiState.collectAsState()
                            val annState by settingsViewModel.announcementsUiState.collectAsState()
                            val audioTelemetry by settingsViewModel.audioPipelineTelemetry.collectAsState()
                            val activeRouteLabel by settingsViewModel.activeRouteLabel.collectAsState()
                            val floatOutputConfigured by settingsViewModel.floatOutputConfigured.collectAsState()
                            val integrationsState by settingsViewModel.integrationsUiState.collectAsState()
                            val backupRestoreState by settingsViewModel.backupRestoreState.collectAsState()
                            val integrationsActions = remember(settingsViewModel) {
                                com.nivak.player.ui.settings.IntegrationsActions(
                                    onSetDiscordRpcEnabled = settingsViewModel::setDiscordRpcEnabled,
                                    onVerifyDiscordToken = settingsViewModel::verifyDiscordToken,
                                    onClearDiscordError = settingsViewModel::clearDiscordError,
                                    onDisconnectDiscord = settingsViewModel::disconnectDiscord,
                                    onSetDiscordUseDetails = settingsViewModel::setDiscordUseDetails,
                                    onSetDiscordShowAudioQuality = settingsViewModel::setDiscordShowAudioQuality,
                                    onSetDiscordAdvancedMode = settingsViewModel::setDiscordAdvancedMode,
                                    onSetDiscordStatus = settingsViewModel::setDiscordStatus,
                                    onSetDiscordActivityType = settingsViewModel::setDiscordActivityType,
                                    onSetDiscordActivityName = settingsViewModel::setDiscordActivityName,
                                    onSetDiscordButton1Text = settingsViewModel::setDiscordButton1Text,
                                    onSetDiscordButton1Visible = settingsViewModel::setDiscordButton1Visible,
                                    onSetDiscordButton2Text = settingsViewModel::setDiscordButton2Text,
                                    onSetDiscordButton2Visible = settingsViewModel::setDiscordButton2Visible,
                                    onStartLastfmBrowserAuth = settingsViewModel::startLastfmBrowserAuth,
                                    onCancelLastfmAuth = settingsViewModel::cancelLastfmAuth,
                                    onSaveLastfmApiCredentials = settingsViewModel::saveLastfmApiCredentials,
                                    onSetLastfmEndpoint = settingsViewModel::setLastfmEndpoint,
                                    onSetLastfmEnabled = settingsViewModel::setLastfmEnabled,
                                    onSetLastfmScrobbleEnabled = settingsViewModel::setLastfmScrobbleEnabled,
                                    onSetLastfmNowPlayingEnabled = settingsViewModel::setLastfmNowPlayingEnabled,
                                    onSetLastfmPrimaryArtistOnly = settingsViewModel::setLastfmPrimaryArtistOnly,
                                    onSetScrobbleMinDurationSec = settingsViewModel::setScrobbleMinDurationSec,
                                    onSetScrobbleDelayPercent = settingsViewModel::setScrobbleDelayPercent,
                                    onSetScrobbleDelaySeconds = settingsViewModel::setScrobbleDelaySeconds,
                                    onFlushPendingScrobbles = settingsViewModel::flushPendingScrobbles,
                                    onDisconnectLastfm = settingsViewModel::disconnectLastfm
                                )
                            }
                            val prefActions = remember(settingsViewModel) {
                                com.nivak.player.ui.settings.SettingsPreferenceActions(
                                    onOutputPrecisionChange = settingsViewModel::setOutputPrecisionMode,
                                    onPreferUsbDacChange = settingsViewModel::setPreferUsbDac,
                                    onBitPerfectOutputChange = settingsViewModel::setBitPerfectOutput,
                                    onLoudnessNormalizationChange = settingsViewModel::setLoudnessNormalization,
                                    onLoudnessDisableOnSpeakerChange = settingsViewModel::setLoudnessDisableOnSpeaker,
                                    onAutoMixMixAlbumTracksChange = settingsViewModel::setAutoMixMixAlbumTracks,
                                    onAutoMixArtTransitionChange = settingsViewModel::setAutoMixArtTransition,
                                    onAutoMixMiniPlayerArtTransitionChange = settingsViewModel::setAutoMixMiniPlayerArtTransition,
                                    onAutoMixPerformanceChange = settingsViewModel::setAutoMixPerformanceMode,
                                    onSkipSilenceChange = settingsViewModel::setSkipSilence,
                                    onSmartTrackBufferingChange = settingsViewModel::setSmartTrackBuffering,
                                    onFadeOutBeforePausingChange = settingsViewModel::setFadeOutBeforePausing,
                                    onAutoPlayOnBluetoothChange = settingsViewModel::setAutoPlayOnBluetoothConnection,
                                    onAllowPlaybackDuringCallChange = settingsViewModel::setAllowPlaybackDuringCall,
                                    onPersistentPlaybackChange = settingsViewModel::setPersistentPlayback,
                                    onSpatialAudioEnabledChange = settingsViewModel::setSpatialAudioEnabled,
                                    onDownloadQualityChange = settingsViewModel::setDownloadQuality,
                                    onDownloadOverWifiOnlyChange = settingsViewModel::setDownloadOverWifiOnly,
                                    onKeepPlaylistsUpdatedChange = settingsViewModel::setKeepPlaylistsUpdated,
                                    onDownloadLikedSongsChange = settingsViewModel::setDownloadLikedSongs,
                                    onToggleLocalMusicFolder = settingsViewModel::toggleLocalMusicFolder,
                                    onClearLocalMusicFolders = settingsViewModel::clearLocalMusicFolders,
                                    onRefreshLocalFolders = settingsViewModel::refreshDeviceAudioFolders,
                                    onFilterNonMusicAudioChange = settingsViewModel::setFilterNonMusicAudio,
                                    onSaveHomeCustomization = settingsViewModel::saveHomeCustomization,
                                    onResetHomeCustomization = settingsViewModel::resetHomeCustomization,
                                    onReplaceMusicVideosChange = settingsViewModel::setReplaceMusicVideosWithTracks,
                                    onHideRecentsChange = settingsViewModel::setHideRecents,
                                    onHideVideosFromHomeChange = settingsViewModel::setHideVideosFromHome,
                                    onHideTopPicksChange = settingsViewModel::setHideTopPicks,
                                    onHideFindYourMoodChange = settingsViewModel::setHideFindYourMood,
                                    onHideCategoryChipsChange = settingsViewModel::setHideCategoryChips,
                                    onSquareVideoThumbnailsChange = settingsViewModel::setSquareVideoThumbnails,
                                    onPodcastsEnabledChange = settingsViewModel::setPodcastsEnabled,
                                    onLockScreenPlayerChange = settingsViewModel::setLockScreenPlayer,
                                    onLockScreenWhenPausedChange = settingsViewModel::setLockScreenWhenPaused,
                                    onLockScreenLargeClockChange = settingsViewModel::setLockScreenLargeClock,
                                    onLockScreenClockColorChange = settingsViewModel::setLockScreenClockColor,
                                    onLockScreenClockFontChange = settingsViewModel::setLockScreenClockFont,
                                    onLockScreenClockThinChange = settingsViewModel::setLockScreenClockThin,
                                    onLockScreenClockScaleXChange = settingsViewModel::setLockScreenClockScaleX,
                                    onLockScreenClockScaleYChange = settingsViewModel::setLockScreenClockScaleY,
                                    onLockScreenClockGlassOpacityChange = settingsViewModel::setLockScreenClockGlassOpacity,
                                    onLockScreenAnimatedArtworkChange = settingsViewModel::setLockScreenAnimatedArtwork,
                                    onLockScreenCanvasPriorityChange = settingsViewModel::setLockScreenCanvasPriority,
                                    onLockScreenCanvasStyleChange = settingsViewModel::setLockScreenCanvasStyle,
                                    onLockScreenBackgroundStyleChange = settingsViewModel::setLockScreenBackgroundStyle,
                                    onLockScreenCardStyleChange = settingsViewModel::setLockScreenCardStyle,
                                    onLockScreenTallArtworkChange = settingsViewModel::setLockScreenTallArtwork,
                                    onLockScreenQuickActionsChange = settingsViewModel::setLockScreenQuickActions,
                                    onLockScreenKeepAwakeChange = settingsViewModel::setLockScreenKeepAwake
                                )
                            }

                            val addonSummary = remember(addonsList) {
                                addonsList.filter { it.enabled }.joinToString(", ") { it.name }
                                    .ifBlank { if (addonsList.isEmpty()) "YT Music" else "${addonsList.size} sources" }
                            }

                            SettingsScreen(
                                settings = st,
                                folders = flds,
                                scanProgress = prog,
                                eqInfo = eq,
                                isPlaying = playbackState.isPlaying,
                                currentSong = playbackState.currentSong,
                                addonSourceSummary = addonSummary,
                                openAnnouncementsNonce = openAnnouncementsNonce,
                                initialDestination = initialSettingsDest,
                                destinationNonce = settingsDestNonce,
                                hasAddons = addonsList.isNotEmpty(),
                                onToggleDefaultToAddonSearch = addonViewModel::setDefaultToAddonSearch,
                                onToggleDirectStreamFromAddons = addonViewModel::setDirectStreamFromAddons,
                                updateUiState = updState,
                                audioPipelineTelemetry = audioTelemetry,
                                activeRouteLabel = activeRouteLabel,
                                floatOutputConfigured = floatOutputConfigured,
                                preferenceActions = prefActions,
                                integrationsState = integrationsState,
                                integrationsActions = integrationsActions,
                                backupRestoreState = backupRestoreState,
                                onCreateCsvBackup = settingsViewModel::createCsvBackup,
                                onInspectRestoreCsvUri = settingsViewModel::inspectRestoreCsvUri,
                                onConfirmRestoreCsv = settingsViewModel::confirmRestoreCsv,
                                onDismissPendingRestore = settingsViewModel::dismissPendingRestore,
                                onDismissBackupStatus = settingsViewModel::dismissBackupStatus,
                                socialState = socialState,
                                onUpdateSocialProfile = mainViewModel::updateSocialProfile,
                                onSetSocialStatus = mainViewModel::setSocialStatusMode,
                                onAppLogsEnabledChange = settingsViewModel::setAppLogsEnabled,
                                onAppLogsFolderSelected = settingsViewModel::setAppLogsFolder,
                                onSyncWithYtMusicChange = { enabled ->
                                    settingsViewModel.setSyncWithYtMusic(enabled)
                                    if (enabled && ytSession.isSignedIn) {
                                        addonViewModel.refreshYtMusicAccountAndFeed()
                                    }
                                },
                                poTokenState = settingsViewModel.poTokenUiState.collectAsState().value,
                                poTokenActions = remember(settingsViewModel) {
                                    com.nivak.player.ui.settings.PoTokenSettingsActions(
                                        onEnabledChange = settingsViewModel::setPoTokenEnabled,
                                        onGenerateNow = settingsViewModel::generatePoTokenNow,
                                        onSaveManualToken = settingsViewModel::saveManualPoToken,
                                        onClearManualToken = settingsViewModel::clearManualPoToken
                                    )
                                },
                                onShowMessage = mainViewModel::showMessage,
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
                                onDynamicColorChange = settingsViewModel::setDynamicSongTheme,
                                onPureBlackDarkChange = settingsViewModel::setPureBlackDark,
                                onSettingsLayoutModeChange = settingsViewModel::setSettingsLayoutMode,
                                onQuickPicksDisplayModeChange = settingsViewModel::setQuickPicksDisplayMode,
                                onRichCarouselCardsChange = settingsViewModel::setRichCarouselCards,
                                onHomeBackgroundStyleChange = settingsViewModel::setHomeBackgroundStyle,
                                onHomeBackgroundBrightnessChange = settingsViewModel::setHomeBackgroundBrightness,
                                onRandomBackgroundOnStartupChange = settingsViewModel::setRandomBackgroundOnStartup,
                                onHomeBackgroundParallaxChange = settingsViewModel::setHomeBackgroundParallaxEnabled,
                                onCustomBackgroundPicked = settingsViewModel::pickAndPersistCustomBackground,
                                onClearCustomBackground = settingsViewModel::clearCustomBackgroundImage,
                                onCustomBgBlurChange = settingsViewModel::setCustomBackgroundBlurLevel,
                                onColorFromCustomBgChange = settingsViewModel::setColorFromCustomBg,
                                onBlurNavBarChange = settingsViewModel::setBlurNavBar,
                                onBlurRadiusDpChange = settingsViewModel::setBlurRadiusDp,
                                onTransitionBlurChange = settingsViewModel::setTransitionBlur,
                                onTransitionModeChange = settingsViewModel::setTransitionMode,
                                onCrossmixLengthChange = settingsViewModel::setCrossmixLength,
                                onCrossmixStyleChange = settingsViewModel::setCrossmixStyle,
                                onCrossmixTempoMatchChange = settingsViewModel::setCrossmixTempoMatch,
                                onCrossmixStuntsChange = settingsViewModel::setCrossmixStunts,
                                onCrossmixAlwaysMixChange = settingsViewModel::setCrossmixAlwaysMix,
                                autoMixStatusText = playbackState.autoMixHint,
                                onTestTransition = {
                                    mainViewModel.testTransitionOnCurrentSong(
                                        crossfadeSec = st.crossfadeSeconds,
                                        transitionMode = st.transitionMode,
                                        crossmixLength = st.crossmixLength
                                    )
                                },
                                hasCurrentQueueForTransitionTest = playbackState.currentSong != null && playbackState.queue.size >= 2,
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
                                onHideStatusBarChange = settingsViewModel::setHideStatusBar,
                                onHideVideoSongsChange = settingsViewModel::setHideVideoSongs,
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
                                    val directAddonStream by addonViewModel.directStreamFromAddons.collectAsState()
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
                                        directStreamFromAddons = directAddonStream,
                                        trackLengthToleranceSec = toleranceSec,
                                        builtInYtMusicEnabled = builtInYtMusic,
                                        isBusy = busy,
                                        isTestingConnection = testing,
                                        connectionTestResult = testResult,
                                        statusMessage = msg,
                                        onBack = onAddonsBack,
                                        onOpenOnlineSearch = {
                                            addonViewModel.setOnlineSearchMode(true)
                                            switchToTab(1)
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
                                        onToggleDirectStreamFromAddons = addonViewModel::setDirectStreamFromAddons,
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
                            val rootOwner = remember(navController) { navController.getBackStackEntry("tabs_root") }
                            val libraryViewModel: LibraryViewModel = hiltViewModel(rootOwner)
                            val mode by libraryViewModel.libraryMode.collectAsState()
                            val onlineLiked by libraryViewModel.onlineLikedSongs.collectAsState()
                            val localLiked by libraryViewModel.localOfflineLikedSongs.collectAsState()
                            val liked = if (mode == com.nivak.player.ui.library.LibraryMode.ONLINE) onlineLiked else localLiked
                            CompositionLocalProvider(LocalAppAnimatedScope provides this) {
                                SongCollectionScreen(
                                    title = "Liked Songs",
                                    subtitle = if (mode == com.nivak.player.ui.library.LibraryMode.ONLINE) {
                                        "${liked.size} merged likes"
                                    } else {
                                        "${liked.size} offline likes"
                                    },
                                    artworkUri = liked.firstOrNull { !it.artworkUri.isNullOrBlank() }?.artworkUri,
                                    songs = liked,
                                    currentSongId = playbackState.currentSong?.id,
                                    onBack = { navController.popBackStack() },
                                    onPlayAll = { list -> list.firstOrNull()?.let { addonViewModel.playMergedLibraryList(it, list) } },
                                    onShufflePlay = { list ->
                                        val sh = list.shuffled()
                                        sh.firstOrNull()?.let { addonViewModel.playMergedLibraryList(it, sh) }
                                    },
                                    onPlaySong = { s, q -> addonViewModel.playMergedLibraryList(s, q) },
                                    onToggleLike = mainViewModel::toggleLike,
                                    onSongMore = mainViewModel::openSongOptionsMenu,
                                    isArtistHeader = true,
                                    animatedArtistCanvasEnabled = settings.animatedArtistCanvasEnabled,
                                    animatedArtworkOnMobileData = settings.animatedArtworkOnMobileData
                                )
                            }
                        }

                        composable("auto/downloads") {
                            val rootOwner = remember(navController) { navController.getBackStackEntry("tabs_root") }
                            val libraryViewModel: LibraryViewModel = hiltViewModel(rootOwner)
                            val downloads by libraryViewModel.downloadedSongs.collectAsState()
                            CompositionLocalProvider(LocalAppAnimatedScope provides this) {
                                SongCollectionScreen(
                                    title = "Downloads",
                                    subtitle = "${downloads.size} downloaded tracks",
                                    artworkUri = downloads.firstOrNull { !it.artworkUri.isNullOrBlank() }?.artworkUri,
                                    songs = downloads,
                                    currentSongId = playbackState.currentSong?.id,
                                    onBack = { navController.popBackStack() },
                                    onPlayAll = { list -> list.firstOrNull()?.let { mainViewModel.playSong(it, list) } },
                                    onShufflePlay = { list ->
                                        val sh = list.shuffled()
                                        sh.firstOrNull()?.let { mainViewModel.playSong(it, sh) }
                                    },
                                    onPlaySong = { s, q -> mainViewModel.playSong(s, q) },
                                    onToggleLike = mainViewModel::toggleLike,
                                    onSongMore = mainViewModel::openSongOptionsMenu,
                                    isArtistHeader = true,
                                    animatedArtistCanvasEnabled = settings.animatedArtistCanvasEnabled,
                                    animatedArtworkOnMobileData = settings.animatedArtworkOnMobileData
                                )
                            }
                        }

                        composable("auto/favorites") {
                            val rootOwner = remember(navController) { navController.getBackStackEntry("tabs_root") }
                            val libraryViewModel: LibraryViewModel = hiltViewModel(rootOwner)
                            val favorites by libraryViewModel.favoriteSongs.collectAsState()
                            CompositionLocalProvider(LocalAppAnimatedScope provides this) {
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
                        }

                        composable(
                            route = "playlist/{id}/{name}?sharedKey={sharedKey}",
                            arguments = listOf(
                                navArgument("id") { type = NavType.LongType },
                                navArgument("name") { type = NavType.StringType },
                                navArgument("sharedKey") { type = NavType.StringType; nullable = true; defaultValue = null }
                            )
                        ) { entry ->
                            val rootOwner = remember(navController) { navController.getBackStackEntry("tabs_root") }
                            val libraryViewModel: LibraryViewModel = hiltViewModel(rootOwner)
                            val id = entry.arguments?.getLong("id") ?: 0L
                            val name = entry.arguments?.getString("name") ?: "Playlist"
                            val sharedKey = entry.arguments?.getString("sharedKey")?.let { Uri.decode(it) }
                            val playlistObj by remember(id) { libraryViewModel.observePlaylist(id) }
                                .collectAsState(initial = null)
                            val songs by remember(id) { libraryViewModel.songsForPlaylist(id) }
                                .collectAsState(initial = emptyList())
                            val isImportedSp = remember(id) { libraryViewModel.isImportedPlaylist(id) }
                            var fixMatchSongTarget by remember { mutableStateOf<Song?>(null) }
                            CompositionLocalProvider(LocalAppAnimatedScope provides this) {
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
                                    onPlayNextSong = mainViewModel::playNext,
                                    onAddToQueueSong = mainViewModel::addToQueue,
                                    onAddToPlaylistSong = mainViewModel::openAddToPlaylistSheet,
                                    onViewArtist = { artName -> openArtistUniversal(artName, false) },
                                    onViewAlbum = { s -> openAlbumUniversal(s.album, s.albumArtist.ifBlank { s.artist }, s) },
                                    onChangeCover = if (id >= 0L) { uri -> mainViewModel.updatePlaylistCover(id, uri.toString()) } else null,
                                    onRenameCollection = if (id >= 0L) { newName -> libraryViewModel.renamePlaylist(id, newName) } else null,
                                    onRemoveSong = { s -> libraryViewModel.removeSongFromPlaylist(id, s) },
                                    onFixMatchSong = if (isImportedSp) { s -> fixMatchSongTarget = s } else null,
                                    onMoveSong = if (id >= 0L) { fromIdx, toIdx -> libraryViewModel.reorderPlaylistSong(id, fromIdx, toIdx, songs) } else null,
                                    onDeleteCollection = { deleteYtRemote ->
                                        libraryViewModel.deletePlaylist(
                                            playlistId = id,
                                            deleteRemoteYtToo = deleteYtRemote,
                                            onYtDeleted = { addonViewModel.refreshYtMusicAccountAndFeed() }
                                        )
                                        navController.popBackStack()
                                    },
                                    isSyncedWithYt = libraryViewModel.isPlaylistSyncedWithYt(id),
                                    sharedCoverKey = sharedKey,
                                    onFetchPlaylistSuggestions = if (id >= 0L) {
                                        { excluded ->
                                            libraryViewModel.loadPlaylistSuggestions(
                                                playlistId = id,
                                                playlistTitle = playlistObj?.name ?: name,
                                                currentSongs = songs,
                                                excludedKeys = excluded
                                            )
                                        }
                                    } else null,
                                    onAddSuggestedTrack = if (id >= 0L) {
                                        { sug -> libraryViewModel.addSuggestedItemToPlaylist(id, sug) }
                                    } else null,
                                    onPlaySuggestedTrack = { sug -> addonViewModel.playYtMusicItem(sug) }
                                )
                            }
                            fixMatchSongTarget?.let { targetSong ->
                                com.nivak.player.ui.ytmusic.FixMatchDialog(
                                    initialTitle = targetSong.title,
                                    initialArtist = targetSong.artist,
                                    onSearchCandidates = libraryViewModel::searchFixMatchCandidates,
                                    onSelectCandidate = { replacement ->
                                        libraryViewModel.fixImportedSongMatch(id, targetSong, replacement)
                                        fixMatchSongTarget = null
                                    },
                                    onDismiss = { fixMatchSongTarget = null }
                                )
                            }
                        }

                        composable(
                            route = "album/{key}?sharedKey={sharedKey}",
                            arguments = listOf(
                                navArgument("key") { type = NavType.StringType },
                                navArgument("sharedKey") { type = NavType.StringType; nullable = true; defaultValue = null }
                            )
                        ) { entry ->
                            val rootOwner = remember(navController) { navController.getBackStackEntry("tabs_root") }
                            val libraryViewModel: LibraryViewModel = hiltViewModel(rootOwner)
                            val key = Uri.decode(entry.arguments?.getString("key").orEmpty())
                            val sharedKey = entry.arguments?.getString("sharedKey")?.let { Uri.decode(it) }
                            val allAlbums by libraryViewModel.albums.collectAsState()
                            val albumObj = remember(allAlbums, key) { allAlbums.firstOrNull { it.key == key } }
                            val songs by remember(key) { libraryViewModel.songsForAlbum(key) }
                                .collectAsState(initial = emptyList())
                            val title = albumObj?.title ?: key.substringBefore("||").ifBlank { "Album" }
                            val artist = albumObj?.artist ?: songs.firstOrNull()?.albumArtist?.ifBlank { songs.first().artist } ?: key.substringAfter("||", "")
                            CompositionLocalProvider(LocalAppAnimatedScope provides this) {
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
                                    sharedCoverKey = sharedKey,
                                    isArtistHeader = true,
                                    animatedArtistCanvasEnabled = settings.animatedArtistCanvasEnabled,
                                    animatedArtworkOnMobileData = settings.animatedArtworkOnMobileData
                                )
                            }
                        }

                        composable(
                            route = "artist/{name}?sharedKey={sharedKey}",
                            arguments = listOf(
                                navArgument("name") { type = NavType.StringType },
                                navArgument("sharedKey") { type = NavType.StringType; nullable = true; defaultValue = null }
                            )
                        ) { entry ->
                            val rootOwner = remember(navController) { navController.getBackStackEntry("tabs_root") }
                            val libraryViewModel: LibraryViewModel = hiltViewModel(rootOwner)
                            val name = Uri.decode(entry.arguments?.getString("name").orEmpty())
                            val sharedKey = entry.arguments?.getString("sharedKey")?.let { Uri.decode(it) }
                            val songs by remember(name) { libraryViewModel.songsForArtist(name) }
                                .collectAsState(initial = emptyList())
                            CompositionLocalProvider(LocalAppAnimatedScope provides this) {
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
                                    sharedCoverKey = sharedKey,
                                    isArtistHeader = true,
                                    animatedArtistCanvasEnabled = settings.animatedArtistCanvasEnabled,
                                    animatedArtworkOnMobileData = settings.animatedArtworkOnMobileData
                                )
                            }
                        }

                        composable(
                            route = "folder/{path}/{name}",
                            arguments = listOf(
                                navArgument("path") { type = NavType.StringType },
                                navArgument("name") { type = NavType.StringType }
                            )
                        ) { entry ->
                            val rootOwner = remember(navController) { navController.getBackStackEntry("tabs_root") }
                            val libraryViewModel: LibraryViewModel = hiltViewModel(rootOwner)
                            val path = Uri.decode(entry.arguments?.getString("path").orEmpty())
                            val name = Uri.decode(entry.arguments?.getString("name").orEmpty())
                            val songs by remember(path) { libraryViewModel.songsForFolder(path) }
                                .collectAsState(initial = emptyList())
                            CompositionLocalProvider(LocalAppAnimatedScope provides this) {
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
                            CompositionLocalProvider(LocalAppAnimatedScope provides this) {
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
                                    sharedCoverKey = "cover_mix_$id",
                                    isArtistHeader = true,
                                    animatedArtistCanvasEnabled = settings.animatedArtistCanvasEnabled,
                                    animatedArtworkOnMobileData = settings.animatedArtworkOnMobileData
                                )
                            }
                        }
                    }

                    // Render Online Playlist / Artist / Shelf Detail stack with smooth zoom transitions & preserved back stack
                    AnimatedVisibility(
                        visible = topOnlinePage != null,
                        enter = if (prefersReducedMotion) fadeIn(tween(80)) else scaleIn(
                            initialScale = 0.88f,
                            animationSpec = tween(NivakMotion.PageMs, easing = NivakMotion.FluidEasing)
                        ) + fadeIn(tween(NivakMotion.PageMs - 40, easing = NivakMotion.FluidEasing)),
                        exit = if (prefersReducedMotion) fadeOut(tween(80)) else scaleOut(
                            targetScale = 0.88f,
                            animationSpec = tween(NivakMotion.PageMs, easing = NivakMotion.FluidEasing)
                        ) + fadeOut(tween(NivakMotion.PageMs - 60, easing = NivakMotion.FluidEasing))
                    ) {
                        AnimatedContent(
                            targetState = topOnlinePage,
                            contentKey = { it?.stackKey ?: "none" },
                            transitionSpec = {
                                if (prefersReducedMotion) {
                                    fadeIn(tween(80)) togetherWith fadeOut(tween(80))
                                } else {
                                    (scaleIn(initialScale = 0.94f, animationSpec = tween(NivakMotion.PageMs, easing = NivakMotion.FluidEasing)) +
                                        fadeIn(tween(NivakMotion.PageMs - 40, easing = NivakMotion.FluidEasing))) togetherWith
                                        (scaleOut(targetScale = 0.96f, animationSpec = tween(NivakMotion.PageMs - 40, easing = NivakMotion.FluidEasing)) +
                                            fadeOut(tween(NivakMotion.PageMs - 60, easing = NivakMotion.FluidEasing)))
                                }
                            },
                            label = "online_overlay_stack"
                        ) { activeOverlay ->
                            CompositionLocalProvider(LocalAppAnimatedScope provides this@AnimatedVisibility) {
                                when (activeOverlay) {
                                    is com.nivak.player.ui.addons.AddonViewModel.OnlineOverlayPage.Playlist -> {
                                        val plPage = activeOverlay.page
                                        val onlineLibSnap by addonViewModel.onlineLibrarySnapshot.collectAsState()
                                        val isCurrentAlbumSaved = remember(onlineLibSnap.ytLibraryAlbums, plPage.browseId, plPage.title, plPage.artist, plPage.isAlbum) {
                                            addonViewModel.isAlbumSaved(plPage)
                                        }
                                        OnlinePlaylistPageScreen(
                                            page = plPage,
                                            isLoading = isLoadingOnlinePage,
                                            onBack = addonViewModel::popOnlinePage,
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
                                            onDownloadAll = { tracks ->
                                                addonViewModel.downloadAllYtItems(
                                                    items = tracks,
                                                    collectionTitle = plPage.title,
                                                    collectionArtwork = plPage.artworkUrl,
                                                    isAlbum = plPage.isAlbum
                                                )
                                            },
                                            onShareUrl = addonViewModel::shareUrl,
                                            onOpenArtist = { artistName ->
                                                addonViewModel.openYtArtistByName(artistName)
                                            },
                                            onOpenAlbum = { albumTitle, artistName ->
                                                addonViewModel.openYtAlbumByName(albumTitle, artistName)
                                            },
                                            onLikeTrack = addonViewModel::toggleLikeYtItem,
                                            onAddToPlaylist = { track -> mainViewModel.openAddToPlaylistSheet(addonViewModel.placeholderSongFor(track)) },
                                            onRenamePlaylist = addonViewModel::renameOnlinePlaylist,
                                            onRemoveTrack = addonViewModel::removeTrackFromOnlinePlaylist,
                                            onMoveTrack = addonViewModel::moveTrackInOnlinePlaylist,
                                            onDeletePlaylist = addonViewModel::deleteOnlinePlaylistConfirmed,
                                            isImportedSpotifyPlaylist = addonViewModel.isSpotifyImportedPlaylist(plPage.browseId),
                                            onSearchFixMatch = addonViewModel::searchFixMatchCandidates,
                                            onApplyFixMatch = addonViewModel::fixOnlinePlaylistTrackMatch,
                                            onEnableCollaboration = addonViewModel::enableOnlinePlaylistCollaboration,
                                            onDisableCollaboration = addonViewModel::disableOnlinePlaylistCollaboration,
                                            onAddSuggestion = addonViewModel::addSuggestionToOnlinePlaylist,
                                            onDismissSuggestion = addonViewModel::dismissSuggestionFromOnlinePlaylist,
                                            onRefreshSuggestions = addonViewModel::refreshOnlinePlaylistSuggestions,
                                            isAlbumSaved = isCurrentAlbumSaved,
                                            onToggleSaveAlbum = { addonViewModel.toggleSaveAlbum(plPage) }
                                        )
                                    }
                                    is com.nivak.player.ui.addons.AddonViewModel.OnlineOverlayPage.Artist -> {
                                        val arPage = activeOverlay.page
                                        OnlineArtistPageScreen(
                                            page = arPage,
                                            isLoading = isLoadingOnlinePage,
                                            userAvatarUrl = ytSession.accountAvatarUrl,
                                            onBack = addonViewModel::popOnlinePage,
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
                                                addonViewModel.playYtMusicItem(item)
                                            },
                                            onOpenArtist = { artistName ->
                                                addonViewModel.openYtArtistByName(artistName)
                                            },
                                            onOpenAlbum = { albumTitle, artistName ->
                                                addonViewModel.openYtAlbumByName(albumTitle, artistName)
                                            },
                                            onShowAllShelf = { shelf ->
                                                addonViewModel.openArtistShelfDetail(shelf, arPage.name, arPage.bannerUrl)
                                            },
                                            onShareUrl = addonViewModel::shareUrl,
                                            onLikeTrack = addonViewModel::toggleLikeYtItem,
                                            onAddToPlaylist = { track -> mainViewModel.openAddToPlaylistSheet(addonViewModel.placeholderSongFor(track)) },
                                            onToggleSubscribe = addonViewModel::toggleArtistSubscription,
                                            animatedArtistCanvasEnabled = settings.animatedArtistCanvasEnabled,
                                            animatedArtworkOnMobileData = settings.animatedArtworkOnMobileData
                                        )
                                    }
                                    is com.nivak.player.ui.addons.AddonViewModel.OnlineOverlayPage.ShelfDetail -> {
                                        OnlineShelfDetailScreen(
                                            page = activeOverlay,
                                            onBack = addonViewModel::popOnlinePage,
                                            onOpenItem = { item -> addonViewModel.playYtMusicItem(item) },
                                            onPlayTrack = addonViewModel::playYtTrackWithList,
                                            onPlayNext = addonViewModel::playNextYtItem,
                                            onAddToQueue = addonViewModel::addToQueueYtItem,
                                            onDownloadTrack = addonViewModel::downloadYtItem,
                                            onLikeTrack = addonViewModel::toggleLikeYtItem,
                                            onAddToPlaylist = { track -> mainViewModel.openAddToPlaylistSheet(addonViewModel.placeholderSongFor(track)) },
                                            onOpenArtist = { artistName -> addonViewModel.openYtArtistByName(artistName) },
                                            onOpenAlbum = { albumTitle, artistName -> addonViewModel.openYtAlbumByName(albumTitle, artistName) },
                                            onShareUrl = addonViewModel::shareUrl
                                        )
                                    }
                                    null -> Unit
                                }
                            }
                        }
                    }
                    }
                }

                // Interactive Full Player GPU-only morph: kept warm once opened so repeat open/close incurs zero inflation
                val activeSong = playbackState.currentSong
                if (activeSong != null && (isPlayerOverlayVisible || hasWarmPlayer)) {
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

                    val morphAnchors = remember(activeSong.id) { PlayerMorphAnchors() }
                    val latestTargetRect by rememberUpdatedState(targetRect)
                    val latestDragTravelPx by rememberUpdatedState(dragTravelPx)

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .zIndex(if (isPlayerOverlayVisible) 1f else -2f)
                            .graphicsLayer {
                                alpha = (expandProgressProvider() * 0.48f).coerceIn(0f, 0.48f)
                            }
                            .drawWithContent {
                                if (expandProgressProvider() > 0.002f) drawContent()
                            }
                            .background(Color.Black)
                    )

                    val presetNames = remember(
                        playbackState.audioPipeline.audioSessionId,
                        settings.equalizerEnabled
                    ) { mainViewModel.getEqualizerPresetNames() }
                    val playerSettings = remember(settings, spotifyCanvasAuth, downloadingKeys, downloadedKeys, presetNames, listenTogetherState.isInRoom, listenTogetherState.hasUnreadMention, socialState.pendingRoomInvites.size) {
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
                            lyricsShareShowLogo = settings.lyricsShareShowLogo,
                            blurUnfocusedLyrics = settings.blurUnfocusedLyrics,
                            lyricsOffsetMs = settings.lyricsOffsetMs,
                            reducedEffects = settings.reducedEffects,
                            liveBackground = settings.liveBackground,
                            wordSyncEnabled = settings.wordSyncedLyrics,
                            autoMixEnabled = settings.autoMixEnabled,
                            dspSettings = settings,
                            equalizerPresetNames = presetNames,
                            downloadingSongKeys = downloadingKeys,
                            downloadedSongKeys = downloadedKeys,
                            isInListenTogetherRoom = listenTogetherState.isInRoom,
                            hasListenTogetherUnreadTag = listenTogetherState.hasUnreadMention || socialState.pendingRoomInvites.isNotEmpty()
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
                            onSetLyricsShareShowLogo = mainViewModel::setLyricsShareShowLogo,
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
                                com.nivak.player.util.AppLogger.log("Gesture", "Player swipe minimize=$shouldMinimize vel=${velocityY.toInt()}")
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
                            onRestoreAnimatedCanvas = mainViewModel::restoreAnimatedCanvas,
                            onPlayNext = mainViewModel::playNext,
                            onAddToQueue = mainViewModel::addToQueue,
                            onStartRadio = mainViewModel::startRadioForSong,
                            onSuggestToRoom = { song -> mainViewModel.suggestSongToListenTogether(song) },
                            onOpenListenTogether = {
                                animatePlayerExpanded(false, 0f)
                                navController.navigate("listen_together") { launchSingleTop = true }
                            },
                            onAddToPlaylist = mainViewModel::openAddToPlaylistSheet,
                            onShareSong = mainViewModel::shareSongAsYtMusicLink,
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
                            onLongPressQueueSong = mainViewModel::openSongOptionsMenu,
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

                    CompositionLocalProvider(
                        LocalPlayerMorphAnchors provides morphAnchors,
                        LocalPlayerExpandProgress provides (if (isPlayerOverlayVisible) 1f else 0f),
                        LocalPlayerExpandProgressProvider provides expandProgressProvider
                    ) {
                        FullPlayerScreen(
                            playbackState = playbackState,
                            lyrics = lyrics,
                            settings = playerSettings,
                            actions = playerActions,
                            modifier = Modifier
                                .fillMaxSize()
                                .zIndex(if (isPlayerOverlayVisible) 2f else -1f)
                                .graphicsLayer {
                                    val p = expandProgressProvider()
                                    val tRect = latestTargetRect
                                    val minScale = 0.24f
                                    val s = minScale + (1f - minScale) * p
                                    val startCx = tRect.center.x
                                    val startCy = tRect.center.y
                                    val endCx = size.width * 0.5f
                                    val endCy = size.height * 0.5f
                                    translationX = (startCx - endCx) * (1f - p)
                                    translationY = (startCy - endCy) * (1f - p)
                                    scaleX = s
                                    scaleY = s
                                    alpha = if (prefersReducedMotion) p else (p / 0.22f).coerceIn(0f, 1f)
                                    shape = playerExpandShape
                                    clip = p < 0.999f
                                }
                                .drawWithContent {
                                    if (expandProgressProvider() > 0.001f) drawContent()
                                }
                                .then(if (!isPlayerOverlayVisible) Modifier.clearAndSetSemantics {} else Modifier)
                        )
                    }
                }
                }

                // Global overlays (status pill, 3-dot context menus, Add to Playlist, YT Login, Portal sheets) rendered above BackdropSource
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .zIndex(24f)
                ) {
                    CompositionLocalProvider(LocalNivakOverlayPortal provides null) {
                    NivakOverlayPortalHost(overlayPortal)
                    NivakFloatingPopupPill(
                        message = playbackState.statusMessage,
                        accentColor = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .stableStatusBarsPadding()
                            .padding(top = 6.dp)
                    )

                    songForOptionsMenu?.let { song ->
                        val optionsActions = remember(song) {
                            buildList {
                                add(
                                    ContextMenuAction(
                                        label = "Play next",
                                        icon = Icons.AutoMirrored.Rounded.PlaylistPlay,
                                        onClick = { mainViewModel.playNext(song) }
                                    )
                                )
                                add(
                                    ContextMenuAction(
                                        label = "Add to queue",
                                        icon = Icons.AutoMirrored.Rounded.QueueMusic,
                                        onClick = { mainViewModel.addToQueue(song) }
                                    )
                                )
                                add(
                                    ContextMenuAction(
                                        label = "Add to playlist",
                                        icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                                        dividerBefore = true,
                                        onClick = { mainViewModel.openAddToPlaylistSheet(song) }
                                    )
                                )
                                if (song.artist.isNotBlank()) {
                                    add(
                                        ContextMenuAction(
                                            label = "View artist",
                                            icon = Icons.Rounded.Person,
                                            onClick = { openArtistUniversal(song.artist, song.id < 0L) }
                                        )
                                    )
                                }
                                if (song.album.isNotBlank()) {
                                    add(
                                        ContextMenuAction(
                                            label = "View album",
                                            icon = Icons.Rounded.Album,
                                            onClick = {
                                                openAlbumUniversal(
                                                    song.album,
                                                    song.albumArtist.ifBlank { song.artist },
                                                    song.takeIf { it.id > 0L }
                                                )
                                            }
                                        )
                                    )
                                }
                                add(
                                    ContextMenuAction(
                                        label = if (song.isLiked) "Remove from Liked" else "Like song",
                                        icon = if (song.isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                        dividerBefore = true,
                                        onClick = { mainViewModel.toggleLike(song.id) }
                                    )
                                )
                                add(
                                    ContextMenuAction(
                                        label = if (song.isPinned) "Unpin from Speed Dial" else "Pin to Speed Dial",
                                        icon = Icons.Rounded.PushPin,
                                        onClick = { mainViewModel.togglePin(song.id) }
                                    )
                                )
                                add(
                                    ContextMenuAction(
                                        label = "Song info",
                                        icon = Icons.Rounded.Info,
                                        dividerBefore = true,
                                        onClick = { mainViewModel.openSongInfo(song) }
                                    )
                                )
                            }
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
                            editableYtPlaylists = editableYtPlaylists,
                            syncedPlaylistIds = syncedLocalPlaylistIds,
                            ytSignedIn = ytSession.isSignedIn,
                            onDismiss = mainViewModel::dismissAddToPlaylistSheet,
                            onAddToPlaylist = { playlistId -> mainViewModel.addSongToPlaylist(playlistId, song.id) },
                            onAddToYtPlaylist = { ytPl -> mainViewModel.addSongToYtPlaylist(ytPl, song) },
                            onCreateNewPlaylist = { name, coverUri, syncYt, privacy ->
                                mainViewModel.createPlaylistAndAddSong(
                                    name = name,
                                    coverUri = coverUri,
                                    songId = song.id,
                                    syncWithYtMusic = syncYt,
                                    privacy = privacy,
                                    onYtSyncedCreated = { addonViewModel.refreshYtMusicAccountAndFeed() }
                                )
                            }
                        )
                    }

                    ytMenuSong?.let { item ->
                        androidx.activity.compose.BackHandler { addonViewModel.dismissYtSongMenu() }
                        NivakContextMenu(
                            expanded = true,
                            onDismiss = addonViewModel::dismissYtSongMenu,
                            title = item.title,
                            actions = buildList {
                                add(
                                    ContextMenuAction("Play next", Icons.AutoMirrored.Rounded.PlaylistPlay) {
                                        addonViewModel.playNextYtItem(item)
                                    }
                                )
                                add(
                                    ContextMenuAction("Add to queue", Icons.AutoMirrored.Rounded.QueueMusic) {
                                        addonViewModel.addToQueueYtItem(item)
                                    }
                                )
                                add(
                                    ContextMenuAction("Add to playlist", Icons.AutoMirrored.Rounded.PlaylistAdd, dividerBefore = true) {
                                        mainViewModel.openAddToPlaylistSheet(addonViewModel.placeholderSongFor(item))
                                    }
                                )
                                if (item.artist.isNotBlank()) {
                                    add(
                                        ContextMenuAction("View artist", Icons.Rounded.Person) {
                                            addonViewModel.openYtArtistByName(item.artist)
                                        }
                                    )
                                }
                                if (item.album.isNotBlank()) {
                                    add(
                                        ContextMenuAction("View album", Icons.Rounded.Album) {
                                            addonViewModel.openYtAlbumByName(item.album, item.artist)
                                        }
                                    )
                                }
                                add(
                                    ContextMenuAction("Like", Icons.Rounded.FavoriteBorder, dividerBefore = true) {
                                        addonViewModel.toggleLikeYtItem(item)
                                    }
                                )
                                add(
                                    ContextMenuAction("Download", Icons.Rounded.Download) {
                                        addonViewModel.downloadYtItem(item)
                                    }
                                )
                                add(
                                    ContextMenuAction("Share", Icons.Rounded.Share) {
                                        addonViewModel.shareUrl(item.title, "https://music.youtube.com/watch?v=${item.id}")
                                    }
                                )
                            }
                        )
                    }

                    if (showYtLogin) {
                        YtMusicLoginScreen(
                            onCaptured = addonViewModel::onYtSessionCaptured,
                            onClose = addonViewModel::closeYtLogin
                        )
                    }
                    }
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
}

@Composable
private fun CoverFlightOverlayHost(prefersReducedMotion: Boolean) {
    val req = CoverFlightRegistry.activeRequest ?: return
    if (prefersReducedMotion) {
        LaunchedEffect(req.id) { CoverFlightRegistry.activeRequest = null }
        return
    }
    val density = LocalDensity.current
    val anim = remember(req.id) { Animatable(0f) }
    LaunchedEffect(req.id) {
        anim.animateTo(1f, tween(NivakMotion.PageMs, easing = NivakMotion.FluidEasing))
        if (CoverFlightRegistry.activeRequest?.id == req.id) {
            CoverFlightRegistry.activeRequest = null
        }
    }
    val targetW = req.toRect.width.coerceAtLeast(1f)
    val targetH = req.toRect.height.coerceAtLeast(1f)
    AlbumArt(
        artworkUri = req.artworkUri,
        seed = req.seed,
        shape = RoundedCornerShape(14.dp),
        maxSizePx = 384,
        crossfade = false,
        modifier = Modifier
            .size(
                width = with(density) { targetW.toDp() },
                height = with(density) { targetH.toDp() }
            )
            .graphicsLayer {
                val p = anim.value.coerceIn(0f, 1f)
                val sx = req.fromRect.width / targetW
                val sy = req.fromRect.height / targetH
                scaleX = sx + (1f - sx) * p
                scaleY = sy + (1f - sy) * p
                val curCx = req.fromRect.center.x + (req.toRect.center.x - req.fromRect.center.x) * p
                val curCy = req.fromRect.center.y + (req.toRect.center.y - req.fromRect.center.y) * p
                translationX = curCx - targetW * 0.5f
                translationY = curCy - targetH * 0.5f
                alpha = if (p > 0.85f) (1f - p) / 0.15f else 1f
            }
    )
}

@Composable
private fun PersistentTabSlot(
    tabIndex: Int,
    activeTabIndex: Int,
    previousTabIndex: Int,
    prefersReducedMotion: Boolean,
    content: @Composable () -> Unit
) {
    val isActive = tabIndex == activeTabIndex
    val animProgress by animateFloatAsState(
        targetValue = if (isActive) 1f else 0f,
        animationSpec = if (prefersReducedMotion) snap() else NivakMotion.tabTween(),
        label = "tab_slot_$tabIndex"
    )
    val slideDir = if (isActive) {
        if (tabIndex >= previousTabIndex) 1f else -1f
    } else {
        if (tabIndex > activeTabIndex) 1f else -1f
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(if (isActive) 1f else 0f)
            .graphicsLayer {
                alpha = animProgress
                translationX = if (prefersReducedMotion) 0f else (1f - animProgress) * 20.dp.toPx() * slideDir
            }
            .drawWithContent {
                if (animProgress > 0.005f) drawContent()
            }
            .then(
                if (!isActive) {
                    Modifier
                        .clearAndSetSemantics {}
                        .pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    event.changes.forEach { it.consume() }
                                }
                            }
                        }
                } else Modifier
            )
    ) {
        content()
    }
}
