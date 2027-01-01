package com.nivak.player.ui.ytmusic

import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.FindReplace
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import androidx.palette.graphics.Palette
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import coil.size.Precision
import com.nivak.player.data.ytmusic.YtMusicArtistPage
import com.nivak.player.data.ytmusic.YtMusicArtistShelf
import com.nivak.player.data.ytmusic.YtMusicCollectionPage
import com.nivak.player.data.ytmusic.YtMusicItem
import com.nivak.player.data.ytmusic.YtMusicItemKind
import com.nivak.player.ui.addons.AddonViewModel
import com.nivak.player.ui.components.AlbumArt
import com.nivak.player.ui.components.AnimatedArtistHeaderVideo
import com.nivak.player.ui.components.ContextMenuAction
import com.nivak.player.ui.components.GlassOverlayCard
import com.nivak.player.ui.components.NivakContextMenu
import com.nivak.player.ui.theme.NivakMotion
import com.nivak.player.ui.theme.NivakThemeTokens
import com.nivak.player.ui.theme.appSharedElement
import com.nivak.player.ui.theme.expressivePopWiggle
import com.nivak.player.ui.theme.pressableScale
import com.nivak.player.ui.theme.stableStatusBarsPadding
import com.nivak.player.util.FormatUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private enum class OnlineSortOrder(val label: String) {
    DATE_ADDED_NEWEST("Newest added"),
    DEFAULT("Playlist order"),
    NAME("Name"),
    LENGTH("Length")
}

internal data class ExtractedPageColors(
    val dominantBg: Color,
    val dominantHighlight: Color,
    val playAccent: Color,
    val playIconInk: Color
)

/**
 * Extracts a rich solid dominant color + bright accent play button color directly from artwork:
 *  - Bright colorful covers (e.g. cyan/red) keep their hue saturated cleanly in dark mode (`L=0.14..0.24`)
 *    so the entire tracklist and lower sections sit on solid color rather than cutting off to black.
 *  - Neutral/monochrome art (e.g. Daft Punk) resolves cleanly to a deep warm charcoal + white Play button.
 */
internal fun buildExtractedPageColors(bgRgb: Int, accentRgb: Int?): ExtractedPageColors {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(bgRgb, hsl)
    val isNeutral = hsl[1] < 0.14f
    val targetBgHsl = hsl.copyOf().apply {
        this[1] = if (isNeutral) (this[1] * 0.6f).coerceAtMost(0.10f) else this[1].coerceIn(0.32f, 0.72f)
        this[2] = if (isNeutral) 0.13f else this[2].coerceIn(0.14f, 0.24f)
    }
    val dominantColor = Color(ColorUtils.HSLToColor(targetBgHsl))

    val highlightHsl = targetBgHsl.copyOf().apply {
        this[2] = (this[2] + 0.08f).coerceAtMost(0.34f)
    }
    val highlightColor = Color(ColorUtils.HSLToColor(highlightHsl))

    var playAccent = Color.White
    if (accentRgb != null) {
        val accentHsl = FloatArray(3)
        ColorUtils.colorToHSL(accentRgb, accentHsl)
        if (accentHsl[1] >= 0.28f) {
            accentHsl[1] = accentHsl[1].coerceIn(0.55f, 0.88f)
            accentHsl[2] = 0.74f
            playAccent = Color(ColorUtils.HSLToColor(accentHsl))
        }
    }

    return ExtractedPageColors(
        dominantBg = dominantColor,
        dominantHighlight = highlightColor,
        playAccent = playAccent,
        playIconInk = Color.Black
    )
}

@Composable
internal fun rememberExtractedPageColors(
    imageUrl: String?,
    fallbackBg: Color = Color(0xFF211E1B),
    overrideBgColor: Color? = null
): ExtractedPageColors {
    val context = LocalContext.current
    var paletteColors by remember(imageUrl) {
        mutableStateOf(
            ExtractedPageColors(
                dominantBg = fallbackBg,
                dominantHighlight = brightenColor(fallbackBg, 1.35f),
                playAccent = Color.White,
                playIconInk = Color.Black
            )
        )
    }

    LaunchedEffect(imageUrl) {
        if (imageUrl.isNullOrBlank()) return@LaunchedEffect
        val resolved = withContext(Dispatchers.IO) {
            runCatching {
                val req = ImageRequest.Builder(context)
                    .data(imageUrl)
                    .allowHardware(false)
                    .size(128)
                    .build()
                val drawable = context.imageLoader.execute(req).drawable as? BitmapDrawable ?: return@runCatching null
                val bmp: Bitmap = drawable.bitmap
                val pal = Palette.from(bmp).generate()

                val bgCandidate = pal.darkVibrantSwatch?.rgb
                    ?: pal.vibrantSwatch?.rgb
                    ?: pal.dominantSwatch?.rgb
                    ?: pal.mutedSwatch?.rgb
                    ?: pal.darkMutedSwatch?.rgb
                    ?: fallbackBg.toArgb()

                val accentSwatch = pal.lightVibrantSwatch ?: pal.vibrantSwatch
                buildExtractedPageColors(bgCandidate, accentSwatch?.rgb)
            }.getOrNull()
        }
        if (resolved != null) paletteColors = resolved
    }

    val effective = remember(paletteColors, overrideBgColor) {
        if (overrideBgColor != null) {
            buildExtractedPageColors(overrideBgColor.toArgb(), null).copy(
                playAccent = paletteColors.playAccent,
                playIconInk = paletteColors.playIconInk
            )
        } else {
            paletteColors
        }
    }

    val animBg by animateColorAsState(effective.dominantBg, tween(550), label = "page_dom_bg")
    val animHighlight by animateColorAsState(effective.dominantHighlight, tween(550), label = "page_dom_hi")
    val animPlay by animateColorAsState(effective.playAccent, tween(550), label = "page_play_acc")
    return ExtractedPageColors(
        dominantBg = animBg,
        dominantHighlight = animHighlight,
        playAccent = animPlay,
        playIconInk = effective.playIconInk
    )
}

@Composable
internal fun ArtistHeroTitleOrLogo(
    artistName: String,
    logoUrl: String?,
    modifier: Modifier = Modifier
) {
    var logoLoadFailed by remember(logoUrl) { mutableStateOf(false) }
    if (!logoUrl.isNullOrBlank() && !logoLoadFailed) {
        AsyncImage(
            model = logoUrl,
            contentDescription = artistName,
            contentScale = ContentScale.Fit,
            onError = { logoLoadFailed = true },
            modifier = modifier
                .fillMaxWidth(0.74f)
                .heightIn(min = 38.dp, max = 76.dp)
        )
    } else {
        Text(
            text = artistName,
            style = MaterialTheme.typography.displaySmall,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = modifier
        )
    }
}

private fun brightenColor(color: Color, factor: Float): Color = Color(
    red = (color.red * factor).coerceIn(0f, 1f),
    green = (color.green * factor).coerceIn(0f, 1f),
    blue = (color.blue * factor).coerceIn(0f, 1f),
    alpha = 1f
)

