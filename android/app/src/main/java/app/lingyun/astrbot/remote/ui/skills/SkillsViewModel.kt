package app.lingyun.astrbot.remote.ui.skills

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.lingyun.astrbot.remote.core.api.JsonTree
import app.lingyun.astrbot.remote.core.conn.ActiveConnection
import app.lingyun.astrbot.remote.core.net.AstrBaseUrl
import app.lingyun.astrbot.remote.core.net.FileUploader
import app.lingyun.astrbot.remote.core.net.PinnedTls
import app.lingyun.astrbot.remote.core.profile.ProfileStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.OkHttpClient
import javax.inject.Inject

@HiltViewModel
class SkillsViewModel @Inject constructor(
    private val store: ProfileStore,
    private val http: OkHttpClient,
) : ViewModel() {

    data class SkillRow(
        val name: String,
        val description: String?,
        val active: Boolean?,
    )

    data class UiState(
        val rows: List<SkillRow> = emptyList(),
        val loading: Boolean = true,
        val error: String? = null,
        val toggling: Set<String> = emptySet(),
        val deleting: String? = null,
        val installing: Boolean = false,
        /** 服务端是 Shipyard Neo 沙箱时，Skills 页才显示「本地 / Neo」切换。 */
        val neoAvailable: Boolean = false,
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
            val result = runCatching { api.skillsRaw() }
            val raw = result.getOrNull()
            if (raw == null) {
                _state.update {
                    it.copy(loading = false, error = result.exceptionOrNull()?.message ?: "读取失败")
                }
                return@launch
            }

            val array = when (raw) {
                is JsonArray -> raw
                is JsonObject -> raw["skills"] as? JsonArray ?: JsonArray(emptyList())
                else -> JsonArray(emptyList())
            }

            val rows = array.mapNotNull { element ->
                val obj = element as? JsonObject ?: return@mapNotNull null
                val name = JsonTree.stringOf(obj["name"])
                    .ifBlank { JsonTree.stringOf(obj["id"]) }
                    .ifBlank { JsonTree.stringOf(obj["skill_name"]) }
                if (name.isBlank()) return@mapNotNull null
                val description = JsonTree.stringOf(obj["description"])
                    .ifBlank { JsonTree.stringOf(obj["desc"]) }
                    .ifBlank { JsonTree.stringOf(obj["summary"]) }
                    .takeIf { it.isNotBlank() }
                val active = (obj["active"] as? JsonPrimitive)?.content?.toBooleanStrictOrNull()
                    ?: (obj["enabled"] as? JsonPrimitive)?.content?.toBooleanStrictOrNull()
                SkillRow(name = name, description = description, active = active)
            }

            // 和桌面端一致的判断：runtime=sandbox 且 driver=shipyard_neo 才出现 Neo 技能。
            val neoAvailable = runCatching { api.systemConfig() }.getOrNull()?.let { payload ->
                val settings = payload.config["provider_settings"] as? JsonObject
                val runtime = JsonTree.stringOf(settings?.get("computer_use_runtime"))
                val booter = JsonTree.stringOf((settings?.get("sandbox") as? JsonObject)?.get("booter"))
                runtime == "sandbox" && booter == "shipyard_neo"
            } ?: false

            _state.update {
                it.copy(
                    rows = rows,
                    loading = false,
                    error = null,
                    neoAvailable = neoAvailable,
                )
            }
        }
    }

    /** 先翻本地再发请求，失败翻回来，和适配器开关同一套处理。 */
    fun toggle(row: SkillRow) {
        val current = row.active ?: return
        val target = !current
        if (row.name in _state.value.toggling) return
        _state.update {
            it.copy(
                toggling = it.toggling + row.name,
                rows = it.rows.map { skill -> if (skill.name == row.name) skill.copy(active = target) else skill },
            )
        }
        viewModelScope.launch {
            try {
                val api = ActiveConnection.api(store, http) ?: return@launch
                api.setSkillEnabled(row.name, target)
                _state.update { it.copy(toggling = it.toggling - row.name, error = null) }
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        toggling = it.toggling - row.name,
                        rows = it.rows.map { skill -> if (skill.name == row.name) skill.copy(active = current) else skill },
                        error = e.message ?: "切换失败",
                    )
                }
            }
        }
    }

    /** 删除 Skill；服务端按名字删，确认放界面。 */
    fun delete(row: SkillRow) {
        if (_state.value.deleting != null) return
        _state.update { it.copy(deleting = row.name, error = null) }
        viewModelScope.launch {
            val api = ActiveConnection.api(store, http)
            if (api == null) {
                _state.update { it.copy(deleting = null, error = "还没有可用的连接") }
                return@launch
            }
            try {
                api.deleteSkill(row.name)
                _state.update {
                    it.copy(
                        deleting = null,
                        message = "已删除 ${row.name}",
                        rows = it.rows.filterNot { skill -> skill.name == row.name },
                    )
                }
            } catch (e: Exception) {
                _state.update { it.copy(deleting = null, error = e.message ?: "删除失败") }
            }
        }
    }

    /** 本地 ZIP 安装：`POST /skills` multipart，服务端只收 .zip，成功后刷新列表。 */
    fun installZip(bytes: ByteArray, filename: String) {
        if (_state.value.installing) return
        _state.update { it.copy(installing = true, message = "正在安装 $filename…") }
        viewModelScope.launch {
            val profile = ActiveConnection.profile(store)
            if (profile == null) {
                _state.update { it.copy(installing = false, message = "还没有可用的连接") }
                return@launch
            }
            val base = runCatching { AstrBaseUrl.parse(profile.baseUrl) }.getOrNull()
            if (base == null) {
                _state.update { it.copy(installing = false, message = "连接地址无效") }
                return@launch
            }
            runCatching {
                FileUploader(PinnedTls.client(http, profile.certFingerprint))
                    .uploadSkillZip(base, ActiveConnection.authHeaders(profile), bytes, filename)
            }.onSuccess { name ->
                _state.update { it.copy(installing = false, message = "已安装 $name") }
                refresh()
            }.onFailure { error ->
                _state.update {
                    it.copy(installing = false, message = "安装失败：${error.message ?: "未知错误"}")
                }
            }
        }
    }
}
