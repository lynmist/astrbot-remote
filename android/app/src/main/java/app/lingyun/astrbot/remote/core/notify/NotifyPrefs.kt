package app.lingyun.astrbot.remote.core.notify

import app.lingyun.astrbot.remote.core.profile.StringStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/**
 * 通知开关和「已经提醒过的失败」跟连接档案放同一个 DataStore，但键独立。
 * 失败键里带 last_run_at，所以同一个任务再次失败还会再提醒一次。
 */
class NotifyPrefs(private val store: StringStore) {

    val enabled: Flow<Boolean> = store.observe(KEY_ENABLED).map { value -> value == "true" }

    suspend fun isEnabled(): Boolean = enabled.first()

    suspend fun setEnabled(value: Boolean) {
        store.put(KEY_ENABLED, value.toString())
    }

    suspend fun notifiedFailures(): Set<String> =
        store.observe(KEY_NOTIFIED).first().orEmpty()
            .split('\n')
            .filter { it.isNotBlank() }
            .toSet()

    suspend fun setNotifiedFailures(tokens: Set<String>) {
        store.put(KEY_NOTIFIED, tokens.sorted().joinToString("\n"))
    }

    private companion object {
        const val KEY_ENABLED = "notify_enabled"
        const val KEY_NOTIFIED = "notify_cron_failures"
    }
}
