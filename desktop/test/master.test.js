'use strict'
// Umbra Studio. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
const test = require('node:test'), assert = require('node:assert'), E = require('../engine.js'), Looks = require('../looks.js'), Luts = require('../luts.js')
const edits = o => ({ ...E.neutral(), ...o }), bytes = t => new TextEncoder().encode(t), colours = Array.from({ length: 300 }, (_, i) => [i * 37 % 101 / 100, i * 53 % 97 / 96, i * 71 % 89 / 88])
const off = (f, g) => Math.max(...colours.map(c => Math.max(...f(c).map((x, i) => Math.abs(x - g(c)[i])))))
const wavy = c => c.map((x, i) => E.clamp(x + .06 * Math.sin(40 * c[(i + 1) % 3])))
test('a large opened LUT keeps its own steps, also after saving', () => {
  const big = E.makeLut(81, wavy), l = Looks.open('Big.cube', bytes(E.writeCube(big, 'Big')))
  assert.equal(l.lut.n, 65); assert.equal(l.lut.chain[0].n, 81)
  l.amount = .7; l.edits = edits({ contrast: 20 })
  const back = Looks.read(Looks.write(l)), want = E.master({ ...l, lut: big })
  assert.ok(off(E.master(l), want) < 1e-5); assert.ok(off(E.master(back), E.master(l)) < 1e-7)
  assert.deepEqual(back.lut.chain[0].data, l.lut.chain[0].data)
})
test('an input range and a curve in front stay as they are', () => {
  const small = E.makeLut(17, wavy), text = `LUT_3D_SIZE 17\nDOMAIN_MIN 0.1 0.1 0.1\nDOMAIN_MAX 0.9 0.9 0.9\n` + E.writeCube(small, 'x').split('\n').filter(x => /^[\d-]/.test(x)).join('\n')
  const l = Looks.read(Looks.write(Looks.open('Range.cube', bytes(text))))
  assert.deepEqual(l.lut.chain.map(s => s.kind || s.n), ['scale', 17])
  assert.ok(off(E.master(l), c => E.sample(small, c.map(x => (x - .1) / .8))) < 1e-5)
})
test('flat footage is worked out from the untouched LUT', () => {
  const l = Looks.create({ lut: E.makeLut(33, wavy), log: 'S-Log3' }); Looks.adapt(l, true)
  const back = Looks.read(Looks.write(l)); assert.ok(off(E.master(back), E.master(l)) < 1e-4); Looks.adapt(back, false); assert.ok(off(E.master(back), wavy) < .1); assert.ok(!back.raw)
})
test('a made LUT keeps its full precision and its colour pairs', () => {
  const pairs = colours.slice(0, 60).map(x => ({ x, y: x.map(v => v ** 1.2), n: 100, w: 1 })), r = E.fitPairs(pairs), l = Looks.create({ lut: r.lut, fit: Looks.packFit(r) }), back = Looks.read(Looks.write(l))
  assert.deepEqual(back.lut.data, r.lut.data); assert.deepEqual(back.fit, l.fit); assert.equal(back.fit.pairs.length, r.pairs.length)
})
test('the camera table comes straight from the look, and a look without edits keeps its old table', () => {
  const l = { lut: null, amount: 1, edits: edits({ hue: [0, 0, 0, 0, 0, 200, 0, 0] }) }, f = E.master(l), t = E.tableFromLook(l, 128), i = (u, v, y) => 4 * (u >> 1 << 14 | v >> 1 << 7 | y >> 1), u = 150, v = 110, y = 100
  const c = f([y + 1.402 * (v - 128), y - .344136 * (u - 128) - .714136 * (v - 128), y + 1.772 * (u - 128)].map(x => x / 255)), Y = 255 * (.299 * c[0] + .587 * c[1] + .114 * c[2])
  assert.ok(Math.abs(y + (~t[i(u, v, y) + 1] << 24 >> 24) - Y) <= 1)
  const film = { lut: E.makeLut(33, wavy), amount: 1, edits: E.neutral() }; assert.deepEqual(E.tableFromLook(film, E.BLUE), E.tableFromLut(film.lut, E.BLUE))
})
test('damaged steps are refused', () => { const l = JSON.parse(Looks.write(Looks.open('Big.cube', bytes(E.writeCube(E.makeLut(70, wavy), 'x'))))); l.lut.chain[0].n = 71; assert.throws(() => Looks.read(JSON.stringify(l)), /damaged/) })
