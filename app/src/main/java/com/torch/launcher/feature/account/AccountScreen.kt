package com.torch.launcher.feature.account

import com.torch.launcher.core.account.MicrosoftAuth.Progress

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.torch.launcher.R
import androidx.compose.ui.unit.sp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.torch.launcher.core.AppGraph
import com.torch.launcher.core.account.Account
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AccountUi(
    val accounts: List<Account> = emptyList(),
    val selectedId: String? = null,
    val deviceCode: String? = null,
    val verifyUrl: String? = null,
    val busy: Boolean = false,
    val status: String = "",
    val error: String? = null,
) {
    val selected: Account? get() = accounts.firstOrNull { it.id == selectedId } ?: accounts.firstOrNull()
}

class AccountViewModel(app: Application) : AndroidViewModel(app) {

    private val _state = MutableStateFlow(AccountUi())
    val state: StateFlow<AccountUi> = _state.asStateFlow()

    init { reload() }

    fun reload() {
        val store = AppGraph.accounts
        val list = store.accounts()
        _state.update {
            it.copy(accounts = list, selectedId = store.selected()?.id ?: list.firstOrNull()?.id)
        }
    }

    fun select(account: Account) {
        AppGraph.accounts.select(account.id)
        _state.update { it.copy(selectedId = account.id) }
    }

    fun remove(account: Account) {
        AppGraph.accounts.remove(account.id)
        reload()
    }

    fun addOffline(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        if (trimmed.length > 16) {
            _state.update { it.copy(error = "名字最长 16 个字符") }
            return
        }
        AppGraph.accounts.addOffline(trimmed)
        reload()
        _state.update { it.copy(status = "已添加离线账号 $trimmed") }
    }

    fun loginMicrosoft() {
        if (_state.value.busy) return
        viewModelScope.launch {
            _state.update { it.copy(busy = true, error = null, status = "正在申请验证码") }
            AppGraph.microsoftAuth.login().collect { p ->
                when (p) {
                    is Progress.AwaitingUser -> _state.update {
                        it.copy(
                            deviceCode = p.code.userCode,
                            verifyUrl = p.code.verificationUri,
                            status = "在浏览器打开链接并输入验证码",
                        )
                    }
                    is Progress.Polling -> _state.update {
                        it.copy(status = "等待授权（第 ${p.attempt} 次）")
                    }
                    is Progress.Done -> {
                        AppGraph.accounts.upsert(p.account)
                        reload()
                        _state.update {
                            it.copy(
                                busy = false,
                                deviceCode = null,
                                verifyUrl = null,
                                status = "已登录 ${p.account.name}",
                            )
                        }
                    }
                    is Progress.Failed -> _state.update {
                        it.copy(busy = false, deviceCode = null, error = p.reason)
                    }
                }
            }
        }
    }

    fun loginAuthlib(server: String, user: String, pass: String) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true, error = null, status = "正在登录") }
            try {
                val info = AppGraph.authlibAuth.probe(server)
                val result = AppGraph.authlibAuth.login(
                    info.url, user, pass, AppGraph.accounts.newClientToken(),
                )
                AppGraph.accounts.upsert(result.account)
                reload()
                _state.update { it.copy(busy = false, status = "已登录 ${result.account.name}（${info.name}）") }
            } catch (t: Throwable) {
                _state.update { it.copy(busy = false, error = t.message ?: "登录失败") }
            }
        }
    }

    fun clearError() = _state.update { it.copy(error = null) }
}

@Composable
fun AccountScreen(onBack: () -> Unit, showBack: Boolean = true, vm: AccountViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    var addDialog by remember { mutableStateOf(false) }
    var offlineName by remember { mutableStateOf("") }
    var showAuthlib by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        AccountHeader(showBack = showBack, onBack = onBack, onAdd = { addDialog = true })
        AccountListPane(state = state, onSelect = vm::select, onDelete = vm::remove)
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        AccountDetailPane(state = state, onOpenLink = { openUrl(ctx, it) })
    }

    if (addDialog) {
        AddAccountDialog(
            offlineName = offlineName,
            onNameChange = { offlineName = it },
            onMicrosoft = {
                addDialog = false
                vm.loginMicrosoft()
            },
            onAuthlib = {
                addDialog = false
                showAuthlib = true
            },
            onAddOffline = {
                vm.addOffline(offlineName)
                offlineName = ""
                addDialog = false
            },
            onClose = { addDialog = false },
        )
    }

    if (showAuthlib) {
        AuthlibDialog(
            onDismiss = { showAuthlib = false },
            onSubmit = { server, user, pass ->
                showAuthlib = false
                vm.loginAuthlib(server, user, pass)
            },
        )
    }
}

@Composable
private fun AccountHeader(showBack: Boolean, onBack: () -> Unit, onAdd: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = if (showBack) 4.dp else 20.dp, end = 8.dp, top = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showBack) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back))
            }
        }
        Text(
            stringResource(R.string.account_title),
            fontSize = 19.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onAdd) {
            Icon(Icons.Filled.Add, stringResource(R.string.account_add))
        }
    }
}

