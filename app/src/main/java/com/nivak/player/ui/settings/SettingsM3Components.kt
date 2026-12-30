/*
 * NivakPlayer — Material 3 Expressive Settings Components
 * Bento/List layout, Profile Banner, and Updates UI adapted from YumaPlayer (GPL-3.0).
 */

package com.nivak.player.ui.settings

import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nivak.player.data.updates.UpdateUiState
import com.nivak.player.domain.model.SettingsLayoutMode
import com.nivak.player.ui.components.AlbumArt
import com.nivak.player.ui.theme.LocalDynamicSongPalette
import com.nivak.player.ui.theme.NivakSwitch
import com.nivak.player.ui.theme.NivakThemeTokens
import com.nivak.player.ui.theme.pressableScale
import com.nivak.player.ui.theme.rememberNivakHaptics
import com.nivak.player.ui.theme.scrollCurveItem

@OptIn(ExperimentalSharedTransitionApi::class)
private val SettingsMorphBoundsTransform = BoundsTransform { _, _ ->
    spring(
        dampingRatio = 0.85f,
        stiffness = 380f
    )
}

@Composable
@OptIn(ExperimentalSharedTransitionApi::class)
private fun Modifier.settingsLayoutMorphElement(
    key: String,
    sharedTransitionScope: SharedTransitionScope?,
    animatedVisibilityScope: AnimatedVisibilityScope?
): Modifier = if (sharedTransitionScope != null && animatedVisibilityScope != null) {
    with(sharedTransitionScope) {
        this@settingsLayoutMorphElement.sharedBounds(
            sharedContentState = rememberSharedContentState(key = "settings-layout-$key"),
            animatedVisibilityScope = animatedVisibilityScope,
            boundsTransform = SettingsMorphBoundsTransform,
            resizeMode = SharedTransitionScope.ResizeMode.ScaleToBounds(ContentScale.Crop)
        )
    }
} else {
    this
}

data class SettingsMenuItemModel(
    val key: String,
    val title: String,
    val subtitle: String? = null,
    val icon: ImageVector,
    val tint: Color? = null,
    val badge: String? = null,
    val emphasizeSubtitle: Boolean = false,
    val onClick: () -> Unit
)

data class SettingsMenuGroupModel(
    val title: String,
    val items: List<SettingsMenuItemModel>
)

