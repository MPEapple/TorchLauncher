package com.torch.launcher.core.mod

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

data class ModMeta(
    val id: String,
    val name: String,
    val version: String,
    val description: String = "",
    val authors: List<String> = emptyList(),
    val loader: Loader,
    val depends: Map<String, String> = emptyMap(),
    val breaks: Map<String, String> = emptyMap(),
    val environment: String = "*",
    val clientOnly: Boolean = false,
    val file: File? = null,
    val fileSize: Long = 0,
) {
    enum class Loader { Fabric, Quilt, Forge, NeoForge, Unknown }

    val display: String get() = if (name.isNotBlank()) name else id
}

object ModParser {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private const val FABRIC_META = "fabric.mod.json"
    private const val QUILT_META = "quilt.mod.json"
    private const val FORGE_TOML = "META-INF/mods.toml"
    private const val FORGE_LEGACY = "mcmod.info"

    fun parse(jar: File): ModMeta? {
        if (!jar.isFile || !jar.name.endsWith(".jar", true)) return null
        return runCatching {
            ZipFile(jar).use { zip ->
                when {
                    zip.getEntry(FABRIC_META) != null ->
                        parseFabricLike(read(zip, FABRIC_META), ModMeta.Loader.Fabric, jar)

                    zip.getEntry(QUILT_META) != null -> {
                        val meta = parseFabricLike(read(zip, QUILT_META), ModMeta.Loader.Quilt, jar)
                        meta
                    }

                    zip.getEntry(FORGE_TOML) != null ->
                        parseForgeToml(read(zip, FORGE_TOML), jar)

                    zip.getEntry(FORGE_LEGACY) != null ->
                        parseForgeLegacy(read(zip, FORGE_LEGACY), jar)

                    else -> null
                }
            }
        }.getOrNull()
    }

    private fun read(zip: ZipFile, name: String): String =
        zip.getInputStream(zip.getEntry(name)).bufferedReader().use { it.readText() }

    private fun parseFabricLike(text: String, loader: ModMeta.Loader, jar: File): ModMeta? {
        val root = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull() ?: return null

        val body = (root["quilt_loader"] as? JsonObject) ?: root

        val id = body["id"]?.jsonPrimitive?.contentOrNull ?: return null
        val version = body["version"]?.jsonPrimitive?.contentOrNull ?: "0"
        val meta = body["metadata"] as? JsonObject
        val name = body.str("name") ?: meta?.str("name") ?: id
        val desc = body.str("description") ?: meta?.str("description") ?: ""
        val authors = parseAuthors(body["authors"] ?: meta?.get("authors"))

        val depends = LinkedHashMap<String, String>()
        val breaks = LinkedHashMap<String, String>()
        readDeps(body["depends"], depends)
        readDeps(body["breaks"], breaks)

        val env = body["environment"]?.jsonPrimitive?.contentOrNull ?: "*"

        return ModMeta(
            id = id,
            name = name,
            version = version,
            description = desc,
            authors = authors,
            loader = loader,
            depends = depends,
            breaks = breaks,
            environment = env,
            clientOnly = env == "client",
            file = jar,
            fileSize = jar.length(),
        )
    }

    private fun parseAuthors(el: kotlinx.serialization.json.JsonElement?): List<String> {
        if (el == null) return emptyList()
        return when (el) {
            is JsonArray -> el.mapNotNull {
                when (it) {
                    is JsonPrimitive -> it.contentOrNull
                    is JsonObject -> it["name"]?.jsonPrimitive?.contentOrNull
                    else -> null
                }
            }
            is JsonPrimitive -> listOfNotNull(el.contentOrNull)
            else -> emptyList()
        }
    }

    private fun readDeps(el: kotlinx.serialization.json.JsonElement?, into: MutableMap<String, String>) {
        when (el) {
            is JsonObject -> el.forEach { (k, v) ->
                val range = when (v) {
                    is JsonPrimitive -> v.contentOrNull ?: ""
                    is JsonArray -> v.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.joinToString(" ")
                    else -> ""
                }
                into[k] = range
            }
            is JsonArray -> el.forEach {
                (it as? JsonPrimitive)?.contentOrNull?.let { id -> into[id] = "" }
            }
            else -> Unit
        }
    }

