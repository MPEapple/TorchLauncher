package com.torch.launcher.input.model

sealed interface Widget {

    val id: String
    val box: Box
    val style: Style
    val timing: Timing

    val group: String
    val visible: Visibility

    val z: Int

    enum class Visibility { Always, InGame, InMenu }

    data class Button(
        override val id: String,
        override val box: Box,
        override val style: Style = Style.Default,
        override val timing: Timing = Timing(),
        override val group: String = Group.MAIN,
        override val visible: Visibility = Visibility.Always,
        override val z: Int = 0,
        val label: String = "",
        val icon: String = "",
        val binding: Binding = Binding.Hold(emptyList()),
        val iconScale: Float = 0.5f,
        val textScale: Float = 0.34f,
    ) : Widget

    data class Stick(
        override val id: String,
        override val box: Box,
        override val style: Style = Style.Default,
        override val timing: Timing = Timing(),
        override val group: String = Group.MAIN,
        override val visible: Visibility = Visibility.Always,
        override val z: Int = 0,
        val feel: StickFeel = StickFeel(),
        val shape: Shape = Shape.Stick,

        val dpadKeys: List<Int> = emptyList(),

        val axisKeys: AxisKeys = AxisKeys(emptyList(), emptyList()),
        val sneakKey: Int = -1,
        val sprintKey: Int = -1,
    ) : Widget {
        enum class Shape { Stick, DPad, RockerHorizontal, RockerVertical }
    }

    data class AxisKeys(val positive: List<Int>, val negative: List<Int>)

    data class Touchpad(
        override val id: String,
        override val box: Box,
        override val style: Style = Style.Padded,
        override val timing: Timing = Timing(),
        override val group: String = Group.MAIN,
        override val visible: Visibility = Visibility.Always,
        override val z: Int = 0,
        val sensitivity: Float = 1.2f,
        val acceleration: Float = 0.0f,
        val invertY: Boolean = false,

        val holdLeftButton: Boolean = false,
    ) : Widget

    data class Slider(
        override val id: String,
        override val box: Box,
        override val style: Style = Style.Default,
        override val timing: Timing = Timing(),
        override val group: String = Group.MAIN,
        override val visible: Visibility = Visibility.Always,
        override val z: Int = 0,
        val orientation: Orientation = Orientation.Horizontal,
        val steps: Int = 0,
        val binding: Binding = Binding.Hold(emptyList()),
    ) : Widget {
        enum class Orientation { Horizontal, Vertical }
    }

    data class ItemBar(
        override val id: String,
        override val box: Box,
        override val style: Style = Style.Padded,
        override val timing: Timing = Timing(),
        override val group: String = Group.MAIN,
        override val visible: Visibility = Visibility.InGame,
        override val z: Int = 0,
        val slots: Int = 9,
        val keyBase: Int = com.torch.launcher.input.GlfwKey.NUM_1,
    ) : Widget
}

data class Group(
    val id: String,
    val name: String,
    val widgets: List<Widget>,
) {
    companion object {
        const val MAIN = "main"
    }
}

data class Layout(
    val name: String,
    val version: Int = CURRENT_VERSION,
    val groups: List<Group> = listOf(Group(Group.MAIN, "默认", emptyList())),
    val activeGroup: String = Group.MAIN,

    val hideInMenu: Boolean = true,
) {
    companion object {
        const val CURRENT_VERSION = 1
    }

    fun widgets(): List<Widget> =
        groups.firstOrNull { it.id == activeGroup }?.widgets ?: emptyList()

    fun widget(id: String): Widget? = groups.asSequence().flatMap { it.widgets }.firstOrNull { it.id == id }
}
