package com.nivak.player.domain.model

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class AudioPipelineFormatterTest {

    @Test
    fun `empty telemetry renders Unknown for missing player stages`() {
        val stages = AudioPipelineFormatter.buildStages(
            song = null,
            telemetry = AudioPipelineTelemetry(),
            dspSettings = null,
            presetNames = emptyList(),
            outputDeviceName = null
        )

        assertThat(stages.map { it.title }).containsExactly(
            "Track", "Decoder", "Resampler", "DSP", "Output"
        ).inOrder()
        stages.forEach { stage ->
            assertThat(stage.value).isEqualTo(AudioPipelineFormatter.UNKNOWN)
        }
    }

    @Test
    fun `real telemetry populates Track, Decoder, Resampler, DSP, and Output accurately`() {
        val song = Song(
            id = 1L,
            title = "Test",
            artist = "Artist",
            album = "Album",
            albumArtist = "Artist",
            albumId = 1L,
            genre = "Rock",
            year = 2024,
            trackNumber = 1,
            durationMs = 200_000L,
            contentUri = "content://media/external/audio/1",
            artworkUri = null,
            filePath = "/music/test.flac",
            folderPath = "/music",
            folderName = "music",
            fileSizeBytes = 1024L,
            dateAddedSec = 100L,
            codec = "FLAC",
            bitrateKbps = 2800,
            sampleRateHz = 96000,
            bitDepth = 24,
            isLossless = true
        )
        val telemetry = AudioPipelineTelemetry(
            inputMimeType = "audio/flac",
            inputSampleRateHz = 96000,
            inputChannelCount = 2,
            inputBitDepth = 24,
            inputBitrateBps = 2_800_000,
            decoderName = "c2.android.flac.decoder",
            sinkSampleRateHz = 48000,
            sinkEncodingLabel = "24-bit PCM",
            sinkChannelCount = 2,
            sinkOffload = false,
            audioSessionId = 42
        )
        val settings = AppSettings(
            equalizerEnabled = true,
            equalizerPresetIndex = 0,
            bassBoostStrength = 400,
            virtualizerStrength = 0
        )

        val stages = AudioPipelineFormatter.buildStages(
            song = song,
            telemetry = telemetry,
            dspSettings = settings,
            presetNames = listOf("Normal", "Rock"),
            outputDeviceName = "Phone speaker"
        )

        assertThat(stages[0].value).isEqualTo("FLAC · 24-bit · 96 kHz · Stereo · 2800 kbps")
        assertThat(stages[1].value).isEqualTo("c2.android.flac.decoder")
        assertThat(stages[2].value).isEqualTo("96 kHz → 48 kHz")
        assertThat(stages[2].statusTag).isEqualTo("Resampling")
        assertThat(stages[3].value).isEqualTo("Normal · Bass 40% · Session #42")
        assertThat(stages[4].value).isEqualTo("Phone speaker · 24-bit PCM · 48 kHz · Stereo")
    }

    @Test
    fun `bypass DSP shows Bypass with active session id`() {
        val telemetry = AudioPipelineTelemetry(
            inputSampleRateHz = 44100,
            sinkSampleRateHz = 44100,
            audioSessionId = 7
        )
        val stages = AudioPipelineFormatter.buildStages(
            song = null,
            telemetry = telemetry,
            dspSettings = AppSettings(equalizerEnabled = false),
            outputDeviceName = "BT Headphones"
        )

        assertThat(stages[2].statusTag).isEqualTo("Direct")
        assertThat(stages[2].value).isEqualTo("44.1 kHz → 44.1 kHz (Matched)")
        assertThat(stages[3].statusTag).isEqualTo("Bypass")
        assertThat(stages[3].value).isEqualTo("Bypass · Session #7")
        assertThat(stages[4].value).isEqualTo("BT Headphones · 44.1 kHz")
    }

    @Test
    fun `missing sink telemetry still shows device name with Unknown format`() {
        val stages = AudioPipelineFormatter.buildStages(
            song = null,
            telemetry = AudioPipelineTelemetry(),
            dspSettings = null,
            outputDeviceName = "BT Headphones"
        )

        assertThat(stages[4].statusTag).isEqualTo(AudioPipelineFormatter.UNKNOWN)
        assertThat(stages[4].value).isEqualTo("BT Headphones · Unknown")
    }

    @Test
    fun `hardware capabilities populate detailed Resampler and Output stage specs`() {
        val telemetry = AudioPipelineTelemetry(
            inputMimeType = "audio/flac",
            inputSampleRateHz = 96000,
            inputChannelCount = 2,
            inputBitDepth = 24,
            decoderName = "c2.android.flac.decoder",
            sinkSampleRateHz = 96000,
            sinkEncodingLabel = "24-bit PCM",
            sinkChannelCount = 2,
            sinkBufferSizeBytes = 16384,
            audioSessionId = 18
        )
        val hw = DeviceAudioHardwareInfo(
            mixerSampleRateHz = 48000,
            framesPerBuffer = 256,
            deviceTypeLabel = "USB Audio",
            supportedRatesLabel = "44.1 kHz / 48 kHz / 96 kHz"
        )

        val stages = AudioPipelineFormatter.buildStages(
            song = null,
            telemetry = telemetry,
            dspSettings = AppSettings(equalizerEnabled = true),
            presetNames = listOf("Flat"),
            outputDeviceName = "USB DAC",
            hardwareInfo = hw
        )

        assertThat(stages[2].specs).contains("HAL Native" to "48 kHz")
        assertThat(stages[4].specs).contains("Buffer" to "16.0 KB · 256 frames")
        assertThat(stages[4].specs).contains("HW Rates" to "44.1 kHz / 48 kHz / 96 kHz")
    }
}
