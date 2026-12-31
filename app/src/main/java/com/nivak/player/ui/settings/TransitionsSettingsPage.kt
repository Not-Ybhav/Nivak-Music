/*
 * NivakPlayer — Unified Playback Transitions Screen (Off / Crossfade / Automix / Crossmix)
 * Morphing 2-up / full-width TransitionModeGrid & dense wave/bass-swap/helix Picture Canvas
 * adapted from YumaPlayer (https://github.com/MuwMx/YumaPlayer, GNU GPL-3.0).
 */

package com.nivak.player.ui.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.nivak.player.domain.model.AppSettings
import com.nivak.player.domain.model.AutoMixStyle
import com.nivak.player.domain.model.CrossmixLength
import com.nivak.player.domain.model.CrossmixStyle
import com.nivak.player.domain.model.CrossmixStyleCategory
import com.nivak.player.domain.model.CrossmixTempoMatch
import com.nivak.player.domain.model.TransitionMode
import com.nivak.player.ui.components.GlassOverlayCard
import com.nivak.player.ui.theme.LocalHasGlobalAmbientBg
import com.nivak.player.ui.theme.LocalPrefersReducedMotion
import com.nivak.player.ui.theme.LocalScrollCurveViewport
import com.nivak.player.ui.theme.M3DottedSlider
import com.nivak.player.ui.theme.NivakSwitch
import com.nivak.player.ui.theme.NivakThemeTokens
import com.nivak.player.ui.theme.pressableScale
import com.nivak.player.ui.theme.rememberNivakHaptics
import com.nivak.player.ui.theme.rememberScrollCurveViewport
import com.nivak.player.ui.theme.scrollCurveItem
import com.nivak.player.ui.theme.scrollCurveViewport
import kotlinx.coroutines.isActive
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

private val GridModes = listOf(
    TransitionMode.CROSSFADE,
    TransitionMode.AUTOMIX,
    TransitionMode.CROSSMIX
)
private val CardGap = 10.dp
private val SmallCardHeight = 136.dp
private val BigStageHeight = 144.dp
private val MinStageHeight = 44.dp
private val CardPadding = 14.dp
private val CardShape = RoundedCornerShape(24.dp)
private val StageShape = RoundedCornerShape(16.dp)
private val CardSpring = spring<Float>(dampingRatio = 0.86f, stiffness = 360f)
private val CrossfadeDurationPresets = listOf(4, 8, 12, 16, 20)

