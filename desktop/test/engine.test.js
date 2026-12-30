// Umbra Studio. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
// node --test desktop/test/engine.test.js
const test = require('node:test'), assert = require('node:assert'), fs = require('fs'), path = require('path'), { createHash } = require('crypto')
const E = require('../engine.js'), L = require('../liveview.js'), at = p => path.join(__dirname, p), parseCube = t => require('../luts.js').open('x.cube', new TextEncoder().encode(t)).lut
const cube = require('../looks.js').read(fs.readFileSync(at('../gold200.look.json'), 'utf8')).lut
const hash = b => createHash('sha256').update(b).digest('hex'), grid = (n, f) => { for (let r = 0; r <= n; r++) for (let g = 0; g <= n; g++) for (let b = 0; b <= n; b++) f([r / n, g / n, b / n]) }
const edits = o => ({ ...E.neutral(), ...o })

test('look file refuses damage and keeps long names whole', () => {
  const live = L.make(c => E.sample(cube, c)), f = E.writeTable(E.tableFromLut(cube), 'Süßes Abendlicht über München 🌇🌇', live.file)
  const r = E.readTable(f); assert.ok(new TextEncoder().encode(r.name).length <= 31 && !r.name.includes('\ufffd'))
  assert.equal(r.live, new DataView(live.file.buffer).getUint32(2070))
  f[500000] ^= 1; assert.throws(() => E.readTable(f))
})
test('neutral edits change nothing, and small edits start from nothing', () => {
  const same = E.grader(E.neutral()), tiny = E.grader(edits({ contrast: .001 }))
  grid(8, c => { const a = same(c), b = tiny(c); for (let i = 0; i < 3; i++) { assert.equal(a[i], c[i]); assert.ok(Math.abs(b[i] - c[i]) < 2e-3) } })
})
test('strongest tone edits never turn a darker grey lighter than its neighbour', () => {
  for (const contrast of [-100, 0, 100]) for (const shadows of [-100, 100]) for (const highlights of [-100, 100]) for (const exposure of [-100, 100]) {
    const f = E.grader(edits({ contrast, shadows, highlights, exposure, fade: 60, whites: 60 })); let last = -1
    for (let i = 0; i <= 255; i++) { const v = f([i / 255, i / 255, i / 255])[1]; assert.ok(v >= last - 1e-6, `${contrast} ${shadows} ${highlights} ${exposure} at ${i}`); last = v }
  }
})
test('every edit stays in range', () => {
  const rnd = (s => () => (s = Math.imul(s, 48271) >>> 0) / 2 ** 32)(7)
  for (let k = 0; k < 60; k++) {
    const e = E.neutral(); for (const n in e) e[n] = Array.isArray(e[n]) ? e[n].map(() => Math.round(rnd() * 200 - 100)) : /Hue/.test(n) ? rnd() * 359 : ['fade', 'whites', 'shadowTone', 'lightTone'].includes(n) ? rnd() * 100 : rnd() * 200 - 100
    const f = E.grader(e); grid(5, c => assert.ok(f(c).every(v => v >= 0 && v <= 1)))
  }
})
test('split toning tints shadows and highlights differently; single colours leave the others alone', () => {
  const f = E.grader(edits({ shadowHue: 220, shadowTone: 80, lightHue: 70, lightTone: 80 })), d = f([.15, .15, .15]), l = f([.8, .8, .8])
  assert.ok(d[2] > d[0] + .03 && l[0] > l[2] + .03)
  const hue = E.neutral().hue; hue[5] = -60; const g = E.grader(edits({ hue }))
  assert.ok(E.deltaE(g([.15, .25, .8]), [.15, .25, .8]) > 4); assert.ok(E.deltaE(g([.8, .3, .2]), [.8, .3, .2]) < .5); assert.ok(E.deltaE(g([.5, .5, .5]), [.5, .5, .5]) < .1)
})
test('edits applied to the LUT equal edits applied to the final image', () => {
  const e = edits({ contrast: 25, saturation: 15, shadowTone: 40, lightTone: 30, warmth: 10 }), f = E.grader(e), lut = E.compose(cube, 1, e)
  const all = []; grid(23, c => all.push(E.deltaE(E.sample(lut, c), f(E.sample(cube, c)))))
  // Between LUT steps, a few colours at the very edge of what sRGB can show differ by up to about 4.
  all.sort((a, b) => a - b); const mean = all.reduce((a, b) => a + b) / all.length, p98 = all[Math.floor(all.length * .98)]
  assert.ok(mean < .1 && p98 < 1, `${mean} ${p98}`)
})
test('.cube files survive a round trip and broken ones are refused', () => {
  const back = parseCube(E.writeCube(cube, 'x')); assert.ok(back.data.every((v, i) => Math.abs(v - cube.data[i]) < 1e-5))
  assert.throws(() => parseCube('LUT_3D_SIZE 2\n0 0 0')); assert.throws(() => parseCube('hello'))
  const wide = parseCube('LUT_3D_SIZE 2\nDOMAIN_MIN 0 0 0\nDOMAIN_MAX 2 2 2\n0 0 0\n2 0 0\n0 2 0\n2 2 0\n0 0 2\n2 0 2\n0 2 2\n2 2 2'); assert.ok(Math.abs(E.sample(wide, [.5, .25, .75])[0] - .5) < 1e-6)
})
test('recovers a look from a shifted, resized pair', () => {
  let s = 5; const rnd = () => (s = Math.imul(s, 48271) >>> 0) / 2 ** 32, W = 600, H = 400, img = { width: W, height: H, data: new Uint8Array(4 * W * H).fill(110) }
  for (let k = 0; k < 260; k++) { const c = [rnd(), rnd(), rnd()].map(v => 255 * v), x = rnd() * W | 0, y = rnd() * H | 0, w = 15 + rnd() * 90, h = 15 + rnd() * 70; for (let j = y; j < Math.min(H, y + h); j++) for (let i = x; i < Math.min(W, x + w); i++) for (let q = 0; q < 3; q++) img.data[4 * (j * W + i) + q] = c[q] }
  const quad = [[.04, .03], [.95, .05], [.97, .96], [.03, .95]], p = E.warp({ ...img, data: E.applyLut(cube, img.data) }, quad, 520, 350), d = new Uint8ClampedArray(4 * 520 * 350)
  for (let i = 0; i < 520 * 350; i++) for (let q = 0; q < 3; q++) d[4 * i + q] = 255 * p.rgb[3 * i + q]
  const final = { width: 520, height: 350, data: d }, a = E.align(img, final), A = E.homography(a.quad), Q = E.homography(quad)
  for (const [u, v] of [[.2, .2], [.8, .2], [.8, .8], [.2, .8]]) { const x = E.project(Q, ...E.project(A, u, v)); assert.ok(Math.hypot(W * (x[0] - u), H * (x[1] - v)) < 1.5, 'lined up') }
  const r = E.fitPairs(E.collect(img, final, E.FULL, a.quad)); assert.ok(r.after < .8 && r.after < r.before / 4, `${r.before} to ${r.after}`)
})
test('live view profile has the size and limits the camera accepts', () => {
  for (const e of [{}, { saturation: -100 }, { contrast: 100, saturation: 100 }]) {
    const lut = E.compose(cube, 1, edits(e)), p = L.make(c => E.sample(lut, c))
    if (!p) continue
    const v = new DataView(p.file.buffer); assert.equal(p.file.length, 2074); assert.equal(v.getUint32(2070), E.crc32(p.file.subarray(0, 2070)))
    for (let i = 0; i < 9; i++) { const m = v.getInt16(4 + 2 * i); assert.ok(i % 4 ? Math.abs(m) <= 768 : m >= 256 && m <= 1792) }
    for (let i = 1; i < 1024; i++) assert.ok(v.getUint16(22 + 2 * i) >= v.getUint16(20 + 2 * i) && v.getUint16(22 + 2 * i) <= 1023)
  }
})

