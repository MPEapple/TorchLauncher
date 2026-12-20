package com.torch.launcher.feature.game

import android.graphics.Color
import android.content.Context
import android.app.Activity
import android.os.Bundle
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import android.view.KeyEvent
import android.view.View
import android.view.MotionEvent
import com.torch.launcher.input.GameInput
import com.torch.launcher.input.model.Widget
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import com.torch.launcher.input.menu.GameMenuPanel
import com.torch.launcher.input.editor.InputEditorPanel
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.torch.launcher.core.DirName
import com.torch.launcher.core.Protocol
import com.torch.launcher.R
import com.torch.launcher.core.AppGraph
import com.torch.launcher.core.account.OfflineUuid
import com.torch.launcher.core.install.InstallStage
import com.torch.launcher.core.runtime.GameLauncher
import com.torch.launcher.ui.theme.SfTheme
import com.torch.launcher.input.GlfwInputBridge
import com.torch.launcher.feature.game.FloatingBallHost
import com.torch.launcher.input.NativeHost
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

class GameActivity : ComponentActivity() {

    private lateinit var input: GameInput

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val instanceId = intent.getStringExtra(EXTRA_INSTANCE).orEmpty()
        val quickPlay = intent.getStringExtra(EXTRA_QUICK_PLAY)?.takeIf { it.isNotBlank() }

        // native 反调宿主就位：剪贴板 / 链接 / 抓取状态经此回流 UI 层
        NativeHost.install(this)

        input = GameInput(this, instanceId)
        NativeHost.onGrabStateChanged = { grabbing -> input.onNativeGrabChanged(grabbing) }
        input.onMenuRequest = {  }

        setContent {
            SfTheme {
            FloatingBallHost(
                onKeyboard = { input.textInput.show() },
                onToggleGrab = { input.toggleCursorMode() },
                onExit = { finish() },
            )
                GameScreen(instanceId = instanceId, input = input, quickPlay = quickPlay, onExit = { finish() })
            }
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (::input.isInitialized && input.onKeyEvent(event)) return true
        return super.dispatchKeyEvent(event)
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        if (::input.isInitialized && input.onGenericMotion(event)) return true
        return super.dispatchGenericMotionEvent(event)
    }

    override fun onPause() {
        if (::input.isInitialized) input.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        if (::input.isInitialized) input.onDestroy()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_INSTANCE = "com.torch.launcher.extra.INSTANCE"
        const val EXTRA_QUICK_PLAY = "com.torch.launcher.extra.QUICK_PLAY"
    }
}

private const val LOOK_WIDGET_ID = "look"
private const val DEFAULT_LOOK_SENSITIVITY = 1.3f

private sealed interface Phase {
    data object Preparing : Phase
    data class Installing(val stage: String, val detail: String) : Phase
    data object Starting : Phase
    data object Running : Phase
    data class Ended(val code: Int) : Phase
    data class Failed(val message: String) : Phase
}

