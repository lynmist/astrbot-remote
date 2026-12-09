# M4–M6 缺口清单

截至 2026-12-08，对应提交：

- M4 聊天收尾：`1e329b7`（对话配置、IM 推送、历史图片）
- M2/M3 遗留：`b597d98` + `f041822`（CI 绿，run 48097386784）
- 已完成能力以 `android/README.md` 的路线为准，本文只写「还没做 / 有坑 / 下次从哪接」

| 里程碑 | 状态 | 一句话 |
|---|---|---|
| M4 聊天 | 可用但有深度缺口 | 会话/历史/发送/流式/停止/续传/附件/引用/配置/图片都通了；编辑、重新生成、线程、项目未接 |
| M4.5 消息推送 | 可用 | 管理页 09，`/im/bots` + `/im/messages` |
| M5 系统页 | 基本完成 | 管理页 10–20：日志（含导出 ZIP 与 TRACE 开关）、定时任务、API Key、备份（含上传）、对话记录、系统配置、配置档（含内容编辑与路由）、命令、调用链、会话规则/分组、知识库；**更新按要求不做**；会话 overrides 编辑器、知识库检索/分块、备份分片上传未接 |
| M6 WebView / 通知 | 未开始 | 插件页面、交互卡片、通知 |
| 发布 | 未开始 | 只有 debug APK，不能覆盖升级 |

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
| 历史分页 | 详情接口的 `has_more` / `page` / `page_size` | 未接 | 现在固定 `page_size=200`，长会话会截断 |
| 交互卡片 | `content.message[]` 里的 `view` / `actionrow`，回调 `POST /chat/views/{id}/actions`、`GET .../actions/{interaction_id}` | 未接 | 和 M6 的插件 WebView 同一档 |
| TTS / 音频帧 | SSE 的 `audio_chunk` | 忽略 | 需要播放器与音频焦点管理 |

### M4 已知限制（不是 bug）

- 聊天必须管理员会话：API Key 身份是 `api_key:<id>`，读自己的会话会 `Permission denied`。
- 配置选择按会话存在服务端；切会话时客户端回到「不发 `config_id`」，避免误改别的会话路由；点「默认配置」才显式发 `default` 删路由。
- 图片只渲染历史里的 `image` part；流式帧里的 `image` 事件、`audio_chunk`、`view` 都没处理。
- 单附件、单引用；不支持多选和批量转发。
- 断线续传只在发送中断且已拿到 `run_id` 时触发；重连后不会自动补齐历史。
- 图片按 1440px 长边降采样、32 MB 字节级缓存；超大图会显示失败而不是崩。

## M5：系统页（接口已探明，已接三块）

鉴权记号：`system` / `config` / `data` / `kb` / `tool` 是 scope；带 `JWT` 的只能管理员会话。

已完成（`4217734` + `e9fc223` + `6b5e703`，CI 绿）：

- **日志**（管理页 10）：`GET /logs/history` 拉环形缓存，`GET /logs/live` 接 SSE 实时 tail，保留最近 400 行；错误级别高亮。未接：`/logs/export`（ZIP 下载）、trace 面板。
- **定时任务**（管理页 11）：`GET/POST/PATCH/DELETE /cron/jobs` + `POST /cron/jobs/{id}/run`；列表显示 cron、会话 umo、下次执行、上次失败；新建/编辑只发 `name/cron_expression/session/note`，启停走局部 PATCH。
- **API Key**（管理页 12）：列表、新建（可选 scope 与有效天数）、吊销、删除；新建后弹窗显示一次明文并允许长按复制。
- **备份**（管理页 13）：列表、导出（后台任务轮询）、预检查、覆盖导入（二次确认）、重命名、删除；下载走 `?token=<jwt>`，保存到 cache 后经 FileProvider 交给系统分享面板。上传备份（分片 5 个端点）未接。
- **对话记录**（管理页 14）：`GET /conversations` 列表（固定 `include_history=false`，分页 + 平台过滤 + 关键词）、详情 `GET /conversations/{cid}?user_id=`（history 是 JSON 字符串，客户端解析 role/content）、重命名、删除、单条导出 JSONL（`POST /conversations/export`，经 FileProvider 分享）。
- **系统配置**（管理页 15）：`GET /system-config` 只读预览整份 JSON，「编辑」后用 `PUT /system-config` 整份回写（body 就是 config 对象本身，不是 `{config:…}`）；提示 platform/provider/provider_sources 会被服务端固定为默认档，TOTP 改动可能需要验证码。
- **配置档**（管理页 16）：`GET/POST/PATCH/DELETE /config-profiles` 列表/新建/改名/删除；点一行进入整份 JSON 编辑（`GET/PUT /config-profiles/{id}`）；同页可增删 `/config-routes` 的 umo → 配置档路由。`default` 禁止删除。
- **命令**（管理页 17）：`GET /commands` 列表（组与子指令、别名、冲突标记、权限组）、启停、改名/别名、权限组；服务端 PATCH 一次只处理一个分支，保存时按改动逐条发。
- **调用链**（管理页 18）：`GET /trace/history`（错误过滤 + 关键词）与 `GET /trace/{id}` 详情；摘要字段按常见键兜底解析，详情按行切块展示。TRACE 开关在日志页。
- **会话管理**（管理页 19）：`GET /sessions/rules` 规则列表，支持「解绑配置」与「清除覆盖」（`POST /sessions/rules/delete`，`rule_key` 区分）；`/session-groups` 新建/删除自定义分组。完整的 override 编辑器未接。
- **知识库**（管理页 20）：`/knowledge-bases` 列表/新建（需 embedding 提供商）/删除；文档列表、上传（multipart）、删除。检索、分块、URL 导入未接。

