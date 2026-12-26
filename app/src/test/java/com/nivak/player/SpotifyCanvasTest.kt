package com.nivak.player

import com.nivak.player.data.canvas.SpotifyCanvasClient
import com.nivak.player.data.canvas.SpotifyCanvasLookupStatus
import com.nivak.player.data.canvas.SpotifyCredentialStore
import com.nivak.player.domain.model.AppSettings
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import javax.crypto.KeyGenerator

class SpotifyCanvasTest {

    @Test
    fun settingsDefaultToCanvasDisabledAndAutoHideEnabled() {
        val defaults = AppSettings()
        assertTrue(defaults.spotifyCanvasDisabled)
        assertFalse(defaults.spotifyCanvasPrioritize)
        assertTrue(defaults.spotifyCanvasAutoHideControls)
    }

    @Test
    fun encryptsAndDecryptsSpDcWithoutStoringPlaintext() {
        val keyGen = KeyGenerator.getInstance("AES").apply { init(256) }
        val key = keyGen.generateKey()
        val raw = "sp_dc=AQB_TEST_SECRET_COOKIE_123456; Path=/; HttpOnly"
        val normalized = SpotifyCredentialStore.normalizeSpDcInput(raw)
        assertEquals("AQB_TEST_SECRET_COOKIE_123456", normalized)

        val encrypted = SpotifyCredentialStore.encryptWithKey(normalized.toByteArray(Charsets.UTF_8), key)
        assertFalse(String(encrypted, Charsets.UTF_8).contains("AQB_TEST_SECRET_COOKIE_123456"))

        val decrypted = String(SpotifyCredentialStore.decryptWithKey(encrypted, key), Charsets.UTF_8)
        assertEquals("AQB_TEST_SECRET_COOKIE_123456", decrypted)
    }

    @Test
    fun restrictsRequestsStrictlyToSpotifyHosts() {
        assertTrue(SpotifyCanvasClient.isAllowedSpotifyHost("https://open.spotify.com/api/token"))
        assertTrue(SpotifyCanvasClient.isAllowedSpotifyHost("https://api-partner.spotify.com/pathfinder/v2/query"))
        assertTrue(SpotifyCanvasClient.isAllowedSpotifyHost("https://api.spotify.com/v1/search?q=test"))
        assertTrue(SpotifyCanvasClient.isAllowedSpotifyHost("https://clienttoken.spotify.com/v1/clienttoken"))
        assertFalse(SpotifyCanvasClient.isAllowedSpotifyHost("https://spotify.com.evil.org/api/token"))
        assertFalse(SpotifyCanvasClient.isAllowedSpotifyHost("https://example.com/steal"))
    }

    @Test
    fun derivesV61TotpSecretAndGeneratesSixDigitOtp() {
        val secretBytes = SpotifyCanvasClient.deriveTotpSecretBytes(",7/*F(\"rLJ2oxaKL^f+E1xvP@N")
        val otp = SpotifyCanvasClient.generateSpotifyTotp(
            epochSeconds = 1_760_000_000L,
            secretBytes = secretBytes
        )
        assertEquals(6, otp.length)
        assertTrue(otp.all { it.isDigit() })
    }

