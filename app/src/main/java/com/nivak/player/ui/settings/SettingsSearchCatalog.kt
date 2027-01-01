package com.nivak.player.ui.settings

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AllInclusive
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.BlurCircular
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.BurstMode
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CellTower
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.CropSquare
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Gradient
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.HistoryToggleOff
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LabelOff
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.LinearScale
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Opacity
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SlowMotionVideo
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.ui.graphics.vector.ImageVector
import com.nivak.player.domain.model.AppSettings
import com.nivak.player.domain.search.FuzzySearchEngine
import com.nivak.player.ui.components.NivakModernIcons

enum class SettingsDestination(val displayName: String) {
    MAIN("Settings"),
    PROFILE("Profile & Integrations"),
    DOWNLOADS("Downloads"),
    PLAYBACK("Playback"),
    TRANSITIONS("Music Transitions"),
    AUTOMIX_PERFORMANCE("Automix performance"),
    CONTENT_PREFERENCES("Content Preferences"),
    APPEARANCE("Appearance"),
    GRAPHICS("Look and Feel"),
    LOCK_SCREEN("Lock Screen"),
    LOCAL_MUSIC("Local music"),
    SPOTIFY_CANVAS("Spotify Canvas"),
    STREAMING("Streaming"),
    INTEGRATIONS("Integrations"),
    DISCORD_RPC("Discord"),
    LASTFM("Last.fm"),
    PO_TOKEN("PO Token Generator"),
    ADDONS("Sources & Addons"),
    AUDIO_LAB("Audio Lab"),
    AUDIO_LAB_STAGE("Stage"),
    AUDIO_LAB_FX("Audio FX"),
    AUDIO_LAB_PITCH_SPEED("Pitch & Speed"),
    AUDIO_LAB_PASS("Audio Pass"),
    EQUALIZER("Equalizer"),
    BACKUP_RESTORE("Backup & Restore"),
    APP_UPDATE("App update"),
    ANNOUNCEMENTS("Announcements"),
    ABOUT("About Nivak")
}

sealed interface SettingsSearchHit {
    val id: String
    val title: String
    val subtitle: String
    val categoryLabel: String
    val destination: SettingsDestination
    val icon: ImageVector

    data class MenuHit(
        override val id: String,
        override val title: String,
        override val subtitle: String,
        override val categoryLabel: String,
        override val destination: SettingsDestination,
        override val icon: ImageVector
    ) : SettingsSearchHit

    data class ToggleHit(
        override val id: String,
        override val title: String,
        override val subtitle: String,
        override val categoryLabel: String,
        override val destination: SettingsDestination,
        override val icon: ImageVector,
        val checked: Boolean,
        val enabled: Boolean = true,
        val onToggle: (Boolean) -> Unit
    ) : SettingsSearchHit
}

data class SettingsSearchCallbacks(
    val onDynamicColorChange: (Boolean) -> Unit = {},
    val onColorFromCustomBgChange: (Boolean) -> Unit = {},
    val onReducedEffectsChange: (Boolean) -> Unit = {},
    val onForceMaxRefreshRateChange: (Boolean) -> Unit = {},
    val onHideStatusBarChange: (Boolean) -> Unit = {},
    val onHapticsChange: (Boolean) -> Unit = {},
    val onAnimatedArtworkChange: (Boolean) -> Unit = {},
    val onAnimatedArtistCanvasChange: (Boolean) -> Unit = {},
    val onAnimatedArtworkMobileDataChange: (Boolean) -> Unit = {},
    val onLiveBackgroundChange: (Boolean) -> Unit = {},
    val onLrclibEnabledChange: (Boolean) -> Unit = {},
    val onBlurUnfocusedLyricsChange: (Boolean) -> Unit = {},
    val onLoudnessNormalizationChange: (Boolean) -> Unit = {},
    val onLoudnessDisableOnSpeakerChange: (Boolean) -> Unit = {},
    val onAutoMixEnabledChange: (Boolean) -> Unit = {},
    val onAutoMixMixAlbumTracksChange: (Boolean) -> Unit = {},
    val onAutoMixMiniPlayerArtTransitionChange: (Boolean) -> Unit = {},
    val onSkipSilenceChange: (Boolean) -> Unit = {},
    val onSmartTrackBufferingChange: (Boolean) -> Unit = {},
    val onFadeOutBeforePausingChange: (Boolean) -> Unit = {},
    val onAutoPlayOnBluetoothChange: (Boolean) -> Unit = {},
    val onAllowPlaybackDuringCallChange: (Boolean) -> Unit = {},
    val onGaplessChange: (Boolean) -> Unit = {},
    val onEqualizerEnabledChange: (Boolean) -> Unit = {},
    val onShowSpeedDialChange: (Boolean) -> Unit = {},
    val onReplaceMusicVideosChange: (Boolean) -> Unit = {},
    val onPodcastsEnabledChange: (Boolean) -> Unit = {},
    val onHideRecentsChange: (Boolean) -> Unit = {},
    val onHideVideosFromHomeChange: (Boolean) -> Unit = {},
    val onHideTopPicksChange: (Boolean) -> Unit = {},
    val onHideFindYourMoodChange: (Boolean) -> Unit = {},
    val onHideCategoryChipsChange: (Boolean) -> Unit = {},
    val onSquareVideoThumbnailsChange: (Boolean) -> Unit = {},
    val onDownloadOverWifiOnlyChange: (Boolean) -> Unit = {},
    val onKeepPlaylistsUpdatedChange: (Boolean) -> Unit = {},
    val onDownloadLikedSongsChange: (Boolean) -> Unit = {},
    val onFilterNonMusicAudioChange: (Boolean) -> Unit = {},
    val onTelegramEnabledChange: (Boolean) -> Unit = {},
    val onDefaultToAddonSearchChange: (Boolean) -> Unit = {},
    val onDirectStreamFromAddonsChange: (Boolean) -> Unit = {},
    val onDiscordRpcEnabledChange: (Boolean) -> Unit = {},
    val onLastfmEnabledChange: (Boolean) -> Unit = {}
)

