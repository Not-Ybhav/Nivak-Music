package com.nivak.player.player.audio.lab

import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AudioFxService @Inject constructor() : AudioFxConfigProvider {
    @Volatile
    override var reverb: ReverbParams = ReverbParams()

    @Volatile
    override var loudness: LoudnessParams = LoudnessParams()

    @Volatile
    override var spatial: SpatialParams = SpatialParams()

    @Volatile
    override var eightD: EightDParams = EightDParams()

    @Volatile
    override var stage: StageParams = StageParams.Off

    override val stageLevels: FloatArray = FloatArray(6)

    @Volatile
    override var loudnessReductionDb: Float = 0f
}
