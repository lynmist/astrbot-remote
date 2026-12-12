# 插件页面（M6 初步）

对应 AstrBot 4.30.3 的「插件可视化视图」：插件在 `metadata.yaml` 的 `views` 里声明页面，
WebUI 用 iframe + bridge 打开；App 这边用 WebView + 自建宿主做同一件事。

## 服务端契约

| 用途 | 端点 | 返回 |
|---|---|---|
| 插件详情（含视图声明） | `GET /api/v1/plugins` 或 `/api/v1/plugins/{id}` | 每个插件带 `pages: [名字]`（旧）与 `views: [{name,title,description,target,i18n_key,icon_url}]` |
| 视图入口配置 | `GET /api/v1/plugins/{id}/views/{name}` | `data.content_path`，形如 `/api/v1/plugins/<插件>/views/<视图>/_t/<令牌>/?asset_token=<令牌>` |
| 视图 HTML / 资源 | `content_path` 及其相对路径 | 路径令牌自鉴权，令牌与 Dashboard 会话同寿命，只作用于这个插件的这个视图 |
| 插件 Web API | `/api/v1/plugins/extensions/{plugin}/{endpoint}` | 插件自定义 JSON；bridge 的 `endpoint` 是插件内相对路径 |

`target` 的三种用法 App 都接了：`plugin_page` 从插件详情打开；`chat_message` 是聊天消息里的内嵌卡片；
`chat_workbench_with_launcher` 从聊天页「插件」进入工作台。`chat_workbench`（不带 launcher）目前没有入口。

## 实现

| 位置 | 作用 |
|---|---|
| `core/api/PluginViewUrls.kt` | `pluginViewUrl`（令牌地址 → WebView 地址，保留反代子路径、补 `theme`）；`pluginExtensionPath`（endpoint 白名单校验） |
| `ui/plugins/PluginViewViewModel.kt` | 拉入口配置 + 当前连接（baseUrl / headers / pinned client / 指纹），组成 `PluginPageSession` |
| `ui/plugins/PluginPage.kt` | WebView 宿主：加载令牌地址、注入 bridge 宿主 JS、`AstrBotHost` 原生桥、证书指纹校验、外链交给系统浏览器 |
| `ui/plugins/PluginViewScreen.kt` | 页面骨架：标题、刷新、加载/错误/重试 |
| `ui/plugins/PluginDetailScreen.kt` | `views` 里 `target == plugin_page` 的入口列表 |

### bridge 协议

官方宿主是 Vue 的 `PluginViewFrame.vue`，协议是 `postMessage`：

- 宿主 → 页面：`{channel:"astrbot-plugin-page", kind:"context", context:{pluginName,pageName,pageTitle,target,isDark,themeColors,locale,i18n,...}}`
- 页面 → 宿主：`{channel, kind:"ready"}`、`{channel, kind:"request", requestId, action, endpoint, params|body|...}`
- 宿主 → 页面：`{channel, kind:"response", requestId, ok, data|error}`

App 直接把宿主 JS 注入页面本身（页面里 `window.parent === window`，bridge 的 postMessage 会回到自己），
所以不需要额外的 wrapper HTML，也不依赖 WebView 自己去访问插件接口。

已支持：`api:get`、`api:post`、`sse:subscribe` / `sse:unsubscribe`、`files:upload`、`files:download`。原生桥在 Kotlin 侧重新拼
`/plugins/extensions/...`、带当前连接的凭据头和 pinned client 同步执行；SSE 用单独的 OkHttp 流
（`readTimeout(0)` / `callTimeout(0)`）逐块解析 `event:` / `data:` / `id:`，按官方宿主的
`sse_message` / `sse_state` 协议推回页面，页面跳转或销毁时统一 cancel。上传把页面读出的 base64
转成 multipart `file` 字段，上限 16 MB；下载由原生写进系统下载目录（MediaStore，文件名取
`Content-Disposition`），返回 `{filename}`。

`view.action` 只在聊天卡片宿主（`target=chat_message`）下启用；独立页/工作台没有卡片快照，
调用会返回 `UNSUPPORTED_CAPABILITY`。`chat.fill` / `chat.send` 只在工作台宿主下启用。

## 主题与语言（按 AstrBot 规范）

AstrBot 4.30.3 的插件页面主题走两条通道，App 两边都照做：

1. **URL query `theme=dark|light`**：`GET /plugins/{id}/views/{name}` 拿到的 `content_path` 后面由 App 补
   `theme` 参数；服务端 `_get_request_theme` 只认这两个值，命中后把 `data-theme` 写进 `<html>`、
   补 `<meta name="color-scheme">`，并把同样的 `theme` 传给注入的 bridge SDK。
2. **bridge context**：服务端 `serve_bridge_sdk` 会用 `theme` 生成初始 context（`isDark`、`locale`、`i18n` 等），
   App 的宿主再补 `themeColors`（键对齐 bridge 消费的 `--astrbot-color-*`：`primary` / `secondary` /
   `on-primary` / `primaryText` / `secondaryText` / `background` / `surface` / `border` / `error`）。

