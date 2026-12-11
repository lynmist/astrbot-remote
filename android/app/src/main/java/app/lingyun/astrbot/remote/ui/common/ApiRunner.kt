package app.lingyun.astrbot.remote.ui.common

import app.lingyun.astrbot.remote.core.net.AstrException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** 没有连接时的统一文案，跟 [AstrException.NoConnection] 保持一致。 */
const val NO_CONNECTION: String = AstrException.NO_CONNECTION

/** 异常自带的文案优先，空白走兜底：界面只需要一句能看懂的话。 */
fun Throwable.displayMessage(fallback: String = "请求失败"): String =
    message?.takeIf { it.isNotBlank() } ?: fallback

/** 401/403 不是普通错误，界面该显示「被锁」与换凭据的入口。 */
fun Throwable.isPermissionDenied(): Boolean =
    this is AstrException.Unauthorized || this is AstrException.Forbidden

/**
 * 调接口的统一入口。协程取消必须原样抛出：`runCatching` / `catch (Exception)`
 * 会把它当成业务失败，页面关掉之后还在写错误状态。
 * 其余异常折成 [Result]，调用方只关心成功与失败两路。
 */
suspend fun <T> apiCall(block: suspend () -> T): Result<T> =
    try {
        Result.success(block())
    } catch (cancel: CancellationException) {
        throw cancel
    } catch (error: Exception) {
        Result.failure(error)
    }

/**
 * [apiCall] 的「整段 UI 动作」版本：带乐观更新回滚、busy 标记的整块逻辑用它。
 * [block] 内部仍可自己写 `try/finally`；取消不会被 [onError] 吞掉。
 */
fun CoroutineScope.launchApi(
    onError: (Throwable) -> Unit,
    block: suspend () -> Unit,
): Job = launch {
    try {
        block()
    } catch (cancel: CancellationException) {
        throw cancel
    } catch (error: Exception) {
        onError(error)
    }
}
