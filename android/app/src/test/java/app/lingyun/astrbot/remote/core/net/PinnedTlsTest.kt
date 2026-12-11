package app.lingyun.astrbot.remote.core.net

import org.junit.Assert.assertEquals
import org.junit.Test

class PinnedTlsTest {

    @Test
    fun `fingerprint uses the same upper case colon format as the stored pin`() {
        assertEquals(
            "BA:78:16:BF:8F:01:CF:EA:41:41:40:DE:5D:AE:22:23:B0:03:61:A3:96:17:7A:9C:B4:10:FF:61:F2:00:15:AD",
            PinnedTls.fingerprintOf("abc".toByteArray()),
        )
    }
}
