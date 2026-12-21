package com.torch.launcher.core.instance

import com.torch.launcher.core.AppJsonPretty
import com.torch.launcher.core.util.Paths
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import android.util.Log
import java.io.File

private const val TAG = "InstanceRepository"

class InstanceRepository(private val paths: Paths) {

    private val json = AppJsonPretty

    suspend fun list(): List<Instance> = withContext(Dispatchers.IO) {
        val dirs = paths.instances.listFiles()?.filter { it.isDirectory } ?: return@withContext emptyList()
        dirs.mapNotNull { read(it) }.sortedByDescending { it.lastPlayedAt.takeIf { t -> t > 0 } ?: it.createdAt }
    }

    fun find(id: String): Instance? = read(File(paths.instances, id))

    fun save(instance: Instance) {
        val dir = File(paths.instances, instance.id).apply { mkdirs() }
        File(dir, "instance.json").writeText(json.encodeToString(Instance.serializer(), instance))
    }

    fun isInstalled(instance: Instance): Boolean {
        val jar = File(paths.versions, "${instance.versionId}/${instance.versionId}.jar")
        val natives = File(paths.instance(instance.id), "natives")
        return jar.isFile && jar.length() > 0 && natives.isDirectory
    }

    fun uniqueId(base: String): String {
        val cleaned = base.trim().replace(Regex("[\\\\/:*?\"<>|]"), "_").ifBlank { "实例" }
        if (!File(paths.instances, cleaned).exists()) return cleaned
        var n = 2
        while (File(paths.instances, "$cleaned-$n").exists()) n++
        return "$cleaned-$n"
    }

    fun delete(id: String): Boolean {
        val dir = File(paths.instances, id)
        return dir.deleteRecursively()
    }

    private fun read(dir: File): Instance? {
        val f = File(dir, "instance.json")
        if (!f.isFile) return null
        return try {
            json.decodeFromString(Instance.serializer(), f.readText())
        } catch (e: Exception) {
            quarantine(f, e)
            null
        }
    }

    /** 损坏的 instance.json 改名留档，避免下次扫描重复报错，也让文件不会被静默覆盖。 */
    private fun quarantine(file: File, cause: Exception) {
        val stamp = System.currentTimeMillis()
        Log.w(TAG, "实例配置损坏，已隔离为 ${file.name}.corrupt-$stamp: ${cause.message}")
        file.renameTo(File(file.parentFile, "${file.name}.corrupt-$stamp"))
    }
}
