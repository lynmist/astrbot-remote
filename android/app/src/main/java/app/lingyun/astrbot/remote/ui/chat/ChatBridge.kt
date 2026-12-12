package app.lingyun.astrbot.remote.ui.chat

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 工作台卡片（bridge 的 `chat:fill` / `chat:send`）→ 聊天页的通道。
 * 两边是不同的导航目的地、不同的 ViewModel 实例，用一个 App 级 SharedFlow 传命令。
 */
@Singleton
class ChatBridge @Inject constructor() {

    sealed interface Command {
        data class Fill(val text: String) : Command
        data class Send(val text: String) : Command
    }

    private val _commands = MutableSharedFlow<Command>(extraBufferCapacity = 8)
    val commands: SharedFlow<Command> = _commands

    @Volatile
    private var activeSessionId: String? = null

    @Volatile
    private var sending: Boolean = false

    /** ChatViewModel 同步过来的当前状态，工作台在投递命令前用它判断能不能发。 */
    val sessionId: String?
        get() = activeSessionId

    val canSend: Boolean
        get() = activeSessionId != null && !sending

    fun updateState(sessionId: String?, sending: Boolean) {
        activeSessionId = sessionId
        this.sending = sending
    }

    fun fill(text: String): Boolean = _commands.tryEmit(Command.Fill(text))

    fun send(text: String): Boolean = _commands.tryEmit(Command.Send(text))
}
