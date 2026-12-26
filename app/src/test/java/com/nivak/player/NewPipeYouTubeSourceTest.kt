package com.nivak.player

import android.content.Context
import com.nivak.player.data.sources.MusicSourceException
import com.nivak.player.data.sources.YouTubeMusicSource
import com.nivak.player.data.ytmusic.OnlineSearchFilter
import com.nivak.player.data.ytmusic.YtMusicAuthStore
import com.nivak.player.data.ytmusic.YtMusicClient
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Verifies the built-in [YouTubeMusicSource] powered by NewPipeExtractor:
 *  - Unit checks on invalid IDs & stream invalidation
 *  - Real live search + track metadata extraction + playable audio byte-range verification
 */
class NewPipeYouTubeSourceTest {

    private fun createSource(): YouTubeMusicSource {
        // YtMusicAuthStore only reads SharedPreferences if Context is accessed;
        // provide an isolated no-op YtMusicAuthStore via reflection or standard test context if needed.
        val tempClient = YtMusicClient(authStore = TestAuthStore.instance())
        return YouTubeMusicSource(tempClient)
    }

    @Test
    fun `invalid video id fails with MusicSourceException Unavailable`() = runBlocking {
        val source = createSource()
        val res = source.resolvePlaybackStream("not_valid_id")
        assertTrue(res.isFailure)
        assertTrue(res.exceptionOrNull() is MusicSourceException.Unavailable)
    }

    @Test
    fun `live NewPipeExtractor search, track details, and audio stream playback read`() = runBlocking {
        val source = createSource()

        // 1. Live search
        val searchRes = source.search("reha vanshh", OnlineSearchFilter.SONGS)
        assertTrue("Search should succeed: ${searchRes.exceptionOrNull()}", searchRes.isSuccess)
        val songs = searchRes.getOrThrow().songs
        println("LIVE SEARCH RESULTS (${songs.size}):")
        songs.take(3).forEach {
            println("  - [${it.id}] ${it.title} by ${it.artist} (${it.durationSec}s)")
        }
        assertTrue("Should find at least 1 song", songs.isNotEmpty())

        val firstSong = songs.first()

        // 2. Live track details
        val detailsRes = source.getTrackDetails(firstSong.id)
        assertTrue("Details should succeed: ${detailsRes.exceptionOrNull()}", detailsRes.isSuccess)
        val details = detailsRes.getOrThrow()
        println("TRACK DETAILS: title='${details.title}', artist='${details.artist}', dur=${details.durationSec}s, streams=${details.alternateStreamsCount}")

        // 3. Live playback stream resolution
        val streamRes = source.resolvePlaybackStream(firstSong.id)
        assertTrue("Playback stream should resolve: ${streamRes.exceptionOrNull()}", streamRes.isSuccess)
        val stream = streamRes.getOrThrow()
        println("RESOLVED STREAM: codec=${stream.codec}, mime=${stream.mimeType}, bitrate=${stream.bitrateKbps}kbps, expired=${stream.isExpired()}")

        // 4. Read real audio bytes (Range 0..16383) to prove ExoPlayer can stream it
        val http = OkHttpClient.Builder().callTimeout(15, TimeUnit.SECONDS).build()
        val req = Request.Builder()
            .url(stream.url)
            .header("Range", "bytes=0-16383")
            .apply { stream.headers.forEach { (k, v) -> header(k, v) } }
            .build()
        val (code, bytesRead, ctype) = http.newCall(req).execute().use { resp ->
            val bytes = resp.body?.bytes() ?: ByteArray(0)
            Triple(resp.code, bytes.size, resp.header("Content-Type").orEmpty())
        }
        println("AUDIO BYTE PROBE: HTTP=$code, bytes=$bytesRead, contentType=$ctype")
        assertTrue("Should receive HTTP 200 or 206, got $code", code == 200 || code == 206)
        assertTrue("Should receive real audio bytes, got $bytesRead", bytesRead > 1000)

        // 5. Expired/invalidated link recovery check
        source.invalidateStream(firstSong.id)
        val refreshed = source.resolvePlaybackStream(firstSong.id, forceRefresh = true)
        assertTrue("Force refresh after invalidation should resolve fresh link", refreshed.isSuccess)
    }

    private object TestAuthStore {
        fun instance(): YtMusicAuthStore {
            val unsafeClass = Class.forName("sun.misc.Unsafe")
            val f = unsafeClass.getDeclaredField("theUnsafe").apply { isAccessible = true }
            val unsafe = f.get(null)
            val inst = unsafeClass.getMethod("allocateInstance", Class::class.java)
                .invoke(unsafe, YtMusicAuthStore::class.java) as YtMusicAuthStore
            // Initialize both _session and session StateFlow cleanly
            val flow = kotlinx.coroutines.flow.MutableStateFlow(com.nivak.player.data.ytmusic.YtMusicSession())
            val backingField = YtMusicAuthStore::class.java.getDeclaredField("_session").apply { isAccessible = true }
            backingField.set(inst, flow)
            val exposedField = YtMusicAuthStore::class.java.getDeclaredField("session").apply { isAccessible = true }
            exposedField.set(inst, flow)
            return inst
        }
    }
}
