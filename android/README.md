# AstrBot 远程控制 · Android

原生 Compose 客户端。设计取自 `design/prototype`（endfield / minimal），接口按 AstrBot OpenAPI v1。

## 决策

| 项 | 取值 |
|---|---|
| 包名 | `app.lingyun.astrbot.remote` |
| 应用名 | AstrBot远程控制 |
| 桌面短名 | Astr远程控制 |
| minSdk / targetSdk | 29 / 35 |
| 范围 | 全量（API Key + 管理员 JWT） |
| 构建 | GitHub Actions |
| 分发 | GitHub Releases |

## 结构

```
android/
  app/                       单 Activity + Compose
    src/main/java/app/lingyun/astrbot/remote/
      MainActivity.kt
      AstrBotRemoteApp.kt
      ui/AstrBotApp.kt       4 个 tab 的导航壳
      ui/common/             连接感知 ViewModel 底座、API 调用封装、列表 TTL、共享状态视图
      ui/theme/              endfield 令牌与字体
      core/net/              base URL、凭据、HTTP 出口、错误映射、SSE / 文件传输
      core/api/              端点门面（AstrApi）+ 按域拆分的 *Api 接口与 DTO
      core/auth/             Keystore 加密、管理员登录
      core/profile/          连接档案与 DataStore 持久化
      core/conn/             连接探测与能力标记
      di/                    Hilt 模块
    src/test/java/...        纯 JVM 单测（MockWebServer，不需要模拟器）
```

后续按 `core:data`、`core:design`、`feature:*` 拆分；M0 先保证 CI 出包。

## 构建

CI 在 `.github/workflows/android.yml`，push 产出 debug 与 release（R8）两个 APK artifact。**日常安装用 `astrbot-remote-release`**：debug 包不跑 R8，低端机上滚动会明显掉帧。

正式签名由 `RELEASE_STORE_FILE` / `RELEASE_STORE_PASSWORD` / `RELEASE_KEY_ALIAS` / `RELEASE_KEY_PASSWORD` 环境变量或 `android/keystore.properties` 提供；没配置时 release 退回 debug 签名（只适合自用测试）。CI 的 keystore 来自 GitHub Secrets，发版流程见 [`docs/release.md`](../docs/release.md)。

本地需要 JDK 17 + Android SDK，或直接用 GitHub Actions。

## 测试

纯 JVM 单测，不需要模拟器，也不需要真的 AstrBot：

```bash
cd android
gradle :app:testDebugUnitTest
```

- `core/net`：地址归一化（裸 IP 补 `http://`、保留反代子路径、剥掉多余的 `/api/v1`）、凭据头、HTTP 失败映射（401 / 403 / 5xx / 200 + `status:error` / 坏 JSON / 连接被拒）、协程取消真的取消 OkHttp 调用、SSE 心跳与鉴权映射、下载 `.part` 原子落盘与文件名逃逸，全部用 MockWebServer 起真 HTTP。
- `ui/common`：`ApiRunner` 的取消透传与 401/403 分类、列表加载门的 30 秒窗口；`ui/manage` 的 `ManageEntry` 序号/路由唯一性。
- `core/api`：按 AstrBot 4.30.3 的真实返回结构校验 `plugins`（裸数组、`display_name`、`online_version`、失败插件的 `error`）、`bots/stats`、`stats/version`、`stats/start-time`；`ProviderConfigs`（模型条目 id/字段合并）、`MarketParser`（分类与插件 i18n）、人格文件夹树 / `sort_order`、`JsonTree`（深路径写入不丢兄弟键）。
- `core/profile`：整份连接列表用 Keystore AES-GCM 加密后落盘，测试断言密文里搜不到 Key；坏密文降级成空列表而不是崩。
- `core/auth`：登录拿 `token` 与 `astrbot_dashboard_jwt` cookie；密码错和需要 TOTP 都落到 401。
- `core/conn`：探测顺序是 `stats/start-time`（不需要凭据，测 RTT）→ `bots/stats` → `plugins` → `stats/version`；Key 模式下 version 必然 403，于是 `system` 能力标 locked 而不是报错。
- 用 `X-API-Key` 送 Key，不用 `Authorization: Bearer`：服务端见到 Bearer 会先当 JWT 解，失败才回退成 Key。
- 未知字段由 `ignoreUnknownKeys` 吸收；结构对不上会落到 `AstrException.Decode`，不会静默变成空列表。

