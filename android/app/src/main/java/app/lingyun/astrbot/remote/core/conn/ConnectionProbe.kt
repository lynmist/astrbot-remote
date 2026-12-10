package app.lingyun.astrbot.remote.core.conn

import app.lingyun.astrbot.remote.core.api.AstrApi
import app.lingyun.astrbot.remote.core.net.AstrException

/** 这个连接到底能干什么。locked 的页面在这里就决定了，不要等到点进去再报错。 */
data class Capability(
    val bots: Boolean = false,
    val plugins: Boolean = false,
    val system: Boolean = false,
    val provider: Boolean = false,
    val chat: Boolean = false,
    val mcp: Boolean = false,
    val skill: Boolean = false,
    val file: Boolean = false,
)

data class ProbeResult(
    val reachable: Boolean = false,
    val authorized: Boolean = false,
    val latencyMs: Long? = null,
    val capability: Capability = Capability(),
    val version: String? = null,
)

/**
 * 连上之后的第一件事：
 * 1. `stats/start-time` 不需要凭据，成功就说明地址通、能测 RTT；
 * 2. `bots/stats`（bot）和 `plugins`（plugin）验证 Key 是否可用；
 * 3. `stats/version` 只有管理员会话拿得到，403 就把版本号藏起来，显示 `KEY ONLY`。
 */
object ConnectionProbe {

    private enum class Access { GRANTED, LOCKED, REJECTED }

    suspend fun run(api: AstrApi): ProbeResult {
        val started = System.nanoTime()
        val latency = try {
            api.startTime()
            (System.nanoTime() - started) / 1_000_000
        } catch (e: AstrException) {
            return ProbeResult()
        }

        val bots = access { api.botsStats() }
        val plugins = access { api.plugins() }
        val version = try {
            api.version().version.takeIf { it.isNotBlank() }
        } catch (e: AstrException) {
            null
        }

        return ProbeResult(
            reachable = true,
            authorized = bots != Access.REJECTED && plugins != Access.REJECTED,
            latencyMs = latency,
            capability = Capability(
                bots = bots == Access.GRANTED,
                plugins = plugins == Access.GRANTED,
                system = version != null,
            ),
            version = version,
        )
    }

    /**
     * 额外 scope 单独探一次。这几个接口比 `bots/stats` 重，
     * 调用方要按 TTL 缓存，不能跟着 4 秒一轮的刷新反复打。
     */
    suspend fun scopes(api: AstrApi): Capability = Capability(
        provider = access { api.providerSources() } == Access.GRANTED,
        chat = access { api.chatConfigs() } == Access.GRANTED,
        mcp = access { api.mcpServersRaw() } == Access.GRANTED,
        skill = access { api.skillsRaw() } == Access.GRANTED,
        file = fileAccess(api) == Access.GRANTED,
    )

    /**
     * `GET /files/{id}` 对不存在的附件回 `status:error`（HTTP 200）。
     * 走到业务错误说明 scope 已经通过，只有 401/403 才是真没权限。
     */
    private suspend fun fileAccess(api: AstrApi): Access = try {
        api.fileScopeProbe()
        Access.GRANTED
    } catch (e: AstrException.Unauthorized) {
        Access.REJECTED
    } catch (e: AstrException.Forbidden) {
        Access.LOCKED
    } catch (e: AstrException.ApiError) {
        Access.GRANTED
    } catch (e: AstrException) {
        Access.LOCKED
    }

    private suspend fun access(block: suspend () -> Unit): Access = try {
        block()
        Access.GRANTED
    } catch (e: AstrException.Unauthorized) {
        Access.REJECTED
    } catch (e: AstrException) {
        Access.LOCKED
    }
}
