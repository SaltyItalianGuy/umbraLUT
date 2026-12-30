'use strict'
// Umbra Studio. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
const APP_NAME = 'Umbra Studio' // the only place the app's name is set, besides the title and the launcher
// The web version (../web) runs this same file with AlderWeb in reach. What a browser does differently is asked there.
const web = typeof AlderWeb === 'object' ? AlderWeb : null, page = web ? web.page : document
if (web) web.crc32 = Engine.crc32
const $ = id => page.getElementById(id)
$('brand').textContent = APP_NAME; if (!web) document.title = APP_NAME
/** Listens on the whole window. On a website only for what happens in the studio, whose parts the window itself cannot tell apart. */
const hear = (type, f, capture = false) => addEventListener(type, e => { if (!web || web.mine(e)) f(e) }, { capture, signal: web?.signal })
const spot = e => { const t = e.composedPath()[0]; return t.closest ? t : document.body }
const whole = () => Engine.FULL.map(p => p.slice()), plain = i => ({ width: i.width, height: i.height, data: i.data })

// pair: the look made from the two photos that are open now
const state = { looks: [], id: '', src: null, tgt: null, sq: whole(), tq: whole(), pair: '', view: 'one', lining: false, split: .5, band: 0, mask: 0, zoom: 0, fitted: 1, at: [.5, .5] } // zoom: see zoomTo. fitted: the zoom at which the whole photo fits
const look = () => state.looks.find(l => l.id === state.id)
/** A LUT without the untouched steps of its file, which can be large. Good enough while a slider moves and for small pictures. */
const light = t => t && t.chain ? { n: t.n, data: t.data } : t
const recipe = (l, n) => Engine.compose(l.lut, l.amount, l.edits, n)
const blank = l => (!l.lut || !l.amount) && Engine.isNeutral(l.edits)
/** Nothing for the camera yet. A look that only fixes the white balance changes no colours, but the camera still needs it. */
const unmade = l => blank(l) && !l.kelvin && !Film.has(l.film)

// ---- Slow work runs in the background, so the window never freezes ----
function worker() {
  const code = `const Engine=(${EngineCode})(),LiveView=(${LiveViewCode})(),Samples=(${SamplesCode})(Engine),Film=(${FilmCode})(),Photo=(${PhotoCode})(Engine,Film),Gpu=(${GpuCode})(Engine);
    const jpegTable=async(a,lut)=>{const [t]=await Gpu.run(a,[],lut,[Gpu.JPEG]);return new Uint8Array(t.buffer)}
    const photos=new Map();let kept={},small={},shared,held
    /** The graphics card as long as it works, else the processor. */
    let card=true;const fast=async(f,other)=>{if(card)try{return await f()}catch(x){card=false}return other()}
    const shows=l=>l.edits.show||l.edits.showMask
    /** Grain and halation of a look for the open photo, kept while they stay the same. */
    let filmed=null;const film=(l,p)=>{if(!l||!Film.has(l.film))return null;return filmed=Photo.film(p,l.film,filmed)}
    /** The same two around the look, on a small picture while a slider moves. */
    const soft={},moved=async(l,p,k,img,x,y,cell)=>{const f=film(l,p);if(!f)return quickly(l,img.data);if(soft.key!==k||soft.spot!==f.spot||soft.look!==f.key)Object.assign(soft,{key:k,spot:f.spot,look:f.key,data:Photo.glowSmall(f,img,x,y,cell)});return Photo.grainSmall(f,{width:img.width,height:img.height,data:await quickly(l,soft.data)},x,y,cell,soft)}
    /** The finished table of a look, kept while the look stays the same. */
    const table=async l=>{if(!l)return null;if(kept.key!==l.key){const slow=()=>Engine.tableFromLook(l,Engine.BLUE),t=shows(l)?slow():await fast(()=>jpegTable(l,Engine.compose(l.lut,l.amount,l.edits)),slow);kept={key:l.key,table:t}}return kept.table}
    /** A picture while a slider moves. The card needs a moment to start, the processor does it until then. */
    const quickly=async(l,data)=>{const slow=()=>Engine.applyLut(Engine.compose(l.lut&&l.lut.chain?{n:l.lut.n,data:l.lut.data}:l.lut,l.amount,l.edits),data);return shows(l)||!Gpu.isUp()?slow():fast(()=>Gpu.photo(l,data),slow)}
    onmessage=async e=>{const [id,job,a]=e.data;try{let r,send=[];const photo=a.photo&&photos.get(a.photo);if(a.look&&a.look.held){if('lut' in a.look)held=a.look.lut;else a.look.lut=held}
    if(job==='open'){Gpu.open().catch(()=>card=false);const photo=await Photo.open(a.file);photos.set(a.photo,photo);for(const k of photos.keys())if(photos.size>2)photos.delete(k);const t=Photo.swaps(photo.turn);r={width:t?photo.height:photo.width,height:t?photo.width:photo.height}}
    // While a slider moves, the averaged plain photo goes through the LUT. On average that is within half a step of 255 of the exact picture.
    if(job==='whole'&&a.look&&a.look.quick){const k=a.photo+' '+a.cell;if(small.key!==k)small={key:k,p:Photo.whole(photo,null,a.cell)};r=Photo.turned({width:small.p.width,height:small.p.height,data:await moved(a.look,photo,k,small.p,0,0,a.cell)},photo.turn)}
    else if(job==='whole')r=Photo.turned(a.cell>1?Photo.whole(photo,await table(a.look),a.cell,film(a.look,photo)):((p,t,f)=>{if(!a.look)return p;const data=Engine.cameraView(t,f?Photo.glowSmall(f,p,0,0,1):p.data).data,o={width:p.width,height:p.height,data};return f?{...o,data:Photo.grainSmall(f,o,0,0,1,{})}:o})(Photo.whole(photo,null,1),await table(a.look),film(a.look,photo)),photo.turn)
    if(job==='piece'){const q=Photo.unturn(a,photo,photo.turn);r=Photo.turned(Photo.region(photo,await table(a.look),q.x,q.y,q.w,q.h,film(a.look,photo)),photo.turn)}
    if(job==='crop'){const q=Photo.unturn(a,photo,photo.turn),cut=t=>Photo.whole({width:q.w,height:q.h,pixels:Photo.rows(photo,t,q.y,q.h,q.x,q.w,t&&film(a.look,photo))},null,a.cell),moving=a.look&&a.look.quick
      if(moving){const k=[a.photo,a.x,a.y,a.w,a.h,a.cell].join();if(small.key!==k)small={key:k,p:cut(null)}}
      r=Photo.turned(moving?{width:small.p.width,height:small.p.height,data:await moved(a.look,photo,small.key,small.p,q.x,q.y,a.cell)}:cut(await table(a.look)),photo.turn)}
    if(job==='jpeg')r=Photo.encode(photo,await table(a.look),photo.turn,film(a.look,photo))
    if(job==='thumb')r=Engine.cameraView(Engine.tableFromLut(Engine.compose(a.lut,a.amount,a.edits),Engine.BLUE),a.data).data
    if(job==='align')r=Engine.align(a.src,a.tgt)
    if(job==='fit'){r=Engine.fitPairs(Engine.collect(a.src,a.tgt,a.sq,a.tq));r.score=Engine.alignmentScore(a.src,a.tgt,a.sq,a.tq)}
    if(job==='live'){const p=LiveView.make(c=>Engine.sample(a,c));r=p&&{lut:Engine.makeLut(33,p.sample)}}
    // The camera file itself is always made by the processor. Its checksum says whether a card is up to date, so it must come out
    // the same on every computer and with every graphics card.
    if(job==='files'&&a.steps===Engine.BLUE){const lut=Engine.compose(a.lut,a.amount,a.edits),p=LiveView.make(c=>Engine.sample(lut,c)),alt=Engine.writeLook2(lut,a.name,a.kelvin,a.editor,a.credit,Engine.tableFromLook(a,Engine.BLUE,lut),Film.toBytes(a.film));r={alt,ald:p&&p.file,bare:alt.slice(0,16)};Engine.readLook2(alt)}
    else if(job==='files'){const lut=Engine.compose(a.lut,a.amount,a.edits),p=LiveView.make(c=>Engine.sample(lut,c)),t=Engine.tableFromLook(a,a.steps,lut);r={alt:Engine.writeTable(t,a.name,p&&p.file,a.kelvin),ald:p&&p.file,bare:Engine.writeTable(t,a.name,null,a.kelvin).slice(0,16)};Engine.readTable(r.alt)}
    if(job==='slice'){if(a.look)shared=a.look;r=Engine.rawTable(shared,shared.editor,a.gains,a.from,a.to);send=[r.buffer]}
    if(job==='rawgpu'){const tables=await Gpu.run(a,a.lights,null,a.lights.map((_,i)=>Gpu.RAW(i)));Gpu.check(a,a.lights,tables);r=Engine.writeRaw(null,'',a.kelvin,a.sum,a.lights,tables.map(t=>new Uint8Array(t.buffer)));send=[r.buffer]}
    if(job==='break')await Gpu.stop()
    if(job==='raw'){const n=a.parts.length/a.lights.length,tables=a.lights.map((_,i)=>{const p=a.parts.slice(i*n,i*n+n),t=new Uint8Array(p.reduce((s,x)=>s+x.byteLength,0));let at=0;for(const x of p){t.set(new Uint8Array(x.buffer),at);at+=x.byteLength}return t});r=Engine.writeRaw(null,'',a.kelvin,a.sum,a.lights,tables);send=[r.buffer]}
    if(job==='cube')r=Engine.writeCube(Engine.compose(a.lut,a.amount,a.edits,a.n),a.name),r=(a.lines||'')+r
    if(job==='table')r=Engine.tableFromLook(a,a.steps)
    if(job==='after')r=Samples.file(a.id,a.sum,Samples.dither(Samples.develop(a.yuv,a.gpu?await jpegTable(a,Engine.compose(a.lut,a.amount,a.edits)):Engine.tableFromLook(a,a.steps))))
    postMessage([id,r],send)}catch(x){postMessage([id,null,x.message])}}`
  const w = new Worker(URL.createObjectURL(new Blob([code], { type: 'text/javascript' }))), waiting = new Map()
  let next = 0
  w.onmessage = ({ data: [id, r, error] }) => { const [ok, no] = waiting.get(id); waiting.delete(id); error ? no(Error(error)) : ok(r) }
  const run = (job, a) => new Promise((ok, no) => { waiting.set(++next, [ok, no]); w.postMessage([next, job, a]) })
  run.stop = () => w.terminate()
  return run
}
/** More workers, for calculations that several cores can share. At most half of the processor's threads and never more than 8, so the
    window and other programs keep running well. They end 20 seconds after the last job, which gives their memory back. */
const crew = {
  size: Math.max(1, Math.min(8, (navigator.hardwareConcurrency || 2) >> 1)), all: [], last: Promise.resolve(), timer: 0, jobs: 0,
  /** Does every part, one look at a time. Each worker gets the look only once. */
  run(job, look, parts) { this.jobs++; const r = this.last.then(() => this.share(job, look, parts)).finally(() => { if (!--this.jobs) this.timer = setTimeout(() => { for (const w of this.all.splice(0)) w.stop() }, 20000) }); this.last = r.catch(() => {}); return r },
  async share(job, look, parts) {
    clearTimeout(this.timer); while (this.all.length < this.size) this.all.push(worker())
    const out = []; let next = 0
    await Promise.all(this.all.map(async w => { for (let first = true; next < parts.length; first = false) { const i = next++; try { out[i] = await w(job, first ? { ...parts[i], look } : parts[i]) } catch (e) { next = parts.length; throw e } } }))
    return out
  }
}
const work = worker(), cardWork = worker(), lab = worker() // lab keeps the open photo at full size
/** The graphics card, until something goes wrong with it. Then the processor does that look again, and everything after it. */
const gpu = { on: true, why: '', async first(job, a, other) { if (this.on) try { return await cardWork(job, { ...a, gpu: true }) } catch (e) { this.on = false; this.why = e.message } return other() } }
// The card has its own worker, so syncing never holds up the picture.
const busy = t => { $('busy').hidden = !t; $('busy').textContent = t || '' }
let toastTimer
function toast(t, canUndo = false) { $('toast').firstChild.textContent = t; $('toastUndo').hidden = !canUndo; $('toast').hidden = false; clearTimeout(toastTimer); toastTimer = setTimeout(() => $('toast').hidden = true, 8000) }

// ---- Files on this computer and on the card. The web version has another object like this one, in web/store.js. ----
const store = web ? web.store : {
  asset: name => fetch(name),
  async call(what, query, body) {
    const r = await fetch(what + (query ? '?' + new URLSearchParams(query) : ''), { method: body === undefined ? 'GET' : 'POST', headers: { 'X-Alder': '1' }, body }).catch(() => { throw Error('Umbra Studio lost its connection to your files. Close it and open it again.') }), v = await r.json()
    if (!r.ok) throw Error(v)
    return v
  },
  looks: () => store.call('looks'),
  write: (id, text) => store.call('look', { id }, text),
  remove: id => store.call('remove', { id }, ''),
  settings: text => store.call('settings', null, text),
  photo: data => store.call('photo', null, data), sample: data => store.call('sample', null, data),
  drives: () => store.call('drives'), eject: root => store.call('eject', { root }, ''), back: root => store.call('back', { root }, ''), cards: () => store.call('cards'), app: () => store.call('app'), camera: () => store.call('camera'), install: () => store.call('install', null, ''), licences: () => store.call('licences'), choose: () => store.call('folder'), open: () => store.call('open'),
  save: (root, name, data, fresh) => store.call('save', { root, name, ...(fresh && { fresh: 1 }) }, data), saveSample: (root, name, data, fresh) => store.call('save', { root, name, sample: 1, ...(fresh && { fresh: 1 }) }, data)
}
const settings = { auto: true, fine: false, folded: false, sent: {}, made: {}, look: '', photo: '', sample: null, known: false, installed: null, filmsKept: false, blue: false, raw: false, film: false, editor: '', editorAsked: false, away: {} } // known: the first question was answered. installed: { now, seen }, see installer. blue: the camera reads the new tables. raw: and finished RAW tables. away: what was closed for good, so far only the boxes for installing. editor: the preferred RAW program, see Engine.EDITORS
let queue = Promise.resolve()
/** One write at a time, in order. */
const bytesOf = x => typeof x === 'string' ? Uint8Array.from(atob(x), c => c.charCodeAt(0)) : x // the program sends text, a browser has the file itself
const later = f => queue = queue.then(f).catch(e => toast(e.message))
const keepSettings = () => later(() => store.settings(JSON.stringify(settings)))

