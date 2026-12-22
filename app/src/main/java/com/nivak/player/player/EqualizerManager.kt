package com.nivak.player.player

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.Virtualizer
import com.nivak.player.domain.model.EqualizerInfo
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Audio DSP Studio manager attaching Equalizer, Bass Boost, and 3D Spatial Virtualizer
 * directly to ExoPlayer's active audio session ID.
 */
@Singleton
class EqualizerManager @Inject constructor() {

    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var virtualizer: Virtualizer? = null
    private var attachedSessionId: Int = -1

    @Synchronized
    fun attachToSession(
        audioSessionId: Int,
        enabled: Boolean,
        presetIndex: Int,
        bandLevelsMb: List<Int>,
        bassBoostStrength: Int = 0,
        virtualizerStrength: Int = 0
    ): EqualizerInfo {
        if (audioSessionId <= 0) return EqualizerInfo(isAvailable = false)
        if (!enabled && bassBoostStrength <= 0 && virtualizerStrength <= 0) {
            release()
            return EqualizerInfo(isAvailable = false)
        }
        if (attachedSessionId != audioSessionId || equalizer == null) {
            release()
            try {
                equalizer = Equalizer(0, audioSessionId)
                bassBoost = runCatching { BassBoost(0, audioSessionId) }.getOrNull()
                virtualizer = runCatching { Virtualizer(0, audioSessionId) }.getOrNull()
                attachedSessionId = audioSessionId
            } catch (_: Throwable) {
                release()
                return EqualizerInfo(isAvailable = false)
            }
        }

        val eq = equalizer ?: return EqualizerInfo(isAvailable = false)
        return runCatching {
            eq.enabled = enabled
            val numBands = eq.numberOfBands.toInt()
            if (presetIndex in 0 until eq.numberOfPresets.toInt()) {
                eq.usePreset(presetIndex.toShort())
            } else if (bandLevelsMb.size == numBands) {
                val range = eq.bandLevelRange
                if (range != null && range.size >= 2) {
                    val min = range[0].toInt()
                    val max = range[1].toInt()
                    bandLevelsMb.forEachIndexed { idx, level ->
                        eq.setBandLevel(idx.toShort(), level.coerceIn(min, max).toShort())
                    }
                }
            }
            setBassBoost(enabled, bassBoostStrength)
            setVirtualizer(enabled, virtualizerStrength)
            snapshot(eq)
        }.getOrDefault(EqualizerInfo(isAvailable = false))
    }

    fun setEnabled(enabled: Boolean) {
        runCatching {
            equalizer?.enabled = enabled
            bassBoost?.enabled = enabled && (bassBoost?.roundedStrength ?: 0) > 0
            virtualizer?.enabled = enabled && (virtualizer?.roundedStrength ?: 0) > 0
        }
    }

    fun setBassBoost(enabled: Boolean, strength: Int) {
        runCatching {
            val clamped = strength.coerceIn(0, 1000).toShort()
            bassBoost?.let {
                it.setStrength(clamped)
                it.enabled = enabled && clamped > 0
            }
        }
    }

    fun setVirtualizer(enabled: Boolean, strength: Int) {
        runCatching {
            val clamped = strength.coerceIn(0, 1000).toShort()
            virtualizer?.let {
                it.setStrength(clamped)
                it.enabled = enabled && clamped > 0
            }
        }
    }

    fun applyPreset(index: Int): List<Int> {
        val eq = equalizer ?: return emptyList()
        return runCatching {
            if (index in 0 until eq.numberOfPresets.toInt()) {
                eq.usePreset(index.toShort())
            }
            (0 until eq.numberOfBands.toInt()).map { eq.getBandLevel(it.toShort()).toInt() }
        }.getOrDefault(emptyList())
    }

    fun setBandLevel(bandIndex: Int, levelMb: Int) {
        val eq = equalizer ?: return
        runCatching {
            val min = eq.bandLevelRange[0].toInt()
            val max = eq.bandLevelRange[1].toInt()
            eq.setBandLevel(bandIndex.toShort(), levelMb.coerceIn(min, max).toShort())
        }
    }

    fun getInfo(): EqualizerInfo {
        val eq = equalizer ?: return EqualizerInfo(isAvailable = false)
        return runCatching { snapshot(eq) }.getOrDefault(EqualizerInfo(isAvailable = false))
    }

    private fun snapshot(eq: Equalizer): EqualizerInfo {
        val range = eq.bandLevelRange
        val min = range[0].toInt()
        val max = range[1].toInt()
        val bandCount = eq.numberOfBands.toInt()
        val freqs = (0 until bandCount).map { eq.getCenterFreq(it.toShort()) / 1000 }
        val levels = (0 until bandCount).map { eq.getBandLevel(it.toShort()).toInt() }
        val presets = (0 until eq.numberOfPresets.toInt()).map { eq.getPresetName(it.toShort()) }
        return EqualizerInfo(
            isAvailable = true,
            bandCount = bandCount,
            minLevelMb = min,
            maxLevelMb = max,
            centerFreqsHz = freqs,
            presetNames = presets,
            currentBandLevelsMb = levels
        )
    }

    fun release() {
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        runCatching { virtualizer?.release() }
        equalizer = null
        bassBoost = null
        virtualizer = null
        attachedSessionId = -1
    }
}
