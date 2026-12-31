// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
// Packs the built-in looks of the test apps: node test/looks.js folder GOLD55 [GOLD200]
// LIST.TXT has a line for each file, in the order in which they go onto the card: name, bytes, CRC-32. The files themselves are packed with
// gzip. Making them can take more than a minute, so they are kept in build/looks until something they are made from changes.
const fs = require('fs'), path = require('path'), zlib = require('zlib'), crypto = require('crypto'), { make, LOOK } = require('../host/looks.js')
const { crc32 } = require('../../../desktop/engine.js'), [to, ...looks] = process.argv.slice(2), keep = path.join(__dirname, '../build/looks')
const hash = crypto.createHash('sha256'); for (const f of [...Object.keys(require.cache).sort(), LOOK]) hash.update(fs.readFileSync(f)); const made = hash.digest('hex')
fs.mkdirSync(keep, { recursive: true }); fs.mkdirSync(to, { recursive: true })
let list = '', bytes = 0
for (const look of looks) {
  const about = path.join(keep, look + '.TXT'), packed = name => path.join(keep, name + '.PACK')
  if (!fs.existsSync(about) || !fs.readFileSync(about, 'utf8').startsWith(made)) {
    const files = make(look); fs.rmSync(about, { force: true })
    for (const [name, data] of files) fs.writeFileSync(packed(name), zlib.gzipSync(data, { level: 9 }))
    fs.writeFileSync(about, made + '\n' + files.map(([name, data]) => `${name} ${data.length} ${(crc32(data) >>> 0).toString(16)}\n`).join(''))
  }
  const lines = fs.readFileSync(about, 'utf8').split('\n').slice(1, -1); list += lines.join('\n') + '\n'
  for (const l of lines) { const p = packed(l.split(' ')[0]); fs.copyFileSync(p, path.join(to, path.basename(p))); bytes += fs.statSync(p).size }
}
fs.writeFileSync(path.join(to, 'LIST.TXT'), list); console.log(`Built-in looks ${looks.join(', ')}: ${bytes} bytes`)
