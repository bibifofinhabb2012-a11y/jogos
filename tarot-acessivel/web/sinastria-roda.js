// Sinastria (Ânima 1.39), imagens: a capa (duas rodas ligadas por fios, com Sol, Lua e Ascendente de cada pessoa) e a bi-roda
// (pessoa 1 por dentro em dourado, pessoa 2 por fora em prata; casas da pessoa 1 em números romanos; linhas douradas = fluxo e
// conjunção, prateadas = tensão). Só visual: o texto da tela e do PDF diz tudo. Glifos na fonte AnimaAstro (fontes/AnimaAstro.woff2,
// recorte da DejaVu Sans; licença em fontes/LICENCA-dejavu.txt). Usa mprEspalhar de mapa-roda.js.
// Todas as funções de desenho são assíncronas porque esperam as letras carregarem.
'use strict';

const SNR_SIGNOS = ['♈', '♉', '♊', '♋', '♌', '♍', '♎', '♏', '♐', '♑', '♒', '♓'];
const SNR_GLIFOS = { sol: '☉', lua: '☽', mercurio: '☿', venus: '♀', marte: '♂', jupiter: '♃', saturno: '♄', urano: '♅', netuno: '♆', plutao: '♇', no: '☊', asc: 'Asc', mc: 'MC' };
const SNR_NOMES = ['Áries', 'Touro', 'Gêmeos', 'Câncer', 'Leão', 'Virgem', 'Libra', 'Escorpião', 'Sagitário', 'Capricórnio', 'Aquário', 'Peixes'];
const SNR_ROMANOS = ['I', 'II', 'III', 'IV', 'V', 'VI', 'VII', 'VIII', 'IX', 'X', 'XI', 'XII'];
const SNR_OURO = '#d4af37', SNR_PRATA = '#cfd6e6';
const SNR_DEZ = ['sol', 'lua', 'mercurio', 'venus', 'marte', 'jupiter', 'saturno', 'urano', 'netuno', 'plutao'];

let snrFontesPronto = null;
/** Espera as letras (Cinzel, Cormorant Garamond e a dos glifos) para o canvas não desenhar com letra de reserva. */
function snrFontes() {
  if (!snrFontesPronto) {
    const pedir = ['700 40px Cinzel', '30px "Cormorant Garamond"', '40px AnimaAstro'].map((f) => (document.fonts ? document.fonts.load(f, 'Aa♈☉') : Promise.resolve()));
    snrFontesPronto = Promise.all(pedir).catch(() => {});
  }
  return snrFontesPronto;
}

const snrPontos = (r) => r.planetas.filter((p) => SNR_DEZ.indexOf(p.id) >= 0).concat(r.asc ? [r.asc, r.mc] : []);
function snrTexto(c, t, x, y, fonte, cor, al) { c.font = fonte; c.fillStyle = cor; c.textAlign = al || 'center'; c.textBaseline = 'middle'; c.fillText(t, x, y); }
function snrEstrelas(c, W, H, n) {
  let s = 7; const rnd = () => (s = (s * 16807) % 2147483647) / 2147483647;
  for (let i = 0; i < n; i++) { c.globalAlpha = 0.2 + rnd() * 0.7; c.fillStyle = '#fff'; c.beginPath(); c.arc(rnd() * W, rnd() * H, rnd() * 1.4 + 0.2, 0, 7); c.fill(); }
  c.globalAlpha = 1;
}
function snrFundo(c, W, H, roxo) {
  const g = c.createRadialGradient(W / 2, H / 2, 50, W / 2, H / 2, Math.max(W, H) * 0.75);
  g.addColorStop(0, roxo ? '#3a2466' : '#141a33'); g.addColorStop(1, roxo ? '#150d2b' : '#05070f');
  c.fillStyle = g; c.fillRect(0, 0, W, H); snrEstrelas(c, W, H, 420);
}

