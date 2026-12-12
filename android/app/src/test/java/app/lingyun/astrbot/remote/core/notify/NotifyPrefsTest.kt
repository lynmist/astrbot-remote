package app.lingyun.astrbot.remote.core.notify

import app.lingyun.astrbot.remote.core.profile.StringStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotifyPrefsTest {

    private class FakeStore : StringStore {
        private val values = mutableMapOf<String, MutableStateFlow<String?>>()

        override fun observe(key: String): Flow<String?> = flow(key)

        override suspend fun put(key: String, value: String) {
            flow(key).value = value
        }

        private fun flow(key: String): MutableStateFlow<String?> =
            values.getOrPut(key) { MutableStateFlow(null) }
    }

    private val prefs = NotifyPrefs(FakeStore())

    @Test
    fun `enabled defaults to false and round trips`() = runBlocking {
        assertFalse(prefs.isEnabled())
        prefs.setEnabled(true)
        assertTrue(prefs.isEnabled())
        prefs.setEnabled(false)
        assertFalse(prefs.isEnabled())
    }

    @Test
    fun `pending backup tasks are added and removed`() = runBlocking {
        prefs.addPendingBackupTask("t1")
        prefs.addPendingBackupTask("t2")
        assertEquals(setOf("t1", "t2"), prefs.pendingBackupTasks())

        prefs.removePendingBackupTask("t1")
        assertEquals(setOf("t2"), prefs.pendingBackupTasks())
    }

    @Test
    fun `chat seen map round trips`() = runBlocking {
        prefs.setChatSeen(
            mapOf(
                "s1" to "2026-12-12T10:00:00Z",
                "s2" to "2026-12-12T11:00:00Z",
            ),
        )
        assertEquals(
            mapOf(
                "s1" to "2026-12-12T10:00:00Z",
                "s2" to "2026-12-12T11:00:00Z",
            ),
            prefs.chatSeen(),
        )
    }
}
