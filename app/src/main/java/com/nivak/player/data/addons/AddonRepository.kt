package com.nivak.player.data.addons

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Stores and manages the user's ordered list of BitChord HTTP addon servers (`bitchord_addons.json`).
 *
 * Users can add as many addon URLs as they like, test each server's connection live before or
 * after saving, pick a quality tier per addon, toggle addons on/off, and reorder fallback priority.
 */
@Singleton
class AddonRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val addonsFile: File by lazy { File(context.filesDir, "bitchord_addons.json") }
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _addons = MutableStateFlow<List<BitChordAddon>>(emptyList())
    val addons: StateFlow<List<BitChordAddon>> = _addons.asStateFlow()

    private val initialLoadJob: Job = ioScope.launch {
        val loaded = loadFromDisk()
        if (_addons.value.isEmpty() && loaded.isNotEmpty()) {
            _addons.value = loaded
        }
    }

    suspend fun awaitLoaded(): List<BitChordAddon> {
        initialLoadJob.join()
        return _addons.value
    }

    suspend fun restoreAddonsMerge(restored: List<BitChordAddon>): Int = withContext(Dispatchers.IO) {
        if (restored.isEmpty()) return@withContext 0
        initialLoadJob.join()
        val existingByUrl = _addons.value.associateBy { it.baseUrl.lowercase() }.toMutableMap()
        var addedOrUpdated = 0
        restored.forEach { entry ->
            val key = entry.baseUrl.trim().lowercase()
            if (key.isBlank()) return@forEach
            val prev = existingByUrl[key]
            existingByUrl[key] = if (prev != null) {
                prev.copy(
                    enabled = entry.enabled,
                    pickedQuality = entry.pickedQuality ?: prev.pickedQuality,
                    allowDownloads = entry.allowDownloads,
                    checkValidLossless = entry.checkValidLossless
                )
            } else {
                entry
            }
            addedOrUpdated++
        }
        val merged = existingByUrl.values.toList()
        _addons.value = merged
        saveToDisk(merged)
        addedOrUpdated
    }

    /**
     * Tests whether [rawUrl] responds as a valid BitChord addon server — first checking
     * `{base}/manifest.json` (or the `.json` link directly), then falling back to probing
     * `{base}/search?q=music` for manifestless addons.
     */
    suspend fun testConnection(rawUrl: String): AddonConnectionResult = withContext(Dispatchers.IO) {
        val base = AddonUrlCodec.normalizeBaseUrl(rawUrl)
        if (base.isBlank()) {
            return@withContext AddonConnectionResult(
                isOnline = false,
                baseUrl = "",
                message = "Enter a valid addon URL."
            )
        }
        val startedAt = System.currentTimeMillis()
        val resolved = AddonUrlCodec.resolve(rawUrl).trim().trimEnd('/')
        val isDocUrl = resolved.substringBefore('?').endsWith(".json", ignoreCase = true)
        val candidates = if (isDocUrl) {
            listOf(resolved, "$base/manifest.json")
        } else {
            listOf("$base/manifest.json", resolved)
        }.distinct()

        var lastCode = 0
        var lastError = ""

        for (candidate in candidates) {
            val resp = httpGet(candidate, timeoutMs = 10_000)
            if (resp.code == 401 && resp.wwwAuth.trimStart().startsWith("BitChord", ignoreCase = true)) {
                return@withContext AddonConnectionResult(
                    isOnline = false,
                    baseUrl = base,
                    statusCode = 401,
                    latencyMs = System.currentTimeMillis() - startedAt,
                    requiresAuth = true,
                    message = "Requires addon verification (HTTP 401)"
                )
            }
            if (resp.code in 200..299 && resp.body.isNotBlank()) {
                val parsed = runCatching { BitChordParser.parseManifest(resp.body) }.getOrNull()
                if (parsed != null && (parsed.id.isNotBlank() || parsed.name.isNotBlank() || parsed.resources.isNotEmpty())) {
                    if (!parsed.isPlayable) {
                        return@withContext AddonConnectionResult(
                            isOnline = false,
                            baseUrl = base,
                            manifest = parsed,
                            statusCode = resp.code,
                            latencyMs = System.currentTimeMillis() - startedAt,
                            message = "Declares ${parsed.resources.joinToString(", ")} — search is required."
                        )
                    }
                    val latency = System.currentTimeMillis() - startedAt
                    val statusMsg = buildString {
                        if (parsed.requiresBitChordAuth) {
                            append("Addon auth required")
                        } else {
                            if (parsed.version.isNotBlank()) append("v${parsed.version}")
                            if (isNotEmpty()) append(" • ")
                            append("Online (${latency} ms)")
                        }
                    }
                    return@withContext AddonConnectionResult(
                        isOnline = !parsed.requiresBitChordAuth,
                        baseUrl = base,
                        manifest = parsed,
                        latencyMs = latency,
                        statusCode = resp.code,
                        requiresAuth = parsed.requiresBitChordAuth,
                        message = statusMsg
                    )
                }
            }
            if (resp.code > 0) lastCode = resp.code
            if (resp.error.isNotBlank()) lastError = resp.error
        }

        // Manifestless fallback: probe /search?q=music directly (exact BitChord behavior)
        val probe = httpGet("$base/search?q=music", timeoutMs = 10_000)
        val latency = System.currentTimeMillis() - startedAt
        if (probe.code == 401 && probe.wwwAuth.trimStart().startsWith("BitChord", ignoreCase = true)) {
            return@withContext AddonConnectionResult(
                isOnline = false,
                baseUrl = base,
                statusCode = 401,
                latencyMs = latency,
                requiresAuth = true,
                message = "Requires BitChord app verification (HTTP 401)"
            )
        }
        if (probe.code in 200..299 && probe.body.isNotBlank()) {
            val isJsonSearch = runCatching {
                JSONObject(probe.body).has("tracks")
            }.getOrDefault(false)
            if (isJsonSearch) {
                val hostName = runCatching { URL(base).host }.getOrDefault(base).ifBlank { base }
                val synthetic = BitChordManifest(
                    id = hostName,
                    name = hostName,
                    resources = listOf("search", "stream")
                )
                return@withContext AddonConnectionResult(
                    isOnline = true,
                    baseUrl = base,
                    manifest = synthetic,
                    usedSearchProbe = true,
                    latencyMs = latency,
                    statusCode = probe.code,
                    message = "Online • No manifest (/search works • ${latency} ms)"
                )
            }
        }

        val finalCode = if (probe.code > 0 && probe.code != 404) probe.code else lastCode
        val msg = when {
            finalCode == 403 -> "HTTP 403"
            finalCode == 404 -> "No addon manifest or /search endpoint found (404)"
            finalCode > 0 -> "HTTP $finalCode"
            lastError.isNotBlank() -> lastError
            probe.error.isNotBlank() -> probe.error
            else -> "Server unreachable"
        }
        AddonConnectionResult(
            isOnline = false,
            baseUrl = base,
            statusCode = finalCode,
            latencyMs = latency,
            message = msg
        )
    }

    suspend fun addOrUpdateAddon(
        rawUrl: String,
        customName: String = "",
        existingId: String? = null
    ): AddonResult<BitChordAddon> = withContext(Dispatchers.IO) {
        val base = AddonUrlCodec.normalizeBaseUrl(rawUrl)
        if (base.isBlank()) return@withContext AddonResult.Error("Enter a valid addon URL.")

        val check = testConnection(rawUrl)
        val manifest = check.manifest
        val hostFallback = runCatching { URL(base).host }.getOrDefault(base).ifBlank { base }
        val resolvedName = customName.trim()
            .ifBlank { manifest?.displayName.orEmpty() }
            .ifBlank { hostFallback }

        val existing = existingId?.let { id -> _addons.value.firstOrNull { it.id == id } }
            ?: _addons.value.firstOrNull { it.baseUrl.equals(base, ignoreCase = true) }

        val status = when {
            check.requiresAuth -> AddonHealthStatus.AUTH_REQUIRED
            check.isOnline -> AddonHealthStatus.ONLINE
            check.statusCode > 0 -> AddonHealthStatus.ERROR
            else -> AddonHealthStatus.UNREACHABLE
        }

        val addon = BitChordAddon(
            id = existing?.id ?: UUID.randomUUID().toString(),
            name = resolvedName,
            baseUrl = base,
            version = manifest?.version ?: existing?.version.orEmpty(),
            enabled = existing?.enabled ?: true,
            allowDownloads = manifest?.allowDownloads ?: existing?.allowDownloads ?: true,
            checkValidLossless = manifest?.checkValidLossless ?: existing?.checkValidLossless ?: false,
            requiresBitChordAuth = check.requiresAuth || (manifest?.requiresBitChordAuth == true),
            pickedQuality = existing?.pickedQuality?.takeIf { q ->
                manifest?.qualityOptions.isNullOrEmpty() || manifest!!.qualityOptions.any { it.value == q }
            } ?: manifest?.qualityOptions?.firstOrNull()?.value,
            qualityOptions = manifest?.qualityOptions ?: existing?.qualityOptions.orEmpty(),
            settingsDefaults = manifest?.settings?.associate { it.key to it.defaultValue } ?: existing?.settingsDefaults.orEmpty(),
            healthStatus = status,
            healthMessage = check.message,
            lastLatencyMs = check.latencyMs,
            lastCheckedAt = System.currentTimeMillis(),
            manifestless = check.usedSearchProbe
        )

        initialLoadJob.join()
        val current = _addons.value.toMutableList()
        val idx = current.indexOfFirst { it.id == addon.id }
        if (idx >= 0) current[idx] = addon else current.add(addon)
        _addons.value = current
        saveToDisk(current)
        AddonResult.Success(addon)
    }

    suspend fun refreshHealth(addonId: String): AddonConnectionResult? = withContext(Dispatchers.IO) {
        val target = _addons.value.firstOrNull { it.id == addonId } ?: return@withContext null
        val check = testConnection(target.baseUrl)
        val manifest = check.manifest
        val status = when {
            check.requiresAuth -> AddonHealthStatus.AUTH_REQUIRED
            check.isOnline -> AddonHealthStatus.ONLINE
            check.statusCode > 0 -> AddonHealthStatus.ERROR
            else -> AddonHealthStatus.UNREACHABLE
        }
        val updated = _addons.value.map { a ->
            if (a.id != addonId) a else a.copy(
                name = if (a.name.isBlank() && !manifest?.displayName.isNullOrBlank()) manifest!!.displayName else a.name,
                version = manifest?.version?.ifBlank { a.version } ?: a.version,
                allowDownloads = manifest?.allowDownloads ?: a.allowDownloads,
                checkValidLossless = manifest?.checkValidLossless ?: a.checkValidLossless,
                requiresBitChordAuth = check.requiresAuth || (manifest?.requiresBitChordAuth == true),
                qualityOptions = manifest?.qualityOptions?.ifEmpty { a.qualityOptions } ?: a.qualityOptions,
                settingsDefaults = manifest?.settings?.associate { it.key to it.defaultValue }?.ifEmpty { a.settingsDefaults } ?: a.settingsDefaults,
                healthStatus = status,
                healthMessage = check.message,
                lastLatencyMs = check.latencyMs,
                lastCheckedAt = System.currentTimeMillis(),
                manifestless = check.usedSearchProbe
            )
        }
        _addons.value = updated
        saveToDisk(updated)
        check
    }

    suspend fun recordHealthFailure(addonId: String, status: AddonHealthStatus, message: String) =
        withContext(Dispatchers.IO) {
            val updated = _addons.value.map {
                if (it.id == addonId) it.copy(
                    healthStatus = status,
                    healthMessage = message,
                    lastCheckedAt = System.currentTimeMillis()
                ) else it
            }
            _addons.value = updated
            saveToDisk(updated)
        }

    suspend fun toggleEnabled(addonId: String, enabled: Boolean) = withContext(Dispatchers.IO) {
        initialLoadJob.join()
        val updated = _addons.value.map { if (it.id == addonId) it.copy(enabled = enabled) else it }
        _addons.value = updated
        saveToDisk(updated)
    }

    suspend fun updateQuality(addonId: String, qualityValue: String) = withContext(Dispatchers.IO) {
        initialLoadJob.join()
        val updated = _addons.value.map { if (it.id == addonId) it.copy(pickedQuality = qualityValue) else it }
        _addons.value = updated
        saveToDisk(updated)
    }

    suspend fun moveAddon(addonId: String, delta: Int) = withContext(Dispatchers.IO) {
        initialLoadJob.join()
        val list = _addons.value.toMutableList()
        val idx = list.indexOfFirst { it.id == addonId }
        if (idx < 0) return@withContext
        val targetIdx = (idx + delta).coerceIn(0, list.lastIndex)
        if (idx == targetIdx) return@withContext
        val item = list.removeAt(idx)
        list.add(targetIdx, item)
        _addons.value = list
        saveToDisk(list)
    }

    suspend fun removeAddon(addonId: String) = withContext(Dispatchers.IO) {
        initialLoadJob.join()
        val updated = _addons.value.filterNot { it.id == addonId }
        _addons.value = updated
        saveToDisk(updated)
    }

    private data class HttpResp(val code: Int, val body: String, val wwwAuth: String, val error: String)

    private fun httpGet(url: String, timeoutMs: Int): HttpResp {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                instanceFollowRedirects = true
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "Nivak/1.0 (Addon Client)")
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            val wwwAuth = conn.getHeaderField("WWW-Authenticate").orEmpty()
            HttpResp(code = code, body = body, wwwAuth = wwwAuth, error = if (code !in 200..299) "HTTP $code" else "")
        } catch (e: Throwable) {
            HttpResp(
                code = 0,
                body = "",
                wwwAuth = "",
                error = e.message?.trim()?.takeIf { it.isNotBlank() && !it.equals("null", true) } ?: "Connection failed"
            )
        } finally {
            conn?.disconnect()
        }
    }

    private fun saveToDisk(list: List<BitChordAddon>) {
        runCatching {
            val arr = JSONArray()
            list.forEach { a ->
                val qArr = JSONArray()
                a.qualityOptions.forEach { q ->
                    qArr.put(JSONObject().put("value", q.value).put("label", q.label))
                }
                val defObj = JSONObject()
                a.settingsDefaults.forEach { (k, v) -> defObj.put(k, v) }
                arr.put(
                    JSONObject()
                        .put("id", a.id)
                        .put("name", a.name)
                        .put("baseUrl", a.baseUrl)
                        .put("version", a.version)
                        .put("enabled", a.enabled)
                        .put("allowDownloads", a.allowDownloads)
                        .put("checkValidLossless", a.checkValidLossless)
                        .put("requiresBitChordAuth", a.requiresBitChordAuth)
                        .put("pickedQuality", a.pickedQuality ?: "")
                        .put("qualityOptions", qArr)
                        .put("settingsDefaults", defObj)
                        .put("healthStatus", a.healthStatus.name)
                        .put("healthMessage", a.healthMessage)
                        .put("lastLatencyMs", a.lastLatencyMs)
                        .put("lastCheckedAt", a.lastCheckedAt)
                        .put("manifestless", a.manifestless)
                )
            }
            addonsFile.writeText(arr.toString(), Charsets.UTF_8)
        }
    }

    private fun loadFromDisk(): List<BitChordAddon> = runCatching {
        if (!addonsFile.exists() || addonsFile.length() == 0L) return@runCatching emptyList()
        val arr = JSONArray(addonsFile.readText(Charsets.UTF_8))
        buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val baseUrl = o.optString("baseUrl").trim()
                if (baseUrl.isBlank()) continue
                val qArr = o.optJSONArray("qualityOptions")
                val qOpts = if (qArr != null) {
                    buildList {
                        for (j in 0 until qArr.length()) {
                            val q = qArr.optJSONObject(j) ?: continue
                            val v = q.optString("value").trim()
                            if (v.isNotBlank()) add(AddonQualityOption(v, q.optString("label").ifBlank { v }))
                        }
                    }
                } else emptyList()
                val defObj = o.optJSONObject("settingsDefaults")
                val defaults = buildMap {
                    if (defObj != null) {
                        val keys = defObj.keys()
                        while (keys.hasNext()) {
                            val k = keys.next()
                            put(k, defObj.optString(k))
                        }
                    }
                }
                add(
                    BitChordAddon(
                        id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
                        name = o.optString("name"),
                        baseUrl = baseUrl,
                        version = o.optString("version"),
                        enabled = o.optBoolean("enabled", true),
                        allowDownloads = o.optBoolean("allowDownloads", true),
                        checkValidLossless = o.optBoolean("checkValidLossless", false),
                        requiresBitChordAuth = o.optBoolean("requiresBitChordAuth", false),
                        pickedQuality = o.optString("pickedQuality").takeIf { it.isNotBlank() },
                        qualityOptions = qOpts,
                        settingsDefaults = defaults,
                        healthStatus = runCatching { AddonHealthStatus.valueOf(o.optString("healthStatus")) }
                            .getOrDefault(AddonHealthStatus.UNKNOWN),
                        healthMessage = o.optString("healthMessage"),
                        lastLatencyMs = o.optLong("lastLatencyMs", 0L),
                        lastCheckedAt = o.optLong("lastCheckedAt", 0L),
                        manifestless = o.optBoolean("manifestless", false)
                    )
                )
            }
        }
    }.getOrDefault(emptyList())
}
