package com.torch.launcher.feature.discover

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Color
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
import com.torch.launcher.core.CoreMessages
import com.torch.launcher.core.network.ContentMirror
import com.torch.launcher.core.install.InstallProgress
import com.torch.launcher.core.install.InstallStage
import com.torch.launcher.core.install.loader.LoaderCatalog
import com.torch.launcher.core.instance.Instance
import com.torch.launcher.core.version.VersionEntry
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

data class DiscoverUi(
    val loading: Boolean = true,
    val all: List<VersionEntry> = emptyList(),
    val filter: Filter = Filter.Release,
    val query: String = "",
    val selectedId: String? = null,
    val loaderKind: LoaderCatalog.Kind = LoaderCatalog.Kind.Vanilla,
    val loaderVersions: List<LoaderCatalog.Entry> = emptyList(),
    val selectedLoader: String? = null,
    val loadingLoaders: Boolean = false,
    val installing: Boolean = false,
    val progress: InstallProgress? = null,
    val message: String = "",
    val error: String? = null,
    val installedIds: Set<String> = emptySet(),
    val optifine: Boolean = false,
    val optifineVersions: List<LoaderCatalog.Entry> = emptyList(),
    val selectedOptifine: String? = null,
    val loadingOptifine: Boolean = false,
    val createdInstance: String? = null,
) {
    enum class Filter(val label: String) { Release("正式版"), Snapshot("快照"), Old("旧版") }

    val visible: List<VersionEntry>
        get() {
            val q = query.trim()
            return all.filter { v ->
                (q.isEmpty() || v.id.contains(q, true)) && when (filter) {
                    Filter.Release -> v.type == "release"
                    Filter.Snapshot -> v.type == "snapshot"
                    Filter.Old -> v.type == "old_beta" || v.type == "old_alpha"
                }
            }
        }

    val selected: VersionEntry? get() = all.firstOrNull { it.id == selectedId }
}

class DiscoverViewModel(app: Application) : AndroidViewModel(app) {

    private val _state = MutableStateFlow(DiscoverUi())
    val state: StateFlow<DiscoverUi> = _state.asStateFlow()

    private var installJob: Job? = null

    init {
        refreshManifest()
        scanInstalled()
    }