// ---- The library ----
const copyOf = l => l && { ...l, edits: structuredClone(l.edits), film: structuredClone(l.film) }
const same = (a, b) => a && b && a.lut === b.lut && ['name', 'slot', 'amount', 'sync', 'from', 'note', 'warn', 'kept', 'steps', 'kelvin', 'editor'].every(k => a[k] === b[k]) && JSON.stringify([a.edits, a.film]) === JSON.stringify([b.edits, b.film])
const history = [] // each entry: a look's id and the look as it was, or null if it did not exist
let last = null // the selected look as last saved
function put(l) {
  const i = state.looks.findIndex(x => x.id === l.id)
  if (i < 0) state.looks.push(l); else state.looks[i] = l
  state.looks.sort((a, b) => b.builtin - a.builtin || (a.created < b.created ? -1 : 1))
}
function saveLook(l) { const text = Looks.write(l); later(() => store.write(l.id, text)); sync.soon() }
function note(id, before) { history.push([id, before]); if (history.length > 200) history.shift(); $('undo').disabled = false }
/** Saves a finished change to the selected look. */
function settle() { const l = look(); if (!l || same(l, last)) return; note(l.id, last); last = copyOf(l); saveLook(l); strip() }
/** Built-in and imported looks stay as they are, so a change goes into a copy. */
const locked = l => l.builtin || l.kept
/** Call before changing the selected look. */
function touch() {
  let l = look()
  if (l && !locked(l)) return l
  const from = l
  l = add(l ? { ...copyOf(l), builtin: false, kept: false, slot: '', name: Looks.copyName(l.name, state.looks.map(x => x.name)), created: new Date().toISOString() } : {}, true)
  if (from) toast(`${from.name} stays as it is. Your changes are in ${l.name}.`)
  return l
}
/** Adds a look and selects it. open: a change is still going on, so settle() saves it. */
function add(o, open = false) {
  if (!open) settle()
  const l = Looks.create({ ...o, uid: '' }); l.id = Looks.newId(l.name, new Set([...state.looks, ...history.map(h => ({ id: h[0] }))].map(x => x.id)))
  put(l); state.id = l.id; last = null; settings.look = l.id
  if (!open) settle()
  show(); return l
}
function select(id, focus) {
  if (!state.looks.some(l => l.id === id)) return
  settle(); state.lining = false; state.id = id; last = copyOf(look()); settings.look = id; keepSettings(); show(focus)
}
function drop(id) {
  const i = state.looks.findIndex(l => l.id === id), [l] = state.looks.splice(i, 1)
  later(() => store.remove(id)); sync.soon()
  if (state.id === id) { state.id = (state.looks[i] || state.looks[i - 1] || { id: '' }).id; last = copyOf(look()); settings.look = state.id }
  return l
}
function undo() {
  settle(); const h = history.pop(); if (!h) return
  $('undo').disabled = !history.length
  if (h[1]) { put(copyOf(h[1])); state.id = h[0]; last = copyOf(look()); saveLook(look()) } else if (state.looks.some(l => l.id === h[0])) drop(h[0])
  state.lining = false; $('toast').hidden = true; show()
}
$('undo').onclick = $('toastUndo').onclick = undo
$('fresh').onclick = () => { const names = state.looks.map(l => l.name); let n = 'New look'; for (let i = 2; names.includes(n); i++) n = 'New look ' + i; add({ name: n }); $('name').focus(); $('name').select() }
const others = id => state.looks.filter(l => l.id !== id).map(l => l.name)
/** Saves the selected look under a new name. The look it came from stays as it is. */
function saveAs(name) {
  settle(); const l = look(), made = add({ ...copyOf(l), builtin: false, kept: false, slot: '', name, created: new Date().toISOString() })
  toast(`Saved ${made.name}. ${l.name} is still there.`)
}
let naming = '' // what the name window is for: 'new' or 'rename'
function askName(what) {
  const l = look(); if (!l) return
  naming = what; $('namerTitle').textContent = what === 'new' ? 'Save as a new look' : 'Rename ' + l.name
  $('namerText').textContent = what === 'new' ? `${l.name} stays as it is. The new look gets its own files on the camera.` : 'Only the name changes. The look stays the same.'
  $('newName').value = what === 'new' ? Looks.freeName(l.name, state.looks.map(x => x.name)) : l.name
  $('namerGo').textContent = what === 'new' ? 'Save new look' : 'Rename'; $('namerMsg').textContent = ''; $('namer').showModal(); $('newName').select()
}
$('copy').onclick = () => askName('new')
$('rename').onclick = () => askName('rename')
$('namerClose').onclick = () => $('namer').close() // not a submit button, so Enter takes the other one
$('namer').querySelector('form').onsubmit = e => {
  const l = look(), n = $('newName').value.trim(), taken = naming === 'new' ? state.looks.map(x => x.name) : others(l.id), free = n && Looks.freeName(n, taken)
  if (!n || free !== n) { e.preventDefault(); $('namerMsg').textContent = n ? `There is already a look named ${n}. ${free} is free.` : 'Type a name.'; if (n) $('newName').value = free; $('newName').focus(); return }
  if (naming === 'new') saveAs(n); else if (n !== l.name) { l.name = n; settle(); show() }
}
$('remove').onclick = () => { settle(); const l = drop(state.id); note(l.id, l); show(); toast(`Deleted ${l.name}.`, true) }
$('name').onchange = () => {
  const l = look(), n = $('name').value.trim(); if (!l || !n || n === l.name) { show(); return }
  if (locked(l)) saveAs(Looks.freeName(n, state.looks.map(x => x.name))); else { l.name = Looks.freeName(n, others(l.id)); settle(); if (l.name !== n) toast(`There is already a look named ${n}, so this one is ${l.name}.`) }
  show()
}
$('name').onkeydown = e => { if (e.key === 'Enter') $('name').blur(); if (e.key === 'Escape') { $('name').value = look().name; $('name').blur() } }
$('adapt').onchange = () => { const l = look(); Looks.adapt(l, $('adapt').checked); settle(); show() }
$('keep').onchange = () => { const l = look(); l.sync = $('keep').checked; settle(); show() }
// The colours stay the same, so this needs no copy of a built-in or imported look.
/** White balance: off leaves the camera's own setting alone. */
const setKelvin = k => { const l = look(); if (!l || l.kelvin === k) return; l.kelvin = k; settle(); show() }
// It only does something on the camera, so switching it on also keeps the look there.
$('fixWb').onchange = () => { if ($('fixWb').checked) look().sync = true; setKelvin($('fixWb').checked ? 5500 : 0) }
$('kelvin').oninput = () => { $('kelvinOut').textContent = $('kelvin').value + ' K' }
$('kelvin').onchange = () => setKelvin(+$('kelvin').value)
page.querySelectorAll('[data-kelvin]').forEach(b => b.onclick = () => setKelvin(+b.dataset.kelvin))
// ---- The program for RAW photos: one preferred, and another one for single looks. RAW-LUT is tuned to it. ----
const editorOf = l => l.editor || settings.editor || 'STANDARD', editorName = id => Engine.editorBy(id).name
for (const e of Engine.EDITORS) if (!e.hidden) {
  $('editor').add(new Option(e.name, e.id))
  if (e.id !== 'STANDARD') $('prefer').add(new Option(e.name, e.id))
}
const EDITOR_TEXT = {
  STANDARD: 'RAW-LUT is tuned for darktable’s normal setup with sigmoid.',
  DTSIGMOI: 'Tuned for darktable as it is after installing, with sigmoid.',
  DTAGX: 'Tuned for darktable with AgX.', DTFILMIC: 'Tuned for darktable with filmic.',
  DTLEGACY: 'Tuned for darktable’s older display-referred workflow.',
  DARKTABL: 'Tuned for darktable with the workflow set to “none” and no tone mapper switched on.',
  RAWTHERA: 'Fits RawTherapee and ART with their Neutral profile, not with the profile they start with.'
}
const editorText = id => { const e = Engine.editorBy(id); return EDITOR_TEXT[e.id] || `${e.name} is not tested yet. RAW-LUT uses a general tuning for now.` }
$('editor').onchange = () => { look().editor = $('editor').value; settle(); show() }
let afterAsking = null
function askEditor(then) {
  afterAsking = then || null; $('prefer').value = settings.editor || ''; $('preferInfo').textContent = editorText($('prefer').value || 'STANDARD')
  $('preferSkip').textContent = then ? 'Skip' : 'Cancel'; $('preferDialog').returnValue = ''; $('preferDialog').showModal()
}
$('prefer').onchange = () => { $('preferInfo').textContent = editorText($('prefer').value || 'STANDARD') }
$('preferOpen').onclick = () => askEditor()
$('preferDialog').onclose = () => {
  settings.editorAsked = true
  if ($('preferDialog').returnValue === 'save') { settings.editor = $('prefer').value; sync.soon() }
  keepSettings(); show(); const then = afterAsking; afterAsking = null; if (then) then()
}
$('import').onclick = async () => {
  try { const f = await store.open(); if (f) importLooks(f.map(x => Object.assign(new File([bytesOf(x.data)], x.name), { near: x.near }))) } catch (e) { toast(e.message) }
}
/** The content of a PNG, JPEG or WebP, or null for any other file. */
async function drawn(bytes) {
  const kind = [[[137, 80, 78, 71], 'png'], [[255, 216, 255], 'jpeg'], [[82, 73, 70, 70], 'webp']].find(([k]) => k.every((x, i) => bytes[i] === x))?.[1]; if (!kind) return null
  const m = await createImageBitmap(new Blob([bytes], { type: 'image/' + kind }), { colorSpaceConversion: 'none', premultiplyAlpha: 'none' }).catch(() => { throw Error('This picture cannot be opened.') }), { width, height } = m
  // A LUT is a square, or a strip as long as its height times itself. Anything else is not worth reading.
  if (width !== height && width !== height ** 2 && height !== width ** 2 || width * height > 4e7) { m.close(); throw Error('This picture is not a LUT.') }
  const x = new OffscreenCanvas(width, height).getContext('2d', { willReadFrequently: true }); x.drawImage(m, 0, 0); m.close()
  const d = x.getImageData(0, 0, width, height).data, data = new Float32Array(3 * width * height); for (let i = 0; i < width * height; i++) for (let k = 0; k < 3; k++) data[3 * i + k] = d[4 * i + k] / 255
  return { width, height, data }
}
async function importLooks(files) {
  const bad = [], got = []
  for (const f of files) if (f.size > 40e6) bad.push(`${f.name} is too large to be a look.`); else got.push({ name: f.name, near: f.near, bytes: new Uint8Array(await f.arrayBuffer()) })
  if (web && !await web.partners(got)) return
  const p = Looks.pair(got); if (p.files.length > 1) busy(`Importing ${p.files.length} files…`)
  for (const f of p.files) try { const l = Looks.open(f.name, f.bytes, await drawn(f.bytes)); l.kept = true; l.name = Looks.freeName(l.name, state.looks.map(x => x.name)); add(l); if (l.warn) bad.push(l.note) } catch (e) { bad.push(p.files.length > 1 ? `${f.name}: ${e.message}` : e.message) }
  busy('')
  if (p.swapped.length) bad.push(`Opened ${p.swapped.join(' and ')}, the full look. The .ALD is only its live view.`)
  if (bad.length) toast(bad.slice(0, 3).join(' ') + (bad.length > 3 ? ` ${bad.length - 3} more files have a problem too.` : ''))
}

// ---- The contact strip ----
let thumb // the small picture that every look is shown on
/** Without a photo: grey steps above rows of colours, so the looks can still be told apart. */
function chart() {
  const c = new OffscreenCanvas(288, 192), x = c.getContext('2d')
  for (let i = 0; i < 9; i++) { x.fillStyle = `rgb(${Array(3).fill(Math.round(i * 255 / 8))})`; x.fillRect(i * 32, 0, 32, 48) }
  for (let i = 0; i < 9; i++) for (let j = 0; j < 3; j++) { x.fillStyle = `oklch(${.8 - .2 * j} .12 ${20 + 40 * i})`; x.fillRect(i * 32, 48 + 48 * j, 32, 48) }
  return x.getImageData(0, 0, 288, 192)
}
function fill(c, v) {
  const s = Math.max(c.width / v.width, c.height / v.height), t = new OffscreenCanvas(v.width, v.height), x = c.getContext('2d')
  t.getContext('2d').putImageData(v, 0, 0); x.imageSmoothingQuality = 'high'; x.drawImage(t, (c.width - v.width * s) / 2, (c.height - v.height * s) / 2, v.width * s, v.height * s)
}
function setThumb() { if (state.src) { const c = new OffscreenCanvas(288, 192); fill(c, state.src.view); thumb = c.getContext('2d').getImageData(0, 0, 288, 192) } else thumb = chart(); shown.clear(); strip() }
const shown = new Map() // what each frame shows now
const RING = '<svg viewBox="0 0 160 114" preserveAspectRatio="none" aria-hidden="true"><path pathLength="1" d="M20 8C62 3 112 4 146 7c7 8 8 74 5 96-34 7-104 7-141 3C3 84 4 30 9 6c18-4 44-3 66-2"/></svg>'
const mark = l => unmade(l) ? 'No changes yet' : !l.sync ? 'Not for the camera' : sync.on.has(l.id) ? 'On the camera' : ''
function strip(focus) {
  const box = $('strip')
  if (box.contains(page.activeElement)) focus = true // the keyboard stays with the selected frame
  const old = new Map([...box.children].map(f => [f.dataset.id, f]))
  for (const [id, f] of old) if (!state.looks.some(l => l.id === id)) { f.remove(); shown.delete(id) }
  state.looks.forEach((l, i) => {
    let f = old.get(l.id)
    if (!f) { f = document.createElement('button'); f.className = 'frame'; f.dataset.id = l.id; f.setAttribute('role', 'option'); f.innerHTML = `<canvas width="288" height="192"></canvas>${RING}<b></b>`; f.onclick = () => select(l.id) }
    if (box.children[i] !== f) box.insertBefore(f, box.children[i] || null)
    const on = l.id === state.id
    f.classList.toggle('fresh', on && (f.getAttribute('aria-selected') !== 'true' || f.classList.contains('fresh')))
    f.setAttribute('aria-selected', on); f.tabIndex = on ? 0 : -1; f.title = [l.name, mark(l)].filter(Boolean).join('\n')
    f.querySelector('b').textContent = l.name
    if (on) { if (focus) f.focus({ preventScroll: true }); if (focus !== undefined) f.scrollIntoView({ block: 'nearest', inline: 'nearest' }) }
  })
  develop()
}
/** Folds the strip away or back. Its size changes at once, and so does the photo. */
function fold(on) {
  settings.folded = on; $('looks').classList.toggle('folded', on); $('fold').setAttribute('aria-expanded', !on)
  $('fold').firstChild.textContent = on ? 'Show looks' : 'Hide looks'; $('fold').title = 'Press L'
  if (!on) strip(!page.activeElement || page.activeElement === document.body)
  fit()
  refresh()
}
$('fold').onclick = () => { fold(!settings.folded); keepSettings() }
let developing = false
/** Draws the frames that changed, a few milliseconds at a time. */
async function develop() {
  if (developing || !thumb) return
  developing = true
  for (;;) {
    const l = state.looks.find(l => { const s = shown.get(l.id); return !s || s.lut !== l.lut || s.key !== l.amount + JSON.stringify(l.edits) })
    if (!l) break
    shown.set(l.id, { lut: l.lut, key: l.amount + JSON.stringify(l.edits) })
    const f = [...$('strip').children].find(f => f.dataset.id === l.id)
    const from = thumb, data = await work('thumb', { lut: light(l.lut), amount: l.amount, edits: l.edits, data: from.data }).catch(() => null)
    if (from !== thumb) shown.delete(l.id); else if (data) f.querySelector('canvas').getContext('2d').putImageData(new ImageData(data, 288, 192), 0, 0)
  }
  developing = false
}
hear('keydown', e => {
  const typing = spot(e).closest('input:not([type=checkbox]), dialog, [popover], .grip')
  if ((e.ctrlKey || e.metaKey) && e.key === 'z' && !spot(e).closest('#name, .num, dialog')) { e.preventDefault(); undo(); return }
  if (e.key.toLowerCase() === 'l' && !spot(e).closest('#name, .num, dialog, [popover]') && !e.ctrlKey && !e.altKey && !e.metaKey && !e.repeat) { $('fold').click(); return }
  const step = { ArrowLeft: -1, ArrowRight: 1 }[e.key]
  if (!step || typing || e.ctrlKey || e.altKey || e.metaKey || !state.looks.length) return
  e.preventDefault()
  const i = state.looks.findIndex(l => l.id === state.id) + step, l = state.looks[i]
  if (l) select(l.id, true)
})

