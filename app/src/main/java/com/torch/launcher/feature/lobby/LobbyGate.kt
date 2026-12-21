package com.torch.launcher.feature.lobby

import com.torch.launcher.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.torch.launcher.core.AppGraph

/**
 * 联机大厅启用闸门。
 *
 * 交互契约（与用户约定）：
 * 1. 联机大厅默认关闭——主界面联机入口在启用前不直接可用；
 * 2. 首次启用弹出《联机用户协议》，同意即启用并记录版本号；
 * 3. 协议每次更新版本号会重新弹一次，其余情况**只提醒一次**；
 * 4. 启用后开关常驻 设置 → 联机大厅，可随时开关；
 * 5. 联机相关免责条款见 [AGREEMENT_TEXT]。
 */
object LobbyGate {

    /**
     * 协议版本号：协议全文硬编码于 APP 内，无远程下发通道。
     * 仅当发布新版本 APP 且协议内容变更时手动递增，
     * 让已同意过的用户在新版上重新确认一次。
     */
    const val AGREEMENT_VERSION = 1

    /**
     * 《联机用户协议》（原创文本，语义覆盖第三方组件署名与免责）。
     */
    const val AGREEMENT_TEXT: String = """使用联机功能前请确认以下条款：

一、服务说明
1. 联机连接由开源组件 Terracotta（陶瓦，AGPL-3.0）以独立进程 + HTTP 接口方式提供，本应用通过端口转发与之交互，未与其链接、未修改其二进制；版权与许可信息见stringResource(R.string.lobby_gate_about)。
2. 房间号由本应用服务端协调，连接可用性受网络环境、运营商策略及第三方服务影响。

二、风险与免责
1. 联机数据经由网络在参与设备间传输，开发者不对传输过程中的数据丢失、延迟或泄露承担责任，请自行评估并做好保护。
2. 联机服务按stringResource(R.string.lobby_gate_as_is)提供，不对其可用性、稳定性或适用性作任何明示或默示的保证。
3. 联机房间内其他参与者的行为由其本人负责；因其他参与者行为造成的任何损失，开发者不承担责任。
4. 因使用联机功能导致的任何直接或间接损失（包括但不限于存档损坏、账号异常、设备安全），开发者不承担责任。

三、使用规范与承诺
1. 你承诺：在中国大陆境内使用联机功能时，将严格遵守《中华人民共和国网络安全法》等法律法规及所在地区的相关规定，仅将本功能用于学习、创作、娱乐等正当用途。
2. 你承诺不将联机功能用于任何违法用途，包括但不限于：传播违法违规信息、破坏或干扰他人的网络与设备安全、进行任何危害网络安全的活动。
3. 不得利用联机功能侵犯他人合法权益，包括但不限于传播恶意程序、窃取他人数据、干扰他人正常使用。
4. 你须对自己在联机网络中的全部行为负责；因违反本条款造成的后果由行为人自行承担。

四、隐私与数据说明
1. 联机功能不经开发者服务器中转你的游戏数据；游戏连接由本机的陶瓦进程经端口转发建立。
2. 陶瓦进程在本机监听回环地址的临时端口供游戏连接，不对外暴露；你的主机名会在房间内可见。
3. 联机功能不收集、不上传你的个人身份信息、存档内容或游戏数据到开发者侧。
4. 如需停止联机，可在stringResource(R.string.lobby_gate_settings)中关闭，陶瓦进程会随之退出。

五、协议生效与变更
1. 点击stringResource(R.string.lobby_gate_agree)即表示你已阅读、理解并接受本协议全部内容。
2. 你可随时在stringResource(R.string.lobby_gate_settings)中关闭联机功能；关闭即停止使用本协议项下的全部服务。"""

    /** 是否已同意当前版本协议。 */
    fun agreed(): Boolean =
        AppGraph.settings.lobbyAgreedVersion >= AGREEMENT_VERSION

    /** 启用后的一次性提醒是否已展示（只提醒用户一次）。 */
    fun promptedOnce(): Boolean =
        AppGraph.settings.lobbyPromptedOnce

    /** 标记一次性提醒已展示。 */
    fun markPrompted() {
        AppGraph.settings.lobbyPromptedOnce = true
    }

