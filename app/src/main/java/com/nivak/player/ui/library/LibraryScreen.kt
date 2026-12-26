package com.nivak.player.ui.library

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.nivak.player.domain.model.Album
import com.nivak.player.domain.model.Artist
import com.nivak.player.domain.model.FolderItem
import com.nivak.player.domain.model.LibraryFilter
import com.nivak.player.domain.model.LibrarySort
import com.nivak.player.domain.model.Playlist
import com.nivak.player.domain.model.Song
import com.nivak.player.ui.components.AlbumArt
import com.nivak.player.ui.components.CreatePlaylistDialog
import com.nivak.player.ui.theme.NivakThemeTokens
import com.nivak.player.ui.theme.obsidianGlass
import com.nivak.player.ui.theme.pressableScale

/**
 * Glassmorphic Library Screen matching the reference video (`video_2026-12-20_18-59-17.mp4`):
 *  - Compact balanced rounded-square cards for Liked Music, Favorites, User Playlists, and + New Playlist
 *  - Tasteful frosted-glass surfaces & subtle hairline borders respecting Dark/Light mode & ColorProfiles
 *  - Rounded-square Artist portrait cards
 */
@Composable
fun LibraryScreen(
    selectedFilter: LibraryFilter,
    selectedSort: LibrarySort,
    likedSongs: List<Song>,
    favoriteSongs: List<Song>,
    playlists: List<Playlist>,
    albums: List<Album>,
    artists: List<Artist>,
    folders: List<FolderItem>,
    allFolders: List<FolderItem> = folders,
    isScanning: Boolean = false,
    listState: LazyListState,
    onSelectFilter: (LibraryFilter) -> Unit,
    onSelectSort: (LibrarySort) -> Unit,
    onCreatePlaylist: (name: String, coverUri: String?) -> Unit,
    onDeletePlaylist: (Long) -> Unit,
    onToggleFolderExclusion: (folderPath: String, exclude: Boolean) -> Unit = { _, _ -> },
    onRescanFolders: () -> Unit = {},
    onOpenLiked: () -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenPlaylist: (Playlist) -> Unit,
    onOpenAlbum: (Album) -> Unit,
    onOpenArtist: (Artist) -> Unit,
    onOpenFolder: (FolderItem) -> Unit,
    modifier: Modifier = Modifier,
    ytSignedIn: Boolean = false,
    ytLikedCount: Int = 0,
    ytPlaylists: List<com.nivak.player.data.ytmusic.YtMusicItem> = emptyList(),
    onOpenYtLiked: () -> Unit = {},
    onOpenYtPlaylist: (com.nivak.player.data.ytmusic.YtMusicItem) -> Unit = {}
) {
    val tokens = NivakThemeTokens.colors
    var showCreateDialog by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showManageFoldersDialog by remember { mutableStateOf(false) }
    val filteredYtPlaylists = remember(ytPlaylists) {
        ytPlaylists.filterNot { pl ->
            val bid = pl.browseId.orEmpty().uppercase()
            val pid = pl.id.uppercase()
            val t = pl.title.trim().lowercase()
            bid == "VLLM" || bid == "LM" || bid == "VLLD" || pid == "VLLM" || pid == "LM" ||
                t == "liked music" || t == "liked songs" || t == "your likes"
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(tokens.background)
    ) {
        // Header row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Library", style = MaterialTheme.typography.displaySmall, color = tokens.textPrimary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box {
                    Row(
                        modifier = Modifier
                            .obsidianGlass(RoundedCornerShape(999.dp), tintColor = tokens.iconCircleBg, alpha = 0.85f, borderAlpha = 0.14f)
                            .pressableScale(pressedScale = 0.92f)
                            .clickable { showSortMenu = true }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = null, tint = tokens.textPrimary, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = when (selectedSort) {
                                LibrarySort.RECENT -> "Recent"
                                LibrarySort.ALPHABETICAL -> "A–Z"
                                LibrarySort.MOST_PLAYED -> "Top"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = tokens.textPrimary
                        )
                    }
                    DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                        DropdownMenuItem(text = { Text("Recent") }, onClick = { onSelectSort(LibrarySort.RECENT); showSortMenu = false })
                        DropdownMenuItem(text = { Text("A–Z") }, onClick = { onSelectSort(LibrarySort.ALPHABETICAL); showSortMenu = false })
                        DropdownMenuItem(text = { Text("Most Played") }, onClick = { onSelectSort(LibrarySort.MOST_PLAYED); showSortMenu = false })
                    }
                }
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .obsidianGlass(CircleShape, tintColor = tokens.iconCircleBg, alpha = 0.85f, borderAlpha = 0.14f)
                        .pressableScale(pressedScale = 0.88f)
                        .clickable { showCreateDialog = true },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Create playlist", tint = tokens.textPrimary, modifier = Modifier.size(20.dp))
                }
            }
        }

        // Glassmorphic filter pills
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(bottom = 10.dp)
        ) {
            items(LibraryFilter.entries) { filter ->
                val isSelected = selectedFilter == filter
                val bg by animateColorAsState(if (isSelected) tokens.chipActiveBg else tokens.chipInactiveBg, tween(180), label = "lf_bg")
                val fg by animateColorAsState(if (isSelected) tokens.chipActiveFg else tokens.chipInactiveFg, tween(180), label = "lf_fg")
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(bg)
                        .border(0.75.dp, if (isSelected) Color.Transparent else tokens.glassBorder, RoundedCornerShape(999.dp))
                        .pressableScale(pressedScale = 0.92f)
                        .clickable { onSelectFilter(filter) }
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = when (filter) {
                            LibraryFilter.PLAYLISTS -> "Playlists"
                            LibraryFilter.ALBUMS -> "Albums"
                            LibraryFilter.ARTISTS -> "Artists"
                            LibraryFilter.FOLDERS -> "Folders"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = fg
                    )
                }
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 6.dp, bottom = 156.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            when (selectedFilter) {
                LibraryFilter.PLAYLISTS -> {
                    // ── Compact Rounded-Square Playlists Carousel (matches reference video!)
                    item(key = "playlists_carousel_hdr") {
                        Text(
                            text = "Playlists",
                            style = MaterialTheme.typography.titleLarge,
                            color = tokens.textPrimary,
                            modifier = Modifier.padding(horizontal = 20.dp)
                        )
                    }

                    item(key = "playlists_carousel") {
                        val effectiveLikedCount = if (ytSignedIn && ytLikedCount > 0) ytLikedCount else likedSongs.size
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            item(key = "sq_liked") {
                                RoundedSquareActionCard(
                                    title = "Liked Music",
                                    subtitle = if (effectiveLikedCount == 1) "1 song" else "$effectiveLikedCount songs",
                                    icon = Icons.Rounded.ThumbUp,
                                    gradientColors = listOf(Color(0xFF8B5CF6), Color(0xFFEC4899)),
                                    iconTint = Color.White,
                                    onClick = { if (ytSignedIn) onOpenYtLiked() else onOpenLiked() }
                                )
                            }
                            items(playlists, key = { "sq_pl_${it.id}" }) { playlist ->
                                PlaylistSquareCard(
                                    playlist = playlist,
                                    onClick = { onOpenPlaylist(playlist) },
                                    onDelete = { onDeletePlaylist(playlist.id) }
                                )
                            }
                            item(key = "sq_new_pl") {
                                CreatePlaylistSquareCard(onClick = { showCreateDialog = true })
                            }
                        }
                    }

                    // ── Synced YouTube Music Playlists (duplicate Liked Music / LM auto-playlists excluded) ──
                    if (ytSignedIn && filteredYtPlaylists.isNotEmpty()) {
                        item(key = "yt_lib_hdr") {
                            Text(
                                text = "YouTube Music",
                                style = MaterialTheme.typography.titleLarge,
                                color = tokens.textPrimary,
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp)
                            )
                        }
                        item(key = "yt_lib_row") {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 20.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(filteredYtPlaylists, key = { "yt_sq_pl_${it.browseId ?: it.id}" }) { pl ->
                                    Column(
                                        modifier = Modifier
                                            .width(126.dp)
                                            .pressableScale(pressedScale = 0.94f)
                                            .clickable { onOpenYtPlaylist(pl) }
                                    ) {
                                        AlbumArt(
                                            artworkUri = pl.artworkUrl,
                                            seed = pl.title,
                                            shape = RoundedCornerShape(18.dp),
                                            modifier = Modifier.size(126.dp)
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = pl.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = tokens.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = pl.subtitle.ifBlank { "YT Playlist" },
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

                    // ── Artists Rounded-Square Portrait Row (matches reference video!)
                    if (artists.isNotEmpty()) {
                        item(key = "artists_carousel_hdr") {
                            Text(
                                text = "Artists",
                                style = MaterialTheme.typography.titleLarge,
                                color = tokens.textPrimary,
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp)
                            )
                        }
                        item(key = "artists_carousel") {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 20.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(artists.take(12), key = { "lib_art_sq_${it.name.lowercase()}" }) { artist ->
                                    Column(
                                        modifier = Modifier
                                            .width(126.dp)
                                            .pressableScale(pressedScale = 0.94f)
                                            .clickable { onOpenArtist(artist) }
                                    ) {
                                        AlbumArt(
                                            artworkUri = artist.artworkUri,
                                            seed = artist.name,
                                            shape = RoundedCornerShape(18.dp),
                                            iconSize = 36.dp,
                                            modifier = Modifier
                                                .size(126.dp)
                                                .border(0.75.dp, tokens.glassBorder, RoundedCornerShape(18.dp))
                                        )
                                        Spacer(modifier = Modifier.height(7.dp))
                                        Text(artist.name, style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(if (artist.songCount == 1) "1 song" else "${artist.songCount} songs", style = MaterialTheme.typography.bodySmall, color = tokens.textMuted)
                                    }
                                }
                            }
                        }
                    }

                    // ── Glassmorphic Device Folder List
                    val deviceFolders = folders.filter { it.songCount >= 2 }.take(6)
                    if (deviceFolders.isNotEmpty()) {
                        item(key = "hdr_device_pl") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "DEVICE FOLDERS",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = tokens.textMuted
                                )
                                Text(
                                    "Manage",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = tokens.accent,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { showManageFoldersDialog = true }
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        items(deviceFolders, key = { "dpl_${it.path}" }) { folder ->
                            GlassFolderRow(
                                folder = folder,
                                onClick = { onOpenFolder(folder) },
                                onToggleExclude = { exclude -> onToggleFolderExclusion(folder.path, exclude) },
                                modifier = Modifier.padding(horizontal = 20.dp)
                            )
                        }
                    }
                }

                LibraryFilter.ALBUMS -> {
                    item(key = "albums_grid") {
                        Column(
                            modifier = Modifier.padding(horizontal = 20.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            albums.chunked(2).forEach { pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    pair.forEach { album ->
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .pressableScale(pressedScale = 0.94f)
                                                .clickable { onOpenAlbum(album) }
                                        ) {
                                            AlbumArt(
                                                artworkUri = album.artworkUri,
                                                seed = album.title,
                                                shape = RoundedCornerShape(18.dp),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .aspectRatio(1f)
                                                    .border(0.75.dp, tokens.glassBorder, RoundedCornerShape(18.dp))
                                            )
                                            Spacer(modifier = Modifier.height(7.dp))
                                            Text(album.title, style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("${album.artist} • ${album.songCount} ${if (album.songCount == 1) "song" else "songs"}", style = MaterialTheme.typography.bodySmall, color = tokens.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                    if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }

                LibraryFilter.ARTISTS -> {
                    item(key = "artists_grid") {
                        Column(
                            modifier = Modifier.padding(horizontal = 20.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            artists.chunked(2).forEach { pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    pair.forEach { artist ->
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .pressableScale(pressedScale = 0.94f)
                                                .clickable { onOpenArtist(artist) }
                                        ) {
                                            AlbumArt(
                                                artworkUri = artist.artworkUri,
                                                seed = artist.name,
                                                shape = RoundedCornerShape(20.dp),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .aspectRatio(1f)
                                                    .border(0.75.dp, tokens.glassBorder, RoundedCornerShape(20.dp))
                                            )
                                            Spacer(modifier = Modifier.height(7.dp))
                                            Text(artist.name, style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("${artist.songCount} ${if (artist.songCount == 1) "song" else "songs"} • ${artist.albumCount} ${if (artist.albumCount == 1) "album" else "albums"}", style = MaterialTheme.typography.bodySmall, color = tokens.textMuted, maxLines = 1)
                                        }
                                    }
                                    if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }

                LibraryFilter.FOLDERS -> {
                    item(key = "folders_manage_bar") {
                        val activeCount = allFolders.count { !it.isExcluded }
                        val excludedCount = allFolders.count { it.isExcluded }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (excludedCount > 0) "$activeCount included • $excludedCount excluded" else "$activeCount local folders",
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.textMuted
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Row(
                                    modifier = Modifier
                                        .obsidianGlass(RoundedCornerShape(999.dp), tintColor = tokens.iconCircleBg, alpha = 0.85f, borderAlpha = 0.14f)
                                        .pressableScale(pressedScale = 0.92f)
                                        .clickable(enabled = !isScanning) { onRescanFolders() }
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (isScanning) {
                                        CircularProgressIndicator(modifier = Modifier.size(13.dp), strokeWidth = 1.8.dp, color = tokens.accent)
                                    } else {
                                        Icon(Icons.Rounded.Refresh, contentDescription = "Rescan folders", tint = tokens.textPrimary, modifier = Modifier.size(14.dp))
                                    }
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Scan", style = MaterialTheme.typography.labelMedium, color = tokens.textPrimary)
                                }
                                Row(
                                    modifier = Modifier
                                        .obsidianGlass(RoundedCornerShape(999.dp), tintColor = tokens.accentSoft, alpha = 0.92f, borderAlpha = 0.22f)
                                        .pressableScale(pressedScale = 0.92f)
                                        .clickable { showManageFoldersDialog = true }
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.Folder, contentDescription = null, tint = tokens.accent, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Manage", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold), color = tokens.accent)
                                }
                            }
                        }
                    }

                    if (allFolders.isEmpty()) {
                        item(key = "folders_empty") {
                            Text(
                                text = "No local audio folders found yet. Tap Scan to refresh your device library.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = tokens.textMuted,
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)
                            )
                        }
                    } else {
                        items(allFolders, key = { "fld_${it.path}" }) { folder ->
                            GlassFolderRow(
                                folder = folder,
                                onClick = {
                                    if (folder.isExcluded) {
                                        onToggleFolderExclusion(folder.path, false)
                                    } else {
                                        onOpenFolder(folder)
                                    }
                                },
                                onToggleExclude = { exclude -> onToggleFolderExclusion(folder.path, exclude) },
                                modifier = Modifier.padding(horizontal = 20.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreatePlaylistDialog(
            onDismiss = { showCreateDialog = false },
            onCreate = { name, coverUri ->
                onCreatePlaylist(name, coverUri)
                showCreateDialog = false
            }
        )
    }

    if (showManageFoldersDialog) {
        ManageFoldersDialog(
            folders = allFolders,
            isScanning = isScanning,
            onToggleExclude = onToggleFolderExclusion,
            onRescan = onRescanFolders,
            onDismiss = { showManageFoldersDialog = false }
        )
    }
}

@Composable
private fun RoundedSquareActionCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    gradientColors: List<Color>,
    iconTint: Color,
    onClick: () -> Unit
) {
    val tokens = NivakThemeTokens.colors
    Column(
        modifier = Modifier
            .width(134.dp)
            .pressableScale(pressedScale = 0.94f)
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .size(134.dp)
                .shadow(if (tokens.isDark) 0.dp else 8.dp, RoundedCornerShape(20.dp), ambientColor = gradientColors.first().copy(alpha = 0.25f))
                .clip(RoundedCornerShape(20.dp))
                .background(Brush.linearGradient(gradientColors))
                .border(0.75.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(20.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = title, tint = iconTint, modifier = Modifier.size(48.dp))
        }
        Spacer(modifier = Modifier.height(7.dp))
        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = tokens.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = tokens.textMuted, maxLines = 1)
    }
}

@Composable
private fun PlaylistSquareCard(
    playlist: Playlist,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val tokens = NivakThemeTokens.colors
    Column(
        modifier = Modifier
            .width(134.dp)
            .pressableScale(pressedScale = 0.94f)
            .clickable(onClick = onClick)
    ) {
        Box(modifier = Modifier.size(134.dp)) {
            AlbumArt(
                artworkUri = playlist.coverUri ?: playlist.fallbackArtworkUri,
                seed = playlist.name,
                shape = RoundedCornerShape(20.dp),
                iconSize = 38.dp,
                modifier = Modifier
                    .fillMaxSize()
                    .border(0.75.dp, tokens.glassBorder, RoundedCornerShape(20.dp))
            )
            IconButton(
                onClick = onDelete,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(5.dp)
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.48f))
            ) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete playlist", tint = Color.White, modifier = Modifier.size(15.dp))
            }
        }
        Spacer(modifier = Modifier.height(7.dp))
        Text(playlist.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = tokens.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(if (playlist.songCount == 1) "1 song" else "${playlist.songCount} songs", style = MaterialTheme.typography.bodySmall, color = tokens.textMuted, maxLines = 1)
    }
}

@Composable
private fun CreatePlaylistSquareCard(
    onClick: () -> Unit
) {
    val tokens = NivakThemeTokens.colors
    Column(
        modifier = Modifier
            .width(134.dp)
            .pressableScale(pressedScale = 0.94f)
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .size(134.dp)
                .obsidianGlass(
                    shape = RoundedCornerShape(20.dp),
                    tintColor = tokens.surfaceElevated,
                    alpha = if (tokens.isDark) 0.78f else 0.90f,
                    borderAlpha = if (tokens.isDark) 0.16f else 0.10f
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.Add, contentDescription = "New playlist", tint = tokens.accent, modifier = Modifier.size(40.dp))
        }
        Spacer(modifier = Modifier.height(7.dp))
        Text("New playlist", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = tokens.textPrimary, maxLines = 1)
        Text("Custom artwork", style = MaterialTheme.typography.bodySmall, color = tokens.textMuted, maxLines = 1)
    }
}

@Composable
private fun GlassFolderRow(
    folder: FolderItem,
    onClick: () -> Unit,
    onToggleExclude: ((Boolean) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val tokens = NivakThemeTokens.colors
    val rowAlpha = if (folder.isExcluded) 0.56f else 1f
    Row(
        modifier = modifier
            .fillMaxWidth()
            .alpha(rowAlpha)
            .obsidianGlass(
                shape = RoundedCornerShape(16.dp),
                tintColor = tokens.surfaceElevated,
                alpha = if (tokens.isDark) 0.62f else 0.85f,
                borderAlpha = if (tokens.isDark) 0.12f else 0.08f
            )
            .pressableScale(pressedScale = 0.97f)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(if (folder.isExcluded) tokens.surfaceHighest else tokens.iconCircleBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (folder.isExcluded) Icons.Rounded.FolderOff else Icons.Rounded.Folder,
                contentDescription = null,
                tint = if (folder.isExcluded) tokens.textMuted else tokens.accent,
                modifier = Modifier.size(21.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(folder.name, style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                text = if (folder.isExcluded) {
                    "Excluded • ${folder.songCount} songs • tap to re-add"
                } else {
                    "${folder.songCount} songs • ${folder.path}"
                },
                style = MaterialTheme.typography.bodySmall,
                color = tokens.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (onToggleExclude != null) {
            Spacer(modifier = Modifier.width(6.dp))
            IconButton(
                onClick = { onToggleExclude(!folder.isExcluded) },
                modifier = Modifier.size(34.dp).pressableScale(pressedScale = 0.86f)
            ) {
                Icon(
                    imageVector = if (folder.isExcluded) Icons.Rounded.AddCircleOutline else Icons.Rounded.CheckCircle,
                    contentDescription = if (folder.isExcluded) "Include folder" else "Exclude folder",
                    tint = if (folder.isExcluded) tokens.textMuted else tokens.accent,
                    modifier = Modifier.size(21.dp)
                )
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
                    Text(
                        "Toggle folders to include or exclude",
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textMuted
                    )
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
                                .clickable { onToggleExclude(folder.path, !folder.isExcluded) }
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
