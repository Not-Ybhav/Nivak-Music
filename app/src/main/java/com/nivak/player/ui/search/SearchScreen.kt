package com.nivak.player.ui.search

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NorthWest
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nivak.player.data.addons.AddonSearchResults
import com.nivak.player.data.addons.AddonSearchTrack
import com.nivak.player.data.ytmusic.OnlineSearchFilter
import com.nivak.player.data.ytmusic.YtMusicItem
import com.nivak.player.data.ytmusic.YtMusicItemKind
import com.nivak.player.data.ytmusic.YtMusicSearchResponse
import com.nivak.player.domain.model.Album
import com.nivak.player.domain.model.Artist
import com.nivak.player.domain.model.Playlist
import com.nivak.player.domain.model.SearchResult
import com.nivak.player.domain.model.Song
import com.nivak.player.domain.search.FuzzySearchEngine
import com.nivak.player.ui.addons.SearchErrorState
import com.nivak.player.ui.addons.SearchSection
import com.nivak.player.ui.components.AlbumArt
import com.nivak.player.ui.components.ContextMenuAction
import com.nivak.player.ui.components.NivakContextMenu
import com.nivak.player.ui.theme.NivakThemeTokens
import com.nivak.player.ui.theme.pressableScale
import com.nivak.player.util.FormatUtils
import kotlinx.coroutines.delay

private enum class SearchTab(val label: String) {
    ALL("All"), SONGS("Songs"), ARTISTS("Artists"), ALBUMS("Albums"), PLAYLISTS("Playlists")
}

private sealed interface SearchMenuTarget {
    data class Yt(val item: YtMusicItem, val anchor: Offset?) : SearchMenuTarget
    data class Addon(val track: AddonSearchTrack, val anchor: Offset?) : SearchMenuTarget
    data class Local(val song: Song, val anchor: Offset?) : SearchMenuTarget
}

