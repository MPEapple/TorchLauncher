package com.torch.launcher.feature.settings

import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.torch.launcher.R
import com.torch.launcher.core.AppGraph
import com.torch.launcher.core.Defaults
import com.torch.launcher.core.network.Mirror
import com.torch.launcher.core.runtime.RendererSpec
import com.torch.launcher.feature.lobby.LobbyAgreementDialog
import com.torch.launcher.feature.lobby.LobbyGate
import com.torch.launcher.feature.lobby.TextViewer
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit, onOpenLayouts: () -> Unit = {}) {
    val settings = AppGraph.settings

    var memory by remember { mutableFloatStateOf(settings.defaultMemoryMb.toFloat()) }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var checkingUpdate by remember { mutableStateOf(false) }
    var updateResult by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    var renderer by remember { mutableStateOf(settings.renderer) }
    var playerName by remember { mutableStateOf(settings.playerName) }
    var mirror by remember { mutableStateOf(settings.mirror) }
    var width by remember { mutableStateOf(settings.windowWidth.toString()) }
    var height by remember { mutableStateOf(settings.windowHeight.toString()) }
    var editingResolution by remember { mutableStateOf(false) }
    var themeMode by remember { mutableIntStateOf(settings.themeMode) }
    var javaChoice by remember { mutableStateOf(settings.javaMajorOverride) }
    var lobbyEnabled by remember { mutableStateOf(settings.lobbyEnabled) }
    var showLobbyAgreement by remember { mutableStateOf(false) }
    var viewer by remember { mutableStateOf<Pair<String, String>?>(null) }
    val privacyTitle = stringResource(R.string.settings_about_privacy)
    val licenseTitle = stringResource(R.string.settings_about_license)
    val agreementTitle = stringResource(R.string.settings_about_agreement)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {

            SectionLabel(stringResource(R.string.settings_section_memory))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Slider(
                    value = memory,
                    onValueChange = { memory = it },
                    onValueChangeFinished = {
                        val mb = (memory / Defaults.MEMORY_STEP_MB).toInt() * Defaults.MEMORY_STEP_MB
                        settings.defaultMemoryMb = mb
                    },
                    valueRange = Defaults.MEMORY_MIN_MB.toFloat()..Defaults.MEMORY_MAX_MB.toFloat(),
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(12.dp))
                Text("${settings.defaultMemoryMb} MB")
            }
            Hint(stringResource(R.string.settings_memory_hint))

            SectionLabel(stringResource(R.string.settings_section_renderer))
            RendererSpec.entries.forEach { spec ->
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = renderer == spec,
                        onClick = { renderer = spec; settings.renderer = spec },
                        label = { Text(spec.label) },
                    )
                }
            }
            Hint(stringResource(R.string.settings_renderer_hint))

            SectionLabel(stringResource(R.string.settings_section_window))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (settings.hasFixedWindow) "${settings.windowWidth} × ${settings.windowHeight}" else stringResource(R.string.settings_window_follow_screen),
                    Modifier.weight(1f),
                )
                OutlinedButton(onClick = { editingResolution = true }) { Text(stringResource(R.string.action_edit)) }
            }

            SectionLabel(stringResource(R.string.settings_section_account))
            OutlinedTextField(
                value = playerName,
                onValueChange = { playerName = it; settings.playerName = it },
                singleLine = true,
                label = { Text(stringResource(R.string.settings_player_name)) },
                modifier = Modifier.fillMaxWidth(),
            )

            SectionLabel(stringResource(R.string.settings_section_mirror))
            Mirror.entries.forEach { m ->
                FilterChip(
                    selected = mirror == m,
                    onClick = { mirror = m; settings.mirror = m },
                    label = { Text(m.label) },
                )
            }

            SectionLabel(stringResource(R.string.settings_section_touch))
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenLayouts)
                    .padding(vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.settings_layout_online), Modifier.weight(1f))
                Text("›", color = MaterialTheme.colorScheme.outline)
            }

            SectionLabel(stringResource(R.string.settings_section_runtime))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(null, 8, 17, 21, 25).forEach { major ->
                    FilterChip(
                        selected = javaChoice == major,
                        onClick = { javaChoice = major; settings.javaMajorOverride = major },
                        label = { Text(if (major == null) stringResource(R.string.settings_theme_version) else "Java $major") },
                    )
                }
            }

            SectionLabel(stringResource(R.string.settings_section_look))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0 to stringResource(R.string.settings_theme_system), 1 to stringResource(R.string.settings_theme_light), 2 to stringResource(R.string.settings_theme_dark)).forEach { (mode, label) ->
                    FilterChip(
                        selected = themeMode == mode,
                        onClick = { themeMode = mode; settings.themeMode = mode },
                        label = { Text(label) },
                    )
                }
            }

            SectionLabel(stringResource(R.string.settings_section_lobby))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.settings_lobby_enable),
                    Modifier.weight(1f),
                )
                Switch(
                    checked = lobbyEnabled,
                    onCheckedChange = { want ->
                        when {
                            want -> showLobbyAgreement = true
                            else -> {
                                LobbyGate.disable()
                                lobbyEnabled = false
                            }
                        }
                    },
                )
            }
            Hint(stringResource(R.string.settings_lobby_hint))

            HorizontalDivider(Modifier.padding(vertical = 10.dp))

            ReadOnlyRow(
                stringResource(R.string.settings_about_version),
                stringResource(R.string.settings_about_version_value),
            )
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(enabled = !checkingUpdate) {
                        checkingUpdate = true
                        updateResult = ""
                        scope.launch {
                            val current = runCatching {
                                ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName.orEmpty()
                            }.getOrDefault("2.0.0")
                            val latest = AppGraph.updates.check(current)
                            updateResult = when {
                                latest == null -> "检查失败，稍后再试"
                                isNewer(latest.version, current) -> "有新版本 ${latest.version}"
                                else -> "已是最新"
                            }
                            checkingUpdate = false
                        }
                    }
                    .padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.settings_check_update), Modifier.weight(1f))
                Text(
                    when {
                        checkingUpdate -> stringResource(R.string.settings_update_checking)
                        updateResult.isNotBlank() -> updateResult
                        else -> "›"
                    },
                    color = MaterialTheme.colorScheme.outline,
                    fontSize = 13.sp,
                )
            }
            ReadOnlyRow(
                stringResource(R.string.settings_about_device),
                "${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE} · " +
                    Build.SUPPORTED_ABIS.firstOrNull().orEmpty(),
            )
            ReadOnlyRow(stringResource(R.string.settings_about_storage), AppGraph.paths.root.absolutePath)
            ReadOnlyRow(
                stringResource(R.string.settings_about_credits),
                stringResource(R.string.settings_about_credits_value),
            )

            ClickableRow(privacyTitle) { viewer = privacyTitle to AboutDocuments.privacyPolicy }
            ClickableRow(licenseTitle) { viewer = licenseTitle to AboutDocuments.openSourceLicenses }
            ClickableRow(agreementTitle) { viewer = agreementTitle to AboutDocuments.lobbyAgreement }

            Spacer(Modifier.height(20.dp))
        }
    }

    if (editingResolution) {
        ResolutionDialog(
            initialWidth = width,
            initialHeight = height,
            onDismiss = { editingResolution = false },
            onConfirm = { w, h ->
                width = w.toString()
                height = h.toString()
                settings.windowWidth = w
                settings.windowHeight = h
                editingResolution = false
            },
        )
    }

    if (showLobbyAgreement) {
        LobbyAgreementDialog(
            onAgree = {
                LobbyGate.agree()
                lobbyEnabled = true
                showLobbyAgreement = false
            },
            onRefuse = { showLobbyAgreement = false },
            onOpenViewer = { viewer = agreementTitle to AboutDocuments.lobbyAgreement },
        )
    }

    viewer?.let { (title, content) ->
        TextViewer(title = title, content = content, onBack = { viewer = null })
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 12.dp),
    )
}

