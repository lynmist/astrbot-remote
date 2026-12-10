package app.lingyun.astrbot.remote.ui.skills

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.lingyun.astrbot.remote.core.api.SkillEntry
import app.lingyun.astrbot.remote.core.api.SkillFilePayload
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
class SkillFilesViewModel @Inject constructor(
    private val store: ProfileStore,
    private val http: OkHttpClient,
) : ViewModel() {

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
            val api = ActiveConnection.api(store, http) ?: run {
                _state.update { it.copy(loading = false, error = "还没有可用的连接") }
                return@launch
            }
            val result = runCatching { api.skillFiles(skillName, path) }
            val payload = result.getOrNull()
            if (payload == null) {
                _state.update {
                    it.copy(loading = false, error = result.exceptionOrNull()?.message ?: "读取失败")
                }
                return@launch
            }
            _state.update {
                it.copy(
                    loading = false,
                    path = payload.path,
                    entries = payload.entries,
                    error = null,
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
            val api = ActiveConnection.api(store, http) ?: run {
                _state.update { it.copy(loading = false, error = "还没有可用的连接") }
                return@launch
            }
            val result = runCatching { api.skillFile(skillName, path) }
            val file = result.getOrNull()
            if (file == null) {
                _state.update {
                    it.copy(loading = false, error = result.exceptionOrNull()?.message ?: "读取文件失败")
                }
                return@launch
            }
            _state.update {
                it.copy(loading = false, file = file, draft = file.content, error = null)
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
        viewModelScope.launch {
            _state.update { it.copy(saving = true, error = null, message = null) }
            val api = ActiveConnection.api(store, http) ?: run {
                _state.update { it.copy(saving = false, error = "还没有可用的连接") }
                return@launch
            }
            try {
                api.saveSkillFile(current.skillName, file.path, current.draft)
                _state.update { it.copy(saving = false, message = "已保存 ${file.path}") }
            } catch (e: AstrException) {
                _state.update { it.copy(saving = false, error = e.message ?: "保存失败") }
            }
        }
    }
}
