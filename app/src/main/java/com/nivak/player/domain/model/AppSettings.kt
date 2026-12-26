package com.nivak.player.domain.model

enum class AppThemeMode {
    DARK,
    LIGHT,
    SYSTEM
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
    STANDARD("Standard", "Minimal rounded track with seek thumb"),
    LINEAR("Linear", "Sleek hairline bar that expands on drag"),
    WAVY("Wavy", "Animated squiggly wave synced to playback"),
    WAVEFORM("Waveform", "Vertical audio waveform bars"),
    EQ_SLIDER("Equalizer", "Glowing seek line topped with live spectrum bars"),
    HEARTBEAT("Heartbeat", "Sweeping ECG pulse monitor line"),
    OSCILLOSCOPE("Oscilloscope", "Dynamic live audio seismograph waveform")
}

enum class LyricsStyleMode(val displayName: String, val subtitle: String) {
    MINIMAL("Minimal", "Clean left-aligned word-by-word sweep"),
    CHASE("Chase", "Glowing horizontal timeline with node dots"),
    BUBBLE("Bubble", "Kinetic poster words over rotating disc"),
    CENTERED("Centered", "Centered staggered word-pop motion"),
    TIMELINE("Timeline", "Vertical rail with timestamp markers");

    companion object {
        fun fromStored(value: String?): LyricsStyleMode {
            if (value == null) return MINIMAL
            return when {
                value.equals("KINETIC", ignoreCase = true) -> CENTERED
                value.equals("CLASSIC", ignoreCase = true) -> MINIMAL
                value.equals("NIVAK_STYLE", ignoreCase = true) -> MINIMAL
                value.equals("DYNAMIC", ignoreCase = true) -> MINIMAL
                else -> runCatching { valueOf(value) }.getOrDefault(MINIMAL)
            }
        }
    }
}

enum class MusicChangeTransition(val displayName: String) {
    SHATTER("Shatter"),
    COLOR_LOOSE("Color Loose"),
    SLIDE("Slide Next (Classic)");

    companion object {
        fun fromStored(value: String?): MusicChangeTransition {
            if (value == null) return SHATTER
            return runCatching { valueOf(value) }.getOrDefault(SHATTER)
        }
    }
}

enum class LyricsProvider(val displayName: String, val tag: String) {
    BETTER_LYRICS("BetterLyrics", "Word Sync • TTML"),
    LYRICS_PLUS("LyricsPlus", "Syllable Sync • 6 Mirrors"),
    LRC_RED("LrcRed", "TTML • High Accuracy"),
    BETTER_LYRICS_PORTATO("BetterLyrics Portato", "QQ Karaoke Word Sync"),
    LRCLIB("LRCLIB", "Community Synced & Plain");

    companion object {
        val defaultOrder: List<LyricsProvider> = listOf(
            BETTER_LYRICS,
            LYRICS_PLUS,
            LRC_RED,
            BETTER_LYRICS_PORTATO,
            LRCLIB
        )

        val defaultEnabled: Set<String> = defaultOrder.map { it.name }.toSet()
    }
}

enum class AutoMixStyle(val displayName: String, val description: String, val defaultSeconds: Int) {
    SMOOTH_BLEND("Smooth Blend", "Equal-power S-curve crossfade", 6),
    CLUB_SWEEP("Club Sweep", "Extended seamless DJ transition", 9),
    QUICK_CUT("Quick Cut", "Tight, punchy track changeover", 3)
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
    val colorProfile: ColorProfile = ColorProfile.CHROME,
    val playerTheme: PlayerThemeStyle = PlayerThemeStyle.IMMERSIVE,
    val lyricsStyle: LyricsStyleMode = LyricsStyleMode.MINIMAL,
    val lyricsBackgroundMode: LyricsBackgroundMode = LyricsBackgroundMode.ANIMATED_GRADIENT,
    val progressBarStyle: ProgressBarStyle = ProgressBarStyle.WAVY,
    val musicChangeTransition: MusicChangeTransition = MusicChangeTransition.SHATTER,
    val animatedArtworkEnabled: Boolean = true,
    val animatedArtistCanvasEnabled: Boolean = true,
    val animatedArtworkOnMobileData: Boolean = false,
    val spotifyCanvasDisabled: Boolean = true,
    val spotifyCanvasPrioritize: Boolean = false,
    val spotifyCanvasAutoHideControls: Boolean = true,
    val dynamicColor: Boolean = false,
    val reducedEffects: Boolean = false,
    val linearProgressBar: Boolean = false,
    val liveBackground: Boolean = true,
    val blurUnfocusedLyrics: Boolean = true,
    val prioritizeWordSync: Boolean = true,
    val enabledLyricsProviders: Set<String> = LyricsProvider.defaultEnabled,
    val lyricsProviderOrder: List<String> = LyricsProvider.defaultOrder.map { it.name },
    val lyricsOffsetMs: Int = 0,
    val gaplessPlayback: Boolean = true,
    val autoMixEnabled: Boolean = false,
    val autoMixStyle: AutoMixStyle = AutoMixStyle.SMOOTH_BLEND,
    val crossfadeSeconds: Int = 0,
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
    val addonTrackLengthToleranceSec: Int = 5,
    val builtInYtMusicEnabled: Boolean = true,
    val showSpeedDial: Boolean = true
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
