package com.nivak.player.ui.player

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nivak.player.domain.model.LyricsStyleMode
import com.nivak.player.domain.model.PlayerThemeStyle
import com.nivak.player.domain.model.ProgressBarStyle
import com.nivak.player.ui.components.GlassOverlayCard
import com.nivak.player.ui.theme.NivakThemeTokens
import com.nivak.player.ui.theme.pressableScale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

// ═══════════════════════════════════════════════════════════════════════════
//  1. PLAYER THEME PICKER WITH VISUAL MINI-PHONE PREVIEWS
// ═══════════════════════════════════════════════════════════════════════════

@Composable
fun PlayerThemePickerDialog(
    selected: PlayerThemeStyle,
    onSelect: (PlayerThemeStyle) -> Unit,
    onDismiss: () -> Unit,
    anchorInRoot: Offset? = null
) {
    val tokens = NivakThemeTokens.colors
    GlassOverlayCard(
        title = "Player Theme",
        centeredHeader = true,
        showCloseButton = false,
        anchorInRoot = anchorInRoot,
        onDismiss = onDismiss
    ) { dismissAnimated ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PlayerThemeStyle.entries.forEach { style ->
                val isSelected = style == selected
                val rowBg by animateColorAsState(if (isSelected) tokens.selectedRowBg else Color.Transparent, tween(180), label = "pt_row")
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(rowBg)
                        .pressableScale(0.96f)
                        .clickable {
                            dismissAnimated()
                            onSelect(style)
                        }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PlayerThemeMiniPreview(style = style, accent = tokens.accent)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(style.displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = tokens.textPrimary)
                        Text(style.subtitle, style = MaterialTheme.typography.labelSmall, color = tokens.textMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    if (isSelected) {
                        Icon(Icons.Rounded.Check, contentDescription = "Selected", tint = tokens.accent, modifier = Modifier.size(19.dp))
                    }
                }
            }
        }
    }
}

