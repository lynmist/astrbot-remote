# AstrBot 前线控制 · 设计原型

Android 远程遥控器（原生 Compose 目标）的高保真设计原型。打开 `index.html` 即可交互：`?view=links|deck|chat|manage|adapters|plugins|personas|kb|files|tasks|updates` 直达某屏，`?notices=1` 打开通知中心，`?backups=1` 打开备份，`?market=1` 打开插件市场，`?shot=1` 关掉启动动效。

## 设计契约

| 项 | 取值 |
|---|---|
| family | `endfield`（白底 / 炭黑 / 信号黄） |
| depth | `minimal`（家族只做点缀，正文靠排版与细线） |
| 视口 | 390 × 844，竖屏优先；≥760px 时以机身框呈现 |
| 主轴 | 连接 → 总览 → 聊天 → 管理（9 个入口，顺序固定）→ 各自子页 / overlay |

信号黄 `#fffa00` 只出现在这些位置：当前连接的左侧 2px 竖线、dock 当前项的 2px 短线、延迟曲线的当前采样点、进度条、日志里的 ERR 标签、版本号后的 6px 方块、未读通知点。其余全部是中性色与发丝线。绿色 `#12a36b`（深色下 `#3ddc97`）仅表示在线。图标为 15px 线性、1.4px 描边，只出现在管理入口行首与行内动作，不填充、不参与正文。六屏总览见 `shots/board.png`，深色版 `shots/board-dark.png`；管理入口、子页与 overlay 见十二屏 `shots/board-admin.png`。

## 信息架构（顺序即优先级）

底部只有 4 个 tab，顺序固定：

`连接 → 总览 → 聊天 → 管理`

管理页不是分段 tab，而是一个平铺入口列表，一行进一个页面：

| 顺序 | 入口 | 形态 |
|---|---|---|
| 01 | 适配器 | 子页 |
| 02 | 模型提供商 | 子页（来源列表 → 来源详情：配置 / 拉取模型 / 编辑模型） |
| 03 | 插件 | 子页（插件 / 市场 / 插件源） |
| 04 | 管理行为 | 子页（指令 / 函数工具，JWT） |
| 05 | MCP | 子页 |
| 06 | Skills | 子页 |
| 07 | 人格 | 子页 |
| 08 | 知识库 | 子页（JWT） |
| 09 | 定时任务 | 子页（JWT） |
| 10 | 更新 | 子页（JWT） |
| 11 | 备份 | 子页（JWT） |
| 12 | 日志 | 全屏 overlay（JWT） |

规则：

- 最多两层：tab → 子页 / overlay。**禁止 tab 里再套 tab、分段里再套分段。**
- 子页顶部只有一个返回箭头 + 标题；一页只做一件事。
- 同一时间只开一个 overlay；overlay 自带返回，不叠第二个。
- 每屏最多一个主操作；其余用 ghost 或文字动作。
- 新的管理功能先决定它属于哪个已有入口；没有归属才加新行，不加新层。

## 深色模式

- 默认跟随系统 `prefers-color-scheme`；顶栏右侧的月亮/太阳按钮可手动切换，选择写入 localStorage。
- 也可用 URL 强制：`?theme=dark` / `?theme=light`（截图脚本就是这么用的）。
- 只换语义令牌，不复制第二套布局：`--paper #131315`、`--surface #1a1a1d`、`--ink #e9e9e6`、`--line rgba(233,233,230,.10)`。
- 主按钮反转为浅底深字；开关的轨道与滑块、图表描边与填充、toast 都用独立令牌，不靠调透明度。
- 日志层在两种主题下都是深色，深色模式再压暗一档（`#0b0b0d`），保持“控制台”与“应用”两个层级。
- 黄色没有增减：深色下仍然是那 6 处，只是周围变暗后对比更强。

## 认证模型：API Key 为主，JWT 只在需要时

