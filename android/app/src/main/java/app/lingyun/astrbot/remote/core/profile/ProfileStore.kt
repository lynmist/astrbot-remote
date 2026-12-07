package app.lingyun.astrbot.remote.core.profile

import app.lingyun.astrbot.remote.core.auth.SecretBox
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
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
) {
    val hasApiKey: Boolean get() = !apiKey.isNullOrBlank()

    val hasAdmin: Boolean get() = !jwt.isNullOrBlank()
}

/** 只存字符串的键值层：Android 下是 DataStore，测试里是内存 Map。 */
interface StringStore {
    fun observe(key: String): Flow<String?>
    suspend fun put(key: String, value: String)
}

/**
 * 连接列表的读写。整份列表加密成一个字符串，所以 DataStore 文件里看不到 Key、密码、JWT。
 * 解不开（换机、清 KeyStore、格式过期）时返回空列表而不是崩，坏数据留给下次保存覆盖。
 */
class ProfileStore(
    private val store: StringStore,
    private val box: SecretBox,
    private val json: Json = Json { ignoreUnknownKeys = true },
) {

    fun profiles(): Flow<List<Profile>> = store.observe(KEY_PROFILES).map(::decode)

    fun activeId(): Flow<String?> = store.observe(KEY_ACTIVE)

    suspend fun upsert(profile: Profile) {
        val current = profiles().first()
        write(current.filterNot { it.id == profile.id } + profile)
    }

    suspend fun delete(id: String) {
        val current = profiles().first()
        write(current.filterNot { it.id == id })
    }

    suspend fun setActive(id: String) {
        store.put(KEY_ACTIVE, id)
    }

    private suspend fun write(list: List<Profile>) {
        store.put(KEY_PROFILES, box.encrypt(json.encodeToString(SERIALIZER, list)))
    }

    private fun decode(raw: String?): List<Profile> {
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
