package app.lingyun.astrbot.remote.ui.common

import androidx.lifecycle.ViewModel
import app.lingyun.astrbot.remote.core.api.AstrApi
import app.lingyun.astrbot.remote.core.conn.ActiveConnection
import app.lingyun.astrbot.remote.core.conn.AstrSession
import app.lingyun.astrbot.remote.core.net.AstrException
import app.lingyun.astrbot.remote.core.profile.ProfileStore
import okhttp3.OkHttpClient

/**
 * 所有「先拿到当前连接才能干活」的 ViewModel 的共同底座。
 * 子类不再各自持有 store/http 去拼 `ActiveConnection`，也不再各写一遍「没有连接」文案：
 * 拿不到连接时 [requireApi] 抛出的异常由 [apiCall] 原样翻成可展示文案。
 */
abstract class ConnectionAwareViewModel(
    protected val store: ProfileStore,
    protected val http: OkHttpClient,
) : ViewModel() {

    /** 只读探测（例如判断要不要显示引导），拿不到连接返回 null。 */
    protected suspend fun apiOrNull(): AstrApi? = ActiveConnection.api(store, http)

    /** 一定要有连接：没有就抛 [app.lingyun.astrbot.remote.core.net.AstrException.NoConnection]。 */
    protected suspend fun requireApi(): AstrApi = ActiveConnection.requireApi(store, http)

    /**
     * 需要 baseUrl / 凭据头 / 证书固定的页面（插件 WebView、裸文件下载）用它。
     * 地址非法时抛 [AstrException.InvalidBaseUrl]，比「没有连接」更容易定位。
     */
    protected suspend fun requireSession(): AstrSession {
        val profile = ActiveConnection.profile(store) ?: throw AstrException.NoConnection()
        return ActiveConnection.session(profile, http)
    }
}