// ---- Photos ----
async function readPhoto(file) {
  let bmp
  try { bmp = await createImageBitmap(file) } catch { throw Error(`${file.name} could not be opened. Use a JPEG, PNG or WebP photo.`) }
  const at = long => {
    const s = Math.min(1, long / Math.max(bmp.width, bmp.height)), c = new OffscreenCanvas(Math.max(8, Math.round(bmp.width * s)), Math.max(8, Math.round(bmp.height * s))), x = c.getContext('2d', { willReadFrequently: true })
    x.imageSmoothingQuality = 'high'; x.drawImage(bmp, 0, 0, c.width, c.height)
    return x.getImageData(0, 0, c.width, c.height)
  }
  const photo = { name: file.name, full: at(1500), view: at(1000) }
  bmp.close(); return photo
}
let picking
async function setPhoto(which, file) {
  try {
    busy('Opening photo…')
    const photo = await readPhoto(file)
    // A new plain photo after a match is a new picture to look at. The look that was made stays.
    if (which === 'src' && state.pair) { state.tgt = null; state.pair = '' }
    if (which === 'tgt') state.pair = ''
    if (!$('welcome').hidden) welcome(false)
    state[which] = photo; state.sq = whole(); state.tq = whole(); state.lining = false
    if (which === 'src') { await enlarge(photo, file); setThumb(); settings.photo = file.name; keepSettings(); later(() => store.photo(file)) }
    if (state.src && state.tgt) await match(true)
    else show()
    if (which === 'src' && tour.at === 0) tour.go(1)
  } catch (e) { toast(e.message) } finally { busy('') }
}
/** Opens the plain photo at full size too, for the camera's exact calculation. */
async function enlarge(photo, file) { photo.key = ++photos; photo.size = await lab('open', { photo: photo.key, file }); state.at = [.5, .5]; pictures.clear() }
let photos = 0
const pick = which => { picking = which; $('pickImage').click() }
for (const which of ['src', 'tgt']) {
  const well = $(which + 'Well')
  well.onclick = () => pick(which)
  well.ondragover = e => { e.preventDefault(); well.classList.add('over') }
  well.ondragleave = () => well.classList.remove('over')
  well.ondrop = e => { e.preventDefault(); e.stopPropagation(); well.classList.remove('over'); if (e.dataTransfer.files[0]) setPhoto(which, e.dataTransfer.files[0]) }
}
$('emptyAdd').onclick = () => pick('src')
$('pickImage').onchange = e => { const f = e.target.files[0]; e.target.value = ''; if (f) picking === 'sample' ? trySample(f) : setPhoto(picking, f) }
hear('dragover', e => e.preventDefault())
hear('drop', async e => { e.preventDefault(); const f = web ? await web.dropped(e.dataTransfer) : [...e.dataTransfer.files]; if ($('sampler').open) { if (f[0]) trySample(f[0]); return } dropped(f) })

/** Dropped files: LUTs, also those drawn as a picture, go to the library. A photo opens. */
async function dropped(files) {
  const looks = []; let photo = null
  for (const f of files) {
    let is = !/\.(jpe?g|png|webp)$/i.test(f.name)
    if (!is) try { is = !!Luts.picture(await drawn(new Uint8Array(await f.arrayBuffer()))) } catch { }
    if (is) looks.push(f); else photo ||= f
  }
  if (looks.length) await importLooks(looks); if (photo) setPhoto('src', photo)
}

let ticket = 0
async function match(auto) {
  const mine = ++ticket, a = { src: plain(state.src.full), tgt: plain(state.tgt.full) }, now = look()
  // An empty new look takes the result. Otherwise the match gets a look of its own.
  const into = state.pair || (now && !locked(now) && !now.lut ? now.id : '')
  try {
    if (auto) {
      busy('Lining up the two photos…')
      const r = await work('align', a)
      if (mine !== ticket) return
      state.sq = whole(); state.tq = r.quad
    }
    busy('Making the LUT…')
    const r = await work('fit', { ...a, sq: state.sq, tq: state.tq })
    if (mine !== ticket) return
    const off = r.score < .6, made = {
      lut: r.lut, fit: Looks.packFit(r), from: `Made from ${state.src.name} and ${state.tgt.name}`, base: [], warn: off,
      note: off ? 'These photos do not line up well, so the look may be wrong. Use two photos of the same scene, or adjust the corners.'
        : `Colour difference went from ${r.before.toFixed(1)} to ${r.after.toFixed(1)}, or about ${r.heldOut.toFixed(1)} for colours it was not shown. Under 1 is hard to see.`
    }
    const old = state.looks.find(l => l.id === into), name = state.tgt.name.replace(/\.[^.]+$/, '').slice(0, 24) + ' look'
    if (old) { if (state.id !== into) select(into); Object.assign(look(), made); if (/^New look( \d+)?$/.test(old.name)) look().name = name; settle() } else add({ name, ...made })
    state.pair = state.id; if (state.view === 'one') state.view = 'side'
  } catch (e) { if (mine === ticket) toast(e.message) }
  finally { if (mine === ticket) { busy(''); show() } }
}
$('again').onclick = () => { state.lining = false; match(true) }
$('lineup').onclick = () => { state.lining = !state.lining; if (state.lining) refresh(); else match(false) }

// ---- Sliders ----
const GROUPS = [
  ['Tone', [['exposure', 'Exposure'], ['contrast', 'Contrast'], ['highlights', 'Highlights'], ['shadows', 'Shadows'], ['fade', 'Faded blacks', 0], ['whites', 'Softer whites', 0]]],
  ['Colour', [['saturation', 'Saturation'], ['vibrance', 'Vibrance'], ['warmth', 'Warmth'], ['tint', 'Tint, green to magenta']]],
  ['Split toning', [['shadowHue', 'Shadow colour', 0, 359], ['shadowTone', 'Shadow strength', 0], ['lightHue', 'Highlight colour', 0, 359], ['lightTone', 'Highlight strength', 0], ['balance', 'Balance, shadows to highlights']]],
  ['Single colours', [['hue', 'Hue', -180, 180], ['sat', 'Saturation', -100, 300], ['lum', 'Brightness', -300, 300], ['high', 'Highlights'], ['low', 'Shadows']]],
  ['Brightness masks', [['maskExposure', 'Exposure'], ['maskContrast', 'Contrast'], ['maskSat', 'Saturation'], ['maskHue', 'Hue'], ['maskWarmth', 'Warmth'], ['maskTint', 'Tint, green to magenta']]],
  ['Grain', [['grain', 'Strength'], ['size', 'Size'], ['colour', 'Colour'], ['dark', 'In shadows, percent'], ['light', 'In highlights, percent']]],
  ['Halation', [['glow', 'Strength'], ['radius', 'Radius'], ['level', 'Starts at brightness']]]
]
const FILM_KEYS = Object.keys(Film.NONE)
const controls = [], hueColour = h => `oklch(.72 .12 ${h})`
// ---- The range of a single colour: four handles, two for each side, so both sides are set apart ----
const PARTS = { hue: [-180, 180, 'Colour range'], sat: [0, 100, 'Saturation range'], lum: [0, 100, 'Brightness range'], mask: [0, 100, 'Brightness range'] }
const rangeOf = part => part === 'mask' ? look()?.edits.maskRange?.[state.mask] || Engine.MASKS[state.mask][1] : look()?.edits.range?.[state.band]?.[part] || Engine.bandRange(state.band)[part]
/** Saves one part of the range, or takes it out when it is the usual one again. */
function setRange(part, v) {
  peekPart = part
  if (part === 'mask') {
    const e = touch().edits, all = { ...e.maskRange }
    if (v && v.join() !== Engine.MASKS[state.mask][1].join()) all[state.mask] = v; else delete all[state.mask]
    if (Object.keys(all).length) e.maskRange = all; else delete e.maskRange
    peek(); syncSliders(); refresh(true); return
  }
  const e = touch().edits, all = { ...e.range }, own = { ...all[state.band] }
  if (v && v.join() !== Engine.bandRange(state.band)[part].join()) own[part] = v; else delete own[part]
  if (Object.keys(own).length) all[state.band] = own; else delete all[state.band]
  if (Object.keys(all).length) e.range = all; else delete e.range
  peek(); syncSliders(); refresh(true)
}
/** While a range changes, and a moment longer, the photo is grey outside it. */
let peeking = 0, peekPart = ''
function peek(ms = 1500) { clearTimeout(peeking); peeking = setTimeout(() => { peeking = 0; refresh() }, ms) }
/** What is shown instead of the finished look: the range of a colour, of a brightness mask, or nothing. state.reach: 'band' or 'mask' while its button is on. */
const showsRange = () => !look() ? '' : peeking > 0 ? peekPart === 'mask' ? 'mask' : 'band' : state.reach || ''
function rangeStrip(part) {
  const [low, high, text] = PARTS[part], soft = Engine.SOFTEST[part], turn = part === 'hue', box = document.createElement('div'), unit = turn ? '°' : ''
  box.className = 'range'; box.dataset.part = part; box.innerHTML = `<div class="headed"><span>${text}</span><output></output></div><div class="reach"><svg viewBox="0 0 100 100" preserveAspectRatio="none" aria-hidden="true"><path/></svg><div class="hues"></div></div>`
  const area = box.lastChild, sign = v => (v > 0 && turn ? '+' : v < 0 ? '\u2212' : '') + Math.abs(Math.round(v)) + unit
  const move = (i, x) => {
    const v = rangeOf(part).slice()
    x = Math.round(x)
    if (i === 0) v[0] = Math.max(low, Math.min(v[1] - soft, x)); if (i === 3) v[3] = Math.min(high, Math.max(v[2] + soft, x))
    if (i === 1) { v[1] = Math.max(low, Math.min(turn ? 0 : v[2], x)); v[0] = Math.max(low, Math.min(v[0], v[1] - soft)) }
    if (i === 2) { v[2] = Math.min(high, Math.max(turn ? 0 : v[1], x)); v[3] = Math.min(high, Math.max(v[3], v[2] + soft)) }
    if (v.join() !== rangeOf(part).join()) setRange(part, v); else { peekPart = part; peek() }
  }
  const grips = ['fades in from', 'full from', 'full to', 'fades out to'].map((name, i) => {
    const b = document.createElement('button'); b.type = 'button'; b.className = `tab ${i < 2 ? 'left' : 'right'} ${i === 1 || i === 2 ? 'full' : 'edge'}`; b.setAttribute('role', 'slider'); b.setAttribute('aria-label', `${text}, ${name}`); b.setAttribute('aria-valuemin', low); b.setAttribute('aria-valuemax', high)
    b.onpointerdown = e => {
      if (e.button) return
      e.preventDefault(); b.focus(); b.setPointerCapture(e.pointerId)
      const from = e.clientX, start = rangeOf(part)[i], scale = (high - low) / area.clientWidth
      peekPart = part; peek(1e6); refresh(true)
      b.onpointermove = m => { move(i, start + (m.clientX - from) * scale); peek(1e6) }
      b.onpointerup = b.onpointercancel = () => { b.onpointermove = b.onpointerup = b.onpointercancel = null; peek(700); settle(); refresh() }
    }
    b.onkeydown = e => { const d = { ArrowLeft: -1, ArrowDown: -1, ArrowRight: 1, ArrowUp: 1 }[e.key]; if (d && !e.ctrlKey && !e.altKey) { e.preventDefault(); e.stopPropagation(); move(i, rangeOf(part)[i] + d * (e.shiftKey ? 10 : 1)); settle() } }
    area.append(b); return b
  })
  box.ondblclick = () => { setRange(part, null); settle(); refresh() }; box.title = 'Double-click to reset'
  controls.push(() => {
    const v = rangeOf(part), mask = part === 'mask', f = mask ? null : Engine.reach(state.band, { [part]: v }), of = mask && Engine.maskReach(state.mask, v), h = Engine.BANDS[state.band][1]
    box.querySelector('output').textContent = `${sign(v[0])} to ${sign(v[3])}`
    const at = x => mask ? of(x / 100) : turn ? f(h + x + 360, .15, .5) : part === 'sat' ? f(h, .003 * x, .5) : f(h, .15, x / 100)
    box.querySelector('path').setAttribute('d', 'M0 100' + Array.from({ length: 121 }, (_, i) => `L${(i / 1.2).toFixed(2)} ${(100 - 100 * at(Math.min(low + (high - low) * i / 120, high - 1e-6))).toFixed(1)}`).join('') + 'L100 100Z')
    box.querySelector('.hues').style.background = `linear-gradient(90deg, ${turn ? Array.from({ length: 25 }, (_, i) => hueColour(h + 15 * i - 180)).join() : part === 'sat' ? `oklch(.65 0 ${h}), oklch(.65 .2 ${h})` : mask ? 'in oklab, #000, #fff' : `#000, oklch(.6 .12 ${h}), #fff`})`
    grips.forEach((b, i) => { b.style.left = 100 * (v[i] - low) / (high - low) + '%'; b.setAttribute('aria-valuenow', Math.round(v[i])); b.setAttribute('aria-valuetext', Math.round(v[i]) + (turn ? ` degrees from ${Engine.BANDS[state.band][0].toLowerCase()}` : ' percent')) })
  })
  return box
}
/** Hardness makes both fades narrower or wider at once. The middle of each stays, and so does how they differ. */
function hardness() {
  const l = document.createElement('label'), least = Engine.SOFTEST.hue, room = 138; let start = null
  l.className = 'slide'; l.innerHTML = '<span>Hardness of the colour range</span><output></output><input type="range" min="0" max="100">'
  const [, out, input] = l.children, mean = v => (v[1] - v[0] + v[3] - v[2]) / 2
  input.oninput = () => {
    const v = start ||= rangeOf('hue').slice(), k = Math.max(.5, room * (1 - input.value / 100) ** 2) / Math.max(.5, mean(v) - least), round = x => Math.round(100 * x) / 100
    const side = (inner, outer) => { const w = least + Math.max(0, Math.abs(outer - inner) - least) * k, s = Math.max(0, (Math.abs(inner) + Math.abs(outer) - w) / 2); return [round(Math.min(180, s)), round(Math.min(180, s + w))] }
    const [a, b] = side(v[1], v[0]), [c, d] = side(v[2], v[3]); setRange('hue', [-b, -a, c, d])
  }
  input.onchange = () => { start = null; settle(); refresh() }
  controls.push(() => { const v = Math.round(100 * (1 - Math.sqrt(Math.max(0, mean(rangeOf('hue')) - least) / room))); if (!start) input.value = Math.max(0, v); out.textContent = input.value })
  return l
}
function showButton(b, what, text) {
  b.type = 'button'; b.className = 'showRange'; b.textContent = text
  b.onclick = () => { state.reach = state.reach === what ? '' : what; clearTimeout(peeking); peeking = 0; syncSliders(); refresh() }
  controls.push(() => b.setAttribute('aria-pressed', state.reach === what)); return b
}
function rangeControls() {
  const more = document.createElement('details'), show = document.createElement('button')
  more.className = 'limits'; more.innerHTML = '<summary></summary>'; more.append(rangeStrip('sat'))
  show.id = 'showRange'; showButton(show, 'band', 'Show range in photo')
  controls.push(() => { const r = look()?.edits.range?.[state.band]; more.firstChild.textContent = 'Limit by saturation' + (r?.sat ? ', in use' : '') })
  return [rangeStrip('hue'), hardness(), rangeStrip('lum'), more, show]
}

