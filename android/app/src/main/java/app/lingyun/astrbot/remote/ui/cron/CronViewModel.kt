package app.lingyun.astrbot.remote.ui.cron

import androidx.lifecycle.viewModelScope
import app.lingyun.astrbot.remote.core.api.CronJob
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
    store: ProfileStore,
    http: OkHttpClient,
) : ConnectionAwareViewModel(store, http) {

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
            val jobs = apiCall { requireApi().cronJobs() }
            _state.update { current ->
                jobs.fold(
                    onSuccess = { rows -> current.copy(rows = rows, loading = false, error = null) },
                    onFailure = { failure -> current.copy(loading = false, error = failure.displayMessage("读取失败")) },
                )
            }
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
        viewModelScope.launchApi(
            onError = { failure ->
                _state.update {
                    it.copy(
                        busyId = null,
                        rows = it.rows.map { row -> if (row.id == job.id) row.copy(enabled = job.enabled) else row },
                        error = failure.displayMessage("切换失败"),
                    )
                }
            },
        ) {
            requireApi().updateCronJob(job.id, buildJsonObject { put("enabled", JsonPrimitive(enabled)) })
            _state.update { it.copy(busyId = null, message = "${job.title} 已${if (enabled) "启用" else "停用"}") }
            refresh()
        }
    }

    fun runNow(job: CronJob) {
        if (_state.value.busyId != null) return
        _state.update { it.copy(busyId = job.id, message = null) }
        viewModelScope.launchApi(
            onError = { failure ->
                _state.update { it.copy(busyId = null, error = failure.displayMessage("触发失败")) }
            },
        ) {
            requireApi().runCronJob(job.id)
            _state.update { it.copy(busyId = null, message = "已触发 ${job.title}") }
        }
    }

    fun delete(job: CronJob) {
        viewModelScope.launchApi(
            onError = { failure ->
                _state.update { it.copy(error = failure.displayMessage("删除失败")) }
            },
        ) {
            requireApi().deleteCronJob(job.id)
            _state.update { it.copy(message = "已删除 ${job.title}", rows = it.rows.filterNot { row -> row.id == job.id }) }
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
        viewModelScope.launchApi(
            onError = { failure ->
                _state.update { it.copy(editor = it.editor.copy(busy = false, error = failure.displayMessage("保存失败"))) }
            },
        ) {
            val jobId = editor.jobId
            if (jobId == null) requireApi().createCronJob(payload) else requireApi().updateCronJob(jobId, payload)
            _state.update { it.copy(editor = EditorState(), message = "已保存 $name") }
            refresh()
        }
    }
}
