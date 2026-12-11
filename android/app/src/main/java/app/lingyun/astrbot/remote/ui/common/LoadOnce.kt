package app.lingyun.astrbot.remote.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect

/**
 * 列表页进入时按 TTL 决定是否重新拉取。详情页返回、tab 切换都会重建 Composable，
 * 但 30 秒内的重复进入不该再打一轮网络；手动「刷新」按钮仍然直接请求。
 */
object ScreenLoadGate {
    private const val DEFAULT_TTL_MS = 30_000L
    private val lastLoaded = HashMap<String, Long>()

    @Synchronized
    fun shouldLoad(key: String, ttlMs: Long = DEFAULT_TTL_MS): Boolean {
        val now = System.currentTimeMillis()
        if (now - (lastLoaded[key] ?: 0L) < ttlMs) return false
        lastLoaded[key] = now
        return true
    }

    /** 测试用：忘记所有记录。 */
    @Synchronized
    fun reset() = lastLoaded.clear()
}

@Composable
fun LoadOnce(
    key: String,
    ttlMs: Long = 30_000L,
    block: () -> Unit,
) {
    LaunchedEffect(key) {
        if (ScreenLoadGate.shouldLoad(key, ttlMs)) block()
    }
}
