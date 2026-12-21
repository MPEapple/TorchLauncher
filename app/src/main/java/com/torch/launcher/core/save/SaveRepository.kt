package com.torch.launcher.core.save

import com.torch.launcher.core.CoreMessages
import com.torch.launcher.core.DirName
import com.torch.launcher.core.util.Paths
import java.io.File
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class SaveRepository(
    private val paths: Paths,
    private val cacheDir: File,
) {

    data class World(
        val dir: File,
        val name: String,
        val lastModified: Long,
        val sizeBytes: Long,

        val info: LevelData.Info? = null,
    )

    private fun dir(instanceId: String): File =
        File(paths.instanceGame(instanceId), DirName.SAVES).apply { mkdirs() }

    fun list(instanceId: String): List<World> =
        dir(instanceId).listFiles()
            ?.filter { it.isDirectory }
            ?.map {
                World(
                    dir = it,
                    name = it.name,
                    lastModified = it.lastModified(),
                    sizeBytes = dirSize(it),
                    info = LevelData.read(it),
                )
            }
            ?.sortedByDescending { it.lastModified }
            ?: emptyList()

    fun delete(worldDir: File): Boolean = worldDir.deleteRecursively()

    fun export(worldDir: File, out: java.io.OutputStream) {
        val prefix = worldDir.name
        ZipOutputStream(out).use { zip ->
            worldDir.walkTopDown().forEach { f ->
                if (f.isFile) {
                    val rel = f.relativeTo(worldDir).invariantSeparatorsPath
                    zip.putNextEntry(ZipEntry("$prefix/$rel"))
                    f.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
            }
        }
    }

    fun import(instanceId: String, input: InputStream): File {
        val tmp = File.createTempFile("torch-world-", ".zip", cacheDir).apply { deleteOnExit() }
        try {
            input.use { src -> tmp.outputStream().use { src.copyTo(it) } }

            var hasLevelDat = false
            var top: String? = null
            ZipInputStream(tmp.inputStream().buffered()).use { probe ->
                while (true) {
                    val e = probe.nextEntry ?: break
                    val n = e.name
                    if (n == "level.dat") hasLevelDat = true
                    val first = n.substringBefore('/')
                    top = when {
                        top == null -> first
                        top == first -> first
                        else -> ""
                    }
                    probe.closeEntry()
                }
            }

            val target = dir(instanceId)
            val stamp = System.currentTimeMillis().toString().takeLast(6)
            val folder = if (hasLevelDat) {
                CoreMessages.IMPORTED_SAVE_PREFIX + stamp
            } else {
                top?.ifBlank { null } ?: CoreMessages.IMPORTED_SAVE_PREFIX + stamp
            }
            val dest = File(target, uniqueName(target, folder))
            dest.mkdirs()

            ZipInputStream(tmp.inputStream().buffered()).use { zip ->
                while (true) {
                    val e = zip.nextEntry ?: break
                    if (e.isDirectory) {
                        zip.closeEntry()
                        continue
                    }
                    var rel = e.name
                    if (!hasLevelDat && !top.isNullOrBlank() && rel.startsWith("$top/")) {
                        rel = rel.removePrefix("$top/")
                    }
                    if (rel.isBlank()) {
                        zip.closeEntry()
                        continue
                    }
                    val f = File(dest, rel)

                    if (!f.canonicalPath.startsWith(dest.canonicalPath + File.separator)) {
                        zip.closeEntry()
                        continue
                    }
                    f.parentFile?.mkdirs()
                    f.outputStream().use { out -> zip.copyTo(out) }
                    zip.closeEntry()
                }
            }
            return dest
        } finally {
            tmp.delete()
        }
    }

    private fun uniqueName(parent: File, base: String): String {
        var name = base
        var n = 2
        while (File(parent, name).exists()) {
            name = "$base ($n)"
            n++
        }
        return name
    }

    private fun dirSize(dir: File): Long =
        dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
}
