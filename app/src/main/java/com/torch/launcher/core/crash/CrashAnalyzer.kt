package com.torch.launcher.core.crash

import java.io.File

object CrashAnalyzer {

    data class Report(
        val headline: String,
        val stack: List<String>,
        val javaVersion: String?,
        val allocatedMb: Int?,
        val gameVersion: String?,
        val modCount: Int?,
        val text: String,
    )

    fun analyze(file: File): Report {
        val text = runCatching { file.readText() }.getOrDefault("")
        val lines = text.lines()

        return Report(
            headline = headline(lines),
            stack = topStack(lines),
            javaVersion = Regex("""(?:java|JVM) version[^\n]*?(\d+[\w.+]*)""")
                .find(text)?.groupValues?.getOrNull(1),
            allocatedMb = Regex("""-Xmx(\d+)([mMgG])""").find(text)?.let { m ->
                val n = m.groupValues[1].toIntOrNull() ?: return@let null
                if (m.groupValues[2].equals("g", true)) n * 1024 else n
            },
            gameVersion = Regex("""Minecraft Version: ([\w.\-]+)""")
                .find(text)?.groupValues?.getOrNull(1),
            modCount = Regex("""Loaded (\d+) mods""")
                .find(text)?.groupValues?.getOrNull(1)?.toIntOrNull(),
            text = text,
        )
    }

    private fun headline(lines: List<String>): String {
        val caused = lines.firstOrNull { it.trimStart().startsWith("Caused by:") }
        if (caused != null) return caused.trim()
        val top = lines.firstOrNull {
            val t = it.trimStart()
            t.contains("Exception") || t.endsWith("Error") || t.contains("Error:")
        }
        return top?.trim() ?: "日志里没有异常信息"
    }

    private fun topStack(lines: List<String>): List<String> {
        val start = lines.indexOfFirst {
            val t = it.trimStart()
            t.startsWith("Caused by:") || t.contains("Exception") || t.contains("Error")
        }
        if (start < 0) return emptyList()
        val out = mutableListOf<String>()
        for (i in start until lines.size) {
            val line = lines[i]
            if (line.isBlank()) break
            val trimmed = line.trim()
            if (!trimmed.startsWith("at ") && !trimmed.startsWith("...") && i != start) break
            out += trimmed
            if (out.size >= STACK_MAX) break
        }
        return out
    }

    fun latestReport(instanceDir: File): File? {
        val dir = File(instanceDir, "crash-reports")
        if (!dir.isDirectory) return null
        return dir.listFiles { f -> f.name.endsWith(".txt") }
            ?.maxByOrNull { it.lastModified() }
    }

    private const val STACK_MAX = 20
}