const Looks = require('../looks.js')
test('a saved look comes back the same, and damaged files are refused', () => {
  const lut = E.makeLut(9, c => [c[0] ** .8, c[1], c[2] * .9]), a = Looks.create({ name: 'Ektar', amount: .7, lut, sync: false }); a.edits.hue[2] = -31
  const b = Looks.read(Looks.write(a))
  assert.equal(b.name, 'Ektar'); assert.equal(b.amount, .7); assert.equal(b.sync, false); assert.deepEqual(b.edits, a.edits)
  assert.ok(lut.data.every((v, i) => Math.abs(v - b.lut.data[i]) < 1e-5))
  for (const bad of ['', '{}', '{"format":"alder-look-2","lut":{"n":9,"data":"AAAA"}}']) assert.throws(() => Looks.read(bad))
  assert.deepEqual(Looks.read('{"format":"alder-look-2","edits":{"contrast":"x","hue":[1]}}').edits, E.neutral())
})
test('a finished table can be opened as a look again', () => {
  const lut = E.makeLut(33, c => [c[0] ** .9, .05 + .9 * c[1], c[2] ** 1.1]), back = E.lutFromTable(E.tableFromLut(lut))
  let sum = 0; for (let i = 0; i < 1000; i++) { const c = [(i % 10 + .5) / 10, (Math.floor(i / 10) % 10 + .5) / 10, (Math.floor(i / 100) + .5) / 10]; sum += E.deltaE(E.sample(lut, c), E.sample(back, c)) }
  assert.ok(sum / 1000 < .5, 'mean difference ' + sum / 1000)
})
test('names on the card differ, and never use the camera app\'s own', () => {
  const l = ['Dusk', 'Dusk', 'P09', '日'].map((name, i) => Looks.create({ id: 'x' + i, name })), s = [...Looks.slots(l).values()]
  assert.deepEqual(s, ['DUSK', 'DUSK2', 'LOOK09', 'LOOK'])
})
test('sync copies what is new or its own, and asks about everything else', () => {
  const made = { alt: 'a2', ald: 'b2', bare: 'c2' }, sent = { id: 'x', sums: ['a1', 'b1'] }, f = (alt, ald) => ({ ...(alt && { 'N.ALT': { sum: alt } }), ...(ald && { 'N.ALD': { sum: ald } }) }), plan = (c, s = sent) => Looks.plan('N', 'x', made, c, s)
  assert.equal(plan(f()), 'copy'); assert.equal(plan(f('a2', 'b2')), 'same'); assert.equal(plan(f('a1', 'b1')), 'copy'); assert.equal(plan(f('a2')), 'copy'); assert.equal(plan(f('c2')), 'copy')
  assert.equal(plan(f('zz', 'b1')), 'ask'); assert.equal(plan(f('a1', 'zz')), 'ask'); assert.equal(plan(f('?')), 'ask'); assert.equal(plan(f('a1', 'b1'), { id: 'other', sums: ['a1', 'b1'] }), 'ask')
})

