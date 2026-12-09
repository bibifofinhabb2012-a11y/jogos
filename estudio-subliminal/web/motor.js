// Motor de mixagem do Estúdio Subliminal.
// Gera o áudio amostra por amostra, em blocos, sempre do início para o fim: o mesmo motor
// toca a prévia e grava a exportação. Nada aqui depende da tela.
'use strict';

const TAXA = 44100;

function dbGanho(db) { return db <= -90 ? 0 : Math.pow(10, db / 20); }

// volume em porcentagem, como nos outros apps. A curva é quadrática: 50% fica perto de
// menos 12 dB, 25% perto de menos 24 dB, 10% perto de menos 40 dB. Assim a parte de baixo,
// onde mora o subliminal, tem passos finos.
function ganhoPct(pct) { const x = Math.max(0, +pct || 0) / 100; return x * x; }
function ganhoCamada(c) { return c.vol !== undefined ? ganhoPct(c.vol) : dbGanho(+c.volume || 0); }
function pctDeDb(db) { return Math.max(0, Math.min(100, Math.round(100 * Math.pow(10, db / 40) / 5) * 5)); }

// panorâmica de mesma potência: -1 esquerda, 0 centro, 1 direita
function panGanhos(p) {
  const a = (Math.max(-1, Math.min(1, p)) + 1) * Math.PI / 4;
  return [Math.cos(a) * Math.SQRT2, Math.sin(a) * Math.SQRT2];
}

function sorteador(semente) {
  let a = semente >>> 0 || 1;
  return function () {
    a = (a + 0x6D2B79F5) | 0;
    let t = Math.imul(a ^ (a >>> 15), 1 | a);
    t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t;
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
  };
}

function hashTexto(s) {
  let h = 2166136261;
  for (let i = 0; i < s.length; i++) { h ^= s.charCodeAt(i); h = Math.imul(h, 16777619); }
  return h >>> 0;
}

// Filtro biquad (receitas de Robert Bristow-Johnson)
class Filtro {
  constructor(tipo, f, q) { this.x1 = this.x2 = this.y1 = this.y2 = 0; this.tipo = tipo; this.q = q || 0.707; this.ajustar(f); }
  ajustar(f, q) {
    if (q) this.q = q;
    const w = 2 * Math.PI * Math.min(Math.max(f, 10), TAXA * 0.45) / TAXA;
    const c = Math.cos(w), s = Math.sin(w), al = s / (2 * this.q);
    let b0, b1, b2;
    const a0 = 1 + al, a1 = -2 * c, a2 = 1 - al;
    if (this.tipo === 'pb') { b0 = (1 - c) / 2; b1 = 1 - c; b2 = (1 - c) / 2; }
    else if (this.tipo === 'pa') { b0 = (1 + c) / 2; b1 = -(1 + c); b2 = (1 + c) / 2; }
    else { b0 = al; b1 = 0; b2 = -al; } // passa-faixa, pico em 0 dB
    this.b0 = b0 / a0; this.b1 = b1 / a0; this.b2 = b2 / a0; this.a1 = a1 / a0; this.a2 = a2 / a0;
  }
  p(x) {
    const y = this.b0 * x + this.b1 * this.x1 + this.b2 * this.x2 - this.a1 * this.y1 - this.a2 * this.y2;
    this.x2 = this.x1; this.x1 = x; this.y2 = this.y1; this.y1 = y;
    return y;
  }
}

// Ruídos
class Rosa { // filtro de Paul Kellet
  constructor(r) { this.r = r; this.b0 = this.b1 = this.b2 = this.b3 = this.b4 = this.b5 = this.b6 = 0; }
  p() {
    const w = this.r() * 2 - 1;
    this.b0 = 0.99886 * this.b0 + w * 0.0555179; this.b1 = 0.99332 * this.b1 + w * 0.0750759;
    this.b2 = 0.96900 * this.b2 + w * 0.1538520; this.b3 = 0.86650 * this.b3 + w * 0.3104856;
    this.b4 = 0.55000 * this.b4 + w * 0.5329522; this.b5 = -0.7616 * this.b5 - w * 0.0168980;
    const y = this.b0 + this.b1 + this.b2 + this.b3 + this.b4 + this.b5 + this.b6 + w * 0.5362;
    this.b6 = w * 0.115926;
    return y * 0.11;
  }
}
class Marrom {
  constructor(r) { this.r = r; this.v = 0; }
  p() { this.v = (this.v + 0.02 * (this.r() * 2 - 1)) / 1.02; return this.v * 3.5; }
}

