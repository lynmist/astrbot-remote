package app.lingyun.astrbot.remote.core.notify

import app.lingyun.astrbot.remote.core.api.ChatSession

/**
 * 会话有没有新消息，靠 `updated_at` 变化判断。第一次见到的会话只记基线、不提醒；
 * 没有 `updated_at` 的会话直接跳过。
 */
internal fun newChatSessions(
    sessions: List<ChatSession>,
    seen: Map<String, String>,
): List<ChatSession> = sessions.filter { session ->
    val previous = seen[session.id] ?: return@filter false
    val current = session.updatedAt ?: return@filter false
    current != previous
}
