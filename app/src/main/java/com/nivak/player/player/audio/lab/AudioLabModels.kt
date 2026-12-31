package com.nivak.player.player.audio.lab

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.roundToInt

val StandardEqFrequencies = listOf(31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000)

data class AudioLabEqSettings(
    val enabled: Boolean = false,
    val presetId: String = "flat",
    val preampDb: Float = 0f,
    val bandGainsDb: List<Float> = List(10) { 0f },
) {
    fun toParametricEq(): ParametricEQ {
        val bands = StandardEqFrequencies.mapIndexed { index, freq ->
            val gain = bandGainsDb.getOrElse(index) { 0f }.toDouble()
            ParametricEQBand(
                frequency = freq.toDouble(),
                gain = gain,
                q = 1.41,
                filterType = FilterType.PK,
                enabled = true,
            )
        }
        return ParametricEQ(
            preamp = preampDb.toDouble(),
            bands = bands,
            metadata = mapOf("preset" to presetId),
        )
    }
}

fun AudioLabEqSettings.lowMidHighAverages(): Triple<Float, Float, Float> {
    val b = bandGainsDb
    val lowSum = (0..2).sumOf { b.getOrElse(it) { 0f }.toDouble() }.toFloat()
    val midSum = (3..6).sumOf { b.getOrElse(it) { 0f }.toDouble() }.toFloat()
    val highSum = (7..9).sumOf { b.getOrElse(it) { 0f }.toDouble() }.toFloat()
    val lowAvg = (lowSum / 3f / 12f).coerceIn(-1f, 1f)
    val midAvg = (midSum / 4f / 12f).coerceIn(-1f, 1f)
    val highAvg = (highSum / 3f / 12f).coerceIn(-1f, 1f)
    return Triple(lowAvg, midAvg, highAvg)
}

data class AudioLabEqPreset(
    val id: String,
    val name: String,
    val gainsDb: List<Float>,
    val preampDb: Float = 0f,
)

object AudioLabEqPresets {
    val Flat = AudioLabEqPreset(
        id = "flat",
        name = "Flat",
        gainsDb = listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f),
        preampDb = 0f,
    )

    val BassBoost = AudioLabEqPreset(
        id = "bass_boost",
        name = "Bass Boost",
        gainsDb = listOf(5.5f, 4.8f, 3.5f, 1.5f, 0f, 0f, 0f, 0f, 0f, 0f),
        preampDb = -2f,
    )

    val Vocal = AudioLabEqPreset(
        id = "vocal",
        name = "Vocal",
        gainsDb = listOf(-1.5f, -1.0f, 0f, 1.5f, 3.0f, 3.5f, 2.0f, 0.5f, -0.5f, -1.0f),
        preampDb = 0f,
    )

    val TrebleBoost = AudioLabEqPreset(
        id = "treble_boost",
        name = "Treble Boost",
        gainsDb = listOf(0f, 0f, 0f, 0f, 0.5f, 1.5f, 3.0f, 4.5f, 5.5f, 6.0f),
        preampDb = -2f,
    )

    val Warm = AudioLabEqPreset(
        id = "warm",
        name = "Warm",
        gainsDb = listOf(3.0f, 2.5f, 2.0f, 1.0f, 0.5f, 0f, -0.5f, -1.5f, -2.5f, -3.0f),
        preampDb = 0f,
    )

    val Studio = AudioLabEqPreset(
        id = "studio",
        name = "Studio",
        gainsDb = listOf(1.0f, 0.5f, 0f, 0f, 0f, 0f, 0.5f, 1.0f, 1.5f, 1.5f),
        preampDb = 0f,
    )

    val Club = AudioLabEqPreset(
        id = "club",
        name = "Club",
        gainsDb = listOf(4.5f, 4.0f, 2.5f, 0f, 0f, 0f, 1.5f, 2.5f, 3.0f, 3.5f),
        preampDb = -1.5f,
    )

    val Acoustic = AudioLabEqPreset(
        id = "acoustic",
        name = "Acoustic",
        gainsDb = listOf(3.5f, 2.5f, 1.5f, 0.5f, 1.0f, 1.5f, 2.5f, 3.0f, 2.5f, 2.0f),
        preampDb = -1f,
    )

    val All: List<AudioLabEqPreset> = listOf(
        Flat,
        BassBoost,
        Vocal,
        TrebleBoost,
        Warm,
        Studio,
        Club,
        Acoustic,
    )

    fun byId(id: String): AudioLabEqPreset? = All.firstOrNull { it.id.equals(id, ignoreCase = true) }
}

