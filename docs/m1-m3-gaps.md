# M1–M3 缺口清单

初版对应 `980915b`（2026-12-08），后续状态以文内时间线为准。本文只记录「还没做 / 做得不完整 / 有坑」的部分，已完成的能力见 `android/README.md` 的路线。

> M4 及之后的缺口（聊天深度功能、M5 系统页、M6 WebView、发布）见 `docs/m4-gaps.md`。
> 插件配置字段（dict / template_list / file）与 Neo 技能的详细行为见 `docs/plugin-config-and-neo.md`。

> 2026-12-08 更新：已修复「连接档案并发覆盖」「编辑页保存抹掉刚登录的 JWT」「保存后立即返回导致写入被取消」「连接页刷新重叠与旧轮次覆盖」「总览旧轮次覆盖」「切换开关重复提交」「删除连接不清 activeId」「适配器 id 只能写在 JSON 里」「解不开档案时被静默覆盖」；并补了人格的新建/删除、MCP 的启停、自签名证书指纹信任、提供商来源的 Base URL/Key 编辑。下表保留原始记录。
>
> 2026-12-08 第二批（`b597d98` + `f041822`，CI 绿）：提供商来源新建/删除、适配器删除可勾选 cleanup 目标、总览补宿主机内存/磁盘与今日用量、Skills 启停、MCP 新建/编辑/删除/测试、人格文件夹（建/删/筛选）与移动、插件配置 `dict`/`file`/`template_list`/`_special` 可编辑、插件本地 ZIP 安装、市场已安装标记与安装轮询、连接页保存前测试 / 记住此设备 / provider·chat·mcp·skill 逐 scope 探测（5 分钟缓存）。下表里对应的「缺口」行已完成，保留作为历史。
>
> 2026-12-10（`75dc94f`）：JWT 到期前 1 小时主动续期；Skills 删除；提供商模型条目删除（新建/编辑仍未做）。
>
> 2026-12-10（`debcfcb` + `c89fb95`）：M1–M3 收尾批次。Skills 本地 ZIP 安装（`POST /skills`）；提供商模型条目新建/编辑（id 固定 `来源/模型名`，编辑只回写 id/model/enable）；人格上下移排序（`POST /personas/reorder`，只在「全部」视图里可用）与子文件夹（`/personas/tree` 拍平 + `parent_id` 新建）；插件 `_special` 选择器（select_provider* / umo / sender_id）；市场分类与插件文案 i18n（zh-CN → zh → 默认）；`file` scope 探测。同批修了评审发现的硬伤：SSE 被 `callTimeout(30s)` 掐断、上传/下载超时与半截文件、`config:null` 时保存会清空插件配置、JWT 过期仍压住 API Key、静默重登用旧快照覆盖连接档案、自签证书按 IP 访问时主机名校验失败、聊天不自动滚底/输入框被键盘挡住/选文件在主线程读、状态栏图标与 App 内主题不一致；`JsonTree.set` 写入标量时写成空对象的问题由新单测抓出并修复。工程侧把 1177 行的 `AstrApi` 拆成 13 个域接口 + 门面（`by` 委托，调用方零改动），URL 编码收敛到 `UrlCodec`。

> 2026-12-10（`d0b5a81`）：M1–M3 继续收尾。设备信任 cookie 复用；Skills 文件浏览与文本编辑（`/skills/files`、`/skills/file`，插件内置技能只读）；技能行新增「文件」入口；MCP 启停路径按段编码。
>
> 2026-12-10（`c504e66` / `8026218` / `31f0a60`，CI 绿）：Skills 文件页落地；连接层收敛为 `AstrSession`（adapters / deck / connections 不再各自拼 `AstrClient`）；所有导航参数统一 `Uri.encode`。
>
> 2026-12-10（Neo 技能）：桌面端出现「本地技能 / Neo 技能」切换的条件（`provider_settings.computer_use_runtime == "sandbox"` 且 `sandbox.booter == "shipyard_neo"`）在 App 里同样判断；条件满足时 Skills 页出现切换。Neo 页提供候选/发布列表、通过/拒绝评估、发布 Canary/Stable、停用/回滚、删除候选/发布；同步与 payload 详情留给桌面端。未配置 Neo 的连接完全看不到这个入口。
>
> 2026-12-10（插件配置可视化）：`dict` 改为键值行编辑器（未改动值保留原类型）；`template_list` 按 `templates` 生成动态表单，支持新增/编辑/删除并写入 `__template_key`；`file` 接 `GET/POST/DELETE /plugins/{id}/config-files`，可上传、勾选写回配置、删除服务端文件。`_special` 与未知类型行为不变。

## 仍然没做（M1 / M2 / M3 范围内）

