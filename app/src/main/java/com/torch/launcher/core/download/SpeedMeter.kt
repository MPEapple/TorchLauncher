package com.torch.launcher.core.download

import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicLong

/**
 * 下载测速：用环形缓冲存最近若干次采样的累计字节数和时间戳，
 * 取窗口首尾的差值算瞬时速度，避免单次采样抖动导致速度跳变。
 * 多线程只累加 total，采样时读快照，所以 add 用原子量即可。
 */
class SpeedMeter(private val windowMillis: Long = DEFAULT_WINDOW) {

    private val samples = LongArray(SAMPLE_COUNT)
    private val stamps = LongArray(SAMPLE_COUNT)
    private var cursor = 0
    private val total = AtomicLong(0)

    fun add(bytes: Long) {
        if (bytes <= 0) return
        total.addAndGet(bytes)
    }

    fun sample(now: Long = System.currentTimeMillis()): Long {
        samples[cursor] = total.get()
        stamps[cursor] = now
        cursor = (cursor + 1) % SAMPLE_COUNT

        val oldest = (cursor) % SAMPLE_COUNT
        val dt = now - stamps[oldest]
        if (dt <= 0) return 0
        val db = total.get() - samples[oldest]
        return if (db <= 0) 0 else (db * 1000 / dt)
    }

    fun totalBytes(): Long = total.get()

    fun reset() {
        total.set(0)
        samples.fill(0)
        stamps.fill(0)
        cursor = 0
    }

    companion object {
        private const val SAMPLE_COUNT = 8
        private const val DEFAULT_WINDOW = 1000L
    }
}

object Checksum {

    enum class Algo(val jdkName: String) {
        Sha1("SHA-1"),
        Sha256("SHA-256"),
        Md5("MD5"),
    }

    fun of(file: java.io.File, algo: Algo): String {
        val md = MessageDigest.getInstance(algo.jdkName)
        file.inputStream().use { input ->
            val buf = ByteArray(BUFFER)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    fun matches(file: java.io.File, expected: String?, algo: Algo = Algo.Sha1): Boolean {
        if (expected.isNullOrBlank()) return true
        if (!file.isFile) return false
        return of(file, algo).equals(expected, ignoreCase = true)
    }

    private const val BUFFER = 64 * 1024
}