@Composable
fun TransitionsSettingsPage(
    settings: AppSettings,
    autoMixStatusText: String,
    onTransitionModeChange: (TransitionMode) -> Unit,
    onCrossfadeChange: (Int) -> Unit,
    onGaplessChange: (Boolean) -> Unit,
    onAutoMixStyleChange: (AutoMixStyle) -> Unit,
    onAutoMixMixAlbumChange: (Boolean) -> Unit,
    onAutoMixMiniArtChange: (Boolean) -> Unit,
    onOpenAutomixPerformance: () -> Unit,
    onCrossmixLengthChange: (CrossmixLength) -> Unit,
    onCrossmixStyleChange: (CrossmixStyle) -> Unit,
    onCrossmixTempoMatchChange: (CrossmixTempoMatch) -> Unit,
    onCrossmixStuntsChange: (Boolean) -> Unit,
    onCrossmixAlwaysMixChange: (Boolean) -> Unit,
    onTestTransition: () -> Unit = {},
    hasQueueForTest: Boolean = false,
    onBack: () -> Unit
) {
    val tokens = NivakThemeTokens.colors
    val haptics = rememberNivakHaptics()
    val hasAmbient = LocalHasGlobalAmbientBg.current
    val viewport = rememberScrollCurveViewport()

    var lastActiveMode by remember {
        mutableStateOf(
            if (settings.transitionMode != TransitionMode.OFF) settings.transitionMode
            else TransitionMode.CROSSMIX
        )
    }
    LaunchedEffect(settings.transitionMode) {
        if (settings.transitionMode != TransitionMode.OFF) {
            lastActiveMode = settings.transitionMode
        }
    }

    var showStylePickerDialog by remember { mutableStateOf(false) }

    val transitionsEnabled = settings.transitionMode != TransitionMode.OFF
    val durationFloat = when (settings.transitionMode) {
        TransitionMode.CROSSMIX -> settings.crossmixLength.seconds.toFloat()
        TransitionMode.AUTOMIX -> settings.crossfadeSeconds.coerceIn(1, 20).toFloat()
        else -> settings.crossfadeSeconds.coerceIn(1, 20).toFloat()
    }
    val overlapFraction = (0.14f + 0.38f * ((durationFloat - 1f) / 19f)).coerceIn(0.14f, 0.56f)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (hasAmbient) Color.Transparent else tokens.background)
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(tokens.iconCircleBg)
                    .border(0.75.dp, tokens.glassBorder, CircleShape)
                    .pressableScale(pressedScale = 0.88f)
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = tokens.textPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Transitions",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = tokens.textPrimary
                )
            }
        }

        CompositionLocalProvider(LocalScrollCurveViewport provides viewport) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .scrollCurveViewport(viewport),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Master enable switch card (M3 expressive)
                item(key = "tr_master_toggle") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .scrollCurveItem()
                            .clip(CardShape)
                            .background(tokens.surfaceElevated)
                            .border(0.8.dp, tokens.glassBorder, CardShape)
                            .clickable {
                                haptics.tick()
                                if (transitionsEnabled) {
                                    onTransitionModeChange(TransitionMode.OFF)
                                } else {
                                    onTransitionModeChange(lastActiveMode)
                                }
                            }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(tokens.accent.copy(alpha = if (transitionsEnabled) 0.18f else 0.08f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SwapHoriz,
                                contentDescription = null,
                                tint = if (transitionsEnabled) tokens.accent else tokens.textMuted,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Enable transitions",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = tokens.textPrimary
                            )
                            Text(
                                text = if (transitionsEnabled) {
                                    "${settings.transitionMode.displayName} active"
                                } else {
                                    "Off • instant track-to-track playback"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.textMuted
                            )
                        }
                        NivakSwitch(
                            checked = transitionsEnabled,
                            onCheckedChange = { enable ->
                                haptics.tick()
                                if (enable) onTransitionModeChange(lastActiveMode)
                                else onTransitionModeChange(TransitionMode.OFF)
                            }
                        )
                    }
                }

                // Morphing 2-up / Selected Hero Grid (exact YumaPlayer pattern)
                item(key = "tr_mode_grid") {
                    AnimatedVisibility(
                        visible = transitionsEnabled,
                        enter = expandVertically(tween(260)) + fadeIn(tween(220)),
                        exit = shrinkVertically(tween(200)) + fadeOut(tween(150))
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            TransitionModeGrid(
                                selected = settings.transitionMode
                            ) { mode, opened ->
                                val isSel = settings.transitionMode == mode
                                YumaTransitionModeCard(
                                    title = mode.displayName,
                                    selected = isSel,
                                    opened = opened,
                                    onSelect = {
                                        haptics.tick()
                                        onTransitionModeChange(mode)
                                    },
                                    picture = {
                                        val picStyle = when (mode) {
                                            TransitionMode.CROSSFADE -> TransitionVisualKind.Crossfade
                                            TransitionMode.AUTOMIX -> TransitionVisualKind.Automix
                                            TransitionMode.CROSSMIX -> TransitionVisualKind.Crossmix
                                            else -> TransitionVisualKind.Crossfade
                                        }
                                        TransitionPicture(
                                            style = picStyle,
                                            overlap = overlapFraction,
                                            active = isSel,
                                            isPlaying = transitionsEnabled
                                        )
                                    },
                                    options = {
                                        Spacer(modifier = Modifier.height(12.dp))
                                        when (mode) {
                                            TransitionMode.CROSSFADE -> {
                                                FadeDurationOptions(
                                                    description = "Fades the outgoing song down while fading the incoming song up over the selected overlap.",
                                                    durationSeconds = settings.crossfadeSeconds.coerceIn(1, 20),
                                                    onDurationChange = onCrossfadeChange,
                                                    gapless = settings.gaplessPlayback,
                                                    onGaplessChange = onGaplessChange
                                                )
                                            }

                                            TransitionMode.AUTOMIX -> {
                                                FadeDurationOptions(
                                                    description = "Overlaps the outgoing and incoming tracks with smooth volume & phrasing hand-over.",
                                                    durationSeconds = settings.crossfadeSeconds.coerceIn(1, 20),
                                                    onDurationChange = onCrossfadeChange,
                                                    gapless = settings.gaplessPlayback,
                                                    onGaplessChange = onGaplessChange
                                                )
                                            }

                                            TransitionMode.CROSSMIX -> {
                                                Text(
                                                    text = "DJ-style: reads tempo, beats, key, energy and vocals, then picks the best transition and beat-matches",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = tokens.textMuted
                                                )
                                                Spacer(modifier = Modifier.height(14.dp))
                                                Text(
                                                    "Length",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = tokens.textPrimary
                                                )
                                                Text(
                                                    "How long the two songs play together",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = tokens.textMuted
                                                )
                                                Spacer(modifier = Modifier.height(8.dp))
                                                val lengths = listOf(CrossmixLength.SHORT, CrossmixLength.MEDIUM, CrossmixLength.LONG)
                                                TransitionsSegmentedBar(
                                                    options = lengths.map { it.displayName },
                                                    selectedIndex = lengths.indexOf(settings.crossmixLength).coerceIn(0, 2),
                                                    onSelect = { idx ->
                                                        haptics.tick()
                                                        onCrossmixLengthChange(lengths[idx])
                                                    }
                                                )
                                                Spacer(modifier = Modifier.height(14.dp))
                                                Text(
                                                    "Tempo match",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = tokens.textPrimary
                                                )
                                                Text(
                                                    "How far the slower song may be sped up to match beats",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = tokens.textMuted
                                                )
                                                Spacer(modifier = Modifier.height(8.dp))
                                                val tempoModes = CrossmixTempoMatch.entries
                                                TransitionsSegmentedBar(
                                                    options = tempoModes.map { it.displayName },
                                                    selectedIndex = tempoModes.indexOf(settings.crossmixTempoMatch).coerceAtLeast(0),
                                                    onSelect = { idx ->
                                                        haptics.tick()
                                                        onCrossmixTempoMatchChange(tempoModes[idx])
                                                    }
                                                )
                                                Spacer(modifier = Modifier.height(14.dp))
                                                Text(
                                                    "Transition style",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = tokens.textPrimary
                                                )
                                                Text(
                                                    "Let Nivak pick the one that fits each pair, or pin one",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = tokens.textMuted
                                                )
                                                Spacer(modifier = Modifier.height(8.dp))
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(14.dp))
                                                        .background(tokens.surfaceHighest.copy(alpha = 0.7f))
                                                        .pressableScale(0.97f)
                                                        .clickable { showStylePickerDialog = true }
                                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = settings.crossmixStyle.displayName,
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        fontWeight = FontWeight.Medium,
                                                        color = tokens.textPrimary,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    Spacer(modifier = Modifier.width(8.dp))
                                                    Icon(Icons.Rounded.ChevronRight, null, tint = tokens.textMuted, modifier = Modifier.size(18.dp))
                                                }
                                                Spacer(modifier = Modifier.height(10.dp))
                                                TransitionInlineSwitchRow(
                                                    title = "Stunts",
                                                    subtitle = "Backspins, tape stops, risers and drops when energy jumps",
                                                    checked = settings.crossmixStunts,
                                                    onCheckedChange = onCrossmixStuntsChange
                                                )
                                                TransitionInlineSwitchRow(
                                                    title = "Always mix",
                                                    subtitle = "Overlap every change, even when beats don't align",
                                                    checked = settings.crossmixAlwaysMix,
                                                    onCheckedChange = onCrossmixAlwaysMixChange
                                                )

                                                Spacer(modifier = Modifier.height(12.dp))
                                                Column(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(16.dp))
                                                        .background(tokens.surfaceHighest.copy(alpha = 0.45f))
                                                        .padding(14.dp)
                                                ) {
                                                    Text(
                                                        text = "Crossmix status",
                                                        style = MaterialTheme.typography.labelLarge,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = tokens.textPrimary
                                                    )
                                                    Spacer(modifier = Modifier.height(4.dp))
                                                    Text(
                                                        text = autoMixStatusText.ifBlank { "Waiting for next song to plan mix" },
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = tokens.textMuted
                                                    )
                                                    Spacer(modifier = Modifier.height(12.dp))
                                                    Button(
                                                        onClick = {
                                                            haptics.confirm()
                                                            onTestTransition()
                                                        },
                                                        enabled = hasQueueForTest,
                                                        shape = CircleShape,
                                                        colors = ButtonDefaults.buttonColors(
                                                            containerColor = tokens.accent,
                                                            contentColor = tokens.onAccent
                                                        ),
                                                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .pressableScale(0.97f)
                                                    ) {
                                                        Text(
                                                            text = "Test on this song",
                                                            style = MaterialTheme.typography.titleSmall,
                                                            fontWeight = FontWeight.Bold
                                                        )
                                                    }
                                                    Spacer(modifier = Modifier.height(6.dp))
                                                    Text(
                                                        text = "Plans the mix into the next song and jumps just before it",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = tokens.textMuted
                                                    )
                                                }
                                            }

                                            else -> Unit
                                        }
                                    }
                                )
                            }

                            if (settings.transitionMode != TransitionMode.CROSSMIX) {
                                FilledTonalButton(
                                    onClick = {
                                        haptics.confirm()
                                        onTestTransition()
                                    },
                                    shape = CircleShape,
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = tokens.accent.copy(alpha = if (tokens.isDark) 0.22f else 0.16f),
                                        contentColor = tokens.accent
                                    ),
                                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .scrollCurveItem()
                                        .pressableScale(0.97f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PlayArrow,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = if (hasQueueForTest) "Test on this song" else "Test transition (queue 2+ songs)",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                if (autoMixStatusText.isNotBlank()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .scrollCurveItem()
                                            .clip(RoundedCornerShape(18.dp))
                                            .background(tokens.accent.copy(alpha = 0.12f))
                                            .border(0.75.dp, tokens.accent.copy(alpha = 0.30f), RoundedCornerShape(18.dp))
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Rounded.GraphicEq, null, tint = tokens.accent, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Text(
                                            text = autoMixStatusText,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = tokens.textPrimary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                item { Spacer(modifier = Modifier.height(140.dp)) }
            }
        }
    }

    if (showStylePickerDialog) {
        GlassOverlayCard(
            title = "Transition style",
            centeredHeader = true,
            showCloseButton = false,
            onDismiss = { showStylePickerDialog = false }
        ) { dismiss ->
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Let Nivak pick the one that fits each pair, or pin one",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textMuted
                )
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 390.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item(key = "auto_tile", span = { GridItemSpan(2) }) {
                        CrossmixStyleGridTile(
                            label = CrossmixStyle.AUTO.displayName,
                            selected = settings.crossmixStyle == CrossmixStyle.AUTO,
                            onClick = {
                                haptics.tick()
                                onCrossmixStyleChange(CrossmixStyle.AUTO)
                                dismiss()
                            }
                        )
                    }
                    CrossmixStyleCategory.entries.forEach { cat ->
                        val catStyles = CrossmixStyle.entries.filter { it.category == cat }
                        if (catStyles.isNotEmpty()) {
                            item(key = "hdr_${cat.name}", span = { GridItemSpan(2) }) {
                                Text(
                                    text = cat.displayName,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = tokens.accent,
                                    modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
                                )
                            }
                            items(catStyles, key = { it.name }) { style ->
                                CrossmixStyleGridTile(
                                    label = style.displayName,
                                    selected = settings.crossmixStyle == style,
                                    onClick = {
                                        haptics.tick()
                                        onCrossmixStyleChange(style)
                                        dismiss()
                                    }
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = dismiss,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.surfaceHighest, contentColor = tokens.textPrimary),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Close")
                }
            }
        }
    }
}

