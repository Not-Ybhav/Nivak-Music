package com.nivak.player.data.addons

import org.json.JSONArray
import org.json.JSONObject

enum class AddonSourceType {
    /** Built-in native Jellyfin server adapter (works natively on Android with zero JS runtime). */
    JELLYFIN,
    /** Open Nivak HTTP/JSON REST addon (anyone can build & host their own!). */
    NIVAK_JSON,
    /** Unpacked `.sflx` / `.spotiflac-ext` JS package (runs natively on-device via QuickJS, or via optional bridge). */
    SFLX_MANIFEST
}

data class AddonFormatOption(
    val id: String,
    val label: String,
    val description: String = "",
    val codec: String = "",
    val bitrateKbps: Int = 0,
    val sampleRateHz: Int = 0,
    val bitDepth: Int = 0,
    val isLossless: Boolean = false,
    val containerExt: String = "",
    val estimatedSizeBytes: Long = 0L
) {
    val detailBadge: String
        get() = buildString {
            if (codec.isNotBlank()) append(codec.uppercase())
            if (bitDepth > 0 && sampleRateHz > 0) {
                if (isNotEmpty()) append(" • ")
                val khz = sampleRateHz / 1000.0
                val khzText = if (khz % 1.0 == 0.0) "${khz.toInt()} kHz" else "%.1f kHz".format(khz)
                append("${bitDepth}-bit / $khzText")
            } else if (bitrateKbps > 0) {
                if (isNotEmpty()) append(" • ")
                append("$bitrateKbps kbps")
            }
        }
}

data class AddonSettingField(
    val key: String,
    val label: String,
    val type: String = "string", // "string", "boolean", "button"
    val secret: Boolean = false,
    val required: Boolean = false,
    val description: String = "",
    val defaultValue: String = "",
    val action: String = ""
)

data class AddonCapabilities(
    val search: Boolean = true,
    val albums: Boolean = true,
    val download: Boolean = true,
    val lyrics: Boolean = false,
    val homeFeed: Boolean = false
)

data class AddonEndpoints(
    val searchUrl: String = "",
    val albumUrl: String = "",
    val formatsUrl: String = "",
    val resolveUrl: String = "",
    val healthUrl: String = ""
)

data class AddonRegistry(
    val url: String,
    val title: String,
    val updatedAt: String = "",
    val entries: List<AddonRegistryEntry> = emptyList(),
    val lastError: String? = null
)

data class AddonRegistryEntry(
    val id: String,
    val name: String,
    val displayName: String,
    val version: String,
    val description: String,
    val downloadUrl: String,
    val iconUrl: String? = null,
    val sha256: String? = null,
    val category: String = "download",
    val tags: List<String> = emptyList(),
    val minAppVersion: String = "",
    val registryUrl: String = ""
) {
    val isNativelySupported: Boolean
        get() = id.equals("jellyfin", ignoreCase = true) ||
            name.equals("jellyfin", ignoreCase = true) ||
            downloadUrl.endsWith(".json", true) ||
            downloadUrl.endsWith(".sflx", true) ||
            downloadUrl.endsWith(".spotiflac-ext", true) ||
            downloadUrl.endsWith(".zip", true)
}

