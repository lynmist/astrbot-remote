package app.lingyun.astrbot.remote.core.api

import org.junit.Assert.assertEquals
import org.junit.Test

/** path / query 共用同一套编码：空格必须变 `%20`，中文和 `:` 也要转义。 */
class UrlCodecTest {

    @Test
    fun `space becomes percent20 not plus`() {
        assertEquals("my%20backup.zip", pathSegment("my backup.zip"))
        assertEquals("a%20b", queryParam("a b"))
    }

    @Test
    fun `reserved characters are escaped`() {
        assertEquals("qq%3AGroupMessage%3A123456", queryParam("qq:GroupMessage:123456"))
        assertEquals("a%26b", queryParam("a&b"))
        assertEquals("100%25", pathSegment("100%"))
        assertEquals("a%23b", queryParam("a#b"))
    }

    @Test
    fun `chinese round trips`() {
        val encoded = pathSegment("备份 2026.zip")
        assertEquals("备份 2026.zip", java.net.URLDecoder.decode(encoded, "UTF-8"))
    }
}
