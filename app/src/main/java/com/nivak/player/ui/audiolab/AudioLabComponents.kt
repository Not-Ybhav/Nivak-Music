package com.nivak.player.ui.audiolab

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.nivak.player.player.audio.lab.AudioLabEqSettings
import com.nivak.player.player.audio.lab.AudioLabSoundProfiles
import com.nivak.player.player.audio.lab.AudioLabState
import com.nivak.player.player.audio.lab.AudioTap
import com.nivak.player.player.audio.lab.SpectrumAnalyzer
import com.nivak.player.player.audio.lab.StageSettings
import com.nivak.player.player.audio.lab.lowMidHighAverages
import com.nivak.player.ui.audiolab.stage.DefaultCameraPitch
import com.nivak.player.ui.audiolab.stage.DefaultCameraYaw
import com.nivak.player.ui.audiolab.stage.StageView
import com.nivak.player.ui.audiolab.stage.drawStageRoom
import com.nivak.player.ui.audiolab.stage.rememberStageCanvasPalette
import com.nivak.player.ui.theme.LocalHasGlobalAmbientBg
import com.nivak.player.ui.theme.LocalPrefersReducedMotion
import com.nivak.player.ui.theme.LocalScrollCurveViewport
import com.nivak.player.ui.theme.M3DottedSlider
import com.nivak.player.ui.theme.NivakSwitch
import com.nivak.player.ui.theme.NivakThemeTokens
import com.nivak.player.ui.theme.pressableScale
import com.nivak.player.ui.theme.rememberScrollCurveViewport
import com.nivak.player.ui.theme.scrollCurveItem
import com.nivak.player.ui.theme.scrollCurveViewport
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

internal val LabCardShape = RoundedCornerShape(22.dp)

@Composable
fun ListenToAudioTap(active: Boolean) {
    DisposableEffect(active) {
        if (active) AudioTap.listen()
        onDispose {
            if (active) AudioTap.stopListening()
        }
    }
}

@Composable
internal fun AudioLabSubShell(
    title: String,
    onBack: () -> Unit,
    actions: @Composable () -> Unit = {},
    content: LazyListScope.() -> Unit,
) {
    val tokens = NivakThemeTokens.colors
    val hasAmbient = LocalHasGlobalAmbientBg.current
    val viewport = rememberScrollCurveViewport()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (hasAmbient) Color.Transparent else tokens.background),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(tokens.iconCircleBg)
                    .border(0.75.dp, tokens.glassBorder, CircleShape)
                    .pressableScale(pressedScale = 0.88f)
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = tokens.textPrimary,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = tokens.textPrimary,
                modifier = Modifier.weight(1f),
            )
            actions()
        }

        CompositionLocalProvider(LocalScrollCurveViewport provides viewport) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .scrollCurveViewport(viewport),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                content()
                item(key = "lab_bottom_spacer") {
                    Spacer(modifier = Modifier.height(144.dp))
                }
            }
        }
    }
}

@Composable
internal fun AudioLabCard(
    modifier: Modifier = Modifier,
    borderColor: Color? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val tokens = NivakThemeTokens.colors
    val hasAmbient = LocalHasGlobalAmbientBg.current
    val bg = if (hasAmbient) tokens.surfaceElevated.copy(alpha = 0.72f) else tokens.surfaceElevated
    val border = borderColor ?: tokens.glassBorder
    val base = modifier
        .fillMaxWidth()
        .scrollCurveItem()
        .clip(LabCardShape)
        .background(bg)
        .border(0.8.dp, border, LabCardShape)
    val clickableMod = if (onClick != null) {
        base
            .pressableScale(pressedScale = 0.98f)
            .clickable(onClick = onClick)
    } else {
        base
    }
    Column(
        modifier = clickableMod.padding(16.dp),
        content = content,
    )
}

@Composable
internal fun LabSectionHeading(title: String) {
    val tokens = NivakThemeTokens.colors
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = tokens.textSecondary,
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
    )
}