// valor que passeia devagar entre mínimo e máximo, com curvas suaves
class Deriva {
  constructor(r, min, max, sMin, sMax) {
    this.r = r; this.min = min; this.max = max; this.sMin = sMin; this.sMax = sMax;
    this.a = this.sortear(); this.b = this.sortear(); this.pos = 0; this.len = this.duracao();
  }
  sortear() { return this.min + this.r() * (this.max - this.min); }
  duracao() { return Math.max(1, Math.round((this.sMin + this.r() * (this.sMax - this.sMin)) * TAXA)); }
  v() {
    if (++this.pos >= this.len) { this.a = this.b; this.b = this.sortear(); this.pos = 0; this.len = this.duracao(); }
    const x = this.pos / this.len;
    return this.a + (this.b - this.a) * (0.5 - 0.5 * Math.cos(Math.PI * x));
  }
}

// ---------- Camadas sintetizadas ----------

class CamadaTom {
  constructor(c) { this.f = +c.freq || 432; this.g = 1; this.pan = panGanhos(+c.pan || 0); this.fase = 0; }
  gerar(L, R, n) {
    const d = 2 * Math.PI * this.f / TAXA, gl = this.g * this.pan[0] * 0.5, gr = this.g * this.pan[1] * 0.5;
    for (let i = 0; i < n; i++) {
      const s = Math.sin(this.fase);
      this.fase += d; if (this.fase > 6.283185307179586) this.fase -= 6.283185307179586;
      L[i] += s * gl; R[i] += s * gr;
    }
  }
}

class CamadaBinaural {
  constructor(c) {
    const base = +c.base || 200, dif = +c.diferenca || 6;
    this.fl = base; this.fr = base + dif; this.g = 0.5; this.a = 0; this.b = 0;
  }
  gerar(L, R, n) {
    const da = 2 * Math.PI * this.fl / TAXA, db = 2 * Math.PI * this.fr / TAXA, g = this.g, P = 6.283185307179586;
    for (let i = 0; i < n; i++) {
      L[i] += Math.sin(this.a) * g; R[i] += Math.sin(this.b) * g;
      this.a += da; if (this.a > P) this.a -= P;
      this.b += db; if (this.b > P) this.b -= P;
    }
  }
}

class CamadaIsocronica {
  constructor(c) {
    this.f = +c.freq || 200; this.pulso = Math.max(0.1, +c.pulso || 10);
    this.g = 0.5; this.pan = panGanhos(+c.pan || 0); this.fase = 0; this.fp = 0;
  }
  gerar(L, R, n) {
    const d = 2 * Math.PI * this.f / TAXA, dp = this.pulso / TAXA;
    // pulso liga metade do ciclo, com rampas suaves (no máximo 10 ms) para não estalar
    const rampa = Math.min(0.1, 0.01 * this.pulso);
    const gl = this.g * this.pan[0], gr = this.g * this.pan[1];
    for (let i = 0; i < n; i++) {
      const ph = this.fp;
      let e = 0;
      if (ph < 0.5) {
        e = ph < rampa ? ph / rampa : ph > 0.5 - rampa ? (0.5 - ph) / rampa : 1;
        e = e * e * (3 - 2 * e);
      }
      const s = Math.sin(this.fase) * e;
      this.fase += d; if (this.fase > 6.283185307179586) this.fase -= 6.283185307179586;
      this.fp += dp; if (this.fp >= 1) this.fp -= 1;
      L[i] += s * gl; R[i] += s * gr;
    }
  }
}

