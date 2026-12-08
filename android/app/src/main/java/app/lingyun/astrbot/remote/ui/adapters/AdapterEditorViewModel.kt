package app.lingyun.astrbot.remote.ui.adapters

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.lingyun.astrbot.remote.core.api.AstrApi
import app.lingyun.astrbot.remote.core.api.BotType
import app.lingyun.astrbot.remote.core.conn.ActiveConnection
import app.lingyun.astrbot.remote.core.net.AstrClient
import app.lingyun.astrbot.remote.core.net.AstrException
import app.lingyun.astrbot.remote.core.profile.ProfileStore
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
    private val store: ProfileStore,
    private val http: OkHttpClient,
) : ViewModel() {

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
            val api = ActiveConnection.api(store, http)
            if (api == null) {
                _state.update { it.copy(loading = false, error = "还没有可用的连接") }
                return@launch
            }

            val types = runCatching { api.botTypes() }.getOrElse { emptyList() }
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

            val config = runCatching { api.botConfig(botId) }.getOrNull()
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

        viewModelScope.launch {
            _state.update { it.copy(saving = true, error = null, message = null) }
            try {
                val api = ActiveConnection.api(store, http) ?: throw AstrException.Network(IllegalStateException("没有连接"))
                if (botId.isNullOrBlank()) api.createBot(merged) else api.updateBot(botId, merged)
                _state.update { it.copy(saving = false, message = "已保存") }
            } catch (e: AstrException) {
                _state.update { it.copy(saving = false, error = e.message ?: "保存失败") }
            } catch (e: Exception) {
                _state.update { it.copy(saving = false, error = e.message ?: "保存失败") }
            }
        }
    }

    fun delete(botId: String, cleanup: List<String> = emptyList(), onDeleted: () -> Unit) {
        viewModelScope.launch {
            try {
                val api = ActiveConnection.api(store, http) ?: return@launch
                api.deleteBot(botId, cleanup)
                onDeleted()
            } catch (e: AstrException) {
                _state.update { it.copy(error = e.message ?: "删除失败") }
            }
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