test('hue shifts: the old range is unchanged, large ones leave greys alone and have no jumps', () => {
  const old = require('./hue-before.json') // made with the version that stopped at 25 degrees
  for (const { hue, c, out } of old) { const e = E.neutral(); e.hue = hue; E.grader(e)(c).forEach((v, i) => assert.ok(Math.abs(v - out[i]) < 1e-12)) }
  for (const v of [-720, -400, 400, 720]) for (let b = 0; b < 8; b++) {
    const e = E.neutral(); e.hue[b] = v; const g = E.grader(e)
    for (let i = 0; i <= 10; i++) assert.ok(E.deltaE(g([i / 10, i / 10, i / 10]), [i / 10, i / 10, i / 10]) < .2)
    let p = null; for (let i = 0; i <= 3600; i++) { const h = i / 600, x = 1 - Math.abs(h % 2 - 1), c = [[1, x, 0], [x, 1, 0], [0, 1, x], [0, x, 1], [x, 0, 1], [1, 0, x]][Math.floor(h) % 6].map(q => .3 + .4 * q), o = g(c); if (p) assert.ok(E.deltaE(o, p) < 1.5, `jump at ${i}`); p = o }
  }
})

test('menu pictures: dithering equals the camera app, files follow the agreed layout', () => {
  const S = require('../samples.js'), yuv = new Uint8Array(fs.readFileSync(at('../camera/sample.yuv'))), p = S.dither(yuv)
  assert.ok(hash(new Uint8Array(p.buffer)).startsWith('d466ec22c7002c7a')) // steps() of the camera app's Samples.java, run on the PC
  const f = S.file(7, 0, p, yuv), v = new DataView(f.buffer); assert.strictEqual(f.length, 409200); assert.strictEqual(v.getUint16(32, true), p[0]); assert.deepStrictEqual([v.getUint16(4, true), v.getUint16(6, true), v.getUint32(8, true), v.getUint32(20, true)], [428, 239, 7, 409168])
  const grey = new Uint8ClampedArray(4 * S.W * S.H).fill(100); assert.ok(S.pack(grey).every((x, i) => x === (i & 1 ? 100 : 128)))
})

