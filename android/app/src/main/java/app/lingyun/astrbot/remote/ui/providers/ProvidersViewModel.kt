package app.lingyun.astrbot.remote.ui.providers

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.lingyun.astrbot.remote.core.api.ProviderSource
import app.lingyun.astrbot.remote.core.api.ProviderSummary
import app.lingyun.astrbot.remote.core.conn.ActiveConnection
import app.lingyun.astrbot.remote.core.net.AstrException
import app.lingyun.astrbot.remote.core.profile.ProfileStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.OkHttpClient
import javax.inject.Inject

@HiltViewModel
class ProvidersViewModel @Inject constructor(
    private val store: ProfileStore,
    private val http: OkHttpClient,
) : ViewModel() {

    data class SourceRow(
        val source: ProviderSource,
        val count: Int,
        val enabledCount: Int,
    )

    data class UiState(
        val rows: List<SourceRow> = emptyList(),
        val loading: Boolean = true,
        val locked: Boolean = false,
        val error: String? = null,
    )

    data class Detail(
        val sourceId: String = "",
        val source: ProviderSource? = null,
        val providers: List<ProviderSummary> = emptyList(),
        val busyId: String? = null,
        val message: String? = null,
        val models: List<String> = emptyList(),
        val loading: Boolean = true,
        val editing: Boolean = false,
        val baseUrlDraft: String = "",
        val keyDraft: String = "",
        val enabledDraft: Boolean = true,
    )

    /** 新建来源只需要几个通用字段，其它字段按服务端默认值走。 */
    data class CreateState(
        val id: String = "",
        val provider: String = "",
        val type: String = "",
        val baseUrl: String = "",
        val key: String = "",
        val enabled: Boolean = true,
        val busy: Boolean = false,
        val error: String? = null,
    )

    private val _create = MutableStateFlow(CreateState())
    val create: StateFlow<CreateState> = _create

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state

    private val _detail = MutableStateFlow(Detail())
    val detail: StateFlow<Detail> = _detail

    private val toggling = MutableStateFlow<Set<String>>(emptySet())

    fun refresh() {
        viewModelScope.launch {
            val api = ActiveConnection.api(store, http)
            if (api == null) {
                _state.update { it.copy(loading = false, error = "还没有可用的连接") }
                return@launch
            }

            val sourcesResult = runCatching { api.providerSources() }
            val sources = sourcesResult.getOrNull()
            if (sources == null) {
                val failure = sourcesResult.exceptionOrNull()
                _state.update {
                    it.copy(
                        loading = false,
                        locked = failure is AstrException.Forbidden || failure is AstrException.Unauthorized,
                        error = failure?.message ?: "读取失败",
                    )
                }
                return@launch
            }

            val providers = runCatching { api.providers() }.getOrElse { emptyList() }
            val rows = sources.map { source ->
                val mine = providers.filter { it.sourceId == source.id }
                SourceRow(source = source, count = mine.size, enabledCount = mine.count { it.enable })
            }

            _state.update { it.copy(rows = rows, loading = false, locked = false, error = null) }
        }
    }

    fun select(sourceId: String) {
        _detail.update { it.copy(sourceId = sourceId, loading = true) }
        viewModelScope.launch {
            val api = ActiveConnection.api(store, http) ?: return@launch
            val source = runCatching { api.providerSources() }.getOrNull()
                ?.firstOrNull { it.id == sourceId }
            val providers = runCatching { api.providers() }.getOrNull()
                ?.filter { it.sourceId == sourceId }
                ?: emptyList()
            _detail.update {
                it.copy(
                    source = source,
                    providers = providers,
                    loading = false,
                    editing = false,
                    baseUrlDraft = source?.apiBase.orEmpty(),
                    keyDraft = source?.plainKey.orEmpty(),
                    enabledDraft = source?.enable ?: true,
                )
            }
        }
    }

    fun startEditing() {
        _detail.update { current ->
            current.copy(
                editing = true,
                baseUrlDraft = current.source?.apiBase.orEmpty(),
                keyDraft = current.source?.plainKey.orEmpty(),
                enabledDraft = current.source?.enable ?: true,
            )
        }
    }

    fun cancelEditing() {
        _detail.update { it.copy(editing = false) }
    }

    fun updateBaseUrl(value: String) = _detail.update { it.copy(baseUrlDraft = value) }

    fun updateKey(value: String) = _detail.update { it.copy(keyDraft = value) }

    fun updateEnabled(value: Boolean) = _detail.update { it.copy(enabledDraft = value) }

    /** 只改 Base URL / Key / 启用，其余字段从原始记录原样带回。 */
    fun saveSource() {
        val current = _detail.value
        val source = current.source ?: return
        if (current.busyId == "save") return

        val merged = buildJsonObject {
            source.raw.forEach { (key, value) -> put(key, value) }
            put("api_base", JsonPrimitive(current.baseUrlDraft.trim()))
            put(
                "key",
                buildJsonArray {
                    current.keyDraft.trim().takeIf { it.isNotEmpty() }?.let { add(JsonPrimitive(it)) }
                },
            )
            put("enable", JsonPrimitive(current.enabledDraft))
        }

        viewModelScope.launch {
            _detail.update { it.copy(busyId = "save", message = null) }
            val api = ActiveConnection.api(store, http) ?: return@launch
            try {
                api.updateProviderSource(source.id, merged)
                _detail.update { it.copy(busyId = null, message = "已保存 ${source.id}") }
                select(source.id)
            } catch (e: AstrException) {
                _detail.update { it.copy(busyId = null, message = e.message ?: "保存失败") }
            }
        }
    }

    fun updateCreateId(value: String) = _create.update { it.copy(id = value, error = null) }

    fun updateCreateProvider(value: String) = _create.update { it.copy(provider = value, error = null) }

    fun updateCreateType(value: String) = _create.update { it.copy(type = value, error = null) }

    fun updateCreateBaseUrl(value: String) = _create.update { it.copy(baseUrl = value, error = null) }

    fun updateCreateKey(value: String) = _create.update { it.copy(key = value, error = null) }

    fun updateCreateEnabled(value: Boolean) = _create.update { it.copy(enabled = value) }

    /** 来源 id 是主键，必须自己填；provider/type 至少要有一个，否则服务端不知道怎么解析。 */
    fun submitCreate(onCreated: () -> Unit) {
        val current = _create.value
        if (current.busy) return
        val id = current.id.trim()
        if (id.isBlank()) {
            _create.update { it.copy(error = "id 不能为空") }
            return
        }
        if (current.provider.isBlank() && current.type.isBlank()) {
            _create.update { it.copy(error = "provider 和 type 至少填一个") }
            return
        }

        val config = buildJsonObject {
            put("id", JsonPrimitive(id))
            put("enable", JsonPrimitive(current.enabled))
            current.provider.trim().takeIf { it.isNotEmpty() }?.let { put("provider", JsonPrimitive(it)) }
            current.type.trim().takeIf { it.isNotEmpty() }?.let { put("type", JsonPrimitive(it)) }
            put("api_base", JsonPrimitive(current.baseUrl.trim()))
            put(
                "key",
                buildJsonArray {
                    current.key.trim().takeIf { it.isNotEmpty() }?.let { add(JsonPrimitive(it)) }
                },
            )
        }

        viewModelScope.launch {
            _create.update { it.copy(busy = true, error = null) }
            val api = ActiveConnection.api(store, http)
            if (api == null) {
                _create.update { it.copy(busy = false, error = "还没有可用的连接") }
                return@launch
            }
            try {
                api.createProviderSource(config)
                _create.update { it.copy(busy = false) }
                onCreated()
            } catch (e: AstrException) {
                _create.update { it.copy(busy = false, error = e.message ?: "新建失败") }
            }
        }
    }

    fun deleteSource(source: ProviderSource, onDeleted: () -> Unit) {
        viewModelScope.launch {
            _detail.update { it.copy(busyId = "delete", message = null) }
            val api = ActiveConnection.api(store, http) ?: return@launch
            try {
                api.deleteProviderSource(source.id)
                _detail.update { it.copy(busyId = null) }
                onDeleted()
            } catch (e: AstrException) {
                _detail.update { it.copy(busyId = null, message = e.message ?: "删除失败") }
            }
        }
    }

    fun toggle(provider: ProviderSummary, enabled: Boolean) {        if (provider.id in toggling.value) return
        toggling.update { it + provider.id }
        val previous = provider.enable
        _detail.update { current ->
            current.copy(
                providers = current.providers.map {
                    if (it.id == provider.id) it.copy(enable = enabled) else it
                },
            )
        }
        viewModelScope.launch {
            try {
                val api = ActiveConnection.api(store, http) ?: return@launch
                api.setProviderEnabled(provider.id, enabled)
                _detail.update { it.copy(message = "${provider.title} 已${if (enabled) "启用" else "停用"}") }
                refresh()
            } catch (e: AstrException) {
                _detail.update { current ->
                    current.copy(
                        providers = current.providers.map {
                            if (it.id == provider.id) it.copy(enable = previous) else it
                        },
                        message = e.message ?: "切换失败",
                    )
                }
            } finally {
                toggling.update { it - provider.id }
            }
        }
    }

    /** 删除模型条目本身（不是来源）；来源里的其它模型不受影响。 */
    fun deleteProvider(provider: ProviderSummary) {
        if (_detail.value.busyId != null) return
        _detail.update { it.copy(busyId = provider.id, message = null) }
        viewModelScope.launch {
            val api = ActiveConnection.api(store, http)
            if (api == null) {
                _detail.update { it.copy(busyId = null, message = "还没有可用的连接") }
                return@launch
            }
            try {
                api.deleteProvider(provider.id)
                _detail.update {
                    it.copy(
                        busyId = null,
                        providers = it.providers.filterNot { row -> row.id == provider.id },
                        message = "已删除 ${provider.title}",
                    )
                }
                refresh()
            } catch (e: AstrException) {
                _detail.update { it.copy(busyId = null, message = e.message ?: "删除失败") }
            }
        }
    }

    fun test(provider: ProviderSummary) {        viewModelScope.launch {
            _detail.update { it.copy(busyId = provider.id, message = "正在测试 ${provider.title}…") }
            val api = ActiveConnection.api(store, http) ?: return@launch
            val message = try {
                val result = api.testProvider(provider.id)
                if (result.available) {
                    "${provider.title} 可用"
                } else {
                    "${provider.title} 不可用：${result.error ?: result.status}"
                }
            } catch (e: AstrException) {
                e.message ?: "测试失败"
            }
            _detail.update { it.copy(busyId = null, message = message) }
        }
    }

    fun pullModels(source: ProviderSource) {        viewModelScope.launch {
            _detail.update { it.copy(busyId = "models", message = null) }
            val api = ActiveConnection.api(store, http) ?: return@launch
            try {
                val models = api.sourceModels(source.id)
                val message = if (models.isEmpty()) {
                    "这个来源没有返回模型列表"
                } else {
                    "拉到 ${models.size} 个模型"
                }
                _detail.update { it.copy(busyId = null, models = models, message = message) }
            } catch (e: AstrException) {
                _detail.update { it.copy(busyId = null, message = e.message ?: "拉取失败") }
            } finally {
                _detail.update { it.copy(busyId = null) }
            }
        }
    }
}
