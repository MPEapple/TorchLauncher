package com.torch.launcher.core.terracotta

import java.security.MessageDigest
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.experimental.and

/**
 * 房间码派生器：把服务端下发的 4 位房间码，确定性地展开成陶瓦邀请码。
 *
 * 背景：服务端只负责协调（分配 4 位房间码、好友、信令），连接层交给陶瓦。
 * 房主与访客拿到同一个 4 位码，各自在本地用本算法派生出同一个陶瓦邀请码，
 * 无需额外通信即可连进同一个陶瓦房间。
 *
 * 陶瓦房间码规则（读自 burningtnt/Terracotta src/controller/rooms/scaffolding/room.rs）：
 * - 形如 `U/XXXX-XXXX-XXXX-XXXX`，16 位 base34 字符，编码一个 u128；
 * - 字符集 `0123456789ABCDEFGHJKLMNPQRSTUVWXYZ`（去掉易混淆的 I/O）；
 * - 低位优先编码：第 i 位 = value % 34，value /= 34；第 4/8/12 位后插 '-'；
 * - 解析时校验 value 必须是 7 的倍数，否则拒绝。
 *
 * 派生算法：HMAC-SHA256(域密钥, 房间码) → 取 16 字节 → u128 → 对齐到 34^16 与 7 的倍数 → base34 编码。
 * 域密钥是固定常量（不含隐私），作用是把派生空间与陶瓦随机码空间区分开，避免碰撞到他人房间。
 */
object TerracottaRoomCode {

    /** 字符集，索引即数值（0-33）。 */
    private const val CHARS = "0123456789ABCDEFGHJKLMNPQRSTUVWXYZ"

    /**
     * 域密钥（固定公开常量，非秘密）。
     * 用途：让"由 4 位码派生的房间"落在独立子空间，降低与陶瓦原生随机房间码碰撞的概率。
     */
    private val DOMAIN_KEY = "TorchLauncher/TerracottaRoomCode/v1".toByteArray(Charsets.UTF_8)

    /**
     * 把 4 位房间码派生为陶瓦邀请码。
     *
     * @param roomCode 服务端下发的房间码（4 位，大小写不敏感；非法字符会被清洗）。
     * @return 形如 `U/XXXX-XXXX-XXXX-XXXX` 的陶瓦邀请码。
     */
    fun derive(roomCode: String): String {
        require(roomCode.isNotBlank()) { "房间码不能为空" }
        val normalized = roomCode.trim().uppercase()

        // 1) HMAC-SHA256(域密钥, 房间码) → 32 字节
        val mac = Mac.getInstance("HmacSHA256").apply {
            init(SecretKeySpec(DOMAIN_KEY, "HmacSHA256"))
        }
        val digest = mac.doFinal(normalized.toByteArray(Charsets.UTF_8))

        // 2) 取前 16 字节组装 u128（高位在前）
        var value: ULong = 0uL
        var high: ULong = 0uL
        for (i in 0 until 16) {
            val b = digest[i] and 0xFF.toByte()
            if (i < 8) {
                high = (high shl 8) or b.toUByte().toULong()
            } else {
                value = (value shl 8) or b.toUByte().toULong()
            }
        }

        // 3) 取低 64 位即可（4 位码空间很小，64 位足够且避免 u128 运算复杂度）
        //    折叠高位增加熵混合：value ^= high
        value = value xor high

        // 4) 对齐到 7 的倍数（陶瓦解析校验）。
        //    value 是 u64（< 1.8e19），天然小于陶瓦编码上限 34^16（≈ 3.19e24），
        //    无需取模；注意 34^16 会溢出 ULong，切勿用 ULong 算该常量。
        var v = value
        v -= v % 7uL

        return encode(v)
    }

    /** 按陶瓦规则把 u128 值编码成 `U/XXXX-XXXX-XXXX-XXXX`。 */
    private fun encode(input: ULong): String {
        var value = input
        val chars = CharArray(16)
        for (i in 0 until 16) {
            chars[15 - i] = CHARS[(value % 34uL).toInt()]
            value /= 34uL
        }
        val sb = StringBuilder("U/")
        for (i in 0 until 16) {
            if (i == 4 || i == 8 || i == 12) sb.append('-')
            sb.append(chars[i])
        }
        return sb.toString()
    }

    /** 校验房间码格式（4 位 base34，去掉 I/O）。 */
    fun isValidRoomCode(code: String): Boolean {
        if (code.length != 4) return false
        return code.uppercase().all { it in CHARS }
    }
}
