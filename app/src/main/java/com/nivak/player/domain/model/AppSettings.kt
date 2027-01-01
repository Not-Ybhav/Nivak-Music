package com.nivak.player.domain.model

enum class AppThemeMode {
    DARK,
    LIGHT;

    companion object {
        fun fromStored(value: String?): AppThemeMode = when {
            value.equals("LIGHT", ignoreCase = true) -> LIGHT
            else -> DARK
        }
    }
}

enum class SettingsLayoutMode(val displayName: String) {
    LIST("List"),
    BENTO("Boxy Grid")
}

enum class LockScreenCanvasPriority(val displayName: String) {
    APPLE_MUSIC("Apple Music"),
    SPOTIFY("Spotify")
}

enum class LockScreenClockColor(val displayName: String) {
    WHITE("White"),
    FROSTED_GLASS("Frosted Glass"),
    DYNAMIC("Dynamic")
}

enum class LockScreenClockFont(val displayName: String) {
    CLASSIC("Classic"),
    SERIF("Serif"),
    TALL("Tall"),
    MONO("Mono"),
    PIXEL("Pixel"),
    FUNKY("Funky")
}

enum class LockScreenCanvasStyle(val displayName: String) {
    IMMERSIVE("Immersive"),
    CIRCULAR("Circular"),
    PILL("Pill"),
    BOX("Box")
}

enum class LockScreenBackgroundStyle(val displayName: String) {
    AUTO_BLUR("Blurred Art"),
    ANIMATED_GRADIENT("Animated Gradient"),
    PURE_BLACK("Pure Dark")
}

enum class LockScreenCardStyle(val displayName: String) {
    FROSTED("Frosted Glass"),
    TINTED("Song Tint"),
    DARK("Dark Glass")
}

enum class QuickPicksDisplayMode(val displayName: String, val subtitle: String) {
    CAROUSEL("Carousel", "Swipeable rich hero artwork cards"),
    CARD("Card", "Compact horizontal deck cards"),
    LIST("List", "Classic stacked song rows")
}

enum class HomeBackgroundStyle(val displayName: String, val subtitle: String) {
    OFF("None", "Clean flat theme surface"),
    TONAL("Tonal glow", "Warm top ambient wash tinted by active song"),
    CIRCLES("Circles", "Floating soft bokeh spheres with parallax"),
    RINGS("Rings", "Concentric harmonic orbits with parallax"),
    MESH("Mesh", "Flowing multi-point dynamic color mesh"),
    GRID("Grid", "Outward-rippling animated dot wave matrix"),
    PARTICLES("Particles", "Drifting stardust & dynamic ambient glow"),
    SNOW("Snow", "Soft layered drifting snowfall"),
    SPACE("Space", "Hyperspace starfield with occasional meteors"),
    LAVA("Lava Lamp", "Slow organic floating lava blobs"),
    AURORA_FIELD("Aurora Field", "Flowing northern lights bands"),
    PIXEL_SNOW("Pixel Snow", "Retro pixel-snapped drifting snow"),
    AURORA_SNOW("Aurora + Snow", "Northern lights blended with snowfall"),
    SIGNAL_FLOW("Signal Flow", "Rhythmic sine-wave dot streams"),
    DOT_GRID("Dot Grid", "Architectural breathing dot matrix")
}

enum class TransitionMode(val displayName: String, val subtitle: String) {
    OFF("Off", "Instant track-to-track switch"),
    CROSSFADE("Crossfade", "Equal-power fixed overlap blend"),
    AUTOMIX("Automix", "Dynamic dual-player beat & vocal mix"),
    CROSSMIX("Crossmix", "Phrase- and tempo-aware smart audio mix")
}

enum class CrossmixLength(val displayName: String, val seconds: Int) {
    SHORT("Short", 4),
    MEDIUM("Medium", 8),
    LONG("Long", 14),
    EXTENDED("Extended", 20)
}

