'use strict'
// Umbra Studio. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
/* Colours on the graphics card, with WebGPU. The same steps as engine.js, written once more for the card.
   Everything here may fail; the caller then lets the processor do the work. */
const GpuCode = Engine => {
const SHADER = /* wgsl */`
@group(0) @binding(0) var<storage, read> P: array<f32>;
@group(0) @binding(1) var<storage, read> D: array<f32>;
@group(0) @binding(2) var<storage, read> S: array<f32>;
@group(0) @binding(3) var<storage, read_write> O: array<u32>;
@group(0) @binding(4) var<uniform> job: vec4u; // table, first entry of the output, steps of the plain cube
@group(0) @binding(5) var<storage, read> I: array<u32>;
const PI = 3.14159265358979; const RAD = PI / 180.0;
fn toLin1(v: f32) -> f32 { if (v <= .04045) { return v / 12.92; } return pow((v + .055) / 1.055, 2.4); }
fn toDis1(v: f32) -> f32 { if (v <= .0031308) { return v * 12.92; } return 1.055 * pow(v, 1.0 / 2.4) - .055; }
fn toLin(v: vec3f) -> vec3f { return vec3f(toLin1(v.x), toLin1(v.y), toLin1(v.z)); }
fn toDis(v: vec3f) -> vec3f { return vec3f(toDis1(v.x), toDis1(v.y), toDis1(v.z)); }
fn cb(x: f32) -> f32 { if (x == 0.0) { return 0.0; } let a = abs(x); var y = pow(a, 1.0 / 3.0); y = y - (y * y * y - a) / (3.0 * y * y); return sign(x) * y; }
fn m3(at: u32, v: vec3f) -> vec3f { return vec3f(P[at] * v.x + P[at + 1] * v.y + P[at + 2] * v.z, P[at + 3] * v.x + P[at + 4] * v.y + P[at + 5] * v.z, P[at + 6] * v.x + P[at + 7] * v.y + P[at + 8] * v.z); }
fn labOf(c: vec3f) -> vec3f {
  let l = cb(.4122214708 * c.x + .5363325363 * c.y + .0514459929 * c.z); let m = cb(.2119034982 * c.x + .6806995451 * c.y + .1073969566 * c.z); let s = cb(.0883024619 * c.x + .2817188376 * c.y + .6299787005 * c.z);
  return vec3f(.2104542553 * l + .793617785 * m - .0040720468 * s, 1.9779984951 * l - 2.428592205 * m + .4505937099 * s, .0259040371 * l + .7827717662 * m - .808675766 * s);
}
fn ofLab(L: f32, a: f32, b: f32) -> vec3f {
  var l = L + .3963377774 * a + .2158037573 * b; var m = L - .1055613458 * a - .0638541728 * b; var s = L - .0894841775 * a - 1.291485548 * b; l = l * l * l; m = m * m * m; s = s * s * s;
  return vec3f(4.0767416621 * l - 3.3077115913 * m + .2309699292 * s, -1.2684380046 * l + 2.6097574011 * m - .3413193965 * s, -.0041960863 * l - .7034186147 * m + 1.707614701 * s);
}
fn fits(c: vec3f) -> bool { return all(c > vec3f(-1e-4)) && all(c < vec3f(1.0001)); }
fn d3(k: u32) -> vec3f { return vec3f(D[k], D[k + 1], D[k + 2]); }
fn s3(k: u32) -> vec3f { return vec3f(S[k], S[k + 1], S[k + 2]); }
struct Tet { p: u32, q: u32, s: u32, u: u32, w: vec4f }
fn tet(n: u32, c: vec3f) -> Tet {
  let m = f32(n - 1); var v = clamp(c, vec3f(0.0), vec3f(1.0)) * m; let i = min(vec3u(n - 2), vec3u(v)); v = v - vec3f(i);
  var x = v.x; var y = v.y; var z = v.z; var a = 3u; var e = 3u * n; var f = 3u * n * n; var t: f32; var h: u32;
  if (x < y) { t = x; x = y; y = t; h = a; a = e; e = h; }
  if (y < z) { t = y; y = z; z = t; h = e; e = f; f = h; }
  if (x < y) { t = x; x = y; y = t; h = a; a = e; e = h; }
  let p = 3u * (i.x + n * (i.y + n * i.z)); return Tet(p, p + a, p + a + e, p + a + e + f, vec4f(1.0 - x, x - y, y - z, z));
}
fn sampleD(at: u32, n: u32, c: vec3f) -> vec3f { let t = tet(n, c); return d3(at + t.p) * t.w.x + d3(at + t.q) * t.w.y + d3(at + t.s) * t.w.z + d3(at + t.u) * t.w.w; }
fn log10(x: f32) -> f32 { return log(x) / 2.302585092994046; }
fn logCurve(kind: u32, x: f32) -> f32 { switch (kind) { // the order of LOGCURVES
  case 0u: { if (x >= .01125) { return (420.0 + log10((x + .01) / .19) * 261.5) / 1023.0; } return (x * (171.2102946929 - 95.0) / .01125 + 95.0) / 1023.0; }
  case 1u: { return (64.0 + 876.0 * (.432699 * log10(x / .9 * 155.0 / 219.0 + .037584) + .646596)) / 1023.0; }
  case 2u: { if (x > .010591) { return .24719 * log10(5.555556 * x + .052272) + .385537; } return 5.367655 * x + .092809; }
  case 3u: { if (x < .01) { return 5.6 * x + .125; } return .241514 * log10(x + .00873) + .598206; }
  case 4u: { return .36726845 * log10(14.98325 * x / .9 + 1.0) + .12240537; }
  case 5u: { if (x >= .00089) { return .344676 * log10(.555556 * x + .009468) + .790453; } return 8.735631 * x + .092864; }
  case 6u: { if (x < .328) { return 650.0 * pow(x + .0075, 1.0 / 3.0) / 1023.0; } return (150.0 * log(x) + 619.0) / 1023.0; }
  default: { if (x <= .0078) { return 6.025 * x + .0929; } return log10(.9892 * x + .0108) * .256663 + .584555; } } }
fn alongD(at: u32, n: u32, x: f32) -> f32 { let p = saturate(x) * f32(n - 1u); let i = min(n - 2u, u32(p)); return D[at + i] + (D[at + i + 1u] - D[at + i]) * (p - f32(i)); }
fn betweenD(at: u32, n: u32, x: f32) -> f32 {
  let m = n - 1u; if (x <= D[at]) { return 0.0; } if (!(x <= D[at + m])) { return 1.0; } var l = 0u; var h = m; while (h - l > 1u) { let k = (l + h) >> 1u; if (x <= D[at + k]) { h = k; } else { l = k; } }
  let gap = D[at + h] - D[at + l]; return (f32(l) + (x - D[at + l]) / select(gap, 1.0, gap == 0.0)) / f32(m);
}
/* The untouched steps of an opened LUT. D starts with their number, then kind, place and size of each. */
fn chain(c0: vec3f) -> vec3f {
  var c = c0; let count = u32(D[0]);
  for (var k = 0u; k < count; k++) { let at = u32(D[1u + 3u * k + 1u]); let n = u32(D[1u + 3u * k + 2u]);
    switch (u32(D[1u + 3u * k])) {
      case 0u: { c = sampleD(at, n, c); }
      case 1u: { c = c * d3(at) + d3(at + 3u); if (D[at + 6u] > 0.0) { c = max(c, vec3f(D[at + 7u])); } if (D[at + 8u] > 0.0) { c = min(c, vec3f(D[at + 9u])); } }
      case 2u: { c = vec3f(alongD(u32(D[at]), u32(D[at + 3u]), c.x), alongD(u32(D[at + 1u]), u32(D[at + 4u]), c.y), alongD(u32(D[at + 2u]), u32(D[at + 5u]), c.z)); }
      case 3u: { c = vec3f(betweenD(u32(D[at]), u32(D[at + 3u]), c.x), betweenD(u32(D[at + 1u]), u32(D[at + 4u]), c.y), betweenD(u32(D[at + 2u]), u32(D[at + 5u]), c.z)); }
      case 4u: { c = vec3f(dot(d3(at), c) + D[at + 3u], dot(d3(at + 4u), c) + D[at + 7u], dot(d3(at + 8u), c) + D[at + 11u]); }
      case 5u: { let v = pow(saturate(c * d3(at) + d3(at + 3u)), d3(at + 6u)); let y = .2126 * v.x + .7152 * v.y + .0722 * v.z; c = saturate(y + D[at + 9u] * (v - y)); }
      case 6u: { c = toLin(c); }
      default: { c = max(c, vec3f(0.0)); c = saturate(vec3f(logCurve(n, c.x), logCurve(n, c.y), logCurve(n, c.z))); }
    } }
  return saturate(c);
}
fn sampleS(c: vec3f) -> vec3f { let t = tet(33u, c); return s3(t.p) * t.w.x + s3(t.q) * t.w.y + s3(t.s) * t.w.z + s3(t.u) * t.w.w; }
fn fade1(x: f32) -> f32 { return .5 - .5 * cos(PI * saturate(x)); }
fn smooth1(x: f32) -> f32 { let y = saturate(x); return y * y * (3.0 - 2.0 * y); }
fn within(v: f32, r: u32, soft: f32) -> f32 {
  var k = 1.0; if (P[r + 1] > 0.0) { let a = min(P[r], P[r + 1] - soft); k = fade1((v - a) / (P[r + 1] - a)); }
  if (P[r + 2] < 100.0) { let d = max(P[r + 3], P[r + 2] + soft); k = k * fade1((d - v) / (d - P[r + 2])); } return k;
}
fn side(x: f32, r: u32) -> f32 {
  let a = min(P[r], P[r + 1] - 12.0); let d = max(P[r + 3], P[r + 2] + 12.0);
  if (x < P[r + 1]) { return fade1((x - a) / (P[r + 1] - a)); } if (x > P[r + 2]) { return fade1((d - x) / (d - P[r + 2])); } return 1.0;
}
fn wrap(x: f32) -> f32 { return x - 360.0 * floor(x / 360.0); }
fn shade(l: f32, v: f32) -> f32 { var L = l; if (v > 0.0) { let i = 1.0 - L; return L + 3.5 * v * L * i * i * i; } for (var k = 0; k < 2; k++) { let i = 1.0 - L; L = L * (1.0 + v * i * i * i); } return L; }
fn expose(v: vec3f) -> vec3f { let g = P[4]; if (g > 1.0) { return g * v / (1.0 + (g - 1.0) * v); } return g * v; }
fn grade(c0: vec3f) -> vec3f {
  let c = saturate(c0); if (P[2] > 0.0) { return c; }
  let lab = labOf(expose(toLin(c)) * vec3f(P[5], P[6], P[7])); var L = saturate(lab.x); var a = lab.y; var b = lab.z; let before = L;
  L += P[8] * L * (1.0 - L) * (2.0 * L - 1.0); L += P[9] * L * (1.0 - L) * (1.0 - L) * (1.0 - L); L += P[10] * L * L * L * (1.0 - L); L += P[11] * (1.0 - L) * (1.0 - L); L *= 1.0 - P[12];
  var k = 1.0; if (before > .02) { k = min(2.0, max(.5, L / before)); }
  var C = length(vec2f(a, b)) * k; k *= P[13] * (1.0 + P[14] * exp(-(C / .12) * (C / .12))); a *= k; b *= k;
  var soft = 0.0;
  if (P[20] > 0.0) {
    C = length(vec2f(a, b)); var h = 0.0; if (C > 0.0) { h = atan2(b, a) / RAD; } if (h < 0.0) { h += 360.0; }
    var mix5 = array<f32, 5>(0.0, 0.0, 0.0, 0.0, 0.0); var most = 0.0;
    if (P[21] > 0.0) {
      for (var j = 0u; j < 8u; j++) { let at = 24u + 19u * j; if (P[at + 5] == 0.0) { continue; }
        let x = wrap(h - P[at + 18] + 540.0) - 180.0; let w = max(side(x, at + 6), max(side(x - 360.0, at + 6), side(x + 360.0, at + 6))) * within(C / .003, at + 10, 8.0) * within(100.0 * L, at + 14, 8.0);
        for (var q = 0u; q < 5u; q++) { mix5[q] += w * P[at + q] / 100.0; } most = max(most, abs(P[at]) / 4.0 * min(1.0, 4.0 * w)); }
    } else {
      var i = 7u; for (var j = 0u; j < 8u; j++) { if (h >= P[24u + 19u * j + 18u]) { i = j; } }
      let A = 24u + 19u * i; let B = 24u + 19u * ((i + 1u) % 8u); let from0 = P[A + 18]; let span = wrap(P[B + 18] - from0 + 360.0); let t = .5 - .5 * cos(PI * (wrap(h - from0 + 360.0) / span));
      for (var q = 0u; q < 5u; q++) { mix5[q] = ((1.0 - t) * P[A + q] + t * P[B + q]) / 100.0; } most = max(abs(P[A]), abs(P[B])) / 4.0;
    }
    let part = saturate(C / .05); let mask = part * part * (3.0 - 2.0 * part); let turn = 25.0 * RAD * mix5[0]; let scale = max(0.0, 1.0 + mix5[1] * mask);
    let far = saturate((most - 25.0) / 50.0); let w = far * far * (3.0 - 2.0 * far);
    let co = ((1.0 - w) * cos(turn * mask) + w * (1.0 - mask + mask * cos(turn))) * scale; let si = ((1.0 - w) * sin(turn * mask) + w * mask * sin(turn)) * scale;
    let lum = mix5[2]; let mo = saturate(abs(lum)) * sign(lum); let more = lum - mo; let high = mix5[3]; let low = mix5[4];
    L = saturate(L + .16 * mo * mask * min(1.0, C / .15)); let na = a * co - b * si; b = a * si + b * co; a = na;
    soft = saturate(abs(more) + max(0.0, scale - 2.0) + abs(high) + abs(low));
    if (more != 0.0 || high != 0.0 || low != 0.0) {
      let pt = smooth1(C / .11); let lift = pt * smooth1((L - .03) / .25); var to = L;
      if (low != 0.0) { to = shade(to, saturate(abs(low)) * sign(low) * select(pt, lift, low > 0.0)); }
      if (high != 0.0) { to = 1.0 - shade(1.0 - to, -saturate(abs(high)) * sign(high) * pt); }
      if (more > 0.0) { to += max(0.0, .97 - to) * (1.0 - exp(-.7 * more * lift)); } else { to *= exp(.7 * more * pt); }
      to = saturate(L + .45 * tanh((to - L) / .45)); let kk = min(2.5, pow(max(0.0, to / max(L, 1e-4)), select(1.0, .6, to > L))); a *= kk; b *= kk; L = to;
    }
  }
  if (P[22] > 0.0) {
    var sat = 0.0; var turn = 0.0; var wa = 0.0; var ti = 0.0;
    for (var i = 0u; i < 3u; i++) { let at = 176u + 9u * i; if (P[at] == 0.0) { continue; } let w = within(100.0 * L, at + 1, 8.0) / 100.0; sat += w * P[at + 5]; turn += w * P[at + 6]; wa += w * P[at + 7]; ti += w * P[at + 8]; }
    var to = L; if (P[23] > 0.0) { let x = L * 512.0; let i = min(511u, u32(x)); to = P[230u + i] + (x - f32(i)) * (P[231u + i] - P[230u + i]); }
    let kk = min(2.5, pow(max(0.0, to / max(L, 1e-4)), select(1.0, .6, to > L))) * max(0.0, 1.0 + sat); let co = kk * cos(turn * 30.0 * RAD); let si = kk * sin(turn * 30.0 * RAD);
    let na = a * co - b * si + .02 * wa + .06 * ti; b = a * si + b * co + .07 * wa; a = na; L = to;
  }
  let w = saturate(L - .4 * P[19] / 100.0); let lo = (1.0 - w) * (1.0 - w); let up = w * w; a += P[15] * lo + P[17] * up; b += P[16] * lo + P[18] * up;
  if (soft > 0.0) { let c1 = length(vec2f(a, b)); if (c1 > .02) {
    var x = 0.0; var y = 1.0; for (var i = 0; i < 12; i++) { let m = (x + y) / 2.0; if (fits(ofLab(L, a / c1 * .5 * m, b / c1 * .5 * m))) { x = m; } else { y = m; } }
    let top = max(1e-4, .5 * x); let knee = 1.0 - .35 * soft; let t = c1 / top; if (t > knee) { let kk = (knee + (1.0 - knee) * (1.0 - exp(-(t - knee) / (1.0 - knee)))) / t; a *= kk; b *= kk; } } }
  var rgb = ofLab(L, a, b);
  if (!fits(rgb)) { var x = 0.0; var y = 1.0; for (var i = 0; i < 12; i++) { let m = (x + y) / 2.0; if (fits(ofLab(L, a * m, b * m))) { x = m; } else { y = m; } } rgb = ofLab(L, a * x, b * x); }
  return toDis(saturate(rgb));
}
fn look(c: vec3f) -> vec3f { if (P[0] == 0.0) { return grade(c); } var m: vec3f; if (P[1] > 0.0) { m = sampleD(0u, u32(P[1]), c); } else { m = chain(c); } return grade(c + P[0] * (m - c)); }
// Reads between 898 or 2048 rising places. The slopes come from the processor, so steps closer than 32 bits can tell apart do no harm.
fn onLine(X: u32, Y: u32, K: u32, n: u32, x: f32) -> f32 {
  if (!(x > P[X])) { return P[Y]; } if (x >= P[X + n - 1]) { return P[Y + n - 1]; } var l = 0u; var h = n - 1u; while (h - l > 1u) { let m = (l + h) >> 1u; if (P[X + m] <= x) { l = m; } else { h = m; } }
  return clamp(P[Y + l] + P[K + l] * (x - P[X + l]), P[Y + l], P[Y + h]);
}
fn code(y: f32) -> f32 {
  if (!(y > P[4336])) { return 0.0; } if (y >= P[6383]) { return 2047.0; } var l = 0u; var h = 2047u; while (h - l > 1u) { let m = (l + h) >> 1u; if (P[4336 + m] <= y) { l = m; } else { h = m; } }
  return f32(l) + (y - P[4336 + l]) * P[6384 + l];
}
fn lumOf(v: vec3f) -> f32 { return .2126 * v.x + .7152 * v.y + .0722 * v.z; }
fn fwd(x: f32) -> f32 { return onLine(744u, 1642u, 2540u, 898u, x); }
fn bwd(x: f32) -> f32 { return onLine(1642u, 744u, 3438u, 898u, x); }
fn big(v: vec3f) -> f32 { return max(1e-9, P[204] * lumOf(v) + (1.0 - P[204]) * max(v.x, max(v.y, v.z))); }
fn curve(v: vec3f) -> vec3f { if (P[204] < 0.0) { return vec3f(fwd(v.x), fwd(v.y), fwd(v.z)); } let n = big(v); return v * (fwd(n) / n); }
fn uncurve(v: vec3f) -> vec3f { if (P[204] < 0.0) { return vec3f(bwd(v.x), bwd(v.y), bwd(v.z)); } let n = big(v); return v * (bwd(n) / n); }
fn back(e: vec3f) -> vec3f { return uncurve(max(m3(218u, toLin(e)), vec3f(0.0))); }
fn near(v: f32, m: f32) -> u32 { return u32(i32(min(m - 1.0, max(-m, floor(v + .5))))); }
@compute @workgroup_size(64) fn raw(@builtin(global_invocation_id) id: vec3u) {
  let t = 8944u + 20u * job.x; let ir = id.x % 64u; let ig = id.x / 64u % 128u; let ib = id.x / 8192u; let cr = P[8432 + ir]; let cg = P[8496 + ig]; let cb0 = P[8624 + ib];
  let rawv = vec3f(P[4336 + u32(cr)], P[4336 + u32(cg)], P[4336 + u32(cb0)]); let w = vec3f(P[t], 1.0, P[t + 1]);
  let x = m3(t + 2, rawv * w); let p = max(x, vec3f(0.0)); let white = P[205]; let s = max(1.0, max(p.x, max(p.y, p.z)) / white); let u = p / s;
  let e = saturate(toDis(max(m3(209u, curve(u)), vec3f(0.0)))); let z = back(look(e)); let bk = back(e);
  var v = max(u + z - bk, vec3f(0.0)); let Y = lumOf(u) / white; let Z = lumOf(v) / white; let n = min(1.0 - P[206] * (1.0 - Y), max(P[206] * Y, Z));
  let f = smooth1((max(rawv.x, max(rawv.y, rawv.z)) - P[207]) / (P[208] - P[207]));
  if (n > Z) { v = v + (n - Z) * white; } else { v = v * (n / max(Z, 1e-6)); } v = v * s; let o = m3(t + 11, v + (p - v) * f + x - p) / w;
  O[job.y + id.x] = ((near(code(o.x) - cr, 1024.0) & 2047u) << 21u) | ((near((code(o.y) - cg) / 2.0, 512.0) & 1023u) << 11u) | (near(code(o.z) - cb0, 1024.0) & 2047u);
}
fn inverted(v: i32) -> u32 { return u32(~clamp(v, -128, 127)) & 255u; }
@compute @workgroup_size(64) fn jpeg(@builtin(global_invocation_id) id: vec3u) {
  let pu = P[8688 + id.x / 8192u]; let pv = P[8752 + id.x / 128u % 64u]; let y = P[8816 + id.x % 128u]; let u = pu - 128.0; let v = pv - 128.0;
  let c = vec3f(y + 1.402 * v, y - .344136 * u - .714136 * v, y + 1.772 * u) / 255.0; var q: vec3f;
  if (P[3] > 0.0 || any(c < vec3f(-.1)) || any(c > vec3f(1.1))) { q = sampleS(c); } else { q = look(saturate(c)); }
  let i = vec3i(floor(65280.0 * saturate(q) + .5)); let l = (1225 * i.x + 2404 * i.y + 467 * i.z + 2048) >> 12u;
  let U = clamp(128 + (((i.z - l) * 144 + 32768) >> 16u), 0, 255) - i32(pu); let V = clamp(128 + (((i.x - l) * 183 + 32768) >> 16u), 0, 255) - i32(pv); let Y = inverted(((l + 128) >> 8u) - i32(y));
  O[job.y + id.x] = inverted(U) | (Y << 8u) | (inverted(V) << 16u) | (Y << 24u);
}
// A photo, RGBA bytes: the look itself for every pixel, with no table in between.
@compute @workgroup_size(64) fn photo(@builtin(global_invocation_id) id: vec3u, @builtin(num_workgroups) all: vec3u) {
  let i = id.x + id.y * all.x * 64u; if (i >= job.z) { return; } let p = I[i]; let c = vec3u(floor(look(vec3f(f32(p & 255u), f32((p >> 8u) & 255u), f32((p >> 16u) & 255u)) / 255.0) * 255.0 + .5)); O[i] = c.x | (c.y << 8u) | (c.z << 16u) | 0xff000000u;
}
@compute @workgroup_size(64) fn cube(@builtin(global_invocation_id) id: vec3u) {
  let n = job.z; if (id.x >= n * n * n) { return; } let c = look(vec3f(f32(id.x % n), f32(id.x / n % n), f32(id.x / (n * n))) / f32(n - 1u)); let at = job.y + 3u * id.x; O[at] = bitcast<u32>(c.x); O[at + 1] = bitcast<u32>(c.y); O[at + 2] = bitcast<u32>(c.z);
}`
const ENTRIES = 64 * 64 * 128
/** The flat ends of a tone curve rise by steps too small for 32 bits. Here every place is at least the next number a card can hold,
    so the way back through the curve still ends at the first of them, as on the processor. */
function rising(list) {
  const f = Float32Array.from(list), bits = new Int32Array(f.buffer); for (let i = 1; i < f.length; i++) if (!(f[i] > f[i - 1])) bits[i] = bits[i - 1] + 1
  return f
}
/** Everything the shader needs to know about a look and a RAW program, as one list of numbers. */
function numbers({ lut, amount, edits: s, editor }, lights) {
  const P = new Float64Array(8944 + 20 * Math.max(1, lights.length)), neutral = Engine.isNeutral(s), kr0 = s.warmth / 100, tint = s.tint / 100
  P[0] = lut ? amount : 0; P[1] = lut && !lut.chain ? lut.n : 0; P[2] = +neutral; P[3] = +Engine.plainLook({ lut, amount, edits: s })
  let kr = 2 ** (.45 * kr0 + .15 * tint), kg = 2 ** (-.25 * tint), kb = 2 ** (-.55 * kr0 + .15 * tint); const norm = .2126 * kr + .7152 * kg + .0722 * kb, rad = Math.PI / 180, st = .08 * s.shadowTone / 100, ht = .08 * s.lightTone / 100
  P.set([2 ** (s.exposure / 50), kr / norm, kg / norm, kb / norm, .9 * s.contrast / 100, .9 * s.shadows / 100, .9 * s.highlights / 100, .22 * s.fade / 100, .15 * s.whites / 100, 1 + s.saturation / 100, s.vibrance / 100,
    st * Math.cos(s.shadowHue * rad), st * Math.sin(s.shadowHue * rad), ht * Math.cos(s.lightHue * rad), ht * Math.sin(s.lightHue * rad), s.balance], 4)
  const five = [s.hue, s.sat, s.lum, s.high, s.low], MASK = ['maskExposure', 'maskContrast', 'maskSat', 'maskHue', 'maskWarmth', 'maskTint'], within = Engine.MASKS.map((_, i) => MASK.some(k => s[k][i]) ? Engine.maskReach(i, s.maskRange && s.maskRange[i]) : null)
  P[20] = +five.some(v => v.some(x => x)); P[21] = +!!(s.range && Object.keys(s.range).length)
  Engine.BANDS.forEach(([, hue], i) => { const r = { ...Engine.bandRange(i), ...(s.range && s.range[i]) }; P.set([...five.map(v => v[i]), +five.some(v => v[i]), ...r.hue, ...r.sat, ...r.lum, hue], 24 + 19 * i) })
  P[22] = +within.some(Boolean); Engine.MASKS.forEach(([, usual], i) => P.set([+!!within[i], ...((s.maskRange && s.maskRange[i]) || usual), s.maskSat[i], s.maskHue[i], s.maskWarmth[i], s.maskTint[i]], 176 + 9 * i))
  if (P[22] && [0, 1, 2].some(i => s.maskExposure[i] || s.maskContrast[i])) { P[23] = 1; const f = Engine.maskCurve(s, within); for (let i = 0; i <= 512; i++) P[230 + i] = f(i / 512) }
  const q = Engine.tuningOf(editor), [X, T0] = Engine.curvePoints(q.curve), S = Engine.SENSOR, T = rising(T0)
  P.set([q.norm, q.white, q.keep, ...q.fade, ...q.matrix2, ...Engine.inv3(q.matrix2)], 204); P.set(X, 744); P.set(T, 1642)
  for (let i = 0; i < 897; i++) { P[2540 + i] = (T[i + 1] - T[i]) / (X[i + 1] - X[i]); P[3438 + i] = (X[i + 1] - X[i]) / (T[i + 1] - T[i]) }
  P.set(S, 4336); for (let i = 0; i < 2047; i++) P[6384 + i] = 1 / (S[i + 1] - S[i])
  P.set(Engine.RAW_PLACES.flatMap(p => [...p]), 8432); P.set(Engine.PLACES.flatMap(p => [...p]), 8688)
  lights.forEach(([, red, blue], i) => { const w = [red / 1024, 1, blue / 1024], F = Engine.rawFront(q, w); P.set([w[0], w[2], ...F, ...Engine.inv3(F)], 8944 + 20 * i) })
  return new Float32Array(P)
}
/** The steps of a LUT that keeps its original file, as one list of numbers. See chain in the shader. */
function steps(chain) {
  const size = s => s.n ? 3 * s.n ** 3 : s.lists ? 6 + s.lists.reduce((t, l) => t + l.length, 0) : 12, all = 1 + 3 * chain.length + chain.reduce((t, s) => t + size(s), 0)
  if (all > 16e6) throw Error('this LUT is too large for the graphics card')
  const D = new Float32Array(all), names = Object.keys(Engine.LOGCURVES); D[0] = chain.length; let at = 1 + 3 * chain.length
  chain.forEach((s, k) => {
    const kind = s.n ? 0 : ['', 'scale', 'curves', 'places', 'matrix', 'cdl', 'linear', 'log'].indexOf(s.kind); if (kind < 0) throw Error('the graphics card does not know this kind of step')
    D.set([kind, at, s.n || (kind === 7 ? names.indexOf(s.name) : 0)], 1 + 3 * k)
    if (s.n) D.set(s.data, at); else if (s.lists) { let p = at + 6; s.lists.forEach((l, i) => { D[at + i] = p; D[at + 3 + i] = l.length; D.set(l, p); p += l.length }) }
    else if (kind === 1) D.set([...s.by, ...s.add, +(s.low != null), s.low || 0, +(s.high != null), s.high || 0], at); else if (kind === 4) D.set(s.m, at); else if (kind === 5) D.set([...s.slope, ...s.offset, ...s.power, s.sat], at)
    at += size(s)
  })
  return D
}
let ready, up = false
/** The graphics card, or an error that says why not. */
function open() {
  return ready ||= (async () => {
    if (!globalThis.navigator || !navigator.gpu) throw Error('no WebGPU')
    const adapter = await navigator.gpu.requestAdapter({ powerPreference: 'high-performance' }); if (!adapter) throw Error('no graphics card')
    if (adapter.info && adapter.info.isFallbackAdapter) throw Error('only a simulated graphics card')
    const device = await adapter.requestDevice(), g = { device, name: [adapter.info.vendor, adapter.info.architecture].join(' '), lost: '' }
    device.lost.then(i => { g.lost = i.message || i.reason; ready = null; up = false })
    device.pushErrorScope('validation'); const module = device.createShaderModule({ code: SHADER }), bad = (await module.getCompilationInfo()).messages.filter(m => m.type === 'error'); if (bad.length) throw Error(bad.map(m => `${m.lineNum}:${m.linePos} ${m.message}`).join('\n'))
    const kinds = ['read-only-storage', 'read-only-storage', 'read-only-storage', 'storage', 'uniform', 'read-only-storage'], layout = device.createBindGroupLayout({ entries: kinds.map((type, binding) => ({ binding, visibility: 4, buffer: type === 'uniform' ? { type, hasDynamicOffset: true } : { type } })) })
    g.layout = layout; const all = device.createPipelineLayout({ bindGroupLayouts: [layout] }); g.pipes = {}
    await Promise.all(['raw', 'jpeg', 'cube', 'photo'].map(async entryPoint => g.pipes[entryPoint] = await device.createComputePipelineAsync({ layout: all, compute: { module, entryPoint } })))
    const e = await device.popErrorScope(); if (e) throw Error(e.message); up = true; return g
  })().catch(e => { ready = null; throw e })
}
/** jobs: [kind, table, words, steps]. Returns the words of all jobs, one Uint32Array each. */
async function start(l, lights, small, jobs, pixels) {
  if (l.edits.show || l.edits.showMask) throw Error('ranges are shown by the processor')
  const g = await open(), d = g.device, words = jobs.reduce((s, j) => s + j[2], 0), size = 4 * words, made = []
  if (size > d.limits.maxStorageBufferBindingSize || size > d.limits.maxBufferSize) throw Error('too much for the graphics card')
  d.pushErrorScope('out-of-memory'); d.pushErrorScope('validation')
  const buffer = (size, usage, data) => { const b = d.createBuffer({ size: Math.max(16, size), usage }); made.push(b); if (data) d.queue.writeBuffer(b, 0, data); return b }
  try {
    const p = buffer(4 * (8944 + 20 * Math.max(1, lights.length)), 0x88, numbers(l, lights)), kept = l.lut && g.lut && g.lut.of === l.lut ? g.lut.buffer : null, data = kept ? null : !l.lut ? new Float32Array(4) : l.lut.chain ? steps(l.lut.chain) : l.lut.data, D = !l.lut ? buffer(16, 0x88, data) : kept || (g.lut && g.lut.buffer.destroy(), g.lut = { of: l.lut, buffer: d.createBuffer({ size: data.byteLength, usage: 0x88 }) }, d.queue.writeBuffer(g.lut.buffer, 0, data), g.lut.buffer), S = buffer(small ? small.data.byteLength : 16, 0x88, small ? small.data : new Float32Array(4))
    const out = buffer(size, 0x84), read = buffer(size, 0x9), step = 256, which = new Uint32Array(step / 4 * jobs.length); let at = 0; jobs.forEach(([, table, n, steps], i) => { which.set([table, at, steps || 0], step / 4 * i); at += n })
    const J = buffer(which.byteLength, 0x48, which), group = d.createBindGroup({ layout: g.layout, entries: [p, D, S, out, J, buffer(pixels ? pixels.byteLength : 16, 0x88, pixels)].map((b, binding) => ({ binding, resource: binding === 4 ? { buffer: b, size: 16 } : { buffer: b } })) })
    jobs.forEach(([kind, , n, steps], i) => { // each table on its own, so a slow card never works so long that Windows restarts it
      const c = d.createCommandEncoder(), pass = c.beginComputePass(); pass.setPipeline(g.pipes[kind]); pass.setBindGroup(0, group, [step * i]); const k = Math.ceil((kind === 'photo' ? n : steps ? steps ** 3 : n) / 64), high = Math.ceil(k / 60000); pass.dispatchWorkgroups(Math.ceil(k / high), high); pass.end(); if (i === jobs.length - 1) c.copyBufferToBuffer(out, 0, read, 0, size); d.queue.submit([c.finish()])
    })
    const mapped = read.mapAsync(1).catch(e => e), wrong = await d.popErrorScope(), full = await d.popErrorScope(); if (wrong || full) throw Error((wrong || full).message)
    const e = await mapped; if (e) throw e; if (g.lost) throw Error(g.lost)
    const all = new Uint32Array(read.getMappedRange().slice(0)); at = 0; return jobs.map(j => all.slice(at, at += j[2]))
  } finally { for (const b of made) b.destroy() }
}
/** Never waits longer than 10 seconds: a stuck card counts as a failed one. */
const run = (...a) => { let t; return Promise.race([start(...a), new Promise((_, no) => t = setTimeout(() => no(Error('the graphics card did not answer')), a[4] ? 3000 : 10000))]).finally(() => clearTimeout(t)) }
/** Compares 200 entries of every table with the processor. A card or driver that calculates wrongly never gets a look onto the camera. */
function check(l, lights, tables, jpeg, small) {
  const look = Engine.master(l), S = Engine.SENSOR, [R, G, B] = Engine.RAW_PLACES, [us, vs, ys] = Engine.PLACES, near = (v, m) => Math.min(m - 1, Math.max(-m, Math.round(v))); let off = 0, all = 0
  const judge = (a, b) => { const d = Math.max(...a.map((x, i) => Math.abs(x - b[i]))); all++; if (d) off++; if (!(d <= 16)) throw Error('the graphics card calculated something else than the processor') }
  tables.forEach((t, k) => { const { change } = Engine.rawLook(look, l.editor, lights[k].slice(1, 3)); for (let i = 0; i < 200; i++) {
    const at = Math.floor(Math.random() * ENTRIES), r = R[at & 63], g = G[at >> 6 & 127], b = B[at >> 13], o = change([S[r], S[g], S[b]]), x = t[at]
    judge([x >> 21, x << 11 >> 22, x << 21 >> 21], [near(Engine.sensorCode(o[0]) - r, 1024), near((Engine.sensorCode(o[1]) - g) / 2, 512), near(Engine.sensorCode(o[2]) - b, 1024)]) } })
  if (off > .03 * all + 2) throw Error('the graphics card is not exact enough')
}
const RAW = i => ['raw', i, ENTRIES], JPEG = ['jpeg', 0, ENTRIES], CUBE = n => ['cube', 0, 3 * n ** 3, n]
return { open, run, check, isUp: () => up, photo: async (l, rgba) => { const n = rgba.length / 4, [r] = await run(l, [], null, [['photo', 0, n, n]], new Uint32Array(rgba.buffer, rgba.byteOffset, n)); return new Uint8ClampedArray(r.buffer) }, RAW, JPEG, CUBE, ENTRIES, stop: async () => (await open()).device.destroy() }
}
if (typeof module !== 'undefined') module.exports = GpuCode