/** Descrição curta da imagem para o leitor de tela. */
function snrDescricao(rA, rB, nA, nB) {
  const trio = (r) => 'Sol em ' + r.planetas[0].signoNome + ', Lua em ' + r.planetas[1].signoNome + (r.asc ? ', Ascendente em ' + r.asc.signoNome : '');
  return 'Imagem da sinastria. ' + nA + ': ' + trio(rA) + '. ' + nB + ': ' + trio(rB) + '. Os detalhes estão no texto.';
}

/** Capa, 1600 x 900. */
async function snrCapa(cv, rA, rB, nA, nB) {
  await snrFontes();
  const W = 1600, H = 900; cv.width = W; cv.height = H;
  const c = cv.getContext('2d'); snrFundo(c, W, H, true);
  [[250, 760, '#7b3fb8'], [1350, 150, '#a67be0'], [1450, 760, '#c79a3a']].forEach(([x, y, k]) => { const g = c.createRadialGradient(x, y, 0, x, y, 330); g.addColorStop(0, k + '55'); g.addColorStop(1, k + '00'); c.fillStyle = g; c.fillRect(0, 0, W, H); });
  const roda = (cx, cy, R, r, nome) => {
    const marcas = [r.planetas[0].signo, r.planetas[1].signo, r.asc ? r.asc.signo : -1];
    const g = c.createRadialGradient(cx, cy, 20, cx, cy, R); g.addColorStop(0, '#2c1b52cc'); g.addColorStop(1, '#4b2f7e88'); c.fillStyle = g; c.beginPath(); c.arc(cx, cy, R, 0, 7); c.fill();
    [R, R - 34, R - 150].forEach((rr, i) => { c.beginPath(); c.arc(cx, cy, rr, 0, 7); c.strokeStyle = SNR_OURO; c.lineWidth = i === 0 ? 2.5 : 1.3; c.globalAlpha = i === 2 ? 0.6 : 1; c.stroke(); }); c.globalAlpha = 1;
    for (let s = 0; s < 12; s++) {
      const a = (s * 30 - 90) * Math.PI / 180; c.strokeStyle = '#d4af3766'; c.lineWidth = 1; c.beginPath(); c.moveTo(cx + (R - 34) * Math.cos(a), cy + (R - 34) * Math.sin(a)); c.lineTo(cx + (R - 150) * Math.cos(a), cy + (R - 150) * Math.sin(a)); c.stroke();
      const m = (s * 30 - 75) * Math.PI / 180, gx = cx + (R - 92) * Math.cos(m), gy = cy + (R - 92) * Math.sin(m), marcado = marcas.indexOf(s) >= 0;
      if (marcado) { c.beginPath(); c.arc(gx, gy, 27, 0, 7); c.fillStyle = '#d4af3733'; c.fill(); c.strokeStyle = SNR_OURO; c.lineWidth = 1.5; c.stroke(); }
      snrTexto(c, SNR_SIGNOS[s], gx, gy, '34px AnimaAstro', marcado ? '#fff3c4' : '#f1dc8a');
    }
    snrTexto(c, nome.toUpperCase().slice(0, 14), cx, cy - 62, '700 30px Cinzel', '#f6eedc');
    snrTexto(c, 'Sol · Lua · Ascendente', cx, cy - 26, '19px "Cormorant Garamond"', '#cfc3ee');
    snrTexto(c, SNR_GLIFOS.sol + ' ' + r.planetas[0].signoNome, cx, cy + 14, '25px AnimaAstro', '#f1dc8a');
    snrTexto(c, SNR_GLIFOS.lua + ' ' + r.planetas[1].signoNome, cx, cy + 50, '25px AnimaAstro', '#f1dc8a');
    snrTexto(c, r.asc ? 'Asc ' + r.asc.signoNome : 'sem hora', cx, cy + 86, '25px AnimaAstro', '#f1dc8a');
  };
  roda(380, 450, 330, rA, nA); roda(1220, 450, 330, rB, nB);
  // fios que saem de cada roda e se cruzam no meio
  for (let i = 0; i < 26; i++) {
    const y0 = 450 + (i - 12.5) * 10, k = i % 2 ? '#e6c75a' : '#b99cf0';
    c.strokeStyle = k; c.globalAlpha = 0.55; c.lineWidth = 1.6;
    c.beginPath(); c.moveTo(690, y0); c.quadraticCurveTo(760, 450 + (y0 - 450) * 0.3, 800, 450); c.quadraticCurveTo(840, 450 - (y0 - 450) * 0.3, 910, 900 - y0); c.stroke();
    c.beginPath(); c.moveTo(690, 900 - y0); c.quadraticCurveTo(760, 450 - (y0 - 450) * 0.3, 800, 450); c.quadraticCurveTo(840, 450 + (y0 - 450) * 0.3, 910, y0); c.stroke();
  }
  c.globalAlpha = 1; c.fillStyle = '#fff'; c.shadowColor = SNR_OURO; c.shadowBlur = 30; c.beginPath(); c.arc(800, 450, 7, 0, 7); c.fill(); c.shadowBlur = 0;
  snrTexto(c, 'SINASTRIA', 800, 80, '700 44px Cinzel', SNR_OURO);
  let nomes = nA + '  &  ' + nB, tam = 34; c.font = tam + 'px "Cormorant Garamond"';
  while (c.measureText(nomes).width > W - 200 && tam > 18) { tam--; c.font = tam + 'px "Cormorant Garamond"'; }
  snrTexto(c, nomes, 800, 840, tam + 'px "Cormorant Garamond"', '#f6eedc');
}

