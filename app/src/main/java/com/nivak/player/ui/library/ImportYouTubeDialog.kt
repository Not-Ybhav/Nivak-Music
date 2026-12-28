package com.nivak.player.ui.library

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PlayCircleFilled
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nivak.player.data.spotify.YtPlaylistPrivacy
import com.nivak.player.data.ytmusic.YouTubePlaylistImporter
import com.nivak.player.ui.components.GlassOverlayCard
import com.nivak.player.ui.theme.NivakThemeTokens
import com.nivak.player.ui.theme.pressableScale

enum class YouTubeImportPhase {
    IDLE,
    FETCHING,
    SAVING,
    COMPLETED,
    ERROR
}

data class YouTubeImportUiState(
    val phase: YouTubeImportPhase = YouTubeImportPhase.IDLE,
    val playlistTitle: String = "",
    val trackCount: Int = 0,
    val joinedCollaboration: Boolean = false,
    val savedToYtMusic: Boolean = false,
    val selectedPrivacy: YtPlaylistPrivacy = YtPlaylistPrivacy.PRIVATE,
    val errorMessage: String? = null
) {
    val isRunning: Boolean
        get() = phase == YouTubeImportPhase.FETCHING || phase == YouTubeImportPhase.SAVING
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ImportYouTubeDialog(
    ytSignedIn: Boolean,
    importState: YouTubeImportUiState,
    anchorInRoot: Offset? = null,
    onStartImport: (link: String, privacy: YtPlaylistPrivacy, joinIfCollaborative: Boolean) -> Unit,
    onCancelImport: () -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = NivakThemeTokens.colors
    var link by remember { mutableStateOf("") }
    var privacy by remember(ytSignedIn) { mutableStateOf(YtPlaylistPrivacy.PRIVATE) }
    var joinCollab by remember(ytSignedIn) { mutableStateOf(true) }

    val parsedLink = remember(link) { YouTubePlaylistImporter.extractPlaylistLink(link) }
    val isValidLink = parsedLink != null
    val isCollabInvite = parsedLink?.isCollaborativeInvite == true
    val ytRed = Color(0xFFFF0033)

    GlassOverlayCard(
        title = "Import YouTube",
        subtitle = if (isCollabInvite) "Collaborative playlist invite detected" else "From a YouTube Music playlist link",
        centeredHeader = true,
        showCloseButton = false,
        anchorInRoot = anchorInRoot,
        onDismiss = {
            if (importState.isRunning) onCancelImport()
            onDismiss()
        }
    ) { dismissAnimated ->
        when {
            importState.isRunning -> {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = when (importState.phase) {
                            YouTubeImportPhase.FETCHING -> "Loading playlist from YouTube Music…"
                            YouTubeImportPhase.SAVING ->
                                if (isCollabInvite && joinCollab) "Joining collaborative playlist…"
                                else "Importing ${importState.playlistTitle.ifBlank { "playlist" }}…"
                            else -> "Working…"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = tokens.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(999.dp)),
                        color = ytRed,
                        trackColor = tokens.chipInactiveBg
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = onCancelImport) {
                            Text("Cancel", color = Color(0xFFFF6B6B))
                        }
                    }
                }
            }

            importState.phase == YouTubeImportPhase.COMPLETED -> {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = ytRed,
                            modifier = Modifier.size(26.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = importState.playlistTitle.ifBlank { "Playlist imported" },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = tokens.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = when {
                                    importState.joinedCollaboration ->
                                        "Joined collaborative playlist on YouTube Music"
                                    importState.savedToYtMusic ->
                                        "Imported ${importState.trackCount} tracks to YouTube Music (${importState.selectedPrivacy.label})"
                                    else ->
                                        "Saved ${importState.trackCount} tracks to your Nivak Library"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.textSecondary
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Button(
                            onClick = dismissAnimated,
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = tokens.primaryButtonBg,
                                contentColor = tokens.primaryButtonFg
                            )
                        ) {
                            Text("Done")
                        }
                    }
                }
            }

            importState.phase == YouTubeImportPhase.ERROR -> {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = Color(0xFFFF6B6B),
                            modifier = Modifier.size(24.dp)
                        )
                        Text(
                            text = importState.errorMessage ?: "Could not import this YouTube playlist.",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.textPrimary
                        )
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = dismissAnimated) {
                            Text("Close", color = tokens.textSecondary)
                        }
                    }
                }
            }

            else -> {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(ytRed.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayCircleFilled,
                                contentDescription = null,
                                tint = ytRed,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Text(
                            text = "Paste a YouTube, YouTube Music, or collaborative playlist invite link.",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.textSecondary
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = link,
                        onValueChange = { link = it },
                        singleLine = true,
                        leadingIcon = {
                            Icon(Icons.Rounded.Link, contentDescription = null, tint = tokens.textMuted)
                        },
                        placeholder = {
                            Text(
                                "https://music.youtube.com/playlist?list=...",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        isError = link.isNotBlank() && !isValidLink,
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ytRed,
                            unfocusedBorderColor = tokens.divider,
                            focusedTextColor = tokens.textPrimary,
                            unfocusedTextColor = tokens.textPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    AnimatedVisibility(visible = isCollabInvite) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(ytRed.copy(alpha = 0.12f))
                                    .border(1.dp, ytRed.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                                    .clickable(enabled = ytSignedIn) { joinCollab = !joinCollab }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.GroupAdd,
                                    contentDescription = null,
                                    tint = ytRed,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (ytSignedIn) {
                                            if (joinCollab) "Join as collaborator (recommended)" else "Copy playlist instead of joining"
                                        } else {
                                            "Sign in with Google in Settings to join as collaborator"
                                        },
                                        style = MaterialTheme.typography.labelLarge,
                                        color = tokens.textPrimary
                                    )
                                    Text(
                                        text = if (ytSignedIn && joinCollab) {
                                            "Adds you as an editor to the shared YouTube Music playlist."
                                        } else {
                                            "Imports the current tracks into your library."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = tokens.textMuted
                                    )
                                }
                            }
                        }
                    }

                    if (ytSignedIn && (!isCollabInvite || !joinCollab)) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Visibility on YouTube Music",
                            style = MaterialTheme.typography.labelLarge,
                            color = tokens.textSecondary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            YtPlaylistPrivacy.entries.forEach { opt ->
                                val selected = opt == privacy
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(if (selected) tokens.chipActiveBg else tokens.chipInactiveBg)
                                        .pressableScale(0.95f)
                                        .clickable { privacy = opt }
                                        .padding(horizontal = 14.dp, vertical = 7.dp)
                                ) {
                                    Text(
                                        text = opt.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) tokens.chipActiveFg else tokens.chipInactiveFg
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = dismissAnimated) {
                            Text("Cancel", color = tokens.textSecondary)
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = { onStartImport(link.trim(), privacy, isCollabInvite && ytSignedIn && joinCollab) },
                            enabled = isValidLink,
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ytRed,
                                contentColor = Color.White,
                                disabledContainerColor = tokens.chipInactiveBg,
                                disabledContentColor = tokens.textMuted
                            )
                        ) {
                            Text(if (isCollabInvite && ytSignedIn && joinCollab) "Join" else "Import")
                        }
                    }
                }
            }
        }
    }
}
