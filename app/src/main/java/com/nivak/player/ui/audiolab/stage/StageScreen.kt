package com.nivak.player.ui.audiolab.stage

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nivak.player.ui.audiolab.AudioLabSubShell
import com.nivak.player.ui.audiolab.AudioLabViewModel
import com.nivak.player.ui.audiolab.LabSectionHeading
import com.nivak.player.ui.audiolab.ListenToAudioTap

@Composable
fun StageScreen(
    onBack: () -> Unit,
    isPlaying: Boolean,
    viewModel: AudioLabViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val stage = state.stage

    ListenToAudioTap(active = isPlaying)

    var selectedKey by remember { mutableIntStateOf(ListenerKey) }
    var showAddSheet by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize()) {
        AudioLabSubShell(
            title = "Stage",
            onBack = onBack,
        ) {
            item(key = "stage_room") {
                StageRoom(
                    stage = stage,
                    selectedKey = selectedKey,
                    onSelect = { selectedKey = it },
                    onMoveObject = { id, x, y, z ->
                        viewModel.updateStageObject(id) { it.copy(x = x, y = y, z = z) }
                    },
                    onMoveListener = { x, y, z ->
                        viewModel.updateStageListener { it.copy(x = x, y = y, z = z) }
                    },
                    onOpenAddSheet = { showAddSheet = true },
                    stageLevelsProvider = { viewModel.stageLevels },
                    isPlaying = isPlaying,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            item(key = "stage_controls") {
                StageControlsPanel(
                    stage = stage,
                    selectedKey = selectedKey,
                    onSelect = { selectedKey = it },
                    onEnabledChange = { enabled -> viewModel.updateStage { it.copy(enabled = enabled) } },
                    onUpdateObject = viewModel::updateStageObject,
                    onUpdateListener = viewModel::updateStageListener,
                    onRemoveObject = { id ->
                        if (viewModel.removeStageObject(id) && selectedKey == id) {
                            selectedKey = ListenerKey
                        }
                    },
                )
            }

            item(key = "stage_presets") {
                StagePresetsPanel(
                    selectedPresetId = stage.presetId,
                    onPresetSelected = viewModel::applyStagePreset,
                )
            }

            item(key = "stage_room_heading") {
                LabSectionHeading("Room Acoustics & Output")
            }

            item(key = "stage_room_settings") {
                StageRoomSettingsPanel(
                    stage = stage,
                    onUpdateStage = viewModel::updateStage,
                    onSetSpeakers = viewModel::setStageSpeakers,
                )
            }
        }

        StageAddSheet(
            visible = showAddSheet,
            objects = stage.objects,
            onAddSource = { source ->
                if (viewModel.addStageObject(source)) {
                    viewModel.state.value.stage.objects.lastOrNull()?.let { created ->
                        selectedKey = created.id
                    }
                }
            },
            onDismiss = { showAddSheet = false },
        )
    }
}
