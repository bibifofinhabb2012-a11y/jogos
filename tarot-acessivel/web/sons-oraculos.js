// Ânima 1.38: som de cada oráculo (Fase 13 do PLANO.md): entrada, ação, resultado e som de ambiente.
// Carregado depois de consulentes.js (usa $, A, CFG, salvarCfg, falar, ir, ctxAudio, ruido, limitador, volumeDe, tocarSino,
// perfilId, bufferDeUrl, perguntar, PREPARAR, telaAtual).
//
// Tudo é feito na hora pelo app (sem arquivo), então não pesa no APK. Cada oráculo pode ter: sem som, o som padrão ou
// "meu som" (arquivo escolhido ou gravado, guardado na pasta do perfil como som-<oráculo>). O ambiente é um som contínuo
// e baixo, que toca enquanto a tela do oráculo está aberta, entra e sai com fade e some em segundo plano e em chamada.
// Configuração por perfil em CFG.sons = { ligado, volEfeitos, volAmbiente, entrada, orac: { id: { efeito, ambiente } } }.
'use strict';

// ---------------------------------------------------------------- catálogo
// efeitos: receitas de som. `padrao: true` = o oráculo já tinha som próprio (o app deixa como era no "padrão").
const SOM_ORACULOS = [
  { id: 'cartas', nome: 'Cartas, runas e baralhos', telas: ['escolha', 'embaralhar', 'mesa'], temEfeito: false },
  { id: 'iching', principal: 'acao', nome: 'I Ching', telas: ['iching'], receitas: { entrada: 'tigelaSuave', acao: 'moedas', resultado: 'tigela' } },
  { id: 'oraculos', principal: 'acao', nome: 'Oráculos rápidos', telas: ['oraculos'], padrao: true, receitas: { entrada: 'sinoSuave', acao: 'sacudir', resultado: 'nota' } },
  { id: 'mais', principal: 'acao', nome: 'Mais oráculos', telas: ['mais'], receitas: { entrada: 'sinoSuave', acao: 'sacudir', resultado: 'nota' } },
  { id: 'calculos', principal: 'resultado', nome: 'Cálculos, dados e numerologia', telas: ['calculos'], receitas: { entrada: 'marimbaSuave', acao: 'marimba', resultado: 'marimba' } },
  { id: 'cabala', principal: 'resultado', nome: 'Cabala', telas: ['cabala'], receitas: { entrada: 'tigelaSuave', acao: 'nota', resultado: 'sephirot' } },
  { id: 'mapa', principal: 'resultado', nome: 'Mapa astral', telas: ['mapa'], receitas: { entrada: 'sinoSuave', acao: 'nota', resultado: 'astral' } },
  { id: 'sinastria', principal: 'resultado', nome: 'Sinastria', telas: ['sinastria'], receitas: { entrada: 'sinoSuave', acao: 'nota', resultado: 'sinastria' } },
  { id: 'consulta', principal: 'resultado', nome: 'Consulta (abrir, guardar e encerrar)', telas: ['consulta', 'consulta-item', 'consulta-nova'], receitas: { entrada: 'sinoSuave', acao: 'toque', resultado: 'tigela' } }
];
// receitas de mais oráculos, pelo id do oráculo aberto em Mais oráculos
const SOM_MAIS = { astragalo: 'ossos', varetas: 'varetas', litomancia: 'pedras', livro: 'paginas', omikuji: 'sacudir', chakras: 'chakra' };

const SOM_AMBIENTES = [
  ['nenhum', 'Sem ambiente'], ['tigelas', 'Tigelas: drone grave e sinos distantes'], ['chuva', 'Chuva'], ['vento', 'Vento'],
  ['lareira', 'Lareira'], ['floresta', 'Floresta à noite, com grilos'], ['oceano', 'Ondas do mar'], ['sinos', 'Sinos distantes']
];
const somCfg = () => {
  if (!CFG.sons) CFG.sons = {};
  const s = CFG.sons;
  if (s.ligado === undefined) s.ligado = true;
  if (s.volEfeitos === undefined) s.volEfeitos = 80;
  if (s.volAmbiente === undefined) s.volAmbiente = 15;
  if (s.entrada === undefined) s.entrada = false;
  if (!s.orac) s.orac = {};
  return s;
};
const somDoOraculo = (id) => { const s = somCfg(); if (!s.orac[id]) s.orac[id] = { efeito: 'padrao', ambiente: 'nenhum' }; return s.orac[id]; };
const somOracDe = (id) => SOM_ORACULOS.find((o) => o.id === id);
const somDaTela = (tela) => { const o = SOM_ORACULOS.find((x) => x.telas.includes(tela)); return o ? o.id : null; };

// ---------------------------------------------------------------- saída
let somSaidaNo = null, somAmbSaidaNo = null;
function somSaida(ac) {
  if (!somSaidaNo) { somSaidaNo = ac.createGain(); somSaidaNo.connect(limitador(ac)); }
  somSaidaNo.gain.value = 1.8 * volumeDe(somCfg().volEfeitos, 80);
  return somSaidaNo;
}
function somAmbSaida(ac) {
  if (!somAmbSaidaNo) { somAmbSaidaNo = ac.createGain(); somAmbSaidaNo.connect(limitador(ac)); }
  return somAmbSaidaNo;
}
const somAleat = (a, b) => a + Math.random() * (b - a);

