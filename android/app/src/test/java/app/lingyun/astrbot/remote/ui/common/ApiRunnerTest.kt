package app.lingyun.astrbot.remote.ui.common

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ApiRunnerTest {

    @Test
    fun `apiCall wraps failures and keeps the server message`() = runBlocking {
        val result = apiCall<Unit> { error("插件未安装") }

        assertTrue(result.isFailure)
        assertEquals("插件未安装", result.exceptionOrNull()?.displayMessage("读取失败"))
    }

    @Test
    fun `apiCall rethrows cancellation instead of reporting it`() = runBlocking {
        var reached = false
        try {
            apiCall<Unit> { throw CancellationException("页面关掉了") }
        } catch (cancel: CancellationException) {
            reached = true
        }

        assertTrue(reached)
    }

    @Test
    fun `launchApi routes failures to onError`() = runBlocking {
        var message: String? = null

        launchApi(onError = { failure -> message = failure.displayMessage() }) {
            throw IllegalStateException("HTTP 500")
        }.join()

        assertEquals("HTTP 500", message)
    }

    @Test
    fun `launchApi does not swallow cancellation`() = runBlocking {
        var called = false

        val job = launchApi(onError = { called = true }) {
            throw CancellationException("stop")
        }
        job.join()

        assertFalse(called)
        assertTrue(job.isCancelled)
    }

    @Test
    fun `permission errors are told apart from ordinary failures`() = runBlocking {
        val forbidden = apiCall<Unit> { throw app.lingyun.astrbot.remote.core.net.AstrException.Forbidden("没有权限", "bot") }
        val network = apiCall<Unit> { throw app.lingyun.astrbot.remote.core.net.AstrException.Network(java.io.IOException("断网")) }

        assertTrue(forbidden.exceptionOrNull()?.isPermissionDenied() == true)
        assertFalse(network.exceptionOrNull()?.isPermissionDenied() == true)
    }
}