test('the preview equals a camera photo made smaller, without the fine pattern', () => {
  const t = E.tableFromLut(cube), W = 64
  for (const c of [[12, 14, 20], [40, 44, 52], [150, 110, 90], [230, 225, 215]]) {
    const big = new Uint8ClampedArray(W * 8 * 4).map((_, i) => i % 4 === 3 ? 255 : c[i % 4]), photo = E.cameraPreview(t, big, W), mean = [0, 0, 0]
    for (let i = 0; i < photo.length; i++) if (i % 4 < 3) mean[i % 4] += photo[i] / (W * 8)
    const v = E.cameraView(t, big.slice(0, 32)).data; mean.forEach((m, k) => assert.ok(Math.abs(m - v[k]) < 1.2, `${c}: ${mean} ${v.slice(0, 3)}`)); for (let i = 4; i < 32; i++) assert.strictEqual(v[i], v[i - 4])
  }
})

const P = require('../photo.js')
test('64 and 128 steps: grading as in the camera, and every second step of 128 is the 64 table', () => {
  const l = Looks.read(fs.readFileSync(at('../gold200.look.json'), 'utf8')), t = E.tableFromLut(l.lut), f = E.tableFromLut(l.lut, 128)
  assert.equal(Buffer.compare(Buffer.from(E.coarse(f)), Buffer.from(t)), 0)
  // The same code gave the checksums that an a7 logged for an earlier Gold 200 table. These are for today's.
  for (const [table, want] of [[t, '56e56c08'], [f, '84edbae0']]) { let s = 1; const a = new Uint8Array(12000 * 70); for (let i = 0; i < a.length; i++) { s = Math.imul(s, 1103515245) + 12345 | 0; a[i] = s >> 16 } for (let r = 0; r < 70; r++) E.cameraRow(table, a.subarray(12000 * r, 12000 * (r + 1)), 5 + r); assert.equal(E.crc32(a).toString(16), want) }
  const alt = E.writeTable(f, 'Fine'); assert.equal(alt.length, 8388672); assert.equal(E.readTable(alt).steps, 128); const back = Looks.open('FINE.ALT', alt); assert.equal(back.steps, 128); assert.equal(Looks.read(Looks.write(back)).steps, 128); assert.equal(Looks.read('{"format":"alder-look-2"}').steps, 64)
})
test('photos: pieces and turned photos show the same pixels as the whole one', () => {
  const w = 96, h = 64, p = { width: w, height: h, pixels: new Uint8Array(2 * w * h).map((_, i) => 60 + (i * 7919 >> 5 & 63)) }, t = E.tableFromLut(cube, 128), all = P.region(p, t, 0, 0, w, h)
  for (let turn = 1; turn < 9; turn++) {
    const big = P.turned(all, turn), a = { x: 10, y: 6, w: 32, h: 24 }, q = P.unturn(a, p, turn), piece = P.turned(P.region(p, t, q.x, q.y, q.w, q.h), turn)
    assert.deepEqual([piece.width, piece.height], [32, 24]); for (let y = 0; y < 24; y++) for (let x = 0; x < 128; x++) assert.equal(piece.data[128 * y + x], big.data[4 * big.width * (y + 6) + 40 + x], `turn ${turn}`)
  }
  assert.equal(P.facts(P.encode(p, t, 6)).turn, 6)
})

