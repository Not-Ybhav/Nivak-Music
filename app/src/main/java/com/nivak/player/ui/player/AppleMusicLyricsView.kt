/*
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 *
 * Native Jetpack Compose implementation modeled after github.com/binimum/am-lyrics (MPL-2.0):
 *  - Spring-focused active line scroll & 3s manual browse pause
 *  - Word & syllable feathered gradient fill + active lift
 *  - Distance blur & opacity curve on inactive lines
 *  - Multi-singer (LEFT / CENTER / RIGHT) alignment, background vocals (x-bg), & translations
 *  - Quantized 3-dot breathing instrumental break indicators
 */
package com.nivak.player.ui.player

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nivak.player.domain.lyrics.LrcParser
import com.nivak.player.domain.lyrics.TtmlParser
import com.nivak.player.domain.model.LyricAlignment
import com.nivak.player.domain.model.LyricLine
import com.nivak.player.domain.model.LyricWord
import com.nivak.player.ui.theme.NivakMotion
import com.nivak.player.ui.theme.fadingEdge
import kotlin.math.abs

private sealed interface AmDisplayItem {
    val stableKey: String
    val seekTargetMs: Long

    data class Gap(
        val gapIndex: Int,
        val startMs: Long,
        val endMs: Long
    ) : AmDisplayItem {
        override val stableKey: String = "am_gap_${gapIndex}_$startMs"
        override val seekTargetMs: Long = startMs
    }

    data class Line(
        val sourceIndex: Int,
        val line: LyricLine
    ) : AmDisplayItem {
        override val stableKey: String = "am_line_${sourceIndex}_${line.timestampMs}"
        override val seekTargetMs: Long = line.timestampMs
    }
}

