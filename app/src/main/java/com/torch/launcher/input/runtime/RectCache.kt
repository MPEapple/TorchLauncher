package com.torch.launcher.input.runtime

import com.torch.launcher.input.model.Widget

class Rect(
    var left: Float = 0f,
    var top: Float = 0f,
    var right: Float = 0f,
    var bottom: Float = 0f,
) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top

    fun set(l: Float, t: Float, r: Float, b: Float) {
        left = l; top = t; right = r; bottom = b
    }

    fun contains(x: Float, y: Float) = x >= left && x <= right && y >= top && y <= bottom
}

object RectCache {

    private val cache = HashMap<String, Rect>()
    private var screenW = 0f
    private var screenH = 0f

    fun onScreenSize(width: Float, height: Float) {
        if (width == screenW && height == screenH) return
        screenW = width
        screenH = height
        cache.clear()
    }

    fun of(w: Widget): Rect {
        cache[w.id]?.let { return it }
        val minSide = minOf(screenW, screenH)
        val r = Rect()
        val l = w.box.resolveX(screenW, minSide)
        val t = w.box.resolveY(screenH, minSide)
        val ww = w.box.resolveW(screenW, minSide)
        val hh = w.box.resolveH(screenH, minSide)
        r.set(l, t, l + ww, t + hh)
        cache[w.id] = r
        return r
    }

    fun invalidate(id: String) {
        cache.remove(id)
    }

    fun clear() {
        cache.clear()
    }
}
