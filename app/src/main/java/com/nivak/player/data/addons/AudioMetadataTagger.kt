package com.nivak.player.data.addons

import com.nivak.player.data.lyrics.MultiSourceLyricsClient
import com.nivak.player.data.preferences.SettingsDataStore
import com.nivak.player.domain.model.LyricsData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.inject.Inject
import javax.inject.Singleton

data class AudioTagMetadata(
    val title: String,
    val artist: String,
    val album: String = "",
    val albumArtist: String = "",
    val genre: String = "",
    val year: Int = 0,
    val trackNumber: Int = 0,
    val discNumber: Int = 0,
    val isrc: String = "",
    val coverUrl: String? = null,
    val durationMs: Long = 0L,
    val lyricsText: String? = null
)

/**
 * Pure-Kotlin audio metadata, cover artwork, and lyrics tagger (no FFmpeg required).
 * Supports:
 *  - FLAC (`fLaC`): Vorbis Comment (type 4) + Picture (type 6, Front Cover)
 *  - MP3: ID3v2.3 (`TIT2`, `TPE1`, `TALB`, `TPE2`, `TYER`, `TRCK`, `TPOS`, `TCON`, `TSRC`, `USLT`, `APIC`)
 *  - M4A / MP4 / ALAC (`ftyp`): `moov/udta/meta/ilst` (`©nam`, `©ART`, `©alb`, `aART`, `©day`, `©gen`, `©lyr`, `trkn`, `disk`, `covr`)
 *    with exact `stco`/`co64` chunk offset updates whenever `moov` precedes `mdat`.
 *
 * Always writes to a temp file and swaps atomically only after verification, so original
 * audio streams are never corrupted if a container has an unusual layout.
 */
