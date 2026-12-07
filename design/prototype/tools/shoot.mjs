/* Capture exact 390脳844 @2x screenshots through the DevTools protocol.
   usage: node shoot.mjs [shotName ...]
*/
import { spawn } from 'node:child_process';
import { writeFileSync, mkdirSync, rmSync } from 'node:fs';
import { join } from 'node:path';
import { pathToFileURL } from 'node:url';
import { tmpdir } from 'node:os';

const EDGE = 'C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe';
const PORT = 9300 + Math.floor(Math.random() * 600);
const here = import.meta.dirname;
const protoDir = join(here, '..');
const outDir = join(protoDir, 'shots');
const indexUrl = pathToFileURL(join(protoDir, 'index.html')).href;
const profileDir = join(tmpdir(), `edge-cdp-shots-${process.pid}-${Date.now()}`);

mkdirSync(outDir, { recursive: true });
rmSync(profileDir, { recursive: true, force: true });

const child = spawn(EDGE, [
  '--headless=new', '--disable-gpu', '--hide-scrollbars', '--no-first-run',
  '--disable-extensions', '--mute-audio',
  `--remote-debugging-port=${PORT}`,
  `--user-data-dir=${profileDir}`,
  'about:blank'
], { stdio: 'ignore', detached: false });

const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

async function endpoint(path) {
  for (let i = 0; i < 60; i++) {
    try {
      const res = await fetch(`http://127.0.0.1:${PORT}${path}`);
      if (res.ok) return await res.json();
    } catch { /* not up yet */ }
    await sleep(150);
  }
  throw new Error('CDP endpoint never came up');
}

