package app.lingyun.astrbot.remote.ui.plugins

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.lingyun.astrbot.remote.core.api.AstrApi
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
        /** 服务端明确回了 `config:null`：此时保存会把空对象写回去，必须禁止。 */
        val configMissing: Boolean = false,
        val providerOptions: List<PickerOption> = emptyList(),
        val umoOptions: List<PickerOption> = emptyList(),
        val senderOptions: List<PickerOption> = emptyList(),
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
            val loaded = fields.let { attachOptions(it, api) }
            _state.update {
                it.copy(
                    loading = false,
                    pluginId = pluginId,
                    fields = loaded,
                    config = payload.config ?: JsonObject(emptyMap()),
                    hasSchema = fields.isNotEmpty(),
                    configMissing = payload.config == null,
                )
            }
        }
    }

    /**
     * `_special` 选择器需要额外数据源，只加载页面里真正出现的类型：
     * select_provider* → 提供商列表，umo → 活跃会话，sender_id → 会话成员。
     */
    private suspend fun attachOptions(fields: List<FieldSpec>, api: AstrApi): List<FieldSpec> {
        val specials = fields.flatMap { it.flatten() }.mapNotNull { it.special }.toSet()
        val providers = if (specials.any { it.startsWith("select_provider") }) {
            runCatching { api.providers() }.getOrElse { emptyList() }.map { provider ->
                PickerOption(
                    value = provider.id,
                    label = provider.title + provider.providerType.orEmpty().let { type ->
                        if (type.isBlank()) "" else " · $type"
                    },
                    kind = provider.providerType,
                )
            }
        } else {
            emptyList()
        }
        val umos = if (specials.contains("umo")) {
            runCatching { api.activeUmos() }.getOrNull()?.let { payload ->
                payload.umos.map { umo -> PickerOption(umo, payload.labelOf(umo)) }
            } ?: emptyList()
        } else {
            emptyList()
        }
        val senders = if (specials.contains("sender_id")) {
            runCatching { api.sessionSenders() }.getOrElse { emptyList() }
                .map { sender -> PickerOption(sender.senderId, sender.title) }
        } else {
            emptyList()
        }
        _state.update {
            it.copy(providerOptions = providers, umoOptions = umos, senderOptions = senders)
        }
        return attach(fields, providers, umos, senders)
    }

    private fun attach(
        fields: List<FieldSpec>,
        providers: List<PickerOption>,
        umos: List<PickerOption>,
        senders: List<PickerOption>,
    ): List<FieldSpec> = fields.map { spec ->
        spec.copy(
            candidates = when {
                spec.special == "umo" -> umos
                spec.special == "sender_id" -> senders
                spec.special?.startsWith("select_provider") == true -> providers
                else -> emptyList()
            },
            children = attach(spec.children, providers, umos, senders),
        )
    }

    fun update(path: List<String>, value: JsonElement) {
        _state.update { it.copy(config = JsonTree.set(it.config, path, value), message = null) }
    }

    fun save() {
        val current = _state.value
        if (current.saving || current.pluginId.isBlank()) return
        if (current.configMissing) {
            _state.update { it.copy(error = "服务端没有返回现有配置，保存会把配置清空，已阻止") }
            return
        }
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
