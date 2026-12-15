// Sinastria, imagem da roda dupla (só visual: o texto da tela diz tudo). Pessoa 1 por dentro (dourado), pessoa 2 por fora (azul),
// zodíaco no meio, linhas dos contatos principais no miolo. Usa siglas de mapa-roda.js (MPR_SIGLAS, MPR_ABREV, MPR_ELEMENTO, MPR_ASPECTO, mprEspalhar).
'use strict';

function snrDesenhar(cv, rA, rB, nomeA, nomeB, aspectos) {
  const W = 1000, linhasTab = 14;
  const H = 150 + 1000 + 40 + linhasTab * 40 + 90;
  cv.width = W; cv.height = H;
  const c = cv.getContext('2d');
  const g = c.createLinearGradient(0, 0, 0, H); g.addColorStop(0, '#241a3d'); g.addColorStop(1, '#140e24');
  c.fillStyle = g; c.fillRect(0, 0, W, H);
  c.strokeStyle = '#d4af37'; c.lineWidth = 4; c.strokeRect(18, 18, W - 36, H - 36);
  c.textAlign = 'center'; c.textBaseline = 'middle';
  c.fillStyle = '#d4af37'; c.font = 'bold 44px sans-serif'; c.fillText('Sinastria', W / 2, 75);
  let tam = 32; c.font = 'bold ' + tam + 'px sans-serif';
  const sub = nomeA + ' (por dentro) e ' + nomeB + ' (por fora)';
  while (c.measureText(sub).width > W - 80 && tam > 16) { tam--; c.font = 'bold ' + tam + 'px sans-serif'; }
  c.fillStyle = '#f6eedc'; c.fillText(sub, W / 2, 125);

  const cx = W / 2, cy = 150 + 500, R0 = 372, R1 = 322, RA = 270, RB = 438, R3 = 205;
  const base = rA.asc ? rA.asc.lon : 0;
  const ang = (lon) => (180 + (lon - base)) * Math.PI / 180;
  const pt = (lon, raio) => [cx + raio * Math.cos(ang(lon)), cy - raio * Math.sin(ang(lon))];
  for (let s = 0; s < 12; s++) {
    c.beginPath(); c.arc(cx, cy, R0, -ang(s * 30), -ang(s * 30 + 30), true); c.arc(cx, cy, R1, -ang(s * 30 + 30), -ang(s * 30), false); c.closePath();
    c.fillStyle = MPR_ELEMENTO[s % 4] + '33'; c.fill(); c.strokeStyle = '#d4af3799'; c.lineWidth = 1.5; c.stroke();
    const [tx, ty] = pt(s * 30 + 15, (R0 + R1) / 2);
    c.fillStyle = '#f6eedc'; c.font = 'bold 19px sans-serif'; c.fillText(MPR_ABREV[s].slice(0, 3), tx, ty);
  }
  c.beginPath(); c.arc(cx, cy, R3, 0, 7); c.strokeStyle = '#d4af3777'; c.lineWidth = 1.5; c.stroke();
  const idsDez = ['sol', 'lua', 'mercurio', 'venus', 'marte', 'jupiter', 'saturno', 'urano', 'netuno', 'plutao'];
  const pontosDe = (r) => r.planetas.filter((p) => idsDez.indexOf(p.id) >= 0 || p.id === 'no').concat(r.asc ? [r.asc, r.mc] : []);
  const A = pontosDe(rA), B = pontosDe(rB);
  const porA = {}, porB = {}; A.forEach((p) => { porA[p.id] = p; }); B.forEach((p) => { porB[p.id] = p; });
  // contatos principais (até 12) no miolo
  (aspectos || []).slice(0, 12).forEach((a) => {
    if (!porA[a.a] || !porB[a.b]) return;
    const [x1, y1] = pt(porA[a.a].lon, R3), [x2, y2] = pt(porB[a.b].lon, R3);
    c.strokeStyle = (MPR_ASPECTO[a.nome] || '#fff') + 'cc'; c.lineWidth = 2; c.beginPath(); c.moveTo(x1, y1); c.lineTo(x2, y2); c.stroke();
  });
  const marcar = (lista, raio, cor, min, tamBolha) => {
    mprEspalhar(lista, min).forEach(({ p, ang: al }) => {
      const [xe, ye] = pt(p.lon, raio === RA ? R1 : R0), [x1, y1] = pt(al, raio === RA ? raio + 20 : raio - 20);
      c.strokeStyle = cor + '88'; c.lineWidth = 1.2; c.beginPath(); c.moveTo(xe, ye); c.lineTo(x1, y1); c.stroke();
      const [x, y] = pt(al, raio);
      c.beginPath(); c.arc(x, y, tamBolha, 0, 7); c.fillStyle = '#2a2046'; c.fill(); c.strokeStyle = cor; c.lineWidth = 2.5; c.stroke();
      c.fillStyle = '#f6eedc'; c.font = 'bold 16px sans-serif'; c.fillText(MPR_SIGLAS[p.id] || p.nome.slice(0, 2), x, y + 1);
    });
  };
  marcar(A, RA, '#d4af37', 8.2, 20);
  marcar(B, RB, '#5b9bd6', 5.8, 20);
  // tabelas
  const linha = (p, r) => (MPR_SIGLAS[p.id] || '') + ' ' + p.signoNome.slice(0, 3) + ' ' + p.grau + '°' + String(p.min).padStart(2, '0') + (p.retrogrado && p.id !== 'no' ? ' R' : '');
  const y0 = 150 + 1000 + 25;
  [[A, rA, 50, '#d4af37', nomeA], [B, rB, 520, '#5b9bd6', nomeB]].forEach(([lista, r, x, cor, nome]) => {
    c.textAlign = 'left'; c.fillStyle = cor; c.font = 'bold 26px sans-serif'; c.fillText(nome.slice(0, 26), x, y0);
    c.fillStyle = '#f6eedc'; c.font = '23px sans-serif';
    lista.slice(0, linhasTab - 1).forEach((p, i) => { c.fillText(linha(p, r), x, y0 + 38 + i * 37); });
  });
  c.textAlign = 'center'; c.fillStyle = '#8f82b8'; c.font = '22px sans-serif'; c.fillText('Ânima', W / 2, H - 50);
}
