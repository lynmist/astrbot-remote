package app.lingyun.astrbot.remote.ui.chat

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.viewModelScope
import app.lingyun.astrbot.remote.core.api.AstrApi
import app.lingyun.astrbot.remote.core.api.ChatConfig
import app.lingyun.astrbot.remote.core.api.ChatMessage
import app.lingyun.astrbot.remote.core.api.ChatSession
import app.lingyun.astrbot.remote.core.api.JsonTree
import app.lingyun.astrbot.remote.core.conn.ActiveConnection
import app.lingyun.astrbot.remote.core.net.AstrBaseUrl
import app.lingyun.astrbot.remote.core.net.AstrClient
import app.lingyun.astrbot.remote.core.net.AttachmentImages
import app.lingyun.astrbot.remote.core.net.FileUploader
import app.lingyun.astrbot.remote.core.net.PinnedTls
import app.lingyun.astrbot.remote.core.net.SseClient
import app.lingyun.astrbot.remote.core.notify.NotifyPrefs
import app.lingyun.astrbot.remote.core.profile.ProfileStore
import app.lingyun.astrbot.remote.ui.common.ConnectionAwareViewModel
import app.lingyun.astrbot.remote.ui.common.NO_CONNECTION
import app.lingyun.astrbot.remote.ui.common.apiCall
import app.lingyun.astrbot.remote.ui.common.displayMessage
import app.lingyun.astrbot.remote.ui.common.launchApi
import app.lingyun.astrbot.remote.ui.plugins.PluginPageSession
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import okhttp3.OkHttpClient
import javax.inject.Inject

/** 内置配置的 id；显式发它才会删掉会话上的配置路由（`update_session_config_route`）。 */
internal const val CHAT_DEFAULT_CONFIG_ID = "default"

