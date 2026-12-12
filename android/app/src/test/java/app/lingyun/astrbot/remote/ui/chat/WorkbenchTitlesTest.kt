package app.lingyun.astrbot.remote.ui.chat

import app.lingyun.astrbot.remote.core.api.WorkbenchView
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Test

class WorkbenchTitlesTest {

    private val i18n = Json.parseToJsonElement(
        """
        {"en-US":{"views":{"dash":{"title":"Dashboard"}}},
         "zh-CN":{"views":{"dash":{"title":"仪表盘"}}}}
        """.trimIndent(),
    ).jsonObject

    private fun view(title: String = "Dashboard") = WorkbenchView(
        name = "dash",
        title = title,
        target = "chat_workbench_with_launcher",
        i18nKey = "views.dash",
        pluginName = "demo",
        i18n = i18n,
    )

    @Test
    fun `locale lookup falls back through zh-CN and the metadata title`() {
        assertEquals("Dashboard", view().displayTitleLocalized("en-US"))
        assertEquals("仪表盘", view().displayTitleLocalized("zh-CN"))
        // 未知语言先回退 zh-CN，再回退 en-US。
        assertEquals("仪表盘", view().displayTitleLocalized("ja-JP"))
    }

    @Test
    fun `missing i18n returns the metadata title`() {
        assertEquals("仪表盘", workbenchTitle(null, "views.dash", "仪表盘"))
        assertEquals("仪表盘", workbenchTitle(i18n, null, "仪表盘"))
    }
}