class CamadaRuido {
  constructor(c, semente) {
    const r1 = sorteador(semente), r2 = sorteador(semente ^ 0x9e3779b9);
    this.cor = c.cor || 'rosa'; this.g = 1;
    if (this.cor === 'rosa') { this.l = new Rosa(r1); this.r = new Rosa(r2); }
    else if (this.cor === 'marrom') { this.l = new Marrom(r1); this.r = new Marrom(r2); }
    else { this.l = { p: () => (r1() * 2 - 1) * 0.35 }; this.r = { p: () => (r2() * 2 - 1) * 0.35 }; }
  }
  gerar(L, R, n) {
    const g = this.g;
    for (let i = 0; i < n; i++) { L[i] += this.l.p() * g; R[i] += this.r.p() * g; }
  }
}

// Eventos curtos (gotas, bolhas, estalos) com posição no estéreo
class Eventos {
  constructor() { this.lista = []; }
  somar(L, R, i) {
    const lista = this.lista;
    for (let k = lista.length - 1; k >= 0; k--) {
      const e = lista[k];
      const s = e.gerar();
      L[i] += s * e.gl; R[i] += s * e.gr;
      if (e.fim()) { lista[k] = lista[lista.length - 1]; lista.pop(); }
    }
  }
  pos(e, p) { const g = panGanhos(p); e.gl = g[0]; e.gr = g[1]; if (this.lista.length < 200) this.lista.push(e); }
}

function gota(r, fMin, fMax, ampMax, msMin, msMax, sobe) {
  const f0 = fMin + r() * r() * (fMax - fMin);
  const dur = (msMin + r() * (msMax - msMin)) / 1000 * TAXA;
  const dec = Math.exp(-6.9 / dur);
  let a = ampMax * (0.15 + 0.85 * r() * r()), fase = 0, t = 0;
  return {
    gerar() {
      const f = sobe ? f0 * (1 + sobe * t / dur) : f0 * (1 - 0.2 * t / dur);
      fase += 2 * Math.PI * f / TAXA; t++;
      const s = Math.sin(fase) * a; a *= dec; return s;
    },
    fim() { return a < 1e-4; }
  };
}

function estalo(r, ampMax) {
  const f = new Filtro('pf', 1500 + r() * 4500, 1.5 + r() * 3);
  const dur = (0.4 + r() * 3) / 1000 * TAXA;
  const dec = Math.exp(-6.9 / dur);
  let a = ampMax * (0.1 + 0.9 * Math.pow(r(), 2.5)), t = 0;
  return {
    gerar() { t++; const s = f.p((r() * 2 - 1) * a) * 3; a *= dec; return s; },
    fim() { return a < 1e-4 && t > 50; }
  };
}

class Chuva {
  constructor(r) {
    this.r = r;
    this.n = [new Rosa(sorteador(r() * 4e9)), new Rosa(sorteador(r() * 4e9))];
    this.pa = [new Filtro('pa', 450), new Filtro('pa', 450)];
    this.pb = [new Filtro('pb', 7500), new Filtro('pb', 7500)];
    this.mod = [new Deriva(r, 0.75, 1, 1, 4), new Deriva(r, 0.75, 1, 1, 4)];
    this.taxa = new Deriva(r, 25, 70, 3, 9);
    this.ev = new Eventos();
  }
  gerar(L, R, n, g) {
    const r = this.r;
    for (let i = 0; i < n; i++) {
      L[i] += this.pb[0].p(this.pa[0].p(this.n[0].p())) * 1.3 * this.mod[0].v() * g;
      R[i] += this.pb[1].p(this.pa[1].p(this.n[1].p())) * 1.3 * this.mod[1].v() * g;
      if (r() < this.taxa.v() / TAXA) this.ev.pos(gota(r, 1800, 6500, 0.25 * g, 2, 9, 0), r() * 2 - 1);
      if (r() < 3 / TAXA) this.ev.pos(gota(r, 900, 2500, 0.3 * g, 8, 25, 0.6), r() * 2 - 1);
      this.ev.somar(L, R, i);
    }
  }
}

class Onda { // envelope de uma onda do mar: sobe, quebra e escoa
  constructor(r, atraso) { this.r = r; this.pos = -atraso; this.len = this.dur(); }
  dur() { return Math.round((6 + this.r() * 5.5) * TAXA); }
  v() {
    if (++this.pos >= this.len) { this.pos = 0; this.len = this.dur(); }
    if (this.pos < 0) return 0.08;
    const x = this.pos / this.len;
    const e = x < 0.32 ? Math.pow(Math.sin(Math.PI / 2 * x / 0.32), 2) : Math.exp(-(x - 0.32) * 4.2);
    return 0.08 + 0.92 * e;
  }
}

