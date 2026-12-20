package com.torch.launcher.core.install.loader

import com.torch.launcher.core.network.TorchHttp
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class LoaderCatalog(private val http: TorchHttp) {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    enum class Kind(val display: String) {
        Fabric("Fabric"),
        Quilt("Quilt"),
        Forge("Forge"),
        NeoForge("NeoForge"),
        OptiFine("OptiFine"),
        Vanilla("原版"),
    }

    data class Entry(
        val loaderVersion: String,

        val versionId: String,
        val kind: Kind,

        val stable: Boolean = true,
    )

    suspend fun list(kind: Kind, gameVersion: String): List<Entry> = when (kind) {
        Kind.Fabric -> fabricLike(FABRIC_META, "fabric", gameVersion)
        Kind.Quilt -> fabricLike(QUILT_META, "quilt", gameVersion)
        Kind.Forge -> forge(gameVersion)
        Kind.NeoForge -> neoforge(gameVersion)
        Kind.OptiFine -> optifine(gameVersion)
        Kind.Vanilla -> emptyList()
    }

    private suspend fun fabricLike(base: String, prefix: String, gameVersion: String): List<Entry> {
        val url = "$base/versions/loader/$gameVersion"
        val text = runCatching { http.getString(url) }.getOrNull() ?: return emptyList()
        val arr = runCatching { json.parseToJsonElement(text).jsonArray }.getOrNull() ?: return emptyList()
        return arr.mapNotNull { el ->
            val loader = el.jsonObject["loader"]?.jsonObject ?: return@mapNotNull null
            val v = loader["version"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            Entry(
                loaderVersion = v,
                versionId = "$prefix-$v-$gameVersion",
                kind = if (prefix == "fabric") Kind.Fabric else Kind.Quilt,
                stable = loader["stable"]?.jsonPrimitive?.contentOrNull != "false",
            )
        }
    }

    private suspend fun forge(gameVersion: String): List<Entry> {
        val text = runCatching {
            http.getString("$FORGE_MAVEN/net/minecraftforge/forge/maven-metadata.xml")
        }.getOrNull() ?: return emptyList()
        return versionsFromMetadata(text)

            .filter { it.startsWith("$gameVersion-") }
            .map { full ->
                val forgeVer = full.removePrefix("$gameVersion-")
                Entry(
                    loaderVersion = forgeVer,
                    versionId = "forge-$gameVersion-$forgeVer",
                    kind = Kind.Forge,
                    stable = !forgeVer.contains("beta", true) && !forgeVer.contains("alpha", true),
                )
            }
    }

    private suspend fun neoforge(gameVersion: String): List<Entry> {
        val text = runCatching {
            http.getString("$NEOFORGE_MAVEN/net/neoforged/neoforge/maven-metadata.xml")
        }.getOrNull() ?: return emptyList()

        val prefix = gameVersion.split('.').let { p ->
            if (p.size >= 2) "${p[1]}.${p.getOrElse(2) { "0" }}" else ""
        }
        return versionsFromMetadata(text)
            .filter { prefix.isNotEmpty() && it.startsWith(prefix + ".") }
            .map { v ->
                Entry(
                    loaderVersion = v,
                    versionId = "neoforge-$gameVersion-$v",
                    kind = Kind.NeoForge,
                    stable = !v.contains("beta", true),
                )
            }
    }

    private suspend fun optifine(gameVersion: String): List<Entry> {
        val text = runCatching { http.getString("$BMCLAPI/optifine/$gameVersion") }.getOrNull()
            ?: return emptyList()
        val arr = runCatching { json.parseToJsonElement(text).jsonArray }.getOrNull() ?: return emptyList()
        return arr.mapNotNull { el ->
            val obj = runCatching { el.jsonObject }.getOrNull() ?: return@mapNotNull null
            val type = obj["type"]?.jsonPrimitive?.contentOrNull ?: "HD_U"
            val patch = obj["patch"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val tag = "${type}_$patch"
            Entry(tag, "OptiFine_${gameVersion}_$tag", Kind.OptiFine, stable = true)
        }
    }

    private fun versionsFromMetadata(xml: String): List<String> {
        val out = mutableListOf<String>()
        val re = Regex("<version>([^<]+)</version>")
        re.findAll(xml).forEach { out.add(it.groupValues[1].trim()) }
        return out.reversed()
    }

    companion object {
        private const val FABRIC_META = "https://meta.fabricmc.net/v2"
        private const val QUILT_META = "https://meta.quiltmc.org/v3"
        private const val FORGE_MAVEN = "https://maven.minecraftforge.net"
        private const val NEOFORGE_MAVEN = "https://maven.neoforged.net/releases"
        const val BMCLAPI = "https://bmclapi2.bangbang93.com"
    }
}
