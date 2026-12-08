package app.lingyun.astrbot.remote.ui.personas

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.lingyun.astrbot.remote.core.api.JsonTree
import app.lingyun.astrbot.remote.core.api.Persona
import app.lingyun.astrbot.remote.core.conn.ActiveConnection
import app.lingyun.astrbot.remote.core.net.AstrException
import app.lingyun.astrbot.remote.core.profile.ProfileStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import javax.inject.Inject

@HiltViewModel
class PersonasViewModel @Inject constructor(
    private val store: ProfileStore,
    private val http: OkHttpClient,
) : ViewModel() {

    data class UiState(
        val rows: List<Persona> = emptyList(),
        val loading: Boolean = true,
        val error: String? = null,
        val message: String? = null,
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state

    fun refresh() {
        viewModelScope.launch {
            val api = ActiveConnection.api(store, http) ?: run {
                _state.update { it.copy(loading = false, error = "还没有可用的连接") }
                return@launch
            }
            val result = runCatching { api.personas() }
            val rows = result.getOrNull()
            _state.update {
                it.copy(
                    rows = rows ?: emptyList(),
                    loading = false,
                    error = rows?.let { null } ?: (result.exceptionOrNull()?.message ?: "读取失败"),
                )
            }
        }
    }

    fun save(personaId: String, prompt: String) {
        viewModelScope.launch {
            val api = ActiveConnection.api(store, http) ?: return@launch
            try {
                api.updatePersona(personaId, prompt)
                _state.update { it.copy(message = "已保存 $personaId") }
                refresh()
            } catch (e: AstrException) {
                _state.update { it.copy(message = e.message ?: "保存失败") }
            }
        }
    }

    fun create(personaId: String, prompt: String) {
        val id = personaId.trim()
        if (id.isBlank()) {
            _state.update { it.copy(message = "persona_id 不能为空") }
            return
        }
        viewModelScope.launch {
            val api = ActiveConnection.api(store, http) ?: return@launch
            try {
                api.createPersona(id, prompt)
                _state.update { it.copy(message = "已创建 $id") }
                refresh()
            } catch (e: AstrException) {
                _state.update { it.copy(message = e.message ?: "创建失败") }
            }
        }
    }

    fun delete(personaId: String) {
        viewModelScope.launch {
            val api = ActiveConnection.api(store, http) ?: return@launch
            try {
                api.deletePersona(personaId)
                _state.update { it.copy(message = "已删除 $personaId") }
                refresh()
            } catch (e: AstrException) {
                _state.update { it.copy(message = e.message ?: "删除失败") }
            }
        }
    }
}
