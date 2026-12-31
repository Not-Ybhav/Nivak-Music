@file:OptIn(ExperimentalMaterial3Api::class)

package com.nivak.player.ui.audiolab.stage

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nivak.player.player.audio.lab.StageListener
import com.nivak.player.player.audio.lab.StageNativeConstants
import com.nivak.player.player.audio.lab.StageObject
import com.nivak.player.player.audio.lab.StagePreset
import com.nivak.player.player.audio.lab.StagePresets
import com.nivak.player.player.audio.lab.StageSettings
import com.nivak.player.player.audio.lab.StageSource
import com.nivak.player.player.audio.lab.StageSpeakers
import com.nivak.player.player.audio.lab.StageWalls
import com.nivak.player.ui.audiolab.AudioLabCard
import com.nivak.player.ui.audiolab.LabSectionHeading
import com.nivak.player.ui.audiolab.LabSliderRow
import com.nivak.player.ui.audiolab.LabSwitchRow
import com.nivak.player.ui.theme.M3DottedSlider
import com.nivak.player.ui.theme.NivakThemeTokens
import com.nivak.player.ui.theme.pressableScale
import java.util.Locale

@Composable
internal fun StageControlsPanel(
    stage: StageSettings,
    selectedKey: Int,
    onSelect: (Int) -> Unit,
    onEnabledChange: (Boolean) -> Unit,
    onUpdateObject: (Int, (StageObject) -> StageObject) -> Unit,
    onUpdateListener: ((StageListener) -> StageListener) -> Unit,
    onRemoveObject: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = rememberStageCanvasPalette()
    val tokens = NivakThemeTokens.colors

    AudioLabCard(modifier = modifier) {
        LabSwitchRow(
            title = "Enable Stage",
            subtitle = "Position sound sources inside a 3D acoustic room",
            icon = {
                Icon(
                    imageVector = Icons.Rounded.GraphicEq,
                    contentDescription = null,
                    tint = if (stage.enabled) tokens.accent else tokens.textSecondary,
                    modifier = Modifier.size(20.dp),
                )
            },
            checked = stage.enabled,
            onCheckedChange = onEnabledChange,
        )

        AnimatedVisibility(
            visible = stage.enabled,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(vertical = 8.dp),
                ) {
                    item(key = ListenerKey) {
                        StageChip(
                            label = "You",
                            selected = selectedKey == ListenerKey,
                            onClick = { onSelect(ListenerKey) },
                            dotColor = palette.listener,
                        )
                    }
                    items(
                        items = stage.objects,
                        key = { it.id },
                    ) { obj ->
                        val sameCount = stage.objects.count { it.source == obj.source }
                        val indexInType = stage.objects.filter { it.source == obj.source }.indexOfFirst { it.id == obj.id } + 1
                        val base = stageSourceLabel(obj.source)
                        val label = if (sameCount > 1) "$base $indexInType" else base
                        StageChip(
                            label = label,
                            selected = selectedKey == obj.id,
                            onClick = { onSelect(obj.id) },
                            dotColor = palette.colorFor(obj.source),
                        )
                    }
                }

                Spacer(Modifier.height(6.dp))

                val selectedObject = stage.objects.firstOrNull { it.id == selectedKey }
                if (selectedKey == ListenerKey) {
                    ListenerControlCard(
                        listener = stage.listener,
                        onUpdateListener = onUpdateListener,
                    )
                } else if (selectedObject != null) {
                    val canRemove = stage.objects.count { it.source == selectedObject.source } > 1
                    ObjectControlCard(
                        obj = selectedObject,
                        canRemove = canRemove,
                        onUpdateObject = { transform -> onUpdateObject(selectedObject.id, transform) },
                        onRemove = { onRemoveObject(selectedObject.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ListenerControlCard(
    listener: StageListener,
    onUpdateListener: ((StageListener) -> StageListener) -> Unit,
) {
    val tokens = NivakThemeTokens.colors
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = "You (Listener)",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = tokens.textPrimary,
        )
        StageAxisSlider("X", listener.x, -1f..1f) { v -> onUpdateListener { it.copy(x = v) } }
        StageAxisSlider("Y", listener.y, 0f..1f) { v -> onUpdateListener { it.copy(y = v) } }
        StageAxisSlider("Z", listener.z, -1f..1f) { v -> onUpdateListener { it.copy(z = v) } }
        StageAxisSlider(
            label = "Yaw",
            value = listener.yaw,
            range = -180f..180f,
            valueText = "${listener.yaw.toInt()}°",
        ) { v -> onUpdateListener { it.copy(yaw = v) } }
    }
}

@Composable
private fun ObjectControlCard(
    obj: StageObject,
    canRemove: Boolean,
    onUpdateObject: ((StageObject) -> StageObject) -> Unit,
    onRemove: () -> Unit,
) {
    val tokens = NivakThemeTokens.colors
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stageSourceLabel(obj.source),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = tokens.textPrimary,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                StageChip(
                    label = if (obj.muted) "Unmute" else "Mute",
                    selected = obj.muted,
                    onClick = { onUpdateObject { it.copy(muted = !it.muted) } },
                )
                StageChip(
                    label = if (obj.solo) "Unsolo" else "Solo",
                    selected = obj.solo,
                    onClick = { onUpdateObject { it.copy(solo = !it.solo) } },
                )
                if (canRemove) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.error.copy(alpha = 0.14f))
                            .pressableScale(pressedScale = 0.9f)
                            .clickable(onClick = onRemove),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Remove source",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
        StageAxisSlider("X", obj.x, -1f..1f) { v -> onUpdateObject { it.copy(x = v) } }
        StageAxisSlider("Y", obj.y, 0f..1f) { v -> onUpdateObject { it.copy(y = v) } }
        StageAxisSlider("Z", obj.z, -1f..1f) { v -> onUpdateObject { it.copy(z = v) } }
        StageAxisSlider(
            label = "Level",
            value = obj.levelDb,
            range = -12f..6f,
            valueText = String.format(Locale.US, "%+.1f dB", obj.levelDb),
        ) { v -> onUpdateObject { it.copy(levelDb = v) } }
        if (obj.source == StageSource.Ambience) {
            StageAxisSlider(
                label = "Width",
                value = obj.width,
                range = 0f..1f,
                valueText = "${(obj.width * 100).toInt()}%",
            ) { v -> onUpdateObject { it.copy(width = v) } }
        }
    }
}

@Composable
internal fun StagePresetsPanel(
    selectedPresetId: String?,
    onPresetSelected: (StagePreset) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        LabSectionHeading("Stage Presets")
        Spacer(Modifier.height(6.dp))
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(
                items = StagePresets.All,
                key = { it.id },
            ) { preset ->
                StageChip(
                    label = stagePresetLabel(preset.id),
                    selected = preset.id == selectedPresetId,
                    onClick = { onPresetSelected(preset) },
                )
            }
        }
    }
}