test('colour ranges: the usual one changes nothing, sides are apart, greys stay, nothing jumps', () => {
  const sweep = (g, C, step) => { let p = null, most = 0; for (let i = 0; i <= 7200; i++) { const h = i / 1200, x = 1 - Math.abs(h % 2 - 1), c = [[1, x, 0], [x, 1, 0], [0, 1, x], [0, x, 1], [x, 0, 1], [1, 0, x]][Math.floor(h) % 6].map(q => .5 - C / 2 + C * q), o = g(c); if (p) most = Math.max(most, E.deltaE(o, p)); p = o } return most }
  // A range on a band without sliders sends everything through the new calculation, which must give the same as the old one.
  const a = E.neutral(); a.hue = [40, -80, 100, 0, 60, -100, 20, 90]; a.sat = [30, -50, 80, 0, -100, 60, 10, -20]; a.lum = [0, 40, -60, 0, 80, -100, 30, 10]
  const b = structuredClone(a); b.range = { 3: { hue: [-90, -20, 30, 60] } }; const f = E.grader(a), g = E.grader(b)
  grid(9, c => { const x = f(c), y = g(c); for (let i = 0; i < 3; i++) assert.ok(Math.abs(x[i] - y[i]) < 1e-9) })
  const r = E.reach(1, { hue: [-20, 0, 80, 110] }); assert.equal(r(60, .1, .5), 1); assert.equal(r(140, .1, .5), 1); assert.equal(r(39, .1, .5), 0); assert.equal(r(171, .1, .5), 0); assert.ok(Math.abs(r(50, .1, .5) - .5) < 1e-9)
  const all = E.reach(5, { hue: [-180, -180, 180, 180] }); for (let h = 0; h < 360; h++) assert.equal(all(h, .1, .5), 1)
  const wrap = E.reach(5, { hue: [-180, -180, 60, 90] }); for (let h = 0; h < 360; h += .1) assert.ok(Math.abs(wrap(h, .1, .5) - wrap(h + .1, .1, .5)) < .03)
  const lim = E.reach(1, { sat: [10, 30, 60, 80], lum: [0, 0, 40, 60] }); assert.equal(lim(60, .003 * 40, .3), 1); assert.equal(lim(60, .003 * 5, .3), 0); assert.equal(lim(60, .003 * 40, .7), 0)
  for (const v of [-720, 160, 720]) { // overlapping ranges with the hardest edges
    const e = E.neutral(); e.hue[1] = v; e.hue[2] = -v / 2; e.sat[1] = 100; e.sat[2] = -100; e.lum[2] = -100; e.range = { 1: { hue: [-12, 0, 100, 112] }, 2: { hue: [-92, -80, 20, 32], lum: [0, 0, 50, 58] } }
    const g = E.grader(e); for (let i = 0; i <= 20; i++) assert.ok(E.deltaE(g([i / 20, i / 20, i / 20]), [i / 20, i / 20, i / 20]) < .2)
    assert.ok(sweep(g, .4) < 3, 'jump ' + v + ' ' + sweep(g, .4)); grid(9, c => assert.ok(g(c).every(v => v >= 0 && v <= 1)))
  }
  const l = Looks.create({ name: 'R' }); l.edits.range = b.range; assert.deepEqual(Looks.read(Looks.write(l)).edits.range, b.range)
  for (const bad of [{ 1: { hue: [5, 0, 1, 2] } }, { 9: { hue: [-9, 0, 0, 9] } }, { 1: { hue: [0, 5, 6, 9] } }, { 1: { lum: [0, 1, 2, 101] } }, 7, null]) assert.equal(Looks.read(JSON.stringify({ format: 'alder-look-2', edits: { range: bad } })).edits.range, undefined)
  assert.ok(E.isNeutral({ ...E.neutral(), range: b.range }))
})

