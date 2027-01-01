package com.nivak.player.ui.stats

import android.content.Intent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.nivak.player.data.stats.ListeningStatsAggregator
import com.nivak.player.data.stats.ListeningStatsSummary
import com.nivak.player.data.stats.StatsTimeRange
import com.nivak.player.data.stats.TopStatAlbum
import com.nivak.player.data.stats.TopStatArtist
import com.nivak.player.data.stats.TopStatSong
import com.nivak.player.ui.components.AlbumArt
import com.nivak.player.ui.theme.NivakThemeTokens
import com.nivak.player.ui.theme.pressableScale
import com.nivak.player.ui.ytmusic.rememberExtractedPageColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

enum class StatsJumpSection {
    TOP,
    SONGS,
    ARTISTS,
    ALBUMS
}

private val CHERRY_RED = Color(0xFFFF2D55)
private val RANK_GREY = Color(0xFF8E929B)

private val GENRE_BADGE_COLORS = listOf(
    Color(0xFF7C3AED),
    Color(0xFF2563EB),
    Color(0xFFDB2777),
    Color(0xFF059669),
    Color(0xFFD97706),
    Color(0xFF0891B2)
)

// 4 distinct segmented square-block equalizer waveform patterns
private val WAVEFORM_PATTERNS = listOf(
    listOf(6, 4, 7, 5, 8, 6, 4, 9, 5, 7, 4, 8, 6, 5, 7, 4, 6, 8, 5, 6),
    listOf(5, 8, 4, 6, 8, 5, 9, 6, 3, 7, 8, 5, 6, 9, 4, 7, 5, 8, 6, 4),
    listOf(8, 5, 9, 4, 6, 9, 7, 5, 8, 4, 6, 9, 5, 7, 4, 8, 5, 6, 7, 4),
    listOf(4, 6, 4, 7, 5, 8, 4, 6, 9, 6, 5, 7, 4, 6, 5, 8, 4, 5, 3, 2)
)

private data class StatsCardTheme(
    val gradientColors: List<Color>,
    val darkWaveColor: Color,
    val badgeBg: Color,
    val waveformPatternIndex: Int
)

private val CARD_THEMES = listOf(
    StatsCardTheme(
        gradientColors = listOf(Color(0xFF4C1D95), Color(0xFF7C3AED), Color(0xFF9333EA)),
        darkWaveColor = Color(0xFF2E1065),
        badgeBg = Color(0x40FFFFFF),
        waveformPatternIndex = 0
    ),
    StatsCardTheme(
        gradientColors = listOf(Color(0xFF1E3A8A), Color(0xFF0284C7), Color(0xFF06B6D4)),
        darkWaveColor = Color(0xFF082F49),
        badgeBg = Color(0x40FFFFFF),
        waveformPatternIndex = 1
    ),
    StatsCardTheme(
        gradientColors = listOf(Color(0xFF881337), Color(0xFFE11D48), Color(0xFFFB7185)),
        darkWaveColor = Color(0xFF4C0519),
        badgeBg = Color(0x40FFFFFF),
        waveformPatternIndex = 2
    ),
    StatsCardTheme(
        gradientColors = listOf(Color(0xFF064E3B), Color(0xFF059669), Color(0xFF14B8A6)),
        darkWaveColor = Color(0xFF022C22),
        badgeBg = Color(0x40FFFFFF),
        waveformPatternIndex = 3
    )
)

private fun gradientForRange(range: StatsTimeRange): Triple<Color, Color, Color> = when (range) {
    StatsTimeRange.WEEKLY -> Triple(Color(0xFF46260B), Color(0xFF231308), Color(0xFF08080B))
    StatsTimeRange.MONTHLY -> Triple(Color(0xFF46112C), Color(0xFF210B18), Color(0xFF08080B))
    StatsTimeRange.YEARLY -> Triple(Color(0xFF0D284D), Color(0xFF0B1629), Color(0xFF08080B))
    StatsTimeRange.LIFETIME -> Triple(Color(0xFF102F2B), Color(0xFF181427), Color(0xFF08080B))
}

/**
 * Gradient-rich Nivak listening stats cards with darker square-block equalizer waveforms.
 * Used both at the top of Library and inside the Replay details screen.
 */