@Composable
internal fun LabSwitchRow(
    title: String,
    subtitle: String? = null,
    icon: (@Composable () -> Unit)? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val tokens = NivakThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (checked) tokens.accent.copy(alpha = 0.16f) else tokens.surfaceHighest),
                contentAlignment = Alignment.Center,
            ) {
                icon()
            }
            Spacer(modifier = Modifier.width(12.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = tokens.textPrimary,
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textMuted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        NivakSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
internal fun LabSliderRow(
    title: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    valueText: String,
    onValueChange: (Float) -> Unit,
) {
    val tokens = NivakThemeTokens.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = tokens.textPrimary,
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = tokens.accent,
                textAlign = TextAlign.End,
                modifier = Modifier.widthIn(min = 56.dp),
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        M3DottedSlider(
            value = value.coerceIn(range),
            onValueChange = onValueChange,
            valueRange = range,
        )
    }
}

private const val SpectrumBandCount = 28
private val HeroSpectrumBands = DoubleArray(SpectrumBandCount) { index ->
    32.0 * (16_000.0 / 32.0).pow(index / (SpectrumBandCount - 1).toDouble())
}

private data class SignalChainNode(
    val id: String,
    val label: String,
    val onClick: () -> Unit,
)

@Composable
fun AudioLabSpectrumHero(
    state: AudioLabState,
    bypassed: Boolean,
    isPlaying: Boolean,
    onToggleBypass: () -> Unit,
    onNavigateEq: () -> Unit,
    onNavigateStage: () -> Unit,
    onNavigateFx: () -> Unit,
    onNavigatePitchSpeed: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val tokens = NivakThemeTokens.colors
    val reducedMotion = LocalPrefersReducedMotion.current
    val analyzer = remember { SpectrumAnalyzer(bands = HeroSpectrumBands) }
    val frameTick = remember { mutableFloatStateOf(0f) }
    val lastTick = remember { floatArrayOf(-1f) }

    val shouldAnimate = isPlaying && !reducedMotion
    LaunchedEffect(shouldAnimate) {
        if (!shouldAnimate) {
            frameTick.floatValue = 0f
            lastTick[0] = -1f
            return@LaunchedEffect
        }
        val startNanos = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                frameTick.floatValue = (now - startNanos) / 1_000_000_000f
            }
        }
    }

    val activeNodes = remember(state, onNavigateEq, onNavigateStage, onNavigateFx, onNavigatePitchSpeed) {
        buildList {
            if (state.eq.enabled) add(SignalChainNode("eq", "Equalizer", onNavigateEq))
            if (state.stage.enabled) add(SignalChainNode("stage", "Stage", onNavigateStage))
            if (state.reverb.enabled) add(SignalChainNode("reverb", "Reverb", onNavigateFx))
            if (state.eightD.enabled) add(SignalChainNode("eight_d", "8D Audio", onNavigateFx))
            if (state.loudness.enabled) add(SignalChainNode("loudness", "Loudness & Dynamics", onNavigateFx))
            if (state.spatial.enabled) add(SignalChainNode("spatial", "Spatial Audio", onNavigateFx))
            if (state.speedPitch.enabled) add(SignalChainNode("speed_pitch", "Pitch & Speed", onNavigatePitchSpeed))
        }
    }
    val hasActiveChain = activeNodes.isNotEmpty()

    AudioLabCard(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val dotColor by animateColorAsState(
                    targetValue = when {
                        bypassed -> Color(0xFFEF4444)
                        hasActiveChain -> tokens.accent
                        else -> tokens.textMuted.copy(alpha = 0.55f)
                    },
                    animationSpec = if (reducedMotion) snap() else tween(240),
                    label = "dspDotColor",
                )
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(dotColor),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "DSP Engine",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = tokens.textPrimary,
                )
            }

            val bypassBg by animateColorAsState(
                targetValue = if (bypassed) Color(0xFFEF4444).copy(alpha = 0.22f) else tokens.surfaceHighest,
                animationSpec = if (reducedMotion) snap() else tween(200),
                label = "bypassBg",
            )
            val bypassFg = if (bypassed) Color(0xFFFCA5A5) else tokens.textSecondary
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .pressableScale(pressedScale = 0.94f)
                    .clickable(onClick = onToggleBypass)
                    .background(bypassBg)
                    .border(
                        0.75.dp,
                        if (bypassed) Color(0xFFEF4444).copy(alpha = 0.5f) else tokens.glassBorder,
                        RoundedCornerShape(50),
                    )
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Text(
                    text = if (bypassed) "Bypass active" else "A/B Bypass",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = bypassFg,
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(72.dp),
        ) {
            val tick = frameTick.floatValue
            if (shouldAnimate && tick != lastTick[0]) {
                analyzer.update()
                lastTick[0] = tick
            }

            val usableWidth = size.width.coerceAtLeast(1f)
            val maxBarHeight = size.height.coerceAtLeast(1f)
            val slotWidth = usableWidth / SpectrumBandCount
            val barWidth = (slotWidth * 0.56f).coerceAtLeast(2.dp.toPx())
            val corner = CornerRadius(barWidth * 0.5f, barWidth * 0.5f)
            val activeBrush = if (shouldAnimate && !bypassed) {
                Brush.verticalGradient(
                    colors = listOf(
                        tokens.accent.copy(alpha = 0.90f),
                        tokens.accent.copy(alpha = 0.24f),
                    ),
                    startY = 0f,
                    endY = size.height,
                )
            } else {
                null
            }
            val mutedColor = if (bypassed) {
                tokens.textMuted.copy(alpha = 0.22f)
            } else {
                tokens.accent.copy(alpha = 0.22f)
            }

            val levels = analyzer.levels
            for (i in 0 until SpectrumBandCount) {
                val normalized = if (shouldAnimate && !bypassed) {
                    ((levels[i] + 66f) / 60f).coerceIn(0.08f, 1f)
                } else {
                    0.08f
                }
                val barHeight = (maxBarHeight * normalized).coerceAtLeast(barWidth)
                val x = i * slotWidth + (slotWidth - barWidth) * 0.5f
                val y = size.height - barHeight
                if (activeBrush != null) {
                    drawRoundRect(
                        brush = activeBrush,
                        topLeft = Offset(x, y),
                        size = Size(barWidth, barHeight),
                        cornerRadius = corner,
                    )
                } else {
                    drawRoundRect(
                        color = mutedColor,
                        topLeft = Offset(x, y),
                        size = Size(barWidth, barHeight),
                        cornerRadius = corner,
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (activeNodes.isEmpty()) {
                item(key = "idle") {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(tokens.surfaceHighest.copy(alpha = 0.72f))
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    ) {
                        Text(
                            text = "Direct output",
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.textMuted,
                        )
                    }
                }
            } else {
                items(items = activeNodes, key = { it.id }) { node ->
                    val nodeBg = if (bypassed) tokens.surfaceHighest.copy(alpha = 0.55f) else tokens.accent.copy(alpha = 0.18f)
                    val nodeFg = if (bypassed) tokens.textMuted else tokens.accent
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable(onClick = node.onClick)
                            .background(nodeBg)
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    ) {
                        Text(
                            text = node.label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = nodeFg,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AudioLabSoundProfilesRow(
    activeProfileId: String?,
    bypassed: Boolean,
    onSelectProfile: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = NivakThemeTokens.colors
    val reducedMotion = LocalPrefersReducedMotion.current
    val chipShape = RoundedCornerShape(50)

    LazyRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(items = AudioLabSoundProfiles.All, key = { it.id }) { profile ->
            val selected = !bypassed && profile.id == activeProfileId
            val bg by animateColorAsState(
                targetValue = if (selected) tokens.chipActiveBg else tokens.surfaceElevated,
                animationSpec = if (reducedMotion) snap() else tween(200),
                label = "profileChipBg",
            )
            val fg = if (selected) tokens.chipActiveFg else tokens.textSecondary
            val borderColor = if (selected) tokens.accent.copy(alpha = 0.65f) else tokens.glassBorder

            Box(
                modifier = Modifier
                    .clip(chipShape)
                    .pressableScale(pressedScale = 0.94f)
                    .clickable { onSelectProfile(profile.id) }
                    .background(bg)
                    .border(0.85.dp, borderColor, chipShape)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            ) {
                Text(
                    text = profile.name,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = fg,
                )
            }
        }
    }
}

@Composable
internal fun StageHubCard(
    enabled: Boolean,
    presetLabel: String,
    sourcesCount: Int,
    onClick: () -> Unit,
    sketch: @Composable () -> Unit,
) {
    val tokens = NivakThemeTokens.colors
    AudioLabCard(onClick = onClick) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 96.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Stage",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = tokens.textPrimary,
                    )
                    StatusPill(active = enabled)
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "$presetLabel · $sourcesCount sources",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    color = if (enabled) tokens.accent else tokens.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "3D spatial audio & room acoustic engine",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textMuted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(12.dp))
            sketch()
        }
    }
}

@Composable
internal fun AudioPassHubCard(
    statusLabel: String,
    subtitle: String,
    active: Boolean,
    onClick: () -> Unit,
    sketch: @Composable () -> Unit,
) {
    val tokens = NivakThemeTokens.colors
    AudioLabCard(onClick = onClick) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 76.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Audio Pass",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = tokens.textPrimary,
                    )
                    StatusBadgePill(label = statusLabel, active = active)
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (active) tokens.accent else tokens.textMuted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(12.dp))
            sketch()
        }
    }
}

