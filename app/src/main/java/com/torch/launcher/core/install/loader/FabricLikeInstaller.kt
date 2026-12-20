package com.torch.launcher.core.install.loader

import com.torch.launcher.core.CoreMessages
import com.torch.launcher.core.download.DownloadQueue
import com.torch.launcher.core.download.FileDownloader
import com.torch.launcher.core.network.Mirror
import com.torch.launcher.core.network.TorchHttp
import com.torch.launcher.core.util.Paths
import com.torch.launcher.core.version.Library
import com.torch.launcher.core.version.VersionJson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File

class FabricLikeInstaller(
    private val http: TorchHttp,
    private val paths: Paths,
    private val queue: DownloadQueue,
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true; prettyPrint = true }

    data class Result(
        val versionId: String,
        val mainClass: String,
        val libraryCount: Int,
        val failed: List<String>,
    )

    suspend fun install(
        kind: LoaderCatalog.Kind,
        gameVersion: String,
        loaderVersion: String,
        onProgress: (String) -> Unit = {},
    ): Result = withContext(Dispatchers.IO) {
        val base = if (kind == LoaderCatalog.Kind.Quilt) QUILT_META else FABRIC_META
        val prefix = if (kind == LoaderCatalog.Kind.Quilt) "quilt" else "fabric"
        val url = "$base/versions/loader/$gameVersion/$loaderVersion/profile/json"

        onProgress(CoreMessages.loaderProfileFetching(kind.display))
        val text = http.getString(url)
        val profile = json.decodeFromString<VersionJson>(text)

        val versionId = "$prefix-$loaderVersion-$gameVersion"
        val dir = File(paths.versions, versionId).apply { mkdirs() }

        val fixed = profile.copy(id = versionId, inheritsFrom = gameVersion)
        val file = File(dir, "$versionId.json")
        file.writeText(json.encodeToString(VersionJson.serializer(), fixed))

        File(dir, "$versionId.profile.json").writeText(text)

        onProgress(CoreMessages.loaderLibraries(kind.display, fixed.libraries.size))
        val items = fixed.libraries.mapNotNull { it.toDownloadItem() }
        val failed = if (items.isEmpty()) emptyList() else queue.run(items) { r ->
            onProgress(CoreMessages.downloadProgress(r.doneFiles, r.totalFiles))
        }

        Result(
            versionId = versionId,
            mainClass = fixed.mainClass,
            libraryCount = fixed.libraries.size,
            failed = failed.map { it.second },
        )
    }

    private fun Library.toDownloadItem(): DownloadQueue.Item? {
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

    companion object {
        private const val FABRIC_META = "https://meta.fabricmc.net/v2"
        private const val QUILT_META = "https://meta.quiltmc.org/v3"
    }
}