private class TransitionCardMotion(
    val x: State<Float>,
    val width: State<Float>,
    val row: State<Float>,
    val opened: State<Float>
)

@Composable
private fun TransitionModeGrid(
    selected: TransitionMode,
    modifier: Modifier = Modifier,
    card: @Composable (mode: TransitionMode, opened: State<Float>) -> Unit
) {
    val reducedMotion = LocalPrefersReducedMotion.current
    val spec = if (reducedMotion) snap() else CardSpring
    val wide = if (selected in GridModes) selected else TransitionMode.CROSSMIX
    val side = GridModes.filter { it != wide }
    val motions = GridModes.map { mode ->
        val isWide = mode == wide
        TransitionCardMotion(
            x = animateFloatAsState(if (isWide) 0f else side.indexOf(mode) * 0.5f, spec, label = "cardX_${mode.name}"),
            width = animateFloatAsState(if (isWide) 1f else 0.5f, spec, label = "cardW_${mode.name}"),
            row = animateFloatAsState(if (isWide) 1f else 0f, spec, label = "cardR_${mode.name}"),
            opened = animateFloatAsState(if (mode == selected) 1f else 0f, spec, label = "cardO_${mode.name}")
        )
    }

    Layout(
        content = { GridModes.forEachIndexed { i, mode -> card(mode, motions[i].opened) } },
        modifier = modifier.fillMaxWidth()
    ) { measurables, constraints ->
        val total = constraints.maxWidth
        val gap = CardGap.roundToPx()
        val rowStep = (SmallCardHeight + CardGap).toPx()
        val placeables = measurables.mapIndexed { i, measurable ->
            val width = (motions[i].width.value * (total + gap) - gap).roundToInt().coerceIn(1, total)
            measurable.measure(Constraints.fixedWidth(width))
        }
        val tops = motions.map { (it.row.value * rowStep).roundToInt() }
        val height = placeables.indices.maxOf { tops[it] + placeables[it].height }
        layout(total, height) {
            placeables.forEachIndexed { i, placeable ->
                placeable.place(
                    x = (motions[i].x.value * (total + gap)).roundToInt(),
                    y = tops[i],
                    zIndex = if (GridModes[i] == wide) 1f else 0f
                )
            }
        }
    }
}

