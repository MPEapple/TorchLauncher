package com.torch.launcher.core.host

import com.oracle.dalvik.VMLauncher
import com.torch.launcher.core.AppJson
import com.torch.launcher.core.download.FileDownloader
import com.torch.launcher.core.network.Mirror
import com.torch.launcher.core.network.TorchHttp
import com.torch.launcher.core.runtime.JreManager
import com.torch.launcher.core.util.Paths
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * 手机端开服管理：下载服务端核心、生成配置、用内置 JRE 启动、控制台。
 *
 * 零件都复用火把现成的：JRE（JreManager）、下载器（FileDownloader）、
 * 进程启动（VMLauncher）。这里只把流程串起来。
 */
class HostManager(
    private val paths: Paths,
    private val jre: JreManager,
    private val downloader: FileDownloader,
    private val http: TorchHttp,
) {
    /** 服务端类型。 */
    enum class Core(val id: String, val label: String) {
        VANILLA("vanilla", "原版"),
        PAPER("paper", "Paper"),
        ;

        companion object {
            fun fromId(id: String): Core = entries.firstOrNull { it.id == id } ?: VANILLA
        }
    }

    data class HostConfig(
        val version: String,
        val core: Core = Core.VANILLA,
        val memoryMb: Int = 1024,
        val port: Int = 25565,
        val onlineMode: Boolean = true,
        val maxPlayers: Int = 20,
    )

    data class HostState(
        val running: Boolean,
        val pid: Int? = null,
        val message: String = "",
    )

    private val hostsRoot: File get() = File(paths.root, "hosts")
    private val json = AppJson
    fun hostDir(name: String): File = File(hostsRoot, name)

    /** 安装开服实例：下载核心 + 生成 eula/properties。 */
    suspend fun install(
        name: String,
        config: HostConfig,
        onProgress: (Long, Long) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        val dir = hostDir(name).also { it.mkdirs() }
        val jar = File(dir, "server.jar")
        // FastMirror 优先（国内快且稳），失败降级原版 BMCL / Paper 官方 Fill。
        val resolved = resolveCoreUrl(config.version, config.core)
        // 直链已经指向具体下载域名，只有原版 piston-data 需要镜像改写；
        // 反代类镜像不改下载直链，避免把 fill-data 之类改坏。
        val candidates = listOf(Mirror.BMCLAPI.rewrite(resolved), resolved).distinct()

        downloader.download(
            mirrors = candidates,
            target = jar,
            expectSize = 0L,
            onProgress = { downloaded -> onProgress(downloaded, -1L) },
        )
        // 防止 API 失效时把错误页（几百字节的 JSON）当成 server.jar 存下来。
        // server.jar 本质是 zip，合法 jar 以 PK 魔数开头且有合理体积。
        if (!jar.isFile || jar.length() < 1024L) {
            throw IllegalStateException("服务端核心下载异常：文件过小（${jar.length()} 字节），可能下载源已失效")
        }
        java.util.zip.ZipFile(jar).use { check ->
            if (check.getEntry("META-INF/MANIFEST.MF") == null) {
                throw IllegalStateException("服务端核心不是合法 jar（缺少 MANIFEST.MF），下载源可能返回了错误内容")
            }
        }

        // eula 不自动同意，写好模板让用户去 UI 确认
        val eula = File(dir, "eula.txt")
        if (!eula.exists()) eula.writeText("# 请把 eula=false 改为 true 表示同意 Mojang EULA\neula=false\n", Charsets.UTF_8)

        writeProperties(dir, config)
        jar
    }

    /** 用户明确同意 EULA 后调用。 */
    fun acceptEula(name: String) {
        val eula = File(hostDir(name), "eula.txt")
        eula.writeText("# 用户已同意 Mojang EULA\neula=true\n", Charsets.UTF_8)
    }

    fun eulaAccepted(name: String): Boolean =
        File(hostDir(name), "eula.txt").takeIf { it.exists() }
            ?.readText(Charsets.UTF_8).orEmpty()
            .lineSequence().any { it.trim().equals("eula=true", true) }

    /** 启动服务器。返回启动结果码（VMLauncher 约定 0=成功）。 */
    suspend fun start(name: String, config: HostConfig): HostState = withContext(Dispatchers.IO) {
        val dir = hostDir(name)
        val jar = File(dir, "server.jar")
        if (!jar.isFile) return@withContext HostState(false, message = "服务端核心不存在，请先安装")
        if (!eulaAccepted(name)) return@withContext HostState(false, message = "请先同意 EULA")

        // 按 MC 版本挑 JRE：1.20.5+ 用 21，更早用 17，超新用 25
        val major = javaMajorFor(config.version)
        val jreHome = try {
            jre.ensure(major)
        } catch (t: Throwable) {
            return@withContext HostState(false, message = "JRE 准备失败：${t.message}")
        }
        val javaBin = File(jreHome, "bin/java")
        if (!javaBin.isFile) return@withContext HostState(false, message = "找不到 Java 可执行文件")

        val args = arrayOf(
            javaBin.absolutePath,
            "-Xmx${config.memoryMb}M",
            "-Xms${(config.memoryMb / 2).coerceAtLeast(256)}M",
            "-jar", "server.jar", "nogui",
        )
        val code = VMLauncher.launchJVM(args)
        if (code != 0) HostState(false, message = "启动失败，退出码 $code")
        else HostState(true, message = "服务端已启动（版本 ${config.version}）")
    }

    fun list(): List<String> =
        hostsRoot.listFiles()?.filter { it.isDirectory && File(it, "server.jar").isFile }
            ?.map { it.name } ?: emptyList()

    /**
     * 解析服务端核心直链：FastMirror 优先，失败降级官方源。
     * FastMirror 是第三方服务端核心镜像（国内快且稳），API 返回 data.builds，
     * 取第一个即最新稳定构建，直链格式 /download/{core}/{mcVersion}/{coreVersion}。
     */
    private suspend fun resolveCoreUrl(version: String, core: Core): String {
        val fmName = when (core) {
            Core.VANILLA -> "Vanilla"
            Core.PAPER -> "Paper"
        }
        try {
            val api = "$FASTMIRROR_API/$fmName/$version?offset=0&limit=1"
            val text = http.getString(api)
            val root = json.parseToJsonElement(text).jsonObject
            val builds = root.get("data")?.jsonObject
                ?.get("builds")?.jsonArray
                ?: throw IllegalStateException("FastMirror 返回里没有 builds")
            val first = builds.firstOrNull()
                ?: throw IllegalStateException("FastMirror 没有版本 $version 的构建")
            val coreVersion = first.jsonObject["core_version"]?.jsonPrimitive?.content
                ?: throw IllegalStateException("FastMirror 构建缺少 core_version")
            return "$FASTMIRROR_DOWNLOAD/$fmName/$version/$coreVersion"
        } catch (t: Throwable) {
            // FastMirror 不可用则降级官方源，不让开服卡在镜像故障上。
            return when (core) {
                Core.VANILLA -> resolveVanillaUrl(version)
                Core.PAPER -> resolvePaperUrl(version)
            }
        }
    }

    /**
     * Paper 核心直链：走 PaperMC v3 (Fill) API。
     * 老 api.papermc.io/v2 已于 2026-07 下线（返回 sunset），builds/latest 路径也不存在。
     * v3 的 builds 是降序数组，第一个即最新；直链在 downloads["server:default"].url。
     */
    suspend fun resolvePaperUrl(version: String): String = withContext(Dispatchers.IO) {
        val api = "https://fill.papermc.io/v3/projects/paper/versions/$version/builds"
        val text = http.getString(api)
        val arr = json.parseToJsonElement(text).jsonArray
        val first = arr.firstOrNull()
            ?: throw IllegalStateException("版本 $version 没有可用的 Paper 构建")
        val url = first.jsonObject["downloads"]?.jsonObject
            ?.get("server:default")?.jsonObject
            ?.get("url")?.jsonPrimitive?.content
            ?: throw IllegalStateException("Paper 构建 $version 缺少下载直链")
        url
    }

    /** 真正解析原版 server.jar 的直链：从 manifest 拿版本元数据，再取 server 下载项。 */
    suspend fun resolveVanillaUrl(version: String): String = withContext(Dispatchers.IO) {
        val manifest = http.getString(Mirror.BMCLAPI.versionManifest)
        val root = json.parseToJsonElement(manifest).jsonObject
        val entries = root["versions"]?.jsonArray ?: emptyList()
        val entry = entries.firstOrNull {
            it.jsonObject["id"]?.jsonPrimitive?.content == version
        }?.jsonObject ?: throw IllegalStateException("找不到版本 $version")
        val verUrl = entry["url"]?.jsonPrimitive?.content
            ?: throw IllegalStateException("版本元数据地址缺失")
        val verJson = http.getString(Mirror.BMCLAPI.rewrite(verUrl))
        val downloads = json.parseToJsonElement(verJson).jsonObject["downloads"]?.jsonObject
        val server = downloads?.get("server")?.jsonObject
        val serverUrl = server?.get("url")?.jsonPrimitive?.content
            ?: throw IllegalStateException("版本 $version 没有 server.jar")
        Mirror.BMCLAPI.rewrite(serverUrl)
    }

    private fun writeProperties(dir: File, config: HostConfig) {
        val props = File(dir, "server.properties")
        val text = buildString {
            append("server-port=${config.port}\n")
            append("online-mode=${if (config.onlineMode) "true" else "false"}\n")
            append("max-players=${config.maxPlayers}\n")
            append("motd=Torch Server on Android\n")
            append("view-distance=4\n")
            append("simulation-distance=4\n")
        }
        props.writeText(text, Charsets.UTF_8)
    }

    /**
     * MC 版本 → Java 主版本。与 VersionRepository.majorFor 保持同一套规则：
     * 1.20.5+ 用 21（不是看 minor>=21，1.20.5 的 minor 是 20，最容易漏），
     * 1.18+ 用 17，1.17 用 16，更早用 8。新的 26.x 版本号用 25。
     */
    private fun javaMajorFor(version: String): Int {
        val parts = version.split(".").mapNotNull { it.toIntOrNull() }
        if (parts.isEmpty()) return 8
        val major = parts[0]
        // 26.x 及以后的新版本号体系
        if (major >= 26) return 25
        if (major > 1) return 21
        if (parts.size < 2) return 8
        val minor = parts[1]
        val patch = parts.getOrNull(2) ?: 0
        return when {
            minor > 20 -> 21
            minor == 20 && patch >= 5 -> 21
            minor >= 18 -> 17
            minor >= 17 -> 16
            else -> 8
        }
    }

    companion object {
        private const val FASTMIRROR_API = "https://download.fastmirror.net/api/v3"
        private const val FASTMIRROR_DOWNLOAD = "https://download.fastmirror.net/download"
    }
}
