package com.torch.launcher.feature.lobby

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.torch.launcher.R
import com.torch.launcher.core.protocol.ServerPing
import com.torch.launcher.core.server.ServerList
import com.torch.launcher.feature.server.ServerUi
import com.torch.launcher.feature.server.ServerViewModel
import com.torch.launcher.ui.theme.TorchPalette

private val Cream = TorchPalette.Paper
private val Wood = TorchPalette.WoodEdge
private val Green = TorchPalette.Grass
private val CardGold = Color(0xFFE7D2A6)

@Composable
fun LobbyScreen(
    showBack: Boolean = false,
    onBack: () -> Unit = {},
    scanSignal: Int = 0,
    vm: ServerViewModel = viewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    var adding by remember { mutableStateOf(false) }

    LaunchedEffect(scanSignal) { if (scanSignal > 0) vm.scanLan() }

    Column(Modifier.fillMaxSize().background(Cream)) {

        Row(
            Modifier.fillMaxWidth().background(Wood).padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.lobby_title), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TorchPalette.PaperLight,
                modifier = Modifier.weight(1f))
            IconButton(onClick = vm::scanLan, enabled = !state.scanningLan) {
                Icon(Icons.Filled.Refresh, stringResource(R.string.lobby_scan), tint = TorchPalette.PaperLight)
            }
            IconButton(onClick = { adding = true }) {
                Icon(Icons.Filled.Add, stringResource(R.string.lobby_add_room), tint = TorchPalette.PaperLight)
            }
        }

        LazyColumn(
            Modifier.fillMaxSize().padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.lobby_my_rooms, state.entries.size),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = Wood,
                )
                Spacer(Modifier.height(2.dp))
            }

            if (state.entries.isEmpty()) {
                item {
                    Box(
                        Modifier.fillMaxWidth().height(160.dp).clip(RoundedCornerShape(12.dp))
                            .background(TorchPalette.PaperShade).border(2.dp, TorchPalette.WoodMid, RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(stringResource(R.string.lobby_empty_rooms), fontSize = 13.sp,
                            color = Color(0xFF8A7A62), textAlign = TextAlign.Center)
                    }
                }
            } else {
                items(state.entries, key = { it.id }) { entry ->
                    RoomCard(
                        entry = entry,
                        status = state.status[entry.id],
                        onFavorite = { vm.toggleFavorite(entry) },
                    )
                }
            }

            if (state.lan.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        stringResource(R.string.lobby_nearby_lan, state.lan.size),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = Wood,
                    )
                }
                items(state.lan) { w ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                            .background(CardGold).border(1.dp, TorchPalette.WoodMid, RoundedCornerShape(8.dp))
                            .clickable { vm.addLan(w) }.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Image(
                            painter = androidx.compose.ui.res.painterResource(R.drawable.ic_radar),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(w.motd, Modifier.weight(1f), fontSize = 13.sp, color = Wood,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            stringResource(R.string.lobby_join),
                            fontSize = 12.sp,
                            color = Green,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    if (state.scanningLan) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = Green)
        }
    }

    if (adding) {
        AddRoomDialog(
            onDismiss = { adding = false },
            onAdd = { addr, name -> adding = false; vm.add(addr, name) },
        )
    }

    state.error?.let {
        AlertDialog(
            onDismissRequest = vm::clearError,
            title = { Text(stringResource(R.string.lobby_tip)) },
            text = { Text(it) },
            confirmButton = { TextButton(onClick = vm::clearError) { Text(stringResource(R.string.lobby_ok)) } },
        )
    }
}

@Composable
private fun RoomCard(entry: ServerList.Entry, status: ServerPing.Status?, onFavorite: () -> Unit) {
    val online = status != null && status.error == null
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.97f else 1f, label = "roomScale")

    Box(
        Modifier
            .fillMaxWidth()
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(RoundedCornerShape(12.dp))
            .background(CardGold)
            .border(2.dp, Wood, RoundedCornerShape(12.dp)),
    ) {

        Image(
            painter = painterResource(R.drawable.bg_village),
            contentDescription = null,
            modifier = Modifier.fillMaxWidth().height(92.dp),
            contentScale = ContentScale.Crop,
        )
        Box(
            Modifier.fillMaxWidth().height(92.dp)
                .background(androidx.compose.ui.graphics.Brush.verticalGradient(
                    listOf(Color(0x00000000), Color(0xAA000000))
                ))
        )
        Row(
            Modifier.fillMaxWidth().height(92.dp).padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (entry.favorite) {
                        Text("⭐ ", fontSize = 13.sp)
                    }
                    Text(entry.name, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    when {
                        status == null -> stringResource(R.string.lobby_detect_status)
                        !online -> stringResource(R.string.lobby_offline)
                        else -> stringResource(
                            R.string.lobby_status_detail,
                            status.versionName,
                            status.online,
                            status.max,
                            status.latencyMs,
                        )
                    },
                    fontSize = 12.sp,
                    color = Color(0xFFF0E0B8),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(
                Modifier.clip(RoundedCornerShape(5.dp)).background(Green)
                    .border(1.dp, Color(0xFF3F7A2A), RoundedCornerShape(5.dp))
                    .clickable(interactionSource = interaction, indication = null) { onFavorite() }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
            ) {
                Text(stringResource(if (entry.favorite) R.string.lobby_favorited else R.string.lobby_favorite), fontSize = 12.sp,
                    fontWeight = FontWeight.Bold, color = Color.White)
            }
        }
    }
}

@Composable
private fun AddRoomDialog(onDismiss: () -> Unit, onAdd: (String, String) -> Unit) {
    var addr by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.lobby_add_room)) },
        text = {
            Column {
                OutlinedTextField(addr, { addr = it }, label = { Text(stringResource(R.string.lobby_addr)) },
                    placeholder = { Text("play.example.com:25565") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.lobby_room_name_optional)) },
                    singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = { TextButton(enabled = addr.isNotBlank(), onClick = { onAdd(addr, name) }) { Text(stringResource(R.string.lobby_add)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.lobby_cancel)) } },
    )
}