// ---------------------------------------------------------------- receitas curtas (todas sintetizadas)
/** Um som de sino: seno com um parcial inarmônico, ataque rápido e queda. */
function somNota(ac, d, t, f, dur, v) {
  [[1, 1], [2.76, 0.35]].forEach(([r, k]) => {
    const o = ac.createOscillator(), g = ac.createGain();
    o.type = 'sine'; o.frequency.value = f * r;
    g.gain.setValueAtTime(0.0001, t); g.gain.exponentialRampToValueAtTime(v * k, t + 0.008); g.gain.exponentialRampToValueAtTime(0.0001, t + dur / r);
    o.connect(g); g.connect(d); o.start(t); o.stop(t + dur / r + 0.05);
  });
}
// Escala pentatônica chinesa em ré (ré, mi, fá sustenido, lá, si) por duas oitavas
const SOM_CHINESA = [293.66, 329.63, 369.99, 440, 493.88, 587.33, 659.25, 739.99, 880, 987.77];
/** Uma corda dedilhada (guzheng): modelo de Karplus-Strong, com o ataque que sobe um pouquinho de tom, como a mão que pressiona a corda. */
function somCorda(ac, d, t, f, v, pan, dobrar) {
  const sr = ac.sampleRate, dur = 2.4, n = Math.floor(sr * dur), tam = Math.max(2, Math.round(sr / f));
  const buf = ac.createBuffer(1, n, sr), x = buf.getChannelData(0), atraso = new Float32Array(tam);
  for (let i = 0; i < tam; i++) atraso[i] = (Math.random() * 2 - 1) * (i < tam * 0.3 ? 0.55 : 1);
  let p = 0, ant = 0;
  for (let i = 0; i < n; i++) {
    const a = atraso[p], b = atraso[(p + 1) % tam];
    const novo = (a + b) * 0.5 * 0.9965;
    x[i] = a; atraso[p] = novo; p = (p + 1) % tam; ant = a;
  }
  const o = ac.createBufferSource(); o.buffer = buf;
  if (dobrar) { o.playbackRate.setValueAtTime(0.985, t); o.playbackRate.exponentialRampToValueAtTime(1, t + 0.12); }
  const lp = ac.createBiquadFilter(); lp.type = 'lowpass'; lp.frequency.setValueAtTime(5200, t); lp.frequency.exponentialRampToValueAtTime(1800, t + 1.2);
  const g = ac.createGain(); g.gain.setValueAtTime(v * 1.9, t); g.gain.exponentialRampToValueAtTime(0.0001, t + dur - 0.05);
  o.connect(lp); lp.connect(g);
  if (ac.createStereoPanner && pan) { const pp = ac.createStereoPanner(); pp.pan.value = pan; g.connect(pp); pp.connect(d); } else g.connect(d);
  o.start(t); o.stop(t + dur);
}
/** Uma moeda de bronze batendo na mesa: batida seca, "toc" grave do corpo e o tilintar do metal, que é de parciais fora de harmonia
 *  (como em uma placa), com os agudos sumindo mais depressa. Bronze é mais quente e morre mais rápido que prata. */
function somMoedaBronze(ac, d, t, f, v, pan, curto) {
  const fim = ac.createGain(); fim.gain.value = 1;
  if (ac.createStereoPanner && pan) { const p = ac.createStereoPanner(); p.pan.value = pan; fim.connect(p); p.connect(d); } else fim.connect(d);
  const k = curto || 1;
  [[1, 1, 0.33], [2.32, 0.55, 0.2], [4.25, 0.3, 0.12], [6.63, 0.14, 0.07], [9.4, 0.06, 0.04]].forEach(([r, a, dur]) => {
    const o = ac.createOscillator(), g = ac.createGain();
    o.type = 'sine'; o.frequency.value = f * r * (1 + (Math.random() - 0.5) * 0.004);
    g.gain.setValueAtTime(0.0001, t); g.gain.exponentialRampToValueAtTime(v * a, t + 0.0015); g.gain.exponentialRampToValueAtTime(0.0001, t + dur * k);
    o.connect(g); g.connect(fim); o.start(t); o.stop(t + dur * k + 0.03);
  });
  // o "toc" do corpo da moeda na mesa
  const b = ac.createOscillator(), bg = ac.createGain();
  b.type = 'sine'; b.frequency.setValueAtTime(520, t); b.frequency.exponentialRampToValueAtTime(380, t + 0.03);
  bg.gain.setValueAtTime(0.0001, t); bg.gain.exponentialRampToValueAtTime(v * 0.9, t + 0.002); bg.gain.exponentialRampToValueAtTime(0.0001, t + 0.04 * k);
  b.connect(bg); bg.connect(fim); b.start(t); b.stop(t + 0.06);
  // a batida seca
  somEstalo(ac, fim, t, 3800, 1.4, 0.008, v * 0.7, 0);
}
/** Marimba: seno com o quarto harmônico, queda curta. */
function somMarimba(ac, d, t, f, v) {
  [[1, 1, 0.5], [4, 0.25, 0.12]].forEach(([r, k, dur]) => {
    const o = ac.createOscillator(), g = ac.createGain();
    o.type = 'sine'; o.frequency.value = f * r;
    g.gain.setValueAtTime(0.0001, t); g.gain.exponentialRampToValueAtTime(v * k, t + 0.004); g.gain.exponentialRampToValueAtTime(0.0001, t + dur);
    o.connect(g); g.connect(d); o.start(t); o.stop(t + dur + 0.03);
  });
}
/** Um estalo de ruído filtrado: madeira, osso, bambu, pedra. */
function somEstalo(ac, d, t, freq, q, dur, v, pan) {
  const f = ac.createBufferSource(); f.buffer = ruido(ac, dur + 0.02);
  const filtro = ac.createBiquadFilter(); filtro.type = 'bandpass'; filtro.frequency.value = freq; filtro.Q.value = q;
  const g = ac.createGain(); g.gain.setValueAtTime(0.0001, t); g.gain.linearRampToValueAtTime(v, t + 0.002); g.gain.exponentialRampToValueAtTime(0.0001, t + dur);
  f.connect(filtro); filtro.connect(g);
  if (ac.createStereoPanner && pan) { const p = ac.createStereoPanner(); p.pan.value = pan; g.connect(p); p.connect(d); } else g.connect(d);
  f.start(t); f.stop(t + dur + 0.02);
}
// notas: dez Sephirot em escala pentatônica de ré, sete planetas e sete chakras (do grave ao agudo)
const SOM_ESCALA_PENTA = [146.83, 164.81, 185, 220, 246.94, 293.66, 329.63, 370, 440, 493.88];
const SOM_PLANETAS = { sol: 392, lua: 261.63, mercurio: 523.25, venus: 440, marte: 196, jupiter: 329.63, saturno: 130.81 };
const SOM_CHAKRAS = [194.18, 210.42, 126.22, 136.1, 141.27, 221.23, 172.06].map((f) => f * 1.5); // Cousto/escala tradicional, uma oitava acima do grave

