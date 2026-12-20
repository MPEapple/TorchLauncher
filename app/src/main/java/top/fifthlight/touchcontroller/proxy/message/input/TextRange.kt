package top.fifthlight.touchcontroller.proxy.message.input

/**
 * 文本选区范围（start..end）。兼容按长度构造的调用方式。
 */
data class TextRange(val start: Int, val end: Int) {

    constructor(start: Int) : this(start, start)

    val length: Int get() = end - start

    val selectionLeft: Boolean get() = start <= end

    companion object {
        val EMPTY = TextRange(0, 0)
    }
}
