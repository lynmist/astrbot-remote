# M4–M6 缺口清单

截至 2026-12-11。M1–M3 的完成情况与已知边界见 `docs/m1-m3-gaps.md`；
插件配置字段与 Neo 技能的行为见 `docs/plugin-config-and-neo.md`；
已完成能力以 `android/README.md` 的路线为准，本文只写「还没做 / 有坑 / 下次从哪接」。

| 里程碑 | 状态 | 一句话 |
|---|---|---|
| M4 聊天 | 可用但有深度缺口 | 会话/历史/发送/流式/停止/续传/附件/引用/配置/图片都通了；编辑、重新生成、线程、项目、批量删除、转写、历史分页未接 |
| M4.5 消息推送 | 可用 | 管理页 09，`/im/bots` + `/im/messages` |
| M5 系统页 | 完成（可选深水区除外） | 管理页 10–20 全部可用；会话 overrides 编辑器、知识库检索/分块、备份分片、runtime/T2I/Agent 配置未接；**更新按要求不做** |
| M6 插件页面 | 完成（真机未验证） | 插件详情列独立视图，WebView 加载路径令牌页面，自建 bridge 宿主支持 `api:get` / `api:post` / SSE / 文件上传下载，证书指纹校验；主题/深浅色按 AstrBot 的 `theme` query + bridge context 传递，且跟随 App 的手动主题；聊天交互卡片可内嵌（固定高度）或全屏打开并执行 `view.action`，快照 15 秒轮询；工作台 launcher + `chat.fill`/`chat.send` 已接 |
| M6 通知 | 完成（真机未验证） | 定时任务失败、备份导出/导入完成、会话新消息的本地通知：关于页开关 + `POST_NOTIFICATIONS`，WorkManager 最短 15 分钟轮询，启动时补排；定时任务按 `job_id@last_run_at` 去重，备份按 `profile_id|task_id`，聊天前台跳过且不推进基线；更新等其它长任务未接 |
| 发布 | 工具就绪 | `generate-keystore` + `release` workflow、`build.gradle.kts` 正式签名配置和 `docs/release.md` 已就绪；还差生成 keystore、加 4 个 GitHub Secrets、打首个 tag。未配置前 CI release APK 仍用 debug keystore 签名 |

## M4：聊天页还没接

接口都在 AstrBot 4.30.3 的 `dashboard/api/chat.py`，scope 全是 `chat`。

| 功能 | 端点 | 现状 | 备注 |
|---|---|---|---|
| 编辑已发消息 | `PATCH /chat/sessions/{sid}/messages/{mid}`，body `{content}` | 未接 | 只有 `can_edit` 的 user 消息；content 要整份回传 |
| 重新生成 | `POST /chat/sessions/{sid}/messages/{mid}/regenerate`，SSE | 未接 | body 是 `ChatFlags`；流处理可直接复用 `send()`，同样要抓 `run_id` 续传 |
| 线程（选中文字开侧聊） | `POST /chat/threads`、`GET/DELETE /chat/threads/{id}`、`POST /chat/threads/{id}/messages` | 未接 | 线程不进会话列表；发送路线和主会话不同（无 `session_id`） |
| 批量删除会话 | `POST /chat/sessions/batch-delete`，body `{session_ids}` | 未接 | 需要会话多选模式 |
| ChatUI 项目 | `/chat/projects` CRUD、`workspace/files`、绑定/解绑会话 | 未接 | 建议独立页面，别塞进聊天页 |
| 语音转写 | `POST /chat/transcriptions`，multipart `file` + `provider_id` | 未接 | **JWT only**；需要录音权限与音频上传 |
| 分片上传 | `/files/upload/{init,chunk,complete,abort,status}` | 未接 | 现在单次 multipart；512 MB 上限以内够用 |
| 历史分页 | 详情接口的 `has_more` / `page` / `page_size` | 未接 | 现在固定 `page_size=200`，长会话会截断；`ChatSessionDetail.hasMore` 已解析但未使用 |
| 交互卡片 | `content.message[]` 里的 `view` / `actionrow`，回调 `POST /chat/views/{id}/actions`、`GET .../actions/{interaction_id}` | 已接 | 消息内嵌/全屏，动作结果轮询后推快照；`actionrow` 由视图 HTML 自己渲染 |
| TTS / 音频帧 | SSE 的 `audio_chunk` | 忽略 | 需要播放器与音频焦点管理 |

