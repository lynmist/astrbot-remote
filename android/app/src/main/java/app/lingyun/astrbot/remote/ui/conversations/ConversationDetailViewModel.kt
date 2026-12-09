package app.lingyun.astrbot.remote.ui.conversations

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.lingyun.astrbot.remote.core.api.ConversationDetail
import app.lingyun.astrbot.remote.core.api.JsonTree
import app.lingyun.astrbot.remote.core.conn.ActiveConnection
import app.lingyun.astrbot.remote.core.net.AstrBaseUrl
import app.lingyun.astrbot.remote.core.net.AstrClient
import app.lingyun.astrbot.remote.core.net.FileDownloader
import app.lingyun.astrbot.remote.core.net.PinnedTls
import app.lingyun.astrbot.remote.core.profile.ProfileStore
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.OkHttpClient
import java.io.File
import javax.inject.Inject

/**
 * 对话详情：`history` 是上下文数组的 JSON 字符串，元素形如 `{role, content}`。
 * `content` 可能是字符串，也可能是多模态 part 数组，这里只取其中的 text。
 */
@HiltViewModel
class ConversationDetailViewModel @Inject constructor(
    private val store: ProfileStore,
    private val http: OkHttpClient,
    @ApplicationContext private val context: Context,
) : ViewModel() {

    data class Message(val role: String, val text: String)

    data class UiState(
        val cid: String = "",
        val userId: String = "",
        val title: String = "",
        val source: String = "",
        val messages: List<Message> = emptyList(),
        val loading: Boolean = true,
        val busy: Boolean = false,
        val exporting: Boolean = false,
        val saved: File? = null,
        val error: String? = null,
        val message: String? = null,
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state

    fun load(cid: String, userId: String) {
        _state.update { it.copy(cid = cid, userId = userId, loading = true, error = null) }
        viewModelScope.launch {
            val api = ActiveConnection.api(store, http)
            if (api == null) {
                _state.update { it.copy(loading = false, error = "还没有可用的连接") }
                return@launch
            }
            val result = runCatching { api.conversationDetail(cid, userId) }
            val detail = result.getOrNull()
            if (detail == null) {
                _state.update {
                    it.copy(loading = false, error = result.exceptionOrNull()?.message ?: "读取失败")
                }
                return@launch
            }
            apply(detail)
        }
    }

    private fun apply(detail: ConversationDetail) {
        _state.update {
            it.copy(
                cid = detail.cid.ifBlank { it.cid },
                userId = detail.userId.ifBlank { it.userId },
                title = detail.title?.takeIf { title -> title.isNotBlank() } ?: detail.cid.take(8),
                source = detail.umoInfo?.displayName?.takeIf { name -> name.isNotBlank() }
                    ?: detail.umoInfo?.umo.orEmpty(),
                messages = parseHistory(detail.history),
                loading = false,
                busy = false,
                error = null,
            )
        }
    }

    fun rename(title: String) {
        val current = _state.value
        val value = title.trim()
        if (current.busy || value.isBlank()) return
        _state.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            val api = ActiveConnection.api(store, http)
            if (api == null) {
                _state.update { it.copy(busy = false, error = "还没有可用的连接") }
                return@launch
            }
            try {
                api.renameConversation(current.cid, current.userId, value)
                _state.update { it.copy(busy = false, title = value, message = "已重命名") }
            } catch (e: Exception) {
                _state.update { it.copy(busy = false, error = e.message ?: "重命名失败") }
            }
        }
    }

    /** 单条导出走 JSONL 流：body 里放一个 `{user_id, cid}` 引用。 */
    fun export() {
        val current = _state.value
        if (current.exporting || current.cid.isBlank()) return
        _state.update { it.copy(exporting = true, error = null) }
        viewModelScope.launch {
            val profile = ActiveConnection.profile(store)
            if (profile == null) {
                _state.update { it.copy(exporting = false, error = "还没有可用的连接") }
                return@launch
            }
            val base = runCatching { AstrBaseUrl.parse(profile.baseUrl) }.getOrNull()
            if (base == null) {
                _state.update { it.copy(exporting = false, error = "连接地址无效") }
                return@launch
            }
            val body = AstrClient.json.encodeToString(
                JsonObject.serializer(),
                buildJsonObject {
                    put(
                        "conversations",
                        buildJsonArray {
                            add(
                                buildJsonObject {
                                    put("user_id", JsonPrimitive(current.userId))
                                    put("cid", JsonPrimitive(current.cid))
                                },
                            )
                        },
                    )
                },
            )
            runCatching {
                FileDownloader(PinnedTls.client(http, profile.certFingerprint))
                    .downloadPost(
                        base = base,
                        headers = ActiveConnection.authHeaders(profile),
                        path = "api/v1/conversations/export",
                        body = body,
                        directory = File(context.cacheDir, "exports"),
                        filename = "conversation-${current.cid.take(8)}.jsonl",
                    )
            }.onSuccess { file ->
                _state.update { it.copy(exporting = false, saved = file, message = "已导出") }
            }.onFailure { error ->
                _state.update { it.copy(exporting = false, error = error.message ?: "导出失败") }
            }
        }
    }

    fun dismissSaved() = _state.update { it.copy(saved = null) }

    fun delete(onDeleted: () -> Unit) {        val current = _state.value
        if (current.busy) return
        _state.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            val api = ActiveConnection.api(store, http)
            if (api == null) {
                _state.update { it.copy(busy = false, error = "还没有可用的连接") }
                return@launch
            }
            try {
                api.deleteConversation(current.cid, current.userId)
                onDeleted()
            } catch (e: Exception) {
                _state.update { it.copy(busy = false, error = e.message ?: "删除失败") }
            }
        }
    }

    private fun parseHistory(raw: String?): List<Message> {
        if (raw.isNullOrBlank()) return emptyList()
        val array = runCatching { AstrClient.json.parseToJsonElement(raw) as? JsonArray }
            .getOrNull() ?: return emptyList()

        return array.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            val role = JsonTree.stringOf(obj["role"]).ifBlank { "unknown" }
            val content = obj["content"]
            val text = when (content) {
                is JsonPrimitive -> content.content

                is JsonArray -> content.mapNotNull { part ->
                    val partObj = part as? JsonObject ?: return@mapNotNull null
                    when (JsonTree.stringOf(partObj["type"])) {
                        "text", "input_text", "output_text" -> JsonTree.stringOf(partObj["text"])
                        else -> null
                    }
                }.joinToString("\n")

                else -> {
                    if (obj["tool_calls"] is JsonArray) "[tool_calls]" else ""
                }
            }
            if (text.isBlank()) null else Message(role = role, text = text)
        }
    }
}
