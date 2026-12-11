package app.lingyun.astrbot.remote.ui.common

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ScreenLoadGateTest {

    @Before
    fun setUp() {
        ScreenLoadGate.reset()
    }

    @Test
    fun `first visit loads and the next one within ttl is skipped`() {
        assertTrue(ScreenLoadGate.shouldLoad("skills"))
        assertFalse(ScreenLoadGate.shouldLoad("skills"))
        assertTrue(ScreenLoadGate.shouldLoad("plugins"))
    }

    @Test
    fun `reset allows loading again`() {
        assertTrue(ScreenLoadGate.shouldLoad("logs"))
        ScreenLoadGate.reset()
        assertTrue(ScreenLoadGate.shouldLoad("logs"))
    }
}
