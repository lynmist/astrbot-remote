package app.lingyun.astrbot.remote.ui.knowledge

import android.content.Context
import androidx.lifecycle.viewModelScope
import app.lingyun.astrbot.remote.core.api.KnowledgeDocument
import app.lingyun.astrbot.remote.core.conn.ActiveConnection
import app.lingyun.astrbot.remote.core.net.AstrBaseUrl
import app.lingyun.astrbot.remote.core.net.FileUploader
import app.lingyun.astrbot.remote.core.net.PinnedTls
import app.lingyun.astrbot.remote.core.profile.ProfileStore
import app.lingyun.astrbot.remote.ui.common.ConnectionAwareViewModel
import app.lingyun.astrbot.remote.ui.common.apiCall
import app.lingyun.astrbot.remote.ui.common.displayMessage
import app.lingyun.astrbot.remote.ui.common.launchApi
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import javax.inject.Inject

/** 单个知识库的文档：列表、上传（multipart）、删除。上传后服务端异步切分。 */
@HiltViewModel
class KnowledgeDocsViewModel @Inject constructor(
    store: ProfileStore,
    http: OkHttpClient,
    @ApplicationContext private val context: Context,
) : ConnectionAwareViewModel(store, http) {

    data class UiState(
        val kbId: String = "",
        val docs: List<KnowledgeDocument> = emptyList(),
        val loading: Boolean = true,
        val uploading: Boolean = false,
        val error: String? = null,
        val message: String? = null,
        val busy: String? = null,
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state

    fun load(kbId: String) {
        _state.update { it.copy(kbId = kbId, loading = true, error = null) }
        viewModelScope.launch {
            val loaded = apiCall { requireApi().knowledgeDocuments(kbId) }
            _state.update { current ->
                loaded.fold(
                    onSuccess = { payload ->
                        current.copy(docs = payload.items, loading = false, error = null)
                    },
                    onFailure = { failure ->
                        current.copy(loading = false, error = failure.displayMessage("读取文档失败"))
                    },
                )
            }
        }
    }

    fun upload(bytes: ByteArray, filename: String) {
        val kbId = _state.value.kbId
        if (kbId.isBlank() || _state.value.uploading) return
        _state.update { it.copy(uploading = true, error = null, message = "正在上传 $filename…") }
        viewModelScope.launch {
            val profile = ActiveConnection.profile(store)
            if (profile == null || profile.jwt.isNullOrBlank()) {
                _state.update { it.copy(uploading = false, error = "上传文档需要管理员会话") }
                return@launch
            }
            val base = runCatching { AstrBaseUrl.parse(profile.baseUrl) }.getOrNull()
            if (base == null) {
                _state.update { it.copy(uploading = false, error = "连接地址无效") }
                return@launch
            }
            runCatching {
                FileUploader(PinnedTls.client(http, profile.certFingerprint))
                    .uploadKnowledgeDocument(
                        baseUrl = base,
                        headers = ActiveConnection.authHeaders(profile),
                        kbId = kbId,
                        bytes = bytes,
                        filename = filename,
                    )
            }.onSuccess { message ->
                _state.update { it.copy(uploading = false, message = message) }
                load(kbId)
            }.onFailure { error ->
                _state.update { it.copy(uploading = false, error = error.message ?: "上传失败") }
            }
        }
    }

    fun delete(doc: KnowledgeDocument) {
        val kbId = _state.value.kbId
        if (kbId.isBlank() || _state.value.busy != null) return
        _state.update { it.copy(busy = doc.id, error = null) }
        viewModelScope.launchApi(
            onError = { failure ->
                _state.update { it.copy(busy = null, error = failure.displayMessage("删除失败")) }
            },
        ) {
            requireApi().deleteKnowledgeDocument(kbId, doc.id)
            _state.update {
                it.copy(
                    busy = null,
                    message = "已删除 ${doc.name}",
                    docs = it.docs.filterNot { row -> row.id == doc.id },
                )
            }
        }
    }
}
