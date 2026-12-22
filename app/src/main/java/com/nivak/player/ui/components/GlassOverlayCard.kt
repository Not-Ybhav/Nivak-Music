package com.nivak.player.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nivak.player.ui.theme.NivakThemeTokens
import com.nivak.player.ui.theme.pressableScale
import kotlinx.coroutines.launch

private val BouncePopOpenSpring = spring<Float>(dampingRatio = 0.56f, stiffness = 310f)
private val CloseAnticipationEase = CubicBezierEasing(0.28f, 0.0f, 0.22f, 1.0f)
private val CloseAbsorbEase = CubicBezierEasing(0.55f, 0.0f, 0.92f, 0.30f)

/**
 * In-tree frosted glass overlay card that pops bouncily OUT from [anchorInRoot] (the triggering
 * icon's screen center) when opening, and bounces once slightly outward before getting absorbed
 * straight back INTO that exact icon when closing!
 */
@Composable
fun GlassOverlayCard(
    title: String,
    subtitle: String? = null,
    centeredHeader: Boolean = false,
    showCloseButton: Boolean = true,
    headerExtraAction: (@Composable () -> Unit)? = null,
    maxHeight: Dp = 560.dp,
    anchorInRoot: Offset? = null,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.(dismissAnimated: () -> Unit) -> Unit
) {
    val tokens = NivakThemeTokens.colors
    val scope = rememberCoroutineScope()
    val progress = remember { Animatable(0f) }
    var isClosing by remember { mutableStateOf(false) }
    var cardCenterInRoot by remember { mutableStateOf<Offset?>(null) }

    LaunchedEffect(Unit) {
        progress.animateTo(targetValue = 1f, animationSpec = BouncePopOpenSpring)
    }

    val dismissAnimated: () -> Unit = {
        if (!isClosing) {
            isClosing = true
            scope.launch {
                // Step 1: Crisp outward anticipation bounce
                progress.animateTo(
                    targetValue = 1.08f,
                    animationSpec = tween(durationMillis = 95, easing = CloseAnticipationEase)
                )
                // Step 2: Elastic absorb straight back into the originating icon
                progress.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = 240, easing = CloseAbsorbEase)
                )
                onDismiss()
            }
        }
    }

    BackHandler(onBack = dismissAnimated)

    val rawP = progress.value
    val dimP = rawP.coerceIn(0f, 1f)
    val scale = (0.06f + 0.94f * rawP).coerceAtLeast(0.02f)
    val cardAlpha = (rawP / 0.28f).coerceIn(0f, 1f)

    val anchor = anchorInRoot
    val center = cardCenterInRoot
    val deltaX = if (anchor != null && center != null) anchor.x - center.x else 0f
    val deltaY = if (anchor != null && center != null) anchor.y - center.y else 120f
    val travelFactor = (1f - rawP).coerceIn(-0.18f, 1f)

    val shape = RoundedCornerShape(28.dp)
    val baseFill = if (tokens.isDark) Color(0xFF282D38).copy(alpha = 0.74f) else Color(0xFFF6F8FC).copy(alpha = 0.92f)
    val sheenTop = if (tokens.isDark) Color.White.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.96f)
    val sheenBot = if (tokens.isDark) Color.White.copy(alpha = 0.05f) else Color.White.copy(alpha = 0.74f)
    val rimTop = if (tokens.isDark) Color.White.copy(alpha = 0.44f) else Color.White
    val rimBot = if (tokens.isDark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.08f)

    val fgPrimary = if (tokens.isDark) Color.White else Color(0xFF111318)
    val fgSecondary = if (tokens.isDark) Color.White.copy(alpha = 0.72f) else Color(0xFF4B5260)
    val closeBtnBg = if (tokens.isDark) Color.White.copy(alpha = 0.18f) else Color.Black.copy(alpha = 0.07f)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = (if (tokens.isDark) 0.42f else 0.24f) * dimP))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = dismissAnimated
            ),
        contentAlignment = Alignment.Center
    ) {
        val isShort = this.maxHeight < 460.dp
        val vPad = if (isShort) 14.dp else 48.dp
        val effectiveMaxH = minOf(maxHeight, (this.maxHeight - vPad * 2).coerceAtLeast(180.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .padding(horizontal = 22.dp, vertical = vPad)
                .heightIn(max = effectiveMaxH)
                .onGloballyPositioned { coords ->
                    if (cardCenterInRoot == null) {
                        cardCenterInRoot = coords.boundsInRoot().center
                    }
                }
                .graphicsLayer {
                    transformOrigin = TransformOrigin.Center
                    translationX = deltaX * travelFactor
                    translationY = deltaY * travelFactor
                    scaleX = scale
                    scaleY = scale
                    this.alpha = cardAlpha
                }
                .clip(shape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
        ) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(baseFill, shape)
                    .background(Brush.verticalGradient(listOf(sheenTop, sheenBot)), shape)
                    .border(
                        width = 1.dp,
                        brush = Brush.verticalGradient(listOf(rimTop, rimBot)),
                        shape = shape
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 20.dp)
            ) {
                if (centeredHeader) {
                    Box(modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.align(Alignment.Center)
                        ) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = fgPrimary,
                                textAlign = TextAlign.Center
                            )
                            if (!subtitle.isNullOrBlank()) {
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = fgSecondary,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                        if (headerExtraAction != null || showCloseButton) {
                            Row(
                                modifier = Modifier.align(Alignment.CenterEnd),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                headerExtraAction?.invoke()
                                if (showCloseButton) {
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(CircleShape)
                                            .background(closeBtnBg)
                                            .pressableScale(pressedScale = 0.88f)
                                            .clickable(onClick = dismissAnimated),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = fgPrimary, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp, start = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = fgPrimary
                            )
                            if (!subtitle.isNullOrBlank()) {
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = fgSecondary
                                )
                            }
                        }
                        if (headerExtraAction != null || showCloseButton) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                headerExtraAction?.invoke()
                                if (showCloseButton) {
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(CircleShape)
                                            .background(closeBtnBg)
                                            .pressableScale(pressedScale = 0.88f)
                                            .clickable(onClick = dismissAnimated),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = fgPrimary, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                content(dismissAnimated)
            }
        }
    }
}
