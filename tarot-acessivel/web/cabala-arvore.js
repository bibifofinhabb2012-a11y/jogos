// Cabala (Ânima 1.40): imagem da Árvore da Vida, as dez esferas e os 22 caminhos, com as esferas do resultado em destaque.
// Só visual: o texto da tela diz tudo. Usa CB_SEPHIROT e CB_CAMINHOS (cabala-dados.js) e as peças de roda-comum.js.
// cabArvore(canvas, destaque): destaque é a lista de índices de esferas (0 a 9) a realçar; se forem duas ligadas por um caminho, o caminho também.
// Para tirar o recurso: apague este arquivo, o <img id="cb-arvore"> e os botões cb-mandar-img e cb-guardar-img.
'use strict';

/** Posição de cada esfera (x, y) na imagem de 1000 x 1510, na ordem de CB_SEPHIROT. Direita = pilar da misericórdia, esquerda = da severidade. */
const CAB_POS = [[500, 265], [770, 405], [230, 405], [770, 685], [230, 685], [500, 775], [770, 965], [230, 965], [500, 1135], [500, 1335]];
const CAB_COR = ['#f4efe0', '#9fb4e8', '#7a7a8c', '#6aa5e0', '#e0694f', '#e6c75a', '#6fae6a', '#e29a4f', '#b99cf0', '#a98c5a'];

function cabDescricao(destaque) {
  const nomes = (destaque || []).map((i) => CB_SEPHIROT[i][0]);
  return 'Desenho da Árvore da Vida, com dez esferas ligadas por vinte e dois caminhos.' + (nomes.length ? ' Em destaque: ' + nomes.join(', ') + '.' : '') + ' Os detalhes estão no texto.';
}

async function cabArvore(cv, destaque) {
  await snrFontes();
  const W = 1000, H = 1510; cv.width = W; cv.height = H;
  const c = cv.getContext('2d'); snrFundo(c, W, H, true);
  const dest = destaque || [];
  snrTexto(c, 'ÁRVORE DA VIDA', W / 2, 70, '700 46px Cinzel', SNR_OURO);
  snrTexto(c, 'dez esferas · vinte e dois caminhos', W / 2, 118, 'italic 24px "Cormorant Garamond"', '#cfc3ee');
  // pilares
  [['Severidade', 230], ['Equilíbrio', 500], ['Misericórdia', 770]].forEach(([n, x]) => snrTexto(c, n.toUpperCase(), x, 172, '600 16px Cinzel', '#9d93c4'));
  // caminhos
  const liga = dest.length === 2 ? CB_CAMINHOS.find((k) => (k[5] === dest[0] && k[6] === dest[1]) || (k[5] === dest[1] && k[6] === dest[0])) : null;
  CB_CAMINHOS.forEach((k) => {
    const [x1, y1] = CAB_POS[k[5]], [x2, y2] = CAB_POS[k[6]], forte = k === liga;
    c.strokeStyle = forte ? '#fff3c4' : SNR_OURO + '88'; c.lineWidth = forte ? 6 : 2; c.beginPath(); c.moveTo(x1, y1); c.lineTo(x2, y2); c.stroke();
    const mx = (x1 + x2) / 2, my = (y1 + y2) / 2;
    c.beginPath(); c.arc(mx, my, 17, 0, 7); c.fillStyle = '#1a1230'; c.fill(); c.strokeStyle = forte ? '#fff3c4' : SNR_OURO + '99'; c.lineWidth = 1.5; c.stroke();
    snrTexto(c, String(k[0]), mx, my + 1, '600 15px AnimaAstro', forte ? '#fff3c4' : '#f1dc8a');
  });
  // esferas
  CB_SEPHIROT.forEach((s, i) => {
    const [x, y] = CAB_POS[i], R = 66, em = dest.indexOf(i) >= 0;
    if (em) { c.shadowColor = SNR_OURO; c.shadowBlur = 40; }
    const g = c.createRadialGradient(x - 20, y - 24, 6, x, y, R); g.addColorStop(0, '#fff'); g.addColorStop(0.35, CAB_COR[i]); g.addColorStop(1, '#1a1230');
    c.beginPath(); c.arc(x, y, R, 0, 7); c.fillStyle = g; c.fill(); c.shadowBlur = 0;
    c.strokeStyle = em ? '#fff3c4' : SNR_OURO; c.lineWidth = em ? 6 : 2.5; c.stroke();
    snrTexto(c, String(i + 1), x, y - 14, '700 34px Cinzel', '#140e24');
    snrTexto(c, s[0], x, y + 22, '700 19px Cinzel', '#140e24');
    snrTexto(c, s[1], x, y + R + 24, '22px "Cormorant Garamond"', em ? '#fff3c4' : '#e9e2ff');
  });
  snrTexto(c, 'Ânima', W / 2, H - 50, '600 24px Cinzel', '#8f82b8');
}