enum class CrossmixTempoMatch(val displayName: String) {
    OFF("Off"),
    GENTLE("Gentle"),
    FULL("Full")
}

enum class CrossmixStyleCategory(val displayName: String) {
    EVERYDAY("Everyday"),
    LIFT("Energy lift"),
    FALL("Energy fall"),
    FLAVOUR("Flavour")
}

enum class CrossmixStyle(
    val displayName: String,
    val description: String,
    val category: CrossmixStyleCategory? = null
) {
    AUTO("Auto (Let Nivak choose)", "Let Nivak pick the one that fits each pair", null),

    // Everyday
    SILK_BLEND("Silk blend", "Smooth vocal-aware cross-sweep", CrossmixStyleCategory.EVERYDAY),
    BASS_SWAP("Bass swap", "Tight low-end handoff on the bar", CrossmixStyleCategory.EVERYDAY),
    FILTER_SWEEP("Filter sweep", "Warm resonant low-pass hand-over", CrossmixStyleCategory.EVERYDAY),
    ECHO_OUT("Echo out", "Spacious delay tail fade-out", CrossmixStyleCategory.EVERYDAY),
    VOCAL_HANDOFF("Vocal hand-off", "Keeps lead vocals clear between phrases", CrossmixStyleCategory.EVERYDAY),
    DROP_CUT("Drop cut", "Tight punchy bar-aligned switch", CrossmixStyleCategory.EVERYDAY),
    HARMONIC_GLIDE("Harmonic glide", "Matched tonal blend across keys", CrossmixStyleCategory.EVERYDAY),
    FAR_AWAY("Fade to far", "Softening distance fade", CrossmixStyleCategory.EVERYDAY),
    DAMPEN("Dampen", "Subtle high-shelf warmth fade", CrossmixStyleCategory.EVERYDAY),

    // Energy lift
    HIGH_PASS_LIFT("High-pass lift", "Rising high-pass sweep into peak", CrossmixStyleCategory.LIFT),
    BACKSPIN("Backspin", "Punchy deck rewind drop-in", CrossmixStyleCategory.LIFT),
    LOOP_ROLL("Loop roll", "Tightening beat loop build", CrossmixStyleCategory.LIFT),
    RISER_BUILD("Riser build", "Climbing air sweep to next chorus", CrossmixStyleCategory.LIFT),
    THUNDER_DROP("Thunder drop", "Sudden impact into full beat", CrossmixStyleCategory.LIFT),

    // Energy fall
    TAPE_STOP("Tape stop", "Analog platter wind-down", CrossmixStyleCategory.FALL),
    POWER_DOWN("Power down", "Deep motor-off pitch fall", CrossmixStyleCategory.FALL),
    DOWNLIFTER("Downlifter", "Floating ambient descent", CrossmixStyleCategory.FALL),

    // Flavour
    DUB_THROW("Dub throw", "Saturated delay throw-out", CrossmixStyleCategory.FLAVOUR),
    REVERB_WASH("Reverb wash", "Lush lush hall tail transition", CrossmixStyleCategory.FLAVOUR),
    REWIND_WASH("Rewind wash", "Spinning reverse reverb tail", CrossmixStyleCategory.FLAVOUR),
    STUTTER_GATE("Stutter gate", "Syncopated rhythmic gate cut", CrossmixStyleCategory.FLAVOUR),
    PHASER_GLIDE("Phaser glide", "Sweeping modulated stereo blend", CrossmixStyleCategory.FLAVOUR),
    LOFI_MELT("Lo-fi melt", "Warm bandwidth-limited vintage fade", CrossmixStyleCategory.FLAVOUR),
    SPATIAL_ORBIT("Spatial orbit", "Panning circular stereo motion", CrossmixStyleCategory.FLAVOUR),
    DOPPLER_PASS("Doppler pass", "Fast stereo fly-by sweep", CrossmixStyleCategory.FLAVOUR),
    GATE_FADE("Gate fade", "Pulsing rhythmic volume gate", CrossmixStyleCategory.FLAVOUR),
    BREAKDOWN_BRIDGE("Breakdown bridge", "Stripped-back ambient bridge", CrossmixStyleCategory.FLAVOUR);

    companion object {
        fun fromStored(value: String?): CrossmixStyle = when {
            value == null -> AUTO
            value.equals("EVERYDAY", ignoreCase = true) -> AUTO
            value.equals("LIFT", ignoreCase = true) -> HIGH_PASS_LIFT
            value.equals("FALL", ignoreCase = true) -> DOWNLIFTER
            value.equals("FLAVOUR", ignoreCase = true) -> BASS_SWAP
            else -> runCatching { valueOf(value) }.getOrDefault(AUTO)
        }
    }
}

