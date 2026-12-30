// Umbra Studio. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
// The look files of the web version against those of the Windows program, byte for byte.
// node web/test/cards.js <folder with looks> <Umbra Studio.exe> [<second exe>] [nogpu]   The programs only see a pretend card and library.
const { edge, serve, check, wait } = require('./edge.js'), { spawn } = require('child_process'), fs = require('fs'), path = require('path'), os = require('os'), crypto = require('crypto')
const args = process.argv.slice(2), nogpu = args.includes('nogpu'), PORT = nogpu ? 9491 : 9481, [looks, ...exes] = args.filter(a => a !== 'nogpu'), APP = 'Alder 0.16 look 3', settings = JSON.stringify({ known: true, editorAsked: true, filmsKept: true, editor: 'DTSIGMOI', installed: { now: '0.16', seen: '0.16' } })
const files = fs.readdirSync(looks).filter(f => f.endsWith('.look.json')), sum = b => crypto.createHash('sha256').update(b).digest('hex').slice(0, 16), flags = nogpu ? ['--disable-gpu', '--disable-features=WebGPU'] : []
async function desktop(exe, port) {
  const base = fs.mkdtempSync(path.join(os.tmpdir(), 'alder-cards-')), card = path.join(base, 'card'), home = path.join(base, 'library'), alder = path.join(card, 'ALDER')
  fs.mkdirSync(path.join(card, 'DCIM'), { recursive: true }); fs.mkdirSync(alder); fs.writeFileSync(path.join(alder, 'APP.TXT'), APP); fs.mkdirSync(path.join(home, 'Looks'), { recursive: true }); fs.writeFileSync(path.join(home, 'settings.json'), settings); for (const f of files) fs.copyFileSync(path.join(looks, f), path.join(home, 'Looks', f))
  const app = spawn(exe, [`--remote-debugging-port=${port}`, '--disable-features=CalculateNativeWinOcclusion' + (nogpu ? ',WebGPU' : ''), '--disable-backgrounding-occluded-windows', ...flags.slice(0, 1), '--test-folder=' + card, '--test-library=' + home], { stdio: 'ignore' }), t = Date.now()
  const send = async (expression, method = 'Runtime.evaluate') => { const p = (await (await fetch(`http://127.0.0.1:${port}/json`)).json()).find(t => t.type === 'page'), ws = new WebSocket(p.webSocketDebuggerUrl); await new Promise((r, n) => { ws.onopen = r; ws.onerror = n }); const m = await new Promise(r => { ws.onmessage = e => r(JSON.parse(e.data)); ws.send(JSON.stringify({ id: 1, method, params: { expression, returnByValue: true } })) }); ws.close(); return m.result?.result?.value }
  let state = ''; while (Date.now() - t < 240000) { await wait(300); state = await send(`$('cardText').textContent+(gpu.on?'':' (no card: '+gpu.why+')')`).catch(() => ''); if (/up to date/.test(state || '')) break }
  const out = {}, read = (d, n) => { for (const f of fs.readdirSync(d)) { const p = path.join(d, f); if (fs.statSync(p).isDirectory()) read(p, n + f + '/'); else out[n + f] = sum(fs.readFileSync(p)) } }; read(alder, '')
  check(/up to date/.test(state), `${path.basename(exe)}: ${state}, ${Object.keys(out).length} files`); await send('', 'Browser.close').catch(() => {}); await wait(6000); try { fs.rmSync(base, { recursive: true, force: true }) } catch { } return out
}
async function browser() {
  const blank = fs.mkdtempSync(path.join(os.tmpdir(), 'alder-blank-')); fs.writeFileSync(path.join(blank, 'blank.html'), '<title>x</title>'); const server = serve(PORT, path.join(__dirname, '../dist'), blank)
  const at = `http://localhost:${PORT}/`, e = await edge(at + 'blank.html', PORT + 1, { flags }), p = e.page
  await p.run(`const db=await new Promise(ok=>{const q=indexedDB.open('alder-studio',1);q.onupgradeneeded=()=>{for(const n of ['looks','deleted','kept'])q.result.createObjectStore(n)};q.onsuccess=()=>ok(q.result)}),t=db.transaction(['looks','kept'],'readwrite');for(const [id,x] of ${JSON.stringify(files.map(f => [f.slice(0, -10), fs.readFileSync(path.join(looks, f), 'utf8')]))})t.objectStore('looks').put(x,id);t.objectStore('kept').put(true,'started');t.objectStore('kept').put(${JSON.stringify(settings)},'settings');await new Promise(r=>t.oncomplete=r);db.close()`)
  await p.go(at); await p.until(`app&&app.state.looks.length===${files.length}`, 'web: library open')
  await p.run(`const top=await(await navigator.storage.getDirectory()).getDirectoryHandle('CARD',{create:true});await top.getDirectoryHandle('DCIM',{create:true});const w=await(await(await top.getDirectoryHandle('ALDER',{create:true})).getFileHandle('APP.TXT',{create:true})).createWritable();await w.write('${APP}');await w.close();window.showDirectoryPicker=async()=>top`)
  await p.go(at); await p.until(`app`, 'web: open again')
  await p.run(`window.showDirectoryPicker=async()=>(await navigator.storage.getDirectory()).getDirectoryHandle('CARD');$('cardButton').click();[...$('cardList').querySelectorAll('button')].find(b=>/Choose the camera card/.test(b.textContent)).click()`)
  await p.until(`/up to date/.test($('cardText').textContent)`, 'web: all looks copied', 240000)
  const out = await p.run(`const out={},hash=async f=>[...new Uint8Array(await crypto.subtle.digest('SHA-256',await(await f.getFile()).arrayBuffer()))].map(b=>b.toString(16).padStart(2,'0')).join('').slice(0,16),read=async(d,n)=>{for await(const [k,h] of d.entries())if(h.kind==='directory')await read(h,n+k+'/');else out[n+k]=await hash(h)};await read(await(await(await navigator.storage.getDirectory()).getDirectoryHandle('CARD')).getDirectoryHandle('ALDER'),'');return out`)
  check(!e.errors.length, 'web: no errors ' + e.errors.join('\n')); await e.close(); server.close(); server.closeAllConnections(); return out
}
;(async () => {
  const all = await Promise.all([browser().then(r => ['web', r]), ...exes.map(async (x, i) => [path.basename(x), await desktop(path.resolve(x), PORT + 2 + i)])])
  const [, a] = all[0]; for (const [name, b] of all.slice(1)) { const names = [...new Set([...Object.keys(a), ...Object.keys(b)])].sort(), off = names.filter(n => a[n] !== b[n]); check(!off.length, `${names.length} files, web and ${name} ${off.length ? 'differ in ' + off.map(n => n + (a[n] ? b[n] ? '' : ' (only web)' : ' (only program)')).join(', ') : 'are the same'}`) }
})().catch(e => { console.log('FAIL', e); process.exit(1) })
