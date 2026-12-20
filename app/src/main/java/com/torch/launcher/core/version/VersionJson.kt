package com.torch.launcher.core.version

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class VersionJson(
    val id: String,
    val type: String = "release",
    val mainClass: String = "",
    @SerialName("minecraftArguments") val legacyArguments: String? = null,
    val arguments: Arguments? = null,
    val libraries: List<Library> = emptyList(),
    val downloads: Downloads? = null,
    @SerialName("assetIndex") val assetIndex: AssetIndex? = null,
    val assets: String? = null,
    @SerialName("javaVersion") val javaVersion: JavaVersion? = null,
    @SerialName("inheritsFrom") val inheritsFrom: String? = null,
    @SerialName("releaseTime") val releaseTime: String = "",
)

@Serializable
data class Arguments(
    val game: List<ArgumentNode> = emptyList(),
    val jvm: List<ArgumentNode> = emptyList(),
)

@Serializable(with = ArgumentNodeSerializer::class)
sealed interface ArgumentNode {
    data class Plain(val raw: String) : ArgumentNode
    data class Conditional(val rules: List<Rule>, val values: List<String>) : ArgumentNode

    fun flatten(env: Env): List<String> = when (this) {
        is Plain -> listOf(raw)
        is Conditional -> if (RuleEvaluator.allowed(rules, env)) values else emptyList()
    }
}

@Serializable
data class Library(
    val name: String,
    val downloads: LibraryDownloads? = null,

    val natives: Map<String, String>? = null,
    val rules: List<Rule>? = null,
    val extract: Extract? = null,

    val url: String? = null,
) {
    val isNative: Boolean get() = !natives.isNullOrEmpty()

    fun artifactPath(classifier: String? = null): String {
        val parts = name.split(':')
        if (parts.size < 3) return name.replace('.', '/') + ".jar"
        val (group, artifact, version) = Triple(parts[0], parts[1], parts[2])
        val cls = classifier ?: parts.getOrNull(3)
        val file = buildString {
            append(artifact).append('-').append(version)
            if (!cls.isNullOrBlank()) append('-').append(cls)
            append(".jar")
        }
        return group.replace('.', '/') + "/" + artifact + "/" + version + "/" + file
    }
}

@Serializable
data class LibraryDownloads(
    val artifact: Artifact? = null,
    val classifiers: Map<String, Artifact>? = null,
)

@Serializable
data class Artifact(
    val path: String? = null,
    val sha1: String? = null,
    val size: Long = 0L,
    val url: String = "",
)

@Serializable
data class Extract(val exclude: List<String> = emptyList())

@Serializable
data class Downloads(
    val client: Artifact? = null,
    val server: Artifact? = null,
)

@Serializable
data class AssetIndex(
    val id: String,
    val sha1: String? = null,
    val size: Long = 0,
    val totalSize: Long = 0,
    val url: String = "",
)

@Serializable
data class JavaVersion(
    val majorVersion: Int = 8,
    val component: String = "jre-legacy",
)
