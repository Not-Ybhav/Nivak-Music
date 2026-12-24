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
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nivak.player.data.addons.AddonSearchAlbum
import com.nivak.player.data.addons.AddonSearchResults
import com.nivak.player.data.addons.AddonSearchTrack
import com.nivak.player.domain.model.Album
import com.nivak.player.domain.model.Artist
import com.nivak.player.domain.model.Playlist
import com.nivak.player.domain.model.SearchResult
import com.nivak.player.domain.model.Song
import com.nivak.player.ui.components.AlbumArt
import com.nivak.player.ui.components.SongRow
import com.nivak.player.ui.theme.NivakThemeTokens
import com.nivak.player.ui.theme.pressableScale
import com.nivak.player.util.FormatUtils

private enum class SearchTab(val label: String) {
    ALL("All"), SONGS("Songs"), ARTISTS("Artists"), ALBUMS("Albums"), PLAYLISTS("Playlists")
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
    modifier: Modifier = Modifier,
    onlineMode: Boolean = false,
    onOnlineModeChange: (Boolean) -> Unit = {},
    onlineResults: AddonSearchResults = AddonSearchResults(),
    isSearchingOnline: Boolean = false,
    onSearchOnline: (String) -> Unit = {},
    onSelectOnlineTrack: (AddonSearchTrack) -> Unit = {},
    onOpenOnlineAlbum: (AddonSearchAlbum) -> Unit = {},
    onDownloadOnlineAlbum: (AddonSearchAlbum) -> Unit = {},
    onOpenAddonsSettings: () -> Unit = {}
) {
    val tokens = NivakThemeTokens.colors
    var selectedTab by remember { mutableStateOf(SearchTab.ALL) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(tokens.background)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Search",
                style = MaterialTheme.typography.displaySmall,
                color = tokens.textPrimary
            )
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(tokens.surfaceElevated)
                    .border(0.75.dp, tokens.divider, RoundedCornerShape(999.dp))
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                listOf(false to "Local", true to "Addons").forEach { (isOnline, label) ->
                    val active = onlineMode == isOnline
                    val bg by animateColorAsState(if (active) tokens.chipActiveBg else Color.Transparent, tween(160), label = "sm_bg")
                    val fg by animateColorAsState(if (active) tokens.chipActiveFg else tokens.textMuted, tween(160), label = "sm_fg")
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(bg)
                            .clickable {
                                onOnlineModeChange(isOnline)
                                if (isOnline && query.isNotBlank()) onSearchOnline(query)
                            }
                            .padding(horizontal = 12.dp, vertical = 5.dp)
                    ) {
                        Text(label, style = MaterialTheme.typography.labelMedium, color = fg)
                    }
                }
            }
        }

        OutlinedTextField(
            value = query,
            onValueChange = {
                onQueryChange(it)
                if (onlineMode) onSearchOnline(it)
            },
            placeholder = {
                Text(
                    if (onlineMode) "Search online via addons…" else "Songs, artists, albums…",
                    color = tokens.textMuted
                )
            },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = tokens.textMuted) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = {
                        onQueryChange("")
                        if (onlineMode) onSearchOnline("")
                    }) {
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
                onSubmitQuery(query)
                if (onlineMode) onSearchOnline(query)
            }),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
        )

        if (isSearching || isSearchingOnline) {
            LinearProgressIndicator(
                color = tokens.accent,
                trackColor = tokens.surfaceHighest,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 28.dp, vertical = 6.dp)
                    .height(2.dp)
                    .clip(CircleShape)
            )
        }

        if (onlineMode) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = 10.dp, bottom = 156.dp)
            ) {
                if (query.isBlank()) {
                    item(key = "addon_hint") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("Search your installed addons", style = MaterialTheme.typography.titleMedium, color = tokens.textPrimary)
                            Text(
                                "Tap any song to pick a download format, or download an entire album in one tap.",
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.textMuted
                            )
                            TextButton(onClick = onOpenAddonsSettings) {
                                Text("Manage Addons & Folder", color = tokens.accent)
                            }
                        }
                    }
                } else {
                    onlineResults.errors.forEachIndexed { idx, err ->
                        item(key = "onl_err_$idx") {
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFFF6B6B),
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
                            )
                        }
                    }
                    if (onlineResults.albums.isNotEmpty()) {
                        item(key = "onl_h_albums") {
                            Text(
                                "Albums",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = tokens.textPrimary,
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                            )
                        }
                        items(onlineResults.albums, key = { "onl_al_${it.addonId}_${it.albumId}" }) { album ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenOnlineAlbum(album) }
                                    .padding(horizontal = 20.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AlbumArt(
                                    artworkUri = album.artworkUrl,
                                    seed = album.title,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.size(50.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(album.title, style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    val meta = buildString {
                                        append(album.artist)
                                        if (album.year > 0) append(" • ${album.year}")
                                        if (album.trackCount > 0) append(" • ${album.trackCount} tracks")
                                        append(" • ${album.addonName}")
                                    }
                                    Text(meta, style = MaterialTheme.typography.bodySmall, color = tokens.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                IconButton(onClick = { onDownloadOnlineAlbum(album) }) {
                                    Icon(Icons.Rounded.Download, contentDescription = "Download album", tint = tokens.accent)
                                }
                            }
                        }
                    }
                    if (onlineResults.tracks.isNotEmpty()) {
                        item(key = "onl_h_tracks") {
                            Text(
                                "Songs",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = tokens.textPrimary,
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                            )
                        }
                        items(onlineResults.tracks, key = { "onl_tr_${it.addonId}_${it.trackId}" }) { track ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectOnlineTrack(track) }
                                    .padding(horizontal = 20.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AlbumArt(
                                    artworkUri = track.artworkUrl,
                                    seed = track.title,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.size(50.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(track.title, style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    val meta = buildString {
                                        append(track.artist)
                                        if (track.durationMs > 0L) append(" • ${FormatUtils.formatDuration(track.durationMs)}")
                                        append(" • ${track.addonName}")
                                    }
                                    Text(meta, style = MaterialTheme.typography.bodySmall, color = tokens.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                if (track.isLossless) {
                                    Text(
                                        text = "LOSSLESS",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = tokens.accent,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(tokens.accent.copy(alpha = 0.14f))
                                            .padding(horizontal = 5.dp, vertical = 2.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                }
                                Icon(Icons.Rounded.Download, contentDescription = "Select format", tint = tokens.textSecondary, modifier = Modifier.size(19.dp))
                            }
                        }
                    }
                    if (!isSearchingOnline && onlineResults.tracks.isEmpty() && onlineResults.albums.isEmpty() && onlineResults.errors.isEmpty()) {
                        item(key = "onl_empty") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(36.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text("No online matches for \"$query\"", style = MaterialTheme.typography.titleMedium, color = tokens.textPrimary)
                                Spacer(modifier = Modifier.height(4.dp))
                                Text("Try a different query or check your addon settings.", style = MaterialTheme.typography.bodySmall, color = tokens.textMuted)
                            }
                        }
                    }
                }
            }
            return@Column
        }

        if (query.isNotBlank()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(SearchTab.entries) { tab ->
                    val isSelected = selectedTab == tab
                    val bg by animateColorAsState(if (isSelected) tokens.chipActiveBg else tokens.chipInactiveBg, tween(180), label = "st_bg")
                    val fg by animateColorAsState(if (isSelected) tokens.chipActiveFg else tokens.chipInactiveFg, tween(180), label = "st_fg")
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(bg)
                            .pressableScale(pressedScale = 0.92f)
                            .clickable { selectedTab = tab }
                            .padding(horizontal = 15.dp, vertical = 7.dp)
                    ) {
                        Text(tab.label, style = MaterialTheme.typography.labelLarge, color = fg)
                    }
                }
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 8.dp, bottom = 156.dp)
        ) {
            if (query.isBlank()) {
                if (recentSearches.isNotEmpty()) {
                    item(key = "recent_header") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Recent", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = tokens.textPrimary)
                            TextButton(onClick = onClearRecent) { Text("Clear", color = tokens.textSecondary) }
                        }
                    }
                    items(recentSearches, key = { "rec_$it" }) { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSubmitQuery(item) }
                                .padding(horizontal = 20.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.History, contentDescription = null, tint = tokens.textMuted, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(item, style = MaterialTheme.typography.bodyLarge, color = tokens.textPrimary, modifier = Modifier.weight(1f))
                            IconButton(onClick = { onDeleteRecent(item) }, modifier = Modifier.size(30.dp)) {
                                Icon(Icons.Rounded.Close, contentDescription = "Remove", tint = tokens.textMuted, modifier = Modifier.size(15.dp))
                            }
                        }
                    }
                }

                if (recommendedQueries.isNotEmpty()) {
                    item(key = "suggested_header") {
                        Text(
                            text = "Suggested",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = tokens.textPrimary,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp)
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
                                        .clickable { onSubmitQuery(rec) }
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
            } else if (results.isEmpty && !isSearching) {
                item(key = "no_results") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(36.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("No matches for \"$query\"", style = MaterialTheme.typography.titleMedium, color = tokens.textPrimary)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("Try a partial title, artist name, or album.", style = MaterialTheme.typography.bodySmall, color = tokens.textMuted)
                    }
                }
            } else {
                if ((selectedTab == SearchTab.ALL || selectedTab == SearchTab.SONGS) && results.songs.isNotEmpty()) {
                    item(key = "h_songs") {
                        Text("Songs", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = tokens.textPrimary, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
                    }
                    val listToShow = if (selectedTab == SearchTab.ALL) results.songs.take(10) else results.songs
                    items(listToShow, key = { "ss_${it.id}" }) { song ->
                        SongRow(
                            song = song,
                            isPlaying = song.id == currentSongId,
                            showQualityTag = true,
                            onClick = {
                                onSubmitQuery(query)
                                onPlaySong(song, results.songs)
                            },
                            onMoreClick = { onSongMore(song) },
                            modifier = Modifier.padding(horizontal = 8.dp)
                        )
                    }
                }

                if ((selectedTab == SearchTab.ALL || selectedTab == SearchTab.ARTISTS) && results.artists.isNotEmpty()) {
                    item(key = "h_artists") {
                        Text("Artists", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = tokens.textPrimary, modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp))
                    }
                    val listToShow = if (selectedTab == SearchTab.ALL) results.artists.take(5) else results.artists
                    items(listToShow, key = { "sa_${it.name}" }) { artist ->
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

                if ((selectedTab == SearchTab.ALL || selectedTab == SearchTab.ALBUMS) && results.albums.isNotEmpty()) {
                    item(key = "h_albums") {
                        Text("Albums", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = tokens.textPrimary, modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp))
                    }
                    val listToShow = if (selectedTab == SearchTab.ALL) results.albums.take(5) else results.albums
                    items(listToShow, key = { "sal_${it.key}" }) { album ->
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

                if ((selectedTab == SearchTab.ALL || selectedTab == SearchTab.PLAYLISTS) && results.playlists.isNotEmpty()) {
                    item(key = "h_playlists") {
                        Text("Playlists", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = tokens.textPrimary, modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp))
                    }
                    items(results.playlists, key = { "sp_${it.id}" }) { playlist ->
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
