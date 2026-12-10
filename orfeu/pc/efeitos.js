// Ajustes da voz no estilo do Eloquence (a mesma conta do Efeitos.java do Android), por TD-PSOLA:
// acha o tom, marca cada ciclo e remonta com outro tom, velocidade, tamanho da cabeça, tremor e sopro.
'use strict';

function ajustes(v) {
  const j = (v && v.ajustes) || {};
  const n = (k, d) => (typeof j[k] === 'number' && isFinite(j[k]) ? j[k] : d);
  return {
    velocidade: n('velocidade', 1), tom: n('tom', 0), cabeca: n('cabeca', 0), variacao: n('variacao', 100),
    respiracao: n('respiracao', 0), aspereza: n('aspereza', 0), volume: n('volume', 100), pausas: n('pausas', 100),
  };
}

function neutro(a) {
  return Math.abs(a.velocidade - 1) < 0.01 && Math.abs(a.tom) < 0.05 && Math.abs(a.cabeca) < 0.5
    && Math.abs(a.variacao - 100) < 0.5 && a.respiracao < 0.5 && a.aspereza < 0.5;
}

function aplicar(x, sr, a) {
  if (!x || !x.length) return x;
  const y = neutro(a) ? Float32Array.from(x) : psola(x, sr, a);
  const g = a.volume / 100;
  let pico = 0;
  for (let i = 0; i < y.length; i++) { y[i] *= g; const v = Math.abs(y[i]); if (v > pico) pico = v; }
  if (pico > 0.98) { const k = 0.98 / pico; for (let i = 0; i < y.length; i++) y[i] *= k; }
  return y;
}

// gerador com semente (o mesmo som a cada vez) e normal por Box-Muller
function aleatorio(semente) {
  let s = semente >>> 0, guardado = null;
  const u = () => { s = (s + 0x6D2B79F5) >>> 0; let t = s; t = Math.imul(t ^ (t >>> 15), t | 1); t ^= t + Math.imul(t ^ (t >>> 7), t | 61); return ((t ^ (t >>> 14)) >>> 0) / 4294967296; };
  return () => {
    if (guardado !== null) { const g = guardado; guardado = null; return g; }
    const a = Math.max(1e-12, u()), b = u(), r = Math.sqrt(-2 * Math.log(a));
    guardado = r * Math.sin(2 * Math.PI * b);
    return r * Math.cos(2 * Math.PI * b);
  };
}

function acharTom(xo, sro, passoO) {
  const d = Math.max(1, Math.floor(sro / 11025));
  const x = new Float32Array(Math.floor(xo.length / d));
  for (let i = 0; i < x.length; i++) { let s = 0; for (let k = 0; k < d; k++) s += xo[i * d + k]; x[i] = s / d; }
  const sr = Math.floor(sro / d);
  const n = Math.floor(xo.length / passoO) + 1;
  const f0 = new Float32Array(n);
  const minP = Math.floor(sr / 450), maxP = Math.floor(sr / 55), jan = maxP * 2;
  for (let q = 0; q < n; q++) {
    const c = Math.floor(q * passoO / d), ini = c - Math.floor(jan / 2);
    if (ini < 0 || ini + jan + maxP >= x.length) continue;
    let e0 = 0;
    for (let i = 0; i < jan; i++) e0 += x[ini + i] * x[ini + i];
    if (e0 / jan < 1e-6) continue;
    let melhor = 0, pm = 0;
    for (let p = minP; p <= maxP; p++) {
      let s = 0, e1 = 0;
      for (let i = 0; i < jan; i++) { const b = x[ini + i + p]; s += x[ini + i] * b; e1 += b * b; }
      const r = s / Math.sqrt(e0 * e1 + 1e-12);
      if (r > melhor) { melhor = r; pm = p; }
    }
    if (pm > 0 && melhor > 0.5) {
      for (let div = 3; div >= 2; div--) {
        const p2 = Math.round(pm / div);
        if (p2 < minP) continue;
        let s = 0, e1 = 0;
        for (let i = 0; i < jan; i++) { const b = x[ini + i + p2]; s += x[ini + i] * b; e1 += b * b; }
        if (s / Math.sqrt(e0 * e1 + 1e-12) > melhor * 0.9) { pm = p2; break; }
      }
    }
    f0[q] = melhor > 0.55 && pm > 0 ? sr / pm : 0;
  }
  const m = Float32Array.from(f0);
  for (let q = 2; q < n - 2; q++) {
    if (f0[q] === 0) continue;
    const v = [f0[q - 2], f0[q - 1], f0[q], f0[q + 1], f0[q + 2]].sort((a, b) => a - b);
    if (v[2] > 0) m[q] = v[2];
  }
  return m;
}

