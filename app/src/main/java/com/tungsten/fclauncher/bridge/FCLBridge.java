package com.tungsten.fclauncher.bridge;

import java.util.List;

/**
 * JVM 装载桥：Java 侧对 libctorch.so（火把自研 native 装载库）的声明面。
 *
 * <p>职责边界：本类只声明跨语言接口；装载策略（JRE 库清单、渲染器装载、
 * 退出码捕获）由 {@code GameLauncher} 编排，native 实现见 {@code libctorch}。
 * 退出捕获依赖 MIT 许可的 bytehook 对 libc {@code exit/_exit} 做运行时挂钩。</p>
 */
public final class FCLBridge {

    /** JVM 进程退出回调：退出码经此回流到启动器 UI。 */
    public interface ExitCallback {
        void onExit(int code);
    }

    private ExitCallback exitCallback;

    public FCLBridge() {}

    static {
        System.loadLibrary("bytehook");
        System.loadLibrary("ctorch");
    }

    /** 将 stdout/stderr 重定向到指定文件（游戏日志通道）。 */
    public native int redirectStdio(String path);

    /** 切换进程工作目录到游戏数据目录。 */
    public native int chdir(String path);

    /** 写入进程环境变量（native 侧 setenv，供 JVM 子环境继承）。 */
    public native void setenv(String key, String value);

    /** 装载指定动态库，返回句柄（0 表示失败）。 */
    public native long dlopen(String path);

    /** 追加 {@code LD_LIBRARY_PATH} 搜索路径。 */
    public native void setLdLibraryPath(String path);

    /** 注册退出捕获：native 侧挂钩 exit 系调用并回调 {@link #onExit}。 */
    public native void setupExitTrap(FCLBridge bridge);

    /** 安装 bytehook 挂钩（一次性；须在 {@link #setupExitTrap} 之前调用）。 */
    public static native void initializeHooks();

    public void onExit(int code) {
        ExitCallback cb = exitCallback;
        if (cb != null) cb.onExit(code);
    }

    public void setExitCallback(ExitCallback callback) {
        this.exitCallback = callback;
    }

    public void installExitTrap() {
        setupExitTrap(this);
    }

    public void setWorkingDirectory(String path) {
        chdir(path);
    }

    public void setLibraryPath(String path) {
        setLdLibraryPath(path);
    }

    public void putEnv(String key, String value) {
        setenv(key, value);
    }

    public int redirectStdout(String logPath) {
        return redirectStdio(logPath);
    }
}
