package com.torch.launcher.feature.lobby

import com.torch.launcher.ui.theme.TorchPalette

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.torch.launcher.R
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.torch.launcher.core.lobby.PublicRoom
import com.torch.launcher.core.lobby.RoomCode

private val WoodDark = TorchPalette.Wood
private val WoodLight = TorchPalette.PaperLight
private val CardBg = TorchPalette.TabPaper

@Composable
fun LobbyHallScreen(
    onLaunchGame: (hostIp: String) -> Unit,
    showBack: Boolean = false,
    onBack: () -> Unit = {},
    vm: LobbyViewModel = viewModel(),
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    var showCreate by remember { mutableStateOf(false) }
    var showPrivate by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { vm.startDiscovery() }
    BackHandler(enabled = showBack && ui.session == null) { onBack() }

    LaunchedEffect(Unit) {
        vm.events.collect { ev ->
            when (ev) {
                is LobbyEvent.LaunchGame -> onLaunchGame(ev.hostIp)
                is LobbyEvent.Toast -> Unit
            }
        }
    }

    val session = ui.session
    if (session != null) {
        RoomSessionScreen(vm = vm, ui = ui, onLaunchGame = onLaunchGame)
        return
    }

    Box(Modifier.fillMaxSize().background(Color(0xFFE9C98A))) {
        Column(Modifier.fillMaxSize().padding(horizontal = 14.dp)) {
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("联机大厅", color = WoodDark, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                StatusChip(
                    when {
                        ui.config == null -> "连接中"
                        else -> "已连接"
                    },
                    if (ui.config == null) TorchPalette.WoodWarm else Color(0xFF3F8E3F),
                )
                Spacer(Modifier.width(8.dp))
                WoodButton("创建房间", onClick = { showCreate = true })
            }
            Spacer(Modifier.height(6.dp))
            Text(ui.natHint, color = WoodDark.copy(alpha = 0.7f), fontSize = 12.sp)
            Spacer(Modifier.height(10.dp))

            SectionTitle("输入 4 位房间码进入私密房")
            Spacer(Modifier.height(6.dp))
            RoomCodeEntry(value = ui.codeInput, onValueChange = vm::onCodeInput, modifier = Modifier.fillMaxWidth())
            ui.codeHint?.let {
                Spacer(Modifier.height(4.dp))
                Text(it, color = Color(0xFF9A4B1E), fontSize = 12.sp)
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = ui.passwordInput,
                    onValueChange = vm::onPasswordInput,
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("私密房密码（至少 5 位）", fontSize = 13.sp) },
                    textStyle = androidx.compose.ui.text.TextStyle(color = WoodDark),
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = TorchPalette.WoodWarm,
                        unfocusedBorderColor = TorchPalette.WoodDark,
                    ),
                )
                Spacer(Modifier.width(8.dp))
                WoodButton("进入", onClick = vm::joinByCode, enabled = RoomCode.isValid(ui.codeInput) && !ui.joining)
            }
            if (ui.joining) {
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.width(16.dp).height(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("正在向服务器申请房间…", color = WoodDark, fontSize = 13.sp)
                }
            }
            ui.error?.let {
                Spacer(Modifier.height(6.dp))
                Text(it, color = Color(0xFFB03030), fontSize = 13.sp, modifier = Modifier.clickable { vm.dismissError() })
            }
            Spacer(Modifier.height(12.dp))
            SectionTitle("公开房间")
            Spacer(Modifier.height(6.dp))
            if (ui.refreshing && ui.rooms.isEmpty()) {
                Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(strokeWidth = 3.dp)
                }
            } else if (ui.rooms.isEmpty()) {
                Text("暂时没有公开房间，点击右上角创建一个吧", color = WoodDark.copy(alpha = 0.7f), fontSize = 13.sp)
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    items(ui.rooms, key = { it.code }) { room ->
                        PublicRoomCard(room = room, onClick = { vm.joinPublic(room) })
                    }
                    item { Spacer(Modifier.height(80.dp)) }
                }
            }
        }
    }

    if (showCreate) {
        CreateRoomSheet(
            minPassword = ui.config?.min_password ?: 5,
            creating = ui.creating,
            onDismiss = { showCreate = false },
            onCreate = { title, public, pwd, max -> vm.createRoom(title, public, pwd, max); showCreate = false },
        )
    }
    if (ui.showAgreement) {
        AgreementSheet(
            version = ui.agreement?.version ?: "1.0",
            onAccept = vm::acceptAgreement,
            onDismiss = vm::dismissAgreement,
        )
    }
}

