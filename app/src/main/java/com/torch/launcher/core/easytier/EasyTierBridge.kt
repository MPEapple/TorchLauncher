package com.torch.launcher.core.easytier

import android.util.Log
import com.easytier.jni.EasyTierJNI
import org.json.JSONArray
import org.json.JSONObject

/** 组网状态（上层 [EasyTierManager] 用的语义枚举）。 */
enum class EasyTierState { Idle, Starting, Connecting, Connected, Relay, Stopping, Failed, Unavailable }

/** 单个对端信息。 */
data class PeerInfo(
    val peerId: String,
    val virtualIp: String,
    val latencyMs: Int,
    val relayed: Boolean,
    val host: Boolean = false,
)

/** 组网运行统计。 */
data class EasyTierStats(
    val rxBytes: Long,
    val txBytes: Long,
    val peers: Int,
    val latencyMs: Int,
    val relayed: Boolean,
)

/**
 * 联机组网网关：火把门面 → 官方 EasyTier JNI（LGPL-3.0）的适配层。
 *
 * 职责边界：对外契约（[start]/[stop]/[stats]/[peers]/[version]）保持不变，
 * 上层 [EasyTierManager] / [EasyTierVpnService] 无需感知底层实现更换。
 * 底层改为官方 `com.easytier.jni.EasyTierJNI`（{@code libeasytier_android_jni.so}），
 * 不再使用自研 cpp 桥接——官方 JNI 提供完整的实例/TUN/RPC 能力，
 * 火把侧只做"配置 → 实例 → 状态"的语义转换。
 *
 * 状态推送：官方 JNI 无事件回调，[Listener] 由 [EasyTierManager] 的既有
 * 轮询任务驱动（onState/onPeerChange 在 [poll] 中比对后触发）。
 */
object EasyTierBridge {

    private const val TAG = "EasyTierBridge"

    /** 官方 JNI 返回的实例索引上限，覆盖单人联机场景足够。 */
    private const val MAX_INFO_ENTRIES = 32

    @Volatile
    private var loaded = false

    /** 当前运行的实例名（由配置解析得到，用于 setTunFd / 精确停止）。 */
    @Volatile
    private var instanceName: String = "torch-lan"

    /** 最近一次失败原因（来自官方 getLastError）。 */
    @Volatile
    private var lastError: String? = null

    @Volatile
    var nativeVersion: String = ""
        private set

    /** 装载官方 JNI 并读取版本；装载失败不抛异常，以 available()=false 表达。 */
    fun ensureLoaded(): Boolean {
        if (loaded) return true
        loaded = try {
            // 官方 EasyTierJNI 的 object init 已 System.loadLibrary("easytier_android_jni")；
            // 访问 getLastError 触发其初始化——加载失败会以 Throwable 在此暴露，
            // 不重复 dlopen，也不吞异常。
            EasyTierJNI.getLastError()
            nativeVersion = "easytier-android-jni"
            true
        } catch (e: Throwable) {
            Log.w(TAG, "native library unavailable: ${e.message}")
            false
        }
        return loaded
    }

    fun available(): Boolean = loaded

    /**
     * 设置状态监听。官方 JNI 无回调机制，此处仅保留监听器引用，
     * 由 [poll] 按需触发；上层轮询任务负责驱动。
     */
    fun setListener(listener: Listener) {
        synchronized(this) { sListener = listener }
    }

    private var sListener: Listener? = null

    /**
     * 启动组网实例。
     *
     * @param configToml TOML 配置（[EasyTierConfig.toToml] 产生）
     * @param tunFd VpnService 的 TUN 文件描述符
     * @return true 表示配置校验、实例启动、TUN 绑定三步全部成功
     */
    fun start(configToml: String, tunFd: Int): Boolean {
        if (!ensureLoaded()) return false
        instanceName = extractInstanceName(configToml)
        return try {
            check(EasyTierJNI.parseConfig(configToml) == 0) { "配置校验失败" }
            check(EasyTierJNI.runNetworkInstance(configToml) == 0) { "实例启动失败" }
            check(EasyTierJNI.setTunFd(instanceName, tunFd) == 0) { "TUN 绑定失败" }
            lastError = null
            sListener?.onState(STATE_CONNECTED, "组网实例已启动")
            true
        } catch (e: Exception) {
            lastError = safeLastError()
            Log.e(TAG, "启动失败: ${e.message} / $lastError")
            sListener?.onState(STATE_FAILED, lastError ?: e.message.orEmpty())
            false
        }
    }