private sealed interface LocalTopResult {
    data class SongHit(val song: Song) : LocalTopResult
    data class ArtistHit(val artist: Artist) : LocalTopResult
    data class AlbumHit(val album: Album) : LocalTopResult
    data class PlaylistHit(val playlist: Playlist) : LocalTopResult
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    query: String,
    results: SearchResult,
    isSearching: Boolean,
    recentSearches: List<String>,
    recommendedQueries: List<String>,
    currentSongId: Long?,
    listState: LazyListState,
    onQueryChange: (String) -> Unit,
    onSubmitQuery: (String) -> Unit,
    onDeleteRecent: (String) -> Unit,
    onClearRecent: () -> Unit,
    onPlaySong: (Song, List<Song>) -> Unit,
    onOpenArtist: (Artist) -> Unit,
    onOpenAlbum: (Album) -> Unit,
    onOpenPlaylist: (Playlist) -> Unit,
    onSongMore: (Song) -> Unit,
    onToggleLikeLocalSong: (Song) -> Unit = {},
    onPlayNextLocalSong: (Song) -> Unit = {},
    onAddToQueueLocalSong: (Song) -> Unit = {},
    onAddToPlaylistLocalSong: (Song) -> Unit = {},
    modifier: Modifier = Modifier,
    searchSection: SearchSection = SearchSection.YOUTUBE,
    onSearchSectionChange: (SearchSection) -> Unit = {},
    searchFocusTrigger: Int = 0,
    searchSuggestions: List<String> = emptyList(),
    ytSearchError: SearchErrorState = SearchErrorState.NONE,
    addonSearchError: SearchErrorState = SearchErrorState.NONE,
    onRetryOnlineSearch: () -> Unit = {},
    onlineResults: AddonSearchResults = AddonSearchResults(),
    isSearchingOnline: Boolean = false,
    onSearchOnline: (String) -> Unit = {},
    onStreamOnlineTrack: (AddonSearchTrack) -> Unit = {},
    onDownloadOnlineTrack: (AddonSearchTrack) -> Unit = {},
    onOpenAddonsSettings: () -> Unit = {},
    onlineSearchFilter: OnlineSearchFilter = OnlineSearchFilter.ALL,
    onSelectOnlineFilter: (OnlineSearchFilter) -> Unit = {},
    ytSearchResults: YtMusicSearchResponse = YtMusicSearchResponse(),
    likedOnlineKeys: Set<String> = emptySet(),
    onPlayYtItem: (YtMusicItem) -> Unit = {},
    onDownloadYtItem: (YtMusicItem) -> Unit = {},
    onToggleLikeYtItem: (YtMusicItem) -> Unit = {},
    onPlayNextYtItem: (YtMusicItem) -> Unit = {},
    onAddToQueueYtItem: (YtMusicItem) -> Unit = {},
    onAddToPlaylistYtItem: (YtMusicItem) -> Unit = {},
    onToggleLikeAddonTrack: (AddonSearchTrack) -> Unit = {},
    onPlayNextAddonTrack: (AddonSearchTrack) -> Unit = {},
    onAddToQueueAddonTrack: (AddonSearchTrack) -> Unit = {},
    onAddToPlaylistAddonTrack: (AddonSearchTrack) -> Unit = {}
) {
    val tokens = NivakThemeTokens.colors
    var localTab by remember { mutableStateOf(SearchTab.ALL) }
    var activeMenu by remember { mutableStateOf<SearchMenuTarget?>(null) }

    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    LaunchedEffect(searchFocusTrigger) {
        if (searchFocusTrigger > 0) {
            delay(80L)
            runCatching {
                focusRequester.requestFocus()
                keyboardController?.show()
            }
        }
    }

    val localTop = remember(query, results) {
        if (query.isBlank() || searchSection != SearchSection.LIBRARY) null
        else pickLocalTopResult(query, results)
    }

    val isOnlineSection = searchSection != SearchSection.LIBRARY

    fun runSearchNow(text: String, saveHistory: Boolean = false) {
        onQueryChange(text)
        if (saveHistory && text.isNotBlank()) onSubmitQuery(text)
        if (searchSection != SearchSection.LIBRARY) onSearchOnline(text)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(tokens.background)
    ) {
        // Header + Search Input Field
        Text(
            text = "Search",
            style = MaterialTheme.typography.displaySmall,
            color = tokens.textPrimary,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 10.dp)
        )

        OutlinedTextField(
            value = query,
            onValueChange = { runSearchNow(it, saveHistory = false) },
            placeholder = {
                Text(
                    when (searchSection) {
                        SearchSection.YOUTUBE -> "Artists, songs, albums, playlists…"
                        SearchSection.LIBRARY -> "Search your offline library…"
                        SearchSection.ADDONS -> "Search lossless streams via addons…"
                    },
                    color = tokens.textMuted
                )
            },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = tokens.textMuted) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { runSearchNow("", saveHistory = false) }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Clear search", tint = tokens.textSecondary)
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(999.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = tokens.surfaceElevated,
                unfocusedContainerColor = tokens.surfaceElevated,
                focusedBorderColor = tokens.accent.copy(alpha = 0.65f),
                unfocusedBorderColor = tokens.divider,
                focusedTextColor = tokens.textPrimary,
                unfocusedTextColor = tokens.textPrimary,
                cursorColor = tokens.accent
            ),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = {
                runSearchNow(query, saveHistory = true)
                keyboardController?.hide()
            }),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .focusRequester(focusRequester)
        )

        Spacer(modifier = Modifier.height(10.dp))

        // Full-width 3-segment source selector matching reference: [ YouTube | Library | Addons ]
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(tokens.surfaceElevated)
                .border(0.75.dp, tokens.divider, RoundedCornerShape(999.dp))
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            SearchSection.entries.forEach { section ->
                val selected = searchSection == section
                val pillBg by animateColorAsState(
                    if (selected) tokens.chipActiveBg else Color.Transparent,
                    tween(180),
                    label = "src_tab_bg"
                )
                val pillFg by animateColorAsState(
                    if (selected) tokens.chipActiveFg else tokens.textMuted,
                    tween(180),
                    label = "src_tab_fg"
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(999.dp))
                        .background(pillBg)
                        .pressableScale(pressedScale = 0.96f)
                        .clickable { onSearchSectionChange(section) }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = section.label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = pillFg,
                        maxLines = 1
                    )
                }
            }
        }

        // Loading indicator bar
        if ((isOnlineSection && isSearchingOnline) || (!isOnlineSection && isSearching)) {
            LinearProgressIndicator(
                color = tokens.accent,
                trackColor = tokens.surfaceHighest,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 28.dp, vertical = 6.dp)
                    .height(2.dp)
                    .clip(CircleShape)
            )
        } else {
            Spacer(modifier = Modifier.height(6.dp))
        }

        // Filter Chips row (All / Songs / Artists / Albums / Playlists) for YouTube & Library
        if (query.isNotBlank() && searchSection != SearchSection.ADDONS) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (searchSection == SearchSection.YOUTUBE) {
                    items(OnlineSearchFilter.entries) { filter ->
                        val isSelected = onlineSearchFilter == filter
                        val bg by animateColorAsState(if (isSelected) tokens.chipActiveBg else tokens.chipInactiveBg, tween(160), label = "of_bg")
                        val fg by animateColorAsState(if (isSelected) tokens.chipActiveFg else tokens.chipInactiveFg, tween(160), label = "of_fg")
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(bg)
                                .pressableScale(pressedScale = 0.93f)
                                .clickable { onSelectOnlineFilter(filter) }
                                .padding(horizontal = 14.dp, vertical = 6.dp)
                        ) {
                            Text(filter.label, style = MaterialTheme.typography.labelLarge, color = fg)
                        }
                    }
                } else {
                    items(SearchTab.entries) { tab ->
                        val isSelected = localTab == tab
                        val bg by animateColorAsState(if (isSelected) tokens.chipActiveBg else tokens.chipInactiveBg, tween(160), label = "lt_bg")
                        val fg by animateColorAsState(if (isSelected) tokens.chipActiveFg else tokens.chipInactiveFg, tween(160), label = "lt_fg")
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(bg)
                                .pressableScale(pressedScale = 0.93f)
                                .clickable { localTab = tab }
                                .padding(horizontal = 14.dp, vertical = 6.dp)
                        ) {
                            Text(tab.label, style = MaterialTheme.typography.labelLarge, color = fg)
                        }
                    }
                }
            }
        }

        // Main Scrollable Content
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 4.dp, bottom = 156.dp)
        ) {
            if (query.isBlank()) {
                // 1. Recent Searches (newest first, X per item, Clear all button)
                if (recentSearches.isNotEmpty()) {
                    item(key = "recent_header") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Recent searches", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = tokens.textPrimary)
                            TextButton(onClick = onClearRecent) {
                                Text("Clear all", color = tokens.textSecondary)
                            }
                        }
                    }
                    items(recentSearches, key = { "rec_${it.lowercase()}" }) { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    runSearchNow(item, saveHistory = true)
                                    keyboardController?.hide()
                                }
                                .padding(horizontal = 20.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.History, contentDescription = null, tint = tokens.textMuted, modifier = Modifier.size(19.dp))
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = item,
                                style = MaterialTheme.typography.bodyLarge,
                                color = tokens.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { onDeleteRecent(item) }, modifier = Modifier.size(30.dp)) {
                                Icon(Icons.Rounded.Close, contentDescription = "Remove from history", tint = tokens.textMuted, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }

                // 2. Recommended Chips / Quick Addon Setup Hint when query empty
                if (recommendedQueries.isNotEmpty()) {
                    item(key = "suggested_header") {
                        Text(
                            text = "Suggested",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = tokens.textPrimary,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
                        )
                    }
                    item(key = "suggested_chips") {
                        FlowRow(
                            modifier = Modifier.padding(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            recommendedQueries.forEach { rec ->
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(tokens.chipInactiveBg)
                                        .border(0.75.dp, tokens.divider, RoundedCornerShape(999.dp))
                                        .pressableScale(pressedScale = 0.93f)
                                        .clickable {
                                            runSearchNow(rec, saveHistory = true)
                                            keyboardController?.hide()
                                        }
                                        .padding(horizontal = 14.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.TrendingUp, null, tint = tokens.textMuted, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(rec, style = MaterialTheme.typography.labelLarge, color = tokens.chipInactiveFg)
                                }
                            }
                        }
                    }
                }

                if (searchSection == SearchSection.ADDONS) {
                    item(key = "addons_manage_btn") {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(top = 18.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            TextButton(onClick = onOpenAddonsSettings) {
                                Text("Manage Addons & Account", color = tokens.accent)
                            }
                        }
                    }
                }
            } else {
                // Typing Autocomplete Suggestions (Search "<query>" + top suggestions with arrow fill)
                val suggestionsToShow = when (searchSection) {
                    SearchSection.LIBRARY -> {
                        val localHints = (results.artists.take(2).map { it.name } + results.songs.take(2).map { it.title })
                            .filter { !it.equals(query.trim(), ignoreCase = true) }
                            .distinct()
                        localHints
                    }
                    else -> searchSuggestions.filter { !it.equals(query.trim(), ignoreCase = true) }.take(4)
                }

                if (suggestionsToShow.isNotEmpty() || isOnlineSection) {
                    item(key = "sug_direct") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    runSearchNow(query, saveHistory = true)
                                    keyboardController?.hide()
                                }
                                .padding(horizontal = 20.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Search, contentDescription = null, tint = tokens.textMuted, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = "Search \"$query\"",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                                color = tokens.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    items(suggestionsToShow, key = { "sug_$it" }) { suggestion ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    runSearchNow(suggestion, saveHistory = true)
                                    keyboardController?.hide()
                                }
                                .padding(start = 20.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Search, contentDescription = null, tint = tokens.textMuted, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = suggestion,
                                style = MaterialTheme.typography.bodyLarge,
                                color = tokens.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { runSearchNow(suggestion, saveHistory = false) },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.NorthWest,
                                    contentDescription = "Fill search box",
                                    tint = tokens.textSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                when (searchSection) {
                    SearchSection.YOUTUBE -> {
                        if (ytSearchError == SearchErrorState.NO_INTERNET && ytSearchResults.isEmpty) {
                            item(key = "yt_offline") {
                                NoInternetStateCard(onRetry = onRetryOnlineSearch)
                            }
                        } else if (!isSearchingOnline && ytSearchResults.isEmpty && ytSearchError == SearchErrorState.NONE) {
                            item(key = "yt_empty") {
                                EmptySearchStateCard(query = query)
                            }
                        } else {
                            // Top Result Spotlight Card (Artist, Song, Album, or Playlist)
                            val top = ytSearchResults.topResult
                            if (onlineSearchFilter == OnlineSearchFilter.ALL && top != null) {
                                item(key = "yt_top_hdr") {
                                    SearchSectionHeader(title = "Top result")
                                }
                                item(key = "yt_top_card") {
                                    YtTopResultRow(
                                        item = top,
                                        isLiked = top.id in likedOnlineKeys,
                                        onClick = {
                                            onSubmitQuery(query)
                                            onPlayYtItem(top)
                                        },
                                        onToggleLike = { onToggleLikeYtItem(top) },
                                        onMoreClick = { anchor -> activeMenu = SearchMenuTarget.Yt(top, anchor) }
                                    )
                                }
                            }

                            val showSongs = onlineSearchFilter == OnlineSearchFilter.ALL || onlineSearchFilter == OnlineSearchFilter.SONGS
                            val showArtists = onlineSearchFilter == OnlineSearchFilter.ALL || onlineSearchFilter == OnlineSearchFilter.ARTISTS
                            val showAlbums = onlineSearchFilter == OnlineSearchFilter.ALL || onlineSearchFilter == OnlineSearchFilter.ALBUMS
                            val showPlaylists = onlineSearchFilter == OnlineSearchFilter.ALL || onlineSearchFilter == OnlineSearchFilter.PLAYLISTS

                            // Avoid repeating Top result as first duplicate item inside its group on All filter
                            val topId = if (onlineSearchFilter == OnlineSearchFilter.ALL) top?.id else null
                            val songsList = ytSearchResults.songs.filterNot { it.id == topId && top?.kind == YtMusicItemKind.SONG }
                            val artistsList = ytSearchResults.artists.filterNot { (it.browseId ?: it.id) == (top?.browseId ?: topId) && top?.kind == YtMusicItemKind.ARTIST }
                            val albumsList = ytSearchResults.albums.filterNot { (it.browseId ?: it.id) == (top?.browseId ?: topId) && top?.kind == YtMusicItemKind.ALBUM }
                            val playlistsList = ytSearchResults.playlists.filterNot { (it.browseId ?: it.id) == (top?.browseId ?: topId) && top?.kind == YtMusicItemKind.PLAYLIST }

                            if (showSongs && songsList.isNotEmpty()) {
                                val displayedSongs = if (onlineSearchFilter == OnlineSearchFilter.ALL) songsList.take(5) else songsList
                                item(key = "yt_hdr_songs") {
                                    SearchSectionHeader(
                                        title = "Songs",
                                        showAll = onlineSearchFilter == OnlineSearchFilter.ALL && songsList.size > 4,
                                        onShowAll = { onSelectOnlineFilter(OnlineSearchFilter.SONGS) }
                                    )
                                }
                                items(displayedSongs, key = { "yt_s_${it.id}" }) { songItem ->
                                    SearchSongActionRow(
                                        title = songItem.title,
                                        subtitle = buildCleanYtSongSubtitle(songItem),
                                        artworkUri = songItem.artworkUrl,
                                        seed = songItem.title,
                                        isLiked = songItem.id in likedOnlineKeys,
                                        onClick = {
                                            onSubmitQuery(query)
                                            onPlayYtItem(songItem)
                                        },
                                        onToggleLike = { onToggleLikeYtItem(songItem) },
                                        onMoreClick = { anchor -> activeMenu = SearchMenuTarget.Yt(songItem, anchor) }
                                    )
                                }
                            }

                            if (showArtists && artistsList.isNotEmpty()) {
                                val displayedArtists = if (onlineSearchFilter == OnlineSearchFilter.ALL) artistsList.take(4) else artistsList
                                item(key = "yt_hdr_artists") {
                                    SearchSectionHeader(
                                        title = "Artists",
                                        showAll = onlineSearchFilter == OnlineSearchFilter.ALL && artistsList.size > 3,
                                        onShowAll = { onSelectOnlineFilter(OnlineSearchFilter.ARTISTS) }
                                    )
                                }
                                items(displayedArtists, key = { "yt_ar_${it.browseId ?: it.id}" }) { artist ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                onSubmitQuery(query)
                                                onPlayYtItem(artist)
                                            }
                                            .padding(horizontal = 20.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        AlbumArt(artworkUri = artist.artworkUrl, seed = artist.title, shape = CircleShape, modifier = Modifier.size(48.dp))
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(artist.title, style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(artist.subtitle.ifBlank { "Artist" }, style = MaterialTheme.typography.bodySmall, color = tokens.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                }
                            }

                            if (showAlbums && albumsList.isNotEmpty()) {
                                val displayedAlbums = if (onlineSearchFilter == OnlineSearchFilter.ALL) albumsList.take(4) else albumsList
                                item(key = "yt_hdr_albums") {
                                    SearchSectionHeader(
                                        title = "Albums",
                                        showAll = onlineSearchFilter == OnlineSearchFilter.ALL && albumsList.size > 3,
                                        onShowAll = { onSelectOnlineFilter(OnlineSearchFilter.ALBUMS) }
                                    )
                                }
                                items(displayedAlbums, key = { "yt_al_${it.browseId ?: it.id}" }) { album ->
                                    SearchSongActionRow(
                                        title = album.title,
                                        subtitle = album.subtitle.ifBlank { album.artist.ifBlank { "Album" } },
                                        artworkUri = album.artworkUrl,
                                        seed = album.title,
                                        isLiked = album.id in likedOnlineKeys,
                                        onClick = {
                                            onSubmitQuery(query)
                                            onPlayYtItem(album)
                                        },
                                        onToggleLike = { onToggleLikeYtItem(album) },
                                        onMoreClick = { anchor -> activeMenu = SearchMenuTarget.Yt(album, anchor) }
                                    )
                                }
                            }

                            if (showPlaylists && playlistsList.isNotEmpty()) {
                                val displayedPlaylists = if (onlineSearchFilter == OnlineSearchFilter.ALL) playlistsList.take(4) else playlistsList
                                item(key = "yt_hdr_playlists") {
                                    SearchSectionHeader(
                                        title = "Playlists",
                                        showAll = onlineSearchFilter == OnlineSearchFilter.ALL && playlistsList.size > 3,
                                        onShowAll = { onSelectOnlineFilter(OnlineSearchFilter.PLAYLISTS) }
                                    )
                                }
                                items(displayedPlaylists, key = { "yt_pl_${it.browseId ?: it.id}" }) { pl ->
                                    SearchSongActionRow(
                                        title = pl.title,
                                        subtitle = pl.subtitle.ifBlank { "Playlist" },
                                        artworkUri = pl.artworkUrl,
                                        seed = pl.title,
                                        isLiked = pl.id in likedOnlineKeys,
                                        onClick = {
                                            onSubmitQuery(query)
                                            onPlayYtItem(pl)
                                        },
                                        onToggleLike = { onToggleLikeYtItem(pl) },
                                        onMoreClick = { anchor -> activeMenu = SearchMenuTarget.Yt(pl, anchor) }
                                    )
                                }
                            }
                        }
                    }

                    SearchSection.ADDONS -> {
                        val visibleErrors = onlineResults.errors.filter {
                            it.isNotBlank() && !it.equals("null", true) && !it.trim().endsWith(": null", true)
                        }
                        if (addonSearchError == SearchErrorState.NO_INTERNET && onlineResults.tracks.isEmpty()) {
                            item(key = "add_offline") {
                                NoInternetStateCard(onRetry = onRetryOnlineSearch)
                            }
                        } else if (!isSearchingOnline && onlineResults.tracks.isEmpty() && visibleErrors.isEmpty()) {
                            item(key = "add_empty") {
                                EmptySearchStateCard(
                                    query = query,
                                    hint = "Make sure at least one Lossless addon is enabled in Addons settings."
                                )
                            }
                        } else {
                            visibleErrors.forEachIndexed { idx, err ->
                                item(key = "add_err_$idx") {
                                    Text(
                                        text = err,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFFFF6B6B),
                                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
                                    )
                                }
                            }

                            val addonTop = onlineResults.tracks.firstOrNull()
                            if (addonTop != null) {
                                item(key = "add_top_hdr") { SearchSectionHeader(title = "Top result") }
                                item(key = "add_top_card") {
                                    val key = "${addonTop.addonId}:${addonTop.trackId}"
                                    SearchSongActionRow(
                                        title = addonTop.title,
                                        subtitle = buildString {
                                            append(addonTop.artist)
                                            if (addonTop.qualityBadge.isNotBlank()) append(" • ${addonTop.qualityBadge}")
                                            if (addonTop.addonName.isNotBlank()) append(" • ${addonTop.addonName}")
                                        },
                                        artworkUri = addonTop.artworkUrl,
                                        seed = addonTop.title,
                                        isLiked = key in likedOnlineKeys,
                                        onClick = {
                                            onSubmitQuery(query)
                                            onStreamOnlineTrack(addonTop)
                                        },
                                        onToggleLike = { onToggleLikeAddonTrack(addonTop) },
                                        onMoreClick = { anchor -> activeMenu = SearchMenuTarget.Addon(addonTop, anchor) }
                                    )
                                }
                            }

                            val remainingAddons = onlineResults.tracks.drop(1)
                            if (remainingAddons.isNotEmpty()) {
                                item(key = "add_songs_hdr") { SearchSectionHeader(title = "Songs") }
                                items(remainingAddons, key = { "add_tr_${it.addonId}_${it.trackId}" }) { track ->
                                    val key = "${track.addonId}:${track.trackId}"
                                    SearchSongActionRow(
                                        title = track.title,
                                        subtitle = buildString {
                                            append(track.artist)
                                            if (track.durationMs > 0L) append(" • ${FormatUtils.formatDuration(track.durationMs)}")
                                            if (track.qualityBadge.isNotBlank()) append(" • ${track.qualityBadge}")
                                            append(" • ${track.addonName}")
                                        },
                                        artworkUri = track.artworkUrl,
                                        seed = track.title,
                                        isLiked = key in likedOnlineKeys,
                                        onClick = {
                                            onSubmitQuery(query)
                                            onStreamOnlineTrack(track)
                                        },
                                        onToggleLike = { onToggleLikeAddonTrack(track) },
                                        onMoreClick = { anchor -> activeMenu = SearchMenuTarget.Addon(track, anchor) }
                                    )
                                }
                            }
                        }
                    }

                    SearchSection.LIBRARY -> {
                        if (results.isEmpty && !isSearching) {
                            item(key = "loc_empty") {
                                EmptySearchStateCard(
                                    query = query,
                                    hint = "Try searching another song, artist, album, or playlist in your library."
                                )
                            }
                        } else {
                            if (localTab == SearchTab.ALL && localTop != null) {
                                item(key = "loc_top_hdr") { SearchSectionHeader(title = "Top result") }
                                item(key = "loc_top_card") {
                                    when (localTop) {
                                        is LocalTopResult.ArtistHit -> {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable {
                                                        onSubmitQuery(query)
                                                        onOpenArtist(localTop.artist)
                                                    }
                                                    .padding(horizontal = 20.dp, vertical = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                AlbumArt(artworkUri = localTop.artist.artworkUri, seed = localTop.artist.name, shape = CircleShape, modifier = Modifier.size(56.dp))
                                                Spacer(modifier = Modifier.width(14.dp))
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(localTop.artist.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = tokens.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                    Text("Artist • ${localTop.artist.songCount} songs", style = MaterialTheme.typography.bodySmall, color = tokens.textMuted)
                                                }
                                            }
                                        }
                                        is LocalTopResult.AlbumHit -> {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable {
                                                        onSubmitQuery(query)
                                                        onOpenAlbum(localTop.album)
                                                    }
                                                    .padding(horizontal = 20.dp, vertical = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                AlbumArt(artworkUri = localTop.album.artworkUri, seed = localTop.album.title, shape = RoundedCornerShape(12.dp), modifier = Modifier.size(56.dp))
                                                Spacer(modifier = Modifier.width(14.dp))
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(localTop.album.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = tokens.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                    Text("Album • ${localTop.album.artist}", style = MaterialTheme.typography.bodySmall, color = tokens.textMuted)
                                                }
                                            }
                                        }
                                        is LocalTopResult.PlaylistHit -> {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable {
                                                        onSubmitQuery(query)
                                                        onOpenPlaylist(localTop.playlist)
                                                    }
                                                    .padding(horizontal = 20.dp, vertical = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                AlbumArt(artworkUri = localTop.playlist.coverUri ?: localTop.playlist.fallbackArtworkUri, seed = localTop.playlist.name, shape = RoundedCornerShape(12.dp), modifier = Modifier.size(56.dp))
                                                Spacer(modifier = Modifier.width(14.dp))
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(localTop.playlist.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = tokens.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                    Text("Playlist • ${localTop.playlist.songCount} songs", style = MaterialTheme.typography.bodySmall, color = tokens.textMuted)
                                                }
                                            }
                                        }
                                        is LocalTopResult.SongHit -> {
                                            SearchSongActionRow(
                                                title = localTop.song.title,
                                                subtitle = localTop.song.artist,
                                                artworkUri = localTop.song.artworkUri,
                                                seed = "${localTop.song.title}-${localTop.song.artist}",
                                                isLiked = localTop.song.isLiked,
                                                isPlaying = localTop.song.id == currentSongId,
                                                onClick = {
                                                    onSubmitQuery(query)
                                                    onPlaySong(localTop.song, results.songs)
                                                },
                                                onToggleLike = { onToggleLikeLocalSong(localTop.song) },
                                                onMoreClick = { anchor -> activeMenu = SearchMenuTarget.Local(localTop.song, anchor) }
                                            )
                                        }
                                    }
                                }
                            }

                            val dedupSongs = if (localTab == SearchTab.ALL && localTop is LocalTopResult.SongHit) {
                                results.songs.filterNot { it.id == localTop.song.id }
                            } else results.songs
                            val dedupArtists = if (localTab == SearchTab.ALL && localTop is LocalTopResult.ArtistHit) {
                                results.artists.filterNot { it.name == localTop.artist.name }
                            } else results.artists
                            val dedupAlbums = if (localTab == SearchTab.ALL && localTop is LocalTopResult.AlbumHit) {
                                results.albums.filterNot { it.key == localTop.album.key }
                            } else results.albums
                            val dedupPlaylists = if (localTab == SearchTab.ALL && localTop is LocalTopResult.PlaylistHit) {
                                results.playlists.filterNot { it.id == localTop.playlist.id }
                            } else results.playlists

                            if ((localTab == SearchTab.ALL || localTab == SearchTab.SONGS) && dedupSongs.isNotEmpty()) {
                                val shown = if (localTab == SearchTab.ALL) dedupSongs.take(6) else dedupSongs
                                item(key = "loc_h_songs") {
                                    SearchSectionHeader(
                                        title = "Songs",
                                        showAll = localTab == SearchTab.ALL && dedupSongs.size > 5,
                                        onShowAll = { localTab = SearchTab.SONGS }
                                    )
                                }
                                items(shown, key = { "ss_${it.id}" }) { song ->
                                    SearchSongActionRow(
                                        title = song.title,
                                        subtitle = song.artist,
                                        artworkUri = song.artworkUri,
                                        seed = "${song.title}-${song.artist}",
                                        isLiked = song.isLiked,
                                        isPlaying = song.id == currentSongId,
                                        onClick = {
                                            onSubmitQuery(query)
                                            onPlaySong(song, results.songs)
                                        },
                                        onToggleLike = { onToggleLikeLocalSong(song) },
                                        onMoreClick = { anchor -> activeMenu = SearchMenuTarget.Local(song, anchor) }
                                    )
                                }
                            }

                            if ((localTab == SearchTab.ALL || localTab == SearchTab.ARTISTS) && dedupArtists.isNotEmpty()) {
                                val shown = if (localTab == SearchTab.ALL) dedupArtists.take(4) else dedupArtists
                                item(key = "loc_h_artists") {
                                    SearchSectionHeader(
                                        title = "Artists",
                                        showAll = localTab == SearchTab.ALL && dedupArtists.size > 3,
                                        onShowAll = { localTab = SearchTab.ARTISTS }
                                    )
                                }
                                items(shown, key = { "sa_${it.name}" }) { artist ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                onSubmitQuery(query)
                                                onOpenArtist(artist)
                                            }
                                            .padding(horizontal = 20.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        AlbumArt(artworkUri = artist.artworkUri, seed = artist.name, shape = CircleShape, modifier = Modifier.size(46.dp))
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column {
                                            Text(artist.name, style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary, maxLines = 1)
                                            Text("${artist.songCount} songs • ${artist.albumCount} albums", style = MaterialTheme.typography.bodySmall, color = tokens.textMuted)
                                        }
                                    }
                                }
                            }

                            if ((localTab == SearchTab.ALL || localTab == SearchTab.ALBUMS) && dedupAlbums.isNotEmpty()) {
                                val shown = if (localTab == SearchTab.ALL) dedupAlbums.take(4) else dedupAlbums
                                item(key = "loc_h_albums") {
                                    SearchSectionHeader(
                                        title = "Albums",
                                        showAll = localTab == SearchTab.ALL && dedupAlbums.size > 3,
                                        onShowAll = { localTab = SearchTab.ALBUMS }
                                    )
                                }
                                items(shown, key = { "sal_${it.key}" }) { album ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                onSubmitQuery(query)
                                                onOpenAlbum(album)
                                            }
                                            .padding(horizontal = 20.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        AlbumArt(artworkUri = album.artworkUri, seed = album.title, shape = RoundedCornerShape(10.dp), modifier = Modifier.size(46.dp))
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column {
                                            Text(album.title, style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("${album.artist} • ${album.songCount} songs", style = MaterialTheme.typography.bodySmall, color = tokens.textMuted)
                                        }
                                    }
                                }
                            }

                            if ((localTab == SearchTab.ALL || localTab == SearchTab.PLAYLISTS) && dedupPlaylists.isNotEmpty()) {
                                val shown = if (localTab == SearchTab.ALL) dedupPlaylists.take(4) else dedupPlaylists
                                item(key = "loc_h_playlists") {
                                    SearchSectionHeader(
                                        title = "Playlists",
                                        showAll = localTab == SearchTab.ALL && dedupPlaylists.size > 3,
                                        onShowAll = { localTab = SearchTab.PLAYLISTS }
                                    )
                                }
                                items(shown, key = { "sp_${it.id}" }) { playlist ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                onSubmitQuery(query)
                                                onOpenPlaylist(playlist)
                                            }
                                            .padding(horizontal = 20.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        AlbumArt(artworkUri = playlist.coverUri ?: playlist.fallbackArtworkUri, seed = playlist.name, shape = RoundedCornerShape(10.dp), modifier = Modifier.size(46.dp))
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column {
                                            Text(playlist.name, style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
                                            Text("${playlist.songCount} songs", style = MaterialTheme.typography.bodySmall, color = tokens.textMuted)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Unified 3-Dot Song Context Menu across YouTube, Addons & Library
    activeMenu?.let { target ->
        val (title, anchor, actions) = when (target) {
            is SearchMenuTarget.Yt -> Triple(
                target.item.title,
                target.anchor,
                listOf(
                    ContextMenuAction("Play next", Icons.AutoMirrored.Rounded.PlaylistPlay) { onPlayNextYtItem(target.item) },
                    ContextMenuAction("Add to queue", Icons.AutoMirrored.Rounded.QueueMusic) { onAddToQueueYtItem(target.item) },
                    ContextMenuAction("Add to playlist", Icons.AutoMirrored.Rounded.PlaylistAdd, dividerBefore = true) { onAddToPlaylistYtItem(target.item) },
                    ContextMenuAction("Download", Icons.Rounded.Download) { onDownloadYtItem(target.item) }
                )
            )
            is SearchMenuTarget.Addon -> Triple(
                target.track.title,
                target.anchor,
                listOf(
                    ContextMenuAction("Play next", Icons.AutoMirrored.Rounded.PlaylistPlay) { onPlayNextAddonTrack(target.track) },
                    ContextMenuAction("Add to queue", Icons.AutoMirrored.Rounded.QueueMusic) { onAddToQueueAddonTrack(target.track) },
                    ContextMenuAction("Add to playlist", Icons.AutoMirrored.Rounded.PlaylistAdd, dividerBefore = true) { onAddToPlaylistAddonTrack(target.track) },
                    ContextMenuAction("Download", Icons.Rounded.Download) { onDownloadOnlineTrack(target.track) }
                )
            )
            is SearchMenuTarget.Local -> Triple(
                target.song.title,
                target.anchor,
                listOf(
                    ContextMenuAction("Play next", Icons.AutoMirrored.Rounded.PlaylistPlay) { onPlayNextLocalSong(target.song) },
                    ContextMenuAction("Add to queue", Icons.AutoMirrored.Rounded.QueueMusic) { onAddToQueueLocalSong(target.song) },
                    ContextMenuAction("Add to playlist", Icons.AutoMirrored.Rounded.PlaylistAdd, dividerBefore = true) { onAddToPlaylistLocalSong(target.song) },
                    ContextMenuAction("More info", Icons.Rounded.MoreVert) { onSongMore(target.song) }
                )
            )
        }
        NivakContextMenu(
            expanded = true,
            onDismiss = { activeMenu = null },
            anchorInRoot = anchor,
            title = title,
            actions = actions
        )
    }
}

@Composable
private fun SearchSectionHeader(
    title: String,
    showAll: Boolean = false,
    onShowAll: (() -> Unit)? = null
) {
    val tokens = NivakThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 16.dp, top = 12.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = tokens.textPrimary
        )
        if (showAll && onShowAll != null) {
            Text(
                text = "Show all",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = tokens.accent,
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .clickable(onClick = onShowAll)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
private fun YtTopResultRow(
    item: YtMusicItem,
    isLiked: Boolean,
    onClick: () -> Unit,
    onToggleLike: () -> Unit,
    onMoreClick: (Offset?) -> Unit
) {
    val tokens = NivakThemeTokens.colors
    var dotAnchor by remember { mutableStateOf<Offset?>(null) }
    val shape = if (item.kind == YtMusicItemKind.ARTIST) CircleShape else RoundedCornerShape(12.dp)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(tokens.surfaceElevated)
            .border(0.75.dp, tokens.divider, RoundedCornerShape(18.dp))
            .pressableScale(pressedScale = 0.98f)
            .clickable(onClick = onClick)
            .padding(start = 12.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AlbumArt(artworkUri = item.artworkUrl, seed = item.title, shape = shape, modifier = Modifier.size(58.dp))
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = tokens.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val sub = if (item.kind == YtMusicItemKind.ARTIST) {
                item.subtitle.ifBlank { "Artist" }
            } else {
                buildCleanYtSongSubtitle(item)
            }
            Text(
                text = sub,
                style = MaterialTheme.typography.bodySmall,
                color = tokens.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (item.kind != YtMusicItemKind.ARTIST) {
            IconButton(onClick = onToggleLike, modifier = Modifier.size(38.dp)) {
                Icon(
                    imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = if (isLiked) "Unlike" else "Like",
                    tint = if (isLiked) tokens.accent else tokens.textSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .onGloballyPositioned { dotAnchor = it.boundsInRoot().center }
                    .clip(CircleShape)
                    .clickable { onMoreClick(dotAnchor) },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.MoreVert, contentDescription = "More options", tint = tokens.textSecondary, modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
private fun SearchSongActionRow(
    title: String,
    subtitle: String,
    artworkUri: String?,
    seed: String,
    isLiked: Boolean,
    isPlaying: Boolean = false,
    onClick: () -> Unit,
    onToggleLike: () -> Unit,
    onMoreClick: (Offset?) -> Unit
) {
    val tokens = NivakThemeTokens.colors
    var dotAnchor by remember { mutableStateOf<Offset?>(null) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 20.dp, end = 6.dp, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AlbumArt(
            artworkUri = artworkUri,
            seed = seed,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.size(50.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = if (isPlaying) FontWeight.Bold else FontWeight.SemiBold,
                color = if (isPlaying) tokens.accent else tokens.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        IconButton(onClick = onToggleLike, modifier = Modifier.size(38.dp)) {
            Icon(
                imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                contentDescription = if (isLiked) "Unlike" else "Like",
                tint = if (isLiked) tokens.accent else tokens.textSecondary,
                modifier = Modifier.size(19.dp)
            )
        }
        Box(
            modifier = Modifier
                .size(38.dp)
                .onGloballyPositioned { dotAnchor = it.boundsInRoot().center }
                .clip(CircleShape)
                .clickable { onMoreClick(dotAnchor) },
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.MoreVert, contentDescription = "More options", tint = tokens.textSecondary, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun NoInternetStateCard(onRetry: () -> Unit) {
    val tokens = NivakThemeTokens.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 32.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(tokens.surfaceElevated)
            .border(0.75.dp, tokens.divider, RoundedCornerShape(22.dp))
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(Icons.Rounded.WifiOff, contentDescription = null, tint = tokens.textSecondary, modifier = Modifier.size(34.dp))
        Spacer(modifier = Modifier.height(10.dp))
        Text("No internet connection", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = tokens.textPrimary)
        Spacer(modifier = Modifier.height(4.dp))
        Text("Connect to the internet or switch to Library to search offline songs.", style = MaterialTheme.typography.bodySmall, color = tokens.textMuted)
        Spacer(modifier = Modifier.height(14.dp))
        Button(
            onClick = onRetry,
            shape = RoundedCornerShape(999.dp),
            colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryButtonBg, contentColor = tokens.primaryButtonFg)
        ) {
            Text("Retry")
        }
    }
}

@Composable
private fun EmptySearchStateCard(
    query: String,
    hint: String = "Try checking spelling or searching another title or artist."
) {
    val tokens = NivakThemeTokens.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(36.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("No results for \"$query\"", style = MaterialTheme.typography.titleMedium, color = tokens.textPrimary)
        Spacer(modifier = Modifier.height(4.dp))
        Text(hint, style = MaterialTheme.typography.bodySmall, color = tokens.textMuted)
    }
}

private fun buildCleanYtSongSubtitle(item: YtMusicItem): String {
    val parts = buildList {
        val kindTag = when (item.kind) {
            YtMusicItemKind.ALBUM -> "Album"
            YtMusicItemKind.PLAYLIST -> "Playlist"
            YtMusicItemKind.ARTIST -> "Artist"
            YtMusicItemKind.SONG -> ""
        }
        if (kindTag.isNotEmpty()) add(kindTag)
        val a = item.artist.takeIf { it.isNotBlank() && !it.equals("Unknown Artist", true) }
        if (a != null) add(a)
        if (item.durationSec > 0) add(FormatUtils.formatDuration(item.durationSec * 1000L))
    }
    return parts.joinToString(" • ").ifBlank { item.subtitle }
}

private fun pickLocalTopResult(query: String, results: SearchResult): LocalTopResult? {
    val cands = buildList<Pair<LocalTopResult, Double>> {
        results.artists.firstOrNull()?.let { ar ->
            add(LocalTopResult.ArtistHit(ar) to FuzzySearchEngine.scoreTextPair(query, ar.name) + 6.0)
        }
        results.albums.firstOrNull()?.let { al ->
            add(LocalTopResult.AlbumHit(al) to FuzzySearchEngine.scoreTextPair(query, al.title, al.artist) + 4.0)
        }
        results.songs.firstOrNull()?.let { s ->
            add(LocalTopResult.SongHit(s) to FuzzySearchEngine.scoreTextPair(query, s.title, s.artist) + 2.0)
        }
        results.playlists.firstOrNull()?.let { pl ->
            add(LocalTopResult.PlaylistHit(pl) to FuzzySearchEngine.scoreTextPair(query, pl.name))
        }
    }
    return cands.maxByOrNull { it.second }?.first
}
