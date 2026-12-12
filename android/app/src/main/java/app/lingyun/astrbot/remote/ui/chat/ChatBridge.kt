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

    fun fill(text: String) {
        _commands.tryEmit(Command.Fill(text))
    }

    fun send(text: String) {
        _commands.tryEmit(Command.Send(text))
    }
}
