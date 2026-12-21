package com.torch.launcher.core.terracotta

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit
import java.io.IOException

/**
 * 陶瓦守护进程管理：把 assets 里的静态 BIN 释放到 app 私有目录并以独立进程启动，
 * 通过 `--hmcl <portFile>` 让陶瓦把 HTTP 端口写入文件，客户端据此得到 HTTP 地址。
 *
 * 合规约束（AGPL 例外条款条件②）：
 * - BIN 是官方未修改的静态链接二进制（sha256 见 [BIN_SHA256]），只 exec、不 dlopen、不 JNI 链接；
 * - 客户端经 localhost HTTP 与其交互，UI 明显处署名（见 AboutDocuments）。
 *
 * 设计约束：
 * - 释放文件前校验 sha256，防止 assets 被篡改（不吞异常：校验失败抛 [IOException]）；
 * - 端口文件轮询有上限，超时抛异常而非无限等待；
 * - 进程句柄用 @Volatile 保护，start/stop 幂等。
 */
class TerracottaDaemon(private val context: Context) {

    @Volatile
    private var process: Process? = null

    /** 陶瓦 HTTP 服务地址（端口从 port.json 读取）。 */
    @Volatile
    var httpBase: String? = null
        private set

    /** 启动状态描述，供 UI 显示。 */
    @Volatile
    var status: String = "未启动"
        private set

    private val lastLines = ArrayDeque<String>()

    private val binFile: File
        get() = File(context.filesDir, "terracotta/terracotta")

    private val portFile: File
        get() = File(context.filesDir, "terracotta/port.json")

    /** 释放 BIN 并启动进程；返回 HTTP base（如 http://127.0.0.1:41237）。 */
    suspend fun start(): String = withContext(Dispatchers.IO) {
        httpBase?.let { running -> if (process != null) return@withContext running }

        status = "释放运行时"
        ensureBinReleased()

        status = "启动陶瓦进程"
        portFile.delete()
        val pb = ProcessBuilder(binFile.absolutePath, "--hmcl", portFile.absolutePath)
        pb.redirectErrorStream(true)
        pb.directory(binFile.parentFile)
        val started = pb.start()
        process = started
        drain(started)

        status = "等待 HTTP 端口"
        val port = try {
            waitForPort(timeoutMs = 15_000)
        } catch (t: Throwable) {
            // 端口没等到就别把进程留在后台
            started.destroyForcibly()
            process = null
            status = "启动失败"
            throw t
        }
        val base = "http://127.0.0.1:$port"
        httpBase = base
        status = "已就绪"
        base
    }

    /** 停止陶瓦进程，清理状态。 */
    fun stop() {
        process?.let { p ->
            p.destroy()
            if (!p.waitFor(3, TimeUnit.SECONDS)) p.destroyForcibly()
        }
        process = null
        httpBase = null
        status = "已停止"
    }

    /** 进程是否存活。 */
    fun isAlive(): Boolean = process?.isAlive == true

    /**
     * 把子进程输出抽干。
     * 合并了 stderr 却不读，管道满 64K 后陶瓦会写阻塞、整个进程卡死。
     */
    private fun drain(p: Process) {
        Thread {
            runCatching {
                p.inputStream.bufferedReader().forEachLine { line ->
                    if (line.isNotBlank()) lastLines.addLast(line.take(200))
                }
            }
        }.apply { isDaemon = true }.start()
    }

    /** 从 assets 释放 BIN 到 filesDir，校验 sha256，设可执行位。 */
    private fun ensureBinReleased() {
        binFile.parentFile?.mkdirs()
        val needCopy = !binFile.exists() || !sha256(binFile).equals(BIN_SHA256, ignoreCase = true)
        if (needCopy) {
            context.assets.open("terracotta/terracotta").use { input ->
                binFile.outputStream().use { output -> input.copyTo(output) }
            }
            val actual = sha256(binFile)
            if (!actual.equals(BIN_SHA256, ignoreCase = true)) {
                binFile.delete()
                throw IOException("陶瓦 BIN 校验失败：期望 $BIN_SHA256，实际 $actual")
            }
        }
        if (!binFile.setExecutable(true)) {
            throw IOException("无法设置陶瓦 BIN 可执行位：${binFile.absolutePath}")
        }
    }

    /** 轮询 port.json 直到出现合法端口，超时抛异常。 */
    private fun waitForPort(timeoutMs: Long): Int {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (portFile.exists()) {
                val text = portFile.readText().trim()
                val port = REGEX_PORT.find(text)?.groupValues?.get(1)?.toIntOrNull()
                if (port != null && port in 1..65535) return port
            }
            if (process?.isAlive == false) {
                throw IOException("陶瓦进程意外退出，状态=$status")
            }
            Thread.sleep(200)
        }
        throw IOException("等待陶瓦 HTTP 端口超时（${timeoutMs}ms）")
    }

    private fun sha256(file: File): String {
        val md = java.security.MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(8192)
            var n: Int
            while (input.read(buf).also { n = it } != -1) md.update(buf, 0, n)
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    companion object {
        private const val BIN_SHA256 = "1cc03ed2ccaab8a7b64e8eb375ccfb8c1d4cd28f4c1a242fe3b492522f9f4aad"
        private val REGEX_PORT = Regex("\"port\"\\s*:\\s*(\\d+)")
    }
}