    private fun parseForgeToml(text: String, jar: File): ModMeta? {
        val mods = mutableListOf<MutableMap<String, String>>()
        var current: MutableMap<String, String>? = null
        var inMultiLine = false
        val multi = StringBuilder()
        var multiKey = ""

        val lines = text.lines()
        var i = 0
        while (i < lines.size) {
            val raw = lines[i]
            val line = raw.trim()

            if (inMultiLine) {
                if (line.contains("\"\"\"")) {
                    multi.append(line.substringBefore("\"\"\""))
                    current?.put(multiKey, multi.toString().trim())
                    inMultiLine = false
                    multi.clear()
                } else {
                    multi.append(line).append('\n')
                }
                i++
                continue
            }

            when {
                line.startsWith("[[mods]]") -> {
                    current = mutableMapOf()
                    mods.add(current)
                }
                line.startsWith("[") -> current = null
                line.contains('=') && current != null -> {
                    val key = line.substringBefore('=').trim()
                    var value = line.substringAfter('=').trim()
                    if (value.startsWith("\"\"\"")) {
                        val rest = value.removePrefix("\"\"\"")
                        if (rest.contains("\"\"\"")) {
                            value = rest.substringBefore("\"\"\"")
                        } else {
                            inMultiLine = true
                            multiKey = key
                            multi.append(rest).append('\n')
                        }
                        current[key] = value
                    } else {
                        current[key] = value.trim('"')
                    }
                }
            }
            i++
        }

        val first = mods.firstOrNull() ?: return null
        val id = first["modId"] ?: return null

        val deps = LinkedHashMap<String, String>()
        run {
            val re = Regex(
                """\[\[dependencies\.[^\]]+]]\s*\n([\s\S]*?)(?=\n\[|\z)""",
                RegexOption.MULTILINE,
            )
            re.findAll(text).forEach { m ->
                val block = m.groupValues[1]
                val depMod = Regex("""modId\s*=\s*"([^"]+)"""").find(block)?.groupValues?.get(1)
                val mandatory = Regex("""mandatory\s*=\s*(true|false)""").find(block)?.groupValues?.get(1)
                val range = Regex("""versionRange\s*=\s*"([^"]*)"""").find(block)?.groupValues?.get(1) ?: ""
                if (depMod != null && mandatory != "false") deps[depMod] = range
            }
        }

        return ModMeta(
            id = id,
            name = first["displayName"] ?: id,
            version = first["version"] ?: "0",
            description = first["description"] ?: "",
            authors = first["authors"]?.split(',')?.map { it.trim() } ?: emptyList(),
            loader = ModMeta.Loader.Forge,
            depends = deps,
            file = jar,
            fileSize = jar.length(),
        )
    }

    private fun parseForgeLegacy(text: String, jar: File): ModMeta? {
        val arr = runCatching { json.parseToJsonElement(text).jsonArray }.getOrNull()
            ?: return parseForgeLegacyObject(text, jar)
        val first = arr.firstOrNull()?.jsonObject ?: return null
        return fromLegacyObject(first, jar)
    }

    private fun parseForgeLegacyObject(text: String, jar: File): ModMeta? {
        val obj = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull() ?: return null
        val arr = obj["modList"] as? JsonArray ?: return null
        val first = arr.firstOrNull()?.jsonObject ?: return null
        return fromLegacyObject(first, jar)
    }

    private fun fromLegacyObject(o: JsonObject, jar: File): ModMeta? {
        val id = o["modid"]?.jsonPrimitive?.contentOrNull ?: return null
        return ModMeta(
            id = id,
            name = o["name"]?.jsonPrimitive?.contentOrNull ?: id,
            version = o["version"]?.jsonPrimitive?.contentOrNull ?: "0",
            description = o["description"]?.jsonPrimitive?.contentOrNull ?: "",
            authors = o["authorList"]?.let { el ->
                (el as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull }
            } ?: listOfNotNull(o["author"]?.jsonPrimitive?.contentOrNull),
            loader = ModMeta.Loader.Forge,
            file = jar,
            fileSize = jar.length(),
        )
    }
}

private fun JsonObject.str(key: String): String? =
    (this[key] as? JsonPrimitive)?.contentOrNull