data class InstalledAddon(
    val id: String,
    val name: String,
    val displayName: String,
    val version: String,
    val description: String,
    val author: String = "",
    val iconUrl: String? = null,
    val localIconPath: String? = null,
    val localScriptPath: String? = null,
    val sourceUrl: String = "",
    val sourceType: AddonSourceType = AddonSourceType.NIVAK_JSON,
    val enabled: Boolean = true,
    val capabilities: AddonCapabilities = AddonCapabilities(),
    val qualityOptions: List<AddonFormatOption> = emptyList(),
    val settingsSchema: List<AddonSettingField> = emptyList(),
    val settingsValues: Map<String, String> = emptyMap(),
    val endpoints: AddonEndpoints? = null,
    val bridgeUrl: String = "",
    val sha256: String? = null,
    val installedAt: Long = System.currentTimeMillis()
) {
    val isRunnable: Boolean
        get() = when (sourceType) {
            AddonSourceType.JELLYFIN -> settingsValues["server_url"].orEmpty().isNotBlank()
            AddonSourceType.NIVAK_JSON -> !endpoints?.searchUrl.isNullOrBlank()
            AddonSourceType.SFLX_MANIFEST -> bridgeUrl.isNotBlank() ||
                !localScriptPath.isNullOrBlank() ||
                sourceUrl.endsWith(".sflx", true) ||
                sourceUrl.endsWith(".spotiflac-ext", true) ||
                sourceUrl.endsWith(".zip", true)
        }

    val runtimeBadge: String
        get() = when (sourceType) {
            AddonSourceType.JELLYFIN -> "Native"
            AddonSourceType.NIVAK_JSON -> "JSON REST"
            AddonSourceType.SFLX_MANIFEST -> when {
                bridgeUrl.isNotBlank() -> "Bridge"
                !localScriptPath.isNullOrBlank() -> "On-Device JS"
                else -> ".sflx JS"
            }
        }
}

data class AddonSearchTrack(
    val addonId: String,
    val addonName: String,
    val trackId: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val albumId: String? = null,
    val artworkUrl: String? = null,
    val durationMs: Long = 0L,
    val year: Int = 0,
    val trackNumber: Int = 0,
    val isLossless: Boolean = false,
    val availableFormats: List<AddonFormatOption> = emptyList(),
    val rawJson: String? = null
)

data class AddonSearchAlbum(
    val addonId: String,
    val addonName: String,
    val albumId: String,
    val title: String,
    val artist: String,
    val artworkUrl: String? = null,
    val year: Int = 0,
    val trackCount: Int = 0,
    val availableFormats: List<AddonFormatOption> = emptyList()
)

data class AddonAlbumDetails(
    val album: AddonSearchAlbum,
    val tracks: List<AddonSearchTrack>
)

