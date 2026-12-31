/*
 * NivakPlayer — Yuma-Style Full-Bleed Hero Carousel & Rich Cards
 * Adapted from YumaPlayer (https://github.com/MuwMx/YumaPlayer, GNU GPL-3.0)
 * and Mochy Music (GPL-3.0).
 */

package com.nivak.player.ui.home

import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import com.nivak.player.data.ytmusic.YtMusicItem
import com.nivak.player.data.ytmusic.YtMusicItemKind
import com.nivak.player.domain.model.Album
import com.nivak.player.domain.model.Artist
import com.nivak.player.domain.model.Mix
import com.nivak.player.domain.model.Playlist
import com.nivak.player.domain.model.Song
import com.nivak.player.ui.components.AlbumArt
import com.nivak.player.ui.theme.LocalPrefersReducedMotion
import com.nivak.player.ui.theme.NivakThemeTokens
import com.nivak.player.ui.theme.pressableScale
import com.nivak.player.ui.theme.rememberNivakHaptics
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sqrt

private val HeroSlideEasing = CubicBezierEasing(0.32f, 0f, 0.15f, 1f)
private val FeatherEase = floatArrayOf(0f, 0.104f, 0.352f, 0.648f, 0.896f, 1f)

sealed class NivakHeroItem(
    val key: String,
    val badge: String,
    val title: String,
    val subtitle: String,
    val artworkUrl: String?,
    val isCurrentlyPlaying: Boolean = false,
    val seedCoverUrl: String? = null,
    val isRoundSeed: Boolean = false,
    val opensPage: Boolean = false
) {
    class LocalTrack(
        val song: Song,
        badge: String,
        isPlaying: Boolean
    ) : NivakHeroItem(
        key = "song_${song.id}",
        badge = badge,
        title = song.title,
        subtitle = song.artist,
        artworkUrl = song.artworkUri,
        isCurrentlyPlaying = isPlaying,
        opensPage = false
    )

    class OnlineTrack(
        val item: YtMusicItem,
        badge: String,
        isPlaying: Boolean,
        seedCoverUrl: String? = null,
        isRoundSeed: Boolean = false
    ) : NivakHeroItem(
        key = "yt_${item.kind.name}_${item.id}_${item.title.hashCode()}",
        badge = badge,
        title = item.title,
        subtitle = item.subtitle.ifBlank { item.artist }.ifBlank { "YouTube Music" },
        artworkUrl = item.artworkUrl,
        isCurrentlyPlaying = isPlaying,
        seedCoverUrl = seedCoverUrl,
        isRoundSeed = isRoundSeed,
        opensPage = item.kind != YtMusicItemKind.SONG
    )

    class ArtistPickItem(
        val artist: Artist
    ) : NivakHeroItem(
        key = "artist_${artist.name.lowercase()}",
        badge = "TOP ARTIST",
        title = artist.name,
        subtitle = "${artist.songCount} songs",
        artworkUrl = artist.artworkUri,
        seedCoverUrl = artist.artworkUri,
        isRoundSeed = true,
        opensPage = true
    )

    class AlbumPickItem(
        val album: Album
    ) : NivakHeroItem(
        key = "album_${album.key}",
        badge = "TOP ALBUM",
        title = album.title,
        subtitle = album.artist,
        artworkUrl = album.artworkUri,
        seedCoverUrl = album.artworkUri,
        isRoundSeed = false,
        opensPage = true
    )

    class LocalMixItem(
        val mix: Mix
    ) : NivakHeroItem(
        key = "mix_${mix.id}",
        badge = "FOR YOU MIX",
        title = mix.title,
        subtitle = mix.subtitle,
        artworkUrl = mix.artworkUri,
        opensPage = true
    )

    class PlaylistItem(
        val playlist: Playlist
    ) : NivakHeroItem(
        key = "pl_${playlist.id}",
        badge = "FROM YOUR PLAYLISTS",
        title = playlist.name,
        subtitle = if (playlist.songCount > 0) "${playlist.songCount} songs" else "Your playlist",
        artworkUrl = playlist.coverUri,
        opensPage = true
    )
}

