package app.lingyun.astrbot.remote.ui.adapters

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.lingyun.astrbot.remote.core.api.AstrApi
import app.lingyun.astrbot.remote.core.api.BotConfig
import app.lingyun.astrbot.remote.core.api.BotType
import app.lingyun.astrbot.remote.core.api.PlatformStat
import app.lingyun.astrbot.remote.core.net.AstrBaseUrl
import app.lingyun.astrbot.remote.core.net.AstrClient
import app.lingyun.astrbot.remote.core.net.AstrCredential
import app.lingyun.astrbot.remote.core.net.AstrException
import app.lingyun.astrbot.remote.core.net.PinnedTls
import app.lingyun.astrbot.remote.core.profile.ProfileStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import javax.inject.Inject

@HiltViewModel
class AdaptersViewModel @Inject constructor(
    private val store: ProfileStore,
    private val http: OkHttpClient,
) : ViewModel() {

    data class Row(
        val bot: BotConfig,
        val typeTitle: String,
        val stat: PlatformStat?,
    )

    data class UiState(
        val rows: List<Row> = emptyList(),
        val running: Int = 0,
        val stopped: Int = 0,
        val errors: Int = 0,
        val loading: Boolean = false,
        val locked: Boolean = false,
        val error: String? = null,
        val message: String? = null,
    )

    private val _state = MutableStateFlow(UiState(loading = true))
    val state: StateFlow<UiState> = _state

    /** 每行同一时间只允许一个切换请求，连点不会发出多个 PATCH。 */
    private val toggling = MutableStateFlow<Set<String>>(emptySet())

    fun refresh() {
        viewModelScope.launch {
            val api = currentApi() ?: run {
                _state.update { it.copy(error = "还没有可用的连接", loading = false) }
                return@launch
            }

            _state.update { it.copy(loading = true, error = null) }

            val types = runCatching { api.botTypes() }.getOrElse { emptyList() }
            val botsResult = runCatching { api.bots() }
            val bots = botsResult.getOrNull()
            if (bots == null) {
                val failure = botsResult.exceptionOrNull()
                _state.update {
                    it.copy(
                        loading = false,
                        locked = failure is AstrException.Forbidden || failure is AstrException.Unauthorized,
                        error = if (failure is AstrException.Forbidden) null else failure?.message ?: "读取失败",
                    )
                }
                return@launch
            }

            val stats = runCatching { api.botsStats() }.getOrNull()
            val rows = bots.map { bot ->
                Row(
                    bot = bot,
                    typeTitle = typeTitle(bot.type, types),
                    stat = stats?.platforms?.firstOrNull { it.id == bot.id },
                )
            }

            _state.update {
                it.copy(
                    rows = rows,
                    running = rows.count { row -> row.bot.enable },
                    stopped = rows.count { row -> !row.bot.enable },
                    errors = stats?.summary?.error ?: 0,
                    loading = false,
                    locked = false,
                    error = null,
                )
            }
        }
    }

    fun toggle(row: Row) {
        if (row.bot.id in toggling.value) return
        toggling.update { it + row.bot.id }
        val target = !row.bot.enable
        // 先改本地，失败再翻回来：开关不该等一个来回。
        _state.update { current ->
            current.copy(rows = current.rows.map { if (it.bot.id == row.bot.id) it.copy(bot = it.bot.copy(enable = target)) else it })
        }
        viewModelScope.launch {
            try {
                val api = currentApi() ?: return@launch
                api.setBotEnabled(row.bot.id, target)
                _state.update { it.copy(message = "${row.typeTitle} 已${if (target) "启用" else "停用"}") }
                refresh()
            } catch (e: AstrException) {
                _state.update { current ->
                    current.copy(
                        rows = current.rows.map {
                            if (it.bot.id == row.bot.id) it.copy(bot = it.bot.copy(enable = row.bot.enable)) else it
                        },
                        message = e.message ?: "切换失败",
                    )
                }
            } finally {
                toggling.update { it - row.bot.id }
            }
        }
    }

    fun clearMessage() {
        _state.update { it.copy(message = null) }
    }

    private suspend fun currentApi(): AstrApi? {
        val profiles = store.profiles().first()
        val activeId = store.activeId().first()
        val profile = profiles.firstOrNull { it.id == activeId } ?: profiles.firstOrNull() ?: return null
        val credential = when {
            profile.hasAdmin -> AstrCredential.Session(profile.jwt!!)
            profile.hasApiKey -> AstrCredential.ApiKey(profile.apiKey!!)
            else -> AstrCredential.None
        }
        return try {
            AstrApi(
                AstrClient(
                    AstrBaseUrl.parse(profile.baseUrl),
                    credential,
                    PinnedTls.client(http, profile.certFingerprint),
                ),
            )
        } catch (e: AstrException) {
            null
        }
    }

    private fun typeTitle(type: String, types: List<BotType>): String =
        types.firstOrNull { it.type == type }?.title ?: type
}
