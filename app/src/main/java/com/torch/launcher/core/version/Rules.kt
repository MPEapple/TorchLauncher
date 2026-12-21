package com.torch.launcher.core.version

import kotlinx.serialization.Serializable

@Serializable
data class Rule(
    val action: String,
    val os: OsRule? = null,
    val features: Map<String, Boolean>? = null,
) {
    @Serializable
    data class OsRule(
        val name: String? = null,
        val arch: String? = null,
        val version: String? = null,
    )
}

data class Env(
    val osName: String = "linux",
    val osArch: String = "aarch64",
    val osVersion: String = System.getProperty("os.version") ?: "",
    val features: Map<String, Boolean> = emptyMap(),
)

object RuleEvaluator {

    /**
     * 按 Mojang 规则表决定某个库/参数在当前环境是否可用。
     * 规则是顺序覆盖的：后匹配的 allow/disallow 会盖掉前面的结果，
     * 所以不能遇到第一个 allow 就返回，必须走完整张表。
     */
    fun allowed(rules: List<Rule>?, env: Env): Boolean {
        if (rules.isNullOrEmpty()) return true
        var result = false
        for (r in rules) {
            if (!matches(r, env)) continue
            result = when (r.action) {
                "allow" -> true
                "disallow" -> false
                else -> result
            }
        }
        return result
    }

    private fun matches(rule: Rule, env: Env): Boolean {
        rule.os?.let { os ->
            os.name?.let { if (!it.equals(env.osName, true)) return false }
            os.arch?.let { if (!archMatches(it, env.osArch)) return false }
        }
        rule.features?.forEach { (k, want) ->
            val has = env.features[k] ?: false
            if (has != want) return false
        }
        return true
    }

    /**
     * Mojang 规则里的架构名和 JVM 的 os.arch 取值不是一套：
     * 规则写 arm64，JVM 报 aarch64；写 x86_64，JVM 报 amd64。这里做一层等价映射。
     */
    private fun archMatches(mcArch: String, javaArch: String): Boolean = when (mcArch) {
        "x86" -> javaArch in setOf("i386", "x86", "i686")
        "x86_64" -> javaArch in setOf("amd64", "x86_64")
        "arm64" -> javaArch in setOf("aarch64", "arm64")
        "arm32" -> javaArch in setOf("arm", "armv7l", "armv7")
        else -> mcArch == javaArch
    }
}
