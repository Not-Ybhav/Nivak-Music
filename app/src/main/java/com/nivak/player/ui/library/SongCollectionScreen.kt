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
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.nivak.player.domain.model.Song
import com.nivak.player.ui.components.AlbumArt
import com.nivak.player.ui.components.AnimatedArtistHeaderVideo
import com.nivak.player.ui.theme.pressableScale
import com.nivak.player.ui.theme.rememberNivakHaptics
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
@OptIn(ExperimentalFoundationApi::class)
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
    onChangeCover: ((Uri) -> Unit)? = null,
    isArtistHeader: Boolean = false,
    animatedArtistCanvasEnabled: Boolean = true,
    animatedArtworkOnMobileData: Boolean = false
) {
    BackHandler { onBack() }

    val resolvedArt = artworkUri ?: songs.firstOrNull { !it.artworkUri.isNullOrBlank() }?.artworkUri
    var videoBgColor by remember(title, isArtistHeader) { mutableStateOf<Color?>(null) }
    var artistLogoUrl by remember(title, isArtistHeader) { mutableStateOf<String?>(null) }
    val palette = rememberExtractedPageColors(
        imageUrl = resolvedArt,
        fallbackBg = Color(0xFF1F1D22),
        overrideBgColor = if (isArtistHeader) videoBgColor else null
    )
    val listState = rememberLazyListState()
    val haptics = rememberNivakHaptics()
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
                        AsyncImage(
                            model = resolvedArt,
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
                                    .pressableScale(0.90f)
                                    .clickable(enabled = songs.isNotEmpty()) { onShufflePlay(songs) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.Shuffle, contentDescription = "Shuffle", tint = Color.White, modifier = Modifier.size(21.dp))
                            }
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(palette.playAccent)
                                    .pressableScale(0.94f)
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

            if (songs.isEmpty()) {
                item(key = "empty_col") {
                    Text(
                        text = "No songs in this collection yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.7f),
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp)
                    )
                }
            } else {
                itemsIndexed(songs, key = { _, s -> "col_${s.id}" }) { _, song ->
                    val isCurrent = song.id == currentSongId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (isCurrent) palette.playAccent.copy(alpha = 0.14f) else Color.Transparent)
                            .combinedClickable(
                                onClick = { onPlaySong(song, songs) },
                                onLongClick = {
                                    haptics.tick()
                                    onSongMore(song)
                                }
                            )
                            .padding(start = 18.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AlbumArt(
                            artworkUri = song.artworkUri,
                            seed = "${song.title}-${song.artist}",
                            shape = RoundedCornerShape(9.dp),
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
                        IconButton(onClick = { onSongMore(song) }, modifier = Modifier.size(36.dp)) {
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
        }

        // Top floating / sticky frosted bar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.dominantBg.copy(alpha = topBarBgAlpha))
        ) {
            Column(modifier = Modifier.fillMaxWidth().statusBarsPadding()) {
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
                            .clickable(onClick = onBack),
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
                    }
                }
                if (isScrolled) {
                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                }
            }
        }
    }
}
