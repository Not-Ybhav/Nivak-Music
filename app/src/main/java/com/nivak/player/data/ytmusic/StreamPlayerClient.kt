package com.nivak.player.data.ytmusic

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.services.youtube.YoutubeParsingHelper
import java.util.Locale

/**
 * Matches a `googlevideo.com` URL's embedded client parameters (`c=` / `cver=`)
 * to the exact HTTP request headers that client uses when fetching media bytes.
 *
 * Sending mismatched headers (or missing `User-Agent`, or sending `Origin`/`Referer`
 * on native mobile/VR/visionOS clients) triggers HTTP 403 refusals or heavy throttling.
 */
data class StreamPlayerClient(
    val clientName: String,
    val clientVersion: String,
    val userAgent: String,
    val origin: String? = null
) {
    val referer: String? get() = origin?.let { "$it/" }

    fun mediaHeaders(): Map<String, String> = buildMap {
        put("User-Agent", userAgent)
        origin?.let { put("Origin", it) }
        referer?.let { put("Referer", it) }
    }

    companion object {
        internal const val YOUTUBE_ORIGIN = "https://www.youtube.com"
        internal const val MUSIC_ORIGIN = "https://music.youtube.com"

        private const val DESKTOP_CHROME_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/141.0.0.0 Safari/537.36"

        val IOS_21 = StreamPlayerClient(
            clientName = "IOS",
            clientVersion = "21.26.4",
            userAgent = "com.google.ios.youtube/21.26.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)"
        )

        val IOS_21_RECENT = StreamPlayerClient(
            clientName = "IOS",
            clientVersion = "21.29.1",
            userAgent = "com.google.ios.youtube/21.29.1 (iPhone16,2; U; CPU iOS 18_5 like Mac OS X;)"
        )

        val IOS_20 = StreamPlayerClient(
            clientName = "IOS",
            clientVersion = "20.10.4",
            userAgent = "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)"
        )

        val ANDROID_21 = StreamPlayerClient(
            clientName = "ANDROID",
            clientVersion = "21.26.364",
            userAgent = "com.google.android.youtube/21.26.364 " +
                "(Linux; U; Android 15; en_US; Pixel 9 Pro; Build/AP4A.250205.002; Cronet/132.0.6834.79) gzip"
        )

        val ANDROID_20 = StreamPlayerClient(
            clientName = "ANDROID",
            clientVersion = "20.10.38",
            userAgent = "com.google.android.youtube/20.10.38 (Linux; U; Android 14; gzip)"
        )

        val ANDROID_MUSIC = StreamPlayerClient(
            clientName = "ANDROID_MUSIC",
            clientVersion = "8.39.42",
            userAgent = "com.google.android.apps.youtube.music/8.39.42 " +
                "(Linux; U; Android 15; en_US; Pixel 9 Pro; Build/AP4A.250205.002) gzip"
        )

        val ANDROID_VR_165 = StreamPlayerClient(
            clientName = "ANDROID_VR",
            clientVersion = "1.65.10",
            userAgent = "com.google.android.apps.youtube.vr.oculus/1.65.10 " +
                "(Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip"
        )

        val ANDROID_VR_143 = StreamPlayerClient(
            clientName = "ANDROID_VR",
            clientVersion = "1.43.32",
            userAgent = "com.google.android.apps.youtube.vr.oculus/1.43.32 " +
                "(Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip"
        )

        val TVHTML5 = StreamPlayerClient(
            clientName = "TVHTML5",
            clientVersion = "7.20260707.07.00",
            userAgent = "Mozilla/5.0(SMART-TV; Linux; Tizen 4.0.0.2) AppleWebkit/605.1.15 " +
                "(KHTML, like Gecko) SamsungBrowser/9.2 TV Safari/605.1.15",
            origin = YOUTUBE_ORIGIN
        )

        val WEB_REMIX = StreamPlayerClient(
            clientName = "WEB_REMIX",
            clientVersion = "1.20260707.12.00",
            userAgent = DESKTOP_CHROME_UA,
            origin = MUSIC_ORIGIN
        )

        val WEB = StreamPlayerClient(
            clientName = "WEB",
            clientVersion = "2.20260708.00.00",
            userAgent = DESKTOP_CHROME_UA,
            origin = YOUTUBE_ORIGIN
        )

        private const val FALLBACK_VISIONOS_UA =
            "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 " +
                "(KHTML, like Gecko) Version/18.0 Safari/605.1.15"

        fun visionOs(version: String? = null): StreamPlayerClient {
            val ua = runCatching {
                YoutubeParsingHelper.getVisionOsUserAgent(NewPipe.getPreferredLocalization())
            }.getOrNull()?.takeIf { it.isNotBlank() } ?: FALLBACK_VISIONOS_UA
            return StreamPlayerClient(
                clientName = "VISIONOS",
                clientVersion = version?.takeIf { it.isNotBlank() } ?: "0.1",
                userAgent = ua
            )
        }

        fun forStreamUrl(url: String): StreamPlayerClient {
            val parsed = url.toHttpUrlOrNull() ?: return IOS_21
            val client = parsed.queryParameter("c")?.uppercase(Locale.ROOT) ?: return IOS_21
            val version = parsed.queryParameter("cver")
            return when {
                client == "VISIONOS" -> visionOs(version)
                client == "ANDROID_VR" -> if (version == ANDROID_VR_143.clientVersion) ANDROID_VR_143 else ANDROID_VR_165
                client == "ANDROID_MUSIC" -> ANDROID_MUSIC
                client.startsWith("ANDROID") -> if (version == ANDROID_20.clientVersion) ANDROID_20 else ANDROID_21
                client.startsWith("IOS") -> when (version) {
                    IOS_21_RECENT.clientVersion -> IOS_21_RECENT
                    IOS_20.clientVersion -> IOS_20
                    else -> IOS_21
                }
                client.startsWith("TVHTML5") -> TVHTML5
                client == "WEB_REMIX" -> WEB_REMIX
                client.startsWith("WEB") || client == "MWEB" -> WEB
                else -> IOS_21
            }
        }

        /** Maximum reliable single-request byte range for a `googlevideo.com` URL's client. */
        fun maxRangeBytesFor(url: String): Long {
            val parsed = url.toHttpUrlOrNull() ?: return Long.MAX_VALUE
            if (!parsed.host.endsWith("googlevideo.com", ignoreCase = true)) return Long.MAX_VALUE
            val client = parsed.queryParameter("c")?.uppercase(Locale.ROOT)
            return if (client == "ANDROID_VR" || client?.startsWith("TVHTML5_SIMPLY") == true) {
                NARROW_RANGE_BYTES
            } else {
                DEFAULT_RANGE_BYTES
            }
        }

        private const val NARROW_RANGE_BYTES = 512L * 1024L
        private const val DEFAULT_RANGE_BYTES = 1024L * 1024L
    }
}
