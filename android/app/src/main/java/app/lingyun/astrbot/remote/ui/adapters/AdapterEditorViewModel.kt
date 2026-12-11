package app.lingyun.astrbot.remote.ui.adapters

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
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import okhttp3.OkHttpClient
import javax.inject.Inject

@HiltViewModel
class AdapterEditorViewModel @Inject constructor(
    store: ProfileStore,
    http: OkHttpClient,
) : ConnectionAwareViewModel(store, http) {

    data class TypeOption(
        val type: String,
        val title: String,
        val description: String,
        val defaults: JsonObject?,
    )

    data class UiState(
        val loading: Boolean = true,
        val saving: Boolean = false,
        val types: List<TypeOption> = emptyList(),
        val existing: Boolean = false,
        val botId: String = "",
        val type: String = "",
        val enabled: Boolean = true,
        val configText: String = "",
        val locked: Boolean = false,
        val error: String? = null,
        val message: String? = null,
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state

    fun load(botId: String?) {
        viewModelScope.launch {
            val api = apiCall { requireApi() }.getOrElse { failure ->
                _state.update { it.copy(loading = false, error = failure.displayMessage("读取失败")) }
                return@launch
            }

            val types = apiCall { api.botTypes() }.getOrElse { emptyList() }
            val options = types.map {
                TypeOption(
                    type = it.type,
                    title = it.title,
                    description = it.description,
                    defaults = it.defaultConfig,
                )
            }

            if (botId.isNullOrBlank()) {
                val first = options.firstOrNull()
                _state.update {
                    it.copy(
                        loading = false,
                        types = options,
                        existing = false,
                        type = first?.type.orEmpty(),
                        configText = pretty(first?.defaults),
                    )
                }
                return@launch
            }

            val config = apiCall { api.botConfig(botId) }.getOrNull()
            if (config == null) {
                _state.update {
                    it.copy(loading = false, types = options, error = "读不到这个适配器的配置")
                }
                return@launch
            }

            _state.update {
                it.copy(
                    loading = false,
                    types = options,
                    existing = true,
                    botId = botId,
                    type = config.string("type") ?: "",
                    enabled = config.bool("enable") ?: true,
                    configText = pretty(config),
                )
            }
        }
    }

    /** 切换类型时把 JSON 换成该类型的默认模板，已有内容不覆盖除非模板非空且用户确认过。 */
    fun pickType(option: TypeOption) {
        _state.update {
            it.copy(type = option.type, configText = pretty(option.defaults), message = null)
        }
    }

    fun updateConfig(text: String) {
        _state.update { it.copy(configText = text, error = null) }
    }

    fun setEnabled(enabled: Boolean) {
        _state.update { it.copy(enabled = enabled) }
    }

    fun setId(id: String) {
        _state.update { it.copy(botId = id, error = null) }
    }

    fun save(botId: String?) {
        val current = _state.value
        if (current.saving) return

        val parsed = runCatching { Json.parseToJsonElement(current.configText).jsonObject }.getOrNull()
        if (parsed == null) {
            _state.update { it.copy(error = "配置不是合法的 JSON 对象") }
            return
        }

        val id = (botId ?: current.botId).trim()
        if (id.isBlank()) {
            _state.update { it.copy(error = "请填写适配器 id") }
            return
        }
        if (id.contains('/')) {
            _state.update { it.copy(error = "id 里不能有斜杠，路径会被拆坏") }
            return
        }
        if (current.type.isBlank()) {
            _state.update { it.copy(error = "请选择适配器类型") }
            return
        }

        val merged = buildJsonObject {
            parsed.forEach { (key, value) -> put(key, value) }
            put("id", JsonPrimitive(id))
            put("type", JsonPrimitive(current.type))
            put("enable", JsonPrimitive(current.enabled))
        }

        viewModelScope.launchApi(
            onError = { failure ->
                _state.update { it.copy(saving = false, error = failure.displayMessage("保存失败")) }
            },
        ) {
            _state.update { it.copy(saving = true, error = null, message = null) }
            val api = requireApi()
            if (botId.isNullOrBlank()) api.createBot(merged) else api.updateBot(botId, merged)
            _state.update { it.copy(saving = false, message = "已保存") }
        }
    }

    fun delete(botId: String, cleanup: List<String> = emptyList(), onDeleted: () -> Unit) {
        viewModelScope.launchApi(
            onError = { failure ->
                _state.update { it.copy(error = failure.displayMessage("删除失败")) }
            },
        ) {
            requireApi().deleteBot(botId, cleanup)
            onDeleted()
        }
    }

    private fun pretty(config: JsonObject?): String {
        if (config == null) return "{\n  \"id\": \"\",\n  \"type\": \"\"\n}"
        return runCatching { PRETTY.encodeToString(JsonObject.serializer(), config) }
            .getOrElse { "{ }" }
    }

    private fun JsonObject.string(key: String): String? =
        (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

    private fun JsonObject.bool(key: String): Boolean? =
        (this[key] as? JsonPrimitive)?.takeIf { !it.isString }?.content?.toBooleanStrictOrNull()

    private companion object {
        val PRETTY = Json { prettyPrint = true }
    }
}
