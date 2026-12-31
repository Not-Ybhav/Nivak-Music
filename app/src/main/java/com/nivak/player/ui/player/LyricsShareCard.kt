package com.nivak.player.ui.player

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import androidx.palette.graphics.Palette
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.nivak.player.R
import com.nivak.player.domain.lyrics.LrcParser
import com.nivak.player.domain.model.LyricAlignment
import com.nivak.player.domain.model.LyricLine
import com.nivak.player.domain.model.LyricWord
import com.nivak.player.domain.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.Bidi
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

enum class LyricsShareMediaMode {
    VIDEO,
    IMAGE
}

enum class LyricsShareVideoBackground(val label: String) {
    GRADIENT("Gradient"),
    APPLE("Apple"),
    SPOTIFY("Spotify")
}

@Immutable
data class LyricsShareLine(
    val text: String,
    val subText: String? = null,
    val backgroundText: String? = null,
    val startMs: Long? = null,
    val endMs: Long? = null,
    val words: List<LyricWord> = emptyList(),
    val syllables: List<LyricWord> = emptyList(),
    val alignment: LyricAlignment = LyricAlignment.LEFT,
    val isGap: Boolean = false
)

@Immutable
data class LyricsShareRequest(
    val song: Song,
    val lines: List<LyricsShareLine>,
    val paletteColors: List<androidx.compose.ui.graphics.Color>,
    val solidCoverColorInt: Int
)

internal fun buildLyricsShareLines(
    syncedLines: List<LyricLine>,
    selectedIndices: Set<Int>,
    plainLines: List<String> = emptyList(),
    songDurationMs: Long = 0L
): List<LyricsShareLine> {
    if (selectedIndices.isEmpty()) return emptyList()

    if (syncedLines.isNotEmpty()) {
        val sorted = selectedIndices
            .filter { it in syncedLines.indices && !syncedLines[it].isGap && syncedLines[it].text.isNotBlank() }
            .sorted()
        if (sorted.isEmpty()) return emptyList()

        val out = mutableListOf<LyricsShareLine>()
        var prevIndex: Int? = null
        var prevEndMs: Long? = null

        for (listPos in sorted.indices) {
            val idx = sorted[listPos]
            val line = syncedLines[idx]
            val start = line.timestampMs
            val nextNonGapIdx = ((idx + 1) until syncedLines.size)
                .firstOrNull { !syncedLines[it].isGap && syncedLines[it].text.isNotBlank() && syncedLines[it].timestampMs > start }
            val nextNonGapStart = nextNonGapIdx?.let { syncedLines[it].timestampMs }
            val nextSelectedIdx = sorted.getOrNull(listPos + 1)
            val isContiguousWithNextSelected = nextSelectedIdx != null &&
                ((idx + 1) until nextSelectedIdx).none {
                    !syncedLines[it].isGap && syncedLines[it].text.isNotBlank()
                }
            // Keep uninterrupted audio (including inter-line breaths/instrumentals) across consecutive selected lines!
            val fallbackEnd = when {
                isContiguousWithNextSelected && nextNonGapStart != null -> nextNonGapStart
                else -> line.sungUntilMs?.takeIf { it > start }
                    ?: nextNonGapStart
                    ?: songDurationMs.takeIf { it > start }
                    ?: (start + 4_200L)
            }
            val end = fallbackEnd.coerceAtLeast(start + 400L)

            val prev = prevIndex
            val pEnd = prevEndMs
            if (prev != null && pEnd != null) {
                val hasSkippedSung = ((prev + 1) until idx).any {
                    !syncedLines[it].isGap && syncedLines[it].text.isNotBlank()
                }
                if (hasSkippedSung) {
                    out += LyricsShareLine(
                        text = "(...)",
                        startMs = pEnd,
                        endMs = start.coerceAtLeast(pEnd + 300L),
                        isGap = true
                    )
                }
            }

            val wordTokens = when {
                line.syllables.isNotEmpty() -> line.syllables
                line.words.isNotEmpty() -> line.words
                else -> LrcParser.effectiveWordsForLine(line, end)
            }

            out += LyricsShareLine(
                text = line.text,
                subText = line.translation?.takeIf { it.isNotBlank() },
                backgroundText = line.backgroundText?.takeIf { it.isNotBlank() },
                startMs = start,
                endMs = end,
                words = line.words,
                syllables = wordTokens,
                alignment = line.alignment,
                isGap = false
            )
            prevIndex = idx
            prevEndMs = end
        }
        return out
    }

    if (plainLines.isEmpty()) return emptyList()
    val sortedPlain = selectedIndices
        .filter { it in plainLines.indices && plainLines[it].isNotBlank() }
        .sorted()
    val out = mutableListOf<LyricsShareLine>()
    var prev: Int? = null
    for (idx in sortedPlain) {
        if (prev != null && idx > prev + 1) {
            out += LyricsShareLine(text = "(...)", isGap = true)
        }
        out += LyricsShareLine(text = plainLines[idx].trim())
        prev = idx
    }
    return out
}

internal suspend fun loadCoverBitmapForShare(context: Context, artworkUri: String?): Bitmap? {
    if (artworkUri.isNullOrBlank()) return null
    return withContext(Dispatchers.IO) {
        runCatching {
            val req = ImageRequest.Builder(context)
                .data(artworkUri)
                .allowHardware(false)
                .size(900)
                .build()
            val result = context.imageLoader.execute(req) as? SuccessResult ?: return@runCatching null
            val drawable = result.drawable
            if (drawable is BitmapDrawable && drawable.bitmap != null && !drawable.bitmap.isRecycled) {
                drawable.bitmap.copy(Bitmap.Config.ARGB_8888, false)
            } else {
                val w = drawable.intrinsicWidth.takeIf { it > 0 } ?: 512
                val h = drawable.intrinsicHeight.takeIf { it > 0 } ?: 512
                Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { bmp ->
                    val c = Canvas(bmp)
                    drawable.setBounds(0, 0, c.width, c.height)
                    drawable.draw(c)
                }
            }
        }.getOrNull()
    }
}

