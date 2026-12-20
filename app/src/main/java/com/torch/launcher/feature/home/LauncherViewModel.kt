package com.torch.launcher.feature.home

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.torch.launcher.core.AppGraph
import com.torch.launcher.core.instance.Instance
import com.torch.launcher.core.version.VersionEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class LocalVersion(
    val id: String,
    val sizeMb: Long,
    val hasJar: Boolean,
)

data class UiState(
    val loading: Boolean = true,
    val instances: List<Instance> = emptyList(),
    val localVersions: List<LocalVersion> = emptyList(),
    val installedIds: Set<String> = emptySet(),
    val versions: List<VersionEntry> = emptyList(),
    val versionError: String? = null,
    val selectedId: String? = null,
) {
    val selected: Instance? get() = instances.firstOrNull { it.id == selectedId } ?: instances.firstOrNull()

    val lastPlayed: Instance? get() = instances.filter { it.lastPlayedAt > 0L }.maxByOrNull { it.lastPlayedAt }
}

class LauncherViewModel(app: Application) : AndroidViewModel(app) {

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    init {
        refreshInstances()
        refreshVersions()
    }

    fun refreshInstances() {
        viewModelScope.launch {
            val repo = AppGraph.instances
            val list = repo.list()
            val installed = withContext(Dispatchers.IO) {
                list.filter { repo.isInstalled(it) }.map { it.id }.toSet()
            }
            val locals = withContext(Dispatchers.IO) {
                AppGraph.paths.versions.listFiles()
                    ?.filter { it.isDirectory }
                    ?.map { d ->
                        val jar = File(d, "${d.name}.jar")
                        LocalVersion(
                            id = d.name,
                            sizeMb = d.walkTopDown().filter { it.isFile }.sumOf { it.length() } / 1048576,
                            hasJar = jar.isFile && jar.length() > 0,
                        )
                    }
                    ?.sortedByDescending { it.id }
                    ?: emptyList()
            }
            _state.update {
                val keep = it.selectedId?.takeIf { id -> list.any { i -> i.id == id } }
                it.copy(
                    loading = false,
                    instances = list,
                    installedIds = installed,
                    localVersions = locals,
                    selectedId = keep ?: list.firstOrNull()?.id,
                )
            }
        }
    }

    fun refreshVersions(force: Boolean = false) {
        viewModelScope.launch {
            try {
                val manifest = AppGraph.versions.manifest(force)
                _state.update { it.copy(versions = manifest.versions, versionError = null) }
            } catch (t: Throwable) {
                _state.update { it.copy(versionError = t.message ?: "无法获取版本列表") }
            }
        }
    }

    fun addVersion(versionId: String) {
        viewModelScope.launch {
            val repo = AppGraph.instances
            var id = versionId
            var n = 2
            while (File(AppGraph.paths.instances, id).exists()) {
                id = "$versionId-$n"
                n++
            }
            repo.save(
                Instance(
                    id = id,
                    name = versionId,
                    versionId = versionId,
                    memoryMb = AppGraph.settings.defaultMemoryMb,
                )
            )
            refreshInstances()
        }
    }

    fun select(id: String) = _state.update { st ->
        if (st.instances.none { it.id == id }) st else st.copy(selectedId = id)
    }

    fun deleteVersion(id: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                File(AppGraph.paths.versions, id).deleteRecursively()
            }
            refreshInstances()
        }
    }

    fun deleteInstance(instance: Instance) {
        viewModelScope.launch {
            AppGraph.instances.delete(instance.id)
            refreshInstances()
        }
    }

    fun renameInstance(instance: Instance, newName: String) {
        viewModelScope.launch {
            AppGraph.instances.save(instance.copy(name = newName))
            refreshInstances()
        }
    }

    fun updateMemory(instance: Instance, mb: Int) {
        viewModelScope.launch {
            AppGraph.instances.save(instance.copy(memoryMb = mb))
            refreshInstances()
        }
    }

    fun markPlayed(instance: Instance) {
        viewModelScope.launch {
            AppGraph.instances.save(instance.copy(lastPlayedAt = System.currentTimeMillis()))
            refreshInstances()
        }
    }
}
