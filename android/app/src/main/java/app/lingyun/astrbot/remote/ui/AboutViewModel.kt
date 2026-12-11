package app.lingyun.astrbot.remote.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.lingyun.astrbot.remote.BuildConfig
import app.lingyun.astrbot.remote.core.update.LatestRelease
import app.lingyun.astrbot.remote.core.update.UpdateChecker
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import javax.inject.Inject

/** 关于页的更新检查：网络与版本比较放在 VM/core，Compose 只展示。 */
@HiltViewModel
class AboutViewModel @Inject constructor(http: OkHttpClient) : ViewModel() {

    data class UiState(
        val checking: Boolean = false,
        val status: String? = null,
        val latest: LatestRelease? = null,
    )

    private val checker = UpdateChecker(http, "AstrBotRemote/${BuildConfig.VERSION_NAME}")
    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state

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
}
