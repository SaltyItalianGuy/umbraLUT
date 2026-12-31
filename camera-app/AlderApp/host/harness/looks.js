// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
// Two looks for the harness, written by Umbra Studio's own code: LOOKA without and LOOKB with its own white balance. The harness never
// uses their colours, so every byte of a RAW table is the number that the simulated look adds: 1 and 2 for LOOKA, 5 for LOOKB. Call: node looks.js desktop-folder target-folder
const fs = require('fs'), path = require('path'), [from, out] = process.argv.slice(2).map(f => path.resolve(f))
const E = require(from + '/engine.js'), Looks = require(from + '/looks.js'), LiveView = require(from + '/liveview.js')
const l = Looks.read(fs.readFileSync(from + '/gold200.look.json', 'utf8'))
fs.mkdirSync(out, { recursive: true })
for (const [name, kelvin, amount] of [['LOOKA', 0, 1], ['LOOKB', 5500, .5]]) {
  const lut = E.compose(l.lut, amount, l.edits), live = LiveView.make(c => E.sample(lut, c))
  const alt = E.writeLook2(lut, name, kelvin, 'STANDARD', '', E.tableFromLook({ ...l, amount }, E.BLUE, lut)), lights = E.rawLights(kelvin).slice(0, 2)
  const tables = lights.map((_, i) => new Uint8Array(2097152).fill(kelvin ? 5 : 1 + i))
  fs.writeFileSync(out + '/' + name + '.ALR', E.writeRaw(null, 'STANDARD', kelvin, new DataView(alt.buffer).getUint32(12, true), lights, tables))
  if (live) fs.writeFileSync(out + '/' + name + '.ALD', live.file)
  fs.writeFileSync(out + '/' + name + '.ALT', alt)
}
