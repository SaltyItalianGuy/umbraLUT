// Umbra Studio. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
// The small installer against a folder as the card and the pretend camera of the desktop tests, never a real one.
// Build it first: desktop\build.ps1, then web\helper\build.ps1 -Apk ... -Test
// node web/test/helper.js <folder for screenshots>
const { spawn } = require('child_process'), version = require('../dist/helper.json').version, { check } = require('./edge.js'), { make } = require('../helper/looks.js'), Engine = require('../../desktop/engine.js')
const fs = require('fs'), os = require('os'), path = require('path'), out = path.resolve(process.argv[2]), built = path.join(__dirname, '../dist/umbraLUT-Installer-test.exe'), http = require('http'), packs = path.join(__dirname, '../dist/umbraLUT-looks')
// The installer runs from an empty folder, so it has to fetch the looks from this pretend GitHub release. asked: what it fetched.
const alone = fs.mkdtempSync(path.join(os.tmpdir(), 'helper-exe-')), exe = path.join(alone, 'umbraLUT-Installer-test.exe'); fs.copyFileSync(built, exe)
let site = 'ok', asked = []; const web = http.createServer((q, s) => {
  asked.push(q.url); const f = path.join(packs, path.basename(q.url)); if (site === 'gone' || !q.url.startsWith('/release/') || !fs.existsSync(f)) { s.writeHead(404); return s.end('no') }
  const b = Buffer.from(fs.readFileSync(f)); if (site === 'damaged') b[1000] ^= 1; if (site === 'cut' && asked.length === 1) { s.writeHead(200, { 'content-length': b.length }); s.write(b.subarray(0, 90000)); return setTimeout(() => s.destroy(), 200) } s.end(b)
}), SITE = 'http://localhost:9641/release/'
const left = () => fs.readdirSync(os.tmpdir()).filter(f => /^Alder(Studio|Installer)-/.test(f)), before = new Set(left())
/** Runs the installer once. fill puts files on the card first. Returns its texts, the card, and what was on it when the camera was switched over. */
const run = (name, mode, { state = 'ok', skip, fill, at = SITE, from = exe } = {}) => new Promise(ok => { asked = []
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'helper-test-')), plan = path.join(dir, 'plan.txt'), card = path.join(dir, 'card'), list = path.join(dir, 'list.txt'), text = f => { f = path.join(dir, f); return fs.existsSync(f) ? fs.readFileSync(f, 'utf8') : '' }
  fs.mkdirSync(path.join(card, 'DCIM'), { recursive: true }); fs.writeFileSync(path.join(card, 'DCIM', 'DSC0001.JPG'), 'photo'); if (fill) fill(path.join(card, 'ALDER'))
  fs.writeFileSync(plan, [path.join(__dirname, '../../desktop/test/camera.py'), 'ALDER_CAMERA=' + mode, 'ALDER_CAMERA_SLOW=2', 'ALDER_CAMERA_NOW=' + version, 'ALDER_CARD=' + card, 'ALDER_CARD_LIST=' + list, 'ALDER_SSL=' + path.join(process.env.LOCALAPPDATA, 'Programs/Python/Python312/DLLs')].join('\r\n'))
  spawn(from, { env: { ...process.env, ALDER_SITE: at, ALDER_PLAN: plan, ALDER_OUT: dir, ALDER_CARD: card, ALDER_STATE: state, ...(skip && { ALDER_SKIP: '1' }) }, stdio: 'ignore' }).on('exit', () => {
    const files = Object.fromEntries(fs.readdirSync(card, { recursive: true, withFileTypes: true }).filter(e => e.isFile()).map(e => { const f = path.join(e.parentPath, e.name); return [path.relative(card, f).replace(/\\/g, '/'), fs.readFileSync(f)] }))
    const r = { text: text('result.txt') || 'no result', blocked: text('blocked.txt'), without: text('without.txt'), then: text('list.txt').split(/\r?\n/).map(f => f.replace(/\\/g, '/')), files }
    for (const f of fs.readdirSync(dir)) if (f.endsWith('.png')) fs.copyFileSync(path.join(dir, f), path.join(out, `helper-${name}-${f}`)); fs.rmSync(dir, { recursive: true, force: true }); ok(r)
  })
})
const flat = t => t.replace(/\n+/g, ' | ')
;(async () => {
  const want = make(), full = r => want.every(([n, d]) => r.files['ALDER/' + n]?.equals(Buffer.from(d))), only = r => Object.keys(r.files).length, none = r => only(r) === 1
  const put = (dir, n, d) => { const f = path.join(dir, n); fs.mkdirSync(path.dirname(f), { recursive: true }); fs.writeFileSync(f, d) }
  await new Promise(ok => web.listen(9641, 'localhost', ok)); let r = await run('good', 'good'); console.log(flat(r.text)); check(asked.length === 5, 'fetches the five looks')
  check(new RegExp('^done\\numbraLUT ' + version.replace(/\./g, '\\.') + ' is installed\\n5 looks are on the card\\.').test(r.text) && /eject: The camera is ejected/.test(r.text), 'installs, and says how many looks are there')
  check(full(r) && only(r) === want.length + 1, 'the card has exactly the files Studio would write')
  check(want.every(([n]) => r.then.includes('ALDER/' + n)) && r.then.length === want.length + 1, 'all of them were there before the camera was switched over')
  r = await run('own', 'good', { fill: d => { put(d, 'MINE.ALT', 'my look'); put(d, 'KODAKGOL.ALR', 'mine too'); put(d, 'APP.TXT', 'umbraLUT 0.17 look 3\r\n') } })
  check(/^done/.test(r.text) && /One look is on the card/.test(r.text) && only(r) === 4 && String(r.files['ALDER/MINE.ALT']) === 'my look', 'a card with looks stays as it is: ' + flat(r.text)); check(!asked.length, 'and nothing is downloaded for it')
  const half = want.filter(([n]) => /^KODAKGOL|^KODAKPOR.ALR/.test(n))
  r = await run('half', 'good', { fill: d => { for (const [n, b] of half) put(d, n, b); put(d, 'CINESTIL.ALR', 'not ours'); put(d, 'SAMPLE/BEFORE.SMP', 'another picture') } })
  check(/4 looks are on the card/.test(r.text) && String(r.files['ALDER/CINESTIL.ALR']) === 'not ours' && !r.files['ALDER/CINESTIL.ALT'] && String(r.files['ALDER/SAMPLE/BEFORE.SMP']) === 'another picture' && Object.keys(r.files).filter(f => /SMP$/.test(f)).length === 1, 'an interrupted copy is finished, and nothing is replaced: ' + flat(r.text))
  for (const [state, words] of [['locked', /card is locked/], ['mode', /Mass Storage/], ['nocard', /no card in it/], ['unused', /take one photo/]]) { r = await run(state, 'good', { state }); check(/^failed/.test(r.text) && words.test(r.text) && none(r) && r.then[0] === '', state + ': ' + flat(r.text)) }
  r = await run('small', 'good', { state: 'ok 50000000' }); check(/^failed/.test(r.text) && /too little room/.test(r.text) && none(r), 'full: ' + flat(r.text))
  r = await run('other', 'good', { state: 'model ILCE-6000' }); check(/^failed/.test(r.text) && /This is a Sony ILCE-6000/.test(r.text) && none(r) && r.then[0] === '', 'another camera: ' + flat(r.text))
  r = await run('later', 'good', { state: 'locked', skip: true }); check(/card is locked/.test(r.blocked) && /not on the card yet/.test(r.without) && /5 looks are on the card/.test(r.text) && full(r) && r.then.length === 1, 'without the looks, then copies them: ' + flat(r.text))
  r = await run('beside', 'good', { at: '', from: built }); check(/5 looks are on the card/.test(r.text) && full(r) && !asked.length, 'a folder next to it works without internet')
  site = 'cut'; r = await run('cut', 'good'); check(/5 looks are on the card/.test(r.text) && full(r) && asked.length === 6, 'a download that breaks off is tried again')
  // The test presses "Copy looks" once by itself, so these also try the second time.
  for (const [how, at, words] of [['gone', SITE, /did not give out/], ['damaged', SITE, /arrived damaged/], ['offline', 'http://localhost:9642/release/', /Check the internet/], ['nowhere', '', /not next to this program/]]) { site = how; r = await run(how, 'good', { at }); check(/^done/.test(r.text) && words.test(r.without) && /not on the card yet. To try again/.test(r.without) && /still missing/.test(r.text) && none(r), how + ': installs the app, writes no look: ' + flat(r.without) + ' || ' + flat(r.text)) }
  site = 'ok'
  for (const [mode, words] of [['model', /This is a Sony ILCE-6000/], ['unknown', /did not say which model/], ['refused', /did not accept/], ['unsupported', /does not accept apps/], ['silent', /stopped answering/]]) { r = await run(mode, mode); check(/^failed/.test(r.text) && words.test(r.text), mode + ': ' + flat(r.text)) }
  r = await run('none', 'none', { state: 'none' }); check(/^failed/.test(r.text) && /No camera found/.test(r.text) && none(r), 'none: ' + flat(r.text))
  check(left().every(f => before.has(f)), 'nothing left in the temporary folder'); web.close(); web.closeAllConnections(); fs.rmSync(alone, { recursive: true, force: true })
})()
