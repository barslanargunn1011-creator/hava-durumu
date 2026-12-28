// 3B şehir, arka plan işi: harita karosunu (OpenMapTiles, z14) okur; yol, bina ve ağaç geometrisini üretir.
// Birimler metre; karonun kuzeybatı köşesi (0,0), x doğu, y kuzey (karo içinde eksi).
'use strict';
const BOL = 8, IZ = 1024;
const karolar = new Map();

// ---- MVT ----
function Oku(b) { this.b = b; this.p = 0; this.d = new DataView(b.buffer, b.byteOffset, b.byteLength); }
Oku.prototype = {
  v() { let r = 0, k = 1, x; do { x = this.b[this.p++]; r += (x & 127) * k; k *= 128; } while (x & 128); return r; },
  metin(n) { const s = new TextDecoder().decode(this.b.subarray(this.p, this.p + n)); this.p += n; return s; },
  atla(t) { if (t === 0) this.v(); else if (t === 1) this.p += 8; else if (t === 2) { const n = this.v(); this.p += n; } else if (t === 5) this.p += 4; else throw Error('pbf'); }
};
function mvt(buf) {
  const o = new Oku(buf), kat = {};
  while (o.p < buf.length) {
    const e = o.v(); if (e !== 26) { o.atla(e & 7); continue; }
    const son = o.v() + o.p, k = { ad: '', oz: [], an: [], de: [], ex: 4096 };
    while (o.p < son) {
      const t = o.v();
      if (t === 10) k.ad = o.metin(o.v());
      else if (t === 18) { const n = o.v(); k.oz.push([o.p, o.p + n]); o.p += n; }
      else if (t === 26) k.an.push(o.metin(o.v()));
      else if (t === 34) {
        const s = o.v() + o.p; let d = null;
        while (o.p < s) {
          const f = o.v(), i = f >> 3;
          if (i === 1) d = o.metin(o.v()); else if (i === 2) { d = o.d.getFloat32(o.p, true); o.p += 4; } else if (i === 3) { d = o.d.getFloat64(o.p, true); o.p += 8; }
          else if (i === 4 || i === 5) d = o.v(); else if (i === 6) { const z = o.v(); d = z % 2 ? -(z + 1) / 2 : z / 2; } else if (i === 7) d = !!o.v(); else o.atla(f & 7);
        }
        k.de.push(d);
      } else if (t === 40) k.ex = o.v(); else o.atla(t & 7);
    }
    kat[k.ad] = k;
  }
  // Her öğe: {t: 1 nokta/2 çizgi/3 alan, o: özellikler, g: halkalar [[x,y,...]]}
  return (ad, m) => { const k = kat[ad]; if (!k) return []; const s = m / k.ex; return k.oz.map(([a, b]) => {
    o.p = a; const f = { t: 0, o: {}, g: [] };
    while (o.p < b) {
      const t = o.v();
      if (t === 18) { const s2 = o.v() + o.p; while (o.p < s2) { const x = k.an[o.v()]; f.o[x] = k.de[o.v()]; } }
      else if (t === 24) f.t = o.v();
      else if (t === 34) {
        const s2 = o.v() + o.p; let x = 0, y = 0, h = null;
        while (o.p < s2) {
          const c = o.v(), i = c & 7; let n = c >> 3;
          if (i === 7) continue;
          while (n--) { const q = o.v(), w = o.v(); x += (q >> 1) ^ -(q & 1); y += (w >> 1) ^ -(w & 1); if (i === 1) { h = []; f.g.push(h); } h.push(x * s, -y * s); }
        }
      } else o.atla(t & 7);
    }
    return f;
  }); };
}

