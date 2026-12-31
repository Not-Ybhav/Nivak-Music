package com.nivak.player.ui.audiolab

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import com.nivak.player.data.preferences.SettingsDataStore
import com.nivak.player.domain.model.AppSettings
import com.nivak.player.domain.model.AudioPassMode
import com.nivak.player.domain.model.OutputPrecisionMode
import com.nivak.player.player.AudioPipelineStateHolder
import com.nivak.player.player.PlaybackController
import com.nivak.player.player.audio.lab.AudioFxService
import com.nivak.player.player.audio.lab.AudioLabEqPreset
import com.nivak.player.player.audio.lab.AudioLabSpeedPitchTemplate
import com.nivak.player.player.audio.lab.AudioLabState
import com.nivak.player.player.audio.lab.AudioLabStore
import com.nivak.player.player.audio.lab.EightDParams
import com.nivak.player.player.audio.lab.EqProfile
import com.nivak.player.player.audio.lab.LoudnessParams
import com.nivak.player.player.audio.lab.ReverbParams
import com.nivak.player.player.audio.lab.SpatialParams
import com.nivak.player.player.audio.lab.SpeedPitchParams
import com.nivak.player.player.audio.lab.StageListener
import com.nivak.player.player.audio.lab.StageObject
import com.nivak.player.player.audio.lab.StagePreset
import com.nivak.player.player.audio.lab.StageSettings
import com.nivak.player.player.audio.lab.StageSource
import com.nivak.player.player.audio.lab.StageSpeakers
import com.nivak.player.player.audio.pass.AudioOutputs
import com.nivak.player.player.audio.pass.AudioPass
import com.nivak.player.player.audio.pass.AudioPassController
import com.nivak.player.player.audio.pass.PassBlocker
import javax.inject.Inject

@HiltViewModel
class AudioLabViewModel @Inject constructor(
    private val store: AudioLabStore,
    private val audioFxService: AudioFxService,
    private val audioPassController: AudioPassController,
    private val settingsDataStore: SettingsDataStore,
    private val audioPipelineStateHolder: AudioPipelineStateHolder,
    private val playbackController: PlaybackController,
) : ViewModel() {

    val state: StateFlow<AudioLabState> = store.state
    val bypassed: StateFlow<Boolean> = store.bypassed

    val settings: StateFlow<AppSettings> = settingsDataStore.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

    val devices: StateFlow<List<AudioOutputs.Device>> = audioPassController.devices
    val mixer: StateFlow<AudioOutputs.Mixer?> = audioPassController.mixer
    val passStatus: StateFlow<AudioPass.Status> = audioPassController.passStatus
    val passSkip: StateFlow<AudioPass.Skip?> = audioPassController.audioPass.skip
    val dacVolume: StateFlow<AudioPass.DacVolume?> = audioPassController.dacVolume
    val usbPermitted: StateFlow<Boolean?> = audioPassController.usbPermitted
    val passBlockers: StateFlow<Set<PassBlocker>> = audioPassController.passBlockers
    val canRestorePassBlockers: StateFlow<Boolean> = audioPassController.canRestorePassBlockers
    val telemetry = audioPipelineStateHolder.telemetry

    val stageLevels: FloatArray
        get() = audioFxService.stageLevels

    val loudnessReductionDb: Float
        get() = audioFxService.loudnessReductionDb

    val activeAudioSessionId: Int
        get() = audioPipelineStateHolder.telemetry.value.audioSessionId

    fun setEqEnabled(enabled: Boolean) = store.setEqEnabled(enabled)
    fun applyEqPreset(preset: AudioLabEqPreset) = store.applyEqPreset(preset)
    fun setEqPreamp(preampDb: Float) = store.setEqPreamp(preampDb)
    fun setEqBandGain(bandIndex: Int, gainDb: Float) = store.setEqBandGain(bandIndex, gainDb)
    fun resetEq() = store.resetEq()
    fun saveCustomEqPreset(name: String): AudioLabEqPreset? = store.saveCustomEqPreset(name)
    fun deleteCustomEqPreset(id: String) = store.deleteCustomEqPreset(id)
    fun applyCustomEqPreset(preset: AudioLabEqPreset) = store.applyCustomEqPreset(preset)
    fun importEqPresets(profiles: List<EqProfile>): Int = store.importEqPresets(profiles)

    fun updateReverb(transform: (ReverbParams) -> ReverbParams) = store.updateReverb(transform)
    fun updateLoudness(transform: (LoudnessParams) -> LoudnessParams) = store.updateLoudness(transform)
    fun updateSpatial(transform: (SpatialParams) -> SpatialParams) = store.updateSpatial(transform)
    fun updateEightD(transform: (EightDParams) -> EightDParams) = store.updateEightD(transform)
    fun updateSpeedPitch(transform: (SpeedPitchParams) -> SpeedPitchParams) = store.updateSpeedPitch(transform)
    fun applySpeedPitchTemplate(template: AudioLabSpeedPitchTemplate) = store.applySpeedPitchTemplate(template)

    fun updateStage(transform: (StageSettings) -> StageSettings) = store.updateStage(transform)
    fun updateStageObject(id: Int, transform: (StageObject) -> StageObject) = store.updateStageObject(id, transform)
    fun updateStageListener(transform: (StageListener) -> StageListener) = store.updateStageListener(transform)
    fun addStageObject(source: StageSource): Boolean = store.addStageObject(source)
    fun removeStageObject(id: Int): Boolean = store.removeStageObject(id)
    fun applyStagePreset(preset: StagePreset) = store.applyStagePreset(preset)
    fun setStageSpeakers(speakers: StageSpeakers) = store.setStageSpeakers(speakers)

    fun resetAllFx() {
        store.resetAllFx()
        playbackController.showStatusMessage("Reset all Audio Lab effects")
    }

    fun toggleBypass() = store.toggleBypass()
    fun applySoundProfile(profileId: String) = store.applySoundProfile(profileId)

    // Audio Pass controls
    fun setPreferUsbDac(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setPreferUsbDac(enabled) }
    }

    fun setHiResOutput(enabled: Boolean) {
        viewModelScope.launch {
            settingsDataStore.setOutputPrecisionMode(
                if (enabled) OutputPrecisionMode.FLOAT_32 else OutputPrecisionMode.PCM_16
            )
        }
    }

    fun setHiFiResampler(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setHiFiResampler(enabled) }
    }

    fun setAudioPassEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setAudioPassEnabled(enabled) }
    }

    fun setAudioPassMode(mode: AudioPassMode) {
        viewModelScope.launch { settingsDataStore.setAudioPassMode(mode) }
    }

    fun setAudioPassFixedVolume(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setAudioPassFixedVolume(enabled) }
    }

    fun setLoudnessNormalization(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setLoudnessNormalization(enabled) }
    }

    fun setLoudnessDisableOnSpeaker(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setLoudnessDisableOnSpeaker(enabled) }
    }

    fun clearPassBlockers() = audioPassController.clearPassBlockers()
    fun restorePassBlockers() = audioPassController.restorePassBlockers()
    fun requestUsbPermission() = audioPassController.requestUsbPermission()
    fun setDacVolume(db: Double) = audioPassController.setDacVolume(db)
}
