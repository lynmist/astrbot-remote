package app.lingyun.astrbot.remote.ui.conversations

import androidx.lifecycle.viewModelScope
import app.lingyun.astrbot.remote.core.api.ConversationBot
import app.lingyun.astrbot.remote.core.api.ConversationSummary
import app.lingyun.astrbot.remote.core.profile.ProfileStore
import app.lingyun.astrbot.remote.ui.common.ConnectionAwareViewModel
import app.lingyun.astrbot.remote.ui.common.apiCall
import app.lingyun.astrbot.remote.ui.common.displayMessage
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
    store: ProfileStore,
    http: OkHttpClient,
) : ConnectionAwareViewModel(store, http) {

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
            val api = apiCall { requireApi() }.getOrElse { failure ->
                _state.update { it.copy(loading = false, error = failure.displayMessage("读取失败")) }
                return@launch
            }

            if (_state.value.bots.isEmpty()) {
                val bots = apiCall { api.conversationFilterOptions() }.getOrElse { emptyList() }
                _state.update { it.copy(bots = bots) }
            }

            _state.update { it.copy(loading = true, error = null) }
            val current = _state.value
            val payload = apiCall {
                api.conversations(
                    page = page,
                    platform = current.platform,
                    keyword = current.keyword.trim().takeIf { it.isNotEmpty() },
                )
            }.getOrElse { failure ->
                _state.update { it.copy(loading = false, error = failure.displayMessage("读取失败")) }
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
