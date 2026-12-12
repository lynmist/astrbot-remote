package app.lingyun.astrbot.remote.core.api

import app.lingyun.astrbot.remote.core.net.AstrClient
import kotlinx.serialization.builtins.ListSerializer
import org.junit.Assert.assertEquals
import org.junit.Test

class WorkbenchDtoTest {

    @Test
    fun `workbench launcher entries keep the plugin identity`() {
        val views = AstrClient.json.decodeFromString(
            ListSerializer(WorkbenchView.serializer()),
            """
            [{"name":"dashboard","title":"仪表盘","description":"看状态",
              "target":"chat_workbench_with_launcher","i18n_key":"views.dashboard",
              "plugin_name":"astrbot_plugin_demo","display_name":"演示插件"}]
            """.trimIndent(),
        )

        assertEquals(1, views.size)
        assertEquals("dashboard", views[0].displayTitle)
        assertEquals("演示插件", views[0].pluginTitle)
        assertEquals("astrbot_plugin_demo", views[0].pluginName)
    }

    @Test
    fun `workbench entry carries the tokenized content path`() {
        val entry = AstrClient.json.decodeFromString(
            WorkbenchViewEntry.serializer(),
            """
            {"page":{"name":"dashboard","title":"仪表盘","target":"chat_workbench_with_launcher",
                     "content_path":"/api/v1/plugins/astrbot_plugin_demo/views/dashboard/_t/tok/?asset_token=tok"},
             "plugin":{"name":"astrbot_plugin_demo","display_name":"演示插件","activated":true,
                       "i18n":{"zh-CN":{"views":{"dashboard":{"title":"仪表盘"}}}}}}
            """.trimIndent(),
        )

        assertEquals("演示插件", entry.plugin.title)
        assertEquals("tok", entry.page.contentPath?.substringAfter("/_t/")?.substringBefore("/"))
        assertEquals("chat_workbench_with_launcher", entry.page.target)
    }
}
