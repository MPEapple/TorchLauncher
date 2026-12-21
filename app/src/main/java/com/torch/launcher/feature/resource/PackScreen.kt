package com.torch.launcher.feature.resource

import android.app.Application
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.torch.launcher.R
import com.torch.launcher.core.AppGraph
import com.torch.launcher.core.instance.Instance
import com.torch.launcher.core.resource.PackScanner
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class PackUi(
    val loading: Boolean = true,
    val packs: List<PackScanner.Pack> = emptyList(),
)

class PackViewModel(app: Application, private val instanceId: String) : AndroidViewModel(app) {

    private val _state = MutableStateFlow(PackUi())
    val state: StateFlow<PackUi> = _state.asStateFlow()

    init { reload() }

    fun reload() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true) }
            val list = withContext(Dispatchers.IO) {
                AppGraph.packs.scan(AppGraph.paths.instance(instanceId))
            }
            _state.update { it.copy(loading = false, packs = list) }
        }
    }

    fun delete(pack: PackScanner.Pack) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                runCatching { if (pack.file.isDirectory) pack.file.deleteRecursively() else pack.file.delete() }
            }
            reload()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PackScreen(instanceId: String, onBack: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val vm: PackViewModel = viewModel(key = "packs-$instanceId") {
        PackViewModel(ctx.applicationContext as Application, instanceId)
    }
    val state by vm.state.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.pack_title)) },
                navigationIcon = { TextButton(onClick = onBack) { Text(stringResource(R.string.action_back)) } },
            )
        },
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            if (state.loading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 2.dp)
                }
                return@Column
            }

            val resources = state.packs.filter { it.kind == PackScanner.Kind.Resource }
            val shaders = state.packs.filter { it.kind == PackScanner.Kind.Shader }

            if (resources.isEmpty() && shaders.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        stringResource(R.string.pack_empty),
                        color = MaterialTheme.colorScheme.outline,
                    )
                }
                return@Column
            }

            LazyColumn(Modifier.fillMaxSize()) {
                if (resources.isNotEmpty()) {
                    item { SectionTitle("资源包 ${resources.size}") }
                    items(resources, key = { it.file.absolutePath }) { p ->
                        PackRow(p) { vm.delete(p) }
                    }
                }
                if (shaders.isNotEmpty()) {
                    item { SectionTitle("光影 ${shaders.size}") }
                    items(shaders, key = { it.file.absolutePath }) { p ->
                        PackRow(p) { vm.delete(p) }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        fontSize = 12.sp,
        color = MaterialTheme.colorScheme.outline,
        modifier = Modifier.padding(start = 20.dp, top = 14.dp, bottom = 6.dp),
    )
}

@Composable
private fun PackRow(pack: PackScanner.Pack, onDelete: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(pack.name, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row {
                Text(formatSize(pack.size), fontSize = 11.sp, color = MaterialTheme.colorScheme.outline)
                if (pack.kind == PackScanner.Kind.Shader) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        stringResource(R.string.pack_shader),
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
        IconButton(onClick = onDelete) {
            Icon(
                Icons.Filled.Delete,
                stringResource(R.string.action_delete),
                Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.outline,
            )
        }
    }
}

private fun formatSize(bytes: Long): String = when {
    bytes >= 1048576 -> "%.1f MB".format(bytes / 1048576f)
    bytes >= 1024 -> "%.0f KB".format(bytes / 1024f)
    else -> "$bytes B"
}
