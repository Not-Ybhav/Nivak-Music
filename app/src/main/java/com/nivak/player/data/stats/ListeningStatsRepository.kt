package com.nivak.player.data.stats

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.nivak.player.data.local.dao.ListeningStatsDao
import com.nivak.player.data.local.entity.ListeningStatsEntity
import com.nivak.player.data.preferences.SettingsDataStore
import com.nivak.player.domain.model.Song
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

enum class StatsTimeRange(val label: String) {
    WEEKLY("Weekly"),
    MONTHLY("Monthly"),
    YEARLY("Yearly"),
    LIFETIME("Lifetime")
}

data class TopStatSong(
    val trackKey: String,
    val title: String,
    val artist: String,
    val album: String,
    val artworkUrl: String?,
    val durationListenedMs: Long,
    val plays: Int
)

data class TopStatArtist(
    val name: String,
    val artworkUrl: String?,
    val durationListenedMs: Long,
    val plays: Int,
    val topSong: TopStatSong? = null
)

data class TopStatAlbum(
    val album: String,
    val artist: String,
    val artworkUrl: String?,
    val durationListenedMs: Long,
    val plays: Int,
    val topSong: TopStatSong? = null
)

data class TopStatGenre(
    val genre: String,
    val durationListenedMs: Long,
    val plays: Int
)

data class ListeningStatsSummary(
    val range: StatsTimeRange = StatsTimeRange.LIFETIME,
    val periodSubtitle: String = "All time",
    val displayName: String = "Listener",
    val memberSinceLabel: String = "",
    val totalListenedMs: Long = 0L,
    val totalPlays: Int = 0,
    val uniqueSongs: Int = 0,
    val uniqueArtists: Int = 0,
    val uniqueAlbums: Int = 0,
    val peakHourLabel: String = "",
    val biggestDayLabel: String = "",
    val biggestDayDurationMs: Long = 0L,
    val topSongs: List<TopStatSong> = emptyList(),
    val topArtists: List<TopStatArtist> = emptyList(),
    val topAlbums: List<TopStatAlbum> = emptyList(),
    val topGenres: List<TopStatGenre> = emptyList()
) {
    val totalMinutes: Long
        get() = totalListenedMs / 60_000L
}

object ListeningStatsAggregator {
    private val ARTIST_SPLIT_REGEX = Regex("""\s*(?:,|&|\bfeat\.?\b|\bft\.?\b|×|·)\s*""", RegexOption.IGNORE_CASE)

    fun extractPrimaryArtists(rawArtist: String): List<String> {
        val cleaned = rawArtist.trim()
        if (cleaned.isBlank() || cleaned.equals("Unknown Artist", ignoreCase = true)) return emptyList()
        val parts = cleaned.split(ARTIST_SPLIT_REGEX)
            .map { it.trim() }
            .filter { it.isNotBlank() && !it.equals("Unknown Artist", ignoreCase = true) }
            .distinctBy { it.lowercase(Locale.ROOT) }
        return if (parts.isNotEmpty()) parts else listOf(cleaned)
    }

    fun subtitleForRange(range: StatsTimeRange, nowMs: Long = System.currentTimeMillis()): String {
        return when (range) {
            StatsTimeRange.WEEKLY -> "This week"
            StatsTimeRange.MONTHLY -> SimpleDateFormat("MMMM yyyy", Locale.US).format(Date(nowMs))
            StatsTimeRange.YEARLY -> SimpleDateFormat("yyyy", Locale.US).format(Date(nowMs))
            StatsTimeRange.LIFETIME -> "All time"
        }
    }

