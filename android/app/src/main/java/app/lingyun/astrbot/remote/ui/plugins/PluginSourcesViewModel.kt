package app.lingyun.astrbot.remote.ui.plugins

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.lingyun.astrbot.remote.core.api.PluginSource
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
class PluginSourcesViewModel @Inject constructor(
    private val store: ProfileStore,
    private val http: OkHttpClient,
) : ViewModel() {

    data class UiState(
        val rows: List<PluginSource> = emptyList(),
        val defaultRegistryUrl: String? = null,
        val loading: Boolean = true,
        val locked: Boolean = false,
        val error: String? = null,
        val message: String? = null,
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state

    fun refresh() {
        viewModelScope.launch {
            val api = ActiveConnection.api(store, http) ?: run {
                _state.update { it.copy(loading = false, error = "还没有可用的连接") }
                return@launch
            }
            val result = runCatching { api.pluginSources() }
            val payload = result.getOrNull()
            if (payload == null) {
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
            _state.update {
                it.copy(
                    rows = payload.sources,
                    defaultRegistryUrl = payload.defaultRegistryUrl,
                    loading = false,
                    locked = false,
                    error = null,
                )
            }
        }
    }

    fun add(url: String, name: String) {
        if (url.isBlank()) return
        viewModelScope.launch {
            val api = ActiveConnection.api(store, http) ?: return@launch
            try {
                api.addPluginSource(url.trim(), name.trim().takeIf { it.isNotEmpty() })
                _state.update { it.copy(message = "已添加") }
                refresh()
            } catch (e: AstrException) {
                _state.update { it.copy(message = e.message ?: "添加失败") }
            }
        }
    }

    fun remove(source: PluginSource) {
        viewModelScope.launch {
            val api = ActiveConnection.api(store, http) ?: return@launch
            try {
                api.deletePluginSource(source.id.ifBlank { source.url })
                _state.update { it.copy(message = "已删除") }
                refresh()
            } catch (e: AstrException) {
                _state.update { it.copy(message = e.message ?: "删除失败") }
            }
        }
    }
}
