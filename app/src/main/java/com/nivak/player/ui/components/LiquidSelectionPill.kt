package com.nivak.player.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.nivak.player.ui.theme.NivakThemeTokens

/**
 * Liquid Selection Pill ported from Obsidian Music's LiquidSelectionPill.kt.
 * Inflates, stretches/squashes along the movement axis, lifts with contact shadow,
 * and reveals a specular glass rim while travelling or dragging between tabs.
 */
@Composable
fun LiquidSelectionPill(
    motion: LiquidPillMotion,
    itemCount: Int,
    modifier: Modifier = Modifier
) {
    val tokens = NivakThemeTokens.colors
    val validItemCount = itemCount.coerceAtLeast(1)
    val lift = motion.liquidPresence

    val topFill = if (tokens.isDark) {
        tokens.navBarActivePill.copy(alpha = (0.34f + 0.14f * lift).coerceAtMost(0.55f))
    } else {
        tokens.accent.copy(alpha = 0.16f + 0.08f * lift)
    }
    val botFill = if (tokens.isDark) {
        tokens.accent.copy(alpha = 0.12f + 0.07f * lift)
    } else {
        tokens.accent.copy(alpha = 0.09f + 0.05f * lift)
    }
    val rimTop = if (tokens.isDark) tokens.accentSoft.copy(alpha = 0.38f * lift) else Color.White.copy(alpha = 0.90f * lift)
    val rimBot = if (tokens.isDark) tokens.accent.copy(alpha = 0.14f * lift) else tokens.accent.copy(alpha = 0.12f * lift)

    Box(
        modifier = modifier
            .fillMaxHeight()
            .fillMaxWidth(1f / validItemCount)
            .graphicsLayer {
                translationX = size.width * motion.position
                val liftScaleX = 1f + 0.08f * motion.liftX
                val liftScaleY = 1f + 0.08f * motion.liftY
                scaleX = liftScaleX * (1f + motion.deviation)
                scaleY = liftScaleY * (1f - motion.deviation)
            }
            .then(
                if (lift > 0.01f) {
                    Modifier.shadow(
                        elevation = 8.dp * lift,
                        shape = CircleShape,
                        spotColor = Color.Black.copy(alpha = (if (tokens.isDark) 0.42f else 0.18f) * lift),
                        ambientColor = Color.Black.copy(alpha = (if (tokens.isDark) 0.34f else 0.12f) * lift)
                    )
                } else Modifier
            )
            .clip(CircleShape)
            .background(Brush.verticalGradient(listOf(topFill, botFill)))
            .then(
                if (lift > 0.02f) {
                    Modifier.border(
                        width = 0.75.dp,
                        brush = Brush.verticalGradient(listOf(rimTop, rimBot, Color.Transparent)),
                        shape = CircleShape
                    )
                } else Modifier
            )
    )
}
