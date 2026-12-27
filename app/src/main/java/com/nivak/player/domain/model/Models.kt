package com.nivak.player.domain.model

data class Song(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val albumArtist: String,
    val albumId: Long,
    val genre: String,
    val year: Int,
    val trackNumber: Int,
    val durationMs: Long,
    val contentUri: String,
    val artworkUri: String?,
    val filePath: String,
    val folderPath: String,
    val folderName: String,
    val fileSizeBytes: Long,
    val dateAddedSec: Long,
    val codec: String,
    val bitrateKbps: Int,
    val sampleRateHz: Int,
    val bitDepth: Int,
    val isLossless: Boolean,
    val isLiked: Boolean = false,
    val isPinned: Boolean = false,
    val pinOrder: Int = 0,
    val playCount: Int = 0,
    val lastPlayedAt: Long = 0L,
    val embeddedLyrics: String? = null,
    val customLrcUri: String? = null,
    val isrc: String? = null
) {
    val qualityInfo: AudioQualityInfo
        get() = AudioQualityMapper.map(
            codec = codec,
            bitrateKbps = bitrateKbps,
            sampleRateHz = sampleRateHz,
            bitDepth = bitDepth
        )
}

data class Album(
    val key: String,
    val title: String,
    val artist: String,
    val artworkUri: String?,
    val songCount: Int,
    val totalDurationMs: Long,
    val year: Int,
    val totalPlays: Int,
    val latestAddedSec: Long
)

data class Artist(
    val name: String,
    val songCount: Int,
    val albumCount: Int,
    val artworkUri: String?,
    val totalPlays: Int,
    val latestAddedSec: Long
)

data class FolderItem(
    val path: String,
    val name: String,
    val songCount: Int,
    val totalPlays: Int,
    val artworkUri: String?,
    val isExcluded: Boolean = false
)

enum class AutoPlaylistType {
    LIKED,
    FAVORITES
}

data class Playlist(
    val id: Long,
    val name: String,
    val coverUri: String?,
    val createdAt: Long,
    val songCount: Int = 0,
    val totalPlays: Int = 0,
    val autoType: AutoPlaylistType? = null,
    val fallbackArtworkUri: String? = null
)

data class Mix(
    val id: String,
    val title: String,
    val subtitle: String,
    val artworkUri: String?,
    val songIds: List<Long>,
    val accentHex: Long
)

enum class LyricAlignment {
    LEFT,
    CENTER,
    RIGHT
}

data class LyricWord(
    val startMs: Long,
    val endMs: Long,
    val text: String,
    val isPart: Boolean = false,
    val romanizedText: String? = null
)

data class LyricLine(
    val timestampMs: Long,
    val text: String,
    val words: List<LyricWord> = emptyList(),
    val syllables: List<LyricWord> = emptyList(),
    val isGap: Boolean = false,
    val sungUntilMs: Long? = null,
    val agentId: String? = null,
    val agentType: String? = null,
    val alignment: LyricAlignment = LyricAlignment.LEFT,
    val backgroundWords: List<LyricWord> = emptyList(),
    val backgroundText: String? = null,
    val translation: String? = null,
    val backgroundTranslation: String? = null,
    val isParagraphStart: Boolean = false
) {
    val hasWordSync: Boolean get() = words.isNotEmpty()
    val hasBackgroundVocals: Boolean get() = backgroundWords.isNotEmpty() || !backgroundText.isNullOrBlank()
}

data class LyricsData(
    val syncedLines: List<LyricLine> = emptyList(),
    val plainText: String? = null,
    val source: LyricsSource = LyricsSource.NONE,
    val providerName: String? = null,
    val isLoading: Boolean = false,
    val songwriters: String? = null
) {
    val isSynced: Boolean get() = syncedLines.isNotEmpty()
    val hasWordSync: Boolean get() = syncedLines.any { it.hasWordSync }
    val hasRichTtml: Boolean
        get() = syncedLines.any {
            it.hasWordSync || it.hasBackgroundVocals || it.agentId != null || !it.translation.isNullOrBlank()
        }
    val hasLyrics: Boolean get() = syncedLines.isNotEmpty() || !plainText.isNullOrBlank()
}

enum class LyricsSource {
    NONE,
    EMBEDDED,
    SIDECAR_LRC,
    IMPORTED_LRC,
    IMPORTED_TTML,
    LRCLIB_SYNCED,
    LRCLIB_PLAIN,
    BETTER_LYRICS,
    LYRICS_PLUS,
    LRC_RED,
    PORTATO,
    BINI_LYRICS,
    UNISON,
    SIMP_MUSIC,
    KUGOU,
    MEGALOBIZ,
    GENIUS
}
