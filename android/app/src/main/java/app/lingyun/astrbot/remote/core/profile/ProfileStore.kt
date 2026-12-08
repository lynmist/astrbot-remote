package app.lingyun.astrbot.remote.core.profile

import app.lingyun.astrbot.remote.core.auth.SecretBox
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/**
 * 一个连接。凭据只存在内存和 Keystore 密文里，`ProfileStore` 落盘前会把整份 JSON 加密。
 */
@Serializable
data class Profile(
    val id: String,
    val name: String,
    val baseUrl: String,
    val apiKey: String? = null,
    val adminUsername: String? = null,
    val adminPassword: String? = null,
    val jwt: String? = null,
    val jwtExpiresAt: Long? = null,
    val trustedDevice: Boolean = false,
    /** 自签名证书的 SHA-256 指纹；为空表示走系统默认校验。 */
    val certFingerprint: String? = null,
) {
    val hasApiKey: Boolean get() = !apiKey.isNullOrBlank()

    val hasAdmin: Boolean get() = !jwt.isNullOrBlank()
}

/** 只存字符串的键值层：Android 下是 DataStore，测试里是内存 Map。 */
interface StringStore {
    fun observe(key: String): Flow<String?>
    suspend fun put(key: String, value: String)
}

/** 密文存在但解不开（换机、清 KeyStore、系统升级让密钥失效）。 */
class ProfileCorruptedException : Exception("本地连接档案无法解密，可能来自其他设备或已损坏")

/**
 * 连接列表的读写。整份列表加密成一个字符串，所以 DataStore 文件里看不到 Key、密码、JWT。
 *
 * 读改写全部串行化：探测触发的静默重登和用户手动保存会同时写，不串行就会用旧快照覆盖新数据。
 * 读取失败时界面降级为空列表，但**写入会直接抛 [ProfileCorruptedException]**，避免把解不开的
 * 档案覆盖成空。
 */
class ProfileStore(
    private val store: StringStore,
    private val box: SecretBox,
    private val json: Json = Json { ignoreUnknownKeys = true },
) {

    private val mutex = Mutex()

    fun profiles(): Flow<List<Profile>> = store.observe(KEY_PROFILES).map(::decodeOrEmpty)

    fun activeId(): Flow<String?> = store.observe(KEY_ACTIVE)
        .map { value -> value?.takeIf { it.isNotBlank() } }

    suspend fun upsert(profile: Profile) = mutex.withLock {
        val current = readStrict()
        write(current.filterNot { it.id == profile.id } + profile)
    }

    suspend fun delete(id: String) = mutex.withLock {
        val current = readStrict()
        write(current.filterNot { it.id == id })
    }

    suspend fun setActive(id: String) = mutex.withLock {
        store.put(KEY_ACTIVE, id)
    }

    suspend fun clearActive() = mutex.withLock {
        store.put(KEY_ACTIVE, "")
    }

    private suspend fun readStrict(): List<Profile> {
        val raw = store.observe(KEY_PROFILES).first()
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString(SERIALIZER, box.decrypt(raw)) }
            .getOrElse { throw ProfileCorruptedException() }
    }

    private suspend fun write(list: List<Profile>) {
        store.put(KEY_PROFILES, box.encrypt(json.encodeToString(SERIALIZER, list)))
    }

    private fun decodeOrEmpty(raw: String?): List<Profile> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString(SERIALIZER, box.decrypt(raw)) }
            .getOrElse { emptyList() }
    }

    companion object {
        const val KEY_PROFILES = "profiles"
        const val KEY_ACTIVE = "active_profile"
        private val SERIALIZER = ListSerializer(Profile.serializer())
    }
}
