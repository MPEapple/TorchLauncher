package com.torch.launcher.core.network

import java.io.IOException
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * 第三方内容镜像源（MCIM：Modrinth / CurseForge 的国内镜像）。
 *
 * MCIM 的用法是「只换域名，路径/参数/返回结构完全一致」，见 https://www.mcimirror.top/。
 * 本类负责：
 *  1. 把官方 API / CDN 域名换成 MCIM 域名；
 *  2. 生成「MCIM 优先、官方兜底」的候选 URL 列表；
 *  3. 提供搜索 / 版本列表 / 文件下载链接的构造。
 *
 * 注意：MCIM 只镜像「模组类内容」（mod / resourcepack / shader / datapack / modpack / plugin），
 * 不镜像服务端核心（Paper / Forge server 等），后者仍走 BMCLAPI / 各自的官方源。
 */
object ContentMirror {
    /** MCIM 域名。 */
    const val MCIM_HOST = "https://mod.mcimirror.top"

    /** Modrinth 官方域名。 */
    const val MODRINTH_API = "https://api.modrinth.com"
    const val MODRINTH_CDN = "https://cdn.modrinth.com"

    /** CurseForge 官方域名。 */
    const val CURSEFORGE_API = "https://api.curseforge.com"
    const val CURSEFORGE_CDN = "https://edge.forgecdn.net"

    /** FastMirror 服务端核心镜像（实测比 BMCL 快且稳）。 */
    const val FASTMIRROR_API = "https://download.fastmirror.net/api/v3"
    const val FASTMIRROR_DOWNLOAD = "https://download.fastmirror.net/download"

    /** BMCL 服务端核心 API（兜底）。 */
    const val BMCLAPI_HOST = "https://bmclapi2.bangbang93.com"

    /** 支持的内容类型（Modrinth project_type）。 */
    enum class ContentType(val id: String, val label: String) {
        MOD("mod", "模组"),
        RESOURCE_PACK("resourcepack", "资源包"),
        SHADER("shader", "光影"),
        DATA_PACK("datapack", "数据包"),
        MODPACK("modpack", "整合包"),
        PLUGIN("plugin", "插件"),
        ;

        companion object {
            fun fromId(id: String): ContentType =
                entries.firstOrNull { it.id.equals(id, ignoreCase = true) }
                    ?: throw IllegalArgumentException("未知内容类型: $id")
        }
    }

    /** 内容平台。 */
    enum class Platform { MODRINTH, CURSEFORGE }

    /**
     * 把官方 URL 改写成 MCIM 镜像 URL。
     * 无法识别的域名原样返回（不吞、不伪造）。
     */
    fun toMcim(url: String): String = when {
        url.startsWith(MODRINTH_API) -> MCIM_HOST + "/modrinth" + url.removePrefix(MODRINTH_API)
        url.startsWith(MODRINTH_CDN) -> MCIM_HOST + url.removePrefix(MODRINTH_CDN)
        url.startsWith(CURSEFORGE_API) -> MCIM_HOST + "/curseforge" + url.removePrefix(CURSEFORGE_API)
        url.startsWith(CURSEFORGE_CDN) -> MCIM_HOST + url.removePrefix(CURSEFORGE_CDN)
        else -> url
    }

    /**
     * 生成候选 URL：MCIM 镜像优先，官方兜底。
     * 若官方 URL 本身已是 MCIM，则只有一个。
     */
    fun candidates(officialUrl: String): List<String> {
        val mcim = toMcim(officialUrl)
        return if (mcim == officialUrl) listOf(officialUrl) else listOf(mcim, officialUrl)
    }

    /** Modrinth 搜索 URL（官方格式；调用方用 candidates() 拿镜像）。 */
    fun modrinthSearch(
        query: String,
        type: ContentType,
        limit: Int = 20,
        offset: Int = 0,
        versions: String? = null,
        loaders: String? = null,
        index: String = "downloads",
    ): String {
        val q = urlEncode(query)
        return buildString {
            append(MODRINTH_API).append("/v2/search")
            append("?query=").append(q)
            append("&project_type=").append(type.id)
            append("&limit=").append(limit)
            append("&offset=").append(offset)
            append("&index=").append(index)
            if (!versions.isNullOrBlank()) append("&versions=").append(urlEncode(versions))
            if (!loaders.isNullOrBlank()) append("&loaders=").append(urlEncode(loaders))
        }
    }

    /** Modrinth 项目详情 URL。 */
    fun modrinthProject(idOrSlug: String): String =
        "$MODRINTH_API/v2/project/${urlEncode(idOrSlug)}"

    /** Modrinth 项目版本列表 URL。 */
    fun modrinthVersions(idOrSlug: String): String =
        "$MODRINTH_API/v2/project/${urlEncode(idOrSlug)}/version"

    /** CurseForge 搜索 URL（需 API Key，由调用方补 header）。 */
    fun curseForgeSearch(query: String, classId: Int = 6): String =
        "$CURSEFORGE_API/v1/mods/search?gameId=432&classId=$classId&searchFilter=${urlEncode(query)}"

    /** CurseForge 文件下载 URL（需 API Key，由调用方补 header）。 */
    fun curseForgeDownloadUrl(modId: Int, fileId: Int): String =
        "$CURSEFORGE_API/v1/mods/$modId/files/$fileId/download-url"

    /** 从 Modrinth 版本 JSON 里挑出首个主文件下载 URL（官方 CDN 格式）。 */
    fun primaryFileUrl(versionJson: String, loader: String?, gameVersion: String?): String {
        val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
        val root = json.parseToJsonElement(versionJson).jsonObject
        val files = root["files"]?.jsonArray
            ?: throw IOException("版本信息里没有 files 字段")
        val primary = files.firstOrNull {
            it.jsonObject["primary"]?.jsonPrimitive?.booleanOrNull == true
        } ?: files.firstOrNull()
        ?: throw IOException("版本信息里没有可下载文件")

        val url = primary.jsonObject["url"]?.jsonPrimitive?.content
        if (url.isNullOrBlank()) throw IOException("下载文件 URL 为空")
        return url
    }

    /** 服务端核心候选源。 */
    enum class CoreMirror { FASTMIRROR, BMCLAPI, OFFICIAL }

    /** 服务端核心信息（fastmirror 格式）。 */
    data class ServerCore(
        val name: String,
        val mcVersion: String,
        val coreVersion: String,
        val sha1: String?,
        val downloadUrl: String,
        val source: CoreMirror,
    )

    /**
     * 服务端核心的镜像下载候选（BMCL 优先，官方兜底）。
     * fastmirror 的直链依赖 mcVersion + coreVersion，须走 [fastMirrorDownload] 单独构造；
     * 这里只处理「已知官方 URL」的镜像改写场景。
     */
    fun serverJarUrls(officialUrl: String): List<String> = listOf(
        toMcim(officialUrl), // BMCL（改写 piston-data）
        officialUrl,         // 官方兜底
    ).distinct()

    /** fastmirror 构建列表 URL。 */
    fun fastMirrorBuilds(core: String, mcVersion: String, limit: Int = 10): String =
        "$FASTMIRROR_API/$core/$mcVersion?offset=0&limit=$limit"

    /** fastmirror 下载直链 URL。 */
    fun fastMirrorDownload(core: String, mcVersion: String, coreVersion: String): String =
        "$FASTMIRROR_DOWNLOAD/$core/$mcVersion/$coreVersion"

    /** 极简 URL 编码（空格→+，保留基础字符）。 */
    private fun urlEncode(s: String): String = java.net.URLEncoder.encode(s, "UTF-8")
}
