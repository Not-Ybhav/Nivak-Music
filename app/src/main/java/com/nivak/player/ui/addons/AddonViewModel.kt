package com.nivak.player.ui.addons

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nivak.player.data.addons.AddonAlbumDetails
import com.nivak.player.data.addons.AddonClient
import com.nivak.player.data.addons.AddonDownloadManager
import com.nivak.player.data.addons.AddonDownloadTask
import com.nivak.player.data.addons.AddonFormatOption
import com.nivak.player.data.addons.AddonRegistry
import com.nivak.player.data.addons.AddonRegistryEntry
import com.nivak.player.data.addons.AddonRepository
import com.nivak.player.data.addons.AddonResult
import com.nivak.player.data.addons.AddonSearchAlbum
import com.nivak.player.data.addons.AddonSearchResults
import com.nivak.player.data.addons.AddonSearchTrack
import com.nivak.player.data.addons.AddonSourceType
import com.nivak.player.data.addons.AddonTemplate
import com.nivak.player.data.addons.InstalledAddon
import com.nivak.player.data.preferences.SettingsDataStore
import com.nivak.player.player.PlaybackController
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class FormatPickerTarget(
    val addon: InstalledAddon,
    val title: String,
    val subtitle: String,
    val artworkUrl: String?,
    val formats: List<AddonFormatOption>,
    val isLoadingFormats: Boolean = false,
    val track: AddonSearchTrack? = null,
    val albumDetails: AddonAlbumDetails? = null
)

data class OnlineAlbumModalState(
    val addon: InstalledAddon,
    val album: AddonSearchAlbum,
    val details: AddonAlbumDetails? = null,
    val isLoading: Boolean = true,
    val error: String? = null
)

