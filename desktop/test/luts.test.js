// Umbra Studio. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
// node --test desktop/test/luts.test.js. Every file here is made by the test itself, from one known look and one that changes nothing.
const test = require('node:test'), assert = require('node:assert'), zlib = require('zlib'), fs = require('fs'), path = require('path')
const E = require('../engine.js'), Luts = require('../luts.js'), Looks = require('../looks.js')
const none = c => c, known = ([r, g, b]) => [.05 + .9 * r ** .8, .1 * r + .8 * g, .7 * b + .2 * g]
const text = s => new TextEncoder().encode(s), f6 = c => c.map(x => x.toFixed(6)).join(' '), whole = (c, m) => c.map(x => Math.round(x * m)).join(' ')
/** Every colour of an n x n x n table. first: 'r' or 'b', the colour that counts fastest. */
function rows(n, f, first) { const o = []; for (let c = 0; c < n; c++) for (let g = 0; g < n; g++) for (let a = 0; a < n; a++) o.push(f((first === 'r' ? [a, g, c] : [c, g, a]).map(x => x / (n - 1)))); return o }
const curve = (n, f) => Array.from({ length: n }, (_, i) => f([i, i, i].map(x => x / (n - 1))))
function off(lut, f, only) { let m = 0; for (const r of [0, .1, .33, .5, .77, 1]) for (const g of [0, .2, .45, .9, 1]) for (const b of [0, .15, .6, 1]) { const c = only ? [r, r, r] : [r, g, b], x = E.sample(lut, c), y = f(c); for (let i = 0; i < 3; i++) m = Math.max(m, Math.abs(x[i] - y[i])) } return m }
const floats = v => Buffer.from(Float32Array.from(v.flat()).buffer).toString('hex').toUpperCase()

