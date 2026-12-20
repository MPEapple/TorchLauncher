package com.torch.launcher.core.version

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class VersionManifest(
    val latest: Latest,
    val versions: List<VersionEntry>,
) {
    @Serializable
    data class Latest(
        val release: String = "",
        val snapshot: String = "",
    )
}

@Serializable
data class VersionEntry(
    val id: String,
    val type: String,
    val url: String,
    val time: String = "",
    @SerialName("releaseTime") val releaseTime: String = "",
) {
    val isRelease: Boolean get() = type == "release"
    val isSnapshot: Boolean get() = type == "snapshot"
    val isOld: Boolean get() = type.startsWith("old_")
}