for (const [title, items] of GROUPS) {
  // Closed whenever Studio opens. Reset stays visible on a closed one, which also shows that something in it was changed.
  const g = document.createElement('details'); g.className = 'group section'; g.dataset.name = title
  g.innerHTML = `<summary><h2>${title}</h2><button class="reset" type="button">Reset</button></summary>`
  const single = title === 'Single colours', masks = title === 'Brightness masks', several = single || masks, keys = [...items.map(i => i[0]), ...(single ? ['range'] : masks ? ['maskRange'] : [])], film = title === 'Grain' || title === 'Halation', clean = film ? Film.NONE : Engine.neutral()
  // Grain and halation are not colours, so a look keeps them apart from its other sliders. at reads them, own is for changing them.
  const at = l => (film ? l?.film : l?.edits) || clean, own = l => film ? l.film ||= structuredClone(Film.NONE) : l.edits, tidy = l => { if (film) l.film = Looks.cleanFilm(l.film) }
  if (title === 'Halation') keys.push('tint')
  g.querySelector('.reset').onclick = () => { const l = touch(), e = own(l); for (const k of keys) if (clean[k] === undefined) delete e[k]; else e[k] = structuredClone(clean[k]); tidy(l); settle(); show() }
  if (single) {
    const row = document.createElement('div'); row.className = 'swatches'
    Engine.BANDS.forEach(([n, h], i) => {
      const b = document.createElement('button'); b.type = 'button'; b.title = n === 'Orange' ? 'Orange and skin' : n; b.setAttribute('aria-label', b.title); b.style.background = `oklch(${n === 'Yellow' ? .85 : .66} .17 ${h})`
      b.onclick = () => { state.band = i; syncSliders(); if (showsRange()) refresh() }; row.append(b)
    })
    const label = document.createElement('p'); label.id = 'bandName'; g.append(row, label)
  }
  if (masks) {
    const row = document.createElement('div'); row.className = 'seg'; row.id = 'masks'
    Engine.MASKS.forEach(([n], i) => { const b = document.createElement('button'); b.type = 'button'; b.textContent = n; b.onclick = () => { state.mask = i; syncSliders(); if (showsRange()) refresh() }; row.append(b) })
    controls.push(() => [...row.children].forEach((b, i) => { const e = look()?.edits, set = !!e && (items.some(([k]) => e[k][i]) || !!e.maskRange?.[i]); b.setAttribute('aria-pressed', i === state.mask); b.classList.toggle('set', set); b.title = set ? 'Changed' : '' }))
    g.append(row, rangeStrip('mask'), showButton(document.createElement('button'), 'mask', 'Show mask in photo'))
  }
  for (const [key, text, min = film ? 0 : -100, max = film ? Film.MAX[FILM_KEYS.indexOf(key)] : 100] of items) {
    const l = document.createElement('label'), input = document.createElement('input'), out = document.createElement('input'), name = document.createElement('span')
    // A band's hue is kept in quarter degrees. Sliders that go far are fine near the middle and coarse at the ends.
    const turn = key === 'hue', unit = turn ? 4 : 1, bent = turn || max === 300, end = x => unit * (x < 0 ? -min : max)
    const toValue = x => bent ? Math.round(end(x) * Math.sign(x) * (x / 1000) ** 2) : x, toSlider = v => bent ? 1000 * Math.sign(v) * Math.sqrt(Math.abs(v) / end(v)) : v
    l.className = 'slide'; name.textContent = text; input.type = 'range'; input.min = bent ? -1000 : min; input.max = bent ? 1000 : max; input.setAttribute('aria-label', text)
    out.className = 'num'; out.inputMode = 'numeric'; out.setAttribute('aria-label', text + ', number'); out.title = 'Type a number'; l.append(name, out, input); g.append(l)
    if (max === 359) { input.className = 'hue'; input.style.background = `linear-gradient(90deg in oklch longer hue, ${hueColour(0)}, ${hueColour(359)})` }
    const banded = Array.isArray(clean[key]), get = () => { const e = at(look()); return banded ? e[key][masks ? state.mask : state.band] : e[key] }
    const set = v => { const l = touch(), e = own(l); if (banded) e[key][masks ? state.mask : state.band] = v; else e[key] = v; tidy(l); put(); mark(); refresh(true) }
    const put = () => {
      const v = get(), shown = Math.round(v / unit); input.value = toSlider(v); out.hidden = max === 359; if (page.activeElement !== out) out.value = (shown > 0 && min < 0 ? '+' : '') + shown + (turn ? '°' : '')
      if (bent) input.setAttribute('aria-valuetext', shown + (turn ? ' degrees' : ''))
      if (turn) { input.style.background = `linear-gradient(90deg, ${Array.from({ length: 41 }, (_, i) => hueColour(Engine.BANDS[state.band][1] + toValue(50 * i - 1000) / 4)).join()})` }
    }
    if (film && Film.REAL[key] < max) { // a mark where realistic ends. Grain and halation may go far past it
      const below = key === 'level', real = Film.REAL[key], tick = document.createElement('i'); l.classList.add('marked'); l.style.setProperty('--at', (real - min) / (max - min)); l.append(tick)
      controls.push(over); function over() { const on = below ? get() < real : get() > real; l.classList.toggle('past', on); name.textContent = text + (on ? ', past realistic' : ''); tick.title = below ? 'Realistic from here up' : 'Realistic up to here' } l.addEventListener('input', () => setTimeout(over))
    }
    if (turn) input.className = 'hue'
    if (bent) input.onkeydown = e => { const d = { ArrowLeft: -1, ArrowDown: -1, ArrowRight: 1, ArrowUp: 1 }[e.key]; if (d) { e.preventDefault(); set(unit * Math.max(min, Math.min(max, Math.round(get() / unit) + d))); settle(); syncSliders(); refresh() } }
    out.onfocus = () => { out.value = Math.round(get() / unit); out.select() }
    out.onkeydown = e => { if (e.key === 'Enter') out.blur(); if (e.key === 'Escape') { out.value = Math.round(get() / unit); out.blur() } }
    out.onblur = () => { const v = parseFloat(out.value.replace(',', '.').replace('\u2212', '-')), n = Math.max(min, Math.min(max, Math.round(v))); if (Number.isFinite(v) && n !== Math.round(get() / unit)) { set(n * unit); settle(); if (several || film) syncSliders(); refresh() } put() }
    const mark = () => { g.classList.toggle('changed', keys.some(k => JSON.stringify(at(look())[k]) !== JSON.stringify(clean[k]))) }
    input.oninput = () => set(toValue(+input.value)); input.onchange = () => { settle(); if (several || film) syncSliders(); refresh() }
    l.ondblclick = e => { if (e.target === out) return; set(banded ? 0 : clean[key]); settle(); if (several || film) syncSliders(); refresh() }
    l.title = 'Double-click to reset'
    controls.push(() => { put(); mark() })
  }
  if (single) g.append(...rangeControls())
  if (title === 'Halation') {
    const l = document.createElement('label'), input = document.createElement('input'); l.className = 'slide tinted'; l.innerHTML = '<span>Colour</span>'; input.type = 'color'; input.id = 'glowTint'; input.setAttribute('aria-label', 'Colour of the halation'); l.append(input); g.append(l)
    input.oninput = () => { const l = touch(); own(l).tint = [1, 3, 5].map(i => parseInt(input.value.slice(i, i + 2), 16)); tidy(l); refresh(true) }; input.onchange = () => { settle(); syncSliders(); refresh() }
    controls.push(() => input.value = '#' + at(look()).tint.map(v => v.toString(16).padStart(2, '0')).join(''))
  }
  if (film) {
    const p = document.createElement('p'), b = document.createElement('button'); p.className = 'filmInfo'; b.type = 'button'; b.className = 'showRange'; b.textContent = 'View at 100%'; b.onclick = () => zoomTo(1)
    controls.push(() => { b.hidden = !state.src || !Film.has(look()?.film); p.textContent = (title === 'Grain' ? 'Grain makes the camera’s JPEGs larger, about twice as large at 45. In RAW-LUT it is always grey.' : 'Bright spots get a soft glow, as on film. It can make the camera’s JPEGs a little larger. RAW-LUT photos get it too.') + (settings.film ? '' : ' Your camera shows it after a later umbraLUT update.') }); g.append(b, p)
  }
  $('panel').append(g)
}
$('amount').oninput = () => { touch().amount = $('amount').value / 100; syncSliders(); refresh(true) }
$('amount').onchange = () => { settle(); refresh() }
function syncSliders() {
  const l = look(); controls.forEach(f => f())
  $('amount').value = Math.round(100 * (l ? l.amount : 1)); $('amountRow').querySelector('output').textContent = $('amount').value + '%'
  $('bandName').textContent = Engine.BANDS[state.band][0] === 'Orange' ? 'Orange and skin' : Engine.BANDS[state.band][0]
  page.querySelectorAll('.swatches button').forEach((b, i) => { b.setAttribute('aria-pressed', i === state.band); b.classList.toggle('set', !!l && ['hue', 'sat', 'lum', 'high', 'low'].some(k => l.edits[k][i]) || !!l?.edits.range?.[i]) })
}
/** Shows the selected look everywhere: name, sliders, strip and picture. focus: also move the keyboard to its frame. */
function show(focus = false) {
  const l = look()
  $('about').hidden = !l
  if (l) {
    if (page.activeElement !== $('name')) $('name').value = l.name
    $('name').title = locked(l) ? 'Type a new name to save this as a new look' : 'Type to rename'; $('rename').disabled = l.builtin; $('from').textContent = l.from + (l.from && !/[.]$/.test(l.from) ? '.' : ''); $('from').hidden = !l.from
    $('keep').checked = l.sync; $('slot').textContent = l.sync ? `as ${Looks.slots(state.looks).get(l.id)}` : ''
    $('fixWb').checked = !!l.kelvin; $('wbRow').hidden = !l.kelvin; $('wbOff').hidden = l.sync; if (l.kelvin) { $('kelvin').value = l.kelvin; $('kelvinOut').textContent = l.kelvin + ' K' }
    page.querySelectorAll('[data-kelvin]').forEach(b => b.setAttribute('aria-pressed', l.kelvin === +b.dataset.kelvin))
    if (!$('editor').options[0].dataset.own) { const o = new Option('', ''); o.dataset.own = 1; $('editor').add(o, 0) }
    $('editor').options[0].text = `Preferred: ${editorName(settings.editor)}`; $('editor').value = l.editor
    $('editorInfo').textContent = editorText(editorOf(l)) + (settings.blue || web && !sync.cards.length ? '' : ' Your camera uses this choice after the next umbraLUT update.')
    $('export').disabled = unmade(l); $('savePhoto').disabled = !state.src
  }
  $('matchInfo').textContent = l ? [l.note, creditOf(l) && (l.note.includes(creditOf(l)) ? '' : creditOf(l) + '. ') + 'Source: github.com/alchemy-color/athanor. Licence: creativecommons.org/licenses/by-sa/4.0'].filter(Boolean).join(' ') : ''; $('matchInfo').className = l && l.warn ? 'warn' : ''
  $('line').firstChild.textContent = l ? l.name : 'No looks yet'; $('line').lastChild.textContent = l ? `${state.looks.indexOf(l) + 1} of ${state.looks.length}. Left and right arrow keys switch looks.` : ''
  $('amountRow').hidden = !l || !l.lut; $('logRow').hidden = !l || !l.log
  if (l && l.log) { $('adapt').checked = !!l.raw; $('logInfo').textContent = l.raw ? `Your photos are turned into something like ${l.log} footage before the LUT.` : 'This LUT was made for flat log footage, so it looks too strong on normal photos.' }
  for (const which of ['src', 'tgt']) {
    const well = $(which + 'Well'), c = well.querySelector('canvas'), p = state[which]
    if (well.photo !== p) { well.photo = p; if (p) fill(c, p.view); else c.getContext('2d').clearRect(0, 0, c.width, c.height); well.querySelector('small').textContent = p ? p.name : which === 'src' ? 'Choose or drop' : 'To copy its look' }
  }
  syncSliders(); strip(focus); refresh()
}

