package com.torch.launcher.core.instance

import kotlinx.serialization.Serializable

@Serializable
data class Instance(
    val id: String,
    val name: String,
    val versionId: String,
    val memoryMb: Int = com.torch.launcher.core.Defaults.MEMORY_MB,
    val jvmArgs: String = "",
    val loader: String = "",
    val loaderVersion: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val lastPlayedAt: Long = 0L,
) {
    val displayName: String get() = name.ifBlank { versionId }

    val loaderLabel: String
        get() = when {
            loader.isBlank() -> "原版"
            loaderVersion.isBlank() -> loader
            else -> "$loader $loaderVersion"
        }
}