const N = 17, single = ([r, g, b]) => [r ** .8, .1 + .8 * g, .7 * b] // for formats that treat each channel by itself
const FORMATS = {
  'Resolve .cube': f => `TITLE "x"\nLUT_3D_SIZE ${N}\nLUT_3D_INPUT_RANGE 0.0 1.0\n${rows(N, f, 'r').map(f6).join('\n')}`,
  'Adobe .cube with comments': f => `# made up\r\n\r\nTITLE "x"\r\nDOMAIN_MIN 0 0 0\r\nDOMAIN_MAX 1 1 1\r\nLUT_3D_SIZE ${N}\r\n${rows(N, f, 'r').map(f6).join('\r\n')}\r\n`,
  '.cube with a curve before the table': f => `LUT_1D_SIZE 1024\nLUT_3D_SIZE 33\n${curve(1024, c => c.map(x => Math.sqrt(x))).map(f6).join('\n')}\n${rows(33, c => f(c.map(x => x * x)), 'r').map(f6).join('\n')}`,
  '.vlt': f => `# panasonic vlt file version 1.0\n# source vlt file ""\nLUT_3D_SIZE 17\n\n${rows(17, f, 'r').map(c => whole(c, 4095)).join('\n')}`,
  '.3dl for Lustre': f => `3DMESH\nMesh 4 12\n${curve(17, c => c).map(c => Math.round(c[0] * 1023)).join(' ')}\n${rows(17, f, 'b').map(c => whole(c, 4095)).join('\n')}\n\nLUT8\ngamma 1.0`,
  '.3dl with 10 bits': f => `${curve(33, c => c).map(c => Math.round(c[0] * 1023)).join(' ')}\n${rows(33, f, 'b').map(c => whole(c, 1023)).join('\n')}`,
  '.3dl with uneven places': f => { const p = Array.from({ length: 33 }, (_, i) => Math.round(1023 * (i / 32) ** 1.5)); const o = []; for (const r of p) for (const g of p) for (const b of p) o.push(whole(f([r, g, b].map(x => x / 1023)), 4095)); return p.join(' ') + '\n' + o.join('\n') },
  '.dat': f => `3DLUTSIZE 33\n\n${rows(33, f, 'r').map(f6).join('\n')}`,
  'plain rows of numbers': f => rows(N, f, 'r').map(f6).join('\n'),
  '.look': f => `<?xml version="1.0" ?>\n<look>\n<shaders/>\n<LUT>\n<size>"${N}"</size>\n<data>"\n${floats(rows(N, f, 'r')).match(/.{1,96}/g).join('\n')}"\n</data>\n</LUT>\n</look>`,
  '.csp': f => `CSPLUTV100\n3D\n\nBEGIN METADATA\nabc 1 2 3\nEND METADATA\n\n${'2\n0.0 1.0\n0.0 1.0\n'.repeat(3)}\n${N} ${N} ${N}\n${rows(N, f, 'r').map(f6).join('\n')}`,
  '.csp with a curve': f => { const x = Array.from({ length: 65 }, (_, i) => (i / 64) ** 2); return `CSPLUTV100\n3D\n${`65\n${x.join(' ')}\n${x.map(Math.sqrt).join(' ')}\n`.repeat(3)}33 33 33\n${rows(33, c => f(c.map(v => v * v)), 'r').map(f6).join('\n')}` },
  '.spi3d': f => `SPILUT 1.0\n3 3\n${N} ${N} ${N}\n${rows(N, c => [...c.map(x => Math.round(x * (N - 1))), ...f(c)], 'b').map(c => c.join(' ')).join('\n')}`,
  '.m3d and .mga': f => `channel 3d\nin ${N ** 3}\nout 4096\n\nformat lut\n\nvalues\tred\tgreen\tblue\n${rows(N, f, 'b').map((c, i) => i + ' ' + whole(c, 4095)).join('\n')}`,
  'Truelight .cub': f => `# Truelight Cube v2.0\n# iDims 3\n# oDims 3\n# width ${N} ${N} ${N}\n# lutLength 1024\n# InputLUT\n${curve(1024, c => c).map(c => f6(c.map(x => x * (N - 1)))).join('\n')}\n\n# Cube\n${rows(N, f, 'r').map(f6).join('\n')}\n# end`,
  'Common LUT Format': f => `<?xml version="1.0"?><ProcessList id="a" compCLFversion="3"><Description>LUT3D test</Description><Matrix inBitDepth="10i" outBitDepth="10i"><Array dim="3 3">1 0 0 0 1 0 0 0 1</Array></Matrix><Range inBitDepth="10i" outBitDepth="10i"><minInValue>0</minInValue><maxInValue>1023</maxInValue><minOutValue>0</minOutValue><maxOutValue>1023</maxOutValue></Range><LUT3D inBitDepth="10i" outBitDepth="12i" interpolation="tetrahedral"><Array dim="${N} ${N} ${N} 3">\n${rows(N, f, 'b').map(c => whole(c, 4095)).join('\n')}</Array></LUT3D></ProcessList>`
}
test('table formats: a known look comes back, and a neutral one changes nothing', () => {
  for (const [name, make] of Object.entries(FORMATS)) for (const f of [none, known]) {
    let l; try { l = Luts.open('some file', text(make(f))) } catch (e) { throw Error(name + ': ' + e.message) } const by = off(l.lut, f); assert.ok(by < (f === none ? .002 : .012), `${name}: ${by}`); assert.equal(l.log, '', name)
  }
})
test('curve formats', () => {
  const V = { '1D .cube': f => `LUT_1D_SIZE 1024\n${curve(1024, f).map(f6).join('\n')}`, '1D .csp': f => `CSPLUTV100\n1D\n${'2\n0 1\n0 1\n'.repeat(3)}1024\n${curve(1024, f).map(f6).join('\n')}`, '.spi1d': f => `Version 1\nFrom 0.0 1.0\nLength 1024\nComponents 3\n{\n${curve(1024, f).map(f6).join('\n')}\n}`, 'CLF 1D': f => `<ProcessList id="a"><LUT1D inBitDepth="32f" outBitDepth="16i"><Array dim="1024 3">${curve(1024, f).map(c => whole(c, 65535)).join('\n')}</Array></LUT1D></ProcessList>` }
  for (const [name, make] of Object.entries(V)) for (const f of [none, single]) assert.ok(off(Luts.open('x', text(make(f))).lut, f) < .012, name)
  const one = Luts.open('x', text(`Version 1\nFrom 0 1\nLength 2\nComponents 1\n{\n0.2\n0.8\n}`)).lut; assert.ok(off(one, c => c.map(x => .2 + .6 * x)) < 1e-5)
  const cdl = (s, o, p, sat) => Luts.open('x.cdl', text(`<ColorDecisionList xmlns="urn"><ColorDecision><ColorCorrection id="a"><SOPNode><Slope>${s}</Slope><Offset>${o}</Offset><Power>${p}</Power></SOPNode><SatNode><Saturation>${sat}</Saturation></SatNode></ColorCorrection></ColorDecision></ColorDecisionList>`)).lut
  assert.ok(off(cdl('1 1 1', '0 0 0', '1 1 1', 1), none) < 1e-6); assert.ok(off(cdl('.8 .9 1', '.1 0 0', '1 1 1.2', 1), ([r, g, b]) => [.8 * r + .1, .9 * g, b ** 1.2]) < .01)
})
test('red and blue the wrong way round are noticed where a format does not say', () => { for (const f of [none, known]) assert.ok(off(Luts.open('x', text(rows(N, f, 'b').map(f6).join('\n'))).lut, f) < .012) })

