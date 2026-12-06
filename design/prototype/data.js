/* Mock data layer for the prototype.
   Shapes mirror AstrBot OpenAPI v1 responses; replace with API calls later. */

const now = Date.now();

const state = {
  tab: 'links',
  segment: 'adapters',
  activeId: 'wf01',
  channel: 'core',
  pickedRelease: null,
  live: true,
  level: 'all',
  behaviorTab: 'commands',
  behaviorStatus: 'all',
  marketCat: 'all',
  providerId: 'ps1',
  pluginDocId: 'p1',
  taskId: 't1',
  taskEnabledDraft: true,
  t2iId: 't2i1',
  profiles: [
    {
      id: 'wf01', code: 'WF-01', name: '主控',
      host: '154.36.164.182', port: 6120,
      online: true, latency: 38,
      core: '4.30.3', latest: '4.31.0', dashboard: '1.0.0', dashboardLatest: '1.0.0',
      plugins: 14, providers: 6, kb: 2, sessions: 42, messages: 1284,
      startedAt: now - 9_679_000,
      auth: { key: true, admin: true, username: 'astrbot', hasPassword: true },
      adapters: [
        { id: 'a1', type: 'aiocqhttp', detail: 'ONEBOT v11', name: '主 QQ 机器人', enabled: true, status: 'online' },
        { id: 'a2', type: 'telegram', detail: 'BOT TOKEN', name: 'TG 私聊', enabled: false, status: 'off' },
        { id: 'a3', type: 'lark', detail: 'FEISHU APP', name: '飞书值班群', enabled: true, status: 'online' },
        { id: 'a4', type: 'discord', detail: 'BOT TOKEN', name: 'Discord 服务器', enabled: false, status: 'error' }
      ]
    },
    {
      id: 'wf02', code: 'WF-02', name: '测试机',
      host: '127.0.0.1', port: 6120,
      online: true, latency: 12,
      core: '4.29.7', latest: '4.31.0', dashboard: '1.0.0', dashboardLatest: '1.0.0',
      plugins: 9, providers: 3, kb: 1, sessions: 7, messages: 163,
      startedAt: now - 1_402_000,
      auth: { key: true, admin: false },
      adapters: [
        { id: 'b1', type: 'aiocqhttp', detail: 'ONEBOT v11', name: '测试号', enabled: true, status: 'online' }
      ]
    },
    {
      id: 'wf03', code: 'WF-03', name: '备用',
      host: '10.0.0.12', port: 6120,
      online: false, latency: null,
      core: '4.30.0-beta.2', latest: '4.31.0', dashboard: '1.0.0', dashboardLatest: '1.0.0',
      plugins: 12, providers: 5, kb: 0, sessions: 0, messages: 0,
      startedAt: null, note: '凭据失效',
      auth: { key: true, admin: false },
      adapters: []
    }
  ],
  latency: {
    wf01: [31, 34, 29, 41, 38, 44, 36, 33, 47, 38],
    wf02: [11, 13, 12, 15, 12, 10, 14, 12, 13, 12],
    wf03: []
  },
  releases: {
    core: [
      { v: '4.31.0', date: '2026-12-05', size: '2.4 MB', notes: 'provider 概率取整修复 · dashboard 增补 embedding/rerank 选择器' },
      { v: '4.30.3', date: '2026-11-28', size: '2.3 MB', notes: '当前安装版本' },
      { v: '4.30.2', date: '2026-11-21', size: '2.3 MB', notes: '插件依赖安装顺序修复' }
    ],
    dashboard: [
      { v: '1.0.0', date: '2026-11-28', size: '18.6 MB', notes: '与当前 core 匹配' }
    ]
  }
};

/* ---------- access + chat model ---------- */

