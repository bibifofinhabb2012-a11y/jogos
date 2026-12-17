// Mapa astral, imagem da roda (só visual: o texto da tela diz tudo). Para tirar: apague este arquivo e o botão/linhas ligados a mprDesenhar em mapa.js e index.html.
// mprDesenhar(canvas, r, titulo, subtitulo): r é o resultado de mpCalcular. Usa só texto e linhas (sem glifos), para não depender de fonte.
'use strict';

const MPR_SIGLAS = { sol: 'Sol', lua: 'Lua', mercurio: 'Me', venus: 'Vê', marte: 'Ma', jupiter: 'Jú', saturno: 'Sa', urano: 'Ur', netuno: 'Ne', plutao: 'Pl', no: 'Nn', nosul: 'Ns', lilith: 'Li', quiron: 'Qu', ceres: 'Ce', palas: 'Pa', juno: 'Jn', vesta: 'Vs', fortuna: 'PF', vertice: 'Vx' };
const MPR_ABREV = ['Áries', 'Touro', 'Gêmeos', 'Câncer', 'Leão', 'Virgem', 'Libra', 'Escorpião', 'Sagitário', 'Capricórnio', 'Aquário', 'Peixes'];
const MPR_ELEMENTO = ['#e0694f', '#6fae6a', '#e2c75a', '#5b9bd6']; // fogo, terra, ar, água (Áries é fogo...)
const MPR_ASPECTO = { 'conjunção': '#d4af37', sextil: '#5b9bd6', quadratura: '#e0694f', 'trígono': '#6fae6a', 'oposição': '#e0694f' };

/** Posições na roda sem encavalar: grupos de pontos próximos (menos de `minimo` graus) são abertos em leque, centrados no meio do grupo. */
function mprEspalhar(pts, minimo) {
  let o = pts.map((p) => ({ p, ang: p.lon })).sort((a, b) => a.ang - b.ang);
  // começa a contar no maior vazio, para não cortar um grupo na virada de 360 para 0
  let ini = 0, maior = -1;
  o.forEach((x, i) => { const d = ((x.ang - o[(i + o.length - 1) % o.length].ang) % 360 + 360) % 360; if (d > maior) { maior = d; ini = i; } });
  o = o.slice(ini).concat(o.slice(0, ini));
  let base = o[0].p.lon;
  o.forEach((x) => { x.ang = base + (((x.p.lon - base) % 360) + 360) % 360; });
  for (let volta = 0; volta < 40; volta++) {
    const grupos = [[o[0]]];
    for (let i = 1; i < o.length; i++) {
      if (o[i].ang - o[i - 1].ang < minimo - 0.01) grupos[grupos.length - 1].push(o[i]); else grupos.push([o[i]]);
    }
    if (!grupos.some((g) => g.length > 1)) break;
    grupos.forEach((g) => {
      if (g.length < 2) return;
      const meio = g.reduce((t, x) => t + x.ang, 0) / g.length;
      g.forEach((x, k) => { x.ang = meio + (k - (g.length - 1) / 2) * minimo; });
    });
  }
  return o;
}

/** Descrição curta da roda para o leitor de tela. */
function mprDescricao(r, titulo) {
  return 'Roda do mapa astral de ' + titulo.replace(/^Mapa astral( de)? ?/, '') + ': Sol em ' + r.planetas[0].signoNome + ', Lua em ' + r.planetas[1].signoNome + (r.asc ? ', Ascendente em ' + r.asc.signoNome : '') + '. Os detalhes estão no texto.';
}