- 每个连接保存 API Key（Keystore 加密）和**可选的管理员会话**，两者可以并存：Key 负责日常数据面，账号会话负责系统能力。
- API Key 覆盖 11 个公开 scope：`bot`、`provider`、`persona`、`im`、`config`、`chat`、`data`、`file`、`plugin`、`mcp`、`skill`。
- `system`（更新、日志、备份、定时任务、运行统计）和 `kb`（知识库）**不开放给 API Key**，只能用管理员 JWT。
- 连接列表上直接标出当前凭据：`v4.30.3 · ADMIN` 或 `KEY ONLY`；顶栏 chip 同理。
- 能力探测：连上后先用 Key 试一次系统接口，403 就把对应屏标成 locked，而不是报错。
- 管理员会话保存加密后的密码（Keystore，编辑时留空表示保持不变）和 JWT（HttpOnly cookie 值，7 天）；JWT 过期可用保存的密码静默重登。TOTP 验证码是**可选、一次性**的，登录时用一次就丢；没开 TOTP 的账号留空即可。勾选“记住此设备”可复用 AstrBot 的 trusted-device cookie。
- locked 屏给统一的「建立管理员会话」入口，登录成功后只刷新这几块，聊天/插件等不受影响。
- 连接本身可编辑：点行尾铅笔改名称/地址，同时配置 API Key 与可选管理员会话（用户名/密码/可选 TOTP），删除连接需确认；账号登录对应 `POST /auth/login`（username/password/code/trust_device_flag）。

## 屏幕职责

| 屏 | 回答的问题 | 主要元素 |
|---|---|---|
| 连接 | 我有哪几台、哪台在线、哪台要更新 | 三格统计、实例列表（当前项黄线）、最近事件、新建连接 |
| 总览 | 当前这台现在怎么样 | 运行时长 + 校准环、四项指标、延迟曲线（10 次探活）、四个快捷操作（更新/重载/日志/备份） |
| 聊天 | 和这台机器人聊、把消息推到平台 | 会话切换/搜索/新建/重命名/删除、思考与工具调用折叠、流式回复、停止/重新生成、图片与文件、引用回复、对话配置、IM 推送 |
| 会话历史 | 以前聊过什么、在哪聊的 | 搜索标题/平台、平台与时间、消息数；从聊天栏的历史按钮进入 |
| 管理（入口） | 有哪些工具、状态如何 | 12 行入口，左手线性图标，右手计数 / 异常 / LOCKED；顺序固定 |
| 适配器 | 接了哪些平台、开没开 | 运行/停用/异常统计、类型码与状态、方形开关、点铅笔编辑（名称/连接信息/启停/删除）、接入入口 |
| 模型提供商 | 有哪些来源、每个来源下有什么模型 | 来源列表（名称/Base URL/类型/模型数，点进详情）；详情页：名称/Base URL/Key/类型、测试连接、保存、拉取模型、模型启停与编辑；页内还有 Agent 配置与 T2I 模板 |
| 插件 | 装了哪些插件、市场里还有什么、源在哪 | 插件列表、市场（分类筛选）、插件源（官方标记/编辑） |
| 管理行为 | 指令和函数工具是否正常 | 指令/函数工具切换、状态筛选、搜索、启停、详情（JWT） |
| MCP | 挂了哪些 MCP 服务器 | 名称/传输方式（stdio/http/sse）/工具数/开关；点铅笔编辑名称/传输/命令/URL，删除需确认 |
| Skills | 装了哪些 Skill | 名称/说明/开关 |
| 人格 | 用哪套提示词说话 | 人格列表、默认标记、名称与提示词编辑 |
| 知识库 | 有哪些知识库、多大 | 文档数/块数/更新时间、检索测试入口（JWT） |
| 定时任务 | 定时任务是否正常 | cron 表达式、下次运行、上次结果、开关、立即运行（JWT） |
| 任务编辑 | 这条任务到底怎么跑 | 名称 / cron / 时区 / 会话 / 人格 / 模型 / 备注 / 启用，保存前校验 cron；删除需确认 |
| 插件市场 | 还能装什么插件 | 搜索、作者与安装量、安装状态 |
| 备份 | 出事能不能回到上一版 | 子页：快照列表（自动/手动）、立即备份、恢复/导出/删除、保留策略 |
| 通知中心 | 有什么事需要我处理 | 告警/更新筛选、未读态、全部已读、点击跳转对应页 |
| 插件详情 | 这个插件能做什么 | 版本/状态、页面列表、编辑配置、重载 |
| 插件配置 | 这个插件有哪些可调项 | 按 schema 渲染的开关/数字/下拉/文本，保存即写回 |
| 知识库检索 | 库里到底能不能召回 | 查询输入、top-k 片段、相似度条 |
| 插件页面 | 插件自己的 WebUI | 顶部返回/地址/刷新、页面内容（WebView 承载） |
| 管理员会话 | 系统能力要不要解锁 | 用户名/密码/TOTP、记住此设备、只存 JWT、locked 状态与解锁入口 |
| 更新 | core / dashboard 是不是最新 | 已安装 → 最新对比、通道 tab、版本选择（仅更新到更新版本）、更新日志、二次确认、进度条（需要管理员会话） |
| 日志 | 现在发生了什么 | 全屏深色实时流、级别筛选、暂停、条数/滚动状态 |

