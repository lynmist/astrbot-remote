package app.lingyun.astrbot.remote.ui.personas

import androidx.lifecycle.viewModelScope
import app.lingyun.astrbot.remote.core.api.JsonTree
import app.lingyun.astrbot.remote.core.api.Persona
import app.lingyun.astrbot.remote.core.api.PersonaFolder
import app.lingyun.astrbot.remote.core.api.PersonaSortItem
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

@HiltViewModel
class PersonasViewModel @Inject constructor(
    store: ProfileStore,
    http: OkHttpClient,
) : ConnectionAwareViewModel(store, http) {

    data class UiState(
        val rows: List<Persona> = emptyList(),
        val folders: List<PersonaFolder> = emptyList(),
        /** folder_id → 嵌套层级，只有 0 层是根文件夹。 */
        val folderDepth: Map<String, Int> = emptyMap(),
        /** null=全部，""=未分组，其它=文件夹 id。 */
        val filter: String? = null,
        val loading: Boolean = true,
        val error: String? = null,
        val message: String? = null,
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state

    fun refresh() {
        viewModelScope.launch {
            val api = apiCall { requireApi() }.getOrElse { failure ->
                _state.update { it.copy(loading = false, error = failure.displayMessage("读取失败")) }
                return@launch
            }
            val result = apiCall { api.personas() }
            val rows = result.getOrNull()
            val tree = apiCall { api.personaFolderTree() }.getOrElse { emptyList() }
            val flat = flatten(tree)
            _state.update {
                val filter = it.filter?.takeIf { value -> value.isEmpty() || flat.any { row -> row.first.id == value } }
                it.copy(
                    rows = rows ?: emptyList(),
                    folders = flat.map { row -> row.first },
                    folderDepth = flat.associate { row -> row.first.id to row.second },
                    filter = filter,
                    loading = false,
                    error = rows?.let { null } ?: (result.exceptionOrNull()?.displayMessage("读取失败") ?: "读取失败"),
                )
            }
        }
    }

    fun setFilter(folderId: String?) = _state.update { it.copy(filter = folderId) }

    /** 文件夹树拍平成 DFS 顺序，同时记下层级，UI 只用缩进表示嵌套。 */
    private fun flatten(
        roots: List<PersonaFolder>,
        depth: Int = 0,
        out: MutableList<Pair<PersonaFolder, Int>> = mutableListOf(),
    ): List<Pair<PersonaFolder, Int>> {
        roots.forEach { folder ->
            out += folder to depth
            flatten(folder.children, depth + 1, out)
        }
        return out
    }

    fun createFolder(name: String, parentId: String? = null) {
        val value = name.trim()
        if (value.isBlank()) {
            _state.update { it.copy(message = "文件夹名称不能为空") }
            return
        }
        viewModelScope.launchApi(
            onError = { failure ->
                _state.update { it.copy(message = failure.displayMessage("创建文件夹失败")) }
            },
        ) {
            requireApi().createPersonaFolder(value, parentId)
            _state.update { it.copy(message = "已创建文件夹 $value") }
            refresh()
        }
    }

    /** 排序只在「全部」视图里做：过滤后再排 1..n 会把隐藏项的顺序也打乱。 */
    fun moveUp(persona: Persona) = move(persona, -1)

    fun moveDown(persona: Persona) = move(persona, 1)

    private fun move(persona: Persona, delta: Int) {
        val current = _state.value
        if (current.filter != null) {
            _state.update { it.copy(message = "先在「全部」里调整顺序") }
            return
        }
        val index = current.rows.indexOfFirst { it.id == persona.id }
        val target = index + delta
        if (index < 0 || target !in current.rows.indices) return
        val reordered = current.rows.toMutableList().apply { add(target, removeAt(index)) }
        _state.update { it.copy(rows = reordered, message = null) }
        viewModelScope.launchApi(
            onError = { failure ->
                _state.update { it.copy(message = failure.displayMessage("排序失败")) }
                refresh()
            },
        ) {
            requireApi().reorderPersonas(
                reordered.mapIndexed { position, row ->
                    PersonaSortItem(id = row.id, type = "persona", sortOrder = position + 1)
                },
            )
            _state.update { it.copy(message = "顺序已保存") }
            refresh()
        }
    }

    fun deleteFolder(folder: PersonaFolder) {
        viewModelScope.launchApi(
            onError = { failure ->
                _state.update { it.copy(message = failure.displayMessage("删除文件夹失败")) }
            },
        ) {
            requireApi().deletePersonaFolder(folder.id)
            _state.update { it.copy(message = "已删除文件夹 ${folder.title}", filter = null) }
            refresh()
        }
    }

    fun move(personaId: String, folderId: String?) {
        viewModelScope.launchApi(
            onError = { failure ->
                _state.update { it.copy(message = failure.displayMessage("移动失败")) }
            },
        ) {
            requireApi().movePersona(personaId, folderId?.takeIf { it.isNotEmpty() })
            _state.update { it.copy(message = "已移动 $personaId") }
            refresh()
        }
    }

    fun save(personaId: String, prompt: String) {
        viewModelScope.launchApi(
            onError = { failure ->
                _state.update { it.copy(message = failure.displayMessage("保存失败")) }
            },
        ) {
            requireApi().updatePersona(personaId, prompt)
            _state.update { it.copy(message = "已保存 $personaId") }
            refresh()
        }
    }

    fun create(personaId: String, prompt: String) {
        val id = personaId.trim()
        if (id.isBlank()) {
            _state.update { it.copy(message = "persona_id 不能为空") }
            return
        }
        viewModelScope.launchApi(
            onError = { failure ->
                _state.update { it.copy(message = failure.displayMessage("创建失败")) }
            },
        ) {
            requireApi().createPersona(id, prompt)
            _state.update { it.copy(message = "已创建 $id") }
            refresh()
        }
    }

    fun delete(personaId: String) {
        viewModelScope.launchApi(
            onError = { failure ->
                _state.update { it.copy(message = failure.displayMessage("删除失败")) }
            },
        ) {
            requireApi().deletePersona(personaId)
            _state.update { it.copy(message = "已删除 $personaId") }
            refresh()
        }
    }
}
