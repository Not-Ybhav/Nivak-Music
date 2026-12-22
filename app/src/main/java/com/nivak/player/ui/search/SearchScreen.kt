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
import com.nivak.player.domain.model.Album
import com.nivak.player.domain.model.Artist
import com.nivak.player.domain.model.Playlist
import com.nivak.player.domain.model.SearchResult
import com.nivak.player.domain.model.Song
import com.nivak.player.ui.components.AlbumArt
import com.nivak.player.ui.components.SongRow
import com.nivak.player.ui.theme.NivakThemeTokens
import com.nivak.player.ui.theme.pressableScale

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
    modifier: Modifier = Modifier
) {
    val tokens = NivakThemeTokens.colors
    var selectedTab by remember { mutableStateOf(SearchTab.ALL) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(tokens.background)
    ) {
        Text(
            text = "Search",
            style = MaterialTheme.typography.displaySmall,
            color = tokens.textPrimary,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 12.dp)
        )

        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            placeholder = { Text("Songs, artists, albums…", color = tokens.textMuted) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = tokens.textMuted) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }) {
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
            keyboardActions = KeyboardActions(onSearch = { onSubmitQuery(query) }),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
        )

        if (isSearching) {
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
