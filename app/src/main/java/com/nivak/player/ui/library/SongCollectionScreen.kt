package com.nivak.player.ui.library

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nivak.player.domain.model.Song
import com.nivak.player.ui.components.AlbumArt
import com.nivak.player.ui.components.SongRow
import com.nivak.player.ui.theme.NivakThemeTokens
import com.nivak.player.ui.theme.pressableScale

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
    modifier: Modifier = Modifier,
    onChangeCover: ((Uri) -> Unit)? = null
) {
    val tokens = NivakThemeTokens.colors
    val coverPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onChangeCover?.invoke(uri)
    }
    Column(modifier = modifier.fillMaxSize().background(tokens.background)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(tokens.iconCircleBg)
                    .pressableScale(pressedScale = 0.88f)
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = tokens.textPrimary, modifier = Modifier.size(19.dp))
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = tokens.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 156.dp)
        ) {
            item(key = "collection_header") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 22.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    AlbumArt(
                        artworkUri = artworkUri ?: songs.firstOrNull { it.artworkUri != null }?.artworkUri,
                        seed = title,
                        shape = RoundedCornerShape(20.dp),
                        iconSize = 52.dp,
                        modifier = Modifier
                            .size(172.dp)
                            .border(0.75.dp, tokens.glassBorder, RoundedCornerShape(20.dp))
                            .then(
                                if (onChangeCover != null) {
                                    Modifier.clickable {
                                        coverPicker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    }
                                } else Modifier
                            )
                    )
                    if (onChangeCover != null) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Tap cover to change artwork",
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.textMuted
                        )
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = tokens.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = subtitle.ifBlank { "${songs.size} tracks" },
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textMuted
                    )
                    Spacer(modifier = Modifier.height(18.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Button(
                            onClick = { if (songs.isNotEmpty()) onPlayAll(songs) },
                            enabled = songs.isNotEmpty(),
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = tokens.primaryButtonBg,
                                contentColor = tokens.primaryButtonFg
                            ),
                            modifier = Modifier.weight(1f).height(46.dp).pressableScale(pressedScale = 0.94f)
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Play")
                        }
                        OutlinedButton(
                            onClick = { if (songs.isNotEmpty()) onShufflePlay(songs) },
                            enabled = songs.isNotEmpty(),
                            shape = RoundedCornerShape(999.dp),
                            border = androidx.compose.foundation.BorderStroke(0.8.dp, tokens.divider),
                            modifier = Modifier.weight(1f).height(46.dp).pressableScale(pressedScale = 0.94f)
                        ) {
                            Icon(Icons.Rounded.Shuffle, contentDescription = null, tint = tokens.textPrimary, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Shuffle", color = tokens.textPrimary)
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                }
            }

            if (songs.isEmpty()) {
                item(key = "empty_col") {
                    Text(
                        text = "No songs in this collection yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp)
                    )
                }
            } else {
                items(songs, key = { "col_${it.id}" }) { song ->
                    SongRow(
                        song = song,
                        isPlaying = song.id == currentSongId,
                        showQualityTag = true,
                        onClick = { onPlaySong(song, songs) },
                        onLikeClick = { onToggleLike(song.id) },
                        onMoreClick = { onSongMore(song) },
                        modifier = Modifier.padding(horizontal = 6.dp)
                    )
                }
            }
        }
    }
}
