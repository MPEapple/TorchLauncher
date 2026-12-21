package com.torch.launcher

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.torch.mcserver.TorchHostScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * AAR 开服 UI 渲染验证：直接渲染 AAR 的 TorchHostScreen 入口。
 * 首次进入未同意协议，应真实合成出《本地开服用户协议》弹窗与三按钮。
 * 全程在 JVM 上用 Compose 合成引擎完成，不需要模拟器或 KVM。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = TestApp::class)
class AarRenderTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun AAR开服入口首次渲染出协议弹窗() {
        compose.setContent {
            TorchHostScreen(javaPath = { null }, onBack = {})
        }
        compose.onNodeWithText("本地开服用户协议").assertExists()
        compose.onNodeWithText("同意").assertExists()
        compose.onNodeWithText("拒绝").assertExists()
        compose.onNodeWithText("用户协议").assertExists()
    }

    @Test
    fun AAR协议阅读器与同意进主界面能渲染() {
        compose.setContent {
            TorchHostScreen(javaPath = { null }, onBack = {})
        }
        // 点"用户协议" → 内置阅读器渲染协议全文
        compose.onNodeWithText("用户协议").performClick()
        compose.onNodeWithText("使用手机本地开服功能前请确认以下条款：", substring = true).assertExists()
        // 返回弹窗 → 点"同意" → 主界面渲染
        compose.onNodeWithContentDescription("返回").performClick()
        compose.onNodeWithText("同意").performClick()
        compose.onNodeWithText("手机开服").assertExists()
        compose.onNodeWithText("探测下载源 / 刷新核心").assertExists()
    }
}
