/* AstrBot 前线控制 — interactive prototype
   Mock data mirrors the AstrBot OpenAPI v1 shapes we will bind against:
   /api/v1/auth/login · /api/v1/bots · /api/v1/bot-types · /api/v1/updates/* · /api/v1/stats
*/

const escapeHTML = (str) => String(str).replace(/[&<>"]/g, (c) => (
  { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' }[c]
));

const logSeed = [  ['INFO', 'core.boot', 'AstrBot 4.30.3 启动完成，加载 14 个插件'],
  ['INFO', 'adapter.aiocqhttp', '反向 WebSocket 已连接 ws://0.0.0.0:6199'],
  ['INFO', 'provider.openai', '默认模型 gpt-4o-mini · 余额检查通过'],
  ['WARN', 'plugin.endfield_kb', '版本变化 1.6.4 → 1.7.2，无订阅会话'],
  ['INFO', 'adapter.lark', '飞书应用凭据校验通过'],
  ['INFO', 'session.engine', '会话 42 个，上下文窗口占用 38%'],
  ['ERR', 'adapter.discord', 'token 校验失败：401 Unauthorized'],
  ['INFO', 'updates', '远端 release 检查完成，发现 1 个新版本']
];

/* ---------- helpers ---------- */

const $ = (sel, root = document) => root.querySelector(sel);
const $$ = (sel, root = document) => [...root.querySelectorAll(sel)];

const pad2 = (n) => String(n).padStart(2, '0');
const nowHM = () => {
  const d = new Date();
  return `${pad2(d.getHours())}:${pad2(d.getMinutes())}`;
};

function fmtUptime(ms) {
  if (!ms || ms < 0) return '--:--:--';
  const s = Math.floor(ms / 1000);
  return `${pad2(Math.floor(s / 3600))}:${pad2(Math.floor(s / 60) % 60)}:${pad2(s % 60)}`;
}

function vnum(v) {
  return String(v).split('-')[0].split('.').map((n) => parseInt(n, 10) || 0);
}
function vgt(a, b) {
  const x = vnum(a), y = vnum(b);
  for (let i = 0; i < 3; i++) {
    if ((x[i] || 0) !== (y[i] || 0)) return (x[i] || 0) > (y[i] || 0);
  }
  return false;
}

const active = () => state.profiles.find((p) => p.id === state.activeId) || state.profiles[0];
const canAdmin = () => active().auth?.admin === true;

function lockedBlock(title, detail) {
  return `<div class="locked__chip">ADMIN REQUIRED</div>
    <p class="locked__title">${title}</p>
    <p class="locked__detail">${detail}</p>
    <button class="btn btn--primary" data-act="unlock-admin">建立管理员会话</button>`;
}

function toast(msg) {
  const el = $('#toast');
  el.textContent = msg;
  el.hidden = false;
  requestAnimationFrame(() => el.classList.add('is-on'));
  clearTimeout(toast._t);
  toast._t = setTimeout(() => {
    el.classList.remove('is-on');
    setTimeout(() => { el.hidden = true; }, 220);
  }, 2400);
}

/* ---------- render: shell ---------- */

function renderChip() {
  const p = active();
  $('#chipCode').textContent = p.code;
  $('#chipMeta').textContent = p.online ? `${p.name} · ${p.latency}ms` : `${p.name} · 离线`;
  const led = $('#chipLed');
  led.className = 'led ' + (p.online ? 'led--on' : 'led--off');
}

function renderLinks() {
  const online = state.profiles.filter((p) => p.online).length;
  const upd = state.profiles.filter((p) => vgt(p.latest, p.core)).length;
  $('#statOnline').textContent = pad2(online);
  $('#statUpdate').textContent = pad2(upd);
  $('#statTotal').textContent = pad2(state.profiles.length);

  $('#connList').innerHTML = state.profiles.map((p, i) => {
    const isActive = p.id === state.activeId;
    const hasUpd = vgt(p.latest, p.core);
    const statusTxt = p.online ? '在线' : (p.note || '离线');
    return `
      <li class="conn-row">
        <div class="conn ${isActive ? 'is-active' : ''}">
          <button class="conn__select" data-conn="${p.id}"
                  aria-pressed="${isActive}" aria-label="${p.code} ${p.name}，${statusTxt}">
            <span class="conn__idx">${pad2(i + 1)}</span>
            <span class="conn__main">
              <span class="conn__name">${p.code} · ${p.name}
                ${isActive ? '<span class="tag tag--signal">ACTIVE</span>' : ''}
                ${hasUpd ? '<span class="tag tag--ghost">↑1</span>' : ''}
              </span>
              <span class="conn__host">${p.host}:${p.port}</span>
            </span>
          </button>
          <span class="conn__side">
            <span class="conn__status ${p.online ? '' : 'conn__status--off'}">
              <span class="led ${p.online ? 'led--on' : 'led--off'}" aria-hidden="true"></span>${statusTxt}
            </span>
            <span class="conn__ver">${p.auth?.admin ? `v${p.core} · ADMIN` : 'KEY ONLY'}</span>
          </span>
          <button class="conn__edit" data-conn-edit="${p.id}" aria-label="编辑 ${p.name}">${icon('edit', 'i--sm')}</button>
        </div>
      </li>`;
  }).join('');
}

function renderDeck() {
  const p = active();
  const admin = canAdmin();
  $('#deckCode').textContent = p.code;
  $('#deckHost').textContent = `${p.host}:${p.port}`;
  $('#uptime').textContent = admin && p.online ? fmtUptime(Date.now() - p.startedAt) : '—';
  $('#sessionLine').textContent = admin
    ? (p.online ? `SESSIONS ${p.sessions} · MESSAGES ${p.messages.toLocaleString('en-US')}` : '连接不可用 · 无法读取指标')
    : 'API KEY 模式 · 仅适配器与插件可见';
  $('#deckAdminNote').hidden = admin;

  const onAdapters = p.adapters.filter((a) => a.enabled).length;
  const cells = [
    ['适配器', `${onAdapters}/${p.adapters.length}`, 'ADAPTERS'],
    ['插件', String(p.plugins), 'PLUGINS'],
    ['模型', String(p.providers), 'PROVIDERS'],
    ['知识库', admin ? String(p.kb) : '—', 'KB']
  ];
  $('#instruments').innerHTML = cells.map(([label, value, code]) => `
    <li class="inst">
      <b>${p.online ? value : '—'}</b>
      <span>${label}</span><i>${code}</i>
    </li>`).join('');

  const lat = state.latency[p.id] || [];
  const n = lat.length;
  if (n > 1) {
    const lo = Math.max(0, Math.min(...lat) - 6);
    const hi = Math.max(...lat) + 6;
    const span = Math.max(1, hi - lo);
    const pts = lat.map((v, i) => [ (i / (n - 1)) * 100, 40 - ((v - lo) / span) * 34 ]);
    const line = pts.map(([x, y], i) => `${i ? 'L' : 'M'}${x.toFixed(2)} ${y.toFixed(2)}`).join(' ');
    const area = `${line} L100 40 L0 40 Z`;
    const cur = lat[n - 1];
    const curY = 40 - ((cur - lo) / span) * 34;
    $('#latBars').innerHTML = `
      <svg viewBox="0 0 100 40" preserveAspectRatio="none" aria-hidden="true">
        <path class="spark__area" d="${area}"/>
        <path class="spark__line" d="${line}"/>
      </svg>
      <span class="spark__dot" style="bottom:${((40 - curY) / 40 * 100).toFixed(1)}%"></span>`;
    $('#latBars').setAttribute('aria-label', `最近 ${n} 次延迟：${lat.join('、')} 毫秒`);
  } else {
    $('#latBars').innerHTML = '<span class="foot-note">等待探活…</span>';
  }
  $('#latNow').textContent = p.online ? `${lat[lat.length - 1] ?? p.latency} ms` : '—';
  const calib = $('#calibTxt');
  if (calib) calib.textContent = p.online ? String(lat[lat.length - 1] ?? p.latency) : '--';
}

function renderAdapters() {
  const p = active();
  const run = p.adapters.filter((a) => a.enabled && a.status === 'online').length;
  const err = p.adapters.filter((a) => a.enabled && a.status === 'error').length;
  $('#adRun').textContent = pad2(run);
  $('#adErr').textContent = pad2(err);
  $('#adOff').textContent = pad2(p.adapters.length - run - err);

  const statusText = { online: '运行中', off: '已停用', error: '异常' };
  $('#adapterList').innerHTML = p.adapters.map((a) => `
    <li class="adapter">
      <div class="adapter__top">
        <span class="adapter__type">${a.type.toUpperCase()}</span>
        <span class="adapter__name">${a.name}</span>
      </div>
      <div class="adapter__side">
        <button class="brow__act" data-adapter-edit="${a.id}" aria-label="${a.name} 编辑">${icon('edit', 'i--sm')}</button>
        <button class="statebtn" role="switch" aria-checked="${a.enabled}"
                aria-label="${a.name} 启用开关" data-adapter="${a.id}"></button>
      </div>
      <div class="adapter__meta">
        <span class="led ${a.enabled && a.status === 'online' ? 'led--on' : a.status === 'error' ? 'led--warn' : 'led--off'}" aria-hidden="true"></span>
        <span>${a.enabled ? statusText[a.status] || '未知' : '已停用'}</span>
        <span class="sep">/</span>
        <span>${a.detail || a.type.toUpperCase()}</span>
      </div>
    </li>`).join('') || '<li class="foot-note">尚未接入适配器。</li>';
}

function renderUpdates() {
  const admin = canAdmin();
  const view = document.querySelector('[data-view="updates"]');
  const locked = $('#updatesLocked');
  view.classList.toggle('is-locked', !admin);
  locked.hidden = admin;
  if (!admin) {
    locked.innerHTML = lockedBlock('更新需要管理员会话', 'core / dashboard 更新走 system scope，开发者 API Key 无法调用。');
    return;
  }
  const p = active();
  $('#verNow').textContent = p.core;
  $('#verLatest').textContent = p.online ? p.latest : '—';
  $('#verNote').textContent = `dashboard ${p.dashboard} · ${vgt(p.latest, p.core) ? '有可用更新' : '已是最新'}`;

  const list = state.releases[state.channel] || [];
  const base = state.channel === 'core' ? p.core : p.dashboard;
  const newer = list.filter((r) => vgt(r.v, base));
  if (state.channel === 'core' && (!state.pickedRelease || !newer.some((r) => r.v === state.pickedRelease))) {
    state.pickedRelease = newer[0]?.v || null;
  }

  $('#releaseList').innerHTML = list.map((r) => {
    const installed = r.v === base;
    const isLatest = r.v === p.latest && state.channel === 'core';
    const selectable = state.channel === 'core' && vgt(r.v, p.core);
    const pick = selectable && r.v === state.pickedRelease;
    return `
      <li>
        <button class="release ${pick ? 'is-pick' : ''}" data-release="${r.v}" ${selectable ? '' : 'disabled'} aria-pressed="${pick}">
          <span class="release__v">${r.v} ${installed ? '<span class="tag tag--ghost">已安装</span>' : ''}${isLatest ? '<span class="tag tag--ghost">最新</span>' : ''}</span>
          <span class="release__meta">${r.date} · ${r.size}</span>
          ${selectable ? '<span class="release__pick" aria-hidden="true"></span>' : ''}
          <span class="release__notes">${r.notes}</span>
        </button>
        <button class="linkbtn release__log" data-changelog="${r.v}">更新日志</button>
      </li>`;
  }).join('');

  const hasUpdate = state.channel === 'core' && newer.length > 0;
  const btn = $('#applyBtn');
  if (btn) {
    btn.hidden = state.channel !== 'core';
    btn.disabled = !hasUpdate;
    btn.textContent = hasUpdate ? `更新到 v${state.pickedRelease}` : '已是最新';
  }
}

function confirmUpdate() {
  const v = state.pickedRelease;
  if (!v) return;
  openSheet({
    kicker: 'CONFIRM / UPDATE',
    title: `更新到 v${v}`,
    body: '<p class="hint">会下载并替换 core、重启服务；期间机器人离线。失败会自动回滚到上一版本。</p>',
    foot: `<button class="btn btn--ghost" data-act="close-sheet">取消</button>
      <button class="btn btn--primary" data-act="confirm-update">确认更新</button>`
  });
}

function renderEvents() {
  const items = [];
  state.profiles.forEach((p) => {
    if (p.note === '凭据失效') {
      items.push({ code: p.code, text: '凭据失效，需要重新登录', warn: true, time: '12:41' });
    } else if (vgt(p.latest, p.core)) {
      items.push({ code: p.code, text: `有新版本 ${p.core} → ${p.latest}`, time: '12:38' });
    }
  });
  $('#eventList').innerHTML = items.slice(0, 4).map((e) => `
    <li>
      <span class="ev-code">${e.code}</span>
      <span class="ev-text ${e.warn ? 'ev-text--warn' : ''}">${e.text}</span>
      <span class="ev-time">${e.time}</span>
    </li>`).join('');
}

function pluginHasUpdate(p) {
  return !!p.latest && vgt(p.latest, p.ver);
}

function renderPlugins() {
  const upd = state.plugins.filter(pluginHasUpdate).length;
  const count = $('#pluginUpdateCount');
  if (count) count.textContent = String(upd);
  $('#pluginList').innerHTML = state.plugins.map((p) => `
    <li class="plugin">
      <button class="plugin__main" data-plugin-open="${p.id}" aria-label="打开 ${p.label} 详情">
        <span class="plugin__name">
          <span>${p.name}</span>
          <span class="plugin__ver">v${p.ver}</span>
          ${pluginHasUpdate(p) ? '<span class="plugin__new">可更新</span>' : ''}
          ${p.failed ? '<span class="plugin__new">加载失败</span>' : (!p.on ? '<span class="tag tag--ghost">已停用</span>' : '')}
        </span>
        <span class="plugin__meta">${p.failed ? escapeHTML(p.error || '加载失败') : p.desc}${p.views ? ' · 有插件页面' : ''}</span>
      </button>
      <button class="statebtn" role="switch" aria-checked="${p.on}" aria-label="${p.label} 启用开关" data-plugin="${p.id}"></button>
    </li>`).join('');
}

function updatePlugin(id, reinstall) {
  const p = state.plugins.find((x) => x.id === id);
  if (!p) return;
  closeSheet();
  toast(reinstall ? `正在从 ${p.source} 重装 ${p.label}…` : `正在从 ${p.source} 更新 ${p.label}…`);
  setTimeout(() => {
    if (p.latest) p.ver = p.latest;
    delete p.latest;
    renderPlugins();
  renderPluginDoc();
    renderHub();
    toast(reinstall ? `${p.label} 已重装` : `${p.label} 已更新`);
  }, 1100);
}

function updateAllPlugins() {
  const list = state.plugins.filter(pluginHasUpdate);
  if (!list.length) { toast('没有可更新的插件'); return; }
  toast(`正在更新 ${list.length} 个插件…`);
  setTimeout(() => {
    list.forEach((p) => { p.ver = p.latest; delete p.latest; });
    renderPlugins();
    renderHub();
    toast(`已更新 ${list.length} 个插件`);
  }, 1400);
}

function renderKbs() {
  const admin = canAdmin();
  const view = document.querySelector('[data-view="kb"]');
  view.classList.toggle('is-locked', !admin);
  $('#kbLocked').hidden = admin;
  if (!admin) {
    $('#kbLocked').innerHTML = lockedBlock('知识库需要管理员会话', 'kb scope 不开放给开发者 API Key。');
    return;
  }
  $('#kbList').innerHTML = state.kbs.map((k) => `
    <li>
      <button class="kb" data-kb="${k.id}">
        <span class="kb__name">${k.name}</span>
        <span class="kb__meta">${k.docs} 文档 · ${k.chunks.toLocaleString('en-US')} 块</span>
        <span class="kb__time">${k.updated}</span>
      </button>
    </li>`).join('');
}

function activeSession() {
  return state.chat.sessions.find((s) => s.id === state.chat.activeId) || state.chat.sessions[0];
}

const TOOL_STATUS = { pending: '排队', running: '运行中', success: '完成', error: '失败', stopped: '已停止' };

const IMG_URI = `data:image/svg+xml;utf8,${encodeURIComponent(
  '<svg xmlns="http://www.w3.org/2000/svg" width="640" height="400"><defs><linearGradient id="g" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#242428"/><stop offset="1" stop-color="#3c3c42"/></linearGradient></defs><rect width="640" height="400" fill="url(#g)"/><circle cx="498" cy="104" r="42" fill="#fffa00"/><path d="M0 322 176 214l118 68 142-108 204 158v68H0z" fill="#131315"/><path d="M0 360 220 300l160 60 260-46v86H0z" fill="#0b0b0d"/></svg>'
)}`;

const isImage = (name) => /\.(png|jpe?g|webp|gif)$/i.test(name || '');

const ICONS = {
  adapters: 'M9 3v5M15 3v5M6 8h12v4a6 6 0 0 1-12 0V8ZM12 18v3',
  providers: 'M4 7h16v10H4zM8 7V5h8v2M9 12h6',
  plugins: 'M9 4h6v4h4v6h-4v6H9v-6H5V8h4z',
  behavior: 'M4 7h8l2-2 2 2h4M4 12h16M4 17h8l2 2 2-2h4',
  mcp: 'M4 5h16v5H4zM4 14h16v5H4zM7 7.5h.01M7 16.5h.01',
  skills: 'M12 3l2 5 5 .8-3.6 3.6.9 5.1L12 15l-4.3 2.5.9-5.1L5 8.8 10 8z',
  t2i: 'M4 5h16v14H4zM4 15l5-5 4 4 3-3 4 4M15 9h.01',
  personas: 'M12 4a3.5 3.5 0 1 0 0 7 3.5 3.5 0 0 0 0-7ZM5 20a7 7 0 0 1 14 0',
  kb: 'M5 5c0-1 3-2 7-2s7 1 7 2v14c0 1-3 2-7 2s-7-1-7-2zM5 5v14M12 7v10',
  files: 'M6 3h8l4 4v14H6zM14 3v5h5',
  tasks: 'M12 7v5l3 2M12 3a9 9 0 1 0 9 9',
  updates: 'M12 4v9m0 0 3.5-3.5M12 13 8.5 9.5M5 17h14v3H5z',
  backups: 'M4 7c0-1 3.6-2 8-2s8 1 8 2v10c0 1-3.6 2-8 2s-8-1-8-2zM4 7v10M12 9v6M9 12h6',
  logs: 'M5 4h14v16H5zM8 8h8M8 12h8M8 16h5',
  history: 'M12 7v5l3 2M4 5v5h5M20 12a8 8 0 1 1-3-6.2',
  pause: 'M9 5v14M15 5v14',
  play: 'M8 5l11 7-11 7z',
  edit: 'M4 20h4l10-10-4-4L4 16zM14 6l4 4',
  info: 'M12 11v6M12 7h.01M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18Z'
};

function icon(name, cls = '') {
  const d = ICONS[name] || ICONS.info;
  return `<svg class="i ${cls}" viewBox="0 0 24 24" aria-hidden="true"><path d="${d}"/></svg>`;
}

function msgBlocks(m, mi) {
  if (!m.reasoning && !(m.tools && m.tools.length)) return '';
  const thinkMeta = m.stage === 'think' && state.chat.streaming
    ? '思考中…'
    : (m.thinkMs ? `${(m.thinkMs / 1000).toFixed(1)}s` : '');
  const think = m.reasoning
    ? `<div class="msg__block ${m.thinkOpen ? 'is-open' : ''}">
        <button class="block__head" data-think="${mi}" aria-expanded="${!!m.thinkOpen}">
          <span class="block__chev" aria-hidden="true">›</span>
          <span class="block__title">思考</span>
          <span class="block__meta">${thinkMeta}</span>
        </button>
        <div class="block__body" ${m.thinkOpen ? '' : 'hidden'}>${escapeHTML(m.reasoning)}</div>
      </div>`
    : '';
  const tools = (m.tools || []).map((t, ti) => {
    const stat = TOOL_STATUS[t.status] || t.status;
    const ms = t.ms ? ` · ${(t.ms / 1000).toFixed(1)}s` : '';
    return `<div class="msg__block msg__block--tool ${t.open ? 'is-open' : ''}">
      <button class="block__head" data-tool="${mi}:${ti}" aria-expanded="${!!t.open}">
        <span class="block__chev" aria-hidden="true">›</span>
        <span class="block__title">${t.name}</span>
        <span class="block__meta">${stat}${ms}</span>
      </button>
      <div class="block__body" ${t.open ? '' : 'hidden'}>
        <div class="tool-line"><b>arg</b> ${escapeHTML(t.arg || '')}</div>
        ${t.result ? `<div class="tool-line"><b>result</b> ${escapeHTML(t.result)}</div>` : ''}
      </div>
    </div>`;
  }).join('');
  return think + tools;
}

const TYPE_LABEL = {
  chat: '对话', asr: '语音转文字', tts: '文字转语音', judge: '判断',
  embedding: '嵌入', rerank: '重排序', stdio: 'stdio', http: 'HTTP', sse: 'SSE'
};

function sourceModels(s) {
  return state.providers.filter((p) => p.source === s.name);
}

function renderProviders() {
  $('#sourceList').innerHTML = state.providerSources.map((s) => {
    const n = sourceModels(s).length;
    return `
    <li>
      <button class="source" data-source="${s.id}">
        <span class="source__main">
          <span class="source__name">${s.name}</span>
          <span class="source__base">${s.base || '未设置 Base URL'}</span>
        </span>
        <span class="source__side">
          <span class="tag tag--ghost">${TYPE_LABEL[s.type] || s.type}</span>
          <span>${n} 模型</span>
          <span class="hubrow__chev" aria-hidden="true">›</span>
        </span>
      </button>
    </li>`;
  }).join('');

  $('#agentList').innerHTML = state.agents.map((a) => `
    <li class="brow">
      <span class="brow__main">
        <span class="brow__name">${a.name}${a.isDefault ? ' <span class="tag tag--ghost">默认</span>' : ''}</span>
        <span class="brow__meta">${a.model} · ${a.persona} · ${a.tools} tools</span>
      </span>
      <span class="brow__side">
        <button class="brow__act" data-agent-edit="${a.id}" aria-label="${a.name} 编辑">${icon('edit', 'i--sm')}</button>
      </span>
    </li>`).join('');

  $('#t2iList').innerHTML = state.t2i.map((t) => `
    <li class="brow">
      <button class="brow__main" data-t2i-open="${t.id}" style="text-align:left">
        <span class="brow__name">${t.name}${t.active ? ' <span class="tag tag--signal">ACTIVE</span>' : ''}</span>
        <span class="brow__meta">${t.kind} · ${t.updated}</span>
      </button>
      <span class="brow__side">
        <button class="brow__act" data-t2i-open="${t.id}" aria-label="编辑 ${t.name}">${icon('edit', 'i--sm')}</button>
      </span>
    </li>`).join('');
}

function renderProviderDetail() {
  const s = state.providerSources.find((x) => x.id === state.providerId) || state.providerSources[0];
  if (!s) return;
  state.providerId = s.id;
  $('#providerKicker').textContent = `PROVIDER / ${TYPE_LABEL[s.type] || s.type}`;
  $('#h-provider').textContent = s.name;
  $('#pvdName').value = s.name;
  $('#pvdBase').value = s.base || '';
  $('#pvdKey').value = '';
  $('#pvdType').value = s.type;
  const models = sourceModels(s);
  $('#providerModels').innerHTML = models.map((p) => `
    <li class="prov">
      <span class="prov__main">
        <span class="prov__name">${p.name}</span>
        <span class="prov__meta">${TYPE_LABEL[p.type] || p.type}</span>
      </span>
      <span class="brow__side">
        <button class="brow__act" data-model-test="${p.id}" aria-label="${p.name} 测试">${icon('play', 'i--sm')}</button>
        <button class="brow__act" data-model-edit="${p.id}" aria-label="${p.name} 编辑">${icon('edit', 'i--sm')}</button>
        <button class="statebtn" role="switch" aria-checked="${p.enabled}" aria-label="${p.name} 启用" data-model-toggle="${p.id}"></button>
      </span>
    </li>`).join('') || '<li class="brow"><span class="brow__meta">还没有模型，点右上角“拉取模型”。</span></li>';
}

function openProvider(id) {
  state.providerId = id;
  renderProviderDetail();
  switchTab('provider-detail');
}

function pullModels() {
  const s = state.providerSources.find((x) => x.id === state.providerId);
  if (!s) return;
  const btn = document.querySelector('[data-act="provider-pull"]');
  if (btn) { btn.disabled = true; btn.textContent = '拉取中…'; }
  setTimeout(() => {
    const existing = new Set(sourceModels(s).map((p) => p.name));
    const catalog = state.modelCatalog[s.type] || state.modelCatalog.chat;
    const add = catalog.filter((n) => !existing.has(n)).slice(0, 4);
    add.forEach((n) => state.providers.push({ id: `pr${Date.now()}-${n}`, name: n, source: s.name, type: s.type, enabled: true }));
    if (btn) { btn.disabled = false; btn.textContent = '拉取模型'; }
    renderProviderDetail();
    renderProviderSourcesCount();
    renderHub();
    toast(add.length ? `拉取到 ${add.length} 个模型` : '没有新模型');
  }, 900);
}

function renderProviderSourcesCount() {
  const list = document.querySelector('#sourceList');
  if (list) renderProviders();
}

function sheetModel(id) {
  const p = state.providers.find((x) => x.id === id);
  if (!p) return;
  openSheet({
    kicker: 'MODEL',
    title: p.name,
    body: `<label class="field"><span>模型 ID</span><input id="mdName" value="${escapeHTML(p.name)}" autocomplete="off"></label>
      <label class="field"><span>用途</span>
        <select id="mdType">${['chat', 'asr', 'tts', 'judge', 'embedding', 'rerank'].map((t) => `<option value="${t}" ${t === p.type ? 'selected' : ''}>${TYPE_LABEL[t]}</option>`).join('')}</select>
      </label>`,
    foot: `<button class="btn btn--ghost" data-act="close-sheet">取消</button>
      <button class="btn btn--primary" data-act="model-save" data-id="${p.id}">保存</button>`
  });
}

function renderBehavior() {
  const admin = canAdmin();
  const view = document.querySelector('[data-view="behavior"]');
  view.classList.toggle('is-locked', !admin);
  $('#behaviorLocked').hidden = admin;
  if (!admin) {
    $('#behaviorLocked').innerHTML = lockedBlock('管理行为需要管理员会话', 'commands / tools 属于 tool scope，开发者 API Key 不覆盖。');
    return;
  }
  const q = ($('#behaviorQuery')?.value || '').trim().toLowerCase();
  const status = state.behaviorStatus;
  const base = state.behaviorTab === 'tools' ? state.tools : state.commands;
  const rows = base.filter((r) => (!q || `${r.name} ${r.plugin} ${r.desc}`.toLowerCase().includes(q))
    && (status === 'all' || (status === 'on') === r.enabled));
  $('#behaviorList').innerHTML = rows.map((r) => `
    <li class="brow">
      <span class="brow__main">
        <span class="brow__name">${r.name}${r.kind === 'group' ? ` <span class="tag tag--ghost">组 · ${r.count}</span>` : ''}</span>
        <span class="brow__meta">${r.kind === 'func' ? '函数工具' : r.kind === 'group' ? '指令组' : '指令'} · ${r.plugin} · ${r.perm}</span>
      </span>
      <span class="brow__side">
        <span class="tag ${r.enabled ? 'tag--ghost' : ''}">${r.enabled ? '已启用' : '已禁用'}</span>
        <button class="brow__act" data-behavior-toggle="${r.id}" aria-label="${r.enabled ? '停用' : '启用'}">${icon(r.enabled ? 'pause' : 'play', 'i--sm')}</button>
        <button class="brow__act" data-behavior-edit="${r.id}" aria-label="详情">${icon('info', 'i--sm')}</button>
      </span>
    </li>`).join('');
  if (!rows.length) $('#behaviorList').innerHTML = '<li class="brow"><span class="brow__meta">没有匹配项</span></li>';
}

function renderHistory() {
  const q = ($('#historyQuery')?.value || '').trim().toLowerCase();
  const rows = state.history.filter((h) => !q || `${h.title} ${h.platform}`.toLowerCase().includes(q));
  $('#historyList').innerHTML = rows.map((h) => `
    <li class="brow">
      <button class="brow__main" data-history="${h.id}" style="text-align:left">
        <span class="brow__name">${h.title}</span>
        <span class="brow__meta">${h.platform} · ${h.time} · ${h.messages} 条</span>
      </button>
      <span class="brow__side"><span class="hubrow__chev" aria-hidden="true">›</span></span>
    </li>`).join('') || '<li class="brow"><span class="brow__meta">没有匹配项</span></li>';
}

function renderPluginSources() {
  $('#pluginSourceList').innerHTML = state.pluginSources.map((s) => `
    <li><button class="source" data-plugin-source="${s.id}">
      <span class="source__main">
        <span class="source__name">${s.name}${s.official ? ' <span class="tag tag--ghost">官方</span>' : ''}</span>
        <span class="source__base">${s.url}</span>
      </span>
      <span class="source__side">${icon('edit', 'i--sm')}</span>
    </button></li>`).join('');
}

function sheetPluginSource(id) {
  const s = id ? state.pluginSources.find((x) => x.id === id) : null;
  const v = s || { name: '', url: '' };
  openSheet({
    kicker: 'PLUGIN SOURCE',
    title: s ? v.name : '新增插件源',
    body: `<label class="field"><span>名称</span><input id="psName" value="${escapeHTML(v.name)}" autocomplete="off"></label>
      <label class="field"><span>索引 URL</span><input id="psUrl" value="${escapeHTML(v.url)}" placeholder="https://…/market.json" autocomplete="off"></label>`,
    foot: `${s ? `<button class="btn btn--ghost" data-act="plugin-source-delete" data-id="${s.id}">删除</button>` : ''}
      <button class="btn btn--primary" data-act="plugin-source-save" data-id="${s ? s.id : ''}">保存</button>`
  });
}

function sheetAgent(id) {
  const a = id ? state.agents.find((x) => x.id === id) : null;
  const v = a || { name: '', model: 'gpt-4o-mini', persona: '终端' };
  openSheet({
    kicker: 'AGENT CONFIG',
    title: a ? a.name : '新增 Agent 配置',
    body: `<label class="field"><span>名称</span><input id="agName" value="${escapeHTML(v.name)}" autocomplete="off"></label>
      <label class="field"><span>模型</span><select id="agModel">${state.providers.filter((p) => p.type === 'chat').map((p) => `<option ${p.name === v.model ? 'selected' : ''}>${p.name}</option>`).join('')}</select></label>
      <label class="field"><span>人格</span><select id="agPersona">${state.personas.map((p) => `<option ${p.name === v.persona ? 'selected' : ''}>${p.name}</option>`).join('')}</select></label>`,
    foot: `<button class="btn btn--ghost" data-act="close-sheet">取消</button>
      <button class="btn btn--primary" data-act="agent-save" data-id="${a ? a.id : ''}">保存</button>`
  });
}

function sheetT2i(id) {
  const t = id ? state.t2i.find((x) => x.id === id) : null;
  if (t) {
    openSheet({
      kicker: 'T2I TEMPLATE',
      title: t.name,
      body: `<p class="hint">${t.kind} 模板 · 更新于 ${t.updated}</p>
        <ul class="picklist"><li><button class="pickrow" data-t2i-set="${t.id}"><span><b>设为当前模板</b><small>之后所有 T2I 渲染使用它</small></span><span class="arrow">›</span></button></li></ul>`
    });
  } else {
    openSheet({
      kicker: 'T2I TEMPLATE',
      title: '新增模板',
      body: '<label class="field"><span>名称</span><input id="t2iName" placeholder="新模板" autocomplete="off"></label>',
      foot: `<button class="btn btn--ghost" data-act="close-sheet">取消</button>
        <button class="btn btn--primary" data-act="t2i-save">保存</button>`
    });
  }
}

function sheetBehavior(id) {
  const r = [...state.commands, ...state.tools].find((x) => x.id === id);
  if (!r) return;
  openSheet({
    kicker: 'BEHAVIOR',
    title: r.name,
    body: `<p class="hint">${r.desc || '无描述'}</p>
      <ul class="picklist"><li><button class="pickrow" data-behavior-toggle="${r.id}"><span><b>${r.enabled ? '停用' : '启用'}</b><small>${r.plugin} · ${r.perm}</small></span><span class="arrow">›</span></button></li></ul>`
  });
}

function renderT2iDetail() {
  const t = state.t2i.find((x) => x.id === state.t2iId) || state.t2i[0];
  if (!t) return;
  state.t2iId = t.id;
  $('#h-t2i').textContent = t.name;
  $('#t2iMeta').textContent = `${t.kind} · ${t.updated}${t.active ? ' · 当前模板' : ''}`;
  $('#t2iContent').value = t.content || '';
}

function openT2i(id) {
  state.t2iId = id;
  renderT2iDetail();
  switchTab('t2i-detail');
}

const DEFAULT_T2I = `<!doctype html>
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
</html>`;

function renderMcp() {
  $('#mcpList').innerHTML = state.mcp.map((m) => `
    <li class="mcp">
      <span class="mcp__main">
        <span class="mcp__name">${m.name}</span>
        <span class="mcp__meta">${TYPE_LABEL[m.transport] || m.transport} · ${m.tools} tools</span>
      </span>
      <span class="brow__side">
        <button class="brow__act" data-mcp-edit="${m.id}" aria-label="${m.name} 编辑">${icon('edit', 'i--sm')}</button>
        <button class="statebtn" role="switch" aria-checked="${m.enabled}" aria-label="${m.name} 启用" data-mcp="${m.id}"></button>
      </span>
    </li>`).join('');
}

function sheetMcpEdit(id) {
  const m = state.mcp.find((x) => x.id === id);
  if (!m) return;
  openSheet({
    kicker: 'MCP / EDIT',
    title: m.name,
    body: `<label class="field"><span>名称</span><input id="mcpEditName" value="${escapeHTML(m.name)}" autocomplete="off"></label>
      <label class="field"><span>传输</span>
        <select id="mcpEditTransport">${['stdio', 'http', 'sse', 'streamable_http'].map((t) => `<option value="${t}" ${t === m.transport ? 'selected' : ''}>${t}</option>`).join('')}</select>
      </label>
      <label class="field"><span>命令（stdio）</span><input id="mcpEditCommand" value="${escapeHTML(m.command || '')}" placeholder="npx -y …" autocomplete="off"></label>
      <label class="field"><span>URL（http / sse）</span><input id="mcpEditUrl" value="${escapeHTML(m.url || '')}" placeholder="https://…" autocomplete="off"></label>`,
    foot: `<button class="btn btn--ghost" data-act="mcp-edit-delete" data-id="${m.id}">删除</button>
      <button class="btn btn--primary" data-act="mcp-edit-save" data-id="${m.id}">保存</button>`
  });
}

function renderSkills() {
  $('#skillList').innerHTML = state.skills.map((s) => `
    <li class="skill">
      <span class="skill__main">
        <span class="skill__name">${s.name}</span>
        <span class="skill__meta">${s.desc}</span>
      </span>
      <button class="statebtn" role="switch" aria-checked="${s.enabled}" aria-label="${s.name} 启用" data-skill="${s.id}"></button>
    </li>`).join('');
}

function renderProviderTemplates() {
  const q = ($('#providerTemplateQuery')?.value || '').trim().toLowerCase();
  const list = state.providerTemplates.filter((t) => !q || `${t.name} ${t.desc} ${t.base}`.toLowerCase().includes(q));
  $('#providerTemplateList').innerHTML = list.map((t) => `
    <li class="brow">
      <button class="brow__main" data-provider-template="${t.id}" style="text-align:left">
        <span class="brow__name">${t.name}${t.recommended ? ' <span class="tag tag--ghost">推荐</span>' : ''}</span>
        <span class="brow__meta">${TYPE_LABEL[t.type] || t.type} · ${t.base}</span>
      </button>
      <span class="brow__side"><span class="hubrow__chev" aria-hidden="true">›</span></span>
    </li>`).join('') || '<li class="brow"><span class="brow__meta">没有匹配的模板</span></li>';
}

function openProviderNew() {
  renderProviderTemplates();
  switchTab('provider-new');
}

function sheetSource(id, template) {
  const s = id ? state.providerSources.find((x) => x.id === id) : null;
  const v = s || { name: template?.name || '', base: template?.base || '', type: template?.type || 'chat', key: '' };
  openSheet({
    kicker: s ? 'PROVIDER SOURCE' : 'PROVIDER SOURCE / NEW',
    title: s ? v.name : '新增提供源',
    body: `
      <label class="field"><span>名称</span><input id="srcName" value="${v.name}" autocomplete="off"></label>
      <label class="field"><span>Base URL</span><input id="srcBase" value="${v.base}" placeholder="https://api.example.com/v1" autocomplete="off"></label>
      <label class="field"><span>API Key</span><input id="srcKey" type="password" placeholder="sk-…" autocomplete="off"></label>
      <label class="field"><span>类型</span>
        <select id="srcType">${['chat', 'asr', 'tts', 'judge', 'embedding', 'rerank'].map((t) => `<option value="${t}" ${t === v.type ? 'selected' : ''}>${TYPE_LABEL[t]}</option>`).join('')}</select>
      </label>`,
    foot: `<button class="btn btn--ghost" data-act="close-sheet">取消</button>
           <button class="btn btn--primary" data-act="source-save" data-id="${s ? s.id : ''}">保存</button>`
  });
}

function sheetProvider() {
  openSheet({
    kicker: 'MODEL / NEW',
    title: '新增模型',
    body: `
      <label class="field"><span>模型 ID</span><input id="prvName" placeholder="deepseek-chat" autocomplete="off"></label>
      <label class="field"><span>来源</span>
        <select id="prvSource">${state.providerSources.map((s) => `<option value="${s.name}">${s.name}</option>`).join('')}</select>
      </label>
      <label class="field"><span>用途</span>
        <select id="prvType">${['chat', 'asr', 'tts', 'judge', 'embedding', 'rerank'].map((t) => `<option value="${t}">${TYPE_LABEL[t]}</option>`).join('')}</select>
      </label>`,
    foot: `<button class="btn btn--ghost" data-act="close-sheet">取消</button>
           <button class="btn btn--primary" data-act="provider-save">保存</button>`
  });
}

function sheetMcp() {
  openSheet({
    kicker: 'MCP / NEW',
    title: '添加服务器',
    body: `
      <label class="field"><span>名称</span><input id="mcpName" placeholder="filesystem" autocomplete="off"></label>
      <label class="field"><span>传输</span>
        <select id="mcpTransport">${['stdio', 'http', 'sse'].map((t) => `<option value="${t}">${TYPE_LABEL[t]}</option>`).join('')}</select>
      </label>
      <label class="field"><span>命令或 URL</span><input id="mcpTarget" placeholder="npx -y @modelcontextprotocol/server-filesystem" autocomplete="off"></label>`,
    foot: `<button class="btn btn--ghost" data-act="close-sheet">取消</button>
           <button class="btn btn--primary" data-act="mcp-save">添加</button>`
  });
}

function sheetChangelog(v) {
  const c = state.changelogs[v] || { date: '', sections: [['说明', ['暂无更新日志']]] };
  const body = c.sections.map(([title, items]) => `
    <div class="changelog__sec">
      <p class="micro">${title}</p>
      <ul>${items.map((i) => `<li>${i}</li>`).join('')}</ul>
    </div>`).join('');
  openSheet({
    kicker: 'CHANGELOG',
    title: `${v} 更新日志`,
    body: `<p class="hint">${c.date} · 来源 /api/v1/changelogs/${v}</p>${body}`
  });
}

function mdInline(s) {
  return escapeHTML(s)
    .replace(/\*\*(.+?)\*\*/g, '<b>$1</b>')
    .replace(/`([^`]+)`/g, '<code>$1</code>')
    .replace(/\[([^\]]+)\]\((https?:[^)]+)\)/g, '<a href="$2" target="_blank" rel="noopener">$1</a>');
}

function mdToHtml(md) {
  const lines = String(md || '').split(/\r?\n/);
  const out = [];
  let list = false;
  let code = false;
  let codeBuf = [];
  const closeList = () => { if (list) { out.push('</ul>'); list = false; } };
  for (const line of lines) {
    if (line.trim().startsWith('```')) {
      if (code) { out.push(`<pre class="md-code">${escapeHTML(codeBuf.join('\n'))}</pre>`); codeBuf = []; code = false; }
      else { closeList(); code = true; }
      continue;
    }
    if (code) { codeBuf.push(line); continue; }
    if (/^###\s+/.test(line)) { closeList(); out.push(`<h5>${mdInline(line.replace(/^###\s+/, ''))}</h5>`); continue; }
    if (/^##\s+/.test(line)) { closeList(); out.push(`<h4>${mdInline(line.replace(/^##\s+/, ''))}</h4>`); continue; }
    if (/^#\s+/.test(line)) { closeList(); out.push(`<h3>${mdInline(line.replace(/^#\s+/, ''))}</h3>`); continue; }
    if (/^-\s+/.test(line)) {
      if (!list) { out.push('<ul>'); list = true; }
      out.push(`<li>${mdInline(line.replace(/^-\s+/, ''))}</li>`);
      continue;
    }
    if (!line.trim()) { closeList(); continue; }
    closeList();
    out.push(`<p>${mdInline(line)}</p>`);
  }
  closeList();
  if (code) out.push(`<pre class="md-code">${escapeHTML(codeBuf.join('\n'))}</pre>`);
  return out.join('');
}

function pluginDocs(p) {
  const docs = state.pluginDocs[p.id] || {};
  return {
    readme: docs.readme || `# ${p.label}\n\n${p.desc}。\n\n## 配置\n- 在插件详情里编辑配置\n- 支持热重载`,
    changelog: docs.changelog || `## 当前版本 v${p.ver}\n- 暂无更新日志\n\n### 安装\n从 ${p.source || '插件市场'} 安装`
  };
}

function renderPluginDoc() {
  const p = state.plugins.find((x) => x.id === state.pluginDocId) || state.plugins[0];
  if (!p) return;
  state.pluginDocId = p.id;
  $('#h-plugin-doc').textContent = p.label;
  $('#pluginDocMeta').textContent = `${p.name} · v${p.ver} · ${p.source || '未绑定源'}`;
  const d = pluginDocs(p);
  $('#pluginReadme').innerHTML = mdToHtml(d.readme);
  $('#pluginChangelog').innerHTML = mdToHtml(d.changelog);
  $('#pluginDocSource').textContent = `来源：/api/v1/plugins/readme?plugin_id=${p.id} · /api/v1/plugins/changelog?plugin_id=${p.id}`;
}

function openPluginDoc(id) {
  state.pluginDocId = id;
  closeSheet();
  renderPluginDoc();
  switchTab('plugin-doc');
}

function renderChat() {
  const s = activeSession();
  const cfg = state.chatConfigs.find((c) => c.id === state.chat.configId) || state.chatConfigs[0];
  $('#chatModel').textContent = cfg.model;
  $('#chatSession').textContent = `${s.code} · ${s.name}`;
  $('#chatMeta').textContent = `${s.messages.length} 条 · ctx ${s.ctx}%`;
  const lastAi = [...s.messages].reverse().find((m) => m.role === 'ai');
  $('#msgList').innerHTML = s.messages.map((m, mi) => {
    const isLast = m === s.messages[s.messages.length - 1];
    const regen = m === lastAi && isLast && !state.chat.streaming
      ? '<button class="msg__act" data-act="regenerate">重新生成</button>' : '';
    const quote = m.quote
      ? `<div class="msg__quote"><b>${m.quote.name} · ${m.quote.time || ''}</b>${escapeHTML((m.quote.text || '').slice(0, 90))}</div>`
      : '';
    const fileCard = m.file
      ? (isImage(m.file.name)
          ? `<img class="msg__img" src="${IMG_URI}" alt="${escapeHTML(m.file.name)}">`
          : `<div class="msg__file"><span class="file__ext">${m.file.ext}</span><span class="msg__file-main"><b>${escapeHTML(m.file.name)}</b><small>${m.file.size}</small></span></div>`)
      : '';
    const blocks = msgBlocks(m, mi);
    return `
      <li class="msg msg--${m.role === 'user' ? 'user' : 'ai'}">
        ${blocks}
        <div class="msg__body${m.streaming ? ' is-stream' : ''}">${quote}${fileCard}${escapeHTML(m.text)}</div>
        <span class="msg__meta">${m.role === 'user' ? 'YOU' : 'ASTRBOT'} · ${m.time}<button class="msg__more" data-msg-more="${mi}" aria-label="消息操作">⋯</button></span>
        ${regen}
      </li>`;
  }).join('');
  const list = $('#msgList');
  list.scrollTop = list.scrollHeight;
}

function setSendState(mode) {
  const btn = $('#sendBtn');
  btn.dataset.state = mode;
  btn.setAttribute('aria-label', mode === 'streaming' ? '停止生成' : '发送');
}

function sendChat(text) {
  const value = text.trim();
  const att = state.chat.attachment;
  if ((!value && !att) || state.chat.streaming) return;
  if (att && att.status !== 'ready') { toast('附件还在上传，稍等'); return; }
  const s = activeSession();
  const msg = { role: 'user', text: value, time: nowHM() };
  if (att) msg.file = { name: att.name, size: att.size, ext: att.ext };
  if (state.chat.reply) msg.quote = { ...state.chat.reply };
  s.messages.push(msg);
  state.chat.reply = null;
  renderReplyChip();
  clearAttachment();
  renderChat();
  runTurn(msg.file);
}

const THINK_TEXT = '先判断问题类型：需要结合当前会话与工作区资料。若是版本相关，先查知识库取最新条目，再核对本地文件，最后给结论。';

function runTurn(file) {
  const s = activeSession();
  const msg = {
    role: 'ai', text: '', time: nowHM(), streaming: true,
    reasoning: '', tools: [], stage: 'think', thinkMs: 0
  };
  s.messages.push(msg);
  state.chat.streaming = true;
  setSendState('streaming');
  renderChat();
  let i = 0;
  clearInterval(state.chat.timer);
  state.chat.timer = setInterval(() => {
    i += 2;
    msg.reasoning = THINK_TEXT.slice(0, i);
    renderChat();
    if (i >= THINK_TEXT.length) {
      clearInterval(state.chat.timer);
      msg.stage = 'tool';
      msg.thinkMs = 2000 + Math.round(Math.random() * 600);
      msg.tools = [
        { name: file ? 'file.read' : 'knowledge_base.retrieve', arg: file ? `attachment=${file.name}` : 'query="当前版本变更"', status: 'running', ms: 0 },
        { name: 'session.context', arg: `session=${s.code}`, status: 'pending', ms: 0 }
      ];
      renderChat();
      runTools(msg, file);
    }
  }, 24);
}

function runTools(msg, file) {
  const [t1, t2] = msg.tools;
  setTimeout(() => {
    t1.status = 'success';
    t1.ms = 820;
    t1.result = file ? '已解析 12 KB · 4 段' : '3 chunks · top 0.82';
    renderChat();
    setTimeout(() => {
      t2.status = 'running';
      renderChat();
      setTimeout(() => {
        t2.status = 'success';
        t2.ms = 540;
        t2.result = file ? '3 chunks · top 0.79' : '上下文 42 条';
        msg.stage = 'answer';
        renderChat();
        streamAnswer(msg, file);
      }, 640);
    }, 360);
  }, 780);
}

function streamAnswer(msg, file) {
  const full = file
    ? `《${file.name}》读完了。摘要：4.31.0 修复了 provider 概率取整，dashboard 增加了 embedding / rerank 选择器，插件依赖按顺序安装。需要我把这三条整理成群公告吗？`
    : REPLIES[Math.floor(Math.random() * REPLIES.length)];
  let i = 0;
  clearInterval(state.chat.timer);
  state.chat.timer = setInterval(() => {
    i += 2;
    msg.text = full.slice(0, i);
    if (i >= full.length) {
      msg.text = full;
      msg.streaming = false;
      state.chat.streaming = false;
      clearInterval(state.chat.timer);
      setSendState('idle');
    }
    renderChat();
  }, 26);
}

function stopStream() {
  if (!state.chat.streaming) return;
  clearInterval(state.chat.timer);
  const s = activeSession();
  const last = s.messages[s.messages.length - 1];
  if (last && last.role === 'ai') {
    last.streaming = false;
    (last.tools || []).forEach((t) => {
      if (t.status === 'running' || t.status === 'pending') t.status = 'stopped';
    });
  }
  state.chat.streaming = false;
  setSendState('idle');
  renderChat();
}

function regenerate() {
  if (state.chat.streaming) return;
  const s = activeSession();
  const lastAi = [...s.messages].reverse().find((m) => m.role === 'ai');
  if (!lastAi) return;
  s.messages.splice(s.messages.indexOf(lastAi), 1);
  runTurn(null);
}

function renderTasks() {
  const admin = canAdmin();
  const view = document.querySelector('[data-view="tasks"]');
  view.classList.toggle('is-locked', !admin);
  $('#tasksLocked').hidden = admin;
  if (!admin) {
    $('#tasksLocked').innerHTML = lockedBlock('定时任务需要管理员会话', 'cron 属于 system scope，开发者 API Key 无法调用。');
    return;
  }
  $('#taskList').innerHTML = state.tasks.map((t) => `
    <li class="task">
      <button class="task__main" data-task="${t.id}">
        <span class="task__name">${t.name}</span>
        <span class="task__meta">
          <span class="task__cron">${t.cron}</span>
          <span>下次 ${t.next}</span>
          <span class="${t.error ? 'task__last--err' : ''}">${t.last}</span>
        </span>
      </button>
      <button class="statebtn" role="switch" aria-checked="${t.enabled}" aria-label="${t.name} 启用开关" data-task-toggle="${t.id}"></button>
    </li>`).join('');
}

function renderNotices() {
  const unread = state.notices.filter((n) => !n.read).length;
  $('#bellDot').hidden = unread === 0;
  $('#bellBtn').setAttribute('aria-label', unread ? `通知，${unread} 条未读` : '通知');
  $('#noticeUnread').textContent = unread ? `${unread} 未读` : '全部已读';
  const list = state.notices.filter((n) => state.noticeFilter === 'all' || n.level === state.noticeFilter);
  $('#noticeList').innerHTML = list.map((n) => `
    <li>
      <button class="notice ${n.read ? '' : 'is-unread'}" data-notice-open="${n.id}">
        <span class="notice__dot notice__dot--${n.level}" aria-hidden="true"></span>
        <span>
          <span class="notice__title">${n.title}</span>
          <span class="notice__detail">${n.detail}</span>
        </span>
        <span class="notice__time">${n.time}</span>
      </button>
    </li>`).join('') || '<li class="foot-note">没有符合条件的通知。</li>';
}

function openNotices() {
  state.noticeFilter = 'all';
  $$('[data-notice]').forEach((b) => {
    const on = b.dataset.notice === 'all';
    b.classList.toggle('is-on', on);
    b.setAttribute('aria-pressed', String(on));
  });
  renderNotices();
  $('#noticeSheet').hidden = false;
}

function closeNotices() {
  $('#noticeSheet').hidden = true;
}

/* ---------- backups ---------- */

function renderBackups() {
  if (!$('#backupList')) return;
  $('#backupList').innerHTML = state.backups.map((b) => `
    <li>
      <button class="backup" data-backup="${b.id}">
        <span class="backup__main"><b>${b.name}</b><small>${b.size} · ${b.time}</small></span>
        <span class="tag tag--ghost">${b.kind}</span>
      </button>
    </li>`).join('');
}

function renderBackupsView() {
  const admin = canAdmin();
  const view = document.querySelector('[data-view="backups"]');
  if (!view) return;
  view.classList.toggle('is-locked', !admin);
  $('#backupLocked').hidden = admin;
  if (!admin) {
    $('#backupLocked').innerHTML = lockedBlock('备份需要管理员会话', 'backups 属于 system scope，开发者 API Key 无法调用。');
    return;
  }
  renderBackups();
}

function openBackups() {
  renderBackupsView();
  switchTab('backups');
}

function closeBackups() {
  switchTab('manage');
}

function createBackup() {
  const prog = $('#backupProgress');
  if (!prog.hidden) return;
  const fill = $('#backupFill');
  const step = $('#backupStep');
  prog.hidden = false;
  fill.style.width = '0%';
  const steps = [[26, '打包配置与人格'], [58, '打包数据库'], [82, '校验完整性'], [100, '完成']];
  let i = 0;
  const timer = setInterval(() => {
    const [pct, label] = steps[Math.min(i, steps.length - 1)];
    fill.style.width = `${pct}%`;
    step.textContent = `${label}…`;
    if (pct >= 100) {
      clearInterval(timer);
      setTimeout(() => {
        const d = new Date();
        const stamp = `${d.getFullYear()}${pad2(d.getMonth() + 1)}${pad2(d.getDate())}-${pad2(d.getHours())}${pad2(d.getMinutes())}`;
        state.backups.unshift({ id: `b${Date.now()}`, name: `manual-backup-${stamp}.zip`, size: '18.6 MB', time: '刚刚', kind: '手动' });
        prog.hidden = true;
        renderBackups();
        toast('备份完成');
      }, 400);
    }
    i++;
  }, 780);
}

function sheetBackup(id) {
  const b = state.backups.find((x) => x.id === id);
  if (!b) return;
  openSheet({
    kicker: 'BACKUP / SNAPSHOT',
    title: '备份详情',
    body: `
      <div class="pdetail">
        <div class="pdetail__row"><span class="micro">FILE</span><b class="mono backup__file">${b.name}</b></div>
        <div class="pdetail__row"><span class="micro">SIZE</span><b>${b.size}</b></div>
        <div class="pdetail__row"><span class="micro">CREATED</span><b>${b.time}</b></div>
        <div class="pdetail__row"><span class="micro">KIND</span><b>${b.kind}</b></div>
      </div>
      <p class="hint">恢复会替换当前配置与数据并重启实例；建议先做一次手动备份。</p>
      <div class="sheet-actions">
        <button class="btn btn--ghost" data-act="backup-export" data-id="${b.id}">导出</button>
        <button class="btn btn--primary" data-act="backup-restore" data-id="${b.id}">恢复</button>
      </div>
      <button class="btn btn--ghost btn--wide sheet-extra" data-act="backup-delete" data-id="${b.id}">删除这份备份</button>`
  });
}

function renderTaskEdit() {
  const t = state.tasks.find((x) => x.id === state.taskId);
  if (!t) return;
  state.taskEnabledDraft = t.enabled;
  $('#h-task-edit').textContent = t.name;
  $('#taskName').value = t.name;
  $('#taskCron').value = t.cron;
  $('#taskTz').value = t.timezone || 'Asia/Shanghai';
  $('#taskSession').value = t.session || '';
  $('#taskPersona').innerHTML = state.personas.map((p) => `<option ${p.name === t.persona ? 'selected' : ''}>${p.name}</option>`).join('');
  $('#taskProvider').innerHTML = state.providers.filter((p) => p.type === 'chat').map((p) => `<option ${p.name === t.provider ? 'selected' : ''}>${p.name}</option>`).join('');
  $('#taskNote').value = t.note || '';
  const sw = document.querySelector('[data-task-enabled]');
  if (sw) sw.setAttribute('aria-checked', String(t.enabled));
  const hint = $('#taskCronHint');
  hint.textContent = 'cron 为 5 段：分 时 日 月 周；保存后由服务端调度。';
  hint.classList.remove('is-err');
}

function openTaskEdit(id) {
  state.taskId = id;
  closeSheet();
  renderTaskEdit();
  switchTab('task-edit');
}

function sheetTask(id) {  const t = state.tasks.find((x) => x.id === id);
  if (!t) return;
  openSheet({
    kicker: 'SCHEDULE / CRON',
    title: t.name,
    body: `
      <div class="pdetail">
        <div class="pdetail__row"><span class="micro">SCHEDULE</span><b class="mono">${t.cron}</b></div>
        <div class="pdetail__row"><span class="micro">NEXT RUN</span><b>${t.next}</b></div>
      </div>
      <p class="hint">上次结果：${t.last}。任务由服务器调度，App 只负责触发与启停。</p>
      <div class="sheet-actions">
        <button class="btn btn--ghost" data-act="task-run">立即运行</button>
        <button class="btn btn--ghost" data-act="task-edit" data-id="${t.id}">编辑</button>
      </div>`
  });
}

/* ---------- personas / files / market ---------- */

function renderPersonas() {
  $('#personaList').innerHTML = state.personas.map((p) => `
    <li>
      <button class="persona" data-persona="${p.id}">
        <span class="persona__main">
          <span class="persona__name">${p.name}</span>
          <span class="persona__prompt">${escapeHTML(p.prompt)}</span>
        </span>
        ${p.isDefault ? '<span class="tag tag--ghost">默认</span>' : ''}
      </button>
    </li>`).join('');
}

function sheetPersona(id) {
  const found = id ? state.personas.find((x) => x.id === id) : null;
  const p = found || { id: '', name: '', prompt: '', isDefault: false };
  const isNew = !found;
  openSheet({
    kicker: isNew ? 'PERSONA / NEW' : 'PERSONA',
    title: isNew ? '新建人格' : p.name,
    body: `
      <label class="field"><span>名称</span><input id="personaName" value="${escapeHTML(p.name)}" autocomplete="off"></label>
      <label class="field"><span>系统提示词</span><textarea id="personaPrompt">${escapeHTML(p.prompt)}</textarea></label>
      <p class="hint">人格走 /api/v1/personas；设为默认后新会话使用它。</p>
      ${isNew ? '' : `<button class="btn btn--ghost btn--wide sheet-extra" data-act="persona-default" data-id="${p.id}">设为默认人格</button>`}`,
    foot: `<button class="btn btn--ghost" data-act="close-sheet">取消</button>
           <button class="btn btn--primary" data-act="persona-save" data-id="${isNew ? '' : p.id}">保存</button>`
  });
}

function savePersona(id) {
  const name = ($('#personaName')?.value || '').trim() || '未命名人格';
  const prompt = ($('#personaPrompt')?.value || '').trim();
  if (!id) {
    state.personas.push({ id: `pe${Date.now()}`, name, prompt });
  } else {
    const p = state.personas.find((x) => x.id === id);
    if (p) { p.name = name; p.prompt = prompt; }
  }
  closeSheet();
  renderPersonas();
  toast('人格已保存');
}

function renderMarket() {
  const q = ($('#marketQuery')?.value || '').trim().toLowerCase();
  const cat = state.marketCat || 'all';
  const inCat = (m) => cat === 'all' || m.cat === cat;
  const list = state.market.filter((m) => inCat(m) && (!q || `${m.name} ${m.label} ${m.desc}`.toLowerCase().includes(q)));
  $('#marketCount').textContent = `${list.length} 个`;
  $('#marketCats').innerHTML = state.marketCats.map((c) => {
    const n = c.id === 'all' ? state.market.length : state.market.filter((m) => m.cat === c.id).length;
    return `<button class="chip${c.id === cat ? ' is-on' : ''}" data-market-cat="${c.id}">${c.name}<small>${n}</small></button>`;
  }).join('');
  $('#marketList').innerHTML = list.map((m) => `
    <li class="market-row">
      <div class="market-row__main">
        <span class="market-row__name">${m.label} <small>${m.name}</small></span>
        <span class="market-row__meta">${m.author} · ${m.installs} 安装 · ${state.marketCats.find((c) => c.id === m.cat)?.name || ''}</span>
        <p class="market-row__desc">${m.desc}</p>
      </div>
      ${m.installed ? '<span class="tag tag--ghost">已安装</span>' : `<button class="linkbtn" data-install="${m.id}">安装</button>`}
    </li>`).join('') || '<li class="foot-note">没有匹配的插件。</li>';
}

function openMarket() {
  const q = $('#marketQuery');
  if (q) q.value = '';
  state.marketCat = 'all';
  renderMarket();
  $('#marketSheet').hidden = false;
}

function closeMarket() {
  $('#marketSheet').hidden = true;
}

function installMarketPlugin(id) {
  const m = state.market.find((x) => x.id === id);
  if (!m || m.installed) return;
  toast(`正在安装 ${m.label}…`);
  setTimeout(() => {
    m.installed = true;
    renderMarket();
    toast(`${m.label} 已安装`);
  }, 900);
}

function renderHub() {
  const p = active();
  const admin = canAdmin();
  const rows = [
    ['adapters', '适配器', `${p.adapters.length} 个 · ${p.adapters.filter((a) => a.enabled && a.status === 'error').length} 个异常`, false],
    ['providers', '模型提供商', `${state.providerSources.length} 个来源 · ${state.providers.length} 个模型`, false],
    ['plugins', '插件', '14 个 · 1 个可更新', false],
    ['behavior', '管理行为', admin ? `${state.commands.length} 条指令 · ${state.tools.length} 个工具` : '需要管理员会话', true],
    ['mcp', 'MCP', `${state.mcp.length} 个服务器`, false],
    ['skills', 'Skills', `${state.skills.length} 个`, false],
    ['personas', '人格', `${state.personas.length} 个 · 默认 ${state.personas.find((x) => x.isDefault)?.name || '—'}`, false],
    ['kb', '知识库', admin ? `${state.kbs.length} 个 · ${state.kbs.reduce((n, k) => n + k.chunks, 0).toLocaleString('en-US')} 块` : '需要管理员会话', true],
    ['tasks', '定时任务', admin ? `${state.tasks.length} 个 · ${state.tasks.filter((t) => t.error).length} 个失败` : '需要管理员会话', true],
    ['updates', '更新', admin ? `${p.latest} 可用` : '需要管理员会话', true],
    ['backups', '备份', admin ? `${state.backups.length} 份 · ${state.backups[0]?.time || '—'}` : '需要管理员会话', true],
    ['logs', '日志', admin ? '实时流 · WARN/ERR 可筛' : '需要管理员会话', true, 'open-log']
  ];
  $('#hubList').innerHTML = rows.map(([id, label, detail, adminOnly, action], i) => `
    <li>
      <button class="hubrow" data-goto="${id}"${action ? ` data-action="${action}"` : ''}>
        <span class="hubrow__icon">${icon(id, 'i--sm')}</span>
        <span class="hubrow__main">
          <span class="hubrow__name">${label}</span>
          <span class="hubrow__detail">${detail}</span>
        </span>
        <span class="hubrow__side">
          ${adminOnly && !admin ? '<span class="hubrow__lock">LOCKED</span>' : ''}
          <span class="hubrow__num">${pad2(i + 1)}</span>
          <span class="hubrow__chev" aria-hidden="true">›</span>
        </span>
      </button>
    </li>`).join('');
}

function renderAll() {
  renderChip();
  renderLinks();
  renderEvents();
  renderHub();
  renderDeck();
  renderAdapters();
  renderPlugins();
  renderProviders();
  renderProviderDetail();
  renderT2iDetail();
  renderMcp();
  renderSkills();
  renderKbs();
  renderPersonas();
  renderTasks();
  renderNotices();
  renderBackupsView();
  renderMarket();
  renderBehavior();
  renderHistory();
  renderPluginSources();
  renderUpdates();
  renderChat();
}

/* ---------- tabs ---------- */

function switchTab(tab) {
  state.tab = tab;
  document.getElementById('app')?.classList.toggle('is-about', tab === 'about');
  $$('.view').forEach((v) => {
    const on = v.dataset.view === tab;
    v.hidden = !on;
    if (on) {
      v.style.animation = 'none';
      void v.offsetWidth;
      v.style.animation = '';
    }
  });
  $$('.dock__btn').forEach((b) => {
    const dock = tab === 'history' ? 'chat' : (['links', 'deck', 'chat'].includes(tab) ? tab : 'manage');
    const on = b.dataset.tab === dock;
    b.classList.toggle('is-on', on);
    if (on) b.setAttribute('aria-current', 'page');
    else b.removeAttribute('aria-current');
  });
  $('#main').scrollTop = 0;
  if (tab === 'chat') {
    const list = $('#msgList');
    if (list) list.scrollTop = list.scrollHeight;
  }
}

/* ---------- confirm ---------- */

let pendingConfirm = null;

function confirmAction({ kicker = 'CONFIRM', title, body, label = '确认', onConfirm }) {
  pendingConfirm = onConfirm;
  openSheet({
    kicker,
    title,
    body: `<p class="hint">${body}</p>`,
    foot: `<button class="btn btn--ghost" data-act="close-sheet">取消</button>
      <button class="btn btn--primary" data-act="confirm-run">${label}</button>`
  });
}

/* ---------- sheets ---------- */

let sheetReturnFocus = null;
let currentView = null;

function openSheet({ kicker, title, body, foot, onMount }) {
  sheetReturnFocus = document.activeElement;
  $('#sheetKicker').textContent = kicker || 'DIALOG';
  $('#sheetTitle').textContent = title;
  $('#sheetBody').innerHTML = body;
  $('#sheetFoot').innerHTML = foot || '';
  $('#sheet').hidden = false;
  $('#sheetBackdrop').hidden = false;
  $('#connChip').setAttribute('aria-expanded', 'true');
  const first = $('#sheet').querySelector('button, input, [tabindex]');
  if (first) first.focus({ preventScroll: true });
  onMount?.();
}

function closeSheet() {
  $('#sheet').hidden = true;
  $('#sheetBackdrop').hidden = true;
  $('#connChip').setAttribute('aria-expanded', 'false');
  if (sheetReturnFocus) sheetReturnFocus.focus({ preventScroll: true });
}

function sheetConnections() {
  openSheet({
    kicker: 'CONNECTIONS',
    title: '切换连接',
    body: `<ul class="picklist">${state.profiles.map((p) => `
      <li><button class="pickrow" data-switch="${p.id}">
        <span><b>${p.code} · ${p.name}</b><small>${p.host}:${p.port} ${p.online ? '· 在线' : '· 离线'} · ${p.auth?.admin ? (p.auth?.key ? 'KEY + ADMIN' : 'ADMIN') : 'KEY'}</small></span>
        <span class="arrow">${p.id === state.activeId ? '<span class="tag tag--signal">ACTIVE</span>' : '›'}</span>
      </button></li>`).join('')}
      </ul>`,
    foot: `<button class="btn btn--ghost" data-act="add-conn">+ 新建连接</button>`
  });
}

function sheetConnForm(id) {
  const p = id ? state.profiles.find((x) => x.id === id) : null;
  const isNew = !p;
  const auth = p?.auth || { key: false, admin: false };
  openSheet({
    kicker: isNew ? 'NEW CONNECTION' : 'CONNECTION / EDIT',
    title: isNew ? '新建连接' : `${p.code} · ${p.name}`,
    body: `
      <label class="field"><span>名称</span><input id="fName" value="${escapeHTML(isNew ? 'WF-04 · 新实例' : p.name)}" autocomplete="off"></label>
      <label class="field"><span>地址</span><input id="fHost" value="${isNew ? '192.168.1.20:6120' : `${p.host}:${p.port}`}" autocomplete="off" inputmode="url"></label>

      <p class="micro" style="margin:14px 0 6px">API KEY（可选，推荐）</p>
      <label class="field"><span>Key</span><input id="fKey" placeholder="${auth.key ? '已保存，留空保持不变' : 'astr_…'}" autocomplete="off"></label>

      <p class="micro" style="margin:14px 0 6px">管理员会话（可选）</p>
      <label class="field"><span>用户名</span><input id="fUser" value="${escapeHTML(auth.username || '')}" autocomplete="username"></label>
      <label class="field"><span>密码</span><input id="fPass" type="password" placeholder="${auth.hasPassword ? '已保存，留空保持不变' : (auth.admin ? '留空保持当前会话' : '输入密码')}" autocomplete="current-password"></label>
      <label class="field"><span>两步验证码（可选）</span><input id="fTotp" inputmode="numeric" placeholder="6 位数字" autocomplete="one-time-code"></label>
      <label class="field field--inline"><span>记住此设备</span><button class="statebtn" role="switch" aria-checked="true" data-cfg="trust" aria-label="记住此设备"></button></label>

      <p class="hint">Key 覆盖聊天/插件/人格/文件等；账号 + 密码 +（可选）TOTP 换取管理员 JWT，覆盖更新/备份/日志/任务/知识库/管理行为。两者可以并存。密码加密保存在设备密钥库（留空保持不变）；TOTP 验证码一次性，不保存。</p>`,
    foot: `${isNew ? '' : `<button class="btn btn--ghost" data-act="conn-delete" data-id="${p.id}">删除</button>`}
           <button class="btn btn--primary" data-act="save-conn" data-id="${isNew ? '' : p.id}">保存</button>`
  });
}

function sheetAdapter(id) {
  const a = active().adapters.find((x) => x.id === id);
  if (!a) return;
  openSheet({
    kicker: 'ADAPTER / EDIT',
    title: a.name,
    body: `
      <div class="pdetail">
        <div class="pdetail__row"><span class="micro">TYPE</span><b>${a.type.toUpperCase()}</b></div>
        <div class="pdetail__row"><span class="micro">STATUS</span><b>${a.enabled ? (a.status === 'online' ? '运行中' : '异常') : '已停用'}</b></div>
      </div>
      <label class="field"><span>名称</span><input id="adEditName" value="${escapeHTML(a.name)}" autocomplete="off"></label>
      <label class="field"><span>连接信息</span><input id="adEditDetail" value="${escapeHTML(a.detail || '')}" autocomplete="off"></label>
      <div class="toggle-row"><span class="micro">ENABLED</span>
        <button class="statebtn" role="switch" aria-checked="${a.enabled}" data-adapter-sheet-toggle="${a.id}" aria-label="${a.enabled ? '停用适配器' : '启用适配器'}"></button>
      </div>
      <p class="hint">对应 PUT /api/v1/bots/{id}；启停走 PATCH /api/v1/bots/{id}/enabled。</p>`,
    foot: `<button class="btn btn--ghost" data-act="adapter-delete" data-id="${a.id}">删除</button>
           <button class="btn btn--primary" data-act="adapter-save" data-id="${a.id}">保存</button>`
  });
}

function sheetAddAdapter() {
  const types = [
    ['aiocqhttp', 'ONEBOT v11', 'QQ / 反向 WebSocket'],
    ['telegram', 'TELEGRAM', 'Bot Token'],
    ['lark', 'LARK', '飞书应用凭据 / 扫码'],
    ['discord', 'DISCORD', 'Bot Token']
  ];
  openSheet({
    kicker: 'ADAPTERS / STEP 1',
    title: '选择接入类型',
    body: `<ul class="picklist">${types.map(([id, name, hint]) => `
      <li><button class="pickrow" data-type="${id}">
        <span><b>${name}</b><small>${hint}</small></span><span class="arrow">›</span>
      </button></li>`).join('')}</ul>`
  });
}

function sheetAdapterForm(type) {
  const fields = {
    aiocqhttp: [['ws_url', 'ws://你的服务器:6199/ws'], ['access_token', ''], ['name', '主 QQ 机器人']],
    telegram: [['token', '123456:ABCDEF'], ['name', 'TG 私聊']],
    lark: [['app_id', 'cli_xxxxxxxx'], ['app_secret', ''], ['name', '飞书值班群']],
    discord: [['token', ''], ['name', 'Discord 服务器']]
  }[type] || [];
  openSheet({
    kicker: `ADAPTERS / ${type.toUpperCase()}`,
    title: '配置适配器',
    body: fields.map(([k, ph]) => `
      <label class="field"><span>${k}</span><input data-k="${k}" placeholder="${ph}" value="${ph && k === 'name' ? ph : ''}" autocomplete="off"></label>`).join('') +
      `<p class="hint">保存后调用 <code>POST /api/v1/bots</code>，并可通过 <code>/bots/{id}/test</code> 做连通性检查。</p>`,
    foot: `<button class="btn btn--ghost" data-act="close-sheet">取消</button>
           <button class="btn btn--primary" data-act="save-adapter" data-type="${type}">保存并启用</button>`
  });
}

/* ---------- plugin detail + embedded view ---------- */

function sheetPlugin(id) {
  const p = state.plugins.find((x) => x.id === id);
  if (!p) return;
  const views = p.views || [];
  const viewList = views.length
    ? `<ul class="picklist">${views.map((v) => `
        <li><button class="pickrow" data-view="${p.id}:${v.name}">
          <span><b>${v.title}</b><small>/views/${v.name}/index.html</small></span>
          <span class="arrow">›</span>
        </button></li>`).join('')}</ul>`
    : '<p class="hint">该插件没有提供自定义页面，只能配置与启停。</p>';
  openSheet({
    kicker: `PLUGIN / ${p.name.replace('astrbot_plugin_', '').toUpperCase()}`,
    title: p.label,
    body: `
      <div class="pdetail">
        <div class="pdetail__row"><span class="micro">VERSION</span><b class="mono">v${p.ver}</b></div>
        <div class="pdetail__row"><span class="micro">STATUS</span><b>${p.failed ? '加载失败' : (p.on ? '运行中' : '已停用')}</b></div>
        <div class="pdetail__row"><span class="micro">SOURCE</span><b>${p.source || '未绑定'}</b></div>
      </div>
      <div class="toggle-row"><span class="micro">ENABLED</span>
        <button class="statebtn" role="switch" aria-checked="${p.on}" data-plugin-toggle-sheet="${p.id}" aria-label="${p.on ? '停用插件' : '启用插件'}"></button>
      </div>
      ${p.failed ? `<div class="plugin-error"><b>加载错误</b>${escapeHTML(p.error || '未知错误')}</div>` : ''}
      <p class="hint">${p.failed ? '错误详情见上方方框；点开关可重试加载。' : `${p.desc}。${pluginHasUpdate(p) ? `可更新到 v${p.latest}。` : '已是最新版本。'}`}</p>
      <p class="micro">PLUGIN VIEWS</p>
      ${viewList}
      <div class="sheet-actions">
        ${pluginHasUpdate(p) ? `<button class="btn btn--primary" data-act="plugin-update" data-id="${p.id}">更新到 v${p.latest}</button>` : ''}
        <button class="btn btn--ghost" data-act="plugin-doc" data-id="${p.id}">README / 更新日志</button>
        <button class="btn btn--ghost" data-act="plugin-config" data-id="${p.id}">编辑配置</button>
        <button class="btn btn--ghost" data-act="plugin-reload" data-id="${p.id}">重载插件</button>
        <button class="btn btn--ghost" data-act="plugin-source-pick" data-id="${p.id}">更新源</button>
        <button class="btn btn--ghost" data-act="plugin-reinstall" data-id="${p.id}">强制重装</button>
      </div>`
  });
}

function pluginPageMock(p, viewName) {
  if (p.id === 'p1' && viewName === 'dashboard') {
    return `
      <div class="pv">
        <span class="pv__chip">PLUGIN VIEW · ENDFIELD_KB</span>
        <h2>版本看板</h2>
        <p>终末地资料库的版本变化与推送记录。关闭推送后不再通知订阅会话。</p>
        <div class="pv__stats">
          <div><b>1.7.2</b><span>正式版本</span></div>
          <div><b>—</b><span>预下载</span></div>
          <div><b>0</b><span>订阅会话</span></div>
        </div>
        <div class="pv__row">
          <span>版本变化时推送</span>
          <button class="statebtn" role="switch" aria-checked="true" aria-label="推送开关" data-pv-toggle></button>
        </div>
        <ul class="pv__list">
          <li><b>1.7.2</b><span>正式版本 · 2026-12-05</span><span>已推送</span></li>
          <li><b>1.7.1</b><span>正式版本 · 2026-11-21</span><span>已推送</span></li>
          <li><b>1.6.4</b><span>正式版本 · 2026-10-30</span><span>已推送</span></li>
        </ul>
      </div>`;
  }
  if (p.id === 'p1' && viewName === 'subscribers') {
    return `
      <div class="pv">
        <span class="pv__chip">PLUGIN VIEW · ENDFIELD_KB</span>
        <h2>订阅管理</h2>
        <p>订阅会话来自插件自己的数据库，与 AstrBot 会话无关。</p>
        <p class="pv__empty">暂无订阅会话。在群里发送「订阅终末地」即可加入。</p>
      </div>`;
  }
  if (p.id === 'p5' && viewName === 'calendar') {
    return `
      <div class="pv">
        <span class="pv__chip">PLUGIN VIEW · SCHEDULER</span>
        <h2>任务日历</h2>
        <p>定时任务由插件调度，App 只负责展示与手动触发。</p>
        <ul class="pv__list">
          <li><b>08:30</b><span>每日站会提醒</span><span>运行中</span></li>
          <li><b>22:00</b><span>版本检查</span><span>运行中</span></li>
          <li><b>周一</b><span>周报收集</span><span>已暂停</span></li>
        </ul>
      </div>`;
  }
  return `<div class="pv"><span class="pv__chip">PLUGIN VIEW</span><h2>${(p.views || []).find((v) => v.name === viewName)?.title || viewName}</h2><p class="pv__empty">此页面由插件提供。</p></div>`;
}

function openPluginView(pluginId, viewName) {
  const p = state.plugins.find((x) => x.id === pluginId);
  if (!p) return;
  currentView = [pluginId, viewName];
  const view = (p.views || []).find((v) => v.name === viewName);
  $('#webviewTitle').textContent = view ? view.title : viewName;
  $('#webviewUrl').textContent = `${active().host}:${active().port}/api/v1/plugins/view?plugin_id=${pluginId}&page_name=${viewName}`;
  $('#webviewBody').innerHTML = pluginPageMock(p, viewName);
  $('#webview').hidden = false;
}

function closePluginView() {
  $('#webview').hidden = true;
}

function sheetPluginUpdateSource(id) {
  const p = state.plugins.find((x) => x.id === id);
  if (!p) return;
  const configured = state.pluginSources.map((s) => s.name);
  const extra = p.source && !configured.includes(p.source)
    ? [{ name: p.source, url: '安装时记录的源' }]
    : [];
  const rows = [...extra, ...state.pluginSources].map((s) => `
    <li><button class="pickrow" data-plugin-source-bind="${p.id}|${s.name}">
      <span><b>${s.name}</b><small>${s.url}${s.name === p.source ? ' · 当前' : ''}</small></span>
      <span class="arrow">${s.name === p.source ? '<span class="tag tag--signal">当前</span>' : '›'}</span>
    </button></li>`).join('');
  openSheet({
    kicker: 'PLUGIN UPDATE SOURCE',
    title: `更新源 · ${p.label}`,
    body: `<p class="hint">更新接口不接收源：先绑定安装源，再执行更新。可选源只有安装时记录的源与已配置的插件源。</p>
      <ul class="picklist">${rows}</ul>`
  });
}

function sheetPluginConfig(p) {
  const schema = p.schema || [];
  if (!schema.length) { toast('该插件没有可编辑配置'); return; }
  const fields = schema.map((f) => {
    if (f.type === 'bool') {
      return `<div class="field field--inline">
        <span>${f.label}</span>
        <button class="statebtn" role="switch" aria-checked="${f.value}" data-cfg="${f.key}" aria-label="${f.label}"></button>
      </div>`;
    }
    if (f.type === 'select') {
      return `<label class="field"><span>${f.label}</span>
        <select data-cfg="${f.key}">${f.options.map(([v, t]) => `<option value="${v}" ${v === f.value ? 'selected' : ''}>${t}</option>`).join('')}</select>
      </label>`;
    }
    if (f.type === 'number') {
      return `<label class="field"><span>${f.label}</span>
        <input type="number" min="${f.min ?? 0}" value="${f.value}" data-cfg="${f.key}">
      </label>`;
    }
    return `<label class="field"><span>${f.label}</span><input value="${f.value}" data-cfg="${f.key}"></label>`;
  }).join('');
  openSheet({
    kicker: `CONFIG / ${p.name.replace('astrbot_plugin_', '').toUpperCase()}`,
    title: p.label,
    body: `${fields}<p class="hint">字段由 /plugins/{id}/config/schema 返回；保存写回插件配置并热重载。</p>`,
    foot: `<button class="btn btn--ghost" data-act="close-sheet">取消</button>
           <button class="btn btn--primary" data-act="plugin-save" data-id="${p.id}">保存</button>`
  });
}

function savePluginConfig(p) {
  $('#sheetBody').querySelectorAll('[data-cfg]').forEach((el) => {
    const field = (p.schema || []).find((f) => f.key === el.dataset.cfg);
    if (!field) return;
    if (el.classList.contains('statebtn')) field.value = el.getAttribute('aria-checked') === 'true';
    else field.value = el.type === 'number' ? Number(el.value) : el.value;
  });
  closeSheet();
  toast(`${p.label} 配置已保存`);
}

function sheetKbSearch(kb) {
  openSheet({
    kicker: `KNOWLEDGE / ${kb.name}`,
    title: '检索测试',
    body: `
      <div class="searchbox">
        <input id="kbQuery" placeholder="输入一句话测试召回…" autocomplete="off">
        <button class="btn btn--primary" data-act="kb-search">检索</button>
      </div>
      <p class="hint">返回 top-k 片段与相似度，数据来自知识库的向量检索。</p>
      <div id="kbResults"></div>`
  });
  setTimeout(() => $('#kbQuery')?.focus({ preventScroll: true }), 60);
}

function kbResultsHTML() {
  const items = [
    { doc: '版本公告.md', text: '终末地 1.7.2 正式版本于 2026-12-05 上线，包含新角色、基建调整与平衡性改动。', score: 0.82 },
    { doc: 'FAQ.md', text: '版本检查默认每 30 分钟执行一次，可在插件配置里修改间隔，最小 5 分钟。', score: 0.64 },
    { doc: 'changelog.md', text: '1.7.1 修复了基建排班在跨天时的计算错误，并补上了预下载提示。', score: 0.41 }
  ];
  return `<ul class="kbresults">${items.map((r) => `
    <li class="kbresult">
      <div class="kbresult__top"><span>${r.doc}</span><span>${r.score.toFixed(2)}</span></div>
      <p class="kbresult__text">${r.text}</p>
      <div class="kbresult__bar"><span style="width:${Math.round(r.score * 100)}%"></span></div>
    </li>`).join('')}</ul>`;
}

function runKbSearch() {
  const box = $('#kbResults');
  if (!box) return;
  const q = ($('#kbQuery')?.value || '').trim();
  if (!q) { toast('先输入要检索的内容'); return; }
  box.innerHTML = '<p class="hint">检索中…</p>';
  setTimeout(() => { box.innerHTML = kbResultsHTML(); }, 450);
}

/* ---------- chat attachments ---------- */

function renderAttachChip() {
  const chip = $('#attachChip');
  const a = state.chat.attachment;
  if (!chip) return;
  if (!a) { chip.hidden = true; return; }
  chip.hidden = false;
  const image = isImage(a.name);
  const thumb = $('#attachThumb');
  thumb.hidden = !image;
  if (image) thumb.src = IMG_URI;
  $('#attachExt').hidden = image;
  $('#attachExt').textContent = a.ext;
  $('#attachName').textContent = a.name;
  $('#attachMeta').textContent = a.status === 'ready' ? a.size : `上传中 ${Math.round(a.progress)}%`;
  $('#attachFill').style.width = `${a.progress}%`;
  chip.classList.toggle('is-uploading', a.status !== 'ready');
}

function renderReplyChip() {
  const chip = $('#replyChip');
  const r = state.chat.reply;
  if (!chip) return;
  chip.hidden = !r;
  if (!r) return;
  $('#replyWho').textContent = `回复 ${r.name}`;
  $('#replyText').textContent = (r.text || '').slice(0, 60);
}

function sheetMsg(mi) {
  const m = activeSession().messages[mi];
  if (!m) return;
  const isLast = mi === activeSession().messages.length - 1;
  openSheet({
    kicker: 'MESSAGE',
    title: '消息操作',
    body: `<ul class="picklist">
      <li><button class="pickrow" data-msg-act="reply" data-mi="${mi}"><span><b>回复</b><small>引用这条消息</small></span><span class="arrow">›</span></button></li>
      <li><button class="pickrow" data-msg-act="copy" data-mi="${mi}"><span><b>复制</b><small>复制正文到剪贴板</small></span><span class="arrow">›</span></button></li>
      ${m.role === 'ai' && isLast ? `<li><button class="pickrow" data-msg-act="regen" data-mi="${mi}"><span><b>重新生成</b><small>替换这条回复</small></span><span class="arrow">›</span></button></li>` : ''}
    </ul>`
  });
}

function clearAttachment() {
  clearInterval(state.chat.attachTimer);
  state.chat.attachment = null;
  renderAttachChip();
}

function attachFile(file) {
  closeSheet();
  clearInterval(state.chat.attachTimer);
  state.chat.attachment = {
    name: file.name,
    size: file.size,
    ext: file.name.includes('.') ? file.name.split('.').pop().toUpperCase() : 'FILE',
    status: 'uploading',
    progress: 0
  };
  renderAttachChip();
  state.chat.attachTimer = setInterval(() => {
    const a = state.chat.attachment;
    if (!a) { clearInterval(state.chat.attachTimer); return; }
    a.progress = Math.min(100, a.progress + 12 + Math.random() * 10);
    if (a.progress >= 100) {
      a.progress = 100;
      a.status = 'ready';
      clearInterval(state.chat.attachTimer);
    }
    renderAttachChip();
  }, 120);
}

function sheetAttach() {
  const rows = state.files.map((f) => `
    <li><button class="pickrow" data-attach="${f.id}">
      <span><b>${f.name}</b><small>${f.size} · ${f.time}</small></span>
      <span class="arrow">›</span>
    </button></li>`).join('');
  openSheet({
    kicker: 'ATTACH / WORKSPACE',
    title: '添加附件',
    body: `<p class="hint">从工作区选，或模拟一次本机文件上传；走 /api/v1/files/upload/{init,chunk,complete}。</p>
      <ul class="picklist">${rows}</ul>`,
    foot: `<button class="btn btn--ghost" data-act="close-sheet">取消</button>
           <button class="btn btn--primary" data-act="attach-device">从设备选择</button>`
  });
}

function sheetUnlock() {
  if (canAdmin()) { toast('当前连接已具备管理员会话'); return; }
  openSheet({
    kicker: 'ADMIN SESSION',
    title: '建立管理员会话',
    body: `<p class="hint">更新、日志、备份、任务、知识库与运行统计需要 system / kb 权限，API Key 不覆盖。这里只保存 JWT，不保存密码。</p>
      <label class="field"><span>用户名</span><input id="admUser" value="astrbot" autocomplete="username"></label>
      <label class="field"><span>密码</span><input id="admPass" type="password" placeholder="输入密码" autocomplete="current-password"></label>
      <label class="field"><span>两步验证码</span><input id="admTotp" inputmode="numeric" placeholder="6 位数字" autocomplete="one-time-code"></label>
      <label class="field field--inline"><span>记住此设备</span><button class="statebtn" role="switch" aria-checked="true" data-cfg="remember" aria-label="记住此设备"></button></label>`,
    foot: `<button class="btn btn--ghost" data-act="close-sheet">取消</button>
           <button class="btn btn--primary" data-act="admin-login">登录</button>`
  });
}

function adminLogin(btn) {
  const user = ($('#admUser')?.value || '').trim();
  const pass = $('#admPass')?.value || '';
  if (!user || !pass) { toast('请填写用户名与密码'); return; }
  if (btn) btn.disabled = true;
  setTimeout(() => {
    active().auth.admin = true;
    closeSheet();
    renderAll();
    if (!$('#logSheet').hidden) openLog();
    toast('管理员会话已建立');
  }, 700);
}

/* ---------- chat sheets ---------- */

function sheetChatConfig() {
  const rows = state.chatConfigs.map((c) => `
    <li><button class="pickrow" data-config="${c.id}">
      <span><b>${c.model}</b><small>人格 · ${c.persona}</small></span>
      <span class="arrow">${c.id === state.chat.configId ? '<span class="tag tag--signal">当前</span>' : ''}</span>
    </button></li>`).join('');
  openSheet({
    kicker: 'CHAT / CONFIG',
    title: '对话配置',
    body: `<p class="hint">配置 = 模型 + 人格的组合，对应 /chat/configs 与 /config-profiles。</p>
      <ul class="picklist">${rows}</ul>`
  });
}

function sheetSessions() {
  const list = state.chat.sessions.map((s) => `
    <li class="sessitem">
      <button class="pickrow" data-session="${s.id}">
        <span><b>${s.code} · ${s.name}</b><small>${s.messages.length} 条 · 上下文 ${s.ctx}%</small></span>
        <span class="arrow">${s.id === state.chat.activeId ? '<span class="tag tag--signal">ACTIVE</span>' : ''}</span>
      </button>
      <button class="sessmore" data-session-menu="${s.id}" aria-label="${s.name} 更多操作">⋯</button>
    </li>`).join('');
  openSheet({
    kicker: 'CHATUI / SESSIONS',
    title: '会话',
    body: `<div class="searchbox"><input id="sessQuery" placeholder="搜索会话…" autocomplete="off" aria-label="搜索会话"></div>
      <ul class="picklist" id="sessList">${list}</ul>`,
    foot: `<button class="btn btn--ghost" data-act="close-sheet">关闭</button>
           <button class="btn btn--primary" data-act="session-new">新建会话</button>`
  });
  $('#sessQuery').addEventListener('input', () => {
    const q = $('#sessQuery').value.trim().toLowerCase();
    $$('#sessList .sessitem').forEach((el) => {
      el.hidden = !!q && !el.textContent.toLowerCase().includes(q);
    });
  });
}

function sheetSessionMenu(id) {
  const s = state.chat.sessions.find((x) => x.id === id);
  if (!s) return;
  openSheet({
    kicker: 'SESSION',
    title: s.name,
    body: `<ul class="picklist">
      <li><button class="pickrow" data-sess-act="rename" data-id="${id}"><span><b>重命名</b><small>${s.code}</small></span><span class="arrow">›</span></button></li>
      <li><button class="pickrow" data-sess-act="delete" data-id="${id}"><span><b>删除会话</b><small>不可恢复</small></span><span class="arrow">›</span></button></li>
    </ul>`
  });
}

function sheetSessionRename(id) {
  const s = state.chat.sessions.find((x) => x.id === id);
  if (!s) return;
  openSheet({
    kicker: 'SESSION / RENAME',
    title: '重命名会话',
    body: `<label class="field"><span>名称</span><input id="sessName" value="${escapeHTML(s.name)}" autocomplete="off"></label>`,
    foot: `<button class="btn btn--ghost" data-act="close-sheet">取消</button>
           <button class="btn btn--primary" data-act="session-save" data-id="${id}">保存</button>`
  });
}

function createSession() {
  const n = state.chat.sessions.length + 41;
  const s = { id: `s${Date.now()}`, code: `#${n}`, name: '新会话', ctx: 0, messages: [] };
  state.chat.sessions.push(s);
  state.chat.activeId = s.id;
  closeSheet();
  renderChat();
  toast(`已新建 ${s.code}`);
}

function sheetPushIm() {
  const list = IM_TARGETS.map((t) => `
    <li><button class="pickrow" data-im="${t.id}">
      <span><b>${t.name}</b><small>${t.type}</small></span><span class="arrow">›</span>
    </button></li>`).join('');
  openSheet({
    kicker: 'IM PUSH',
    title: '发到平台',
    body: `<p class="hint">把输入框内容作为机器人消息发送，走 <code>/api/v1/im/messages</code>。</p>
      <ul class="picklist">${list}</ul>`
  });
}

/* ---------- updates flow ---------- */

let updateTimer = null;

function applyUpdate(version) {
  const p = active();
  const target = version || state.pickedRelease || p.latest;
  const bar = $('#updateBar');
  const fill = $('#progressFill');
  const pct = $('#taskPct');
  const step = $('#taskStep');
  const taskId = Math.random().toString(16).slice(2, 8);
  $('#taskId').textContent = taskId;
  bar.hidden = false;
  fill.style.width = '0%';
  pct.textContent = '0%';
  step.textContent = '下载 core 包…';
  const steps = [
    [18, `下载 core 包 ${target}`],
    [46, '校验 SHA256 · 备份当前版本'],
    [62, '替换源码与依赖'],
    [84, '重启服务 · 健康检查'],
    [100, '完成 · 已回滚保护开启']
  ];
  let i = 0;
  clearInterval(updateTimer);
  updateTimer = setInterval(() => {
    const [value, label] = steps[Math.min(i, steps.length - 1)];
    fill.style.width = value + '%';
    pct.textContent = value + '%';
    step.textContent = `${label} · 任务 ${taskId}`;
    if (value >= 100) {
      clearInterval(updateTimer);
      setTimeout(() => {
        p.core = target;
        state.pickedRelease = null;
        bar.hidden = true;
        renderAll();
        toast(`${p.code} 已更新到 ${p.core}`);
      }, 500);
    }
    i++;
  }, 900);
}

/* ---------- logs ---------- */

function logLine(level, tag, message, at) {
  const d = at || new Date();
  const t = `${pad2(d.getHours())}:${pad2(d.getMinutes())}:${pad2(d.getSeconds())}`;
  const cls = level === 'WARN' ? 'logline--warn' : level === 'ERR' ? 'logline--err' : '';
  const li = document.createElement('li');
  li.className = `logline ${cls}`;
  li.dataset.level = level.toLowerCase();
  li.innerHTML = `<span class="logline__t">${t}</span><span class="logline__l">${level}</span><span class="logline__m">[${tag}] ${message}</span>`;
  $('#logLines').appendChild(li);
  if ($('#logLines').children.length > 200) $('#logLines').firstElementChild.remove();
  if (state.live) $('#logLines').scrollTop = $('#logLines').scrollHeight;
  $('#logCount').textContent = `${$('#logLines').children.length} 条`;
  applyLogFilter();
}

function seedLogs() {
  $('#logLines').innerHTML = '';
  $('#logCode').textContent = active().code;
  const base = Date.now();
  logSeed.forEach(([lvl, tag, msg], i) => {
    logLine(lvl, tag, msg, new Date(base - (logSeed.length - i) * 9000));
  });
}

function applyLogFilter() {
  $$('#logLines .logline').forEach((el) => {
    const show = state.level === 'all' || el.dataset.level === state.level;
    el.style.display = show ? '' : 'none';
  });
}

function openLog() {
  const admin = canAdmin();
  const sheet = $('#logSheet');
  sheet.classList.toggle('is-locked', !admin);
  $('#logLocked').hidden = admin;
  sheet.hidden = false;
  if (!admin) {
    $('#logLocked').innerHTML = lockedBlock('日志需要管理员会话', 'logs 属于 system scope，开发者 API Key 无法调用。');
    $('#logState').textContent = 'LOCKED · 需要管理员会话';
    return;
  }
  seedLogs();
  state.live = true;
  const toggle = $('[data-act="toggle-live"]');
  toggle.textContent = '暂停';
  toggle.setAttribute('aria-pressed', 'true');
  $('#logState').textContent = 'LIVE · 自动滚动';
}

function closeLog() {
  $('#logSheet').hidden = true;
}

/* ---------- events ---------- */

function bind() {
  $$('.dock__btn').forEach((b) => b.addEventListener('click', () => switchTab(b.dataset.tab)));

  $('#connChip').addEventListener('click', sheetConnections);

  $('#themeBtn').addEventListener('click', () => {
    const next = document.documentElement.dataset.theme === 'dark' ? 'light' : 'dark';
    setTheme(next);
  });

  document.addEventListener('click', (e) => {
    const themeChip = e.target.closest('[data-app-theme]');
    if (themeChip) {
      const mode = themeChip.dataset.appTheme;
      if (mode === 'system') {
        try { localStorage.removeItem('astrbot-theme'); } catch { /* ignore */ }
        setTheme(matchMedia('(prefers-color-scheme: dark)').matches ? 'dark' : 'light', false);
      } else {
        setTheme(mode);
      }
      updateAppThemeChips();
      return;
    }
    const appToggle = e.target.closest('[data-app-toggle]');
    if (appToggle) {
      const next = appToggle.getAttribute('aria-checked') !== 'true';
      appToggle.setAttribute('aria-checked', String(next));
      toast(`${appToggle.dataset.appToggle === 'notify' ? '通知' : '触感反馈'}已${next ? '开启' : '关闭'}`);
    }
  });

  $('#connList').addEventListener('click', (e) => {
    const edit = e.target.closest('[data-conn-edit]');
    if (edit) { sheetConnForm(edit.dataset.connEdit); return; }
    const btn = e.target.closest('[data-conn]') || e.target.closest('.conn')?.querySelector('[data-conn]');
    if (!btn) return;
    state.activeId = btn.dataset.conn;
    renderAll();
    toast(`已切换到 ${active().code}`);
  });

  $('#adapterList').addEventListener('click', (e) => {
    const sw = e.target.closest('[data-adapter]');
    if (!sw) return;
    const p = active();
    const a = p.adapters.find((x) => x.id === sw.dataset.adapter);
    if (!a) return;
    a.enabled = !a.enabled;
    if (a.enabled && a.status === 'off') a.status = 'online';
    if (!a.enabled) a.status = 'off';
    sw.setAttribute('aria-checked', String(a.enabled));
    renderDeck();
    renderAdapters();
    toast(`${a.name} 已${a.enabled ? '启用' : '停用'}`);
  });

  $('#pluginList').addEventListener('click', (e) => {
    const sw = e.target.closest('[data-plugin]');
    if (sw) {
      const p = state.plugins.find((x) => x.id === sw.dataset.plugin);
      if (!p) return;
      p.on = !p.on;
      if (p.on) p.failed = false;
      sw.setAttribute('aria-checked', String(p.on));
      renderPlugins();
      toast(`${p.label} 已${p.on ? '启用' : '停用'}`);
      return;
    }
    const open = e.target.closest('[data-plugin-open]');
    if (open) sheetPlugin(open.dataset.pluginOpen);
  });

  $('#kbList').addEventListener('click', (e) => {
    const row = e.target.closest('[data-kb]');
    if (!row) return;
    const k = state.kbs.find((x) => x.id === row.dataset.kb);
    if (k) sheetKbSearch(k);
  });

  $('#taskList').addEventListener('click', (e) => {
    const sw = e.target.closest('[data-task-toggle]');
    if (sw) {
      const t = state.tasks.find((x) => x.id === sw.dataset.taskToggle);
      if (!t) return;
      t.enabled = !t.enabled;
      t.last = t.enabled ? '等待下次执行' : '已暂停';
      t.next = t.enabled ? t.next : '—';
      toast(`${t.name} 已${t.enabled ? '启用' : '暂停'}`);
      renderTasks();
      return;
    }
    const row = e.target.closest('[data-task]');
    if (row) sheetTask(row.dataset.task);
  });

  $('#noticeList').addEventListener('click', (e) => {
    const row = e.target.closest('[data-notice-open]');
    if (!row) return;
    const n = state.notices.find((x) => x.id === row.dataset.noticeOpen);
    if (!n) return;
    n.read = true;
    renderNotices();
    closeNotices();
    if (n.goto) switchTab(n.goto);
  });

  $('#backupList').addEventListener('click', (e) => {
    const row = e.target.closest('[data-backup]');
    if (row) sheetBackup(row.dataset.backup);
  });

  $('#personaList').addEventListener('click', (e) => {
    const row = e.target.closest('[data-persona]');
    if (row) sheetPersona(row.dataset.persona);
  });

  $('#msgList').addEventListener('click', (e) => {
    const more = e.target.closest('[data-msg-more]');
    if (more) {
      sheetMsg(Number(more.dataset.msgMore));
      return;
    }
    const think = e.target.closest('[data-think]');
    if (think) {
      const m = activeSession().messages[Number(think.dataset.think)];
      if (m) { m.thinkOpen = !m.thinkOpen; renderChat(); }
      return;
    }
    const tool = e.target.closest('[data-tool]');
    if (tool) {
      const [mi, ti] = tool.dataset.tool.split(':').map(Number);
      const m = activeSession().messages[mi];
      const t = m && m.tools ? m.tools[ti] : null;
      if (t) { t.open = !t.open; renderChat(); }
    }
  });

  $('#marketList').addEventListener('click', (e) => {
    const btn = e.target.closest('[data-install]');
    if (btn) installMarketPlugin(btn.dataset.install);
  });

  $('#marketQuery').addEventListener('input', renderMarket);

  $$('[data-notice]').forEach((chip) => chip.addEventListener('click', () => {
    state.noticeFilter = chip.dataset.notice;
    $$('[data-notice]').forEach((b) => {
      const on = b === chip;
      b.classList.toggle('is-on', on);
      b.setAttribute('aria-pressed', String(on));
    });
    renderNotices();
  }));

  $('#sourceList').addEventListener('click', (e) => {
    const row = e.target.closest('[data-source]');
    if (row) openProvider(row.dataset.source);
  });

  document.addEventListener('click', (e) => {
    const sw = e.target.closest('[data-model-toggle]');
    if (sw) {
      const p = state.providers.find((x) => x.id === sw.dataset.modelToggle);
      if (p) {
        p.enabled = !p.enabled;
        sw.setAttribute('aria-checked', String(p.enabled));
        toast(`${p.name} 已${p.enabled ? '启用' : '停用'}`);
      }
      return;
    }
    const edit = e.target.closest('[data-model-edit]');
    if (edit) sheetModel(edit.dataset.modelEdit);
    const sheetSw = e.target.closest('[data-plugin-toggle-sheet]');
    if (sheetSw) {
      const p = state.plugins.find((x) => x.id === sheetSw.dataset.pluginToggleSheet);
      if (p) {
        p.on = !p.on;
        if (p.on) p.failed = false;
        renderPlugins();
        sheetPlugin(p.id);
        toast(`${p.label} 已${p.on ? '启用' : '停用'}`);
      }
      return;
    }

    const test = e.target.closest('[data-model-test]');
    if (test) {
      const p = state.providers.find((x) => x.id === test.dataset.modelTest);
      if (p) toast(`${p.name} 测试通过 · 320ms`);
    }
  });

  $('#mcpList').addEventListener('click', (e) => {
    const sw = e.target.closest('[data-mcp]');
    if (!sw) return;
    const m = state.mcp.find((x) => x.id === sw.dataset.mcp);
    if (!m) return;
    m.enabled = !m.enabled;
    sw.setAttribute('aria-checked', String(m.enabled));
    toast(`${m.name} 已${m.enabled ? '启用' : '停用'}`);
  });

  $('#skillList').addEventListener('click', (e) => {
    const sw = e.target.closest('[data-skill]');
    if (!sw) return;
    const s = state.skills.find((x) => x.id === sw.dataset.skill);
    if (!s) return;
    s.enabled = !s.enabled;
    sw.setAttribute('aria-checked', String(s.enabled));
    toast(`${s.name} 已${s.enabled ? '启用' : '停用'}`);
  });

  document.addEventListener('click', (e) => {
    const cat = e.target.closest('[data-market-cat]');
    if (cat) { state.marketCat = cat.dataset.marketCat; renderMarket(); return; }

    const taskSw = e.target.closest('[data-task-enabled]');
    if (taskSw) {
      state.taskEnabledDraft = !state.taskEnabledDraft;
      taskSw.setAttribute('aria-checked', String(state.taskEnabledDraft));
      return;
    }

    const btab = e.target.closest('[data-behavior-tab]');
    if (btab) {
      state.behaviorTab = btab.dataset.behaviorTab;
      $$('#behaviorTabs .chip').forEach((b) => b.classList.toggle('is-on', b === btab));
      renderBehavior();
      return;
    }
    const bstat = e.target.closest('[data-behavior-status]');
    if (bstat) {
      state.behaviorStatus = bstat.dataset.behaviorStatus;
      $$('#behaviorFilter .chip').forEach((b) => b.classList.toggle('is-on', b === bstat));
      renderBehavior();
      return;
    }
    const btg = e.target.closest('[data-behavior-toggle]');
    if (btg) {
      const id = btg.dataset.behaviorToggle;
      const r = [...state.commands, ...state.tools].find((x) => x.id === id);
      if (r) {
        r.enabled = !r.enabled;
        closeSheet();
        renderBehavior();
        toast(`${r.name} 已${r.enabled ? '启用' : '停用'}`);
      }
      return;
    }
    const bedit = e.target.closest('[data-behavior-edit]');
    if (bedit) { sheetBehavior(bedit.dataset.behaviorEdit); return; }

    const ag = e.target.closest('[data-agent-edit]');
    if (ag) { sheetAgent(ag.dataset.agentEdit); return; }

    const t2iAct = e.target.closest('[data-t2i-activate]');
    if (t2iAct) {
      state.t2i.forEach((t) => { t.active = t.id === t2iAct.dataset.t2iActivate; });
      renderProviders();
      toast('已切换生图模板');
      return;
    }
    const t2iSet = e.target.closest('[data-t2i-set]');
    if (t2iSet) {
      state.t2i.forEach((t) => { t.active = t.id === t2iSet.dataset.t2iSet; });
      closeSheet();
      renderProviders();
      toast('已切换生图模板');
      return;
    }
    const t2iEdit = e.target.closest('[data-t2i-edit]');
    if (t2iEdit) { sheetT2i(t2iEdit.dataset.t2iEdit); return; }

    const ps = e.target.closest('[data-plugin-source]');
    if (ps) { sheetPluginSource(ps.dataset.pluginSource); return; }

    const hist = e.target.closest('[data-history]');
    if (hist) {
      const h = state.history.find((x) => x.id === hist.dataset.history);
      switchTab('chat');
      toast(h ? `继续：${h.title}` : '已打开会话');
      return;
    }

    const adEdit = e.target.closest('[data-adapter-edit]');
    if (adEdit) { sheetAdapter(adEdit.dataset.adapterEdit); return; }
    const adSw = e.target.closest('[data-adapter-sheet-toggle]');
    if (adSw) {
      const p = active();
      const a = p.adapters.find((x) => x.id === adSw.dataset.adapterSheetToggle);
      if (a) {
        a.enabled = !a.enabled;
        a.status = a.enabled ? 'online' : 'off';
        renderAdapters();
        renderDeck();
        sheetAdapter(a.id);
        toast(`${a.name} 已${a.enabled ? '启用' : '停用'}`);
      }
      return;
    }

    const tpl = e.target.closest('[data-provider-template]');
    if (tpl) {
      const t = state.providerTemplates.find((x) => x.id === tpl.dataset.providerTemplate);
      if (t) sheetSource(null, t);
      return;
    }

    const mcpEdit = e.target.closest('[data-mcp-edit]');
    if (mcpEdit) { sheetMcpEdit(mcpEdit.dataset.mcpEdit); return; }

    const t2iOpen = e.target.closest('[data-t2i-open]');
    if (t2iOpen) { openT2i(t2iOpen.dataset.t2iOpen); return; }

    const bind = e.target.closest('[data-plugin-source-bind]');
    if (bind) {
      const [pid, name] = bind.dataset.pluginSourceBind.split('|');
      const p = state.plugins.find((x) => x.id === pid);
      if (p) {
        p.source = name;
        closeSheet();
        renderPlugins();
        toast(`更新源已绑定：${name}`);
      }
      return;
    }

    const chg = e.target.closest('[data-changelog]');
    if (chg) { sheetChangelog(chg.dataset.changelog); }
  });

  $('#t2iFile')?.addEventListener('change', (e) => {
    const f = e.target.files?.[0];
    if (!f) return;
    const r = new FileReader();
    r.onload = () => {
      const ta = $('#t2iContent');
      if (ta) ta.value = String(r.result || '');
      toast(`已导入 ${f.name}`);
    };
    r.readAsText(f);
    e.target.value = '';
  });

  $('#behaviorQuery')?.addEventListener('input', renderBehavior);
  $('#providerTemplateQuery')?.addEventListener('input', renderProviderTemplates);
  $('#historyQuery')?.addEventListener('input', renderHistory);

  $('#hubList').addEventListener('click', (e) => {    const row = e.target.closest('[data-goto]');
    if (!row) return;
    const action = row.dataset.action;
    if (action === 'open-log') { openLog(); return; }
    if (action === 'open-backups') { openBackups(); return; }
    switchTab(row.dataset.goto);
  });

  $('#composer').addEventListener('submit', (e) => {
    e.preventDefault();
    if (state.chat.streaming) { stopStream(); return; }
    const input = $('#msgInput');
    const text = input.value;
    if (!text.trim()) return;
    input.value = '';
    sendChat(text);
  });

  $('#msgInput').addEventListener('keydown', (e) => {
    if (e.key === 'Enter' && !e.shiftKey) {
      e.preventDefault();
      $('#composer').requestSubmit();
    }
  });

  $('#releaseList').addEventListener('click', (e) => {
    const row = e.target.closest('[data-release]');
    if (!row || row.disabled) return;
    state.pickedRelease = row.dataset.release;
    renderUpdates();
  });

  $$('.tab').forEach((t) => t.addEventListener('click', () => {
    state.channel = t.dataset.channel;
    $$('.tab').forEach((x) => {
      const on = x === t;
      x.classList.toggle('is-on', on);
      x.setAttribute('aria-selected', String(on));
    });
    renderUpdates();
  }));

  document.addEventListener('click', (e) => {
    const act = e.target.closest('[data-act]')?.dataset.act;
    if (!act) return;
    if (act === 'add-conn') { e.preventDefault(); sheetConnForm(null); }
    if (act === 'add-adapter') sheetAddAdapter();
    if (act === 'adapter-save') {
      const id = e.target.closest('[data-act]')?.dataset.id;
      const a = active().adapters.find((x) => x.id === id);
      if (a) {
        a.name = ($('#adEditName')?.value || '').trim() || a.name;
        a.detail = ($('#adEditDetail')?.value || '').trim();
      }
      closeSheet(); renderAdapters(); renderDeck(); toast('适配器已保存');
    }
    if (act === 'adapter-delete') {
      const id = e.target.closest('[data-act]')?.dataset.id;
      const a = active().adapters.find((x) => x.id === id);
      confirmAction({
        kicker: 'CONFIRM / DELETE',
        title: `删除 ${a ? a.name : '适配器'}？`,
        body: '会从当前配置中移除该适配器，机器人将不再从该平台收发消息。',
        label: '删除',
        onConfirm: () => {
          active().adapters = active().adapters.filter((x) => x.id !== id);
          renderAdapters();
          renderDeck();
          toast('适配器已删除');
        }
      });
    }
    if (act === 'save-conn') {
      const id = e.target.closest('[data-act]')?.dataset.id;
      const name = ($('#fName')?.value || '').trim() || '新实例';
      const host = ($('#fHost')?.value || '').trim();
      if (!host) { toast('请填写地址'); return; }
      const [h, port] = host.split(':');
      const key = ($('#fKey')?.value || '').trim();
      const user = ($('#fUser')?.value || '').trim();
      const pass = $('#fPass')?.value || '';
      const old = id ? state.profiles.find((x) => x.id === id)?.auth : null;
      const hasKey = !!key || !!old?.key;
      const hasAdmin = !!pass || !!old?.admin;
      if (!hasKey && !hasAdmin) { toast('至少填 API Key，或账号 + 密码'); return; }
      if (hasAdmin && !user && !old?.username) { toast('管理员会话需要用户名'); return; }
      const auth = {
        key: hasKey,
        admin: hasAdmin,
        username: user || old?.username || undefined,
        hasPassword: !!pass || !!old?.hasPassword
      };
      if (id) {
        const p = state.profiles.find((x) => x.id === id);
        if (p) {
          p.name = name.replace(/^WF-\d+\s*·\s*/, '');
          p.host = h;
          p.port = parseInt(port || '6120', 10);
          p.auth = auth;
        }
        closeSheet(); renderAll(); toast('连接已保存');
      } else {
        const id2 = 'wf' + (state.profiles.length + 1);
        state.profiles.push({
          id: id2, code: 'WF-0' + (state.profiles.length + 1), name: name.replace(/^WF-\d+\s*·\s*/, ''),
          host: h, port: parseInt(port || '6120', 10),
          online: false, latency: null, core: '—', latest: '—',
          dashboard: '—', dashboardLatest: '—',
          plugins: 0, providers: 0, kb: 0, sessions: 0, messages: 0,
          startedAt: null, note: '未连接', adapters: [],
          auth
        });
        state.latency[id2] = [];
        closeSheet(); renderAll(); toast(`已添加 ${name}`);
      }
    }
    if (act === 'conn-delete') {
      const id = e.target.closest('[data-act]')?.dataset.id;
      const p = state.profiles.find((x) => x.id === id);
      confirmAction({
        kicker: 'CONFIRM / DELETE',
        title: `删除 ${p ? p.name : '连接'}？`,
        body: '会移除本机保存的凭据，不影响服务器。',
        label: '删除',
        onConfirm: () => {
          state.profiles = state.profiles.filter((x) => x.id !== id);
          if (state.activeId === id) state.activeId = state.profiles[0]?.id;
          renderAll();
          toast('连接已删除');
        }
      });
    }
    if (act === 'save-adapter') {
      const type = e.target.closest('[data-type]').dataset.type;
      const p = active();
      const nameField = $('[data-k="name"]');
      p.adapters.push({
        id: 'a' + Date.now(),
        type,
        name: nameField?.value.trim() || type.toUpperCase(),
        enabled: true, status: 'online'
      });
      closeSheet(); renderAll(); toast('适配器已接入');
    }
    if (act === 'check-updates') { toast('正在检查远端 release…'); setTimeout(() => toast(`${active().code}：1 个新版本可用`), 900); }
    if (act === 'reload-plugins') {
      const btn = e.target.closest('[data-act]');
      btn.disabled = true;
      toast('正在重载 14 个插件…');
      setTimeout(() => { btn.disabled = false; toast('插件重载完成'); }, 1400);
    }
    if (act === 'apply-update') confirmUpdate();
    if (act === 'confirm-update') { closeSheet(); applyUpdate(state.pickedRelease); }
    if (act === 'confirm-run') {
      const fn = pendingConfirm;
      pendingConfirm = null;
      closeSheet();
      if (fn) fn();
    }
    if (act === 'attach') sheetAttach();
    if (act === 'attach-clear') clearAttachment();
    if (act === 'attach-device') {
      const d = new Date();
      const f = { id: `f${Date.now()}`, name: `screenshot-${pad2(d.getHours())}${pad2(d.getMinutes())}.png`, size: '620 KB', time: '刚刚' };
      state.files.unshift(f);
          attachFile(f);
    }
    if (act === 'pick-session') sheetSessions();
    if (act === 'push-im') sheetPushIm();
    if (act === 'regenerate') regenerate();
    if (act === 'plugins-more') toast('共 14 个插件，当前展示 6 个');
    if (act === 'kb-new') toast('新建知识库：POST /api/v1/knowledge-bases');
    if (act === 'close-webview') closePluginView();
    if (act === 'reload-webview') {
      if (currentView) openPluginView(currentView[0], currentView[1]);
      toast('页面已刷新');
    }
    if (act === 'plugin-config') {
      const id = e.target.closest('[data-act]')?.dataset.id;
      const p = state.plugins.find((x) => x.id === id);
      if (p) sheetPluginConfig(p);
    }
    if (act === 'plugin-reload') toast('插件已重载');
    if (act === 'plugin-save') {
      const id = e.target.closest('[data-act]')?.dataset.id;
      const p = state.plugins.find((x) => x.id === id);
      if (p) savePluginConfig(p);
    }
    if (act === 'kb-search') runKbSearch();
    if (act === 'open-notices') openNotices();
    if (act === 'close-notices') closeNotices();
    if (act === 'read-all') {
      state.notices.forEach((n) => { n.read = true; });
      renderNotices();
      toast('已全部标记为已读');
    }
    if (act === 'task-new') toast('新建任务：POST /api/v1/cron');
    if (act === 'task-run') toast('已触发，任务开始运行');
    if (act === 'task-edit') openTaskEdit(e.target.closest('[data-act]')?.dataset.id);
    if (act === 'back-tasks') switchTab('tasks');
    if (act === 'task-save') {
      const t = state.tasks.find((x) => x.id === state.taskId);
      if (!t) return;
      const cron = ($('#taskCron')?.value || '').trim();
      if (!/^\S+\s+\S+\s+\S+\s+\S+\s+\S+$/.test(cron)) {
        const hint = $('#taskCronHint');
        hint.textContent = 'cron 需要 5 段，例如 0 18 * * 1。';
        hint.classList.add('is-err');
        return;
      }
      t.name = ($('#taskName')?.value || '').trim() || t.name;
      t.cron = cron;
      t.timezone = $('#taskTz')?.value || t.timezone;
      t.session = ($('#taskSession')?.value || '').trim();
      t.persona = $('#taskPersona')?.value || t.persona;
      t.provider = $('#taskProvider')?.value || t.provider;
      t.note = ($('#taskNote')?.value || '').trim();
      t.enabled = !!state.taskEnabledDraft;
      renderTasks();
      switchTab('tasks');
      toast('任务已保存');
    }
    if (act === 'task-delete') {
      const t = state.tasks.find((x) => x.id === state.taskId);
      confirmAction({
        kicker: 'CONFIRM / DELETE',
        title: `删除 ${t ? t.name : '任务'}？`,
        body: '任务会从服务端调度中移除，不可恢复。',
        label: '删除',
        onConfirm: () => { state.tasks = state.tasks.filter((x) => x.id !== state.taskId); renderTasks(); switchTab('tasks'); toast('任务已删除'); }
      });
    }
    if (act === 'session-new') createSession();
    if (act === 'pick-config') sheetChatConfig();
    if (act === 'session-save') {
      const id = e.target.closest('[data-act]')?.dataset.id;
      const name = ($('#sessName')?.value || '').trim() || '未命名会话';
      const s = state.chat.sessions.find((x) => x.id === id);
      if (s) s.name = name;
      closeSheet();
      renderChat();
      toast('会话已重命名');
    }
    if (act === 'reply-clear') {
      state.chat.reply = null;
      renderReplyChip();
    }
    if (act === 'source-new') openProviderNew();
    if (act === 'provider-new') sheetProvider();
    if (act === 'back-providers') switchTab('providers');
    if (act === 'provider-test') toast('连接测试通过 · 200 OK');
    if (act === 'provider-pull') pullModels();
    if (act === 'provider-save-config') {
      const s = state.providerSources.find((x) => x.id === state.providerId);
      if (!s) return;
      const name = ($('#pvdName')?.value || '').trim() || s.name;
      const base = ($('#pvdBase')?.value || '').trim();
      const type = $('#pvdType')?.value || s.type;
      const oldName = s.name;
      s.name = name;
      s.base = base;
      s.type = type;
      if (oldName !== name) state.providers.forEach((p) => { if (p.source === oldName) p.source = name; });
      renderProviders();
      renderProviderDetail();
      renderHub();
      toast('提供源配置已保存');
    }
    if (act === 'provider-delete') {
      const s = state.providerSources.find((x) => x.id === state.providerId);
      if (!s) return;
      state.providers = state.providers.filter((p) => p.source !== s.name);
      state.providerSources = state.providerSources.filter((x) => x.id !== s.id);
      state.providerId = state.providerSources[0]?.id || null;
      switchTab('providers');
      renderProviders();
      renderHub();
      toast('提供源已删除');
    }
    if (act === 'model-save') {
      const id = e.target.closest('[data-act]')?.dataset.id;
      const p = state.providers.find((x) => x.id === id);
      if (p) {
        p.name = ($('#mdName')?.value || '').trim() || p.name;
        p.type = $('#mdType')?.value || p.type;
      }
      closeSheet();
      renderProviderDetail();
      renderHub();
      toast('模型已保存');
    }
    if (act === 'mcp-edit-save') {
      const id = e.target.closest('[data-act]')?.dataset.id;
      const m = state.mcp.find((x) => x.id === id);
      if (m) {
        m.name = ($('#mcpEditName')?.value || '').trim() || m.name;
        m.transport = $('#mcpEditTransport')?.value || m.transport;
        m.command = ($('#mcpEditCommand')?.value || '').trim();
        m.url = ($('#mcpEditUrl')?.value || '').trim();
      }
      closeSheet(); renderMcp(); toast('MCP 服务器已保存');
    }
    if (act === 'mcp-edit-delete') {
      const id = e.target.closest('[data-act]')?.dataset.id;
      const m = state.mcp.find((x) => x.id === id);
      confirmAction({
        kicker: 'CONFIRM / DELETE',
        title: `删除 ${m ? m.name : 'MCP 服务器'}？`,
        body: '会从当前配置中移除该服务器。',
        label: '删除',
        onConfirm: () => { state.mcp = state.mcp.filter((x) => x.id !== id); renderMcp(); toast('MCP 服务器已删除'); }
      });
    }
    if (act === 'mcp-new') sheetMcp();
    if (act === 'skill-new') toast('安装 Skill：POST /api/v1/skills/install');
    if (act === 'source-save') {
      const id = e.target.closest('[data-act]')?.dataset.id;
      const name = ($('#srcName')?.value || '').trim() || '未命名来源';
      const base = ($('#srcBase')?.value || '').trim();
      const type = $('#srcType')?.value || 'chat';
      let newId = null;
      if (id) {
        const s = state.providerSources.find((x) => x.id === id);
        if (s) { s.name = name; s.base = base; s.type = type; }
      } else {
        newId = `ps${Date.now()}`;
        state.providerSources.push({ id: newId, name, base, type, models: 0 });
      }
      closeSheet();
      renderProviders();
      renderHub();
      if (!id && newId) openProvider(newId);
      toast('提供源已保存');
    }
    if (act === 'provider-save') {
      const name = ($('#prvName')?.value || '').trim() || '未命名模型';
      const source = $('#prvSource')?.value || '';
      const type = $('#prvType')?.value || 'chat';
      state.providers.push({ id: `pr${Date.now()}`, name, source, type, enabled: true });
      closeSheet(); renderProviders(); renderHub(); toast('模型已添加');
    }
    if (act === 'mcp-save') {
      const name = ($('#mcpName')?.value || '').trim() || 'mcp';
      const transport = $('#mcpTransport')?.value || 'stdio';
      state.mcp.push({ id: `mc${Date.now()}`, name, transport, tools: 0, enabled: true });
      closeSheet(); renderMcp(); renderHub(); toast('MCP 服务器已添加');
    }
    if (act === 'open-history') switchTab('history');
    if (act === 'open-about') { updateAppThemeChips(); switchTab('about'); }
    if (act === 'back-settings') switchTab('links');
    if (act === 'check-app-update') toast('已是最新 v0.1.0 · 2026-12-07');
    if (act === 'app-releases') toast('打开 GitHub Releases');
    if (act === 'back-chat') switchTab('chat');
    if (act === 'plugin-source-new') sheetPluginSource(null);
    if (act === 'plugin-source-save') {
      const id = e.target.closest('[data-act]')?.dataset.id;
      const name = ($('#psName')?.value || '').trim() || '未命名源';
      const url = ($('#psUrl')?.value || '').trim();
      if (id) {
        const s = state.pluginSources.find((x) => x.id === id);
        if (s) { s.name = name; s.url = url; }
      } else {
        state.pluginSources.push({ id: `src${Date.now()}`, name, url, official: false });
      }
      closeSheet(); renderPluginSources(); renderHub(); toast('插件源已保存');
    }
    if (act === 'plugin-source-delete') {
      const id = e.target.closest('[data-act]')?.dataset.id;
      state.pluginSources = state.pluginSources.filter((x) => x.id !== id);
      closeSheet(); renderPluginSources(); toast('插件源已删除');
    }
    if (act === 'agent-new') sheetAgent(null);
    if (act === 'agent-save') {
      const id = e.target.closest('[data-act]')?.dataset.id;
      const name = ($('#agName')?.value || '').trim() || '未命名 Agent';
      const model = $('#agModel')?.value || '';
      const persona = $('#agPersona')?.value || '';
      if (id) {
        const a = state.agents.find((x) => x.id === id);
        if (a) { a.name = name; a.model = model; a.persona = persona; }
      } else {
        state.agents.push({ id: `ag${Date.now()}`, name, model, persona, tools: 0, isDefault: false });
      }
      closeSheet(); renderProviders(); renderHub(); toast('Agent 配置已保存');
    }
    if (act === 't2i-new') sheetT2i(null);
    if (act === 't2i-save') {
      const name = ($('#t2iName')?.value || '').trim() || '新模板';
      state.t2i.push({ id: `t2i${Date.now()}`, name, active: false, updated: '今天', kind: 'HTML' });
      closeSheet(); renderProviders(); toast('模板已新增');
    }
    if (act === 'plugins-update-all') {
      const n = state.plugins.filter(pluginHasUpdate).length;
      confirmAction({ kicker: 'CONFIRM / UPDATE', title: `更新全部 ${n} 个插件？`, body: '会从各自绑定的更新源下载并替换插件文件。', label: '全部更新', onConfirm: updateAllPlugins });
    }
    if (act === 'plugin-update') {
      const id = e.target.closest('[data-act]')?.dataset.id;
      const pl = state.plugins.find((x) => x.id === id);
      confirmAction({ kicker: 'CONFIRM / UPDATE', title: `更新 ${pl ? pl.label : '插件'}？`, body: `从 ${pl ? pl.source : '当前源'} 更新到 v${pl ? pl.latest : ''}。`, label: '更新', onConfirm: () => updatePlugin(id, false) });
    }
    if (act === 'plugin-reinstall') {
      const id = e.target.closest('[data-act]')?.dataset.id;
      const pl = state.plugins.find((x) => x.id === id);
      confirmAction({ kicker: 'CONFIRM / REINSTALL', title: `强制重装 ${pl ? pl.label : '插件'}？`, body: '会删除插件目录后重新拉取，配置保留。', label: '强制重装', onConfirm: () => updatePlugin(id, true) });
    }
    if (act === 'plugin-source-pick') sheetPluginUpdateSource(e.target.closest('[data-act]')?.dataset.id);
    if (act === 'plugin-doc') openPluginDoc(e.target.closest('[data-act]')?.dataset.id);
    if (act === 'back-plugins') switchTab('plugins');
    if (act === 'plugin-upload') $('#pluginZip')?.click();
    if (act === 't2i-set-active') {
      state.t2i.forEach((t) => { t.active = t.id === state.t2iId; });
      renderProviders();
      renderT2iDetail();
      toast('已设为当前模板');
    }
    if (act === 't2i-save-content') {
      const t = state.t2i.find((x) => x.id === state.t2iId);
      if (!t) return;
      t.content = $('#t2iContent').value;
      t.updated = '今天';
      renderT2iDetail();
      renderProviders();
      toast('模板已保存');
    }
    if (act === 't2i-import') $('#t2iFile')?.click();
    if (act === 't2i-reset') {
      const t = state.t2i.find((x) => x.id === state.t2iId);
      if (!t) return;
      t.content = DEFAULT_T2I;
      t.updated = '今天';
      renderT2iDetail();
      toast('已恢复默认模板');
    }
    if (act === 't2i-delete') {
      state.t2i = state.t2i.filter((x) => x.id !== state.t2iId);
      state.t2iId = state.t2i[0]?.id;
      switchTab('providers');
      renderProviders();
      toast('模板已删除');
    }
    if (act === 'unlock-admin') sheetUnlock();
    if (act === 'back-manage') switchTab('manage');
    if (act === 'admin-login') adminLogin(e.target.closest('[data-act]'));
    if (act === 'open-backups') openBackups();
    if (act === 'open-market') openMarket();
    if (act === 'close-market') closeMarket();
    if (act === 'persona-new') sheetPersona(null);
    if (act === 'persona-save') savePersona(e.target.closest('[data-act]')?.dataset.id || '');
    if (act === 'persona-default') {
      const id = e.target.closest('[data-act]')?.dataset.id;
      state.personas.forEach((p) => { p.isDefault = p.id === id; });
      renderPersonas();
      closeSheet();
      toast('已设为默认人格');
    }
    if (act === 'close-backups') closeBackups();
    if (act === 'backup-create') {
      confirmAction({ kicker: 'CONFIRM / BACKUP', title: '立即创建备份？', body: '会打包配置与数据，不影响运行。', label: '开始备份', onConfirm: createBackup });
    }
    if (act === 'backup-export') toast('导出：GET /api/v1/backups/{filename}');
    if (act === 'backup-restore') {
      const id = e.target.closest('[data-act]')?.dataset.id;
      const b = state.backups.find((x) => x.id === id);
      confirmAction({
        kicker: 'CONFIRM / RESTORE',
        title: `恢复 ${b ? b.name : '这份备份'}？`,
        body: '会覆盖当前配置与数据，并重启实例。',
        label: '恢复',
        onConfirm: () => { closeBackups(); toast('已开始恢复，实例将重启'); }
      });
    }
    if (act === 'backup-delete') {
      const id = e.target.closest('[data-act]')?.dataset.id;
      state.backups = state.backups.filter((x) => x.id !== id);
      closeSheet();
      renderBackups();
      toast('已删除备份');
    }
    if (act === 'open-log') openLog();
    if (act === 'close-log') closeLog();
    if (act === 'toggle-live') {
      state.live = !state.live;
      const b = e.target.closest('[data-act]');
      b.textContent = state.live ? '暂停' : '继续';
      b.setAttribute('aria-pressed', String(state.live));
      $('#logState').textContent = state.live ? 'LIVE · 自动滚动' : 'PAUSED · 手动滚动';
    }
    if (act === 'close-sheet') closeSheet();
  });

  $('#sheetBody').addEventListener('click', (e) => {
    const cfgPick = e.target.closest('[data-config]')?.dataset.config;
    if (cfgPick) {
      state.chat.configId = cfgPick;
      closeSheet();
      renderChat();
      toast('已切换对话配置');
      return;
    }

    const msgActEl = e.target.closest('[data-msg-act]');
    if (msgActEl) {
      const mi = Number(msgActEl.dataset.mi);
      const m = activeSession().messages[mi];
      closeSheet();
      if (!m) return;
      const act = msgActEl.dataset.msgAct;
      if (act === 'reply') {
        state.chat.reply = { name: m.role === 'user' ? 'YOU' : 'ASTRBOT', text: m.text, time: m.time };
        renderReplyChip();
        $('#msgInput')?.focus();
      } else if (act === 'copy') {
        const p = navigator.clipboard?.writeText(m.text || m.file?.name || '');
        Promise.resolve(p).then(() => toast('已复制')).catch(() => toast('复制失败'));
      } else if (act === 'regen') {
        regenerate();
      }
      return;
    }

    const sessMore = e.target.closest('[data-session-menu]')?.dataset.sessionMenu;
    if (sessMore) {
      sheetSessionMenu(sessMore);
      return;
    }

    const sessActEl = e.target.closest('[data-sess-act]');
    if (sessActEl) {
      const id = sessActEl.dataset.id;
      if (sessActEl.dataset.sessAct === 'rename') {
        sheetSessionRename(id);
      } else if (sessActEl.dataset.sessAct === 'delete') {
        state.chat.sessions = state.chat.sessions.filter((x) => x.id !== id);
        if (state.chat.activeId === id) state.chat.activeId = state.chat.sessions[0]?.id;
        closeSheet();
        renderChat();
        toast('会话已删除');
      }
      return;
    }

    const cfgSw = e.target.closest('[data-cfg].statebtn');
    if (cfgSw) {
      cfgSw.setAttribute('aria-checked', String(cfgSw.getAttribute('aria-checked') !== 'true'));
      return;
    }
    const attachId = e.target.closest('[data-attach]')?.dataset.attach;
    if (attachId) {
      const f = state.files.find((x) => x.id === attachId);
      if (f) attachFile(f);
      return;
    }

    const sw = e.target.closest('[data-switch]');
    if (sw) {      state.activeId = sw.dataset.switch;
      closeSheet(); renderAll(); toast(`已切换到 ${active().code}`);
      return;
    }
    const type = e.target.closest('[data-type]')?.dataset.type;
    if (type) sheetAdapterForm(type);

    const sid = e.target.closest('[data-session]')?.dataset.session;
    if (sid) {
      state.chat.activeId = sid;
      clearAttachment();
      state.chat.reply = null;
      renderReplyChip();
      closeSheet();
      renderChat();
      toast(`已切换到 ${activeSession().code}`);
      return;
    }

    const im = e.target.closest('[data-im]')?.dataset.im;
    if (im) {
      const target = IM_TARGETS.find((x) => x.id === im);
      closeSheet();
      toast(`已发送到 ${target.name}`);
    }

    const viewRef = e.target.closest('[data-view]')?.dataset.view;
    if (viewRef) {
      const [pluginId, viewName] = viewRef.split(':');
      closeSheet();
      openPluginView(pluginId, viewName);
    }
  });

  $('#pluginZip')?.addEventListener('change', (e) => {
    const f = e.target.files?.[0];
    e.target.value = '';
    if (!f) return;
    confirmAction({
      kicker: 'CONFIRM / INSTALL',
      title: `安装 ${f.name}？`,
      body: '会校验 ZIP 内的 metadata.yaml，然后解压到插件目录并重载。',
      label: '安装',
      onConfirm: () => {
        toast('正在上传并校验 ZIP…');
        setTimeout(() => {
          const base = f.name.replace(/\.zip$/i, '');
          state.plugins.push({ id: `p${Date.now()}`, name: base, label: base, desc: '本地安装', ver: '0.0.0', on: true, source: '本地安装' });
          renderPlugins();
          renderHub();
          toast('插件已安装');
        }, 1200);
      }
    });
  });

  $('#sheetBackdrop').addEventListener('click', closeSheet);

  $('#sheetBody').addEventListener('keydown', (e) => {
    if (e.key === 'Enter' && e.target.id === 'kbQuery') {
      e.preventDefault();
      runKbSearch();
    }
  });

  $$('.chip').forEach((c) => c.addEventListener('click', () => {
    state.level = c.dataset.level;
    $$('.chip').forEach((x) => {
      const on = x === c;
      x.classList.toggle('is-on', on);
      x.setAttribute('aria-pressed', String(on));
    });
    applyLogFilter();
  }));

  document.addEventListener('keydown', (e) => {
    if (e.key === 'Escape') {
      if (!$('#sheet').hidden) closeSheet();
      else if (!$('#webview').hidden) closePluginView();
      else if (!$('#noticeSheet').hidden) closeNotices();
      else if (!$('#marketSheet').hidden) closeMarket();
      else if (!$('#logSheet').hidden) closeLog();
    }
  });

  $('#webviewBody').addEventListener('click', (e) => {
    const sw = e.target.closest('[data-pv-toggle]');
    if (!sw) return;
    const on = sw.getAttribute('aria-checked') === 'true';
    sw.setAttribute('aria-checked', String(!on));
  });

  // latency sampler — the app pings /health per profile every 4s
  setInterval(() => {
    const p = active();
    if (!p.online) return;
    const last = state.latency[p.id].slice(-1)[0] || p.latency;
    const next = Math.max(8, Math.min(90, last + Math.round((Math.random() - 0.5) * 12)));
    state.latency[p.id] = [...state.latency[p.id].slice(-9), next];
    p.latency = next;
    renderChip(); renderDeck();
  }, 4200);

  // uptime ticker
  setInterval(() => {
    const p = active();
    if (canAdmin() && p.online && p.startedAt) $('#uptime').textContent = fmtUptime(Date.now() - p.startedAt);
  }, 1000);

  // log stream
  setInterval(() => {
    if (state.live && !$('#logSheet').hidden) {
      const picks = [
        ['INFO', 'adapter.aiocqhttp', '收到群消息 msg=482913 · 命中 persona「终端」'],
        ['INFO', 'provider.openai', 'stream chunk 12/40 · ttft 420ms'],
        ['INFO', 'session.engine', '会话 42 上下文写入完成'],
        ['WARN', 'updates', 'ghproxy 超时，自动切换直连']
      ];
      const [l, t, m] = picks[Math.floor(Math.random() * picks.length)];
      logLine(l, t, m);
    }
  }, 2200);
}

/* ---------- theme ---------- */

function setTheme(theme, persist = true) {
  document.documentElement.dataset.theme = theme;
  const btn = $('#themeBtn');
  if (btn) {
    btn.setAttribute('aria-pressed', String(theme === 'dark'));
    btn.setAttribute('aria-label', theme === 'dark' ? '切换到浅色模式' : '切换到深色模式');
  }
  if (persist) {
    try { localStorage.setItem('astrbot-theme', theme); } catch { /* file:// storage may be blocked */ }
  }
}

function updateAppThemeChips() {
  let stored = null;
  try { stored = localStorage.getItem('astrbot-theme'); } catch { /* ignore */ }
  const mode = stored || 'system';
  $$('[data-app-theme]').forEach((b) => b.classList.toggle('is-on', b.dataset.appTheme === mode));
}

function initTheme() {
  const params = new URLSearchParams(location.search);
  const forced = params.get('theme');
  let stored = null;
  try { stored = localStorage.getItem('astrbot-theme'); } catch { /* ignore */ }
  const system = matchMedia('(prefers-color-scheme: dark)').matches ? 'dark' : 'light';
  setTheme(forced === 'dark' || forced === 'light' ? forced : (stored || system), false);
}

/* ---------- boot ---------- */

function boot() {
  const params = new URLSearchParams(location.search);
  const view = params.get('view');
  if (view === 'task-edit') renderTaskEdit();
  if (view === 'plugin-doc') renderPluginDoc();
  if (view === 'provider-new') renderProviderTemplates();
  if (view && ['links', 'deck', 'chat', 'manage', 'adapters', 'providers', 'provider-new', 'provider-detail', 't2i-detail', 'behavior', 'mcp', 'skills', 'plugins', 'plugin-doc', 'personas', 'kb', 'files', 'tasks', 'task-edit', 'updates', 'backups', 'history', 'about'].includes(view)) switchTab(view);
  if (params.get('notices') === '1') openNotices();
  if (params.get('backups') === '1') openBackups();
  if (params.get('market') === '1') openMarket();
  if (params.get('log') === '1') openLog();

  const sheet = params.get('sheet');
  if (sheet === 'connections') sheetConnections();
  if (sheet === 'add-conn') sheetConnForm(null);
  if (sheet === 'add-adapter') sheetAddAdapter();
  if (sheet === 'adapter-form') sheetAdapterForm('aiocqhttp');
  if (sheet === 'plugin') sheetPlugin(params.get('plugin') || 'p1');
  if (sheet === 'plugin-source') sheetPluginUpdateSource(params.get('plugin') || 'p1');
  if (sheet === 'unlock') sheetUnlock();
  if (sheet === 'sessions') sheetSessions();
  if (sheet === 'chatconfig') sheetChatConfig();
  if (sheet === 'changelog') sheetChangelog(params.get('v') || '4.31.0');
  if (sheet === 'confirm') confirmUpdate();
  if (sheet === 'model') sheetModel(state.providers[0]?.id);
  if (sheet === 'mcp-edit') sheetMcpEdit('mc1');
  if (sheet === 'adapter-edit') sheetAdapter(params.get('adapter') || 'a1');
  if (sheet === 'conn-edit') sheetConnForm(params.get('id') || 'wf01');
  if (sheet === 'plugin-readme') sheetPluginDoc(params.get('plugin') || 'p1', 'readme');
  if (sheet === 'plugin-changelog') sheetPluginDoc(params.get('plugin') || 'p1', 'changelog');
  if (sheet === 'config') {
    const p = state.plugins.find((x) => x.id === (params.get('plugin') || 'p1'));
    if (p) sheetPluginConfig(p);
  }
  if (sheet === 'kb') {
    const k = state.kbs.find((x) => x.id === (params.get('kb') || 'k1'));
    if (k) sheetKbSearch(k);
    const q = params.get('q');
    if (q) setTimeout(() => { const el = $('#kbQuery'); if (el) { el.value = q; runKbSearch(); } }, 80);
  }

  const wv = params.get('webview');
  if (wv) {
    const [pid, vn] = wv.split(':');
    openPluginView(pid, vn || 'dashboard');
  }

  const bootEl = $('#boot');
  if (params.has('shot')) {
    bootEl.remove();
    document.documentElement.classList.add('shot');
    return;
  }
  setTimeout(() => {
    bootEl.classList.add('is-done');
    setTimeout(() => bootEl.remove(), 620);
  }, 420);
}

const startParams = new URLSearchParams(location.search);
const startProfile = startParams.get('profile');
if (startProfile && state.profiles.some((p) => p.id === startProfile)) state.activeId = startProfile;

renderAll();
bind();
boot();
initTheme();