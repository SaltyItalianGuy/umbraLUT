// Umbra Studio. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
// Compares the graphics card with the processor. The colour calculation exists twice, in engine.js and in the shader of gpu.js, so
// run this after every change to one of them: node test/gpu.js [folder with looks] [photo.jpg]
// Every kind of edit, every RAW program, every kind of step of an opened LUT. It needs Microsoft Edge and a graphics card.
const { spawn } = require('child_process'), http = require('http'), fs = require('fs'), path = require('path'), os = require('os'), root = path.join(__dirname, '..'), [folder, photo] = process.argv.slice(2), wait = t => new Promise(r => setTimeout(r, t))
const files = [...['gold200.look.json', 'camera/kodak-portra-400.look.json', 'camera/kodak-ektachrome-e100.look.json', 'camera/cinestill-50d.look.json', 'camera/aerochrome-style.look.json'].map(f => path.join(root, f)), ...(folder ? fs.readdirSync(folder).filter(f => f.endsWith('.look.json')).map(f => path.join(folder, f)) : [])]
/** Runs in the page. */
async function compare(hasPhoto) {
  const out = [], G = GpuCode(Engine), E = Engine, N = E.neutral, z = o => E.BANDS.map((_, i) => o[i] || 0); let bad = 0
  out.push((await G.open()).name)
  const saved = (await (await fetch('/looks')).json()).map(t => Looks.read(t)), film = saved[1].lut, look = (name, edits = {}, lut = film, amount = 1, editor = 'DARKTABL') => ({ name, lut, amount, editor, edits: { ...N(), ...edits } }), list = saved.map(l => ({ name: l.name, lut: l.lut, amount: l.amount, edits: l.edits, editor: 'DARKTABL' }))
  for (const k of Object.keys(N())) { const v = N()[k]; if (['shadowHue', 'lightHue', 'balance'].includes(k)) continue; if (!Array.isArray(v)) for (const x of [-100, 100]) list.push(look(k + ' ' + x, { [k]: x, balance: 30, shadowHue: 200 })); else for (const s of [-1, 1]) list.push(look(k + (s < 0 ? ' down' : ' up'), { [k]: v.map((_, i) => s * (k === 'hue' ? [720, -300, 90, 400] : k === 'sat' ? [300, -100, 60, 150] : k === 'lum' ? [300, -300, 100, -60] : [100, -100, 50, 20])[i % 4]) })) }
  list.push(look('ranges', { hue: z({ 5: 200 }), sat: z({ 5: 60, 1: -40 }), lum: z({ 0: 200 }), range: { 5: { hue: [-60, -20, 30, 40], sat: [5, 20, 80, 100], lum: [0, 10, 90, 100] }, 0: { hue: [-10, -5, 5, 10] } } }), look('mask ranges', { maskExposure: [60, -20, -70], maskHue: [20, 0, -50], maskRange: { 0: [0, 0, 35, 45], 2: [70, 71, 100, 100] } }), look('no LUT', { contrast: 40, saturation: 30 }, null), look('strength 60', { contrast: 20 }, film, .6), look('strength 150', {}, film, 1.5))
  for (const e of E.EDITORS) list.push(look('RAW ' + e.name, { contrast: 20, saturation: 20 }, film, 1, e.id))
  const cube = E.makeLut(70, c => [c[0] ** 1.2, c[1] ** .9, .1 + .85 * c[2]]), curve = p => Float32Array.from({ length: 1024 }, (_, i) => (i / 1023) ** p), step = (name, ...chain) => list.push(look(name, { contrast: 10 }, { ...cube, chain }))
  step('70 steps', cube); step('scale', { kind: 'scale', by: [1.1, .9, 1], add: [-.05, .05, 0], low: 0, high: 1 }, cube); step('scale, open', { kind: 'scale', by: [1.1, .9, 1], add: [-.05, .05, 0] }, cube); step('curves', { kind: 'curves', lists: [curve(.8), curve(1), curve(1.3)] }, cube)
  step('places', { kind: 'places', lists: [curve(1.5), curve(1), curve(2)] }, cube); step('matrix', { kind: 'matrix', m: [.9, .1, 0, 0, .05, .9, .05, 0, 0, .1, .9, .01] }, cube); step('cdl', { kind: 'cdl', slope: [1.1, 1, .9], offset: [0, .02, -.01], power: [1, .9, 1.2], sat: 1.2 }); step('linear', { kind: 'linear' }); for (const name of Object.keys(E.LOGCURVES)) step(name, { kind: 'linear' }, { kind: 'log', name }, cube)
  const lights = [E.PRESETS[0], E.PRESETS[3]], raw = x => [x >> 21, x << 11 >> 22, x << 21 >> 21], jpg = x => [x << 24 >> 24, x << 16 >> 24, x << 8 >> 24]
  // A few entries may be further off: at the edge of what a screen can show, the search for the strongest colour that still fits
  // can end on either side of a gap, with the processor too. Those are pure greens and blues no photo has.
  const judge = (a, b, parts) => { let n = 0, most = 0, far = 0; for (let i = 0; i < a.length; i++) if (a[i] !== b[i]) { n++; const p = parts(a[i]), q = parts(b[i]), d = Math.max(...p.map((x, k) => Math.abs(x - q[k]))); most = Math.max(most, d); if (d > 2) far++ } return { part: 100 * n / a.length, most, far } }
  let px, W, shown = [[0, 0, 0], [0, 0, 0]]
  if (hasPhoto) { const b = await createImageBitmap(await (await fetch('/photo')).blob()), s = 1440 / Math.max(b.width, b.height), c = new OffscreenCanvas(Math.round(b.width * s), Math.round(b.height * s)), x = c.getContext('2d'); x.drawImage(b, 0, 0, c.width, c.height); px = x.getImageData(0, 0, c.width, c.height).data; W = c.width }
  let worst = { raw: 0, jpeg: 0 }, rows = 0
  for (const l of list) {
    const lut = E.compose(l.lut, l.amount, l.edits), t = E.tableFromLook(l, E.BLUE, lut), g = await G.run(l, lights, lut, [G.RAW(0), G.RAW(1), G.JPEG]), j = judge(g[2], new Uint32Array(t.buffer), jpg), r = judge(g[1], E.rawTable(l, l.editor, lights[1].slice(1, 3)), raw)
    const fine = j.part < .5 && j.far <= 5 && r.part < 1 && r.far < 600; if (!fine) bad++; worst.raw = Math.max(worst.raw, r.part); worst.jpeg = Math.max(worst.jpeg, j.part); rows++
    if (!fine || r.most > 2) out.push(`${fine ? 'ok  ' : 'FAIL'} ${l.name}: JPEG ${j.part.toFixed(3)}% most ${j.most}, RAW ${r.part.toFixed(3)}% most ${r.most}, ${r.far} by more than 2`)
    try { G.check(l, lights, [g[0], g[1]]) } catch (e) { bad++; out.push('FAIL ' + l.name + ': ' + e.message) }
    if (px) { // the picture while a slider moves against the finished one, old way and new way
      const end = E.cameraView(new Uint8Array(g[2].buffer), px).data, now = E.applyLut(l.lut && l.lut.chain ? E.compose({ n: l.lut.n, data: l.lut.data }, l.amount, l.edits) : lut, px), card = await G.photo(l, px)
      const s = [now, card].map(p => { let sum = 0, most = 0, n = 0, off = 0; for (let i = 0; i < px.length; i += 4 * 37) { const d = E.deltaE([p[i] / 255, p[i + 1] / 255, p[i + 2] / 255], [end[i] / 255, end[i + 1] / 255, end[i + 2] / 255]); sum += d; most = Math.max(most, d); if (d > 2) off++; n++ } return [sum / n, most, 100 * off / n] })
      s.forEach((v, k) => v.forEach((x, i) => shown[k][i] = Math.max(shown[k][i], x))); if (list.indexOf(l) < saved.length || s[1][0] > s[0][0] + .05) out.push(`     ${l.name}, slider against finished, colour difference mean / most / % over 2: before ${s[0].map(x => x.toFixed(2)).join(' / ')}, card ${s[1].map(x => x.toFixed(2)).join(' / ')}`)
    }
  }
  out.push(`${rows} looks, ${bad} failed. Entries that differ at most: JPEG ${worst.jpeg.toFixed(3)}%, RAW ${worst.raw.toFixed(3)}%`); if (px) out.push(`Slider against finished, worst look: before ${shown[0].map(x => x.toFixed(2)).join(' / ')}, card ${shown[1].map(x => x.toFixed(2)).join(' / ')}`)
  return { out, bad }
}
const page = '<title>Alder test</title>' + ['engine.js', 'liveview.js', 'luts.js', 'looks.js', 'gpu.js'].map(f => `<script src=${f}></script>`).join('')
const server = http.createServer((q, s) => { const u = q.url.slice(1); s.setHeader('content-type', u.endsWith('.js') ? 'text/javascript' : 'text/html'); s.end(u === 'looks' ? JSON.stringify(files.map(f => fs.readFileSync(f, 'utf8'))) : u === 'photo' ? fs.readFileSync(photo) : /^\w+\.js$/.test(u) ? fs.readFileSync(path.join(root, u)) : page) }).listen(9471, '127.0.0.1')
;(async () => {
  const home = fs.mkdtempSync(path.join(os.tmpdir(), 'alder-gpu-')), app = spawn('C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe', ['--remote-debugging-port=9472', '--user-data-dir=' + home, '--no-first-run', '--window-size=500,400', '--app=http://localhost:9471/'], { stdio: 'ignore' }); let p
  for (let i = 0; i < 60 && !p; i++) { await wait(250); try { p = (await (await fetch('http://127.0.0.1:9472/json')).json()).find(t => t.type === 'page' && t.url.includes('9471')) } catch {} }
  const ws = new WebSocket(p.webSocketDebuggerUrl); await new Promise(r => ws.onopen = r); await wait(1500)
  const m = await new Promise(ok => { ws.onmessage = e => { const m = JSON.parse(e.data); if (m.id === 1) ok(m) }; ws.send(JSON.stringify({ id: 1, method: 'Runtime.evaluate', params: { expression: `(${compare})(${!!photo})`, awaitPromise: true, returnByValue: true } })) }), r = m.result && m.result.result && m.result.result.value
  console.log(r ? r.out.join('\n') : 'FAIL ' + JSON.stringify(m)); process.exitCode = r && !r.bad ? 0 : 1
  ws.send(JSON.stringify({ id: 2, method: 'Browser.close' })); await wait(1500); server.close(); server.closeAllConnections(); ws.close(); try { fs.rmSync(home, { recursive: true, force: true }) } catch {}
})()