enum class ColorProfile(val displayName: String, val primaryHex: Long, val accentHex: Long, val surfaceHex: Long) {
    CHROME("Chrome", 0xFFE8EAEE, 0xFFF5F6F8, 0xFF111216),
    PLATINUM("Warm Stone", 0xFFB8AFA2, 0xFFF0EBE1, 0xFF141311),
    MIDNIGHT("Midnight", 0xFF818CF8, 0xFFC7D2FE, 0xFF101220),
    CRIMSON("Crimson", 0xFFFB7185, 0xFFFDA4AF, 0xFF1B0F13),
    EMERALD("Emerald", 0xFF34D399, 0xFFA7F3D0, 0xFF0E1814),
    AMBER("Amber", 0xFFFBBF24, 0xFFFDE68A, 0xFF1A140C);

    companion object {
        fun fromStored(value: String?): ColorProfile {
            if (value == null) return CHROME
            if (value.equals("OBSIDIAN", ignoreCase = true)) return CHROME
            return runCatching { valueOf(value) }.getOrDefault(CHROME)
        }
    }
}

enum class PlayerThemeStyle(val displayName: String, val subtitle: String) {
    IMMERSIVE("Immersive", "Edge-to-edge top art melting into gradient"),
    RETRO("Retro", "Matte vinyl disc & dual-rail tick scrubber"),
    SUPERNOVA("Supernova", "Glass ring art with circular progress arc"),
    FLAT("Flat", "Minimal vinyl wave & rotating squiggly play"),
    HEADS_UP("Heads Up", "Oversized CD arch & dotted vertical waveform"),
    CASSETTE("Cassette", "Translucent holographic disc shell & shutter art"),
    OLD_SKOOL("Old Skool", "Classic brushed turntable with S-curve tonearm"),
    SUPER_MINIMAL("Super Minimal", "Pure monochrome square art & crisp bars"),
    VINYL_STUDIO("Vinyl Studio", "Spinning vinyl disc with warm aura"),
    MINIMAL_OLED("Minimal OLED", "Ultra-clean distraction-free view");

    companion object {
        fun fromStored(value: String?): PlayerThemeStyle {
            if (value == null) return IMMERSIVE
            if (value.equals("FULL_BLEED", ignoreCase = true) ||
                value.equals("AURORA_GLASS", ignoreCase = true)
            ) return IMMERSIVE
            return runCatching { valueOf(value) }.getOrDefault(IMMERSIVE)
        }
    }
}

enum class LyricsBackgroundMode(val displayName: String, val subtitle: String) {
    ANIMATED_GRADIENT("Animated Gradient", "Flowing colors blended from artwork"),
    GRADIENT("Gradient", "Static harmonious gradient from artwork"),
    SOLID_COLOR("Solid Color", "Single adaptive color from thumbnail"),
    PURE_BLACK("Pure Black", "True AMOLED distraction-free black")
}

