package com.nivak.player.data.scanner

import android.content.Context
import android.media.AudioFormat
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import com.nivak.player.domain.model.AudioQualityMapper
import java.io.File
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.Charset
import javax.inject.Inject
import javax.inject.Singleton

data class ExtractedAudioMeta(
    val codec: String,
    val bitrateKbps: Int,
    val sampleRateHz: Int,
    val bitDepth: Int,
    val isLossless: Boolean,
    val genre: String?,
    val year: Int,
    val embeddedLyrics: String?
)

@Singleton
class AudioMetadataParser @Inject constructor() {

    fun extract(
        context: Context,
        contentUri: Uri,
        filePath: String,
        mimeType: String?,
        durationMs: Long,
        fileSizeBytes: Long
    ): ExtractedAudioMeta {
        val ext = filePath.substringAfterLast('.', "").lowercase()
        var codec = guessCodecFromExtensionOrMime(ext, mimeType)
        var bitrateKbps = 0
        var sampleRateHz = 0
        var bitDepth = 0
        var genre: String? = null
        var year = 0
        var embeddedLyrics: String? = null

        // 1. Parse binary container headers for exact bit depth, sample rate, ALAC vs AAC, and embedded lyrics
        runCatching {
            openStream(context, contentUri, filePath)?.use { stream ->
                val headerBytes = readUpTo(stream, MAX_HEADER_READ_BYTES)
                when {
                    ext == "flac" || startsWithAscii(headerBytes, "fLaC") -> {
                        parseFlacStreamInfo(headerBytes)?.let { (sr, bd, calcBr) ->
                            codec = "FLAC"
                            sampleRateHz = sr
                            bitDepth = bd
                            if (calcBr > 0) bitrateKbps = calcBr
                        }
                    }

                    ext == "wav" || (startsWithAscii(headerBytes, "RIFF") && matchesAscii(headerBytes, 8, "WAVE")) -> {
                        parseWavFmt(headerBytes)?.let { (sr, bd, br) ->
                            codec = "WAV"
                            sampleRateHz = sr
                            bitDepth = bd
                            if (br > 0) bitrateKbps = br
                        }
                    }

                    ext == "opus" || ext == "ogg" || startsWithAscii(headerBytes, "OggS") -> {
                        parseOggHeader(headerBytes)?.let { (detectedCodec, sr, br) ->
                            codec = detectedCodec
                            if (sr > 0) sampleRateHz = sr
                            if (br > 0) bitrateKbps = br
                        }
                    }

                    ext == "m4a" || ext == "mp4" || ext == "alac" || matchesAscii(headerBytes, 4, "ftyp") -> {
                        if (containsBytes(headerBytes, ALAC_TAG)) {
                            codec = "ALAC"
                            if (bitDepth == 0) bitDepth = parseAlacBitDepth(headerBytes)
                        } else if (codec == "AUDIO" || codec == "M4A") {
                            codec = "AAC"
                        }
                        if (embeddedLyrics.isNullOrBlank()) {
                            embeddedLyrics = parseMp4Lyrics(headerBytes)
                        }
                    }

                    ext == "mp3" || startsWithAscii(headerBytes, "ID3") -> {
                        codec = "MP3"
                        embeddedLyrics = parseId3Uslt(headerBytes)
                    }
                }
            }
        }

        // 2. Use MediaExtractor to inspect exact decoder MIME, sample rate, bitrate, and PCM bit depth
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(context, contentUri, null)
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val trackMime = format.getString(MediaFormat.KEY_MIME) ?: continue
                if (!trackMime.startsWith("audio/")) continue

                if (codec == "AUDIO" || (codec == "AAC" && trackMime.contains("alac", ignoreCase = true))) {
                    codec = AudioQualityMapper.normalizeCodec(trackMime)
                }
                if (sampleRateHz <= 0 && format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                    sampleRateHz = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                }
                if (bitrateKbps <= 0 && format.containsKey(MediaFormat.KEY_BIT_RATE)) {
                    bitrateKbps = (format.getInteger(MediaFormat.KEY_BIT_RATE) / 1000).coerceAtLeast(0)
                }
                if (bitDepth <= 0 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && format.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                    bitDepth = pcmEncodingToBitDepth(format.getInteger(MediaFormat.KEY_PCM_ENCODING))
                }
                break
            }
        } catch (_: Exception) {
            // Corrupted or unsupported container; handled gracefully below
        } finally {
            runCatching { extractor.release() }
        }

        // 3. Use MediaMetadataRetriever for bitrate, genre, year, and fallback bitrate calculation
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, contentUri)
            if (bitrateKbps <= 0) {
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)
                    ?.toIntOrNull()
                    ?.let { bps -> bitrateKbps = bps / 1000 }
            }
            if (sampleRateHz <= 0 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_SAMPLERATE)
                    ?.toIntOrNull()
                    ?.let { sr -> sampleRateHz = sr }
            }
            if (bitDepth <= 0 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITS_PER_SAMPLE)
                    ?.toIntOrNull()
                    ?.let { bd -> bitDepth = bd }
            }
            genre = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_GENRE)
                ?.trim()?.takeIf { it.isNotEmpty() }
            year = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_YEAR)
                ?.trim()?.take(4)?.toIntOrNull() ?: 0
        } catch (_: Exception) {
            // Ignore unreadable metadata fields
        } finally {
            runCatching { retriever.release() }
        }

        // 4. Fallback average bitrate derived from file size and duration
        if (bitrateKbps <= 0 && durationMs > 1000L && fileSizeBytes > 0L) {
            bitrateKbps = ((fileSizeBytes * 8L) / durationMs).toInt().coerceAtLeast(0)
        }

        val quality = AudioQualityMapper.map(codec, bitrateKbps, sampleRateHz, bitDepth)
        val finalBitDepth = if (quality.isLossless && bitDepth <= 0) 16 else bitDepth

        return ExtractedAudioMeta(
            codec = quality.codecDisplay,
            bitrateKbps = bitrateKbps,
            sampleRateHz = sampleRateHz,
            bitDepth = finalBitDepth,
            isLossless = quality.isLossless,
            genre = genre,
            year = year,
            embeddedLyrics = embeddedLyrics?.trim()?.takeIf { it.isNotEmpty() }
        )
    }

    private fun openStream(context: Context, uri: Uri, path: String): InputStream? {
        return runCatching { context.contentResolver.openInputStream(uri) }.getOrNull()
            ?: runCatching { File(path).takeIf { it.canRead() }?.inputStream() }.getOrNull()
    }

    private fun readUpTo(stream: InputStream, maxBytes: Int): ByteArray {
        val out = ByteArray(maxBytes)
        var offset = 0
        while (offset < maxBytes) {
            val read = stream.read(out, offset, maxBytes - offset)
            if (read <= 0) break
            offset += read
        }
        return if (offset == maxBytes) out else out.copyOf(offset)
    }

    private fun guessCodecFromExtensionOrMime(ext: String, mimeType: String?): String {
        return when (ext) {
            "flac" -> "FLAC"
            "alac" -> "ALAC"
            "opus" -> "OPUS"
            "ogg", "oga" -> "OGG"
            "mp3" -> "MP3"
            "m4a", "mp4", "aac" -> "AAC"
            "wav" -> "WAV"
            "aiff", "aif" -> "AIFF"
            else -> AudioQualityMapper.normalizeCodec(mimeType.orEmpty())
        }
    }

    private fun pcmEncodingToBitDepth(encoding: Int): Int = when (encoding) {
        AudioFormat.ENCODING_PCM_8BIT -> 8
        AudioFormat.ENCODING_PCM_16BIT -> 16
        AudioFormat.ENCODING_PCM_24BIT_PACKED -> 24
        AudioFormat.ENCODING_PCM_32BIT, AudioFormat.ENCODING_PCM_FLOAT -> 32
        else -> 0
    }

    private fun parseFlacStreamInfo(bytes: ByteArray): Triple<Int, Int, Int>? {
        if (bytes.size < 42 || !startsWithAscii(bytes, "fLaC")) return null
        val blockType = bytes[4].toInt() and 0x7F
        if (blockType != 0) return null
        // STREAMINFO payload starts at index 8
        val s = 8
        val sampleRate = ((bytes[s + 10].toInt() and 0xFF) shl 12) or
            ((bytes[s + 11].toInt() and 0xFF) shl 4) or
            ((bytes[s + 12].toInt() and 0xF0) ushr 4)
        val bitsPerSample = (((bytes[s + 12].toInt() and 0x01) shl 4) or
            ((bytes[s + 13].toInt() and 0xF0) ushr 4)) + 1
        val totalSamples = (((bytes[s + 13].toLong() and 0x0F) shl 32) or
            ((bytes[s + 14].toLong() and 0xFF) shl 24) or
            ((bytes[s + 15].toLong() and 0xFF) shl 16) or
            ((bytes[s + 16].toLong() and 0xFF) shl 8) or
            (bytes[s + 17].toLong() and 0xFF))
        val approxBitrate = if (sampleRate > 0 && totalSamples > 0) {
            ((bytes.size * 8L) / maxOf(1L, totalSamples * 1000L / sampleRate)).toInt()
        } else 0
        return Triple(sampleRate, bitsPerSample, approxBitrate)
    }

    private fun parseWavFmt(bytes: ByteArray): Triple<Int, Int, Int>? {
        var offset = 12
        while (offset + 8 <= bytes.size) {
            val chunkId = String(bytes, offset, 4, Charsets.US_ASCII)
            val chunkSize = ByteBuffer.wrap(bytes, offset + 4, 4).order(ByteOrder.LITTLE_ENDIAN).int
            if (chunkId == "fmt " && offset + 24 <= bytes.size) {
                val bb = ByteBuffer.wrap(bytes, offset + 8, 16).order(ByteOrder.LITTLE_ENDIAN)
                bb.short // audioFormat
                bb.short // channels
                val sampleRate = bb.int
                val byteRate = bb.int
                bb.short // blockAlign
                val bitsPerSample = bb.short.toInt() and 0xFFFF
                val bitrateKbps = (byteRate * 8) / 1000
                return Triple(sampleRate, bitsPerSample, bitrateKbps)
            }
            if (chunkSize <= 0) break
            offset += 8 + chunkSize + (chunkSize and 1)
        }
        return null
    }

    private fun parseOggHeader(bytes: ByteArray): Triple<String, Int, Int>? {
        if (bytes.size < 48 || !startsWithAscii(bytes, "OggS")) return null
        val opusIdx = indexOfBytes(bytes, "OpusHead".toByteArray(Charsets.US_ASCII))
        if (opusIdx >= 0 && opusIdx + 16 <= bytes.size) {
            val origSampleRate = ByteBuffer.wrap(bytes, opusIdx + 12, 4).order(ByteOrder.LITTLE_ENDIAN).int
            val sr = if (origSampleRate > 0) origSampleRate else 48000
            return Triple("OPUS", sr, 0)
        }
        val vorbisIdx = indexOfBytes(bytes, byteArrayOf(1, 'v'.code.toByte(), 'o'.code.toByte(), 'r'.code.toByte(), 'b'.code.toByte(), 'i'.code.toByte(), 's'.code.toByte()))
        if (vorbisIdx >= 0 && vorbisIdx + 24 <= bytes.size) {
            val sr = ByteBuffer.wrap(bytes, vorbisIdx + 12, 4).order(ByteOrder.LITTLE_ENDIAN).int
            val nomBr = ByteBuffer.wrap(bytes, vorbisIdx + 20, 4).order(ByteOrder.LITTLE_ENDIAN).int
            val brKbps = if (nomBr > 0) nomBr / 1000 else 0
            return Triple("OGG", sr, brKbps)
        }
        return null
    }

    private fun parseAlacBitDepth(bytes: ByteArray): Int {
        // Inside ALAC specific config box, bit depth sits at offset +17 after 'alac' magic atom
        val idx = indexOfBytes(bytes, ALAC_TAG)
        if (idx >= 0 && idx + 22 <= bytes.size) {
            val candidate = bytes[idx + 17].toInt() and 0xFF
            if (candidate == 16 || candidate == 24 || candidate == 32) return candidate
        }
        return 16
    }

    private fun parseMp4Lyrics(bytes: ByteArray): String? {
        val lyrMarker = byteArrayOf(0xA9.toByte(), 'l'.code.toByte(), 'y'.code.toByte(), 'r'.code.toByte())
        val idx = indexOfBytes(bytes, lyrMarker)
        if (idx < 0 || idx + 20 >= bytes.size) return null
        val dataMarker = "data".toByteArray(Charsets.US_ASCII)
        val dataIdx = indexOfBytes(bytes, dataMarker, idx)
        if (dataIdx < 0 || dataIdx + 12 >= bytes.size) return null
        val boxLen = ByteBuffer.wrap(bytes, dataIdx - 4, 4).order(ByteOrder.BIG_ENDIAN).int
        val textStart = dataIdx + 12
        val textLen = (boxLen - 16).coerceAtLeast(0).coerceAtMost(bytes.size - textStart)
        return if (textLen > 0) String(bytes, textStart, textLen, Charsets.UTF_8).trim() else null
    }

    private fun parseId3Uslt(bytes: ByteArray): String? {
        if (bytes.size < 20 || !startsWithAscii(bytes, "ID3")) return null
        val majorVersion = bytes[3].toInt() and 0xFF
        val tagSize = ((bytes[6].toInt() and 0x7F) shl 21) or
            ((bytes[7].toInt() and 0x7F) shl 14) or
            ((bytes[8].toInt() and 0x7F) shl 7) or
            (bytes[9].toInt() and 0x7F)
        val end = minOf(bytes.size, 10 + tagSize)
        var offset = 10
        while (offset + 10 <= end) {
            val frameId = String(bytes, offset, 4, Charsets.US_ASCII)
            if (frameId[0] == '\u0000') break
            val frameSize = if (majorVersion >= 4) {
                ((bytes[offset + 4].toInt() and 0x7F) shl 21) or
                    ((bytes[offset + 5].toInt() and 0x7F) shl 14) or
                    ((bytes[offset + 6].toInt() and 0x7F) shl 7) or
                    (bytes[offset + 7].toInt() and 0x7F)
            } else {
                ByteBuffer.wrap(bytes, offset + 4, 4).order(ByteOrder.BIG_ENDIAN).int
            }
            if (frameSize <= 0 || offset + 10 + frameSize > end) break
            if (frameId == "USLT") {
                val payloadStart = offset + 10
                val encoding = bytes[payloadStart].toInt() and 0xFF
                val charset = when (encoding) {
                    1, 2 -> Charsets.UTF_16
                    3 -> Charsets.UTF_8
                    else -> Charsets.ISO_8859_1
                }
                // Skip 1 byte encoding + 3 bytes language + null-terminated content descriptor
                var textOffset = payloadStart + 4
                val frameEnd = payloadStart + frameSize
                if (encoding == 1 || encoding == 2) {
                    while (textOffset + 1 < frameEnd && !(bytes[textOffset] == 0.toByte() && bytes[textOffset + 1] == 0.toByte())) {
                        textOffset += 2
                    }
                    textOffset += 2
                } else {
                    while (textOffset < frameEnd && bytes[textOffset] != 0.toByte()) {
                        textOffset++
                    }
                    textOffset++
                }
                if (textOffset < frameEnd) {
                    return decodeText(bytes, textOffset, frameEnd - textOffset, charset)
                }
            }
            offset += 10 + frameSize
        }
        return null
    }

    private fun decodeText(bytes: ByteArray, offset: Int, len: Int, charset: Charset): String {
        return runCatching { String(bytes, offset, len, charset).trim('\u0000', ' ', '\n', '\r') }
            .getOrDefault("")
    }

    private fun startsWithAscii(bytes: ByteArray, text: String): Boolean = matchesAscii(bytes, 0, text)

    private fun matchesAscii(bytes: ByteArray, offset: Int, text: String): Boolean {
        if (offset + text.length > bytes.size) return false
        for (i in text.indices) {
            if (bytes[offset + i] != text[i].code.toByte()) return false
        }
        return true
    }

    private fun containsBytes(haystack: ByteArray, needle: ByteArray): Boolean = indexOfBytes(haystack, needle) >= 0

    private fun indexOfBytes(haystack: ByteArray, needle: ByteArray, fromIndex: Int = 0): Int {
        val limit = haystack.size - needle.size
        for (i in fromIndex..limit) {
            var match = true
            for (j in needle.indices) {
                if (haystack[i + j] != needle[j]) {
                    match = false
                    break
                }
            }
            if (match) return i
        }
        return -1
    }

    companion object {
        private const val MAX_HEADER_READ_BYTES = 256 * 1024 // 256 KB covers FLAC/WAV/OGG/ID3v2/MP4 headers cleanly
        private val ALAC_TAG = "alac".toByteArray(Charsets.US_ASCII)
    }
}
