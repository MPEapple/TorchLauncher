package com.torch.launcher.feature.account

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.torch.launcher.core.AppGraph
import com.torch.launcher.core.account.Account
import com.torch.launcher.core.account.MicrosoftAuth.Progress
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