test('LUTs drawn as pictures', () => {
  const draw = (w, h, n, where, f) => { const data = new Float32Array(3 * w * h); for (let b = 0; b < n; b++) for (let g = 0; g < n; g++) for (let r = 0; r < n; r++) { const [x, y] = where(r, g, b); data.set(f([r, g, b].map(v => v / (n - 1))).map(v => Math.round(255 * v) / 255), 3 * (y * w + x)) } return { width: w, height: h, data } }
  const grey = c => Array(3).fill(.3 * c[0] + .59 * c[1] + .11 * c[2])
  for (const f of [none, known, grey]) for (const [name, w, h, n, where] of [
    ['Hald 8', 512, 512, 64, (r, g, b) => { const i = r + 64 * (g + 64 * b); return [i % 512, i / 512 | 0] }], ['Hald 4', 64, 64, 16, (r, g, b) => { const i = r + 16 * (g + 16 * b); return [i % 64, i / 64 | 0] }], ['tiles', 512, 512, 64, (r, g, b) => [b % 8 * 64 + r, (b >> 3) * 64 + g]],
    ['tiles upside down', 512, 512, 64, (r, g, b) => [b % 8 * 64 + r, 511 - (b >> 3) * 64 - g]], ['strip', 1024, 32, 32, (r, g, b) => [32 * b + r, g]], ['strip upside down', 256, 16, 16, (r, g, b) => [16 * b + r, 15 - g]], ['tall strip', 32, 1024, 32, (r, g, b) => [r, 32 * b + g]]
  ]) { const lut = Luts.picture(draw(w, h, n, where, f)); assert.ok(lut && off(lut, f) < .015, name + ' ' + (lut && off(lut, f))) }
  let s = 5; const noise = { width: 512, height: 512, data: Float32Array.from({ length: 786432 }, (_, i) => { s = s * 48271 % 2147483647; return .5 + .3 * Math.sin((i / 3 % 512) / 60) * Math.cos(i / 1536 / 50) + .1 * s / 2147483647 }) }; assert.equal(Luts.picture(noise), null)
  // The same as a TIFF with 16 bits, plain and packed.
  for (const packed of [false, true]) for (const f of [none, known]) {
    const p = draw(64, 64, 16, (r, g, b) => { const i = r + 16 * (g + 16 * b); return [i % 64, i / 64 | 0] }, f), raw = Buffer.alloc(6 * 4096)
    for (let i = 0; i < p.data.length; i++) { let v = Math.round(65535 * p.data[i]); if (packed && i % 192 > 2) v = v - Math.round(65535 * p.data[i - 3]) & 65535; raw.writeUInt16LE(v, 2 * i) }
    const strip = packed ? zlib.deflateSync(raw) : raw
    assert.ok(off(Luts.open('hald.tif', tiff([[256, 4, [64]], [257, 4, [64]], [258, 3, [16, 16, 16]], [259, 3, [packed ? 8 : 1]], [273, 4, ['strip']], [277, 3, [3]], [278, 4, [64]], [279, 4, [strip.length]], [317, 3, [packed ? 2 : 1]]], strip)).lut, f) < .015)
  }
})
/** A TIFF, or a camera profile, which is built the same way. */
function tiff(entries, strip = Buffer.alloc(0), head = 'II*\0') {
  const SIZE = { 2: 1, 3: 2, 4: 4, 11: 4 }, parts = []; let end = 8 + 2 + 12 * entries.length + 4; const ifd = Buffer.alloc(end - 8); ifd.writeUInt16LE(entries.length, 0)
  const put = b => { const p = end; parts.push(b); end += b.length; return p }, where = put(strip)
  entries.forEach(([tag, type, v], i) => {
    const list = type === 2 ? [...Buffer.from(v + '\0')] : v.map(x => x === 'strip' ? where : x), b = Buffer.alloc(Math.max(4, SIZE[type] * list.length)); list.forEach((x, k) => type === 2 ? b.writeUInt8(x, k) : type === 3 ? b.writeUInt16LE(x, 2 * k) : type === 4 ? b.writeUInt32LE(x, 4 * k) : b.writeFloatLE(x, 4 * k))
    const o = 2 + 12 * i; ifd.writeUInt16LE(tag, o); ifd.writeUInt16LE(type, o + 2); ifd.writeUInt32LE(list.length, o + 4); if (b.length > 4) ifd.writeUInt32LE(put(b), o + 8); else b.copy(ifd, o + 8)
  })
  const start = Buffer.alloc(8); start.write(head, 'latin1'); start.writeUInt32LE(8, 4); return new Uint8Array(Buffer.concat([start, ifd, ...parts]))
}
test('unpacking', () => { let s = 9; const r = () => (s = s * 48271 % 2147483647) / 2147483647; for (const [n, k] of [[10, 9], [70000, 3], [200000, 250]]) for (const level of [0, 1, 9]) { const b = Buffer.from(Array.from({ length: n }, () => r() * k | 0)); assert.ok(Buffer.from(Luts.inflate(new Uint8Array(zlib.deflateSync(b, { level })))).equals(b)) } assert.ok(Buffer.from(Luts.inflate(new Uint8Array(zlib.deflateSync(Buffer.from('aab'.repeat(9)), { strategy: zlib.constants.Z_FIXED })))).equals(Buffer.from('aab'.repeat(9)))) })