App 侧的深浅色来自 `LocalDarkTheme`（跟随系统 / 手动浅色 / 手动深色，和 `AstrBotTheme` 用同一来源），
WebView 里的插件页和交互卡片都读它，而不是各自调 `isSystemInDarkTheme()`。系统主题在页面打开期间变化时，
App 不重载 WebView，而是调用宿主脚本的 `__astrbotPushContext` 推一份新 context，bridge 会自己更新
`data-theme`、`color-scheme` 和 CSS tokens。`i18n` 的处理分两种：独立页不覆盖，服务端 initial context
里已经带了插件翻译；工作台和聊天卡片会把插件 i18n 一起放进 context（它们自己注入 SDK，服务端不会
再给这份 context）。语言固定 `zh-CN`（App 界面本身是中文），与服务端 entry config 默认的
`Accept-Language` 一致。

## 安全与证书

- 不把 JWT 放进 WebView 的 `CookieManager`：HTML 与静态资源靠路径令牌，API 调用走原生桥。
- 自签名证书：`WebViewClient.onReceivedSslError` 里用 `PinnedTls.matches(连接里保存的指纹, 叶子证书)`
  判断，匹配才 `proceed()`，否则取消并提示先去连接页信任证书。系统 CA 走默认校验。
- `shouldOverrideUrlLoading`：同 host 留在 WebView，外链交给系统浏览器；`file://` / `content://` 不加载。
- WebView 关掉了文件访问与 content 访问，只开 JS 与 DOM storage。

## 常驻工作台（初步）

聊天页右上角「插件」进入工作台 launcher：

- `GET /chat/workbench/views` 列出所有 `target=chat_workbench_with_launcher` 的插件视图（插件名、标题、描述）。
- 点开走 `GET /chat/workbench/views/{plugin}/{view}` 拿 `content_path` + 插件上下文，加载方式和独立插件页一样（路径令牌 + bridge SDK）。
- context 里 `target=chat_workbench_with_launcher`、`sessionId` 是打开时的聊天会话 id；页面可以用 `chat.fill(text)` / `chat.send(text)`。
- App 用 App 级 `ChatBridge`（`SharedFlow`）把工作台页面的命令送回聊天 ViewModel：`fill` 追加到草稿
  （不自动聚焦输入框），`send` 只发这段文字并把原来的草稿/引用/附件还回去；返回 `{sessionId}`。
  会话 id 不匹配时会返回错误，避免把消息发到别的会话。
- 工作台页面同样支持 api/SSE/上传下载；`view.action` 不适用于工作台（没有卡片快照）。

## 交互卡片（初步）

聊天消息 `content.message[]` 里的 `{type:"view", id}` 现在会直接在消息里内嵌一张 260dp 高的卡片
（WebView 内部滚动），卡片下方有「全屏」入口；复杂卡片建议全屏看。数据来自 `GET /api/v1/chat/views/{id}`：

- `html` 是视图源文件，`base_url` 是带路径令牌的资源基址；App 把 bridge SDK 脚本按 `base_url`
  里的令牌补进 HTML，再用 `loadDataWithBaseURL` 加载，相对资源沿令牌前缀解析。
- `data` / `revision` 组成快照，作为 `context.view` 注入 bridge；`target` 固定 `chat_message`。
- 动作：页面 `view.action(actionId, data)` → bridge 的 `view:action` → 原生 `POST /chat/views/{id}/actions`
  （`action_id` / `interaction_id` / `expected_revision` / `data`）→ 立刻返回，让页面 Promise 结束；
  后台线程轮询 `GET /chat/views/{id}/actions/{interaction_id}`，完成后重新 `GET /chat/views/{id}`，
  用 `{kind:"context", context:{view:snapshot}}` 把新快照推回页面（`view.subscribe` 会收到）。
- `409 REVISION_CONFLICT` 响应里的 `snapshot` 也会推回页面，避免页面拿着旧 revision 继续操作。

限制：卡片固定 260dp 高、内部滚动，不做 WebView 自适应高度；每个可见卡片会有一个 WebView，
长会话里大量卡片可能偏重，所以另留「全屏」入口。服务端没有 SSE 快照推送，卡片打开期间每 15 秒拉一次
`/chat/views/{id}`，revision 变大才推给页面；页面关掉就停。这几点在 `docs/m4-gaps.md` 里也记着；
工作台页面也复用同一套 WebView 宿主，命令走 `ChatBridge`。

## 已知限制

1. **不是像素级复刻 WebUI**：插件页面是 WebView 顶层文档（不是 WebUI 的 sandbox iframe），bridge 按协议由 App
   自己托管；`window.parent === window`，`postMessage` 回到页面自身。
2. **注入时机**：宿主在 `onPageFinished` 注入，bridge 的初始 `ready` 可能已经发过；宿主注入后主动补一次
   `context`，`bridge.ready()` 仍能 resolve。页面若在 ready 之前调用接口且不重试，早期请求会丢。
3. **bridge SDK 子路径**：服务端注入的是绝对路径，App 在 `shouldInterceptRequest` 里重拼；如果反代前缀再套一层
   （例如 `/astrbot/api/v1` 以外的写法），仍可能 404。
4. **卡片**：固定 260dp 高 + 15 秒轮询快照；没有服务端 SSE 推送，长会话里多张卡片会各起一个 WebView。
5. **工作台**：`chat.fill` 追加草稿但不自动聚焦输入框；`chat.send` 只发文字，不发附件/引用（原草稿会保留）。
6. **下载**：写进系统下载目录，不弹浏览器式的下载 UI。
