package com.nivak.player.data.addons

import android.util.Base64
import com.nivak.player.domain.model.Song
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

/**
 * Pure-HTTP BitChord addon protocol models.
 *
 * Every addon is an ordinary HTTP(S) server answering:
 *  - `GET {base}/manifest.json` (optional; falls back to probing `/search?q=music`)
 *  - `GET {base}/search?q={query}&title={title}&artist={artist}&quality={quality}`
 *  - `GET {base}/stream/{trackId}?quality={quality}`
 *
 * No JavaScript runtime or native libraries are executed on-device.
 */

enum class AddonHealthStatus {
    UNKNOWN,
    ONLINE,
    UNREACHABLE,
    ERROR,
    AUTH_REQUIRED
}

data class AddonQualityOption(
    val value: String,
    val label: String
)

data class AddonSettingDefault(
    val key: String,
    val defaultValue: String
)

data class BitChordManifest(
    val id: String = "",
    val name: String = "",
    val version: String = "",
    val resources: List<String> = emptyList(),
    val settings: List<AddonSettingDefault> = emptyList(),
    val qualityOptions: List<AddonQualityOption> = emptyList(),
    val allowDownloads: Boolean = true,
    val checkValidLossless: Boolean = false,
    val requiresBitChordAuth: Boolean = false
) {
    val displayName: String get() = name.ifBlank { id }
    val isPlayable: Boolean
        get() = resources.isEmpty() || resources.any { it.equals("search", ignoreCase = true) }
}

data class BitChordAddon(
    val id: String,
    val name: String,
    val baseUrl: String,
    val version: String = "",
    val enabled: Boolean = true,
    val allowDownloads: Boolean = true,
    val checkValidLossless: Boolean = false,
    val requiresBitChordAuth: Boolean = false,
    val pickedQuality: String? = null,
    val qualityOptions: List<AddonQualityOption> = emptyList(),
    val settingsDefaults: Map<String, String> = emptyMap(),
    val healthStatus: AddonHealthStatus = AddonHealthStatus.UNKNOWN,
    val healthMessage: String = "",
    val lastLatencyMs: Long = 0L,
    val lastCheckedAt: Long = 0L,
    val manifestless: Boolean = false
) {
    val displayName: String get() = name.ifBlank { baseUrl.substringAfter("://").substringBefore("/") }

    val qualitySummary: String
        get() {
            val picked = pickedQuality?.let { p ->
                qualityOptions.firstOrNull { it.value == p }?.label ?: p
            } ?: qualityOptions.firstOrNull()?.label
            return picked?.takeIf { it.isNotBlank() } ?: "Hi-Res Lossless (auto)"
        }
}

data class AddonConnectionResult(
    val isOnline: Boolean,
    val baseUrl: String,
    val manifest: BitChordManifest? = null,
    val usedSearchProbe: Boolean = false,
    val latencyMs: Long = 0L,
    val statusCode: Int = 0,
    val message: String = "",
    val requiresAuth: Boolean = false
)

data class AddonSearchTrack(
    val addonId: String,
    val addonName: String,
    val trackId: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val durationSec: Int = 0,
    val artworkUrl: String? = null,
    val format: String = "",
    val audioQuality: String = "",
    val audioMode: String = "",
    val audioModes: List<String> = emptyList(),
    val isAtmos: Boolean = false,
    val streamUrl: String? = null
) {
    val durationMs: Long get() = durationSec.coerceAtLeast(0) * 1000L

    val isHiRes: Boolean
        get() = HI_RES_REGEX.containsMatchIn("$audioQuality $format")

    val isLossless: Boolean
        get() = isHiRes || LOSSLESS_REGEX.containsMatchIn("$audioQuality $format")

    val qualityBadge: String
        get() = when {
            isAtmos -> "ATMOS"
            isHiRes -> "HI-RES"
            isLossless -> "LOSSLESS"
            format.isNotBlank() -> format.uppercase()
            else -> ""
        }

    companion object {
        private val HI_RES_REGEX = Regex("""hi[-_ ]?res|24[-_ ]?bit|192|96\s*khz""", RegexOption.IGNORE_CASE)
        private val LOSSLESS_REGEX = Regex("""lossless|flac|alac|wav|aiff""", RegexOption.IGNORE_CASE)
    }
}