@Composable
internal fun StageRoomSettingsPanel(
    stage: StageSettings,
    onUpdateStage: ((StageSettings) -> StageSettings) -> Unit,
    onSetSpeakers: (StageSpeakers) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = NivakThemeTokens.colors
    AudioLabCard(modifier = modifier) {
        Text(
            text = "Wall material",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = tokens.textPrimary,
        )
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            StageWalls.entries.forEach { wall ->
                val selected = stage.walls == wall
                val label = when (wall) {
                    StageWalls.Soft -> "Soft"
                    StageWalls.Wood -> "Wood"
                    StageWalls.Concrete -> "Concrete"
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) tokens.accent else tokens.surfaceHighest)
                        .border(
                            0.8.dp,
                            if (selected) tokens.accent else tokens.glassBorder,
                            RoundedCornerShape(12.dp),
                        )
                        .pressableScale(pressedScale = 0.96f)
                        .clickable { onUpdateStage { it.copy(presetId = null, walls = wall) } },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) tokens.onAccent else tokens.textPrimary,
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        LabSliderRow(
            title = "Room size",
            value = stage.roomSize,
            range = 0f..1f,
            valueText = "${(stage.roomSize * 100).toInt()}%",
            onValueChange = { v -> onUpdateStage { it.copy(presetId = null, roomSize = v) } },
        )
        LabSliderRow(
            title = "Reflections",
            value = stage.roomAmount,
            range = 0f..1f,
            valueText = "${(stage.roomAmount * 100).toInt()}%",
            onValueChange = { v -> onUpdateStage { it.copy(presetId = null, roomAmount = v) } },
        )
        LabSliderRow(
            title = "Master level",
            value = stage.levelDb,
            range = -12f..6f,
            valueText = String.format(Locale.US, "%+.1f dB", stage.levelDb),
            onValueChange = { v -> onUpdateStage { it.copy(levelDb = v) } },
        )

        Spacer(Modifier.height(6.dp))
        Text(
            text = "On phone speaker",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = tokens.textPrimary,
        )
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            StageSpeakers.entries.forEach { mode ->
                val selected = stage.onSpeakers == mode
                val label = when (mode) {
                    StageSpeakers.Off -> "Off"
                    StageSpeakers.Stereo -> "Stereo"
                    StageSpeakers.Keep3D -> "Keep 3D"
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) tokens.accent else tokens.surfaceHighest)
                        .border(
                            0.8.dp,
                            if (selected) tokens.accent else tokens.glassBorder,
                            RoundedCornerShape(12.dp),
                        )
                        .pressableScale(pressedScale = 0.96f)
                        .clickable { onSetSpeakers(mode) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) tokens.onAccent else tokens.textPrimary,
                    )
                }
            }
        }
    }
}

