package com.torch.launcher.feature.discover

import com.torch.launcher.R
import androidx.compose.ui.res.stringResource
import android.app.Application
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.torch.launcher.core.AppGraph
import com.torch.launcher.core.content.ContentRepository
import com.torch.launcher.core.network.ContentMirror
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ContentUi(
    val type: ContentMirror.ContentType = ContentMirror.ContentType.MOD,
    val query: String = "",
    val loading: Boolean = false,
    val items: List<ContentRepository.ContentItem> = emptyList(),
    val error: String? = null,
    val selected: ContentRepository.ContentItem? = null,
    val versions: List<ContentRepository.DownloadableFile> = emptyList(),
    val loadingVersions: Boolean = false,
    val instanceName: String? = null,
    val instances: List<String> = emptyList(),
    val downloading: Boolean = false,
    val message: String? = null,
)

class ContentViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = AppGraph.content
    private val _state = MutableStateFlow(ContentUi())
    val state: StateFlow<ContentUi> = _state.asStateFlow()

    private var searchJob: Job? = null

    init {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val names = AppGraph.instances.list().map { it.name }
            _state.update { it.copy(instances = names) }
        }
    }

    fun setType(type: ContentMirror.ContentType) {
        if (_state.value.type == type && _state.value.items.isNotEmpty()) return
        _state.update { it.copy(type = type, selected = null, items = emptyList(), error = null, query = "") }
        // 打开分类就自动加载该分类的热门榜，不用手动搜
        load("", index = "downloads")
    }

    fun setQuery(q: String) {
        _state.update { it.copy(query = q) }
    }

    /** 搜索；query 为空时退化为热门榜。 */
    fun search(query: String) {
        load(query, index = "downloads")
    }

    private fun load(query: String, index: String) {
        searchJob?.cancel()
        searchJob = viewModelScopeSafe {
            _state.update { it.copy(loading = true, error = null, selected = null) }
            try {
                val type = _state.value.type
                val result = repo.search(query.trim(), type, limit = 30, index = index)
                _state.update { it.copy(loading = false, items = result) }
            } catch (t: Throwable) {
                _state.update { it.copy(loading = false, error = t.message ?: "加载失败") }
            }
        }
    }

    fun open(item: ContentRepository.ContentItem) {
        _state.update { it.copy(selected = item, loadingVersions = true, versions = emptyList()) }
        viewModelScopeSafe {
            try {
                val versions = repo.versions(item.projectId)
                _state.update { it.copy(loadingVersions = false, versions = versions.take(20)) }
            } catch (t: Throwable) {
                _state.update { it.copy(loadingVersions = false, error = t.message ?: "获取版本失败") }
            }
        }
    }

    fun closeDetail() = _state.update { it.copy(selected = null, versions = emptyList()) }

    fun selectInstance(name: String) = _state.update { it.copy(instanceName = name) }

    fun download(file: ContentRepository.DownloadableFile) {
        val instance = _state.value.instanceName
        if (instance.isNullOrBlank()) {
            _state.update { it.copy(message = "请先选择一个游戏实例") }
            return
        }
        viewModelScopeSafe {
            _state.update { it.copy(downloading = true, message = "下载中…") }
            try {
                val type = _state.value.type
                val dest = repo.download(instance, type, file)
                _state.update { it.copy(downloading = false, message = "已下载到 ${dest.name}") }
            } catch (t: Throwable) {
                _state.update { it.copy(downloading = false, message = "下载失败：${t.message}") }
            }
        }
    }

    fun clearMessage() = _state.update { it.copy(message = null) }

    /** 简化：用 viewModelScope（AndroidViewModel 自带）。 */
    private fun viewModelScopeSafe(block: suspend kotlinx.coroutines.CoroutineScope.() -> Unit): Job =
        viewModelScope.launch(block = block)
}

/** 内容浏览页（模组 / 光影 / 资源包 / 整合包）。 */
@Composable
fun ContentBrowser(
    type: ContentMirror.ContentType,
    onBack: () -> Unit,
    vm: ContentViewModel = viewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    androidx.compose.runtime.LaunchedEffect(type) { vm.setType(type) }

    if (state.selected != null) {
        DetailView(state = state, vm = vm)
    } else {
        ListView(state = state, vm = vm, onBack = onBack)
    }
}

@Composable
private fun ListView(state: ContentUi, vm: ContentViewModel, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("下载${state.type.label}", fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onBack) { Text(stringResource(R.string.action_back)) }
        }
        OutlinedTextField(
            value = state.query,
            onValueChange = vm::setQuery,
            placeholder = { Text("搜索${state.type.label}…", fontSize = 14.sp) },
            leadingIcon = { androidx.compose.material3.Icon(Icons.Filled.Search, null, Modifier.size(18.dp)) },
            singleLine = true,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth(),
            trailingIcon = {
                TextButton(onClick = { vm.search(state.query) }) { Text(stringResource(R.string.content_search)) }
            },
        )
        if (state.query.isBlank()) {
            Text(stringResource(R.string.content_hot), fontSize = 12.sp, color = MaterialTheme.colorScheme.outline)
        }
        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
        when {
            state.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(26.dp), strokeWidth = 2.dp)
            }
            state.items.isEmpty() && state.query.isNotBlank() && state.error == null ->
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        stringResource(R.string.content_empty),
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.outline,
                    )
                }
            else -> LazyColumn(
                Modifier.fillMaxSize().padding(top = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(state.items, key = { it.projectId }) { item ->
                    Card(
                        Modifier.fillMaxWidth().clickable { vm.open(item) },
                        colors = CardDefaults.cardColors(),
                    ) {
                        Column(Modifier.padding(12.dp)) {
                            Text(item.title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                item.description,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.outline,
                                maxLines = 2,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "作者 ${item.author} · 下载 ${formatCount(item.downloads)}",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.outline,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailView(state: ContentUi, vm: ContentViewModel) {
    val item = state.selected ?: return
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(item.title, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            TextButton(onClick = vm::closeDetail) { Text(stringResource(R.string.action_back)) }
        }
        Text(item.description, fontSize = 12.sp, color = MaterialTheme.colorScheme.outline)
        Spacer(Modifier.height(8.dp))

        Text(stringResource(R.string.content_pick_instance_colon), fontSize = 12.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            state.instances.forEach { name ->
                FilterChip(
                    selected = state.instanceName == name,
                    onClick = { vm.selectInstance(name) },
                    label = { Text(name, fontSize = 11.sp) },
                )
            }
        }
        Spacer(Modifier.height(8.dp))

        state.message?.let {
            Text(it, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
            TextButton(onClick = vm::clearMessage) { Text(stringResource(R.string.content_got_it)) }
        }

        when {
            state.loadingVersions -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(26.dp), strokeWidth = 2.dp)
            }
            else -> LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(state.versions, key = { it.versionNumber + it.fileName }) { f ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(10.dp)) {
                            Text(
                                "${f.versionNumber}  ${f.loaders.joinToString("/")}",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                "适配 ${f.gameVersions.take(4).joinToString(", ")}",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.outline,
                            )
                            Spacer(Modifier.height(6.dp))
                            Button(onClick = { vm.download(f) }, enabled = !state.downloading) {
                                Text(if (state.downloading) stringResource(R.string.content_downloading) else stringResource(R.string.content_download))
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatCount(n: Long): String = when {
    n >= 1_000_000 -> "${n / 1_000_000}M"
    n >= 1_000 -> "${n / 1_000}K"
    else -> n.toString()
}
