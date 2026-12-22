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
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlaylistAdd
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nivak.player.domain.model.Playlist
import com.nivak.player.domain.model.Song
import com.nivak.player.ui.theme.NivakMotion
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

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(rowBg)
            .pressableScale(pressedScale = 0.97f)
            .combinedClickable(
                onClick = onClick,
                onLongClick = resolvedLongClick?.let { handler ->
                    {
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
            IconButton(onClick = onMoreClick) {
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
    onDismiss: () -> Unit,
    onAddToPlaylist: (Long) -> Unit,
    onCreateNewPlaylist: (name: String, coverUri: String?) -> Unit
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    val tokens = com.nivak.player.ui.theme.NivakThemeTokens.colors

    GlassOverlayCard(
        title = "Add to Playlist",
        centeredHeader = true,
        showCloseButton = false,
        maxHeight = 480.dp,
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
        if (playlists.isEmpty()) {
            Text(
                text = "No custom playlists yet. Create one above!",
                style = MaterialTheme.typography.bodyMedium,
                color = fgSecondary,
                modifier = Modifier.padding(vertical = 14.dp, horizontal = 8.dp)
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                items(playlists, key = { it.id }) { playlist ->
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
                                "${playlist.songCount} songs",
                                style = MaterialTheme.typography.bodySmall,
                                color = fgSecondary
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
                onCreateNewPlaylist(name, coverUri)
                showCreateDialog = false
                onDismiss()
            }
        )
    }
}

@Composable
fun CreatePlaylistDialog(
    onDismiss: () -> Unit,
    onCreate: (name: String, coverUri: String?) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var selectedCover by remember { mutableStateOf<Uri?>(null) }

    val pickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) selectedCover = uri
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = com.nivak.player.ui.theme.NivakThemeTokens.colors.dialogBg,
        title = { Text("New Playlist", color = com.nivak.player.ui.theme.NivakThemeTokens.colors.textPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Playlist name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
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
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = if (selectedCover != null) "Cover selected (tap to change)" else "Optional cover image",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(name.trim(), selectedCover?.toString()) },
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
