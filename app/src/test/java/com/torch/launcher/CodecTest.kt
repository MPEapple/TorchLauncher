package com.torch.launcher

import com.torch.launcher.input.model.Binding
import com.torch.launcher.input.model.Box
import com.torch.launcher.input.model.Dim
import com.torch.launcher.input.model.Group
import com.torch.launcher.input.model.Layout
import com.torch.launcher.input.model.Widget
import com.torch.launcher.input.store.LayoutCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CodecTest {

    private fun box() = Box(Dim.Screen(0.1f), Dim.Screen(0.2f), Dim.Screen(0.15f), Dim.Screen(0.15f))

    @Test
    fun layout_roundtrips_every_widget_kind() {
        val source = Layout(
            name = "roundtrip",
            groups = listOf(
                Group(
                    Group.MAIN,
                    "默认",
                    listOf(
                        Widget.Button("btn1", box(), label = "跳", binding = Binding.Hold(listOf(32))),
                        Widget.Stick("stk1", box(), shape = Widget.Stick.Shape.DPad, dpadKeys = listOf(87, 68, 83, 65)),
                        Widget.Touchpad("pad1", box(), sensitivity = 2.2f, invertY = true),
                        Widget.Slider("sld1", box(), orientation = Widget.Slider.Orientation.Vertical, steps = 5),
                        Widget.ItemBar("bar1", box(), slots = 7),
                    ),
                )
            ),
        )

        val restored = LayoutCodec.decode(LayoutCodec.encode(source))
        val widgets = restored.widgets()

        assertEquals(5, widgets.size)
        assertTrue(widgets[0] is Widget.Button)
        assertEquals("跳", (widgets[0] as Widget.Button).label)
        assertEquals(listOf(32), ((widgets[0] as Widget.Button).binding as Binding.Hold).keys)

        assertEquals(Widget.Stick.Shape.DPad, (widgets[1] as Widget.Stick).shape)
        assertEquals(listOf(87, 68, 83, 65), (widgets[1] as Widget.Stick).dpadKeys)

        assertEquals(2.2f, (widgets[2] as Widget.Touchpad).sensitivity, 0.001f)
        assertTrue((widgets[2] as Widget.Touchpad).invertY)

        assertEquals(Widget.Slider.Orientation.Vertical, (widgets[3] as Widget.Slider).orientation)
        assertEquals(5, (widgets[3] as Widget.Slider).steps)

        assertEquals(7, (widgets[4] as Widget.ItemBar).slots)
    }

    @Test
    fun bindings_survive_roundtrip() {
        val kinds = listOf(
            Binding.Hold(listOf(87)),
            Binding.Tap(listOf(69), 60L),
            Binding.Rapid(listOf(82), 120L),
            Binding.Toggle(listOf(70)),
            Binding.Text("你好"),
            Binding.Command("time set day"),
            Binding.CursorMode,
            Binding.Keyboard,
            Binding.Menu,
            Binding.Screenshot,
            Binding.HideOverlay,
        )

        kinds.forEachIndexed { i, binding ->
            val layout = Layout(
                name = "b$i",
                groups = listOf(Group(Group.MAIN, "默认", listOf(Widget.Button("k$i", box(), binding = binding)))),
            )
            val back = (LayoutCodec.decode(LayoutCodec.encode(layout)).widgets().single() as Widget.Button).binding
            assertEquals("第 $i 种绑定", binding::class, back::class)
        }
    }

    @Test
    fun stick_feel_survives_roundtrip() {
        val stick = Widget.Stick("s", box(), shape = Widget.Stick.Shape.RockerVertical)
            .let { it.copy(feel = it.feel.copy(deadZone = 0.31f, responseCurve = 2.4f, sneakScale = 0.42f)) }

        val layout = Layout(name = "feel", groups = listOf(Group(Group.MAIN, "默认", listOf(stick))))
        val back = LayoutCodec.decode(LayoutCodec.encode(layout)).widgets().single() as Widget.Stick

        assertEquals(0.31f, back.feel.deadZone, 0.001f)
        assertEquals(2.4f, back.feel.responseCurve, 0.001f)
        assertEquals(Widget.Stick.Shape.RockerVertical, back.shape)
    }

    @Test
    fun missing_type_is_rejected() {
        val broken = """{"name":"x","version":1,"groups":[{"id":"main","name":"默认","widgets":[{"id":"a","box":{}}]}]}"""
        val layout = LayoutCodec.decode(broken)
        assertEquals(0, layout.widgets().size)
    }
}
