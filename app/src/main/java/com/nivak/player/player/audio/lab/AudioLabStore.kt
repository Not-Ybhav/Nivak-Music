package com.nivak.player.player.audio.lab

import com.nivak.player.data.preferences.SettingsDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

@OptIn(FlowPreview::class)
@Singleton
class AudioLabStore @Inject constructor(
    private val settingsDataStore: SettingsDataStore,
    private val equalizerService: EqualizerService,
    private val audioFxService: AudioFxService,
) {
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    private val _state = MutableStateFlow(AudioLabState())
    val state: StateFlow<AudioLabState> = _state.asStateFlow()

    private val _bypassed = MutableStateFlow(false)
    val bypassed: StateFlow<Boolean> = _bypassed.asStateFlow()

    val isDspEqActive: StateFlow<Boolean> = equalizerService.isActiveFlow

    @Volatile
    var isPhoneSpeakerRoute: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                pushToDsp(_state.value)
            }
        }

    init {
        scope.launch {
            val initialSettings = settingsDataStore.settings.firstOrNull()
            val initialJson = initialSettings?.audioLabStateJson.orEmpty()
            val initialState = if (initialJson.isNotBlank()) {
                AudioLabStateCodec.decode(initialJson)
            } else {
                AudioLabState(
                    loudness = LoudnessParams(
                        enabled = initialSettings?.loudnessNormalization == true
                    )
                )
            }
            _state.value = initialState
            pushToDsp(initialState)

            _state
                .drop(1)
                .debounce(250L)
                .collect { currentState ->
                    runCatching {
                        settingsDataStore.setAudioLabStateJson(AudioLabStateCodec.encode(currentState))
                        settingsDataStore.setLoudnessNormalization(currentState.loudness.enabled)
                    }
                }
        }
    }

    fun pushToDsp(state: AudioLabState) {
        if (_bypassed.value) {
            equalizerService.disable()
            audioFxService.reverb = ReverbParams(enabled = false)
            audioFxService.loudness = LoudnessParams(enabled = false)
            audioFxService.spatial = SpatialParams(enabled = false)
            audioFxService.eightD = EightDParams(enabled = false)
            audioFxService.stage = StageParams.Off
            return
        }
        if (state.eq.enabled) {
            equalizerService.apply(state.eq.toParametricEq())
        } else {
            equalizerService.disable()
        }
        audioFxService.reverb = state.reverb
        audioFxService.loudness = state.loudness
        audioFxService.spatial = state.spatial
        audioFxService.eightD = state.eightD
        audioFxService.stage = state.stage.toParams(speaker = isPhoneSpeakerRoute)
    }

    fun reapplyToDsp() {
        pushToDsp(_state.value)
    }

    fun hasActiveDspProcessing(): Boolean {
        if (_bypassed.value) return false
        val s = _state.value
        return s.eq.enabled || s.reverb.enabled || s.loudness.enabled ||
            s.spatial.enabled || s.spatial.mono || s.eightD.enabled || s.stage.enabled
    }

    fun setBypassed(bypassed: Boolean) {
        _bypassed.value = bypassed
        pushToDsp(_state.value)
    }

    fun toggleBypass() {
        setBypassed(!_bypassed.value)
    }

    fun applySoundProfile(profileId: String) {
        _bypassed.value = false
        _state.update { current ->
            AudioLabSoundProfiles.apply(current, profileId)
        }
        pushToDsp(_state.value)
    }

    fun setEqEnabled(enabled: Boolean) {
        _state.update { current ->
            current.copy(eq = current.eq.copy(enabled = enabled))
        }
        pushToDsp(_state.value)
    }

    fun applyEqPreset(preset: AudioLabEqPreset) {
        _state.update { current ->
            current.copy(
                eq = current.eq.copy(
                    presetId = preset.id,
                    preampDb = preset.preampDb,
                    bandGainsDb = preset.gainsDb,
                ),
            )
        }
        pushToDsp(_state.value)
    }

    fun setEqPreamp(preampDb: Float) {
        _state.update { current ->
            current.copy(eq = current.eq.copy(preampDb = preampDb, presetId = "custom"))
        }
        pushToDsp(_state.value)
    }

    fun setEqBandGain(bandIndex: Int, gainDb: Float) {
        _state.update { current ->
            val bands = current.eq.bandGainsDb.toMutableList()
            if (bandIndex in bands.indices) {
                bands[bandIndex] = gainDb
            }
            current.copy(eq = current.eq.copy(bandGainsDb = bands, presetId = "custom"))
        }
        pushToDsp(_state.value)
    }

    fun saveCustomEqPreset(name: String): AudioLabEqPreset? {
        val trimmed = name.trim()
        if (trimmed.isBlank()) return null
        val preset = AudioLabEqPreset(
            id = UUID.randomUUID().toString(),
            name = trimmed,
            gainsDb = normalizeBandGainsDb(_state.value.eq.bandGainsDb),
            preampDb = _state.value.eq.preampDb.coerceIn(-12f, 12f),
        )
        _state.update { current ->
            current.copy(
                customEqPresets = (current.customEqPresets.filterNot { it.id == preset.id } + preset)
                    .distinctBy { it.id }
                    .sortedBy { it.name.lowercase() },
                eq = current.eq.copy(
                    enabled = true,
                    presetId = preset.id,
                    preampDb = preset.preampDb,
                    bandGainsDb = preset.gainsDb,
                ),
            )
        }
        pushToDsp(_state.value)
        return preset
    }

    fun deleteCustomEqPreset(id: String) {
        var removed = false
        _state.update { current ->
            if (current.customEqPresets.none { it.id == id }) return@update current
            removed = true
            current.copy(
                customEqPresets = current.customEqPresets.filterNot { it.id == id },
                eq = if (current.eq.presetId == id) {
                    current.eq.copy(presetId = "custom")
                } else {
                    current.eq
                },
            )
        }
        if (removed) pushToDsp(_state.value)
    }

    fun applyCustomEqPreset(preset: AudioLabEqPreset) {
        val normalized = preset.normalized()
        _state.update { current ->
            val known = current.customEqPresets.firstOrNull { it.id == normalized.id } ?: normalized
            current.copy(
                customEqPresets = if (current.customEqPresets.any { it.id == known.id }) {
                    current.customEqPresets
                } else {
                    (current.customEqPresets + known).sortedBy { it.name.lowercase() }
                },
                eq = current.eq.copy(
                    enabled = true,
                    presetId = known.id,
                    preampDb = known.preampDb,
                    bandGainsDb = known.gainsDb,
                ),
            )
        }
        pushToDsp(_state.value)
    }

    fun importEqPresets(profiles: List<EqProfile>): Int {
        if (profiles.isEmpty()) return 0
        val existingIds = _state.value.customEqPresets.map { it.id }.toMutableSet()
        val imported = mutableListOf<AudioLabEqPreset>()
        profiles.forEach { profile ->
            val converted = profile.toAudioLabEqPreset().normalized()
            val finalId = if (converted.id.isBlank() || !existingIds.add(converted.id)) {
                generateSequence { UUID.randomUUID().toString() }.first { existingIds.add(it) }
            } else {
                converted.id
            }
            imported.add(converted.copy(id = finalId))
        }
        if (imported.isEmpty()) return 0
        val first = imported.first()
        _state.update { current ->
            current.copy(
                customEqPresets = (current.customEqPresets + imported)
                    .distinctBy { it.id }
                    .sortedBy { it.name.lowercase() },
                eq = current.eq.copy(
                    enabled = true,
                    presetId = first.id,
                    preampDb = first.preampDb,
                    bandGainsDb = first.gainsDb,
                ),
            )
        }
        pushToDsp(_state.value)
        return imported.size
    }

    fun resetEq() {
        _state.update { current ->
            current.copy(eq = AudioLabEqSettings())
        }
        pushToDsp(_state.value)
    }

    fun updateReverb(transform: (ReverbParams) -> ReverbParams) {
        _state.update { current ->
            current.copy(reverb = transform(current.reverb))
        }
        pushToDsp(_state.value)
    }

    fun updateLoudness(transform: (LoudnessParams) -> LoudnessParams) {
        _state.update { current ->
            current.copy(loudness = transform(current.loudness))
        }
        pushToDsp(_state.value)
    }

    fun updateSpatial(transform: (SpatialParams) -> SpatialParams) {
        _state.update { current ->
            current.copy(spatial = transform(current.spatial))
        }
        pushToDsp(_state.value)
    }

    fun updateEightD(transform: (EightDParams) -> EightDParams) {
        _state.update { current ->
            current.copy(eightD = transform(current.eightD))
        }
        pushToDsp(_state.value)
    }

    fun updateStage(transform: (StageSettings) -> StageSettings) {
        _state.update { current ->
            current.copy(stage = transform(current.stage))
        }
        pushToDsp(_state.value)
    }

    fun updateStageObject(id: Int, transform: (StageObject) -> StageObject) {
        _state.update { current ->
            val updated = current.stage.objects.map { obj ->
                if (obj.id == id) transform(obj) else obj
            }
            current.copy(stage = current.stage.copy(presetId = null, objects = updated))
        }
        pushToDsp(_state.value)
    }

    fun updateStageListener(transform: (StageListener) -> StageListener) {
        _state.update { current ->
            current.copy(stage = current.stage.copy(presetId = null, listener = transform(current.stage.listener)))
        }
        pushToDsp(_state.value)
    }

    fun addStageObject(source: StageSource): Boolean {
        var added = false
        _state.update { current ->
            val existing = current.stage.objects.filter { it.source == source }
            if (existing.size >= StageNativeConstants.Copies) {
                return@update current
            }
            val nextId = (current.stage.objects.maxOfOrNull { it.id } ?: -1) + 1
            val reference = existing.firstOrNull()
                ?: StagePresets.Default.objects.firstOrNull { it.source == source }
                ?: StageObject(nextId, source, 0f, 0.4f, 0.5f)
            val offset = (existing.size * 0.15f)
            val newObj = reference.copy(
                id = nextId,
                x = (reference.x + offset).coerceIn(-1f, 1f),
                z = (reference.z - offset).coerceIn(-1f, 1f),
                muted = false,
                solo = false,
            )
            added = true
            current.copy(
                stage = current.stage.copy(
                    presetId = null,
                    objects = current.stage.objects + newObj,
                ),
            )
        }
        if (added) pushToDsp(_state.value)
        return added
    }

    fun removeStageObject(id: Int): Boolean {
        var removed = false
        _state.update { current ->
            val target = current.stage.objects.firstOrNull { it.id == id } ?: return@update current
            val sameSourceCount = current.stage.objects.count { it.source == target.source }
            if (sameSourceCount <= 1) {
                return@update current
            }
            removed = true
            current.copy(
                stage = current.stage.copy(
                    presetId = null,
                    objects = current.stage.objects.filterNot { it.id == id },
                ),
            )
        }
        if (removed) pushToDsp(_state.value)
        return removed
    }

    fun applyStagePreset(preset: StagePreset) {
        _state.update { current ->
            current.copy(stage = StagePresets.apply(current.stage, preset))
        }
        pushToDsp(_state.value)
    }

    fun setStageSpeakers(speakers: StageSpeakers) {
        _state.update { current ->
            current.copy(stage = current.stage.copy(onSpeakers = speakers))
        }
        pushToDsp(_state.value)
    }

    fun updateSpeedPitch(transform: (SpeedPitchParams) -> SpeedPitchParams) {
        _state.update { current ->
            val updated = transform(current.speedPitch)
            val clamped = updated.copy(
                speed = updated.speed.coerceIn(0.50f, 1.75f),
                pitchSemitones = updated.pitchSemitones.coerceIn(-6.0f, 6.0f),
            )
            current.copy(speedPitch = clamped)
        }
        pushToDsp(_state.value)
    }

    fun applySpeedPitchTemplate(template: AudioLabSpeedPitchTemplate) {
        _bypassed.value = false
        _state.update { current ->
            val nextSpeedPitch = SpeedPitchParams(
                enabled = template.id != AudioLabSpeedPitchTemplates.Normal.id,
                templateId = template.id,
                speed = template.speed,
                pitchSemitones = template.pitchSemitones,
            )
            val nextReverb = if (template.enableReverb) {
                current.reverb.copy(
                    enabled = true,
                    mix = template.reverbMix,
                    roomSize = template.reverbRoomSize,
                    damping = template.reverbDamping,
                    wet = template.reverbWet,
                    dry = template.reverbDry,
                )
            } else {
                current.reverb.copy(enabled = false)
            }
            current.copy(speedPitch = nextSpeedPitch, reverb = nextReverb)
        }
        pushToDsp(_state.value)
    }

    fun resetAllFx() {
        _bypassed.value = false
        _state.value = AudioLabState()
        pushToDsp(_state.value)
    }

    private fun normalizeBandGainsDb(gainsDb: List<Float>): List<Float> {
        val clamped = gainsDb.map { it.coerceIn(-12f, 12f) }
        if (clamped.size == 10) return clamped
        val levelsMb = clamped.map { (it * 100f).roundToInt() }
        return resampleLevelsByIndex(levelsMb, 10)
            .map { (it / 100f).coerceIn(-12f, 12f) }
    }

    private fun AudioLabEqPreset.normalized(): AudioLabEqPreset = copy(
        name = name.trim().ifBlank { "Custom" },
        gainsDb = normalizeBandGainsDb(gainsDb),
        preampDb = preampDb.coerceIn(-12f, 12f),
    )
}