- M1：无（设备信任 cookie 已闭环）。
- 人格：只能上下移，没有跟手拖拽（明确不做）；文件夹重命名/移动父级没做。
- Skills：Neo 只做评估、发布、停用/回滚与删除；同步与 payload 详情不做。
- 插件市场：安装仍是提交后轮询，没有服务端日志流。
- 插件配置：`dict` / `template_list` / `file` 已有可视化编辑；`_special` 覆盖 provider / umo / sender_id 三类，其余类型按文本或原值处理。
- 插件 WebView 页面仍属于 M6。
- 适配器测试按钮仍不做：4.30.3 的 `POST /bots/{id}/test` 固定返回 `unsupported`。

## 完成度速览

| 里程碑 | 状态 | 一句话 |
|---|---|---|
| M1 连接与认证 | 完成 | 多连接、Keystore 凭据、API Key + 管理员会话、探测、静默续期、逐 scope（含 file）、设备信任 cookie |
| M2 总览 / 适配器 / 提供商 | 完成 | 三类页面读写齐全，模型条目可新建/编辑/删除 |
| M3 插件 / 人格 / MCP / Skills | 完成 | 插件全链路；人格文件夹/排序；MCP CRUD+测试；Skills 安装/启停/删除/文件编辑/Neo 候选与发布 |

## M1：连接与认证

| 缺口 | 现状 | 影响 | 建议 |
|---|---|---|---|
| 自签名 HTTPS 不支持 | OkHttp 默认信任链，握手失败即 `Network` 异常 | 局域网反代 + 自签证书的用户直接连不上，且没有“信任此证书”的出口 | P0：加「信任此服务器证书」开关，按指纹固定（certificate pinning），不要全局关校验 |
| 删除连接不清 `activeId` | `ProfileStore.delete` 只删档案 | 删掉的正好是当前连接时，黄线消失、其余页面回退到第一个连接，状态不一致 | P1：删除时若 `activeId` 命中则改选剩余第一个或置空 |
| “记住此设备”不可选 | 登录恒传 `trust_device_flag: true`，也没持久化 trusted-device cookie | 开了二次验证的账号可能仍要频繁重登 | P2：编辑页加开关并保存 cookie |
| `jwtExpiresAt` 存了没用 | 只在探测到 401 时静默重登 | 打开页面会闪一帧 `KEY ONLY` | P2：到期前 1 小时主动续期 |
| 能力探测只覆盖 `bot` / `plugin` / `system` | `provider` / `chat` / `file` / `mcp` / `skill` 未探 | 进入对应页才知道 locked | P2：按 scope 逐项探测，结果缓存 |
| 保存前不能测连接 | 只能先保存再回列表看状态 | 地址/Key 填错要存两次 | P2：编辑页加「测试」按钮，走 `/stats/start-time` + 一次鉴权请求 |

## M2：总览 / 适配器 / 提供商

| 缺口 | 现状 | 影响 | 建议 |
|---|---|---|---|
| 提供商来源不能编辑 | 详情页只展示 Base URL / 掩码 Key / 状态 | 换 Key、改地址必须回桌面端 | P1：`PUT /provider-sources/{id}` 是**整体替换**，必须在 DTO 里保留原始 JsonObject 再回写，否则会静默丢掉 `custom_headers` / `proxy` / `timeout` |
| 提供商不能新建/删除 | 只有列表、启停、测试、拉模型 | 新增来源只能桌面端 | P2：新建来源 = `POST /provider-sources`，body `{config:{id, provider, type, key[], api_base, ...}}` |
| 适配器没有独立 id 输入框 | id 写在配置 JSON 里 | 新建时漏写 `id` 会报「配置里必须有 id」 | P1：拆出 id 字段，保存时合并进 JSON |
| 适配器删除不带 cleanup | `DELETE /bots/{id}` 不传 `cleanup` | 关联数据留在服务端 | P2：删除确认里给「是否清理关联数据」 |
| 总览浪费了三个已解析字段 | `system.memory`、`system.disk`、`daily_usage` 已解析未展示 | 宿主机磁盘/内存、今日用量看不到 | P1：总览补一组宿主机指标 + 今日用量 |
| 总览每 4 秒打三个接口 | `stats` + `stats/version` + `stats/start-time` | 公网环境请求偏多 | P2：version 降到 5 分钟一次，RTT 单独 4 秒 |
| 快捷操作缺失 | 原型上的更新/重载/日志/备份一个都没有 | 属于 M5 范围 | 计划内 |
| 适配器测试按钮缺失 | 4.30.3 的 `POST /bots/{id}/test` 固定返回 `unsupported` | 做了也是假按钮 | 暂不做 |

## M3：插件 / 人格 / MCP / Skills

### 插件配置渲染

