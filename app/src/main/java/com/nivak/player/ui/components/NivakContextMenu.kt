package com.nivak.player.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nivak.player.ui.theme.NivakThemeTokens
import com.nivak.player.ui.theme.pressableScale
import com.nivak.player.ui.theme.rememberNivakHaptics

data class ContextMenuAction(
    val label: String,
    val icon: ImageVector,
    val isDestructive: Boolean = false,
    val dividerBefore: Boolean = false,
    val onClick: () -> Unit
)

/**
 * Centered whitish-translucent frosted glass "Options" card with silky open & close animations.
 */
@Composable
fun NivakContextMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    actions: List<ContextMenuAction>,
    modifier: Modifier = Modifier,
    title: String = "Options",
    anchorInRoot: Offset? = null,
    anchorBoundsInRoot: Rect? = null,
    anchorEdge: LiquidAnchorEdge? = null,
    headerContent: (@Composable (dismissAnimated: () -> Unit) -> Unit)? = null
) {
    if (!expanded) return
    val tokens = NivakThemeTokens.colors
    val haptics = rememberNivakHaptics()
    val fgPrimary = if (tokens.isDark) Color.White else Color(0xFF111318)
    val fgIcon = if (tokens.isDark) Color.White.copy(alpha = 0.88f) else Color(0xFF3E4552)
    val dividerColor = if (tokens.isDark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.08f)

    GlassOverlayCard(
        title = title,
        centeredHeader = true,
        showCloseButton = false,
        maxHeight = 560.dp,
        anchorInRoot = anchorInRoot,
        anchorBoundsInRoot = anchorBoundsInRoot,
        anchorEdge = anchorEdge,
        onDismiss = onDismiss
    ) { dismissAnimated ->
        Column(
            modifier = modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
        ) {
            if (headerContent != null) {
                headerContent(dismissAnimated)
                HorizontalDivider(
                    color = dividerColor,
                    thickness = 0.6.dp,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
            actions.forEach { action ->
                if (action.dividerBefore) {
                    HorizontalDivider(
                        color = dividerColor,
                        thickness = 0.6.dp,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
                val tint = if (action.isDestructive) Color(0xFFFF6B6B) else fgPrimary
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .pressableScale(pressedScale = 0.97f)
                        .clickable {
                            haptics.click()
                            dismissAnimated()
                            action.onClick()
                        }
                        .padding(horizontal = 14.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = action.icon,
                        contentDescription = null,
                        tint = if (action.isDestructive) tint else fgIcon,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Text(
                        text = action.label,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Medium,
                        color = tint
                    )
                }
            }
        }
    }
}
