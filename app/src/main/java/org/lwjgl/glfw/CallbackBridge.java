package org.lwjgl.glfw;

import android.util.Log;

import androidx.annotation.Keep;
import androidx.annotation.Nullable;

import com.torch.launcher.input.GlfwKey;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

import dalvik.annotation.optimization.CriticalNative;

/**
 * 安卓进程与游戏 JVM 进程之间的输入事件桥（ABI 桩）。
 *
 * <p>本类是跨语言契约的载体：{@code libpojavexec.so} 在 {@code JNI_OnLoad} 时
 * 通过 {@code RegisterNatives} 把 {@code nativeSendXxx} 系列注册到本类，并在
 * JVM 启动后经 {@code GetStaticMethodID} 反向调用 {@code accessAndroidClipboard}、
 * {@code onGrabStateChanged}、{@code onDirectInputEnable}、{@code getAndroidDPI}、
 * {@code notifyLauncher}。因此本类的方法名与签名属于运行时 ABI，
 * <b>不得</b>随意更名或改签名；业务实现一律经 {@link Host} 注入，
 * 本类自身不承载策略。</p>
 *
 * <p>事件类型与剪贴板动作的整数值同样是协议的一部分，
 * 与 native 侧常量逐一对应，两端必须同步修改。</p>
 */
public final class CallbackBridge {

    private static final String TAG = "TorchCallbackBridge";

    // -----------------------------------------------------------------------
    // 事件协议常量（与 libpojavexec 的 input_bridge_v3 常量一致）
    // -----------------------------------------------------------------------

    /** JVM→安卓：文本字符输入（不含修饰键信息）。 */
    public static final int EVENT_TYPE_CHAR = 1000;
    /** JVM→安卓：文本字符输入（含 GLFW 修饰键位）。 */
    public static final int EVENT_TYPE_CHAR_MODS = 1001;
    /** JVM→安卓：光标进入/离开窗口。 */
    public static final int EVENT_TYPE_CURSOR_ENTER = 1002;
    /** JVM→安卓：光标绝对坐标。 */
    public static final int EVENT_TYPE_CURSOR_POS = 1003;
    /** JVM→安卓：帧缓冲尺寸变化。 */
    public static final int EVENT_TYPE_FRAMEBUFFER_SIZE = 1004;
    /** JVM→安卓：键盘事件。 */
    public static final int EVENT_TYPE_KEY = 1005;
    /** JVM→安卓：鼠标按键事件。 */
    public static final int EVENT_TYPE_MOUSE_BUTTON = 1006;
    /** JVM→安卓：滚轮事件。 */
    public static final int EVENT_TYPE_SCROLL = 1007;
    /** JVM→安卓：窗口尺寸变化。 */
    public static final int EVENT_TYPE_WINDOW_SIZE = 1008;

    /** 安卓→JVM：剪贴板写入。 */
    public static final int CLIPBOARD_COPY = 2000;
    /** 安卓→JVM：剪贴板读取。 */
    public static final int CLIPBOARD_PASTE = 2001;
    /** 安卓→JVM：请求宿主打开链接。 */
    public static final int CLIPBOARD_OPEN = 2002;

    /** JVM→安卓通知：游戏侧 SDL（手柄）集成初始化。 */
    public static final int NOTIF_TYPE_SDL = 0;
    /** SDL 通知动作：请求启动器侧完成 SDL 集成。 */
    public static final int ACTION_INIT_LAUNCHER_INTEGRATION = 0;

    // -----------------------------------------------------------------------
    // 共享输入状态（供火把输入层读取；native 不直接访问字段）
    // -----------------------------------------------------------------------

    /** 最近一次光标坐标（GLFW 窗口坐标系）。 */
    public static volatile float mouseX, mouseY;
    /** 光标是否被游戏捕获（相对视角模式）。 */
    public static volatile boolean isGrabbing = false;
    /** 修饰键按住状态，由 {@code GlfwInputBridge} 统一维护。 */
    public static volatile boolean holdingShift, holdingCtrl,
            holdingAlt, holdingCapslock, holdingNumlock;

    private static volatile Host sHost;
    private static final ByteBuffer sGamepadButtons;
    private static final FloatBuffer sGamepadAxes;

    /**
     * 宿主能力注入点。游戏页创建时调用一次；
     * 未注入时 native 回调只记日志并给出安全默认值。
     */
    public interface Host {
        /** 游戏侧请求写入系统剪贴板。 */
        void onClipboardCopy(@Nullable String text);