/** Roda do mapa (1200 de largura) no estilo da Sinastria: signos com símbolos, casas em romanos, planetas com grau e aspectos coloridos no miolo; embaixo, a tabela. Assíncrona. */
async function mprDesenhar(cv, r, titulo, subtitulo) {
  if (typeof snrFontes === 'function') await snrFontes();
  const W = 1200, itens = r.planetas.concat(r.extras || []);
  const lista = [];
  if (r.asc) lista.push(['asc', r.asc], ['mc', r.mc]);
  itens.forEach((p) => lista.push([p.id, p]));
  const meio = Math.ceil(lista.length / 2), H = 1400 + meio * 50 + 130;
  cv.width = W; cv.height = H;
  const c = cv.getContext('2d');
  snrFundo(c, W, H, false);
  let tam = 50; c.font = '700 ' + tam + 'px Cinzel'; while (c.measureText(titulo).width > W - 120 && tam > 24) { tam--; c.font = '700 ' + tam + 'px Cinzel'; }
  snrTexto(c, titulo, W / 2, 75, '700 ' + tam + 'px Cinzel', SNR_OURO);
  tam = 26; c.font = tam + 'px "Cormorant Garamond"'; while (c.measureText(subtitulo).width > W - 120 && tam > 14) { tam--; c.font = tam + 'px "Cormorant Garamond"'; }
  snrTexto(c, subtitulo, W / 2, 130, tam + 'px "Cormorant Garamond"', '#e9e2ff');
  const cx = W / 2, cy = 780, temCasas = !!r.asc, base = temCasas ? r.asc.lon : 0;
  const ang = (lon) => (180 + (lon - base)) * Math.PI / 180;
  const P = (lon, raio) => [cx + raio * Math.cos(ang(lon)), cy - raio * Math.sin(ang(lon))];
  const RS0 = 540, RS1 = 478, RP = 410, RH1 = 340, RH0 = 300, RI = 262;
  for (let s = 0; s < 12; s++) {
    c.beginPath(); c.arc(cx, cy, RS0, -ang(s * 30), -ang(s * 30 + 30), true); c.arc(cx, cy, RS1, -ang(s * 30 + 30), -ang(s * 30), false); c.closePath();
    c.fillStyle = MPR_ELEMENTO[s % 4] + '30'; c.fill();
  }
  [RS0, RS1, RH1, RH0, RI].forEach((rr, i) => { c.beginPath(); c.arc(cx, cy, rr, 0, 7); c.strokeStyle = i === 4 ? '#d4af3766' : SNR_OURO; c.lineWidth = i === 0 ? 3 : 1.6; c.stroke(); });
  for (let s = 0; s < 12; s++) {
    const [x0, y0] = P(s * 30, RS1), [x1, y1] = P(s * 30, RS0);
    c.strokeStyle = SNR_OURO; c.lineWidth = 1.4; c.beginPath(); c.moveTo(x0, y0); c.lineTo(x1, y1); c.stroke();
    const [gx, gy] = P(s * 30 + 15, (RS0 + RS1) / 2 + 8); snrTexto(c, SNR_SIGNOS[s], gx, gy, '40px AnimaAstro', '#f1dc8a');
    const [tx, ty] = P(s * 30 + 15, (RS0 + RS1) / 2 - 22); snrTexto(c, SNR_NOMES[s].toUpperCase().slice(0, 4), tx, ty, '600 13px Cinzel', '#b99a3a');
  }
  for (let d = 0; d < 360; d += 5) { const [a, b] = P(d, RS1), [e, f] = P(d, RS1 - (d % 10 === 0 ? 12 : 7)); c.strokeStyle = '#d4af3777'; c.lineWidth = 1; c.beginPath(); c.moveTo(a, b); c.lineTo(e, f); c.stroke(); }
  if (temCasas) {
    r.casas.forEach((k, i) => {
      const eixo = i % 3 === 0, [a, b] = P(k.lon, RH0), [e, f] = P(k.lon, RS1);
      c.strokeStyle = eixo ? SNR_OURO : '#d4af3755'; c.lineWidth = eixo ? 3 : 1.2; c.beginPath(); c.moveTo(a, b); c.lineTo(e, f); c.stroke();
      const prox = r.casas[(i + 1) % 12].lon, m = k.lon + (((prox - k.lon) % 360 + 360) % 360) / 2, [nx, ny] = P(m, (RH1 + RH0) / 2);
      snrTexto(c, SNR_ROMANOS[i], nx, ny, '600 22px Cinzel', '#e6c75a');
    });
    [['AS', r.asc.lon], ['MC', r.mc.lon], ['DS', (r.asc.lon + 180) % 360], ['IC', (r.mc.lon + 180) % 360]].forEach(([n, lon]) => { const [x, y] = P(lon, RS0 + 28); snrTexto(c, n, x, y, '700 22px Cinzel', SNR_OURO); });
  }
  const todos = r.planetas.concat(r.asc ? [r.asc, r.mc] : []), porId = {}; todos.forEach((p) => { porId[p.id] = p; });
  (r.aspectos || []).forEach((a) => {
    if (!porId[a.a] || !porId[a.b]) return;
    const [x1, y1] = P(porId[a.a].lon, RI), [x2, y2] = P(porId[a.b].lon, RI);
    c.strokeStyle = (MPR_ASPECTO[a.nome] || '#fff') + 'cc'; c.lineWidth = 2; c.beginPath(); c.moveTo(x1, y1); c.lineTo(x2, y2); c.stroke();
  });
  const naRoda = r.planetas.concat(temCasas ? [r.asc, r.mc] : []);
  mprEspalhar(naRoda, 10).forEach(({ p, ang: al }) => {
    const [xe, ye] = P(p.lon, RS1), [xi, yi] = P(al, RP + 38);
    c.strokeStyle = '#f6eedc66'; c.lineWidth = 1; c.beginPath(); c.moveTo(xe, ye); c.lineTo(xi, yi); c.stroke();
    const [x, y] = P(al, RP), ponto = p.id === 'asc' || p.id === 'mc';
    snrTexto(c, SNR_GLIFOS[p.id] || '', x, y - 9, (ponto ? '700 22px' : '38px') + ' AnimaAstro', '#f6eedc');
    snrTexto(c, p.grau + '° ' + SNR_NOMES[p.signo].slice(0, 3) + (p.retrogrado && p.id !== 'no' ? ' R' : ''), x, y + 24, '600 15px AnimaAstro', '#f1dc8a');
  });
  // legenda dos aspectos
  const leg = [['conjunção', 'conjunção'], ['sextil', 'sextil'], ['trígono', 'trígono'], ['quadratura', 'quadratura'], ['oposição', 'oposição']];
  leg.forEach(([n, t], i) => {
    const x = 90 + i * 215, y = 1380;
    c.strokeStyle = MPR_ASPECTO[n]; c.lineWidth = 4; c.beginPath(); c.moveTo(x, y); c.lineTo(x + 40, y); c.stroke();
    snrTexto(c, t, x + 52, y, '20px "Cormorant Garamond"', '#e9e2ff', 'left');
  });
  // tabela
  const y0 = 1450;
  lista.forEach(([id, p], i) => {
    const col = i < meio ? 0 : 1, linha = col ? i - meio : i, x = 70 + col * 560, y = y0 + linha * 50;
    snrTexto(c, SNR_GLIFOS[id] || '·', x + 20, y, (id === 'asc' || id === 'mc' ? '700 20px' : '30px') + ' AnimaAstro', SNR_OURO);
    const t = p.nome + ', ' + p.signoNome + ' ' + p.grau + '°' + String(p.min).padStart(2, '0') + (p.casa && r.temHora && id !== 'asc' && id !== 'mc' ? ', casa ' + p.casa : '') + (p.retrogrado && id !== 'no' && id !== 'nosul' ? ', retrógrado' : '');
    let f = 24; c.font = f + 'px "Cormorant Garamond"'; while (c.measureText(t).width > 470 && f > 14) { f--; c.font = f + 'px "Cormorant Garamond"'; }
    snrTexto(c, t, x + 58, y, f + 'px "Cormorant Garamond"', '#f6eedc', 'left');
  });
  snrTexto(c, 'Ânima', W / 2, H - 45, '600 24px Cinzel', '#8f82b8');
}
