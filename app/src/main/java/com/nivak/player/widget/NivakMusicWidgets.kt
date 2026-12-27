package com.nivak.player.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import com.nivak.player.R

// ─── 1. Album Art Widget (2x2+) ───────────────────────────────────────────

class NivakAlbumArtWidget : GlanceAppWidget() {
    override val stateDefinition = PreferencesGlanceStateDefinition
    override val sizeMode = SizeMode.Exact
    override suspend fun provideGlance(context: Context, id: GlanceId) = provideContent {
        val state = currentState<Preferences>().toWidgetPlaybackState(context)
        val size = LocalSize.current
        val textScale = context.widgetTextScale()
        val frame = if (minOf(size.width, size.height) < 120.dp) 8.dp else 12.dp
        val horizontal = size.width >= size.height + 120.dp * textScale
        val captionH = 44.dp * textScale
        val showCaption = !horizontal && size.height >= size.width + captionH - 8.dp

        WidgetTheme(state.dominantColor, WidgetSurfaceStyle.Ambient, context) { palette ->
            WidgetSurface(state, palette, context, contentPadding = frame) {
                if (horizontal) {
                    val coverSize = (size.height - frame * 2).coerceAtLeast(48.dp)
                    Row(modifier = GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                        AlbumFrameCover(state, palette, context, coverSize, describeCover = false)
                        Spacer(GlanceModifier.width(14.dp))
                        Column(modifier = GlanceModifier.defaultWeight()) {
                            WidgetOverline(context.getString(R.string.widget_now_playing), palette, context)
                            Spacer(GlanceModifier.height(4.dp))
                            WidgetTrackText(state, palette, GlanceModifier.fillMaxWidth(), titleSize = 16.sp, titleLines = if (size.height >= 120.dp * textScale) 2 else 1)
                        }
                    }
                } else {
                    val coverSize = minOf(
                        size.width - frame * 2,
                        size.height - frame * 2 - if (showCaption) captionH else 0.dp
                    ).coerceAtLeast(48.dp)
                    Column(
                        modifier = GlanceModifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AlbumFrameCover(state, palette, context, coverSize, describeCover = !showCaption)
                        if (showCaption) {
                            Spacer(GlanceModifier.height(8.dp))
                            WidgetTrackText(state, palette, GlanceModifier.fillMaxWidth(), titleSize = 14.sp, textAlign = TextAlign.Center)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AlbumFrameCover(
    state: WidgetPlaybackState,
    palette: WidgetPalette,
    context: Context,
    coverSize: Dp,
    describeCover: Boolean
) {
    Box(modifier = GlanceModifier.size(coverSize), contentAlignment = Alignment.BottomEnd) {
        WidgetArtwork(
            artPath = state.artPath,
            context = context,
            contentDescription = if (describeCover) state.title else null,
            targetSize = coverSize,
            shape = WidgetArtShape.Rounded,
            cornerRadius = 18.dp,
            palette = palette,
            modifier = GlanceModifier.fillMaxSize()
        )
        if (state.isAvailable) {
            Box(modifier = GlanceModifier.padding(8.dp)) {
                WidgetHeroPlayButton(state, palette, context, (coverSize * 0.3f).coerceIn(36.dp, 56.dp))
            }
        }
    }
}

class NivakAlbumArtWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NivakAlbumArtWidget()
}

// ─── 2. Mini Player Widget (2x2+) ─────────────────────────────────────────

class NivakMiniPlayerWidget : GlanceAppWidget() {
    override val stateDefinition = PreferencesGlanceStateDefinition
    override val sizeMode = SizeMode.Exact
    override suspend fun provideGlance(context: Context, id: GlanceId) = provideContent {
        val state = currentState<Preferences>().toWidgetPlaybackState(context)
        val size = LocalSize.current
        val textScale = context.widgetTextScale()
        val padding = 12.dp
        val roomy = size.height >= 130.dp + 40.dp * textScale && size.width >= 120.dp

        WidgetTheme(state.dominantColor, WidgetSurfaceStyle.Ambient, context) { palette ->
            WidgetSurface(state, palette, context, contentPadding = padding) {
                if (roomy) {
                    val artSize = minOf(size.width * 0.5f, size.height * 0.42f, 80.dp).coerceAtLeast(44.dp)
                    Column(modifier = GlanceModifier.fillMaxSize()) {
                        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                            WidgetArtwork(state.artPath, context, null, artSize, WidgetArtShape.Rounded, palette, GlanceModifier.size(artSize), 14.dp)
                            Spacer(GlanceModifier.defaultWeight())
                            WidgetBrandGlyph(palette)
                        }
                        Spacer(GlanceModifier.defaultWeight())
                        WidgetTrackText(state, palette, GlanceModifier.fillMaxWidth(), titleSize = 14.sp, titleLines = if (size.height >= 190.dp * textScale) 2 else 1)
                        Spacer(GlanceModifier.height(8.dp))
                        WidgetPlayPill(state, palette, context)
                    }
                } else {
                    val artSize = (size.height - padding * 2).coerceIn(36.dp, 64.dp)
                    Row(modifier = GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                        WidgetArtwork(state.artPath, context, null, artSize, WidgetArtShape.Rounded, palette, GlanceModifier.size(artSize), 12.dp)
                        Spacer(GlanceModifier.width(10.dp))
                        WidgetTrackText(state, palette, GlanceModifier.defaultWeight(), titleSize = 13.sp, showArtist = size.height - padding * 2 >= 34.dp * textScale)
                        if (state.isAvailable) {
                            Spacer(GlanceModifier.width(6.dp))
                            WidgetHeroPlayButton(state, palette, context, 40.dp)
                        }
                    }
                }
            }
        }
    }
}

class NivakMiniPlayerWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NivakMiniPlayerWidget()
}

// ─── 3. Music Bar Widget (4x1+) ───────────────────────────────────────────

class NivakMusicBarWidget : GlanceAppWidget() {
    override val stateDefinition = PreferencesGlanceStateDefinition
    override val sizeMode = SizeMode.Exact
    override suspend fun provideGlance(context: Context, id: GlanceId) = provideContent {
        val state = currentState<Preferences>().toWidgetPlaybackState(context)
        val size = LocalSize.current
        val textScale = context.widgetTextScale()
        val expanded = size.height >= 150.dp + 48.dp * textScale
        val showSkips = size.width >= 260.dp + 40.dp * textScale

        WidgetTheme(state.dominantColor, WidgetSurfaceStyle.Tonal, context) { palette ->
            WidgetSurface(state, palette, context, contentPadding = if (expanded) 16.dp else 10.dp) {
                if (expanded) {
                    Column(modifier = GlanceModifier.fillMaxSize()) {
                        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            WidgetEqualizer(state.isPlaying, palette, context, 14.dp)
                            Spacer(GlanceModifier.width(6.dp))
                            WidgetOverline(context.getString(R.string.widget_now_playing), palette, context, GlanceModifier.defaultWeight())
                            WidgetBrandGlyph(palette)
                        }
                        Spacer(GlanceModifier.defaultWeight())
                        WidgetTrackText(state, palette, GlanceModifier.fillMaxWidth(), titleSize = 20.sp, titleLines = 2)
                        if (state.isAvailable) {
                            Spacer(GlanceModifier.height(10.dp))
                            WidgetProgress(state, palette)
                            Spacer(GlanceModifier.height(8.dp))
                            WidgetTransport(state, palette, context, GlanceModifier.fillMaxWidth())
                        }
                    }
                } else {
                    val artSize = (size.height - 20.dp).coerceIn(36.dp, 56.dp)
                    Row(modifier = GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                        WidgetArtwork(state.artPath, context, null, artSize, WidgetArtShape.Cookie, palette, GlanceModifier.size(artSize))
                        Spacer(GlanceModifier.width(12.dp))
                        WidgetTrackText(state, palette, GlanceModifier.defaultWeight(), titleSize = 15.sp, showArtist = size.height - 20.dp >= 36.dp * textScale)
                        if (state.isAvailable) {
                            Spacer(GlanceModifier.width(6.dp))
                            if (showSkips) WidgetSkipButton(forward = false, palette = palette, context = context)
                            WidgetHeroPlayButton(state, palette, context, minOf(artSize, 48.dp))
                            if (showSkips) WidgetSkipButton(forward = true, palette = palette, context = context)
                        }
                    }
                }
            }
        }
    }
}

class NivakMusicBarWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NivakMusicBarWidget()
}

// ─── 4. Playback Capsule Widget (4x1+) ────────────────────────────────────

class NivakPlaybackCapsuleWidget : GlanceAppWidget() {
    override val stateDefinition = PreferencesGlanceStateDefinition
    override val sizeMode = SizeMode.Exact
    override suspend fun provideGlance(context: Context, id: GlanceId) = provideContent {
        val state = currentState<Preferences>().toWidgetPlaybackState(context)
        val size = LocalSize.current
        val textScale = context.widgetTextScale()
        val tall = size.height >= 130.dp + 48.dp * textScale

        WidgetTheme(state.dominantColor, WidgetSurfaceStyle.Tonal, context) { palette ->
            WidgetSurface(state, palette, context, contentPadding = 6.dp) {
                if (tall) {
                    Column(
                        modifier = GlanceModifier.fillMaxSize().cornerRadius(28.dp).background(palette.container).padding(12.dp)
                    ) {
                        Row(modifier = GlanceModifier.fillMaxWidth().defaultWeight(), verticalAlignment = Alignment.CenterVertically) {
                            WidgetArtwork(state.artPath, context, null, 60.dp, WidgetArtShape.Circle, palette, GlanceModifier.size(60.dp))
                            Spacer(GlanceModifier.width(12.dp))
                            WidgetTrackText(state, palette, GlanceModifier.defaultWeight(), titleSize = 17.sp, titleLines = if (size.height >= 220.dp * textScale) 2 else 1)
                            Spacer(GlanceModifier.width(8.dp))
                            WidgetEqualizer(state.isPlaying, palette, context, 18.dp)
                        }
                        if (state.isAvailable) {
                            Spacer(GlanceModifier.height(8.dp))
                            WidgetProgress(state, palette)
                            Spacer(GlanceModifier.height(4.dp))
                            WidgetTransport(state, palette, context, GlanceModifier.fillMaxWidth(), heroSize = 48.dp)
                        }
                    }
                } else {
                    val innerH = (size.height - 12.dp).coerceAtLeast(36.dp)
                    val artSize = (innerH - 12.dp).coerceIn(32.dp, 56.dp)
                    val showArtwork = size.width >= 220.dp
                    Row(
                        modifier = GlanceModifier.fillMaxSize().cornerRadius(innerH / 2).background(palette.container).padding(horizontal = 6.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (showArtwork) {
                            WidgetArtwork(state.artPath, context, null, artSize, WidgetArtShape.Circle, palette, GlanceModifier.size(artSize))
                            Spacer(GlanceModifier.width(10.dp))
                        } else {
                            Spacer(GlanceModifier.width(8.dp))
                        }
                        WidgetTrackText(state, palette, GlanceModifier.defaultWeight(), titleSize = 14.sp, showArtist = innerH - 12.dp >= 36.dp * textScale)
                        Spacer(GlanceModifier.width(8.dp))
                        WidgetEqualizer(state.isPlaying, palette, context, 16.dp)
                        if (state.isAvailable) {
                            Spacer(GlanceModifier.width(8.dp))
                            WidgetHeroPlayButton(state, palette, context, minOf(artSize, 46.dp))
                        }
                    }
                }
            }
        }
    }
}

class NivakPlaybackCapsuleWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NivakPlaybackCapsuleWidget()
}

// ─── 5. Playback Command Widget (3x2+) ────────────────────────────────────

class NivakPlaybackCommandWidget : GlanceAppWidget() {
    override val stateDefinition = PreferencesGlanceStateDefinition
    override val sizeMode = SizeMode.Exact
    override suspend fun provideGlance(context: Context, id: GlanceId) = provideContent {
        val state = currentState<Preferences>().toWidgetPlaybackState(context)
        val size = LocalSize.current
        val textScale = context.widgetTextScale()
        val showProgress = size.height >= 120.dp + 36.dp * textScale
        val wide = size.width >= 220.dp && size.height >= 90.dp

        WidgetTheme(state.dominantColor, WidgetSurfaceStyle.Ambient, context) { palette ->
            WidgetSurface(state, palette, context, contentPadding = 12.dp) {
                if (wide) {
                    val artSize = minOf(size.height * 0.44f, 64.dp).coerceAtLeast(42.dp)
                    Column(modifier = GlanceModifier.fillMaxSize()) {
                        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            WidgetArtwork(state.artPath, context, null, artSize, WidgetArtShape.Rounded, palette, GlanceModifier.size(artSize), 12.dp)
                            Spacer(GlanceModifier.width(12.dp))
                            WidgetTrackText(state, palette, GlanceModifier.defaultWeight(), titleSize = 15.sp, titleLines = 1)
                            Spacer(GlanceModifier.width(6.dp))
                            WidgetEqualizer(state.isPlaying, palette, context, 16.dp)
                        }
                        Spacer(GlanceModifier.defaultWeight())
                        if (showProgress && state.isAvailable) {
                            WidgetProgress(state, palette)
                            Spacer(GlanceModifier.height(8.dp))
                        }
                        if (state.isAvailable) {
                            WidgetTransport(state, palette, context, GlanceModifier.fillMaxWidth(), heroSize = 46.dp)
                        } else {
                            WidgetPlayPill(state, palette, context, emphasized = true)
                        }
                    }
                } else {
                    val artSize = (size.height - 24.dp).coerceIn(36.dp, 54.dp)
                    Row(modifier = GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                        WidgetArtwork(state.artPath, context, null, artSize, WidgetArtShape.Rounded, palette, GlanceModifier.size(artSize), 10.dp)
                        Spacer(GlanceModifier.width(10.dp))
                        WidgetTrackText(state, palette, GlanceModifier.defaultWeight(), titleSize = 14.sp, showArtist = size.height >= 72.dp * textScale)
                        if (state.isAvailable) {
                            Spacer(GlanceModifier.width(8.dp))
                            WidgetHeroPlayButton(state, palette, context, minOf(artSize, 44.dp))
                        }
                    }
                }
            }
        }
    }
}

class NivakPlaybackCommandWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NivakPlaybackCommandWidget()
}