// ---- Geometri yardımcıları ----
function alan(h) { let a = 0; for (let i = 0, j = h.length - 2; i < h.length; j = i, i += 2) a += h[j] * h[i + 1] - h[i] * h[j + 1]; return a / 2; }
function sade(h, e) { // tekrar eden ve düz giden köşeleri at
  let l = []; for (let i = 0; i < h.length; i += 2) { const n = l.length; if (n && Math.hypot(h[i] - l[n - 2], h[i + 1] - l[n - 1]) < .25) continue; l.push(h[i], h[i + 1]); }
  while (l.length > 6 && Math.hypot(l[0] - l[l.length - 2], l[1] - l[l.length - 1]) < .25) l.length -= 2;
  for (let d = true; d && l.length > 6;) { d = false;
    for (let i = 0; i < l.length && l.length > 6; i += 2) { const n = l.length, a = (i + n - 2) % n, b = (i + 2) % n, dx = l[b] - l[a], dy = l[b + 1] - l[a + 1], u = Math.hypot(dx, dy) || 1;
      if (Math.abs((l[i] - l[a]) * dy - (l[i + 1] - l[a + 1]) * dx) / u < e) { l.splice(i, 2); d = true; } } }
  return l;
}
function ters(h) { const r = []; for (let i = h.length - 2; i >= 0; i -= 2) r.push(h[i], h[i + 1]); return r; }
function kay(h, d) { // saat yönü tersine halkayı dışa (d>0) kaydırır
  const n = h.length, r = [];
  for (let i = 0; i < n; i += 2) {
    const a = (i + n - 2) % n, b = (i + 2) % n; let ax = h[i] - h[a], ay = h[i + 1] - h[a + 1], bx = h[b] - h[i], by = h[b + 1] - h[i + 1];
    const al = Math.hypot(ax, ay) || 1, bl = Math.hypot(bx, by) || 1; ax /= al; ay /= al; bx /= bl; by /= bl;
    const nx = ay + by, ny = -ax - bx, k = Math.max(.35, 1 + ax * bx + ay * by); r.push(h[i] + nx / k * d, h[i + 1] + ny / k * d);
  }
  return r;
}
/** Kulak kesme; ilk halka dış, ötekiler delik. Köşe dizinlerini döndürür (dizi noktaları birleştirilmiş sırada). */
function ucgen(hl) {
  const X = [], Y = []; hl.forEach(h => { for (let i = 0; i < h.length; i += 2) { X.push(h[i]); Y.push(h[i + 1]); } });
  const N = X.length, sonra = new Int32Array(N + hl.length * 2 + 4), once = new Int32Array(N + hl.length * 2 + 4), K = new Int32Array(N + hl.length * 2 + 4); let say = N;
  for (let i = 0; i < N; i++) K[i] = i;
  let bas = 0; const uc = [];
  hl.forEach((h, q) => { const n = h.length / 2, yon = alan(h) > 0 === (q === 0); for (let i = 0; i < n; i++) { const a = bas + i, b = bas + (i + 1) % n; if (yon) { sonra[a] = b; once[b] = a; } else { sonra[b] = a; once[a] = b; } } uc.push(bas); bas += n; });
  const x = i => X[K[i]], y = i => Y[K[i]], tr = (a, b, c) => (x(b) - x(a)) * (y(c) - y(a)) - (y(b) - y(a)) * (x(c) - x(a));
  // Delikleri sağdan sola dışa bağla
  const de = uc.slice(1).map(s => { let m = s, i = s; do { if (x(i) > x(m)) m = i; i = sonra[i]; } while (i !== s); return m; }).sort((a, b) => x(b) - x(a));
  for (const h of de) {
    let i = uc[0], en = -1, eu = 1e30; const hx = x(h), hy = y(h);
    do { const j = sonra[i]; if ((y(i) <= hy) !== (y(j) <= hy)) { const xx = x(i) + (hy - y(i)) * (x(j) - x(i)) / (y(j) - y(i)); if (xx >= hx && xx < eu) { eu = xx; en = x(i) > x(j) ? i : j; } } i = j; } while (i !== uc[0]);
    if (en < 0) continue;
    // Görünen köşe: (h, kesişim, en) üçgeninin içinde kalan en yakın köşe
    const px = x(en), py = y(en), sr = Math.sign((eu - hx) * (py - hy)) || 1; let bk = 1e30, v = en; i = uc[0];
    do { if (i !== en && x(i) >= hx) { const a = x(i) - hx, b = y(i) - hy, c1 = (eu - hx) * b * sr, c2 = ((px - eu) * b - (py - hy) * (x(i) - eu)) * sr, c3 = ((hx - px) * (y(i) - py) - (hy - py) * (x(i) - px)) * sr;
      if (c1 >= 0 && c2 >= 0 && c3 >= 0) { const m = Math.abs(b) / (a + 1e-9); if (m < bk) { bk = m; v = i; } } } i = sonra[i]; } while (i !== uc[0]);
    const h2 = say++, v2 = say++; K[h2] = K[h]; K[v2] = K[v]; const vn = sonra[v], hp = once[h];
    sonra[v] = h; once[h] = v; sonra[hp] = h2; once[h2] = hp; sonra[h2] = v2; once[v2] = h2; sonra[v2] = vn; once[vn] = v2;
  }
  const r = []; let i = uc[0], kalan = 0, d = i; do { kalan++; d = sonra[d]; } while (d !== i);
  let bos = 0, gev = 0;
  while (kalan > 2) {
    const a = once[i], c = sonra[i], t = tr(a, i, c); let kulak = t > 1e-9 || gev > 1;
    if (kulak && gev < 1) { const x0 = Math.min(x(a), x(i), x(c)), x1 = Math.max(x(a), x(i), x(c)), y0 = Math.min(y(a), y(i), y(c)), y1 = Math.max(y(a), y(i), y(c));
      for (let p = sonra[c]; p !== a; p = sonra[p]) { const u = x(p), w = y(p); if (u < x0 || u > x1 || w < y0 || w > y1) continue; if (K[p] === K[a] || K[p] === K[i] || K[p] === K[c]) continue;
        if (tr(sonra[p], p, once[p]) > 0 && tr(once[p], p, sonra[p]) > 0) continue;
        if (tr(a, i, p) >= 0 && tr(i, c, p) >= 0 && tr(c, a, p) >= 0) { kulak = false; break; } } }
    if (kulak || Math.abs(t) <= 1e-9) { if (Math.abs(t) > 1e-9) r.push(K[a], K[i], K[c]); sonra[a] = c; once[c] = a; kalan--; i = sonra[c]; bos = 0; }
    else { i = c; if (++bos > kalan) { bos = 0; if (++gev > 2) break; } }
  }
  return { X, Y, r };
}
/** Alan öğesini dış+delikler kümelerine ayırır. */
function kume(g) { const l = []; let y = 0; for (const h of g) { if (h.length < 6) continue; const a = alan(h); if (!a) continue; if (!y) y = Math.sign(a); if (Math.sign(a) === y) l.push([h]); else if (l.length) l[l.length - 1].push(h); } return l; }
function rast(s) { return () => { s = (s + 0x6D2B79F5) | 0; let t = Math.imul(s ^ (s >>> 15), 1 | s); t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t; return ((t ^ (t >>> 14)) >>> 0) / 4294967296; }; }

