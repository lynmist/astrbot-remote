package app.lingyun.astrbot.remote.ui.conversations

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.lingyun.astrbot.remote.core.api.AstrApi
import app.lingyun.astrbot.remote.core.api.ConversationBot
import app.lingyun.astrbot.remote.core.api.ConversationSummary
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
 * 对话记录列表：data scope 可读，分页 + 按平台过滤 + 关键词。
 * 列表请求固定 `include_history=false`，历史在详情页单独拉。
 */
@HiltViewModel
class ConversationsViewModel @Inject constructor(
    private val store: ProfileStore,
    private val http: OkHttpClient,
) : ViewModel() {

    data class UiState(
        val rows: List<ConversationSummary> = emptyList(),
        val bots: List<ConversationBot> = emptyList(),
        val platform: String? = null,
        val keyword: String = "",
        val page: Int = 1,
        val totalPages: Int = 1,
        val total: Int = 0,
        val loading: Boolean = true,
        val error: String? = null,
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state

    fun refresh() = load(1)

    fun setPlatform(id: String?) {
        _state.update { it.copy(platform = id) }
        load(1)
    }

    fun setKeyword(value: String) = _state.update { it.copy(keyword = value) }

    fun search() = load(1)

    fun nextPage() = load(_state.value.page + 1)

    fun previousPage() = load((_state.value.page - 1).coerceAtLeast(1))

    private fun load(page: Int) {
        viewModelScope.launch {
            val api = ActiveConnection.api(store, http)
            if (api == null) {
                _state.update { it.copy(loading = false, error = "还没有可用的连接") }
                return@launch
            }

            if (_state.value.bots.isEmpty()) {
                val bots = runCatching { api.conversationFilterOptions() }.getOrDefault(emptyList())
                _state.update { it.copy(bots = bots) }
            }

            _state.update { it.copy(loading = true, error = null) }
            val current = _state.value
            val result = runCatching {
                api.conversations(
                    page = page,
                    platform = current.platform,
                    keyword = current.keyword.trim().takeIf { it.isNotEmpty() },
                )
            }
            val payload = result.getOrNull()
            if (payload == null) {
                _state.update {
                    it.copy(loading = false, error = result.exceptionOrNull()?.message ?: "读取失败")
                }
                return@launch
            }
            _state.update {
                it.copy(
                    rows = payload.conversations,
                    page = payload.pagination.page,
                    totalPages = payload.pagination.totalPages.coerceAtLeast(1),
                    total = payload.pagination.total,
                    loading = false,
                    error = null,
                )
            }
        }
    }

    /** 详情页删除后回来时用，避免整页重拉。 */
    fun remove(cid: String) {
        _state.update { it.copy(rows = it.rows.filterNot { row -> row.cid == cid }) }
    }
}
