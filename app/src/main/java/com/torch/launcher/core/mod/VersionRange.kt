package com.torch.launcher.core.mod

object VersionRange {

    fun matches(version: String, range: String): Boolean {
        val r = range.trim()
        if (r.isEmpty() || r == "*") return true

        if (r.startsWith("[") || r.startsWith("(")) {
            return matchesMath(r, version)
        }

        if (r.contains(' ') && !r.startsWith("^") && !r.startsWith("~")) {
            return r.split(' ').filter { it.isNotBlank() }.all { matches(version, it) }
        }

        if (r.startsWith("^")) return matchesCaret(version, r.removePrefix("^"))
        if (r.startsWith("~")) return matchesTilde(version, r.removePrefix("~"))
        if (r.startsWith(">=")) return compare(version, r.removePrefix(">=")) >= 0
        if (r.startsWith("<=")) return compare(version, r.removePrefix("<=")) <= 0
        if (r.startsWith(">")) return compare(version, r.removePrefix(">")) > 0
        if (r.startsWith("<")) return compare(version, r.removePrefix("<")) < 0
        if (r.startsWith("=")) return compare(version, r.removePrefix("=")) == 0
        if (r.endsWith(".x") || r.endsWith(".*")) {
            val prefix = r.dropLast(2)
            return version == prefix || version.startsWith("$prefix.")
        }
        return compare(version, r) == 0
    }

    private fun matchesMath(range: String, version: String): Boolean {
        val trimmed = range.trim()
        val inner = trimmed.substring(1, (trimmed.length - 1).coerceAtLeast(1))
        val parts = inner.split(',')
        if (parts.isEmpty()) return true

        val lower = parts.getOrNull(0)?.trim().orEmpty()
        val upper = parts.getOrNull(1)?.trim().orEmpty()
        val lowerInclusive = range.startsWith("[")

        if (lower.isNotEmpty()) {
            val c = compare(version, lower)
            if (if (lowerInclusive) c < 0 else c <= 0) return false
        }
        if (upper.isNotEmpty()) {
            val c = compare(version, upper)
            val upperInclusive = range.endsWith("]")
            if (if (upperInclusive) c > 0 else c >= 0) return false
        }
        return true
    }

    private fun matchesCaret(version: String, base: String): Boolean {
        val b = numeric(base)
        val v = numeric(version)
        if (b.isEmpty() || v.isEmpty()) return true
        if (compare(version, base) < 0) return false
        val major = b[0]
        return v[0] == major && (major != "0" || v.getOrNull(1) == b.getOrNull(1))
    }

    private fun matchesTilde(version: String, base: String): Boolean {
        val b = numeric(base)
        val v = numeric(version)
        if (b.size < 2 || v.size < 2) return compare(version, base) >= 0
        if (compare(version, base) < 0) return false
        return v[0] == b[0] && v[1] == b[1]
    }

    fun compare(a: String, b: String): Int {
        val x = numeric(a)
        val y = numeric(b)
        val n = maxOf(x.size, y.size)
        for (i in 0 until n) {
            val xi = x.getOrNull(i)?.toLongOrNull() ?: 0L
            val yi = y.getOrNull(i)?.toLongOrNull() ?: 0L
            if (xi != yi) return xi.compareTo(yi)
        }

        if (a.length != b.length) return a.length.compareTo(b.length)
        return 0
    }

    private fun numeric(v: String): List<String> =
        v.split(Regex("[^0-9]+")).filter { it.isNotEmpty() }
}
