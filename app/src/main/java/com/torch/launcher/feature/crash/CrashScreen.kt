package com.torch.launcher.feature.crash

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.widget.Toast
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.torch.launcher.R
import com.torch.launcher.core.AppGraph
import com.torch.launcher.core.crash.CrashAnalyzer
import com.torch.launcher.core.crash.CrashConfidence
import com.torch.launcher.core.crash.CrashDiagnosis
import com.torch.launcher.core.crash.CrashTranslator
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class CrashUi(
    val loading: Boolean = true,
    val report: CrashAnalyzer.Report? = null,
    val diagnosis: CrashDiagnosis? = null,
    val source: String = "",
    val rawTail: List<String> = emptyList(),
)

private data class CrashLoadResult(
    val analysis: CrashAnalyzer.Report?,
    val diagnosis: CrashDiagnosis?,
    val sourceName: String,
    val tail: List<String>,
)

class CrashViewModel(app: Application, private val instanceId: String) : AndroidViewModel(app) {

    private val _state = MutableStateFlow(CrashUi())
    val state: StateFlow<CrashUi> = _state.asStateFlow()

    init { load() }

    fun load() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true) }
            val data = withContext(Dispatchers.IO) {
                val gameDir = AppGraph.paths.instanceGame(instanceId)
                val report = CrashAnalyzer.latestReport(gameDir)
                val tailLog = File(gameDir, "latest.log")
                val mcLog = File(gameDir, "logs/latest.log")
                val target = report
                    ?: tailLog.takeIf { it.isFile }
                    ?: mcLog
                val analysis = if (target.isFile) CrashAnalyzer.analyze(target) else null
                val diagnosis = analysis?.let(CrashTranslator::translate)
                val tail = if (target.isFile) {
                    target.readLines().takeLast(60)
                } else emptyList()
                CrashLoadResult(
                    analysis = analysis,
                    diagnosis = diagnosis,
                    sourceName = target.name,
                    tail = tail,
                )
            }
            _state.update {
                it.copy(
                    loading = false,
                    report = data.analysis,
                    diagnosis = data.diagnosis,
                    source = data.sourceName,
                    rawTail = data.tail,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CrashScreen(instanceId: String, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val vm: CrashViewModel = viewModel(key = "crash-$instanceId") {
        CrashViewModel(ctx.applicationContext as Application, instanceId)
    }
    val state by vm.state.collectAsStateWithLifecycle()
    var showRaw by rememberSaveable { mutableStateOf(false) }
    val shareLabel = stringResource(R.string.crash_share)

    val shareText = buildString {
        appendLine(stringResource(R.string.crash_title))
        state.report?.let { appendLine(it.headline) }
        state.diagnosis?.let { d ->
            appendLine()
            appendLine("${stringResource(R.string.crash_diagnosis_title)}：${d.summary}")
            appendLine(d.reason)
            d.suspect?.let { appendLine("${stringResource(R.string.crash_diagnosis_suspect)}：$it") }
            if (d.causes.isNotEmpty()) {
                appendLine(stringResource(R.string.crash_diagnosis_causes))
                d.causes.forEach { appendLine("· $it") }
            }
            if (d.suggestions.isNotEmpty()) {
                appendLine(stringResource(R.string.crash_diagnosis_suggestions))
                d.suggestions.forEachIndexed { index, item -> appendLine("${index + 1}. $item") }
            }
        }
        appendLine()
        appendLine(stringResource(R.string.crash_raw_log))
        appendLine(state.rawTail.joinToString("\n"))
    }

    fun copyDiagnosis() {
        val clipboard = ctx.getSystemService(ClipboardManager::class.java) ?: return
        clipboard.setPrimaryClip(ClipData.newPlainText("火把诊断", shareText))
        Toast.makeText(ctx, R.string.crash_diagnosis_copied, Toast.LENGTH_SHORT).show()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.crash_title)) },
                navigationIcon = { TextButton(onClick = onBack) { Text(stringResource(R.string.action_back)) } },
                actions = {
                    IconButton(onClick = { copyDiagnosis() }) {
                        Icon(Icons.Filled.ContentCopy, stringResource(R.string.crash_diagnosis_copy))
                    }
                    IconButton(onClick = {
                        ctx.startActivity(
                            Intent.createChooser(
                                Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, shareText)
                                },
                                shareLabel
                            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }) { Icon(Icons.Filled.Share, shareLabel) }
                },
            )
        },
    ) { pad ->
        if (state.loading) {
            Box(Modifier.fillMaxSize().padding(pad), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 2.dp)
            }
            return@Scaffold
        }

        val report = state.report
        if (report == null) {
            Box(Modifier.fillMaxSize().padding(pad), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.crash_no_report), color = MaterialTheme.colorScheme.outline)
            }
            return@Scaffold
        }

        Column(
            Modifier
                .fillMaxSize()
                .padding(pad)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
        ) {
            Text(state.source, fontSize = 11.sp, fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.outline)
            Spacer(Modifier.height(12.dp))

            state.diagnosis?.let { d ->
                DiagnosisCard(d)
                Spacer(Modifier.height(12.dp))
            }

            HeadlineCard(report)
            Spacer(Modifier.height(18.dp))
            MetaRow(report)

            state.diagnosis?.let { d ->
                if (d.causes.isNotEmpty()) {
                    Spacer(Modifier.height(18.dp))
                    DiagnosisList(stringResource(R.string.crash_diagnosis_causes), d.causes, numbered = false)
                }
                if (d.suggestions.isNotEmpty()) {
                    Spacer(Modifier.height(18.dp))
                    DiagnosisList(stringResource(R.string.crash_diagnosis_suggestions), d.suggestions, numbered = true)
                }
            }

            if (report.stack.isNotEmpty()) {
                Spacer(Modifier.height(18.dp))
                StackCard(report.stack)
            }

            Spacer(Modifier.height(18.dp))
            RawLogSection(state.rawTail, showRaw) { showRaw = !showRaw }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun DiagnosisCard(d: CrashDiagnosis) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.primaryContainer)
            .padding(16.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.crash_diagnosis_title),
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Text(
                confidenceLabel(d.confidence),
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            d.summary,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            d.reason,
            fontSize = 12.sp,
            lineHeight = 18.sp,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
        d.suspect?.let {
            Spacer(Modifier.height(10.dp))
            Text(
                "${stringResource(R.string.crash_diagnosis_suspect)}：$it",
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
    }
}

@Composable
private fun HeadlineCard(report: CrashAnalyzer.Report) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.errorContainer)
            .padding(16.dp)
    ) {
        Text(
            report.headline,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            fontFamily = FontFamily.Monospace,
            color = MaterialTheme.colorScheme.onErrorContainer,
        )
    }
}