const SOM_RECEITAS = {
  tigela: (ac, d, o) => { tocarSino(ac, 'tigela-eletronica', 0.35, d); return 1.6; },
  tigelaSuave: (ac, d) => { tocarSino(ac, 'tigela-eletronica', 0.15, d); return 1; },
  sino: (ac, d) => { tocarSino(ac, 'sino-eletronico', 0.35, d); return 1; },
  sinoSuave: (ac, d) => { tocarSino(ac, 'sino-eletronico', 0.15, d); return 1; },
  toque: (ac, d) => { const t = ac.currentTime; somNota(ac, d, t, 880, 0.35, 0.2); return 0.4; },
  nota: (ac, d, o) => { const t = ac.currentTime, i = o && o.notas && o.notas.length ? o.notas[0] : 4; somNota(ac, d, t, SOM_ESCALA_PENTA[i % 10] * 2, 1.1, 0.25); return 1.2; },
  moedasBronze: (ac, d) => {
    const t0 = ac.currentTime;
    [[0, -0.35, 1], [0.085, 0.3, 0.85], [0.17, 0, 0.95]].forEach(([atraso, pan, v]) => {
      const t = t0 + atraso + Math.random() * 0.015, f = somAleat(1250, 1750);
      somMoedaBronze(ac, d, t, f, 0.28 * v, pan);
      somMoedaBronze(ac, d, t + 0.075 + Math.random() * 0.02, f * somAleat(0.97, 1.03), 0.14 * v, pan);
      somMoedaBronze(ac, d, t + 0.135 + Math.random() * 0.02, f * somAleat(0.96, 1.04), 0.06 * v, pan);
    });
    return 0.9;
  },
  // as três moedas viram três cordas de um guzheng (escala pentatônica chinesa), dedilhadas uma depois da outra
  moedas: (ac, d) => {
    const t0 = ac.currentTime, base = somAleat(0, 1) < 0.5 ? 0 : 1;
    const grau = [0, 1, 2, 3, 4, 5, 6, 7, 8, 9].map((k) => SOM_CHINESA[(k + base * 2) % 10]);
    const n = [grau[Math.floor(Math.random() * 10)], grau[Math.floor(Math.random() * 10)], grau[Math.floor(Math.random() * 10)]].sort((a, b) => a - b);
    n.forEach((f, k) => somCorda(ac, d, t0 + k * 0.075, f, 0.3 - k * 0.04, [-0.3, 0, 0.3][k], k === 2));
    return 1.8;
  },
  dados: (ac, d) => {
    const t0 = ac.currentTime; let t = t0, gap = 0.045;
    for (let i = 0; i < 9; i++) { somEstalo(ac, d, t, somAleat(900, 2200), 2.2, 0.03, 0.5 * Math.pow(0.88, i), somAleat(-0.5, 0.5)); t += gap; gap *= 1.28; }
    return t - t0 + 0.2;
  },
  ossos: (ac, d) => {
    const t0 = ac.currentTime; let t = t0;
    for (let i = 0; i < 5; i++) { somEstalo(ac, d, t, somAleat(500, 900), 3, 0.05, 0.5, somAleat(-0.4, 0.4)); somNota(ac, d, t, somAleat(300, 420), 0.1, 0.1); t += somAleat(0.05, 0.16); }
    return t - t0 + 0.2;
  },
  varetas: (ac, d) => {
    const t0 = ac.currentTime; let t = t0;
    for (let i = 0; i < 14; i++) { somEstalo(ac, d, t, somAleat(1800, 2800), 7, 0.035, 0.35, somAleat(-0.6, 0.6)); t += somAleat(0.025, 0.07); }
    somEstalo(ac, d, t + 0.1, 2300, 8, 0.05, 0.5, 0);
    return t - t0 + 0.3;
  },
  pedras: (ac, d) => {
    const t0 = ac.currentTime; let t = t0;
    for (let i = 0; i < 4; i++) { somEstalo(ac, d, t, somAleat(250, 450), 1.2, 0.08, 0.7, somAleat(-0.5, 0.5)); somNota(ac, d, t + 0.02, somAleat(1800, 3000), 0.3, 0.07); t += somAleat(0.08, 0.2); }
    return t - t0 + 0.3;
  },
  paginas: (ac, d) => {
    const t = ac.currentTime, f = ac.createBufferSource(); f.buffer = ruido(ac, 0.5);
    const filtro = ac.createBiquadFilter(); filtro.type = 'highpass'; filtro.frequency.setValueAtTime(1500, t); filtro.frequency.linearRampToValueAtTime(5500, t + 0.35);
    const g = ac.createGain(); g.gain.setValueAtTime(0.0001, t); g.gain.linearRampToValueAtTime(0.28, t + 0.12); g.gain.exponentialRampToValueAtTime(0.0001, t + 0.42);
    f.connect(filtro); filtro.connect(g); g.connect(d); f.start(t); f.stop(t + 0.5);
    somEstalo(ac, d, t + 0.42, 300, 1, 0.06, 0.5, 0);
    return 0.6;
  },
  sacudir: (ac, d) => {
    const t0 = ac.currentTime; let t = t0;
    for (let i = 0; i < 16; i++) { somEstalo(ac, d, t, somAleat(2500, 4200), 3, 0.02, 0.28, somAleat(-0.7, 0.7)); t += somAleat(0.03, 0.06); }
    return t - t0 + 0.2;
  },
  marimba: (ac, d, o) => {
    const t0 = ac.currentTime, ns = o && o.notas && o.notas.length ? o.notas : [3];
    ns.slice(0, 6).forEach((n, k) => somMarimba(ac, d, t0 + k * 0.16, SOM_ESCALA_PENTA[n % 10] * 2, 0.4));
    return 0.2 + ns.slice(0, 6).length * 0.16;
  },
  marimbaSuave: (ac, d) => { somMarimba(ac, d, ac.currentTime, 440, 0.18); return 0.4; },
  chakra: (ac, d, o) => {
    const i = o && o.notas && o.notas.length ? o.notas[0] : 0;
    tocarSino(ac, 'tigela-eletronica', 0.3, d); // mesma tigela; o tom do chakra entra por cima
    somNota(ac, d, ac.currentTime, SOM_CHAKRAS[i % 7], 1.8, 0.3);
    return 1.8;
  },
  sephirot: (ac, d, o) => {
    const t0 = ac.currentTime, ns = o && o.notas && o.notas.length ? o.notas : [4];
    if (ns.length >= 10) { ns.slice(0, 10).forEach((n, k) => somNota(ac, d, t0 + k * 0.11, SOM_ESCALA_PENTA[n % 10], 0.9, 0.2)); return 1.9; }
    ns.slice(0, 3).forEach((n, k) => somNota(ac, d, t0 + k * 0.15, SOM_ESCALA_PENTA[n % 10], 1.4, 0.25));
    return 1.6;
  },
  astral: (ac, d, o) => {
    // Sol, Lua e Ascendente do mapa viram três notas (signo escolhe a nota da escala)
    const t0 = ac.currentTime, ns = o && o.notas && o.notas.length ? o.notas : [0, 4, 8];
    ns.slice(0, 3).forEach((n, k) => somNota(ac, d, t0 + k * 0.2, SOM_ESCALA_PENTA[n % 10] * 2, 1.6, 0.22));
    return 1.8;
  },
  sinastria: (ac, d, o) => {
    // duas notas: razão de quinta (fluxo) ou de segunda menor (tensão), conforme a maioria dos contatos
    const t = ac.currentTime, tenso = o && o.tensao, f = 220;
    somNota(ac, d, t, f, 1.6, 0.25);
    somNota(ac, d, t + 0.35, f * (tenso ? 16 / 15 : 3 / 2), 1.6, 0.25);
    return 2;
  }
};

