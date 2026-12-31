// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
// Makes the sample looks for AppTest and the simulation with Umbra Lab's own code: node host/looks.js [folder]
// test/looks.js packs the same files into the test apps.
const fs = require('fs'), path = require('path'), desktop = path.join(__dirname, '../../../desktop')
const load = f => require(path.join(desktop, f)), E = load('engine.js'), Looks = load('looks.js'), Live = load('liveview.js'), Film = load('film.js')
const LOOK = path.join(desktop, 'gold200.look.json'), KELVIN = { GOLD200: 0, GOLD55: 5500 }
/** The three files of one look, the .ALT last. */
function make(file) {
  const kelvin = KELVIN[file], l = Looks.read(fs.readFileSync(LOOK, 'utf8')), editor = l.editor || 'STANDARD'
  const lut = E.compose(l.lut, l.amount, l.edits), live = Live.make(c => E.sample(lut, c)), table = E.tableFromLook({ ...l, editor }, E.BLUE, lut)
  const alt = E.writeLook2(lut, kelvin ? 'Gold 200 5500' : 'Gold 200', kelvin, editor, Looks.creditOf(l), table, Film.toBytes(l.film)); E.readLook2(alt)
  return [[file + '.ALR', E.writeRaw({ ...l, editor, kelvin }, editor, kelvin, new DataView(alt.buffer).getUint32(12, true))], [file + '.ALD', live.file], [file + '.ALT', alt]]
}
if (require.main === module) {
  const to = path.resolve(process.argv[2] || path.join(__dirname, 'looks')); fs.mkdirSync(to, { recursive: true })
  for (const file of Object.keys(KELVIN)) for (const [name, data] of make(file)) fs.writeFileSync(path.join(to, name), data)
  console.log('Sample looks in ' + to)
}
module.exports = { make, LOOK }