    @Test
    fun resolvesSongWithCanvasAndSongWithoutCanvasAndExpiredLogin() {
        var lastPathfinderOp: String? = null
        var lastPathfinderHash: String? = null
        val jsonType = "application/json; charset=utf-8".toMediaType()

        val client = SpotifyCanvasClient(
            okHttp = OkHttpClient.Builder()
                .addInterceptor { chain ->
                    val req = chain.request()
                    val path = req.url.encodedPath
                    val (code, bodyText) = when (path) {
                        "/api/server-time" -> 200 to """{"serverTime":1760000000}"""
                        "/api/token" -> {
                            val cookie = req.header("Cookie").orEmpty()
                            val ver = req.url.queryParameter("totpVer")
                            when {
                                ver != "61" -> 400 to """{"error":{"message":"Invalid TOTP"}}"""
                                cookie.contains("EXPIRED_COOKIE") -> 401 to """{"isAnonymous":true}"""
                                else -> 200 to """{"clientId":"web_client_1","accessToken":"tok_abc","accessTokenExpirationTimestampMs":4070908800000,"isAnonymous":false}"""
                            }
                        }
                        "/v1/clienttoken" -> 200 to """{"granted_token":{"token":"ct_xyz","expires_after_seconds":3600}}"""
                        "/pathfinder/v2/query" -> {
                            val buf = Buffer()
                            req.body?.writeTo(buf)
                            val reqJson = SpotifyCanvasClient.parseJsonObject(buf.readUtf8()) ?: emptyMap()
                            val op = reqJson["operationName"] as? String
                            val ext = reqJson["extensions"] as? Map<*, *>
                            val pq = ext?.get("persistedQuery") as? Map<*, *>
                            val hash = pq?.get("sha256Hash") as? String
                            val vars = reqJson["variables"] as? Map<*, *>
                            if (op == "searchSuggestions") {
                                val query = (vars?.get("query") as? String).orEmpty()
                                val itemJson = if (query.contains("As It Was", ignoreCase = true)) {
                                    """
                                    {"item":{"__typename":"TrackResponseWrapper","data":{
                                      "id":"4Dvkj6JhhA12EX05fT7y2e",
                                      "name":"As It Was",
                                      "uri":"spotify:track:4Dvkj6JhhA12EX05fT7y2e",
                                      "duration":{"totalMilliseconds":167303},
                                      "albumOfTrack":{"name":"Harry's House"},
                                      "artists":{"items":[{"profile":{"name":"Harry Styles"}}]}
                                    }}}
                                    """.trimIndent()
                                } else {
                                    """
                                    {"item":{"__typename":"TrackResponseWrapper","data":{
                                      "id":"7NoCanvasTrackId00001",
                                      "name":"No Canvas Song",
                                      "uri":"spotify:track:7NoCanvasTrackId00001",
                                      "duration":{"totalMilliseconds":210000},
                                      "albumOfTrack":{"name":"Acoustic Sessions"},
                                      "artists":{"items":[{"profile":{"name":"Indie Artist"}}]}
                                    }}}
                                    """.trimIndent()
                                }
                                200 to """{"data":{"searchV2":{"topResultsV2":{"itemsV2":[$itemJson]}}}}"""
                            } else {
                                lastPathfinderOp = op
                                lastPathfinderHash = hash
                                val trackUri = (vars?.get("trackUri") as? String).orEmpty()
                                val resp = if (trackUri == "spotify:track:4Dvkj6JhhA12EX05fT7y2e") {
                                    """{"data":{"trackUnion":{"canvas":{"url":"https://canvaz.scdn.co/upload/artist/as_it_was.mp4"}}}}"""
                                } else {
                                    """{"data":{"trackUnion":{"canvas":null}}}"""
                                }
                                200 to resp
                            }
                        }
                        else -> 404 to "{}"
                    }
                    Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(code)
                        .message(if (code == 200) "OK" else "Error")
                        .body(bodyText.toResponseBody(jsonType))
                        .build()
                }
                .build()
        )

        // 1. Song WITH a Canvas
        val withCanvas = client.resolveCanvasForSong(
            spDcCookie = "VALID_COOKIE",
            title = "As It Was",
            artist = "Harry Styles",
            album = "Harry's House",
            durationMs = 167_000L
        )
        assertEquals(SpotifyCanvasLookupStatus.FOUND, withCanvas.status)
        assertEquals("spotify:track:4Dvkj6JhhA12EX05fT7y2e", withCanvas.trackUri)
        assertEquals("https://canvaz.scdn.co/upload/artist/as_it_was.mp4", withCanvas.canvasUrl)
        assertEquals("canvas", lastPathfinderOp)
        assertEquals(SpotifyCanvasClient.PATHFINDER_CANVAS_HASH, lastPathfinderHash)

        // 2. Song WITHOUT a Canvas -> returns NOT_FOUND cleanly for fallback
        val withoutCanvas = client.resolveCanvasForSong(
            spDcCookie = "VALID_COOKIE",
            title = "No Canvas Song",
            artist = "Indie Artist",
            album = "Acoustic Sessions",
            durationMs = 210_000L
        )
        assertEquals(SpotifyCanvasLookupStatus.NOT_FOUND, withoutCanvas.status)
        assertNull(withoutCanvas.canvasUrl)

        // 3. Expired cookie -> EXPIRED status so UI displays "Login expired"
        client.invalidateSession()
        val expired = client.resolveCanvasForSong(
            spDcCookie = "EXPIRED_COOKIE",
            title = "As It Was",
            artist = "Harry Styles",
            album = "Harry's House",
            durationMs = 167_000L
        )
        assertEquals(SpotifyCanvasLookupStatus.EXPIRED, expired.status)
        assertNull(expired.canvasUrl)
    }
}
