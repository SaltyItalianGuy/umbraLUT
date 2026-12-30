'use strict'
// Umbra Studio. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
/* The picture in the camera's look menu, without a look and with each one. The files are made here, so the camera only
   has to show them. README.md describes the format, which was agreed with the camera app (Samples.java there). */
const SamplesCode = Engine => { // kept as a function so a background worker can run the same code
const W = 428, H = 239, SIZE = W * H * 2
/** RGBA pixels as the camera's own pixel pairs U Y0 V Y1 (BT.601, full range). */
function pack(rgba) {
  const out = new Uint8Array(SIZE), byte = v => Math.max(0, Math.min(255, Math.round(v)))
  for (let i = 0, o = 0; o < SIZE; i += 8, o += 4) {
    const y0 = .299 * rgba[i] + .587 * rgba[i + 1] + .114 * rgba[i + 2], y1 = .299 * rgba[i + 4] + .587 * rgba[i + 5] + .114 * rgba[i + 6]
    out[o] = byte(((rgba[i + 2] - y0) + (rgba[i + 6] - y1)) / 3.544 + 128); out[o + 1] = byte(y0)
    out[o + 2] = byte(((rgba[i] - y0) + (rgba[i + 4] - y1)) / 2.804 + 128); out[o + 3] = byte(y1)
  }
  return out
}
/** The picture with a look, as a saved photo looks when it is this small. */
function develop(yuv, table) {
  const out = new Uint8Array(SIZE), a = [0, 0, 0, 0], b = [0, 0, 0, 0]
  for (let i = 0; i < SIZE; i += 4) {
    Engine.cameraMean(table, yuv[i], yuv[i + 1], yuv[i + 2], a); Engine.cameraMean(table, yuv[i], yuv[i + 3], yuv[i + 2], b)
    out[i] = Math.round((a[0] + b[0]) / 2); out[i + 1] = Math.round(a[1]); out[i + 2] = Math.round((a[2] + b[2]) / 2); out[i + 3] = Math.round(b[1])
  }
  return out
}
/** The a7's screen has 16 steps per colour. What a pixel misses goes to its neighbours (Floyd-Steinberg), as in the camera app. */
function dither(yuv) {
  const out = new Uint16Array(W * H); let near = new Int32Array(3 * (W + 2)), next = new Int32Array(3 * (W + 2))
  for (let y = 0, at = 0, o = 0; y < H; y++) {
    next.fill(0)
    for (let x = 0; x < W; x += 2, at += 4) {
      const u = yuv[at] - 128, v = yuv[at + 2] - 128, add = [1436 * v >> 10, -352 * u - 731 * v >> 10, 1815 * u >> 10]
      for (let k = 0; k < 2; k++) {
        let p = 0
        for (let c = 0; c < 3; c++) {
          const i = 3 * (x + k + 1) + c, a = yuv[at + 1 + 2 * k] + add[c], want = (a < 0 ? 0 : a > 255 ? 255 : a) + (near[i] >> 4), t = Math.trunc((want + 8) / 17), q = t < 0 ? 0 : t > 15 ? 15 : t, e = want - 17 * q
          near[i + 3] += 7 * e; next[i - 3] += 3 * e; next[i] += 5 * e; next[i + 3] += e; p = p << 4 | q
        }
        out[o++] = p << 4 | 15
      }
    }
    [near, next] = [next, near]
  }
  return out
}
/** The finished pixels as the screen shows them. */
function rgba(pixels) {
  const out = new Uint8ClampedArray(4 * pixels.length)
  for (let i = 0; i < pixels.length; i++) { const p = pixels[i]; out[4 * i] = 17 * (p >> 12); out[4 * i + 1] = 17 * (p >> 8 & 15); out[4 * i + 2] = 17 * (p >> 4 & 15); out[4 * i + 3] = 255 }
  return out
}
/** id: checksum of the plain picture. sum: checksum of the look's .ALT, 0 for the plain picture, which also carries its pixel pairs. */
function file(id, sum, pixels, yuv) {
  const out = new Uint8Array(32 + SIZE + (yuv ? SIZE : 0)), v = new DataView(out.buffer)
  pixels.forEach((p, i) => v.setUint16(32 + 2 * i, p, true)); if (yuv) out.set(yuv, 32 + SIZE)
  out.set([83, 77, 80, 49]); v.setUint16(4, W, true); v.setUint16(6, H, true); v.setUint32(8, id, true); v.setUint32(12, sum, true)
  v.setUint32(16, Engine.crc32(out.subarray(32)), true); v.setUint32(20, out.length - 32, true)
  return out
}
return { W, H, SIZE, pack, develop, dither, rgba, file }
}
const Samples = SamplesCode(typeof module !== 'undefined' ? require('./engine.js') : Engine)
if (typeof module !== 'undefined') module.exports = Samples