### M4 已知限制（不是 bug）

- 聊天必须管理员会话：API Key 身份是 `api_key:<id>`，读自己的会话会 `Permission denied`。
- 配置选择按会话存在服务端；切会话时客户端回到「不发 `config_id`」，避免误改别的会话路由；点「默认配置」才显式发 `default` 删路由。
- 图片只渲染历史里的 `image` part；流式帧里的 `image` 事件、`audio_chunk`、`view` 都没处理。
- 单附件、单引用；不支持多选和批量转发。
- 断线续传只在发送中断且已拿到 `run_id` 时触发；重连后不会自动补齐历史。
- 图片按 1440px 长边降采样、32 MB 字节级缓存；超大图会显示失败而不是崩。

## M5：系统页

鉴权记号：`system` / `config` / `data` / `kb` / `tool` 是 scope；带 `JWT` 的只能管理员会话。

已完成（管理页 10–20，均在当前 `main` 上可操作）：

- **日志**：历史缓存 + 实时 tail + 导出 ZIP + TRACE 开关；详情页按行切块。
- **定时任务**：列表、新建、启停、删除、立即运行；显示 cron、umo、下次执行与上次失败。
- **API Key**：列表、新建（scope / 有效天数）、吊销、删除；明文只显示一次。
- **备份**：列表、导出（后台任务轮询）、预检查、覆盖导入、重命名、删除、下载、**直传上传**；下载经 FileProvider 分享。
- **对话记录**：列表（分页 + 平台过滤 + 关键词）、详情、重命名、删除、JSONL 导出。
- **系统配置**：整份 JSON 预览与 `PUT` 回写。
- **配置档**：列表/新建/改名/删除、整份 JSON 编辑、`/config-routes` 路由增删。
- **命令**：列表、启停、别名、权限组；一次 PATCH 只处理一个分支。
- **调用链**：历史列表（错误过滤 + 关键词）与详情；TRACE 开关在日志页。
- **会话管理**：规则列表、解绑配置、清除覆盖；自定义分组新建/删除。
- **知识库**：列表、新建（需 embedding 提供商）、删除；文档列表、上传、删除。

未做 / 可选（按用户要求跳过「更新」）：

| 分组 | 端点 | 鉴权 | 备注 |
|---|---|---|---|
| 更新 | `GET /updates/check`、`/updates/releases`、`GET /updates/progress/{task_id}`、`POST /updates/core`、`/updates/dashboard`、`POST /pip/install` | system + JWT | **按要求跳过**；长任务，提交后用 `task_id` 轮询 |
| 会话 overrides 编辑器 | `GET /sessions/overrides`、`POST /sessions/rules` | data | 现在只做规则列表的解绑/清覆盖与分组；逐项改 override 的表单没接 |
| 知识库检索 / 分块 | `/{id}/retrieve`、`/{id}/chunks`、`/documents/import`、`/documents/import-url`、`/tasks/{id}` | kb + JWT | 列表/新建/删除/文档上传删除已做 |
| 备份分片上传 | `/backups/upload/{init,chunk,complete,abort,status}` | system + JWT | 直传已接；大文件分片未做 |
| 系统 runtime 字段 | `GET /system-config/runtime` | config | 动态字段按 runtime 变化，属于配置表单的延伸 |
| T2I 模板 | `/t2i/templates` CRUD、`/t2i/templates/active`、`reset` | config | 模板是 HTML + 变量，编辑体验接近代码编辑器 |
| Agent 配置 | `/agent-configs` CRUD、`/agent-runtimes` | config | runtime 列表由服务端给，表单按 runtime 变化 |

## M6：WebView 与通知（发布除外，真机未验证）

