package com.torch.launcher.feature.server

import android.app.Application
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.torch.launcher.R
import androidx.compose.ui.unit.sp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.torch.launcher.core.AppGraph
import com.torch.launcher.core.protocol.ServerPing
import com.torch.launcher.core.server.LanDiscovery
import com.torch.launcher.core.server.ServerList
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ServerUi(
    val entries: List<ServerList.Entry> = emptyList(),
    val status: Map<String, ServerPing.Status> = emptyMap(),
    val refreshing: Boolean = false,
    val scanningLan: Boolean = false,
    val lan: List<LanDiscovery.World> = emptyList(),
    val error: String? = null,
)

class ServerViewModel(app: Application) : AndroidViewModel(app) {

    private val _state = MutableStateFlow(ServerUi())
    val state: StateFlow<ServerUi> = _state.asStateFlow()

    init {
        reload()
        refresh()
    }

    fun reload() = _state.update { it.copy(entries = AppGraph.servers.sorted()) }

    fun refresh() {
        if (_state.value.refreshing) return
        viewModelScope.launch {
            _state.update { it.copy(refreshing = true) }
            val result = AppGraph.servers.refreshAll { live ->
                _state.update { it.copy(status = it.status + (live.entry.id to live.status)) }
            }
            _state.update {
                it.copy(refreshing = false, status = result.associate { r -> r.entry.id to r.status })
            }
        }
    }

    fun add(address: String, name: String) {
        val entry = AppGraph.servers.parseAddress(address, name)
        if (entry == null) {
            _state.update { it.copy(error = "地址格式不对，应为 域名 或 域名:端口") }
            return
        }
        AppGraph.servers.add(entry)
        reload()
        refresh()
    }

    fun remove(entry: ServerList.Entry) {
        AppGraph.servers.remove(entry.id)
        reload()
    }

    fun toggleFavorite(entry: ServerList.Entry) {
        AppGraph.servers.update(entry.copy(favorite = !entry.favorite))
        reload()
    }

    fun scanLan() {
        if (_state.value.scanningLan) return
        viewModelScope.launch {
            _state.update { it.copy(scanningLan = true, lan = emptyList()) }
            val found = LanDiscovery.discover()
            _state.update { it.copy(scanningLan = false, lan = found) }
        }
    }

    fun addLan(world: LanDiscovery.World) {
        AppGraph.servers.add(
            ServerList.Entry(name = world.motd, host = world.host, port = world.port)
        )
        reload()
        refresh()
    }

    fun clearError() = _state.update { it.copy(error = null) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServerScreen(onBack: () -> Unit, showBack: Boolean = true, scanSignal: Int = 0, vm: ServerViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    var adding by remember { mutableStateOf(false) }
    LaunchedEffect(scanSignal) { if (scanSignal > 0) vm.scanLan() }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(start = if (showBack) 4.dp else 20.dp, end = 8.dp, top = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showBack) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back))
                }
            }
            Text(
                stringResource(R.string.server_title),
                fontSize = 19.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = vm::scanLan, enabled = !state.scanningLan) {
                if (state.scanningLan) {
                    CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(6.dp))
                }
                Text(stringResource(R.string.server_scan), fontSize = 13.sp)
            }
            IconButton(onClick = vm::refresh, enabled = !state.refreshing) {
                Icon(Icons.Filled.Refresh, stringResource(R.string.server_refresh))
            }
            IconButton(onClick = { adding = true }) {
                Icon(Icons.Filled.Add, stringResource(R.string.server_add))
            }
        }
        Column(Modifier.fillMaxSize()) {
            if (state.lan.isNotEmpty()) {
                Text(
                    stringResource(R.string.server_lan_worlds),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.outline,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                )
                state.lan.take(4).forEach { w ->
                    Row(
                        Modifier.fillMaxWidth()
                            .clickable { vm.addLan(w) }
                            .padding(horizontal = 20.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(w.motd, Modifier.weight(1f), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(w.address, fontSize = 12.sp, fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.primary)
                    }
                }
                Spacer(Modifier.height(4.dp))
            }

            if (state.entries.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.server_empty), color = MaterialTheme.colorScheme.outline)
                }
            } else {
                LazyColumn(Modifier.fillMaxSize()) {
                    items(state.entries, key = { it.id }) { entry ->
                        ServerRow(
                            entry = entry,
                            status = state.status[entry.id],
                            onFavorite = { vm.toggleFavorite(entry) },
                            onDelete = { vm.remove(entry) },
                        )
                    }
                }
            }
        }
    }

    if (adding) {
        AddServerDialog(
            onDismiss = { adding = false },
            onAdd = { addr, name -> adding = false; vm.add(addr, name) },
        )
    }

    state.error?.let {
        AlertDialog(
            onDismissRequest = vm::clearError,
            title = { Text(stringResource(R.string.server_tip)) },
            text = { Text(it) },
            confirmButton = { TextButton(onClick = vm::clearError) { Text(stringResource(R.string.action_ok)) } },
        )
    }
}

@Composable
private fun ServerRow(
    entry: ServerList.Entry,
    status: ServerPing.Status?,
    onFavorite: () -> Unit,
    onDelete: () -> Unit,
) {
    val online = status != null && status.error == null
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(8.dp).clip(RoundedCornerShape(4.dp)).background(
                when {
                    status == null -> MaterialTheme.colorScheme.outlineVariant
                    online -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.error
                }
            )
        )
        Spacer(Modifier.width(12.dp))

        Column(Modifier.weight(1f)) {
            Text(entry.name, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                entry.address,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.outline,
            )
            when {
                status == null -> Unit
                status.error != null -> Text(
                    stringResource(R.string.server_offline_reason, status.error),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.error,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                else -> Text(
                    "${status.versionName} · ${status.online}/${status.max} · ${status.latencyMs}ms",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.outline,
                )
            }
        }

        IconButton(onClick = onFavorite) {
            Icon(
                if (entry.favorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                "收藏",
                Modifier.size(18.dp),
                tint = if (entry.favorite) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.outline,
            )
        }
        IconButton(onClick = onDelete) {
            Icon(Icons.Filled.Delete, "删除", Modifier.size(18.dp), tint = MaterialTheme.colorScheme.outline)
        }
    }
}

@Composable
private fun AddServerDialog(onDismiss: () -> Unit, onAdd: (String, String) -> Unit) {
    var addr by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.server_add)) },
        text = {
            Column {
                OutlinedTextField(
                    value = addr,
                    onValueChange = { addr = it },
                    label = { Text(stringResource(R.string.server_address)) },
                    placeholder = { Text("play.example.com:25565") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.server_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(enabled = addr.isNotBlank(), onClick = { onAdd(addr, name) }) { Text(stringResource(R.string.server_add_confirm)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
