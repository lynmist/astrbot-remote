package app.lingyun.astrbot.remote.ui.apikeys

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.lingyun.astrbot.remote.core.api.ApiKey
import app.lingyun.astrbot.remote.core.api.AstrClient
import app.lingyun.astrbot.remote.core.conn.ActiveConnection
import app.lingyun.astrbot.remote.core.net.AstrException
import app.lingyun.astrbot.remote.core.profile.ProfileStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.OkHttpClient
import javax.inject.Inject

/**
 * API Key 管理：`/api-keys` 的列表、新建、吊销、删除。
 * 新建的明文只在响应里出现一次，界面必须弹窗让用户当场复制。
 */
@HiltViewModel
class ApiKeysViewModel @Inject constructor(
    private val store: ProfileStore,
    private val http: OkHttpClient,
) : ViewModel() {

    data class CreateState(
        val open: Boolean = false,
        val name: String = "",
        val scopes: Set<String> = emptySet(),
        val expiresDays: String = "",
        val busy: Boolean = false,
        val error: String? = null,
    )

    data class UiState(
        val rows: List<ApiKey> = emptyList(),
        val loading: Boolean = true,
        val error: String? = null,
        val message: String? = null,
        val busyId: String? = null,
        val create: CreateState = CreateState(),
        val created: ApiKey? = null,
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
            val result = runCatching { api.apiKeys() }
            val keys = result.getOrNull()
            if (keys == null) {
                _state.update {
                    it.copy(loading = false, error = result.exceptionOrNull()?.message ?: "读取失败")
                }
                return@launch
            }
            _state.update { it.copy(rows = keys, loading = false, error = null) }
        }
    }

    fun openCreate() = _state.update { it.copy(create = CreateState(open = true)) }

    fun closeCreate() = _state.update { it.copy(create = it.create.copy(open = false)) }

    fun updateName(value: String) = _state.update { it.copy(create = it.create.copy(name = value, error = null)) }

    fun updateExpiresDays(value: String) =
        _state.update { it.copy(create = it.create.copy(expiresDays = value, error = null)) }

    fun toggleScope(scope: String) = _state.update {
        val scopes = it.create.scopes
        it.copy(
            create = it.create.copy(
                scopes = if (scope in scopes) scopes - scope else scopes + scope,
                error = null,
            ),
        )
    }

    fun submitCreate() {
        val form = _state.value.create
        if (form.busy) return
        val days = form.expiresDays.trim().toIntOrNull()
        if (form.expiresDays.isNotBlank() && (days == null || days <= 0)) {
            _state.update { it.copy(create = form.copy(error = "有效天数必须是正整数")) }
            return
        }

        val payload = buildJsonObject {
            if (form.name.isNotBlank()) put("name", JsonPrimitive(form.name.trim()))
            if (form.scopes.isNotEmpty()) {
                put("scopes", buildJsonArray { form.scopes.sorted().forEach { add(JsonPrimitive(it)) } })
            }
            days?.let { put("expires_in_days", JsonPrimitive(it)) }
        }

        _state.update { it.copy(create = form.copy(busy = true, error = null)) }
        viewModelScope.launch {
            val api = ActiveConnection.api(store, http)
            if (api == null) {
                _state.update { it.copy(create = it.create.copy(busy = false, error = "还没有可用的连接")) }
                return@launch
            }
            try {
                val created = api.createApiKey(payload)
                _state.update {
                    it.copy(create = CreateState(), created = created, message = "已创建 ${created.title}")
                }
                refresh()
            } catch (e: AstrException) {
                _state.update { it.copy(create = it.create.copy(busy = false, error = e.message ?: "创建失败")) }
            }
        }
    }

    fun dismissCreated() = _state.update { it.copy(created = null) }

    fun revoke(key: ApiKey) {
        if (_state.value.busyId != null) return
        _state.update { it.copy(busyId = key.id) }
        viewModelScope.launch {
            val api = ActiveConnection.api(store, http) ?: return@launch
            try {
                api.revokeApiKey(key.id)
                _state.update { it.copy(busyId = null, message = "${key.title} 已吊销") }
                refresh()
            } catch (e: AstrException) {
                _state.update { it.copy(busyId = null, error = e.message ?: "吊销失败") }
            }
        }
    }

    fun delete(key: ApiKey) {
        if (_state.value.busyId != null) return
        _state.update { it.copy(busyId = key.id) }
        viewModelScope.launch {
            val api = ActiveConnection.api(store, http) ?: return@launch
            try {
                api.deleteApiKey(key.id)
                _state.update {
                    it.copy(
                        busyId = null,
                        message = "已删除 ${key.title}",
                        rows = it.rows.filterNot { row -> row.id == key.id },
                    )
                }
            } catch (e: AstrException) {
                _state.update { it.copy(busyId = null, error = e.message ?: "删除失败") }
            }
        }
    }
}