@Composable
private fun GameScreen(instanceId: String, input: GameInput, quickPlay: String?, onExit: () -> Unit) {
    val ctx = LocalContext.current
    var surface by remember { mutableStateOf<Surface?>(null) }
    var surfaceView by remember { mutableStateOf<SurfaceView?>(null) }
    var phase by remember { mutableStateOf<Phase>(Phase.Preparing) }
    val logLines = remember { mutableStateListOf<String>() }
    var menuOpen by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var layout by remember { mutableStateOf(input.currentLayout()) }
    var savedLayoutNames by remember { mutableStateOf(AppGraph.layouts.list()) }
    var selectedWidget by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(menuOpen) { input.setMenuOpen(menuOpen) }
    LaunchedEffect(editing) { input.setEditing(editing) }
    DisposableEffect(Unit) {
        input.onMenuRequest = { menuOpen = true }
        onDispose {
            input.onMenuRequest = null
            input.setEditing(false)
        }
    }

    fun appendLog(s: String) {
        val clean = s.trimEnd('\n')
        if (clean.isEmpty()) return
        clean.split('\n').forEach { line ->
            if (line.isNotBlank()) {
                logLines.add(line)
                if (logLines.size > 300) logLines.removeAt(0)
            }
        }
    }

    Box(Modifier.fillMaxSize().background(ComposeColor.Black)) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                SurfaceView(ctx).apply {
                    surfaceView = this
                    holder.addCallback(object : SurfaceHolder.Callback {
                        override fun surfaceCreated(h: SurfaceHolder) {
                            surface = h.surface
                        }

                        override fun surfaceChanged(h: SurfaceHolder, format: Int, w: Int, hh: Int) {

                            runCatching { GlfwInputBridge.sendWindowSize(w, hh) }
                        }

                        override fun surfaceDestroyed(h: SurfaceHolder) {
                            surface = null
                        }
                    })
                }
            },
        )

        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { input.overlay },
            update = { v -> v.visibility = if (phase is Phase.Running) View.VISIBLE else View.GONE },
        )

        if (phase !is Phase.Running) {
            Column(
                Modifier
                    .fillMaxSize()
                    .background(ComposeColor(0xE6000000))
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Text(
                    when (val p = phase) {
                        Phase.Preparing -> stringResource(R.string.game_preparing)
                        is Phase.Installing -> stringResource(R.string.game_installing, p.stage, p.detail)
                        Phase.Starting -> stringResource(R.string.game_starting)
                        is Phase.Ended -> stringResource(R.string.game_exited, p.code)
                        is Phase.Failed -> stringResource(R.string.game_failed, p.message)
                        Phase.Running -> ""
                    },
                    color = ComposeColor.White,
                    style = MaterialTheme.typography.titleMedium,
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    logLines.takeLast(30).joinToString("\n"),
                    color = ComposeColor(0xFF9E9E9E),
                    fontSize = 10.sp,
                    lineHeight = 14.sp,
                )
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onExit) { Text(stringResource(R.string.game_quit)) }
                }
            }
        } else {
            if (menuOpen) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(ComposeColor(0x99000000)),
                ) {
                    GameMenuPanel(
                        layout = layout,
                        savedLayouts = savedLayoutNames,
                        onPickSaved = { name ->
                            AppGraph.layouts.load(name)?.let { l ->
                                layout = l
                                input.applyLayout(l)
                                AppGraph.layouts.activeName = name
                            }
                        },
                        onResume = { menuOpen = false },
                        onEditLayout = { menuOpen = false; editing = true },
                        onPickLayout = { picked -> layout = picked; input.applyLayout(picked) },
                        onScreenshot = {
                            val view = surfaceView
                            val act = ctx as? Activity
                            if (view != null && act != null) {
                                val dir = ScreenCapture.targetDir(AppGraph.paths.instance(instanceId))
                                ScreenCapture.capture(act, view, File(dir, ScreenCapture.fileName())) { ok ->
                                    appendLog(if (ok) "[截图] 已保存到 screenshots/" else "[截图] 失败")
                                }
                            }
                        },
                        onExit = onExit,
                        lookSensitivity = (layout.widget(LOOK_WIDGET_ID) as? Widget.Touchpad)
                            ?.sensitivity ?: DEFAULT_LOOK_SENSITIVITY,
                        onLookSensitivity = { v ->
                            val look = layout.widget(LOOK_WIDGET_ID) as? Widget.Touchpad
                            if (look != null) {
                                val updated = layout.copy(
                                    groups = layout.groups.map { g ->
                                        g.copy(widgets = g.widgets.map {
                                            if (it.id == LOOK_WIDGET_ID) (it as Widget.Touchpad).copy(sensitivity = v) else it
                                        })
                                    },
                                )
                                layout = updated
                                input.applyLayout(updated)
                            }
                        },
                    )
                }
            }
            if (editing) {
                Box(Modifier.fillMaxSize()) {
                    InputEditorPanel(
                        layout = layout,
                        selectedId = selectedWidget,
                        onSelect = { selectedWidget = it; input.overlay.select(it) },
                        onLayoutChange = { updated -> layout = updated; input.applyLayout(updated, persist = false) },
                        onSave = { name -> input.applyLayout(layout.copy(name = name)); editing = false },
                        onClose = { editing = false },
                        modifier = Modifier,
                    )
                }
            }

            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopEnd) {
                Text(
                    "✕",
                    color = ComposeColor(0x66FFFFFF),
                    fontSize = 18.sp,
                    modifier = Modifier
                        .padding(12.dp)
                        .background(ComposeColor(0x33000000))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
    }

    LaunchedEffect(surface) {
        val s = surface ?: return@LaunchedEffect
        if (phase is Phase.Running) return@LaunchedEffect

        try {
            val instance = withContext(Dispatchers.IO) { AppGraph.instances.find(instanceId) }
            if (instance == null) {
                phase = Phase.Failed(ctx.getString(R.string.game_instance_missing, instanceId))
                return@LaunchedEffect
            }
            val paths = AppGraph.paths
            val playerName = AppGraph.settings.playerName

            phase = Phase.Installing(ctx.stageLabel(InstallStage.Natives), "")
            val installed = AppGraph.installer.install(
                instanceName = instanceId,
                versionId = instance.versionId,
                versionUrl = null,
            ) { p ->
                if (p.stage != InstallStage.Done) {
                    phase = Phase.Installing(ctx.stageLabel(p.stage), p.detail)
                }
            }

            phase = Phase.Starting
            val spec = GameLauncher.Spec(
                versionId = installed.versionId,
                versionJson = installed.json,
                gameDir = File(paths.instance(instanceId), DirName.GAME).apply { mkdirs() },
                clientJar = installed.clientJar,
                libraries = installed.libraries,
                assetsDir = installed.assetsDir,
                assetsIndex = installed.assetsIndex,
                javaMajor = AppGraph.settings.javaMajorOverride ?: installed.javaMajor,
                memoryMb = instance.memoryMb,
                width = AppGraph.settings.windowWidth,
                height = AppGraph.settings.windowHeight,
                playerName = playerName,
                uuid = OfflineUuid.of(playerName),
                accessToken = Protocol.OFFLINE_ACCESS_TOKEN,
                versionType = Protocol.VERSION_TYPE_RELEASE,
                extraJvmArgs = instance.jvmArgs,
                // 未手动选过渲染器时按版本智能默认（1.17+ MobileGlues，旧版 GL4ES）；手动选择始终优先。
                renderer = AppGraph.settings.rendererFor(installed.versionId),
                quickPlayServer = quickPlay,
            )

            AppGraph.launcher.launch(
                spec = spec,
                surface = s,
                onLog = { appendLog(it) },
                onExit = { code -> phase = Phase.Ended(code) },
            )
            phase = Phase.Running
        } catch (t: Throwable) {
            phase = Phase.Failed("${t.javaClass.simpleName}: ${t.message}")
        }
    }
}

private fun Context.stageLabel(stage: InstallStage): String = when (stage) {
    InstallStage.Resolve -> getString(R.string.stage_resolve)
    InstallStage.Libraries -> getString(R.string.stage_libraries)
    InstallStage.Client -> getString(R.string.stage_client)
    InstallStage.Assets -> getString(R.string.stage_assets)
    InstallStage.Natives -> getString(R.string.stage_natives)
    InstallStage.Done -> getString(R.string.stage_done)
}