data class SpeedPitchParams(
    val enabled: Boolean = false,
    val templateId: String = "normal",
    val speed: Float = 1.0f,
    val pitchSemitones: Float = 0.0f,
) {
    val pitchMultiplier: Float
        get() = 2.0.pow((pitchSemitones.coerceIn(-6.0f, 6.0f) / 12.0f).toDouble()).toFloat().coerceIn(0.5f, 2.0f)
}

data class AudioLabSpeedPitchTemplate(
    val id: String,
    val name: String,
    val subtitle: String,
    val speed: Float,
    val pitchSemitones: Float,
    val reverbMix: Float = 0f,
    val reverbRoomSize: Float = 0.55f,
    val reverbDamping: Float = 0.45f,
    val reverbWet: Float = 0.55f,
    val reverbDry: Float = 0.95f,
    val enableReverb: Boolean = false,
)

object AudioLabSpeedPitchTemplates {
    val Normal = AudioLabSpeedPitchTemplate(
        id = "normal",
        name = "Normal",
        subtitle = "1.00x • Original pitch",
        speed = 1.0f,
        pitchSemitones = 0.0f,
        enableReverb = false,
    )

    val SlowedReverb = AudioLabSpeedPitchTemplate(
        id = "slowed_reverb",
        name = "Slowed + Reverb",
        subtitle = "0.84x • -2.2 st • Lush reverb",
        speed = 0.84f,
        pitchSemitones = -2.2f,
        reverbMix = 0.38f,
        reverbRoomSize = 0.68f,
        reverbDamping = 0.42f,
        reverbWet = 0.62f,
        reverbDry = 0.92f,
        enableReverb = true,
    )

    val SpedUpReverb = AudioLabSpeedPitchTemplate(
        id = "sped_up_reverb",
        name = "Sped Up + Reverb",
        subtitle = "1.18x • +2.0 st • Crisp reverb",
        speed = 1.18f,
        pitchSemitones = 2.0f,
        reverbMix = 0.24f,
        reverbRoomSize = 0.52f,
        reverbDamping = 0.50f,
        reverbWet = 0.45f,
        reverbDry = 0.96f,
        enableReverb = true,
    )

    val SpedUpSlowed = AudioLabSpeedPitchTemplate(
        id = "sped_up_slowed",
        name = "Sped Up Slowed",
        subtitle = "0.88x • +2.2 st • Airy reverb",
        speed = 0.88f,
        pitchSemitones = 2.2f,
        reverbMix = 0.30f,
        reverbRoomSize = 0.58f,
        reverbDamping = 0.46f,
        reverbWet = 0.52f,
        reverbDry = 0.95f,
        enableReverb = true,
    )

    val SlowedSpedUp = AudioLabSpeedPitchTemplate(
        id = "slowed_sped_up",
        name = "Slowed Sped Up",
        subtitle = "1.16x • -2.2 st • Deep reverb",
        speed = 1.16f,
        pitchSemitones = -2.2f,
        reverbMix = 0.28f,
        reverbRoomSize = 0.56f,
        reverbDamping = 0.48f,
        reverbWet = 0.50f,
        reverbDry = 0.95f,
        enableReverb = true,
    )

    val All = listOf(Normal, SlowedReverb, SpedUpReverb, SpedUpSlowed, SlowedSpedUp)

    fun byId(id: String): AudioLabSpeedPitchTemplate? = All.firstOrNull { it.id == id }
}

data class AudioLabState(
    val customEqPresets: List<AudioLabEqPreset> = emptyList(),
    val eq: AudioLabEqSettings = AudioLabEqSettings(),
    val reverb: ReverbParams = ReverbParams(),
    val loudness: LoudnessParams = LoudnessParams(),
    val spatial: SpatialParams = SpatialParams(),
    val eightD: EightDParams = EightDParams(),
    val stage: StageSettings = StageSettings(),
    val speedPitch: SpeedPitchParams = SpeedPitchParams(),
)

data class AudioLabSoundProfile(
    val id: String,
    val name: String,
)

object AudioLabSoundProfiles {
    val Pure = AudioLabSoundProfile("pure", "Pure")
    val Studio3D = AudioLabSoundProfile("studio_3d", "Studio 3D")
    val ConcertHall = AudioLabSoundProfile("concert_hall", "Concert Hall")
    val LateNight = AudioLabSoundProfile("late_night", "Late Night")
    val ClubBass = AudioLabSoundProfile("club_bass", "Club Bass")

    val All = listOf(Pure, Studio3D, ConcertHall, LateNight, ClubBass)

