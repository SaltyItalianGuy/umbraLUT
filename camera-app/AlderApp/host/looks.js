// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
// Makes the sample looks for AppTest and the simulation with Umbra Studio's own code: node host/looks.js [folder]
const fs = require('fs'), path = require('path'), desktop = path.join(__dirname, '../../../desktop')
const load = f => require(path.join(desktop, f)), E = load('engine.js'), Looks = load('looks.js'), Live = load('liveview.js'), Film = load('film.js')
const to = path.resolve(process.argv[2] || path.join(__dirname, 'looks')); fs.mkdirSync(to, { recursive: true })
const l = Looks.read(fs.readFileSync(path.join(desktop, 'gold200.look.json'), 'utf8')), editor = l.editor || 'STANDARD'
const lut = E.compose(l.lut, l.amount, l.edits), live = Live.make(c => E.sample(lut, c)), table = E.tableFromLook({ ...l, editor }, E.BLUE, lut)
for (const [file, kelvin] of [['GOLD200', 0], ['GOLD55', 5500]]) {
  const alt = E.writeLook2(lut, kelvin ? 'Gold 200 5500' : 'Gold 200', kelvin, editor, Looks.creditOf(l), table, Film.toBytes(l.film)); E.readLook2(alt)
  fs.writeFileSync(path.join(to, file + '.ALT'), alt); fs.writeFileSync(path.join(to, file + '.ALD'), live.file)
  fs.writeFileSync(path.join(to, file + '.ALR'), E.writeRaw({ ...l, editor, kelvin }, editor, kelvin, new DataView(alt.buffer).getUint32(12, true)))
}
console.log('Sample looks in ' + to)
