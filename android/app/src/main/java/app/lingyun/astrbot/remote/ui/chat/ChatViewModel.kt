package app.lingyun.astrbot.remote.ui.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.lingyun.astrbot.remote.core.api.AstrApi
import app.lingyun.astrbot.remote.core.api.ChatMessage
import app.lingyun.astrbot.remote.core.api.ChatSession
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
