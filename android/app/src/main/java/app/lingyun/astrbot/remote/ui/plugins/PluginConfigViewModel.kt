package app.lingyun.astrbot.remote.ui.plugins

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.lingyun.astrbot.remote.core.api.JsonTree
import app.lingyun.astrbot.remote.core.conn.ActiveConnection
import app.lingyun.astrbot.remote.core.net.AstrException
import app.lingyun.astrbot.remote.core.profile.ProfileStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import okhttp3.OkHttpClient
import javax.inject.Inject

@HiltViewModel
class PluginConfigViewModel @Inject constructor(
    private val store: ProfileStore,
    private val http: OkHttpClient,
) : ViewModel() {

    data class UiState(
        val loading: Boolean = true,
        val pluginId: String = "",
        val fields: List<FieldSpec> = emptyList(),
        val config: JsonObject = JsonObject(emptyMap()),
        val hasSchema: Boolean = false,
        val saving: Boolean = false,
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
            val result = runCatching { api.pluginConfig(pluginId) }
            val payload = result.getOrNull()
            if (payload == null) {
                _state.update {
                    it.copy(loading = false, error = result.exceptionOrNull()?.message ?: "读取失败")
                }
                return@launch
            }

            val schema = payload.schema()
            val fields = schema?.let { FieldSpecs.parse(it) } ?: emptyList()
            _state.update {
                it.copy(
                    loading = false,
                    pluginId = pluginId,
                    fields = fields,
                    config = payload.config ?: JsonObject(emptyMap()),
                    hasSchema = fields.isNotEmpty(),
                )
            }
        }
    }

    fun update(path: List<String>, value: JsonElement) {
        _state.update { it.copy(config = JsonTree.set(it.config, path, value), message = null) }
    }

    fun save() {
        val current = _state.value
        if (current.saving || current.pluginId.isBlank()) return
        viewModelScope.launch {
            _state.update { it.copy(saving = true, error = null, message = null) }
            val api = ActiveConnection.api(store, http) ?: return@launch
            try {
                api.savePluginConfig(current.pluginId, current.config)
                _state.update { it.copy(saving = false, message = "已保存，插件正在热重载") }
            } catch (e: AstrException) {
                _state.update { it.copy(saving = false, error = e.message ?: "保存失败") }
            }
        }
    }
}
