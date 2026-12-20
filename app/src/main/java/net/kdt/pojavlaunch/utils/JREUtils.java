package net.kdt.pojavlaunch.utils;

import android.view.Surface;

/**
 * libpojavexec（Amethyst 底座）native 层的窗口桥接声明。
 *
 * <p>本类仅按 libpojavexec.so 的 JNI 符号契约声明 native 方法
 * （如 {@code Java_net_kdt_pojavlaunch_utils_JREUtils_setupBridgeWindow}），
 * 用于把安卓 Surface 绑定为 native 渲染窗口；不含任何上游实现代码。
 * 类名与包名是符号契约的一部分，不得更名。</p>
 */
public final class JREUtils {

    static {
        // AWT 渲染桥（1.12- 版本 cacio 反调走 libpojavexec_awt 的符号）。
        // 装载失败意味着安装包不完整，显式转译错误而非留下 UnsatisfiedLinkError。
        try {
            System.loadLibrary("pojavexec_awt");
        } catch (UnsatisfiedLinkError e) {
            throw new IllegalStateException("libpojavexec_awt 装载失败：安装包不完整或 ABI 不匹配", e);
        }
    }

    /** 将安卓 Surface 绑定为 native 渲染窗口（GL 与 AWT 链共用入口）。 */
    public static native void setupBridgeWindow(Surface surface);

    /** 解除并释放当前绑定的窗口。 */
    public static native void releaseBridgeWindow();

    /**
     * 1.12- AWT 渲染路径：把当前 AWT 帧拷贝为安卓侧 RGB 数据。
     * 返回 int[0] 表示帧未就绪。
     */
    public static native int[] renderAWTScreenFrame();

    private JREUtils() {
        // 纯符号契约类，禁止实例化。
    }
}