class Mar {
  constructor(r) {
    const s = r() * 4e9;
    this.ondas = [new Onda(sorteador(s), 0), new Onda(sorteador(s), Math.round(0.35 * TAXA))];
    this.m = [new Marrom(sorteador(r() * 4e9)), new Marrom(sorteador(r() * 4e9))];
    this.e = [new Rosa(sorteador(r() * 4e9)), new Rosa(sorteador(r() * 4e9))];
    this.pb = [new Filtro('pb', 400), new Filtro('pb', 400)];
    this.pa = [new Filtro('pa', 2500), new Filtro('pa', 2500)];
    this.k = 0;
  }
  gerar(L, R, n, g) {
    for (let i = 0; i < n; i++) {
      const atualizar = (this.k++ & 31) === 0;
      for (let c = 0; c < 2; c++) {
        const env = this.ondas[c].v();
        if (atualizar) this.pb[c].ajustar(180 + 2400 * Math.pow(env, 1.6));
        const corpo = this.pb[c].p(this.m[c].p()) * (0.3 + 0.7 * env);
        const espuma = this.pa[c].p(this.e[c].p()) * env * env * env * 0.6;
        const s = (corpo * 1.6 + espuma) * g;
        if (c === 0) L[i] += s; else R[i] += s;
      }
    }
  }
}

class Riacho {
  constructor(r) {
    this.r = r;
    this.n = [new Rosa(sorteador(r() * 4e9)), new Rosa(sorteador(r() * 4e9))];
    this.pf = [new Filtro('pf', 1300, 0.6), new Filtro('pf', 1700, 0.6)];
    this.mod = new Deriva(r, 0.6, 1, 0.3, 1.5);
    this.taxa = new Deriva(r, 40, 110, 1, 4);
    this.ev = new Eventos();
  }
  gerar(L, R, n, g) {
    const r = this.r;
    for (let i = 0; i < n; i++) {
      const m = this.mod.v();
      L[i] += this.pf[0].p(this.n[0].p()) * 1.8 * m * g;
      R[i] += this.pf[1].p(this.n[1].p()) * 1.8 * m * g;
      if (r() < this.taxa.v() / TAXA) this.ev.pos(gota(r, 450, 2800, 0.3 * g, 6, 30, 1.4), r() * 1.6 - 0.8);
      this.ev.somar(L, R, i);
    }
  }
}

class Vento {
  constructor(r) {
    this.r = [sorteador(r() * 4e9), sorteador(r() * 4e9)];
    this.f = [new Deriva(r, 220, 1000, 2, 6), new Deriva(r, 220, 1000, 2, 6)];
    this.q = [new Deriva(r, 0.8, 3.5, 2, 5), new Deriva(r, 0.8, 3.5, 2, 5)];
    this.a = [new Deriva(r, 0.15, 1, 1.5, 6), new Deriva(r, 0.15, 1, 1.5, 6)];
    this.pf = [new Filtro('pf', 500, 2), new Filtro('pf', 500, 2)];
    this.ronco = [new Filtro('pb', 120), new Filtro('pb', 120)];
    this.k = 0;
  }
  gerar(L, R, n, g) {
    for (let i = 0; i < n; i++) {
      const atualizar = (this.k++ & 63) === 0;
      for (let c = 0; c < 2; c++) {
        const f = this.f[c].v(), q = this.q[c].v(), a = this.a[c].v();
        if (atualizar) this.pf[c].ajustar(f, q);
        const w = this.r[c]() * 2 - 1;
        const s = (this.pf[c].p(w) * 2.2 + this.ronco[c].p(w) * 1.8) * a * g;
        if (c === 0) L[i] += s; else R[i] += s;
      }
    }
  }
}

