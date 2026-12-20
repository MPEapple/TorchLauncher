package com.torch.launcher.core.install

import android.content.Context
import com.torch.launcher.core.DirName
import com.torch.launcher.core.Defaults
import com.torch.launcher.core.network.Mirror
import com.torch.launcher.core.network.UpstreamHost
import com.torch.launcher.core.CoreMessages
import com.torch.launcher.core.download.DownloadQueue
import com.torch.launcher.core.download.FileDownloader
import com.torch.launcher.core.network.TorchHttp
import com.torch.launcher.core.util.Paths
import com.torch.launcher.core.version.Env
import com.torch.launcher.core.version.JreCatalog
import com.torch.launcher.core.version.RuleEvaluator
import com.torch.launcher.core.version.VersionJson
import com.torch.launcher.core.version.VersionRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipInputStream

class GameInstaller(
    private val ctx: Context,
    private val paths: Paths,
    private val http: TorchHttp,
    private val downloader: FileDownloader,
    private val queue: DownloadQueue,
    private val versions: VersionRepository,
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    suspend fun install(
        instanceName: String,
        versionId: String,
        versionUrl: String?,
        onProgress: (InstallProgress) -> Unit,
    ): InstalledGame = withContext(Dispatchers.IO) {
        onProgress(InstallProgress(InstallStage.Resolve, versionId))

        val vj = versions.versionJson(versionId, versionUrl)
        val env = Env(
            osName = "linux",
            osArch = "aarch64",
            features = Defaults.FEATURES,
        )

        val instanceDir = paths.instance(instanceName).apply { mkdirs() }
        val nativesDir = File(instanceDir, DirName.NATIVES).apply { mkdirs() }
        val gameDir = File(instanceDir, DirName.GAME).apply { mkdirs() }

        val libs = vj.libraries.filter { RuleEvaluator.allowed(it.rules, env) }
        val libFiles = mutableListOf<File>()
        val nativeJars = mutableListOf<Pair<File, com.torch.launcher.core.version.Library>>()

        val libTasks = libs.mapNotNull { lib ->
            val art = lib.downloads?.artifact
            val path = art?.path ?: lib.artifactPath()
            if (lib.isNative) {
                val classifierKey = lib.natives?.get("linux") ?: return@mapNotNull null
                val cls = lib.downloads?.classifiers?.get(classifierKey) ?: return@mapNotNull null
                val dest = File(paths.libraries, cls.path ?: lib.artifactPath(classifierKey))
                nativeJars += dest to lib
                DownloadQueue.Item(
                    mirrors = Mirror.fallbackOrder.map { m ->
                        rewriteUrl(cls.url.ifBlank { "${UpstreamHost.LIBRARIES}/$path" }, m)
                    },
                    target = dest,
                    sha1 = cls.sha1,
                    size = cls.size,
                )
            } else {
                val dest = File(paths.libraries, path)
                libFiles += dest
                val raw = art?.url?.ifBlank { null }
                    ?: (lib.url ?: UpstreamHost.LIBRARIES).trimEnd('/') + "/" + path
                DownloadQueue.Item(
                    mirrors = Mirror.fallbackOrder.map { m -> rewriteUrl(raw, m) },
                    target = dest,
                    sha1 = art?.sha1,
                    size = art?.size ?: -1L,
                )
            }
        }

        val libFailed = if (libTasks.isEmpty()) emptyList() else queue.run(libTasks) { r ->
            onProgress(InstallProgress(InstallStage.Libraries, r.current, r.doneFiles, r.totalFiles))
        }

        val client = vj.downloads?.client
        val clientJar = File(paths.versions, "$versionId/$versionId.jar")
        if (client != null) {
            onProgress(InstallProgress(InstallStage.Client, "client.jar", 0, 1))
            val mirrors = Mirror.fallbackOrder.map { m ->
                if (m == Mirror.MOJANG) client.url
                else client.url.replace(UpstreamHost.PISTON_DATA, m.pistonData)
                    .replace("https://launcher.mojang.com", m.pistonData)
            }
            downloader.download(mirrors, clientJar, expectSize = client.size)
            onProgress(InstallProgress(InstallStage.Client, "client.jar", 1, 1))
        }

        onProgress(InstallProgress(InstallStage.Natives, "", 0, nativeJars.size))
        nativeJars.forEachIndexed { i, (jar, lib) ->
            if (jar.isFile) unzipNatives(jar, nativesDir, lib)
            onProgress(InstallProgress(InstallStage.Natives, jar.name, i + 1, nativeJars.size))
        }

        val assetIndex = vj.assetIndex
        val indexFile = File(paths.assetsIndexes, "${assetIndex?.id ?: vj.assets ?: versionId}.json")
        if (assetIndex != null) {
            indexFile.parentFile?.mkdirs()
            if (!indexFile.isFile) {
                val mirrors = Mirror.fallbackOrder.map { m ->
                    assetIndex.url.replace(UpstreamHost.PISTON_META, m.pistonMeta)
                        .replace(UpstreamHost.LAUNCHER_META, m.pistonMeta)
                }
                downloader.download(mirrors, indexFile, expectSize = assetIndex.size)
            }
            installAssets(indexFile, onProgress)
        }

        onProgress(InstallProgress(InstallStage.Done))

        InstalledGame(
            versionId = versionId,
            json = vj,
            clientJar = clientJar,
            libraries = libFiles.filter { it.isFile },
            assetsDir = paths.assets,
            assetsIndex = assetIndex?.id ?: vj.assets ?: versionId,
            nativesDir = nativesDir,
            javaMajor = vj.javaVersion?.majorVersion ?: JreCatalog.majorFor(versionId),
        )
    }

    data class VerifyReport(val checked: Int, val broken: Int, val failed: List<String>) {
        val ok: Boolean get() = failed.isEmpty()
    }

    suspend fun verify(
        versionId: String,
        onProgress: (done: Int, total: Int) -> Unit,
    ): VerifyReport = withContext(Dispatchers.IO) {
        val vj = versions.versionJson(versionId, null)
        val env = Env("linux", "aarch64", features = Defaults.FEATURES)

        val targets = mutableListOf<Pair<File, String>>()

        vj.downloads?.client?.let { c ->
            val jar = File(paths.versions, "$versionId/$versionId.jar")
            val sha = c.sha1
            if (sha.isNullOrBlank()) targets += jar to "" else targets += jar to sha
        }

        vj.libraries.filter { RuleEvaluator.allowed(it.rules, env) }.forEach { lib ->
            val art = lib.downloads?.artifact
            val path = art?.path ?: lib.artifactPath()
            val dest = File(paths.libraries, path)
            val sha = art?.sha1.orEmpty()
            targets += dest to sha
        }

        val broken = java.util.concurrent.atomic.AtomicInteger(0)
        val failed = java.util.Collections.synchronizedList(mutableListOf<String>())
        val done = java.util.concurrent.atomic.AtomicInteger(0)
        val total = targets.size
        val sem = Semaphore(DownloadQueue.DEFAULT_TOTAL_CONCURRENCY)

        coroutineScope {
            targets.map { (file, sha) ->
                async(Dispatchers.IO) {
                    sem.withPermit {
                        var bad = false
                        if (!file.isFile) {
                            bad = true
                        } else if (sha.isNotBlank()) {
                            bad = runCatching { sha1(file).equals(sha, true) }.getOrDefault(false).not()
                        }
                        if (bad) {
                            broken.incrementAndGet()
                            if (file.exists() && !file.delete()) failed += file.name
                        }
                        val n = done.incrementAndGet()
                        if (n % 20 == 0 || n == total) onProgress(n, total)
                    }
                }
            }.awaitAll()
        }

        val indexId = vj.assetIndex?.id ?: vj.assets ?: versionId
        val indexFile = File(paths.assetsIndexes, "$indexId.json")
        var assetChecked = 0
        val assetBroken = java.util.concurrent.atomic.AtomicInteger(0)

        if (indexFile.isFile) {
            val objects = runCatching {
                json.parseToJsonElement(indexFile.readText()).jsonObject["objects"]?.jsonObject
            }.getOrNull()

            if (objects != null) {
                val hashes = objects.values.mapNotNull { el ->
                    (el as? kotlinx.serialization.json.JsonObject)?.get("hash")?.jsonPrimitive?.content
                }
                assetChecked = hashes.size
                coroutineScope {
                    hashes.chunked(64).map { chunk ->
                        async(Dispatchers.IO) {
                            chunk.forEach { h ->
                                val f = assetFile(h)
                                if (!f.isFile || !runCatching { sha1(f) }.getOrDefault("").equals(h, true)) {
                                    assetBroken.incrementAndGet()
                                    if (f.exists()) f.delete()
                                }
                            }
                        }
                    }.awaitAll()
                }
            }
        }

        VerifyReport(
            checked = total + assetChecked,
            broken = broken.get() + assetBroken.get(),
            failed = failed.toList(),
        )
    }

    private suspend fun installAssets(indexFile: File, onProgress: (InstallProgress) -> Unit) {
        val root = json.parseToJsonElement(indexFile.readText()).jsonObject
        val objects = root["objects"]?.jsonObject ?: return
        val items = objects.entries.mapNotNull { (_, el) ->
            val o = el.jsonObject
            val hash = o["hash"]?.jsonPrimitive?.content ?: return@mapNotNull null
            val size = o["size"]?.jsonPrimitive?.content?.toLongOrNull() ?: -1L
            DownloadQueue.Item(
                mirrors = Mirror.fallbackOrder.map { "${it.resourcesHost}/$hash" },
                target = assetFile(hash),
                sha1 = hash,
                size = size,
            )
        }

        onProgress(InstallProgress(InstallStage.Assets, "", 0, items.size))
        if (items.isEmpty()) return

        val failed = queue.run(items) { r ->
            onProgress(InstallProgress(InstallStage.Assets, r.doneFiles.toString(), r.doneFiles, r.totalFiles))
        }
        if (failed.isNotEmpty()) throw IllegalStateException(CoreMessages.ASSETS_FAILED + " ${failed.size}")
        onProgress(InstallProgress(InstallStage.Assets, total = items.size, done = items.size))
    }

    private fun assetFile(hash: String) = File(paths.assetsObjects, "${hash.take(2)}/$hash")

    private fun rewriteUrl(url: String, m: Mirror): String = when {
        url.startsWith(UpstreamHost.LIBRARIES) -> url.replace(UpstreamHost.LIBRARIES, m.librariesHost)
        url.startsWith(UpstreamHost.PISTON_DATA) -> url.replace(UpstreamHost.PISTON_DATA, m.pistonData)
        url.startsWith(UpstreamHost.LAUNCHER) -> url.replace(UpstreamHost.LAUNCHER, m.pistonData)
        url.startsWith(UpstreamHost.PISTON_META) -> url.replace(UpstreamHost.PISTON_META, m.pistonMeta)
        else -> url
    }

    private fun unzipNatives(jar: File, destDir: File, lib: com.torch.launcher.core.version.Library) {
        val excludes = lib.extract?.exclude ?: listOf("META-INF/")
        runCatching {
            ZipInputStream(jar.inputStream().buffered()).use { zis ->
                var e = zis.nextEntry
                while (e != null) {
                    val name = e.name
                    if (!e.isDirectory && excludes.none { name.startsWith(it) } &&
                        (name.endsWith(".so") || name.endsWith(".dylib") || name.endsWith(".dll"))
                    ) {
                        val out = File(destDir, File(name).name)
                        out.outputStream().use { os -> zis.copyTo(os) }
                    }
                    e = zis.nextEntry
                }
            }
        }
    }

    fun sha1(file: File): String {
        val md = MessageDigest.getInstance("SHA-1")
        file.inputStream().use { ins ->
            val buf = ByteArray(Defaults.DOWNLOAD_BUFFER_BYTES)
            while (true) {
                val n = ins.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }
}