data class AddonResolvedStream(
    val url: String,
    val addonId: String,
    val addonName: String,
    val trackId: String,
    val format: String = "",
    val qualityLabel: String = "",
    val codec: String = "",
    val container: String = "",
    val transport: String? = null, // "hls", "dash", or null for progressive file
    val mimeType: String = "",
    val sampleRateHz: Int = 0,
    val bitDepth: Int = 0,
    val bitrateKbps: Int = 0,
    val isLossless: Boolean = false,
    val isAtmos: Boolean = false,
    val isEncrypted: Boolean = false,
    val error: String? = null
) {
    val qualitySummary: String
        get() = buildString {
            if (codec.isNotBlank()) append(codec.uppercase())
            else if (format.isNotBlank()) append(format.uppercase())
            if (bitDepth > 0 && sampleRateHz > 0) {
                val khz = sampleRateHz / 1000.0
                val khzStr = if (khz % 1.0 == 0.0) "${khz.toInt()} kHz" else "%.1f kHz".format(khz)
                if (isNotEmpty()) append(" • ")
                append("${bitDepth}-bit / $khzStr")
            } else if (bitrateKbps > 0) {
                if (isNotEmpty()) append(" • ")
                append("$bitrateKbps kbps")
            }
            if (isEmpty() && qualityLabel.isNotBlank()) append(qualityLabel)
        }
}

data class AddonSearchResults(
    val tracks: List<AddonSearchTrack> = emptyList(),
    val errors: List<String> = emptyList()
)

enum class AddonDownloadStatus {
    QUEUED,
    DOWNLOADING,
    COMPLETED,
    FAILED,
    CANCELLED
}