@Composable
fun LibraryListeningStatsCarousel(
    summary: ListeningStatsSummary,
    onOpenDetails: (StatsJumpSection) -> Unit,
    modifier: Modifier = Modifier,
    showHeader: Boolean = true
) {
    val tokens = NivakThemeTokens.colors
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (showHeader) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.BarChart,
                        contentDescription = null,
                        tint = tokens.accent,
                        modifier = Modifier.size(21.dp)
                    )
                    Text(
                        text = "Listening recap",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = tokens.textPrimary
                    )
                }
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(tokens.surfaceElevated)
                        .border(0.75.dp, tokens.divider, RoundedCornerShape(999.dp))
                        .pressableScale(0.94f)
                        .clickable { onOpenDetails(StatsJumpSection.TOP) }
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Details",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = tokens.accent
                    )
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = tokens.accent,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Card 1: Total playtime
            item(key = "stat_total") {
                NivakGradientStatCardShell(
                    badgeLabel = "MINUTES LISTENED",
                    theme = CARD_THEMES[0],
                    onClick = { onOpenDetails(StatsJumpSection.TOP) }
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = String.format(Locale.US, "%,d", summary.totalMinutes),
                                style = MaterialTheme.typography.displayMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White
                            )
                            Text(
                                text = "${summary.totalPlays} plays • ${summary.periodSubtitle.ifBlank { summary.range.label }}",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Bottom
                        ) {
                            Text(
                                text = summary.displayName,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White.copy(alpha = 0.92f)
                            )
                            if (summary.memberSinceLabel.isNotBlank()) {
                                Text(
                                    text = "Member since ${summary.memberSinceLabel}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.78f)
                                )
                            }
                        }
                    }
                }
            }

            // Card 2: Top Song -> jumps directly to Top Songs section
            summary.topSongs.firstOrNull()?.let { topSong ->
                item(key = "stat_song") {
                    NivakGradientStatCardShell(
                        badgeLabel = "TOP SONG",
                        theme = CARD_THEMES[1],
                        onClick = { onOpenDetails(StatsJumpSection.SONGS) }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column(
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(
                                        text = topSong.title,
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color.White,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(
                                        text = topSong.artist,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White.copy(alpha = 0.84f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = "${topSong.plays} plays • ${ListeningStatsAggregator.formatDurationReadable(topSong.durationListenedMs)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                            AlbumArt(
                                artworkUri = topSong.artworkUrl,
                                seed = topSong.title,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .size(72.dp)
                                    .border(1.dp, Color.White.copy(alpha = 0.3f), RoundedCornerShape(16.dp))
                            )
                        }
                    }
                }
            }

            // Card 3: Top Artist -> jumps directly to Top Artists section
            summary.topArtists.firstOrNull()?.let { topArtist ->
                item(key = "stat_artist") {
                    NivakGradientStatCardShell(
                        badgeLabel = "TOP ARTIST",
                        theme = CARD_THEMES[2],
                        onClick = { onOpenDetails(StatsJumpSection.ARTISTS) }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column(
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = topArtist.name,
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${ListeningStatsAggregator.formatDurationReadable(topArtist.durationListenedMs)} • ${topArtist.plays} plays",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                            AlbumArt(
                                artworkUri = topArtist.artworkUrl,
                                seed = topArtist.name,
                                shape = CircleShape,
                                modifier = Modifier
                                    .size(72.dp)
                                    .border(1.2.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                            )
                        }
                    }
                }
            }

            // Card 4: Top Album -> jumps directly to Top Albums section
            summary.topAlbums.firstOrNull()?.let { topAlbum ->
                item(key = "stat_album") {
                    NivakGradientStatCardShell(
                        badgeLabel = "TOP ALBUM",
                        theme = CARD_THEMES[3],
                        onClick = { onOpenDetails(StatsJumpSection.ALBUMS) }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column(
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(
                                        text = topAlbum.album,
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color.White,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(
                                        text = topAlbum.artist,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White.copy(alpha = 0.84f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = "${ListeningStatsAggregator.formatDurationReadable(topAlbum.durationListenedMs)} • ${topAlbum.plays} plays",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                            AlbumArt(
                                artworkUri = topAlbum.artworkUrl,
                                seed = topAlbum.album,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .size(72.dp)
                                    .border(1.dp, Color.White.copy(alpha = 0.3f), RoundedCornerShape(16.dp))
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NivakGradientStatCardShell(
    badgeLabel: String,
    theme: StatsCardTheme,
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .width(304.dp)
            .height(186.dp)
            .clip(RoundedCornerShape(26.dp))
            .background(Brush.linearGradient(theme.gradientColors))
            .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(26.dp))
            .pressableScale(0.97f)
            .clickable(onClick = onClick)
    ) {
        EqualizerBlocksWaveform(
            heights = WAVEFORM_PATTERNS[theme.waveformPatternIndex % WAVEFORM_PATTERNS.size],
            blockColor = theme.darkWaveColor.copy(alpha = 0.72f),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(62.dp)
                .padding(horizontal = 12.dp, vertical = 6.dp)
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(theme.badgeBg)
                        .padding(horizontal = 10.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = badgeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.sp,
                        color = Color.White
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.GraphicEq,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(18.dp)
                )
            }
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                content()
            }
        }
    }
}

@Composable
private fun EqualizerBlocksWaveform(
    heights: List<Int>,
    blockColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val cols = heights.size.coerceAtLeast(1)
        val maxRows = 9
        val colGapPx = 3.5.dp.toPx()
        val rowGapPx = 2.5.dp.toPx()
        val colW = ((size.width - colGapPx * (cols - 1)) / cols).coerceAtLeast(2f)
        val rowH = ((size.height - rowGapPx * (maxRows - 1)) / maxRows).coerceAtLeast(2f)
        val radius = CornerRadius(2.dp.toPx(), 2.dp.toPx())

        heights.forEachIndexed { cIdx, level ->
            val count = level.coerceIn(1, maxRows)
            val x = cIdx * (colW + colGapPx)
            for (r in 0 until count) {
                val y = size.height - (r + 1) * rowH - r * rowGapPx
                drawRoundRect(
                    color = blockColor,
                    topLeft = Offset(x, y),
                    size = Size(colW, rowH),
                    cornerRadius = radius
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ListeningStatsScreen(
    summary: ListeningStatsSummary,
    selectedRange: StatsTimeRange,
    initialSection: StatsJumpSection = StatsJumpSection.TOP,
    onSelectRange: (StatsTimeRange) -> Unit,
    onReplayStoryOpened: () -> Unit = {},
    onPlayStorySlideTrack: (TopStatSong?, TopStatSong?) -> Unit = { _, _ -> },
    onSetStoryPaused: (Boolean) -> Unit = {},
    onSetStoryMuted: (Boolean) -> Unit = {},
    onReplayStoryClosed: () -> Unit = {},
    onSaveReplayImage: suspend (ListeningStatsSummary, Int) -> Result<android.net.Uri>,
    onShareReplayImage: suspend (ListeningStatsSummary, Int) -> Result<android.net.Uri>,
    onSongClick: (TopStatSong) -> Unit = {},
    onSongLongClick: (TopStatSong) -> Unit = {},
    onArtistClick: (TopStatArtist) -> Unit = {},
    onAlbumClick: (TopStatAlbum) -> Unit = {},
    onShowMessage: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = NivakThemeTokens.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    var showShareSheet by remember { mutableStateOf(false) }
    var showStoryOverlay by remember { mutableStateOf(false) }
    var savedReplaySheet by remember { mutableStateOf(false) }
    var didApplyInitialJump by remember { mutableStateOf(false) }

    // Distinct animated background gradient per Weekly / Monthly / Yearly / Lifetime range
    val targetTriple = gradientForRange(selectedRange)
    val bgTop by animateColorAsState(targetTriple.first, tween(520), label = "replay_bg_top")
    val bgMid by animateColorAsState(targetTriple.second, tween(520), label = "replay_bg_mid")
    val bgBot by animateColorAsState(targetTriple.third, tween(520), label = "replay_bg_bot")

    fun computeTargetIndex(data: ListeningStatsSummary, sec: StatsJumpSection): Int {
        var idx = 1 // 0 = cards carousel, 1 = play button (or empty card)
        if (data.totalListenedMs == 0L && data.totalPlays == 0) {
            idx++ // empty card
        }
        val songHdrIdx = idx + 1
        val shownSongs = data.topSongs.take(10)
        if (shownSongs.isNotEmpty()) {
            idx += 1 + shownSongs.size
        }
        val artistHdrIdx = idx + 1
        val shownArtists = data.topArtists.take(10)
        if (shownArtists.isNotEmpty()) {
            idx += 1 + shownArtists.size
        }
        val albumHdrIdx = idx + 1
        return when (sec) {
            StatsJumpSection.TOP -> 0
            StatsJumpSection.SONGS -> if (shownSongs.isNotEmpty()) songHdrIdx else 0
            StatsJumpSection.ARTISTS -> if (shownArtists.isNotEmpty()) artistHdrIdx else 0
            StatsJumpSection.ALBUMS -> if (data.topAlbums.isNotEmpty()) albumHdrIdx else 0
        }
    }

    LaunchedEffect(initialSection, summary.topSongs.isNotEmpty(), summary.topArtists.isNotEmpty(), summary.topAlbums.isNotEmpty()) {
        if (!didApplyInitialJump && initialSection != StatsJumpSection.TOP) {
            val targetIdx = computeTargetIndex(summary, initialSection)
            if (targetIdx > 0) {
                didApplyInitialJump = true
                delay(60L)
                listState.animateScrollToItem(targetIdx)
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(listOf(bgTop, bgMid, bgBot))
            )
    ) {
        // Top bar (< Back and Share)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.14f))
                    .pressableScale(0.88f)
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = Color.White, modifier = Modifier.size(19.dp))
            }
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.14f))
                    .pressableScale(0.88f)
                    .clickable {
                        savedReplaySheet = false
                        showShareSheet = true
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.IosShare, "Share my Replay", tint = Color.White, modifier = Modifier.size(19.dp))
            }
        }

        // Large bold "Replay" heading + period subtitle
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = "Replay",
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White
            )
            Text(
                text = summary.periodSubtitle.ifBlank { selectedRange.label },
                style = MaterialTheme.typography.titleMedium,
                color = Color.White.copy(alpha = 0.65f),
                fontWeight = FontWeight.Medium
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Range selector: Weekly | Monthly | Yearly | Lifetime
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(Color.White.copy(alpha = 0.08f))
                .border(0.75.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(999.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            StatsTimeRange.entries.forEach { range ->
                val active = selectedRange == range
                val bg by animateColorAsState(
                    targetValue = if (active) Color.White.copy(alpha = 0.22f) else Color.Transparent,
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    label = "stats_range_bg"
                )
                val fg by animateColorAsState(
                    targetValue = if (active) Color.White else Color.White.copy(alpha = 0.72f),
                    animationSpec = tween(180),
                    label = "stats_range_fg"
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(999.dp))
                        .background(bg)
                        .pressableScale(0.96f)
                        .clickable { onSelectRange(range) }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = range.label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        color = fg,
                        maxLines = 1
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        ScrollableStatsContent(
            data = summary,
            listState = listState,
            onJumpToSection = { sec ->
                val target = computeTargetIndex(summary, sec)
                scope.launch { listState.animateScrollToItem(target) }
            },
            onPlayReplay = {
                if (summary.topSongs.isEmpty() && summary.totalPlays == 0) {
                    onShowMessage("Listen to a few tracks first to unlock your Replay story.")
                } else {
                    showStoryOverlay = true
                }
            },
            onOpenShareSheet = {
                savedReplaySheet = false
                showShareSheet = true
            },
            onSongClick = onSongClick,
            onSongLongClick = onSongLongClick,
            onArtistClick = onArtistClick,
            onAlbumClick = onAlbumClick,
            modifier = Modifier.weight(1f)
        )
    }

    if (showStoryOverlay) {
        ReplayStoryOverlay(
            summary = summary,
            pausedBySheet = showShareSheet,
            onStoryOpened = onReplayStoryOpened,
            onPlaySlideTrack = onPlayStorySlideTrack,
            onSetPaused = onSetStoryPaused,
            onSetMuted = onSetStoryMuted,
            onOpenShare = {
                savedReplaySheet = false
                showShareSheet = true
            },
            onStoryClosed = onReplayStoryClosed,
            onClose = {
                showStoryOverlay = false
            }
        )
    }

    if (showShareSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val accentInt = tokens.accent.toArgb()
        ModalBottomSheet(
            onDismissRequest = { showShareSheet = false },
            sheetState = sheetState,
            containerColor = Color(0xFF141417),
            contentColor = Color.White
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = "Share my Replay",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White
                    )
                    Text(
                        text = "A full picture with songs, artists, albums, genres, and habits.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.65f)
                    )
                }

                // Visual Poster Preview matching the exact shared card layout
                ReplaySharePosterPreview(
                    summary = summary,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color(0xFF222227))
                            .border(0.75.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(999.dp))
                            .pressableScale(0.96f)
                            .clickable {
                                scope.launch {
                                    onSaveReplayImage(summary, accentInt).fold(
                                        onSuccess = {
                                            savedReplaySheet = true
                                            onShowMessage("Saved Replay card to Pictures/Nivak Replay")
                                        },
                                        onFailure = { onShowMessage(it.message ?: "Failed to save image") }
                                    )
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (savedReplaySheet) Icons.Rounded.Check else Icons.Rounded.Download,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (savedReplaySheet) "Saved" else "Save",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color.White)
                            .pressableScale(0.96f)
                            .clickable {
                                scope.launch {
                                    onShareReplayImage(summary, accentInt).fold(
                                        onSuccess = { uri ->
                                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                                type = "image/png"
                                                putExtra(Intent.EXTRA_STREAM, uri)
                                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                            }
                                            context.startActivity(Intent.createChooser(shareIntent, "Share my Nivak Replay"))
                                            showShareSheet = false
                                        },
                                        onFailure = { onShowMessage(it.message ?: "Failed to share image") }
                                    )
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.IosShare, null, tint = Color.Black, modifier = Modifier.size(18.dp))
                            Text(
                                text = "Share",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.Black
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScrollableStatsContent(
    data: ListeningStatsSummary,
    listState: LazyListState,
    onJumpToSection: (StatsJumpSection) -> Unit,
    onPlayReplay: () -> Unit,
    onOpenShareSheet: () -> Unit,
    onSongClick: (TopStatSong) -> Unit,
    onSongLongClick: (TopStatSong) -> Unit,
    onArtistClick: (TopStatArtist) -> Unit,
    onAlbumClick: (TopStatAlbum) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 6.dp, bottom = 156.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 1. Continue showing the gradient cards right below the Weekly / Monthly / Yearly / Lifetime tabs
        item(key = "cards_carousel") {
            LibraryListeningStatsCarousel(
                summary = data,
                onOpenDetails = onJumpToSection,
                showHeader = false
            )
        }

        // 2. Play your Replay button
        item(key = "play_replay_btn") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp)
                    .height(54.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.White.copy(alpha = 0.09f))
                    .border(0.75.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(16.dp))
                    .pressableScale(0.97f)
                    .clickable(onClick = onPlayReplay)
                    .padding(horizontal = 18.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = "Play your Replay",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }
        }

        if (data.totalListenedMs == 0L && data.totalPlays == 0) {
            item(key = "empty_stats") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Rounded.MusicNote, null, tint = CHERRY_RED, modifier = Modifier.size(30.dp))
                    Text(
                        text = "Start listening to build your Replay",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                    Text(
                        text = "Tracks played for 20+ seconds count towards minutes, top songs, artists, albums & genres.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.65f)
                    )
                }
            }
        }

        // 3. Top songs (borderless rows, #1 cherry red, #2+ muted grey)
        if (data.topSongs.isNotEmpty()) {
            item(key = "hdr_songs") {
                Text(
                    text = "Top songs",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 2.dp)
                )
            }
            itemsIndexed(data.topSongs.take(10), key = { idx, s -> "song_${idx}_${s.trackKey}" }) { index, song ->
                CleanRankedRow(
                    rank = index + 1,
                    title = song.title,
                    subtitle = "${song.artist} · ${ListeningStatsAggregator.formatDurationReadable(song.durationListenedMs)}",
                    trailingCount = song.plays,
                    artworkUrl = song.artworkUrl,
                    circularArt = false,
                    showDivider = index < data.topSongs.take(10).lastIndex,
                    onClick = { onSongClick(song) },
                    onLongClick = { onSongLongClick(song) },
                )
            }
        }

        // 4. Top artists
        if (data.topArtists.isNotEmpty()) {
            item(key = "hdr_artists") {
                Text(
                    text = "Top artists",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 2.dp)
                )
            }
            itemsIndexed(data.topArtists.take(10), key = { idx, a -> "art_${idx}_${a.name}" }) { index, artist ->
                CleanRankedRow(
                    rank = index + 1,
                    title = artist.name,
                    subtitle = ListeningStatsAggregator.formatDurationReadable(artist.durationListenedMs),
                    trailingCount = artist.plays,
                    artworkUrl = artist.artworkUrl,
                    circularArt = true,
                    showDivider = index < data.topArtists.take(10).lastIndex,
                    onClick = { onArtistClick(artist) },
                )
            }
        }

        // 5. Top albums
        if (data.topAlbums.isNotEmpty()) {
            item(key = "hdr_albums") {
                Text(
                    text = "Top albums",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 2.dp)
                )
            }
            itemsIndexed(data.topAlbums.take(10), key = { idx, al -> "alb_${idx}_${al.album}" }) { index, alb ->
                CleanRankedRow(
                    rank = index + 1,
                    title = alb.album,
                    subtitle = "${alb.artist} · ${ListeningStatsAggregator.formatDurationReadable(alb.durationListenedMs)}",
                    trailingCount = alb.plays,
                    artworkUrl = alb.artworkUrl,
                    circularArt = false,
                    showDivider = index < data.topAlbums.take(10).lastIndex,
                    onClick = { onAlbumClick(alb) },
                )
            }
        }

        // 6. Top genres
        if (data.topGenres.isNotEmpty()) {
            item(key = "hdr_genres") {
                Text(
                    text = "Top genres",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 2.dp)
                )
            }
            itemsIndexed(data.topGenres.take(8), key = { idx, g -> "gen_${idx}_${g.genre}" }) { index, g ->
                val badgeColor = GENRE_BADGE_COLORS[index % GENRE_BADGE_COLORS.size]
                val rankColor = if (index == 0) CHERRY_RED else RANK_GREY
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${index + 1}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = rankColor,
                            modifier = Modifier.width(26.dp)
                        )
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(badgeColor),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = g.genre.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "M",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = g.genre,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = ListeningStatsAggregator.formatDurationReadable(g.durationListenedMs),
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.62f)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "${g.plays}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = Color.White.copy(alpha = 0.68f)
                        )
                    }
                    if (index < data.topGenres.take(8).lastIndex) {
                        HorizontalDivider(
                            modifier = Modifier.padding(start = 84.dp),
                            thickness = 0.5.dp,
                            color = Color.White.copy(alpha = 0.08f)
                        )
                    }
                }
            }
        }

        // 7. Your listening pattern (at bottom, borderless)
        item(key = "hdr_pattern") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(top = 18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Your listening pattern",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    PatternStatMetric("${data.uniqueSongs}", "Songs", Modifier.weight(1f))
                    PatternStatMetric("${data.uniqueArtists}", "Artists", Modifier.weight(1f))
                    PatternStatMetric("${data.uniqueAlbums}", "Albums", Modifier.weight(1f))
                }

                if (data.peakHourLabel.isNotBlank()) {
                    Text(
                        text = "You listen most around ${data.peakHourLabel}.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.72f)
                    )
                }
                if (data.biggestDayLabel.isNotBlank() && data.biggestDayDurationMs > 0L) {
                    Text(
                        text = "Your biggest day was ${data.biggestDayLabel} with ${
                            ListeningStatsAggregator.formatDurationReadable(data.biggestDayDurationMs)
                        } of listening.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.72f)
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White.copy(alpha = 0.1f))
                        .pressableScale(0.97f)
                        .clickable(onClick = onOpenShareSheet),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.Share, null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Text(
                            text = "Share my Replay",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CleanRankedRow(
    rank: Int,
    title: String,
    subtitle: String,
    trailingCount: Int,
    artworkUrl: String?,
    circularArt: Boolean,
    showDivider: Boolean,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
) {
    val rankColor = if (rank == 1) CHERRY_RED else RANK_GREY
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (onClick != null || onLongClick != null) {
                    Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .pressableScale(0.98f)
                        .combinedClickable(
                            onClick = { onClick?.invoke() },
                            onLongClick = onLongClick,
                        )
                } else Modifier
            )
            .padding(horizontal = 20.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "$rank",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = rankColor,
                modifier = Modifier.width(26.dp)
            )
            AlbumArt(
                artworkUri = artworkUrl,
                seed = title,
                shape = if (circularArt) CircleShape else RoundedCornerShape(8.dp),
                modifier = Modifier.size(46.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.64f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = "$trailingCount",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = Color.White.copy(alpha = 0.64f)
            )
        }
        if (showDivider) {
            HorizontalDivider(
                modifier = Modifier.padding(start = 84.dp),
                thickness = 0.5.dp,
                color = Color.White.copy(alpha = 0.08f)
            )
        }
    }
}

