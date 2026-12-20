package com.torch.launcher.feature.controller

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import com.torch.launcher.R
import com.torch.launcher.core.AppGraph
import com.torch.launcher.input.editor.InputEditorPanel
import com.torch.launcher.input.store.LayoutRepository

@Composable
fun ControllerScreen() {
    var names by remember { mutableStateOf(AppGraph.layouts.list()) }
    var active by remember { mutableStateOf(AppGraph.layouts.activeName) }
    var editing by remember { mutableStateOf<String?>(null) }
    var layout by remember { mutableStateOf(AppGraph.layouts.current()) }
    var named by remember { mutableStateOf<String?>(null) }
    var pendingDelete by remember { mutableStateOf<String?>(null) }

    val openEditor: (String) -> Unit = { name ->
        layout = AppGraph.layouts.load(name) ?: AppGraph.layouts.current()
        active = name
        editing = name
    }

    Row(Modifier.fillMaxSize()) {
        Column(Modifier.width(260.dp).fillMaxHeight()) {
            Row(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.controller_title),
                    fontSize = 19.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { named = "" }) {
                    Icon(Icons.Filled.Add, stringResource(R.string.controller_new))
                }
            }

            if (names.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        stringResource(R.string.controller_empty),
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(names, key = { it }) { name ->
                        val selected = name == active
                        Surface(
                            onClick = { openEditor(name) },
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) {
                                MaterialTheme.colorScheme.secondaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                Modifier.padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    name,
                                    fontSize = 14.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                IconButton(
                                    onClick = {
                                        val copy = AppGraph.layouts.load(name) ?: return@IconButton
                                        val target = uniqueName(name)
                                        AppGraph.layouts.save(target, copy.copy(name = target))
                                        names = AppGraph.layouts.list()
                                    },
                                ) {
                                    Icon(
                                        Icons.Outlined.ContentCopy,
                                        stringResource(R.string.controller_duplicate),
                                        Modifier.size(16.dp),
                                    )
                                }
                                IconButton(onClick = { pendingDelete = name }) {
                                    Icon(
                                        Icons.Outlined.DeleteOutline,
                                        stringResource(R.string.controller_delete),
                                        Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Box(Modifier.fillMaxSize()) {
            if (editing == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        stringResource(R.string.controller_empty),
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                InputEditorPanel(
                    layout = layout,
                    selectedId = null,
                    onSelect = {},
                    onLayoutChange = { layout = it },
                    onSave = { name ->
                        val target = name.ifBlank { editing ?: LayoutRepository.DEFAULT_NAME }
                        AppGraph.layouts.save(target, layout.copy(name = target))
                        AppGraph.layouts.activeName = target
                        names = AppGraph.layouts.list()
                        active = target
                        editing = null
                    },
                    onClose = { editing = null },
                )
            }
        }
    }

    named?.let { initial ->
        var text by remember(initial) { mutableStateOf(initial) }
        AlertDialog(
            onDismissRequest = { named = null },
            title = { Text(stringResource(R.string.controller_name)) },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                )
            },
            confirmButton = {
                TextButton(
                    enabled = text.isNotBlank(),
                    onClick = {
                        val target = uniqueName(text.trim())
                        AppGraph.layouts.save(target, AppGraph.layouts.current().copy(name = target))
                        names = AppGraph.layouts.list()
                        named = null
                    },
                ) { Text(stringResource(R.string.action_ok)) }
            },
            dismissButton = {
                TextButton(onClick = { named = null }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }

    pendingDelete?.let { name ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(name) },
            text = { Text(stringResource(R.string.controller_delete)) },
            confirmButton = {
                TextButton(onClick = {
                    AppGraph.layouts.delete(name)
                    names = AppGraph.layouts.list()
                    if (editing == name) editing = null
                    pendingDelete = null
                }) { Text(stringResource(R.string.manage_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

private fun uniqueName(base: String): String {
    val clean = base.trim().ifBlank { LayoutRepository.DEFAULT_NAME }
    if (!AppGraph.layouts.exists(clean)) return clean
    var n = 2
    while (AppGraph.layouts.exists("$clean-$n")) n++
    return "$clean-$n"
}
