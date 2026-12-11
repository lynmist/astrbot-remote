package app.lingyun.astrbot.remote.core.net

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody
import okio.Buffer
import okio.BufferedSource
import okio.Source
import okio.Timeout
import okio.buffer
import okio.source
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException

class DownloadsTest {

    @get:Rule
    val temp = TemporaryFolder()

    private fun bodyOf(text: String): ResponseBody {
        val media = "application/octet-stream".toMediaType()
        val source = text.byteInputStream().source().buffer()
        return ResponseBody.create(media, -1, source)
    }

    @Test
    fun `complete body lands as the final file without leftover part`() {
        val directory = temp.newFolder("downloads")

        val file = Downloads.write(bodyOf("zip-bytes"), directory, "backup.zip")

        assertEquals("zip-bytes", file.readText())
        assertEquals("backup.zip", file.name)
        assertFalse(directory.listFiles().orEmpty().any { it.name.endsWith(".part") })
    }

    @Test
    fun `path in the suggested filename cannot escape the directory`() {
        val directory = temp.newFolder("downloads")

        val file = Downloads.write(bodyOf("x"), directory, "../../etc/passwd")

        assertEquals("passwd", file.name)
        assertEquals(directory.canonicalFile, file.canonicalFile.parentFile)
    }

    @Test
    fun `broken transfer deletes the partial file and reports a network error`() {
        val directory = temp.newFolder("downloads")
        val broken = object : ResponseBody() {
            override fun contentType() = "application/octet-stream".toMediaType()
            override fun contentLength() = 8L

            override fun source(): BufferedSource = object : Source {
                override fun read(sink: Buffer, byteCount: Long): Long = throw IOException("连接被重置")
                override fun timeout(): Timeout = Timeout.NONE
                override fun close() = Unit
            }.buffer()
        }

        assertThrows(AstrException.Network::class.java) {
            Downloads.write(broken, directory, "half.zip")
        }
        assertTrue(directory.listFiles().orEmpty().isEmpty())
    }
}