- **插件页面（完成）**：`GET /plugins/{id}/views` 列入口，`/plugins/{id}/views/{name}` 取带路径令牌的 `content_path`；插件详情出现「插件页面」入口，WebView 直接加载令牌地址。自建 bridge 宿主支持 `api:get` / `api:post` / SSE / 文件上传下载，凭据、证书固定、反代子路径都复用连接层；主题/深浅色按 `theme` query + bridge context 传递，并跟随 App 手动主题。
- **交互卡片（完成）**：消息里的 `{type:"view", id}` 内嵌 260dp 卡片并可全屏；`view.action` 走 `POST /chat/views/{id}/actions`，后台轮询结果后把新快照推回；打开期间每 15 秒轮询一次快照。
- **工作台（完成）**：聊天页「插件」进入 launcher，`target=chat_workbench_with_launcher` 的视图全屏打开；`chat.fill` 追加草稿，`chat.send` 只发文字并保留原草稿/附件。
- **通知（完成，真机未验证）**：关于页开关；`POST_NOTIFICATIONS`；WorkManager 最短 15 分钟轮询 `/cron/jobs`、`/backups/tasks/{id}`、`/chat/sessions`，启动时按开关状态补排；定时任务按 `job_id@last_run_at` 去重，备份按 `profile_id|task_id` 且前台也提醒，聊天前台跳过且不推进基线。
- **剩余：签名与发布**：release keystore、`versionCode` 递增策略、GitHub Release 上传 APK + 变更说明。当前 release APK 由 CI 缓存的 debug keystore 签名，缓存一丢签名就变，装上去不能覆盖升级。

## 跨模块工程债（2026-12-11 现状）

已完成：

- `AstrApi` 已拆成 13 个域接口 + `AstrApi` 门面（`by` 委托，调用方零改动）；URL 编码收敛到 `UrlCodec`。
- 连接层收敛为 `AstrSession`（api / baseUrl / headers / pinned http），adapters、deck、connections 不再各自拼 `AstrClient`。
- 管理页 01–20 收敛为 `ManageEntry` 单一来源：序号/标题/副标题/路由集中维护，页眉统一 `MANAGE / NN`，`isSubPage` 改为「不在四个顶层路由里」。
- 关于页的更新检查搬到 `core/update/UpdateChecker`（复用注入的 OkHttp + 序列化，base URL 可注入，有单测），界面由 `AboutViewModel` 驱动；移除两个未接线的开关与假的「清理缓存」。
- 列表页进入改为 `LoadOnce`（30 秒 TTL）：详情返回/tab 切换不再每次都重新请求，手动「刷新」仍然直接请求。
- **ViewModel 骨架统一**：`ui/common/ConnectionAwareViewModel` 提供 `requireApi()` / `apiOrNull()`，`ui/common/ApiRunner.kt` 提供 `apiCall` / `launchApi` / `displayMessage` / `isPermissionDenied`，32 个 ViewModel 全部收编。协程取消原样抛出，不再被 `catch (Exception)` / `runCatching` 当成业务失败；401/403 统一走「被锁」而不是红字。
- **HTTP 可取消**：`AstrClient` 改成 enqueue + `suspendCancellableCoroutine`，协程取消会真的 `call.cancel()`，离开页面不用等满 `readTimeout`。新增 `AstrException.NoConnection` + `ActiveConnection.requireApi()`，统一「还没有可用的连接」。SSE 仍按行 `ensureActive()`（服务端有心跳）。
- **视觉 token**：`AstrDivider` + `AstrLine.STRONG/FAINT` 替掉 68 处分隔线 alpha 字面量；五份 `LockedCard` 合成 `ui/common/StateViews.kt` 一份；补上 `bodySmall` / `headlineMedium`。
- **表单草稿**：连接编辑的草稿进 `ConnectionsViewModel`（旋转/分屏不丢输入，密码与 Key 不进 saved state）；Cron / API Key 表单本来就在 VM；人格提示词、新建人格、插件源、备份重命名用 `rememberSaveable`；带输入框的 19 个弹窗禁点外部关闭。
- **错误重试**：列表/详情页的错误行统一成 `RetryRow(message, onRetry)`，断网或超时原地重试，不用回页眉找刷新。
- 核心网络与解析有单测：HTTP 错误映射与请求取消、SSE 心跳与鉴权映射、下载 `.part` 原子落盘与文件名逃逸、ProviderConfigs、Market i18n、人格文件夹树、JsonTree、UrlCodec、Skills 文件契约、Neo 候选/发布与删除、插件配置字段（dict/template_list/file）、设备信任 cookie、API 调用封装对取消的处理。

