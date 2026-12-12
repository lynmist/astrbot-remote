package app.lingyun.astrbot.remote.core.net

import org.junit.Assert.assertEquals
import org.junit.Test

class DownloadNamesTest {

    @Test
    fun `rfc 5987 filename wins over the plain one`() {
        assertEquals(
            "导出 数据.jsonl",
            downloadFileName(
                "attachment; filename=\"fallback.jsonl\"; " +
                    "filename*=UTF-8''%E5%AF%BC%E5%87%BA%20%E6%95%B0%E6%8D%AE.jsonl",
            ),
        )
    }

    @Test
    fun `quoted and bare plain filenames are both accepted`() {
        assertEquals("a.zip", downloadFileName("attachment; filename=\"a.zip\""))
        assertEquals("b.zip", downloadFileName("attachment; filename=b.zip"))
    }

    @Test
    fun `path separators and unsafe characters cannot escape the downloads dir`() {
        assertEquals("passwd", downloadFileName("attachment; filename=\"../../etc/passwd\""))
        assertEquals("a_b.zip", downloadFileName("attachment; filename=\"a:b.zip\""))
    }

    @Test
    fun `missing header falls back to the default name`() {
        assertEquals("download.bin", downloadFileName(null))
        assertEquals("download.bin", downloadFileName("attachment"))
    }
}
