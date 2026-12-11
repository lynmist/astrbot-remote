package app.lingyun.astrbot.remote.core.net

import okhttp3.OkHttpClient
import java.net.InetSocketAddress
import java.security.KeyStore
import java.security.MessageDigest
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManager
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

/**
 * 按证书指纹信任单台服务器，用于自签名的局域网反代。
 * 只在连接里存了指纹时才生效，默认校验路径完全不变。
 */
object PinnedTls {

    /**
     * 固定证书的 client 要复用：每次 newBuilder 都会新建连接池，探测一轮就多一次 TLS 握手。
     * 用 base client 本身做键（弱引用），避免 identityHashCode 撞车时拿到别人的证书配置。
     */
    private val pinnedClients =
        java.util.Collections.synchronizedMap(java.util.WeakHashMap<OkHttpClient, MutableMap<String, OkHttpClient>>())

    fun client(base: OkHttpClient, fingerprint: String?): OkHttpClient {
        if (fingerprint.isNullOrBlank()) return base
        val pinned = normalize(fingerprint)
        synchronized(pinnedClients) {
            val byFingerprint = pinnedClients.getOrPut(base) { mutableMapOf() }
            return byFingerprint.getOrPut(pinned) { build(base, pinned) }
        }
    }

    private fun build(base: OkHttpClient, fingerprint: String): OkHttpClient {
        val trustManager = PinnedTrustManager(fingerprint)
        val context = SSLContext.getInstance("TLS").apply {
            init(null, arrayOf<TrustManager>(trustManager), null)
        }
        return base.newBuilder()
            .sslSocketFactory(context.socketFactory, trustManager)
            // 证书已经按指纹固定住了，主机名校验也按同一张证书放行：
            // 自签证书常缺 SAN，用 IP 访问局域网反代时 HostnameVerifier 会误伤。
            .hostnameVerifier { _, session ->
                val leaf = runCatching {
                    session.peerCertificates.firstOrNull() as? X509Certificate
                }.getOrNull()
                leaf != null && sha256(leaf.encoded) == fingerprint
            }
            .build()
    }

    /** 用「不校验」的握手把对端证书指纹读出来，只用于用户点「信任」的那一刻。 */
    fun fetchFingerprint(host: String, port: Int): String {
        val context = SSLContext.getInstance("TLS").apply {
            init(null, arrayOf<TrustManager>(TrustAllManager), null)
        }
        val socket = context.socketFactory.createSocket() as SSLSocket
        socket.use {
            it.connect(InetSocketAddress(host, port), 5000)
            it.soTimeout = 5000
            it.startHandshake()
            val certificate = it.session.peerCertificates.first() as X509Certificate
            return sha256(certificate.encoded)
        }
    }

    fun mask(fingerprint: String?): String {
        val value = fingerprint?.takeIf { it.isNotBlank() } ?: return "默认校验"
        return value.take(24) + "…"
    }

    /** 与保存的指纹同格式：大写、冒号分隔的 SHA-256。WebView 的证书校验也用它。 */
    fun fingerprintOf(certificate: X509Certificate): String = sha256(certificate.encoded)

    fun fingerprintOf(encoded: ByteArray): String = sha256(encoded)

    /** 证书链叶子与连接里保存的指纹一致时返回 true；没存指纹一律 false。 */
    fun matches(fingerprint: String?, certificate: X509Certificate): Boolean =
        !fingerprint.isNullOrBlank() && normalize(fingerprint) == fingerprintOf(certificate)

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString(":") { byte -> "%02X".format(byte) }

    private fun normalize(fingerprint: String): String =
        fingerprint.uppercase().replace("-", ":")

    private object TrustAllManager : X509TrustManager {
        override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
        override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
        override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
    }

    private class PinnedTrustManager(private val fingerprint: String) : X509TrustManager {

        private val delegate: X509TrustManager = TrustManagerFactory
            .getInstance(TrustManagerFactory.getDefaultAlgorithm())
            .apply { init(null as KeyStore?) }
            .trustManagers
            .filterIsInstance<X509TrustManager>()
            .first()

        override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) =
            delegate.checkClientTrusted(chain, authType)

        override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
            try {
                delegate.checkServerTrusted(chain, authType)
            } catch (e: CertificateException) {
                val leaf = chain?.firstOrNull() ?: throw e
                if (sha256(leaf.encoded) != fingerprint) throw e
            }
        }

        override fun getAcceptedIssuers(): Array<X509Certificate> = delegate.acceptedIssuers
    }
}