// ---- Pictures ----
page.querySelectorAll('[data-view]').forEach(b => b.onclick = () => { state.view = b.dataset.view; if (state.lining) { state.lining = false; match(false) } refresh() })
let frame = 0, settleTimer, quickNow = false, drawing = 0
/** quick: a faster picture while a slider moves. The exact camera result follows as soon as it stops. */
function refresh(quick = false) {
  clearTimeout(settleTimer)
  if (quick) settleTimer = setTimeout(refresh, 180)
  quickNow = quick
  if (!frame) frame = requestAnimationFrame(() => { frame = 0; step() })
}
/** area: the part of the photo this picture shows, in pixels of the photo. */
function paint(id, img, data, caption, area) {
  const c = $(id).querySelector('canvas'); c.area = area
  if (c.width !== img.width || c.height !== img.height) { c.width = img.width; c.height = img.height }
  c.getContext('2d').putImageData(data ? new ImageData(data, img.width, img.height) : img, 0, 0)
  $(id).querySelector('figcaption').textContent = caption; $(id).hidden = false; fit()
}
/** Makes each picture as large as its place allows, or puts it where the zoom wants it, also while its new content is still being made. */
function fit() {
  const zoomed = $('panes').classList.contains('zoomed'), v = zoomed && state.zoom && seen()
  for (const h of page.querySelectorAll('.holder')) {
    const c = h.firstElementChild, a = c.area; if (!a || zoomed && !v) continue
    const s = v ? v.z / devicePixelRatio : Math.min(h.clientWidth / a.w, h.clientHeight / a.h); if (!(s > 0)) continue
    c.style.width = a.w * s + 'px'; c.style.height = a.h * s + 'px'; c.style.left = v ? (a.x - v.x) * s + 'px' : ''; c.style.top = v ? (a.y - v.y) * s + 'px' : ''; c.classList.toggle('large', !!v && v.z >= 2)
    if (!v && h === area && state.src) state.fitted = s * devicePixelRatio
  }
  seam()
}
/** Puts the two pictures next to each other or one above the other, whichever makes them larger. */
function arrange(img) {
  $('panes').style.setProperty('--shape', img.width / img.height)
  const w = $('panes').clientWidth, h = $('panes').clientHeight, r = img.width / img.height
  $('panes').classList.toggle('stack', Math.min(w, (h / 2 - 34) * r) > Math.min(w / 2 - 7, (h - 26) * r))
}
let drawingNow = false, again = false
/** One picture at a time. What changed meanwhile is drawn next, so nothing piles up while a slider moves. */
async function step() {
  if (drawingNow) { again = true; return }
  drawingNow = true
  try { do { again = false; await draw(quickNow) } while (again) } catch (e) { toast(e.message) } finally { drawingNow = false }
}
const pictures = new Map() // the last pictures from the lab
/** A finished picture of the open photo, with a look or plain. */
async function made(job, l, a, quick) {
  const recipeKey = l && [l.id, l.amount, JSON.stringify(l.edits), lutId(l.lut)].join('|'), key = [state.src.key, job, recipeKey, l && Film.has(l.film) ? JSON.stringify(l.film) : '', !!quick, JSON.stringify(a)].join('/')
  if (pictures.has(key)) { const p = pictures.get(key); pictures.delete(key); pictures.set(key, p); return p }
  const id = l && lutId(l.lut), lut = !l || id && id === labLut ? {} : { lut: l.lut }; if (l) labLut = id // the lab keeps the last LUT, so a large one is not copied for every step of a slider
  const p = await lab(job, { ...a, photo: state.src.key, look: l && { key: recipeKey, quick, held: true, ...lut, amount: l.amount, edits: l.edits, film: l.film } })
  pictures.set(key, p); if (pictures.size > 12) pictures.delete(pictures.keys().next().value)
  return p
}
const lutIds = new WeakMap(); let lutCount = 0, labLut = 0
const lutId = t => { if (!t) return 0; if (!lutIds.has(t)) lutIds.set(t, ++lutCount); return lutIds.get(t) }
/** The zoom, and which pixel of the photo is at the top left of its place. */
function seen() {
  const h = $('a').querySelector('.holder'), { width, height } = state.src.size, z = state.zoom, w = h.clientWidth * devicePixelRatio / z, t = h.clientHeight * devicePixelRatio / z
  const from = (at, size, all) => { const a = size >= all ? (all - size) / 2 : Math.max(0, Math.min(all - size, at * all - size / 2)); return z === 1 ? 2 * Math.round(a / 2) : a }
  return { z, x: from(state.at[0], w, width), y: from(state.at[1], t, height), w, h: t }
}
/** The part of the photo that shows, in its own pixels. Below 100% each picture pixel is the average of cell x cell of them. */
function part() {
  const v = seen(), { width, height } = state.src.size, cell = Math.max(1, Math.min(4, Math.floor(1 / v.z + 1e-9))), by = cell === 3 ? 6 : Math.max(2, cell)
  const cut = (a, size, all) => { const x = Math.max(0, Math.floor(a / by) * by); return [x, Math.max(by, Math.min(Math.ceil((a + size - 1e-6) / by), Math.floor(all / by)) * by - x)] }, [x, w] = cut(v.x, v.w, width), [y, h] = cut(v.y, v.h, height)
  return { x, y, w, h, ...(v.z < 1 ? { cell } : {}) }
}
async function draw(quick) {
  const { src, tgt, view } = state, l = look() || Looks.create(), me = ++drawing, paired = !!tgt && !!src && state.pair === l.id, lining = state.lining && paired, any = src || tgt
  $('empty').hidden = !!any; $('panes').hidden = !any; $('views').hidden = !src || lining
  page.querySelectorAll('[data-view]').forEach(b => b.setAttribute('aria-pressed', b.dataset.view === view))
  const zoom = state.zoom && !!src && !lining, leave = () => $('panes').classList.remove('zoomed')
  $('zoom').hidden = !src || lining; $('zoom').setAttribute('aria-pressed', state.zoom === 1); if (zoom) $('panes').classList.add('zoomed'); else if (!src || lining) leave()
  $('matching').hidden = !paired; $('lineup').textContent = lining ? 'Done' : 'Adjust corners'; $('again').disabled = lining
  page.querySelectorAll('.grip, .holder svg').forEach(x => x.remove()); $('panes').classList.toggle('lining', lining); $('a').classList.toggle('splitting', view === 'split' && !lining)
  $('hint').textContent = ''
  if (!any) return
  const all = src && { x: 0, y: 0, w: src.size.width, h: src.size.height }, own = i => { const key = JSON.stringify(l.edits) + quick; if (finals.of !== i || finals.key !== key) finals = { of: i, key, data: Engine.applyLut(Engine.compose(null, 1, l.edits, quick ? 17 : 33), i.data) }; return finals.data }
  // The final image lies over the plain photo by its width, so both move together.
  const over = i => { const h = zoom ? src.size.width * i.height / i.width : i.height; return zoom ? { x: 0, y: (src.size.height - h) / 2, w: src.size.width, h } : { x: 0, y: 0, w: i.width, h } }, itself = i => ({ x: 0, y: 0, w: i.width, h: i.height })
  if (lining) {
    arrange(src.view); $('hint').textContent = 'Drag the corners to the same four spots in both photos, then choose Done.'
    paint('a', src.view, null, 'Plain photo', itself(src.view)); paint('b', tgt.view, null, 'Final image', itself(tgt.view))
    handles('a', state.sq); handles('b', state.tq); return
  }
  arrange((src || tgt).view); if (zoom) $('panes').classList.remove('stack')
  if (!src) { $('hint').textContent = 'Add the plain photo of this scene to copy its look.'; $('b').hidden = true; paint('a', tgt.view, null, 'Final image', itself(tgt.view)); return }
  // Whole: finished at full size, then averaged down to about the size on screen. A photo smaller than that shows the average the pattern has.
  $('b').hidden = !(view === 'side' || view === 'live'); if (view !== 'split') halves = null
  const cell = Math.max(1, Math.min(4, Math.floor(src.size.width / Math.max(1, $('a').clientWidth * devicePixelRatio)))), area = zoom ? part() : { cell }, job = !zoom ? 'whole' : area.cell ? 'crop' : 'piece'
  const s = await made(job, null, area), reached = view !== 'live' && showsRange(), shownLook = reached ? { ...l, film: null, edits: { ...l.edits, ...(reached === 'mask' ? { showMask: state.mask + 1 } : { show: state.band + 1 }) } } : l, camera = (await made(job, blank(shownLook) && !Film.has(shownLook.film) ? null : shownLook, area, quick)).data
  if (me !== drawing) return
  if (reached) $('hint').textContent = reached === 'mask' ? `In red: what the ${Engine.MASKS[state.mask][0].toLowerCase()} mask changes.` : `In colour: what the ${Engine.BANDS[state.band][0].toLowerCase()} sliders change.`
  if (!zoom) leave()
  const here = zoom ? ` at ${Math.round(100 * state.zoom)}%` : '', spot = zoom ? area : { ...all, w: s.width * cell, h: s.height * cell }
  if (view === 'live') {
    if (quick) return
    const p = await profile(l), a = zoom ? await made('whole', null, { cell }) : s, b = zoom ? (await made('whole', blank(l) ? null : l, { cell })).data : camera
    if (me !== drawing) return
    if (!zoom) leave(); paint('a', s, camera, 'Saved photo' + here, spot); $('hint').textContent = 'This look is too strong for a live view profile.'
    const live = p && Engine.applyLut(p.lut, s.data)
    if (p) {
      let sum = 0, n = 0; const at = (d, i) => [d[i] / 255, d[i + 1] / 255, d[i + 2] / 255]
      for (let i = 0; i < b.length; i += 4 * 97) { sum += Engine.deltaE(Engine.sample(p.lut, at(a.data, i)), at(b, i)); n++ }
      const off = sum / n // Gold 200 is about 3 on most photos
      $('hint').textContent = off > 5.5 ? `Live view cannot follow this look here. Colours are off by ${off.toFixed(0)} on average, and up to 3 is normal. Saved photos are right.` : 'Live view is a close guide. It cannot show split toning or single colours exactly.'
    }
    if (p) paint('b', s, live, 'Live view' + here, spot); else $('b').hidden = true
    return
  }
  if (view === 'side') {
    paint('a', s, camera, 'Your photo with ' + l.name + here, spot)
    if (paired) { const i = zoom && !quick ? tgt.full : tgt.view; paint('b', i, own(i), Engine.isNeutral(l.edits) ? 'Final image' : 'Final image with your changes', over(i)) } else paint('b', s, s.data, 'Plain photo' + here, spot)
    return
  }
  if (view === 'split') halves = { s, camera }
  paint('a', s, camera, (view === 'split' ? `Plain photo on the left, ${l.name} on the right` : l.name) + (zoom ? (view === 'split' ? ',' : '') + here : ''), spot)
}
let finals = {}, live = {}
function profile(l) { const key = [l.amount, JSON.stringify(l.edits), lutId(l.lut)].join('|'); if (live.key !== key) live = { key, p: work('live', recipe(l, 33)) }; return live.p }
let halves // the two pictures of the before and after view
/** The part of the picture that is on screen, from left to right. */
function across() { const h = area.getBoundingClientRect(), c = area.firstElementChild.getBoundingClientRect(), left = Math.max(h.left, c.left); return { left, width: Math.min(h.right, c.right) - left, from: c.left, all: c.width } }
/** Puts the plain photo on the left of the line. The line keeps its place on the screen while the photo moves below it. */
function seam() {
  const c = area.firstElementChild; if (!halves || c.width !== halves.s.width || c.height !== halves.s.height) return
  const { s, camera } = halves, r = across(), per = s.width / r.all, edge = Math.max(0, Math.min(s.width, Math.round((r.left + state.split * r.width - r.from) * per))), both = camera.slice(), thick = 4 * Math.max(1, Math.round(2 * per))
  for (let y = 0; y < s.height; y++) {
    const o = 4 * y * s.width; both.set(s.data.subarray(o, o + 4 * edge), o)
    if (edge > 0 && edge < s.width) both.fill(255, o + 4 * edge, Math.min(o + 4 * s.width, o + 4 * edge + thick))
  }
  c.getContext('2d').putImageData(new ImageData(both, s.width, s.height), 0, 0)
}
const area = $('a').querySelector('.holder')
const moveSplit = e => { const r = across(); state.split = Engine.clamp((e.clientX - r.left) / r.width); seam() }
area.addEventListener('pointerdown', e => { if (state.view !== 'split' || state.lining || !state.src) return; if (state.zoom && Math.abs(e.clientX - (r => r.left + state.split * r.width)(across())) > 14) return; e.stopPropagation(); area.setPointerCapture(e.pointerId); moveSplit(e); area.onpointermove = moveSplit })
area.addEventListener('pointerup', () => area.onpointermove = null)
// ---- Zoom ----
/** z: screen pixels for each pixel of the photo, 0 to fit the whole photo. at: the spot of the photo to show in the middle, 0 to 1 each way. */
function zoomTo(z, at) { state.zoom = +z; if (at) state.at = at; held = {}; if (state.zoom) $('panes').classList.add('zoomed'); fit(); refresh() }
$('zoom').onclick = () => zoomTo(state.zoom !== 1)
const canZoom = () => !!state.src && !$('panes').hidden && !$('panes').classList.contains('lining')
let held = {}
/** Zooms so that the spot of the photo under the mouse stays there. The spot is remembered until the mouse moves, because near the edges the photo has to shift. */
function zoomAt(z, h, x, y) {
  const c = h.firstElementChild, r = c.getBoundingClientRect()
  if (!state.zoom || held.x !== x || held.y !== y || held.h !== h) held = { x, y, h, u: c.area.x + (x - r.left) / r.width * c.area.w, v: c.area.y + (y - r.top) / r.height * c.area.h }
  const { u, v } = held
  $('panes').classList.add('zoomed'); $('panes').classList.remove('stack'); state.zoom = z
  const b = h.getBoundingClientRect(), d = devicePixelRatio / z
  showFrom(u - (x - b.left) * d, v - (y - b.top) * d); fit(); refresh(quickNow)
}
/** Shows the photo from this pixel on, as far as there is photo. */
function showFrom(l, t) {
  const h = $('a').querySelector('.holder'), { width, height } = state.src.size, w = h.clientWidth * devicePixelRatio / state.zoom, e = h.clientHeight * devicePixelRatio / state.zoom
  state.at = [[l, w, width], [t, e, height]].map(([a, size, all]) => size >= all ? .5 : Math.max(0, Math.min(all - size, a)) / all + size / all / 2)
}
/** Moves the picture by a number of screen pixels. */
function pan(dx, dy) { held = {}; const v = seen(), d = devicePixelRatio / v.z; showFrom(v.x - dx * d, v.y - dy * d); fit(); refresh(quickNow) }
$('panes').addEventListener('wheel', e => {
  const h = e.target.closest('.holder'); if (!h || !canZoom()) return
  e.preventDefault(); if (!e.deltaY || !h.firstElementChild.area) return
  const old = state.zoom || state.fitted, step = e.deltaY * [1, 33, 400][e.deltaMode]
  let z = old * Math.exp(-Math.max(-300, Math.min(300, step)) * (e.ctrlKey ? .01 : .0018)) // a pinch on a touchpad comes as small steps with ctrl
  if ((old - 1) * (z - 1) < 0) z = 1 // never past 100% without stopping there
  z = Math.min(z, Math.max(8, 2 * state.fitted))
  if (z <= state.fitted * 1.001) { if (state.zoom) zoomTo(0) } else zoomAt(z, h, e.clientX, e.clientY)
}, { passive: false })
$('panes').addEventListener('pointerdown', e => {
  const h = e.target.closest('.holder'); if (!h || !state.zoom || !canZoom() || e.button) return
  let x = e.clientX, y = e.clientY; h.setPointerCapture(e.pointerId)
  h.onpointermove = m => { pan(m.clientX - x, m.clientY - y); x = m.clientX; y = m.clientY }
  h.onpointerup = h.onpointercancel = () => { h.onpointermove = h.onpointerup = h.onpointercancel = null }
})
$('panes').addEventListener('dblclick', e => {
  const h = e.target.closest('.holder'); if (!h || !canZoom() || !h.firstElementChild.area) return
  if (state.zoom) zoomTo(0); else zoomAt(state.fitted < 1 ? 1 : 2 * state.fitted, h, e.clientX, e.clientY)
})
hear('keydown', e => {
  if (e.ctrlKey || e.altKey || e.metaKey || spot(e).closest('#name, .num, dialog, [popover]') || !canZoom()) return
  const by = { '+': 1.25, '=': 1.25, '-': .8 }[e.key], z = by && (state.zoom || state.fitted) * by
  if (by) { if (z <= state.fitted * 1.001) zoomTo(0); else zoomTo(Math.min(z, Math.max(8, 2 * state.fitted))) }
  else if (e.key.toLowerCase() === 'z' && !e.repeat) zoomTo(state.zoom !== 1); else if (e.key === 'Escape' && state.zoom) zoomTo(0)
})
function handles(id, quad) {
  const h = $(id).querySelector('.holder'), box = h.getBoundingClientRect(), c = h.querySelector('canvas').getBoundingClientRect()
  const svg = document.createElementNS('http://www.w3.org/2000/svg', 'svg'), line = document.createElementNS('http://www.w3.org/2000/svg', 'polygon'); svg.append(line); h.append(svg)
  const place = p => [c.left - box.left + p[0] * c.width, c.top - box.top + p[1] * c.height], outline = () => line.setAttribute('points', quad.map(place).join(' '))
  quad.forEach((p, i) => {
    const g = document.createElement('button'); g.className = 'grip'; g.setAttribute('aria-label', ['Top left', 'Top right', 'Bottom right', 'Bottom left'][i] + ' corner, arrow keys move it')
    const put = () => { const [x, y] = place(p); g.style.left = x + 'px'; g.style.top = y + 'px'; outline() }
    const to = (x, y) => { p[0] = Engine.clamp(x); p[1] = Engine.clamp(y); put() }
    to(...p)
    g.onpointerdown = e => { g.setPointerCapture(e.pointerId); g.onpointermove = m => to((m.clientX - c.left) / c.width, (m.clientY - c.top) / c.height) }
    g.onpointerup = () => g.onpointermove = null
    g.onkeydown = e => { const d = { ArrowLeft: [-1, 0], ArrowRight: [1, 0], ArrowUp: [0, -1], ArrowDown: [0, 1] }[e.key]; if (d) { e.preventDefault(); to(p[0] + d[0] * .001, p[1] + d[1] * .001) } }
    h.append(g)
  })
}
hear('resize', () => { fit(); refresh() })

