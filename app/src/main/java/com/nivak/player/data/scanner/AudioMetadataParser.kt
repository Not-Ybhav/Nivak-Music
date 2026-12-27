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
    val embeddedLyrics: String?,
    val isrc: String? = null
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
                        embeddedLyrics = extractFlacLyricsFromStreamOrBytes(context, contentUri, filePath, headerBytes)
                    }

                    ext == "wav" || (startsWithAscii(headerBytes, "RIFF") && matchesAscii(headerBytes, 8, "WAVE")) -> {
                        parseWavFmt(headerBytes)?.let { (sr, bd, br) ->
                            codec = "WAV"
                            sampleRateHz = sr
                            bitDepth = bd
                            if (br > 0) bitrateKbps = br
                        }
                    }

                    ext == "opus" || ext == "ogg" || ext == "oga" || startsWithAscii(headerBytes, "OggS") -> {
                        parseOggHeader(headerBytes)?.let { (detectedCodec, sr, br) ->
                            codec = detectedCodec
                            if (sr > 0) sampleRateHz = sr
                            if (br > 0) bitrateKbps = br
                        }
                        embeddedLyrics = parseOggVorbisLyrics(headerBytes)
                    }

                    ext == "m4a" || ext == "mp4" || ext == "alac" || matchesAscii(headerBytes, 4, "ftyp") -> {
                        if (containsBytes(headerBytes, ALAC_TAG)) {
                            codec = "ALAC"
                            if (bitDepth == 0) bitDepth = parseAlacBitDepth(headerBytes)
                        } else if (codec == "AUDIO" || codec == "M4A") {
                            codec = "AAC"
                        }
                        if (embeddedLyrics.isNullOrBlank()) {
                            embeddedLyrics = extractMp4Lyrics(context, contentUri, filePath, headerBytes)
                        }
                    }

                    ext == "mp3" || startsWithAscii(headerBytes, "ID3") -> {
                        codec = "MP3"
                        embeddedLyrics = parseId3Lyrics(headerBytes)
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

    /**
     * Extracts embedded lyrics directly from a local audio file (FLAC, MP3, M4A/ALAC, OGG, OPUS).
     * Useful both during library scans and lazily for tracks scanned before this parser update.
     */
    fun extractEmbeddedLyrics(
        context: Context,
        contentUri: Uri,
        filePath: String
    ): String? = runCatching {
        val ext = filePath.substringAfterLast('.', "").lowercase()
        val headerBytes = openStream(context, contentUri, filePath)?.use { readUpTo(it, MAX_HEADER_READ_BYTES) }
            ?: return@runCatching null
        when {
            ext == "flac" || startsWithAscii(headerBytes, "fLaC") ->
                extractFlacLyricsFromStreamOrBytes(context, contentUri, filePath, headerBytes)
            ext == "opus" || ext == "ogg" || ext == "oga" || startsWithAscii(headerBytes, "OggS") ->
                extractOggVorbisLyricsFromStreamOrBytes(context, contentUri, filePath, headerBytes)
            ext == "m4a" || ext == "mp4" || ext == "alac" || matchesAscii(headerBytes, 4, "ftyp") ->
                extractMp4Lyrics(context, contentUri, filePath, headerBytes)
            ext == "mp3" || startsWithAscii(headerBytes, "ID3") ->
                extractId3LyricsFromStreamOrBytes(context, contentUri, filePath, headerBytes)
            else -> extractEmbeddedLyricsFromBytes(ext, headerBytes)
        }?.trim()?.takeIf { it.isNotEmpty() }
    }.getOrNull()

    /**
     * Extracts ISRC code (`TSRC` ID3 frame or `ISRC` Vorbis comment) from local audio files.
     */
    fun extractIsrc(
        context: Context,
        contentUri: Uri,
        filePath: String
    ): String? = runCatching {
        val headerBytes = openStream(context, contentUri, filePath)?.use { readUpTo(it, 256 * 1024) }
            ?: return@runCatching null
        when {
            startsWithAscii(headerBytes, "fLaC") -> parseFlacIsrcFromBytes(headerBytes)
            startsWithAscii(headerBytes, "ID3") -> parseId3Isrc(headerBytes)
            startsWithAscii(headerBytes, "OggS") -> parseOggIsrc(headerBytes)
            else -> null
        }?.trim()?.uppercase()?.takeIf { it.matches(ISRC_PATTERN) }
    }.getOrNull()

    private fun parseFlacIsrcFromBytes(bytes: ByteArray): String? {
        if (bytes.size < 8 || !startsWithAscii(bytes, "fLaC")) return null
        var pos = 4
        var isLast = false
        while (!isLast && pos + 4 <= bytes.size) {
            val h = bytes[pos].toInt() and 0xFF
            isLast = (h and 0x80) != 0
            val blockType = h and 0x7F
            val len = ((bytes[pos + 1].toInt() and 0xFF) shl 16) or
                ((bytes[pos + 2].toInt() and 0xFF) shl 8) or
                (bytes[pos + 3].toInt() and 0xFF)
            pos += 4
            if (len < 0 || pos + len > bytes.size) return null
            if (blockType == 4) {
                return parseVorbisCommentField(bytes, pos, len, "ISRC")
            }
            pos += len
        }
        return null
    }

    private fun parseOggIsrc(bytes: ByteArray): String? {
        val opusIdx = indexOfBytes(bytes, "OpusTags".toByteArray(Charsets.US_ASCII))
        if (opusIdx >= 0 && opusIdx + 16 < bytes.size) {
            return parseVorbisCommentField(bytes, opusIdx + 8, bytes.size - (opusIdx + 8), "ISRC")
        }
        val vcMarker = byteArrayOf(3, 'v'.code.toByte(), 'o'.code.toByte(), 'r'.code.toByte(), 'b'.code.toByte(), 'i'.code.toByte(), 's'.code.toByte())
        val vcIdx = indexOfBytes(bytes, vcMarker)
        if (vcIdx >= 0 && vcIdx + 16 < bytes.size) {
            return parseVorbisCommentField(bytes, vcIdx + 7, bytes.size - (vcIdx + 7), "ISRC")
        }
        return null
    }

    private fun parseVorbisCommentField(bytes: ByteArray, start: Int, maxLen: Int, targetKey: String): String? {
        val end = minOf(bytes.size, start + maxLen)
        var off = start
        if (off + 4 > end) return null
        val vendorLen = ByteBuffer.wrap(bytes, off, 4).order(ByteOrder.LITTLE_ENDIAN).int
        off += 4
        if (vendorLen < 0 || off + vendorLen + 4 > end) return null
        off += vendorLen
        val count = ByteBuffer.wrap(bytes, off, 4).order(ByteOrder.LITTLE_ENDIAN).int
        off += 4
        if (count <= 0 || count > 2048) return null
        for (i in 0 until count) {
            if (off + 4 > end) break
            val itemLen = ByteBuffer.wrap(bytes, off, 4).order(ByteOrder.LITTLE_ENDIAN).int
            off += 4
            if (itemLen < 0 || off + itemLen > end) break
            val comment = runCatching { String(bytes, off, itemLen, Charsets.UTF_8) }.getOrNull()
            off += itemLen
            if (comment != null) {
                val eq = comment.indexOf('=')
                if (eq > 0 && comment.substring(0, eq).trim().equals(targetKey, ignoreCase = true)) {
                    return comment.substring(eq + 1).trim()
                }
            }
        }
        return null
    }

    private fun parseId3Isrc(bytes: ByteArray): String? {
        if (bytes.size < 20 || !startsWithAscii(bytes, "ID3")) return null
        val major = bytes[3].toInt() and 0xFF
        val tagSize = ((bytes[6].toInt() and 0x7F) shl 21) or
            ((bytes[7].toInt() and 0x7F) shl 14) or
            ((bytes[8].toInt() and 0x7F) shl 7) or
            (bytes[9].toInt() and 0x7F)
        val end = minOf(bytes.size, 10 + tagSize)
        var offset = 10
        while (offset + 10 <= end) {
            val frameId = String(bytes, offset, 4, Charsets.US_ASCII)
            if (frameId[0] == '\u0000') break
            val frameSize = if (major >= 4) {
                ((bytes[offset + 4].toInt() and 0x7F) shl 21) or
                    ((bytes[offset + 5].toInt() and 0x7F) shl 14) or
                    ((bytes[offset + 6].toInt() and 0x7F) shl 7) or
                    (bytes[offset + 7].toInt() and 0x7F)
            } else {
                ByteBuffer.wrap(bytes, offset + 4, 4).order(ByteOrder.BIG_ENDIAN).int
            }
            if (frameSize <= 0 || offset + 10 + frameSize > end) break
            if (frameId == "TSRC") {
                val payloadStart = offset + 10
                val encoding = bytes[payloadStart].toInt() and 0xFF
                if (frameSize > 1) {
                    return decodeText(bytes, payloadStart + 1, frameSize - 1, id3Charset(encoding))
                }
            }
            offset += 10 + frameSize
        }
        return null
    }

    internal fun extractEmbeddedLyricsFromBytes(ext: String, bytes: ByteArray): String? {
        return when {
            ext == "flac" || startsWithAscii(bytes, "fLaC") -> parseFlacLyricsFromBytes(bytes)
            ext == "opus" || ext == "ogg" || ext == "oga" || startsWithAscii(bytes, "OggS") -> parseOggVorbisLyrics(bytes)
            ext == "m4a" || ext == "mp4" || ext == "alac" || matchesAscii(bytes, 4, "ftyp") -> parseMp4Lyrics(bytes)
            ext == "mp3" || startsWithAscii(bytes, "ID3") -> parseId3Lyrics(bytes)
            else -> null
        }?.trim()?.takeIf { it.isNotEmpty() }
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

    private fun extractFlacLyricsFromStreamOrBytes(
        context: Context,
        contentUri: Uri,
        filePath: String,
        headerBytes: ByteArray
    ): String? {
        parseFlacLyricsFromBytes(headerBytes)?.let { return it }
        // If embedded cover art pushed VORBIS_COMMENT beyond MAX_HEADER_READ_BYTES, stream-walk FLAC blocks cleanly
        return openStream(context, contentUri, filePath)?.use { stream ->
            parseFlacLyricsFromStream(stream)
        }
    }

    private fun parseFlacLyricsFromBytes(bytes: ByteArray): String? {
        if (bytes.size < 8 || !startsWithAscii(bytes, "fLaC")) return null
        var pos = 4
        var isLast = false
        while (!isLast && pos + 4 <= bytes.size) {
            val header = bytes[pos].toInt() and 0xFF
            isLast = (header and 0x80) != 0
            val blockType = header and 0x7F
            val blockLen = ((bytes[pos + 1].toInt() and 0xFF) shl 16) or
                ((bytes[pos + 2].toInt() and 0xFF) shl 8) or
                (bytes[pos + 3].toInt() and 0xFF)
            pos += 4
            if (blockLen < 0 || pos + blockLen > bytes.size) return null
            if (blockType == 4) {
                return parseVorbisCommentPayload(bytes, pos, blockLen)
            }
            pos += blockLen
        }
        return null
    }

    private fun parseFlacLyricsFromStream(stream: InputStream): String? {
        val sig = ByteArray(4)
        if (!readFully(stream, sig, 4) || !startsWithAscii(sig, "fLaC")) return null
        val hdr = ByteArray(4)
        var isLast = false
        var visited = 0
        while (!isLast && visited < 64 && readFully(stream, hdr, 4)) {
            visited++
            val flag = hdr[0].toInt() and 0xFF
            isLast = (flag and 0x80) != 0
            val blockType = flag and 0x7F
            val blockLen = ((hdr[1].toInt() and 0xFF) shl 16) or
                ((hdr[2].toInt() and 0xFF) shl 8) or
                (hdr[3].toInt() and 0xFF)
            if (blockLen < 0 || blockLen > 32 * 1024 * 1024) return null
            if (blockType == 4 && blockLen <= 2 * 1024 * 1024) {
                val payload = ByteArray(blockLen)
                if (!readFully(stream, payload, blockLen)) return null
                return parseVorbisCommentPayload(payload, 0, blockLen)
            } else {
                if (!skipFully(stream, blockLen.toLong())) return null
            }
        }
        return null
    }

    private fun extractOggVorbisLyricsFromStreamOrBytes(
        context: Context,
        contentUri: Uri,
        filePath: String,
        headerBytes: ByteArray
    ): String? {
        parseOggVorbisLyrics(headerBytes)?.let { return it }
        // Large METADATA_BLOCK_PICTURE tags in OGG/OPUS can exceed 512KB before LYRICS
        return runCatching {
            openStream(context, contentUri, filePath)?.use { stream ->
                val large = readUpTo(stream, 2560 * 1024)
                parseOggVorbisLyrics(large)
            }
        }.getOrNull()
    }

    private fun extractId3LyricsFromStreamOrBytes(
        context: Context,
        contentUri: Uri,
        filePath: String,
        headerBytes: ByteArray
    ): String? {
        parseId3Lyrics(headerBytes)?.let { return it }
        if (headerBytes.size < 10 || !startsWithAscii(headerBytes, "ID3")) return null
        val tagSize = ((headerBytes[6].toInt() and 0x7F) shl 21) or
            ((headerBytes[7].toInt() and 0x7F) shl 14) or
            ((headerBytes[8].toInt() and 0x7F) shl 7) or
            (headerBytes[9].toInt() and 0x7F)
        val needed = (10 + tagSize).coerceAtMost(4 * 1024 * 1024)
        if (needed <= headerBytes.size) return null
        return runCatching {
            openStream(context, contentUri, filePath)?.use { stream ->
                val full = readUpTo(stream, needed)
                parseId3Lyrics(full)
            }
        }.getOrNull()
    }

    private fun parseOggVorbisLyrics(bytes: ByteArray): String? {
        val opusTagsMarker = "OpusTags".toByteArray(Charsets.US_ASCII)
        val opusIdx = indexOfBytes(bytes, opusTagsMarker)
        if (opusIdx >= 0 && opusIdx + 16 < bytes.size) {
            return parseVorbisCommentPayload(bytes, opusIdx + 8, bytes.size - (opusIdx + 8))
        }
        val vorbisCommentMarker = byteArrayOf(
            3,
            'v'.code.toByte(), 'o'.code.toByte(), 'r'.code.toByte(),
            'b'.code.toByte(), 'i'.code.toByte(), 's'.code.toByte()
        )
        val vcIdx = indexOfBytes(bytes, vorbisCommentMarker)
        if (vcIdx >= 0 && vcIdx + 16 < bytes.size) {
            return parseVorbisCommentPayload(bytes, vcIdx + 7, bytes.size - (vcIdx + 7))
        }
        return null
    }

    private fun parseVorbisCommentPayload(bytes: ByteArray, start: Int, maxLen: Int): String? {
        val end = minOf(bytes.size, start + maxLen)
        var off = start
        if (off + 4 > end) return null
        val vendorLen = ByteBuffer.wrap(bytes, off, 4).order(ByteOrder.LITTLE_ENDIAN).int
        off += 4
        if (vendorLen < 0 || off + vendorLen + 4 > end) return null
        off += vendorLen
        val count = ByteBuffer.wrap(bytes, off, 4).order(ByteOrder.LITTLE_ENDIAN).int
        off += 4
        if (count <= 0 || count > 2048) return null
        var synced: String? = null
        var standard: String? = null
        var unsynced: String? = null
        for (i in 0 until count) {
            if (off + 4 > end) break
            val itemLen = ByteBuffer.wrap(bytes, off, 4).order(ByteOrder.LITTLE_ENDIAN).int
            off += 4
            if (itemLen < 0 || off + itemLen > end) break
            val comment = runCatching { String(bytes, off, itemLen, Charsets.UTF_8) }.getOrNull()
            off += itemLen
            if (comment != null) {
                val eq = comment.indexOf('=')
                if (eq > 0) {
                    val key = comment.substring(0, eq).trim().uppercase()
                    val valText = comment.substring(eq + 1).trim()
                    if (valText.isNotEmpty()) {
                        when (key) {
                            "SYNCEDLYRICS" -> if (synced == null) synced = valText
                            "LYRICS" -> if (standard == null) standard = valText
                            "UNSYNCEDLYRICS" -> if (unsynced == null) unsynced = valText
                        }
                    }
                }
            }
        }
        return synced ?: standard ?: unsynced
    }

    private fun extractMp4Lyrics(
        context: Context,
        contentUri: Uri,
        filePath: String,
        headerBytes: ByteArray
    ): String? {
        parseMp4Lyrics(headerBytes)?.let { return it }
        // Handle non-faststart M4A/MP4 files where `moov` + `©lyr` live near the end of the file
        val file = File(filePath).takeIf { it.isFile && it.canRead() }
        if (file != null && file.length() > MAX_HEADER_READ_BYTES) {
            val tailBytes = runCatching {
                java.io.RandomAccessFile(file, "r").use { raf ->
                    val len = raf.length()
                    val readLen = minOf(len, 768L * 1024L).toInt()
                    raf.seek(len - readLen)
                    ByteArray(readLen).also { raf.readFully(it) }
                }
            }.getOrNull()
            if (tailBytes != null) {
                parseMp4Lyrics(tailBytes)?.let { return it }
            }
        } else if (contentUri != Uri.EMPTY) {
            val pfdTail = runCatching {
                context.contentResolver.openFileDescriptor(contentUri, "r")?.use { pfd ->
                    java.io.FileInputStream(pfd.fileDescriptor).use { fis ->
                        val ch = fis.channel
                        val len = ch.size()
                        if (len > MAX_HEADER_READ_BYTES) {
                            val readLen = minOf(len, 768L * 1024L).toInt()
                            ch.position(len - readLen)
                            val buf = ByteBuffer.allocate(readLen)
                            while (buf.hasRemaining()) {
                                if (ch.read(buf) <= 0) break
                            }
                            buf.array().copyOf(buf.position())
                        } else null
                    }
                }
            }.getOrNull()
            if (pfdTail != null) {
                parseMp4Lyrics(pfdTail)?.let { return it }
            }
        }
        return runCatching {
            openStream(context, contentUri, filePath)?.use { stream ->
                val largeHead = readUpTo(stream, 1024 * 1024)
                parseMp4Lyrics(largeHead)
            }
        }.getOrNull()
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

    private fun parseId3Lyrics(bytes: ByteArray): String? {
        if (bytes.size < 20 || !startsWithAscii(bytes, "ID3")) return null
        val majorVersion = bytes[3].toInt() and 0xFF
        val tagSize = ((bytes[6].toInt() and 0x7F) shl 21) or
            ((bytes[7].toInt() and 0x7F) shl 14) or
            ((bytes[8].toInt() and 0x7F) shl 7) or
            (bytes[9].toInt() and 0x7F)
        val end = minOf(bytes.size, 10 + tagSize)
        var offset = 10
        var usltFallback: String? = null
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
                val charset = id3Charset(encoding)
                // Skip 1 byte encoding + 3 bytes language + null-terminated content descriptor
                var textOffset = payloadStart + 4
                val frameEnd = payloadStart + frameSize
                textOffset = skipNullTerminated(bytes, textOffset, frameEnd, encoding)
                if (textOffset < frameEnd) {
                    val parsed = decodeText(bytes, textOffset, frameEnd - textOffset, charset)
                    if (parsed.isNotBlank()) return parsed
                }
            } else if (frameId == "TXXX" && usltFallback == null) {
                val payloadStart = offset + 10
                val encoding = bytes[payloadStart].toInt() and 0xFF
                val charset = id3Charset(encoding)
                val frameEnd = payloadStart + frameSize
                val descEnd = findNullTerminator(bytes, payloadStart + 1, frameEnd, encoding)
                val desc = if (descEnd > payloadStart + 1) {
                    decodeText(bytes, payloadStart + 1, descEnd - (payloadStart + 1), charset).trim().uppercase()
                } else ""
                if (desc == "LYRICS" || desc == "SYNCEDLYRICS" || desc == "UNSYNCEDLYRICS") {
                    val valStart = skipNullTerminated(bytes, payloadStart + 1, frameEnd, encoding)
                    if (valStart < frameEnd) {
                        val parsed = decodeText(bytes, valStart, frameEnd - valStart, charset)
                        if (parsed.isNotBlank()) usltFallback = parsed
                    }
                }
            }
            offset += 10 + frameSize
        }
        return usltFallback
    }

    private fun id3Charset(encoding: Int): Charset = when (encoding) {
        1, 2 -> Charsets.UTF_16
        3 -> Charsets.UTF_8
        else -> Charsets.ISO_8859_1
    }

    private fun findNullTerminator(bytes: ByteArray, start: Int, end: Int, encoding: Int): Int {
        var pos = start
        if (encoding == 1 || encoding == 2) {
            while (pos + 1 < end && !(bytes[pos] == 0.toByte() && bytes[pos + 1] == 0.toByte())) {
                pos += 2
            }
        } else {
            while (pos < end && bytes[pos] != 0.toByte()) {
                pos++
            }
        }
        return pos.coerceAtMost(end)
    }

    private fun skipNullTerminated(bytes: ByteArray, start: Int, end: Int, encoding: Int): Int {
        val term = findNullTerminator(bytes, start, end, encoding)
        return if (encoding == 1 || encoding == 2) minOf(term + 2, end) else minOf(term + 1, end)
    }

    private fun readFully(stream: InputStream, dest: ByteArray, len: Int): Boolean {
        var off = 0
        while (off < len) {
            val r = stream.read(dest, off, len - off)
            if (r <= 0) return false
            off += r
        }
        return true
    }

    private fun skipFully(stream: InputStream, count: Long): Boolean {
        var rem = count
        val scratch = ByteArray(4096)
        while (rem > 0L) {
            val skipped = stream.skip(rem)
            if (skipped > 0L) {
                rem -= skipped
            } else {
                val r = stream.read(scratch, 0, minOf(rem, scratch.size.toLong()).toInt())
                if (r <= 0) return false
                rem -= r
            }
        }
        return true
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
        private const val MAX_HEADER_READ_BYTES = 512 * 1024 // 512 KB covers FLAC/WAV/OGG/ID3v2/MP4 headers cleanly
        private val ALAC_TAG = "alac".toByteArray(Charsets.US_ASCII)
        private val ISRC_PATTERN = Regex("""^[A-Z]{2}[A-Z0-9]{3}\d{7}$""")
    }
}
