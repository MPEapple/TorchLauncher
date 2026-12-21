package com.torch.launcher.input.editor

import androidx.compose.material3.Slider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.torch.launcher.input.GlfwKey
import com.torch.launcher.input.model.Box
import com.torch.launcher.input.model.Binding
import com.torch.launcher.input.model.Dim
import com.torch.launcher.input.model.Layout
import com.torch.launcher.input.model.StickFeel
import com.torch.launcher.input.model.Style
import com.torch.launcher.input.model.Timing
import com.torch.launcher.input.model.Widget

internal fun Layout.replaceWidget(id: String, transform: (Widget) -> Widget): Layout = copy(
    groups = groups.map { g ->
        g.copy(widgets = g.widgets.map { if (it.id == id) transform(it) else it })
    },
)

fun replace(layout: Layout, w: Widget, box: Box, onChange: (Layout) -> Unit) {
    onChange(layout.replaceWidget(w.id) { copyWithBox(it, box) })
}

internal fun copyWithBinding(w: Widget, b: Binding): Widget = when (w) {
    is Widget.Button -> w.copy(binding = b)
    is Widget.Slider -> w.copy(binding = b)
    else -> w
}

internal fun copyWithBox(w: Widget, box: Box): Widget = when (w) {
    is Widget.Button -> w.copy(box = box)
    is Widget.Stick -> w.copy(box = box)
    is Widget.Touchpad -> w.copy(box = box)
    is Widget.Slider -> w.copy(box = box)
    is Widget.ItemBar -> w.copy(box = box)
}

internal fun Layout.removeWidget(id: String): Layout = copy(
    groups = groups.map { g -> g.copy(widgets = g.widgets.filterNot { it.id == id }) },
)

internal fun Layout.addWidget(w: Widget): Layout = copy(
    groups = groups.map { g ->
        if (g.id == activeGroup) g.copy(widgets = g.widgets + w) else g
    },
)

internal fun newId(layout: Layout, prefix: String): String {
    var i = 1
    while (layout.widget(prefix + i) != null) i++
    return prefix + i
}

internal fun newSlider(layout: Layout) = Widget.Slider(
    id = newId(layout, "slider"),
    box = Box(Dim.Screen(0.3f), Dim.Screen(0.86f), Dim.Screen(0.4f), Dim.Screen(0.08f)),
    style = Style.Default,
    orientation = Widget.Slider.Orientation.Horizontal,
    binding = Binding.Hold(listOf(GlfwKey.LEFT_CONTROL)),
)

internal fun newItemBar(layout: Layout) = Widget.ItemBar(
    id = newId(layout, "bar"),
    box = Box(Dim.Screen(0.2f), Dim.Screen(0.9f), Dim.Screen(0.6f), Dim.Screen(0.07f)),
    style = Style.Padded,
    slots = 9,
)

internal fun newButton(layout: Layout) = Widget.Button(
    id = newId(layout, "btn"),
    box = Box(Dim.Screen(0.5f), Dim.Screen(0.4f), Dim.Screen(0.12f), Dim.Screen(0.12f)),
    style = Style.Default,
    timing = Timing(),
    label = "",
    icon = "●",
    binding = Binding.Hold(listOf(GlfwKey.SPACE)),
)

internal fun newStick(layout: Layout, shape: Widget.Stick.Shape) = Widget.Stick(
    id = newId(layout, "stick"),
    box = Box(Dim.Screen(0.05f), Dim.Screen(0.6f), Dim.Screen(0.3f), Dim.Screen(0.3f)),
    style = Style(fill = 0x22FFFFFF, stroke = 0x55FFFFFF),
    feel = StickFeel(),
    shape = shape,
    axisKeys = Widget.AxisKeys(
        positive = listOf(GlfwKey.S, GlfwKey.D),
        negative = listOf(GlfwKey.W, GlfwKey.A),
    ),
)

internal fun newTouchpad(layout: Layout) = Widget.Touchpad(
    id = newId(layout, "pad"),
    box = Box(Dim.Screen(0.4f), Dim.Screen(0.15f), Dim.Screen(0.55f), Dim.Screen(0.7f)),
    style = Style.Padded,
)