    /** 停止全部组网实例（火把只维护单实例，停全部即精确停止当前实例）。 */
    fun stop() {
        if (!ensureLoaded()) return
        try {
            EasyTierJNI.retainNetworkInstance(null)
            sListener?.onState(STATE_IDLE, "已断开")
        } catch (e: Exception) {
            lastError = safeLastError()
            Log.w(TAG, "停止失败: ${e.message}")
        }
    }

    /**
     * 轮询一次状态：收集实例信息，比对后触发 [Listener]。
     * 由 [EasyTierManager] 的既有 pollJob 周期调用，替代原生事件回调。
     */
    fun poll() {
        if (!ensureLoaded()) return
        val info = collect()
        val connected = info?.optInt("peer_count", 0) ?: 0
        sListener?.onPeerChange(connected)
        if (info != null) sListener?.onState(STATE_CONNECTED, "已连接：$connected 个对端")
    }

    /** 运行统计：从官方 collectNetworkInfos JSON 中提取收发字节与对端数。 */
    fun stats(): EasyTierStats? {
        val info = collect() ?: return null
        val rx = info.optLong("rx_bytes", 0L)
        val tx = info.optLong("tx_bytes", 0L)
        val peers = info.optInt("peer_count", 0)
        val latency = info.optInt("latency_ms", 0)
        val relayed = info.optBoolean("relayed", false)
        return EasyTierStats(rx, tx, peers, latency, relayed)
    }

    /** 对端列表：从官方 collectNetworkInfos JSON 的 peers 数组解析。 */
    fun peers(): List<PeerInfo> {
        val info = collect() ?: return emptyList()
        val arr = info.optJSONArray("peers") ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val p = arr.optJSONObject(i) ?: return@mapNotNull null
            val id = p.optString("peer_id", "")
            if (id.isEmpty()) return@mapNotNull null
            PeerInfo(
                peerId = id,
                virtualIp = p.optString("virtual_ip", ""),
                latencyMs = p.optInt("latency_ms", 0),
                relayed = p.optBoolean("relayed", false),
                host = p.optBoolean("host", false),
            )
        }
    }

    /** 调用官方信息收集并取第一条实例信息；失败返回 null 并记录错误。 */
    private fun collect(): JSONObject? = try {
        val json = EasyTierJNI.collectNetworkInfos(MAX_INFO_ENTRIES)
        if (json.isNullOrBlank()) null
        else {
            val arr = JSONArray(json)
            if (arr.length() == 0) null else arr.optJSONObject(0)
        }
    } catch (e: Exception) {
        lastError = safeLastError()
        Log.w(TAG, "collect 失败: ${e.message}")
        null
    }

    /** 从 TOML 的 instance_name 字段提取实例名；缺省用稳定默认值。 */
    private fun extractInstanceName(toml: String): String =
        Regex("""(?m)^\s*instance_name\s*=\s*"([^"]+)"""")
            .find(toml)?.groupValues?.get(1)?.takeIf { it.isNotBlank() }
            ?: "torch-lan"

    /** 取官方最后一个错误；官方接口本身异常时返回 null，绝不向上抛。 */
    private fun safeLastError(): String? = try {
        EasyTierJNI.getLastError()
    } catch (e: Exception) {
        Log.w(TAG, "getLastError 失败: ${e.message}")
        null
    }

    /** 最近一次错误（供 UI 展示）。 */
    fun lastError(): String? = lastError

    interface Listener {
        fun onState(state: Int, message: String)
        fun onPeerChange(connected: Int)
    }

}

// 状态常量与上层 EasyTierState 对齐（Idle/Connected/Failed）
const val STATE_IDLE = 0
const val STATE_CONNECTED = 4
const val STATE_FAILED = 7