/**
 * Full-screen blended Playlist / Album / Genre / Mix page matching the reference images:
 *  - Continuous **solid** artwork-extracted dominant color covering the entire scrollable screen
 *    (no fade to pitch-black, zero transparency bleed-through)
 *  - Centered hero cover gently blending into the dominant backdrop
 *  - Frosted sticky top header that fades in cleanly when scrolled
 *  - Search-in-playlist, Sort (Name / Length / Release date), More (⋮), Shuffle, White Play pill, Save (+)
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun OnlinePlaylistPageScreen(
    page: YtMusicCollectionPage,
    isLoading: Boolean,
    onBack: () -> Unit,
    onPlayTrack: (YtMusicItem, List<YtMusicItem>) -> Unit,
    onShufflePlay: (List<YtMusicItem>) -> Unit,
    onPlayNext: (YtMusicItem) -> Unit,
    onAddToQueue: (YtMusicItem) -> Unit,
    onDownloadTrack: (YtMusicItem) -> Unit,
    onDownloadAll: (List<YtMusicItem>) -> Unit,
    onShareUrl: (String, String) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenAlbum: (String, String) -> Unit = { _, _ -> },
    onLikeTrack: (YtMusicItem) -> Unit,
    onAddToPlaylist: (YtMusicItem) -> Unit = onLikeTrack,
    onRenamePlaylist: ((String) -> Unit)? = null,
    onRemoveTrack: ((YtMusicItem) -> Unit)? = null,
    onMoveTrack: ((Int, Int) -> Unit)? = null,
    onDeletePlaylist: (() -> Unit)? = null,
    isImportedSpotifyPlaylist: Boolean = false,
    onSearchFixMatch: (suspend (String) -> List<YtMusicItem>)? = null,
    onApplyFixMatch: ((oldTrack: YtMusicItem, replacement: YtMusicItem) -> Unit)? = null,
    onEnableCollaboration: (suspend () -> com.nivak.player.data.ytmusic.YtCollaborationResult)? = null,
    onDisableCollaboration: (suspend () -> Boolean)? = null,
    onAddSuggestion: ((YtMusicItem) -> Unit)? = null,
    onDismissSuggestion: ((YtMusicItem) -> Unit)? = null,
    onRefreshSuggestions: (() -> Unit)? = null,
    isAlbumSaved: Boolean = false,
    onToggleSaveAlbum: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    sharedCoverKey: String? = null
) {
    BackHandler { onBack() }
    val palette = rememberExtractedPageColors(page.artworkUrl, Color(0xFF2B1214))
    val listState = rememberLazyListState()
    val isScrolled by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 180 }
    }
    val topBarBgAlpha by animateFloatAsState(if (isScrolled) 0.90f else 0f, tween(220), label = "pl_bar_alpha")

    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    val searchFocusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    LaunchedEffect(showSearch) {
        if (showSearch) {
            listState.animateScrollToItem(index = 1, scrollOffset = -140)
            kotlinx.coroutines.delay(90L)
            runCatching {
                searchFocusRequester.requestFocus()
                keyboardController?.show()
            }
        } else {
            focusManager.clearFocus(force = true)
            keyboardController?.hide()
        }
    }
    var sortOrder by remember(page.browseId, page.isAlbum) {
        mutableStateOf(
            if (!page.isAlbum && page.browseId != "VLLM") {
                OnlineSortOrder.DATE_ADDED_NEWEST
            } else {
                OnlineSortOrder.DEFAULT
            }
        )
    }
    var showSortMenu by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var sortAnchorInRoot by remember { mutableStateOf<Offset?>(null) }
    var moreAnchorInRoot by remember { mutableStateOf<Offset?>(null) }
    var subscribed by remember { mutableStateOf(false) }
    var menuTrack by remember { mutableStateOf<YtMusicItem?>(null) }
    var menuTrackAnchor by remember { mutableStateOf<Offset?>(null) }
    var fixMatchTarget by remember { mutableStateOf<YtMusicItem?>(null) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var renameDraft by remember(page.title) { mutableStateOf(page.title) }
    var showDeleteYtConfirm by remember { mutableStateOf(false) }
    var showCollabDialog by remember { mutableStateOf(false) }
    var collabBusy by remember { mutableStateOf(false) }
    var collabInviteUrl by remember(page.browseId) { mutableStateOf<String?>(null) }
    var collabError by remember(page.browseId) { mutableStateOf<String?>(null) }
    val collabScope = rememberCoroutineScope()
    val collabCtx = LocalContext.current

    val displayedTracks = remember(page.tracks, searchQuery, sortOrder) {
        val filtered = if (searchQuery.isBlank()) page.tracks
        else page.tracks.filter {
            it.title.contains(searchQuery, true) || it.artist.contains(searchQuery, true)
        }
        when (sortOrder) {
            OnlineSortOrder.DATE_ADDED_NEWEST -> filtered.reversed()
            OnlineSortOrder.DEFAULT -> filtered
            OnlineSortOrder.NAME -> filtered.sortedBy { it.title.lowercase() }
            OnlineSortOrder.LENGTH -> filtered.sortedByDescending { it.durationSec }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(palette.dominantBg)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 164.dp)
        ) {
            item(key = "hero") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(376.dp)
                ) {
                    if (!page.artworkUrl.isNullOrBlank()) {
                        val heroCtx = LocalContext.current
                        val heroReq = remember(page.artworkUrl) {
                            ImageRequest.Builder(heroCtx)
                                .data(page.artworkUrl)
                                .size(960)
                                .precision(Precision.INEXACT)
                                .build()
                        }
                        AsyncImage(
                            model = heroReq,
                            contentDescription = page.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(modifier = Modifier.fillMaxSize().background(palette.dominantHighlight))
                    }
                    // Smooth full-bleed cover art melt straight into solid dominantBg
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
                        Text(
                            text = page.title,
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (page.artist.isNotBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = page.artist,
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White.copy(alpha = 0.90f),
                                textAlign = TextAlign.Center,
                                modifier = Modifier.clickable { onOpenArtist(page.artist) }
                            )
                        }
                        if (page.subtitle.isNotBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = page.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.72f),
                                textAlign = TextAlign.Center
                            )
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        // Shuffle | Large Play pill | Save (+) circle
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
                                    .expressivePopWiggle(enabled = displayedTracks.isNotEmpty())
                                    .clickable(enabled = displayedTracks.isNotEmpty()) { onShufflePlay(displayedTracks) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.Shuffle, contentDescription = "Shuffle", tint = Color.White, modifier = Modifier.size(22.dp))
                            }
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(palette.playAccent)
                                    .expressivePopWiggle(enabled = displayedTracks.isNotEmpty())
                                    .clickable(enabled = displayedTracks.isNotEmpty()) {
                                        onPlayTrack(displayedTracks.first(), displayedTracks)
                                    }
                                    .padding(horizontal = 32.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = palette.playIconInk, modifier = Modifier.size(22.dp))
                                Text("Play", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = palette.playIconInk)
                            }
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.14f))
                                    .border(0.75.dp, Color.White.copy(alpha = 0.20f), CircleShape)
                                    .expressivePopWiggle()
                                    .clickable {
                                        if (page.isAlbum && onToggleSaveAlbum != null) {
                                            onToggleSaveAlbum()
                                        } else {
                                            subscribed = !subscribed
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                val starred = if (page.isAlbum && onToggleSaveAlbum != null) isAlbumSaved else subscribed
                                Icon(
                                    if (starred) Icons.Rounded.Star else Icons.Rounded.Add,
                                    contentDescription = if (starred) "Remove from Library" else "Save",
                                    tint = if (starred) Color(0xFFFFD54F) else Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (showSearch) {
                item(key = "search_bar") {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search in playlist…", color = Color.White.copy(alpha = 0.55f)) },
                        leadingIcon = { Icon(Icons.Rounded.Search, null, tint = Color.White.copy(alpha = 0.75f)) },
                        trailingIcon = {
                            IconButton(onClick = { searchQuery = ""; showSearch = false }) {
                                Icon(Icons.Rounded.Close, null, tint = Color.White.copy(alpha = 0.75f))
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(999.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = Color.White.copy(alpha = 0.12f),
                            unfocusedContainerColor = Color.White.copy(alpha = 0.08f),
                            focusedBorderColor = Color.White.copy(alpha = 0.35f),
                            unfocusedBorderColor = Color.Transparent,
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 8.dp)
                            .focusRequester(searchFocusRequester)
                    )
                }
            }

            if (isLoading) {
                item(key = "loading") {
                    Box(modifier = Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = Color.White)
                    }
                }
            } else {
                itemsIndexed(displayedTracks, key = { idx, t -> "pl_${t.id}_$idx" }) { idx, track ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .combinedClickable(
                                onClick = { onPlayTrack(track, displayedTracks) },
                                onLongClick = { menuTrack = track }
                            )
                            .padding(start = if (page.isAlbum) 20.dp else 18.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (page.isAlbum) {
                            Text(
                                text = "${idx + 1}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.65f),
                                modifier = Modifier.width(30.dp)
                            )
                        } else {
                            AlbumArt(
                                artworkUri = track.artworkUrl ?: page.artworkUrl,
                                seed = "${track.title}-${track.artist}",
                                shape = RoundedCornerShape(9.dp),
                                maxSizePx = 192,
                                modifier = Modifier.size(48.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = track.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = track.artist,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.68f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (track.durationSec > 0) {
                            Text(
                                text = FormatUtils.formatDuration(track.durationSec * 1000L),
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.68f),
                                modifier = Modifier.padding(end = 2.dp)
                            )
                        }
                        var rowAnchor by remember { mutableStateOf<Offset?>(null) }
                        IconButton(
                            onClick = { menuTrackAnchor = rowAnchor; menuTrack = track },
                            modifier = Modifier.onGloballyPositioned { rowAnchor = it.boundsInRoot().center }
                        ) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = "More", tint = Color.White.copy(alpha = 0.72f), modifier = Modifier.size(19.dp))
                        }
                    }
                }
            }

            if (!isLoading && page.isEditable && !page.isAlbum && page.suggestedTracks.isNotEmpty() && searchQuery.isBlank() && onAddSuggestion != null) {
                item(key = "yt_pl_suggestions_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 20.dp, end = 12.dp, top = 22.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Suggestions",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Text(
                                text = "Tap + to add • Swipe left or right to remove",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.62f)
                            )
                        }
                        if (onRefreshSuggestions != null) {
                            IconButton(onClick = onRefreshSuggestions) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Refresh suggestions",
                                    tint = Color.White.copy(alpha = 0.85f),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
                itemsIndexed(page.suggestedTracks, key = { _, sug -> "yt_sug_${sug.id}" }) { _, sugTrack ->
                    val dismissState = rememberSwipeToDismissBoxState(
                        confirmValueChange = { value ->
                            if (value == SwipeToDismissBoxValue.StartToEnd || value == SwipeToDismissBoxValue.EndToStart) {
                                onDismissSuggestion?.invoke(sugTrack)
                                true
                            } else {
                                false
                            }
                        }
                    )
                    SwipeToDismissBox(
                        state = dismissState,
                        enableDismissFromStartToEnd = true,
                        enableDismissFromEndToStart = true,
                        modifier = Modifier.animateItem(),
                        backgroundContent = {
                            val dir = dismissState.dismissDirection
                            val align = if (dir == SwipeToDismissBoxValue.StartToEnd) Alignment.CenterStart else Alignment.CenterEnd
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 16.dp, vertical = 2.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color(0xFFE53935).copy(alpha = 0.28f))
                                    .padding(horizontal = 20.dp),
                                contentAlignment = align
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Remove", tint = Color(0xFFFF8A80), modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Remove", style = MaterialTheme.typography.labelMedium, color = Color(0xFFFF8A80))
                                }
                            }
                        }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(palette.dominantBg)
                                .clickable { onPlayTrack(sugTrack, listOf(sugTrack)) }
                                .padding(start = 18.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AlbumArt(
                                artworkUri = sugTrack.artworkUrl ?: page.artworkUrl,
                                seed = "${sugTrack.title}-${sugTrack.artist}",
                                shape = RoundedCornerShape(9.dp),
                                maxSizePx = 192,
                                modifier = Modifier.size(48.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = sugTrack.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = buildString {
                                        append(sugTrack.artist.ifBlank { "YouTube Music" })
                                        if (sugTrack.durationSec > 0) append(" • ${FormatUtils.formatDuration(sugTrack.durationSec * 1000L)}")
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.68f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.16f))
                                    .border(0.75.dp, Color.White.copy(alpha = 0.24f), CircleShape)
                                    .pressableScale(0.88f)
                                    .clickable { onAddSuggestion(sugTrack) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = "Add to playlist", tint = Color.White, modifier = Modifier.size(19.dp))
                            }
                        }
                    }
                }
            }
        }

        // Top floating / sticky frosted bar: Back | Search | Sort | More
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.dominantBg.copy(alpha = topBarBgAlpha))
        ) {
            Column(modifier = Modifier.fillMaxWidth().stableStatusBarsPadding()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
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
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color.White.copy(alpha = 0.14f))
                            .border(0.75.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(999.dp))
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { showSearch = !showSearch },
                            modifier = Modifier.size(38.dp)
                        ) {
                            Icon(Icons.Rounded.Search, contentDescription = "Search in playlist", tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                        IconButton(
                            onClick = { showSortMenu = true },
                            modifier = Modifier
                                .size(38.dp)
                                .onGloballyPositioned { sortAnchorInRoot = it.boundsInRoot().center }
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = "Sort", tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                        IconButton(
                            onClick = { showMoreMenu = true },
                            modifier = Modifier
                                .size(38.dp)
                                .onGloballyPositioned { moreAnchorInRoot = it.boundsInRoot().center }
                        ) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = "More", tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                    }
                }
                if (isScrolled) {
                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                }
            }
        }

        if (showSortMenu) {
            val tokens = NivakThemeTokens.colors
            val fgPrimary = if (tokens.isDark) Color.White else Color(0xFF111318)
            val fgMuted = if (tokens.isDark) Color.White.copy(alpha = 0.70f) else Color(0xFF4B5260)
            GlassOverlayCard(
                title = "Sort by",
                centeredHeader = true,
                showCloseButton = false,
                anchorInRoot = sortAnchorInRoot,
                onDismiss = { showSortMenu = false }
            ) { dismissAnimated ->
                Column(modifier = Modifier.fillMaxWidth()) {
                    OnlineSortOrder.entries.forEach { order ->
                        val isSel = order == sortOrder
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (isSel) tokens.selectedRowBg else Color.Transparent)
                                .pressableScale(0.97f)
                                .clickable {
                                    sortOrder = order
                                    dismissAnimated()
                                }
                                .padding(horizontal = 14.dp, vertical = 13.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = order.label,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (isSel) fgPrimary else fgMuted,
                                modifier = Modifier.weight(1f)
                            )
                            if (isSel) {
                                Icon(Icons.Rounded.Check, contentDescription = null, tint = tokens.accent, modifier = Modifier.size(19.dp))
                            }
                        }
                    }
                }
            }
        }

        NivakContextMenu(
            expanded = showMoreMenu,
            onDismiss = { showMoreMenu = false },
            anchorInRoot = moreAnchorInRoot,
            title = page.title,
            actions = buildList {
                add(ContextMenuAction("Add all to queue", Icons.AutoMirrored.Rounded.QueueMusic) {
                    displayedTracks.forEach(onAddToQueue)
                })
                add(ContextMenuAction("Download all", Icons.Rounded.Download) {
                    onDownloadAll(displayedTracks)
                })
                if (page.artist.isNotBlank()) {
                    add(ContextMenuAction("Go to artist", Icons.Rounded.Person, dividerBefore = true) {
                        onOpenArtist(page.artist)
                    })
                }
                val menuStarred = if (page.isAlbum && onToggleSaveAlbum != null) isAlbumSaved else subscribed
                add(
                    ContextMenuAction(
                        label = if (page.isAlbum) {
                            if (menuStarred) "Remove from Albums" else "Save to Albums"
                        } else {
                            if (menuStarred) "Subscribed" else "Subscribe"
                        },
                        icon = if (menuStarred) Icons.Rounded.Star else Icons.Rounded.StarBorder
                    ) {
                        if (page.isAlbum && onToggleSaveAlbum != null) {
                            onToggleSaveAlbum()
                        } else {
                            subscribed = !subscribed
                        }
                    }
                )
                if (page.isEditable && onRenamePlaylist != null) {
                    add(ContextMenuAction("Rename playlist", Icons.Rounded.Edit, dividerBefore = true) {
                        renameDraft = page.title
                        showRenameDialog = true
                    })
                }
                if (page.isEditable && !page.isAlbum && onEnableCollaboration != null) {
                    add(
                        ContextMenuAction(
                            label = if (page.isCollaborative) "Collaboration active" else "Collaborate",
                            icon = Icons.Rounded.GroupAdd
                        ) {
                            collabError = null
                            showCollabDialog = true
                        }
                    )
                }
                if ((page.isEditable || page.browseId.startsWith("spotify_pl_")) && onDeletePlaylist != null) {
                    add(ContextMenuAction("Delete playlist", Icons.Rounded.DeleteOutline, isDestructive = true) {
                        showDeleteYtConfirm = true
                    })
                }
                add(ContextMenuAction("Share", Icons.Rounded.Share, dividerBefore = !page.isEditable) {
                    val url = "https://music.youtube.com/playlist?list=${page.browseId.removePrefix("VL")}"
                    onShareUrl(page.title, url)
                })
            }
        )

        menuTrack?.let { track ->
            val trackIdx = page.tracks.indexOfFirst { it === track || (it.id == track.id && it.setVideoId == track.setVideoId) }
            NivakContextMenu(
                expanded = true,
                onDismiss = { menuTrack = null },
                anchorInRoot = menuTrackAnchor,
                title = track.title,
                actions = buildList {
                    add(ContextMenuAction("Play next", Icons.AutoMirrored.Rounded.PlaylistPlay) { onPlayNext(track) })
                    add(ContextMenuAction("Add to queue", Icons.AutoMirrored.Rounded.QueueMusic) { onAddToQueue(track) })
                    add(ContextMenuAction("Add to playlist", Icons.AutoMirrored.Rounded.PlaylistAdd, dividerBefore = true) { onAddToPlaylist(track) })
                    add(ContextMenuAction("Like", Icons.Rounded.FavoriteBorder) { onLikeTrack(track) })
                    add(ContextMenuAction("View artist", Icons.Rounded.Person) { onOpenArtist(track.artist) })
                    val albumTitle = track.album.ifBlank { if (page.isAlbum) page.title else "" }
                    if (albumTitle.isNotBlank()) {
                        add(ContextMenuAction("View album", Icons.Rounded.Album) { onOpenAlbum(albumTitle, track.artist) })
                    }
                    if (page.isEditable && sortOrder == OnlineSortOrder.DEFAULT && searchQuery.isBlank() && onMoveTrack != null && trackIdx >= 0) {
                        if (trackIdx > 0) {
                            add(ContextMenuAction("Move up", Icons.Rounded.KeyboardArrowUp, dividerBefore = true) {
                                onMoveTrack(trackIdx, trackIdx - 1)
                            })
                        }
                        if (trackIdx < page.tracks.lastIndex) {
                            add(ContextMenuAction("Move down", Icons.Rounded.KeyboardArrowDown) {
                                onMoveTrack(trackIdx, trackIdx + 1)
                            })
                        }
                    }
                    if (page.isEditable && onRemoveTrack != null) {
                        add(ContextMenuAction("Remove from playlist", Icons.Rounded.DeleteOutline, isDestructive = true) {
                            onRemoveTrack(track)
                        })
                    }
                    if (isImportedSpotifyPlaylist && onSearchFixMatch != null && onApplyFixMatch != null) {
                        add(ContextMenuAction("Fix match", Icons.Rounded.FindReplace, dividerBefore = true) {
                            fixMatchTarget = track
                        })
                    }
                    add(ContextMenuAction("Download", Icons.Rounded.Download, dividerBefore = true) { onDownloadTrack(track) })
                    add(ContextMenuAction("Share", Icons.Rounded.Share) {
                        onShareUrl(track.title, "https://music.youtube.com/watch?v=${track.id}")
                    })
                }
            )
        }

        if (showRenameDialog && onRenamePlaylist != null) {
            val tokens = NivakThemeTokens.colors
            AlertDialog(
                onDismissRequest = { showRenameDialog = false },
                containerColor = tokens.dialogBg,
                title = { Text("Rename YT Music playlist", color = tokens.textPrimary) },
                text = {
                    OutlinedTextField(
                        value = renameDraft,
                        onValueChange = { renameDraft = it },
                        singleLine = true,
                        label = { Text("Playlist name") },
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            onRenamePlaylist(renameDraft.trim())
                            showRenameDialog = false
                        },
                        enabled = renameDraft.isNotBlank()
                    ) { Text("Save") }
                },
                dismissButton = {
                    TextButton(onClick = { showRenameDialog = false }) { Text("Cancel") }
                }
            )
        }

        if (showDeleteYtConfirm && onDeletePlaylist != null) {
            val tokens = NivakThemeTokens.colors
            AlertDialog(
                onDismissRequest = { showDeleteYtConfirm = false },
                containerColor = tokens.dialogBg,
                title = { Text("Delete \"${page.title}\"?", color = tokens.textPrimary) },
                text = {
                    Text(
                        text = if (page.browseId.startsWith("spotify_pl_")) {
                            "Remove \"${page.title}\" from your library?"
                        } else {
                            "This will permanently delete the playlist from your YouTube Music account."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textMuted
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        showDeleteYtConfirm = false
                        onDeletePlaylist()
                    }) {
                        Text("Delete", color = Color(0xFFFF5A5F), fontWeight = FontWeight.SemiBold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showDeleteYtConfirm = false }) { Text("Cancel") }
                }
            )
        }

        fixMatchTarget?.let { targetTrack ->
            if (onSearchFixMatch != null && onApplyFixMatch != null) {
                FixMatchDialog(
                    initialTitle = targetTrack.title,
                    initialArtist = targetTrack.artist,
                    onSearchCandidates = onSearchFixMatch,
                    onSelectCandidate = { replacement ->
                        onApplyFixMatch(targetTrack, replacement)
                        fixMatchTarget = null
                    },
                    onDismiss = { fixMatchTarget = null }
                )
            }
        }

        if (showCollabDialog && onEnableCollaboration != null) {
            val tokens = NivakThemeTokens.colors
            AlertDialog(
                onDismissRequest = { if (!collabBusy) showCollabDialog = false },
                containerColor = tokens.dialogBg,
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.GroupAdd, contentDescription = null, tint = tokens.accent, modifier = Modifier.size(22.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Collaborative Playlist", color = tokens.textPrimary)
                    }
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = if (page.isCollaborative) {
                                page.collaboratorsText?.takeIf { it.isNotBlank() }
                                    ?: "Anyone with the invite link can add songs to \"${page.title}\"."
                            } else {
                                "Turn on collaboration to generate a YouTube Music invite link so friends can add tracks together. Private playlists switch to Unlisted automatically."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.textSecondary
                        )
                        if (!collabInviteUrl.isNullOrBlank()) {
                            Text(
                                text = collabInviteUrl!!,
                                style = MaterialTheme.typography.labelMedium,
                                color = tokens.accent
                            )
                        }
                        if (!collabError.isNullOrBlank()) {
                            Text(
                                text = collabError!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFFF6B6B)
                            )
                        }
                    }
                },
                confirmButton = {
                    Button(
                        enabled = !collabBusy,
                        onClick = {
                            collabBusy = true
                            collabError = null
                            collabScope.launch {
                                val res = onEnableCollaboration()
                                collabBusy = false
                                if (res.success && !res.inviteUrl.isNullOrBlank()) {
                                    collabInviteUrl = res.inviteUrl
                                    runCatching {
                                        val cm = collabCtx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                                        cm?.setPrimaryClip(android.content.ClipData.newPlainText("Collaborative playlist link", res.inviteUrl))
                                    }
                                    onShareUrl("${page.title} (Collaborate)", res.inviteUrl)
                                } else {
                                    collabError = res.errorMessage ?: "Could not create invite link."
                                }
                            }
                        }
                    ) {
                        Text(if (collabBusy) "Working…" else "Share Invite Link")
                    }
                },
                dismissButton = {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (page.isCollaborative && onDisableCollaboration != null) {
                            TextButton(
                                enabled = !collabBusy,
                                onClick = {
                                    collabBusy = true
                                    collabScope.launch {
                                        val ok = onDisableCollaboration()
                                        collabBusy = false
                                        if (ok) {
                                            collabInviteUrl = null
                                            showCollabDialog = false
                                        } else {
                                            collabError = "Could not turn off collaboration."
                                        }
                                    }
                                }
                            ) {
                                Text("Close access", color = Color(0xFFFF6B6B))
                            }
                        }
                        TextButton(enabled = !collabBusy, onClick = { showCollabDialog = false }) {
                            Text("Done")
                        }
                    }
                }
            )
        }
    }
}

/**
 * Shared overlay dialog allowing users to pick the right YouTube Music match for any
 * Spotify-imported song (used from both online YT playlists and offline imported playlists).
 */
