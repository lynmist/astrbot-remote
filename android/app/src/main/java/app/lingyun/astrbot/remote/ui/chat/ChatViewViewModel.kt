package app.lingyun.astrbot.remote.ui.chat

import androidx.lifecycle.viewModelScope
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
 * 聊天里的交互卡片：`GET /chat/views/{id}` 拿 HTML + 令牌基址 + 快照，
 * 复用插件页的 WebView 宿主（`target = chat_message`，`view.action` 由宿主转发）。
 */
@HiltViewModel
class ChatViewViewModel @Inject constructor(
    store: ProfileStore,
    http: OkHttpClient,
) : ConnectionAwareViewModel(store, http) {

    data class UiState(
        val loading: Boolean = true,
        val page: PluginPageSession? = null,
        val error: String? = null,
        /** 重新读取时 +1，让 WebView 重新加载（快照可能已变）。 */
        val revision: Int = 0,
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state

    fun load(viewId: String) {
        _state.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            val loaded = apiCall {
                val payload = requireApi().chatView(viewId)
                chatViewPage(payload, requireSession(), viewId)
            }
            _state.update { current ->
                loaded.fold(
                    onSuccess = { page ->
                        current.copy(loading = false, page = page, error = null, revision = current.revision + 1)
                    },
                    onFailure = { failure ->
                        current.copy(loading = false, error = failure.displayMessage("读取交互卡片失败"))
                    },
                )
            }
        }
    }
}