// ---------------------------------------------------------------- tocar
// Sons gravados opcionais (pasta sons/oraculos). Só entram os que existirem; os outros ficam com o som feito pelo app.
const SOM_GRAVADOS = ['moedas', 'dados', 'ossos', 'varetas', 'pedras'];
const SOM_TEM = {};
// Variações: nome.mp3, nome-2.mp3, nome-3.mp3. Cada jogada sorteia uma das que existirem.
SOM_GRAVADOS.forEach((n) => {
  ['', '-2', '-3', '-4'].forEach((v) => {
    const url = 'sons/oraculos/' + n + v + '.mp3';
    fetch(url).then((r) => { if (r.ok) (SOM_TEM[n] = SOM_TEM[n] || []).push(url); }).catch(() => {});
  });
});
const somBufferMeu = {};
async function somTocarArquivo(url, vol) {
  const ac = ctxAudio(); if (!ac) return false;
  try {
    const buf = somBufferMeu[url] || (somBufferMeu[url] = await bufferDeUrl(url));
    const dur = Math.min(buf.duration, 10);
    const f = ac.createBufferSource(), g = ac.createGain(), t = ac.currentTime;
    f.buffer = buf; g.gain.setValueAtTime(vol == null ? 0.9 : vol, t);
    if (buf.duration > 10) { g.gain.setValueAtTime(vol == null ? 0.9 : vol, t + 8.5); g.gain.linearRampToValueAtTime(0, t + 10); }
    f.connect(g); g.connect(somSaida(ac)); f.start(t); f.stop(t + dur);
    return true;
  } catch (e) { return false; }
}
/** Toca um momento ('entrada', 'acao' ou 'resultado') do oráculo. Devolve true se o som foi tratado aqui (inclusive "sem som");
 *  false = o oráculo toca o som que já tinha. `o.notas` = lista de notas, `o.receita` = receita escolhida de fora. */
function somOraculo(id, momento, o) {
  o = o || {};
  const s = somCfg(), def = somOracDe(id);
  if (!def) return false;
  const c = somDoOraculo(id), ouvir = momento === 'ouvir';
  if (momento === 'entrada' && !s.entrada) return true;
  if (!ouvir && (!s.ligado || !CFG.som || c.efeito === 'nenhum')) return true;
  if (c.efeito === 'meu') {
    const m = CFG.sonsMeus && CFG.sonsMeus[id];
    if (m && m.url) { if (ouvir || momento === def.principal) somTocarArquivo(m.url, 0.9); return true; }
  }
  // som gravado de verdade em sons/oraculos/<receita>.mp3, se existir; senão, o sintetizado
  const nomeGravado = o.receita || (def.receitas && def.receitas[ouvir ? def.principal : momento]);
  if (SOM_TEM[nomeGravado] && SOM_TEM[nomeGravado].length && c.efeito !== 'nenhum') { const l = SOM_TEM[nomeGravado]; somTocarArquivo(l[Math.floor(Math.random() * l.length)], 0.9); return true; }
  // "padrão" nos oráculos que já tinham som: o som de antes continua (moedas do I Ching, tons do sim e não)
  if (c.efeito === 'padrao' && def.padrao && momento === def.principal) return false;
  const nome = o.receita || (def.receitas && def.receitas[ouvir ? def.principal : momento]);
  const rec = SOM_RECEITAS[nome];
  if (!rec) return true;
  const ac = ctxAudio(); if (!ac) return true;
  try { rec(ac, somSaida(ac), o); } catch (e) { /* som não é essencial */ }
  return true;
}
window.somOraculo = somOraculo;