@Composable
internal fun SummarySketchCard(
    title: String,
    subtitle: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    sketch: @Composable () -> Unit,
) {
    val tokens = NivakThemeTokens.colors
    AudioLabCard(modifier = modifier.heightIn(min = 128.dp), onClick = onClick) {
        sketch()
        Spacer(Modifier.height(8.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = tokens.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (active) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(tokens.accent),
                )
            }
        }
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = if (active) tokens.accent else tokens.textMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun StatusPill(active: Boolean) {
    StatusBadgePill(
        label = if (active) "Enabled" else "Disabled",
        active = active,
    )
}

@Composable
internal fun StatusBadgePill(
    label: String,
    active: Boolean,
) {
    val tokens = NivakThemeTokens.colors
    val bg = if (active) tokens.accent.copy(alpha = 0.16f) else tokens.surfaceHighest
    val fg = if (active) tokens.accent else tokens.textMuted
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

internal fun stagePresetLabel(presetId: String?): String = when (presetId) {
    "studio" -> "Studio"
    "living" -> "Living Room"
    "front_row" -> "Front Row"
    "on_stage" -> "On Stage"
    "around" -> "Around"
    "hall" -> "Concert Hall"
    else -> "Custom"
}

@Composable
fun EqualizerSketch(
    eq: AudioLabEqSettings,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
) {
    val tokens = NivakThemeTokens.colors
    val reducedMotion = LocalPrefersReducedMotion.current
    val scratch = remember { FloatArray(512) }
    val pulseTick = remember { mutableFloatStateOf(0f) }
    val punchState = remember { floatArrayOf(0f, -1f) }

    val shouldAnimate = eq.enabled && isPlaying && !reducedMotion
    LaunchedEffect(shouldAnimate) {
        if (!shouldAnimate) {
            pulseTick.floatValue = 0f
            punchState[0] = 0f
            punchState[1] = -1f
            return@LaunchedEffect
        }
        val startNanos = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                pulseTick.floatValue = (now - startNanos) / 1_000_000_000f
            }
        }
    }

    val (lowTarget, midTarget, highTarget) = remember(eq) {
        if (eq.enabled) eq.lowMidHighAverages() else Triple(0f, 0f, 0f)
    }
    val low by animateFloatAsState(lowTarget, label = "eqLow")
    val mid by animateFloatAsState(midTarget, label = "eqMid")
    val high by animateFloatAsState(highTarget, label = "eqHigh")

    Canvas(modifier = modifier) {
        val t = pulseTick.floatValue
        if (shouldAnimate && t != punchState[1]) {
            val raw = AudioTap.level(scratch)
            val rate = if (raw > punchState[0]) 0.5f else 0.12f
            punchState[0] += (raw - punchState[0]) * rate
            punchState[1] = t
        }
        val punch = if (shouldAnimate) punchState[0] else 0f

        val panel = size.height * 0.92f
        val origin = Offset((size.width - panel) * 0.5f, (size.height - panel) * 0.5f)
        val panelStroke = 2.dp.toPx()
        val trackStroke = 2.4.dp.toPx()
        val thumbRadius = 5.dp.toPx()
        val frameColor = tokens.textMuted.copy(alpha = 0.28f)
        val activeColor = if (eq.enabled) tokens.accent else tokens.textMuted.copy(alpha = 0.55f)

        rotate(-14f, pivot = Offset(origin.x + panel * 0.5f, origin.y + panel * 0.5f)) {
            drawRoundRect(
                color = frameColor,
                topLeft = origin,
                size = Size(panel, panel),
                cornerRadius = CornerRadius(panel * 0.2f),
                style = Stroke(panelStroke),
            )
            val gains = floatArrayOf(low, mid, high)
            for (i in 0..2) {
                val x = origin.x + panel * (0.26f + i * 0.24f)
                val top = origin.y + panel * 0.18f
                val bottom = origin.y + panel * 0.82f
                drawLine(frameColor, Offset(x, top), Offset(x, bottom), trackStroke, StrokeCap.Round)
                val bob = punch * 3.5.dp.toPx() * sin(t * 9f + i * 2f)
                val y = ((top + bottom) * 0.5f - gains[i] * (bottom - top) * 0.5f + bob)
                    .coerceIn(top, bottom)
                drawCircle(tokens.surfaceElevated, thumbRadius, Offset(x, y))
                drawCircle(activeColor, thumbRadius, Offset(x, y), style = Stroke(trackStroke))
            }
        }
    }
}

