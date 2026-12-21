package com.torch.launcher.feature.skin

import androidx.compose.ui.res.stringResource
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.torch.launcher.R
import com.torch.launcher.core.AppGraph
import com.torch.launcher.core.profile.SkinEntry
import com.torch.launcher.ui.theme.TorchPalette
import kotlinx.coroutines.launch

private val Cream = TorchPalette.Paper
private val Wood = TorchPalette.WoodEdge
private val Green = TorchPalette.Grass

@Composable
fun SkinWardrobeScreen(
    showBack: Boolean = true,
    onBack: () -> Unit,
    onOpenStealer: () -> Unit = {},
) {
    val ctx = LocalContext.current
    val vault = AppGraph.skinVault
    val selection by vault.selection.collectAsStateWithLifecycle()
    var entries by remember { mutableStateOf(vault.list()) }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf("") }

    val pickLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            busy = true

            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                val display = runCatching {
                    val cursor = ctx.contentResolver.query(uri, null, null, null, null)
                    cursor?.use {
                        val idx = it.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0 && it.moveToFirst()) it.getString(idx) else "皮肤.png"
                    } ?: "皮肤.png"
                }.getOrDefault("皮肤.png")
                val added = vault.import(uri, display)
                kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main).launch {
                    busy = false
                    if (added != null) {
                        entries = vault.list()
                        msg = "已导入：${added.name}"
                    } else {
                        msg = "导入失败：请选择有效的 PNG 皮肤（≤4MB）"
                    }
                }
            }
        }
    }

    Column(Modifier.fillMaxSize().background(Cream)) {
        Row(
            Modifier.fillMaxWidth().padding(start = if (showBack) 4.dp else 18.dp, end = 8.dp, top = 8.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showBack) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back), tint = Wood)
                }
            }
            Text(
                stringResource(R.string.skin_wardrobe),
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                color = Wood,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { pickLauncher.launch("image/png") }) {
                Icon(Icons.Filled.Add, stringResource(R.string.skin_import), tint = Green)
            }
        }

        if (msg.isNotBlank()) {
            Text(
                msg,
                fontSize = 12.sp,
                color = TorchPalette.InkSoft,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 2.dp),
            )
        }

        if (busy) {
            Box(Modifier.fillMaxWidth().height(48.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp, color = Green)
            }
        }

        LazyColumn(
            Modifier.fillMaxSize().padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF4B3621))
                        .border(2.dp, Color(0xFF2F2113), RoundedCornerShape(10.dp))
                        .clickable(onClick = onOpenStealer)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Image(
                        painter = painterResource(R.drawable.ic_detective),
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.skin_stealer), fontSize = 15.sp, fontWeight = FontWeight.Bold,
                                color = Color(0xFFF0E3C8))
                            Spacer(Modifier.width(6.dp))
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(Color(0xFFD2453B))
                                    .padding(horizontal = 5.dp, vertical = 1.dp),
                            ) {
                                Text("BETA", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            }
                        }
                        Text(stringResource(R.string.skin_stealer_hint), fontSize = 11.sp,
                            color = Color(0xFFC9B892))
                    }
                    Text("›", fontSize = 26.sp, color = Color(0xFFC9B892))
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    stringResource(R.string.skin_builtin),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = Wood,
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    BuiltinCard(
                        res = R.drawable.nt_steve_skin,
                        name = stringResource(R.string.skin_steve),
                        selected = selection.importedId == null && selection.builtinRes == R.drawable.nt_steve_skin,
                        onClick = { vault.selectBuiltin(R.drawable.nt_steve_skin) },
                    )
                    BuiltinCard(
                        res = R.drawable.nt_skin_jdk21,
                        name = stringResource(R.string.skin_cloak),
                        selected = selection.importedId == null && selection.builtinRes == R.drawable.nt_skin_jdk21,
                        onClick = { vault.selectBuiltin(R.drawable.nt_skin_jdk21) },
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.skin_mine), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Wood)
            }

            if (entries.isEmpty()) {
                item {
                    Box(
                        Modifier.fillMaxWidth().height(120.dp).clip(RoundedCornerShape(10.dp))
                            .background(TorchPalette.PaperShade).border(1.dp, TorchPalette.WoodMid, RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            stringResource(R.string.skin_empty_hint),
                            fontSize = 13.sp,
                            color = Color(0xFF8A7A62),
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            } else {
                items(entries, key = { it.id }) { entry ->
                    ImportedRow(
                        entry = entry,
                        selected = selection.importedId == entry.id,
                        onPick = { vault.selectImported(entry.id) },
                        onDelete = { vault.remove(entry.id); entries = vault.list() },
                    )
                }
            }
        }
    }
}

@Composable
private fun BuiltinCard(res: Int, name: String, selected: Boolean, onClick: () -> Unit) {
    Column(
        Modifier
            .width(88.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) Color(0xFFE3F0D0) else TorchPalette.PaperShade)
            .border(2.dp, if (selected) Green else TorchPalette.WoodMid, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(
            painter = androidx.compose.ui.res.painterResource(res),
            contentDescription = null,
            modifier = Modifier.size(56.dp).clip(RoundedCornerShape(6.dp)),
            contentScale = ContentScale.Fit,
        )
        Spacer(Modifier.height(4.dp))
        Text(name, fontSize = 11.sp, color = Wood, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun ImportedRow(entry: SkinEntry, selected: Boolean, onPick: () -> Unit, onDelete: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) Color(0xFFE3F0D0) else TorchPalette.PaperShade)
            .border(2.dp, if (selected) Green else TorchPalette.WoodMid, RoundedCornerShape(10.dp))
            .clickable(onClick = onPick)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(
            model = entry.path,
            contentDescription = null,
            modifier = Modifier.size(52.dp).clip(RoundedCornerShape(6.dp)).background(Color(0xFF2B2B2B)),
            contentScale = ContentScale.Fit,
        )
        Spacer(Modifier.width(12.dp))
        Text(entry.name, Modifier.weight(1f), fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Wood,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (selected) {
            Text(stringResource(R.string.skin_in_use), fontSize = 11.sp, color = Green, fontWeight = FontWeight.Bold)
        }
        IconButton(onClick = onDelete) {
            Icon(
                Icons.Filled.Delete,
                stringResource(R.string.action_delete),
                tint = Color(0xFFD2453B),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