@Composable
private fun YumaTransitionModeCard(
    title: String,
    selected: Boolean,
    opened: State<Float>,
    onSelect: () -> Unit,
    picture: @Composable () -> Unit,
    options: @Composable ColumnScope.() -> Unit
) {
    val tokens = NivakThemeTokens.colors
    val stageBg = tokens.surfaceHighest.copy(alpha = 0.42f)

    Layout(
        contents = listOf(
            {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 2.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (selected) tokens.accent else tokens.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "SELECTED",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = tokens.accent,
                        maxLines = 1,
                        modifier = Modifier.graphicsLayer { alpha = opened.value.coerceIn(0f, 1f) }
                    )
                }
            },
            {
                Box(
                    modifier = Modifier
                        .clip(StageShape)
                        .background(stageBg)
                ) {
                    picture()
                }
            },
            {
                Column {
                    AnimatedVisibility(
                        visible = selected,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        Column(content = options)
                    }
                }
            }
        ),
        modifier = Modifier
            .semantics {
                this.selected = selected
                this.role = Role.RadioButton
            }
            .clip(CardShape)
            .background(tokens.surfaceElevated)
            .border(
                width = if (selected) 1.2.dp else 0.8.dp,
                color = if (selected) tokens.accent.copy(alpha = 0.55f) else tokens.glassBorder,
                shape = CardShape
            )
            .clickable(enabled = !selected, onClick = onSelect)
    ) { (header, stage, extras), constraints ->
        val pad = CardPadding.roundToPx()
        val space = 10.dp.roundToPx()
        val inner = (constraints.maxWidth - pad * 2).coerceAtLeast(0)
        val headerPlaceable = header.first().measure(Constraints(maxWidth = inner))
        val smallStage = (SmallCardHeight.roundToPx() - pad * 2 - headerPlaceable.height - space)
            .coerceAtLeast(MinStageHeight.roundToPx())
        val open = opened.value
        val stageHeight = (smallStage + (BigStageHeight.roundToPx() - smallStage) * open)
            .roundToInt()
            .coerceAtLeast(1)
        val stagePlaceable = stage.first().measure(Constraints.fixed(inner, stageHeight))
        val extrasPlaceable = extras.firstOrNull()?.measure(Constraints(maxWidth = inner))
        val stageTop = pad + headerPlaceable.height + space
        val height = stageTop + stageHeight + (extrasPlaceable?.height ?: 0) + pad
        layout(constraints.maxWidth, height) {
            headerPlaceable.place(pad, pad)
            stagePlaceable.place(pad, stageTop)
            extrasPlaceable?.place(pad, stageTop + stageHeight)
        }
    }
}

