package com.torch.launcher.core.runtime

import com.torch.launcher.core.version.Env
import com.torch.launcher.core.version.Library
import com.torch.launcher.core.version.RuleEvaluator
import com.torch.launcher.core.Defaults
import com.torch.launcher.core.Protocol
import com.torch.launcher.core.version.VersionJson
import java.io.File

class ArgsBuilder {

    data class Session(
        val playerName: String,
        val uuid: String,
        val accessToken: String,
        val userType: String = "legacy",
        val versionName: String,
        val versionType: String = Protocol.VERSION_TYPE_RELEASE,
        val gameDir: File,
        val assetsRoot: File,
        val assetsIndex: String,
        val nativesDir: String,
        val classpath: List<File>,
        val mainClass: String,
        val width: Int = Defaults.WINDOW_WIDTH,
        val height: Int = Defaults.WINDOW_HEIGHT,
        val userProperties: String = "{}",
        val profileProperties: String = "{}",

        val extraJvm: List<String> = emptyList(),

        val libraryDirectory: File? = null,
        val launcherVersion: String = JvmTuner.LAUNCHER_VERSION,

        val authlibAgent: String? = null,
    )

    fun build(v: VersionJson, s: Session, env: Env = Env()): Pair<List<String>, List<String>> {
        val cp = s.classpath.joinToString(File.pathSeparator) { it.absolutePath }
        val repl = mapOf(
            "auth_player_name" to s.playerName,
            "auth_uuid" to s.uuid,
            "auth_access_token" to s.accessToken,
            "auth_session" to s.accessToken,
            "auth_xuid" to Protocol.AUTH_XUID_PLACEHOLDER,
            "user_type" to s.userType,
            "user_properties" to s.userProperties,
            "profile_properties" to s.profileProperties,
            "version_name" to s.versionName,
            "version_type" to s.versionType,
            "game_directory" to s.gameDir.absolutePath,
            "assets_root" to s.assetsRoot.absolutePath,
            "game_assets" to s.assetsRoot.absolutePath,
            "assets_index_name" to s.assetsIndex,
            "natives_directory" to s.nativesDir,
            "classpath" to cp,
            "classpath_separator" to File.pathSeparator,
            "library_directory" to (s.libraryDirectory?.absolutePath ?: ""),
            "launcher_name" to "火把",
            "launcher_version" to s.launcherVersion,
            "resolution_width" to s.width.toString(),
            "resolution_height" to s.height.toString(),
        )

        val jvm = mutableListOf<String>()

        s.authlibAgent?.let { jvm += it }
        jvm += s.extraJvm
        if (v.arguments != null) {
            v.arguments.jvm.forEach { jvm += it.flatten(env).map { a -> subst(a, repl) } }
        } else {

            jvm += listOf("-Djava.library.path=\${natives_directory}")
            jvm += "-cp"
            jvm += "\${classpath}"
        }

        val game = mutableListOf<String>()
        when {
            v.arguments != null -> v.arguments.game.forEach { game += it.flatten(env).map { a -> subst(a, repl) } }
            !v.legacyArguments.isNullOrBlank() -> game += tokenize(v.legacyArguments).map { subst(it, repl) }
        }
        return jvm to game
    }

    fun command(javaBin: String, jvm: List<String>, mainClass: String, game: List<String>): List<String> =
        buildList {
            add(javaBin)
            addAll(jvm)
            add(mainClass)
            addAll(game)
        }

    fun applicableLibraries(v: VersionJson, env: Env = Env()): List<Library> =
        v.libraries.filter { RuleEvaluator.allowed(it.rules, env) }

    private fun subst(s: String, repl: Map<String, String>): String {
        if ('$' !in s) return s
        var out = s
        for ((k, valv) in repl) out = out.replace("\${$k}", valv)
        return out
    }

    private fun tokenize(raw: String): List<String> {
        val out = mutableListOf<String>()
        val sb = StringBuilder()
        var quote = false
        for (c in raw) {
            when {
                c == '"' -> quote = !quote
                c.isWhitespace() && !quote -> if (sb.isNotEmpty()) { out += sb.toString(); sb.clear() }
                else -> sb.append(c)
            }
        }
        if (sb.isNotEmpty()) out += sb.toString()
        return out
    }
}
