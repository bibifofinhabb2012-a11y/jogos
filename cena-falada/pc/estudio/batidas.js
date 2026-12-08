// Batidas da música, sem internet (o mesmo cálculo do Batidas.java): força em janelas de 1024 amostras,
// ataques, andamento pela repetição dos ataques e a grade de batidas encaixada onde mais coincide.
// {bpm, periodo, batidas:[ms], duracao, animado (ms do trecho mais forte), forca:[0..1 a cada segundo]}
const { spawn } = require('child_process');
const M = require('./midia');

const TAXA = 44100, JANELA = 1024, PASSO = 512;

function decodificar(ffmpeg, arq, aviso) {
  return new Promise((ok, nao) => {
    const p = spawn(ffmpeg, ['-hide_banner', '-nostdin', '-v', 'error', '-i', M.caminho(arq), '-t', '480', '-vn', '-ac', '1', '-ar', String(TAXA), '-f', 'f32le', '-'], { windowsHide: true });
    const forca = [];
    const mono = new Float32Array(JANELA);
    let cheio = 0, resto = Buffer.alloc(0), erro = '', lidas = 0, ultimo = Date.now();
    p.stdout.on('data', d => {
      const b = resto.length ? Buffer.concat([resto, d]) : d;
      const n = Math.floor(b.length / 4);
      for (let i = 0; i < n; i++) {
        mono[cheio++] = b.readFloatLE(i * 4);
        if (cheio === JANELA) {
          let e = 0;
          for (let k = 0; k < JANELA; k++) e += mono[k] * mono[k];
          forca.push(Math.sqrt(e / JANELA));
          mono.copyWithin(0, PASSO);
          cheio = JANELA - PASSO;
        }
      }
      lidas += n;
      resto = b.slice(n * 4);
      if (aviso && Date.now() - ultimo > 2500) { ultimo = Date.now(); aviso('Ouvindo a música: ' + Math.round(lidas / TAXA) + ' segundos.'); }
    });
    p.stderr.on('data', d => { erro += d; });
    p.on('error', nao);
    p.on('close', c => (c === 0 || forca.length > 40) ? ok({ forca, amostras: lidas }) : nao(new Error(erro.trim().split('\n').pop() || 'o arquivo não tem som')));
  });
}

const auto = (x, L) => { if (L <= 0) return 0; let ac = 0; for (let i = L; i < x.length; i++) ac += x[i] * x[i - L]; return ac; };

async function analisar(ffmpeg, arq, aviso) {
  const { forca, amostras } = await decodificar(ffmpeg, arq, aviso);
  const n = forca.length;
  if (n < 40) throw new Error('a música é curta demais');
  const quadroMs = 1000 * PASSO / TAXA;
  let durMs = M.duracao(arq) || Math.round(amostras / TAXA * 1000);
  const ataque = new Float32Array(n);
  for (let i = 1; i < n; i++) ataque[i] = Math.max(0, Math.log1p(100 * forca[i]) - Math.log1p(100 * forca[i - 1]));
  const liso = new Float32Array(n);
  const meia = Math.round(150 / quadroMs);
  let soma = 0;
  for (let i = 0; i < n; i++) {
    soma += ataque[i];
    if (i - 2 * meia - 1 >= 0) soma -= ataque[i - 2 * meia - 1];
    const c = i - meia;
    if (c >= 0) liso[c] = Math.max(0, ataque[c] - soma / (2 * meia + 1));
  }
  const minLag = Math.floor(60000 / 180 / quadroMs), maxLag = Math.ceil(60000 / 70 / quadroMs);
  let melhor = -1, lag = Math.round(500 / quadroMs);
  for (let L = minLag; L <= maxLag; L++) {
    const ac = auto(liso, L);
    const bpm = 60000 / (L * quadroMs);
    const peso = Math.exp(-0.5 * Math.pow(Math.log(bpm / 115) / Math.log(2) / 0.9, 2));
    if (ac * peso > melhor) { melhor = ac * peso; lag = L; }
  }
  {
    const h = Math.round(lag / 2);
    const bpmAgora = 60000 / (lag * quadroMs), bpmDobro = 60000 / (h * quadroMs);
    if (h - 1 >= minLag && bpmAgora < 95 && bpmDobro <= 165) {
      let melhorH = h, acH = auto(liso, h);
      for (const d of [-1, 1]) if (auto(liso, h + d) > acH) { acH = auto(liso, h + d); melhorH = h + d; }
      if (acH >= 0.5 * auto(liso, lag)) lag = melhorH;
    }
  }
  let periodo = lag;
  { const a = auto(liso, lag - 1), b = auto(liso, lag), c = auto(liso, lag + 1), den = a - 2 * b + c; if (den < 0) periodo = lag + 0.5 * (a - c) / den; }
  const periodoMs = periodo * quadroMs;
  let melhorFase = 0, somaFase = -1;
  for (let f = 0; f < lag; f++) {
    let s = 0;
    for (let t = f; t < n; t += periodo) s += liso[Math.floor(t)];
    if (s > somaFase) { somaFase = s; melhorFase = f; }
  }
  const batidas = [];
  const folga = Math.max(1, Math.round(periodo * 0.12));
  let t = melhorFase;
  while (t < n) {
    const c = Math.round(t);
    let alvo = c, m = -1;
    for (let k = Math.max(0, c - folga); k <= Math.min(n - 1, c + folga); k++) if (liso[k] > m) { m = liso[k]; alvo = k; }
    batidas.push(Math.round(alvo * quadroMs));
    t = alvo + periodo;
  }
  const porSeg = Math.max(1, Math.round(1000 / quadroMs));
  const nSeg = Math.ceil(n / porSeg);
  const seg = new Float32Array(nSeg);
  let maxSeg = 1e-6;
  for (let s = 0; s < nSeg; s++) {
    let acc = 0, k = 0;
    for (let i = s * porSeg; i < Math.min(n, (s + 1) * porSeg); i++) { acc += forca[i]; k++; }
    seg[s] = k ? acc / k : 0;
    maxSeg = Math.max(maxSeg, seg[s]);
  }
  const forcaSeg = Array.from(seg, v => Math.round(100 * v / maxSeg) / 100);
  let melhorIni = 0, melhorSoma = -1;
  const jan = Math.min(20, nSeg);
  for (let s = 0; s + jan <= nSeg; s++) {
    let acc = 0;
    for (let k = s; k < s + jan; k++) acc += seg[k];
    if (acc > melhorSoma * 1.02) { melhorSoma = acc; melhorIni = s; }
  }
  let animado = melhorIni * 1000;
  for (const b of batidas) if (b >= animado) { animado = b; break; }
  if (!durMs) durMs = Math.round(n * quadroMs);
  return { bpm: Math.round(600000 / periodoMs) / 10, periodo: Math.round(periodoMs), batidas, duracao: durMs, animado, forca: forcaSeg };
}

module.exports = { analisar };