// ---- Adobe ----
const ALPHABET = '0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ.-:+=^!/*?`\'|()[]{}@%$#', escape = t => t.replace(/&/g, '&amp;').replace(/'/g, '&apos;')
function packed(raw) { const size = Buffer.alloc(4); size.writeUInt32LE(raw.length); const b = Buffer.concat([size, zlib.deflateSync(raw)]); let o = ''; for (let i = 0; i < b.length; i += 4) { const k = Math.min(4, b.length - i); let v = 0; for (let j = 0; j < k; j++) v += b[i + j] * 256 ** j; for (let j = 0; j <= k; j++) { o += ALPHABET[v % 85]; v = Math.floor(v / 85) } } return escape(o) }
function rgbTable(n, f, primaries, gamma) { const b = Buffer.alloc(16 + 6 * n ** 3 + 28); [1, 1, 3, n].forEach((x, i) => b.writeUInt32LE(x, 4 * i)); let p = 16; for (let r = 0; r < n; r++) for (let g = 0; g < n; g++) for (let u = 0; u < n; u++) f([r, g, u].map(x => x / (n - 1))).forEach((x, k) => { b.writeUInt16LE(Math.round(65535 * E.clamp(x)) - Math.floor(([r, g, u][k] * 65535 + (n - 1 >> 1)) / (n - 1)) & 65535, p); p += 2 }); [primaries, gamma, 0].forEach((x, i) => b.writeUInt32LE(x, p + 4 * i)); b.writeDoubleLE(0, p + 12); b.writeDoubleLE(2, p + 20); return packed(b) }
const xmp = (facts, inside = '') => text(`<x:xmpmeta xmlns:x="adobe:ns:meta/"><rdf:RDF><rdf:Description rdf:about="" xmlns:crs="http://ns.adobe.com/camera-raw-settings/1.0/" ${Object.entries(facts).map(([k, v]) => `crs:${k}="${v}"`).join('\n')}><crs:Name><rdf:Alt><rdf:li xml:lang="x-default">Test &amp; look</rdf:li></rdf:Alt></crs:Name>${inside}</rdf:Description></rdf:RDF></x:xmpmeta>`)
test('Adobe creative profiles', () => {
  for (const f of [none, known]) { const l = Luts.open('a.xmp', xmp({ PresetType: 'Look', RGBTable: 'AB12', Table_AB12: rgbTable(32, f, 0, 1) })); assert.ok(off(l.lut, f) < .012, 'sRGB ' + off(l.lut, f)); assert.equal(l.name, 'Test & look') }
  // In ProPhoto, with its own brightness steps: neutral stays neutral, and a red lift stays red.
  for (let p = 1; p < 5; p++) for (let g = 0; g < 5; g++) assert.ok(off(Luts.open('a.xmp', xmp({ RGBTable: 'A', Table_A: rgbTable(16, none, p, g) })).lut, none) < .012, `space ${p} steps ${g}`)
  const red = Luts.open('a.xmp', xmp({ RGBTable: 'A', Table_A: rgbTable(32, ([r, g, b]) => [Math.min(1, r * 1.1), g, b], 2, 2) })).lut, c = E.sample(red, [.5, .5, .5]); assert.ok(c[0] > .52 && c[0] > c[1] + .04 && c[0] > c[2] + .02, c.join())
  const half = Luts.open('a.xmp', xmp({ RGBTable: 'A', RGBTableAmount: '0.5', Table_A: rgbTable(32, known, 0, 1) })).lut; assert.ok(off(half, c => known(c).map((x, i) => (x + c[i]) / 2)) < .02)
  assert.throws(() => Luts.open('a.xmp', xmp({ RGBTable: 'A', Table_A: 'abcdefghijklmnopq' })), /damaged/)
})
/** A table over hue, saturation and brightness. */
const hsv = (h, s, v, f) => { const o = []; for (let k = 0; k < v; k++) for (let i = 0; i < h; i++) for (let j = 0; j < s; j++) o.push(...f(360 * i / h, j / (s - 1), v > 1 ? k / (v - 1) : 1)); return o }
test('Adobe camera profiles and look tables', () => {
  const dcp = (f, curve) => Luts.open('a.dcp', tiff([[50708, 2, 'Sony ILCE-7'], [50936, 2, 'Camera Test'], ...(curve ? [[50940, 11, curve]] : []), ...(f ? [[50981, 4, [36, 8, 4]], [50982, 11, hsv(36, 8, 4, f)]] : [])], undefined, 'IIRC'))
  assert.ok(off(dcp(() => [0, 1, 1]).lut, none) < .015, 'neutral ' + off(dcp(() => [0, 1, 1]).lut, none))
  const turned = E.sample(dcp(() => [40, 1, 1]).lut, [.7, .2, .2]); assert.ok(turned[1] > turned[2] + .15, 'red turns towards yellow, not blue: ' + turned)
  const pale = E.sample(dcp(() => [0, .3, 1]).lut, [.7, .2, .2]); assert.ok(pale[0] - pale[1] < .35 && pale[0] > pale[1]); assert.match(dcp(() => [0, 1, 1]).note, /Sony ILCE-7/)
  const flat = dcp(null, [0, 0, 1, 1]).lut; assert.ok(E.sample(flat, [.7, .7, .7])[1] < .62); assert.throws(() => dcp(null, null), /holds no look/)
  const n = 36 * 8 * 2, b = Buffer.alloc(24 + 12 * n); [0, 1, 36, 8, 2].forEach((x, i) => b.writeUInt32LE(x, 4 * i)); hsv(36, 8, 2, () => [40, 1, 1]).forEach((x, i) => b.writeFloatLE(x, 20 + 4 * i))
  const l = E.sample(Luts.open('a.xmp', xmp({ LookTable: 'C', Table_C: packed(b) })).lut, [.7, .2, .2]); assert.ok(l.every((x, i) => Math.abs(x - turned[i]) < .02), l + ' ' + turned)
})
test('Adobe presets', () => {
  const look = (facts, inside) => Luts.open('a.xmp', xmp({ ProcessVersion: '11.0', ...facts }, inside)), at = (l, ...c) => E.sample(l.lut, c), light = c => .3 * c[0] + .59 * c[1] + .11 * c[2]
  const points = (n, p) => `<crs:${n}><rdf:Seq>${p.map(x => `<rdf:li>${x}</rdf:li>`).join('')}</rdf:Seq></crs:${n}>`
  assert.ok(light(at(look({ Exposure2012: '+1.00' }), .4, .4, .4)) > .5); assert.ok(at(look({ Contrast2012: '+60' }), .2, .2, .2)[1] < .19 && at(look({ Contrast2012: '+60' }), .75, .75, .75)[1] > .76)
  assert.ok(at(look({ Shadows2012: '+80' }), .2, .2, .2)[1] > .23); assert.ok(at(look({ Highlights2012: '-80' }), .85, .85, .85)[1] < .83); assert.ok(at(look({ Blacks2012: '-60' }), .03, .03, .03)[1] < .01)
  const warm = at(look({ IncrementalTemperature: '+40' }), .5, .5, .5); assert.ok(warm[0] > warm[2] + .05); const magenta = at(look({ IncrementalTint: '+60' }), .5, .5, .5); assert.ok(magenta[1] < magenta[0] && magenta[1] < magenta[2])
  const orange = at(look({ HueAdjustmentRed: '+100' }), .8, .15, .15), pink = at(look({ HueAdjustmentRed: '-100' }), .8, .15, .15); assert.ok(orange[1] > orange[2] + .1 && pink[2] > pink[1] + .1, orange + ' | ' + pink)
  const blue = at(look({ SaturationAdjustmentBlue: '-100' }), .2, .3, .8); assert.ok(blue[2] - blue[0] < .45); assert.ok(at(look({ SaturationAdjustmentBlue: '-100' }), .8, .2, .2)[0] > .75)
  const grey = at(look({ ConvertToGrayscale: 'True', GrayMixerRed: '+50' }), .8, .2, .2); assert.ok(Math.abs(grey[0] - grey[2]) < .005 && grey[0] > at(look({ ConvertToGrayscale: 'True' }), .8, .2, .2)[0] + .02)
  const split = look({ SplitToningShadowHue: '220', SplitToningShadowSaturation: '60', SplitToningHighlightHue: '45', SplitToningHighlightSaturation: '60' }), dark = at(split, .2, .2, .2), bright = at(split, .8, .8, .8); assert.ok(dark[2] > dark[0] + .03 && bright[0] > bright[2] + .03)
  const s = look({}, points('ToneCurvePV2012', ['0, 30', '128, 128', '255, 240'])); assert.ok(Math.abs(at(s, 0, 0, 0)[0] - 30 / 255) < .01 && Math.abs(at(s, 1, 1, 1)[0] - 240 / 255) < .01)
  const cross = look({}, points('ToneCurvePV2012', ['0, 0', '255, 255']) + points('ToneCurvePV2012Red', ['0, 0', '128, 160', '255, 255'])); assert.ok(at(cross, .5, .5, .5)[0] > .6 && Math.abs(at(cross, .5, .5, .5)[2] - .5) < .01)
  const cal = at(look({ BlueHue: '-100' }), .2, .3, .8); assert.ok(cal[1] > .35, 'blue towards aqua ' + cal); const still = at(look({ BlueHue: '-100', RedSaturation: '50' }), .5, .5, .5); assert.ok(still.every(x => Math.abs(x - .5) < .01))
  const l = look({ Saturation: '-20', GrainAmount: '30', Clarity2012: '+10', Sharpness: '40', Temperature: '5200' }); assert.match(l.note, /Not taken over: grain, clarity, texture and dehaze, sharpening and noise reduction and the fixed white balance/); assert.equal(l.name, 'Test & look')
  assert.throws(() => look({ GrainAmount: '30' }), /what a LUT cannot do: grain/); assert.throws(() => look({}), /no colour settings/)
  // A preset that brings its profile along, at half strength.
  const inside = look({}, `<crs:Look><rdf:Description crs:Name="Film" crs:Amount="0.5"><crs:Parameters><rdf:Description crs:RGBTable="A" crs:Table_A="${rgbTable(32, known, 0, 1)}"/></crs:Parameters></rdf:Description></crs:Look>`); assert.ok(off(inside.lut, c => known(c).map((x, i) => (x + c[i]) / 2)) < .02)
  assert.match(look({ Saturation: '10' }, '<crs:Look crs:Name="Modern 04" crs:Amount="1"></crs:Look>').note, /the profile Modern 04, which is not in the file/)
  const old = Luts.open('a.lrtemplate', text('s = {\n\tid = "A",\n\tinternalName = "Old film",\n\ttitle = "Old film",\n\ttype = "Develop",\n\tvalue = {\n\t\tsettings = {\n\t\t\tContrast2012 = 0,\n\t\t\tSaturation = -100,\n\t\t\tToneCurvePV2012 = {\n\t\t\t\t0,\n\t\t\t\t40,\n\t\t\t\t255,\n\t\t\t\t255,\n\t\t\t},\n\t\t},\n\t\tuuid = "B",\n\t},\n\tversion = 0,\n}')); assert.equal(old.name, 'Old film'); const o = at(old, 0, 0, 0), q = at(old, .8, .2, .2); assert.ok(Math.abs(o[0] - 40 / 255) < .01 && Math.abs(q[0] - q[2]) < .02)
})
test('LUTs made for flat log footage are noticed and converted', () => {
  for (const [kind, { space, curve: log }] of Object.entries(Luts.LOGS)) {
    // A plain conversion from the flat footage to normal video. After adapting, a photo should come out about as it went in.
    const M = Luts.between2(space, 'srgb'), back = v => { let a = 0, b = 60; for (let i = 0; i < 50; i++) { const m = (a + b) / 2; if (log(m) < v) a = m; else b = m } return a }
    const lut = E.makeLut(65, c => { const x = c.map(back); return [0, 1, 2].map(i => E.toDisplay(E.clamp(M[i][0] * x[0] + M[i][1] * x[1] + M[i][2] * x[2]))) })
    assert.equal(Luts.logOf(lut, `Film ${kind} to Rec709.cube`), kind); const good = Luts.adapt(lut, kind); let m = 0; for (const c of [[.2, .2, .2], [.5, .5, .5], [.8, .8, .8], [.7, .4, .3], [.3, .5, .7], [.4, .6, .3]]) m = Math.max(m, ...E.sample(good, c).map((x, i) => Math.abs(x - c[i]))); assert.ok(m < .05, kind + ' ' + m)
  }
  const gold = Looks.read(fs.readFileSync(path.join(__dirname, '../gold200.look.json'), 'utf8')).lut; assert.equal(Luts.logOf(gold, 'Kodak Gold 200'), ''); assert.equal(Luts.logOf(gold, 'catalogue'), ''); assert.equal(Luts.logOf(E.identity(33), 'S-Log3'), '')
  const strong = E.neutral(); strong.contrast = 100; assert.equal(Luts.logOf(E.compose(null, 1, strong), 'Punchy'), '')
  const l = Looks.create({ lut: gold, log: 'V-Log' }); Looks.adapt(l, true); assert.notEqual(l.lut, gold); const again = Looks.read(Looks.write(l)); assert.equal(again.log, 'V-Log'); Looks.adapt(again, false); assert.ok(off(again.lut, c => E.sample(gold, c)) < 1e-4 && !again.raw)
})
test('files that cannot be used say why', () => {
  for (const [name, b, why] of [['a.zip', text('PK\x03\x04abc'), /Unpack/], ['a.icc', text(' '.repeat(36) + 'acsp'), /screen, printer or camera/], ['a.cube', text('LUT_3D_SIZE 3\n0 0 0'), /incomplete/], ['a.txt', text('hello'), /does not know/], ['a.bin', new Uint8Array(500), /does not know/], ['a.look', text('<look><shaders/></look>'), /no LUT/], ['a.clf', text('<ProcessList><Log inBitDepth="32f"><LogParams/></Log></ProcessList>'), /cannot read/], ['a', new Uint8Array(), /does not know/]]) assert.throws(() => Luts.open(name, b), why, name)
  for (const [name, make] of Object.entries(FORMATS)) assert.throws(() => Luts.open('x', text(make(known).slice(0, 9000))), Error, name)
})
