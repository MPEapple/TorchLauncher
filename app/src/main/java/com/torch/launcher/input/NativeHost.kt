package com.torch.launcher.input

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import org.lwjgl.glfw.CallbackBridge

/**
 * native 反调的进程级宿主。
 *
 * 汇聚两条 native 回调链的全部宿主能力：
 * - GLFW 链（1.13+）：[CallbackBridge.Host]，经 [org.lwjgl.glfw.CallbackBridge] 反调
 * - AWT 链（1.12-）：`net.kdt.pojavlaunch.MainActivity` 兼容桩反调
 *
 * 游戏页创建时调用 [install] 一次；宿主就绪前 native 回调只记日志。
 */
object NativeHost : CallbackBridge.Host {

    private const val TAG = "TorchNativeHost"

    private lateinit var appContext: Context
    private var clipboard: ClipboardManager? = null

    /** 光标捕获状态监听，游戏页据此切换 UI（虚拟摇杆 / 指针显示）。 */
    var onGrabStateChanged: ((Boolean) -> Unit)? = null

    /** 供 Java 侧兼容桩（net.kdt.pojavlaunch.MainActivity）访问的单例入口。 */
    @JvmStatic
    fun get(): NativeHost = this

    /** 游戏页创建时注入上下文并完成双链注册。 */
    fun install(context: Context) {
        appContext = context.applicationContext
        clipboard = appContext.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        CallbackBridge.install(this)
    }

    /**
     * AWT 链（cacio）请求查询系统剪贴板。
     * 完整回传链在阶段 4 联调补齐；当前仅记录，见 MainActivity 桩注释。
     */
    fun onQuerySystemClipboard() {
        Log.d(TAG, "AWT 链请求查询系统剪贴板（回传链待阶段 4 联调）")
    }

    // ------------------------------------------------------------------
    // GLFW 链（CallbackBridge.Host）
    // ------------------------------------------------------------------

    override fun onClipboardCopy(text: String?) {
        if (text.isNullOrEmpty()) return
        clipboard?.setPrimaryClip(ClipData.newPlainText("torch", text))
    }

    override fun onClipboardPaste(): String? {
        val clip = clipboard?.primaryClip ?: return null
        if (!clip.description.hasMimeType("text/plain")) return null
        return clip.getItemAt(0).text?.toString()
    }

    override fun onOpenLink(link: String?) {
        if (link.isNullOrBlank()) return
        try {
            appContext.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
            // 无可处理该链接的应用属于用户环境问题，记录而不中断游戏。
            Log.w(TAG, "打开链接失败: $link", e)
        }
    }

    override fun onGrabStateChanged(grabbing: Boolean) {
        onGrabStateChanged?.invoke(grabbing)
    }

    override fun densityScale(): Float = appContext.resources.displayMetrics.density

    /**
     * 游戏侧启动器集成通知。当前版本未实现游戏内 SDL 控制器集成
     * （手柄输入由 [GamepadMapper] 直接从 Android API 采集），
     * 如实回报"未处理"。
     */
    override fun onLauncherNotification(type: Int, action: IntArray): Boolean = false
}