## 多连接模型

- 每个连接是一个 profile：`名称 / 地址 / 端口 / 凭据 / 最近状态`，凭据入设备密钥库。
- 所有 profile 并行轮询（4s），切换只改 `activeId`，不重建会话。
- 入口有两处：顶栏 chip 打开切换 sheet；连接页点任意行。
- 事件流把跨实例的异常与更新集中显示，避免逐个点开。

## AstrBot API 映射

| UI | 接口 |
|---|---|
| 新建连接 / 登录 | `POST /api/v1/auth/login`、`/auth/totp/setup`、`/auth/totp/recovery`；API Key（`Authorization: Bearer abk_…`）或管理员 JWT |
| 实例状态 | `GET /api/v1/stats`、`/stats/version`、`/stats/start-time`、`/bots/stats` |
| 适配器类型 | `GET /api/v1/bot-types`（返回各类型 schema，表单动态生成） |
| 扫码 / 注册 | `POST /api/v1/bot-types/{bot_type}/registration`（start / poll，返回 qrcode、device_code） |
| 适配器列表 / 编辑 / 启停 | `GET/POST /api/v1/bots`、`PUT /bots/{id}`、`PATCH /bots/{id}/enabled`、`POST /bots/{id}/test`；类型模板来自 `GET /bot-types` 的 schema |
| 指标 | `GET /api/v1/plugins`、`/providers`、`/knowledge-bases` |
| 更新 | `GET /api/v1/updates/check`、`/updates/releases?type=core 或 dashboard`（`tag_name` / `published_at` / `body`）、`POST /updates/core`（body 可带 `version`，但只能比当前新；降级/同版本会被拒绝）、`POST /updates/dashboard`、`GET /updates/progress/{task_id}` |
| 日志 | `GET /api/v1/logs/live`（流）、`/logs/history` |
| 聊天 | `GET /api/v1/chat/sessions`、`/chat/ws`、`/chat/runs/{run_id}/stream`、`/chat/sessions/{id}/messages/{msg_id}/regenerate`、`/chat/configs` |
| 推送到平台 | `POST /api/v1/im/messages`（`/im/bots` 取目标） |
| 插件 | `GET /api/v1/plugins`、`PATCH /plugins/{id}/enabled`、`POST /plugins/reload`、`POST /plugins/{id}/update`（`reinstall: true` = 强制重装）、`POST /plugins/update`（批量 / update_all） |
| 插件页面 | `GET /api/v1/plugins/views?plugin_id=`（列页面）、`GET /api/v1/plugins/view?plugin_id=&page_name=`（入口 HTML） |
| 插件配置 | `GET /api/v1/plugins/{plugin_id}/config/schema`、`GET/POST /plugins/{plugin_id}/config` |
| 知识库 | `GET /api/v1/knowledge-bases`、`/knowledge-bases/{id}/documents`、`/knowledge-bases/{id}/retrieve` |
| 定时任务 | `GET/POST /api/v1/cron/jobs`、`PATCH/DELETE /cron/jobs/{job_id}`、`POST /cron/jobs/{job_id}/run` |
| 备份 | `GET/POST /api/v1/backups`、`GET /backups/{filename}`（下载）、`POST /backups/{filename}/import`、`DELETE /backups/{filename}` |
| 人格 | `GET/POST /api/v1/personas`、`GET /personas/tree` |
| 附件 | 只在聊天/插件里出现：`POST /api/v1/files`（上传）、`GET /files/{attachment_id}`（元数据）、`GET /files/{attachment_id}/content`（内容）；没有独立文件页，也没有全局列表接口 |
| 插件市场 | `GET /api/v1/plugins/market?category=&sort=&keyword=`、`GET /plugins/market/categories`、`POST /plugins/install/{github,git,url,upload}` |
| 插件源 | `GET/POST/PUT /api/v1/plugin-sources`、`DELETE /plugin-sources/{source_id}` |
| 插件文档 | `GET /api/v1/plugins/readme?plugin_id=`、`/plugins/changelog?plugin_id=`（返回文本） |
| 本地安装 | `POST /api/v1/plugins/install/upload`（multipart，字段 `file`） |
| 管理行为 | `GET/PATCH /api/v1/commands`、`GET/PATCH /api/v1/tools`（`tool` scope，API Key 不开放） |
| Agent 配置 | `GET/POST/PUT /api/v1/agent-configs`、`/agent-runtimes` |
| T2I 模板 | `GET/POST /api/v1/t2i/templates`、`GET/PUT/DELETE /t2i/templates/{name}`（content 为 HTML 字符串）、`/t2i/templates/active`、`POST /t2i/templates/default/reset` |
| 模型提供商 | `GET/POST /api/v1/providers`、`/provider-sources`、`PATCH /providers/enabled`、`POST /providers/test` |
| 拉取模型 | `GET /api/v1/provider-sources/{source_id}/models`（详情页「拉取模型」） |
| 更新日志 | `GET /api/v1/changelogs`、`/changelogs/{version}`（`system` scope，随更新页一起 locked） |
| MCP | `GET/POST /api/v1/mcp/servers`、`PATCH /mcp/servers/{id}` |
| Skills | `GET /api/v1/skills`、`POST /skills/install`、`PATCH /skills/{id}/enabled` |
| 附件 | `POST /api/v1/files/upload/{init,chunk,complete}` |

