// Umbra Studio. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
/* Files in a browser, for app.js. The same calls as the "store" object there, which talks to the Windows program.
   Looks, settings and photos are in the browser's own database on this computer. The card is a folder the visitor picks (Chrome and Edge),
   other browsers get a .zip with the same files. Nothing is ever sent anywhere. */
function browserStore(web, assets) {
  const CAN = typeof showDirectoryPicker === 'function' // writing to a folder
  // ---- The library ----
  let memory = null // when the browser keeps nothing, for example in some private windows
  const opened = new Promise((ok, no) => {
    const q = indexedDB.open('alder-studio', 1)
    q.onupgradeneeded = () => { for (const n of ['looks', 'deleted', 'kept']) q.result.createObjectStore(n) }
    q.onsuccess = () => { q.result.onversionchange = () => q.result.close(); ok(q.result) }; q.onerror = () => no(q.error)
  }).catch(() => { memory = { looks: new Map(), deleted: new Map(), kept: new Map() }; web.forgetful = true })
  /** One step in the database. f gets the table and returns a request, whose result is the answer. */
  const table = async (name, f) => {
    const db = await opened
    if (memory) { const m = memory[name]; return f({ get: k => m.get(k), put: (v, k) => void m.set(k, v), delete: k => void m.delete(k), getAll: () => [...m.values()], getAllKeys: () => [...m.keys()] }) }
    return new Promise((ok, no) => {
      const t = db.transaction(name, 'readwrite'), r = f(t.objectStore(name))
      t.oncomplete = () => ok(r && r.result); t.onabort = t.onerror = () => no(Error(t.error?.name === 'QuotaExceededError' ? 'The browser has no room left for this. Free some space and try again.' : 'The browser could not save this. ' + (t.error?.message || '')))
    })
  }
  const kept = (key, value) => value === undefined ? table('kept', t => t.get(key)) : table('kept', t => t.put(value, key))

  // ---- The card ----
  // card and folder: { handle, state }. state: 'ok', 'ask' (the browser wants a new permission) or 'gone' (not connected).
  const places = { card: null, folder: null }, zips = new Map()
  const LOOK = /^(?!P\d\d\.)[A-Z0-9]{1,8}\.(ALT|ALD|ALR)$/, SAMPLE = /^([0-9A-F]{8}|BEFORE)\.SMP$/
  const hex = n => n.toString(16).padStart(8, '0'), letters = (b, a, z) => new TextDecoder().decode(b.subarray(a, z)).replace(/\0+$/, '')
  const head = async (blob, a, z) => { const b = new Uint8Array(await blob.slice(a, z).arrayBuffer()); return [b, new DataView(b.buffer)] }
  /** The checksum stored inside a look file, and its readable name. Damaged or foreign files give "?". The same rules as Describe in Launcher.cs. */
  async function describe(name, f) {
    let sum = '', title = ''
    try {
      if (name.endsWith('.ALT')) { if ([1048640, 8388672, 2317894].includes(f.size)) { const [b, v] = await head(f, 0, 64); if (b[0] === 65 && b[1] === 76 && b[2] === 84) { sum = hex(v.getUint32(12, true)); title = letters(b, 16, 48) } } }
      else if (name.endsWith('.ALR')) { const [b, v] = await head(f, 0, 12); if (b.length === 12 && letters(b, 0, 4) === 'ALR1' && f.size === 4096 + b[6] * 2097152) sum = hex(v.getUint32(8, true)) }
      else if (f.size === 2074) sum = hex((await head(f, 2070, 2074))[1].getUint32(0))
    } catch { }
    return { sum: sum || '?', name: title }
  }
  async function describeSample(f) {
    try { const [b, v] = await head(f, 0, 32); if (b.length === 32 && letters(b, 0, 4) === 'SMP1' && f.size === 32 + v.getUint32(20, true)) return hex(v.getUint32(8, true)) + hex(v.getUint32(12, true)) } catch { }
    return ''
  }
  /** What is in a folder: names in capitals, as the card has them. */
  async function list(dir) { const m = new Map(); for await (const [n, h] of dir.entries()) m.set(n.toUpperCase(), h); return m }
  const inside = async (dir, name, create) => { const h = (await list(dir)).get(name); return h?.kind === 'directory' ? h : create ? dir.getDirectoryHandle(name, { create: true }) : null }
  const target = async (dir, create) => dir.name.toUpperCase() === 'ALDER' ? dir : inside(dir, 'ALDER', create)
  async function look(p) {
    const old = p.state
    try { if ((await p.handle.queryPermission?.({ mode: 'readwrite' }) ?? 'granted') !== 'granted') p.state = 'ask'; else { for await (const _ of p.handle.keys()) break; p.state = 'ok' } } catch { p.state = 'gone' }
    if (p.state !== old && p === places.card) web.changed()
  }
  const label = h => h.name.replace(/[\\/]+$/, '') || 'the card'
  async function cardOf(root, h) {
    const top = await list(h), dir = await target(h), files = {}, samples = {}; let app = ''
    if (dir) for (const [n, f] of await list(dir)) {
      if (f.kind === 'file' && LOOK.test(n)) files[n] = await describe(n, await f.getFile())
      if (f.kind === 'file' && n === 'APP.TXT') { const t = await f.getFile(); if (t.size < 200) app = await t.text() }
      if (f.kind === 'directory' && n === 'SAMPLE') for (const [s, g] of await list(f)) if (g.kind === 'file' && SAMPLE.test(s)) samples[s] = await describeSample(await g.getFile())
    }
    const mine = root === 'card', photos = top.get('DCIM')?.kind === 'directory', camera = mine && photos && (top.has('ALDER') || top.has('A7PROBE'))
    // A folder without APP.TXT is for a camera app that is not known here, so it gets the files of the newest one.
    const reads = x => mine || app ? x.test(app) : true
    if (mine) places.card.wrong = !photos
    return { path: root, label: label(h), camera, picked: mine && photos, sony: false, reader: false, app: /^[A-Za-z][A-Za-z ]* (\d+(\.\d+)+)\b/.exec(app)?.[1] || '', fine: reads(/\bsteps\b.*\b128\b/), blue: reads(/\blook [23]\b/), raw: reads(/\blook 3\b/), film: reads(/\bfilm 1\b/), files, samples }
  }
  const same = (a, b) => { if (a.length !== b.length) return false; for (let i = 0; i < a.length; i++) if (a[i] !== b[i]) return false; return true }
  /** Writes one file and reads it back. The browser writes next to the old file and swaps, so a break leaves the old one or the new one. */
  async function write(root, name, body, sample) {
    if (!(sample ? SAMPLE : LOOK).test(name)) throw Error('That file name cannot be used on the camera.')
    const data = new Uint8Array(body.buffer ? body.buffer.slice(body.byteOffset, body.byteOffset + body.byteLength) : body), zip = zips.get(root)
    if (zip) { const n = 'ALDER/' + (sample ? 'SAMPLE/' : '') + name; if (data.length) zip.set(n, { blob: new Blob([data]), crc: web.crc32(data), size: data.length }); else zip.delete(n); return true }
    const p = places[root]; if (p) await look(p); if (p?.state !== 'ok') throw Error('The card is no longer there. Connect it again.')
    try {
      let dir = await target(p.handle, !!data.length); if (dir && sample) dir = await inside(dir, 'SAMPLE', !!data.length)
      const old = dir && (await list(dir)).get(name)
      if (!data.length) { if (old) await dir.removeEntry(old.name); return true } // removes this one file
      const f = old || await dir.getFileHandle(name, { create: true })
      try { const w = await f.createWritable(); try { await w.write(data); await w.close() } catch (e) { await w.abort().catch(() => {}); throw e } }
      catch (e) { if (!old) await dir.removeEntry(name).catch(() => {}); throw e }
      if (!same(new Uint8Array(await (await f.getFile()).arrayBuffer()), data)) { await dir.removeEntry(f.name).catch(() => {}); throw Error(`${name} did not save correctly. Try again or check the card.`) }
      return true
    } catch (e) {
      if (!(e instanceof DOMException)) throw e
      throw Error(e.name === 'QuotaExceededError' ? 'The card is full. Make some room on it, then try again.' : e.name === 'NotFoundError' ? 'The card is no longer there. Connect it again.' : e.name === 'NoModificationAllowedError' || e.name === 'NotAllowedError' ? `The browser could not write ${name}. Check that the card is not locked and that no other program uses it.` : `${name} could not be saved. ${e.message}`)
    }
  }
  async function choose(which) {
    try {
      const handle = await showDirectoryPicker({ mode: 'readwrite', id: 'alder-' + which }); places[which] = { handle, state: 'ok' }
      if (which === 'card') await kept('card', handle).catch(() => {}); return which
    } catch (e) { if (e.name === 'AbortError') return null; throw Error('The browser could not open that folder. ' + e.message) }
  }

  const store = {
    canWrite: CAN, places,
    asset: async name => new Response(name.endsWith('.yuv') ? Uint8Array.from(atob(assets[name]), c => c.charCodeAt(0)) : assets[name]),
    looks: async () => {
      const [texts, ids, started] = [await table('looks', t => t.getAll()), await table('looks', t => t.getAllKeys()), await kept('started')]
      if (!started) { web.first = true; await kept('started', true) }
      return { fresh: !started, folder: 'this browser', looks: ids.map((id, i) => ({ id, text: texts[i] })) }
    },
    write: async (id, text) => { await table('looks', t => t.put(text, id)); if (!store.asked) { store.asked = true; navigator.storage?.persist?.().catch(() => {}) } },
    remove: async id => { const text = await table('looks', t => t.get(id)); if (text) await table('deleted', t => t.put(text, id + ' ' + new Date().toISOString())); await table('looks', t => t.delete(id)) },
    settings: async text => text === undefined ? await kept('settings') ?? null : kept('settings', text),
    photo: async blob => blob === undefined ? await kept('photo') ?? null : kept('photo', blob),
    sample: async blob => blob === undefined ? await kept('sample') ?? null : kept('sample', blob),
    drives: async () => { const roots = []; for (const [n, p] of Object.entries(places)) if (p) { await look(p); if (p.state === 'ok') roots.push(n) } return { paused: false, ejected: [], roots } },
    cards: async () => {
      const out = []; for (const [n, p] of Object.entries(places)) if (p) { await look(p); if (p.state === 'ok') out.push(await cardOf(n, p.handle)) }
      for (const [root, zip] of zips) { const files = {}; for (const [n, f] of zip) { const short = n.slice(6); if (LOOK.test(short)) files[short] = await describe(short, f.blob) } out.push(store.zipCard(root, files)) }
      return out
    },
    /** A pretend card for the .zip. It is for the newest camera app, because nothing can be read from the real card. */
    zipCard: (path, files = {}) => ({ path, label: 'the .zip file', camera: false, sony: false, reader: false, app: '', fine: true, blue: true, raw: true, files, samples: {} }),
    newZip: () => { zips.clear(); zips.set('zip', new Map()); return 'zip' }, takeZip: root => { const z = zips.get(root); zips.delete(root); return z },
    app: async () => web.helper ? { available: true, name: 'umbraLUT', version: web.helper.version } : { available: false }, licences: async () => '',
    open: () => new Promise(ok => {
      const i = document.createElement('input'); i.type = 'file'; i.multiple = true
      i.accept = '.cube,.3dl,.look,.csp,.spi1d,.spi3d,.vlt,.m3d,.mga,.dat,.cub,.clf,.ctf,.cdl,.cc,.ccc,.lut,.txt,.xmp,.lrtemplate,.dcp,.dng,.png,.tif,.tiff,.alt,.ald,.json'
      i.onchange = () => ok([...i.files].map(f => ({ name: f.name, near: false, data: f }))); i.oncancel = () => ok(null); i.click()
    }),
    /** The .ALT files in the card and folder that are open now, or in a folder that is given, and in the ALDER folder inside it. */
    alts: async handles => {
      const out = []; for (const h of handles || Object.values(places).filter(p => p?.state === 'ok').map(p => p.handle)) try {
        const top = await list(h), alder = top.get('ALDER')
        for (const [n, f] of [...top, ...(alder?.kind === 'directory' ? await list(alder) : [])]) if (f.kind === 'file' && n.endsWith('.ALT')) out.push(await f.getFile())
      } catch { }
      return out
    },
    choose: async () => CAN ? choose('folder') : store.newZip(),
    chooseCard: () => choose('card'),
    allow: async () => { const p = places.card; if (await p.handle.requestPermission({ mode: 'readwrite' }) !== 'granted') throw Error('Without permission the page cannot use the card.') },
    forgetCard: async () => { places.card = null; await table('kept', t => t.delete('card')) },
    lastCard: async () => { const h = CAN && await kept('card').catch(() => null); if (h) { places.card = { handle: h, state: '' }; await look(places.card) } },
    save: (root, name, data) => write(root, name, data), saveSample: (root, name, data) => write(root, name, data, true)
  }
  return store
}

