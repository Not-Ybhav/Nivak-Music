package com.nivak.player.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
 * Ultra-minimal Apple Music / Obsidian Music-style audio quality indicator.
 * Zero chunky pill background, zero border, zero garish rainbow gradients:
 * just a delicate waveform glyph + clean typography with a subtle luminous sweep
 * for Lossless / Hi-Res Lossless tracks.
 */
@Composable
fun AudioQualityBadge(
    quality: AudioQualityInfo,
    modifier: Modifier = Modifier,
    showDetailText: Boolean = false,
    compact: Boolean = false,
    isUpgrading: Boolean = false,
    contentColorOverride: Color? = null
) {
    val tokens = NivakThemeTokens.colors
    val baseInk = contentColorOverride ?: if (tokens.isDark) Color.White else Color(0xFF141418)

    if (isUpgrading) {
        val sweep = remember { Animatable(0f) }
        LaunchedEffect(Unit) {
            while (true) {
                sweep.snapTo(0f)
                sweep.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = 1500,
                        easing = CubicBezierEasing(0.38f, 0.0f, 0.22f, 1.0f)
                    )
                )
            }
        }
        Box(
            modifier = modifier.padding(horizontal = if (compact) 0.dp else 4.dp, vertical = if (compact) 0.dp else 2.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Upgrading quality…",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = if (compact) 10.sp else 11.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 0.25.sp,
                    lineHeightStyle = BadgeLineHeightStyle,
                    platformStyle = BadgePlatformTextStyle
                ),
                color = baseInk.copy(alpha = 0.65f + 0.35f * kotlin.math.sin(sweep.value * Math.PI).toFloat()),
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

    if (quality.isLossless && !compact) {
        val sweep = remember { Animatable(0f) }
        LaunchedEffect(Unit) {
            while (true) {
                sweep.snapTo(0f)
                sweep.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = 2800,
                        easing = CubicBezierEasing(0.38f, 0.0f, 0.22f, 1.0f)
                    )
                )
                delay(2200L)
            }
        }

        Box(
            modifier = modifier
                .padding(horizontal = 4.dp, vertical = 2.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier
                    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                    .drawWithContent {
                        drawContent()
                        val span = 48.dp.toPx()
                        val total = size.width + 2f * span
                        val cx = -span + sweep.value * total
                        val hw = span * 0.78f
                        val beam = Brush.linearGradient(
                            colorStops = arrayOf(
                                0.00f to baseInk.copy(alpha = 0.56f),
                                0.30f to baseInk.copy(alpha = 0.72f),
                                0.50f to baseInk.copy(alpha = 1.00f),
                                0.70f to baseInk.copy(alpha = 0.72f),
                                1.00f to baseInk.copy(alpha = 0.56f)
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
                    text = if (showDetailText && quality.detailText.isNotBlank()) labelText else labelText,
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
            modifier = modifier.padding(horizontal = if (compact) 0.dp else 4.dp, vertical = if (compact) 0.dp else 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (quality.isLossless) {
                Icon(
                    painter = painterResource(R.drawable.ic_lossless),
                    contentDescription = null,
                    tint = baseInk.copy(alpha = if (compact) 0.62f else 0.72f),
                    modifier = Modifier.size(width = iconWidth, height = iconHeight)
                )
                Spacer(modifier = Modifier.width(4.dp))
            }
            Text(
                text = labelText,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = fontSize,
                    fontWeight = if (quality.isLossless) FontWeight.SemiBold else FontWeight.Medium,
                    letterSpacing = if (compact) 0.2.sp else 0.3.sp,
                    lineHeightStyle = BadgeLineHeightStyle,
                    platformStyle = BadgePlatformTextStyle
                ),
                color = baseInk.copy(alpha = if (compact) 0.56f else 0.66f),
                maxLines = 1,
                softWrap = false
            )
        }
    }
}
