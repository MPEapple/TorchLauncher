package com.torch.launcher.feature.settings

import com.torch.launcher.R
import androidx.compose.ui.res.stringResource
import com.torch.launcher.core.lobby.LobbyApi
import com.torch.launcher.feature.lobby.LobbyGate

/**
 * 关于页三份法律文本的单一数据源。
 *
 * 设计约束：
 * - 文本集中在此，设置页与协议弹窗共用，避免出现两份会漂移的副本；
 * - 服务端地址取自 [LobbyApi.DEFAULT_BASE]，CF Tunnel 上线后只改一处即可全文同步；
 * - 文案按"短句说事实、不说教"的口径撰写，避免模板化套话。
 */
object AboutDocuments {

    /** 联机协调服务地址，随 [LobbyApi.DEFAULT_BASE] 自动更新。 */
    private val serverBase: String
        get() = LobbyApi.DEFAULT_BASE.ifBlank { "未配置（开源包不包含官方联机服务）" }

    /** 隐私政策：说明离线默认、联机可选、服务器存什么、账号令牌边界、如何关闭。 */
    val privacyPolicy: String get() = """火把启动器 · 隐私政策

启动器本体在你手机上离线运行。不开联机、不登录微软账号时，它不联网，也不向任何服务器发送你的信息。

一、联机是可选的
联机功能需要你主动在「设置 → 联机大厅」开启，并同意《联机用户协议》。不开就不用，它不会自己运行。

二、联机时服务器存什么
房间名、房间码、你的昵称、好友编号（UID）和在线状态，存在联机协调服务器（地址见文末）。房主下线或解散房间后，房间和聊天记录会被删除。游戏连接由本机的陶瓦进程建立，不经协调服务器。
存档和游戏内容不上传。游戏数据在你的设备之间点对点传输，直连不通时经组网中继节点转发，不经协调服务器。

三、微软账号
登录用的是 Minecraft 官方启动器公开的 Client ID。访问令牌只存在本机加密存储里。服务器拿它向微软校验身份，校验完不留存。离线账号没有令牌，服务器只按设备标识去重，不会当成你的身份。

四、第三方
游戏下载走 Mojang 官方源或 BMCLAPI 镜像；联机连接用陶瓦（独立进程）；渲染与图形运行时见「开源组件」。这些组件各有自己的条款。

五、怎么关
「设置 → 联机大厅」关掉联机，就不再连协调服务器。好友资料绑定你的正版身份，如需删除可联系发布渠道处理。

六、协调服务器
地址：$serverBase
它只做房间协调与好友信令，不存游戏内容。

七、未成年人
未成年人在监护人陪同下使用。"""

    /** 开源许可：按组件分组列出许可与来源，署名集中在此页。 */
    val openSourceLicenses: String = """火把启动器 · 开源组件与许可

火把启动器自身代码为闭源自研。启动桥接层与图形运行时已从 GPL 底座替换为自研实现与宽松许可组件，未使用 FCL / Zalith 的 GPL 代码。

启动核心
· Amethyst — LGPL-3.0 — 启动核心底座（Pojav 直系）
· PojavLauncher JREUtils — LGPL-3.0 — Java 运行时装载
· LWJGL / LWJGLX / AWT — BSD-3-Clause 及各自许可 — 输入与旧版兼容层

联机
· Terracotta（陶瓦）— AGPL-3.0 — 联机连接；以官方未修改的独立二进制运行，本应用经 HTTP 进程间通信与其交互，未链接、未修改（适用 AGPL 例外条款第 2 条，故本应用不被 AGPL 传染）
· EasyTier — LGPL-3.0 — 陶瓦内置的组网核心（随陶瓦二进制分发，本应用不直接链接）

渲染与图形
· gl4es / mobileglues / zink / ANGLE / Mesa / virGL / SDL2 / SDL3 / spirv-cross — 各自宽松许可（MIT / BSD / Apache / LGPL 等），随包二进制未修改

基础库
· bytehook — MIT — 退出码捕获
· Kotlin / Compose / OkHttp / kotlinx.serialization / MMKV / Coil — Apache-2.0

资源来源
· 版本元数据与游戏文件：Mojang 官方、BMCLAPI 镜像
· 键位布局：FCL-Controllers 仅作格式参考，实现独立编写

完整许可文本与仓库地址可到各组件官网查询。署名与许可声明集中在此页。"""

    /** 联机用户协议：复用大厅协议弹窗的同一份文本，避免两份副本漂移。 */
    val lobbyAgreement: String get() = LobbyGate.AGREEMENT_TEXT
}