@Composable
internal fun AppleMusicLyricsStage(
    lines: List<LyricLine>,
    listState: LazyListState,
    activeSourceIndex: Int,
    positionMsProvider: () -> Long,
    isUserBrowsing: Boolean,
    blurUnfocused: Boolean,
    reducedEffects: Boolean,
    wordSyncEnabled: Boolean,
    inkColor: Color,
    glowColor: Color,
    isDark: Boolean,
    viewportHeightPx: Float,
    isCompactHeight: Boolean,
    picking: Boolean = false,
    pickedIndices: Set<Int> = emptySet(),
    onLongPressLine: (Int) -> Unit = {},
    onTogglePickLine: (Int) -> Unit = {},
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val latestPosProvider by rememberUpdatedState(positionMsProvider)
    val displayItems = remember(lines) {
        val gaps = TtmlParser.findInstrumentalGaps(lines)
        val gapsByBefore = gaps.groupBy { it.insertBeforeIndex }
        val built = ArrayList<AmDisplayItem>(lines.size + gaps.size)
        var gapCounter = 0
        lines.forEachIndexed { idx, line ->
            gapsByBefore[idx]?.forEach { g ->
                built.add(AmDisplayItem.Gap(gapCounter++, g.gapStartMs, g.gapEndMs))
            }
            if (!line.isGap) {
                built.add(AmDisplayItem.Line(idx, line))
            }
        }
        built
    }

    val activeGapIdx by remember(displayItems) {
        derivedStateOf {
            val pos = latestPosProvider()
            displayItems.indexOfFirst { item ->
                item is AmDisplayItem.Gap && pos >= item.startMs && pos < (item.endMs - 250L)
            }
        }
    }
    val activeLineDisplayIdx = if (activeSourceIndex >= 0) {
        displayItems.indexOfFirst { it is AmDisplayItem.Line && it.sourceIndex == activeSourceIndex }
    } else -1
    val activeDisplayIdx = when {
        activeGapIdx >= 0 -> activeGapIdx
        activeLineDisplayIdx >= 0 -> activeLineDisplayIdx
        else -> -1
    }

    // Spring-focused auto-scroll: anchors active line at ~20% from viewport top (matches am-lyrics)
    val focusOffsetPx = -(viewportHeightPx * 0.20f).toInt()
    LaunchedEffect(activeDisplayIdx, isUserBrowsing, picking) {
        if (activeDisplayIdx >= 0 && !isUserBrowsing && !picking) {
            listState.animateScrollToItem(
                index = activeDisplayIdx,
                scrollOffset = focusOffsetPx
            )
        }
    }

    val edgeFadeBrush = remember {
        Brush.verticalGradient(
            0.0f to Color.Transparent,
            0.10f to Color.Black,
            0.84f to Color.Black,
            1.0f to Color.Transparent
        )
    }

    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxSize()
            .fadingEdge(edgeFadeBrush),
        contentPadding = PaddingValues(
            start = 22.dp,
            end = 22.dp,
            top = if (isCompactHeight) 36.dp else 110.dp,
            bottom = if (isCompactHeight) 64.dp else 240.dp
        ),
        verticalArrangement = Arrangement.spacedBy(22.dp)
    ) {
        itemsIndexed(
            items = displayItems,
            key = { _, item -> item.stableKey }
        ) { dIdx, item ->
            when (item) {
                is AmDisplayItem.Gap -> {
                    val isGapActive = dIdx == activeGapIdx
                    AnimatedVisibility(
                        visible = isGapActive,
                        enter = expandVertically(tween(520)) + fadeIn(tween(650)),
                        exit = fadeOut(tween(380)) + shrinkVertically(tween(420))
                    ) {
                        AppleMusicInstrumentalBreakDots(
                            dotColor = inkColor,
                            alignment = LyricAlignment.LEFT,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp)
                        )
                    }
                }

                is AmDisplayItem.Line -> {
                    val line = item.line
                    val isPicked = item.sourceIndex in pickedIndices
                    val isActive = dIdx == activeDisplayIdx
                    val isPast = activeDisplayIdx >= 0 && dIdx < activeDisplayIdx
                    val distance = if (activeDisplayIdx >= 0) abs(dIdx - activeDisplayIdx) else dIdx.coerceAtMost(4)

                    val nextStartMs = lines.getOrNull(item.sourceIndex + 1)?.timestampMs
                        ?: line.sungUntilMs
                        ?: (line.timestampMs + 4200L)

                    val effectiveLeadTokens = remember(line, nextStartMs, wordSyncEnabled) {
                        when {
                            !wordSyncEnabled -> emptyList()
                            line.syllables.isNotEmpty() && !containsComplexScript(line.text) -> line.syllables
                            line.words.isNotEmpty() -> line.words
                            else -> LrcParser.effectiveWordsForLine(line, nextStartMs)
                        }
                    }

                    // Distance blur curve matching am-lyrics (--am-lyrics-blur-past / future-1..3)
                    val blurDp by animateDpAsState(
                        targetValue = when {
                            reducedEffects || !blurUnfocused || isActive || isUserBrowsing || picking -> 0.dp
                            isPast -> 2.4.dp
                            distance == 1 -> 1.6.dp
                            distance == 2 -> 2.6.dp
                            else -> 3.6.dp
                        },
                        animationSpec = tween(220, easing = FastOutSlowInEasing),
                        label = "am_blur"
                    )
                    val blurModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && blurDp > 0.05.dp) {
                        Modifier.blur(blurDp)
                    } else Modifier

                    val lineScale by animateFloatAsState(
                        targetValue = if (isActive) 1.0f else 0.98f,
                        animationSpec = spring(dampingRatio = 0.86f, stiffness = 260f),
                        label = "am_line_scale"
                    )
                    val lineAlpha by animateFloatAsState(
                        targetValue = when {
                            isPicked -> 1f
                            picking -> 0.56f
                            isActive -> 1f
                            isUserBrowsing -> 0.78f
                            isPast -> 0.35f
                            distance == 1 -> 0.46f
                            distance == 2 -> 0.34f
                            else -> 0.24f
                        },
                        animationSpec = tween(220),
                        label = "am_line_alpha"
                    )

                    val topParaPad = if (line.isParagraphStart) 14.dp else 0.dp
                    val sideStaggerPad = when (line.alignment) {
                        LyricAlignment.LEFT -> PaddingValues(top = topParaPad, end = 28.dp)
                        LyricAlignment.RIGHT -> PaddingValues(top = topParaPad, start = 28.dp)
                        LyricAlignment.CENTER -> PaddingValues(top = topParaPad)
                    }

                    AppleMusicLyricRow(
                        line = line,
                        leadTokens = effectiveLeadTokens,
                        isActive = isActive,
                        isPast = isPast,
                        picking = picking,
                        isPicked = isPicked,
                        lineScale = lineScale,
                        lineAlpha = lineAlpha,
                        positionMsProvider = latestPosProvider,
                        lineEndMs = nextStartMs,
                        inkColor = inkColor,
                        glowColor = glowColor,
                        isDark = isDark,
                        blurModifier = blurModifier,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(sideStaggerPad),
                        onClick = {
                            if (picking) onTogglePickLine(item.sourceIndex) else onSeekTo(line.timestampMs)
                        },
                        onLongClick = { onLongPressLine(item.sourceIndex) }
                    )
                }
            }
        }
    }
}