internal fun extractVibrantGradientInts(
    coverBitmap: Bitmap?,
    fallbackPalette: List<androidx.compose.ui.graphics.Color>,
    solidFallback: Int
): IntArray {
    fun boostForGradient(argb: Int, targetMinL: Float, targetMaxL: Float, minSat: Float): Int {
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(argb, hsl)
        hsl[1] = hsl[1].coerceAtLeast(minSat).coerceAtMost(0.88f)
        hsl[2] = hsl[2].coerceIn(targetMinL, targetMaxL)
        return ColorUtils.HSLToColor(hsl)
    }

    val candidates = mutableListOf<Int>()
    if (coverBitmap != null && !coverBitmap.isRecycled) {
        runCatching {
            val pal = Palette.from(coverBitmap).maximumColorCount(16).generate()
            listOfNotNull(
                pal.vibrantSwatch?.rgb,
                pal.lightVibrantSwatch?.rgb,
                pal.dominantSwatch?.rgb,
                pal.darkVibrantSwatch?.rgb,
                pal.mutedSwatch?.rgb,
                pal.darkMutedSwatch?.rgb
            ).forEach { rgb ->
                if (rgb !in candidates) candidates.add(rgb)
            }
        }
    }
    fallbackPalette.forEach { c ->
        val argb = c.toArgb()
        if (argb !in candidates) candidates.add(argb)
    }
    if (candidates.isEmpty()) candidates.add(solidFallback)

    val base = candidates[0]
    val hslBase = FloatArray(3).also { ColorUtils.colorToHSL(base, it) }
    val c0 = boostForGradient(candidates.getOrElse(0) { base }, 0.34f, 0.54f, 0.42f)
    val c1 = boostForGradient(
        candidates.getOrElse(1) {
            ColorUtils.HSLToColor(floatArrayOf((hslBase[0] + 38f) % 360f, maxOf(hslBase[1], 0.48f), 0.42f))
        },
        0.30f, 0.50f, 0.38f
    )
    val c2 = boostForGradient(
        candidates.getOrElse(2) {
            ColorUtils.HSLToColor(floatArrayOf((hslBase[0] + 320f) % 360f, maxOf(hslBase[1], 0.44f), 0.32f))
        },
        0.24f, 0.42f, 0.34f
    )
    val c3 = boostForGradient(candidates.lastOrNull() ?: solidFallback, 0.12f, 0.22f, 0.28f)
    return intArrayOf(c0, c1, c2, c3)
}

internal fun pickSolidCoverColorInt(
    coverBitmap: Bitmap?,
    fallbackPalette: List<androidx.compose.ui.graphics.Color>
): Int {
    val swatchRgb = coverBitmap?.let { bmp ->
        runCatching {
            val pal = Palette.from(bmp).maximumColorCount(16).generate()
            pal.darkVibrantSwatch?.rgb
                ?: pal.vibrantSwatch?.rgb
                ?: pal.dominantSwatch?.rgb
                ?: pal.darkMutedSwatch?.rgb
                ?: pal.mutedSwatch?.rgb
        }.getOrNull()
    }
    val raw = swatchRgb ?: fallbackPalette.firstOrNull()?.toArgb() ?: 0xFF282C3C.toInt()
    return clampCoverSolidColorRgb(raw)
}

private fun clampCoverSolidColorRgb(argb: Int): Int {
    val rf = ((argb ushr 16) and 0xFF) / 255f
    val gf = ((argb ushr 8) and 0xFF) / 255f
    val bf = (argb and 0xFF) / 255f
    val maxC = maxOf(rf, gf, bf)
    val minC = minOf(rf, gf, bf)
    val delta = maxC - minC

    var l = (maxC + minC) * 0.5f
    var s = if (delta == 0f) 0f else delta / (1f - abs(2f * l - 1f)).coerceAtLeast(1e-5f)
    val h = when {
        delta == 0f -> 0f
        maxC == rf -> ((gf - bf) / delta) % 6f
        maxC == gf -> (bf - rf) / delta + 2f
        else -> (rf - gf) / delta + 4f
    }.let { rawH ->
        val deg = rawH * 60f
        if (deg < 0f) deg + 360f else deg
    }

    s = s.coerceIn(0.18f, 0.72f)
    l = l.coerceIn(0.18f, 0.42f)

    val c = (1f - abs(2f * l - 1f)) * s
    val x = c * (1f - abs((h / 60f) % 2f - 1f))
    val m = l - c * 0.5f
    val (r1, g1, b1) = when {
        h < 60f -> Triple(c, x, 0f)
        h < 120f -> Triple(x, c, 0f)
        h < 180f -> Triple(0f, c, x)
        h < 240f -> Triple(0f, x, c)
        h < 300f -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    val ri = ((r1 + m) * 255f).roundToInt().coerceIn(0, 255)
    val gi = ((g1 + m) * 255f).roundToInt().coerceIn(0, 255)
    val bi = ((b1 + m) * 255f).roundToInt().coerceIn(0, 255)
    return (0xFF shl 24) or (ri shl 16) or (gi shl 8) or bi
}

internal class PlacedShareRow(
    val text: String,
    val paint: Paint,
    val x: Float,
    val baseline: Float,
    val height: Float,
    val lineIndex: Int,
    val charOffsetInLine: Int,
    val isSub: Boolean,
    val isGap: Boolean,
    val isRtl: Boolean
)

internal class ShareCardLayout(
    val width: Int,
    val height: Int,
    val chromeOverlay: Bitmap,
    val rows: List<PlacedShareRow>,
    val paletteColors: IntArray,
    val solidBgColor: Int
)

internal suspend fun buildLyricsShareCardPainter(
    context: Context,
    request: LyricsShareRequest,
    showLogo: Boolean
): LyricsShareCardPainter = withContext(Dispatchers.Default) {
    val cover = loadCoverBitmapForShare(context, request.song.artworkUri)
    val solidBg = if (request.solidCoverColorInt != 0) {
        request.solidCoverColorInt
    } else {
        pickSolidCoverColorInt(cover, request.paletteColors)
    }
    val paletteInts = extractVibrantGradientInts(cover, request.paletteColors, solidBg)

    val boldType = runCatching { ResourcesCompat.getFont(context, R.font.sf_pro_bold) }.getOrNull()
        ?: Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    val semiBoldType = runCatching { ResourcesCompat.getFont(context, R.font.sf_pro_semibold) }.getOrNull()
        ?: Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    val regularType = runCatching { ResourcesCompat.getFont(context, R.font.sf_pro_regular) }.getOrNull()
        ?: Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)

    val layout = layoutStoryCard(
        context = context,
        request = request,
        cover = cover,
        showLogo = showLogo,
        boldType = boldType,
        semiBoldType = semiBoldType,
        regularType = regularType,
        paletteInts = paletteInts,
        solidBg = solidBg
    )
    LyricsShareCardPainter(layout, request.lines)
}