/** Files as one .zip without packing, so also old programs open it. files: name to { blob, crc, size }. */
function makeZip(files) {
  const parts = [], end = [], now = new Date(), time = now.getHours() << 11 | now.getMinutes() << 5 | now.getSeconds() >> 1, day = now.getFullYear() - 1980 << 9 | now.getMonth() + 1 << 5 | now.getDate(); let at = 0, size = 0
  for (const [name, f] of files) {
    const n = new TextEncoder().encode(name), make = central => {
      const b = new Uint8Array((central ? 46 : 30) + n.length), v = new DataView(b.buffer), o = central ? 2 : 0
      v.setUint32(0, central ? 0x02014b50 : 0x04034b50, true); if (central) v.setUint16(4, 20, true)
      v.setUint16(4 + o, 20, true); v.setUint16(6 + o, 0x800, true); v.setUint16(10 + o, time, true); v.setUint16(12 + o, day, true); v.setUint32(14 + o, f.crc, true); v.setUint32(18 + o, f.size, true); v.setUint32(22 + o, f.size, true); v.setUint16(26 + o, n.length, true)
      if (central) v.setUint32(42, at, true); b.set(n, central ? 46 : 30); return b
    }
    const h = make(false), c = make(true); parts.push(h, f.blob); end.push(c); at += h.length + f.size; size += c.length
  }
  const e = new Uint8Array(22), v = new DataView(e.buffer); v.setUint32(0, 0x06054b50, true); v.setUint16(8, files.size, true); v.setUint16(10, files.size, true); v.setUint32(12, size, true); v.setUint32(16, at, true)
  return new Blob([...parts, ...end, e], { type: 'application/zip' })
}
/** The files of a .zip, packed or not. */
async function readZip(blob) {
  const b = new Uint8Array(await blob.arrayBuffer()), v = new DataView(b.buffer), bad = Error('This .zip cannot be opened.'), out = []
  let e = b.length - 22; while (e >= 0 && v.getUint32(e, true) !== 0x06054b50) e--; if (e < 0) throw bad
  for (let i = 0, p = v.getUint32(e + 16, true); i < v.getUint16(e + 10, true); i++) {
    if (p + 46 > b.length || v.getUint32(p, true) !== 0x02014b50) throw bad
    const how = v.getUint16(p + 10, true), size = v.getUint32(p + 20, true), n = v.getUint16(p + 28, true), at = v.getUint32(p + 42, true), name = new TextDecoder().decode(b.subarray(p + 46, p + 46 + n)), from = at + 30 + v.getUint16(at + 26, true) + v.getUint16(at + 28, true)
    const part = new Blob([b.subarray(from, from + size)]); if (how !== 0 && how !== 8) throw bad
    if (!name.endsWith('/')) out.push({ name, blob: how ? await new Response(part.stream().pipeThrough(new DecompressionStream('deflate-raw'))).blob() : part })
    p += 46 + n + v.getUint16(p + 30, true) + v.getUint16(p + 32, true)
  }
  return out
}