@Composable
private fun PatternStatMetric(
    value: String,
    label: String,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Text(
            text = value,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.ExtraBold,
            color = Color.White
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = Color.White.copy(alpha = 0.6f)
        )
    }
}

// ── Share Poster Card Preview matching reference poster layout ──────────────────

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReplaySharePosterPreview(
    summary: ListeningStatsSummary,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth(0.76f)
            .clip(RoundedCornerShape(18.dp))
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF281822), Color(0xFF17131B), Color(0xFF121018), Color(0xFF241628))
                )
            )
            .border(0.75.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(18.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Replay · ${summary.periodSubtitle.ifBlank { summary.range.label }}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White
                )
                Text(
                    text = buildString {
                        append(summary.displayName.uppercase(Locale.US))
                        if (summary.memberSinceLabel.isNotBlank()) {
                            append(" · MEMBER SINCE ${summary.memberSinceLabel}")
                        }
                    },
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, letterSpacing = 0.6.sp),
                    fontWeight = FontWeight.Bold,
                    color = Color.White.copy(alpha = 0.68f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(Icons.Rounded.GraphicEq, null, tint = Color.White, modifier = Modifier.size(14.dp))
                Text(
                    text = "Nivak",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = String.format(Locale.US, "%,d", summary.totalMinutes),
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White
            )
            Text(
                text = "MINUTES LISTENED",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, letterSpacing = 1.sp),
                fontWeight = FontWeight.Bold,
                color = Color.White.copy(alpha = 0.8f)
            )
            Text(
                text = "${summary.totalPlays} plays · ${summary.uniqueSongs} songs · ${summary.uniqueArtists} artists",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                color = Color.White.copy(alpha = 0.66f)
            )
        }

        if (summary.topSongs.isNotEmpty() || summary.topArtists.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "TOP SONGS",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 7.5.sp, letterSpacing = 0.8.sp),
                        color = Color.White.copy(alpha = 0.65f),
                        fontWeight = FontWeight.Bold
                    )
                    summary.topSongs.take(5).forEachIndexed { idx, s ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                text = "${idx + 1}",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (idx == 0) CHERRY_RED else RANK_GREY,
                                modifier = Modifier.width(10.dp)
                            )
                            AlbumArt(
                                artworkUri = s.artworkUrl,
                                seed = s.title,
                                shape = RoundedCornerShape(3.dp),
                                modifier = Modifier.size(18.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = s.title,
                                    fontSize = 8.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${s.artist} · ${ListeningStatsAggregator.formatDurationReadable(s.durationListenedMs)}",
                                    fontSize = 7.sp,
                                    color = Color.White.copy(alpha = 0.62f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "TOP ARTISTS",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 7.5.sp, letterSpacing = 0.8.sp),
                        color = Color.White.copy(alpha = 0.65f),
                        fontWeight = FontWeight.Bold
                    )
                    summary.topArtists.take(5).forEachIndexed { idx, a ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                text = "${idx + 1}",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (idx == 0) CHERRY_RED else RANK_GREY,
                                modifier = Modifier.width(10.dp)
                            )
                            AlbumArt(
                                artworkUri = a.artworkUrl,
                                seed = a.name,
                                shape = CircleShape,
                                modifier = Modifier.size(18.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = a.name,
                                    fontSize = 8.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = ListeningStatsAggregator.formatDurationReadable(a.durationListenedMs),
                                    fontSize = 7.sp,
                                    color = Color.White.copy(alpha = 0.62f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        if (summary.topAlbums.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(
                    text = "TOP ALBUMS",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 7.5.sp, letterSpacing = 0.8.sp),
                    color = Color.White.copy(alpha = 0.65f),
                    fontWeight = FontWeight.Bold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    summary.topAlbums.take(3).forEach { alb ->
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            AlbumArt(
                                artworkUri = alb.artworkUrl,
                                seed = alb.album,
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier.fillMaxWidth().aspectRatio(1f)
                            )
                            Text(
                                text = alb.album,
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = alb.artist,
                                fontSize = 7.sp,
                                color = Color.White.copy(alpha = 0.6f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        if (summary.topGenres.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "TOP GENRES",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 7.5.sp, letterSpacing = 0.8.sp),
                    color = Color.White.copy(alpha = 0.65f),
                    fontWeight = FontWeight.Bold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    summary.topGenres.take(4).forEach { g ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(Color.White.copy(alpha = 0.14f))
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = g.genre,
                                fontSize = 8.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White
                            )
                        }
                    }
                }
            }
        }

        Text(
            text = "Counted on this device with Nivak",
            fontSize = 7.5.sp,
            color = Color.White.copy(alpha = 0.56f)
        )
    }
}

// ── Play your Replay Story Overlay ─────────────────────────────────────────────

private enum class ReplaySlideKind {
    INTRO,
    MINUTES,
    TOP_ARTIST,
    TOP_SONG,
    TOP_ALBUM,
    EXPLORED,
    SUMMARY
}

private data class ReplayStorySlide(
    val kind: ReplaySlideKind,
    val songToPlay: TopStatSong?,
    val meshColors: Triple<Color, Color, Color>,
    val footerNote: String
)

private const val STORY_CARD_DURATION_MS = 7500f

@Composable
private fun ReplayStoryOverlay(
    summary: ListeningStatsSummary,
    pausedBySheet: Boolean,
    onStoryOpened: () -> Unit,
    onPlaySlideTrack: (TopStatSong?, TopStatSong?) -> Unit,
    onSetPaused: (Boolean) -> Unit,
    onSetMuted: (Boolean) -> Unit,
    onOpenShare: () -> Unit,
    onStoryClosed: () -> Unit,
    onClose: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var muted by remember { mutableStateOf(false) }
    var isHeld by remember { mutableStateOf(false) }
    val slides = remember(summary) {
        buildList {
            val overallTop = summary.topSongs.firstOrNull()
            val secondSong = summary.topSongs.getOrNull(1) ?: overallTop
            val thirdSong = summary.topSongs.getOrNull(2) ?: overallTop
            add(
                ReplayStorySlide(
                    kind = ReplaySlideKind.INTRO,
                    songToPlay = overallTop,
                    meshColors = Triple(Color(0xFF6B2816), Color(0xFF423110), Color(0xFF151210)),
                    footerNote = "Built privately from your listening history on this device."
                )
            )
            add(
                ReplayStorySlide(
                    kind = ReplaySlideKind.MINUTES,
                    songToPlay = secondSong,
                    meshColors = Triple(Color(0xFF4B2848), Color(0xFF281934), Color(0xFF100E16)),
                    footerNote = "Across ${summary.totalPlays} plays."
                )
            )
            if (summary.topArtists.isNotEmpty()) {
                val topArtist = summary.topArtists.first()
                add(
                    ReplayStorySlide(
                        kind = ReplaySlideKind.TOP_ARTIST,
                        songToPlay = topArtist.topSong ?: overallTop,
                        meshColors = Triple(Color(0xFF242B35), Color(0xFF161A22), Color(0xFF0A0C10)),
                        footerNote = topArtist.topSong?.let { "Playing ${it.title}" } ?: ""
                    )
                )
            }
            if (summary.topSongs.isNotEmpty()) {
                add(
                    ReplayStorySlide(
                        kind = ReplaySlideKind.TOP_SONG,
                        songToPlay = overallTop,
                        meshColors = Triple(Color(0xFF165B26), Color(0xFF0E3F1C), Color(0xFF091E10)),
                        footerNote = overallTop?.let { "Best part · ${it.title}" } ?: ""
                    )
                )
            }
            if (summary.topAlbums.isNotEmpty()) {
                val topAlbum = summary.topAlbums.first()
                add(
                    ReplayStorySlide(
                        kind = ReplaySlideKind.TOP_ALBUM,
                        songToPlay = topAlbum.topSong ?: overallTop,
                        meshColors = Triple(Color(0xFF205440), Color(0xFF133629), Color(0xFF0B1C16)),
                        footerNote = topAlbum.topSong?.let { "Top track on album · ${it.title}" } ?: ""
                    )
                )
            }
            add(
                ReplayStorySlide(
                    kind = ReplaySlideKind.EXPLORED,
                    songToPlay = thirdSong,
                    meshColors = Triple(Color(0xFF1E5242), Color(0xFF12342A), Color(0xFF0A1D17)),
                    footerNote = ""
                )
            )
            add(
                ReplayStorySlide(
                    kind = ReplaySlideKind.SUMMARY,
                    songToPlay = overallTop,
                    meshColors = Triple(Color(0xFF282032), Color(0xFF181421), Color(0xFF0C0A10)),
                    footerNote = "Tap Share to create a picture."
                )
            )
        }
    }

    val pagerState = rememberPagerState(initialPage = 0, pageCount = { slides.size })
    val progress = remember { Animatable(0f) }

    DisposableEffect(Unit) {
        onStoryOpened()
        onDispose { onStoryClosed() }
    }

    LaunchedEffect(pagerState.currentPage, slides) {
        val currentSlide = slides.getOrNull(pagerState.currentPage)
        val nextSlide = slides.getOrNull(pagerState.currentPage + 1)
        onPlaySlideTrack(currentSlide?.songToPlay, nextSlide?.songToPlay)
        progress.snapTo(0f)
    }

    LaunchedEffect(isHeld, pausedBySheet) {
        onSetPaused(isHeld || pausedBySheet)
    }

    LaunchedEffect(pagerState.currentPage, isHeld, pausedBySheet, slides.size) {
        if (isHeld || pausedBySheet) return@LaunchedEffect
        val remainingRatio = (1f - progress.value).coerceIn(0f, 1f)
        val duration = (STORY_CARD_DURATION_MS * remainingRatio).toInt().coerceAtLeast(100)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = duration, easing = LinearEasing)
        )
        if (pagerState.currentPage < slides.lastIndex) {
            pagerState.animateScrollToPage(pagerState.currentPage + 1)
        }
    }

    val curMesh = slides[pagerState.currentPage].meshColors
    val m1 by animateColorAsState(curMesh.first, tween(650), label = "story_m1")
    val m2 by animateColorAsState(curMesh.second, tween(650), label = "story_m2")
    val m3 by animateColorAsState(curMesh.third, tween(650), label = "story_m3")

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(m1, m2, m3)))
                .pointerInput(slides.size) {
                    detectTapGestures(
                        onPress = {
                            isHeld = true
                            tryAwaitRelease()
                            isHeld = false
                        },
                        onTap = { offset ->
                            val isLeftTap = offset.x < size.width * 0.32f
                            scope.launch {
                                if (isLeftTap) {
                                    if (pagerState.currentPage > 0) {
                                        pagerState.animateScrollToPage(pagerState.currentPage - 1)
                                    } else {
                                        progress.snapTo(0f)
                                    }
                                } else {
                                    if (pagerState.currentPage < slides.lastIndex) {
                                        pagerState.animateScrollToPage(pagerState.currentPage + 1)
                                    }
                                }
                            }
                        }
                    )
                }
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
                userScrollEnabled = true
            ) { pageIdx ->
                ReplayStorySlideContent(
                    slide = slides[pageIdx],
                    summary = summary
                )
            }

            // Top Chrome: Segmented story progress bars + branding + mute + close
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    slides.indices.forEach { idx ->
                        val frac = when {
                            idx < pagerState.currentPage -> 1f
                            idx == pagerState.currentPage -> progress.value
                            else -> 0f
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(3.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(Color.White.copy(alpha = 0.28f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(frac)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(Color.White)
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Replay · ${summary.periodSubtitle.ifBlank { summary.range.label }}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.GraphicEq, null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Text(
                            text = "Nivak",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.16f))
                                .clickable {
                                    muted = !muted
                                    onSetMuted(muted)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (muted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                                contentDescription = "Toggle audio",
                                tint = Color.White,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.16f))
                                .clickable(onClick = onClose),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Close, "Close", tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            // Bottom Footer Caption + Share button
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(start = 22.dp, end = 22.dp, top = 12.dp, bottom = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = slides[pagerState.currentPage].footerNote,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.7f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 16.dp)
                )
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.18f))
                        .border(0.75.dp, Color.White.copy(alpha = 0.25f), CircleShape)
                        .pressableScale(0.9f)
                        .clickable(onClick = onOpenShare),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.IosShare, "Share", tint = Color.White, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

@Composable
private fun ReplayStorySlideContent(
    slide: ReplayStorySlide,
    summary: ListeningStatsSummary
) {
    val periodWord = when (summary.range) {
        StatsTimeRange.WEEKLY -> "week"
        StatsTimeRange.MONTHLY -> "month"
        StatsTimeRange.YEARLY -> "year"
        StatsTimeRange.LIFETIME -> "journey"
    }
    val periodHeadline = when (summary.range) {
        StatsTimeRange.WEEKLY -> "This week"
        StatsTimeRange.MONTHLY -> "This month"
        StatsTimeRange.YEARLY -> "This year"
        StatsTimeRange.LIFETIME -> "All time"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(top = 88.dp, bottom = 126.dp, start = 22.dp, end = 22.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        when (slide.kind) {
            ReplaySlideKind.INTRO -> {
                Text(
                    text = buildAnnotatedString {
                        append("Your ")
                        withStyle(SpanStyle(fontWeight = FontWeight.ExtraBold)) { append("Replay") }
                        append(" is ready.")
                    },
                    fontSize = 31.sp,
                    lineHeight = 36.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White
                )
                StoryArtworkCollage(summary = summary)
                Spacer(modifier = Modifier.height(12.dp))
            }

            ReplaySlideKind.MINUTES -> {
                Text(
                    text = buildAnnotatedString {
                        append("You spent ")
                        withStyle(SpanStyle(fontWeight = FontWeight.ExtraBold)) {
                            append("${String.format(Locale.US, "%,d", summary.totalMinutes)} minutes")
                        }
                        append(" with music.")
                    },
                    fontSize = 31.sp,
                    lineHeight = 36.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White
                )
                StoryArtworkCollage(summary = summary)
                Spacer(modifier = Modifier.height(12.dp))
            }

            ReplaySlideKind.TOP_ARTIST -> {
                val topArtist = summary.topArtists.firstOrNull()
                Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                    Text(
                        text = buildAnnotatedString {
                            append("$periodHeadline, ")
                            withStyle(SpanStyle(fontWeight = FontWeight.ExtraBold)) {
                                append(topArtist?.name ?: "your favorite artist")
                            }
                            append(" kept coming back.")
                        },
                        fontSize = 30.sp,
                        lineHeight = 35.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White
                    )
                    topArtist?.let {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            AlbumArt(
                                artworkUri = it.artworkUrl,
                                seed = it.name,
                                shape = CircleShape,
                                modifier = Modifier
                                    .size(96.dp)
                                    .shadow(16.dp, CircleShape)
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    text = it.name,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White,
                                    maxLines = 2
                                )
                                Text(
                                    text = "${ListeningStatsAggregator.formatDurationReadable(it.durationListenedMs)} · ${it.plays} plays",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White.copy(alpha = 0.72f)
                                )
                            }
                        }
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    summary.topArtists.drop(1).take(4).forEachIndexed { idx, art ->
                        StoryMiniRankRow(
                            rank = idx + 2,
                            title = art.name,
                            trailing = ListeningStatsAggregator.formatDurationReadable(art.durationListenedMs),
                            artworkUrl = art.artworkUrl,
                            circular = true
                        )
                    }
                }
            }

            ReplaySlideKind.TOP_SONG -> {
                val topSong = summary.topSongs.firstOrNull()
                Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                    Text(
                        text = buildAnnotatedString {
                            append("In total, ")
                            withStyle(SpanStyle(fontWeight = FontWeight.ExtraBold)) {
                                append("${summary.uniqueSongs} songs")
                            }
                            append(" filled your $periodWord.")
                        },
                        fontSize = 30.sp,
                        lineHeight = 35.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White
                    )
                    topSong?.let {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            AlbumArt(
                                artworkUri = it.artworkUrl,
                                seed = it.title,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .size(96.dp)
                                    .shadow(16.dp, RoundedCornerShape(10.dp))
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    text = it.title,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = it.artist,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.72f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${ListeningStatsAggregator.formatDurationReadable(it.durationListenedMs)} · ${it.plays} plays",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White.copy(alpha = 0.72f)
                                )
                            }
                        }
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    summary.topSongs.drop(1).take(4).forEachIndexed { idx, s ->
                        StoryMiniRankRow(
                            rank = idx + 2,
                            title = s.title,
                            trailing = ListeningStatsAggregator.formatDurationReadable(s.durationListenedMs),
                            artworkUrl = s.artworkUrl,
                            circular = false
                        )
                    }
                }
            }

            ReplaySlideKind.TOP_ALBUM -> {
                val topAlbum = summary.topAlbums.firstOrNull()
                Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                    Text(
                        text = buildAnnotatedString {
                            append("This time, ")
                            withStyle(SpanStyle(fontWeight = FontWeight.ExtraBold)) {
                                append(topAlbum?.album ?: "one album")
                            }
                            append(" held your attention.")
                        },
                        fontSize = 30.sp,
                        lineHeight = 35.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White
                    )
                    topAlbum?.let {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            AlbumArt(
                                artworkUri = it.artworkUrl,
                                seed = it.album,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .size(96.dp)
                                    .shadow(16.dp, RoundedCornerShape(10.dp))
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    text = it.album,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = it.artist,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.72f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${ListeningStatsAggregator.formatDurationReadable(it.durationListenedMs)} · ${it.plays} plays",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White.copy(alpha = 0.72f)
                                )
                            }
                        }
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    summary.topAlbums.drop(1).take(4).forEachIndexed { idx, al ->
                        StoryMiniRankRow(
                            rank = idx + 2,
                            title = al.album,
                            trailing = ListeningStatsAggregator.formatDurationReadable(al.durationListenedMs),
                            artworkUrl = al.artworkUrl,
                            circular = false
                        )
                    }
                }
            }

            ReplaySlideKind.EXPLORED -> {
                Text(
                    text = buildAnnotatedString {
                        append("You explored ")
                        withStyle(SpanStyle(fontWeight = FontWeight.ExtraBold)) {
                            append("${summary.uniqueSongs} songs")
                        }
                        append(" from ")
                        withStyle(SpanStyle(fontWeight = FontWeight.ExtraBold)) {
                            append("${summary.uniqueArtists} artists")
                        }
                        append(".")
                    },
                    fontSize = 31.sp,
                    lineHeight = 36.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White
                )
                StoryArtworkCollage(summary = summary)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column {
                        Text(
                            text = "${summary.uniqueAlbums}",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White
                        )
                        Text(
                            text = "Different albums",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.72f)
                        )
                    }
                    if (summary.biggestDayLabel.isNotBlank() && summary.biggestDayDurationMs > 0L) {
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = summary.biggestDayLabel,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White
                            )
                            Text(
                                text = "Biggest day · ${ListeningStatsAggregator.formatDurationReadable(summary.biggestDayDurationMs)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.72f)
                            )
                        }
                    }
                }
            }

            ReplaySlideKind.SUMMARY -> {
                Column(verticalArrangement = Arrangement.spacedBy(22.dp)) {
                    Text(
                        text = buildAnnotatedString {
                            append("Your ")
                            withStyle(SpanStyle(fontWeight = FontWeight.ExtraBold)) { append(periodWord) }
                            append(" in music.")
                        },
                        fontSize = 31.sp,
                        lineHeight = 36.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        StorySummaryLine("Minutes", "${summary.totalMinutes}")
                        summary.topSongs.firstOrNull()?.let { StorySummaryLine("Top song", it.title) }
                        summary.topArtists.firstOrNull()?.let { StorySummaryLine("Top artist", it.name) }
                        summary.topAlbums.firstOrNull()?.let { StorySummaryLine("Top album", it.album) }
                    }
                }

                // Visual highlight strip so the summary slide feels balanced and rich
                val topSong = summary.topSongs.firstOrNull()
                val topArtist = summary.topArtists.firstOrNull()
                val topAlbum = summary.topAlbums.firstOrNull()
                if (topSong != null || topArtist != null || topAlbum != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        topSong?.let {
                            Column(
                                modifier = Modifier.weight(1f),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                AlbumArt(
                                    artworkUri = it.artworkUrl,
                                    seed = it.title,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(1f)
                                        .shadow(14.dp, RoundedCornerShape(14.dp))
                                )
                                Text(
                                    text = "Top song",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.68f),
                                    maxLines = 1
                                )
                            }
                        }
                        topArtist?.let {
                            Column(
                                modifier = Modifier.weight(1f),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                AlbumArt(
                                    artworkUri = it.artworkUrl,
                                    seed = it.name,
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(1f)
                                        .shadow(14.dp, CircleShape)
                                )
                                Text(
                                    text = "Top artist",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.68f),
                                    maxLines = 1
                                )
                            }
                        }
                        topAlbum?.let {
                            Column(
                                modifier = Modifier.weight(1f),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                AlbumArt(
                                    artworkUri = it.artworkUrl,
                                    seed = it.album,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(1f)
                                        .shadow(14.dp, RoundedCornerShape(14.dp))
                                )
                                Text(
                                    text = "Top album",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.68f),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StoryMiniRankRow(
    rank: Int,
    title: String,
    trailing: String,
    artworkUrl: String?,
    circular: Boolean
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "$rank",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = Color.White.copy(alpha = 0.72f),
            modifier = Modifier.width(24.dp)
        )
        AlbumArt(
            artworkUri = artworkUrl,
            seed = title,
            shape = if (circular) CircleShape else RoundedCornerShape(6.dp),
            modifier = Modifier.size(38.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = trailing,
            style = MaterialTheme.typography.labelMedium,
            color = Color.White.copy(alpha = 0.72f)
        )
    }
}

@Composable
private fun StorySummaryLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.65f),
            modifier = Modifier.width(104.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.ExtraBold,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun StoryArtworkCollage(summary: ListeningStatsSummary) {
    val covers = remember(summary) {
        summary.topSongs.mapNotNull { it.artworkUrl }.distinct().take(3)
    }
    val faces = remember(summary, covers) {
        summary.topArtists.mapNotNull { it.artworkUrl }.distinct().filterNot { it in covers }.take(3)
    }
    if (covers.isEmpty() && faces.isEmpty()) return

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(290.dp)
    ) {
        val w = maxWidth
        val h = maxHeight
        val squares = listOf(
            Triple(0.24f to 0.30f, 162.dp, -3f),
            Triple(0.04f to 0.08f, 84.dp, -8f),
            Triple(0.62f to 0.04f, 70.dp, 7f)
        )
        val circles = listOf(
            Triple(0.02f to 0.60f, 60.dp, 0f),
            Triple(0.70f to 0.34f, 74.dp, 0f),
            Triple(0.44f to 0.74f, 64.dp, 0f)
        )
        covers.forEachIndexed { idx, url ->
            val (pos, sz, ang) = squares[idx]
            AlbumArt(
                artworkUri = url,
                seed = "sq_$idx",
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier
                    .offset(x = w * pos.first, y = h * pos.second)
                    .size(sz)
                    .rotate(ang)
                    .shadow(16.dp, RoundedCornerShape(6.dp))
            )
        }
        faces.forEachIndexed { idx, url ->
            val (pos, sz, _) = circles[idx]
            AlbumArt(
                artworkUri = url,
                seed = "cir_$idx",
                shape = CircleShape,
                modifier = Modifier
                    .offset(x = w * pos.first, y = h * pos.second)
                    .size(sz)
                    .shadow(14.dp, CircleShape)
            )
        }
    }
}