private fun layoutStoryCard(
    context: Context,
    request: LyricsShareRequest,
    cover: Bitmap?,
    showLogo: Boolean,
    boldType: Typeface,
    semiBoldType: Typeface,
    regularType: Typeface,
    paletteInts: IntArray,
    solidBg: Int
): ShareCardLayout {
    val width = SHARE_CARD_W
    val height = SHARE_CARD_H
    val chrome = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(chrome)

    val panelLeft = (width - STORY_PANEL_W) / 2f
    val contentW = STORY_PANEL_W - STORY_PAD * 2f
    val bandH = STORY_BAND_PAD * 2f + STORY_THUMB
    val maxLyricRoom = STORY_PANEL_MAX_H - STORY_PAD * 2f - bandH

    val plan = fitSharePlan(
        lines = request.lines,
        room = maxLyricRoom,
        width = contentW,
        boldType = boldType,
        regularType = regularType
    )

    val panelH = (STORY_PAD + plan.contentHeight + STORY_PAD + bandH).coerceAtMost(STORY_PANEL_MAX_H)
    val panelTop = (height - panelH) / 2f
    val panelRect = RectF(panelLeft, panelTop, panelLeft + STORY_PANEL_W, panelTop + panelH)
    val bandTop = panelRect.bottom - bandH

    // Frosted card surface with crisp translucent footer band and hairline highlight rim
    val cardClip = Path().apply {
        addRoundRect(panelRect, STORY_RADIUS, STORY_RADIUS, Path.Direction.CW)
    }
    canvas.save()
    canvas.clipPath(cardClip)
    val panelPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    panelPaint.color = 0x42000000
    canvas.drawRect(panelRect, panelPaint)
    panelPaint.color = 0x20FFFFFF
    canvas.drawRect(panelRect, panelPaint)
    panelPaint.color = 0x1AFFFFFF
    canvas.drawRect(panelRect.left, bandTop, panelRect.right, panelRect.bottom, panelPaint)
    canvas.restore()

    val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.2f
        color = 0x33FFFFFF
    }
    canvas.drawRoundRect(panelRect, STORY_RADIUS, STORY_RADIUS, rimPaint)

    val leftX = panelLeft + STORY_PAD
    val thumbY = bandTop + STORY_BAND_PAD
    drawShareAlbumThumb(canvas, cover, request.song.title, leftX, thumbY, STORY_THUMB, solidBg)

    val textX = leftX + STORY_THUMB + 28f
    val textRoom = (panelRect.right - STORY_PAD - textX).coerceAtLeast(100f)

    val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        typeface = boldType
        textSize = 36f
        color = Color.WHITE
    }
    val artistPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        typeface = regularType
        textSize = 34f
        color = 0xD8FFFFFF.toInt()
    }

    val creditLineCount = if (showLogo) 3 else 2
    val lineStep = 43f
    var baseline = thumbY + (STORY_THUMB - lineStep * creditLineCount) / 2f + lineStep - 8f
    canvas.drawText(ellipsizeText(request.song.title, titlePaint, textRoom), textX, baseline, titlePaint)
    baseline += lineStep
    canvas.drawText(ellipsizeText(request.song.artist, artistPaint, textRoom), textX, baseline, artistPaint)

    if (showLogo) {
        baseline += lineStep + 2f
        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            typeface = semiBoldType
            textSize = 29f
            color = 0xB8FFFFFF.toInt()
        }
        var brandX = textX
        val markDrawable = runCatching {
            ResourcesCompat.getDrawable(context.resources, R.drawable.ic_nivak_launcher, null)
                ?: ResourcesCompat.getDrawable(context.resources, R.drawable.ic_nivak_foreground, null)
        }.getOrNull()
        if (markDrawable != null) {
            val markSize = 26f
            val markTop = baseline - markSize + 3f
            markDrawable.setBounds(
                brandX.roundToInt(),
                markTop.roundToInt(),
                (brandX + markSize).roundToInt(),
                (markTop + markSize).roundToInt()
            )
            markDrawable.draw(canvas)
            brandX += markSize + 10f
        }
        canvas.drawText("Nivak", brandX, baseline, brandPaint)
    }

    // Place lyric rows neatly inside the panel above the footer band
    val placed = mutableListOf<PlacedShareRow>()
    var y = panelTop + STORY_PAD
    for (r in plan.rows) {
        val rowBaseline = y + r.gapBefore - r.paint.ascent() +
            if (r.isGap) r.paint.textSize * 0.16f else 0f
        y += r.gapBefore + r.height
        val rowW = r.paint.measureText(r.text)
        val rowX = when {
            r.isRtl -> leftX + contentW - rowW
            r.alignment == LyricAlignment.RIGHT -> leftX + contentW - rowW
            r.alignment == LyricAlignment.CENTER -> leftX + (contentW - rowW) / 2f
            else -> leftX
        }
        placed += PlacedShareRow(
            text = r.text,
            paint = r.paint,
            x = rowX,
            baseline = rowBaseline,
            height = r.height,
            lineIndex = r.lineIndex,
            charOffsetInLine = r.charStart,
            isSub = r.isSub,
            isGap = r.isGap,
            isRtl = r.isRtl
        )
    }

    return ShareCardLayout(
        width = width,
        height = height,
        chromeOverlay = chrome,
        rows = placed,
        paletteColors = paletteInts,
        solidBgColor = solidBg
    )
}

