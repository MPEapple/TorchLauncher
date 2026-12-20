package com.torch.launcher.input.store

import com.torch.launcher.input.GlfwKey
import com.torch.launcher.input.model.Binding
import com.torch.launcher.input.model.Box
import com.torch.launcher.input.model.Dim
import com.torch.launcher.input.model.Group
import com.torch.launcher.input.model.Layout
import com.torch.launcher.input.model.StickFeel
import com.torch.launcher.input.model.Style
import com.torch.launcher.input.model.Timing
import com.torch.launcher.input.model.Widget

object PresetLayouts {

    private const val MOVE_STICK = 0.34f
    private const val ACTION_BASE = 0.80f
    private const val ACTION_SIZE = 0.15f
    private const val SMALL = 0.11f

    private fun button(
        id: String,
        x: Float,
        y: Float,
        size: Float = ACTION_SIZE,
        label: String = "",
        icon: String = "",
        binding: Binding,
        style: Style = Style.Default,
        z: Int = 0,
    ) = Widget.Button(
        id = id,
        box = Box(Dim.Screen(x), Dim.Screen(y), Dim.Screen(size), Dim.Screen(size)),
        style = style,
        timing = Timing(),
        label = label,
        icon = icon,
        binding = binding,
        z = z,
    )

    fun standard(): Layout = Layout(
        name = "标准",
        groups = listOf(
            Group(
                Group.MAIN, "默认",
                listOf(

                    Widget.Stick(
                        id = "stick_move",
                        box = Box(
                            Dim.Screen(0.03f), Dim.Screen(0.55f),
                            Dim.Screen(MOVE_STICK), Dim.Screen(MOVE_STICK),
                        ),
                        style = Style(fill = 0x22FFFFFF, stroke = 0x55FFFFFF),
                        feel = StickFeel(deadZone = 0.12f, responseCurve = 1.4f),
                        shape = Widget.Stick.Shape.Stick,
                        axisKeys = Widget.AxisKeys(
                            positive = listOf(GlfwKey.S, GlfwKey.D),
                            negative = listOf(GlfwKey.W, GlfwKey.A),
                        ),
                        sneakKey = GlfwKey.LEFT_SHIFT,
                        sprintKey = GlfwKey.LEFT_CONTROL,
                    ),

                    Widget.Touchpad(
                        id = "look",
                        box = Box(
                            Dim.Screen(0.40f), Dim.Screen(0.10f),
                            Dim.Screen(0.58f), Dim.Screen(0.80f),
                        ),
                        style = Style(fill = 0x00000000, stroke = 0x00000000, strokeWidthDp = 0f, glowOnPress = false),
                        sensitivity = 1.3f,
                        z = -1,
                    ),

                    button(
                        "jump", ACTION_BASE - 0.02f, 0.70f, ACTION_SIZE,
                        icon = "⤒", binding = Binding.Hold(listOf(GlfwKey.SPACE)),
                        style = Style.Accent,
                    ),
                    button(
                        "sneak", ACTION_BASE - 0.20f, 0.78f, SMALL,
                        icon = "⤓", binding = Binding.Toggle(listOf(GlfwKey.LEFT_SHIFT)),
                    ),
                    button(
                        "sprint", ACTION_BASE - 0.20f, 0.90f, SMALL,
                        icon = "»", binding = Binding.Toggle(listOf(GlfwKey.LEFT_CONTROL)),
                    ),
                    button(
                        "attack", ACTION_BASE + 0.14f, 0.62f, SMALL,
                        icon = "⚔", binding = Binding.Rapid(listOf(GlfwKey.MOUSE_LEFT), 120L),
                    ),
                    button(
                        "use", ACTION_BASE + 0.14f, 0.78f, SMALL,
                        icon = "✦", binding = Binding.Hold(listOf(GlfwKey.MOUSE_RIGHT)),
                    ),

                    button(
                        "inv", 0.02f, 0.02f, SMALL * 0.9f,
                        icon = "▦", binding = Binding.Tap(listOf(GlfwKey.E)),
                    ),
                    button(
                        "chat", 0.13f, 0.02f, SMALL * 0.9f,
                        icon = "✉", binding = Binding.Tap(listOf(GlfwKey.T)),
                        z = 1,
                    ),
                    button(
                        "menu", 0.02f, 0.14f, SMALL * 0.9f,
                        icon = "☰", binding = Binding.Menu,
                    ),
                    button(
                        "kbd", 0.13f, 0.14f, SMALL * 0.9f,
                        icon = "⌨", binding = Binding.Keyboard,
                    ),
                    button(
                        "hide", 0.24f, 0.02f, SMALL * 0.8f,
                        icon = "◌", binding = Binding.HideOverlay,
                    ),

                    Widget.ItemBar(
                        id = "hotbar",
                        box = Box(
                            Dim.Percent(0.30f), Dim.Percent(0.93f),
                            Dim.Percent(0.40f), Dim.Screen(0.06f),
                        ),
                        style = Style(fill = 0x22000000, stroke = 0x66FFFFFF, strokeWidthDp = 1f),
                        slots = 9,
                        keyBase = GlfwKey.NUM_1,
                    ),
                ),
            ),
        ),
    )

