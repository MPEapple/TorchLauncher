package com.torch.launcher.feature.discover

import android.app.Application
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.torch.launcher.core.AppGraph
import com.torch.launcher.core.CoreMessages
import com.torch.launcher.core.install.InstallProgress
import com.torch.launcher.core.install.InstallStage
import com.torch.launcher.core.install.loader.LoaderCatalog
import com.torch.launcher.core.instance.Instance
import com.torch.launcher.core.version.VersionEntry
import java.io.File
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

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

