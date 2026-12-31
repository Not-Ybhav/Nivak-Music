package com.nivak.player

import com.nivak.player.data.addons.AddonClient
import com.nivak.player.data.addons.AddonSearchTrack
import com.nivak.player.player.audio.lab.AudioLabSpeedPitchTemplates
import com.nivak.player.player.audio.lab.AudioLabState
import com.nivak.player.player.audio.lab.AudioLabStateCodec
import com.nivak.player.player.audio.lab.SpeedPitchParams
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PitchSpeedAndQualityUpgradeTest {

    @Test
    fun speedPitchParams_computesAccurateSemitoneMultiplier() {
        val neutral = SpeedPitchParams(enabled = true, speed = 1.0f, pitchSemitones = 0.0f)
        assertEquals(1.0f, neutral.pitchMultiplier, 0.001f)

        val octaveUp = SpeedPitchParams(enabled = true, speed = 1.0f, pitchSemitones = 12.0f)
        // Clamped to +/-6 semitones -> +6 st = sqrt(2) ~= 1.4142
        assertEquals(1.4142f, octaveUp.pitchMultiplier, 0.005f)

        val slowed = AudioLabSpeedPitchTemplates.SlowedReverb
        assertTrue(slowed.speed < 1.0f)
        assertTrue(slowed.pitchSemitones < 0.0f)
        assertTrue(slowed.enableReverb)

        val spedUp = AudioLabSpeedPitchTemplates.SpedUpReverb
        assertTrue(spedUp.speed > 1.0f)
        assertTrue(spedUp.pitchSemitones > 0.0f)
        assertTrue(spedUp.enableReverb)

        val spedUpSlowed = AudioLabSpeedPitchTemplates.SpedUpSlowed
        assertTrue(spedUpSlowed.speed < 1.0f)
        assertTrue(spedUpSlowed.pitchSemitones > 0.0f)
        assertTrue(spedUpSlowed.enableReverb)

        val slowedSpedUp = AudioLabSpeedPitchTemplates.SlowedSpedUp
        assertTrue(slowedSpedUp.speed > 1.0f)
        assertTrue(slowedSpedUp.pitchSemitones < 0.0f)
        assertTrue(slowedSpedUp.enableReverb)
    }

    @Test
    fun audioLabStateCodec_roundTripsSpeedPitchState() {
        val state = AudioLabState(
            speedPitch = SpeedPitchParams(
                enabled = true,
                templateId = AudioLabSpeedPitchTemplates.SlowedReverb.id,
                speed = 0.84f,
                pitchSemitones = -2.2f
            )
        )
        val encoded = AudioLabStateCodec.encode(state)
        val decoded = AudioLabStateCodec.decode(encoded)

        assertTrue(decoded.speedPitch.enabled)
        assertEquals("slowed_reverb", decoded.speedPitch.templateId)
        assertEquals(0.84f, decoded.speedPitch.speed, 0.005f)
        assertEquals(-2.2f, decoded.speedPitch.pitchSemitones, 0.05f)
        assertFalse(AudioLabStateCodec.decode("{}").speedPitch.enabled)
    }

    @Test
    fun addonClient_scoreMatchRejectsStrictToleranceButPassesRelaxedFallbackScore() {
        val target = AddonSearchTrack(
            addonId = "",
            addonName = "YouTube Music",
            trackId = "abc12345678",
            title = "Labon Ko (From \"Bhool Bhulaiyaa\")",
            artist = "Pritam, K.K.",
            album = "Bhool Bhulaiyaa",
            durationSec = 351
        )
        val candidate = AddonSearchTrack(
            addonId = "qobuz",
            addonName = "Qobuz",
            trackId = "999111",
            title = "Labon Ko",
            artist = "Pritam",
            album = "Bhool Bhulaiyaa",
            durationSec = 344, // 7s difference > default 5s tolerance
            format = "flac",
            audioQuality = "LOSSLESS"
        )

        val strictScore = AddonClient.scoreMatch(target, candidate, toleranceSec = 5)
        assertEquals(-1, strictScore)

        val relaxedScore = AddonClient.scoreMatch(target, candidate, toleranceSec = 16)
        assertTrue("Exact title + primary artist match should pass relaxed threshold >= 120, was $relaxedScore", relaxedScore >= 120)
    }
}
