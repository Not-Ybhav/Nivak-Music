package com.nivak.player.data.streaming

import com.nivak.player.domain.model.Song
import kotlin.math.abs

data class TelegramAudioTrack(
    val fileId: String,
    val messageId: Long,
    val title: String,
    val artist: String,
    val fileName: String,
    val mimeType: String,
    val durationSec: Int,
    val fileSizeBytes: Long,
    val channelLabel: String,
    val codec: String,
    val estimatedBitrateKbps: Int,
    val isLossless: Boolean,
    val suspiciousUpsample: Boolean,
    val tdlibFileId: Int? = null,
    val thumbnailUri: String? = null
) {
    fun toSong(streamUri: String): Song {
        val syntheticId = if (tdlibFileId != null && tdlibFileId > 0) {
            -(20_000_000L + tdlibFileId.toLong())
        } else {
            -(10_000_000L + (abs(fileId.hashCode().toLong()) % 900_000_000L))
        }
        return Song(
            id = syntheticId,
            title = title.ifBlank { fileName.substringBeforeLast('.').ifBlank { "Telegram Track" } },
            artist = artist.ifBlank { channelLabel.ifBlank { "Telegram" } },
            album = channelLabel.ifBlank { "Telegram Stream" },
            albumArtist = artist.ifBlank { "Telegram" },
            albumId = -1L,
            genre = "Streaming",
            year = 0,
            trackNumber = 0,
            durationMs = (durationSec.toLong() * 1000L).coerceAtLeast(0L),
            contentUri = streamUri,
            artworkUri = thumbnailUri,
            filePath = streamUri,
            folderPath = "tdlib://$channelLabel",
            folderName = channelLabel.ifBlank { "Telegram" },
            fileSizeBytes = fileSizeBytes,
            dateAddedSec = System.currentTimeMillis() / 1000L,
            codec = codec,
            bitrateKbps = estimatedBitrateKbps,
            sampleRateHz = if (isLossless) 44_100 else 0,
            bitDepth = if (isLossless) 16 else 0,
            isLossless = isLossless
        )
    }

    fun tdlibStreamUri(): String {
        val id = tdlibFileId ?: 0
        return "tdlib://$id?size=$fileSizeBytes"
    }
}

sealed interface TelegramResult<out T> {
    data class Success<T>(val data: T) : TelegramResult<T>
    data class Error(val message: String) : TelegramResult<Nothing>
}

object TelegramValidation {
    private val HEX_32 = Regex("^[0-9a-fA-F]{32}$")
    val AUDIO_EXTENSIONS = setOf("flac", "wav", "alac", "aiff", "aif", "mp3", "m4a", "aac", "ogg", "opus", "wma")
    val LOSSLESS_EXTENSIONS = setOf("flac", "wav", "alac", "aiff", "aif")

    fun validateApiCredentials(apiId: String, apiHash: String): String? {
        val cleanId = apiId.trim()
        val cleanHash = apiHash.trim()
        val idNum = cleanId.toIntOrNull()
        if (idNum == null || idNum <= 0) {
            return "API ID must be a positive number from my.telegram.org."
        }
        if (!HEX_32.matches(cleanHash)) {
            return "API Hash must be a 32-character hexadecimal string."
        }
        return null
    }

    fun isSupportedAudio(fileName: String, mimeType: String, isAudioMessage: Boolean): Boolean {
        if (isAudioMessage) return true
        val mime = mimeType.lowercase()
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return mime.startsWith("audio/") || ext in AUDIO_EXTENSIONS
    }

    fun isLosslessFormat(fileName: String, mimeType: String): Boolean {
        val mime = mimeType.lowercase()
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return ext in LOSSLESS_EXTENSIONS ||
            mime.contains("flac") ||
            mime.contains("wav") ||
            mime.contains("alac") ||
            mime.contains("aiff")
    }

    fun resolveCodecLabel(fileName: String, mimeType: String, isLossless: Boolean): String {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        val mime = mimeType.lowercase()
        return when {
            ext == "flac" || mime.contains("flac") -> "FLAC"
            ext == "alac" || mime.contains("alac") -> "ALAC"
            ext == "wav" || mime.contains("wav") -> "WAV"
            ext == "aiff" || ext == "aif" || mime.contains("aiff") -> "AIFF"
            ext == "opus" || mime.contains("opus") -> "OPUS"
            ext == "ogg" || mime.contains("ogg") -> "OGG"
            ext == "m4a" || ext == "aac" || mime.contains("aac") || mime.contains("mp4") -> "AAC"
            ext == "mp3" || mime.contains("mpeg") -> "MP3"
            isLossless -> "LOSSLESS"
            else -> ext.uppercase().ifBlank { "AUDIO" }
        }
    }
}
