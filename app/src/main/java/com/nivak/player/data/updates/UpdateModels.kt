package com.nivak.player.data.updates

data class ReleaseAsset(
    val name: String,
    val downloadUrl: String,
    val sizeBytes: Long,
    val sha256Digest: String? = null,
    val contentType: String = ""
)

data class AppReleaseInfo(
    val tagName: String,
    val versionName: String,
    val parsedVersionCode: Int? = null,
    val changelog: String,
    val htmlUrl: String,
    val publishedAt: String,
    val assets: List<ReleaseAsset>,
    val matchedAsset: ReleaseAsset?
)

data class AnnouncementItem(
    val id: String,
    val title: String,
    val message: String,
    val date: String,
    val link: String? = null
)

data class ApkVerificationSummary(
    val sizeVerified: Boolean,
    val sha256Verified: Boolean,
    val packageNameVerified: Boolean,
    val signingKeyVerified: Boolean,
    val archiveVersionCode: Long = 0L,
    val archiveVersionName: String? = null,
    val errorMessage: String? = null
) {
    val allPassed: Boolean
        get() = sizeVerified && sha256Verified && packageNameVerified && signingKeyVerified && errorMessage == null
}

data class UpdateUiState(
    val currentVersionName: String = "",
    val currentVersionCode: Long = 0L,
    val devicePrimaryAbi: String = "",
    val isChecking: Boolean = false,
    val hasChecked: Boolean = false,
    val checkError: String? = null,
    val latestRelease: AppReleaseInfo? = null,
    val isUpdateAvailable: Boolean = false,
    val selectedAsset: ReleaseAsset? = null,
    val isDownloading: Boolean = false,
    val downloadProgress: Float = 0f,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val verifiedApkPath: String? = null,
    val verificationSummary: ApkVerificationSummary? = null,
    val verificationError: String? = null,
    val needsInstallPermission: Boolean = false,
    val lastCheckedAtMs: Long = 0L
)

data class AnnouncementsUiState(
    val items: List<AnnouncementItem> = emptyList(),
    val readIds: Set<String> = emptySet(),
    val isChecking: Boolean = false,
    val lastError: String? = null,
    val lastCheckedAtMs: Long = 0L
) {
    val unreadCount: Int
        get() = items.count { it.id !in readIds }
}
