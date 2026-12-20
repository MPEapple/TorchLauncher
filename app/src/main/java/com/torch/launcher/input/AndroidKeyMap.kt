package com.torch.launcher.input

import android.view.KeyEvent

object AndroidKeyMap {

    fun toGlfw(androidKey: Int): Int = when (androidKey) {
        KeyEvent.KEYCODE_A -> GlfwKey.A
        KeyEvent.KEYCODE_B -> GlfwKey.B
        KeyEvent.KEYCODE_C -> GlfwKey.C
        KeyEvent.KEYCODE_D -> GlfwKey.D
        KeyEvent.KEYCODE_E -> GlfwKey.E
        KeyEvent.KEYCODE_F -> GlfwKey.F
        KeyEvent.KEYCODE_G -> GlfwKey.G
        KeyEvent.KEYCODE_H -> GlfwKey.H
        KeyEvent.KEYCODE_I -> GlfwKey.I
        KeyEvent.KEYCODE_J -> GlfwKey.J
        KeyEvent.KEYCODE_K -> GlfwKey.K
        KeyEvent.KEYCODE_L -> GlfwKey.L
        KeyEvent.KEYCODE_M -> GlfwKey.M
        KeyEvent.KEYCODE_N -> GlfwKey.N
        KeyEvent.KEYCODE_O -> GlfwKey.O
        KeyEvent.KEYCODE_P -> GlfwKey.P
        KeyEvent.KEYCODE_Q -> GlfwKey.Q
        KeyEvent.KEYCODE_R -> GlfwKey.R
        KeyEvent.KEYCODE_S -> GlfwKey.S
        KeyEvent.KEYCODE_T -> GlfwKey.T
        KeyEvent.KEYCODE_U -> GlfwKey.U
        KeyEvent.KEYCODE_V -> GlfwKey.V
        KeyEvent.KEYCODE_W -> GlfwKey.W
        KeyEvent.KEYCODE_X -> GlfwKey.X
        KeyEvent.KEYCODE_Y -> GlfwKey.Y
        KeyEvent.KEYCODE_Z -> GlfwKey.Z

        KeyEvent.KEYCODE_0 -> GlfwKey.NUM_0
        KeyEvent.KEYCODE_1 -> GlfwKey.NUM_1
        KeyEvent.KEYCODE_2 -> GlfwKey.NUM_2
        KeyEvent.KEYCODE_3 -> GlfwKey.NUM_3
        KeyEvent.KEYCODE_4 -> GlfwKey.NUM_4
        KeyEvent.KEYCODE_5 -> GlfwKey.NUM_5
        KeyEvent.KEYCODE_6 -> GlfwKey.NUM_6
        KeyEvent.KEYCODE_7 -> GlfwKey.NUM_7
        KeyEvent.KEYCODE_8 -> GlfwKey.NUM_8
        KeyEvent.KEYCODE_9 -> GlfwKey.NUM_9

        KeyEvent.KEYCODE_SPACE -> GlfwKey.SPACE
        KeyEvent.KEYCODE_ENTER -> GlfwKey.ENTER
        KeyEvent.KEYCODE_TAB -> GlfwKey.TAB
        KeyEvent.KEYCODE_DEL -> GlfwKey.BACKSPACE
        KeyEvent.KEYCODE_FORWARD_DEL -> GlfwKey.DELETE
        KeyEvent.KEYCODE_ESCAPE -> GlfwKey.ESCAPE
        KeyEvent.KEYCODE_INSERT -> GlfwKey.INSERT
        KeyEvent.KEYCODE_MOVE_HOME -> GlfwKey.HOME
        KeyEvent.KEYCODE_MOVE_END -> GlfwKey.END
        KeyEvent.KEYCODE_PAGE_UP -> GlfwKey.PAGE_UP
        KeyEvent.KEYCODE_PAGE_DOWN -> GlfwKey.PAGE_DOWN
        KeyEvent.KEYCODE_CAPS_LOCK -> GlfwKey.CAPS_LOCK
        KeyEvent.KEYCODE_SCROLL_LOCK -> GlfwKey.SCROLL_LOCK
        KeyEvent.KEYCODE_NUM_LOCK -> GlfwKey.NUM_LOCK
        KeyEvent.KEYCODE_SYSRQ -> GlfwKey.PRINT_SCREEN
        KeyEvent.KEYCODE_BREAK -> GlfwKey.PAUSE

        KeyEvent.KEYCODE_DPAD_UP -> GlfwKey.UP
        KeyEvent.KEYCODE_DPAD_DOWN -> GlfwKey.DOWN
        KeyEvent.KEYCODE_DPAD_LEFT -> GlfwKey.LEFT
        KeyEvent.KEYCODE_DPAD_RIGHT -> GlfwKey.RIGHT

        KeyEvent.KEYCODE_SHIFT_LEFT -> GlfwKey.LEFT_SHIFT
        KeyEvent.KEYCODE_SHIFT_RIGHT -> GlfwKey.RIGHT_SHIFT
        KeyEvent.KEYCODE_CTRL_LEFT -> GlfwKey.LEFT_CONTROL
        KeyEvent.KEYCODE_CTRL_RIGHT -> GlfwKey.RIGHT_CONTROL
        KeyEvent.KEYCODE_ALT_LEFT -> GlfwKey.LEFT_ALT
        KeyEvent.KEYCODE_ALT_RIGHT -> GlfwKey.RIGHT_ALT
        KeyEvent.KEYCODE_META_LEFT -> GlfwKey.LEFT_SUPER
        KeyEvent.KEYCODE_META_RIGHT -> GlfwKey.RIGHT_SUPER

        KeyEvent.KEYCODE_F1 -> GlfwKey.F1
        KeyEvent.KEYCODE_F2 -> GlfwKey.F2
        KeyEvent.KEYCODE_F3 -> GlfwKey.F3
        KeyEvent.KEYCODE_F4 -> GlfwKey.F4
        KeyEvent.KEYCODE_F5 -> GlfwKey.F5
        KeyEvent.KEYCODE_F6 -> GlfwKey.F6
        KeyEvent.KEYCODE_F7 -> GlfwKey.F7
        KeyEvent.KEYCODE_F8 -> GlfwKey.F8
        KeyEvent.KEYCODE_F9 -> GlfwKey.F9
        KeyEvent.KEYCODE_F10 -> GlfwKey.F10
        KeyEvent.KEYCODE_F11 -> GlfwKey.F11
        KeyEvent.KEYCODE_F12 -> GlfwKey.F12

        KeyEvent.KEYCODE_GRAVE -> GlfwKey.GRAVE_ACCENT
        KeyEvent.KEYCODE_MINUS -> GlfwKey.MINUS
        KeyEvent.KEYCODE_EQUALS -> GlfwKey.EQUAL
        KeyEvent.KEYCODE_LEFT_BRACKET -> GlfwKey.LEFT_BRACKET
        KeyEvent.KEYCODE_RIGHT_BRACKET -> GlfwKey.RIGHT_BRACKET
        KeyEvent.KEYCODE_BACKSLASH -> GlfwKey.BACKSLASH
        KeyEvent.KEYCODE_SEMICOLON -> GlfwKey.SEMICOLON
        KeyEvent.KEYCODE_APOSTROPHE -> GlfwKey.APOSTROPHE
        KeyEvent.KEYCODE_SLASH -> GlfwKey.SLASH
        KeyEvent.KEYCODE_COMMA -> GlfwKey.COMMA
        KeyEvent.KEYCODE_PERIOD -> GlfwKey.PERIOD

        KeyEvent.KEYCODE_NUMPAD_0 -> GlfwKey.KP_0
        KeyEvent.KEYCODE_NUMPAD_1 -> GlfwKey.KP_1
        KeyEvent.KEYCODE_NUMPAD_2 -> GlfwKey.KP_2
        KeyEvent.KEYCODE_NUMPAD_3 -> GlfwKey.KP_3
        KeyEvent.KEYCODE_NUMPAD_4 -> GlfwKey.KP_4
        KeyEvent.KEYCODE_NUMPAD_5 -> GlfwKey.KP_5
        KeyEvent.KEYCODE_NUMPAD_6 -> GlfwKey.KP_6
        KeyEvent.KEYCODE_NUMPAD_7 -> GlfwKey.KP_7
        KeyEvent.KEYCODE_NUMPAD_8 -> GlfwKey.KP_8
        KeyEvent.KEYCODE_NUMPAD_9 -> GlfwKey.KP_9
        KeyEvent.KEYCODE_NUMPAD_DOT -> GlfwKey.KP_DECIMAL
        KeyEvent.KEYCODE_NUMPAD_DIVIDE -> GlfwKey.KP_DIVIDE
        KeyEvent.KEYCODE_NUMPAD_MULTIPLY -> GlfwKey.KP_MULTIPLY
        KeyEvent.KEYCODE_NUMPAD_SUBTRACT -> GlfwKey.KP_SUBTRACT
        KeyEvent.KEYCODE_NUMPAD_ADD -> GlfwKey.KP_ADD
        KeyEvent.KEYCODE_NUMPAD_ENTER -> GlfwKey.KP_ENTER
        KeyEvent.KEYCODE_NUMPAD_EQUALS -> GlfwKey.KP_EQUAL

        else -> GlfwKey.UNKNOWN
    }

    fun modsOf(metaState: Int): Int {
        var mods = 0
        if (metaState and KeyEvent.META_SHIFT_ON != 0) mods = mods or GlfwKey.MOD_SHIFT
        if (metaState and KeyEvent.META_CTRL_ON != 0) mods = mods or GlfwKey.MOD_CONTROL
        if (metaState and KeyEvent.META_ALT_ON != 0) mods = mods or GlfwKey.MOD_ALT
        if (metaState and KeyEvent.META_META_ON != 0) mods = mods or GlfwKey.MOD_SUPER
        if (metaState and KeyEvent.META_CAPS_LOCK_ON != 0) mods = mods or GlfwKey.MOD_CAPS_LOCK
        if (metaState and KeyEvent.META_NUM_LOCK_ON != 0) mods = mods or GlfwKey.MOD_NUM_LOCK
        return mods
    }
}