class Fogueira {
  constructor(r) {
    this.r = r;
    this.m = [new Marrom(sorteador(r() * 4e9)), new Marrom(sorteador(r() * 4e9))];
    this.pb = [new Filtro('pb', 160), new Filtro('pb', 160)];
    this.h = [new Rosa(sorteador(r() * 4e9)), new Rosa(sorteador(r() * 4e9))];
    this.pa = [new Filtro('pa', 3000), new Filtro('pa', 3000)];
    this.chiado = new Deriva(r, 0.2, 1, 0.5, 3);
    this.taxa = new Deriva(r, 2, 16, 1, 5);
    this.ev = new Eventos();
    this.rajada = 0;
  }
  gerar(L, R, n, g) {
    const r = this.r;
    for (let i = 0; i < n; i++) {
      const ch = this.chiado.v();
      L[i] += (this.pb[0].p(this.m[0].p()) * 0.9 + this.pa[0].p(this.h[0].p()) * 0.12 * ch) * g;
      R[i] += (this.pb[1].p(this.m[1].p()) * 0.9 + this.pa[1].p(this.h[1].p()) * 0.12 * ch) * g;
      if (this.rajada > 0) this.rajada--;
      const t = this.taxa.v() * (this.rajada > 0 ? 6 : 1);
      if (r() < t / TAXA) {
        this.ev.pos(estalo(r, 0.7 * g), r() * 1.4 - 0.7);
        if (r() < 0.25) this.rajada = Math.round((0.05 + r() * 0.15) * TAXA);
      }
      this.ev.somar(L, R, i);
    }
  }
}

const NATUREZA = { chuva: Chuva, mar: Mar, riacho: Riacho, vento: Vento, fogueira: Fogueira };

class CamadaNatureza {
  constructor(c, semente) {
    const Cls = NATUREZA[c.som] || Chuva;
    this.s = new Cls(sorteador(semente));
    this.g = 1;
  }
  gerar(L, R, n) { this.s.gerar(L, R, n, this.g); }
}

// ---------- Camadas de áudio gravado ----------

// Músicas e sons enviados: uma lista de arquivos tocados um depois do outro, com transição
// suave entre eles. Cada arquivo é [Float32Array L, R] na TAXA.
function planoFaixas(lens, transicao, repetir) {
  const n = lens.length;
  if (!n) return { cf: 0, inicios: [], ciclo: 0 };
  const menor = Math.min.apply(null, lens);
  let cf = Math.min(Math.round((+transicao || 0) * TAXA), Math.floor(menor / 2));
  // um arquivo só, repetindo: pelo menos 50 ms de emenda para não estalar na volta
  if (n === 1) cf = repetir ? Math.max(cf, Math.min(Math.round(0.05 * TAXA), Math.floor(menor / 4))) : 0;
  const inicios = [];
  let t = 0;
  for (const len of lens) { inicios.push(t); t += len - cf; }
  return { cf, inicios, ciclo: Math.max(1, repetir ? t : t + cf) };
}

class CamadaArquivo {
  constructor(c, audios) {
    this.F = (audios || []).filter(a => a && a[0] && a[0].length).map(a => [a[0], a[1] || a[0]]);
    this.repetir = c.repetir !== false;
    this.pan = panGanhos(+c.pan || 0);
    const pl = planoFaixas(this.F.map(f => f[0].length), c.transicao, this.repetir);
    this.cf = pl.cf; this.inicios = pl.inicios; this.ciclo = pl.ciclo;
    this.t = 0;
  }
  gerar(L, R, n) {
    const F = this.F, nf = F.length;
    if (!nf) return;
    const cf = this.cf, C = this.ciclo, gl = this.pan[0], gr = this.pan[1], rep = this.repetir;
    for (let i = 0; i < n; i++, this.t++) {
      const t = this.t;
      if (!rep && t >= C) { this.t += n - i; return; }
      const pos = rep ? t % C : t;
      let l = 0, r = 0;
      for (let k = 0; k < nf; k++) {
        const len = F[k][0].length;
        let p = pos - this.inicios[k];
        if (p < 0 || p >= len) {
          // volta da lista: o fim do último arquivo se mistura com o começo do primeiro
          if (!rep || t < C) continue;
          p = pos + C - this.inicios[k];
          if (p < 0 || p >= len) continue;
        }
        let g = 1;
        if (cf > 0) {
          if (p < cf && !(k === 0 && t < cf)) g *= Math.sin(Math.PI / 2 * p / cf);
          if (p >= len - cf && !(k === nf - 1 && !rep)) g *= Math.cos(Math.PI / 2 * (p - (len - cf)) / cf);
        }
        l += F[k][0][p] * g; r += F[k][1][p] * g;
      }
      L[i] += l * gl; R[i] += r * gr;
    }
  }
}