@Composable
fun FxSketch(
    activeCount: Int,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
) {
    val tokens = NivakThemeTokens.colors
    val reducedMotion = LocalPrefersReducedMotion.current
    val sweepState = remember { mutableFloatStateOf(0f) }

    val isActive = activeCount > 0
    val glow by animateFloatAsState(
        targetValue = if (isActive) 1f else 0f,
        animationSpec = if (reducedMotion) snap() else tween(500),
        label = "fxGlow",
    )

    val shouldAnimate = isActive && isPlaying && !reducedMotion
    LaunchedEffect(shouldAnimate) {
        if (!shouldAnimate) {
            sweepState.floatValue = 0f
            return@LaunchedEffect
        }
        val startNanos = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                sweepState.floatValue = ((now - startNanos) / 1_800_000_000f) % 1f
            }
        }
    }

    Canvas(modifier = modifier) {
        val phase = sweepState.floatValue
        val baseColor = if (isActive) tokens.accent.copy(alpha = 0.85f) else tokens.textMuted.copy(alpha = 0.55f)
        val stroke = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)

        val w = size.width
        val h = size.height
        val top = h * 0.22f
        val bottom = h * 0.78f
        val midY = (top + bottom) * 0.5f

        val fPath = Path().apply {
            moveTo(w * 0.26f, bottom)
            lineTo(w * 0.26f, top)
            lineTo(w * 0.46f, top)
            moveTo(w * 0.26f, midY)
            lineTo(w * 0.42f, midY)
        }
        val xPath = Path().apply {
            moveTo(w * 0.54f, top)
            lineTo(w * 0.76f, bottom)
            moveTo(w * 0.76f, top)
            lineTo(w * 0.54f, bottom)
        }

        drawPath(path = fPath, color = baseColor, style = stroke)
        drawPath(path = xPath, color = baseColor, style = stroke)

        if (shouldAnimate && glow > 0.01f) {
            val sweepX = w * (-0.1f + phase * 1.2f)
            val sheen = Brush.linearGradient(
                colors = listOf(Color.Transparent, tokens.accent.copy(alpha = 0.95f * glow), Color.Transparent),
                start = Offset(sweepX - w * 0.26f, 0f),
                end = Offset(sweepX + w * 0.26f, h),
            )
            drawPath(path = fPath, brush = sheen, style = stroke)
            drawPath(path = xPath, brush = sheen, style = stroke)
        }
    }
}

