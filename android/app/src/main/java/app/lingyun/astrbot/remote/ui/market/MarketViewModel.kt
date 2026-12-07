package app.lingyun.astrbot.remote.ui.market

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.lingyun.astrbot.remote.core.api.MarketParser
import app.lingyun.astrbot.remote.core.api.MarketPlugin
import app.lingyun.astrbot.remote.core.api.MarketRegistry
import app.lingyun.astrbot.remote.core.conn.ActiveConnection
import app.lingyun.astrbot.remote.core.net.AstrException
import app.lingyun.astrbot.remote.core.profile.ProfileStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import javax.inject.Inject

@HiltViewModel
class MarketViewModel @Inject constructor(
    private val store: ProfileStore,
    private val http: OkHttpClient,
) : ViewModel() {

    data class UiState(
        val loading: Boolean = true,
        val market: MarketRegistry? = null,
        val query: String = "",
        val category: String? = null,
        val installing: String? = null,
        val message: String? = null,
        val error: String? = null,
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state

    fun refresh() {
        viewModelScope.launch {
            val api = ActiveConnection.api(store, http) ?: run {
                _state.update { it.copy(loading = false, error = "还没有可用的连接") }
                return@launch
            }
            _state.update { it.copy(loading = true, error = null) }
            val result = runCatching { api.marketRaw() }
            val raw = result.getOrNull()
            if (raw == null) {
                _state.update {
                    it.copy(loading = false, error = result.exceptionOrNull()?.message ?: "读取市场失败")
                }
                return@launch
            }
            _state.update { it.copy(loading = false, market = MarketParser.parse(raw), error = null) }
        }
    }

    fun setQuery(query: String) {
        _state.update { it.copy(query = query) }
    }

    fun setCategory(categoryId: String?) {
        _state.update { it.copy(category = categoryId) }
    }

    fun install(plugin: MarketPlugin) {
        if (_state.value.installing != null) return
        if (plugin.repo.isNullOrBlank() && plugin.downloadUrl.isNullOrBlank()) {
            _state.update { it.copy(message = "${plugin.title} 没有可用的安装地址") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(installing = plugin.pluginId, message = null) }
            val api = ActiveConnection.api(store, http) ?: return@launch
            try {
                api.installFromMarket(plugin)
                _state.update { it.copy(installing = null, message = "已提交安装 ${plugin.title}") }
            } catch (e: AstrException) {
                _state.update { it.copy(installing = null, message = e.message ?: "安装失败") }
            }
        }
    }
}
