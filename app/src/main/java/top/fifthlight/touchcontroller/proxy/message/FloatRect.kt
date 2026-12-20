package top.fifthlight.touchcontroller.proxy.message

/**
 * 归一化矩形（0..1 坐标），用于光标/输入区域回传。
 */
data class FloatRect(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
) {
    val right: Float get() = left + width
    val bottom: Float get() = top + height
}