// Preparação das frases (cada uma um Float32Array mono na TAXA)
function normalizar(x) {
  let soma = 0, pico = 0;
  for (let i = 0; i < x.length; i++) { soma += x[i] * x[i]; const a = Math.abs(x[i]); if (a > pico) pico = a; }
  const rms = Math.sqrt(soma / Math.max(1, x.length));
  if (!rms) return x;
  const g = Math.min(0.18 / rms, 0.97 / pico);
  const y = new Float32Array(x.length);
  for (let i = 0; i < x.length; i++) y[i] = x[i] * g;
  return y;
}

// tira o silêncio do começo e do fim que a voz do aparelho deixa
function aparar(x) {
  let a = 0, b = x.length - 1;
  const lim = 0.003;
  while (a < b && Math.abs(x[a]) < lim) a++;
  while (b > a && Math.abs(x[b]) < lim) b--;
  a = Math.max(0, a - 200); b = Math.min(x.length - 1, b + 400);
  return x.subarray(a, b + 1);
}

function reamostrar(x, fator) {
  if (fator === 1) return x;
  const n = Math.max(1, Math.floor(x.length / fator)), y = new Float32Array(n);
  // filtra antes de acelerar para não embolar os agudos
  let src = x;
  if (fator > 1) {
    const f1 = new Filtro('pb', TAXA * 0.45 / fator), f2 = new Filtro('pb', TAXA * 0.45 / fator);
    src = new Float32Array(x.length);
    for (let i = 0; i < x.length; i++) src[i] = f2.p(f1.p(x[i]));
  }
  for (let i = 0; i < n; i++) {
    const p = i * fator, k = Math.floor(p), f = p - k;
    y[i] = (src[k] || 0) * (1 - f) + (src[k + 1] || 0) * f;
  }
  return y;
}

function inverter(x) { const y = new Float32Array(x); y.reverse(); return y; }

function passaBaixa(x, f) {
  const a = new Filtro('pb', f), b = new Filtro('pb', f), c = new Filtro('pb', f), y = new Float32Array(x.length);
  for (let i = 0; i < x.length; i++) y[i] = c.p(b.p(a.p(x[i])));
  return y;
}

const PORTADORA_ULTRA = 18500;

function prepararFrases(clipes, c) {
  const acel = +c.acelerar || 1, ultra = c.modo === 'ultrassonica';
  return clipes.map(x => {
    let y = normalizar(aparar(x));
    if (c.invertida) y = inverter(y);
    y = reamostrar(y, acel);
    if (ultra) y = normalizar(passaBaixa(y, 3000));
    return y;
  });
}