data class AddonResolvedDownload(
    val url: String,
    val fileName: String? = null,
    val mimeType: String? = null,
    val extension: String? = null,
    val headers: Map<String, String> = emptyMap(),
    val expectedBytes: Long = 0L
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
    val addonId: String,
    val addonName: String,
    val track: AddonSearchTrack,
    val format: AddonFormatOption,
    val status: AddonDownloadStatus = AddonDownloadStatus.QUEUED,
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

data class AddonSearchResults(
    val tracks: List<AddonSearchTrack> = emptyList(),
    val albums: List<AddonSearchAlbum> = emptyList(),
    val errors: List<String> = emptyList()
)

object AddonParser {
    private val GITHUB_REPO_REGEX = Regex("^https?://github\\.com/([^/]+)/([^/?#]+?)(?:\\.git)?/?$")
    private val GITHUB_BLOB_REGEX = Regex("^https?://github\\.com/([^/]+)/([^/]+)/blob/([^/]+)/(.+)$")
    private val UNSAFE_FILE_CHARS = Regex("""[\\/:*?"<>|]+""")

    fun normalizeInputUrl(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return ""
        GITHUB_BLOB_REGEX.matchEntire(trimmed)?.let { m ->
            val (owner, repo, branch, path) = m.destructured
            return "https://raw.githubusercontent.com/$owner/$repo/$branch/$path"
        }
        return trimmed
    }

    /** Candidate raw URLs to probe when a user pastes a bare GitHub repo link. */
    fun candidateUrlsForInput(raw: String): List<String> {
        val normalized = normalizeInputUrl(raw)
        if (normalized.isBlank()) return emptyList()
        GITHUB_REPO_REGEX.matchEntire(normalized)?.let { m ->
            val (owner, repo) = m.destructured
            return listOf(
                "https://raw.githubusercontent.com/$owner/$repo/main/registry.json",
                "https://raw.githubusercontent.com/$owner/$repo/main/addon.json",
                "https://raw.githubusercontent.com/$owner/$repo/main/manifest.json",
                "https://raw.githubusercontent.com/$owner/$repo/master/registry.json",
                "https://raw.githubusercontent.com/$owner/$repo/master/addon.json",
                "https://raw.githubusercontent.com/$owner/$repo/master/manifest.json"
            )
        }
        return listOf(normalized)
    }

    fun sanitizeFileSegment(raw: String, fallback: String): String {
        val cleaned = UNSAFE_FILE_CHARS.replace(raw.trim(), "_")
            .replace(Regex("""\s+"""), " ")
            .trim('.', ' ', '_')
            .take(80)
        return cleaned.ifBlank { fallback }
    }

    fun parseRegistry(url: String, jsonText: String): AddonRegistry {
        val root = JSONObject(jsonText)
        val extArr = root.optJSONArray("extensions")
            ?: root.optJSONArray("addons")
            ?: error("JSON does not contain an 'extensions' or 'addons' array")
        val entries = buildList {
            for (i in 0 until extArr.length()) {
                val obj = extArr.optJSONObject(i) ?: continue
                val id = obj.optString("id").ifBlank { obj.optString("name") }.trim()
                val downloadUrl = obj.optString("download_url")
                    .ifBlank { obj.optString("downloadUrl") }
                    .ifBlank { obj.optString("url") }
                    .trim()
                if (id.isBlank() || downloadUrl.isBlank()) continue
                val tags = obj.optJSONArray("tags")?.let { arr ->
                    List(arr.length()) { idx -> arr.optString(idx) }.filter { it.isNotBlank() }
                }.orEmpty()
                add(
                    AddonRegistryEntry(
                        id = id,
                        name = obj.optString("name").ifBlank { id },
                        displayName = obj.optString("display_name")
                            .ifBlank { obj.optString("displayName") }
                            .ifBlank { obj.optString("name").ifBlank { id } },
                        version = obj.optString("version").ifBlank { "1.0.0" },
                        description = obj.optString("description"),
                        downloadUrl = downloadUrl,
                        iconUrl = obj.optString("icon_url")
                            .ifBlank { obj.optString("iconUrl") }
                            .takeIf { it.isNotBlank() },
                        sha256 = obj.optString("sha256").takeIf { it.isNotBlank() },
                        category = obj.optString("category").ifBlank { "download" },
                        tags = tags,
                        minAppVersion = obj.optString("min_app_version")
                            .ifBlank { obj.optString("minAppVersion") },
                        registryUrl = url
                    )
                )
            }
        }
        val title = root.optString("name")
            .ifBlank { root.optString("title") }
            .ifBlank {
                url.substringAfter("githubusercontent.com/", "")
                    .split("/")
                    .take(2)
                    .filter { it.isNotBlank() }
                    .joinToString("/")
                    .ifBlank { url.substringAfter("://").substringBefore("/") }
            }
        return AddonRegistry(
            url = url,
            title = title,
            updatedAt = root.optString("updated_at").ifBlank { root.optString("updatedAt") },
            entries = entries
        )
    }

    fun parseManifest(
        jsonText: String,
        sourceUrl: String,
        forcedSourceType: AddonSourceType? = null,
        localIconPath: String? = null,
        iconUrl: String? = null,
        sha256: String? = null
    ): InstalledAddon {
        val obj = JSONObject(jsonText)
        val name = obj.optString("name").ifBlank { obj.optString("id") }.trim()
            .ifBlank { "custom-addon" }
        val id = obj.optString("id").ifBlank { name }.trim()
        val displayName = obj.optString("displayName")
            .ifBlank { obj.optString("display_name") }
            .ifBlank { name }

        val qualities = parseQualityOptions(obj.optJSONArray("qualityOptions") ?: obj.optJSONArray("formats"))
        val settingsSchema = parseSettingsSchema(obj.optJSONArray("settings"))
        val endpoints = parseEndpoints(obj.optJSONObject("endpoints"))
        val capsObj = obj.optJSONObject("capabilities")
        val typeArr = obj.optJSONArray("type")
        val typeList = if (typeArr != null) {
            List(typeArr.length()) { typeArr.optString(it).lowercase() }
        } else {
            listOf(obj.optString("type").lowercase())
        }
        val hasEndpoints = endpoints != null && (endpoints.searchUrl.isNotBlank() || endpoints.resolveUrl.isNotBlank())
        val isJellyfin = id.equals("jellyfin", ignoreCase = true) || name.equals("jellyfin", ignoreCase = true)
        val resolvedType = forcedSourceType ?: when {
            isJellyfin -> AddonSourceType.JELLYFIN
            hasEndpoints -> AddonSourceType.NIVAK_JSON
            else -> AddonSourceType.SFLX_MANIFEST
        }

        val defaultSettings = buildMap {
            settingsSchema.forEach { field ->
                if (field.defaultValue.isNotBlank()) put(field.key, field.defaultValue)
            }
        }

        return InstalledAddon(
            id = id,
            name = name,
            displayName = displayName,
            version = obj.optString("version").ifBlank { "1.0.0" },
            description = obj.optString("description"),
            author = obj.optString("author"),
            iconUrl = iconUrl ?: obj.optString("iconUrl").ifBlank { obj.optString("icon_url") }.takeIf { it.isNotBlank() },
            localIconPath = localIconPath,
            sourceUrl = sourceUrl,
            sourceType = resolvedType,
            enabled = true,
            capabilities = AddonCapabilities(
                search = capsObj?.optBoolean("search", true) ?: (obj.optJSONObject("searchBehavior")?.optBoolean("enabled", true) ?: true),
                albums = capsObj?.optBoolean("albums", true) ?: (endpoints?.albumUrl?.isNotBlank() == true || isJellyfin || resolvedType == AddonSourceType.SFLX_MANIFEST),
                download = capsObj?.optBoolean("download", true) ?: (typeList.any { it.contains("download") } || hasEndpoints || isJellyfin),
                lyrics = capsObj?.optBoolean("lyrics", false) ?: typeList.any { it.contains("lyrics") },
                homeFeed = capsObj?.optBoolean("homeFeed", false) ?: false
            ),
            qualityOptions = qualities.ifEmpty {
                listOf(AddonFormatOption(id = "ORIGINAL", label = "Original", description = "Default file from addon"))
            },
            settingsSchema = settingsSchema,
            settingsValues = defaultSettings,
            endpoints = endpoints,
            sha256 = sha256
        )
    }

    fun parseQualityOptions(arr: JSONArray?): List<AddonFormatOption> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val q = arr.optJSONObject(i) ?: continue
                val id = q.optString("id").ifBlank { q.optString("quality") }.trim()
                if (id.isBlank()) continue
                val label = q.optString("label").ifBlank { q.optString("name") }.ifBlank { id }
                val codec = q.optString("codec").ifBlank { inferCodecFromText("$id $label") }
                val ext = q.optString("ext").ifBlank { q.optString("extension") }.ifBlank { inferExtFromCodec(codec) }
                val lossless = if (q.has("isLossless")) q.optBoolean("isLossless")
                else if (q.has("lossless")) q.optBoolean("lossless")
                else codec.uppercase() in setOf("FLAC", "ALAC", "WAV", "AIFF") ||
                    label.contains("lossless", true) || label.contains("flac", true) ||
                    id.equals("ORIGINAL", true)
                add(
                    AddonFormatOption(
                        id = id,
                        label = label,
                        description = q.optString("description"),
                        codec = codec,
                        bitrateKbps = q.optInt("bitrateKbps", q.optInt("bitrate", 0)),
                        sampleRateHz = q.optInt("sampleRateHz", q.optInt("sampleRate", 0)),
                        bitDepth = q.optInt("bitDepth", 0),
                        isLossless = lossless,
                        containerExt = ext,
                        estimatedSizeBytes = q.optLong("sizeBytes", q.optLong("estimatedSizeBytes", 0L))
                    )
                )
            }
        }
    }

    private fun parseSettingsSchema(arr: JSONArray?): List<AddonSettingField> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val s = arr.optJSONObject(i) ?: continue
                val key = s.optString("key").trim()
                if (key.isBlank()) continue
                add(
                    AddonSettingField(
                        key = key,
                        label = s.optString("label").ifBlank { key },
                        type = s.optString("type").ifBlank { "string" },
                        secret = s.optBoolean("secret", false),
                        required = s.optBoolean("required", false),
                        description = s.optString("description"),
                        defaultValue = s.optString("default", s.optString("defaultValue", "")),
                        action = s.optString("action")
                    )
                )
            }
        }
    }

    private fun parseEndpoints(obj: JSONObject?): AddonEndpoints? {
        if (obj == null) return null
        return AddonEndpoints(
            searchUrl = obj.optString("search").ifBlank { obj.optString("searchUrl") }.trim(),
            albumUrl = obj.optString("album").ifBlank { obj.optString("albumUrl") }.trim(),
            formatsUrl = obj.optString("formats").ifBlank { obj.optString("formatsUrl") }.trim(),
            resolveUrl = obj.optString("resolve").ifBlank { obj.optString("download") }.ifBlank { obj.optString("resolveUrl") }.trim(),
            healthUrl = obj.optString("health").ifBlank { obj.optString("healthUrl") }.trim()
        )
    }

    fun inferCodecFromText(text: String): String {
        val u = text.uppercase()
        return when {
            "FLAC" in u -> "FLAC"
            "ALAC" in u -> "ALAC"
            "WAV" in u -> "WAV"
            "AIFF" in u -> "AIFF"
            "OPUS" in u -> "OPUS"
            "OGG" in u -> "OGG"
            "AAC" in u || "M4A" in u -> "AAC"
            "MP3" in u -> "MP3"
            else -> ""
        }
    }

    fun inferExtFromCodec(codec: String): String = when (codec.uppercase()) {
        "FLAC" -> "flac"
        "ALAC", "AAC", "M4A" -> "m4a"
        "WAV" -> "wav"
        "AIFF" -> "aiff"
        "OPUS" -> "opus"
        "OGG" -> "ogg"
        "MP3" -> "mp3"
        else -> "bin"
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
}