object SettingsSearchCatalog {

    private data class Candidate(
        val hit: SettingsSearchHit,
        val keywords: String
    )

    fun search(
        query: String,
        settings: AppSettings,
        callbacks: SettingsSearchCallbacks = SettingsSearchCallbacks(),
        hasAddons: Boolean = true,
        limit: Int = 40
    ): List<SettingsSearchHit> {
        val clean = query.trim()
        if (clean.isBlank()) return emptyList()
        val candidates = buildCandidates(settings, callbacks, hasAddons)
        return candidates
            .mapNotNull { cand ->
                val score = scoreEntry(
                    query = clean,
                    title = cand.hit.title,
                    category = cand.hit.categoryLabel,
                    subtitle = cand.hit.subtitle,
                    keywords = cand.keywords
                )
                if (score > 0.0) cand.hit to score else null
            }
            .sortedWith(
                compareByDescending<Pair<SettingsSearchHit, Double>> { it.second }
                    .thenBy { if (it.first is SettingsSearchHit.MenuHit) 0 else 1 }
                    .thenBy { it.first.title.lowercase() }
            )
            .take(limit)
            .map { it.first }
    }

    internal fun scoreEntry(
        query: String,
        title: String,
        category: String,
        subtitle: String,
        keywords: String
    ): Double {
        val qLower = query.trim().lowercase()
        if (qLower.isBlank()) return 0.0
        val titleLower = title.lowercase()
        val catLower = category.lowercase()
        val extraLower = "$subtitle $keywords".lowercase()

        var score = 0.0
        if (titleLower == qLower) score += 220.0
        else if (titleLower.startsWith(qLower)) score += 150.0
        else if (titleLower.contains(qLower)) score += 110.0

        if (catLower.startsWith(qLower)) score += 80.0
        else if (catLower.contains(qLower)) score += 55.0

        if (extraLower.contains(qLower)) score += 45.0

        val qTokens = qLower.split(' ', '_', '-', '/').filter { it.isNotBlank() }
        if (qTokens.size > 1 && qTokens.all { tok -> titleLower.contains(tok) || catLower.contains(tok) || extraLower.contains(tok) }) {
            score += 70.0
        }

        if (score == 0.0) {
            val fuzzy = FuzzySearchEngine.scoreTextPair(query, title, "$category $keywords")
            if (fuzzy >= 45.0) score += fuzzy
        }
        return score
    }

