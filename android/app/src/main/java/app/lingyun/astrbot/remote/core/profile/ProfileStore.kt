package app.lingyun.astrbot.remote.core.profile

import app.lingyun.astrbot.remote.core.auth.SecretBox
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.util.concurrent.atomic.AtomicReference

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
    /** 服务端下发的 `astrbot_totp_trusted_device`，登录时回送可跳过二次验证。 */
    val trustedDeviceToken: String? = null,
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

    /** 同一份密文的解析结果；DataStore 只在写入时发新值，按密文命中即可。 */
    private val cache = AtomicReference<Pair<String, List<Profile>>?>(null)

    // 解密要进 AndroidKeyStore，属于「绝不能跑在主线程」的工作；
    // 交给 IO，Compose 侧 collect 到的就是已经解好的列表。
    fun profiles(): Flow<List<Profile>> = store.observe(KEY_PROFILES)
        .map(::decodeOrEmpty)
        .flowOn(Dispatchers.IO)

    fun activeId(): Flow<String?> = store.observe(KEY_ACTIVE)
        .map { value -> value?.takeIf { it.isNotBlank() } }
        .flowOn(Dispatchers.IO)

    suspend fun upsert(profile: Profile) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val current = readStrict()
            write(current.filterNot { it.id == profile.id } + profile)
        }
    }

    /**
     * 只针对一条记录做原地更新，避免「先读快照、异步登录、再 upsert」把中途的用户编辑覆盖掉。
     * 返回更新后的记录；id 不存在时返回 null。
     */
    suspend fun update(id: String, transform: (Profile) -> Profile): Profile? = withContext(Dispatchers.IO) {
        mutex.withLock {
            val current = readStrict()
            val existing = current.firstOrNull { it.id == id } ?: return@withLock null
            val updated = transform(existing)
            write(current.map { if (it.id == id) updated else it })
            updated
        }
    }

    suspend fun delete(id: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val current = readStrict()
            write(current.filterNot { it.id == id })
        }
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
        val cached = cache.get()
        if (cached != null && cached.first == raw) return cached.second
        return runCatching { json.decodeFromString(SERIALIZER, box.decrypt(raw)) }
            .getOrElse { throw ProfileCorruptedException() }
    }

    private suspend fun write(list: List<Profile>) {
        val blob = box.encrypt(json.encodeToString(SERIALIZER, list))
        cache.set(blob to list)
        store.put(KEY_PROFILES, blob)
    }

    private fun decodeOrEmpty(raw: String?): List<Profile> {
        if (raw.isNullOrBlank()) return emptyList()
        val cached = cache.get()
        if (cached != null && cached.first == raw) return cached.second
        val list = runCatching { json.decodeFromString(SERIALIZER, box.decrypt(raw)) }
            .getOrElse { emptyList() }
        cache.set(raw to list)
        return list
    }

    companion object {
        const val KEY_PROFILES = "profiles"
        const val KEY_ACTIVE = "active_profile"
        private val SERIALIZER = ListSerializer(Profile.serializer())
    }
}
