package com.torch.launcher.core.install.loader

import java.util.concurrent.TimeUnit

import com.torch.launcher.core.AppJsonPretty
import com.torch.launcher.core.CoreMessages
import com.torch.launcher.core.download.DownloadQueue
import com.torch.launcher.core.network.Mirror
import com.torch.launcher.core.network.TorchHttp
import com.torch.launcher.core.util.Paths
import com.torch.launcher.core.version.Library
import com.torch.launcher.core.version.VersionJson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.util.zip.ZipFile

class ForgeLikeInstaller(
    private val http: TorchHttp,
    private val paths: Paths,
    private val queue: DownloadQueue,
    private val javaHome: () -> File?,
) {
    private val json = AppJsonPretty

    data class Result(
        val versionId: String,
        val libraryCount: Int,
        val processorCount: Int,
        val failed: List<String>,
        val log: List<String>,
    )

    suspend fun install(
        kind: LoaderCatalog.Kind,
        gameVersion: String,
        loaderVersion: String,
        installerUrl: String,
        profilePath: String,
        versionId: String,
        onProgress: (String) -> Unit = {},
    ): Result = withContext(Dispatchers.IO) {
        val log = mutableListOf<String>()

        val cacheDir = File(paths.cache, CACHE_DIR).apply { mkdirs() }
        val installer = File(cacheDir, "${kind.name.lowercase()}-$loaderVersion-installer.jar")
        onProgress(CoreMessages.loaderInstallerDownloading(kind.display))
        if (!installer.isFile || installer.length() == 0L) {
            queue.downloadMirrors(Mirror.expand(installerUrl), installer)
        }

        val root = File(cacheDir, "unpack-$loaderVersion").apply { deleteRecursively(); mkdirs() }
        unzip(installer, root)

        val profileFile = File(root, profilePath)
        if (!profileFile.isFile) throw IllegalStateException(CoreMessages.missingInstallerProfile(profilePath))
        val profile = json.parseToJsonElement(profileFile.readText()).jsonObject

        val versionFile = resolveVersion(root, profile, paths.versions.absolutePath)
        val versionJson = json.decodeFromString<VersionJson>(versionFile.readText())

        val targetDir = File(paths.versions, versionId).apply { mkdirs() }
        val finalJson = versionJson.copy(id = versionId, inheritsFrom = gameVersion)
        File(targetDir, "$versionId.json")
            .writeText(json.encodeToString(VersionJson.serializer(), finalJson))

        val extraLibs = parseLibraries(profile["libraries"] as? JsonArray)
        onProgress(CoreMessages.loaderLibraries(kind.display, extraLibs.size + finalJson.libraries.size))

        val items = (finalJson.libraries + extraLibs).mapNotNull { it.toItem() }
        val failed = if (items.isEmpty()) emptyList() else queue.run(items) { r ->
            onProgress(CoreMessages.downloadProgress(r.doneFiles, r.totalFiles))
        }

        val processors = profile["processors"] as? JsonArray ?: JsonArray(emptyList())
        val data = profile["data"] as? JsonObject ?: JsonObject(emptyMap())

        val vars = HashMap<String, String>()
        for ((k, v) in data) {
            val obj = v as? JsonObject ?: continue
            val raw = obj["client"]?.jsonPrimitive?.contentOrNull ?: continue
            vars[k] = resolveDataValue(raw)
        }
        vars["SIDE"] = SIDE_CLIENT
        vars["MINECRAFT_VERSION"] = gameVersion
        vars["ROOT"] = paths.root.absolutePath
        vars["INSTALLER"] = installer.absolutePath
        vars["LIBRARY_DIR"] = paths.libraries.absolutePath
        File(paths.versions, gameVersion).listFiles()?.firstOrNull { it.name.endsWith(".jar") }
            ?.let { vars["MINECRAFT_JAR"] = it.absolutePath }

        val java = resolveJava() ?: throw IllegalStateException(CoreMessages.NO_JAVA_FOR_FORGE)

        var ran = 0
        for ((index, el) in processors.withIndex()) {
            val p = el.jsonObject

            val sides = p["sides"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull }
            if (sides != null && SIDE_CLIENT !in sides) continue

            onProgress(CoreMessages.processorRunning(index + 1, processors.size))
            val out = runProcessor(p, vars, java, log)
            if (out != 0) {
                log.add(CoreMessages.processorFailed(index + 1, out))
                throw IllegalStateException(CoreMessages.processorFailed(index + 1, out))
            }

            (p["outputs"] as? JsonObject)?.forEach { (key, value) ->
                val target = (value as? JsonPrimitive)?.contentOrNull ?: return@forEach
                vars[key.removeSurrounding("{", "}")] = resolveDataValue(target)
            }
            ran++
        }

        root.deleteRecursively()

        Result(
            versionId = versionId,
            libraryCount = items.size,
            processorCount = ran,
            failed = failed.map { it.second },
            log = log,
        )
    }

    private fun runProcessor(p: JsonObject, vars: Map<String, String>, java: File, log: MutableList<String>): Int {
        val cp = (p["classpath"] as? JsonArray)
            ?.mapNotNull { it.jsonPrimitive.contentOrNull }
            ?.map { resolveDataValue(it) }
            ?: emptyList()
        val jar = p["jar"]?.jsonPrimitive?.contentOrNull?.let { resolveDataValue(it) } ?: return -1

        val mainClass = readMainClass(File(jar)) ?: return -1
        val args = (p["args"] as? JsonArray)
            ?.mapNotNull { it.jsonPrimitive.contentOrNull }
            ?.map { expand(it, vars) }
            ?: emptyList()

        val command = buildList {
            add(java.absolutePath)
            add("-cp")
            add(cp.joinToString(File.pathSeparator))
            add(mainClass)
            addAll(args)
        }

        log.add(CoreMessages.processorCommand(mainClass))

        val proc = ProcessBuilder(command)
            .directory(paths.root)
            .redirectErrorStream(true)
            .start()

        val tail = ArrayDeque<String>()
        val reader = Thread {
            runCatching {
                proc.inputStream.bufferedReader().useLines { lines ->
                    lines.forEach { line ->
                        synchronized(tail) {
                            if (tail.size >= LOG_TAIL) tail.removeFirst()
                            tail.addLast(line)
                        }
                    }
                }
            }
        }.apply { isDaemon = true }
        reader.start()

        // 处理器卡住时不能无限等，日志读完之前就可能一直挂着
        if (!proc.waitFor(PROCESSOR_TIMEOUT_MS, TimeUnit.MILLISECONDS)) {
            proc.destroyForcibly()
            reader.join(2_000)
            log.add("处理器超过 ${PROCESSOR_TIMEOUT_MS / 60_000} 分钟未结束，已强制终止")
            synchronized(tail) { log.addAll(tail) }
            return -1
        }
        reader.join(2_000)
        val code = proc.exitValue()
        if (code != 0) synchronized(tail) { log.addAll(tail) }
        return code
    }

    private fun expand(raw: String, vars: Map<String, String>): String {

        if (raw.startsWith("[") && raw.endsWith("]")) {
            return resolveDataValue(raw)
        }
        var s = raw
        for ((k, v) in vars) s = s.replace("{$k}", v)
        return s
    }

    private fun resolveDataValue(raw: String): String {
        if (raw.startsWith("[") && raw.endsWith("]")) {
            val inner = raw.substring(1, raw.length - 1)
            return mavenPath(inner).let { File(paths.libraries, it).absolutePath }
        }
        if (raw.startsWith("./") || raw.startsWith("../")) {
            return File(paths.root, raw).canonicalPath
        }
        return raw
    }

    private fun mavenPath(coords: String): String {
        val (body, ext) = if (coords.contains('@')) {
            coords.substringBefore('@') to coords.substringAfter('@')
        } else {
            coords to "jar"
        }
        val p = body.split(':')
        if (p.size < 3) return body
        val group = p[0].replace('.', '/')
        val artifact = p[1]
        val version = p[2]
        val classifier = p.getOrNull(3)
        val file = if (classifier.isNullOrBlank()) "$artifact-$version.$ext"
        else "$artifact-$version-$classifier.$ext"
        return "$group/$artifact/$version/$file"
    }

    private fun readMainClass(jar: File): String? {
        if (!jar.isFile) return null
        return runCatching {
            ZipFile(jar).use { zip ->
                val entry = zip.getEntry("META-INF/MANIFEST.MF") ?: return@use null
                zip.getInputStream(entry).bufferedReader().readLines()
                    .firstOrNull { it.startsWith("Main-Class:", true) }
                    ?.substringAfter(':')
                    ?.trim()
            }
        }.getOrNull()
    }

    private fun resolveVersion(root: File, profile: JsonObject, versionPath: String?): File {
        versionPath?.let {
            val f = File(root, it)
            if (f.isFile) return f
        }

        val inline = profile["versionInfo"] as? JsonObject
        if (inline != null) {
            val f = File(root, "inline-version.json")
            f.writeText(inline.toString())
            return f
        }
        val f = File(root, "version.json")
        if (f.isFile) return f
        throw IllegalStateException(CoreMessages.missingInstallerProfile("version.json"))
    }

    private fun parseLibraries(arr: JsonArray?): List<Library> {
        if (arr == null) return emptyList()
        return arr.mapNotNull { el ->
            runCatching { json.decodeFromString<Library>(el.toString()) }.getOrNull()
        }
    }

    private fun Library.toItem(): DownloadQueue.Item? {
        val artifact = downloads?.artifact
        if (artifact?.url != null) {
            return DownloadQueue.Item(
                mirrors = Mirror.expand(artifact.url),
                target = File(paths.libraries, artifactPath()),
                sha1 = artifact.sha1,
                size = artifact.size,
                name = name,
            )
        }
        val root = url ?: return null
        return DownloadQueue.Item(
            mirrors = Mirror.expand(root.trimEnd('/') + "/" + artifactPath()),
            target = File(paths.libraries, artifactPath()),
            name = name,
        )
    }

    private fun resolveJava(): File? {
        val home = javaHome() ?: return null
        val bin = File(home, "bin/java")
        return if (bin.isFile) bin else null
    }

    private fun unzip(jar: File, target: File) {
        java.util.zip.ZipInputStream(jar.inputStream().buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val out = File(target, entry.name)

                if (!out.canonicalPath.startsWith(target.canonicalPath)) continue
                if (entry.isDirectory) {
                    out.mkdirs()
                } else {
                    out.parentFile?.mkdirs()
                    out.outputStream().use { zip.copyTo(it) }
                }
                zip.closeEntry()
            }
        }
    }

    companion object {
        const val SIDE_CLIENT = "client"
        private const val CACHE_DIR = "loaders"
        private const val LOG_TAIL = 24
    }
}

private const val PROCESSOR_TIMEOUT_MS = 10 * 60_000L
