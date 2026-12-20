package com.torch.launcher.input

object GlfwKey {

    const val UNKNOWN = -1
    const val SPACE = 32
    const val APOSTROPHE = 39
    const val COMMA = 44
    const val MINUS = 45
    const val PERIOD = 46
    const val SLASH = 47
    const val NUM_0 = 48
    const val NUM_1 = 49
    const val NUM_2 = 50
    const val NUM_3 = 51
    const val NUM_4 = 52
    const val NUM_5 = 53
    const val NUM_6 = 54
    const val NUM_7 = 55
    const val NUM_8 = 56
    const val NUM_9 = 57
    const val SEMICOLON = 59
    const val EQUAL = 61
    const val A = 65
    const val B = 66
    const val C = 67
    const val D = 68
    const val E = 69
    const val F = 70
    const val G = 71
    const val H = 72
    const val I = 73
    const val J = 74
    const val K = 75
    const val L = 76
    const val M = 77
    const val N = 78
    const val O = 79
    const val P = 80
    const val Q = 81
    const val R = 82
    const val S = 83
    const val T = 84
    const val U = 85
    const val V = 86
    const val W = 87
    const val X = 88
    const val Y = 89
    const val Z = 90
    const val LEFT_BRACKET = 91
    const val BACKSLASH = 92
    const val RIGHT_BRACKET = 93
    const val GRAVE_ACCENT = 96
    const val WORLD_1 = 161
    const val WORLD_2 = 162

    const val ESCAPE = 256
    const val ENTER = 257
    const val TAB = 258
    const val BACKSPACE = 259
    const val INSERT = 260
    const val DELETE = 261
    const val RIGHT = 262
    const val LEFT = 263
    const val DOWN = 264
    const val UP = 265
    const val PAGE_UP = 266
    const val PAGE_DOWN = 267
    const val HOME = 268
    const val END = 269
    const val CAPS_LOCK = 280
    const val SCROLL_LOCK = 281
    const val NUM_LOCK = 282
    const val PRINT_SCREEN = 283
    const val PAUSE = 284

    const val F1 = 290
    const val F2 = 291
    const val F3 = 292
    const val F4 = 293
    const val F5 = 294
    const val F6 = 295
    const val F7 = 296
    const val F8 = 297
    const val F9 = 298
    const val F10 = 299
    const val F11 = 300
    const val F12 = 301
    const val F13 = 302
    const val F14 = 303
    const val F15 = 304
    const val F16 = 305
    const val F17 = 306
    const val F18 = 307
    const val F19 = 308
    const val F20 = 309
    const val F21 = 310
    const val F22 = 311
    const val F23 = 312
    const val F24 = 313
    const val F25 = 314

    const val KP_0 = 320
    const val KP_1 = 321
    const val KP_2 = 322
    const val KP_3 = 323
    const val KP_4 = 324
    const val KP_5 = 325
    const val KP_6 = 326
    const val KP_7 = 327
    const val KP_8 = 328
    const val KP_9 = 329
    const val KP_DECIMAL = 330
    const val KP_DIVIDE = 331
    const val KP_MULTIPLY = 332
    const val KP_SUBTRACT = 333
    const val KP_ADD = 334
    const val KP_ENTER = 335
    const val KP_EQUAL = 336

    const val LEFT_SHIFT = 340
    const val LEFT_CONTROL = 341
    const val LEFT_ALT = 342
    const val LEFT_SUPER = 343
    const val RIGHT_SHIFT = 344
    const val RIGHT_CONTROL = 345
    const val RIGHT_ALT = 346
    const val RIGHT_SUPER = 347

    const val MOD_SHIFT = 0x0001
    const val MOD_CONTROL = 0x0002
    const val MOD_ALT = 0x0004
    const val MOD_SUPER = 0x0008
    const val MOD_CAPS_LOCK = 0x0010
    const val MOD_NUM_LOCK = 0x0020

    const val MOUSE_LEFT = 0
    const val MOUSE_RIGHT = 1
    const val MOUSE_MIDDLE = 2
    const val MOUSE_4 = 3
    const val MOUSE_5 = 4

    const val RELEASE = 0
    const val PRESS = 1
    const val REPEAT = 2

    const val ACTION_MENU = -101
    const val ACTION_CURSOR_MODE = -102
    const val ACTION_KEYBOARD = -103
    const val ACTION_SNEAK_TOGGLE = -104
    const val ACTION_SPRINT_TOGGLE = -105
    const val ACTION_SCREENSHOT = -106
    const val ACTION_FULLSCREEN = -107
    const val ACTION_HIDE_UI = -108

    fun name(key: Int): String = when (key) {
        SPACE -> "Space"
        APOSTROPHE -> "'"
        COMMA -> ","
        MINUS -> "-"
        PERIOD -> "."
        SLASH -> "/"
        SEMICOLON -> ";"
        EQUAL -> "="
        LEFT_BRACKET -> "["
        BACKSLASH -> "\\"
        RIGHT_BRACKET -> "]"
        GRAVE_ACCENT -> "`"
        ESCAPE -> "Esc"
        ENTER -> "Enter"
        TAB -> "Tab"
        BACKSPACE -> "Backspace"
        INSERT -> "Insert"
        DELETE -> "Delete"
        RIGHT -> "→"
        LEFT -> "←"
        DOWN -> "↓"
        UP -> "↑"
        PAGE_UP -> "PgUp"
        PAGE_DOWN -> "PgDn"
        HOME -> "Home"
        END -> "End"
        CAPS_LOCK -> "Caps"
        SCROLL_LOCK -> "Scroll"
        NUM_LOCK -> "NumLock"
        PRINT_SCREEN -> "PrtSc"
        PAUSE -> "Pause"
        LEFT_SHIFT -> "LShift"
        LEFT_CONTROL -> "LCtrl"
        LEFT_ALT -> "LAlt"
        LEFT_SUPER -> "LMeta"
        RIGHT_SHIFT -> "RShift"
        RIGHT_CONTROL -> "RCtrl"
        RIGHT_ALT -> "RAlt"
        RIGHT_SUPER -> "RMeta"
        ACTION_MENU -> "菜单"
        ACTION_CURSOR_MODE -> "光标模式"
        ACTION_KEYBOARD -> "键盘"
        ACTION_SNEAK_TOGGLE -> "潜行"
        ACTION_SPRINT_TOGGLE -> "疾跑"
        ACTION_SCREENSHOT -> "截图"
        ACTION_FULLSCREEN -> "全屏"
        ACTION_HIDE_UI -> "隐藏界面"
        in 65..90 -> key.toChar().toString()
        in 48..57 -> key.toChar().toString()
        in 290..314 -> "F${key - 289}"
        in 320..329 -> "小键盘${key - 320}"
        KP_DECIMAL -> "小键盘."
        KP_DIVIDE -> "小键盘/"
        KP_MULTIPLY -> "小键盘*"
        KP_SUBTRACT -> "小键盘-"
        KP_ADD -> "小键盘+"
        KP_ENTER -> "小键盘Enter"
        KP_EQUAL -> "小键盘="
        else -> "#$key"
    }
}
