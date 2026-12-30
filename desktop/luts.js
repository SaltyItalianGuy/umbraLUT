'use strict'
// Umbra Studio. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
/* Reads looks made by other programs and turns them into a LUT for normal photos (display sRGB in and out). No page access.
   Files are recognised by what is in them, not by their ending. README.md lists the formats and how exact each one is. */
const Luts = (() => {
const E = typeof Engine !== 'undefined' ? Engine : require('./engine.js'), { clamp, toLinear, toDisplay } = E
const fail = t => { throw Error(t) }, BROKEN = 'This file is incomplete or damaged.'
const numbers = t => { const o = [], r = /[-+]?(?:\d+\.?\d*|\.\d+)(?:e[-+]?\d+)?|[-+]?(?:nan|inf)\w*/gi; let m; while ((m = r.exec(t))) { const v = +m[0]; o.push(Number.isFinite(v) ? v : 0) } return o }
const unescape = t => t.replace(/&#x([\da-f]+);|&#(\d+);|&(amp|lt|gt|quot|apos);/gi, (_, h, d, n) => h ? String.fromCodePoint(parseInt(h, 16)) : d ? String.fromCodePoint(+d) : { amp: '&', lt: '<', gt: '>', quot: '"', apos: "'" }[n.toLowerCase()])

// ---- Tables ----
/** Values of a 3D table as a LUT with red fastest. blueFirst: the file counts blue fastest. */
function cube(v, n, scale, blueFirst) {
  if (!(n >= 2 && n <= 256) || v.length !== 3 * n ** 3) fail(BROKEN)
  const data = new Float32Array(v.length)
  for (let c = 0, p = 0; c < n; c++) for (let g = 0; g < n; g++) for (let a = 0; a < n; a++, p += 3) { const q = blueFirst ? 3 * (c + n * (g + n * a)) : p; data[q] = v[p] / scale; data[q + 1] = v[p + 1] / scale; data[q + 2] = v[p + 2] / scale }
  return { n, data }
}
const side = count => { const n = Math.round(Math.cbrt(count / 3)); return 3 * n ** 3 === count && n > 1 ? n : 0 }
/** How well a table follows its own input: each channel by itself, and brightness. A table read in the wrong order does badly. */
function follows(lut) {
  const n = lut.n, d = lut.data, s = [0, 1, 2, 3].map(() => [0, 0, 0, 0, 0]), N = n ** 3
  for (let b = 0, p = 0; b < n; b++) for (let g = 0; g < n; g++) for (let r = 0; r < n; r++, p += 3) [[r, d[p]], [g, d[p + 1]], [b, d[p + 2]], [.3 * r + .59 * g + .11 * b, .3 * d[p] + .59 * d[p + 1] + .11 * d[p + 2]]].forEach(([x, y], k) => { const o = s[k]; o[0] += x; o[1] += y; o[2] += x * x; o[3] += y * y; o[4] += x * y })
  const [r, g, b, light] = s.map(([x, y, xx, yy, xy]) => { const a = (N * xx - x * x) * (N * yy - y * y); return a > 1e-12 ? (N * xy - x * y) / Math.sqrt(a) : 0 })
  return { colour: r + g + b, light }
}
const swapped = l => cube(l.data, l.n, 1, true)
/** For formats that do not say which colour counts first: the usual order, unless the other one clearly fits better. */
function ordered(l) { const o = swapped(l); return follows(o).colour > follows(l).colour + .5 ? o : l }
const top = v => { let m = 0; for (const x of v) if (x > m) m = x; return m }
/** The value that means white, for files that do not say. */
const white = v => { const m = top(v); return m <= 2 || !v.every(Number.isInteger) ? 1 : [255, 1023, 4095, 16383, 65535].find(x => m <= x + 1) || m }
const rises = p => p.every((x, i) => !i || x > p[i - 1])
/** Finishes a chain of steps, each from one colour to the next: plain data as in engine.js, or a function. A plain table up to 65
    steps stays as it is. Otherwise the LUT gets a copy at up to 65 steps, and keeps its untouched steps when they are all plain data. */
function finish(steps) {
  if (!steps.length) fail(BROKEN)
  if (steps.length === 1 && steps[0].n && steps[0].n <= 65) return { n: steps[0].n, data: steps[0].data.map(x => clamp(x || 0)) }
  const run = steps.map(s => typeof s === 'function' ? s : E.stepOf(s)), n = Math.min(65, Math.max(33, ...steps.map(s => s.n || 0)))
  const lut = E.makeLut(n, c => { for (const f of run) c = f(c); return c.map(x => clamp(x || 0)) })
  if (steps.every(s => typeof s !== 'function')) lut.chain = steps
  return lut
}
const curves = lists => ({ kind: 'curves', lists: lists.map(l => Float32Array.from(l)) }), uneven = lists => ({ kind: 'places', lists: lists.map(l => Float32Array.from(l)) })
/** Turns the range lo to hi of each channel into 0 to 1. */
const range = (lo, hi, by = 1) => ({ kind: 'scale', by: lo.map((x, i) => by / (hi[i] - x)), add: lo.map((x, i) => -x / (hi[i] - x)) })

// ---- Text formats ----
function readCube(t) {
  const rows = [], one = { lo: [0, 0, 0], hi: [1, 1, 1] }, three = { lo: [0, 0, 0], hi: [1, 1, 1] }; let n1 = 0, n3 = 0
  for (const line of t.split(/\r\n|\r|\n/)) {
    const s = line.split('#')[0].trim(); if (!s || /^"/.test(s)) continue
    if (/^[-+.\d][-+.\d\se,]*$/i.test(s)) { const v = numbers(s); if (v.length !== 3) fail(BROKEN); rows.push(v); continue }
    const k = s.split(/[\s=]+/)[0].toUpperCase(), v = numbers(s.slice(k.length)), all = x => x.length === 1 ? [x[0], x[0], x[0]] : x.slice(0, 3)
    if (k === 'LUT_3D_SIZE' || k === '3DLUTSIZE') n3 = v[0]; else if (k === 'LUT_1D_SIZE') n1 = v[0]
    else if (k === 'DOMAIN_MIN' && v.length) one.lo = three.lo = all(v); else if (k === 'DOMAIN_MAX' && v.length) one.hi = three.hi = all(v)
    else if (/^LUT_[13]D_INPUT_RANGE$/.test(k) && v.length === 2) { const d = k[4] === '1' ? one : three; d.lo = all([v[0]]); d.hi = all([v[1]]) }
  }
  if (!(n1 || n3) || n1 && !(n1 >= 2 && n1 <= 65536) || rows.length !== (n1 || 0) + (n3 || 0) ** 3) fail(BROKEN)
  const steps = [], scale = white(rows.flat()), domain = d => { if (d.lo.some((x, i) => !(x < d.hi[i]))) fail(BROKEN); if (d.lo.some(x => x) || d.hi.some(x => x !== 1)) { const by = d.hi.some(x => x > 64) ? white(d.hi) : 1; steps.push(range(d.lo, d.hi, by)) } }
  if (n1) { domain(one); const lists = [0, 1, 2].map(k => rows.slice(0, n1).map(r => r[k] / scale)); steps.push(curves(lists)) }
  if (n3) { if (!n1 || three.lo !== one.lo) domain(three); steps.push(cube(rows.slice(n1 || 0).flat(), n3, scale)) }
  return finish(steps)
}
/** Rows of numbers: .3dl, .dat and others without a proper heading. */
function readRows(t) {
  const rows = t.split(/\r\n|\r|\n/).map(l => l.split('#')[0].trim()).filter(l => /^[-+.\d][-+.\d\se,]*$/i.test(l)).map(numbers), v = rows.filter(r => r.length === 3).flat(), n = side(v.length); if (!n) return null
  const mesh = /^\s*mesh\s+(\d+)\s+(\d+)/im.exec(t), whole = v.every(Number.isInteger) && top(v) > 2, scale = mesh ? 2 ** +mesh[2] - 1 : whole ? white(v) : 1
  const lut = ordered(cube(v, n, scale, whole)), places = rows.find(r => r.length === n && n !== 3), steps = []
  if (places && rises(places)) { const last = places[n - 1], p = places.map(x => x / last); if (p.some((x, i) => Math.abs(x - i / (n - 1)) > .003)) steps.push(uneven([p, p, p])) }
  return finish([...steps, lut])
}
function readCsp(t) {
  const l = t.replace(/BEGIN METADATA[^]*?END METADATA/i, '').split(/\r\n|\r|\n/).map(x => x.trim()).filter(Boolean), three = /3D/i.test(l[1]); let i = 2
  const pre = [0, 1, 2].map(() => { const n = +l[i], x = numbers(l[i + 1] || ''), y = numbers(l[i + 2] || ''); i += 3; if (!(n >= 2) || x.length !== n || y.length !== n || !rises(x)) fail(BROKEN); return { x, y } })
  const steps = pre.some(({ x, y }) => x.length > 2 || x[0] !== y[0] || x[1] !== y[1] || x[0] || x[1] !== 1) ? [uneven(pre.map(p => p.x)), curves(pre.map(p => p.y))] : [], size = numbers(l[i++] || ''), v = numbers(l.slice(i).join(' '))
  if (three) { if (size.length !== 3 || size[0] !== size[1] || size[0] !== size[2]) fail('Its table is not a cube, which Umbra Studio cannot read.'); steps.push(cube(v, size[0], 1)) }
  else { if (v.length !== 3 * size[0]) fail(BROKEN); const lists = [0, 1, 2].map(k => v.filter((_, j) => j % 3 === k)); steps.push(curves(lists)) }
  return finish(steps)
}
function readSpi1d(t) {
  const [lo, hi] = numbers(/From\s+(.+)/i.exec(t)?.[1] || '0 1'), parts = +(/Components\s+(\d)/i.exec(t)?.[1] || 1), v = numbers(/\{([^}]*)/.exec(t)?.[1] || ''), n = +(/Length\s+(\d+)/i.exec(t)?.[1] || 0)
  if (n < 2 || v.length !== n * parts || !(lo < hi)) fail(BROKEN)
  const lists = [0, 1, 2].map(k => v.filter((_, j) => j % parts === Math.min(k, parts - 1)))
  return finish([range([lo, lo, lo], [hi, hi, hi]), curves(lists)])
}
function readSpi3d(t) {
  const l = t.split(/\r\n|\r|\n/).slice(1).map(numbers).filter(r => r.length), size = l.find((r, i) => i && r.length === 3), n = size?.[0], data = new Float32Array(3 * (n || 0) ** 3), rows = l.filter(r => r.length === 6)
  if (!(n >= 2 && n <= 129) || size.some(x => x !== n) || rows.length !== n ** 3) fail(BROKEN)
  for (const [r, g, b, ...c] of rows) data.set(c, 3 * (r + n * (g + n * b)))
  return finish([{ n, data }])
}
function readTruelight(t) {
  const n = +/#\s*width\s+(\d+)/i.exec(t)?.[1], first = /#\s*InputLUT([^#]*)/i.exec(t), body = numbers(/#\s*Cube\s*\n([^#]*)/i.exec(t)?.[1] || ''), steps = []
  if (first) { const v = numbers(first[1]), lists = [0, 1, 2].map(k => v.filter((_, i) => i % 3 === k).map(x => x / (n - 1))); if (v.length >= 6) steps.push(curves(lists)) }
  return finish([...steps, cube(body, n, 1)])
}
function readPandora(t) {
  const l = t.split(/\r\n|\r|\n/).map(x => x.split('#')[0].trim()), out = +/^\s*out\s+(\d+)/im.exec(t)?.[1], v = l.filter(x => /^\d/.test(x)).map(numbers).filter(r => r.length === 4), n = side(3 * v.length)
  if (!n) fail(BROKEN)
  v.sort((a, b) => a[0] - b[0]); return finish([ordered(cube(v.flatMap(r => r.slice(1)), n, out ? out - 1 : white(v.flatMap(r => r.slice(1))), true))])
}
function readIridas(t) {
  const n = +/<size>\s*"?(\d+)/i.exec(t)?.[1], hex = (/<data>\s*"?([^<"]*)/i.exec(t)?.[1] || '').replace(/\s+/g, '')
  if (!n || hex.length !== 24 * n ** 3) fail(n ? BROKEN : 'It holds only slider settings, no LUT.')
  const b = Uint8Array.from(hex.match(/../g), x => parseInt(x, 16)), d = new DataView(b.buffer); return finish([cube(Float32Array.from({ length: b.length / 4 }, (_, i) => d.getFloat32(4 * i, true)), n, 1)])
}
function cdl(t) {
  const get = (k, d) => { const m = new RegExp(`<(?:\\w+:)?${k}\\s*>([^<]*)`, 'i').exec(t), v = m ? numbers(m[1]) : []; return v.length === 3 ? v : v.length === 1 ? [v[0], v[0], v[0]] : d }
  const slope = get('Slope', [1, 1, 1]), offset = get('Offset', [0, 0, 0]), power = get('Power', [1, 1, 1]), sat = get('Saturation', [1])[0]
  return { kind: 'cdl', slope, offset, power, sat }
}
const DEPTH = { '8i': 255, '10i': 1023, '12i': 4095, '16i': 65535, '16f': 1, '32f': 1 }
/** The Common LUT Format, and Autodesk's older form of it. */
function readClf(t) {
  if (!/<\/ProcessList>/i.test(t)) fail(BROKEN)
  const steps = []
  for (const [, kind, facts, body] of t.replace(/<!--[^]*?-->/g, '').matchAll(/<(Matrix|Range|LUT1D|LUT3D|ASC_CDL|Log|Exponent|Gamma|ExposureContrast|FixedFunction|InverseLUT\dD)\b([^>]*)>([^]*?)<\/\1>/g)) {
    const depth = k => DEPTH[new RegExp(k + 'BitDepth="([^"]+)"').exec(facts)?.[1]] || 1, from = depth('in'), to = depth('out'), array = /<Array([^>]*)>([^<]*)/.exec(body), dim = numbers(/dim="([^"]*)"/.exec(array?.[1] || '')?.[1] || ''), v = numbers(array?.[2] || ''), tag = k => { const m = new RegExp(`<${k}>([^<]*)`).exec(body); return m ? numbers(m[1])[0] : null }
    if (/halfDomain|rawHalfs/.test(facts)) fail('It uses a table for film scans that Umbra Studio cannot read.')
    if (kind === 'LUT3D') steps.push(cube(v, dim[0], to, true))
    else if (kind === 'LUT1D') { const n = dim[0], w = v.length / n; if (!(n >= 2) || w !== 1 && w !== 3) fail(BROKEN); const lists = [0, 1, 2].map(k => v.filter((_, j) => j % w === k % w).map(x => x / to)); steps.push(curves(lists)) }
    else if (kind === 'Matrix') { const w = v.length / 3; if (w !== 3 && w !== 4) fail(BROKEN); steps.push({ kind: 'matrix', m: [0, 1, 2].flatMap(r => [v[w * r] * from / to, v[w * r + 1] * from / to, v[w * r + 2] * from / to, w === 4 ? v[w * r + 3] / to : 0]) }) }
    else if (kind === 'Range') { const a = tag('minInValue'), b = tag('maxInValue'), A = tag('minOutValue'), B = tag('maxOutValue'); const k = a !== null && b !== null, by = k ? from / (b - a) * (B - A) / to : 1, add = k ? A / to - a / (b - a) * (B - A) / to : 0, free = /noClamp/.test(facts); steps.push({ kind: 'scale', by: [by, by, by], add: [add, add, add], low: free || A === null ? null : A / to, high: free || B === null ? null : B / to }) }
    else if (kind === 'ASC_CDL') steps.push(cdl(body))
    else fail(`It has a step of the kind ${kind}, which Umbra Studio cannot read.`)
  }
  return finish(steps)
}

// ---- Colour spaces ----
const D65 = [.3127, .329], D50 = [.3457, .3585]
const SPACES = {
  srgb: [[.64, .33], [.3, .6], [.15, .06], D65], adobe: [[.64, .33], [.21, .71], [.15, .06], D65], prophoto: [[.7347, .2653], [.1596, .8404], [.0366, .0001], D50], p3: [[.68, .32], [.265, .69], [.15, .06], D65], rec2020: [[.708, .292], [.17, .797], [.131, .046], D65],
  sgamut3cine: [[.766, .275], [.225, .8], [.089, -.087], D65], sgamut: [[.73, .28], [.14, .855], [.1, -.05], D65], arri: [[.684, .313], [.221, .848], [.0861, -.102], D65], vgamut: [[.73, .28], [.165, .84], [.1, -.03], D65], cinema: [[.74, .27], [.17, 1.14], [.08, -.1], D65], dgamut: [[.71, .31], [.21, .88], [.09, -.08], D65]
}
const mul = (A, B) => A.map(r => B[0].map((_, j) => r.reduce((s, x, k) => s + x * B[k][j], 0))), turn = (M, c) => [0, 1, 2].map(i => M[i][0] * c[0] + M[i][1] * c[1] + M[i][2] * c[2])
function inverse(m) { const [[a, b, c], [d, e, f], [g, h, i]] = m, A = e * i - f * h, B = f * g - d * i, C = d * h - e * g, k = 1 / (a * A + b * B + c * C); return [[A * k, (c * h - b * i) * k, (b * f - c * e) * k], [B * k, (a * i - c * g) * k, (c * d - a * f) * k], [C * k, (b * g - a * h) * k, (a * e - b * d) * k]] }
const xyz = ([x, y]) => [x / y, 1, (1 - x - y) / y], BRADFORD = [[.8951, .2664, -.1614], [-.7502, 1.7135, .0367], [.0389, -.0685, 1.0296]]
/** Linear colours of a space to XYZ seen under D65. */
function toXyz(name) {
  const [r, g, b, w] = SPACES[name], P = [0, 1, 2].map(i => [r, g, b].map(p => xyz(p)[i])), s = turn(inverse(P), xyz(w)), M = P.map(row => row.map((x, j) => x * s[j]))
  const from = turn(BRADFORD, xyz(w)), to = turn(BRADFORD, xyz(D65)), k = [0, 1, 2].map(i => [0, 1, 2].map(j => i === j ? to[i] / from[i] : 0))
  return mul(mul(mul(inverse(BRADFORD), k), BRADFORD), M)
}
const between2 = (a, b) => mul(inverse(toXyz(b)), toXyz(a))

// ---- Log footage ----
/* What cameras record as flat video. curve: scene brightness (.18 is middle grey) to the recorded value. */
const LOGS = {
  'S-Log3': { is: /s[-_ ]?log ?3/i, space: 'sgamut3cine', curve: E.LOGCURVES['S-Log3'] },
  'S-Log2': { is: /s[-_ ]?log ?2/i, space: 'sgamut', curve: E.LOGCURVES['S-Log2'] },
  'LogC': { is: /log[-_ ]?c|arri|alexa/i, space: 'arri', curve: E.LOGCURVES['LogC'] },
  'V-Log': { is: /v[-_ ]?log/i, space: 'vgamut', curve: E.LOGCURVES['V-Log'] },
  'C-Log3': { is: /c[-_ ]?log|canon ?log/i, space: 'cinema', curve: E.LOGCURVES['C-Log3'] },
  'F-Log': { is: /f[-_ ]?log/i, space: 'rec2020', curve: E.LOGCURVES['F-Log'] },
  'N-Log': { is: /n[-_ ]?log/i, space: 'rec2020', curve: E.LOGCURVES['N-Log'] },
  'D-Log': { is: /d[-_ ]?log/i, space: 'dgamut', curve: E.LOGCURVES['D-Log'] }
}
/** The kind of flat footage a LUT was made for, or ''. Such a LUT crushes everything below a dark grey and is nearly white long before white. words: its name and notes. */
function logOf(lut, words) {
  const y = x => { const c = E.sample(lut, [x, x, x]); return .2126 * c[0] + .7152 * c[1] + .0722 * c[2] }, named = Object.keys(LOGS).find(k => new RegExp(`(?<![a-z])(?:${LOGS[k].is.source})`, 'i').test(words))
  const dark = y(.1) - y(0), light = y(.62)
  if (named || /(?<![a-z])log(?![a-z])/i.test(words)) return dark < .06 && light > .7 && y(.62) - y(.3) > .4 ? named || 'S-Log3' : ''
  return dark < .012 && light > .8 && y(.62) - y(.3) > .55 ? 'S-Log3' : ''
}
/** The LUT for normal photos: each photo colour is first turned into what that flat footage would have recorded. */
function adapt(lut, kind) {
  const { space, curve } = LOGS[kind], M = between2('srgb', space)
  return { ...E.makeLut(Math.max(33, Math.min(65, lut.n)), c => E.sample(lut, turn(M, c.map(toLinear)).map(x => clamp(curve(Math.max(0, x))))).map(clamp)),
    chain: [{ kind: 'linear' }, { kind: 'matrix', m: M.flatMap(r => [...r, 0]) }, { kind: 'log', name: kind }, ...(lut.chain || [{ n: lut.n, data: lut.data }])] }
}

// ---- Unpacking (zlib and TIFF), small and without the browser so that everything here also runs in the tests ----
function inflate(b, at = 0, most = 128 << 20) {
  let out = new Uint8Array(1 << 16), n = 0, bits = 0, held = 0, p = at + 2
  const room = k => { if (n + k > most) fail(BROKEN); if (n + k > out.length) { const o = new Uint8Array(Math.max(2 * out.length, n + k)); o.set(out); out = o } }
  const take = k => { while (bits < k) { if (p >= b.length) fail(BROKEN); held |= b[p++] << bits; bits += 8 } const v = held & (1 << k) - 1; held >>>= k; bits -= k; return v }
  const tree = sizes => { const count = new Uint16Array(16), next = new Uint16Array(16), list = new Uint16Array(sizes.length); for (const s of sizes) count[s]++; count[0] = 0; for (let i = 1; i < 16; i++) next[i] = next[i - 1] + count[i - 1]; sizes.forEach((s, i) => { if (s) list[next[s]++] = i }); return { count, list } }
  const code = t => { let c = 0, first = 0, i = 0; for (let l = 1; l < 16; l++) { c |= take(1); const k = t.count[l]; if (c - first < k) return t.list[i + c - first]; i += k; first = first + k << 1; c <<= 1 } fail(BROKEN) }
  const steps = (start, by) => { const o = []; let v = start; for (const [k, m] of by) for (let i = 0; i < m; i++) { o.push([v, k]); v += 1 << k } return o }
  const LENGTHS = steps(3, [[0, 8], [1, 4], [2, 4], [3, 4], [4, 4], [5, 4]]); LENGTHS[28] = [258, 0]
  const FAR = steps(1, [[0, 4], ...Array.from({ length: 13 }, (_, i) => [i + 1, 2])])
  for (let last = 0; !last;) {
    last = take(1); const type = take(2)
    if (type === 0) { bits = held = 0; const k = b[p] | b[p + 1] << 8; p += 4; if (p + k > b.length) fail(BROKEN); room(k); out.set(b.subarray(p, p + k), n); n += k; p += k; continue }
    let a, d
    if (type === 1) { a = tree(Array.from({ length: 288 }, (_, i) => i < 144 ? 8 : i < 256 ? 9 : i < 280 ? 7 : 8)); d = tree(Array(30).fill(5)) }
    else if (type === 2) {
      const h = take(5) + 257, f = take(5) + 1, c = take(4) + 4, small = Array(19).fill(0); for (let i = 0; i < c; i++) small[[16, 17, 18, 0, 8, 7, 9, 6, 10, 5, 11, 4, 12, 3, 13, 2, 14, 1, 15][i]] = take(3)
      const t = tree(small), s = []; while (s.length < h + f) { const v = code(t); if (v < 16) s.push(v); else { const x = v === 16 ? s.at(-1) ?? 0 : 0; for (let k = v === 16 ? 3 + take(2) : v === 17 ? 3 + take(3) : 11 + take(7); k--;) s.push(x) } }
      a = tree(s.slice(0, h)); d = tree(s.slice(h, h + f))
    } else fail(BROKEN)
    for (;;) {
      const v = code(a); if (v === 256) break
      if (v < 256) { room(1); out[n++] = v; continue }
      const [len, x] = LENGTHS[v - 257] || fail(BROKEN), k = len + take(x), [far, z] = FAR[code(d)] || fail(BROKEN), back = far + take(z); if (back > n) fail(BROKEN)
      room(k); for (let i = 0; i < k; i++, n++) out[n] = out[n - back]
    }
  }
  return out.subarray(0, n)
}
function unlzw(b) {
  const out = []; let bits = 0, held = 0, p = 0, size = 9, table = [], old = null
  const reset = () => { table = Array.from({ length: 258 }, (_, i) => i < 256 ? [i] : []); size = 9; old = null }; reset()
  for (;;) {
    while (bits < size) { if (p >= b.length) return Uint8Array.from(out); held = held << 8 | b[p++]; bits += 8 }
    const c = held >> bits - size & (1 << size) - 1; bits -= size; held &= (1 << bits) - 1
    if (c === 257) return Uint8Array.from(out)
    if (c === 256) { reset(); continue }
    const s = c < table.length ? table[c] : old ? [...old, old[0]] : fail(BROKEN); for (const x of s) out.push(x)
    if (old) table.push([...old, s[0]]); old = s; size = table.length >= 2047 ? 12 : table.length >= 1023 ? 11 : table.length >= 511 ? 10 : 9
  }
}
/** The entries of a TIFF-like file: number to list of values. Text comes as one string. */
function tags(b) {
  const d = new DataView(b.buffer, b.byteOffset, b.length), le = b[0] === 73, out = new Map(), SIZE = [0, 1, 1, 2, 4, 8, 1, 1, 2, 4, 8, 4, 8], start = d.getUint32(4, le), n = d.getUint16(start, le)
  for (let i = 0; i < n; i++) {
    const e = start + 2 + 12 * i, type = d.getUint16(e + 2, le), count = d.getUint32(e + 4, le), size = SIZE[type] || 1, p = size * count > 4 ? d.getUint32(e + 8, le) : e + 8
    if (p + size * count > b.length) fail(BROKEN)
    const one = q => type === 3 ? d.getUint16(q, le) : type === 4 ? d.getUint32(q, le) : type === 11 ? d.getFloat32(q, le) : type === 12 ? d.getFloat64(q, le) : type === 5 ? d.getUint32(q, le) / d.getUint32(q + 4, le) : type === 9 ? d.getInt32(q, le) : type === 10 ? d.getInt32(q, le) / d.getInt32(q + 4, le) : b[q]
    out.set(d.getUint16(e, le), type === 2 ? new TextDecoder().decode(b.subarray(p, p + count)).replace(/\0+$/, '') : size * count > 4e6 ? [] : Array.from({ length: count }, (_, k) => one(p + size * k)))
  }
  return out
}
/** A picture as {width, height, data}, RGB from 0 to 1. */
function readTiff(b) {
  const t = tags(b), le = b[0] === 73, get = (k, d) => t.get(k)?.[0] ?? d, w = get(256), h = get(257), deep = get(258, 1) / 8, parts = get(277, 1), way = get(259, 1), per = get(278, h), data = new Float32Array(3 * w * h)
  if (!t.has(273) || get(284, 1) !== 1 || parts < 3 || deep !== 1 && deep !== 2 || get(339, 1) !== 1 || ![1, 5, 8, 32946].includes(way) || w * h > 4e7) fail('This kind of TIFF cannot be read. Save it as PNG and import that.')
  t.get(273).forEach((from, s) => {
    const raw = b.subarray(from, from + t.get(279)[s]), v = way === 1 ? raw : way === 5 ? unlzw(raw) : inflate(raw), rows = Math.min(per, h - s * per), line = w * parts
    if (v.length < line * rows * deep) fail(BROKEN)
    for (let y = 0; y < rows; y++) { const row = Array.from({ length: line }, (_, i) => { const q = (y * line + i) * deep; return deep === 1 ? v[q] : le ? v[q] | v[q + 1] << 8 : v[q] << 8 | v[q + 1] }), most = deep === 1 ? 255 : 65535; if (get(317, 1) === 2) for (let i = parts; i < line; i++) row[i] = row[i] + row[i - parts] & most; for (let x = 0; x < w; x++) for (let k = 0; k < 3; k++) data[3 * ((s * per + y) * w + x) + k] = row[x * parts + k] / most }
  })
  return { width: w, height: h, data }
}
/** A LUT drawn as a picture: Hald CLUT, a strip, or a square of tiles. Returns null for any other picture. rgb: values from 0 to 1. */
function picture({ width: w, height: h, data: rgb }) {
  const ways = [], L = Math.round(Math.cbrt(w)), n = Math.round(Math.cbrt(w * h)), k = Math.round(Math.sqrt(n))
  if (w === h && L ** 3 === w && L > 1) ways.push([L * L, (r, g, b) => r + L * L * (g + L * L * b)])
  if (n ** 3 === w * h && n > 1) {
    if (w === n * n && h === n) for (const f of [0, 1]) ways.push([n, (r, g, b) => (f ? n - 1 - g : g) * w + b * n + r])
    if (h === n * n && w === n) ways.push([n, (r, g, b) => (b * n + g) * w + r])
    if (w === h && k * k === n) for (const f of [0, 1]) ways.push([n, (r, g, b) => ((f ? k - 1 - (b / k | 0) : b / k | 0) * n + (f ? n - 1 - g : g)) * w + b % k * n + r])
  }
  let best = null
  for (const [n, where] of ways) for (const swap of [false, true]) {
    const data = new Float32Array(3 * n ** 3); for (let b = 0, p = 0; b < n; b++) for (let g = 0; g < n; g++) for (let r = 0; r < n; r++, p += 3) { const q = 3 * (swap ? where(b, g, r) : where(r, g, b)); data[p] = rgb[q]; data[p + 1] = rgb[q + 1]; data[p + 2] = rgb[q + 2] }
    const lut = { n, data }, f = follows(lut), score = f.colour + f.light - (swap ? .3 : 0); if (f.light > .75 && (!best || score > best.score)) best = { score, lut }
  }
  return best && finish([best.lut])
}

// ---- Adobe: creative profiles, camera profiles and presets ----
const ALPHABET = '0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ.-:+=^!/*?`\'|()[]{}@%$#', DIGIT = new Map([...ALPHABET].map((c, i) => [c, i]))
/** Adobe's text form of a table: base 85 with the lowest digit first, then a length and zlib. */
function bigTable(text) {
  const d = []; for (const c of text) if (DIGIT.has(c)) d.push(DIGIT.get(c))
  const b = new Uint8Array(Math.floor(d.length / 5) * 4 + Math.max(0, d.length % 5 - 1)); let p = 0
  for (let i = 0; i < d.length; i += 5) { let v = 0; for (let k = 4; k >= 0; k--) v = v * 85 + (d[i + k] || 0); for (let k = 0; k < 4 && p < b.length; k++) { b[p++] = v % 256; v = Math.floor(v / 256) } }
  if (b.length < 12) fail(BROKEN)
  const out = inflate(b, 4); if (out.length !== new DataView(b.buffer).getUint32(0, true)) fail(BROKEN)
  return new DataView(out.buffer, out.byteOffset, out.length)
}
const PRIMARIES = ['srgb', 'adobe', 'prophoto', 'p3', 'rec2020'], power = p => [x => Math.sign(x) * Math.abs(x) ** (1 / p), x => Math.sign(x) * Math.abs(x) ** p]
const GAMMAS = [[x => x, x => x], [x => x < 0 ? 12.92 * x : toDisplay(x), x => x < 0 ? x / 12.92 : toLinear(x)], power(1.8), power(2.2), [x => x < .018053968510807 ? 4.5 * x : 1.09929682680944 * x ** .45 - .09929682680944, x => x < .081242858298635 ? x / 4.5 : ((x + .09929682680944) / 1.09929682680944) ** (1 / .45)]]
/** A colour table of a creative profile, as a step from display colour to display colour. */
function rgbTable(d, amount) {
  const u = i => d.getUint32(4 * i, true), dims = u(2), n = u(3), count = 3 * (dims === 3 ? n ** 3 : n), end = 16 + 2 * count
  if (u(0) !== 1 || dims !== 1 && dims !== 3 || !(n >= 2) || n > (dims === 3 ? 65 : 4096) || d.byteLength < end + 12) fail(BROKEN)
  const zero = i => Math.floor((i * 65535 + (n - 1 >> 1)) / (n - 1)), v = new Float64Array(count), space = PRIMARIES[d.getUint32(end, true)], gamma = GAMMAS[d.getUint32(end + 4, true)], wide = d.getUint32(end + 8, true) === 1
  if (!space || !gamma) fail(BROKEN)
  for (let i = 0; i < count; i++) { const k = i / 3 | 0, place = dims === 1 ? k : [k / n / n | 0, (k / n | 0) % n, k % n][i % 3]; v[i] = (d.getUint16(16 + 2 * i, true) + zero(place) & 65535) / 65535 } // kept as differences from no change
  const table = dims === 3 ? cube(v, n, 1, true) : null, lists = !table && [0, 1, 2].map(k => Array.from({ length: n }, (_, i) => v[3 * i + k])), into = between2('srgb', space), back = between2(space, 'srgb')
  return c => {
    const e = turn(into, c.map(toLinear)).map(gamma[0]), inside = e.map(clamp), o = table ? E.sample(table, inside) : inside.map((x, k) => at(lists[k], x))
    return turn(back, e.map((x, i) => gamma[1]((wide ? x : inside[i]) + amount * (o[i] - inside[i])))).map(x => toDisplay(clamp(x)))
  }
}
const toHsv = ([r, g, b]) => { const v = Math.max(r, g, b), d = v - Math.min(r, g, b); return [d ? (v === r ? (g - b) / d + 6 : v === g ? (b - r) / d + 2 : (r - g) / d + 4) % 6 : 0, v ? d / v : 0, v] }
const fromHsv = ([h, s, v]) => { h = (h % 6 + 6) % 6; const i = Math.floor(h), f = h - i, p = v * (1 - s), q = v * (1 - s * f), t = v * (1 - s * (1 - f)); return [[v, t, p], [q, v, p], [p, v, t], [p, q, v], [t, p, v], [v, p, q]][i] }
/** Adobe's table over hue, saturation and brightness, for linear ProPhoto colours. */
function hsvTable(hues, sats, vals, v, coded, amount = 1) {
  if (!(hues >= 1 && sats >= 2 && vals >= 1) || v.length < 3 * hues * sats * vals) fail(BROKEN)
  return c => {
    const [h, s, V] = toHsv(c.map(x => Math.max(0, x))), y = coded ? toDisplay(clamp(V)) : V, a = h / 6 * hues, b = clamp(s) * (sats - 1), e = clamp(y) * (vals - 1), i = Math.floor(a), j = Math.min(sats - 2, Math.floor(b)), k = Math.min(Math.max(0, vals - 2), Math.floor(e)), m = [0, 0, 0]
    for (const [I, x] of [[i % hues, 1 - a + i], [(i + 1) % hues, a - i]]) for (const [J, z] of [[j, 1 - b + j], [j + 1, b - j]]) for (const [K, t] of vals > 1 ? [[k, 1 - e + k], [k + 1, e - k]] : [[0, 1]]) for (let q = 0; q < 3; q++) m[q] += x * z * t * v[3 * ((K * hues + I) * sats + J) + q]
    const light = Math.max(0, y * (1 + amount * (m[2] - 1)))
    return fromHsv([h + amount * m[0] / 60, clamp(s * (1 + amount * (m[1] - 1))), coded ? toLinear(clamp(light)) : light])
  }
}
/** A smooth rising curve through points [x, y]. */
function through(points) {
  const p = points.filter((q, i) => !i || q[0] > points[i - 1][0]), n = p.length; if (n < 2) return x => x
  const s = p.slice(1).map((q, i) => (q[1] - p[i][1]) / (q[0] - p[i][0])), m = p.map((_, i) => !i ? s[0] : i === n - 1 ? s[n - 2] : s[i - 1] * s[i] <= 0 ? 0 : 2 / (1 / s[i - 1] + 1 / s[i]))
  return x => {
    if (x <= p[0][0]) return p[0][1]; if (x >= p[n - 1][0]) return p[n - 1][1]
    let i = 1; while (x > p[i][0]) i++; const w = p[i][0] - p[i - 1][0], t = (x - p[i - 1][0]) / w, u = 1 - t
    return p[i - 1][1] * (1 + 2 * t) * u * u + m[i - 1] * w * t * u * u + p[i][1] * t * t * (3 - 2 * t) - m[i] * w * t * t * u
  }
}
/** A curve on the strongest and weakest channel, with the middle one in proportion, so hues stay. Adobe does the same. */
const keepHue = f => c => { const hi = Math.max(...c), lo = Math.min(...c), H = f(hi), l = f(lo); return c.map(x => hi - lo < 1e-6 ? H : l + (H - l) * (x - lo) / (hi - lo)) }
// About what a camera does to scene brightness before a photo is saved. A photo goes back through it before tables made for RAW data.
const CAMERA = [[0, 0], [.01, .009], [.03, .038], [.0625, .11], [.125, .26], [.25, .505], [.5, .8], [.75, .93], [1, 1]], develop = through(CAMERA), undevelop = y => { let a = 0, b = 1; for (let i = 0; i < 30; i++) { const m = (a + b) / 2; if (develop(m) < y) a = m; else b = m } return (a + b) / 2 }
/** The steps that a table for RAW data needs around it. curve: the profile's own, or none for the usual one. */
function onRaw(look, curve) {
  const into = between2('srgb', 'prophoto'), back = between2('prophoto', 'srgb'), before = keepHue(undevelop), after = keepHue(curve || develop)
  return c => { let v = before(turn(into, c.map(toLinear)).map(clamp)); if (look) v = look(v); return turn(back, after(v.map(clamp))).map(x => toDisplay(clamp(x))) }
}
function readDcp(b) {
  const c = b.slice(); c[2] = c[0] === 73 ? 42 : 0; c[3] = c[0] === 73 ? 0 : 42 // a TIFF in all but its first bytes
  const t = tags(c), dims = t.get(50981), look = t.get(50982), points = t.get(50940), steps = []
  let curve = null; if (points?.length >= 4) curve = through(Array.from({ length: points.length >> 1 }, (_, i) => [points[2 * i], points[2 * i + 1]]))
  if (dims && look || curve) steps.push(onRaw(dims && look ? hsvTable(...dims, look, t.get(51108)?.[0] === 1) : null, curve))
  if (!steps.length) fail('This camera profile only corrects one camera and holds no look.')
  const camera = String(t.get(50708) || '')
  return { lut: finish(steps), name: String(t.get(50936) || ''), note: `A camera profile${camera ? ' for the ' + camera : ''}, made for RAW files. Only its look and tone were taken over, so expect a rough match.` }
}
const BAND = ['Red', 'Orange', 'Yellow', 'Green', 'Aqua', 'Blue', 'Purple', 'Magenta']
/** Slider settings as steps. get(name) gives a number, 0 if missing; list(name) the points of a curve. */
function sliders(get, has, list) {
  const e = E.neutral(), steps = [], old = !['Exposure2012', 'Contrast2012', 'Highlights2012', 'Shadows2012', 'Blacks2012', 'Whites2012'].some(has), v = (a, b) => old ? b : get(a), limit = (x, m) => Math.max(-m, Math.min(m, x))
  e.exposure = limit(50 * v('Exposure2012', get('Exposure')) + (old && has('Brightness') ? (get('Brightness') - 50) / 2 : 0) + .2 * get('ColorGradeMidtoneLum') + .2 * get('ColorGradeGlobalLum'), 250)
  e.contrast = .8 * v('Contrast2012', has('Contrast') ? get('Contrast') - 25 : 0); e.highlights = limit(v('Highlights2012', -get('HighlightRecovery')) + .5 * get('ColorGradeHighlightLum'), 100); e.shadows = limit(v('Shadows2012', get('FillLight')) + .5 * get('ColorGradeShadowLum'), 100)
  e.warmth = .9 * get('IncrementalTemperature'); e.tint = .8 * get('IncrementalTint'); e.saturation = get('Saturation'); e.vibrance = get('Vibrance')
  const grey = has('ConvertToGrayscale') === 'True' || has('Treatment') === 'Black & White'
  BAND.forEach((n, i) => { if (!grey) { e.hue[i] = get('HueAdjustment' + n); e.sat[i] = get('SaturationAdjustment' + n) } e.lum[i] = 1.5 * get((grey ? 'GrayMixer' : 'LuminanceAdjustment') + n) })
  const hue = h => { const [, a, b] = E.labFromLinear(...fromHsv([h / 60, 1, 1])); return (Math.atan2(b, a) * 180 / Math.PI + 360) % 360 }
  const tone = { ...E.neutral(), shadowHue: hue(get('SplitToningShadowHue')), shadowTone: 1.5 * get('SplitToningShadowSaturation'), lightHue: hue(get('SplitToningHighlightHue')), lightTone: 1.5 * get('SplitToningHighlightSaturation'), balance: -get('SplitToningBalance') }
  const all = [['ColorGradeMidtone', 1], ['ColorGradeGlobal', 1.3]].map(([k, w]) => [hue(get(k + 'Hue')) * Math.PI / 180, .0008 * w * get(k + 'Sat')]).filter(x => x[1])
  // Camera calibration moves red, green and blue themselves. White stays white.
  const cal = ['Red', 'Green', 'Blue'].map(n => [get(n + 'Hue') / 100 * .5, get(n + 'Saturation') / 100])
  if (cal.flat().some(x => x)) {
    const P = cal.map(([h, s], i) => { const c = fromHsv([2 * i + h, 1, 1]), y = (c[0] + c[1] + c[2]) / 3; return c.map(x => y + (x - y) * (1 + .6 * s)) }), sum = [0, 1, 2].map(k => P[0][k] + P[1][k] + P[2][k]), M = [0, 1, 2].map(k => P.map(p => p[k] / sum[k]))
    steps.push(c => turn(M, c.map(toLinear)).map(x => toDisplay(clamp(x))))
  }
  if (!E.isNeutral(e)) steps.push(E.grader(e))
  const whites = v('Whites2012', 0) / 100, blacks = v('Blacks2012', has('Shadows') ? 5 - get('Shadows') : 0) / 100
  if (whites || blacks) steps.push(keepHue(x => clamp(x + .12 * whites * x ** 3 + .1 * blacks * (1 - x) ** 5)))
  const cuts = [0, 1, 2].map(i => (has(['ParametricShadowSplit', 'ParametricMidtoneSplit', 'ParametricHighlightSplit'][i]) ? get(['ParametricShadowSplit', 'ParametricMidtoneSplit', 'ParametricHighlightSplit'][i]) : 25 * (i + 1)) / 100), region = ['ParametricShadows', 'ParametricDarks', 'ParametricLights', 'ParametricHighlights'].map(k => get(k) / 100)
  if (region.some(x => x)) { const edge = [0, ...cuts, 1], f = through([[0, 0], ...region.map((r, i) => { const x = (edge[i] + edge[i + 1]) / 2; return [x, clamp(x + .11 * r)] }), [1, 1]]); steps.push(keepHue(f)) }
  const bend = k => { const p = list(k); return p && p.length > 1 && p.some(([x, y]) => x !== y) ? through(p.map(q => q.map(x => x / 255))) : null }, main = bend('ToneCurvePV2012') || bend('ToneCurve'), each = ['Red', 'Green', 'Blue'].map(n => bend('ToneCurvePV2012' + n) || bend('ToneCurve' + n))
  if (main) steps.push(keepHue(main)); if (each.some(Boolean)) steps.push(c => c.map((x, i) => each[i] ? each[i](x) : x))
  if (grey) steps.push(c => { const L = E.labFromLinear(...c.map(toLinear))[0]; return Array(3).fill(toDisplay(clamp(L ** 3))) })
  if (!E.isNeutral(tone)) steps.push(E.grader(tone))
  if (all.length) steps.push(c => { let [L, a, b] = E.labFromLinear(...c.map(toLinear)); const k = 4 * L * (1 - L); for (const [h, s] of all) { a += s * k * Math.cos(h); b += s * k * Math.sin(h) } return E.linearFromLab(L, a, b).map(x => toDisplay(clamp(x))) })
  return steps
}
/** What slider settings have that a LUT cannot hold, because it changes colours only and never sees the places next to them. */
function missing(get, has, text) {
  const any = (...k) => k.some(n => get(n)), o = []
  if (any('GrainAmount')) o.push('grain'); if (any('Clarity2012', 'Clarity', 'Texture', 'Dehaze')) o.push('clarity, texture and dehaze')
  if (any('Sharpness', 'LuminanceSmoothing', 'ColorNoiseReduction')) o.push('sharpening and noise reduction'); if (any('PostCropVignetteAmount', 'VignetteAmount', 'LensProfileEnable')) o.push('vignette and lens corrections')
  if (/MaskGroupBasedCorrections|GradientBasedCorrections|CircularGradientBasedCorrections|PaintBasedCorrections/.test(text)) o.push('masks'); if (has('Temperature')) o.push('the fixed white balance')
  return o
}
const listed = o => o.length > 1 ? o.slice(0, -1).join(', ') + ' and ' + o.at(-1) : o[0]
function readXmp(text) {
  const inner = /<crs:Look\b[^]*?<\/crs:Look>/.exec(text)?.[0] || '', outer = inner ? text.replace(inner, '') : text, titled = x => { const m = /<crs:Name>\s*<rdf:Alt>\s*<rdf:li[^>]*>([^<]*)/.exec(x) || /crs:Name="([^"]*)"/.exec(x); return m ? unescape(m[1]).trim() : '' }
  const steps = [], left = []; let table = false, set = false
  for (const x of [inner, outer]) {
    if (!x) continue
    const plain = x.replace(/<crs:(\w*Corrections)>[^]*?<\/crs:\1>/g, ''), props = new Map(); for (const m of plain.matchAll(/crs:(\w+)="([^"]*)"|<crs:(\w+)>([^<]*)<\/crs:\3>/g)) { const k = m[1] || m[3]; if (!props.has(k)) props.set(k, unescape(m[2] ?? m[4])) }
    const has = k => props.get(k), get = k => { const v = +has(k); return Number.isFinite(v) ? v : has(k) === 'True' ? 1 : 0 }
    const list = k => { const m = new RegExp(`<crs:${k}>\\s*<rdf:Seq>([^]*?)</rdf:Seq>`).exec(plain); return m && [...m[1].matchAll(/<rdf:li>([^<]*)/g)].map(q => numbers(q[1])).filter(q => q.length === 2) }
    const strength = x === inner && has('Amount') ? get('Amount') : 1, own = [], get85 = k => has(k) && has('Table_' + has(k))
    if (get85('LookTable')) { const d = bigTable(get85('LookTable')), [h, s, v] = [2, 3, 4].map(i => d.getUint32(4 * i, true)), n = 3 * h * s * v; if (d.getUint32(0, true) !== 0 || d.byteLength < 24 + 4 * n) fail(BROKEN); own.push(onRaw(hsvTable(h, s, v, Float32Array.from({ length: n }, (_, i) => d.getFloat32(20 + 4 * i, true)), d.getUint32(20 + 4 * n, true) === 1, has('LookTableAmount') ? get('LookTableAmount') : 1))); table = true }
    const more = sliders(get, has, list); if (more.length) set = true; own.push(...more)
    if (get85('RGBTable')) { own.push(rgbTable(bigTable(get85('RGBTable')), has('RGBTableAmount') ? get('RGBTableAmount') : 1)); table = true }
    if (own.length) steps.push(strength === 1 ? own : [c => { let v = c; for (const f of own) v = f(v); return c.map((a, i) => a + strength * (v[i] - a)) }])
    left.push(...missing(get, has, x)); if (x === inner && !get85('LookTable') && !get85('RGBTable') && !/^Adobe (Color|Standard)$/.test(titled(x))) left.push(`the profile ${titled(x) || 'it uses'}, which is not in the file`)
  }
  return adobe(steps.flat(), titled(outer), left, table && !set, text)
}
function adobe(steps, name, left, exact, text) {
  const gone = [...new Set(left)]
  if (!steps.length) fail(gone.length ? `It only holds what a LUT cannot do: ${listed(gone)}.` : 'It holds no colour settings.')
  return { lut: finish(steps), name, note: (exact ? 'From an Adobe profile with a colour table.' : 'From Adobe slider settings. Adobe keeps its exact maths to itself, so this comes close but is not the same.') + (gone.length ? ` Not taken over: ${listed(gone)}.` : '') }
}
/** Presets of older Lightroom versions. */
function readLrtemplate(t) {
  const props = new Map(); for (const m of t.matchAll(/(\w+)\s*=\s*("(?:[^"\\]|\\.)*"|-?[\d.]+|true|false|\{[^{}]*\})/g)) if (!props.has(m[1])) props.set(m[1], m[2])
  const has = k => { const v = props.get(k); return v === 'true' ? 'True' : v === 'false' ? 'False' : v?.replace(/^"|"$/g, '') }, get = k => { const v = +has(k); return Number.isFinite(v) ? v : has(k) === 'True' ? 1 : 0 }, list = k => { const v = props.get(k); if (!v?.startsWith('{')) return null; const n = numbers(v); return Array.from({ length: n.length >> 1 }, (_, i) => [n[2 * i], n[2 * i + 1]]) }
  return adobe(sliders(get, has, list), has('title') || '', missing(get, has, t), false, t)
}

// ---- Opening ----
/** Opens the bytes of a file. Returns {lut, name, note, log}, or null when it is a picture that only the browser can read. */
function open(fileName, b) {
  const ascii = (i, n) => String.fromCharCode(...b.subarray(i, i + n)), start = ascii(0, 4)
  if (start === 'PK\x03\x04') fail('This is a .zip file. Unpack it first and import the files inside.')
  if (ascii(36, 4) === 'acsp') fail('Colour profiles (.icc) describe a screen, printer or camera, not a look.')
  if (start.startsWith('\x89PNG') || b[0] === 255 && b[1] === 216) return null
  if (/^(IIRC|MMCR)/.test(start)) return { log: '', ...readDcp(b) }
  let text = b[0] === 255 && b[1] === 254 ? new TextDecoder('utf-16le').decode(b) : b[0] === 254 && b[1] === 255 ? new TextDecoder('utf-16be').decode(b) : ''
  if (/^(II\*\0|MM\0\*)/.test(start)) {
    if (/\.dng$/i.test(fileName)) { const t = new TextDecoder('latin1').decode(b), from = t.indexOf('<x:xmpmeta'), to = t.indexOf('</x:xmpmeta>', from); if (from < 0 || to < 0) fail('This photo holds no Lightroom settings.'); return { log: '', ...readXmp(t.slice(from, to)) } }
    const lut = picture(readTiff(b)); if (!lut) fail('This picture is not a LUT.'); return { lut, name: '', note: '', log: '' }
  }
  text ||= new TextDecoder().decode(b); text = text.replace(/^\ufeff/, '')
  const head = text.slice(0, 4000), done = lut => ({ lut, name: '', note: '', log: logOf(lut, fileName + ' ' + (/TITLE\s*"([^"]*)/i.exec(head)?.[1] || '') + ' ' + (head.match(/^\s*#.*$/gm) || []).join(' ')) })
  if (/xmpmeta|\bcrs:/.test(head)) return { log: '', ...readXmp(text) }
  if (/^\s*s\s*=\s*\{/.test(head) && /settings\s*=/.test(text)) return { log: '', ...readLrtemplate(text) }
  if (/<ProcessList/i.test(head)) return done(readClf(text))
  if (/<look\b|<LUT>/i.test(head)) return done(readIridas(text))
  if (/<(\w+:)?(SOPNode|ColorCorrection|ColorDecisionList)/i.test(text)) return done(finish([cdl(text)]))
  if (/^\s*CSPLUTV100/i.test(head)) return done(readCsp(text))
  if (/^\s*SPILUT/i.test(head)) return done(readSpi3d(text))
  if (/^\s*Version\s+\d/i.test(head) && /^\s*From\s/im.test(head)) return done(readSpi1d(text))
  if (/#\s*Truelight Cube/i.test(head)) return done(readTruelight(text))
  if (/^\s*channel\s+3d|^\s*in\s+\d+\s*$[^]*^\s*out\s+\d+\s*$/im.test(head)) return done(readPandora(text))
  if (/^\s*(LUT_[13]D_SIZE|3DLUTSIZE)/im.test(head)) return done(readCube(text))
  const rows = !text.includes('\0') && readRows(text); if (rows) return done(rows)
  fail('Umbra Studio does not know this kind of file.')
}
return { open, picture, adapt, logOf, LOGS, inflate, between2, follows }
})()
if (typeof module !== 'undefined') module.exports = Luts
