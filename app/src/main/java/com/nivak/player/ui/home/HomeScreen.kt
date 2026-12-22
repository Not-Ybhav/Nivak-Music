package com.nivak.player.ui.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nivak.player.domain.model.Artist
import com.nivak.player.domain.model.Mix
import com.nivak.player.domain.model.ScanProgress
import com.nivak.player.domain.model.Song
import com.nivak.player.ui.components.AlbumArt
import com.nivak.player.ui.components.AudioQualityBadge
import com.nivak.player.ui.theme.NivakMotion
import com.nivak.player.ui.theme.NivakThemeTokens
import com.nivak.player.ui.theme.pressableScale
import com.nivak.player.ui.theme.rememberNivakHaptics
import com.nivak.player.util.FormatUtils
import com.nivak.player.util.PermissionUtils

private enum class HomeFilter(val label: String) {
    ALL("All"),
    PINNED("Pinned"),
    RECENT("Recent"),
    LOSSLESS("Lossless")
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    userName: String,
    allSongs: List<Song>,
    speedDial: List<Song>,
    topPicks: List<Song>,
    mixes: List<Mix>,
    favoriteArtists: List<Artist>,
    recentlyPlayed: List<Song>,
    recentlyAdded: List<Song>,
    scanProgress: ScanProgress,
    listState: LazyListState,
    onPlaySong: (Song, List<Song>) -> Unit,
    onSongMore: ((Song) -> Unit)? = null,
    onTogglePin: (Long) -> Unit,
    onDiceClick: () -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenMix: (Mix) -> Unit,
    onOpenSettings: () -> Unit,
    onRescan: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = NivakThemeTokens.colors
    val context = LocalContext.current
    val hasAudioPerm = PermissionUtils.hasAudioPermission(context)
    val haptics = rememberNivakHaptics()

    var selectedFilter by remember { mutableStateOf(HomeFilter.ALL) }
    var diceRotationTarget by remember { mutableFloatStateOf(0f) }
    val diceRotation by animateFloatAsState(
        targetValue = diceRotationTarget,
        animationSpec = spring(dampingRatio = 0.58f, stiffness = Spring.StiffnessMediumLow),
        label = "dice_spin"
    )

