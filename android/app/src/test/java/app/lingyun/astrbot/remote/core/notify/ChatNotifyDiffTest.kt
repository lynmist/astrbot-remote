package app.lingyun.astrbot.remote.core.notify

import app.lingyun.astrbot.remote.core.api.ChatSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatNotifyDiffTest {

    @Test
    fun `only sessions whose updated at changed are reported`() {
        val changed = newChatSessions(
            sessions = listOf(session("a", "2"), session("b", "1"), session("c", "3")),
            seen = mapOf("a" to "1", "b" to "1", "c" to "3"),
        )

        assertEquals(listOf("a"), changed.map { it.id })
    }

    @Test
    fun `an unseen session only becomes the baseline`() {
        assertTrue(newChatSessions(listOf(session("new", "1")), emptyMap()).isEmpty())
    }

    @Test
    fun `a session without updated at is ignored`() {
        assertTrue(newChatSessions(listOf(session("a", null)), mapOf("a" to "1")).isEmpty())
    }

    private fun session(id: String, updatedAt: String?) = ChatSession(id = id, updatedAt = updatedAt)
}