        /** 游戏侧请求读取系统剪贴板，无内容时返回空串。 */
        @Nullable String onClipboardPaste();

        /** 游戏侧请求宿主打开链接。 */
        void onOpenLink(@Nullable String link);

        /** 光标捕获状态变化（进入/退出相对视角模式）。 */
        void onGrabStateChanged(boolean grabbing);

        /** 内容缩放系数，参与 {@code glfwGetWindowContentScale} 计算。 */
        float densityScale();

        /** 游戏侧启动器集成通知；返回是否已处理。 */
        boolean onLauncherNotification(int type, int[] action);
    }

    /** 注入宿主能力；重复调用以最后一次为准。 */
    public static void install(@Nullable Host host) {
        sHost = host;
    }

    /** 取当前宿主；未注入时返回 null 并记录告警。 */
    @Nullable
    private static Host host() {
        Host host = sHost;
        if (host == null) {
            Log.w(TAG, "宿主未注入：native 回调将走安全默认路径");
        }
        return host;
    }

    /** 计算当前按住的修饰键位组合（{@link GlfwKey} 的 {@code MOD_*} 位或）。 */
    public static int currentMods() {
        int mods = 0;
        if (holdingShift) mods |= GlfwKey.MOD_SHIFT;
        if (holdingCtrl) mods |= GlfwKey.MOD_CONTROL;
        if (holdingAlt) mods |= GlfwKey.MOD_ALT;
        if (holdingCapslock) mods |= GlfwKey.MOD_CAPS_LOCK;
        if (holdingNumlock) mods |= GlfwKey.MOD_NUM_LOCK;
        return mods;
    }

    // -----------------------------------------------------------------------
    // native 反调入口（JVM 侧调用；签名是 ABI，@Keep 防 R8 裁剪）
    // -----------------------------------------------------------------------

    /**
     * JVM 侧剪贴板访问。
     *
     * @param action  {@link #CLIPBOARD_COPY} / {@link #CLIPBOARD_PASTE} /
     *                {@link #CLIPBOARD_OPEN}
     * @param payload COPY 时为待写入文本；OPEN 时为链接
     * @return PASTE 返回剪贴板文本（可为空串），其余返回 null
     */
    @Keep
    @SuppressWarnings("unused")
    private static String accessAndroidClipboard(int action, @Nullable String payload) {
        Host host = host();
        if (host == null) return null;
        switch (action) {
            case CLIPBOARD_COPY:
                host.onClipboardCopy(payload);
                return null;
            case CLIPBOARD_PASTE:
                String text = host.onClipboardPaste();
                return text == null ? "" : text;
            case CLIPBOARD_OPEN:
                host.onOpenLink(payload);
                return null;
            default:
                Log.w(TAG, "未知剪贴板动作: " + action);
                return null;
        }
    }

    /** JVM 侧光标捕获状态变化通知。 */
    @Keep
    @SuppressWarnings("unused")
    private static void onGrabStateChanged(boolean grabbing) {
        isGrabbing = grabbing;
        Host host = host();
        if (host != null) host.onGrabStateChanged(grabbing);
    }

    /** JVM 侧通知手柄直接输入模式可用。 */
    @Keep
    @SuppressWarnings("unused")
    private static void onDirectInputEnable() {
        Log.i(TAG, "游戏侧手柄直接输入已启用");
    }

    /** JVM 侧查询内容缩放系数（{@code glfwGetWindowContentScale}）。 */
    @Keep
    @SuppressWarnings("unused")
    private static float getAndroidDPI() {
        Host host = host();
        return host != null ? host.densityScale() : 1.0f;
    }

    /**
     * JVM 侧启动器集成通知。当前版本未实现游戏侧 SDL 控制器集成
     * （手柄输入由火把 {@code GamepadMapper} 直接从 Android API 采集），
     * 因此统一交由宿主决策并如实回报。
     */
    @Keep
    @SuppressWarnings("unused")
    private static boolean notifyLauncher(int type, int[] action) {
        Log.d(TAG, "启动器通知: type=" + type);
        Host host = host();
        return host != null && host.onLauncherNotification(type, action);
    }

    // -----------------------------------------------------------------------
    // 发送侧入口（供 GlfwInputBridge 门面调用）
    // -----------------------------------------------------------------------