@Composable
fun PlayerThemeMiniPreview(style: PlayerThemeStyle, accent: Color) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = Modifier
            .size(width = 40.dp, height = 62.dp)
            .clip(shape)
            .border(0.8.dp, Color.White.copy(alpha = 0.20f), shape)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            when (style) {
                PlayerThemeStyle.IMMERSIVE -> {
                    drawRect(Brush.verticalGradient(listOf(Color(0xFF7B4CA0), Color(0xFF1F162B), Color(0xFF0A0A0D))))
                    drawRect(Brush.verticalGradient(listOf(Color(0xFFD5A6E6), Color(0xFF5D3A7A), Color.Transparent)), size = Size(w, h * 0.62f))
                    drawRoundRect(Color.White.copy(0.85f), Offset(6f, h * 0.66f), Size(w * 0.55f, 3.5f), CornerRadius(2f, 2f))
                    drawLine(Color.White.copy(0.6f), Offset(6f, h * 0.78f), Offset(w - 6f, h * 0.78f), strokeWidth = 2f)
                    drawCircle(Color.White, radius = 3.5f, center = Offset(w * 0.5f, h * 0.89f))
                }
                PlayerThemeStyle.RETRO -> {
                    drawRect(Color(0xFF726466))
                    drawCircle(Color(0xFF232224), radius = w * 0.34f, center = Offset(w * 0.5f, h * 0.40f))
                    drawCircle(Color(0xFFE07A5F), radius = w * 0.16f, center = Offset(w * 0.5f, h * 0.40f))
                    drawCircle(Color.White, radius = 1.6f, center = Offset(w * 0.5f, h * 0.59f))
                    drawLine(Color(0xFFE05A3A), Offset(w * 0.58f, h * 0.66f), Offset(w * 0.58f, h * 0.77f), strokeWidth = 2f)
                    for (i in 0..2) {
                        drawRoundRect(Color.White.copy(0.22f), Offset(4f + i * 11f, h * 0.82f), Size(9f, 8f), CornerRadius(2f, 2f))
                    }
                }
                PlayerThemeStyle.SUPERNOVA -> {
                    drawRect(Brush.verticalGradient(listOf(Color(0xFF7E49A6), Color(0xFF150D1E), Color.Black)))
                    drawCircle(Color.White.copy(0.26f), radius = w * 0.38f, center = Offset(w * 0.5f, h * 0.46f), style = Stroke(1.5f))
                    drawArc(Color(0xFF8AB4FF), 110f, 210f, false, Offset(w * 0.18f, h * 0.26f), Size(w * 0.64f, w * 0.64f), style = Stroke(2.2f))
                    drawCircle(Color(0xFFDDA0DD), radius = w * 0.22f, center = Offset(w * 0.5f, h * 0.46f))
                    drawCircle(Color.White, radius = 3.2f, center = Offset(w * 0.5f, h * 0.82f))
                }
                PlayerThemeStyle.FLAT -> {
                    drawRect(Color(0xFFF6F6F8))
                    drawLine(Color(0xFF1F2228).copy(0.45f), Offset(0f, h * 0.38f), Offset(w, h * 0.38f), strokeWidth = 1.4f)
                    drawCircle(Color(0xFF141518), radius = w * 0.28f, center = Offset(w * 0.5f, h * 0.38f))
                    drawCircle(Color(0xFFB39DDB), radius = w * 0.12f, center = Offset(w * 0.5f, h * 0.38f))
                    drawCircle(Color(0xFF191B20), radius = 6f, center = Offset(w * 0.5f, h * 0.82f))
                }
                PlayerThemeStyle.HEADS_UP -> {
                    drawRect(Color(0xFF23262C))
                    drawCircle(Color(0xFFE7B8B8), radius = w * 0.58f, center = Offset(w * 0.5f, h * 0.08f))
                    drawCircle(Color(0xFF23262C), radius = w * 0.12f, center = Offset(w * 0.5f, h * 0.18f))
                    for (i in 0..8) {
                        val x = 5f + i * 3.8f
                        val len = 3f + (i % 3) * 2.5f
                        drawLine(Color.White.copy(if (i < 4) 0.85f else 0.28f), Offset(x, h * 0.68f - len), Offset(x, h * 0.68f + len), strokeWidth = 1.4f)
                    }
                    drawCircle(Color.White.copy(0.3f), radius = 5f, center = Offset(w * 0.5f, h * 0.86f))
                }
                PlayerThemeStyle.CASSETTE -> {
                    drawRect(Color(0xFFF3F6FB))
                    drawRoundRect(Color.White, Offset(5f, 8f), Size(w - 10f, h * 0.52f), CornerRadius(5f, 5f))
                    drawCircle(Brush.sweepGradient(listOf(Color(0xFF9AC5FF), Color(0xFFCBB6FF), Color(0xFFF6C6E0), Color(0xFF9AC5FF))), radius = w * 0.31f, center = Offset(w * 0.52f, h * 0.34f))
                    drawCircle(Color(0xFF1B1E24), radius = w * 0.11f, center = Offset(w * 0.52f, h * 0.34f))
                    drawRoundRect(Color(0xFF15171C), Offset(6f, h * 0.26f), Size(14f, 12f), CornerRadius(2f, 2f))
                    drawLine(Color(0xFF2B313C), Offset(6f, h * 0.78f), Offset(w - 6f, h * 0.78f), strokeWidth = 2f)
                }
                PlayerThemeStyle.OLD_SKOOL -> {
                    drawRect(Color(0xFFE4E6E9))
                    drawCircle(Color(0xFF121316), radius = w * 0.35f, center = Offset(w * 0.48f, h * 0.44f))
                    drawCircle(Color(0xFF6B7280), radius = w * 0.14f, center = Offset(w * 0.48f, h * 0.44f))
                    drawLine(Color(0xFFFFFFFF), Offset(w * 0.84f, h * 0.22f), Offset(w * 0.62f, h * 0.62f), strokeWidth = 2f, cap = StrokeCap.Round)
                    drawCircle(Color.White, radius = 5f, center = Offset(w * 0.5f, h * 0.80f))
                    drawRoundRect(Color(0xFF9CA3AF), Offset(6f, h * 0.90f), Size(w - 12f, 3f), CornerRadius(2f, 2f))
                }
                PlayerThemeStyle.SUPER_MINIMAL -> {
                    drawRect(Color.Black)
                    drawRoundRect(Color(0xFF9CA3AF), Offset(8f, 12f), Size(w - 16f, w - 16f), CornerRadius(4f, 4f))
                    drawLine(Color.White, Offset(7f, h * 0.72f), Offset(w * 0.55f, h * 0.72f), strokeWidth = 2f)
                    drawCircle(Color.White, radius = 4.5f, center = Offset(w * 0.5f, h * 0.86f))
                }
                PlayerThemeStyle.VINYL_STUDIO -> {
                    drawRect(Brush.verticalGradient(listOf(accent.copy(0.65f), Color(0xFF0E0E12))))
                    drawCircle(Color(0xFF0E0E12), radius = w * 0.34f, center = Offset(w * 0.5f, h * 0.42f))
                    drawCircle(accent, radius = w * 0.17f, center = Offset(w * 0.5f, h * 0.42f))
                    drawCircle(accent, radius = 5f, center = Offset(w * 0.5f, h * 0.82f))
                }
                PlayerThemeStyle.MINIMAL_OLED -> {
                    drawRect(Color.Black)
                    drawRoundRect(Color(0xFF27272A), Offset(7f, 10f), Size(w - 14f, w - 14f), CornerRadius(4f, 4f))
                    drawLine(Color.White.copy(0.75f), Offset(7f, h * 0.73f), Offset(w - 12f, h * 0.73f), strokeWidth = 2f)
                    drawCircle(Color.White, radius = 4f, center = Offset(w * 0.5f, h * 0.86f))
                }
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════
//  2. LIVE ANIMATED LYRICS STYLE PREVIEW
// ═══════════════════════════════════════════════════════════════════════════

@Composable
fun LyricsStyleMiniPreview(mode: LyricsStyleMode, accent: Color) {
    val tokens = NivakThemeTokens.colors
    val infinite = rememberInfiniteTransition(label = "lyr_prev_${mode.name}")
    val t by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2200, easing = LinearEasing), RepeatMode.Restart),
        label = "lyr_prev_t"
    )
    val bg = if (tokens.isDark) Color(0xFF14161D) else Color(0xFFEEF1F6)
    val ink = if (tokens.isDark) Color.White else Color(0xFF111318)

    Box(
        modifier = Modifier
            .size(width = 74.dp, height = 46.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .border(0.8.dp, tokens.divider, RoundedCornerShape(10.dp)),
        contentAlignment = Alignment.Center
    ) {
        when (mode) {
            LyricsStyleMode.APPLE_MUSIC -> {
                Canvas(modifier = Modifier.fillMaxSize().padding(8.dp)) {
                    val w = size.width
                    // Singer 1 left + Singer 2 right + active highlight + background vocal
                    drawLine(ink, Offset(0f, 8f), Offset(w * 0.68f * t.coerceAtLeast(0.35f), 8f), 4.0f, StrokeCap.Round)
                    drawLine(ink.copy(0.32f), Offset(0f, 15f), Offset(w * 0.42f, 15f), 2.4f, StrokeCap.Round)
                    drawLine(ink.copy(0.34f), Offset(w * 0.34f, 25f), Offset(w, 25f), 3.2f, StrokeCap.Round)
                }
            }
            LyricsStyleMode.MINIMAL -> {
                Canvas(modifier = Modifier.fillMaxSize().padding(8.dp)) {
                    val w = size.width
                    drawLine(ink.copy(0.28f), Offset(0f, 7f), Offset(w * 0.82f, 7f), 3.6f, StrokeCap.Round)
                    drawLine(ink, Offset(0f, 7f), Offset(w * 0.82f * t, 7f), 3.6f, StrokeCap.Round)
                    drawLine(ink.copy(0.22f), Offset(0f, 18f), Offset(w * 0.62f, 18f), 3f, StrokeCap.Round)
                    drawLine(ink.copy(0.14f), Offset(0f, 27f), Offset(w * 0.72f, 27f), 3f, StrokeCap.Round)
                }
            }
            LyricsStyleMode.CHASE -> {
                val chasePath = remember { Path() }
                Canvas(modifier = Modifier.fillMaxSize().padding(6.dp)) {
                    val w = size.width
                    val h = size.height
                    chasePath.rewind()
                    chasePath.moveTo(0f, h * 0.62f)
                    chasePath.lineTo(w * 0.36f, h * 0.62f)
                    chasePath.cubicTo(w * 0.50f, h * 0.62f, w * 0.50f, h * 0.34f, w * 0.64f, h * 0.34f)
                    chasePath.lineTo(w, h * 0.34f)
                    drawPath(chasePath, Color(0xFFFFD8A8).copy(0.45f), style = Stroke(2.2f, cap = StrokeCap.Round))
                    val orbX = w * t
                    val orbY = if (t < 0.42f) h * 0.62f else if (t > 0.58f) h * 0.34f else h * (0.62f - 0.28f * ((t - 0.42f) / 0.16f))
                    drawCircle(Color.White.copy(0.35f), radius = 8f, center = Offset(orbX, orbY))
                    drawCircle(Color.White, radius = 3.2f, center = Offset(orbX, orbY))
                }
            }
            LyricsStyleMode.BUBBLE -> {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .rotate(t * 360f)
                        .clip(CircleShape)
                        .background(Brush.sweepGradient(listOf(accent.copy(0.45f), Color(0xFF4C3A52), accent.copy(0.45f))))
                )
                val activeWord = (t * 3).toInt() % 3
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
                    listOf("HI", "TO", "ME").forEachIndexed { idx, word ->
                        val active = idx == activeWord
                        Text(
                            text = word,
                            fontSize = if (idx == 1) 7.sp else 9.sp,
                            fontStyle = if (idx == 1) FontStyle.Italic else FontStyle.Normal,
                            fontWeight = FontWeight.Black,
                            color = if (active) Color.White else ink.copy(0.65f),
                            modifier = if (active) {
                                Modifier.clip(RoundedCornerShape(3.dp)).background(Color(0xFFF298A6)).padding(horizontal = 3.dp, vertical = 1.dp)
                            } else Modifier
                        )
                    }
                }
            }
            LyricsStyleMode.CENTERED -> {
                val pop = 1f + 0.18f * abs(sin(t * PI)).toFloat()
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Box(Modifier.size((24 * pop).dp, 4.dp).clip(CircleShape).background(ink))
                    Box(Modifier.size(34.dp, 3.dp).clip(CircleShape).background(ink.copy(0.30f)))
                }
            }
            LyricsStyleMode.TIMELINE -> {
                Canvas(modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 6.dp)) {
                    val h = size.height
                    drawLine(ink.copy(0.25f), Offset(6f, 0f), Offset(6f, h), strokeWidth = 1.6f)
                    val active = (t * 3).toInt() % 3
                    for (i in 0..2) {
                        val y = h * (0.20f + i * 0.30f)
                        drawCircle(if (i == active) accent else ink.copy(0.35f), radius = if (i == active) 3.4f else 2f, center = Offset(6f, y))
                        drawLine(if (i == active) ink else ink.copy(0.28f), Offset(14f, y), Offset(if (i == active) 50f else 38f, y), strokeWidth = 3f, cap = StrokeCap.Round)
                    }
                }
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════
//  3. LIVE ANIMATED PROGRESS BAR PICKER
// ═══════════════════════════════════════════════════════════════════════════