test('strong single colours: up to 100 as before, dark never passes light, greys stay, no jumps', () => {
  let f; for (const { e, c, out } of require('./colours-before.json')) { if (e) f = E.grader({ ...E.neutral(), ...e, contrast: 20 }); f(c).forEach((v, i) => assert.ok(Math.abs(v - out[i]) < 1e-12)) }
  const y = c => .2126 * c[0] ** 2.2 + .7152 * c[1] ** 2.2 + .0722 * c[2] ** 2.2
  for (const set of [e => e.lum.fill(300), e => e.lum.fill(-300), e => e.sat.fill(300), e => e.low.fill(100), e => e.low.fill(-100), e => e.high.fill(100), e => e.high.fill(-100), e => { e.low.fill(100); e.lum.fill(300) }]) {
    const e = E.neutral(); set(e); const g = E.grader(e); grid(9, c => assert.ok(g(c).every(v => v >= 0 && v <= 1)))
    for (let i = 0; i <= 20; i++) assert.ok(E.deltaE(g([i / 20, i / 20, i / 20]), [i / 20, i / 20, i / 20]) < .2)
    for (const c of [[.3, .45, 1], [1, .55, .2], [1, .2, .15], [.4, 1, .4]]) { let p = 0, q = null; for (let i = 0; i <= 500; i++) { const o = g(c.map(x => x * i / 500)); assert.ok(y(o) > p - .004, `darker ${set} ${c} ${i} ${y(o)} ${p}`); if (q) assert.ok(E.deltaE(o, q) < 2.5, `jump ${set} ${c} ${i}`); p = Math.max(p, y(o)); q = o } }
  }
  const lift = E.neutral(); lift.lum[5] = 300; const old = E.neutral(); old.lum[5] = 100; const c = [.12, .2, .48]
  assert.ok(y(E.grader(lift)(c)) > 4 * y(E.grader(old)(c)))
  const low = E.neutral(); low.low[5] = 100; const g = E.grader(low); assert.ok(y(g([.12, .2, .48])) > 3 * y([.12, .2, .48]) && y(g([.6, .75, 1])) < 1.25 * y([.6, .75, 1]))
})

test('a fixed white balance sits where older cameras do not look', () => {
  const Looks = require('../looks.js'), t = E.tableFromLut(cube), plain = E.writeTable(t, 'A', null), f = E.writeTable(t, 'A', null, 5500), r = E.readTable(f)
  assert.deepEqual([...f.subarray(48, 52)], [0x57, 0x42, 0x7c, 0x15]); assert.ok(f.subarray(52, 64).every(x => !x)); assert.equal(r.kelvin, 5500); assert.equal(E.readTable(plain).kelvin, 0); assert.deepEqual(r.table, E.readTable(plain).table)
  assert.equal(Looks.open('A.ALT', f).kelvin, 5500); assert.equal(Looks.read(Looks.write(Looks.create({ kelvin: 3200 }))).kelvin, 3200)
  for (const bad of [5555, 1000, '5500', null]) assert.equal(Looks.read(JSON.stringify({ format: 'alder-look-2', name: 'a', kelvin: bad })).kelvin, 0)
})

