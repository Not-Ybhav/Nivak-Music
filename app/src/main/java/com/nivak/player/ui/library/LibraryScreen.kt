package com.nivak.player.ui.library

import android.app.Activity
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOff
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayCircleFilled
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nivak.player.data.spotify.ImportLanguagePreference
import com.nivak.player.data.spotify.SpotifyTrackItem
import com.nivak.player.data.spotify.YtPlaylistPrivacy
import com.nivak.player.data.stats.ListeningStatsSummary
import com.nivak.player.domain.model.FolderItem
import com.nivak.player.domain.model.Song
import com.nivak.player.ui.stats.LibraryListeningStatsCarousel
import com.nivak.player.ui.stats.StatsJumpSection
import kotlinx.coroutines.launch
import com.nivak.player.ui.components.AlbumArt
import com.nivak.player.ui.components.ContextMenuAction
import com.nivak.player.ui.components.CreatePlaylistDialog
import com.nivak.player.ui.components.GlassOverlayCard
import com.nivak.player.ui.components.NivakContextMenu
import com.nivak.player.ui.components.NivakModernIcons
import com.nivak.player.ui.theme.NivakMotion
import com.nivak.player.ui.theme.NivakThemeTokens
import com.nivak.player.ui.theme.obsidianGlass
import com.nivak.player.ui.theme.pressableScale
import com.nivak.player.ui.theme.rememberNivakHaptics

/**
 * Redesigned Library screen:
 *  - Top "Online | Local" pill switch styled cleanly after the Library / Downloads pill reference
 *  - Strict 1..6 section order (Liked Songs -> Downloads -> Nivak Playlists -> YT Music Playlists -> Spotify Playlists -> Albums -> Artists), hiding empty sections
 *  - 6 rounded cards per section row + "Show more" opposite title
 *  - Dedicated "Show more" screen with search bar, sort selector, and List/Grid switch
 *  - Preserved scroll positions, cached offline/online data, and smooth transitions
 */