private enum class TransitionVisualKind { Crossfade, Automix, Crossmix }

@Composable
private fun TransitionPicture(
    style: TransitionVisualKind,
    overlap: Float,
    active: Boolean,
    isPlaying: Boolean,
    modifier: Modifier = Modifier
) {
    val tokens = NivakThemeTokens.colors
    val reducedMotion = LocalPrefersReducedMotion.current
    val span by animateFloatAsState(
        targetValue = overlap,
        animationSpec = if (reducedMotion) snap() else spring(dampingRatio = 0.85f, stiffness = 200f),
        label = "overlap_${style.name}"
    )
    val on by animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = if (reducedMotion) snap() else tween(450),
        label = "active_${style.name}"
    )
    val accent = lerp(tokens.textMuted, tokens.accent, on)
    val tools = remember { TransitionPictureTools() }

    var animTimeSec by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(active, isPlaying, reducedMotion) {
        if (!active || !isPlaying || reducedMotion) return@LaunchedEffect
        var prev = withFrameNanos { it }
        while (isActive) {
            withFrameNanos { now ->
                val dt = ((now - prev) / 1_000_000_000f).coerceIn(0f, 0.05f)
                prev = now
                animTimeSec += dt
            }
        }
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        tools.fitTo(density)
        val t = animTimeSec
        val left = (size.width * 0.06f).coerceIn(10.dp.toPx(), 22.dp.toPx())
        val right = size.width - left
        val wide = (right - left).coerceAtLeast(1f)
        val shape = PictureShape(
            left = left,
            right = right,
            cy = size.height / 2f,
            half = size.height * 0.30f,
            fadeStart = left + wide * (1f - span) / 2f,
            fade = (wide * span).coerceAtLeast(1f),
            linearBlend = style == TransitionVisualKind.Crossfade
        )
        val sweep = left + ((t * 0.16f) % 1f * 1.3f - 0.15f) * wide
        val level = (0.5f + 0.5f * sin(t * 2.4f))
        val punch = (0.5f + 0.5f * sin(t * 3.8f))
        val breath = 0.94f + 0.08f * level * on

        drawWaveBars(shape, accent, sweep, glow = on, breath = breath)
        when (style) {
            TransitionVisualKind.Crossfade -> Unit
            TransitionVisualKind.Automix -> drawBassSwap(tools, shape, accent, t, on, level)
            TransitionVisualKind.Crossmix -> drawKnot(tools, shape, accent, t, on, punch)
        }
        drawCrossLines(tools, shape, accent, alpha = 0.5f + 0.3f * on)
    }
}

