package app.lingyun.astrbot.remote.ui.skills

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.lingyun.astrbot.remote.core.api.AstrApi
import app.lingyun.astrbot.remote.core.api.NeoSkillItem
import app.lingyun.astrbot.remote.core.api.NeoSkillParser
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

/** Shipyard Neo 的候选 / 发布页。只做评估、发布与停用回滚，删除/同步/payload 留在桌面端。 */
@HiltViewModel
class NeoSkillsViewModel @Inject constructor(
    private val store: ProfileStore,
    private val http: OkHttpClient,
) : ViewModel() {

    data class UiState(
        val loading: Boolean = true,
        val candidates: List<NeoSkillItem> = emptyList(),
        val releases: List<NeoSkillItem> = emptyList(),
        val error: String? = null,
        val message: String? = null,
        /** 正在执行的动作 key，比如 `promote:<id>:canary`。 */
        val busy: String? = null,
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state

    fun refresh() = load(null)

    private fun load(message: String?) {
        _state.update { it.copy(loading = true, error = null, message = message) }
        viewModelScope.launch {
            val api = ActiveConnection.api(store, http) ?: run {
                _state.update { it.copy(loading = false, error = "还没有可用的连接") }
                return@launch
            }
            val candidatesResult = runCatching { api.neoCandidates() }
            val releasesResult = runCatching { api.neoReleases() }
            val candidates = candidatesResult.getOrNull()
            val releases = releasesResult.getOrNull()
            if (candidates == null && releases == null) {
                _state.update {
                    it.copy(
                        loading = false,
                        error = candidatesResult.exceptionOrNull()?.message
                            ?: releasesResult.exceptionOrNull()?.message
                            ?: "读取 Neo 技能失败",
                    )
                }
                return@launch
            }
            _state.update {
                it.copy(
                    loading = false,
                    candidates = candidates?.let(NeoSkillParser::parse).orEmpty(),
                    releases = releases?.let(NeoSkillParser::parse).orEmpty(),
                    error = null,
                )
            }
        }
    }

    fun evaluate(item: NeoSkillItem, passed: Boolean) {
        mutate(
            key = "eval:${item.id}",
            success = "已${if (passed) "通过" else "拒绝"} ${item.skillKey}",
        ) { api -> api.evaluateNeoCandidate(item.id, passed) }
    }

    fun promote(item: NeoSkillItem, stage: String) {
        mutate(
            key = "promote:${item.id}:$stage",
            success = "已发布 ${item.skillKey} 到 $stage",
        ) { api -> api.promoteNeoCandidate(item.id, stage) }
    }

    fun rollback(item: NeoSkillItem) {
        mutate(
            key = "rollback:${item.id}",
            success = "已${if (item.active) "停用" else "回滚"} ${item.skillKey}",
        ) { api -> api.rollbackNeoRelease(item.id) }
    }

    fun deleteCandidate(item: NeoSkillItem) {
        mutate(
            key = "delete:${item.id}",
            success = "已删除候选 ${item.skillKey}",
        ) { api -> api.deleteNeoCandidate(item.id) }
    }

    fun deleteRelease(item: NeoSkillItem) {
        mutate(
            key = "delete:${item.id}",
            success = "已删除发布 ${item.skillKey}",
        ) { api -> api.deleteNeoRelease(item.id) }
    }

    private fun mutate(key: String, success: String, action: suspend (AstrApi) -> Unit) {
        if (_state.value.busy != null) return
        _state.update { it.copy(busy = key, error = null, message = null) }
        viewModelScope.launch {
            val api = ActiveConnection.api(store, http)
            if (api == null) {
                _state.update { it.copy(busy = null, error = "还没有可用的连接") }
                return@launch
            }
            try {
                action(api)
                _state.update { it.copy(busy = null) }
                load(success)
            } catch (e: AstrException) {
                _state.update { it.copy(busy = null, error = e.message ?: "操作失败") }
            }
        }
    }
}
