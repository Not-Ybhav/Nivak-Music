/*
 * NivakPlayer — "From the community" 3D Tilting Playlist Collage Carousel
 * Adapted from YumaPlayer (https://github.com/MuwMx/YumaPlayer, GNU GPL-3.0).
 */

package com.nivak.player.ui.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerSnapDistance
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import coil.compose.AsyncImage
import com.nivak.player.data.ytmusic.YtMusicItem
import com.nivak.player.ui.components.AlbumArt
import com.nivak.player.ui.components.GlassOverlayCard
import com.nivak.player.ui.theme.NivakThemeTokens
import com.nivak.player.ui.theme.pressableScale
import com.nivak.player.ui.theme.rememberNivakHaptics
import kotlinx.coroutines.launch
import kotlin.math.abs

private val CommunityCardWidth = 276.dp
private val CommunityCardHeight = 288.dp
private val CommunityCollageAreaHeight = 204.dp
private val CommunityScrimHeight = 148.dp
private val CommunityPlayButtonSize = 48.dp
private val CommunityPageSpacing = 14.dp
private const val CommunityPagerCameraDistance = 14f
private const val CommunityPagerMaxRotation = 28f
private const val CommunityPagerRotationFactor = -22f
private const val CommunityPagerMinScale = 0.88f
private const val CommunityPagerMinAlpha = 0.62f

