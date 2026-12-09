package app.lingyun.astrbot.remote.ui.config

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.lingyun.astrbot.remote.core.api.AstrClient
import app.lingyun.astrbot.remote.core.conn.ActiveConnection
import app.lingyun.astrbot.remote.core.profile.ProfileStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import okhttp3.OkHttpClient
import javax.inject.Inject

/**
 * 系统配置：直接编辑整份 JSON。服务端写入时会把 `platform` / `provider` /
 * `provider_sources` 强制换回默认档，所以这里不做字段级表单。
 */
@HiltViewModel
class SystemConfigViewModel @Inject constructor(
    private val store: ProfileStore,
    private val http: OkHttpClient,
) : ViewModel() {

    data class UiState(
        val text: String = "",
        val editing: Boolean = false,
        val loading: Boolean = true,
        val saving: Boolean = false,
        val error: String? = null,
        val message: String? = null,
        val serverTime: String? = null,
        val schemaSections: Int = 0,
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state

    fun load() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            val api = ActiveConnection.api(store, http)
            if (api == null) {
                _state.update { it.copy(loading = false, error = "还没有可用的连接") }
                return@launch
            }
            val result = runCatching { api.systemConfig() }
            val payload = result.getOrNull()
            if (payload == null) {
                _state.update {
                    it.copy(loading = false, error = result.exceptionOrNull()?.message ?: "读取失败")
                }
                return@launch
            }
            _state.update {
                it.copy(
                    text = pretty(payload.config),
                    editing = false,
                    loading = false,
                    error = null,
                    serverTime = payload.serverTime,
                    schemaSections = payload.metadata?.size ?: 0,
                )
            }
        }
    }

    fun startEdit() = _state.update { it.copy(editing = true, message = null) }

    fun cancelEdit() = _state.update { it.copy(editing = false, error = null) }

    fun updateText(value: String) = _state.update { it.copy(text = value) }

    fun save() {
        val current = _state.value
        if (current.saving) return
        val config = runCatching { Json.parseToJsonElement(current.text).jsonObject }.getOrNull()
        if (config == null) {
            _state.update { it.copy(error = "JSON 不合法，还没提交") }
            return
        }

        _state.update { it.copy(saving = true, error = null) }
        viewModelScope.launch {
            val api = ActiveConnection.api(store, http)
            if (api == null) {
                _state.update { it.copy(saving = false, error = "还没有可用的连接") }
                return@launch
            }
            try {
                api.saveSystemConfig(config)
                _state.update {
                    it.copy(saving = false, editing = false, message = "已保存系统配置")
                }
                load()
            } catch (e: Exception) {
                _state.update { it.copy(saving = false, error = e.message ?: "保存失败") }
            }
        }
    }

    private fun pretty(config: JsonObject): String =
        runCatching { PRETTY.encodeToString(JsonObject.serializer(), config) }.getOrElse { "{}" }

    private companion object {
        val PRETTY = Json { prettyPrint = true }
    }
}
