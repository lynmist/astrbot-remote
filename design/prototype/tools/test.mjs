/* Smoke-test the prototype through CDP: real clicks, real state reads. */
import { spawn } from 'node:child_process';
import { rmSync } from 'node:fs';
import { join } from 'node:path';
import { pathToFileURL } from 'node:url';
import { tmpdir } from 'node:os';

const EDGE = 'C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe';
const PORT = 9300 + Math.floor(Math.random() * 600);
const here = import.meta.dirname;
const protoDir = join(here, '..');
const pageUrl = pathToFileURL(join(protoDir, 'index.html')).href;
const profileDir = join(tmpdir(), `edge-cdp-test-${process.pid}-${Date.now()}`);

rmSync(profileDir, { recursive: true, force: true });
const child = spawn(EDGE, [
  '--headless=new', '--disable-gpu', '--hide-scrollbars', '--no-first-run',
  '--disable-extensions', '--mute-audio',
  `--remote-debugging-port=${PORT}`, `--user-data-dir=${profileDir}`, 'about:blank'
], { stdio: 'ignore' });

const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

async function endpoint(path) {
  for (let i = 0; i < 60; i++) {
    try {
      const res = await fetch(`http://127.0.0.1:${PORT}${path}`);
      if (res.ok) return await res.json();
    } catch { /* not up */ }
    await sleep(150);
  }
  throw new Error('CDP endpoint never came up');
}

class CDP {
  constructor(url) {
    this.ws = new WebSocket(url);
    this.seq = 0;
    this.pending = new Map();
    this.errors = [];
    this.ready = new Promise((res, rej) => {
      this.ws.addEventListener('open', res, { once: true });
      this.ws.addEventListener('error', rej, { once: true });
    });
    this.ws.addEventListener('message', (ev) => {
      const msg = JSON.parse(ev.data);
      if (msg.method === 'Runtime.exceptionThrown') {
        const d = msg.params.exceptionDetails;
        const f = d.stackTrace?.callFrames?.[0];
        this.errors.push(d.exception?.description || d.text);
        console.log('PAGE ERROR', (d.exception?.description || d.text).split('\n')[0], f ? `${f.url.split('/').pop()}:${f.lineNumber}:${f.columnNumber}` : '');
      }
      if (!msg.id) return;
      const slot = this.pending.get(msg.id);
      if (!slot) return;
      this.pending.delete(msg.id);
      msg.error ? slot.rej(new Error(msg.error.message)) : slot.res(msg.result);
    });
  }
  send(method, params = {}) {
    const id = ++this.seq;
    return new Promise((res, rej) => {
      this.pending.set(id, { res, rej });
      this.ws.send(JSON.stringify({ id, method, params }));
    });
  }
  async evaluate(expression) {
    const { result, exceptionDetails } = await this.send('Runtime.evaluate', {
      expression, awaitPromise: true, returnByValue: true
    });
    if (exceptionDetails) throw new Error(exceptionDetails.text + ' ' + (exceptionDetails.exception?.description || ''));
    return result.value;
  }
  close() { try { this.ws.close(); } catch { /* noop */ } }
}

const checks = [];
function check(name, actual, expected) {
  const ok = JSON.stringify(actual) === JSON.stringify(expected);
  checks.push({ name, ok, actual, expected });
  if (!ok) console.log(`FAIL ${name}: got ${JSON.stringify(actual)}, want ${JSON.stringify(expected)}`);
}

