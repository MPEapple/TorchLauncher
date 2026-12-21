package com.torch.launcher.core.runtime

import android.content.Context
import com.torch.launcher.core.Defaults
import com.torch.launcher.core.FileName
import com.torch.launcher.core.util.Paths
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.tukaani.xz.XZInputStream

class JreManager(
    private val ctx: Context,
    private val paths: Paths,
) {

    private val bundled = linkedSetOf(8, 17, 21, 25)

    fun resolve(major: Int): Int = when {
        bundled.contains(major) -> major
        major <= 8 -> 8
        major <= 17 -> 17
        major <= 21 -> 21
        else -> 25
    }

    fun home(major: Int): File = File(paths.runtime, "jre${resolve(major)}")

    fun runtimeHome(): File? {
        val candidates = bundled.sortedDescending().map { home(it) }
        return candidates.firstOrNull { File(it, "bin/java").isFile }
    }

    fun javaBinaryFor(major: Int): File? {
        val bin = File(home(major), "bin/java")
        return if (bin.isFile) bin else null
    }

    fun isInstalled(major: Int): Boolean {
        val h = home(major)
        return File(h, FileName.JRE_INSTALLED_FLAG).isFile && File(h, FileName.JRE_RELEASE).isFile
    }

    suspend fun ensure(major: Int, onProgress: (Float) -> Unit = {}): File =
        withContext(Dispatchers.IO) {
            val m = resolve(major)
            val dest = home(m)
            if (isInstalled(m)) return@withContext dest

            dest.mkdirs()
            val parts = listOf("universal.tar.xz", "bin-arm64.tar.xz")
            parts.forEachIndexed { idx, part ->
                val assetPath = "runtime/java/jre$m/$part"
                ctx.assets.open(assetPath).use { raw ->
                    XZInputStream(raw.buffered(Defaults.DOWNLOAD_BUFFER_BYTES)).use { xz ->
                        TarArchiveInputStream(xz).use { tar ->
                            extract(tar, dest, base = (idx + 1).toFloat() / parts.size) { inner ->
                                onProgress((idx + (inner.coerceIn(0f, 1f))) / parts.size)
                            }
                        }
                    }
                }
            }
            File(dest, ".installed").writeText(m.toString())
            onProgress(1f)
            dest
        }

    private fun extract(
        tar: TarArchiveInputStream,
        dest: File,
        base: Float,
        onProgress: (Float) -> Unit,
    ) {
        var entry = tar.nextEntry
        var files = 0
        while (entry != null) {
            val name = entry.name.trimStart('/', '.').replace("..", "")
            if (name.isNotEmpty()) {
                val out = File(dest, name)

                if (!out.canonicalPath.startsWith(dest.canonicalPath)) {
                    entry = tar.nextEntry
                    continue
                }
                if (entry.isDirectory) {
                    out.mkdirs()
                } else if (entry.isSymbolicLink) {
                    // JRE 包里的符号链接都是 legal/ 下的许可证文档，跳过不影响 java 运行。
                    // 真正的可执行文件和 .so 在 bin-arm64.tar.xz 里，都是普通文件。
                    // 这里不建链接：Android 私有目录建 symlink 可能失败，且链接目标可能排在后面。
                    out.parentFile?.mkdirs()
                } else {
                    out.parentFile?.mkdirs()
                    out.outputStream().buffered(Defaults.DOWNLOAD_BUFFER_BYTES).use { os -> tar.copyTo(os) }
                    if (entry.mode and 0b001_000_000 != 0) out.setExecutable(true)
                }
                files++
                if (files % 200 == 0) onProgress((files / 1500f).coerceAtMost(0.99f) * base)
            }
            entry = tar.nextEntry
        }
    }
}