state.plugins = [
  { id: 'p1', name: 'astrbot_plugin_endfield_kb', label: '终末地资料库', desc: '版本推送', ver: '2.1.0', on: true, source: 'AstrBot 官方',
    views: [{ name: 'dashboard', title: '版本看板' }, { name: 'subscribers', title: '订阅管理' }],
    schema: [
      { key: 'push', label: '版本变化时推送', type: 'bool', value: true },
      { key: 'interval', label: '检查间隔（分钟）', type: 'number', value: 30, min: 5 },
      { key: 'channel', label: '推送目标', type: 'select', value: 'qq', options: [['qq', 'QQ 群 · 终端'], ['lark', '飞书 · 值班群'], ['tg', 'Telegram · 私聊']] },
      { key: 'template', label: '公告模板', type: 'text', value: '【终末地】{version} 已上线' }
    ] },
  { id: 'p2', name: 'astrbot_plugin_helpimage', label: '帮助图', desc: '帮助菜单图片化', ver: '1.4.2', latest: '1.5.0', on: true, source: 'AstrBot 官方' },
  { id: 'p3', name: 'astrbot_plugin_qqadmin', label: 'QQ 群管', desc: '群管理指令', ver: '0.9.7', on: true, source: 'AstrBot 官方' },
  { id: 'p4', name: 'astrbot_plugin_websearch', label: '联网搜索', desc: '搜索工具', ver: '1.1.0', on: false, source: '社区镜像 · Endfield' },
  { id: 'p5', name: 'astrbot_plugin_scheduler', label: '定时任务', desc: '定时任务', ver: '2.0.3', latest: '2.1.0', on: true, source: 'AstrBot 官方',
    views: [{ name: 'calendar', title: '任务日历' }],
    schema: [
      { key: 'timezone', label: '时区', type: 'select', value: 'Asia/Shanghai', options: [['Asia/Shanghai', 'Asia/Shanghai'], ['UTC', 'UTC']] },
      { key: 'concurrency', label: '并发任务上限', type: 'number', value: 4, min: 1 },
      { key: 'notify', label: '失败时通知管理员', type: 'bool', value: true }
    ] },
  { id: 'p6', name: 'astrbot_plugin_memegen', label: '表情包', desc: '表情包生成', ver: '0.3.1', on: false, failed: true, error: 'metadata.yaml 缺失：插件根目录下没有找到 metadata.yaml，无法读取 name / version / author，已跳过加载。', source: '社区镜像 · Endfield' }
];

state.kbs = [
  { id: 'k1', name: '终末地资料库', docs: 128, chunks: 2412, updated: '2 小时前' },
  { id: 'k2', name: 'AstrBot 官方文档', docs: 64, chunks: 980, updated: '昨天' }
];

state.tasks = [
  { id: 't1', name: '每日站会提醒', cron: '30 8 * * *', next: '明天 08:30', enabled: true, last: '成功 · 08:30', timezone: 'Asia/Shanghai', session: 'webchat:FriendMessage:standup', persona: '终端', provider: 'gpt-4o-mini', note: '工作日站会' },
  { id: 't2', name: '版本检查', cron: '0 22 * * *', next: '今天 22:00', enabled: true, last: '成功 · 昨天 22:00', timezone: 'Asia/Shanghai', session: 'webchat:FriendMessage:ops', persona: '无个性', provider: 'deepseek-chat', note: '检查 AstrBot 更新' },
  { id: 't3', name: '周报收集', cron: '0 18 * * 1', next: '周一 18:00', enabled: false, last: '已暂停', timezone: 'Asia/Shanghai', session: 'lark:GroupMessage:weekly', persona: '终端', provider: 'gpt-4o-mini', note: '' },
  { id: 't4', name: '清理会话缓存', cron: '0 4 1 * *', next: '12-01 04:00', enabled: true, last: '失败 · 上次超时', error: true, timezone: 'UTC', session: 'webchat:FriendMessage:ops', persona: '无个性', provider: 'deepseek-chat', note: '每月清理' }
];

state.noticeFilter = 'all';
state.notices = [
  { id: 'n1', level: 'alert', title: 'WF-03 凭据失效', detail: '10.0.0.12 的登录凭据过期，实例离线', time: '12:41', read: false, goto: 'links' },
  { id: 'n2', level: 'alert', title: 'Discord 适配器异常', detail: 'token 校验失败：401 Unauthorized', time: '12:33', read: false, goto: 'adapters' },
  { id: 'n3', level: 'update', title: 'AstrBot 4.31.0 可用', detail: 'WF-01 当前 4.30.3，可更新', time: '12:38', read: false, goto: 'updates' },
  { id: 'n4', level: 'update', title: '插件 scheduler 有更新', detail: '2.0.3 → 2.0.4', time: '11:50', read: true, goto: 'adapters' },
  { id: 'n5', level: 'alert', title: '定时任务失败', detail: '清理会话缓存：执行超时', time: '昨天 04:02', read: true, goto: 'adapters' }
];

state.backups = [
  { id: 'b1', name: 'astrbot-backup-20261206-1200.zip', size: '18.4 MB', time: '今天 12:00', kind: '自动' },
  { id: 'b2', name: 'astrbot-backup-20261205-1800.zip', size: '18.1 MB', time: '昨天 18:00', kind: '自动' },
  { id: 'b3', name: 'before-update-4.31.0.zip', size: '17.9 MB', time: '昨天 14:22', kind: '手动' }
];

