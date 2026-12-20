package com.torch.launcher.core.runtime

import com.torch.launcher.core.network.TorchHttp
import com.torch.launcher.core.util.Paths
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File

class JvmCatalog(
    private val http: TorchHttp,
    private val paths: Paths,
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    data class Entry(
        val major: Int,
        val version: String,
        val arch: String = "arm64",
        val url: String,

        val installedDir: String,
    ) {
        val label: String get() = "Java $major ($arch)"
    }

    fun requiredMajor(gameVersion: String): Int {
        val v = parseVersion(gameVersion)
        return when {
            v < 0 -> 17
            v >= 2005 -> 21
            v >= 1700 -> 17
            else -> 8
        }
    }

    private fun parseVersion(raw: String): Int {
        val cleaned = raw.trim().removePrefix("1.")
        val parts = cleaned.split('.', '-', '_').mapNotNull { it.toIntOrNull() }
        if (parts.isEmpty()) return -1
        return if (raw.startsWith("1.")) {
            parts.getOrNull(0)?.times(100)?.plus(parts.getOrNull(1) ?: 0) ?: -1
        } else {
            parts[0] * 100 + (parts.getOrNull(1) ?: 0)
        }
    }

    fun installed(): List<File> {
        val root = File(paths.runtime, "java")
        if (!root.isDirectory) return emptyList()
        return root.listFiles()?.filter { dir ->
            File(dir, "bin/java").isFile || dir.listFiles()?.any { File(it, "bin/java").isFile } == true
        } ?: emptyList()
    }

    fun javaBinary(dir: File): File? {
        val direct = File(dir, "bin/java")
        if (direct.isFile) return direct
        return dir.listFiles()
            ?.firstNotNullOfOrNull { File(it, "bin/java").takeIf { f -> f.isFile } }
    }

    suspend fun available(): List<Entry> = withContext(Dispatchers.IO) {
        val out = mutableListOf<Entry>()
        for (major in REQUIRED_MAJORS) {
            val url = "$ADOPTIUM/v3/assets/latest/$major/hotspot?architecture=aarch64&image_type=jre&os=linux"
            val text = runCatching { http.getString(url) }.getOrNull()
            val obj = text?.let { runCatching { json.parseToJsonElement(it).jsonObject }.getOrNull() }
            val pkg = obj?.get("binary")?.jsonObject?.get("package")?.jsonObject
            val link = pkg?.get("link")?.jsonPrimitive?.contentOrNull
            val name = pkg?.get("name")?.jsonPrimitive?.contentOrNull?.removeSuffix(".tar.gz")
            val version = obj?.get("version")?.jsonObject?.get("semver")?.jsonPrimitive?.contentOrNull
            if (link != null && name != null) {
                out.add(Entry(major, version ?: "$major", "arm64", link, name))
            }
        }
        if (out.isEmpty()) FALLBACK else out
    }

    companion object {
        private const val ADOPTIUM = "https://api.adoptium.net"

        val REQUIRED_MAJORS = listOf(8, 17, 21)

        val FALLBACK = listOf(
            Entry(8, "8", "arm64", "assets://runtime/java/jre8", "jre8"),
            Entry(17, "17", "arm64", "assets://runtime/java/jre17", "jre17"),
            Entry(21, "21", "arm64", "assets://runtime/java/jre21", "jre21"),
        )
    }
}