@Composable
private fun ColumnScope.AccountListPane(
    state: AccountUi,
    onSelect: (Account) -> Unit,
    onDelete: (Account) -> Unit,
) {
    Column(Modifier.fillMaxWidth().heightIn(max = 216.dp).padding(horizontal = 12.dp)) {
        if (state.accounts.isEmpty()) {
            Box(Modifier.fillMaxWidth().padding(vertical = 24.dp), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.account_empty), color = MaterialTheme.colorScheme.outline)
            }
            return@Column
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            items(state.accounts, key = { it.id + it.type }) { acc ->
                AccountRow(
                    account = acc,
                    selected = acc.id == state.selected?.id && acc.type == state.selected?.type,
                    onClick = { onSelect(acc) },
                    onDelete = { onDelete(acc) },
                )
            }
        }
    }
}

@Composable
private fun ColumnScope.AccountDetailPane(state: AccountUi, onOpenLink: (String) -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .weight(1f)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 12.dp)
    ) {
        val selected = state.selected
        if (selected != null) {
            Detail(acc = selected)
        } else {
            Text(stringResource(R.string.account_pick_hint), color = MaterialTheme.colorScheme.outline)
        }

        if (state.status.isNotBlank()) {
            Spacer(Modifier.height(16.dp))
            Text(state.status, fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
        }
        state.error?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, fontSize = 13.sp, color = MaterialTheme.colorScheme.error)
        }
        state.deviceCode?.let { code ->
            Spacer(Modifier.height(16.dp))
            DeviceCodeRow(code = code, busy = state.busy) {
                onOpenLink(state.verifyUrl ?: "https://microsoft.com/link")
            }
        }
    }
}

@Composable
private fun DeviceCodeRow(code: String, busy: Boolean, onOpen: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            code,
            fontSize = 34.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 6.sp,
        )
        Spacer(Modifier.width(16.dp))
        Button(onClick = onOpen) {
            Icon(Icons.Filled.OpenInBrowser, null, Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.account_open))
        }
        if (busy) {
            Spacer(Modifier.width(16.dp))
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
        }
    }
}

@Composable
private fun AddAccountDialog(
    offlineName: String,
    onNameChange: (String) -> Unit,
    onMicrosoft: () -> Unit,
    onAuthlib: () -> Unit,
    onAddOffline: () -> Unit,
    onClose: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.account_add)) },
        text = {
            Column {
                TextButton(onClick = onMicrosoft) { Text(stringResource(R.string.account_ms)) }
                HorizontalDivider()
                TextButton(onClick = onAuthlib) { Text(stringResource(R.string.account_authlib)) }
                HorizontalDivider()
                OutlinedTextField(
                    value = offlineName,
                    onValueChange = onNameChange,
                    label = { Text(stringResource(R.string.account_offline_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
                TextButton(onClick = onAddOffline) { Text(stringResource(R.string.account_offline_add)) }
            }
        },
        confirmButton = {
            TextButton(onClick = onClose) { Text(stringResource(R.string.action_close)) }
        },
    )
}

@Composable
private fun AccountRow(
    account: Account,
    selected: Boolean,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (selected) MaterialTheme.colorScheme.secondaryContainer
                else Color.Transparent
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(36.dp).clip(CircleShape)
                .background(if (account.isOnline) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.outline),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                account.name.take(1).uppercase(),
                color = MaterialTheme.colorScheme.onPrimary,
                fontWeight = FontWeight.Medium,
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(account.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                when (account.type) {
                    Account.Type.Microsoft -> "微软"
                    Account.Type.Authlib -> "第三方"
                    Account.Type.Offline -> "离线"
                },
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.outline,
            )
        }
        IconButton(onClick = onDelete) {
            Icon(Icons.Filled.Delete, "删除", Modifier.size(18.dp), tint = MaterialTheme.colorScheme.outline)
        }
    }
}

@Composable
private fun Detail(acc: Account) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Filled.AccountCircle, null,
                Modifier.size(56.dp), tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.width(16.dp))
            Column {
                Text(acc.name, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                Text(acc.uuidDashed, fontSize = 12.sp, fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.outline)
            }
        }
        Spacer(Modifier.height(20.dp))

        InfoLine("类型", when (acc.type) {
            Account.Type.Microsoft -> "微软账号"
            Account.Type.Authlib -> "第三方（${acc.authServer}）"
            Account.Type.Offline -> "离线模式"
        })
        InfoLine("令牌", when {
            !acc.isOnline -> "不需要"
            acc.accessToken.isBlank() -> "未获取"
            acc.isExpired -> "已过期，启动时自动续"
            else -> "有效"
        })
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row(Modifier.padding(vertical = 5.dp)) {
        Text(label, Modifier.width(88.dp), fontSize = 13.sp, color = MaterialTheme.colorScheme.outline)
        Text(value, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun AuthlibDialog(onDismiss: () -> Unit, onSubmit: (String, String, String) -> Unit) {
    var server by remember { mutableStateOf("") }
    var user by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.account_authlib_title)) },
        text = {
            Column {
                OutlinedTextField(
                    value = server, onValueChange = { server = it },
                    label = { Text(stringResource(R.string.account_authlib_server)) },
                    placeholder = { Text("https://littleskin.cn/api/yggdrasil") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = user, onValueChange = { user = it },
                    label = { Text(stringResource(R.string.account_authlib_user)) }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = pass, onValueChange = { pass = it },
                    label = { Text(stringResource(R.string.account_authlib_pass)) }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = server.isNotBlank() && user.isNotBlank() && pass.isNotBlank(),
                onClick = { onSubmit(server, user, pass) },
            ) { Text(stringResource(R.string.account_login)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

private fun openUrl(ctx: android.content.Context, url: String) {
    runCatching {
        ctx.startActivity(
            android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}