data class AddonDownloadTask(
    val id: String,
    val songKey: String,
    val addonId: String,
    val addonName: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val artworkUrl: String? = null,
    val durationMs: Long = 0L,
    val trackId: String,
    val formatLabel: String = "Best Quality",
    val status: AddonDownloadStatus = AddonDownloadStatus.QUEUED,
    val statusNote: String = "",
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long = 0L,
    val savedLocation: String = "",
    val errorMessage: String? = null
) {
    val progress: Float
        get() = when {
            status == AddonDownloadStatus.COMPLETED -> 1f
            totalBytes > 0L -> (bytesDownloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
            else -> 0f
        }
}

sealed interface AddonResult<out T> {
    data class Success<T>(val data: T) : AddonResult<T>
    data class Error(val message: String, val code: Int = 0) : AddonResult<Nothing>
}

/**
 * Tracks declared stream transport (`dash` / `hls`) by URL so [MusicService] can assign
 * the exact Media3 MIME type even when an addon serves extensionless manifest URLs.
 */
object StreamTransportRegistry {
    private val map = ConcurrentHashMap<String, String>()
    private val headersMap = ConcurrentHashMap<String, Map<String, String>>()

    fun declare(url: String, transport: String?) {
        if (url.isBlank()) return
        if (transport.isNullOrBlank()) map.remove(url) else map[url] = transport.lowercase()
    }

    fun transportFor(url: String): String? = map[url]

    fun declareHeaders(url: String, headers: Map<String, String>) {
        if (url.isBlank()) return
        if (headers.isEmpty()) headersMap.remove(url) else headersMap[url] = headers
    }

    fun headersFor(url: String): Map<String, String> = headersMap[url].orEmpty()
}

/**
 * Encodes/decodes BitChord addon share blobs (`bitchord-addon://...`, base64 `{"url":"..."}`,
 * raw JSON `{"url":"..."}`, or ordinary `http(s)://...` URLs).
 */
object AddonUrlCodec {
    private const val BASE64_CHARS = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/=_-"

    fun resolve(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        return decode(trimmed) ?: trimmed
    }

    fun decode(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        if (trimmed.startsWith("{")) return extractUrlFromJson(trimmed)

        var working = trimmed
        if (working.startsWith("bitchord", ignoreCase = true) && working.contains("://")) {
            working = working.substringAfter("://").substringAfterLast('#')
            if (working.contains('?')) working = working.substringAfter('=')
        }
        working = working.filterNot { it.isWhitespace() }
        if (working.isEmpty() || working.contains("://")) return null
        if (working.length < 8 || working.any { it !in BASE64_CHARS }) return null

        val padded = working + "=".repeat((4 - working.length % 4) % 4)
        val decoded = runCatching {
            Base64.decode(padded, Base64.URL_SAFE or Base64.NO_WRAP)
        }.recoverCatching {
            Base64.decode(padded, Base64.DEFAULT)
        }.getOrNull()?.toString(Charsets.UTF_8)?.trim().orEmpty()

        if (decoded.isEmpty()) return null
        if (decoded.startsWith("{")) return extractUrlFromJson(decoded)
        return decoded.takeIf { it.startsWith("http://", true) || it.startsWith("https://", true) }
    }

    fun normalizeBaseUrl(raw: String): String {
        val resolved = resolve(raw).trim().trimEnd('/')
        if (resolved.isBlank()) return ""
        val withScheme = if (!resolved.startsWith("http://", true) && !resolved.startsWith("https://", true)) {
            "https://$resolved"
        } else resolved
        val withoutQuery = withScheme.substringBefore('#').trimEnd('/')
        val lastSeg = withoutQuery.substringAfterLast('/', "")
        return if (lastSeg.endsWith(".json", true) && withoutQuery.contains("://")) {
            withoutQuery.dropLast(lastSeg.length).trimEnd('/')
        } else withoutQuery
    }

    private fun extractUrlFromJson(text: String): String? {
        val obj = runCatching { JSONObject(text) }.getOrNull() ?: return null
        for (k in listOf("url", "baseUrl")) {
            val v = obj.optString(k).trim()
            if (v.startsWith("http://", true) || v.startsWith("https://", true)) return v
        }
        return null
    }
}

object BitChordParser {
    private val UNSAFE_FILE_CHARS = Regex("""[\\/:*?"<>|]+""")
    private val ATMOS_REGEX = Regex("""atmos|dolby|eac3[_-]?joc|ec-?3""", RegexOption.IGNORE_CASE)
    private val KBPS_REGEX = Regex("""(\d{2,4})\s*kbps""", RegexOption.IGNORE_CASE)
    private val KHZ_REGEX = Regex("""([\d.]+)\s*kHz""", RegexOption.IGNORE_CASE)
    private val BIT_DEPTH_REGEX = Regex("""(\d{1,2})\s*-?\s*bit""", RegexOption.IGNORE_CASE)
    private val AUDIO_CODECS = setOf(
        "flac", "alac", "wav", "aiff", "mp3", "aac", "he-aac", "m4a", "mp4",
        "ogg", "opus", "vorbis", "webm", "eac3-joc", "ec3-joc"
    )
    private val SELF_DESCRIBING = setOf("flac", "wav", "mp3", "aiff")

    const val QUALITY_KEY = "quality"

    fun parseManifest(jsonText: String): BitChordManifest {
        val obj = JSONObject(jsonText)
        val resourcesArr = obj.optJSONArray("resources")
        val resources = if (resourcesArr != null) {
            List(resourcesArr.length()) { resourcesArr.optString(it).trim() }.filter { it.isNotBlank() }
        } else emptyList()

        val settingsArr = obj.optJSONArray("settings")
        val defaults = mutableListOf<AddonSettingDefault>()
        val qualityOpts = mutableListOf<AddonQualityOption>()
        if (settingsArr != null) {
            for (i in 0 until settingsArr.length()) {
                val s = settingsArr.optJSONObject(i) ?: continue
                val key = s.optString("key").trim()
                if (key.isBlank()) continue
                val defVal = s.opt("default")?.takeIf { it != JSONObject.NULL }?.toString()?.trim().orEmpty()
                if (defVal.isNotBlank()) defaults.add(AddonSettingDefault(key, defVal))
                if (key == QUALITY_KEY) {
                    val optsArr = s.optJSONArray("options")
                    if (optsArr != null) {
                        for (j in 0 until optsArr.length()) {
                            val opt = optsArr.optJSONObject(j) ?: continue
                            val v = opt.opt("value")?.takeIf { it != JSONObject.NULL }?.toString()?.trim().orEmpty()
                            if (v.isBlank()) continue
                            val l = opt.opt("label")?.takeIf { it != JSONObject.NULL }?.toString()?.trim().orEmpty().ifBlank { v }
                            if (qualityOpts.none { it.value == v }) {
                                qualityOpts.add(AddonQualityOption(v, l))
                            }
                        }
                    }
                }
            }
        }

        return BitChordManifest(
            id = obj.optString("id").trim(),
            name = obj.optString("name").trim(),
            version = obj.optString("version").trim(),
            resources = resources,
            settings = defaults,
            qualityOptions = if (qualityOpts.size > 1) qualityOpts else emptyList(),
            allowDownloads = parseFlag(obj.opt("allowDownloads")) ?: true,
            checkValidLossless = parseFlag(obj.opt("checkValidLossless")) ?: false,
            requiresBitChordAuth = parseFlag(obj.opt("bitchordAuth")) ?: false
        )
    }

    fun parseSearchResponse(addon: BitChordAddon, jsonText: String): List<AddonSearchTrack> {
        val obj = JSONObject(jsonText)
        val arr = obj.optJSONArray("tracks") ?: JSONArray()
        return buildList {
            for (i in 0 until arr.length()) {
                val t = arr.optJSONObject(i) ?: continue
                val id = t.optString("id").trim()
                val title = t.optString("title").trim()
                if (id.isBlank() || title.isBlank()) continue
                val modesArr = t.optJSONArray("audioModes")
                val modes = if (modesArr != null) {
                    List(modesArr.length()) { modesArr.optString(it) }.filter { it.isNotBlank() }
                } else emptyList()
                val audioQuality = t.optString("audioQuality").trim()
                val audioMode = t.optString("audioMode").trim()
                val format = t.optString("format").trim()
                val atmos = t.optBoolean("atmos", false) ||
                    ATMOS_REGEX.containsMatchIn("$audioQuality $audioMode ${modes.joinToString(" ")} $format")
                val rawArt = t.optString("artworkURL").ifBlank { t.optString("albumArtworkURL") }
                    .trim().takeIf { it.startsWith("http", true) || it.startsWith("//") }
                val art = upgradeArtworkUrl(rawArt) ?: rawArt
                val durDouble = if (t.has("duration") && !t.isNull("duration")) t.optDouble("duration", 0.0) else 0.0
                add(
                    AddonSearchTrack(
                        addonId = addon.id,
                        addonName = addon.displayName,
                        trackId = id,
                        title = title,
                        artist = t.optString("artist").trim().ifBlank { "Unknown Artist" },
                        album = t.optString("album").trim(),
                        durationSec = if (durDouble > 0.0) durDouble.toInt() else 0,
                        artworkUrl = art,
                        format = format,
                        audioQuality = audioQuality,
                        audioMode = audioMode,
                        audioModes = modes,
                        isAtmos = atmos,
                        streamUrl = t.optString("streamURL").trim().takeIf { it.startsWith("http", true) }
                    )
                )
            }
        }
    }

    fun parseStreamResponse(addon: BitChordAddon, trackId: String, jsonText: String): AddonResolvedStream {
        val obj = JSONObject(jsonText)
        val url = obj.optString("url").trim()
        val format = obj.optString("format").trim()
        val quality = obj.optString("quality").trim()
        val streamQuality = obj.optString("streamQuality").trim()
        val audioQuality = obj.optString("audioQuality").trim()
        val qualityText = "$quality $streamQuality $audioQuality $format"
        val statedCodec = obj.optString("codec").ifBlank { obj.optString("fileCodec") }.trim().lowercase()
        val statedContainer = obj.optString("container").ifBlank { obj.optString("containerFormat") }.trim().lowercase()
        val manifestRaw = obj.optString("manifest")
            .ifBlank { obj.optString("mediaType") }
            .ifBlank { format }
            .trim().lowercase()
        val transport = when (manifestRaw) {
            "hls", "m3u8", "application/x-mpegurl", "application/vnd.apple.mpegurl" -> "hls"
            "dash", "mpd", "application/dash+xml" -> "dash"
            else -> null
        }
        val mimeType = obj.optString("mimeType").trim()
        val encFlag = obj.opt("encrypted")
        val isEncrypted = when (encFlag) {
            is Boolean -> encFlag
            is String -> encFlag.isNotBlank() && !encFlag.equals("false", true) && !encFlag.equals("none", true)
            else -> false
        }

        val srRaw = if (obj.has("sampleRate") && !obj.isNull("sampleRate")) obj.optDouble("sampleRate", 0.0) else 0.0
        val sampleRateHz = when {
            srRaw > 0.0 -> if (srRaw < 1000.0) (srRaw * 1000.0).toInt() else srRaw.toInt()
            else -> KHZ_REGEX.find(qualityText)?.groupValues?.get(1)?.toDoubleOrNull()?.let { (it * 1000.0).toInt() } ?: 0
        }

        val bdRaw = if (obj.has("bitDepth") && !obj.isNull("bitDepth")) obj.optDouble("bitDepth", 0.0) else 0.0
        val bitDepth = when {
            bdRaw > 0.0 -> bdRaw.toInt()
            else -> BIT_DEPTH_REGEX.find(qualityText)?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it in 8..32 } ?: 0
        }

        val brRaw = if (obj.has("bitrate") && !obj.isNull("bitrate")) obj.optDouble("bitrate", 0.0) else 0.0
        val kbps = when {
            brRaw > 0.0 -> if (brRaw > 3_000.0) (brRaw / 1000.0).toInt() else brRaw.toInt()
            else -> KBPS_REGEX.find(qualityText)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        }

        val audioMode = obj.optString("audioMode")
        val modesArr = obj.optJSONArray("audioModes")
        val modesStr = if (modesArr != null) {
            (0 until modesArr.length()).joinToString(" ") { modesArr.optString(it) }
        } else ""
        val isAtmos = ATMOS_REGEX.containsMatchIn("$qualityText $audioMode $modesStr $statedCodec")

        val codec = statedCodec.takeIf { it in AUDIO_CODECS }
            ?: statedContainer.takeIf { it in SELF_DESCRIBING }
            ?: mimeType.substringAfterLast('/').substringBefore(';').trim().lowercase().takeIf { it in AUDIO_CODECS }
            ?: when {
                isAtmos -> "eac3-joc"
                qualityText.contains("lossless", true) || qualityText.contains("flac", true) -> "flac"
                else -> url.substringBefore('?').substringAfterLast('.').lowercase().takeIf { it in AUDIO_CODECS }.orEmpty()
            }

        val isLossless = codec in setOf("flac", "alac", "wav", "aiff") ||
            qualityText.contains("lossless", true) || qualityText.contains("hi-res", true) || qualityText.contains("hires", true)

        return AddonResolvedStream(
            url = url,
            addonId = addon.id,
            addonName = addon.displayName,
            trackId = trackId,
            format = format,
            qualityLabel = quality.ifBlank { streamQuality }.ifBlank { audioQuality },
            codec = codec,
            container = statedContainer,
            transport = transport,
            mimeType = mimeType,
            sampleRateHz = sampleRateHz,
            bitDepth = bitDepth,
            bitrateKbps = kbps,
            isLossless = isLossless,
            isAtmos = isAtmos,
            isEncrypted = isEncrypted,
            error = obj.optString("error").trim().takeIf { it.isNotBlank() && !it.equals("null", true) }
        )
    }

    fun parseFlag(el: Any?): Boolean? = when (el) {
        null, JSONObject.NULL -> null
        is Boolean -> el
        is Number -> el.toDouble() != 0.0
        is String -> when (el.trim().lowercase()) {
            "1", "true", "yes", "on" -> true
            "0", "false", "no", "off" -> false
            else -> el.trim().toDoubleOrNull()?.let { it != 0.0 }
        }
        else -> null
    }

    fun sanitizeFileSegment(raw: String, fallback: String): String {
        val cleaned = UNSAFE_FILE_CHARS.replace(raw.trim(), "_")
            .replace(Regex("""\s+"""), " ")
            .trim('.', ' ', '_')
            .take(80)
        return cleaned.ifBlank { fallback }
    }

    fun mimeTypeForExtension(ext: String): String = when (ext.lowercase().trimStart('.')) {
        "flac" -> "audio/flac"
        "mp3" -> "audio/mpeg"
        "m4a", "alac" -> "audio/mp4"
        "aac" -> "audio/aac"
        "opus" -> "audio/opus"
        "ogg", "oga" -> "audio/ogg"
        "wav" -> "audio/wav"
        "aiff", "aif" -> "audio/aiff"
        else -> "application/octet-stream"
    }

    fun extensionForStream(stream: AddonResolvedStream): String {
        val c = stream.codec.lowercase()
        val ctr = stream.container.lowercase()
        val urlExt = stream.url.substringBefore('?').substringAfterLast('.').lowercase()
        return when {
            c == "flac" || ctr == "flac" || urlExt == "flac" -> "flac"
            c == "alac" || ctr == "alac" -> "m4a"
            c == "wav" || ctr == "wav" || urlExt == "wav" -> "wav"
            c == "aiff" || ctr == "aiff" -> "aiff"
            c == "mp3" || ctr == "mp3" || urlExt == "mp3" -> "mp3"
            c == "opus" || urlExt == "opus" -> "opus"
            c == "ogg" || c == "vorbis" || urlExt == "ogg" -> "ogg"
            c in setOf("aac", "he-aac", "m4a", "mp4") || urlExt in setOf("m4a", "mp4", "aac") -> "m4a"
            stream.isLossless -> "flac"
            else -> "m4a"
        }
    }

    /** Upgrades thumbnail/cover URLs from Googleusercontent, mzstatic, or YouTube CDNs to max resolution. */
    fun upgradeArtworkUrl(rawUrl: String?): String? {
        if (rawUrl.isNullOrBlank()) return null
        var url = rawUrl.trim()
        if (url.startsWith("//")) url = "https:$url"
        if (!url.startsWith("http")) return null
        if (url.contains("googleusercontent.com", true) || url.contains("ggpht.com", true)) {
            url = url
                .replace(Regex("""=w\d+-h\d+[^/?&]*"""), "=w1200-h1200-l95-rj")
                .replace(Regex("""=s\d+[^/?&]*"""), "=s1200")
                .replace(Regex("""/s\d+-c"""), "/s1200-c")
                .replace(Regex("""=w\d+$"""), "=w1200-h1200-l95-rj")
            if (!url.contains("=w1200") && !url.contains("=s1200") && !url.contains("/s1200-c") && !url.contains("=s0")) {
                if (url.contains("=")) url = "${url.substringBefore('=')}=w1200-h1200-l95-rj"
            }
            return url
        }
        if (url.contains("mzstatic.com", true)) {
            return url.replace(Regex("""(?<=/)\d+x\d+bb"""), "1200x1200bb")
        }
        if (url.contains("ytimg.com", true)) {
            // Preserve signed sqp/rs URLs untouched so filename changes never trigger HTTP 404
            if (url.contains("sqp=", true) || url.contains("&rs=", true)) return url
            return url
                .replace("/default.jpg", "/sddefault.jpg")
                .replace("/mqdefault.jpg", "/sddefault.jpg")
                .replace("/hqdefault.jpg", "/sddefault.jpg")
        }
        return url
    }

    /** Encodes a remote BitChord addon song reference into `Song.folderPath` for player download button lookup. */
    fun encodeSongRef(addonId: String, trackId: String): String = "bitchord://$addonId/$trackId"

    /** Decodes `(addonId, trackId)` from `Song.folderPath`, or null if the song is not a BitChord addon stream. */
    fun decodeSongRef(folderPath: String): Pair<String, String>? {
        if (!folderPath.startsWith("bitchord://")) return null
        val rest = folderPath.removePrefix("bitchord://")
        val sep = rest.indexOf('/')
        if (sep <= 0 || sep >= rest.lastIndex) return null
        return rest.substring(0, sep) to rest.substring(sep + 1)
    }

    fun toStreamSong(track: AddonSearchTrack, stream: AddonResolvedStream): Song {
        val stableId = -((abs("${stream.addonId}:${stream.trackId}".hashCode().toLong()) % 900_000_000L) + 10_000L)
        StreamTransportRegistry.declare(stream.url, stream.transport)
        return Song(
            id = stableId,
            title = track.title,
            artist = track.artist,
            album = track.album.ifBlank { stream.addonName },
            albumArtist = track.artist,
            albumId = stableId,
            genre = "",
            year = 0,
            trackNumber = 0,
            durationMs = track.durationMs,
            contentUri = stream.url,
            artworkUri = upgradeArtworkUrl(track.artworkUrl) ?: track.artworkUrl,
            filePath = stream.url,
            folderPath = encodeSongRef(stream.addonId, stream.trackId),
            folderName = stream.addonName,
            fileSizeBytes = 0L,
            dateAddedSec = System.currentTimeMillis() / 1000L,
            codec = stream.codec.ifBlank { if (stream.isLossless) "flac" else "aac" }.uppercase(),
            bitrateKbps = stream.bitrateKbps,
            sampleRateHz = stream.sampleRateHz,
            bitDepth = stream.bitDepth,
            isLossless = stream.isLossless
        )
    }
}
