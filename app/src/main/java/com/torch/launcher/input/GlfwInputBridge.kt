package com.torch.launcher.input

import org.lwjgl.glfw.CallbackBridge

/**
 * GLFW 输入管道门面：把火把输入层的高层语义——按键、字符、鼠标、
 * 视角增量、滚轮、窗口尺寸——翻译为 [CallbackBridge] 的原生事件流。
 *
 * <p>这一层是输入层与第三方 ABI 桩之间唯一的接缝：
 * {@code com.torch} 内部只允许依赖本对象，不直接触碰
 * {@code org.lwjgl.glfw}，从而保证底座可替换、边界可审计。</p>
 *
 * <p>修饰键（Shift / Ctrl / Alt / CapsLock / NumLock）由本层统一维护：
 * 发送按键时同步按住状态，下游无需各自记账。</p>
 */
object GlfwInputBridge {

    /** 抓取模式下虚拟视角的累积坐标；进入/退出抓取时归零重计。 */
    private var lookX = 0f
    private var lookY = 0f

    /** 发送键盘事件，并同步修饰键按住状态。 */
    fun sendKey(glfwKey: Int, down: Boolean, mods: Int) {
        trackModifier(glfwKey, down)
        CallbackBridge.sendKey(glfwKey, SCANCODE_NONE, down, mods)
    }

    /** 发送文本字符（内部同时覆盖 CharMods 与 Char 两条事件流）。 */
    fun sendChar(c: Char, mods: Int) {
        CallbackBridge.sendChar(c, mods)
    }

    /** 发送鼠标按键事件。 */
    fun sendMouseButton(button: Int, down: Boolean, mods: Int) {
        CallbackBridge.sendMouseButton(button, down, mods)
    }

    /** 发送光标绝对坐标（外接鼠标悬停移动）。 */
    fun sendCursorPos(x: Float, y: Float) {
        CallbackBridge.sendCursorPos(x, y)
    }

    /**
     * 发送视角增量（抓取模式下的相对移动：陀螺仪、虚拟摇杆）。
     * 增量在窗口坐标系内累积为绝对坐标后下发；
     * 进入/退出抓取时基准归零，避免残留位移造成视角跳变。
     */
    fun sendLookDelta(dx: Float, dy: Float) {
        lookX += dx
        lookY += dy
        CallbackBridge.sendCursorPos(lookX, lookY)
    }

    /** 发送滚轮事件（GLFW 双轴语义）。 */
    fun sendScroll(xoffset: Double, yoffset: Double) {
        CallbackBridge.sendScroll(xoffset, yoffset)
    }

    /** 发送窗口尺寸变化（帧缓冲坐标系）。 */
    fun sendWindowSize(width: Int, height: Int) {
        CallbackBridge.sendScreenSize(width, height)
    }

    /**
     * 请求切换光标捕获状态；实际状态以 native 经
     * [CallbackBridge.onGrabStateChanged] 的回流为准。
     */
    fun setGrabbing(grabbing: Boolean) {
        lookX = 0f
        lookY = 0f
        CallbackBridge.setGrabbing(grabbing)
    }

    /** 重置输入状态：清除修饰键与视角增量（页面暂停时调用）。 */
    fun resetInput() {
        CallbackBridge.holdingShift = false
        CallbackBridge.holdingCtrl = false
        CallbackBridge.holdingAlt = false
        CallbackBridge.holdingCapslock = false
        CallbackBridge.holdingNumlock = false
        lookX = 0f
        lookY = 0f
    }

    private fun trackModifier(glfwKey: Int, down: Boolean) {
        when (glfwKey) {
            GlfwKey.LEFT_SHIFT -> CallbackBridge.holdingShift = down
            GlfwKey.LEFT_CONTROL -> CallbackBridge.holdingCtrl = down
            GlfwKey.LEFT_ALT -> CallbackBridge.holdingAlt = down
            GlfwKey.CAPS_LOCK -> CallbackBridge.holdingCapslock = down
            GlfwKey.NUM_LOCK -> CallbackBridge.holdingNumlock = down
        }
    }
}

/** 虚拟输入不携带物理键位信息，scancode 恒为 0。 */
private const val SCANCODE_NONE = 0
