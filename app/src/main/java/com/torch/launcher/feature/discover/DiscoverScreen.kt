package com.torch.launcher.feature.discover

import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.torch.launcher.R
import com.torch.launcher.core.network.ContentMirror
import com.torch.launcher.core.version.VersionEntry

@Composable
fun DiscoverScreen(
    onBack: () -> Unit,
    onCreated: () -> Unit,
    showBack: Boolean = true,
    vm: DiscoverViewModel = viewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()

    LaunchedEffect(state.createdInstance) {
        if (state.createdInstance != null) onCreated()
    }

    // 统一下载页的分类标签：null = 游戏版本（原逻辑），其余 = 内容下载
    var contentType by remember { mutableStateOf<ContentMirror.ContentType?>(null) }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            FilterChip(
                selected = contentType == null,
                onClick = { contentType = null },
                label = { Text(stringResource(R.string.game_version), fontSize = 12.sp) },
            )
            ContentMirror.ContentType.entries.forEach { t ->
                FilterChip(
                    selected = contentType == t,
                    onClick = { contentType = t },
                    label = { Text(t.label, fontSize = 12.sp) },
                )
            }
        }

        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (contentType == null) {
                val selected = state.selected
                if (selected == null) {
                    VersionList(
                        state = state,
                        onBack = onBack,
                        onQuery = vm::setQuery,
                        onFilter = vm::setFilter,
                        onRefresh = { vm.refreshManifest(force = true) },
                        onPick = vm::select,
                        showBack = showBack,
                    )
                } else {
                    InstallPanel(
                        state = state,
                        entry = selected,
                        onBack = vm::clearSelection,
                        onLoader = vm::setLoader,
                        onLoaderVersion = vm::selectLoaderVersion,
                        onInstall = vm::install,
                        onCancel = vm::cancel,
                        onOptiFine = vm::toggleOptiFine,
                        onOptiFineVersion = vm::selectOptiFine,
                    )
                }
            } else {
                contentType?.let { ContentBrowser(type = it, onBack = onBack) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VersionList(
    state: DiscoverUi,
    onBack: () -> Unit,
    onQuery: (String) -> Unit,
    onFilter: (DiscoverUi.Filter) -> Unit,
    onRefresh: () -> Unit,
    onPick: (String) -> Unit,
    showBack: Boolean,
) {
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
                stringResource(R.string.discover_title),
                fontSize = 19.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onRefresh) {
                Icon(Icons.Filled.Refresh, stringResource(R.string.discover_refresh), Modifier.size(20.dp))
            }
        }
            OutlinedTextField(
                value = state.query,
                onValueChange = onQuery,
                placeholder = { Text(stringResource(R.string.discover_search), fontSize = 14.sp) },
                leadingIcon = { Icon(Icons.Filled.Search, null, Modifier.size(18.dp)) },
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
            )

            Row(
                Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                DiscoverUi.Filter.entries.forEach { f ->
                    FilterChip(
                        selected = state.filter == f,
                        onClick = { onFilter(f) },
                        label = { Text(f.label, fontSize = 12.sp) },
                    )
                }
            }

            when {
                state.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(Modifier.size(26.dp), strokeWidth = 2.dp)
                }

                state.error != null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(state.error, fontSize = 13.sp, color = MaterialTheme.colorScheme.error)
                        Spacer(Modifier.height(10.dp))
                        TextButton(onClick = onRefresh) { Text(stringResource(R.string.discover_retry)) }
                    }
                }

                state.visible.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        stringResource(R.string.discover_no_match),
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.outline,
                    )
                }

                else -> LazyColumn(
                    Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(state.visible, key = { it.id }) { v ->
                        VersionRow(
                            entry = v,
                            installed = v.id in state.installedIds,
                            onClick = { onPick(v.id) },
                        )
                    }
                }
            }
    }
}

@Composable
private fun VersionRow(entry: VersionEntry, installed: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    entry.id,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(typeLabel(entry.type), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (installed) {
                Text(
                    stringResource(R.string.discover_installed),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.width(8.dp))
            }
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                null,
                Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.outline,
            )
        }
    }
}

