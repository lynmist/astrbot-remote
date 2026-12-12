package app.lingyun.astrbot.remote.ui.plugins

import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.http.SslError
import android.os.Environment
import android.provider.MediaStore
import android.webkit.JavascriptInterface
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import app.lingyun.astrbot.remote.core.api.pluginBridgeSdkUrl
import app.lingyun.astrbot.remote.core.api.pluginExtensionPath
import app.lingyun.astrbot.remote.core.api.pluginViewUrl
import app.lingyun.astrbot.remote.core.net.AstrClient
import app.lingyun.astrbot.remote.core.net.PinnedTls
import app.lingyun.astrbot.remote.core.net.downloadFileName
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.io.InputStream

/**
 * 插件独立页面的 WebView 宿主。
 *
 * - HTML 用入口配置里的 `content_path` 直接加载，路径令牌随相对资源自然继承，不需要 cookie。
 * - 页面里的 `window.AstrBotPluginView` 是服务端注入的 shared bridge，它默认和父页面 postMessage；
 *   这里直接把宿主装进页面本身（parent === window），并把请求转给 [PluginPageBridge]。
 * - 页面调插件 Web API 时走原生桥：复用 App 的凭据头、证书固定和反代子路径，
 *   不把 JWT 写进 WebView cookie，也不要求 WebView 自己能过自签名证书。
 *
 * 目前只接 `api:get` / `api:post`；上传、下载、SSE 先返回 `UNSUPPORTED_CAPABILITY`。
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun PluginPageWebView(
    session: PluginPageSession,
    dark: Boolean,
    revision: Int = 0,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val contextJson = remember(session, dark, colors) { pluginViewContext(session, dark, colors) }
    val latestContext = rememberUpdatedState(contextJson)
    // URL 里的 theme 只决定服务端首屏渲染；系统深浅色变化时用 host 推 context，不重载页面。
    val url = remember(session) {
        runCatching { pluginViewUrl(session.baseUrl, session.contentPath, dark) }.getOrNull()
    }
    var progress by remember(session, revision) { mutableFloatStateOf(0f) }
    var error by remember(session, revision) { mutableStateOf<String?>(null) }
    var reloadKey by remember(session, revision) { mutableIntStateOf(0) }

    val webView = remember {
        WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.loadWithOverviewMode = true
            settings.useWideViewPort = true
        }
    }

    val bridge = remember { PluginPageBridge(session, webView, context.applicationContext) }

    DisposableEffect(webView) {
        webView.addJavascriptInterface(bridge, BRIDGE_NAME)
        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, newProgress: Int) {
                progress = newProgress.toFloat()
            }
        }
        webView.webViewClient = object : WebViewClient() {
            override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                bridge.cancelAll()
                progress = 0f
                error = null
            }

            override fun onPageFinished(view: WebView, url: String?) {
                view.evaluateJavascript(
                    "window.__astrbotHostContext = ${JsonPrimitive(latestContext.value)};\n$HOST_JS",
                    null,
                )
                progress = 100f
            }

            override fun onReceivedError(
                view: WebView,
                request: WebResourceRequest,
                errorDescription: WebResourceError,
            ) {
                if (request.isForMainFrame) {
                    error = "页面加载失败：${errorDescription.description}"
                    progress = 100f
                }
            }

            override fun onReceivedSslError(
                view: WebView,
                handler: SslErrorHandler,
                sslError: SslError,
            ) {
                val certificate = sslError.certificate?.x509Certificate
                if (certificate != null && PinnedTls.matches(session.certFingerprint, certificate)) {
                    handler.proceed()
                } else {
                    handler.cancel()
                    error = "服务器证书校验失败：先在连接里信任这台服务器的证书"
                    progress = 100f
                }
            }

            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val target = request.url
                if (target.host == null || target.host == session.baseUrl.host) return false
                // 插件页里的外链交给系统浏览器，别把 App 的 WebView 导航走丢。
                runCatching {
                    view.context.startActivity(Intent(Intent.ACTION_VIEW, target))
                }
                return true
            }

            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                val target = request.url
                if (target.host != session.baseUrl.host) return null
                val resolved = pluginBridgeSdkUrl(session.baseUrl, target.path, target.query) ?: return null
                return fetchBridgeSdk(session, resolved)
            }
        }
        onDispose {
            bridge.cancelAll()
            webView.stopLoading()
            webView.destroy()
        }
    }

    LaunchedEffect(contextJson) {
        // 首帧可能还没注入 host（函数不存在），这里静默失败；页面加载完成会补一次 context。
        webView.evaluateJavascript(
            "window.__astrbotPushContext && window.__astrbotPushContext(${JsonPrimitive(contextJson)})",
            null,
        )
    }

    LaunchedEffect(url, revision, reloadKey) {
        val target = url ?: return@LaunchedEffect
        webView.stopLoading()
        error = null
        progress = 0f
        webView.loadUrl(target.toString())
    }

    Box(modifier = modifier.fillMaxSize()) {
        AndroidView(factory = { webView }, modifier = Modifier.fillMaxSize())

        if (url == null) {
            Text(
                text = "插件页面地址无效",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.error,
                modifier = Modifier.padding(20.dp),
            )
        }

        if (error == null && progress < 100f) {
            LinearProgressIndicator(
                progress = { progress / 100f },
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter),
            )
        }

        error?.let { message ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.background)
                    .padding(20.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(message, style = MaterialTheme.typography.bodyMedium, color = colors.error)
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = { error = null; reloadKey += 1 }) {
                    Text("重试", fontSize = 12.sp)
                }
            }
        }
    }
}

/** 反代子路径下替 WebView 取回 bridge SDK；root 部署不会走到这里。 */
private fun fetchBridgeSdk(session: PluginPageSession, url: HttpUrl): WebResourceResponse? = try {
    val request = Request.Builder()
        .url(url)
        .apply { session.headers.forEach { (name, value) -> header(name, value) } }
        .get()
        .build()
    session.http.newCall(request).execute().let { response ->
        val body = response.body
        if (!response.isSuccessful || body == null) {
            response.close()
            null
        } else {
            WebResourceResponse(
                "application/javascript",
                "utf-8",
                response.code,
                response.message.ifBlank { "OK" },
                mapOf("Cache-Control" to "no-store"),
                body.byteStream(),
            )
        }
    }
} catch (error: Exception) {
    null
}

