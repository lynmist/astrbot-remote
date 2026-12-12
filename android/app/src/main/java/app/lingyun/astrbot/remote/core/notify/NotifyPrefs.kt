package app.lingyun.astrbot.remote.core.notify

import app.lingyun.astrbot.remote.core.profile.StringStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 通知开关、「已经提醒过的失败」和等待完成的备份任务，跟连接档案放同一个 DataStore，但键独立。
 * 失败键里带 last_run_at，所以同一个任务再次失败还会再提醒一次。
 */
class NotifyPrefs(private val store: StringStore) {

    private val mutex = Mutex()

    val enabled: Flow<Boolean> = store.observe(KEY_ENABLED).map { value -> value == "true" }

    suspend fun isEnabled(): Boolean = enabled.first()

    suspend fun setEnabled(value: Boolean) {
        store.put(KEY_ENABLED, value.toString())
    }

    suspend fun notifiedFailures(): Set<String> = lines(KEY_NOTIFIED)

    suspend fun setNotifiedFailures(tokens: Set<String>) {
        store.put(KEY_NOTIFIED, tokens.sorted().joinToString("\n"))
    }

    suspend fun pendingBackupTasks(): Set<String> = lines(KEY_BACKUP_TASKS)

    suspend fun addPendingBackupTask(taskId: String) {
        if (taskId.isBlank()) return
        mutex.withLock {
            store.put(KEY_BACKUP_TASKS, (lines(KEY_BACKUP_TASKS) + taskId).sorted().joinToString("\n"))
        }
    }

    suspend fun removePendingBackupTask(taskId: String) {
        mutex.withLock {
            store.put(KEY_BACKUP_TASKS, (lines(KEY_BACKUP_TASKS) - taskId).sorted().joinToString("\n"))
        }
    }

    /** session id → updated_at；Worker 靠它判断会话有没有新消息。 */
    suspend fun chatSeen(): Map<String, String> =
        lines(KEY_CHAT_SEEN).mapNotNull { line ->
            val at = line.lastIndexOf('@')
            if (at <= 0) null else line.substring(0, at) to line.substring(at + 1)
        }.toMap()

    suspend fun setChatSeen(seen: Map<String, String>) {
        mutex.withLock { writeChatSeen(seen) }
    }

    /** 聊天页打开/刷新时把已经看到的会话合并进基线；只覆盖传入的 id。 */
    suspend fun mergeChatSeen(entries: Map<String, String>) {
        if (entries.isEmpty()) return
        mutex.withLock {
            val merged = chatSeen().toMutableMap()
            entries.forEach { (id, updatedAt) ->
                if (id.isNotBlank() && updatedAt.isNotBlank()) merged[id] = updatedAt
            }
            writeChatSeen(merged)
        }
    }

    private suspend fun writeChatSeen(seen: Map<String, String>) {
        store.put(
            KEY_CHAT_SEEN,
            seen.entries
                .sortedBy { it.key }
                .joinToString("\n") { (id, updatedAt) -> "$id@$updatedAt" },
        )
    }

    private suspend fun lines(key: String): Set<String> =
        store.observe(key).first().orEmpty()
            .split('\n')
            .filter { it.isNotBlank() }
            .toSet()

    private companion object {
        const val KEY_ENABLED = "notify_enabled"
        const val KEY_NOTIFIED = "notify_cron_failures"
        const val KEY_BACKUP_TASKS = "notify_backup_tasks"
        const val KEY_CHAT_SEEN = "notify_chat_seen"
    }
}
