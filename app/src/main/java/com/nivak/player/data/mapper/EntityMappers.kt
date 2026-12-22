package com.nivak.player.data.mapper

import com.nivak.player.data.local.entity.SongEntity
import com.nivak.player.domain.model.Song

fun SongEntity.toDomain(): Song = Song(
    id = id,
    title = title,
    artist = artist,
    album = album,
    albumArtist = albumArtist,
    albumId = albumId,
    genre = genre,
    year = year,
    trackNumber = trackNumber,
    durationMs = durationMs,
    contentUri = contentUri,
    artworkUri = artworkUri,
    filePath = filePath,
    folderPath = folderPath,
    folderName = folderName,
    fileSizeBytes = fileSizeBytes,
    dateAddedSec = dateAddedSec,
    codec = codec,
    bitrateKbps = bitrateKbps,
    sampleRateHz = sampleRateHz,
    bitDepth = bitDepth,
    isLossless = isLossless,
    isLiked = isLiked,
    isPinned = isPinned,
    pinOrder = pinOrder,
    playCount = playCount,
    lastPlayedAt = lastPlayedAt,
    embeddedLyrics = embeddedLyrics,
    customLrcUri = customLrcUri
)
