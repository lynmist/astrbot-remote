package app.lingyun.astrbot.remote.ui.mcp

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.lingyun.astrbot.remote.core.api.JsonTree
import app.lingyun.astrbot.remote.core.conn.ActiveConnection
import app.lingyun.astrbot.remote.core.profile.ProfileStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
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
    )

    data class UiState(
        val rows: List<McpRow> = emptyList(),
        val loading: Boolean = true,
        val error: String? = null,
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

                val enabled = (obj["enabled"] as? JsonPrimitive)?.content?.toBooleanStrictOrNull()
                    ?: (obj["enable"] as? JsonPrimitive)?.content?.toBooleanStrictOrNull()

                McpRow(name = name, transport = transport, enabled = enabled)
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
}