@Composable
fun StageSketch(
    stage: StageSettings,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    stageLevelsProvider: (() -> FloatArray)? = null,
) {
    val reducedMotion = LocalPrefersReducedMotion.current
    val palette = rememberStageCanvasPalette()
    val timeState = remember { mutableFloatStateOf(0f) }
    val smoothedLevels = remember { FloatArray(6) }

    val on by animateFloatAsState(
        targetValue = if (stage.enabled) 1f else 0f,
        animationSpec = if (reducedMotion) snap() else tween(400),
        label = "stageSketchOn",
    )

    val shouldAnimate = stage.enabled && isPlaying && !reducedMotion
    LaunchedEffect(shouldAnimate) {
        if (!shouldAnimate) {
            smoothedLevels.fill(0f)
            timeState.floatValue = 0f
            return@LaunchedEffect
        }
        val startNanos = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                val raw = stageLevelsProvider?.invoke()
                if (raw != null) {
                    for (i in smoothedLevels.indices) {
                        val target = sqrt(raw.getOrElse(i) { 0f }.coerceIn(0f, 1f))
                        val cur = smoothedLevels[i]
                        smoothedLevels[i] += (target - cur) * if (target > cur) 0.45f else 0.12f
                    }
                }
                timeState.floatValue = (now - startNanos) / 1_000_000_000f
            }
        }
    }

    Canvas(modifier = modifier) {
        val t = timeState.floatValue
        val yaw = DefaultCameraYaw + if (shouldAnimate) sin(t * 0.45f) * 14f else 0f
        val intSize = IntSize(size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1))
        val view = StageView(
            size = intSize,
            box = stage.box,
            yawDeg = yaw,
            pitchDeg = DefaultCameraPitch + 6f,
        )
        drawStageRoom(
            view = view,
            stage = stage,
            selectedKey = null,
            levels = smoothedLevels,
            palette = palette,
            on = on,
            compact = true,
        )
    }
}

