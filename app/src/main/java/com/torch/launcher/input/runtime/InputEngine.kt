package com.torch.launcher.input.runtime

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.torch.launcher.input.GlfwKey
import com.torch.launcher.input.model.Binding
import com.torch.launcher.input.model.Layout
import com.torch.launcher.input.model.StickFeel
import com.torch.launcher.input.model.Widget
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.pow

class InputEngine(
    private val outputRef: () -> Output,
    private val clock: () -> Long = { SystemClock.uptimeMillis() },
) {

    private val slotPointer = IntArray(MAX_POINTERS) { -1 }
    private val slotWidget = arrayOfNulls<Widget>(MAX_POINTERS)
    private val slotDownAt = LongArray(MAX_POINTERS)
    private val slotDownX = FloatArray(MAX_POINTERS)
    private val slotDownY = FloatArray(MAX_POINTERS)
    private val slotLastX = FloatArray(MAX_POINTERS)
    private val slotLastY = FloatArray(MAX_POINTERS)
    private val slotLongFired = BooleanArray(MAX_POINTERS)
    private val slotMoved = BooleanArray(MAX_POINTERS)

    private val stickLastX = HashMap<String, Float>()
    private val stickLastY = HashMap<String, Float>()

    private val pressed = HashSet<String>()

    private val toggled = HashSet<String>()

    private var layout: Layout? = null
    private var overlayHidden = false
    private var menuOpen = false

    private val main = Handler(Looper.getMainLooper())
    private val pendingTaps = HashMap<Int, Runnable>()

    private var hitOrder: List<Widget> = emptyList()

    private val output: Output get() = outputRef()

    fun setLayout(newLayout: Layout) {

        releaseAll()
        layout = newLayout
        hitOrder = newLayout.widgets()
            .filter { it.visible != Widget.Visibility.InMenu || !newLayout.hideInMenu }
            .sortedByDescending { it.z }
        stickLastX.clear()
        stickLastY.clear()
        pressed.clear()
        toggled.clear()
    }

    fun setMenuOpen(open: Boolean) {
        if (menuOpen == open) return
        menuOpen = open
        releaseAll()
    }

    fun setOverlayHidden(hidden: Boolean) {
        if (overlayHidden == hidden) return
        overlayHidden = hidden
        if (hidden) releaseAll()
    }

    fun isPressed(id: String): Boolean = id in pressed

    fun isToggled(id: String): Boolean = id in toggled

    fun snapshotPressed(): Set<String> = pressed

    fun onDown(pointerId: Int, x: Float, y: Float) {
        if (overlayHidden) return
        val slot = acquireSlot(pointerId) ?: return
        val widget = hitTest(x, y) ?: run { releaseSlot(slot); return }

        slotWidget[slot] = widget
        slotDownAt[slot] = clock()
        slotDownX[slot] = x
        slotDownY[slot] = y
        slotLastX[slot] = x
        slotLastY[slot] = y
        slotLongFired[slot] = false
        slotMoved[slot] = false

        when (widget) {
            is Widget.Button -> {
                pressed.add(widget.id)
                emitPress(widget)
            }

            is Widget.Stick -> {
                pressed.add(widget.id)
                if (widget.feel.follow != StickFeel.Follow.Fixed) {

                    slotDownX[slot] = x
                    slotDownY[slot] = y
                }
                updateStick(slot, widget, x, y)
            }

            is Widget.Touchpad -> {
                pressed.add(widget.id)
                if (widget.holdLeftButton) output.mouseDown(GlfwKey.MOUSE_LEFT)
            }

            is Widget.Slider -> {
                pressed.add(widget.id)
                updateSlider(widget, x, y)
            }

            is Widget.ItemBar -> {
                pressed.add(widget.id)
                selectItem(widget, x, y)
            }
        }
    }

    fun onMove(pointerId: Int, x: Float, y: Float) {
        val slot = slotOf(pointerId)
        if (slot < 0) return
        val widget = slotWidget[slot] ?: return

        val dx = x - slotLastX[slot]
        val dy = y - slotLastY[slot]
        slotLastX[slot] = x
        slotLastY[slot] = y

        if (!slotMoved[slot] && hypot(x - slotDownX[slot], y - slotDownY[slot]) >
            widget.timing.tapSlopDp * com.torch.launcher.input.model.Density.current
        ) {
            slotMoved[slot] = true
        }

        when (widget) {
            is Widget.Stick -> {
                if (widget.feel.follow == StickFeel.Follow.Floating) {

                    slotDownX[slot] = x - (x - slotDownX[slot]).coerceIn(-LIMIT, LIMIT)
                    slotDownY[slot] = y - (y - slotDownY[slot]).coerceIn(-LIMIT, LIMIT)
                }
                updateStick(slot, widget, x, y)
            }

            is Widget.Touchpad -> {
                val sx = dx * widget.sensitivity *
                    (1f + widget.acceleration * hypot(dx, dy) / TOUCH_ACCEL_NORM)
                val sy = dy * widget.sensitivity *
                    (1f + widget.acceleration * hypot(dx, dy) / TOUCH_ACCEL_NORM)
                output.look(sx, if (widget.invertY) -sy else sy)
            }

            is Widget.Slider -> updateSlider(widget, x, y)

            is Widget.ItemBar -> Unit

            is Widget.Button -> {

                val inside = contains(widget, x, y)
                if (!inside && widget.id in pressed) {
                    pressed.remove(widget.id)
                    emitRelease(widget)
                } else if (inside && widget.id !in pressed) {
                    pressed.add(widget.id)
                    emitPress(widget)
                }
            }
        }
    }

    fun onUp(pointerId: Int, x: Float, y: Float) {
        val slot = slotOf(pointerId)
        if (slot < 0) return
        val widget = slotWidget[slot]
        val heldFor = clock() - slotDownAt[slot]
        val moved = slotMoved[slot]

        if (widget != null) {
            when (widget) {
                is Widget.Button -> {
                    pressed.remove(widget.id)
                    emitRelease(widget)
                    if (!moved) handleTap(widget, heldFor)
                }

                is Widget.Stick -> {
                    pressed.remove(widget.id)
                    resetStick(widget)
                }

                is Widget.Touchpad -> {
                    pressed.remove(widget.id)
                    if (widget.holdLeftButton) output.mouseUp(GlfwKey.MOUSE_LEFT)
                }

                is Widget.Slider -> pressed.remove(widget.id)

                is Widget.ItemBar -> pressed.remove(widget.id)
            }
        }
        releaseSlot(slot)
    }

    fun onCancel(pointerId: Int) {
        val slot = slotOf(pointerId)
        if (slot < 0) return
        val widget = slotWidget[slot]
        if (widget != null) {
            when (widget) {
                is Widget.Button -> {
                    pressed.remove(widget.id)
                    emitRelease(widget)
                }
                is Widget.Stick -> {
                    pressed.remove(widget.id)
                    resetStick(widget)
                }
                is Widget.Touchpad -> {
                    pressed.remove(widget.id)
                    if (widget.holdLeftButton) output.mouseUp(GlfwKey.MOUSE_LEFT)
                }
                else -> pressed.remove(widget.id)
            }
        }
        releaseSlot(slot)
    }

    fun releaseAll() {
        for (slot in 0 until MAX_POINTERS) {
            val widget = slotWidget[slot] ?: continue
            when (widget) {
                is Widget.Button -> emitRelease(widget)
                is Widget.Stick -> resetStick(widget)
                is Widget.Touchpad -> if (widget.holdLeftButton) output.mouseUp(GlfwKey.MOUSE_LEFT)
                else -> Unit
            }
            slotWidget[slot] = null
            slotPointer[slot] = -1
        }
        pressed.clear()
        toggled.clear()
        pendingTaps.values.forEach { main.removeCallbacks(it) }
        pendingTaps.clear()
    }

    private fun hitTest(x: Float, y: Float): Widget? {
        val lay = layout ?: return null
        if (menuOpen && lay.hideInMenu) return null
        for (w in hitOrder) {
            if (w.visible == Widget.Visibility.InMenu && !menuOpen) continue
            if (w.visible == Widget.Visibility.InGame && menuOpen) continue
            if (contains(w, x, y)) return w
        }
        return null
    }

    private fun contains(w: Widget, x: Float, y: Float): Boolean {
        val r = RectCache.of(w)
        return x >= r.left && x <= r.right && y >= r.top && y <= r.bottom
    }

    private fun emitPress(w: Widget.Button) {
        when (val b = w.binding) {
            is Binding.Hold -> b.keys.forEach { output.keyDown(it) }
            is Binding.Rapid -> startRapid(w, b)
            is Binding.Toggle -> {
                if (toggled.remove(w.id)) b.keys.forEach { output.keyUp(it) }
                else { toggled.add(w.id); b.keys.forEach { output.keyDown(it) } }
            }
            is Binding.Tap -> Unit
            is Binding.Macro -> runMacro(w.id, b)
            else -> fire(b)
        }
    }

    private fun emitRelease(w: Widget.Button) {
        when (val b = w.binding) {
            is Binding.Hold -> b.keys.forEach { output.keyUp(it) }
            is Binding.Rapid -> stopRapid(w.id)
            is Binding.Macro -> stopMacro(w.id)
            else -> Unit
        }
    }

    private fun handleTap(w: Widget.Button, heldFor: Long) {
        val b = w.binding
        if (b is Binding.Tap) {
            b.keys.forEach { output.keyDown(it) }
            main.postDelayed({ b.keys.reversed().forEach { output.keyUp(it) } }, b.holdMillis)
            return
        }
        if (heldFor >= w.timing.longPressMillis) {

            return
        }

        val pending = pendingTaps.remove(w.id.hashCode())
        if (pending != null) {
            main.removeCallbacks(pending)
            onDoubleTap(w)
        } else {
            val task = Runnable { onSingleTap(w) }
            pendingTaps[w.id.hashCode()] = task
            main.postDelayed(task, w.timing.doubleTapMillis)
        }
    }

    private fun onSingleTap(w: Widget.Button) {
        when (val b = w.binding) {
            is Binding.Hold, is Binding.Toggle, is Binding.Rapid, is Binding.Macro -> Unit
            else -> fire(b)
        }
    }

    private fun onDoubleTap(w: Widget.Button) {

        onSingleTap(w)
        onSingleTap(w)
    }

    private fun fire(b: Binding) {
        when (b) {
            is Binding.Text -> output.text(b.content)
            is Binding.Command -> output.text(if (b.text.startsWith("/")) b.text else "/${b.text}")
            Binding.CursorMode -> output.action(GlfwKey.ACTION_CURSOR_MODE)
            Binding.Keyboard -> output.action(GlfwKey.ACTION_KEYBOARD)
            Binding.Menu -> output.action(GlfwKey.ACTION_MENU)
            Binding.Screenshot -> output.action(GlfwKey.ACTION_SCREENSHOT)
            Binding.HideOverlay -> {
                setOverlayHidden(!overlayHidden)
                output.action(GlfwKey.ACTION_HIDE_UI)
            }
            is Binding.SwitchGroup -> {
                val lay = layout ?: return
                setLayout(lay.copy(activeGroup = b.groupId))
            }
            else -> Unit
        }
    }

    private fun startRapid(w: Widget.Button, b: Binding.Rapid) {
        rapidOn.add(w.id)
        val step = object : Runnable {
            override fun run() {
                if (w.id !in rapidOn || w.id !in pressed) return
                b.keys.forEach { output.keyDown(it) }
                b.keys.reversed().forEach { output.keyUp(it) }
                main.postDelayed(this, b.intervalMillis)
            }
        }
        main.postDelayed(step, b.intervalMillis)
    }

    private fun stopRapid(id: String) {
        rapidOn.remove(id)
    }

    private val rapidOn = HashSet<String>()

    private fun updateStick(slot: Int, w: Widget.Stick, x: Float, y: Float) {
        val r = RectCache.of(w)
        val cx = (r.left + r.right) / 2f
        val cy = (r.top + r.bottom) / 2f
        val radius = minOf(r.width, r.height) / 2f

        var nx = (x - cx) / radius
        var ny = (y - cy) / radius
        val mag = hypot(nx, ny)

        if (mag < w.feel.deadZone) {
            resetStick(w)
            return
        }

        val scaled = ((mag - w.feel.deadZone) / (1f - w.feel.deadZone)).coerceIn(0f, 1f)
            .pow(w.feel.responseCurve)
        nx = (nx / mag) * scaled
        ny = (ny / mag) * scaled

        val lastX = stickLastX[w.id] ?: 0f
        val lastY = stickLastY[w.id] ?: 0f
        if (abs(nx - lastX) < AXIS_EPSILON && abs(ny - lastY) < AXIS_EPSILON) return
        stickLastX[w.id] = nx
        stickLastY[w.id] = ny

        when (w.shape) {
            Widget.Stick.Shape.DPad, Widget.Stick.Shape.RockerHorizontal,
            Widget.Stick.Shape.RockerVertical -> emitDpad(w, nx, ny)
            Widget.Stick.Shape.Stick -> emitAxis(w, nx, ny)
        }

        if (w.sneakKey >= 0 && mag <= w.feel.sneakScale) {
            output.keyDown(w.sneakKey)
            stickSneaking[w.id] = true
        } else if (stickSneaking[w.id] == true) {
            output.keyUp(w.sneakKey)
            stickSneaking[w.id] = false
        }

        if (w.sprintKey >= 0) {
            if (scaled >= w.feel.sprintThreshold) output.keyDown(w.sprintKey)
            else output.keyUp(w.sprintKey)
        }
    }

    private fun emitDpad(w: Widget.Stick, nx: Float, ny: Float) {
        if (w.dpadKeys.size < 4) return
        val (up, right, down, left) = w.dpadKeys
        val t = DPAD_PRESS
        pressIf(w.id, up, ny < -t)
        pressIf(w.id, right, nx > t)
        pressIf(w.id, down, ny > t)
        pressIf(w.id, left, nx < -t)
    }

    private fun emitAxis(w: Widget.Stick, nx: Float, ny: Float) {
        val t = AXIS_PRESS
        w.axisKeys.positive.forEachIndexed { i, key ->
            val v = if (i == 0) -ny else nx
            pressIf(w.id, key, v > t)
        }
        w.axisKeys.negative.forEachIndexed { i, key ->
            val v = if (i == 0) -ny else nx
            pressIf(w.id, key, v < -t)
        }
    }

    private val axisHeld = HashSet<String>()
    private val stickSneaking = HashMap<String, Boolean>()

    private fun pressIf(widgetId: String, key: Int, shouldHold: Boolean) {
        val tag = "$widgetId:$key"
        val held = tag in axisHeld
        if (shouldHold && !held) {
            axisHeld.add(tag)
            output.keyDown(key)
        } else if (!shouldHold && held) {
            axisHeld.remove(tag)
            output.keyUp(key)
        }
    }

    private fun resetStick(w: Widget.Stick) {

        (w.axisKeys.positive + w.axisKeys.negative + w.dpadKeys).forEach { pressIf(w.id, it, false) }
        if (w.sprintKey >= 0) output.keyUp(w.sprintKey)
        if (w.sneakKey >= 0 && stickSneaking[w.id] == true) {
            output.keyUp(w.sneakKey)
            stickSneaking[w.id] = false
        }
        stickLastX[w.id] = 0f
        stickLastY[w.id] = 0f
    }

    private fun updateSlider(w: Widget.Slider, x: Float, y: Float) {
        val r = RectCache.of(w)
        val ratio = when (w.orientation) {
            Widget.Slider.Orientation.Horizontal -> ((x - r.left) / r.width).coerceIn(0f, 1f)
            Widget.Slider.Orientation.Vertical -> ((r.bottom - y) / r.height).coerceIn(0f, 1f)
        }
        val stepped = if (w.steps > 0) (ratio * w.steps).toInt() / w.steps.toFloat() else ratio
        val b = w.binding
        if (b is Binding.Hold && b.keys.isNotEmpty()) {
            val prev = sliderLast[w.id] ?: 0f
            if (stepped > prev + SLIDER_STEP_EPS) {
                stepKeys(w.id, b.keys, up = true)
            } else if (stepped < prev - SLIDER_STEP_EPS) {
                stepKeys(w.id, b.keys, up = false)
            }
            sliderLast[w.id] = stepped
        }
    }

    private val sliderLast = HashMap<String, Float>()

    private fun stepKeys(id: String, keys: List<Int>, up: Boolean) {
        if (keys.isEmpty()) return
        val key = if (up) keys.last() else keys.first()
        output.keyDown(key)
        output.keyUp(key)
    }

    private fun selectItem(w: Widget.ItemBar, x: Float, y: Float) {
        val r = RectCache.of(w)
        val slotW = r.width / w.slots
        val idx = ((x - r.left) / slotW).toInt().coerceIn(0, w.slots - 1)
        output.keyDown(w.keyBase + idx)
        output.keyUp(w.keyBase + idx)
    }

    private fun runMacro(id: String, m: Binding.Macro) {
        macroOn.add(id)
        var delay = 0L
        for (step in m.steps) {
            main.postDelayed({ if (id in macroOn) execStep(step) }, delay)
            delay += step.duration()
        }
        if (m.loop) {
            main.postDelayed({ if (id in macroOn) runMacro(id, m) }, delay + MACRO_LOOP_GAP)
        }
    }

    private fun stopMacro(id: String) {
        macroOn.remove(id)
    }

    private val macroOn = HashSet<String>()

    private fun execStep(step: Binding.Macro.Step) {
        when (step) {
            is Binding.Macro.Step.Press -> {
                step.keys.forEach { output.keyDown(it) }
                main.postDelayed({ step.keys.reversed().forEach { output.keyUp(it) } }, step.holdMillis)
            }
            is Binding.Macro.Step.Delay -> Unit
            is Binding.Macro.Step.Look -> output.look(step.dx, step.dy)
            is Binding.Macro.Step.Scroll -> output.scroll(step.amount)
            is Binding.Macro.Step.Type -> output.text(step.text)
        }
    }

    private fun Binding.Macro.Step.duration(): Long = when (this) {
        is Binding.Macro.Step.Press -> holdMillis + MACRO_STEP_GAP
        is Binding.Macro.Step.Delay -> millis
        else -> MACRO_STEP_GAP
    }

    private fun acquireSlot(pointerId: Int): Int? {
        for (slot in 0 until MAX_POINTERS) {
            if (slotPointer[slot] == pointerId) return slot
        }
        for (slot in 0 until MAX_POINTERS) {
            if (slotPointer[slot] == -1) {
                slotPointer[slot] = pointerId
                return slot
            }
        }
        return null
    }

    private fun slotOf(pointerId: Int): Int {
        for (slot in 0 until MAX_POINTERS) if (slotPointer[slot] == pointerId) return slot
        return -1
    }

    private fun releaseSlot(slot: Int) {
        slotPointer[slot] = -1
        slotWidget[slot] = null
        slotMoved[slot] = false
        slotLongFired[slot] = false
    }

    companion object {
        const val MAX_POINTERS = 10
        private const val AXIS_EPSILON = 0.02f
        private const val SLIDER_STEP_EPS = 0.001f
        private const val TOUCH_ACCEL_NORM = 60f
        private const val LIMIT = 40f
        private const val MACRO_STEP_GAP = 16L
        private const val MACRO_LOOP_GAP = 250L
    }
}

private const val DPAD_PRESS = 0.45f
private const val AXIS_PRESS = 0.3f