try {
  await endpoint('/json/version');
  const tabs = await endpoint('/json/list');
  const page = tabs.find((t) => t.type === 'page');
  const cdp = new CDP(page.webSocketDebuggerUrl);
  await cdp.ready;
  await cdp.send('Runtime.enable');
  await cdp.send('Page.enable');
  await cdp.send('Emulation.setDeviceMetricsOverride', { width: 390, height: 844, deviceScaleFactor: 2, mobile: true });
  await cdp.send('Page.navigate', { url: `${pageUrl}?shot=1` });
  for (let i = 0; i < 50; i++) {
    const ready = await cdp.evaluate(`!!document.querySelector('.dock__btn') && !document.querySelector('#boot')`);
    if (ready) break;
    await sleep(120);
  }

  const goManage = async (tool) => {
    await cdp.evaluate(`document.querySelector('[data-tab="manage"]').click()`);
    await sleep(90);
    await cdp.evaluate(`document.querySelector('#hubList [data-goto="${tool}"]').click()`);
    await sleep(150);
  };

  check('dock buttons', await cdp.evaluate(`document.querySelectorAll('.dock__btn').length`), 4);
  check('links visible', await cdp.evaluate(`!document.querySelector('[data-view="links"]').hidden`), true);
  check('brand size', await cdp.evaluate(`getComputedStyle(document.querySelector('.brand__name')).fontSize`), '15px');

  await cdp.evaluate(`document.querySelector('[data-tab="deck"]').click()`);
  await sleep(120);
  check('deck visible', await cdp.evaluate(`!document.querySelector('[data-view="deck"]').hidden`), true);

  await goManage('adapters');
  await sleep(120);
  check('adapter rows', await cdp.evaluate(`document.querySelectorAll('#adapterList .adapter').length`), 4);
  check('running count before', await cdp.evaluate(`document.querySelector('#adRun').textContent`), '02');
  await cdp.evaluate(`document.querySelector('#adapterList .statebtn').click()`);
  await sleep(80);
  check('first switch off', await cdp.evaluate(`document.querySelector('#adapterList .statebtn').getAttribute('aria-checked')`), 'false');
  check('running count after', await cdp.evaluate(`document.querySelector('#adRun').textContent`), '01');

  await cdp.evaluate(`document.querySelector('#adapterList [data-adapter-edit]').click()`);
  await sleep(160);
  check('adapter edit sheet', await cdp.evaluate(`!!document.querySelector('#adEditName')`), true);
  await cdp.evaluate(`document.querySelector('#adEditName').value='主 QQ 机器人 v2'; document.querySelector('[data-act="adapter-save"]').click()`);
  await sleep(160);
  check('adapter renamed', await cdp.evaluate(`state.profiles[0].adapters[0].name`), '主 QQ 机器人 v2');

  await goManage('plugins');
  await sleep(100);
  check('plugin rows', await cdp.evaluate(`document.querySelectorAll('#pluginList .plugin').length`), 6);
  await cdp.evaluate(`document.querySelector('#pluginList .statebtn').click()`);
  await sleep(60);
  check('plugin toggled', await cdp.evaluate(`document.querySelector('#pluginList .statebtn').getAttribute('aria-checked')`), 'false');

  check('failed plugin tag', await cdp.evaluate(`[...document.querySelectorAll('#pluginList .plugin__new')].some((x)=>x.textContent==='加载失败')`), true);
  await cdp.evaluate(`document.querySelectorAll('#pluginList .plugin__main')[5].click()`);
  await sleep(180);
  check('error box', await cdp.evaluate(`document.querySelector('#sheetBody .plugin-error').textContent.includes('metadata.yaml')`), true);
  check('sheet switch off', await cdp.evaluate(`document.querySelector('[data-plugin-toggle-sheet]').getAttribute('aria-checked')`), 'false');
  check('sheet actions below', await cdp.evaluate(`document.querySelectorAll('#sheetBody .sheet-actions .btn').length`), 5);
  await cdp.evaluate(`document.querySelector('[data-plugin-toggle-sheet]').click()`);
  await sleep(180);
  check('sheet enabled', await cdp.evaluate(`state.plugins[5].failed === false && state.plugins[5].on === true`), true);
  check('status running', await cdp.evaluate(`document.querySelector('#sheetBody').textContent.includes('运行中')`), true);
  await cdp.evaluate(`document.querySelector('[data-act="close-sheet"]').click()`);
  await sleep(100);

  await cdp.evaluate(`document.querySelector('#pluginList .plugin__main').click()`);
  await sleep(150);
  check('plugin sheet', await cdp.evaluate(`!document.querySelector('#sheet').hidden`), true);
  check('plugin views', await cdp.evaluate(`document.querySelectorAll('#sheetBody [data-view]').length`), 2);
  await cdp.evaluate(`document.querySelector('#sheetBody [data-view]').click()`);
  await sleep(180);
  check('webview open', await cdp.evaluate(`!document.querySelector('#webview').hidden`), true);
  check('webview title', await cdp.evaluate(`document.querySelector('#webviewTitle').textContent`), '版本看板');
  await cdp.evaluate(`document.querySelector('[data-act="close-webview"]').click()`);
  await sleep(100);
  check('webview closed', await cdp.evaluate(`document.querySelector('#webview').hidden`), true);

  await cdp.evaluate(`document.querySelector('#pluginList .plugin__main').click()`);
  await sleep(150);
  await cdp.evaluate(`document.querySelector('[data-act="plugin-config"]').click()`);
  await sleep(150);
  check('config fields', await cdp.evaluate(`document.querySelectorAll('#sheetBody [data-cfg]').length`), 4);
  await cdp.evaluate(`document.querySelector('#sheetBody [data-cfg].statebtn').click()`);
  await sleep(60);
  check('config toggle', await cdp.evaluate(`document.querySelector('#sheetBody [data-cfg].statebtn').getAttribute('aria-checked')`), 'false');
  await cdp.evaluate(`document.querySelector('[data-act="plugin-save"]').click()`);
  await sleep(120);
  check('config saved', await cdp.evaluate(`document.querySelector('#sheet').hidden`), true);

  await goManage('kb');
  await sleep(80);
  check('kb rows', await cdp.evaluate(`document.querySelectorAll('#kbList .kb').length`), 2);
  await cdp.evaluate(`document.querySelector('#kbList .kb').click()`);
  await sleep(160);
  check('kb search sheet', await cdp.evaluate(`!!document.querySelector('#kbQuery')`), true);
  await cdp.evaluate(`document.querySelector('#kbQuery').value='版本更新'; document.querySelector('[data-act="kb-search"]').click();`);
  await sleep(750);
  check('kb results', await cdp.evaluate(`document.querySelectorAll('#kbResults .kbresult').length`), 3);
  await cdp.evaluate(`document.querySelector('#sheetBackdrop').click()`);
  await sleep(100);

  await goManage('tasks');
  await sleep(100);
  check('task rows', await cdp.evaluate(`document.querySelectorAll('#taskList .task').length`), 4);
  await cdp.evaluate(`document.querySelector('#taskList .statebtn').click()`);
  await sleep(80);
  check('task toggled', await cdp.evaluate(`document.querySelector('#taskList .statebtn').getAttribute('aria-checked')`), 'false');
  await cdp.evaluate(`document.querySelector('#taskList .task__main').click()`);
  await sleep(150);
  check('task sheet', await cdp.evaluate(`!document.querySelector('#sheet').hidden`), true);
  await cdp.evaluate(`document.querySelector('#sheetBackdrop').click()`);
  await sleep(80);

  await cdp.evaluate(`document.querySelector('#taskList .task__main').click()`);
  await sleep(140);
  await cdp.evaluate(`document.querySelector('[data-act="task-edit"]').click()`);
  await sleep(180);
  check('task edit open', await cdp.evaluate(`!document.querySelector('[data-view="task-edit"]').hidden`), true);
  check('task edit closes sheet', await cdp.evaluate(`document.querySelector('#sheet').hidden`), true);
  await cdp.evaluate(`document.querySelector('#taskName').value='站会提醒'; document.querySelector('[data-act="task-save"]').click()`);
  await sleep(200);
  check('task renamed', await cdp.evaluate(`state.tasks[0].name`), '站会提醒');

  await goManage('mcp');
  await sleep(140);
  await cdp.evaluate(`document.querySelector('#mcpList [data-mcp-edit]').click()`);
  await sleep(160);
  check('mcp edit sheet', await cdp.evaluate(`!!document.querySelector('#mcpEditName')`), true);
  await cdp.evaluate(`document.querySelector('#mcpEditName').value='filesystem-v2'; document.querySelector('[data-act="mcp-edit-save"]').click()`);
  await sleep(160);
  check('mcp renamed', await cdp.evaluate(`state.mcp[0].name`), 'filesystem-v2');

  await goManage('personas');
  await sleep(100);
  check('persona rows', await cdp.evaluate(`document.querySelectorAll('#personaList .persona').length`), 3);
  await cdp.evaluate(`document.querySelector('#personaList .persona').click()`);
  await sleep(160);
  check('persona sheet', await cdp.evaluate(`!document.querySelector('#sheet').hidden`), true);
  await cdp.evaluate(`document.querySelector('#personaName').value='终端 v2'; document.querySelector('[data-act="persona-save"]').click();`);
  await sleep(160);
  check('persona renamed', await cdp.evaluate(`document.querySelector('#personaList .persona__name').textContent`), '终端 v2');

  await goManage('plugins');
  await sleep(100);
  await cdp.evaluate(`document.querySelector('[data-act="open-market"]').click()`);
  await sleep(160);
  check('market open', await cdp.evaluate(`!document.querySelector('#marketSheet').hidden`), true);
  check('market rows', await cdp.evaluate(`document.querySelectorAll('#marketList .market-row').length`), 8);
  await cdp.evaluate(`(()=>{const q=document.querySelector('#marketQuery'); q.value='rss'; q.dispatchEvent(new Event('input'));})()`);
  await sleep(100);
  check('market filtered', await cdp.evaluate(`document.querySelectorAll('#marketList .market-row').length`), 1);
  await cdp.evaluate(`document.querySelector('#marketList [data-install]').click()`);
  await sleep(1100);
  check('market installed', await cdp.evaluate(`!document.querySelector('#marketList [data-install]')`), true);
  await cdp.evaluate(`document.querySelector('[data-act="close-market"]').click()`);
  await sleep(100);
  check('plugin updates', await cdp.evaluate(`document.querySelectorAll('.plugin__new').length`), 2);
  await cdp.evaluate(`document.querySelector('#pluginList .plugin__main').click()`);
  await sleep(160);
  check('reinstall action', await cdp.evaluate(`!!document.querySelector('[data-act="plugin-reinstall"]')`), true);
  await cdp.evaluate(`document.querySelector('[data-act="plugin-reinstall"]').click()`);
  await sleep(160);
  await cdp.evaluate(`document.querySelector('[data-act="confirm-run"]').click()`);
  await sleep(1400);
  await cdp.evaluate(`document.querySelector('[data-act="plugins-update-all"]').click()`);
  await sleep(160);
  await cdp.evaluate(`document.querySelector('[data-act="confirm-run"]').click()`);
  await sleep(1700);
  check('plugins updated', await cdp.evaluate(`state.plugins.filter((p)=>p.latest).length`), 0);
  await cdp.evaluate(`document.querySelector('#pluginList .plugin__main').click()`);
  await sleep(160);
  check('plugin source row', await cdp.evaluate(`document.querySelector('#sheetBody').textContent.includes('AstrBot 官方')`), true);
  await cdp.evaluate(`document.querySelector('[data-act="plugin-source-pick"]').click()`);
  await sleep(160);
  check('source options', await cdp.evaluate(`document.querySelectorAll('#sheetBody [data-plugin-source-bind]').length`), 2);
  await cdp.evaluate(`document.querySelectorAll('#sheetBody [data-plugin-source-bind]')[1].click()`);
  await sleep(160);
  check('source bound', await cdp.evaluate(`state.plugins[0].source`), '社区镜像 · Endfield');

  await cdp.evaluate(`document.querySelector('#pluginList .plugin__main').click()`);
  await sleep(160);
  await cdp.evaluate(`document.querySelector('[data-act="plugin-doc"]').click()`);
  await sleep(180);
  check('plugin action order', await cdp.evaluate(`[...document.querySelectorAll('#sheetBody .sheet-actions .btn--ghost')].map((b)=>b.textContent.trim()).join('|')`), 'README / 更新日志|编辑配置|重载插件|更新源|强制重装');
  check('plugin doc open', await cdp.evaluate(`!document.querySelector('[data-view="plugin-doc"]').hidden`), true);
  check('plugin doc closes sheet', await cdp.evaluate(`document.querySelector('#sheet').hidden`), true);
  check('plugin readme', await cdp.evaluate(`document.querySelectorAll('#pluginReadme h3').length >= 1`), true);
  check('plugin changelog', await cdp.evaluate(`document.querySelectorAll('#pluginChangelog h4').length >= 1`), true);
  check('readme before changelog', await cdp.evaluate(`document.querySelector('#pluginReadme').compareDocumentPosition(document.querySelector('#pluginChangelog')) === Node.DOCUMENT_POSITION_FOLLOWING`), true);
  await cdp.evaluate(`document.querySelector('[data-act="back-plugins"]').click()`);
  await sleep(140);

  const pluginCount = await cdp.evaluate(`state.plugins.length`);
  await cdp.evaluate(`(()=>{const dt=new DataTransfer();dt.items.add(new File(['x'],'my-plugin.zip',{type:'application/zip'}));const inp=document.querySelector('#pluginZip');inp.files=dt.files;inp.dispatchEvent(new Event('change'));})()`);
  await sleep(200);
  check('zip confirm', await cdp.evaluate(`!document.querySelector('#sheet').hidden`), true);
  await cdp.evaluate(`document.querySelector('[data-act="confirm-run"]').click()`);
  await sleep(1500);
  check('zip installed', await cdp.evaluate(`state.plugins.length`), pluginCount + 1);

  await cdp.evaluate(`document.querySelector('[data-act="open-notices"]').click()`);
  await sleep(160);
  check('notices open', await cdp.evaluate(`!document.querySelector('#noticeSheet').hidden`), true);
  check('notice rows', await cdp.evaluate(`document.querySelectorAll('#noticeList .notice').length`), 5);
  await cdp.evaluate(`document.querySelector('[data-notice="alert"]').click()`);
  await sleep(80);
  check('notice filter', await cdp.evaluate(`document.querySelectorAll('#noticeList .notice').length`), 3);
  await cdp.evaluate(`document.querySelector('[data-act="read-all"]').click()`);
  await sleep(80);
  check('unread cleared', await cdp.evaluate(`document.querySelector('#bellDot').hidden`), true);
  await cdp.evaluate(`document.querySelector('[data-act="close-notices"]').click()`);
  await sleep(100);
  check('notices closed', await cdp.evaluate(`document.querySelector('#noticeSheet').hidden`), true);

  await cdp.evaluate(`document.querySelector('[data-tab="deck"]').click()`);
  await sleep(120);
  await cdp.evaluate(`document.querySelector('[data-act="open-backups"]').click()`);
  await sleep(160);
  check('backups open', await cdp.evaluate(`!document.querySelector('[data-view="backups"]').hidden`), true);
  check('backup rows', await cdp.evaluate(`document.querySelectorAll('#backupList .backup').length`), 3);
  await cdp.evaluate(`document.querySelector('#backupList .backup').click()`);
  await sleep(160);
  check('backup sheet', await cdp.evaluate(`!document.querySelector('#sheet').hidden`), true);
  await cdp.evaluate(`document.querySelector('#sheetBackdrop').click()`);
  await sleep(100);
  await cdp.evaluate(`document.querySelector('[data-act="backup-create"]').click()`);
  await sleep(160);
  check('backup confirm', await cdp.evaluate(`!document.querySelector('#sheet').hidden`), true);
  await cdp.evaluate(`document.querySelector('[data-act="confirm-run"]').click()`);
  await sleep(3900);
  check('backup created', await cdp.evaluate(`document.querySelectorAll('#backupList .backup').length`), 4);
  check('backup progress hidden', await cdp.evaluate(`document.querySelector('#backupProgress').hidden`), true);
  await cdp.evaluate(`document.querySelector('[data-act="back-manage"]').click()`);
  await sleep(100);

  await goManage('plugins');
  await sleep(120);
  check('plugin sources', await cdp.evaluate(`document.querySelectorAll('#pluginSourceList .source').length`), 2);
  await cdp.evaluate(`document.querySelector('[data-act="plugin-source-new"]').click()`);
  await sleep(160);
  await cdp.evaluate(`document.querySelector('#psName').value='测试源'; document.querySelector('#psUrl').value='https://example.com/market.json'; document.querySelector('[data-act="plugin-source-save"]').click();`);
  await sleep(180);
  check('plugin source added', await cdp.evaluate(`document.querySelectorAll('#pluginSourceList .source').length`), 3);

  await cdp.evaluate(`document.querySelector('[data-act="open-market"]').click()`);
  await sleep(220);
  check('market chips', await cdp.evaluate(`document.querySelectorAll('#marketCats .chip').length`), 8);
  await cdp.evaluate(`document.querySelector('[data-market-cat="tools"]').click()`);
  await sleep(140);
  check('market filtered', await cdp.evaluate(`document.querySelectorAll('#marketList .market-row').length`), 2);
  await cdp.evaluate(`document.querySelector('[data-act="close-market"]').click()`);
  await sleep(100);

  await goManage('behavior');
  await sleep(140);
  check('command rows', await cdp.evaluate(`document.querySelectorAll('#behaviorList .brow').length`), 6);
  await cdp.evaluate(`document.querySelector('#behaviorList [data-behavior-toggle]').click()`);
  await sleep(120);
  check('command toggled', await cdp.evaluate(`state.commands[0].enabled`), true);
  await cdp.evaluate(`document.querySelector('[data-behavior-tab="tools"]').click()`);
  await sleep(120);
  check('tool rows', await cdp.evaluate(`document.querySelectorAll('#behaviorList .brow').length`), 3);

  await goManage('providers');
  await sleep(160);
  check('agent rows', await cdp.evaluate(`document.querySelectorAll('#agentList .brow').length`), 3);
  check('t2i rows', await cdp.evaluate(`document.querySelectorAll('#t2iList .brow').length`), 3);
  check('provider sources', await cdp.evaluate(`document.querySelectorAll('#sourceList .source').length`), 6);
  await cdp.evaluate(`document.querySelector('#sourceList .source').click()`);
  await sleep(180);
  check('provider detail open', await cdp.evaluate(`!document.querySelector('[data-view="provider-detail"]').hidden`), true);
  check('detail title', await cdp.evaluate(`document.querySelector('#h-provider').textContent`), '星见雅');
  await cdp.evaluate(`document.querySelector('[data-act="provider-pull"]').click()`);
  await sleep(1300);
  check('models pulled', await cdp.evaluate(`document.querySelectorAll('#providerModels .prov').length`), 4);
  await cdp.evaluate(`document.querySelector('#providerModels [data-model-toggle]').click()`);
  await sleep(120);
  check('model toggled', await cdp.evaluate(`document.querySelector('#providerModels [data-model-toggle]').getAttribute('aria-checked')`), 'false');
  await cdp.evaluate(`document.querySelector('#providerModels [data-model-test]').click()`);
  await sleep(140);
  check('model test', await cdp.evaluate(`document.querySelector('#toast').textContent.includes('测试通过')`), true);
  await cdp.evaluate(`document.querySelector('[data-act="back-providers"]').click()`);
  await sleep(140);
  check('back to providers', await cdp.evaluate(`!document.querySelector('[data-view="providers"]').hidden`), true);

  await cdp.evaluate(`document.querySelector('[data-act="source-new"]').click()`);
  await sleep(160);
  check('provider new open', await cdp.evaluate(`!document.querySelector('[data-view="provider-new"]').hidden`), true);
  check('template rows', await cdp.evaluate(`document.querySelectorAll('#providerTemplateList .brow').length`), 15);
  await cdp.evaluate(`(()=>{const q=document.querySelector('#providerTemplateQuery');q.value='deep';q.dispatchEvent(new Event('input'));})()`);
  await sleep(100);
  check('template filtered', await cdp.evaluate(`document.querySelectorAll('#providerTemplateList .brow').length`), 1);
  await cdp.evaluate(`document.querySelector('#providerTemplateList .brow__main').click()`);
  await sleep(160);
  check('template prefilled', await cdp.evaluate(`document.querySelector('#srcName').value`), 'DeepSeek');
  check('template base', await cdp.evaluate(`document.querySelector('#srcBase').value.includes('deepseek.com')`), true);
  await cdp.evaluate(`document.querySelector('[data-act="source-save"]').click()`);
  await sleep(180);
  check('source created detail', await cdp.evaluate(`!document.querySelector('[data-view="provider-detail"]').hidden`), true);
  check('sources after template', await cdp.evaluate(`state.providerSources.length`), 7);
  await cdp.evaluate(`document.querySelector('[data-act="back-providers"]').click()`);
  await sleep(120);

  await goManage('updates');
  await sleep(160);
  await cdp.evaluate(`document.querySelector('#releaseList [data-changelog]').click()`);
  await sleep(180);
  check('version picker', await cdp.evaluate(`document.querySelectorAll('#releaseList [data-release]').length`), 3);
  check('upgrade only', await cdp.evaluate(`document.querySelectorAll('#releaseList .release:not(:disabled)').length`), 1);
  check('apply target', await cdp.evaluate(`document.querySelector('#applyBtn').textContent.includes('更新到 v4.31.0')`), true);
  await cdp.evaluate(`document.querySelector('#applyBtn').click()`);
  await sleep(180);
  check('update confirm', await cdp.evaluate(`!document.querySelector('#sheet').hidden && document.querySelector('#sheetTitle').textContent.includes('4.31.0')`), true);
  await cdp.evaluate(`document.querySelector('[data-act="confirm-update"]').click()`);
  await sleep(1200);
  check('update progress', await cdp.evaluate(`!document.querySelector('#updateBar').hidden`), true);
  await sleep(5200);
  check('version advanced', await cdp.evaluate(`document.querySelector('#verNow').textContent`), '4.31.0');
  check('changelog sheet', await cdp.evaluate(`document.querySelector('#sheetTitle').textContent.includes('4.31.0')`), true);
  await cdp.evaluate(`document.querySelector('[data-act="close-sheet"]').click()`);
  await sleep(100);

  await goManage('providers');
  await sleep(150);
  await cdp.evaluate(`document.querySelector('#t2iList [data-t2i-open]').click()`);
  await sleep(180);
  check('t2i detail', await cdp.evaluate(`!document.querySelector('[data-view="t2i-detail"]').hidden`), true);
  check('t2i content', await cdp.evaluate(`document.querySelector('#t2iContent').value.includes('<!doctype html>')`), true);
  await cdp.evaluate(`document.querySelector('#t2iContent').value='<html><body>edited</body></html>'; document.querySelector('[data-act="t2i-save-content"]').click()`);
  await sleep(160);
  check('t2i saved', await cdp.evaluate(`state.t2i[0].content.includes('edited')`), true);
  await cdp.evaluate(`document.querySelector('[data-act="t2i-set-active"]').click()`);
  await sleep(120);
  check('t2i active', await cdp.evaluate(`state.t2i.filter((t)=>t.active).length`), 1);
  await cdp.evaluate(`document.querySelector('[data-act="back-providers"]').click()`);
  await sleep(140);
  await cdp.evaluate(`document.querySelector('#t2iList .brow__act').click()`);
  await sleep(180);
  check('t2i pencil', await cdp.evaluate(`!document.querySelector('[data-view="t2i-detail"]').hidden`), true);
  await cdp.evaluate(`document.querySelector('[data-act="back-providers"]').click()`);
  await sleep(140);
  await cdp.evaluate(`document.querySelector('[data-act="back-providers"]').click()`);
  await sleep(140);

  await cdp.evaluate(`document.querySelector('[data-tab="chat"]').click()`);
  await sleep(120);
  await cdp.evaluate(`document.querySelector('[data-act="open-history"]').click()`);
  await sleep(160);
  check('history rows', await cdp.evaluate(`document.querySelectorAll('#historyList .brow').length`), 4);
  await cdp.evaluate(`(()=>{const q=document.querySelector('#historyQuery');q.value='向量';q.dispatchEvent(new Event('input'));})()`);
  await sleep(100);
  check('history filtered', await cdp.evaluate(`document.querySelectorAll('#historyList .brow').length`), 1);

  await goManage('adapters');

  await cdp.evaluate(`document.querySelector('[data-act="add-adapter"]').click()`);
  await sleep(120);
  check('sheet open', await cdp.evaluate(`!document.querySelector('#sheet').hidden`), true);
  check('type rows', await cdp.evaluate(`document.querySelectorAll('#sheetBody .pickrow').length`), 4);
  await cdp.evaluate(`document.querySelector('#sheetBody .pickrow').click()`);
  await sleep(100);
  check('adapter form fields', await cdp.evaluate(`document.querySelectorAll('#sheetBody .field input').length`), 3);
  await cdp.evaluate(`document.querySelector('[data-act="save-adapter"]').click()`);
  await sleep(120);
  check('adapter rows after add', await cdp.evaluate(`document.querySelectorAll('#adapterList .adapter').length`), 5);
  check('sheet closed', await cdp.evaluate(`document.querySelector('#sheet').hidden`), true);

  await cdp.evaluate(`document.querySelector('[data-tab="chat"]').click()`);
  await sleep(160);
  check('chat tab', await cdp.evaluate(`!document.querySelector('[data-view="chat"]').hidden`), true);
  check('chat messages', await cdp.evaluate(`document.querySelectorAll('#msgList .msg').length`), 3);
  await cdp.evaluate(`document.querySelector('#msgInput').value='测试消息'; document.querySelector('#composer').requestSubmit();`);
  await sleep(5200);
  check('chat grew', await cdp.evaluate(`document.querySelectorAll('#msgList .msg').length`), 5);
  check('stream ended', await cdp.evaluate(`document.querySelector('#sendBtn').dataset.state`), 'idle');
  check('think blocks', await cdp.evaluate(`document.querySelectorAll('#msgList [data-think]').length >= 2`), true);
  check('tool blocks', await cdp.evaluate(`document.querySelectorAll('#msgList [data-tool]').length >= 3`), true);
  await cdp.evaluate(`document.querySelector('#msgList [data-tool]').click()`);
  await sleep(90);
  check('tool expands', await cdp.evaluate(`!document.querySelector('#msgList .msg__block--tool .block__body').hidden`), true);
  await cdp.evaluate(`document.querySelector('#msgList [data-tool]').click()`);
  await sleep(80);

  await cdp.evaluate(`document.querySelector('[data-act="attach"]').click()`);
  await sleep(180);
  check('attach sheet', await cdp.evaluate(`document.querySelectorAll('#sheetBody [data-attach]').length >= 3`), true);
  await cdp.evaluate(`document.querySelector('#sheetBody [data-attach]').click()`);
  await sleep(160);
  check('attach chip', await cdp.evaluate(`!document.querySelector('#attachChip').hidden`), true);
  await sleep(1500);
  check('attach ready', await cdp.evaluate(`document.querySelector('#attachChip').classList.contains('is-uploading')`), false);
  await cdp.evaluate(`document.querySelector('#msgInput').value='看下这个附件'; document.querySelector('#composer').requestSubmit();`);
  await sleep(260);
  check('message file card', await cdp.evaluate(`document.querySelectorAll('#msgList .msg__file').length`), 1);
  check('attach cleared', await cdp.evaluate(`document.querySelector('#attachChip').hidden`), true);
  await sleep(5200);

  await cdp.evaluate(`document.querySelector('[data-act="attach"]').click()`);
  await sleep(160);
  await cdp.evaluate(`(()=>{const rows=[...document.querySelectorAll('#sheetBody [data-attach]')]; const r=rows.find(x=>x.textContent.includes('cover.png')); (r||rows[0]).click();})()`);
  await sleep(160);
  check('attach thumbnail', await cdp.evaluate(`!document.querySelector('#attachThumb').hidden`), true);
  await sleep(1300);
  await cdp.evaluate(`document.querySelector('#msgInput').value='看下这张图'; document.querySelector('#composer').requestSubmit();`);
  await sleep(320);
  check('image bubble', await cdp.evaluate(`document.querySelectorAll('#msgList .msg__img').length >= 1`), true);
  await sleep(4800);

  await cdp.evaluate(`document.querySelector('#msgList [data-msg-more]').click()`);
  await sleep(160);
  check('message sheet', await cdp.evaluate(`!!document.querySelector('[data-msg-act="reply"]')`), true);
  await cdp.evaluate(`document.querySelector('[data-msg-act="reply"]').click()`);
  await sleep(160);
  check('reply chip', await cdp.evaluate(`!document.querySelector('#replyChip').hidden`), true);
  await cdp.evaluate(`document.querySelector('#msgInput').value='引用一下'; document.querySelector('#composer').requestSubmit();`);
  await sleep(320);
  check('quote in bubble', await cdp.evaluate(`document.querySelectorAll('#msgList .msg__quote').length >= 1`), true);
  await sleep(4800);

  await cdp.evaluate(`document.querySelector('[data-act="pick-session"]').click()`);
  await sleep(160);
  check('session search', await cdp.evaluate(`!!document.querySelector('#sessQuery')`), true);
  await cdp.evaluate(`(()=>{const q=document.querySelector('#sessQuery'); q.value='群公告'; q.dispatchEvent(new Event('input'));})()`);
  await sleep(100);
  check('session filtered', await cdp.evaluate(`[...document.querySelectorAll('#sessList .sessitem')].filter((el)=>!el.hidden).length`), 1);
  await cdp.evaluate(`document.querySelector('[data-act="session-new"]').click()`);
  await sleep(180);
  check('session created', await cdp.evaluate(`document.querySelector('#chatSession').textContent.includes('新会话')`), true);
  await cdp.evaluate(`document.querySelector('[data-act="pick-session"]').click()`);
  await sleep(160);
  await cdp.evaluate(`document.querySelector('#sessList .sessmore').click()`);
  await sleep(160);
  check('session menu', await cdp.evaluate(`!!document.querySelector('[data-sess-act="rename"]')`), true);
  await cdp.evaluate(`document.querySelector('[data-sess-act="rename"]').click()`);
  await sleep(160);
  await cdp.evaluate(`document.querySelector('#sessName').value='主线任务'; document.querySelector('[data-act="session-save"]').click();`);
  await sleep(160);
  check('session renamed', await cdp.evaluate(`state.chat.sessions.some((s)=>s.name==='主线任务')`), true);

  await cdp.evaluate(`document.querySelector('[data-act="pick-config"]').click()`);
  await sleep(160);
  check('config sheet', await cdp.evaluate(`document.querySelectorAll('#sheetBody [data-config]').length`), 3);
  await cdp.evaluate(`document.querySelectorAll('#sheetBody [data-config]')[1].click()`);
  await sleep(160);
  check('config switched', await cdp.evaluate(`document.querySelector('#chatModel').textContent`), 'moonshot-v1-8k');
  await cdp.evaluate(`document.querySelector('[data-act="push-im"]').click()`);
  await sleep(140);
  check('im targets', await cdp.evaluate(`document.querySelectorAll('#sheetBody [data-im]').length`), 3);
  await cdp.evaluate(`document.querySelector('#sheetBody [data-im]').click()`);
  await sleep(100);
  check('im sheet closed', await cdp.evaluate(`document.querySelector('#sheet').hidden`), true);
  await cdp.evaluate(`document.querySelector('[data-act="pick-session"]').click()`);
  await sleep(140);
  check('session rows', await cdp.evaluate(`document.querySelectorAll('#sheetBody [data-session]').length`), 3);
  await cdp.evaluate(`document.querySelectorAll('#sheetBody [data-session]')[1].click()`);
  await sleep(120);
  check('session switched', await cdp.evaluate(`document.querySelector('#chatSession').textContent.includes('#41')`), true);


  await cdp.evaluate(`document.querySelector('[data-tab="deck"]').click()`);
  await sleep(100);
  await cdp.evaluate(`document.querySelector('[data-act="open-log"]').click()`);
  await sleep(150);
  check('log open', await cdp.evaluate(`!document.querySelector('#logSheet').hidden`), true);
  check('log lines', await cdp.evaluate(`document.querySelectorAll('#logLines .logline').length > 5`), true);
  await cdp.evaluate(`document.querySelector('[data-act="toggle-live"]').click()`);
  await sleep(80);
  check('log paused', await cdp.evaluate(`document.querySelector('[data-act="toggle-live"]').getAttribute('aria-pressed')`), 'false');
  await cdp.evaluate(`document.querySelector('.chip[data-level="warn"]').click()`);
  await sleep(80);
  check('warn filter', await cdp.evaluate(`[...document.querySelectorAll('#logLines .logline')].filter(el => el.style.display !== 'none').every(el => el.dataset.level === 'warn')`), true);
  await cdp.evaluate(`document.querySelector('[data-act="close-log"]').click()`);

  await cdp.evaluate(`document.querySelector('[data-tab="links"]').click()`);
  await sleep(100);
  await cdp.evaluate(`document.querySelector('#connChip').click()`);
  await sleep(160);
  await cdp.evaluate(`document.querySelector('[data-switch="wf02"]').click()`);
  await sleep(220);
  check('wf02 active', await cdp.evaluate(`document.querySelector('#chipCode').textContent`), 'WF-02');

  await cdp.evaluate(`document.querySelector('[data-tab="deck"]').click()`);
  await sleep(1300);
  check('deck locked note', await cdp.evaluate(`!document.querySelector('#deckAdminNote').hidden`), true);
  check('uptime locked', await cdp.evaluate(`document.querySelector('#uptime').textContent`), '—');

  await goManage('behavior');
  await sleep(150);
  check('behavior locked', await cdp.evaluate(`!document.querySelector('#behaviorLocked').hidden`), true);

  await goManage('updates');
  await sleep(150);
  check('updates locked', await cdp.evaluate(`!document.querySelector('#updatesLocked').hidden`), true);

  await goManage('adapters');
  await sleep(100);
  await goManage('tasks');
  await sleep(100);
  check('tasks locked', await cdp.evaluate(`!document.querySelector('#tasksLocked').hidden`), true);
  await goManage('kb');
  await sleep(100);
  check('kb locked', await cdp.evaluate(`!document.querySelector('#kbLocked').hidden`), true);

  await goManage('updates');
  await sleep(120);
  await cdp.evaluate(`document.querySelector('#updatesLocked [data-act="unlock-admin"]').click()`);
  await sleep(200);
  check('unlock sheet', await cdp.evaluate(`!document.querySelector('#sheet').hidden`), true);
  await cdp.evaluate(`document.querySelector('#admPass').value='secret'; document.querySelector('[data-act="admin-login"]').click();`);
  await sleep(1100);
  check('updates unlocked', await cdp.evaluate(`document.querySelector('#updatesLocked').hidden`), true);
  check('version visible', await cdp.evaluate(`document.querySelector('#verNow').textContent`), '4.29.7');

  await cdp.evaluate(`document.querySelector('[data-tab="links"]').click()`);
  await sleep(120);
  await cdp.evaluate(`document.querySelector('[data-conn-edit="wf01"]').click()`);
  await sleep(160);
  check('conn edit open', await cdp.evaluate(`!!document.querySelector('#fName')`), true);
  check('password keep', await cdp.evaluate(`document.querySelector('#fPass').placeholder`), '已保存，留空保持不变');
  check('password stored hint', await cdp.evaluate(`document.querySelector('#sheetBody').textContent.includes('密码加密保存在设备密钥库')`), true);
  await cdp.evaluate(`document.querySelector('#fName').value='主控机'; document.querySelector('[data-act="save-conn"]').click()`);
  await sleep(180);
  check('conn renamed', await cdp.evaluate(`state.profiles[0].name`), '主控机');

  await cdp.evaluate(`document.querySelector('#connChip').click()`);
  await sleep(160);
  await cdp.evaluate(`document.querySelector('[data-act="add-conn"]').click()`);
  await sleep(160);
  check('totp optional', await cdp.evaluate(`document.querySelector('#sheetBody').textContent.includes('两步验证码（可选）')`), true);
  await cdp.evaluate(`document.querySelector('#fKey').value='astr_test'; document.querySelector('#fUser').value='admin'; document.querySelector('#fPass').value='secret'; document.querySelector('[data-act="save-conn"]').click()`);
  await sleep(200);
  check('key and admin coexist', await cdp.evaluate(`state.profiles[state.profiles.length-1].auth.key && state.profiles[state.profiles.length-1].auth.admin`), true);
  check('password saved', await cdp.evaluate(`state.profiles[state.profiles.length-1].auth.hasPassword`), true);
  check('totp not stored', await cdp.evaluate(`!('totp' in state.profiles[state.profiles.length-1].auth)`), true);

  const themeBefore = await cdp.evaluate(`document.documentElement.dataset.theme`);
  await cdp.evaluate(`document.querySelector('#themeBtn').click()`);
  await sleep(100);
  check('theme toggled', await cdp.evaluate(`document.documentElement.dataset.theme !== '${themeBefore}'`), true);
  check('theme aria', await cdp.evaluate(`document.querySelector('#themeBtn').getAttribute('aria-pressed') === String(document.documentElement.dataset.theme === 'dark')`), true);
  check('theme contrast var', await cdp.evaluate(`getComputedStyle(document.body).getPropertyValue('--ink').trim().length > 0`), true);

  check('runtime errors', cdp.errors, []);
  cdp.close();
} finally {
  child.kill();
  await sleep(300);
  try { rmSync(profileDir, { recursive: true, force: true, maxRetries: 3 }); } catch { /* profile dir may stay locked briefly */ }
}

const failed = checks.filter((c) => !c.ok);
console.log(`\n${checks.length - failed.length}/${checks.length} checks passed`);
process.exit(failed.length ? 1 : 0);
