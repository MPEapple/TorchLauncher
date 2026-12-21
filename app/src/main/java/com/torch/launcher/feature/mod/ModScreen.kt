package com.torch.launcher.feature.mod

import android.app.Application
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.torch.launcher.R
import com.torch.launcher.core.AppGraph
import com.torch.launcher.core.mod.ModGraph
import com.torch.launcher.core.mod.ModMeta
import com.torch.launcher.core.mod.ModParser
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ModRow(
    val meta: ModMeta?,
    val file: File,
    val name: String,
    val sizeBytes: Long,
    val enabled: Boolean,
)

data class ModUi(
    val loading: Boolean = true,
    val rows: List<ModRow> = emptyList(),
    val issues: List<ModGraph.Issue> = emptyList(),
    val query: String = "",
    val error: String? = null,
) {
    val visible: List<ModRow>
        get() {
            val q = query.trim()
            if (q.isEmpty()) return rows
            return rows.filter {
                it.name.contains(q, true) ||
                    (it.meta?.id?.contains(q, true) == true) ||
                    (it.meta?.display?.contains(q, true) == true)
            }
        }
}

class ModViewModel(app: Application, private val instanceId: String) : AndroidViewModel(app) {

    private val _state = MutableStateFlow(ModUi())
    val state: StateFlow<ModUi> = _state.asStateFlow()

    init { reload() }

    fun reload() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true) }
            val result = withContext(Dispatchers.IO) {
                val files = AppGraph.mods.list(instanceId)
                val rows = files.map { f ->
                    val meta = runCatching { ModParser.parse(if (f.enabled) f.file else f.file) }.getOrNull()
                    ModRow(meta, f.file, f.name, f.sizeBytes, f.enabled)
                }
                val metas = rows.mapNotNull { it.meta }
                val analysis = ModGraph.analyze(metas, clientSide = true)
                rows to analysis.issues
            }
            _state.update { it.copy(loading = false, rows = result.first, issues = result.second) }
        }
    }

    fun setQuery(q: String) = _state.update { it.copy(query = q) }

    fun toggle(row: ModRow) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                AppGraph.mods.setEnabled(row.file, !row.enabled)
            }
            reload()
        }
    }

    fun delete(row: ModRow) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { AppGraph.mods.delete(row.file) }
            reload()
        }
    }

    fun import(uri: Uri) {
        viewModelScope.launch {
            try {
                val ctx = getApplication<Application>()
                withContext(Dispatchers.IO) {
                    val name = queryDisplayName(ctx, uri) ?: "imported.jar"
                    ctx.contentResolver.openInputStream(uri)?.use { input ->
                        AppGraph.mods.import(instanceId, name, input)
                    }
                }
                reload()
            } catch (t: Throwable) {
                _state.update { it.copy(error = t.message) }
            }
        }
    }

    private fun queryDisplayName(ctx: android.content.Context, uri: Uri): String? {
        return runCatching {
            ctx.contentResolver.query(uri, null, null, null, null)?.use { c ->
                val idx = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && c.moveToFirst()) c.getString(idx) else null
            }
        }.getOrNull()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModScreen(
    instanceId: String,
    onBack: () -> Unit,
) {
    val ctx = LocalContext.current
    val vm: ModViewModel = viewModel(key = "mods-$instanceId") {
        ModViewModel(ctx.applicationContext as Application, instanceId)
    }
    val state by vm.state.collectAsStateWithLifecycle()
    val picker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let(vm::import) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.mod_title)) },
                navigationIcon = { TextButton(onClick = onBack) { Text(stringResource(R.string.action_back)) } },
                actions = {
                    IconButton(onClick = { picker.launch(arrayOf("application/java-archive", "application/zip", "*/*")) }) {
                        Icon(Icons.Filled.Add, stringResource(R.string.action_import))
                    }
                },
            )
        },
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            OutlinedTextField(
                value = state.query,
                onValueChange = vm::setQuery,
                placeholder = { Text(stringResource(R.string.mod_search)) },
                leadingIcon = { Icon(Icons.Filled.Search, null, Modifier.size(18.dp)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
            )

            if (state.issues.isNotEmpty()) {
                IssueBanner(state.issues)
            }

            if (state.loading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 2.dp)
                }
            } else if (state.visible.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.mod_empty), color = MaterialTheme.colorScheme.outline)
                }
            } else {
                LazyColumn(Modifier.fillMaxSize()) {
                    items(state.visible, key = { it.file.absolutePath }) { row ->
                        ModItem(row, onToggle = { vm.toggle(row) }, onDelete = { vm.delete(row) })
                    }
                }
            }
        }
    }
}

@Composable
private fun IssueBanner(issues: List<ModGraph.Issue>) {
    val blocking = issues.count {
        it.kind == ModGraph.Issue.Kind.MissingDependency ||
            it.kind == ModGraph.Issue.Kind.DuplicateId ||
            it.kind == ModGraph.Issue.Kind.CircularDependency
    }
    var expanded by remember { mutableStateOf(blocking > 0) }

    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(
                if (blocking > 0) MaterialTheme.colorScheme.errorContainer
                else MaterialTheme.colorScheme.surfaceVariant
            )
            .clickable { expanded = !expanded }
            .padding(12.dp)
    ) {
        Text(
            if (blocking > 0) "$blocking 个会导致启动失败的问题" else "${issues.size} 条提示",
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = if (blocking > 0) MaterialTheme.colorScheme.onErrorContainer
            else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (expanded) {
            Spacer(Modifier.height(6.dp))
            issues.take(12).forEach { issue ->
                Text(
                    "· ${issue.modName}：${issue.detail}",
                    fontSize = 12.sp,
                    color = if (blocking > 0) MaterialTheme.colorScheme.onErrorContainer
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun ModItem(row: ModRow, onToggle: () -> Unit, onDelete: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                row.meta?.display ?: row.name.removeSuffix(".jar"),
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = if (row.enabled) MaterialTheme.colorScheme.onSurface
                else MaterialTheme.colorScheme.outline,
            )
            Row {
                Text(
                    row.meta?.id ?: "—",
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.outline,
                )
                if (row.meta != null) {
                    Text(
                        "  ${row.meta.version}",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.outline,
                    )
                }
                Text(
                    "  ${formatSize(row.sizeBytes)}",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.outline,
                )
            }
        }
        Switch(checked = row.enabled, onCheckedChange = { onToggle() }, modifier = Modifier.size(44.dp))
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