未做 / 可选（按用户要求跳过「更新」）：

| 分组 | 端点 | 鉴权 | 备注 |
|---|---|---|---|
| 更新 | `GET /updates/check`、`/updates/releases`、`GET /updates/progress/{task_id}`、`POST /updates/core`、`/updates/dashboard`、`POST /pip/install` | system + JWT | **按要求跳过**；长任务，提交后用 `task_id` 轮询 |
| 会话 overrides 编辑器 | `GET /sessions/overrides`、`POST /sessions/rules`、`/sessions/active-umos`、`/senders` | data | 现在只做了规则列表的解绑/清覆盖与分组；逐项改 override 的表单没接 |
| 知识库检索 / 分块 | `/{id}/retrieve`、`/{id}/chunks`、`/documents/import`、`/documents/import-url`、`/tasks/{id}` | kb + JWT | 列表/新建/删除/文档上传删除已做 |
| 备份分片上传 | `/backups/upload/{init,chunk,complete,abort,status}` | system + JWT | 已接直传 `POST /backups/upload`；大文件分片未做 |
| 系统 runtime 字段 | `GET /system-config/runtime` | config | 动态字段按 runtime 变化，属于配置表单的延伸 |
| T2I 模板 | `/t2i/templates` CRUD、`/t2i/templates/active`、`reset` | config | 模板是 HTML + 变量，编辑体验接近代码编辑器 |
| Agent 配置 | `/agent-configs` CRUD、`/agent-runtimes` | config | runtime 列表由服务端给，表单按 runtime 变化 |

## M6：WebView 与发布

- 插件页面：`GET /plugins/{id}/views` 列入口，`/plugins/{id}/views/{name}` 取 HTML；消息里的 `view`/`actionrow` 交互复用同一套桥接（回调 `/chat/views/{id}/actions`）。
- 通知：新消息、长任务完成、定时任务失败。需要 `POST_NOTIFICATIONS` 权限和前台服务/WorkManager 轮询，别用常驻 WebSocket。
- 签名与发布：release keystore、`versionCode` 递增策略、GitHub Release 上传 APK + 变更说明。**当前 debug 签名每次构建不同，装上去就没法覆盖升级**，这是最该先修的。

## 跨模块工程债

- `AstrApi` 已 800+ 行，按域拆成 `ChatApi` / `PluginApi` / `ProviderApi` 等，`AstrClient` 只留传输。
- 53 个单测只覆盖网络层与解析；本批新增的端点（provider 来源、MCP、persona 文件夹、skills、IM、命令、知识库等）基本没有 MockWebServer 测试。
- 无离线缓存：断网就是空列表 + 一行错误。
- 错误只有文字，没有重试按钮；401/403/网络错误只在文案上区分。
- 列表没有下拉刷新和分页；长列表（人格、对话记录）会一次拉完。
- 市场分类 i18n 未做（用 registry 的 `display_name`）。
- 提供商「模型条目」本身不能增删改（`POST/PUT/DELETE /providers`），只能改来源和启停。
- 人格只能平铺一层文件夹，不能建子文件夹，也没有 `POST /personas/reorder` 排序。
- Skills 只能启停；安装（`POST /skills`）、删除、文件读写、neo 候选/发布未接。
- 适配器测试按钮仍不做：4.30.3 的 `POST /bots/{id}/test` 固定返回 `unsupported`。

## 本批契约备忘（踩过的坑）

1. `config_id:"default"` 是**删路由**，不是空操作；不发 `config_id` 才表示沿用。
2. `umo` = `platform_id:GroupMessage|FriendMessage|OtherMessage:session_id`；`/im/bots` 读的是配置，离线平台也会出现，发送时才校验在跑。
3. `GET /files/{id}/content` 返回**裸字节**，不走 JSON 信封，必须自己带凭据和证书固定 client。
4. MCP 服务端字段叫 `active`（不是 `enabled`）；创建 body 平铺服务器字段；更新用 `oldName` 定位，改名同时给 `name`。
5. provider source 创建时 `config.id` 必填；删除走 `DELETE /provider-sources/by-id?source_id=`。
6. `DELETE /bots/{bot_id}?cleanup=a&cleanup=b` 是**重复 query 参数**，不是逗号数组。
7. skills 启停：`PATCH /skills/by-name`，body `{skill_name, enabled}`。
8. persona 移动：`POST /personas/move`，body `{persona_id, folder_id}`，`folder_id:null` 表示未分组；文件夹列表字段是 `folder_id/name/parent_id`。

## 建议顺序

1. **release 签名 + 首个 GitHub Release**（目前 release APK 用缓存的 debug keystore 签名，缓存一丢签名就变；这一项用户暂缓）
2. M4 深度：编辑已发消息 / 重新生成 → 线程 → 项目
3. M5 可选深水区：会话 overrides 编辑器、知识库检索/分块、T2I 模板、Agent 配置
4. 工程债：拆 `AstrApi`，给新端点补测试
5. M6：插件 WebView、通知
6. 更新页（用户明确暂缓）
