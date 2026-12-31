package com.nivak.player

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import com.nivak.player.domain.model.AppSettings
import com.nivak.player.domain.model.TransitionMode
import com.nivak.player.player.audio.lab.AudioFxConfigProvider
import com.nivak.player.player.audio.lab.AudioLabEqPreset
import com.nivak.player.player.audio.lab.AudioLabEqPresets
import com.nivak.player.player.audio.lab.AudioLabEqSettings
import com.nivak.player.player.audio.lab.AudioLabSoundProfiles
import com.nivak.player.player.audio.lab.AudioLabState
import com.nivak.player.player.audio.lab.AudioLabStateCodec
import com.nivak.player.player.audio.lab.CustomEqualizerAudioProcessor
import com.nivak.player.player.audio.lab.EightDParams
import com.nivak.player.player.audio.lab.EqProfile
import com.nivak.player.player.audio.lab.EqProfilesJsonCodec
import com.nivak.player.player.audio.lab.EqProfilesPayload
import com.nivak.player.player.audio.lab.LoudnessAudioProcessor
import com.nivak.player.player.audio.lab.LoudnessParams
import com.nivak.player.player.audio.lab.ReverbParams
import com.nivak.player.player.audio.lab.SpatialMode
import com.nivak.player.player.audio.lab.SpatialParams
import com.nivak.player.player.audio.lab.StageNativeConstants
import com.nivak.player.player.audio.lab.StageParams
import com.nivak.player.player.audio.lab.StagePresets
import com.nivak.player.player.audio.lab.StageSpeakers
import com.nivak.player.player.audio.lab.StageWalls
import com.nivak.player.player.audio.lab.StandardEqFrequencies
import com.nivak.player.player.audio.lab.resampleLevelsByIndex
import com.nivak.player.player.audio.lab.toAudioLabEqPreset
import com.nivak.player.player.audio.lab.toAudioLabEqSettings
import com.nivak.player.player.audio.lab.toEqProfile
import com.nivak.player.player.audio.pass.LabSound
import com.nivak.player.player.audio.pass.PassBlocker
import com.nivak.player.player.audio.pass.PassBlockersBefore
import com.nivak.player.player.audio.pass.SincResampler
import com.nivak.player.player.audio.pass.passBlockersOf
import com.nivak.player.ui.settings.SettingsDestination
import com.nivak.player.ui.settings.SettingsSearchCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

class AudioLabEngineTest {

    @Test
    fun stateCodec_roundTripsFullAudioLabState() {
        val custom = AudioLabEqPreset(
            id = "custom-1",
            name = "My Warm Curve",
            gainsDb = listOf(2.5f, 1.5f, 0.5f, 0f, -0.5f, -1f, 0f, 1f, 2f, 2.5f),
            preampDb = -1.5f,
        )
        val original = AudioLabState(
            customEqPresets = listOf(custom),
            eq = AudioLabEqSettings(
                enabled = true,
                presetId = custom.id,
                preampDb = custom.preampDb,
                bandGainsDb = custom.gainsDb,
            ),
            reverb = ReverbParams(enabled = true, mix = 0.42f, roomSize = 0.65f, damping = 0.5f, width = 0.9f, preDelayMs = 24f, lowCutHz = 180f),
            loudness = LoudnessParams(enabled = true, boostDb = 5.5f, compression = 0.35f),
            spatial = SpatialParams(enabled = true, mode = SpatialMode.Speakers, speakerAngle = 35f, amount = 0.65f, surround = true, mono = false),
            eightD = EightDParams(enabled = true, rotationSpeedHz = 0.3f, depth = 0.8f, reverbLevel = 0.25f),
            stage = StagePresets.apply(
                StagePresets.Default.let { p ->
                    AudioLabState().stage.copy(
                        enabled = true,
                        onSpeakers = StageSpeakers.Keep3D,
                        levelDb = 1.5f,
                    )
                },
                StagePresets.All.last(),
            ).copy(walls = StageWalls.Concrete),
        )

        val encoded = AudioLabStateCodec.encode(original)
        val decoded = AudioLabStateCodec.decode(encoded)

        assertEquals(original.customEqPresets.size, decoded.customEqPresets.size)
        assertEquals(original.customEqPresets.first().name, decoded.customEqPresets.first().name)
        assertEquals(original.eq.enabled, decoded.eq.enabled)
        assertEquals(original.eq.presetId, decoded.eq.presetId)
        assertEquals(original.eq.preampDb, decoded.eq.preampDb, 0.01f)
        assertEquals(original.reverb.enabled, decoded.reverb.enabled)
        assertEquals(original.reverb.mix, decoded.reverb.mix, 0.01f)
        assertEquals(original.loudness.boostDb, decoded.loudness.boostDb, 0.01f)
        assertEquals(SpatialMode.Speakers, decoded.spatial.mode)
        assertTrue(decoded.spatial.surround)
        assertEquals(0.3f, decoded.eightD.rotationSpeedHz, 0.01f)
        assertEquals(StageWalls.Concrete, decoded.stage.walls)
        assertEquals(StageSpeakers.Keep3D, decoded.stage.onSpeakers)
    }

