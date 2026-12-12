package app.lingyun.astrbot.remote.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.lingyun.astrbot.remote.BuildConfig
import app.lingyun.astrbot.remote.core.notify.NotifyPrefs
import app.lingyun.astrbot.remote.core.notify.NotifyScheduler
import app.lingyun.astrbot.remote.core.update.LatestRelease
import app.lingyun.astrbot.remote.core.update.UpdateChecker
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import javax.inject.Inject

/** 关于页的更新检查与通知开关：网络、DataStore、WorkManager 都在 VM/core 里。 */
@HiltViewModel
class AboutViewModel @Inject constructor(
    http: OkHttpClient,
    private val notifyPrefs: NotifyPrefs,
    @ApplicationContext private val context: Context,
) : ViewModel() {

    data class UiState(
        val checking: Boolean = false,
        val status: String? = null,
        val latest: LatestRelease? = null,
        val notifyEnabled: Boolean = false,
        val notifyStatus: String? = null,
    )

    private val checker = UpdateChecker(http, "AstrBotRemote/${BuildConfig.VERSION_NAME}")
    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state

    init {
        viewModelScope.launch {
            notifyPrefs.enabled.collect { enabled ->
                _state.update { it.copy(notifyEnabled = enabled) }
            }
        }
    }

    fun check() {
        if (_state.value.checking) return
        _state.update { it.copy(checking = true, status = null) }
        viewModelScope.launch {
            val release = checker.latest()
            _state.update {
                when {
                    release == null -> it.copy(checking = false, status = "检查失败，请检查网络后重试")
                    release.version.isEmpty() -> it.copy(
                        checking = false,
                        latest = null,
                        status = "GitHub 上还没有发布 Release，发布后这里会提示新版本",
                    )
                    else -> it.copy(
                        checking = false,
                        latest = release,
                        status = if (UpdateChecker.isNewer(release.version, BuildConfig.VERSION_NAME)) {
                            "发现新版本 v${release.version} · ${release.publishedAt}"
                        } else {
                            "已是最新（v${BuildConfig.VERSION_NAME}）"
                        },
                    )
                }
            }
        }
    }

    fun setNotifyEnabled(enabled: Boolean) {
        viewModelScope.launch {
            notifyPrefs.setEnabled(enabled)
            NotifyScheduler.sync(context, enabled)
            _state.update {
                it.copy(
                    notifyStatus = if (enabled) {
                        "后台每 15 分钟检查一次：定时任务失败、备份完成、会话新消息"
                    } else {
                        null
                    },
                )
            }
        }
    }
}