@Composable
fun ProgressBarPickerDialog(
    selected: ProgressBarStyle,
    onSelect: (ProgressBarStyle) -> Unit,
    onDismiss: () -> Unit,
    anchorInRoot: Offset? = null
) {
    val tokens = NivakThemeTokens.colors
    GlassOverlayCard(
        title = "Progress Bar Style",
        centeredHeader = true,
        showCloseButton = false,
        anchorInRoot = anchorInRoot,
        onDismiss = onDismiss
    ) { dismissAnimated ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ProgressBarStyle.entries.forEach { style ->
                val isSelected = style == selected
                val rowBg by animateColorAsState(if (isSelected) tokens.selectedRowBg else Color.Transparent, tween(180), label = "pb_row")
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(rowBg)
                        .pressableScale(0.96f)
                        .clickable {
                            dismissAnimated()
                            onSelect(style)
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(style.displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = tokens.textPrimary)
                            Text(style.subtitle, style = MaterialTheme.typography.labelSmall, color = tokens.textMuted)
                        }
                        if (isSelected) Icon(Icons.Rounded.Check, null, tint = tokens.accent, modifier = Modifier.size(18.dp))
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    ProgressBarLivePreview(style = style, active = tokens.accent, inactive = tokens.textMuted.copy(alpha = 0.28f))
                }
            }
        }
    }
}

