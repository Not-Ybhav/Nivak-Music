package com.nivak.player.data.backup

import android.content.Context
import android.net.Uri
import com.nivak.player.data.addons.AddonRepository
import com.nivak.player.data.addons.BitChordAddon
import com.nivak.player.data.local.dao.PlaylistDao
import com.nivak.player.data.local.dao.SongDao
import com.nivak.player.data.local.entity.ListeningStatsEntity
import com.nivak.player.data.local.entity.PlaylistEntity
import com.nivak.player.data.preferences.SettingsDataStore
import com.nivak.player.data.repository.ImportedPlaylistStore
import com.nivak.player.data.repository.LibraryPlayStat
import com.nivak.player.data.repository.OnlineLibraryStore
import com.nivak.player.data.stats.ListeningStatsRepository
import com.nivak.player.data.ytmusic.YtMusicItem
import com.nivak.player.data.ytmusic.YtMusicItemKind
import com.nivak.player.domain.search.FuzzySearchEngine
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * ArchiveTune-inspired CSV Backup & Restore engine.
 *
 * Exports a single RFC-4180 CSV containing user-toggled categories (App Settings, Playlists,
 * Liked Songs, Online Library & History, Sources & Addons) while strictly excluding private
 * login tokens/cookies. Supports both multi-section Nivak backups and generic playlist CSVs.
 */
enum class BackupCategory(
    val sectionTag: String,
    val title: String,
    val subtitle: String,
    val defaultSelected: Boolean = true
) {
    APP_SETTINGS(
        sectionTag = "SETTINGS",
        title = "App Settings",
        subtitle = "Theme, player, lyrics, playback, downloads & content preferences (excludes login tokens)"
    ),
    PLAYLISTS(
        sectionTag = "PLAYLISTS",
        title = "Playlists",
        subtitle = "Nivak playlists, track order & imported playlist tracks"
    ),
    LIKED_SONGS(
        sectionTag = "LIKED_SONGS",
        title = "Liked Songs",
        subtitle = "Offline and online liked tracks"
    ),
    ONLINE_LIBRARY(
        sectionTag = "ONLINE_LIBRARY",
        title = "Online Library & History",
        subtitle = "Subscribed artists, saved albums & playlist play stats"
    ),
    SOURCES_AND_ADDONS(
        sectionTag = "ADDONS",
        title = "Sources & Addons",
        subtitle = "BitChord addon URLs, quality tiers & source preferences"
    ),
    LISTENING_STATS(
        sectionTag = "LISTENING_STATS",
        title = "Listening Stats",
        subtitle = "Play time, top songs, artists & genres (locked to your 9-digit user ID)"
    )
}

data class BackupInspectionResult(
    val isValid: Boolean,
    val isStandalonePlaylistCsv: Boolean = false,
    val availableCategories: Set<BackupCategory> = emptySet(),
    val categoryCounts: Map<BackupCategory, Int> = emptyMap(),
    val exportedAtMs: Long = 0L,
    val backupOwnerId: String = "",
    val errorMessage: String? = null
)

data class BackupRestoreSummary(
    val restoredSettingsCount: Int = 0,
    val restoredPlaylistsCount: Int = 0,
    val restoredLikedCount: Int = 0,
    val restoredOnlineItemsCount: Int = 0,
    val restoredAddonsCount: Int = 0,
    val restoredStatsCount: Int = 0,
    val statsBlockedReason: String? = null
) {
    val totalRestored: Int
        get() = restoredSettingsCount + restoredPlaylistsCount + restoredLikedCount + restoredOnlineItemsCount + restoredAddonsCount + restoredStatsCount
}

