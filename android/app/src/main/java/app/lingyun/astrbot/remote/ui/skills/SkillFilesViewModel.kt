package app.lingyun.astrbot.remote.ui.skills

import androidx.lifecycle.viewModelScope
import app.lingyun.astrbot.remote.core.api.SkillEntry
import app.lingyun.astrbot.remote.core.api.SkillFilePayload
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
class SkillFilesViewModel @Inject constructor(
    store: ProfileStore,
    http: OkHttpClient,
) : ConnectionAwareViewModel(store, http) {

    data class UiState(
        val skillName: String = "",
        val path: String = "",
        val entries: List<SkillEntry> = emptyList(),
        val loading: Boolean = true,
        val error: String? = null,
        val message: String? = null,
        /** 非 null 表示正在编辑这个文件，[draft] 是编辑中的内容。 */
        val file: SkillFilePayload? = null,
        val draft: String = "",
        val saving: Boolean = false,
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state

    fun load(skillName: String, path: String = "") {
        _state.update {
            it.copy(
                skillName = skillName,
                path = path,
                loading = true,
                error = null,
                message = null,
                file = null,
            )
        }
        viewModelScope.launch {
            val loaded = apiCall { requireApi().skillFiles(skillName, path) }
            _state.update { current ->
                loaded.fold(
                    onSuccess = { payload ->
                        current.copy(
                            loading = false,
                            path = payload.path,
                            entries = payload.entries,
                            error = null,
                        )
                    },
                    onFailure = { failure ->
                        current.copy(loading = false, error = failure.displayMessage("读取失败"))
                    },
                )
            }
        }
    }

    fun openEntry(entry: SkillEntry) {
        if (entry.isDirectory) {
            load(_state.value.skillName, entry.path)
        } else {
            openFile(entry.path)
        }
    }

    fun openFile(path: String) {
        val skillName = _state.value.skillName
        _state.update { it.copy(loading = true, error = null, message = null) }
        viewModelScope.launch {
            val loaded = apiCall { requireApi().skillFile(skillName, path) }
            _state.update { current ->
                loaded.fold(
                    onSuccess = { file ->
                        current.copy(loading = false, file = file, draft = file.content, error = null)
                    },
                    onFailure = { failure ->
                        current.copy(loading = false, error = failure.displayMessage("读取文件失败"))
                    },
                )
            }
        }
    }

    fun updateDraft(value: String) = _state.update { it.copy(draft = value) }

    fun closeFile() = _state.update { it.copy(file = null, draft = "", message = null) }

    /** 编辑中先回目录，否则回上一级；已经在根目录就什么都不做。 */
    fun back() {
        val current = _state.value
        if (current.file != null) {
            closeFile()
            return
        }
        val parent = current.path.substringBeforeLast('/', "")
        if (parent != current.path) load(current.skillName, parent)
    }

    /** 服务端只接受可编辑文本文件；插件内置技能是只读的，按钮侧已禁用。 */
    fun save() {
        val current = _state.value
        val file = current.file ?: return
        if (current.saving || !file.editable) return
        viewModelScope.launchApi(
            onError = { failure ->
                _state.update { it.copy(saving = false, error = failure.displayMessage("保存失败")) }
            },
        ) {
            _state.update { it.copy(saving = true, error = null, message = null) }
            requireApi().saveSkillFile(current.skillName, file.path, current.draft)
            _state.update { it.copy(saving = false, message = "已保存 ${file.path}") }
        }
    }
}
