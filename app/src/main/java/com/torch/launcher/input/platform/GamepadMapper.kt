package com.torch.launcher.input.platform

import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import com.torch.launcher.input.GlfwKey
import com.torch.launcher.input.runtime.Output
import kotlin.math.abs
import kotlin.math.hypot

class GamepadMapper(
    private val output: () -> Output,
) {

    var deadZone: Float = 0.18f

    var lookSensitivity: Float = 3.2f
    var invertY: Boolean = false

    private var lastLX = 0f
    private var lastLY = 0f
    private var lastRX = 0f
    private var lastRY = 0f
    private var heldKeys = HashSet<Int>()
    private var l2Down = false
    private var r2Down = false

    private val buttonMap = HashMap<Int, Int>().apply {
        put(KeyEvent.KEYCODE_BUTTON_A, GlfwKey.SPACE)
        put(KeyEvent.KEYCODE_BUTTON_B, GlfwKey.LEFT_SHIFT)
        put(KeyEvent.KEYCODE_BUTTON_X, GlfwKey.E)
        put(KeyEvent.KEYCODE_BUTTON_Y, GlfwKey.Q)
        put(KeyEvent.KEYCODE_BUTTON_L1, GlfwKey.NUM_1)
        put(KeyEvent.KEYCODE_BUTTON_R1, GlfwKey.NUM_2)
        put(KeyEvent.KEYCODE_BUTTON_THUMBL, GlfwKey.LEFT_CONTROL)
        put(KeyEvent.KEYCODE_BUTTON_THUMBR, GlfwKey.ACTION_CURSOR_MODE)
        put(KeyEvent.KEYCODE_BUTTON_START, GlfwKey.ACTION_MENU)
        put(KeyEvent.KEYCODE_BUTTON_SELECT, GlfwKey.ACTION_KEYBOARD)
        put(KeyEvent.KEYCODE_DPAD_UP, GlfwKey.UP)
        put(KeyEvent.KEYCODE_DPAD_DOWN, GlfwKey.DOWN)
        put(KeyEvent.KEYCODE_DPAD_LEFT, GlfwKey.LEFT)
        put(KeyEvent.KEYCODE_DPAD_RIGHT, GlfwKey.RIGHT)
    }

    fun isGamepad(event: KeyEvent): Boolean =
        (event.source and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD ||
            (event.source and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK

    fun isGamepad(event: MotionEvent): Boolean =
        (event.source and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK

    fun onKey(event: KeyEvent): Boolean {
        val mapped = buttonMap[event.keyCode]

        if (mapped != null) {
            if (event.action == KeyEvent.ACTION_DOWN) press(mapped) else release(mapped)
            return true
        }

        return false
    }

    fun onMotion(event: MotionEvent): Boolean {
        val lx = axis(event, MotionEvent.AXIS_X)
        val ly = axis(event, MotionEvent.AXIS_Y)
        val rx = axis(event, MotionEvent.AXIS_Z)
        val ry = axis(event, MotionEvent.AXIS_RZ)

        applyStick(lx, ly, GlfwKey.W, GlfwKey.S, GlfwKey.A, GlfwKey.D)

        val dx = deadZone(rx) * lookSensitivity
        val dy = deadZone(ry) * lookSensitivity * if (invertY) -1 else 1
        if (abs(dx) > AXIS_EPS || abs(dy) > AXIS_EPS) {
            output().look(dx * FRAME_SCALE, dy * FRAME_SCALE)
        }

        val hx = axis(event, MotionEvent.AXIS_HAT_X)
        val hy = axis(event, MotionEvent.AXIS_HAT_Y)
        hat(GlfwKey.LEFT, GlfwKey.RIGHT, hx)
        hat(GlfwKey.DOWN, GlfwKey.UP, hy)

        trigger(event, MotionEvent.AXIS_LTRIGGER, GlfwKey.MOUSE_LEFT, isL2 = true)
        trigger(event, MotionEvent.AXIS_RTRIGGER, GlfwKey.MOUSE_RIGHT, isL2 = false)

        lastLX = lx; lastLY = ly; lastRX = rx; lastRY = ry
        return true
    }

    fun releaseAll() {
        heldKeys.toList().forEach { release(it) }
        heldKeys.clear()
        l2Down = false
        r2Down = false
    }

    private fun press(key: Int) {
        if (key == GlfwKey.ACTION_CURSOR_MODE || key == GlfwKey.ACTION_MENU || key == GlfwKey.ACTION_KEYBOARD) {
            output().action(key)
            return
        }
        if (heldKeys.add(key)) output().keyDown(key)
    }

    private fun release(key: Int) {
        if (key < 0) return
        if (heldKeys.remove(key)) output().keyUp(key)
    }

    private fun applyStick(x: Float, y: Float, up: Int, down: Int, left: Int, right: Int) {
        val t = deadZone
        if (y < -t) press(up) else release(up)
        if (y > t) press(down) else release(down)
        if (x < -t) press(left) else release(left)
        if (x > t) press(right) else release(right)
    }

    private fun hat(negKey: Int, posKey: Int, value: Float) {
        if (value < -HAT_T) press(negKey) else release(negKey)
        if (value > HAT_T) press(posKey) else release(posKey)
    }

    private fun trigger(event: MotionEvent, axis: Int, mouseButton: Int, isL2: Boolean) {
        val v = axis(event, axis)
        val down = v > TRIGGER_T
        val was = if (isL2) l2Down else r2Down
        if (down == was) return

        if (mouseButton < 0) {
            if (isL2) l2Down = down else r2Down = down
            return
        }
        if (down) output().mouseDown(mouseButton) else output().mouseUp(mouseButton)
        if (isL2) l2Down = down else r2Down = down
    }

    private fun axis(event: MotionEvent, axis: Int): Float =
        if (event.device?.getMotionRange(axis) != null) event.getAxisValue(axis) else 0f

    private fun deadZone(v: Float): Float {
        val a = abs(v)
        if (a < deadZone) return 0f
        val sign = if (v < 0) -1f else 1f
        return sign * ((a - deadZone) / (1f - deadZone))
    }

    companion object {
        private const val AXIS_EPS = 0.02f
        private const val HAT_T = 0.5f
        private const val TRIGGER_T = 0.4f

        private const val FRAME_SCALE = 1f / 6f
    }
}
