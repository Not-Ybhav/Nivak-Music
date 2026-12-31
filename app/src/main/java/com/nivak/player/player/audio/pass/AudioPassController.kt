package com.nivak.player.player.audio.pass

import android.content.Context
import androidx.media3.common.util.UnstableApi
import com.nivak.player.data.preferences.SettingsDataStore
import com.nivak.player.domain.model.AppSettings
import com.nivak.player.domain.model.OutputPrecisionMode
import com.nivak.player.domain.model.TransitionMode
import com.nivak.player.player.audio.lab.AudioLabStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
@UnstableApi
class AudioPassController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsDataStore: SettingsDataStore,
    private val audioLabStore: AudioLabStore,
) {
    private val scope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())

    val outputs: AudioOutputs = AudioOutputs(context)
    val audioPass: AudioPass = AudioPass(context, outputs)

    private val _passBlockers = MutableStateFlow<Set<PassBlocker>>(emptySet())
    val passBlockers: StateFlow<Set<PassBlocker>> = _passBlockers.asStateFlow()

    val canRestorePassBlockers: StateFlow<Boolean> = settingsDataStore.settings
        .map { it.audioPassRestoreJson.isNotBlank() }
        .distinctUntilChanged()
        .stateIn(scope, SharingStarted.Eagerly, false)

    val devices: StateFlow<List<AudioOutputs.Device>> get() = outputs.devices
    val mixer: StateFlow<AudioOutputs.Mixer?> get() = outputs.mixer
    val passStatus: StateFlow<AudioPass.Status> get() = audioPass.status
    val dacVolume: StateFlow<AudioPass.DacVolume?> get() = audioPass.dacVolume
    val usbPermitted: StateFlow<Boolean?> get() = audioPass.usbPermitted

    private var started = false

    fun start() {
        if (started) return
        started = true
        outputs.start()
        audioPass.start()
        observeSettings()
    }

    fun release() {
        if (!started) return
        started = false
        outputs.release()
        audioPass.release()
    }

    private fun observeSettings() {
        scope.launch {
            val labSound = audioLabStore.state.map { LabSound.of(it) }
            combine(settingsDataStore.settings, labSound) { settings, lab ->
                Triple(settings, lab, passBlockersOf(settings, lab))
            }.collect { (settings, _, blockers) ->
                _passBlockers.value = blockers
                val noDspBlockers = PassBlocker.EQUALIZER !in blockers && PassBlocker.AUDIO_FX !in blockers
                outputs.floatAllowed = noDspBlockers && settings.outputPrecisionMode == OutputPrecisionMode.FLOAT_32
                outputs.preferUsb = settings.preferUsbDac
                outputs.passthrough = settings.audioPassEnabled
                outputs.resampler = settings.hiFiResampler
                audioPass.update(
                    enabled = settings.audioPassEnabled,
                    mode = settings.audioPassMode,
                    blocked = blockers.isNotEmpty(),
                    allowFixedVolume = settings.audioPassFixedVolume,
                )
            }
        }
    }

    fun clearPassBlockers() {
        scope.launch {
            val currentSettings = settingsDataStore.settings.first()
            val before = PassBlockersBefore.of(currentSettings, audioLabStore)
            audioLabStore.clearPassBlockers()
            settingsDataStore.setAudioPassRestoreJson(before.toJson())
            settingsDataStore.setLoudnessNormalization(false)
            settingsDataStore.setTransitionMode(TransitionMode.OFF)
            settingsDataStore.setAutoMixEnabled(false)
            settingsDataStore.setCrossfadeSeconds(0)
            settingsDataStore.setSkipSilence(false)
            settingsDataStore.setEqualizerEnabled(false)
        }
    }

    fun restorePassBlockers() {
        scope.launch {
            val currentSettings = settingsDataStore.settings.first()
            val before = PassBlockersBefore.fromJson(currentSettings.audioPassRestoreJson) ?: return@launch
            audioLabStore.restorePassBlockers(before)
            val mode = runCatching { TransitionMode.valueOf(before.transitionMode) }.getOrDefault(TransitionMode.OFF)
            settingsDataStore.setLoudnessNormalization(before.normalization)
            settingsDataStore.setTransitionMode(mode)
            settingsDataStore.setAutoMixEnabled(before.autoMixEnabled)
            settingsDataStore.setCrossfadeSeconds(before.crossfadeSeconds)
            settingsDataStore.setSkipSilence(before.skipSilence)
            settingsDataStore.setEqualizerEnabled(before.legacyEq)
            settingsDataStore.setAudioPassRestoreJson(null)
        }
    }

    fun requestUsbPermission() = audioPass.requestUsbPermission()

    fun setDacVolume(db: Double) = audioPass.setDacVolume(db)
}
