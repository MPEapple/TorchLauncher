package com.torch.launcher.core.mod

import com.torch.launcher.core.util.Paths
import java.io.File

class ModRepository(private val paths: Paths) {

    data class ModFile(
        val file: File,
        val name: String,
        val sizeBytes: Long,
        val enabled: Boolean,
    )

    private fun dir(instanceId: String): File =
        paths.instanceMods(instanceId).apply { mkdirs() }

    fun list(instanceId: String): List<ModFile> =
        dir(instanceId).listFiles()
            ?.filter { it.isFile }
            ?.filter { it.name.endsWith(".jar", true) || it.name.endsWith(".jar.disabled", true) }
            ?.map { f ->
                val enabled = !f.name.endsWith(".disabled", true)
                ModFile(
                    file = f,
                    name = f.name.removeSuffix(".disabled"),
                    sizeBytes = f.length(),
                    enabled = enabled,
                )
            }
            ?.sortedWith(compareByDescending<ModFile> { it.enabled }.thenBy { it.name.lowercase() })
            ?: emptyList()

    fun setEnabled(file: File, enabled: Boolean): File {
        val name = file.name
        return when {
            enabled && name.endsWith(".disabled", true) ->
                file.renameTo(File(file.parentFile, name.removeSuffix(".disabled")))
                    .let { if (it) File(file.parentFile, name.removeSuffix(".disabled")) else file }

            !enabled && !name.endsWith(".disabled", true) ->
                file.renameTo(File(file.parentFile, "$name.disabled"))
                    .let { if (it) File(file.parentFile, "$name.disabled") else file }

            else -> file
        }
    }

    fun delete(file: File): Boolean = file.delete()

    fun import(instanceId: String, fileName: String, input: java.io.InputStream): File {
        val safe = fileName.substringAfterLast('/').substringAfterLast('\\')
        var target = File(dir(instanceId), safe)
        var n = 2
        while (target.exists()) {
            val base = safe.removeSuffix(".jar").removeSuffix(".disabled")
            target = File(dir(instanceId), "$base ($n).jar")
            n++
        }
        target.outputStream().use { out -> input.copyTo(out) }
        return target
    }
}
