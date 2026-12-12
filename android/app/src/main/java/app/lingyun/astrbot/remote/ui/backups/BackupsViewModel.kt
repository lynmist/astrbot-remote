package app.lingyun.astrbot.remote.ui.backups

import android.content.Context
import androidx.lifecycle.viewModelScope
import app.lingyun.astrbot.remote.core.api.AstrApi
import app.lingyun.astrbot.remote.core.api.BackupItem
import app.lingyun.astrbot.remote.core.api.BackupPrecheck
import app.lingyun.astrbot.remote.core.api.BackupTask
import app.lingyun.astrbot.remote.core.conn.ActiveConnection
import app.lingyun.astrbot.remote.core.net.AstrBaseUrl
import app.lingyun.astrbot.remote.core.net.BackupDownloader
import app.lingyun.astrbot.remote.core.net.FileUploader
import app.lingyun.astrbot.remote.core.net.PinnedTls
import app.lingyun.astrbot.remote.core.notify.NotifyPrefs
import app.lingyun.astrbot.remote.core.profile.ProfileStore
import app.lingyun.astrbot.remote.ui.common.ConnectionAwareViewModel
import app.lingyun.astrbot.remote.ui.common.apiCall
import app.lingyun.astrbot.remote.ui.common.displayMessage
import app.lingyun.astrbot.remote.ui.common.launchApi
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.io.File
import javax.inject.Inject

/**
 * 备份页：列表、导出、预检查、导入、重命名、删除、下载。
 * 导出和导入都是后台任务，只能靠 `/backups/tasks/{id}` 轮询。
 * 下载走 `?token=<jwt>`，API Key 连接没有 JWT，直接提示需要管理员会话。
 */
