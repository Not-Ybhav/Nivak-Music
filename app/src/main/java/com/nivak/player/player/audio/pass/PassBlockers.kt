package com.nivak.player.player.audio.pass

import com.nivak.player.domain.model.AppSettings
import com.nivak.player.domain.model.TransitionMode
import com.nivak.player.player.audio.lab.AudioLabState
import com.nivak.player.player.audio.lab.AudioLabStore
import org.json.JSONObject

enum class PassBlocker(val label: String) {
    EQUALIZER("Equalizer"),
    AUDIO_FX("Audio FX"),
    VOLUME("In-app volume"),
    NORMALIZATION("Normalization"),
    SPEED("Playback speed"),
    TRANSITIONS("Transitions"),
    SILENCE_OR_HAPTICS("Skip silence"),
}

data class LabSound(
    val eq: Boolean = false,
    val reverb: Boolean = false,
    val loudness: Boolean = false,
    val spatial: Boolean = false,
    val mono: Boolean = false,
    val eightD: Boolean = false,
    val stage: Boolean = false,
) {
    companion object {
        fun of(state: AudioLabState): LabSound = LabSound(
            eq = state.eq.enabled,
            reverb = state.reverb.enabled,
            loudness = state.loudness.enabled,
            spatial = state.spatial.enabled,
            mono = state.spatial.mono,
            eightD = state.eightD.enabled,
            stage = state.stage.enabled,
        )
    }
}

fun passBlockersOf(
    settings: AppSettings,
    lab: LabSound,
    playerVolume: Float = 1f,
    playbackSpeed: Float = 1f,
): Set<PassBlocker> = buildSet {
    if (lab.eq || settings.equalizerEnabled) add(PassBlocker.EQUALIZER)
    if (lab.reverb || lab.loudness || lab.spatial || lab.mono || lab.eightD || lab.stage) {
        add(PassBlocker.AUDIO_FX)
    }
    if (playerVolume < 0.999f) add(PassBlocker.VOLUME)
    if (settings.loudnessNormalization) add(PassBlocker.NORMALIZATION)
    if (kotlin.math.abs(playbackSpeed - 1f) > 0.001f) add(PassBlocker.SPEED)
    if (settings.transitionMode != TransitionMode.OFF || settings.autoMixEnabled || settings.crossfadeSeconds > 0) {
        add(PassBlocker.TRANSITIONS)
    }
    if (settings.skipSilence) add(PassBlocker.SILENCE_OR_HAPTICS)
}

data class PassBlockersBefore(
    val normalization: Boolean,
    val transitionMode: String,
    val autoMixEnabled: Boolean,
    val crossfadeSeconds: Int,
    val skipSilence: Boolean,
    val eq: Boolean,
    val reverb: Boolean,
    val loudness: Boolean,
    val spatial: Boolean,
    val mono: Boolean,
    val eightD: Boolean,
    val stage: Boolean,
    val legacyEq: Boolean,
) {
    fun toJson(): String = JSONObject().apply {
        put("normalization", normalization)
        put("transitionMode", transitionMode)
        put("autoMixEnabled", autoMixEnabled)
        put("crossfadeSeconds", crossfadeSeconds)
        put("skipSilence", skipSilence)
        put("eq", eq)
        put("reverb", reverb)
        put("loudness", loudness)
        put("spatial", spatial)
        put("mono", mono)
        put("eightD", eightD)
        put("stage", stage)
        put("legacyEq", legacyEq)
    }.toString()

    companion object {
        fun of(settings: AppSettings, store: AudioLabStore): PassBlockersBefore {
            val state = store.state.value
            return PassBlockersBefore(
                normalization = settings.loudnessNormalization,
                transitionMode = settings.transitionMode.name,
                autoMixEnabled = settings.autoMixEnabled,
                crossfadeSeconds = settings.crossfadeSeconds,
                skipSilence = settings.skipSilence,
                eq = state.eq.enabled,
                reverb = state.reverb.enabled,
                loudness = state.loudness.enabled,
                spatial = state.spatial.enabled,
                mono = state.spatial.mono,
                eightD = state.eightD.enabled,
                stage = state.stage.enabled,
                legacyEq = settings.equalizerEnabled,
            )
        }

        fun fromJson(raw: String?): PassBlockersBefore? {
            if (raw.isNullOrBlank()) return null
            return runCatching {
                val o = JSONObject(raw)
                PassBlockersBefore(
                    normalization = o.optBoolean("normalization", false),
                    transitionMode = o.optString("transitionMode", TransitionMode.OFF.name),
                    autoMixEnabled = o.optBoolean("autoMixEnabled", false),
                    crossfadeSeconds = o.optInt("crossfadeSeconds", 0),
                    skipSilence = o.optBoolean("skipSilence", false),
                    eq = o.optBoolean("eq", false),
                    reverb = o.optBoolean("reverb", false),
                    loudness = o.optBoolean("loudness", false),
                    spatial = o.optBoolean("spatial", false),
                    mono = o.optBoolean("mono", false),
                    eightD = o.optBoolean("eightD", false),
                    stage = o.optBoolean("stage", false),
                    legacyEq = o.optBoolean("legacyEq", false),
                )
            }.getOrNull()
        }
    }
}

fun AudioLabStore.restorePassBlockers(before: PassBlockersBefore) {
    setEqEnabled(before.eq)
    updateReverb { it.copy(enabled = before.reverb) }
    updateLoudness { it.copy(enabled = before.loudness) }
    updateSpatial { it.copy(enabled = before.spatial, mono = before.mono) }
    updateEightD { it.copy(enabled = before.eightD) }
    updateStage { it.copy(enabled = before.stage) }
}

fun AudioLabStore.clearPassBlockers() {
    setEqEnabled(false)
    updateReverb { it.copy(enabled = false) }
    updateLoudness { it.copy(enabled = false) }
    updateSpatial { it.copy(enabled = false, mono = false) }
    updateEightD { it.copy(enabled = false) }
    updateStage { it.copy(enabled = false) }
}
