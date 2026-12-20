package com.torch.launcher.core.runtime

import android.content.Context
import java.io.File

object RuntimePaths {

    fun javaLibDir(javaHome: File): String {
        val arch = readRelease(javaHome)["OS_ARCH"] ?: return "/lib"
        val candidates = when (arch) {
            "aarch64", "arm64" -> listOf("aarch64", "arm64")
            "arm" -> listOf("arm", "arm32")
            else -> listOf(arch)
        }
        for (a in candidates) {
            val dir = File(javaHome, "lib/$a")
            if (dir.isDirectory) return "/lib/$a"
        }
        return "/lib"
    }

    fun jvmLibDir(javaHome: File, javaLibDir: String): String {
        val base = File(javaHome, javaLibDir.trimStart('/'))
        return if (File(base, "server/libjvm.so").isFile) "/server" else "/client"
    }

    fun readRelease(javaHome: File): Map<String, String> {
        val f = File(javaHome, "release")
        if (!f.isFile) return emptyMap()
        return f.readLines()
            .mapNotNull { line ->
                val i = line.indexOf('=')
                if (i <= 0) null
                else line.substring(0, i).trim() to line.substring(i + 1).trim().trim('"')
            }
            .toMap()
    }

    fun isJdk8(javaHome: File): Boolean =
        readRelease(javaHome)["JAVA_VERSION"]?.startsWith("1.8") == true

    fun libraryPath(
        ctx: Context,
        javaHome: File,
        lwjglNatives: File?,
    ): String {
        val libDir = javaLibDir(javaHome)
        val jvmDir = jvmLibDir(javaHome, libDir)
        val sb = StringBuilder()

        sb.append(javaHome.absolutePath).append(libDir).append(':')
        sb.append(javaHome.absolutePath).append(libDir).append("/jli").append(':')
        if (isJdk8(javaHome)) {
            sb.append(javaHome.absolutePath).append("/jre").append(libDir).append(jvmDir).append(':')
            sb.append(javaHome.absolutePath).append("/jre").append(libDir).append(':')
        } else {
            sb.append(javaHome.absolutePath).append(libDir).append(jvmDir).append(':')
        }

        lwjglNatives?.let { if (it.isDirectory) sb.append(it.absolutePath).append(':') }

        val nativeDir = ctx.applicationInfo.nativeLibraryDir
        val libDirName = if (is64Bit()) "lib64" else "lib"
        listOf(
            "/system/$libDirName",
            "/vendor/$libDirName",
            "/vendor/$libDirName/hw",
            "/system_ext/$libDirName",
        ).forEach { sb.append(it).append(':') }

        sb.append(nativeDir)
        return sb.toString()
    }

    fun is64Bit(): Boolean = android.os.Process.is64Bit()
}