@Composable
fun LibraryScreen(
    sectionsState: LibrarySectionsUiState,
    selectedMode: LibraryMode,
    detailSection: LibrarySectionType?,
    detailSort: LibraryDetailSort,
    detailLayout: LibraryViewLayout,
    detailQuery: String,
    allFolders: List<FolderItem>,
    isScanning: Boolean = false,
    onlineListState: LazyListState,
    onSelectMode: (LibraryMode) -> Unit,
    onOpenDetailSection: (LibrarySectionType) -> Unit,
    onCloseDetailSection: () -> Unit,
    onSelectDetailSort: (LibraryDetailSort) -> Unit,
    onToggleDetailLayout: () -> Unit,
    onDetailQueryChange: (String) -> Unit,
    onCreatePlaylist: (name: String, coverUri: String?, syncWithYtMusic: Boolean, privacy: YtPlaylistPrivacy) -> Unit,
    onDeletePlaylist: (playlistId: Long, deleteOnYtMusic: Boolean) -> Unit,
    onDeletePlaylistCard: (card: LibraryPlaylistCard, deleteOnYtMusic: Boolean) -> Unit = { card, delYt ->
        card.localPlaylist?.let { onDeletePlaylist(it.id, delYt) }
    },
    isPlaylistSyncedWithYt: (Long) -> Boolean = { false },
    onToggleFolderExclusion: (folderPath: String, exclude: Boolean) -> Unit = { _, _ -> },
    onRescanFolders: () -> Unit = {},
    onOpenLiked: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenPlaylistCard: (LibraryPlaylistCard) -> Unit,
    onOpenAlbumCard: (LibraryAlbumCard) -> Unit,
    onOpenArtistCard: (LibraryArtistCard) -> Unit,
    onPlayNextPlaylistCard: (LibraryPlaylistCard) -> Unit = {},
    onAddToQueuePlaylistCard: (LibraryPlaylistCard) -> Unit = {},
    onPlayNextAlbumCard: (LibraryAlbumCard) -> Unit = {},
    onAddToQueueAlbumCard: (LibraryAlbumCard) -> Unit = {},
    onPlayNextArtistCard: (LibraryArtistCard) -> Unit = {},
    onAddToQueueArtistCard: (LibraryArtistCard) -> Unit = {},
    onRemoveOnlineAlbumCard: (LibraryAlbumCard) -> Unit = {},
    onRemoveOnlineArtistCard: (LibraryArtistCard) -> Unit = {},
    onLoadLocalSongsForAlbumCard: suspend (LibraryAlbumCard) -> List<Song> = { emptyList() },
    onLoadLocalSongsForArtistCard: suspend (LibraryArtistCard) -> List<Song> = { emptyList() },
    onLocalSongsDeletedFromSystem: (songIds: List<Long>, label: String) -> Unit = { _, _ -> },
    onDeleteLocalSongsLegacy: (songs: List<Song>, label: String) -> Unit = { _, _ -> },
    onOpenFolder: (FolderItem) -> Unit,
    modifier: Modifier = Modifier,
    ytSignedIn: Boolean = false,
    spotifyImportState: SpotifyImportUiState = SpotifyImportUiState(),
    onStartSpotifyImport: (String, ImportLanguagePreference, String, YtPlaylistPrivacy) -> Unit = { _, _, _, _ -> },
    onChooseUnmatchedCandidate: (SpotifyTrackItem, com.nivak.player.data.ytmusic.YtMusicItem) -> Unit = { _, _ -> },
    onCancelSpotifyImport: () -> Unit = {},
    onResetSpotifyImport: () -> Unit = {},
    youtubeImportState: YouTubeImportUiState = YouTubeImportUiState(),
    onStartYouTubeImport: (String, YtPlaylistPrivacy, Boolean) -> Unit = { _, _, _ -> },
    onCancelYouTubeImport: () -> Unit = {},
    onResetYouTubeImport: () -> Unit = {},
    statsSummary: ListeningStatsSummary = ListeningStatsSummary(),
    onOpenListeningStats: (StatsJumpSection) -> Unit = {}
) {
    val tokens = NivakThemeTokens.colors
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val localListState = rememberLazyListState()

    var showCreateDialog by remember { mutableStateOf(false) }
    var showManageFoldersDialog by remember { mutableStateOf(false) }
    var showImportSpotifyDialog by remember { mutableStateOf(false) }
    var showImportYouTubeDialog by remember { mutableStateOf(false) }
    var pendingDeletePlaylistId by remember { mutableStateOf<Long?>(null) }
    var pendingDeletePlaylistName by remember { mutableStateOf("") }
    var pendingDeleteCard by remember { mutableStateOf<LibraryPlaylistCard?>(null) }
    var playlistContextCard by remember { mutableStateOf<LibraryPlaylistCard?>(null) }
    var albumContextCard by remember { mutableStateOf<LibraryAlbumCard?>(null) }
    var artistContextCard by remember { mutableStateOf<LibraryArtistCard?>(null) }
    var pendingLocalDeleteTitle by remember { mutableStateOf<String?>(null) }
    var pendingLocalDeleteSongs by remember { mutableStateOf<List<Song>>(emptyList()) }
    var pendingSystemDeleteIds by remember { mutableStateOf<List<Long>>(emptyList()) }
    var pendingSystemDeleteLabel by remember { mutableStateOf("") }
    var showHeaderMenu by remember { mutableStateOf(false) }
    var headerMenuAnchor by remember { mutableStateOf<Offset?>(null) }
    var importAnchor by remember { mutableStateOf<Offset?>(null) }
    val haptics = rememberNivakHaptics()

    val deleteSongsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && pendingSystemDeleteIds.isNotEmpty()) {
            onLocalSongsDeletedFromSystem(pendingSystemDeleteIds, pendingSystemDeleteLabel)
        }
        pendingSystemDeleteIds = emptyList()
        pendingSystemDeleteLabel = ""
    }

    val handleAlbumRemoveOrDelete: (LibraryAlbumCard) -> Unit = { card ->
        if (selectedMode == LibraryMode.ONLINE) {
            onRemoveOnlineAlbumCard(card)
        } else {
            coroutineScope.launch {
                val songs = onLoadLocalSongsForAlbumCard(card)
                if (songs.isNotEmpty()) {
                    pendingLocalDeleteTitle = card.title
                    pendingLocalDeleteSongs = songs
                }
            }
        }
    }

    val handleArtistRemoveOrDelete: (LibraryArtistCard) -> Unit = { card ->
        if (selectedMode == LibraryMode.ONLINE) {
            onRemoveOnlineArtistCard(card)
        } else {
            coroutineScope.launch {
                val songs = onLoadLocalSongsForArtistCard(card)
                if (songs.isNotEmpty()) {
                    pendingLocalDeleteTitle = card.name
                    pendingLocalDeleteSongs = songs
                }
            }
        }
    }

    BackHandler(enabled = detailSection != null) {
        onCloseDetailSection()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(if (com.nivak.player.ui.theme.LocalHasGlobalAmbientBg.current) Color.Transparent else tokens.background)
    ) {
        AnimatedContent(
            targetState = detailSection,
            transitionSpec = {
                if (targetState != null) {
                    (scaleIn(initialScale = 0.90f, animationSpec = tween(260, easing = NivakMotion.FluidEasing)) +
                        fadeIn(tween(220))) togetherWith
                        (scaleOut(targetScale = 0.96f, animationSpec = tween(220)) + fadeOut(tween(150)))
                } else {
                    (scaleIn(initialScale = 0.96f, animationSpec = tween(240)) + fadeIn(tween(200))) togetherWith
                        (scaleOut(targetScale = 0.90f, animationSpec = tween(240, easing = NivakMotion.FluidEasing)) +
                            fadeOut(tween(180)))
                }
            },
            label = "library_detail_nav"
        ) { activeDetail ->
            if (activeDetail != null) {
                LibrarySectionDetailView(
                    section = activeDetail,
                    mode = selectedMode,
                    state = sectionsState,
                    sort = detailSort,
                    layout = detailLayout,
                    query = detailQuery,
                    onBack = onCloseDetailSection,
                    onSelectSort = onSelectDetailSort,
                    onToggleLayout = onToggleDetailLayout,
                    onQueryChange = onDetailQueryChange,
                    onNewPlaylist = { showCreateDialog = true },
                    onImportSpotify = {
                        onResetSpotifyImport()
                        showImportSpotifyDialog = true
                    },
                    onImportYouTube = {
                        onResetYouTubeImport()
                        showImportYouTubeDialog = true
                    },
                    onOpenPlaylistCard = onOpenPlaylistCard,
                    onLongPressPlaylistCard = { card ->
                        haptics.longPress()
                        playlistContextCard = card
                    },
                    onDeletePlaylist = { pid ->
                        val card = (sectionsState.nivakPlaylists + sectionsState.spotifyPlaylists)
                            .firstOrNull { it.localPlaylist?.id == pid }
                        if (isPlaylistSyncedWithYt(pid)) {
                            pendingDeletePlaylistId = pid
                            pendingDeletePlaylistName = card?.title ?: "Playlist"
                        } else {
                            onDeletePlaylist(pid, false)
                        }
                    },
                    onOpenAlbumCard = onOpenAlbumCard,
                    onOpenArtistCard = onOpenArtistCard,
                    onPlayNextPlaylistCard = onPlayNextPlaylistCard,
                    onAddToQueuePlaylistCard = onAddToQueuePlaylistCard,
                    onPlayNextAlbumCard = onPlayNextAlbumCard,
                    onAddToQueueAlbumCard = onAddToQueueAlbumCard,
                    onPlayNextArtistCard = onPlayNextArtistCard,
                    onAddToQueueArtistCard = onAddToQueueArtistCard,
                    onRemoveOrDeleteAlbumCard = handleAlbumRemoveOrDelete,
                    onRemoveOrDeleteArtistCard = handleArtistRemoveOrDelete
                )
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Header row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Library",
                            style = MaterialTheme.typography.displaySmall,
                            fontWeight = FontWeight.Bold,
                            color = tokens.textPrimary
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (selectedMode == LibraryMode.LOCAL || allFolders.isNotEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .obsidianGlass(
                                            CircleShape,
                                            tintColor = tokens.iconCircleBg,
                                            alpha = 0.85f,
                                            borderAlpha = 0.14f
                                        )
                                        .pressableScale(pressedScale = 0.88f)
                                        .clickable { showManageFoldersDialog = true },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Rounded.Folder,
                                        contentDescription = "Manage folders",
                                        tint = tokens.textPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .onGloballyPositioned { headerMenuAnchor = it.boundsInRoot().center }
                                    .obsidianGlass(
                                        CircleShape,
                                        tintColor = tokens.iconCircleBg,
                                        alpha = 0.85f,
                                        borderAlpha = 0.14f
                                    )
                                    .pressableScale(pressedScale = 0.88f)
                                    .clickable { showHeaderMenu = true },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Rounded.Add,
                                    contentDescription = "Create or import",
                                    tint = tokens.textPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    // Top Online | Local capsule switch (matched cleanly to screenshot)
                    OnlineLocalModeSwitch(
                        selectedMode = selectedMode,
                        onSelectMode = onSelectMode,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 2.dp)
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    val activeListState = if (selectedMode == LibraryMode.ONLINE) onlineListState else localListState
                    val hasAnyContent = sectionsState.likedSongs.isNotEmpty() ||
                        sectionsState.downloadedSongs.isNotEmpty() ||
                        sectionsState.nivakPlaylists.isNotEmpty() ||
                        sectionsState.ytMusicPlaylists.isNotEmpty() ||
                        sectionsState.spotifyPlaylists.isNotEmpty() ||
                        sectionsState.albums.isNotEmpty() ||
                        sectionsState.artists.isNotEmpty()

                    LazyColumn(
                        state = activeListState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(top = 6.dp, bottom = 156.dp),
                        verticalArrangement = Arrangement.spacedBy(20.dp)
                    ) {
                        // Top Listening Recap Carousel
                        item(key = "listening_recap_carousel") {
                            LibraryListeningStatsCarousel(
                                summary = statsSummary,
                                onOpenDetails = onOpenListeningStats
                            )
                        }

                        // Liked Songs & Downloads as rounded square boxes (Import Spotify & YouTube live under header '+')
                        if (sectionsState.likedSongs.isNotEmpty() || sectionsState.downloadedSongs.isNotEmpty()) {
                            item(key = "quick_access_group") {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 20.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    if (sectionsState.likedSongs.isNotEmpty()) {
                                        item(key = "quick_sq_liked") {
                                            LibraryQuickSquareTile(
                                                title = "Liked Songs",
                                                subtitle = if (sectionsState.likedSongs.size == 1) "1 song" else "${sectionsState.likedSongs.size} songs",
                                                icon = Icons.Rounded.ThumbUp,
                                                iconTint = Color.White,
                                                boxBrush = Brush.linearGradient(listOf(Color(0xFF8B5CF6), Color(0xFFEC4899))),
                                                onClick = onOpenLiked
                                            )
                                        }
                                    }
                                    if (sectionsState.downloadedSongs.isNotEmpty()) {
                                        item(key = "quick_sq_downloads") {
                                            LibraryQuickSquareTile(
                                                title = "Downloads",
                                                subtitle = if (sectionsState.downloadedSongs.size == 1) "1 offline" else "${sectionsState.downloadedSongs.size} offline",
                                                icon = Icons.Rounded.Download,
                                                iconTint = tokens.textPrimary,
                                                boxColor = if (tokens.isDark) Color(0xFF1A1A22) else tokens.surfaceElevated,
                                                onClick = onOpenDownloads
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // 2. Nivak Playlists
                        if (sectionsState.nivakPlaylists.isNotEmpty()) {
                            item(key = "sec_hdr_nivak_pl") {
                                LibrarySectionHeader(
                                    title = LibrarySectionType.NIVAK_PLAYLISTS.title,
                                    onShowMore = { onOpenDetailSection(LibrarySectionType.NIVAK_PLAYLISTS) }
                                )
                            }
                            item(key = "sec_row_nivak_pl") {
                                PlaylistCardCarousel(
                                    cards = sectionsState.nivakPlaylists.take(6),
                                    onClickCard = onOpenPlaylistCard,
                                    onLongPressCard = { c ->
                                        haptics.longPress()
                                        playlistContextCard = c
                                    }
                                )
                            }
                        }

                        // 3. YT Music Playlists
                        if (sectionsState.ytMusicPlaylists.isNotEmpty()) {
                            item(key = "sec_hdr_yt_pl") {
                                LibrarySectionHeader(
                                    title = LibrarySectionType.YT_MUSIC_PLAYLISTS.title,
                                    onShowMore = { onOpenDetailSection(LibrarySectionType.YT_MUSIC_PLAYLISTS) }
                                )
                            }
                            item(key = "sec_row_yt_pl") {
                                PlaylistCardCarousel(
                                    cards = sectionsState.ytMusicPlaylists.take(6),
                                    onClickCard = onOpenPlaylistCard,
                                    onLongPressCard = { c ->
                                        haptics.longPress()
                                        playlistContextCard = c
                                    }
                                )
                            }
                        }

                        // 4. Spotify Playlists
                        if (sectionsState.spotifyPlaylists.isNotEmpty()) {
                            item(key = "sec_hdr_sp_pl") {
                                LibrarySectionHeader(
                                    title = LibrarySectionType.SPOTIFY_PLAYLISTS.title,
                                    onShowMore = { onOpenDetailSection(LibrarySectionType.SPOTIFY_PLAYLISTS) }
                                )
                            }
                            item(key = "sec_row_sp_pl") {
                                PlaylistCardCarousel(
                                    cards = sectionsState.spotifyPlaylists.take(6),
                                    onClickCard = onOpenPlaylistCard,
                                    onLongPressCard = { c ->
                                        haptics.longPress()
                                        playlistContextCard = c
                                    }
                                )
                            }
                        }

                        // 5. Albums
                        if (sectionsState.albums.isNotEmpty()) {
                            item(key = "sec_hdr_albums") {
                                LibrarySectionHeader(
                                    title = LibrarySectionType.ALBUMS.title,
                                    onShowMore = { onOpenDetailSection(LibrarySectionType.ALBUMS) }
                                )
                            }
                            item(key = "sec_row_albums") {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 20.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    items(sectionsState.albums.take(6), key = { it.stableKey }) { albumCard ->
                                        LibraryRoundedSquareCard(
                                            title = albumCard.title,
                                            subtitle = albumCard.subtitle,
                                            artworkUrl = albumCard.artworkUrl,
                                            sharedElementKey = albumCard.localAlbum?.let { "cover_lib_alb_${it.key}" },
                                            onClick = { onOpenAlbumCard(albumCard) },
                                            onLongClick = {
                                                haptics.longPress()
                                                albumContextCard = albumCard
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        // 6. Artists
                        if (sectionsState.artists.isNotEmpty()) {
                            item(key = "sec_hdr_artists") {
                                LibrarySectionHeader(
                                    title = LibrarySectionType.ARTISTS.title,
                                    onShowMore = { onOpenDetailSection(LibrarySectionType.ARTISTS) }
                                )
                            }
                            item(key = "sec_row_artists") {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 20.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    items(sectionsState.artists.take(6), key = { it.stableKey }) { artistCard ->
                                        LibraryRoundedSquareCard(
                                            title = artistCard.name,
                                            subtitle = artistCard.subtitle,
                                            artworkUrl = artistCard.artworkUrl,
                                            sharedElementKey = "cover_lib_art_${artistCard.name.lowercase()}",
                                            showSubscribedDot = artistCard.isSubscribed,
                                            imageShape = CircleShape,
                                            onClick = { onOpenArtistCard(artistCard) },
                                            onLongClick = {
                                                haptics.longPress()
                                                artistContextCard = artistCard
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        if (!hasAnyContent) {
                            item(key = "empty_library_state") {
                                EmptyModePlaceholder(
                                    mode = selectedMode,
                                    isScanning = isScanning,
                                    onCreatePlaylist = { showCreateDialog = true },
                                    onImportSpotify = {
                                        onResetSpotifyImport()
                                        showImportSpotifyDialog = true
                                    },
                                    onImportYouTube = {
                                        onResetYouTubeImport()
                                        showImportYouTubeDialog = true
                                    },
                                    onRescan = onRescanFolders
                                )
                            }
                        }
                    }
                }
            }
        }

        // Header '+' action menu: New playlist / Import Spotify / Manage folders
        NivakContextMenu(
            expanded = showHeaderMenu,
            onDismiss = { showHeaderMenu = false },
            anchorInRoot = headerMenuAnchor,
            title = "Library",
            actions = listOf(
                ContextMenuAction("New playlist", Icons.Rounded.Add) {
                    showCreateDialog = true
                },
                ContextMenuAction("Import Spotify", NivakModernIcons.Spotify) {
                    importAnchor = headerMenuAnchor
                    onResetSpotifyImport()
                    showImportSpotifyDialog = true
                },
                ContextMenuAction("Import YouTube", Icons.Rounded.PlayCircleFilled) {
                    importAnchor = headerMenuAnchor
                    onResetYouTubeImport()
                    showImportYouTubeDialog = true
                },
                ContextMenuAction("Manage folders", Icons.Rounded.Folder, dividerBefore = true) {
                    showManageFoldersDialog = true
                }
            )
        )

        if (showImportSpotifyDialog) {
            ImportSpotifyDialog(
                ytSignedIn = ytSignedIn,
                importState = spotifyImportState,
                anchorInRoot = importAnchor,
                onStartImport = onStartSpotifyImport,
                onChooseUnmatchedCandidate = onChooseUnmatchedCandidate,
                onCancelImport = onCancelSpotifyImport,
                onDismiss = {
                    showImportSpotifyDialog = false
                    onResetSpotifyImport()
                }
            )
        }

        if (showImportYouTubeDialog) {
            ImportYouTubeDialog(
                ytSignedIn = ytSignedIn,
                importState = youtubeImportState,
                anchorInRoot = importAnchor,
                onStartImport = onStartYouTubeImport,
                onCancelImport = onCancelYouTubeImport,
                onDismiss = {
                    showImportYouTubeDialog = false
                    onResetYouTubeImport()
                }
            )
        }
    }

    if (showCreateDialog) {
        CreatePlaylistDialog(
            ytSignedIn = ytSignedIn,
            onDismiss = { showCreateDialog = false },
            onCreate = { name, coverUri, syncYt, privacy ->
                onCreatePlaylist(name, coverUri, syncYt, privacy)
                showCreateDialog = false
            }
        )
    }

    playlistContextCard?.let { card ->
        NivakContextMenu(
            expanded = true,
            onDismiss = { playlistContextCard = null },
            title = card.title,
            actions = listOf(
                ContextMenuAction("Open playlist", Icons.Rounded.LibraryMusic) {
                    onOpenPlaylistCard(card)
                },
                ContextMenuAction("Delete playlist", Icons.Rounded.DeleteOutline, isDestructive = true, dividerBefore = true) {
                    val isRemoteYt = card.ytItem != null ||
                        (card.localPlaylist?.let { isPlaylistSyncedWithYt(it.id) } == true)
                    if (isRemoteYt) {
                        pendingDeleteCard = card
                    } else {
                        onDeletePlaylistCard(card, false)
                    }
                }
            )
        )
    }

    albumContextCard?.let { card ->
        val actionLabel = if (selectedMode == LibraryMode.LOCAL) "Delete" else "Remove"
        val actionIcon = if (selectedMode == LibraryMode.LOCAL) Icons.Rounded.DeleteOutline else Icons.Rounded.RemoveCircleOutline
        NivakContextMenu(
            expanded = true,
            onDismiss = { albumContextCard = null },
            title = card.title,
            actions = listOf(
                ContextMenuAction("Open album", Icons.Rounded.Album) {
                    onOpenAlbumCard(card)
                },
                ContextMenuAction("Play next", Icons.AutoMirrored.Rounded.PlaylistPlay) {
                    onPlayNextAlbumCard(card)
                },
                ContextMenuAction("Add to queue", Icons.AutoMirrored.Rounded.QueueMusic) {
                    onAddToQueueAlbumCard(card)
                },
                ContextMenuAction(actionLabel, actionIcon, isDestructive = true, dividerBefore = true) {
                    handleAlbumRemoveOrDelete(card)
                }
            )
        )
    }

    artistContextCard?.let { card ->
        val actionLabel = if (selectedMode == LibraryMode.LOCAL) "Delete" else "Remove"
        val actionIcon = if (selectedMode == LibraryMode.LOCAL) Icons.Rounded.DeleteOutline else Icons.Rounded.RemoveCircleOutline
        NivakContextMenu(
            expanded = true,
            onDismiss = { artistContextCard = null },
            title = card.name,
            actions = listOf(
                ContextMenuAction("Open artist", Icons.Rounded.Person) {
                    onOpenArtistCard(card)
                },
                ContextMenuAction("Play next", Icons.AutoMirrored.Rounded.PlaylistPlay) {
                    onPlayNextArtistCard(card)
                },
                ContextMenuAction("Add to queue", Icons.AutoMirrored.Rounded.QueueMusic) {
                    onAddToQueueArtistCard(card)
                },
                ContextMenuAction(actionLabel, actionIcon, isDestructive = true, dividerBefore = true) {
                    handleArtistRemoveOrDelete(card)
                }
            )
        )
    }

    pendingLocalDeleteTitle?.let { delTitle ->
        val targetSongs = pendingLocalDeleteSongs
        AlertDialog(
            onDismissRequest = {
                pendingLocalDeleteTitle = null
                pendingLocalDeleteSongs = emptyList()
            },
            containerColor = tokens.dialogBg,
            title = { Text("Delete \"$delTitle\"?", color = tokens.textPrimary) },
            text = {
                Text(
                    "This will permanently delete ${targetSongs.size} local ${if (targetSongs.size == 1) "song" else "songs"} from your device.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.textMuted
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingLocalDeleteTitle = null
                    pendingLocalDeleteSongs = emptyList()
                    val label = "\"$delTitle\""
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        runCatching {
                            val uris = targetSongs.map { Uri.parse(it.contentUri) }
                            val pi = MediaStore.createDeleteRequest(context.contentResolver, uris)
                            pendingSystemDeleteIds = targetSongs.map { it.id }
                            pendingSystemDeleteLabel = label
                            deleteSongsLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
                        }.onFailure {
                            onDeleteLocalSongsLegacy(targetSongs, label)
                        }
                    } else {
                        onDeleteLocalSongsLegacy(targetSongs, label)
                    }
                }) {
                    Text("Delete", color = Color(0xFFFF5A5F), fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    pendingLocalDeleteTitle = null
                    pendingLocalDeleteSongs = emptyList()
                }) {
                    Text("Cancel", color = tokens.textSecondary)
                }
            }
        )
    }

    pendingDeleteCard?.let { card ->
        val hasLocal = card.localPlaylist != null
        val hasRemoteYt = card.ytItem != null || (card.localPlaylist?.let { isPlaylistSyncedWithYt(it.id) } == true)
        AlertDialog(
            onDismissRequest = { pendingDeleteCard = null },
            containerColor = tokens.dialogBg,
            title = { Text("Delete \"${card.title}\"?", color = tokens.textPrimary) },
            text = {
                Text(
                    text = when {
                        hasLocal && hasRemoteYt -> "This playlist is synced with YouTube Music. Remove it only from Nivak Player, or delete it on YouTube Music too?"
                        hasRemoteYt -> "Remove \"${card.title}\" from your library only, or also delete it from your YouTube Music account?"
                        else -> "Remove \"${card.title}\" from your library?"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.textMuted
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onDeletePlaylistCard(card, true)
                    pendingDeleteCard = null
                }) {
                    Text(
                        text = if (hasRemoteYt) "Delete on YT Music too" else "Delete",
                        color = Color(0xFFFF5A5F),
                        fontWeight = FontWeight.SemiBold
                    )
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { pendingDeleteCard = null }) {
                        Text("Cancel", color = tokens.textSecondary)
                    }
                    if (hasRemoteYt && (hasLocal || card.spotifyPlaylistId != null || card.ytItem != null)) {
                        TextButton(onClick = {
                            onDeletePlaylistCard(card, false)
                            pendingDeleteCard = null
                        }) {
                            Text("Nivak only", color = tokens.accent)
                        }
                    }
                }
            }
        )
    }

    pendingDeletePlaylistId?.let { delId ->
        AlertDialog(
            onDismissRequest = { pendingDeletePlaylistId = null },
            containerColor = tokens.dialogBg,
            title = {
                Text("Delete \"$pendingDeletePlaylistName\"?", color = tokens.textPrimary)
            },
            text = {
                Text(
                    "This playlist is synced with YouTube Music. Remove it only from Nivak Player, or delete it on YouTube Music too?",
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.textMuted
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onDeletePlaylist(delId, true)
                    pendingDeletePlaylistId = null
                }) {
                    Text("Delete on YT Music too", color = Color(0xFFFF5A5F), fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { pendingDeletePlaylistId = null }) {
                        Text("Cancel", color = tokens.textSecondary)
                    }
                    TextButton(onClick = {
                        onDeletePlaylist(delId, false)
                        pendingDeletePlaylistId = null
                    }) {
                        Text("Nivak only", color = tokens.accent)
                    }
                }
            }
        )
    }

    if (showManageFoldersDialog) {
        ManageFoldersDialog(
            folders = allFolders,
            isScanning = isScanning,
            onToggleExclude = onToggleFolderExclusion,
            onRescan = onRescanFolders,
            onOpenFolder = onOpenFolder,
            onDismiss = { showManageFoldersDialog = false }
        )
    }
}

/**
 * Top Online | Local capsule pill switch matching the Library / Downloads pill screenshot:
 * full rounded container with soft slate active pill, library icon + label on Online, download icon + label on Local.
 */
@Composable
private fun OnlineLocalModeSwitch(
    selectedMode: LibraryMode,
    onSelectMode: (LibraryMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = NivakThemeTokens.colors
    val haptics = rememberNivakHaptics()
    val scheme = MaterialTheme.colorScheme

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        LibraryMode.entries.forEach { mode ->
            val selected = selectedMode == mode
            val cardShape = RoundedCornerShape(22.dp)
            val cardBg by animateColorAsState(
                targetValue = if (selected) tokens.selectedRowBg else tokens.surfaceElevated,
                animationSpec = tween(220),
                label = "lib_card_bg_${mode.name}"
            )
            val iconBg by animateColorAsState(
                targetValue = if (selected) tokens.accent else tokens.surfaceHighest,
                animationSpec = tween(220),
                label = "lib_card_iconbg_${mode.name}"
            )
            val iconTint by animateColorAsState(
                targetValue = if (selected) tokens.onAccent else tokens.textSecondary,
                animationSpec = tween(220),
                label = "lib_card_icontint_${mode.name}"
            )
            val titleColor by animateColorAsState(
                targetValue = if (selected) tokens.textPrimary else tokens.textSecondary,
                animationSpec = tween(220),
                label = "lib_card_title_${mode.name}"
            )
            val subText = if (mode == LibraryMode.ONLINE) "YT Music & likes" else "Offline & downloads"

            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(cardShape)
                    .background(cardBg)
                    .border(
                        width = if (selected) 1.35.dp else 0.85.dp,
                        color = if (selected) tokens.accent else tokens.glassBorder,
                        shape = cardShape
                    )
                    .pressableScale(pressedScale = 0.96f)
                    .clickable {
                        haptics.tick()
                        onSelectMode(mode)
                    }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(iconBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (mode == LibraryMode.ONLINE) Icons.Rounded.LibraryMusic else Icons.Rounded.Download,
                            contentDescription = null,
                            tint = iconTint,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    if (selected) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(scheme.primary)
                        )
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        text = mode.label,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                        color = titleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subText,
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

@Composable
private fun LibraryQuickSquareTile(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconTint: Color,
    onClick: () -> Unit,
    boxBrush: Brush? = null,
    boxColor: Color? = null
) {
    val tokens = NivakThemeTokens.colors
    Column(
        modifier = Modifier
            .width(114.dp)
            .pressableScale(pressedScale = 0.94f)
            .clickable(onClick = onClick)
    ) {
        val boxMod = Modifier
            .size(114.dp)
            .clip(RoundedCornerShape(18.dp))
            .let { base ->
                when {
                    boxBrush != null -> base.background(boxBrush)
                    boxColor != null -> base.background(boxColor)
                    else -> base.background(tokens.surfaceElevated)
                }
            }
            .border(0.75.dp, tokens.glassBorder, RoundedCornerShape(18.dp))
        Box(modifier = boxMod, contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = iconTint,
                modifier = Modifier.size(38.dp)
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = tokens.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = tokens.textMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun LibrarySectionHeader(
    title: String,
    onShowMore: () -> Unit
) {
    val tokens = NivakThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = tokens.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = "Show more",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Medium,
            color = tokens.textSecondary,
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .pressableScale(0.94f)
                .clickable(onClick = onShowMore)
                .padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PlaylistCardCarousel(
    cards: List<LibraryPlaylistCard>,
    onClickCard: (LibraryPlaylistCard) -> Unit,
    onLongPressCard: ((LibraryPlaylistCard) -> Unit)? = null
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(cards, key = { it.stableKey }) { card ->
            LibraryRoundedSquareCard(
                title = card.title,
                subtitle = card.subtitle,
                artworkUrl = card.artworkUrl,
                onClick = { onClickCard(card) },
                onLongClick = onLongPressCard?.let { cb -> { cb(card) } }
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LibraryRoundedSquareCard(
    title: String,
    subtitle: String,
    artworkUrl: String?,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    sharedElementKey: String? = null,
    showSubscribedDot: Boolean = false,
    imageShape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(14.dp)
) {
    val tokens = NivakThemeTokens.colors
    Column(
        modifier = Modifier
            .width(136.dp)
            .pressableScale(pressedScale = 0.94f)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        val artModifier = Modifier
            .size(136.dp)
            .border(0.75.dp, tokens.glassBorder, imageShape)
        Box(modifier = Modifier.size(136.dp)) {
            AlbumArt(
                artworkUri = artworkUrl,
                seed = title,
                shape = imageShape,
                iconSize = 36.dp,
                modifier = artModifier
            )
            if (showSubscribedDot) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Star,
                        contentDescription = "Subscribed",
                        tint = Color(0xFFFFD54F),
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(7.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = tokens.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = tokens.textMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalSharedTransitionApi::class)
private val DetailFlowBoundsTransform = BoundsTransform { _, _ ->
    spring(dampingRatio = 0.85f, stiffness = 310f)
}

private sealed interface DetailItemMenuTarget {
    data class Playlist(val card: LibraryPlaylistCard, val anchor: Offset?) : DetailItemMenuTarget
    data class Album(val card: LibraryAlbumCard, val anchor: Offset?) : DetailItemMenuTarget
    data class Artist(val card: LibraryArtistCard, val anchor: Offset?) : DetailItemMenuTarget
}

/**
 * Full "Show more" page matching screenshots 3, 4, 6 & 7:
 *  - Back button + Section Title
 *  - Live "Search in <Section>" bar
 *  - Sort dropdown ("Recents" / "Most played" / "A–Z") + item count + Grid/List switch
 *  - Smooth SharedTransitionLayout morph between compact List rows (with 3-dot queue/play-next menu)
 *    and 2-column zoomed Grid/Stacked cards where art zooms in and text slides underneath
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalSharedTransitionApi::class)
@Composable
private fun LibrarySectionDetailView(
    section: LibrarySectionType,
    mode: LibraryMode,
    state: LibrarySectionsUiState,
    sort: LibraryDetailSort,
    layout: LibraryViewLayout,
    query: String,
    onBack: () -> Unit,
    onSelectSort: (LibraryDetailSort) -> Unit,
    onToggleLayout: () -> Unit,
    onQueryChange: (String) -> Unit,
    onNewPlaylist: () -> Unit,
    onImportSpotify: () -> Unit,
    onImportYouTube: () -> Unit = {},
    onOpenPlaylistCard: (LibraryPlaylistCard) -> Unit,
    onLongPressPlaylistCard: (LibraryPlaylistCard) -> Unit = {},
    onDeletePlaylist: (Long) -> Unit,
    onOpenAlbumCard: (LibraryAlbumCard) -> Unit,
    onOpenArtistCard: (LibraryArtistCard) -> Unit,
    onPlayNextPlaylistCard: (LibraryPlaylistCard) -> Unit = {},
    onAddToQueuePlaylistCard: (LibraryPlaylistCard) -> Unit = {},
    onPlayNextAlbumCard: (LibraryAlbumCard) -> Unit = {},
    onAddToQueueAlbumCard: (LibraryAlbumCard) -> Unit = {},
    onPlayNextArtistCard: (LibraryArtistCard) -> Unit = {},
    onAddToQueueArtistCard: (LibraryArtistCard) -> Unit = {},
    onRemoveOrDeleteAlbumCard: (LibraryAlbumCard) -> Unit = {},
    onRemoveOrDeleteArtistCard: (LibraryArtistCard) -> Unit = {}
) {
    val tokens = NivakThemeTokens.colors
    val haptics = rememberNivakHaptics()
    var showSortMenu by remember { mutableStateOf(false) }
    var sortAnchor by remember { mutableStateOf<Offset?>(null) }
    var itemMenuTarget by remember { mutableStateOf<DetailItemMenuTarget?>(null) }

    val filteredCount = remember(section, state, sort, query) {
        val q = query.trim().lowercase()
        when (section) {
            LibrarySectionType.NIVAK_PLAYLISTS -> state.nivakPlaylists.count { q.isBlank() || it.title.lowercase().contains(q) }
            LibrarySectionType.YT_MUSIC_PLAYLISTS -> state.ytMusicPlaylists.count { q.isBlank() || it.title.lowercase().contains(q) }
            LibrarySectionType.SPOTIFY_PLAYLISTS -> state.spotifyPlaylists.count { q.isBlank() || it.title.lowercase().contains(q) }
            LibrarySectionType.ALBUMS -> state.albums.count {
                q.isBlank() || it.title.lowercase().contains(q) || it.subtitle.lowercase().contains(q)
            }
            LibrarySectionType.ARTISTS -> state.artists.count { q.isBlank() || it.name.lowercase().contains(q) }
        }
    }

    val sortedPlaylists = remember(section, state, sort, query) {
        val base = when (section) {
            LibrarySectionType.NIVAK_PLAYLISTS -> state.nivakPlaylists
            LibrarySectionType.YT_MUSIC_PLAYLISTS -> state.ytMusicPlaylists
            LibrarySectionType.SPOTIFY_PLAYLISTS -> state.spotifyPlaylists
            else -> emptyList()
        }
        val q = query.trim().lowercase()
        val filtered = if (q.isBlank()) base else base.filter {
            it.title.lowercase().contains(q) || it.subtitle.lowercase().contains(q)
        }
        when (sort) {
            LibraryDetailSort.RECENTS -> filtered.sortedWith(
                compareByDescending<LibraryPlaylistCard> { it.lastPlayedAtMs }
                    .thenByDescending { it.totalPlays }
                    .thenByDescending { it.createdAtMs }
            )
            LibraryDetailSort.MOST_PLAYED -> filtered.sortedWith(
                compareByDescending<LibraryPlaylistCard> { it.totalPlays }
                    .thenByDescending { it.lastPlayedAtMs }
            )
            LibraryDetailSort.ALPHABETICAL -> filtered.sortedBy { it.title.lowercase() }
        }
    }

    val sortedAlbums = remember(section, state.albums, sort, query) {
        if (section != LibrarySectionType.ALBUMS) emptyList()
        else {
            val q = query.trim().lowercase()
            val filtered = if (q.isBlank()) state.albums else state.albums.filter {
                it.title.lowercase().contains(q) || it.subtitle.lowercase().contains(q)
            }
            when (sort) {
                LibraryDetailSort.RECENTS -> filtered.sortedByDescending { it.latestAddedSec }
                LibraryDetailSort.MOST_PLAYED -> filtered.sortedByDescending { it.totalPlays }
                LibraryDetailSort.ALPHABETICAL -> filtered.sortedBy { it.title.lowercase() }
            }
        }
    }

    val sortedArtists = remember(section, state.artists, sort, query) {
        if (section != LibrarySectionType.ARTISTS) emptyList()
        else {
            val q = query.trim().lowercase()
            val filtered = if (q.isBlank()) state.artists else state.artists.filter {
                it.name.lowercase().contains(q)
            }
            when (sort) {
                LibraryDetailSort.RECENTS -> filtered.sortedWith(
                    compareByDescending<LibraryArtistCard> { it.isSubscribed }
                        .thenByDescending { it.lastPlayedAtMs }
                        .thenByDescending { it.totalPlays }
                )
                LibraryDetailSort.MOST_PLAYED -> filtered.sortedWith(
                    compareByDescending<LibraryArtistCard> { it.totalPlays }
                        .thenByDescending { it.isSubscribed }
                        .thenByDescending { it.songCount }
                )
                LibraryDetailSort.ALPHABETICAL -> filtered.sortedBy { it.name.lowercase() }
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = tokens.textPrimary)
                }
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = section.title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = tokens.textPrimary,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Search in <Section> box (matched cleanly to screenshot)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (tokens.isDark) Color(0xFF1A1A20) else tokens.surfaceElevated)
                    .border(0.75.dp, tokens.divider, RoundedCornerShape(12.dp))
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Search, contentDescription = null, tint = tokens.textMuted, modifier = Modifier.size(19.dp))
                Spacer(modifier = Modifier.width(10.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (query.isEmpty()) {
                        Text(
                            text = "Search in ${section.title}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = tokens.textMuted
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = tokens.textPrimary),
                        cursorBrush = SolidColor(tokens.accent),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (query.isNotEmpty()) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "Clear",
                        tint = tokens.textMuted,
                        modifier = Modifier
                            .size(18.dp)
                            .clickable { onQueryChange("") }
                    )
                }
            }

            // Sort + Count + Grid/List switch bar (matched cleanly to screenshots 3 & 4)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .onGloballyPositioned { sortAnchor = it.boundsInRoot().center }
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { showSortMenu = true }
                        .padding(vertical = 4.dp, horizontal = 2.dp)
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.Sort,
                        contentDescription = "Sort",
                        tint = tokens.textPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = sort.label,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = tokens.textPrimary
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = if (filteredCount == 1) "1 item" else "$filteredCount items",
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textMuted
                    )
                }

                IconButton(
                    onClick = onToggleLayout,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = if (layout == LibraryViewLayout.LIST) Icons.Rounded.GridView else Icons.AutoMirrored.Rounded.ViewList,
                        contentDescription = if (layout == LibraryViewLayout.LIST) "Switch to grid view" else "Switch to list view",
                        tint = tokens.textPrimary,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }

            val showNewPlaylistTile = section == LibrarySectionType.NIVAK_PLAYLISTS && query.isBlank()
            val showImportSpotifyTile = section == LibrarySectionType.SPOTIFY_PLAYLISTS && query.isBlank()
            val showImportYouTubeTile = section == LibrarySectionType.YT_MUSIC_PLAYLISTS && query.isBlank()

            SharedTransitionLayout(modifier = Modifier.weight(1f).fillMaxWidth()) {
                AnimatedContent(
                    targetState = layout,
                    transitionSpec = {
                        fadeIn(tween(240, easing = NivakMotion.FluidEasing)) togetherWith
                            fadeOut(tween(190, easing = NivakMotion.FluidEasing))
                    },
                    label = "library_detail_layout_morph",
                    modifier = Modifier.fillMaxSize()
                ) { activeLayout ->
                    if (activeLayout == LibraryViewLayout.LIST) {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 156.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (showNewPlaylistTile) {
                                item(key = "detail_list_new_pl") {
                                    DetailActionListRow(
                                        icon = Icons.Rounded.Add,
                                        title = "New playlist",
                                        subtitle = "Create custom playlist",
                                        onClick = onNewPlaylist
                                    )
                                }
                            } else if (showImportSpotifyTile) {
                                item(key = "detail_list_imp_sp") {
                                    DetailActionListRow(
                                        icon = NivakModernIcons.Spotify,
                                        title = "Import Spotify",
                                        subtitle = "From a playlist link",
                                        onClick = onImportSpotify
                                    )
                                }
                            } else if (showImportYouTubeTile) {
                                item(key = "detail_list_imp_yt") {
                                    DetailActionListRow(
                                        icon = Icons.Rounded.PlayCircleFilled,
                                        title = "Import YouTube",
                                        subtitle = "From a playlist or invite link",
                                        onClick = onImportYouTube
                                    )
                                }
                            }

                            when (section) {
                                LibrarySectionType.NIVAK_PLAYLISTS,
                                LibrarySectionType.YT_MUSIC_PLAYLISTS,
                                LibrarySectionType.SPOTIFY_PLAYLISTS -> {
                                    items(sortedPlaylists, key = { it.stableKey }) { card ->
                                        DetailEntityListRow(
                                            stableKey = card.stableKey,
                                            title = card.title,
                                            subtitle = card.subtitle,
                                            artworkUrl = card.artworkUrl,
                                            sharedScope = this@SharedTransitionLayout,
                                            animatedScope = this@AnimatedContent,
                                            onClick = { onOpenPlaylistCard(card) },
                                            onLongClick = {
                                                haptics.longPress()
                                                itemMenuTarget = DetailItemMenuTarget.Playlist(card, null)
                                            },
                                            onMoreClick = { anchor ->
                                                itemMenuTarget = DetailItemMenuTarget.Playlist(card, anchor)
                                            }
                                        )
                                    }
                                }
                                LibrarySectionType.ALBUMS -> {
                                    items(sortedAlbums, key = { it.stableKey }) { alb ->
                                        DetailEntityListRow(
                                            stableKey = alb.stableKey,
                                            title = alb.title,
                                            subtitle = alb.subtitle,
                                            artworkUrl = alb.artworkUrl,
                                            sharedScope = this@SharedTransitionLayout,
                                            animatedScope = this@AnimatedContent,
                                            onClick = { onOpenAlbumCard(alb) },
                                            onLongClick = {
                                                haptics.longPress()
                                                itemMenuTarget = DetailItemMenuTarget.Album(alb, null)
                                            },
                                            onMoreClick = { anchor ->
                                                itemMenuTarget = DetailItemMenuTarget.Album(alb, anchor)
                                            }
                                        )
                                    }
                                }
                                LibrarySectionType.ARTISTS -> {
                                    items(sortedArtists, key = { it.stableKey }) { art ->
                                        DetailEntityListRow(
                                            stableKey = art.stableKey,
                                            title = art.name,
                                            subtitle = art.subtitle,
                                            artworkUrl = art.artworkUrl,
                                            showSubscribedStar = art.isSubscribed,
                                            imageShape = CircleShape,
                                            sharedScope = this@SharedTransitionLayout,
                                            animatedScope = this@AnimatedContent,
                                            onClick = { onOpenArtistCard(art) },
                                            onLongClick = {
                                                haptics.longPress()
                                                itemMenuTarget = DetailItemMenuTarget.Artist(art, null)
                                            },
                                            onMoreClick = { anchor ->
                                                itemMenuTarget = DetailItemMenuTarget.Artist(art, anchor)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(2),
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 156.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            if (showNewPlaylistTile) {
                                item(key = "detail_grid_new_pl") {
                                    DetailActionGridCard(
                                        icon = Icons.Rounded.Add,
                                        title = "New playlist",
                                        subtitle = "Create custom playlist",
                                        onClick = onNewPlaylist
                                    )
                                }
                            } else if (showImportSpotifyTile) {
                                item(key = "detail_grid_imp_sp") {
                                    DetailActionGridCard(
                                        icon = NivakModernIcons.Spotify,
                                        title = "Import Spotify",
                                        subtitle = "From a playlist link",
                                        onClick = onImportSpotify
                                    )
                                }
                            } else if (showImportYouTubeTile) {
                                item(key = "detail_grid_imp_yt") {
                                    DetailActionGridCard(
                                        icon = Icons.Rounded.PlayCircleFilled,
                                        title = "Import YouTube",
                                        subtitle = "From a playlist or invite link",
                                        onClick = onImportYouTube
                                    )
                                }
                            }

                            when (section) {
                                LibrarySectionType.NIVAK_PLAYLISTS,
                                LibrarySectionType.YT_MUSIC_PLAYLISTS,
                                LibrarySectionType.SPOTIFY_PLAYLISTS -> {
                                    items(sortedPlaylists, key = { it.stableKey }) { card ->
                                        DetailEntityGridCard(
                                            stableKey = card.stableKey,
                                            title = card.title,
                                            subtitle = card.subtitle,
                                            artworkUrl = card.artworkUrl,
                                            sharedScope = this@SharedTransitionLayout,
                                            animatedScope = this@AnimatedContent,
                                            onClick = { onOpenPlaylistCard(card) },
                                            onLongClick = {
                                                haptics.longPress()
                                                itemMenuTarget = DetailItemMenuTarget.Playlist(card, null)
                                            }
                                        )
                                    }
                                }
                                LibrarySectionType.ALBUMS -> {
                                    items(sortedAlbums, key = { it.stableKey }) { alb ->
                                        DetailEntityGridCard(
                                            stableKey = alb.stableKey,
                                            title = alb.title,
                                            subtitle = alb.subtitle,
                                            artworkUrl = alb.artworkUrl,
                                            sharedScope = this@SharedTransitionLayout,
                                            animatedScope = this@AnimatedContent,
                                            onClick = { onOpenAlbumCard(alb) },
                                            onLongClick = {
                                                haptics.longPress()
                                                itemMenuTarget = DetailItemMenuTarget.Album(alb, null)
                                            }
                                        )
                                    }
                                }
                                LibrarySectionType.ARTISTS -> {
                                    items(sortedArtists, key = { it.stableKey }) { art ->
                                        DetailEntityGridCard(
                                            stableKey = art.stableKey,
                                            title = art.name,
                                            subtitle = art.subtitle,
                                            artworkUrl = art.artworkUrl,
                                            showSubscribedStar = art.isSubscribed,
                                            imageShape = CircleShape,
                                            sharedScope = this@SharedTransitionLayout,
                                            animatedScope = this@AnimatedContent,
                                            onClick = { onOpenArtistCard(art) },
                                            onLongClick = {
                                                haptics.longPress()
                                                itemMenuTarget = DetailItemMenuTarget.Artist(art, null)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        itemMenuTarget?.let { target ->
            val (menuTitle, anchor, actions) = when (target) {
                is DetailItemMenuTarget.Playlist -> Triple(
                    target.card.title,
                    target.anchor,
                    buildList {
                        add(ContextMenuAction("Open playlist", Icons.Rounded.LibraryMusic) {
                            onOpenPlaylistCard(target.card)
                        })
                        add(ContextMenuAction("Play next", Icons.AutoMirrored.Rounded.PlaylistPlay) {
                            onPlayNextPlaylistCard(target.card)
                        })
                        add(ContextMenuAction("Add to queue", Icons.AutoMirrored.Rounded.QueueMusic) {
                            onAddToQueuePlaylistCard(target.card)
                        })
                        add(ContextMenuAction("Delete playlist", Icons.Rounded.DeleteOutline, isDestructive = true, dividerBefore = true) {
                            val pid = target.card.localPlaylist?.id
                            if (pid != null && target.card.canDelete && target.card.ytItem == null) {
                                onDeletePlaylist(pid)
                            } else {
                                onLongPressPlaylistCard(target.card)
                            }
                        })
                    }
                )
                is DetailItemMenuTarget.Album -> Triple(
                    target.card.title,
                    target.anchor,
                    listOf(
                        ContextMenuAction("Open album", Icons.Rounded.Album) {
                            onOpenAlbumCard(target.card)
                        },
                        ContextMenuAction("Play next", Icons.AutoMirrored.Rounded.PlaylistPlay) {
                            onPlayNextAlbumCard(target.card)
                        },
                        ContextMenuAction("Add to queue", Icons.AutoMirrored.Rounded.QueueMusic) {
                            onAddToQueueAlbumCard(target.card)
                        },
                        ContextMenuAction(
                            label = if (mode == LibraryMode.LOCAL) "Delete" else "Remove",
                            icon = if (mode == LibraryMode.LOCAL) Icons.Rounded.DeleteOutline else Icons.Rounded.RemoveCircleOutline,
                            isDestructive = true,
                            dividerBefore = true
                        ) {
                            onRemoveOrDeleteAlbumCard(target.card)
                        }
                    )
                )
                is DetailItemMenuTarget.Artist -> Triple(
                    target.card.name,
                    target.anchor,
                    listOf(
                        ContextMenuAction("Open artist", Icons.Rounded.Person) {
                            onOpenArtistCard(target.card)
                        },
                        ContextMenuAction("Play next", Icons.AutoMirrored.Rounded.PlaylistPlay) {
                            onPlayNextArtistCard(target.card)
                        },
                        ContextMenuAction("Add to queue", Icons.AutoMirrored.Rounded.QueueMusic) {
                            onAddToQueueArtistCard(target.card)
                        },
                        ContextMenuAction(
                            label = if (mode == LibraryMode.LOCAL) "Delete" else "Remove",
                            icon = if (mode == LibraryMode.LOCAL) Icons.Rounded.DeleteOutline else Icons.Rounded.RemoveCircleOutline,
                            isDestructive = true,
                            dividerBefore = true
                        ) {
                            onRemoveOrDeleteArtistCard(target.card)
                        }
                    )
                )
            }
            NivakContextMenu(
                expanded = true,
                onDismiss = { itemMenuTarget = null },
                anchorInRoot = anchor,
                title = menuTitle,
                actions = actions
            )
        }

        if (showSortMenu) {
            val fgPrimary = if (tokens.isDark) Color.White else Color(0xFF111318)
            val fgMuted = if (tokens.isDark) Color.White.copy(alpha = 0.70f) else Color(0xFF4B5260)
            GlassOverlayCard(
                title = "Sort by",
                centeredHeader = true,
                showCloseButton = false,
                anchorInRoot = sortAnchor,
                onDismiss = { showSortMenu = false }
            ) { dismissAnimated ->
                Column(modifier = Modifier.fillMaxWidth()) {
                    LibraryDetailSort.entries.forEach { opt ->
                        val isSel = opt == sort
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (isSel) tokens.selectedRowBg else Color.Transparent)
                                .pressableScale(0.97f)
                                .clickable {
                                    onSelectSort(opt)
                                    dismissAnimated()
                                }
                                .padding(horizontal = 14.dp, vertical = 13.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = opt.label,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (isSel) fgPrimary else fgMuted,
                                modifier = Modifier.weight(1f)
                            )
                            if (isSel) {
                                Icon(Icons.Rounded.Check, contentDescription = null, tint = tokens.accent, modifier = Modifier.size(19.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailActionListRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    val tokens = NivakThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .pressableScale(0.97f)
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(if (tokens.isDark) Color(0xFF212127) else tokens.surfaceElevated),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = title, tint = tokens.textPrimary, modifier = Modifier.size(26.dp))
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = tokens.textPrimary, maxLines = 1)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = tokens.textMuted, maxLines = 1)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalSharedTransitionApi::class)
@Composable
private fun DetailEntityListRow(
    stableKey: String,
    title: String,
    subtitle: String,
    artworkUrl: String?,
    sharedScope: SharedTransitionScope? = null,
    animatedScope: AnimatedVisibilityScope? = null,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    showSubscribedStar: Boolean = false,
    onMoreClick: ((Offset?) -> Unit)? = null,
    imageShape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(12.dp)
) {
    val tokens = NivakThemeTokens.colors
    var moreAnchor by remember { mutableStateOf<Offset?>(null) }
    val artMod = if (sharedScope != null && animatedScope != null) {
        with(sharedScope) {
            Modifier
                .size(56.dp)
                .sharedElement(
                    sharedContentState = rememberSharedContentState(key = "lib_art_$stableKey"),
                    animatedVisibilityScope = animatedScope,
                    boundsTransform = DetailFlowBoundsTransform
                )
        }
    } else {
        Modifier.size(56.dp)
    }
    val sharedTxtMod = if (sharedScope != null && animatedScope != null) {
        with(sharedScope) {
            Modifier.sharedBounds(
                sharedContentState = rememberSharedContentState(key = "lib_txt_$stableKey"),
                animatedVisibilityScope = animatedScope,
                boundsTransform = DetailFlowBoundsTransform,
                resizeMode = SharedTransitionScope.ResizeMode.ScaleToBounds()
            )
        }
    } else {
        Modifier
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .pressableScale(0.97f)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AlbumArt(
            artworkUri = artworkUrl,
            seed = title,
            shape = imageShape,
            modifier = artMod
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f).then(sharedTxtMod)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = tokens.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (showSubscribedStar) {
                    Spacer(modifier = Modifier.width(5.dp))
                    Icon(Icons.Rounded.Star, contentDescription = "Subscribed", tint = Color(0xFFFFD54F), modifier = Modifier.size(13.dp))
                }
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = tokens.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (onMoreClick != null) {
            IconButton(
                onClick = { onMoreClick(moreAnchor) },
                modifier = Modifier
                    .size(36.dp)
                    .onGloballyPositioned { moreAnchor = it.boundsInRoot().center }
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "More options",
                    tint = tokens.textSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun DetailActionGridCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    val tokens = NivakThemeTokens.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .pressableScale(0.95f)
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(14.dp))
                .background(if (tokens.isDark) Color(0xFF212127) else tokens.surfaceElevated),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = title, tint = tokens.textPrimary, modifier = Modifier.size(36.dp))
        }
        Spacer(modifier = Modifier.height(7.dp))
        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = tokens.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = tokens.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalSharedTransitionApi::class)
@Composable
private fun DetailEntityGridCard(
    stableKey: String,
    title: String,
    subtitle: String,
    artworkUrl: String?,
    sharedScope: SharedTransitionScope? = null,
    animatedScope: AnimatedVisibilityScope? = null,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    showSubscribedStar: Boolean = false,
    imageShape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(14.dp)
) {
    val tokens = NivakThemeTokens.colors
    val artMod = if (sharedScope != null && animatedScope != null) {
        with(sharedScope) {
            Modifier
                .fillMaxSize()
                .border(0.75.dp, tokens.glassBorder, imageShape)
                .sharedElement(
                    sharedContentState = rememberSharedContentState(key = "lib_art_$stableKey"),
                    animatedVisibilityScope = animatedScope,
                    boundsTransform = DetailFlowBoundsTransform
                )
        }
    } else {
        Modifier
            .fillMaxSize()
            .border(0.75.dp, tokens.glassBorder, imageShape)
    }
    val txtMod = if (sharedScope != null && animatedScope != null) {
        with(sharedScope) {
            Modifier
                .fillMaxWidth()
                .sharedBounds(
                    sharedContentState = rememberSharedContentState(key = "lib_txt_$stableKey"),
                    animatedVisibilityScope = animatedScope,
                    boundsTransform = DetailFlowBoundsTransform,
                    resizeMode = SharedTransitionScope.ResizeMode.ScaleToBounds()
                )
        }
    } else {
        Modifier.fillMaxWidth()
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .pressableScale(0.95f)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        Box(modifier = Modifier.fillMaxWidth().aspectRatio(1f)) {
            AlbumArt(
                artworkUri = artworkUrl,
                seed = title,
                shape = imageShape,
                modifier = artMod
            )
            if (showSubscribedStar) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Star, contentDescription = "Subscribed", tint = Color(0xFFFFD54F), modifier = Modifier.size(14.dp))
                }
            }
        }
        Spacer(modifier = Modifier.height(7.dp))
        Column(modifier = txtMod) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = tokens.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = tokens.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun EmptyModePlaceholder(
    mode: LibraryMode,
    isScanning: Boolean,
    onCreatePlaylist: () -> Unit,
    onImportSpotify: () -> Unit,
    onImportYouTube: () -> Unit,
    onRescan: () -> Unit
) {
    val tokens = NivakThemeTokens.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 48.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(tokens.surfaceElevated)
            .border(0.75.dp, tokens.divider, RoundedCornerShape(20.dp))
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = if (mode == LibraryMode.ONLINE) Icons.Rounded.LibraryMusic else Icons.Rounded.Download,
            contentDescription = null,
            tint = tokens.accent,
            modifier = Modifier.size(38.dp)
        )
        Text(
            text = if (mode == LibraryMode.ONLINE) "Your Online Library is empty" else "No Local audio found yet",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = tokens.textPrimary
        )
        Text(
            text = if (mode == LibraryMode.ONLINE) {
                "Sign in to YouTube Music, like songs, subscribe to artists, or import playlists from Spotify."
            } else {
                "Download songs for offline playback or scan audio folders stored on your device."
            },
            style = MaterialTheme.typography.bodySmall,
            color = tokens.textMuted
        )
        Spacer(modifier = Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (mode == LibraryMode.LOCAL) {
                TextButton(onClick = onRescan, enabled = !isScanning) {
                    Text(if (isScanning) "Scanning…" else "Scan Device", color = tokens.accent)
                }
            }
            TextButton(onClick = onCreatePlaylist) {
                Text("New playlist", color = tokens.accent)
            }
            if (mode == LibraryMode.ONLINE) {
                TextButton(onClick = onImportSpotify) {
                    Text("Import Spotify", color = tokens.accent)
                }
                TextButton(onClick = onImportYouTube) {
                    Text("Import YouTube", color = tokens.accent)
                }
            }
        }
    }
}

@Composable
private fun ManageFoldersDialog(
    folders: List<FolderItem>,
    isScanning: Boolean,
    onToggleExclude: (String, Boolean) -> Unit,
    onRescan: () -> Unit,
    onOpenFolder: (FolderItem) -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = NivakThemeTokens.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = tokens.dialogBg,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Local Music Folders", style = MaterialTheme.typography.titleLarge, color = tokens.textPrimary)
                    Text("Tap a folder to view or toggle visibility", style = MaterialTheme.typography.bodySmall, color = tokens.textMuted)
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = tokens.textSecondary, modifier = Modifier.size(18.dp))
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (folders.isEmpty()) {
                    Text(
                        text = "No folders discovered yet. Tap Rescan to scan your device storage for audio files.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textMuted
                    )
                } else {
                    folders.forEach { folder ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(tokens.surfaceElevated)
                                .clickable {
                                    if (!folder.isExcluded) {
                                        onDismiss()
                                        onOpenFolder(folder)
                                    } else {
                                        onToggleExclude(folder.path, false)
                                    }
                                }
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (folder.isExcluded) Icons.Rounded.FolderOff else Icons.Rounded.Folder,
                                contentDescription = null,
                                tint = if (folder.isExcluded) tokens.textMuted else tokens.accent,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(folder.name, style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${folder.songCount} tracks • ${folder.path}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.textMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Switch(
                                checked = !folder.isExcluded,
                                onCheckedChange = { include -> onToggleExclude(folder.path, !include) },
                                colors = SwitchDefaults.colors(
                                    checkedTrackColor = tokens.switchActiveTrack,
                                    checkedThumbColor = tokens.switchActiveThumb,
                                    uncheckedTrackColor = tokens.switchInactiveTrack,
                                    uncheckedThumbColor = tokens.switchInactiveThumb
                                )
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Done", color = tokens.accent, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onRescan, enabled = !isScanning) {
                Text(if (isScanning) "Scanning…" else "Rescan", color = tokens.textSecondary)
            }
        }
    )
}