// ---- Export ----
/** Travels in the look file. The film measurements ask for it, also in looks made from them. */
const creditOf = Looks.creditOf
const forFiles = (l, steps) => ({ lut: l.lut, amount: l.amount, edits: structuredClone(l.edits), name: l.name, steps, kelvin: l.kelvin, editor: editorOf(l), credit: creditOf(l), film: structuredClone(l.film) }), filesOf = (l, steps) => cardWork('files', forFiles(l, steps))
const say = (t, bad) => { $('exportMsg').textContent = t; $('exportMsg').className = bad ? 'warn' : '' }
function download(data, name, type) {
  const a = document.createElement('a'); a.href = URL.createObjectURL(new Blob([data], { type })); a.download = name; a.click(); setTimeout(() => URL.revokeObjectURL(a.href), 60000)
  say(`Saved ${name} to your downloads.`)
}
const fileName = () => look().name.replace(/[<>:"/\\|?*\x00-\x1f]/g, '_')
$('export').onclick = () => { $('exportTitle').textContent = 'Export ' + look().name; say(''); $('cubeFilm').hidden = !Film.has(look().film); $('exporter').showModal() }
$('saveCube').onclick = async () => {
  const l = look(), n = +$('cubeSteps').value, name = fileName() + (n === 33 ? '' : ` ${n}`) + '.cube'
  say('Making the LUT…'); $('saveCube').disabled = true
  try { download(await cardWork('cube', { lut: l.lut, amount: l.amount, edits: l.edits, n, name: l.name, lines: Looks.cubeLines(l) }), name, 'text/plain'); say(`Saved with ${n} steps.`) } catch (e) { say(e.message, true) } finally { $('saveCube').disabled = false }
}
$('savePhoto').onclick = async () => {
  const l = look(); say('Saving…'); $('savePhoto').disabled = true
  try { download(await lab('jpeg', { photo: state.src.key, look: { key: 'file ' + Math.random(), lut: l.lut, amount: l.amount, edits: l.edits, film: l.film } }), `${state.src.name.replace(/\.[^.]+$/, '')} ${fileName()}.jpg`, 'image/jpeg') } catch (e) { say(e.message, true) } finally { $('savePhoto').disabled = false }
}
$('saveLook').onclick = () => download(Looks.write(look()), fileName() + '.look.json', 'application/json')
$('saveCamera').onclick = async () => {
  try {
    const l = look(), root = await store.choose(); if (!root) return
    const n = Looks.slots(state.looks).get(l.id), there = (await store.cards()).find(c => c.path === root)
    if (there && there.files[n + '.ALT'] && !confirm(`${n} is already in that folder. Replace it?`)) return
    say('Saving…'); const f = await filesOf(l, sync.stepsOn(l, there || settings)); if ((there || settings).raw) { say('Making the RAW tables…'); f.alr = await rawOf(l, new DataView(f.alt.buffer).getUint32(12, true)) }
    await writeTo(root, n, f, there ? there.files : {}); say(web && await web.zipDone(root, fileName()) || `Saved and checked ${n} in the ALDER folder.`)
  } catch (e) { say(e.message, true) }
}
$('exporter').querySelector('form').onsubmit = e => { if (e.submitter && e.submitter.value !== 'close') e.preventDefault() }
/** The finished RAW tables of a look, for the camera file with this checksum. The cores share every table in 8 pieces. */
const rawOf = async (l, sum) => {
  const { lut, amount, edits, kelvin } = l, lights = Engine.rawLights(kelvin), step = Engine.RAW_PLACES[2].length / 8
  return gpu.first('rawgpu', { lut, amount, edits: structuredClone(edits), editor: editorOf(l), kelvin, sum, lights }, async () => { const parts = await crew.run('slice', { lut, amount, edits: structuredClone(edits), editor: editorOf(l) }, lights.flatMap(([, red, blue]) => Array.from({ length: 8 }, (_, i) => ({ gains: [red, blue], from: i * step, to: (i + 1) * step }))))
  return cardWork('raw', { kelvin, sum, lights, parts }) })
}
/** The old live view and RAW tables go first, so an interrupted copy never leaves two looks mixed. The new RAW tables are there before their look. */
async function writeTo(root, slot, made, files, fresh) {
  if (files[slot + '.ALR']) await store.save(root, slot + '.ALR', new Uint8Array(0))
  if (files[slot + '.ALD']) await store.save(root, slot + '.ALD', new Uint8Array(0))
  if (made.alr) await store.save(root, slot + '.ALR', made.alr, fresh)
  await store.save(root, slot + '.ALT', made.alt, fresh)
  if (made.ald) await store.save(root, slot + '.ALD', made.ald, fresh)
}

// ---- The picture in the camera's look menu ----
/* sample: what goes to the camera. img is null for the landscape inside the camera app. at: which part shows, 0 to 1 each way.
   draft: the one in the window, until it is saved. */
let sample = null, draft = null
const cameraLooks = [] // the starter looks
/** The ones that the camera app also has inside, up to 0.14.1, in this order. */
const insideApp = () => cameraLooks.slice(0, 4)
/** Starter looks that are not in the library. */
const startersMissing = () => cameraLooks.filter(c => !state.looks.some(l => l.name.toLowerCase() === c.name.toLowerCase()))
/** Puts them into the library, from where they go to the card like every other look. A look that is there already stays as it is. */
function addStarters() {
  const all = startersMissing()
  for (const c of all) {
    const gold = c.builtin && !state.looks.some(l => l.id === 'gold-200'), l = { ...copyOf(c), builtin: gold, sync: true, slot: '', created: new Date().toISOString() }
    l.id = gold ? 'gold-200' : Looks.newId(l.name, new Set([...state.looks, ...history.map(h => ({ id: h[0] }))].map(x => x.id))); put(l); saveLook(l)
  }
  if (all.length) { if (!look()) { state.id = state.looks[0].id; last = copyOf(look()) } setThumb(); show(); sync.panel(); sync.soon() }
}
const tables = new WeakMap() // finished tables, by look
const LANDSCAPE = 'The landscape in the camera app'
function setSample(s) {
  if (s.img) {
    const { W, H } = Samples, k = Math.min(s.img.width / W, s.img.height / H), w = W * k, h = H * k, c = new OffscreenCanvas(W, H), x = c.getContext('2d')
    if (!s.big) { s.big = new OffscreenCanvas(s.img.width, s.img.height); s.big.getContext('2d').putImageData(s.img, 0, 0) }
    s.room = [(s.img.width - w) / k, (s.img.height - h) / k] // how far it can move, in pixels of the menu
    x.imageSmoothingQuality = 'high'; x.drawImage(s.big, (s.img.width - w) * s.at[0], (s.img.height - h) * s.at[1], w, h, 0, 0, W, H); s.yuv = Samples.pack(x.getImageData(0, 0, W, H).data)
  }
  return s
}
let landscape
const plainSample = () => ({ img: null, name: '', at: [.5, .5], yuv: landscape, room: [0, 0] })
const paintSample = (c, yuv) => c.getContext('2d').putImageData(new ImageData(Samples.rgba(Samples.dither(yuv)), Samples.W, Samples.H), 0, 0)
/** The looks as the camera lists them: its own first, then those from here. One with the same name takes the place of its own. */
function menuLooks() {
  const all = settings.blue ? [] : insideApp()
  for (const l of state.looks) if (l.sync && !unmade(l)) { const i = all.findIndex(x => insideApp().includes(x) && x.name.toLowerCase() === l.name.toLowerCase()); if (i < 0) all.push(l); else all[i] = l }
  return all
}
function useSample(s) { sample = s; sample.id = Engine.crc32(s.yuv); paintSample($('menuPicture').querySelector('canvas'), s.yuv); $('sampleName').textContent = s.img ? s.name : LANDSCAPE }
let shownLook = null, sampleTurn = 0
async function drawMenu() {
  const turn = ++sampleTurn, l = shownLook, d = draft
  paintSample($('menuBefore'), d.yuv); $('menuViews').classList.toggle('moves', d.room.some(r => r >= 1)); $('menuViews').tabIndex = d.room.some(r => r >= 1) ? 0 : -1
  $('menuHint').textContent = d.room[0] >= 1 ? 'Drag the picture left or right, or use the arrow keys, to choose what shows.' : d.room[1] >= 1 ? 'Drag the picture up or down, or use the arrow keys, to choose what shows.' : ''
  $('sampleDefault').disabled = !d.img; $('sampleCurrent').disabled = !state.src
  if (!tables.has(l)) tables.set(l, work('table', { lut: l.lut, amount: l.amount, edits: l.edits, steps: sync.stepsOn(l, settings) }))
  const table = await tables.get(l); if (turn === sampleTurn) paintSample($('menuAfter'), Samples.develop(d.yuv, table))
}
function pickMenuLook(b, l) { for (const x of $('menuLooks').children) { x.setAttribute('aria-selected', x === b); x.tabIndex = x === b ? 0 : -1 } shownLook = l; drawMenu() }
$('sampleOpen').onclick = () => {
  settle(); draft = { ...sample, at: sample.at.slice() }; $('cardPanel').hidePopover(); $('menuLooks').textContent = ''
  const list = menuLooks().map(l => copyOf(l)), now = look()
  for (const l of list) { const b = document.createElement('button'); b.type = 'button'; b.setAttribute('role', 'option'); b.textContent = b.title = l.name; b.onclick = () => pickMenuLook(b, l); $('menuLooks').append(b) }
  const first = Math.max(0, list.findIndex(l => now && l.name === now.name)); pickMenuLook($('menuLooks').children[first], list[first]); $('sampler').showModal(); $('menuLooks').children[first].focus()
}
$('menuLooks').onkeydown = e => { const b = { ArrowUp: 'previousElementSibling', ArrowDown: 'nextElementSibling' }[e.key]; if (b) { e.preventDefault(); const n = page.activeElement[b]; if (n) { n.focus(); n.click() } } }
async function trySample(file) {
  try { const p = await readPhoto(file); draft = setSample({ img: p.full, name: file.name, at: [.5, .5] }); drawMenu() } catch (e) { $('menuHint').textContent = e.message }
}
$('samplePick').onclick = () => pick('sample')
$('sampleCurrent').onclick = () => { draft = setSample({ img: state.src.full, name: state.src.name, at: [.5, .5] }); drawMenu() }
$('sampleDefault').onclick = () => { draft = plainSample(); drawMenu() }
let hauling = null
$('menuViews').onpointerdown = e => { if (!draft.img) return; hauling = [e.clientX, e.clientY, ...draft.at]; $('menuViews').setPointerCapture(e.pointerId) }
$('menuViews').onpointermove = e => {
  if (!hauling) return
  draft.at = [0, 1].map(i => draft.room[i] >= 1 ? Engine.clamp(hauling[2 + i] - ([e.clientX, e.clientY][i] - hauling[i]) / draft.room[i]) : .5)
  if (!hauling.due) { hauling.due = true; const h = hauling; requestAnimationFrame(() => { h.due = false; setSample(draft); drawMenu() }) }
}
$('menuViews').onkeydown = e => {
  const d = { ArrowLeft: [-1, 0], ArrowRight: [1, 0], ArrowUp: [0, -1], ArrowDown: [0, 1] }[e.key]; if (!d || !draft.img) return
  e.preventDefault(); draft.at = draft.at.map((v, i) => draft.room[i] >= 1 ? Engine.clamp(v - 5 * d[i] / draft.room[i]) : .5); setSample(draft); drawMenu()
}
$('menuViews').onpointerup = $('menuViews').onpointercancel = () => hauling = null
$('sampler').querySelector('form').onsubmit = async e => {
  if (e.submitter && e.submitter.value === 'close') return
  let s = draft
  if (s.img && s.img !== sample.img) { // from here on the kept copy is the picture, so it is the same one next time
    const c = new OffscreenCanvas(s.img.width, s.img.height); c.getContext('2d').putImageData(s.img, 0, 0); const b = await c.convertToBlob({ type: 'image/jpeg', quality: .95 })
    s = setSample({ img: (await readPhoto(new File([b], s.name))).full, name: s.name, at: s.at }); later(() => store.sample(b))
  }
  useSample(s); settings.sample = s.img ? { name: s.name, at: s.at } : null
  keepSettings(); sync.soon(); sync.due = 1
}
/** The camera app's own looks and the picture from last time. */
async function openSample() {
  landscape = new Uint8Array(await (await store.asset('camera/sample.yuv')).arrayBuffer())
  for (const [i, f] of ['gold200', 'camera/kodak-portra-400', 'camera/kodak-ektachrome-e100', 'camera/cinestill-50d', 'camera/aerochrome-style'].entries()) cameraLooks.push(Object.assign(Looks.read(await (await store.asset(f + '.look.json')).text()), { id: 'camera ' + i }))
  let s = plainSample()
  if (settings.sample) try {
    const p = await store.sample(), at = settings.sample.at
    if (p) s = setSample({ img: (await readPhoto(new File([bytesOf(p)], settings.sample.name))).full, name: settings.sample.name, at: [0, 1].map(i => Number.isFinite(at[i]) ? Engine.clamp(at[i]) : .5) })
  } catch { toast('The picture for the camera’s look menu could not be opened, so the landscape is used.') }
  useSample(s)
}

// ---- Camera sync: from the library to the card, never the other way, and nothing is removed without a press ----
/** Looks with "Keep on the camera" off. A live view opened by itself never belongs there. */
const leftOut = () => state.looks.filter(l => !l.sync && !l.warn && !unmade(l))
const sync = {
  on: new Set(), cards: [], seen: '', due: 0, running: false, paused: false, menu: false, message: '', asks: [], extras: [], failed: '', ejecting: false, installing: false, out: [], safe: null,
  soon() { this.due = Date.now() + 2500; this.failed = ''; if (!this.running) this.report() }, // waits until the sliders rest
  status(text, dot = '') { if (this.installing && dot === 'busy') this.tell?.(text); $('cardText').textContent = text; $('cardDot').className = dot },
  hex: (b, at, little) => new DataView(b.buffer, b.byteOffset).getUint32(at, little).toString(16).padStart(8, '0'),
  /** What a look's camera files depend on, and the name they are remembered by. */
  keyOf(l, steps) {
    const p = l.lut && (l.packed && l.packed[0] === l.lut ? l.packed : l.packed = [l.lut, Engine.crc32(new Uint8Array(l.lut.data.buffer, l.lut.data.byteOffset, l.lut.data.byteLength))]), key = [2, l.name, l.amount, JSON.stringify(l.edits), p && p[1]].join('|') + (steps === 64 ? '' : '|' + steps) + (steps === Engine.BLUE ? '|' + [editorOf(l), Engine.tuningOf(editorOf(l)).id, Engine.tuningOf(editorOf(l)).version].join(' ') + creditOf(l) + (Film.has(l.film) ? '|' + Film.toBytes(l.film).join(' ') : '') : '') + (l.kelvin ? `|${l.kelvin} K` : ''), id = l.id + (steps === 64 ? '' : ' ' + steps)
    return [key, id]
  },
  /** The same job for several looks: one after the other when the graphics card takes the RAW tables, which are most of the work, or on several cores. */
  async together(job, parts) {
    if (gpu.on && parts.every(p => p.steps === Engine.BLUE)) try { const out = []; for (const p of parts) out.push(await cardWork(job, { ...p, gpu: true })); return out } catch (e) { gpu.on = false; gpu.why = e.message }
    return crew.run(job, null, parts)
  },
  /** Files made ahead by several cores: look id to [key, files]. Only filled while a card is brought up to date. */
  ready: new Map(),
  /** Makes the camera files of several looks at once, one look per core. have: true when the card has the look already. */
  async prepare(list, steps, have) {
    const todo = list.map(l => [l, ...this.keyOf(l, steps(l))]).filter(([l, key, id]) => !have(l) || (settings.made[id] || {}).key !== key); if (todo.length < 2) return
    this.status(`Calculating ${todo.length} looks`, 'busy')
    const made = await this.together('files', todo.map(([l]) => forFiles(l, steps(l)))); todo.forEach(([l, key], i) => this.ready.set(l.id, [key, made[i]]))
  },
  /** The checksums of a look's camera files. Kept between sessions, so unchanged looks need no work. */
  async sums(l, steps) {
    const [key, id] = this.keyOf(l, steps), old = settings.made[id], early = this.ready.get(l.id)
    if (old && old.key === key) return old
    const f = early && early[0] === key ? early[1] : await filesOf(l, steps), m = { key, alt: this.hex(f.alt, 12, true), ald: f.ald ? this.hex(f.ald, 2070) : '', bare: this.hex(f.bare, 12, true) }
    this.files = [l.id, key, f]; settings.made[id] = m; keepSettings(); return m
  },
  async tick() {
    if (this.running || web?.signal.aborted) return
    this.running = true
    try {
      const d = await store.drives(), now = d.roots.join(), changed = now !== this.seen
      this.paused = d.paused
      if (JSON.stringify(d.ejected) !== JSON.stringify(this.out)) { this.out = d.ejected; this.panel() }
      if (changed) { this.seen = now; this.failed = ''; this.cards = d.roots.length ? await store.cards() : []; for (const c of this.cards) if (c.sony && settings.installed) c.camera = true; // also with a freshly formatted card
        installer.show(); this.cards.forEach(c => { if (installer.newer(c)) this.newest(c) })
        if (this.cards.some(c => c.camera)) this.safe = null; this.due = this.due || 1 }
      const card = this.cards.filter(c => c.camera), fine = card.length ? card.every(c => c.fine) : settings.fine, blue = card.length ? card.every(c => c.blue) : settings.blue, raw = card.length ? card.every(c => c.raw) : settings.raw, film = card.length ? card.every(c => c.film) : settings.film
      if (fine !== settings.fine || blue !== settings.blue || raw !== settings.raw || film !== settings.film) { settings.fine = fine; settings.blue = blue; settings.raw = raw; settings.film = film; keepSettings(); show() }
      if (this.due && Date.now() >= this.due && !this.failed) {
        this.due = 0; this.on.clear(); this.asks = []; this.extras = []
        for (const c of card) await this.run(c, settings.auto && !d.paused)
        strip(); this.panel()
      }
      if (this.wasPaused !== d.paused) { if (this.wasPaused) this.due = 1; this.wasPaused = d.paused; this.panel() }
    } catch (e) {
      const gone = !(await store.drives().then(d => d.roots.join() === this.seen).catch(() => true))
      this.seen = gone ? '' : this.seen; this.failed = gone ? 'Card removed before the copy finished. Connect it again to continue.' : e.message; this.panel()
    } finally { this.running = false; this.report() }
  },
  /** The table a look gets on a card: the blue noise one where the camera app says it reads it. An older app would leave such a look out,
      so it keeps getting even steps, 128 for looks that were set to that before the choice went away. */
  stepsOn: (l, c) => c.blue ? Engine.BLUE : l.steps === 128 && c.fine ? 128 : 64,
  /** Marks a card as one for the newest camera app, which reads every kind of file. */
  newest: c => Object.assign(c, { fine: true, blue: true, raw: true }),
  /** Before the camera app is installed: puts the looks on its card that are not there. Nothing on the card is replaced or removed. Returns how many are there afterwards. */
  async add(path, free) {
    const c = this.newest((await store.cards()).find(x => x.path === path) || (() => { throw Error('The card is no longer there. Connect the camera again.') })())
    if (!settings.installed && !Object.keys(c.files).some(f => f.endsWith('.ALT'))) addStarters() // the first time, also when the library has only one of them
    this.due = 0
    const list = state.looks.filter(l => l.sync && !unmade(l)), names = Looks.slots(state.looks), todo = list.filter(l => this.missing(c, names.get(l.id), l.id)), need = todo.reduce((n, l) => n + (l.kelvin ? 5e6 : 22e6), 2e6)
    if (todo.length && free < need) throw Error(`The card has too little room. The looks need ${Math.ceil(need / 1e6)} MB, and ${Math.floor(free / 1e6)} MB are free.`)
    this.paused = !!(await store.drives()).paused; if (!this.paused) await this.run(c, true, null, true)
    if (this.paused) throw Error('Another umbraLUT program is using the card. Try again when it is done.')
    return Object.keys(c.files).filter(f => f.endsWith('.ALT')).length
  },
  /** Whether a name on the card is free for this look. RAW tables or a live view alone are what an interrupted copy leaves. */
  missing: (c, slot, id) => !c.files[slot + '.ALT'] && (!['.ALR', '.ALD'].some(e => c.files[slot + e]) || settings.sent[slot]?.id === id),
  /** Brings one card up to date. write: false only looks. only: just the look with this id, replacing what is there. fresh: only what is missing. */
  async run(c, write, only, fresh) {
    const list = state.looks.filter(l => l.sync && !unmade(l)), names = Looks.slots(state.looks), todo = []
    this.ready.clear(); await this.prepare(list, l => this.stepsOn(l, c), l => !write || c.files[names.get(l.id) + '.ALT'])
    for (const l of list) {
      const slot = names.get(l.id), m = await this.sums(l, this.stepsOn(l, c)), sent = settings.sent[slot], step = fresh ? this.missing(c, slot, l.id) ? 'copy' : 'left' : only === l.id ? 'copy' : Looks.plan(slot, l.id, m, c.files, sent, c.raw)
      if (step === 'left') continue
      if (step === 'same') this.on.add(l.id); else if (step === 'ask') this.asks.push([c, l.id, slot]); else todo.push([l, slot, m])
    }
    for (const f of Object.keys(c.files)) { const n = f.slice(0, -4); if (f.endsWith('.ALT') && !list.some(l => names.get(l.id) === n)) this.extras.push([c, n, c.files[f].name]) }
    this.waiting = write ? 0 : todo.length
    if (!write) { this.menu = (await this.pictures(c, list.filter(l => this.on.has(l.id)), false)) > 0; return }
    let done = 0
    for (const [l, slot, m] of todo) {
      this.status(`Copying ${l.name}, ${++done} of ${todo.length}`, 'busy')
      if ((await store.drives()).paused) { this.paused = true; this.due = 1; this.waiting = todo.length - done + 1; return }
      const early = this.ready.get(l.id); this.ready.delete(l.id)
      const f = early && early[0] === m.key ? { ...early[1] } : this.files && this.files[0] === l.id && this.files[1] === m.key ? this.files[2] : { ...await filesOf(l, this.stepsOn(l, c)) }
      if (l.slot !== slot) { l.slot = slot; if (last && last.id === l.id) last.slot = slot; const text = Looks.write(l); later(() => store.write(l.id, text)) } // the name on the card stays, also after renaming
      const old = settings.sent[slot]
      settings.sent[slot] = { id: l.id, sums: [m.alt, m.ald, ...(old && old.id === l.id ? old.sums : [])].filter(Boolean).slice(0, 12) }
      keepSettings(); await queue // noted before writing, so a half-finished copy is recognised later
      if (c.raw) {
        this.status(`Making RAW tables for ${l.name}, ${done} of ${todo.length}`, 'busy'); f.alr = await rawOf(l, parseInt(m.alt, 16)); m.alr = this.hex(f.alr, 8, true); keepSettings()
        if ((await store.drives()).paused) { this.paused = true; this.due = 1; this.waiting = todo.length - done + 1; return }
        this.status(`Copying ${l.name}, ${done} of ${todo.length}`, 'busy')
      }
      await writeTo(c.path, slot, f, c.files, fresh); delete f.alr
      this.on.add(l.id)
    }
    if (todo.length) { const now = (await store.cards()).find(x => x.path === c.path); if (!now || todo.some(([, s, m]) => (now.files[s + '.ALT'] || {}).sum !== m.alt || c.raw && (now.files[s + '.ALR'] || {}).sum !== m.alr)) throw Error('The card did not keep every look. Try again or check the card.'); c.files = now.files; c.samples = now.samples }
    await this.pictures(c, list.filter(l => this.on.has(l.id)), true, fresh); this.menu = false
  },
  /** Brings the pictures of the look menu up to date, and returns how many are missing. The plain one goes last: the camera
      ignores the others until they belong to it, so a copy that stops halfway never mixes two pictures. */
  async pictures(c, looks, write, fresh) {
    const id = sample.id.toString(16).padStart(8, '0'), want = new Map(), there = c.samples || {}, s = sample
    for (const l of [...(c.blue ? [] : insideApp()), ...looks]) want.set((await this.sums(l, this.stepsOn(l, c))).alt.toUpperCase() + '.SMP', l)
    // Next to another plain picture, the camera would ignore these. The next sync brings the pictures up to date.
    if (fresh && 'BEFORE.SMP' in there && there['BEFORE.SMP'] !== id + '00000000') return 0
    const todo = [...want].filter(([n]) => !(fresh && n in there) && there[n] !== id + n.slice(0, 8).toLowerCase()), plain = there['BEFORE.SMP'] !== id + '00000000'
    if (!write) return todo.length + plain
    const pictures = todo.length ? this.together('after', todo.map(([n, l]) => ({ id: s.id, sum: parseInt(n, 16), yuv: s.yuv, lut: l.lut, amount: l.amount, edits: structuredClone(l.edits), steps: this.stepsOn(l, c) }))) : null; if (pictures) pictures.catch(() => {})
    const jobs = todo.map(([n], i) => [n, async () => (await pictures)[i]])
    if (plain) jobs.push(['BEFORE.SMP', () => Samples.file(s.id, 0, Samples.dither(s.yuv), s.yuv)])
    // Pictures of looks that are no longer on the card, or of an earlier plain picture. Only files made here are in this list.
    const onCard = new Set(Object.values(c.files).map(f => f.sum)), old = fresh ? [] : Object.keys(there).filter(n => n !== 'BEFORE.SMP' && there[n] && !want.has(n) && !(there[n].startsWith(id) && onCard.has(n.slice(0, 8).toLowerCase())))
    let done = 0
    for (const [n, make] of jobs) {
      this.status(`Copying menu picture ${++done} of ${jobs.length}`, 'busy')
      if ((await store.drives()).paused) { this.paused = true; this.due = 1; return jobs.length - done + 1 }
      const f = await make(); await store.saveSample(c.path, n, f, fresh); there[n] = id + (n === 'BEFORE.SMP' ? '00000000' : n.slice(0, 8).toLowerCase())
    }
    for (const n of old) { if ((await store.drives()).paused) { this.paused = true; this.due = 1; return 0 } await store.saveSample(c.path, n, new Uint8Array(0)); delete there[n] }
    c.samples = there; return 0
  },
  /** Copies what is waiting, then holds the sync, so the camera is free for something else. */
  async finish() {
    settle()
    const rest = async () => { while (this.running) await new Promise(r => setTimeout(r, 50)) }
    await rest()
    if (this.due && settings.auto && !this.paused) { this.due = 1; await this.tick(); await rest() }
    this.running = true
  },
  /** Finishes the sync, then has Windows let go of the camera. It stays out until it is plugged in again. */
  async eject(c) {
    if (this.ejecting || this.installing) return
    this.ejecting = true; this.report()
    try {
      await this.finish()
      const left = this.failed
      if (!this.cards.includes(c) && !this.cards.some(x => x.path === c.path)) throw Error('The camera is no longer connected.')
      await store.eject(c.path)
      this.safe = { until: Date.now() + 60000, reader: c.reader }; this.cards = this.cards.filter(x => x.path !== c.path); this.seen = this.cards.map(x => x.path).join(); this.on.clear(); this.asks = []; this.extras = []; this.failed = ''; strip(); if (left) toast('Ejected, but not every look was copied. ' + left)
    } catch (e) { toast(e.message) } finally { this.running = false; this.ejecting = false; this.panel(); this.report() }
  },
  report() {
    if (web?.signal.aborted) return // the page is gone or works in another tab now
    const found = this.cards.some(c => c.camera), mine = this.cards.filter(c => c.camera)
    $('eject').hidden = !!web || mine.length !== 1; $('eject').disabled = this.ejecting || this.installing; $('eject').lastChild.textContent = this.ejecting ? 'Ejecting…' : mine[0]?.reader ? 'Eject card' : 'Eject camera'
    if (this.installing) this.status('Installing the camera app', 'busy')
    else if (!found && this.safe && (this.out.length || Date.now() < this.safe.until)) this.status(this.safe.reader ? 'Card ejected, safe to take out' : 'Camera ejected, safe to unplug', 'done')
    else if (this.failed) this.status(this.failed, 'found')
    else if (!found) this.status(web ? web.status() : 'No camera connected')
    else if (this.paused) this.status('Camera connected, sync is paused', 'found')
    else if (this.due) this.status('Camera connected, changes waiting', 'found')
    else if (this.asks.length) this.status(this.asks.length === 1 ? 'One look needs your answer' : `${this.asks.length} looks need your answer`, 'found')
    else if (this.waiting || this.menu) this.status(`Camera connected, ${this.waiting + (this.menu ? 1 : 0)} to copy`, 'found')
    else if (this.extras.length) this.status(this.extras.length === 1 ? 'Synced, 1 extra look on the card' : `Synced, ${this.extras.length} extra looks on the card`, 'done')
    else if (leftOut().length) this.status(`Camera up to date, ${leftOut().length === 1 ? '1 look' : leftOut().length + ' looks'} left out`, 'done')
    else this.status(installer.older() ? 'Looks up to date, app update ready' : 'Camera up to date', 'done')
  },
  panel() {
    if (web?.signal.aborted) return
    const box = $('cardList'); box.textContent = ''
    const row = (text, ...buttons) => { const d = document.createElement('div'), s = document.createElement('span'); s.textContent = text; d.append(s); for (const [t, f] of buttons) { const b = document.createElement('button'); b.textContent = t; b.onclick = () => this.act(f); d.append(b) } box.append(d) }
    const cards = this.cards.filter(c => c.camera); installer.show()
    $('cardHelp').textContent = this.failed || (this.paused ? 'Another program is using the card. Sync continues when it is done.' : cards.length ? `Found ${cards.map(c => c.label).join(' and ')}. Only umbraLUT’s own files in its ALDER folder are changed.` : web ? web.help() : 'Connect the camera by USB, with USB Connection set to Mass Storage, or insert its card.')
    for (const o of this.out) if (o.back) row('The camera was ejected, but Windows shows it again. Unplug it, or keep using it.', ['Use it again', () => store.back(o.path)])
    if (web) web.rows(box, row, cards)
    if (cards.length > 1 && !web) for (const c of cards) row(`${c.label} is connected.`, [c.reader ? 'Eject card' : 'Eject camera', () => { setTimeout(() => this.eject(c)) }])
    if (this.failed) row('No look on the card is half-written.', ['Try again', () => { this.failed = '' }])
    for (const [c, id, slot] of this.asks) row(`The card already has a different look named ${slot}. Replace it with ${state.looks.find(l => l.id === id)?.name}, or keep both?`, ['Replace it', () => this.run(c, true, id)], ['Keep both', () => {
      const l = state.looks.find(l => l.id === id), used = new Set([...Looks.slots(state.looks).values(), ...Object.keys(c.files).map(f => f.slice(0, -4))]); let s; for (let i = 2; used.has(s = slot.slice(0, 8 - String(i).length) + i); i++); l.slot = s; if (last && last.id === id) last.slot = s; saveLook(l)
    }])
    if (cards.length && !settings.auto && (this.waiting || this.menu)) row(!this.waiting ? 'The pictures for the look menu are not on the card yet.' : this.waiting === 1 ? 'One look is not on the card yet.' : `${this.waiting} looks are not on the card yet.`, ['Copy now', () => { if (this.paused) throw Error('Another program is using the card.'); return Promise.all(cards.map(c => this.run(c, true))) }])
    const takeOff = async ([c, n]) => { if ((await store.drives()).paused) throw Error('Another program is using the card.'); for (const e of ['.ALR', '.ALT', '.ALD']) if (c.files[n + e]) await store.save(c.path, n + e, new Uint8Array(0)) }
    for (const x of this.extras) { const [c, n, name] = x, mine = (settings.sent[n]?.sums || []).includes(c.files[n + '.ALT'].sum); row(mine ? `${name || n} is no longer kept on the camera here, but it is still on the card.` : `${name || n} is only on the card.`, ['Remove from card', () => takeOff(x)]) }
    if (cards.length && leftOut().length) row(`Not kept on the camera: ${leftOut().map(l => l.name).join(', ')}. To copy one, choose it and tick “Keep on the camera”.`)
    if (startersMissing().length) row(`Starter looks that are not in your library: ${startersMissing().map(l => l.name).join(', ')}.`, ['Add them', addStarters])
    for (const c of this.cards) if (!c.camera && (c.path.length === 3 || c.picked)) row(`${c.label} has not been used with umbraLUT yet.`, ['Use this card', () => this.run(c, true)])
  },
  /** A press in the panel, then a fresh look at the card. */
  async act(f) {
    if (this.running) return
    this.running = true
    try { await f() } catch (e) { toast(e.message) }
    this.seen = ' '; this.due = 1; this.running = false; await this.tick()
  }
}
// ---- The camera app: puts it on the camera by USB. Left out of the page when this build has no installer. ----
const installer = {
  app: null,
  problems: {
    none: 'No camera found. Connect it by USB and switch it on. In Sony’s menu, USB Connection should be Mass Storage.',
    several: 'More than one Sony camera is connected. Leave only the one that should get the app.',
    busy: 'The camera is connected but does not answer. Close other programs that use it, then try again.',
    model: 'This is not a Sony a7.',
    unknown: 'The camera did not say which model it is. Unplug it, switch it off and on, connect it and try again.',
    unsupported: 'This camera does not accept apps.',
    switch: 'The camera did not come back in install mode. Unplug it, switch it off and on, connect it and try again.',
    lost: 'The connection to the camera broke off. Check the cable, switch the camera off and on, then try again.',
    silent: 'The camera stopped answering. Unplug it, take its battery out for ten seconds, then connect it and try again.',
    refused: 'The camera did not accept the app. Switch it off and on, then try again.',
    start: 'The installer could not start on this PC.', other: 'The installation stopped.'
  },
  /** Why the looks cannot go on the card now. Installing without them is still possible. */
  blocked: {
    mode: 'Sony a7 found, but its card does not show up as a drive. On the camera, open Menu, Setup, USB Connection and choose Mass Storage. Then try again.',
    nocard: 'Sony a7 found, but there is no card in it. Put one in, then try again.',
    unused: 'Sony a7 found, but its card has no photo folder yet. Unplug the camera, take one photo, connect it and try again.',
    locked: 'Sony a7 found, but its card is locked. Take it out, slide the small switch on its side up, put it back and try again.'
  },
  other: name => `This is a Sony ${name}. umbraLUT is made only for the first Sony a7 (ILCE-7), so nothing was changed.`,
  /** Whether the app installed from here is newer than what the card says. The app writes its version there when it is opened. */
  newer(c) { const v = t => t.split('.').map(Number), now = settings.installed?.now; if (!now) return false; const a = v(now), b = c.app ? v(c.app) : [0], i = a.findIndex((x, i) => x !== (b[i] || 0)); return (a[0] > 0 || a[1] >= 16) && i >= 0 && a[i] > (b[i] || 0) },
  async load() { this.app = await store.app(); this.show() },
  show() {
    const a = this.app, on = sync.cards.find(c => c.camera && c.app)?.app, had = settings.installed
    // The card names the version that was opened last. It counts when it is news, else the version installed from here does.
    if (on ? on !== had?.seen : !had && settings.fine) this.note(on || '', on || '')
    $('firstInstall').hidden = !a?.available || !!settings.installed || !!settings.away.boxes; $('boxes').hidden = ![...$('boxRow').children].some(b => !b.hidden); $('cameraApp').hidden = !a?.available; $('installMark').hidden = !this.older()
    $('installMenu').title = this.older() ? `${a.name} ${a.version} is new` : ''; $('installMenu').hidden = !web && !a?.available || [...$('boxRow').children].every(b => !b.hidden) // the boxes say the same while all of them show
    tour.place()
    if (web && !a?.available) { $('cameraApp').hidden = false; $('appOpen').hidden = true; $('appInfo').textContent = web.camera(on || '') }
    if (!a?.available) return; $('appOpen').hidden = false
    $('firstInstall').lastElementChild.textContent = `Version ${a.version}`; $('firstInstall').title = `Installs ${a.name} ${a.version} on your a7 over the USB cable`
    if (!settings.installed) { $('appInfo').textContent = `Version ${a.version}, over the USB cable`; $('appOpen').textContent = 'Install on camera'; return }
    const now = settings.installed.now
    $('appInfo').textContent = now === a.version ? `${a.name} ${a.version} is on the camera, the newest version here.` : `${a.name} ${a.version} is ready to install.${now ? ` The camera had ${now} when you last opened the app there.` : ''}`
    $('appOpen').textContent = now === a.version ? 'Install again' : this.older() ? `Update to ${a.version}` : 'Install on camera'
  },
  note(now, seen) { settings.installed = { now, seen }; keepSettings() },
  /** What the camera's own list of apps calls it: Alder up to version 0.16, Umbra after it. */
  title(version) { const [a, b, c] = version.split('.').map(Number); return a === 0 && (b < 16 || b === 16 && !c) ? 'Alder' : 'Umbra' },
  /** Whether the camera is known to have an older version than the one here. */
  older() {
    const a = this.app, now = settings.installed?.now
    if (!a?.available || !now) return false
    const x = now.split('.').map(Number), y = a.version.split('.').map(Number), i = y.findIndex((v, i) => v !== (x[i] || 0))
    return i >= 0 && y[i] > (x[i] || 0)
  },
  async open() {
    if (web) return web.install()
    try { await this.load() } catch (e) { return toast(e.message) }
    $('installPanel').hidePopover(); this.draw('ready'); $('installer').showModal(); $('installGo').focus()
  },
  /** phase: ready, busy, done or failed */
  draw(phase, message = '', without = false, cards = null) {
    const a = this.app, at = { looks: 0, looking: 1, switching: 1, copying: 2, done: 3 }[a.step] || 0, busy = phase === 'busy'
    $('installTitle').textContent = phase === 'done' ? `${a.name} ${a.version} is installed` : `Install ${a.name} ${a.version} on the camera`
    $('installText').textContent = phase === 'done' ? `One last step: unplug the camera and take its battery out for a few seconds. This frees up memory. Without it, some features, such as RAW-LUT, may not work at first.` : busy ? 'Leave the camera connected and switched on until this is done.' : 'Connect the camera by USB and switch it on, with a well charged battery. Your looks go onto its card first, then the app is installed. The looks and photos that are there stay as they are.'
    ;[...$('installSteps').children].forEach((li, i) => { li.className = phase === 'ready' || !i && this.without && at ? '' : i < at || phase === 'done' ? 'done' : i > at ? '' : busy ? 'now' : 'failed' })
    $('installSteps').hidden = $('installBar').hidden = $('licences').hidden = phase === 'done' // only the last step matters then
    $('installBar').value = phase === 'ready' ? 0 : a.percent
    $('installMsg').textContent = message
    $('installWithout').hidden = !without
    $('installCards').replaceChildren(...(cards || []).map(c => { const b = document.createElement('button'); b.type = 'button'; b.textContent = c.label; b.onclick = () => this.run(false, c.path); return b }))
    $('installGo').hidden = phase === 'done'; $('installGo').disabled = $('installClose').disabled = busy; $('installGo').textContent = phase === 'failed' ? 'Try again' : 'Install'; $('installClose').textContent = phase === 'done' ? 'Got it' : phase === 'failed' ? 'Close' : 'Cancel'
  },
  /** First the looks, while the camera is still a drive. Then the camera leaves that mode by itself for the app.
      without: skips the looks. path: the card that was chosen, when there is more than one. */
  async run(without = false, path = '') {
    if (sync.installing || sync.ejecting) return
    this.without = without; sync.installing = true; sync.report(); Object.assign(this.app, { step: 'looks', percent: 0 }); this.draw('busy', sync.due || sync.running ? 'Finishing the copy to the card first.' : 'Looking for the camera.')
    let here = 0, looks = !without
    try {
      await sync.finish(); sync.report()
      const found = await store.camera(), stop = this.blocked[found.state]
      if (found.state === 'model') return this.draw('failed', this.other(found.model))
      if (found.state === 'several') return this.draw('failed', this.problems.several)
      if (found.state === 'none') { this.without = without = true; looks = false } // install.py knows a camera that waits in install mode, and says it when there is none
      if (looks) {
        if (stop) return this.draw('failed', stop + ' Or install the app now and copy the looks afterwards.', true)
        const card = found.cards.length === 1 ? found.cards[0] : found.cards.find(c => c.path === path)
        if (!card) return this.draw('failed', 'Sony a7 found, with more than one card. Which one should get the looks?', false, found.cards)
        sync.tell = t => this.draw('busy', `Sony a7 found. ${t}.`); sync.tell('Checking its card')
        try { here = await sync.add(card.path, card.free) } catch (e) { return this.draw('failed', e.message + ' You can also install the app now and copy the looks afterwards.', true) } finally { sync.tell = null }
        looks = false
      }
      Object.assign(this.app, { step: 'looking' }); this.draw('busy', without ? found.state === 'none' ? '' : 'Sony a7 found.' : here === 1 ? 'One look is on the card.' : `${here} looks are on the card.`)
      await store.install()
      for (;;) {
        this.app = await store.app(); const a = this.app
        if (!a.running) break
        this.draw('busy', a.step === 'switching' ? 'The camera’s screen changes now. The first time, Windows can need a minute to recognise it.' : a.step === 'copying' ? (a.had ? `The camera has ${a.had} now. ` : '') + (a.percent ? `${a.percent}% done.` : '') : '')
        await new Promise(r => setTimeout(r, 300))
      }
      const a = this.app
      if (a.error === 'model') this.draw('failed', this.other(a.detail))
      else if (a.error) this.draw('failed', `${this.problems[a.error] || this.problems.other} Details are in Documents\\Alder Studio\\last install problem.txt.`)
      else {
        this.note(a.version, settings.installed?.seen || ''); this.show(); const title = this.title(a.version); const names = a.now === a.version ? `The camera lists it as ${title}.` : `${a.now ? `The camera still names version ${a.now}.` : 'The camera did not name the new version.'} Open ${title} there to check.`
        this.draw('done', names + (!without ? here === 1 ? ' One look is on its card.' : ` ${here} looks are on its card.` : ' The looks are not on the card yet. After the last step, connect the camera with USB Connection set to Mass Storage' + (settings.auto ? ', and they copy by themselves.' : '. Then press “Copy now” in the list of the camera button.'))) }
    } catch (e) { this.draw('failed', e.message, without) }
    finally { sync.installing = false; sync.running = false; sync.seen = ' '; sync.due = 1; sync.report(); ($('installGo').hidden ? $('installClose') : $('installGo')).focus() }
  }
}
$('appOpen').onclick = $('firstInstall').onclick = () => installer.open()
$('installGo').onclick = () => installer.run()
$('installWithout').onclick = () => installer.run(true)
/** Under this button at the top, inside the window. */
function under(button, box, gap) { const r = button.getBoundingClientRect(), w = box.offsetWidth, left = Math.max(8, Math.min(r.left, innerWidth - w - 8)); Object.assign(box.style, { top: r.bottom + gap + 'px', left: left + 'px', right: 'auto' }); box.style.setProperty('--tip', Math.max(8, r.left + r.width / 2 - left - 7) + 'px') }
$('installPanel').addEventListener('toggle', e => { if (e.newState === 'open') { stay(); under($('installMenu'), $('installPanel'), 6) } })
let movedTimer
const stay = () => { $('moved').hidden = true; $('installMenu').classList.remove('here'); clearTimeout(movedTimer) }
/** Closes the boxes for installing for good, and points at their place in the menu at the top. */
$('boxesAway').onclick = () => {
  settings.away = { ...settings.away, boxes: true }; keepSettings(); web?.boxes?.(); installer.show()
  $('moved').textContent = 'You’ll find it here from now on.'; $('moved').hidden = false; $('installMenu').classList.add('here'); under($('installMenu'), $('moved'), 12); $('installMenu').focus()
  clearTimeout(movedTimer); movedTimer = setTimeout(stay, 9000)
}
hear('keydown', e => { if (sync.installing && e.key === 'Escape') e.preventDefault() }, true) // for the whole window: with its buttons off, the dialog itself hears no keys
$('installer').onclose = () => { if (sync.installing) $('installer').showModal(); else if ($('firstInstall').hidden) $('installMenu').focus() }
$('licences').ontoggle = async () => { const p = $('licences').lastChild; if ($('licences').open && !p.textContent) p.textContent = await store.licences().catch(e => e.message) }
hear('beforeunload', e => { if (sync.installing) e.preventDefault() })
$('eject').onclick = () => { const c = sync.cards.find(c => c.camera); if (c) sync.eject(c) }
$('auto').onchange = () => { settings.auto = $('auto').checked; keepSettings(); sync.due = 1; sync.tick() }

// ---- The first start: one question, and a short tutorial on the real screen. Nothing is blocked meanwhile. ----
const tour = {
  at: -1,
  // where: the part to ring. The text says what to do there.
  steps: [
    { where: () => $('srcWell'), title: 'Add a photo', text: () => 'Choose a plain photo from your camera. You will see every look on it.' },
    { where: () => $('looks'), title: 'Pick a look', text: () => 'Click a look to see it on your photo. To copy the look of another picture instead, add that picture as “Final image” on the right.' },
    { where: () => { const g = $('panel').querySelector('.section'); g.open = true; return g }, title: 'Adjust it', text: () => 'Open a section, move any slider and watch the photo. Double-click a slider’s name to reset it.' },
    { where: () => $('about'), title: 'Keep it', text: () => 'Changes save by themselves. Give the look a name, and tick “Keep on the camera” if you want to shoot with it.' },
    { where: () => $(!$('firstInstall').hidden ? 'firstInstall' : installer.app?.available && !settings.installed ? 'installMenu' : 'cardButton'), title: 'Get it onto the camera', text: () => !installer.app?.available || settings.installed ? web ? web.tour() : 'Connect the camera by USB. The looks you keep copy to it by themselves, and this shows when they are done.' : `First install ${installer.app.name} on the camera ${$('firstInstall').hidden ? 'from this menu' : 'with this box'}. ${web ? 'After that, choose the camera’s card at the top right for your looks.' : 'It puts your looks on the camera’s card too. Later changes copy by themselves whenever the camera is connected.'}` }
  ],
  go(i) {
    this.at = i; const s = this.steps[i], open = !!s
    $('tour').hidden = !open; $('tourRing').toggleAttribute('hidden', !open); // an SVG has no hidden property
     $('tutorial').disabled = open
    if (!open) { this.at = -1; $('tutorial').focus(); return }
    if (i === 1 && settings.folded) { fold(false); keepSettings() }
    $('tourTitle').textContent = s.title; $('tourCount').textContent = `${i + 1} of ${this.steps.length}`
    $('tourBack').hidden = !i; $('tourSkip').hidden = i === this.steps.length - 1; $('tourNext').textContent = i === this.steps.length - 1 ? 'Start working' : 'Next'
    if ($('panel').contains(s.where())) s.where().scrollIntoView({ block: 'nearest' })
    $('tourRing').classList.remove('fresh'); this.place(); void $('tourRing').getBoundingClientRect(); $('tourRing').classList.add('fresh'); $('tourTitle').focus()
  },
  /** Rings the part and puts the text next to it, on the side where it fits. */
  place() {
    const s = this.steps[this.at]; if (!s) return
    $('tourText').textContent = s.text()
    const t = s.where(), r = t.getBoundingClientRect(), p = $('panel').contains(t) ? $('panel').getBoundingClientRect() : { top: 0, bottom: innerHeight }
    const top = Math.max(4, r.top - 8, p.top - 5), bottom = Math.min(innerHeight - 4, r.bottom + 8, p.bottom + 5), left = Math.max(4, r.left - 11), right = Math.min(innerWidth - 4, r.right + 11), seen = r.width && bottom > top + 12
    Object.assign($('tourRing').style, { left: left + 'px', top: top + 'px', width: right - left + 'px', height: bottom - top + 'px', visibility: seen ? '' : 'hidden' })
    const w = $('tour').offsetWidth, h = $('tour').offsetHeight, hold = (v, most) => Math.max(12, Math.min(most - 12, v))
    let x = (innerWidth - w) / 2, y = (innerHeight - h) / 2
    if (seen) if ($('side').contains(t)) { x = $('side').getBoundingClientRect().left - w - 14; y = top } else { x = left; y = top > innerHeight / 2 ? top - h - 14 : bottom + 14 }
    $('tour').style.left = hold(x, innerWidth - w) + 'px'; $('tour').style.top = hold(y, innerHeight - h) + 'px'
  }
}
$('tutorial').onclick = () => { if (!$('welcome').hidden) welcome(false); tour.go(0) }
$('tourNext').onclick = () => tour.go(tour.at + 1); $('tourBack').onclick = () => tour.go(tour.at - 1); $('tourSkip').onclick = () => tour.go(-1)
hear('keydown', e => { if (e.key === 'Escape' && tour.at >= 0 && !spot(e).closest('dialog, [popover], .num') && !page.querySelector('dialog[open], :popover-open')) tour.go(-1) })
hear('resize', () => tour.place()); $('panel').addEventListener('scroll', () => tour.place())
/** Asks once whether this is the first time. Any answer, or simply adding a photo, counts. */
function welcome(ask) { $('welcome').hidden = !ask; if (ask) $('newHere').focus(); else { settings.known = true; keepSettings() } }
$('known').onclick = () => { welcome(false); askEditor(() => (look() ? $('strip').querySelector('[aria-selected=true]') : $('fresh')).focus()) }
$('newHere').onclick = () => { welcome(false); askEditor(() => tour.go(0)) }

// ---- Start ----
;(async () => {
  try {
    if (!web) fetch('alive').catch(() => {}) // the program closes when this window does
    const s = await store.settings(); if (s) try { Object.assign(settings, JSON.parse(s)); settings.editor = Engine.editorId(settings.editor) } catch { }
    const d = await store.looks(), bad = []
    let swapped = false
    const gold = async o => { const g = Object.assign(Looks.read(await (await store.asset('gold200.look.json')).text()), { id: 'gold-200' }, o); put(g); saveLook(g) }
    for (const { id, text } of d.looks) try {
      const l = Object.assign(Looks.read(text), { id })
      // The first Gold 200 was replaced by Kodak Gold 200 on 2026-12-24. The old one goes to Deleted looks.
      if (id === 'gold-200' && l.builtin && l.name === 'Gold 200') { await store.remove(id); await gold({ sync: l.sync }); swapped = true } else put(l)
    } catch { bad.push(id) }
    // An imported copy of the new look would be there twice.
    if (swapped) for (const l of state.looks.filter(l => !l.builtin && l.name === 'Kodak Gold 200' && l.from === 'GOLD200.ALT' && Engine.isNeutral(l.edits) && l.amount === 1)) { state.looks.splice(state.looks.indexOf(l), 1); await store.remove(l.id) }
    // An edited one keeps its edits under its own name. On the camera, a look with the same name would replace the built-in one.
    if (swapped) for (const l of state.looks) if (!l.builtin && l.name === 'Kodak Gold 200') { l.name = Looks.freeName('Kodak Gold 200 edited', state.looks.map(x => x.name)); saveLook(l) }
    if (d.fresh) await gold()
    if (bad.length) toast(`Could not open ${bad.join(', ')}. The file is still in ${d.folder}.`)
    state.id = (state.looks.find(l => l.id === settings.look) || state.looks[0] || { id: '' }).id; last = copyOf(look())
    const p = await store.photo()
    if (p) try { const f = new File([bytesOf(p)], settings.photo || 'Last photo'), photo = await readPhoto(f); await enlarge(photo, f); state.src = photo } catch { }
  } catch (e) { toast(e.message) }
  fold(!!settings.folded); $('auto').checked = settings.auto; $('undo').disabled = true
  await openSample()
  // Until 2026-12-26 the film looks that the camera app also has inside were delivered with "Keep on the camera" off, so changes to them never
  // reached the camera. On is the normal state for every look, so they are switched on once.
  if (!settings.filmsKept) {
    settings.filmsKept = true; keepSettings()
    for (const l of state.looks) if (!l.sync && insideApp().some(c => c.name === l.name)) { l.sync = true; saveLook(l) }
    last = copyOf(look())
  }
  if (web?.first) addStarters() // a new visitor has something to choose from right away
  setThumb(); show(); sync.panel(); sync.due = 1
  if (!settings.known) welcome(true); else if (!settings.editorAsked) askEditor(() => {}) // also once for those who had Studio before this question
  installer.load().catch(e => toast(e.message))
  const loop = async () => { await sync.tick(); if (!web?.signal.aborted) setTimeout(loop, 2000) }; if (web) web.ready({ Looks, installer, state, settings, sync, store, toast, busy, settle, importLooks, show, fit, refresh, tour, put, saveLook, setThumb, unmade, look, stop: () => { for (const w of [work, cardWork, lab, ...crew.all]) w.stop() } }); loop()
})()