@HiltViewModel
class BackupsViewModel @Inject constructor(
    store: ProfileStore,
    http: OkHttpClient,
    @ApplicationContext private val context: Context,
    private val notifyPrefs: NotifyPrefs,
) : ConnectionAwareViewModel(store, http) {

    data class UiState(
        val rows: List<BackupItem> = emptyList(),
        val total: Int = 0,
        val loading: Boolean = true,
        val error: String? = null,
        val message: String? = null,
        val busy: String? = null,
        val uploading: Boolean = false,
        val task: BackupTask? = null,
        val precheck: BackupPrecheck? = null,
        val precheckFile: String? = null,
        val downloading: String? = null,
        val saved: File? = null,
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state

    fun refresh() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            val loaded = apiCall { requireApi().backups() }
            _state.update { current ->
                loaded.fold(
                    onSuccess = { page -> current.copy(rows = page.items, total = page.total, loading = false, error = null) },
                    onFailure = { failure -> current.copy(loading = false, error = failure.displayMessage("读取备份失败")) },
                )
            }
        }
    }

    fun create() {
        if (_state.value.busy != null) return
        _state.update { it.copy(busy = "create", message = null) }
        viewModelScope.launchApi(
            onError = { failure ->
                _state.update { it.copy(busy = null, error = failure.displayMessage("创建备份失败")) }
            },
        ) {
            val api = requireApi()
            val taskId = api.createBackup()
            val token = backupToken(taskId)
            notifyPrefs.addPendingBackupTask(token)
            _state.update { it.copy(message = "已提交导出任务") }
            followTask(api, taskId, token)
        }
    }

    fun check(item: BackupItem) {
        if (_state.value.busy != null) return
        _state.update { it.copy(busy = item.filename, error = null) }
        viewModelScope.launchApi(
            onError = { failure ->
                _state.update { it.copy(busy = null, error = failure.displayMessage("预检查失败")) }
            },
        ) {
            val precheck = requireApi().checkBackup(item.filename)
            _state.update {
                it.copy(busy = null, precheck = precheck, precheckFile = item.filename)
            }
        }
    }

    fun dismissPrecheck() = _state.update { it.copy(precheck = null, precheckFile = null) }

    fun confirmImport() {
        val filename = _state.value.precheckFile ?: return
        if (_state.value.busy != null) return
        _state.update { it.copy(busy = "import", precheck = null, precheckFile = null, error = null) }
        viewModelScope.launchApi(
            onError = { failure ->
                _state.update { it.copy(busy = null, error = failure.displayMessage("导入失败")) }
            },
        ) {
            val api = requireApi()
            val taskId = api.importBackup(filename)
            val token = backupToken(taskId)
            notifyPrefs.addPendingBackupTask(token)
            _state.update { it.copy(message = "已提交导入任务") }
            followTask(api, taskId, token)
        }
    }

    fun rename(item: BackupItem, newName: String) {
        val value = newName.trim()
        if (value.isBlank()) {
            _state.update { it.copy(error = "新文件名不能为空") }
            return
        }
        viewModelScope.launchApi(
            onError = { failure ->
                _state.update { it.copy(error = failure.displayMessage("重命名失败")) }
            },
        ) {
            requireApi().renameBackup(item.filename, value)
            _state.update { it.copy(message = "已重命名为 $value") }
            refresh()
        }
    }

    fun delete(item: BackupItem) {
        viewModelScope.launchApi(
            onError = { failure ->
                _state.update { it.copy(error = failure.displayMessage("删除失败")) }
            },
        ) {
            requireApi().deleteBackup(item.filename)
            _state.update {
                it.copy(
                    message = "已删除 ${item.filename}",
                    rows = it.rows.filterNot { row -> row.filename == item.filename },
                    total = (it.total - 1).coerceAtLeast(0),
                )
            }
        }
    }

    fun download(item: BackupItem) {
        if (_state.value.downloading != null) return
        _state.update { it.copy(downloading = item.filename, error = null) }
        viewModelScope.launch {
            val profile = ActiveConnection.profile(store)
            val jwt = profile?.jwt
            if (profile == null || jwt.isNullOrBlank()) {
                _state.update { it.copy(downloading = null, error = "下载备份需要管理员会话") }
                return@launch
            }
            val base = runCatching { AstrBaseUrl.parse(profile.baseUrl) }.getOrNull()
            if (base == null) {
                _state.update { it.copy(downloading = null, error = "连接地址无效") }
                return@launch
            }
            runCatching {
                BackupDownloader(PinnedTls.client(http, profile.certFingerprint))
                    .download(
                        base = base,
                        headers = ActiveConnection.authHeaders(profile),
                        jwt = jwt,
                        filename = item.filename,
                        directory = File(context.cacheDir, "backups"),
                    )
            }.onSuccess { file ->
                _state.update { it.copy(downloading = null, saved = file, message = "已下载 ${item.filename}") }
            }.onFailure { error ->
                _state.update { it.copy(downloading = null, error = error.message ?: "下载失败") }
            }
        }
    }

    fun dismissSaved() = _state.update { it.copy(saved = null) }

    /** 直传 ZIP（`POST /backups/upload`），手机端备份一般不会超过单文件上限。 */
    fun uploadZip(bytes: ByteArray, filename: String) {
        if (_state.value.uploading) return
        _state.update { it.copy(uploading = true, error = null, message = "正在上传 $filename…") }
        viewModelScope.launch {
            val profile = ActiveConnection.profile(store)
            if (profile == null || profile.jwt.isNullOrBlank()) {
                _state.update { it.copy(uploading = false, error = "上传备份需要管理员会话") }
                return@launch
            }
            val base = runCatching { AstrBaseUrl.parse(profile.baseUrl) }.getOrNull()
            if (base == null) {
                _state.update { it.copy(uploading = false, error = "连接地址无效") }
                return@launch
            }
            runCatching {
                FileUploader(PinnedTls.client(http, profile.certFingerprint))
                    .uploadBackup(base, ActiveConnection.authHeaders(profile), bytes, filename)
            }.onSuccess { message ->
                _state.update { it.copy(uploading = false, message = message) }
                refresh()
            }.onFailure { error ->
                _state.update { it.copy(uploading = false, error = error.message ?: "上传失败") }
            }
        }
    }

    private suspend fun backupToken(taskId: String): String =
        "${ActiveConnection.profile(store)?.id.orEmpty()}|$taskId"

    private suspend fun followTask(api: AstrApi, taskId: String, token: String) {
        repeat(120) {
            delay(1_500)
            val task = apiCall { api.backupTask(taskId) }.getOrNull()
            if (task == null) {
                _state.update { it.copy(busy = null, error = "查询任务进度失败") }
                return
            }
            _state.update { it.copy(task = task) }
            if (task.done) {
                // 界面里已经看到结果，别让后台 Worker 再补一条过期通知。
                notifyPrefs.removePendingBackupTask(token)
                val ok = task.status == "completed"
                _state.update {
                    it.copy(
                        busy = null,
                        message = when {
                            ok && task.type == "import" -> "导入完成"
                            ok -> "导出完成"
                            else -> task.error ?: "任务失败"
                        },
                    )
                }
                if (ok) refresh()
                return
            }
        }
        _state.update { it.copy(busy = null, error = "任务超时，稍后刷新看结果") }
    }
}
