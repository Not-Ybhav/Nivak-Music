package com.nivak.player.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import com.nivak.player.ui.components.NivakAnchorRegistry
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.border
import com.nivak.player.data.spotify.YtPlaylistPrivacy
import com.nivak.player.data.ytmusic.YtMusicItem
import com.nivak.player.domain.model.Playlist
import com.nivak.player.domain.model.Song
import com.nivak.player.ui.theme.NivakMotion
import com.nivak.player.ui.theme.NivakSwitch
import com.nivak.player.ui.theme.NivakThemeTokens
import com.nivak.player.ui.theme.pressableScale
import com.nivak.player.ui.theme.rememberNivakHaptics
import com.nivak.player.util.FormatUtils

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SongRow(
    song: Song,
    isPlaying: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onMoreClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    onLikeClick: (() -> Unit)? = null,
    showQualityTag: Boolean = false
) {
    val haptics = rememberNivakHaptics()
    val rowBg = if (isPlaying) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else Color.Transparent
    val resolvedLongClick = onLongClick ?: onMoreClick

    var rowBounds by remember { mutableStateOf(Rect.Zero) }
    var moreBtnBounds by remember { mutableStateOf(Rect.Zero) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .onGloballyPositioned { coords ->
                val r = coords.boundsInRoot()
                rowBounds = r
                NivakAnchorRegistry.registerBounds(r)
            }
            .clip(RoundedCornerShape(16.dp))
            .background(rowBg)
            .pressableScale(pressedScale = 0.97f)
            .combinedClickable(
                onClick = onClick,
                onLongClick = resolvedLongClick?.let { handler ->
                    {
                        if (!rowBounds.isEmpty) NivakAnchorRegistry.recordTap(rowBounds)
                        haptics.tick()
                        handler()
                    }
                }
            )
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AlbumArt(
            artworkUri = song.artworkUri,
            seed = "${song.title}-${song.artist}",
            shape = RoundedCornerShape(10.dp),
            iconSize = 22.dp,
            modifier = Modifier.size(52.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = song.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (isPlaying) FontWeight.Bold else FontWeight.Medium,
                    color = if (isPlaying) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (song.isPinned) {
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.Rounded.PushPin,
                        contentDescription = "Pinned",
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "${song.artist} • ${FormatUtils.formatDuration(song.durationMs)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (showQualityTag && song.isLossless) {
                    AudioQualityBadge(
                        quality = song.qualityInfo,
                        showDetailText = false,
                        compact = true,
                        contentColorOverride = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        if (onLikeClick != null) {
            val scale by animateFloatAsState(
                targetValue = if (song.isLiked) 1.2f else 1f,
                animationSpec = NivakMotion.BounceSpring,
                label = "like_scale"
            )
            IconButton(onClick = onLikeClick) {
                Icon(
                    imageVector = if (song.isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = "Like",
                    tint = if (song.isLiked) Color(0xFFFF3B5C) else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.scale(scale)
                )
            }
        }
        if (onMoreClick != null) {
            IconButton(
                onClick = {
                    if (!moreBtnBounds.isEmpty) NivakAnchorRegistry.recordTap(moreBtnBounds)
                    onMoreClick()
                },
                modifier = Modifier.onGloballyPositioned { coords ->
                    val r = coords.boundsInRoot()
                    moreBtnBounds = r
                    NivakAnchorRegistry.registerBounds(r)
                }
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "More options",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun AddToPlaylistBottomSheet(
    song: Song,
    playlists: List<Playlist>,
    editableYtPlaylists: List<YtMusicItem> = emptyList(),
    syncedPlaylistIds: Set<Long> = emptySet(),
    ytSignedIn: Boolean = false,
    onDismiss: () -> Unit,
    onAddToPlaylist: (Long) -> Unit,
    onAddToYtPlaylist: (YtMusicItem) -> Unit = {},
    onCreateNewPlaylist: (name: String, coverUri: String?, syncWithYtMusic: Boolean, privacy: YtPlaylistPrivacy) -> Unit
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    val tokens = NivakThemeTokens.colors

    GlassOverlayCard(
        title = "Add to Playlist",
        centeredHeader = true,
        showCloseButton = false,
        maxHeight = 520.dp,
        onDismiss = onDismiss
    ) { dismissAnimated ->
        val fgPrimary = if (tokens.isDark) Color.White else Color(0xFF111318)
        val fgSecondary = if (tokens.isDark) Color.White.copy(alpha = 0.72f) else Color(0xFF4B5260)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .pressableScale(pressedScale = 0.96f)
                .clickable { showCreateDialog = true }
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(if (tokens.isDark) Color.White.copy(alpha = 0.22f) else Color.Black.copy(alpha = 0.08f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = null,
                    tint = fgPrimary,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = "New Playlist",
                style = MaterialTheme.typography.titleMedium,
                color = fgPrimary,
                fontWeight = FontWeight.SemiBold
            )
        }

        Spacer(modifier = Modifier.height(6.dp))
        if (playlists.isEmpty() && editableYtPlaylists.isEmpty()) {
            Text(
                text = "No playlists yet. Create one above!",
                style = MaterialTheme.typography.bodyMedium,
                color = fgSecondary,
                modifier = Modifier.padding(vertical = 14.dp, horizontal = 8.dp)
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().heightIn(max = 350.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (playlists.isNotEmpty()) {
                    item(key = "hdr_nivak_pl") {
                        Text(
                            text = "NIVAK PLAYLISTS",
                            style = MaterialTheme.typography.labelSmall,
                            color = fgSecondary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    items(playlists, key = { "nivak_${it.id}" }) { playlist ->
                        val isSynced = playlist.id in syncedPlaylistIds
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .pressableScale(pressedScale = 0.97f)
                                .clickable {
                                    onAddToPlaylist(playlist.id)
                                    dismissAnimated()
                                }
                                .padding(vertical = 8.dp, horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AlbumArt(
                                artworkUri = playlist.coverUri ?: playlist.fallbackArtworkUri,
                                seed = playlist.name,
                                shape = RoundedCornerShape(10.dp),
                                iconSize = 20.dp,
                                modifier = Modifier.size(44.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = playlist.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = fgPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (isSynced) "${playlist.songCount} songs • Synced to YT Music" else "${playlist.songCount} songs",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = fgSecondary
                                )
                            }
                        }
                    }
                }
                if (editableYtPlaylists.isNotEmpty()) {
                    item(key = "hdr_yt_pl") {
                        Text(
                            text = "YOUTUBE MUSIC PLAYLISTS",
                            style = MaterialTheme.typography.labelSmall,
                            color = fgSecondary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                        )
                    }
                    items(editableYtPlaylists, key = { "yt_${it.browseId ?: it.id}" }) { ytPl ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .pressableScale(pressedScale = 0.97f)
                                .clickable {
                                    onAddToYtPlaylist(ytPl)
                                    dismissAnimated()
                                }
                                .padding(vertical = 8.dp, horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AlbumArt(
                                artworkUri = ytPl.artworkUrl,
                                seed = ytPl.title,
                                shape = RoundedCornerShape(10.dp),
                                iconSize = 20.dp,
                                modifier = Modifier.size(44.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = ytPl.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = fgPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = ytPl.subtitle.ifBlank { "YouTube Music" },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = fgSecondary,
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

    if (showCreateDialog) {
        CreatePlaylistDialog(
            ytSignedIn = ytSignedIn,
            onDismiss = { showCreateDialog = false },
            onCreate = { name, coverUri, syncYt, privacy ->
                onCreateNewPlaylist(name, coverUri, syncYt, privacy)
                showCreateDialog = false
                onDismiss()
            }
        )
    }
}

@Composable
fun CreatePlaylistDialog(
    ytSignedIn: Boolean = false,
    onDismiss: () -> Unit,
    onCreate: (name: String, coverUri: String?, syncWithYtMusic: Boolean, privacy: YtPlaylistPrivacy) -> Unit
) {
    val tokens = NivakThemeTokens.colors
    var name by remember { mutableStateOf("") }
    var selectedCover by remember { mutableStateOf<Uri?>(null) }
    var syncWithYt by remember(ytSignedIn) { mutableStateOf(ytSignedIn) }
    var privacy by remember { mutableStateOf(YtPlaylistPrivacy.PRIVATE) }

    val pickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) selectedCover = uri
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = tokens.dialogBg,
        title = {
            Column {
                Text("New playlist", color = tokens.textPrimary, fontWeight = FontWeight.Bold)
                Text(
                    text = if (syncWithYt && ytSignedIn) {
                        "Saved to your YouTube Music account"
                    } else if (!ytSignedIn) {
                        "Sign in with Google in Settings to sync playlists"
                    } else {
                        "Saved locally on Nivak Player"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textMuted
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    placeholder = { Text("Playlist name", color = tokens.textMuted) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                // Sync with YouTube Music toggle (ON by default when signed in; disabled with hint if signed out)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(if (ytSignedIn) 1f else 0.55f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(tokens.surfaceElevated)
                        .clickable(enabled = ytSignedIn) { syncWithYt = !syncWithYt }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Sync with YouTube Music",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = tokens.textPrimary
                        )
                        Text(
                            text = if (ytSignedIn) {
                                if (syncWithYt) "Changes sync to your YT Music account" else "Keep on device only"
                            } else {
                                "Sign in with Google to enable YT Music sync"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.textMuted
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    NivakSwitch(
                        checked = ytSignedIn && syncWithYt,
                        onCheckedChange = { if (ytSignedIn) syncWithYt = it },
                        enabled = ytSignedIn
                    )
                }

                // WHO CAN SEE IT (Private default, Unlisted, Public) matching reference screenshot
                if (ytSignedIn && syncWithYt) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "WHO CAN SEE IT",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = tokens.textMuted
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            YtPlaylistPrivacy.entries.forEach { opt ->
                                val selected = privacy == opt
                                val pillBg = if (selected) {
                                    if (tokens.isDark) Color.White else tokens.accent
                                } else {
                                    tokens.surfaceElevated
                                }
                                val pillFg = if (selected) {
                                    if (tokens.isDark) Color(0xFF111318) else tokens.onAccent
                                } else {
                                    tokens.textSecondary
                                }
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(pillBg)
                                        .border(0.75.dp, if (selected) Color.Transparent else tokens.divider, RoundedCornerShape(999.dp))
                                        .pressableScale(0.94f)
                                        .clickable { privacy = opt }
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = when (opt) {
                                            YtPlaylistPrivacy.PRIVATE -> Icons.Rounded.Lock
                                            YtPlaylistPrivacy.UNLISTED -> Icons.Rounded.Link
                                            YtPlaylistPrivacy.PUBLIC -> Icons.Rounded.Public
                                        },
                                        contentDescription = null,
                                        tint = pillFg,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = opt.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = pillFg
                                    )
                                }
                            }
                        }
                    }
                }

                // Optional cover image picker
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(tokens.surfaceElevated)
                        .clickable {
                            pickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (selectedCover != null) {
                        AlbumArt(
                            artworkUri = selectedCover.toString(),
                            seed = name,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.size(40.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Image,
                            contentDescription = null,
                            tint = tokens.textMuted
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = if (selectedCover != null) "Cover selected (tap to change)" else "Optional cover image",
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textMuted
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(name.trim(), selectedCover?.toString(), ytSignedIn && syncWithYt, privacy) },
                enabled = name.isNotBlank()
            ) {
                Text("Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun SongInfoDialog(
    song: Song,
    onDismiss: () -> Unit
) {
    val quality = song.qualityInfo
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = com.nivak.player.ui.theme.NivakThemeTokens.colors.dialogBg,
        title = { Text("Song Info", color = com.nivak.player.ui.theme.NivakThemeTokens.colors.textPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                InfoRow("Title", song.title)
                InfoRow("Artist", song.artist)
                InfoRow("Album", song.album)
                if (song.genre.isNotBlank()) InfoRow("Genre", song.genre)
                if (song.year > 0) InfoRow("Year", song.year.toString())
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                InfoRow("Format", "${quality.codecDisplay} (${quality.badgeLabel})")
                InfoRow("Bitrate", if (song.bitrateKbps > 0) "${song.bitrateKbps} kbps" else "Unknown")
                InfoRow("Sample Rate", FormatUtils.formatSampleRate(song.sampleRateHz))
                if (song.bitDepth > 0) InfoRow("Bit Depth", "${song.bitDepth}-bit")
                InfoRow("Duration", FormatUtils.formatDuration(song.durationMs))
                InfoRow("File Size", FormatUtils.formatFileSize(song.fileSizeBytes))
                InfoRow("Path", song.filePath.ifBlank { song.contentUri })
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
private fun InfoRow(label: String, value: String) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
