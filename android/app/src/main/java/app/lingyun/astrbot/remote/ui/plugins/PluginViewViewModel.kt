package app.lingyun.astrbot.remote.ui.plugins

import androidx.lifecycle.viewModelScope
import app.lingyun.astrbot.remote.core.net.AstrException
import app.lingyun.astrbot.remote.core.profile.ProfileStore
import app.lingyun.astrbot.remote.ui.common.ConnectionAwareViewModel
import app.lingyun.astrbot.remote.ui.common.apiCall
import app.lingyun.astrbot.remote.ui.common.displayMessage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import javax.inject.Inject

/**
 * 插件独立页面（`GET /plugins/{id}/views/{name}`）需要的全部东西：
 * 用 `content_path` 加载 HTML，页面的 API 调用走 [http] + [headers]（带证书固定与凭据）。
 * 不把 JWT 塞进 WebView 的 cookie：令牌只走路径和原生桥，泄露面更小。
 *
 * 交互卡片复用同一套宿主：`inlineHtml` 非空时不 loadUrl，而是 `loadDataWithBaseURL`；
 * `target` / `viewId` / `viewData` / `viewRevision` 决定 bridge 的上下文与 `view.action`。
 */
data class PluginPageSession(
    val pluginId: String,
    val pluginTitle: String,
    val viewName: String,
    val viewTitle: String,
    val contentPath: String,
    val baseUrl: HttpUrl,
    val headers: Map<String, String>,
    val http: OkHttpClient,
    val certFingerprint: String?,
    val target: String = "plugin_page",
    val inlineHtml: String? = null,
    val viewId: String? = null,
    val viewData: JsonElement? = null,
    val viewRevision: Int? = null,
    val i18n: JsonObject? = null,
    /** 工作台页面需要知道当前聊天会话；独立页/卡片为 null。 */
    val sessionId: String? = null,
)

@HiltViewModel
class PluginViewViewModel @Inject constructor(
    store: ProfileStore,
    http: OkHttpClient,
) : ConnectionAwareViewModel(store, http) {

    data class UiState(
        val loading: Boolean = true,
        val page: PluginPageSession? = null,
        val error: String? = null,
        /** 每次重新读取入口配置都 +1：令牌可能没变，但页面要重新加载。 */
        val revision: Int = 0,
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state

    fun load(pluginId: String, viewName: String) {
        _state.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            val loaded = apiCall {
                val api = requireApi()
                val pluginTitle = api.plugins().firstOrNull { it.name == pluginId }?.title ?: pluginId
                val entry = api.pluginView(pluginId, viewName)
                val contentPath = entry.contentPath?.takeIf { it.isNotBlank() }
                    ?: throw AstrException.ApiError("插件页面没有内容地址")
                val session = requireSession()
                PluginPageSession(
                    pluginId = pluginId,
                    pluginTitle = pluginTitle,
                    viewName = viewName,
                    viewTitle = entry.displayTitle,
                    contentPath = contentPath,
                    baseUrl = session.baseUrl,
                    headers = session.headers,
                    http = session.http,
                    certFingerprint = session.profile.certFingerprint,
                )
            }
            _state.update { current ->
                loaded.fold(
                    onSuccess = { page ->
                        current.copy(loading = false, page = page, error = null, revision = current.revision + 1)
                    },
                    onFailure = { failure ->
                        current.copy(loading = false, error = failure.displayMessage("读取插件页面失败"))
                    },
                )
            }
        }
    }
}