    fun apply(current: AudioLabState, profileId: String): AudioLabState {
        return when (profileId) {
            Pure.id -> current.copy(
                eq = current.eq.copy(enabled = false),
                stage = current.stage.copy(enabled = false),
                reverb = current.reverb.copy(enabled = false),
                loudness = current.loudness.copy(enabled = false),
                spatial = current.spatial.copy(enabled = false),
                eightD = current.eightD.copy(enabled = false),
            )
            Studio3D.id -> {
                val eqPreset = AudioLabEqPresets.Studio
                val stagePreset = StagePresets.Default
                current.copy(
                    eq = current.eq.copy(
                        enabled = true,
                        presetId = eqPreset.id,
                        preampDb = eqPreset.preampDb,
                        bandGainsDb = eqPreset.gainsDb,
                    ),
                    stage = StagePresets.apply(current.stage, stagePreset).copy(enabled = true),
                    reverb = current.reverb.copy(enabled = false),
                    loudness = current.loudness.copy(enabled = false),
                    spatial = current.spatial.copy(enabled = false),
                    eightD = current.eightD.copy(enabled = false),
                )
            }
            ConcertHall.id -> {
                val hallPreset = StagePresets.All.firstOrNull { it.id == "hall" } ?: StagePresets.Default
                current.copy(
                    eq = current.eq.copy(enabled = false),
                    stage = StagePresets.apply(current.stage, hallPreset).copy(enabled = true),
                    reverb = current.reverb.copy(enabled = true),
                    loudness = current.loudness.copy(enabled = false),
                    spatial = current.spatial.copy(enabled = false),
                    eightD = current.eightD.copy(enabled = false),
                )
            }
            LateNight.id -> {
                val warmPreset = AudioLabEqPresets.Warm
                current.copy(
                    eq = current.eq.copy(
                        enabled = true,
                        presetId = warmPreset.id,
                        preampDb = warmPreset.preampDb,
                        bandGainsDb = warmPreset.gainsDb,
                    ),
                    stage = current.stage.copy(enabled = false),
                    reverb = current.reverb.copy(enabled = false),
                    loudness = current.loudness.copy(enabled = true),
                    spatial = current.spatial.copy(enabled = false),
                    eightD = current.eightD.copy(enabled = false),
                )
            }
            ClubBass.id -> {
                val clubPreset = AudioLabEqPresets.Club
                current.copy(
                    eq = current.eq.copy(
                        enabled = true,
                        presetId = clubPreset.id,
                        preampDb = clubPreset.preampDb,
                        bandGainsDb = clubPreset.gainsDb,
                    ),
                    stage = current.stage.copy(enabled = false),
                    reverb = current.reverb.copy(enabled = false),
                    loudness = current.loudness.copy(enabled = true),
                    spatial = current.spatial.copy(enabled = false),
                    eightD = current.eightD.copy(enabled = false),
                )
            }
            else -> current
        }
    }

    fun matchingProfileId(state: AudioLabState): String? {
        val allDisabled = !state.eq.enabled && !state.stage.enabled && !state.reverb.enabled &&
            !state.loudness.enabled && !state.spatial.enabled && !state.eightD.enabled
        if (allDisabled) return Pure.id

        val studio3dMatch = state.eq.enabled && state.eq.presetId == AudioLabEqPresets.Studio.id &&
            state.stage.enabled && state.stage.presetId == StagePresets.DefaultId &&
            !state.reverb.enabled && !state.loudness.enabled && !state.spatial.enabled && !state.eightD.enabled
        if (studio3dMatch) return Studio3D.id

        val concertHallMatch = state.stage.enabled && state.stage.presetId == "hall" &&
            state.reverb.enabled && !state.eq.enabled &&
            !state.loudness.enabled && !state.spatial.enabled && !state.eightD.enabled
        if (concertHallMatch) return ConcertHall.id

        val lateNightMatch = state.eq.enabled && state.eq.presetId == AudioLabEqPresets.Warm.id &&
            state.loudness.enabled && !state.stage.enabled &&
            !state.reverb.enabled && !state.spatial.enabled && !state.eightD.enabled
        if (lateNightMatch) return LateNight.id

        val clubBassMatch = state.eq.enabled &&
            (state.eq.presetId == AudioLabEqPresets.Club.id || state.eq.presetId == AudioLabEqPresets.BassBoost.id) &&
            state.loudness.enabled && !state.stage.enabled &&
            !state.reverb.enabled && !state.spatial.enabled && !state.eightD.enabled
        if (clubBassMatch) return ClubBass.id

        return null
    }
}

data class EqProfile(
    val id: String,
    val name: String,
    val bandCenterFreqHz: List<Int> = emptyList(),
    val bandLevelsMb: List<Int> = emptyList(),
    val outputGainMb: Int = 0,
    val preampDb: Float? = null,
    val bassBoostStrength: Int = 0,
    val virtualizerStrength: Int = 0,
)