private class PlannedShareRow(
    val text: String,
    val paint: Paint,
    val height: Float,
    val gapBefore: Float,
    val lineIndex: Int,
    val charStart: Int,
    val isSub: Boolean,
    val isGap: Boolean,
    val isRtl: Boolean,
    val alignment: LyricAlignment
)

private class SharePlan(
    val rows: List<PlannedShareRow>,
    val ascent: Float
) {
    val contentHeight: Float
        get() = ascent + rows.fold(0f) { acc, row -> acc + row.gapBefore + row.height }
}

private fun fitSharePlan(
    lines: List<LyricsShareLine>,
    room: Float,
    width: Float,
    boldType: Typeface,
    regularType: Typeface
): SharePlan {
    for (size in STORY_LADDER) {
        val candidate = buildSharePlanAtSize(lines, size, width, boldType, regularType)
        if (candidate.contentHeight <= room) return candidate
    }
    return buildSharePlanAtSize(lines, STORY_LADDER.last(), width, boldType, regularType)
}

private fun buildSharePlanAtSize(
    lines: List<LyricsShareLine>,
    size: Float,
    width: Float,
    boldType: Typeface,
    regularType: Typeface
): SharePlan {
    val primaryBase = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        typeface = boldType
        textSize = size
        color = Color.WHITE
        letterSpacing = -0.02f
    }
    val subSize = (size * 0.58f).coerceAtLeast(22f)
    val subBase = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        typeface = regularType
        textSize = subSize
        color = 0xD2FFFFFF.toInt()
        letterSpacing = -0.015f
    }

    fun paintForText(base: Paint, text: String, rtl: Boolean): Paint =
        if ((rtl || text.hasComplexShareScript()) && base.letterSpacing != 0f) {
            Paint(base).apply { letterSpacing = 0f }
        } else {
            base
        }

    val rows = mutableListOf<PlannedShareRow>()
    val anyRtl = lines.any { !it.isGap && isShareRtl(it.text) }

    lines.forEachIndexed { lineIdx, line ->
        if (line.isGap) {
            val gapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
                typeface = regularType
                textSize = size * 0.65f
                color = 0x7AFFFFFF
            }
            val gapH = (gapPaint.descent() - gapPaint.ascent()) * 1.1f
            val prevRtl = lines.getOrNull(lineIdx - 1)?.text?.let(::isShareRtl)
                ?: lines.getOrNull(lineIdx + 1)?.text?.let(::isShareRtl)
                ?: anyRtl
            rows += PlannedShareRow(
                text = "(...)",
                paint = gapPaint,
                height = gapH,
                gapBefore = if (rows.isEmpty()) 0f else size * 0.42f,
                lineIndex = lineIdx,
                charStart = 0,
                isSub = false,
                isGap = true,
                isRtl = prevRtl,
                alignment = line.alignment
            )
            return@forEachIndexed
        }

        var firstOfLine = true
        fun appendWrapped(src: String, paint: Paint, lineLead: Float, isSub: Boolean) {
            val rtl = isShareRtl(src)
            val effPaint = paintForText(paint, src, rtl)
            var cursor = 0
            wrapShareText(src, effPaint, width).forEach { chunk ->
                val startAt = src.indexOf(chunk, cursor).takeIf { it >= 0 } ?: cursor
                cursor = startAt + chunk.length
                val gap = when {
                    rows.isEmpty() -> 0f
                    firstOfLine && lineIdx > 0 -> size * 0.50f
                    else -> 0f
                }
                rows += PlannedShareRow(
                    text = chunk,
                    paint = effPaint,
                    height = lineLead,
                    gapBefore = gap,
                    lineIndex = lineIdx,
                    charStart = startAt,
                    isSub = isSub,
                    isGap = false,
                    isRtl = rtl,
                    alignment = line.alignment
                )
                firstOfLine = false
            }
        }

        val lead = if (isShareRtl(line.text) || line.text.hasComplexShareScript()) size * 1.30f else size * 1.21f
        appendWrapped(line.text, primaryBase, lead, isSub = false)
        val sub = line.subText
        if (!sub.isNullOrBlank() && sub != line.text) {
            val subLead = if (isShareRtl(sub) || sub.hasComplexShareScript()) subSize * 1.28f else subSize * 1.22f
            appendWrapped(sub, subBase, subLead, isSub = true)
        }
    }

    return SharePlan(rows = rows, ascent = -primaryBase.ascent())
}

