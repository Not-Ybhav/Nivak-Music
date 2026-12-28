package com.nivak.player.data.discord

import android.content.Context
import android.os.Build
import android.util.Base64
import android.webkit.WebSettings
import com.nivak.player.domain.model.AudioPipelineTelemetry
import com.nivak.player.domain.model.AudioQualityMapper
import com.nivak.player.domain.model.Song
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale

data class DiscordUserInfo(
    val id: String,
    val username: String,
    val displayName: String,
    val avatarUrl: String?
)

enum class DiscordOnlineStatus(val wireValue: String, val label: String, val subtitle: String) {
    ONLINE("online", "Online", "Green dot"),
    IDLE("idle", "Idle", "Amber crescent, shown as away"),
    DND("dnd", "Do not disturb", "Red dash. Also suppresses notifications.");

    companion object {
        fun fromWire(value: String): DiscordOnlineStatus =
            entries.firstOrNull { it.wireValue.equals(value, ignoreCase = true) } ?: ONLINE
    }
}

enum class DiscordActivityType(val wireValue: Int, val label: String, val previewPrefix: String) {
    LISTENING(2, "Listening", "LISTENING TO"),
    PLAYING(0, "Playing", "PLAYING"),
    WATCHING(3, "Watching", "WATCHING"),
    COMPETING(5, "Competing", "COMPETING IN");

    companion object {
        fun fromWire(value: Int): DiscordActivityType =
            entries.firstOrNull { it.wireValue == value } ?: LISTENING
    }
}

object DiscordConstants {
    const val APPLICATION_ID = "1543679166967193620"
    const val PROJECT_URL = "https://github.com/Not-Ybhav/Nivak-Music"
    const val DEFAULT_ACTIVITY_NAME = "Music"
    const val APP_NAME_FALLBACK = "Nivak"
    const val DEFAULT_BUTTON_1 = "Listen on YouTube Music"
    const val DEFAULT_BUTTON_2 = "Visit Nivak"
    const val PREVIEW_DEFAULT_VIDEO_ID = "dfWBmrc3ZQQ"
    const val PREVIEW_DEFAULT_TITLE = "Best Friend"
    const val PREVIEW_DEFAULT_ARTIST = "Arpit Bala"
    const val PREVIEW_DEFAULT_ALBUM = "Best Friend"
    const val PREVIEW_DEFAULT_ARTWORK_URL = "https://i.ytimg.com/vi/dfWBmrc3ZQQ/hqdefault.jpg"
    const val PREVIEW_DEFAULT_DURATION_MS = 188_000L
    const val PREVIEW_DEFAULT_POSITION_MS = 24_000L
    const val BUTTON_LABEL_MAX_CODEPOINTS = 32
    const val TEXT_LIMIT = 128

    fun previewDefaultSong(): Song = Song(
        id = -999999L,
        title = PREVIEW_DEFAULT_TITLE,
        artist = PREVIEW_DEFAULT_ARTIST,
        album = PREVIEW_DEFAULT_ALBUM,
        albumArtist = PREVIEW_DEFAULT_ARTIST,
        albumId = -999999L,
        genre = "",
        year = 0,
        trackNumber = 1,
        durationMs = PREVIEW_DEFAULT_DURATION_MS,
        contentUri = "ytmusic://$PREVIEW_DEFAULT_VIDEO_ID",
        artworkUri = PREVIEW_DEFAULT_ARTWORK_URL,
        filePath = "ytmusic://$PREVIEW_DEFAULT_VIDEO_ID",
        folderPath = "",
        folderName = "",
        fileSizeBytes = 0L,
        dateAddedSec = 0L,
        codec = "OPUS",
        bitrateKbps = 128,
        sampleRateHz = 48_000,
        bitDepth = 0,
        isLossless = false
    )

    fun extractVideoId(song: Song): String? {
        val candidates = listOf(song.contentUri, song.filePath)
        for (raw in candidates) {
            val cleaned = raw
                .removePrefix("ytmusic://")
                .removePrefix("yt://")
                .substringAfter("ytmusic/", raw.removePrefix("ytmusic://"))
                .trim()
            if (YT_VID_REGEX.matches(cleaned)) return cleaned
        }
        return null
    }

    fun watchUrl(song: Song): String {
        val vid = extractVideoId(song)
        return if (vid != null) {
            "https://music.youtube.com/watch?v=$vid"
        } else {
            val q = runCatching {
                URLEncoder.encode("${song.title} ${song.artist}".trim(), "UTF-8")
            }.getOrDefault("")
            "https://music.youtube.com/search?q=$q"
        }
    }

    fun resolveVariables(template: String, song: Song): String {
        val albumName = song.album.takeIf { it.isNotBlank() && it != "Unknown Album" }.orEmpty()
        return template
            .replace("{song_name}", song.title)
            .replace("{artist_name}", song.artist)
            .replace("{album_name}", albumName)
    }