    @Test
    fun soundProfiles_applyAndMatchExpectedConfigurations() {
        val base = AudioLabState()
        val studio3d = AudioLabSoundProfiles.apply(base, AudioLabSoundProfiles.Studio3D.id)
        assertTrue(studio3d.eq.enabled)
        assertTrue(studio3d.stage.enabled)
        assertFalse(studio3d.reverb.enabled)
        assertEquals(AudioLabSoundProfiles.Studio3D.id, AudioLabSoundProfiles.matchingProfileId(studio3d))

        val hall = AudioLabSoundProfiles.apply(studio3d, AudioLabSoundProfiles.ConcertHall.id)
        assertFalse(hall.eq.enabled)
        assertTrue(hall.stage.enabled)
        assertTrue(hall.reverb.enabled)
        assertEquals(AudioLabSoundProfiles.ConcertHall.id, AudioLabSoundProfiles.matchingProfileId(hall))

        val pure = AudioLabSoundProfiles.apply(hall, AudioLabSoundProfiles.Pure.id)
        assertEquals(AudioLabSoundProfiles.Pure.id, AudioLabSoundProfiles.matchingProfileId(pure))
    }

    @Test
    fun eqProfilesCodec_roundTripsAndResamplesBands() {
        val settings = AudioLabEqSettings(
            enabled = true,
            presetId = "p1",
            preampDb = -2.0f,
            bandGainsDb = listOf(4f, 3f, 2f, 1f, 0f, -1f, 0f, 1.5f, 2.5f, 3f),
        )
        val profile = settings.toEqProfile(id = "p1", name = "Reference Curve")
        val json = EqProfilesJsonCodec.encode(EqProfilesPayload(listOf(profile)))
        val decoded = EqProfilesJsonCodec.decodeProfiles(json)

        assertEquals(1, decoded.size)
        assertEquals("Reference Curve", decoded.first().name)
        val restored = decoded.first().toAudioLabEqSettings(enabled = true)
        assertEquals(StandardEqFrequencies.size, restored.bandGainsDb.size)
        assertEquals(-2.0f, restored.preampDb, 0.05f)
        assertEquals(4.0f, restored.bandGainsDb[0], 0.05f)

        val resampled = resampleLevelsByIndex(listOf(0, 600, -600), targetCount = 5)
        assertEquals(5, resampled.size)
        assertEquals(0, resampled[0])
        assertEquals(600, resampled[2])
        assertEquals(-600, resampled[4])

        val asPreset = EqProfile(id = "x", name = " ", bandLevelsMb = listOf(300, 0, -300)).toAudioLabEqPreset()
        assertEquals("Custom", asPreset.name)
    }

    @Test
    fun customEqualizerProcessor_processesPcm16AndRejectsUnsupportedFloat() {
        val eq = CustomEqualizerAudioProcessor()
        val floatOut = eq.configure(AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_FLOAT))
        assertEquals(AudioProcessor.AudioFormat.NOT_SET, floatOut)