test('brightness masks: only their range changes, dark never passes light, and they are saved', () => {
  const grey = (f, n = 200) => Array.from({ length: n + 1 }, (_, i) => f([i / n, i / n, i / n])[1])
  const e = E.neutral(); e.maskExposure[0] = 60; e.maskSat[0] = -100
  const f = E.grader(e), g = grey(f); assert.ok(g[30] > .18 && Math.abs(g[180] - .9) < .003 && Math.abs(g[0]) < .003)
  const c = f([.95, .8, .75]); [.95, .8, .75].forEach((x, i) => assert.ok(Math.abs(c[i] - x) < .003))
  const d = f([.15, .05, .05]); assert.ok(Math.abs(d[0] - d[1]) < .01)
  for (const v of [-100, 100]) for (const k of [-100, 100]) { // the worst case: opposite settings next to each other with the hardest edges
    const x = E.neutral(); x.maskExposure = [v, -v, v]; x.maskContrast = [k, k, -k]; x.maskRange = { 0: [0, 0, 40, 48], 1: [40, 48, 60, 68], 2: [60, 68, 100, 100] }
    const y = grey(E.grader(x)); y.forEach((q, i) => assert.ok(q >= 0 && q <= 1 && (!i || q >= y[i - 1] - 1e-6), `${v} ${k} at ${i}`))
  }
  const l = Looks.create({ name: 'M' }); l.edits.maskTint[2] = 40; l.edits.maskRange = { 2: [40, 60, 90, 99] }
  assert.deepEqual(Looks.read(Looks.write(l)).edits, l.edits); assert.ok(E.isNeutral({ ...E.neutral(), maskRange: { 1: [0, 10, 20, 30] } }))
  assert.equal(Looks.read(JSON.stringify({ format: 'alder-look-2', edits: { maskRange: { 0: [9, 3, 1, 0] } } })).edits.maskRange, undefined)
})

test('the table with blue noise: like the search program, close to the look, and its file reads back', () => {
  const l = Looks.read(fs.readFileSync(at('../gold200.look.json'), 'utf8')), t = E.tableFromLut(l.lut, E.BLUE), a = new Uint8Array(256 * 600); assert.equal(t.length, 2097152)
  // This code was compared byte for byte with the camera's C code on these made-up rows, with this table.
  let s = 1; for (let i = 0; i < a.length; i++) { s = Math.imul(s, 1103515245) + 12345 | 0; a[i] = s >> 16 } for (let r = 0; r < 600; r++) E.cameraRow(t, a.subarray(256 * r, 256 * r + 256), r % 128)
  assert.equal(E.crc32(a).toString(16), '5cbe8b9e')
  const c = [0, 0, 0, 0], flat = new Uint8Array(4 * 64); for (const [u, y, v] of [[128, 90, 128], [110, 171, 150], [90, 60, 141]]) { E.cameraMean(t, u, y, v, c); const n = [0, 0, 0]; for (let r = 0; r < 64; r++) { for (let x = 0; x < 64; x++) flat.set([u, y, v, y], 4 * x); E.cameraRow(t, flat, r); for (let x = 0; x < 256; x += 4) { n[0] += flat[x]; n[1] += (flat[x + 1] + flat[x + 3]) / 2; n[2] += flat[x + 2] } } n.forEach((q, i) => assert.ok(Math.abs(q / 4096 - c[i]) < .3)) }
  const f = E.writeLook2(l.lut, 'Gold', 5500, 'DARKTABL'), b = E.readLook2(f), back = Looks.open('GOLD.ALT', f), v = new DataView(f.buffer)
  assert.deepEqual([b.name, b.kelvin, b.editor, back.kelvin, f.length], ['Gold', 5500, 'DARKTABL', 5500, 2317894]); assert.equal(Buffer.compare(Buffer.from(b.table), Buffer.from(t)), 0); assert.ok(back.lut.data.every((x, i) => Math.abs(x - l.lut.data[i]) < 2e-5 || l.lut.data[i] < 0 || l.lut.data[i] > 1))
  const near = (v, at, x) => assert.ok(Math.abs(v.getFloat32(at, true) - x) < 1e-6, at + ''), plain = E.writeLook2(l.lut, 'Gold'), pv = new DataView(plain.buffer), film = new DataView(E.writeLook2(l.lut, 'Gold', 0, 'DTFILMIC').buffer)
  near(v, 860, 2.262717444); near(v, 896 + 4 * 768, 1); near(v, 4484, 1); near(v, 4524, -1); assert.equal(v.getUint32(4520, true), 0); near(pv, 860, .4720413230403538); near(pv, 4484, 2.3976697298028493); assert.equal(pv.getUint32(4520, true), 1); near(film, 4524, 0); near(film, 896 + 4 * 896, .9268202110487022)
  for (const e of E.EDITORS) { const t = E.tuningOf(e.id); assert.deepEqual([t.curve.length, t.matrix.length, t.matrix2.length], [897, 9, 9]) } assert.equal(E.tuningOf('ADOBE').id, 'GENERAL'); assert.equal(E.tuningOf('RAWTHERA').id, 'DARKTABL'); assert.deepEqual(['DTTONE', 'DARKTABL', 'GENERAL', 'x', ''].map(E.editorId), ['DTSIGMOI', 'DARKTABL', '', '', ''])
  assert.ok(plain.subarray(4528, 5120).every(x => !x)); f[5000] ^= 1; assert.throws(() => E.readLook2(f))
})

