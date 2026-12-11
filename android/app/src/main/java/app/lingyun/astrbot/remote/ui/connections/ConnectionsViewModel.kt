package app.lingyun.astrbot.remote.ui.connections

import androidx.lifecycle.viewModelScope
import app.lingyun.astrbot.remote.core.auth.AuthApi
import app.lingyun.astrbot.remote.core.conn.ActiveConnection
import app.lingyun.astrbot.remote.core.conn.ConnectionProbe
import app.lingyun.astrbot.remote.core.conn.ProbeResult
import app.lingyun.astrbot.remote.core.net.AstrBaseUrl
import app.lingyun.astrbot.remote.core.net.AstrClient
import app.lingyun.astrbot.remote.core.net.AstrCredential
import app.lingyun.astrbot.remote.core.net.AstrException
import app.lingyun.astrbot.remote.core.net.PinnedTls
import app.lingyun.astrbot.remote.core.profile.Profile
import app.lingyun.astrbot.remote.core.profile.ProfileCorruptedException
import app.lingyun.astrbot.remote.core.profile.ProfileStore
import app.lingyun.astrbot.remote.ui.common.ConnectionAwareViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.util.UUID
import javax.inject.Inject

@HiltViewModel
class ConnectionsViewModel @Inject constructor(
    store: ProfileStore,
    http: OkHttpClient,
) : ConnectionAwareViewModel(store, http) {

    data class Row(val profile: Profile, val probe: ProbeResult? = null)

    data class UiState(
        val rows: List<Row> = emptyList(),
        val activeId: String? = null,
        val busy: Boolean = false,
        val message: String? = null,
    )

    /**
     * 编辑页草稿。放在 ViewModel 里而不是 `remember`：
     * 旋转、分屏重建都不丢输入；密码 / API Key 也不会被写进 saved instance state。
     */
    data class Draft(val targetId: String?, val profile: Profile)

    private val probes = MutableStateFlow<Map<String, ProbeResult>>(emptyMap())
    private val _draft = MutableStateFlow<Draft?>(null)
    val draft: StateFlow<Draft?> = _draft
    private val busy = MutableStateFlow(false)
    private val message = MutableStateFlow<String?>(null)
    private val refreshLock = Mutex()
    private val lastRenewalAttempt = mutableMapOf<String, Long>()

    /** 额外 scope 的探测结果缓存：这几个接口重，5 分钟内不重复打。 */
    private val capabilityCache = mutableMapOf<String, Pair<Long, app.lingyun.astrbot.remote.core.conn.Capability>>()

    val state: StateFlow<UiState> = combine(
        store.profiles(),
        store.activeId(),
        probes,
        busy,
        message,
    ) { profiles, activeId, probeMap, isBusy, text ->
        UiState(
            rows = profiles.map { Row(it, probeMap[it.id]) },
            activeId = activeId,
            busy = isBusy,
            message = text,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState())

    /** 并行探测所有连接，4s 一轮由页面驱动；上一轮没结束就跳过这一轮。 */
    fun refresh() {
        viewModelScope.launch {
            if (!refreshLock.tryLock()) return@launch
            try {
                val profiles = store.profiles().first()
                if (profiles.isEmpty()) {
                    probes.value = emptyMap()
                    return@launch
                }
                busy.value = true
                val results = coroutineScope {
                    profiles.map { profile -> async { profile.id to probe(profile) } }.awaitAll()
                }
                // 按 id 合并，避免旧一轮的整表覆盖掉新一轮结果。
                val ids = profiles.map { it.id }.toSet()
                probes.update { old -> old.filterKeys { it in ids } + results.toMap() }
            } finally {
                busy.value = false
                refreshLock.unlock()
            }
        }
    }

    /**
     * 编辑页进入时调一次。编辑已有连接时档案是异步读出来的：先给 null，
     * 读到后再种进草稿；同一个 targetId 已经有草稿就不再覆盖用户输入。
     */
    fun beginDraft(targetId: String?, seed: Profile?) {
        val current = _draft.value
        if (current != null && current.targetId == targetId) {
            if (seed != null && current.profile.id != seed.id) {
                _draft.value = current.copy(profile = seed)
            }
            return
        }
        when {
            targetId == null -> _draft.value = Draft(
                targetId = null,
                profile = Profile(id = UUID.randomUUID().toString(), name = "", baseUrl = ""),
            )
            seed != null -> _draft.value = Draft(targetId = targetId, profile = seed)
        }
    }

    /** 字段级更新：始终基于最新草稿，避免拿着旧快照把别的字段写回去。 */
    fun editDraft(transform: (Profile) -> Profile) {
        _draft.update { current -> current?.copy(profile = transform(current.profile)) }
    }

    fun activate(id: String) {
        viewModelScope.launch { store.setActive(id) }
    }

    fun delete(id: String, onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            try {
                store.delete(id)
                probes.update { it - id }
                capabilityCache.remove(id)
                if (store.activeId().first() == id) {
                    val next = store.profiles().first().firstOrNull()
                    if (next != null) store.setActive(next.id) else store.clearActive()
                }
                onDeleted()
            } catch (e: ProfileCorruptedException) {
                message.value = e.message
            }
        }
    }

    fun save(profile: Profile, onSaved: () -> Unit = {}) {
        viewModelScope.launch {
            try {
                store.upsert(profile)
                capabilityCache.remove(profile.id)
                if (store.activeId().first() == null) store.setActive(profile.id)
                message.value = "已保存"
                onSaved()
                refresh()
            } catch (e: ProfileCorruptedException) {
                message.value = e.message
            }
        }
    }

    /** 保存前先试一次：地址通不通、凭据认不认。 */
    fun testDraft(profile: Profile) {
        viewModelScope.launch {
            busy.value = true
            message.value = null
            try {
                val api = ActiveConnection.session(profile, http).api
                val result = ConnectionProbe.run(api)
                message.value = when {
                    !result.reachable -> "地址不通"
                    !result.authorized -> "能连上，但凭据被拒绝"
                    else -> "通 · ${result.latencyMs ?: 0} ms · 凭据可用"
                }
            } catch (e: AstrException) {
                message.value = e.message ?: "测试失败"
            } finally {
                busy.value = false
            }
        }
    }

    fun login(
        profile: Profile,
        username: String,
        password: String,
        code: String?,
        trustDevice: Boolean = profile.trustedDevice,
        onSession: (Profile) -> Unit = {},
    ) {
        viewModelScope.launch {
            busy.value = true
            message.value = null
            try {
                val client = AstrClient(
                    baseUrl = AstrBaseUrl.parse(profile.baseUrl),
                    credential = AstrCredential.None,
                    http = PinnedTls.client(http, profile.certFingerprint),
                )
                val session = AuthApi(client).login(
                    username = username.trim(),
                    password = password,
                    code = code?.trim()?.takeIf { it.isNotEmpty() },
                    trustDevice = trustDevice,
                    trustedDeviceToken = profile.trustedDeviceToken,
                )
                val updated = profile.copy(
                    adminUsername = username.trim(),
                    adminPassword = password,
                    trustedDevice = trustDevice,
                    jwt = session.token,
                    jwtExpiresAt = System.currentTimeMillis() + JWT_TTL_MS,
                    // 服务端这次没发新设备令牌就保留旧的，别把已信任设备弄丢。
                    trustedDeviceToken = session.trustedDeviceToken ?: profile.trustedDeviceToken,
                )
                store.upsert(updated)
                message.value = "管理员会话已建立"
                onSession(updated)
                refresh()
            } catch (e: AstrException) {
                message.value = e.message ?: "登录失败"
            } finally {
                busy.value = false
            }
        }
    }

    fun clearMessage() {
        message.value = null
    }

    /** 读取一次对端证书指纹，交给编辑页写进 draft，保存后生效。 */
    fun trustCertificate(profile: Profile, onFingerprint: (String) -> Unit) {
        viewModelScope.launch {
            busy.value = true
            message.value = null
            try {
                val base = AstrBaseUrl.parse(profile.baseUrl)
                if (base.scheme != "https") {
                    message.value = "只有 https 地址需要证书"
                    return@launch
                }
                val fingerprint = withContext(Dispatchers.IO) {
                    PinnedTls.fetchFingerprint(base.host, base.port)
                }
                onFingerprint(fingerprint)
                message.value = "已读取证书指纹，保存后生效"
            } catch (e: Exception) {
                message.value = e.message ?: "读取证书失败"
            } finally {
                busy.value = false
            }
        }
    }

    private suspend fun probe(profile: Profile): ProbeResult {
        val now = System.currentTimeMillis()
        if (shouldRenewEarly(profile, now)) {
            lastRenewalAttempt[profile.id] = now
            val renewed = runCatching { renewSession(profile) }.getOrNull()
            if (renewed != null) return runProbe(renewed)
        }
        val first = runProbe(profile)
        if (!shouldRenew(profile, first)) return first
        lastRenewalAttempt[profile.id] = System.currentTimeMillis()
        val renewed = runCatching { renewSession(profile) }.getOrNull() ?: return first
        return runProbe(renewed)
    }

    /**
     * Key 被吊销或 JWT 过期时，只要存过管理员密码就静默重登一次。
     * 一分钟内只试一次：密码本身是错的时，不能让每轮 4 秒的刷新都去打 /auth/login。
     */
    private fun shouldRenew(profile: Profile, result: ProbeResult): Boolean {
        if (!result.reachable || result.authorized) return false
        if (profile.adminUsername.isNullOrBlank() || profile.adminPassword.isNullOrBlank()) return false
        return System.currentTimeMillis() - (lastRenewalAttempt[profile.id] ?: 0L) > RENEW_INTERVAL_MS
    }

    /** JWT 快过期时主动续一次，别等到请求 401 再重登。 */
    private fun shouldRenewEarly(profile: Profile, now: Long): Boolean {
        if (!profile.hasAdmin) return false
        val expiresAt = profile.jwtExpiresAt ?: return false
        if (profile.adminUsername.isNullOrBlank() || profile.adminPassword.isNullOrBlank()) return false
        if (now < expiresAt - RENEW_AHEAD_MS) return false
        return now - (lastRenewalAttempt[profile.id] ?: 0L) > RENEW_INTERVAL_MS
    }

    private suspend fun renewSession(profile: Profile): Profile {
        val client = AstrClient(
            baseUrl = AstrBaseUrl.parse(profile.baseUrl),
            credential = AstrCredential.None,
            http = PinnedTls.client(http, profile.certFingerprint),
        )
        val session = AuthApi(client).login(
            username = profile.adminUsername!!,
            password = profile.adminPassword!!,
            trustDevice = profile.trustedDevice,
            trustedDeviceToken = profile.trustedDeviceToken,
        )
        // 只改 jwt / 设备令牌几个字段，不用旧快照整条覆盖：登录期间用户可能刚改过地址或 Key。
        return store.update(profile.id) { current ->
            current.copy(
                jwt = session.token,
                jwtExpiresAt = System.currentTimeMillis() + JWT_TTL_MS,
                trustedDeviceToken = session.trustedDeviceToken ?: current.trustedDeviceToken,
            )
        } ?: profile
    }

    private suspend fun runProbe(profile: Profile): ProbeResult = try {
        val api = ActiveConnection.session(profile, http).api
        val base = ConnectionProbe.run(api)
        if (!base.reachable) {
            base
        } else {
            val now = System.currentTimeMillis()
            val cached = capabilityCache[profile.id]
                ?.takeIf { now - it.first < CAPABILITY_TTL_MS }
                ?.second
            val extra = cached ?: ConnectionProbe.scopes(api).also {
                capabilityCache[profile.id] = now to it
            }
            base.copy(
                capability = base.capability.copy(
                    provider = extra.provider,
                    chat = extra.chat,
                    mcp = extra.mcp,
                    skill = extra.skill,
                ),
            )
        }
    } catch (e: AstrException) {
        ProbeResult()
    }

    private companion object {
        const val JWT_TTL_MS = 7L * 24 * 60 * 60 * 1000
        const val RENEW_INTERVAL_MS = 60_000L
        const val RENEW_AHEAD_MS = 60L * 60 * 1000
        const val CAPABILITY_TTL_MS = 5 * 60 * 1000L
    }
}