/** Büyüyen köşe deposu: konum3 doku2 normal+katman renk. 28 bayt. */
class Ag {
  constructor() { this.n = 0; this.al(4096); this.i = []; }
  al(k) { const e = this.b; this.b = new ArrayBuffer(k * 28); if (e) new Uint8Array(this.b).set(new Uint8Array(e)); this.f = new Float32Array(this.b); this.u = new Uint8Array(this.b); this.s = new Int8Array(this.b); this.k = k; }
  k1(x, y, z, u, v, nx, ny, nz, kat, c, a) { if (this.n === this.k) this.al(this.k * 2); const o = this.n * 7, q = this.n * 28; const f = this.f; f[o] = x; f[o + 1] = y; f[o + 2] = z; f[o + 3] = u; f[o + 4] = v;
    this.s[q + 20] = nx * 127; this.s[q + 21] = ny * 127; this.s[q + 22] = nz * 127; this.u[q + 23] = kat; this.u[q + 24] = c >> 16; this.u[q + 25] = c >> 8 & 255; this.u[q + 26] = c & 255; this.u[q + 27] = a; return this.n++; }
  /** Dört köşe [x,y,z]; normal kendiliğinden. */
  dort(a, b, c, d, uv, kat, r, t) {
    const ux = b[0] - a[0], uy = b[1] - a[1], uz = b[2] - a[2], vx = d[0] - a[0], vy = d[1] - a[1], vz = d[2] - a[2]; let nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx; const l = Math.hypot(nx, ny, nz) || 1; nx /= l; ny /= l; nz /= l;
    const i = this.n; this.k1(...a, uv[0], uv[1], nx, ny, nz, kat, r, t); this.k1(...b, uv[2], uv[1], nx, ny, nz, kat, r, t); this.k1(...c, uv[2], uv[3], nx, ny, nz, kat, r, t); this.k1(...d, uv[0], uv[3], nx, ny, nz, kat, r, t); this.i.push(i, i + 1, i + 2, i, i + 2, i + 3);
  }
  /** Merkezi (x,y), tabanı z olan döndürülmüş kutu; altı çizilmez. */
  kutu(x, y, z, w, d, h, ax, ay, kat, r, t, ust = r, m = 2) {
    const p = (s, q, e) => [x + ax * s * w / 2 - ay * q * d / 2, y + ay * s * w / 2 + ax * q * d / 2, z + e], k = [[-1, -1], [1, -1], [1, 1], [-1, 1]];
    for (let i = 0; i < 4; i++) { const a = k[i], b = k[(i + 1) % 4]; this.dort(p(...a, 0), p(...b, 0), p(...b, h), p(...a, h), [0, 0, (i % 2 ? d : w) / m, h / m], kat, r, t); }
    this.dort(p(-1, -1, h), p(1, -1, h), p(1, 1, h), p(-1, 1, h), [0, 0, w / m, d / m], kat, ust, t);
  }
  duz(hl, z, kat, r, t, m) { const u = ucgen(hl), b = this.n; for (let i = 0; i < u.X.length; i++) this.k1(u.X[i], u.Y[i], z, u.X[i] / m, u.Y[i] / m, 0, 0, 1, kat, r, t); for (const q of u.r) this.i.push(b + q); }
  ver() { return { b: this.b.slice(0, this.n * 28), i: new Uint32Array(this.i).buffer, n: this.i.length }; }
}

// ---- Yollar ----
const YOL = { motorway: [11.2, 3], trunk: [10.6, 3], primary: [10.2, 3], secondary: [7.6, 2], tertiary: [7.2, 2], minor: [5.6, 1], service: [4, 0], busway: [6.5, 1], bus_guideway: [6.5, 1], raceway: [6, 0], track: [2.6, 0] };
const CIFT = { motorway: [13.6, -4], trunk: [13.6, -4], primary: [13, -4], secondary: [9.4, -2], tertiary: [8.4, -2], minor: [6.6, 0] };
const SIRA = ['track', 'service', 'raceway', 'minor', 'busway', 'bus_guideway', 'tertiary', 'secondary', 'primary', 'trunk', 'motorway'];
function yolBil(o) {
  const c = String(o.class || ''); if (!YOL[c] || o.brunnel === 'tunnel') return null;
  const tek = o.oneway === 1 || o.oneway === true || o.oneway === -1; let [w, l] = (tek || !CIFT[c] ? YOL : CIFT)[c]; if (o.ramp) { w = 5.4; l = 1; }
  if (c === 'service' && o.service === 'parking_aisle') w = 5; return { c, w, l, tek, ters: o.oneway === -1 };
}
/** Köşe: x y kx ky yan boy uca yarim serit tur (10 float). [kx,ky] kenar yönü; genişlik gölgelendiricide verilir. */
function serit(V, I, g, yarim, l, tur, yuvarlak) {
  const p = []; for (let i = 0; i < g.length; i += 2) { const n = p.length; if (!n || Math.hypot(g[i] - p[n - 2], g[i + 1] - p[n - 1]) > .3) p.push(g[i], g[i + 1]); }
  const n = p.length / 2; if (n < 2) return; let top = 0; const s = [0]; for (let i = 1; i < n; i++) s.push(top += Math.hypot(p[2 * i] - p[2 * i - 2], p[2 * i + 1] - p[2 * i - 1]));
  const ek = (x, y, kx, ky, yan, boy, uca) => { V.push(x, y, kx, ky, yan, boy, uca, yarim, l, tur); return V.length / 10 - 1; };
  let e = -1;
  for (let i = 0; i < n; i++) {
    let ax = 0, ay = 0, bx = 0, by = 0; if (i) { ax = p[2 * i] - p[2 * i - 2]; ay = p[2 * i + 1] - p[2 * i - 1]; const u = Math.hypot(ax, ay); ax /= u; ay /= u; } if (i < n - 1) { bx = p[2 * i + 2] - p[2 * i]; by = p[2 * i + 3] - p[2 * i + 1]; const u = Math.hypot(bx, by); bx /= u; by /= u; } if (!i) { ax = bx; ay = by; } if (i === n - 1) { bx = ax; by = ay; }
    const k = 1 + ax * bx + ay * by, uca = Math.min(s[i], top - s[i]);
    if (k < .55) { // keskin dönüş: şeridi böl, arayı yuvarlak kapat
      const a = ek(p[2 * i], p[2 * i + 1], -ay, ax, -1, s[i], 0); ek(p[2 * i], p[2 * i + 1], ay, -ax, 1, s[i], 0); if (e >= 0) I.push(e, e + 1, a + 1, e, a + 1, a); yuv(p[2 * i], p[2 * i + 1]);
      e = ek(p[2 * i], p[2 * i + 1], -by, bx, -1, s[i], 0); ek(p[2 * i], p[2 * i + 1], by, -bx, 1, s[i], 0); continue;
    }
    const nx = -(ay + by) / k, ny = (ax + bx) / k, a = ek(p[2 * i], p[2 * i + 1], nx, ny, -1, s[i], uca); ek(p[2 * i], p[2 * i + 1], -nx, -ny, 1, s[i], uca);
    if (e >= 0) I.push(e, e + 1, a + 1, e, a + 1, a); e = a;
  }
  function yuv(x, y) { const o = ek(x, y, 0, 0, 0, 0, 0); for (let i = 0; i <= 10; i++) { const a = i * Math.PI / 5; ek(x, y, Math.cos(a), Math.sin(a), 1, 0, 0); if (i) I.push(o, o + i, o + i + 1); } }
  if (yuvarlak) { yuv(p[0], p[1]); yuv(p[2 * n - 2], p[2 * n - 1]); }
}

