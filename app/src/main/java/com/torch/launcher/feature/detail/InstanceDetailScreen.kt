package com.torch.launcher.feature.detail

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.torch.launcher.R
import com.torch.launcher.core.AppGraph
import com.torch.launcher.core.instance.Instance
import com.torch.launcher.core.instance.InstanceArchive
import com.torch.launcher.core.mod.ModRepository
import com.torch.launcher.core.save.SaveRepository
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val TAB_RES = listOf(
    R.string.detail_tab_overview,
    R.string.detail_tab_mods,
    R.string.detail_tab_saves,
    R.string.detail_tab_settings,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InstanceDetailScreen(
    instanceId: String,
    onBack: () -> Unit,
    onLaunch: () -> Unit,
    onOpenMods: () -> Unit = {},
    onOpenPacks: () -> Unit = {},
    onOpenCrash: () -> Unit = {},
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    var instance by remember { mutableStateOf<Instance?>(null) }
    var mods by remember { mutableStateOf<List<ModRepository.ModFile>>(emptyList()) }
    var worlds by remember { mutableStateOf<List<SaveRepository.World>>(emptyList()) }
    var tab by remember { mutableIntStateOf(0) }
    var pendingDelete by remember { mutableStateOf<Any?>(null) }
    var verifyText by remember { mutableStateOf<String?>(null) }
    var verifying by remember { mutableStateOf(false) }
    val verifyRunning = stringResource(R.string.verify_running)
    val verifyOk = stringResource(R.string.verify_ok)
    val verifyFixed = stringResource(R.string.verify_fixed)
    val verifyFailed = stringResource(R.string.verify_failed)
    val verifyError = stringResource(R.string.verify_error)

    suspend fun reload() {
        val inst = withContext(Dispatchers.IO) { AppGraph.instances.find(instanceId) }
        instance = inst
        if (inst != null) {
            mods = withContext(Dispatchers.IO) { AppGraph.mods.list(instanceId) }
            worlds = withContext(Dispatchers.IO) { AppGraph.saves.list(instanceId) }
        }
    }

    LaunchedEffect(instanceId) { reload() }

    val pickMods = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            withContext(Dispatchers.IO) {
                uris.forEach { uri ->
                    val name = queryName(ctx, uri) ?: "mod-${System.currentTimeMillis()}.jar"
                    ctx.contentResolver.openInputStream(uri)?.use { input ->
                        AppGraph.mods.import(instanceId, name, input)
                    }
                }
            }
            reload()
        }
    }

    val importWorld = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            withContext(Dispatchers.IO) {
                ctx.contentResolver.openInputStream(uri)?.use { input ->
                    AppGraph.saves.import(instanceId, input)
                }
            }
            reload()
        }
    }

    var exportTarget by remember { mutableStateOf<File?>(null) }
    val exportWorld = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri: Uri? ->
        val src = exportTarget
        exportTarget = null
        if (uri == null || src == null) return@rememberLauncherForActivityResult
        scope.launch {
            withContext(Dispatchers.IO) {
                ctx.contentResolver.openOutputStream(uri)?.use { out ->
                    AppGraph.saves.export(src, out)
                }
            }
        }
    }

    var exporting by remember { mutableStateOf(false) }
    var exportMessage by remember { mutableStateOf<String?>(null) }
    val exportDone = stringResource(R.string.instance_export_done)
    val exportFailed = stringResource(R.string.instance_export_failed)
    val exportInstance = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri: Uri? ->
        val inst = instance
        if (uri == null || inst == null) return@rememberLauncherForActivityResult
        exporting = true
        exportMessage = null
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    ctx.contentResolver.openOutputStream(uri)?.use { out ->
                        AppGraph.archives.export(
                            instanceDir = AppGraph.paths.instance(instanceId),
                            out = out,
                            manifest = InstanceArchive.Manifest(
                                name = inst.displayName,
                                gameVersion = inst.versionId,
                                loaderKind = inst.loader.ifBlank { null },
                                loaderVersion = inst.loaderVersion.ifBlank { null },
                            ),
                        )
                    } ?: false
                }.getOrDefault(false)
            }
            exporting = false
            exportMessage = if (ok) exportDone else exportFailed
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(instance?.displayName ?: instanceId) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
                actions = {
                    Button(onClick = onLaunch, modifier = Modifier.padding(end = 12.dp)) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.action_launch))
                    }
                },
            )
        },
        bottomBar = {
            TabRow(selectedTabIndex = tab) {
                TAB_RES.forEachIndexed { i, res ->
                    Tab(selected = tab == i, onClick = { tab = i }, text = { Text(stringResource(res)) })
                }
            }
        },
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when (tab) {
                0 -> OverviewTab(
                    inst = instance,
                    instanceId = instanceId,
                    modCount = mods.size,
                    worldCount = worlds.size,
                    onOpenMods = onOpenMods,
                    onOpenPacks = onOpenPacks,
                    onOpenCrash = onOpenCrash,
                    verifying = verifying,
                    verifyText = verifyText,
                    exporting = exporting,
                    exportMessage = exportMessage,
                    onExport = { exportInstance.launch("${instance?.displayName ?: instanceId}.zip") },
                    onVerify = {
                        val inst = instance ?: return@OverviewTab
                        if (verifying) return@OverviewTab
                        verifying = true
                        verifyText = null
                        scope.launch {
                            val result = runCatching {
                                withContext(Dispatchers.IO) {
                                    AppGraph.installer.verify(inst.versionId) { done, total ->
                                        verifyText = verifyRunning.format(done, total)
                                    }
                                }
                            }
                            verifying = false
                            verifyText = result.fold(
                                onSuccess = { r ->
                                    when {
                                        r.failed.isNotEmpty() -> verifyFailed.format(r.failed.size)
                                        r.broken > 0 -> verifyFixed.format(r.broken)
                                        else -> verifyOk.format(r.checked)
                                    }
                                },
                                onFailure = { verifyError },
                            )
                        }
                    },
                )
                1 -> ModsTab(
                    mods = mods,
                    onToggle = { m, on ->
                        scope.launch {
                            withContext(Dispatchers.IO) { AppGraph.mods.setEnabled(m.file, on) }
                            reload()
                        }
                    },
                    onDelete = { pendingDelete = it },
                    onImport = { pickMods.launch(arrayOf("application/java-archive", "*/*")) },
                )
                2 -> WorldsTab(
                    worlds = worlds,
                    onExport = { w ->
                        exportTarget = w.dir
                        exportWorld.launch("${w.name}.zip")
                    },
                    onDelete = { pendingDelete = it },
                    onImport = { importWorld.launch(arrayOf("application/zip", "*/*")) },
                )
                else -> SettingsTab(instance) { updated ->
                    scope.launch {
                        withContext(Dispatchers.IO) { AppGraph.instances.save(updated) }
                        instance = updated
                    }
                }
            }
        }
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(stringResource(R.string.detail_confirm_delete_title)) },
            text = {
                Text(
                    when (target) {
                        is ModRepository.ModFile -> target.name
                        is SaveRepository.World -> stringResource(R.string.detail_confirm_delete_save, target.name)
                        else -> ""
                    }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val t = target
                    pendingDelete = null
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            when (t) {
                                is ModRepository.ModFile -> AppGraph.mods.delete(t.file)
                                is SaveRepository.World -> AppGraph.saves.delete(t.dir)
                            }
                        }
                        reload()
                    }
                }) { Text(stringResource(R.string.action_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