state.personas = [
  { id: 'pe1', name: '终端', isDefault: true, prompt: '你是 AstrBot 的终端助手。回答简洁，先给结论再给理由，不寒暄。' },
  { id: 'pe2', name: '明日方舟助手', prompt: '你是明日方舟资料助手，熟悉干员、关卡与基建，引用资料时说清来源。' },
  { id: 'pe3', name: '无个性', prompt: '直接回答，不加角色设定与语气修饰。' }
];

state.files = [
  { id: 'f1', name: '终末地-1.7.2-公告.md', size: '12 KB', time: '今天 12:04' },
  { id: 'f2', name: 'logs-2026-12-05.zip', size: '2.1 MB', time: '昨天 18:20' },
  { id: 'f3', name: 'cover.png', size: '840 KB', time: '昨天 14:10' },
  { id: 'f4', name: 'faq.txt', size: '3 KB', time: '11-28' }
];

state.market = [
  { id: 'm1', name: 'astrbot_plugin_endfield_kb', label: '终末地资料库', author: 'lingyun', desc: '版本推送与订阅', installs: '1.2k', installed: true, cat: 'tools' },
  { id: 'm2', name: 'astrbot_plugin_scheduler', label: '定时任务', author: 'astrbot', desc: 'cron 调度', installs: '2.4k', installed: true, cat: 'productivity' },
  { id: 'm3', name: 'astrbot_plugin_memegen', label: '表情包', author: 'community', desc: '把一句话变成梗图', installs: '860', installed: false, cat: 'fun' },
  { id: 'm4', name: 'astrbot_plugin_rss', label: 'RSS 订阅', author: 'community', desc: '把 RSS 更新推到群里', installs: '540', installed: false, cat: 'integration' },
  { id: 'm5', name: 'astrbot_plugin_weather', label: '天气', author: 'community', desc: '每日天气推送', installs: '1.1k', installed: false, cat: 'tools' },
  { id: 'm6', name: 'astrbot_plugin_chatmem', label: '长期记忆', author: 'community', desc: '跨会话记忆与召回', installs: '2.0k', installed: false, cat: 'ai' },
  { id: 'm7', name: 'astrbot_plugin_arknights', label: '方舟查询', author: 'community', desc: '干员/关卡数据查询', installs: '3.1k', installed: false, cat: 'game' },
  { id: 'm8', name: 'astrbot_plugin_media', label: '媒体下载', author: 'community', desc: '视频/音频解析下载', installs: '1.8k', installed: false, cat: 'media' }
];

state.marketCats = [
  { id: 'all', name: '全部' },
  { id: 'tools', name: '实用工具' },
  { id: 'ai', name: 'AI 对话' },
  { id: 'fun', name: '娱乐' },
  { id: 'game', name: '游戏' },
  { id: 'media', name: '媒体' },
  { id: 'productivity', name: '效率' },
  { id: 'integration', name: '外部集成' }
];

state.pluginSources = [
  { id: 'src0', name: 'AstrBot 官方', url: 'https://plugins.astrbot.app/market.json', official: true },
  { id: 'src1', name: '社区镜像 · Endfield', url: 'https://mirror.endfield.dev/astrbot/market.json', official: false }
];

state.commands = [
  { id: 'cmd1', name: 'astrbook', kind: 'group', count: 5, plugin: 'astrbot_plugin_astrbook', enabled: false, perm: '所有人', desc: 'AstrBook 论坛适配器控制指令' },
  { id: 'cmd2', name: 'astrna', kind: 'group', count: 3, plugin: 'AstrNa', enabled: true, perm: '所有人', desc: '' },
  { id: 'cmd3', name: 'astrna issue', kind: 'group', count: 7, plugin: 'AstrNa', enabled: true, perm: '所有人', desc: '' },
  { id: 'cmd4', name: 'astrna_issue_analyze', kind: 'cmd', plugin: 'AstrNa', enabled: true, perm: '所有人', desc: '调用源码辅助分析流程。' },
  { id: 'cmd5', name: 'astrna_issue_cancel', kind: 'cmd', plugin: 'AstrNa', enabled: true, perm: '所有人', desc: '丢弃 AstrNa Issue 草稿。' },
  { id: 'cmd6', name: 'help', kind: 'cmd', plugin: 'astrbot', enabled: true, perm: '所有人', desc: '显示帮助。' }
];

