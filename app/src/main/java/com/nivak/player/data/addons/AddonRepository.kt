package com.nivak.player.data.addons

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.zip.ZipInputStream
import javax.inject.Inject
import javax.inject.Singleton

sealed interface AddonResult<out T> {
    data class Success<T>(val data: T) : AddonResult<T>
    data class Error(val message: String) : AddonResult<Nothing>
}

@Singleton
class AddonRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val registriesFile: File by lazy { File(context.filesDir, "addons_registries.json") }
    private val installedFile: File by lazy { File(context.filesDir, "addons_installed.json") }
    private val packagesDir: File by lazy { File(context.filesDir, "addon_packages").apply { mkdirs() } }

    private val _registries = MutableStateFlow<List<AddonRegistry>>(loadRegistriesFromDisk())
    val registries: StateFlow<List<AddonRegistry>> = _registries.asStateFlow()

    private val _installedAddons = MutableStateFlow<List<InstalledAddon>>(loadInstalledFromDisk())
    val installedAddons: StateFlow<List<InstalledAddon>> = _installedAddons.asStateFlow()

    /**
     * Accepts any:
     *  - GitHub repo URL (auto-probes `registry.json`, `addon.json`, `manifest.json` on `main`/`master`)
     *  - Direct registry JSON URL (`https://.../registry.json`)
     *  - Direct Nivak/custom addon JSON manifest URL (`https://.../addon.json`)
     *  - Direct `.sflx` / `.spotiflac-ext` package URL
     */
    suspend fun addSourceUrl(rawUrl: String): AddonResult<String> = withContext(Dispatchers.IO) {
        val candidates = AddonParser.candidateUrlsForInput(rawUrl)
        if (candidates.isEmpty()) {
            return@withContext AddonResult.Error("Please paste a valid JSON, GitHub repo, or .sflx URL.")
        }

        var lastError = "Could not load addon or registry from that link."
        for (url in candidates) {
            if (!url.startsWith("http://") && !url.startsWith("https://")) {
                lastError = "Only http:// and https:// URLs are supported."
                continue
            }
            if (url.endsWith(".sflx", true) || url.endsWith(".spotiflac-ext", true) || url.endsWith(".zip", true)) {
                return@withContext when (val res = installPackageFromUrl(url, expectedSha256 = null, iconUrl = null)) {
                    is AddonResult.Success -> AddonResult.Success("Installed ${res.data.displayName}")
                    is AddonResult.Error -> res
                }
            }
            val textResult = httpGetText(url)
            if (textResult.isFailure) {
                lastError = textResult.exceptionOrNull()?.message ?: "Network error"
                continue
            }
            val text = textResult.getOrThrow()
            val trimmed = text.trim()
            if (!trimmed.startsWith("{")) {
                lastError = "Response from URL is not a valid JSON object."
                continue
            }

            // Try parsing as registry JSON first
            val registry = runCatching { AddonParser.parseRegistry(url, trimmed) }.getOrNull()
            if (registry != null) {
                val updated = _registries.value.filterNot { it.url.equals(url, true) } + registry
                _registries.value = updated
                saveRegistriesToDisk(updated)
                return@withContext AddonResult.Success("Added registry \"${registry.title}\" (${registry.entries.size} addons)")
            }

            // Otherwise try parsing as a direct addon manifest JSON
            val addon = runCatching { AddonParser.parseManifest(trimmed, sourceUrl = url) }.getOrNull()
            if (addon != null && addon.name.isNotBlank()) {
                upsertInstalled(addon)
                return@withContext AddonResult.Success("Installed addon \"${addon.displayName}\"")
            }

            lastError = "JSON did not match a registry or addon manifest schema."
        }
        AddonResult.Error(lastError)
    }

    suspend fun refreshRegistry(registryUrl: String): AddonResult<AddonRegistry> = withContext(Dispatchers.IO) {
        val text = httpGetText(registryUrl).getOrElse { err ->
            val msg = err.message ?: "Failed to refresh registry"
            val updated = _registries.value.map { if (it.url == registryUrl) it.copy(lastError = msg) else it }
            _registries.value = updated
            saveRegistriesToDisk(updated)
            return@withContext AddonResult.Error(msg)
        }
        val parsed = runCatching { AddonParser.parseRegistry(registryUrl, text) }.getOrElse { err ->
            return@withContext AddonResult.Error(err.message ?: "Invalid registry JSON")
        }
        val updated = _registries.value.map { if (it.url == registryUrl) parsed else it }
        _registries.value = updated
        saveRegistriesToDisk(updated)
        AddonResult.Success(parsed)
    }

    suspend fun removeRegistry(registryUrl: String) = withContext(Dispatchers.IO) {
        val updated = _registries.value.filterNot { it.url == registryUrl }
        _registries.value = updated
        saveRegistriesToDisk(updated)
    }

    suspend fun installRegistryEntry(entry: AddonRegistryEntry): AddonResult<InstalledAddon> = withContext(Dispatchers.IO) {
        if (entry.downloadUrl.endsWith(".json", true)) {
            val text = httpGetText(entry.downloadUrl).getOrElse {
                return@withContext AddonResult.Error(it.message ?: "Failed to download addon manifest")
            }
            val addon = runCatching {
                AddonParser.parseManifest(
                    jsonText = text,
                    sourceUrl = entry.downloadUrl,
                    iconUrl = entry.iconUrl,
                    sha256 = entry.sha256
                ).copy(id = entry.id, displayName = entry.displayName, version = entry.version)
            }.getOrElse {
                return@withContext AddonResult.Error(it.message ?: "Invalid addon manifest JSON")
            }
            upsertInstalled(addon)
            return@withContext AddonResult.Success(addon)
        }
        installPackageFromUrl(
            url = entry.downloadUrl,
            expectedSha256 = entry.sha256,
            iconUrl = entry.iconUrl,
            overrideId = entry.id,
            overrideDisplayName = entry.displayName
        )
    }

    private suspend fun installPackageFromUrl(
        url: String,
        expectedSha256: String?,
        iconUrl: String?,
        overrideId: String? = null,
        overrideDisplayName: String? = null
    ): AddonResult<InstalledAddon> = withContext(Dispatchers.IO) {
        val bytes = httpGetBytes(url).getOrElse {
            return@withContext AddonResult.Error(it.message ?: "Failed to download package")
        }
        if (!expectedSha256.isNullOrBlank()) {
            val actual = sha256Hex(bytes)
            if (!actual.equals(expectedSha256.trim(), ignoreCase = true)) {
                return@withContext AddonResult.Error("SHA-256 verification failed. Package aborted for safety.")
            }
        }

        var manifestJson: String? = null
        var scriptText: String? = null
        var iconBytes: ByteArray? = null
        runCatching {
            ZipInputStream(bytes.inputStream()).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    val fileName = entry.name.substringAfterLast('/')
                    if (!entry.isDirectory) {
                        when {
                            fileName.equals("manifest.json", true) -> manifestJson = zis.readBytes().toString(Charsets.UTF_8)
                            fileName.equals("index.js", true) -> scriptText = zis.readBytes().toString(Charsets.UTF_8)
                            fileName.equals("icon.png", true) || fileName.equals("icon.jpg", true) -> iconBytes = zis.readBytes()
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        }.onFailure {
            return@withContext AddonResult.Error("Package is not a valid .sflx / ZIP archive.")
        }

        val jsonText = manifestJson ?: return@withContext AddonResult.Error("Package missing manifest.json.")
        val baseAddon = runCatching {
            AddonParser.parseManifest(jsonText, sourceUrl = url, iconUrl = iconUrl, sha256 = expectedSha256)
        }.getOrElse {
            return@withContext AddonResult.Error(it.message ?: "Invalid manifest.json in package.")
        }

        val finalId = overrideId?.takeIf { it.isNotBlank() } ?: baseAddon.id
        val safeDir = File(packagesDir, AddonParser.sanitizeFileSegment(finalId, "addon")).apply { mkdirs() }
        File(safeDir, "manifest.json").writeText(jsonText, Charsets.UTF_8)
        val localScript = scriptText?.let { code ->
            val scriptFile = File(safeDir, "index.js")
            scriptFile.writeText(code, Charsets.UTF_8)
            scriptFile.absolutePath
        }
        val localIcon = iconBytes?.let { data ->
            val iconFile = File(safeDir, "icon.png")
            FileOutputStream(iconFile).use { it.write(data) }
            iconFile.absolutePath
        }

        // Preserve any existing settings/bridgeUrl if updating
        val existing = _installedAddons.value.firstOrNull { it.id == finalId }
        val finalAddon = baseAddon.copy(
            id = finalId,
            displayName = overrideDisplayName?.takeIf { it.isNotBlank() } ?: baseAddon.displayName,
            localIconPath = localIcon ?: existing?.localIconPath,
            localScriptPath = localScript ?: existing?.localScriptPath,
            settingsValues = if (existing != null) baseAddon.settingsValues + existing.settingsValues else baseAddon.settingsValues,
            bridgeUrl = existing?.bridgeUrl.orEmpty(),
            enabled = existing?.enabled ?: true
        )
        upsertInstalled(finalAddon)
        AddonResult.Success(finalAddon)
    }

    /**
     * Auto-heals `.sflx` addons installed before the embedded QuickJS engine was added by
     * re-downloading their package once to cache `index.js` on disk.
     */
    suspend fun ensureScriptCached(addon: InstalledAddon): File? = withContext(Dispatchers.IO) {
        val existingPath = addon.localScriptPath
        if (!existingPath.isNullOrBlank()) {
            val f = File(existingPath)
            if (f.exists() && f.length() > 0L) return@withContext f
        }
        if (addon.sourceUrl.isBlank()) return@withContext null
        val res = installPackageFromUrl(
            url = addon.sourceUrl,
            expectedSha256 = addon.sha256,
            iconUrl = addon.iconUrl,
            overrideId = addon.id,
            overrideDisplayName = addon.displayName
        )
        return@withContext if (res is AddonResult.Success) {
            res.data.localScriptPath?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
        } else null
    }

    suspend fun upsertInstalled(addon: InstalledAddon) = withContext(Dispatchers.IO) {
        val existing = _installedAddons.value.firstOrNull { it.id == addon.id }
        val merged = if (existing != null && addon.settingsValues.isEmpty()) {
            addon.copy(settingsValues = existing.settingsValues, bridgeUrl = existing.bridgeUrl)
        } else addon
        val updated = _installedAddons.value.filterNot { it.id == merged.id } + merged
        _installedAddons.value = updated.sortedBy { it.displayName.lowercase() }
        saveInstalledToDisk(_installedAddons.value)
    }

    suspend fun toggleAddonEnabled(addonId: String, enabled: Boolean) = withContext(Dispatchers.IO) {
        val updated = _installedAddons.value.map { if (it.id == addonId) it.copy(enabled = enabled) else it }
        _installedAddons.value = updated
        saveInstalledToDisk(updated)
    }

    suspend fun updateAddonSettings(addonId: String, values: Map<String, String>, bridgeUrl: String) =
        withContext(Dispatchers.IO) {
            val updated = _installedAddons.value.map {
                if (it.id == addonId) it.copy(settingsValues = values, bridgeUrl = bridgeUrl.trim().trimEnd('/')) else it
            }
            _installedAddons.value = updated
            saveInstalledToDisk(updated)
        }

    suspend fun uninstallAddon(addonId: String) = withContext(Dispatchers.IO) {
        val updated = _installedAddons.value.filterNot { it.id == addonId }
        _installedAddons.value = updated
        saveInstalledToDisk(updated)
        runCatching {
            File(packagesDir, AddonParser.sanitizeFileSegment(addonId, "addon")).deleteRecursively()
        }
    }

    private fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun httpGetText(url: String): Result<String> = httpGetBytes(url).map { it.toString(Charsets.UTF_8) }

    private fun httpGetBytes(url: String): Result<ByteArray> = runCatching {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 12_000
            readTimeout = 20_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "NivakPlayer/1.0")
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                error("HTTP $code from ${URL(url).host}")
            }
            conn.inputStream.use { it.readBytes() }
        } finally {
            conn.disconnect()
        }
    }

    private fun saveRegistriesToDisk(list: List<AddonRegistry>) {
        runCatching {
            val arr = JSONArray()
            list.forEach { reg ->
                val entriesArr = JSONArray()
                reg.entries.forEach { e ->
                    entriesArr.put(
                        JSONObject()
                            .put("id", e.id)
                            .put("name", e.name)
                            .put("displayName", e.displayName)
                            .put("version", e.version)
                            .put("description", e.description)
                            .put("downloadUrl", e.downloadUrl)
                            .put("iconUrl", e.iconUrl ?: "")
                            .put("sha256", e.sha256 ?: "")
                            .put("category", e.category)
                            .put("tags", JSONArray(e.tags))
                            .put("minAppVersion", e.minAppVersion)
                    )
                }
                arr.put(
                    JSONObject()
                        .put("url", reg.url)
                        .put("title", reg.title)
                        .put("updatedAt", reg.updatedAt)
                        .put("entries", entriesArr)
                )
            }
            registriesFile.writeText(arr.toString(), Charsets.UTF_8)
        }
    }

    private fun loadRegistriesFromDisk(): List<AddonRegistry> = runCatching {
        if (!registriesFile.exists() || registriesFile.length() == 0L) return@runCatching emptyList()
        val arr = JSONArray(registriesFile.readText(Charsets.UTF_8))
        buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val url = obj.optString("url")
                if (url.isBlank()) continue
                val eArr = obj.optJSONArray("entries") ?: JSONArray()
                val entries = buildList {
                    for (j in 0 until eArr.length()) {
                        val e = eArr.optJSONObject(j) ?: continue
                        add(
                            AddonRegistryEntry(
                                id = e.optString("id"),
                                name = e.optString("name"),
                                displayName = e.optString("displayName"),
                                version = e.optString("version"),
                                description = e.optString("description"),
                                downloadUrl = e.optString("downloadUrl"),
                                iconUrl = e.optString("iconUrl").takeIf { it.isNotBlank() },
                                sha256 = e.optString("sha256").takeIf { it.isNotBlank() },
                                category = e.optString("category", "download"),
                                tags = e.optJSONArray("tags")?.let { t ->
                                    List(t.length()) { idx -> t.optString(idx) }
                                }.orEmpty(),
                                minAppVersion = e.optString("minAppVersion"),
                                registryUrl = url
                            )
                        )
                    }
                }
                add(
                    AddonRegistry(
                        url = url,
                        title = obj.optString("title").ifBlank { url },
                        updatedAt = obj.optString("updatedAt"),
                        entries = entries
                    )
                )
            }
        }
    }.getOrDefault(emptyList())

    private fun saveInstalledToDisk(list: List<InstalledAddon>) {
        runCatching {
            val arr = JSONArray()
            list.forEach { a ->
                val qArr = JSONArray()
                a.qualityOptions.forEach { q ->
                    qArr.put(
                        JSONObject()
                            .put("id", q.id)
                            .put("label", q.label)
                            .put("description", q.description)
                            .put("codec", q.codec)
                            .put("bitrateKbps", q.bitrateKbps)
                            .put("sampleRateHz", q.sampleRateHz)
                            .put("bitDepth", q.bitDepth)
                            .put("isLossless", q.isLossless)
                            .put("ext", q.containerExt)
                            .put("sizeBytes", q.estimatedSizeBytes)
                    )
                }
                val sArr = JSONArray()
                a.settingsSchema.forEach { s ->
                    sArr.put(
                        JSONObject()
                            .put("key", s.key)
                            .put("label", s.label)
                            .put("type", s.type)
                            .put("secret", s.secret)
                            .put("required", s.required)
                            .put("description", s.description)
                            .put("default", s.defaultValue)
                            .put("action", s.action)
                    )
                }
                val valObj = JSONObject()
                a.settingsValues.forEach { (k, v) -> valObj.put(k, v) }
                val epObj = a.endpoints?.let { ep ->
                    JSONObject()
                        .put("search", ep.searchUrl)
                        .put("album", ep.albumUrl)
                        .put("formats", ep.formatsUrl)
                        .put("resolve", ep.resolveUrl)
                        .put("health", ep.healthUrl)
                }
                arr.put(
                    JSONObject()
                        .put("id", a.id)
                        .put("name", a.name)
                        .put("displayName", a.displayName)
                        .put("version", a.version)
                        .put("description", a.description)
                        .put("author", a.author)
                        .put("iconUrl", a.iconUrl ?: "")
                        .put("localIconPath", a.localIconPath ?: "")
                        .put("localScriptPath", a.localScriptPath ?: "")
                        .put("sourceUrl", a.sourceUrl)
                        .put("sourceType", a.sourceType.name)
                        .put("enabled", a.enabled)
                        .put("capsSearch", a.capabilities.search)
                        .put("capsAlbums", a.capabilities.albums)
                        .put("capsDownload", a.capabilities.download)
                        .put("capsLyrics", a.capabilities.lyrics)
                        .put("capsHomeFeed", a.capabilities.homeFeed)
                        .put("qualityOptions", qArr)
                        .put("settings", sArr)
                        .put("settingsValues", valObj)
                        .put("endpoints", epObj ?: JSONObject.NULL)
                        .put("bridgeUrl", a.bridgeUrl)
                        .put("sha256", a.sha256 ?: "")
                        .put("installedAt", a.installedAt)
                )
            }
            installedFile.writeText(arr.toString(), Charsets.UTF_8)
        }
    }

    private fun loadInstalledFromDisk(): List<InstalledAddon> = runCatching {
        if (!installedFile.exists() || installedFile.length() == 0L) return@runCatching emptyList()
        val arr = JSONArray(installedFile.readText(Charsets.UTF_8))
        buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val valObj = o.optJSONObject("settingsValues") ?: JSONObject()
                val values = buildMap {
                    val keys = valObj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        put(k, valObj.optString(k))
                    }
                }
                val epObj = o.optJSONObject("endpoints")
                val endpoints = epObj?.let {
                    AddonEndpoints(
                        searchUrl = it.optString("search"),
                        albumUrl = it.optString("album"),
                        formatsUrl = it.optString("formats"),
                        resolveUrl = it.optString("resolve"),
                        healthUrl = it.optString("health")
                    )
                }
                val sArr = o.optJSONArray("settings")
                val schema = if (sArr != null) {
                    buildList {
                        for (j in 0 until sArr.length()) {
                            val s = sArr.optJSONObject(j) ?: continue
                            add(
                                AddonSettingField(
                                    key = s.optString("key"),
                                    label = s.optString("label"),
                                    type = s.optString("type", "string"),
                                    secret = s.optBoolean("secret"),
                                    required = s.optBoolean("required"),
                                    description = s.optString("description"),
                                    defaultValue = s.optString("default"),
                                    action = s.optString("action")
                                )
                            )
                        }
                    }
                } else emptyList()
                add(
                    InstalledAddon(
                        id = o.optString("id"),
                        name = o.optString("name"),
                        displayName = o.optString("displayName"),
                        version = o.optString("version", "1.0.0"),
                        description = o.optString("description"),
                        author = o.optString("author"),
                        iconUrl = o.optString("iconUrl").takeIf { it.isNotBlank() },
                        localIconPath = o.optString("localIconPath").takeIf { it.isNotBlank() },
                        localScriptPath = o.optString("localScriptPath").takeIf { it.isNotBlank() },
                        sourceUrl = o.optString("sourceUrl"),
                        sourceType = runCatching { AddonSourceType.valueOf(o.optString("sourceType")) }
                            .getOrDefault(AddonSourceType.NIVAK_JSON),
                        enabled = o.optBoolean("enabled", true),
                        capabilities = AddonCapabilities(
                            search = o.optBoolean("capsSearch", true),
                            albums = o.optBoolean("capsAlbums", true),
                            download = o.optBoolean("capsDownload", true),
                            lyrics = o.optBoolean("capsLyrics", false),
                            homeFeed = o.optBoolean("capsHomeFeed", false)
                        ),
                        qualityOptions = AddonParser.parseQualityOptions(o.optJSONArray("qualityOptions")),
                        settingsSchema = schema,
                        settingsValues = values,
                        endpoints = endpoints,
                        bridgeUrl = o.optString("bridgeUrl"),
                        sha256 = o.optString("sha256").takeIf { it.isNotBlank() },
                        installedAt = o.optLong("installedAt", System.currentTimeMillis())
                    )
                )
            }
        }
    }.getOrDefault(emptyList())
}
