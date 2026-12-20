package com.torch.launcher.feature.lobby

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.torch.launcher.core.lobby.LinkMode
import com.torch.launcher.core.lobby.RoomCode

private val WoodDark = Color(0xFF5A3A16)
private val CardBg = Color(0xFFF3D9A4)

@Composable
fun RoomSessionScreen(vm: LobbyViewModel, ui: LobbyUiState, onLaunchGame: (String) -> Unit) {
    val session = ui.session ?: return
    BackHandler { vm.leave() }
    var showHostPanel by remember { mutableStateOf(false) }
    // 房间开局后局外聊天关闭：只读当前房间的 started，换房即恢复。
    val chatLocked = ui.detail?.started == true

    Box(Modifier.fillMaxSize().background(Color(0xFFE9C98A))) {
        Column(Modifier.fillMaxSize().padding(14.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("房间 ${RoomCode.display(session.code)}", color = WoodDark, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(8.dp))
                Text(session.title, color = WoodDark.copy(alpha = 0.8f), fontSize = 13.sp, maxLines = 1)
                Spacer(Modifier.weight(1f))
                StatusChip(
                    when (ui.linkMode) {
                        LinkMode.Connected -> "P2P 直连"
                        LinkMode.Relay -> "中继"
                        LinkMode.Connecting -> "连接中"
                        else -> "未连接"
                    },
                    when (ui.linkMode) {
                        LinkMode.Connected -> Color(0xFF2F7D2F)
                        LinkMode.Relay -> Color(0xFFB5742E)
                        LinkMode.Connecting -> Color(0xFF3F6FB5)
                        else -> Color(0xFF8A6A4A)
                    },
                )
                Spacer(Modifier.width(8.dp))
                if (session.isHost) {
                    WoodButton("房主面板", onClick = { showHostPanel = true })
                    Spacer(Modifier.width(8.dp))
                }
                WoodButton("离开", onClick = vm::leave)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                if (ui.linkMode == LinkMode.Relay) "当前网络无法直连，已自动切换为节点中继" else ui.linkMessage.ifBlank { "我的虚拟地址 ${session.virtualIp}" },
                color = WoodDark.copy(alpha = 0.75f),
                fontSize = 12.sp,
            )
            Spacer(Modifier.height(12.dp))

            SectionTitle("成员 ${ui.members.size}")
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (m in ui.members.take(6)) {
                    Box(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFFEFD08F))
                            .border(1.dp, Color(0xFFB58A4A), RoundedCornerShape(8.dp))
                            .padding(vertical = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            (m.nickname ?: "玩家") + if (m.ready) " ✓" else "",
                            color = if (m.ready) Color(0xFF2F7D2F) else WoodDark,
                            fontSize = 11.sp,
                            maxLines = 1,
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))

            SectionTitle("房间消息")
            Spacer(Modifier.height(6.dp))
            LazyColumn(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFFF7E4B5))
                    .border(1.dp, Color(0xFFB58A4A), RoundedCornerShape(10.dp))
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(ui.messages, key = { it.id }) { msg ->
                    val color = if (msg.kind == "system") Color(0xFF8A6A3A) else WoodDark
                    Text(
                        if (msg.kind == "system") "• ${msg.content}" else "${msg.nickname ?: "玩家"}：${msg.content}",
                        color = color,
                        fontSize = 13.sp,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = ui.chatInput,
                    onValueChange = vm::onChatInput,
                    enabled = !chatLocked,
                    modifier = Modifier.weight(1f),
                    placeholder = { Text(if (chatLocked) "游戏已开始，局外聊天已关闭" else "发消息…", fontSize = 13.sp) },
                    textStyle = TextStyle(color = WoodDark),
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Color(0xFFB5742E)),
                )
                Spacer(Modifier.width(8.dp))
                WoodButton("发送", onClick = { vm.sendChat(ui.chatInput) }, enabled = !chatLocked && ui.chatInput.isNotBlank())
            }
            Spacer(Modifier.height(10.dp))
            val started = ui.detail?.started == true
            val allReady = ui.members.isNotEmpty() && ui.members.all { it.ready }
            val meReady = ui.members.firstOrNull { it.virtual_ip == session.virtualIp }?.ready == true
            when {
                started -> {
                    // 已开局：任何人（含后加入者）点立即加入，QuickPlay 直连房主
                    WoodButton(
                        "进房",
                        onClick = vm::launchGame,
                        modifier = Modifier.fillMaxWidth(),
                        enabled = ui.linkMode == LinkMode.Connected || ui.linkMode == LinkMode.Relay,
                    )
                }
                session.isHost -> {
                    WoodButton(
                        "开局",
                        onClick = { vm.startGame(session.virtualIp, 25565) },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = allReady && (ui.linkMode == LinkMode.Connected || ui.linkMode == LinkMode.Relay),
                    )
                    Spacer(Modifier.height(6.dp))
                    WoodButton(
                        "开图",
                        onClick = vm::launchGame,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                else -> {
                    WoodButton(
                        if (meReady) "已准备" else "准备",
                        onClick = vm::markReady,
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !meReady,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                when {
                    started -> "房主已开局"
                    session.isHost -> if (allReady) "人可以开了" else "等人齐"
                    else -> "等房主开局"
                },
                color = WoodDark.copy(alpha = 0.7f),
                fontSize = 11.sp,
            )
            Spacer(Modifier.height(70.dp))
        }
    }

    if (showHostPanel) {
        HostPanel(vm = vm, ui = ui, onDismiss = { showHostPanel = false })
    }
}

@Composable
private fun HostPanel(vm: LobbyViewModel, ui: LobbyUiState, onDismiss: () -> Unit) {
    var target by remember { mutableStateOf("") }
    var showEdit by remember { mutableStateOf(false) }
    var editTitle by remember { mutableStateOf(ui.detail?.title ?: ui.session?.title ?: "") }
    var editPublic by remember { mutableStateOf(ui.detail?.public ?: true) }
    var editPassword by remember { mutableStateOf("") }
    var editMax by remember { mutableStateOf((ui.detail?.max_players ?: 32).toString()) }
    val minPassword = ui.config?.min_password ?: 5
    // 从公开转私密时必须设新密码；原本已是私密房则留空表示沿用旧密码。
    val needNewPassword = !editPublic && ui.detail?.public == true
    val passwordOk = editPublic || !needNewPassword || editPassword.length >= minPassword
    val me = ui.session?.let { s -> ui.members.firstOrNull { it.virtual_ip == s.virtualIp } }?.client_id
    Box(Modifier.fillMaxSize().background(Color(0x88000000)).clickable(onClick = onDismiss)) {
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
                .background(CardBg)
                .clickable(enabled = false) {}
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
        ) {
        Text("房主面板", color = WoodDark, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        WoodButton(if (showEdit) "收起设置" else "改房设置", onClick = { showEdit = !showEdit })
        if (showEdit) {
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = editTitle,
                onValueChange = { editTitle = it.take(40) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("房间名", color = WoodDark) },
                textStyle = TextStyle(color = WoodDark),
                singleLine = true,
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WoodButton(if (editPublic) "公开房 ✓" else "公开房", onClick = { editPublic = true }, modifier = Modifier.weight(1f))
                WoodButton(if (editPublic) "私密房" else "私密房 ✓", onClick = { editPublic = false }, modifier = Modifier.weight(1f))
            }
            if (!editPublic) {
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = editPassword,
                    onValueChange = { editPassword = it.take(32) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(if (needNewPassword) "新密码（至少 $minPassword 位）" else "新密码（留空沿用旧密码）", color = WoodDark) },
                    isError = !passwordOk,
                    textStyle = TextStyle(color = WoodDark),
                    singleLine = true,
                )
            }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = editMax,
                onValueChange = { editMax = it.filter(Char::isDigit).take(2) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("人数上限", color = WoodDark) },
                textStyle = TextStyle(color = WoodDark),
                singleLine = true,
            )
            Spacer(Modifier.height(8.dp))
            WoodButton(
                "保存",
                enabled = editTitle.isNotBlank() && passwordOk,
                onClick = {
                    val max = editMax.toIntOrNull()?.coerceIn(2, 64)
                    vm.updateRoom(
                        title = editTitle.trim(),
                        public = editPublic,
                        password = if (!editPublic && editPassword.isNotBlank()) editPassword else null,
                        maxPlayers = max,
                    )
                    showEdit = false
                },
            )
            Spacer(Modifier.height(8.dp))
        }
        SectionTitle("本房间成员（点击单项封禁）")
        Spacer(Modifier.height(4.dp))
        for (m in ui.members) {
            if (m.client_id == me) continue
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { vm.banInRoom(m.client_id, m.nickname) }
                    .padding(vertical = 4.dp, horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(m.nickname ?: "玩家", color = WoodDark, fontSize = 14.sp, modifier = Modifier.weight(1f))
                Text("${m.virtual_ip ?: ""}", color = WoodDark.copy(alpha = 0.6f), fontSize = 11.sp)
                Spacer(Modifier.width(8.dp))
                Text("封禁", color = Color(0xFFB03030), fontSize = 12.sp)
            }
        }
        Spacer(Modifier.height(10.dp))
        SectionTitle("本房间已封禁")
        if (ui.roomBans.isEmpty()) Text("暂无", color = WoodDark.copy(alpha = 0.6f), fontSize = 12.sp)
        for (b in ui.roomBans) {
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(b.nickname ?: b.target_client_id.take(8), color = WoodDark, fontSize = 13.sp, modifier = Modifier.weight(1f))
                Text("解除", color = Color(0xFF2F6E2F), fontSize = 12.sp, modifier = Modifier.clickable { vm.unbanInRoom(b.target_client_id) })
            }
        }
        Spacer(Modifier.height(10.dp))
        SectionTitle("永久黑名单（所有房间生效，含离线）")
        OutlinedTextField(
            value = target,
            onValueChange = { target = it.take(64) },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("输入对方客户端 ID", fontSize = 12.sp) },
            textStyle = TextStyle(color = WoodDark),
            singleLine = true,
        )
        Spacer(Modifier.height(6.dp))
        WoodButton("加入黑名单", enabled = target.isNotBlank(), onClick = { vm.blacklist(target.trim(), null); target = "" })
        Spacer(Modifier.height(6.dp))
        if (ui.blacklist.isEmpty()) Text("黑名单为空", color = WoodDark.copy(alpha = 0.6f), fontSize = 12.sp)
        for (b in ui.blacklist) {
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(b.nickname ?: b.target_client_id.take(8), color = WoodDark, fontSize = 13.sp, modifier = Modifier.weight(1f))
                Text("移除", color = Color(0xFF2F6E2F), fontSize = 12.sp, modifier = Modifier.clickable { vm.unblacklist(b.target_client_id) })
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            WoodButton("关闭房间", modifier = Modifier.weight(1f), onClick = { vm.closeRoom(); onDismiss() })
            WoodButton("返回", modifier = Modifier.weight(1f), onClick = onDismiss)
        }
        Spacer(Modifier.height(24.dp))
        }
    }
}