state.tools = [
  { id: 'tl1', name: 'web_search', kind: 'func', plugin: 'astrbot_plugin_websearch', enabled: true, perm: '所有人', desc: '联网搜索，返回摘要与链接。' },
  { id: 'tl2', name: 'knowledge_base.retrieve', kind: 'func', plugin: 'astrbot', enabled: true, perm: '管理员', desc: '从知识库召回片段。' },
  { id: 'tl3', name: 'filesystem.read', kind: 'func', plugin: 'mcp:filesystem', enabled: false, perm: '管理员', desc: '读取工作区文件。' }
];

state.agents = [
  { id: 'ag1', name: '终端', model: 'gpt-4o-mini', persona: '终端', tools: 6, isDefault: true },
  { id: 'ag2', name: '深度分析', model: 'deepseek-chat', persona: '无个性', tools: 9, isDefault: false },
  { id: 'ag3', name: '群聊值班', model: 'moonshot-v1-8k', persona: '明日方舟助手', tools: 4, isDefault: false }
];

state.t2i = [
  {
    id: 't2i1', name: '默认模板', active: true, updated: '2026-12-01', kind: 'HTML',
    content: `<!doctype html>
<html lang="zh-CN">
<head>
  <meta charset="utf-8">
  <style>
    body { font-family: system-ui, sans-serif; padding: 28px; background: #fbfbf9; color: #16171a; }
    h1 { font-size: 22px; margin: 0 0 8px; }
    p { font-size: 14px; line-height: 1.7; white-space: pre-wrap; }
  </style>
</head>
<body>
  <h1>{title}</h1>
  <p>{content}</p>
</body>
</html>`
  },
  {
    id: 't2i2', name: '终末地 · 版本公告', active: false, updated: '2026-11-20', kind: 'HTML',
    content: `<!doctype html>
<html lang="zh-CN">
<head>
  <meta charset="utf-8">
  <style>
    body { margin: 0; background: #131315; color: #ecece9; font-family: system-ui, sans-serif; padding: 32px; }
    .tag { color: #fffa00; font: 11px/1 monospace; letter-spacing: .14em; }
    h1 { font-size: 26px; margin: 10px 0 12px; }
    li { line-height: 1.8; }
  </style>
</head>
<body>
  <div class="tag">ENDFIELD / UPDATE</div>
  <h1>{version}</h1>
  <ul>{changes}</ul>
</body>
</html>`
  },
  {
    id: 't2i3', name: '纯文本卡片', active: false, updated: '2026-11-08', kind: 'Markdown',
    content: `# {title}

{content}`
  }
];

state.history = [
  { id: 'h1', title: '4.31.0 更新公告怎么写', platform: 'QQ · 终端群', time: '12-06 14:03', messages: 18 },
  { id: 'h2', title: '向量模型对比与选型', platform: '飞书 · 值班群', time: '12-05 21:40', messages: 42 },
  { id: 'h3', title: '插件依赖装不上', platform: 'Telegram · 私聊', time: '12-05 09:12', messages: 7 },
  { id: 'h4', title: '群管指令权限排查', platform: 'QQ · 终端群', time: '12-04 18:22', messages: 23 }
];

state.providerSources = [
  { id: 'ps1', name: '星见雅', base: 'https://new.xinjianya.top/v1', type: 'chat', models: 4 },
  { id: 'ps3', name: 'openai91', base: 'https://91vip.futureppo.top/v1', type: 'chat', models: 5 },
  { id: 'ps4', name: 'deepseek', base: 'https://api.deepseek.com/v1', type: 'chat', models: 3 },
  { id: 'ps5', name: 'moonshot', base: 'https://api.moonshot.cn/v1', type: 'chat', models: 4 },
  { id: 'ps6', name: 'openai', base: 'https://api.kirari.fun/v1', type: 'chat', models: 8 },
  { id: 'ps7', name: 'musk', base: 'https://api.muskapi.cc/v1', type: 'chat', models: 2 }
];

state.providers = [
  { id: 'pr1', name: 'deepseek-chat', source: 'deepseek', type: 'chat', enabled: true },
  { id: 'pr2', name: 'gpt-4o-mini', source: 'openai91', type: 'chat', enabled: true },
  { id: 'pr3', name: 'moonshot-v1-8k', source: 'moonshot', type: 'chat', enabled: true },
  { id: 'pr4', name: 'whisper-1', source: 'openai', type: 'asr', enabled: true },
  { id: 'pr5', name: 'tts-1', source: 'openai', type: 'tts', enabled: false },
  { id: 'pr8', name: 'judge-mini', source: 'deepseek', type: 'judge', enabled: false }
];

