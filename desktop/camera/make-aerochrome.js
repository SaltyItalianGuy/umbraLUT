// Umbra Studio. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
// Makes aerochrome-style.look.json from the .cube: node make-aerochrome.js "Aerochrome style.cube"
const fs = require('fs'), path = require('path'), Looks = require('../looks.js')
const l = Looks.open('Aerochrome style.cube', new Uint8Array(fs.readFileSync(process.argv[2])))
Object.assign(l, { name: 'Aerochrome style', slot: 'AEROCHRO', sync: false, from: 'Made for umbraLUT, in the style of Kodak Aerochrome infrared film', note: 'The camera cannot see infrared, so this look guesses it from the colour. Everything leaf green turns red, clothes and cars too. Pale sky stays pale.', created: '2026-12-29T22:00:00.000Z' })
// 16 bits per value like the other starter looks. The exact copy would make the file three times as large.
const d = JSON.parse(Looks.write(l)); delete d.lut.exact
fs.writeFileSync(path.join(__dirname, 'aerochrome-style.look.json'), JSON.stringify(d))
