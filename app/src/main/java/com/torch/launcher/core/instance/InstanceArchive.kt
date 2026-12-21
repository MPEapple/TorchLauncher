package com.torch.launcher.core.instance

import com.torch.launcher.core.AppJsonPretty
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

class InstanceArchive(private val json: Json = AppJsonPretty) {

    @Serializable
    data class Manifest(
        val format: Int = 1,
        val name: String,
        val gameVersion: String,
        val loaderKind: String? = null,
        val loaderVersion: String? = null,
        val created: Long = System.currentTimeMillis(),
        val launcherVersion: String = "2.0.0",
    )

    data class Options(
        val includeSaves: Boolean = false,
        val includeLogs: Boolean = false,
        val includeMods: Boolean = true,
        val includeConfig: Boolean = true,
        val includeResourcePacks: Boolean = true,
        val includeShaderPacks: Boolean = true,
    )

    fun export(
        instanceDir: File,
        out: java.io.OutputStream,
        manifest: Manifest,
        options: Options = Options(),
    ): Boolean {
        if (!instanceDir.isDirectory) return false

        val skip = buildList {
            if (!options.includeLogs) add("logs")
            if (!options.includeSaves) add("saves")
            if (!options.includeMods) add("mods")
            if (!options.includeConfig) add("config")
            if (!options.includeResourcePacks) add("resourcepacks")
            if (!options.includeShaderPacks) add("shaderpacks")
            add("crash-reports")
            add(".torch_backups")
            add("natives")
            add("libraries")
        }

        return runCatching {
            ZipOutputStream(out.buffered()).use { zip ->

                zip.putNextEntry(ZipEntry(MANIFEST_NAME))
                zip.write(json.encodeToString(Manifest.serializer(), manifest).toByteArray())
                zip.closeEntry()

                instanceDir.walkTopDown()
                    .onEnter { dir ->
                        if (dir == instanceDir) return@onEnter true
                        val parts = dir.relativeTo(instanceDir).path.split('/')
                        parts.none { it in skip }
                    }
                    .filter { it.isFile }
                    .forEach { f ->
                        val rel = f.relativeTo(instanceDir).path
                        zip.putNextEntry(ZipEntry(rel))
                        f.inputStream().use { it.copyTo(zip) }
                        zip.closeEntry()
                    }
            }
            true
        }.getOrDefault(false)
    }

    fun readManifest(archive: File): Manifest? {
        if (!archive.isFile) return null
        return runCatching {
            ZipFile(archive).use { zip ->
                val entry = zip.getEntry(MANIFEST_NAME) ?: return@use null
                val text = zip.getInputStream(entry).bufferedReader().use { it.readText() }
                json.decodeFromString<Manifest>(text)
            }
        }.getOrNull()
    }

    fun import(archive: File, targetDir: File): Boolean {
        if (!archive.isFile) return false
        if (targetDir.isDirectory && targetDir.list()?.isNotEmpty() == true) return false
        targetDir.mkdirs()
        val canonical = targetDir.canonicalPath

        return runCatching {
            ZipFile(archive).use { zip ->
                for (entry in zip.entries()) {
                    if (entry.isDirectory) continue
                    if (entry.name == MANIFEST_NAME) continue
                    val out = File(targetDir, entry.name)

                    if (!out.canonicalPath.startsWith(canonical)) continue
                    out.parentFile?.mkdirs()
                    zip.getInputStream(entry).use { input ->
                        out.outputStream().use { input.copyTo(it) }
                    }
                }
            }
            true
        }.getOrDefault(false)
    }

    companion object {
        const val MANIFEST_NAME = "torch-instance.json"
    }
}