适配器表单不按平台写死：`bot-types` 给什么 schema 就渲染什么字段，因此 Telegram、Lark、Discord、OneBot 以及以后新增的适配器都能直接接。

## 可交互的部分

- 底部四个 tab（连接 / 总览 / 聊天 / 管理）、顶栏 chip 切换连接、月亮/太阳切换深色模式。
- 管理是一个入口列表：适配器 / 插件 / 人格 / 知识库 / 文件 / 定时任务 / 更新 / 备份 / 日志；每项进入单独一页，顶部返回。
- 适配器：开关联动统计与总览；每行有编辑入口，可改名称/连接信息、启停、删除（删除需确认）；「接入适配器」先选类型模板再填字段。
- 聊天：切换会话、会话搜索、新建 / 重命名 / 删除、输入发送、流式逐字输出、停止、重新生成、IM 推送 sheet。
- 聊天图片：PNG/JPG/WEBP 附件在 composer 显示缩略图，发送后气泡里直接渲染图片。
- 聊天引用：消息 `⋯` → 回复/复制；composer 顶部出现引用条，发送后气泡内带引用块；`⋯` 只在需要时出现，不占常驻空间。
- 对话配置：标题旁的模型标签可点，切换「模型 + 人格」组合（`/chat/configs`、`/config-profiles`）。
- 聊天思考与工具：每条回复上方有可折叠的“思考”（显示耗时，展开看推理）与工具调用行（工具名、状态、耗时，展开看 arg/result）；生成过程中实时更新状态。
- 聊天附件：点“+”从工作区选文件或模拟本机上传，composer 顶部出现带进度的附件条；发送后气泡里显示文件卡，AI 回复会引用文件名。
- 插件：点行打开详情（版本/状态/页面列表），点页面进入全屏 WebView 形态的插件 WebUI，支持刷新与返回；无页面的插件给出提示。
- 插件状态：列表读 `activated` 显示「已停用」、`failed/error` 显示「加载失败」；详情里 STATUS 下方有启用/停用开关，错误详情放在固定高度的小方框内（超长换行 + 滚动）。开关走 `PATCH /plugins/enabled {plugin_id, enabled}`，启用失败插件会重试加载。
- 插件：页头「全部更新 N」批量更新；行内标「可更新」；点详情可「更新到 vX」或「强制重装」（`reinstall: true`）。详情里有 `SOURCE` 行和「更新源」：先绑定安装源，再更新；可选源只有安装时记录的源与已配置的插件源。
- 插件配置：详情里“编辑配置”按 schema 渲染开关/数字/下拉/文本，保存后回写并关闭。
- 知识库：点库打开检索测试，输入查询后返回带相似度条的 top-k 片段。
- 定时任务：cron 列表、开关、点行看详情/立即运行；「编辑」进入独立编辑页（名称 / cron / 时区 / 会话 / 人格 / 模型 / 备注 / 启用），保存前校验 5 段 cron。
- 通知中心：顶栏铃铛带未读点，告警/更新筛选、全部已读、点击跳到对应页。
- 备份：总览 → 备份，列出快照，立即备份带四步进度，点开可恢复/导出/删除。
- 管理员会话：任意 locked 屏点“建立管理员会话”，填用户名/密码/TOTP（记住此设备），成功后更新、日志、备份、任务、知识库解锁；只存 JWT。
- 人格：列表 → 详情，改名称与提示词、保存、设为默认。
- 插件市场：从插件面板进入，搜索过滤、按条安装（安装中 → 已安装）。
- 模型提供商：来源列表点行进入详情；详情页改名称/Base URL/Key/类型、测试连接、保存；「拉取模型」模拟异步返回并把新模型加进该来源；每个模型可启停、点铅笔改 ID/用途。
- 新建提供商：从 15 个内置模板（OpenAI Compatible / DeepSeek / Gemini / Kimi / Zhipu / MiniMax / xAI / OpenRouter / Ollama…）里搜索选择，自动填好名称、Base URL、用途，再补 Key。
- T2I 模板：点行进入详情，直接编辑服务器上的 HTML 内容（GET/PUT `/t2i/templates/{name}`）；可导入本地 `.html`、设为当前、恢复默认、删除；模板是纯文本，没有二进制上传。
- MCP / Skills：列表、开关；MCP 可添加、点铅笔编辑（名称 / 传输 / 命令 / URL / 删除）。
- 管理行为：指令 / 函数工具切换、搜索、状态筛选、启停、详情；API Key 模式下整页 locked，建立管理员会话后解锁。
- 插件源：官方/社区源列表、官方标记、新增/编辑/删除。
- 插件文档：独立页，上半 README、下半 CHANGELOG，一次拉 /plugins/readme 与 /plugins/changelog 两段文本并按 Markdown 渲染（标题/列表/代码/链接）。
- 本地安装：插件页「从本地安装 ZIP」选包 → 二次确认 → 模拟上传校验后加入列表（真机走 multipart /plugins/install/upload）。
- 模型测试：提供商详情的每个模型有单独测试按钮（/providers/test）。
- 插件市场：分类 chips（全部/工具/对话/娱乐/游戏/媒体/效率/外部集成）+ 搜索 + 安装。
- 会话历史：从聊天栏历史按钮进入，搜索标题/平台，点条目回到聊天。
- 备份与更新：统一为管理子页（返回箭头 + MANAGE / 序号 + 标题），不再是全屏 overlay。
- 二次确认：备份创建/恢复、core 更新、插件更新/强制重装/全部更新、删除 MCP/任务、删除插件源等高风险动作先弹确认。
- 顶栏标识加大（mark 10px / 字 15px）；T2I 行尾铅笔可点，直接进模板详情。
- 更新通道切换；版本列表可选（只能选比当前新的版本，降级/同版本禁用）+ 每个版本「更新日志」；应用更新先二次确认，再走 4 步进度。
- 实时日志：打开/关闭、暂停/继续、ALL/WARN/ERR 筛选。
- `Esc` 关闭 sheet / 日志；焦点可见；`prefers-reduced-motion` 下动效关闭。