@Singleton
class AudioMetadataTagger @Inject constructor(
    private val lyricsClient: MultiSourceLyricsClient,
    private val settingsDataStore: SettingsDataStore
) {
    /**
     * Fetches cover artwork (if URL provided) and synced lyrics (if missing), embeds all
     * metadata/artwork/lyrics into [file], and returns the resolved LRC/plain lyrics text
     * so callers can also persist a sidecar `.lrc` file alongside the audio.
     */
    suspend fun embedMetadataAndFetchLyrics(
        file: File,
        meta: AudioTagMetadata
    ): String? = withContext(Dispatchers.IO) {
        if (!file.exists() || file.length() <= 0L) return@withContext null

        val coverBytes = meta.coverUrl
            ?.takeIf { it.startsWith("http", ignoreCase = true) }
            ?.let { fetchCoverBytes(it) }

        val resolvedLyrics = meta.lyricsText?.trim()?.takeIf { it.isNotBlank() }
            ?: runCatching {
                val settings = settingsDataStore.settings.first()
                val fetched = lyricsClient.fetchBest(
                    title = meta.title,
                    artist = meta.artist,
                    album = meta.album.takeIf { it.isNotBlank() },
                    durationMs = meta.durationMs,
                    enabledProviders = settings.enabledLyricsProviders,
                    providerOrder = settings.lyricsProviderOrder,
                    prioritizeWordSync = settings.prioritizeWordSync
                )
                fetched?.let { formatLyricsToLrc(it) }
            }.getOrNull()

        runCatching {
            val ext = file.extension.lowercase()
            val input = file.readBytes()
            val tagged = when {
                ext == "flac" || isFlac(input) -> embedFlacBytes(input, meta, coverBytes, resolvedLyrics)
                ext == "mp3" || isMp3Like(input) -> embedMp3Bytes(input, meta, coverBytes, resolvedLyrics)
                ext in setOf("m4a", "mp4", "alac") || isMp4(input) -> embedM4aBytes(input, meta, coverBytes, resolvedLyrics)
                else -> null
            }
            if (tagged != null && tagged.isNotEmpty() && tagged !== input) {
                val tmp = File(file.parentFile, "${file.name}.tagtmp")
                try {
                    tmp.writeBytes(tagged)
                    if (tmp.length() >= input.size / 2L) {
                        if (!tmp.renameTo(file)) {
                            tmp.copyTo(file, overwrite = true)
                            tmp.delete()
                        }
                    } else {
                        tmp.delete()
                    }
                } catch (_: Throwable) {
                    runCatching { tmp.delete() }
                }
            }
        }

        resolvedLyrics
    }

    suspend fun downloadNormalizedCoverBytes(urlStr: String?): ByteArray? = withContext(Dispatchers.IO) {
        val url = urlStr?.takeIf { it.startsWith("http", ignoreCase = true) } ?: return@withContext null
        fetchCoverBytes(url)
    }

    private fun fetchCoverBytes(urlStr: String): ByteArray? {
        val upgraded = BitChordParser.upgradeArtworkUrl(urlStr) ?: urlStr
        val raw = downloadRawImageBytes(upgraded) ?: if (upgraded != urlStr) downloadRawImageBytes(urlStr) else null
        raw ?: return null
        val info = detectImageInfo(raw) ?: return null
        // Always normalize WebP or oversized images to standard 1000px JPEG so M4A/MP3/FLAC/MediaStore all show cover art
        val shouldTranscode = info.mime == "image/webp" || raw.size > 1_200_000
        if (!shouldTranscode) return raw
        return runCatching {
            val bitmap = android.graphics.BitmapFactory.decodeByteArray(raw, 0, raw.size) ?: return raw
            val maxSide = maxOf(bitmap.width, bitmap.height)
            val scaled = if (maxSide > 1000) {
                val ratio = 1000f / maxSide.toFloat()
                android.graphics.Bitmap.createScaledBitmap(
                    bitmap,
                    (bitmap.width * ratio).toInt().coerceAtLeast(1),
                    (bitmap.height * ratio).toInt().coerceAtLeast(1),
                    true
                )
            } else {
                bitmap
            }
            val out = ByteArrayOutputStream()
            scaled.compress(android.graphics.Bitmap.CompressFormat.JPEG, 92, out)
            if (scaled !== bitmap) scaled.recycle()
            bitmap.recycle()
            out.toByteArray().takeIf { it.isNotEmpty() } ?: raw
        }.getOrDefault(raw)
    }

    private fun downloadRawImageBytes(urlStr: String): ByteArray? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8_000
                readTimeout = 12_000
                instanceFollowRedirects = true
                setRequestProperty(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Mobile Safari/537.36"
                )
                setRequestProperty("Accept", "image/jpeg,image/png,image/*,*/*;q=0.8")
            }
            if (conn.responseCode !in 200..299) return null
            val out = ByteArrayOutputStream()
            val buf = ByteArray(8 * 1024)
            var total = 0
            conn.inputStream.use { input ->
                while (true) {
                    val r = input.read(buf)
                    if (r <= 0) break
                    total += r
                    if (total > MAX_COVER_BYTES) return null
                    out.write(buf, 0, r)
                }
            }
            val bytes = out.toByteArray()
            if (detectImageInfo(bytes) != null) bytes else null
        } catch (_: Throwable) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    companion object {
        private const val MAX_COVER_BYTES = 8 * 1024 * 1024
        private val FOURCC_MOOV = "moov".toByteArray(Charsets.ISO_8859_1)
        private val FOURCC_MDAT = "mdat".toByteArray(Charsets.ISO_8859_1)
        private val FOURCC_UDTA = "udta".toByteArray(Charsets.ISO_8859_1)
        private val FOURCC_META = "meta".toByteArray(Charsets.ISO_8859_1)
        private val FOURCC_ILST = "ilst".toByteArray(Charsets.ISO_8859_1)
        private val FOURCC_STCO = "stco".toByteArray(Charsets.ISO_8859_1)
        private val FOURCC_CO64 = "co64".toByteArray(Charsets.ISO_8859_1)

        data class ImageInfo(val mime: String, val width: Int = 0, val height: Int = 0, val isPng: Boolean = false)

        fun formatLyricsToLrc(lyrics: LyricsData): String? {
            if (lyrics.syncedLines.isNotEmpty()) {
                return lyrics.syncedLines.joinToString("\n") { line ->
                    val ms = line.timestampMs.coerceAtLeast(0L)
                    val minutes = ms / 60_000L
                    val seconds = (ms % 60_000L) / 1000L
                    val centis = (ms % 1000L) / 10L
                    "[%02d:%02d.%02d]%s".format(minutes, seconds, centis, line.text)
                }
            }
            return lyrics.plainText?.trim()?.takeIf { it.isNotBlank() }
        }

        fun detectImageInfo(bytes: ByteArray): ImageInfo? {
            if (bytes.size < 12) return null
            // PNG
            if (bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() &&
                bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte()
            ) {
                var w = 0
                var h = 0
                if (bytes.size >= 24) {
                    w = readIntBE(bytes, 16)
                    h = readIntBE(bytes, 20)
                }
                return ImageInfo("image/png", w, h, isPng = true)
            }
            // JPEG
            if (bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() && bytes[2] == 0xFF.toByte()) {
                return ImageInfo("image/jpeg", 0, 0, isPng = false)
            }
            // WebP
            if (bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte() &&
                bytes[2] == 'F'.code.toByte() && bytes[3] == 'F'.code.toByte() &&
                bytes[8] == 'W'.code.toByte() && bytes[9] == 'E'.code.toByte() &&
                bytes[10] == 'B'.code.toByte() && bytes[11] == 'P'.code.toByte()
            ) {
                return ImageInfo("image/webp", 0, 0, isPng = false)
            }
            return null
        }

        fun isFlac(bytes: ByteArray): Boolean =
            bytes.size >= 4 &&
                bytes[0] == 'f'.code.toByte() &&
                bytes[1] == 'L'.code.toByte() &&
                bytes[2] == 'a'.code.toByte() &&
                bytes[3] == 'C'.code.toByte()

        fun isMp4(bytes: ByteArray): Boolean =
            bytes.size >= 8 &&
                bytes[4] == 'f'.code.toByte() &&
                bytes[5] == 't'.code.toByte() &&
                bytes[6] == 'y'.code.toByte() &&
                bytes[7] == 'p'.code.toByte()

        fun isMp3Like(bytes: ByteArray): Boolean {
            if (bytes.size < 3) return false
            if (bytes[0] == 'I'.code.toByte() && bytes[1] == 'D'.code.toByte() && bytes[2] == '3'.code.toByte()) {
                return true
            }
            return bytes[0] == 0xFF.toByte() && (bytes[1].toInt() and 0xE0) == 0xE0
        }

        // ───────────────────────────── FLAC ─────────────────────────────

        fun embedFlacBytes(
            input: ByteArray,
            meta: AudioTagMetadata,
            coverBytes: ByteArray?,
            lyricsText: String?
        ): ByteArray {
            if (!isFlac(input)) return input
            val keptBlocks = mutableListOf<Pair<Int, ByteArray>>()
            var pos = 4
            var isLast = false
            while (!isLast && pos + 4 <= input.size) {
                val header = input[pos].toInt() and 0xFF
                isLast = (header and 0x80) != 0
                val blockType = header and 0x7F
                val blockLen = ((input[pos + 1].toInt() and 0xFF) shl 16) or
                    ((input[pos + 2].toInt() and 0xFF) shl 8) or
                    (input[pos + 3].toInt() and 0xFF)
                pos += 4
                if (pos + blockLen > input.size) return input
                // Keep STREAMINFO and other metadata; replace VORBIS_COMMENT (4), PICTURE (6), and drop PADDING (1)
                val shouldKeep = when (blockType) {
                    4 -> false
                    1 -> false
                    6 -> coverBytes == null
                    else -> true
                }
                if (shouldKeep) {
                    keptBlocks.add(blockType to input.copyOfRange(pos, pos + blockLen))
                }
                pos += blockLen
            }
            if (!isLast) return input

            // Append new Vorbis Comment block (type 4)
            keptBlocks.add(4 to buildVorbisCommentBlock(meta, lyricsText))

            // Append new Picture block (type 6) if cover bytes are valid
            if (coverBytes != null) {
                val info = detectImageInfo(coverBytes)
                if (info != null) {
                    keptBlocks.add(6 to buildFlacPictureBlock(coverBytes, info))
                }
            }

            val out = ByteArrayOutputStream(input.size + (coverBytes?.size ?: 0) + 1024)
            out.write(byteArrayOf('f'.code.toByte(), 'L'.code.toByte(), 'a'.code.toByte(), 'C'.code.toByte()))
            keptBlocks.forEachIndexed { idx, (type, body) ->
                val lastBit = if (idx == keptBlocks.lastIndex) 0x80 else 0x00
                out.write(lastBit or (type and 0x7F))
                out.write((body.size ushr 16) and 0xFF)
                out.write((body.size ushr 8) and 0xFF)
                out.write(body.size and 0xFF)
                out.write(body)
            }
            out.write(input, pos, input.size - pos)
            return out.toByteArray()
        }

        private fun buildVorbisCommentBlock(meta: AudioTagMetadata, lyricsText: String?): ByteArray {
            val comments = mutableListOf<String>()
            fun add(key: String, value: String?) {
                val clean = value?.trim()
                if (!clean.isNullOrBlank()) comments.add("$key=$clean")
            }
            add("TITLE", meta.title)
            add("ARTIST", meta.artist)
            add("ALBUM", meta.album)
            add("ALBUMARTIST", meta.albumArtist.ifBlank { meta.artist })
            add("GENRE", meta.genre)
            if (meta.year > 0) add("DATE", meta.year.toString())
            if (meta.trackNumber > 0) add("TRACKNUMBER", meta.trackNumber.toString())
            if (meta.discNumber > 0) add("DISCNUMBER", meta.discNumber.toString())
            add("ISRC", meta.isrc)
            add("LYRICS", lyricsText)

            val vendor = "Nivak".toByteArray(Charsets.UTF_8)
            val out = ByteArrayOutputStream()
            writeIntLE(out, vendor.size)
            out.write(vendor)
            writeIntLE(out, comments.size)
            comments.forEach { c ->
                val b = c.toByteArray(Charsets.UTF_8)
                writeIntLE(out, b.size)
                out.write(b)
            }
            return out.toByteArray()
        }

        private fun buildFlacPictureBlock(imageBytes: ByteArray, info: ImageInfo): ByteArray {
            val mime = info.mime.toByteArray(Charsets.ISO_8859_1)
            val desc = "Cover".toByteArray(Charsets.UTF_8)
            val out = ByteArrayOutputStream(32 + mime.size + desc.size + imageBytes.size)
            writeIntBE(out, 3) // Picture type: Cover (front)
            writeIntBE(out, mime.size)
            out.write(mime)
            writeIntBE(out, desc.size)
            out.write(desc)
            writeIntBE(out, info.width)
            writeIntBE(out, info.height)
            writeIntBE(out, 0) // Color depth
            writeIntBE(out, 0) // Indexed colors
            writeIntBE(out, imageBytes.size)
            out.write(imageBytes)
            return out.toByteArray()
        }

        // ───────────────────────────── MP3 (ID3v2.3) ─────────────────────────────

        fun embedMp3Bytes(
            input: ByteArray,
            meta: AudioTagMetadata,
            coverBytes: ByteArray?,
            lyricsText: String?
        ): ByteArray {
            val audioOffset = stripExistingId3v2Offset(input)
            val frames = ByteArrayOutputStream()

            fun addTextFrame(id: String, value: String?) {
                val clean = value?.trim()
                if (clean.isNullOrBlank()) return
                val payload = encodeUtf16LeWithBom(clean)
                val body = ByteArrayOutputStream(1 + payload.size)
                body.write(0x01) // UTF-16 with BOM
                body.write(payload)
                writeId3v23Frame(frames, id, body.toByteArray())
            }

            addTextFrame("TIT2", meta.title)
            addTextFrame("TPE1", meta.artist)
            addTextFrame("TALB", meta.album)
            addTextFrame("TPE2", meta.albumArtist.ifBlank { meta.artist })
            addTextFrame("TCON", meta.genre)
            if (meta.year > 0) addTextFrame("TYER", meta.year.toString())
            if (meta.trackNumber > 0) addTextFrame("TRCK", meta.trackNumber.toString())
            if (meta.discNumber > 0) addTextFrame("TPOS", meta.discNumber.toString())
            addTextFrame("TSRC", meta.isrc)

            if (!lyricsText.isNullOrBlank()) {
                val lyrBytes = encodeUtf16LeWithBom(lyricsText)
                val body = ByteArrayOutputStream(8 + lyrBytes.size)
                body.write(0x01) // UTF-16 with BOM
                body.write("eng".toByteArray(Charsets.ISO_8859_1))
                body.write(byteArrayOf(0xFF.toByte(), 0xFE.toByte(), 0x00, 0x00)) // empty UTF-16 descriptor + null
                body.write(lyrBytes)
                writeId3v23Frame(frames, "USLT", body.toByteArray())
            }

            if (coverBytes != null) {
                val info = detectImageInfo(coverBytes)
                if (info != null) {
                    val mimeBytes = info.mime.toByteArray(Charsets.ISO_8859_1)
                    val body = ByteArrayOutputStream(4 + mimeBytes.size + coverBytes.size)
                    body.write(0x00) // ISO-8859-1 for MIME/description
                    body.write(mimeBytes)
                    body.write(0x00) // null-terminated MIME
                    body.write(0x03) // Front cover
                    body.write(0x00) // empty description null-terminated
                    body.write(coverBytes)
                    writeId3v23Frame(frames, "APIC", body.toByteArray())
                }
            }

            val frameBytes = frames.toByteArray()
            val out = ByteArrayOutputStream(10 + frameBytes.size + (input.size - audioOffset))
            out.write("ID3".toByteArray(Charsets.ISO_8859_1))
            out.write(0x03) // v2.3
            out.write(0x00) // minor 0
            out.write(0x00) // flags
            out.write(encodeSynchsafe(frameBytes.size))
            out.write(frameBytes)
            out.write(input, audioOffset, input.size - audioOffset)
            return out.toByteArray()
        }

        private fun stripExistingId3v2Offset(bytes: ByteArray): Int {
            if (bytes.size < 10) return 0
            if (bytes[0] != 'I'.code.toByte() || bytes[1] != 'D'.code.toByte() || bytes[2] != '3'.code.toByte()) {
                return 0
            }
            val flags = bytes[5].toInt() and 0xFF
            val size = ((bytes[6].toInt() and 0x7F) shl 21) or
                ((bytes[7].toInt() and 0x7F) shl 14) or
                ((bytes[8].toInt() and 0x7F) shl 7) or
                (bytes[9].toInt() and 0x7F)
            val footer = if ((flags and 0x10) != 0) 10 else 0
            val total = 10 + size + footer
            return if (total in 10..bytes.size) total else 0
        }

        private fun writeId3v23Frame(out: ByteArrayOutputStream, id: String, body: ByteArray) {
            out.write(id.toByteArray(Charsets.ISO_8859_1), 0, 4)
            writeIntBE(out, body.size)
            out.write(0x00)
            out.write(0x00)
            out.write(body)
        }

        private fun encodeUtf16LeWithBom(text: String): ByteArray {
            val content = text.toByteArray(Charsets.UTF_16LE)
            val out = ByteArray(2 + content.size)
            out[0] = 0xFF.toByte()
            out[1] = 0xFE.toByte()
            System.arraycopy(content, 0, out, 2, content.size)
            return out
        }

        private fun encodeSynchsafe(value: Int): ByteArray = byteArrayOf(
            ((value ushr 21) and 0x7F).toByte(),
            ((value ushr 14) and 0x7F).toByte(),
            ((value ushr 7) and 0x7F).toByte(),
            (value and 0x7F).toByte()
        )

        // ───────────────────────────── M4A / MP4 / ALAC ─────────────────────────────

        fun embedM4aBytes(
            input: ByteArray,
            meta: AudioTagMetadata,
            coverBytes: ByteArray?,
            lyricsText: String?
        ): ByteArray {
            if (!isMp4(input)) return input
            val topBoxes = parseMp4Boxes(input, 0, input.size) ?: return input
            val moovBox = topBoxes.firstOrNull { it.type == "moov" } ?: return input
            val mdatBox = topBoxes.firstOrNull { it.type == "mdat" }
            if (moovBox.usesExtendedSize) return input

            val oldMoov = input.copyOfRange(moovBox.start, moovBox.end)
            val moovChildren = parseMp4Boxes(oldMoov, 8, oldMoov.size) ?: return input

            val newIlstItems = buildM4aIlstAtoms(meta, coverBytes, lyricsText)
            if (newIlstItems.isEmpty()) return input
            val newKeys = newIlstItems.map { it.first }.toSet()

            val existingUdta = moovChildren.firstOrNull { it.type == "udta" }
            val updatedUdtaBytes = if (existingUdta != null) {
                val udtaPayloadStart = existingUdta.start + 8
                val udtaChildren = parseMp4Boxes(oldMoov, udtaPayloadStart, existingUdta.end) ?: return input
                val existingMeta = udtaChildren.firstOrNull { it.type == "meta" }
                val updatedMetaBytes = if (existingMeta != null) {
                    // `meta` is a FullBox: 8 byte header + 4 byte version/flags
                    if (existingMeta.end - existingMeta.start < 12) return input
                    val metaChildren = parseMp4Boxes(oldMoov, existingMeta.start + 12, existingMeta.end) ?: return input
                    val existingIlst = metaChildren.firstOrNull { it.type == "ilst" }
                    val preservedIlst = if (existingIlst != null) {
                        val ic = parseMp4Boxes(oldMoov, existingIlst.start + 8, existingIlst.end) ?: return input
                        ic.filter { it.type !in newKeys }.map { oldMoov.copyOfRange(it.start, it.end) }
                    } else emptyList()
                    val ilstBytes = wrapBox("ilst", concatAll(preservedIlst + newIlstItems.map { it.second }))
                    val otherMeta = metaChildren.filter { it.type != "ilst" }.map { oldMoov.copyOfRange(it.start, it.end) }
                    wrapFullBox("meta", ByteArray(4), concatAll(otherMeta + listOf(ilstBytes)))
                } else {
                    val ilstBytes = wrapBox("ilst", concatAll(newIlstItems.map { it.second }))
                    val otherMeta = udtaChildren.map { oldMoov.copyOfRange(it.start, it.end) }
                    val metaBox = wrapFullBox("meta", ByteArray(4), ilstBytes)
                    return rebuildMoovAndPatch(
                        input, moovBox, mdatBox, moovChildren,
                        wrapBox("udta", concatAll(otherMeta + listOf(metaBox)))
                    )
                }
                val otherUdta = udtaChildren.filter { it.type != "meta" }.map { oldMoov.copyOfRange(it.start, it.end) }
                wrapBox("udta", concatAll(otherUdta + listOf(updatedMetaBytes)))
            } else {
                val ilstBytes = wrapBox("ilst", concatAll(newIlstItems.map { it.second }))
                val metaBox = wrapFullBox("meta", ByteArray(4), ilstBytes)
                wrapBox("udta", metaBox)
            }

            return rebuildMoovAndPatch(input, moovBox, mdatBox, moovChildren, updatedUdtaBytes)
        }

        private fun rebuildMoovAndPatch(
            input: ByteArray,
            moovBox: Mp4Box,
            mdatBox: Mp4Box?,
            moovChildren: List<Mp4Box>,
            updatedUdtaBytes: ByteArray
        ): ByteArray {
            val oldMoov = input.copyOfRange(moovBox.start, moovBox.end)
            val moovParts = moovChildren.filter { it.type != "udta" }.map { oldMoov.copyOfRange(it.start, it.end) } + listOf(updatedUdtaBytes)
            val newMoov = wrapBox("moov", concatAll(moovParts))
            val delta = newMoov.size - (moovBox.end - moovBox.start)

            if (delta != 0 && mdatBox != null && moovBox.start < mdatBox.start) {
                patchChunkOffsets(newMoov, 8, newMoov.size, delta.toLong())
            }

            val out = ByteArrayOutputStream(input.size + delta.coerceAtLeast(0))
            out.write(input, 0, moovBox.start)
            out.write(newMoov)
            out.write(input, moovBox.end, input.size - moovBox.end)
            return out.toByteArray()
        }

        private fun buildM4aIlstAtoms(
            meta: AudioTagMetadata,
            coverBytes: ByteArray?,
            lyricsText: String?
        ): List<Pair<String, ByteArray>> {
            val items = mutableListOf<Pair<String, ByteArray>>()
            fun addUtf8(atomType: String, value: String?) {
                val clean = value?.trim()
                if (clean.isNullOrBlank()) return
                val dataBox = wrapItunesDataBox(typeFlag = 1, payload = clean.toByteArray(Charsets.UTF_8))
                items.add(atomType to wrapBox(atomType, dataBox))
            }
            addUtf8("\u00A9nam", meta.title)
            addUtf8("\u00A9ART", meta.artist)
            addUtf8("\u00A9alb", meta.album)
            addUtf8("aART", meta.albumArtist.ifBlank { meta.artist })
            addUtf8("\u00A9gen", meta.genre)
            if (meta.year > 0) addUtf8("\u00A9day", meta.year.toString())
            addUtf8("\u00A9lyr", lyricsText)

            if (meta.trackNumber > 0) {
                val p = ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN)
                    .putShort(0).putShort(meta.trackNumber.toShort()).putShort(0).putShort(0).array()
                items.add("trkn" to wrapBox("trkn", wrapItunesDataBox(typeFlag = 0, payload = p)))
            }
            if (meta.discNumber > 0) {
                val p = ByteBuffer.allocate(6).order(ByteOrder.BIG_ENDIAN)
                    .putShort(0).putShort(meta.discNumber.toShort()).putShort(0).array()
                items.add("disk" to wrapBox("disk", wrapItunesDataBox(typeFlag = 0, payload = p)))
            }
            if (coverBytes != null) {
                val info = detectImageInfo(coverBytes)
                if (info != null && (info.mime == "image/jpeg" || info.mime == "image/png")) {
                    val flag = if (info.isPng) 14 else 13
                    items.add("covr" to wrapBox("covr", wrapItunesDataBox(typeFlag = flag, payload = coverBytes)))
                }
            }
            return items
        }

        private fun wrapItunesDataBox(typeFlag: Int, payload: ByteArray): ByteArray {
            val header = ByteArrayOutputStream(8 + payload.size)
            writeIntBE(header, typeFlag)
            writeIntBE(header, 0) // locale
            header.write(payload)
            return wrapBox("data", header.toByteArray())
        }

        private fun patchChunkOffsets(buf: ByteArray, start: Int, end: Int, delta: Long) {
            var pos = start
            while (pos + 8 <= end) {
                val rawSize = readIntBE(buf, pos).toLong() and 0xFFFFFFFFL
                val type = String(buf, pos + 4, 4, Charsets.ISO_8859_1)
                val boxSize = if (rawSize == 0L) (end - pos).toLong() else rawSize
                if (boxSize < 8L || pos + boxSize > end) return
                val boxEnd = (pos + boxSize).toInt()
                when (type) {
                    "trak", "mdia", "minf", "stbl", "edts", "dinf" -> {
                        patchChunkOffsets(buf, pos + 8, boxEnd, delta)
                    }
                    "stco" -> {
                        if (pos + 16 <= boxEnd) {
                            val count = readIntBE(buf, pos + 12)
                            var p = pos + 16
                            for (i in 0 until count) {
                                if (p + 4 > boxEnd) break
                                val oldOff = readIntBE(buf, p).toLong() and 0xFFFFFFFFL
                                writeIntBEAt(buf, p, (oldOff + delta).toInt())
                                p += 4
                            }
                        }
                    }
                    "co64" -> {
                        if (pos + 16 <= boxEnd) {
                            val count = readIntBE(buf, pos + 12)
                            var p = pos + 16
                            for (i in 0 until count) {
                                if (p + 8 > boxEnd) break
                                val oldOff = ByteBuffer.wrap(buf, p, 8).order(ByteOrder.BIG_ENDIAN).long
                                ByteBuffer.wrap(buf, p, 8).order(ByteOrder.BIG_ENDIAN).putLong(oldOff + delta)
                                p += 8
                            }
                        }
                    }
                }
                pos = boxEnd
            }
        }

        private data class Mp4Box(val type: String, val start: Int, val end: Int, val usesExtendedSize: Boolean)

        private fun parseMp4Boxes(buf: ByteArray, start: Int, end: Int): List<Mp4Box>? {
            val out = mutableListOf<Mp4Box>()
            var pos = start
            while (pos + 8 <= end) {
                val rawSize = readIntBE(buf, pos).toLong() and 0xFFFFFFFFL
                val type = String(buf, pos + 4, 4, Charsets.ISO_8859_1)
                val (size, extended) = when (rawSize) {
                    0L -> (end - pos).toLong() to false
                    1L -> {
                        if (pos + 16 > end) return null
                        ByteBuffer.wrap(buf, pos + 8, 8).order(ByteOrder.BIG_ENDIAN).long to true
                    }
                    else -> rawSize to false
                }
                if (size < 8L || pos + size > end) return null
                val boxEnd = (pos + size).toInt()
                out.add(Mp4Box(type, pos, boxEnd, extended))
                pos = boxEnd
            }
            return out
        }

        private fun wrapBox(type: String, payload: ByteArray): ByteArray {
            val out = ByteArrayOutputStream(8 + payload.size)
            writeIntBE(out, 8 + payload.size)
            out.write(type.toByteArray(Charsets.ISO_8859_1), 0, 4)
            out.write(payload)
            return out.toByteArray()
        }

        private fun wrapFullBox(type: String, versionAndFlags: ByteArray, payload: ByteArray): ByteArray {
            val out = ByteArrayOutputStream(12 + payload.size)
            writeIntBE(out, 12 + payload.size)
            out.write(type.toByteArray(Charsets.ISO_8859_1), 0, 4)
            out.write(versionAndFlags, 0, 4)
            out.write(payload)
            return out.toByteArray()
        }

        private fun concatAll(parts: List<ByteArray>): ByteArray {
            val total = parts.sumOf { it.size }
            val out = ByteArrayOutputStream(total)
            parts.forEach { out.write(it) }
            return out.toByteArray()
        }

        private fun readIntBE(buf: ByteArray, offset: Int): Int =
            ((buf[offset].toInt() and 0xFF) shl 24) or
                ((buf[offset + 1].toInt() and 0xFF) shl 16) or
                ((buf[offset + 2].toInt() and 0xFF) shl 8) or
                (buf[offset + 3].toInt() and 0xFF)

        private fun writeIntBE(out: ByteArrayOutputStream, value: Int) {
            out.write((value ushr 24) and 0xFF)
            out.write((value ushr 16) and 0xFF)
            out.write((value ushr 8) and 0xFF)
            out.write(value and 0xFF)
        }

        private fun writeIntBEAt(buf: ByteArray, offset: Int, value: Int) {
            buf[offset] = ((value ushr 24) and 0xFF).toByte()
            buf[offset + 1] = ((value ushr 16) and 0xFF).toByte()
            buf[offset + 2] = ((value ushr 8) and 0xFF).toByte()
            buf[offset + 3] = (value and 0xFF).toByte()
        }

        private fun writeIntLE(out: ByteArrayOutputStream, value: Int) {
            out.write(value and 0xFF)
            out.write((value ushr 8) and 0xFF)
            out.write((value ushr 16) and 0xFF)
            out.write((value ushr 24) and 0xFF)
        }
    }
}
