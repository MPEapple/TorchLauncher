package com.torch.launcher.feature.server

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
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
