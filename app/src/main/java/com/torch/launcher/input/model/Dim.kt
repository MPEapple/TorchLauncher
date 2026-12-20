package com.torch.launcher.input.model

sealed interface Dim {

    fun resolve(parent: Float, screenMin: Float): Float

    data object Zero : Dim {
        override fun resolve(parent: Float, screenMin: Float) = 0f
    }

    data class Percent(val value: Float) : Dim {
        override fun resolve(parent: Float, screenMin: Float) = parent * value
    }

    data class Screen(val value: Float) : Dim {
        override fun resolve(parent: Float, screenMin: Float) = screenMin * value
    }

    data class Dp(val value: Float) : Dim {
        override fun resolve(parent: Float, screenMin: Float) = value * Density.current
    }

    companion object {

        fun dp(v: Float): Dim = Dp(v)
        fun pct(v: Float): Dim = Percent(v)
        fun scr(v: Float): Dim = Screen(v)
    }
}

object Density {
    @Volatile
    var current: Float = 1f

    fun update(density: Float) {
        if (density > 0f) current = density
    }
}

data class Box(
    val x: Dim = Dim.Zero,
    val y: Dim = Dim.Zero,
    val width: Dim = Dim.Screen(0.12f),
    val height: Dim = Dim.Screen(0.12f),
) {
    fun resolveX(parentW: Float, screenMin: Float) = x.resolve(parentW, screenMin)
    fun resolveY(parentH: Float, screenMin: Float) = y.resolve(parentH, screenMin)
    fun resolveW(parentW: Float, screenMin: Float) = width.resolve(parentW, screenMin)
    fun resolveH(parentH: Float, screenMin: Float) = height.resolve(parentH, screenMin)
}

data class Corners(
    val topLeft: Float = 0f,
    val topRight: Float = 0f,
    val bottomRight: Float = 0f,
    val bottomLeft: Float = 0f,
) {
    companion object {
        fun all(r: Float) = Corners(r, r, r, r)
    }
}
