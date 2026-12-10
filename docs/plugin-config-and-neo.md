# 插件配置字段与 Neo 技能

本文记录手机端对插件 `_conf_schema.json` 字段的渲染方式，以及 Shipyard Neo 技能页的能力边界。
接口契约以 AstrBot 4.30.3 的 `dashboard/api` 为准；缺口汇总见 `docs/m1-m3-gaps.md`。

## 插件配置字段

插件配置的保存语义不变：**整份 config 回传**，服务端只校验 schema 里出现过的键；
`GET /plugins/{id}/config` 若返回 `config:null`，App 会禁止保存，避免把空对象写回去。

| 字段类型 | 手机端表现 | 说明 / 限制 |
|---|---|---|
| `bool` / `string` / `text` / `int` / `float` / `list` | 开关、输入框、数字框、逗号分隔列表 | 与之前一致 |
| `object` | 可折叠分组，递归渲染子字段 | 与之前一致 |
| `dict` | 键值行编辑器：增行、删行、改键改值 | 未改动的值保留原 JSON 类型；新增值默认写字符串（避免 `00123` 变成数字）。纯转换逻辑在 `DictEntries`，有单测。 |
| `template_list` | 按 `templates.<key>.items` 生成动态表单；先选模板再新增；条目可编辑/删除 | 条目带 `__template_key`；模板里 `default` 用于初始化字段；找不到模板定义的条目只能删除。 |
| `file` | 「管理文件」弹窗：列出服务端文件、勾选写入配置、上传、删除 | 配置值是 `files/...` 相对路径的列表；勾选/取消不会删除磁盘文件，「删除」才会。 |
| `_special` | provider / umo / sender_id 选择器 | 其它 `_special` 值按普通文本处理。 |
| 未知类型 | 原值回传 | 不会丢键。 |

### `file` 用到的接口

- `GET /api/v1/plugins/config-files?plugin_id=<id>&config_key=<点号路径>` → `{files:[...]}`
- `POST /api/v1/plugins/config-files?plugin_id=&config_key=`，multipart 字段 `file` → `{uploaded:[...], errors:[...]}`
- `DELETE /api/v1/plugins/config-files?plugin_id=&config_key=`，body `{path:"files/..."}`
- `config_key` 是点号连接的 schema 路径（例如 `advanced.reference_files`），服务端会转成 `files/advanced/reference_files/` 目录。
- `file_types` 由服务端校验；App 不预过滤扩展名，失败时展示服务端 `errors`。

### 验证建议

用一个同时声明 `dict`、`template_list`、`file` 的插件：改值后保存并重进页面确认落盘；
`file` 上传后勾选保存，确认配置里出现路径；删除文件后确认列表和配置都更新。

## Neo 技能

### 入口条件

Skills 页刷新时会读 `GET /system-config`，只有同时满足：

```text
provider_settings.computer_use_runtime == "sandbox"
provider_settings.sandbox.booter == "shipyard_neo"
```

才显示「本地技能 / Neo 技能」切换。读不到配置（例如 API Key 没有 `config` scope）或条件不满足时，
入口完全不出现，页面行为与普通连接一致。

### 能力

| 对象 | 操作 | 接口 |
|---|---|---|
| 候选 | 通过 / 拒绝（带 score 与 report 留档） | `POST /skills/neo/evaluate` |
| 候选 | 发布到 `canary` / `stable`（`sync_to_local: true`） | `POST /skills/neo/promote` |
| 候选 | 删除 | `POST /skills/neo/candidates/delete` |
| 发布 | 停用（active）或回滚（inactive） | `POST /skills/neo/rollback` |
| 发布 | 删除 | `POST /skills/neo/releases/delete` |

列表来自 `GET /skills/neo/candidates`、`GET /skills/neo/releases`，`data` 既可能是裸数组，也可能是 `{items:[...]}`，客户端两种都兼容。
需要 `skill` scope；Neo 的 endpoint / access token 在服务端配置，App 不保存。

### 明确不做

- **同步**（`POST /skills/neo/sync`）：把已有 release 重新落成本地技能。发布 `stable` 时已自动同步，手机端不单独做。
- **payload 详情**（`GET /skills/neo/payload`）：查看候选/发布背后的技能内容，属于桌面端排查工具。

## 变更记录

- `9e29b4e`：Neo 删除、`dict` 键值编辑器、`template_list` 动态表单、`file` 上传/选择/删除。
- `f112618` + `4c9650c`：Neo 入口条件、候选/发布列表、评估/发布/回滚。
- `c504e66`：Skills 文件浏览与文本编辑。