// ---------------------------------------------------------------- som de ambiente
const somAmb = { tipo: null, nos: [], timers: [], mestre: null, pausado: false, oraculo: null, arquivo: null };
function somAmbLimpar() {
  somAmb.timers.forEach(clearTimeout); somAmb.timers = [];
  somAmb.nos.forEach((n) => { try { if (n.stop) n.stop(); n.disconnect(); } catch (e) { /* já parou */ } });
  somAmb.nos = []; somAmb.mestre = null;
}
function somRuidoLoop(ac, tipo) {
  const dur = 6, b = ac.createBuffer(2, Math.ceil(ac.sampleRate * dur), ac.sampleRate);
  for (let c = 0; c < 2; c++) {
    const d = b.getChannelData(c); let ult = 0;
    for (let i = 0; i < d.length; i++) {
      const w = Math.random() * 2 - 1;
      if (tipo === 'marrom') { ult = (ult + 0.02 * w) / 1.02; d[i] = ult * 3.5; } else d[i] = w;
    }
    // emenda suave: o fim volta para o começo sem estalo
    const n = Math.floor(ac.sampleRate * 0.4);
    for (let i = 0; i < n; i++) { const k = i / n; d[d.length - n + i] = d[d.length - n + i] * (1 - k) + d[i] * k; }
  }
  const f = ac.createBufferSource(); f.buffer = b; f.loop = true; f.loopStart = 0; f.loopEnd = dur - 0.4;
  return f;
}
function somLfo(ac, freq, prof, alvo) {
  const o = ac.createOscillator(), g = ac.createGain();
  o.frequency.value = freq; g.gain.value = prof; o.connect(g); g.connect(alvo); o.start(); somAmb.nos.push(o, g);
  return o;
}
const SOM_AMBIENTES_FEITOS = {
  tigelas: (ac, m) => {
    [[110, -0.4], [110.6, 0.4], [165, -0.3], [220.4, 0.3]].forEach(([f, pan], i) => {
      const o = ac.createOscillator(), g = ac.createGain(), p = ac.createStereoPanner ? ac.createStereoPanner() : null;
      o.type = 'sine'; o.frequency.value = f; g.gain.value = i < 2 ? 0.22 : 0.08;
      somLfo(ac, 0.05 + i * 0.03, 0.04, g.gain);
      o.connect(g); if (p) { p.pan.value = pan; g.connect(p); p.connect(m); } else g.connect(m);
      o.start(); somAmb.nos.push(o, g);
    });
    const sino = () => { if (somAmb.tipo !== 'tigelas') return; if (!somAmb.pausado) tocarSino(ac, 'tigela-eletronica', 0.12, m); somAmb.timers.push(setTimeout(sino, somAleat(9000, 16000))); };
    somAmb.timers.push(setTimeout(sino, 4000));
  },
  chuva: (ac, m) => {
    const f = somRuidoLoop(ac, 'branco'), alto = ac.createBiquadFilter(), baixo = ac.createBiquadFilter(), g = ac.createGain();
    alto.type = 'highpass'; alto.frequency.value = 900; baixo.type = 'lowpass'; baixo.frequency.value = 7000; g.gain.value = 0.5;
    f.connect(alto); alto.connect(baixo); baixo.connect(g); g.connect(m); f.start(); somAmb.nos.push(f, alto, baixo, g);
  },
  vento: (ac, m) => {
    const f = somRuidoLoop(ac, 'marrom'), lp = ac.createBiquadFilter(), g = ac.createGain();
    lp.type = 'lowpass'; lp.frequency.value = 500; lp.Q.value = 1.5; g.gain.value = 0.6;
    somLfo(ac, 0.08, 280, lp.frequency); somLfo(ac, 0.11, 0.2, g.gain);
    f.connect(lp); lp.connect(g); g.connect(m); f.start(); somAmb.nos.push(f, lp, g);
  },
  oceano: (ac, m) => {
    const f = somRuidoLoop(ac, 'marrom'), lp = ac.createBiquadFilter(), g = ac.createGain();
    lp.type = 'lowpass'; lp.frequency.value = 700; g.gain.value = 0.45;
    somLfo(ac, 0.1, 350, lp.frequency); somLfo(ac, 0.1, 0.3, g.gain);
    f.connect(lp); lp.connect(g); g.connect(m); f.start(); somAmb.nos.push(f, lp, g);
  },
  lareira: (ac, m) => {
    const f = somRuidoLoop(ac, 'marrom'), lp = ac.createBiquadFilter(), g = ac.createGain();
    lp.type = 'lowpass'; lp.frequency.value = 350; g.gain.value = 0.4;
    f.connect(lp); lp.connect(g); g.connect(m); f.start(); somAmb.nos.push(f, lp, g);
    const estala = () => {
      if (somAmb.tipo !== 'lareira') return;
      if (!somAmb.pausado) { const n = 1 + Math.floor(Math.random() * 3); for (let i = 0; i < n; i++) somEstalo(ac, m, ac.currentTime + i * 0.04, somAleat(1500, 4000), 2, 0.02, somAleat(0.15, 0.5), somAleat(-0.6, 0.6)); }
      somAmb.timers.push(setTimeout(estala, somAleat(150, 1400)));
    };
    estala();
  },
  floresta: (ac, m) => {
    SOM_AMBIENTES_FEITOS.vento(ac, m);
    const grilo = () => {
      if (somAmb.tipo !== 'floresta') return;
      if (!somAmb.pausado) {
        const t = ac.currentTime, f = somAleat(4200, 5200), n = 3 + Math.floor(Math.random() * 4), pan = somAleat(-0.8, 0.8);
        for (let i = 0; i < n; i++) {
          const o = ac.createOscillator(), g = ac.createGain(), p = ac.createStereoPanner ? ac.createStereoPanner() : null, ti = t + i * 0.09;
          o.type = 'sine'; o.frequency.value = f; g.gain.setValueAtTime(0.0001, ti); g.gain.linearRampToValueAtTime(0.1, ti + 0.02); g.gain.exponentialRampToValueAtTime(0.0001, ti + 0.07);
          o.connect(g); if (p) { p.pan.value = pan; g.connect(p); p.connect(m); } else g.connect(m); o.start(ti); o.stop(ti + 0.09);
        }
      }
      somAmb.timers.push(setTimeout(grilo, somAleat(600, 2600)));
    };
    grilo();
  },
  sinos: (ac, m) => {
    const sino = () => {
      if (somAmb.tipo !== 'sinos') return;
      if (!somAmb.pausado) { const lp = ac.createBiquadFilter(); lp.type = 'lowpass'; lp.frequency.value = 2200; lp.connect(m); somAmb.nos.push(lp); somNota(ac, lp, ac.currentTime, SOM_ESCALA_PENTA[Math.floor(Math.random() * 10)] * 2, 3.5, 0.18); }
      somAmb.timers.push(setTimeout(sino, somAleat(3500, 9000)));
    };
    sino();
  }
};