data class EqProfilesPayload(
    val profiles: List<EqProfile> = emptyList(),
)

fun AudioLabEqSettings.toEqProfile(id: String, name: String): EqProfile = EqProfile(
    id = id,
    name = name,
    bandCenterFreqHz = StandardEqFrequencies.toList(),
    bandLevelsMb = bandGainsDb.map { (it * 100f).roundToInt() },
    outputGainMb = (preampDb * 100f).roundToInt(),
    preampDb = preampDb,
)

fun EqProfile.toAudioLabEqSettings(enabled: Boolean = true): AudioLabEqSettings {
    val preamp = (preampDb ?: (outputGainMb / 100f)).coerceIn(-12f, 12f)
    val gainsDb = resampleLevelsByIndex(bandLevelsMb, StandardEqFrequencies.size)
        .map { (it / 100f).coerceIn(-12f, 12f) }
    return AudioLabEqSettings(
        enabled = enabled,
        presetId = id,
        preampDb = preamp,
        bandGainsDb = gainsDb,
    )
}

fun EqProfile.toAudioLabEqPreset(): AudioLabEqPreset {
    val settings = toAudioLabEqSettings()
    return AudioLabEqPreset(
        id = id,
        name = name.trim().ifBlank { "Custom" },
        gainsDb = settings.bandGainsDb,
        preampDb = settings.preampDb,
    )
}

fun resampleLevelsByIndex(
    levelsMb: List<Int>,
    targetCount: Int,
): List<Int> {
    if (targetCount <= 0) return emptyList()
    if (levelsMb.isEmpty()) return List(targetCount) { 0 }
    if (levelsMb.size == targetCount) return levelsMb
    if (targetCount == 1) return listOf(levelsMb.sum() / levelsMb.size)

    val lastIndex = levelsMb.lastIndex.toFloat().coerceAtLeast(1f)
    return List(targetCount) { i ->
        val pos = i.toFloat() * lastIndex / (targetCount - 1).toFloat()
        val lo = floor(pos).toInt().coerceIn(0, levelsMb.lastIndex)
        val hi = ceil(pos).toInt().coerceIn(0, levelsMb.lastIndex)
        val t = (pos - lo.toFloat()).coerceIn(0f, 1f)
        val a = levelsMb[lo]
        val b = levelsMb[hi]
        (a + ((b - a) * t)).toInt()
    }
}

object EqProfilesJsonCodec {
    fun encode(payload: EqProfilesPayload): String {
        val root = JSONObject()
        val arr = JSONArray()
        payload.profiles.forEach { p ->
            val obj = JSONObject()
            obj.put("id", p.id)
            obj.put("name", p.name)
            obj.put("outputGainMb", p.outputGainMb)
            if (p.preampDb != null) obj.put("preampDb", p.preampDb.toDouble())
            obj.put("bassBoostStrength", p.bassBoostStrength)
            obj.put("virtualizerStrength", p.virtualizerStrength)
            val freqs = JSONArray()
            p.bandCenterFreqHz.forEach { freqs.put(it) }
            obj.put("bandCenterFreqHz", freqs)
            val levels = JSONArray()
            p.bandLevelsMb.forEach { levels.put(it) }
            obj.put("bandLevelsMb", levels)
            arr.put(obj)
        }
        root.put("profiles", arr)
        return root.toString(2)
    }

    fun decodeProfiles(raw: String?): List<EqProfile> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val trimmed = raw.trim()
            val arr = if (trimmed.startsWith("[")) {
                JSONArray(trimmed)
            } else {
                JSONObject(trimmed).optJSONArray("profiles") ?: return emptyList()
            }
            val list = ArrayList<EqProfile>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val freqs = mutableListOf<Int>()
                o.optJSONArray("bandCenterFreqHz")?.let { fa ->
                    for (j in 0 until fa.length()) freqs.add(fa.optInt(j, 0))
                }
                val levels = mutableListOf<Int>()
                o.optJSONArray("bandLevelsMb")?.let { la ->
                    for (j in 0 until la.length()) levels.add(la.optInt(j, 0))
                }
                list.add(
                    EqProfile(
                        id = o.optString("id", ""),
                        name = o.optString("name", "Custom"),
                        bandCenterFreqHz = freqs,
                        bandLevelsMb = levels,
                        outputGainMb = o.optInt("outputGainMb", 0),
                        preampDb = if (o.has("preampDb") && !o.isNull("preampDb")) o.optDouble("preampDb").toFloat() else null,
                        bassBoostStrength = o.optInt("bassBoostStrength", 0),
                        virtualizerStrength = o.optInt("virtualizerStrength", 0),
                    ),
                )
            }
            list
        }.getOrDefault(emptyList())
    }
}