    val filteredQuickPicks = remember(selectedFilter, topPicks, speedDial, recentlyPlayed, allSongs) {
        when (selectedFilter) {
            HomeFilter.ALL -> (topPicks.ifEmpty { allSongs }).take(5)
            HomeFilter.PINNED -> allSongs.filter { it.isPinned }.ifEmpty { speedDial.filter { it.isPinned } }.take(12)
            HomeFilter.RECENT -> recentlyPlayed.ifEmpty { recentlyAdded }.take(12)
            HomeFilter.LOSSLESS -> allSongs.filter { it.isLossless }.take(12)
        }
    }

    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxSize()
            .background(tokens.background),
        contentPadding = PaddingValues(top = 8.dp, bottom = 156.dp)
    ) {
        // Minimal Header
        item(key = "header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = FormatUtils.formatGreeting(userName),
                        style = MaterialTheme.typography.headlineMedium,
                        color = tokens.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = when {
                            scanProgress.isScanning -> "Scanning… ${scanProgress.scanned}/${scanProgress.total}"
                            allSongs.isNotEmpty() -> "${allSongs.size} tracks in library"
                            else -> "Your offline library"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textMuted
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (scanProgress.isScanning) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(tokens.iconCircleBg),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = tokens.accent
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(tokens.iconCircleBg)
                                .pressableScale(pressedScale = 0.88f)
                                .clickable(onClick = onRescan),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Rescan library",
                                tint = tokens.textPrimary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(tokens.iconCircleBg)
                            .pressableScale(pressedScale = 0.88f)
                            .clickable(onClick = onOpenSettings),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Settings",
                            tint = tokens.textPrimary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }
        }

        // Empty / permission state
        if (allSongs.isEmpty()) {
            item(key = "empty") {
                EmptyLibraryCard(
                    hasPermission = hasAudioPerm,
                    isScanning = scanProgress.isScanning,
                    onAction = {
                        if (hasAudioPerm) onRescan() else PermissionUtils.openAppSettings(context)
                    }
                )
            }
            return@LazyColumn
        }

        // Obsidian-style minimal filter pills
        item(key = "filter_pills") {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(HomeFilter.entries) { filter ->
                    val isSelected = selectedFilter == filter
                    val bg by animateColorAsState(
                        targetValue = if (isSelected) tokens.chipActiveBg else tokens.chipInactiveBg,
                        animationSpec = tween(200),
                        label = "home_chip_bg"
                    )
                    val fg by animateColorAsState(
                        targetValue = if (isSelected) tokens.chipActiveFg else tokens.chipInactiveFg,
                        animationSpec = tween(200),
                        label = "home_chip_fg"
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(bg)
                            .border(
                                width = 0.75.dp,
                                color = if (isSelected) Color.Transparent else tokens.divider,
                                shape = RoundedCornerShape(999.dp)
                            )
                            .pressableScale(pressedScale = 0.92f)
                            .clickable { selectedFilter = filter }
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = filter.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = fg,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        // 3-row Speed Dial with a prominent, easily reachable Random Song dial in the exact center
        if (selectedFilter == HomeFilter.ALL && speedDial.isNotEmpty()) {
            item(key = "speed_dial_section") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 18.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Speed Dial",
                            style = MaterialTheme.typography.titleLarge,
                            color = tokens.textPrimary
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    val dialSongs = speedDial.take(8)
                    val row0 = dialSongs.take(3)
                    val row1Left = dialSongs.getOrNull(3)
                    val row1Right = dialSongs.getOrNull(4)
                    val row2 = dialSongs.drop(5).take(3)

                    Column(
                        modifier = Modifier.padding(horizontal = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Row 1
                        if (row0.isNotEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                row0.forEach { song ->
                                    MinimalSpeedDialTile(
                                        song = song,
                                        modifier = Modifier.weight(1f),
                                        onClick = { onPlaySong(song, speedDial) },
                                        onLongClick = {
                                            haptics.longPress()
                                            onTogglePin(song.id)
                                        }
                                    )
                                }
                                repeat(3 - row0.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }

                        // Row 2 — Random Song Dial right in the center!
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (row1Left != null) {
                                MinimalSpeedDialTile(
                                    song = row1Left,
                                    modifier = Modifier.weight(1f),
                                    onClick = { onPlaySong(row1Left, speedDial) },
                                    onLongClick = {
                                        haptics.longPress()
                                        onTogglePin(row1Left.id)
                                    }
                                )
                            } else {
                                Spacer(modifier = Modifier.weight(1f))
                            }

                            RandomSpeedDialTile(
                                rotation = diceRotation,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    haptics.tick()
                                    diceRotationTarget += 360f
                                    onDiceClick()
                                }
                            )

                            if (row1Right != null) {
                                MinimalSpeedDialTile(
                                    song = row1Right,
                                    modifier = Modifier.weight(1f),
                                    onClick = { onPlaySong(row1Right, speedDial) },
                                    onLongClick = {
                                        haptics.longPress()
                                        onTogglePin(row1Right.id)
                                    }
                                )
                            } else {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }

                        // Row 3
                        if (row2.isNotEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                row2.forEach { song ->
                                    MinimalSpeedDialTile(
                                        song = song,
                                        modifier = Modifier.weight(1f),
                                        onClick = { onPlaySong(song, speedDial) },
                                        onLongClick = {
                                            haptics.longPress()
                                            onTogglePin(song.id)
                                        }
                                    )
                                }
                                repeat(3 - row2.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }

        // Quick Picks editorial list (inspired directly by Obsidian Music reference video!)
        item(key = "quick_picks_header") {
            val sectionTitle = when (selectedFilter) {
                HomeFilter.ALL -> "Quick Picks"
                HomeFilter.PINNED -> "Pinned Tracks"
                HomeFilter.RECENT -> "Recently Played"
                HomeFilter.LOSSLESS -> "Lossless Library"
            }
            val sectionSub = when (selectedFilter) {
                HomeFilter.ALL -> "Curated from your collection"
                HomeFilter.PINNED -> "Long-press Speed Dial items to pin"
                HomeFilter.RECENT -> "Jump back into your rotation"
                HomeFilter.LOSSLESS -> "Bit-perfect audio files"
            }
            SectionHeader(
                title = sectionTitle,
                subtitle = sectionSub,
                modifier = Modifier.padding(top = 24.dp)
            )
        }

        if (filteredQuickPicks.isEmpty()) {
            item(key = "quick_picks_empty") {
                Text(
                    text = when (selectedFilter) {
                        HomeFilter.PINNED -> "No pinned tracks yet. Long-press any Speed Dial tile to pin it."
                        HomeFilter.LOSSLESS -> "No FLAC, ALAC, or WAV files found in your library."
                        else -> "Play a few tracks to see personalized picks here."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.textMuted,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp)
                )
            }
        } else {
            items(filteredQuickPicks, key = { "qp_${selectedFilter.name}_${it.id}" }) { song ->
                QuickPickRow(
                    song = song,
                    onClick = { onPlaySong(song, filteredQuickPicks) },
                    onLongClick = onSongMore?.let { handler -> { haptics.tick(); handler(song) } }
                )
            }
        }

        if (selectedFilter == HomeFilter.ALL) {
            // Listen Again (Recently Played)
            if (recentlyPlayed.isNotEmpty()) {
                item(key = "recent_played_title") {
                    SectionHeader(
                        title = "Listen Again",
                        subtitle = "Rediscover your favorites",
                        modifier = Modifier.padding(top = 24.dp)
                    )
                }
                item(key = "recent_played_row") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        items(recentlyPlayed, key = { "rp_${it.id}" }) { song ->
                            EditorialSongCard(
                                song = song,
                                onClick = { onPlaySong(song, recentlyPlayed) },
                                onLongClick = onSongMore?.let { handler -> { haptics.tick(); handler(song) } }
                            )
                        }
                    }
                }
            }

            // Mixes for You
            if (mixes.isNotEmpty()) {
                item(key = "mixes_title") {
                    SectionHeader(
                        title = "Your Mixes",
                        modifier = Modifier.padding(top = 24.dp)
                    )
                }
                item(key = "mixes_row") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        items(mixes, key = { it.id }) { mix ->
                            MinimalMixCard(mix = mix, onClick = { onOpenMix(mix) })
                        }
                    }
                }
            }

            // Favorite Artists
            if (favoriteArtists.isNotEmpty()) {
                item(key = "artists_title") {
                    SectionHeader(
                        title = "Artists",
                        modifier = Modifier.padding(top = 24.dp)
                    )
                }
                item(key = "artists_row") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        items(favoriteArtists, key = { "fav_artist_${it.name.lowercase()}" }) { artist ->
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .width(82.dp)
                                    .pressableScale(pressedScale = 0.93f)
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null
                                    ) { onOpenArtist(artist.name) }
                            ) {
                                AlbumArt(
                                    artworkUri = artist.artworkUri,
                                    seed = artist.name,
                                    shape = CircleShape,
                                    iconSize = 28.dp,
                                    modifier = Modifier.size(76.dp)
                                )
                                Spacer(modifier = Modifier.height(7.dp))
                                Text(
                                    text = artist.name,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = tokens.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }

            // Recently Added
            if (recentlyAdded.isNotEmpty()) {
                item(key = "recent_added_title") {
                    SectionHeader(
                        title = "Recently Added",
                        modifier = Modifier.padding(top = 24.dp)
                    )
                }
                item(key = "recent_added_row") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        items(recentlyAdded, key = { "ra_${it.id}" }) { song ->
                            EditorialSongCard(
                                song = song,
                                onClick = { onPlaySong(song, recentlyAdded) },
                                onLongClick = onSongMore?.let { handler -> { haptics.tick(); handler(song) } }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null
) {
    val tokens = NivakThemeTokens.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            color = tokens.textPrimary
        )
        if (!subtitle.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = tokens.textMuted
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MinimalSpeedDialTile(
    song: Song,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = NivakThemeTokens.colors
    Column(
        modifier = modifier
            .pressableScale(pressedScale = 0.93f)
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(14.dp))
        ) {
            AlbumArt(
                artworkUri = song.artworkUri,
                seed = "${song.title}-${song.artist}",
                shape = RoundedCornerShape(14.dp),
                iconSize = 26.dp,
                modifier = Modifier.fillMaxSize()
            )
            if (song.isPinned) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PushPin,
                        contentDescription = "Pinned",
                        tint = Color.White,
                        modifier = Modifier.size(11.dp)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(5.dp))
        Text(
            text = song.title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = tokens.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun RandomSpeedDialTile(
    rotation: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = NivakThemeTokens.colors
    Column(
        modifier = modifier
            .pressableScale(pressedScale = 0.92f)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            ),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(16.dp))
                .background(
                    Brush.linearGradient(
                        listOf(
                            tokens.accent,
                            tokens.accent.copy(alpha = if (tokens.isDark) 0.62f else 0.78f)
                        )
                    )
                )
                .border(
                    width = 1.dp,
                    color = Color.White.copy(alpha = if (tokens.isDark) 0.24f else 0.36f),
                    shape = RoundedCornerShape(16.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Casino,
                contentDescription = "Play random song",
                tint = tokens.onAccent,
                modifier = Modifier
                    .size(36.dp)
                    .rotate(rotation)
            )
        }
        Spacer(modifier = Modifier.height(5.dp))
        Text(
            text = "Random",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = tokens.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun QuickPickRow(
    song: Song,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null
) {
    val tokens = NivakThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pressableScale(pressedScale = 0.97f)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(horizontal = 20.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AlbumArt(
            artworkUri = song.artworkUri,
            seed = "${song.title}-${song.artist}",
            shape = RoundedCornerShape(10.dp),
            iconSize = 20.dp,
            modifier = Modifier.size(50.dp)
        )
        Spacer(modifier = Modifier.width(13.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = song.title,
                style = MaterialTheme.typography.titleSmall,
                color = tokens.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = song.artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (song.isLossless) {
                    AudioQualityBadge(
                        quality = song.qualityInfo,
                        compact = true,
                        contentColorOverride = tokens.textMuted
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EditorialSongCard(
    song: Song,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null
) {
    val tokens = NivakThemeTokens.colors
    Column(
        modifier = Modifier
            .width(132.dp)
            .pressableScale(pressedScale = 0.94f)
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        AlbumArt(
            artworkUri = song.artworkUri,
            seed = "${song.title}-${song.artist}",
            shape = RoundedCornerShape(14.dp),
            iconSize = 34.dp,
            modifier = Modifier.size(132.dp)
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = song.title,
            style = MaterialTheme.typography.titleSmall,
            color = tokens.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = song.artist,
            style = MaterialTheme.typography.bodySmall,
            color = tokens.textMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun MinimalMixCard(
    mix: Mix,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .width(156.dp)
            .height(164.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(
                Brush.linearGradient(
                    listOf(Color(mix.accentHex).copy(alpha = 0.92f), Color(0xFF0E0E13))
                )
            )
            .pressableScale(pressedScale = 0.94f)
            .clickable(onClick = onClick)
    ) {
        AlbumArt(
            artworkUri = mix.artworkUri,
            seed = mix.title,
            shape = RoundedCornerShape(10.dp),
            iconSize = 22.dp,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(12.dp)
                .size(60.dp)
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(14.dp)
        ) {
            Text(
                text = mix.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = mix.subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.72f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun EmptyLibraryCard(
    hasPermission: Boolean,
    isScanning: Boolean,
    onAction: () -> Unit
) {
    val tokens = NivakThemeTokens.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 28.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(tokens.surfaceElevated)
            .border(0.75.dp, tokens.divider, RoundedCornerShape(24.dp))
            .padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = Icons.Rounded.LibraryMusic,
            contentDescription = null,
            tint = tokens.accent,
            modifier = Modifier.size(44.dp)
        )
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = if (hasPermission) "No music found yet" else "Audio permission needed",
            style = MaterialTheme.typography.titleLarge,
            color = tokens.textPrimary,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = if (hasPermission) {
                "Add FLAC, ALAC, WAV, Opus, MP3, M4A, or OGG files to your device and tap Scan."
            } else {
                "Grant audio access in app settings so Nivak can discover your local music."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = tokens.textSecondary,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(18.dp))
        Button(
            onClick = onAction,
            enabled = !isScanning,
            shape = RoundedCornerShape(999.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = tokens.primaryButtonBg,
                contentColor = tokens.primaryButtonFg
            )
        ) {
            Text(if (isScanning) "Scanning…" else if (hasPermission) "Scan Library" else "Open Settings")
        }
    }
}
