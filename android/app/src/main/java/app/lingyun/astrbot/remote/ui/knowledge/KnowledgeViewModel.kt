package app.lingyun.astrbot.remote.ui.knowledge

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.lingyun.astrbot.remote.core.api.KnowledgeBase
import app.lingyun.astrbot.remote.core.api.ProviderSummary
import app.lingyun.astrbot.remote.core.conn.ActiveConnection
import app.lingyun.astrbot.remote.core.profile.ProfileStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import javax.inject.Inject

/**
 * 知识库列表与创建。创建必须选一个 embedding 类型的模型提供商，
 * 所以这里会顺带读 `/providers` 并过滤出 embedding。
 */
@HiltViewModel
class KnowledgeViewModel @Inject constructor(
    private val store: ProfileStore,
    private val http: OkHttpClient,
) : ViewModel() {

    data class UiState(
        val rows: List<KnowledgeBase> = emptyList(),
        val embeddingProviders: List<ProviderSummary> = emptyList(),
        val loading: Boolean = true,
        val error: String? = null,
        val message: String? = null,
        val busy: String? = null,
        val creating: Boolean = false,
        val name: String = "",
        val description: String = "",
        val emoji: String = "",
        val embedding: String? = null,
        val createBusy: Boolean = false,
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state

    fun refresh() {
        viewModelScope.launch {
            val api = ActiveConnection.api(store, http)
            if (api == null) {
                _state.update { it.copy(loading = false, error = "还没有可用的连接") }
                return@launch
            }
            _state.update { it.copy(loading = true, error = null) }
            val result = runCatching { api.knowledgeBases() }
            val payload = result.getOrNull()
            if (payload == null) {
                _state.update {
                    it.copy(loading = false, error = result.exceptionOrNull()?.message ?: "读取知识库失败")
                }
                return@launch
            }
            val providers = runCatching { api.providers() }.getOrDefault(emptyList())
                .filter { provider ->
                    val type = (provider.providerType ?: provider.type).lowercase()
                    type.contains("embedding")
                }
            _state.update {
                it.copy(
                    rows = payload.items,
                    embeddingProviders = providers,
                    loading = false,
                    error = null,
                )
            }
        }
    }

    fun openCreate() = _state.update {
        it.copy(
            creating = true,
            name = "",
            description = "",
            emoji = "",
            embedding = it.embeddingProviders.firstOrNull()?.id,
            error = null,
        )
    }

    fun closeCreate() = _state.update { it.copy(creating = false) }

    fun updateName(value: String) = _state.update { it.copy(name = value, error = null) }

    fun updateDescription(value: String) = _state.update { it.copy(description = value) }

    fun updateEmoji(value: String) = _state.update { it.copy(emoji = value) }

    fun updateEmbedding(value: String) = _state.update { it.copy(embedding = value) }

    fun create() {
        val current = _state.value
        val name = current.name.trim()
        val embedding = current.embedding
        if (current.createBusy) return
        if (name.isBlank()) {
            _state.update { it.copy(error = "名称不能为空") }
            return
        }
        if (embedding.isNullOrBlank()) {
            _state.update { it.copy(error = "需要一个 embedding 模型提供商") }
            return
        }
        _state.update { it.copy(createBusy = true, error = null) }
        viewModelScope.launch {
            val api = ActiveConnection.api(store, http)
            if (api == null) {
                _state.update { it.copy(createBusy = false, error = "还没有可用的连接") }
                return@launch
            }
            try {
                api.createKnowledgeBase(
                    name = name,
                    embeddingProviderId = embedding,
                    description = current.description.trim().takeIf { it.isNotEmpty() },
                    emoji = current.emoji.trim().takeIf { it.isNotEmpty() },
                )
                _state.update {
                    it.copy(creating = false, createBusy = false, message = "已创建 $name")
                }
                refresh()
            } catch (e: Exception) {
                _state.update { it.copy(createBusy = false, error = e.message ?: "创建失败") }
            }
        }
    }

    fun delete(kb: KnowledgeBase) {
        if (_state.value.busy != null) return
        _state.update { it.copy(busy = kb.id, error = null) }
        viewModelScope.launch {
            val api = ActiveConnection.api(store, http)
            if (api == null) {
                _state.update { it.copy(busy = null, error = "还没有可用的连接") }
                return@launch
            }
            try {
                api.deleteKnowledgeBase(kb.id)
                _state.update {
                    it.copy(
                        busy = null,
                        message = "已删除 ${kb.title}",
                        rows = it.rows.filterNot { row -> row.id == kb.id },
                    )
                }
            } catch (e: Exception) {
                _state.update { it.copy(busy = null, error = e.message ?: "删除失败") }
            }
        }
    }
}
