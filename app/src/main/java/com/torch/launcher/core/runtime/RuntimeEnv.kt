package com.torch.launcher.core.runtime

import android.content.Context
import android.system.ErrnoException
import android.system.Os
import java.io.File

/**
 * 游戏进程环境准备。
 *
 * 环境变量命名遵循 libpojavexec（Amethyst 底座）的读取约定：
 * - `AMETHYST_RENDERER`：渲染器选择（egl_bridge.c 读取）
 * - `POJAV_NATIVEDIR` / `TMPDIR` / `FORCE_VSYNC`：native 路径与行为开关
 *
 * 旧底座（FCL）的私有约定 `DALVIK_JAVAVM` / `DALVIK_APPLICATION` /
 * `FCL_NATIVEDIR` / `POJAV_RENDERER` 已随底座替换一并移除。
 */
object RuntimeEnv {

    /**
     * 在游戏启动前写好进程级环境变量。
     * 必须在 JVM 装载之前调用，native 侧初始化时按这些值分流。
     */
    fun apply(
        ctx: Context,
        javaHome: File,
        gameDir: File,
        libraryPath: String,
        renderer: RendererSpec,
    ) {
        val nativeDir = ctx.applicationInfo.nativeLibraryDir
        val systemPath = System.getenv("PATH") ?: ""

        set("HOME", gameDir.absolutePath)
        set("JAVA_HOME", javaHome.absolutePath)
        set("PATH", "${javaHome.absolutePath}/bin:$systemPath")
        set("LD_LIBRARY_PATH", libraryPath)
        set("TMPDIR", ctx.cacheDir.absolutePath)
        set("POJAV_NATIVEDIR", nativeDir)

        set("ALSOFT_DRIVERS", "opensl")
        set("AMETHYST_RENDERER", renderer.id)
        renderer.env.forEach { (k, v) -> set(k, v) }
        set("FORCE_VSYNC", "false")
    }

    /**
     * 写入进程环境变量。环境残缺会让游戏必然启动失败，
     * 因此失败时显式上抛（fail fast），不静默吞掉。
     */
    private fun set(key: String, value: String) {
        try {
            Os.setenv(key, value, true)
        } catch (e: ErrnoException) {
            throw IllegalStateException("设置环境变量失败: $key=${value.take(64)}", e)
        }
    }
}
