package app.lingyun.astrbot.remote.ui.chat

import androidx.lifecycle.viewModelScope
import app.lingyun.astrbot.remote.core.net.AstrException
import app.lingyun.astrbot.remote.core.profile.ProfileStore
import app.lingyun.astrbot.remote.ui.common.ConnectionAwareViewModel
import app.lingyun.astrbot.remote.ui.common.apiCall
import app.lingyun.astrbot.remote.ui.common.displayMessage
import app.lingyun.astrbot.remote.ui.plugins.PluginPageSession
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import javax.inject.Inject

/**
 * 工作台页面：入口配置给 `content_path`，页面 target 是 `chat_workbench_with_launcher`，
 * bridge 可以调 api/SSE/上传下载，也可以 `chat:fill` / `chat:send`（通过 [ChatBridge] 交给聊天页）。
 */
@HiltViewModel
class WorkbenchViewViewModel @Inject constructor(
    store: ProfileStore,
    http: OkHttpClient,
    val chatBridge: ChatBridge,
) : ConnectionAwareViewModel(store, http) {

    data class UiState(
        val loading: Boolean = true,
        val page: PluginPageSession? = null,
        val error: String? = null,
        val revision: Int = 0,
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state

    fun load(pluginName: String, viewName: String, sessionId: String) {
        _state.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            val loaded = apiCall {
                val entry = requireApi().workbenchView(pluginName, viewName)
                val contentPath = entry.page.contentPath?.takeIf { it.isNotBlank() }
                    ?: throw AstrException.ApiError("工作台页面没有内容地址")
                val session = requireSession()
                PluginPageSession(
                    pluginId = entry.plugin.name.ifBlank { pluginName },
                    pluginTitle = entry.plugin.title,
                    viewName = entry.page.name.ifBlank { viewName },
                    viewTitle = entry.page.displayTitleLocalized(entry.plugin.i18n),
                    contentPath = contentPath,
                    baseUrl = session.baseUrl,
                    headers = session.headers,
                    http = session.http,
                    certFingerprint = session.profile.certFingerprint,
                    target = "chat_workbench_with_launcher",
                    i18n = entry.plugin.i18n,
                    sessionId = sessionId.takeIf { it.isNotBlank() },
                )
            }
            _state.update { current ->
                loaded.fold(
                    onSuccess = { page ->
                        current.copy(loading = false, page = page, error = null, revision = current.revision + 1)
                    },
                    onFailure = { failure ->
                        current.copy(
                            loading = false,
                            page = null,
                            error = failure.displayMessage("读取工作台页面失败"),
                        )
                    },
                )
            }
        }
    }
}
