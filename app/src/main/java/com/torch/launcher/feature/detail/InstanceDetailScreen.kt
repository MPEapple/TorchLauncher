package com.torch.launcher.feature.detail

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.torch.launcher.R
import com.torch.launcher.core.AppGraph
import com.torch.launcher.core.instance.InstanceArchive
import com.torch.launcher.core.instance.Instance
import com.torch.launcher.core.mod.ModRepository
import com.torch.launcher.core.save.SaveRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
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

@Composable
private fun OverviewTab(
    inst: Instance?,
    instanceId: String,
    modCount: Int,
    worldCount: Int,
    onOpenMods: () -> Unit,
    onOpenPacks: () -> Unit,
    onOpenCrash: () -> Unit,
    verifying: Boolean,
    verifyText: String?,
    onVerify: () -> Unit,
    exporting: Boolean,
    exportMessage: String?,
    onExport: () -> Unit,
) {
    if (inst == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(stringResource(R.string.detail_instance_missing)) }
        return
    }
    val fmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        InfoRow(stringResource(R.string.detail_label_version), inst.versionId)
        InfoRow(stringResource(R.string.detail_label_loader), inst.loaderLabel)
        InfoRow(stringResource(R.string.detail_label_memory), "${inst.memoryMb} MB")
        InfoRow(stringResource(R.string.detail_label_isolation), stringResource(R.string.detail_isolation_on))
        InfoRow(stringResource(R.string.detail_label_created), fmt.format(Date(inst.createdAt)))
        InfoRow(
            stringResource(R.string.detail_label_last_played),
            if (inst.lastPlayedAt == 0L) stringResource(R.string.detail_never_played) else fmt.format(Date(inst.lastPlayedAt)),
        )
        InfoRow(stringResource(R.string.detail_label_mod_count), stringResource(R.string.detail_count_items, modCount))
        InfoRow(stringResource(R.string.detail_label_save_count), stringResource(R.string.detail_count_items, worldCount))

        Spacer(Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DetailShortcut(stringResource(R.string.detail_shortcut_mods, modCount), onOpenMods)
            DetailShortcut(stringResource(R.string.detail_shortcut_packs), onOpenPacks)
            DetailShortcut(stringResource(R.string.detail_shortcut_crash), onOpenCrash)
            DetailShortcut(stringResource(R.string.detail_verify), onVerify)
            DetailShortcut(
                if (exporting) stringResource(R.string.instance_exporting) else stringResource(R.string.detail_export_instance),
                onExport,
            )
        }

        verifyText?.let {
            Spacer(Modifier.height(10.dp))
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        exportMessage?.let {
            Spacer(Modifier.height(10.dp))
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        Spacer(Modifier.height(18.dp))
        Text(stringResource(R.string.detail_game_dir), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(4.dp))
        Text(
            AppGraph.paths.instanceGame(instanceId).absolutePath,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun DetailShortcut(label: String, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 9.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
}

@Composable
private fun ModsTab(
    mods: List<ModRepository.ModFile>,
    onToggle: (ModRepository.ModFile, Boolean) -> Unit,
    onDelete: (ModRepository.ModFile) -> Unit,
    onImport: () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                if (mods.isEmpty()) {
                    stringResource(R.string.mods_empty)
                } else {
                    stringResource(R.string.mods_summary, mods.size, mods.count { it.enabled })
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FilledTonalButton(onClick = onImport) { Text(stringResource(R.string.action_import)) }
        }
        if (mods.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    stringResource(R.string.mods_empty_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                items(mods, key = { it.file.absolutePath }) { m ->
                    Row(
                        Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 2.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                m.name,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (m.enabled) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
                                },
                            )
                            Text(
                                humanSize(m.sizeBytes) + if (!m.enabled) stringResource(R.string.mod_disabled_suffix) else "",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(checked = m.enabled, onCheckedChange = { onToggle(m, it) })
                        IconButton(onClick = { onDelete(m) }) {
                            Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.action_delete), Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WorldsTab(
    worlds: List<SaveRepository.World>,
    onExport: (SaveRepository.World) -> Unit,
    onDelete: (SaveRepository.World) -> Unit,
    onImport: () -> Unit,
) {
    val fmt = remember { SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()) }
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                if (worlds.isEmpty()) stringResource(R.string.saves_empty) else stringResource(R.string.saves_summary, worlds.size),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FilledTonalButton(onClick = onImport) { Text(stringResource(R.string.action_import)) }
        }
        if (worlds.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    stringResource(R.string.saves_empty_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                items(worlds, key = { it.dir.absolutePath }) { w ->
                    Row(
                        Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                w.info?.levelName?.ifBlank { w.name } ?: w.name.ifBlank { stringResource(R.string.save_unnamed) },
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            val sub = buildString {
                                w.info?.let { i ->
                                    append(i.versionName)
                                    append(" · ")
                                    append(if (i.hardcore) "极限" else i.gameModeText)
                                    append(" · ")
                                }
                                append(fmt.format(Date(w.lastModified)))
                                append(" · ")
                                append(humanSize(w.sizeBytes))
                            }
                            Text(
                                sub,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            w.info?.seed?.takeIf { it != 0L }?.let { seed ->
                                Text(
                                    stringResource(R.string.detail_seed, seed),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.outline,
                                )
                            }
                        }
                        TextButton(onClick = { onExport(w) }) { Text(stringResource(R.string.action_export)) }
                        IconButton(onClick = { onDelete(w) }) {
                            Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.action_delete), Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsTab(inst: Instance?, onSave: (Instance) -> Unit) {
    if (inst == null) return
    var mem by remember(inst.id, inst.memoryMb) { mutableFloatStateOf(inst.memoryMb.toFloat()) }
    var jvm by remember(inst.id, inst.jvmArgs) { mutableStateOf(inst.jvmArgs) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(stringResource(R.string.instance_memory_limit), style = MaterialTheme.typography.labelLarge)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Slider(
                value = mem,
                onValueChange = { mem = it },
                onValueChangeFinished = {
                    val mb = (mem / 128).toInt() * 128
                    onSave(inst.copy(memoryMb = mb))
                },
                valueRange = 512f..6144f,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(14.dp))
            Text("${(mem / 128).toInt() * 128} MB", Modifier.width(90.dp))
        }
        Text(
            stringResource(R.string.instance_memory_hint),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.instance_jvm_args), style = MaterialTheme.typography.labelLarge)
        OutlinedTextField(
            value = jvm,
            onValueChange = { jvm = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            placeholder = { Text("-XX:+UseSerialGC -Dfml.readTimeout=120") },
            textStyle = MaterialTheme.typography.bodySmall,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onClick = { onSave(inst.copy(jvmArgs = jvm.trim())) }) { Text(stringResource(R.string.instance_save_args)) }
            OutlinedButton(onClick = { jvm = ""; onSave(inst.copy(jvmArgs = "")) }) { Text(stringResource(R.string.instance_clear_args)) }
        }

        Spacer(Modifier.height(8.dp))
        HorizontalDivider()
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.instance_renderer_section), style = MaterialTheme.typography.labelLarge)
        Text(
            stringResource(R.string.instance_renderer_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun humanSize(bytes: Long): String = when {
    bytes >= 1024L * 1024 * 1024 -> String.format(Locale.US, "%.1f GB", bytes / 1024.0 / 1024 / 1024)
    bytes >= 1024L * 1024 -> String.format(Locale.US, "%.1f MB", bytes / 1024.0 / 1024)
    bytes >= 1024 -> String.format(Locale.US, "%.0f KB", bytes / 1024.0)
    else -> "$bytes B"
}

private fun queryName(ctx: android.content.Context, uri: Uri): String? {
    val proj = arrayOf(android.provider.OpenableColumns.DISPLAY_NAME)
    return runCatching {
        ctx.contentResolver.query(uri, proj, null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val idx = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) c.getString(idx) else null
            } else null
        }
    }.getOrNull()
}
