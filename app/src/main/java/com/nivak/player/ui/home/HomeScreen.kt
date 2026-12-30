package com.nivak.player.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.nivak.player.R
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nivak.player.data.ytmusic.YtMusicHomeShelf
import com.nivak.player.data.ytmusic.YtMusicItem
import com.nivak.player.data.ytmusic.YtMusicItemKind
import com.nivak.player.data.ytmusic.YtMusicMood
import com.nivak.player.domain.model.Artist
import com.nivak.player.domain.model.HomeBackgroundStyle
import com.nivak.player.domain.model.Mix
import com.nivak.player.domain.model.Playlist
import com.nivak.player.domain.model.QuickPicksDisplayMode
import com.nivak.player.domain.model.ScanProgress
import com.nivak.player.domain.model.Song
import com.nivak.player.ui.components.AlbumArt
import com.nivak.player.ui.components.AudioQualityBadge
import com.nivak.player.ui.theme.NivakMotion
import com.nivak.player.ui.theme.NivakThemeTokens
import com.nivak.player.ui.theme.appSharedElement
import com.nivak.player.ui.theme.pressableScale
import com.nivak.player.ui.theme.rememberNivakHaptics
import com.nivak.player.util.FormatUtils
import com.nivak.player.util.PermissionUtils

private enum class HomeFilter(val label: String) {
    ALL("All"),
    PINNED("Pinned"),
    RECENT("Recent"),
    LOSSLESS("Lossless")
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    userName: String,
    allSongs: List<Song>,
    speedDial: List<Song>,
    topPicks: List<Song>,
    mixes: List<Mix>,
    favoriteArtists: List<Artist>,
    topAlbums: List<com.nivak.player.domain.model.Album> = emptyList(),
    recentlyPlayed: List<Song>,
    recentlyAdded: List<Song>,
    scanProgress: ScanProgress,
    listState: LazyListState,
    onPlaySong: (Song, List<Song>) -> Unit,
    onSongMore: ((Song) -> Unit)? = null,
    onTogglePin: (Long) -> Unit,
    onDiceClick: () -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenAlbum: (String) -> Unit = {},
    onOpenMix: (Mix) -> Unit,
    onOpenSettings: () -> Unit,
    onRescan: () -> Unit,
    modifier: Modifier = Modifier,
    transitionBlur: Boolean = true,
    showSpeedDial: Boolean = true,
    homeSectionOrder: List<String> = com.nivak.player.domain.model.HomeSectionItem.defaultOrderIds,
    hiddenHomeSections: Set<String> = emptySet(),
    hideRecents: Boolean = false,
    hideVideosFromHome: Boolean = true,
    hideTopPicks: Boolean = false,
    hideFindYourMood: Boolean = false,
    hideCategoryChips: Boolean = false,
    ytSignedIn: Boolean = false,
    ytAvatarUrl: String? = null,
    ytHomeShelves: List<YtMusicHomeShelf> = emptyList(),
    ytMoods: List<YtMusicMood> = emptyList(),
    ytPlaylists: List<YtMusicItem> = emptyList(),
    localPlaylists: List<Playlist> = emptyList(),
    isLoadingHomeFeed: Boolean = false,
    onOpenYtLogin: () -> Unit = {},
    onOpenYtLiked: () -> Unit = {},
    onOpenLiked: () -> Unit = onOpenYtLiked,
    onOpenLocalPlaylist: (Playlist) -> Unit = {},
    onPlayYtItem: (YtMusicItem) -> Unit = {},
    onYtSongLongPress: (YtMusicItem) -> Unit = {},
    onOpenYtMood: (YtMusicMood) -> Unit = {},
    unreadBadgeCount: Int = 0,
    isInListenTogetherRoom: Boolean = false,
    hasListenTogetherUnreadTag: Boolean = false,
    onOpenListenTogether: () -> Unit = {},
    friendsUnreadCount: Int = 0,
    onOpenFriends: () -> Unit = {},
    currentPlayingSongId: Long? = null,
    quickPicksDisplayMode: QuickPicksDisplayMode = QuickPicksDisplayMode.CAROUSEL,
    richCarouselCards: Boolean = true,
    homeBackgroundStyle: HomeBackgroundStyle = HomeBackgroundStyle.PARTICLES,
    homeBackgroundBrightness: Float = 0.55f
) {
    val tokens = NivakThemeTokens.colors
    val context = LocalContext.current
    val hasAudioPerm = PermissionUtils.hasAudioPermission(context)
    val haptics = rememberNivakHaptics()

    var selectedFilter by remember { mutableStateOf(HomeFilter.ALL) }
    androidx.compose.runtime.LaunchedEffect(hideCategoryChips) {
        if (hideCategoryChips) selectedFilter = HomeFilter.ALL
    }
    fun sectionAllowed(id: String): Boolean = id !in hiddenHomeSections
    val filteredYtShelves = remember(
        ytHomeShelves,
        hiddenHomeSections,
        hideRecents,
        hideVideosFromHome,
        hideTopPicks,
        hideFindYourMood,
        homeSectionOrder
    ) {
        val visible = ytHomeShelves.filter { shelf ->
            val t = shelf.title.lowercase()
            if (hideVideosFromHome && (
                    t.contains("video") ||
                        (shelf.items.isNotEmpty() && shelf.items.all {
                            it.kind == YtMusicItemKind.SONG &&
                                it.musicVideoType != null &&
                                it.musicVideoType != com.nivak.player.data.ytmusic.YtMusicClient.MUSIC_VIDEO_TYPE_ATV
                        })
                    )
            ) {
                return@filter false
            }
            if ((hideTopPicks || "TOP_PICKS" in hiddenHomeSections) && (t.contains("top pick") || t.contains("quick pick"))) {
                return@filter false
            }
            if ((hideRecents || "RECENTS" in hiddenHomeSections) && t.contains("recent")) {
                return@filter false
            }
            if ((hideRecents || "LISTEN_AGAIN" in hiddenHomeSections) && t.contains("listen again")) {
                return@filter false
            }
            if ("ALBUMS_SINGLES" in hiddenHomeSections && (t.contains("album") || t.contains("single"))) {
                return@filter false
            }
            if ("SONG_MIXES" in hiddenHomeSections && t.contains("mix")) {
                return@filter false
            }
            if ("COVERS_REMIXES" in hiddenHomeSections && (t.contains("cover") || t.contains("remix"))) {
                return@filter false
            }
            true
        }
        val orderLookup = homeSectionOrder.withIndex().associate { (i, id) -> id to i }
        visible.sortedBy { shelf ->
            val t = shelf.title.lowercase()
            val mappedId = when {
                t.contains("top pick") || t.contains("quick pick") -> "TOP_PICKS"
                t.contains("recent") -> "RECENTS"
                t.contains("mood") -> "FIND_YOUR_MOOD"
                t.contains("album") || t.contains("single") -> "ALBUMS_SINGLES"
                t.contains("mix") -> "SONG_MIXES"
                t.contains("listen again") -> "LISTEN_AGAIN"
                t.contains("cover") || t.contains("remix") -> "COVERS_REMIXES"
                else -> null
            }
            mappedId?.let { orderLookup[it] } ?: Int.MAX_VALUE
        }
    }
    var diceRotationTarget by remember { mutableFloatStateOf(0f) }
    val diceRotation by animateFloatAsState(
        targetValue = diceRotationTarget,
        animationSpec = spring(dampingRatio = 0.58f, stiffness = Spring.StiffnessMediumLow),
        label = "dice_spin"
    )

    val filteredQuickPicks = remember(selectedFilter, topPicks, speedDial, recentlyPlayed, allSongs) {
        when (selectedFilter) {
            HomeFilter.ALL -> (topPicks.ifEmpty { allSongs }).take(5)
            HomeFilter.PINNED -> allSongs.filter { it.isPinned }.ifEmpty { speedDial.filter { it.isPinned } }.take(12)
            HomeFilter.RECENT -> recentlyPlayed.ifEmpty { recentlyAdded }.take(12)
            HomeFilter.LOSSLESS -> allSongs.filter { it.isLossless }.take(12)
        }
    }

    val heroItems = remember(
        filteredQuickPicks,
        filteredYtShelves,
        favoriteArtists,
        topAlbums,
        mixes,
        localPlaylists,
        ytPlaylists,
        currentPlayingSongId,
        richCarouselCards
    ) {
        buildList {
            val ytSongs = filteredYtShelves
                .firstOrNull { s ->
                    val t = s.title.lowercase()
                    t.contains("quick pick") || t.contains("top pick") || s.isSongList
                }
                ?.items
                .orEmpty()
                .filter { it.kind == YtMusicItemKind.SONG }
                .take(4)

            val ytArtists = filteredYtShelves
                .flatMap { it.items }
                .filter { it.kind == YtMusicItemKind.ARTIST }
                .distinctBy { it.id }
                .take(2)

            val ytAlbums = filteredYtShelves
                .flatMap { it.items }
                .filter { it.kind == YtMusicItemKind.ALBUM }
                .distinctBy { it.id }
                .take(2)

            // 1. Top Picks (YT + Local)
            ytSongs.firstOrNull()?.let { ytItem ->
                add(
                    NivakHeroItem.OnlineTrack(
                        item = ytItem,
                        badge = "Discover",
                        isPlaying = false
                    )
                )
            }
            filteredQuickPicks.take(2).forEach { song ->
                add(
                    NivakHeroItem.LocalTrack(
                        song = song,
                        badge = if (song.isLossless) "Lossless Pick" else "Quick Picks",
                        isPlaying = currentPlayingSongId != null && currentPlayingSongId == song.id
                    )
                )
            }

            if (richCarouselCards) {
                // 2. Top Artists
                val addedArtist = favoriteArtists.firstOrNull()
                if (addedArtist != null) {
                    add(NivakHeroItem.ArtistPickItem(addedArtist))
                } else {
                    ytArtists.firstOrNull()?.let { art ->
                        add(
                            NivakHeroItem.OnlineTrack(
                                item = art,
                                badge = "Top Artist",
                                isPlaying = false,
                                seedCoverUrl = art.artworkUrl,
                                isRoundSeed = true
                            )
                        )
                    }
                }

                // 3. Top Playlists (Local & YT)
                localPlaylists.take(2).forEach { pl ->
                    add(NivakHeroItem.PlaylistItem(pl))
                }
                val cleanYtPl = ytPlaylists.filterNot { pl ->
                    val bid = pl.browseId.orEmpty().uppercase()
                    bid == "VLLM" || bid == "LM"
                }
                cleanYtPl.take(2).forEach { ytPl ->
                    add(
                        NivakHeroItem.OnlineTrack(
                            item = ytPl,
                            badge = "From your playlists",
                            isPlaying = false,
                            seedCoverUrl = ytPl.artworkUrl
                        )
                    )
                }

                // 4. Top Albums
                val topAlbum = topAlbums.firstOrNull()
                if (topAlbum != null) {
                    add(NivakHeroItem.AlbumPickItem(topAlbum))
                } else {
                    ytAlbums.firstOrNull()?.let { alb ->
                        add(
                            NivakHeroItem.OnlineTrack(
                                item = alb,
                                badge = "Top Album",
                                isPlaying = false,
                                seedCoverUrl = alb.artworkUrl
                            )
                        )
                    }
                }

                // 5. Additional Top Picks & Mixes
                ytSongs.drop(1).forEach { ytItem ->
                    add(
                        NivakHeroItem.OnlineTrack(
                            item = ytItem,
                            badge = "Quick Picks",
                            isPlaying = false
                        )
                    )
                }
                mixes.take(1).forEach { mix ->
                    add(NivakHeroItem.LocalMixItem(mix))
                }
                favoriteArtists.drop(1).take(1).forEach { art ->
                    add(NivakHeroItem.ArtistPickItem(art))
                }
                topAlbums.drop(1).take(1).forEach { alb ->
                    add(NivakHeroItem.AlbumPickItem(alb))
                }
            }
        }.distinctBy { it.key }.take(12)
    }

    val hasGlobalAmbient = com.nivak.player.ui.theme.LocalHasGlobalAmbientBg.current
    val isHeroBleedMode = !isLoadingHomeFeed &&
        !(allSongs.isEmpty() && ytHomeShelves.isEmpty() && ytPlaylists.isEmpty() && ytMoods.isEmpty()) &&
        selectedFilter == HomeFilter.ALL &&
        heroItems.isNotEmpty() &&
        !hideTopPicks &&
        sectionAllowed("TOP_PICKS") &&
        quickPicksDisplayMode == QuickPicksDisplayMode.CAROUSEL

    val headerOverHero = isHeroBleedMode &&
        listState.firstVisibleItemIndex == 0 &&
        listState.firstVisibleItemScrollOffset < 220

    val headerBgAlpha by animateFloatAsState(
        targetValue = if (headerOverHero) 0f else 0.86f,
        animationSpec = tween(220),
        label = "home_header_bg_alpha"
    )
    val headerIconTint by animateColorAsState(
        targetValue = if (headerOverHero) Color.White else tokens.textPrimary,
        animationSpec = tween(200),
        label = "home_header_fg"
    )
    val headerCircleBg by animateColorAsState(
        targetValue = if (headerOverHero) Color.Black.copy(alpha = 0.34f) else tokens.iconCircleBg,
        animationSpec = tween(200),
        label = "home_header_circle"
    )

    val allCoverPool = remember(filteredYtShelves, allSongs) {
        (filteredYtShelves.flatMap { s -> s.items.mapNotNull { it.artworkUrl } } +
            allSongs.mapNotNull { it.artworkUri }).distinct().take(24)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(if (hasGlobalAmbient) Color.Transparent else tokens.background)
    ) {
        if (!hasGlobalAmbient) {
            HomeScreenBackground(
                style = homeBackgroundStyle,
                brightness = homeBackgroundBrightness,
                modifier = Modifier.matchParentSize()
            )
        }

        // Main Feed Content (full bleed underneath the floating top bar)
        Box(modifier = Modifier.fillMaxSize()) {
            // Empty / loading / permission state (still show YT Music online shelves, mixes & playlists if available!)
            if (allSongs.isEmpty() && ytHomeShelves.isEmpty() && ytPlaylists.isEmpty() && ytMoods.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .padding(top = 72.dp)
                ) {
                    if (isLoadingHomeFeed) {
                        HomeFeedLoadingPlaceholders()
                    } else {
                        EmptyLibraryCard(
                            hasPermission = hasAudioPerm,
                            isScanning = scanProgress.isScanning,
                            onAction = {
                                if (hasAudioPerm) onRescan() else PermissionUtils.openAppSettings(context)
                            }
                        )
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 0.dp, bottom = 156.dp)
                ) {
                    if (!isHeroBleedMode) {
                        item(key = "home_top_header_spacer") {
                            Spacer(
                                modifier = Modifier
                                    .statusBarsPadding()
                                    .height(66.dp)
                            )
                        }
                    }

        if (selectedFilter == HomeFilter.ALL &&
            heroItems.isNotEmpty() &&
            !hideTopPicks &&
            sectionAllowed("TOP_PICKS") &&
            quickPicksDisplayMode != QuickPicksDisplayMode.LIST
        ) {
            item(key = "home_hero_carousel") {
                when (quickPicksDisplayMode) {
                    QuickPicksDisplayMode.CAROUSEL -> {
                        NivakHeroCarousel(
                            items = heroItems,
                            richCards = richCarouselCards,
                            enableTransitionBlur = transitionBlur,
                            onItemClick = { hero ->
                                when (hero) {
                                    is NivakHeroItem.LocalTrack -> onPlaySong(hero.song, filteredQuickPicks.ifEmpty { allSongs })
                                    is NivakHeroItem.OnlineTrack -> onPlayYtItem(hero.item)
                                    is NivakHeroItem.ArtistPickItem -> onOpenArtist(hero.artist.name)
                                    is NivakHeroItem.AlbumPickItem -> onOpenAlbum(hero.album.key)
                                    is NivakHeroItem.LocalMixItem -> onOpenMix(hero.mix)
                                    is NivakHeroItem.PlaylistItem -> onOpenLocalPlaylist(hero.playlist)
                                }
                            },
                            onItemLongClick = { hero ->
                                when (hero) {
                                    is NivakHeroItem.LocalTrack -> onSongMore?.invoke(hero.song)
                                    is NivakHeroItem.OnlineTrack -> onYtSongLongPress(hero.item)
                                    else -> Unit
                                }
                            }
                        )
                    }
                    QuickPicksDisplayMode.CARD -> {
                        SectionHeader(
                            title = "Quick Picks",
                            subtitle = "Curated for you",
                            modifier = Modifier.padding(top = 6.dp)
                        )
                        NivakQuickPicksCardRow(
                            items = heroItems,
                            onItemClick = { hero ->
                                when (hero) {
                                    is NivakHeroItem.LocalTrack -> onPlaySong(hero.song, filteredQuickPicks.ifEmpty { allSongs })
                                    is NivakHeroItem.OnlineTrack -> onPlayYtItem(hero.item)
                                    is NivakHeroItem.ArtistPickItem -> onOpenArtist(hero.artist.name)
                                    is NivakHeroItem.AlbumPickItem -> onOpenAlbum(hero.album.key)
                                    is NivakHeroItem.LocalMixItem -> onOpenMix(hero.mix)
                                    is NivakHeroItem.PlaylistItem -> onOpenLocalPlaylist(hero.playlist)
                                }
                            },
                            onItemLongClick = { hero ->
                                when (hero) {
                                    is NivakHeroItem.LocalTrack -> onSongMore?.invoke(hero.song)
                                    is NivakHeroItem.OnlineTrack -> onYtSongLongPress(hero.item)
                                    else -> Unit
                                }
                            }
                        )
                    }
                    QuickPicksDisplayMode.LIST -> Unit
                }
            }
        }

        // Category pills directly beneath Hero Carousel (or under header when not in hero bleed mode)
        if (!hideCategoryChips) {
            item(key = "home_filter_chips") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(HomeFilter.entries, key = { it.name }) { filter ->
                        val isSelected = selectedFilter == filter
                        val bg by animateColorAsState(
                            targetValue = if (isSelected) tokens.chipActiveBg else tokens.chipInactiveBg,
                            animationSpec = tween(200),
                            label = "home_chip_bg"
                        )
                        val fg by animateColorAsState(
                            targetValue = if (isSelected) tokens.chipActiveFg else tokens.chipInactiveFg,
                            animationSpec = tween(200),
                            label = "home_chip_fg"
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(bg)
                                .border(
                                    width = 0.75.dp,
                                    color = if (isSelected) Color.Transparent else tokens.divider,
                                    shape = RoundedCornerShape(999.dp)
                                )
                                .pressableScale(pressedScale = 0.92f)
                                .clickable { selectedFilter = filter }
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = filter.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = fg,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // 3-row Speed Dial with a prominent, easily reachable Random Song dial in the exact center
        if (showSpeedDial && selectedFilter == HomeFilter.ALL && speedDial.isNotEmpty()) {
            item(key = "speed_dial_section") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 18.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Speed Dial",
                            style = MaterialTheme.typography.titleLarge,
                            color = tokens.textPrimary
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    val dialSongs = speedDial.take(8)
                    val row0 = dialSongs.take(3)
                    val row1Left = dialSongs.getOrNull(3)
                    val row1Right = dialSongs.getOrNull(4)
                    val row2 = dialSongs.drop(5).take(3)

                    Column(
                        modifier = Modifier.padding(horizontal = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Row 1
                        if (row0.isNotEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                row0.forEach { song ->
                                    MinimalSpeedDialTile(
                                        song = song,
                                        modifier = Modifier.weight(1f),
                                        onClick = { onPlaySong(song, speedDial) },
                                        onLongClick = {
                                            haptics.longPress()
                                            onTogglePin(song.id)
                                        }
                                    )
                                }
                                repeat(3 - row0.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }

                        // Row 2 — Random Song Dial right in the center!
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (row1Left != null) {
                                MinimalSpeedDialTile(
                                    song = row1Left,
                                    modifier = Modifier.weight(1f),
                                    onClick = { onPlaySong(row1Left, speedDial) },
                                    onLongClick = {
                                        haptics.longPress()
                                        onTogglePin(row1Left.id)
                                    }
                                )
                            } else {
                                Spacer(modifier = Modifier.weight(1f))
                            }

                            RandomSpeedDialTile(
                                rotation = diceRotation,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    haptics.tick()
                                    diceRotationTarget += 360f
                                    onDiceClick()
                                }
                            )

                            if (row1Right != null) {
                                MinimalSpeedDialTile(
                                    song = row1Right,
                                    modifier = Modifier.weight(1f),
                                    onClick = { onPlaySong(row1Right, speedDial) },
                                    onLongClick = {
                                        haptics.longPress()
                                        onTogglePin(row1Right.id)
                                    }
                                )
                            } else {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }

                        // Row 3
                        if (row2.isNotEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                row2.forEach { song ->
                                    MinimalSpeedDialTile(
                                        song = song,
                                        modifier = Modifier.weight(1f),
                                        onClick = { onPlaySong(song, speedDial) },
                                        onLongClick = {
                                            haptics.longPress()
                                            onTogglePin(song.id)
                                        }
                                    )
                                }
                                repeat(3 - row2.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }

        // YouTube Music Home Shelves (with Yuma-style "From the community" 3D card carousel!)
        if (selectedFilter == HomeFilter.ALL) {
            if (filteredYtShelves.isNotEmpty()) {
                filteredYtShelves.forEachIndexed { shelfIdx, shelf ->
                    val isCommunityShelf = shelf.title.contains("community", ignoreCase = true)
                    if (isCommunityShelf && shelf.items.isNotEmpty()) {
                        item(key = "yt_community_carousel_$shelfIdx") {
                            NivakCommunitySection(
                                title = shelf.title,
                                items = shelf.items,
                                allCoverPool = allCoverPool,
                                onOpenItem = onPlayYtItem,
                                onLongPressItem = onYtSongLongPress
                            )
                        }
                    } else {
                        item(key = "yt_shelf_hdr_$shelfIdx") {
                            SectionHeader(
                                title = shelf.title,
                                modifier = Modifier.padding(top = 24.dp)
                            )
                        }
                    }
                    if (!isCommunityShelf && shelf.isSongList && shelf.items.size >= 3) {
                        val columns = shelf.items.chunked(4)
                        item(key = "yt_shelf_cols_$shelfIdx") {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 20.dp),
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                items(columns.size, key = { "yt_col_${shelfIdx}_$it" }) { colIdx ->
                                    Column(
                                        modifier = Modifier.width(304.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        columns[colIdx].forEach { item ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .combinedClickable(
                                                        onClick = { onPlayYtItem(item) },
                                                        onLongClick = {
                                                            haptics.longPress()
                                                            onYtSongLongPress(item)
                                                        }
                                                    )
                                                    .padding(vertical = 2.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                AlbumArt(
                                                    artworkUri = item.artworkUrl,
                                                    seed = item.title,
                                                    shape = RoundedCornerShape(9.dp),
                                                    maxSizePx = 192,
                                                    modifier = Modifier.size(50.dp)
                                                )
                                                Spacer(modifier = Modifier.width(12.dp))
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = item.title,
                                                        style = MaterialTheme.typography.titleSmall,
                                                        color = tokens.textPrimary,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        text = cleanHomeSongArtist(item),
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = tokens.textMuted,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else if (!isCommunityShelf) {
                        item(key = "yt_shelf_row_$shelfIdx") {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 20.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(shelf.items, key = { "yts_${shelfIdx}_${it.kind}_${it.id}" }) { item ->
                                    Column(
                                        modifier = Modifier
                                            .width(142.dp)
                                            .pressableScale(pressedScale = 0.94f)
                                            .clickable { onPlayYtItem(item) }
                                    ) {
                                        AlbumArt(
                                            artworkUri = item.artworkUrl,
                                            seed = item.title,
                                            shape = if (item.kind == YtMusicItemKind.ARTIST) CircleShape else RoundedCornerShape(14.dp),
                                            modifier = Modifier.fillMaxWidth().aspectRatio(1f)
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = item.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = tokens.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = item.subtitle.ifBlank { item.artist },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = tokens.textMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (shelfIdx == 0 && ytMoods.isNotEmpty() && !hideFindYourMood && sectionAllowed("FIND_YOUR_MOOD")) {
                        item(key = "find_your_mood_hdr") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Find Your Mood",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = tokens.textPrimary
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.Rounded.ChevronRight,
                                    contentDescription = null,
                                    tint = tokens.textSecondary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        item(key = "find_your_mood_row") {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 20.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(ytMoods, key = { "mood_${it.title}" }) { mood ->
                                    val base = Color(mood.colorHex)
                                    Column(
                                        modifier = Modifier
                                            .width(126.dp)
                                            .pressableScale(pressedScale = 0.94f)
                                            .clickable { onOpenYtMood(mood) }
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .aspectRatio(1f)
                                                .clip(RoundedCornerShape(16.dp))
                                                .background(
                                                    Brush.linearGradient(
                                                        listOf(base, base.copy(alpha = 0.72f))
                                                    )
                                                ),
                                            contentAlignment = Alignment.BottomStart
                                        ) {
                                            if (!mood.artworkUrl.isNullOrBlank()) {
                                                AlbumArt(
                                                    artworkUri = mood.artworkUrl,
                                                    seed = mood.title,
                                                    shape = RoundedCornerShape(16.dp),
                                                    maxSizePx = 256,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .background(
                                                            Brush.verticalGradient(
                                                                listOf(
                                                                    base.copy(alpha = 0.22f),
                                                                    Color.Black.copy(alpha = 0.74f)
                                                                )
                                                            )
                                                        )
                                                )
                                            }
                                            Text(
                                                text = mood.title,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White,
                                                maxLines = 2,
                                                modifier = Modifier.padding(12.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else if (ytMoods.isNotEmpty() && !hideFindYourMood && sectionAllowed("FIND_YOUR_MOOD")) {
                item(key = "find_your_mood_hdr_fallback") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Find Your Mood",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = tokens.textPrimary
                        )
                    }
                }
                item(key = "find_your_mood_row_fallback") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(ytMoods, key = { "mood_fb_${it.title}" }) { mood ->
                            val base = Color(mood.colorHex)
                            Column(
                                modifier = Modifier
                                    .width(126.dp)
                                    .pressableScale(pressedScale = 0.94f)
                                    .clickable { onOpenYtMood(mood) }
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(1f)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(Brush.linearGradient(listOf(base, base.copy(alpha = 0.72f)))),
                                    contentAlignment = Alignment.BottomStart
                                ) {
                                    if (!mood.artworkUrl.isNullOrBlank()) {
                                        AlbumArt(
                                            artworkUri = mood.artworkUrl,
                                            seed = mood.title,
                                            shape = RoundedCornerShape(16.dp),
                                            maxSizePx = 256,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(
                                                    Brush.verticalGradient(
                                                        listOf(
                                                            base.copy(alpha = 0.22f),
                                                            Color.Black.copy(alpha = 0.74f)
                                                        )
                                                    )
                                                )
                                        )
                                    }
                                    Text(
                                        text = mood.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        maxLines = 2,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Local & Downloaded Quick Picks section (still respects filter chips Pinned / Recent / Lossless)
        val showLocalQuickPicks = (allSongs.isNotEmpty() || selectedFilter != HomeFilter.ALL) &&
            (selectedFilter != HomeFilter.ALL || (!hideTopPicks && sectionAllowed("TOP_PICKS")))
        if (showLocalQuickPicks) {
            item(key = "quick_picks_header") {
                val sectionTitle = when (selectedFilter) {
                    HomeFilter.ALL -> "Quick Picks"
                    HomeFilter.PINNED -> "Pinned Tracks"
                    HomeFilter.RECENT -> "Recently Played"
                    HomeFilter.LOSSLESS -> "Lossless Library"
                }
                val sectionSub = when (selectedFilter) {
                    HomeFilter.ALL -> "From your local & downloaded library"
                    HomeFilter.PINNED -> "Long-press Speed Dial items to pin"
                    HomeFilter.RECENT -> "Jump back into your rotation"
                    HomeFilter.LOSSLESS -> "Bit-perfect audio files"
                }
                SectionHeader(
                    title = sectionTitle,
                    subtitle = sectionSub,
                    modifier = Modifier.padding(top = 24.dp)
                )
            }

            if (filteredQuickPicks.isEmpty()) {
                item(key = "quick_picks_empty") {
                    Text(
                        text = when (selectedFilter) {
                            HomeFilter.PINNED -> "No pinned tracks yet. Long-press any Speed Dial tile to pin it."
                            HomeFilter.LOSSLESS -> "No FLAC, ALAC, or WAV files found in your library."
                            else -> "Play a few tracks to see personalized picks here."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textMuted,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp)
                    )
                }
            } else {
                items(filteredQuickPicks, key = { "qp_${selectedFilter.name}_${it.id}" }) { song ->
                    QuickPickRow(
                        song = song,
                        onClick = { onPlaySong(song, filteredQuickPicks) },
                        onLongClick = onSongMore?.let { handler -> { haptics.tick(); handler(song) } },
                        modifier = Modifier.animateItem()
                    )
                }
            }
        }

        if (selectedFilter == HomeFilter.ALL) {
            // Listen Again (Recently Played)
            if (recentlyPlayed.isNotEmpty() && !hideRecents && sectionAllowed("LISTEN_AGAIN")) {
                item(key = "recent_played_title") {
                    SectionHeader(
                        title = "Listen Again",
                        subtitle = "Rediscover your favorites",
                        modifier = Modifier.padding(top = 24.dp)
                    )
                }
                item(key = "recent_played_row") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        items(recentlyPlayed, key = { "rp_${it.id}" }) { song ->
                            EditorialSongCard(
                                song = song,
                                onClick = { onPlaySong(song, recentlyPlayed) },
                                onLongClick = onSongMore?.let { handler -> { haptics.tick(); handler(song) } }
                            )
                        }
                    }
                }
            }

            // Mixes for You
            if (mixes.isNotEmpty() && sectionAllowed("SONG_MIXES")) {
                item(key = "mixes_title") {
                    SectionHeader(
                        title = "Your Mixes",
                        modifier = Modifier.padding(top = 24.dp)
                    )
                }
                item(key = "mixes_row") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        items(mixes, key = { it.id }) { mix ->
                            MinimalMixCard(mix = mix, onClick = { onOpenMix(mix) })
                        }
                    }
                }
            }

            // Favorite Artists
            if (favoriteArtists.isNotEmpty()) {
                item(key = "artists_title") {
                    SectionHeader(
                        title = "Artists",
                        modifier = Modifier.padding(top = 24.dp)
                    )
                }
                item(key = "artists_row") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        items(favoriteArtists, key = { "fav_artist_${it.name.lowercase()}" }) { artist ->
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .width(82.dp)
                                    .pressableScale(pressedScale = 0.93f)
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null
                                    ) { onOpenArtist(artist.name) }
                            ) {
                                AlbumArt(
                                    artworkUri = artist.artworkUri,
                                    seed = artist.name,
                                    shape = CircleShape,
                                    iconSize = 28.dp,
                                    modifier = Modifier.size(76.dp)
                                )
                                Spacer(modifier = Modifier.height(7.dp))
                                Text(
                                    text = artist.name,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = tokens.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }

            // Recently Added
            if (recentlyAdded.isNotEmpty() && !hideRecents && sectionAllowed("RECENTS")) {
                item(key = "recent_added_title") {
                    SectionHeader(
                        title = "Recently Added",
                        modifier = Modifier.padding(top = 24.dp)
                    )
                }
                item(key = "recent_added_row") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        items(recentlyAdded, key = { "ra_${it.id}" }) { song ->
                            EditorialSongCard(
                                song = song,
                                onClick = { onPlaySong(song, recentlyAdded) },
                                onLongClick = onSongMore?.let { handler -> { haptics.tick(); handler(song) } }
                            )
                        }
                    }
                }
            }
            }
        }
        } // end feed Box

        // Floating Header (sits cleanly over the top edge-to-edge Hero or fades in background when scrolled)
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .background(
                    if (headerBgAlpha > 0.01f) {
                        tokens.background.copy(alpha = headerBgAlpha)
                    } else {
                        Color.Transparent
                    }
                )
                .statusBarsPadding()
                .padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier.size(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_nivak_foreground),
                            contentDescription = "Nivak Logo",
                            contentScale = ContentScale.Fit,
                            colorFilter = ColorFilter.tint(headerIconTint),
                            modifier = Modifier
                                .size(32.dp)
                                .graphicsLayer {
                                    scaleX = 1.7f
                                    scaleY = 1.7f
                                }
                        )
                    }
                    Text(
                        text = "Nivak",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = headerIconTint,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (scanProgress.isScanning) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Scanning… ${scanProgress.scanned}/${scanProgress.total}",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (headerOverHero) Color.White.copy(alpha = 0.78f) else tokens.textMuted
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Listen Together button next to Profile (shows dot when inside a room)
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(headerCircleBg)
                        .pressableScale(pressedScale = 0.88f)
                        .clickable(onClick = onOpenListenTogether),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Headphones,
                        contentDescription = "Listen Together",
                        tint = if (isInListenTogetherRoom) tokens.accent else headerIconTint,
                        modifier = Modifier.size(21.dp)
                    )
                    if (hasListenTogetherUnreadTag || isInListenTogetherRoom) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 4.dp, end = 4.dp)
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(
                                    if (hasListenTogetherUnreadTag) Color(0xFFFF4D6D) else tokens.accent
                                )
                        )
                    }
                }

                // Friends list button next to Listen Together & Profile
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(headerCircleBg)
                        .pressableScale(pressedScale = 0.88f)
                        .clickable(onClick = onOpenFriends),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.People,
                        contentDescription = "Friends",
                        tint = headerIconTint,
                        modifier = Modifier.size(21.dp)
                    )
                    if (friendsUnreadCount > 0) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 4.dp, end = 4.dp)
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFFF4D6D))
                        )
                    }
                }

                // Profile avatar opens Settings (with unread badge indicator if present)
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(if (ytSignedIn) Color.Transparent else headerCircleBg)
                        .pressableScale(pressedScale = 0.88f)
                        .clickable(onClick = onOpenSettings),
                    contentAlignment = Alignment.Center
                ) {
                    if (ytSignedIn && !ytAvatarUrl.isNullOrBlank()) {
                        AlbumArt(
                            artworkUri = ytAvatarUrl,
                            seed = "YT",
                            shape = CircleShape,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.AccountCircle,
                            contentDescription = "Profile & Settings",
                            tint = if (ytSignedIn) tokens.accent else headerIconTint,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    if (unreadBadgeCount > 0) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 3.dp, end = 3.dp)
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFEF4444))
                        )
                    }
                }
            }
        }
    }
}
}

@Composable
private fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null
) {
    val tokens = NivakThemeTokens.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            color = tokens.textPrimary
        )
        if (!subtitle.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = tokens.textMuted
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MinimalSpeedDialTile(
    song: Song,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = NivakThemeTokens.colors
    Column(
        modifier = modifier
            .pressableScale(pressedScale = 0.93f)
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(14.dp))
        ) {
            AlbumArt(
                artworkUri = song.artworkUri,
                seed = "${song.title}-${song.artist}",
                shape = RoundedCornerShape(14.dp),
                iconSize = 26.dp,
                modifier = Modifier.fillMaxSize()
            )
            if (song.isPinned) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PushPin,
                        contentDescription = "Pinned",
                        tint = Color.White,
                        modifier = Modifier.size(11.dp)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(5.dp))
        Text(
            text = song.title,
            style = MaterialTheme.typography.labelLarge,
            color = tokens.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun RandomSpeedDialTile(
    rotation: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = NivakThemeTokens.colors
    Column(
        modifier = modifier
            .pressableScale(pressedScale = 0.92f)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            ),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(16.dp))
                .background(
                    Brush.linearGradient(
                        listOf(
                            tokens.accent,
                            tokens.accent.copy(alpha = if (tokens.isDark) 0.62f else 0.78f)
                        )
                    )
                )
                .border(
                    width = 1.dp,
                    color = Color.White.copy(alpha = if (tokens.isDark) 0.24f else 0.36f),
                    shape = RoundedCornerShape(16.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Casino,
                contentDescription = "Play random song",
                tint = tokens.onAccent,
                modifier = Modifier
                    .size(36.dp)
                    .rotate(rotation)
            )
        }
        Spacer(modifier = Modifier.height(5.dp))
        Text(
            text = "Random",
            style = MaterialTheme.typography.labelLarge,
            color = tokens.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun QuickPickRow(
    song: Song,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val tokens = NivakThemeTokens.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .pressableScale(pressedScale = 0.97f)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(horizontal = 20.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AlbumArt(
            artworkUri = song.artworkUri,
            seed = "${song.title}-${song.artist}",
            shape = RoundedCornerShape(10.dp),
            iconSize = 20.dp,
            maxSizePx = 192,
            modifier = Modifier.size(50.dp)
        )
        Spacer(modifier = Modifier.width(13.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = song.title,
                style = MaterialTheme.typography.titleSmall,
                color = tokens.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = song.artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EditorialSongCard(
    song: Song,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null
) {
    val tokens = NivakThemeTokens.colors
    Column(
        modifier = Modifier
            .width(132.dp)
            .pressableScale(pressedScale = 0.94f)
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        AlbumArt(
            artworkUri = song.artworkUri,
            seed = "${song.title}-${song.artist}",
            shape = RoundedCornerShape(14.dp),
            iconSize = 34.dp,
            modifier = Modifier.size(132.dp)
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = song.title,
            style = MaterialTheme.typography.titleSmall,
            color = tokens.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = song.artist,
            style = MaterialTheme.typography.bodySmall,
            color = tokens.textMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun MinimalMixCard(
    mix: Mix,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .width(156.dp)
            .height(164.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(
                Brush.linearGradient(
                    listOf(Color(mix.accentHex).copy(alpha = 0.92f), Color(0xFF0E0E13))
                )
            )
            .pressableScale(pressedScale = 0.94f)
            .clickable(onClick = onClick)
    ) {
        AlbumArt(
            artworkUri = mix.artworkUri,
            seed = mix.title,
            shape = RoundedCornerShape(10.dp),
            iconSize = 22.dp,
            maxSizePx = 220,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(12.dp)
                .size(60.dp)
                .appSharedElement("cover_mix_${mix.id}")
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(14.dp)
        ) {
            Text(
                text = mix.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = mix.subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.72f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun HomeFeedLoadingPlaceholders() {
    val tokens = NivakThemeTokens.colors
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Box(
            modifier = Modifier
                .width(150.dp)
                .height(22.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(tokens.surfaceElevated)
        )
        repeat(4) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(50.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(tokens.surfaceElevated)
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.62f)
                            .height(14.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(tokens.surfaceElevated)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.42f)
                            .height(11.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(tokens.surfaceHighest)
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .padding(top = 6.dp)
                .width(136.dp)
                .height(20.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(tokens.surfaceElevated)
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            repeat(3) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(16.dp))
                            .background(tokens.surfaceElevated)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.75f)
                            .height(12.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(tokens.surfaceElevated)
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyLibraryCard(
    hasPermission: Boolean,
    isScanning: Boolean,
    onAction: () -> Unit
) {
    val tokens = NivakThemeTokens.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 28.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(tokens.surfaceElevated)
            .border(0.75.dp, tokens.divider, RoundedCornerShape(24.dp))
            .padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = Icons.Rounded.LibraryMusic,
            contentDescription = null,
            tint = tokens.accent,
            modifier = Modifier.size(44.dp)
        )
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = if (hasPermission) "No music found yet" else "Audio permission needed",
            style = MaterialTheme.typography.titleLarge,
            color = tokens.textPrimary,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = if (hasPermission) {
                "Add FLAC, ALAC, WAV, Opus, MP3, M4A, or OGG files to your device and tap Scan."
            } else {
                "Grant audio access in app settings so Nivak can discover your local music."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = tokens.textSecondary,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(18.dp))
        Button(
            onClick = onAction,
            enabled = !isScanning,
            shape = RoundedCornerShape(999.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = tokens.primaryButtonBg,
                contentColor = tokens.primaryButtonFg
            )
        ) {
            Text(if (isScanning) "Scanning…" else if (hasPermission) "Scan Library" else "Open Settings")
        }
    }
}

private fun cleanHomeSongArtist(item: YtMusicItem): String {
    val rawArtist = item.artist.trim()
    val fromSub = item.subtitle
        .split(" • ")
        .map { it.trim() }
        .filterNot { part ->
            part.equals("Song", true) ||
                part.equals("Video", true) ||
                part.equals("Album", true) ||
                part.equals("Single", true) ||
                part.equals("EP", true) ||
                part.contains("views", true) ||
                part.contains("plays", true) ||
                part.contains(":") ||
                part.matches(Regex("""\d{4}"""))
        }
        .firstOrNull()
        .orEmpty()
    val picked = when {
        rawArtist.isNotBlank() && !rawArtist.equals("Unknown Artist", true) &&
            !rawArtist.contains("views", true) && !rawArtist.contains("plays", true) -> rawArtist
        fromSub.isNotBlank() -> fromSub
        else -> item.subtitle.substringBefore(" • ").trim()
    }
    return picked.ifBlank { "Artist" }
}
