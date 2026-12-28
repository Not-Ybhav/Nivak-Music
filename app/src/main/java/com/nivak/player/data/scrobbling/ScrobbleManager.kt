package com.nivak.player.data.scrobbling

import com.nivak.player.data.preferences.SettingsDataStore
import com.nivak.player.domain.model.AppSettings
import com.nivak.player.domain.model.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.min

/**
 * Coordinates Last.fm "Now Playing" updates and track scrobbling using accumulated playback
 * time and BitChord-matching rules (min song duration, delay percent, max delay cap).
 */
@Singleton
class ScrobbleManager @Inject constructor(
    private val lastFmClient: LastFmClient,
    private val credentialStore: LastFmCredentialStore,
    private val retryManager: ScrobbleRetryManager,
    private val settingsDataStore: SettingsDataStore
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile
    private var currentSettings = AppSettings()

    private var scrobbleJob: Job? = null
    private var currentSong: Song? = null
    private var songStartedAtEpochSec = 0L
    private var songStarted = false
    private var hasScrobbledCurrent = false
    private var playbackStartElapsedMs = 0L
    private var accumulatedPlayMs = 0L
    private var effectiveDurationMs = 0L

    init {
        scope.launch {
            settingsDataStore.settings.collect { st ->
                currentSettings = st
                lastFmClient.setEndpoint(st.lastfmEndpoint)
            }
        }
        scope.launch {
            retryManager.flush()
        }
    }

    fun onSongStart(song: Song, isPlaying: Boolean, durationMs: Long? = null) {
        if (currentSong?.id == song.id && songStarted) {
            if (isPlaying) onSongResume(song) else onSongPause()
            return
        }
        scrobbleJob?.cancel()
        currentSong = song
        songStarted = true
        hasScrobbledCurrent = false
        accumulatedPlayMs = 0L
        playbackStartElapsedMs = if (isPlaying) android.os.SystemClock.elapsedRealtime() else 0L
        songStartedAtEpochSec = System.currentTimeMillis() / 1000L
        effectiveDurationMs = durationMs?.takeIf { it > 0L } ?: song.durationMs

        if (isPlaying) {
            if (canSendNowPlaying()) {
                sendNowPlaying(song, effectiveDurationMs)
            }
            if (canScrobble()) {
                scheduleScrobbleTimer(song, effectiveDurationMs)
            }
        }
    }

    fun onPlayerStateChanged(isPlaying: Boolean, song: Song?, durationMs: Long? = null) {
        if (song == null) {
            onSongStop()
            return
        }
        if (durationMs != null && durationMs > 0L) {
            effectiveDurationMs = durationMs
        }
        if (isPlaying) {
            if (!songStarted || currentSong?.id != song.id) {
                onSongStart(song, isPlaying = true, durationMs = durationMs)
            } else {
                onSongResume(song)
            }
        } else {
            onSongPause()
        }
    }

    private fun onSongPause() {
        if (playbackStartElapsedMs > 0L) {
            accumulatedPlayMs += (android.os.SystemClock.elapsedRealtime() - playbackStartElapsedMs).coerceAtLeast(0L)
            playbackStartElapsedMs = 0L
        }
        scrobbleJob?.cancel()
    }

    private fun onSongResume(song: Song) {
        if (playbackStartElapsedMs == 0L) {
            playbackStartElapsedMs = android.os.SystemClock.elapsedRealtime()
        }
        if (canScrobble() && !hasScrobbledCurrent) {
            scheduleScrobbleTimer(song, effectiveDurationMs)
        }
    }

    fun onSongStop() {
        onSongPause()
        scrobbleJob?.cancel()
        currentSong = null
        songStarted = false
        hasScrobbledCurrent = false
        accumulatedPlayMs = 0L
    }

    private fun canScrobble(): Boolean {
        val st = currentSettings
        return st.lastfmEnabled &&
            st.lastfmScrobbleEnabled &&
            credentialStore.hasSession() &&
            credentialStore.hasApiCredentials()
    }

    private fun canSendNowPlaying(): Boolean {
        val st = currentSettings
        return st.lastfmEnabled &&
            st.lastfmNowPlayingEnabled &&
            credentialStore.hasSession() &&
            credentialStore.hasApiCredentials()
    }

    private fun scheduleScrobbleTimer(song: Song, durationMs: Long) {
        val st = currentSettings
        val resolvedDurationSec = (durationMs / 1000L).toInt().takeIf { it > 0 } ?: 180
        val minDuration = st.scrobbleMinDurationSec.coerceIn(15, 120)
        if (resolvedDurationSec < minDuration) return

        val requiredMs = computeRequiredPlayMs(
            durationSec = resolvedDurationSec,
            delayPercent = st.scrobbleDelayPercent,
            maxDelaySec = st.scrobbleDelaySeconds
        )
        val remainingMs = (requiredMs - accumulatedPlayMs).coerceAtLeast(0L)

        scrobbleJob?.cancel()
        scrobbleJob = scope.launch {
            delay(remainingMs)
            if (isActive && !hasScrobbledCurrent && currentSong?.id == song.id) {
                hasScrobbledCurrent = true
                queueScrobble(song, resolvedDurationSec)
            }
        }
    }

    private fun sendNowPlaying(song: Song, durationMs: Long) {
        val artist = formattedArtist(song)
        val durSec = (durationMs / 1000L).toInt().takeIf { it > 0 }
        scope.launch {
            lastFmClient.updateNowPlaying(
                artist = artist,
                track = song.title,
                album = song.album.takeIf { it.isNotBlank() && it != "Unknown Album" },
                durationSeconds = durSec
            )
        }
    }

    private fun queueScrobble(song: Song, durationSeconds: Int?) {
        val st = currentSettings
        val artist = formattedArtist(song)
        scope.launch {
            retryManager.submitLastFm(
                usernameHint = st.lastfmUsername,
                artist = artist,
                track = song.title,
                album = song.album.takeIf { it.isNotBlank() && it != "Unknown Album" },
                durationSeconds = durationSeconds,
                timestampSeconds = songStartedAtEpochSec
            )
        }
    }

    private fun formattedArtist(song: Song): String =
        if (currentSettings.lastfmPrimaryArtistOnly) song.artist.primaryArtist() else song.artist

    companion object {
        internal fun computeRequiredPlayMs(
            durationSec: Int,
            delayPercent: Float,
            maxDelaySec: Int
        ): Long {
            val byPercent = (durationSec * delayPercent.coerceIn(0.1f, 1.0f) * 1000f).toLong()
            val byCap = maxDelaySec.coerceIn(30, 300) * 1000L
            return min(byPercent, byCap).coerceAtLeast(1000L)
        }
    }
}