    /** 是否已启用联机大厅（启用前提：已同意协议）。 */
    fun enabled(): Boolean = AppGraph.settings.lobbyEnabled

    /** 同意协议：记录本地版本、启用，并向服务端登记协议版本（供建房/加入校验）。 */
    fun agree() {
        // 本地启用记录；服务端协议登记由大厅页的协议弹窗（acceptAgreement）完成，此处不重复上报。
        AppGraph.settings.lobbyAgreedVersion = AGREEMENT_VERSION
        AppGraph.settings.lobbyEnabled = true
    }

    /** 关闭联机大厅（设置页开关）。 */
    fun disable() {
        AppGraph.settings.lobbyEnabled = false
    }

}

/**
 * 大厅入口闸门组件：
 * - 已启用 → 直接渲染内容；
 * - 未启用 → 展示启用引导（说明 + 按钮），点击后弹协议，同意即进入。
 */
@Composable
fun LobbyGateHost(onStayOff: () -> Unit = {}, content: @Composable () -> Unit) {
    var enabled by remember { mutableStateOf(LobbyGate.enabled()) }
    // 未同意过协议时进入联机大厅自动弹出（拒绝后再进会再弹，直到同意为止）
    var showAgreement by remember { mutableStateOf(!LobbyGate.agreed()) }
    var showOnceNotice by remember { mutableStateOf(LobbyGate.enabled() && !LobbyGate.promptedOnce()) }
    // 内置阅读器当前内容：null 表示关闭；打开时覆盖弹窗，返回后弹窗状态保留
    var viewer by remember { mutableStateOf<Pair<String, String>?>(null) }

    if (enabled) {
        content()
        if (showOnceNotice) {
            AlertDialog(
                onDismissRequest = { LobbyGate.markPrompted(); showOnceNotice = false },
                title = { Text(stringResource(R.string.lobby_gate_enabled)) },
                text = { Text(stringResource(R.string.lobby_gate_enabled_hint)) },
                confirmButton = {
                    TextButton(onClick = { LobbyGate.markPrompted(); showOnceNotice = false }) { Text(stringResource(R.string.lobby_gate_i_know)) }
                },
            )
        }
        return
    }

    Column(
        Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(48.dp))
        Text(stringResource(R.string.lobby_gate_title), style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(12.dp))
        Text(
            stringResource(R.string.lobby_gate_off_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(24.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = { showAgreement = true }) {
                Text(stringResource(R.string.lobby_gate_enable))
            }
            OutlinedButton(onClick = onStayOff) {
                Text(stringResource(R.string.lobby_gate_not_now))
            }
        }
    }

    viewer?.let { (title, content) ->
        TextViewer(title = title, content = content, onBack = { viewer = null })
        return
    }

    if (showAgreement) {
        LobbyAgreementDialog(
            onAgree = {
                LobbyGate.agree()
                showAgreement = false
                enabled = true
                showOnceNotice = !LobbyGate.promptedOnce()
            },
            onRefuse = {
                showAgreement = false
                onStayOff()
            },
            onOpenViewer = { viewer = "联机用户协议" to LobbyGate.AGREEMENT_TEXT },
        )
    }
}

/**
 * 《联机用户协议》对话框：三个操作——
 * 「拒绝」不同意并返回上一页（下次进入会再次弹出，直到同意为止）；
 * 「用户协议」在内置阅读器打开协议全文（返回后丝滑回到本弹窗）；
 * 「同意」即视为接受本协议并启用联机（不强制先阅读）。
 */
@Composable
fun LobbyAgreementDialog(
    onAgree: () -> Unit,
    onRefuse: () -> Unit,
    onOpenViewer: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onRefuse,
        title = { Text(stringResource(R.string.lobby_gate_agreement)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    LobbyGate.AGREEMENT_TEXT,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        confirmButton = {
            Button(onClick = onAgree) { Text(stringResource(R.string.lobby_gate_agree)) }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onRefuse) { Text(stringResource(R.string.lobby_gate_refuse)) }
                TextButton(onClick = onOpenViewer) { Text(stringResource(R.string.action_agreement)) }
            }
        },
        modifier = Modifier.fillMaxWidth(),
    )
}