    private fun buildCandidates(
        s: AppSettings,
        cb: SettingsSearchCallbacks,
        hasAddons: Boolean
    ): List<Candidate> = listOf(
        // ── Settings Pages / Menus ──
        Candidate(
            SettingsSearchHit.MenuHit("menu_profile", "Profile & Integrations", "Google account, Discord Rich Presence & Last.fm scrobbling", "Account", SettingsDestination.PROFILE, Icons.Rounded.Person),
            "account google profile integrations discord lastfm sign in sign out"
        ),
        Candidate(
            SettingsSearchHit.MenuHit("menu_appearance", "Appearance", "Theme mode, color profile, player styles, artwork & lyrics", "Menu", SettingsDestination.APPEARANCE, Icons.Rounded.Palette),
            "theme dark light color profile player style lyrics font wallpaper"
        ),
        Candidate(
            SettingsSearchHit.MenuHit("menu_lock_screen", "Lock Screen", "Full-screen lock screen player, clock, canvas, lyrics & flashlight", "Menu", SettingsDestination.LOCK_SCREEN, Icons.Rounded.Lock),
            "lock screen lockscreen keyguard clock animated artwork tall artwork flashlight keep awake paused"
        ),
        Candidate(
            SettingsSearchHit.MenuHit("menu_playback", "Playback", "Skip silence, buffering, Bluetooth, gapless & haptics", "Menu", SettingsDestination.PLAYBACK, Icons.Rounded.GraphicEq),
            "skip silence buffering bluetooth call gapless haptics"
        ),
        Candidate(
            SettingsSearchHit.MenuHit("menu_audio_lab", "Audio Lab", "Equalizer, spatial stage, audio FX, quality, transitions & passthrough", "Menu", SettingsDestination.AUDIO_LAB, Icons.Rounded.Equalizer),
            "audio lab dsp eq stage 3d reverb 8d loudness spatial quality transitions crossmix pass dac"
        ),
        Candidate(
            SettingsSearchHit.MenuHit("menu_stage", "Stage", "3D acoustic room with draggable vocal, stereo, ambience & sub sources", "Audio Lab", SettingsDestination.AUDIO_LAB_STAGE, Icons.Rounded.GraphicEq),
            "stage 3d room spatializer speaker headphones positioning"
        ),
        Candidate(
            SettingsSearchHit.MenuHit("menu_audio_fx", "Audio FX", "Reverb, 8D Audio, Loudness & Dynamics, and Spatial Audio", "Audio Lab", SettingsDestination.AUDIO_LAB_FX, Icons.Rounded.Tune),
            "reverb 8d rotation loudness compressor dynamics spatial crossfeed mono"
        ),
        Candidate(
            SettingsSearchHit.MenuHit("menu_pitch_speed", "Pitch & Speed", "Adjust tempo & pitch or pick Slowed + Reverb & Sped Up templates", "Audio Lab", SettingsDestination.AUDIO_LAB_PITCH_SPEED, Icons.Rounded.Speed),
            "pitch speed tempo slowed reverb sped up deep vocals nightcore"
        ),
        Candidate(
            SettingsSearchHit.MenuHit("menu_audio_pass", "Audio Pass", "USB DAC bit-perfect passthrough, hi-res 32-bit, resampler & codecs", "Audio Lab • Playback", SettingsDestination.AUDIO_LAB_PASS, Icons.Rounded.BluetoothAudio),
            "audio pass bit perfect usb dac hi-res 32-bit float resampler bluetooth ldac signal path"
        ),
        Candidate(
            SettingsSearchHit.MenuHit("menu_content", "Content Preferences", "Home sections, speed dial, music videos & podcasts", "Menu", SettingsDestination.CONTENT_PREFERENCES, Icons.Rounded.DashboardCustomize),
            "customize home mood chips recents podcasts music videos filter"
        ),
        Candidate(
            SettingsSearchHit.MenuHit("menu_streaming", "Streaming", "Telegram TDLib channel streaming & lossless stream options", "Menu", SettingsDestination.STREAMING, Icons.Rounded.CloudQueue),
            "telegram tdlib channel streaming lossless bot"
        ),
        Candidate(
            SettingsSearchHit.MenuHit("menu_addons", "Audio Quality & Sources", "BitChord Hi-Res addons, source order & download folder", "Audio Lab • Playback", SettingsDestination.ADDONS, Icons.Rounded.Extension),
            "audio quality bitchord addons sources hi-res flac lossless tolerance folder"
        ),
        Candidate(
            SettingsSearchHit.MenuHit("menu_local", "Local music", "Select device folders & filter non-music audio clips", "Menu", SettingsDestination.LOCAL_MUSIC, Icons.Rounded.FolderOpen),
            "folders storage offline scan wav ringtones"
        ),
        Candidate(
            SettingsSearchHit.MenuHit("menu_downloads", "Downloads", "Download quality, Wi-Fi only, auto-update playlists & liked songs", "Menu", SettingsDestination.DOWNLOADS, Icons.Rounded.Download),
            "offline save mp3 flac opus wifi liked"
        ),
        Candidate(
            SettingsSearchHit.MenuHit("menu_equalizer", "Equalizer", "10-band parametric EQ, preamp, response curve & profiles", "Audio Lab", SettingsDestination.EQUALIZER, Icons.Rounded.Equalizer),
            "eq dsp 10-band preamp presets json import export system equalizer"
        ),
        Candidate(
            SettingsSearchHit.MenuHit("menu_backup", "Backup & Restore", "Create or restore CSV backup for settings, playlists, likes & addons", "Data", SettingsDestination.BACKUP_RESTORE, Icons.Rounded.Backup),
            "csv export import restore backup archivetune data"
        ),
        Candidate(
            SettingsSearchHit.MenuHit("menu_spotify_canvas", "Spotify Canvas", "Configure sp_dc cookie and canvas behavior", "Appearance", SettingsDestination.SPOTIFY_CANVAS, NivakModernIcons.Spotify),
            "sp_dc spotify motion canvas loop"
        ),
        Candidate(
            SettingsSearchHit.MenuHit("menu_discord", "Discord Rich Presence", "Show what you are playing on your Discord profile", "Profile & Integrations", SettingsDestination.DISCORD_RPC, DiscordMarkIcon),
            "rpc discord token status preview rich presence"
        ),
        Candidate(
            SettingsSearchHit.MenuHit("menu_lastfm", "Last.fm Scrobbling", "Sign in and scrobble tracks to Last.fm", "Profile & Integrations", SettingsDestination.LASTFM, Icons.Rounded.History),
            "scrobble lastfm now playing api"
        ),
        Candidate(
            SettingsSearchHit.MenuHit("menu_updates", "App update", "Check GitHub Releases and install verified APK updates", "More", SettingsDestination.APP_UPDATE, Icons.Rounded.SystemUpdate),
            "version changelog apk release download"
        ),
        Candidate(
            SettingsSearchHit.MenuHit("menu_announcements", "Announcements", "View release notices and developer news", "More", SettingsDestination.ANNOUNCEMENTS, Icons.Rounded.NotificationsActive),
            "news notices inbox alerts"
        ),
        Candidate(
            SettingsSearchHit.MenuHit("menu_about", "About Nivak", "App version, developer info & links", "More", SettingsDestination.ABOUT, Icons.Rounded.Info),
            "about github developer vaibhav credits"
        ),

        // ── Appearance & Look and Feel Toggles & Values ──
        Candidate(
            SettingsSearchHit.MenuHit("val_theme_mode", "Theme Mode", if (s.themeMode == com.nivak.player.domain.model.AppThemeMode.LIGHT) "Light" else "Dark", "Look and Feel", SettingsDestination.GRAPHICS, Icons.Rounded.Palette),
            "dark light theme mode"
        ),
        Candidate(
            SettingsSearchHit.MenuHit("val_oled_dark", "OLED Dark", if (s.pureBlackDark) "Pure black (#000000)" else "Off", "Look and Feel", SettingsDestination.GRAPHICS, Icons.Rounded.Opacity),
            "oled pure black amoled dark"
        ),
        Candidate(
            SettingsSearchHit.ToggleHit("tog_dynamic_color", "Dynamic Theme (Playing Song)", "Theme Home, MiniPlayer & NavBar from active artwork", "Look and Feel", SettingsDestination.GRAPHICS, Icons.Rounded.ColorLens, s.dynamicSongTheme, onToggle = cb.onDynamicColorChange),
            "dynamic color song artwork palette miniplayer navbar"
        ),
        Candidate(
            SettingsSearchHit.MenuHit("val_custom_bg_image", "Custom Image Background", if (s.customBackgroundImageUri.isNotBlank()) "Custom wallpaper active" else "Not set", "Look and Feel", SettingsDestination.GRAPHICS, Icons.Rounded.Wallpaper),
            "custom image background wallpaper photo files blur"
        ),
        Candidate(
            SettingsSearchHit.ToggleHit("tog_custom_bg_color", "Pick Color from Custom Image", "Theme app colors from custom background image", "Look and Feel", SettingsDestination.GRAPHICS, Icons.Rounded.ColorLens, s.colorFromCustomBg, enabled = s.customBackgroundImageUri.isNotBlank(), onToggle = cb.onColorFromCustomBgChange),
            "wallpaper palette pick color custom background image"
        ),
        Candidate(
            SettingsSearchHit.MenuHit("val_quick_picks_mode", "Quick Picks Display Mode", s.quickPicksDisplayMode.displayName, "Appearance • Home", SettingsDestination.APPEARANCE, Icons.Rounded.Style),
            "carousel card list quick picks home"
        ),
        Candidate(
            SettingsSearchHit.MenuHit("val_home_bg_style", "Home Background Effect", if (s.customBackgroundImageUri.isNotBlank()) "Disabled (Custom image)" else s.homeBackgroundStyle.displayName, "Look and Feel", SettingsDestination.GRAPHICS, Icons.Rounded.Wallpaper),
            "particles tonal circles rings mesh grid snow space lava aurora pixel dot"
        ),
        Candidate(
            SettingsSearchHit.MenuHit("menu_graphics_perf", "Look and Feel", "Theme, dynamic colors, custom image, blur & background", "Menu", SettingsDestination.GRAPHICS, Icons.Rounded.Speed),
            "look feel gpu graphics performance blur radius parallax startup background theme"
        ),
        Candidate(
            SettingsSearchHit.MenuHit("menu_transitions", "Music Transitions", s.transitionMode.displayName, "Audio Lab • Playback", SettingsDestination.TRANSITIONS, Icons.Rounded.SwapHoriz),
            "crossfade crossmix automix transitions overlap tempo"
        ),
        Candidate(
            SettingsSearchHit.ToggleHit("tog_reduced_glass", "Reduced Glass Effect", "Pause blur and heavy fluid gradients", "Look and Feel", SettingsDestination.GRAPHICS, Icons.Rounded.Opacity, s.reducedEffects, onToggle = cb.onReducedEffectsChange),
            "blur transparency glass performance battery"
        ),
        Candidate(
            SettingsSearchHit.ToggleHit("tog_refresh_rate", "Force Max Refresh Rate", "Lock display to highest supported Hz", "Appearance", SettingsDestination.APPEARANCE, Icons.Rounded.Speed, s.forceMaxRefreshRate, onToggle = cb.onForceMaxRefreshRateChange),
            "90hz 120hz fps smooth screen"
        ),
        Candidate(
            SettingsSearchHit.ToggleHit("tog_hide_status_bar", "Hide Status Bar", "Hide status bar in player, lyrics & collections", "Appearance", SettingsDestination.APPEARANCE, Icons.Rounded.Fullscreen, s.hideStatusBar, onToggle = cb.onHideStatusBarChange),
            "fullscreen immersive notch clock"
        ),
        Candidate(
            SettingsSearchHit.MenuHit("val_default_lib_tab", "Default Library Tab", s.defaultLibraryTab.name.lowercase().replaceFirstChar { it.uppercase() }, "Appearance", SettingsDestination.APPEARANCE, Icons.Rounded.LibraryMusic),
            "playlists albums artists folders default tab"
        ),
        Candidate(
            SettingsSearchHit.MenuHit("val_player_styles", "Player Styles", s.playerTheme.displayName, "Appearance • Player", SettingsDestination.APPEARANCE, Icons.Rounded.Style),
            "immersive supernova player theme layout"
        ),
        Candidate(
            SettingsSearchHit.MenuHit("val_transitions", "Transition Themes", s.musicChangeTransition.displayName, "Appearance • Player", SettingsDestination.APPEARANCE, Icons.Rounded.SwapHoriz),
            "shatter slide fade song change animation"
        ),
        Candidate(
            SettingsSearchHit.MenuHit("val_progress_bar", "Progress Slider", s.progressBarStyle.displayName, "Appearance • Player", SettingsDestination.APPEARANCE, Icons.Rounded.LinearScale),
            "wavy linear squiggly progress bar seek"
        ),
        Candidate(
            SettingsSearchHit.ToggleHit("tog_anim_covers", "Animated Song Covers", "Play motion album artwork in player", "Appearance • Player", SettingsDestination.APPEARANCE, Icons.Rounded.SlowMotionVideo, s.animatedArtworkEnabled, onToggle = cb.onAnimatedArtworkChange),
            "apple music motion canvas cover art"
        ),
        Candidate(
            SettingsSearchHit.ToggleHit("tog_anim_artist", "Animated Artist Canvas", "Play motion artwork on artist pages", "Appearance • Player", SettingsDestination.APPEARANCE, Icons.Rounded.Person, s.animatedArtistCanvasEnabled, onToggle = cb.onAnimatedArtistCanvasChange),
            "artist banner video motion"
        ),
        Candidate(
            SettingsSearchHit.ToggleHit("tog_canvas_mobile", "Canvas on Mobile Data", "Stream motion artwork over cellular data", "Appearance • Player", SettingsDestination.APPEARANCE, Icons.Rounded.CellTower, s.animatedArtworkOnMobileData, onToggle = cb.onAnimatedArtworkMobileDataChange),
            "cellular 4g 5g mobile data motion"
        ),
        Candidate(
            SettingsSearchHit.ToggleHit("tog_live_bg", "Live Background", "Animate color gradients behind player & lyrics", "Appearance • Player", SettingsDestination.APPEARANCE, Icons.Rounded.Wallpaper, s.liveBackground, onToggle = cb.onLiveBackgroundChange),
            "gradient fluid motion background"
        ),
        Candidate(
            SettingsSearchHit.MenuHit("val_lyrics_sources", "Lyrics Source Selector", "${s.enabledLyricsProviders.size} enabled", "Appearance • Lyrics", SettingsDestination.APPEARANCE, Icons.AutoMirrored.Rounded.FormatListBulleted),
            "lrclib betterlyrics lyricsplus simpmusic genius kugou"
        ),
        Candidate(
            SettingsSearchHit.MenuHit("val_lyrics_anim", "Animation Selector", s.lyricsStyle.displayName, "Appearance • Lyrics", SettingsDestination.APPEARANCE, Icons.Rounded.Animation),
            "apple music word sync bubble lyrics style"
        ),
        Candidate(
            SettingsSearchHit.ToggleHit("tog_synced_lyrics", "Synced lyrics", "Fetch time-synced lyrics automatically", "Appearance • Lyrics", SettingsDestination.APPEARANCE, Icons.Rounded.Lyrics, s.lrclibEnabled, onToggle = cb.onLrclibEnabledChange),
            "lrc ttml word by word"
        ),
        Candidate(
            SettingsSearchHit.ToggleHit("tog_blur_lyrics", "Blur unfocused lyrics", "Softly blur inactive lines during playback", "Appearance • Lyrics", SettingsDestination.APPEARANCE, Icons.Rounded.BlurCircular, s.blurUnfocusedLyrics, onToggle = cb.onBlurUnfocusedLyricsChange),
            "lyrics blur inactive lines"
        ),

        // ── Audio Lab & Playback Settings ──
        Candidate(
            SettingsSearchHit.MenuHit("val_output_precision", "Hi-res output (32-bit)", s.outputPrecisionMode.displayName, "Audio Lab • Audio Pass", SettingsDestination.AUDIO_LAB_PASS, Icons.Rounded.GraphicEq),
            "16-bit pcm 32-bit float audiotrack bit depth dac precision"
        ),
        Candidate(
            SettingsSearchHit.ToggleHit("tog_loudness", "Loudness normalization", "Level every track to the same volume", "Audio Lab • Audio FX", SettingsDestination.AUDIO_LAB_FX, Icons.AutoMirrored.Rounded.VolumeUp, s.loudnessNormalization, onToggle = cb.onLoudnessNormalizationChange),
            "replaygain volume normalization boost"
        ),
        Candidate(
            SettingsSearchHit.ToggleHit("tog_loudness_speaker", "Disable on Phone Speaker", "Skip loudness boost on built-in speaker", "Audio Lab • Audio FX", SettingsDestination.AUDIO_LAB_FX, Icons.Rounded.PhoneAndroid, s.loudnessDisableOnSpeaker, onToggle = cb.onLoudnessDisableOnSpeakerChange),
            "speaker phone loudness"
        ),
        Candidate(
            SettingsSearchHit.ToggleHit("tog_automix", "Automix", "Blend transitions between songs automatically", "Audio Lab • Transitions", SettingsDestination.TRANSITIONS, Icons.Rounded.AutoAwesome, s.autoMixEnabled, onToggle = cb.onAutoMixEnabledChange),
            "crossfade blend beatmix dj transition"
        ),
        Candidate(
            SettingsSearchHit.ToggleHit("tog_mix_album", "Mix album tracks", "Blend consecutive tracks from the same album", "Audio Lab • Transitions", SettingsDestination.TRANSITIONS, Icons.Rounded.Album, s.autoMixMixAlbumTracks, onToggle = cb.onAutoMixMixAlbumTracksChange),
            "album automix gapless"
        ),
        Candidate(
            SettingsSearchHit.ToggleHit("tog_mini_art_trans", "Mini-player art transition", "Animate cover blend in mini-player during AutoMix", "Audio Lab • Transitions", SettingsDestination.TRANSITIONS, Icons.Rounded.BurstMode, s.autoMixMiniPlayerArtTransition, onToggle = cb.onAutoMixMiniPlayerArtTransitionChange),
            "miniplayer automix artwork"
        ),
        Candidate(
            SettingsSearchHit.MenuHit("val_automix_style", "Automix style", s.autoMixStyle.displayName, "Audio Lab • Transitions", SettingsDestination.TRANSITIONS, Icons.Rounded.Tune),
            "smooth blend club sweep 3s 6s 9s"
        ),
        Candidate(
            SettingsSearchHit.MenuHit("val_automix_perf", "Automix performance", s.autoMixPerformanceMode.displayName, "Audio Lab • Transitions", SettingsDestination.AUTOMIX_PERFORMANCE, Icons.Rounded.Speed),
            "cpu balanced battery analysis"
        ),
        Candidate(
            SettingsSearchHit.ToggleHit("tog_skip_silence", "Skip silence", "Trim silent gaps longer than 1 second", "Playback", SettingsDestination.PLAYBACK, Icons.Rounded.ContentCut, s.skipSilence, onToggle = cb.onSkipSilenceChange),
            "trim silence gap"
        ),
        Candidate(
            SettingsSearchHit.ToggleHit("tog_smart_buffer", "Smart track buffering", "Buffer full track to prevent stutters", "Playback", SettingsDestination.PLAYBACK, Icons.Rounded.CloudDone, s.smartTrackBuffering, onToggle = cb.onSmartTrackBufferingChange),
            "cache preload buffering"
        ),
        Candidate(
            SettingsSearchHit.ToggleHit("tog_haptics", "Haptic feedback", "Vibrate on player controls & track changes", "Playback", SettingsDestination.PLAYBACK, Icons.Rounded.Vibration, s.hapticsEnabled, onToggle = cb.onHapticsChange),
            "vibration tactile"
        ),
        Candidate(
            SettingsSearchHit.ToggleHit("tog_fade_pause", "Fade out before pausing", "Gradually lower volume when pausing", "Playback", SettingsDestination.PLAYBACK, Icons.Rounded.Bedtime, s.fadeOutBeforePausing, onToggle = cb.onFadeOutBeforePausingChange),
            "fade pause sleep"
        ),
        Candidate(
            SettingsSearchHit.ToggleHit("tog_bt_autoplay", "Auto-play on Bluetooth connection", "Resume music when Bluetooth audio connects", "Playback", SettingsDestination.PLAYBACK, Icons.Rounded.BluetoothAudio, s.autoPlayOnBluetoothConnection, onToggle = cb.onAutoPlayOnBluetoothChange),
            "bluetooth headphones car speaker"
        ),
        Candidate(
            SettingsSearchHit.ToggleHit("tog_call_playback", "Allow playback on call", "Keep music playing during phone calls", "Playback", SettingsDestination.PLAYBACK, Icons.Rounded.Call, s.allowPlaybackDuringCall, onToggle = cb.onAllowPlaybackDuringCallChange),
            "call ringtone audio focus"
        ),
        Candidate(
            SettingsSearchHit.ToggleHit("tog_gapless", "Gapless playback", "Remove pauses between consecutive tracks", "Playback", SettingsDestination.PLAYBACK, Icons.Rounded.AllInclusive, s.gaplessPlayback, onToggle = cb.onGaplessChange),
            "gapless continuous"
        ),
        Candidate(
            SettingsSearchHit.ToggleHit("tog_eq_enable", "Enable Equalizer", "Turn 10-band Audio Lab equalizer on or off", "Audio Lab • Equalizer", SettingsDestination.EQUALIZER, Icons.Rounded.Equalizer, s.equalizerEnabled, onToggle = cb.onEqualizerEnabledChange),
            "equalizer eq bass boost"
        ),

        // ── Content Preferences ──
        Candidate(
            SettingsSearchHit.ToggleHit("tog_speed_dial", "Speed dial", "Show Listen again grid at the top of Home", "Content Preferences", SettingsDestination.CONTENT_PREFERENCES, Icons.Rounded.Bolt, s.showSpeedDial, onToggle = cb.onShowSpeedDialChange),
            "listen again home grid pinned"
        ),
        Candidate(
            SettingsSearchHit.ToggleHit("tog_replace_mv", "Replace music videos with tracks", "Prefer official ATV audio tracks over music videos", "Content Preferences", SettingsDestination.CONTENT_PREFERENCES, Icons.Rounded.MusicNote, s.replaceMusicVideosWithTracks, onToggle = cb.onReplaceMusicVideosChange),
            "hide video songs audio only atv"
        ),
        Candidate(
            SettingsSearchHit.ToggleHit("tog_podcasts", "Podcasts", "Enable podcast shows and episodes in app", "Content Preferences", SettingsDestination.CONTENT_PREFERENCES, Icons.Rounded.Podcasts, s.podcastsEnabled, onToggle = cb.onPodcastsEnabledChange),
            "podcast shows episodes talk"
        ),
        Candidate(
            SettingsSearchHit.ToggleHit("tog_hide_recents", "Hide Recents", "Hide recently played shelf on Home", "Content Preferences", SettingsDestination.CONTENT_PREFERENCES, Icons.Rounded.HistoryToggleOff, s.hideRecents, onToggle = cb.onHideRecentsChange),
            "recents history home"
        ),
        Candidate(
            SettingsSearchHit.ToggleHit("tog_hide_home_videos", "Hide videos from Home", "Hide video-only shelves on Home screen", "Content Preferences", SettingsDestination.CONTENT_PREFERENCES, Icons.Rounded.VideocamOff, s.hideVideosFromHome, onToggle = cb.onHideVideosFromHomeChange),
            "videos home shelves"
        ),
        Candidate(
            SettingsSearchHit.ToggleHit("tog_hide_top_picks", "Hide Top Picks for You", "Hide Top Picks shelf on Home", "Content Preferences", SettingsDestination.CONTENT_PREFERENCES, Icons.Rounded.AutoAwesome, s.hideTopPicks, onToggle = cb.onHideTopPicksChange),
            "top picks quick picks home"
        ),
        Candidate(
            SettingsSearchHit.ToggleHit("tog_hide_moods", "Hide Find Your Mood", "Hide mood & genre tiles on Home", "Content Preferences", SettingsDestination.CONTENT_PREFERENCES, Icons.Rounded.Star, s.hideFindYourMood, onToggle = cb.onHideFindYourMoodChange),
            "moods genres home"
        ),
        Candidate(
            SettingsSearchHit.ToggleHit("tog_hide_chips", "Hide Category Chips", "Hide filter chips above Home feed", "Content Preferences", SettingsDestination.CONTENT_PREFERENCES, Icons.Rounded.LabelOff, s.hideCategoryChips, onToggle = cb.onHideCategoryChipsChange),
            "chips filter energized workout relax"
        ),
        Candidate(
            SettingsSearchHit.ToggleHit("tog_square_thumbs", "Square video thumbnails", "Crop widescreen video artwork to square", "Content Preferences", SettingsDestination.CONTENT_PREFERENCES, Icons.Rounded.CropSquare, s.squareVideoThumbnails, onToggle = cb.onSquareVideoThumbnailsChange),
            "square thumbnail cover aspect ratio"
        ),

        // ── Downloads, Local Music, Sources, Streaming, Integrations ──
        Candidate(
            SettingsSearchHit.MenuHit("val_dl_quality", "Download quality", s.downloadQuality.displayName, "Downloads", SettingsDestination.DOWNLOADS, Icons.Rounded.Download),
            "hi-res lossless high bitrate quality"
        ),
        Candidate(
            SettingsSearchHit.ToggleHit("tog_dl_wifi", "Download over Wi-Fi only", "Pause downloads while on mobile data", "Downloads", SettingsDestination.DOWNLOADS, Icons.Rounded.Wifi, s.downloadOverWifiOnly, onToggle = cb.onDownloadOverWifiOnlyChange),
            "wifi mobile data downloads"
        ),
        Candidate(
            SettingsSearchHit.ToggleHit("tog_dl_playlists", "Keep playlists updated", "Auto-download newly added playlist songs", "Downloads", SettingsDestination.DOWNLOADS, Icons.Rounded.Sync, s.keepPlaylistsUpdated, onToggle = cb.onKeepPlaylistsUpdatedChange),
            "auto download playlist"
        ),
        Candidate(
            SettingsSearchHit.ToggleHit("tog_dl_liked", "Download liked songs", "Auto-save liked songs offline", "Downloads", SettingsDestination.DOWNLOADS, Icons.Rounded.Favorite, s.downloadLikedSongs, onToggle = cb.onDownloadLikedSongsChange),
            "offline likes"
        ),
        Candidate(
            SettingsSearchHit.ToggleHit("tog_filter_non_music", "Filter non-music audio", "Hide voice notes, ringtones & short clips under 30s", "Local music", SettingsDestination.LOCAL_MUSIC, Icons.Rounded.FilterList, s.filterNonMusicAudio, onToggle = cb.onFilterNonMusicAudioChange),
            "wav recordings ringtones alarms filter"
        ),
        Candidate(
            SettingsSearchHit.ToggleHit("tog_default_addon_search", "Default to Addon Search", "Open Search directly on the Addons tab", "Sources & Addons", SettingsDestination.ADDONS, Icons.Rounded.Search, s.defaultToAddonSearch, onToggle = cb.onDefaultToAddonSearchChange),
            "search addons default tab"
        ),
        Candidate(
            SettingsSearchHit.ToggleHit("tog_direct_addon_stream", "Direct stream from addons", "Load Hi-Res addon stream first instead of YT Music", "Sources & Addons", SettingsDestination.ADDONS, Icons.Rounded.Extension, hasAddons && s.directStreamFromAddons, enabled = hasAddons, onToggle = cb.onDirectStreamFromAddonsChange),
            "hi-res addon priority streaming"
        ),
        Candidate(
            SettingsSearchHit.ToggleHit("tog_tg_enabled", "Telegram Streaming", "Stream music from Telegram channels via TDLib", "Streaming", SettingsDestination.STREAMING, Icons.Rounded.CloudQueue, s.telegramEnabled, onToggle = cb.onTelegramEnabledChange),
            "telegram tdlib channels"
        ),
        Candidate(
            SettingsSearchHit.ToggleHit("tog_discord_rpc", "Discord Rich Presence", "Display current track on your Discord status", "Profile & Integrations", SettingsDestination.DISCORD_RPC, DiscordMarkIcon, s.discordRpcEnabled, onToggle = cb.onDiscordRpcEnabledChange),
            "discord listening status rpc"
        ),
        Candidate(
            SettingsSearchHit.ToggleHit("tog_lastfm_scrobble", "Last.fm Scrobbling", "Scrobble listens to your Last.fm profile", "Profile & Integrations", SettingsDestination.LASTFM, Icons.Rounded.History, s.lastfmEnabled, onToggle = cb.onLastfmEnabledChange),
            "lastfm scrobble tracks"
        ),
        Candidate(
            SettingsSearchHit.MenuHit("act_backup_csv", "Back up to CSV", "Export settings, playlists, likes & addons with toggles", "Backup & Restore", SettingsDestination.BACKUP_RESTORE, Icons.Rounded.Backup),
            "export csv save data"
        ),
        Candidate(
            SettingsSearchHit.MenuHit("act_restore_csv", "Restore from CSV", "Import a Nivak CSV backup or playlist CSV", "Backup & Restore", SettingsDestination.BACKUP_RESTORE, Icons.Rounded.Restore),
            "import csv restore data"
        )
    )
}
