package com.torch.launcher.feature.lobby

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.torch.launcher.R
import com.torch.launcher.core.lobby.PublicRoom
import com.torch.launcher.core.lobby.RoomCode
import com.torch.launcher.ui.theme.TorchPalette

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
                Text(
                    stringResource(R.string.hall_title),
                    color = WoodDark,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.weight(1f))
                StatusChip(
                    when {
                        ui.config == null -> stringResource(R.string.hall_connecting)
                        else -> stringResource(R.string.hall_connected)
                    },
                    if (ui.config == null) TorchPalette.WoodWarm else Color(0xFF3F8E3F),
                )
                Spacer(Modifier.width(8.dp))
                WoodButton(stringResource(R.string.hall_create_room), onClick = { showCreate = true })
            }
            Spacer(Modifier.height(6.dp))
            Text(ui.natHint, color = WoodDark.copy(alpha = 0.7f), fontSize = 12.sp)
            Spacer(Modifier.height(10.dp))

            SectionTitle(stringResource(R.string.hall_code_section))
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
                    placeholder = { Text(stringResource(R.string.hall_password_at_least, 5), fontSize = 13.sp) },
                    textStyle = androidx.compose.ui.text.TextStyle(color = WoodDark),
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = TorchPalette.WoodWarm,
                        unfocusedBorderColor = TorchPalette.WoodDark,
                    ),
                )
                Spacer(Modifier.width(8.dp))
                WoodButton(
                    stringResource(R.string.hall_enter),
                    onClick = vm::joinByCode,
                    enabled = RoomCode.isValid(ui.codeInput) && !ui.joining,
                )
            }
            if (ui.joining) {
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.width(16.dp).height(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.hall_applying), color = WoodDark, fontSize = 13.sp)
                }
            }
            ui.error?.let {
                Spacer(Modifier.height(6.dp))
                Text(
                    it,
                    color = Color(0xFFB03030),
                    fontSize = 13.sp,
                    modifier = Modifier.clickable { vm.dismissError() },
                )
            }
            Spacer(Modifier.height(12.dp))
            SectionTitle(stringResource(R.string.hall_public_section))
            Spacer(Modifier.height(6.dp))
            if (ui.refreshing && ui.rooms.isEmpty()) {
                Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(strokeWidth = 3.dp)
                }
            } else if (ui.rooms.isEmpty()) {
                Text(stringResource(R.string.hall_public_empty), color = WoodDark.copy(alpha = 0.7f), fontSize = 13.sp)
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
            Text(
                room.title,
                color = WoodDark,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                stringResource(
                    R.string.hall_room_meta,
                    RoomCode.display(room.code),
                    room.host_name ?: stringResource(R.string.hall_unknown_host),
                    room.game_version ?: stringResource(R.string.hall_java_edition),
                ),
                color = WoodDark.copy(alpha = 0.7f),
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                "${room.players}/${room.max_players}",
                color = WoodDark,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(stringResource(R.string.hall_join), color = Color(0xFF2F6E2F), fontSize = 12.sp)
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
        title = { Text(stringResource(R.string.hall_dialog_create), color = WoodDark) },
        text = {
            Column {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(40) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.hall_room_name_optional), color = WoodDark) },
                    singleLine = true,
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WoodButton(
                        stringResource(if (public) R.string.hall_public_on else R.string.hall_public_off),
                        onClick = { public = true },
                        modifier = Modifier.weight(1f),
                    )
                    WoodButton(
                        stringResource(if (public) R.string.hall_private_off else R.string.hall_private_on),
                        onClick = { public = false },
                        modifier = Modifier.weight(1f),
                    )
                }
                if (!public) {
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it.take(32) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.hall_password_hint, minPassword), color = WoodDark) },
                        isError = !pwdOk,
                        singleLine = true,
                    )
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = maxPlayers,
                    onValueChange = { maxPlayers = it.filter(Char::isDigit).take(2) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.hall_max_players), color = WoodDark) },
                    singleLine = true,
                )
            }
        },
        confirmButton = {
            WoodButton(
                if (creating) stringResource(R.string.hall_creating) else stringResource(R.string.hall_create),
                enabled = !creating && pwdOk,
                onClick = { onCreate(title, public, password, maxPlayers.toIntOrNull()?.coerceIn(2, 32) ?: 8) },
            )
        },
        dismissButton = { WoodButton(stringResource(R.string.hall_cancel), onClick = onDismiss) },
    )
}

@Composable
fun AgreementSheet(version: String, onAccept: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardBg,
        title = { Text(stringResource(R.string.hall_eula_title, version), color = WoodDark) },
        text = {
            Text(
                stringResource(R.string.hall_eula_body),
                color = WoodDark,
                fontSize = 13.sp,
            )
        },
        confirmButton = { WoodButton(stringResource(R.string.hall_eula_accept), onClick = onAccept) },
        dismissButton = { WoodButton(stringResource(R.string.hall_eula_later), onClick = onDismiss) },
    )
}
