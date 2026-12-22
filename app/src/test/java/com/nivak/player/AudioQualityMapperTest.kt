package com.nivak.player

import com.google.common.truth.Truth.assertThat
import com.nivak.player.domain.model.AudioQualityMapper
import com.nivak.player.domain.model.QualityTier
import org.junit.Test

class AudioQualityMapperTest {

    @Test
    fun opus128_mapsToStandard() {
        val result = AudioQualityMapper.map(
            codec = "OPUS",
            bitrateKbps = 128,
            sampleRateHz = 48000,
            bitDepth = 0
        )
        assertThat(result.tier).isEqualTo(QualityTier.STANDARD)
        assertThat(result.badgeLabel).isEqualTo("Standard")
        assertThat(result.isLossless).isFalse()
        assertThat(result.detailText).isEqualTo("OPUS • 128 kbps")
    }

    @Test
    fun aac256_mapsToEnhanced() {
        val result = AudioQualityMapper.map(
            codec = "audio/mp4a-latm",
            bitrateKbps = 256,
            sampleRateHz = 44100,
            bitDepth = 0
        )
        assertThat(result.tier).isEqualTo(QualityTier.ENHANCED)
        assertThat(result.badgeLabel).isEqualTo("Enhanced")
        assertThat(result.detailText).isEqualTo("AAC • 256 kbps")
    }

    @Test
    fun mp3At320_mapsToHigh() {
        val result = AudioQualityMapper.map(
            codec = "audio/mpeg",
            bitrateKbps = 320,
            sampleRateHz = 44100,
            bitDepth = 0
        )
        assertThat(result.tier).isEqualTo(QualityTier.HIGH)
        assertThat(result.badgeLabel).isEqualTo("High")
        assertThat(result.detailText).isEqualTo("MP3 • 320 kbps")
    }

    @Test
    fun opus320_mapsToHigh() {
        val result = AudioQualityMapper.map(
            codec = "opus",
            bitrateKbps = 310,
            sampleRateHz = 48000,
            bitDepth = 0
        )
        assertThat(result.tier).isEqualTo(QualityTier.HIGH)
        assertThat(result.detailText).isEqualTo("OPUS • 310 kbps")
    }

    @Test
    fun flac24Bit96kHz_mapsToHiResLossless() {
        val result = AudioQualityMapper.map(
            codec = "FLAC",
            bitrateKbps = 2900,
            sampleRateHz = 96000,
            bitDepth = 24
        )
        assertThat(result.tier).isEqualTo(QualityTier.HI_RES_LOSSLESS)
        assertThat(result.badgeLabel).isEqualTo("Hi-Res Lossless")
        assertThat(result.isLossless).isTrue()
        assertThat(result.detailText).isEqualTo("FLAC • 24-bit / 96 kHz")
    }

    @Test
    fun alac16Bit44kHz_mapsToHiResLossless() {
        val result = AudioQualityMapper.map(
            codec = "audio/alac",
            bitrateKbps = 920,
            sampleRateHz = 44100,
            bitDepth = 16
        )
        assertThat(result.tier).isEqualTo(QualityTier.HI_RES_LOSSLESS)
        assertThat(result.isLossless).isTrue()
        assertThat(result.detailText).isEqualTo("ALAC • 16-bit / 44.1 kHz")
    }

    @Test
    fun wavPcm_mapsToHiResLossless() {
        val result = AudioQualityMapper.map(
            codec = "audio/raw",
            bitrateKbps = 2304,
            sampleRateHz = 48000,
            bitDepth = 24
        )
        assertThat(result.tier).isEqualTo(QualityTier.HI_RES_LOSSLESS)
        assertThat(result.detailText).isEqualTo("WAV • 24-bit / 48 kHz")
    }

    @Test
    fun unknownZeroBitrate_handlesGracefully() {
        val result = AudioQualityMapper.map(
            codec = "",
            bitrateKbps = 0,
            sampleRateHz = 0,
            bitDepth = 0
        )
        assertThat(result.tier).isEqualTo(QualityTier.STANDARD)
        assertThat(result.codecDisplay).isEqualTo("AUDIO")
        assertThat(result.detailText).isEqualTo("AUDIO")
    }
}
