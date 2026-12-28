package com.nivak.player.data.updates

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest
import java.util.Locale

/**
 * Verifies downloaded update APKs strictly before invoking Android's package installer:
 * 1. Exact byte size check
 * 2. SHA-256 hash check
 * 3. Archive package name & versionCode check
 * 4. Signing certificate SHA-256 digest match against the currently installed app
 */
object ApkVerifier {

    fun verifyDownloadedApk(
        context: Context,
        apkFile: File,
        expectedSizeBytes: Long,
        expectedSha256Hex: String?
    ): ApkVerificationSummary {
        val fileResult = verifyApkFileIntegrity(apkFile, expectedSizeBytes, expectedSha256Hex)
        if (!fileResult.first || !fileResult.second) {
            val msg = when {
                !fileResult.first -> "File size mismatch (expected $expectedSizeBytes bytes, got ${apkFile.length()})."
                expectedSha256Hex.isNullOrBlank() -> "Missing SHA-256 checksum on release asset; refusing to install."
                else -> "SHA-256 checksum mismatch; download may be corrupted or modified."
            }
            return ApkVerificationSummary(
                sizeVerified = fileResult.first,
                sha256Verified = fileResult.second,
                packageNameVerified = false,
                signingKeyVerified = false,
                errorMessage = msg
            )
        }

        val pm = context.packageManager
        val installedPackageName = context.packageName
        val installedInfo = getInstalledPackageInfo(pm, installedPackageName)
            ?: return ApkVerificationSummary(
                sizeVerified = true,
                sha256Verified = true,
                packageNameVerified = false,
                signingKeyVerified = false,
                errorMessage = "Unable to inspect installed app signature."
            )

        val archiveInfo = getArchivePackageInfo(pm, apkFile.absolutePath)
            ?: return ApkVerificationSummary(
                sizeVerified = true,
                sha256Verified = true,
                packageNameVerified = false,
                signingKeyVerified = false,
                errorMessage = "Downloaded file is not a valid Android APK."
            )

        val installedVersionCode = getVersionCodeCompat(installedInfo)
        val archiveVersionCode = getVersionCodeCompat(archiveInfo)
        val installedCerts = extractCertSha256Hexes(installedInfo)
        val archiveCerts = extractCertSha256Hexes(archiveInfo)

        val compatError = verifyArchiveUpgradeCompatibility(
            installedPackage = installedPackageName,
            installedVersionCode = installedVersionCode,
            installedCertSha256s = installedCerts,
            archivePackage = archiveInfo.packageName.orEmpty(),
            archiveVersionCode = archiveVersionCode,
            archiveCertSha256s = archiveCerts
        )
        val pkgOk = archiveInfo.packageName == installedPackageName
        val sigOk = installedCerts.isNotEmpty() && installedCerts.any { it in archiveCerts }

        return ApkVerificationSummary(
            sizeVerified = true,
            sha256Verified = true,
            packageNameVerified = pkgOk,
            signingKeyVerified = sigOk,
            archiveVersionCode = archiveVersionCode,
            archiveVersionName = archiveInfo.versionName,
            errorMessage = compatError
        )
    }

    /**
     * Pure-JVM check of file size and SHA-256 digest. Fails closed when expected values are missing.
     * Returns `(sizeOk, shaOk)`.
     */
    internal fun verifyApkFileIntegrity(
        file: File,
        expectedSizeBytes: Long,
        expectedSha256Hex: String?
    ): Pair<Boolean, Boolean> {
        if (!file.exists() || !file.isFile || file.length() <= 0L) return false to false
        val sizeOk = expectedSizeBytes > 0L && file.length() == expectedSizeBytes
        val cleanExpected = UpdateMetadataParser.extractSha256Hex(expectedSha256Hex) ?: return sizeOk to false
        val actualHex = runCatching { computeFileSha256(file) }.getOrNull() ?: return sizeOk to false
        return sizeOk to actualHex.equals(cleanExpected, ignoreCase = true)
    }

    /**
     * Pure-JVM upgrade compatibility validation:
     * ensures matching package ID, non-downgrade versionCode, and matching signing certificate.
     */
    internal fun verifyArchiveUpgradeCompatibility(
        installedPackage: String,
        installedVersionCode: Long,
        installedCertSha256s: Set<String>,
        archivePackage: String,
        archiveVersionCode: Long,
        archiveCertSha256s: Set<String>
    ): String? {
        if (archivePackage.isBlank() || archivePackage != installedPackage) {
            return "Package name mismatch ($archivePackage != $installedPackage)."
        }
        if (archiveVersionCode < installedVersionCode) {
            return "APK versionCode ($archiveVersionCode) is older than installed ($installedVersionCode)."
        }
        if (installedCertSha256s.isEmpty() || archiveCertSha256s.isEmpty()) {
            return "Unable to verify APK signing certificate."
        }
        if (installedCertSha256s.none { it in archiveCertSha256s }) {
            return "Signing key mismatch: APK is not signed with Nivak Player's release key."
        }
        return null
    }

    fun computeFileSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(32 * 1024)
        FileInputStream(file).use { inp ->
            while (true) {
                val read = inp.read(buf)
                if (read <= 0) break
                digest.update(buf, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(Locale.US, it) }
    }

    fun canRequestPackageInstalls(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching { context.packageManager.canRequestPackageInstalls() }.getOrDefault(false)
        } else true

    fun launchUnknownAppSourcesSettings(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        val intent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun launchApkInstaller(context: Context, apkFile: File): Boolean {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun readApkArchiveVersionCode(context: Context, apkFile: File): Long? {
        if (!apkFile.exists() || !apkFile.isFile) return null
        val info = getArchivePackageInfo(context.packageManager, apkFile.absolutePath) ?: return null
        return getVersionCodeCompat(info)
    }

    @Suppress("DEPRECATION")
    private fun getInstalledPackageInfo(pm: PackageManager, packageName: String): PackageInfo? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong()))
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pm.getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES)
        } else {
            pm.getPackageInfo(packageName, PackageManager.GET_SIGNATURES)
        }
    }.getOrNull()

    @Suppress("DEPRECATION")
    private fun getArchivePackageInfo(pm: PackageManager, apkPath: String): PackageInfo? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageArchiveInfo(apkPath, PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong()))
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pm.getPackageArchiveInfo(apkPath, PackageManager.GET_SIGNING_CERTIFICATES)
        } else {
            pm.getPackageArchiveInfo(apkPath, PackageManager.GET_SIGNATURES)
        }
    }.getOrNull()

    @Suppress("DEPRECATION")
    private fun getVersionCodeCompat(info: PackageInfo): Long =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode else info.versionCode.toLong()

    @Suppress("DEPRECATION")
    private fun extractCertSha256Hexes(info: PackageInfo): Set<String> {
        val sigs: Array<Signature> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signingInfo = info.signingInfo ?: return emptySet()
            if (signingInfo.hasMultipleSigners()) signingInfo.apkContentsSigners else signingInfo.signingCertificateHistory
        } else {
            info.signatures ?: emptyArray()
        }
        val sha256 = MessageDigest.getInstance("SHA-256")
        return sigs.mapNotNull { sig ->
            runCatching {
                sha256.digest(sig.toByteArray()).joinToString("") { "%02x".format(Locale.US, it) }
            }.getOrNull()
        }.toSet()
    }
}
