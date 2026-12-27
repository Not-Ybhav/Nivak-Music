package com.nivak.player.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nivak.player.R
import com.nivak.player.domain.model.AudioQualityInfo
import com.nivak.player.domain.model.QualityTier
import com.nivak.player.ui.theme.NivakThemeTokens
import kotlinx.coroutines.delay

private val BadgeLineHeightStyle = LineHeightStyle(
    alignment = LineHeightStyle.Alignment.Center,
    trim = LineHeightStyle.Trim.Both
)

@Suppress("DEPRECATION")
private val BadgePlatformTextStyle = PlatformTextStyle(
    includeFontPadding = false
)

/**
 * Sleek Apple Music / BitChord-inspired audio quality badge with continuous metallic
 * sweep across ALL tiers (Standard, Enhanced, High Quality, Lossless, Hi-Res Lossless)
 * plus a pulsing "Mixing" state during AutoMix and "Upgrading quality…" while fetching Hi-Res.
 */
@Composable
fun AudioQualityBadge(
    quality: AudioQualityInfo,
    modifier: Modifier = Modifier,
    showDetailText: Boolean = false,
    compact: Boolean = false,
    isUpgrading: Boolean = false,
    isAutoMixing: Boolean = false,
    contentColorOverride: Color? = null
) {
    val tokens = NivakThemeTokens.colors
    val baseInk = contentColorOverride ?: if (tokens.isDark) Color.White else Color(0xFF141418)

    if (isAutoMixing && !compact) {
        val pulseInf = rememberInfiniteTransition(label = "badge_mixing")
        val p by pulseInf.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(1400, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "badge_mixing_p"
        )
        val blink by pulseInf.animateFloat(
            initialValue = 0.42f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(520, easing = CubicBezierEasing(0.4f, 0f, 0.6f, 1f)),
                repeatMode = RepeatMode.Reverse
            ),
            label = "badge_mixing_blink"
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = modifier
                .padding(horizontal = 6.dp, vertical = 2.dp)
                .graphicsLayer {
                    compositingStrategy = CompositingStrategy.Offscreen
                    alpha = blink
                }
                .drawWithContent {
                    drawContent()
                    val span = 44.dp.toPx()
                    val total = size.width + 2f * span
                    val cx = -span + p * total
                    val hw = span * 0.72f
                    val beam = Brush.linearGradient(
                        colorStops = arrayOf(
                            0.00f to baseInk.copy(alpha = 0.50f),
                            0.50f to baseInk.copy(alpha = 1.0f),
                            1.00f to baseInk.copy(alpha = 0.50f)
                        ),
                        start = Offset(cx - hw, 0f),
                        end = Offset(cx + hw, 0f),
                        tileMode = TileMode.Clamp
                    )
                    drawRect(brush = beam, blendMode = BlendMode.SrcIn)
                }
        ) {
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = baseInk,
                modifier = Modifier.size(12.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = "Mixing",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Normal,
                    letterSpacing = 0.35.sp,
                    lineHeightStyle = BadgeLineHeightStyle,
                    platformStyle = BadgePlatformTextStyle
                ),
                color = baseInk,
                maxLines = 1,
                softWrap = false
            )
        }
        return
    }

    if (isUpgrading) {
        val upgradeInf = rememberInfiniteTransition(label = "badge_upgrading")
        val sweep by upgradeInf.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = 1400,
                    easing = LinearEasing
                ),
                repeatMode = RepeatMode.Restart
            ),
            label = "badge_upgrading_sweep"
        )
        val blink by upgradeInf.animateFloat(
            initialValue = 0.32f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(520, easing = CubicBezierEasing(0.4f, 0f, 0.6f, 1f)),
                repeatMode = RepeatMode.Reverse
            ),
            label = "badge_upgrading_blink"
        )
        Box(
            modifier = modifier
                .padding(horizontal = if (compact) 0.dp else 4.dp, vertical = if (compact) 0.dp else 2.dp)
                .graphicsLayer { alpha = blink },
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Upgrading quality…",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = if (compact) 10.sp else 11.sp,
                    fontWeight = FontWeight.Normal,
                    letterSpacing = 0.25.sp,
                    lineHeightStyle = BadgeLineHeightStyle,
                    platformStyle = BadgePlatformTextStyle
                ),
                color = baseInk.copy(alpha = 0.68f + 0.32f * kotlin.math.sin(sweep * Math.PI).toFloat()),
                maxLines = 1,
                softWrap = false
            )
        }
        return
    }

    val labelText = when {
        compact && quality.tier == QualityTier.HI_RES_LOSSLESS -> "Lossless"
        compact -> quality.codecDisplay
        quality.tier == QualityTier.HI_RES_LOSSLESS -> "Hi-Res Lossless"
        quality.tier == QualityTier.HIGH -> "High Quality"
        quality.tier == QualityTier.ENHANCED -> "Enhanced"
        else -> "Standard"
    }

    val iconWidth = if (compact) 11.dp else 15.dp
    val iconHeight = if (compact) 6.6.dp else 9.dp
    val fontSize = if (compact) 10.sp else 11.sp

    if (!compact) {
        val sweep = remember { Animatable(0f) }
        val cycleDuration = if (quality.isLossless) 2400 else 2800
        val cycleDelay = if (quality.isLossless) 1000L else 1400L
        LaunchedEffect(quality.tier) {
            while (true) {
                sweep.snapTo(0f)
                sweep.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = cycleDuration,
                        easing = CubicBezierEasing(0.38f, 0.0f, 0.22f, 1.0f)
                    )
                )
                delay(cycleDelay)
            }
        }

        val minAlpha = if (quality.isLossless) 0.54f else 0.48f
        val midAlpha = if (quality.isLossless) 0.78f else 0.70f
        val peakColor = when (quality.tier) {
            QualityTier.HI_RES_LOSSLESS -> baseInk.copy(alpha = 1f)
            QualityTier.HIGH -> lerp(baseInk, Color(0xFF93C5FD), 0.28f).copy(alpha = 1f)
            QualityTier.ENHANCED -> lerp(baseInk, Color(0xFFC4B5FD), 0.24f).copy(alpha = 1f)
            else -> baseInk.copy(alpha = 0.98f)
        }

        Box(
            modifier = modifier.padding(horizontal = 4.dp, vertical = 2.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier
                    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                    .drawWithContent {
                        drawContent()
                        val span = 52.dp.toPx()
                        val total = size.width + 2f * span
                        val cx = -span + sweep.value * total
                        val hw = span * 0.78f
                        val beam = Brush.linearGradient(
                            colorStops = arrayOf(
                                0.00f to baseInk.copy(alpha = minAlpha),
                                0.30f to baseInk.copy(alpha = midAlpha),
                                0.50f to peakColor,
                                0.70f to baseInk.copy(alpha = midAlpha),
                                1.00f to baseInk.copy(alpha = minAlpha)
                            ),
                            start = Offset(cx - hw, 0f),
                            end = Offset(cx + hw, 0f),
                            tileMode = TileMode.Clamp
                        )
                        drawRect(brush = beam, blendMode = BlendMode.SrcIn)
                    }
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_lossless),
                    contentDescription = null,
                    tint = baseInk,
                    modifier = Modifier.size(width = iconWidth, height = iconHeight)
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = if (showDetailText && quality.detailText.isNotBlank()) "$labelText • ${quality.detailText}" else labelText,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = fontSize,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.3.sp,
                        lineHeightStyle = BadgeLineHeightStyle,
                        platformStyle = BadgePlatformTextStyle
                    ),
                    color = baseInk,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    } else {
        Row(
            modifier = modifier.padding(horizontal = 0.dp, vertical = 0.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (quality.isLossless) {
                Icon(
                    painter = painterResource(R.drawable.ic_lossless),
                    contentDescription = null,
                    tint = baseInk.copy(alpha = 0.62f),
                    modifier = Modifier.size(width = iconWidth, height = iconHeight)
                )
                Spacer(modifier = Modifier.width(4.dp))
            }
            Text(
                text = labelText,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = fontSize,
                    fontWeight = if (quality.isLossless) FontWeight.SemiBold else FontWeight.Medium,
                    letterSpacing = 0.2.sp,
                    lineHeightStyle = BadgeLineHeightStyle,
                    platformStyle = BadgePlatformTextStyle
                ),
                color = baseInk.copy(alpha = 0.56f),
                maxLines = 1,
                softWrap = false
            )
        }
    }
}