/** 页面上下文：bridge 用它渲染标题、主题色和语言。 */
private fun pluginViewContext(
    session: PluginPageSession,
    dark: Boolean,
    colors: ColorScheme,
): String {
    val theme = buildJsonObject {
        // 键名对齐 bridge：--astrbot-color-{primary,on-primary,text,text-secondary,...}
        put("primary", colors.primary.css())
        put("secondary", colors.tertiary.css())
        put("on-primary", colors.onPrimary.css())
        put("primaryText", colors.onBackground.css())
        put("on-surface", colors.onSurface.css())
        put("secondaryText", colors.onSurfaceVariant.css())
        put("background", colors.background.css())
        put("surface", colors.surface.css())
        put("border", colors.outline.css())
        put("error", colors.error.css())
    }
    val context = buildJsonObject {
        put("pluginName", session.pluginId)
        put("displayName", session.pluginTitle)
        put("pageName", session.viewName)
        put("pageTitle", session.viewTitle)
        put("locale", "zh-CN")
        put("target", "plugin_page")
        put("sessionId", JsonNull)
        put("isDark", dark)
        put("themeColors", theme)
    }
    return AstrClient.json.encodeToString(JsonObject.serializer(), context)
}

private fun Color.css(): String = "#%06X".format(toArgb() and 0xFFFFFF)

/**
 * 页面里的 bridge 通过 `AstrBotHost.request` 调插件 Web API。
 * 只允许走 `/plugins/extensions/{plugin}/`，复用当前连接的凭据与 pinned client。
 */