    fun refreshManifest(force: Boolean = false) {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            try {
                val m = AppGraph.versions.manifest(force)
                _state.update {
                    it.copy(
                        loading = false,
                        all = m.versions,
                        selectedId = it.selectedId,
                    )
                }
            } catch (t: Throwable) {
                _state.update { it.copy(loading = false, error = t.message ?: "版本列表获取失败") }
            }
        }
    }

    fun scanInstalled() {
        viewModelScope.launch {
            val ids = runCatching { AppGraph.instances.list().map { it.versionId }.toSet() }
                .getOrDefault(emptySet())
            _state.update { it.copy(installedIds = ids) }
        }
    }

    fun setFilter(f: DiscoverUi.Filter) = _state.update { it.copy(filter = f) }
    fun setQuery(q: String) = _state.update { it.copy(query = q) }

    fun clearSelection() {
        _state.update {
            it.copy(
                selectedId = null,
                loaderKind = LoaderCatalog.Kind.Vanilla,
                loaderVersions = emptyList(),
                selectedLoader = null,
                optifine = false,
                optifineVersions = emptyList(),
                selectedOptifine = null,
                error = null,
                progress = null,
            )
        }
    }

    fun toggleOptiFine(on: Boolean) {
        val mc = _state.value.selectedId ?: return
        _state.update { it.copy(optifine = on, optifineVersions = emptyList(), selectedOptifine = null) }
        if (!on) return
        viewModelScope.launch {
            _state.update { it.copy(loadingOptifine = true) }
            val list = runCatching { AppGraph.loaderCatalog.list(LoaderCatalog.Kind.OptiFine, mc) }
                .getOrDefault(emptyList())
            _state.update {
                it.copy(
                    loadingOptifine = false,
                    optifineVersions = list,
                    selectedOptifine = list.firstOrNull()?.loaderVersion,
                )
            }
        }
    }

    fun selectOptiFine(v: String) = _state.update { it.copy(selectedOptifine = v) }

    fun select(id: String) {
        _state.update {
            it.copy(selectedId = id, loaderKind = LoaderCatalog.Kind.Vanilla,
                loaderVersions = emptyList(), selectedLoader = null,
                optifine = false, optifineVersions = emptyList(), selectedOptifine = null,
                error = null, progress = null, createdInstance = null)
        }
    }

    fun setLoader(kind: LoaderCatalog.Kind) {
        val mc = _state.value.selectedId ?: return
        _state.update { it.copy(loaderKind = kind, loaderVersions = emptyList(), selectedLoader = null) }
        if (kind == LoaderCatalog.Kind.Vanilla) return

        viewModelScope.launch {
            _state.update { it.copy(loadingLoaders = true) }
            val list = runCatching { AppGraph.loaderCatalog.list(kind, mc) }.getOrDefault(emptyList())
            _state.update {
                it.copy(
                    loadingLoaders = false,
                    loaderVersions = list,
                    selectedLoader = list.firstOrNull()?.loaderVersion,
                )
            }
        }
    }

    fun selectLoaderVersion(v: String) = _state.update { it.copy(selectedLoader = v) }

    fun cancel() {
        installJob?.cancel()
        installJob = null
        _state.update { it.copy(installing = false, message = "已取消") }
    }

    fun install() {
        val s = _state.value
        val mc = s.selected ?: return
        if (s.installing) return

        installJob = viewModelScope.launch {
            _state.update { it.copy(installing = true, error = null, message = "准备中") }
            try {

                val base = runCatching {
                    AppGraph.installer.install(mc.id, mc.id, mc.url) { p ->
                        _state.update { it.copy(progress = p, message = stageText(p)) }
                    }
                }.getOrElse { t ->
                    _state.update { it.copy(installing = false, error = t.message ?: "原版安装失败") }
                    return@launch
                }
                val finalVersionId = when (s.loaderKind) {
                    LoaderCatalog.Kind.Vanilla -> mc.id

                    LoaderCatalog.Kind.Fabric, LoaderCatalog.Kind.Quilt -> {
                        val lv = s.selectedLoader ?: run {
                            _state.update { it.copy(installing = false, error = "没有可用的加载器版本") }
                            return@launch
                        }
                        _state.update { it.copy(message = "安装 ${s.loaderKind.display} $lv") }
                        AppGraph.fabricInstaller.install(s.loaderKind, mc.id, lv) { msg ->
                            _state.update { it.copy(message = msg) }
                        }.versionId
                    }

                    LoaderCatalog.Kind.Forge, LoaderCatalog.Kind.NeoForge -> {
                        val lv = s.selectedLoader ?: run {
                            _state.update { it.copy(installing = false, error = "没有可用的加载器版本") }
                            return@launch
                        }
                        _state.update { it.copy(message = "下载 ${s.loaderKind.display} 安装器") }
                        val isNeo = s.loaderKind == LoaderCatalog.Kind.NeoForge
                        val url = if (isNeo) {
                            "https://maven.neoforged.net/releases/net/neoforged/neoforge/$lv/neoforge-$lv-installer.jar"
                        } else {
                            "https://maven.minecraftforge.net/net/minecraftforge/forge/${mc.id}-$lv/forge-${mc.id}-$lv-installer.jar"
                        }
                        val profilePath = if (isNeo) "META-INF/neoforge/install_profile.json" else "install_profile.json"
                        val versionId = if (isNeo) "neoforge-${mc.id}-$lv" else "forge-${mc.id}-$lv"
                        AppGraph.forgeInstaller.install(
                            kind = s.loaderKind,
                            gameVersion = mc.id,
                            loaderVersion = lv,
                            installerUrl = url,
                            profilePath = profilePath,
                            versionId = versionId,
                        ) { msg -> _state.update { it.copy(message = msg) } }.versionId
                    }

                    LoaderCatalog.Kind.OptiFine -> mc.id
                }

                val instanceId = buildInstanceId(mc.id, finalVersionId)
                if (s.optifine) {
                    val ofv = s.selectedOptifine ?: run {
                        _state.update { it.copy(installing = false, error = CoreMessages.OPTIFINE_EMPTY) }
                        return@launch
                    }
                    val mods = File(AppGraph.paths.instances, "$instanceId/minecraft/mods")
                    runCatching {
                        mods.mkdirs()
                        _state.update { it.copy(message = CoreMessages.OPTIFINE_FETCH) }
                        AppGraph.http.openStream(
                            "${LoaderCatalog.BMCLAPI}/optifine/${mc.id}/${ofv.replace('-', '_')}"
                        ).use { ins ->
                            java.io.File(mods, "OptiFine_${mc.id}_$ofv.jar")
                                .outputStream()
                                .use { ins.copyTo(it) }
                        }
                    }.onFailure { t ->
                        _state.update {
                            it.copy(installing = false, error = t.message ?: CoreMessages.OPTIFINE_FAILED)
                        }
                        return@launch
                    }
                }
                val instancesDir = File(AppGraph.paths.instances, instanceId)
                instancesDir.mkdirs()
                AppGraph.instances.save(
                    Instance(
                        id = instanceId,
                        name = if (finalVersionId == mc.id) mc.id else finalVersionId,
                        versionId = finalVersionId,
                        loader = if (s.loaderKind == LoaderCatalog.Kind.Vanilla) "" else s.loaderKind.display,
                        loaderVersion = s.selectedLoader.orEmpty(),
                    )
                )

                scanInstalled()
                _state.update {
                    it.copy(installing = false, progress = null, createdInstance = instanceId)
                }
            } catch (t: Throwable) {
                _state.update {
                    it.copy(installing = false, error = t.message ?: "安装失败")
                }
            }
        }
    }

    fun clearError() = _state.update { it.copy(error = null) }

    private fun buildInstanceId(mc: String, versionId: String): String {
        val base = versionId.replace(Regex("[^A-Za-z0-9._-]"), "-")
        var id = base
        var n = 2
        while (File(AppGraph.paths.instances, id).exists()) {
            id = "$base-$n"
            n++
        }
        return id
    }

    private fun stageText(p: InstallProgress): String = when (p.stage) {
        InstallStage.Resolve -> "解析版本"
        InstallStage.Libraries -> "依赖库 ${p.done}/${p.total}"
        InstallStage.Client -> "客户端主体"
        InstallStage.Assets -> "资源文件 ${p.done}/${p.total}"
        InstallStage.Natives -> "解压本地库"
        InstallStage.Done -> "完成"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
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
                label = { Text("游戏版本", fontSize = 12.sp) },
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
                    Text(stringResource(R.string.discover_no_match), fontSize = 13.sp, color = MaterialTheme.colorScheme.outline)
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InstallPanel(
    state: DiscoverUi,
    entry: VersionEntry,
    onBack: () -> Unit,
    onLoader: (LoaderCatalog.Kind) -> Unit,
    onLoaderVersion: (String) -> Unit,
    onInstall: () -> Unit,
    onCancel: () -> Unit,
    onOptiFine: (Boolean) -> Unit,
    onOptiFineVersion: (String) -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 4.dp, end = 8.dp, top = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back))
            }
            Text(entry.id, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
        }
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
        ) {
            Text(
                typeLabel(entry.type),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(Modifier.height(22.dp))
            Text(
                stringResource(R.string.discover_loader),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(LoaderCatalog.Kind.entries.filter { it != LoaderCatalog.Kind.OptiFine }) { k ->
                    FilterChip(
                        selected = state.loaderKind == k,
                        onClick = { onLoader(k) },
                        label = { Text(k.display, fontSize = 13.sp) },
                    )
                }
            }

            if (state.loaderKind != LoaderCatalog.Kind.Vanilla) {
                Spacer(Modifier.height(16.dp))
                when {
                    state.loadingLoaders -> Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            stringResource(R.string.discover_loader_fetch, state.loaderKind.display),
                            fontSize = 13.sp,
                        )
                    }

                    state.loaderVersions.isEmpty() -> Text(
                        stringResource(R.string.discover_loader_empty, state.loaderKind.display),
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.error,
                    )

                    else -> {
                        Text(
                            stringResource(R.string.discover_version),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(8.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(state.loaderVersions.take(60)) { item ->
                                val chosen = item.loaderVersion == state.selectedLoader
                                FilterChip(
                                    selected = chosen,
                                    onClick = { onLoaderVersion(item.loaderVersion) },
                                    label = {
                                        Text(item.loaderVersion, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                                    },
                                )
                            }
                        }
                    }
                }
            }

            if (state.loaderKind == LoaderCatalog.Kind.Forge) {
                Spacer(Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(checked = state.optifine, onCheckedChange = onOptiFine)
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(stringResource(R.string.discover_optifine), fontSize = 14.sp)
                        Text(
                            stringResource(R.string.discover_optifine_hint),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (state.optifine) {
                    Spacer(Modifier.height(8.dp))
                    when {
                        state.loadingOptifine -> CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                        state.optifineVersions.isEmpty() -> Text(
                            stringResource(R.string.discover_loader_empty, "OptiFine"),
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.error,
                        )
                        else -> LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(state.optifineVersions) { item ->
                                FilterChip(
                                    selected = item.loaderVersion == state.selectedOptifine,
                                    onClick = { onOptiFineVersion(item.loaderVersion) },
                                    label = {
                                        Text(item.loaderVersion, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                                    },
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(26.dp))

            state.error?.let {
                Text(it, fontSize = 13.sp, color = MaterialTheme.colorScheme.error)
                Spacer(Modifier.height(10.dp))
            }

            state.progress?.let { p ->
                LinearProgressIndicator(
                    progress = { p.fraction },
                    modifier = Modifier.fillMaxWidth().height(3.dp),
                )
                Spacer(Modifier.height(8.dp))
            }

            if (state.message.isNotBlank()) {
                Text(state.message, fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(10.dp))
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Button(
                    enabled = !state.installing &&
                        (state.loaderKind == LoaderCatalog.Kind.Vanilla || state.selectedLoader != null),
                    onClick = onInstall,
                ) {
                    Text(if (state.installing) stringResource(R.string.discover_installing) else stringResource(R.string.discover_install))
                }
                if (state.installing) {
                    Spacer(Modifier.width(10.dp))
                    TextButton(onClick = onCancel) { Text(stringResource(R.string.action_cancel)) }
                }
            }
        }
    }
}

@Composable
private fun typeLabel(type: String): String = when (type) {
    "release" -> stringResource(R.string.discover_type_release)
    "snapshot" -> stringResource(R.string.discover_type_snapshot)
    "old_beta" -> stringResource(R.string.discover_type_old_beta)
    "old_alpha" -> stringResource(R.string.discover_type_old_alpha)
    else -> type
}
