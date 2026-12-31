package com.nivak.player.player.audio.pass

import java.nio.ByteBuffer

internal interface PassTransport {
    val sampleRate: Int
    val channels: Int
    val bits: Int
    val deviceName: String
    val capacityFrames: Long

    fun write(buffer: ByteBuffer): Int
    fun play()
    fun pause()
    fun flush()
    fun playedFrames(): Long
    fun release()
}

internal class PassFailure(message: String, cause: Throwable? = null) : Exception(message, cause)
