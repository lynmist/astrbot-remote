package app.lingyun.astrbot.remote.ui.cron

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.lingyun.astrbot.remote.core.api.AstrClient
import app.lingyun.astrbot.remote.core.api.CronJob
import app.lingyun.astrbot.remote.core.conn.ActiveConnection
import app.lingyun.astrbot.remote.core.net.AstrException
import app.lingyun.astrbot.remote.core.profile.ProfileStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.OkHttpClient
import javax.inject.Inject

/**
 * 定时任务：`GET/POST/PATCH/DELETE /cron/jobs`。
 * 创建只发 `name/cron_expression/session/note`，服务端把它们折进 payload；
 * 更新走局部 PATCH，只传改动的字段。
 */
@HiltViewModel
class CronViewModel @Inject constructor(
    private val store: ProfileStore,
    private val http: OkHttpClient,
) : ViewModel() {

    data class EditorState(
        val open: Boolean = false,
        val jobId: String? = null,
        val name: String = "",
        val cron: String = "",
        val session: String = "",
        val note: String = "",
        val busy: Boolean = false,
        val error: String? = null,
    )

    data class UiState(
        val rows: List<CronJob> = emptyList(),
        val loading: Boolean = true,
        val error: String? = null,
        val message: String? = null,
        val busyId: String? = null,
        val editor: EditorState = EditorState(),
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
            val result = runCatching { api.cronJobs() }
            val jobs = result.getOrNull()
            if (jobs == null) {
                _state.update {
                    it.copy(loading = false, error = result.exceptionOrNull()?.message ?: "读取失败")
                }
                return@launch
            }
            _state.update { it.copy(rows = jobs, loading = false, error = null) }
        }
    }

    fun toggle(job: CronJob, enabled: Boolean) {
        if (_state.value.busyId != null) return
        _state.update { current ->
            current.copy(
                busyId = job.id,
                rows = current.rows.map { if (it.id == job.id) it.copy(enabled = enabled) else it },
            )
        }
        viewModelScope.launch {
            val api = ActiveConnection.api(store, http) ?: return@launch
            try {
                api.updateCronJob(job.id, buildJsonObject { put("enabled", JsonPrimitive(enabled)) })
                _state.update { it.copy(busyId = null, message = "${job.title} 已${if (enabled) "启用" else "停用"}") }
                refresh()
            } catch (e: AstrException) {
                _state.update {
                    it.copy(
                        busyId = null,
                        rows = it.rows.map { row -> if (row.id == job.id) row.copy(enabled = job.enabled) else row },
                        error = e.message ?: "切换失败",
                    )
                }
            }
        }
    }

    fun runNow(job: CronJob) {
        if (_state.value.busyId != null) return
        _state.update { it.copy(busyId = job.id, message = null) }
        viewModelScope.launch {
            val api = ActiveConnection.api(store, http) ?: return@launch
            try {
                api.runCronJob(job.id)
                _state.update { it.copy(busyId = null, message = "已触发 ${job.title}") }
            } catch (e: AstrException) {
                _state.update { it.copy(busyId = null, error = e.message ?: "触发失败") }
            }
        }
    }

    fun delete(job: CronJob) {
        viewModelScope.launch {
            val api = ActiveConnection.api(store, http) ?: return@launch
            try {
                api.deleteCronJob(job.id)
                _state.update { it.copy(message = "已删除 ${job.title}", rows = it.rows.filterNot { row -> row.id == job.id }) }
            } catch (e: AstrException) {
                _state.update { it.copy(error = e.message ?: "删除失败") }
            }
        }
    }

    fun openCreate() {
        _state.update { it.copy(editor = EditorState(open = true)) }
    }

    fun openEdit(job: CronJob) {
        _state.update {
            it.copy(
                editor = EditorState(
                    open = true,
                    jobId = job.id,
                    name = job.name,
                    cron = job.cronExpression.orEmpty(),
                    session = job.session,
                    note = job.note.orEmpty(),
                ),
            )
        }
    }

    fun closeEditor() = _state.update { it.copy(editor = it.editor.copy(open = false)) }

    fun updateName(value: String) = _state.update { it.copy(editor = it.editor.copy(name = value, error = null)) }

    fun updateCron(value: String) = _state.update { it.copy(editor = it.editor.copy(cron = value, error = null)) }

    fun updateSession(value: String) = _state.update { it.copy(editor = it.editor.copy(session = value, error = null)) }

    fun updateNote(value: String) = _state.update { it.copy(editor = it.editor.copy(note = value, error = null)) }

    fun saveEditor() {
        val editor = _state.value.editor
        if (editor.busy) return
        val name = editor.name.trim()
        val cron = editor.cron.trim()
        if (name.isBlank()) {
            _state.update { it.copy(editor = editor.copy(error = "名称不能为空")) }
            return
        }
        if (cron.isBlank()) {
            _state.update { it.copy(editor = editor.copy(error = "cron 表达式不能为空，例如 0 9 * * *")) }
            return
        }

        val payload: JsonObject = buildJsonObject {
            put("name", JsonPrimitive(name))
            put("cron_expression", JsonPrimitive(cron))
            if (editor.session.isNotBlank()) put("session", JsonPrimitive(editor.session.trim()))
            if (editor.note.isNotBlank()) put("note", JsonPrimitive(editor.note.trim()))
            if (editor.jobId == null) put("enabled", JsonPrimitive(true))
        }

        _state.update { it.copy(editor = editor.copy(busy = true, error = null)) }
        viewModelScope.launch {
            val api = ActiveConnection.api(store, http)
            if (api == null) {
                _state.update { it.copy(editor = it.editor.copy(busy = false, error = "还没有可用的连接")) }
                return@launch
            }
            try {
                val jobId = editor.jobId
                if (jobId == null) api.createCronJob(payload) else api.updateCronJob(jobId, payload)
                _state.update { it.copy(editor = EditorState(), message = "已保存 $name") }
                refresh()
            } catch (e: AstrException) {
                _state.update { it.copy(editor = it.editor.copy(busy = false, error = e.message ?: "保存失败")) }
            }
        }
    }
}