function psola(x, sr, a) {
  const passo = Math.max(1, Math.floor(sr / 200));
  const f0 = acharTom(x, sr, passo);
  const cap = Math.floor(x.length / Math.max(1, Math.floor(sr / 500))) + 16;
  const marcas = new Int32Array(cap), per = new Float32Array(cap), voz = new Uint8Array(cap);
  let nm = 0, t = 0;
  const padrao = Math.floor(sr / 200);
  let somaLog = 0, nv = 0;
  for (const f of f0) if (f > 0) { somaLog += Math.log(f); nv++; }
  const mediaLog = nv > 0 ? somaLog / nv : Math.log(150);
  while (t < x.length && nm < cap) {
    const q = Math.min(f0.length - 1, Math.floor(t / passo));
    const f = f0[q];
    const p = f > 0 ? Math.round(sr / f) : padrao;
    let pos = t;
    if (f > 0) {
      const ini = Math.max(0, t - Math.floor(p / 3)), fim = Math.min(x.length - 1, t + Math.floor(p / 3));
      let mx = -1;
      for (let i = ini; i <= fim; i++) { const v = Math.abs(x[i]); if (v > mx) { mx = v; pos = i; } }
      if (nm > 0 && pos <= marcas[nm - 1]) pos = marcas[nm - 1] + p;
    }
    if (pos >= x.length) break;
    marcas[nm] = pos; per[nm] = p; voz[nm] = f > 0 ? 1 : 0; nm++;
    t = pos + p;
  }
  if (nm < 2) return Float32Array.from(x);

  const fatorTom = Math.pow(2, a.tom / 12), k = a.variacao / 100;
  const alfa = Math.pow(2, a.cabeca / 100 * 0.5);
  const vel = Math.max(0.3, Math.min(4, a.velocidade));
  const r = aleatorio(7);
  const jitter = a.aspereza / 100 * 0.06, shimmer = a.aspereza / 100 * 0.35, sopro = a.respiracao / 100 * 0.9;
  const y = new Float32Array(Math.floor(x.length / vel) + sr);
  let to = marcas[0] / vel, suave = 0;
  for (;;) {
    const ta = to * vel;
    if (ta >= x.length) break;
    let lo = 0, hi = nm - 1;
    while (lo < hi) { const mid = (lo + hi) >>> 1; if (marcas[mid] < ta) lo = mid + 1; else hi = mid; }
    let j = lo;
    if (j > 0 && Math.abs(marcas[j - 1] - ta) < Math.abs(marcas[j] - ta)) j--;
    const p = per[j];
    let pSaida;
    if (voz[j]) {
      const f = sr / p;
      let fNovo = Math.exp(mediaLog + k * (Math.log(f) - mediaLog)) * fatorTom;
      fNovo = Math.max(40, Math.min(900, fNovo));
      suave = 0.7 * suave + 0.3 * r();
      pSaida = sr / fNovo * (1 + jitter * suave);
    } else pSaida = p;
    const esc = voz[j] ? alfa : 1;
    const tamS = Math.round(p / esc);
    const amp = voz[j] ? 1 + shimmer * 0.5 * r() : 1;
    const c = Math.round(to);
    let energia = 0;
    for (let i = -tamS; i < tamS; i++) {
      const o = c + i;
      if (o < 0 || o >= y.length) continue;
      const posA = marcas[j] + i * esc, i0 = Math.floor(posA);
      if (i0 < 0 || i0 + 1 >= x.length) continue;
      const fr = posA - i0, s = x[i0] * (1 - fr) + x[i0 + 1] * fr;
      const w = 0.5 - 0.5 * Math.cos(Math.PI * (i + tamS) / tamS);
      y[o] += s * w * amp;
      energia += s * s;
    }
    if (sopro > 0 && voz[j]) {
      const rms = Math.sqrt(energia / Math.max(1, 2 * tamS));
      let ant = 0;
      for (let i = -tamS; i < tamS; i++) {
        const o = c + i;
        if (o < 0 || o >= y.length) continue;
        const ruido = r(), hp = ruido - ant; ant = ruido;
        const w = 0.5 - 0.5 * Math.cos(Math.PI * (i + tamS) / tamS);
        y[o] += hp * w * rms * sopro * 0.22;
      }
    }
    to += Math.max(sr / 1000, pSaida);
  }
  const fim = Math.min(y.length, Math.floor(x.length / vel) + Math.floor(sr / 50));
  const z = y.slice(0, fim);
  let pX = 0, pY = 0;
  for (const v of x) pX = Math.max(pX, Math.abs(v));
  for (const v of z) pY = Math.max(pY, Math.abs(v));
  if (pY > 0 && pX > 0) { const g = pX / pY; if (g < 1) for (let i = 0; i < z.length; i++) z[i] *= g; }
  return z;
}

module.exports = { ajustes, neutro, aplicar, acharTom };