test('finished RAW tables: measured white balances, like the reference program, and the file reads back', () => {
  const l = Looks.read(fs.readFileSync(at('../gold200.look.json'), 'utf8')), list = E.rawLights(0); assert.equal(list.length, 9); assert.deepEqual(list[0], ['daylight', 2556, 1492, 0]); assert.deepEqual(E.rawLights(5000), [['color-temp', 2468, 1552, 5000]])
  for (let k = 2600; k <= 9900; k += 100) { const [a, b] = [E.kelvinGains(k - 100), E.kelvinGains(k)]; assert.ok(b[0] > a[0] && b[1] < a[1], k + '') }
  const f = E.writeRaw(l, 'DTSIGMOI', 5000, 0x12345678), r = E.readRaw(f); assert.equal(f.length, 4096 + 2097152); assert.deepEqual([r.sum, r.tables[0].mode, r.tables[0].kelvin, ...r.tables[0].gains], [0x12345678, 'color-temp', 5000, 2468, 1552])
  // What a table does to a colour is what the look does to it, as the RAW program shows it.
  const { change, see } = E.rawLook(E.master(l), 'DTSIGMOI', r.tables[0].gains), t = r.tables[0].table, [R, G, B] = E.RAW_PLACES; let worst = 0
  for (const [i, j, k] of [[20, 40, 20], [30, 70, 28], [40, 90, 44], [50, 80, 30]]) { const e = t[k * 8192 + j * 64 + i], raw = [E.SENSOR[R[i] + (e >> 21)], E.SENSOR[G[j] + 2 * (e << 11 >> 22)], E.SENSOR[B[k] + (e << 21 >> 21)]]; worst = Math.max(worst, E.deltaE(see(raw), see(change([E.SENSOR[R[i]], E.SENSOR[G[j]], E.SENSOR[B[k]]])))) } assert.ok(worst < 1, worst + '')
  f[9000] ^= 1; assert.throws(() => E.readRaw(f))
})
test('RAW tables on the card count only for a camera that reads them', () => {
  const card = { 'A.ALT': { sum: '1' }, 'A.ALD': { sum: '2' }, 'A.ALR': { sum: '3' } }, m = { alt: '1', ald: '2', alr: '3' }
  assert.equal(Looks.plan('A', 'a', m, card, null, true), 'same'); assert.equal(Looks.plan('A', 'a', { ...m, alr: '4' }, card, null, true), 'copy'); assert.equal(Looks.plan('A', 'a', { alt: '1', ald: '2' }, card, null, true), 'copy'); assert.equal(Looks.plan('A', 'a', { alt: '1', ald: '2' }, card, null), 'same')
})
test('live view: a look outside the camera limits stays inside them and is as close as it gets', () => {
  const l = Looks.create({ name: 'bw' }); l.edits = { ...E.neutral(), saturation: -100 }; const p = require('../liveview.js').make(E.master(l))
  assert.ok(p.limited); p.M.forEach((x, i) => assert.ok(i % 4 ? Math.abs(x) <= 768 : x >= 256 && x <= 1792)); const c = p.sample([.6, .4, .3]); assert.ok(Math.max(...c) - Math.min(...c) < .06, c + '')
})