/** Bi-roda, 1200 x 1500: pessoa 1 por dentro, pessoa 2 por fora. */
async function snrBiroda(cv, rA, rB, nA, nB, aspectos) {
  await snrFontes();
  const W = 1200, H = 1500; cv.width = W; cv.height = H;
  const c = cv.getContext('2d'); snrFundo(c, W, H, false);
  snrTexto(c, 'SINASTRIA', W / 2, 70, '700 50px Cinzel', SNR_OURO);
  let nomes = nA + ' & ' + nB, tam = 30; c.font = tam + 'px "Cormorant Garamond"';
  while (c.measureText(nomes).width > W - 160 && tam > 16) { tam--; c.font = tam + 'px "Cormorant Garamond"'; }
  snrTexto(c, nomes, W / 2, 122, tam + 'px "Cormorant Garamond"', '#e9e2ff');
  snrTexto(c, 'duas almas · uma dança cósmica', W / 2, 160, 'italic 22px "Cormorant Garamond"', '#9d93c4');
  const cx = W / 2, cy = 800, base = rA.asc ? rA.asc.lon : 0;
  const ang = (lon) => (180 + (lon - base)) * Math.PI / 180;
  const P = (lon, r) => [cx + r * Math.cos(ang(lon)), cy - r * Math.sin(ang(lon))];
  const RS0 = 540, RS1 = 480, RB = 432, RH1 = 380, RH0 = 340, RA = 300, RI = 215;
  [RS0, RS1, RH1, RH0, RI].forEach((r, i) => { c.beginPath(); c.arc(cx, cy, r, 0, 7); c.strokeStyle = i === 4 ? '#d4af3766' : SNR_OURO; c.lineWidth = i === 0 ? 3 : 1.6; c.stroke(); });
  for (let s = 0; s < 12; s++) {
    const a0 = s * 30, [x0, y0] = P(a0, RS1), [x1, y1] = P(a0, RS0);
    c.strokeStyle = SNR_OURO; c.lineWidth = 1.4; c.beginPath(); c.moveTo(x0, y0); c.lineTo(x1, y1); c.stroke();
    const [gx, gy] = P(a0 + 15, (RS0 + RS1) / 2 + 8); snrTexto(c, SNR_SIGNOS[s], gx, gy, '40px AnimaAstro', '#f1dc8a');
    const [tx, ty] = P(a0 + 15, (RS0 + RS1) / 2 - 22); snrTexto(c, SNR_NOMES[s].toUpperCase().slice(0, 4), tx, ty, '600 13px Cinzel', '#b99a3a');
  }
  if (rA.casas) {
    rA.casas.forEach((h, i) => {
      const [x0, y0] = P(h.lon, RH0), [x1, y1] = P(h.lon, RS1);
      c.strokeStyle = '#d4af3755'; c.lineWidth = i % 3 === 0 ? 2 : 1; c.beginPath(); c.moveTo(x0, y0); c.lineTo(x1, y1); c.stroke();
      const prox = rA.casas[(i + 1) % 12].lon, meio = h.lon + (((prox - h.lon) % 360 + 360) % 360) / 2;
      const [rx, ry] = P(meio, (RH1 + RH0) / 2); snrTexto(c, SNR_ROMANOS[i], rx, ry, '600 22px Cinzel', '#e6c75a');
    });
  }
  const pA = snrPontos(rA), pB = snrPontos(rB);
  (aspectos || []).slice(0, 16).forEach((a) => {
    const x = pA.find((p) => p.id === a.a), y = pB.find((p) => p.id === a.b); if (!x || !y) return;
    const [x1, y1] = P(x.lon, RI), [x2, y2] = P(y.lon, RI), harm = a.natureza !== 'tensao';
    c.strokeStyle = harm ? SNR_OURO : SNR_PRATA; c.globalAlpha = harm ? 0.9 : 0.7; c.lineWidth = 2; c.beginPath(); c.moveTo(x1, y1); c.lineTo(x2, y2); c.stroke(); c.globalAlpha = 1;
  });
  const marcar = (lista, raio, cor, min) => mprEspalhar(lista, min).forEach(({ p, ang: al }) => {
    const [xe, ye] = P(p.lon, raio === RA ? RH0 : RS1), [xi, yi] = P(al, raio + (raio === RA ? 40 : -40));
    c.strokeStyle = cor + '77'; c.lineWidth = 1; c.beginPath(); c.moveTo(xe, ye); c.lineTo(xi, yi); c.stroke();
    const [x, y] = P(al, raio);
    snrTexto(c, SNR_GLIFOS[p.id], x, y - 8, (p.id === 'asc' || p.id === 'mc' ? '700 21px' : '36px') + ' AnimaAstro', cor);
    snrTexto(c, p.grau + '° ' + SNR_NOMES[p.signo].slice(0, 3), x, y + 22, '600 15px AnimaAstro', cor === SNR_OURO ? '#f1dc8a' : '#eef1fa');
  });
  marcar(pA, RA, SNR_OURO, 11); marcar(pB, RB, SNR_PRATA, 8);
  const ly = 1385;
  c.fillStyle = SNR_OURO; c.beginPath(); c.arc(130, ly, 9, 0, 7); c.fill();
  snrTexto(c, nA.slice(0, 18) + ' (por dentro)', 155, ly, '600 24px Cinzel', SNR_OURO, 'left');
  c.fillStyle = SNR_PRATA; c.beginPath(); c.arc(W - 400, ly, 9, 0, 7); c.fill();
  snrTexto(c, nB.slice(0, 18) + ' (por fora)', W - 375, ly, '600 24px Cinzel', SNR_PRATA, 'left');
  c.strokeStyle = SNR_OURO; c.lineWidth = 3; c.beginPath(); c.moveTo(250, 1440); c.lineTo(310, 1440); c.stroke();
  snrTexto(c, 'ouro = fluxo e conjunção', 325, 1440, '20px "Cormorant Garamond"', '#e9e2ff', 'left');
  c.strokeStyle = SNR_PRATA; c.beginPath(); c.moveTo(640, 1440); c.lineTo(700, 1440); c.stroke();
  snrTexto(c, 'prata = tensão e desafio', 715, 1440, '20px "Cormorant Garamond"', '#e9e2ff', 'left');
}

/** Nome antigo, mantido: a roda dupla. */
const snrDesenhar = snrBiroda;