private class PictureShape(
    val left: Float,
    val right: Float,
    val cy: Float,
    val half: Float,
    val fadeStart: Float,
    val fade: Float,
    val linearBlend: Boolean
) {
    val mid = left + (right - left) / 2f

    fun opening(x: Float): Float {
        val p = ((x - fadeStart) / fade).coerceIn(0f, 1f)
        val eased = if (linearBlend) 0.35f * p + 0.65f * smoothStep(p) else smootherStep(p)
        return 1f - 2f * eased
    }
}

private class TransitionPictureTools {
    val upper = Path()
    val lower = Path()
    val strands = List(3) { Path() }
    var line = Stroke(1f)
        private set
    var haze = Stroke(1f)
        private set
    var strand = Stroke(1f)
        private set
    var strandHaze = Stroke(1f)
        private set
    private var fittedDensity = 0f
    private var glow: Brush? = null
    private var glowCenter = Offset.Zero
    private var glowRadius = 0f
    private var glowColor = Color.Unspecified

    fun fitTo(density: Float) {
        if (density == fittedDensity) return
        fittedDensity = density
        line = Stroke(1.6f * density, cap = StrokeCap.Round)
        haze = Stroke(5f * density, cap = StrokeCap.Round)
        strand = Stroke(1.1f * density, cap = StrokeCap.Round)
        strandHaze = Stroke(6f * density, cap = StrokeCap.Round)
    }

    fun glowAt(center: Offset, radius: Float, color: Color): Brush {
        val cached = glow
        if (cached != null && center == glowCenter && radius == glowRadius && color == glowColor) {
            return cached
        }
        glowCenter = center
        glowRadius = radius
        glowColor = color
        return Brush.radialGradient(
            0f to color,
            0.45f to color.copy(alpha = 0.35f),
            1f to Color.Transparent,
            center = center,
            radius = radius
        ).also { glow = it }
    }
}

private fun DrawScope.drawWaveBars(
    shape: PictureShape,
    color: Color,
    sweep: Float,
    glow: Float,
    breath: Float
) {
    val step = 4.5.dp.toPx()
    val barWidth = 1.8.dp.toPx()
    val wide = shape.right - shape.left
    val count = ((wide - step) / step).toInt().coerceAtLeast(1)
    val start = shape.left + (wide - count * step) / 2f
    val sweepWidth = wide * 0.08f
    val tiny = 0.8.dp.toPx()
    for (i in 0..count) {
        val x = start + i * step
        val u = (x - shape.left) / wide
        val open = abs(shape.opening(x))
        val loud = barLevel(i, if (x < shape.mid) 0f else 2.9f)
        val near = if (glow > 0.01f) exp(-sq((x - sweep) / sweepWidth)) * glow else 0f
        val edge = smoothStep((u / 0.08f).coerceIn(0f, 1f)) * smoothStep(((1f - u) / 0.08f).coerceIn(0f, 1f))
        val reach = max(shape.half * open * loud * (breath + 0.14f * near), tiny)
        val alpha = ((0.22f + 0.5f * open) * edge + 0.35f * near).coerceAtMost(1f)
        drawLine(
            color = color.copy(alpha = alpha),
            start = Offset(x, shape.cy - reach),
            end = Offset(x, shape.cy + reach),
            strokeWidth = barWidth,
            cap = StrokeCap.Round
        )
    }
}