const CEPHE = [0xEFE6D6, 0xE9D9BE, 0xDDC3A5, 0xE8CFC2, 0xD9D6CF, 0xC9CCD0, 0xE6DCC0, 0xD6B8A0, 0xF2EEE6, 0xCFD6D2, 0xE4C9A6, 0xBFC6CC], TUGLA = [0xA8664F, 0x9A5B48, 0xB57A5E, 0x8E5D4C];
const KIREMIT = [0xB5674A, 0xA95A40, 0xBE7355, 0x9D5642, 0xB36F58];

function karo(key, buf, M) {
  const oku = mvt(buf), al = (ad, m) => { try { return oku(ad, m); } catch (e) { return []; } }, oc = new Uint8Array(IZ * IZ), hc = M / IZ, bak = (x, y) => { const i = Math.floor(x / hc), j = Math.floor(-y / hc); return i < 0 || j < 0 || i >= IZ || j >= IZ ? 255 : oc[j * IZ + i]; };
  const boya = (hl, d) => { let y0 = 1e9, y1 = -1e9; for (let i = 1; i < hl[0].length; i += 2) { const y = -hl[0][i] / hc; y0 = Math.min(y0, y); y1 = Math.max(y1, y); }
    for (let j = Math.max(0, Math.floor(y0)); j <= Math.min(IZ - 1, y1); j++) { const Y = -(j + .5) * hc, k = []; for (const h of hl) for (let i = 0, q = h.length - 2; i < h.length; q = i, i += 2) if ((h[i + 1] > Y) !== (h[q + 1] > Y)) k.push(h[i] + (Y - h[i + 1]) * (h[q] - h[i]) / (h[q + 1] - h[i + 1])); k.sort((a, b) => a - b);
      for (let i = 0; i + 1 < k.length; i += 2) for (let x = Math.max(0, Math.round(k[i] / hc)); x < Math.min(IZ, Math.round(k[i + 1] / hc)); x++) oc[j * IZ + x] |= d; } };
  const cizgi = (g, r, d) => { const R = Math.ceil(r / hc); for (let i = 2; i < g.length; i += 2) { const L = Math.hypot(g[i] - g[i - 2], g[i + 1] - g[i - 1]), n = Math.max(1, Math.ceil(L / hc)); for (let k = 0; k <= n; k++) { const cx = (g[i - 2] + (g[i] - g[i - 2]) * k / n) / hc, cy = -(g[i - 1] + (g[i + 1] - g[i - 1]) * k / n) / hc;
    for (let y = Math.max(0, Math.floor(cy - R)); y <= Math.min(IZ - 1, cy + R); y++) for (let x = Math.max(0, Math.floor(cx - R)); x <= Math.min(IZ - 1, cx + R); x++) if ((x + .5 - cx) ** 2 + (y + .5 - cy) ** 2 <= (r / hc) ** 2) oc[y * IZ + x] |= d; } } };
  // Yer: 1 çim, 2 orman, 3 su, 4 açık alan, 5 meydan/okul
  const yV = [], yI = []; const yer = (f, tur, d) => { if (f.t !== 3) return; for (const k of kume(f.g)) { const u = ucgen(k), b = yV.length / 3; for (let i = 0; i < u.X.length; i++) yV.push(u.X[i], u.Y[i], tur); for (const q of u.r) yI.push(b + q); if (d) boya(k, d); } };
  al('landuse', M).forEach(f => { const c = f.o.class; if (/school|university|college|kindergarten|hospital|stadium/.test(c)) yer(f, 5, 0); else if (/pitch|playground|cemetery/.test(c)) yer(f, 1, 32); });
  al('landcover', M).forEach(f => { const c = f.o.class; if (c === 'wood') yer(f, 2, 4); else if (c === 'grass' || c === 'farmland' || c === 'wetland') yer(f, 1, c === 'grass' ? 8 : 32); else if (c === 'sand' || c === 'rock') yer(f, 4, 32); });
  al('park', M).forEach(f => { if (!/national|protected|nature/.test(String(f.o.class))) yer(f, 1, 8); }); al('water', M).forEach(f => { if (f.o.brunnel !== 'tunnel') yer(f, 3, 16); });
  // Yollar
  const kovalar = SIRA.map(() => []), yayaV = [], yayaI = [], rayV = [], rayI = [], kopru = [], eksen = [];
  al('transportation', M).forEach(f => { if (f.t !== 2) return; const o = f.o, y = yolBil(o);
    if (y) f.g.forEach(g => { if (y.ters) g = ters(g); kovalar[SIRA.indexOf(y.c)].push([g, y]); cizgi(g, y.w / 2 + .9, 1); });
    else if (o.class === 'path' && o.brunnel !== 'tunnel') f.g.forEach(g => { if (o.brunnel === 'bridge') { kopru.push(g); return; } const w = o.subclass === 'pedestrian' ? 5 : 2; serit(yayaV, yayaI, g, w / 2, 0, 1, true); cizgi(g, w / 2, 1); });
    else if ((o.class === 'rail' || o.class === 'transit') && o.brunnel !== 'tunnel') f.g.forEach(g => { serit(rayV, rayI, g, 1.6, 0, 2, false); cizgi(g, 2, 1); }); });
  const V = [], I = []; kovalar.forEach((l, s) => l.forEach(([g, y]) => { serit(V, I, g, y.w / 2, y.l, s, true); eksen.push({ g, w: y.w, tek: y.tek, s }); }));
  const agac = Array.from({ length: BOL * BOL }, () => []), direk = Array.from({ length: BOL * BOL }, () => []), pr = (x, y) => Math.min(BOL - 1, Math.max(0, Math.floor(x / M * BOL))) + BOL * Math.min(BOL - 1, Math.max(0, Math.floor(-y / M * BOL)));
  // Binalar
  const bin = Array.from({ length: BOL * BOL }, () => []); let say = 0;
  al('building', M).forEach(f => { if (f.t !== 3 || f.o.hide_3d) return; for (const k of kume(f.g)) { if (alan(k[0]) < 0) k.forEach((h, i) => k[i] = ters(h)); const a = Math.abs(alan(k[0])); if (a < 14) continue; boya(k, 2);
    let x = 0, y = 0; for (let i = 0; i < k[0].length; i += 2) { x += k[0][i]; y += k[0][i + 1]; } x /= k[0].length / 2; y /= k[0].length / 2; if (x < 0 || y > 0 || x >= M || y <= -M) continue; bin[pr(x, y)].push({ k, a, h: +f.o.render_height || 0, t: +f.o.render_min_height || 0, x, y }); say++; } });
  const R = rast(key.split('/').reduce((a, b) => a * 31 + +b, 7));
  const dik = (x, y, s, t) => { if (x < 0 || y > 0 || x >= M || y <= -M) return; agac[pr(x, y)].push(x, y, s, R() * 6.283 + 7 * t); };
  // Kaldırım ağaçları ve direkler
  kovalar.forEach((l, s) => { if (s < 3) return; l.forEach(([g, y]) => { const ana = s >= 6; let kal = 6 + R() * 8, dk = R() * 20;
    for (let i = 2; i < g.length; i += 2) { const dx = g[i] - g[i - 2], dy = g[i + 1] - g[i - 1], L = Math.hypot(dx, dy); if (L < .5) continue; const ux = dx / L, uy = dy / L;
      for (let d = kal; d < L; d += 11) for (const q of [-1, 1]) { if (R() > (ana ? .6 : .36)) continue; const o = y.w / 2 + 1.9 + R() * .8, x = g[i - 2] + ux * (d + R() * 3) - uy * o * q, z = g[i - 1] + uy * (d + R() * 3) + ux * o * q; if ((bak(x, z) & ~40) === 0 && !(bak(x + 1.5, z) & 2) && !(bak(x - 1.5, z) & 2)) dik(x, z, .62 + R() * .45, R() < .12 ? 2 : R() < .5 ? 0 : 1); }
      if (ana) for (let d = dk; d < L; d += 32) { const o = y.w / 2 + .9, x = g[i - 2] + ux * d + uy * o, z = g[i - 1] + uy * d - ux * o; if (x > 0 && z < 0 && x < M && z > -M && !(bak(x, z) & 2)) direk[pr(x, z)].push(x, z, 1, Math.atan2(ux, -uy)); }
    } }); });
  // Park, orman ve boş arsalar
  const ad = 7; for (let y = 0; y < M; y += ad) for (let x = 0; x < M; x += ad) { const px = x + R() * ad, py = -y - R() * ad, b = bak(px, py), r = R(); if (b & 0x33) continue; if (b & 4 ? r < .62 : b & 8 ? r < .27 : r < .045) dik(px, py, .7 + R() * .7, R() < (b & 4 ? .45 : .2) ? 2 : R() < .5 ? 0 : 1); }
  // Yol yazıları
  const adlar = [], gor = new Set(); al('transportation_name', M).forEach(f => { const t = f.o['name:latin'] || f.o.name; if (f.t !== 2 || !t || f.o.class === 'path' || f.o.class === 'rail' || f.o.class === 'transit') return; const by = /primary|trunk|motorway/.test(f.o.class) ? 4 : /secondary|tertiary/.test(f.o.class) ? 3.2 : 2.5, ge = t.length * by * .56;
    for (const g of f.g) { let en = 0, e; for (let i = 0; i < g.length - 2; i += 2) { let j = i + 2, ux = g[j] - g[i], uy = g[j + 1] - g[i + 1]; const L0 = Math.hypot(ux, uy) || 1; ux /= L0; uy /= L0; while (j + 2 < g.length) { const ax = g[j + 2] - g[i], ay = g[j + 3] - g[i + 1]; if (Math.abs(ax * uy - ay * ux) > .8 || ax * ux + ay * uy < 0) break; j += 2; } const L = Math.hypot(g[j] - g[i], g[j + 1] - g[i + 1]); if (L > en) { en = L; e = [i, j]; } }
      if (!e || en < ge) continue; const [i, j] = e, x = (g[i] + g[j]) / 2, y = (g[i + 1] + g[j + 1]) / 2; if (x < 0 || y > 0 || x > M || y < -M) continue; const kk = t + Math.round(x / 260) + ',' + Math.round(y / 260); if (gor.has(kk)) continue; gor.add(kk); adlar.push({ t, x, y, a: Math.atan2(g[j + 1] - g[i + 1], g[j] - g[i]), b: by, en }); } });
  adlar.sort((a, b) => b.b - a.b); adlar.length = Math.min(adlar.length, 220);
  // Ana ekranın yola oturtma işi için yol parçaları: x0 y0 x1 y1 genişlik tekyön
  const ek = []; eksen.forEach(e => { if (e.s < 1) return; for (let i = 2; i < e.g.length; i += 2) ek.push(e.g[i - 2], e.g[i - 1], e.g[i], e.g[i + 1], e.w, e.tek ? 1 : 0); });
  karolar.set(key, { bin, agac, direk, kopru, pr, bak, M, eksen });
  const T = a => new Float32Array(a).buffer, U = a => new Uint32Array(a).buffer, r = { is: 'karo', key, say, yer: [T(yV), U(yI)], yaya: [T(yayaV), U(yayaI)], ray: [T(rayV), U(rayI)], yol: [T(V), U(I)], ek: T(ek), adlar };
  postMessage(r, [...r.yer, ...r.yaya, ...r.ray, ...r.yol, r.ek]);
}

