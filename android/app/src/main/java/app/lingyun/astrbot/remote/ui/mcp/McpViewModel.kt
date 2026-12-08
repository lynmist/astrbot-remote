package app.lingyun.astrbot.remote.ui.mcp

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.lingyun.astrbot.remote.core.api.AstrClient
import app.lingyun.astrbot.remote.core.api.JsonTree
import app.lingyun.astrbot.remote.core.conn.ActiveConnection
import app.lingyun.astrbot.remote.core.net.AstrException
import app.lingyun.astrbot.remote.core.profile.ProfileStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import okhttp3.OkHttpClient
import javax.inject.Inject

@HiltViewModel
class McpViewModel @Inject constructor(
    private val store: ProfileStore,
    private val http: OkHttpClient,
) : ViewModel() {

    data class McpRow(
        val name: String,
        val transport: String?,
        val enabled: Boolean?,
        val raw: JsonObject = JsonObject(emptyMap()),
        val toolCount: Int = 0,
        val connected: Boolean = false,
    )

    /** 编辑弹窗：`originalName == null` 表示新建。configText 只放服务器字段，不含 name/active。 */
    data class EditorState(
        val open: Boolean = false,
        val originalName: String? = null,
        val name: String = "",
        val configText: String = "",
        val enabled: Boolean = true,
        val busy: Boolean = false,
        val error: String? = null,
        val notice: String? = null,
    )

    data class UiState(
        val rows: List<McpRow> = emptyList(),
        val loading: Boolean = true,
        val error: String? = null,
        val message: String? = null,
        val editor: EditorState = EditorState(),
        val confirmDelete: String? = null,
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state

    private val toggling = MutableStateFlow<Set<String>>(emptySet())

    fun refresh() {
        viewModelScope.launch {
            val api = ActiveConnection.api(store, http) ?: run {
                _state.update { it.copy(loading = false, error = "还没有可用的连接") }
                return@launch
            }
            val result = runCatching { api.mcpServersRaw() }
            val raw = result.getOrNull()
            if (raw == null) {
                _state.update {
                    it.copy(loading = false, error = result.exceptionOrNull()?.message ?: "读取失败")
                }
                return@launch
            }

            val array = when (raw) {
                is JsonArray -> raw
                is JsonObject -> raw["servers"] as? JsonArray ?: JsonArray(emptyList())
                else -> JsonArray(emptyList())
            }

            val rows = array.mapNotNull { element ->
                val obj = element as? JsonObject ?: return@mapNotNull null
                val name = JsonTree.stringOf(obj["name"])
                    .ifBlank { JsonTree.stringOf(obj["server_name"]) }
                    .ifBlank { JsonTree.stringOf(obj["id"]) }
                if (name.isBlank()) return@mapNotNull null

                val transport = JsonTree.stringOf(obj["transport"])
                    .ifBlank { JsonTree.stringOf(obj["type"]) }
                    .takeIf { it.isNotBlank() }
                    ?: when {
                        obj["url"] != null -> "http"
                        obj["command"] != null -> "stdio"
                        else -> null
                    }

                // 服务端用 active 表示启停；enabled 只是部分老接口的别名。
                val enabled = (obj["active"] as? JsonPrimitive)?.content?.toBooleanStrictOrNull()
                    ?: (obj["enabled"] as? JsonPrimitive)?.content?.toBooleanStrictOrNull()
                    ?: (obj["enable"] as? JsonPrimitive)?.content?.toBooleanStrictOrNull()

                val tools = (obj["tools"] as? JsonArray)?.size ?: 0

                McpRow(
                    name = name,
                    transport = transport,
                    enabled = enabled,
                    raw = obj,
                    toolCount = tools,
                    connected = JsonTree.booleanOf(obj["connected"]),
                )
            }

            _state.update { it.copy(rows = rows, loading = false, error = null) }
        }
    }

    fun toggle(row: McpRow, enabled: Boolean) {
        if (row.name in toggling.value) return
        toggling.update { it + row.name }
        _state.update { current ->
            current.copy(rows = current.rows.map { if (it.name == row.name) it.copy(enabled = enabled) else it })
        }
        viewModelScope.launch {
            try {
                val api = ActiveConnection.api(store, http) ?: return@launch
                api.setMcpEnabled(row.name, enabled)
                refresh()
            } catch (e: Exception) {
                _state.update { current ->
                    current.copy(
                        rows = current.rows.map {
                            if (it.name == row.name) it.copy(enabled = row.enabled) else it
                        },
                        error = e.message ?: "切换失败",
                    )
                }
            } finally {
                toggling.update { it - row.name }
            }
        }
    }

    fun openCreate() {
        _state.update {
            it.copy(
                editor = EditorState(
                    open = true,
                    configText = "{\n  \"url\": \"https://example.com/mcp\"\n}",
                ),
            )
        }
    }

    fun openEdit(row: McpRow) {
        _state.update {
            it.copy(
                editor = EditorState(
                    open = true,
                    originalName = row.name,
                    name = row.name,
                    configText = pretty(stripRuntimeFields(row.raw)),
                    enabled = row.enabled ?: true,
                ),
            )
        }
    }

    fun closeEditor() = _state.update { it.copy(editor = it.editor.copy(open = false)) }

    fun updateEditorName(value: String) =
        _state.update { it.copy(editor = it.editor.copy(name = value, error = null)) }

    fun updateEditorConfig(value: String) =
        _state.update { it.copy(editor = it.editor.copy(configText = value, error = null)) }

    fun updateEditorEnabled(value: Boolean) =
        _state.update { it.copy(editor = it.editor.copy(enabled = value)) }

    fun saveEditor() {
        val editor = _state.value.editor
        if (editor.busy) return
        val name = editor.name.trim()
        if (name.isBlank()) {
            _state.update { it.copy(editor = editor.copy(error = "名称不能为空")) }
            return
        }
        val fields = parseConfig(editor.configText)
        if (fields == null) {
            _state.update { it.copy(editor = editor.copy(error = "配置必须是 JSON 对象")) }
            return
        }

        _state.update { it.copy(editor = editor.copy(busy = true, error = null)) }
        viewModelScope.launch {
            val api = ActiveConnection.api(store, http)
            if (api == null) {
                _state.update { it.copy(editor = editor.copy(busy = false, error = "还没有可用的连接")) }
                return@launch
            }
            try {
                val original = editor.originalName
                if (original == null) {
                    api.createMcpServer(name, fields, editor.enabled)
                } else {
                    api.updateMcpServer(original, name, fields, editor.enabled)
                }
                _state.update {
                    it.copy(editor = EditorState(), message = "已保存 $name")
                }
                refresh()
            } catch (e: AstrException) {
                _state.update { it.copy(editor = it.editor.copy(busy = false, error = e.message ?: "保存失败")) }
            }
        }
    }

    fun testEditor() {
        val editor = _state.value.editor
        val name = editor.originalName ?: editor.name.trim().takeIf { it.isNotBlank() }
        if (name == null) {
            _state.update { it.copy(editor = editor.copy(error = "先保存再测试")) }
            return
        }
        _state.update { it.copy(editor = editor.copy(busy = true, error = null, notice = null)) }
        viewModelScope.launch {
            val api = ActiveConnection.api(store, http)
            if (api == null) {
                _state.update { it.copy(editor = editor.copy(busy = false, error = "还没有可用的连接")) }
                return@launch
            }
            try {
                val data = api.testMcpServer(name)
                val count = (data as? JsonArray)?.size ?: 0
                _state.update {
                    it.copy(editor = it.editor.copy(busy = false, notice = "连接可用 · $count 个工具"))
                }
            } catch (e: AstrException) {
                _state.update { it.copy(editor = it.editor.copy(busy = false, error = e.message ?: "测试失败")) }
            }
        }
    }

    fun askDelete(name: String) = _state.update { it.copy(confirmDelete = name) }

    fun cancelDelete() = _state.update { it.copy(confirmDelete = null) }

    fun delete(name: String) {
        _state.update { it.copy(confirmDelete = null) }
        viewModelScope.launch {
            val api = ActiveConnection.api(store, http) ?: return@launch
            try {
                api.deleteMcpServer(name)
                _state.update { it.copy(message = "已删除 $name", editor = EditorState()) }
                refresh()
            } catch (e: AstrException) {
                _state.update { it.copy(error = e.message ?: "删除失败") }
            }
        }
    }

    private fun stripRuntimeFields(raw: JsonObject): JsonObject = buildJsonObject {
        raw.forEach { (key, value) ->
            if (key !in RUNTIME_FIELDS) put(key, value)
        }
    }

    private fun parseConfig(text: String): JsonObject? = runCatching {
        Json.parseToJsonElement(text).jsonObject
    }.getOrNull()

    private fun pretty(raw: JsonObject): String =
        runCatching { PRETTY.encodeToString(JsonObject.serializer(), raw) }
            .getOrElse { "{}" }

    private companion object {
        val RUNTIME_FIELDS = setOf("name", "active", "connected", "tools", "errlogs", "enabled", "enable")
        val PRETTY = Json { prettyPrint = true }
    }
}
