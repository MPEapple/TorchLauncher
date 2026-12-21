package com.torch.launcher.core.download

import com.torch.launcher.core.CoreMessages
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

class FileDownloader(
    private val client: OkHttpClient,
) {

    suspend fun download(
        mirrors: List<String>,
        target: File,
        expectedSha1: String? = null,
        expectSize: Long = 0,
        onProgress: (Long) -> Unit = {},
    ) = withContext(Dispatchers.IO) {
        if (target.isFile && target.length() > 0) {
            if (expectSize <= 0 || target.length() == expectSize) {
                if (Checksum.matches(target, expectedSha1)) return@withContext
                target.delete()
            } else {
                target.delete()
            }
        }

        target.parentFile?.mkdirs()
        var last: Throwable? = null

        for (url in mirrors) {
            try {
                fetch(url, target, onProgress)
                if (!Checksum.matches(target, expectedSha1)) {
                    target.delete()
                    throw IOException(CoreMessages.checksumMismatch(target.name))
                }
                return@withContext
            } catch (c: CancellationException) {
                throw c
            } catch (t: Throwable) {
                last = t
            }
        }
        throw last ?: IOException(CoreMessages.ALL_MIRRORS_FAILED)
    }

    private suspend fun fetch(url: String, target: File, onProgress: (Long) -> Unit) {
        val part = File(target.absolutePath + PART_SUFFIX)
        var attempt = 0

        while (true) {
            val have = if (part.isFile) part.length() else 0L
            try {
                val got = stream(url, part, have, onProgress)
                if (got < 0) {
                    attempt++
                    if (attempt > MAX_RETRY) {
                        part.delete()
                        throw IOException(CoreMessages.INCOMPLETE_DOWNLOAD)
                    }
                    delay(backoff(attempt))
                    continue
                }
                if (part.renameTo(target)) return
                part.inputStream().use { input ->
                    target.outputStream().use { out -> input.copyTo(out, BUFFER) }
                }
                part.delete()
                return
            } catch (c: CancellationException) {
                throw c
            } catch (t: Throwable) {
                attempt++
                if (attempt > MAX_RETRY) throw t
                delay(backoff(attempt))
            }
        }
    }

    private fun stream(url: String, part: File, have: Long, onProgress: (Long) -> Unit): Long {
        val builder = Request.Builder().url(url)
        if (have > 0) builder.header("Range", "bytes=$have-")

        client.newCall(builder.build()).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException(CoreMessages.httpStatus(resp.code, url))
            val body = resp.body ?: throw IOException(CoreMessages.emptyBody(url))

            val resuming = resp.code == 206 && have > 0
            if (have > 0 && !resuming) {
                part.delete()
                onProgress(-have)
            }

            RandomAccessFile(part, "rw").use { raf ->
                raf.seek(if (resuming) have else 0L)
                body.byteStream().use { input ->
                    val buf = ByteArray(BUFFER)
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        raf.write(buf, 0, n)
                        onProgress(n.toLong())
                    }
                }
            }

            val expected = body.contentLength()
            val total = if (resuming) have + expected else expected
            if (expected >= 0 && part.length() < total) return -1
        }
        return part.length()
    }

    companion object {
        private const val BUFFER = 64 * 1024
        private const val MAX_RETRY = 4
        private const val PART_SUFFIX = ".part"

        fun backoff(attempt: Int): Long = (1L shl attempt.coerceAtMost(5)) * 400L
    }
}