@Composable
fun NivakCommunitySection(
    title: String,
    items: List<YtMusicItem>,
    allCoverPool: List<String>,
    onOpenItem: (YtMusicItem) -> Unit,
    onLongPressItem: (YtMusicItem) -> Unit,
    modifier: Modifier = Modifier
) {
    if (items.isEmpty()) return
    val tokens = NivakThemeTokens.colors
    val haptics = rememberNivakHaptics()
    val coroutineScope = rememberCoroutineScope()
    var showSeeAllSheet by remember { mutableStateOf(false) }
    val itemIds = remember(items) { items.map { it.id } }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.fillMaxWidth()
    ) {
        // Section Header ("From the community >")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    haptics.tick()
                    showSeeAllSheet = true
                }
                .padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = tokens.textPrimary
            )
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = "View all community mixes",
                tint = tokens.textSecondary,
                modifier = Modifier.size(22.dp)
            )
        }

        key(itemIds) {
            val pagerState = rememberPagerState(pageCount = { items.size })
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val horizontalPadding = ((maxWidth - CommunityCardWidth) / 2f).coerceAtLeast(0.dp)

                // Soft grounded floor shadow beneath centered card
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .width(CommunityCardWidth * 0.9f)
                        .height(22.dp)
                        .drawWithCache {
                            val center = Offset(size.width / 2f, size.height / 2f)
                            val radius = size.width / 2f
                            val scaleY = if (size.width > 0f) size.height / size.width else 1f
                            val shadowBrush = Brush.radialGradient(
                                0.0f to Color.Black.copy(alpha = 0.45f),
                                0.6f to Color.Black.copy(alpha = 0.16f),
                                1.0f to Color.Transparent,
                                center = center,
                                radius = radius
                            )
                            onDrawBehind {
                                scale(scaleX = 1f, scaleY = scaleY, pivot = center) {
                                    drawCircle(brush = shadowBrush, radius = radius, center = center)
                                }
                            }
                        }
                )

                HorizontalPager(
                    state = pagerState,
                    pageSize = PageSize.Fixed(CommunityCardWidth),
                    pageSpacing = CommunityPageSpacing,
                    contentPadding = PaddingValues(horizontal = horizontalPadding),
                    flingBehavior = PagerDefaults.flingBehavior(
                        state = pagerState,
                        pagerSnapDistance = PagerSnapDistance.atMost(1)
                    ),
                    key = { idx -> "comm_${items[idx].id}_$idx" },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp)
                ) { page ->
                    val item = items[page]
                    val isFront by remember(page, pagerState) {
                        derivedStateOf { page == pagerState.currentPage }
                    }
                    val collageThumbs = remember(item.artworkUrl, allCoverPool, page) {
                        val main = item.artworkUrl?.takeIf { it.isNotBlank() }
                        val pool = allCoverPool.filter { it.isNotBlank() && it != main }
                        val extra1 = pool.getOrNull(page % pool.size.coerceAtLeast(1)) ?: main
                        val extra2 = pool.getOrNull((page + 3) % pool.size.coerceAtLeast(1)) ?: main
                        listOfNotNull(main, extra1, extra2).take(3)
                    }

                    Box(
                        modifier = Modifier.graphicsLayer {
                            val pageOffset = (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
                            val absOffset = abs(pageOffset).coerceIn(0f, 1f)
                            cameraDistance = CommunityPagerCameraDistance * density
                            rotationY = if (absOffset < 0.01f) {
                                0f
                            } else {
                                (pageOffset * CommunityPagerRotationFactor)
                                    .coerceIn(-CommunityPagerMaxRotation, CommunityPagerMaxRotation)
                            }
                            val s = lerp(CommunityPagerMinScale, 1f, 1f - absOffset)
                            scaleX = s
                            scaleY = s
                            compositingStrategy = CompositingStrategy.ModulateAlpha
                            alpha = lerp(CommunityPagerMinAlpha, 1f, 1f - absOffset)
                        }
                    ) {
                        CommunityPlaylistCard(
                            item = item,
                            thumbnails = collageThumbs,
                            isFront = isFront,
                            onClick = {
                                haptics.click()
                                onOpenItem(item)
                            },
                            onLongClick = {
                                haptics.longPress()
                                onLongPressItem(item)
                            }
                        )
                    }
                }
            }

            // Pill / dot indicator row underneath
            val visibleDots = items.size.coerceAtMost(10)
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(top = 10.dp)
            ) {
                repeat(visibleDots) { idx ->
                    val mappedIdx = if (items.size <= 10) idx else (pagerState.currentPage * visibleDots / items.size)
                    val isSelected = if (items.size <= 10) idx == pagerState.currentPage else idx == mappedIdx
                    val dotW by animateDpAsState(
                        targetValue = if (isSelected) 20.dp else 7.dp,
                        animationSpec = tween(220),
                        label = "comm_dot_w"
                    )
                    val dotCol by animateColorAsState(
                        targetValue = if (isSelected) tokens.accent else tokens.textPrimary.copy(alpha = 0.22f),
                        animationSpec = tween(220),
                        label = "comm_dot_c"
                    )
                    Box(
                        modifier = Modifier
                            .height(6.dp)
                            .width(dotW)
                            .clip(RoundedCornerShape(3.dp))
                            .background(dotCol)
                            .clickable {
                                coroutineScope.launch { pagerState.animateScrollToPage(idx) }
                            }
                    )
                }
            }
        }
    }

    if (showSeeAllSheet) {
        GlassOverlayCard(
            title = title,
            maxHeight = 620.dp,
            onDismiss = { showSeeAllSheet = false }
        ) { dismiss ->
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(480.dp)
            ) {
                items(items, key = { "comm_grid_${it.id}_${it.title.hashCode()}" }) { item ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .pressableScale(0.95f)
                            .clickable {
                                dismiss()
                                onOpenItem(item)
                            }
                    ) {
                        AlbumArt(
                            artworkUri = item.artworkUrl,
                            seed = item.title,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1f)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = tokens.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val sub = item.subtitle.ifBlank { item.artist }
                        if (sub.isNotBlank()) {
                            Text(
                                text = sub,
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.textMuted,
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CommunityPlaylistCard(
    item: YtMusicItem,
    thumbnails: List<String>,
    isFront: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val tokens = NivakThemeTokens.colors
    val cardShape = RoundedCornerShape(28.dp)
    val borderWidth by animateDpAsState(
        targetValue = if (isFront) 1.3.dp else 0.8.dp,
        animationSpec = tween(220),
        label = "comm_border_w"
    )
    val borderColor by animateColorAsState(
        targetValue = if (isFront) tokens.accent.copy(alpha = 0.60f) else tokens.glassBorder,
        animationSpec = tween(220),
        label = "comm_border_c"
    )

    val surfaceBrush = Brush.linearGradient(
        colors = listOf(
            tokens.accent.copy(alpha = if (tokens.isDark) 0.28f else 0.16f),
            tokens.accentSoft.copy(alpha = if (tokens.isDark) 0.16f else 0.10f),
            tokens.surfaceElevated.copy(alpha = 0.96f)
        )
    )
    val scrimBrush = Brush.verticalGradient(
        0.0f to Color.Transparent,
        0.42f to tokens.surfaceElevated.copy(alpha = 0.68f),
        1.0f to tokens.surfaceElevated.copy(alpha = 0.98f)
    )

    Box(
        modifier = Modifier
            .size(width = CommunityCardWidth, height = CommunityCardHeight)
            .pressableScale(pressedScale = 0.96f)
            .clip(cardShape)
            .background(brush = surfaceBrush, shape = cardShape)
            .border(width = borderWidth, color = borderColor, shape = cardShape)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        CommunityCoverCollage(
            thumbnails = thumbnails,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(CommunityCollageAreaHeight)
        )

        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(CommunityScrimHeight)
                .background(brush = scrimBrush)
        )

        Row(
            verticalAlignment = Alignment.Bottom,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = tokens.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                val sub = item.subtitle.ifBlank { item.artist }.ifBlank { "Community mix" }
                Text(
                    text = sub,
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Box(
                modifier = Modifier
                    .size(CommunityPlayButtonSize)
                    .clip(CircleShape)
                    .background(tokens.accent)
                    .pressableScale(0.90f)
                    .clickable(onClick = onClick),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "Play",
                    tint = tokens.onAccent,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}

@Composable
private fun CommunityCoverCollage(
    thumbnails: List<String>,
    modifier: Modifier = Modifier
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
    ) {
        CollageCoverTile(
            imageUrl = thumbnails.getOrNull(1),
            tileSize = 112.dp,
            rotationDegrees = -18f,
            offsetX = (-52).dp,
            offsetY = 18.dp
        )
        CollageCoverTile(
            imageUrl = thumbnails.getOrNull(2),
            tileSize = 112.dp,
            rotationDegrees = 18f,
            offsetX = 52.dp,
            offsetY = 22.dp
        )
        CollageCoverTile(
            imageUrl = thumbnails.getOrNull(0),
            tileSize = 128.dp,
            rotationDegrees = -4f,
            offsetX = 0.dp,
            offsetY = 8.dp
        )
    }
}

@Composable
private fun CollageCoverTile(
    imageUrl: String?,
    tileSize: Dp,
    rotationDegrees: Float,
    offsetX: Dp,
    offsetY: Dp
) {
    val tokens = NivakThemeTokens.colors
    val shape = RoundedCornerShape(18.dp)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(tileSize)
            .graphicsLayer {
                rotationZ = rotationDegrees
                translationX = offsetX.toPx()
                translationY = offsetY.toPx()
            }
            .clip(shape)
            .background(tokens.surfaceHighest)
            .border(0.8.dp, tokens.glassBorder, shape)
    ) {
        if (!imageUrl.isNullOrBlank()) {
            AsyncImage(
                model = imageUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = tokens.textMuted,
                modifier = Modifier.size(30.dp)
            )
        }
    }
}