enum class ProgressBarStyle(val displayName: String, val subtitle: String) {
    STARDUST("Stardust", "Glowing capsule bar with drifting stardust particles"),
    STANDARD("Standard", "Minimal rounded track with seek thumb"),
    LINEAR("Linear", "Sleek hairline bar that expands on drag"),
    WAVY("Wavy", "Animated squiggly wave synced to playback"),
    WAVEFORM("Waveform", "Vertical audio waveform bars"),
    EQ_SLIDER("Equalizer", "Glowing seek line topped with live spectrum bars"),
    HEARTBEAT("Heartbeat", "Sweeping ECG pulse monitor line"),
    OSCILLOSCOPE("Oscilloscope", "Dynamic live audio seismograph waveform")
}

enum class LyricsStyleMode(val displayName: String, val subtitle: String) {
    APPLE_MUSIC("Apple Music", "Synced syllable sweep, multi-singer & spring motion"),
    MINIMAL("Minimal", "Clean left-aligned word-by-word sweep"),
    CHASE("Chase", "Glowing horizontal timeline with node dots"),
    BUBBLE("Bubble", "Kinetic poster words over rotating disc"),
    CENTERED("Centered", "Centered staggered word-pop motion"),
    TIMELINE("Timeline", "Vertical rail with timestamp markers");

    companion object {
        fun fromStored(value: String?): LyricsStyleMode {
            if (value == null) return APPLE_MUSIC
            return when {
                value.equals("KINETIC", ignoreCase = true) -> CENTERED
                value.equals("CLASSIC", ignoreCase = true) -> MINIMAL
                value.equals("NIVAK_STYLE", ignoreCase = true) -> MINIMAL
                value.equals("DYNAMIC", ignoreCase = true) -> MINIMAL
                else -> runCatching { valueOf(value) }.getOrDefault(APPLE_MUSIC)
            }
        }
    }
}

enum class MusicChangeTransition(val displayName: String) {
    SHATTER("Shatter"),
    COLOR_LOOSE("Color Loose"),
    APPLE_MUSIC_BLEND("Apple Music Blend"),
    SLIDE("Slide Next (Classic)");

    companion object {
        fun fromStored(value: String?): MusicChangeTransition {
            if (value == null) return SHATTER
            return runCatching { valueOf(value) }.getOrDefault(SHATTER)
        }
    }
}

enum class LyricsProvider(val displayName: String, val tag: String) {
    BETTER_LYRICS("BetterLyrics", "Word Sync • TTML + KuGou"),
    UNISON("Unison", "TTML & Curated • VideoId + Meta"),
    BINI_LYRICS("BiniLyrics", "Word Sync • TTML"),
    LYRICS_PLUS("LyricsPlus", "TTML + Word Sync • 5 Mirrors"),
    LRC_RED("lrc.red", "ISRC & Search • TTML"),
    SIMP_MUSIC("SimpMusic", "YT Music Matched Sync"),
    KUGOU("KuGou", "Synced LRC • Asian & Global"),
    MEGALOBIZ("Megalobiz", "Community Synced LRC"),
    BETTER_LYRICS_PORTATO("Portato", "QQ Karaoke Word Sync"),
    LRCLIB("LRCLIB", "Community Synced & Plain"),
    GENIUS("Genius", "Lyrics Search • Plain Text");

    companion object {
        val defaultOrder: List<LyricsProvider> = listOf(
            BETTER_LYRICS,
            UNISON,
            BINI_LYRICS,
            LYRICS_PLUS,
            LRC_RED,
            SIMP_MUSIC,
            KUGOU,
            MEGALOBIZ,
            BETTER_LYRICS_PORTATO,
            LRCLIB,
            GENIUS
        )

        val defaultEnabled: Set<String> = defaultOrder.map { it.name }.toSet()

        val newInV2: Set<String> = setOf(
            UNISON.name,
            BINI_LYRICS.name,
            SIMP_MUSIC.name,
            KUGOU.name,
            MEGALOBIZ.name,
            GENIUS.name
        )
    }
}

enum class AutoMixStyle(val displayName: String, val description: String, val defaultSeconds: Int) {
    QUICK_CUT("Quick Cut", "Tight, punchy track changeover", 3),
    SMOOTH_BLEND("Smooth Blend", "Equal-power S-curve crossfade", 6),
    CLUB_SWEEP("Club Sweep", "Extended seamless DJ transition", 9)
}