    fun cutoffMsForRange(range: StatsTimeRange, nowMs: Long = System.currentTimeMillis()): Long {
        if (range == StatsTimeRange.LIFETIME) return 0L
        val cal = Calendar.getInstance().apply { timeInMillis = nowMs }
        return when (range) {
            StatsTimeRange.LIFETIME -> 0L
            StatsTimeRange.YEARLY -> {
                cal.set(Calendar.DAY_OF_YEAR, 1)
                cal.set(Calendar.HOUR_OF_DAY, 0)
                cal.set(Calendar.MINUTE, 0)
                cal.set(Calendar.SECOND, 0)
                cal.set(Calendar.MILLISECOND, 0)
                cal.timeInMillis
            }
            StatsTimeRange.MONTHLY -> {
                cal.set(Calendar.DAY_OF_MONTH, 1)
                cal.set(Calendar.HOUR_OF_DAY, 0)
                cal.set(Calendar.MINUTE, 0)
                cal.set(Calendar.SECOND, 0)
                cal.set(Calendar.MILLISECOND, 0)
                cal.timeInMillis
            }
            StatsTimeRange.WEEKLY -> {
                cal.firstDayOfWeek = Calendar.MONDAY
                cal.set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
                cal.set(Calendar.HOUR_OF_DAY, 0)
                cal.set(Calendar.MINUTE, 0)
                cal.set(Calendar.SECOND, 0)
                cal.set(Calendar.MILLISECOND, 0)
                if (cal.timeInMillis > nowMs) {
                    cal.add(Calendar.WEEK_OF_YEAR, -1)
                }
                cal.timeInMillis
            }
        }
    }

