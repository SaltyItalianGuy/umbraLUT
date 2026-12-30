'use strict'
// Umbra Studio. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
/* A photo at its real size, graded and saved as the a7 does it. Runs in a worker, and in the tests.
   A photo is {width, height, pixels}: U Y0 V Y1 bytes, two pixels each, as in the camera (BT.601, full range). The width is even.
   turn is the Exif orientation. The camera grades before turning, so everything here is unturned until turned(). */
const PhotoCode = (Engine, Film) => {
const byte = v => v < 0 ? 0 : v > 255 ? 255 : v
// The a7's own JPEG tables at Extra fine and Fine, read from its photos. Colour is stored for every second pixel across (4:2:2).
const LUMA = [1, 1, 1, 2, 2, 4, 5, 7, 1, 1, 2, 2, 3, 4, 5, 7, 1, 2, 2, 2, 3, 4, 6, 8, 2, 2, 2, 3, 3, 5, 6, 8, 2, 3, 3, 3, 4, 5, 7, 9, 4, 4, 4, 5, 5, 7, 8, 10, 5, 5, 6, 6, 7, 8, 10, 12, 7, 7, 8, 8, 9, 10, 12, 14]
const CHROMA = [2, 2, 2, 3, 6, 12, 15, 15, 2, 2, 2, 3, 6, 12, 15, 15, 2, 2, 2, 4, 7, 13, 15, 15, 3, 3, 4, 5, 9, 15, 15, 15, 6, 6, 7, 9, 14, 15, 15, 15, 12, 12, 13, 15, 15, 15, 15, 15, 15, 15, 15, 15, 15, 15, 15, 15, 15, 15, 15, 15, 15, 15, 15, 15]

/** RGBA rows into the photo's own format. */
function pack(rgba, from, out, at, width) {
  for (let x = 0; x < width; x += 2, from += 8, at += 4) {
    const r = rgba[from], g = rgba[from + 1], b = rgba[from + 2], R = rgba[from + 4], G = rgba[from + 5], B = rgba[from + 6], y = .299 * r + .587 * g + .114 * b, Y = .299 * R + .587 * G + .114 * B
    out[at] = byte(Math.round(128 + (b + B - y - Y) / 3.544)); out[at + 1] = Math.round(y); out[at + 2] = byte(Math.round(128 + (r + R - y - Y) / 2.804)); out[at + 3] = Math.round(Y)
  }
}
/** Grain and halation of a look for one photo: { f, glow }, or null without any. last: what this returned before, to keep what still fits. */
function film(p, settings, last) {
  if (!Film.has(settings)) return null
  const key = JSON.stringify(settings), spot = [settings.level, settings.radius, settings.glow > 0].join(); if (last && last.key === key && last.p === p) return last
  const f = last && last.key === key ? last.f : Film.prepare(settings, last && last.f)
  return { key, spot, p, f, glow: last && last.p === p && last.spot === spot ? last.glow : Film.glowMap(f, y => p.pixels.subarray(2 * p.width * y, 2 * p.width * (y + 1)), p.width >> 1, p.height) }
}
/** One row from pixel x on, w pixels long, as the camera makes it: halation, the look, grain. */
function finish(p, table, film, d, y, x) {
  if (film && film.glow) {
    // The glow is worked out in groups of 16 pixels from the left edge.
    const from = x & ~15, line = 2 * p.width * y, part = x === from ? d : p.pixels.slice(line + 2 * from, line + 2 * x + d.length); glowPart(film, part, y, from); if (part !== d) d.set(part.subarray(2 * (x - from)))
  }
  if (table) Engine.cameraRow(table, d, y, x >> 1)
  if (film) Film.grainRow(film.f, d, y, x >> 1)
}
/** glowRow of film.js for a row that starts further right. from is a multiple of 16, and the noise repeats every 128 pixels. */
function glowPart({ f, glow: g }, d, y, from) {
  if (!from) return Film.glowRow(f, g, d, y, Engine.NOISE)
  const row = new Uint8Array(2 * from + d.length); row.set(d, 2 * from); Film.glowRow(f, g, row, y, Engine.NOISE); d.set(row.subarray(2 * from))
}
/** Rows y to y + h, graded when there is a table. */
function rows(p, table, y, h, x = 0, w = p.width, film = null) {
  const d = new Uint8Array(2 * w * h)
  for (let r = 0; r < h; r++) { const from = 2 * ((y + r) * p.width + x), row = d.subarray(2 * w * r, 2 * w * (r + 1)); row.set(p.pixels.subarray(from, from + 2 * w)); finish(p, table, film, row, y + r, x) }
  return d
}
/** The whole photo in blocks of cell x cell pixels, each the average of its finished pixels. Four pixels are one round of the
    camera's 4 x 2 pattern, so it leaves nothing behind, as in the photo itself when it is made smaller. */
function whole(p, table, cell, film = null) {
  const W = Math.floor(p.width / cell), H = Math.floor(p.height / cell), out = new Uint8ClampedArray(4 * W * H), sum = new Int32Array(3 * W + 3), row = new Uint8Array(2 * p.width), share = 1 / (cell * cell)
  for (let y = 0; y < H; y++) {
    sum.fill(0)
    for (let r = y * cell; r < (y + 1) * cell; r++) {
      row.set(p.pixels.subarray(2 * p.width * r, 2 * p.width * (r + 1))); finish(p, table, film, row, r, 0)
      for (let x = 0, i = 0, end = 2 * cell * W; i < end; x += 2, i += 4) {
        const u = row[i] - 128, v = row[i + 2] - 128, dr = 1.402 * v, dg = -.344136 * u - .714136 * v, db = 1.772 * u
        for (let k = 0; k < 2; k++) {
          const Y = row[i + 1 + 2 * k] + .5, o = 3 * ((x + k) / cell | 0), R = Y + dr, G = Y + dg, B = Y + db
          sum[o] += R < 0 ? 0 : R > 255 ? 255 : R; sum[o + 1] += G < 0 ? 0 : G > 255 ? 255 : G; sum[o + 2] += B < 0 ? 0 : B > 255 ? 255 : B
        }
      }
    }
    for (let x = 0, o = 4 * W * y; x < W; x++, o += 4) { out[o] = sum[3 * x] * share; out[o + 1] = sum[3 * x + 1] * share; out[o + 2] = sum[3 * x + 2] * share; out[o + 3] = 255 }
  }
  return { width: W, height: H, data: out }
}

// ---- Grain and halation on a picture that is already made smaller, while a slider moves ----
/** Halation before the look. The picture shows the photo from pixel x, y on, each of its pixels is cell x cell of them. */
function glowSmall({ f, glow: g }, img, x, y, cell) {
  if (!g) return img.data
  const { width: W, height: H } = img, out = new Uint8ClampedArray(img.data), { map, w, h } = g, s8 = v => v << 24 >> 24
  for (let j = 0, o = 0; j < H; j++) {
    const v = Math.max(0, (y + (j + .5) * cell) / 16 - .5), a = Math.min(h - 2, v | 0), q = Math.min(1, v - a), A = a * w, B = A + w
    for (let i = 0; i < W; i++, o += 4) {
      const u = Math.max(0, (x + (i + .5) * cell) / 16 - .5), c = Math.min(w - 2, u | 0), k = Math.min(1, u - c), L = ((map[A + c] * (1 - k) + map[A + c + 1] * k) * (1 - q) + (map[B + c] * (1 - k) + map[B + c + 1] * k) * q) / 256
      if (L <= 0) continue
      const l = Math.min(62, L | 0), t = L - l, Y = Math.round(.299 * out[o] + .587 * out[o + 1] + .114 * out[o + 2]), m = f.add[l << 8 | Y], n = f.add[l + 1 << 8 | Y], mix = k => (s8(m >> k) * (1 - t) + s8(n >> k) * t) * (f.twice ? 2 : 1), du = mix(0), dy = mix(8), dv = mix(16)
      out[o] += dy + 1.402 * dv; out[o + 1] += dy - .344136 * du - .714136 * dv; out[o + 2] += dy + 1.772 * du
    }
  }
  return out
}
/** Sums of cell neighbours in the grain's rows, starting at each of the 1024 pixels. what: 0 brightness, 1 U, 2 V. */
function sums(f, what, cell) {
  const rows = what ? f.tint.length >> 9 : 512, S = new Int16Array(1024 * rows), at = new Int16Array(1024)
  for (let r = 0; r < rows; r++) {
    for (let p = 0; p < 512; p++) { const t = (what ? f.tint : f.tile)[r << 9 | p], low = t << 16 >> 16, high = t - low >> 16; at[2 * p] = what === 2 ? high : low; at[2 * p + 1] = what === 1 ? low : high }
    for (let s = 0; s < 1024; s++) { let n = 0; for (let i = 0; i < cell; i++) n += at[s + i & 1023]; S[r << 10 | s] = n }
  }
  return S
}
/** Grain after the look: the average of the same grain that the finished photo gets. keep: an object of the caller, for what stays the same. */
function grainSmall({ f }, img, x, y, cell, keep) {
  if (!f.grain) return img.data
  if (keep.tile !== f.tile || keep.cell !== cell || keep.tint !== f.tint) Object.assign(keep, { tile: f.tile, tint: f.tint, cell, area: '', S: [0, ...(f.tinted ? [1, 2] : [])].map(k => sums(f, k, cell)) })
  const { width: W, height: H } = img, out = img.data, area = [x, y, W, H].join()
  if (keep.area !== area || keep.G.length !== keep.S.length) {
    keep.area = area; keep.G = keep.S.map(S => {
      const G = new Float32Array(W * H), last = (S.length >> 10) - 1
      for (let j = 0; j < H; j++) for (let r = 0; r < cell; r++) { const line = (y + j * cell + r & last) << 10; for (let i = 0, o = j * W; i < W; i++, o++) G[o] += S[line | x + i * cell & 1023] }
      const k = 1 / (256 * cell * cell); for (let i = 0; i < G.length; i++) G[i] *= k; return G
    })
  }
  const [G, U, V] = keep.G
  for (let i = 0, o = 0; o < out.length; i++, o += 4) {
    const a = f.amp[Math.round(.299 * out[o] + .587 * out[o + 1] + .114 * out[o + 2]) ^ 128], d = G[i] * a, u = U ? U[i] * a : 0, v = U ? V[i] * a : 0
    out[o] += d + 1.402 * v; out[o + 1] += d - .344136 * u - .714136 * v; out[o + 2] += d + 1.772 * u
  }
  return out
}

/** A photo file in the camera's own format, straight from the JPEG where possible, so nothing is rounded on the way.
    Other files, and photos with a colour profile, go through sRGB. */
async function open(file) {
  const bytes = new Uint8Array(await file.arrayBuffer()), about = facts(bytes)
  if (about.jpeg && !about.profile && typeof ImageDecoder !== 'undefined') try {
    const d = new ImageDecoder({ type: 'image/jpeg', data: bytes, preferAnimation: false }), f = (await d.decode()).image
    try {
      const w = f.codedWidth & ~1, h = f.codedHeight
      if (f.format === 'I422' && f.colorSpace.fullRange && f.colorSpace.matrix === 'smpte170m') {
        const raw = new Uint8Array(f.allocationSize()), [Y, U, V] = await f.copyTo(raw), pixels = new Uint8Array(2 * w * h)
        for (let y = 0, o = 0; y < h; y++) for (let x = 0, a = Y.offset + y * Y.stride, b = U.offset + y * U.stride, c = V.offset + y * V.stride; x < w; x += 2, o += 4) { pixels[o] = raw[b++]; pixels[o + 1] = raw[a++]; pixels[o + 2] = raw[c++]; pixels[o + 3] = raw[a++] }
        return { width: w, height: h, pixels, turn: about.turn, exact: true }
      }
    } finally { f.close(); d.close() }
  } catch { }
  const m = await createImageBitmap(file, { imageOrientation: 'none' }), w = m.width & ~1, h = m.height, c = new OffscreenCanvas(w, Math.min(h, 256)), x = c.getContext('2d', { willReadFrequently: true }), pixels = new Uint8Array(2 * w * h)
  for (let y = 0; y < h; y += 256) { const n = Math.min(256, h - y); x.clearRect(0, 0, w, 256); x.drawImage(m, 0, -y); const d = x.getImageData(0, 0, w, n).data; for (let r = 0; r < n; r++) pack(d, 4 * w * r, pixels, 2 * w * (y + r), w) }
  m.close(); return { width: w, height: h, pixels, turn: about.turn, exact: false }
}

// ---- JPEG: the part that changes the picture, and a small encoder that uses it ----
const COS = Float64Array.from({ length: 64 }, (_, i) => Math.cos((2 * (i & 7) + 1) * (i >> 3) * Math.PI / 16) * ((i >> 3) ? .5 : Math.SQRT1_2 / 2)) // [frequency * 8 + place]
const half = new Float64Array(64)
/** 8 x 8 values to whole-number steps of the table. */
function forward(b, table, out) {
  for (let y = 0; y < 8; y++) for (let f = 0; f < 8; f++) { let s = 0; for (let x = 0; x < 8; x++) s += b[8 * y + x] * COS[8 * f + x]; half[8 * y + f] = s }
  for (let f = 0; f < 8; f++) for (let g = 0; g < 8; g++) { let s = 0; for (let y = 0; y < 8; y++) s += half[8 * y + f] * COS[8 * g + y]; out[8 * g + f] = Math.round(s / table[8 * g + f]) }
}
function backward(q, table, b) {
  half.fill(0)
  for (let g = 0; g < 8; g++) for (let f = 0; f < 8; f++) { const v = q[8 * g + f] * table[8 * g + f]; if (v) for (let y = 0; y < 8; y++) half[8 * y + f] += v * COS[8 * g + y] }
  for (let y = 0; y < 8; y++) for (let x = 0; x < 8; x++) { let s = 0; for (let f = 0; f < 8; f++) s += half[8 * y + f] * COS[8 * f + x]; b[8 * y + x] = s }
}
const block = new Float64Array(64), steps = new Int32Array(64)
// Where the four parts of a 16 x 8 unit are in U Y0 V Y1 rows: first byte, bytes between values, and the table.
const PARTS = [[1, 2, LUMA], [17, 2, LUMA], [0, 4, CHROMA], [2, 4, CHROMA]]
function take(d, line, at, [first, gap], h, y) { for (let r = 0; r < 8; r++) { const o = at + first + line * Math.min(r, h - y - 1); for (let x = 0; x < 8; x++) block[8 * r + x] = d[Math.min(o + gap * x, line * (Math.min(y + r, h - 1) + 1) - (gap === 2 ? 1 : 4 - (first & 3)))] - 128 } }
/** What saving as JPEG and opening again does to w x h pixels. w is a multiple of 16. */
function throughJpeg(d, w, h) {
  const line = 2 * w, out = new Uint8Array(d.length)
  for (let y = 0; y < h; y += 8) for (let x = 0; x < w; x += 16) for (const part of PARTS) {
    const at = line * y + 2 * x; take(d, line, at, part, h, y); forward(block, part[2], steps); backward(steps, part[2], block)
    for (let r = 0; r < 8 && y + r < h; r++) for (let c = 0, o = at + part[0] + line * r; c < 8; c++, o += part[1]) out[o] = byte(Math.round(block[8 * r + c] + 128))
  }
  return out
}
/** A piece of the saved photo at 100%: exactly its pixels, as an image viewer shows them. */
function region(p, table, x, y, w, h, film = null) {
  const X = Math.max(0, x - 2) & ~15, Y = y & ~7, W = Math.min(p.width, Math.ceil((x + w + 2) / 16) * 16) - X, H = Math.min(p.height, Math.ceil((y + h) / 8) * 8) - Y
  let d = rows(p, table, Y, H, X, W, film)
  if (table) d = throughJpeg(d, W, H) // the plain photo has been through it already
  const out = new Uint8ClampedArray(4 * w * h), line = 2 * W
  for (let r = 0, o = 0; r < h; r++) for (let c = 0; c < w; c++, o += 4) {
    // Colour between two stored values is blended 3 to 1, as image viewers do.
    const px = x - X + c, row = line * (y - Y + r), i = row + 4 * (px >> 1), j = px & 1 ? Math.min(i + 4, row + line - 4) : Math.max(i - 4, row), n = 1 + (px & 1)
    const L = d[row + 2 * px + 1], u = (3 * d[i] + d[j] + n >> 2) - 128, v = (3 * d[i + 2] + d[j + 2] + n >> 2) - 128
    out[o] = L + 1.402 * v; out[o + 1] = L - .344136 * u - .714136 * v; out[o + 2] = L + 1.772 * u; out[o + 3] = 255
  }
  return { width: w, height: h, data: out }
}
const ZIGZAG = [0, 1, 8, 16, 9, 2, 3, 10, 17, 24, 32, 25, 18, 11, 4, 5, 12, 19, 26, 33, 40, 48, 41, 34, 27, 20, 13, 6, 7, 14, 21, 28, 35, 42, 49, 56, 57, 50, 43, 36, 29, 22, 15, 23, 30, 37, 44, 51, 58, 59, 52, 45, 38, 31, 39, 46, 53, 60, 61, 54, 47, 55, 62, 63]
const hex = t => Uint8Array.from(t.match(/../g), v => parseInt(v, 16))
// The standard code tables of the JPEG format: how many codes of each length, then their values. DC and AC, brightness and colour.
const CODES = [
  ['00010501010101010100000000000000', '000102030405060708090a0b'],
  ['00020103030204030505040400000 17d'.replace(' ', ''), '01020300041105122131410613516107227114328191a1082342b1c11552d1f02433627282090a161718191a25262728292a3435363738393a434445464748494a535455565758595a636465666768696a737475767778797a838485868788898a92939495969798999aa2a3a4a5a6a7a8a9aab2b3b4b5b6b7b8b9bac2c3c4c5c6c7c8c9cad2d3d4d5d6d7d8d9dae1e2e3e4e5e6e7e8e9eaf1f2f3f4f5f6f7f8f9fa'],
  ['00030101010101010101010000000000', '000102030405060708090a0b'],
  ['00020102040403040705040400010277', '0001020311040521310612415107617113223281081442 91a1b1c109233352f0156272d10a162434e125f11718191a262728292a35363738393a434445464748494a535455565758595a636465666768696a737475767778797a82838485868788898a92939495969798999aa2a3a4a5a6a7a8a9aab2b3b4b5b6b7b8b9bac2c3c4c5c6c7c8c9cad2d3d4d5d6d7d8d9dae2e3e4e5e6e7e8e9eaf2f3f4f5f6f7f8f9fa'.replace(' ', '')]
].map(([n, v]) => { const count = hex(n), values = hex(v), size = new Uint8Array(256), code = new Uint16Array(256); let c = 0, i = 0; for (let l = 0; l < 16; l++, c <<= 1) for (let k = 0; k < count[l]; k++, c++, i++) { size[values[i]] = l + 1; code[values[i]] = c } return { count, values, size, code } })
/** The photo as a JPEG file with the a7's compression. */
function encode(p, table, turn = 1, film = null) {
  let out = new Uint8Array(1 << 22), n = 0, bits = 0, held = 0
  const room = k => { if (n + k > out.length) { const b = new Uint8Array(2 * out.length + k); b.set(out); out = b } }, add = (...b) => { room(b.length); for (const v of b) out[n++] = v }, two = v => [v >> 8, v & 255]
  const put = (code, size) => { held = held << size | code; bits += size; while (bits >= 8) { const b = held >> bits - 8 & 255; out[n++] = b; if (b === 255) out[n++] = 0; bits -= 8 } held &= (1 << bits) - 1 }
  add(255, 216, 255, 224, 0, 16, 74, 70, 73, 70, 0, 1, 1, 1, 1, 94, 1, 94, 0, 0)
  if (turn > 1) add(255, 225, 0, 34, 69, 120, 105, 102, 0, 0, 77, 77, 0, 42, 0, 0, 0, 8, 0, 1, 1, 18, 0, 3, 0, 0, 0, 1, 0, turn, 0, 0, 0, 0, 0, 0)
  for (const [i, t] of [LUMA, CHROMA].entries()) add(255, 219, 0, 67, i, ...ZIGZAG.map(z => t[z]))
  add(255, 192, 0, 17, 8, ...two(p.height), ...two(p.width), 3, 1, 33, 0, 2, 17, 1, 3, 17, 1)
  for (const [i, c] of CODES.entries()) add(255, 196, ...two(19 + c.values.length), [0, 16, 1, 17][i], ...c.count, ...c.values)
  add(255, 218, 0, 12, 3, 1, 0, 2, 17, 3, 17, 0, 63, 0)
  const last = [0, 0, 0], W = Math.ceil(p.width / 16) * 16
  for (let y = 0; y < p.height; y += 8) {
    const h = Math.min(8, p.height - y), d = rows(p, table, y, h, 0, p.width, film), line = 2 * p.width
    for (let x = 0; x < W; x += 16) PARTS.forEach((part, k) => {
      take(d, line, 2 * x, part, h, 0); forward(block, part[2], steps); room(512)
      const who = k < 2 ? 0 : k - 1, dc = CODES[who ? 2 : 0], ac = CODES[who ? 3 : 1], send = (v, table, run) => { const s = v ? 32 - Math.clz32(Math.abs(v)) : 0, c = run << 4 | s; put(table.code[c], table.size[c]); if (s) put(v < 0 ? v + (1 << s) - 1 : v, s) }
      send(steps[0] - last[who], dc, 0); last[who] = steps[0]
      let run = 0; for (let i = 1; i < 64; i++) { const v = steps[ZIGZAG[i]]; if (!v) { run++; continue } while (run > 15) { put(ac.code[240], ac.size[240]); run -= 16 } send(v, ac, run); run = 0 }
      if (run) put(ac.code[0], ac.size[0])
    })
  }
  if (bits) put((1 << 8 - bits) - 1, 8 - bits)
  add(255, 217); return out.slice(0, n)
}

// ---- Turning ----
const swaps = turn => turn > 4
/** Where a rectangle of the turned photo lies in the unturned one. */
function unturn({ x, y, w, h }, p, turn) {
  const W = p.width, H = p.height, [a, b, c, d] = swaps(turn) ? [y, x, h, w] : [x, y, w, h]
  return { x: [2, 3, 7, 8].includes(turn) ? W - a - c : a, y: [3, 4, 6, 7].includes(turn) ? H - b - d : b, w: c, h: d }
}
function turned(img, turn) {
  if (turn < 2) return img
  const { width: w, height: h } = img, from = new Uint32Array(img.data.buffer, img.data.byteOffset, w * h), out = new Uint32Array(w * h), W = swaps(turn) ? h : w, H = swaps(turn) ? w : h
  for (let y = 0, o = 0; y < H; y++) for (let x = 0; x < W; x++) { let a = swaps(turn) ? y : x, b = swaps(turn) ? x : y; if ([2, 3, 7, 8].includes(turn)) a = w - 1 - a; if ([3, 4, 6, 7].includes(turn)) b = h - 1 - b; out[o++] = from[b * w + a] }
  return { width: W, height: H, data: new Uint8ClampedArray(out.buffer) }
}
/** Orientation, and whether a JPEG has a colour profile of its own. */
function facts(b) {
  const r = { turn: 1, profile: false, jpeg: b[0] === 255 && b[1] === 216 }, two = (i, le) => le ? b[i] | b[i + 1] << 8 : b[i] << 8 | b[i + 1]
  if (r.jpeg) for (let i = 2; i + 4 < b.length && b[i] === 255 && b[i + 1] !== 218;) {
    const size = two(i + 2), is = t => [...t].every((c, k) => b[i + 4 + k] === c.charCodeAt(0)), t = i + 10
    if (b[i + 1] === 226 && is('ICC_PROFILE')) r.profile = true
    if (b[i + 1] === 225 && is('Exif')) { const le = b[t] === 73, ifd = t + (le ? two(t + 4, 1) : two(t + 6)), n = two(ifd, le); for (let k = 0; k < n && n < 200; k++) { const e = ifd + 2 + 12 * k; if (two(e, le) === 274) { const v = two(e + 8, le); if (v > 0 && v < 9) r.turn = v } } }
    i += 2 + size
  }
  return r
}
return { film, glowSmall, grainSmall, open, LUMA, CHROMA, pack, rows, whole, throughJpeg, region, encode, unturn, turned, facts, swaps }
}
const Photo = PhotoCode(typeof module !== 'undefined' ? require('./engine.js') : Engine, typeof module !== 'undefined' ? require('./film.js') : Film)
if (typeof module !== 'undefined') module.exports = Photo
