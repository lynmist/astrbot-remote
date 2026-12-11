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

/** 单个配置档的内容编辑：读 `{config}`，保存时整份 config 回传。 */
@HiltViewModel
class ConfigProfileDetailViewModel @Inject constructor(
    store: ProfileStore,
    http: OkHttpClient,
) : ConnectionAwareViewModel(store, http) {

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
            val loaded = apiCall { requireApi().configProfile(id) }
            _state.update { current ->
                loaded.fold(
                    onSuccess = { payload ->
                        current.copy(
                            text = pretty(payload.config),
                            loading = false,
                            editing = false,
                            error = null,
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
            requireApi().saveConfigProfile(current.id, config)
            _state.update {
                it.copy(saving = false, editing = false, message = "已保存 ${current.id}")
            }
            load(current.id)
        }
    }

    private fun pretty(config: JsonObject): String =
        runCatching { PRETTY.encodeToString(JsonObject.serializer(), config) }.getOrElse { "{}" }

    private companion object {
        val PRETTY = Json { prettyPrint = true }
    }
}