@Composable
private fun ProgressBarLivePreview(style: ProgressBarStyle, active: Color, inactive: Color) {
    val infinite = rememberInfiniteTransition(label = "pb_prev_${style.name}")
    val t by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2200, easing = LinearEasing), RepeatMode.Restart),
        label = "pb_prev_t"
    )
    val previewPath = remember { Path() }
    Canvas(modifier = Modifier.fillMaxWidth().height(26.dp)) {
        val w = size.width
        val midY = size.height * 0.56f
        val px = w * (0.28f + 0.44f * t)
        when (style) {
            ProgressBarStyle.STARDUST -> {
                val trackH = 7.dp.toPx()
                val topY = midY - trackH * 0.5f
                drawRoundRect(inactive.copy(alpha = 0.35f), Offset(0f, topY), Size(w, trackH), CornerRadius(trackH * 0.5f, trackH * 0.5f))
                drawRoundRect(active, Offset(0f, topY), Size(px.coerceAtLeast(trackH), trackH), CornerRadius(trackH * 0.5f, trackH * 0.5f))
                for (i in 0..7) {
                    val sx = (px * (0.12f + i * 0.11f)).coerceAtMost(px - 3.dp.toPx())
                    val sy = midY + sin(i * 1.9f + t * 6.28f).toFloat() * 1.8.dp.toPx()
                    if (sx > 2.dp.toPx()) drawCircle(Color.White.copy(alpha = 0.8f), radius = 1.1.dp.toPx(), center = Offset(sx, sy))
                }
                drawCircle(Color.White, radius = trackH * 0.34f, center = Offset((px - trackH * 0.5f).coerceAtLeast(2.dp.toPx()), midY))
            }
            ProgressBarStyle.STANDARD -> {
                drawLine(inactive, Offset(0f, midY), Offset(w, midY), 4.dp.toPx(), StrokeCap.Round)
                drawLine(active, Offset(0f, midY), Offset(px, midY), 4.dp.toPx(), StrokeCap.Round)
                drawCircle(active, radius = 5.dp.toPx(), center = Offset(px, midY))
            }
            ProgressBarStyle.LINEAR -> {
                drawLine(inactive, Offset(0f, midY), Offset(w, midY), 2.2.dp.toPx(), StrokeCap.Round)
                drawLine(active, Offset(0f, midY), Offset(px, midY), 2.6.dp.toPx(), StrokeCap.Round)
            }
            ProgressBarStyle.WAVY -> {
                drawLine(inactive, Offset(px, midY), Offset(w, midY), 2.6.dp.toPx(), StrokeCap.Round)
                previewPath.rewind()
                val steps = 42
                for (i in 0..steps) {
                    val x = px * (i.toFloat() / steps)
                    val y = midY + sin(i * 0.72f + t * 2 * PI).toFloat() * 4.dp.toPx()
                    if (i == 0) previewPath.moveTo(x, y) else previewPath.lineTo(x, y)
                }
                drawPath(previewPath, active, style = Stroke(2.6.dp.toPx(), cap = StrokeCap.Round))
                drawCircle(active, radius = 4.dp.toPx(), center = Offset(px, midY))
            }
            ProgressBarStyle.WAVEFORM -> {
                val count = 34
                val step = w / (count - 1).toFloat()
                for (i in 0 until count) {
                    val x = i * step
                    val amp = 3.dp.toPx() + (abs(sin(i * 0.7)) * 7.dp.toPx()).toFloat()
                    drawLine(if (x <= px) active else inactive, Offset(x, midY - amp), Offset(x, midY + amp), 2.dp.toPx(), StrokeCap.Round)
                }
            }
            ProgressBarStyle.EQ_SLIDER -> {
                val count = 28
                val step = w / count.toFloat()
                val railY = size.height - 5.dp.toPx()
                for (i in 0 until count) {
                    val x = i * step + step * 0.5f
                    val amp = 4.dp.toPx() + abs(sin(i * 0.55f + t * 2 * PI)).toFloat() * 9.dp.toPx()
                    drawLine(if (x <= px) active else inactive, Offset(x, railY - 4.dp.toPx()), Offset(x, railY - 4.dp.toPx() - amp), 2.2.dp.toPx(), StrokeCap.Round)
                }
                drawLine(inactive, Offset(0f, railY), Offset(w, railY), 2.6.dp.toPx(), StrokeCap.Round)
                drawLine(active, Offset(0f, railY), Offset(px, railY), 2.6.dp.toPx(), StrokeCap.Round)
                drawCircle(active, radius = 4.2.dp.toPx(), center = Offset(px, railY))
            }
            ProgressBarStyle.HEARTBEAT -> {
                previewPath.rewind()
                val steps = 70
                for (i in 0..steps) {
                    val f = i.toFloat() / steps
                    val u = f - t
                    val s = when {
                        u in -0.04f..-0.01f -> sin(((u + 0.04f) / 0.03f) * PI).toFloat() * 5.dp.toPx()
                        u in -0.01f..0.025f -> -sin(((u + 0.01f) / 0.035f) * PI).toFloat() * 11.dp.toPx()
                        u in 0.025f..0.05f -> sin(((u - 0.025f) / 0.025f) * PI).toFloat() * 5.dp.toPx()
                        else -> 0f
                    }
                    val y = midY + s
                    if (i == 0) previewPath.moveTo(w * f, y) else previewPath.lineTo(w * f, y)
                }
                drawPath(previewPath, active, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            ProgressBarStyle.OSCILLOSCOPE -> {
                previewPath.rewind()
                val steps = 54
                for (i in 0..steps) {
                    val f = i.toFloat() / steps
                    val env = sin(f * PI).toFloat()
                    val y = midY + sin(i * 1.45f + t * 4 * PI).toFloat() * env * 7.5.dp.toPx()
                    if (i == 0) previewPath.moveTo(w * f, y) else previewPath.lineTo(w * f, y)
                }
                drawPath(previewPath, active, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }
}
