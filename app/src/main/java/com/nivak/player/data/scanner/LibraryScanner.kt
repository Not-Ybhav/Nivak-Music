package com.nivak.player.data.scanner

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import com.nivak.player.data.local.dao.SongDao
import com.nivak.player.data.local.entity.SongEntity
import com.nivak.player.domain.model.ScanProgress
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LibraryScanner @Inject constructor(
    @ApplicationContext private val context: Context,
    private val songDao: SongDao,
    private val metadataParser: AudioMetadataParser
) {
    private val _scanProgress = MutableStateFlow(ScanProgress())
    val scanProgress: StateFlow<ScanProgress> = _scanProgress.asStateFlow()

    private val supportedExtensions = setOf(
        "mp3", "m4a", "aac", "opus", "ogg", "oga", "wav", "flac", "alac", "aiff", "aif"
    )

    suspend fun scanLibrary(forceFullRescan: Boolean = false): Int = withContext(Dispatchers.IO) {
        if (_scanProgress.value.isScanning) return@withContext 0

        _scanProgress.value = ScanProgress(isScanning = true, scanned = 0, total = 0)
        try {
            val existingById = songDao.getAllSongsOnce().associateBy { it.id }
            val collection: Uri = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI

            val projection = arrayOf(
                MediaStore.Audio.Media._ID,
                MediaStore.Audio.Media.TITLE,
                MediaStore.Audio.Media.ARTIST,
                MediaStore.Audio.Media.ALBUM,
                MediaStore.Audio.Media.ALBUM_ID,
                MediaStore.Audio.Media.DURATION,
                MediaStore.Audio.Media.DATA,
                MediaStore.Audio.Media.SIZE,
                MediaStore.Audio.Media.DATE_ADDED,
                MediaStore.Audio.Media.DATE_MODIFIED,
                MediaStore.Audio.Media.MIME_TYPE,
                MediaStore.Audio.Media.TRACK,
                MediaStore.Audio.Media.YEAR
            )

            val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 OR ${MediaStore.Audio.Media.MIME_TYPE} LIKE 'audio/%'"
            val entitiesToUpsert = mutableListOf<SongEntity>()
            val discoveredIds = mutableListOf<Long>()

            val cursor = context.contentResolver.query(
                collection,
                projection,
                selection,
                null,
                "${MediaStore.Audio.Media.DATE_ADDED} DESC"
            )

            cursor?.use { c ->
                val total = c.count
                _scanProgress.value = ScanProgress(isScanning = true, scanned = 0, total = total)

                val idCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val albumIdCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val durationCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val dataCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
                val sizeCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
                val dateAddedCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
                val dateModCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_MODIFIED)
                val mimeCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE)
                val trackCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TRACK)
                val yearCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.YEAR)

                var count = 0
                while (c.moveToNext()) {
                    count++
                    val id = c.getLong(idCol)
                    val filePath = c.getString(dataCol).orEmpty()
                    val ext = filePath.substringAfterLast('.', "").lowercase()
                    val mimeType = c.getString(mimeCol)
                    val durationMs = c.getLong(durationCol)
                    val fileSize = c.getLong(sizeCol)

                    // Skip very short notification sounds (< 5 sec) and empty/unsupported files
                    if (fileSize <= 0L || durationMs in 1..4999) {
                        _scanProgress.value = ScanProgress(isScanning = true, scanned = count, total = total)
                        continue
                    }
                    if (ext.isNotEmpty() && ext !in supportedExtensions && mimeType?.startsWith("audio/") != true) {
                        _scanProgress.value = ScanProgress(isScanning = true, scanned = count, total = total)
                        continue
                    }

                    val contentUri = ContentUris.withAppendedId(collection, id)
                    val albumId = c.getLong(albumIdCol)
                    val artworkUri = if (albumId > 0L) {
                        ContentUris.withAppendedId(
                            Uri.parse("content://media/external/audio/albumart"),
                            albumId
                        ).toString()
                    } else null

                    val dateModifiedSec = c.getLong(dateModCol)
                    val existing = existingById[id]
                    discoveredIds.add(id)

                    if (!forceFullRescan && existing != null && existing.lastModifiedSec == dateModifiedSec && existing.codec.isNotBlank()) {
                        _scanProgress.value = ScanProgress(isScanning = true, scanned = count, total = total)
                        continue
                    }

                    val rawTitle = c.getString(titleCol)?.trim()
                        ?.takeIf { it.isNotEmpty() && it != "<unknown>" }
                        ?: filePath.substringAfterLast('/').substringBeforeLast('.').ifBlank { "Untitled Track" }

                    val rawArtist = c.getString(artistCol)?.trim()
                        ?.takeIf { it.isNotEmpty() && it != "<unknown>" }
                        ?: "Unknown Artist"

                    val rawAlbum = c.getString(albumCol)?.trim()
                        ?.takeIf { it.isNotEmpty() && it != "<unknown>" }
                        ?: "Unknown Album"

                    val folderFile = if (filePath.isNotBlank()) File(filePath).parentFile else null
                    val folderPath = folderFile?.absolutePath ?: "Unknown"
                    val folderName = folderFile?.name ?: "Music"

                    val extracted = metadataParser.extract(
                        context = context,
                        contentUri = contentUri,
                        filePath = filePath,
                        mimeType = mimeType,
                        durationMs = durationMs,
                        fileSizeBytes = fileSize
                    )

                    val trackNum = c.getInt(trackCol).let { if (it >= 1000) it % 1000 else it }
                    val yearVal = c.getInt(yearCol).takeIf { it > 1900 } ?: extracted.year

                    entitiesToUpsert.add(
                        SongEntity(
                            id = id,
                            title = rawTitle,
                            artist = rawArtist,
                            album = rawAlbum,
                            albumArtist = existing?.albumArtist ?: rawArtist,
                            albumId = albumId,
                            genre = extracted.genre ?: existing?.genre ?: "",
                            year = yearVal,
                            trackNumber = trackNum,
                            durationMs = durationMs,
                            contentUri = contentUri.toString(),
                            artworkUri = artworkUri,
                            filePath = filePath,
                            folderPath = folderPath,
                            folderName = folderName,
                            fileSizeBytes = fileSize,
                            dateAddedSec = c.getLong(dateAddedCol),
                            codec = extracted.codec,
                            bitrateKbps = extracted.bitrateKbps,
                            sampleRateHz = extracted.sampleRateHz,
                            bitDepth = extracted.bitDepth,
                            isLossless = extracted.isLossless,
                            isLiked = existing?.isLiked ?: false,
                            isPinned = existing?.isPinned ?: false,
                            pinOrder = existing?.pinOrder ?: 0,
                            playCount = existing?.playCount ?: 0,
                            lastPlayedAt = existing?.lastPlayedAt ?: 0L,
                            embeddedLyrics = extracted.embeddedLyrics ?: existing?.embeddedLyrics,
                            customLrcUri = existing?.customLrcUri,
                            lastModifiedSec = dateModifiedSec
                        )
                    )

                    // Batch write every 60 tracks so UI updates smoothly on large libraries
                    if (entitiesToUpsert.size >= 60) {
                        songDao.upsertSongs(entitiesToUpsert.toList())
                        entitiesToUpsert.clear()
                    }

                    _scanProgress.value = ScanProgress(isScanning = true, scanned = count, total = total)
                }
            }

            if (entitiesToUpsert.isNotEmpty()) {
                songDao.upsertSongs(entitiesToUpsert)
            }

            if (discoveredIds.isEmpty()) {
                songDao.deleteAllSongs()
            } else if (discoveredIds.size < 999) {
                songDao.deleteSongsNotIn(discoveredIds)
            } else {
                val idSet = discoveredIds.toHashSet()
                val staleIds = existingById.keys.filter { it !in idSet }
                staleIds.forEach { songDao.deleteSongById(it) }
            }

            discoveredIds.size
        } finally {
            _scanProgress.value = ScanProgress(isScanning = false, scanned = 0, total = 0)
        }
    }
}