@Composable
fun QualitySketch(
    resolution: Float,
    active: Boolean,
    modifier: Modifier = Modifier,
) {
    val tokens = NivakThemeTokens.colors
    val reducedMotion = LocalPrefersReducedMotion.current
    val animatedResolution by animateFloatAsState(
        targetValue = resolution.coerceIn(0f, 1f),
        animationSpec = if (reducedMotion) snap() else tween(600),
        label = "qualityResolution",
    )

    Canvas(modifier = modifier) {
        val barColor = if (active) tokens.accent.copy(alpha = 0.85f) else tokens.textMuted.copy(alpha = 0.55f)
        val step = (5.2f - 3.2f * animatedResolution).dp.toPx()
        val levels = (3 + 12 * animatedResolution).roundToInt().coerceAtLeast(3)
        val padX = size.width * 0.08f
        val usableWidth = (size.width - padX * 2f).coerceAtLeast(1f)
        val midY = size.height * 0.5f
        val strokeWidth = (step * 0.52f).coerceAtLeast(1.2.dp.toPx())
        var x = 0f
        while (x <= usableWidth) {
            val p = x / usableWidth
            val amp = (0.35f + 0.35f * sin(p * 23f) + 0.3f * sin(p * 57f + 1f)).coerceIn(0.08f, 1f) *
                (1f - abs(p - 0.5f) * 0.45f)
            val quantized = (amp * levels).roundToInt().coerceAtLeast(1) / levels.toFloat()
            val half = quantized * size.height * 0.36f
            drawLine(
                color = barColor,
                start = Offset(padX + x, midY - half),
                end = Offset(padX + x, midY + half),
                strokeWidth = strokeWidth,
                cap = StrokeCap.Round,
            )
            x += step
        }
    }
}

@Composable
fun TransitionSketch(
    active: Boolean,
    modifier: Modifier = Modifier,
) {
    val tokens = NivakThemeTokens.colors
    val reducedMotion = LocalPrefersReducedMotion.current
    val alpha by animateFloatAsState(
        targetValue = if (active) 0.85f else 0.48f,
        animationSpec = if (reducedMotion) snap() else tween(400),
        label = "transitionSketchAlpha",
    )

    Canvas(modifier = modifier) {
        val color = (if (active) tokens.accent else tokens.textMuted).copy(alpha = alpha)
        val padX = size.width * 0.16f
        val padY = size.height * 0.22f
        val left = padX
        val right = size.width - padX
        val top = padY
        val bottom = size.height - padY
        val midX = (left + right) * 0.5f
        val stroke = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round)

        val fadeOut = Path().apply {
            moveTo(left, top)
            cubicTo(midX, top, midX, bottom, right, bottom)
        }
        val fadeIn = Path().apply {
            moveTo(left, bottom)
            cubicTo(midX, bottom, midX, top, right, top)
        }
        drawPath(path = fadeOut, color = color, style = stroke)
        drawPath(path = fadeIn, color = color, style = stroke)
    }
}