@Composable
private fun Hint(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
    )
}

@Composable
private fun ReadOnlyRow(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelLarge)
        Text(
            value,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    HorizontalDivider(Modifier.padding(vertical = 4.dp))
}

@Composable
private fun ClickableRow(label: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
        Text("›", color = MaterialTheme.colorScheme.outline)
    }
    HorizontalDivider(Modifier.padding(vertical = 4.dp))
}

@Composable
private fun ResolutionDialog(
    initialWidth: String,
    initialHeight: String,
    onDismiss: () -> Unit,
    onConfirm: (Int, Int) -> Unit,
) {
    var w by remember { mutableStateOf(initialWidth) }
    var h by remember { mutableStateOf(initialHeight) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_resolution_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = w, onValueChange = { w = it.filter(Char::isDigit) },
                    label = { Text(stringResource(R.string.settings_resolution_width)) }, singleLine = true,
                )
                OutlinedTextField(
                    value = h, onValueChange = { h = it.filter(Char::isDigit) },
                    label = { Text(stringResource(R.string.settings_resolution_height)) }, singleLine = true,
                )
                Text(
                    stringResource(R.string.settings_resolution_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onConfirm(w.toIntOrNull() ?: Defaults.WINDOW_WIDTH, h.toIntOrNull() ?: Defaults.WINDOW_HEIGHT)
            }) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

private fun isNewer(candidate: String, current: String): Boolean {
    fun parts(v: String) = v.removePrefix("v").split(Regex("[^0-9]+"))
        .filter { it.isNotEmpty() }.mapNotNull { it.toIntOrNull() }
    val a = parts(candidate)
    val b = parts(current)
    for (i in 0 until maxOf(a.size, b.size)) {
        val x = a.getOrNull(i) ?: 0
        val y = b.getOrNull(i) ?: 0
        if (x != y) return x > y
    }
    return false
}
