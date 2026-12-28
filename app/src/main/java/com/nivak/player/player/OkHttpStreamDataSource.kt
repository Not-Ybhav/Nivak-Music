package com.nivak.player.player

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.HttpUtil
import okhttp3.CacheControl
import okhttp3.Call
import okhttp3.Headers
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.io.InputStream
import java.io.InterruptedIOException
import java.util.Collections

/**
 * Media3 [HttpDataSource] backed by OkHttp so ExoPlayer shares the same HTTP/2,
 * TLS, dual-stack IPv4/IPv6 routing, and connection pool as [com.nivak.player.data.ytmusic.YtMusicClient].
 */
class OkHttpStreamDataSource(
    private val callFactory: Call.Factory,
    private val userAgent: String? = null,
    private val defaultRequestProperties: HttpDataSource.RequestProperties? = null
) : BaseDataSource(/* isNetwork = */ true), HttpDataSource {

    private val requestProperties = HttpDataSource.RequestProperties()
    private var dataSpec: DataSpec? = null
    private var response: Response? = null
    private var responseByteStream: InputStream? = null
    private var opened = false
    private var bytesToRead: Long = 0L
    private var bytesRead: Long = 0L
    private var isChunkedGoogleVideo: Boolean = false
    private var currentChunkBytesToRead: Long = 0L
    private var currentChunkBytesRead: Long = 0L

    companion object {
        internal const val GOOGLEVIDEO_CHUNK_BYTES = 512L * 1024L

        internal fun computeGoogleVideoChunkLength(
            requestedPosition: Long,
            requestedLength: Long,
            chunkStart: Long
        ): Long {
            val remainingRequested = if (requestedLength != C.LENGTH_UNSET.toLong()) {
                (requestedLength - (chunkStart - requestedPosition)).coerceAtLeast(0L)
            } else {
                GOOGLEVIDEO_CHUNK_BYTES
            }
            if (requestedLength != C.LENGTH_UNSET.toLong() && remainingRequested <= 0L) return -1L
            return minOf(GOOGLEVIDEO_CHUNK_BYTES, remainingRequested)
        }
    }

    class Factory(
        private val callFactory: Call.Factory,
        private val userAgent: String? = null
    ) : HttpDataSource.Factory {
        private val defaultRequestProperties = HttpDataSource.RequestProperties()

        override fun createDataSource(): HttpDataSource =
            OkHttpStreamDataSource(callFactory, userAgent, defaultRequestProperties)

        override fun setDefaultRequestProperties(defaultRequestProperties: MutableMap<String, String>): HttpDataSource.Factory {
            this.defaultRequestProperties.clearAndSet(defaultRequestProperties)
            return this
        }
    }

    override fun setRequestProperty(name: String, value: String) {
        requestProperties.set(name, value)
    }

    override fun clearRequestProperty(name: String) {
        requestProperties.remove(name)
    }

    override fun clearAllRequestProperties() {
        requestProperties.clear()
    }

    override fun getResponseCode(): Int = response?.code ?: -1

    override fun getResponseHeaders(): Map<String, List<String>> =
        response?.headers?.toMultimap() ?: Collections.emptyMap()

    override fun getUri(): Uri? =
        response?.request?.url?.toString()?.let(Uri::parse) ?: dataSpec?.uri

    override fun open(dataSpec: DataSpec): Long {
        this.dataSpec = dataSpec
        bytesRead = 0L
        bytesToRead = 0L
        currentChunkBytesToRead = 0L
        currentChunkBytesRead = 0L
        val host = dataSpec.uri.host.orEmpty()
        isChunkedGoogleVideo = dataSpec.httpMethod == DataSpec.HTTP_METHOD_GET &&
            host.contains("googlevideo.com", ignoreCase = true)
        transferInitializing(dataSpec)

        if (isChunkedGoogleVideo) {
            val openedChunk = openGoogleVideoChunk(dataSpec, dataSpec.position)
            opened = true
            transferStarted(dataSpec)
            return if (openedChunk < 0L) 0L else bytesToRead
        }

        val request = makeRequest(dataSpec, explicitPosition = dataSpec.position, explicitLength = dataSpec.length)
        val resp: Response = try {
            callFactory.newCall(request).execute()
        } catch (e: IOException) {
            throw HttpDataSource.HttpDataSourceException.createForIOException(
                e,
                dataSpec,
                HttpDataSource.HttpDataSourceException.TYPE_OPEN
            )
        }
        response = resp
        val respBody = resp.body
        responseByteStream = respBody?.byteStream()

        val responseCode = resp.code
        if (!resp.isSuccessful) {
            if (responseCode == 416) {
                val documentSize = HttpUtil.getDocumentSize(resp.header("Content-Range"))
                if (dataSpec.position == documentSize) {
                    opened = true
                    transferStarted(dataSpec)
                    return if (dataSpec.length != C.LENGTH_UNSET.toLong()) dataSpec.length else 0L
                }
            }
            val errorBodyBytes = runCatching { responseByteStream?.readBytes() }.getOrElse { ByteArray(0) } ?: ByteArray(0)
            val headersMap = resp.headers.toMultimap()
            val message = resp.message
            closeConnectionQuietly()
            throw HttpDataSource.InvalidResponseCodeException(
                responseCode,
                message,
                null,
                headersMap,
                dataSpec,
                errorBodyBytes
            )
        }

        val bytesToSkip = if (responseCode == 200 && dataSpec.position != 0L) dataSpec.position else 0L
        bytesToRead = if (dataSpec.length != C.LENGTH_UNSET.toLong()) {
            dataSpec.length
        } else {
            val contentLength = respBody?.contentLength() ?: -1L
            if (contentLength != -1L) contentLength - bytesToSkip else C.LENGTH_UNSET.toLong()
        }

        opened = true
        transferStarted(dataSpec)

        try {
            skipFully(bytesToSkip, dataSpec)
        } catch (e: HttpDataSource.HttpDataSourceException) {
            closeConnectionQuietly()
            throw e
        }
        return bytesToRead
    }

    /**
     * Opens a bounded byte-range chunk (`<= 512 KB`) against `googlevideo.com` because YouTube CDN
     * enforces HTTP 403 on unbounded `GET` requests (both missing `Range` and `Range: bytes=0-`).
     * Returns bytes in this chunk, or `-1L` when [chunkStart] is already at/past document EOF.
     */
    private fun openGoogleVideoChunk(dataSpec: DataSpec, chunkStart: Long): Long {
        closeConnectionQuietly()
        currentChunkBytesRead = 0L
        currentChunkBytesToRead = 0L

        val chunkLen = computeGoogleVideoChunkLength(dataSpec.position, dataSpec.length, chunkStart)
        if (chunkLen <= 0L) {
            return -1L
        }
        val request = makeRequest(dataSpec, explicitPosition = chunkStart, explicitLength = chunkLen)
        val resp: Response = try {
            callFactory.newCall(request).execute()
        } catch (e: IOException) {
            throw HttpDataSource.HttpDataSourceException.createForIOException(
                e,
                dataSpec,
                HttpDataSource.HttpDataSourceException.TYPE_OPEN
            )
        }
        response = resp
        val respBody = resp.body
        responseByteStream = respBody?.byteStream()

        val responseCode = resp.code
        if (!resp.isSuccessful) {
            if (responseCode == 416) {
                val docSize = HttpUtil.getDocumentSize(resp.header("Content-Range"))
                closeConnectionQuietly()
                if (docSize != C.LENGTH_UNSET.toLong() && chunkStart >= docSize) {
                    if (bytesToRead == 0L && chunkStart == dataSpec.position) {
                        bytesToRead = 0L
                    }
                    return -1L
                }
            }
            val errorBodyBytes = runCatching { responseByteStream?.readBytes() }.getOrElse { ByteArray(0) } ?: ByteArray(0)
            val headersMap = resp.headers.toMultimap()
            val message = resp.message
            closeConnectionQuietly()
            throw HttpDataSource.InvalidResponseCodeException(
                responseCode,
                message,
                null,
                headersMap,
                dataSpec,
                errorBodyBytes
            )
        }

        if (responseCode == 200) {
            // Server returned a 200 full body instead of 206 partial — fall back to continuous read
            isChunkedGoogleVideo = false
            val bytesToSkip = if (chunkStart != 0L) chunkStart else 0L
            bytesToRead = if (dataSpec.length != C.LENGTH_UNSET.toLong()) {
                dataSpec.length
            } else {
                val contentLength = respBody?.contentLength() ?: -1L
                if (contentLength != -1L) contentLength - bytesToSkip else C.LENGTH_UNSET.toLong()
            }
            try {
                skipFully(bytesToSkip, dataSpec)
            } catch (e: HttpDataSource.HttpDataSourceException) {
                closeConnectionQuietly()
                throw e
            }
            return bytesToRead
        }

        val docSize = HttpUtil.getDocumentSize(resp.header("Content-Range"))
        val contentLength = respBody?.contentLength() ?: -1L
        currentChunkBytesToRead = if (contentLength > 0L) contentLength else chunkLen
        if (chunkStart == dataSpec.position) {
            bytesToRead = when {
                dataSpec.length != C.LENGTH_UNSET.toLong() -> dataSpec.length
                docSize != C.LENGTH_UNSET.toLong() && docSize >= dataSpec.position -> docSize - dataSpec.position
                else -> C.LENGTH_UNSET.toLong()
            }
        }
        return currentChunkBytesToRead
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        return try {
            readInternal(buffer, offset, length)
        } catch (e: IOException) {
            if (e is HttpDataSource.HttpDataSourceException) throw e
            throw HttpDataSource.HttpDataSourceException.createForIOException(
                e,
                dataSpec ?: DataSpec(Uri.EMPTY),
                HttpDataSource.HttpDataSourceException.TYPE_READ
            )
        }
    }

    override fun close() {
        if (opened) {
            opened = false
            transferEnded()
        }
        closeConnectionQuietly()
        dataSpec = null
    }

    private fun makeRequest(
        dataSpec: DataSpec,
        explicitPosition: Long = dataSpec.position,
        explicitLength: Long = dataSpec.length
    ): Request {
        val url = dataSpec.uri.toString().toHttpUrlOrNull()
            ?: throw HttpDataSource.HttpDataSourceException(
                "Malformed URL: ${dataSpec.uri}",
                dataSpec,
                androidx.media3.common.PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                HttpDataSource.HttpDataSourceException.TYPE_OPEN
            )
        val headersBuilder = Headers.Builder()
        defaultRequestProperties?.snapshot?.forEach { (k, v) -> headersBuilder[k] = v }
        requestProperties.snapshot.forEach { (k, v) -> headersBuilder[k] = v }
        dataSpec.httpRequestHeaders.forEach { (k, v) -> headersBuilder[k] = v }
        if (userAgent != null && headersBuilder["User-Agent"] == null) {
            headersBuilder["User-Agent"] = userAgent
        }
        val rangeHeader = HttpUtil.buildRangeRequestHeader(explicitPosition, explicitLength)
        if (rangeHeader != null) {
            headersBuilder["Range"] = rangeHeader
        }
        if (!dataSpec.isFlagSet(DataSpec.FLAG_ALLOW_GZIP)) {
            headersBuilder["Accept-Encoding"] = "identity"
        }

        val body = when {
            dataSpec.httpBody != null -> dataSpec.httpBody!!.toRequestBody(null)
            dataSpec.httpMethod == DataSpec.HTTP_METHOD_POST -> ByteArray(0).toRequestBody("application/octet-stream".toMediaTypeOrNull())
            else -> null
        }

        return Request.Builder()
            .url(url)
            .headers(headersBuilder.build())
            .method(dataSpec.httpMethodString, body)
            .cacheControl(CacheControl.FORCE_NETWORK)
            .build()
    }

    private fun skipFully(bytesToSkip: Long, dataSpec: DataSpec) {
        if (bytesToSkip == 0L) return
        val stream = responseByteStream ?: return
        var remaining = bytesToSkip
        val skipBuffer = ByteArray(4096)
        try {
            while (remaining > 0) {
                val readSize = minOf(remaining, skipBuffer.size.toLong()).toInt()
                val read = stream.read(skipBuffer, 0, readSize)
                if (Thread.currentThread().isInterrupted) {
                    throw InterruptedIOException()
                }
                if (read == -1) {
                    throw HttpDataSource.HttpDataSourceException(
                        dataSpec,
                        androidx.media3.common.PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE,
                        HttpDataSource.HttpDataSourceException.TYPE_OPEN
                    )
                }
                remaining -= read
                bytesTransferred(read)
            }
        } catch (e: IOException) {
            if (e is HttpDataSource.HttpDataSourceException) throw e
            throw HttpDataSource.HttpDataSourceException.createForIOException(
                e,
                dataSpec,
                HttpDataSource.HttpDataSourceException.TYPE_OPEN
            )
        }
    }

    private fun readInternal(buffer: ByteArray, offset: Int, length: Int): Int {
        if (bytesToRead != C.LENGTH_UNSET.toLong()) {
            val remaining = bytesToRead - bytesRead
            if (remaining <= 0L) return C.RESULT_END_OF_INPUT
            val maxRead = minOf(length.toLong(), remaining).toInt()
            return readMaybeAcrossChunks(buffer, offset, maxRead)
        }
        return readMaybeAcrossChunks(buffer, offset, length)
    }

    private fun readMaybeAcrossChunks(buffer: ByteArray, offset: Int, length: Int): Int {
        if (!isChunkedGoogleVideo) {
            return performRead(buffer, offset, length)
        }
        val spec = dataSpec ?: return C.RESULT_END_OF_INPUT
        if (currentChunkBytesToRead > 0L && currentChunkBytesRead >= currentChunkBytesToRead) {
            val nextStart = spec.position + bytesRead
            val openedNext = openGoogleVideoChunk(spec, nextStart)
            if (openedNext <= 0L) return C.RESULT_END_OF_INPUT
        }
        val stream = responseByteStream ?: return C.RESULT_END_OF_INPUT
        val maxRead = if (currentChunkBytesToRead > 0L) {
            minOf(length.toLong(), (currentChunkBytesToRead - currentChunkBytesRead).coerceAtLeast(1L)).toInt()
        } else {
            length
        }
        val read = stream.read(buffer, offset, maxRead)
        if (read == -1) {
            val nextStart = spec.position + bytesRead
            if (bytesToRead != C.LENGTH_UNSET.toLong() && bytesRead >= bytesToRead) {
                return C.RESULT_END_OF_INPUT
            }
            val openedNext = openGoogleVideoChunk(spec, nextStart)
            if (openedNext <= 0L) return C.RESULT_END_OF_INPUT
            val retryStream = responseByteStream ?: return C.RESULT_END_OF_INPUT
            val retryRead = retryStream.read(buffer, offset, minOf(length.toLong(), openedNext).toInt())
            if (retryRead == -1) return C.RESULT_END_OF_INPUT
            currentChunkBytesRead += retryRead
            bytesRead += retryRead
            bytesTransferred(retryRead)
            return retryRead
        }
        currentChunkBytesRead += read
        bytesRead += read
        bytesTransferred(read)
        return read
    }

    private fun performRead(buffer: ByteArray, offset: Int, length: Int): Int {
        val stream = responseByteStream ?: return C.RESULT_END_OF_INPUT
        val read = stream.read(buffer, offset, length)
        if (read == -1) return C.RESULT_END_OF_INPUT
        bytesRead += read
        bytesTransferred(read)
        return read
    }

    private fun closeConnectionQuietly() {
        runCatching { responseByteStream?.close() }
        runCatching { response?.close() }
        responseByteStream = null
        response = null
    }
}