internal class LyricsShareCardPainter(
    private val layout: ShareCardLayout,
    private val lines: List<LyricsShareLine>
) {
    val width: Int get() = layout.width
    val height: Int get() = layout.height

    private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val backdropPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textScratch = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)
    private val maskPaint = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) }
    private val renderLock = Any()

    private var cachedCanvases = java.util.IdentityHashMap<Bitmap, Canvas>(4)
    private var cachedBlurRadius = -1f
    private var cachedBlurFilter: BlurMaskFilter? = null

    /** Creates an independent painter sharing only immutable layout bitmaps for thread-safe video export. */
    fun copyForExport(): LyricsShareCardPainter = LyricsShareCardPainter(layout, lines)

    private val sungLineRank = IntArray(lines.size).also { arr ->
        var rankCounter = 0
        lines.forEachIndexed { idx, line -> arr[idx] = if (line.isGap) -1 else rankCounter++ }
    }
    private val sungStarts = LongArray(lines.count { !it.isGap }).also { arr ->
        var i = 0
        var prev = 0L
        lines.forEach {
            if (!it.isGap) {
                val st = maxOf(prev, it.startMs ?: 0L)
                prev = st
                arr[i++] = st
            }
        }
    }

    private fun blurFor(radius: Float): BlurMaskFilter {
        if (radius != cachedBlurRadius || cachedBlurFilter == null) {
            cachedBlurRadius = radius
            cachedBlurFilter = BlurMaskFilter(radius.coerceAtLeast(1f), BlurMaskFilter.Blur.NORMAL)
        }
        return cachedBlurFilter!!
    }

    /**
     * Renders either:
     * - Still Image (`positionMs == null`, `transparentBg = false`, `animatedGradientUs = null`):
     *   solid cover-picked color backdrop + frosted card + every line lit crisp white.
     * - Gradient Video (`animatedGradientUs != null`, `transparentBg = false`):
     *   smoothly drifting cover-palette gradient + frosted card + synced lyric sweep.
     * - Apple / Spotify Video (`transparentBg = true`):
     *   transparent backdrop over looping blurred video + frosted card + synced lyric sweep.
     */
    fun render(
        positionMs: Long?,
        into: Bitmap? = null,
        transparentBg: Boolean = false,
        animatedGradientUs: Long? = null
    ): Bitmap = synchronized(renderLock) {
        val target = into ?: Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        target.eraseColor(Color.TRANSPARENT)
        val canvas = cachedCanvases.getOrPut(target) { Canvas(target) }

        if (!transparentBg) {
            if (animatedGradientUs != null) {
                drawAnimatedGradientBackdrop(canvas, animatedGradientUs)
            } else {
                canvas.drawColor(layout.solidBgColor)
            }
        }

        canvas.drawBitmap(layout.chromeOverlay, 0f, 0f, bitmapPaint)
        val activeCursor = positionMs?.let(::computeActiveRank) ?: -1f
        for (row in layout.rows) {
            drawShareRow(canvas, row, positionMs, activeCursor)
        }
        target
    }

    private fun drawAnimatedGradientBackdrop(canvas: Canvas, elapsedUs: Long) {
        val w = width.toFloat()
        val h = height.toFloat()
        val sec = (elapsedUs / 1_000_000f)
        val angle = sec * 0.45f

        val c0 = layout.paletteColors.getOrElse(0) { layout.solidBgColor }
        val c1 = layout.paletteColors.getOrElse(1) { c0 }
        val c2 = layout.paletteColors.getOrElse(2) { c1 }
        val c3 = layout.paletteColors.getOrElse(3) { ColorUtils.blendARGB(c0, Color.BLACK, 0.42f) }

        canvas.drawColor(c3)

        fun drawOrb(centerX: Float, centerY: Float, radius: Float, orbColor: Int, alpha: Float) {
            val rgb = ColorUtils.setAlphaComponent(orbColor, (alpha * 255).roundToInt().coerceIn(0, 255))
            val mid = ColorUtils.setAlphaComponent(orbColor, (alpha * 0.46f * 255).roundToInt().coerceIn(0, 255))
            val fade = ColorUtils.setAlphaComponent(orbColor, 0)
            backdropPaint.shader = RadialGradient(
                centerX, centerY, radius,
                intArrayOf(rgb, mid, fade),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(centerX, centerY, radius, backdropPaint)
        }

        val rPrimary = maxOf(w, h) * 0.72f
        drawOrb(
            w * (0.28f + 0.24f * sin(angle)),
            h * (0.22f + 0.16f * cos(angle * 0.85f)),
            rPrimary,
            c0,
            0.94f
        )
        drawOrb(
            w * (0.76f + 0.22f * cos(angle * 0.72f + 1.4f)),
            h * (0.56f + 0.18f * sin(angle * 0.90f + 0.6f)),
            rPrimary * 0.95f,
            c1,
            0.88f
        )
        drawOrb(
            w * (0.46f + 0.26f * sin(angle * 0.60f + PI.toFloat())),
            h * (0.84f + 0.12f * cos(angle * 0.65f + 2.1f)),
            rPrimary * 0.90f,
            c2,
            0.80f
        )
        backdropPaint.shader = null
    }

    private fun computeActiveRank(positionMs: Long): Float {
        if (sungStarts.isEmpty()) return -1f
        if (sungStarts.size == 1) return 0f
        if (positionMs <= sungStarts[0]) return 0f
        for (i in 1 until sungStarts.size) {
            val prev = sungStarts[i - 1]
            val curr = sungStarts[i]
            val seg = (curr - prev).coerceAtLeast(1L)
            val handover = minOf(520f, seg * 0.5f).coerceAtLeast(1f)
            val hStart = curr - handover * 0.75f
            val hEnd = curr + handover * 0.25f
            if (positionMs < hStart) return (i - 1).toFloat()
            if (positionMs <= hEnd) {
                val p = ((positionMs - hStart) / (hEnd - hStart)).coerceIn(0f, 1f)
                return (i - 1).toFloat() + shareSmootherstep(p)
            }
        }
        return (sungStarts.size - 1).toFloat()
    }

    private fun drawShareRow(
        canvas: Canvas,
        row: PlacedShareRow,
        positionMs: Long?,
        activeRank: Float
    ) {
        val line = lines.getOrNull(row.lineIndex)
        if (row.isGap) {
            drawShareGapDots(canvas, row, line, positionMs)
            return
        }
        if (positionMs == null || line == null || activeRank < 0f) {
            canvas.drawText(row.text, row.x, row.baseline, row.paint)
            return
        }

        val rank = sungLineRank.getOrElse(row.lineIndex) { -1 }
        if (rank < 0) return
        val dist = abs(rank.toFloat() - activeRank)
        val baseFalloff = shareFalloffAt(dist)
        val startMs = line.startMs ?: 0L
        val endMs = line.endMs ?: (startMs + 3600L)

        val tokens = when {
            row.isSub -> emptyList()
            line.syllables.isNotEmpty() -> line.syllables
            line.words.isNotEmpty() -> line.words
            else -> emptyList()
        }

        val isTimed = endMs > startMs
        val isComplex = row.isRtl || row.text.hasComplexShareScript()

        if (!isTimed || tokens.isEmpty() || row.isSub) {
            val lit = computeLineLitFactor(positionMs, startMs, endMs)
            val alpha = (row.paint.alpha * baseFalloff * lit).roundToInt().coerceIn(0, 255)
            textScratch.set(row.paint)
            textScratch.alpha = alpha
            if (lit > 0.65f && !row.isSub) {
                glowPaint.set(row.paint)
                glowPaint.alpha = (alpha * 0.35f * ((lit - 0.65f) / 0.35f)).roundToInt().coerceIn(0, 255)
                glowPaint.maskFilter = blurFor(row.paint.textSize * 0.16f)
                canvas.drawText(row.text, row.x, row.baseline, glowPaint)
            }
            canvas.drawText(row.text, row.x, row.baseline, textScratch)
            return
        }

        val leadProgress = if (positionMs < startMs) {
            val before = startMs - positionMs
            if (before <= SHARE_CROSSFADE_MS) 1f - (before.toFloat() / SHARE_CROSSFADE_MS).coerceIn(0f, 1f) else 0f
        } else 0f

        val size = row.paint.textSize

        // Inactive past lines (already finished > SHARE_CROSSFADE_MS): single clean draw pass with zero flicker
        if (positionMs >= endMs) {
            val fadeOut = ((positionMs - endMs).toFloat() / SHARE_CROSSFADE_MS).coerceIn(0f, 1f)
            val litEase = 1f - shareSmootherstep(fadeOut)
            val combinedAlpha = SHARE_UNSUNG_ALPHA + (1f - SHARE_UNSUNG_ALPHA) * litEase
            val settledAlpha = (row.paint.alpha * baseFalloff * combinedAlpha).roundToInt().coerceIn(0, 255)
            val liftDy = -size * 0.04f * litEase
            textScratch.set(row.paint)
            textScratch.alpha = settledAlpha
            canvas.drawText(row.text, row.x, row.baseline + liftDy, textScratch)
            return
        }

        // Before startMs: smooth ramp up, single clean draw pass with zero double-layer alpha pulsing
        if (positionMs < startMs) {
            val restingAlpha = SHARE_UNSUNG_ALPHA + (1f - SHARE_UNSUNG_ALPHA) * 0.36f * shareSmootherstep(leadProgress)
            val baseAlpha = (row.paint.alpha * baseFalloff * restingAlpha).roundToInt().coerceIn(0, 255)
            textScratch.set(row.paint)
            textScratch.alpha = baseAlpha
            canvas.drawText(row.text, row.x, row.baseline, textScratch)
            return
        }

        // Currently singing line (startMs <= positionMs < endMs): eased lift + sub-pixel smooth word wipe
        val revealedInLine = revealedCharsFromTokens(line.text, tokens, positionMs, startMs, endMs)
        val revealedInRow = (revealedInLine - row.charOffsetInLine).coerceIn(0f, row.text.length.toFloat())
        val baseAlpha = (row.paint.alpha * baseFalloff * SHARE_UNSUNG_ALPHA).roundToInt().coerceIn(0, 255)
        val entryEase = shareSmootherstep(((positionMs - startMs).toFloat() / 260f).coerceIn(0f, 1f))
        val liftDy = -size * 0.042f * entryEase

        textScratch.set(row.paint)
        textScratch.alpha = baseAlpha
        canvas.drawText(row.text, row.x, row.baseline + liftDy, textScratch)

        if (revealedInRow <= 0f) return

        val totalW = row.paint.measureText(row.text)
        val sweepW = if (isComplex) {
            totalW * (revealedInRow / row.text.length.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
        } else {
            val floorCut = revealedInRow.toInt().coerceIn(0, row.text.length)
            val ceilCut = (floorCut + 1).coerceAtMost(row.text.length)
            val subFrac = (revealedInRow - floorCut).coerceIn(0f, 1f)
            val w0 = row.paint.measureText(row.text, 0, floorCut)
            val w1 = if (ceilCut > floorCut) row.paint.measureText(row.text, 0, ceilCut) else w0
            w0 + (w1 - w0) * subFrac
        }

        // Tighten layer bounds strictly to this row so saveLayer + DST_IN never clips adjacent inactive rows
        val top = row.baseline + row.paint.ascent() - size * 0.12f
        val bottom = row.baseline + row.paint.descent() + size * 0.12f
        val litAlpha = (row.paint.alpha * baseFalloff).roundToInt().coerceIn(0, 255)

        if (row.isRtl) {
            val edge = row.x + totalW - sweepW
            val feather = minOf(size * 0.92f, (row.x + totalW - edge).coerceAtLeast(0f))
            val clipLeft = (edge - feather).coerceAtLeast(0f)
            val clipRight = layout.width.toFloat()
            if (clipRight > clipLeft && row.x + totalW > clipLeft) {
                val save = canvas.saveLayer(clipLeft, top, clipRight, bottom, null)
                canvas.clipRect(clipLeft, top, clipRight, bottom)
                glowPaint.set(row.paint)
                glowPaint.alpha = (litAlpha * 0.24f * entryEase).roundToInt().coerceIn(0, 255)
                glowPaint.maskFilter = blurFor(size * 0.16f)
                canvas.drawText(row.text, row.x, row.baseline + liftDy, glowPaint)
                textScratch.set(row.paint)
                textScratch.alpha = litAlpha
                canvas.drawText(row.text, row.x, row.baseline + liftDy, textScratch)
                if (feather > 0.5f) {
                    maskPaint.shader = LinearGradient(
                        edge - feather, 0f, edge, 0f,
                        Color.TRANSPARENT, Color.WHITE, Shader.TileMode.CLAMP
                    )
                    canvas.drawRect(clipLeft, top, clipRight, bottom, maskPaint)
                }
                canvas.restoreToCount(save)
            }
        } else {
            val edge = row.x + sweepW
            val feather = minOf(size * 0.92f, (edge - row.x).coerceAtLeast(0f))
            if (edge + feather > row.x) {
                val clipRight = minOf(layout.width.toFloat(), edge + feather + 2f)
                val save = canvas.saveLayer(0f, top, clipRight, bottom, null)
                canvas.clipRect(0f, top, clipRight, bottom)
                glowPaint.set(row.paint)
                glowPaint.alpha = (litAlpha * 0.24f * entryEase).roundToInt().coerceIn(0, 255)
                glowPaint.maskFilter = blurFor(size * 0.16f)
                canvas.drawText(row.text, row.x, row.baseline + liftDy, glowPaint)
                textScratch.set(row.paint)
                textScratch.alpha = litAlpha
                canvas.drawText(row.text, row.x, row.baseline + liftDy, textScratch)
                if (feather > 0.5f) {
                    maskPaint.shader = LinearGradient(
                        edge, 0f, edge + feather, 0f,
                        Color.WHITE, Color.TRANSPARENT, Shader.TileMode.CLAMP
                    )
                    canvas.drawRect(0f, top, clipRight, bottom, maskPaint)
                }
                canvas.restoreToCount(save)
            }
        }
    }

    private fun drawShareGapDots(
        canvas: Canvas,
        row: PlacedShareRow,
        line: LyricsShareLine?,
        positionMs: Long?
    ) {
        if (positionMs == null) {
            canvas.drawText(row.text, row.x, row.baseline, row.paint)
            return
        }
        val size = row.paint.textSize
        val dotSize = (size * 0.38f).coerceAtLeast(8f)
        val dotGap = (size * 0.16f).coerceAtLeast(4f)
        val radius = dotSize / 2f
        val stride = dotSize + dotGap
        val startX = row.x + radius
        val centerY = row.baseline - size * 0.22f

        val start = line?.startMs ?: 0L
        val end = line?.endMs ?: (start + 1000L)
        val span = (end - start).coerceAtLeast(1L)
        val through = ((positionMs - start).toFloat() / span.toFloat()).coerceIn(0f, 1f)
        val standDown = if (positionMs >= end) {
            1f - shareSmootherstep(((positionMs - end).toFloat() / SHARE_CROSSFADE_MS).coerceIn(0f, 1f))
        } else 1f

        val blur = blurFor(size * 0.16f)
        for (dot in 0 until 3) {
            val order = if (row.isRtl) (2 - dot) else dot
            val lit = ((through * 3f - order).coerceIn(0f, 1f) * standDown).coerceIn(0f, 1f)
            val alpha = (255f * (0.28f + 0.72f * lit)).roundToInt().coerceIn(0, 255)
            val cx = startX + dot * stride
            val r = radius * (0.88f + 0.12f * lit)
            if (lit > 0.05f) {
                glowPaint.set(row.paint)
                glowPaint.color = Color.WHITE
                glowPaint.alpha = (alpha * 0.5f * lit).roundToInt().coerceIn(0, 255)
                glowPaint.maskFilter = blur
                canvas.drawCircle(cx, centerY, r, glowPaint)
            }
            textScratch.set(row.paint)
            textScratch.color = Color.WHITE
            textScratch.alpha = alpha
            canvas.drawCircle(cx, centerY, r, textScratch)
        }
    }
}

private fun computeLineLitFactor(positionMs: Long, startMs: Long, endMs: Long): Float = when {
    positionMs < startMs -> {
        val before = startMs - positionMs
        if (before <= SHARE_CROSSFADE_MS) {
            val p = 1f - (before.toFloat() / SHARE_CROSSFADE_MS).coerceIn(0f, 1f)
            SHARE_UNSUNG_ALPHA + (1f - SHARE_UNSUNG_ALPHA) * shareSmootherstep(p)
        } else SHARE_UNSUNG_ALPHA
    }
    positionMs <= endMs -> 1f
    else -> {
        val fadeOut = ((positionMs - endMs).toFloat() / SHARE_CROSSFADE_MS).coerceIn(0f, 1f)
        SHARE_UNSUNG_ALPHA + (1f - SHARE_UNSUNG_ALPHA) * (1f - shareSmootherstep(fadeOut))
    }
}

private fun revealedCharsFromTokens(
    lineText: String,
    tokens: List<LyricWord>,
    positionMs: Long,
    lineStartMs: Long,
    lineEndMs: Long
): Float {
    if (lineText.isEmpty()) return 0f
    if (positionMs <= lineStartMs) return 0f
    if (positionMs >= lineEndMs) return lineText.length.toFloat()

    if (tokens.isEmpty()) {
        val p = (positionMs - lineStartMs).toFloat() / (lineEndMs - lineStartMs).coerceAtLeast(1L).toFloat()
        return lineText.length * p.coerceIn(0f, 1f)
    }

    var cursor = 0
    for (token in tokens) {
        val cleanTok = token.text.trim()
        if (cleanTok.isEmpty()) continue
        val foundAt = lineText.indexOf(cleanTok, cursor, ignoreCase = true)
            .takeIf { it >= 0 }
            ?: cursor.coerceAtMost(lineText.length)
        val tokEnd = (foundAt + cleanTok.length).coerceAtMost(lineText.length)
        if (positionMs < token.startMs) {
            return foundAt.toFloat()
        }
        if (positionMs <= token.endMs) {
            val dur = (token.endMs - token.startMs).coerceAtLeast(40L).toFloat()
            val frac = ((positionMs - token.startMs).toFloat() / dur).coerceIn(0f, 1f)
            return foundAt + (tokEnd - foundAt) * frac
        }
        cursor = tokEnd.coerceAtLeast(cursor)
    }
    return lineText.length.toFloat()
}

private fun drawShareAlbumThumb(
    canvas: Canvas,
    cover: Bitmap?,
    title: String,
    x: Float,
    y: Float,
    size: Float,
    fallbackColor: Int
) {
    val dst = RectF(x, y, x + size, y + size)
    val radius = 22f
    val path = Path().apply { addRoundRect(dst, radius, radius, Path.Direction.CW) }
    canvas.save()
    canvas.clipPath(path)
    if (cover != null && !cover.isRecycled) {
        val scale = maxOf(size / cover.width.toFloat(), size / cover.height.toFloat())
        val dw = cover.width * scale
        val dh = cover.height * scale
        val srcDst = RectF(
            dst.centerX() - dw / 2f,
            dst.centerY() - dh / 2f,
            dst.centerX() + dw / 2f,
            dst.centerY() + dh / 2f
        )
        canvas.drawBitmap(cover, null, srcDst, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
    } else {
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ColorUtils.blendARGB(fallbackColor, Color.WHITE, 0.16f) }
        canvas.drawRect(dst, fill)
        val letterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = size * 0.44f
            textAlign = Paint.Align.CENTER
        }
        val letter = title.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "♪"
        canvas.drawText(letter, dst.centerX(), dst.centerY() - (letterPaint.ascent() + letterPaint.descent()) / 2f, letterPaint)
    }
    canvas.restore()
}

