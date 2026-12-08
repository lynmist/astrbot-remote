package app.lingyun.astrbot.remote.ui.plugins

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.lingyun.astrbot.remote.core.api.PluginSummary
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