@HiltViewModel
class ChatViewModel @Inject constructor(
    store: ProfileStore,
    http: OkHttpClient,
    private val chatBridge: ChatBridge,
    private val notifyPrefs: NotifyPrefs,
) : ConnectionAwareViewModel(store, http) {

    /** Compose 需要它稳定，流式刷新时才不会把已有消息整列重绘。 */
    @Immutable
    data class Attachment(val id: String, val name: String, val image: Boolean)

    /** 历史消息里的附件；图片走 `id` 拉字节，其它只显示文件名。 */
    @Immutable
    data class UiAttachment(val id: String, val name: String, val image: Boolean)

    @Immutable
    data class UiMessage(
        val id: Long,
        val mine: Boolean,
        val sender: String?,
        val text: String,
        val reasoning: String?,
        val tools: List<String>,
        val attachments: List<UiAttachment> = emptyList(),
        /** 消息里的交互卡片 id；卡片本身按 id 从 `/chat/views/{id}` 拉。 */
        val views: List<String> = emptyList(),
    )

    /** 流式输出单独一条 StateFlow：刷 token 时不让消息列表跟着重组。 */
    @Immutable
    data class StreamState(
        val text: String = "",
        val reasoning: String = "",
        val tools: List<String> = emptyList(),
    )

    data class UiState(
        val sessions: List<ChatSession> = emptyList(),
        val activeSession: ChatSession? = null,
        val messages: List<UiMessage> = emptyList(),
        val loading: Boolean = true,
        val locked: Boolean = false,
        val error: String? = null,
        val draft: String = "",
        /** 工作台 chat.fill 的待消费文本；聊天页 composer 是本地状态，靠它同步。 */
        val pendingFill: String? = null,
        val sending: Boolean = false,
        val quote: UiMessage? = null,
        val attachment: Attachment? = null,
        val uploading: Boolean = false,
        val configs: List<ChatConfig> = emptyList(),
        val configId: String? = null,
    ) {
        val configTitle: String
            get() = when (configId) {
                null, CHAT_DEFAULT_CONFIG_ID -> "默认"
                else -> configs.firstOrNull { it.id == configId }?.title ?: "默认"
            }
    }

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state

    private val _stream = MutableStateFlow(StreamState())
    val stream: StateFlow<StreamState> = _stream

    init {
        viewModelScope.launch {
            _state.collect { state ->
                chatBridge.updateState(state.activeSession?.id, state.sending)
            }
        }
        viewModelScope.launch {
            chatBridge.commands.collect { command ->
                when (command) {
                    is ChatBridge.Command.Fill -> _state.update { current ->
                        current.copy(
                            pendingFill = current.pendingFill.orEmpty() + command.text,
                        )
                    }

                    is ChatBridge.Command.Send -> sendFromBridge(command.text)
                }
            }
        }
    }

    /** 消息内嵌的交互卡片：同一个 view id 只拉一次，滚动回来直接用缓存。 */
    private val viewPages = mutableMapOf<String, PluginPageSession>()

    suspend fun viewPage(viewId: String): PluginPageSession? {
        viewPages[viewId]?.let { return it }
        val loaded = apiCall {
            val payload = requireApi().chatView(viewId)
            chatViewPage(payload, requireSession(), viewId)
        }
        return loaded.getOrNull()?.also { viewPages[viewId] = it }
    }

    private val images = AttachmentImages()

    /** 同一台服务器只拼一次带证书固定的 client，图片加载直接复用它的连接池。 */
    private var pinnedClient: OkHttpClient? = null
    private var pinnedFor: String? = null

    private fun clientFor(fingerprint: String?): OkHttpClient {
        val cached = pinnedClient
        if (cached != null && pinnedFor == fingerprint) return cached
        return PinnedTls.client(http, fingerprint).also {
            pinnedFor = fingerprint
            pinnedClient = it
        }
    }

    /** 消息里图片按 attachment_id 带鉴权拉，失败返回 null 交给界面兜底。 */
    suspend fun image(attachmentId: String): ImageBitmap? {
        val profile = ActiveConnection.profile(store) ?: return null
        val base = runCatching { AstrBaseUrl.parse(profile.baseUrl) }.getOrNull() ?: return null
        return images.load(
            client = clientFor(profile.certFingerprint),
            base = base,
            headers = ActiveConnection.authHeaders(profile),
            attachmentId = attachmentId,
        )
    }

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

            // 地址非法时 profile 还在、api 为 null：这里要保留「连接地址无效」这句更具体的原因。
            val api = apiOrNull()
            if (api == null) {
                _state.update { it.copy(loading = false, error = "连接地址无效") }
                return@launch
            }

            val page = apiCall { api.chatSessions() }.getOrElse { failure ->
                _state.update { it.copy(loading = false, error = failure.displayMessage("读取会话失败")) }
                return@launch
            }

            // 聊天页打开/刷新过的会话就算已读，后台 Worker 不再提醒。
            notifyPrefs.mergeChatSeen(
                page.sessions.associate { session -> session.id to session.updatedAt.orEmpty() },
            )

            val active = _state.value.activeSession
                ?.takeIf { current -> page.sessions.any { it.id == current.id } }
                ?: page.sessions.firstOrNull()

            // 配置档读不到不影响聊天，退化成「默认」即可。
            val configs = apiCall { api.chatConfigs() }.getOrDefault(emptyList())

            _state.update {
                it.copy(
                    sessions = page.sessions,
                    activeSession = active,
                    configs = configs,
                    configId = it.configId?.takeIf { id -> configs.any { config -> config.id == id } },
                )
            }
            if (active != null) loadHistory(api, active) else _state.update { it.copy(loading = false) }
        }
    }

    /** 传 null 或 default 都表示回到内置配置；「默认配置」要显式发 `default` 才能清掉路由。 */
    fun selectConfig(config: ChatConfig?) {
        _state.update { it.copy(configId = config?.id ?: CHAT_DEFAULT_CONFIG_ID) }
    }

    fun select(session: ChatSession) {
        // 配置路由按会话存，切会话时不带 config_id，避免把上一会话的选择带过去或误删路由。
        _state.update {
            it.copy(
                activeSession = session,
                messages = emptyList(),
                loading = true,
                configId = null,
            )
        }
        viewModelScope.launchApi(
            onError = { failure ->
                _state.update { it.copy(loading = false, error = failure.displayMessage("读取消息失败")) }
            },
        ) {
            loadHistory(requireApi(), session)
        }
    }

    private suspend fun loadHistory(api: AstrApi, session: ChatSession) {
        val detail = apiCall { api.chatSession(session.id) }.getOrElse { failure ->
            _state.update { it.copy(loading = false, error = failure.displayMessage("读取消息失败")) }
            return
        }
        // 历史最多 200 条，解析放后台，别在主线程做 JsonTree 遍历。
        val messages = withContext(Dispatchers.Default) { detail.history.map(::parse) }
        _state.update {
            it.copy(
                loading = false,
                error = null,
                messages = messages,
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

    fun attach(bytes: ByteArray, name: String, mime: String?) {
        if (_state.value.uploading) return
        _state.update { it.copy(uploading = true, error = null) }
        viewModelScope.launchApi(
            onError = { failure ->
                _state.update { it.copy(uploading = false, error = failure.displayMessage("上传失败")) }
            },
        ) {
            // 上传要用 baseUrl / certFingerprint / authHeaders 这些 AstrSession 字段，基类只给 api，保留 profile 查询。
            val profile = ActiveConnection.profile(store)
            if (profile == null) {
                _state.update { it.copy(uploading = false, error = NO_CONNECTION) }
                return@launchApi
            }
            val base = AstrBaseUrl.parse(profile.baseUrl)
            val id = FileUploader(PinnedTls.client(http, profile.certFingerprint))
                .upload(base, ActiveConnection.authHeaders(profile), bytes, name, mime)
            _state.update {
                it.copy(
                    uploading = false,
                    attachment = Attachment(id = id, name = name, image = mime?.startsWith("image") == true),
                )
            }
        }
    }

    fun clearAttachment() {
        _state.update { it.copy(attachment = null) }
    }

    fun consumeFill() {
        _state.update { it.copy(pendingFill = null) }
    }

    /**
     * 工作台的 `chat.send`：只发这段文字，发完把原来的草稿、引用、附件还回去。
     * 官方语义是「保留原草稿与附件」，不把它们一起发出去。
     */
    fun sendFromBridge(text: String) {
        if (_state.value.sending) return
        val savedDraft = _state.value.draft
        val savedQuote = _state.value.quote
        val savedAttachment = _state.value.attachment
        _state.update { it.copy(draft = text, quote = null, attachment = null) }
        send()
        _state.update { it.copy(draft = savedDraft, quote = savedQuote, attachment = savedAttachment) }
    }

    fun send() {
        val current = _state.value
        val text = current.draft.trim()
        val session = current.activeSession ?: return
        if (text.isEmpty() || current.sending) return

        _stream.value = StreamState()
        _state.update {
            it.copy(
                draft = "",
                sending = true,
                quote = null,
                attachment = null,
                error = null,
            )
        }

        viewModelScope.launch {
            // 连接/地址问题不能把 sending 卡在 true：聊天页的输入框会一直禁用。
            val profile = ActiveConnection.profile(store)
            if (profile == null) {
                _state.update { it.copy(sending = false, error = NO_CONNECTION) }
                return@launch
            }
            val base = runCatching { AstrBaseUrl.parse(profile.baseUrl) }.getOrNull()
            if (base == null) {
                _state.update { it.copy(sending = false, error = "连接地址无效") }
                return@launch
            }
            val url = base.resolve("api/v1/chat")?.toString()
            if (url == null) {
                _state.update { it.copy(sending = false, error = "连接地址无效") }
                return@launch
            }
            val quoted = current.quote
            val attached = current.attachment
            val body = AstrClient.json.encodeToString(
                buildJsonObject {
                    put(
                        "message",
                        buildJsonArray {
                            add(
                                buildJsonObject {
                                    put("type", JsonPrimitive("plain"))
                                    put("text", JsonPrimitive(text))
                                },
                            )
                            quoted?.let { q ->
                                add(
                                    buildJsonObject {
                                        put("type", JsonPrimitive("reply"))
                                        put("message_id", JsonPrimitive(q.id))
                                        put("selected_text", JsonPrimitive(q.text.take(200)))
                                    },
                                )
                            }
                            attached?.let { file ->
                                add(
                                    buildJsonObject {
                                        put("type", JsonPrimitive(if (file.image) "image" else "file"))
                                        put("attachment_id", JsonPrimitive(file.id))
                                        put("filename", JsonPrimitive(file.name))
                                    },
                                )
                            }
                        },
                    )
                    put("session_id", JsonPrimitive(session.id))
                    // 不带 config_id = 用服务端当前配置；带上才切换这个会话的配置档。
                    current.configId?.let { id -> put("config_id", JsonPrimitive(id)) }
                },
            )

            var runId: String? = null
            val sse = SseClient(PinnedTls.client(http, profile.certFingerprint))
            val headers = ActiveConnection.authHeaders(profile)

            // 流式 token 一秒可能来几十帧，逐帧更新会让整页重组到卡顿；
            // 先攒在 StringBuilder 里，最多每 80ms 刷一次 UI，end 时强制刷。
            val streamText = StringBuilder()
            val streamReasoning = StringBuilder()
            val streamTools = mutableListOf<String>()
            var lastFlush = 0L

            fun flush(force: Boolean) {
                val now = System.currentTimeMillis()
                if (!force && now - lastFlush < STREAM_FLUSH_MS) return
                lastFlush = now
                _stream.value = StreamState(
                    text = streamText.toString(),
                    reasoning = streamReasoning.toString(),
                    tools = streamTools.toList(),
                )
            }

            try {
                sse.post(url, body, headers).collect { payload ->
                    val frame = runCatching {
                        AstrClient.json.parseToJsonElement(payload).jsonObject
                    }.getOrNull() ?: return@collect

                    val type = JsonTree.stringOf(frame["type"])
                    val chain = JsonTree.stringOf(frame["chain_type"])
                    val data = frame["data"]

                    if (type == "run_started") {
                        runId = JsonTree.stringOf((data as? JsonObject)?.get("run_id")).takeIf { it.isNotBlank() }
                    }
                    when (type) {
                        "plain" -> {
                            val chunk = JsonTree.stringOf(data)
                            when (chain) {
                                "reasoning" -> {
                                    streamReasoning.append(chunk)
                                    flush(force = false)
                                }

                                "tool_call" -> {
                                    val name = runCatching {
                                        val obj = AstrClient.json.parseToJsonElement(chunk).jsonObject
                                        JsonTree.stringOf(obj["name"])
                                    }.getOrNull()
                                    if (!name.isNullOrBlank() && name !in streamTools) {
                                        streamTools += name
                                        flush(force = false)
                                    }
                                }

                                else -> {
                                    streamText.append(chunk)
                                    flush(force = false)
                                }
                            }
                        }

                        "end" -> {
                            flush(force = true)
                            val reply = streamText.toString()
                            val reasoning = streamReasoning.toString().takeIf { it.isNotBlank() }
                            val tools = streamTools.toList()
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
                            _state.update { it.copy(sending = false) }
                            _stream.value = StreamState()
                        }

                        "error" -> {
                            val message = runCatching { JsonTree.stringOf((data as JsonObject)["message"]) }.getOrNull()
                            _state.update { it.copy(error = message ?: "生成失败") }
                        }
                    }
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (e: Exception) {
                val id = runId
                if (id == null) {
                    _state.update { it.copy(error = e.message ?: "发送失败") }
                } else {
                    apiCall {
                        sse.get(base.resolve("api/v1/chat/runs/$id/stream")?.toString() ?: "", headers)
                            .collect { payload ->
                                val frame = runCatching {
                                    AstrClient.json.parseToJsonElement(payload).jsonObject
                                }.getOrNull() ?: return@collect
                                val type = JsonTree.stringOf(frame["type"])
                                val chain = JsonTree.stringOf(frame["chain_type"])
                                when {
                                    type == "plain" && chain != "reasoning" -> {
                                        streamText.append(JsonTree.stringOf(frame["data"]))
                                        flush(force = false)
                                    }

                                    type == "end" -> {
                                        flush(force = true)
                                        val reply = streamText.toString()
                                        if (reply.isNotBlank()) {
                                            _state.update { s ->
                                                s.copy(
                                                    messages = s.messages + UiMessage(
                                                        id = -System.currentTimeMillis(),
                                                        mine = false,
                                                        sender = "Bot",
                                                        text = reply,
                                                        reasoning = null,
                                                        tools = emptyList(),
                                                    ),
                                                )
                                            }
                                        }
                                        _state.update { s -> s.copy(sending = false) }
                                        _stream.value = StreamState()
                                    }
                                }
                            }
                    }.onFailure {
                        _state.update { s -> s.copy(error = "连接中断，续传也失败了") }
                    }
                }
            } finally {
                _state.update { it.copy(sending = false) }
            }
        }
    }

    fun stop() {
        val session = _state.value.activeSession ?: return
        viewModelScope.launchApi(
            onError = { failure ->
                _state.update { it.copy(error = failure.displayMessage("停止失败")) }
            },
        ) {
            requireApi().stopChatSession(session.id)
        }
    }

    fun rename(session: ChatSession, name: String) {
        val value = name.trim()
        if (value.isBlank()) return
        viewModelScope.launchApi(
            onError = { failure ->
                _state.update { it.copy(error = failure.displayMessage("重命名失败")) }
            },
        ) {
            requireApi().renameChatSession(session.id, value)
            refresh()
        }
    }

    fun delete(session: ChatSession) {
        viewModelScope.launchApi(
            onError = { failure ->
                _state.update { it.copy(error = failure.displayMessage("删除失败")) }
            },
        ) {
            requireApi().deleteChatSession(session.id)
            _state.update {
                it.copy(
                    sessions = it.sessions.filterNot { s -> s.id == session.id },
                    activeSession = null,
                    messages = emptyList(),
                )
            }
            refresh()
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

        val attachments = parts.mapNotNull { part ->
            val obj = part as? JsonObject ?: return@mapNotNull null
            val type = JsonTree.stringOf(obj["type"])
            if (type !in MEDIA_PARTS) return@mapNotNull null

            val id = JsonTree.stringOf(obj["attachment_id"])
            val name = JsonTree.stringOf(obj["filename"]).ifBlank { id }
            if (id.isBlank() && name.isBlank()) null
            else UiAttachment(id = id, name = name, image = type == "image")
        }

        val views = parts.mapNotNull { part ->
            val obj = part as? JsonObject ?: return@mapNotNull null
            if (JsonTree.stringOf(obj["type"]) != "view") return@mapNotNull null
            JsonTree.stringOf(obj["id"]).takeIf { it.isNotBlank() }
        }

        return UiMessage(
            id = message.id,
            mine = JsonTree.stringOf(content["type"]) == "user",
            sender = message.senderName,
            text = text,
            reasoning = reasoning,
            tools = tools,
            attachments = attachments,
            views = views,
        )
    }

    private companion object {
        val MEDIA_PARTS = setOf("image", "file", "record", "video")
        const val STREAM_FLUSH_MS = 80L
    }
}
