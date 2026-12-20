package com.torch.launcher.core.mod

object ModGraph {

    private val BUILTIN = setOf(
        "minecraft", "java", "fabricloader", "fabric-api", "quilt_loader",
        "forge", "neoforge", "javafml", "lowcodefml", "mcp",
    )

    data class Issue(
        val kind: Kind,
        val modId: String,
        val modName: String,
        val detail: String,
        val file: String?,
    ) {
        enum class Kind {
            MissingDependency, DuplicateId, Incompatible, CircularDependency, WrongEnvironment,
        }
    }

    data class Analysis(
        val mods: List<ModMeta>,
        val issues: List<Issue>,

        val loadOrder: List<ModMeta>,
    ) {
        val hasBlocking: Boolean
            get() = issues.any {
                it.kind == Issue.Kind.MissingDependency ||
                    it.kind == Issue.Kind.DuplicateId ||
                    it.kind == Issue.Kind.CircularDependency
            }
    }

    fun analyze(mods: List<ModMeta>, clientSide: Boolean = true): Analysis {
        val issues = mutableListOf<Issue>()
        val byId = HashMap<String, MutableList<ModMeta>>()

        for (m in mods) {
            byId.getOrPut(m.id) { mutableListOf() }.add(m)
            if (clientSide && m.environment == "server") {
                issues.add(
                    Issue(
                        Issue.Kind.WrongEnvironment, m.id, m.display,
                        "这是服务端专用模组，装进客户端会崩", m.file?.name,
                    )
                )
            }
        }

        for ((id, list) in byId) {
            if (list.size > 1) {
                issues.add(
                    Issue(
                        Issue.Kind.DuplicateId, id, list.first().display,
                        "有 ${list.size} 个文件都是 $id：${list.mapNotNull { it.file?.name }.joinToString()}",
                        list.first().file?.name,
                    )
                )
            }
        }

        for (m in mods) {
            for ((depId, range) in m.depends) {
                if (depId in BUILTIN) continue
                val candidates = byId[depId]
                if (candidates == null) {
                    issues.add(
                        Issue(
                            Issue.Kind.MissingDependency, m.id, m.display,
                            "缺少前置 $depId ${if (range.isBlank()) "" else "($range)"}",
                            m.file?.name,
                        )
                    )
                    continue
                }
                if (range.isNotBlank() && candidates.none { VersionRange.matches(it.version, range) }) {
                    issues.add(
                        Issue(
                            Issue.Kind.MissingDependency, m.id, m.display,
                            "前置 $depId 版本不符，需要 $range，现有 ${candidates.joinToString { it.version }}",
                            m.file?.name,
                        )
                    )
                }
            }
        }

        for (m in mods) {
            for ((otherId, range) in m.breaks) {
                val hits = byId[otherId] ?: continue
                if (hits.any { VersionRange.matches(it.version, range) }) {
                    issues.add(
                        Issue(
                            Issue.Kind.Incompatible, m.id, m.display,
                            "与 $otherId 不兼容（$range）", m.file?.name,
                        )
                    )
                }
            }
        }

        val cycle = findCycle(byId)
        if (cycle != null) {
            issues.add(
                Issue(
                    Issue.Kind.CircularDependency, cycle.first(), cycle.first(),
                    "循环依赖：${cycle.joinToString(" → ")}",
                    byId[cycle.first()]?.firstOrNull()?.file?.name,
                )
            )
        }

        return Analysis(mods, issues, topoSort(byId))
    }

    private fun findCycle(byId: Map<String, List<ModMeta>>): List<String>? {
        val white = byId.keys.toMutableSet()
        val gray = mutableSetOf<String>()
        val stack = ArrayDeque<String>()

        fun dfs(id: String): List<String>? {
            if (id in gray) {
                val idx = stack.indexOf(id)
                return if (idx >= 0) stack.drop(idx) + id else listOf(id)
            }
            if (id !in white) return null
            white.remove(id)
            gray.add(id)
            stack.addLast(id)

            val mod = byId[id]?.firstOrNull()
            mod?.depends?.keys?.forEach { dep ->
                if (dep in byId) dfs(dep)?.let { return it }
            }
            stack.removeLast()
            gray.remove(id)
            return null
        }

        for (id in byId.keys.toList()) {
            if (id !in white) continue
            val c = dfs(id)
            if (c != null) return c
        }
        return null
    }

    private fun topoSort(byId: Map<String, List<ModMeta>>): List<ModMeta> {
        val visited = HashSet<String>()
        val out = mutableListOf<ModMeta>()

        fun visit(id: String) {
            if (!visited.add(id)) return
            val mod = byId[id]?.firstOrNull() ?: return
            mod.depends.keys.sorted().forEach { dep -> if (dep in byId) visit(dep) }
            out.add(mod)
        }

        byId.keys.sorted().forEach { visit(it) }

        for ((_, list) in byId) list.drop(1).forEach { out.add(it) }
        return out
    }
}
