'use strict'
// Umbra Studio. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
/* Saved looks: the file format, names and imports. No page access. The format is described in README.md. */
const Looks = (() => {
const E = typeof Engine !== 'undefined' ? Engine : require('./engine.js'), Files = typeof Luts !== 'undefined' ? Luts : require('./luts.js'), Live = typeof LiveView !== 'undefined' ? LiveView : require('./liveview.js'), F = typeof Film !== 'undefined' ? Film : require('./film.js')
const toText = b => { let s = ''; for (let i = 0; i < b.length; i += 30000) s += String.fromCharCode(...b.subarray(i, i + 30000)); return btoa(s) }
const toBytes = t => Uint8Array.from(atob(t), c => c.charCodeAt(0))
/** LUT values as 16-bit little endian whole numbers, 0 to 65535. */
function packLut(lut) {
  const b = new Uint8Array(2 * lut.data.length), v = new DataView(b.buffer)
  for (let i = 0; i < lut.data.length; i++) v.setUint16(2 * i, Math.round(65535 * E.clamp(lut.data[i])), true)
  return { n: lut.n, data: toText(b) }
}
const floats = v => ({ f32: toText(new Uint8Array(v.buffer, v.byteOffset, v.byteLength)) }), fromFloats = t => { const b = toBytes(String(t.f32)); return new Float32Array(b.buffer, 0, b.length >> 2) }
/** The master beside that copy: chain has the untouched steps of an opened LUT, exact has the values of a made one, all as 32-bit floats. */
function packMaster(lut) {
  if (lut.packed) return lut.packed // a LUT never changes, only its look does
  const out = packLut(lut)
  if (lut.chain) out.chain = lut.chain.map(s => s.n ? { n: s.n, ...floats(s.data) } : s.lists ? { kind: s.kind, lists: s.lists.map(floats) } : s)
  else if (lut.data.some(x => Math.abs(65535 * x - Math.round(65535 * x)) > .02)) out.exact = floats(lut.data)
  Object.defineProperty(lut, 'packed', { value: out }); return out
}
const DAMAGED = 'This look file is damaged.', list = (v, n) => Array.isArray(v) && v.length === n && v.every(Number.isFinite)
function unpackMaster(d) {
  const lut = unpackLut(d); if (!lut) return lut
  if (d.exact) { const x = fromFloats(d.exact); if (x.length !== lut.data.length || !x.every(Number.isFinite)) throw Error(DAMAGED); lut.data = x }
  if (Array.isArray(d.chain) && d.chain.length) lut.chain = d.chain.map(s => {
    if (s?.n) { const data = fromFloats(s); if (!Number.isInteger(s.n) || s.n < 2 || s.n > 256 || data.length !== 3 * s.n ** 3) throw Error(DAMAGED); return { n: s.n, data } }
    if (s?.kind === 'curves' || s?.kind === 'places') { const lists = (s.lists || []).map(fromFloats); if (lists.length !== 3 || lists.some(l => l.length < 2)) throw Error(DAMAGED); return { kind: s.kind, lists } }
    if (!(s?.kind === 'linear' || s?.kind === 'matrix' && list(s.m, 12) || s?.kind === 'log' && Object.hasOwn(E.LOGCURVES, s.name) || s?.kind === 'scale' && list(s.by, 3) && list(s.add, 3) || s?.kind === 'cdl' && list(s.slope, 3) && list(s.offset, 3) && list(s.power, 3) && Number.isFinite(s.sat))) throw Error(DAMAGED)
    return s
  })
  return lut
}
/** The colour pairs a look was made from, so that it can be made again: [plain r, g, b, wanted r, g, b, weight] each. */
const packFit = r => ({ pairs: r.pairs.map(p => [...p.x, ...p.y, p.w].map(v => +v.toFixed(5))), reach: r.reach, smooth: r.smooth, heldOut: +r.heldOut.toFixed(3) })
const cleanFit = f => f && Array.isArray(f.pairs) && f.pairs.length <= 5000 && f.pairs.every(p => list(p, 7)) && f.reach > 0 && f.smooth > 0 ? { pairs: f.pairs, reach: f.reach, smooth: f.smooth, heldOut: +f.heldOut || 0 } : null
function unpackLut(d) {
  if (!d) return null
  if (!Number.isInteger(d.n) || d.n < 2 || d.n > 65) throw Error('This look file is damaged.')
  let data
  if (Array.isArray(d.data)) data = Float32Array.from(d.data, x => E.clamp(+x || 0))
  else { const b = toBytes(String(d.data)), v = new DataView(b.buffer); data = new Float32Array(b.length >> 1); for (let i = 0; i < data.length; i++) data[i] = v.getUint16(2 * i, true) / 65535 }
  if (data.length !== 3 * d.n ** 3) throw Error('This look file is damaged.')
  return { n: d.n, data }
}
/** What a look was made from, when that has terms of its own. It stays with the look through renaming, copying, changes and syncing, and in an
    exported .cube as a line. film: the look carries the credit and stays under CC BY-SA 4.0. Without film it cannot be shared. */
const SOURCES = { portra400: { name: 'Kodak Portra 400', film: true }, e100: { name: 'Kodak Ektachrome E100', film: true }, cine50d: { name: 'CineStill 50D', film: true }, table: { name: 'film measurements', film: true }, gold200: { name: 'Kodak Gold 200' } }
// gold200 is not based on the measurements, so it has no credit line.
// The wording of the credit is the author's own.
const WHO = 'Paulo Cunha Martins - Alchemy Color (Athanor 2027)', CHANGED = 'The measured densities were converted to positive colours, a colour table was calculated from them, and the person sharing the look changed it further.'
const CREDIT = `Film measurements: ${WHO}, CC BY-SA 4.0, changed`
const cleanBase = v => Object.keys(SOURCES).filter(k => Array.isArray(v) && v.includes(k))
/** Looks saved before there was a base say it in their note and in what they were made from. */
function baseOf(d) {
  if (Array.isArray(d.base)) return cleanBase(d.base)
  const from = String(d.from ?? ''), note = String(d.note ?? ''), out = /and Kodak Gold 200 colour charts/.test(from) ? ['gold200'] : []
  if (/Alchemy Color/.test(note)) { const f = Object.keys(SOURCES).filter(k => k !== 'gold200' && from.includes(`and ${SOURCES[k].name} colour charts`)); out.push(...f.length ? f : ['table']) }
  return cleanBase(out)
}
const creditOf = l => l.lut && l.base.some(b => SOURCES[b].film) ? CREDIT : ''
/** Settings of grain and halation as whole numbers in range, or null when everything is as at the start. */
function cleanFilm(d) {
  if (!d || typeof d !== 'object') return null
  const out = {}; for (const k in F.NONE) out[k] = k === 'tint' ? list(d.tint, 3) ? d.tint.map(v => Math.max(0, Math.min(255, Math.round(v)))) : [...F.NONE.tint] : Number.isFinite(d[k]) ? Math.max(0, Math.min(F.MAX[Object.keys(F.NONE).indexOf(k)], Math.round(d[k]))) : F.NONE[k]
  return JSON.stringify(out) === JSON.stringify(F.NONE) ? null : out
}
/** They are not colours, so a .cube has them as a line that other programs skip: the 16 bytes of the camera's look file. */
const filmLine = f => F.has(f) ? `# umbraLUT-film: ${Array.from(F.toBytes(f), b => b.toString(16).padStart(2, '0')).join('')}\n` : ''
const filmIn = text => { const m = /^#\s*umbraLUT-film:\s*([0-9a-f]{32})\s*$/m.exec(text.slice(0, 4000)); return m && cleanFilm(F.fromBytes(Uint8Array.from(m[1].match(/../g), h => parseInt(h, 16)))) }
/** The lines for the top of a .cube, or nothing. */
const cubeLines = l => {
  const film = l.base.filter(b => SOURCES[b].film), id = l.base.length ? `# umbraLUT-based-on: ${l.base.join(',')}\n` : '', own = filmLine(l.film)
  return !film.length ? own + id : `${own}${id}# Based on: ${film.map(b => SOURCES[b].name).join(', ')}\n# Film measurements: ${WHO}, CC BY-SA 4.0\n# Source: https://github.com/alchemy-color/athanor\n# Changed: ${CHANGED}\n# Licence of this look: CC BY-SA 4.0, https://creativecommons.org/licenses/by-sa/4.0/\n# Please keep these lines when you share it.\n`
}
const baseIn = text => cleanBase((/^#\s*umbraLUT-based-on:\s*([a-z0-9, ]{1,80})\s*$/m.exec(text.slice(0, 4000))?.[1] || '').split(/[\s,]+/))
const short = (t, n) => [...String(t ?? '')].slice(0, n).join('')
function create(o = {}) {
  return { id: '', uid: '', name: 'New look', slot: '', builtin: false, kept: false, amount: 1, steps: 64, kelvin: 0, editor: '', edits: E.neutral(), film: null, lut: null, fit: null, log: '', raw: null, from: '', note: '', base: [], warn: false, sync: true, created: new Date().toISOString(), ...o }
}
function write(l) {
  return JSON.stringify({ format: 'alder-look-2', name: l.name, slot: l.slot, builtin: l.builtin, kept: l.kept, amount: l.amount, steps: l.steps, kelvin: l.kelvin, editor: l.editor, edits: l.edits, film: l.film || undefined, lut: l.lut && (l.raw ? packLut(l.lut) : packMaster(l.lut)), fit: l.fit || undefined, log: l.log, raw: l.raw && packMaster(l.raw), from: l.from, note: l.note, base: l.base.length ? l.base : undefined, warn: l.warn, sync: l.sync, created: l.created, uid: l.uid || undefined })
}
/** The ranges of single colours, see engine.js. Anything that is not one is left out. */
function cleanRange(r) {
  const out = {}
  for (let i = 0; i < E.BANDS.length; i++) for (const [part, low, high] of [['hue', -180, 180], ['sat', 0, 100], ['lum', 0, 100]]) {
    const v = r?.[i]?.[part]
    if (Array.isArray(v) && v.length === 4 && v.every((x, j) => Number.isFinite(x) && x >= (j ? v[j - 1] : low) && x <= high) && (part !== 'hue' || v[1] <= 0 && v[2] >= 0)) (out[i] ||= {})[part] = v
  }
  return Object.keys(out).length ? out : null
}
/** The same for the brightness masks. */
function cleanMasks(r) {
  const out = {}
  E.MASKS.forEach((_, i) => { const v = r?.[i]; if (Array.isArray(v) && v.length === 4 && v.every((x, j) => Number.isFinite(x) && x >= (j ? v[j - 1] : 0) && x <= 100)) out[i] = v })
  return Object.keys(out).length ? out : null
}
function read(text) {
  let d; try { d = JSON.parse(text) } catch { }
  if (!d || !/^alder-look-[12]$/.test(d.format)) throw Error('This is not a saved look.')
  const edits = E.neutral(), given = d.edits || {}, ok = x => Number.isFinite(x) && Math.abs(x) <= 720
  const range = cleanRange(given.range); if (range) edits.range = range
  const masks = cleanMasks(given.maskRange); if (masks) edits.maskRange = masks
  for (const k in edits) { if (k === 'range' || k === 'maskRange') continue; const v = given[k]; if (Array.isArray(edits[k]) ? Array.isArray(v) && v.length === edits[k].length && v.every(ok) : ok(v)) edits[k] = v }
  const log = Files.LOGS[d.log] ? d.log : '', raw = unpackMaster(d.raw), lut = unpackMaster(d.lut)
  if (raw && lut && log) lut.chain = Files.adapt(raw, log).chain // the conversion of flat footage is worked out again from the untouched LUT
  return create({
    name: short(d.name, 31).trim() || 'Look', slot: /^(?!P\d\d$)[A-Z0-9]{1,8}$/.test(d.slot) ? d.slot : '', builtin: d.builtin === true, kept: d.kept === true, amount: Number.isFinite(d.amount) ? E.clamp(d.amount) : 1, steps: d.steps === 128 ? 128 : 64, kelvin: E.goodKelvin(d.kelvin) ? d.kelvin : 0, editor: E.editorId(d.editor), edits, film: cleanFilm(d.film),
    lut, fit: cleanFit(d.fit), log, raw, from: short(d.from, 200), note: short(d.note, 400), base: baseOf(d), warn: d.warn === true, sync: d.sync !== false, uid: /^[0-9a-f]{32}$/.test(d.uid) ? d.uid : '', created: Number.isNaN(Date.parse(d.created)) ? new Date().toISOString() : d.created
  })
}
/** Opens a look or a LUT of another program as a new look. picture: its content if it is one, as {width, height, data}, RGB from 0 to 1. */
function open(fileName, bytes, picture) {
  const stem = fileName.replace(/(\.look)?\.[^.]+$/, ''), type = fileName.split('.').pop().toLowerCase(), text = () => new TextDecoder().decode(bytes)
  if (type === 'json') return Object.assign(read(text()), { slot: '', builtin: false, created: new Date().toISOString() })
  const base = { name: short(stem, 31) || 'Look', from: fileName }
  if (type === 'alt' && bytes[3] === 50) { const t = E.readLook2(bytes); return create({ ...base, name: t.name || base.name, kelvin: t.kelvin, film: cleanFilm(F.fromBytes(t.film)), lut: t.lut, base: /Alchemy Color/.test(t.credit) ? ['table'] : [], note: 'Opened from a finished camera table, so the original sliders are not in it.' }) }
  if (type === 'alt') { const t = E.readTable(bytes); return create({ ...base, name: t.name || base.name, steps: t.steps, kelvin: t.kelvin, lut: E.lutFromTable(E.coarse(t.table)), note: 'Opened from a finished camera table, so the original sliders are not in it.' }) }
  // Named and marked as what it is, and kept off the camera, where it would pass for the real look in photos.
  if (type === 'ald') return create({ ...base, name: short(stem, 21) + ' live view', lut: E.makeLut(33, Live.read(bytes)), warn: true, sync: false, note: `Only the live view of a look, so its colours are off. For the real look, import ${stem}.ALT.` })
  const lut = picture && Files.picture(picture), f = picture ? lut && { lut, name: '', note: '', log: '' } : Files.open(fileName, bytes)
  if (!f) throw Error('This picture is not a LUT.')
  return create({ ...base, name: short(f.name, 31).trim() || base.name, lut: f.lut, log: f.log, note: f.note, base: type === 'cube' ? baseIn(text()) : [], film: type === 'cube' ? filmIn(text()) : null })
}
/** Turns the conversion for normal photos on or off, for a LUT made for flat log footage. The untouched LUT stays in raw. */
function adapt(l, on) {
  if (on === !!l.raw) return
  if (on) { l.raw = l.lut; l.lut = Files.adapt(l.raw, l.log) } else { l.lut = l.raw; l.raw = null }
}
/** Picked files, without each .ALD whose .ALT is there too: the .ALT holds the full look and names its .ALD by checksum.
    Files with near: true were not picked. They were found next to an .ALD and count only when they belong to it. */
function pair(files) {
  const type = f => f.name.split('.').pop().toLowerCase(), alds = files.filter(f => type(f) === 'ald' && f.bytes.length === 2074)
  const stem = f => f.name.replace(/\.[^.]+$/, '').toLowerCase()
  // With a fixed white balance there is no checksum of the .ALD, and never in the new files (ALT2), so the names have to do.
  const belongs = (alt, ald) => { try { if (alt.bytes[3] === 50) return stem(alt) === stem(ald) && !!E.readLook2(alt.bytes); const t = E.readTable(alt.bytes); return t.kelvin ? stem(alt) === stem(ald) : t.live === new DataView(ald.bytes.buffer, ald.bytes.byteOffset, 2074).getUint32(2070) } catch { return false } }
  const done = new Set(), keep = files.filter(f => { if (type(f) !== 'alt') return true; const mine = alds.filter(d => belongs(f, d)); for (const d of mine) done.add(d); return !f.near || mine.length > 0 })
  return { files: keep.filter(f => !done.has(f)), swapped: keep.filter(f => f.near && type(f) === 'alt').map(f => f.name) }
}
/** A file name for the library folder that is not in use yet. */
function newId(name, used) {
  const stem = name.normalize('NFD').toLowerCase().replace(/[^a-z0-9]+/g, '-').replace(/^-+|-+$/g, '').slice(0, 30).replace(/-+$/, '') || 'look'
  let id = stem; for (let i = 2; used.has(id); i++) id = `${stem}-${i}`
  return id
}
/** P01 to P32 belong to the camera app's own live view profiles, so looks never use them. */
const cleanSlot = t => { const s = t.toUpperCase().normalize('NFD').replace(/[^A-Z0-9]/g, '').slice(0, 8); return /^P\d\d$/.test(s) ? 'LOOK' + s.slice(1) : s }
/** What to do with one look on a card. card: {'NAME.ALT': {sum}}, made: checksums of the current look (bare: its table without a live view), sent: what this library wrote under that name. raw: the camera also reads finished RAW tables, .ALR. */
function plan(slot, id, made, card, sent, raw = false) {
  const alt = card[slot + '.ALT']?.sum, ald = card[slot + '.ALD']?.sum, mine = sent && sent.id === id ? sent.sums : []
  if (alt === made.alt && (ald || '') === (made.ald || '')) return !raw || made.alr && card[slot + '.ALR']?.sum === made.alr ? 'same' : 'copy'
  return [alt, ald].every(x => !x || mine.includes(x) || x === made.alt || x === made.ald || x === made.bare) ? 'copy' : 'ask'
}
/** The look's name on the card: its own if it has one, otherwise made from its name and different from all others. */
function slots(looks) {
  const used = new Set(looks.map(l => l.slot).filter(Boolean)), out = new Map()
  for (const l of looks) {
    let s = l.slot
    if (!s) { const stem = cleanSlot(l.name) || 'LOOK'; s = stem; for (let i = 2; used.has(s); i++) s = stem.slice(0, 8 - String(i).length) + i; used.add(s) }
    out.set(l.id, s)
  }
  return out
}
/** The name itself if no other look has it, otherwise the same with a number. */
function freeName(name, names) {
  const has = n => names.some(x => x.toLowerCase() === n.toLowerCase())
  let n = short(name.trim(), 31); for (let i = 2; has(n); i++) n = `${short(name.trim(), 27)} ${i}`
  return n
}
function copyName(name, names) {
  const stem = short(name.replace(/ copy( \d+)?$/, ''), 23)
  let n = `${stem} copy`; for (let i = 2; names.includes(n); i++) n = `${stem} copy ${i}`
  return n
}
return { cleanFilm, filmIn, create, write, read, open, adapt, pair, newId, cleanSlot, plan, slots, copyName, freeName, SOURCES, creditOf, cubeLines, baseIn, packFit, packLut, unpackLut }
})()
if (typeof module !== 'undefined') module.exports = Looks