internal class PluginPageBridge(
    private val session: PluginPageSession,
    private val webView: WebView,
    private val appContext: Context,
) {

    private val sseSubscriptions = java.util.concurrent.ConcurrentHashMap<String, okhttp3.Call>()
    private val sseHttp by lazy {
        session.http.newBuilder()
            .readTimeout(0, java.util.concurrent.TimeUnit.MILLISECONDS)
            .callTimeout(0, java.util.concurrent.TimeUnit.MILLISECONDS)
            .build()
    }

    @JavascriptInterface
    fun request(method: String, endpoint: String, payload: String): String = try {
        val resolved = session.baseUrl.resolve(pluginExtensionPath(session.pluginId, endpoint))
            ?: throw IllegalArgumentException("插件接口地址无效")
        val builder = resolved.newBuilder()
        val body = if (method == "GET") {
            addQueryParameters(builder, payload)
            null
        } else {
            payload.takeIf { it.isNotBlank() } ?: "{}"
        }
        val httpRequest = Request.Builder()
            .url(builder.build())
            .apply { session.headers.forEach { (name, value) -> header(name, value) } }
            .apply {
                if (body == null) get() else post(body.toRequestBody(JSON))
            }
            .build()

        executeJson(session.http, httpRequest)
    } catch (error: Exception) {
        errorJson(error.message ?: "插件接口请求失败")
    }

    /** 插件页的文件上传：页面把 File 读成 base64，原生转 multipart 再发。 */
    @JavascriptInterface
    fun upload(endpoint: String, fileName: String, fileType: String, base64: String): String {
        return try {
            val bytes = android.util.Base64.decode(base64, android.util.Base64.DEFAULT)
            if (bytes.size > MAX_UPLOAD_BYTES) {
                errorJson("文件超过 ${MAX_UPLOAD_BYTES / 1024 / 1024} MB 上限")
            } else {
                val url = resolveEndpoint(endpoint, "{}")
                val mediaType = fileType.takeIf { it.isNotBlank() }?.toMediaTypeOrNull()
                    ?: "application/octet-stream".toMediaType()
                val form = okhttp3.MultipartBody.Builder()
                    .setType(okhttp3.MultipartBody.FORM)
                    .addFormDataPart("file", fileName.ifBlank { "upload.bin" }, bytes.toRequestBody(mediaType))
                    .build()
                val request = Request.Builder()
                    .url(url)
                    .apply { session.headers.forEach { (name, value) -> header(name, value) } }
                    .post(form)
                    .build()
                val uploadHttp = session.http.newBuilder()
                    .callTimeout(120, java.util.concurrent.TimeUnit.SECONDS)
                    .build()
                executeJson(uploadHttp, request)
            }
        } catch (error: Exception) {
            errorJson(error.message ?: "插件文件上传失败")
        }
    }

    /** 插件页的 SSE：开一条带凭据的流，逐条推给页面；页面取消时断开。 */
    @JavascriptInterface
    fun subscribeSse(subscriptionId: String, endpoint: String, params: String): String {
        if (subscriptionId.isBlank()) return errorJson("缺少 SSE 订阅 id")
        unsubscribeSse(subscriptionId)
        val url = try {
            resolveEndpoint(endpoint, params)
        } catch (error: Exception) {
            return errorJson(error.message ?: "插件 SSE 地址不合法")
        }
        val request = Request.Builder()
            .url(url)
            .header("Accept", "text/event-stream")
            .apply { session.headers.forEach { (name, value) -> header(name, value) } }
            .get()
            .build()
        val call = sseHttp.newCall(request)
        sseSubscriptions[subscriptionId] = call
        call.enqueue(object : okhttp3.Callback {
            override fun onFailure(call: okhttp3.Call, e: IOException) {
                if (sseSubscriptions.remove(subscriptionId) != null) postSseState(subscriptionId, "error")
            }

            override fun onResponse(call: okhttp3.Call, response: okhttp3.Response) {
                if (!response.isSuccessful) {
                    response.close()
                    if (sseSubscriptions.remove(subscriptionId) != null) postSseState(subscriptionId, "error")
                    return
                }
                val body = response.body
                if (body == null) {
                    response.close()
                    if (sseSubscriptions.remove(subscriptionId) != null) postSseState(subscriptionId, "error")
                    return
                }
                var failed = false
                try {
                    body.source().use { source -> readSse(call, subscriptionId, source) }
                } catch (error: IOException) {
                    failed = true
                } finally {
                    if (sseSubscriptions.remove(subscriptionId) != null) {
                        postSseState(subscriptionId, if (failed) "error" else "closed")
                    }
                }
            }
        })
        return okJson(null)
    }

    @JavascriptInterface
    fun unsubscribeSse(subscriptionId: String): String {
        sseSubscriptions.remove(subscriptionId)?.cancel()
        return okJson(null)
    }

    /** 页面跳转/销毁时清掉所有流，别让 OkHttp 线程一直挂着。 */
    fun cancelAll() {
        val calls = sseSubscriptions.values.toList()
        sseSubscriptions.clear()
        calls.forEach { call -> call.cancel() }
    }

    private fun resolveEndpoint(endpoint: String, params: String): HttpUrl {
        val resolved = session.baseUrl.resolve(pluginExtensionPath(session.pluginId, endpoint))
            ?: throw IllegalArgumentException("插件接口地址无效")
        val builder = resolved.newBuilder()
        addQueryParameters(builder, params)
        return builder.build()
    }

    private fun readSse(call: okhttp3.Call, subscriptionId: String, source: okio.BufferedSource) {
        var eventType = "message"
        var lastEventId = ""
        val data = StringBuilder()
        var hasData = false
        while (!call.isCanceled()) {
            if (source.exhausted()) break
            val line = source.readUtf8Line() ?: break
            if (line.isEmpty()) {
                if (hasData) postSseMessage(subscriptionId, data.toString(), eventType, lastEventId)
                eventType = "message"
                data.setLength(0)
                hasData = false
                continue
            }
            if (line.startsWith(":")) continue
            val colon = line.indexOf(':')
            val field = if (colon < 0) line else line.substring(0, colon)
            var value = if (colon < 0) "" else line.substring(colon + 1)
            if (value.startsWith(" ")) value = value.substring(1)
            when (field) {
                "event" -> eventType = value.ifEmpty { "message" }
                "data" -> {
                    if (hasData) data.append('\n')
                    data.append(value)
                    hasData = true
                }
                "id" -> if (!value.contains('\u0000')) lastEventId = value
            }
        }
        if (hasData) postSseMessage(subscriptionId, data.toString(), eventType, lastEventId)
    }

    private fun postSseMessage(subscriptionId: String, data: String, eventType: String, lastEventId: String) {
        evaluate(
            "window.__astrbotSseMessage && window.__astrbotSseMessage(" +
                "${JsonPrimitive(subscriptionId)}, ${JsonPrimitive(data)}, " +
                "${JsonPrimitive(eventType)}, ${JsonPrimitive(lastEventId)})",
        )
    }

    private fun postSseState(subscriptionId: String, state: String) {
        evaluate(
            "window.__astrbotSseState && window.__astrbotSseState(" +
                "${JsonPrimitive(subscriptionId)}, ${JsonPrimitive(state)})",
        )
    }

    private fun evaluate(script: String) {
        webView.post { webView.evaluateJavascript(script, null) }
    }

    /** 插件页的下载：原生拉取字节后写进系统下载目录，返回文件名给页面。 */
    @JavascriptInterface
    fun download(endpoint: String, params: String, suggestedName: String): String {
        return try {
            val url = resolveEndpoint(endpoint, params)
            val request = Request.Builder()
                .url(url)
                .apply { session.headers.forEach { (name, value) -> header(name, value) } }
                .get()
                .build()
            val downloadHttp = session.http.newBuilder()
                .callTimeout(0, java.util.concurrent.TimeUnit.MILLISECONDS)
                .readTimeout(60, java.util.concurrent.TimeUnit.SECONDS)
                .build()
            downloadHttp.newCall(request).execute().use { response ->
                val body = response.body
                if (!response.isSuccessful) {
                    errorJson("插件下载 HTTP ${response.code}")
                } else if (body == null) {
                    errorJson("插件下载返回为空")
                } else {
                    val name = downloadFileName(
                        response.header("Content-Disposition"),
                        suggestedName.ifBlank { "download.bin" },
                    )
                    val mime = body.contentType()?.toString() ?: "application/octet-stream"
                    saveToDownloads(body.byteStream(), name, mime)
                    okJson(buildJsonObject { put("filename", name) })
                }
            }
        } catch (error: Exception) {
            errorJson(error.message ?: "插件下载失败")
        }
    }

    private fun saveToDownloads(input: InputStream, name: String, mime: String) {
        val resolver = appContext.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, mime)
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: throw IOException("无法写入下载目录")
        try {
            resolver.openOutputStream(uri)?.use { output -> input.copyTo(output) }
                ?: throw IOException("无法写入下载目录")
            resolver.update(
                uri,
                ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) },
                null,
                null,
            )
        } catch (error: Exception) {
            resolver.delete(uri, null, null)
            throw error
        }
    }

    private fun executeJson(http: OkHttpClient, request: Request): String =
        http.newCall(request).execute().use { response ->
            val text = response.body?.string().orEmpty()
            val element = runCatching { AstrClient.json.parseToJsonElement(text) }.getOrNull()
            val envelope = element as? JsonObject
            val status = (envelope?.get("status") as? JsonPrimitive)?.contentOrNull
            if (!response.isSuccessful || status == "error") {
                val message = (envelope?.get("message") as? JsonPrimitive)?.contentOrNull
                    ?: "插件接口 HTTP ${response.code}"
                errorJson(message)
            } else {
                // 官方宿主的行为：有非 null data 就 unwrap，否则返回整份响应。
                val data = envelope?.get("data")
                okJson(if (data != null && data !is JsonNull) data else element)
            }
        }

    private fun addQueryParameters(builder: HttpUrl.Builder, payload: String) {
        val params = runCatching { AstrClient.json.parseToJsonElement(payload) as? JsonObject }.getOrNull() ?: return
        params.forEach { (key, value) ->
            when (value) {
                is JsonPrimitive -> builder.addQueryParameter(key, value.contentOrNull ?: value.toString())
                is JsonArray, is JsonObject -> builder.addQueryParameter(key, value.toString())
                else -> Unit
            }
        }
    }

    private fun okJson(value: JsonElement?): String = buildJsonObject {
        put("ok", true)
        if (value != null) put("data", value)
    }.toString()

    private fun errorJson(message: String): String = buildJsonObject {
        put("ok", false)
        put("error", message)
    }.toString()

    private companion object {
        val JSON = "application/json; charset=utf-8".toMediaType()
        const val MAX_UPLOAD_BYTES = 16 * 1024 * 1024
    }
}

