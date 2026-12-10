package app.lingyun.astrbot.remote.ui.manage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 管理页注册表：序号连续、路由唯一，页眉格式统一。 */
class ManageEntryTest {

    @Test
    fun `entries are ordered 1 to 20 with unique routes`() {
        val entries = ManageEntry.entries
        assertEquals(20, entries.size)
        assertEquals((1..20).toList(), entries.map { it.index })
        assertEquals(entries.size, entries.map { it.route }.distinct().size)
    }

    @Test
    fun `eyebrow is zero padded and derived from index`() {
        assertEquals("MANAGE / 01", ManageEntry.ADAPTERS.eyebrow)
        assertEquals("MANAGE / 20", ManageEntry.KNOWLEDGE.eyebrow)
    }

    @Test
    fun `routes expose every management page`() {
        assertTrue(ManageEntry.routes.containsAll(listOf("skills", "logs", "knowledge")))
        assertEquals(ManageEntry.LOGS, ManageEntry.byRoute("logs"))
    }
}
