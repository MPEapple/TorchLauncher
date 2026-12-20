package com.torch.launcher.core.network

enum class Mirror(
    val label: String,
    val versionManifest: String,
    val resourcesHost: String,
    val librariesHost: String,
    val assetsHost: String,
    val pistonMeta: String,
    val pistonData: String,
) {
    BMCLAPI(
        label = "BMCLAPI",
        versionManifest = "https://bmclapi2.bangbang93.com/mc/game/version_manifest_v2.json",
        resourcesHost = "https://bmclapi2.bangbang93.com",
        librariesHost = "https://bmclapi2.bangbang93.com/maven",
        assetsHost = "https://bmclapi2.bangbang93.com/assets",
        pistonMeta = "https://bmclapi2.bangbang93.com",
        pistonData = "https://bmclapi2.bangbang93.com",
    ),
    CERNET(
        label = "CERNET",
        versionManifest = "https://mirrors.cernet.edu.cn/bmclapi/mc/game/version_manifest_v2.json",
        resourcesHost = "https://mirrors.cernet.edu.cn/bmclapi",
        librariesHost = "https://mirrors.cernet.edu.cn/bmclapi/maven",
        assetsHost = "https://mirrors.cernet.edu.cn/bmclapi/assets",
        pistonMeta = "https://mirrors.cernet.edu.cn/bmclapi",
        pistonData = "https://mirrors.cernet.edu.cn/bmclapi",
    ),
    MOJANG(
        label = "Mojang",
        versionManifest = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json",
        resourcesHost = "https://resources.download.minecraft.net",
        librariesHost = "https://libraries.minecraft.net",
        assetsHost = "https://resources.download.minecraft.net",
        pistonMeta = "https://piston-meta.mojang.com",
        pistonData = "https://piston-data.mojang.com",
    );

    fun rewrite(url: String): String {
        val map = listOf(
            UpstreamHost.LIBRARIES to librariesHost,
            UpstreamHost.PISTON_DATA to pistonData,
            UpstreamHost.LAUNCHER to pistonData,
            UpstreamHost.PISTON_META to pistonMeta,
            UpstreamHost.LAUNCHER_META to pistonMeta,
            UpstreamHost.RESOURCES to resourcesHost,
        )
        for ((from, to) in map) {
            if (url.startsWith(from)) return to + url.removePrefix(from)
        }
        return url
    }

    val id: String get() = name

    companion object {
        val fallbackOrder: List<Mirror> = listOf(BMCLAPI, CERNET, MOJANG)

        fun byId(id: String?): Mirror = entries.firstOrNull { it.name == id } ?: BMCLAPI

        fun expand(url: String): List<String> {
            val out = LinkedHashSet<String>(4)
            for (m in fallbackOrder) out.add(m.rewrite(url))
            out.add(url)
            return out.toList()
        }
    }
}

object UpstreamHost {
    const val LIBRARIES = "https://libraries.minecraft.net"
    const val PISTON_DATA = "https://piston-data.mojang.com"
    const val LAUNCHER = "https://launcher.mojang.com"
    const val PISTON_META = "https://piston-meta.mojang.com"
    const val LAUNCHER_META = "https://launchermeta.mojang.com"
    const val RESOURCES = "https://resources.download.minecraft.net"
}
