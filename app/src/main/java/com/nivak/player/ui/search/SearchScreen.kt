package com.nivak.player.ui.search

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NorthWest
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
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
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.platform.LocalFocusManager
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
import com.nivak.player.domain.model.AppSettings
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
import com.nivak.player.ui.settings.SettingsDestination
import com.nivak.player.ui.settings.SettingsSearchCallbacks
import com.nivak.player.ui.settings.SettingsSearchCatalog
import com.nivak.player.ui.settings.SettingsSearchHitRow
import com.nivak.player.ui.theme.NivakThemeTokens
import com.nivak.player.ui.theme.appSharedElement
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
    recentSearchItems: List<com.nivak.player.data.repository.RecentSearchUiItem> = recentSearches.map {
        com.nivak.player.data.repository.RecentSearchUiItem(it)
    },
    currentSongId: Long?,
    listState: LazyListState,
    onQueryChange: (String) -> Unit,
    onSubmitQuery: (String) -> Unit,
    onSaveRecentMeta: (query: String, title: String, subtitle: String?, artworkUrl: String?, isArtist: Boolean) -> Unit = { _, _, _, _, _ -> },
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
    searchEntitySuggestions: List<YtMusicItem> = emptyList(),
    ytSearchError: SearchErrorState = SearchErrorState.NONE,
    addonSearchError: SearchErrorState = SearchErrorState.NONE,
    onRetryOnlineSearch: () -> Unit = {},
    onUpdateSuggestions: (String) -> Unit = {},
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
    onAddToPlaylistAddonTrack: (AddonSearchTrack) -> Unit = {},
    podcastsEnabled: Boolean = false,
    settings: AppSettings = AppSettings(),
    settingsSearchCallbacks: SettingsSearchCallbacks = SettingsSearchCallbacks(),
    hasAddons: Boolean = true,
    onOpenSettingsDestination: (SettingsDestination) -> Unit = {},
    isInListenTogetherRoom: Boolean = false,
    onSuggestYtItemToRoom: (YtMusicItem) -> Unit = {},
    onSuggestAddonTrackToRoom: (AddonSearchTrack) -> Unit = {},
    onSuggestLocalSongToRoom: (Song) -> Unit = {},
    onViewArtistByName: (String) -> Unit = {},
    onViewAlbumByName: (String, String) -> Unit = { _, _ -> },
    onViewLocalAlbumOfSong: (Song) -> Unit = {},
) {
    val tokens = NivakThemeTokens.colors
    var localTab by remember { mutableStateOf(SearchTab.ALL) }
    var activeMenu by remember { mutableStateOf<SearchMenuTarget?>(null) }
    var showSuggestions by remember { mutableStateOf(false) }

    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    fun dismissKeyboard() {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
    }

    DisposableEffect(Unit) {
        onDispose {
            focusManager.clearFocus(force = true)
            keyboardController?.hide()
        }
    }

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

    fun runSearchNow(text: String, saveHistory: Boolean = false, keepSuggestions: Boolean = !saveHistory) {
        val isCommit = saveHistory || !keepSuggestions
        showSuggestions = keepSuggestions && text.isNotBlank()
        onQueryChange(text)
        if (searchSection == SearchSection.YOUTUBE) {
            if (text.isBlank()) {
                onUpdateSuggestions("")
                onSearchOnline("")
            } else if (isCommit) {
                if (saveHistory) onSubmitQuery(text)
                onSearchOnline(text)
            } else {
                // While typing in YouTube tab, fetch Obsidian-style live suggestions + typeahead entities
                onUpdateSuggestions(text)
            }
        } else {
            if (saveHistory && text.isNotBlank()) onSubmitQuery(text)
            if (searchSection != SearchSection.LIBRARY) {
                onUpdateSuggestions(text)
                onSearchOnline(text)
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(if (com.nivak.player.ui.theme.LocalHasGlobalAmbientBg.current) Color.Transparent else tokens.background)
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

        LaunchedEffect(podcastsEnabled, onlineSearchFilter) {
            if (!podcastsEnabled && onlineSearchFilter == OnlineSearchFilter.PODCASTS) {
                onSelectOnlineFilter(OnlineSearchFilter.ALL)
            }
        }

        // Filter Chips row (All / Songs / Artists / Albums / Playlists / Podcasts) for YouTube & Library
        if (query.isNotBlank() && searchSection != SearchSection.ADDONS) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (searchSection == SearchSection.YOUTUBE) {
                    items(OnlineSearchFilter.availableFilters(podcastsEnabled), key = { it.name }) { filter ->
                        val isSelected = onlineSearchFilter == filter
                        val bg by animateColorAsState(if (isSelected) tokens.chipActiveBg else tokens.chipInactiveBg, tween(160), label = "of_bg")
                        val fg by animateColorAsState(if (isSelected) tokens.chipActiveFg else tokens.chipInactiveFg, tween(160), label = "of_fg")
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(bg)
                                .pressableScale(pressedScale = 0.93f)
                                .clickable {
                                    showSuggestions = false
                                    onSelectOnlineFilter(filter)
                                }
                                .padding(horizontal = 14.dp, vertical = 6.dp)
                        ) {
                            Text(filter.label, style = MaterialTheme.typography.labelLarge, color = fg)
                        }
                    }
                } else {
                    items(SearchTab.entries, key = { it.name }) { tab ->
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
                // 1. Recent Searches (newest first with artwork thumbnail, subtitle, X per item, Clear all button)
                val historyRows = if (recentSearchItems.isNotEmpty()) {
                    recentSearchItems
                } else {
                    recentSearches.map { com.nivak.player.data.repository.RecentSearchUiItem(it) }
                }
                if (historyRows.isNotEmpty()) {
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
                    items(historyRows, key = { "rec_${it.query.lowercase()}" }) { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    runSearchNow(item.title.ifBlank { item.query }, saveHistory = true)
                                    keyboardController?.hide()
                                }
                                .padding(horizontal = 20.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (!item.artworkUrl.isNullOrBlank()) {
                                AlbumArt(
                                    artworkUri = item.artworkUrl,
                                    seed = item.title,
                                    shape = if (item.isArtist) CircleShape else RoundedCornerShape(8.dp),
                                    maxSizePx = 144,
                                    modifier = Modifier.size(46.dp)
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(tokens.surfaceElevated),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Rounded.History,
                                        contentDescription = null,
                                        tint = tokens.textMuted,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium,
                                    color = tokens.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                item.subtitle?.takeIf { it.isNotBlank() }?.let { sub ->
                                    Text(
                                        text = sub,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = tokens.textMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            IconButton(onClick = { onDeleteRecent(item.query) }, modifier = Modifier.size(30.dp)) {
                                Icon(Icons.Rounded.Close, contentDescription = "Remove from history", tint = tokens.textMuted, modifier = Modifier.size(16.dp))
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

                val isYouTubeTypingView = searchSection == SearchSection.YOUTUBE && showSuggestions
                if (showSuggestions && (suggestionsToShow.isNotEmpty() || searchEntitySuggestions.isNotEmpty() || isOnlineSection)) {
                    item(key = "sug_direct") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    runSearchNow(query, saveHistory = true, keepSuggestions = false)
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
                                    runSearchNow(suggestion, saveHistory = true, keepSuggestions = false)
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
                                onClick = { runSearchNow(suggestion, saveHistory = false, keepSuggestions = true) },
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
                    if (isYouTubeTypingView && searchEntitySuggestions.isNotEmpty()) {
                        items(
                            items = searchEntitySuggestions.take(6),
                            key = { "sug_ent_${it.kind}_${it.id}_${it.browseId}" }
                        ) { ent ->
                            if (ent.kind == YtMusicItemKind.ARTIST) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            keyboardController?.hide()
                                            onSaveRecentMeta(ent.title, ent.title, ent.subtitle.ifBlank { "Artist" }, ent.artworkUrl, true)
                                            onPlayYtItem(ent)
                                        }
                                        .padding(horizontal = 20.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AlbumArt(artworkUri = ent.artworkUrl, seed = ent.title, shape = CircleShape, modifier = Modifier.size(48.dp))
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(ent.title, style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(ent.subtitle.ifBlank { "Artist" }, style = MaterialTheme.typography.bodySmall, color = tokens.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            } else {
                                SearchSongActionRow(
                                    title = ent.title,
                                    subtitle = buildCleanYtSongSubtitle(ent),
                                    artworkUri = ent.artworkUrl,
                                    seed = ent.title,
                                    isLiked = ent.id in likedOnlineKeys,
                                    onClick = {
                                        keyboardController?.hide()
                                        onSaveRecentMeta(ent.title, ent.title, buildCleanYtSongSubtitle(ent), ent.artworkUrl, ent.kind == YtMusicItemKind.ARTIST)
                                        onPlayYtItem(ent)
                                    },
                                    onToggleLike = { onToggleLikeYtItem(ent) },
                                    onMoreClick = { anchor -> activeMenu = SearchMenuTarget.Yt(ent, anchor) }
                                )
                            }
                        }
                    }
                }

                if (!isYouTubeTypingView) when (searchSection) {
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
                            // Top Match Spotlight Card (Artist, Song, Album, or Playlist)
                            val top = ytSearchResults.topResult
                            if ((onlineSearchFilter == OnlineSearchFilter.ALL || onlineSearchFilter == OnlineSearchFilter.SONGS) && top != null) {
                                item(key = "yt_top_hdr") {
                                    SearchSectionHeader(title = "Top Match")
                                }
                                item(key = "yt_top_card") {
                                    YtTopResultRow(
                                        item = top,
                                        onClick = {
                                            dismissKeyboard()
                                            onSaveRecentMeta(top.title, top.title, top.subtitle.ifBlank { top.artist }, top.artworkUrl, top.kind == YtMusicItemKind.ARTIST)
                                            onPlayYtItem(top)
                                        },
                                        onMoreClick = { anchor -> activeMenu = SearchMenuTarget.Yt(top, anchor) }
                                    )
                                }
                            }

                            val showSongs = onlineSearchFilter == OnlineSearchFilter.ALL || onlineSearchFilter == OnlineSearchFilter.SONGS
                            val showArtists = onlineSearchFilter == OnlineSearchFilter.ALL || onlineSearchFilter == OnlineSearchFilter.ARTISTS
                            val showAlbums = onlineSearchFilter == OnlineSearchFilter.ALL || onlineSearchFilter == OnlineSearchFilter.ALBUMS
                            val showPlaylists = onlineSearchFilter == OnlineSearchFilter.ALL || onlineSearchFilter == OnlineSearchFilter.PLAYLISTS
                            val showPodcasts = podcastsEnabled &&
                                (onlineSearchFilter == OnlineSearchFilter.ALL || onlineSearchFilter == OnlineSearchFilter.PODCASTS)

                            val topId = if (onlineSearchFilter == OnlineSearchFilter.ALL) top?.id else null
                            val songsList = ytSearchResults.songs
                            val artistsList = ytSearchResults.artists.filterNot { (it.browseId ?: it.id) == (top?.browseId ?: topId) && top?.kind == YtMusicItemKind.ARTIST }
                            val albumsList = ytSearchResults.albums.filterNot { (it.browseId ?: it.id) == (top?.browseId ?: topId) && top?.kind == YtMusicItemKind.ALBUM }
                            val playlistsList = ytSearchResults.playlists.filterNot { (it.browseId ?: it.id) == (top?.browseId ?: topId) && top?.kind == YtMusicItemKind.PLAYLIST }
                            val podcastsList = if (podcastsEnabled) {
                                ytSearchResults.podcasts.filterNot { (it.browseId ?: it.id) == (top?.browseId ?: topId) && top?.isPodcastOrEpisode == true }
                            } else emptyList()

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
                                            dismissKeyboard()
                                            onSaveRecentMeta(songItem.title, songItem.title, buildCleanYtSongSubtitle(songItem), songItem.artworkUrl, false)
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
                                                dismissKeyboard()
                                                onSaveRecentMeta(artist.title, artist.title, artist.subtitle.ifBlank { "Artist" }, artist.artworkUrl, true)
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
                                            dismissKeyboard()
                                            onSaveRecentMeta(album.title, album.title, album.subtitle.ifBlank { album.artist.ifBlank { "Album" } }, album.artworkUrl, false)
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
                                            dismissKeyboard()
                                            onSaveRecentMeta(pl.title, pl.title, pl.subtitle.ifBlank { "Playlist" }, pl.artworkUrl, false)
                                            onPlayYtItem(pl)
                                        },
                                        onToggleLike = { onToggleLikeYtItem(pl) },
                                        onMoreClick = { anchor -> activeMenu = SearchMenuTarget.Yt(pl, anchor) }
                                    )
                                }
                            }

                            if (showPodcasts && podcastsList.isNotEmpty()) {
                                val displayedPodcasts = if (onlineSearchFilter == OnlineSearchFilter.ALL) podcastsList.take(4) else podcastsList
                                item(key = "yt_hdr_podcasts") {
                                    SearchSectionHeader(
                                        title = "Podcasts",
                                        showAll = onlineSearchFilter == OnlineSearchFilter.ALL && podcastsList.size > 3,
                                        onShowAll = { onSelectOnlineFilter(OnlineSearchFilter.PODCASTS) }
                                    )
                                }
                                items(displayedPodcasts, key = { "yt_pod_${it.kind}_${it.browseId ?: it.id}" }) { pod ->
                                    SearchSongActionRow(
                                        title = pod.title,
                                        subtitle = pod.subtitle.ifBlank { if (pod.kind == YtMusicItemKind.PODCAST) "Podcast" else "Episode" },
                                        artworkUri = pod.artworkUrl,
                                        seed = pod.title,
                                        isLiked = pod.id in likedOnlineKeys,
                                        onClick = {
                                            dismissKeyboard()
                                            onSubmitQuery(query)
                                            onPlayYtItem(pod)
                                        },
                                        onToggleLike = { onToggleLikeYtItem(pod) },
                                        onMoreClick = { anchor -> activeMenu = SearchMenuTarget.Yt(pod, anchor) }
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
                                            dismissKeyboard()
                                            onSaveRecentMeta(addonTop.title, addonTop.title, addonTop.artist, addonTop.artworkUrl, false)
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
                                            dismissKeyboard()
                                            onSaveRecentMeta(track.title, track.title, track.artist, track.artworkUrl, false)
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
                                item(key = "loc_top_hdr") { SearchSectionHeader(title = "Top Match") }
                                item(key = "loc_top_card") {
                                    when (localTop) {
                                        is LocalTopResult.ArtistHit -> {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 16.dp, vertical = 4.dp)
                                                    .clip(RoundedCornerShape(18.dp))
                                                    .background(tokens.surfaceElevated)
                                                    .border(0.75.dp, tokens.divider, RoundedCornerShape(18.dp))
                                                    .pressableScale(pressedScale = 0.98f)
                                                    .clickable {
                                                        dismissKeyboard()
                                                        onSubmitQuery(query)
                                                        onOpenArtist(localTop.artist)
                                                    }
                                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                AlbumArt(artworkUri = localTop.artist.artworkUri, seed = localTop.artist.name, shape = CircleShape, modifier = Modifier.size(64.dp))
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
                                                    .padding(horizontal = 16.dp, vertical = 4.dp)
                                                    .clip(RoundedCornerShape(18.dp))
                                                    .background(tokens.surfaceElevated)
                                                    .border(0.75.dp, tokens.divider, RoundedCornerShape(18.dp))
                                                    .pressableScale(pressedScale = 0.98f)
                                                    .clickable {
                                                        dismissKeyboard()
                                                        onSubmitQuery(query)
                                                        onOpenAlbum(localTop.album)
                                                    }
                                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                AlbumArt(artworkUri = localTop.album.artworkUri, seed = localTop.album.title, shape = RoundedCornerShape(12.dp), modifier = Modifier.size(64.dp))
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
                                                    .padding(horizontal = 16.dp, vertical = 4.dp)
                                                    .clip(RoundedCornerShape(18.dp))
                                                    .background(tokens.surfaceElevated)
                                                    .border(0.75.dp, tokens.divider, RoundedCornerShape(18.dp))
                                                    .pressableScale(pressedScale = 0.98f)
                                                    .clickable {
                                                        dismissKeyboard()
                                                        onSubmitQuery(query)
                                                        onOpenPlaylist(localTop.playlist)
                                                    }
                                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                AlbumArt(artworkUri = localTop.playlist.coverUri ?: localTop.playlist.fallbackArtworkUri, seed = localTop.playlist.name, shape = RoundedCornerShape(12.dp), modifier = Modifier.size(64.dp))
                                                Spacer(modifier = Modifier.width(14.dp))
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(localTop.playlist.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = tokens.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                    Text("Playlist • ${localTop.playlist.songCount} songs", style = MaterialTheme.typography.bodySmall, color = tokens.textMuted)
                                                }
                                            }
                                        }
                                        is LocalTopResult.SongHit -> {
                                            TopMatchSongCard(
                                                title = localTop.song.title,
                                                subtitle = "Song • ${localTop.song.artist}",
                                                artworkUri = localTop.song.artworkUri,
                                                seed = "${localTop.song.title}-${localTop.song.artist}",
                                                isCircleArt = false,
                                                onClick = {
                                                    dismissKeyboard()
                                                    onSubmitQuery(query)
                                                    onPlaySong(localTop.song, results.songs)
                                                },
                                                onLongClick = { activeMenu = SearchMenuTarget.Local(localTop.song, null) }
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
                                            dismissKeyboard()
                                            onSaveRecentMeta(song.title, song.title, song.artist, song.artworkUri, false)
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
                                            .animateItem()
                                            .clickable {
                                                dismissKeyboard()
                                                onSubmitQuery(query)
                                                onOpenArtist(artist)
                                            }
                                            .padding(horizontal = 20.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        AlbumArt(
                                            artworkUri = artist.artworkUri,
                                            seed = artist.name,
                                            shape = CircleShape,
                                            maxSizePx = 192,
                                            modifier = Modifier
                                                .size(46.dp)
                                                .appSharedElement("cover_search_art_${artist.name.lowercase()}")
                                        )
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
                                            .animateItem()
                                            .clickable {
                                                dismissKeyboard()
                                                onSubmitQuery(query)
                                                onOpenAlbum(album)
                                            }
                                            .padding(horizontal = 20.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        AlbumArt(
                                            artworkUri = album.artworkUri,
                                            seed = album.title,
                                            shape = RoundedCornerShape(10.dp),
                                            maxSizePx = 192,
                                            modifier = Modifier
                                                .size(46.dp)
                                                .appSharedElement("cover_search_alb_${album.key}")
                                        )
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
                                            .animateItem()
                                            .clickable {
                                                dismissKeyboard()
                                                onSubmitQuery(query)
                                                onOpenPlaylist(playlist)
                                            }
                                            .padding(horizontal = 20.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        AlbumArt(
                                            artworkUri = playlist.coverUri ?: playlist.fallbackArtworkUri,
                                            seed = playlist.name,
                                            shape = RoundedCornerShape(10.dp),
                                            maxSizePx = 192,
                                            modifier = Modifier
                                                .size(46.dp)
                                                .appSharedElement("cover_search_pl_${playlist.id}")
                                        )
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
                buildList {
                    add(ContextMenuAction("Play next", Icons.AutoMirrored.Rounded.PlaylistPlay) { onPlayNextYtItem(target.item) })
                    add(ContextMenuAction("Add to queue", Icons.AutoMirrored.Rounded.QueueMusic) { onAddToQueueYtItem(target.item) })
                    if (isInListenTogetherRoom) {
                        add(ContextMenuAction("Suggest to room", Icons.Rounded.Group) { onSuggestYtItemToRoom(target.item) })
                    }
                    add(ContextMenuAction("Add to playlist", Icons.AutoMirrored.Rounded.PlaylistAdd, dividerBefore = true) { onAddToPlaylistYtItem(target.item) })
                    if (target.item.artist.isNotBlank()) {
                        add(ContextMenuAction("View artist", Icons.Rounded.Person) { onViewArtistByName(target.item.artist) })
                    }
                    if (target.item.album.isNotBlank()) {
                        add(ContextMenuAction("View album", Icons.Rounded.Album) { onViewAlbumByName(target.item.album, target.item.artist) })
                    }
                    add(ContextMenuAction("Download", Icons.Rounded.Download, dividerBefore = true) { onDownloadYtItem(target.item) })
                }
            )
            is SearchMenuTarget.Addon -> Triple(
                target.track.title,
                target.anchor,
                buildList {
                    add(ContextMenuAction("Play next", Icons.AutoMirrored.Rounded.PlaylistPlay) { onPlayNextAddonTrack(target.track) })
                    add(ContextMenuAction("Add to queue", Icons.AutoMirrored.Rounded.QueueMusic) { onAddToQueueAddonTrack(target.track) })
                    if (isInListenTogetherRoom) {
                        add(ContextMenuAction("Suggest to room", Icons.Rounded.Group) { onSuggestAddonTrackToRoom(target.track) })
                    }
                    add(ContextMenuAction("Add to playlist", Icons.AutoMirrored.Rounded.PlaylistAdd, dividerBefore = true) { onAddToPlaylistAddonTrack(target.track) })
                    if (target.track.artist.isNotBlank()) {
                        add(ContextMenuAction("View artist", Icons.Rounded.Person) { onViewArtistByName(target.track.artist) })
                    }
                    if (target.track.album.isNotBlank()) {
                        add(ContextMenuAction("View album", Icons.Rounded.Album) { onViewAlbumByName(target.track.album, target.track.artist) })
                    }
                    add(ContextMenuAction("Download", Icons.Rounded.Download, dividerBefore = true) { onDownloadOnlineTrack(target.track) })
                }
            )
            is SearchMenuTarget.Local -> Triple(
                target.song.title,
                target.anchor,
                buildList {
                    add(ContextMenuAction("Play next", Icons.AutoMirrored.Rounded.PlaylistPlay) { onPlayNextLocalSong(target.song) })
                    add(ContextMenuAction("Add to queue", Icons.AutoMirrored.Rounded.QueueMusic) { onAddToQueueLocalSong(target.song) })
                    if (isInListenTogetherRoom) {
                        add(ContextMenuAction("Suggest to room", Icons.Rounded.Group) { onSuggestLocalSongToRoom(target.song) })
                    }
                    add(ContextMenuAction("Add to playlist", Icons.AutoMirrored.Rounded.PlaylistAdd, dividerBefore = true) { onAddToPlaylistLocalSong(target.song) })
                    if (target.song.artist.isNotBlank()) {
                        add(ContextMenuAction("View artist", Icons.Rounded.Person) { onViewArtistByName(target.song.artist) })
                    }
                    if (target.song.album.isNotBlank()) {
                        add(ContextMenuAction("View album", Icons.Rounded.Album) { onViewLocalAlbumOfSong(target.song) })
                    }
                    add(ContextMenuAction("More info", Icons.Rounded.MoreVert, dividerBefore = true) { onSongMore(target.song) })
                }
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun YtTopResultRow(
    item: YtMusicItem,
    onClick: () -> Unit,
    onMoreClick: (Offset?) -> Unit
) {
    val sub = when (item.kind) {
        YtMusicItemKind.ARTIST -> item.subtitle.ifBlank { "Artist" }
        YtMusicItemKind.SONG -> buildTopMatchYtSubtitle(item)
        else -> buildCleanYtSongSubtitle(item)
    }
    TopMatchSongCard(
        title = item.title,
        subtitle = sub,
        artworkUri = item.artworkUrl,
        seed = item.title,
        isCircleArt = item.kind == YtMusicItemKind.ARTIST,
        onClick = onClick,
        onLongClick = if (item.kind != YtMusicItemKind.ARTIST) {
            { onMoreClick(null) }
        } else null
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TopMatchSongCard(
    title: String,
    subtitle: String,
    artworkUri: String?,
    seed: String,
    isCircleArt: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null
) {
    val tokens = NivakThemeTokens.colors
    val shape = if (isCircleArt) CircleShape else RoundedCornerShape(12.dp)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(if (tokens.isDark) Color(0xFF1E1F25) else tokens.surfaceElevated)
            .border(0.75.dp, tokens.divider, RoundedCornerShape(18.dp))
            .pressableScale(pressedScale = 0.98f)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AlbumArt(
            artworkUri = artworkUri,
            seed = seed,
            shape = shape,
            maxSizePx = 256,
            modifier = Modifier.size(64.dp)
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = tokens.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = tokens.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(if (tokens.isDark) Color.White else tokens.accent)
                .pressableScale(pressedScale = 0.90f)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = "Play top match",
                tint = if (tokens.isDark) Color(0xFF111318) else tokens.onAccent,
                modifier = Modifier.size(26.dp)
            )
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
            maxSizePx = 192,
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
            YtMusicItemKind.PODCAST -> "Podcast"
            YtMusicItemKind.SONG -> if (item.isPodcastEpisode) "Podcast" else ""
        }
        if (kindTag.isNotEmpty()) add(kindTag)
        val a = item.artist.takeIf { it.isNotBlank() && !it.equals("Unknown Artist", true) }
        if (a != null) add(a)
        formatViewCountLabel(item.viewCount)?.let { add(it) }
            ?: run {
                if (item.durationSec > 0) add(FormatUtils.formatDuration(item.durationSec * 1000L))
            }
    }
    return parts.joinToString(" • ").ifBlank { item.subtitle }
}

private fun buildTopMatchYtSubtitle(item: YtMusicItem): String {
    val parts = buildList {
        add("Song")
        val a = item.artist.takeIf { it.isNotBlank() && !it.equals("Unknown Artist", true) }
        if (a != null) add(a)
        formatViewCountLabel(item.viewCount)?.let { add(it) }
            ?: run {
                if (item.durationSec > 0) add(FormatUtils.formatDuration(item.durationSec * 1000L))
            }
    }
    return parts.joinToString(" • ")
}

private fun formatViewCountLabel(views: Long): String? = when {
    views >= 1_000_000_000L -> String.format(java.util.Locale.US, "%.1fB views", views / 1_000_000_000.0)
    views >= 1_000_000L -> String.format(java.util.Locale.US, "%.1fM views", views / 1_000_000.0)
    views >= 1_000L -> String.format(java.util.Locale.US, "%.0fK views", views / 1_000.0)
    views > 0L -> "$views views"
    else -> null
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