// ---- Binalar ----
function bina(A, b, D, R) {
  const k = b.k.map(h => sade(h, .35)).filter(h => h.length >= 6); if (!k.length) return; const h = k[0], ns = h.length / 2;
  // Haritada yüksekliği yazmayan binalara (5 m) alanına göre kat verilir
  let kat = b.h && Math.abs(b.h - 5) > .1 ? Math.max(1, Math.round((b.h - b.t) / 3.1)) : b.a < 45 ? 1 : b.a < 95 ? 2 + (R() < .4) : b.a < 750 ? 4 + Math.floor(R() * 3) : b.a < 1800 ? 3 + Math.floor(R() * 2) : 2;
  const z0 = b.t, H = z0 + kat * 3.1, tugla = R() < .16, renk = tugla ? TUGLA[R() * 4 | 0] : CEPHE[R() * CEPHE.length | 0], t = R() * 255 | 0, buyuk = b.a > 1400 || kat > 11, cep = buyuk ? 3 : tugla ? 0 : R() * 3 | 0, carsi = kat > 2 && R() < .35 && !buyuk;
  for (const hl of k) { const n = hl.length; for (let i = 0; i < n; i += 2) {
    const j = (i + 2) % n, x0 = hl[i], y0 = hl[i + 1], x1 = hl[j], y1 = hl[j + 1], L = Math.hypot(x1 - x0, y1 - y0), ux = (x1 - x0) / L, uy = (y1 - y0) / L, bol = Math.round(L / 3.1); let zz = z0;
    if (L < 2.4 || kat < 1 || b.a < 30) { A.dort([x0, y0, z0], [x1, y1, z0], [x1, y1, H], [x0, y0, H], [0, 0, L / 6, (H - z0) / 6], 5, renk, t); continue; }
    if (z0 < 1 && kat > 1) { A.dort([x0, y0, 0], [x1, y1, 0], [x1, y1, 3.1], [x0, y0, 3.1], [0, 0, bol / 2, 1], carsi ? 4 : 5, carsi ? 0xE8E4DC : renk, t); zz = 3.1; }
    A.dort([x0, y0, zz], [x1, y1, zz], [x1, y1, H], [x0, y0, H], [0, 0, bol / 2, Math.round((H - zz) / 3.1) / 2], cep, renk, t);
    // Balkonlar: uzun cephelerde bir ya da iki sıra
    if (!buyuk && kat > 2 && L > 7.5 && R() < .62) { const g = L / bol, l = L > 15 && R() < .7 ? [1, bol - 2] : [R() * (bol - 1) | 0]; for (const q of l) { const m = (q + .5) * g + (bol > 3 ? g / 2 : 0), w = Math.min(g * 1.55, L - 1), cx = x0 + ux * m + uy * .62, cy = y0 + uy * m - ux * .62;
      for (let f = 1; f < kat; f++) { D.kutu(cx, cy, z0 + f * 3.1 - .12, w, 1.25, .16, ux, uy, 5, 0xD9D6D0, t); const e = z0 + f * 3.1; const o = [cx + uy * .6, cy - ux * .6]; D.kutu(o[0], o[1], e, w, .08, .95, ux, uy, 5, R() < .2 ? 0x8E979E : renk, t); for (const s of [-1, 1]) D.kutu(cx + ux * s * (w / 2 - .04), cy + uy * s * (w / 2 - .04), e, .08, 1.2, .95, ux, uy, 5, renk, t); } } }
    // Klima dış birimleri
    if (kat > 1 && !buyuk) for (let q = 0; q < bol; q++) for (let f = 1; f < kat; f++) if (R() < .07) { const m = (q + .98) * L / bol; if (m < L - .6) D.kutu(x0 + ux * m + uy * .22, y0 + uy * m - ux * .22, z0 + f * 3.1 + .35, .85, .4, .62, ux, uy, 9, 0xDDDFE0, t); }
  } }
  // Çatı
  const ki = KIREMIT[R() * 5 | 0], kir = !buyuk && kat < 9 && k.length === 1 && b.a < 1100;
  if (kir && ns === 4) { const e = kay(h, .55), P = i => [e[2 * (i % 4)], e[2 * (i % 4) + 1]], uz = (a, b) => Math.hypot(a[0] - b[0], a[1] - b[1]); let s = uz(P(0), P(1)) + uz(P(2), P(3)) >= uz(P(1), P(2)) + uz(P(3), P(0)) ? 0 : 1;
    const p = [0, 1, 2, 3].map(i => P(i + s)), kis = (uz(p[1], p[2]) + uz(p[3], p[0])) / 2, uzn = (uz(p[0], p[1]) + uz(p[2], p[3])) / 2, y = Math.min(kis * .24, 3.4), m1 = [(p[1][0] + p[2][0]) / 2, (p[1][1] + p[2][1]) / 2], m0 = [(p[3][0] + p[0][0]) / 2, (p[3][1] + p[0][1]) / 2], q = Math.min(.5, kis / 2 / uzn), a = [m0[0] + (m1[0] - m0[0]) * q, m0[1] + (m1[1] - m0[1]) * q, H + y], c = [m1[0] + (m0[0] - m1[0]) * q, m1[1] + (m0[1] - m1[1]) * q, H + y];
    const sr = kis / 2 / 2.4, z = p.map(v => [v[0], v[1], H]), yuz = (u, v, w, x) => { const L = uz(u, v), on = (r) => { const dx = (v[0] - u[0]) / L, dy = (v[1] - u[1]) / L; return ((r[0] - u[0]) * dx + (r[1] - u[1]) * dy) / 2.4; }, n0 = A.n; const nx = (v[1] - u[1]) / L, ny = -(v[0] - u[0]) / L, g = Math.hypot(kis / 2, y), nz = kis / 2 / g, ny2 = y / g; for (const [r, vv] of [[u, 0], [v, 0], [w, sr], [x, sr]]) A.k1(r[0], r[1], r[2], on(r), vv, nx * ny2, ny * ny2, nz, 6, ki, t); A.i.push(n0, n0 + 1, n0 + 2, n0, n0 + 2, n0 + 3); };
    yuz(z[0], z[1], c, a); yuz(z[1], z[2], c, c); yuz(z[2], z[3], a, c); yuz(z[3], z[0], a, a);
    for (let i = 0; i < 4; i++) { const u = z[i], v = z[(i + 1) % 4]; A.dort([u[0], u[1], H - .22], [v[0], v[1], H - .22], v, u, [0, 0, 1, .1], 5, 0xCFC8BC, t); }
    if (R() < .8) { const f = .3 + R() * .4; D.kutu(a[0] + (c[0] - a[0]) * f + .8, a[1] + (c[1] - a[1]) * f + .5, H + y * .6, .7, .7, y * .4 + 1.3, 1, 0, 5, 0xB9A898, t); }
    if (R() < .4) D.kutu((p[0][0] + c[0]) / 2, (p[0][1] + c[1]) / 2, H + y * .5 + .1, 1.7, 1, .9, (p[1][0] - p[0][0]) / uz(p[0], p[1]), (p[1][1] - p[0][1]) / uz(p[0], p[1]), 9, 0x3E5470, t);
    return; }
  const ic = kay(h, -Math.min(4, Math.sqrt(b.a) * .22)), ai = alan(ic);
  if (kir && ns < 13 && ai > b.a * .22 && ai < b.a * .9) { const e = kay(h, .5), y = Math.min(4, Math.sqrt(b.a) * .22) * .5, n = e.length; for (let i = 0; i < n; i += 2) { const j = (i + 2) % n, L = Math.hypot(e[j] - e[i], e[j + 1] - e[i + 1]); A.dort([e[i], e[i + 1], H], [e[j], e[j + 1], H], [ic[j], ic[j + 1], H + y], [ic[i], ic[i + 1], H + y], [0, 0, L / 2.4, 1.4], 6, ki, t); A.dort([e[i], e[i + 1], H - .22], [e[j], e[j + 1], H - .22], [e[j], e[j + 1], H], [e[i], e[i + 1], H], [0, 0, 1, .1], 5, 0xCFC8BC, t); } A.duz([ic], H + y, 6, ki, t, 2.4); return; }
  // Düz çatı ve korkuluğu
  const gri = [0xC9C6BF, 0xBDBBB6, 0xD3CEC4][R() * 3 | 0]; A.duz(k, H, 7, gri, t, 9);
  for (const hl of k) { const n = hl.length, w = kay(hl, -.25); for (let i = 0; i < n; i += 2) { const j = (i + 2) % n; if (Math.hypot(hl[j] - hl[i], hl[j + 1] - hl[i + 1]) < .4) continue; const a = [hl[i], hl[i + 1]], c = [hl[j], hl[j + 1]], d = [w[j], w[j + 1]], e = [w[i], w[i + 1]]; A.dort([...a, H], [...c, H], [...c, H + .75], [...a, H + .75], [0, 0, 1, .1], 5, renk, t); A.dort([...d, H], [...e, H], [...e, H + .75], [...d, H + .75], [0, 0, 1, .1], 5, 0xC4C0B8, t); A.dort([...a, H + .75], [...c, H + .75], [...d, H + .75], [...e, H + .75], [0, 0, 1, .1], 5, 0xDDD9D0, t); } }
  if (b.a > 110) { const n = h.length; let en = 0, ux = 1, uy = 0; for (let i = 0; i < n; i += 2) { const j = (i + 2) % n, L = Math.hypot(h[j] - h[i], h[j + 1] - h[i + 1]); if (L > en) { en = L; ux = (h[j] - h[i]) / L; uy = (h[j + 1] - h[i + 1]) / L; } }
    const icinde = (x, y) => { let s = false; for (const g of k) for (let i = 0, j = g.length - 2; i < g.length; j = i, i += 2) if ((g[i + 1] > y) !== (g[j + 1] > y) && x < (g[j] - g[i]) * (y - g[i + 1]) / (g[j + 1] - g[i + 1]) + g[i]) s = !s; return s; }, koy = (x, y, r) => [[-r, -r], [r, -r], [r, r], [-r, r]].every(([a, c]) => icinde(x + ux * a - uy * c, y + uy * a + ux * c));
    if (koy(b.x, b.y, 2.4)) D.kutu(b.x, b.y, H, 3.6, 4.4, 2.6, ux, uy, 5, renk, t, gri);
    const S = Math.sqrt(b.a) / 2; for (let i = 0; i < (buyuk ? 9 : 4); i++) { const x = b.x + (R() * 2 - 1) * S, y = b.y + (R() * 2 - 1) * S; if (Math.hypot(x - b.x, y - b.y) < 4 || !koy(x, y, 1.3)) continue; if (R() < .5) { D.kutu(x, y, H, 2.2, 1.6, 1, ux, uy, 9, 0xC5CACD, t); } else { const p = (a, c, z) => [x + ux * a - uy * c, y + uy * a + ux * c, H + z]; D.dort(p(-1.2, -.8, .25), p(1.2, -.8, .25), p(1.2, .7, 1.1), p(-1.2, .7, 1.1), [0, 0, 1, 1], 9, 0x34496B, t); D.dort(p(1.2, .7, 0), p(-1.2, .7, 0), p(-1.2, .7, 1.1), p(1.2, .7, 1.1), [0, 0, 1, 1], 9, 0x8D949A, t); } } }
}
function ustgecit(A, g) { // yaya köprüsü: tabla, korkuluk, saydam görünümlü çatı, ayaklar
  const Z = 5.4; let top = 0; for (let i = 2; i < g.length; i += 2) top += Math.hypot(g[i] - g[i - 2], g[i + 1] - g[i - 1]); if (top < 9) return;
  for (let i = 2; i < g.length; i += 2) { const L = Math.hypot(g[i] - g[i - 2], g[i + 1] - g[i - 1]); if (L < .5) continue; const ux = (g[i] - g[i - 2]) / L, uy = (g[i + 1] - g[i - 1]) / L, x = (g[i] + g[i - 2]) / 2, y = (g[i + 1] + g[i - 1]) / 2;
    A.kutu(x, y, Z, L + .6, 3.4, .5, ux, uy, 9, 0x9BA1A6, 0); for (const s of [-1, 1]) A.kutu(x - uy * s * 1.65, y + ux * s * 1.65, Z + .5, L + .6, .08, 1.05, ux, uy, 9, 0x7F878D, 0); A.kutu(x, y, Z + 3, L + .8, 3.7, .14, ux, uy, 9, 0xB9C0C4, 0);
    for (let d = 2; d < L; d += 4) for (const s of [-1, 1]) A.kutu(g[i - 2] + ux * d - uy * s * 1.65, g[i - 1] + uy * d + ux * s * 1.65, Z + .5, .12, .12, 2.5, ux, uy, 9, 0x7F878D, 0); }
  for (const i of [0, g.length - 2]) for (const s of [-1, 1]) A.kutu(g[i] + s * .9, g[i + 1], 0, .55, .55, Z, 1, 0, 9, 0xA7A9AA, 0);
}
function parca(key, i, no) {
  const K = karolar.get(key); if (!K) return; const A = new Ag(), D = new Ag(), R = rast(i * 7919 + key.length * 13 + 5);
  for (const b of K.bin[i]) { const r = rast((b.x * 73 | 0) * 31 + (b.y * 91 | 0)); try { bina(A, b, D, r); } catch (e) { /* bozuk şekil: bina atlanır */ } }
  for (const g of K.kopru) { const m = g.length >> 2 << 1; if (K.pr(g[m], g[m + 1]) === i) ustgecit(A, g); }
  const a = A.ver(), d = D.ver(), t = new Float32Array(K.agac[i]).buffer, l = new Float32Array(K.direk[i]).buffer; postMessage({ is: 'parca', key, i, a, d, t, l }, [a.b, a.i, d.b, d.i, t, l]);
}
self.onmessage = async e => {
  const m = e.data;
  if (m.is === 'karo') { try { let y; for (let k = 0; k < 3; k++) { try { y = await fetch(m.url); if (y.ok || y.status === 404 || y.status === 204) break; } catch (x) { if (k === 2) throw x; } await new Promise(r => setTimeout(r, 700 * (k + 1))); }
    if (!y.ok && y.status !== 404) throw Error('karo ' + y.status); karo(m.key, y.status === 404 || y.status === 204 ? new Uint8Array(0) : new Uint8Array(await y.arrayBuffer()), m.M); } catch (x) { postMessage({ is: 'hata', key: m.key, ne: String(x) }); } }
  else if (m.is === 'parca') parca(m.key, m.i); else if (m.is === 'sil') karolar.delete(m.key);
};