function somAmbParar(fade) {
  const m = somAmb.mestre, ac = m && m.context;
  somAmb.tipo = null; somAmb.oraculo = null;
  if (!m) { somAmbLimpar(); window.ambienteTocando = false; return; }
  const resto = { timers: somAmb.timers, nos: somAmb.nos };
  somAmb.timers = []; somAmb.nos = []; somAmb.mestre = null;
  resto.timers.forEach(clearTimeout);
  const t = ac.currentTime, f = fade == null ? 1.5 : fade;
  try { m.gain.cancelScheduledValues(t); m.gain.setValueAtTime(m.gain.value, t); m.gain.linearRampToValueAtTime(0.0001, t + f); } catch (e) { /* ok */ }
  setTimeout(() => { resto.nos.forEach((n) => { try { if (n.stop) n.stop(); n.disconnect(); } catch (e) { /* ok */ } }); try { m.disconnect(); } catch (e) { /* ok */ } }, f * 1000 + 100);
  window.ambienteTocando = false;
}
async function somAmbIniciar(oraculo, tipo, url) {
  const ac = ctxAudio(); if (!ac) return;
  somAmbParar(0.6);
  somAmb.tipo = tipo; somAmb.oraculo = oraculo; somAmb.pausado = false;
  const m = ac.createGain(); m.gain.value = 0.0001; m.connect(somAmbSaida(ac));
  somAmb.mestre = m;
  const alvo = Math.max(0.01, volumeDe(somCfg().volAmbiente, 15) * 0.8);
  somAmbSaida(ac).gain.value = 1;
  try {
    if (tipo === 'meu') {
      const buf = await bufferDeUrl(url);
      if (somAmb.mestre !== m) return;
      const f = ac.createBufferSource(); f.buffer = buf; f.loop = true; f.connect(m); f.start(); somAmb.nos.push(f);
    } else if (SOM_AMBIENTES_FEITOS[tipo]) SOM_AMBIENTES_FEITOS[tipo](ac, m);
    else { somAmb.mestre = null; return; }
  } catch (e) { somAmb.mestre = null; somAmb.tipo = null; return; }
  const t = ac.currentTime;
  m.gain.setValueAtTime(0.0001, t); m.gain.linearRampToValueAtTime(alvo, t + 2);
  window.ambienteTocando = true;
  if (window.agendarSonoDoAudio) window.agendarSonoDoAudio();
}
/** O que o oráculo da tela quer de ambiente agora: { tipo, url } ou null. */
function somAmbQuer(oraculo) {
  const s = somCfg();
  if (!oraculo || !s.ligado || !CFG.som) return null;
  const c = somDoOraculo(oraculo);
  if (!c.ambiente || c.ambiente === 'nenhum') return null;
  if (c.ambiente === 'meu') { const m = CFG.sonsMeus && CFG.sonsMeus['amb-' + oraculo]; return m && m.url ? { tipo: 'meu', url: m.url } : null; }
  return { tipo: c.ambiente };
}
let somAmbUltimaTela = '';
function somAmbAtualizar(tela) {
  somAmbUltimaTela = tela;
  const oraculo = somDaTela(tela), quer = somAmbQuer(oraculo);
  atualizarBarraAmbiente(tela, !!quer);
  if (document.hidden) { somAmbParar(0.3); return; }
  if (!quer) { if (somAmb.tipo) somAmbParar(1.5); return; }
  // o mesmo ambiente continua tocando entre as telas do mesmo oráculo (cartas: escolha, embaralhar, mesa)
  if (somAmb.tipo === quer.tipo && somAmb.oraculo === oraculo && !somAmb.pausado) return;
  if (somAmb.tipo === quer.tipo && somAmb.oraculo !== oraculo && quer.tipo !== 'meu' && !somAmb.pausado) { somAmb.oraculo = oraculo; return; }
  somAmbIniciar(oraculo, quer.tipo, quer.url);
}
function somAmbPausar() {
  const ac = somAmb.mestre && somAmb.mestre.context;
  if (somAmb.pausado) {
    somAmb.pausado = false;
    if (ac && somAmb.mestre) { const t = ac.currentTime; somAmb.mestre.gain.cancelScheduledValues(t); somAmb.mestre.gain.setValueAtTime(somAmb.mestre.gain.value, t); somAmb.mestre.gain.linearRampToValueAtTime(Math.max(0.01, volumeDe(somCfg().volAmbiente, 15) * 0.8), t + 1); window.ambienteTocando = true; }
    falar('Ambiente de volta.');
  } else {
    somAmb.pausado = true;
    if (ac && somAmb.mestre) { const t = ac.currentTime; somAmb.mestre.gain.cancelScheduledValues(t); somAmb.mestre.gain.setValueAtTime(somAmb.mestre.gain.value, t); somAmb.mestre.gain.linearRampToValueAtTime(0.0001, t + 0.6); }
    falar('Ambiente pausado.');
  }
  document.querySelectorAll('.barra-som button').forEach((b) => { b.textContent = somAmb.pausado ? 'Retomar o som de ambiente' : 'Pausar o som de ambiente'; });
}
document.addEventListener('visibilitychange', () => { if (document.hidden) somAmbParar(0.3); else somAmbAtualizar(somAmbUltimaTela || telaAtual); });

// botão de pausa no começo de cada tela de oráculo (logo depois do título)
const SOM_TELAS_COM_BARRA = new Set();
SOM_ORACULOS.forEach((o) => o.telas.forEach((t) => SOM_TELAS_COM_BARRA.add(t)));
SOM_TELAS_COM_BARRA.delete('consulta'); SOM_TELAS_COM_BARRA.delete('consulta-item'); SOM_TELAS_COM_BARRA.delete('consulta-nova');
SOM_TELAS_COM_BARRA.forEach((t) => {
  const sec = $('tela-' + t);
  if (!sec) return;
  const h = sec.querySelector('h2'), div = document.createElement('div');
  div.className = 'barra-som'; div.hidden = true;
  const b = document.createElement('button'); b.textContent = 'Pausar o som de ambiente'; b.onclick = somAmbPausar;
  div.appendChild(b);
  if (h && h.nextSibling) h.parentNode.insertBefore(div, h.nextSibling); else sec.appendChild(div);
});
function atualizarBarraAmbiente(tela, tem) {
  document.querySelectorAll('.barra-som').forEach((b) => { b.hidden = !(tem && b.parentNode.id === 'tela-' + tela); });
  if (tem) document.querySelectorAll('.barra-som button').forEach((b) => { b.textContent = somAmb.pausado ? 'Retomar o som de ambiente' : 'Pausar o som de ambiente'; });
}

// entrada e ambiente quando a tela de um oráculo abre
const irAntesSons = ir;
ir = function (...args) {
  const r = irAntesSons.apply(this, args);
  const nome = args[0], oraculo = somDaTela(nome);
  if (oraculo && oraculo !== 'cartas' && oraculo !== 'consulta') somOraculo(oraculo, 'entrada');
  somAmbAtualizar(nome);
  return r;
};

