package com.torch.launcher.core.modpack

import com.torch.launcher.core.CoreMessages
import com.torch.launcher.core.download.DownloadQueue
import com.torch.launcher.core.network.ContentMirror
import com.torch.launcher.core.network.TorchHttp
import com.torch.launcher.core.util.Paths
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.util.zip.ZipFile

class ModpackImporter(
    private val http: TorchHttp,
    private val paths: Paths,
    private val queue: DownloadQueue,
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    enum class Format { Modrinth, CurseForge, Plain }

    data class Plan(
        val format: Format,
        val name: String,
        val gameVersion: String,
        val loaderKind: String?,
        val loaderVersion: String?,
        val files: List<RemoteFile>,
        val overrideEntries: List<String>,
        val archive: File,
    )

    data class RemoteFile(
        val path: String,
        val urls: List<String>,
        val sha1: String?,
        val size: Long,
    )

    suspend fun inspect(archive: File): Plan = withContext(Dispatchers.IO) {
        if (!archive.isFile) throw IllegalArgumentException(CoreMessages.modpackMissing(archive.name))
        ZipFile(archive).use { zip ->
            when {
                zip.getEntry(MODRINTH_INDEX) != null -> parseModrinth(zip, archive)
                zip.getEntry(CURSEFORGE_MANIFEST) != null -> parseCurseForge(zip, archive)
                else -> parsePlain(zip, archive)
            }
        }
    }

    suspend fun materialize(
        plan: Plan,
        instanceDir: File,
        onProgress: (String) -> Unit = {},
    ): List<String> = withContext(Dispatchers.IO) {
        instanceDir.mkdirs()

        onProgress(CoreMessages.modpackDownloading("${plan.files.size} 个文件"))
        val items = plan.files.mapNotNull { f ->
            if (f.urls.isEmpty()) return@mapNotNull null
            val target = File(instanceDir, f.path)

            if (!target.canonicalPath.startsWith(instanceDir.canonicalPath)) return@mapNotNull null
            DownloadQueue.Item(
                mirrors = f.urls,
                target = target,
                sha1 = f.sha1,
                size = f.size,
                name = File(f.path).name,
            )
        }

        val failed = if (items.isEmpty()) emptyList() else queue.run(items) { r ->
            onProgress(CoreMessages.downloadProgress(r.doneFiles, r.totalFiles))
        }

        onProgress(CoreMessages.modpackExtracting(plan.archive.name))
        extractOverrides(plan.archive, instanceDir, plan.overrideEntries)

        failed.map { "${it.first.name}: ${it.second}" }
    }

    private fun parseModrinth(zip: ZipFile, archive: File): Plan {
        val text = zip.getInputStream(zip.getEntry(MODRINTH_INDEX)).bufferedReader().use { it.readText() }
        val root = json.parseToJsonElement(text).jsonObject

        val deps = root["dependencies"] as? JsonObject
        val mc = deps?.get("minecraft")?.jsonPrimitive?.contentOrNull ?: ""

        val loaderKind = when {
            deps?.get("fabric-loader") != null -> "Fabric"
            deps?.get("quilt-loader") != null -> "Quilt"
            deps?.get("forge") != null -> "Forge"
            deps?.get("neoforge") != null -> "NeoForge"
            else -> null
        }
        val loaderVersion = when (loaderKind) {
            "Fabric" -> deps?.get("fabric-loader")?.jsonPrimitive?.contentOrNull
            "Quilt" -> deps?.get("quilt-loader")?.jsonPrimitive?.contentOrNull
            "Forge" -> deps?.get("forge")?.jsonPrimitive?.contentOrNull
            "NeoForge" -> deps?.get("neoforge")?.jsonPrimitive?.contentOrNull
            else -> null
        }

        val files = (root["files"] as? JsonArray)?.mapNotNull { el ->
            val o = el.jsonObject
            val path = o["path"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val urls = (o["downloads"] as? JsonArray)
                ?.mapNotNull { it.jsonPrimitive.contentOrNull } ?: emptyList()
            val hashes = o["hashes"] as? JsonObject
            RemoteFile(
                path = path,
                urls = urls,
                sha1 = hashes?.get("sha1")?.jsonPrimitive?.contentOrNull,
                size = o["fileSize"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0,
            )
        } ?: emptyList()

        return Plan(
            format = Format.Modrinth,
            name = root["name"]?.jsonPrimitive?.contentOrNull ?: archive.nameWithoutExtension,
            gameVersion = mc,
            loaderKind = loaderKind,
            loaderVersion = loaderVersion,
            files = files,
            overrideEntries = listOf("overrides/", "client-overrides/"),
            archive = archive,
        )
    }

    private fun parseCurseForge(zip: ZipFile, archive: File): Plan {
        val text = zip.getInputStream(zip.getEntry(CURSEFORGE_MANIFEST)).bufferedReader().use { it.readText() }
        val root = json.parseToJsonElement(text).jsonObject

        val mcBlock = root["minecraft"] as? JsonObject
        val gameVersion = mcBlock?.get("version")?.jsonPrimitive?.contentOrNull ?: ""

        val loaders = mcBlock?.get("modLoaders") as? JsonArray
        val primary = loaders?.map { it.jsonObject }?.firstOrNull {
            it["primary"]?.jsonPrimitive?.contentOrNull == "true"
        } ?: loaders?.firstOrNull()?.jsonObject

        val loaderId = primary?.get("id")?.jsonPrimitive?.contentOrNull ?: ""
        val loaderKind = when {
            loaderId.startsWith("forge") -> "Forge"
            loaderId.startsWith("neoforge") -> "NeoForge"
            loaderId.startsWith("fabric") -> "Fabric"
            loaderId.startsWith("quilt") -> "Quilt"
            else -> null
        }
        val loaderVersion = loaderId.substringAfter('-', "").ifBlank { null }

        val overrides = root["overrides"]?.jsonPrimitive?.contentOrNull ?: "overrides"

        val files = (root["files"] as? JsonArray)?.mapNotNull { el ->
            val o = el.jsonObject
            val projectId = o["projectID"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val fileId = o["fileID"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            RemoteFile(
                path = "mods/$projectId-$fileId.pending",
                urls = emptyList(),
                sha1 = null,
                size = 0,
            )
        } ?: emptyList()

        return Plan(
            format = Format.CurseForge,
            name = root["name"]?.jsonPrimitive?.contentOrNull ?: archive.nameWithoutExtension,
            gameVersion = gameVersion,
            loaderKind = loaderKind,
            loaderVersion = loaderVersion,
            files = files,
            overrideEntries = listOf("$overrides/"),
            archive = archive,
        )
    }

    suspend fun resolveCurseForge(plan: Plan, apiKey: String): List<RemoteFile> {
        if (plan.format != Format.CurseForge || apiKey.isBlank()) return emptyList()
        val out = mutableListOf<RemoteFile>()
        for (f in plan.files) {
            val name = File(f.path).nameWithoutExtension
            val parts = name.split('-')
            if (parts.size != 2) continue
            val official = "$CF_API/v1/mods/${parts[0]}/files/${parts[1]}/download-url"
            // CurseForge API 需要 Key；MCIM 镜像优先、官方兜底，失败如实抛出不吞
            val resp = fetchWithFallback(official, apiKey)
            val real = json.parseToJsonElement(resp).jsonObject["data"]?.jsonPrimitive?.contentOrNull
                ?: throw IllegalStateException("CurseForge 返回无下载链接: $name")
            // 下载 CDN 同样换成 MCIM 镜像优先
            out.add(f.copy(urls = ContentMirror.candidates(real)))
        }
        return out
    }

    /** 依次尝试候选 URL（MCIM 优先），带 API Key；全部失败抛最后一个异常。 */
    private suspend fun fetchWithFallback(official: String, apiKey: String): String {
        var last: Throwable? = null
        for (url in ContentMirror.candidates(official)) {
            try {
                return http.getWithBearer(url, apiKey)
            } catch (t: Throwable) {
                last = t
            }
        }
        throw last ?: IllegalStateException(CoreMessages.ALL_MIRRORS_FAILED)
    }

    private fun parsePlain(zip: ZipFile, archive: File): Plan {
        val entries = zip.entries().toList().map { it.name }
        val hasMods = entries.any { it.startsWith("mods/") }
        val hasConfig = entries.any { it.startsWith("config/") }
        val hasSaves = entries.any { it.startsWith("saves/") }

        if (!hasMods && !hasConfig && !hasSaves) {
            throw IllegalArgumentException(CoreMessages.NOT_A_MODPACK)
        }

        return Plan(
            format = Format.Plain,
            name = archive.nameWithoutExtension,

            gameVersion = "",
            loaderKind = if (hasMods) "Fabric" else null,
            loaderVersion = null,
            files = emptyList(),
            overrideEntries = listOf(""),
            archive = archive,
        )
    }

    private fun extractOverrides(archive: File, target: File, prefixes: List<String>) {
        val realTarget = target.canonicalFile
        ZipFile(archive).use { zip ->
            for (entry in zip.entries()) {
                if (entry.isDirectory) continue
                val prefix = prefixes.firstOrNull { p ->
                    p.isEmpty() || entry.name.startsWith(p)
                } ?: continue
                if (prefix.isEmpty() && prefixes.size > 1) continue

                val relative = entry.name.removePrefix(prefix)
                if (relative.isEmpty()) continue

                val out = File(target, relative)

                if (!out.canonicalPath.startsWith(realTarget.path)) continue

                out.parentFile?.mkdirs()
                zip.getInputStream(entry).use { input ->
                    out.outputStream().use { input.copyTo(it) }
                }
            }
        }
    }

    companion object {
        private const val MODRINTH_INDEX = "modrinth.index.json"
        private const val CURSEFORGE_MANIFEST = "manifest.json"
        private const val CF_API = "https://api.curseforge.com"
    }
}
