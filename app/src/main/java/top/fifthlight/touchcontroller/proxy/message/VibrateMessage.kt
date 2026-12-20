package top.fifthlight.touchcontroller.proxy.message

/**
 * 震动消息。Kind 与模组侧震动类型对应。
 */
object VibrateMessage {
    enum class Kind {
        ONE_SHOT,
        CLICK,
        DOUBLE_CLICK,
        HEAVY_CLICK,
        TICK,
    }
}