@HiltViewModel
class AddonViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val addonRepository: AddonRepository,
    private val addonClient: AddonClient,
    private val downloadManager: AddonDownloadManager,
    private val settingsDataStore: SettingsDataStore,
    private val playbackController: PlaybackController
) : ViewModel() {

    val registries: StateFlow<List<AddonRegistry>> = addonRepository.registries
    val installedAddons: StateFlow<List<InstalledAddon>> = addonRepository.installedAddons
    val downloadTasks: StateFlow<List<AddonDownloadTask>> = downloadManager.tasks

    val downloadDirLabel: StateFlow<String> = settingsDataStore.settings
        .map { it.addonDownloadDirLabel }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _installingId = MutableStateFlow<String?>(null)
    val installingId: StateFlow<String?> = _installingId.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _isSearchingOnline = MutableStateFlow(false)
    val isSearchingOnline: StateFlow<Boolean> = _isSearchingOnline.asStateFlow()

    private val _onlineResults = MutableStateFlow(AddonSearchResults())
    val onlineResults: StateFlow<AddonSearchResults> = _onlineResults.asStateFlow()

    private val _onlineSearchMode = MutableStateFlow(false)
    val onlineSearchMode: StateFlow<Boolean> = _onlineSearchMode.asStateFlow()

    private val _formatPickerTarget = MutableStateFlow<FormatPickerTarget?>(null)
    val formatPickerTarget: StateFlow<FormatPickerTarget?> = _formatPickerTarget.asStateFlow()

    private val _albumModalState = MutableStateFlow<OnlineAlbumModalState?>(null)
    val albumModalState: StateFlow<OnlineAlbumModalState?> = _albumModalState.asStateFlow()

    private var onlineSearchJob: Job? = null

    fun setOnlineSearchMode(enabled: Boolean) {
        _onlineSearchMode.value = enabled
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun addSourceUrl(rawUrl: String) {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank()) {
            _statusMessage.value = "Paste a JSON, GitHub repo, or .sflx URL."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val res = addonRepository.addSourceUrl(trimmed)
            _isBusy.value = false
            when (res) {
                is AddonResult.Success -> {
                    _statusMessage.value = res.data
                    playbackController.showStatusMessage(res.data)
                }
                is AddonResult.Error -> {
                    _statusMessage.value = res.message
                }
            }
        }
    }

    fun addSpotiFlacPreset() = addSourceUrl(AddonTemplate.SPOTIFLAC_REGISTRY_URL)

    fun refreshRegistry(url: String) {
        viewModelScope.launch {
            _isBusy.value = true
            when (val res = addonRepository.refreshRegistry(url)) {
                is AddonResult.Success -> {
                    _statusMessage.value = "Refreshed ${res.data.title} (${res.data.entries.size} addons)"
                }
                is AddonResult.Error -> {
                    _statusMessage.value = res.message
                }
            }
            _isBusy.value = false
        }
    }

    fun removeRegistry(url: String) {
        viewModelScope.launch {
            addonRepository.removeRegistry(url)
            _statusMessage.value = "Registry removed"
        }
    }

    fun installRegistryEntry(entry: AddonRegistryEntry) {
        viewModelScope.launch {
            _installingId.value = entry.id
            when (val res = addonRepository.installRegistryEntry(entry)) {
                is AddonResult.Success -> {
                    val hint = when (res.data.sourceType) {
                        AddonSourceType.JELLYFIN -> "Installed ${res.data.displayName} (tap Configure to enter server URL)"
                        AddonSourceType.NIVAK_JSON -> "Installed ${res.data.displayName}"
                        AddonSourceType.SFLX_MANIFEST -> if (!res.data.localScriptPath.isNullOrBlank()) {
                            "Installed ${res.data.displayName} — ready to search & download!"
                        } else {
                            "Installed ${res.data.displayName}"
                        }
                    }
                    _statusMessage.value = hint
                    playbackController.showStatusMessage("Installed ${res.data.displayName}")
                }
                is AddonResult.Error -> {
                    _statusMessage.value = res.message
                }
            }
            _installingId.value = null
        }
    }

    fun toggleAddonEnabled(addonId: String, enabled: Boolean) {
        viewModelScope.launch { addonRepository.toggleAddonEnabled(addonId, enabled) }
    }

    fun saveAddonConfig(addonId: String, values: Map<String, String>, bridgeUrl: String) {
        viewModelScope.launch {
            addonRepository.updateAddonSettings(addonId, values, bridgeUrl)
            _statusMessage.value = "Addon settings saved"
            playbackController.showStatusMessage("Addon settings saved")
        }
    }

    fun runAddonAction(addon: InstalledAddon, action: String, tempValues: Map<String, String>, tempBridgeUrl: String) {
        viewModelScope.launch {
            addonRepository.updateAddonSettings(addon.id, tempValues, tempBridgeUrl)
            val updated = addon.copy(settingsValues = tempValues, bridgeUrl = tempBridgeUrl.trim().trimEnd('/'))
            _isBusy.value = true
            when (val res = addonClient.runAction(updated, action)) {
                is AddonResult.Success -> {
                    _statusMessage.value = res.data
                    playbackController.showStatusMessage(res.data)
                }
                is AddonResult.Error -> _statusMessage.value = res.message
            }
            _isBusy.value = false
        }
    }

    fun uninstallAddon(addonId: String) {
        viewModelScope.launch {
            addonRepository.uninstallAddon(addonId)
            _statusMessage.value = "Addon uninstalled"
        }
    }

    fun setCustomDownloadFolder(treeUri: Uri) {
        runCatching {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            context.contentResolver.takePersistableUriPermission(treeUri, flags)
        }
        val doc = runCatching { DocumentFile.fromTreeUri(context, treeUri) }.getOrNull()
        val label = doc?.name?.takeIf { it.isNotBlank() }
            ?: treeUri.lastPathSegment?.substringAfter(':').orEmpty().ifBlank { "Custom Folder" }
        viewModelScope.launch {
            settingsDataStore.setAddonDownloadDir(treeUri.toString(), label)
            _statusMessage.value = "Downloads folder set to $label"
            playbackController.showStatusMessage("Downloads: $label")
        }
    }

    fun resetDownloadFolder() {
        viewModelScope.launch {
            settingsDataStore.setAddonDownloadDir("", "")
            _statusMessage.value = "Using default Music/NivakDownloads"
        }
    }

    fun searchOnline(query: String, immediate: Boolean = false) {
        onlineSearchJob?.cancel()
        val clean = query.trim()
        if (clean.isBlank()) {
            _isSearchingOnline.value = false
            _onlineResults.value = AddonSearchResults()
            return
        }
        onlineSearchJob = viewModelScope.launch {
            if (!immediate) delay(350L)
            _isSearchingOnline.value = true
            val res = addonClient.searchAll(installedAddons.value, clean)
            _onlineResults.value = res
            _isSearchingOnline.value = false
        }
    }

    fun openTrackFormatPicker(track: AddonSearchTrack) {
        val addon = installedAddons.value.firstOrNull { it.id == track.addonId } ?: return
        val initialFormats = track.availableFormats.ifEmpty { addon.qualityOptions }
        _formatPickerTarget.value = FormatPickerTarget(
            addon = addon,
            title = track.title,
            subtitle = buildString {
                append(track.artist)
                if (track.album.isNotBlank()) append(" • ${track.album}")
            },
            artworkUrl = track.artworkUrl,
            formats = initialFormats,
            isLoadingFormats = track.availableFormats.isEmpty(),
            track = track
        )
        if (track.availableFormats.isEmpty()) {
            viewModelScope.launch {
                val fetched = addonClient.fetchTrackFormats(addon, track)
                _formatPickerTarget.value = _formatPickerTarget.value?.takeIf { it.track?.trackId == track.trackId }
                    ?.copy(formats = fetched, isLoadingFormats = false)
            }
        }
    }

    fun openOnlineAlbum(album: AddonSearchAlbum) {
        val addon = installedAddons.value.firstOrNull { it.id == album.addonId } ?: return
        _albumModalState.value = OnlineAlbumModalState(addon = addon, album = album, isLoading = true)
        viewModelScope.launch {
            when (val res = addonClient.fetchAlbumDetails(addon, album)) {
                is AddonResult.Success -> {
                    _albumModalState.value = _albumModalState.value
                        ?.takeIf { it.album.albumId == album.albumId }
                        ?.copy(details = res.data, isLoading = false, error = null)
                }
                is AddonResult.Error -> {
                    _albumModalState.value = _albumModalState.value
                        ?.takeIf { it.album.albumId == album.albumId }
                        ?.copy(isLoading = false, error = res.message)
                }
            }
        }
    }

    fun downloadAlbumDirectly(album: AddonSearchAlbum) {
        val addon = installedAddons.value.firstOrNull { it.id == album.addonId } ?: return
        val existingDetails = _albumModalState.value?.details?.takeIf { it.album.albumId == album.albumId }
        if (existingDetails != null) {
            openAlbumFormatPicker(addon, existingDetails)
            return
        }
        viewModelScope.launch {
            _statusMessage.value = "Loading album tracks…"
            when (val res = addonClient.fetchAlbumDetails(addon, album)) {
                is AddonResult.Success -> openAlbumFormatPicker(addon, res.data)
                is AddonResult.Error -> playbackController.showStatusMessage(res.message)
            }
        }
    }

    fun openAlbumFormatPicker(addon: InstalledAddon, details: AddonAlbumDetails) {
        val formats = details.album.availableFormats.ifEmpty { addon.qualityOptions }
        _formatPickerTarget.value = FormatPickerTarget(
            addon = addon,
            title = details.album.title,
            subtitle = "${details.album.artist} • ${details.tracks.size} tracks",
            artworkUrl = details.album.artworkUrl,
            formats = formats,
            isLoadingFormats = false,
            albumDetails = details
        )
    }

    fun dismissAlbumModal() {
        _albumModalState.value = null
    }

    fun dismissFormatPicker() {
        _formatPickerTarget.value = null
    }

    fun confirmFormatAndDownload(format: AddonFormatOption) {
        val target = _formatPickerTarget.value ?: return
        _formatPickerTarget.value = null
        when {
            target.track != null -> {
                downloadManager.enqueueTrack(target.addon, target.track, format)
                playbackController.showStatusMessage("Downloading ${target.track.title} (${format.label})")
            }
            target.albumDetails != null -> {
                downloadManager.enqueueAlbum(target.addon, target.albumDetails, format)
                playbackController.showStatusMessage("Downloading album (${target.albumDetails.tracks.size} tracks • ${format.label})")
                _albumModalState.value = null
            }
        }
    }

    fun cancelDownload(taskId: String) = downloadManager.cancelTask(taskId)
    fun retryDownload(taskId: String) = downloadManager.retryTask(taskId, installedAddons.value)
    fun clearFinishedDownloads() = downloadManager.clearFinished()
}
