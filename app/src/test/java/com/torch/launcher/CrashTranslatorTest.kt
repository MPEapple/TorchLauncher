package com.torch.launcher

import com.torch.launcher.core.crash.CrashAnalyzer
import com.torch.launcher.core.crash.CrashConfidence
import com.torch.launcher.core.crash.CrashTranslator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CrashTranslatorTest {

    @Test
    fun translatesOutOfMemory() {
        val report = report(
            headline = "Caused by: java.lang.OutOfMemoryError: Java heap space",
            text = "java.lang.OutOfMemoryError: Java heap space\nMinecraft Version: 1.20.1\n",
            allocatedMb = 1024,
        )

        val diagnosis = CrashTranslator.translate(report)

        assertEquals("内存不够用了", diagnosis.summary)
        assertTrue(diagnosis.reason.contains("1024MB"))
        assertTrue(diagnosis.causes.any { it.contains("分配内存上限偏低") })
        assertEquals(CrashConfidence.HIGH, diagnosis.confidence)
    }

    @Test
    fun translatesUnsupportedClassVersion() {
        val report = report(
            headline = "Caused by: java.lang.UnsupportedClassVersionError: mod has been compiled by a more recent version",
            text = "UnsupportedClassVersionError\nJVM version: 17.0.9\n",
            javaVersion = "17.0.9",
        )

        val diagnosis = CrashTranslator.translate(report)

        assertEquals("Java 版本太低了", diagnosis.summary)
        assertTrue(diagnosis.reason.contains("17.0.9"))
        assertTrue(diagnosis.suggestions.any { it.contains("Java 17") })
    }

    @Test
    fun translatesMissingDependencyWithSuspect() {
        val report = report(
            headline = "Caused by: net.fabricmc.loader.api.metadata.ModDependencyException: Unmet dependency",
            text = "NoClassDefFoundError: com/example/dependency/MissingThing\n",
            stack = listOf(
                "at com.example.dependency.MissingThing.init(MissingThing.java:12)",
                "at net.minecraft.client.main.Main.main(Main.java:220)",
            ),
        )

        val diagnosis = CrashTranslator.translate(report)

        assertEquals("好像缺了某个前置模组", diagnosis.summary)
        assertEquals("com.example.dependency", diagnosis.suspect)
        assertTrue(diagnosis.suggestions.any { it.contains("前置") })
    }

    @Test
    fun translatesGraphicsFailure() {
        val report = report(
            headline = "Caused by: org.lwjgl.glfw.GLFWException: GLFW init failed",
            text = "glfwInit failed\nOpenGL ES 3.0 required\n",
        )

        val diagnosis = CrashTranslator.translate(report)

        assertEquals("画面渲染没能启动", diagnosis.summary)
        assertTrue(diagnosis.suggestions.any { it.contains("渲染器") })
    }

    @Test
    fun translatesForgeModFileFailure() {
        val report = report(
            headline = "Caused by: net.minecraftforge.fml.loading.ModFileException: Invalid mod file",
            text = "ModFileException: Failed to load mod file from examplemod.jar\n",
            stack = listOf("at com.example.mod.ForgeEntry.init(ForgeEntry.java:18)"),
        )

        val diagnosis = CrashTranslator.translate(report)

        assertEquals("Forge 没能读懂这个模组文件", diagnosis.summary)
        assertTrue(diagnosis.suggestions.any { it.contains("重新下载") })
        assertEquals("com.example.mod", diagnosis.suspect)
    }

    @Test
    fun translatesFabricMixinConflict() {
        val report = report(
            headline = "Caused by: org.spongepowered.asm.mixin.transformer.throwables.MixinApplyError: Mixin apply failed",
            text = "mixin conflict detected in com.example.mod.mixin.MixinPlayer\n",
            stack = listOf("at com.example.mod.mixin.MixinPlayer.onTick(MixinPlayer.java:42)"),
        )

        val diagnosis = CrashTranslator.translate(report)

        assertEquals("模组之间的补丁打架了", diagnosis.summary)
        assertTrue(diagnosis.causes.any { it.contains("同一段游戏代码") })
    }

    @Test
    fun translatesNoSuchMethodMismatch() {
        val report = report(
            headline = "Caused by: java.lang.NoSuchMethodError: com.example.api.Thing.init",
            text = "NoSuchMethodError: com.example.api.Thing.init()V\n",
        )

        val diagnosis = CrashTranslator.translate(report)

        assertEquals("模组调用了不存在的方法", diagnosis.summary)
        assertTrue(diagnosis.suggestions.any { it.contains("配套版本") })
    }

    @Test
    fun translatesMissingOrLockedFile() {
        val report = report(
            headline = "Caused by: java.io.FileNotFoundException: config/example.toml (Access is denied)",
            text = "java.io.FileNotFoundException: config/example.toml\n",
        )

        val diagnosis = CrashTranslator.translate(report)

        assertEquals("游戏找不到或打不开文件", diagnosis.summary)
        assertTrue(diagnosis.suggestions.any { it.contains("存储权限") })
    }

    @Test
    fun translatesStackOverflow() {
        val report = report(
            headline = "Caused by: java.lang.StackOverflowError",
            text = "java.lang.StackOverflowError\nat com.example.mod.Config.load(Config.java:9)\n",
            stack = listOf("at com.example.mod.Config.load(Config.java:9)"),
        )

        val diagnosis = CrashTranslator.translate(report)

        assertEquals("配置或模组逻辑绕进死循环了", diagnosis.summary)
        assertTrue(diagnosis.suggestions.any { it.contains("备份") })
    }

    @Test
    fun translatesClassCastConflict() {
        val report = report(
            headline = "Caused by: java.lang.ClassCastException: class a cannot be cast to class b",
            text = "ClassCastException: com.example.mod.PlayerData cannot be cast to com.other.mod.PlayerData\n",
        )

        val diagnosis = CrashTranslator.translate(report)

        assertEquals("两个模组对同一个对象理解不一致", diagnosis.summary)
        assertTrue(diagnosis.causes.any { it.contains("界面元素") })
    }

    @Test
    fun fallsBackWhenNoRuleMatches() {
        val report = report(
            headline = "Something odd happened",
            text = "A quiet but unexplained failure.\n",
        )

        val diagnosis = CrashTranslator.translate(report)

        assertEquals("这份日志还没被火把看懂", diagnosis.summary)
        assertEquals(CrashConfidence.LOW, diagnosis.confidence)
        assertTrue(diagnosis.suggestions.isNotEmpty())
    }

    private fun report(
        headline: String,
        text: String,
        stack: List<String> = emptyList(),
        javaVersion: String? = null,
        allocatedMb: Int? = null,
        gameVersion: String? = null,
        modCount: Int? = null,
    ): CrashAnalyzer.Report = CrashAnalyzer.Report(
        headline = headline,
        stack = stack,
        javaVersion = javaVersion,
        allocatedMb = allocatedMb,
        gameVersion = gameVersion,
        modCount = modCount,
        text = text,
    )
}