class CamadaVoz {
  constructor(c, clipes) {
    this.frases = prepararFrases(clipes || [], c);
    const rep = Math.max(1, +c.repetir || 1);
    const pausa = Math.round((+c.intervalo || 0) * TAXA);
    // a sequência de um ciclo: cada frase repetida, com a pausa depois de cada uma
    this.inicios = []; this.qual = [];
    let t = 0;
    this.frases.forEach((f, i) => {
      for (let k = 0; k < rep; k++) { this.inicios.push(t); this.qual.push(i); t += f.length + pausa; }
    });
    this.ciclo = Math.max(1, t);
    const copias = Math.max(1, Math.min(12, +c.copias || 1));
    this.copias = [];
    for (let k = 0; k < copias; k++) {
      let p = +c.pan || 0;
      if (c.espalhar && copias > 1) p = -0.85 + 1.7 * k / (copias - 1);
      const g = panGanhos(p);
      this.copias.push({ desloc: Math.round(k * this.ciclo / copias), gl: g[0], gr: g[1] });
    }
    // várias cópias somadas ficam mais altas: compensa
    this.g = 1 / Math.sqrt(copias) * 0.9;
    this.ultra = c.modo === 'ultrassonica';
    this.t = 0;
  }
  gerar(L, R, n) {
    if (!this.frases.length) { this.t += n; return; }
    const t0 = this.t, t1 = t0 + n, C = this.ciclo;
    for (const cp of this.copias) {
      const r0 = t0 - cp.desloc;
      const mIni = Math.floor(r0 / C) - 1, mFim = Math.floor((t1 - 1 - cp.desloc) / C);
      const gl = this.g * cp.gl, gr = this.g * cp.gr;
      for (let m = mIni; m <= mFim; m++) {
        const base = cp.desloc + m * C;
        for (let j = 0; j < this.inicios.length; j++) {
          const f = this.frases[this.qual[j]];
          const s = base + this.inicios[j], e = s + f.length;
          if (e <= t0 || s >= t1) continue;
          const a = Math.max(s, t0), b = Math.min(e, t1);
          if (this.ultra) {
            const w = 2 * Math.PI * PORTADORA_ULTRA / TAXA;
            for (let t = a; t < b; t++) {
              const v = f[t - s] * Math.sin(w * t) * 1.4;
              L[t - t0] += v * gl; R[t - t0] += v * gr;
            }
          } else {
            for (let t = a; t < b; t++) { const v = f[t - s]; L[t - t0] += v * gl; R[t - t0] += v * gr; }
          }
        }
      }
    }
    this.t = t1;
  }
  duracaoCiclo() { return this.ciclo / TAXA; }
}

// Conversa: as falas da primeira voz e as respostas da segunda, intercaladas, cada voz do seu lado
class CamadaConversa {
  constructor(c, clipes) {
    const a = prepararFrases((clipes && clipes.a) || [], c), b = prepararFrases((clipes && clipes.b) || [], c);
    const pr = Math.round((+c.pausaResposta || 0) * TAXA), pp = Math.round((+c.pausaPar || 0) * TAXA);
    const pa = c.lados === 'centro' ? 0 : c.lados === 'invertido' ? 1 : -1;
    const ga = panGanhos(pa), gb = panGanhos(-pa);
    this.ev = [];
    let t = 0;
    for (let i = 0; i < Math.max(a.length, b.length); i++) {
      if (a[i]) { this.ev.push({ s: t, f: a[i], gl: ga[0], gr: ga[1] }); t += a[i].length; }
      if (b[i]) { if (a[i]) t += pr; this.ev.push({ s: t, f: b[i], gl: gb[0], gr: gb[1] }); t += b[i].length; }
      t += pp;
    }
    this.ciclo = Math.max(1, t);
    this.g = 0.9 / Math.SQRT2;
    this.t = 0;
  }
  gerar(L, R, n) {
    if (!this.ev.length) { this.t += n; return; }
    const t0 = this.t, t1 = t0 + n, C = this.ciclo, g = this.g;
    for (let m = Math.floor(t0 / C) - 1; m <= Math.floor((t1 - 1) / C); m++) {
      const base = m * C;
      for (const e of this.ev) {
        const s = base + e.s, fim = s + e.f.length;
        if (fim <= t0 || s >= t1) continue;
        const a = Math.max(s, t0), b = Math.min(fim, t1), gl = e.gl * g, gr = e.gr * g;
        for (let t = a; t < b; t++) { const v = e.f[t - s]; L[t - t0] += v * gl; R[t - t0] += v * gr; }
      }
    }
    this.t = t1;
  }
  duracaoCiclo() { return this.ciclo / TAXA; }
}

// ---------- Mistura ----------