## 实现边界：插件页面是真 WebUI

- 插件自带 `views/<name>/index.html` 与资源，在 `metadata.yaml` 里声明 `views: [{name, target: plugin_page, title}]`；服务端 `/api/v1/plugins/view?plugin_id=&page_name=&theme=` 返回入口 HTML，并注入页面级 asset token（7 天、绑定 plugin+page）。
- 页面里的数据请求走插件自己注册的 Web API：`context.register_web_api(route, handler, methods, desc)` → `/api/v1/plugins/extensions/<route>`。
- App 侧只做宿主：WebView 加载入口、带上鉴权（Bearer 或 `astrbot_dashboard_jwt` cookie）、提供返回/刷新/缩放。原型里的“版本看板”是 mock 版式，用来定外壳。
- 注意：`target="plugin_page"` 的页面不能使用聊天交互 bridge（ViewSpec 校验会直接禁止 actions），它只能用插件 Web API；聊天卡片类页面在 App 里跑不了它的交互。

## 文件

```
design/prototype/
  index.html            结构（4 个 tab + 管理 hub + 子页 + overlay）
  data.js               纯 mock 数据与常量（上 API 时只替换这一层）
  app.js                渲染、状态机、交互、主题、模拟轮询
  styles.css            令牌、浅色/深色、组件、动效、竖屏重排
  design-system.html    UI 规范：颜色 / 字体 / 按钮 / 状态 / 列表 / 锁定 / 聊天过程块
  package.json          npm scripts：test / shots
  tools/shoot.mjs       CDP 截图：390×844 @2x（含深色变体）
  tools/test.mjs        CDP 交互冒烟测试（139 项）
  shots/*.png           各屏截图 + board.png / board-dark.png / board-admin.png（十二屏）/ board-chat.png（六屏）
```

