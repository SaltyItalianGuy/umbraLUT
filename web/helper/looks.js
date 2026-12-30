// Umbra Studio. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
// Makes the finished card files of the starter looks for the small installer, which cannot calculate them itself.
// They come from Studio's own code, so Studio later finds exactly the files it would have written. Takes about a minute.
//   node web/helper/looks.js
// web/dist/umbraLUT-looks/   the large files, one packed file per look. They belong to the GitHub release (see Downloads.cs). The names contain a checksum.
// web/dist/looks.bin         goes into the installer: the small files, and names and checksums of all others.
// Format of looks.bin, all little endian: "UML2", u16 number of downloads, then for each: u8 length and name, u32 length, SHA-256. Then u16
// number of files and for each: u8 length and name ("SAMPLE/..." for the look menu), u8 packing, u32 length, u32 CRC-32, u8 number of the
// download (255: at the end of looks.bin), u32 place in it, u32 packed length. All packed bytes are deflated. Packing 1 and 2 store differences
// between neighbouring entries of the colour tables, which are much smaller. Starter.cs takes them apart again and checks everything.
const fs = require('fs'), path = require('path'), zlib = require('zlib'), crypto = require('crypto'), D = path.join(__dirname, '../../desktop/')
const Engine = require(D + 'engine.js'), Looks = require(D + 'looks.js'), LiveView = require(D + 'liveview.js'), Samples = require(D + 'samples.js')
const NAMES = ['gold200', 'camera/kodak-portra-400', 'camera/kodak-ektachrome-e100', 'camera/cinestill-50d', 'camera/aerochrome-style'] // as in openSample in app.js
/** What a value is expected to be from its neighbours: a and b are the steps back on the two fastest axes. */
const guess = (get, i, x, y, a, b) => x && y ? get(i - a) + get(i - b) - get(i - a - b) : x ? get(i - a) : y ? get(i - b) : 0
/** RAW tables: the first 4096 bytes stay, then low and high bytes of the three changes in every entry. */
function packRaw(file) {
  const v = new Uint32Array(file.slice(4096).buffer), N = v.length, out = new Uint8Array(4096 + 6 * N), parts = [[21, 11], [11, 10], [0, 11]]; out.set(file.subarray(0, 4096))
  parts.forEach(([at, bits], c) => {
    const get = i => (v[i] << 32 - at - bits) >> 32 - bits
    for (let i = 0; i < N; i++) { const d = get(i) - guess(get, i, i & 63, i >> 6 & 127, 1, 64), z = d < 0 ? -2 * d - 1 : 2 * d; out[4096 + c * N + i] = z; out[4096 + (3 + c) * N + i] = z >> 8 }
  })
  return out
}
/** Look file: the first 5120 bytes stay, then the four bytes of every table entry apart, then the cube's low and high bytes. */
function packLook(file) {
  const T = 5120, N = 64 * 64 * 128, out = new Uint8Array(file.length), C = T + 4 * N, M = (file.length - C) / 2; out.set(file.subarray(0, T))
  for (let c = 0; c < 4; c++) { const get = i => file[T + 4 * i + c]; for (let i = 0; i < N; i++) out[T + c * N + i] = get(i) - guess(get, i, i & 127, i >> 7 & 63, 1, 128) }
  const get = i => file[C + 2 * i] | file[C + 2 * i + 1] << 8; for (let i = 0; i < M; i++) { const d = get(i) - (i / 3 % 33 >= 1 ? get(i - 3) : 0); out[C + i] = d; out[C + M + i] = d >> 8 }
  return out
}
function make() {
  const files = [], put = (name, data, how = 0) => files.push([name, data, how]), looks = NAMES.map((f, i) => Object.assign(Looks.read(fs.readFileSync(D + f + '.look.json', 'utf8')), { id: 'look ' + i, slot: '' })), names = Looks.slots(looks)
  const plain = new Uint8Array(fs.readFileSync(D + 'camera/sample.yuv')), id = Engine.crc32(plain)
  for (const l of looks) {
    // The same steps as the jobs "files", "raw" and "after" in app.js, with the settings of a new Studio.
    const a = { lut: l.lut, amount: l.amount, edits: l.edits }, lut = Engine.compose(l.lut, l.amount, l.edits), table = Engine.tableFromLook(a, Engine.BLUE, lut), p = LiveView.make(c => Engine.sample(lut, c)), editor = l.editor || 'STANDARD'
    const alt = Engine.writeLook2(lut, l.name, l.kelvin, editor, Looks.creditOf(l), table), sum = new DataView(alt.buffer).getUint32(12, true), slot = names.get(l.id); Engine.readLook2(alt)
    const alr = Engine.writeRaw({ ...a, name: l.name }, editor, l.kelvin, sum); Engine.readRaw(alr)
    put(slot + '.ALR', alr, 1); put(slot + '.ALT', alt, 2); if (p) put(slot + '.ALD', p.file)
    put('SAMPLE/' + sum.toString(16).padStart(8, '0').toUpperCase() + '.SMP', Samples.file(id, sum, Samples.dither(Samples.develop(plain, table)))); console.log(slot, l.name)
  }
  put('SAMPLE/BEFORE.SMP', Samples.file(id, 0, Samples.dither(plain), plain)) // last: the camera ignores the others without it
  return files
}
if (require.main === module) {
  const u16 = n => Buffer.from(Uint16Array.of(n).buffer), u32 = n => Buffer.from(Uint32Array.of(n).buffer), text = t => Buffer.from([t.length, ...Buffer.from(t, 'latin1')])
  const files = make(), dist = path.join(__dirname, '../dist'), dir = path.join(dist, 'umbraLUT-looks'), packs = new Map([['', []]]), list = []
  for (const [name, data, how] of files) {
    const packed = zlib.deflateRawSync(how === 1 ? packRaw(data) : how === 2 ? packLook(data) : data, { level: 9 }), to = how ? name.split('.')[0] : ''; if (!packs.has(to)) packs.set(to, [])
    const pack = packs.get(to); list.push([text(name), Buffer.from([how]), u32(data.length), u32(Engine.crc32(data)), Buffer.from([how ? [...packs.keys()].indexOf(to) - 1 : 255]), u32(pack.reduce((n, b) => n + b.length, 0)), u32(packed.length)]); pack.push(packed)
  }
  fs.rmSync(dir, { recursive: true, force: true }); fs.mkdirSync(dir, { recursive: true })
  const inside = Buffer.concat(packs.get('')); packs.delete('')
  const head = [...packs].map(([slot, parts]) => { const b = Buffer.concat(parts), sha = crypto.createHash('sha256').update(b).digest(), name = `${slot.toLowerCase()}-${sha.toString('hex').slice(0, 12)}.bin`; fs.writeFileSync(path.join(dir, name), b); console.log(name, b.length); return [text(name), u32(b.length), sha] })
  const file = path.join(dist, 'looks.bin'); fs.writeFileSync(file, Buffer.concat([Buffer.from('UML2'), u16(head.length), ...head.flat(), u16(list.length), ...list.flat(), inside])); console.log(files.length, 'files,', fs.statSync(file).size, 'bytes inside the installer')
}
module.exports = { make }