    fun aggregate(
        entries: List<ListeningStatsEntity>,
        range: StatsTimeRange,
        displayName: String = "Listener",
        memberSinceMs: Long = 0L,
        nowMs: Long = System.currentTimeMillis()
    ): ListeningStatsSummary {
        val cutoff = cutoffMsForRange(range, nowMs)
        val filtered = if (cutoff <= 0L) entries else entries.filter { it.playedAtMs >= cutoff }
        val periodSub = subtitleForRange(range, nowMs)

        if (filtered.isEmpty()) {
            return ListeningStatsSummary(
                range = range,
                periodSubtitle = periodSub,
                displayName = displayName.ifBlank { "Listener" },
                memberSinceLabel = formatMemberSince(memberSinceMs),
                totalListenedMs = 0L,
                totalPlays = 0
            )
        }

        var totalMs = 0L
        var totalPlays = 0

        data class SongAcc(
            val trackKey: String,
            var title: String,
            var artist: String,
            var album: String,
            var artworkUrl: String?,
            var ms: Long = 0L,
            var plays: Int = 0
        )

        data class ArtistAcc(
            var displayName: String,
            var artworkUrl: String?,
            var ms: Long = 0L,
            var plays: Int = 0
        )

        data class AlbumAcc(
            var album: String,
            var artist: String,
            var artworkUrl: String?,
            var ms: Long = 0L,
            var plays: Int = 0
        )

        data class GenreAcc(
            var genre: String,
            var ms: Long = 0L,
            var plays: Int = 0
        )

        val songsMap = LinkedHashMap<String, SongAcc>()
        val artistsMap = LinkedHashMap<String, ArtistAcc>()
        val albumsMap = LinkedHashMap<String, AlbumAcc>()
        val genresMap = LinkedHashMap<String, GenreAcc>()
        val artistSongMs = LinkedHashMap<String, LinkedHashMap<String, Long>>()
        val albumSongMs = LinkedHashMap<String, LinkedHashMap<String, Long>>()
        val hourDurations = LongArray(24)
        val dayDurations = LinkedHashMap<String, Pair<Long, Long>>()
        val dayKeyFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val cal = Calendar.getInstance()

        for (e in filtered) {
            val dur = e.durationListenedMs.coerceAtLeast(0L)
            val pDelta = e.playCountDelta.coerceAtLeast(0)
            totalMs += dur
            totalPlays += pDelta

            if (e.playedAtMs > 0L && dur > 0L) {
                cal.timeInMillis = e.playedAtMs
                val hour = cal.get(Calendar.HOUR_OF_DAY).coerceIn(0, 23)
                hourDurations[hour] += dur
                val dKey = dayKeyFmt.format(Date(e.playedAtMs))
                val prev = dayDurations[dKey]
                dayDurations[dKey] = (prev?.first ?: 0L) + dur to (prev?.second ?: e.playedAtMs)
            }

            val sKey = e.trackKey.ifBlank { "${e.title.lowercase(Locale.ROOT)}|${e.artist.lowercase(Locale.ROOT)}" }
            val sAcc = songsMap.getOrPut(sKey) {
                SongAcc(sKey, e.title, e.artist, e.album, e.artworkUrl)
            }
            sAcc.ms += dur
            sAcc.plays += pDelta
            if (sAcc.artworkUrl.isNullOrBlank() && !e.artworkUrl.isNullOrBlank()) {
                sAcc.artworkUrl = e.artworkUrl
            }

            val splitArtists = extractPrimaryArtists(e.artist)
            for (artistName in splitArtists) {
                val aKey = artistName.lowercase(Locale.ROOT)
                val aAcc = artistsMap.getOrPut(aKey) {
                    ArtistAcc(artistName, e.artworkUrl)
                }
                aAcc.ms += dur
                aAcc.plays += pDelta
                if (aAcc.artworkUrl.isNullOrBlank() && !e.artworkUrl.isNullOrBlank()) {
                    aAcc.artworkUrl = e.artworkUrl
                }
                val sm = artistSongMs.getOrPut(aKey) { LinkedHashMap() }
                sm[sKey] = (sm[sKey] ?: 0L) + dur
            }

            val cleanAlbum = e.album.trim()
            if (cleanAlbum.isNotBlank() &&
                !cleanAlbum.equals("YouTube Music", ignoreCase = true) &&
                !cleanAlbum.equals("Unknown Album", ignoreCase = true)
            ) {
                val albKey = cleanAlbum.lowercase(Locale.ROOT)
                val albAcc = albumsMap.getOrPut(albKey) {
                    AlbumAcc(cleanAlbum, e.artist, e.artworkUrl)
                }
                albAcc.ms += dur
                albAcc.plays += pDelta
                if (albAcc.artworkUrl.isNullOrBlank() && !e.artworkUrl.isNullOrBlank()) {
                    albAcc.artworkUrl = e.artworkUrl
                }
                val am = albumSongMs.getOrPut(albKey) { LinkedHashMap() }
                am[sKey] = (am[sKey] ?: 0L) + dur
            }

            val cleanGenre = e.genre.trim()
            if (cleanGenre.isNotBlank() && !cleanGenre.equals("Unknown", ignoreCase = true)) {
                val gKey = cleanGenre.lowercase(Locale.ROOT)
                val gAcc = genresMap.getOrPut(gKey) { GenreAcc(cleanGenre) }
                gAcc.ms += dur
                gAcc.plays += pDelta
            }
        }

        val earliestInData = entries.minOfOrNull { it.playedAtMs } ?: nowMs
        val effectiveSince = when {
            memberSinceMs > 0L && earliestInData > 0L -> minOf(memberSinceMs, earliestInData)
            memberSinceMs > 0L -> memberSinceMs
            else -> earliestInData
        }

        val songsByKey = songsMap.mapValues { (_, acc) ->
            TopStatSong(acc.trackKey, acc.title, acc.artist, acc.album, acc.artworkUrl, acc.ms, acc.plays)
        }

        val peakHourIdx = hourDurations.indices.maxByOrNull { hourDurations[it] }
        val peakHourLabel = if (peakHourIdx != null && hourDurations[peakHourIdx] > 0L) {
            formatHourAmPm(peakHourIdx)
        } else ""

        val biggestDayEntry = dayDurations.values.maxByOrNull { it.first }
        val biggestDayLabel = if (biggestDayEntry != null && biggestDayEntry.first > 0L) {
            SimpleDateFormat("d MMMM", Locale.US).format(Date(biggestDayEntry.second))
        } else ""
        val biggestDayDurationMs = biggestDayEntry?.first ?: 0L

        return ListeningStatsSummary(
            range = range,
            periodSubtitle = periodSub,
            displayName = displayName.ifBlank { "Listener" },
            memberSinceLabel = formatMemberSince(effectiveSince),
            totalListenedMs = totalMs,
            totalPlays = totalPlays,
            uniqueSongs = songsMap.size,
            uniqueArtists = artistsMap.size,
            uniqueAlbums = albumsMap.size,
            peakHourLabel = peakHourLabel,
            biggestDayLabel = biggestDayLabel,
            biggestDayDurationMs = biggestDayDurationMs,
            topSongs = songsMap.values
                .sortedWith(compareByDescending<SongAcc> { it.ms }.thenByDescending { it.plays })
                .map { songsByKey[it.trackKey]!! },
            topArtists = artistsMap.entries
                .sortedWith(compareByDescending<Map.Entry<String, ArtistAcc>> { it.value.ms }.thenByDescending { it.value.plays })
                .map { (aKey, acc) ->
                    val bestSongKey = artistSongMs[aKey]?.maxByOrNull { it.value }?.key
                    TopStatArtist(acc.displayName, acc.artworkUrl, acc.ms, acc.plays, bestSongKey?.let { songsByKey[it] })
                },
            topAlbums = albumsMap.entries
                .sortedWith(compareByDescending<Map.Entry<String, AlbumAcc>> { it.value.ms }.thenByDescending { it.value.plays })
                .map { (albKey, acc) ->
                    val bestSongKey = albumSongMs[albKey]?.maxByOrNull { it.value }?.key
                    TopStatAlbum(acc.album, acc.artist, acc.artworkUrl, acc.ms, acc.plays, bestSongKey?.let { songsByKey[it] })
                },
            topGenres = genresMap.values
                .sortedWith(compareByDescending<GenreAcc> { it.ms }.thenByDescending { it.plays })
                .map { TopStatGenre(it.genre, it.ms, it.plays) }
        )
    }

