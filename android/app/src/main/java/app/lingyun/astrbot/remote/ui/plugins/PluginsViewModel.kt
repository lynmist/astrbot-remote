package app.lingyun.astrbot.remote.ui.plugins

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.lingyun.astrbot.remote.core.api.PluginSummary
import app.lingyun.astrbot.remote.core.conn.ActiveConnection
import app.lingyun.astrbot.remote.core.net.AstrBaseUrl
import app.lingyun.astrbot.remote.core.net.AstrException
import app.lingyun.astrbot.remote.core.net.FileUploader
import app.lingyun.astrbot.remote.core.net.PinnedTls
import app.lingyun.astrbot.remote.core.profile.ProfileStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import javax.inject.Inject

@HiltViewModel
class PluginsViewModel @Inject constructor(
    private val store: ProfileStore,
    private val http: OkHttpClient,
) : ViewModel() {

    data class UiState(
        val rows: List<PluginSummary> = emptyList(),
        val loading: Boolean = true,
        val locked: Boolean = false,
        val error: String? = null,
        val message: String? = null,
        val installing: Boolean = false,
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state

    private val toggling = MutableStateFlow<Set<String>>(emptySet())

    fun refresh() {
        viewModelScope.launch {
            val api = ActiveConnection.api(store, http)
            if (api == null) {
                _state.update { it.copy(loading = false, error = "还没有可用的连接") }
                return@launch
            }
            val result = runCatching { api.plugins() }
            val plugins = result.getOrNull()
            if (plugins == null) {
                val failure = result.exceptionOrNull()
                _state.update {
                    it.copy(
                        loading = false,
                        locked = failure is AstrException.Forbidden || failure is AstrException.Unauthorized,
                        error = if (failure is AstrException.Forbidden) null else failure?.message ?: "读取失败",
                    )
                }
                return@launch
            }
            _state.update { it.copy(rows = plugins, loading = false, locked = false, error = null) }
        }
    }

    /** 本地 ZIP 安装：multipart 上传后服务端会落盘并尝试加载，成功刷新列表。 */
    fun installZip(bytes: ByteArray, filename: String) {
        if (_state.value.installing) return
        _state.update { it.copy(installing = true, message = "正在安装 $filename…") }
        viewModelScope.launch {
            val profile = ActiveConnection.profile(store)
            if (profile == null) {
                _state.update { it.copy(installing = false, message = "还没有可用的连接") }
                return@launch
            }
            val base = runCatching { AstrBaseUrl.parse(profile.baseUrl) }.getOrNull()
            if (base == null) {
                _state.update { it.copy(installing = false, message = "连接地址无效") }
                return@launch
            }
            runCatching {
                FileUploader(PinnedTls.client(http, profile.certFingerprint))
                    .uploadPluginZip(base, ActiveConnection.authHeaders(profile), bytes, filename)
            }.onSuccess { message ->
                _state.update { it.copy(installing = false, message = message) }
                refresh()
            }.onFailure { error ->
                _state.update { it.copy(installing = false, message = error.message ?: "安装失败") }
            }
        }
    }

    fun toggle(plugin: PluginSummary, enabled: Boolean) {
        if (plugin.name in toggling.value) return
        toggling.update { it + plugin.name }
        _state.update { current ->
            current.copy(rows = current.rows.map { if (it.name == plugin.name) it.copy(activated = enabled) else it })
        }
        viewModelScope.launch {
            try {
                val api = ActiveConnection.api(store, http) ?: return@launch
                api.setPluginEnabled(plugin.name, enabled)
                _state.update { it.copy(message = "${plugin.title} 已${if (enabled) "启用" else "停用"}") }
                refresh()
            } catch (e: AstrException) {
                _state.update { current ->
                    current.copy(
                        rows = current.rows.map {
                            if (it.name == plugin.name) it.copy(activated = plugin.activated) else it
                        },
                        message = e.message ?: "切换失败",
                    )
                }
            } finally {
                toggling.update { it - plugin.name }
            }
        }
    }
}
