package app.lingyun.astrbot.remote.ui.config

import androidx.lifecycle.viewModelScope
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
    store: ProfileStore,
    http: OkHttpClient,
) : ConnectionAwareViewModel(store, http) {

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
            val loaded = apiCall { requireApi().systemConfig() }
            _state.update { current ->
                loaded.fold(
                    onSuccess = { payload ->
                        current.copy(
                            text = pretty(payload.config),
                            editing = false,
                            loading = false,
                            error = null,
                            serverTime = payload.serverTime,
                            schemaSections = payload.metadata?.size ?: 0,
                        )
                    },
                    onFailure = { failure -> current.copy(loading = false, error = failure.displayMessage("读取失败")) },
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
        viewModelScope.launchApi(
            onError = { failure ->
                _state.update { it.copy(saving = false, error = failure.displayMessage("保存失败")) }
            },
        ) {
            requireApi().saveSystemConfig(config)
            _state.update {
                it.copy(saving = false, editing = false, message = "已保存系统配置")
            }
            load()
        }
    }

    private fun pretty(config: JsonObject): String =
        runCatching { PRETTY.encodeToString(JsonObject.serializer(), config) }.getOrElse { "{}" }

    private companion object {
        val PRETTY = Json { prettyPrint = true }
    }
}