@Composable
fun PassSketch(
    plugged: Boolean,
    modifier: Modifier = Modifier,
) {
    val tokens = NivakThemeTokens.colors
    val reducedMotion = LocalPrefersReducedMotion.current
    val alpha by animateFloatAsState(
        targetValue = if (plugged) 0.92f else 0.48f,
        animationSpec = if (reducedMotion) snap() else tween(400),
        label = "passSketchAlpha",
    )

    Canvas(modifier = modifier) {
        val color = (if (plugged) tokens.accent else tokens.textMuted).copy(alpha = alpha)
        val padX = size.width * 0.08f
        val usableW = size.width - padX * 2f
        val midY = size.height * 0.5f

        val headSize = Size(usableW * 0.18f, size.height * 0.30f)
        val bodySize = Size(usableW * 0.42f, size.height * 0.54f)
        val headLeft = padX
        val bodyLeft = headLeft + headSize.width

        drawRoundRect(
            color = color,
            topLeft = Offset(headLeft, midY - headSize.height * 0.5f),
            size = headSize,
            cornerRadius = CornerRadius(2.dp.toPx()),
            style = Stroke(width = 2.dp.toPx()),
        )
        drawRoundRect(
            color = color,
            topLeft = Offset(bodyLeft, midY - bodySize.height * 0.5f),
            size = bodySize,
            cornerRadius = CornerRadius(5.dp.toPx()),
            style = Stroke(width = 2.2.dp.toPx()),
        )
        drawLine(
            color = color,
            start = Offset(bodyLeft + bodySize.width, midY),
            end = Offset(size.width - padX, midY),
            strokeWidth = 2.4.dp.toPx(),
            cap = StrokeCap.Round,
        )
    }
}

@Composable
fun PitchSpeedSketch(
    speedPitch: com.nivak.player.player.audio.lab.SpeedPitchParams,
    reverbEnabled: Boolean,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
) {
    val tokens = NivakThemeTokens.colors
    val reducedMotion = LocalPrefersReducedMotion.current
    val animSpeed by animateFloatAsState(
        targetValue = if (speedPitch.enabled) speedPitch.speed else 1.0f,
        animationSpec = if (reducedMotion) snap() else tween(320),
        label = "pitchSpeedSketchSpd",
    )
    val animPitch by animateFloatAsState(
        targetValue = if (speedPitch.enabled) speedPitch.pitchSemitones else 0.0f,
        animationSpec = if (reducedMotion) snap() else tween(320),
        label = "pitchSpeedSketchPit",
    )
    val timeState = remember { mutableFloatStateOf(0f) }

    val shouldAnimate = speedPitch.enabled && isPlaying && !reducedMotion
    LaunchedEffect(shouldAnimate) {
        if (!shouldAnimate) {
            timeState.floatValue = 0f
            return@LaunchedEffect
        }
        val startNanos = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                timeState.floatValue = (now - startNanos) / 1_000_000_000f
            }
        }
    }

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val padX = w * 0.12f
        val usableW = (w - padX * 2f).coerceAtLeast(1f)
        val midY = (h * 0.5f - (animPitch / 6f).coerceIn(-1f, 1f) * h * 0.22f)
            .coerceIn(h * 0.24f, h * 0.76f)
        val color = if (speedPitch.enabled) tokens.accent.copy(alpha = 0.90f) else tokens.textMuted.copy(alpha = 0.55f)
        val cycles = (2.2f + animSpeed * 1.8f).coerceIn(1.8f, 6.0f)
        val phase = if (shouldAnimate) timeState.floatValue * animSpeed * 4.2f else 0f
        val amp = h * 0.24f
        val path = Path().apply {
            val steps = 36
            for (i in 0..steps) {
                val u = i / steps.toFloat()
                val env = sin(u * kotlin.math.PI.toFloat())
                val y = midY + sin(u * cycles * 2f * kotlin.math.PI.toFloat() - phase) * amp * env
                val x = padX + u * usableW
                if (i == 0) moveTo(x, y) else lineTo(x, y)
            }
        }
        if (speedPitch.enabled && reverbEnabled) {
            drawPath(
                path = path,
                color = color.copy(alpha = 0.24f),
                style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round),
            )
        }
        drawPath(
            path = path,
            color = color,
            style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round),
        )
    }
}
