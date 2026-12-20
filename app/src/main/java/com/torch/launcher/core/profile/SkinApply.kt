package com.torch.launcher.core.profile

import com.torch.launcher.core.account.Account
import com.torch.launcher.core.account.AccountStore
import com.torch.launcher.core.account.AuthlibAuth
import com.torch.launcher.core.account.MicrosoftAuth

/**
 * 统一换肤入口：给一张 PNG，按账号类型走正确的上传方式。
 *
 * - 正版（Microsoft）：传到 Mojang 官方 profile。
 * - 外置登录（Authlib，如 Little Skin）：传到该账号的 Yggdrasil 皮肤站。
 * - 离线账号：不上传服务器，只落地到本地皮肤仓库 [SkinVault] 并切换。
 *
 * 对应 Little Skin 网页上「点皮肤 → 选账号 → 自动识别类型 → 按正确方式穿上」的流程。
 */
class SkinApply(
    private val accounts: AccountStore,
    private val microsoft: MicrosoftAuth,
    private val authlib: AuthlibAuth,
    private val vault: SkinVault,
) {
    data class Result(
        val ok: Boolean,
        val message: String,
        val accountType: Account.Type,
    )

    /** 把 PNG 应用到指定账号（默认当前选中账号）。 */
    suspend fun apply(
        png: ByteArray,
        slim: Boolean,
        account: Account? = accounts.selected(),
        localName: String = "皮肤",
    ): Result {
        val acc = account ?: return Result(false, "没有选中的账号", Account.Type.Offline)
        return when (acc.type) {
            Account.Type.Microsoft -> try {
                microsoft.uploadSkin(acc.accessToken, png, slim)
                Result(true, "已更新正版皮肤", acc.type)
            } catch (t: Throwable) {
                Result(false, "正版皮肤上传失败：${t.message ?: t.javaClass.simpleName}", acc.type)
            }
            Account.Type.Authlib -> try {
                authlib.uploadSkin(acc, png, slim)
                Result(true, "已更新外置登录皮肤", acc.type)
            } catch (t: Throwable) {
                Result(false, "外置皮肤上传失败：${t.message ?: t.javaClass.simpleName}", acc.type)
            }
            Account.Type.Offline -> {
                val entry = vault.importBytes(png, localName)
                if (entry != null) {
                    vault.selectImported(entry.id)
                    Result(true, "已换上本地皮肤", acc.type)
                } else {
                    Result(false, "皮肤文件无效", acc.type)
                }
            }
        }
    }
}