@Composable
private fun PublicRoomCard(room: PublicRoom, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(CardBg)
            .border(2.dp, TorchPalette.WoodDark, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .width(44.dp)
                .height(44.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(TorchPalette.WoodWarm),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(R.drawable.ic_signal),
                contentDescription = null,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(room.title, color = WoodDark, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(2.dp))
            Text(
                "房号 ${RoomCode.display(room.code)} · 房主 ${room.host_name ?: "未知"} · ${room.game_version ?: "Java 版"}",
                color = WoodDark.copy(alpha = 0.7f),
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("${room.players}/${room.max_players}", color = WoodDark, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Text("加入", color = Color(0xFF2F6E2F), fontSize = 12.sp)
        }
    }
}

@Composable
private fun CreateRoomSheet(
    minPassword: Int,
    creating: Boolean,
    onDismiss: () -> Unit,
    onCreate: (String, Boolean, String, Int) -> Unit,
) {
    var title by remember { mutableStateOf("") }
    var public by remember { mutableStateOf(true) }
    var password by remember { mutableStateOf("") }
    var maxPlayers by remember { mutableStateOf("8") }
    val pwdOk = public || password.length >= minPassword
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardBg,
        title = { Text("创建房间", color = WoodDark) },
        text = {
            Column {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(40) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("房间名（可留空）", color = WoodDark) },
                    singleLine = true,
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WoodButton(if (public) "公开房 ✓" else "公开房", onClick = { public = true }, modifier = Modifier.weight(1f))
                    WoodButton(if (public) "私密房" else "私密房 ✓", onClick = { public = false }, modifier = Modifier.weight(1f))
                }
                if (!public) {
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it.take(32) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("密码（至少 $minPassword 位）", color = WoodDark) },
                        isError = !pwdOk,
                        singleLine = true,
                    )
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = maxPlayers,
                    onValueChange = { maxPlayers = it.filter(Char::isDigit).take(2) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("人数上限", color = WoodDark) },
                    singleLine = true,
                )
            }
        },
        confirmButton = {
            WoodButton(
                if (creating) "创建中…" else "创建",
                enabled = !creating && pwdOk,
                onClick = { onCreate(title, public, password, maxPlayers.toIntOrNull()?.coerceIn(2, 32) ?: 8) },
            )
        },
        dismissButton = { WoodButton("取消", onClick = onDismiss) },
    )
}

@Composable
fun AgreementSheet(version: String, onAccept: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardBg,
        title = { Text("联机大厅用户协议 v$version", color = WoodDark) },
        text = {
            Text(
                "使用联机大厅前请确认：\n\n" +
                    "1. 联机大厅仅提供房间号协调服务，游戏连接由 Terracotta（陶瓦）以独立进程建立，无需虚拟网卡或 VPN 授权；\n" +
                    "2. 服务器不存储、不转发任何游戏内容，房间信息在房主离线一段时间后自动清除；\n" +
                    "3. 请勿在房间内发布违法违规内容，房主可封禁或拉黑违规用户；\n" +
                    "4. 陶瓦的版权与许可信息见「设置 → 关于 → 开源许可」。\n\n" +
                    "点击“同意并继续”即表示你已阅读并同意本协议。",
                color = WoodDark,
                fontSize = 13.sp,
            )
        },
        confirmButton = { WoodButton("同意并继续", onClick = onAccept) },
        dismissButton = { WoodButton("暂不", onClick = onDismiss) },
    )
}
