package com.nivak.player.data.updates

import android.Manifest
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.nivak.player.BuildConfig
import com.nivak.player.MainActivity
import com.nivak.player.NivakApplication
import com.nivak.player.R
import com.nivak.player.data.preferences.SettingsDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Unauthenticated public GitHub client for Nivak Player releases & announcements (`Not-Ybhav/Nivak-Music`).
 * Never stores or transmits any GitHub tokens or admin secrets.
 */
@Singleton
class UpdatesAndAnnouncementsRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsDataStore: SettingsDataStore
) {
    private val okHttp: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    private val updatesDir: File by lazy {
        File(context.cacheDir, "updates").apply { mkdirs() }
    }
    private val announcementsCacheFile: File by lazy {
        File(context.cacheDir, "announcements_cache.json")
    }

    private val _updateState = MutableStateFlow(
        UpdateUiState(
            currentVersionName = BuildConfig.VERSION_NAME,
            currentVersionCode = BuildConfig.VERSION_CODE.toLong(),
            devicePrimaryAbi = Build.SUPPORTED_ABIS.firstOrNull().orEmpty(),
            needsInstallPermission = !ApkVerifier.canRequestPackageInstalls(context)
        )
    )
    val updateUiState: StateFlow<UpdateUiState> = _updateState.asStateFlow()

    private val _announcementsState = MutableStateFlow(AnnouncementsUiState())
    val announcementsUiState: StateFlow<AnnouncementsUiState> = _announcementsState.asStateFlow()

    suspend fun cleanupInstalledUpdateApks() = withContext(Dispatchers.IO) {
        if (_updateState.value.isDownloading) return@withContext
        val installedCode = BuildConfig.VERSION_CODE.toLong()
        val files = runCatching { updatesDir.listFiles()?.toList().orEmpty() }.getOrDefault(emptyList())
        if (files.isEmpty()) return@withContext
        val now = System.currentTimeMillis()
        var removedCurrentVerified = false
        val currentVerifiedPath = _updateState.value.verifiedApkPath
        for (file in files) {
            if (!file.isFile) continue
            val archiveCode = ApkVerifier.readApkArchiveVersionCode(context, file)
            val isAlreadyInstalled = archiveCode != null && archiveCode <= installedCode
            val isStaleCorrupt = archiveCode == null && (now - file.lastModified() > 5 * 60 * 1000L)
            if (isAlreadyInstalled || isStaleCorrupt) {
                runCatching {
                    if (file.delete() && file.absolutePath == currentVerifiedPath) {
                        removedCurrentVerified = true
                    }
                }
            }
        }
        if (removedCurrentVerified) {
            _updateState.value = _updateState.value.copy(
                verifiedApkPath = null,
                verificationSummary = null
            )
        }
    }

    suspend fun loadCachedAnnouncements() = withContext(Dispatchers.IO) {
        cleanupInstalledUpdateApks()
        val readIds = settingsDataStore.readAnnouncementIds.first()
        val cachedJson = runCatching {
            announcementsCacheFile.takeIf { it.exists() }?.readText(Charsets.UTF_8)
        }.getOrNull()
        val items = if (!cachedJson.isNullOrBlank()) {
            UpdateMetadataParser.parseAnnouncementsJson(cachedJson)
        } else emptyList()
        _announcementsState.value = _announcementsState.value.copy(
            items = items,
            readIds = readIds
        )
    }

    suspend fun checkForUpdates(notifyIfNew: Boolean = true): AppReleaseInfo? = withContext(Dispatchers.IO) {
        cleanupInstalledUpdateApks()
        _updateState.value = _updateState.value.copy(
            isChecking = true,
            checkError = null,
            needsInstallPermission = !ApkVerifier.canRequestPackageInstalls(context)
        )
        runCatching {
            val req = Request.Builder()
                .url(RELEASES_LATEST_API_URL)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "NivakPlayer/${BuildConfig.VERSION_NAME}")
                .get()
                .build()
            val releaseJson = okHttp.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("GitHub returned HTTP ${resp.code}")
                resp.body?.string().orEmpty()
            }

            // Load companion checksum file (.sha256 / checksums.txt) when GitHub asset.digest isn't present
            val checksumMap = LinkedHashMap<String, String>()
            for (comp in UpdateMetadataParser.findChecksumCompanionAssets(releaseJson)) {
                runCatching {
                    val cReq = Request.Builder()
                        .url(comp.downloadUrl)
                        .header("User-Agent", "NivakPlayer/${BuildConfig.VERSION_NAME}")
                        .get()
                        .build()
                    okHttp.newCall(cReq).execute().use { cResp ->
                        if (cResp.isSuccessful) {
                            val txt = cResp.body?.string().orEmpty()
                            checksumMap.putAll(UpdateMetadataParser.parseChecksumsText(txt))
                            // Support single-file "<asset>.apk.sha256" containing only one 64-hex hash
                            if (comp.name.endsWith(".sha256", ignoreCase = true)) {
                                val targetApk = comp.name.removeSuffix(".sha256").removeSuffix(".SHA256").lowercase()
                                UpdateMetadataParser.extractSha256Hex(txt.trim().substringBefore(' '))?.let { h ->
                                    if (targetApk.endsWith(".apk")) checksumMap.putIfAbsent(targetApk, h)
                                }
                            }
                        }
                    }
                }
            }

            val parsed = UpdateMetadataParser.parseReleaseJson(
                rawJson = releaseJson,
                supportedAbis = Build.SUPPORTED_ABIS.toList(),
                companionChecksums = checksumMap
            ) ?: error("Unable to parse GitHub release metadata.")

            val isNewer = UpdateMetadataParser.isNewerRelease(
                latestVersionName = parsed.versionName,
                latestVersionCode = parsed.parsedVersionCode,
                currentVersionName = BuildConfig.VERSION_NAME,
                currentVersionCode = BuildConfig.VERSION_CODE.toLong()
            )
            val selected = parsed.matchedAsset

            _updateState.value = _updateState.value.copy(
                isChecking = false,
                hasChecked = true,
                checkError = null,
                latestRelease = parsed,
                isUpdateAvailable = isNewer,
                selectedAsset = selected,
                lastCheckedAtMs = System.currentTimeMillis(),
                needsInstallPermission = !ApkVerifier.canRequestPackageInstalls(context)
            )
            if (notifyIfNew && isNewer && parsed.tagName.isNotBlank()) {
                val lastNotifiedTag = settingsDataStore.notifiedReleaseTag.first()
                if (!lastNotifiedTag.equals(parsed.tagName, ignoreCase = true)) {
                    settingsDataStore.setNotifiedReleaseTag(parsed.tagName)
                    if (canPostNotifications()) {
                        postUpdateNotification(parsed)
                    }
                }
            }
            parsed
        }.getOrElse { err ->
            _updateState.value = _updateState.value.copy(
                isChecking = false,
                hasChecked = true,
                checkError = err.localizedMessage ?: "Failed to check for updates"
            )
            null
        }
    }

    fun selectApkAsset(asset: ReleaseAsset) {
        _updateState.value = _updateState.value.copy(
            selectedAsset = asset,
            verifiedApkPath = null,
            verificationSummary = null,
            verificationError = null,
            downloadProgress = 0f,
            downloadedBytes = 0L,
            totalBytes = 0L
        )
    }

    fun refreshInstallPermissionState() {
        val currentPath = _updateState.value.verifiedApkPath
        var clearVerified = false
        if (!currentPath.isNullOrBlank() && !_updateState.value.isDownloading) {
            val file = File(currentPath)
            val archiveCode = ApkVerifier.readApkArchiveVersionCode(context, file)
            if (!file.exists() || (archiveCode != null && archiveCode <= BuildConfig.VERSION_CODE.toLong())) {
                runCatching { file.delete() }
                clearVerified = true
            }
        }
        _updateState.value = _updateState.value.copy(
            needsInstallPermission = !ApkVerifier.canRequestPackageInstalls(context),
            verifiedApkPath = if (clearVerified) null else _updateState.value.verifiedApkPath,
            verificationSummary = if (clearVerified) null else _updateState.value.verificationSummary
        )
    }

    suspend fun downloadAndVerifySelectedApk(): ApkVerificationSummary? = withContext(Dispatchers.IO) {
        val asset = _updateState.value.selectedAsset ?: return@withContext null
        _updateState.value = _updateState.value.copy(
            isDownloading = true,
            downloadProgress = 0f,
            downloadedBytes = 0L,
            totalBytes = asset.sizeBytes,
            verifiedApkPath = null,
            verificationSummary = null,
            verificationError = null,
            needsInstallPermission = !ApkVerifier.canRequestPackageInstalls(context)
        )

        // Clean older cached update APKs before downloading
        runCatching { updatesDir.listFiles()?.forEach { it.delete() } }
        val safeName = asset.name.replace(Regex("""[^A-Za-z0-9._-]"""), "_")
        val destFile = File(updatesDir, safeName)

        return@withContext runCatching {
            val req = Request.Builder()
                .url(asset.downloadUrl)
                .header("Accept", "application/octet-stream")
                .header("User-Agent", "NivakPlayer/${BuildConfig.VERSION_NAME}")
                .get()
                .build()
            okHttp.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("Download failed (HTTP ${resp.code})")
                val body = resp.body ?: error("Empty download response")
                val total = if (asset.sizeBytes > 0L) asset.sizeBytes else body.contentLength().coerceAtLeast(0L)
                val buf = ByteArray(32 * 1024)
                var copied = 0L
                var lastEmit = 0L
                body.byteStream().use { inp ->
                    FileOutputStream(destFile).use { out ->
                        while (true) {
                            val read = inp.read(buf)
                            if (read <= 0) break
                            out.write(buf, 0, read)
                            copied += read
                            val now = System.currentTimeMillis()
                            if (now - lastEmit >= 100L || (total > 0L && copied >= total)) {
                                lastEmit = now
                                val pct = if (total > 0L) (copied.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
                                _updateState.value = _updateState.value.copy(
                                    downloadProgress = pct,
                                    downloadedBytes = copied,
                                    totalBytes = total
                                )
                            }
                        }
                        out.flush()
                    }
                }
            }

            val summary = ApkVerifier.verifyDownloadedApk(
                context = context,
                apkFile = destFile,
                expectedSizeBytes = asset.sizeBytes,
                expectedSha256Hex = asset.sha256Digest
            )
            if (!summary.allPassed) {
                runCatching { destFile.delete() }
                _updateState.value = _updateState.value.copy(
                    isDownloading = false,
                    downloadProgress = 0f,
                    verificationSummary = summary,
                    verificationError = summary.errorMessage ?: "APK verification failed."
                )
            } else {
                _updateState.value = _updateState.value.copy(
                    isDownloading = false,
                    downloadProgress = 1f,
                    verifiedApkPath = destFile.absolutePath,
                    verificationSummary = summary,
                    verificationError = null,
                    needsInstallPermission = !ApkVerifier.canRequestPackageInstalls(context)
                )
            }
            summary
        }.getOrElse { err ->
            runCatching { destFile.delete() }
            _updateState.value = _updateState.value.copy(
                isDownloading = false,
                downloadProgress = 0f,
                verificationError = err.localizedMessage ?: "Failed to download APK"
            )
            null
        }
    }

    fun installVerifiedApkOrRequestPermission(): Boolean {
        val path = _updateState.value.verifiedApkPath ?: return false
        val file = File(path)
        if (!file.exists()) {
            _updateState.value = _updateState.value.copy(
                verifiedApkPath = null,
                verificationError = "Verified APK missing; please download again."
            )
            return false
        }
        val asset = _updateState.value.selectedAsset
        if (asset != null) {
            val recheck = ApkVerifier.verifyDownloadedApk(context, file, asset.sizeBytes, asset.sha256Digest)
            if (!recheck.allPassed) {
                runCatching { file.delete() }
                _updateState.value = _updateState.value.copy(
                    verifiedApkPath = null,
                    verificationSummary = recheck,
                    verificationError = recheck.errorMessage ?: "APK verification failed."
                )
                return false
            }
        }
        if (!ApkVerifier.canRequestPackageInstalls(context)) {
            _updateState.value = _updateState.value.copy(needsInstallPermission = true)
            return ApkVerifier.launchUnknownAppSourcesSettings(context)
        }
        _updateState.value = _updateState.value.copy(needsInstallPermission = false)
        return ApkVerifier.launchApkInstaller(context, file)
    }

    suspend fun checkAnnouncements(notifyIfNew: Boolean = true): List<AnnouncementItem> = withContext(Dispatchers.IO) {
        val existingRead = settingsDataStore.readAnnouncementIds.first()
        _announcementsState.value = _announcementsState.value.copy(
            isChecking = true,
            lastError = null,
            readIds = existingRead
        )
        runCatching {
            val req = Request.Builder()
                .url(ANNOUNCEMENTS_RAW_URL)
                .header("Accept", "application/json")
                .header("Cache-Control", "no-cache")
                .header("User-Agent", "NivakPlayer/${BuildConfig.VERSION_NAME}")
                .get()
                .build()
            val body = okHttp.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code}")
                resp.body?.string().orEmpty()
            }
            val parsed = UpdateMetadataParser.parseAnnouncementsJson(body)
            runCatching { announcementsCacheFile.writeText(body, Charsets.UTF_8) }

            val readIds = settingsDataStore.readAnnouncementIds.first()
            _announcementsState.value = _announcementsState.value.copy(
                items = parsed,
                readIds = readIds,
                isChecking = false,
                lastError = null,
                lastCheckedAtMs = System.currentTimeMillis()
            )

            if (notifyIfNew) {
                val notifiedIds = settingsDataStore.notifiedAnnouncementIds.first()
                val newOnes = parsed.filter { it.id !in readIds && it.id !in notifiedIds }
                if (newOnes.isNotEmpty()) {
                    settingsDataStore.addNotifiedAnnouncementIds(newOnes.map { it.id }.toSet())
                    if (canPostNotifications()) {
                        newOnes.forEach { postAnnouncementNotification(it) }
                    }
                }
            }
            parsed
        }.getOrElse { err ->
            val cached = runCatching {
                announcementsCacheFile.takeIf { it.exists() }?.readText(Charsets.UTF_8)
            }.getOrNull()?.let { UpdateMetadataParser.parseAnnouncementsJson(it) }.orEmpty()
            _announcementsState.value = _announcementsState.value.copy(
                items = _announcementsState.value.items.ifEmpty { cached },
                readIds = existingRead,
                isChecking = false,
                lastError = err.localizedMessage ?: "Failed to load announcements"
            )
            cached
        }
    }

    suspend fun markAnnouncementRead(id: String) {
        settingsDataStore.markAnnouncementRead(id)
        val updated = settingsDataStore.readAnnouncementIds.first()
        _announcementsState.value = _announcementsState.value.copy(readIds = updated)
    }

    suspend fun markAllAnnouncementsRead() {
        val allIds = _announcementsState.value.items.map { it.id }.toSet()
        if (allIds.isNotEmpty()) {
            settingsDataStore.markAnnouncementsRead(allIds)
            val updated = settingsDataStore.readAnnouncementIds.first()
            _announcementsState.value = _announcementsState.value.copy(readIds = updated)
        }
    }

    private fun canPostNotifications(): Boolean {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return false
        if (!nm.areNotificationsEnabled()) return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else true
    }

    private fun postAnnouncementNotification(item: AnnouncementItem) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_ANNOUNCEMENTS, true)
        }
        val pi = PendingIntent.getActivity(
            context,
            item.id.hashCode(),
            openIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification = NotificationCompat.Builder(context, NivakApplication.ANNOUNCEMENTS_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_nivak_launcher)
            .setContentTitle(item.title)
            .setContentText(item.message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(item.message))
            .setAutoCancel(true)
            .setContentIntent(pi)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        runCatching { nm.notify(7200 + (item.id.hashCode() and 0x0FFF), notification) }
    }

    private fun postUpdateNotification(release: AppReleaseInfo) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_ANNOUNCEMENTS, true)
        }
        val pi = PendingIntent.getActivity(
            context,
            release.tagName.hashCode(),
            openIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val versionLabel = release.versionName.ifBlank { release.tagName }
        val summary = "Nivak $versionLabel is ready to install. Open Settings to update."
        val notification = NotificationCompat.Builder(context, NivakApplication.ANNOUNCEMENTS_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_nivak_launcher)
            .setContentTitle("Nivak Update Available ($versionLabel)")
            .setContentText(summary)
            .setStyle(NotificationCompat.BigTextStyle().bigText(summary))
            .setAutoCancel(true)
            .setContentIntent(pi)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        runCatching { nm.notify(7100 + (release.tagName.hashCode() and 0x0FFF), notification) }
    }

    companion object {
        const val EXTRA_OPEN_ANNOUNCEMENTS = "extra_open_announcements"
        const val REPO_OWNER = "Not-Ybhav"
        const val REPO_NAME = "Nivak-Music"
        const val RELEASES_HTML_URL =
            "https://github.com/$REPO_OWNER/$REPO_NAME/releases"
        const val RELEASES_LATEST_API_URL =
            "https://api.github.com/repos/$REPO_OWNER/$REPO_NAME/releases/latest"
        const val ANNOUNCEMENTS_RAW_URL =
            "https://raw.githubusercontent.com/$REPO_OWNER/$REPO_NAME/main/announcements.json"
    }
}
