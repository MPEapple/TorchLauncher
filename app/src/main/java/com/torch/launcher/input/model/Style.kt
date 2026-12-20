package com.torch.launcher.input.model

import androidx.compose.ui.graphics.Color

data class Style(
    val fill: Int = 0x33FFFFFF.toInt(),
    val pressedFill: Int = 0x66FFFFFF.toInt(),
    val stroke: Int = 0x88FFFFFF.toInt(),
    val strokeWidthDp: Float = 1.5f,
    val corners: Corners = Corners.all(10f),
    val alpha: Float = 1f,
    val icon: String = "",
    val iconTint: Int = 0xFFFFFFFF.toInt(),
    val textColor: Int = 0xFFFFFFFF.toInt(),
    val textSizeDp: Float = 12f,
    val shadow: Boolean = false,
    val glowOnPress: Boolean = true,
) {
    companion object {
        val Default = Style()

        val Padded = Style(
            fill = 0x1A000000.toInt(),
            pressedFill = 0x2A000000.toInt(),
            stroke = 0x44FFFFFF.toInt(),
            strokeWidthDp = 1f,
            corners = Corners.all(8f),
        )

        val Accent = Style(
            fill = 0x55FFB347.toInt(),
            pressedFill = 0xAAFFB347.toInt(),
            stroke = 0xCCFFD8A8.toInt(),
            strokeWidthDp = 2f,
            corners = Corners.all(14f),
            glowOnPress = true,
        )
    }
}

fun Int.toColor(): Color = Color(this)