class CDP {
  constructor(url) {
    this.ws = new WebSocket(url);
    this.seq = 0;
    this.pending = new Map();
    this.ready = new Promise((res, rej) => {
      this.ws.addEventListener('open', res, { once: true });
      this.ws.addEventListener('error', rej, { once: true });
    });
    this.ws.addEventListener('message', (ev) => {
      const msg = JSON.parse(ev.data);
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
  close() { try { this.ws.close(); } catch { /* noop */ } }
}

const shots = [
  ['design-system', '', '', 'design-system.html'],
  ['links', 'view=links&shot=1'],
  ['about', 'view=about&shot=1'],
  ['about-dark', 'view=about&shot=1&theme=dark'],
  ['manage', 'view=manage&shot=1'],
  ['deck', 'view=deck&shot=1'],
  ['chat', 'view=chat&shot=1'],
  ['chat-thinking', 'view=chat&shot=1', `new Promise(r=>{const t=document.querySelector('#msgList [data-think]'); if(t) t.click(); setTimeout(()=>{const l=document.querySelector('#msgList [data-tool]'); if(l) l.click(); setTimeout(r,320);},160);})`],
  ['chat-attachment', 'view=chat&shot=1', `new Promise(r=>{document.querySelector('[data-act="attach"]').click();setTimeout(()=>{document.querySelector('#sheetBody [data-attach]').click();setTimeout(r,1600);},200);})`],
  ['chat-file', 'view=chat&shot=1', `new Promise(r=>{document.querySelector('[data-act="attach"]').click();setTimeout(()=>{document.querySelector('#sheetBody [data-attach]').click();setTimeout(()=>{document.querySelector('#msgInput').value='看下这个附件';document.querySelector('#composer').requestSubmit();setTimeout(r,5200);},1500);},200);})`],
  ['chat-file-dark', 'view=chat&shot=1&theme=dark', `new Promise(r=>{document.querySelector('[data-act="attach"]').click();setTimeout(()=>{document.querySelector('#sheetBody [data-attach]').click();setTimeout(()=>{document.querySelector('#msgInput').value='看下这个附件';document.querySelector('#composer').requestSubmit();setTimeout(r,5200);},1500);},200);})`],
  ['chat-image', 'view=chat&shot=1', `new Promise(r=>{document.querySelector('[data-act="attach"]').click();setTimeout(()=>{const rows=[...document.querySelectorAll('#sheetBody [data-attach]')];(rows.find(x=>x.textContent.includes('cover.png'))||rows[0]).click();setTimeout(()=>{document.querySelector('#msgInput').value='看下这张图';document.querySelector('#composer').requestSubmit();setTimeout(r,5200);},1400);},200);})`],
  ['chat-quote', 'view=chat&shot=1', `new Promise(r=>{document.querySelector('#msgList [data-msg-more]').click();setTimeout(()=>{document.querySelector('[data-msg-act="reply"]').click();setTimeout(()=>{document.querySelector('#msgInput').value='按这个方向继续';setTimeout(()=>{document.querySelector('#composer').requestSubmit();setTimeout(r,5200);},300);},250);},250);})`],
  ['sessions', 'view=chat&shot=1&sheet=sessions'],
  ['chat-config', 'view=chat&shot=1&sheet=chatconfig'],
  ['adapters', 'view=adapters&shot=1'],
  ['behavior', 'view=behavior&shot=1'],
  ['history', 'view=history&shot=1'],
  ['provider-new', 'view=provider-new&shot=1'],
  ['adapter-edit', 'view=adapters&shot=1&sheet=adapter-edit&adapter=a1'],
  ['provider-detail', 'view=provider-detail&shot=1'],
  ['provider-model', 'view=provider-detail&shot=1&sheet=model'],
  ['changelog', 'view=updates&shot=1&sheet=changelog&v=4.31.0'],
  ['providers', 'view=providers&shot=1'],
  ['providers-bottom', 'view=providers&shot=1', `new Promise(r=>{document.querySelector('#main').scrollTop=99999;setTimeout(r,300);})`],
  ['mcp', 'view=mcp&shot=1'],
  ['skills', 'view=skills&shot=1'],
  ['plugin-doc-from-sheet', 'view=plugins&shot=1', `new Promise(r=>{document.querySelector('#pluginList .plugin__main').click();setTimeout(()=>{document.querySelector('[data-act="plugin-doc"]').click();setTimeout(r,400);},250);})`],
  ['plugin-doc', 'view=plugin-doc&shot=1'],
  ['plugin-source', 'view=plugins&shot=1&sheet=plugin-source&plugin=p2'],
  ['plugin-failed', 'view=plugins&shot=1&sheet=plugin&plugin=p6'],
  ['plugin-actions', 'view=plugins&shot=1&sheet=plugin&plugin=p1'],
  ['plugin-update', 'view=plugins&shot=1&sheet=plugin&plugin=p2'],
  ['t2i-detail', 'view=t2i-detail&shot=1'],
  ['plugins', 'view=plugins&shot=1'],
  ['plugin-detail', 'view=plugins&shot=1&sheet=plugin&plugin=p1'],
  ['plugin-config', 'view=plugins&shot=1&sheet=config&plugin=p1'],
  ['plugin-webview', 'view=plugins&shot=1&webview=p1:dashboard'],
  ['kb-search', 'view=adapters&seg=kb&shot=1&sheet=kb&kb=k1&q=版本更新'],
  ['plugin-config-dark', 'view=adapters&seg=plugins&shot=1&sheet=config&plugin=p1&theme=dark'],
  ['kb-search-dark', 'view=adapters&seg=kb&shot=1&sheet=kb&kb=k1&q=版本更新&theme=dark'],
  ['plugin-detail-dark', 'view=plugins&shot=1&sheet=plugin&plugin=p1&theme=dark'],
  ['plugin-webview-dark', 'view=plugins&shot=1&webview=p1:dashboard&theme=dark'],
  ['kb', 'view=kb&shot=1'],
  ['personas', 'view=personas&shot=1'],
  ['market', 'view=plugins&shot=1&market=1'],
  ['personas-dark', 'view=personas&shot=1&theme=dark'],
  ['files-dark', 'view=files&shot=1&theme=dark'],
  ['market-dark', 'view=plugins&shot=1&market=1&theme=dark'],
  ['task-edit', 'view=task-edit&shot=1'],
  ['mcp-edit', 'view=mcp&shot=1&sheet=mcp-edit'],
  ['backup-confirm', 'view=backups&shot=1', `new Promise(r=>{document.querySelector('[data-act="backup-create"]').click();setTimeout(r,300);})`],
  ['tasks', 'view=tasks&shot=1'],
  ['notices', 'view=links&shot=1&notices=1'],
  ['backups', 'view=backups&shot=1'],
  ['locked-deck', 'profile=wf02&view=deck&shot=1'],
  ['locked-updates', 'profile=wf02&view=updates&shot=1'],
  ['unlock', 'profile=wf02&view=deck&shot=1&sheet=unlock'],
  ['locked-deck-dark', 'profile=wf02&view=deck&shot=1&theme=dark'],
  ['unlock-dark', 'profile=wf02&view=deck&shot=1&sheet=unlock&theme=dark'],
  ['tasks-dark', 'view=adapters&seg=tasks&shot=1&theme=dark'],
  ['notices-dark', 'view=links&shot=1&notices=1&theme=dark'],
  ['backups-dark', 'view=backups&shot=1&theme=dark'],
  ['update-confirm', 'view=updates&shot=1&sheet=confirm'],
  ['updates', 'view=updates&shot=1'],
  ['log', 'view=deck&shot=1&log=1'],
  ['conn-edit', 'view=links&shot=1&sheet=conn-edit&id=wf01'],
  ['conn-new-account', 'view=links&shot=1&sheet=add-conn', `new Promise(r=>{document.querySelector('[data-auth="account"]').click();setTimeout(r,300);})`],
  ['sheet-connections', 'view=links&shot=1&sheet=connections'],
  ['sheet-adapter', 'view=adapters&shot=1&sheet=add-adapter'],
  ['links-dark', 'view=links&shot=1&theme=dark'],
  ['deck-dark', 'view=deck&shot=1&theme=dark'],
  ['chat-dark', 'view=chat&shot=1&theme=dark'],
  ['adapters-dark', 'view=adapters&shot=1&theme=dark'],
  ['plugins-dark', 'view=plugins&shot=1&theme=dark'],
  ['updates-dark', 'view=updates&shot=1&theme=dark'],
  ['log-dark', 'view=deck&shot=1&theme=dark&log=1'],
  ['sheet-connections-dark', 'view=links&shot=1&theme=dark&sheet=connections'],
];

const wanted = process.argv.slice(2);
const list = wanted.length ? shots.filter(([n]) => wanted.includes(n)) : shots;

try {
  const info = await endpoint('/json/version');
  const tabs = await endpoint('/json/list');
  const page = tabs.find((t) => t.type === 'page');
  if (!page) throw new Error('no page target');
  const cdp = new CDP(page.webSocketDebuggerUrl);
  await cdp.ready;
  await cdp.send('Page.enable');
  await cdp.send('Emulation.setDeviceMetricsOverride', {
    width: 390, height: 844, deviceScaleFactor: 2, mobile: true,
    screenWidth: 390, screenHeight: 844
  });
  await cdp.send('Emulation.setEmulatedMedia', { features: [{ name: 'prefers-reduced-motion', value: 'no-preference' }] });

  for (const [name, query, setup, page] of list) {
    const base = page ? pathToFileURL(join(protoDir, page)).href : indexUrl;
    await cdp.send('Page.navigate', { url: query ? `${base}?${query}` : base });
    for (let i = 0; i < 50; i++) {
      const ready = await cdp.send('Runtime.evaluate', { expression: "!!document.querySelector('.dock__btn') && !document.querySelector('#boot')", returnByValue: true });
      if (ready.result?.value) break;
      await sleep(120);
    }
    await sleep(Number(process.env.SHOT_WAIT || 900));
    if (setup) {
      await cdp.send('Runtime.evaluate', { expression: setup, awaitPromise: true });
      await sleep(400);
    }
    const { data } = await cdp.send('Page.captureScreenshot', {
      format: 'png', fromSurface: true, captureBeyondViewport: false
    });
    const file = join(outDir, `${name}.png`);
    writeFileSync(file, Buffer.from(data, 'base64'));
    console.log(`shot ${name} -> ${file}`);
  }
  cdp.close();
  console.log(`browser ${info.Browser}`);
} finally {
  child.kill();
  await sleep(300);
  try { rmSync(profileDir, { recursive: true, force: true, maxRetries: 3 }); } catch { /* profile dir may stay locked briefly */ }
}