@Composable
private fun AppleMusicLyricRow(
    line: LyricLine,
    leadTokens: List<LyricWord>,
    isActive: Boolean,
    isPast: Boolean,
    picking: Boolean = false,
    isPicked: Boolean = false,
    lineScale: Float,
    lineAlpha: Float,
    positionMsProvider: () -> Long,
    lineEndMs: Long,
    inkColor: Color,
    glowColor: Color,
    isDark: Boolean,
    blurModifier: Modifier,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val horizAlign = when (line.alignment) {
        LyricAlignment.LEFT -> Alignment.Start
        LyricAlignment.CENTER -> Alignment.CenterHorizontally
        LyricAlignment.RIGHT -> Alignment.End
    }
    val textAlign = when (line.alignment) {
        LyricAlignment.LEFT -> TextAlign.Start
        LyricAlignment.CENTER -> TextAlign.Center
        LyricAlignment.RIGHT -> TextAlign.End
    }
    val flowHoriz = when (line.alignment) {
        LyricAlignment.LEFT -> Arrangement.spacedBy(7.dp, Alignment.Start)
        LyricAlignment.CENTER -> Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally)
        LyricAlignment.RIGHT -> Arrangement.spacedBy(7.dp, Alignment.End)
    }
    val transformOrigin = when (line.alignment) {
        LyricAlignment.LEFT -> TransformOrigin(0f, 0.5f)
        LyricAlignment.CENTER -> TransformOrigin(0.5f, 0.5f)
        LyricAlignment.RIGHT -> TransformOrigin(1f, 0.5f)
    }

    val rowBg = when {
        isPicked -> inkColor.copy(alpha = 0.17f)
        picking -> inkColor.copy(alpha = 0.05f)
        else -> Color.Transparent
    }

    Column(
        modifier = modifier
            .then(blurModifier)
            .graphicsLayer {
                scaleX = lineScale
                scaleY = lineScale
                alpha = lineAlpha
                this.transformOrigin = transformOrigin
            }
            .clip(RoundedCornerShape(14.dp))
            .background(rowBg)
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onLongClick = onLongClick,
                onClick = onClick
            )
            .then(if (picking) Modifier.padding(horizontal = 10.dp, vertical = 6.dp) else Modifier),
        horizontalAlignment = horizAlign
    ) {
        if (isActive && leadTokens.isNotEmpty() && !picking) {
            AmWordOrSyllableWipeLine(
                tokens = leadTokens,
                positionMsProvider = positionMsProvider,
                lineEndMs = lineEndMs,
                inkColor = inkColor,
                glowColor = glowColor,
                isDark = isDark,
                fontSize = 30.sp,
                lineHeight = 38.sp,
                alignment = line.alignment,
                flowHoriz = flowHoriz,
                onClick = onClick,
                onLongClick = onLongClick
            )
        } else {
            Text(
                text = line.text,
                fontSize = 30.sp,
                lineHeight = 38.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.35).sp,
                textAlign = textAlign,
                color = if (isActive) inkColor else inkColor.copy(alpha = 0.92f),
                modifier = Modifier.fillMaxWidth()
            )
        }

        // Translation immediately below main line when present
        line.translation?.takeIf { it.isNotBlank() }?.let { tr ->
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = tr,
                fontSize = 15.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Medium,
                textAlign = textAlign,
                color = inkColor.copy(alpha = if (isActive) 0.78f else 0.55f),
                modifier = Modifier.fillMaxWidth()
            )
        }

        // Background vocals (x-bg) positioned below parent line in smaller font (~0.65x)
        if (line.hasBackgroundVocals) {
            val bgWords = line.backgroundWords
            val bgStart = bgWords.firstOrNull()?.startMs ?: line.timestampMs
            val bgEnd = bgWords.lastOrNull()?.endMs ?: lineEndMs
            val isBgSinging by remember(isActive, bgStart, bgEnd) {
                derivedStateOf {
                    if (!isActive) false else positionMsProvider() in (bgStart - 150L)..(bgEnd + 350L)
                }
            }
            val bgScale by animateFloatAsState(
                targetValue = if (isActive && isBgSinging) 1.0f else 0.92f,
                animationSpec = spring(dampingRatio = 0.85f, stiffness = 260f),
                label = "am_bg_scale"
            )
            val bgAlpha by animateFloatAsState(
                targetValue = when {
                    isBgSinging -> 0.96f
                    isActive -> 0.68f
                    isPast -> 0.55f
                    else -> 0.58f
                },
                animationSpec = tween(220),
                label = "am_bg_alpha"
            )

            Spacer(modifier = Modifier.height(6.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        scaleX = bgScale
                        scaleY = bgScale
                        alpha = bgAlpha
                        this.transformOrigin = transformOrigin
                    },
                horizontalAlignment = horizAlign
            ) {
                val bgText = line.backgroundText ?: bgWords.joinToString(" ") { it.text }
                if (bgWords.isNotEmpty() && (isActive || isBgSinging)) {
                    AmWordOrSyllableWipeLine(
                        tokens = bgWords,
                        positionMsProvider = positionMsProvider,
                        lineEndMs = bgEnd,
                        inkColor = inkColor.copy(alpha = 0.92f),
                        glowColor = glowColor,
                        isDark = isDark,
                        fontSize = 19.sp,
                        lineHeight = 25.sp,
                        alignment = line.alignment,
                        flowHoriz = Arrangement.spacedBy(5.dp, when (line.alignment) {
                            LyricAlignment.LEFT -> Alignment.Start
                            LyricAlignment.CENTER -> Alignment.CenterHorizontally
                            LyricAlignment.RIGHT -> Alignment.End
                        }),
                        onClick = onClick
                    )
                } else {
                    Text(
                        text = bgText,
                        fontSize = 19.sp,
                        lineHeight = 25.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = textAlign,
                        color = inkColor.copy(alpha = 0.72f),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                line.backgroundTranslation?.takeIf { it.isNotBlank() }?.let { bgTr ->
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = bgTr,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.Normal,
                        textAlign = textAlign,
                        color = inkColor.copy(alpha = 0.62f),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AmWordOrSyllableWipeLine(
    tokens: List<LyricWord>,
    positionMsProvider: () -> Long,
    lineEndMs: Long,
    inkColor: Color,
    glowColor: Color,
    isDark: Boolean,
    fontSize: TextUnit,
    lineHeight: TextUnit,
    alignment: LyricAlignment,
    flowHoriz: Arrangement.Horizontal,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null
) {
    val hasComplex = remember(tokens) {
        tokens.any { containsComplexScript(it.text) }
    }
    val baseStyle = remember(fontSize, lineHeight) {
        TextStyle(
            fontSize = fontSize,
            lineHeight = lineHeight,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.35).sp
        )
    }

    if (hasComplex) {
        IntactLineWordWipe(
            words = tokens,
            positionMsProvider = positionMsProvider,
            textStyle = baseStyle.copy(letterSpacing = 0.sp),
            inkColor = inkColor,
            glowColor = glowColor,
            isDark = isDark,
            centered = alignment == LyricAlignment.CENTER,
            kineticPop = false,
            onClick = onClick,
            onLongClick = onLongClick,
            modifier = Modifier.fillMaxWidth()
        )
        return
    }

    val positionMs = positionMsProvider()

    // Group syllable tokens belonging to the same word (consecutive isPart == true) so words never break apart
    val wordGroups = remember(tokens) {
        val groups = mutableListOf<List<LyricWord>>()
        var current = mutableListOf<LyricWord>()
        for (tok in tokens) {
            current.add(tok)
            if (!tok.isPart) {
                groups.add(current)
                current = mutableListOf()
            }
        }
        if (current.isNotEmpty()) groups.add(current)
        groups
    }

    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current

    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onLongClick = onLongClick,
                onClick = onClick
            )
            .padding(vertical = 2.dp),
        horizontalArrangement = flowHoriz,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        wordGroups.forEach { group ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                group.forEach { tok ->
                    val dur = (tok.endMs - tok.startMs).coerceAtLeast(75L).toFloat()
                    val rawProgress = ((positionMs - tok.startMs).toFloat() / dur).coerceIn(0f, 1f)
                    val isSinging = rawProgress > 0f && rawProgress < 1f

                    val liftPx by animateFloatAsState(
                        targetValue = with(density) { if (isSinging) (-1.5f).dp.toPx() else 0f },
                        animationSpec = NivakMotion.SoftSpring,
                        label = "am_tok_lift"
                    )
                    val tokScale by animateFloatAsState(
                        targetValue = if (isSinging) 1.032f else 1.0f,
                        animationSpec = NivakMotion.SoftSpring,
                        label = "am_tok_scale"
                    )

                    val layout = remember(tok.text, baseStyle) {
                        textMeasurer.measure(text = tok.text, style = baseStyle)
                    }
                    val wDp = with(density) { layout.size.width.toDp() }
                    val hDp = with(density) { layout.size.height.toDp() }

                    Canvas(
                        modifier = Modifier
                            .size(width = wDp + 1.dp, height = hDp + 2.dp)
                            .graphicsLayer {
                                translationY = liftPx
                                scaleX = tokScale
                                scaleY = tokScale
                                transformOrigin = TransformOrigin(0.5f, 0.72f)
                            }
                    ) {
                        val bright = inkColor
                        val dim = inkColor.copy(alpha = if (isDark) 0.35f else 0.28f)
                        val w = layout.size.width.toFloat().coerceAtLeast(1f)
                        val bandPercent = 28f
                        val posPercent = -bandPercent + rawProgress * (100f + bandPercent)
                        val lo = posPercent / 100f
                        val hi = (posPercent + bandPercent) / 100f
                        val bandW = (hi - lo).coerceAtLeast(0.001f)
                        fun colorAt(x: Float): Color =
                            lerp(bright, dim, ((x - lo) / bandW).coerceIn(0f, 1f))

                        val s0 = lo.coerceIn(0.0001f, 0.9995f)
                        val s1 = hi.coerceIn(s0 + 0.0002f, 0.9998f)
                        val brush = Brush.horizontalGradient(
                            0f to colorAt(0f),
                            s0 to colorAt(s0),
                            s1 to colorAt(s1),
                            1f to colorAt(1f),
                            startX = 0f,
                            endX = w
                        )

                        val shadow = if (isSinging && isDark) {
                            val glowStr = kotlin.math.sin(rawProgress * Math.PI).toFloat().coerceIn(0f, 1f)
                            Shadow(
                                color = glowColor.copy(alpha = 0.38f * glowStr),
                                offset = Offset.Zero,
                                blurRadius = 14f
                            )
                        } else null

                        drawText(
                            textLayoutResult = layout,
                            brush = brush,
                            shadow = shadow,
                            topLeft = Offset(0.5f, 1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AppleMusicInstrumentalBreakDots(
    dotColor: Color,
    alignment: LyricAlignment,
    modifier: Modifier = Modifier
) {
    val inf = rememberInfiniteTransition(label = "am_inst_dots")
    val pulse0 by inf.animateFloat(
        initialValue = 0.9f,
        targetValue = 1.2f,
        animationSpec = infiniteRepeatable(
            tween(950, delayMillis = 0, easing = FastOutSlowInEasing),
            RepeatMode.Reverse
        ),
        label = "am_dot_0"
    )
    val pulse1 by inf.animateFloat(
        initialValue = 0.9f,
        targetValue = 1.2f,
        animationSpec = infiniteRepeatable(
            tween(950, delayMillis = 120, easing = FastOutSlowInEasing),
            RepeatMode.Reverse
        ),
        label = "am_dot_1"
    )
    val pulse2 by inf.animateFloat(
        initialValue = 0.9f,
        targetValue = 1.2f,
        animationSpec = infiniteRepeatable(
            tween(950, delayMillis = 240, easing = FastOutSlowInEasing),
            RepeatMode.Reverse
        ),
        label = "am_dot_2"
    )

    val horiz = when (alignment) {
        LyricAlignment.LEFT -> Alignment.Start
        LyricAlignment.CENTER -> Alignment.CenterHorizontally
        LyricAlignment.RIGHT -> Alignment.End
    }

    Box(modifier = modifier, contentAlignment = when (horiz) {
        Alignment.CenterHorizontally -> Alignment.Center
        Alignment.End -> Alignment.CenterEnd
        else -> Alignment.CenterStart
    }) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf(pulse0, pulse1, pulse2).forEach { scale ->
                Canvas(
                    modifier = Modifier
                        .size(11.dp)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                        }
                ) {
                    val alpha = (0.38f + ((scale - 0.9f) / 0.3f) * 0.54f).coerceIn(0.35f, 0.95f)
                    drawCircle(color = dotColor.copy(alpha = alpha))
                }
            }
        }
    }
}