@Composable
fun FixMatchDialog(
    initialTitle: String,
    initialArtist: String,
    onSearchCandidates: suspend (String) -> List<YtMusicItem>,
    onSelectCandidate: (YtMusicItem) -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = NivakThemeTokens.colors
    var query by remember(initialTitle, initialArtist) {
        mutableStateOf(listOf(initialTitle, initialArtist).filter { it.isNotBlank() }.joinToString(" "))
    }
    var candidates by remember { mutableStateOf<List<YtMusicItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    var searchNonce by remember { mutableStateOf(0) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(query, searchNonce) {
        if (query.isBlank()) {
            candidates = emptyList()
            isLoading = false
            return@LaunchedEffect
        }
        isLoading = true
        candidates = onSearchCandidates(query)
        isLoading = false
    }

    GlassOverlayCard(
        title = "Fix match",
        subtitle = "$initialTitle — $initialArtist",
        centeredHeader = true,
        showCloseButton = false,
        maxHeight = 560.dp,
        onDismiss = onDismiss
    ) { dismissAnimated ->
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                label = { Text("Search YouTube Music") },
                trailingIcon = {
                    IconButton(onClick = { scope.launch { searchNonce++ } }) {
                        Icon(Icons.Rounded.Search, contentDescription = "Search", tint = tokens.accent)
                    }
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = tokens.accent,
                    unfocusedBorderColor = tokens.divider,
                    focusedTextColor = tokens.textPrimary,
                    unfocusedTextColor = tokens.textPrimary
                ),
                modifier = Modifier.fillMaxWidth()
            )

            if (isLoading) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    horizontalArrangement = Arrangement.Center
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp, color = tokens.accent)
                }
            } else if (candidates.isEmpty()) {
                Text(
                    text = "No candidates found. Try editing the search query.",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textMuted,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(candidates, key = { it.id }) { cand ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(tokens.surfaceElevated)
                                .pressableScale(0.98f)
                                .clickable {
                                    onSelectCandidate(cand)
                                    dismissAnimated()
                                }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            AlbumArt(
                                artworkUri = cand.artworkUrl,
                                seed = "${cand.title}-${cand.artist}",
                                shape = RoundedCornerShape(8.dp),
                                maxSizePx = 144,
                                modifier = Modifier.size(44.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = cand.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = tokens.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = buildString {
                                        append(cand.artist)
                                        if (cand.durationSec > 0) {
                                            append(" • ${FormatUtils.formatDuration(cand.durationSec * 1000L)}")
                                        }
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = tokens.textMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = "Use",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = tokens.accent
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = { dismissAnimated() }) {
                    Text("Cancel", color = tokens.textMuted)
                }
            }
        }
    }
}

/**
 * Full-screen blended Artist page matching the user's 4 reference screenshots (`Daft Punk` & `Nanku`):
 *  - Full-bleed artist hero image smoothly melting directly into a **solid extracted dominant color**
 *    that continues seamlessly down the entire page behind Top songs, Albums, Singles & EPs, and About
 *  - Artwork-matched accent circular Play button (e.g. bright pastel cyan for Nanku, crisp white for neutral)
 *  - Frosted glass Featured Latest Release card (`Recent Album` / `Recent Single` + `+` button)
 *  - Top songs (4-row horizontal track columns)
 *  - Albums, Singles & EPs, Featured on, Playlists, Fans might also like (with `Show all`)
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun OnlineArtistPageScreen(
    page: YtMusicArtistPage,
    isLoading: Boolean,
    userAvatarUrl: String? = null,
    onBack: () -> Unit,
    onPlayTrack: (YtMusicItem, List<YtMusicItem>) -> Unit,
    onShufflePlay: (List<YtMusicItem>) -> Unit,
    onPlayNext: (YtMusicItem) -> Unit,
    onAddToQueue: (YtMusicItem) -> Unit,
    onDownloadTrack: (YtMusicItem) -> Unit,
    onOpenItem: (YtMusicItem) -> Unit,
    onOpenArtist: (String) -> Unit = {},
    onOpenAlbum: (String, String) -> Unit = { _, _ -> },
    onShowAllShelf: (YtMusicArtistShelf) -> Unit = {},
    onShareUrl: (String, String) -> Unit,
    onLikeTrack: (YtMusicItem) -> Unit,
    onAddToPlaylist: (YtMusicItem) -> Unit = onLikeTrack,
    onToggleSubscribe: (YtMusicArtistPage) -> Unit = {},
    animatedArtistCanvasEnabled: Boolean = true,
    animatedArtworkOnMobileData: Boolean = false,
    modifier: Modifier = Modifier,
    sharedCoverKey: String? = null
) {
    BackHandler { onBack() }
    var videoBgColor by remember(page.name) { mutableStateOf<Color?>(null) }
    var artistLogoUrl by remember(page.name) { mutableStateOf<String?>(null) }
    val palette = rememberExtractedPageColors(
        imageUrl = page.bannerUrl,
        fallbackBg = Color(0xFF1E1C19),
        overrideBgColor = videoBgColor
    )
    val listState = rememberLazyListState()
    val isHeroVisible by remember {
        derivedStateOf { listState.firstVisibleItemIndex == 0 }
    }
    val isScrolled by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 220 }
    }
    val topBarBgAlpha by animateFloatAsState(if (isScrolled) 0.90f else 0f, tween(220), label = "art_bar_alpha")

    var showArtistMenu by remember { mutableStateOf(false) }
    var artistMenuAnchor by remember { mutableStateOf<Offset?>(null) }
    var menuTrack by remember { mutableStateOf<YtMusicItem?>(null) }
    var menuTrackAnchor by remember { mutableStateOf<Offset?>(null) }

    val featuredRelease = remember(page.shelves) {
        val preferredShelf = page.shelves.firstOrNull {
            it.title.contains("album", true) || it.title.contains("single", true)
        } ?: page.shelves.firstOrNull { !it.isSongList }
        val first = preferredShelf?.items?.firstOrNull()
        if (first != null) {
            val isSingle = preferredShelf.title.contains("single", true) ||
                first.subtitle.contains("single", true)
            first to (if (isSingle) "Recent Single" else "Recent Album")
        } else null
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(palette.dominantBg)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 148.dp)
        ) {
            item(key = "artist_hero") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(390.dp)
                        .clipToBounds()
                ) {
                    if (!page.bannerUrl.isNullOrBlank()) {
                        val bannerCtx = LocalContext.current
                        val bannerReq = remember(page.bannerUrl) {
                            ImageRequest.Builder(bannerCtx)
                                .data(page.bannerUrl)
                                .size(960)
                                .precision(Precision.INEXACT)
                                .build()
                        }
                        AsyncImage(
                            model = bannerReq,
                            contentDescription = page.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(modifier = Modifier.fillMaxSize().background(palette.dominantHighlight))
                    }
                    AnimatedArtistHeaderVideo(
                        artistName = page.name,
                        enabled = animatedArtistCanvasEnabled,
                        allowMobileData = animatedArtworkOnMobileData,
                        isHeroVisible = isHeroVisible,
                        onLogoResolved = { artistLogoUrl = it },
                        onVideoColorExtracted = { videoBgColor = it },
                        modifier = Modifier.fillMaxSize()
                    )
                    // Melt seamlessly from the artist video/photo directly into solid dominantBg
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colorStops = arrayOf(
                                        0.0f to Color.Black.copy(alpha = 0.24f),
                                        0.30f to Color.Transparent,
                                        0.52f to palette.dominantBg.copy(alpha = 0.44f),
                                        0.74f to palette.dominantBg.copy(alpha = 0.84f),
                                        0.90f to palette.dominantBg.copy(alpha = 0.98f),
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
                        ArtistHeroTitleOrLogo(
                            artistName = page.name,
                            logoUrl = artistLogoUrl
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(18.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.14f))
                                    .border(0.75.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                                    .expressivePopWiggle(enabled = page.topSongs.isNotEmpty())
                                    .clickable(enabled = page.topSongs.isNotEmpty()) { onShufflePlay(page.topSongs) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.Shuffle, contentDescription = "Shuffle", tint = Color.White, modifier = Modifier.size(21.dp))
                            }
                            Box(
                                modifier = Modifier
                                    .size(62.dp)
                                    .clip(CircleShape)
                                    .background(palette.playAccent)
                                    .expressivePopWiggle(enabled = page.topSongs.isNotEmpty())
                                    .clickable(enabled = page.topSongs.isNotEmpty()) {
                                        onPlayTrack(page.topSongs.first(), page.topSongs)
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = "Play", tint = palette.playIconInk, modifier = Modifier.size(32.dp))
                            }
                            val subscribed = page.isSubscribed
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.14f))
                                    .border(0.75.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                                    .expressivePopWiggle()
                                    .clickable { onToggleSubscribe(page) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    if (subscribed) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                    contentDescription = "Subscribe",
                                    tint = if (subscribed) Color(0xFFFFD54F) else Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Featured Latest Release card (e.g. "Single • 2024 / Veridis Quo / Recent Single (+)")
            if (!isLoading && featuredRelease != null) {
                val (releaseItem, badgeLabel) = featuredRelease
                item(key = "featured_release") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 10.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color.White.copy(alpha = 0.08f))
                            .border(0.75.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(20.dp))
                            .pressableScale(0.97f)
                            .clickable { onOpenItem(releaseItem) }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AlbumArt(
                            artworkUri = releaseItem.artworkUrl,
                            seed = releaseItem.title,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.size(72.dp)
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            if (releaseItem.subtitle.isNotBlank()) {
                                Text(
                                    text = releaseItem.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.72f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = releaseItem.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = badgeLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.65f)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.12f))
                                .border(0.75.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                                .clickable { onOpenItem(releaseItem) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "Open release", tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(19.dp))
                        }
                    }
                }
            }

            if (isLoading) {
                item(key = "loading") {
                    Box(modifier = Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = Color.White)
                    }
                }
            } else {
                // Top songs — horizontal 4-row track columns
                if (page.topSongs.isNotEmpty()) {
                    item(key = "top_songs_hdr") {
                        Text(
                            text = "Top songs",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 10.dp)
                        )
                    }
                    val cols = page.topSongs.chunked(4)
                    item(key = "top_songs_cols") {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            items(cols.size, key = { ci -> "ar_col_$ci" }) { ci ->
                                Column(
                                    modifier = Modifier.width(304.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    cols[ci].forEach { song ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .combinedClickable(
                                                    onClick = { onPlayTrack(song, page.topSongs) },
                                                    onLongClick = { menuTrack = song }
                                                )
                                                .padding(vertical = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            AlbumArt(artworkUri = song.artworkUrl, seed = song.title, shape = RoundedCornerShape(9.dp), modifier = Modifier.size(50.dp))
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(song.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text(song.artist.ifBlank { page.name }, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.70f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                            var rowAnchor by remember { mutableStateOf<Offset?>(null) }
                                            IconButton(
                                                onClick = { menuTrackAnchor = rowAnchor; menuTrack = song },
                                                modifier = Modifier
                                                    .size(34.dp)
                                                    .onGloballyPositioned { rowAnchor = it.boundsInRoot().center }
                                            ) {
                                                Icon(Icons.Rounded.MoreVert, contentDescription = "More", tint = Color.White.copy(alpha = 0.72f), modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Albums, Singles & EPs, Featured on, Playlists, Fans might also like
                page.shelves.forEachIndexed { idx, shelf ->
                    item(key = "as_hdr_$idx") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 20.dp, end = 20.dp, top = 26.dp, bottom = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = shelf.title,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            if (shelf.items.size > 3 || !shelf.browseId.isNullOrBlank()) {
                                Text(
                                    text = "Show all",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.playAccent,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { onShowAllShelf(shelf) }
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    item(key = "as_row_$idx") {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(shelf.items, key = { "asi_${idx}_${it.id}" }) { item ->
                                Column(
                                    modifier = Modifier
                                        .width(142.dp)
                                        .pressableScale(0.94f)
                                        .clickable { onOpenItem(item) }
                                ) {
                                    AlbumArt(
                                        artworkUri = item.artworkUrl,
                                        seed = item.title,
                                        shape = if (item.kind == YtMusicItemKind.ARTIST) CircleShape else RoundedCornerShape(14.dp),
                                        modifier = Modifier.fillMaxWidth().aspectRatio(1f)
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(item.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(item.subtitle.ifBlank { item.artist }, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.68f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }

                // About the artist
                if (page.description.isNotBlank() || page.subscribers.isNotBlank() || page.monthlyListeners.isNotBlank()) {
                    item(key = "about_artist") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 26.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("About the artist", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Color.White)
                            if (page.description.isNotBlank()) {
                                Text(
                                    text = page.description,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White.copy(alpha = 0.80f),
                                    maxLines = 4,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (page.subscribers.isNotBlank()) {
                                    Text(
                                        text = page.subscribers,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(Color.White.copy(alpha = 0.14f))
                                            .padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                                if (page.monthlyListeners.isNotBlank()) {
                                    Text(
                                        text = page.monthlyListeners,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(Color.White.copy(alpha = 0.14f))
                                            .padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Top floating / sticky frosted bar: Back | [Share | Avatar]
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.dominantBg.copy(alpha = topBarBgAlpha))
        ) {
            Column(modifier = Modifier.fillMaxWidth().stableStatusBarsPadding()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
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
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color.White.copy(alpha = 0.14f))
                            .border(0.75.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(999.dp))
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .pressableScale(0.88f)
                                .clickable {
                                    onShareUrl(page.name, "https://music.youtube.com/channel/${page.browseId}")
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = "Share artist", tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .onGloballyPositioned { artistMenuAnchor = it.boundsInRoot().center }
                                .clip(CircleShape)
                                .pressableScale(0.88f)
                                .clickable { showArtistMenu = true },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = "Artist options", tint = Color.White, modifier = Modifier.size(19.dp))
                        }
                        if (!userAvatarUrl.isNullOrBlank()) {
                            AlbumArt(
                                artworkUri = userAvatarUrl,
                                seed = "YT",
                                shape = CircleShape,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                    }
                }
                if (isScrolled) {
                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                }
            }
        }

        NivakContextMenu(
            expanded = showArtistMenu,
            onDismiss = { showArtistMenu = false },
            anchorInRoot = artistMenuAnchor,
            title = page.name,
            actions = buildList {
                if (page.topSongs.isNotEmpty()) {
                    add(ContextMenuAction("Play top songs", Icons.Rounded.PlayArrow) {
                        onPlayTrack(page.topSongs.first(), page.topSongs)
                    })
                    add(ContextMenuAction("Shuffle top songs", Icons.Rounded.Shuffle) {
                        onShufflePlay(page.topSongs)
                    })
                }
                val subscribed = page.isSubscribed
                add(ContextMenuAction(if (subscribed) "Subscribed" else "Subscribe", if (subscribed) Icons.Rounded.Star else Icons.Rounded.StarBorder, dividerBefore = page.topSongs.isNotEmpty()) {
                    onToggleSubscribe(page)
                })
                add(ContextMenuAction("Share artist", Icons.Rounded.Share) {
                    onShareUrl(page.name, "https://music.youtube.com/channel/${page.browseId}")
                })
            }
        )

        menuTrack?.let { track ->
            NivakContextMenu(
                expanded = true,
                onDismiss = { menuTrack = null },
                anchorInRoot = menuTrackAnchor,
                title = track.title,
                actions = buildList {
                    add(ContextMenuAction("Play next", Icons.AutoMirrored.Rounded.PlaylistPlay) { onPlayNext(track) })
                    add(ContextMenuAction("Add to queue", Icons.AutoMirrored.Rounded.QueueMusic) { onAddToQueue(track) })
                    add(ContextMenuAction("Add to playlist", Icons.AutoMirrored.Rounded.PlaylistAdd, dividerBefore = true) { onAddToPlaylist(track) })
                    add(ContextMenuAction("Like", Icons.Rounded.FavoriteBorder) { onLikeTrack(track) })
                    add(ContextMenuAction("View artist", Icons.Rounded.Person) { onOpenArtist(track.artist.ifBlank { page.name }) })
                    if (track.album.isNotBlank()) {
                        add(ContextMenuAction("View album", Icons.Rounded.Album) { onOpenAlbum(track.album, track.artist.ifBlank { page.name }) })
                    }
                    add(ContextMenuAction("Download", Icons.Rounded.Download, dividerBefore = true) { onDownloadTrack(track) })
                    add(ContextMenuAction("Share", Icons.Rounded.Share) {
                        onShareUrl(track.title, "https://music.youtube.com/watch?v=${track.id}")
                    })
                }
            )
        }
    }
}

private enum class ShelfDetailSort(val label: String) {
    DEFAULT("Default order"),
    ALPHABETICAL("Name (A–Z)")
}

@OptIn(ExperimentalSharedTransitionApi::class)
private val ShelfFlowBoundsTransform = BoundsTransform { _, _ ->
    spring(
        dampingRatio = 0.84f,
        stiffness = 340f
    )
}

/**
 * Expanded "Show all / Show more" page for any Artist shelf (Albums, Singles & EPs, Featured on,
 * Playlists, Similar Artists) featuring live search, sort, and an animated Grid ↔ Stacked list switch.
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalSharedTransitionApi::class)
@Composable
fun OnlineShelfDetailScreen(
    page: AddonViewModel.OnlineOverlayPage.ShelfDetail,
    onBack: () -> Unit,
    onOpenItem: (YtMusicItem) -> Unit,
    onPlayTrack: (YtMusicItem, List<YtMusicItem>) -> Unit,
    onPlayNext: (YtMusicItem) -> Unit,
    onAddToQueue: (YtMusicItem) -> Unit,
    onDownloadTrack: (YtMusicItem) -> Unit,
    onLikeTrack: (YtMusicItem) -> Unit,
    onAddToPlaylist: (YtMusicItem) -> Unit,
    onOpenArtist: (String) -> Unit = {},
    onOpenAlbum: (String, String) -> Unit = { _, _ -> },
    onShareUrl: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }
    val palette = rememberExtractedPageColors(
        imageUrl = page.accentArtworkUrl ?: page.items.firstOrNull()?.artworkUrl,
        fallbackBg = Color(0xFF1A191C)
    )
    var searchQuery by remember(page.id) { mutableStateOf("") }
    var isGridView by remember(page.id) { mutableStateOf(true) }
    var sortOrder by remember(page.id) { mutableStateOf(ShelfDetailSort.DEFAULT) }
    var showSortMenu by remember { mutableStateOf(false) }
    var sortAnchor by remember { mutableStateOf<Offset?>(null) }
    var menuItem by remember { mutableStateOf<YtMusicItem?>(null) }
    var menuAnchor by remember { mutableStateOf<Offset?>(null) }

    val displayedItems = remember(page.items, searchQuery, sortOrder) {
        val q = searchQuery.trim().lowercase()
        val filtered = if (q.isBlank()) page.items else page.items.filter {
            it.title.lowercase().contains(q) ||
                it.artist.lowercase().contains(q) ||
                it.subtitle.lowercase().contains(q)
        }
        when (sortOrder) {
            ShelfDetailSort.DEFAULT -> filtered
            ShelfDetailSort.ALPHABETICAL -> filtered.sortedBy { it.title.lowercase() }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(palette.dominantHighlight, palette.dominantBg, Color(0xFF0E0E12))
                )
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .stableStatusBarsPadding()
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
                }
                Spacer(modifier = Modifier.width(4.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = page.title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (page.artistName.isNotBlank()) {
                        Text(
                            text = page.artistName,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.72f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Live search box
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.White.copy(alpha = 0.09f))
                    .border(0.75.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Search, contentDescription = null, tint = Color.White.copy(alpha = 0.65f), modifier = Modifier.size(19.dp))
                Spacer(modifier = Modifier.width(10.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (searchQuery.isEmpty()) {
                        Text(
                            text = "Search in ${page.title}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.55f)
                        )
                    }
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = Color.White),
                        cursorBrush = SolidColor(palette.playAccent),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (searchQuery.isNotEmpty()) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "Clear",
                        tint = Color.White.copy(alpha = 0.72f),
                        modifier = Modifier
                            .size(18.dp)
                            .clickable { searchQuery = "" }
                    )
                }
            }

            // Sort + Count + Grid/Stacked switch
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .onGloballyPositioned { sortAnchor = it.boundsInRoot().center }
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { showSortMenu = true }
                        .padding(vertical = 4.dp, horizontal = 2.dp)
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.Sort,
                        contentDescription = "Sort",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = sortOrder.label,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = if (displayedItems.size == 1) "1 item" else "${displayedItems.size} items",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.65f)
                    )
                }

                IconButton(
                    onClick = { isGridView = !isGridView },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = if (isGridView) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.GridView,
                        contentDescription = if (isGridView) "Switch to stacked list view" else "Switch to grid view",
                        tint = Color.White,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }

            SharedTransitionLayout(modifier = Modifier.weight(1f).fillMaxWidth()) {
                AnimatedContent(
                    targetState = isGridView,
                    transitionSpec = {
                        fadeIn(tween(240, easing = NivakMotion.FluidEasing)) togetherWith
                            fadeOut(tween(190, easing = NivakMotion.FluidEasing))
                    },
                    label = "online_shelf_layout_morph",
                    modifier = Modifier.fillMaxSize()
                ) { showGrid ->
                    if (!showGrid) {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 156.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            itemsIndexed(displayedItems, key = { idx, it -> "s_l_${idx}_${it.kind}_${it.id}_${it.browseId}" }) { idx, item ->
                                val stableKey = "${idx}_${item.kind}_${item.id}_${item.browseId}"
                                val artShape = if (item.kind == YtMusicItemKind.ARTIST) CircleShape else RoundedCornerShape(12.dp)
                                var rowAnchor by remember { mutableStateOf<Offset?>(null) }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .pressableScale(0.97f)
                                        .combinedClickable(
                                            onClick = {
                                                if (item.kind == YtMusicItemKind.SONG) {
                                                    onPlayTrack(item, displayedItems)
                                                } else {
                                                    onOpenItem(item)
                                                }
                                            },
                                            onLongClick = { menuItem = item }
                                        )
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AlbumArt(
                                        artworkUri = item.artworkUrl,
                                        seed = item.title,
                                        shape = artShape,
                                        modifier = Modifier
                                            .size(56.dp)
                                            .sharedElement(
                                                sharedContentState = rememberSharedContentState(key = "shelf_art_$stableKey"),
                                                animatedVisibilityScope = this@AnimatedContent,
                                                boundsTransform = ShelfFlowBoundsTransform
                                            )
                                    )
                                    Spacer(modifier = Modifier.width(14.dp))
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .sharedBounds(
                                                sharedContentState = rememberSharedContentState(key = "shelf_txt_$stableKey"),
                                                animatedVisibilityScope = this@AnimatedContent,
                                                boundsTransform = ShelfFlowBoundsTransform,
                                                resizeMode = SharedTransitionScope.ResizeMode.ScaleToBounds()
                                            )
                                    ) {
                                        Text(
                                            text = item.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = item.subtitle.ifBlank { item.artist.ifBlank { page.artistName } },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color.White.copy(alpha = 0.68f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(
                                        onClick = { menuAnchor = rowAnchor; menuItem = item },
                                        modifier = Modifier
                                            .size(34.dp)
                                            .onGloballyPositioned { rowAnchor = it.boundsInRoot().center }
                                    ) {
                                        Icon(Icons.Rounded.MoreVert, contentDescription = "More", tint = Color.White.copy(alpha = 0.72f), modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(2),
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 156.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            gridItemsIndexed(
                                items = displayedItems,
                                key = { idx, it -> "s_g_${idx}_${it.kind}_${it.id}_${it.browseId}" }
                            ) { idx, item ->
                                val stableKey = "${idx}_${item.kind}_${item.id}_${item.browseId}"
                                val artShape = if (item.kind == YtMusicItemKind.ARTIST) CircleShape else RoundedCornerShape(14.dp)
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .pressableScale(0.95f)
                                        .combinedClickable(
                                            onClick = {
                                                if (item.kind == YtMusicItemKind.SONG) {
                                                    onPlayTrack(item, displayedItems)
                                                } else {
                                                    onOpenItem(item)
                                                }
                                            },
                                            onLongClick = { menuItem = item }
                                        )
                                ) {
                                    AlbumArt(
                                        artworkUri = item.artworkUrl,
                                        seed = item.title,
                                        shape = artShape,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(1f)
                                            .sharedElement(
                                                sharedContentState = rememberSharedContentState(key = "shelf_art_$stableKey"),
                                                animatedVisibilityScope = this@AnimatedContent,
                                                boundsTransform = ShelfFlowBoundsTransform
                                            )
                                    )
                                    Spacer(modifier = Modifier.height(7.dp))
                                    Column(
                                        modifier = Modifier.sharedBounds(
                                            sharedContentState = rememberSharedContentState(key = "shelf_txt_$stableKey"),
                                            animatedVisibilityScope = this@AnimatedContent,
                                            boundsTransform = ShelfFlowBoundsTransform,
                                            resizeMode = SharedTransitionScope.ResizeMode.ScaleToBounds()
                                        )
                                    ) {
                                        Text(
                                            text = item.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = item.subtitle.ifBlank { item.artist.ifBlank { page.artistName } },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color.White.copy(alpha = 0.68f),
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
        }

        menuItem?.let { target ->
            NivakContextMenu(
                expanded = true,
                onDismiss = { menuItem = null },
                anchorInRoot = menuAnchor,
                title = target.title,
                actions = buildList {
                    if (target.kind == YtMusicItemKind.SONG) {
                        add(ContextMenuAction("Play now", Icons.Rounded.PlayArrow) {
                            onPlayTrack(target, displayedItems)
                        })
                    } else {
                        add(ContextMenuAction("Open", Icons.Rounded.PlayArrow) {
                            onOpenItem(target)
                        })
                    }
                    if (target.kind == YtMusicItemKind.SONG) {
                        add(ContextMenuAction("Play next", Icons.AutoMirrored.Rounded.PlaylistPlay) { onPlayNext(target) })
                        add(ContextMenuAction("Add to queue", Icons.AutoMirrored.Rounded.QueueMusic) { onAddToQueue(target) })
                        add(ContextMenuAction("Add to playlist", Icons.AutoMirrored.Rounded.PlaylistAdd, dividerBefore = true) { onAddToPlaylist(target) })
                        add(ContextMenuAction("Like", Icons.Rounded.FavoriteBorder) { onLikeTrack(target) })
                        val artName = target.artist.ifBlank { page.artistName }
                        if (artName.isNotBlank()) {
                            add(ContextMenuAction("View artist", Icons.Rounded.Person) { onOpenArtist(artName) })
                        }
                        if (target.album.isNotBlank()) {
                            add(ContextMenuAction("View album", Icons.Rounded.Album) { onOpenAlbum(target.album, artName) })
                        }
                        add(ContextMenuAction("Download", Icons.Rounded.Download, dividerBefore = true) { onDownloadTrack(target) })
                        add(ContextMenuAction("Share", Icons.Rounded.Share) {
                            onShareUrl(target.title, "https://music.youtube.com/watch?v=${target.id}")
                        })
                    } else {
                        val shareUrl = when (target.kind) {
                            YtMusicItemKind.ARTIST -> "https://music.youtube.com/channel/${target.browseId ?: target.id}"
                            else -> "https://music.youtube.com/playlist?list=${(target.browseId ?: target.id).removePrefix("VL")}"
                        }
                        add(ContextMenuAction("Share", Icons.Rounded.Share, dividerBefore = true) {
                            onShareUrl(target.title, shareUrl)
                        })
                    }
                }
            )
        }

        if (showSortMenu) {
            GlassOverlayCard(
                title = "Sort by",
                centeredHeader = true,
                showCloseButton = false,
                anchorInRoot = sortAnchor,
                onDismiss = { showSortMenu = false }
            ) { dismissAnimated ->
                Column(modifier = Modifier.fillMaxWidth()) {
                    ShelfDetailSort.entries.forEach { opt ->
                        val isSel = opt == sortOrder
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (isSel) Color.White.copy(alpha = 0.14f) else Color.Transparent)
                                .pressableScale(0.97f)
                                .clickable {
                                    sortOrder = opt
                                    dismissAnimated()
                                }
                                .padding(horizontal = 14.dp, vertical = 13.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = opt.label,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (isSel) Color.White else Color.White.copy(alpha = 0.72f),
                                modifier = Modifier.weight(1f)
                            )
                            if (isSel) {
                                Icon(Icons.Rounded.Check, contentDescription = null, tint = palette.playAccent, modifier = Modifier.size(19.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
