package com.torch.launcher.core.host

import com.oracle.dalvik.VMLauncher
import com.torch.launcher.core.download.FileDownloader
import com.torch.launcher.core.network.Mirror
import com.torch.launcher.core.network.TorchHttp
import com.torch.launcher.core.runtime.JreManager
import com.torch.launcher.core.util.Paths
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File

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
    fun hostDir(name: String): File = File(hostsRoot, name)

    /** 安装开服实例：下载核心 + 生成 eula/properties。 */
    suspend fun install(
        name: String,
        config: HostConfig,
        onProgress: (Long, Long) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        val dir = hostDir(name).also { it.mkdirs() }
        val jar = File(dir, "server.jar")
        // 原版需要解析真实 sha1 直链；Paper 用 api 固定格式
        val url = when (config.core) {
            Core.VANILLA -> resolveVanillaUrl(config.version)
            Core.PAPER -> serverJarUrl(config)
        }

        downloader.download(
            mirrors = Mirror.fallbackOrder.map { it.rewrite(url) } + url,
            target = jar,
            expectSize = 0L,
            onProgress = { downloaded -> onProgress(downloaded, -1L) },
        )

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

    /** 下发控制台指令。开服进程是独立 JVM，这里通过写入 stdin 由宿主转发。 */
    fun command(name: String, line: String): Boolean {
        val cmdFile = File(hostDir(name), ".cmd")
        return try {
            cmdFile.writeText(line + "\n", Charsets.UTF_8)
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun list(): List<String> =
        hostsRoot.listFiles()?.filter { it.isDirectory && File(it, "server.jar").isFile }
            ?.map { it.name } ?: emptyList()

    private fun serverJarUrl(config: HostConfig): String {
        // 原版 server.jar 走 BMCL 镜像（piston-data 会被 Mirror.rewrite 改写）
        return when (config.core) {
            Core.VANILLA -> "https://piston-data.mojang.com/v1/objects/PLACEHOLDER/server.jar"
            Core.PAPER -> "https://api.papermc.io/v2/projects/paper/versions/${config.version}/builds/latest/downloads/paper-${config.version}.jar"
        }
    }

    /** 真正解析原版 server.jar 的直链：从 manifest 拿版本元数据，再取 server 下载项。 */
    suspend fun resolveVanillaUrl(version: String): String = withContext(Dispatchers.IO) {
        val manifest = http.getString(Mirror.BMCLAPI.versionManifest)
        val json = Json { ignoreUnknownKeys = true }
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

    private fun javaMajorFor(version: String): Int {
        val parts = version.split(".").mapNotNull { it.toIntOrNull() }
        if (parts.size < 2) return 17
        val major = parts[0]
        val minor = parts[1]
        return when {
            major > 1 -> 25
            major == 1 && minor >= 21 -> 21
            major == 1 && minor >= 18 -> 17
            else -> 8
        }
    }
}
