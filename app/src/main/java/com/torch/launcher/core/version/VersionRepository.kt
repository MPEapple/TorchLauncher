package com.torch.launcher.core.version

import com.torch.launcher.core.network.Mirror
import com.torch.launcher.core.network.TorchHttp
import com.torch.launcher.core.util.Paths
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import com.torch.launcher.core.CoreMessages

class VersionRepository(
    private val http: TorchHttp,
    private val paths: Paths,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    }

    private var manifestCache: VersionManifest? = null

    suspend fun manifest(force: Boolean = false): VersionManifest {
        if (!force) manifestCache?.let { return it }
        val text = http.withMirrorFallback { m -> http.getString(m.versionManifest) }
        return json.decodeFromString<VersionManifest>(text).also { manifestCache = it }
    }

    suspend fun versionJson(id: String, url: String?, force: Boolean = false): VersionJson = withContext(Dispatchers.IO) {
        val raw = loadRaw(id, url, force)
        val parentId = raw.inheritsFrom ?: return@withContext raw
        val parent = runCatching { versionJson(parentId, null, false) }.getOrNull()
            ?: return@withContext raw
        merge(raw, parent)
    }

    private suspend fun loadRaw(id: String, url: String?, force: Boolean): VersionJson {
        val dir = File(paths.versions, id).apply { mkdirs() }
        val file = File(dir, "$id.json")
        if (!force && file.isFile && file.length() > 0) {
            runCatching { return json.decodeFromString<VersionJson>(file.readText()) }
        }
        val target = url ?: run {
            val m = manifest()
            m.versions.firstOrNull { it.id == id }?.url ?: error(CoreMessages.versionNotFound(id))
        }
        val text = http.withMirrorFallback { _ ->

            http.getString(target)
        }
        file.writeText(text)
        return json.decodeFromString<VersionJson>(text)
    }

    private fun merge(child: VersionJson, parent: VersionJson): VersionJson {
        val libs = LinkedHashMap<String, com.torch.launcher.core.version.Library>(child.libraries.size + parent.libraries.size)
        child.libraries.forEach { libs[it.name] = it }
        parent.libraries.forEach { libs.putIfAbsent(it.name, it) }

        val args = when {
            child.arguments == null -> parent.arguments
            parent.arguments == null -> child.arguments
            else -> Arguments(
                game = child.arguments.game + parent.arguments.game,
                jvm = child.arguments.jvm + parent.arguments.jvm,
            )
        }

        return child.copy(
            mainClass = child.mainClass.ifBlank { parent.mainClass },
            type = child.type.ifBlank { parent.type },
            legacyArguments = child.legacyArguments ?: parent.legacyArguments,
            arguments = args,
            libraries = libs.values.toList(),
            downloads = parent.downloads ?: child.downloads,
            assetIndex = child.assetIndex ?: parent.assetIndex,
            assets = child.assets ?: parent.assets,
            javaVersion = child.javaVersion ?: parent.javaVersion,
            releaseTime = child.releaseTime.ifBlank { parent.releaseTime },
            inheritsFrom = null,
        )
    }

    suspend fun installedIds(): List<String> = withContext(Dispatchers.IO) {
        paths.versions.listFiles()
            ?.filter { it.isDirectory }
            ?.filter { File(it, it.name + ".json").isFile }
            ?.map { it.name }
            ?.sortedDescending()
            ?: emptyList()
    }
}

object JreCatalog {

    private data class V(val major: Int, val minor: Int, val patch: Int) : Comparable<V> {
        override fun compareTo(other: V): Int =
            compareValuesBy(this, other, { it.major }, { it.minor }, { it.patch })
    }

    private fun parse(id: String): V? {
        val core = id.substringBefore('-').substringBefore('_').trim()
        val parts = core.split('.')
        if (parts.size < 2) return null
        val nums = parts.take(3).map { it.toIntOrNull() ?: return null }
        return V(nums[0], nums[1], nums.getOrElse(2) { 0 })
    }

    private val v1_17 = V(1, 17, 0)
    private val v1_18 = V(1, 18, 0)
    private val v1_20_5 = V(1, 20, 5)

    fun majorFor(mcVersionId: String): Int {
        val v = parse(mcVersionId) ?: return 8
        return when {
            v >= v1_20_5 -> 21
            v >= v1_18 -> 17
            v >= v1_17 -> 16
            else -> 8
        }
    }

    val supported = listOf(8, 16, 17, 21)
}