    fun pvp(): Layout {
        val base = standard()
        val tuned = base.widgets().map { w ->
            when {
                w is Widget.Button && w.id == "attack" -> w.copy(
                    box = w.box.copy(
                        x = Dim.Screen(0.72f), y = Dim.Screen(0.60f),
                        width = Dim.Screen(0.20f), height = Dim.Screen(0.20f),
                    ),
                )
                w is Widget.Button && w.id == "jump" -> w.copy(
                    box = w.box.copy(
                        x = Dim.Screen(0.72f), y = Dim.Screen(0.82f),
                        width = Dim.Screen(0.18f), height = Dim.Screen(0.18f),
                    ),
                )
                w is Widget.Touchpad && w.id == "look" -> w.copy(sensitivity = 1.8f)
                else -> w
            }
        }
        return base.copy(
            name = "PVP",
            groups = listOf(Group(Group.MAIN, "默认", tuned)),
        )
    }

    fun minimal(): Layout = Layout(
        name = "极简",
        groups = listOf(
            Group(
                Group.MAIN, "默认",
                listOf(
                    Widget.Stick(
                        id = "stick_move",
                        box = Box(
                            Dim.Screen(0.03f), Dim.Screen(0.60f),
                            Dim.Screen(MOVE_STICK), Dim.Screen(MOVE_STICK),
                        ),
                        style = Style(fill = 0x1AFFFFFF, stroke = 0x33FFFFFF, glowOnPress = false),
                        axisKeys = Widget.AxisKeys(
                            positive = listOf(GlfwKey.S, GlfwKey.D),
                            negative = listOf(GlfwKey.W, GlfwKey.A),
                        ),
                    ),
                    Widget.Touchpad(
                        id = "look",
                        box = Box(
                            Dim.Percent(0.35f), Dim.Zero,
                            Dim.Percent(0.65f), Dim.Percent(0.85f),
                        ),
                        style = Style(fill = 0x00000000, stroke = 0x00000000, strokeWidthDp = 0f, glowOnPress = false),
                        sensitivity = 1.3f,
                        z = -1,
                    ),
                    button(
                        "jump", 0.86f, 0.78f, 0.14f,
                        icon = "⤒", binding = Binding.Hold(listOf(GlfwKey.SPACE)),
                        style = Style.Accent,
                    ),
                    button(
                        "attack", 0.86f, 0.58f, 0.13f,
                        icon = "⚔", binding = Binding.Rapid(listOf(GlfwKey.MOUSE_LEFT), 120L),
                    ),
                    button(
                        "menu", 0.02f, 0.03f, SMALL * 0.8f,
                        icon = "☰", binding = Binding.Menu,
                    ),
                ),
            ),
        ),
    )

    fun all(): List<Pair<String, () -> Layout>> = listOf(
        "标准" to ::standard,
        "PVP" to ::pvp,
        "极简" to ::minimal,
    )
}