    fun formatHourAmPm(hourOfDay: Int): String {
        val h = hourOfDay.coerceIn(0, 23)
        return when {
            h == 0 -> "12 AM"
            h < 12 -> "$h AM"
            h == 12 -> "12 PM"
            else -> "${h - 12} PM"
        }
    }

    fun formatMemberSince(ms: Long): String {
        if (ms <= 0L) return ""
        return SimpleDateFormat("MM/yy", Locale.US).format(Date(ms))
    }

    fun formatDurationReadable(ms: Long): String {
        val totalMin = (ms / 60_000L).coerceAtLeast(0L)
        if (totalMin < 1L) return "${(ms / 1000L).coerceAtLeast(0L)}s"
        val hours = totalMin / 60L
        val mins = totalMin % 60L
        return if (hours > 0L) "${hours}h ${mins}m" else "${mins} min"
    }
}

@Singleton
class ListeningStatsRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dao: ListeningStatsDao,
    private val settingsDataStore: SettingsDataStore
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val sessionLock = Any()

    private var activeSong: Song? = null
    private var activeTrackKey: String = ""
    private var pendingMs: Long = 0L
    private var sessionAccumulatedMs: Long = 0L
    private var countedPlayForCurrentSession: Boolean = false

    fun observeSummary(range: StatsTimeRange): Flow<ListeningStatsSummary> {
        return combine(
            dao.observeAll(),
            settingsDataStore.settings
        ) { entries, settings ->
            val label = settings.socialDisplayName.ifBlank { settings.userName }.ifBlank { "Listener" }
            ListeningStatsAggregator.aggregate(
                entries = entries,
                range = range,
                displayName = label,
                memberSinceMs = settings.memberSinceMs
            )
        }.flowOn(Dispatchers.Default)
    }

    fun onPlaybackTick(song: Song, deltaMs: Long, resolvedYtVideoId: String? = null) {
        if (deltaMs <= 0L || deltaMs > 5_000L) return
        val key = computeTrackKey(song, resolvedYtVideoId)
        var flushEntry: ListeningStatsEntity? = null

        synchronized(sessionLock) {
            if (key != activeTrackKey) {
                flushLocked()?.let { flushEntry = it }
                activeSong = song
                activeTrackKey = key
                pendingMs = 0L
                sessionAccumulatedMs = 0L
                countedPlayForCurrentSession = false
            } else if (activeSong == null) {
                activeSong = song
            }
            pendingMs += deltaMs
            sessionAccumulatedMs += deltaMs

            val thresholdMs = if (song.durationMs in 1_000L until 60_000L) {
                (song.durationMs * 0.45f).toLong().coerceAtLeast(5_000L)
            } else {
                20_000L
            }
            if (!countedPlayForCurrentSession && sessionAccumulatedMs >= thresholdMs) {
                countedPlayForCurrentSession = true
                flushEntry = ListeningStatsEntity(
                    trackKey = key,
                    title = song.title.ifBlank { "Track" },
                    artist = song.artist.ifBlank { "Unknown Artist" },
                    album = song.album,
                    genre = song.genre,
                    artworkUrl = song.artworkUri,
                    durationListenedMs = pendingMs,
                    playCountDelta = 1,
                    playedAtMs = System.currentTimeMillis()
                )
                pendingMs = 0L
            } else if (pendingMs >= 15_000L) {
                flushEntry = flushLocked()
            }
        }

        flushEntry?.let { entry ->
            scope.launch {
                settingsDataStore.ensureMemberSinceRecorded()
                dao.insert(entry)
            }
        }
    }

    fun flushCurrentSession() {
        val entry = synchronized(sessionLock) { flushLocked() } ?: return
        scope.launch {
            settingsDataStore.ensureMemberSinceRecorded()
            dao.insert(entry)
        }
    }

    private fun flushLocked(): ListeningStatsEntity? {
        val s = activeSong ?: return null
        if (pendingMs < 2_000L) {
            pendingMs = 0L
            return null
        }
        val entry = ListeningStatsEntity(
            trackKey = activeTrackKey,
            title = s.title.ifBlank { "Track" },
            artist = s.artist.ifBlank { "Unknown Artist" },
            album = s.album,
            genre = s.genre,
            artworkUrl = s.artworkUri,
            durationListenedMs = pendingMs,
            playCountDelta = 0,
            playedAtMs = System.currentTimeMillis()
        )
        pendingMs = 0L
        return entry
    }

    fun computeTrackKey(song: Song, resolvedYtVideoId: String?): String {
        val vid = resolvedYtVideoId?.takeIf { it.length == 11 }
            ?: song.filePath.takeIf { it.startsWith("ytmusic://") }?.removePrefix("ytmusic://")?.takeIf { it.length == 11 }
        if (!vid.isNullOrBlank()) return "yt:$vid"
        if (song.id >= 0L) return "local:${song.id}"
        return "track:${song.title.trim().lowercase(Locale.ROOT)}|${song.artist.trim().lowercase(Locale.ROOT)}"
    }

    suspend fun getAllRawEntries(): List<ListeningStatsEntity> = dao.getAllOnce()

    suspend fun restoreEntriesSkippingDuplicates(entries: List<ListeningStatsEntity>): Int {
        if (entries.isEmpty()) return 0
        val toInsert = ArrayList<ListeningStatsEntity>()
        for (e in entries) {
            if (dao.countExactMatch(e.trackKey, e.playedAtMs) == 0) {
                toInsert += e.copy(id = 0)
            }
        }
        if (toInsert.isNotEmpty()) {
            dao.insertAll(toInsert)
        }
        return toInsert.size
    }

    suspend fun saveReplayCardToGallery(summary: ListeningStatsSummary, accentColorInt: Int): Result<Uri> =
        withContext(Dispatchers.IO) {
            runCatching {
                val bmp = renderReplayBitmap(summary, accentColorInt)
                val fileName = "Nivak_Replay_${System.currentTimeMillis()}.png"
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                        put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Nivak Replay")
                        put(MediaStore.Images.Media.IS_PENDING, 1)
                    }
                    val resolver = context.contentResolver
                    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                        ?: error("Unable to create image output.")
                    resolver.openOutputStream(uri)?.use { out ->
                        bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
                    }
                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                    bmp.recycle()
                    uri
                } else {
                    @Suppress("DEPRECATION")
                    val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "Nivak Replay")
                    if (!dir.exists()) dir.mkdirs()
                    val file = File(dir, fileName)
                    FileOutputStream(file).use { out -> bmp.compress(Bitmap.CompressFormat.PNG, 100, out) }
                    bmp.recycle()
                    Uri.fromFile(file)
                }
            }
        }

    suspend fun renderReplayShareUri(summary: ListeningStatsSummary, accentColorInt: Int): Result<Uri> =
        withContext(Dispatchers.IO) {
            runCatching {
                val bmp = renderReplayBitmap(summary, accentColorInt)
                val dir = File(context.cacheDir, "replay_share")
                if (!dir.exists()) dir.mkdirs()
                val file = File(dir, "nivak_replay_card.png")
                FileOutputStream(file).use { out -> bmp.compress(Bitmap.CompressFormat.PNG, 100, out) }
                bmp.recycle()
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            }
        }

    private fun renderReplayBitmap(summary: ListeningStatsSummary, accentColorInt: Int): Bitmap {
        val w = 1080
        val h = 1620
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, w.toFloat(), h.toFloat(),
                intArrayOf(0xFF281822.toInt(), 0xFF17131B.toInt(), 0xFF121018.toInt(), 0xFF241628.toInt()),
                floatArrayOf(0f, 0.35f, 0.72f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), 48f, 48f, bgPaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            textSize = 42f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val memberPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xB8FFFFFF.toInt()
            textSize = 23f
            letterSpacing = 0.08f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            textSize = 36f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        val bigNumberPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            textSize = 128f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val minutesLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xCCFFFFFF.toInt()
            textSize = 26f
            letterSpacing = 0.1f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val metaSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xA8FFFFFF.toInt()
            textSize = 28f
        }
        val sectionHdrPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xB0FFFFFF.toInt()
            textSize = 22f
            letterSpacing = 0.12f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val cherryRankPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFF2D55.toInt()
            textSize = 30f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val greyRankPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF8E929B.toInt()
            textSize = 30f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val rowPrimaryPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            textSize = 27f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val rowSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x99FFFFFF.toInt()
            textSize = 22f
        }
        val albumTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            textSize = 25f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }

        val pad = 70f
        val periodLabel = summary.periodSubtitle.ifBlank { summary.range.label }
        canvas.drawText("Replay · $periodLabel", pad, 102f, titlePaint)
        val subHdr = buildString {
            append(summary.displayName.uppercase(Locale.US))
            if (summary.memberSinceLabel.isNotBlank()) append("  ·  MEMBER SINCE ${summary.memberSinceLabel}")
        }
        canvas.drawText(subHdr, pad, 144f, memberPaint)
        canvas.drawText("Nivak", w - pad, 102f, brandPaint)
        // Equalizer arcs next to Nivak brand text
        val wavePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            strokeWidth = 5f
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        val waveCenterX = w - pad - brandPaint.measureText("Nivak") - 28f
        canvas.drawLine(waveCenterX - 18f, 82f, waveCenterX + 12f, 82f, wavePaint)
        canvas.drawLine(waveCenterX - 14f, 92f, waveCenterX + 8f, 92f, wavePaint)
        canvas.drawLine(waveCenterX - 10f, 102f, waveCenterX + 4f, 102f, wavePaint)

        canvas.drawText(String.format(Locale.US, "%,d", summary.totalMinutes), pad, 294f, bigNumberPaint)
        canvas.drawText("MINUTES LISTENED", pad, 344f, minutesLabelPaint)
        canvas.drawText(
            "${summary.totalPlays} plays · ${summary.uniqueSongs} songs · ${summary.uniqueArtists} artists",
            pad,
            390f,
            metaSubPaint
        )

        val colGap = 34f
        val colW = (w - pad * 2f - colGap) / 2f
        val leftX = pad
        val rightX = pad + colW + colGap
        canvas.drawText("TOP SONGS", leftX, 468f, sectionHdrPaint)
        canvas.drawText("TOP ARTISTS", rightX, 468f, sectionHdrPaint)

        val thumbSize = 72f
        var y = 500f
        for (i in 0 until 5) {
            val rankPaint = if (i == 0) cherryRankPaint else greyRankPaint
            val textOffsetY = y + 32f
            summary.topSongs.getOrNull(i)?.let { s ->
                canvas.drawText("${i + 1}", leftX, y + 46f, rankPaint)
                val thumbX = leftX + 34f
                drawRoundedBitmapOrPlaceholder(
                    canvas = canvas,
                    url = s.artworkUrl,
                    left = thumbX,
                    top = y,
                    size = thumbSize,
                    radius = 12f,
                    circular = false,
                    fallbackLabel = s.title
                )
                val tx = thumbX + thumbSize + 14f
                canvas.drawText(truncateText(s.title, 18), tx, textOffsetY, rowPrimaryPaint)
                canvas.drawText(
                    truncateText("${s.artist} · ${ListeningStatsAggregator.formatDurationReadable(s.durationListenedMs)}", 22),
                    tx,
                    textOffsetY + 30f,
                    rowSubPaint
                )
            }
            summary.topArtists.getOrNull(i)?.let { a ->
                canvas.drawText("${i + 1}", rightX, y + 46f, rankPaint)
                val thumbX = rightX + 34f
                drawRoundedBitmapOrPlaceholder(
                    canvas = canvas,
                    url = a.artworkUrl,
                    left = thumbX,
                    top = y,
                    size = thumbSize,
                    radius = thumbSize / 2f,
                    circular = true,
                    fallbackLabel = a.name
                )
                val tx = thumbX + thumbSize + 14f
                canvas.drawText(truncateText(a.name, 17), tx, textOffsetY, rowPrimaryPaint)
                canvas.drawText(
                    ListeningStatsAggregator.formatDurationReadable(a.durationListenedMs),
                    tx,
                    textOffsetY + 30f,
                    rowSubPaint
                )
            }
            y += 100f
        }

        if (summary.topAlbums.isNotEmpty()) {
            canvas.drawText("TOP ALBUMS", pad, 1054f, sectionHdrPaint)
            val albGap = 24f
            val cardW = (w - pad * 2f - albGap * 2f) / 3f
            summary.topAlbums.take(3).forEachIndexed { idx, alb ->
                val cx = pad + idx * (cardW + albGap)
                drawRoundedBitmapOrPlaceholder(
                    canvas = canvas,
                    url = alb.artworkUrl,
                    left = cx,
                    top = 1084f,
                    size = cardW,
                    radius = 20f,
                    circular = false,
                    fallbackLabel = alb.album
                )
                canvas.drawText(truncateText(alb.album, 18), cx, 1084f + cardW + 34f, albumTitlePaint)
                canvas.drawText(truncateText(alb.artist, 20), cx, 1084f + cardW + 64f, rowSubPaint)
            }
        }

        if (summary.topGenres.isNotEmpty()) {
            val gHdrY = 1445f
            canvas.drawText("TOP GENRES", pad, gHdrY, sectionHdrPaint)
            val chipPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x22FFFFFF }
            val chipTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFFFFFFFF.toInt()
                textSize = 25f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            var cx = pad
            val cy = gHdrY + 26f
            val chipH = 56f
            for (g in summary.topGenres.take(4)) {
                val tw = chipTextPaint.measureText(g.genre)
                val chipW = tw + 44f
                if (cx + chipW > w - pad) break
                canvas.drawRoundRect(RectF(cx, cy, cx + chipW, cy + chipH), chipH / 2f, chipH / 2f, chipPaint)
                canvas.drawText(g.genre, cx + 22f, cy + 37f, chipTextPaint)
                cx += chipW + 14f
            }
        }

        canvas.drawText("Counted on this device with Nivak", pad, h - 42f, rowSubPaint)
        return bmp
    }

    private fun drawRoundedBitmapOrPlaceholder(
        canvas: Canvas,
        url: String?,
        left: Float,
        top: Float,
        size: Float,
        radius: Float,
        circular: Boolean,
        fallbackLabel: String
    ) {
        val rect = RectF(left, top, left + size, top + size)
        val thumb = url?.let { loadThumbSync(it) }
        val save = canvas.save()
        val path = android.graphics.Path().apply {
            if (circular) {
                addOval(rect, android.graphics.Path.Direction.CW)
            } else {
                addRoundRect(rect, radius, radius, android.graphics.Path.Direction.CW)
            }
        }
        canvas.clipPath(path)
        if (thumb != null) {
            val side = minOf(thumb.width, thumb.height)
            val srcLeft = (thumb.width - side) / 2
            val srcTop = (thumb.height - side) / 2
            val src = android.graphics.Rect(srcLeft, srcTop, srcLeft + side, srcTop + side)
            canvas.drawBitmap(thumb, src, rect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
            thumb.recycle()
        } else {
            val phPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x33FFFFFF }
            canvas.drawRect(rect, phPaint)
            val ch = fallbackLabel.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "♪"
            val chPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFFFFFFFF.toInt()
                textSize = size * 0.4f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText(ch, rect.centerX(), rect.centerY() + (chPaint.textSize * 0.34f), chPaint)
        }
        canvas.restoreToCount(save)
    }

    private fun loadThumbSync(url: String): Bitmap? = runCatching {
        if (!url.startsWith("http")) return@runCatching null
        URL(url).openStream().use { BitmapFactory.decodeStream(it) }
    }.getOrNull()

    private fun truncateText(text: String, maxChars: Int): String =
        if (text.length <= maxChars) text else text.take(maxChars - 1) + "…"
}
