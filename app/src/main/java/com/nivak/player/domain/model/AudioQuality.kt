package com.nivak.player.domain.model

enum class QualityTier(val label: String) {
    STANDARD("Standard"),
    ENHANCED("Enhanced"),
    HIGH("High"),
    HI_RES_LOSSLESS("Hi-Res Lossless")
}

data class AudioQualityInfo(
    val tier: QualityTier,
    val badgeLabel: String,
    val detailText: String,
    val isLossless: Boolean,
    val codecDisplay: String
)

/**
 * Pure Kotlin mapper translating track codec/bitrate/sample-rate/bit-depth metadata
 * into Apple Music-style quality badges and technical display strings.
 */
object AudioQualityMapper {

    private val LOSSLESS_CODECS = setOf(
        "FLAC", "ALAC", "WAV", "PCM", "AIFF", "APE", "WV", "WAVPACK", "DSD", "DSF", "DFF", "TTA"
    )

    fun map(
        codec: String,
        bitrateKbps: Int,
        sampleRateHz: Int,
        bitDepth: Int
    ): AudioQualityInfo {
        val normalizedCodec = normalizeCodec(codec)
        val lossless = normalizedCodec in LOSSLESS_CODECS

        val tier = when {
            lossless -> QualityTier.HI_RES_LOSSLESS
            bitrateKbps >= 288 -> QualityTier.HIGH
            bitrateKbps >= 192 -> QualityTier.ENHANCED
            else -> QualityTier.STANDARD
        }

        val detailText = if (lossless) {
            buildLosslessDetail(normalizedCodec, bitDepth, sampleRateHz, bitrateKbps)
        } else {
            buildLossyDetail(normalizedCodec, bitrateKbps, sampleRateHz)
        }

        return AudioQualityInfo(
            tier = tier,
            badgeLabel = tier.label,
            detailText = detailText,
            isLossless = lossless,
            codecDisplay = normalizedCodec
        )
    }

    fun normalizeCodec(rawCodec: String): String {
        val upper = rawCodec.trim().uppercase()
        return when {
            upper.contains("FLAC") -> "FLAC"
            upper.contains("ALAC") -> "ALAC"
            upper.contains("OPUS") -> "OPUS"
            upper.contains("VORBIS") || upper == "OGG" -> "OGG"
            upper.contains("MPEG") || upper.contains("MP3") -> "MP3"
            upper.contains("MP4A") || upper.contains("AAC") || upper == "M4A" -> "AAC"
            upper.contains("WAV") || upper.contains("RAW") || upper.contains("PCM") -> "WAV"
            upper.contains("AIFF") -> "AIFF"
            upper.contains("APE") -> "APE"
            upper.contains("WV") || upper.contains("WAVPACK") -> "WV"
            upper.contains("DSD") || upper.contains("DSF") -> "DSD"
            upper.isBlank() -> "AUDIO"
            else -> upper
        }
    }

    private fun buildLosslessDetail(
        codec: String,
        bitDepth: Int,
        sampleRateHz: Int,
        bitrateKbps: Int
    ): String {
        val parts = mutableListOf<String>()
        if (bitDepth > 0) parts += "$bitDepth-bit"
        if (sampleRateHz > 0) parts += formatSampleRate(sampleRateHz)
        val specs = parts.joinToString(" / ")
        return when {
            specs.isNotEmpty() -> "$codec • $specs"
            bitrateKbps > 0 -> "$codec • $bitrateKbps kbps"
            else -> "$codec • Lossless"
        }
    }

    private fun buildLossyDetail(
        codec: String,
        bitrateKbps: Int,
        sampleRateHz: Int
    ): String {
        return when {
            bitrateKbps > 0 -> "$codec • $bitrateKbps kbps"
            sampleRateHz > 0 -> "$codec • ${formatSampleRate(sampleRateHz)}"
            else -> codec
        }
    }

    private fun formatSampleRate(sampleRateHz: Int): String {
        val khz = sampleRateHz / 1000.0
        return if (sampleRateHz % 1000 == 0) {
            "${sampleRateHz / 1000} kHz"
        } else {
            val formatted = String.format(java.util.Locale.US, "%.1f", khz)
            "$formatted kHz"
        }
    }
}
