package app.lingyun.astrbot.remote.core.api

import app.lingyun.astrbot.remote.core.net.AstrClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class ChatViewDtoTest {

    @Test
    fun `chat view payload keeps html, tokenized base url and the snapshot`() {
        val payload = AstrClient.json.decodeFromString(
            ChatViewPayload.serializer(),
            """
            {"id":"view_1","name":"poll","target":"chat_message",
             "data":{"count":2},"revision":3,"text":"投票",
             "context":{"pluginName":"astrbot_plugin_poll","displayName":"投票插件",
                        "pageName":"poll","pageTitle":"投票","i18n":{"zh-CN":{"views":{}}}},
             "html":"<html><body>poll</body></html>",
             "base_url":"/api/v1/plugins/astrbot_plugin_poll/views/poll/_t/token/",
             "view_metadata":{"name":"poll","title":"投票"}}
            """.trimIndent(),
        )

        assertEquals("view_1", payload.id)
        assertEquals("chat_message", payload.target)
        assertEquals(3, payload.revision)
        assertEquals("token", payload.baseUrl?.substringAfter("/_t/")?.substringBefore("/"))
        assertEquals("<html><body>poll</body></html>", payload.html)
        assertEquals("{\"count\":2}", payload.data?.toString())
        assertEquals("astrbot_plugin_poll", payload.context?.get("pluginName")?.toString()?.trim('"'))

        val metadata = payload.viewMetadata
        assertNotNull(metadata)
        assertEquals("投票", metadata?.get("title")?.toString()?.trim('"'))
    }
}