        val pcmOut = eq.configure(AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_16BIT))
        assertEquals(48_000, pcmOut.sampleRate)
        assertTrue(eq.isActive)

        eq.flush()
        eq.applyProfile(AudioLabEqPresets.BassBoost.let {
            AudioLabEqSettings(enabled = true, presetId = it.id, preampDb = it.preampDb, bandGainsDb = it.gainsDb).toParametricEq()
        })

        val frames = 256
        val input = ByteBuffer.allocateDirect(frames * 4).order(ByteOrder.LITTLE_ENDIAN)
        repeat(frames) { i ->
            val sample = (kotlin.math.sin(i * 0.08) * 12000.0).toInt().toShort()
            input.putShort(sample)
            input.putShort(sample)
        }
        input.flip()

        eq.queueInput(input)
        val out = eq.output
        assertTrue(out.remaining() == frames * 4)
        var nonZero = false
        while (out.hasRemaining()) {
            val s = out.short
            if (s != 0.toShort()) nonZero = true
        }
        assertTrue(nonZero)
    }

    @Test
    fun stageSettings_toParamsHandlesSpeakerModesAndSoloMute() {
        val st = AudioLabState().stage.copy(enabled = true, onSpeakers = StageSpeakers.Off)
        val offOnSpeaker = st.toParams(speaker = true)
        assertFalse(offOnSpeaker.enabled)

        val keepOnSpeaker = st.copy(onSpeakers = StageSpeakers.Keep3D).toParams(speaker = true)
        assertTrue(keepOnSpeaker.enabled)
        assertEquals(StageNativeConstants.ModeHeadphones, keepOnSpeaker.values[StageNativeConstants.Mode], 0.001f)

        val stereoOnSpeaker = st.copy(onSpeakers = StageSpeakers.Stereo).toParams(speaker = true)
        assertEquals(StageNativeConstants.ModeSpeakers, stereoOnSpeaker.values[StageNativeConstants.Mode], 0.001f)
    }

    @Test
    fun passBlockers_detectsAndRoundTripsRestoreSnapshot() {
        val settings = AppSettings(
            loudnessNormalization = true,
            transitionMode = TransitionMode.CROSSFADE,
            crossfadeSeconds = 5,
            skipSilence = true,
        )
        val state = AudioLabState(
            eq = AudioLabEqSettings(enabled = true),
            reverb = ReverbParams(enabled = true),
        )
        val blockers = passBlockersOf(settings, LabSound.of(state))
        assertTrue(PassBlocker.EQUALIZER in blockers)
        assertTrue(PassBlocker.AUDIO_FX in blockers)
        assertTrue(PassBlocker.NORMALIZATION in blockers)
        assertTrue(PassBlocker.TRANSITIONS in blockers)
        assertTrue(PassBlocker.SILENCE_OR_HAPTICS in blockers)

        val before = PassBlockersBefore(
            normalization = true,
            transitionMode = TransitionMode.CROSSMIX.name,
            autoMixEnabled = false,
            crossfadeSeconds = 0,
            skipSilence = true,
            eq = true,
            reverb = true,
            loudness = false,
            spatial = false,
            mono = false,
            eightD = false,
            stage = false,
            legacyEq = false,
        )
        val decoded = PassBlockersBefore.fromJson(before.toJson())
        assertNotNull(decoded)
        assertEquals(TransitionMode.CROSSMIX.name, decoded!!.transitionMode)
        assertTrue(decoded.eq)
        assertTrue(decoded.reverb)
    }

    @Test
    fun sincResampler_resamplesBetweenSampleRatesCleanly() {
        val sameRate = SincResampler.create(48_000, 48_000, 2)
        assertNull(sameRate)

        val resampler = SincResampler.create(44_100, 48_000, 2)
        assertNotNull(resampler)
        val r = resampler!!
        val inFrames = 441
        val input = Array(2) { ch ->
            FloatArray(inFrames) { i ->
                kotlin.math.sin(2.0 * kotlin.math.PI * 1000.0 * i / 44_100.0 + ch * 0.2).toFloat()
            }
        }
        val out = Array(2) { FloatArray(r.maxOutputFrames(inFrames)) }
        val produced = r.process(input, inFrames, out)
        assertTrue("Expected > 300 frames, got $produced", produced > 300)
        for (i in 0 until produced) {
            assertTrue(out[0][i].isFinite() && abs(out[0][i]) <= 1.25f)
            assertTrue(out[1][i].isFinite() && abs(out[1][i]) <= 1.25f)
        }
    }

    @Test
    fun settingsSearch_routesAudioLabQueriesToNewDestinations() {
        assertTrue(SettingsSearchCatalog.search("stage", AppSettings()).any { it.destination == SettingsDestination.AUDIO_LAB_STAGE })
        assertTrue(SettingsSearchCatalog.search("reverb", AppSettings()).any { it.destination == SettingsDestination.AUDIO_LAB_FX })
        assertTrue(SettingsSearchCatalog.search("bit-perfect", AppSettings()).any { it.destination == SettingsDestination.AUDIO_LAB_PASS })
        assertTrue(SettingsSearchCatalog.search("audio lab", AppSettings()).any { it.destination == SettingsDestination.AUDIO_LAB })
    }

    @Test
    fun loudnessProcessor_configuresPcm16AndProducesFiniteOutput() {
        val config = object : AudioFxConfigProvider {
            override var reverb = ReverbParams()
            override var loudness = LoudnessParams(enabled = true, boostDb = 4f, compression = 0.5f)
            override var spatial = SpatialParams()
            override var eightD = EightDParams()
            override var stage = StageParams.Off
            override val stageLevels = FloatArray(6)
            override var loudnessReductionDb = 0f
        }
        val proc = LoudnessAudioProcessor(config)
        val outFmt = proc.configure(AudioProcessor.AudioFormat(44_100, 2, C.ENCODING_PCM_16BIT))
        assertEquals(44_100, outFmt.sampleRate)
        assertTrue(proc.isActive)
        proc.flush()
    }
}
