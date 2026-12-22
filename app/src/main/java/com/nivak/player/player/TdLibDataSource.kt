package com.nivak.player.player

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import com.nivak.player.data.streaming.TdLibManager
import kotlinx.coroutines.runBlocking
import java.io.IOException
import java.io.RandomAccessFile
import kotlin.math.min

/**
 * Custom Media3 / ExoPlayer [DataSource] that streams arbitrarily large FLAC / WAV / ALAC / MP3
 * files directly from TDLib via chunked byte-range downloads — ZERO 20 MB limit and smooth seeking!
 *
 * URI format: `tdlib://<tdlibFileId>?size=<expectedBytes>`
 */
class TdLibDataSource(
    private val tdLibManager: TdLibManager
) : BaseDataSource(/* isNetwork = */ true) {

    private var currentUri: Uri? = null
    private var fileId: Int = -1
    private var totalSize: Long = C.LENGTH_UNSET.toLong()
    private var position: Long = 0L
    private var bytesRemaining: Long = C.LENGTH_UNSET.toLong()
    private var opened: Boolean = false
    private var raf: RandomAccessFile? = null
    private var openedPath: String? = null

    override fun open(dataSpec: DataSpec): Long {
        val uri = dataSpec.uri
        currentUri = uri
        fileId = uri.host?.toIntOrNull()
            ?: throw IOException("Invalid TDLib URI: missing fileId ($uri)")
        val querySize = uri.getQueryParameter("size")?.toLongOrNull() ?: 0L
        position = dataSpec.position.coerceAtLeast(0L)

        transferInitializing(dataSpec)

        val firstFile = runBlocking {
            tdLibManager.ensureBytesAvailable(
                fileId = fileId,
                offset = position,
                minBytes = INITIAL_WAIT_BYTES,
                chunkLimit = STREAM_CHUNK_BYTES,
                timeoutMs = 25_000L
            )
        } ?: throw IOException("TDLib could not start downloading file $fileId.")

        val knownSize = when {
            firstFile.size > 0L -> firstFile.size
            firstFile.expectedSize > 0L -> firstFile.expectedSize
            querySize > 0L -> querySize
            else -> C.LENGTH_UNSET.toLong()
        }
        totalSize = knownSize

        val localPath = firstFile.local?.path
        if (localPath.isNullOrBlank()) {
            throw IOException("TDLib local file path unavailable for file $fileId.")
        }
        ensureRaf(localPath)

        bytesRemaining = when {
            dataSpec.length != C.LENGTH_UNSET.toLong() -> dataSpec.length
            totalSize != C.LENGTH_UNSET.toLong() -> (totalSize - position).coerceAtLeast(0L)
            else -> C.LENGTH_UNSET.toLong()
        }

        opened = true
        transferStarted(dataSpec)
        return bytesRemaining
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (bytesRemaining == 0L) return C.RESULT_END_OF_INPUT

        val toReadLong = if (bytesRemaining == C.LENGTH_UNSET.toLong()) {
            length.toLong()
        } else {
            min(length.toLong(), bytesRemaining)
        }
        val toRead = toReadLong.coerceAtLeast(1L).toInt()
        val waitBytes = min(toRead.toLong(), READ_WAIT_MIN_BYTES)

        val tdFile = runBlocking {
            tdLibManager.ensureBytesAvailable(
                fileId = fileId,
                offset = position,
                minBytes = waitBytes,
                chunkLimit = STREAM_CHUNK_BYTES,
                timeoutMs = 25_000L
            )
        } ?: throw IOException("TDLib read stalled for file $fileId at offset $position.")

        val localPath = tdFile.local?.path
        if (localPath.isNullOrBlank()) {
            throw IOException("TDLib local file path disappeared for file $fileId.")
        }
        val reader = ensureRaf(localPath)
        val fileLen = reader.length()
        if (position >= fileLen && tdFile.local.isDownloadingCompleted) {
            return C.RESULT_END_OF_INPUT
        }

        val avail = (tdFile.local.downloadOffset + tdFile.local.downloadedPrefixSize - position)
            .let { if (tdFile.local.isDownloadingCompleted) fileLen - position else it }
            .coerceAtLeast(0L)
        if (avail == 0L) {
            return if (tdFile.local.isDownloadingCompleted) C.RESULT_END_OF_INPUT else 0
        }

        val safeCount = min(toRead.toLong(), avail).toInt()
        reader.seek(position)
        val readNow = reader.read(buffer, offset, safeCount)
        if (readNow == -1) return C.RESULT_END_OF_INPUT

        position += readNow
        if (bytesRemaining != C.LENGTH_UNSET.toLong()) {
            bytesRemaining = (bytesRemaining - readNow).coerceAtLeast(0L)
        }
        bytesTransferred(readNow)
        return readNow
    }

    override fun getUri(): Uri? = currentUri

    override fun close() {
        currentUri = null
        runCatching { raf?.close() }
        raf = null
        openedPath = null
        if (opened) {
            opened = false
            transferEnded()
        }
    }

    private fun ensureRaf(path: String): RandomAccessFile {
        val existing = raf
        if (existing != null && openedPath == path) return existing
        runCatching { existing?.close() }
        return RandomAccessFile(path, "r").also {
            raf = it
            openedPath = path
        }
    }

    class Factory(private val tdLibManager: TdLibManager) : DataSource.Factory {
        override fun createDataSource(): DataSource = TdLibDataSource(tdLibManager)
    }

    companion object {
        private const val INITIAL_WAIT_BYTES = 128L * 1024L
        private const val READ_WAIT_MIN_BYTES = 64L * 1024L
        private const val STREAM_CHUNK_BYTES = 2L * 1024L * 1024L
    }
}
