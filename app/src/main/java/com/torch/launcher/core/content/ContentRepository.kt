package com.torch.launcher.core.content

import com.torch.launcher.core.download.FileDownloader
import com.torch.launcher.core.network.ContentMirror
import com.torch.launcher.core.network.TorchHttp
import com.torch.launcher.core.util.Paths
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.io.IOException

/**
 * 内容仓库：从 Modrinth（经 MCIM 镜像）搜索并下载模组 / 光影 / 资源包 / 数据包。
 *
 * 只负责内容类资源；服务端核心 JAR 不在这里（在独立的 torch-server 库里）。
 * 出错就往外抛，不吞，让调用方自己决定怎么提示。
 */
class ContentRepository(
    private val http: TorchHttp,
    private val downloader: FileDownloader,
    private val paths: Paths,
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /** 搜索结果条目。 */
    @Serializable
    data class ContentItem(
        val projectId: String,
        val slug: String,
        val title: String,
        val description: String,
        val iconUrl: String?,
        val downloads: Long,
        val projectType: String,
        val categories: List<String>,
        val author: String,
    )

    /** 可下载的版本文件。 */
    data class DownloadableFile(
        val fileName: String,
        val url: String,
        val sha1: String?,
        val size: Long,
        val gameVersions: List<String>,
        val loaders: List<String>,
        val versionNumber: String,
    )

    /** 搜索内容。type 决定 project_type；走 MCIM 镜像优先、官方兜底。 */
    suspend fun search(
        query: String,
        type: ContentMirror.ContentType,
        gameVersion: String? = null,
        loader: String? = null,
        limit: Int = 30,
        index: String = "downloads",
    ): List<ContentItem> {
        val official = ContentMirror.modrinthSearch(
            query = query,
            type = type,
            limit = limit,
            versions = gameVersion,
            loaders = loader,
            index = index,
        )
        val text = fetchFirst(official)
        val root = json.parseToJsonElement(text).jsonObject
        val hits = root["hits"]?.jsonArray ?: return emptyList()
        return hits.map { el ->
            val o = el.jsonObject
            ContentItem(
                projectId = o["project_id"]?.jsonPrimitive?.content ?: "",
                slug = o["slug"]?.jsonPrimitive?.content ?: "",
                title = o["title"]?.jsonPrimitive?.content ?: "",
                description = o["description"]?.jsonPrimitive?.content ?: "",
                iconUrl = o["icon_url"]?.jsonPrimitive?.contentOrNull,
                downloads = o["downloads"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0L,
                projectType = o["project_type"]?.jsonPrimitive?.content ?: type.id,
                categories = o["categories"]?.jsonArray?.map { it.jsonPrimitive.content } ?: emptyList(),
                author = o["author"]?.jsonPrimitive?.content ?: "",
            )
        }.filter { it.projectId.isNotBlank() }
    }

    /** 取某项目的版本列表，转成可下载文件。 */
    suspend fun versions(projectId: String): List<DownloadableFile> {
        val official = ContentMirror.modrinthVersions(projectId)
        val text = fetchFirst(official)
        val arr = json.parseToJsonElement(text).jsonArray
        return arr.map { el ->
            val o = el.jsonObject
            val files = o["files"]?.jsonArray ?: JsonArray(emptyList())
            val primary = files.firstOrNull {
                it.jsonObject["primary"]?.jsonPrimitive?.contentOrNull?.toBoolean() == true
            } ?: files.firstOrNull()
            DownloadableFile(
                fileName = primary?.jsonObject?.get("filename")?.jsonPrimitive?.content ?: "$projectId.jar",
                url = primary?.jsonObject?.get("url")?.jsonPrimitive?.content ?: "",
                sha1 = primary?.jsonObject?.get("sha1")?.jsonPrimitive?.contentOrNull,
                size = primary?.jsonObject?.get("size")?.jsonPrimitive?.content?.toLongOrNull() ?: -1L,
                gameVersions = o["game_versions"]?.jsonArray?.map { it.jsonPrimitive.content } ?: emptyList(),
                loaders = o["loaders"]?.jsonArray?.map { it.jsonPrimitive.content } ?: emptyList(),
                versionNumber = o["version_number"]?.jsonPrimitive?.content ?: "",
            )
        }.filter { it.url.isNotBlank() }
    }

    /**
     * 下载文件到指定实例的对应目录。
     * @param instanceName 实例名
     * @param type 内容类型（决定放哪个目录）
     */
    suspend fun download(
        instanceName: String,
        type: ContentMirror.ContentType,
        file: DownloadableFile,
        onProgress: (Long) -> Unit = {},
    ): File {
        val dir = when (type) {
            ContentMirror.ContentType.MOD -> paths.instanceMods(instanceName)
            ContentMirror.ContentType.SHADER -> File(paths.instanceGame(instanceName), "shaderpacks")
            ContentMirror.ContentType.RESOURCE_PACK -> File(paths.instanceGame(instanceName), "resourcepacks")
            ContentMirror.ContentType.DATA_PACK -> File(paths.instanceGame(instanceName), "datapacks")
            ContentMirror.ContentType.MODPACK -> paths.instance(instanceName)
            ContentMirror.ContentType.PLUGIN -> File(paths.instanceGame(instanceName), "plugins")
        }
        dir.mkdirs()
        val dest = File(dir, file.fileName)
        val candidates = ContentMirror.candidates(file.url)
        downloader.download(
            mirrors = candidates,
            target = dest,
            expectedSha1 = file.sha1,
            expectSize = file.size.takeIf { it > 0 } ?: 0L,
            onProgress = onProgress,
        )
        return dest
    }

    /** 依次尝试候选 URL（MCIM 优先），全部失败抛最后一个异常。 */
    private suspend fun fetchFirst(official: String): String {
        var last: Throwable? = null
        for (url in ContentMirror.candidates(official)) {
            try {
                return http.getString(url)
            } catch (t: Throwable) {
                last = t
            }
        }
        throw last ?: IOException("全部镜像失败 @ $official")
    }
}
