package com.torch.launcher.core.resource

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.util.zip.ZipFile

class PackScanner {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    enum class Kind { Resource, Shader }

    data class Pack(
        val file: File,
        val name: String,
        val description: String,
        val kind: Kind,
        val size: Long,
        val enabledInOptions: Boolean = false,
    )

    fun scan(instanceDir: File): List<Pack> {
        val enabled = readEnabledPacks(instanceDir)
        return scanDir(File(instanceDir, "resourcepacks"), Kind.Resource, enabled) +
            scanDir(File(instanceDir, "shaderpacks"), Kind.Shader, enabled)
    }

    private fun scanDir(dir: File, kind: Kind, enabled: Set<String>): List<Pack> {
        if (!dir.isDirectory) return emptyList()
        return dir.listFiles { f -> f.isFile && (f.name.endsWith(".zip") || f.isDirectory) }
            ?.mapNotNull { parse(it, kind, enabled) }
            ?.sortedBy { it.name.lowercase() }
            ?: emptyList()
    }

    private fun parse(file: File, kind: Kind, enabled: Set<String>): Pack? {
        val displayName = file.name.removeSuffix(".zip")
        var description = ""
        var format: Int? = null
        var isShader = kind == Kind.Shader

        if (file.isFile && file.name.endsWith(".zip", true)) {
            runCatching {
                ZipFile(file).use { zip ->
                    if (zip.getEntry("shaders/") != null ||
                        zip.entries().toList().any { it.name.startsWith("shaders/") }
                    ) {
                        isShader = true
                    }
                    val meta = zip.getEntry("pack.mcmeta")
                    if (meta != null) {
                        val text = zip.getInputStream(meta).bufferedReader().use { it.readText() }
                        val pack = json.parseToJsonElement(text).jsonObject["pack"]?.jsonObject
                        format = pack?.get("pack_format")?.jsonPrimitive?.content?.toIntOrNull()
                        description = pack?.get("description")?.jsonPrimitive?.content.orEmpty()
                    }
                }
            }
        } else if (file.isDirectory) {
            if (File(file, "shaders").isDirectory) isShader = true
            val meta = File(file, "pack.mcmeta")
            if (meta.isFile) {
                runCatching {
                    val pack = json.parseToJsonElement(meta.readText()).jsonObject["pack"]?.jsonObject
                    format = pack?.get("pack_format")?.jsonPrimitive?.content?.toIntOrNull()
                    description = pack?.get("description")?.jsonPrimitive?.content.orEmpty()
                }
            }
        }

        if (!isShader && format == null) return null

        return Pack(
            file = file,
            name = cleanName(description).ifBlank { displayName },
            description = cleanName(description),
            kind = if (isShader) Kind.Shader else Kind.Resource,
            size = if (file.isFile) file.length() else file.walkTopDown().filter { it.isFile }.sumOf { it.length() },
            enabledInOptions = enabled.any { it.contains(displayName, true) },
        )
    }

    private fun readEnabledPacks(instanceDir: File): Set<String> {
        val options = File(instanceDir, "options.txt")
        if (!options.isFile) return emptySet()
        return runCatching {
            val line = options.readLines().firstOrNull { it.startsWith("resourcePacks:") } ?: return emptySet()
            val raw = line.substringAfter(':')
            Regex(""""([^"]+)"""").findAll(raw).map { it.groupValues[1] }.toSet()
        }.getOrDefault(emptySet())
    }

    private fun cleanName(raw: String): String =
        raw.replace(Regex("§."), " ")
            .replace(Regex("""\{"text":"([^"]*)"}"""), "$1")
            .trim()

}
