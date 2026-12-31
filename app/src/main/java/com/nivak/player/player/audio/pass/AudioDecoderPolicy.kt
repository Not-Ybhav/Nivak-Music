package com.nivak.player.player.audio.pass

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo
import java.util.Locale

@UnstableApi
object AudioDecoderPolicy {

    fun sourceBitDepth(format: Format?): Int? {
        if (format == null) return null
        bitDepthFromPcmEncoding(format.pcmEncoding)?.let { return it }
        return when (format.sampleMimeType) {
            MimeTypes.AUDIO_FLAC -> flacBitDepth(format.initializationData)
            MimeTypes.AUDIO_ALAC -> alacBitDepth(format.initializationData)
            else -> null
        }
    }

    fun shouldRequestFloat(format: Format?): Boolean {
        if (format == null) return false
        val depth = sourceBitDepth(format)
        if (depth != null) return depth > 16
        return format.sampleMimeType == MimeTypes.AUDIO_FLAC || format.sampleMimeType == MimeTypes.AUDIO_ALAC
    }

    fun shouldRequestFloatForMediaCodec(format: Format?): Boolean {
        val depth = sourceBitDepth(format) ?: return false
        return depth > 16
    }

    fun isStandardSoftwareDecoder(codecName: String): Boolean {
        val lower = codecName.lowercase(Locale.US)
        return lower.startsWith("c2.android.") || lower.startsWith("omx.google.")
    }

    fun isBuggyVendorDecoder(codecName: String): Boolean {
        val lower = codecName.lowercase(Locale.US)
        return lower.startsWith("c2.sec.") ||
            lower.startsWith("omx.sec.") ||
            lower.startsWith("c2.mtk.") ||
            lower.startsWith("omx.mtk.") ||
            lower.startsWith("c2.qti.") ||
            lower.startsWith("omx.qcom.")
    }

    fun selectDecoders(
        mimeType: String,
        decoders: List<MediaCodecInfo>,
        hasFfmpegFallback: Boolean = false,
    ): List<MediaCodecInfo> = selectDecodersByName(mimeType, decoders, hasFfmpegFallback) { it.name }

    internal fun <T> selectDecodersByName(
        mimeType: String,
        decoders: List<T>,
        hasFfmpegFallback: Boolean,
        nameOf: (T) -> String,
    ): List<T> {
        if (mimeType != MimeTypes.AUDIO_FLAC && mimeType != MimeTypes.AUDIO_ALAC) return decoders
        val (standard, vendor) = decoders.partition { isStandardSoftwareDecoder(nameOf(it)) }
        if (vendor.isEmpty()) return decoders
        if (standard.isNotEmpty()) return standard
        if (hasFfmpegFallback) return emptyList()
        val nonBuggyVendor = vendor.filterNot { isBuggyVendorDecoder(nameOf(it)) }
        return nonBuggyVendor.ifEmpty { decoders }
    }

    private fun bitDepthFromPcmEncoding(encoding: Int): Int? = when (encoding) {
        C.ENCODING_PCM_8BIT -> 8
        C.ENCODING_PCM_16BIT, C.ENCODING_PCM_16BIT_BIG_ENDIAN -> 16
        C.ENCODING_PCM_24BIT, C.ENCODING_PCM_24BIT_BIG_ENDIAN -> 24
        C.ENCODING_PCM_32BIT, C.ENCODING_PCM_32BIT_BIG_ENDIAN, C.ENCODING_PCM_FLOAT -> 32
        else -> null
    }

    internal fun flacBitDepth(initializationData: List<ByteArray>): Int? {
        for (csd in initializationData) {
            parseFlacCsdBitDepth(csd)?.let { return it }
        }
        return null
    }

