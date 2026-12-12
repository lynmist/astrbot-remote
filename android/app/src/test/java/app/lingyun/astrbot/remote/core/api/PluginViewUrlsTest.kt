package app.lingyun.astrbot.remote.core.api

import app.lingyun.astrbot.remote.core.net.AstrBaseUrl
import app.lingyun.astrbot.remote.core.net.AstrClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class PluginViewUrlsTest {

    private fun rootBaseUrl(): okhttp3.HttpUrl = AstrBaseUrl.parse("http://10.0.0.7:6185/")

    private fun subPathBaseUrl(): okhttp3.HttpUrl = AstrBaseUrl.parse("https://example.com/astrbot/")

    @Test
    fun `content path is resolved under the connection and gets the theme`() {
        val base = rootBaseUrl()
        val url = pluginViewUrl(
            baseUrl = base,
            contentPath = "/api/v1/plugins/demo/views/overview/_t/token/?asset_token=token",
            dark = true,
        )

        assertEquals("/api/v1/plugins/demo/views/overview/_t/token/", url.encodedPath)
        assertEquals("token", url.queryParameter("asset_token"))
        assertEquals("dark", url.queryParameter("theme"))
    }

    @Test
    fun `reverse proxy sub path is kept when loading a view`() {
        val base = subPathBaseUrl()
        val url = pluginViewUrl(base, "/api/v1/plugins/demo/views/overview/_t/token/", dark = false)

        assertEquals("/astrbot/api/v1/plugins/demo/views/overview/_t/token/", url.encodedPath)
        assertEquals("light", url.queryParameter("theme"))
    }

    @Test
    fun `view without a content path is rejected instead of loading the base url`() {
        assertThrows(IllegalArgumentException::class.java) {
            pluginViewUrl(rootBaseUrl(), "  ", dark = true)
        }
    }

    @Test
    fun `plugin extension path only allows plain relative endpoints`() {
        assertEquals(
            "api/v1/plugins/extensions/astrbot_plugin_demo/settings/save",
            pluginExtensionPath("astrbot_plugin_demo", "settings/save"),
        )
        assertEquals(
            "api/v1/plugins/extensions/demo/stats",
            pluginExtensionPath("demo", "/stats"),
        )

        listOf("", "..", "a/../b", "a?b=1", "https://evil", "a\\b", "./x")
            .forEach { endpoint ->
                assertThrows(
                    "endpoint should be rejected: $endpoint",
                    IllegalArgumentException::class.java,
                ) { pluginExtensionPath("demo", endpoint) }
            }
    }

    @Test
    fun `bridge sdk absolute path is re-rooted only for sub path deployments`() {
        assertNull(
            pluginBridgeSdkUrl(
                rootBaseUrl(),
                "/api/plugin/page/bridge-sdk.js",
                "asset_token=token&theme=dark",
            ),
        )

        val url = pluginBridgeSdkUrl(
            subPathBaseUrl(),
            "/api/plugin/page/bridge-sdk.js",
            "asset_token=token&theme=dark",
        )
        assertEquals("/astrbot/api/plugin/page/bridge-sdk.js", url?.encodedPath)
        assertEquals("token", url?.queryParameter("asset_token"))
        assertEquals("dark", url?.queryParameter("theme"))

        assertNull(pluginBridgeSdkUrl(subPathBaseUrl(), "/api/v1/plugins/demo", null))
    }

    @Test
    fun `plugin summary parses metadata views and keeps legacy page names`() {
        val plugin = AstrClient.json.decodeFromString(
            PluginSummary.serializer(),
            """
            {"name":"astrbot_plugin_demo","display_name":"演示","activated":true,
             "pages":["overview"],
             "views":[
               {"name":"overview","title":"概览","description":"看数据","target":"plugin_page",
                "i18n_key":"views.overview","icon_url":"/api/v1/plugins/demo/views/overview/icon/t"},
               {"name":"panel","target":"chat_workbench"}
             ]}
            """.trimIndent(),
        )

        assertEquals(listOf("overview"), plugin.pages)
        assertEquals(2, plugin.views.size)
        assertEquals("概览", plugin.views[0].displayTitle)
        assertTrue(plugin.views[0].isStandalonePage)
        assertFalse(plugin.views[1].isStandalonePage)
        assertEquals("panel", plugin.views[1].displayTitle)
    }

    @Test
    fun `entry config exposes the tokenized content path`() {
        val entry = AstrClient.json.decodeFromString(
            PluginViewEntry.serializer(),
            """
            {"name":"overview","title":"概览","description":"看数据","target":"plugin_page",
             "i18n_key":"views.overview",
             "content_path":"/api/v1/plugins/demo/views/overview/_t/token/?asset_token=token"}
            """.trimIndent(),
        )

        assertEquals("/api/v1/plugins/demo/views/overview/_t/token/?asset_token=token", entry.contentPath)
        assertEquals("概览", entry.displayTitle)
        assertTrue(entry.isStandalonePage)
    }
}
