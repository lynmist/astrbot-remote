package app.lingyun.astrbot.remote.ui.config

import androidx.lifecycle.viewModelScope
import app.lingyun.astrbot.remote.core.api.ChatConfig
import app.lingyun.astrbot.remote.core.profile.ProfileStore
import app.lingyun.astrbot.remote.ui.common.ConnectionAwareViewModel
import app.lingyun.astrbot.remote.ui.common.apiCall
import app.lingyun.astrbot.remote.ui.common.displayMessage
import app.lingyun.astrbot.remote.ui.common.launchApi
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
    store: ProfileStore,
    http: OkHttpClient,
) : ConnectionAwareViewModel(store, http) {

    data class UiState(
        val rows: List<ChatConfig> = emptyList(),
        val routes: Map<String, String> = emptyMap(),
        val loading: Boolean = true,
        val error: String? = null,
        val message: String? = null,
        val busyId: String? = null,
        val routeBusy: String? = null,
        val creating: Boolean = false,
        val newName: String = "",
        val createBusy: Boolean = false,
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state

    fun refresh() {
        viewModelScope.launch {
            val api = apiCall { requireApi() }.getOrElse { failure ->
                _state.update { it.copy(loading = false, error = failure.displayMessage("读取失败")) }
                return@launch
            }
            val rows = apiCall { api.configProfiles() }.getOrElse { failure ->
                _state.update { it.copy(loading = false, error = failure.displayMessage("读取失败")) }
                return@launch
            }
            val routes = apiCall { api.configRoutes() }.getOrDefault(emptyMap())
            _state.update { it.copy(rows = rows, routes = routes, loading = false, error = null) }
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
        viewModelScope.launchApi(
            onError = { failure ->
                _state.update { it.copy(createBusy = false, error = failure.displayMessage("创建失败")) }
            },
        ) {
            requireApi().createConfigProfile(name)
            _state.update {
                it.copy(creating = false, createBusy = false, newName = "", message = "已创建 $name")
            }
            refresh()
        }
    }

    fun rename(profile: ChatConfig, name: String) {
        val value = name.trim()
        if (value.isBlank()) {
            _state.update { it.copy(error = "名称不能为空") }
            return
        }
        _state.update { it.copy(busyId = profile.id, error = null) }
        viewModelScope.launchApi(
            onError = { failure ->
                _state.update { it.copy(busyId = null, error = failure.displayMessage("改名失败")) }
            },
        ) {
            requireApi().renameConfigProfile(profile.id, value)
            _state.update { it.copy(busyId = null, message = "已改名 $value") }
            refresh()
        }
    }

    fun delete(profile: ChatConfig) {
        if (profile.id == "default") {
            _state.update { it.copy(error = "default 是内置配置档，不能删除") }
            return
        }
        _state.update { it.copy(busyId = profile.id, error = null) }
        viewModelScope.launchApi(
            onError = { failure ->
                _state.update { it.copy(busyId = null, error = failure.displayMessage("删除失败")) }
            },
        ) {
            requireApi().deleteConfigProfile(profile.id)
            _state.update {
                it.copy(
                    busyId = null,
                    message = "已删除 ${profile.title}",
                    rows = it.rows.filterNot { row -> row.id == profile.id },
                )
            }
        }
    }

    /** 路由表是 umo → 配置档；`default` 在服务端等价于删除该 umo 的路由。 */
    fun setRoute(umo: String, configId: String) {
        val value = umo.trim()
        if (value.isBlank()) {
            _state.update { it.copy(error = "UMO 不能为空") }
            return
        }
        _state.update { it.copy(routeBusy = value, error = null) }
        viewModelScope.launchApi(
            onError = { failure ->
                _state.update { it.copy(routeBusy = null, error = failure.displayMessage("设置路由失败")) }
            },
        ) {
            requireApi().setConfigRoute(value, configId)
            _state.update { it.copy(routeBusy = null, message = "已路由 $value → $configId") }
            refresh()
        }
    }

    fun deleteRoute(umo: String) {
        _state.update { it.copy(routeBusy = umo, error = null) }
        viewModelScope.launchApi(
            onError = { failure ->
                _state.update { it.copy(routeBusy = null, error = failure.displayMessage("删除路由失败")) }
            },
        ) {
            requireApi().deleteConfigRoute(umo)
            _state.update {
                it.copy(
                    routeBusy = null,
                    message = "已删除路由 $umo",
                    routes = it.routes - umo,
                )
            }
        }
    }
}