enum class OutputPrecisionMode(val displayName: String) {
    PCM_16("16-bit PCM"),
    FLOAT_32("32-bit float")
}

enum class AudioPassMode(val minSdk: Int) {
    SONG_RATE(34),
    BIT_PERFECT(34),
    DIRECT_USB(24),
    EXCLUSIVE_USB(27),
    EXCLUSIVE_DAC(27);

    val exclusive: Boolean get() = this != SONG_RATE

    companion object {
        val Default: AudioPassMode
            get() = if (android.os.Build.VERSION.SDK_INT >= 34) SONG_RATE else DIRECT_USB
    }
}

enum class AutoMixPerformanceMode(
    val displayName: String,
    val description: String,
    val threads: Int
) {
    EFFICIENT("Efficient", "1 thread • lowest heat and battery use • analysis may take longer", 1),
    BALANCED("Balanced", "2 threads • recommended balance of speed, heat and battery", 2),
    PERFORMANCE("Performance", "4 threads • fastest analysis • higher heat and battery use", 4)
}

enum class DownloadQualityOption(val displayName: String, val subtitle: String) {
    LOSSLESS("Lossless", "FLAC / Hi-Res studio quality when available"),
    HIGH("High", "Up to 320 kbps AAC / Opus"),
    NORMAL("Normal", "Up to 128 kbps • saves mobile storage")
}

enum class HomeSectionItem(val id: String, val title: String) {
    TOP_PICKS("TOP_PICKS", "Top Picks"),
    RECENTS("RECENTS", "Recents"),
    FIND_YOUR_MOOD("FIND_YOUR_MOOD", "Find Your Mood"),
    ALBUMS_SINGLES("ALBUMS_SINGLES", "Albums & singles"),
    SONG_MIXES("SONG_MIXES", "Song mixes"),
    LISTEN_AGAIN("LISTEN_AGAIN", "Listen again"),
    COVERS_REMIXES("COVERS_REMIXES", "Covers and remixes");

    companion object {
        val defaultOrderIds: List<String> = entries.map { it.id }

        fun fromId(id: String): HomeSectionItem? = entries.firstOrNull { it.id == id }
    }
}

enum class LibraryFilter {
    PLAYLISTS,
    ALBUMS,
    ARTISTS,
    FOLDERS
}

enum class LibrarySort {
    RECENT,
    ALPHABETICAL,
    MOST_PLAYED
}

enum class RepeatModeState {
    OFF,
    ONE,
    ALL
}