仍欠：

- **分页**：对话记录、日志、会话列表仍一次拉一页。服务端已有 `page` / `has_more`，但要做列表尾部加载与去重，属于 M4 深度的一部分，不是纯重构。
- **离线缓存**：断网时只有「错误 + 重试」，没有上一次的数据。要先定缓存层（DataStore / 文件 + 过期策略）和哪些页面值得缓存。
- **下拉刷新**：每个列表页眉已有「刷新」、错误行也有「重试」；没有为了手势再给 18 个页面各包一层 Material3 实验性的 `PullToRefreshBox`。
- **测试盲区**：ViewModel 状态机仍靠类型系统与编译期检查；SSE 只测了协议解析与鉴权映射，没有测真实长连接的断线重连时序。

## 明确不做（已知边界）

- Neo 的同步、payload 详情：手机端保留评估、发布 Canary/Stable、停用/回滚与删除。
- 适配器测试按钮：4.30.3 的 `POST /bots/{id}/test` 固定返回 `unsupported`，做了也是假按钮。
- 人格拖拽排序：保留上下移。
- 更新页：用户明确暂缓。

## 本批契约备忘（踩过的坑）

1. `config_id:"default"` 是**删路由**，不是空操作；不发 `config_id` 才表示沿用。
2. `umo` = `platform_id:GroupMessage|FriendMessage|OtherMessage:session_id`；`/im/bots` 读的是配置，离线平台也会出现，发送时才校验在跑。
3. `GET /files/{id}/content` 返回**裸字节**，不走 JSON 信封，必须自己带凭据和证书固定 client。
4. MCP 服务端字段叫 `active`（不是 `enabled`）；创建 body 平铺服务器字段；更新用 `oldName` 定位，改名同时给 `name`。
5. provider source 创建时 `config.id` 必填；删除走 `DELETE /provider-sources/by-id?source_id=`。
6. `DELETE /bots/{bot_id}?cleanup=a&cleanup=b` 是**重复 query 参数**，不是逗号数组。
7. skills 启停：`PATCH /skills/by-name`，body `{skill_name, enabled}`。
8. persona 移动：`POST /personas/move`，body `{persona_id, folder_id}`，`folder_id:null` 表示未分组；文件夹树只在 `GET /personas/tree`。
9. Neo 技能入口的判断：`GET /system-config` 的 `provider_settings.computer_use_runtime == "sandbox"` 且 `provider_settings.sandbox.booter == "shipyard_neo"`；候选/发布的 `data` 可能是数组或 `{items}`。
10. 插件配置 `file` 字段的配套上传在 `POST /plugins/{id}/config-files/{config_key}`（multipart），删除是 `DELETE /plugins/config-files` 且 body 带 `{path}`；列表返回 `{files:[...]}`。
11. `template_list` 的 schema 在 `templates.<key>.items`，条目保存时带 `__template_key`；`dict` 的 `template_schema` 只提供默认键，不限制新增键。

## 建议顺序

1. **M4 深度**：历史分页 → 编辑已发消息 / 重新生成 → 线程 → 项目。
2. **M6 已完成**（插件页面、交互卡片、工作台、通知）；只剩正式签名 + 首个 Release。
3. **发布**：正式签名 + 首个 GitHub Release（用户暂缓，但这是覆盖升级的前置）。
4. **工程债剩余**（按需，不挡功能）：列表分页、离线缓存、ViewModel / SSE 断线时序测试。
5. 更新页：继续暂缓。