private const val BRIDGE_NAME = "AstrBotHost"

/**
 * 宿主侧协议（与 WebUI 的 `PluginViewFrame.vue` 对齐）：
 * 收 `ready` 回上下文；收 `request` 转原生桥；其它 action 明确报 UNSUPPORTED_CAPABILITY。
 * 注入时机在 onPageFinished，bridge 的初始 ready 可能早于这里，所以注入后主动补一次 context。
 */
private val HOST_JS: String = """
(function () {
  var CHANNEL = "astrbot-plugin-page";
  function post(payload) {
    payload.channel = CHANNEL;
    window.postMessage(payload, window.location.origin);
  }
  function pushContext(context) {
    window.__astrbotHostContext = context || {};
    post({ kind: "context", context: window.__astrbotHostContext });
  }
  window.__astrbotPushContext = pushContext;
  if (window.__astrbotHostInstalled) {
    pushContext(window.__astrbotHostContext || {});
    return;
  }
  window.__astrbotHostInstalled = true;
  function respond(requestId, ok, value) {
    var message = { kind: "response", requestId: requestId, ok: ok };
    if (ok) { message.data = value; } else { message.error = value; }
    post(message);
  }
  window.__astrbotSseMessage = function (subscriptionId, data, eventType, lastEventId) {
    post({ kind: "sse_message", subscriptionId: subscriptionId, data: data, eventType: eventType, lastEventId: lastEventId });
  };
  window.__astrbotSseState = function (subscriptionId, state) {
    post({ kind: "sse_state", subscriptionId: subscriptionId, state: state });
  };
  window.addEventListener("message", function (event) {
    if (event.source !== window) { return; }
    var data = event.data;
    if (!data || data.channel !== CHANNEL) { return; }
    if (data.kind === "ready") {
      pushContext(window.__astrbotHostContext || {});
      return;
    }
    if (data.kind !== "request") { return; }
    var requestId = data.requestId;
    try {
      if (data.action === "api:get" || data.action === "api:post") {
        var payload = data.action === "api:get" ? (data.params || {}) : (data.body || {});
        var raw = window.AstrBotHost.request(
          data.action === "api:get" ? "GET" : "POST",
          String(data.endpoint || ""),
          JSON.stringify(payload)
        );
        var parsed = JSON.parse(raw);
        respond(requestId, !!parsed.ok, parsed.ok ? parsed.data : parsed.error);
        return;
      }
      if (data.action === "sse:subscribe") {
        var subscriptionId = String(data.subscriptionId || "");
        var sseRaw = window.AstrBotHost.subscribeSse(
          subscriptionId,
          String(data.endpoint || ""),
          JSON.stringify(data.params || {})
        );
        var sse = JSON.parse(sseRaw);
        respond(requestId, !!sse.ok, sse.ok ? { subscriptionId: subscriptionId } : sse.error);
        if (sse.ok) {
          post({ kind: "sse_state", subscriptionId: subscriptionId, state: "open" });
        }
        return;
      }
      if (data.action === "sse:unsubscribe") {
        window.AstrBotHost.unsubscribeSse(String(data.subscriptionId || ""));
        respond(requestId, true, { subscriptionId: data.subscriptionId });
        return;
      }
      if (data.action === "files:upload") {
        var uploadFile = data.fileBuffer || data.file;
        if (!uploadFile) {
          respond(requestId, false, "Missing uploaded file payload.");
          return;
        }
        var reader = new FileReader();
        reader.onload = function () {
          try {
            var result = String(reader.result || "");
            var comma = result.indexOf(",");
            var base64 = comma >= 0 ? result.slice(comma + 1) : result;
            var raw = window.AstrBotHost.upload(
              String(data.endpoint || ""),
              String(data.fileName || "upload.bin"),
              String(data.fileType || "application/octet-stream"),
              base64
            );
            var parsed = JSON.parse(raw);
            respond(requestId, !!parsed.ok, parsed.ok ? parsed.data : parsed.error);
          } catch (error) {
            respond(requestId, false, String((error && error.message) || error));
          }
        };
        reader.onerror = function () { respond(requestId, false, "读取上传文件失败"); };
        reader.readAsDataURL(uploadFile);
        return;
      }
      if (data.action === "files:download") {
        var raw = window.AstrBotHost.download(
          String(data.endpoint || ""),
          JSON.stringify(data.params || {}),
          String(data.filename || "")
        );
        var parsed = JSON.parse(raw);
        respond(requestId, !!parsed.ok, parsed.ok ? parsed.data : parsed.error);
        return;
      }
      respond(requestId, false, "UNSUPPORTED_CAPABILITY: " + String(data.action || ""));
    } catch (error) {
      respond(requestId, false, String((error && error.message) || error));
    }
  });
  pushContext(window.__astrbotHostContext || {});
})();
"""
