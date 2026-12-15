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

function mprDesenhar(cv, r, titulo, subtitulo) {
  const W = 1000, itens = r.planetas.concat(r.extras || []);
  const linhas = Math.ceil((itens.length + (r.asc ? 2 : 0)) / 2);
  const H = 190 + 940 + 60 + linhas * 46 + 80;
  cv.width = W; cv.height = H;
  const c = cv.getContext('2d');
  const g = c.createLinearGradient(0, 0, 0, H); g.addColorStop(0, '#241a3d'); g.addColorStop(1, '#140e24');
  c.fillStyle = g; c.fillRect(0, 0, W, H);
  c.strokeStyle = '#d4af37'; c.lineWidth = 4; c.strokeRect(18, 18, W - 36, H - 36);
  c.textAlign = 'center'; c.textBaseline = 'middle';
  c.fillStyle = '#d4af37'; c.font = 'bold 46px sans-serif'; c.fillText(titulo, W / 2, 85);
  c.fillStyle = '#f6eedc'; let tam = 27; c.font = tam + 'px sans-serif'; while (c.measureText(subtitulo).width > W - 80 && tam > 14) { tam--; c.font = tam + 'px sans-serif'; }
  c.fillText(subtitulo, W / 2, 138);

  const cx = W / 2, cy = 190 + 470, R0 = 425, R1 = 362, R2 = 312, R3 = 185; // signos, régua, planetas, miolo (aspectos)
  const temCasas = !!r.asc;
  const base = temCasas ? r.asc.lon : 0;
  const ang = (lon) => (180 + (lon - base)) * Math.PI / 180; // Ascendente (ou Áries) à esquerda, sentido anti-horário
  const pt = (lon, raio) => [cx + raio * Math.cos(ang(lon)), cy - raio * Math.sin(ang(lon))];
  // anéis dos signos
  for (let s = 0; s < 12; s++) {
    c.beginPath(); c.arc(cx, cy, R0, -ang(s * 30), -ang(s * 30 + 30), true); c.arc(cx, cy, R1, -ang(s * 30 + 30), -ang(s * 30), false); c.closePath();
    c.fillStyle = MPR_ELEMENTO[s % 4] + '33'; c.fill(); c.strokeStyle = '#d4af3799'; c.lineWidth = 1.5; c.stroke();
    const [tx, ty] = pt(s * 30 + 15, (R0 + R1) / 2);
    c.fillStyle = '#f6eedc'; c.font = 'bold 21px sans-serif'; c.fillText(MPR_ABREV[s].slice(0, 3), tx, ty);
  }
  c.strokeStyle = '#d4af37'; c.lineWidth = 2.5; c.beginPath(); c.arc(cx, cy, R1, 0, 7); c.stroke();
  for (let d = 0; d < 360; d += 5) { const [a, b] = pt(d, R1), [e, f] = pt(d, R1 - (d % 10 === 0 ? 14 : 8)); c.strokeStyle = '#d4af3788'; c.lineWidth = 1; c.beginPath(); c.moveTo(a, b); c.lineTo(e, f); c.stroke(); }
  c.beginPath(); c.arc(cx, cy, R3, 0, 7); c.strokeStyle = '#d4af3777'; c.lineWidth = 1.5; c.stroke();
  // casas
  if (temCasas) {
    r.casas.forEach((k, i) => {
      const eixo = i % 3 === 0;
      const [a, b] = pt(k.lon, R1), [e, f] = pt(k.lon, R3);
      c.strokeStyle = eixo ? '#d4af37' : '#d4af3766'; c.lineWidth = eixo ? 3 : 1.2; c.beginPath(); c.moveTo(a, b); c.lineTo(e, f); c.stroke();
      const prox = r.casas[(i + 1) % 12].lon, meio = k.lon + (((prox - k.lon) % 360 + 360) % 360) / 2;
      const [nx, ny] = pt(meio, R3 + 24);
      c.fillStyle = '#b9a8e8'; c.font = 'bold 22px sans-serif'; c.fillText(String(i + 1), nx, ny);
    });
    [['As', r.asc.lon], ['Mc', r.mc.lon], ['Ds', (r.asc.lon + 180) % 360], ['Ic', (r.mc.lon + 180) % 360]].forEach(([n, lon]) => {
      const [x, y] = pt(lon, R0 + 26); c.fillStyle = '#d4af37'; c.font = 'bold 22px sans-serif'; c.fillText(n, x, y);
    });
  }
  // aspectos no miolo
  const todos = r.planetas.concat(r.asc ? [r.asc, r.mc] : []);
  const porId = {}; todos.forEach((p) => { porId[p.id] = p; });
  (r.aspectos || []).forEach((a) => {
    const [x1, y1] = pt(porId[a.a].lon, R3), [x2, y2] = pt(porId[a.b].lon, R3);
    c.strokeStyle = (MPR_ASPECTO[a.nome] || '#fff') + 'bb'; c.lineWidth = 1.6; c.beginPath(); c.moveTo(x1, y1); c.lineTo(x2, y2); c.stroke();
  });
  // planetas e pontos
  const o = mprEspalhar(itens, 8.6);
  o.forEach(({ p, ang: al }) => {
    const [x0, y0] = pt(p.lon, R1), [x1, y1] = pt(p.lon, R1 - 12);
    c.strokeStyle = '#f6eedc'; c.lineWidth = 1.5; c.beginPath(); c.moveTo(x0, y0); c.lineTo(x1, y1); c.stroke();
    const [x, y] = pt(al, R2);
    const principal = ['sol', 'lua', 'mercurio', 'venus', 'marte', 'jupiter', 'saturno', 'urano', 'netuno', 'plutao'].indexOf(p.id) >= 0;
    c.beginPath(); c.arc(x, y, 21, 0, 7); c.fillStyle = principal ? '#3b2d63' : '#2a2046'; c.fill(); c.strokeStyle = principal ? '#d4af37' : '#8f82b8'; c.lineWidth = 2; c.stroke();
    c.fillStyle = '#f6eedc'; c.font = 'bold 18px sans-serif'; c.fillText(MPR_SIGLAS[p.id] || p.nome.slice(0, 2), x, y + 1);
    if (p.retrogrado && p.id !== 'no' && p.id !== 'nosul') { c.fillStyle = '#ffb1a0'; c.font = 'bold 15px sans-serif'; c.fillText('R', x + 25, y - 14); }
  });
  // tabela
  const lista = [];
  if (r.asc) lista.push(['Asc', r.asc], ['Mc', r.mc]);
  itens.forEach((p) => lista.push([MPR_SIGLAS[p.id], p]));
  const y0 = 190 + 940 + 30, meio = Math.ceil(lista.length / 2);
  c.textAlign = 'left'; c.font = '25px sans-serif';
  lista.forEach(([sg, p], i) => {
    const col = i < meio ? 0 : 1, linha = col ? i - meio : i, x = 50 + col * 480, y = y0 + linha * 46;
    c.fillStyle = '#d4af37'; c.fillText(sg, x, y);
    c.fillStyle = '#f6eedc';
    c.fillText(p.nome + ' ' + p.signoNome.slice(0, 3) + ' ' + p.grau + '°' + String(p.min).padStart(2, '0') + (p.casa && r.temHora && p.id !== 'asc' && p.id !== 'mc' ? ' c' + p.casa : '') + (p.retrogrado && p.id !== 'no' && p.id !== 'nosul' ? ' R' : ''), x + 60, y);
  });
  c.textAlign = 'center'; c.fillStyle = '#8f82b8'; c.font = '22px sans-serif';
  c.fillText('Ânima', W / 2, H - 50);
}