@Composable
internal fun StageAxisSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    valueText: String = String.format(Locale.US, "%.2f", value),
    onValueChange: (Float) -> Unit,
) {
    val tokens = NivakThemeTokens.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = tokens.textSecondary,
            modifier = Modifier.weight(0.18f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        M3DottedSlider(
            value = value.coerceIn(range),
            onValueChange = onValueChange,
            valueRange = range,
            modifier = Modifier.weight(0.64f),
        )
        Text(
            text = valueText,
            style = MaterialTheme.typography.labelSmall,
            color = tokens.textSecondary,
            textAlign = TextAlign.End,
            modifier = Modifier
                .weight(0.18f)
                .widthIn(min = 52.dp),
            maxLines = 1,
        )
    }
}

@Composable
internal fun StageChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    dotColor: Color? = null,
) {
    val tokens = NivakThemeTokens.colors
    val shape = RoundedCornerShape(12.dp)
    val bg = if (selected) tokens.accent else tokens.surfaceHighest
    val fg = if (selected) tokens.onAccent else tokens.textPrimary

    Box(
        modifier = Modifier
            .height(34.dp)
            .clip(shape)
            .background(bg)
            .border(0.8.dp, if (selected) tokens.accent else tokens.glassBorder, shape)
            .pressableScale(pressedScale = 0.95f)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (dotColor != null) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(if (selected) fg else dotColor),
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun StageAddSheet(
    visible: Boolean,
    objects: List<StageObject>,
    onAddSource: (StageSource) -> Unit,
    onDismiss: () -> Unit,
) {
    if (!visible) return
    val tokens = NivakThemeTokens.colors
    val sources = remember { StageSource.entries }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = tokens.surfaceElevated,
        contentColor = tokens.textPrimary,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Add source",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = tokens.textPrimary,
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = tokens.textSecondary)
                }
            }
            Spacer(Modifier.height(10.dp))
            sources.forEach { source ->
                val count = objects.count { it.source == source }
                val canAdd = count < StageNativeConstants.Copies
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp)
                        .alpha(if (canAdd) 1f else 0.5f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(tokens.surfaceHighest)
                        .border(0.75.dp, tokens.glassBorder, RoundedCornerShape(14.dp))
                        .clickable(enabled = canAdd) {
                            onAddSource(source)
                            onDismiss()
                        }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stageSourceLabel(source),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = tokens.textPrimary,
                    )
                    Text(
                        text = if (canAdd) {
                            "$count / ${StageNativeConstants.Copies}"
                        } else {
                            "$count / ${StageNativeConstants.Copies} • Max reached"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.textMuted,
                    )
                }
            }
        }
    }
}

internal fun stagePresetLabel(id: String): String = when (id) {
    "studio" -> "Studio"
    "living" -> "Living Room"
    "front_row" -> "Front Row"
    "on_stage" -> "On Stage"
    "around" -> "Around"
    "hall" -> "Concert Hall"
    else -> id
}

internal fun stageSourceLabel(source: StageSource): String = when (source) {
    StageSource.Vocal -> "Vocal"
    StageSource.Center -> "Center"
    StageSource.Left -> "Left"
    StageSource.Right -> "Right"
    StageSource.Ambience -> "Ambience"
    StageSource.Sub -> "Sub"
}
