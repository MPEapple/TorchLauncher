package top.fifthlight.touchcontroller.proxy.message.input

/**
 * 输入法当前状态：文本、选区、正在输入的拼音/拼写区段。
 */
data class TextInputState(
    val text: String,
    val selection: TextRange,
    val composition: TextRange,
)

val TextInputState.selectionText: String
    get() = text.substring(selection.start.coerceAtMost(text.length), selection.end.coerceAtMost(text.length))

val TextInputState.compositionText: String
    get() = if (composition.length == 0) "" else
        text.substring(composition.start.coerceAtMost(text.length), composition.end.coerceAtMost(text.length))

fun TextInputState.doArrowLeft(): TextInputState {
    val pos = selection.start.coerceAtLeast(0)
    return copy(selection = TextRange((pos - 1).coerceAtLeast(0)))
}

fun TextInputState.doArrowRight(): TextInputState {
    val pos = selection.end.coerceAtMost(text.length)
    return copy(selection = TextRange((pos + 1).coerceAtMost(text.length)))
}

fun TextInputState.doShiftLeft(): TextInputState {
    val newStart = (selection.start - 1).coerceAtLeast(0)
    return copy(selection = TextRange(newStart, selection.end))
}

fun TextInputState.doShiftRight(): TextInputState {
    val newEnd = (selection.end + 1).coerceAtMost(text.length)
    return copy(selection = TextRange(selection.start, newEnd))
}

fun TextInputState.doBackspace(): TextInputState {
    if (selection.length > 0) {
        val next = text.removeRange(selection.start, selection.end)
        return copy(text = next, selection = TextRange(selection.start))
    }
    if (selection.start == 0) return this
    val next = text.removeRange(selection.start - 1, selection.start)
    return copy(text = next, selection = TextRange(selection.start - 1))
}

fun TextInputState.doDelete(): TextInputState {
    if (selection.length > 0) {
        val next = text.removeRange(selection.start, selection.end)
        return copy(text = next, selection = TextRange(selection.start))
    }
    if (selection.end >= text.length) return this
    val next = text.removeRange(selection.end, selection.end + 1)
    return copy(text = next, selection = TextRange(selection.end))
}
