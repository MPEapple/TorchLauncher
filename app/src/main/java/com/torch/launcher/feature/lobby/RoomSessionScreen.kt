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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.torch.launcher.R
import com.torch.launcher.core.lobby.LinkMode
import com.torch.launcher.core.lobby.RoomCode
import com.torch.launcher.ui.theme.TorchPalette

private val WoodDark = TorchPalette.Wood
private val CardBg = TorchPalette.TabPaper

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
                Text(
                    stringResource(R.string.room_title, RoomCode.display(session.code)),
                    color = WoodDark, fontSize = 20.sp, fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.width(8.dp))
                Text(session.title, color = WoodDark.copy(alpha = 0.8f), fontSize = 13.sp, maxLines = 1)
                Spacer(Modifier.weight(1f))
                StatusChip(
                    when (ui.linkMode) {
                        LinkMode.Connected -> stringResource(R.string.room_link_connected)
                        LinkMode.Connecting -> stringResource(R.string.room_link_connecting)
                        else -> stringResource(R.string.room_link_none)
                    },
                    when (ui.linkMode) {
                        LinkMode.Connected -> Color(0xFF2F7D2F)
                        LinkMode.Connecting -> Color(0xFF3F6FB5)
                        else -> Color(0xFF8A6A4A)
                    },
                )
                Spacer(Modifier.width(8.dp))
                if (session.isHost) {
                    WoodButton(stringResource(R.string.room_host_panel), onClick = { showHostPanel = true })
                    Spacer(Modifier.width(8.dp))
                }
                WoodButton(stringResource(R.string.room_leave), onClick = vm::leave)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                ui.linkMessage.ifBlank { stringResource(R.string.room_sub_link, RoomCode.display(session.code)) },
                color = WoodDark.copy(alpha = 0.75f),
                fontSize = 12.sp,
            )
            Spacer(Modifier.height(12.dp))

            SectionTitle(stringResource(R.string.room_members, ui.members.size))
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
                            if (m.ready) stringResource(R.string.room_ready_mark, m.nickname ?: stringResource(R.string.room_player))
                            else m.nickname ?: stringResource(R.string.room_player),
                            color = if (m.ready) Color(0xFF2F7D2F) else WoodDark,
                            fontSize = 11.sp,
                            maxLines = 1,
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))

            SectionTitle(stringResource(R.string.room_messages))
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
                        if (msg.kind == "system") stringResource(R.string.room_system_message, msg.content)
                        else stringResource(
                            R.string.room_chat_line,
                            msg.nickname ?: stringResource(R.string.room_player),
                            msg.content,
                        ),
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
                    placeholder = {
                        Text(
                            stringResource(if (chatLocked) R.string.room_chat_locked_hint else R.string.room_chat_hint),
                            fontSize = 13.sp,
                        )
                    },
                    textStyle = TextStyle(color = WoodDark),
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = TorchPalette.WoodWarm),
                )
                Spacer(Modifier.width(8.dp))
                WoodButton(
                    stringResource(R.string.room_send),
                    onClick = { vm.sendChat(ui.chatInput) },
                    enabled = !chatLocked && ui.chatInput.isNotBlank(),
                )
            }
            Spacer(Modifier.height(10.dp))
            val started = ui.detail?.started == true
            val allReady = ui.members.isNotEmpty() && ui.members.all { it.ready }
            val meReady = ui.members.firstOrNull { it.client_id == vm.clientId }?.ready == true
            when {
                started -> {
                    // 已开局：任何人（含后加入者）点立即加入，QuickPlay 直连房主
                    WoodButton(
                        stringResource(R.string.room_enter_game),
                        onClick = vm::launchGame,
                        modifier = Modifier.fillMaxWidth(),
                        enabled = ui.linkMode == LinkMode.Connected,
                    )
                }
                session.isHost -> {
                    WoodButton(
                        stringResource(R.string.room_start_game),
                        onClick = { vm.startGame(ui.detail?.host_ip.orEmpty(), 25565) },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = allReady && ui.linkMode == LinkMode.Connected,
                    )
                    Spacer(Modifier.height(6.dp))
                    WoodButton(
                        stringResource(R.string.room_open_map),
                        onClick = vm::launchGame,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                else -> {
                    WoodButton(
                        stringResource(if (meReady) R.string.room_ready_done else R.string.room_ready),
                        onClick = vm::markReady,
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !meReady,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                when {
                    started -> stringResource(R.string.room_status_started)
                    session.isHost -> stringResource(if (allReady) R.string.room_status_can_start else R.string.room_status_wait_all)
                    else -> stringResource(R.string.room_status_wait_host)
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
    val me = vm.clientId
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
        Text(stringResource(R.string.room_host_panel), color = WoodDark, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        WoodButton(
            stringResource(if (showEdit) R.string.room_collapse_settings else R.string.room_edit_settings),
            onClick = { showEdit = !showEdit },
        )
        if (showEdit) {
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = editTitle,
                onValueChange = { editTitle = it.take(40) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.room_name), color = WoodDark) },
                textStyle = TextStyle(color = WoodDark),
                singleLine = true,
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WoodButton(
                    stringResource(if (editPublic) R.string.room_public_on else R.string.room_public_off),
                    onClick = { editPublic = true },
                    modifier = Modifier.weight(1f),
                )
                WoodButton(
                    stringResource(if (editPublic) R.string.room_private_off else R.string.room_private_on),
                    onClick = { editPublic = false },
                    modifier = Modifier.weight(1f),
                )
            }
            if (!editPublic) {
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = editPassword,
                    onValueChange = { editPassword = it.take(32) },
                    modifier = Modifier.fillMaxWidth(),
                    label = {
                        Text(
                            stringResource(
                                if (needNewPassword) R.string.room_new_password_min else R.string.room_new_password_keep,
                                minPassword,
                            ),
                            color = WoodDark,
                        )
                    },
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
                label = { Text(stringResource(R.string.room_max_players), color = WoodDark) },
                textStyle = TextStyle(color = WoodDark),
                singleLine = true,
            )
            Spacer(Modifier.height(8.dp))
            WoodButton(
                stringResource(R.string.room_save),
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
        SectionTitle(stringResource(R.string.room_member_section))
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
                Text(
                    m.nickname ?: stringResource(R.string.room_player),
                    color = WoodDark,
                    fontSize = 14.sp,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    stringResource(if (m.ready) R.string.room_ready_done else R.string.room_not_ready),
                    color = WoodDark.copy(alpha = 0.6f),
                    fontSize = 11.sp,
                )
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.room_ban), color = Color(0xFFB03030), fontSize = 12.sp)
            }
        }
        Spacer(Modifier.height(10.dp))
        SectionTitle(stringResource(R.string.room_banned_section))
        if (ui.roomBans.isEmpty()) Text(stringResource(R.string.room_none), color = WoodDark.copy(alpha = 0.6f), fontSize = 12.sp)
        for (b in ui.roomBans) {
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    b.nickname ?: b.target_client_id.take(8),
                    color = WoodDark,
                    fontSize = 13.sp,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    stringResource(R.string.room_unban),
                    color = Color(0xFF2F6E2F),
                    fontSize = 12.sp,
                    modifier = Modifier.clickable { vm.unbanInRoom(b.target_client_id) },
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        SectionTitle(stringResource(R.string.room_blacklist_section))
        OutlinedTextField(
            value = target,
            onValueChange = { target = it.take(64) },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text(stringResource(R.string.room_blacklist_hint), fontSize = 12.sp) },
            textStyle = TextStyle(color = WoodDark),
            singleLine = true,
        )
        Spacer(Modifier.height(6.dp))
        WoodButton(
            stringResource(R.string.room_blacklist_add),
            enabled = target.isNotBlank(),
            onClick = { vm.blacklist(target.trim(), null); target = "" },
        )
        Spacer(Modifier.height(6.dp))
        if (ui.blacklist.isEmpty()) Text(stringResource(R.string.room_blacklist_empty), color = WoodDark.copy(alpha = 0.6f), fontSize = 12.sp)
        for (b in ui.blacklist) {
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    b.nickname ?: b.target_client_id.take(8),
                    color = WoodDark,
                    fontSize = 13.sp,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    stringResource(R.string.room_blacklist_remove),
                    color = Color(0xFF2F6E2F),
                    fontSize = 12.sp,
                    modifier = Modifier.clickable { vm.unblacklist(b.target_client_id) },
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            WoodButton(
                stringResource(R.string.room_close),
                modifier = Modifier.weight(1f),
                onClick = { vm.closeRoom(); onDismiss() },
            )
            WoodButton(stringResource(R.string.room_back), modifier = Modifier.weight(1f), onClick = onDismiss)
        }
        Spacer(Modifier.height(24.dp))
        }
    }
}