data class AppSettings(
    val onboardingCompleted: Boolean = false,
    val userName: String = "",
    val themeMode: AppThemeMode = AppThemeMode.DARK,
    val pureBlackDark: Boolean = false,
    val dynamicSongTheme: Boolean = true,
    val colorProfile: ColorProfile = ColorProfile.CHROME,
    val settingsLayoutMode: SettingsLayoutMode = SettingsLayoutMode.BENTO,
    val quickPicksDisplayMode: QuickPicksDisplayMode = QuickPicksDisplayMode.CAROUSEL,
    val richCarouselCards: Boolean = true,
    val homeBackgroundStyle: HomeBackgroundStyle = HomeBackgroundStyle.PARTICLES,
    val homeBackgroundBrightness: Float = 0.55f,
    val randomBackgroundOnStartup: Boolean = false,
    val homeBackgroundParallaxEnabled: Boolean = true,
    val customBackgroundImageUri: String = "",
    val customBackgroundBlurLevel: Float = 40f,
    val colorFromCustomBg: Boolean = false,
    val blurNavBar: Boolean = true,
    val blurRadiusDp: Float = 16f,
    val transitionBlur: Boolean = true,
    val playerTheme: PlayerThemeStyle = PlayerThemeStyle.IMMERSIVE,
    val lyricsStyle: LyricsStyleMode = LyricsStyleMode.APPLE_MUSIC,
    val lyricsBackgroundMode: LyricsBackgroundMode = LyricsBackgroundMode.ANIMATED_GRADIENT,
    val progressBarStyle: ProgressBarStyle = ProgressBarStyle.WAVY,
    val musicChangeTransition: MusicChangeTransition = MusicChangeTransition.SHATTER,
    val animatedArtworkEnabled: Boolean = true,
    val animatedArtistCanvasEnabled: Boolean = true,
    val animatedArtworkOnMobileData: Boolean = false,
    val spotifyCanvasDisabled: Boolean = true,
    val spotifyCanvasPrioritize: Boolean = false,
    val spotifyCanvasAutoHideControls: Boolean = true,
    val lyricsShareShowLogo: Boolean = true,
    val dynamicColor: Boolean = true,
    val reducedEffects: Boolean = false,
    val linearProgressBar: Boolean = false,
    val liveBackground: Boolean = true,
    val blurUnfocusedLyrics: Boolean = true,
    val prioritizeWordSync: Boolean = true,
    val enabledLyricsProviders: Set<String> = LyricsProvider.defaultEnabled,
    val lyricsProviderOrder: List<String> = LyricsProvider.defaultOrder.map { it.name },
    val lyricsOffsetMs: Int = 0,
    val gaplessPlayback: Boolean = true,
    val transitionMode: TransitionMode = TransitionMode.OFF,
    val autoMixEnabled: Boolean = false,
    val autoMixStyle: AutoMixStyle = AutoMixStyle.SMOOTH_BLEND,
    val crossfadeSeconds: Int = 0,
    val crossmixLength: CrossmixLength = CrossmixLength.MEDIUM,
    val crossmixStyle: CrossmixStyle = CrossmixStyle.AUTO,
    val crossmixTempoMatch: CrossmixTempoMatch = CrossmixTempoMatch.FULL,
    val crossmixStunts: Boolean = true,
    val crossmixAlwaysMix: Boolean = false,
    val equalizerEnabled: Boolean = false,
    val equalizerPresetIndex: Int = 0,
    val equalizerBandLevelsMb: List<Int> = emptyList(),
    val bassBoostStrength: Int = 0,
    val virtualizerStrength: Int = 0,
    val lrclibEnabled: Boolean = true,
    val wordSyncedLyrics: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val forceMaxRefreshRate: Boolean = false,
    val defaultLibraryTab: LibraryFilter = LibraryFilter.PLAYLISTS,
    val excludedFolders: Set<String> = emptySet(),
    val telegramEnabled: Boolean = false,
    val telegramApiId: String = "",
    val telegramApiHash: String = "",
    val telegramPhoneNumber: String = "",
    val telegramChannelIds: String = "",
    val telegramBotToken: String = "",
    val telegramPreferLossless: Boolean = true,
    val telegramDetectFakeLossless: Boolean = true,
    val addonDownloadDirUri: String = "",
    val addonDownloadDirLabel: String = "",
    val defaultToAddonSearch: Boolean = false,
    val directStreamFromAddons: Boolean = false,
    val addonTrackLengthToleranceSec: Int = 5,
    val builtInYtMusicEnabled: Boolean = true,
    val hideVideoSongs: Boolean = false,
    val showSpeedDial: Boolean = true,
    val hideStatusBar: Boolean = false,
    // Audio & Playback engine preferences (BitChord parity + Audio Lab / Audio Pass)
    val audioLabStateJson: String = "",
    val outputPrecisionMode: OutputPrecisionMode = OutputPrecisionMode.PCM_16,
    val preferUsbDac: Boolean = true,
    val bitPerfectOutput: Boolean = false,
    val hiFiResampler: Boolean = false,
    val audioPassEnabled: Boolean = false,
    val audioPassMode: AudioPassMode = AudioPassMode.Default,
    val audioPassFixedVolume: Boolean = false,
    val audioPassRestoreJson: String = "",
    val memoryCacheEnabled: Boolean = false,
    val loudnessNormalization: Boolean = false,
    val loudnessDisableOnSpeaker: Boolean = true,
    val autoMixMixAlbumTracks: Boolean = true,
    val autoMixArtTransition: Boolean = true,
    val autoMixMiniPlayerArtTransition: Boolean = true,
    val autoMixPerformanceMode: AutoMixPerformanceMode = AutoMixPerformanceMode.BALANCED,
    val skipSilence: Boolean = false,
    val smartTrackBuffering: Boolean = false,
    val fadeOutBeforePausing: Boolean = true,
    val autoPlayOnBluetoothConnection: Boolean = false,
    val allowPlaybackDuringCall: Boolean = false,
    val persistentPlayback: Boolean = false,
    val spatialAudioEnabled: Boolean = false,
    // Downloads settings
    val downloadQuality: DownloadQualityOption = DownloadQualityOption.LOSSLESS,
    val downloadOverWifiOnly: Boolean = false,
    val keepPlaylistsUpdated: Boolean = false,
    val downloadLikedSongs: Boolean = false,
    // Local music settings
    val localMusicFolders: Set<String> = emptySet(),
    val filterNonMusicAudio: Boolean = true,
    // Content Preferences & Home Customization
    val homeSectionOrder: List<String> = HomeSectionItem.defaultOrderIds,
    val hiddenHomeSections: Set<String> = emptySet(),
    val replaceMusicVideosWithTracks: Boolean = true,
    val hideRecents: Boolean = false,
    val hideVideosFromHome: Boolean = false,
    val hideTopPicks: Boolean = false,
    val hideFindYourMood: Boolean = false,
    val hideCategoryChips: Boolean = false,
    val squareVideoThumbnails: Boolean = false,
    val podcastsEnabled: Boolean = false,
    // Last.fm Scrobbling
    val lastfmEnabled: Boolean = false,
    val lastfmUsername: String = "",
    val lastfmScrobbleEnabled: Boolean = true,
    val lastfmNowPlayingEnabled: Boolean = true,
    val lastfmPrimaryArtistOnly: Boolean = false,
    val scrobbleMinDurationSec: Int = 30,
    val scrobbleDelayPercent: Float = 0.5f,
    val scrobbleDelaySeconds: Int = 180,
    val lastfmEndpoint: String = "https://ws.audioscrobbler.com/2.0/",
    // Discord Rich Presence
    val discordRpcEnabled: Boolean = false,
    val discordUsername: String = "",
    val discordDisplayName: String = "",
    val discordAvatarUrl: String = "",
    val discordUseDetails: Boolean = true,
    val discordShowAudioQuality: Boolean = true,
    val discordAdvancedMode: Boolean = false,
    val discordStatus: String = "online",
    val discordActivityType: Int = 2,
    val discordActivityName: String = "Music",
    val discordButton1Text: String = "Listen on YouTube Music",
    val discordButton1Visible: Boolean = true,
    val discordButton2Text: String = "Visit Nivak",
    val discordButton2Visible: Boolean = true,
    // Listen Together
    val listenTogetherBluetoothOffsetMs: Int = 0,
    val listenTogetherLastRoomCode: String = "",
    val listenTogetherDisplayName: String = "",
    val listenTogetherAvatar: String = "",
    val listenTogetherCreateTimestamps: List<Long> = emptyList(),
    val listenTogetherCooldownUntilMs: Long = 0L,
    // Social Profile & Listening Stats
    val socialFriendId: String = "",
    val socialDisplayName: String = "",
    val socialAvatar: String = "",
    val socialStatusMode: String = "ONLINE",
    val memberSinceMs: Long = 0L,
    // App Logs (opt-in, auto-off after 24h)
    val appLogsEnabled: Boolean = false,
    val appLogsEnabledAtMs: Long = 0L,
    // Lock Screen Player
    val lockScreenPlayer: Boolean = false,
    val lockScreenWhenPaused: Boolean = false,
    val lockScreenLargeClock: Boolean = true,
    val lockScreenClockColor: LockScreenClockColor = LockScreenClockColor.FROSTED_GLASS,
    val lockScreenClockFont: LockScreenClockFont = LockScreenClockFont.CLASSIC,
    val lockScreenClockThin: Boolean = false,
    val lockScreenClockScaleX: Float = 1.0f,
    val lockScreenClockScaleY: Float = 1.0f,
    val lockScreenClockGlassOpacity: Float = 0.38f,
    val lockScreenAnimatedArtwork: Boolean = true,
    val lockScreenCanvasPriority: LockScreenCanvasPriority = LockScreenCanvasPriority.APPLE_MUSIC,
    val lockScreenCanvasStyle: LockScreenCanvasStyle = LockScreenCanvasStyle.IMMERSIVE,
    val lockScreenBackgroundStyle: LockScreenBackgroundStyle = LockScreenBackgroundStyle.AUTO_BLUR,
    val lockScreenCardStyle: LockScreenCardStyle = LockScreenCardStyle.FROSTED,
    val lockScreenTallArtwork: Boolean = true,
    val lockScreenQuickActions: Boolean = true,
    val lockScreenKeepAwake: Boolean = false,
    // Automatic YouTube Music Library Sync (ON by default)
    val syncWithYtMusic: Boolean = true
)

