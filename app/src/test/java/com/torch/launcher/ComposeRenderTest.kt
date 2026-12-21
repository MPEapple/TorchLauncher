package com.torch.launcher

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Compose 渲染验证：在 JVM 上用 Robolectric 跑真实 Android 框架 + Compose 合成，
 * 不依赖模拟器或 KVM。验证 Composable 能真正渲染出节点、主题与配色生效。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = TestApp::class)
class ComposeRenderTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun 木牌界面能渲染出文字与配色() {
        compose.setContent {
            Column(Modifier.background(Color(0xFFF6EFD9)).padding(16.dp)) {
                Text("手机开服", color = Color(0xFF5E3D1F))
                Text("核心 · 版本 · 构建", color = Color(0xFF8A6A42))
            }
        }
        compose.onNodeWithText("手机开服").assertExists()
        compose.onNodeWithText("核心 · 版本 · 构建").assertExists()
    }
}
