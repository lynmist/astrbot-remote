package app.lingyun.astrbot.remote.ui.plugins

import androidx.lifecycle.viewModelScope
import app.lingyun.astrbot.remote.core.api.AstrApi
import app.lingyun.astrbot.remote.core.api.JsonTree
import app.lingyun.astrbot.remote.core.conn.ActiveConnection
import app.lingyun.astrbot.remote.core.net.AstrBaseUrl
import app.lingyun.astrbot.remote.core.net.FileUploader
import app.lingyun.astrbot.remote.core.net.PinnedTls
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
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import okhttp3.OkHttpClient
import javax.inject.Inject

@HiltViewModel
class PluginConfigViewModel @Inject constructor(
    store: ProfileStore,
    http: OkHttpClient,
) : ConnectionAwareViewModel(store, http) {

    data class FileDialog(
        val keyPath: List<String>,
        val files: List<String> = emptyList(),
        val selected: List<String> = emptyList(),
        val loading: Boolean = true,
        val uploading: Boolean = false,
        val error: String? = null,
    )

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
        val fileDialog: FileDialog? = null,
        val saving: Boolean = false,
        val message: String? = null,
        val error: String? = null,
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state

    fun load(pluginId: String) {
        viewModelScope.launch {
            val api = apiCall { requireApi() }.getOrElse { failure ->
                _state.update { it.copy(loading = false, error = failure.displayMessage("读取失败")) }
                return@launch
            }
            val payload = apiCall { api.pluginConfig(pluginId) }.getOrElse { failure ->
                _state.update { it.copy(loading = false, error = failure.displayMessage("读取失败")) }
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
            apiCall { api.providers() }.getOrElse { emptyList() }.map { provider ->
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
            apiCall { api.activeUmos() }.getOrNull()?.let { payload ->
                payload.umos.map { umo -> PickerOption(umo, payload.labelOf(umo)) }
            } ?: emptyList()
        } else {
            emptyList()
        }
        val senders = if (specials.contains("sender_id")) {
            apiCall { api.sessionSenders() }.getOrElse { emptyList() }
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

    // ---- file 字段：服务端有独立的 config-files 上传/删除接口，配置里只存相对路径 ----

    fun openFiles(keyPath: List<String>) {
        val current = _state.value
        if (current.pluginId.isBlank()) return
        val selected = JsonTree.stringsOf(JsonTree.get(current.config, keyPath))
        _state.update {
            it.copy(
                fileDialog = FileDialog(
                    keyPath = keyPath,
                    selected = selected,
                    loading = true,
                ),
            )
        }
        viewModelScope.launch {
            val loaded = apiCall { requireApi().pluginConfigFiles(current.pluginId, keyPath.joinToString(".")) }
            _state.update { state ->
                val dialog = state.fileDialog ?: return@update state
                loaded.fold(
                    onSuccess = { files ->
                        state.copy(fileDialog = dialog.copy(loading = false, files = files, error = null))
                    },
                    onFailure = { failure ->
                        state.copy(
                            fileDialog = dialog.copy(
                                loading = false,
                                files = emptyList(),
                                error = failure.displayMessage("读取失败"),
                            ),
                        )
                    },
                )
            }
        }
    }

    /** 勾选/取消就是把路径写回 config；文件本身仍在服务端。 */
    fun toggleFile(path: String, checked: Boolean) {
        _state.update { state ->
            val dialog = state.fileDialog ?: return@update state
            val selected = if (checked) (dialog.selected + path).distinct() else dialog.selected - path
            state.copy(
                fileDialog = dialog.copy(selected = selected),
                config = JsonTree.set(
                    state.config,
                    dialog.keyPath,
                    buildJsonArray { selected.forEach { add(JsonPrimitive(it)) } },
                ),
            )
        }
    }

    fun deleteFile(path: String) {
        val current = _state.value
        val dialog = current.fileDialog ?: return
        if (dialog.uploading) return
        viewModelScope.launchApi(
            onError = { failure ->
                _state.update {
                    it.copy(fileDialog = it.fileDialog?.copy(error = failure.displayMessage("删除文件失败")))
                }
            },
        ) {
            requireApi().deletePluginConfigFile(current.pluginId, dialog.keyPath.joinToString("."), path)
            _state.update { state ->
                val d = state.fileDialog ?: return@update state
                val selected = d.selected - path
                state.copy(
                    fileDialog = d.copy(files = d.files - path, selected = selected),
                    config = JsonTree.set(
                        state.config,
                        d.keyPath,
                        buildJsonArray { selected.forEach { add(JsonPrimitive(it)) } },
                    ),
                    message = "已删除 $path",
                )
            }
        }
    }

    fun uploadFile(bytes: ByteArray, filename: String) {
        val current = _state.value
        val dialog = current.fileDialog ?: return
        if (dialog.uploading) return
        _state.update { it.copy(fileDialog = it.fileDialog?.copy(uploading = true, error = null)) }
        viewModelScope.launch {
            val profile = ActiveConnection.profile(store)
            if (profile == null) {
                _state.update {
                    it.copy(fileDialog = it.fileDialog?.copy(uploading = false, error = "还没有可用的连接"))
                }
                return@launch
            }
            val base = runCatching { AstrBaseUrl.parse(profile.baseUrl) }.getOrNull()
            if (base == null) {
                _state.update {
                    it.copy(fileDialog = it.fileDialog?.copy(uploading = false, error = "连接地址无效"))
                }
                return@launch
            }
            runCatching {
                FileUploader(PinnedTls.client(http, profile.certFingerprint)).uploadPluginConfigFile(
                    baseUrl = base,
                    headers = ActiveConnection.authHeaders(profile),
                    pluginId = current.pluginId,
                    configKey = dialog.keyPath.joinToString("."),
                    bytes = bytes,
                    filename = filename,
                )
            }.onSuccess { uploaded ->
                _state.update { state ->
                    val d = state.fileDialog ?: return@update state
                    val selected = (d.selected + uploaded).distinct()
                    val files = (d.files + uploaded).distinct()
                    state.copy(
                        fileDialog = d.copy(files = files, selected = selected, uploading = false),
                        config = JsonTree.set(
                            state.config,
                            d.keyPath,
                            buildJsonArray { selected.forEach { add(JsonPrimitive(it)) } },
                        ),
                        message = "已上传 ${uploaded.joinToString()}",
                    )
                }
            }.onFailure { error ->
                _state.update {
                    it.copy(
                        fileDialog = it.fileDialog?.copy(
                            uploading = false,
                            error = error.message ?: "上传失败",
                        ),
                    )
                }
            }
        }
    }

    fun closeFiles() = _state.update { it.copy(fileDialog = null) }

    fun save() {
        val current = _state.value
        if (current.saving || current.pluginId.isBlank()) return
        if (current.configMissing) {
            _state.update { it.copy(error = "服务端没有返回现有配置，保存会把配置清空，已阻止") }
            return
        }
        viewModelScope.launchApi(
            onError = { failure ->
                _state.update { it.copy(saving = false, error = failure.displayMessage("保存失败")) }
            },
        ) {
            _state.update { it.copy(saving = true, error = null, message = null) }
            requireApi().savePluginConfig(current.pluginId, current.config)
            _state.update { it.copy(saving = false, message = "已保存，插件正在热重载") }
        }
    }
}