private fun PagerState.offsetOf(page: Int): Float =
    (page - currentPage) - currentPageOffsetFraction

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NivakHeroCarousel(
    items: List<NivakHeroItem>,
    richCards: Boolean,
    enableTransitionBlur: Boolean = true,
    scrollProgress: () -> Float = { 0f },
    onItemClick: (NivakHeroItem) -> Unit,
    onItemLongClick: (NivakHeroItem) -> Unit,
    modifier: Modifier = Modifier
) {
    if (items.isEmpty()) return
    val haptics = rememberNivakHaptics()
    val reducedMotion = LocalPrefersReducedMotion.current
    val context = LocalContext.current
    val screenHeightDp = LocalConfiguration.current.screenHeightDp
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    val heroHeight = remember(screenHeightDp, screenWidthDp) {
        when {
            screenWidthDp >= 840 -> 500.dp
            screenWidthDp >= 600 -> 450.dp
            else -> (screenHeightDp * 0.60f).dp.coerceIn(430.dp, 540.dp)
        }
    }

    val effectiveItems = remember(items, richCards) {
        if (richCards) items else items.filter { it is NivakHeroItem.LocalTrack || it is NivakHeroItem.OnlineTrack }.ifEmpty { items }
    }
    val singleItem = effectiveItems.size == 1
    val startPage = remember(effectiveItems.size) {
        if (singleItem) 0 else (Int.MAX_VALUE / 2) - ((Int.MAX_VALUE / 2) % effectiveItems.size)
    }
    val pagerState = rememberPagerState(
        initialPage = startPage,
        pageCount = { if (singleItem) 1 else Int.MAX_VALUE }
    )

    val isDragged by pagerState.interactionSource.collectIsDraggedAsState()
    var userSwipe by remember { mutableStateOf(false) }
    LaunchedEffect(isDragged) { if (isDragged) userSwipe = true }
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.isScrollInProgress }.collect { inProgress ->
            if (!inProgress) userSwipe = false
        }
    }

    val wipeCurveState = animateFloatAsState(
        targetValue = if (userSwipe && !reducedMotion) 1f else 0f,
        animationSpec = if (reducedMotion) snap() else tween(260),
        label = "nivak_hero_wipe_curve"
    )

    // Auto-advance every 5.5s using Yuma's 1150ms eased slide
    if (!singleItem && !reducedMotion) {
        LaunchedEffect(pagerState, effectiveItems.size, isDragged) {
            if (isDragged) return@LaunchedEffect
            while (true) {
                delay(5500L)
                runCatching {
                    pagerState.animateScrollToPage(
                        page = pagerState.currentPage + 1,
                        animationSpec = tween(durationMillis = 1150, easing = HeroSlideEasing)
                    )
                }
            }
        }
    }

    // Preload adjacent artwork
    LaunchedEffect(pagerState.currentPage, effectiveItems) {
        listOf(pagerState.currentPage + 1, pagerState.currentPage - 1).forEach { target ->
            val targetItem = effectiveItems[target.mod(effectiveItems.size)]
            val url = targetItem.artworkUrl?.takeIf { it.isNotBlank() } ?: return@forEach
            context.imageLoader.enqueue(
                ImageRequest.Builder(context)
                    .data(url)
                    .size(960)
                    .build()
            )
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(heroHeight)
            .clipToBounds()
    ) {
        HorizontalPager(
            state = pagerState,
            userScrollEnabled = !singleItem,
            beyondViewportPageCount = 1,
            key = { page -> "${effectiveItems[page.mod(effectiveItems.size)].key}_$page" },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    compositingStrategy = CompositingStrategy.Offscreen
                }
                .drawWithCache {
                    val dstInMask = Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to Color.Black,
                            0.78f to Color.Black,
                            0.90f to Color.Black.copy(alpha = 0.45f),
                            1.0f to Color.Transparent
                        ),
                        startY = 0f,
                        endY = size.height
                    )
                    onDrawWithContent {
                        drawContent()
                        drawRect(brush = dstInMask, blendMode = BlendMode.DstIn)
                    }
                }
        ) { page ->
            val item = effectiveItems[page.mod(effectiveItems.size)]
            val pageOffsetProvider = remember(pagerState, page) {
                { pagerState.offsetOf(page) }
            }

            HeroCardSlide(
                item = item,
                pageOffset = pageOffsetProvider,
                wipeCurve = { wipeCurveState.value },
                scrollProgress = scrollProgress,
                enableBlur = enableTransitionBlur && !reducedMotion && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
                onClick = {
                    haptics.click()
                    onItemClick(item)
                },
                onLongClick = {
                    haptics.longPress()
                    onItemLongClick(item)
                }
            )
        }
    }
}