data class SleepTimerState(
    val isActive: Boolean = false,
    val isEndOfTrack: Boolean = false,
    val remainingMillis: Long = 0L,
    val totalMillis: Long = 0L
)

data class AudioPipelineTelemetry(
    val inputMimeType: String? = null,
    val inputSampleRateHz: Int = 0,
    val inputChannelCount: Int = 0,
    val inputBitDepth: Int = 0,
    val inputBitrateBps: Int = 0,
    val decoderName: String? = null,
    val sinkSampleRateHz: Int = 0,
    val sinkEncodingLabel: String? = null,
    val sinkChannelCount: Int = 0,
    val sinkOffload: Boolean = false,
    val sinkBufferSizeBytes: Int = 0,
    val audioSessionId: Int = 0
)

data class PlaybackPositionState(
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val positionUpdatedAtMs: Long = 0L
)

data class PlaybackUiState(
    val currentSong: Song? = null,
    val queue: List<Song> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val isUpgradingQuality: Boolean = false,
    val isAutoMixing: Boolean = false,
    val autoMixProgress: Float = 0f,
    val autoMixHint: String = "",
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val positionUpdatedAtMs: Long = 0L,
    val transitionDirection: Int = 1, // +1 next/auto, -1 previous
    val transitionNonce: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatModeState = RepeatModeState.OFF,
    val sleepTimer: SleepTimerState = SleepTimerState(),
    val audioPipeline: AudioPipelineTelemetry = AudioPipelineTelemetry(),
    val preferredOutputDeviceId: Int? = null,
    val bestPartPositionMs: Long? = null,
    val originalThumbnailSongIds: Set<Long> = emptySet(),
    val statusMessage: String? = null
)

data class SearchResult(
    val songs: List<Song> = emptyList(),
    val artists: List<Artist> = emptyList(),
    val albums: List<Album> = emptyList(),
    val playlists: List<Playlist> = emptyList()
) {
    val isEmpty: Boolean
        get() = songs.isEmpty() && artists.isEmpty() && albums.isEmpty() && playlists.isEmpty()
}

data class ScanProgress(
    val isScanning: Boolean = false,
    val scanned: Int = 0,
    val total: Int = 0
)

data class EqualizerInfo(
    val isAvailable: Boolean = false,
    val bandCount: Int = 0,
    val minLevelMb: Int = -1500,
    val maxLevelMb: Int = 1500,
    val centerFreqsHz: List<Int> = emptyList(),
    val presetNames: List<String> = emptyList(),
    val currentBandLevelsMb: List<Int> = emptyList()
)