CI 在 assemble 之前先跑这段，失败时把测试报告作为 artifact 上传。

## 文档

- `docs/chat-api-spec.md`：聊天 SSE、附件与 resume 契约
- `docs/m1-m3-gaps.md`：M1–M3 缺口与时间线
- `docs/m4-gaps.md`：M4–M6 缺口、工程债与已知边界
- `docs/m6-plugin-views.md`：插件页面 WebView、bridge 协议与限制
- `docs/m6-notifications.md`：定时任务/备份/会话消息通知、WorkManager 轮询与权限
- `docs/release.md`：正式签名、keystore 生成、GitHub Release 流程
- `docs/plugin-config-and-neo.md`：插件配置字段（dict / template_list / file）与 Neo 技能

## 路线

- M0 骨架 + CI 出包（完成）
- M1 连接 / Key+JWT / 真实 `/plugins` 冒烟（完成：网络、凭据存储、登录、探测、连接页与编辑页、自签名证书指纹信任、保存前测试、记住此设备（含 30 天设备令牌复用）、逐 scope 探测）
- M2 总览、适配器、提供商（完成：总览含宿主机内存/磁盘与今日用量、适配器列表/启停/新建编辑/删除并可带 cleanup、提供商来源新建/编辑/删除与模型条目新建/编辑/删除）
- M3 插件、人格、MCP、Skills（插件：列表/详情/更新/文档/配置（dict / template_list 可视化、file 上传与选择、`_special` 选择器）/插件源/市场（已安装标记、安装轮询、分类与插件 i18n）/本地 ZIP 安装；人格：新建、删除、改提示词、文件夹（含子文件夹）、移动与上下移排序；MCP：列表/启停/新建/编辑/删除/测试；Skills：列表、ZIP 安装、启停、删除、文件浏览与文本编辑（插件内置技能只读）；Shipyard Neo 环境下出现「本地技能 / Neo 技能」切换，Neo 页支持候选评估、发布 Canary/Stable、停用回滚与删除）
- M4 聊天（完成：会话列表/切换/重命名/删除、历史渲染、思考展开、工具名、引用回复、SSE 流式发送、停止、断线续传、附件上传、对话配置切换、历史图片渲染）
- M4.5 消息推送（完成：`/im/bots` 选平台、群聊/私聊、umo 拼接、`POST /im/messages` 发纯文本）
- M5 系统页（完成，管理页 10–20：日志 + 实时 tail + 导出 ZIP + TRACE 开关、定时任务、API Key、备份导出/下载/预检查/导入/上传、对话记录（含 JSONL 导出）、系统配置、配置档内容与路由、命令、调用链、会话规则/分组、知识库；更新暂不做）
- M6 插件页面（完成，真机未验证：插件详情列 `target=plugin_page` 的视图、WebView 加载带路径令牌的 `content_path`、自建 bridge 宿主支持 `api:get` / `api:post` / SSE / 文件上传下载、聊天交互卡片内嵌/全屏并执行动作（快照 15 秒轮询）、工作台 launcher 与 `chat.fill`/`chat.send`、主题/深浅色跟随 App 主题并按 AstrBot 的 `theme` query + bridge context 传递、证书指纹校验与失败重试）
- M6 通知（完成，真机未验证：关于页「后台通知」开关，Android 13+ 请求 `POST_NOTIFICATIONS`，WorkManager 最短 15 分钟轮询 `/cron/jobs`、`/backups/tasks/{id}` 与 `/chat/sessions`，启动时补排；备份前台也提醒，聊天前台跳过且不推进基线；更新等其它长任务未接）
- M6 其余：正式签名与发布（配置与 workflow 已就绪：`generate-keystore` 生成 keystore、`release` 在 tag 时签名并发 Release；还差生成 keystore、加 4 个 Secrets、打首个 tag）

## 许可

本仓库（含 App 与设计原型）以 **GNU Affero General Public License v3.0** 发布，全文见仓库根目录 `LICENSE`。

- SPDX：`AGPL-3.0-only`
- 允许自用、修改、分发（含商用），前提是保留版权声明、以同一协议开放衍生作品源码，并且**通过网络提供服务时也要向使用者提供源码**（AGPL 第 13 条，因此 App 内「关于 → 开源许可」必须能拿到对应源码）。
- 非官方客户端：AstrBot 本体是独立项目，按自己的协议发布；本 App 与它没有隶属关系。

