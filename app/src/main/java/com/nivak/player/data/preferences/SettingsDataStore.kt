package com.nivak.player.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.nivak.player.domain.model.AppSettings
import com.nivak.player.domain.model.AppThemeMode
import com.nivak.player.domain.model.AutoMixPerformanceMode
import com.nivak.player.domain.model.AutoMixStyle
import com.nivak.player.domain.model.ColorProfile
import com.nivak.player.domain.model.DownloadQualityOption
import com.nivak.player.domain.model.HomeSectionItem
import com.nivak.player.domain.model.LibraryFilter
import com.nivak.player.domain.model.LyricsBackgroundMode
import com.nivak.player.domain.model.LyricsProvider
import com.nivak.player.domain.model.LyricsStyleMode
import com.nivak.player.domain.model.MusicChangeTransition
import com.nivak.player.domain.model.OutputPrecisionMode
import com.nivak.player.domain.model.PlayerThemeStyle
import com.nivak.player.domain.model.ProgressBarStyle
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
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
        val LYRICS_SHARE_SHOW_LOGO = booleanPreferencesKey("lyrics_share_show_logo")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val REDUCED_EFFECTS = booleanPreferencesKey("reduced_effects")
        val LINEAR_PROGRESS = booleanPreferencesKey("linear_progress")
        val LIVE_BACKGROUND = booleanPreferencesKey("live_background")
        val BLUR_UNFOCUSED_LYRICS = booleanPreferencesKey("blur_unfocused_lyrics")
        val PRIORITIZE_WORD_SYNC = booleanPreferencesKey("prioritize_word_sync")
        val ENABLED_LYRICS_PROVIDERS = stringSetPreferencesKey("enabled_lyrics_providers")
        val LYRICS_PROVIDER_ORDER = stringPreferencesKey("lyrics_provider_order")
        val LYRICS_V2_MIGRATED = booleanPreferencesKey("lyrics_v2_migrated")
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
        val DIRECT_STREAM_FROM_ADDONS = booleanPreferencesKey("direct_stream_from_addons")
        val ADDON_LENGTH_TOLERANCE_SEC = intPreferencesKey("addon_length_tolerance_sec")
        val BUILTIN_YT_MUSIC_ENABLED = booleanPreferencesKey("builtin_yt_music_enabled")
        val HIDE_VIDEO_SONGS = booleanPreferencesKey("hide_video_songs")
        val SHOW_SPEED_DIAL = booleanPreferencesKey("show_speed_dial")
        val HIDE_STATUS_BAR = booleanPreferencesKey("hide_status_bar")
        val OUTPUT_PRECISION = stringPreferencesKey("output_precision_mode")
        val PREFER_USB_DAC = booleanPreferencesKey("prefer_usb_dac")
        val BIT_PERFECT_OUTPUT = booleanPreferencesKey("bit_perfect_output")
        val LOUDNESS_NORMALIZATION = booleanPreferencesKey("loudness_normalization")
        val LOUDNESS_DISABLE_ON_SPEAKER = booleanPreferencesKey("loudness_disable_on_speaker")
        val AUTOMIX_MIX_ALBUM = booleanPreferencesKey("automix_mix_album")
        val AUTOMIX_ART_TRANSITION = booleanPreferencesKey("automix_art_transition")
        val AUTOMIX_MINI_ART_TRANSITION = booleanPreferencesKey("automix_mini_art_transition")
        val AUTOMIX_PERFORMANCE = stringPreferencesKey("automix_performance_mode")
        val SKIP_SILENCE = booleanPreferencesKey("skip_silence")
        val SMART_TRACK_BUFFERING = booleanPreferencesKey("smart_track_buffering")
        val FADE_OUT_BEFORE_PAUSING = booleanPreferencesKey("fade_out_before_pausing")
        val AUTO_PLAY_BLUETOOTH = booleanPreferencesKey("auto_play_on_bluetooth")
        val ALLOW_PLAYBACK_DURING_CALL = booleanPreferencesKey("allow_playback_during_call")
        val SPATIAL_AUDIO = booleanPreferencesKey("spatial_audio_enabled")
        val DOWNLOAD_QUALITY = stringPreferencesKey("download_quality_option")
        val DOWNLOAD_WIFI_ONLY = booleanPreferencesKey("download_wifi_only")
        val KEEP_PLAYLISTS_UPDATED = booleanPreferencesKey("keep_playlists_updated")
        val DOWNLOAD_LIKED_SONGS = booleanPreferencesKey("download_liked_songs")
        val LOCAL_MUSIC_FOLDERS = stringSetPreferencesKey("local_music_folders")
        val FILTER_NON_MUSIC_AUDIO = booleanPreferencesKey("filter_non_music_audio")
        val HOME_SECTION_ORDER = stringPreferencesKey("home_section_order")
        val HIDDEN_HOME_SECTIONS = stringSetPreferencesKey("hidden_home_sections")
        val REPLACE_MV_WITH_TRACKS = booleanPreferencesKey("replace_music_videos_with_tracks")
        val HIDE_RECENTS = booleanPreferencesKey("hide_recents")
        val HIDE_VIDEOS_FROM_HOME = booleanPreferencesKey("hide_videos_from_home")
        val HIDE_TOP_PICKS = booleanPreferencesKey("hide_top_picks")
        val HIDE_FIND_YOUR_MOOD = booleanPreferencesKey("hide_find_your_mood")
        val HIDE_CATEGORY_CHIPS = booleanPreferencesKey("hide_category_chips")
        val SQUARE_VIDEO_THUMBNAILS = booleanPreferencesKey("square_video_thumbnails")
        val PODCASTS_ENABLED = booleanPreferencesKey("podcasts_enabled")
        val READ_ANNOUNCEMENT_IDS = stringSetPreferencesKey("read_announcement_ids")
        val NOTIFIED_ANNOUNCEMENT_IDS = stringSetPreferencesKey("notified_announcement_ids")
        val NOTIFIED_RELEASE_TAG = stringPreferencesKey("notified_release_tag")
        val LASTFM_ENABLED = booleanPreferencesKey("lastfm_enabled")
        val LASTFM_USERNAME = stringPreferencesKey("lastfm_username")
        val LASTFM_SCROBBLE_ENABLED = booleanPreferencesKey("lastfm_scrobble_enabled")
        val LASTFM_NOW_PLAYING_ENABLED = booleanPreferencesKey("lastfm_now_playing_enabled")
        val LASTFM_PRIMARY_ARTIST_ONLY = booleanPreferencesKey("lastfm_primary_artist_only")
        val SCROBBLE_MIN_DURATION_SEC = intPreferencesKey("scrobble_min_duration_sec")
        val SCROBBLE_DELAY_PERCENT = floatPreferencesKey("scrobble_delay_percent")
        val SCROBBLE_DELAY_SECONDS = intPreferencesKey("scrobble_delay_seconds")
        val LASTFM_ENDPOINT = stringPreferencesKey("lastfm_endpoint")
        val DISCORD_RPC_ENABLED = booleanPreferencesKey("discord_rpc_enabled")
        val DISCORD_USERNAME = stringPreferencesKey("discord_username")
        val DISCORD_DISPLAY_NAME = stringPreferencesKey("discord_display_name")
        val DISCORD_AVATAR_URL = stringPreferencesKey("discord_avatar_url")
        val DISCORD_USE_DETAILS = booleanPreferencesKey("discord_use_details")
        val DISCORD_SHOW_AUDIO_QUALITY = booleanPreferencesKey("discord_show_audio_quality")
        val DISCORD_ADVANCED_MODE = booleanPreferencesKey("discord_advanced_mode")
        val DISCORD_STATUS = stringPreferencesKey("discord_status")
        val DISCORD_ACTIVITY_TYPE = intPreferencesKey("discord_activity_type")
        val DISCORD_ACTIVITY_NAME = stringPreferencesKey("discord_activity_name")
        val DISCORD_BUTTON_1_TEXT = stringPreferencesKey("discord_button_1_text")
        val DISCORD_BUTTON_1_VISIBLE = booleanPreferencesKey("discord_button_1_visible")
        val DISCORD_BUTTON_2_TEXT = stringPreferencesKey("discord_button_2_text")
        val DISCORD_BUTTON_2_VISIBLE = booleanPreferencesKey("discord_button_2_visible")
        val LISTEN_TOGETHER_BT_OFFSET_MS = intPreferencesKey("listen_together_bt_offset_ms")
        val LISTEN_TOGETHER_LAST_ROOM = stringPreferencesKey("listen_together_last_room")
        val LISTEN_TOGETHER_DISPLAY_NAME = stringPreferencesKey("listen_together_display_name")
        val LISTEN_TOGETHER_AVATAR = stringPreferencesKey("listen_together_avatar")
        val LISTEN_TOGETHER_CREATE_TIMESTAMPS = stringPreferencesKey("listen_together_create_timestamps")
        val LISTEN_TOGETHER_COOLDOWN_UNTIL_MS = stringPreferencesKey("listen_together_cooldown_until_ms")
        val SOCIAL_FRIEND_ID = stringPreferencesKey("social_friend_id")
        val SOCIAL_DISPLAY_NAME = stringPreferencesKey("social_display_name")
        val SOCIAL_AVATAR = stringPreferencesKey("social_avatar")
        val SOCIAL_STATUS_MODE = stringPreferencesKey("social_status_mode")
        val MEMBER_SINCE_MS = stringPreferencesKey("member_since_ms")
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

        val rawProviderOrder = prefs[Keys.LYRICS_PROVIDER_ORDER]
            ?.split(",")
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?.takeIf { it.isNotEmpty() }
            ?: LyricsProvider.defaultOrder.map { it.name }
        val v2Migrated = prefs[Keys.LYRICS_V2_MIGRATED] ?: false
        val providerOrder = (rawProviderOrder + LyricsProvider.defaultOrder.map { it.name }).distinct()
        val storedEnabled = prefs[Keys.ENABLED_LYRICS_PROVIDERS]
        val enabledLyricsProviders = when {
            storedEnabled == null -> LyricsProvider.defaultEnabled
            !v2Migrated -> storedEnabled + LyricsProvider.newInV2
            else -> storedEnabled
        }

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
            lyricsShareShowLogo = prefs[Keys.LYRICS_SHARE_SHOW_LOGO] ?: true,
            dynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: false,
            reducedEffects = prefs[Keys.REDUCED_EFFECTS] ?: false,
            linearProgressBar = progressBarStyle == ProgressBarStyle.LINEAR,
            liveBackground = prefs[Keys.LIVE_BACKGROUND] ?: true,
            blurUnfocusedLyrics = prefs[Keys.BLUR_UNFOCUSED_LYRICS] ?: true,
            prioritizeWordSync = prefs[Keys.PRIORITIZE_WORD_SYNC] ?: true,
            enabledLyricsProviders = enabledLyricsProviders,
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
            directStreamFromAddons = prefs[Keys.DIRECT_STREAM_FROM_ADDONS] ?: false,
            addonTrackLengthToleranceSec = (prefs[Keys.ADDON_LENGTH_TOLERANCE_SEC] ?: 5).coerceIn(1, 20),
            builtInYtMusicEnabled = prefs[Keys.BUILTIN_YT_MUSIC_ENABLED] ?: true,
            hideVideoSongs = prefs[Keys.HIDE_VIDEO_SONGS] ?: false,
            showSpeedDial = prefs[Keys.SHOW_SPEED_DIAL] ?: true,
            hideStatusBar = prefs[Keys.HIDE_STATUS_BAR] ?: false,
            outputPrecisionMode = prefs[Keys.OUTPUT_PRECISION]?.let {
                runCatching { OutputPrecisionMode.valueOf(it) }.getOrDefault(OutputPrecisionMode.PCM_16)
            } ?: OutputPrecisionMode.PCM_16,
            preferUsbDac = prefs[Keys.PREFER_USB_DAC] ?: true,
            bitPerfectOutput = false,
            loudnessNormalization = prefs[Keys.LOUDNESS_NORMALIZATION] ?: false,
            loudnessDisableOnSpeaker = prefs[Keys.LOUDNESS_DISABLE_ON_SPEAKER] ?: true,
            autoMixMixAlbumTracks = prefs[Keys.AUTOMIX_MIX_ALBUM] ?: true,
            autoMixArtTransition = prefs[Keys.AUTOMIX_ART_TRANSITION] ?: true,
            autoMixMiniPlayerArtTransition = prefs[Keys.AUTOMIX_MINI_ART_TRANSITION] ?: true,
            autoMixPerformanceMode = prefs[Keys.AUTOMIX_PERFORMANCE]?.let {
                runCatching { AutoMixPerformanceMode.valueOf(it) }.getOrDefault(AutoMixPerformanceMode.BALANCED)
            } ?: AutoMixPerformanceMode.BALANCED,
            skipSilence = prefs[Keys.SKIP_SILENCE] ?: false,
            smartTrackBuffering = prefs[Keys.SMART_TRACK_BUFFERING] ?: false,
            fadeOutBeforePausing = prefs[Keys.FADE_OUT_BEFORE_PAUSING] ?: true,
            autoPlayOnBluetoothConnection = prefs[Keys.AUTO_PLAY_BLUETOOTH] ?: false,
            allowPlaybackDuringCall = prefs[Keys.ALLOW_PLAYBACK_DURING_CALL] ?: false,
            spatialAudioEnabled = false,
            downloadQuality = prefs[Keys.DOWNLOAD_QUALITY]?.let {
                runCatching { DownloadQualityOption.valueOf(it) }.getOrDefault(DownloadQualityOption.LOSSLESS)
            } ?: DownloadQualityOption.LOSSLESS,
            downloadOverWifiOnly = prefs[Keys.DOWNLOAD_WIFI_ONLY] ?: false,
            keepPlaylistsUpdated = prefs[Keys.KEEP_PLAYLISTS_UPDATED] ?: false,
            downloadLikedSongs = prefs[Keys.DOWNLOAD_LIKED_SONGS] ?: false,
            localMusicFolders = prefs[Keys.LOCAL_MUSIC_FOLDERS] ?: emptySet(),
            filterNonMusicAudio = prefs[Keys.FILTER_NON_MUSIC_AUDIO] ?: true,
            homeSectionOrder = prefs[Keys.HOME_SECTION_ORDER]
                ?.split(',')
                ?.map { it.trim() }
                ?.filter { HomeSectionItem.fromId(it) != null }
                ?.ifEmpty { HomeSectionItem.defaultOrderIds }
                ?: HomeSectionItem.defaultOrderIds,
            hiddenHomeSections = prefs[Keys.HIDDEN_HOME_SECTIONS] ?: emptySet(),
            replaceMusicVideosWithTracks = prefs[Keys.REPLACE_MV_WITH_TRACKS] ?: true,
            hideRecents = prefs[Keys.HIDE_RECENTS] ?: false,
            hideVideosFromHome = prefs[Keys.HIDE_VIDEOS_FROM_HOME] ?: true,
            hideTopPicks = prefs[Keys.HIDE_TOP_PICKS] ?: false,
            hideFindYourMood = prefs[Keys.HIDE_FIND_YOUR_MOOD] ?: false,
            hideCategoryChips = prefs[Keys.HIDE_CATEGORY_CHIPS] ?: false,
            squareVideoThumbnails = prefs[Keys.SQUARE_VIDEO_THUMBNAILS] ?: false,
            podcastsEnabled = prefs[Keys.PODCASTS_ENABLED] ?: false,
            lastfmEnabled = prefs[Keys.LASTFM_ENABLED] ?: false,
            lastfmUsername = prefs[Keys.LASTFM_USERNAME] ?: "",
            lastfmScrobbleEnabled = prefs[Keys.LASTFM_SCROBBLE_ENABLED] ?: true,
            lastfmNowPlayingEnabled = prefs[Keys.LASTFM_NOW_PLAYING_ENABLED] ?: true,
            lastfmPrimaryArtistOnly = prefs[Keys.LASTFM_PRIMARY_ARTIST_ONLY] ?: false,
            scrobbleMinDurationSec = (prefs[Keys.SCROBBLE_MIN_DURATION_SEC] ?: 30).coerceIn(15, 120),
            scrobbleDelayPercent = (prefs[Keys.SCROBBLE_DELAY_PERCENT] ?: 0.5f).coerceIn(0.1f, 1.0f),
            scrobbleDelaySeconds = (prefs[Keys.SCROBBLE_DELAY_SECONDS] ?: 180).coerceIn(30, 300),
            lastfmEndpoint = prefs[Keys.LASTFM_ENDPOINT] ?: "https://ws.audioscrobbler.com/2.0/",
            discordRpcEnabled = prefs[Keys.DISCORD_RPC_ENABLED] ?: false,
            discordUsername = prefs[Keys.DISCORD_USERNAME] ?: "",
            discordDisplayName = prefs[Keys.DISCORD_DISPLAY_NAME] ?: "",
            discordAvatarUrl = prefs[Keys.DISCORD_AVATAR_URL] ?: "",
            discordUseDetails = prefs[Keys.DISCORD_USE_DETAILS] ?: true,
            discordShowAudioQuality = prefs[Keys.DISCORD_SHOW_AUDIO_QUALITY] ?: true,
            discordAdvancedMode = prefs[Keys.DISCORD_ADVANCED_MODE] ?: false,
            discordStatus = prefs[Keys.DISCORD_STATUS] ?: "online",
            discordActivityType = prefs[Keys.DISCORD_ACTIVITY_TYPE] ?: 2,
            discordActivityName = prefs[Keys.DISCORD_ACTIVITY_NAME] ?: "Music",
            discordButton1Text = prefs[Keys.DISCORD_BUTTON_1_TEXT] ?: "Listen on YouTube Music",
            discordButton1Visible = prefs[Keys.DISCORD_BUTTON_1_VISIBLE] ?: true,
            discordButton2Text = prefs[Keys.DISCORD_BUTTON_2_TEXT] ?: "Visit Nivak",
            discordButton2Visible = prefs[Keys.DISCORD_BUTTON_2_VISIBLE] ?: true,
            listenTogetherBluetoothOffsetMs = (prefs[Keys.LISTEN_TOGETHER_BT_OFFSET_MS] ?: 0).coerceIn(-500, 500),
            listenTogetherLastRoomCode = prefs[Keys.LISTEN_TOGETHER_LAST_ROOM] ?: "",
            listenTogetherDisplayName = prefs[Keys.LISTEN_TOGETHER_DISPLAY_NAME] ?: "",
            listenTogetherAvatar = prefs[Keys.LISTEN_TOGETHER_AVATAR] ?: "",
            listenTogetherCreateTimestamps = prefs[Keys.LISTEN_TOGETHER_CREATE_TIMESTAMPS]
                ?.split(',')
                ?.mapNotNull { it.trim().toLongOrNull() }
                ?: emptyList(),
            listenTogetherCooldownUntilMs = prefs[Keys.LISTEN_TOGETHER_COOLDOWN_UNTIL_MS]?.toLongOrNull() ?: 0L,
            socialFriendId = prefs[Keys.SOCIAL_FRIEND_ID] ?: "",
            socialDisplayName = prefs[Keys.SOCIAL_DISPLAY_NAME] ?: "",
            socialAvatar = prefs[Keys.SOCIAL_AVATAR] ?: "",
            socialStatusMode = prefs[Keys.SOCIAL_STATUS_MODE] ?: "ONLINE",
            memberSinceMs = prefs[Keys.MEMBER_SINCE_MS]?.toLongOrNull() ?: 0L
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

    suspend fun setLyricsShareShowLogo(enabled: Boolean) {
        context.settingsDataStore.edit { prefs -> prefs[Keys.LYRICS_SHARE_SHOW_LOGO] = enabled }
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
            prefs[Keys.LYRICS_V2_MIGRATED] = true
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

    suspend fun setDirectStreamFromAddons(enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.DIRECT_STREAM_FROM_ADDONS] = enabled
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

    suspend fun setHideVideoSongs(enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.HIDE_VIDEO_SONGS] = enabled
        }
    }

    suspend fun setShowSpeedDial(enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.SHOW_SPEED_DIAL] = enabled
        }
    }

    suspend fun setHideStatusBar(enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.HIDE_STATUS_BAR] = enabled
        }
    }

    suspend fun setOutputPrecisionMode(mode: OutputPrecisionMode) {
        context.settingsDataStore.edit { prefs -> prefs[Keys.OUTPUT_PRECISION] = mode.name }
    }

    suspend fun setPreferUsbDac(enabled: Boolean) {
        context.settingsDataStore.edit { prefs -> prefs[Keys.PREFER_USB_DAC] = enabled }
    }

    suspend fun setBitPerfectOutput(enabled: Boolean) {
        context.settingsDataStore.edit { prefs -> prefs[Keys.BIT_PERFECT_OUTPUT] = enabled }
    }

    suspend fun setLoudnessNormalization(enabled: Boolean) {
        context.settingsDataStore.edit { prefs -> prefs[Keys.LOUDNESS_NORMALIZATION] = enabled }
    }

    suspend fun setLoudnessDisableOnSpeaker(enabled: Boolean) {
        context.settingsDataStore.edit { prefs -> prefs[Keys.LOUDNESS_DISABLE_ON_SPEAKER] = enabled }
    }

    suspend fun setAutoMixMixAlbumTracks(enabled: Boolean) {
        context.settingsDataStore.edit { prefs -> prefs[Keys.AUTOMIX_MIX_ALBUM] = enabled }
    }

    suspend fun setAutoMixArtTransition(enabled: Boolean) {
        context.settingsDataStore.edit { prefs -> prefs[Keys.AUTOMIX_ART_TRANSITION] = enabled }
    }

    suspend fun setAutoMixMiniPlayerArtTransition(enabled: Boolean) {
        context.settingsDataStore.edit { prefs -> prefs[Keys.AUTOMIX_MINI_ART_TRANSITION] = enabled }
    }

    suspend fun setAutoMixPerformanceMode(mode: AutoMixPerformanceMode) {
        context.settingsDataStore.edit { prefs -> prefs[Keys.AUTOMIX_PERFORMANCE] = mode.name }
    }

    suspend fun setSkipSilence(enabled: Boolean) {
        context.settingsDataStore.edit { prefs -> prefs[Keys.SKIP_SILENCE] = enabled }
    }

    suspend fun setSmartTrackBuffering(enabled: Boolean) {
        context.settingsDataStore.edit { prefs -> prefs[Keys.SMART_TRACK_BUFFERING] = enabled }
    }

    suspend fun setFadeOutBeforePausing(enabled: Boolean) {
        context.settingsDataStore.edit { prefs -> prefs[Keys.FADE_OUT_BEFORE_PAUSING] = enabled }
    }

    suspend fun setAutoPlayOnBluetoothConnection(enabled: Boolean) {
        context.settingsDataStore.edit { prefs -> prefs[Keys.AUTO_PLAY_BLUETOOTH] = enabled }
    }

    suspend fun setAllowPlaybackDuringCall(enabled: Boolean) {
        context.settingsDataStore.edit { prefs -> prefs[Keys.ALLOW_PLAYBACK_DURING_CALL] = enabled }
    }

    suspend fun setSpatialAudioEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { prefs -> prefs[Keys.SPATIAL_AUDIO] = enabled }
    }

    suspend fun setDownloadQuality(quality: DownloadQualityOption) {
        context.settingsDataStore.edit { prefs -> prefs[Keys.DOWNLOAD_QUALITY] = quality.name }
    }

    suspend fun setDownloadOverWifiOnly(enabled: Boolean) {
        context.settingsDataStore.edit { prefs -> prefs[Keys.DOWNLOAD_WIFI_ONLY] = enabled }
    }

    suspend fun setKeepPlaylistsUpdated(enabled: Boolean) {
        context.settingsDataStore.edit { prefs -> prefs[Keys.KEEP_PLAYLISTS_UPDATED] = enabled }
    }

    suspend fun setDownloadLikedSongs(enabled: Boolean) {
        context.settingsDataStore.edit { prefs -> prefs[Keys.DOWNLOAD_LIKED_SONGS] = enabled }
    }

    suspend fun setLocalMusicFolders(folders: Set<String>) {
        context.settingsDataStore.edit { prefs -> prefs[Keys.LOCAL_MUSIC_FOLDERS] = folders }
    }

    suspend fun toggleLocalMusicFolder(folderPath: String) {
        context.settingsDataStore.edit { prefs ->
            val current = prefs[Keys.LOCAL_MUSIC_FOLDERS] ?: emptySet()
            prefs[Keys.LOCAL_MUSIC_FOLDERS] = if (folderPath in current) current - folderPath else current + folderPath
        }
    }

    suspend fun setFilterNonMusicAudio(enabled: Boolean) {
        context.settingsDataStore.edit { prefs -> prefs[Keys.FILTER_NON_MUSIC_AUDIO] = enabled }
    }

    suspend fun setHomeSectionOrder(order: List<String>) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.HOME_SECTION_ORDER] = order.joinToString(",")
        }
    }

    suspend fun setHiddenHomeSections(hidden: Set<String>) {
        context.settingsDataStore.edit { prefs -> prefs[Keys.HIDDEN_HOME_SECTIONS] = hidden }
    }

    suspend fun resetHomeCustomization() {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.HOME_SECTION_ORDER] = HomeSectionItem.defaultOrderIds.joinToString(",")
            prefs[Keys.HIDDEN_HOME_SECTIONS] = emptySet()
        }
    }

    suspend fun setReplaceMusicVideosWithTracks(enabled: Boolean) {
        context.settingsDataStore.edit { prefs -> prefs[Keys.REPLACE_MV_WITH_TRACKS] = enabled }
    }

    suspend fun setHideRecents(enabled: Boolean) {
        context.settingsDataStore.edit { prefs -> prefs[Keys.HIDE_RECENTS] = enabled }
    }

    suspend fun setHideVideosFromHome(enabled: Boolean) {
        context.settingsDataStore.edit { prefs -> prefs[Keys.HIDE_VIDEOS_FROM_HOME] = enabled }
    }

    suspend fun setHideTopPicks(enabled: Boolean) {
        context.settingsDataStore.edit { prefs -> prefs[Keys.HIDE_TOP_PICKS] = enabled }
    }

    suspend fun setHideFindYourMood(enabled: Boolean) {
        context.settingsDataStore.edit { prefs -> prefs[Keys.HIDE_FIND_YOUR_MOOD] = enabled }
    }

    suspend fun setHideCategoryChips(enabled: Boolean) {
        context.settingsDataStore.edit { prefs -> prefs[Keys.HIDE_CATEGORY_CHIPS] = enabled }
    }

    suspend fun setSquareVideoThumbnails(enabled: Boolean) {
        context.settingsDataStore.edit { prefs -> prefs[Keys.SQUARE_VIDEO_THUMBNAILS] = enabled }
    }

    suspend fun setPodcastsEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { prefs -> prefs[Keys.PODCASTS_ENABLED] = enabled }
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

    val notifiedReleaseTag: Flow<String> = context.settingsDataStore.data.map { prefs ->
        prefs[Keys.NOTIFIED_RELEASE_TAG] ?: ""
    }

    suspend fun setNotifiedReleaseTag(tag: String) {
        if (tag.isBlank()) return
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.NOTIFIED_RELEASE_TAG] = tag
        }
    }

    suspend fun setLastfmEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.LASTFM_ENABLED] = enabled }
    }

    suspend fun setLastfmUsername(username: String) {
        context.settingsDataStore.edit { it[Keys.LASTFM_USERNAME] = username.trim() }
    }

    suspend fun setLastfmScrobbleEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.LASTFM_SCROBBLE_ENABLED] = enabled }
    }

    suspend fun setLastfmNowPlayingEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.LASTFM_NOW_PLAYING_ENABLED] = enabled }
    }

    suspend fun setLastfmPrimaryArtistOnly(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.LASTFM_PRIMARY_ARTIST_ONLY] = enabled }
    }

    suspend fun setScrobbleMinDurationSec(seconds: Int) {
        context.settingsDataStore.edit { it[Keys.SCROBBLE_MIN_DURATION_SEC] = seconds.coerceIn(15, 120) }
    }

    suspend fun setScrobbleDelayPercent(percent: Float) {
        context.settingsDataStore.edit { it[Keys.SCROBBLE_DELAY_PERCENT] = percent.coerceIn(0.1f, 1.0f) }
    }

    suspend fun setScrobbleDelaySeconds(seconds: Int) {
        context.settingsDataStore.edit { it[Keys.SCROBBLE_DELAY_SECONDS] = seconds.coerceIn(30, 300) }
    }

    suspend fun setLastfmEndpoint(endpoint: String) {
        context.settingsDataStore.edit { it[Keys.LASTFM_ENDPOINT] = endpoint.trim() }
    }

    suspend fun setDiscordRpcEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.DISCORD_RPC_ENABLED] = enabled }
    }

    suspend fun setDiscordAccountInfo(username: String, displayName: String, avatarUrl: String) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.DISCORD_USERNAME] = username.trim()
            prefs[Keys.DISCORD_DISPLAY_NAME] = displayName.trim()
            prefs[Keys.DISCORD_AVATAR_URL] = avatarUrl.trim()
        }
    }

    suspend fun setDiscordUseDetails(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.DISCORD_USE_DETAILS] = enabled }
    }

    suspend fun setDiscordShowAudioQuality(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.DISCORD_SHOW_AUDIO_QUALITY] = enabled }
    }

    suspend fun setDiscordAdvancedMode(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.DISCORD_ADVANCED_MODE] = enabled }
    }

    suspend fun setDiscordStatus(status: String) {
        context.settingsDataStore.edit { it[Keys.DISCORD_STATUS] = status.trim().ifBlank { "online" } }
    }

    suspend fun setDiscordActivityType(type: Int) {
        context.settingsDataStore.edit { it[Keys.DISCORD_ACTIVITY_TYPE] = type }
    }

    suspend fun setDiscordActivityName(name: String) {
        context.settingsDataStore.edit { it[Keys.DISCORD_ACTIVITY_NAME] = name.trim() }
    }

    suspend fun setDiscordButton1Text(text: String) {
        context.settingsDataStore.edit { it[Keys.DISCORD_BUTTON_1_TEXT] = text.trim() }
    }

    suspend fun setDiscordButton1Visible(visible: Boolean) {
        context.settingsDataStore.edit { it[Keys.DISCORD_BUTTON_1_VISIBLE] = visible }
    }

    suspend fun setDiscordButton2Text(text: String) {
        context.settingsDataStore.edit { it[Keys.DISCORD_BUTTON_2_TEXT] = text.trim() }
    }

    suspend fun setDiscordButton2Visible(visible: Boolean) {
        context.settingsDataStore.edit { it[Keys.DISCORD_BUTTON_2_VISIBLE] = visible }
    }

    suspend fun setListenTogetherBluetoothOffsetMs(offsetMs: Int) {
        context.settingsDataStore.edit { it[Keys.LISTEN_TOGETHER_BT_OFFSET_MS] = offsetMs.coerceIn(-500, 500) }
    }

    suspend fun setListenTogetherLastRoomCode(roomCode: String) {
        context.settingsDataStore.edit { it[Keys.LISTEN_TOGETHER_LAST_ROOM] = roomCode.trim().uppercase() }
    }

    suspend fun setListenTogetherProfile(displayName: String, avatar: String) {
        context.settingsDataStore.edit {
            it[Keys.LISTEN_TOGETHER_DISPLAY_NAME] = displayName.trim().take(28)
            it[Keys.LISTEN_TOGETHER_AVATAR] = avatar
        }
    }

    suspend fun setListenTogetherCooldownState(timestampsMs: List<Long>, cooldownUntilMs: Long) {
        context.settingsDataStore.edit {
            it[Keys.LISTEN_TOGETHER_CREATE_TIMESTAMPS] = timestampsMs.joinToString(",")
            it[Keys.LISTEN_TOGETHER_COOLDOWN_UNTIL_MS] = cooldownUntilMs.toString()
        }
    }

    suspend fun setSocialFriendId(friendId: String) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.SOCIAL_FRIEND_ID] = friendId.trim()
            if ((prefs[Keys.MEMBER_SINCE_MS]?.toLongOrNull() ?: 0L) <= 0L) {
                prefs[Keys.MEMBER_SINCE_MS] = System.currentTimeMillis().toString()
            }
        }
    }

    suspend fun setSocialProfile(displayName: String, avatar: String) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.SOCIAL_DISPLAY_NAME] = displayName.trim().take(28)
            prefs[Keys.SOCIAL_AVATAR] = avatar
            if ((prefs[Keys.MEMBER_SINCE_MS]?.toLongOrNull() ?: 0L) <= 0L) {
                prefs[Keys.MEMBER_SINCE_MS] = System.currentTimeMillis().toString()
            }
        }
    }

    suspend fun setSocialStatusMode(mode: String) {
        context.settingsDataStore.edit { it[Keys.SOCIAL_STATUS_MODE] = mode }
    }

    suspend fun ensureMemberSinceRecorded() {
        context.settingsDataStore.edit { prefs ->
            if ((prefs[Keys.MEMBER_SINCE_MS]?.toLongOrNull() ?: 0L) <= 0L) {
                prefs[Keys.MEMBER_SINCE_MS] = System.currentTimeMillis().toString()
            }
        }
    }

    data class ExportedPrefEntry(
        val key: String,
        val type: String,
        val value: String
    )

    private val excludedSecretKeys: Set<String> = setOf(
        Keys.TG_API_ID.name,
        Keys.TG_API_HASH.name,
        Keys.TG_PHONE.name,
        Keys.TG_BOT_TOKEN.name,
        Keys.LASTFM_USERNAME.name,
        Keys.DISCORD_USERNAME.name,
        Keys.DISCORD_DISPLAY_NAME.name,
        Keys.DISCORD_AVATAR_URL.name,
        Keys.SOCIAL_FRIEND_ID.name
    )

    private val addonPreferenceKeyNames: Set<String> = setOf(
        Keys.ADDON_DOWNLOAD_URI.name,
        Keys.ADDON_DOWNLOAD_LABEL.name,
        Keys.DEFAULT_TO_ADDON_SEARCH.name,
        Keys.DIRECT_STREAM_FROM_ADDONS.name,
        Keys.ADDON_LENGTH_TOLERANCE_SEC.name,
        Keys.BUILTIN_YT_MUSIC_ENABLED.name,
        Keys.HIDE_VIDEO_SONGS.name
    )

    suspend fun exportSafePreferences(includeAddonPrefs: Boolean = true): List<ExportedPrefEntry> {
        val prefs = context.settingsDataStore.data.first()
        return prefs.asMap().entries.mapNotNull { (prefKey, rawVal) ->
            val name = prefKey.name
            if (name in excludedSecretKeys) return@mapNotNull null
            if (!includeAddonPrefs && name in addonPreferenceKeyNames) return@mapNotNull null
            when (rawVal) {
                is Boolean -> ExportedPrefEntry(name, "BOOL", rawVal.toString())
                is Int -> ExportedPrefEntry(name, "INT", rawVal.toString())
                is Float -> ExportedPrefEntry(name, "FLOAT", rawVal.toString())
                is String -> ExportedPrefEntry(name, "STRING", rawVal)
                is Set<*> -> {
                    val arr = JSONArray()
                    rawVal.filterIsInstance<String>().forEach { arr.put(it) }
                    ExportedPrefEntry(name, "STRING_SET", arr.toString())
                }
                else -> null
            }
        }.sortedBy { it.key }
    }

    suspend fun importSafePreferences(
        entries: List<ExportedPrefEntry>,
        allowGeneralSettings: Boolean = true,
        allowAddonSettings: Boolean = true
    ): Int {
        if (entries.isEmpty()) return 0
        var applied = 0
        context.settingsDataStore.edit { mutable ->
            for (entry in entries) {
                val keyName = entry.key.trim()
                if (keyName.isBlank() || keyName in excludedSecretKeys) continue
                val isAddonPref = keyName in addonPreferenceKeyNames
                if (isAddonPref && !allowAddonSettings) continue
                if (!isAddonPref && !allowGeneralSettings) continue
                when (entry.type.uppercase()) {
                    "BOOL" -> entry.value.toBooleanStrictOrNull()?.let { v ->
                        mutable[booleanPreferencesKey(keyName)] = v
                        applied++
                    }
                    "INT" -> entry.value.toIntOrNull()?.let { v ->
                        mutable[intPreferencesKey(keyName)] = v
                        applied++
                    }
                    "FLOAT" -> entry.value.toFloatOrNull()?.let { v ->
                        mutable[floatPreferencesKey(keyName)] = v
                        applied++
                    }
                    "STRING" -> {
                        mutable[stringPreferencesKey(keyName)] = entry.value
                        applied++
                    }
                    "STRING_SET" -> {
                        val parsed = runCatching {
                            val arr = JSONArray(entry.value)
                            buildSet {
                                for (i in 0 until arr.length()) add(arr.optString(i))
                            }
                        }.getOrNull()
                        if (parsed != null) {
                            mutable[stringSetPreferencesKey(keyName)] = parsed
                            applied++
                        }
                    }
                }
            }
        }
        return applied
    }
}
