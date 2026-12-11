package app.lingyun.astrbot.remote.ui.plugins

import androidx.lifecycle.viewModelScope
import app.lingyun.astrbot.remote.core.api.AstrApi
import app.lingyun.astrbot.remote.core.api.PluginSummary
import app.lingyun.astrbot.remote.core.profile.ProfileStore
import app.lingyun.astrbot.remote.ui.common.ConnectionAwareViewModel
import app.lingyun.astrbot.remote.ui.common.apiCall
import app.lingyun.astrbot.remote.ui.common.displayMessage
import app.lingyun.astrbot.remote.ui.common.launchApi
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import javax.inject.Inject

@HiltViewModel
class PluginDetailViewModel @Inject constructor(
    store: ProfileStore,
    http: OkHttpClient,
) : ConnectionAwareViewModel(store, http) {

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
            val loaded = apiCall { requireApi().plugins() }
            _state.update { current ->
                loaded.fold(
                    onSuccess = { plugins ->
                        val plugin = plugins.firstOrNull { it.name == pluginId }
                        current.copy(
                            loading = false,
                            plugin = plugin,
                            error = if (plugin == null) "找不到这个插件" else null,
                        )
                    },
                    onFailure = { failure ->
                        current.copy(loading = false, error = failure.displayMessage("读取失败"))
                    },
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
        viewModelScope.launchApi(
            onError = { failure ->
                _state.update { it.copy(busy = false, error = failure.displayMessage("操作失败")) }
            },
        ) {
            _state.update { it.copy(busy = true, message = null, error = null) }
            block(requireApi())
            _state.update { it.copy(busy = false, message = okMessage) }
            load(pluginId)
        }
    }
}

@HiltViewModel
class PluginDocViewModel @Inject constructor(
    store: ProfileStore,
    http: OkHttpClient,
) : ConnectionAwareViewModel(store, http) {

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
            val api = apiCall { requireApi() }.getOrElse { failure ->
                _state.update { it.copy(loading = false, error = failure.displayMessage("读取失败")) }
                return@launch
            }

            val readmeResult = apiCall { api.pluginReadme(pluginId) }
            val changelogResult = apiCall { api.pluginChangelog(pluginId) }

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
