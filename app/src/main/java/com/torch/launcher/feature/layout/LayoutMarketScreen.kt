package com.torch.launcher.feature.layout

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.torch.launcher.R
import com.torch.launcher.core.AppGraph
import com.torch.launcher.input.store.LayoutMarket
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LayoutMarketUi(
    val loading: Boolean = false,
    val indexes: List<LayoutMarket.Index> = emptyList(),
    val categories: List<LayoutMarket.Category> = emptyList(),
    val category: Int = 0,
    val source: LayoutMarket.Source = LayoutMarket.Source.GitHub,
    val query: String = "",
    val busyId: String? = null,
    val message: String = "",
    val error: String? = null,
)

class LayoutMarketViewModel : ViewModel() {

    private val _state = MutableStateFlow(LayoutMarketUi())
    val state: StateFlow<LayoutMarketUi> = _state.asStateFlow()

    init { reload() }

    fun reload() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            val source = _state.value.source
            val cats = AppGraph.layoutMarket.categories(source)
            val list = AppGraph.layoutMarket.indexes(source)
            _state.update {
                it.copy(loading = false, categories = cats, indexes = list)
            }
        }
    }

    fun setSource(source: LayoutMarket.Source) {
        _state.update { it.copy(source = source) }
        reload()
    }

    fun setCategory(id: Int) = _state.update { it.copy(category = id) }

    fun setQuery(q: String) = _state.update { it.copy(query = q) }

    fun download(index: LayoutMarket.Index) {
        if (_state.value.busyId != null) return
        viewModelScope.launch {
            _state.update { it.copy(busyId = index.id, error = null, message = "读取版本") }
            val source = _state.value.source
            val version = AppGraph.layoutMarket.version(source, index.id)
            val code = version?.latest?.versionCode ?: run {
                _state.update { it.copy(busyId = null, error = "这个布局没有可用版本") }
                return@launch
            }

            _state.update { it.copy(message = "下载 ${version.latest?.versionName ?: code}") }
            val layout = AppGraph.layoutMarket.fetch(source, index.id, code, index.name)
            if (layout == null) {
                _state.update { it.copy(busyId = null, error = "布局文件读不出来") }
                return@launch
            }

            var name = index.name.ifBlank { index.id }
            var n = 2
            while (AppGraph.layouts.exists(name)) {
                name = "${index.name} ($n)"
                n++
            }
            val ok = AppGraph.layouts.save(name, layout)
            _state.update {
                it.copy(
                    busyId = null,
                    message = if (ok) "已安装 $name" else "",
                    error = if (ok) null else "写入失败",
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LayoutMarketScreen(
    showBack: Boolean = true,
    onBack: () -> Unit,
    vm: LayoutMarketViewModel = androidx.lifecycle.viewmodel.compose.viewModel(),
) {
    val s by vm.state.collectAsStateWithLifecycle()

    val shown = s.indexes.filter { idx ->
        (s.category == 0 || idx.categories.contains(s.category)) &&
            (s.query.isBlank() || idx.name.contains(s.query, true) || idx.introduction.contains(s.query, true))
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.layout_market_title)) },
                navigationIcon = {
                    if (showBack) {
                        IconButton(onClick = onBack) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                stringResource(R.string.action_back),
                            )
                        }
                    }
                },
                actions = {
                    TextButton(onClick = { vm.setSource(
                        if (s.source == LayoutMarket.Source.GitHub) LayoutMarket.Source.Mirror
                        else LayoutMarket.Source.GitHub
                    ) }) {
                        Text(
                            if (s.source == LayoutMarket.Source.GitHub) {
                                stringResource(R.string.lmarket_src_github)
                            } else {
                                stringResource(R.string.lmarket_src_mirror)
                            }
                        )
                    }
                },
            )
        },
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            if (s.categories.isNotEmpty()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item {
                        FilterChip(
                            selected = s.category == 0,
                            onClick = { vm.setCategory(0) },
                            label = { Text(stringResource(R.string.layout_all)) },
                        )
                    }
                    items(s.categories) { c ->
                        FilterChip(
                            selected = s.category == c.id,
                            onClick = { vm.setCategory(c.id) },
                            label = { Text(c.text("zh")) },
                        )
                    }
                }
            }

            when {
                s.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                shown.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        s.error ?: stringResource(R.string.layout_empty),
                        color = MaterialTheme.colorScheme.outline,
                        fontSize = 13.sp,
                    )
                }
                else -> LazyColumn(Modifier.fillMaxSize()) {
                    items(shown, key = { it.id }) { idx ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable(enabled = s.busyId == null) { vm.download(idx) }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    idx.name,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (idx.introduction.isNotBlank()) {
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        idx.introduction,
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.outline,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            if (s.busyId == idx.id) {
                                CircularProgressIndicator(Modifier.width(18.dp).height(18.dp), strokeWidth = 2.dp)
                            }
                        }
                    }
                    item { Spacer(Modifier.height(24.dp)) }
                }
            }

            if (s.message.isNotBlank() || s.error != null) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Text(s.error ?: s.message, fontSize = 12.sp)
                }
            }
        }
    }
}
