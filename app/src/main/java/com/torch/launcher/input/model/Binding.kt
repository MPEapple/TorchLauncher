package com.torch.launcher.input.model

sealed interface Binding {

    data class Hold(val keys: List<Int>) : Binding

    data class Tap(val keys: List<Int>, val holdMillis: Long = 40L) : Binding

    data class Rapid(val keys: List<Int>, val intervalMillis: Long = 100L) : Binding

    data class Toggle(val keys: List<Int>) : Binding

    data class Text(val content: String) : Binding

    data object CursorMode : Binding

    data object Keyboard : Binding

    data object Menu : Binding

    data class SwitchGroup(val groupId: String) : Binding

    data object Screenshot : Binding

    data object HideOverlay : Binding

    data class Command(val text: String) : Binding

    data class Macro(val steps: List<Step>, val loop: Boolean = false) : Binding {

        sealed interface Step {

            data class Press(val keys: List<Int>, val holdMillis: Long = 50L) : Step

            data class Delay(val millis: Long) : Step

            data class Look(val dx: Float, val dy: Float) : Step

            data class Scroll(val amount: Float) : Step

            data class Type(val text: String) : Step
        }
    }
}

data class Timing(
    val longPressMillis: Long = 400L,
    val doubleTapMillis: Long = 260L,

    val tapSlopDp: Float = 12f,
)

data class StickFeel(
    val deadZone: Float = 0.12f,
    val sprintThreshold: Float = 0.98f,

    val responseCurve: Float = 1.4f,
    val follow: Follow = Follow.SelfCenter,

    val sneakScale: Float = 0.3f,
) {
    enum class Follow {

        Fixed,

        SelfCenter,

        Floating,
    }
}
