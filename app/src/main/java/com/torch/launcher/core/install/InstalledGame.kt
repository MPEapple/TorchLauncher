package com.torch.launcher.core.install

import com.torch.launcher.core.version.VersionJson
import java.io.File

data class InstalledGame(
    val versionId: String,
    val json: VersionJson,
    val clientJar: File,
    val libraries: List<File>,
    val assetsDir: File,
    val assetsIndex: String,
    val nativesDir: File,
    val javaMajor: Int,
)
