package com.torch.launcher.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * 启动器的木牌色系。
 * UI 里不要直接写 Color(0x...)，统一从这里取，改主题只改这一处。
 */
object TorchPalette {
    /** 主文字，深棕 */
    val Ink = Color(0xFF3A2E20)

    /** 次级文字/描边 */
    val InkSoft = Color(0xFF8A6A42)

    /** 纸底，浅 */
    val PaperLight = Color(0xFFFFF3D6)

    /** 纸底，正 */
    val Paper = Color(0xFFF6EFD9)

    /** 纸底，暗一档 */
    val PaperShade = Color(0xFFEDE0C0)

    /** 木牌边框，深 */
    val WoodEdge = Color(0xFF5E3D1F)

    /** 木牌主体 */
    val Wood = Color(0xFF5A3A16)

    /** 木牌高光 */
    val WoodWarm = Color(0xFFB5742E)

    /** 木牌暗部 */
    val WoodDark = Color(0xFF9A6B2F)

    /** 木纹过渡 */
    val WoodMid = Color(0xFFB49A72)

    /** 标签纸 */
    val TabPaper = Color(0xFFF3D9A4)

    /** 草地绿 */
    val Grass = Color(0xFF67B33F)
}
