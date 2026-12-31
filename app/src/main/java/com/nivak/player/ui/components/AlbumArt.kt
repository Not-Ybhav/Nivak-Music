package com.nivak.player.ui.components

import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.palette.graphics.Palette
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import coil.size.Precision
import com.nivak.player.ui.theme.rememberIsAppStarted
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Collections
import kotlin.math.abs

private val FallbackPalettes = listOf(
    listOf(Color(0xFF4C1D95), Color(0xFFBE123C)),
    listOf(Color(0xFF0F766E), Color(0xFF1D4ED8)),
    listOf(Color(0xFF7C2D12), Color(0xFF9D174D)),
    listOf(Color(0xFF1E3A8A), Color(0xFF6D28D9)),
    listOf(Color(0xFF3F6212), Color(0xFF0F766E)),
    listOf(Color(0xFF831843), Color(0xFF4338CA))
)

fun fallbackGradientColors(seed: String): List<Color> {
    val idx = abs(seed.hashCode()) % FallbackPalettes.size
    return FallbackPalettes[idx]
}

@Composable
fun RotatingMusicDisc(
    accentColor: Color,
    isSpinning: Boolean = true,
    modifier: Modifier = Modifier
) {
    val isStarted = rememberIsAppStarted()
    var angle by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(isSpinning, isStarted) {
        if (!isSpinning || !isStarted) return@LaunchedEffect
        var lastMs = 0L
        while (true) {
            withFrameMillis { now ->
                val dt = if (lastMs == 0L) 0f else (now - lastMs).coerceIn(0L, 64L) / 1000f
                lastMs = now
                angle = (angle + 42f * dt) % 360f
            }
        }
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .clip(CircleShape)
            .rotate(angle)
    ) {
        val r = size.minDimension * 0.48f
        if (r <= 2f) return@Canvas
        val c = Offset(size.width * 0.5f, size.height * 0.5f)
        drawCircle(color = Color(0xFF121318), radius = r, center = c)
        drawCircle(
            brush = Brush.sweepGradient(
                listOf(
                    Color.Transparent,
                    Color.White.copy(alpha = 0.22f),
                    Color.Transparent,
                    Color.White.copy(alpha = 0.14f),
                    Color.Transparent
                ),
                center = c
            ),
            radius = r,
            center = c
        )
        for (i in 1..4) {
            drawCircle(
                color = Color.White.copy(alpha = 0.08f),
                radius = r * (0.46f + i * 0.11f),
                center = c,
                style = Stroke(width = 1.1f)
            )
        }
        drawCircle(color = accentColor, radius = r * 0.34f, center = c)
        drawCircle(color = Color(0xFF0A0A0D), radius = r * 0.11f, center = c)
    }
}

@Composable
fun AlbumArt(
    artworkUri: String?,
    seed: String,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(14.dp),
    iconSize: Dp = 28.dp,
    contentDescription: String? = null,
    crossfade: Boolean = true,
    maxSizePx: Int = 384,
    useRotatingDiscFallback: Boolean = false,
    isPlaying: Boolean = true
) {
    val context = LocalContext.current
    val upgradedUri = remember(artworkUri) {
        com.nivak.player.data.addons.BitChordParser.upgradeArtworkUrl(artworkUri) ?: artworkUri
    }
    var useRawFallback by remember(artworkUri) { mutableStateOf(false) }
    val resolvedUri = if (useRawFallback) artworkUri else upgradedUri
    val fallback = remember(seed) { fallbackGradientColors(seed) }
    var loadFailed by remember(resolvedUri) { mutableStateOf(resolvedUri.isNullOrBlank()) }
    val imageRequest = remember(context, resolvedUri, crossfade, maxSizePx) {
        ImageRequest.Builder(context)
            .data(resolvedUri)
            .allowRgb565(true)
            .apply {
                if (maxSizePx > 0) {
                    size(maxSizePx)
                    precision(Precision.INEXACT)
                }
            }
            .crossfade(crossfade)
            .build()
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(Brush.linearGradient(fallback)),
        contentAlignment = Alignment.Center
    ) {
        if (!loadFailed && !resolvedUri.isNullOrBlank()) {
            AsyncImage(
                model = imageRequest,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                onError = {
                    if (!useRawFallback && !artworkUri.isNullOrBlank() && upgradedUri != artworkUri) {
                        useRawFallback = true
                    } else {
                        loadFailed = true
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        } else if (useRotatingDiscFallback) {
            Box(
                modifier = Modifier.fillMaxSize(0.84f),
                contentAlignment = Alignment.Center
            ) {
                RotatingMusicDisc(
                    accentColor = fallback.first(),
                    isSpinning = isPlaying
                )
            }
        } else {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = contentDescription,
                tint = Color.White.copy(alpha = 0.85f),
                modifier = Modifier.size(iconSize)
            )
        }
    }
}

private val singleAccentCache: MutableMap<String, Color> = Collections.synchronizedMap(
    object : LinkedHashMap<String, Color>(128, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Color>?): Boolean = size > 128
    }
)

/**
 * Extracts a rich dominant/vibrant color from artwork using the Android Palette API
 * and Coil's shared singleton ImageLoader + LRU cache.
 */
@Composable
fun rememberPaletteColor(
    artworkUri: String?,
    seed: String,
    defaultColor: Color = Color(0xFF1F1635)
): Color {
    val context = LocalContext.current
    val fallback = remember(seed) { fallbackGradientColors(seed).first() }
    var color by remember(artworkUri, seed) {
        mutableStateOf(
            when {
                artworkUri.isNullOrBlank() -> fallback
                else -> singleAccentCache[artworkUri] ?: defaultColor
            }
        )
    }

    LaunchedEffect(artworkUri) {
        if (artworkUri.isNullOrBlank()) {
            color = fallback
            return@LaunchedEffect
        }
        singleAccentCache[artworkUri]?.let {
            color = it
            return@LaunchedEffect
        }
        val extracted = withContext(Dispatchers.IO) {
            runCatching {
                val request = ImageRequest.Builder(context)
                    .data(artworkUri)
                    .size(128)
                    .allowHardware(false)
                    .build()
                val result = context.imageLoader.execute(request) as? SuccessResult ?: return@runCatching null
                val bitmap: Bitmap = (result.drawable as? BitmapDrawable)?.bitmap ?: return@runCatching null
                val palette = Palette.from(bitmap).maximumColorCount(12).generate()
                palette.getDarkVibrantColor(
                    palette.getVibrantColor(
                        palette.getDarkMutedColor(
                            palette.getDominantColor(0)
                        )
                    )
                ).takeIf { it != 0 }
            }.getOrNull()
        }
        val resolved = extracted?.let { Color(it).also { c -> singleAccentCache[artworkUri] = c } } ?: fallback
        color = resolved
    }
    return color
}
