package com.torch.launcher.core.util

import android.content.Context
import com.torch.launcher.core.DirName
import java.io.File

class Paths(ctx: Context) {
    val root: File = ctx.filesDir
    val cache: File = ctx.cacheDir
    val versionPath: File get() = versions
    val instances: File = File(root, DirName.INSTANCES)
    val shared: File = File(root, DirName.SHARED)
    val libraries: File = File(shared, DirName.LIBRARIES)
    val assets: File = File(shared, DirName.ASSETS)
    val assetsIndexes: File = File(assets, DirName.ASSET_INDEXES)
    val assetsObjects: File = File(assets, DirName.ASSET_OBJECTS)
    val versions: File = File(shared, DirName.VERSIONS)
    val runtime: File = File(root, DirName.RUNTIME)
    val logs: File = File(root, DirName.LOGS)

    fun instance(name: String): File = File(instances, name)
    fun instanceGame(name: String): File = File(instance(name), DirName.GAME)
    fun instanceMods(name: String): File = File(instanceGame(name), DirName.MODS)

    fun ensure() {
        listOf(instances, shared, libraries, assets, assetsIndexes, assetsObjects, versions, runtime, logs, cache)
            .forEach { it.mkdirs() }
    }
}