private fun ellipsizeText(text: String, paint: Paint, maxWidth: Float): String {
    if (paint.measureText(text) <= maxWidth) return text
    val ellipsis = "…"
    val ellW = paint.measureText(ellipsis)
    val fit = paint.breakText(text, true, (maxWidth - ellW).coerceAtLeast(1f), null)
    return text.substring(0, fit.coerceAtLeast(0)).trimEnd() + ellipsis
}

private fun wrapShareText(text: String, paint: Paint, maxWidth: Float): List<String> {
    val src = text.trim()
    if (src.isEmpty()) return listOf("")
    val out = mutableListOf<String>()
    var rest = src
    while (rest.isNotEmpty()) {
        val fit = paint.breakText(rest, true, maxWidth, null)
        if (fit <= 0) {
            out += rest
            break
        }
        val space = rest.lastIndexOf(' ', fit - 1)
        val take = if (space > 0 && fit < rest.length) space else fit
        if (take <= 0) {
            out += rest
            break
        }
        out += rest.substring(0, take).trimEnd()
        rest = rest.substring(take).trimStart()
    }
    return out.ifEmpty { listOf("") }
}

internal fun isShareRtl(text: String): Boolean {
    var rtl = 0
    var ltr = 0
    for (ch in text) {
        val c = ch.code
        if (c in 0xFB1D..0xFB4F || c in 0x0600..0x06FF || c in 0x0750..0x077F ||
            c in 0x08A0..0x08FF || c in 0xFB50..0xFDFF || c in 0xFE70..0xFEFF
        ) {
            rtl++
            continue
        }
        when (Character.getDirectionality(ch)) {
            Character.DIRECTIONALITY_RIGHT_TO_LEFT,
            Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC -> rtl++
            Character.DIRECTIONALITY_LEFT_TO_RIGHT -> ltr++
        }
    }
    return if (rtl != 0 || ltr != 0) rtl > ltr
    else !Bidi(text, Bidi.DIRECTION_DEFAULT_LEFT_TO_RIGHT).baseIsLeftToRight()
}

