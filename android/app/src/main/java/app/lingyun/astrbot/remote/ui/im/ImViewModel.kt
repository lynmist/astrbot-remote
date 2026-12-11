package app.lingyun.astrbot.remote.ui.im

import androidx.lifecycle.viewModelScope
import app.lingyun.astrbot.remote.core.api.ImUmo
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

/**
 * IM 推送只有两步：拿平台 id 列表，然后按 `umo` 发一条文本。
 * 平台列表来自配置而不是运行态，离线平台也会出现，真正失败在发送时才会报。
 */
@HiltViewModel
class ImViewModel @Inject constructor(
    store: ProfileStore,
    http: OkHttpClient,
) : ConnectionAwareViewModel(store, http) {

    data class UiState(
        val loading: Boolean = true,
        val bots: List<String> = emptyList(),
        val bot: String = "",
        val group: Boolean = true,
        val sessionId: String = "",
        val text: String = "",
        val sending: Boolean = false,
        val error: String? = null,
        val sent: String? = null,
    ) {
        val umo: String
            get() = ImUmo.of(bot, if (group) ImUmo.GROUP else ImUmo.FRIEND, sessionId)

        val ready: Boolean
            get() = bot.isNotBlank() && sessionId.isNotBlank() && text.isNotBlank() && !sending
    }

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state

    fun load() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }

            val loaded = apiCall { requireApi().imBots() }
            _state.update { current ->
                loaded.fold(
                    onSuccess = { bots ->
                        current.copy(
                            loading = false,
                            bots = bots,
                            bot = current.bot.takeIf { value -> value in bots } ?: bots.firstOrNull().orEmpty(),
                        )
                    },
                    onFailure = { failure -> current.copy(loading = false, error = failure.displayMessage("读取平台列表失败")) },
                )
            }
        }
    }

    fun setBot(value: String) = _state.update { it.copy(bot = value, sent = null) }

    fun setGroup(value: Boolean) = _state.update { it.copy(group = value, sent = null) }

    fun setSessionId(value: String) = _state.update { it.copy(sessionId = value, sent = null) }

    fun setText(value: String) = _state.update { it.copy(text = value, sent = null) }

    fun send() {
        val current = _state.value
        if (!current.ready) return

        _state.update { it.copy(sending = true, error = null, sent = null) }
        viewModelScope.launchApi(
            onError = { failure ->
                _state.update { it.copy(sending = false, error = failure.displayMessage("发送失败")) }
            },
        ) {
            requireApi().sendImMessage(current.umo, current.text.trim())
            _state.update {
                it.copy(sending = false, text = "", sent = "已发送 · ${current.umo}")
            }
        }
    }
}