// ---------------------------------------------------------------- ganchos nos oráculos
// I Ching: o som das moedas é o que já havia; "meu som" ou "sem som" valem. Na sexta linha, a tigela.
const icSomMoedasAntes = icSomMoedas;
icSomMoedas = function () { if (!somOraculo('iching', 'acao')) icSomMoedasAntes(); };
const icJogarAntes = icJogar;
icJogar = function (...a) {
  const antes = icLinhas.length;
  const r = icJogarAntes.apply(this, a);
  if (antes < 6 && icLinhas.length === 6) setTimeout(() => somOraculo('iching', 'resultado'), 900);
  return r;
};
// Oráculos rápidos: os tons de sim, não e talvez continuam, a menos que a pessoa troque
const orSomAntes = orSom;
orSom = function (tipo) { if (!somOraculo('oraculos', 'acao')) orSomAntes(tipo); };
// Cabala: uma nota por Sephirah (campo notas do resultado)
const cbMostrarAntes = cbMostrar;
cbMostrar = function (r) { cbMostrarAntes(r); if (r && !r.erro) somOraculo('cabala', 'resultado', { notas: r.notas || [4], receita: r.notas && r.notas.length >= 10 ? 'sephirot' : undefined }); };
// Cálculos: dados batem; os outros modos tocam marimba, uma nota por algarismo do número principal
const clCalcularAntes = clCalcular;
clCalcular = function (...a) {
  const antes = clUltimo, r = clCalcularAntes.apply(this, a);
  if (clUltimo && clUltimo !== antes) {
    const dados = clModo && clModo.id === 'dados', n = String(clUltimo.titulo).match(/\d+/);
    somOraculo('calculos', 'resultado', { receita: dados ? 'dados' : 'marimba', notas: !dados && n ? n[0].split('').slice(0, 4).map(Number) : [3] });
  }
  return r;
};
// Mapa astral: Sol, Lua e Ascendente viram três notas (o signo escolhe a nota)
const mptCalcularAntes = mptCalcular;
mptCalcular = function (...a) {
  const antes = mptUltimo, r = mptCalcularAntes.apply(this, a);
  if (mptUltimo && mptUltimo !== antes) {
    const m = mptUltimo.mapa, p = (id) => (m.planetas || []).find((x) => x.id === id);
    const nas = [p('sol'), p('lua'), m.asc].filter((x) => x && x.signo != null).map((x) => x.signo % 10);
    somOraculo('mapa', 'resultado', { notas: nas.length ? nas : undefined });
  }
  return r;
};
// Sinastria: duas notas que se aproximam; consonantes se predominar o fluxo, tensas se predominar a tensão
const sntCalcularAntes = sntCalcular;
sntCalcular = function (...a) {
  const antes = sntUltimo, r = sntCalcularAntes.apply(this, a);
  if (sntUltimo && sntUltimo !== antes) { const re = sntUltimo.s && sntUltimo.s.resumo; somOraculo('sinastria', 'resultado', { tensao: !!(re && re.tensao > re.fluxo) }); }
  return r;
};
// Mais oráculos: cada um com o seu som (ossos, varetas, pedras, páginas, sacudir, tigela do chakra), só ao fazer, não ao rever um guardado
const maisExibirAntes = maisExibir;
maisExibir = function (r, indiceSalvo) {
  maisExibirAntes(r, indiceSalvo);
  if (indiceSalvo == null) {
    const rec = maisDef && SOM_MAIS[maisDef.id];
    somOraculo('mais', 'acao', { receita: rec || 'sacudir', notas: rec === 'chakra' && r.dados && r.dados.i != null ? [r.dados.i] : undefined });
  }
};
// Consulta: sino ao abrir e ao encerrar; o toque suave ao guardar um resultado vem de csAutoGuardar (consulta-mesa.js)
$('cnv-abrir').addEventListener('click', () => { if (csModoNova !== 'mudar' && cnvConsultenteId) somOraculo('consulta', 'resultado'); });
$('cc-encerrar').addEventListener('click', () => somOraculo('consulta', 'resultado', { receita: 'sino' }));

// ---------------------------------------------------------------- tela de ajustes: Sons dos oráculos
function somOptions(sel, itens, valor) {
  sel.innerHTML = '';
  itens.forEach(([v, t]) => { const o = document.createElement('option'); o.value = v; o.textContent = t; sel.appendChild(o); });
  sel.value = valor;
}
function somLinha(def) {
  const c = somDoOraculo(def.id);
  const caixa = document.createElement('details'), sm = document.createElement('summary');
  caixa.id = 'sn-det-' + def.id; sm.textContent = def.nome; caixa.appendChild(sm);
  const meu = CFG.sonsMeus && CFG.sonsMeus[def.id], meuAmb = CFG.sonsMeus && CFG.sonsMeus['amb-' + def.id];
  if (def.id !== 'cartas') {
    const l1 = document.createElement('label'), s1 = document.createElement('select'); s1.id = 'sn-ef-' + def.id;
    l1.htmlFor = s1.id; l1.textContent = 'Som';
    somOptions(s1, [['padrao', 'Som padrão'], ['nenhum', 'Sem som'], ['meu', 'Meu som' + (meu && meu.url ? ': ' + meu.nome : ', ainda não escolhido')]], c.efeito);
    const esc = document.createElement('button'); esc.textContent = 'Escolher o meu som'; esc.onclick = () => somEscolherMeu(def.id);
    const gr = document.createElement('button'); gr.textContent = 'Gravar o meu som (até 10 segundos)'; gr.onclick = () => somGravarMeu(def.id);
    const ap = document.createElement('button'); ap.textContent = 'Apagar o meu som'; ap.onclick = () => somApagarMeu(def.id);
    const mostrarMeu1 = () => { const é = s1.value === 'meu'; esc.hidden = !é; gr.hidden = !é; ap.hidden = !é || !(meu && meu.url); };
    s1.onchange = () => { c.efeito = s1.value; salvarCfg(); if (s1.value === 'meu' && !(meu && meu.url)) falar('Escolha ou grave o seu som logo abaixo.'); mostrarMeu1(); };
    mostrarMeu1();
    const ou = document.createElement('button'); ou.textContent = 'Ouvir o som';
    ou.onclick = () => { const ef = somDoOraculo(def.id).efeito; if (ef === 'nenhum') { falar('Este oráculo está sem som.'); return; } somOraculo(def.id, 'ouvir', { notas: [4] }); };
    caixa.appendChild(l1); caixa.appendChild(s1); caixa.appendChild(ou); caixa.appendChild(esc); caixa.appendChild(gr); caixa.appendChild(ap);
  }
  if (def.id === 'consulta') return detalhesCriar(caixa, caixa.id);
  const l2 = document.createElement('label'), s2 = document.createElement('select'); s2.id = 'sn-amb-' + def.id;
  l2.htmlFor = s2.id; l2.textContent = 'Som de ambiente';
  somOptions(s2, SOM_AMBIENTES.concat([['meu', 'Meu ambiente' + (meuAmb && meuAmb.url ? ': ' + meuAmb.nome : ', ainda não escolhido')]]), c.ambiente || 'nenhum');
  const ea = document.createElement('button'); ea.textContent = 'Escolher o arquivo do meu ambiente'; ea.onclick = () => somEscolherMeu('amb-' + def.id);
  const apa = document.createElement('button'); apa.textContent = 'Apagar o meu ambiente'; apa.onclick = () => somApagarMeu('amb-' + def.id);
  const mostrarMeu2 = () => { const é = s2.value === 'meu'; ea.hidden = !é; apa.hidden = !é || !(meuAmb && meuAmb.url); };
  s2.onchange = () => { c.ambiente = s2.value; salvarCfg(); if (s2.value === 'meu' && !(meuAmb && meuAmb.url)) falar('Escolha o arquivo do ambiente logo abaixo.'); mostrarMeu2(); };
  mostrarMeu2();
  const oa = document.createElement('button'); oa.textContent = 'Ouvir o ambiente por alguns segundos';
  oa.onclick = () => somAmbOuvir(def.id);
  caixa.appendChild(l2); caixa.appendChild(s2); caixa.appendChild(oa); caixa.appendChild(ea); caixa.appendChild(apa);
  return detalhesCriar(caixa, caixa.id);
}
let somOuvindoTimer = 0;
function somAmbOuvir(id) {
  const quer = somAmbQuer(id);
  if (!quer) { falar('Este oráculo está sem ambiente.', true); return; }
  somAmbIniciar(id, quer.tipo, quer.url);
  clearTimeout(somOuvindoTimer);
  somOuvindoTimer = setTimeout(() => { if (telaAtual === 'aj-sons-oraculos') somAmbParar(1.5); }, 7000);
}
function somAtualizarMeus() { if (telaAtual === 'aj-sons-oraculos') PREPARAR['aj-sons-oraculos'](); }
PREPARAR['aj-sons-oraculos'] = () => {
  const s = somCfg();
  $('sn-ligado').checked = s.ligado; $('sn-entrada').checked = !!s.entrada;
  $('sn-vol-ef').value = String(s.volEfeitos); $('sn-vol-amb').value = String(s.volAmbiente);
  valorFalado('sn-vol-ef', porCento); valorFalado('sn-vol-amb', porCento);
  const lista = $('sn-lista');
  const abertos = new Set(detalhesAbertosEm(lista));
  lista.innerHTML = '';
  SOM_ORACULOS.forEach((d) => lista.appendChild(somLinha(d)));
  abertos.forEach((id) => detalhesAbrir(id, true));
};
$('sn-ligado').onchange = () => { somCfg().ligado = $('sn-ligado').checked; salvarCfg(); if (!$('sn-ligado').checked) somAmbParar(0.5); falar($('sn-ligado').checked ? 'Sons dos oráculos ligados.' : 'Sons dos oráculos desligados.'); };
$('sn-entrada').onchange = () => { somCfg().entrada = $('sn-entrada').checked; salvarCfg(); };
['sn-vol-ef', 'sn-vol-amb'].forEach((id) => { $(id).oninput = () => valorFalado(id, porCento); });
$('sn-vol-ef').onchange = () => { somCfg().volEfeitos = Number($('sn-vol-ef').value); salvarCfg(); somOraculo('mais', 'ouvir', { receita: 'nota' }); };
$('sn-vol-amb').onchange = () => {
  somCfg().volAmbiente = Number($('sn-vol-amb').value); salvarCfg();
  if (somAmb.mestre && !somAmb.pausado) { const t = somAmb.mestre.context.currentTime; somAmb.mestre.gain.setValueAtTime(somAmb.mestre.gain.value, t); somAmb.mestre.gain.linearRampToValueAtTime(Math.max(0.01, volumeDe(somCfg().volAmbiente, 15) * 0.8), t + 0.3); }
};

