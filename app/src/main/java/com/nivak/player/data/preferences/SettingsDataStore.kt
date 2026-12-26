package com.nivak.player.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.nivak.player.domain.model.AppSettings
import com.nivak.player.domain.model.AppThemeMode
import com.nivak.player.domain.model.AutoMixStyle
import com.nivak.player.domain.model.ColorProfile
import com.nivak.player.domain.model.LibraryFilter
import com.nivak.player.domain.model.LyricsBackgroundMode
import com.nivak.player.domain.model.LyricsProvider
import com.nivak.player.domain.model.LyricsStyleMode
import com.nivak.player.domain.model.MusicChangeTransition
import com.nivak.player.domain.model.PlayerThemeStyle
import com.nivak.player.domain.model.ProgressBarStyle
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "nivak_settings")

@Singleton
class SettingsDataStore @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private object Keys {
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val USER_NAME = stringPreferencesKey("user_name")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val COLOR_PROFILE = stringPreferencesKey("color_profile")
        val PLAYER_THEME = stringPreferencesKey("player_theme")
        val LYRICS_STYLE = stringPreferencesKey("lyrics_style")
        val LYRICS_BG_MODE = stringPreferencesKey("lyrics_background_mode")
        val PROGRESS_BAR_STYLE = stringPreferencesKey("progress_bar_style")
        val MUSIC_TRANSITION = stringPreferencesKey("music_transition")
        val ANIMATED_ARTWORK = booleanPreferencesKey("animated_artwork_enabled")
        val ANIMATED_ARTIST_CANVAS = booleanPreferencesKey("animated_artist_canvas_enabled")
        val ANIMATED_ARTWORK_MOBILE_DATA = booleanPreferencesKey("animated_artwork_mobile_data")
        val SPOTIFY_CANVAS_DISABLED = booleanPreferencesKey("spotify_canvas_disabled")
        val SPOTIFY_CANVAS_PRIORITIZE = booleanPreferencesKey("spotify_canvas_prioritize")
        val SPOTIFY_CANVAS_AUTO_HIDE = booleanPreferencesKey("spotify_canvas_auto_hide_controls")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val REDUCED_EFFECTS = booleanPreferencesKey("reduced_effects")
        val LINEAR_PROGRESS = booleanPreferencesKey("linear_progress")
        val LIVE_BACKGROUND = booleanPreferencesKey("live_background")
        val BLUR_UNFOCUSED_LYRICS = booleanPreferencesKey("blur_unfocused_lyrics")
        val PRIORITIZE_WORD_SYNC = booleanPreferencesKey("prioritize_word_sync")
        val ENABLED_LYRICS_PROVIDERS = stringSetPreferencesKey("enabled_lyrics_providers")
        val LYRICS_PROVIDER_ORDER = stringPreferencesKey("lyrics_provider_order")
        val LYRICS_OFFSET_MS = intPreferencesKey("lyrics_offset_ms")
        val GAPLESS_PLAYBACK = booleanPreferencesKey("gapless_playback")
        val AUTOMIX_ENABLED = booleanPreferencesKey("automix_enabled")
        val AUTOMIX_STYLE = stringPreferencesKey("automix_style")
        val CROSSFADE_SECONDS = intPreferencesKey("crossfade_seconds")
        val EQUALIZER_ENABLED = booleanPreferencesKey("equalizer_enabled")
        val EQUALIZER_PRESET = intPreferencesKey("equalizer_preset")
        val EQUALIZER_BANDS = stringPreferencesKey("equalizer_bands")
        val BASS_BOOST = intPreferencesKey("bass_boost_strength")
        val VIRTUALIZER = intPreferencesKey("virtualizer_strength")
        val LRCLIB_ENABLED = booleanPreferencesKey("lrclib_enabled")
        val WORD_SYNCED_LYRICS = booleanPreferencesKey("word_synced_lyrics")
        val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        val FORCE_MAX_REFRESH_RATE = booleanPreferencesKey("force_max_refresh_rate")
        val DEFAULT_LIBRARY_TAB = stringPreferencesKey("default_library_tab")
        val EXCLUDED_FOLDERS = stringSetPreferencesKey("excluded_folders")
        val TG_ENABLED = booleanPreferencesKey("tg_enabled")
        val TG_API_ID = stringPreferencesKey("tg_api_id")
        val TG_API_HASH = stringPreferencesKey("tg_api_hash")
        val TG_PHONE = stringPreferencesKey("tg_phone")
        val TG_CHANNELS = stringPreferencesKey("tg_channels")
        val TG_BOT_TOKEN = stringPreferencesKey("tg_bot_token")
        val TG_PREFER_LOSSLESS = booleanPreferencesKey("tg_prefer_lossless")
        val TG_DETECT_FAKE_LOSSLESS = booleanPreferencesKey("tg_detect_fake_lossless")
        val ADDON_DOWNLOAD_URI = stringPreferencesKey("addon_download_uri")
        val ADDON_DOWNLOAD_LABEL = stringPreferencesKey("addon_download_label")
        val DEFAULT_TO_ADDON_SEARCH = booleanPreferencesKey("default_to_addon_search")
        val ADDON_LENGTH_TOLERANCE_SEC = intPreferencesKey("addon_length_tolerance_sec")
        val BUILTIN_YT_MUSIC_ENABLED = booleanPreferencesKey("builtin_yt_music_enabled")
        val SHOW_SPEED_DIAL = booleanPreferencesKey("show_speed_dial")
        val READ_ANNOUNCEMENT_IDS = stringSetPreferencesKey("read_announcement_ids")
        val NOTIFIED_ANNOUNCEMENT_IDS = stringSetPreferencesKey("notified_announcement_ids")
    }

    val settings: Flow<AppSettings> = context.settingsDataStore.data.map { prefs ->
        val theme = prefs[Keys.THEME_MODE]?.let {
            runCatching { AppThemeMode.valueOf(it) }.getOrDefault(AppThemeMode.DARK)
        } ?: AppThemeMode.DARK

        // Safe migration: previously stored "OBSIDIAN" maps cleanly to ColorProfile.CHROME
        val profile = ColorProfile.fromStored(prefs[Keys.COLOR_PROFILE])

        val playerTheme = PlayerThemeStyle.fromStored(prefs[Keys.PLAYER_THEME])

        val lyricsStyle = LyricsStyleMode.fromStored(prefs[Keys.LYRICS_STYLE])

        val lyricsBgMode = prefs[Keys.LYRICS_BG_MODE]?.let {
            runCatching { LyricsBackgroundMode.valueOf(it) }.getOrDefault(LyricsBackgroundMode.ANIMATED_GRADIENT)
        } ?: if (prefs[Keys.LIVE_BACKGROUND] == false) LyricsBackgroundMode.GRADIENT else LyricsBackgroundMode.ANIMATED_GRADIENT

        val linearLegacy = prefs[Keys.LINEAR_PROGRESS] ?: false
        val progressBarStyle = prefs[Keys.PROGRESS_BAR_STYLE]?.let {
            runCatching { ProgressBarStyle.valueOf(it) }.getOrDefault(ProgressBarStyle.WAVY)
        } ?: if (linearLegacy) ProgressBarStyle.LINEAR else ProgressBarStyle.WAVY

        val transition = MusicChangeTransition.fromStored(prefs[Keys.MUSIC_TRANSITION])

        val autoMixStyle = prefs[Keys.AUTOMIX_STYLE]?.let {
            runCatching { AutoMixStyle.valueOf(it) }.getOrDefault(AutoMixStyle.SMOOTH_BLEND)
        } ?: AutoMixStyle.SMOOTH_BLEND

        val defaultLibraryTab = prefs[Keys.DEFAULT_LIBRARY_TAB]?.let {
            runCatching { LibraryFilter.valueOf(it) }.getOrDefault(LibraryFilter.PLAYLISTS)
        } ?: LibraryFilter.PLAYLISTS

        val providerOrder = prefs[Keys.LYRICS_PROVIDER_ORDER]
            ?.split(",")
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?.takeIf { it.isNotEmpty() }
            ?: LyricsProvider.defaultOrder.map { it.name }

        val bands = prefs[Keys.EQUALIZER_BANDS]
            ?.split(",")
            ?.mapNotNull { it.trim().toIntOrNull() }
            ?: emptyList()

        AppSettings(
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            userName = prefs[Keys.USER_NAME] ?: "",
            themeMode = theme,
            colorProfile = profile,
            playerTheme = playerTheme,
            lyricsStyle = lyricsStyle,
            lyricsBackgroundMode = lyricsBgMode,
            progressBarStyle = progressBarStyle,
            musicChangeTransition = transition,
            animatedArtworkEnabled = prefs[Keys.ANIMATED_ARTWORK] ?: true,
            animatedArtistCanvasEnabled = prefs[Keys.ANIMATED_ARTIST_CANVAS] ?: true,
            animatedArtworkOnMobileData = prefs[Keys.ANIMATED_ARTWORK_MOBILE_DATA] ?: false,
            spotifyCanvasDisabled = prefs[Keys.SPOTIFY_CANVAS_DISABLED] ?: true,
            spotifyCanvasPrioritize = prefs[Keys.SPOTIFY_CANVAS_PRIORITIZE] ?: false,
            spotifyCanvasAutoHideControls = prefs[Keys.SPOTIFY_CANVAS_AUTO_HIDE] ?: true,
            dynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: false,
            reducedEffects = prefs[Keys.REDUCED_EFFECTS] ?: false,
            linearProgressBar = progressBarStyle == ProgressBarStyle.LINEAR,
            liveBackground = prefs[Keys.LIVE_BACKGROUND] ?: true,
            blurUnfocusedLyrics = prefs[Keys.BLUR_UNFOCUSED_LYRICS] ?: true,
            prioritizeWordSync = prefs[Keys.PRIORITIZE_WORD_SYNC] ?: true,
            enabledLyricsProviders = prefs[Keys.ENABLED_LYRICS_PROVIDERS] ?: LyricsProvider.defaultEnabled,
            lyricsProviderOrder = providerOrder,
            lyricsOffsetMs = prefs[Keys.LYRICS_OFFSET_MS] ?: 0,
            gaplessPlayback = prefs[Keys.GAPLESS_PLAYBACK] ?: true,
            autoMixEnabled = prefs[Keys.AUTOMIX_ENABLED] ?: false,
            autoMixStyle = autoMixStyle,
            crossfadeSeconds = prefs[Keys.CROSSFADE_SECONDS] ?: 0,
            equalizerEnabled = prefs[Keys.EQUALIZER_ENABLED] ?: false,
            equalizerPresetIndex = prefs[Keys.EQUALIZER_PRESET] ?: 0,
            equalizerBandLevelsMb = bands,
            bassBoostStrength = prefs[Keys.BASS_BOOST] ?: 0,
            virtualizerStrength = prefs[Keys.VIRTUALIZER] ?: 0,
            lrclibEnabled = prefs[Keys.LRCLIB_ENABLED] ?: true,
            wordSyncedLyrics = prefs[Keys.WORD_SYNCED_LYRICS] ?: true,
            hapticsEnabled = prefs[Keys.HAPTICS_ENABLED] ?: true,
            forceMaxRefreshRate = prefs[Keys.FORCE_MAX_REFRESH_RATE] ?: false,
            defaultLibraryTab = defaultLibraryTab,
            excludedFolders = prefs[Keys.EXCLUDED_FOLDERS] ?: emptySet(),
            telegramEnabled = prefs[Keys.TG_ENABLED] ?: false,
            telegramApiId = prefs[Keys.TG_API_ID] ?: "",
            telegramApiHash = prefs[Keys.TG_API_HASH] ?: "",
            telegramPhoneNumber = prefs[Keys.TG_PHONE] ?: "",
            telegramChannelIds = prefs[Keys.TG_CHANNELS] ?: "",
            telegramBotToken = prefs[Keys.TG_BOT_TOKEN] ?: "",
            telegramPreferLossless = prefs[Keys.TG_PREFER_LOSSLESS] ?: true,
            telegramDetectFakeLossless = prefs[Keys.TG_DETECT_FAKE_LOSSLESS] ?: true,
            addonDownloadDirUri = prefs[Keys.ADDON_DOWNLOAD_URI] ?: "",
            addonDownloadDirLabel = prefs[Keys.ADDON_DOWNLOAD_LABEL] ?: "",
            defaultToAddonSearch = prefs[Keys.DEFAULT_TO_ADDON_SEARCH] ?: false,
            addonTrackLengthToleranceSec = (prefs[Keys.ADDON_LENGTH_TOLERANCE_SEC] ?: 5).coerceIn(1, 20),
            builtInYtMusicEnabled = prefs[Keys.BUILTIN_YT_MUSIC_ENABLED] ?: true,
            showSpeedDial = prefs[Keys.SHOW_SPEED_DIAL] ?: true
        )
    }

    suspend fun completeOnboarding(userName: String) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.ONBOARDING_COMPLETED] = true
            prefs[Keys.USER_NAME] = userName.trim().ifBlank { "Listener" }
        }
    }

    suspend fun setUserName(name: String) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.USER_NAME] = name.trim().ifBlank { "Listener" }
        }
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.settingsDataStore.edit { prefs -> prefs[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setColorProfile(profile: ColorProfile) {
        context.settingsDataStore.edit { prefs -> prefs[Keys.COLOR_PROFILE] = profile.name }
    }

    suspend fun setPlayerTheme(style: PlayerThemeStyle) {
        context.settingsDataStore.edit { prefs -> prefs[Keys.PLAYER_THEME] = style.name }
    }

    suspend fun setLyricsStyle(mode: LyricsStyleMode) {
        context.settingsDataStore.edit { prefs -> prefs[Keys.LYRICS_STYLE] = mode.name }
    }

    suspend fun setLyricsBackgroundMode(mode: LyricsBackgroundMode) {
        context.settingsDataStore.edit { prefs -> prefs[Keys.LYRICS_BG_MODE] = mode.name }
    }

    suspend fun setProgressBarStyle(style: ProgressBarStyle) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.PROGRESS_BAR_STYLE] = style.name
            prefs[Keys.LINEAR_PROGRESS] = style == ProgressBarStyle.LINEAR
        }
    }

    suspend fun setAnimatedArtworkEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { prefs -> prefs[Keys.ANIMATED_ARTWORK] = enabled }
    }

    suspend fun setAnimatedArtistCanvasEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { prefs -> prefs[Keys.ANIMATED_ARTIST_CANVAS] = enabled }
    }

    suspend fun setAnimatedArtworkOnMobileData(enabled: Boolean) {
        context.settingsDataStore.edit { prefs -> prefs[Keys.ANIMATED_ARTWORK_MOBILE_DATA] = enabled }
    }

    suspend fun setSpotifyCanvasDisabled(disabled: Boolean) {
        context.settingsDataStore.edit { prefs -> prefs[Keys.SPOTIFY_CANVAS_DISABLED] = disabled }
    }

    suspend fun setSpotifyCanvasPrioritize(prioritize: Boolean) {
        context.settingsDataStore.edit { prefs -> prefs[Keys.SPOTIFY_CANVAS_PRIORITIZE] = prioritize }
    }

    suspend fun setSpotifyCanvasAutoHideControls(enabled: Boolean) {
        context.settingsDataStore.edit { prefs -> prefs[Keys.SPOTIFY_CANVAS_AUTO_HIDE] = enabled }
    }

    suspend fun setMusicChangeTransition(transition: MusicChangeTransition) {
        context.settingsDataStore.edit { prefs -> prefs[Keys.MUSIC_TRANSITION] = transition.name }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        context.settingsDataStore.edit { prefs -> prefs[Keys.DYNAMIC_COLOR] = enabled }
    }

    suspend fun setReducedEffects(enabled: Boolean) {
        context.settingsDataStore.edit { prefs -> prefs[Keys.REDUCED_EFFECTS] = enabled }
    }

    suspend fun setLinearProgressBar(enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.LINEAR_PROGRESS] = enabled
            prefs[Keys.PROGRESS_BAR_STYLE] = if (enabled) ProgressBarStyle.LINEAR.name else ProgressBarStyle.STANDARD.name
        }
    }

    suspend fun setLiveBackground(enabled: Boolean) {
        context.settingsDataStore.edit { prefs -> prefs[Keys.LIVE_BACKGROUND] = enabled }
    }

    suspend fun setBlurUnfocusedLyrics(enabled: Boolean) {
        context.settingsDataStore.edit { prefs -> prefs[Keys.BLUR_UNFOCUSED_LYRICS] = enabled }
    }

    suspend fun setLyricsSources(
        enabled: Set<String>,
        order: List<String>,
        prioritizeWordSync: Boolean
    ) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.ENABLED_LYRICS_PROVIDERS] = enabled
            prefs[Keys.LYRICS_PROVIDER_ORDER] = order.joinToString(",")
            prefs[Keys.PRIORITIZE_WORD_SYNC] = prioritizeWordSync
        }
    }

    suspend fun setLyricsOffsetMs(offsetMs: Int) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.LYRICS_OFFSET_MS] = offsetMs.coerceIn(-3000, 3000)
        }
    }

    suspend fun setGaplessPlayback(enabled: Boolean) {
        context.settingsDataStore.edit { prefs -> prefs[Keys.GAPLESS_PLAYBACK] = enabled }
    }

    suspend fun setAutoMixEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { prefs -> prefs[Keys.AUTOMIX_ENABLED] = enabled }
    }

    suspend fun setAutoMixStyle(style: AutoMixStyle) {
        context.settingsDataStore.edit { prefs -> prefs[Keys.AUTOMIX_STYLE] = style.name }
    }

    suspend fun setCrossfadeSeconds(seconds: Int) {
        context.settingsDataStore.edit { prefs -> prefs[Keys.CROSSFADE_SECONDS] = seconds.coerceIn(0, 12) }
    }

    suspend fun setEqualizerEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { prefs -> prefs[Keys.EQUALIZER_ENABLED] = enabled }
    }

    suspend fun setEqualizerPreset(index: Int, bandLevelsMb: List<Int>) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.EQUALIZER_PRESET] = index
            prefs[Keys.EQUALIZER_BANDS] = bandLevelsMb.joinToString(",")
        }
    }

    suspend fun setEqualizerBands(bandLevelsMb: List<Int>) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.EQUALIZER_PRESET] = -1
            prefs[Keys.EQUALIZER_BANDS] = bandLevelsMb.joinToString(",")
        }
    }

    suspend fun setBassBoostStrength(strength: Int) {
        context.settingsDataStore.edit { prefs -> prefs[Keys.BASS_BOOST] = strength.coerceIn(0, 1000) }
    }

    suspend fun setVirtualizerStrength(strength: Int) {
        context.settingsDataStore.edit { prefs -> prefs[Keys.VIRTUALIZER] = strength.coerceIn(0, 1000) }
    }

    suspend fun setLrclibEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { prefs -> prefs[Keys.LRCLIB_ENABLED] = enabled }
    }

    suspend fun setWordSyncedLyrics(enabled: Boolean) {
        context.settingsDataStore.edit { prefs -> prefs[Keys.WORD_SYNCED_LYRICS] = enabled }
    }

    suspend fun setHapticsEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { prefs -> prefs[Keys.HAPTICS_ENABLED] = enabled }
    }

    suspend fun setForceMaxRefreshRate(enabled: Boolean) {
        context.settingsDataStore.edit { prefs -> prefs[Keys.FORCE_MAX_REFRESH_RATE] = enabled }
    }

    suspend fun setDefaultLibraryTab(tab: LibraryFilter) {
        context.settingsDataStore.edit { prefs -> prefs[Keys.DEFAULT_LIBRARY_TAB] = tab.name }
    }

    suspend fun toggleExcludedFolder(folderPath: String, exclude: Boolean) {
        context.settingsDataStore.edit { prefs ->
            val current = prefs[Keys.EXCLUDED_FOLDERS] ?: emptySet()
            prefs[Keys.EXCLUDED_FOLDERS] = if (exclude) current + folderPath else current - folderPath
        }
    }

    suspend fun setTelegramEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { prefs -> prefs[Keys.TG_ENABLED] = enabled }
    }

    suspend fun saveTelegramCredentials(
        apiId: String,
        apiHash: String,
        phoneNumber: String,
        channelIds: String,
        botToken: String
    ) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.TG_API_ID] = apiId.trim()
            prefs[Keys.TG_API_HASH] = apiHash.trim()
            prefs[Keys.TG_PHONE] = phoneNumber.trim()
            prefs[Keys.TG_CHANNELS] = channelIds.trim()
            prefs[Keys.TG_BOT_TOKEN] = botToken.trim()
        }
    }

    suspend fun setTelegramQualityPrefs(preferLossless: Boolean, detectFakeLossless: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.TG_PREFER_LOSSLESS] = preferLossless
            prefs[Keys.TG_DETECT_FAKE_LOSSLESS] = detectFakeLossless
        }
    }

    suspend fun clearTelegramCredentials() {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.TG_ENABLED] = false
            prefs[Keys.TG_API_ID] = ""
            prefs[Keys.TG_API_HASH] = ""
            prefs[Keys.TG_PHONE] = ""
            prefs[Keys.TG_CHANNELS] = ""
            prefs[Keys.TG_BOT_TOKEN] = ""
        }
    }

    suspend fun setAddonDownloadDir(uri: String, label: String) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.ADDON_DOWNLOAD_URI] = uri
            prefs[Keys.ADDON_DOWNLOAD_LABEL] = label
        }
    }

    suspend fun setDefaultToAddonSearch(enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.DEFAULT_TO_ADDON_SEARCH] = enabled
        }
    }

    suspend fun setAddonTrackLengthToleranceSec(seconds: Int) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.ADDON_LENGTH_TOLERANCE_SEC] = seconds.coerceIn(1, 20)
        }
    }

    suspend fun setBuiltInYtMusicEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.BUILTIN_YT_MUSIC_ENABLED] = enabled
        }
    }

    suspend fun setShowSpeedDial(enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.SHOW_SPEED_DIAL] = enabled
        }
    }

    val readAnnouncementIds: Flow<Set<String>> = context.settingsDataStore.data.map { prefs ->
        prefs[Keys.READ_ANNOUNCEMENT_IDS] ?: emptySet()
    }

    val notifiedAnnouncementIds: Flow<Set<String>> = context.settingsDataStore.data.map { prefs ->
        prefs[Keys.NOTIFIED_ANNOUNCEMENT_IDS] ?: emptySet()
    }

    suspend fun markAnnouncementRead(id: String) {
        if (id.isBlank()) return
        context.settingsDataStore.edit { prefs ->
            val current = prefs[Keys.READ_ANNOUNCEMENT_IDS] ?: emptySet()
            prefs[Keys.READ_ANNOUNCEMENT_IDS] = current + id
        }
    }

    suspend fun markAnnouncementsRead(ids: Set<String>) {
        if (ids.isEmpty()) return
        context.settingsDataStore.edit { prefs ->
            val current = prefs[Keys.READ_ANNOUNCEMENT_IDS] ?: emptySet()
            prefs[Keys.READ_ANNOUNCEMENT_IDS] = current + ids
        }
    }

    suspend fun addNotifiedAnnouncementIds(ids: Set<String>) {
        if (ids.isEmpty()) return
        context.settingsDataStore.edit { prefs ->
            val current = prefs[Keys.NOTIFIED_ANNOUNCEMENT_IDS] ?: emptySet()
            prefs[Keys.NOTIFIED_ANNOUNCEMENT_IDS] = current + ids
        }
    }
}
