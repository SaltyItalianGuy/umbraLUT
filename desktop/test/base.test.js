// Umbra Studio. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
const { test } = require('node:test'), assert = require('assert'), fs = require('fs'), path = require('path'), Looks = require('../looks.js'), E = require('../engine.js')
const look = f => Looks.read(fs.readFileSync(path.join(__dirname, '..', f + '.look.json'), 'utf8')), bytes = t => new TextEncoder().encode(t)
test('every starter look knows what it is based on, also without the field', () => {
  assert.deepEqual(['gold200', 'camera/kodak-portra-400', 'camera/kodak-ektachrome-e100', 'camera/cinestill-50d', 'camera/aerochrome-style'].map(f => look(f).base.join()), ['gold200', 'portra400', 'e100', 'cine50d', ''])
})
test('the base stays when a look is saved, exported and opened again', () => {
  const l = look('camera/kodak-ektachrome-e100'); l.name = 'Other'; l.note = ''; assert.deepEqual(Looks.read(Looks.write(l)).base, ['e100'])
  const text = Looks.cubeLines(l) + E.writeCube(l.lut, l.name), back = Looks.open('x.cube', bytes(text)); assert.deepEqual(back.base, ['e100']); assert.match(Looks.creditOf(back), /Paulo Cunha Martins - Alchemy Color \(Athanor 2027\)/)
  assert.equal(Looks.cubeLines(back), Looks.cubeLines(l)); assert.equal(Looks.cubeLines(Looks.create()), '')
})
test('a camera table keeps the credit, though not which film', () => {
  const l = look('camera/cinestill-50d'), t = Looks.open('A.ALT', E.writeLook2(l.lut, 'A', 0, 'STANDARD', Looks.creditOf(l))); assert.deepEqual(t.base, ['table']); assert.equal(Looks.creditOf(t), Looks.creditOf(l))
})
test('unknown names in a file are ignored', () => assert.deepEqual(Looks.baseIn('# umbraLUT-based-on: constructor, e100,<b>\n').concat(Looks.baseIn('# umbraLUT-based-on: constructor, e100\n')), ['e100']))
