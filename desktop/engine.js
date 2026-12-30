'use strict'
// Umbra Studio. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
/* umbraLUT colour engine. Pure functions, no page access, so the same file runs in the app and in the tests.
   Colours are display sRGB, 0 to 1. A LUT is {n, data}: Float32Array, red fastest, then green, then blue. */
const EngineCode = () => { // kept as a function so a background worker can run the same code
const clamp = x => x < 0 ? 0 : x > 1 ? 1 : x
const toLinear = v => v <= .04045 ? v / 12.92 : ((v + .055) / 1.055) ** 2.4
const toDisplay = v => v <= .0031308 ? v * 12.92 : 1.055 * v ** (1 / 2.4) - .055

// ---- LUT basics ----
function makeLut(n, f) {
  const data = new Float32Array(3 * n ** 3)
  let p = 0
  for (let b = 0; b < n; b++) for (let g = 0; g < n; g++) for (let r = 0; r < n; r++) {
    const c = f([r / (n - 1), g / (n - 1), b / (n - 1)])
    data[p++] = c[0]; data[p++] = c[1]; data[p++] = c[2]
  }
  return { n, data }
}
const identity = n => makeLut(n, c => c)
/** Tetrahedral interpolation into out[at..at+2]. */
function sampleInto(lut, r, g, b, out, at) {
  const n = lut.n, d = lut.data, m = n - 1
  let x = clamp(r) * m, y = clamp(g) * m, z = clamp(b) * m
  const i = Math.min(m - 1, x | 0), j = Math.min(m - 1, y | 0), k = Math.min(m - 1, z | 0)
  x -= i; y -= j; z -= k
  let p = 3 * (i + n * (j + n * k)), a = 3, e = 3 * n, f = 3 * n * n, t
  if (x < y) { t = x; x = y; y = t; t = a; a = e; e = t }
  if (y < z) { t = y; y = z; z = t; t = e; e = f; f = t }
  if (x < y) { t = x; x = y; y = t; t = a; a = e; e = t }
  const q = p + a, s = q + e, u = s + f, A = 1 - x, B = x - y, C = y - z
  out[at] = d[p] * A + d[q] * B + d[s] * C + d[u] * z
  out[at + 1] = d[p + 1] * A + d[q + 1] * B + d[s + 1] * C + d[u + 1] * z
  out[at + 2] = d[p + 2] * A + d[q + 2] * B + d[s + 2] * C + d[u + 2] * z
}
function sample(lut, c) { const o = [0, 0, 0]; sampleInto(lut, c[0], c[1], c[2], o, 0); return o }
/** Applies a LUT to RGBA bytes. */
function applyLut(lut, rgba) {
  const out = new Uint8ClampedArray(rgba.length), c = [0, 0, 0]
  for (let i = 0; i < rgba.length; i += 4) {
    sampleInto(lut, rgba[i] / 255, rgba[i + 1] / 255, rgba[i + 2] / 255, c, 0)
    out[i] = 255 * c[0]; out[i + 1] = 255 * c[1]; out[i + 2] = 255 * c[2]; out[i + 3] = 255
  }
  return out
}
function writeCube(lut, name) {
  const o = [`TITLE "${name.replace(/["\r\n]/g, '')}"`, `LUT_3D_SIZE ${lut.n}`, 'DOMAIN_MIN 0.0 0.0 0.0', 'DOMAIN_MAX 1.0 1.0 1.0']
  for (let i = 0; i < lut.data.length; i += 3) o.push(lut.data[i].toFixed(6) + ' ' + lut.data[i + 1].toFixed(6) + ' ' + lut.data[i + 2].toFixed(6))
  return o.join('\n') + '\n'
}

// ---- Oklab, used so that hue and saturation edits look even across colours ----
function labFromLinear(r, g, b) {
  const l = Math.cbrt(.4122214708 * r + .5363325363 * g + .0514459929 * b)
  const m = Math.cbrt(.2119034982 * r + .6806995451 * g + .1073969566 * b)
  const s = Math.cbrt(.0883024619 * r + .2817188376 * g + .6299787005 * b)
  return [.2104542553 * l + .793617785 * m - .0040720468 * s, 1.9779984951 * l - 2.428592205 * m + .4505937099 * s, .0259040371 * l + .7827717662 * m - .808675766 * s]
}
function linearFromLab(L, a, b) {
  const l = (L + .3963377774 * a + .2158037573 * b) ** 3, m = (L - .1055613458 * a - .0638541728 * b) ** 3, s = (L - .0894841775 * a - 1.291485548 * b) ** 3
  return [4.0767416621 * l - 3.3077115913 * m + .2309699292 * s, -1.2684380046 * l + 2.6097574011 * m - .3413193965 * s, -.0041960863 * l - .7034186147 * m + 1.707614701 * s]
}

// ---- Edits ----
const BANDS = [['Red', 25], ['Orange', 60], ['Yellow', 105], ['Green', 143], ['Aqua', 195], ['Blue', 262], ['Purple', 305], ['Magenta', 345]]
/** Brightness masks: name and the usual range, four numbers from 0 (black) to 100 (white) like the ranges below.
    edits.maskRange = {mask number: range}, only when it was changed. */
const MASKS = [['Shadows', [0, 0, 20, 50]], ['Midtones', [15, 40, 60, 85]], ['Highlights', [50, 80, 100, 100]]]
/** Returns a function (brightness 0 to 1) that says how strongly a mask reaches it. */
const maskReach = (i, range) => { const r = range || MASKS[i][1]; return L => within(100 * L, r, SOFTEST.mask) }
/** What the masks do to brightness, as a table over 0 to 1. Dark never passes light, also with a hard edge between two very
    different settings: where they would swap, both meet in the middle. */
function maskCurve(s, reaches) {
  const N = 512, at = i => i / N, out = new Float64Array(N + 1)
  for (let i = 0; i <= N; i++) {
    const L = at(i); let d = 0
    reaches.forEach((f, m) => {
      if (!f) return
      const w = f(L), gain = 2 ** (s.maskExposure[m] / 50), r = (s.maskRange && s.maskRange[m]) || MASKS[m][1], centre = (r[1] + r[2]) / 200
      if (!w) return
      const Y = L ** 3, lit = Math.cbrt(gain > 1 ? gain * Y / (1 + (gain - 1) * Y) : gain * Y)
      d += w * (lit - L + .9 * s.maskContrast[m] / 100 * (L - centre) * Math.min(1, 5 * L, 5 * (1 - L)))
    })
    out[i] = clamp(L + .45 * Math.tanh(d / .45)) // a look file has room for about half of the way from black to white
  }
  const up = out.slice(), down = out.slice()
  for (let i = 1; i <= N; i++) up[i] = Math.max(up[i], up[i - 1])
  for (let i = N - 1; i >= 0; i--) down[i] = Math.min(down[i], down[i + 1])
  const v = up.map((x, i) => (x + down[i]) / 2), R = 10, get = i => i < 0 ? 2 * v[0] - v[-i] : i > N ? 2 * v[N] - v[2 * N - i] : v[i]
  const soft = v.map((_, i) => { let x = 0; for (let j = -R; j <= R; j++) x += get(i + j); return clamp(x / (2 * R + 1)) })
  return L => { const x = clamp(L) * N, i = Math.min(N - 1, Math.floor(x)); return soft[i] + (x - i) * (soft[i + 1] - soft[i]) }
}
/** Every edit, neutral. Values run -100 to 100, but a band's hue runs -720 to 720, in quarter degrees,
    its saturation up to 300 and its brightness from -300 to 300. */
function neutral() {
  return {
    exposure: 0, contrast: 0, highlights: 0, shadows: 0, fade: 0, whites: 0,
    warmth: 0, tint: 0, saturation: 0, vibrance: 0,
    shadowHue: 220, shadowTone: 0, lightHue: 70, lightTone: 0, balance: 0,
    hue: BANDS.map(() => 0), sat: BANDS.map(() => 0), lum: BANDS.map(() => 0), high: BANDS.map(() => 0), low: BANDS.map(() => 0),
    maskExposure: MASKS.map(() => 0), maskContrast: MASKS.map(() => 0), maskSat: MASKS.map(() => 0), maskHue: MASKS.map(() => 0), maskWarmth: MASKS.map(() => 0), maskTint: MASKS.map(() => 0)
  }
}
const HUES_ONLY = ['shadowHue', 'lightHue', 'balance', 'range', 'maskRange'] // these do nothing by themselves
/* The range of a single colour: which colours its three sliders reach. Four numbers for each part, in order: where it starts
   to fade in, where it is at full strength from and to, and where it has faded out. hue: degrees from the band's own hue, -180
   to 180. sat and lum: 0 to 100. edits.range = {band number: {hue, sat, lum}}, each part only when it was changed.
   Without it a band fades out towards its neighbours. */
const SOFTEST = { hue: 12, sat: 8, lum: 8, mask: 8 } // no edge is harder than this, see README.md
function bandRange(band) {
  const at = i => BANDS[(i + BANDS.length) % BANDS.length][1]
  return { hue: [-((at(band) - at(band - 1) + 360) % 360), 0, 0, (at(band + 1) - at(band) + 360) % 360], sat: [0, 0, 100, 100], lum: [0, 0, 100, 100] }
}
const fade = x => .5 - .5 * Math.cos(Math.PI * clamp(x))
/** 0 to 1: how much of a value from 0 to 100 is inside. Full strength up to 0 or 100 has no edge there. */
const within = (v, r, soft) => (r[1] <= 0 ? 1 : fade((v - Math.min(r[0], r[1] - soft)) / (r[1] - Math.min(r[0], r[1] - soft)))) * (r[2] >= 100 ? 1 : fade((Math.max(r[3], r[2] + soft) - v) / (Math.max(r[3], r[2] + soft) - r[2])))
/** Returns a function (hue in degrees, chroma, brightness 0 to 1) that says how strongly the sliders of a band reach a colour. */
function reach(band, range) {
  const own = bandRange(band), { hue, sat, lum } = { ...own, ...range }, soft = SOFTEST.hue, centre = BANDS[band][1]
  const a = Math.min(hue[0], hue[1] - soft), d = Math.max(hue[3], hue[2] + soft)
  const side = x => x < hue[1] ? fade((x - a) / (hue[1] - a)) : x > hue[2] ? fade((d - x) / (d - hue[2])) : 1
  return (h, C, L) => {
    const x = ((h - centre + 540) % 360) - 180
    return Math.max(side(x), side(x - 360), side(x + 360)) * within(C / .003, sat, SOFTEST.sat) * within(100 * L, lum, SOFTEST.lum) // chroma .3 is about the most sRGB has
  }
}
function isNeutral(s) {
  return Object.keys(s).every(k => HUES_ONLY.includes(k) || (Array.isArray(s[k]) ? s[k].every(x => !x) : !s[k]))
}
const smooth = x => { x = clamp(x); return x * x * (3 - 2 * x) }
/** Brightens (v up to 1) or darkens (down to -1) the dark part of 0 to 1. The bright part stays, and dark never passes light. */
function shade(L, v) {
  if (v > 0) return L + 3.5 * v * L * (1 - L) ** 3
  for (let i = 0; i < 2; i++) L *= 1 + v * (1 - L) ** 3
  return L
}
const inGamut = c => c[0] > -1e-4 && c[1] > -1e-4 && c[2] > -1e-4 && c[0] < 1.0001 && c[1] < 1.0001 && c[2] < 1.0001
/** Returns a function that applies the edits to one colour. Each tone step keeps dark below light. */
function grader(s) {
  if (isNeutral(s)) return c => c.map(clamp)
  const gain = 2 ** (s.exposure / 50), warm = s.warmth / 100, tint = s.tint / 100
  let kr = 2 ** (.45 * warm + .15 * tint), kg = 2 ** (-.25 * tint), kb = 2 ** (-.55 * warm + .15 * tint)
  const norm = .2126 * kr + .7152 * kg + .0722 * kb
  kr /= norm; kg /= norm; kb /= norm
  const con = .9 * s.contrast / 100, sh = .9 * s.shadows / 100, hi = .9 * s.highlights / 100, fade = .22 * s.fade / 100, whites = .15 * s.whites / 100
  const sat = 1 + s.saturation / 100, vib = s.vibrance / 100, rad = Math.PI / 180
  const st = .08 * s.shadowTone / 100, ht = .08 * s.lightTone / 100
  const sa = st * Math.cos(s.shadowHue * rad), sb = st * Math.sin(s.shadowHue * rad), ha = ht * Math.cos(s.lightHue * rad), hb = ht * Math.sin(s.lightHue * rad)
  const bands = s.show || [s.hue, s.sat, s.lum, s.high, s.low].some(v => v.some(x => x)), own = s.range && Object.keys(s.range).length > 0
  const reaches = own && BANDS.map((_, i) => s.hue[i] || s.sat[i] || s.lum[i] || s.high[i] || s.low[i] ? reach(i, s.range[i]) : null)
  const chosen = s.show && reach(s.show - 1, s.range && s.range[s.show - 1]) // show: band number + 1, turns everything outside its range grey
  const MASK = ['maskExposure', 'maskContrast', 'maskSat', 'maskHue', 'maskWarmth', 'maskTint']
  const masks = MASKS.map((_, i) => MASK.some(k => s[k][i]) ? maskReach(i, s.maskRange && s.maskRange[i]) : null), masked = masks.some(Boolean)
  const curve = masked && [0, 1, 2].some(i => s.maskExposure[i] || s.maskContrast[i]) ? maskCurve(s, masks) : null
  const seen = s.showMask && maskReach(s.showMask - 1, s.maskRange && s.maskRange[s.showMask - 1]) // showMask: mask number + 1, paints what it reaches red
  const expose = v => gain > 1 ? gain * v / (1 + (gain - 1) * v) : gain * v
  return c => {
    let [L, a, b] = labFromLinear(expose(toLinear(clamp(c[0]))) * kr, expose(toLinear(clamp(c[1]))) * kg, expose(toLinear(clamp(c[2]))) * kb)
    L = clamp(L)
    const before = L
    L += con * L * (1 - L) * (2 * L - 1)
    L += sh * L * (1 - L) ** 3
    L += hi * L ** 3 * (1 - L)
    L += fade * (1 - L) ** 2
    L *= 1 - whites
    let k = before > .02 ? Math.min(2, Math.max(.5, L / before)) : 1
    let C = Math.hypot(a, b) * k
    k *= sat * (1 + vib * Math.exp(-((C / .12) ** 2)))
    a *= k; b *= k
    let kept = 1, soft = 0
    if (bands) {
      C = Math.hypot(a, b)
      let h = Math.atan2(b, a) / rad; if (h < 0) h += 360
      let mix, most // most: the strongest hue shift that reaches this colour, in degrees
      if (own) { // what reaches a colour from several bands adds up, so their order does not matter
        const w = reaches.map(f => f ? f(h, C, L) : 0)
        mix = v => { let x = 0; for (let j = 0; j < w.length; j++) x += w[j] * v[j]; return x / 100 }
        most = 0; for (let j = 0; j < w.length; j++) most = Math.max(most, Math.abs(s.hue[j]) / 4 * Math.min(1, 4 * w[j]))
      } else {
        let i = BANDS.length - 1
        for (let j = 0; j < BANDS.length; j++) if (h >= BANDS[j][1]) i = j
        const next = (i + 1) % BANDS.length, from = BANDS[i][1], span = (BANDS[next][1] - from + 360) % 360
        const t = .5 - .5 * Math.cos(Math.PI * (((h - from + 360) % 360) / span))
        mix = v => ((1 - t) * v[i] + t * v[next]) / 100
        most = Math.max(Math.abs(s.hue[i]), Math.abs(s.hue[next])) / 4
      }
      const part = clamp(C / .05), mask = part * part * (3 - 2 * part) // greys have no hue, so leave them alone
      const turn = 25 * rad * mix(s.hue), scale = Math.max(0, 1 + mix(s.sat) * mask)
      if (chosen) kept = chosen(h, C, L) * mask
      // Up to 25 degrees, near-greys turn less. Turning them part of the way round would send pale skies and skin through
      // every hue in between, so stronger shifts fade from the old colour to the new one instead.
      const far = clamp((most - 25) / 50), w = far * far * (3 - 2 * far)
      const cos = ((1 - w) * Math.cos(turn * mask) + w * (1 - mask + mask * Math.cos(turn))) * scale, sin = ((1 - w) * Math.sin(turn * mask) + w * mask * Math.sin(turn)) * scale
      if (!chosen) { // the range shows in its own colours, also when they are being taken away
        const lum = mix(s.lum), most = clamp(Math.abs(lum)) * Math.sign(lum), more = lum - most, high = mix(s.high), low = mix(s.low)
        L = clamp(L + .16 * most * mask * Math.min(1, C / .15));
        [a, b] = [a * cos - b * sin, a * sin + b * cos]
        soft = clamp(Math.abs(more) + Math.max(0, scale - 2) + Math.abs(high) + Math.abs(low))
        if (more || high || low) {
          // Weak colours and near-blacks get less, because there the noise of a photo decides which colour a pixel has.
          const part = smooth(C / .11), lift = part * smooth((L - .03) / .25)
          let to = L
          if (low) to = shade(to, clamp(Math.abs(low)) * Math.sign(low) * (low > 0 ? lift : part))
          if (high) to = 1 - shade(1 - to, -clamp(Math.abs(high)) * Math.sign(high) * part)
          if (more > 0) to += Math.max(0, .97 - to) * (1 - Math.exp(-.7 * more * lift)); else to *= Math.exp(.7 * more * part)
          to = clamp(L + .45 * Math.tanh((to - L) / .45)) // a look file has room for about half of the way from black to white
          const k = Math.min(2.5, Math.max(0, to / Math.max(L, 1e-4)) ** (to > L ? .6 : 1)) // keeps the colour as strong as its new brightness asks for
          a *= k; b *= k; L = to
        }
      }
    }
    if (seen) return linearFromLab(.25 + .6 * L, .15 * seen(L), .07 * seen(L)).map(v => toDisplay(clamp(v)))
    if (masked) {
      let sat = 0, turn = 0, wa = 0, ti = 0
      masks.forEach((f, i) => { if (!f) return; const w = f(L) / 100; sat += w * s.maskSat[i]; turn += w * s.maskHue[i]; wa += w * s.maskWarmth[i]; ti += w * s.maskTint[i] })
      const to = curve ? curve(L) : L, k = Math.min(2.5, Math.max(0, to / Math.max(L, 1e-4)) ** (to > L ? .6 : 1)) * Math.max(0, 1 + sat)
      const cos = k * Math.cos(turn * 30 * rad), sin = k * Math.sin(turn * 30 * rad);
      [a, b] = [a * cos - b * sin + .02 * wa + .06 * ti, a * sin + b * cos + .07 * wa]
      L = to
    }
    const w = clamp(L - .4 * s.balance / 100), lo = (1 - w) * (1 - w), up = w * w
    a += sa * lo + ha * up; b += sb * lo + hb * up
    a *= kept; b *= kept
    if (soft) { // strong settings: slow down before the strongest colour the screen can show, so that shades stay apart
      let x = 0, y = 1, c = Math.hypot(a, b)
      if (c > .02) {
        for (let i = 0; i < 12; i++) { const m = (x + y) / 2; if (inGamut(linearFromLab(L, a / c * .5 * m, b / c * .5 * m))) x = m; else y = m }
        const top = Math.max(1e-4, .5 * x), knee = 1 - .35 * soft, t = c / top
        if (t > knee) { const k = (knee + (1 - knee) * (1 - Math.exp(-(t - knee) / (1 - knee)))) / t; a *= k; b *= k }
      }
    }
    let rgb = linearFromLab(L, a, b)
    if (!inGamut(rgb)) { // too colourful to show: reduce the colour, keep hue and brightness
      let x = 0, y = 1
      for (let i = 0; i < 12; i++) { const m = (x + y) / 2; if (inGamut(linearFromLab(L, a * m, b * m))) x = m; else y = m }
      rgb = linearFromLab(L, a * x, b * x)
    }
    return rgb.map(v => toDisplay(clamp(v)))
  }
}
// ---- The master of a look: its source as it was opened or made, the strength and the edits, calculated in that order ----
/* A LUT may have a chain: the untouched steps of the file it came from, as plain data, so nothing is lost to a smaller table.
   {n, data} is then only a copy for the quick preview and for older versions. A step is a cube {n, data} or one of KINDS. */
const LOGCURVES = {
  'S-Log3': x => x >= .01125 ? (420 + Math.log10((x + .01) / .19) * 261.5) / 1023 : (x * (171.2102946929 - 95) / .01125 + 95) / 1023,
  'S-Log2': x => (64 + 876 * (.432699 * Math.log10(x / .9 * 155 / 219 + .037584) + .646596)) / 1023,
  'LogC': x => x > .010591 ? .24719 * Math.log10(5.555556 * x + .052272) + .385537 : 5.367655 * x + .092809,
  'V-Log': x => x < .01 ? 5.6 * x + .125 : .241514 * Math.log10(x + .00873) + .598206,
  'C-Log3': x => .36726845 * Math.log10(14.98325 * x / .9 + 1) + .12240537,
  'F-Log': x => x >= .00089 ? .344676 * Math.log10(.555556 * x + .009468) + .790453 : 8.735631 * x + .092864,
  'N-Log': x => x < .328 ? 650 * (x + .0075) ** (1 / 3) / 1023 : (150 * Math.log(x) + 619) / 1023,
  'D-Log': x => x <= .0078 ? 6.025 * x + .0929 : Math.log10(.9892 * x + .0108) * .256663 + .584555
}
const along = (list, x) => { const m = list.length - 1, p = clamp(x) * m, i = Math.min(m - 1, Math.floor(p)); return list[i] + (list[i + 1] - list[i]) * (p - i) }
/** Where x lies between rising places, as 0 to 1. */
function between(places, x) { const m = places.length - 1; if (x <= places[0]) return 0; for (let i = 1; i <= m; i++) if (x <= places[i]) return (i - 1 + (x - places[i - 1]) / (places[i] - places[i - 1] || 1)) / m; return 1 }
const KINDS = {
  scale: ({ by, add, low, high }) => c => c.map((x, i) => { x = x * by[i] + add[i]; if (low != null) x = Math.max(low, x); return high != null ? Math.min(high, x) : x }),
  curves: ({ lists }) => c => c.map((x, i) => along(lists[i], x)),
  places: ({ lists }) => c => c.map((x, i) => between(lists[i], x)),
  matrix: ({ m }) => c => [0, 4, 8].map(r => m[r] * c[0] + m[r + 1] * c[1] + m[r + 2] * c[2] + m[r + 3]),
  cdl: ({ slope, offset, power, sat }) => c => { const v = c.map((x, i) => clamp(x * slope[i] + offset[i]) ** power[i]), y = .2126 * v[0] + .7152 * v[1] + .0722 * v[2]; return v.map(x => clamp(y + sat * (x - y))) },
  linear: () => c => c.map(toLinear),
  log: ({ name }) => c => c.map(x => clamp(LOGCURVES[name](Math.max(0, x))))
}
const stepOf = s => s.kind ? KINDS[s.kind](s) : c => sample(s, c)
/** A function that reads a LUT straight from its own steps. */
function source(lut) {
  if (!lut.chain) return c => sample(lut, c)
  const run = lut.chain.map(stepOf); return c => { for (const f of run) c = f(c); return c.map(x => clamp(x || 0)) }
}
/** A function that gives the finished colour of a look, {lut, amount, edits}, with no table in between. */
function master({ lut, amount, edits }) {
  const f = grader(edits); if (!lut || !amount) return f
  const base = source(lut); return c => { const m = base(c); return f([c[0] + amount * (m[0] - c[0]), c[1] + amount * (m[1] - c[1]), c[2] + amount * (m[2] - c[2])]) }
}
/** The same as a LUT, exact at its steps. 33 steps are for the quick preview, the live view and the RAW part of the camera file. */
const compose = (lut, amount, edits, n = 33) => makeLut(n, master({ lut, amount, edits }))
/** True when 33 even steps hold the whole look, because it is such a LUT without edits. */
const plainLook = l => isNeutral(l.edits) && (!l.lut || !l.amount || l.lut.n === 33 && !l.lut.chain)

// ---- Lining up two pictures ----
/** Maps the unit square to four corners given in the order top left, top right, bottom right, bottom left. */
function homography(q) {
  const [[x0, y0], [x1, y1], [x2, y2], [x3, y3]] = q
  const dx1 = x1 - x2, dx2 = x3 - x2, sx = x0 - x1 + x2 - x3, dy1 = y1 - y2, dy2 = y3 - y2, sy = y0 - y1 + y2 - y3
  const den = dx1 * dy2 - dx2 * dy1
  if (Math.abs(den) < 1e-9) throw Error('The four corners do not form a usable shape.')
  const g = (sx * dy2 - dx2 * sy) / den, h = (dx1 * sy - sx * dy1) / den
  return [x1 - x0 + g * x1, x3 - x0 + h * x3, x0, y1 - y0 + g * y1, y3 - y0 + h * y3, y0, g, h]
}
const project = (H, u, v) => { const w = H[6] * u + H[7] * v + 1; return [(H[0] * u + H[1] * v + H[2]) / w, (H[3] * u + H[4] * v + H[5]) / w] }
const FULL = [[0, 0], [1, 0], [1, 1], [0, 1]]
/** img is {width, height, data: RGBA}. Returns {w,h,rgb,ok}, picture area inside the corners, on a w by h grid. */
function warp(img, quad, w, h) {
  const H = homography(quad), rgb = new Float32Array(3 * w * h), ok = new Uint8Array(w * h), d = img.data, W = img.width, T = img.height
  // Average several points per cell when shrinking, so fine detail does not alias.
  const s = Math.min(4, Math.max(1, Math.round(Math.max(W * Math.hypot(quad[1][0] - quad[0][0], quad[1][1] - quad[0][1]) / w, 1))))
  for (let y = 0, p = 0; y < h; y++) for (let x = 0; x < w; x++, p++) {
    let r = 0, g = 0, b = 0, n = 0
    for (let j = 0; j < s; j++) for (let i = 0; i < s; i++) {
      const [u, v] = project(H, (x + (i + .5) / s) / w, (y + (j + .5) / s) / h)
      const X = u * W - .5, Y = v * T - .5
      if (!(X >= -.5 && Y >= -.5 && X <= W - .5 && Y <= T - .5)) continue
      const x0 = Math.min(W - 2, Math.max(0, Math.floor(X))), y0 = Math.min(T - 2, Math.max(0, Math.floor(Y))), a = clamp(X - x0), c = clamp(Y - y0)
      const k = 4 * (y0 * W + x0), k2 = k + 4 * W, A = (1 - a) * (1 - c), B = a * (1 - c), C = (1 - a) * c, D = a * c
      r += d[k] * A + d[k + 4] * B + d[k2] * C + d[k2 + 4] * D
      g += d[k + 1] * A + d[k + 5] * B + d[k2 + 1] * C + d[k2 + 5] * D
      b += d[k + 2] * A + d[k + 6] * B + d[k2 + 2] * C + d[k2 + 6] * D
      n++
    }
    if (n === s * s) { ok[p] = 1; n *= 255; rgb[3 * p] = r / n; rgb[3 * p + 1] = g / n; rgb[3 * p + 2] = b / n }
  }
  return { w, h, rgb, ok }
}
/** Brightness detail with local brightness and contrast removed, so different colours can still be compared. */
function detail(p, soft = 0) {
  const { w, h, rgb, ok } = p, W = w + 1, S = new Float64Array(W * (h + 1)), Q = new Float64Array(W * (h + 1)), N = new Float64Array(W * (h + 1)), l = new Float32Array(w * h), out = new Float32Array(w * h)
  for (let y = 0, i = 0; y < h; y++) for (let x = 0; x < w; x++, i++) {
    l[i] = ok[i] ? .3 * rgb[3 * i] + .59 * rgb[3 * i + 1] + .11 * rgb[3 * i + 2] : 0
    const k = (y + 1) * W + x + 1
    S[k] = l[i] + S[k - 1] + S[k - W] - S[k - W - 1]
    Q[k] = l[i] * l[i] + Q[k - 1] + Q[k - W] - Q[k - W - 1]
    N[k] = ok[i] + N[k - 1] + N[k - W] - N[k - W - 1]
  }
  const R = Math.max(2, Math.round(Math.max(w, h) / 12))
  for (let y = 0, i = 0; y < h; y++) for (let x = 0; x < w; x++, i++) if (ok[i]) {
    const a = Math.max(0, x - R), b = Math.min(w, x + R + 1), c = Math.max(0, y - R) * W, d = Math.min(h, y + R + 1) * W
    const sum = T => T[d + b] - T[c + b] - T[d + a] + T[c + a], n = sum(N), m = sum(S) / n
    out[i] = (l[i] - m) / (Math.sqrt(Math.max(0, sum(Q) / n - m * m)) + .02)
  }
  // Softened detail changes gradually, so the search is not caught on a neighbouring line or edge.
  const t = new Float32Array(w * h)
  for (let k = 0; k < soft; k++) {
    for (let y = 0, i = 0; y < h; y++) for (let x = 0; x < w; x++, i++) t[i] = (out[x ? i - 1 : i] + 2 * out[i] + out[x < w - 1 ? i + 1 : i]) / 4
    for (let y = 0, i = 0; y < h; y++) for (let x = 0; x < w; x++, i++) out[i] = (t[y ? i - w : i] + 2 * t[i] + t[y < h - 1 ? i + w : i]) / 4
  }
  return out
}
function correlation(a, b, ok) {
  let ab = 0, aa = 0, bb = 0, n = 0
  for (let i = 0; i < a.length; i++) if (ok[i]) { ab += a[i] * b[i]; aa += a[i] * a[i]; bb += b[i] * b[i]; n++ }
  return n > a.length * .25 ? ab / Math.sqrt(aa * bb + 1e-9) : -1
}
function gridSize(img, quad, long) {
  const side = (a, b) => Math.hypot((quad[a][0] - quad[b][0]) * img.width, (quad[a][1] - quad[b][1]) * img.height)
  const w = (side(0, 1) + side(2, 3)) / 2, h = (side(0, 3) + side(1, 2)) / 2, s = long / Math.max(w, h)
  return [Math.max(8, Math.round(w * s)), Math.max(8, Math.round(h * s))]
}
function alignmentScore(src, tgt, sq, tq) {
  const [w, h] = gridSize(src, sq, 320), a = warp(src, sq, w, h), b = warp(tgt, tq, w, h)
  return correlation(detail(a), detail(b), a.ok.map((v, i) => v & b.ok[i]))
}
/** Moves the target corners until its detail sits on top of the source. Returns {quad, score}. */
function align(src, tgt, sq = FULL, tq = FULL) {
  let quad = tq.map(p => p.slice())
  const [cw, ch] = gridSize(src, sq, 48), coarse = warp(src, sq, cw, ch), ca = detail(coarse), start = quad
  const cx = start.reduce((s, p) => s + p[0], 0) / 4, cy = start.reduce((s, p) => s + p[1], 0) / 4
  const move = (z, dx, dy) => start.map(([x, y]) => [cx + (x - cx) * z + dx, cy + (y - cy) * z + dy])
  let best = -2
  const attempt = (z, dx, dy) => {
    const q = move(z, dx, dy), b = warp(tgt, q, cw, ch), s = correlation(ca, detail(b), coarse.ok.map((v, i) => v & b.ok[i]))
    if (s > best) { best = s; quad = q }
  }
  for (const z of [1, .8, .9, 1.12, 1.25]) for (let j = -6; j <= 6; j++) for (let i = -6; i <= 6; i++) attempt(z, i * .035, j * .035)
  // First only shift, size and turn, which cannot bend the picture. Then all four corners freely.
  const free = [...Array(8)].map((_, k) => () => [...Array(8)].map((_, i) => +(i === k)))
  const simple = [() => [1, 0, 1, 0, 1, 0, 1, 0], () => [0, 1, 0, 1, 0, 1, 0, 1], q => q.flat().map((v, i) => 2 * (v - (i & 1 ? mid(q, 1) : mid(q, 0)))),
    q => q.flatMap(([x, y]) => [-2 * (y - mid(q, 1)) * tgt.height / tgt.width, 2 * (x - mid(q, 0)) * tgt.width / tgt.height])]
  const mid = (q, i) => (q[0][i] + q[1][i] + q[2][i] + q[3][i]) / 4, shift = (q, d) => q.map(([x, y], k) => [x + d[2 * k], y + d[2 * k + 1]])
  for (const [long, moves, rounds, soft] of [[64, simple, 25, 6], [64, free, 25, 6], [128, free, 40, 4], [256, free, 16, 3], [480, free, 3, 1]]) {
    const [w, h] = gridSize(src, sq, long), A = warp(src, sq, w, h), a = detail(A, soft), count = moves.length
    let now = warp(tgt, quad, w, h), b = detail(now, soft), score = correlation(a, b, A.ok.map((v, i) => v & now.ok[i]))
    for (let iter = 0; iter < rounds; iter++) {
      // How the picture changes with each kind of move, measured by trying it, then one combined step.
      const step = .4 / long, dirs = moves.map(f => f(quad)), J = dirs.map(d => detail(warp(tgt, shift(quad, d.map(v => v * step)), w, h), soft))
      const M = new Float64Array(count * count), v = new Float64Array(count), g = new Float64Array(count)
      for (let i = 0; i < a.length; i++) if (A.ok[i] && now.ok[i]) {
        const e = a[i] - b[i], c = Math.abs(e) > 1 ? 1 / Math.abs(e) : 1
        for (let k = 0; k < count; k++) g[k] = (J[k][i] - b[i]) / step
        for (let k = 0; k < count; k++) { v[k] += c * g[k] * e; for (let m = 0; m < count; m++) M[count * k + m] += c * g[k] * g[m] }
      }
      for (let k = 0; k < count; k++) M[(count + 1) * k] = M[(count + 1) * k] * 1.001 + 1e-6
      const x = solve(M, v), d = [...Array(8)].map((_, i) => dirs.reduce((t, dir, k) => t + dir[i] * x[k], 0))
      let better = false
      for (const f of [1, .4, .15]) {
        const q = shift(quad, d.map(v => v * f))
        if (!q.flat().every(x => x > -1 && x < 2)) continue
        const c = warp(tgt, q, w, h), e = detail(c, soft), s = correlation(a, e, A.ok.map((o, i) => o & c.ok[i]))
        if (s > score) { better = s > score + 1e-5; quad = q; now = c; b = e; score = s; break }
      }
      if (!better) break
    }
  }
  return { quad, score: alignmentScore(src, tgt, sq, quad) }
}
function solve(A, b) {
  const n = b.length
  for (let i = 0; i < n; i++) for (let j = i + 1; j < n; j++) {
    const r = A[j * n + i] / A[i * n + i]
    for (let k = i; k < n; k++) A[j * n + k] -= r * A[i * n + k]
    b[j] -= r * b[i]
  }
  for (let i = n - 1; i >= 0; i--) { for (let j = i + 1; j < n; j++) b[i] -= A[i * n + j] * b[j]; b[i] /= A[i * n + i] }
  return b
}

// ---- Making a LUT from the pair ----
/** Collects matching colours from flat areas, one average per small range of source colours. */
function collect(src, tgt, sq = FULL, tq = FULL) {
  const [w, h] = gridSize(src, sq, 720), a = warp(src, sq, w, h), b = warp(tgt, tq, w, h)
  const rough = new Float32Array(w * h).fill(9), seen = []
  for (let y = 1; y < h - 1; y++) for (let x = 1; x < w - 1; x++) {
    const p = y * w + x
    if (!(a.ok[p] && b.ok[p] && a.ok[p - 1] && b.ok[p - 1] && a.ok[p + 1] && b.ok[p + 1] && a.ok[p - w] && b.ok[p - w] && a.ok[p + w] && b.ok[p + w])) continue
    let m = 0
    for (const t of [a.rgb, b.rgb]) for (let c = 0; c < 3; c++) m = Math.max(m, Math.abs(t[3 * (p + 1) + c] - t[3 * (p - 1) + c]), Math.abs(t[3 * (p + w) + c] - t[3 * (p - w) + c]))
    rough[p] = m; seen.push(m)
  }
  if (seen.length < 200) throw Error('The two pictures barely overlap. Line up the corners first.')
  seen.sort((x, y) => x - y)
  // Edges are where a small misalignment does the most harm. Always keep at least the smoothest 30%.
  const limit = Math.max(.05, seen[Math.floor(seen.length * .3)]), cells = new Map()
  for (let p = 0; p < w * h; p++) if (rough[p] <= limit) {
    const x = a.rgb.subarray(3 * p, 3 * p + 3), y = b.rgb.subarray(3 * p, 3 * p + 3)
    const key = Math.min(23, x[0] * 24 | 0) + 24 * (Math.min(23, x[1] * 24 | 0) + 24 * Math.min(23, x[2] * 24 | 0))
    let c = cells.get(key); if (!c) cells.set(key, c = new Float64Array(7))
    for (let i = 0; i < 3; i++) { c[i] += x[i]; c[3 + i] += y[i] }
    c[6]++
  }
  const pairs = []
  for (const c of cells.values()) if (c[6] >= 4) {
    const n = c[6], x = [c[0] / n, c[1] / n, c[2] / n], y = [c[3] / n, c[4] / n, c[5] / n]
    pairs.push({ x, y, n, w: Math.min(1.5, .25 * Math.sqrt(n) / 2) * (Math.max(...x) > .995 ? .3 : 1) }) // a blown area could have been any brighter colour
  }
  if (pairs.length < 8) throw Error('There are too few different colours in the shared area.')
  return pairs
}
/** Solves A X = B with row swaps. A has n rows of n, B n rows of 3. Both are changed; the answer ends up in B. */
function solveRows(A, B) {
  const n = A.length
  for (let i = 0; i < n; i++) {
    let p = i; for (let j = i + 1; j < n; j++) if (Math.abs(A[j][i]) > Math.abs(A[p][i])) p = j
    let t = A[i]; A[i] = A[p]; A[p] = t; t = B[i]; B[i] = B[p]; B[p] = t
    const a = A[i], b = B[i]
    for (let j = i + 1; j < n; j++) { const c = A[j], f = c[i] / a[i]; if (!f) continue; for (let k = i + 1; k < n; k++) c[k] -= f * a[k]; b.forEach((v, k) => { B[j][k] -= f * v }) }
  }
  for (let i = n - 1; i >= 0; i--) for (let k = 0; k < 3; k++) { let s = B[i][k]; for (let j = i + 1; j < n; j++) s -= A[i][j] * B[j][k]; B[i][k] = s / A[i][i] }
  return B
}
const far = (a, b) => Math.sqrt((a[0] - b[0]) ** 2 + (a[1] - b[1]) ** 2 + (a[2] - b[2]) ** 2)
/** A smooth change of colour that passes close to every pair: each pair pulls on the colours around it, out to about
    reach, and beyond the pairs the change goes on in a straight line. Matern 5/2 radial functions with a linear part,
    fitted to display sRGB. smooth: how far it may miss a pair. Chosen by comparing methods, see docs/HOW-IT-WORKS.md. */
function blend(pairs, reach, smooth) {
  const n = pairs.length, pull = d => { const t = 2.23606797749979 * d / reach; return (1 + t + t * t / 3) * Math.exp(-t) }
  const A = Array.from({ length: n + 4 }, () => new Float64Array(n + 4)), B = Array.from({ length: n + 4 }, () => new Float64Array(3))
  pairs.forEach(({ x, y, w }, i) => {
    for (let j = 0; j < i; j++) A[i][j] = A[j][i] = pull(far(x, pairs[j].x))
    A[i][i] = 1 + smooth / w; A[i][n] = A[n][i] = 1
    for (let c = 0; c < 3; c++) { A[i][n + 1 + c] = A[n + 1 + c][i] = x[c]; B[i][c] = y[c] - x[c] }
  })
  const C = solveRows(A, B), line = C.slice(n)
  return x => {
    const o = [0, 1, 2].map(c => x[c] + line[0][c] + x[0] * line[1][c] + x[1] * line[2][c] + x[2] * line[3][c])
    for (let i = 0; i < n; i++) { const k = pull(far(x, pairs[i].x)), q = C[i]; o[0] += k * q[0]; o[1] += k * q[1]; o[2] += k * q[2] }
    return o.map(clamp)
  }
}
/** Averages neighbouring colours until at most this many are left. */
function fewer(pairs, most) {
  let list = pairs
  for (let n = 20; list.length > most && n > 4; n -= 2) {
    const cells = new Map()
    for (const p of pairs) {
      const key = p.x.map(v => Math.min(n - 1, v * n | 0)).join(); let c = cells.get(key); if (!c) cells.set(key, c = { x: [0, 0, 0], y: [0, 0, 0], w: 0 })
      for (let i = 0; i < 3; i++) { c.x[i] += p.w * p.x[i]; c.y[i] += p.w * p.y[i] } c.w += p.w
    }
    list = [...cells.values()].map(c => ({ x: c.x.map(v => v / c.w), y: c.y.map(v => v / c.w), w: Math.min(1.5, c.w) }))
  }
  return list
}
/** Splits colours into 5 parts. Near-identical ones stay together, so a hidden colour has no twin left to copy from. */
function parts(pairs) {
  const of = pairs.map((_, i) => i), root = i => { while (of[i] !== i) i = of[i] = of[of[i]]; return i }
  for (let i = 0; i < pairs.length; i++) for (let j = 0; j < i; j++) if (far(pairs[i].x, pairs[j].x) < .035) of[root(i)] = root(j)
  const group = pairs.map((_, i) => root(i)), size = new Map(); for (const g of group) size.set(g, (size.get(g) || 0) + 1)
  const ids = [...size.keys()]; let seed = 7920
  for (let i = ids.length - 1; i > 0; i--) { seed = seed * 48271 % 2147483647; const j = Math.floor(seed / 2147483647 * (i + 1)); [ids[i], ids[j]] = [ids[j], ids[i]] }
  const part = new Map(ids.map((g, i) => [g, i % 5])); return group.map(g => ({ part: part.get(g), share: 1 / size.get(g) }))
}
/** Fits a 33-step LUT. Reach and smoothness are chosen by hiding part of the colours and checking how well they are predicted. */
function fitPairs(input) {
  const some = fewer(input, 260), split = parts(some)
  let heldOut = Infinity, reach = 1, smooth = .01
  for (const r of [.5, 1, 2]) for (const s of [.001, .003, .01, .03, .1]) {
    let e = 0, n = 0
    for (let k = 0; k < 5; k++) {
      const f = blend(some.filter((_, i) => split[i].part !== k), r, s)
      some.forEach((p, i) => { if (split[i].part === k) { const w = p.w * split[i].share; e += w * deltaE(f(p.x), p.y); n += w } })
    }
    if (e / n < heldOut) { heldOut = e / n; reach = r; smooth = s }
  }
  // Moving people, reflections and dust give pairs that disagree with their neighbours. Trust those less, judged by
  // a smoother fit, so an odd colour cannot hide by bending the look toward itself.
  const all = fewer(input, 800); let pairs = all
  for (let round = 0; round < 2; round++) {
    const f = blend(fewer(pairs, 260), reach, 3 * smooth), e = all.map(p => deltaE(f(p.x), p.y)), cut = Math.max(2, 3 * [...e].sort((a, b) => a - b)[e.length >> 1])
    pairs = all.map((p, i) => ({ ...p, w: p.w * (e[i] > cut ? (cut / e[i]) ** 2 : 1) }))
  }
  const lut = makeLut(33, blend(pairs, reach, smooth))
  const mean = f => { let a = 0, n = 0; for (const p of input) { const w = Math.sqrt(p.n); a += w * f(p); n += w } return a / n }
  return { lut, pairs: all, colours: input.length, reach, smooth, heldOut, before: mean(p => deltaE(p.x, p.y)), after: mean(p => deltaE(sample(lut, p.x), p.y)) }
}
function cielab(c) {
  const [r, g, b] = c.map(v => toLinear(clamp(v))), f = t => t > .008856452 ? Math.cbrt(t) : t * 7.787037 + 16 / 116
  const x = f((.4124564 * r + .3575761 * g + .1804375 * b) / .95047), y = f(.2126729 * r + .7151522 * g + .072175 * b), z = f((.0193339 * r + .119192 * g + .9503041 * b) / 1.08883)
  return [116 * y - 16, 500 * (x - y), 200 * (y - z)]
}
/** CIEDE2000 between two display sRGB colours. */
function deltaE(p, q) { return deltaLab(cielab(p), cielab(q)) }
function deltaLab([L1, a1, b1], [L2, a2, b2]) {
  const rad = Math.PI / 180, m = ((Math.hypot(a1, b1) + Math.hypot(a2, b2)) / 2) ** 7, G = 1.5 - .5 * Math.sqrt(m / (m + 25 ** 7))
  const c1 = Math.hypot(a1 * G, b1), c2 = Math.hypot(a2 * G, b2), hue = (b, a) => { const h = Math.atan2(b, a) / rad; return h < 0 ? h + 360 : h }
  const h1 = c1 ? hue(b1, a1 * G) : 0, h2 = c2 ? hue(b2, a2 * G) : 0
  let dh = c1 * c2 ? h2 - h1 : 0; if (dh > 180) dh -= 360; if (dh < -180) dh += 360
  const dL = L2 - L1, dC = c2 - c1, dH = 2 * Math.sqrt(c1 * c2) * Math.sin(dh / 2 * rad), L = (L1 + L2) / 2, C = (c1 + c2) / 2
  let H = h1 + h2; if (c1 * c2) H = Math.abs(h1 - h2) <= 180 ? H / 2 : H < 360 ? (H + 360) / 2 : (H - 360) / 2
  const T = 1 - .17 * Math.cos((H - 30) * rad) + .24 * Math.cos(2 * H * rad) + .32 * Math.cos((3 * H + 6) * rad) - .2 * Math.cos((4 * H - 63) * rad)
  const sL = 1 + .015 * (L - 50) ** 2 / Math.sqrt(20 + (L - 50) ** 2), sC = 1 + .045 * C, sH = 1 + .015 * C * T, C7 = C ** 7
  const R = -Math.sin(60 * rad * Math.exp(-(((H - 275) / 25) ** 2))) * 2 * Math.sqrt(C7 / (C7 + 25 ** 7))
  return Math.sqrt(Math.max(0, (dL / sL) ** 2 + (dC / sC) ** 2 + (dH / sH) ** 2 + R * dC / sC * dH / sH))
}

// ---- The camera's offset table, 64 or 128 steps. Mirrors packed_fill and the loops in packed.h (kinds 0 and 2). ----
const byte = v => v < 0 ? 0 : v > 255 ? 255 : v
const inverted = v => ~(v < -128 ? -128 : v > 127 ? 127 : v) & 255
/** The camera table: 64 steps for U, 64 for V and 128 for Y, placed where photos need them, read with blue noise. The places and the
    pattern were found by "Step placement" (steps/JPEG 64x64x128.txt, RAW 64x128x64.txt, blue.h). One list fits all looks. */
const PLACES = [[0, 7, 14, 20, 27, 34, 41, 47, 54, 60, 66, 72, 77, 81, 85, 89, 92, 95, 98, 101, 104, 107, 109, 112, 114, 116, 118, 120, 122, 124, 126, 128, 130, 132, 134, 136, 138, 140, 142, 144, 147, 150, 152, 155, 158, 162, 165, 168, 171, 175, 180, 184, 189, 195, 200, 206, 211, 216, 221, 226, 232, 237, 243, 249], [0, 7, 13, 20, 26, 33, 39, 46, 53, 60, 67, 73, 79, 85, 90, 95, 100, 104, 108, 111, 113, 116, 118, 120, 121, 123, 125, 126, 128, 129, 131, 132, 134, 135, 137, 139, 141, 143, 145, 147, 149, 152, 155, 157, 160, 163, 166, 170, 173, 177, 181, 186, 191, 196, 201, 206, 212, 217, 222, 227, 232, 238, 243, 250], [0, 2, 4, 6, 8, 10, 12, 14, 16, 18, 20, 22, 24, 26, 28, 30, 32, 34, 36, 38, 40, 42, 44, 46, 48, 50, 52, 54, 56, 58, 60, 62, 64, 66, 68, 70, 72, 74, 76, 78, 80, 82, 84, 86, 88, 90, 92, 94, 96, 98, 100, 102, 104, 106, 108, 110, 112, 114, 116, 118, 120, 122, 124, 126, 128, 130, 132, 134, 136, 138, 140, 142, 144, 146, 148, 150, 152, 154, 156, 158, 160, 162, 164, 166, 168, 170, 172, 174, 176, 178, 180, 182, 184, 186, 188, 190, 192, 194, 196, 198, 200, 202, 204, 206, 208, 210, 212, 214, 216, 218, 220, 222, 224, 226, 228, 230, 232, 234, 236, 238, 240, 242, 244, 246, 248, 250, 252, 254]], RAW_PLACES = [[256, 262, 268, 274, 279, 285, 291, 297, 304, 310, 318, 326, 335, 345, 355, 366, 377, 388, 399, 412, 427, 443, 461, 481, 503, 526, 549, 573, 599, 627, 657, 688, 720, 752, 786, 821, 859, 900, 942, 985, 1025, 1062, 1095, 1125, 1153, 1178, 1202, 1225, 1247, 1269, 1291, 1314, 1338, 1364, 1393, 1426, 1465, 1512, 1569, 1633, 1700, 1772, 1852, 1945], [256, 264, 271, 276, 281, 286, 291, 296, 302, 308, 314, 321, 329, 338, 348, 358, 369, 380, 391, 402, 413, 426, 438, 451, 465, 479, 493, 508, 522, 537, 553, 569, 586, 604, 623, 644, 666, 689, 712, 735, 758, 781, 803, 825, 846, 866, 887, 906, 926, 946, 965, 985, 1004, 1023, 1042, 1061, 1079, 1097, 1115, 1132, 1149, 1166, 1183, 1199, 1215, 1232, 1248, 1264, 1280, 1296, 1312, 1328, 1343, 1359, 1374, 1389, 1403, 1418, 1432, 1446, 1459, 1473, 1486, 1499, 1512, 1525, 1537, 1550, 1562, 1574, 1586, 1599, 1611, 1623, 1635, 1647, 1659, 1671, 1683, 1695, 1707, 1719, 1731, 1743, 1755, 1767, 1779, 1791, 1803, 1816, 1828, 1840, 1852, 1864, 1876, 1889, 1901, 1913, 1925, 1937, 1950, 1962, 1974, 1987, 1999, 2011, 2023, 2036], [256, 261, 267, 276, 286, 296, 306, 317, 329, 342, 355, 368, 382, 396, 410, 425, 441, 458, 475, 493, 511, 529, 548, 567, 588, 609, 631, 654, 678, 702, 727, 752, 778, 805, 834, 863, 895, 927, 960, 993, 1027, 1060, 1093, 1125, 1158, 1191, 1223, 1256, 1289, 1322, 1355, 1390, 1427, 1465, 1505, 1546, 1589, 1633, 1678, 1724, 1774, 1831, 1895, 1968]]
const BLUE = 'blue', isBlue = table => table.length === 4 * 64 * 64 * 128
const NOISE = Uint8Array.from('e8ed9455db2fa4d28543785129078f693dd15a8682eab45872afd92a9c8f13abc58a2731466e8c16d4d2b67c30158c8854ecb7521a2f376d987f16f1f8c5ae13e7db80b64b97cd4891f4c30ef25f26d24c83defc90ca4761caaf90533c11b2e7165bd2054cf9021dd1b537d1663b90ea2350e90ebaf108269eb8511ff6700f454b00ca8773a018fb497de6cac5f15b92d61c145eabb5591d36db01f55264b84e87106ee4dbb2a9801d3c71fea759deb1360985cde39651a5d302bb8d2a537b790f34bc5e12e1652a0bcf39acb7808b28ae67ea04289c732d54360c89a6cf5a6d63888aaea365eb988f3bbc58fe934f78accf6743458c8f6bd49c154ca3ca77adb63f12ee596df64eb11c022f6ca7fe4498eb70a7ed202f71f744ac9ed70b30e3fdc5095f97243f4bf5c84a940b22f4aa1d41cb80983c0bee49cc6436a0ec55b0e6f23875a91cff827367e13553ca7de400a53146ae72c5ece0d822bbd308f4f00c3fc0d7394e60e64a7214f08a271286d43ac2ad10d7f31167e23a21c9fe618328b4ecc1851b229397b439e0a46319713f03b9c2488693eb8eb0485379be262a629ce3715cda71a7c36f97025ee8b07f77f34fd76e11b852f6618e181f92c72d9a0b6f90dad447ac25fda80a1f76f217cb5f69dd50b71f599a1e657f81574ea9b622549cf1061c5491c7dd1fb5ac59ce310b76f9ae663a3db9bf949e4765db19905b6729c37fa8ddda5e7b88da1d86ba4df6dc3f046b6709d48a1f32e5c1a86fc7f9353ab6030de82d40e5cb358cda359219ea6523a9848c2df9d2b43b69b48e23c477430e66c13e9940ded26cb1b99e22f49b33f90bd4614693bae71d3b93c12b688efaa3bf7a28eeab394168d3f06d98430f94db226e841056eb0580dd047fadf33ea61ce44930050251f62f32eba0a4527790f9ac21ddc22537fc9d7b4314105e8d979fb0e57a622ba89d815613bc5d9400cddbe6bf3057259adc6541ece8405df9bba2e86a12349b067489254b46ec8881c60ea572fc2e21eda4d0056adfe57d41471582c4ed50750396aa3e2674b5eae0a841ccb7d58aac22f95b37f2b67782c900ee6186bbff97bdc3987507df580b3e258de2a5487e5b50a9b447fedb68a2d4214bf93e54c6bf14d3490ff8e0bb276f44a8013a73fba20f00a78e73161ba5910e368de47f7ac7e3ffa75d13e05915bf5c3138cd7aa7c952687a8e13b7b029740beed92833871afffc920d49bb622e7c562f09f04e7821d49db1683c2a8ed42b459a886d223459ac1b404de28ac3e61a63d7794fb4e19a030f82c6208d756a0cd8f543881b5087ea319d6572ae3671e9d27e971df97e54ccc82d74dafdc23fb7d35ab01c46b13e2c00cab16f67deb22a97f4db661004459fec3611f85d8cc20ea6b05c51cbdea2775115b4e0dfc7841965a2f45b930d774f18a3cf1550d6194dc2bfa305fedad085961eb9753e90cdb1a86c101b3ac7eda678dcfa4922a70fc0a62e7ca1ed03acbef62b17cc540ac7cc152b6492b5d82056d3824b3098636a0c548b28d5f9926549a4fc863a149b3682fc402fa3adeecbc0932c35abf35478cae338159f7609244d89ce6a88413d18f1ce8a3dc7b1d5ea904c66daf2ad03f1a836507cf901273e5278e3f1380c55598f442ef693c53e50551e11948e55e3eb54ca7236ea164952858863c05f98e33e80f85f40fc8f431daa5f19a6ff054ec6c0e8f27f339e6bdd07238ec872ede08508bed5592678720a4764d9be60889f27204eec927af3fdc06be3261ca5ea56920ba760662f098ca21864c13e587b7f6cea9e87ea345bc3dc9a2fbb6cd49902d7fb85c269efa7727bb932fbc66bb80d413e789d94cfd52ebbf04f1d2996e14d8ba50327aab6e901bbe5717bf3ac2199822d3e761ca0c7e401cf5ab0751f47590fba6367db818c14f6bf4d82da060df1ab75c9146da7013c47d53f90a2ef537e7cd42fb3d8e2844e25fdef3b948106c0d53244111da2af788501b4464277cd6f23a0bc170b502da9930fd8450f9062ec29c5f21b006761a3f87a06d174cba80552e9db7d72345b872e64c82e44da671be4dab5435a067d7af822b54d99e1fba2b4319cf21db439eeb3502b2754cc92a9e34d52c7b15b8f98a21d6957bb09d7301891f93d4a1cc7705a96b1b9372db9aae76b2de9c8b670593ef7ed890feb81253cd9ee434478f52bb6d05d82fa2487b6d14c578ea9fc3a0d8553ac39ed834e6c174fb1d538aef0f39cc21a40a6b28d510f8890bed8e1235c869a3bc7136c568d2826de78460fe137789cc5e1af68353e7a861ffc3923d4b62a71f5fc04b18d8a55dcb66380a53ec97208f35c12eb74118e46a08f651cfbd4123ba31054c8f25aa891668a8df27fb13c9417f84c6eaa1f247a70c4c632d4a821ee52b7c11a32f08694ed110b548d0968963f1ce97eb5f63339729d4b27afb4501ee4f1de0aa4b08cda6550caa39adc14796e08f2bb0017d1d4a800f56e7de05c348f6348c6ea422f149bff072cd38b1fec954ea0865ffc33c8c33a01934e77cda57a684eacb63e140ed5c00c17c953da4eab0371c6e0a31de89f0c499e176f8b29bc950f56f8cd6b28aab74fe8c671ad41d5e358a12b08dd5cf77513c1c96b07829c386652199fe3323ef40d675510de42249d4af4ce5a8fab539e3a4207a9ce08da909d2f63dbc76049b2f44861a6a4604a38dbb51907b57f7bd7ee589509b0e92e46d1c389f03b7759dfb6a34e3527e16975cd47399bd7326553f1dba3b0e43640f87b749c4522aed38550327baf24da092c86636ec0a4d15f189cfee5337fd945aa2f73cce759178bb9f18cbec876eb9127b389764228d5cd269488bbc345e1165b3487b0a5193e769dba0e5dd9e71d23d26e93f06e0aa0522d34f01cb26c23f28b0d076f85e22d9341fb68608c9bc2f6af0a225ed5b08b8db70e163a5c67de130dd1ae31d96600bc6e1afdf812b78c9250efaa373cb9860aa06447327db601ddc0942bf1a5bd40167fa602343a23afe86c1fc04d03fb7009f16c1ee06f872cfe4972fcd90e8ce1e87331f613509fcb7577cc489b34d8e6a985e94fc79a866f57f4a9b2cc584ae629a48d021ff6b41e4c5088f3ec062e6944fac028e5aeb28b8a65c627f38f1be8e44996c4352a63be46edd80411f38f27c35dd9cf8b901a5c53f7098e785a32dc64f3caad77515df5ca12859ba7efd55d97bf339624d95bc1b3950f6751c642540b2c99b4cc25f891091f41f632bf811c2e634b0294cd21a8eb101e353194be207f7bc6d9354ad18977643da5a188d34176cd927c53e1194651fe2acca9558c124fb16c90df7c80481499a26b6eb9f27b2ed54106a3e8f5676f3bd216a3cf4639ee1b0085efcba720047d66da212853aa7402ca49ed3294783d10aab4cd2bf89fa6c06f673a8e544ca2dae48d6a55fbc3b79176ee0559d3356dd6737bf9cb96e90237e1bca39d58231cd1c93b6fda0d2bbf93290fd76aa51fe4a872300d7351d6ca63a73a02f7fe15cbd12f25979c5641a4397c870e2ccdc235b19e7910ec8198b1679ce92244489efcb9834ee46c108bbee84c6006bc6ff6db472ce3788561492de5d20c81f2b7ae2507cc7017fd82383cad6a28f07cbeea4289ac572f11d34c459d640f27518ee5fabfb7125470f7e540576bd510bd8cc03c87df04b7fbfe993d152bde96a45a527d87eae34004dacf18fde2ba8154509ab82d24abe74ac40b3eb4535c760a9dc2b567310dc5e76db4f61185ced397a1095264f92f10dc9e12c3ab1836ffbb08507ae29f2359710f05d06493cd244781b7030fc0a452fd37bfb0689bf0ea760b309684306c26ada3ba883ee18ac328444a937b15dc4951883470afd1533901bcc81335aea80b5eb2956a10356bc8d6190ff3f67a634dd56f2206f9ff91ded1153b50ff8aa8002f99722d395a54392b15de8a8db1a54a67d4ca378e716a5375ad1ce49d48c6bba477dbc98f17f1db1f566cead57c38ea7589141ac67d2548dec3a96d18eefa784fd2090c7354fdae9902e6fe5169a0ed2603ccc77865faef6b85bed9105cd2867d7933fcc6ae737f4c55a29b700f31d8b0a7888d70b7184b73c85e2986d44be3da4597bba3cff1ad807dc3e04628fd723ea85c50f5e92db0c732d6616a2540fe2a334d4276aa3e739932eea0271e823dd1ab42fea1c38c220aa45f51cb1533b1d76b91f5cf39577105df3c88b4bf17338faaee421b1d3692d72083374ff694b81124e74ea10925e1f23dc7dc28a5ec351eea511bc42a4285bf6ce2a31d71ce565c911e75c00708fb6667183c5fc40b0693f1d51f0b93b60f49db8e880fc3fca7af81d8e40c00b86570b854f9c39b54c6b85e0527fb685f8690fce7c672386e95ad442eb6401ba2ccc34b7025fb52dad5686044f993b0ac545acd2c7af26bbe1a6fdcd0ca44988d2b08ba50649e1a7389ac53d6cf25defc5906f097183b35b8c2741d32daec3e45939f12eab5b259d09f8a8d394277cc947ce14335e1b9067b52351c96cfe9834aeffc4d0a2f9661190fe37079ac34d0c53d280e335abd7c10dae922588ddae4189e866862ea3d069e912c17bd86df2815eee80681e409a771453386186db35f60c6d48fb54942f1ffb600444a78709793015dbacf847de02abef96ba7f468528ab1d9dd308b77fd453814d7bc64eee0582517ad693ce49d51d9ca306ba5515e2412a6c16582bcdd45bb88fda6124f69dbb3b1956be0e4a946048ff0ba63715ff9002d74cfb700a953e8fb420ad15b637a81c24e479ca01de3c9cdfb9205f73b35ec99021bdd662b38a2bd1b8ef2dd291ec8d534415be2978f4356200fa1bc862f2c5547140fc9739b22fdb0620a26aaae527affc6708b670eb4e7fe1278ab36ddf98b633ea8d447f022248cc14a08e17c17897f06289f422b61c7ad05cc393695d34af1bb33ee449c76bfb38e07d4ad36cc152ab3df666b1f3850947ebc017962aee16d8790de54ac79e5c751893663bba26c7a26fe0904bad1db884d15dac07467f2eeaa9561ce275aa6ef088dc133f5cb3104d2ca2812a34b31b4b90e71da14a0ce275b000aef697e9ac7545ee59336cdf25c51cddaf57e8cf51b524fc0bb6e1cd7887c56291c61a94025285c90f9ff31897de0a832e49175fc464923d8eeb4473a1553f908c5700f23ed944c0f30f5e78f13a8c1f63d58757db41942acf79d190ba0c8324cd4e07e731954bb8f686d86199d9c354fda768d8f265c65e39f38766ad2965de5b3ab1611afb0088dfaaf302884b71311b7603943d8a79427e2e87104ae32d188c2dff70d9bc6c25b65221764e64b55ca0c87ba0dd2af807b561ac09e76fb3fc28d9a4741aad81267dacd99405b148c82ab305f97e2fb364f913a72e4df660d996b16a8dc4127f2b52940dee348b7f1545cf0a802cad0e92d17a23cf54f21c87d803733fdd9467b1227d46b65ee999cef74aa560fc1de0c8a5d452fab49f50f5a66a43ae3718a0fb39ddabcae810f23dda05f43e1172af5dd028f932ce8a1b4565c23d8ec65bf8b83bc2104e6ce6947cff4d8130a9e6009c3b58e565d49248187f3bf2245cffa6da49c020a86b0db7e1917cb35a87d67549bb17a9e01f9bb03499bdff8755cc3945eb0e9dd010b403539eb8d13cca5797335d1b9b370f61b83cdb02e2578dd444719e5304683cae86229f7759b4e64bd7369b54729e5427d0a1990c61e62f806203955a87e5bd2b5102a664bccb6748df71c29d7c0a8e2fc2e35bdd0897b1317a06b56dfe45c2f239592dd339ed1f31f32edd64468d32d85be6164ac210a109eea384ca5877356cda2f7c0224851faf6301f6ce61c589d915745e9eca10f76b1bef12b6f68bd054cd49b2eb2b916c8903cffe10c60beca3773fcdfa43b51bb948ec7eff33a01a78f83fd2571ae2048e26f41826b1d037b97a8624b066ec4ed963e3881c9c7a2696dfae8407b0637b98a85b8035f8b26e8f0471ad6e2984dc5f771661fd2fc2f99982c6e751f0cb49e8d284bb7a2ee2423ff7a8c326703da527afc96832792eaa0175d6186fa00df427ba6341aa69b64319ff5186279a72f49ed026c90762d25f9dc5842cea7d4590bc6baa5eee4983f35b1fee40aa7d14891fbc2750d137df4371013bfa5596ffc226e400cc9c05a929f7a13bd7f2be7835fbba41a3189b6301451eac3c7da8699e133d5d1547980cb4806c0b4df2a86ada81f14483eddc48cf4ae3933c85de40c754ed8c25d23d8edb64900cc26de73b5e016c44958d4bbae6064061b89d23a0f917d23194b96d07a544c9a107f834c2f2ab4595ff79b914cea8ec6c87b12d4bb9446e3d7ae85371df43cb5c840542ed109628c4ed7e35abeacf66f013c41536f17fb4e0aad8c063df259aed618414cf0c551e7b27a00465f18c2657f9ce23997a37a20bb858f10da430bad64da30987c1acf319b7e01d882374daeb1f4fc5683e537a0fc71570dc2bed72398c55be2e5760db1da10254ec8a5620c313da750280d997d3411fc626901e68e92c7068afcb527e0a52b0d7572e8330799957bfd25b0a97255c8b335ff949c5a716d13efc86b892edca578d3f98137ab10e7b51e216df4fd16c95a7734efa782985ff53d42b488ed2593fc165f8ac8c3152f68709e1cdacea56f23fb084661db3d66c10d88904cd7a43c89d3f15f0b87e3b55aee7551e29b58daa6bb2ee8a3694b3f7df1386f9a3de852c1c86e4adbbda2dee823ca6c761dd0ef216a68d01723c5cb399496020d83315baf0c25fb9e24dd5a63cb869a4801de43919df22c71152cc1b7f90e66dc506927baf43055e14a9c9733db4952163168a6ea14818db995f2392eba744fc3861f626daab72620f99c4fd2a30e27cff5103f7350c52a0fa0e513c299b40351c644af8c1624804561161a508732df04988b464cbee20bbf785ca2f73e60fab7b548d6e4916d36837946b1ed48007fb3e76bb41e56cae84eb9ee435b84a00ae2853fc29eac797b0ee6800dd2beb497cfe37b4da0ce4c6853ff0c54a0d7322bf9fd3108e5e15c9d747ec61049db616aa3b9570dea974cf1867c29d76cb61e49dcfe0977b0dafd278ff8dd44bfcb9835f1bec329a497055d74f02e19a14b187fe12c7e4a1269b7ca01dcce0732fe8624cc6d2018a7db73751064a72a31ae77df18bccb331601d7cd4328a48a6568001df97c345219d5c226ea0077cb967cdd9660348bcab65f18329ac22844bd87342cf5cc2174925eb8b46d03ab41fde09b777024e24b63be3259c39c02a965027d5a2cf7327d60dbd1389ac6cb8456cdd3d54993a0edd41c504ff894705aa58c5ac2e8a5493ff2915e07dbad92e6dc755911834660f9f46f5285b1dcff4229fc9ad451a5780fd6bb9e812d4549a2cf1523e80e67aca24e80d417ffd56baee2ea4f4870aeca183ce5002be788546f153a42853fcaa69e150896ec502a2771fee74491d63fb51a88ae136f4223f79f026a801e673b26778bae35f39d2b17bfd410194e81db0365bcf8394f22dc693f0852fce6bd7a2e98ad1a885e19a760173e91e63fb82ea0fc01435ad8b47e13fdf9515a2b81d5e90365fb29bc806d010995701cf6b96364dfd1498ea22fd07cf2c7a4be08fce1596dc07be3ce7536dfb4ab108c6903cb508ea256ebe76d0ca0ea3846bcb9f1ff1459e1c3c71a42a6637afdf64d95ba066d819bb68411e875b0943b00aeb9112543d2d6b024e2cb259d7bd3c58b53178a4569f79e8530ec177bc69397cf863db2df4b187da2365799b3e7dd29e3b19b9d07354b83a66af53996196d5b01b98346732704bf4841ab8319fd365abfd56d47f4f92c2540b9c57824ce712fd3745b98a20e768c086db04e89d12832a753efe03927df900deb565a8ec7edf367848f6be90e7c793d46ec9378e10a084de0acc3621dc3eb36bd1971a4504e0c023498eab12640849fd3fe443f8c72555fda3502fac0cef85d141c913ec3b08fe6e22d6ade9bb2fa260d676ed0a85223e6812902cd96916f0c428fa1dc57658b07ed81353cda942f51b5eae7cc050f9b717c58b42e426a64c90ea38d2239152a96bcc0370df4b7a19f1850be3466bf32f779d5ab2f467961af0256ebdfa86ad5ebc05c652eaa7df5da090bc2a6a02b18c63d747f8956242279b0d7eb946a272568ae471490d75c3590b3fad2851e09cc98be4b347eca63e9b884f61b39f2aa00e3c94f66c8a0f6e22c563e8452a69a24d9ddb612fbf58cc632a7f0e874acd07f425d389255d0fb85125aa5d9eb8d604c24bf911857f0eaa41893fe47822c2153b78f7913e752c83c3177602d8a67fef20198b0db13aeea8cbf555e42f80d72dcd34ba15cffa9038ecb5e467c3b34c15ff4f0a6731850e50d37db513e93bd184ebc86721b134d697bc8138931fbfd604e15624aa70d88702fb93c156a5f13b8dbf4e9830abf682e2a7d34cef1020785c83ae3ad540d73bf2c67db406ac4b61ef89d3631ed0bb4aec2459fb8e5cdb3455cd42c591665ed903503ca36dda095097e40c915f8732631c8d40911f3a88d77a25a192c9fd92c9ea2707e0967d0957bd1252aa0fed7914ec490df0ca6af7833c7ece09f13a15ee47b31d49eb1864d0991677e102c96c1d39760b74c689fabc32ee0665992dbd99612318db5cf710d5a70f49cc24866808907fb631c3329009b893ec3cf61f882470b8871e9246aafc438861def725d4abc6f82976cbff6200be5bd4782d561b744faf543ade4ca2f4663f8cf59a41c05b739ed652822d4895c02ca387b9529c762e64d0ac88be2f4461da3bbd54954fd1b45bfe9f216347951ed173c7f0725b0f84e89e40c38e95537d3991e55ca1f2cd4fd50ae76d1ee776ff10aa5774d2bbea9f3df9d72ec1751abf23a84d3db96a024e6ca3d45529a74ce083183eb6e1833bf192c8638c28c0109ad904dd7537a8f32d36aa187fdaa5165bf16f44e61ec1fda4880a5136d793a2f50e8dd72ae3188e20d71742bcd804ce6aab482a1e96c6e1ba3ca175293aef1cbaf0860ebe4b163378ac249451abcb5a457e0eb9214b0851d515436c70e4368fdb66e210855490ef78b0310dafe27cc52a58fdca723daec5097916fe03e67d4bc752af44b11f8e0ab3dc66b4f1016def87b802db2a995d0038eac27ffc6b0d793ab6604076ab62f89c659aec33aa8d50e51382d9bc4d23641749dd0fe6a262c63854d02874d98bb7e1604ed9b9018425b2c35bf593ce8d366283bbc90da058b8045b99dcbcf717ca2e95fa77843b680eb270a40259e41b57d030af4cb5649afe2489e22c6ce1d95694700b4e983bb4432a9d3575a362dc8695532fa511c1b754e41fa8f90edc34c30f30c57d0964f027bf3fe65279fba0809ff76583b0580cab841eaf46e9915d2f830af67e3cf64ddc1781d96816e39abbf70fef3a49cd21f28ec521710f6e328354185bcc16b3f099dc36cf4f96dc678aa46feb7228d71151ae0678b896357a49f03dedc78255ee79d050fec718ef30bb1bde44ec89472add9f63c2215b96794fa7ea2159dca3175c9ba8630598165dee34ca1b7d39f58ee027f97bb2310cf5a43ac5981362a9966fe03b0cad3e50144820a2669482d7754e9b38f74ba6c679ddbde1914fe9411e85591bf18813b12ef311b50d98e23b86cfeb33d04cfd0ea3c21f93572ad612990ea6168d5c44a32968f7709d0966a2f07a1348ec8bb5e710d48b6193b64e8ee4c001fa2dbde531da087244a8d123bb116c45c5621f87ca6e48ed6d40b0db580fb4749742e9b175c8ee7bd61e5cfc00a7cb1d63b381ea2990043765cd2a73a7c53de7926b36e8794c9e4adb3551bf6da924746a9e108756e52b62d8ab75a44cfc8a61d42bbe72f18fc5412db2e4ce360bbe86a0096434ad4f29cd3e08f77a1b36725975cf4f719367bb9cf6066f9fc85ad39d07a9e15ca712b28426e93c832dd8422ace86228dfc29996543b3ca3a672055e9ac025f1f47f55cdb8e1292fa580f7fb104ddac54c000e7a664f89910f60c429618d2bb3cc4998d4ef1183fe0603fc743e29808d61a3ca705db6a1f5883e44cdd55c1ff17d1729af6b275c420dccea7e2349719fc27c34e2ec050e91742853ef0792f4df47338db0b9ea603befa71a5f76c34c60b5032bf0ff1811ea7b2ff997421cc86d8b383a02ef946b338db9b20d648721af96eaf723c0c83cf3e70b9edc1f74a6ff81131e706b99366cc0495bb2a6f8e45b06ce852ce718339dca8601198392a8b9e53ec065a6c12905b8f6c2804bd59d0a55c0ae4743789bc7df4b30b58b0d6850acf9169ff50c26445985c018fd4aaf860abd777cc2476e85b8c421edb45f69d306a194e7cb601ed641580fc6996ce338729b155d5b82a43d45b86350f63248aae5573cc6b328f1af97e47f301d9ab30f4842d9ff116a7fb06952ecef367d5b24428a03eb8d54fe9a613f79171fa8d153082df9aa812d12f5b28ae76ec1762ac5d22e545a82b7ce71acf21db481e95427ee5194ae49d4806dd20c463a57b0e581af2c2e4a55a99713fc94db2152efca173ed0b3bfe8058eaa21edd68aa8cb0e007ddad2395efd055b421a2688e4de61652cc09784b2db2437cc04a8d01a44f1b7cfdc781149a7c0e63d639b84e2ecb6cf6b6234e6cfb7293e561d63d8142f93ad4a86d8d10d1379d53e2ad76b269ec1cc32e91602ea3d37f30ba9ae729c191dfa7668b0c3ec327ddabf7026fc88a501746d489af1476c0027cb625e113f45b3b688611d84a700c993ddd19e6bb22789abf41e7a9c3628fe9246ce8b6568aeb60d9065264de27e1b22a5b8214d4a10843a1197dc107c83915bf0b9429c8a41f8fc74003c6fb64aeda14683600fb2388579744eab68c0b67c8fd64460d7f5c33e98d2044b762fe4101663693e3ae30e998bf2a62c14de8379d3f6c994991cf1eb7c442ff5eb31ba8f766c4733b50cffc05a13e65135df5083fa0971d32e32eb038a58f2af9a64c6880fdcfa5ea6f77ec8eda5b95e5ab5d80dc7cc05abe00e76b95217cea3b964e01b589acdf9e50ca34a1ff0ab03dd5f249299111e485dbf2106409dd96eb1a85bf78adca591b4bbd0165e40cfc73289e53b4daf004d567327c9de629899535e38e2f510a9fe007934469d977ccdb219dbad055f4cb7b99438e11ed4cb1328f04c41d4b780033971bb33011f73e137222f856234af6627e4cb511fda858b32f71ec5927f13264ad0cc96f33887d55166cafb6537eae2b58b795ca5fb63c7252a938e015ef80d265d797418b36a05bb5f90b77104a8ebc22d9aa540160cb0cd06649c1dbac45c76a8cbe2df3114e82b748732a8e0d42d817cef455b77adb1799ea62d6a721b9d44efc59c676afc76cbdd904bf8fa417d8a925e28e46ca0386f0afc53773bd1ad676e29c15c7e31ba0c18fe803dbea3ac0024f7b3cf38110cee704cc5c73360c947f1ef229cddf99103f85a4e29aae36f17d06f33fb7ea4f972dbe04983274f925a212d85696aa30ff0b65e6c2a966bc8131ab6b06932065ff50b23e8e5de7845ec2990be24c8a03f54a779631e0cb3b8d51d07d57ba236bdc47220d9bd9438eb8412', x => parseInt(x, 16)) // 64 rows of 64 pixel pairs: U, Y0, V, Y1 from 0 to 15
/** For each value from 0 to 255: the step below, the step above, and how many of the 16 noise values pick the one above. */
const NEAR = PLACES.map(n => {
  const lo = new Uint8Array(256), hi = new Uint8Array(256), part = new Uint8Array(256), top = n.length - 1
  for (let x = 0, i = 0; x < 256; x++) {
    while (i < top && n[i + 1] <= x) i++
    lo[x] = hi[x] = i
    if (x <= n[0] || i === top) continue
    const w = n[i + 1] - n[i], f = Math.floor((32 * (x - n[i]) + w) / (2 * w))
    if (f === 16) lo[x] = hi[x] = i + 1; else { part[x] = f; if (f) hi[x] = i + 1 }
  }
  return { lo, hi, part }
})
function blueRow(table, d, row, first) {
  const from = (row & 63) << 6, [U, V, Y] = NEAR
  for (let i = 0, x = first; i < d.length; i += 4, x++) {
    const t = (from | x & 63) << 2, u = d[i], y0 = d[i + 1], v = d[i + 2], y1 = d[i + 3], up = row + x & 1 // halves round up and down in turn
    const m = (NOISE[t] + U.part[u] > 15 ? U.hi[u] : U.lo[u]) << 15 | (NOISE[t + 2] + V.part[v] > 15 ? V.hi[v] : V.lo[v]) << 9
    const a = m | (NOISE[t + 1] + Y.part[y0] > 15 ? Y.hi[y0] : Y.lo[y0]) << 2, b = m | (NOISE[t + 3] + Y.part[y1] > 15 ? Y.hi[y1] : Y.lo[y1]) << 2
    let e = (table[a] << 24 >> 24) + up, q = u + ~((e > 127 ? 127 : e) + (table[b] << 24 >> 24) >> 1); d[i] = q < 0 ? 0 : q > 255 ? 255 : q
    e = (table[a + 2] << 24 >> 24) + up; q = v + ~((e > 127 ? 127 : e) + (table[b + 2] << 24 >> 24) >> 1); d[i + 2] = q < 0 ? 0 : q > 255 ? 255 : q
    q = y0 + ~(table[a + 1] << 24 >> 24); d[i + 1] = q < 0 ? 0 : q > 255 ? 255 : q
    q = y1 + ~(table[b + 3] << 24 >> 24); d[i + 3] = q < 0 ? 0 : q > 255 ? 255 : q
  }
}
/** One colour as the blue noise makes it on average. */
function blueMean(table, u, y, v, out) {
  const [A, B, C] = NEAR, us = [A.lo[u], A.hi[u]], vs = [B.lo[v], B.hi[v]], ys = [C.lo[y], C.hi[y]], fu = A.part[u] / 16, fv = B.part[v] / 16, fy = C.part[y] / 16
  let U = 0, V = 0, Y = 0
  for (let i = 0; i < 8; i++) {
    const w = (i & 4 ? fu : 1 - fu) * (i & 2 ? fv : 1 - fv) * (i & 1 ? fy : 1 - fy); if (!w) continue
    const p = us[i >> 2] << 15 | vs[i >> 1 & 1] << 9 | ys[i & 1] << 2; U += w * (~table[p] << 24 >> 24); Y += w * (~table[p + 1] << 24 >> 24); V += w * (~table[p + 2] << 24 >> 24)
  }
  out[0] = fit(u + U); out[1] = fit(y + Y); out[2] = fit(v + V); out[3] = 0
}
/** fine(y,u,v,out) returns R, G and B as whole numbers from 0 to 65280, as the camera code does. */
function offsetTable(fine, steps = 64) {
  const even = Array.from({ length: steps === BLUE ? 0 : steps }, (_, i) => 256 / steps * i), [us, vs, ys] = steps === BLUE ? PLACES : [even, even, even], table = new Uint8Array(4 * us.length * vs.length * ys.length), c = [0, 0, 0]
  let p = 0
  for (const a of us) for (const b of vs) for (const y of ys) {
    const u = a - 128, v = b - 128
    fine(y, u, v, c)
    const l = (1225 * c[0] + 2404 * c[1] + 467 * c[2] + 2048) >> 12
    const U = byte(128 + (((c[2] - l) * 144 + 32768) >> 16)) - 128 - u, V = byte(128 + (((c[0] - l) * 183 + 32768) >> 16)) - 128 - v
    const Y = inverted(((l + 128) >> 8) - y)
    table[p++] = inverted(U); table[p++] = Y; table[p++] = inverted(V); table[p++] = Y
  }
  return table
}
const stepsOf = table => Math.round(Math.cbrt(table.length / 4))
/** Table for any LUT, read at full precision instead of from the camera's 17-step whole-number copy. */
function tableFromLut(lut, steps = 64) {
  return offsetTable((y, u, v, c) => {
    sampleInto(lut, (y + 1.402 * v) / 255, (y - .344136 * u - .714136 * v) / 255, (y + 1.772 * u) / 255, c, 0)
    for (let i = 0; i < 3; i++) c[i] = Math.round(65280 * clamp(c[i]))
  }, steps)
}
/** The camera table of a look, each entry calculated by the master. Entries far outside of what a screen can show come from the
    33-step LUT: photos do not reach them, and they are three quarters of the table. */
function tableFromLook(l, steps = 64, lut = compose(l.lut, l.amount, l.edits)) {
  if (plainLook(l)) return tableFromLut(lut, steps)
  const f = master(l), out = x => x < -.1 || x > 1.1
  return offsetTable((y, u, v, c) => {
    const r = (y + 1.402 * v) / 255, g = (y - .344136 * u - .714136 * v) / 255, b = (y + 1.772 * u) / 255
    if (out(r) || out(g) || out(b)) sampleInto(lut, r, g, b, c, 0); else { const o = f([clamp(r), clamp(g), clamp(b)]); c[0] = o[0]; c[1] = o[1]; c[2] = o[2] }
    for (let i = 0; i < 3; i++) c[i] = Math.round(65280 * clamp(c[i]))
  }, steps)
}
const DITHER = [[0x02030000, 0x02010003, 0x02030000, 0x02010003], [0x01000302, 0x01020301, 0x01000302, 0x01020301]].map(r => r.map(w => [w & 255, w >> 8 & 255, w >> 16 & 255, w >>> 24]))
// IRREGULAR128 in irregular.h of the camera code: 64 rows of 64 pixel pairs, one bit each for U, Y0, V and Y1.
const IRREGULAR = Uint8Array.from('4bc36e9a92916d86e98a7cc737172386376dc14ccbfe12c323e3cd0656a8aa739c262d84707cdb799c749816a87ad861612378b2bc90b43467e8d8fd3b7ed4ecc873f27b6bdb80c2a70faef853c1cd89c76fdccd4b6c1e4b0316bc8526785853d38d0c2252781f14d8c147a1ccbb61c369cc228da79d53f027a7ad5273b2e9a92c2dd172d0ebc02a679cbdce361d8f2d9d8363f94b60a263773e589594671364c0d69c586e5858d99cbf0d97d363e1c32e4d8ec8727377e56227a15e632f8d9327a9523761d293725368966d20723e78d1b41c974bac288e0716fde18d02736536698743c3adf42bc8db6332473732b07246fb6c278d87fd9cda8c0769cd8838d83479e963494ad0d3449cc5372a737e1a7b469b05a52802692d32d2bac9657668d2761347ad90707272381c08734278d6c17b34ec0add62f3d2e96d0dd403c39778172eb9d04cafa37267329702f533c984e1ef91c522dd1cc90d83ad03f8894047c13690eb9633cd10b12669e738c69c7a1e1c2f9add2b8d967e943f8d6677afa878e87b4d580730efcc537639ed17e98d8cb9f07672c46bc0a1c8dcd581a971458254e0f88d9d8790a1c638d692e8736874c543e9c97bc96b6ad813bc574523ea6dabd9d07b072f63f87a4d395895a6be0332bc1627896ad24173fcc1236b7a9c92650a9d22f5818d06d29580fe2e0f84dc9d6dd1f272530dcbc852f94727b0e70edaf442cd2a3e38d2dc4ad510d0b58dad8696220c39cce8dc3c17072740ff05e070723d93c586ad1c379d27af6f8ca7469d6963725ea1433c968436e9e6c9da57871cd8e426711ceb0c36be0d12d14bf967433869a14e27e528d87302c97a618e3d63c11bc99cd29cd8c661f8bc06b22fc9ac529e0cf14b9e44072663b267b6e8d698f9c15e463de9d47b8f26d72d54778fc22f51b38cacd49e5a9d192d10663f9fbc5a3ae5b5ad163a9434d91cf1a7484dc148866d279dafac37f0b4d16edd0e23c7b4f6d82ed867856a78b62f0749cdd80da3799252ae5043c16bc907272bb47d23ca997ad333436735a64942f8b62685f2cd4ad98727bcbf6b27b9c312f4c983e92dc8c9e07ef0792e1fe5678625f96b45bda3c0f9b50d00725a4a7cc72b2d0562dc379c73638d87d4d07bc97b5262148b843c2f9c2bc9c79da3f1f93ae578cb1da946a7051e333c89ecd4942da769c17c5e931f8e972d29c076d8c672123634a7076f798e21ed037e038edd3659894662b8f8c163f832762f9bc969e878c89678d8b8c47585b8472dfc52896facccb9876bd223e06946b07128d7637bd2363e9f274d0b8a7e17b61612a1cd8d9b3369443727d47bbafd848edd889d92d067a170c38bfcd7b7a848f2f52e9856b472eb13360c9b5c4c82dd3268ad6274377a5e2f996d98784037ba498c950602db52246ec9f22492bbdc706785432f3c52a5f0f0f61c8b87af7276fad526a9372c9dbe903263db6d04368995a9f9e0c6a65ac8524ffbdd050630cd3c9ad156243266048fc3d87084eda5e842560713956dabc18c30042e1bf0ef83adb42c236ad039ebf48d3272fb034a94b92378eea72bcd3f349efd8370672749c8439394534847904bf857994d2df19c065495101c9dc3060e27026816f1789c323eac2c6895b68d36ddb872be988d699ebec9e6a2e9a873f4953cd26362ebe28dc53994154a52f4d880270d727e1a9e35815449d9d8d1c02fcafad5342f59477823e892efa16228777ec2a3c8c9f621c8d2e3bcc9e88b8770942bcc8e61a6b287cfc46913c9636a7a4338587a78d8fab9cd1663b507f86372ef263f539ed1797e309b17e8d00927a53672fac0fa23724d82a952726221736d14dd8c96a4266a528f676a094ff66bce36b4345b47f5adba1d7ea6dc91732793cb20b9cf8d95b5fd706261f69848d321d8532fa4816b86ccfac35ba52af0536c3cded630f8894e02eb8d9222637214672f8660d9cb69c1a9c030b6d9279c72f3ae02a8ca4be8b973462f8d87be95ac9ec16357e8d487afcb9c7f0d62dbe36b8d6b787b499517c58cb0f9890c541273259d6d6a7093e161147a81d27904788d52f26846bdc9692b574b927672bbdcc06b2612119728588e6b293ab586f3bc363d37adf3438dc7637b34cf9895e8c1b7b9d096be2077f67071cfd5c9451c0781c38f160dadad23786c9a98456ad87ed8c32bdc10dd9a99c8ca70892dbaa3796e23726db65767fc92d1d0d8dab9c7d0f85d8c9be632b4e137671e9763478d8cd117837271a9aa513e922f5360562a023692d1f21d0dc94fac93612d0f2d338c942c3720ea47c59cb36972a0bb83e57fc16b4f6af89d8fa362bc7362f19562d927070c1fd3f83633c936d07f4c7ab215278421bd89d4741e957212d346483d86c9c0b494326e962d52d32e0323364fca50dbd7c896263ab4e037eac8fbafc212792d0e95ad9951d8bd07dd8d96783965a7216325099964d81bc274296507ad6386f6bc032d863a766d39c1621685c88d02d07b1ac566b99ec5347a571b7a562d7b18026d4238d94396decdc3e989873cad8d9c8432332e695ade7498e1a4ba8697e87727a4bd07bcf85389d9407c3c857b962fd8f57e84cdc1398da5361368d3e979c89c17027ab69c3fc8c8d73e9e98f4a523c49c32bb837766c0d82c8647ac38d6bd89a8540056273671b272dd89cc127afeda92bdc16c93c9323c9f618943fc9639c1c1cb9e732e979ec42c38d599cf8560384dc91ed3689669fe844c75fe15bcdacbc2706062f52e257ad7472ad2253b97e6998672ad80d8d6497bf34a136e89057cc56adbe9c9e589840dd8d1f0dc8ce810669da7763d688caec068f076356fc298d907748d36cabc5f349c9c0f6b9499e73cf8552d92b6d074b7', c => parseInt(c, 16))
// The same two patterns as whole numbers with U, Y0, V, Y1 from the low byte up, ready for cameraRow.
const REGULAR_ROWS = DITHER.map(r => Int32Array.from(r, t => t[0] | t[1] << 8 | t[2] << 16 | t[3] << 24)), MOST = Uint8Array.from({ length: 512 }, (_, i) => Math.min(255, i))
/** Grades one row of U Y0 V Y1 bytes in place, as the camera does. first: the pixel pair of the photo that d starts with. */
function cameraRow(table, d, row, first = 0) {
  if (isBlue(table)) return blueRow(table, d, row, first)
  if (stepsOf(table) === 128) return cameraRow128(table, d, row, first)
  const pattern = REGULAR_ROWS[row & 1]
  for (let i = 0, x = first; i < d.length; i += 4, x++) {
    const t = pattern[x & 3], u = d[i], y0 = d[i + 1], v = d[i + 2], y1 = d[i + 3]
    const m = MOST[u + (t & 3)] >> 2 << 14 | MOST[v + (t >> 16 & 3)] >> 2 << 8, a = m | MOST[y0 + (t >> 8 & 3)] >> 2 << 2, b = m | MOST[y1 + (t >>> 24)] >> 2 << 2
    // An entry is ~offset as a signed byte. Halves of two entries round down before turning back, as shadd8 does.
    let q = u + ~((table[a] << 24 >> 24) + (table[b] << 24 >> 24) >> 1); d[i] = q < 0 ? 0 : q > 255 ? 255 : q
    q = v + ~((table[a + 2] << 24 >> 24) + (table[b + 2] << 24 >> 24) >> 1); d[i + 2] = q < 0 ? 0 : q > 255 ? 255 : q
    q = y0 + ~(table[a + 1] << 24 >> 24); d[i + 1] = q < 0 ? 0 : q > 255 ? 255 : q
    q = y1 + ~(table[b + 3] << 24 >> 24); d[i + 3] = q < 0 ? 0 : q > 255 ? 255 : q
  }
}
function cameraRow128(table, d, row, first) {
  const from = (row & 63) << 6
  for (let i = 0, x = first; i < d.length; i += 4, x++) {
    const t = IRREGULAR[from | x & 63], u = d[i], y0 = d[i + 1], v = d[i + 2], y1 = d[i + 3], up = row + x & 1 // halves round up and down in turn
    const m = MOST[u + (t & 1)] >> 1 << 16 | MOST[v + (t >> 2 & 1)] >> 1 << 9, a = m | MOST[y0 + (t >> 1 & 1)] >> 1 << 2, b = m | MOST[y1 + (t >> 3)] >> 1 << 2
    let e = (table[a] << 24 >> 24) + up, q = u + ~((e > 127 ? 127 : e) + (table[b] << 24 >> 24) >> 1); d[i] = q < 0 ? 0 : q > 255 ? 255 : q
    e = (table[a + 2] << 24 >> 24) + up; q = v + ~((e > 127 ? 127 : e) + (table[b + 2] << 24 >> 24) >> 1); d[i + 2] = q < 0 ? 0 : q > 255 ? 255 : q
    q = y0 + ~(table[a + 1] << 24 >> 24); d[i + 1] = q < 0 ? 0 : q > 255 ? 255 : q
    q = y1 + ~(table[b + 3] << 24 >> 24); d[i + 3] = q < 0 ? 0 : q > 255 ? 255 : q
  }
}
/** Shows an RGBA picture as the camera would save it, before JPEG compression. */
function cameraPreview(table, rgba, width) {
  const out = new Uint8ClampedArray(rgba.length), even = width + (width & 1), line = new Uint8Array(2 * even)
  for (let row = 0; row * width * 4 < rgba.length; row++) {
    const from = 4 * row * width
    for (let x = 0; x < even; x += 2) {
      const p = from + 4 * x, q = from + 4 * Math.min(width - 1, x + 1), i = 2 * x
      const r = rgba[p] + rgba[q], g = rgba[p + 1] + rgba[q + 1], b = rgba[p + 2] + rgba[q + 2]
      line[i] = byte(Math.round(128 + (-.168736 * r - .331264 * g + .5 * b) / 2)); line[i + 2] = byte(Math.round(128 + (.5 * r - .418688 * g - .081312 * b) / 2))
      line[i + 1] = Math.round(.299 * rgba[p] + .587 * rgba[p + 1] + .114 * rgba[p + 2]); line[i + 3] = Math.round(.299 * rgba[q] + .587 * rgba[q + 1] + .114 * rgba[q + 2])
    }
    cameraRow(table, line, row)
    for (let x = 0; x < width; x++) {
      const i = 2 * (x & ~1), y = line[i + 1 + 2 * (x & 1)], u = line[i] - 128, v = line[i + 2] - 128, o = from + 4 * x
      out[o] = y + 1.402 * v; out[o + 1] = y - .344136 * u - .714136 * v; out[o + 2] = y + 1.772 * u; out[o + 3] = 255
    }
  }
  return out
}
/** The other way round: what a finished table does to every colour, as a LUT. Reads between table steps. */
function lutFromTable(table) {
  const n = stepsOf(table), bits = Math.log2(n), top = n - 1, off = (i, k) => ~table[4 * i + k] << 24 >> 24
  return makeLut(33, c => {
    const [r, g, b] = c.map(v => 255 * v), y = .299 * r + .587 * g + .114 * b, u = 128 - .168736 * r - .331264 * g + .5 * b, v = 128 + .5 * r - .418688 * g - .081312 * b
    const at = [u, v, y].map(x => Math.min(top, Math.max(0, x * n / 256))), i = at.map(x => Math.min(top - 1, Math.floor(x))), f = at.map((x, k) => x - i[k]), d = [0, 0, 0]
    for (let k = 0; k < 8; k++) {
      const p = [k & 1, k >> 1 & 1, k >> 2], w = p.reduce((t, x, q) => t * (x ? f[q] : 1 - f[q]), 1), e = (i[0] + p[0]) << 2 * bits | (i[1] + p[1]) << bits | (i[2] + p[2])
      if (w) for (let q = 0; q < 3; q++) d[q] += w * off(e, q)
    }
    const Y = y + d[1], U = u + d[0] - 128, V = v + d[2] - 128
    return [Y + 1.402 * V, Y - .344136 * U - .714136 * V, Y + 1.772 * U].map(x => clamp(x / 255))
  })
}
function crc32(bytes) {
  let c = -1
  for (let i = 0; i < bytes.length; i++) c = c >>> 8 ^ CRC[(c ^ bytes[i]) & 255]
  return ~c >>> 0
}
const CRC = Int32Array.from({ length: 256 }, (_, c) => { for (let j = 0; j < 8; j++) c = c >>> 1 ^ (c & 1 ? 0xedb88320 : 0); return c })
/** Camera look file, .ALT. Layout agreed with the camera app (LookFile.java); numbers are little endian.
    live is the matching live view file, whose own checksum is stored so the two can be told to belong together.
    kelvin: a fixed white balance for the camera, or 0. It takes the place of that checksum, which cameras ignore since 0.7. */
function writeTable(table, name, live, kelvin = 0) {
  const out = new Uint8Array(64 + table.length), v = new DataView(out.buffer), encode = t => new TextEncoder().encode(t)
  name = name.trim() || 'Look'
  while (encode(name).length > 31) name = [...name].slice(0, -1).join('')
  out.set(encode('ALT1')); v.setUint16(4, 64, true); out[6] = stepsOf(table); out[7] = 4; v.setUint32(8, table.length, true)
  out.set(encode(name), 16)
  if (kelvin) { out[48] = 0x57; out[49] = 0x42; v.setUint16(50, kelvin, true) }
  else if (live) v.setUint32(48, new DataView(live.buffer, live.byteOffset, live.length).getUint32(live.length - 4), true)
  out.set(table, 64)
  v.setUint32(12, crc32(out.subarray(16)), true)
  return out
}
/** Programs for developing RAW photos, for RAW-LUT. The numbers come from RAW for darktable\\profiles-2.json, docs/LOOK-FILE.md has the formula.
    matrix, curve, matrix2: from sensor light to linear sRGB, as the program shows it. light: 1 when the program adapts to the colour of the
    light by itself. norm: -1 for the curve on each channel, else the share of brightness against the largest channel. fade: from here to
    there, as a share of the sensor's range, the look gives way to the plain photo, so blown areas stay white. keep: the least share of the
    steps between tones that stays. like: uses the numbers of another entry. The first entry is for "No preference". untested: nobody has
    compared it yet. hidden: only numbers, not in the list. */
const LIGHTS = Array.from({ length: 897 }, (_, i) => 2 ** ((i >> 6) - 12) * (1 + (i & 63) / 64))
const f32 = t => [...new Float32Array(Uint8Array.from(atob(t), c => c.charCodeAt(0)).buffer)]
const EDITORS = [
  { id: 'STANDARD', name: 'No preference', like: 'DTSIGMOI' },
  { id: 'DTSIGMOI', name: 'darktable, sigmoid (normal setup)', version: 2, light: 1, norm: -1, white: 1.0, fade: [.6, .97], keep: .25,
    matrix: [0.4720413230403538, 0.26483592987833954, 0.2631227470813066, 0.12227251073726547, 0.7790436632828476, 0.09868382597988688, 0.13315583895212457, 0.1893356397331182, 0.6775085213147573],
    matrix2: [2.3976697298028493, -0.5407395231316748, -0.8569302066711747, -0.3969362192710031, 1.4183925484330262, -0.021456329162023006, -0.4833576843855826, -0.14582492707820402, 1.6291826114637866],
    curve: f32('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') },
  { id: 'DTAGX', name: 'darktable, AgX', version: 2, light: 1, norm: -1, white: 1.0, fade: [.6, .97], keep: .25,
    matrix: [0.4766380869730046, 0.3567507613291042, 0.16661115169789117, 0.1564950604945492, 0.6985493421938547, 0.14495559731159613, 0.14480041110920966, 0.2208322053406734, 0.634367383550117],
    matrix2: [2.392350495348314, -0.9767257122093014, -0.4156247831390124, -0.4356937264724664, 1.4965066108788967, -0.060812884406430366, -0.4853562785732355, -0.22825456158373333, 1.7136108401569687],
    curve: f32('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') },
  { id: 'DTFILMIC', name: 'darktable, filmic', version: 2, light: 1, norm: 0, white: 1.0, fade: [.6, .97], keep: .25,
    matrix: [0.2527926649582841, 0.7454357833416332, 0.0017715517000827172, 0.061148673317753775, 0.8013920692751966, 0.13745925740704965, 0.012095982651209987, 0.5416814821250945, 0.4462225352236955],
    matrix2: [4.764732921438068, -5.538538359772625, 1.7738054383345574, -0.13210297088171966, 1.429659104838452, -0.29755613395673236, 0.5535323170821762, -2.324911950243293, 2.771379633161117],
    curve: f32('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') },
  { id: 'DTLEGACY', name: 'darktable, display-referred (legacy)', version: 2, light: 0, norm: 1, white: 0.7109375, fade: [.6, .97], keep: .25,
    matrix: [1.353980694411998, -0.5807710686275505, 0.22679037421555237, -0.09489534409547846, 1.2250815042492325, -0.13018616015375392, 0.04388650415877035, -0.47657042265966376, 1.4326839185008935],
    matrix2: [1.478567817425621, -0.1518039621109951, -0.32676385531462593, 0.0029860662278992393, 1.1989445381788921, -0.20193060440679125, -0.0023203291685748983, 0.008884870245637957, 0.9934354589229369],
    curve: f32('NiWkOcq1pjlfRqk59NarOYlnrjke+LA5s4izOUcZtjncqbg5cTq7OQbLvTmbW8A5MOzCOcR8xTlZDcg57p3KOYMuzTkYv885rU/SOULg1DnWcNc5awHaOQCS3DmVIt85KrPhOb9D5DlT1OY56GTpOX316zkShu45pxbxOTyn8znQN/Y5Zcj4OfpY+zmP6f05Ej0AOlyFATqnzQI68RUEOjxeBTqGpgY60O4HOhs3CTplfwo6sMcLOvoPDTpEWA46j6APOtnoEDokMRI6bnkTOrnBFDoDChY6TVIXOpiaGDri4hk6LSsbOndzHDrCux06DAQfOlZMIDqhlCE669wiOjYlJDrKtSY6/hkoOno/KDrZiSg6GfcoOleFKTrMMio6y/0qOsHkKzov5iw6rQAuOukyLzqgezA6o9kxOtNLMzof0TQ6h2g2OhURODrkyTk6F5I7Ot5oPTp0TT86Hj9BOik9QzrrRkU6xVtHOhx7STpgpEs6BtdNOokSUDpsVlI6N6JUOnn1VjrET1k6sbBbOt0XXjrqhGA6fvdiOkJvZTrl62c6GW1qOpLybDoJfG86OwlyOuWZdDrJLXc6rMR5OlVefDqM+n46j8yAOu0cgjpIboM6iMCEOpgThjpjZ4c61buIOtsQijpjZos6WryMOrASjjpVaY86OcCQOk4XkjqGbpM6Jh2WOrXLmDrVeZs6MCeeOnfToDpjfqM6sCemOiPPqDqEdKs6oBeuOkm4sDpTVrM6mfG1OvaJuDpKH7s6eLG9OmVAwDr5y8I6HVTFOr/YxzrMWco6NdfMOupQzzrgxtE6CjnUOmGn1jrZEdk6bXjbOhbb3TrPOeA6kpTiOl7r5DouPuc6AY3pOtbX6zqsHu46g2HwOlug8jo22/Q6FRL3OvpE+Trnc/s64J79OubF/zp/9AA7FgQCO7kRAztrHQQ7LScFOwMvBjvvNAc78zgIOxE7CTtNOwo7qTkLOyg2DDvNMA07mykOO5QgDzu8FRA7FQkRO6T6ETtq6hI7atgTOymvFTtbgRc7Nl8ZO8hKGzv2Qh07t0YfOxZVITsrbSM7Ho4lOyW3JzuF5yk7jB4sO5RbLjsCnjA7RuUyO9cwNTs0gDc76NI5O4AoPDuTgD47v9pAO6c2Qzvyk0U7UPJHO3NRSjsTsUw7ixpPOz+KUTvw/VM7ZHVWO2TwWDu5bls7L/BdO5N0YDu1+2I7ZYVlO3URaDu6n2o7CDBtOzXCbzsZVnI7jet0O2uCdzuPGno71LN8OxdOfzuc9IA7i0KCO8iQgztE34Q78C2GO718hzuey4g7hBqKO2NpizstuIw71QaOO1FVjzuTo5A7kPGROzw/kzuOjJQ7etmVO/cllzt3vZk7xFKcO5PlnjuhdaE7rgKkO3uMpjvQEqk7d5WrOzsUrjvujrA7YgWzO2x3tTvk5Lc7pU26O4uxvDt2EL87RmrBO96+wzskDsY7/lfIO1WcyjsT28w7JBTPO3VH0Tv1dNM7lZzVO0W+1zv42dk7o+/bOzr/3Tu0COA7BwziOy0J5DseAOY7d/DnO0fZ6TvEuus7N5XtO+Zo7zsTNvE7AP3yO+299DsXefY7uS74Ow7f+TtOivs7rjD9O2PS/jvQNwA8SwQBPLvOATw3lwI81F0DPKkiBDzM5QQ8T6cFPEdnBjzHJQc84uIHPKmeCDwuWQk8gRIKPLTKCjzVgQs8H+0MPNZUDjxnuQ88ORsRPKx6Ejwd2BM83zMVPESOFjyY5xc8IUAZPCOYGjze7xs8jEcdPGWfHjyg9x88bVAhPP2pIjx7BCQ8EmAlPOm8JjwmGyg87nopPGHcKjyfPyw8yKQtPPcLLzxHdTA81OAxPLROMzwAvzQ8zjE2PDOnNzxCHzk8D5o6PK0XPDwsmD08nRs/PBCiQDyTK0I8NrhDPAZIRTwQ20Y8YXFIPAULSjwHqEs8ckhNPFLsTjywk1A8lT5SPA3tUzwen1U801RXPDMOWTxHy1o8FoxcPKhQXjwEGWA8MeVhPEO1YzzCjWU8ZnFnPPZfaTw8WWs8BF1tPFSDcTxn0XU82kV6PF7ffjxdzoE8YT6EPDK/hjxIUIk8JvGLPFOhjjxbYJE80C2UPEkJlzxd8pk8rOicPNbrnzx++6I8TBemPOo+qTwCcqw8RLCvPF/5sjwHTbY88Kq5PNASvTxfhMA8Vv/DPHGDxzxtEMs8B6bOPP9D0jwV6tU8DZjZPKhN3TyrCuE83M7kPAKa6Dzja+w8SkTwPAAj9DzQB/g8hPL7POzi/zxp7AE9BOoDPS7qBT3P7Ac9z/EJPRn5Cz2UAg49LA4QPcobEj1ZKxQ9xDwWPfZPGD3bZBo9YHscPXCTHj35rCA96MciPSrkJD2tASc9YCApPTBAKz3ngi89S8kzPd0SOD0gXzw9na1APeP9RD2BT0k9n6NNPZIPUj1imVY9/z9bPWcCYD2e32Q9sdZpPbTmbj3DDnQ9AE55PZGjfj1RB4I9M8eEPQmRhz1xZIo9CEGNPXImkD1PFJM9RgqWPf0HmT0bDZw9ShmfPTcsoj2MRaU9+mSoPS+Kqz3ctK49teSxPWwZtT24Urg9TpC7PejRvj0+F8I9CmDFPQmsyD33+ss9lEzPPZ6g0j3X9tU9AU/ZPd+o3D01BOA9yWDjPWK+5j3IHOo9xXvtPSLb8D2rOvQ9LZr3PXX5+j1SWP49StsAPgaKAj5FOAQ+8+UFPveSBz49Pwk+PJUMPk3nDz7WNBM+RH0WPgzAGT6o/Bw+nDIgPm9hIz6xiCY++acpPuC+LD4IzS8+GNIyPr3NNT6mvzg+i6c7PieFPj4+WEE+vCNEPv7pRj4mq0k+U2dMPqYeTz4/0VE+PX9UPr0oVz7ezVk+vG5cPnQLXz4hpGE+3jhkPsXJZj7xVmk+euBrPnhmbj4E6XA+NWhzPiHkdT7gXHg+hdJ6PidFfT7atH8+2RCBPuFFgj6PeYM+7KuEPgHdhT7XDIc+djuIPuhoiT4zlYo+YcCLPnjqjD6BE44+gzuPPoRikD6NiJE+o62SPs7Rkz4U9ZQ+exeWPgo5lz7HWZg+t3mZPkm3mz7s8Z0+yimgPgxfoj7YkaQ+U8KmPp/wqD7dHKs+LUetPq1vrz56lrE+r7uzPmbftT66Abg+wSK6PpJCvD5DYb4+6n7APlKcwj7pucQ+hdfGPv/0yD4zEss+/C7NPjhLzz7HZtE+iYHTPmGb1T4ytNc+4cvZPlTi2z5x990+IQvgPk0d4j7fLeQ+wjzmPuJJ6D4sVeo+jl7sPvZl7j5Ta/A+lm7yPq9v9D6QbvY+Kmv4PnFl+j5XXfw+0VL+PukiAD8pGwE/IRICP84HAz8r/AM/Mu8EP+DgBT8x0QY/IMAHP6utCD/NmQk/hIQKP8ttCz+iVQw/AzwNP+4gDj9U5g8/w6URPypfEz99EhU/sL8WP7lmGD+RBxo/MaIbP5M2HT+1xB4/lUwgPzHOIT+sSSM/asMkP0I9Jj/Xtic/1C8pP+enKj/AHiw/GJQtP6kHLz8weTA/b+gxPyxVMz8tvzQ/PyY2Py+KNz/N6jg/7Uc6P2WhOz8M9zw/vEg+P1OWPz+t30A/rSRCPzNlQz8koUQ/ZdhFP94KRz94OEg/HWFJP7mESj86o0s/jbxMP6PQTT9t304/3OhPP+XsUD9861E/l+RSPyvYUz8xxlQ/oK5VP3ORVj+iblc/KkZYPwYYWT8x5Fk/q6paP3BrWz9/Jlw/19tcP3iLXT9jNV4/4n9fPyLDYD8j/2E/6TNjP3hhZD/Xh2U/DadmPyS/Zz8m0Gg/HdppPxfdaj8f2Ws/Q85sP5K8bT8apG4/64RvPxVfcD+nMnE/s/9xP0nGcj97hnM/WkB0P/fzdD9loXU/tUh2P/npdj9EhXc/pxp4PzWqeD8ANHk/G7h5P5Y2ej+Gr3o/+yJ7PweRez+++Xs/MV18P3G7fD9TFX0/+m19P7PFfT9yHH4/K3J+P9bGfj9pGn8/3Gx/Pya+fz8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/') },
  { id: 'DARKTABL', name: 'darktable, no tone mapper', version: 2, light: 0, norm: -1, white: 1.0, fade: [.6, .97], keep: .25,
    matrix: [2.2627174439999997, -1.017510936, -0.12088346400000001, -0.134437368, 1.758368664, -0.49970840400000005, 0.04515186, -0.51795276, 1.5971907120000002],
    matrix2: [1.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 1.0],
    curve: LIGHTS.map(x => Math.min(x, 1)) },
  { id: 'GENERAL', name: 'General', hidden: true, version: 2, light: 0, norm: -1, white: 0.8828125, fade: [.6, .97], keep: .25,
    matrix: [1.9379385182532312, -0.9380584957509, 0.00011997749766876628, 0.015059486794073835, 1.2451877899567303, -0.2602472767508043, 0.1813105532781124, -0.46417141610779106, 1.2828608628296787],
    matrix2: [1.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 1.0],
    curve: f32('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qN8qP2fHKz+frCw/WI8tP5hvLj9lTS8/xigwP8IBMT9e2DE/oqwyP5N+Mz82TjQ/lBs1P7DmNT+TrzY/QHY3P746OD8T/Tg/Rb05P1h7Oj9TNzs/PPE7PxapPD/pXj0/uRI+P4zEPj9mdD8/TCJAP0XOQD9UeEE/wMBCP+H2Qz+aHEU/sjNGP889Rz9/PEg/ODFJP1UdSj8cAks/vuBLP1m6TD/4j00/k2JOPxUzTz9YAlA/KNFQP0SgUT9fcFI/IEJTPyQWVD/+7FQ/N8dVP1ClVj/Dh1c/AG9YP3NbWT+ATVo/hkVbP9xDXD/YSF0/x1ReP/ZnXz+pgmA/JaVhP6fPYj9uAmQ/sT1lP6eBZj8a0Wc/bTZpP/qxaj/5Qmw/q+htP1yibz9hb3E/Fk9zP99AdT8oRHc/Y1h5Pwl9ez+WsX0/jfV/PwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/AACAPwAAgD8AAIA/') },
  { id: 'RAWTHERA', name: 'RawTherapee or ART, Neutral', like: 'DARKTABL' },
  { id: 'ADOBE', name: 'Lightroom, Camera Raw', like: 'GENERAL', untested: true }, { id: 'CAPTURE1', name: 'Capture One', like: 'GENERAL', untested: true }, { id: 'DXO', name: 'DxO PhotoLab', like: 'GENERAL', untested: true }, { id: 'SONYEDIT', name: 'Sony Imaging Edge', like: 'GENERAL', untested: true }
]
/** DTTONE was the only one with a tone mapper on 2026-12-28. */
const editorId = id => id === 'DTTONE' ? 'DTSIGMOI' : EDITORS.some(e => e.id === id && !e.hidden) ? id : ''
const editorBy = id => EDITORS.find(e => e.id === id) || EDITORS[0]
/** The entry whose numbers a program uses. */
const tuningOf = id => { const e = editorBy(id); return e.like ? editorBy(e.like) : e }
/** Camera look file for the blue noise table, .ALT with "ALT2". docs/LOOK-FILE.md describes it. */
const HEAD2 = 5120, BLUE_BYTES = 4 * 64 * 64 * 128, CUBE_BYTES = 6 * 33 ** 3, SIZE2 = HEAD2 + BLUE_BYTES + CUBE_BYTES
function writeLook2(lut, name, kelvin = 0, editor = 'STANDARD', credit = '', table = tableFromLut(lut, BLUE), film = null) {
  const out = new Uint8Array(SIZE2), v = new DataView(out.buffer), encode = t => new TextEncoder().encode(t), e = editorBy(editor), use = tuningOf(editor)
  name = name.trim() || 'Look'; while (encode(name).length > 31) name = [...name].slice(0, -1).join('')
  out.set(encode('ALT2')); v.setUint16(4, HEAD2, true); out[6] = 1; out[7] = 4; v.setUint32(8, SIZE2 - HEAD2, true); out.set(encode(name), 16)
  if (kelvin) { out[48] = 0x57; out[49] = 0x42; v.setUint16(50, kelvin, true) }
  PLACES.forEach((p, i) => out[52 + i] = p.length); RAW_PLACES.forEach((p, i) => out[56 + i] = p.length); out[60] = 33
  let at = 64; for (const p of PLACES) for (const x of p) out[at++] = x
  for (const p of RAW_PLACES) for (const x of p) { v.setUint16(at, x, true); at += 2 }
  out.set(encode(e.id), 832); v.setUint32(840, use.version, true)
  ;[...use.fade, use.white, use.keep, ...use.matrix].forEach((x, i) => v.setFloat32(844 + 4 * i, x, true)); use.curve.forEach((x, i) => v.setFloat32(896 + 4 * i, x, true))
  use.matrix2.forEach((x, i) => v.setFloat32(4484 + 4 * i, x, true)); v.setUint32(4520, use.light, true); v.setFloat32(4524, use.norm, true)
  out.set(encode(credit).subarray(0, 255), 4608); if (film) out.set(film, 4864); /* grain and halation, see film.js */ out.set(table, HEAD2)
  const c = [0, 0, 0]; at = HEAD2 + BLUE_BYTES
  for (let b = 0; b < 33; b++) for (let g = 0; g < 33; g++) for (let r = 0; r < 33; r++) { sampleInto(lut, r / 32, g / 32, b / 32, c, 0); for (const x of c) { v.setUint16(at, Math.round(65535 * clamp(x)), true); at += 2 } }
  v.setUint32(12, crc32(out.subarray(16)), true)
  return out
}
function readLook2(bytes) {
  const v = new DataView(bytes.buffer, bytes.byteOffset, bytes.length), text = (a, b) => new TextDecoder().decode(bytes.subarray(a, b)).replace(/\0+$/, '')
  if (bytes.length !== SIZE2 || v.getUint32(0) !== 0x414c5432 || v.getUint16(4, true) !== HEAD2 || bytes[6] !== 1 || bytes[7] !== 4 || v.getUint32(8, true) !== SIZE2 - HEAD2 || v.getUint32(12, true) !== crc32(bytes.subarray(16))) throw Error('Not a valid camera look file.')
  const at = HEAD2 + BLUE_BYTES, k = v.getUint16(50, true)
  return { name: text(16, 48), kelvin: v.getUint16(48, true) === 0x4257 && goodKelvin(k) ? k : 0, editor: text(832, 840), credit: text(4608, 4864), film: bytes.slice(4864, 4880), table: bytes.slice(HEAD2, at), lut: { n: 33, data: Float32Array.from({ length: 3 * 33 ** 3 }, (_, i) => v.getUint16(at + 2 * i, true) / 65535) } }
}
// ---- Finished RAW tables, one per white balance, .ALR with "ALR1". docs/LOOK-FILE.md describes them. ----
/** The 2048 steps of the a7's RAW numbers as light, black off, 0 to 1. */
const SENSOR = f32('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')
/** Red and blue gain of every white balance preset, of 1024, measured on one a7 on 2026-12-28 (white-balance-a7.json). */
const PRESETS = [['daylight', 2556, 1492], ['shade', 3064, 1240], ['cloudy-daylight', 2772, 1372], ['incandescent', 1560, 2612], ['warm-fluorescent', 1812, 2596], ['fluorescent-coolwhite', 2392, 2128], ['fluorescent-daywhite', 2448, 1616], ['fluorescent-daylight', 2752, 1412], ['flash', 2828, 1352]]
const KELVINS = [[2500, 1352, 3108], [3500, 1892, 2080], [5000, 2468, 1552], [7000, 2968, 1280], [9900, 3416, 1112]]
/** The gains at a colour temperature: a smooth line over 1/K through the five measured ones. */
function kelvinGains(k) {
  const x = 1 / k, out = [0, 0]
  KELVINS.forEach(([a, r, b], i) => { let w = 1; KELVINS.forEach(([c], j) => { if (j !== i) w *= (x - 1 / c) / (1 / a - 1 / c) }); out[0] += w * Math.log(r); out[1] += w * Math.log(b) })
  return out.map(v => Math.round(Math.exp(v)))
}
/** The white balances a look gets tables for: its own one when it is fixed, otherwise every preset. */
const rawLights = kelvin => kelvin ? [['color-temp', ...kelvinGains(kelvin), kelvin]] : PRESETS.map(p => [...p, 0])
const mul3 = (a, b) => a.map((_, i) => { const r = i - i % 3, c = i % 3; return a[r] * b[c] + a[r + 1] * b[3 + c] + a[r + 2] * b[6 + c] }), diag3 = v => [v[0], 0, 0, 0, v[1], 0, 0, 0, v[2]], on3 = (m, v) => [0, 3, 6].map(i => m[i] * v[0] + m[i + 1] * v[1] + m[i + 2] * v[2])
function inv3(m) {
  const a = m[4] * m[8] - m[5] * m[7], b = m[5] * m[6] - m[3] * m[8], c = m[3] * m[7] - m[4] * m[6], d = 1 / (m[0] * a + m[1] * b + m[2] * c)
  return [a * d, (m[2] * m[7] - m[1] * m[8]) * d, (m[1] * m[5] - m[2] * m[4]) * d, b * d, (m[0] * m[8] - m[2] * m[6]) * d, (m[2] * m[3] - m[0] * m[5]) * d, c * d, (m[1] * m[6] - m[0] * m[7]) * d, (m[0] * m[4] - m[1] * m[3]) * d]
}
const S2R = [2.0125154030019154, -.9049987380673133, -.10751666493460224, -.11958248578343304, 1.564074772460691, -.44449228667725793, .04015676726889446, -.46065230623060816, 1.4204955389617135], R2X = [.4124564, .3575761, .1804375, .2126729, .7151522, .072175, .0193339, .119192, .9503041]
const CAT16 = [.401288, .650173, -.051461, -.250268, 1.204414, .045854, -.002079, .048952, .953127], D65 = [2.758395875994909, 1, 1.2386811554272552], WHITE = [.95047, 1.0000001, 1.08883]
/** Balanced sensor light to the light of the RAW program. w: gains, green is 1. */
function rawFront(use, w) {
  if (!use.light) return use.matrix
  const r = D65.map((x, i) => x / w[i]), W = on3(R2X, on3(S2R, r)), a = on3(CAT16, WHITE), b = on3(CAT16, W.map(x => x / W[1]))
  return mul3(use.matrix, mul3(inv3(R2X), mul3(mul3(inv3(CAT16), mul3(diag3(a.map((x, i) => x / b[i])), CAT16)), mul3(R2X, mul3(S2R, diag3(r))))))
}
/** The tone curve and its inverse as 898 points, starting at 0. */
const curvePoints = curve => { const x = new Float64Array(898), y = new Float64Array(898); for (let i = 0; i < 897; i++) { x[i + 1] = i < 896 ? 2 ** (Math.floor(i / 64) - 12) * (1 + i % 64 / 64) : 4; y[i + 1] = Math.max(curve[i], y[i] + 1e-9) } return [x, y] }
function onLine(X, Y, x) {
  const last = X.length - 1; if (!(x > X[0])) return Y[0]; if (x >= X[last]) return Y[last]
  let l = 0, h = last; while (h - l > 1) { const m = l + h >> 1; if (X[m] <= x) l = m; else h = m }
  return Y[l] + (Y[h] - Y[l]) * (x - X[l]) / (X[h] - X[l])
}
const ease = (a, b, x) => { x = clamp((x - a) / (b - a)); return x * x * (3 - 2 * x) }
/** What a look does to one RAW colour (light, black off, 0 to 1), as the RAW program shows it. gains: red and blue, of 1024. */
function rawLook(look, editor, gains) {
  const q = tuningOf(editor), w = [gains[0] / 1024, 1, gains[1] / 1024], F = rawFront(q, w), I = inv3(F), M = q.matrix2, N = inv3(M), [X, T] = curvePoints(q.curve), lum = v => .2126 * v[0] + .7152 * v[1] + .0722 * v[2]
  const size = v => q.norm * lum(v) + (1 - q.norm) * Math.max(v[0], v[1], v[2]), run = (A, B, v) => { if (q.norm < 0) return [onLine(A, B, v[0]), onLine(A, B, v[1]), onLine(A, B, v[2])]; const n = Math.max(size(v), 1e-9), k = onLine(A, B, n) / n; return [v[0] * k, v[1] * k, v[2] * k] }
  const seen = u => on3(M, run(X, T, u)).map(x => clamp(toDisplay(Math.max(x, 0)))), back = e => run(T, X, on3(N, e.map(toLinear)).map(x => Math.max(x, 0)))
  const change = raw => {
    const x = on3(F, [raw[0] * w[0], raw[1], raw[2] * w[2]]), p = x.map(v => Math.max(v, 0)), s = Math.max(1, Math.max(p[0], p[1], p[2]) / q.white), u = p.map(v => v / s), e = seen(u), z = back(look(e)), b = back(e)
    const t = u.map((v, i) => Math.max(v + z[i] - b[i], 0)), Y = lum(u) / q.white, Z = lum(t) / q.white, n = Math.min(1 - q.keep * (1 - Y), Math.max(q.keep * Y, Z)), f = ease(q.fade[0], q.fade[1], Math.max(raw[0], raw[1], raw[2]))
    const o = on3(I, t.map((v, i) => { v = (n > Z ? v + (n - Z) * q.white : v * n / Math.max(Z, 1e-6)) * s; return v + (p[i] - v) * f + x[i] - p[i] }))
    return [o[0] / w[0], o[1], o[2] / w[2]]
  }
  return { change, see: raw => seen(on3(F, [raw[0] * w[0], raw[1], raw[2] * w[2]]).map(v => Math.max(v, 0))) }
}
let codes
/** Light to RAW steps, 0 to 2047. */
const sensorCode = y => onLine(SENSOR, codes || (codes = Float64Array.from(SENSOR, (_, i) => i)), y)
const RAW_BYTES = 4 * 64 * 128 * 64, HEAD_RAW = 4096
/** One finished table, or only its blue steps from-to, so several cores can share it. Red fastest, then green, then blue. The change in RAW steps: red 11 bits, green in twos 10 bits, blue 11 bits. */
function rawTable(l, editor, gains, from = 0, to = RAW_PLACES[2].length) {
  const out = new Uint32Array(RAW_BYTES / 4 / RAW_PLACES[2].length * (to - from)), { change } = rawLook(master(l), editor, gains), [R, G, B] = RAW_PLACES, near = (v, m) => Math.min(m - 1, Math.max(-m, Math.round(v))); let at = 0
  for (const b of B.slice(from, to)) for (const g of G) for (const r of R) {
    const o = change([SENSOR[r], SENSOR[g], SENSOR[b]])
    out[at++] = (near(sensorCode(o[0]) - r, 1024) & 2047) << 21 | (near((sensorCode(o[1]) - g) / 2, 512) & 1023) << 11 | near(sensorCode(o[2]) - b, 1024) & 2047
  }
  return out
}
/** The file with all tables of a look. tables: when they are made already, as bytes. sum: the checksum at byte 12 of its .ALT, so the camera notices when the two do not belong together. */
function writeRaw(l, editor, kelvin, sum, lights = rawLights(kelvin), tables) {
  const out = new Uint8Array(HEAD_RAW + lights.length * RAW_BYTES), v = new DataView(out.buffer), encode = t => new TextEncoder().encode(t)
  out.set(encode('ALR1')); v.setUint16(4, HEAD_RAW, true); out[6] = lights.length; v.setUint32(12, sum, true); RAW_PLACES.forEach((p, i) => out[16 + i] = p.length)
  let at = 64; for (const p of RAW_PLACES) for (const x of p) { v.setUint16(at, x, true); at += 2 }
  lights.forEach(([mode, red, blue, k], i) => {
    const e = 1024 + 32 * i, t = tables ? tables[i] : new Uint8Array(rawTable(l, editor, [red, blue]).buffer)
    out.set(encode(mode), e); v.setUint16(e + 24, k, true); v.setUint16(e + 26, red, true); v.setUint16(e + 28, blue, true); v.setUint32(3072 + 4 * i, crc32(t), true); out.set(t, HEAD_RAW + i * RAW_BYTES)
  })
  v.setUint32(8, crc32(out.subarray(12, HEAD_RAW)), true)
  return out
}
function readRaw(bytes) {
  const v = new DataView(bytes.buffer, bytes.byteOffset, bytes.length), n = bytes[6]
  if (v.getUint32(0) !== 0x414c5231 || v.getUint16(4, true) !== HEAD_RAW || !n || n > 64 || bytes.length !== HEAD_RAW + n * RAW_BYTES || v.getUint32(8, true) !== crc32(bytes.subarray(12, HEAD_RAW))) throw Error('Not a valid RAW file for the camera.')
  return { sum: v.getUint32(12, true), tables: Array.from({ length: n }, (_, i) => {
    const e = 1024 + 32 * i, t = bytes.slice(HEAD_RAW + i * RAW_BYTES, HEAD_RAW + (i + 1) * RAW_BYTES); if (crc32(t) !== v.getUint32(3072 + 4 * i, true)) throw Error('Not a valid RAW file for the camera.')
    return { mode: new TextDecoder().decode(bytes.subarray(e, e + 24)).replace(/\0+$/, ''), kelvin: v.getUint16(e + 24, true), gains: [v.getUint16(e + 26, true), v.getUint16(e + 28, true)], table: new Uint32Array(t.buffer) }
  }) }
}
/** What the a7 can be set to. */
const goodKelvin = k => Number.isInteger(k) && k >= 2500 && k <= 9900 && k % 100 === 0
function readTable(bytes) {
  const v = new DataView(bytes.buffer, bytes.byteOffset, bytes.length)
  if (![64, 128].some(n => bytes.length === 64 + 4 * n ** 3 && bytes[6] === n && v.getUint32(8, true) === 4 * n ** 3) || v.getUint32(0) !== 0x414c5431 || v.getUint16(4, true) !== 64 || bytes[7] !== 4 || v.getUint32(12, true) !== crc32(bytes.subarray(16))) throw Error('Not a valid camera look file.')
  return { name: new TextDecoder().decode(bytes.subarray(16, 48)).replace(/\0+$/, ''), live: v.getUint32(48, true), kelvin: v.getUint16(48, true) === 0x4257 && goodKelvin(v.getUint16(50, true)) ? v.getUint16(50, true) : 0, steps: bytes[6], table: bytes.slice(64) }
}

/** One colour as the camera's pattern makes it on average: out gets U, Y, V, and the pattern's strength (mean square, as RGB). */
const PHASES = [DITHER[0][0], DITHER[0][1], DITHER[1][0], DITHER[1][1]], EVEN = Array.from({ length: 8 }, (_, i) => [i & 1, i >> 1 & 1, i >> 2, 1 - (i >> 1 & 1)]), six = v => Math.min(255, v) >> 2, off = v => ~v << 24 >> 24, fit = v => v < 0 ? 0 : v > 255 ? 255 : v
function cameraMean(table, u, y, v, out) {
  if (isBlue(table)) return blueMean(table, u, y, v, out)
  if (stepsOf(table) === 128) return mean128(table, u, y, v, out)
  let U = 0, V = 0, Y = 0, UU = 0, VV = 0, YY = 0
  for (const t of PHASES) {
    const m = six(u + t[0]) << 12 | six(v + t[2]) << 6, a = 4 * (m | six(y + t[1])), b = 4 * (m | six(y + t[3]))
    const p = fit(u + off((table[a] << 24 >> 24) + (table[b] << 24 >> 24) >> 1)), q = fit(v + off((table[a + 2] << 24 >> 24) + (table[b + 2] << 24 >> 24) >> 1)), r = fit(y + off(table[a + 1])), s = fit(y + off(table[b + 3]))
    U += p; V += q; Y += r + s; UU += p * p; VV += q * q; YY += r * r + s * s
  }
  out[0] = U /= 4; out[1] = Y /= 8; out[2] = V /= 4
  out[3] = Math.max(0, YY / 8 - Y * Y) + (3.14 * Math.max(0, UU / 4 - U * U) + 1.97 * Math.max(0, VV / 4 - V * V)) / 3
}
/** The irregular pattern uses each step below and above equally often, and its halves round both ways equally often. */
function mean128(table, u, y, v, out) {
  let U = 0, V = 0, Y = 0
  for (const t of EVEN) {
    const m = MOST[u + t[0]] >> 1 << 14 | MOST[v + t[2]] >> 1 << 7, a = 4 * (m | MOST[y + t[1]] >> 1), b = 4 * (m | MOST[y + t[3]] >> 1), s = k => off(table[k])
    U += fit(u + (s(a) + s(b)) / 2); V += fit(v + (s(a + 2) + s(b + 2)) / 2); Y += fit(y + s(a + 1))
  }
  out[0] = U / 8; out[1] = Y / 8; out[2] = V / 8; out[3] = 0
}
/** Every second step of a 128-step table on each axis: the 64-step table of the same look. */
function coarse(table) {
  if (stepsOf(table) === 64) return table
  const from = new Uint32Array(table.buffer, table.byteOffset, 1 << 21), out = new Uint32Array(1 << 18)
  for (let a = 0, o = 0; a < 64; a++) for (let b = 0; b < 64; b++) for (let k = 0; k < 64; k++) out[o++] = from[a << 15 | b << 8 | k << 1]
  return new Uint8Array(out.buffer)
}
/** A photo from the camera, shown smaller than it is. The camera replaces blending by a fine 4 x 2 pixel pattern. A photo of
    24 megapixels made smaller averages it away, so drawing it at the size of the preview would make it look far too coarse.
    pattern: how strong it is at full size. Film looks are around 1. */
function cameraView(table, rgba) {
  const out = new Uint8ClampedArray(rgba.length), c = [0, 0, 0, 0]; let sum = 0
  for (let i = 0; i < rgba.length; i += 4) {
    const r = rgba[i], g = rgba[i + 1], b = rgba[i + 2]
    cameraMean(table, byte(Math.round(128 - .168736 * r - .331264 * g + .5 * b)), Math.round(.299 * r + .587 * g + .114 * b), byte(Math.round(128 + .5 * r - .418688 * g - .081312 * b)), c)
    const u = c[0] - 128, v = c[2] - 128; sum += c[3]
    out[i] = c[1] + 1.402 * v; out[i + 1] = c[1] - .344136 * u - .714136 * v; out[i + 2] = c[1] + 1.772 * u; out[i + 3] = 255
  }
  return { data: out, pattern: Math.sqrt(sum / (rgba.length / 4)) }
}
return { NOISE, maskCurve, bandRange, isNeutral, plainLook, inv3, rawFront, curvePoints, BLUE, PLACES, RAW_PLACES, EDITORS, LIGHTS, editorId, editorBy, tuningOf, writeLook2, readLook2, SENSOR, PRESETS, kelvinGains, rawLights, rawLook, rawTable, writeRaw, readRaw, sensorCode, cameraMean, cameraView, LOGCURVES, KINDS, stepOf, source, master, tableFromLook, fewer, clamp, makeLut, identity, sample, applyLut, toLinear, toDisplay, labFromLinear, linearFromLab, writeCube, BANDS, SOFTEST, bandRange, reach, MASKS, maskReach, neutral, isNeutral, grader, compose, FULL, homography, project, warp, align, alignmentScore, collect, fitPairs, deltaE, deltaLab, offsetTable, stepsOf, coarse, tableFromLut, lutFromTable, cameraRow, cameraPreview, crc32, writeTable, readTable, goodKelvin }
}
const Engine = EngineCode()
if (typeof module !== 'undefined') module.exports = Engine