state.modelCatalog = {
  chat: ['deepseek-chat', 'deepseek-reasoner', 'gpt-4o', 'gpt-4o-mini', 'moonshot-v1-8k', 'moonshot-v1-32k', 'qwen-max', 'gemini-2.0-flash'],
  embedding: ['text-embedding-3-small', 'text-embedding-3-large', 'bge-m3'],
  rerank: ['rerank-m3', 'bge-reranker-v2'],
  asr: ['whisper-1', 'sensevoice-small'],
  tts: ['tts-1', 'tts-1-hd'],
  judge: ['judge-mini', 'gpt-4o-mini']
};

state.changelogs = {
  '4.31.0': {
    date: '2026-12-05',
    sections: [
      ['修复', ['provider 概率取整导致的采样偏差', '插件依赖按顺序安装时的竞态']],
      ['新增', ['dashboard 增加 embedding / rerank 选择器', 'OpenAPI 增加 T2I 模板管理接口']],
      ['变更', ['/stats 的 cpu_percent 改为按 CPU 数归一化']]
    ]
  },
  '4.30.3': { date: '2026-11-28', sections: [['修复', ['WebChat 断线重连后消息重复']], ['变更', ['默认日志级别调整为 INFO']]] },
  '4.30.2': { date: '2026-11-21', sections: [['修复', ['插件依赖安装顺序', '备份恢复后配置缓存未刷新']]] },
  '1.0.0': { date: '2026-11-28', sections: [['说明', ['与 core 4.30.3 匹配的首个稳定 dashboard 版本']]] }
};

state.mcp = [
  { id: 'mc1', name: 'filesystem', transport: 'stdio', tools: 6, enabled: true, command: 'npx -y @modelcontextprotocol/server-filesystem', args: '/data' },
  { id: 'mc2', name: 'github', transport: 'http', tools: 12, enabled: true, url: 'https://mcp.example.com/github' },
  { id: 'mc3', name: 'browser', transport: 'sse', tools: 4, enabled: false, url: 'https://mcp.example.com/sse' }
];

state.skills = [
  { id: 'sk1', name: 'web-research', desc: '联网检索 + 摘要', enabled: true },
  { id: 'sk2', name: 'doc-writer', desc: '长文写作与改写', enabled: true },
  { id: 'sk3', name: 'data-analyst', desc: '表格读取与分析', enabled: false }
];

state.chat = {
  activeId: 's42',
  streaming: false,
  timer: null,
  attachment: null,
  attachTimer: null,
  reply: null,
  configId: 'c1',
  sessions: [
    {
      id: 's42', code: '#42', name: '前端调试', ctx: 38,
      messages: [
        { role: 'ai', text: '已连接 WF-01，当前模型 gpt-4o-mini。要我从最近的日志里找点什么吗？', time: '14:02' },
        { role: 'user', text: '把 4.31.0 的变更写成一段群公告，别太长。', time: '14:03' },
        { role: 'ai', text: '【更新公告】AstrBot 4.31.0 已上线：\n· provider 概率取整修复\n· dashboard 支持 embedding / rerank 选择器\n· 插件依赖安装顺序修复\n\n预计 2 分钟完成，期间机器人会短暂离线。', time: '14:03',
          reasoning: '用户要一段群公告。先确认 4.31.0 的变更条目，再压缩成三条，控制长度，不要把 changelog 原样贴出去。',
          thinkMs: 2400,
          tools: [{ name: 'knowledge_base.retrieve', arg: 'query="4.31.0 变更"', status: 'success', ms: 820, result: '3 chunks · top 0.82' }] }
      ]
    },
    {
      id: 's41', code: '#41', name: '群公告草稿', ctx: 12,
      messages: [
        { role: 'user', text: '写一条周五活动的公告。', time: '昨天' },
        { role: 'ai', text: '【周五活动】20:00 开始，主题是「基建排班」。报名直接在群里扣 1，截止周四 22:00。', time: '昨天' }
      ]
    }
  ]
};

state.chatConfigs = [
  { id: 'c1', model: 'gpt-4o-mini', persona: '终端' },
  { id: 'c2', model: 'moonshot-v1-8k', persona: '明日方舟助手' },
  { id: 'c3', model: 'deepseek-chat', persona: '无个性' }
];

