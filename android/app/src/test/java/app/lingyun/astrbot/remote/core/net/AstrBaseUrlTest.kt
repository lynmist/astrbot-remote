package app.lingyun.astrbot.remote.core.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class AstrBaseUrlTest {

    @Test
    fun `bare host and port defaults to http and keeps slash`() {
        assertEquals("http://192.168.1.5:6185/", AstrBaseUrl.parse("192.168.1.5:6185").toString())
    }

    @Test
    fun `bare domain defaults to http`() {
        assertEquals("http://bot.example.com/", AstrBaseUrl.parse("bot.example.com").toString())
    }

    @Test
    fun `https reverse proxy sub path is kept`() {
        assertEquals(
            "https://bot.example.com/astrbot/",
            AstrBaseUrl.parse("https://bot.example.com/astrbot").toString(),
        )
    }

    @Test
    fun `trailing api v1 is stripped`() {
        assertEquals(
            "https://bot.example.com/astrbot/",
            AstrBaseUrl.parse("https://bot.example.com/astrbot/api/v1").toString(),
        )
        assertEquals(
            "https://bot.example.com/astrbot/",
            AstrBaseUrl.parse("https://bot.example.com/astrbot/api/v1/").toString(),
        )
    }

    @Test
    fun `trailing api is stripped`() {
        assertEquals("http://10.0.0.7:6185/", AstrBaseUrl.parse("10.0.0.7:6185/api").toString())
    }

    @Test
    fun `query and fragment are dropped`() {
        assertEquals(
            "http://10.0.0.7:6185/",
            AstrBaseUrl.parse("http://10.0.0.7:6185/?api_key=abk_xxx#top").toString(),
        )
    }

    @Test
    fun `relative paths resolve under the sub path`() {
        val base = AstrBaseUrl.parse("https://bot.example.com/astrbot/api/v1")
        assertEquals(
            "https://bot.example.com/astrbot/api/v1/stats",
            base.resolve("api/v1/stats").toString(),
        )
    }

    @Test
    fun `host is normalised to lower case`() {
        assertEquals("https://bot.example.com/", AstrBaseUrl.parse("https://Bot.Example.COM/").toString())
    }

    @Test
    fun `blank input is rejected`() {
        assertThrows(AstrException.InvalidBaseUrl::class.java) { AstrBaseUrl.parse("   ") }
    }

    @Test
    fun `non http scheme is rejected`() {
        assertThrows(AstrException.InvalidBaseUrl::class.java) { AstrBaseUrl.parse("ftp://bot.example.com") }
    }
}
