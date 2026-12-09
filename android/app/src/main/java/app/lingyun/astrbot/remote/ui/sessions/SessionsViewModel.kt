package app.lingyun.astrbot.remote.ui.sessions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.lingyun.astrbot.remote.core.api.SessionGroup
import app.lingyun.astrbot.remote.core.api.SessionRuleItem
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
 * 会话管理：规则列表（解绑 / 清覆盖）与自定义分组。
 * 完整的 override 编辑器没做，这里只处理「这个 umo 绑了哪个配置档」。
 */
@HiltViewModel
class SessionsViewModel @Inject constructor(
    private val store: ProfileStore,
    private val http: OkHttpClient,
) : ViewModel() {

    data class UiState(
        val rules: List<SessionRuleItem> = emptyList(),
        val groups: List<SessionGroup> = emptyList(),
        val loading: Boolean = true,
        val error: String? = null,
        val message: String? = null,
        val busy: String? = null,
        val creatingGroup: Boolean = false,
        val newGroupName: String = "",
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
            val rulesResult = runCatching { api.sessionRules() }
            val groupsResult = runCatching { api.sessionGroups() }
            val rules = rulesResult.getOrNull()
            if (rules == null) {
                _state.update {
                    it.copy(
                        loading = false,
                        error = rulesResult.exceptionOrNull()?.message ?: "读取规则失败",
                    )
                }
                return@launch
            }
            _state.update {
                it.copy(
                    rules = rules.rules,
                    groups = groupsResult.getOrDefault(emptyList()),
                    loading = false,
                    error = null,
                )
            }
        }
    }

    fun deleteRule(item: SessionRuleItem, ruleKey: String?) {
        val key = "${item.umo}:${ruleKey.orEmpty()}"
        if (_state.value.busy != null) return
        _state.update { it.copy(busy = key, error = null) }
        viewModelScope.launch {
            val api = ActiveConnection.api(store, http)
            if (api == null) {
                _state.update { it.copy(busy = null, error = "还没有可用的连接") }
                return@launch
            }
            try {
                api.deleteSessionRule(item.umo, ruleKey)
                _state.update {
                    it.copy(
                        busy = null,
                        message = when (ruleKey) {
                            "config_binding" -> "已解绑 ${item.title}"
                            else -> "已清除 ${item.title} 的覆盖"
                        },
                    )
                }
                refresh()
            } catch (e: Exception) {
                _state.update { it.copy(busy = null, error = e.message ?: "删除失败") }
            }
        }
    }

    fun openCreateGroup() = _state.update { it.copy(creatingGroup = true, newGroupName = "") }

    fun closeCreateGroup() = _state.update { it.copy(creatingGroup = false) }

    fun updateGroupName(value: String) = _state.update { it.copy(newGroupName = value) }

    fun createGroup() {
        val name = _state.value.newGroupName.trim()
        if (name.isBlank()) {
            _state.update { it.copy(error = "分组名称不能为空") }
            return
        }
        _state.update { it.copy(busy = "create-group", error = null) }
        viewModelScope.launch {
            val api = ActiveConnection.api(store, http)
            if (api == null) {
                _state.update { it.copy(busy = null, error = "还没有可用的连接") }
                return@launch
            }
            try {
                api.createSessionGroup(name)
                _state.update {
                    it.copy(busy = null, creatingGroup = false, message = "已创建分组 $name")
                }
                refresh()
            } catch (e: Exception) {
                _state.update { it.copy(busy = null, error = e.message ?: "创建分组失败") }
            }
        }
    }

    fun deleteGroup(group: SessionGroup) {
        if (_state.value.busy != null) return
        _state.update { it.copy(busy = group.id, error = null) }
        viewModelScope.launch {
            val api = ActiveConnection.api(store, http)
            if (api == null) {
                _state.update { it.copy(busy = null, error = "还没有可用的连接") }
                return@launch
            }
            try {
                api.deleteSessionGroup(group.id)
                _state.update {
                    it.copy(
                        busy = null,
                        message = "已删除分组 ${group.title}",
                        groups = it.groups.filterNot { g -> g.id == group.id },
                    )
                }
            } catch (e: Exception) {
                _state.update { it.copy(busy = null, error = e.message ?: "删除分组失败") }
            }
        }
    }
}