@Composable
private fun MetaRow(report: CrashAnalyzer.Report) {
    Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        report.javaVersion?.let { Meta("Java", it) }
        report.gameVersion?.let { Meta(stringResource(R.string.crash_tab_game), it) }
        report.allocatedMb?.let { Meta(stringResource(R.string.crash_tab_memory), "${it}MB") }
        report.modCount?.let { Meta(stringResource(R.string.detail_tab_mods), "${it} 个") }
    }
}

@Composable
private fun StackCard(stack: List<String>) {
    Text(stringResource(R.string.crash_stack), fontSize = 12.sp, color = MaterialTheme.colorScheme.outline)
    Spacer(Modifier.height(6.dp))
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(12.dp)
    ) {
        stack.forEach {
            Text(
                it.trim(),
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                lineHeight = 15.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun RawLogSection(rawTail: List<String>, expanded: Boolean, onToggle: () -> Unit) {
    TextButton(onClick = onToggle) {
        Text(
            if (expanded) stringResource(R.string.crash_raw_hide)
            else stringResource(R.string.crash_raw_show)
        )
    }
    if (!expanded) return
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(12.dp)
    ) {
        if (rawTail.isEmpty()) {
            Text(
                stringResource(R.string.crash_no_report),
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            rawTail.forEach {
                Text(
                    it,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    lineHeight = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun Meta(label: String, value: String) {
    Column {
        Text(label, fontSize = 10.sp, color = MaterialTheme.colorScheme.outline)
        Text(value, fontSize = 13.sp)
    }
}

@Composable
private fun confidenceLabel(confidence: CrashConfidence): String = when (confidence) {
    CrashConfidence.HIGH -> stringResource(R.string.crash_diagnosis_confidence_high)
    CrashConfidence.MEDIUM -> stringResource(R.string.crash_diagnosis_confidence_medium)
    CrashConfidence.LOW -> stringResource(R.string.crash_diagnosis_confidence_low)
}

@Composable
private fun DiagnosisList(title: String, items: List<String>, numbered: Boolean) {
    Column {
        Text(title, fontSize = 12.sp, color = MaterialTheme.colorScheme.outline)
        Spacer(Modifier.height(6.dp))
        items.forEachIndexed { index, item ->
            Text(
                text = if (numbered) "${index + 1}. $item" else "· $item",
                fontSize = 12.sp,
                lineHeight = 18.sp,
                modifier = Modifier.padding(vertical = 2.dp),
            )
        }
    }
}
