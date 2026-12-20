package com.torch.launcher.core

import com.tencent.mmkv.MMKV
import com.torch.launcher.core.network.Mirror
import com.torch.launcher.core.runtime.RendererSpec
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class LauncherSettings {

    private val mm: MMKV = MMKV.mmkvWithID(SettingKey.FILE)

    var defaultMemoryMb: Int
        get() = mm.decodeInt(SettingKey.MEMORY_MB, Defaults.MEMORY_MB)
            .coerceIn(Defaults.MEMORY_MIN_MB, Defaults.MEMORY_MAX_MB)
        set(value) {
            mm.encode(
                SettingKey.MEMORY_MB,
                value.coerceIn(Defaults.MEMORY_MIN_MB, Defaults.MEMORY_MAX_MB),
            )
        }

    /** 启用后一次性提醒是否已展示（只提醒一次）。 */
    var lobbyPromptedOnce: Boolean
        get() = mm.decodeBool(SettingKey.LOBBY_PROMPTED_ONCE, false)
        set(value) {
            mm.encode(SettingKey.LOBBY_PROMPTED_ONCE, value)
        }

    /** 已同意的联机协议版本号；0 表示从未同意。 */
    var lobbyAgreedVersion: Int
        get() = mm.decodeInt(SettingKey.LOBBY_AGREED_VERSION, 0)
        set(value) {
            mm.encode(SettingKey.LOBBY_AGREED_VERSION, value)
        }

    /** 联机大厅是否已启用（默认关闭；启用前提是已同意联机用户协议）。 */
    var lobbyEnabled: Boolean
        get() = mm.decodeBool(SettingKey.LOBBY_ENABLED, false)
        set(value) {
            mm.encode(SettingKey.LOBBY_ENABLED, value)
        }

    var windowWidth: Int
        get() = mm.decodeInt(SettingKey.WINDOW_WIDTH, Defaults.WINDOW_WIDTH)
        set(value) {
            mm.encode(SettingKey.WINDOW_WIDTH, value)
        }

    var windowHeight: Int
        get() = mm.decodeInt(SettingKey.WINDOW_HEIGHT, Defaults.WINDOW_HEIGHT)
        set(value) {
            mm.encode(SettingKey.WINDOW_HEIGHT, value)
        }

    var renderer: RendererSpec
        get() = RendererSpec.byId(mm.decodeString(SettingKey.RENDERER_ID, null))
        set(value) {
            mm.encode(SettingKey.RENDERER_ID, value.name)
        }

    /** 用户是否手动选过渲染器（null 表示从未设置，可按版本智能选择）。 */
    val rendererManuallySet: Boolean
        get() = !mm.decodeString(SettingKey.RENDERER_ID, null).isNullOrBlank()

    /**
     * 启动某个版本时实际使用的渲染器。
     *
     * 用户手动选过就尊重用户选择；从未选过时按版本智能默认：
     * 1.17+ 用 MobileGlues（可直接跑 Sodium，FPS 明显更好），旧版用 GL4ES 保证兼容。
     * 这是性能差异化优势，且完全不覆盖用户的显式选择。
     */
    fun rendererFor(versionId: String): RendererSpec {
        if (rendererManuallySet) return renderer
        return if (supportsModernRenderer(versionId)) RendererSpec.MOBILEGLUES else RendererSpec.GL4ES
    }

    private fun supportsModernRenderer(versionId: String): Boolean {
        val parts = versionId.removePrefix("release ").split(".")
        val major = parts.getOrNull(0)?.toIntOrNull() ?: return false
        val minor = parts.getOrNull(1)?.toIntOrNull() ?: return false
        return major > 1 || (major == 1 && minor >= 17)
    }

    var playerName: String
        get() = mm.decodeString(SettingKey.PLAYER_NAME, null)?.takeIf { it.isNotBlank() } ?: Defaults.PLAYER_NAME
        set(value) {
            mm.encode(SettingKey.PLAYER_NAME, value.trim())
        }

    var javaMajorOverride: Int?
        get() = mm.decodeInt(SettingKey.JAVA_MAJOR, -1).takeIf { it > 0 }
        set(value) {
            mm.encode(SettingKey.JAVA_MAJOR, value ?: -1)
        }

    var mirror: Mirror
        get() = Mirror.byId(mm.decodeString(SettingKey.MIRROR_ID, null))
        set(value) {
            mm.encode(SettingKey.MIRROR_ID, value.id)
        }

    private val _themeMode = MutableStateFlow(mm.decodeInt(SettingKey.THEME_MODE, 0))
    val themeModeFlow: StateFlow<Int> = _themeMode

    var themeMode: Int
        get() = _themeMode.value
        set(value) {
            mm.encode(SettingKey.THEME_MODE, value)
            _themeMode.value = value
        }

    val hasFixedWindow: Boolean get() = windowWidth > 0 && windowHeight > 0

    fun resetAll() = mm.clearAll()
}
