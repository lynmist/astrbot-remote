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

/** 单个配置档的内容编辑：读 `{config}`，保存时整份 config 回传。 */
@HiltViewModel
class ConfigProfileDetailViewModel @Inject constructor(
    private val store: ProfileStore,
    private val http: OkHttpClient,
) : ViewModel() {

    data class UiState(
        val id: String = "",
        val text: String = "",
        val editing: Boolean = false,
        val loading: Boolean = true,
        val saving: Boolean = false,
        val error: String? = null,
        val message: String? = null,
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state

    fun load(id: String) {
        _state.update { it.copy(id = id, loading = true, error = null) }
        viewModelScope.launch {
            val api = ActiveConnection.api(store, http)
            if (api == null) {
                _state.update { it.copy(loading = false, error = "还没有可用的连接") }
                return@launch
            }
            val result = runCatching { api.configProfile(id) }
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
                    loading = false,
                    editing = false,
                    error = null,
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
                api.saveConfigProfile(current.id, config)
                _state.update {
                    it.copy(saving = false, editing = false, message = "已保存 ${current.id}")
                }
                load(current.id)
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
