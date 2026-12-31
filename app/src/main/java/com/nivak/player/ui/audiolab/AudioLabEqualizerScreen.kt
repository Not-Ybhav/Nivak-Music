@file:OptIn(ExperimentalMaterial3Api::class)

package com.nivak.player.ui.audiolab

import android.content.Context
import android.content.Intent
import android.media.audiofx.AudioEffect
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nivak.player.player.audio.lab.AudioLabEqPreset
import com.nivak.player.player.audio.lab.AudioLabEqPresets
import com.nivak.player.player.audio.lab.AudioLabEqSettings
import com.nivak.player.player.audio.lab.EqProfile
import com.nivak.player.player.audio.lab.EqProfilesJsonCodec
import com.nivak.player.player.audio.lab.EqProfilesPayload
import com.nivak.player.player.audio.lab.ResponseCurve
import com.nivak.player.player.audio.lab.StandardEqFrequencies
import com.nivak.player.player.audio.lab.toEqProfile
import com.nivak.player.ui.theme.NivakThemeTokens
import com.nivak.player.ui.theme.pressableScale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.UUID
import kotlin.math.ln

private val GridFrequencies = doubleArrayOf(60.0, 250.0, 1000.0, 4000.0, 16000.0)

@Composable
fun AudioLabEqualizerScreen(
    onBack: () -> Unit,
    isPlaying: Boolean,
    audioSessionId: Int,
    viewModel: AudioLabViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val tokens = NivakThemeTokens.colors

    ListenToAudioTap(active = isPlaying)

    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var showSaveProfileDialog by rememberSaveable { mutableStateOf(false) }
    var showPresetSheet by rememberSaveable { mutableStateOf(false) }
    var pendingExportJson by rememberSaveable { mutableStateOf<String?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        val raw = pendingExportJson ?: return@rememberLauncherForActivityResult
        pendingExportJson = null
        if (uri == null) return@rememberLauncherForActivityResult
        coroutineScope.launch {
            exportEqProfileToUri(context, uri, raw)
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        coroutineScope.launch {
            val profiles = importEqProfilesFromUri(
                context = context,
                uri = uri,
                existingIds = state.customEqPresets.map { it.id }.toSet(),
            ) ?: return@launch
            val count = withContext(Dispatchers.Main) { viewModel.importEqPresets(profiles) }
            if (count > 0) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, "Imported $count EQ profile(s)", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val systemEqLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {}

    val builtinIds = remember { AudioLabEqPresets.All.map { it.id }.toSet() }
    val customIds = remember(state.customEqPresets) { state.customEqPresets.map { it.id }.toSet() }
    val allPresets = remember(state.customEqPresets) {
        AudioLabEqPresets.All + state.customEqPresets.filterNot { it.id in builtinIds }
    }
    val activePreset = remember(allPresets, state.eq.presetId) {
        allPresets.firstOrNull { it.id == state.eq.presetId } ?: AudioLabEqPresets.Flat
    }

    if (showSaveProfileDialog) {
        SaveEqProfileDialog(
            onDismiss = { showSaveProfileDialog = false },
            onSave = { name ->
                viewModel.saveCustomEqPreset(name)
                showSaveProfileDialog = false
            },
        )
    }

    if (showPresetSheet) {
        EqPresetPickerSheet(
            presets = allPresets,
            customIds = customIds,
            selectedPresetId = state.eq.presetId,
            onSelect = { preset ->
                if (preset.id in customIds) {
                    viewModel.applyCustomEqPreset(preset)
                } else {
                    viewModel.applyEqPreset(preset)
                }
                showPresetSheet = false
            },
            onDeleteCustom = { id ->
                viewModel.deleteCustomEqPreset(id)
            },
            onDismiss = { showPresetSheet = false },
        )
    }

    AudioLabSubShell(
        title = "Equalizer",
        onBack = onBack,
    ) {
        item(key = "eq_curve") {
            EqResponseCurveCard(
                eq = state.eq,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        item(key = "eq_controls") {
            LabSectionHeading("Equalizer")
        }

        item(key = "eq_card") {
            AudioLabCard {
                LabSwitchRow(
                    title = "Enable equalizer",
                    subtitle = if (state.eq.enabled) {
                        "DSP Equalizer is active (system EQ bypassed)"
                    } else {
                        "System Equalizer is active"
                    },
                    icon = {
                        Icon(
                            imageVector = Icons.Rounded.Equalizer,
                            contentDescription = null,
                            tint = if (state.eq.enabled) tokens.accent else tokens.textSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                    },
                    checked = state.eq.enabled,
                    onCheckedChange = viewModel::setEqEnabled,
                )

                AnimatedVisibility(
                    visible = state.eq.enabled,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically(),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        EqActionRow(
                            title = "Preset",
                            subtitle = eqPresetLabel(activePreset),
                            icon = Icons.Rounded.Tune,
                            showChevron = true,
                            onClick = { showPresetSheet = true },
                        )

                        LabSliderRow(
                            title = "Preamp",
                            value = state.eq.preampDb,
                            range = -12f..12f,
                            valueText = String.format(Locale.US, "%+.1f dB", state.eq.preampDb),
                            onValueChange = viewModel::setEqPreamp,
                        )

                        EqBandsCard(
                            bandGainsDb = state.eq.bandGainsDb,
                            onBandGainChange = viewModel::setEqBandGain,
                        )

                        EqActionRow(
                            title = "Reset EQ",
                            icon = Icons.Rounded.Replay,
                            onClick = viewModel::resetEq,
                        )
                        EqActionRow(
                            title = "Save profile",
                            icon = Icons.Rounded.BookmarkBorder,
                            onClick = { showSaveProfileDialog = true },
                        )
                        EqActionRow(
                            title = "Export profile",
                            icon = Icons.Rounded.FileDownload,
                            onClick = {
                                val activeName = state.customEqPresets
                                    .firstOrNull { it.id == state.eq.presetId }?.name
                                    ?: state.eq.presetId.ifBlank { "Custom" }
                                val profile = state.eq.toEqProfile(
                                    id = state.eq.presetId.ifBlank { "custom" },
                                    name = activeName,
                                )
                                pendingExportJson = EqProfilesJsonCodec.encode(EqProfilesPayload(listOf(profile)))
                                exportLauncher.launch("equalizer-eq.json")
                            },
                        )
                        EqActionRow(
                            title = "Import profile",
                            icon = Icons.Rounded.FileUpload,
                            onClick = { importLauncher.launch(arrayOf("application/json")) },
                        )
                    }
                }
            }
        }

        item(key = "eq_system_btn") {
            OutlinedButton(
                onClick = {
                    try {
                        val intent = Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL).apply {
                            if (audioSessionId > 0) {
                                putExtra(AudioEffect.EXTRA_AUDIO_SESSION, audioSessionId)
                            }
                            putExtra(AudioEffect.EXTRA_PACKAGE_NAME, context.packageName)
                            putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
                        }
                        if (intent.resolveActivity(context.packageManager) != null) {
                            systemEqLauncher.launch(intent)
                        } else {
                            Toast.makeText(context, "No system equalizer found", Toast.LENGTH_SHORT).show()
                        }
                    } catch (_: Exception) {
                        Toast.makeText(context, "No system equalizer found", Toast.LENGTH_SHORT).show()
                    }
                },
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = tokens.surfaceElevated.copy(alpha = 0.72f),
                    contentColor = tokens.textPrimary,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
            ) {
                Text(
                    text = "Open system equalizer",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun EqResponseCurveCard(
    eq: AudioLabEqSettings,
    modifier: Modifier = Modifier,
) {
    val tokens = NivakThemeTokens.colors
    val curve = remember { ResponseCurve(ResponseCurve.logSpaced(128)) }
    val magnitudes = remember(eq) {
        val parametric = eq.toParametricEq()
        curve.response(parametric.bands)
    }

    AudioLabCard(modifier = modifier) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(142.dp),
        ) {
            val padH = 8.dp.toPx()
            val padV = 10.dp.toPx()
            val plotW = (size.width - padH * 2f).coerceAtLeast(1f)
            val plotH = (size.height - padV * 2f).coerceAtLeast(1f)
            val midY = padV + plotH * 0.5f

            val minLog = ln(20.0)
            val maxLog = ln(20_000.0)
            fun xForFreq(freq: Double): Float {
                val t = ((ln(freq.coerceIn(20.0, 20_000.0)) - minLog) / (maxLog - minLog)).toFloat()
                return padH + t * plotW
            }

            fun yForDb(db: Float): Float {
                val norm = (db / 15f).coerceIn(-1f, 1f)
                return midY - norm * (plotH * 0.5f)
            }

            val gridColor = tokens.textSecondary.copy(alpha = 0.16f)
            GridFrequencies.forEach { freq ->
                val x = xForFreq(freq)
                drawLine(gridColor, Offset(x, padV), Offset(x, padV + plotH), 1.dp.toPx())
            }
            drawLine(
                color = tokens.textSecondary.copy(alpha = 0.30f),
                start = Offset(padH, midY),
                end = Offset(padH + plotW, midY),
                strokeWidth = 1.dp.toPx(),
            )

            val strokeColor = if (eq.enabled) tokens.accent else tokens.textSecondary.copy(alpha = 0.45f)
            val linePath = Path()
            val fillPath = Path()

            curve.frequencies.forEachIndexed { index, freq ->
                val x = xForFreq(freq)
                val db = if (eq.enabled) magnitudes[index].toFloat() else 0f
                val y = yForDb(db)
                if (index == 0) {
                    linePath.moveTo(x, y)
                    fillPath.moveTo(x, midY)
                    fillPath.lineTo(x, y)
                } else {
                    linePath.lineTo(x, y)
                    fillPath.lineTo(x, y)
                }
            }
            fillPath.lineTo(xForFreq(curve.frequencies.last()), midY)
            fillPath.close()

            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(strokeColor.copy(alpha = 0.28f), Color.Transparent),
                    startY = padV,
                    endY = padV + plotH,
                ),
            )
            drawPath(
                path = linePath,
                color = strokeColor,
                style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
            )

            val dotRadius = 3.5.dp.toPx()
            StandardEqFrequencies.forEachIndexed { index, freq ->
                val gain = if (eq.enabled) eq.bandGainsDb.getOrElse(index) { 0f } else 0f
                val center = Offset(xForFreq(freq.toDouble()), yForDb(gain))
                drawCircle(color = tokens.surfaceElevated, radius = dotRadius + 1.2.dp.toPx(), center = center)
                drawCircle(color = strokeColor, radius = dotRadius, center = center)
            }
        }
    }
}

@Composable
private fun EqBandsCard(
    bandGainsDb: List<Float>,
    onBandGainChange: (Int, Float) -> Unit,
) {
    val tokens = NivakThemeTokens.colors
    val primary = tokens.accent
    val trackColor = tokens.textSecondary.copy(alpha = 0.26f)
    val surfaceColor = tokens.surfaceElevated

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        StandardEqFrequencies.forEachIndexed { index, freq ->
            val gain = bandGainsDb.getOrElse(index) { 0f }.coerceIn(-12f, 12f)
            val label = if (freq >= 1000) "${freq / 1000}k" else "$freq"
            Column(
                modifier = Modifier.width(42.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(128.dp)
                        .pointerInput(index) {
                            detectTapGestures { offset ->
                                val norm = (1f - offset.y / size.height).coerceIn(0f, 1f)
                                onBandGainChange(index, (norm * 24f - 12f).coerceIn(-12f, 12f))
                            }
                        }
                        .pointerInput(index) {
                            detectVerticalDragGestures { change, _ ->
                                change.consume()
                                val norm = (1f - change.position.y / size.height).coerceIn(0f, 1f)
                                onBandGainChange(index, (norm * 24f - 12f).coerceIn(-12f, 12f))
                            }
                        },
                ) {
                    val cx = size.width * 0.5f
                    val top = 12.dp.toPx()
                    val bottom = size.height - 12.dp.toPx()
                    val midY = (top + bottom) * 0.5f
                    val norm = ((gain + 12f) / 24f).coerceIn(0f, 1f)
                    val thumbY = bottom - norm * (bottom - top)
                    drawLine(
                        color = trackColor,
                        start = Offset(cx, top),
                        end = Offset(cx, bottom),
                        strokeWidth = 6.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                    drawLine(
                        color = primary,
                        start = Offset(cx, midY),
                        end = Offset(cx, thumbY),
                        strokeWidth = 6.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                    drawCircle(color = surfaceColor, radius = 10.dp.toPx(), center = Offset(cx, thumbY))
                    drawCircle(color = primary, radius = 7.dp.toPx(), center = Offset(cx, thumbY))
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textSecondary,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun EqActionRow(
    title: String,
    icon: ImageVector,
    subtitle: String? = null,
    showChevron: Boolean = false,
    onClick: () -> Unit,
) {
    val tokens = NivakThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .pressableScale(pressedScale = 0.985f)
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(tokens.surfaceHighest),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tokens.textSecondary,
                modifier = Modifier.size(19.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = tokens.textPrimary,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (showChevron) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = tokens.textMuted,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun EqPresetPickerSheet(
    presets: List<AudioLabEqPreset>,
    customIds: Set<String>,
    selectedPresetId: String,
    onSelect: (AudioLabEqPreset) -> Unit,
    onDeleteCustom: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val tokens = NivakThemeTokens.colors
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
                    text = "Preset",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = tokens.textPrimary,
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = tokens.textSecondary)
                }
            }
            Spacer(Modifier.height(10.dp))
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(presets, key = { it.id }) { preset ->
                    val selected = preset.id == selectedPresetId
                    val isCustom = preset.id in customIds
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (selected) tokens.accent.copy(alpha = 0.14f) else tokens.surfaceHighest)
                            .border(
                                1.dp,
                                if (selected) tokens.accent else tokens.glassBorder,
                                RoundedCornerShape(14.dp),
                            )
                            .clickable { onSelect(preset) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = eqPresetLabel(preset),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                color = if (selected) tokens.accent else tokens.textPrimary,
                            )
                            if (isCustom) {
                                Text(
                                    text = "Custom profile",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.textMuted,
                                )
                            }
                        }
                        if (isCustom) {
                            IconButton(
                                onClick = { onDeleteCustom(preset.id) },
                                modifier = Modifier.size(32.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Delete preset",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                        if (selected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = tokens.accent,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SaveEqProfileDialog(
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    val tokens = NivakThemeTokens.colors
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = tokens.surfaceElevated,
        titleContentColor = tokens.textPrimary,
        textContentColor = tokens.textSecondary,
        title = {
            Text(
                text = "Save profile",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                placeholder = { Text("Profile name") },
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = { onSave(name.trim()) },
            ) {
                Text("Save", color = tokens.accent, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = tokens.textSecondary)
            }
        },
    )
}

private fun eqPresetLabel(preset: AudioLabEqPreset): String = when (preset.id) {
    "flat" -> "Flat"
    "bass_boost" -> "Bass Boost"
    "vocal" -> "Vocal"
    "treble_boost" -> "Treble Boost"
    "warm" -> "Warm"
    "studio" -> "Studio"
    "club" -> "Club"
    "acoustic" -> "Acoustic"
    else -> preset.name
}

private suspend fun exportEqProfileToUri(
    context: Context,
    uri: Uri,
    rawJson: String,
) {
    val success = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openOutputStream(uri)?.use { stream ->
                stream.write(rawJson.toByteArray(Charsets.UTF_8))
            } ?: error("No output stream")
        }.isSuccess
    }
    withContext(Dispatchers.Main) {
        Toast.makeText(
            context,
            if (success) "EQ profile exported" else "Failed to export EQ profile",
            Toast.LENGTH_SHORT,
        ).show()
    }
}

private suspend fun importEqProfilesFromUri(
    context: Context,
    uri: Uri,
    existingIds: Set<String>,
): List<EqProfile>? = withContext(Dispatchers.IO) {
    val raw = runCatching {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            stream.readBytes().toString(Charsets.UTF_8)
        }
    }.getOrNull()

    if (raw.isNullOrBlank()) {
        withContext(Dispatchers.Main) {
            Toast.makeText(context, "Failed to import EQ profile", Toast.LENGTH_SHORT).show()
        }
        return@withContext null
    }

    val decoded = EqProfilesJsonCodec.decodeProfiles(raw)
    if (decoded.isEmpty()) {
        withContext(Dispatchers.Main) {
            Toast.makeText(context, "Invalid EQ profile JSON", Toast.LENGTH_SHORT).show()
        }
        return@withContext null
    }

    val knownIds = existingIds.toMutableSet()
    decoded.map { p ->
        val baseName = p.name.trim().ifBlank { "Imported profile" }
        val incomingId = p.id.trim()
        val finalId = if (incomingId.isBlank() || !knownIds.add(incomingId)) {
            generateSequence { UUID.randomUUID().toString() }.first { knownIds.add(it) }
        } else {
            incomingId
        }
        p.copy(id = finalId, name = baseName)
    }
}
