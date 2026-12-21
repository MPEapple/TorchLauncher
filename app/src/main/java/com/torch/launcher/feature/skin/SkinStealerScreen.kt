package com.torch.launcher.feature.skin

import com.torch.launcher.R
import androidx.compose.ui.res.stringResource
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.torch.launcher.core.AppGraph
import com.torch.launcher.core.profile.SkinSources
import com.torch.launcher.ui.theme.TorchPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val StealCream = TorchPalette.Paper
private val StealWood = TorchPalette.WoodEdge
private val StealGreen = TorchPalette.Grass
private val StealBeta = Color(0xFFD2453B)

@Composable
fun SkinStealerScreen(onBack: () -> Unit) {
    BackHandler { onBack() }

    val scope = rememberCoroutineScope()
    val http = AppGraph.http
    val vault = AppGraph.skinVault

    var name by remember { mutableStateOf("") }
    var siteIndex by remember { mutableIntStateOf(0) }
    var result by remember { mutableStateOf<SkinSources.Result?>(null) }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf("") }

    val allSites = listOf(stringResource(R.string.skin_auto_search) to "") + SkinSources.sites.map { it.label to it.id }

    Column(
        Modifier
            .fillMaxSize()
            .background(StealCream)
            .verticalScroll(rememberScrollState()),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 12.dp, top = 8.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back), tint = StealWood)
            }
            Text(
                stringResource(R.string.skin_stealer),
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                color = StealWood,
            )
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(StealBeta)
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            ) {
                Text("BETA", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
        }

        Text(
            stringResource(R.string.skin_stealer_hint2),
            fontSize = 12.sp,
            color = TorchPalette.InkSoft,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 2.dp),
        )

        OutlinedTextField(
            value = name,
            onValueChange = { name = it; result = null; msg = "" },
            label = { Text(stringResource(R.string.skin_player_name), fontSize = 13.sp) },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = StealGreen,
                focusedLabelColor = StealWood,
                cursorColor = StealGreen,
            ),
        )

        Text(stringResource(R.string.skin_site), fontSize = 12.sp, color = TorchPalette.InkSoft,
            modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 2.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            allSites.forEachIndexed { index, (label, _) ->
                Box(
                    Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (siteIndex == index) StealGreen else TorchPalette.PaperShade)
                        .border(1.dp, TorchPalette.WoodMid, RoundedCornerShape(16.dp))
                        .clickable { siteIndex = index; result = null; msg = "" }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text(label, fontSize = 12.sp,
                        color = if (siteIndex == index) Color.White else StealWood)
                }
            }
        }

        Button(
            onClick = {
                if (name.trim().isEmpty()) {
                    msg = "请输入玩家名"
                    return@Button
                }
                busy = true
                result = null
                msg = ""
                scope.launch(Dispatchers.IO) {
                    try {
                        val found = if (siteIndex == 0) {
                            SkinSources.resolveAny(http, name)
                        } else {
                            SkinSources.resolve(http, SkinSources.sites[siteIndex - 1], name)
                        }
                        withContext(Dispatchers.Main) {
                            busy = false
                            result = found
                            msg = "找到了：${found.siteLabel}"
                        }
                    } catch (t: Throwable) {
                        withContext(Dispatchers.Main) {
                            busy = false
                            msg = "获取失败：${t.message ?: "未知错误"}"
                        }
                    }
                }
            },
            enabled = !busy,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = StealGreen),
        ) {
            Text(stringResource(R.string.skin_steal), fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }

        if (busy) {
            Box(Modifier.fillMaxWidth().height(56.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(26.dp), strokeWidth = 2.dp, color = StealGreen)
            }
        }

        if (msg.isNotBlank()) {
            Text(
                msg,
                fontSize = 12.sp,
                color = TorchPalette.InkSoft,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 2.dp),
            )
        }

        result?.let { found ->
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(TorchPalette.PaperShade)
                    .border(2.dp, TorchPalette.WoodMid, RoundedCornerShape(10.dp))
                    .padding(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                AsyncImage(
                    model = found.skinUrl,
                    contentDescription = null,
                    modifier = Modifier
                        .size(128.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF2B2B2B)),
                    contentScale = ContentScale.Fit,
                )
                Spacer(Modifier.height(8.dp))
                Text("${name.trim()} · ${found.siteLabel}", fontSize = 14.sp,
                    fontWeight = FontWeight.Bold, color = StealWood)
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = {
                        busy = true
                        scope.launch(Dispatchers.IO) {
                            try {
                                val bytes = http.openStream(found.skinUrl).use { it.readBytes() }
                                val isSlim = runCatching {
                                    val bmp = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                                    bmp != null && bmp.width == 64 && bmp.height == 64 && bmp.getPixel(54, 20) == 0
                                }.getOrDefault(false)
                                val result = AppGraph.skinApply.apply(bytes, isSlim, localName = name.trim())
                                withContext(Dispatchers.Main) {
                                    busy = false
                                    msg = result.message
                                }
                            } catch (t: Throwable) {
                                withContext(Dispatchers.Main) {
                                    busy = false
                                    msg = "下载失败：${t.message ?: "未知错误"}"
                                }
                            }
                        }
                    },
                    enabled = !busy,
                    colors = ButtonDefaults.buttonColors(containerColor = StealGreen),
                ) {
                    Text(stringResource(R.string.skin_apply_to_account), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
