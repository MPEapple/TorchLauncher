package com.torch.launcher.core.runtime

import com.torch.launcher.core.server.ServersDat

import android.content.Context
import com.torch.launcher.core.CoreMessages
import android.graphics.SurfaceTexture
import android.os.Build
import android.view.Surface
import com.torch.launcher.core.util.Paths
import com.torch.launcher.core.version.Env
import com.torch.launcher.core.version.Library
import com.torch.launcher.core.version.VersionJson
import com.oracle.dalvik.VMLauncher
import com.tungsten.fclauncher.bridge.FCLBridge
import net.kdt.pojavlaunch.utils.JREUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import com.torch.launcher.core.Defaults
import com.torch.launcher.core.Protocol

class GameLauncher(
    private val ctx: Context,
    private val paths: Paths,
    private val jre: JreManager,
) {

    data class Spec(
        val versionId: String,
        val versionJson: VersionJson,
        val gameDir: File,
        val clientJar: File,
        val libraries: List<File>,
        val assetsDir: File,
        val assetsIndex: String,
        val javaMajor: Int,
        val memoryMb: Int,
        val width: Int,
        val height: Int,
        val playerName: String,
        val uuid: String,
        val accessToken: String,
        val versionType: String = Protocol.VERSION_TYPE_RELEASE,
        val extraJvmArgs: String = "",
        /** 联机快速加入：非空时启动后直连该 host:port（1.20+ 走官方 quickPlay）。 */
        val quickPlayServer: String? = null,

        val renderer: RendererSpec,
    )

    suspend fun launch(
        spec: Spec,
        surface: Surface,
        onLog: (String) -> Unit,
        onExit: (Int) -> Unit,
    ) = withContext(Dispatchers.IO) {
        // 联机快速加入：<1.20 无官方 quickPlay，写 servers.dat 让房主排第一；
        //               >=1.20 走 buildCommand 里的 --quickPlayMultiplayer。
        if (spec.quickPlayServer != null && !supportsQuickPlay(spec.versionId)) {
            val parts = spec.quickPlayServer.split(":")
            if (parts.size == 2) {
                val port = parts[1].toIntOrNull() ?: 25565
                ServersDat.writeMultiplayer(spec.gameDir, "联机房间", parts[0], port)
            }
        }
        val javaHome = jre.ensure(spec.javaMajor) { p -> onLog(CoreMessages.extractPercent((p * 100).toInt())) }
        val lwjglNatives = File(paths.runtime, "lwjgl/3.3.3/natives/arm64-v8a")
        val libraryPath = RuntimePaths.libraryPath(ctx, javaHome, lwjglNatives)

        val bridge = FCLBridge()
        bridge.setExitCallback { code -> onExit(code) }
        bridge.redirectStdout(spec.gameDir.absolutePath + "/latest.log")

        val thread = Thread({
            try {
                onLog(CoreMessages.log(CoreMessages.PREPARE_RUNTIME))
                RuntimeEnv.apply(ctx, javaHome, spec.gameDir, libraryPath, spec.renderer)

                onLog(CoreMessages.log(CoreMessages.LOAD_JRE_NATIVES))
                setupJavaRuntime(bridge, javaHome, onLog)

                onLog(CoreMessages.log(CoreMessages.LOAD_RENDERER))
                setupRenderer(bridge, spec.renderer, onLog)

                onLog(CoreMessages.log(CoreMessages.workingDir(spec.gameDir.absolutePath)))
                bridge.setWorkingDirectory(spec.gameDir.absolutePath)

                val args = buildCommand(spec, javaHome, lwjglNatives, libraryPath, onLog)
                bridge.setLibraryPath(libraryPath)
                bridge.installExitTrap()
                FCLBridge.initializeHooks()

                onLog(CoreMessages.log(CoreMessages.launchJvm(args.size)))
                val code = VMLauncher.launchJVM(args)
                onExit(code)
            } catch (t: Throwable) {
                onLog(CoreMessages.log(CoreMessages.launchFailed(t.javaClass.simpleName, t.message)))
                onExit(-1)
            }
        }, "torch-launch")
        thread.priority = Thread.MAX_PRIORITY

        JREUtils.setupBridgeWindow(surface)
        thread.start()
    }

    private fun setupJavaRuntime(bridge: FCLBridge, javaHome: File, log: (String) -> Unit) {
        val libSuffix = RuntimePaths.javaLibDir(javaHome)
        val jvmSuffix = RuntimePaths.jvmLibDir(javaHome, libSuffix)

        val candidates = listOf(
            File(javaHome, libSuffix.trimStart('/')),
            File(javaHome, "jre" + libSuffix),
        )
        val libDir = candidates.firstOrNull { File(it, "libjava.so").isFile }
            ?: candidates.firstOrNull { it.isDirectory }
            ?: File(javaHome, "lib")

        val jliDir = if (File(libDir, "jli/libjli.so").isFile) File(libDir, "jli") else libDir
        val jvmDir = File(libDir, jvmSuffix.trimStart('/'))

        val mustLoad = listOf(
            File(jliDir, "libjli.so"),
            File(jvmDir, "libjvm.so"),
        )
        mustLoad.forEach { lib ->
            val h = if (lib.isFile) bridge.dlopen(lib.absolutePath) else 0L
            log("[JRE] ${if (h != 0L) "ok  " else "miss"} ${lib.name}\n")
        }

        listOf(
            "libfreetype.so", "libverify.so", "libjava.so", "libnet.so", "libnio.so",
            "libawt.so", "libawt_headless.so", "libfontmanager.so", "libjimage.so", "libzip.so",
            "libmanagement.so", "libextnet.so",
        ).forEach { name ->
            val f = File(libDir, name)
            if (f.isFile) bridge.dlopen(f.absolutePath)
        }
    }

    private fun setupRenderer(bridge: FCLBridge, renderer: RendererSpec, log: (String) -> Unit) {
        val nativeDir = ctx.applicationInfo.nativeLibraryDir
        val openal = File(nativeDir, "libopenal.so")
        if (openal.isFile) bridge.dlopen(openal.absolutePath)

        val gl = File(nativeDir, renderer.glLib)
        val h = if (gl.isFile) bridge.dlopen(gl.absolutePath) else 0L
        log("[GL] ${if (h != 0L) "ok  " else "miss"} ${gl.name}\n")
    }

    private fun buildCommand(
        spec: Spec,
        javaHome: File,
        lwjglNatives: File,
        libraryPath: String,
        log: (String) -> Unit,
    ): Array<String> {
        val nativeDir = ctx.applicationInfo.nativeLibraryDir
        val classpath = buildClasspath(spec)
        val env = Env(
            osName = "linux",
            osArch = "aarch64",
            features = mapOf(
                "is_demo_user" to false,
                "has_custom_resolution" to true,
                "has_quick_plays_support" to (spec.quickPlayServer != null),
                "is_quick_play_singleplayer" to false,
                "is_quick_play_multiplayer" to (spec.quickPlayServer != null),
                "is_quick_play_realms" to false,
            ),
        )

        val session = ArgsBuilder.Session(
            playerName = spec.playerName,
            uuid = spec.uuid,
            accessToken = spec.accessToken,
            versionName = spec.versionId,
            versionType = spec.versionType,
            gameDir = spec.gameDir,
            assetsRoot = spec.assetsDir,
            assetsIndex = spec.assetsIndex,
            nativesDir = libraryPath,
            classpath = classpath,
            mainClass = spec.versionJson.mainClass,
            width = spec.width,
            height = spec.height,
        )
        val (fromJsonJvm, rawGameArgs) = ArgsBuilder().build(spec.versionJson, session, env)
        // 1.20+ 官方 quickPlay：直连联机房间主机（host:port）。
        // 附加在版本 JSON 参数之后，避免与 --server/--port 冲突。
        val gameArgs = if (spec.quickPlayServer != null) {
            rawGameArgs + listOf("--quickPlayMultiplayer", spec.quickPlayServer)
        } else rawGameArgs

        val defaults = mutableListOf(
            "-Xmx${spec.memoryMb}M",
            "-XX:ActiveProcessorCount=${Runtime.getRuntime().availableProcessors()}",
            "-Dos.name=Linux",
            "-Dos.version=Android-${Build.VERSION.RELEASE}",
            "-Djava.library.path=$libraryPath",
            "-Dorg.lwjgl.opengl.libname=${spec.renderer.glLib}",
            "-Dorg.lwjgl.egl.libname=${spec.renderer.eglLib}",
            "-Dorg.lwjgl.openal.libname=$nativeDir/libopenal.so",
            "-Dorg.lwjgl.freetype.libname=${lwjglNatives.absolutePath}/libfreetype.so",
            "-Dorg.lwjgl.librarypath=${lwjglNatives.absolutePath}",
            "-Dorg.lwjgl.system.allocator=system",
            "-Dorg.lwjgl.vulkan.libname=libvulkan.so",
            "-Duser.home=${spec.gameDir.absolutePath}",
            "-Duser.language=${Defaults.LOCALE_LANGUAGE}",
            "-Duser.country=${Defaults.LOCALE_COUNTRY}",
            "-Djava.io.tmpdir=${ctx.cacheDir.absolutePath}",
            "-Dfml.ignoreInvalidMinecraftCertificates=true",
            "-Dfml.ignorePatchDiscrepancies=true",
            "-Dfml.earlyprogresswindow=false",
            "-Dloader.disable_forked_guis=true",
            "-Dglfwstub.initEgl=false",
            "-Dminecraft.client.jar=${spec.clientJar.absolutePath}",
            "-Djna.boot.library.path=$nativeDir",
        )

        val merged = LinkedHashMap<String, String>()
        fun keyOf(a: String): String = when {
            a.startsWith("-D") -> a.substringBefore('=')
            a.startsWith("-Xmx") || a.startsWith("-Xms") -> a.take(4)
            a.startsWith("-cp") || a.startsWith("-classpath") -> "-cp"
            else -> a
        }
        val fromUser = spec.extraJvmArgs.split(' ', '\n', '\t')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        (defaults + fromJsonJvm + fromUser).forEach { merged[keyOf(it)] = it }

        val jvmArgs = merged.values.toMutableList()
        log(CoreMessages.log(CoreMessages.classpathEntries(classpath.size)))
        return (listOf("${javaHome.absolutePath}/bin/java") + jvmArgs + listOf(spec.versionJson.mainClass) + gameArgs)
            .toTypedArray()
    }

    private fun buildClasspath(spec: Spec): List<File> {
        val out = mutableListOf<File>()

        val lwjglDir = File(paths.runtime, "lwjgl/$LWJGL_VERSION")
        File(lwjglDir, "lwjgl.jar").takeIf { it.isFile }?.let(out::add)
        lwjglDir.listFiles()
            ?.filter { it.isFile && it.extension == "jar" && it.name != "lwjgl.jar" }
            ?.sortedBy { it.name }
            ?.forEach(out::add)

        out.addAll(spec.libraries)
        if (spec.clientJar.isFile) out.add(spec.clientJar)
        return out.distinct()
    }

    companion object {
        private const val LWJGL_VERSION = "3.3.3"

        /** 1.20+ 才有官方 quickPlay 参数；1.19- 走 servers.dat。 */
        private fun supportsQuickPlay(versionId: String): Boolean {
            val parts = versionId.removePrefix("release ").split(".")
            if (parts.size < 2) return false
            val major = parts[0].toIntOrNull() ?: return false
            val minor = parts[1].toIntOrNull() ?: return false
            return major > 1 || (major == 1 && minor >= 20)
        }
    }
}