    fun formatButtonLabel(template: String, fallback: String, song: Song): String {
        val resolved = resolveVariables(template.ifBlank { fallback }, song).trim()
        if (resolved.isEmpty()) return fallback
        if (resolved.codePointCount(0, resolved.length) <= BUTTON_LABEL_MAX_CODEPOINTS) return resolved
        val end = resolved.offsetByCodePoints(0, BUTTON_LABEL_MAX_CODEPOINTS - 1)
        return resolved.substring(0, end).trimEnd() + "…"
    }

    private val YT_VID_REGEX = Regex("^[A-Za-z0-9_-]{11}$")
}

internal object DiscordSuperProperties {
    private const val CLIENT_BUILD_NUMBER = 352675
    const val OS = "Android"
    const val BROWSER = "Android Chrome"

    private const val FALLBACK_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8; Build/UP1A.231005.007) " +
            "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/129.0.0.0 Mobile Safari/537.36"

    private val WEBVIEW_VERSION_TOKEN = Regex("""Version/\d+(\.\d+)*\s*""")

    fun browserUserAgent(platformUserAgent: String?): String {
        val stripped = platformUserAgent
            ?.replace("; wv", "")
            ?.replace(WEBVIEW_VERSION_TOKEN, "")
            ?.replace("  ", " ")
            ?.trim()
        return stripped?.takeIf { it.contains("Chrome/") } ?: FALLBACK_USER_AGENT
    }

    fun resolveUserAgent(context: Context): String =
        browserUserAgent(runCatching { WebSettings.getDefaultUserAgent(context.applicationContext) }.getOrNull())

    fun buildBase64(userAgent: String): String {
        val chromeVersion = Regex("""Chrome/([\d.]+)""").find(userAgent)?.groupValues?.get(1).orEmpty()
        val obj = JSONObject().apply {
            put("os", OS)
            put("browser", BROWSER)
            put("device", "")
            put("system_locale", Locale.getDefault().toLanguageTag())
            put("browser_user_agent", userAgent)
            put("browser_version", chromeVersion)
            put("os_version", Build.VERSION.RELEASE)
            put("referrer", "")
            put("referring_domain", "")
            put("release_channel", "stable")
            put("client_build_number", CLIENT_BUILD_NUMBER)
            put("client_event_source", JSONObject.NULL)
        }
        return Base64.encodeToString(obj.toString().toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
    }
}

/**
 * Formats measured decoder/pipeline specs for Discord's third info line when `Show audio quality` is ON.
 * Shows full lossless / hi-res specs (e.g. `Hi-Res Lossless · 24-bit · FLAC · 96 kHz · Stereo`)
 * AND lossy stream details (e.g. `128 kbps · OPUS · 48 kHz`) cleanly whenever metadata is present.
 */
fun discordAudioQualityLine(song: Song?, telemetry: AudioPipelineTelemetry?): String? {
    val codecRaw = telemetry?.inputMimeType?.takeIf { it.isNotBlank() } ?: song?.codec.orEmpty()
    val normCodec = AudioQualityMapper.normalizeCodec(codecRaw)
    val sampleRateHz = telemetry?.inputSampleRateHz?.takeIf { it > 0 } ?: song?.sampleRateHz ?: 0
    val bitDepth = telemetry?.inputBitDepth?.takeIf { it > 0 } ?: song?.bitDepth ?: 0
    val bitrateKbps = telemetry?.inputBitrateBps?.takeIf { it > 0 }?.div(1000) ?: song?.bitrateKbps ?: 0
    val channels = telemetry?.inputChannelCount ?: 0

    val mapped = AudioQualityMapper.map(normCodec, bitrateKbps, sampleRateHz, bitDepth)
    val isLossless = mapped.isLossless || song?.isLossless == true
    val isHiRes = isLossless && (bitDepth >= 24 || sampleRateHz > 48_000)

    if (normCodec == "AUDIO" && bitrateKbps <= 0 && sampleRateHz <= 0 && bitDepth <= 0) {
        return null
    }

    val tier = when {
        isHiRes -> "Hi-Res Lossless"
        isLossless -> "Lossless"
        bitrateKbps >= 256 -> "High"
        else -> null
    }

    val parts = buildList {
        tier?.let(::add)
        if (isLossless && bitDepth > 0) add("$bitDepth-bit")
        if (normCodec != "AUDIO") add(normCodec)
        if (bitrateKbps > 0) add("$bitrateKbps kbps")
        if (sampleRateHz > 0) {
            val khz = String.format(Locale.ROOT, "%.1f", sampleRateHz / 1000f).removeSuffix(".0")
            add("$khz kHz")
        }
        if (channels == 1) add("Mono") else if (channels == 2) add("Stereo") else if (channels > 2) add("$channels ch")
    }
    return parts.joinToString(" · ").take(DiscordConstants.TEXT_LIMIT).trimEnd().takeIf { it.isNotBlank() }
}