object AddonTemplate {
    const val SPOTIFLAC_REGISTRY_URL = "https://raw.githubusercontent.com/zarzet/SpotiFLAC-Extension/main/registry.json"

    val CUSTOM_ADDON_JSON = """
{
  "id": "my-custom-addon",
  "name": "my-custom-addon",
  "displayName": "My Music Addon",
  "version": "1.0.0",
  "description": "Custom REST music search & download addon for NivakPlayer.",
  "author": "Your Name",
  "capabilities": {
    "search": true,
    "albums": true,
    "download": true
  },
  "endpoints": {
    "search": "https://your-server.example/api/search?q={query}",
    "album": "https://your-server.example/api/album?id={id}",
    "formats": "https://your-server.example/api/formats?id={id}",
    "resolve": "https://your-server.example/api/resolve?id={id}&format={format}"
  },
  "qualityOptions": [
    {
      "id": "flac_24",
      "label": "Hi-Res FLAC",
      "description": "24-bit / 96 kHz lossless",
      "codec": "FLAC",
      "bitDepth": 24,
      "sampleRateHz": 96000,
      "isLossless": true,
      "ext": "flac"
    },
    {
      "id": "flac_16",
      "label": "CD Lossless FLAC",
      "description": "16-bit / 44.1 kHz lossless",
      "codec": "FLAC",
      "bitDepth": 16,
      "sampleRateHz": 44100,
      "isLossless": true,
      "ext": "flac"
    },
    {
      "id": "mp3_320",
      "label": "MP3 320 kbps",
      "description": "High quality compressed",
      "codec": "MP3",
      "bitrateKbps": 320,
      "isLossless": false,
      "ext": "mp3"
    }
  ],
  "settings": [
    {
      "key": "api_key",
      "label": "API Key (optional)",
      "type": "string",
      "secret": true
    }
  ]
}
    """.trimIndent()
}
