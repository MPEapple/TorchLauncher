package com.torch.launcher.feature.discover

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.torch.launcher.R
import androidx.compose.ui.unit.sp
import com.torch.launcher.core.install.loader.LoaderCatalog
import com.torch.launcher.core.version.VersionEntry

@Composable
internal fun InstallPanel(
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
internal fun typeLabel(type: String): String = when (type) {
    "release" -> stringResource(R.string.discover_type_release)
    "snapshot" -> stringResource(R.string.discover_type_snapshot)
    "old_beta" -> stringResource(R.string.discover_type_old_beta)
    "old_alpha" -> stringResource(R.string.discover_type_old_alpha)
    else -> type
}
