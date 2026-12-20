package com.torch.launcher.core.runtime

import java.io.File

object JvmTuner {

    data class Profile(
        val maxHeapMb: Int,
        val minHeapMb: Int,
        val gcFlags: List<String>,
        val systemFlags: List<String>,
    ) {
        val all: List<String> get() = buildList {
            add("-Xmx${maxHeapMb}M")
            add("-Xms${minHeapMb}M")
            addAll(gcFlags)
            addAll(systemFlags)
        }
    }

    fun profile(totalRamMb: Int, requestedMb: Int = 0): Profile {
        val ceiling = limitFor(totalRamMb)
        val heap = if (requestedMb > 0) requestedMb.coerceAtMost(ceiling).coerceAtLeast(MIN_HEAP) else recommend(totalRamMb)

        val gc = if (heap < SERIAL_THRESHOLD) {
            listOf(
                "-XX:+UseSerialGC",
                "-XX:MaxMetaspaceSize=192M",
                "-XX:+UseCompressedOops",
            )
        } else {
            listOf(
                "-XX:+UseG1GC",
                "-XX:G1NewSizePercent=15",
                "-XX:G1MaxNewSizePercent=35",
                "-XX:MaxGCPauseMillis=$TARGET_PAUSE_MS",
                "-XX:MaxMetaspaceSize=320M",
                "-XX:+UseCompressedOops",

                "-XX:InitiatingHeapOccupancyPercent=40",
            )
        }

        return Profile(
            maxHeapMb = heap,
            minHeapMb = (heap / MIN_HEAP_DIVISOR).coerceAtLeast(MIN_XMS),
            gcFlags = gc,
            systemFlags = emptyList(),
        )
    }

    fun pathFlags(
        gameDir: File,
        nativesDir: String,
        tmpDir: File,
    ): List<String> = listOf(
        "-Dfile.encoding=UTF-8",
        "-Dstdout.encoding=UTF-8",
        "-Dstderr.encoding=UTF-8",
        "-Djava.library.path=$nativesDir",

        "-Dorg.lwjgl.system.SharedLibraryExtractPath=${File(tmpDir, "lwjgl").apply { mkdirs() }.absolutePath}",
        "-Dorg.lwjgl.librarypath=$nativesDir",
        "-Djna.tmpdir=${File(tmpDir, "jna").apply { mkdirs() }.absolutePath}",
        "-Dio.netty.native.workdir=${File(tmpDir, "netty").apply { mkdirs() }.absolutePath}",
        "-Duser.home=${gameDir.absolutePath}",
        "-Dminecraft.launcher.brand=TorchLauncher",
        "-Dminecraft.launcher.version=$LAUNCHER_VERSION",

        "-Djava.awt.headless=true",

        "-XX:-CreateCoredumpOnCrash",
    )

    fun rendererFlags(rendererId: String): List<String> = when (rendererId) {
        "angle" -> listOf(
            "-Dorg.lwjgl.opengl.libname=libGLESv2_angle.so",
            "-DANGLE_DEFAULT_PLATFORM=vulkan",
        )
        "virgl" -> listOf("-Dorg.lwjgl.opengl.libname=libGL.so.1")
        "gl4es" -> listOf("-Dorg.lwjgl.opengl.libname=libgl4es_114.so")
        "mesa" -> listOf(
            "-Dorg.lwjgl.opengl.libname=libGL.so.1",
            "-DMESA_GL_VERSION_OVERRIDE=4.6",
            "-DMESA_GLSL_VERSION_OVERRIDE=460",
        )
        else -> emptyList()
    }

    fun limitFor(totalRamMb: Int): Int =
        (totalRamMb * HEAP_RATIO).toInt().coerceIn(MIN_HEAP, MAX_HEAP_CEILING)

    private fun recommend(totalRamMb: Int): Int = when {
        totalRamMb >= 12000 -> 4096
        totalRamMb >= 8000 -> 3072
        totalRamMb >= 6000 -> 2560
        totalRamMb >= 4000 -> 1536
        else -> 1024
    }

    fun deviceTotalRamMb(): Int {
        return runCatching {
            val line = File("/proc/meminfo").readLines().firstOrNull { it.startsWith("MemTotal:") }
                ?: return@runCatching 0
            val kb = line.filter { it.isDigit() }.toLongOrNull() ?: return@runCatching 0
            (kb / 1024).toInt()
        }.getOrDefault(0)
    }

    const val LAUNCHER_VERSION = "2.0.0"
    private const val HEAP_RATIO = 0.40
    private const val MIN_HEAP = 512
    private const val MAX_HEAP_CEILING = 4096
    private const val SERIAL_THRESHOLD = 1536
    private const val TARGET_PAUSE_MS = 40
    private const val MIN_HEAP_DIVISOR = 4
    private const val MIN_XMS = 256
}