private fun DrawScope.drawCrossLines(tools: TransitionPictureTools, shape: PictureShape, color: Color, alpha: Float) {
    drawCrossLine(tools, tools.upper, shape, color, sign = 1f, alpha = alpha)
    drawCrossLine(tools, tools.lower, shape, color, sign = -1f, alpha = alpha)
}

private fun DrawScope.drawCrossLine(
    tools: TransitionPictureTools,
    path: Path,
    shape: PictureShape,
    color: Color,
    sign: Float,
    alpha: Float
) {
    val step = 1.5.dp.toPx()
    path.reset()
    var x = shape.left
    path.moveTo(x, shape.cy - sign * shape.half * shape.opening(x))
    while (x < shape.right) {
        x = min(x + step, shape.right)
        path.lineTo(x, shape.cy - sign * shape.half * shape.opening(x))
    }
    drawPath(path, color.copy(alpha = alpha * 0.12f), style = tools.haze)
    drawPath(path, color.copy(alpha = alpha), style = tools.line)
}

private fun DrawScope.drawBassSwap(
    tools: TransitionPictureTools,
    shape: PictureShape,
    color: Color,
    time: Float,
    on: Float,
    level: Float
) {
    val reach = shape.fade * 0.6f + 8.dp.toPx()
    val radius = max(shape.fade * 0.42f, size.height * 0.38f)
    val phase = if (on > 0.01f) (time * 0.36f) % 1f else 0.5f
    val handoffX = shape.mid + (smoothStep(phase) * 2f - 1f) * reach * 0.7f * on
    val handoffFade = if (on > 0.01f) sin(phase * PI.toFloat()).coerceAtLeast(0f) else 1f
    val light = (0.07f + 0.14f * on + 0.14f * level * on) * (1f - on + on * handoffFade)

    translate(left = handoffX, top = shape.cy) {
        drawCircle(tools.glowAt(Offset.Zero, radius, color), radius, Offset.Zero, alpha = light)
    }

    val step = 1.5.dp.toPx()
    val breath = 1f + 0.14f * level * on
    val swell = 0.92f + 0.08f * sin(time * 2.1f) * on
    val amp = shape.half * 0.56f * breath * swell

    for (k in 0..1) {
        val path = tools.strands[k]
        val sign = if (k == 0) 1f else -1f
        val drift = if (k == 0) 0f else 0.35f * on
        path.reset()
        var x = shape.mid - reach
        path.moveTo(x, shape.cy)
        while (x < shape.mid + reach) {
            x = min(x + step, shape.mid + reach)
            val d = (x - shape.mid) / reach
            val bell = sq(1f - d * d)
            val wave = sin(d * PI.toFloat() + drift * sin(time * 1.4f))
            path.lineTo(x, shape.cy + sign * amp * bell * wave)
        }
        drawPath(path, color.copy(alpha = 0.05f + 0.06f * on), style = tools.strandHaze)
        drawPath(path, color.copy(alpha = 0.16f + 0.24f * on), style = tools.strand)
    }
}

private fun DrawScope.drawKnot(
    tools: TransitionPictureTools,
    shape: PictureShape,
    color: Color,
    time: Float,
    on: Float,
    punch: Float
) {
    val center = Offset(shape.mid, shape.cy)
    val radius = max(shape.fade * 0.5f, size.height * 0.45f)
    val light = 0.08f + 0.10f * on + 0.18f * punch * on
    drawCircle(tools.glowAt(center, radius, color), radius, center, alpha = light)

    val reach = shape.fade * 0.55f + 8.dp.toPx()
    val step = 1.5.dp.toPx()
    tools.strands.forEachIndexed { k, path ->
        path.reset()
        val phase = k * 2.0944f + time * 1.4f
        var x = shape.mid - reach
        path.moveTo(x, shape.cy)
        while (x < shape.mid + reach) {
            x = min(x + step, shape.mid + reach)
            val d = (x - shape.mid) / reach
            val bell = sq(1f - d * d)
            path.lineTo(x, shape.cy + shape.half * 0.5f * bell * sin(d * 7.5f + phase))
        }
        drawPath(path, color.copy(alpha = 0.06f + 0.05f * on), style = tools.strandHaze)
        drawPath(path, color.copy(alpha = 0.18f + 0.22f * on), style = tools.strand)
    }
}

