package com.torch.launcher.input

import android.content.Context
import android.view.KeyEvent
import android.view.MotionEvent
import com.torch.launcher.input.model.Layout
import com.torch.launcher.input.platform.GamepadMapper
import com.torch.launcher.input.platform.GyroLook
import com.torch.launcher.input.platform.TextInput
import com.torch.launcher.input.render.OverlayView
import com.torch.launcher.input.runtime.Output
import com.torch.launcher.input.store.LayoutRepository

class GameInput(
    context: Context,
    instanceId: String,
) {

    val repository = LayoutRepository(context)
    private var layout: Layout = repository.layoutForInstance(instanceId)

    val overlay: OverlayView = OverlayView(context) { output }

    val textInput = TextInput(context)
    private val gamepad = GamepadMapper { output }
    private val gyro = GyroLook(context) { output }

    var onMenuRequest: (() -> Unit)? = null
    var onCursorModeRequest: ((Boolean) -> Unit)? = null
    var onScreenshot: (() -> Unit)? = null
    var onKeyboardRequest: (() -> Unit)? = null
    var onOverlayVisibilityChanged: ((Boolean) -> Unit)? = null

    private var grabbing = false

    private val output: Output = object : Output {
        override fun keyDown(glfwKey: Int, mods: Int) {
            if (glfwKey < 0) { dispatchAction(glfwKey); return }
            GlfwInputBridge.sendKey(glfwKey, true, mods)
        }

        override fun keyUp(glfwKey: Int, mods: Int) {
            if (glfwKey < 0) return
            GlfwInputBridge.sendKey(glfwKey, false, mods)
        }

        override fun char(c: Char, mods: Int) {
            GlfwInputBridge.sendChar(c, mods)
        }

        override fun text(s: String) {

            for (c in s) GlfwInputBridge.sendChar(c, 0)
        }

        override fun mouseDown(button: Int, mods: Int) = GlfwInputBridge.sendMouseButton(button, true, mods)

        override fun mouseUp(button: Int, mods: Int) = GlfwInputBridge.sendMouseButton(button, false, mods)

        override fun look(dx: Float, dy: Float) = GlfwInputBridge.sendLookDelta(dx, dy)

        override fun scroll(amount: Float) = GlfwInputBridge.sendScroll(0.0, amount.toDouble())

        override fun action(id: Int) = dispatchAction(id)
    }

    init {
        overlay.setLayout(layout)
        textInput.onCommit = { s -> output.text(s) }
        textInput.onDelete = { output.keyDown(GlfwKey.BACKSPACE); output.keyUp(GlfwKey.BACKSPACE) }
        textInput.onEnter = { output.keyDown(GlfwKey.ENTER); output.keyUp(GlfwKey.ENTER) }
    }

    private fun dispatchAction(id: Int) {
        when (id) {
            GlfwKey.ACTION_MENU -> onMenuRequest?.invoke()
            GlfwKey.ACTION_CURSOR_MODE -> {
                grabbing = !grabbing
                GlfwInputBridge.setGrabbing(grabbing)
                onCursorModeRequest?.invoke(grabbing)
            }
            GlfwKey.ACTION_KEYBOARD -> {
                textInput.show()
                onKeyboardRequest?.invoke()

                GlfwInputBridge.setGrabbing(false)
            }
            GlfwKey.ACTION_SCREENSHOT -> onScreenshot?.invoke()
            GlfwKey.ACTION_HIDE_UI -> onOverlayVisibilityChanged?.invoke(true)
            else -> Unit
        }
    }

    /** 悬浮球入口：切换指针模式（与 ACTION_CURSOR_MODE 等效）。 */
    fun toggleCursorMode() {
        grabbing = !grabbing
        com.torch.launcher.input.GlfwInputBridge.setGrabbing(grabbing)
        onCursorModeRequest?.invoke(grabbing)
    }

    /**
     * native 侧抓取状态回流（游戏主动切换光标模式时触发），
     * 与本地 [dispatchAction] 发起的切换共用同一 UI 通道。
     */
    fun onNativeGrabChanged(grabbing: Boolean) {
        this.grabbing = grabbing
        onCursorModeRequest?.invoke(grabbing)
    }

    fun applyLayout(newLayout: Layout, persist: Boolean = true) {
        layout = newLayout
        overlay.setLayout(newLayout)
        if (persist) repository.save(newLayout.name, newLayout)
    }

    fun currentLayout(): Layout = layout

    fun setMenuOpen(open: Boolean) {
        overlay.syncMenuState(open)
    }

    fun setEditing(editing: Boolean) {
        overlay.editing = editing
        if (!editing) repository.save(layout.name, layout)
    }

    fun onKeyEvent(event: KeyEvent): Boolean {
        if (gamepad.isGamepad(event)) {
            if (gamepad.onKey(event)) return true
        }
        val glfw = AndroidKeyMap.toGlfw(event.keyCode)
        if (glfw == GlfwKey.UNKNOWN) return false
        val mods = AndroidKeyMap.modsOf(event.metaState)
        when (event.action) {
            KeyEvent.ACTION_DOWN -> {

                if (event.unicodeChar != 0 && !textInputHasFocus()) {
                    output.char(event.unicodeChar.toChar(), mods)
                }
                output.keyDown(glfw, mods)
                return true
            }
            KeyEvent.ACTION_UP -> {
                output.keyUp(glfw, mods)
                return true
            }
        }
        return false
    }

    private fun textInputHasFocus(): Boolean = textInput.isShowing

    fun onGenericMotion(event: MotionEvent): Boolean {
        if (gamepad.isGamepad(event)) return gamepad.onMotion(event)

        when (event.actionMasked) {
            MotionEvent.ACTION_SCROLL -> {
                val v = event.getAxisValue(MotionEvent.AXIS_VSCROLL)
                if (v != 0f) output.scroll(v)
                return true
            }
            MotionEvent.ACTION_HOVER_MOVE -> {

                GlfwInputBridge.sendCursorPos(event.x, event.y)
                return true
            }
        }
        return false
    }

    fun onPause() {
        gyro.stop()
        overlay.engine.releaseAll()
        gamepad.releaseAll()
        GlfwInputBridge.resetInput()
        textInput.hide()
    }

    fun onDestroy() {
        gyro.release()
        textInput.release()
    }
}
