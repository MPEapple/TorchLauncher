package top.fifthlight.touchcontroller.proxy.client

import top.fifthlight.touchcontroller.proxy.client.android.transport.UnixSocketTransport
import top.fifthlight.touchcontroller.proxy.message.FloatRect
import top.fifthlight.touchcontroller.proxy.message.VibrateMessage
import top.fifthlight.touchcontroller.proxy.message.input.TextInputState

/**
 * 启动器侧代理客户端桩。
 * 真实实现经 socket 与 TouchController 模组双向通信；工程内保留接口与状态句柄，
 * 方法体为空实现，待接入真实传输层后补齐。
 */
class LauncherProxyClient(
    val transport: UnixSocketTransport,
    val capabilities: Set<PlatformCapability>,
) {

    interface InputHandler {
        fun updateState(textInputState: TextInputState?)
        fun updateCursor(cursorRect: FloatRect?)
        fun updateArea(inputAreaRect: FloatRect?)
    }

    interface VibrationHandler {
        fun vibrate(kind: VibrateMessage.Kind)
    }

    var vibrationHandler: VibrationHandler? = null

    var inputHandler: InputHandler? = null

    fun run() {}

    fun updateTextInputState(state: TextInputState?) {}

    fun clearPointer() {}

    fun removePointer(id: Int) {}

    fun addPointer(id: Int, x: Float, y: Float) {}
}
