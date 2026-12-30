// Umbra Studio. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
// Grain and halation: the settings in every file, and the preview against the camera's calculation in film.js.
const { test } = require('node:test'), assert = require('assert'), fs = require('fs'), path = require('path'), E = require('../engine.js'), F = require('../film.js'), Looks = require('../looks.js'), P = require('../photo.js')
const look = f => Looks.read(fs.readFileSync(path.join(__dirname, '..', f + '.look.json'), 'utf8')), bytes = t => new TextEncoder().encode(t)
const both = { grain: 180, size: 60, colour: 60, dark: 120, light: 70, glow: 120, radius: 40, level: 60, tint: [255, 80, 20] }
/** A dark picture with colours and two lamps. */
function scene(w = 1200, h = 800) {
  const pixels = new Uint8Array(2 * w * h)
  for (let y = 0, o = 0; y < h; y++) for (let x = 0; x < w; x += 2, o += 4) { const lamp = Math.hypot(x - 300, y - 250) < 30 || Math.hypot(x - 1100, y - 700) < 12, Y = lamp ? 250 : 20 + 130 * x / w; pixels[o] = lamp ? 128 : 100 + 50 * y / h; pixels[o + 1] = pixels[o + 3] = Y; pixels[o + 2] = lamp ? 128 : 140 }
  return { width: w, height: h, pixels }
}
const gap = (a, b) => { let s = 0, m = 0; for (let i = 0; i < a.length; i++) { if (i % 4 === 3) continue; const d = a[i] - b[i]; s += d * d; m += d } return { rms: Math.sqrt(s / a.length / .75), mean: m / a.length / .75 } }
test('a look keeps its settings in a look file, a .cube and a camera file', () => {
  const l = look('camera/kodak-portra-400'); assert.equal(l.film, null); l.film = { ...both }; l.name = 'Film'
  assert.deepEqual(Looks.read(Looks.write(l)).film, both)
  const cube = Looks.cubeLines(l) + E.writeCube(l.lut, l.name), back = Looks.open('x.cube', bytes(cube)); assert.deepEqual(back.film, both); assert.deepEqual(back.base, ['portra400'])
  const alt = E.writeLook2(l.lut, 'A', 0, 'STANDARD', Looks.creditOf(l), undefined, F.toBytes(l.film)); assert.deepEqual(Looks.open('A.ALT', alt).film, both)
  assert.equal(E.readRaw(E.writeRaw({ lut: l.lut, amount: 1, edits: l.edits }, 'STANDARD', 5500, new DataView(alt.buffer).getUint32(12, true))).sum, new DataView(alt.buffer).getUint32(12, true))
})
test('looks without them stay byte for byte as they were', () => {
  const l = look('gold200'), plain = E.writeLook2(l.lut, 'A'); assert.ok(!Looks.write(l).includes('"film"')); assert.equal(Looks.cubeLines(Looks.create({ film: { ...F.NONE } })), '')
  assert.deepEqual(E.writeLook2(l.lut, 'A', 0, 'STANDARD', '', undefined, F.toBytes(null)), plain); assert.equal(Looks.open('A.ALT', plain).film, null)
})
test('damaged settings are put in range', () => {
  assert.equal(Looks.cleanFilm({ grain: 0 }), null); assert.equal(Looks.cleanFilm('x'), null); const c = Looks.cleanFilm({ grain: 1e9, size: -4, glow: 'a', tint: [1, 2] }); assert.equal(c.grain, F.MAX[0]); assert.equal(c.size, 0); assert.equal(c.glow, 0); assert.deepEqual(c.tint, F.NONE.tint)
  assert.equal(Looks.filmIn('# umbraLUT-film: ' + '00'.repeat(16)), null)
})
test('any part of the photo is the same as in the whole photo, and as film.js makes it', () => {
  const p = scene(), l = look('gold200'), t = E.tableFromLook(l, E.BLUE), film = P.film(p, both), all = P.rows(p, t, 0, p.height, 0, p.width, film); assert.ok(film.glow)
  for (const y of [0, 249, 511, 512, 799]) { const d = p.pixels.slice(2 * p.width * y, 2 * p.width * (y + 1)); F.glowRow(film.f, film.glow, d, y, E.NOISE); E.cameraRow(t, d, y); F.grainRow(film.f, d, y); assert.deepEqual(all.subarray(2 * p.width * y, 2 * p.width * (y + 1)), d) }
  for (const [x, y, w, h] of [[262, 200, 98, 60], [16, 8, 64, 16], [1002, 660, 198, 140], [2, 505, 6, 20]]) { const cut = P.rows(p, t, y, h, x, w, film); for (let r = 0; r < h; r++) assert.deepEqual(cut.subarray(2 * w * r, 2 * w * (r + 1)), all.subarray(2 * (p.width * (y + r) + x), 2 * (p.width * (y + r) + x + w))) }
})
test('the quick preview is close to the finished photo made smaller', () => {
  const p = scene(), l = look('gold200'), t = E.tableFromLook(l, E.BLUE), film = P.film(p, both), lut = E.compose(l.lut, l.amount, l.edits)
  for (const cell of [2, 3, 4]) {
    const exact = P.whole(p, t, cell, film), small = P.whole(p, null, cell), after = d => E.applyLut(lut, d), without = after(small.data), quick = P.grainSmall(film, { ...small, data: after(P.glowSmall(film, small, 0, 0, cell)) }, 0, 0, cell, {}), g = gap(quick, exact.data), was = gap(without, exact.data)
    assert.ok(g.rms < was.rms / 3 && Math.abs(g.mean) < .5)
  }
})
test('grain gets weaker as the photo gets smaller, and off means off', () => {
  const p = scene(), t = E.tableFromLook(Looks.create(), E.BLUE), film = P.film(p, { ...both, size: 0, glow: 0, colour: 0 }), noise = c => gap(P.whole(p, t, c, film).data, P.whole(p, t, c).data).rms
  assert.ok(noise(1) > 1.5 * noise(2) && noise(2) > 1.5 * noise(4)); assert.equal(P.film(p, { ...both, glow: 0, grain: 0 }), null)
})