// ---------------------------------------------------------------- meu som por oráculo (arquivo escolhido ou gravado)
let somAlvoMeu = null;
const somNomeArq = (id) => 'som-' + id.replace(/[^a-z0-9-]/g, '');
function somEscolherMeu(id) {
  if (!A.escolherSomDe) { falar('Escolher som por oráculo precisa da versão nova do app no celular.', true); return; }
  somAlvoMeu = id; falar('Escolha o arquivo de som.'); A.escolherSomDe(perfilId, somNomeArq(id));
}
function somGravarMeu(id) {
  if (!A.gravarSomDe) { falar('Gravar som por oráculo precisa da versão nova do app no celular.', true); return; }
  if (somGravando) { A.pararGravacao(); return; }
  somAlvoMeu = id; somGravarPendente = true; falar('Preparando o microfone.'); A.gravarSomDe(perfilId, somNomeArq(id));
}
let somGravando = false, somGravarPendente = false;
function somGuardarMeu(id, url, nome) {
  if (!CFG.sonsMeus) CFG.sonsMeus = {};
  delete somBufferMeu[url];
  CFG.sonsMeus[id] = { url, nome: nome || 'arquivo escolhido' };
  const real = id.startsWith('amb-') ? id.slice(4) : id;
  if (id.startsWith('amb-')) somDoOraculo(real).ambiente = 'meu'; else somDoOraculo(real).efeito = 'meu';
  salvarCfg(); somAtualizarMeus();
}
function somApagarMeu(id) {
  if (!CFG.sonsMeus || !CFG.sonsMeus[id]) return;
  A.apagarArquivoPerfil(perfilId, somNomeArq(id));
  delete CFG.sonsMeus[id];
  const real = id.startsWith('amb-') ? id.slice(4) : id;
  if (id.startsWith('amb-')) somDoOraculo(real).ambiente = 'nenhum'; else somDoOraculo(real).efeito = 'padrao';
  salvarCfg(); somAtualizarMeus(); falar('Apaguei.');
}
const somEscolhidoAntes = window.somEscolhido;
window.somEscolhido = (url, nome, erro, arq) => {
  if (!arq || arq === 'som') { if (somEscolhidoAntes) somEscolhidoAntes(url, nome, erro); return; }
  const id = somAlvoMeu;
  if (!url || !id) { if (erro !== 'cancelado') falar('Não consegui usar este som: ' + erro, true); return; }
  somGuardarMeu(id, url, nome);
  bufferDeUrl(url).then(() => { falar('Som guardado.', true); if (!id.startsWith('amb-')) somTocarArquivo(url, 0.9); })
    .catch(() => falar('Guardei o arquivo, mas o Android não conseguiu tocar este formato. Tente um MP3 ou M4A.', true));
};
const gravacaoComecouAntes = window.gravacaoComecou, gravacaoParouAntes = window.gravacaoParou;
window.gravacaoComecou = (erro) => {
  if (somGravarPendente) {
    if (erro) { somGravarPendente = false; falar(erro, true); return; }
    somGravando = true; falar('Gravando. Toque de novo no botão para parar. Para sozinho em 10 segundos.', true); return;
  }
  if (gravacaoComecouAntes) gravacaoComecouAntes(erro);
};
window.gravacaoParou = (url, erro, arq) => {
  if (somGravarPendente || (arq && arq !== 'som')) {
    somGravarPendente = false; somGravando = false;
    if (erro) { falar(erro, true); return; }
    somGuardarMeu(somAlvoMeu, url, 'gravação de ' + new Date().toLocaleDateString('pt-BR'));
    falar('Gravado. Tocando como vai ficar.', true); setTimeout(() => somTocarArquivo(url, 0.9), 600);
    return;
  }
  if (gravacaoParouAntes) gravacaoParouAntes(url, erro);
};