private fun String.hasComplexShareScript(): Boolean = any { ch ->
    ch in '\u0900'..'\u10FF' ||
        ch in '\u1CD0'..'\u1CFF' ||
        ch in '\uA8E0'..'\uA8FF' ||
        ch == '\u200C' || ch == '\u200D' ||
        ch.code in 0x0600..0x06FF ||
        ch.code in 0x0750..0x077F ||
        ch.code in 0x08A0..0x08FF ||
        ch.code in 0xFB50..0xFDFF ||
        ch.code in 0xFE70..0xFEFF
}

private fun shareSmootherstep(t: Float): Float {
    val p = t.coerceIn(0f, 1f)
    return p * p * p * (p * (p * 6f - 15f) + 10f)
}

private val LINE_FALLOFF = floatArrayOf(1f, 0.72f, 0.54f, 0.42f, 0.32f)

private fun shareFalloffAt(distance: Float): Float {
    val d = distance.coerceIn(0f, LINE_FALLOFF.lastIndex.toFloat())
    val i0 = d.toInt()
    val i1 = minOf(i0 + 1, LINE_FALLOFF.lastIndex)
    val f = d - i0
    val smooth = f * f * (3f - 2f * f)
    return LINE_FALLOFF[i0] + (LINE_FALLOFF[i1] - LINE_FALLOFF[i0]) * smooth
}

