// Umbra Studio. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
// Opens Microsoft Edge with a profile of its own and drives it, for the tests here.
const { spawn } = require('child_process'), http = require('http'), fs = require('fs'), path = require('path'), os = require('os'), wait = t => new Promise(r => setTimeout(r, t))
const TYPES = { '.js': 'text/javascript', '.html': 'text/html', '.json': 'application/json' }
/** Serves these folders, the first one that has the file wins. */
const serve = (port, ...folders) => http.createServer((q, s) => { const u = decodeURIComponent(new URL(q.url, 'http://x').pathname), f = folders.map(d => path.join(d, u === '/' ? 'index.html' : u)).find(f => fs.existsSync(f)); if (!f) { s.statusCode = 404; s.end(); return } s.setHeader('content-type', TYPES[path.extname(f)] || 'application/octet-stream'); s.end(fs.readFileSync(f)) }).listen(port, '127.0.0.1')
async function edge(url, port, { width = 1440, height = 900, flags = [], show = false } = {}) {
  const home = fs.mkdtempSync(path.join(os.tmpdir(), 'alder-web-')), errors = []
  const app = spawn('C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe', [`--remote-debugging-port=${port}`, '--user-data-dir=' + home, '--no-first-run', '--no-default-browser-check', '--disable-sync', '--mute-audio', `--window-size=${width},${height}`, ...(show ? [] : ['--headless=new']), ...flags, 'about:blank'], { stdio: 'ignore' })
  const pages = async () => (await (await fetch(`http://127.0.0.1:${port}/json`)).json()).filter(t => t.type === 'page')
  const attach = async p => {
    const ws = new WebSocket(p.webSocketDebuggerUrl), calls = new Map(); let id = 0; await new Promise(r => ws.onopen = r)
    ws.onmessage = e => { const m = JSON.parse(e.data); if (m.id) { calls.get(m.id)(m); calls.delete(m.id) } else if (m.method === 'Runtime.exceptionThrown') errors.push(m.params.exceptionDetails.exception?.description || m.params.exceptionDetails.text) }
    const send = (method, params = {}) => new Promise((ok, no) => { calls.set(++id, m => m.error ? no(Error(m.error.message)) : ok(m.result)); ws.send(JSON.stringify({ id, method, params })) })
    // el, app and $ are the element, its inside (see web.ready) and its getElementById
    const run = async code => { const r = await send('Runtime.evaluate', { expression: `(async()=>{const el=document.querySelector('alder-studio'),app=el&&el.app,$=n=>el.shadowRoot.getElementById(n);${code}})()`, awaitPromise: true, returnByValue: true, userGesture: true }); if (r.exceptionDetails) throw Error(r.exceptionDetails.exception?.description || r.exceptionDetails.text); return r.result.value }
    await send('Runtime.enable'); await send('Page.enable')
    return { send, run, errors, go: async u => { await send('Page.navigate', { url: u }); await wait(600) },
      until: async (code, what, ms = 60000) => { const t = Date.now(); while (Date.now() - t < ms) { if (await run(`return !!(${code})`).catch(() => false)) return check(true, what); await wait(100) } check(false, what + ': ' + await run(`return el.shadowRoot.textContent.trim().slice(0,150)+' | '+$('cardText')?.textContent+' | '+$('toast')?.textContent`).catch(e => e.message)) },
      size: (width, height) => send('Emulation.setDeviceMetricsOverride', { width, height, deviceScaleFactor: 1, mobile: false }),
      shot: async f => fs.writeFileSync(f, Buffer.from((await send('Page.captureScreenshot')).data, 'base64')),
      key: async (key, code) => { for (const type of ['keyDown', 'keyUp']) await send('Input.dispatchKeyEvent', { type, key, code: key, windowsVirtualKeyCode: code }) } }
  }
  let p; for (let i = 0; i < 80 && !p; i++) { await wait(250); try { p = (await pages())[0] } catch { } } if (!p) throw Error('Edge did not open')
  const page = await attach(p); if (url) await page.go(url)
  return { page, errors, tab: async u => { const t = await (await fetch(`http://127.0.0.1:${port}/json/new?about:blank`, { method: 'PUT' })).json(), q = await attach(t); await q.go(u); return q }, close: async () => { await page.send('Browser.close').catch(() => {}); for (let i = 0; i < 20; i++) { await wait(250); try { fs.rmSync(home, { recursive: true, force: true }); return } catch { } } } }
}
const began = Date.now(), check = (ok, what) => { console.log(ok ? 'PASS' : 'FAIL', what, ((Date.now() - began) / 1000).toFixed(1) + ' s'); if (!ok) process.exitCode = 1; return ok }
module.exports = { edge, serve, check, wait }
