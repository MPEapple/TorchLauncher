package com.torch.launcher.feature.host

import com.torch.launcher.ui.theme.TorchPalette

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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.torch.launcher.core.AppGraph
import com.torch.launcher.core.host.HostManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val Cream = TorchPalette.Paper
private val Wood = TorchPalette.WoodEdge
private val Green = TorchPalette.Grass
private val Red = Color(0xFFB4453B)

/** 手机端开服界面：选版本/核心、同意 EULA、启动、控制台。 */
@Composable
fun HostScreen(onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val host = AppGraph.host

    var name by remember { mutableStateOf("我的服务器") }
    var version by remember { mutableStateOf("1.20.1") }
    var core by remember { mutableStateOf(HostManager.Core.VANILLA) }
    var memory by remember { mutableStateOf("1024") }
    var port by remember { mutableStateOf("25565") }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf("") }
    var installed by remember { mutableStateOf(false) }
    var eula by remember { mutableStateOf(false) }
    var running by remember { mutableStateOf(false) }

    fun config() = HostManager.HostConfig(
        version = version.trim(),
        core = core,
        memoryMb = memory.toIntOrNull()?.coerceIn(512, 4096) ?: 1024,
        port = port.toIntOrNull()?.coerceIn(1024, 65535) ?: 25565,
    )

    Column(
        Modifier.fillMaxSize().background(Cream).verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp),
    ) {
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回", tint = Wood)
            }
            Text("手机开服", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Wood)
        }
        Text("用自带 Java 在手机上跑一个 MC 服务器", fontSize = 12.sp, color = Wood.copy(0.7f))

        Spacer(Modifier.height(12.dp))
        Field("服务器名", name) { name = it }
        Field("MC 版本", version) { version = it }
        Field("内存 MB", memory) { memory = it }
        Field("端口", port) { port = it }

        Spacer(Modifier.height(8.dp))
        Text("核心类型", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Wood)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HostManager.Core.entries.forEach { c ->
                FilterChip(
                    selected = core == c,
                    onClick = { core = c; installed = false },
                    label = { Text(c.label, fontSize = 12.sp) },
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            FilterChip(
                selected = eula,
                onClick = { eula = !eula; if (eula && installed) host.acceptEula(name.trim()) },
                label = { Text("我已同意 Mojang EULA", fontSize = 12.sp) },
            )
        }
        Text("开服前必须同意 EULA，点勾选即表示同意。", fontSize = 11.sp, color = Wood.copy(0.6f))

        Spacer(Modifier.height(14.dp))
        Button(
            onClick = {
                busy = true; msg = "下载服务端核心…"
                scope.launch(Dispatchers.IO) {
                    try {
                        val dirName = name.trim()
                        host.install(dirName, config()) { done, total ->
                            msg = if (total > 0) "下载中 $done / $total" else "下载中 ${done / 1024} KB"
                        }
                        withContext(Dispatchers.Main) {
                            busy = false; installed = true
                            msg = "核心已就绪，检查 EULA 后即可启动"
                        }
                    } catch (t: Throwable) {
                        withContext(Dispatchers.Main) { busy = false; msg = "安装失败：${t.message}" }
                    }
                }
            },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Wood),
        ) { Text("1. 下载服务端核心") }

        Spacer(Modifier.height(8.dp))
        Button(
            onClick = {
                busy = true
                scope.launch(Dispatchers.IO) {
                    val result = host.start(name.trim(), config())
                    withContext(Dispatchers.Main) {
                        busy = false; running = result.running; msg = result.message
                    }
                }
            },
            enabled = !busy && installed && eula,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Green),
        ) { Text("2. 启动服务器") }

        if (running) {
            Spacer(Modifier.height(8.dp))
            Text(
                "服务端已在后台运行，同一个 WiFi 下的设备可用 手机IP:${port} 连接（IP 可在 WiFi 设置里查看）。",
                fontSize = 12.sp,
                color = Wood,
            )
            Text(
                "实时控制台需要 native stdin 通道，当前版本暂不支持。停止服务请从系统通知或应用设置中结束进程。",
                fontSize = 11.sp,
                color = Wood.copy(0.6f),
            )
        }

        if (busy) {
            Spacer(Modifier.height(10.dp))
            CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp, color = Green)
        }
        if (msg.isNotBlank()) {
            Spacer(Modifier.height(10.dp))
            Text(msg, fontSize = 13.sp, color = if (running) Green else Red)
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun Field(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label, fontSize = 12.sp) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(8.dp))
}