## 工程约定

- **数据与视图分离**：`data.js` 只放 `state`、`REPLIES`、`IM_TARGETS`；`app.js` 不写数据字面量。接真 API 时只改数据来源，渲染层不动。
- **单一组件来源**：所有样式在 `styles.css`；新页面只能组合已有类，不允许在页面里写新样式。
- **UI 先行登记**：新增组件先在 `design-system.html` 加示例，再进页面，避免同一种控件出现两种样子。
- **脚本**：`npm test`（CDP 交互冒烟）、`npm run shots`（全量截图）；需要本机 Edge。
- 截图脚本 `?shot=1` 会关掉入场动画，避免截到淡入中间态。

截图：`node tools/shoot.mjs`（或 `npm run shots`）。自测：`node tools/test.mjs`（或 `npm test`）。

## 迁移到 Compose

- 令牌：`--ink / --paper / --ink-2 / --ink-3 / --line / --accent / --state` → `MaterialTheme.colorScheme` + 自定义 `AstrTokens`；字号 24/13/12/10 与 mono 数字对应 `Typography` 与 `FontFamily.Monospace`。
- 组件：连接行、统计条、指标格、延迟曲线（Canvas Path）、方形开关、段选择器、聊天气泡与 composer、进度条、sheet（`ModalBottomSheet`）、日志 LazyColumn。
- 结构：`NavHost` 四个 destination（连接 / 总览 / 聊天 / 管理）；管理是 hub，每个入口一个子路由；日志、备份、市场、通知是单层 overlay；连接状态放 `ViewModel`，`activeId` 与 per-profile session 分开持有。
- 聊天：WS 帧驱动 `Flow<ChatEvent>`，逐字渲染用 `AnnotatedString` 累积；停止 = 取消 WS 订阅并保留半截消息；重新生成 = 删末条后重发 run。
- 思考与工具：把事件流拆成 `ReasoningDelta`、`ToolCall(id,name,args)`、`ToolResult`、`TextDelta` 四类，UI 用可折叠 `ReasoningCard` / `ToolCallCard` 渲染；折叠状态放 `SavedStateHandle`，进程重建后保持。
- 聊天附件：选文件后走分块上传（`files/upload/{init,chunk,complete}`），composer 状态机 `附件上传中 → 就绪 → 已发送`；发送时把 attachment_id 放进消息体，气泡用本地文件元数据先渲染，不等服务端回包。
- 插件页面：`WebView` 直接加载 `/api/v1/plugins/view?plugin_id=&page_name=` 的入口 HTML；子资源由入口 HTML 里的页面级 asset token 鉴权（7 天、按插件+页面收敛），不要手工给每个子请求拼 token。无法注入自定义 header 时，用 `loadDataWithBaseURL` 或后端代理。
- 轮询与保活：前台服务挂 4s 健康检查；WS 只在日志/聊天页开启。

## 许可

GNU Affero General Public License v3.0（AGPL-3.0-only），全文见仓库根目录 `LICENSE`。原型与 App 同一协议；按 AGPL 第 13 条，分发或通过网络提供服务时要提供对应源码。

