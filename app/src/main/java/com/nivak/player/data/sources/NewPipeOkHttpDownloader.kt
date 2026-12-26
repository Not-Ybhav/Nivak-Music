package com.nivak.player.data.sources

import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import java.util.concurrent.TimeUnit

/**
 * Clean OkHttp-backed [Downloader] for NewPipeExtractor.
 *
 * Keeps bounded timeouts so a single slow YouTube request fails fast, handles 429
 * rate-limiting as [ReCaptchaException], and short-circuits `/youtubei/v1/next`
 * during stream extraction since up-next queues are fetched separately.
 */
class NewPipeOkHttpDownloader(
    client: OkHttpClient = defaultHttpClient()
) : Downloader() {

    private val httpClient: OkHttpClient = client

    override fun execute(request: Request): Response {
        val url = request.url()
        if (url.contains("/youtubei/v1/next")) {
            return Response(200, "OK", emptyMap(), EMPTY_NEXT_RESPONSE, url)
        }

        val reqBuilder = okhttp3.Request.Builder()
            .url(url)
            .method(request.httpMethod(), request.dataToSend()?.toRequestBody())

        var hasUserAgent = false
        request.headers().forEach { (name, values) ->
            if (name.equals("User-Agent", ignoreCase = true) && values.isNotEmpty()) {
                hasUserAgent = true
            }
            if (values.size == 1) {
                reqBuilder.header(name, values.first())
            } else if (values.size > 1) {
                reqBuilder.removeHeader(name)
                values.forEach { reqBuilder.addHeader(name, it) }
            }
        }
        if (!hasUserAgent) {
            reqBuilder.header("User-Agent", CHROME_USER_AGENT)
        }

        httpClient.newCall(reqBuilder.build()).execute().use { resp ->
            if (resp.code == 429) {
                throw ReCaptchaException("YouTube rate limit (HTTP 429)", url)
            }
            val body = resp.body?.string()
            return Response(
                resp.code,
                resp.message,
                resp.headers.toMultimap(),
                body,
                resp.request.url.toString()
            )
        }
    }

    companion object {
        private const val CHROME_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

        private const val EMPTY_NEXT_RESPONSE =
            """{"responseContext":{},"contents":{},"currentVideoEndpoint":{},"trackingParams":""}"""

        fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectionPool(ConnectionPool(4, 30, TimeUnit.SECONDS))
            .pingInterval(10, TimeUnit.SECONDS)
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .callTimeout(20, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }
}
