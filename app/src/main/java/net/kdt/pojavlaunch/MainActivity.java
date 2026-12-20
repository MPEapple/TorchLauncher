package net.kdt.pojavlaunch;

import androidx.annotation.Keep;
import androidx.annotation.Nullable;

import com.torch.launcher.input.NativeHost;

/**
 * libpojavexec（Amethyst 底座）native 层的反调兼容桩。
 *
 * <p>awt_bridge.c（AWT/cacio 链，服务 1.12- 版本）在 dalvik classpath 上按固定
 * 包名查找本类并反调 {@code openLink} / {@code querySystemClipboard} /
 * {@code putClipboardData}；类名与方法签名是运行时 ABI，不得更名。</p>
 *
 * <p>本类只承载 ABI，业务全部委托 [NativeHost]；不含任何上游实现代码。</p>
 */
public final class MainActivity {

    /**
     * 游戏侧请求打开链接或文件路径。
     * native 侧以同一签名回调（OpenLink / OpenPath 两条路）。
     */
    @Keep
    @SuppressWarnings("unused")
    public static void openLink(@Nullable String link) {
        NativeHost.get().onOpenLink(link);
    }

    /**
     * 游戏侧（cacio）请求查询系统剪贴板。
     * 完整的回传链（读系统剪贴板 → 反向通知 cacio）在阶段 4 联调时补齐；
     * 当前版本仅记录事件，不影响 1.12- 游戏启动与运行。
     */
    @Keep
    @SuppressWarnings("unused")
    public static void querySystemClipboard() {
        NativeHost.get().onQuerySystemClipboard();
    }

    /** 游戏侧（cacio）请求写入系统剪贴板。 */
    @Keep
    @SuppressWarnings("unused")
    public static void putClipboardData(@Nullable String data, @Nullable String mime) {
        NativeHost.get().onClipboardCopy(data);
    }

    private MainActivity() {
        // 纯静态 ABI 桩，禁止实例化。
    }
}