// ─── 6. Playback Deck Widget (3x4+) ───────────────────────────────────────

class NivakPlaybackDeckWidget : GlanceAppWidget() {
    override val stateDefinition = PreferencesGlanceStateDefinition
    override val sizeMode = SizeMode.Exact
    override suspend fun provideGlance(context: Context, id: GlanceId) = provideContent {
        val state = currentState<Preferences>().toWidgetPlaybackState(context)
        val size = LocalSize.current
        val textScale = context.widgetTextScale()
        val padding = 14.dp
        val sideBySide = size.width >= 280.dp && size.height >= 120.dp && size.width >= size.height + 50.dp
        val stacked = size.height >= 180.dp + 56.dp * textScale && size.width >= 150.dp

        WidgetTheme(state.dominantColor, WidgetSurfaceStyle.Tonal, context) { palette ->
            WidgetSurface(state, palette, context, contentPadding = padding) {
                when {
                    sideBySide -> {
                        val recordSize = minOf(size.height - padding * 2, size.width * 0.42f).coerceAtLeast(72.dp)
                        Row(modifier = GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                            DeckRecord(state, palette, context, recordSize)
                            Spacer(GlanceModifier.width(14.dp))
                            Column(modifier = GlanceModifier.defaultWeight().fillMaxHeight()) {
                                DeckHeader(state, palette, context)
                                Spacer(GlanceModifier.defaultWeight())
                                WidgetTrackText(state, palette, GlanceModifier.fillMaxWidth(), titleSize = 18.sp, titleLines = if (size.height >= 190.dp * textScale) 2 else 1)
                                if (state.isAvailable) {
                                    Spacer(GlanceModifier.height(10.dp))
                                    WidgetProgress(state, palette)
                                    Spacer(GlanceModifier.height(6.dp))
                                    WidgetTransport(state, palette, context, GlanceModifier.fillMaxWidth(), heroSize = 46.dp)
                                }
                            }
                        }
                    }
                    stacked -> {
                        val controls = if (state.isAvailable) 84.dp else 0.dp
                        val recordSize = minOf(size.width - padding * 2, size.height - padding * 2 - controls - 64.dp * textScale - 28.dp).coerceAtLeast(72.dp)
                        Column(modifier = GlanceModifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                            DeckHeader(state, palette, context)
                            Box(modifier = GlanceModifier.fillMaxWidth().defaultWeight(), contentAlignment = Alignment.Center) {
                                DeckRecord(state, palette, context, recordSize)
                            }
                            WidgetTrackText(state, palette, GlanceModifier.fillMaxWidth(), titleSize = 17.sp, textAlign = TextAlign.Center)
                            if (state.isAvailable) {
                                Spacer(GlanceModifier.height(10.dp))
                                WidgetProgress(state, palette)
                                Spacer(GlanceModifier.height(4.dp))
                                WidgetTransport(state, palette, context, GlanceModifier.fillMaxWidth())
                            }
                        }
                    }
                    else -> {
                        val recordSize = (size.height - padding * 2).coerceIn(48.dp, 88.dp)
                        Row(modifier = GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                            DeckRecord(state, palette, context, recordSize)
                            Spacer(GlanceModifier.width(12.dp))
                            WidgetTrackText(state, palette, GlanceModifier.defaultWeight(), titleSize = 15.sp, showArtist = size.height - padding * 2 >= 36.dp * textScale)
                            if (state.isAvailable) {
                                Spacer(GlanceModifier.width(8.dp))
                                WidgetHeroPlayButton(state, palette, context, 44.dp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DeckHeader(state: WidgetPlaybackState, palette: WidgetPalette, context: Context) {
    Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        WidgetEqualizer(state.isPlaying, palette, context, 14.dp)
        Spacer(GlanceModifier.width(6.dp))
        WidgetOverline(context.getString(R.string.widget_now_playing), palette, context, GlanceModifier.defaultWeight())
        WidgetBrandGlyph(palette)
    }
}

@Composable
private fun DeckRecord(state: WidgetPlaybackState, palette: WidgetPalette, context: Context, diameter: Dp) {
    val artSize = diameter * 0.84f
    Box(modifier = GlanceModifier.size(diameter), contentAlignment = Alignment.Center) {
        if (state.isPlaying) {
            WidgetMotion(WidgetMotionKind.Cookie, palette.motionContainer, context, GlanceModifier.fillMaxSize())
        } else {
            Image(
                provider = ImageProvider(R.drawable.widget_shape_cookie),
                contentDescription = null,
                colorFilter = ColorFilter.tint(palette.container),
                modifier = GlanceModifier.fillMaxSize()
            )
        }
        WidgetArtwork(state.artPath, context, null, artSize, WidgetArtShape.Circle, palette, GlanceModifier.size(artSize))
        Image(
            provider = ImageProvider(R.drawable.widget_shape_circle),
            contentDescription = null,
            colorFilter = ColorFilter.tint(palette.surface),
            modifier = GlanceModifier.size((diameter * 0.12f).coerceAtLeast(8.dp))
        )
    }
}

class NivakPlaybackDeckWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NivakPlaybackDeckWidget()
}

// ─── 7. Playback Spotlight Widget (2x2+) ──────────────────────────────────

class NivakPlaybackSpotlightWidget : GlanceAppWidget() {
    override val stateDefinition = PreferencesGlanceStateDefinition
    override val sizeMode = SizeMode.Exact
    override suspend fun provideGlance(context: Context, id: GlanceId) = provideContent {
        val state = currentState<Preferences>().toWidgetPlaybackState(context)
        val size = LocalSize.current
        val textScale = context.widgetTextScale()
        val showHeader = size.height >= 150.dp + 24.dp * textScale
        val showArtist = size.height >= 120.dp + 40.dp * textScale
        val showControls = size.width >= 200.dp && size.height >= 220.dp + 56.dp * textScale
        val titleSize = if (size.width >= 240.dp) 22.sp else 17.sp

        WidgetTheme(state.dominantColor, WidgetSurfaceStyle.Ambient, context) { palette ->
            WidgetSurface(state, palette, context, contentPadding = 0.dp, backdrop = false) {
                WidgetArtwork(
                    artPath = state.artPath,
                    context = context,
                    contentDescription = null,
                    targetSize = maxOf(size.width, size.height),
                    shape = WidgetArtShape.Square,
                    palette = palette,
                    modifier = GlanceModifier.fillMaxSize(),
                    fallbackIconSize = minOf(size.width, size.height) * 0.32f
                )
                Box(modifier = GlanceModifier.fillMaxSize().background(ImageProvider(R.drawable.widget_scrim_bottom))) {}
                if (showHeader) {
                    Box(modifier = GlanceModifier.fillMaxSize().background(ImageProvider(R.drawable.widget_scrim_top))) {}
                }
                Column(modifier = GlanceModifier.fillMaxSize().padding(14.dp)) {
                    if (showHeader) {
                        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            WidgetEqualizer(state.isPlaying, palette, context, 14.dp)
                            Spacer(GlanceModifier.width(6.dp))
                            WidgetOverline(context.getString(R.string.widget_now_playing), palette, context, GlanceModifier.defaultWeight(), palette.onSurface)
                            WidgetBrandGlyph(palette)
                        }
                    }
                    Spacer(GlanceModifier.defaultWeight())
                    if (showControls) {
                        WidgetTrackText(state, palette, GlanceModifier.fillMaxWidth(), titleSize = titleSize, titleLines = if (size.height >= 280.dp + 48.dp * textScale) 2 else 1)
                        if (state.isAvailable) {
                            Spacer(GlanceModifier.height(10.dp))
                            WidgetProgress(state, palette)
                            Spacer(GlanceModifier.height(4.dp))
                            WidgetTransport(state, palette, context, GlanceModifier.fillMaxWidth())
                        }
                    } else {
                        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                            WidgetTrackText(state, palette, GlanceModifier.defaultWeight(), titleSize = if (size.width >= 180.dp) 16.sp else 14.sp, titleLines = if (size.height >= 170.dp * textScale) 2 else 1, showArtist = showArtist)
                            if (state.isAvailable) {
                                Spacer(GlanceModifier.width(8.dp))
                                WidgetHeroPlayButton(state, palette, context, 44.dp)
                            }
                        }
                    }
                }
            }
        }
    }
}

class NivakPlaybackSpotlightWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NivakPlaybackSpotlightWidget()
}

// ─── 8. Now Playing Card Widget (4x2+) ────────────────────────────────────

class NivakNowPlayingCardWidget : GlanceAppWidget() {
    override val stateDefinition = PreferencesGlanceStateDefinition
    override val sizeMode = SizeMode.Exact
    override suspend fun provideGlance(context: Context, id: GlanceId) = provideContent {
        val state = currentState<Preferences>().toWidgetPlaybackState(context)
        val size = LocalSize.current
        val textScale = context.widgetTextScale()
        val roomy = size.height >= 140.dp + 48.dp * textScale

        WidgetTheme(state.dominantColor, WidgetSurfaceStyle.Tonal, context) { palette ->
            WidgetSurface(state, palette, context, contentPadding = 14.dp) {
                if (roomy) {
                    val artSize = minOf(size.height * 0.44f, 76.dp).coerceAtLeast(48.dp)
                    Column(modifier = GlanceModifier.fillMaxSize()) {
                        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            WidgetArtwork(state.artPath, context, null, artSize, WidgetArtShape.Clover, palette, GlanceModifier.size(artSize))
                            Spacer(GlanceModifier.width(12.dp))
                            WidgetTrackText(state, palette, GlanceModifier.defaultWeight(), titleSize = 17.sp, titleLines = 2)
                            Spacer(GlanceModifier.width(8.dp))
                            WidgetBrandGlyph(palette)
                        }
                        Spacer(GlanceModifier.defaultWeight())
                        if (state.isAvailable) {
                            WidgetProgress(state, palette)
                            Spacer(GlanceModifier.height(6.dp))
                            WidgetTransport(state, palette, context, GlanceModifier.fillMaxWidth(), heroSize = 48.dp)
                        } else {
                            WidgetPlayPill(state, palette, context, emphasized = true)
                        }
                    }
                } else {
                    val artSize = (size.height - 28.dp).coerceIn(40.dp, 68.dp)
                    Row(modifier = GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                        WidgetArtwork(state.artPath, context, null, artSize, WidgetArtShape.Clover, palette, GlanceModifier.size(artSize))
                        Spacer(GlanceModifier.width(12.dp))
                        WidgetTrackText(state, palette, GlanceModifier.defaultWeight(), titleSize = 15.sp, showArtist = size.height - 28.dp >= 36.dp * textScale)
                        if (state.isAvailable) {
                            Spacer(GlanceModifier.width(8.dp))
                            WidgetHeroPlayButton(state, palette, context, 44.dp)
                        }
                    }
                }
            }
        }
    }
}

class NivakNowPlayingCardWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NivakNowPlayingCardWidget()
}

// ─── 9. Artwork Now Playing Split Widget (4x2+) ───────────────────────────

class NivakArtworkNowPlayingWidget : GlanceAppWidget() {
    override val stateDefinition = PreferencesGlanceStateDefinition
    override val sizeMode = SizeMode.Exact
    override suspend fun provideGlance(context: Context, id: GlanceId) = provideContent {
        val state = currentState<Preferences>().toWidgetPlaybackState(context)
        val size = LocalSize.current
        val textScale = context.widgetTextScale()
        val split = size.width >= 260.dp && size.height >= 120.dp

        WidgetTheme(state.dominantColor, WidgetSurfaceStyle.Ambient, context) { palette ->
            WidgetSurface(state, palette, context, contentPadding = 12.dp) {
                if (split) {
                    val artSize = (size.height - 24.dp).coerceIn(64.dp, 132.dp)
                    Row(modifier = GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                        WidgetArtwork(state.artPath, context, null, artSize, WidgetArtShape.Arch, palette, GlanceModifier.size(artSize), 16.dp)
                        Spacer(GlanceModifier.width(14.dp))
                        Column(modifier = GlanceModifier.defaultWeight().fillMaxHeight()) {
                            WidgetOverline(context.getString(R.string.widget_now_playing), palette, context)
                            Spacer(GlanceModifier.defaultWeight())
                            WidgetTrackText(state, palette, GlanceModifier.fillMaxWidth(), titleSize = 16.sp, titleLines = if (size.height >= 170.dp * textScale) 2 else 1)
                            Spacer(GlanceModifier.height(8.dp))
                            if (state.isAvailable) {
                                WidgetTransport(state, palette, context, GlanceModifier.fillMaxWidth(), heroSize = 44.dp)
                            } else {
                                WidgetPlayPill(state, palette, context)
                            }
                        }
                    }
                } else {
                    val artSize = (size.height - 24.dp).coerceIn(40.dp, 72.dp)
                    Row(modifier = GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                        WidgetArtwork(state.artPath, context, null, artSize, WidgetArtShape.Arch, palette, GlanceModifier.size(artSize), 12.dp)
                        Spacer(GlanceModifier.width(12.dp))
                        WidgetTrackText(state, palette, GlanceModifier.defaultWeight(), titleSize = 14.sp, showArtist = size.height >= 72.dp * textScale)
                        if (state.isAvailable) {
                            Spacer(GlanceModifier.width(8.dp))
                            WidgetHeroPlayButton(state, palette, context, 42.dp)
                        }
                    }
                }
            }
        }
    }
}

class NivakArtworkNowPlayingWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NivakArtworkNowPlayingWidget()
}

// ─── 10. Recently Played Widget (4x2+) ───────────────────────────────────

class NivakRecentlyPlayedWidget : GlanceAppWidget() {
    override val stateDefinition = PreferencesGlanceStateDefinition
    override val sizeMode = SizeMode.Exact
    override suspend fun provideGlance(context: Context, id: GlanceId) = provideContent {
        val prefs = currentState<Preferences>()
        val playback = remember(prefs, context) { prefs.toWidgetPlaybackState(context) }
        val items = remember(prefs) { prefs.widgetRecentItems() }
        val size = LocalSize.current
        val textScale = context.widgetTextScale()
        val padding = 14.dp
        val useTileRow = size.height < 210.dp * textScale && size.width >= 200.dp

        WidgetTheme(playback.dominantColor, WidgetSurfaceStyle.Tonal, context) { palette ->
            WidgetSurface(playback, palette, context, contentPadding = padding) {
                Column(modifier = GlanceModifier.fillMaxSize()) {
                    Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = GlanceModifier.defaultWeight()) {
                            WidgetOverline(context.getString(R.string.widget_recently_played), palette, context)
                            WidgetHeadline(
                                text = if (items.isNotEmpty()) "${items.size} tracks" else context.getString(R.string.widget_recent_tracks_empty),
                                palette = palette,
                                fontSize = 15.sp
                            )
                        }
                        if (playback.isAvailable) {
                            WidgetHeroPlayButton(playback, palette, context, 38.dp)
                        } else {
                            WidgetBrandGlyph(palette)
                        }
                    }
                    Spacer(GlanceModifier.height(10.dp))
                    if (items.isEmpty()) {
                        Box(modifier = GlanceModifier.fillMaxWidth().defaultWeight(), contentAlignment = Alignment.Center) {
                            WidgetEmptyMessage(R.drawable.widget_ic_history, context.getString(R.string.widget_recent_tracks_empty), palette)
                        }
                    } else if (useTileRow) {
                        val availW = (size.width - padding * 2).value
                        val cols = chooseResponsiveColumns(availW, minTileDp = 64f, spacingDp = 8f, maxColumns = 4)
                        val spacing = 8.dp
                        val tileSize = ((availW - spacing.value * (cols - 1)) / cols).dp.coerceIn(52.dp, 92.dp)
                        val showCaptions = size.height >= 145.dp * textScale
                        Row(modifier = GlanceModifier.fillMaxWidth().defaultWeight(), verticalAlignment = Alignment.CenterVertically) {
                            items.take(cols).forEachIndexed { idx, item ->
                                if (idx > 0) Spacer(GlanceModifier.width(spacing))
                                WidgetArtTile(
                                    item = item,
                                    palette = palette,
                                    context = context,
                                    tileSize = tileSize,
                                    showCaption = showCaptions,
                                    isCurrent = item.id == playback.mediaId,
                                    isPlaying = playback.isPlaying
                                )
                            }
                        }
                    } else {
                        LazyColumn(modifier = GlanceModifier.fillMaxWidth().defaultWeight()) {
                            items(items.take(6), itemId = { it.widgetItemId() }) { item ->
                                WidgetMediaRow(
                                    item = item,
                                    palette = palette,
                                    context = context,
                                    action = if (item.id == playback.mediaId) playPauseAction() else playSongAction(item),
                                    isCurrent = item.id == playback.mediaId,
                                    isPlaying = playback.isPlaying,
                                    artSize = 38.dp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

class NivakRecentlyPlayedWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NivakRecentlyPlayedWidget()
}

// ─── 11. Up Next Queue Widget (4x3+) ──────────────────────────────────────

class NivakUpNextWidget : GlanceAppWidget() {
    override val stateDefinition = PreferencesGlanceStateDefinition
    override val sizeMode = SizeMode.Exact
    override suspend fun provideGlance(context: Context, id: GlanceId) = provideContent {
        val prefs = currentState<Preferences>()
        val playback = remember(prefs, context) { prefs.toWidgetPlaybackState(context) }
        val upNext = remember(prefs) { prefs.widgetUpNextItems() }
        val size = LocalSize.current
        val textScale = context.widgetTextScale()
        val showCurrentHeader = size.height >= 165.dp * textScale

        WidgetTheme(playback.dominantColor, WidgetSurfaceStyle.Tonal, context) { palette ->
            WidgetSurface(playback, palette, context, contentPadding = 14.dp) {
                Column(modifier = GlanceModifier.fillMaxSize()) {
                    if (showCurrentHeader) {
                        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            WidgetArtwork(playback.artPath, context, null, 46.dp, WidgetArtShape.Cookie, palette, GlanceModifier.size(46.dp))
                            Spacer(GlanceModifier.width(12.dp))
                            Column(modifier = GlanceModifier.defaultWeight()) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    WidgetEqualizer(playback.isPlaying, palette, context, 12.dp)
                                    Spacer(GlanceModifier.width(5.dp))
                                    WidgetOverline(context.getString(R.string.widget_now_playing), palette, context)
                                }
                                WidgetHeadline(playback.title, palette, fontSize = 14.sp)
                                WidgetSupporting(playback.artist, palette)
                            }
                            Spacer(GlanceModifier.width(8.dp))
                            if (playback.isAvailable) {
                                WidgetHeroPlayButton(playback, palette, context, 42.dp)
                            } else {
                                WidgetPlayPill(playback, palette, context)
                            }
                        }
                        Spacer(GlanceModifier.height(10.dp))
                        WidgetDivider(palette)
                        Spacer(GlanceModifier.height(8.dp))
                    }
                    WidgetOverline(context.getString(R.string.widget_up_next), palette, context, GlanceModifier.padding(bottom = 6.dp))
                    if (upNext.isEmpty()) {
                        Box(modifier = GlanceModifier.fillMaxWidth().defaultWeight(), contentAlignment = Alignment.Center) {
                            WidgetEmptyMessage(R.drawable.widget_ic_queue, context.getString(R.string.widget_up_next_empty), palette)
                        }
                    } else {
                        LazyColumn(modifier = GlanceModifier.fillMaxWidth().defaultWeight()) {
                            items(upNext.take(8), itemId = { it.widgetItemId() }) { item ->
                                WidgetMediaRow(
                                    item = item,
                                    palette = palette,
                                    context = context,
                                    action = playQueueItemAction(item),
                                    artSize = 36.dp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

class NivakUpNextWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NivakUpNextWidget()
}

// ─── 12. Listening Insights Widget (4x3+) ─────────────────────────────────

class NivakInsightsWidget : GlanceAppWidget() {
    override val stateDefinition = PreferencesGlanceStateDefinition
    override val sizeMode = SizeMode.Exact
    override suspend fun provideGlance(context: Context, id: GlanceId) = provideContent {
        val prefs = currentState<Preferences>()
        val playback = remember(prefs, context) { prefs.toWidgetPlaybackState(context) }
        val insights = remember(prefs, context) { prefs.toWidgetInsightsState(context) }
        val recentItems = remember(prefs) { prefs.widgetRecentItems() }
        val size = LocalSize.current
        val textScale = context.widgetTextScale()
        val wide = size.width >= 260.dp + 32.dp * textScale

        WidgetTheme(playback.dominantColor, WidgetSurfaceStyle.Tonal, context) { palette ->
            WidgetSurface(playback, palette, context, contentPadding = 14.dp) {
                Column(modifier = GlanceModifier.fillMaxSize()) {
                    Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = GlanceModifier.defaultWeight()) {
                            WidgetOverline(context.getString(R.string.widget_last_30_days), palette, context)
                            WidgetHeadline(context.getString(R.string.widget_insights_title), palette, fontSize = 17.sp)
                        }
                        if (playback.isAvailable && size.width >= 220.dp) {
                            Spacer(GlanceModifier.width(8.dp))
                            WidgetHeroPlayButton(playback, palette, context, 38.dp)
                        } else {
                            WidgetBrandGlyph(palette)
                        }
                    }
                    Spacer(GlanceModifier.height(10.dp))
                    LazyColumn(modifier = GlanceModifier.fillMaxWidth().defaultWeight()) {
                        item(itemId = -1L) {
                            if (wide) {
                                Row(modifier = GlanceModifier.fillMaxWidth().padding(bottom = 10.dp)) {
                                    InsightStatTile(context.getString(R.string.widget_listening_time_label), insights.listeningTime, palette, context, emphasized = true, GlanceModifier.defaultWeight())
                                    Spacer(GlanceModifier.width(8.dp))
                                    InsightStatTile(context.getString(R.string.widget_plays_label), insights.totalPlays, palette, context, emphasized = false, GlanceModifier.defaultWeight())
                                }
                            } else {
                                Column(modifier = GlanceModifier.fillMaxWidth().padding(bottom = 10.dp)) {
                                    InsightStatTile(context.getString(R.string.widget_listening_time_label), insights.listeningTime, palette, context, emphasized = true, GlanceModifier.fillMaxWidth())
                                    Spacer(GlanceModifier.height(8.dp))
                                    InsightStatTile(context.getString(R.string.widget_plays_label), insights.totalPlays, palette, context, emphasized = false, GlanceModifier.fillMaxWidth())
                                }
                            }
                        }
                        insights.topSongSummary?.let { summary ->
                            item(itemId = -2L) {
                                WidgetSupporting(summary, palette, GlanceModifier.fillMaxWidth().padding(bottom = 10.dp), maxLines = 2)
                            }
                        }
                        item(itemId = -3L) {
                            WidgetOverline(context.getString(R.string.widget_recently_played), palette, context, GlanceModifier.fillMaxWidth().padding(bottom = 6.dp))
                        }
                        if (recentItems.isNotEmpty()) {
                            items(recentItems.take(4), itemId = { it.widgetItemId() }) { item ->
                                WidgetMediaRow(
                                    item = item,
                                    palette = palette,
                                    context = context,
                                    action = if (item.id == playback.mediaId) playPauseAction() else playSongAction(item),
                                    isCurrent = item.id == playback.mediaId,
                                    isPlaying = playback.isPlaying,
                                    artSize = 36.dp
                                )
                            }
                        } else {
                            item(itemId = -4L) {
                                WidgetSupporting(context.getString(R.string.widget_empty_insights), palette, maxLines = 2)
                            }
                        }
                        if (insights.topArtists.isNotEmpty()) {
                            item(itemId = -5L) {
                                Column(modifier = GlanceModifier.fillMaxWidth().padding(top = 10.dp)) {
                                    WidgetOverline(context.getString(R.string.widget_top_artists_title), palette, context, GlanceModifier.fillMaxWidth().padding(bottom = 4.dp))
                                    WidgetSupporting(insights.topArtists.joinToString(" · "), palette, fontSize = 13.sp, maxLines = 2)
                                }
                            }
                        }
                        if (insights.topGenres.isNotEmpty()) {
                            item(itemId = -6L) {
                                Column(modifier = GlanceModifier.fillMaxWidth().padding(top = 10.dp)) {
                                    WidgetOverline(context.getString(R.string.widget_top_genres_title), palette, context, GlanceModifier.fillMaxWidth().padding(bottom = 4.dp))
                                    WidgetSupporting(insights.topGenres.joinToString(" · "), palette, fontSize = 13.sp, maxLines = 2)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InsightStatTile(
    label: String,
    value: String,
    palette: WidgetPalette,
    context: Context,
    emphasized: Boolean,
    modifier: GlanceModifier
) {
    Column(
        modifier = modifier
            .cornerRadius(20.dp)
            .background(if (emphasized) palette.accent else palette.container)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        WidgetOverline(label, palette, context, color = if (emphasized) palette.onAccent else palette.onContainer)
        Spacer(GlanceModifier.height(4.dp))
        Text(
            text = value,
            style = TextStyle(
                color = if (emphasized) palette.onAccent else palette.onContainer,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            ),
            maxLines = 1
        )
    }
}

class NivakInsightsWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NivakInsightsWidget()
}
