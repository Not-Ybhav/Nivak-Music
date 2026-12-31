package com.nivak.player.ui.player

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Matrix
import android.view.TextureView
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import com.nivak.player.data.canvas.SpotifyCanvasBridge
import com.nivak.player.domain.model.Song
import com.nivak.player.ui.components.AnimatedArtworkRepository
import com.nivak.player.ui.theme.NivakSwitch
import com.nivak.player.ui.theme.NivakThemeTokens
import com.nivak.player.ui.theme.pressableScale
import com.nivak.player.ui.theme.rememberNivakHaptics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

@Composable
internal fun LyricsShareBottomSheet(
    visible: Boolean,
    song: Song,
    selectedLines: List<LyricsShareLine>,
    paletteColors: List<Color>,
    animatedArtworkEnabled: Boolean,
    spotifyCanvasEnabled: Boolean,
    allowMobileData: Boolean,
    showLogo: Boolean,
    onSetShowLogo: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val tokens = NivakThemeTokens.colors
    val haptics = rememberNivakHaptics()
    val scope = rememberCoroutineScope()

    var appleCanvasUrl by remember(song.id, animatedArtworkEnabled) { mutableStateOf<String?>(null) }
    var spotifyCanvasUrl by remember(song.id, spotifyCanvasEnabled) { mutableStateOf<String?>(null) }
    var solidCoverColorInt by remember(song.id, song.artworkUri) { mutableStateOf(0) }

    LaunchedEffect(visible, song.id, animatedArtworkEnabled, spotifyCanvasEnabled, allowMobileData) {
        if (!visible) return@LaunchedEffect
        val cover = loadCoverBitmapForShare(context, song.artworkUri)
        solidCoverColorInt = pickSolidCoverColorInt(cover, paletteColors)

        if (animatedArtworkEnabled) {
            val apple = withContext(Dispatchers.IO) {
                runCatching {
                    AnimatedArtworkRepository.resolveSongMotionArtwork(
                        context = context,
                        artist = song.artist,
                        title = song.title,
                        album = song.album,
                        allowRemoteFetch = allowMobileData || !isNetworkMetered(context)
                    )?.bestFor(preferTall = true)
                }.getOrNull()
            }
            appleCanvasUrl = apple
        } else {
            appleCanvasUrl = null
        }

        if (spotifyCanvasEnabled) {
            val spotify = withContext(Dispatchers.IO) {
                runCatching {
                    SpotifyCanvasBridge.resolveCanvasVideoUrl(
                        artist = song.artist,
                        title = song.title,
                        album = song.album,
                        durationMs = song.durationMs,
                        allowRemoteFetch = allowMobileData || !isNetworkMetered(context)
                    )
                }.getOrNull()
            }
            spotifyCanvasUrl = spotify
        } else {
            spotifyCanvasUrl = null
        }
    }

    val timeline = remember(selectedLines) { buildShareTimeline(selectedLines) }
    val appleAvailable = animatedArtworkEnabled && !appleCanvasUrl.isNullOrBlank()
    val spotifyAvailable = spotifyCanvasEnabled && !spotifyCanvasUrl.isNullOrBlank()
    val videoAllowed = timeline != null || appleAvailable || spotifyAvailable

    var mediaMode by remember(song.id, selectedLines) {
        mutableStateOf(if (timeline != null) LyricsShareMediaMode.VIDEO else LyricsShareMediaMode.IMAGE)
    }
    var videoBg by remember(song.id, selectedLines) {
        mutableStateOf(LyricsShareVideoBackground.GRADIENT)
    }

    LaunchedEffect(videoAllowed) {
        if (!videoAllowed && mediaMode == LyricsShareMediaMode.VIDEO) {
            mediaMode = LyricsShareMediaMode.IMAGE
        }
    }
    LaunchedEffect(appleAvailable, spotifyAvailable) {
        if (videoBg == LyricsShareVideoBackground.APPLE && !appleAvailable) {
            videoBg = LyricsShareVideoBackground.GRADIENT
        }
        if (videoBg == LyricsShareVideoBackground.SPOTIFY && !spotifyAvailable) {
            videoBg = LyricsShareVideoBackground.GRADIENT
        }
    }

    val request = remember(song.id, selectedLines, paletteColors, solidCoverColorInt) {
        LyricsShareRequest(
            song = song,
            lines = selectedLines,
            paletteColors = paletteColors,
            solidCoverColorInt = solidCoverColorInt
        )
    }

    var cardPainter by remember(request, showLogo) { mutableStateOf<LyricsShareCardPainter?>(null) }
    var stillBitmap by remember(request, showLogo, mediaMode, videoBg) { mutableStateOf<Bitmap?>(null) }
    var savedDone by remember(mediaMode, videoBg, showLogo, selectedLines) { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var isExporting by remember { mutableStateOf(false) }
    var exportProgress by remember { mutableStateOf<Int?>(null) }
    var canvasBlurStrength by remember(song.id, visible) { mutableFloatStateOf(1.0f) }
    val blurBucket = (canvasBlurStrength * 20f).roundToInt()
    var cachedVideoExport by remember(song.id, selectedLines, showLogo, videoBg, blurBucket) {
        mutableStateOf<File?>(null)
    }

    val activeClipUrl = when {
        mediaMode != LyricsShareMediaMode.VIDEO -> null
        videoBg == LyricsShareVideoBackground.APPLE && appleAvailable -> appleCanvasUrl
        videoBg == LyricsShareVideoBackground.SPOTIFY && spotifyAvailable -> spotifyCanvasUrl
        else -> null
    }
    val useTransparentCard = activeClipUrl != null

    LaunchedEffect(visible, request, showLogo, mediaMode, videoBg, solidCoverColorInt) {
        if (!visible || selectedLines.isEmpty()) return@LaunchedEffect
        val built = buildLyricsShareCardPainter(
            context = context,
            request = request,
            showLogo = showLogo
        )
        cardPainter = built
        stillBitmap = withContext(Dispatchers.Default) {
            built.render(
                positionMs = null,
                transparentBg = useTransparentCard,
                animatedGradientUs = if (mediaMode == LyricsShareMediaMode.VIDEO && videoBg == LyricsShareVideoBackground.GRADIENT) 0L else null
            )
        }
    }

    suspend fun getOrExportVideo(): File? {
        val painter = cardPainter ?: return null
        cachedVideoExport?.takeIf { it.exists() && it.length() > 0L }?.let { return it }
        isExporting = true
        exportProgress = 0
        return try {
            val out = exportLyricsShareVideo(
                context = context,
                song = song,
                timeline = timeline,
                painter = painter,
                backgroundMode = videoBg,
                canvasVideoUrl = activeClipUrl,
                blurStrength = canvasBlurStrength,
                onProgress = { pct -> exportProgress = pct }
            )
            if (out != null) cachedVideoExport = out
            out
        } finally {
            isExporting = false
            exportProgress = null
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(190)),
        exit = fadeOut(tween(160))
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.62f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    if (!isExporting && !isSaving) onDismiss()
                },
            contentAlignment = Alignment.BottomCenter
        ) {
            AnimatedVisibility(
                visible = visible,
                enter = slideInVertically(spring(dampingRatio = 0.88f, stiffness = 340f)) { it },
                exit = slideOutVertically(spring(dampingRatio = 0.92f, stiffness = 380f)) { it }
            ) {
                val sheetBg = if (tokens.isDark) Color(0xFF14151B).copy(alpha = 0.96f) else Color(0xFF1E2028).copy(alpha = 0.97f)
                val panelSurface = Color.White.copy(alpha = 0.08f)
                val previewHeight = (LocalConfiguration.current.screenHeightDp * 0.34f).dp.coerceIn(220.dp, 310.dp)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                        .background(sheetBg)
                        .border(0.8.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Share lyrics",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Text(
                                text = "The lines you picked, laid out on a card with the cover.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.68f),
                                maxLines = 2
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.10f))
                                .clickable(enabled = !isExporting && !isSaving, onClick = onDismiss),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White, modifier = Modifier.size(17.dp))
                        }
                    }

                    // 1. Video | Image segmented pill
                    ShareSegmentedPill(
                        options = listOf("Video", "Image"),
                        selectedIndex = if (mediaMode == LyricsShareMediaMode.VIDEO) 0 else 1,
                        disabledIndices = if (videoAllowed) emptySet() else setOf(0),
                        accent = tokens.accent,
                        onSelect = { idx ->
                            haptics.tick()
                            mediaMode = if (idx == 0) LyricsShareMediaMode.VIDEO else LyricsShareMediaMode.IMAGE
                        }
                    )

                    // 2. Gradient | Apple | Spotify segmented pill (Video mode only)
                    if (mediaMode == LyricsShareMediaMode.VIDEO) {
                        val disabledBg = buildSet {
                            if (!appleAvailable) add(1)
                            if (!spotifyAvailable) add(2)
                        }
                        ShareSegmentedPill(
                            options = LyricsShareVideoBackground.entries.map { it.label },
                            selectedIndex = videoBg.ordinal,
                            disabledIndices = disabledBg,
                            accent = tokens.accent,
                            onSelect = { idx ->
                                haptics.tick()
                                videoBg = LyricsShareVideoBackground.entries[idx]
                            }
                        )
                    }

                    // 3. 9:16 Live Card Preview
                    val previewMod = Modifier
                        .height(previewHeight)
                        .aspectRatio(9f / 16f, matchHeightConstraintsFirst = true)
                        .clip(RoundedCornerShape(18.dp))
                        .border(0.75.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(18.dp))

                    val painter = cardPainter
                    val bitmap = stillBitmap
                    Box(modifier = previewMod, contentAlignment = Alignment.Center) {
                        when {
                            painter == null || bitmap == null -> {
                                Box(
                                    modifier = Modifier.fillMaxSize().background(Color.White.copy(alpha = 0.06f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(26.dp),
                                        strokeWidth = 2.5.dp,
                                        color = Color.White.copy(alpha = 0.8f)
                                    )
                                }
                            }
                            mediaMode == LyricsShareMediaMode.IMAGE -> {
                                Image(
                                    bitmap = bitmap.asImageBitmap(),
                                    contentDescription = "Lyrics card preview",
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            else -> {
                                if (!activeClipUrl.isNullOrBlank()) {
                                    val previewBlurDp = (10f * canvasBlurStrength).coerceIn(0f, 22f).dp
                                    val scrimAlpha = (0.18f + 0.18f * canvasBlurStrength.coerceIn(0f, 1.4f))
                                        .coerceIn(0.16f, 0.44f)
                                    LoopingMutedCanvasVideoPreview(
                                        videoUrl = activeClipUrl,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .then(if (previewBlurDp > 0.2.dp) Modifier.blur(previewBlurDp) else Modifier)
                                    )
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(Color.Black.copy(alpha = scrimAlpha))
                                    )
                                }
                                LiveAnimatedLyricsCardPreview(
                                    painter = painter,
                                    timeline = timeline,
                                    transparentBg = !activeClipUrl.isNullOrBlank(),
                                    animatedGradient = activeClipUrl.isNullOrBlank(),
                                    paused = isExporting,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }

                        if (isExporting) {
                            Box(
                                modifier = Modifier
                                    .size(60.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.65f)),
                                contentAlignment = Alignment.Center
                            ) {
                                val pct = exportProgress
                                if (pct != null && pct > 0) {
                                    CircularProgressIndicator(
                                        progress = { pct / 100f },
                                        modifier = Modifier.size(38.dp),
                                        strokeWidth = 3.dp,
                                        color = Color.White
                                    )
                                    Text(
                                        text = "$pct%",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                } else {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(26.dp),
                                        strokeWidth = 2.5.dp,
                                        color = Color.White
                                    )
                                }
                            }
                        }
                    }

                    // Background blur strength slider (ONLY in Video + Apple/Spotify canvas mode)
                    val showBlurSlider = mediaMode == LyricsShareMediaMode.VIDEO &&
                        (videoBg == LyricsShareVideoBackground.APPLE || videoBg == LyricsShareVideoBackground.SPOTIFY) &&
                        !activeClipUrl.isNullOrBlank()
                    if (showBlurSlider) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(panelSurface)
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Background blur",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = Color.White
                                )
                                Text(
                                    text = if (canvasBlurStrength <= 0.02f) "Clear"
                                    else "${(canvasBlurStrength * 100f).roundToInt()}%",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = tokens.accent
                                )
                            }
                            Slider(
                                value = canvasBlurStrength,
                                onValueChange = { canvasBlurStrength = it },
                                valueRange = 0f..2.0f,
                                colors = SliderDefaults.colors(
                                    thumbColor = tokens.accent,
                                    activeTrackColor = tokens.accent,
                                    inactiveTrackColor = Color.White.copy(alpha = 0.22f)
                                )
                            )
                        }
                    }

                    // 4. Show / Disable App Logo row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(panelSurface)
                            .clickable {
                                haptics.tick()
                                onSetShowLogo(!showLogo)
                            }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Show Nivak logo",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = Color.White,
                            modifier = Modifier.weight(1f)
                        )
                        NivakSwitch(
                            checked = showLogo,
                            onCheckedChange = {
                                haptics.tick()
                                onSetShowLogo(it)
                            },
                            activeColor = tokens.accent
                        )
                    }

                    // 5. Save | Share actions
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ShareSheetActionButton(
                            label = if (savedDone) "Saved!" else "Save",
                            icon = if (savedDone) Icons.Rounded.Check else Icons.Rounded.Download,
                            primary = false,
                            enabled = stillBitmap != null && !isExporting && !isSaving,
                            busy = isSaving,
                            progressPct = if (isSaving) exportProgress else null,
                            accent = tokens.accent,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                val bmp = stillBitmap ?: return@ShareSheetActionButton
                                haptics.click()
                                isSaving = true
                                savedDone = false
                                scope.launch {
                                    val ok = try {
                                        if (mediaMode == LyricsShareMediaMode.VIDEO) {
                                            val video = getOrExportVideo()
                                            video != null && saveLyricsVideoToGallery(context, video, song.title)
                                        } else {
                                            saveLyricsImageToGallery(context, bmp, song.title)
                                        }
                                    } finally {
                                        isSaving = false
                                    }
                                    if (ok) {
                                        savedDone = true
                                        onShowMessage(if (mediaMode == LyricsShareMediaMode.VIDEO) "Saved video to Movies/Nivak" else "Saved image to Pictures/Nivak")
                                    } else {
                                        onShowMessage("Failed to save lyrics card")
                                    }
                                }
                            }
                        )

                        ShareSheetActionButton(
                            label = "Share",
                            icon = Icons.Rounded.IosShare,
                            primary = true,
                            enabled = stillBitmap != null && !isExporting && !isSaving,
                            busy = isExporting && !isSaving,
                            progressPct = if (isExporting && !isSaving) exportProgress else null,
                            accent = tokens.accent,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                val bmp = stillBitmap ?: return@ShareSheetActionButton
                                haptics.click()
                                scope.launch {
                                    val intent = if (mediaMode == LyricsShareMediaMode.VIDEO) {
                                        getOrExportVideo()?.let { shareLyricsVideoIntent(context, it) }
                                    } else {
                                        cacheLyricsImageAndShareIntent(context, bmp)
                                    }
                                    if (intent != null) {
                                        context.startActivity(Intent.createChooser(intent, "Share lyrics"))
                                    } else {
                                        onShowMessage("Couldn't prepare lyrics share")
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ShareSegmentedPill(
    options: List<String>,
    selectedIndex: Int,
    disabledIndices: Set<Int>,
    accent: Color,
    onSelect: (Int) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White.copy(alpha = 0.08f))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        options.forEachIndexed { idx, label ->
            val isSelected = idx == selectedIndex
            val isDisabled = idx in disabledIndices
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(11.dp))
                    .background(
                        when {
                            isSelected -> Color.White.copy(alpha = 0.19f)
                            else -> Color.Transparent
                        }
                    )
                    .border(
                        width = if (isSelected) 0.75.dp else 0.dp,
                        color = if (isSelected) accent.copy(alpha = 0.45f) else Color.Transparent,
                        shape = RoundedCornerShape(11.dp)
                    )
                    .alpha(if (isDisabled) 0.34f else 1f)
                    .clickable(enabled = !isDisabled) { onSelect(idx) }
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    color = if (isDisabled) Color.White.copy(alpha = 0.55f) else Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun ShareSheetActionButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    primary: Boolean,
    enabled: Boolean,
    busy: Boolean,
    progressPct: Int?,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val bg = if (primary) Color.White else Color.White.copy(alpha = 0.11f)
    val fg = if (primary) Color(0xFF101116) else Color.White

    Row(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (enabled || busy) bg else bg.copy(alpha = 0.5f))
            .border(
                0.75.dp,
                if (primary) accent.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.12f),
                RoundedCornerShape(14.dp)
            )
            .pressableScale(pressedScale = 0.96f)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (busy) {
            CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                strokeWidth = 2.dp,
                color = fg
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (progressPct != null && progressPct > 0) "$progressPct%" else "Working…",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = fg
            )
        } else {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp),
                fontWeight = FontWeight.Bold,
                color = fg,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun LiveAnimatedLyricsCardPreview(
    painter: LyricsShareCardPainter,
    timeline: ShareTimeline?,
    transparentBg: Boolean,
    animatedGradient: Boolean,
    paused: Boolean = false,
    modifier: Modifier = Modifier
) {
    var elapsedNanos by remember(painter, timeline, animatedGradient) { mutableLongStateOf(0L) }
    LaunchedEffect(painter, timeline, animatedGradient, paused) {
        if (paused) return@LaunchedEffect
        val start = withFrameNanos { it } - elapsedNanos
        val cycleMs = ((timeline?.durationMs ?: 10_000L) + 1_100L).coerceAtLeast(1_500L)
        while (true) {
            withFrameNanos { frame ->
                elapsedNanos = if (animatedGradient) {
                    frame - start
                } else {
                    (frame - start) % (cycleMs * 1_000_000L)
                }
            }
        }
    }

    val cycleUs = (((timeline?.durationMs ?: 10_000L) + 1_100L).coerceAtLeast(1_500L)) * 1000L
    // Triple-buffer pre-allocated bitmaps + prepareToDraw() so RenderThread never reads a buffer mid-redraw.
    val frameBuffers = remember(painter) {
        Array(3) { Bitmap.createBitmap(painter.width, painter.height, Bitmap.Config.ARGB_8888) }
    }
    var bufIndex by remember(painter) { mutableStateOf(0) }

    Canvas(modifier = modifier) {
        val elapsedUs = elapsedNanos / 1000L
        val trackMs = timeline?.trackMsAt(elapsedUs % cycleUs)
        val idx = (bufIndex + 1) % frameBuffers.size
        bufIndex = idx
        val frameBitmap = frameBuffers[idx]
        painter.render(
            positionMs = trackMs,
            into = frameBitmap,
            transparentBg = transparentBg,
            animatedGradientUs = if (animatedGradient) elapsedUs else null
        )
        frameBitmap.prepareToDraw()
        drawImage(
            image = frameBitmap.asImageBitmap(),
            dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
            filterQuality = FilterQuality.Medium
        )
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun LoopingMutedCanvasVideoPreview(
    videoUrl: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val player = remember(context) {
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(1500, 8000, 400, 800)
            .setTargetBufferBytes(16 * 1024 * 1024)
            .build()
        ExoPlayer.Builder(context, DefaultRenderersFactory(context).setEnableDecoderFallback(true))
            .setLoadControl(loadControl)
            .build()
            .apply {
                volume = 0f
                repeatMode = Player.REPEAT_MODE_ONE
                videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING
            }
    }
    var textureRef by remember { mutableStateOf<TextureView?>(null) }
    var videoReady by remember(videoUrl) { mutableStateOf(false) }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                videoReady = true
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                textureRef?.let { applyShareCropMatrix(it, videoSize.width, videoSize.height) }
            }
        }
        player.addListener(listener)
        onDispose {
            runCatching {
                player.removeListener(listener)
                textureRef?.let { player.clearVideoTextureView(it) }
                textureRef = null
                player.release()
            }
        }
    }

    LaunchedEffect(videoUrl, player) {
        videoReady = false
        runCatching {
            val item = MediaItem.Builder()
                .setUri(videoUrl)
                .apply { if (videoUrl.contains(".m3u8", ignoreCase = true)) setMimeType(MimeTypes.APPLICATION_M3U8) }
                .build()
            player.setMediaItem(item)
            player.prepare()
            player.playWhenReady = true
        }
    }

    val alphaAnim by animateFloatAsState(if (videoReady) 1f else 0f, tween(320), label = "share_vid_alpha")
    Box(modifier = modifier.clipToBounds().graphicsLayer { alpha = alphaAnim }) {
        AndroidView(
            factory = { ctx ->
                TextureView(ctx).apply {
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
                        val sz = player.videoSize
                        if (sz.width > 0 && sz.height > 0 && (v as? TextureView)?.isAvailable == true) {
                            applyShareCropMatrix(v, sz.width, sz.height)
                        }
                    }
                    textureRef = this
                    runCatching { player.setVideoTextureView(this) }
                }
            },
            update = { tv ->
                if (textureRef !== tv) {
                    textureRef = tv
                    runCatching { player.setVideoTextureView(tv) }
                }
            },
            onRelease = { tv ->
                if (textureRef === tv) textureRef = null
                runCatching { player.clearVideoTextureView(tv) }
            },
            modifier = Modifier.fillMaxSize()
        )
    }
}

private fun applyShareCropMatrix(view: TextureView, videoW: Int, videoH: Int) {
    val vw = view.width.toFloat()
    val vh = view.height.toFloat()
    if (vw <= 0f || vh <= 0f || videoW <= 0 || videoH <= 0) return
    val scale = maxOf(vw / videoW, vh / videoH)
    val matrix = Matrix().apply {
        setScale((videoW * scale) / vw, (videoH * scale) / vh, vw / 2f, vh / 2f)
    }
    view.setTransform(matrix)
}

private fun isNetworkMetered(context: android.content.Context): Boolean {
    val cm = runCatching {
        context.getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
    }.getOrNull() ?: return false
    return runCatching { cm.isActiveNetworkMetered }.getOrDefault(false)
}
