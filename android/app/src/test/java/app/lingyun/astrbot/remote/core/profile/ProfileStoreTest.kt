package app.lingyun.astrbot.remote.core.profile

import app.lingyun.astrbot.remote.core.auth.SecretBox
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class ProfileStoreTest {

    private class FakeStringStore : StringStore {
        private val values = mutableMapOf<String, MutableStateFlow<String?>>()

        override fun observe(key: String): Flow<String?> = flow(key)

        override suspend fun put(key: String, value: String) {
            flow(key).value = value
        }

        fun raw(key: String): String? = values[key]?.value

        private fun flow(key: String): MutableStateFlow<String?> =
            values.getOrPut(key) { MutableStateFlow(null) }
    }

    private class FakeSecretBox : SecretBox {
        override fun encrypt(plain: String): String =
            PREFIX + Base64.getEncoder().encodeToString(plain.toByteArray())

        override fun decrypt(blob: String): String {
            check(blob.startsWith(PREFIX)) { "bad blob" }
            return String(Base64.getDecoder().decode(blob.removePrefix(PREFIX)))
        }

        companion object {
            const val PREFIX = "box:"
        }
    }

    private val store = FakeStringStore()
    private val profiles = ProfileStore(store, FakeSecretBox())

    private fun profile(id: String, name: String = id) = Profile(
        id = id,
        name = name,
        baseUrl = "http://10.0.0.7:6185/",
        apiKey = "abk_secret",
    )

    @Test
    fun `profile round trips with its api key`() = runBlocking {
        profiles.upsert(profile("a", "客厅"))

        val saved = profiles.profiles().first()

        assertEquals(1, saved.size)
        assertEquals("客厅", saved[0].name)
        assertEquals("abk_secret", saved[0].apiKey)
        assertTrue(saved[0].hasApiKey)
    }

    @Test
    fun `api key never reaches storage in plain text`() = runBlocking {
        profiles.upsert(profile("a"))

        val raw = store.raw(ProfileStore.KEY_PROFILES)

        assertFalse(raw.isNullOrBlank())
        assertFalse(raw!!.contains("abk_secret"))
    }

    @Test
    fun `upsert replaces the same id instead of appending`() = runBlocking {
        profiles.upsert(profile("a", "客厅"))
        profiles.upsert(profile("a", "卧室"))

        val saved = profiles.profiles().first()

        assertEquals(1, saved.size)
        assertEquals("卧室", saved[0].name)
    }

    @Test
    fun `delete removes only the target profile`() = runBlocking {
        profiles.upsert(profile("a"))
        profiles.upsert(profile("b"))

        profiles.delete("a")

        assertEquals(listOf("b"), profiles.profiles().first().map { it.id })
    }

    @Test
    fun `active profile id is persisted`() = runBlocking {
        profiles.setActive("b")

        assertEquals("b", profiles.activeId().first())
        assertEquals("b", store.raw(ProfileStore.KEY_ACTIVE))
    }

    @Test
    fun `unreadable blob degrades to an empty list`() = runBlocking {
        store.put(ProfileStore.KEY_PROFILES, "not-a-box-blob")

        assertTrue(profiles.profiles().first().isEmpty())
    }

    @Test
    fun `writing over an unreadable blob is refused`() = runBlocking {
        store.put(ProfileStore.KEY_PROFILES, "not-a-box-blob")

        val error = runCatching { profiles.upsert(profile("a")) }.exceptionOrNull()

        assertTrue(error is ProfileCorruptedException)
        assertEquals("not-a-box-blob", store.raw(ProfileStore.KEY_PROFILES))
    }
}