@Singleton
class BackupAndRestoreRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsDataStore: SettingsDataStore,
    private val songDao: SongDao,
    private val playlistDao: PlaylistDao,
    private val importedPlaylistStore: ImportedPlaylistStore,
    private val onlineLibraryStore: OnlineLibraryStore,
    private val addonRepository: AddonRepository,
    private val listeningStatsRepository: ListeningStatsRepository
) {
    suspend fun createBackupToUri(
        uri: Uri,
        selectedCategories: Set<BackupCategory>,
        appVersionName: String = "1.0"
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val csv = buildBackupCsv(selectedCategories, appVersionName)
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(csv.toByteArray(Charsets.UTF_8))
                out.flush()
            } ?: error("Could not open destination file for writing.")
            csv.lineSequence().count()
        }
    }

    suspend fun buildBackupCsv(
        selectedCategories: Set<BackupCategory>,
        appVersionName: String = "1.0"
    ): String = withContext(Dispatchers.IO) {
        val ownerId = settingsDataStore.settings.first().socialFriendId.trim()
        val sb = StringBuilder()
        sb.append("#NIVAK_BACKUP_V1,exported_at=${System.currentTimeMillis()},app_version=$appVersionName,user_id=$ownerId\n")
        sb.append(encodeCsvRow(listOf("section", "key", "val1", "val2", "val3", "val4", "val5", "val6", "val7", "val8")))
        sb.append('\n')
        if (ownerId.isNotBlank()) {
            sb.append(encodeCsvRow(listOf("STATS_OWNER", ownerId)))
            sb.append('\n')
        }

        val includeSettings = BackupCategory.APP_SETTINGS in selectedCategories
        val includeAddons = BackupCategory.SOURCES_AND_ADDONS in selectedCategories
        if (includeSettings || includeAddons) {
            val entries = settingsDataStore.exportSafePreferences(includeAddonPrefs = includeAddons)
            for (e in entries) {
                val isAddon = e.key in ADDON_PREF_KEY_NAMES
                if (isAddon && !includeAddons) continue
                if (!isAddon && !includeSettings) continue
                sb.append(
                    encodeCsvRow(
                        listOf(
                            if (isAddon) "ADDON_PREF" else "SETTING",
                            e.key,
                            e.type,
                            e.value
                        )
                    )
                )
                sb.append('\n')
            }
        }

        if (includeAddons) {
            val addons = addonRepository.awaitLoaded()
            for (a in addons) {
                sb.append(
                    encodeCsvRow(
                        listOf(
                            "ADDON",
                            a.id,
                            a.name,
                            a.baseUrl,
                            a.enabled.toString(),
                            a.pickedQuality.orEmpty(),
                            a.allowDownloads.toString(),
                            a.checkValidLossless.toString(),
                            a.version
                        )
                    )
                )
                sb.append('\n')
            }
        }

        if (BackupCategory.PLAYLISTS in selectedCategories) {
            val localPlaylists = playlistDao.observePlaylistsWithCounts().first()
            for (pl in localPlaylists) {
                val key = "local_${pl.id}"
                sb.append(
                    encodeCsvRow(
                        listOf("PLAYLIST", key, pl.name, pl.coverUri.orEmpty(), pl.createdAt.toString(), "false")
                    )
                )
                sb.append('\n')
                val songs = playlistDao.observeSongsForPlaylist(pl.id).first()
                for (s in songs) {
                    val ytId = if (s.filePath.startsWith("ytmusic://")) s.filePath.removePrefix("ytmusic://") else ""
                    sb.append(
                        encodeCsvRow(
                            listOf(
                                "PLAYLIST_TRACK",
                                key,
                                ytId,
                                s.title,
                                s.artist,
                                s.album,
                                s.durationMs.toString(),
                                s.artworkUri.orEmpty(),
                                s.filePath
                            )
                        )
                    )
                    sb.append('\n')
                }
            }
            val imported = importedPlaylistStore.recordsFlow.value
            for (imp in imported) {
                val key = "imported_${imp.playlistId}"
                sb.append(
                    encodeCsvRow(
                        listOf("PLAYLIST", key, imp.name, imp.coverUri.orEmpty(), imp.createdAt.toString(), "true")
                    )
                )
                sb.append('\n')
                for (t in imp.tracks) {
                    sb.append(
                        encodeCsvRow(
                            listOf(
                                "PLAYLIST_TRACK",
                                key,
                                t.videoId,
                                t.title,
                                t.artist,
                                t.album,
                                t.durationMs.toString(),
                                t.artworkUri.orEmpty(),
                                "ytmusic://${t.videoId}"
                            )
                        )
                    )
                    sb.append('\n')
                }
            }
        }

        if (BackupCategory.LIKED_SONGS in selectedCategories) {
            val localLiked = songDao.observeLikedSongs().first()
            for (s in localLiked) {
                val ytId = if (s.filePath.startsWith("ytmusic://")) s.filePath.removePrefix("ytmusic://") else ""
                sb.append(
                    encodeCsvRow(
                        listOf(
                            "LIKED_SONG",
                            ytId.ifBlank { s.id.toString() },
                            s.title,
                            s.artist,
                            s.album,
                            s.artworkUri.orEmpty(),
                            (s.durationMs / 1000L).toString(),
                            s.filePath
                        )
                    )
                )
                sb.append('\n')
            }
            val snap = onlineLibraryStore.snapshot.value
            for (o in snap.onlineLikedSongs) {
                sb.append(
                    encodeCsvRow(
                        listOf(
                            "LIKED_SONG",
                            o.id,
                            o.title,
                            o.artist,
                            o.album,
                            o.artworkUrl.orEmpty(),
                            o.durationSec.toString(),
                            "ytmusic://${o.id}"
                        )
                    )
                )
                sb.append('\n')
            }
        }

        if (BackupCategory.ONLINE_LIBRARY in selectedCategories) {
            val snap = onlineLibraryStore.snapshot.value
            for (ar in snap.localSubscribedArtists) {
                sb.append(
                    encodeCsvRow(
                        listOf(
                            "ONLINE_ARTIST",
                            ar.browseId ?: ar.id,
                            ar.title,
                            ar.subtitle,
                            ar.artworkUrl.orEmpty()
                        )
                    )
                )
                sb.append('\n')
            }
            for (alb in snap.ytLibraryAlbums) {
                sb.append(
                    encodeCsvRow(
                        listOf(
                            "ONLINE_ALBUM",
                            alb.browseId ?: alb.id,
                            alb.title,
                            alb.artist,
                            alb.subtitle,
                            alb.artworkUrl.orEmpty()
                        )
                    )
                )
                sb.append('\n')
            }
            for ((k, st) in snap.playlistStats) {
                sb.append(
                    encodeCsvRow(
                        listOf("PLAYLIST_STAT", k, st.playCount.toString(), st.lastPlayedAtMs.toString())
                    )
                )
                sb.append('\n')
            }
        }

        if (BackupCategory.LISTENING_STATS in selectedCategories) {
            val entries = listeningStatsRepository.getAllRawEntries()
            for (e in entries) {
                sb.append(
                    encodeCsvRow(
                        listOf(
                            "LISTENING_STAT",
                            e.trackKey,
                            e.title,
                            e.artist,
                            e.album,
                            e.genre,
                            e.artworkUrl.orEmpty(),
                            e.durationListenedMs.toString(),
                            e.playCountDelta.toString(),
                            e.playedAtMs.toString()
                        )
                    )
                )
                sb.append('\n')
            }
        }

        sb.toString()
    }

    suspend fun inspectBackupUri(uri: Uri): BackupInspectionResult = withContext(Dispatchers.IO) {
        val text = runCatching {
            context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
        }.getOrNull() ?: return@withContext BackupInspectionResult(
            isValid = false,
            errorMessage = "Could not read selected CSV file."
        )
        inspectBackupCsv(text)
    }

    suspend fun restoreFromUri(
        uri: Uri,
        selectedCategories: Set<BackupCategory>
    ): Result<BackupRestoreSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val text = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                ?: error("Could not read selected CSV file.")
            restoreFromCsvText(text, selectedCategories)
        }
    }

    suspend fun restoreFromCsvText(
        csvText: String,
        selectedCategories: Set<BackupCategory>
    ): BackupRestoreSummary = withContext(Dispatchers.IO) {
        val inspection = inspectBackupCsv(csvText)
        if (!inspection.isValid) error(inspection.errorMessage ?: "Invalid CSV backup file.")

        val rows = parseCsvRecords(csvText)
        if (inspection.isStandalonePlaylistCsv) {
            if (BackupCategory.PLAYLISTS !in selectedCategories) return@withContext BackupRestoreSummary()
            val tracks = rows.drop(1).mapNotNull { cols ->
                val title = cols.getOrNull(0)?.trim().orEmpty()
                val artist = cols.getOrNull(1)?.trim().orEmpty()
                if (title.isBlank()) null else YtMusicItem(
                    id = cols.getOrNull(2)?.trim().orEmpty().ifBlank { "csv_${title.hashCode()}" },
                    title = title,
                    subtitle = artist,
                    artist = artist.ifBlank { "Unknown Artist" },
                    album = cols.getOrNull(3)?.trim().orEmpty(),
                    durationSec = (cols.getOrNull(4)?.toIntOrNull() ?: 0)
                )
            }
            if (tracks.isNotEmpty()) {
                importedPlaylistStore.saveImportedPlaylist("Restored CSV Playlist", null, tracks)
                return@withContext BackupRestoreSummary(restoredPlaylistsCount = 1)
            }
            return@withContext BackupRestoreSummary()
        }

        val prefEntries = mutableListOf<SettingsDataStore.ExportedPrefEntry>()
        val addonsToRestore = mutableListOf<BitChordAddon>()
        val playlistMeta = linkedMapOf<String, List<String>>()
        val playlistTracks = linkedMapOf<String, MutableList<List<String>>>()
        val likedRows = mutableListOf<List<String>>()
        val onlineArtists = mutableListOf<YtMusicItem>()
        val onlineAlbums = mutableListOf<YtMusicItem>()
        val statsMap = linkedMapOf<String, LibraryPlayStat>()
        val listeningStatsRows = mutableListOf<ListeningStatsEntity>()
        var statsOwnerInCsv = inspection.backupOwnerId

        for (cols in rows) {
            val section = cols.getOrNull(0)?.trim()?.uppercase().orEmpty()
            if (section.isBlank() || section == "SECTION" || section.startsWith("#")) continue
            when (section) {
                "SETTING", "ADDON_PREF" -> {
                    val key = cols.getOrNull(1).orEmpty()
                    val type = cols.getOrNull(2).orEmpty()
                    val value = cols.getOrNull(3).orEmpty()
                    if (key.isNotBlank() && type.isNotBlank()) {
                        prefEntries.add(SettingsDataStore.ExportedPrefEntry(key, type, value))
                    }
                }
                "ADDON" -> {
                    val base = cols.getOrNull(3).orEmpty()
                    if (base.isNotBlank()) {
                        addonsToRestore.add(
                            BitChordAddon(
                                id = cols.getOrNull(1)?.takeIf { it.isNotBlank() } ?: java.util.UUID.randomUUID().toString(),
                                name = cols.getOrNull(2).orEmpty(),
                                baseUrl = base,
                                enabled = cols.getOrNull(4)?.toBooleanStrictOrNull() ?: true,
                                pickedQuality = cols.getOrNull(5)?.takeIf { it.isNotBlank() },
                                allowDownloads = cols.getOrNull(6)?.toBooleanStrictOrNull() ?: true,
                                checkValidLossless = cols.getOrNull(7)?.toBooleanStrictOrNull() ?: false,
                                version = cols.getOrNull(8).orEmpty()
                            )
                        )
                    }
                }
                "PLAYLIST" -> {
                    val pKey = cols.getOrNull(1).orEmpty()
                    if (pKey.isNotBlank()) playlistMeta[pKey] = cols
                }
                "PLAYLIST_TRACK" -> {
                    val pKey = cols.getOrNull(1).orEmpty()
                    if (pKey.isNotBlank()) playlistTracks.getOrPut(pKey) { mutableListOf() }.add(cols)
                }
                "LIKED_SONG" -> likedRows.add(cols)
                "ONLINE_ARTIST" -> {
                    val id = cols.getOrNull(1).orEmpty()
                    val name = cols.getOrNull(2).orEmpty()
                    if (id.isNotBlank() && name.isNotBlank()) {
                        onlineArtists.add(
                            YtMusicItem(
                                id = id,
                                title = name,
                                subtitle = cols.getOrNull(3).orEmpty(),
                                artist = name,
                                artworkUrl = cols.getOrNull(4)?.takeIf { it.isNotBlank() },
                                kind = YtMusicItemKind.ARTIST,
                                browseId = id
                            )
                        )
                    }
                }
                "ONLINE_ALBUM" -> {
                    val id = cols.getOrNull(1).orEmpty()
                    val title = cols.getOrNull(2).orEmpty()
                    if (id.isNotBlank() && title.isNotBlank()) {
                        onlineAlbums.add(
                            YtMusicItem(
                                id = id,
                                title = title,
                                artist = cols.getOrNull(3).orEmpty(),
                                subtitle = cols.getOrNull(4).orEmpty(),
                                artworkUrl = cols.getOrNull(5)?.takeIf { it.isNotBlank() },
                                kind = YtMusicItemKind.ALBUM,
                                browseId = id
                            )
                        )
                    }
                }
                "PLAYLIST_STAT" -> {
                    val k = cols.getOrNull(1).orEmpty()
                    val cnt = cols.getOrNull(2)?.toIntOrNull() ?: 0
                    val ts = cols.getOrNull(3)?.toLongOrNull() ?: 0L
                    if (k.isNotBlank()) statsMap[k] = LibraryPlayStat(cnt, ts)
                }
                "STATS_OWNER" -> {
                    if (statsOwnerInCsv.isBlank()) {
                        statsOwnerInCsv = cols.getOrNull(1)?.trim().orEmpty()
                    }
                }
                "LISTENING_STAT" -> {
                    val tk = cols.getOrNull(1).orEmpty()
                    val title = cols.getOrNull(2).orEmpty()
                    if (tk.isNotBlank() && title.isNotBlank()) {
                        listeningStatsRows.add(
                            ListeningStatsEntity(
                                trackKey = tk,
                                title = title,
                                artist = cols.getOrNull(3).orEmpty(),
                                album = cols.getOrNull(4).orEmpty(),
                                genre = cols.getOrNull(5).orEmpty(),
                                artworkUrl = cols.getOrNull(6)?.takeIf { it.isNotBlank() },
                                durationListenedMs = cols.getOrNull(7)?.toLongOrNull() ?: 0L,
                                playCountDelta = cols.getOrNull(8)?.toIntOrNull() ?: 0,
                                playedAtMs = cols.getOrNull(9)?.toLongOrNull() ?: System.currentTimeMillis()
                            )
                        )
                    }
                }
            }
        }

        val restoreSettings = BackupCategory.APP_SETTINGS in selectedCategories
        val restoreAddons = BackupCategory.SOURCES_AND_ADDONS in selectedCategories
        val settingsCount = if (restoreSettings || restoreAddons) {
            settingsDataStore.importSafePreferences(
                entries = prefEntries,
                allowGeneralSettings = restoreSettings,
                allowAddonSettings = restoreAddons
            )
        } else 0

        val addonsCount = if (restoreAddons && addonsToRestore.isNotEmpty()) {
            addonRepository.restoreAddonsMerge(addonsToRestore)
        } else 0

        var playlistsCount = 0
        if (BackupCategory.PLAYLISTS in selectedCategories && playlistMeta.isNotEmpty()) {
            val allLocalSongs = songDao.getAllSongsOnce()
            val byPath = allLocalSongs.associateBy { it.filePath.lowercase() }
            val byNorm = allLocalSongs.associateBy {
                "${FuzzySearchEngine.normalize(it.title)}::${FuzzySearchEngine.normalize(it.artist)}"
            }
            val existingLocalNames = playlistDao.observePlaylistsWithCounts().first().map { it.name.trim().lowercase() }.toHashSet()
            val existingImportedNames = importedPlaylistStore.recordsFlow.value.map { it.name.trim().lowercase() }.toHashSet()

            for ((pKey, meta) in playlistMeta) {
                val pName = meta.getOrNull(2)?.trim().orEmpty().ifBlank { "Restored Playlist" }
                val cover = meta.getOrNull(3)?.takeIf { it.isNotBlank() }
                val isImp = meta.getOrNull(5)?.toBooleanStrictOrNull() == true
                val rowsForPl = playlistTracks[pKey].orEmpty()

                if (isImp) {
                    if (pName.lowercase() !in existingImportedNames) {
                        val ytItems = rowsForPl.mapNotNull { t ->
                            val vid = t.getOrNull(2).orEmpty()
                            val title = t.getOrNull(3).orEmpty()
                            if (vid.isBlank() || title.isBlank()) null else YtMusicItem(
                                id = vid,
                                title = title,
                                subtitle = t.getOrNull(4).orEmpty(),
                                artist = t.getOrNull(4).orEmpty(),
                                album = t.getOrNull(5).orEmpty(),
                                durationSec = ((t.getOrNull(6)?.toLongOrNull() ?: 0L) / 1000L).toInt(),
                                artworkUrl = t.getOrNull(7)?.takeIf { it.isNotBlank() },
                                kind = YtMusicItemKind.SONG
                            )
                        }
                        importedPlaylistStore.saveImportedPlaylist(pName, cover, ytItems)
                        existingImportedNames.add(pName.lowercase())
                        playlistsCount++
                    }
                } else if (pName.lowercase() !in existingLocalNames) {
                    val matchedIds = rowsForPl.mapNotNull { t ->
                        val fPath = t.getOrNull(8).orEmpty().lowercase()
                        val key = "${FuzzySearchEngine.normalize(t.getOrNull(3).orEmpty())}::${FuzzySearchEngine.normalize(t.getOrNull(4).orEmpty())}"
                        byPath[fPath]?.id ?: byNorm[key]?.id
                    }
                    val newPid = playlistDao.insertPlaylist(PlaylistEntity(name = pName, coverUri = cover))
                    matchedIds.forEach { sid -> playlistDao.insertSongAtEnd(newPid, sid) }
                    existingLocalNames.add(pName.lowercase())
                    playlistsCount++
                }
            }
        }

        var likedCount = 0
        if (BackupCategory.LIKED_SONGS in selectedCategories && likedRows.isNotEmpty()) {
            val allLocalSongs = songDao.getAllSongsOnce()
            val byPath = allLocalSongs.associateBy { it.filePath.lowercase() }
            val byNorm = allLocalSongs.associateBy {
                "${FuzzySearchEngine.normalize(it.title)}::${FuzzySearchEngine.normalize(it.artist)}"
            }
            for (cols in likedRows) {
                val idOrVid = cols.getOrNull(1).orEmpty()
                val title = cols.getOrNull(2).orEmpty()
                val artist = cols.getOrNull(3).orEmpty()
                val album = cols.getOrNull(4).orEmpty()
                val art = cols.getOrNull(5)?.takeIf { it.isNotBlank() }
                val durSec = cols.getOrNull(6)?.toIntOrNull() ?: 0
                val fPath = cols.getOrNull(7).orEmpty()

                val localHit = byPath[fPath.lowercase()]
                    ?: byNorm["${FuzzySearchEngine.normalize(title)}::${FuzzySearchEngine.normalize(artist)}"]
                if (localHit != null) {
                    if (!localHit.isLiked) {
                        songDao.setLiked(localHit.id, true)
                    }
                    likedCount++
                } else if (fPath.startsWith("ytmusic://") || idOrVid.length == 11) {
                    val vid = fPath.removePrefix("ytmusic://").ifBlank { idOrVid }
                    onlineLibraryStore.recordOnlineLike(
                        YtMusicItem(
                            id = vid,
                            title = title,
                            subtitle = artist,
                            artist = artist,
                            album = album,
                            artworkUrl = art,
                            durationSec = durSec,
                            kind = YtMusicItemKind.SONG
                        ),
                        liked = true
                    )
                    likedCount++
                }
            }
        }

        var onlineCount = 0
        if (BackupCategory.ONLINE_LIBRARY in selectedCategories &&
            (onlineArtists.isNotEmpty() || onlineAlbums.isNotEmpty() || statsMap.isNotEmpty())
        ) {
            onlineLibraryStore.mergeRestoredOnlineLibrary(onlineArtists, onlineAlbums, statsMap)
            onlineCount = onlineArtists.size + onlineAlbums.size + statsMap.size
        }

        var restoredStatsCount = 0
        var statsBlockedReason: String? = null
        if (BackupCategory.LISTENING_STATS in selectedCategories && listeningStatsRows.isNotEmpty()) {
            val currentOwnerId = settingsDataStore.settings.first().socialFriendId.trim()
            val verdict = validateStatsOwnerMatch(backupOwnerId = statsOwnerInCsv, currentUserId = currentOwnerId)
            if (verdict == null) {
                restoredStatsCount = listeningStatsRepository.restoreEntriesSkippingDuplicates(listeningStatsRows)
            } else {
                statsBlockedReason = verdict
            }
        }

        BackupRestoreSummary(
            restoredSettingsCount = settingsCount,
            restoredPlaylistsCount = playlistsCount,
            restoredLikedCount = likedCount,
            restoredOnlineItemsCount = onlineCount,
            restoredAddonsCount = addonsCount,
            restoredStatsCount = restoredStatsCount,
            statsBlockedReason = statsBlockedReason
        )
    }

    companion object {
        fun validateStatsOwnerMatch(backupOwnerId: String, currentUserId: String): String? {
            val cleanBackup = backupOwnerId.trim()
            val cleanCurrent = currentUserId.trim()
            if (cleanCurrent.isBlank()) {
                return "Listening stats skipped: sign in to your Google account (to activate your 9-digit user ID) before restoring stats."
            }
            if (cleanBackup.isBlank()) {
                return "Listening stats skipped: this backup does not contain a valid 9-digit owner ID."
            }
            if (cleanBackup != cleanCurrent) {
                return "Listening stats blocked: this backup belongs to user ID $cleanBackup, not your ID ($cleanCurrent)."
            }
            return null
        }
        private val ADDON_PREF_KEY_NAMES = setOf(
            "addon_download_uri",
            "addon_download_label",
            "default_to_addon_search",
            "direct_stream_from_addons",
            "addon_length_tolerance_sec",
            "builtin_yt_music_enabled",
            "hide_video_songs"
        )

        fun inspectBackupCsv(csvText: String): BackupInspectionResult {
            val trimmed = csvText.trimStart('\uFEFF', ' ', '\t', '\r', '\n')
            if (trimmed.isBlank()) {
                return BackupInspectionResult(isValid = false, errorMessage = "Selected CSV file is empty.")
            }
            val firstLine = trimmed.lineSequence().firstOrNull().orEmpty()
            val rows = parseCsvRecords(trimmed)
            if (rows.isEmpty()) {
                return BackupInspectionResult(isValid = false, errorMessage = "No valid CSV rows found.")
            }

            if (firstLine.startsWith("#NIVAK_BACKUP_V1")) {
                val exportedAt = Regex("""exported_at=(\d+)""").find(firstLine)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
                var ownerId = Regex("""user_id=(\d+)""").find(firstLine)?.groupValues?.get(1).orEmpty()
                val counts = linkedMapOf<BackupCategory, Int>()
                for (cols in rows) {
                    val sec = cols.getOrNull(0)?.trim()?.uppercase().orEmpty()
                    if (sec.startsWith("#") || sec == "SECTION" || sec.isBlank()) continue
                    when (sec) {
                        "STATS_OWNER" -> if (ownerId.isBlank()) ownerId = cols.getOrNull(1)?.trim().orEmpty()
                        "SETTING" -> counts[BackupCategory.APP_SETTINGS] = (counts[BackupCategory.APP_SETTINGS] ?: 0) + 1
                        "PLAYLIST" -> counts[BackupCategory.PLAYLISTS] = (counts[BackupCategory.PLAYLISTS] ?: 0) + 1
                        "LIKED_SONG" -> counts[BackupCategory.LIKED_SONGS] = (counts[BackupCategory.LIKED_SONGS] ?: 0) + 1
                        "ONLINE_ARTIST", "ONLINE_ALBUM", "PLAYLIST_STAT" ->
                            counts[BackupCategory.ONLINE_LIBRARY] = (counts[BackupCategory.ONLINE_LIBRARY] ?: 0) + 1
                        "ADDON", "ADDON_PREF" ->
                            counts[BackupCategory.SOURCES_AND_ADDONS] = (counts[BackupCategory.SOURCES_AND_ADDONS] ?: 0) + 1
                        "LISTENING_STAT" ->
                            counts[BackupCategory.LISTENING_STATS] = (counts[BackupCategory.LISTENING_STATS] ?: 0) + 1
                    }
                }
                return BackupInspectionResult(
                    isValid = counts.isNotEmpty(),
                    availableCategories = counts.keys,
                    categoryCounts = counts,
                    exportedAtMs = exportedAt,
                    backupOwnerId = ownerId,
                    errorMessage = if (counts.isEmpty()) "Backup file contains no restorable sections." else null
                )
            }

            // Fallback: generic CSV playlist (e.g. Title,Artist,...)
            val dataRows = rows.drop(1).count { it.firstOrNull()?.isNotBlank() == true }
            return if (dataRows > 0) {
                BackupInspectionResult(
                    isValid = true,
                    isStandalonePlaylistCsv = true,
                    availableCategories = setOf(BackupCategory.PLAYLISTS),
                    categoryCounts = mapOf(BackupCategory.PLAYLISTS to dataRows)
                )
            } else {
                BackupInspectionResult(isValid = false, errorMessage = "Unrecognized CSV format.")
            }
        }

        internal fun encodeCsvRow(fields: List<String>): String =
            fields.joinToString(",") { raw ->
                val needsQuote = raw.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
                if (!needsQuote) raw
                else "\"" + raw.replace("\"", "\"\"") + "\""
            }

        internal fun parseCsvRecords(input: String): List<List<String>> {
            val out = mutableListOf<List<String>>()
            var row = mutableListOf<String>()
            val cell = StringBuilder()
            var inQuotes = false
            var i = 0
            val text = input.removePrefix("\uFEFF")
            while (i < text.length) {
                val c = text[i]
                if (inQuotes) {
                    if (c == '"') {
                        if (i + 1 < text.length && text[i + 1] == '"') {
                            cell.append('"')
                            i += 2
                            continue
                        } else {
                            inQuotes = false
                        }
                    } else {
                        cell.append(c)
                    }
                } else {
                    when (c) {
                        '"' -> inQuotes = true
                        ',' -> {
                            row.add(cell.toString())
                            cell.setLength(0)
                        }
                        '\r' -> {
                            if (i + 1 < text.length && text[i + 1] == '\n') i++
                            row.add(cell.toString())
                            cell.setLength(0)
                            if (row.any { it.isNotEmpty() }) out.add(row)
                            row = mutableListOf()
                        }
                        '\n' -> {
                            row.add(cell.toString())
                            cell.setLength(0)
                            if (row.any { it.isNotEmpty() }) out.add(row)
                            row = mutableListOf()
                        }
                        else -> cell.append(c)
                    }
                }
                i++
            }
            if (cell.isNotEmpty() || row.isNotEmpty()) {
                row.add(cell.toString())
                if (row.any { it.isNotEmpty() }) out.add(row)
            }
            return out
        }
    }
}