    private fun parseFlacCsdBitDepth(csd: ByteArray): Int? {
        if (csd.size >= 42 &&
            csd[0] == 'f'.code.toByte() &&
            csd[1] == 'L'.code.toByte() &&
            csd[2] == 'a'.code.toByte() &&
            csd[3] == 'C'.code.toByte()
        ) {
            parseFlacMetadataBlocks(csd, 4)?.let { return it }
        }
        if (csd.size >= 46) {
            for (i in 0..(csd.size - 42)) {
                if (csd[i] == 'd'.code.toByte() &&
                    csd[i + 1] == 'f'.code.toByte() &&
                    csd[i + 2] == 'L'.code.toByte() &&
                    csd[i + 3] == 'a'.code.toByte()
                ) {
                    parseFlacMetadataBlocks(csd, i + 8)?.let { return it }
                }
            }
        }
        if (csd.size >= 38 && (csd[0].toInt() and 0x7F) == 0) {
            val blockLen = ((csd[1].toInt() and 0xFF) shl 16) or
                ((csd[2].toInt() and 0xFF) shl 8) or
                (csd[3].toInt() and 0xFF)
            if (blockLen == 34) {
                return streamInfoBitDepth(csd, 4)
            }
        }
        if (csd.size == 34) {
            return streamInfoBitDepth(csd, 0)
        }
        return null
    }

    private fun parseFlacMetadataBlocks(csd: ByteArray, startOffset: Int): Int? {
        var pos = startOffset
        while (pos + 4 <= csd.size) {
            val header = csd[pos].toInt() and 0xFF
            val isLast = (header and 0x80) != 0
            val blockType = header and 0x7F
            val blockLen = ((csd[pos + 1].toInt() and 0xFF) shl 16) or
                ((csd[pos + 2].toInt() and 0xFF) shl 8) or
                (csd[pos + 3].toInt() and 0xFF)
            val bodyStart = pos + 4
            if (blockType == 0 && blockLen >= 34 && bodyStart + 14 <= csd.size) {
                return streamInfoBitDepth(csd, bodyStart)
            }
            if (isLast || blockLen < 0 || bodyStart + blockLen > csd.size) break
            pos = bodyStart + blockLen
        }
        return null
    }

    private fun streamInfoBitDepth(csd: ByteArray, streamInfoOffset: Int): Int? {
        val b12 = csd[streamInfoOffset + 12].toInt() and 0xFF
        val b13 = csd[streamInfoOffset + 13].toInt() and 0xFF
        val bitsPerSample = (((b12 and 0x01) shl 4) or (b13 ushr 4)) + 1
        return bitsPerSample.takeIf { it in 4..32 }
    }

    internal fun alacBitDepth(initializationData: List<ByteArray>): Int? {
        for (csd in initializationData) {
            parseAlacCsdBitDepth(csd)?.let { return it }
        }
        return null
    }

    private fun parseAlacCsdBitDepth(csd: ByteArray): Int? {
        if (csd.size >= 32) {
            for (i in (csd.size - 32) downTo 0) {
                if (csd[i] == 'a'.code.toByte() &&
                    csd[i + 1] == 'l'.code.toByte() &&
                    csd[i + 2] == 'a'.code.toByte() &&
                    csd[i + 3] == 'c'.code.toByte()
                ) {
                    parseAlacConfigBitDepth(csd, i + 8)?.let { return it }
                }
            }
        }
        if (csd.size == 28 && csd[0] == 0.toByte() && csd[1] == 0.toByte() && csd[2] == 0.toByte() && csd[3] == 0.toByte()) {
            parseAlacConfigBitDepth(csd, 4)?.let { return it }
        }
        if (csd.size >= 24) {
            parseAlacConfigBitDepth(csd, 0)?.let { return it }
        }
        return null
    }

    private fun parseAlacConfigBitDepth(csd: ByteArray, base: Int): Int? {
        if (base < 0 || base + 24 > csd.size) return null
        val compatibleVersion = csd[base + 4].toInt() and 0xFF
        if (compatibleVersion != 0) return null
        val bitDepth = csd[base + 5].toInt() and 0xFF
        return bitDepth.takeIf { it in ValidAlacBitDepths }
    }

    private val ValidAlacBitDepths = setOf(16, 20, 24, 32)
}
