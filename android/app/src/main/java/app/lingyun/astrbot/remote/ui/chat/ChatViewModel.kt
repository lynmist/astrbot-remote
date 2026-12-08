package app.lingyun.astrbot.remote.ui.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.lingyun.astrbot.remote.core.api.AstrApi
import app.lingyun.astrbot.remote.core.api.ChatMessage
import app.lingyun.astrbot.remote.core.api.ChatSession
import app.lingyun.astrbot.remote.core.api.JsonTree
import app.lingyun.astrbot.remote.core.conn.ActiveConnection
import app.lingyun.astrbot.remote.core.net.AstrBaseUrl
import app.lingyun.astrbot.remote.core.net.AstrClient
import app.lingyun.astrbot.remote.core.net.PinnedTls
import app.lingyun.astrbot.remote.core.net.SseClient
import app.lingyun.astrbot.remote.core.profile.ProfileStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import okhttp3.OkHttpClient
import javax.inject.Inject

@HiltViewModel
class ChatViewModel @Inject constructor(
    private val store: ProfileStore,
    private val http: OkHttpClient,
) : ViewModel() {

    data class UiMessage(
        val id: Long,
        val mine: Boolean,
        val sender: String?,
        val text: String,
        val reasoning: String?,
        val tools: List<String>,
    )

    data class UiState(
        val sessions: List<ChatSession> = emptyList(),
        val activeSession: ChatSession? = null,
        val messages: List<UiMessage> = emptyList(),
        val loading: Boolean = true,
        val locked: Boolean = false,
        val error: String? = null,
        val draft: String = "",
        val sending: Boolean = false,
        val streaming: String = "",
        val streamingReasoning: String = "",
        val streamingTools: List<String> = emptyList(),
        val quote: UiMessage? = null,
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state

    fun load() {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, locked = false, error = null) }

            val profile = ActiveConnection.profile(store)
            if (profile == null) {
                _state.update { it.copy(loading = false, error = "还没有可用的连接") }
                return@launch
            }
            if (!profile.hasAdmin) {
                _state.update { it.copy(loading = false, locked = true, sessions = emptyList(), messages = emptyList()) }
                return@launch
            }

            val api = ActiveConnection.api(store, http)
            if (api == null) {
                _state.update { it.copy(loading = false, error = "连接地址无效") }
                return@launch
            }

            val sessionsResult = runCatching { api.chatSessions() }
            val page = sessionsResult.getOrNull()
            if (page == null) {
                _state.update {
                    it.copy(loading = false, error = sessionsResult.exceptionOrNull()?.message ?: "读取会话失败")
                }
                return@launch
            }

            val active = _state.value.activeSession
                ?.takeIf { current -> page.sessions.any { it.id == current.id } }
                ?: page.sessions.firstOrNull()

            _state.update { it.copy(sessions = page.sessions, activeSession = active) }
            if (active != null) loadHistory(api, active) else _state.update { it.copy(loading = false) }
        }
    }

    fun select(session: ChatSession) {
        _state.update { it.copy(activeSession = session, messages = emptyList(), loading = true) }
        viewModelScope.launch {
            val api = ActiveConnection.api(store, http) ?: return@launch
            loadHistory(api, session)
        }
    }

    private suspend fun loadHistory(api: AstrApi, session: ChatSession) {
        val result = runCatching { api.chatSession(session.id) }
        val detail = result.getOrNull()
        if (detail == null) {
            _state.update {
                it.copy(loading = false, error = result.exceptionOrNull()?.message ?: "读取消息失败")
            }
            return
        }
        _state.update {
            it.copy(
                loading = false,
                error = null,
                messages = detail.history.map(::parse),
            )
        }
    }

    fun updateDraft(value: String) {
        _state.update { it.copy(draft = value) }
    }

    fun quote(message: UiMessage) {
        _state.update { it.copy(quote = message) }
    }

    fun clearQuote() {
        _state.update { it.copy(quote = null) }
    }

    fun send() {
        val current = _state.value
        val text = current.draft.trim()
        val session = current.activeSession ?: return
        if (text.isEmpty() || current.sending) return

        _state.update {
            it.copy(
                draft = "",
                sending = true,
                streaming = "",
                streamingReasoning = "",
                streamingTools = emptyList(),
                quote = null,
                error = null,
            )
        }

        viewModelScope.launch {
            val profile = ActiveConnection.profile(store) ?: return@launch
            val base = runCatching { AstrBaseUrl.parse(profile.baseUrl) }.getOrNull() ?: return@launch
            val url = base.resolve("api/v1/chat")?.toString() ?: return@launch
            val quoted = current.quote
            val body = AstrClient.json.encodeToString(
                buildJsonObject {
                    if (quoted == null) {
                        put("message", JsonPrimitive(text))
                    } else {
                        put(
                            "message",
                            buildJsonArray {
                                add(
                                    buildJsonObject {
                                        put("type", JsonPrimitive("plain"))
                                        put("text", JsonPrimitive(text))
                                    },
                                )
                                add(
                                    buildJsonObject {
                                        put("type", JsonPrimitive("reply"))
                                        put("message_id", JsonPrimitive(quoted.id))
                                        put("selected_text", JsonPrimitive(quoted.text.take(200)))
                                    },
                                )
                            },
                        )
                    }
                    put("session_id", JsonPrimitive(session.id))
                },
            )

            try {
                val sse = SseClient(PinnedTls.client(http, profile.certFingerprint))
                sse.post(url, body, ActiveConnection.authHeaders(profile)).collect { payload ->
                    val frame = runCatching {
                        AstrClient.json.parseToJsonElement(payload).jsonObject
                    }.getOrNull() ?: return@collect

                    val type = JsonTree.stringOf(frame["type"])
                    val chain = JsonTree.stringOf(frame["chain_type"])
                    val data = frame["data"]

                    when (type) {
                        "plain" -> {
                            val chunk = JsonTree.stringOf(data)
                            when (chain) {
                                "reasoning" -> _state.update {
                                    it.copy(streamingReasoning = it.streamingReasoning + chunk)
                                }

                                "tool_call" -> {
                                    val name = runCatching {
                                        val obj = AstrClient.json.parseToJsonElement(chunk).jsonObject
                                        JsonTree.stringOf(obj["name"])
                                    }.getOrNull()
                                    if (!name.isNullOrBlank() && name !in _state.value.streamingTools) {
                                        _state.update { it.copy(streamingTools = it.streamingTools + name) }
                                    }
                                }

                                else -> _state.update { it.copy(streaming = it.streaming + chunk) }
                            }
                        }

                        "end" -> {
                            val reply = _state.value.streaming
                            val reasoning = _state.value.streamingReasoning.takeIf { it.isNotBlank() }
                            val tools = _state.value.streamingTools
                            if (reply.isNotBlank()) {
                                _state.update { state ->
                                    state.copy(
                                        messages = state.messages + UiMessage(
                                            id = -System.currentTimeMillis(),
                                            mine = false,
                                            sender = "Bot",
                                            text = reply,
                                            reasoning = reasoning,
                                            tools = tools,
                                        ),
                                    )
                                }
                            }
                            _state.update {
                                it.copy(
                                    sending = false,
                                    streaming = "",
                                    streamingReasoning = "",
                                    streamingTools = emptyList(),
                                )
                            }
                        }

                        "error" -> {
                            val message = runCatching { JsonTree.stringOf((data as JsonObject)["message"]) }.getOrNull()
                            _state.update { it.copy(error = message ?: "生成失败") }
                        }
                    }
                }
            } catch (e: Exception) {
                _state.update { it.copy(error = e.message ?: "发送失败") }
            } finally {
                _state.update { it.copy(sending = false) }
            }
        }
    }

    fun stop() {
        val session = _state.value.activeSession ?: return
        viewModelScope.launch {
            val api = ActiveConnection.api(store, http) ?: return@launch
            runCatching { api.stopChatSession(session.id) }
                .onFailure { error ->
                    _state.update { it.copy(error = error.message ?: "停止失败") }
                }
        }
    }

    fun rename(session: ChatSession, name: String) {
        val value = name.trim()
        if (value.isBlank()) return
        viewModelScope.launch {
            val api = ActiveConnection.api(store, http) ?: return@launch
            runCatching { api.renameChatSession(session.id, value) }
                .onSuccess { refresh() }
                .onFailure { error -> _state.update { it.copy(error = error.message ?: "重命名失败") } }
        }
    }

    fun delete(session: ChatSession) {
        viewModelScope.launch {
            val api = ActiveConnection.api(store, http) ?: return@launch
            runCatching { api.deleteChatSession(session.id) }
                .onSuccess {
                    _state.update {
                        it.copy(
                            sessions = it.sessions.filterNot { s -> s.id == session.id },
                            activeSession = null,
                            messages = emptyList(),
                        )
                    }
                    refresh()
                }
                .onFailure { error -> _state.update { it.copy(error = error.message ?: "删除失败") } }
        }
    }

    private fun parse(message: ChatMessage): UiMessage {
        val content = message.content
        val parts = (content["message"] as? JsonArray).orEmpty()

        val text = parts.joinToString("") { part ->
            val obj = part as? JsonObject ?: return@joinToString ""
            when (JsonTree.stringOf(obj["type"])) {
                "plain", "text" -> JsonTree.stringOf(obj["text"])
                else -> ""
            }
        }

        val think = parts.mapNotNull { part ->
            val obj = part as? JsonObject ?: return@mapNotNull null
            if (JsonTree.stringOf(obj["type"]) != "think") null
            else JsonTree.stringOf(obj["think"]).takeIf { it.isNotBlank() }
        }.joinToString("\n")

        val reasoning = JsonTree.stringOf(content["reasoning"]).takeIf { it.isNotBlank() }
            ?: think.takeIf { it.isNotBlank() }

        val tools = parts.mapNotNull { part ->
            val obj = part as? JsonObject ?: return@mapNotNull null
            if (JsonTree.stringOf(obj["type"]) != "tool_call") return@mapNotNull null
            (obj["tool_calls"] as? JsonArray)?.mapNotNull { call ->
                JsonTree.stringOf((call as? JsonObject)?.get("name")).takeIf { it.isNotBlank() }
            }
        }.flatten()

        return UiMessage(
            id = message.id,
            mine = JsonTree.stringOf(content["type"]) == "user",
            sender = message.senderName,
            text = text,
            reasoning = reasoning,
            tools = tools,
        )
    }
}