private fun heroScrollSmoothstep(from: Float, to: Float, x: Float): Float {
    val t = ((x - from) / (to - from)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HeroCardSlide(
    item: NivakHeroItem,
    pageOffset: () -> Float,
    wipeCurve: () -> Float,
    scrollProgress: () -> Float,
    enableBlur: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val mediaLayer = rememberGraphicsLayer()

    HeroWipeContainer(
        pageOffset = pageOffset,
        curve = wipeCurve,
        enableBlur = enableBlur,
        modifier = Modifier.combinedClickable(
            onClick = onClick,
            onLongClick = onLongClick
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val d = pageOffset().coerceIn(-1f, 1f)
                    val p = scrollProgress().coerceIn(0f, 1f)
                    val scrollZoom = 1f + p * 0.22f
                    val pageScale = 1f + 0.36f * abs(d)
                    val totalScale = pageScale * scrollZoom
                    scaleX = totalScale
                    scaleY = totalScale
                    translationX = d * size.width * 0.18f
                    translationY = p * size.height * 0.20f
                    alpha = (1f - heroScrollSmoothstep(0.35f, 0.90f, p)).coerceIn(0f, 1f)
                    if (enableBlur && p > 0.02f) {
                        val soft = heroScrollSmoothstep(0f, 0.55f, p)
                        val blurR = (soft * 28f).coerceIn(0.5f, 28f)
                        renderEffect = RenderEffect
                            .createBlurEffect(blurR, blurR, Shader.TileMode.CLAMP)
                            .asComposeRenderEffect()
                    }
                }
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (enableBlur) {
                            Modifier.drawWithContent {
                                mediaLayer.record { this@drawWithContent.drawContent() }
                                drawLayer(mediaLayer)
                            }
                        } else Modifier
                    )
            ) {
                if (!item.artworkUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = item.artworkUrl,
                        contentDescription = item.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    AlbumArt(
                        artworkUri = null,
                        seed = "${item.title}-${item.subtitle}",
                        shape = RoundedCornerShape(0.dp),
                        iconSize = 64.dp,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            // Yuma Top Edge Soft Blur Band (under status bar & "Nivak" header)
            if (enableBlur) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .fillMaxHeight(0.36f)
                        .graphicsLayer {
                            compositingStrategy = CompositingStrategy.Offscreen
                            renderEffect = RenderEffect
                                .createBlurEffect(18f, 18f, Shader.TileMode.CLAMP)
                                .asComposeRenderEffect()
                        }
                        .drawWithContent {
                            drawLayer(mediaLayer)
                            drawRect(
                                brush = Brush.verticalGradient(
                                    0f to Color.Black,
                                    0.35f to Color.Black.copy(alpha = 0.85f),
                                    1f to Color.Transparent
                                ),
                                blendMode = BlendMode.DstIn
                            )
                        }
                )

                // Yuma Bottom Edge Soft Ambient Blur Band (blends behind text cleanly)
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .fillMaxHeight(0.50f)
                        .graphicsLayer {
                            compositingStrategy = CompositingStrategy.Offscreen
                            renderEffect = RenderEffect
                                .createBlurEffect(30f, 30f, Shader.TileMode.CLAMP)
                                .asComposeRenderEffect()
                        }
                        .drawWithContent {
                            val dy = size.height - mediaLayer.size.height.toFloat()
                            clipRect {
                                translate(top = dy) {
                                    drawLayer(mediaLayer)
                                }
                            }
                            drawRect(
                                brush = Brush.verticalGradient(
                                    0f to Color.Transparent,
                                    0.55f to Color.Black.copy(alpha = 0.85f),
                                    1f to Color.Black
                                ),
                                blendMode = BlendMode.DstIn
                            )
                        }
                )
            }

            // Smooth Yuma-calibrated top & bottom gradient scrims
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color.Black.copy(alpha = 0.72f),
                            0.14f to Color.Black.copy(alpha = 0.44f),
                            0.28f to Color.Black.copy(alpha = 0.14f),
                            0.58f to Color.Black.copy(alpha = 0.14f),
                            0.80f to Color.Black.copy(alpha = 0.38f),
                            0.99f to Color.Black.copy(alpha = 0.64f),
                            1.0f to Color.Black.copy(alpha = 0.64f)
                        )
                    )
            )
        }

        // Foreground parallax text & compact Yuma pill button
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, bottom = 52.dp)
                .graphicsLayer {
                    val d = pageOffset()
                    translationX = d * size.width * 0.60f
                    alpha = (1f - abs(d) * 1.9f).coerceIn(0f, 1f)
                }
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (!item.seedCoverUrl.isNullOrBlank()) {
                    AlbumArt(
                        artworkUri = item.seedCoverUrl,
                        seed = item.title,
                        shape = if (item.isRoundSeed) CircleShape else RoundedCornerShape(4.dp),
                        iconSize = 10.dp,
                        maxSizePx = 72,
                        modifier = Modifier.size(18.dp)
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(13.dp)
                    )
                }
                Text(
                    text = if (item.isCurrentlyPlaying) "Now playing" else item.badge,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    color = Color.White.copy(alpha = 0.84f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = item.title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (item.subtitle.isNotBlank()) {
                Text(
                    text = item.subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.82f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .height(36.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xE6FFFFFF))
                    .padding(horizontal = 16.dp)
            ) {
                if (!item.opensPage) {
                    Icon(
                        imageVector = if (item.isCurrentlyPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = Color(0xFF1E1E1E),
                        modifier = Modifier.size(19.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text(
                    text = when {
                        item.isCurrentlyPlaying -> "Playing"
                        item.opensPage -> "View"
                        else -> "Play"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF1E1E1E)
                )
                if (item.opensPage) {
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = Color(0xFF1E1E1E),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

/**
 * Curved feathered iris wipe transition ported cleanly from YumaPlayer's HeroPageWipe (GPL-3.0).
 * Uses CompositingStrategy.Offscreen on the mask Canvas so DstOut never punches black cutouts.
 */
@Composable
private fun HeroWipeContainer(
    pageOffset: () -> Float,
    curve: () -> Float,
    enableBlur: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val blurPx = if (enableBlur) with(LocalDensity.current) { 18.dp.toPx() } else 0f
    val pageLayer = rememberGraphicsLayer()
    val edge = remember { WipeEdgeState() }
    val isWiping by remember {
        derivedStateOf {
            val a = abs(pageOffset())
            a >= 0.001f && a < 0.999f
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                val d = pageOffset()
                translationX = -d * size.width
                alpha = if (abs(d) >= 0.999f) 0f else 1f
            }
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds()
                .drawWithContent {
                    val wipingNow = isWiping && edge.update(pageOffset(), size, curve(), blurPx)
                    if (wipingNow) {
                        pageLayer.record { this@drawWithContent.drawContent() }
                    } else {
                        drawContent()
                    }
                },
            content = content
        )

        if (isWiping) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .clipToBounds()
                    .graphicsLayer {
                        compositingStrategy = CompositingStrategy.Offscreen
                        val a = abs(pageOffset())
                        if (enableBlur && a in 0.001f..0.999f && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            val r = (a * blurPx).coerceAtLeast(1f)
                            renderEffect = RenderEffect
                                .createBlurEffect(r, r, Shader.TileMode.CLAMP)
                                .asComposeRenderEffect()
                        }
                    }
            ) {
                if (!edge.update(pageOffset(), size, curve(), blurPx)) return@Canvas
                val w = size.width
                val h = size.height
                val halfH = h / 2f
                fun fullyInside(radius: Float): Float =
                    if (radius > halfH) min(w, edge.centerX - sqrt(radius * radius - halfH * halfH)) else w

                val left: Float
                val right: Float
                val maskLeft: Float
                val maskRight: Float
                if (edge.incoming) {
                    left = (edge.centerX - edge.outer).coerceAtLeast(0f)
                    right = w
                    maskLeft = left
                    maskRight = fullyInside(edge.inner)
                } else {
                    left = 0f
                    right = fullyInside(edge.inner)
                    maskLeft = (edge.centerX - edge.outer).coerceAtLeast(0f)
                    maskRight = right
                }
                if (right <= left) return@Canvas
                clipRect(left, 0f, right, h) { drawLayer(pageLayer) }
                if (maskRight > maskLeft) {
                    val stops = if (edge.incoming) {
                        Array(FeatherEase.size) { i ->
                            val s = (edge.inner / edge.outer).coerceIn(0f, 0.999f)
                            (s + (1f - s) * (i / (FeatherEase.size - 1f))) to lerp(Color.Transparent, Color.Black, FeatherEase[i])
                        }
                    } else {
                        Array(FeatherEase.size) { i ->
                            val s = (edge.inner / edge.outer).coerceIn(0f, 0.999f)
                            (s + (1f - s) * (i / (FeatherEase.size - 1f))) to lerp(Color.Black, Color.Transparent, FeatherEase[i])
                        }
                    }
                    drawRect(
                        brush = Brush.radialGradient(*stops, center = Offset(edge.centerX, edge.centerY), radius = edge.outer),
                        topLeft = Offset(maskLeft, 0f),
                        size = Size(maskRight - maskLeft, h),
                        blendMode = BlendMode.DstOut
                    )
                }
            }
        }
    }
}

private class WipeEdgeState {
    var incoming = false
    var centerX = 0f
    var centerY = 0f
    var inner = 0f
    var outer = 0f
    var blur = 0f

    fun update(d: Float, size: Size, curve: Float, blurPx: Float): Boolean {
        val a = abs(d)
        if (a < 0.001f || a >= 0.999f || size.width <= 1f || size.height <= 1f) return false
        val w = size.width
        val feather = w * 0.55f
        val progress = if (d > 0f) 1f - d else -d
        val off = w * 0.6f / curve.coerceIn(0.04f, 1f)
        centerX = w + off
        centerY = size.height / 2f
        val from = off - feather
        val to = hypot(centerX, centerY)
        val r = from + (to - from) * progress
        incoming = d > 0f
        if (incoming) {
            inner = r
            outer = r + feather
        } else {
            inner = r - feather * 0.25f
            outer = inner + feather
        }
        blur = a * blurPx
        val erases = if (incoming) inner < to else outer > off
        return erases || blur > 0.5f
    }
}

/**
 * Compact horizontal Card Deck mode when user selects "Card" in Quick Picks display mode.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NivakQuickPicksCardRow(
    items: List<NivakHeroItem>,
    onItemClick: (NivakHeroItem) -> Unit,
    onItemLongClick: (NivakHeroItem) -> Unit,
    modifier: Modifier = Modifier
) {
    if (items.isEmpty()) return
    val tokens = NivakThemeTokens.colors
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(items, key = { "qp_card_${it.key}" }) { item ->
            Column(
                modifier = Modifier
                    .width(154.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(tokens.surfaceElevated)
                    .border(0.75.dp, tokens.glassBorder, RoundedCornerShape(18.dp))
                    .pressableScale(pressedScale = 0.96f)
                    .combinedClickable(
                        onClick = { onItemClick(item) },
                        onLongClick = { onItemLongClick(item) }
                    )
                    .padding(10.dp)
            ) {
                AlbumArt(
                    artworkUri = item.artworkUrl,
                    seed = "${item.title}-${item.subtitle}",
                    shape = RoundedCornerShape(12.dp),
                    iconSize = 32.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = tokens.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = item.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