| 字段类型 | 现状 | 原因 / 建议 |
|---|---|---|
| `bool` `string` `text` `int` `float` `list` `object` | 可编辑 | — |
| `dict`（如 `aliases`） | 只读，原样回传 | 任意键值对，`items` 为空、只有 `template_schema` 给示例；P2：通用键值行编辑器 |
| `template_list`（如 `rules`） | 只读，原样回传 | 条目先选模板再填不同字段，服务端校验严格；P3：等于再造一个动态表单 |
| `file`（如 `manual_files`） | 只读，原样回传 | 值是 `files/<字段>/xxx` 相对路径，编辑必须配 multipart 上传；P3 |
| `_special`（`select_provider` / `umo` / `sender_id`） | 当普通文本框/列表 | 需要额外数据源弹选择器；P2 |
| `slider` | 数字输入 + 区间提示 | 功能等价，只是不是滑杆 |
| `editor_mode` | 普通多行文本 | 没有代码编辑器；P3 |
| `i18n` 覆盖 | 未取 | 直接用 schema 文案；P3 |

保存语义必须记住：**整份 config 回传**。服务端只校验 schema 里出现过的键，漏传不会补默认值；`null` 会被换成类型默认值而不是 `schema.default`。

### 插件其他

| 缺口 | 说明 | 建议 |
|---|---|---|
| 本地 ZIP 安装 | `POST /plugins/install/upload`（multipart）未接 | P2 |
| 强制重装 | 4.30.3 的 `PluginUpdateRequest` 没有 `reinstall` 字段，原型文档与实际不符 | 只能卸载再装，暂不做 |
| 插件页面（WebView） | `/plugins/{id}/views` 与入口 HTML 未接 | 属于 M6 |
| 市场分类 i18n | 只用 `$meta.categories[].display_name` | P3 |
| 市场 `changelog_url` / 已安装标记 | 未展示 | P3 |
| 安装进度 | 提交后立即返回，无轮询 | P2 |

### 人格 / MCP / Skills

| 模块 | 已有 | 缺 |
|---|---|---|
| 人格 | 列表、改 `system_prompt`（`PUT /personas/by-id`） | 新建（`POST /personas`）、删除、文件夹、移动/排序 |
| MCP | 列表 | 启停（`PATCH /mcp/servers/{name}/enabled`）、增删改（`POST/PUT/DELETE /mcp/servers`）、测试 |
| Skills | 列表 | 启停（`PATCH /skills/by-name`）、安装/删除、文件读写、neo 候选与发布 |

> 这三块的接口都是齐的，只做了最小切片，不是服务端能力不足。

## 跨模块

- **没有 ViewModel 层测试**：现有 48 个单测只覆盖网络层与解析，状态机（乐观更新、失败回滚、静默重登）靠人工。
- **没有离线缓存**：断网时页面直接空 + 一行错误，不显示上次数据。
- **错误只以文字呈现**：没有可重试按钮，401/403 与网络错误的区分只体现在文案上。
- **刷新全靠页面轮询**：连接页、总览每 4 秒一次；其余页面进入时拉一次，没有下拉刷新。
- **签名与发布**：仍只有 debug 签名，每次 CI 产物签名不同，不能覆盖升级。

## 服务端契约备忘（踩过的坑）

1. Key 用 `X-API-Key` 送，不要用 `Authorization: Bearer`——服务端见到 Bearer 会先按 JWT 解，失败才回退成 Key。
2. `/api/v1/stats` 需要 `system` scope，API Key 永远 403；探测 RTT 用 `stats/start-time`（不校验凭据）。
3. `GET /plugins` 的 `data` 是裸数组；`GET /bots` 是 `{bots:[]}`；`GET /provider-sources` 是 `{sources:[]}`；`GET /personas` 又是裸数组。
4. 插件配置：`GET /plugins/{id}/config` 与 `/config/schema` 返回同一份数据，schema 在 `metadata[pluginName].items`，`metadata`/`config` 都可能为 `null`。
5. 适配器的字段名是 `enable` 不是 `enabled`，且内置适配器（QQ/Telegram）的 `schema` 是空对象，字段实际在 `/system-config/runtime`（要 `config` scope，且是 i18n key）。
6. 提供商是「来源 + 模型」合并后的视图，`id` 形如 `source/model`；来源本身不存模型列表。
7. 市场接口直接返回 registry 原文（规范见 AstrBot `docs/zh/dev/plugin-market/2026-11-25.md`），忽略 `keyword`/`category` 参数，筛选只能客户端做。
8. 不少服务层失败是 **HTTP 200 + `status:"error"`**（例如插件加载失败），客户端必须解信封而不是只看状态码。

## 建议修复顺序

1. 自签名 HTTPS 信任（否则部分用户完全用不了）
2. 删除连接清 `activeId`
3. 提供商来源编辑（保留原始 JSON）
4. 适配器 id 独立字段
5. 总览补宿主机磁盘/内存与今日用量
6. MCP 启停/增删 → Skills 启停 → 人格新建/删除
7. 插件配置 `dict` → `file` → `template_list`
