package com.torch.launcher.input.render

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import com.torch.launcher.input.model.Density
import com.torch.launcher.input.model.Layout
import com.torch.launcher.input.model.Style
import com.torch.launcher.input.model.Widget
import com.torch.launcher.input.runtime.InputEngine
import com.torch.launcher.input.runtime.Output
import com.torch.launcher.input.runtime.RectCache

@SuppressLint("ViewConstructor")
class OverlayView(
    context: Context,
    outputProvider: () -> Output,
) : View(context) {

    val engine = InputEngine(outputProvider)

    private var layout: Layout? = null

    var editing: Boolean = false
    var onWidgetSelected: ((Widget?) -> Unit)? = null
    var onWidgetMoved: ((Widget, Float, Float) -> Unit)? = null

    private var selected: Widget? = null
    private var dragDx = 0f
    private var dragDy = 0f

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        isSubpixelText = true
    }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val rectF = RectF()
    private val path = Path()

    init {
        isClickable = true
        isFocusable = false
        setWillNotDraw(false)
    }

    fun setLayout(newLayout: Layout) {
        layout = newLayout
        engine.setLayout(newLayout)
        RectCache.onScreenSize(width.toFloat(), height.toFloat())
        invalidate()
    }

    fun setMenuOpen(open: Boolean) {
        engine.setMenuOpen(open)
        invalidate()
    }

    fun select(id: String?) {
        selected = if (id == null) null else layout?.widget(id)
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        Density.update(resources.displayMetrics.density)
        RectCache.onScreenSize(w.toFloat(), h.toFloat())
        layout?.let { engine.setLayout(it) }
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val lay = layout ?: return
        if (!editing && engineHidden) return

        val widgets = lay.widgets().sortedBy { it.z }
        for (w in widgets) {
            if (!editing) {
                if (lay.hideInMenu && menuOpen) continue
                if (w.visible == Widget.Visibility.InMenu && !menuOpen) continue
                if (w.visible == Widget.Visibility.InGame && menuOpen) continue
            }
            drawWidget(canvas, w, engine.isPressed(w.id), engine.isToggled(w.id))
        }

        if (editing) selected?.let { drawSelection(canvas, it) }
    }

    private var menuOpen = false
    private var engineHidden = false

    fun setOverlayHidden(hidden: Boolean) {
        engineHidden = hidden
        engine.setOverlayHidden(hidden)
        invalidate()
    }

    fun syncMenuState(open: Boolean) {
        menuOpen = open
        engine.setMenuOpen(open)
    }

    private fun drawWidget(canvas: Canvas, w: Widget, pressed: Boolean, toggled: Boolean) {
        val r = RectCache.of(w)
        rectF.set(r.left, r.top, r.right, r.bottom)

        val st: Style = w.style
        val radius = st.corners.topLeft * Density.current

        if (pressed && st.glowOnPress) {
            glowPaint.color = withAlpha(st.pressedFill, 0.35f)
            rectF.inset(-GLOW_PAD, -GLOW_PAD)
            canvas.drawRoundRect(rectF, radius + GLOW_PAD, radius + GLOW_PAD, glowPaint)
            rectF.inset(GLOW_PAD, GLOW_PAD)
        }

        fillPaint.color = if (pressed || toggled) st.pressedFill else st.fill
        if (radius > 0f) canvas.drawRoundRect(rectF, radius, radius, fillPaint)
        else canvas.drawRect(rectF, fillPaint)

        if (st.strokeWidthDp > 0f) {
            strokePaint.color = st.stroke
            strokePaint.strokeWidth = st.strokeWidthDp * Density.current
            if (radius > 0f) canvas.drawRoundRect(rectF, radius, radius, strokePaint)
            else canvas.drawRect(rectF, strokePaint)
        }

        when (w) {
            is Widget.Button -> drawButtonContent(canvas, w, r, pressed || toggled)
            is Widget.Stick -> drawStick(canvas, w, r)
            is Widget.Touchpad -> drawTouchpadHint(canvas, w, r)
            is Widget.Slider -> drawSlider(canvas, w, r)
            is Widget.ItemBar -> drawItemBar(canvas, w, r)
        }
    }

    private fun drawButtonContent(canvas: Canvas, w: Widget.Button, r: com.torch.launcher.input.runtime.Rect, active: Boolean) {
        val glyph = w.icon.ifBlank { w.label }
        if (glyph.isBlank()) return
        textPaint.color = if (active) Color.WHITE else w.style.textColor
        textPaint.textSize = minOf(r.width, r.height) *
            if (w.icon.isNotBlank()) w.iconScale else w.textScale
        val cx = (r.left + r.right) / 2f
        val cy = (r.top + r.bottom) / 2f - (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText(glyph, cx, cy, textPaint)
    }

    private fun drawStick(canvas: Canvas, w: Widget.Stick, r: com.torch.launcher.input.runtime.Rect) {

        if (w.shape != Widget.Stick.Shape.Stick) return
        val cx = (r.left + r.right) / 2f
        val cy = (r.top + r.bottom) / 2f
        val arm = minOf(r.width, r.height) * STICK_ARM_RATIO
        strokePaint.color = w.style.stroke
        strokePaint.strokeWidth = w.style.strokeWidthDp * Density.current
        strokePaint.alpha = (w.style.stroke ushr 24)
        canvas.drawLine(cx - arm, cy, cx + arm, cy, strokePaint)
        canvas.drawLine(cx, cy - arm, cx, cy + arm, strokePaint)
    }

    private fun drawTouchpadHint(canvas: Canvas, w: Widget.Touchpad, r: com.torch.launcher.input.runtime.Rect) {
        if (w.style.strokeWidthDp <= 0f) return
        strokePaint.color = withAlpha(w.style.stroke, 0.25f)
        strokePaint.strokeWidth = 1f * Density.current
        strokePaint.pathEffect = null
        canvas.drawRect(r.left, r.top, r.right, r.bottom, strokePaint)
    }

    private fun drawSlider(canvas: Canvas, w: Widget.Slider, r: com.torch.launcher.input.runtime.Rect) {
        fillPaint.color = withAlpha(w.style.stroke, 0.5f)
        val trackH = TRACK_H_DP * Density.current
        when (w.orientation) {
            Widget.Slider.Orientation.Horizontal -> {
                val cy = (r.top + r.bottom) / 2f
                canvas.drawRoundRect(
                    r.left, cy - trackH / 2f, r.right, cy + trackH / 2f,
                    trackH / 2f, trackH / 2f, fillPaint,
                )
            }
            Widget.Slider.Orientation.Vertical -> {
                val cx = (r.left + r.right) / 2f
                canvas.drawRoundRect(
                    cx - trackH / 2f, r.top, cx + trackH / 2f, r.bottom,
                    trackH / 2f, trackH / 2f, fillPaint,
                )
            }
        }
    }

    private fun drawItemBar(canvas: Canvas, w: Widget.ItemBar, r: com.torch.launcher.input.runtime.Rect) {
        val slotW = r.width / w.slots
        strokePaint.color = withAlpha(w.style.stroke, 0.35f)
        strokePaint.strokeWidth = 1f * Density.current
        for (i in 0 until w.slots) {
            val x = r.left + i * slotW
            canvas.drawRect(x, r.top, x + slotW, r.bottom, strokePaint)
        }
    }

    private fun drawSelection(canvas: Canvas, w: Widget) {
        val r = RectCache.of(w)
        strokePaint.color = SELECT_COLOR
        strokePaint.strokeWidth = SELECT_STROKE_DP * Density.current
        rectF.set(r.left, r.top, r.right, r.bottom)
        canvas.drawRoundRect(rectF, HANDLE_SIZE, HANDLE_SIZE, strokePaint)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val action = event.actionMasked
        val index = event.actionIndex
        val id = event.getPointerId(index)

        if (editing) return handleEdit(event)

        when (action) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN ->
                engine.onDown(id, event.getX(index), event.getY(index))
            MotionEvent.ACTION_MOVE -> {
                for (i in 0 until event.pointerCount) {
                    engine.onMove(event.getPointerId(i), event.getX(i), event.getY(i))
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP ->
                engine.onUp(id, event.getX(index), event.getY(index))
            MotionEvent.ACTION_CANCEL -> engine.onCancel(id)
        }

        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN ||
            action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_POINTER_UP ||
            action == MotionEvent.ACTION_CANCEL
        ) {
            invalidate()
        }
        return true
    }

    private fun handleEdit(event: MotionEvent): Boolean {
        val lay = layout ?: return false
        val x = event.x
        val y = event.y
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val hit = lay.widgets().sortedByDescending { it.z }.firstOrNull { RectCache.of(it).contains(x, y) }
                selected = hit
                onWidgetSelected?.invoke(hit)
                if (hit != null) {
                    dragDx = x - RectCache.of(hit).left
                    dragDy = y - RectCache.of(hit).top
                }
                invalidate()
            }
            MotionEvent.ACTION_MOVE -> {
                val w = selected ?: return true
                onWidgetMoved?.invoke(w, x - dragDx, y - dragDy)
                invalidate()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> Unit
        }
        return true
    }

    companion object {
        private const val GLOW_PAD = 3f
        private const val STICK_ARM_RATIO = 0.34f
        private const val TRACK_H_DP = 4f
        private const val SELECT_STROKE_DP = 2f
        private const val HANDLE_SIZE = 6f
        private const val SELECT_COLOR = 0xFF4FC3F7.toInt()
    }
}

private fun withAlpha(color: Int, factor: Float): Int {
    val a = ((color ushr 24) * factor).toInt().coerceIn(0, 255)
    return (a shl 24) or (color and 0x00FFFFFF)
}