internal suspend fun saveLyricsImageToGallery(
    context: Context,
    bitmap: Bitmap,
    songTitle: String
): Boolean = withContext(Dispatchers.IO) {
    val safe = songTitle.replace(Regex("""[^A-Za-z0-9]+"""), "-").trim('-').lowercase(Locale.ROOT).ifBlank { "track" }
    val fileName = "nivak-lyrics-$safe.png"
    runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Nivak")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("MediaStore insert failed")
            try {
                resolver.openOutputStream(uri)?.use { out ->
                    check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out))
                } ?: error("OutputStream null")
                resolver.update(
                    uri,
                    ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) },
                    null,
                    null
                )
            } catch (t: Throwable) {
                runCatching { resolver.delete(uri, null, null) }
                throw t
            }
        } else {
            @Suppress("DEPRECATION")
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "Nivak")
            dir.mkdirs()
            FileOutputStream(File(dir, fileName)).use { out ->
                check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out))
            }
        }
        true
    }.getOrDefault(false)
}

internal suspend fun cacheLyricsImageAndShareIntent(
    context: Context,
    bitmap: Bitmap
): Intent? = withContext(Dispatchers.IO) {
    runCatching {
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        val file = File(dir, "nivak-lyrics.png")
        FileOutputStream(file).use { out ->
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out))
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        Intent(Intent.ACTION_SEND)
            .setType("image/png")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }.getOrNull()
}

internal const val SHARE_CARD_W = 1080
internal const val SHARE_CARD_H = 1920
private const val STORY_PANEL_W = 780f
private const val STORY_PANEL_MAX_H = 1320f
private const val STORY_PAD = 52f
private const val STORY_RADIUS = 44f
private const val STORY_THUMB = 128f
private const val STORY_BAND_PAD = 38f
private const val SHARE_CROSSFADE_MS = 450f
private const val SHARE_UNSUNG_ALPHA = 0.44f
private val STORY_LADDER = floatArrayOf(58f, 54f, 48f, 44f, 40f, 36f, 32f, 28f)