    /** 发送光标绝对坐标，并同步缓存供相对模式使用。 */
    public static void sendCursorPos(float x, float y) {
        mouseX = x;
        mouseY = y;
        nativeSendCursorPos(x, y);
    }

    /** 发送滚轮事件（GLFW 双轴语义）。 */
    public static void sendScroll(double xoffset, double yoffset) {
        nativeSendScroll(xoffset, yoffset);
    }

    /** 发送窗口（帧缓冲）尺寸。 */
    public static void sendScreenSize(int width, int height) {
        nativeSendScreenSize(width, height);
    }

    /** 请求设置光标捕获状态；实际结果经 {@link #onGrabStateChanged} 回流。 */
    public static void setGrabbing(boolean grabbing) {
        nativeSetGrabbing(grabbing);
    }

    /** 发送键盘事件（GLFW action：0 释放 / 1 按下）。 */
    public static void sendKey(int key, int scancode, boolean down, int mods) {
        nativeSendKey(key, scancode, down ? GlfwKey.PRESS : GlfwKey.RELEASE, mods);
    }

    /** 发送鼠标按键事件（GLFW action：0 释放 / 1 按下）。 */
    public static void sendMouseButton(int button, boolean down, int mods) {
        nativeSendMouseButton(button, down ? GlfwKey.PRESS : GlfwKey.RELEASE, mods);
    }

    /**
     * 发送文本字符。同时走 CharMods（旧版 MC 的聊天输入依赖它）
     * 与 Char（新版 MC 只注册 Char 回调）两条事件流，覆盖全部版本行为。
     */
    public static void sendChar(char c, int mods) {
        nativeSendCharMods(c, mods);
        nativeSendChar(c);
    }

    // -----------------------------------------------------------------------
    // native 声明（签名与 libpojavexec 的 RegisterNatives 注册表一致）
    // -----------------------------------------------------------------------

    @CriticalNative
    private static native boolean nativeSendChar(char codepoint);

    @CriticalNative
    private static native boolean nativeSendCharMods(char codepoint, int mods);

    @CriticalNative
    private static native void nativeSendKey(int key, int scancode, int action, int mods);

    @CriticalNative
    private static native void nativeSendCursorPos(float x, float y);

    @CriticalNative
    private static native void nativeSendMouseButton(int button, int action, int mods);

    @CriticalNative
    private static native void nativeSendScroll(double xoffset, double yoffset);

    @CriticalNative
    private static native void nativeSendScreenSize(int width, int height);

    /** 是否启用 native 侧输入栈队列（窗口未就绪时缓存事件）。 */
    @CriticalNative
    public static native void nativeSetUseInputStackQueue(boolean useInputStackQueue);

    private static native void nativeSetGrabbing(boolean grabbing);

    private static native void nativeSetWindowAttrib(int attrib, int value);

    private static native ByteBuffer nativeCreateGamepadButtonBuffer();

    private static native ByteBuffer nativeCreateGamepadAxisBuffer();

    // -----------------------------------------------------------------------
    // 手柄直接输入缓冲：native 以直接内存共享按键/摇杆状态
    // -----------------------------------------------------------------------

    /** 手柄按键状态缓冲（LITTLE_ENDIAN 直接内存，布局由 native 定义）。 */
    public static ByteBuffer gamepadButtons() {
        return sGamepadButtons.duplicate();
    }

    /** 手柄摇杆状态缓冲（LITTLE_ENDIAN float 直接内存）。 */
    public static FloatBuffer gamepadAxes() {
        return sGamepadAxes.duplicate();
    }

    static {
        try {
            System.loadLibrary("pojavexec");
        } catch (UnsatisfiedLinkError e) {
            // 装载失败意味着安装包不完整或 ABI 不匹配，后续游戏必然无法运行。
            // 显式转译为可读错误，而不是把 UnsatisfiedLinkError 留给调用方。
            throw new IllegalStateException("libpojavexec 装载失败：安装包不完整或 ABI 不匹配", e);
        }
        ByteBuffer buttons = nativeCreateGamepadButtonBuffer();
        ByteBuffer axes = nativeCreateGamepadAxisBuffer();
        sGamepadButtons = buttons.order(ByteOrder.LITTLE_ENDIAN);
        sGamepadAxes = axes.order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer();
    }

    private CallbackBridge() {
        // 纯静态契约类，禁止实例化。
    }
}