private fun barLevel(index: Int, seed: Float): Float {
    val swell = 0.5f + 0.5f * sin(index * 0.31f + seed)
    val ripple = 0.5f + 0.5f * sin(index * 0.83f + seed * 1.7f)
    return 0.38f + 0.36f * swell + 0.16f * ripple + 0.1f * grain(index + (seed * 100f).toInt())
}

private fun grain(index: Int): Float {
    var h = index * 374761393 + 668265263
    h = (h xor (h ushr 13)) * 1274126177
    return ((h xor (h ushr 16)) and 0xFFFF) / 65535f
}

private fun sq(x: Float) = x * x
private fun smoothStep(x: Float) = x * x * (3f - 2f * x)
private fun smootherStep(x: Float) = x * x * x * (x * (x * 6f - 15f) + 10f)

@Composable
private fun TransitionsSegmentedBar(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit
) {
    val tokens = NivakThemeTokens.colors
    val clamped = selectedIndex.coerceIn(0, (options.size - 1).coerceAtLeast(0))
    val offset by animateFloatAsState(
        targetValue = clamped.toFloat(),
        animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "crossmix_seg"
    )
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(tokens.surfaceHighest)
            .padding(4.dp)
    ) {
        val tabW = maxWidth / options.size.coerceAtLeast(1)
        Box(
            modifier = Modifier
                .size(width = tabW, height = 36.dp)
                .offset { IntOffset((tabW.toPx() * offset).roundToInt(), 0) }
                .clip(RoundedCornerShape(12.dp))
                .background(tokens.accent)
        )
        Row(modifier = Modifier.fillMaxWidth()) {
            options.forEachIndexed { idx, label ->
                val isSel = idx == clamped
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(36.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSelect(idx) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSel) tokens.onAccent else tokens.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun TransitionInlineSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val tokens = NivakThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = tokens.textPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = tokens.textMuted)
        }
        Spacer(modifier = Modifier.width(12.dp))
        NivakSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun FadeDurationOptions(
    description: String,
    durationSeconds: Int,
    onDurationChange: (Int) -> Unit,
    gapless: Boolean,
    onGaplessChange: (Boolean) -> Unit
) {
    val tokens = NivakThemeTokens.colors
    val haptics = rememberNivakHaptics()
    val sec = durationSeconds.coerceIn(1, 20)

    Text(
        text = description,
        style = MaterialTheme.typography.bodySmall,
        color = tokens.textMuted
    )
    Spacer(modifier = Modifier.height(12.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "Transition duration",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = tokens.textPrimary
        )
        Text(
            text = "${sec}s",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = tokens.accent
        )
    }
    Spacer(modifier = Modifier.height(8.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        CrossfadeDurationPresets.forEach { preset ->
            val activePreset = sec == preset
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        if (activePreset) tokens.accent.copy(alpha = 0.22f) else tokens.surfaceHighest.copy(alpha = 0.55f)
                    )
                    .border(
                        width = if (activePreset) 1.dp else 0.dp,
                        color = if (activePreset) tokens.accent else Color.Transparent,
                        shape = RoundedCornerShape(12.dp)
                    )
                    .pressableScale(0.94f)
                    .clickable {
                        haptics.tick()
                        onDurationChange(preset)
                    }
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "${preset}s",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (activePreset) FontWeight.Bold else FontWeight.Medium,
                    color = if (activePreset) tokens.accent else tokens.textSecondary
                )
            }
        }
    }
    Spacer(modifier = Modifier.height(6.dp))
    M3DottedSlider(
        value = sec.toFloat(),
        onValueChange = { onDurationChange(it.roundToInt().coerceIn(1, 20)) },
        valueRange = 1f..20f
    )
    Spacer(modifier = Modifier.height(8.dp))
    TransitionInlineSwitchRow(
        title = "Keep gapless albums intact",
        subtitle = "Play back-to-back album tracks without fading",
        checked = gapless,
        onCheckedChange = onGaplessChange
    )
}

@Composable
private fun CrossmixStyleGridTile(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val tokens = NivakThemeTokens.colors
    val shape = RoundedCornerShape(14.dp)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(shape)
            .background(if (selected) tokens.accent.copy(alpha = 0.20f) else tokens.surfaceHighest.copy(alpha = 0.65f))
            .border(
                width = if (selected) 1.25.dp else 0.75.dp,
                color = if (selected) tokens.accent else tokens.glassBorder,
                shape = shape
            )
            .pressableScale(0.95f)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) tokens.accent else tokens.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
