package app.lingyun.astrbot.remote.ui.config

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.lingyun.astrbot.remote.core.api.ChatConfig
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
 * 配置档列表：`/config-profiles` 的增、改名、删。
 * `default` 是内置档，服务端不允许删，界面上也禁用。
 */
@HiltViewModel
class ConfigProfilesViewModel @Inject constructor(
    private val store: ProfileStore,
    private val http: OkHttpClient,
) : ViewModel() {

    data class UiState(
        val rows: List<ChatConfig> = emptyList(),
        val loading: Boolean = true,
        val error: String? = null,
        val message: String? = null,
        val busyId: String? = null,
        val creating: Boolean = false,
        val newName: String = "",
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
            val result = runCatching { api.configProfiles() }
            val rows = result.getOrNull()
            if (rows == null) {
                _state.update {
                    it.copy(loading = false, error = result.exceptionOrNull()?.message ?: "读取失败")
                }
                return@launch
            }
            _state.update { it.copy(rows = rows, loading = false, error = null) }
        }
    }

    fun openCreate() = _state.update { it.copy(creating = true, newName = "", error = null) }

    fun closeCreate() = _state.update { it.copy(creating = false) }

    fun updateNewName(value: String) = _state.update { it.copy(newName = value, error = null) }

    fun create() {
        val current = _state.value
        val name = current.newName.trim()
        if (current.createBusy) return
        if (name.isBlank()) {
            _state.update { it.copy(error = "名称不能为空") }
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
                api.createConfigProfile(name)
                _state.update {
                    it.copy(creating = false, createBusy = false, newName = "", message = "已创建 $name")
                }
                refresh()
            } catch (e: Exception) {
                _state.update { it.copy(createBusy = false, error = e.message ?: "创建失败") }
            }
        }
    }

    fun rename(profile: ChatConfig, name: String) {
        val value = name.trim()
        if (value.isBlank()) {
            _state.update { it.copy(error = "名称不能为空") }
            return
        }
        _state.update { it.copy(busyId = profile.id, error = null) }
        viewModelScope.launch {
            val api = ActiveConnection.api(store, http)
            if (api == null) {
                _state.update { it.copy(busyId = null, error = "还没有可用的连接") }
                return@launch
            }
            try {
                api.renameConfigProfile(profile.id, value)
                _state.update { it.copy(busyId = null, message = "已改名 $value") }
                refresh()
            } catch (e: Exception) {
                _state.update { it.copy(busyId = null, error = e.message ?: "改名失败") }
            }
        }
    }

    fun delete(profile: ChatConfig) {
        if (profile.id == "default") {
            _state.update { it.copy(error = "default 是内置配置档，不能删除") }
            return
        }
        _state.update { it.copy(busyId = profile.id, error = null) }
        viewModelScope.launch {
            val api = ActiveConnection.api(store, http)
            if (api == null) {
                _state.update { it.copy(busyId = null, error = "还没有可用的连接") }
                return@launch
            }
            try {
                api.deleteConfigProfile(profile.id)
                _state.update {
                    it.copy(
                        busyId = null,
                        message = "已删除 ${profile.title}",
                        rows = it.rows.filterNot { row -> row.id == profile.id },
                    )
                }
            } catch (e: Exception) {
                _state.update { it.copy(busyId = null, error = e.message ?: "删除失败") }
            }
        }
    }
}