// recursos: { arquivos: {id: [Float32Array L, R]}, vozes: {camadaId: [Float32Array...]} }
class Motor {
  constructor(projeto, recursos, so) {
    this.total = Math.round((+projeto.duracaoMin || 10) * 60 * TAXA);
    this.entrada = Math.round((+projeto.fadeEntrada || 0) * TAXA);
    this.saida = Math.round((+projeto.fadeSaida || 0) * TAXA);
    // o projeto original (quando vem uma cópia) é lido ao vivo: mexer no volume na prévia muda na hora
    this.vivo = projeto.origem || projeto;
    this.t = 0;
    this.camadas = [];
    this.gAnt = -1;
    for (const c of projeto.camadas || []) {
      if (so ? c.id !== so : !c.ativa) continue;
      const semente = hashTexto(c.id + (projeto.id || ''));
      let k = null;
      if (c.tipo === 'tom') k = new CamadaTom(c);
      else if (c.tipo === 'binaural') k = new CamadaBinaural(c);
      else if (c.tipo === 'isocronico') k = new CamadaIsocronica(c);
      else if (c.tipo === 'ruido') k = new CamadaRuido(c, semente);
      else if (c.tipo === 'natureza') k = new CamadaNatureza(c, semente);
      else if (c.tipo === 'arquivo') k = new CamadaArquivo(c, (c.arquivos || []).map(a => recursos.arquivos && recursos.arquivos[a.id]));
      else if (c.tipo === 'voz') k = new CamadaVoz(c, recursos.vozes && recursos.vozes[c.id]);
      else if (c.tipo === 'conversa') k = new CamadaConversa(c, recursos.vozes && recursos.vozes[c.id]);
      if (k) this.camadas.push({ k, c, gAnt: -1 });
    }
  }
  restante() { return this.total - this.t; }
  // devolve [L, R] com até n amostras; vazio quando acabou
  gerar(n) {
    n = Math.max(0, Math.min(n, this.total - this.t));
    const L = new Float32Array(n), R = new Float32Array(n);
    if (!n) return [L, R];
    if (!this.bL || this.bL.length < n) { this.bL = new Float32Array(n); this.bR = new Float32Array(n); }
    const bL = this.bL, bR = this.bR;
    for (const cam of this.camadas) {
      bL.fill(0, 0, n); bR.fill(0, 0, n);
      cam.k.gerar(bL, bR, n);
      // muda o volume aos poucos dentro do bloco, para não estalar
      const g1 = ganhoCamada(cam.c), g0 = cam.gAnt < 0 ? g1 : cam.gAnt;
      cam.gAnt = g1;
      if (g0 === g1) { for (let i = 0; i < n; i++) { L[i] += bL[i] * g1; R[i] += bR[i] * g1; } }
      else { const d = (g1 - g0) / n; for (let i = 0; i < n; i++) { const g = g0 + d * i; L[i] += bL[i] * g; R[i] += bR[i] * g; } }
    }
    const v = this.vivo;
    const gG1 = v.volGeral !== undefined ? ganhoPct(v.volGeral) : dbGanho(+v.volumeGeral || 0);
    const gG0 = this.gAnt < 0 ? gG1 : this.gAnt, dG = (gG1 - gG0) / n;
    this.gAnt = gG1;
    const t0 = this.t, T = this.total, ent = this.entrada, sai = this.saida;
    for (let i = 0; i < n; i++) {
      const t = t0 + i;
      let e = gG0 + dG * i;
      if (t < ent) { const x = t / ent; e *= x * x; }
      if (T - t < sai) { const x = (T - t) / sai; e *= x * x; }
      L[i] = limitar(L[i] * e); R[i] = limitar(R[i] * e);
    }
    this.t += n;
    return [L, R];
  }
}

// limitador suave: até 0,8 passa igual; acima, curva até 1 sem estourar
function limitar(x) {
  const a = Math.abs(x);
  if (a <= 0.8) return x;
  const y = 0.8 + 0.2 * Math.tanh((a - 0.8) / 0.2);
  return x < 0 ? -y : y;
}

function paraPcm16(L, R) {
  const n = L.length, out = new Int16Array(n * 2);
  for (let i = 0; i < n; i++) {
    out[2 * i] = Math.max(-32768, Math.min(32767, Math.round(L[i] * 32767)));
    out[2 * i + 1] = Math.max(-32768, Math.min(32767, Math.round(R[i] * 32767)));
  }
  return out;
}

function base64Bytes(u8) {
  let s = '';
  for (let i = 0; i < u8.length; i += 0x8000) s += String.fromCharCode.apply(null, u8.subarray(i, i + 0x8000));
  return btoa(s);
}

if (typeof module !== 'undefined') module.exports = { Motor, TAXA, paraPcm16, base64Bytes, dbGanho, ganhoPct, pctDeDb, planoFaixas, CamadaVoz, CamadaConversa, CamadaArquivo, hashTexto };
