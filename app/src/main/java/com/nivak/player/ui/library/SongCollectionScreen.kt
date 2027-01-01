package com.nivak.player.ui.library

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.FindReplace
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import com.nivak.player.data.ytmusic.YtMusicItem
import com.nivak.player.domain.model.Song
import com.nivak.player.ui.components.AlbumArt
import com.nivak.player.ui.components.AnimatedArtistHeaderVideo
import com.nivak.player.ui.components.ContextMenuAction
import com.nivak.player.ui.components.NivakContextMenu
import com.nivak.player.ui.theme.CoverFlightRegistry
import com.nivak.player.ui.theme.appSharedElement
import com.nivak.player.ui.theme.expressivePopWiggle
import com.nivak.player.ui.theme.pressableScale
import com.nivak.player.ui.theme.rememberNivakHaptics
import com.nivak.player.ui.theme.stableStatusBarsPadding
import com.nivak.player.ui.ytmusic.ArtistHeroTitleOrLogo
import com.nivak.player.ui.ytmusic.rememberExtractedPageColors
import com.nivak.player.util.FormatUtils

/**
 * Unified local Library collection screen (Playlists, Albums, Artists, Folders, Mixes)
 * matching the Online Artist & Playlist pages:
 *  - Full-bleed cover artwork melting seamlessly into a continuous **solid** dominant cover color
 *  - Accent circular Play button + Shuffle pill
 *  - Sticky frosted top bar + Android Back gesture handling
 *  - Optional cover image picker for user-created playlists
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun SongCollectionScreen(
    title: String,
    subtitle: String,
    artworkUri: String?,
    songs: List<Song>,
    currentSongId: Long?,
    onBack: () -> Unit,
    onPlayAll: (List<Song>) -> Unit,
    onShufflePlay: (List<Song>) -> Unit,
    onPlaySong: (Song, List<Song>) -> Unit,
    onToggleLike: (Long) -> Unit,
    onSongMore: (Song) -> Unit,
    onPlayNextSong: (Song) -> Unit = {},
    onAddToQueueSong: (Song) -> Unit = {},
    onAddToPlaylistSong: (Song) -> Unit = {},
    onViewArtist: (String) -> Unit = {},
    onViewAlbum: (Song) -> Unit = {},
    modifier: Modifier = Modifier,
    onChangeCover: ((Uri) -> Unit)? = null,
    onRenameCollection: ((String) -> Unit)? = null,
    onRemoveSong: ((Song) -> Unit)? = null,
    onFixMatchSong: ((Song) -> Unit)? = null,
    onMoveSong: ((fromIndex: Int, toIndex: Int) -> Unit)? = null,
    onDeleteCollection: ((deleteOnYtMusicToo: Boolean) -> Unit)? = null,
    isSyncedWithYt: Boolean = false,
    sharedCoverKey: String? = null,
    isArtistHeader: Boolean = false,
    animatedArtistCanvasEnabled: Boolean = true,
    animatedArtworkOnMobileData: Boolean = false,
    onFetchPlaylistSuggestions: (suspend (excludedKeys: Set<String>) -> List<YtMusicItem>)? = null,
    onAddSuggestedTrack: ((YtMusicItem) -> Unit)? = null,
    onPlaySuggestedTrack: ((YtMusicItem) -> Unit)? = null
) {
    val resolvedArt = artworkUri ?: songs.firstOrNull { !it.artworkUri.isNullOrBlank() }?.artworkUri
    val flightCtx = androidx.compose.ui.platform.LocalContext.current
    val handleBack: () -> Unit = { onBack() }
    BackHandler { handleBack() }
    var videoBgColor by remember(title, isArtistHeader) { mutableStateOf<Color?>(null) }
    var artistLogoUrl by remember(title, isArtistHeader) { mutableStateOf<String?>(null) }
    val palette = rememberExtractedPageColors(
        imageUrl = resolvedArt,
        fallbackBg = Color(0xFF1F1D22),
        overrideBgColor = if (isArtistHeader) videoBgColor else null
    )
    val listState = rememberLazyListState()
    val haptics = rememberNivakHaptics()
    var showHeaderMenu by remember { mutableStateOf(false) }
    var headerMenuAnchor by remember { mutableStateOf<Offset?>(null) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }
    var renameDraft by remember(title) { mutableStateOf(title) }
    var playlistRowMenuTarget by remember { mutableStateOf<Pair<Int, Song>?>(null) }
    var playlistRowAnchor by remember { mutableStateOf<Offset?>(null) }
    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var suggestions by remember { mutableStateOf<List<YtMusicItem>>(emptyList()) }
    var isLoadingSuggestions by remember { mutableStateOf(false) }
    var dismissedSuggestionKeys by remember(title) { mutableStateOf<Set<String>>(emptySet()) }
    var suggestionRefreshNonce by remember { mutableStateOf(0) }
    val showSuggestionsSection = onFetchPlaylistSuggestions != null && onAddSuggestedTrack != null && searchQuery.isBlank()

    LaunchedEffect(songs.size, suggestionRefreshNonce, onFetchPlaylistSuggestions) {
        if (onFetchPlaylistSuggestions != null) {
            isLoadingSuggestions = suggestions.isEmpty()
            val fetched = runCatching { onFetchPlaylistSuggestions(dismissedSuggestionKeys) }.getOrDefault(emptyList())
            suggestions = fetched.filterNot { item ->
                val sig = "${item.title.lowercase()}::${item.artist.lowercase()}"
                item.id in dismissedSuggestionKeys || sig in dismissedSuggestionKeys
            }
            isLoadingSuggestions = false
        }
    }
    val searchFocusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val displayedSongs = remember(songs, searchQuery) {
        val q = searchQuery.trim()
        if (q.isBlank()) songs
        else songs.filter {
            it.title.contains(q, ignoreCase = true) ||
                it.artist.contains(q, ignoreCase = true) ||
                it.album.contains(q, ignoreCase = true)
        }
    }
    LaunchedEffect(showSearch) {
        if (showSearch) {
            listState.animateScrollToItem(index = 1, scrollOffset = -140)
            kotlinx.coroutines.delay(90L)
            runCatching {
                searchFocusRequester.requestFocus()
                keyboardController?.show()
            }
        } else {
            focusManager.clearFocus(force = true)
            keyboardController?.hide()
        }
    }
    val isHeroVisible by remember {
        derivedStateOf { listState.firstVisibleItemIndex == 0 }
    }
    val isScrolled by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 160 }
    }
    val topBarBgAlpha by animateFloatAsState(if (isScrolled) 0.90f else 0f, tween(220), label = "col_bar_alpha")

    val coverPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onChangeCover?.invoke(uri)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(palette.dominantBg)
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 164.dp)
        ) {
            item(key = "collection_hero") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(360.dp)
                        .then(
                            if (onChangeCover != null) {
                                Modifier.clickable {
                                    coverPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }
                            } else Modifier
                        )
                ) {
                    if (!resolvedArt.isNullOrBlank()) {
                        val heroReq = remember(resolvedArt) {
                            ImageRequest.Builder(flightCtx)
                                .data(resolvedArt)
                                .size(960)
                                .precision(Precision.INEXACT)
                                .build()
                        }
                        AsyncImage(
                            model = heroReq,
                            contentDescription = title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(modifier = Modifier.fillMaxSize().background(palette.dominantHighlight))
                    }
                    if (isArtistHeader) {
                        AnimatedArtistHeaderVideo(
                            artistName = title,
                            enabled = animatedArtistCanvasEnabled,
                            allowMobileData = animatedArtworkOnMobileData,
                            isHeroVisible = isHeroVisible,
                            onLogoResolved = { artistLogoUrl = it },
                            onVideoColorExtracted = { videoBgColor = it },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    // Smooth cover art melt straight into solid dominantBg
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colorStops = arrayOf(
                                        0.0f to Color.Black.copy(alpha = 0.24f),
                                        0.36f to Color.Transparent,
                                        0.62f to palette.dominantBg.copy(alpha = 0.62f),
                                        0.85f to palette.dominantBg.copy(alpha = 0.94f),
                                        1.0f to palette.dominantBg
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        if (isArtistHeader) {
                            ArtistHeroTitleOrLogo(
                                artistName = title,
                                logoUrl = artistLogoUrl
                            )
                        } else {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = subtitle.ifBlank { "${songs.size} tracks" },
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.72f),
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (onChangeCover != null) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(Color.White.copy(alpha = 0.14f))
                                    .padding(horizontal = 10.dp, vertical = 3.dp)
                            ) {
                                Icon(Icons.Rounded.Edit, null, tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(12.dp))
                                Text("Edit cover", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.85f))
                            }
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.14f))
                                    .border(0.75.dp, Color.White.copy(alpha = 0.20f), CircleShape)
                                    .expressivePopWiggle(enabled = songs.isNotEmpty())
                                    .clickable(enabled = songs.isNotEmpty()) { onShufflePlay(songs) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.Shuffle, contentDescription = "Shuffle", tint = Color.White, modifier = Modifier.size(21.dp))
                            }
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(palette.playAccent)
                                    .expressivePopWiggle(enabled = songs.isNotEmpty())
                                    .clickable(enabled = songs.isNotEmpty()) { onPlayAll(songs) }
                                    .padding(horizontal = 32.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = palette.playIconInk, modifier = Modifier.size(22.dp))
                                Text("Play", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = palette.playIconInk)
                            }
                        }
                    }
                }
            }

            if (showSearch) {
                item(key = "col_search_bar") {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search in collection…", color = Color.White.copy(alpha = 0.55f)) },
                        leadingIcon = { Icon(Icons.Rounded.Search, null, tint = Color.White.copy(alpha = 0.75f)) },
                        trailingIcon = {
                            IconButton(onClick = { searchQuery = ""; showSearch = false }) {
                                Icon(Icons.Rounded.Close, null, tint = Color.White.copy(alpha = 0.75f))
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(999.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = Color.White.copy(alpha = 0.12f),
                            unfocusedContainerColor = Color.White.copy(alpha = 0.08f),
                            focusedBorderColor = Color.White.copy(alpha = 0.35f),
                            unfocusedBorderColor = Color.Transparent,
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 8.dp)
                            .focusRequester(searchFocusRequester)
                    )
                }
            }

            if (displayedSongs.isEmpty()) {
                item(key = "empty_col") {
                    Text(
                        text = if (searchQuery.isBlank()) "No songs in this collection yet." else "No songs matching \"$searchQuery\".",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.7f),
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp)
                    )
                }
            } else {
                itemsIndexed(displayedSongs, key = { _, s -> "col_${s.id}" }) { idx, song ->
                    val isCurrent = song.id == currentSongId
                    val hasPlaylistTrackEditing = onRemoveSong != null || onMoveSong != null
                    var rowMoreAnchor by remember { mutableStateOf<Offset?>(null) }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateItem()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (isCurrent) palette.playAccent.copy(alpha = 0.14f) else Color.Transparent)
                            .combinedClickable(
                                onClick = { onPlaySong(song, songs) },
                                onLongClick = {
                                    haptics.tick()
                                    if (hasPlaylistTrackEditing) {
                                        playlistRowAnchor = rowMoreAnchor
                                        playlistRowMenuTarget = idx to song
                                    } else {
                                        onSongMore(song)
                                    }
                                }
                            )
                            .padding(start = 18.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AlbumArt(
                            artworkUri = song.artworkUri,
                            seed = "${song.title}-${song.artist}",
                            shape = RoundedCornerShape(9.dp),
                            maxSizePx = 192,
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = song.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.SemiBold,
                                color = if (isCurrent) palette.playAccent else Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = buildString {
                                    append(song.artist)
                                    if (song.durationMs > 0L) append(" • ${FormatUtils.formatDuration(song.durationMs)}")
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.68f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = { onToggleLike(song.id) }, modifier = Modifier.size(34.dp)) {
                            Icon(
                                imageVector = if (song.isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                contentDescription = "Like",
                                tint = if (song.isLiked) Color(0xFFFF4D6D) else Color.White.copy(alpha = 0.55f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = {
                                if (hasPlaylistTrackEditing) {
                                    playlistRowAnchor = rowMoreAnchor
                                    playlistRowMenuTarget = idx to song
                                } else {
                                    onSongMore(song)
                                }
                            },
                            modifier = Modifier
                                .size(36.dp)
                                .onGloballyPositioned { rowMoreAnchor = it.boundsInRoot().center }
                        ) {
                            Icon(
                                Icons.Rounded.MoreVert,
                                contentDescription = "More",
                                tint = Color.White.copy(alpha = 0.72f),
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            }

            if (showSuggestionsSection && (suggestions.isNotEmpty() || isLoadingSuggestions)) {
                item(key = "pl_suggestions_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 20.dp, end = 12.dp, top = 22.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Suggestions",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Text(
                                text = "Tap + to add • Swipe left or right to remove",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.62f)
                            )
                        }
                        IconButton(onClick = { suggestionRefreshNonce++ }) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Refresh suggestions",
                                tint = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
                itemsIndexed(suggestions, key = { _, sug -> "sug_${sug.id}_${sug.title}" }) { _, item ->
                    val dismissState = rememberSwipeToDismissBoxState(
                        confirmValueChange = { value ->
                            if (value == SwipeToDismissBoxValue.StartToEnd || value == SwipeToDismissBoxValue.EndToStart) {
                                haptics.tick()
                                val sig = "${item.title.lowercase()}::${item.artist.lowercase()}"
                                dismissedSuggestionKeys = dismissedSuggestionKeys + item.id + sig
                                suggestions = suggestions.filterNot { it.id == item.id }
                                true
                            } else {
                                false
                            }
                        }
                    )
                    SwipeToDismissBox(
                        state = dismissState,
                        enableDismissFromStartToEnd = true,
                        enableDismissFromEndToStart = true,
                        modifier = Modifier.animateItem(),
                        backgroundContent = {
                            val dir = dismissState.dismissDirection
                            val align = if (dir == SwipeToDismissBoxValue.StartToEnd) {
                                Alignment.CenterStart
                            } else {
                                Alignment.CenterEnd
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 16.dp, vertical = 2.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color(0xFFE53935).copy(alpha = 0.28f))
                                    .padding(horizontal = 20.dp),
                                contentAlignment = align
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Remove suggestion",
                                        tint = Color(0xFFFF8A80),
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Remove",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color(0xFFFF8A80)
                                    )
                                }
                            }
                        }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(palette.dominantBg)
                                .clickable { onPlaySuggestedTrack?.invoke(item) }
                                .padding(start = 18.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AlbumArt(
                                artworkUri = item.artworkUrl,
                                seed = "${item.title}-${item.artist}",
                                shape = RoundedCornerShape(9.dp),
                                maxSizePx = 192,
                                modifier = Modifier.size(48.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = buildString {
                                        append(item.artist.ifBlank { "YouTube Music" })
                                        if (item.durationSec > 0) append(" • ${FormatUtils.formatDuration(item.durationSec * 1000L)}")
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.68f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.16f))
                                    .border(0.75.dp, Color.White.copy(alpha = 0.24f), CircleShape)
                                    .pressableScale(0.88f)
                                    .clickable {
                                        haptics.tick()
                                        suggestions = suggestions.filterNot { it.id == item.id }
                                        onAddSuggestedTrack.invoke(item)
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = "Add to playlist",
                                    tint = Color.White,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Top floating / sticky frosted bar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.dominantBg.copy(alpha = topBarBgAlpha))
        ) {
            Column(modifier = Modifier.fillMaxWidth().stableStatusBarsPadding()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.14f))
                            .border(0.75.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                            .pressableScale(0.88f)
                            .clickable(onClick = handleBack),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                    if (isScrolled) {
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color.White.copy(alpha = 0.14f))
                            .border(0.75.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(999.dp))
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { showSearch = !showSearch },
                            modifier = Modifier.size(38.dp)
                        ) {
                            Icon(Icons.Rounded.Search, contentDescription = "Search in collection", tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                        IconButton(
                            onClick = { showHeaderMenu = true },
                            modifier = Modifier
                                .size(38.dp)
                                .onGloballyPositioned { headerMenuAnchor = it.boundsInRoot().center }
                        ) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = "Collection options", tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                    }
                }
                if (isScrolled) {
                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                }
            }
        }

        NivakContextMenu(
            expanded = showHeaderMenu,
            onDismiss = { showHeaderMenu = false },
            anchorInRoot = headerMenuAnchor,
            title = title,
            actions = buildList {
                if (songs.isNotEmpty()) {
                    add(ContextMenuAction("Play all", Icons.Rounded.PlayArrow) { onPlayAll(songs) })
                    add(ContextMenuAction("Shuffle", Icons.Rounded.Shuffle) { onShufflePlay(songs) })
                }
                if (onChangeCover != null) {
                    add(ContextMenuAction("Edit cover image", Icons.Rounded.Edit, dividerBefore = songs.isNotEmpty()) {
                        coverPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    })
                }
                if (onRenameCollection != null) {
                    add(ContextMenuAction("Rename playlist", Icons.Rounded.Edit) {
                        renameDraft = title
                        showRenameDialog = true
                    })
                }
                if (onDeleteCollection != null) {
                    add(ContextMenuAction("Delete playlist", Icons.Rounded.DeleteOutline, isDestructive = true, dividerBefore = true) {
                        showDeleteConfirmDialog = true
                    })
                }
            }
        )

        playlistRowMenuTarget?.let { (rowIdx, rowSong) ->
            NivakContextMenu(
                expanded = true,
                onDismiss = { playlistRowMenuTarget = null },
                anchorInRoot = playlistRowAnchor,
                title = rowSong.title,
                actions = buildList {
                    add(ContextMenuAction("Play next", Icons.AutoMirrored.Rounded.PlaylistPlay) {
                        onPlayNextSong(rowSong)
                    })
                    add(ContextMenuAction("Add to queue", Icons.AutoMirrored.Rounded.QueueMusic) {
                        onAddToQueueSong(rowSong)
                    })
                    add(ContextMenuAction("Add to playlist", Icons.AutoMirrored.Rounded.PlaylistAdd, dividerBefore = true) {
                        onAddToPlaylistSong(rowSong)
                    })
                    if (rowSong.artist.isNotBlank()) {
                        add(ContextMenuAction("View artist", Icons.Rounded.Person) {
                            onViewArtist(rowSong.artist)
                        })
                    }
                    if (rowSong.album.isNotBlank()) {
                        add(ContextMenuAction("View album", Icons.Rounded.Album) {
                            onViewAlbum(rowSong)
                        })
                    }
                    if (onMoveSong != null) {
                        if (rowIdx > 0) {
                            add(ContextMenuAction("Move up", Icons.Rounded.KeyboardArrowUp, dividerBefore = true) {
                                onMoveSong(rowIdx, rowIdx - 1)
                            })
                        }
                        if (rowIdx < songs.lastIndex) {
                            add(ContextMenuAction("Move down", Icons.Rounded.KeyboardArrowDown) {
                                onMoveSong(rowIdx, rowIdx + 1)
                            })
                        }
                    }
                    if (onRemoveSong != null) {
                        add(ContextMenuAction("Remove from playlist", Icons.Rounded.DeleteOutline, isDestructive = true, dividerBefore = onMoveSong == null) {
                            onRemoveSong(rowSong)
                        })
                    }
                    if (onFixMatchSong != null) {
                        add(ContextMenuAction("Fix match", Icons.Rounded.FindReplace, dividerBefore = true) {
                            onFixMatchSong(rowSong)
                        })
                    }
                    add(ContextMenuAction("Song info", Icons.Rounded.MoreVert, dividerBefore = true) {
                        onSongMore(rowSong)
                    })
                }
            )
        }

        if (showRenameDialog && onRenameCollection != null) {
            val tokens = com.nivak.player.ui.theme.NivakThemeTokens.colors
            AlertDialog(
                onDismissRequest = { showRenameDialog = false },
                containerColor = tokens.dialogBg,
                title = { Text("Rename playlist", color = tokens.textPrimary) },
                text = {
                    OutlinedTextField(
                        value = renameDraft,
                        onValueChange = { renameDraft = it },
                        singleLine = true,
                        label = { Text("Playlist name") },
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            onRenameCollection(renameDraft.trim())
                            showRenameDialog = false
                        },
                        enabled = renameDraft.isNotBlank()
                    ) { Text("Save") }
                },
                dismissButton = {
                    TextButton(onClick = { showRenameDialog = false }) { Text("Cancel") }
                }
            )
        }

        if (showDeleteConfirmDialog && onDeleteCollection != null) {
            val tokens = com.nivak.player.ui.theme.NivakThemeTokens.colors
            AlertDialog(
                onDismissRequest = { showDeleteConfirmDialog = false },
                containerColor = tokens.dialogBg,
                title = { Text("Delete \"$title\"?", color = tokens.textPrimary) },
                text = {
                    Text(
                        text = if (isSyncedWithYt) {
                            "This playlist is synced with YouTube Music. Remove it only from Nivak Player, or delete it on YouTube Music too?"
                        } else {
                            "Remove \"$title\" from your library?"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textMuted
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        showDeleteConfirmDialog = false
                        onDeleteCollection(isSyncedWithYt)
                    }) {
                        Text(
                            text = if (isSyncedWithYt) "Delete on YT Music too" else "Delete",
                            color = Color(0xFFFF5A5F),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                },
                dismissButton = {
                    Row {
                        TextButton(onClick = { showDeleteConfirmDialog = false }) {
                            Text("Cancel", color = tokens.textSecondary)
                        }
                        if (isSyncedWithYt) {
                            TextButton(onClick = {
                                showDeleteConfirmDialog = false
                                onDeleteCollection(false)
                            }) {
                                Text("Nivak only", color = tokens.accent)
                            }
                        }
                    }
                }
            )
        }
    }
}
