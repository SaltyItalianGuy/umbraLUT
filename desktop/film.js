// Umbra Studio. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
// Film grain and halation for Studio. Gives the same bytes as film.h does on the camera. docs/GRAIN-AND-HALATION.md describes it.
// In Studio it is a function, so the workers get it too. Everything between that line and the last two is the file from the camera's side.
const FilmCode = () => {
const TW = 512, TH = 512, LEVELS = 64, CELL = 16, AT = 4864
/** Ranges and starting values of the settings. grain: 0.1 levels, 0 to 250. size, glow, radius: 0 to 250. colour, level: 0 to 100. dark, light: percent, 0 to 200. */
const NONE = { grain: 0, size: 40, colour: 0, dark: 70, light: 40, glow: 0, radius: 25, level: 75, tint: [255, 60, 15] }
const ORDER = ['grain', 'size', 'colour', 'dark', 'light', 'glow', 'radius', 'level'], MAX = [250, 250, 100, 200, 200, 250, 250, 100]
/** Where realistic ends, for a mark on the slider. For level it ends below the mark, for the others above it. */
const REAL = { grain: 70, size: 60, colour: 50, dark: 100, light: 70, glow: 60, radius: 40, level: 60 }
const has = s => !!s && (s.grain > 0 || s.glow > 0)
/** The 16 bytes for an ALT2 file. Put them at AT before its checksum at byte 12 is made; the .ALR needs the new checksum too. */
function toBytes(s) {
  const out = new Uint8Array(16); if (!has(s)) return out
  out.set([70, 76, 77, 49]); ORDER.forEach((k, i) => out[4 + i] = Math.max(0, Math.min(MAX[i], Math.round(s[k])))); out.set(s.tint, 12)
  return out
}
function fromBytes(b) {
  if (b[0] !== 70 || b[1] !== 76 || b[2] !== 77 || b[3] !== 49 || ORDER.some((_, i) => b[4 + i] > MAX[i])) return null
  const s = { tint: [b[12], b[13], b[14]] }; ORDER.forEach((k, i) => s[k] = b[4 + i]); return s
}
const lin = y => Math.pow(y / 255, 2.2), enc = l => l >= 1 ? 255 : 255 * Math.pow(l, 1 / 2.2)
function share(s, y) { let x = y < 112 ? 1 - y / 112 : (y - 112) / 143; const e = (y < 112 ? s.dark : s.light) / 100; x = x * x * (3 - 2 * x); return 1 + (e - 1) * x }
const int8 = x => { const v = Math.floor(x + .5); return v < -127 ? -127 : v > 127 ? 127 : v }
/** Everything made once per look. Takes a moment, because of the grain: keep it while size and colour stay the same (pass it as last). */
function prepare(s, last) {
  const f = { size: s.size, colour: s.colour, grain: s.grain > 0, tinted: s.grain > 0 && s.colour > 0, glow: s.glow > 0, amp: new Uint8Array(256), add: new Uint32Array(LEVELS * 256), bright: new Uint16Array(256) }
  if (last && last.tile && last.size === s.size && last.colour === s.colour) { f.tile = last.tile; f.tint = last.tint } else tiles(f)
  for (let y = 0; y < 256; y++) {
    let a = share(s, y) * s.grain * .1; const edge = (y < 255 - y ? y : 255 - y) / (2.5 * (a > .1 ? a : .1)); if (edge < 1) a *= edge
    f.amp[y ^ 128] = Math.min(255, Math.floor(8 * a + .5))
  }
  const k = .6 * s.glow / 100, from = lin(128 + 1.2 * s.level), e = Array.from({ length: 256 }, (_, x) => { const v = (lin(x) - from) / (lin(253) - from); return v < 0 ? 0 : v > 1 ? 1 : v })
  e.forEach((v, x) => f.bright[x] = Math.floor(32767 * v + .5))
  f.twice = false
  for (const m of [1, .5]) { // a second time with halves, added twice, when a change does not fit in a signed byte
    let most = 0
    for (let i = 0; i < LEVELS; i++) for (let y = 0; y < 256; y++) {
      const h = k * i * i / ((LEVELS - 1) * (LEVELS - 1)) * (1 - e[y]), l = lin(y), R = enc(l + h * s.tint[0] / 255), G = enc(l + h * s.tint[1] / 255), B = enc(l + h * s.tint[2] / 255), Y = .299 * R + .587 * G + .114 * B, u = .564334 * (B - Y), v = .713267 * (R - Y), d = int8((Y - y) * m) & 255
      most = Math.max(most, Y - y, Math.abs(u), Math.abs(v)); f.add[i * 256 + y] = int8(u * m) & 255 | d << 8 | (int8(v * m) & 255) << 16 | d << 24
    }
    if (most < 129) break
    f.twice = true
  }
  f.keep = Math.floor(32768 * Math.exp(-1.6 * CELL / (10 + 1.5 * s.radius)) + .5)
  return f
}
function noise(W, size, r) {
  const H = TH, sd = .35 + .0125 * size, n = Math.min(11, Math.ceil(3 * sd)), k = [], t = new Int32Array(W * H), u = new Int32Array(W * H); let sum = 0
  for (let i = 0; i <= n; i++) k[i] = Math.floor(256 * Math.exp(-i * i / (2 * sd * sd)) + .5)
  for (let i = 0; i < W * H; i++) { r ^= r << 13; r ^= r >>> 17; r ^= r << 5; t[i] = (r & 255) + (r >> 8 & 255) + (r >> 16 & 255) + (r >>> 24) - 510 }
  for (let y = 0; y < H; y++) for (let x = 0; x < W; x++) { let s = t[y * W + x] * k[0]; for (let i = 1; i <= n; i++) s += (t[y * W + (x + i & W - 1)] + t[y * W + (x - i & W - 1)]) * k[i]; u[y * W + x] = s >> 6 }
  for (let y = 0; y < H; y++) for (let x = 0; x < W; x++) { let s = u[y * W + x] * k[0]; for (let i = 1; i <= n; i++) s += (u[(y + i & H - 1) * W + x] + u[(y - i & H - 1) * W + x]) * k[i]; s >>= 6; t[y * W + x] = s; sum += s * s }
  const m = 32 / Math.sqrt(sum / (W * H))
  for (let i = 0; i < W * H; i++) { const v = Math.floor(t[i] * m + .5); t[i] = v < -127 ? -127 : v > 127 ? 127 : v }
  return t
}
function tiles(f) {
  let t = noise(2 * TW, f.size, 0x9e3779b9 | 0)
  f.tile = new Int32Array(TW * TH); for (let i = 0; i < TW * TH; i++) f.tile[i] = (t[2 * i + 1] << 16) + t[2 * i]
  t = noise(TW, f.size, 0x2545f491); for (let i = 0; i < TW * TH; i++) t[i] = Math.floor(t[i] * .0095 * f.colour + .5)
  f.tint = new Int32Array(TW * TH)
  for (let y = 0; y < TH; y++) for (let x = 0; x < TW; x++) f.tint[y * TW + x] = (t[(y + 256 & TH - 1) * TW + (x + 221 & TW - 1)] << 16) + t[(y + 91 & TH - 1) * TW + (x + 45 & TW - 1)]
}
/** The glow of a whole photo before the look. row(y) gives the bytes U Y0 V Y1 of a row, asked for rows 2, 6, 10 ... Null when there is none. */
function glowMap(f, row, pairs, rows) {
  if (!f.glow) return null
  const w = Math.floor(pairs / 8) + 1, h = Math.floor((rows + 15) / 16) + 1, map = new Uint32Array(w * h), t = new Int32Array(w * h), a = 32768 - f.keep; let any = 0
  for (let y = 2; y < rows; y += 4) {
    const d = row(y), at = (y >> 4) * w
    for (let c = 0; c * 8 < pairs; c++) {
      let s = 0; const n = Math.min(8, pairs - c * 8)
      for (let i = 0; i < n; i++) { const p = 4 * (c * 8 + i), r = d[p + 1] + (d[p + 2] - 128 >> 1); s += f.bright[r < 0 ? 0 : r > 255 ? 255 : r] }
      map[at + c] += n < 8 ? Math.floor(s * 8 / n) : s
    }
  }
  for (let y = 0; y < h; y++) map[y * w + w - 1] = map[y * w + w - 2]
  map.copyWithin((h - 1) * w, (h - 2) * w, (h - 1) * w)
  for (let i = 0; i < w * h; i++) { any |= map[i]; t[i] = map[i] >>> 5 }
  if (!any) return null
  for (let pass = 0; pass < 2; pass++) {
    for (let y = 0; y < h; y++) { const o = y * w; let s = t[o]; for (let x = 1; x < w; x++) t[o + x] = s += (t[o + x] - s) * a >> 15; for (let x = w - 2; x >= 0; x--) t[o + x] = s += (t[o + x] - s) * a >> 15 }
    for (let i = w; i < w * h; i++) t[i] = t[i - w] + ((t[i] - t[i - w]) * a >> 15)
    for (let y = h - 2; y >= 0; y--) for (let i = y * w; i < y * w + w; i++) t[i] = t[i + w] + ((t[i] - t[i + w]) * a >> 15)
  }
  any = 0
  for (let i = 0; i < w * h; i++) { const v = Math.floor((LEVELS - 1) * 256 * Math.sqrt(t[i] / 32767)); map[i] = v < 128 ? 0 : v; any |= map[i] }
  return any ? { map, w, h } : null
}
const fit = x => x < 0 ? 0 : x > 255 ? 255 : x
/** Before the look: d holds pairs from pair 0 of the photo's row on. noise: the blue noise of engine.js, 64 x 64 x 4 values of 0 to 15. */
function glowRow(f, g, d, row, noise) {
  const y = row - 8, c = y >> 4, q = y & 15, { map, w, h } = g, A = Math.max(0, Math.min(h - 1, c)) * w, B = Math.max(0, Math.min(h - 1, c + 1)) * w, at = x => map[A + x] * (16 - q) + map[B + x] * q >> 4, from = (row & 63) << 6
  for (let k = 0; 4 * k < d.length; k += 8) {
    const i = k >> 3, x0 = at(i > 0 ? i - 1 : 0), x1 = at(i), x2 = at(i + 1); if (!(x0 | x1 | x2)) continue
    let s = x1 - x0, v = 8 * (x0 + x1) + s
    for (let j = 0; j < 8; j++) {
      if (j === 4) { s = x2 - x1; v = 16 * x1 + s }
      const p = 4 * (k + j), l = (v >> 4) + (noise[(from | k + j & 63) << 2 | 2] << 4) >> 8 << 8, a = f.add[l + d[p + 1]], b = f.add[l + d[p + 3]]; v += 2 * s
      const n = f.twice ? 2 : 1
      d[p] = fit(d[p] + n * (a << 24 >> 24)); d[p + 1] = fit(d[p + 1] + n * (a << 16 >> 24)); d[p + 2] = fit(d[p + 2] + n * (a << 8 >> 24)); d[p + 3] = fit(d[p + 3] + n * (b >> 24))
    }
  }
}
/** After the look. first: the pair of the photo that d starts with. seed: the camera takes another one per photo, Studio 0. */
function grainRow(f, d, row, first = 0, seed = 0) {
  if (!f.grain) return
  const n = row + (seed >>> 16), at = (seed & 0xffff) * 8 + first, g = (n & TH - 1) * TW, c = (n & TH - 1) * TW
  for (let i = 0, k = at; i < d.length; i += 4, k++) {
    const a = f.amp[d[i + 1] ^ 128]; if (!a) continue
    let e = Math.imul(f.tile[g + (k & TW - 1)], a) + 0x00800080 | 0
    d[i + 1] = fit(d[i + 1] + (e << 16 >> 24)); d[i + 3] = fit(d[i + 3] + (e >> 24))
    if (f.tinted) { e = Math.imul(f.tint[c + (k & TW - 1)], a) + 0x00800080 | 0; d[i] = fit(d[i] + (e << 16 >> 24)); d[i + 2] = fit(d[i + 2] + (e >> 24)) }
  }
}
return { AT, NONE, MAX, REAL, has, toBytes, fromBytes, prepare, glowMap, glowRow, grainRow, share }
}
const Film = FilmCode()
if (typeof module !== 'undefined') module.exports = Film