const REPLIES = [  '收到。已按当前上下文处理，需要我把结果同步到接入的平台吗？',
  '已执行。4.31.0 的变更我整理成三条要点，回复「展开」看详情。',
  '好的。这个请求走默认 provider，要换模型可以在接入页调整。'
];

const IM_TARGETS = [
  { id: 'qq', name: 'QQ 群 · 终端', type: 'AIOCQHTTP' },
  { id: 'lark', name: '飞书 · 值班群', type: 'LARK' },
  { id: 'tg', name: 'Telegram · 私聊', type: 'TELEGRAM' }
];

state.pluginDocs = {
  p1: {
    readme: `# 终末地资料库\n\n把终末地的版本变化推送到群里，并维护订阅列表。\n\n## 功能\n- 监听版本接口，变化时生成公告\n- 支持 **QQ / 飞书 / Telegram** 三个目标\n- 公告模板可配置\n\n## 用法\n在插件配置里填检查间隔和推送目标。\n\n\`\`\`text\n/终末地 订阅\n/终末地 状态\n\`\`\``,
    changelog: `## 2.1.0\n- 修复版本比较把预发布当成旧版的问题\n- 新增飞书值班群目标\n\n## 2.0.0\n- 重写订阅存储，支持多实例\n- 公告模板支持 {version} 占位符`
  },
  p2: {
    readme: `# 帮助图\n\n把帮助菜单渲染成图片，避免长文本刷屏。\n\n## 配置\n- 主题：亮色 / 暗色\n- 宽度：720 / 1080`,
    changelog: `## 1.5.0\n- 支持暗色主题\n- 修复字体缺失时崩溃\n\n## 1.4.2\n- 兼容 AstrBot 4.30`
  },
  p5: {
    readme: `# 定时任务\n\n按 cron 触发 Agent 会话。\n\n## 字段\n- \`cron_expression\`\n- \`timezone\`\n- \`session\`\n- \`persona_id\` / \`provider_id\``,
    changelog: `## 2.1.0\n- 新增 run_once / run_at\n- 修复时区偏移\n\n## 2.0.3\n- 支持失败通知`
  }
};

state.providerTemplates = [
  { id: 'openai', name: 'OpenAI Compatible', base: 'https://api.openai.com/v1', type: 'chat', desc: '兼容 /v1/chat/completions', recommended: true },
  { id: 'deepseek', name: 'DeepSeek', base: 'https://api.deepseek.com/v1', type: 'chat', desc: '官方 API', recommended: true },
  { id: 'gemini', name: 'Gemini Compatible', base: 'https://generativelanguage.googleapis.com/v1beta/openai', type: 'chat', desc: 'OpenAI 兼容端点', recommended: true },
  { id: 'anthropic', name: 'Anthropic Compatible', base: 'https://api.anthropic.com/v1', type: 'chat', desc: 'Claude 系列' },
  { id: 'kimi', name: 'Kimi', base: 'https://api.moonshot.cn/v1', type: 'chat', desc: 'Moonshot / Kimi' },
  { id: 'zhipu', name: 'Zhipu', base: 'https://open.bigmodel.cn/api/paas/v4', type: 'chat', desc: '智谱 GLM' },
  { id: 'minimax', name: 'MiniMax', base: 'https://api.minimax.chat/v1', type: 'chat', desc: 'MiniMax 系列' },
  { id: 'xai', name: 'xAI', base: 'https://api.x.ai/v1', type: 'chat', desc: 'Grok' },
  { id: 'openrouter', name: 'OpenRouter', base: 'https://openrouter.ai/api/v1', type: 'chat', desc: '聚合路由' },
  { id: 'groq', name: 'Groq', base: 'https://api.groq.com/openai/v1', type: 'chat', desc: '低延迟推理' },
  { id: 'ollama', name: 'Ollama', base: 'http://127.0.0.1:11434/v1', type: 'chat', desc: '本地模型' },
  { id: 'lmstudio', name: 'LM Studio', base: 'http://127.0.0.1:1234/v1', type: 'chat', desc: '本地模型' },
  { id: 'whisper', name: 'OpenAI Whisper', base: 'https://api.openai.com/v1', type: 'asr', desc: '语音转文字' },
  { id: 'tts', name: 'OpenAI TTS', base: 'https://api.openai.com/v1', type: 'tts', desc: '文字转语音' },
  { id: 'embedding', name: 'Embedding', base: 'https://api.openai.com/v1', type: 'embedding', desc: '向量化' }
];

