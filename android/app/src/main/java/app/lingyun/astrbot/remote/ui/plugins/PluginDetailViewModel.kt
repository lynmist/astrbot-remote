package app.lingyun.astrbot.remote.ui.plugins

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.lingyun.astrbot.remote.core.api.AstrApi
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
class PluginDetailViewModel @Inject constructor(
    private val store: ProfileStore,
    private val http: OkHttpClient,
) : ViewModel() {

    data class UiState(
        val loading: Boolean = true,
        val plugin: PluginSummary? = null,
        val busy: Boolean = false,
        val message: String? = null,
        val error: String? = null,
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state

    fun load(pluginId: String) {
        viewModelScope.launch {
            val api = ActiveConnection.api(store, http) ?: run {
                _state.update { it.copy(loading = false, error = "还没有可用的连接") }
                return@launch
            }
            val result = runCatching { api.plugins() }
            val plugin = result.getOrNull()?.firstOrNull { it.name == pluginId }
            _state.update {
                it.copy(
                    loading = false,
                    plugin = plugin,
                    error = if (plugin == null) "找不到这个插件" else null,
                )
            }
        }
    }

    fun update(pluginId: String) {
        action(pluginId, "已开始更新") { api -> api.updatePlugin(pluginId) }
    }

    fun reload(pluginId: String) {
        action(pluginId, "已重载") { api -> api.reloadPlugin(pluginId) }
    }

    private fun action(
        pluginId: String,
        okMessage: String,
        block: suspend (AstrApi) -> Unit,
    ) {
        if (_state.value.busy) return
        viewModelScope.launch {
            _state.update { it.copy(busy = true, message = null, error = null) }
            val api = ActiveConnection.api(store, http) ?: return@launch
            try {
                block(api)
                _state.update { it.copy(busy = false, message = okMessage) }
                load(pluginId)
            } catch (e: AstrException) {
                _state.update { it.copy(busy = false, error = e.message ?: "操作失败") }
            }
        }
    }
}

@HiltViewModel
class PluginDocViewModel @Inject constructor(
    private val store: ProfileStore,
    private val http: OkHttpClient,
) : ViewModel() {

    data class UiState(
        val loading: Boolean = true,
        val readme: String? = null,
        val changelog: String? = null,
        val readmeError: String? = null,
        val changelogError: String? = null,
        val error: String? = null,
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state

    fun load(pluginId: String) {
        viewModelScope.launch {
            val api = ActiveConnection.api(store, http) ?: run {
                _state.update { it.copy(loading = false, error = "还没有可用的连接") }
                return@launch
            }

            val readmeResult = runCatching { api.pluginReadme(pluginId) }
            val changelogResult = runCatching { api.pluginChangelog(pluginId) }

            _state.update {
                it.copy(
                    loading = false,
                    readme = readmeResult.getOrNull(),
                    readmeError = readmeResult.exceptionOrNull()?.message,
                    changelog = changelogResult.getOrNull(),
                    changelogError = changelogResult.exceptionOrNull()?.message,
                )
            }
        }
    }
}