@Composable
fun SettingsLayoutSegmentedToggle(
    selected: SettingsLayoutMode,
    onSelect: (SettingsLayoutMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = NivakThemeTokens.colors
    val haptics = rememberNivakHaptics()
    val pillOffset by animateDpAsState(
        targetValue = if (selected == SettingsLayoutMode.LIST) 4.dp else 44.dp,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 460f),
        label = "settings_layout_pill_offset"
    )

    Box(
        modifier = modifier
            .width(86.dp)
            .height(38.dp)
            .clip(CircleShape)
            .background(tokens.surfaceElevated)
            .border(0.85.dp, tokens.glassBorder, CircleShape)
    ) {
        Box(
            modifier = Modifier
                .offset(x = pillOffset, y = 4.dp)
                .size(width = 38.dp, height = 30.dp)
                .clip(CircleShape)
                .background(tokens.accent)
        )
        Row(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clickable {
                        haptics.tick()
                        onSelect(SettingsLayoutMode.LIST)
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.FormatListBulleted,
                    contentDescription = "List view",
                    tint = if (selected == SettingsLayoutMode.LIST) tokens.onAccent else tokens.textMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clickable {
                        haptics.tick()
                        onSelect(SettingsLayoutMode.BENTO)
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.GridView,
                    contentDescription = "Boxy grid view",
                    tint = if (selected == SettingsLayoutMode.BENTO) tokens.onAccent else tokens.textMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
fun SettingsPermissionBannerCard(
    onRequestPermissions: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = NivakThemeTokens.colors
    val shape = RoundedCornerShape(22.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(tokens.accent.copy(alpha = if (tokens.isDark) 0.14f else 0.10f))
            .border(0.85.dp, tokens.accent.copy(alpha = 0.28f), shape)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(tokens.accent.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Security,
                contentDescription = null,
                tint = tokens.accent,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Allow Nivak to work best",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = tokens.textPrimary
            )
            Text(
                text = "Storage & notifications needed for local scans & playback alerts",
                style = MaterialTheme.typography.bodySmall,
                color = tokens.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Button(
            onClick = onRequestPermissions,
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(containerColor = tokens.accent, contentColor = tokens.onAccent),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            modifier = Modifier.height(34.dp)
        ) {
            Text("Allow", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun SettingsM3ProfileBannerCard(
    displayName: String,
    subtitle: String,
    avatarUrl: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = NivakThemeTokens.colors
    val songPalette = LocalDynamicSongPalette.current
    val glowPrimary by animateColorAsState(
        targetValue = songPalette.getOrElse(0) { tokens.accent },
        animationSpec = tween(550),
        label = "profile_banner_p"
    )
    val glowSecondary by animateColorAsState(
        targetValue = songPalette.getOrElse(1) { tokens.accentSoft },
        animationSpec = tween(550),
        label = "profile_banner_s"
    )
    val cardShape = RoundedCornerShape(26.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(tokens.surfaceElevated)
            .border(0.85.dp, tokens.glassBorder, cardShape)
            .pressableScale(pressedScale = 0.98f)
            .clickable(onClick = onClick)
    ) {
        // Blurred / ambient glowing backdrop matching YumaPlayer SettingsProfileCard
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(148.dp)
        ) {
            drawRect(
                Brush.radialGradient(
                    0f to glowPrimary.copy(alpha = if (tokens.isDark) 0.34f else 0.22f),
                    0.55f to glowSecondary.copy(alpha = if (tokens.isDark) 0.16f else 0.10f),
                    1f to Color.Transparent,
                    center = Offset(size.width * 0.22f, size.height * 0.42f),
                    radius = size.width * 0.85f
                )
            )
            drawRect(
                Brush.verticalGradient(
                    0f to Color.Transparent,
                    1f to tokens.surfaceElevated.copy(alpha = 0.92f)
                )
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(86.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(86.dp)
                        .clip(CircleShape)
                        .border(2.dp, glowPrimary.copy(alpha = 0.55f), CircleShape)
                )
                if (!avatarUrl.isNullOrBlank()) {
                    AlbumArt(
                        artworkUri = avatarUrl,
                        seed = displayName,
                        shape = CircleShape,
                        modifier = Modifier.size(76.dp)
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(76.dp)
                            .clip(CircleShape)
                            .background(Brush.linearGradient(listOf(tokens.accent, tokens.surfaceHighest))),
                        contentAlignment = Alignment.Center
                    ) {
                        val ch = displayName.trim().firstOrNull()?.uppercaseChar()
                        if (ch != null) {
                            Text(
                                ch.toString(),
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                color = tokens.onAccent
                            )
                        } else {
                            Icon(Icons.Rounded.Person, null, tint = tokens.onAccent, modifier = Modifier.size(32.dp))
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = displayName,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = tokens.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = "Open Profile & Integrations",
                    tint = tokens.textMuted,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun SettingsBentoSection(
    groups: List<SettingsMenuGroupModel>,
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
    modifier: Modifier = Modifier
) {
    val tokens = NivakThemeTokens.colors
    Column(modifier = modifier.fillMaxWidth()) {
        groups.forEachIndexed { gIdx, group ->
            if (group.items.isEmpty()) return@forEachIndexed
            if (gIdx > 0) Spacer(modifier = Modifier.height(18.dp))
            Text(
                text = group.title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = tokens.accentSoft,
                modifier = Modifier
                    .scrollCurveItem()
                    .padding(horizontal = 4.dp, vertical = 6.dp)
            )
            Spacer(modifier = Modifier.height(2.dp))

            val hasHero = group.items.size % 2 == 1
            val startPaired = if (hasHero) 1 else 0
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (hasHero) {
                    val hero = group.items.first()
                    SettingsBentoTileCard(
                        item = hero,
                        isWide = true,
                        modifier = Modifier
                            .scrollCurveItem()
                            .settingsLayoutMorphElement(
                                key = hero.key,
                                sharedTransitionScope = sharedTransitionScope,
                                animatedVisibilityScope = animatedVisibilityScope
                            )
                    )
                }
                val paired = group.items.subList(startPaired, group.items.size)
                paired.chunked(2).forEach { rowItems ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Max)
                            .scrollCurveItem(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rowItems.forEach { item ->
                            SettingsBentoTileCard(
                                item = item,
                                isWide = false,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .settingsLayoutMorphElement(
                                        key = item.key,
                                        sharedTransitionScope = sharedTransitionScope,
                                        animatedVisibilityScope = animatedVisibilityScope
                                    )
                            )
                        }
                        if (rowItems.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsBentoTileCard(
    item: SettingsMenuItemModel,
    isWide: Boolean,
    modifier: Modifier = Modifier
) {
    val tokens = NivakThemeTokens.colors
    val tileTint = item.tint ?: tokens.accent
    val shape = RoundedCornerShape(24.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(tokens.surfaceElevated)
            .border(0.85.dp, tokens.glassBorder, shape)
            .pressableScale(pressedScale = 0.96f)
            .clickable(onClick = item.onClick)
    ) {
        // Large faint angled watermark icon at bottom-right matching YumaPlayer Bento tiles
        Icon(
            imageVector = item.icon,
            contentDescription = null,
            tint = tileTint.copy(alpha = if (tokens.isDark) 0.08f else 0.07f),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .offset(x = 16.dp, y = 16.dp)
                .size(64.dp)
                .graphicsLayer { rotationZ = -12f }
        )

        if (isWide) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 82.dp)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BentoSquareBadgeIcon(icon = item.icon, accent = tileTint, boxSize = 42.dp, iconSize = 21.dp)
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = tokens.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!item.subtitle.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = item.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (item.emphasizeSubtitle) tileTint else tokens.textSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (!item.badge.isNullOrBlank()) {
                    Spacer(modifier = Modifier.width(8.dp))
                    SettingsPillBadge(text = item.badge, accent = tileTint)
                }
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = tokens.textMuted,
                    modifier = Modifier.size(19.dp)
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 116.dp)
                    .padding(16.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    BentoSquareBadgeIcon(icon = item.icon, accent = tileTint, boxSize = 40.dp, iconSize = 20.dp)
                    if (!item.badge.isNullOrBlank()) {
                        SettingsPillBadge(text = item.badge, accent = tileTint)
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = tokens.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!item.subtitle.isNullOrBlank()) {
                        Text(
                            text = item.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (item.emphasizeSubtitle) tileTint else tokens.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun SettingsM3ListSection(
    groups: List<SettingsMenuGroupModel>,
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
    modifier: Modifier = Modifier
) {
    val tokens = NivakThemeTokens.colors
    Column(modifier = modifier.fillMaxWidth()) {
        groups.forEachIndexed { gIdx, group ->
            if (group.items.isEmpty()) return@forEachIndexed
            if (gIdx > 0) Spacer(modifier = Modifier.height(18.dp))
            Text(
                text = group.title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = tokens.accentSoft,
                modifier = Modifier
                    .scrollCurveItem()
                    .padding(horizontal = 4.dp, vertical = 6.dp)
            )
            Spacer(modifier = Modifier.height(2.dp))

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                group.items.forEach { item ->
                    val tileTint = item.tint ?: tokens.accent
                    val shape = RoundedCornerShape(20.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .scrollCurveItem()
                            .settingsLayoutMorphElement(
                                key = item.key,
                                sharedTransitionScope = sharedTransitionScope,
                                animatedVisibilityScope = animatedVisibilityScope
                            )
                            .clip(shape)
                            .background(tokens.surfaceElevated)
                            .border(0.8.dp, tokens.glassBorder, shape)
                            .pressableScale(pressedScale = 0.98f)
                            .clickable(onClick = item.onClick)
                            .padding(horizontal = 14.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BentoSquareBadgeIcon(icon = item.icon, accent = tileTint, boxSize = 40.dp, iconSize = 20.dp)
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = tokens.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (!item.subtitle.isNullOrBlank()) {
                                Text(
                                    text = item.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (item.emphasizeSubtitle) tileTint else tokens.textMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (!item.badge.isNullOrBlank()) {
                            Spacer(modifier = Modifier.width(8.dp))
                            SettingsPillBadge(text = item.badge, accent = tileTint)
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = tokens.textMuted,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BentoSquareBadgeIcon(
    icon: ImageVector,
    accent: Color,
    boxSize: androidx.compose.ui.unit.Dp,
    iconSize: androidx.compose.ui.unit.Dp
) {
    val tokens = NivakThemeTokens.colors
    val badgeBg = lerp(tokens.surfaceHighest, accent, if (tokens.isDark) 0.22f else 0.16f)
    Box(
        modifier = Modifier
            .size(boxSize)
            .clip(RoundedCornerShape(13.dp))
            .background(badgeBg),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
private fun SettingsPillBadge(text: String, accent: Color) {
    val tokens = NivakThemeTokens.colors
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(accent)
            .padding(horizontal = 8.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = if (accent == tokens.accent) tokens.onAccent else Color.White
        )
    }
}

/**
 * Redesigned Material 3 Updates screen matching the inspiration screenshot (p1.jpg) & YumaPlayer.
 */
@Composable
fun UpdatesM3HeroCard(
    state: UpdateUiState,
    onCheckForUpdates: () -> Unit,
    onDownloadAndVerify: () -> Unit,
    onInstallOrRequestPermission: () -> Unit,
    onOpenGitHubReleases: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = NivakThemeTokens.colors
    val release = state.latestRelease
    val targetAsset = release?.matchedAsset ?: state.selectedAsset
    val statusHeadline = when {
        state.isChecking -> "Checking for updates…"
        state.isUpdateAvailable && release != null -> "Update available"
        state.hasChecked && release != null -> "You're up to date"
        else -> "Nivak Updates"
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(tokens.surfaceElevated)
            .border(0.85.dp, tokens.glassBorder, RoundedCornerShape(28.dp))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(tokens.accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.SystemUpdate,
                    contentDescription = null,
                    tint = tokens.accent,
                    modifier = Modifier.size(28.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = statusHeadline,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = tokens.textPrimary
                )
                Text(
                    text = if (release != null && state.isUpdateAvailable) {
                        "${release.tagName} is ready to download"
                    } else if (release != null) {
                        "Latest release: ${release.tagName}"
                    } else {
                        "Check GitHub releases for the latest build"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (state.isUpdateAvailable) tokens.accent else tokens.textSecondary
                )
            }
        }

        // Side-by-side Current -> Latest version pills matching p1.jpg
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(18.dp))
                    .background(tokens.surfaceHighest)
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Text("Current", style = MaterialTheme.typography.labelSmall, color = tokens.textMuted)
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "v${state.currentVersionName}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = tokens.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.Rounded.ArrowForward,
                contentDescription = null,
                tint = tokens.textMuted,
                modifier = Modifier.size(18.dp)
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(18.dp))
                    .background(
                        if (state.isUpdateAvailable) tokens.accent.copy(alpha = 0.16f) else tokens.surfaceHighest
                    )
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Text(
                    "Latest",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (state.isUpdateAvailable) tokens.accent else tokens.textMuted
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = release?.tagName ?: "—",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (state.isUpdateAvailable) tokens.accent else tokens.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Primary action pill + Tonal GitHub pill matching p1.jpg
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (release != null && targetAsset != null && state.isUpdateAvailable) {
                if (state.verifiedApkPath == null) {
                    Button(
                        onClick = onDownloadAndVerify,
                        enabled = !state.isDownloading,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(containerColor = tokens.accent, contentColor = tokens.onAccent),
                        modifier = Modifier.fillMaxWidth().height(50.dp)
                    ) {
                        Icon(Icons.Rounded.Download, null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (state.isDownloading) "Downloading…" else "Download & Update",
                            fontWeight = FontWeight.Bold
                        )
                    }
                } else {
                    Button(
                        onClick = onInstallOrRequestPermission,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(containerColor = tokens.accent, contentColor = tokens.onAccent),
                        modifier = Modifier.fillMaxWidth().height(50.dp)
                    ) {
                        Icon(Icons.Rounded.CheckCircle, null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (state.needsInstallPermission) "Allow Install Unknown Apps" else "Install Update",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            } else {
                Button(
                    onClick = onCheckForUpdates,
                    enabled = !state.isChecking && !state.isDownloading,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.accent, contentColor = tokens.onAccent),
                    modifier = Modifier.fillMaxWidth().height(50.dp)
                ) {
                    if (state.isChecking) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = tokens.onAccent)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Checking…", fontWeight = FontWeight.Bold)
                    } else {
                        Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Check for Update", fontWeight = FontWeight.Bold)
                    }
                }
            }

            if (release != null && targetAsset != null && !state.isUpdateAvailable) {
                FilledTonalButton(
                    onClick = if (state.verifiedApkPath == null) onDownloadAndVerify else onInstallOrRequestPermission,
                    enabled = !state.isDownloading,
                    shape = CircleShape,
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Icon(Icons.Rounded.Download, null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (state.verifiedApkPath != null) "Install ${release.tagName}" else "Reinstall ${release.tagName}",
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            FilledTonalButton(
                onClick = onOpenGitHubReleases,
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("View Changelog on GitHub", fontWeight = FontWeight.SemiBold)
            }
        }

        if (state.isDownloading) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                LinearProgressIndicator(
                    progress = { state.downloadProgress },
                    color = tokens.accent,
                    trackColor = tokens.surfaceHighest,
                    modifier = Modifier.fillMaxWidth().clip(CircleShape)
                )
                val dlMb = state.downloadedBytes / (1024.0 * 1024.0)
                val totMb = state.totalBytes / (1024.0 * 1024.0)
                Text(
                    text = if (state.totalBytes > 0L) {
                        String.format(java.util.Locale.US, "Downloading… %.1f / %.1f MB (%.0f%%)", dlMb, totMb, state.downloadProgress * 100f)
                    } else {
                        String.format(java.util.Locale.US, "Downloading… %.1f MB", dlMb)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textSecondary
                )
            }
        }

        val summary = state.verificationSummary
        if (summary != null && (!summary.allPassed || state.verifiedApkPath != null)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(tokens.surfaceHighest)
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (summary.allPassed) Icons.Rounded.Verified else Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = if (summary.allPassed) tokens.accent else MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (summary.allPassed) "Update verified and ready to install." else (summary.errorMessage ?: "Verification failed"),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (summary.allPassed) tokens.textPrimary else MaterialTheme.colorScheme.error
                )
            }
        } else if (!state.checkError.isNullOrBlank()) {
            Text(
                text = state.checkError,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        } else if (!state.verificationError.isNullOrBlank()) {
            Text(
                text = state.verificationError,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}

@Composable
fun UpdatesChannelBadgeCard(
    channelName: String = "Release",
    modifier: Modifier = Modifier
) {
    val tokens = NivakThemeTokens.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(tokens.surfaceElevated)
            .border(0.85.dp, tokens.glassBorder, RoundedCornerShape(22.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BentoSquareBadgeIcon(icon = Icons.Rounded.Tune, accent = tokens.accent, boxSize = 38.dp, iconSize = 19.dp)
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text("Update Channel", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = tokens.textPrimary)
            Text(channelName, style = MaterialTheme.typography.bodySmall, color = tokens.textMuted)
        }
        Surface(
            shape = CircleShape,
            color = tokens.accent.copy(alpha = 0.16f)
        ) {
            Text(
                text = channelName,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = tokens.accent,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
            )
        }
    }
}
