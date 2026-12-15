// Mais oráculos: os nove oráculos de tela própria. Dados nos arquivos *-dados.js. Registro, imagem e PDF vêm de mais-comum.js.
'use strict';

const mlNum = ['', 'um', 'dois', 'três', 'quatro', 'cinco', 'seis'];
const mlOrdem = (a) => a.join(', ').replace(/, ([^,]*)$/, ' e $1');

// ---------------------------------------------------------------- desenhos pequenos
function mlDisco(c, x, y, r, cor, borda) {
  c.beginPath(); c.arc(x, y, r, 0, Math.PI * 2); c.fillStyle = cor; c.fill();
  if (borda) { c.strokeStyle = borda; c.lineWidth = 3; c.stroke(); }
}
function mlRetArred(c, x, y, w, h, r) {
  c.beginPath(); c.moveTo(x + r, y); c.lineTo(x + w - r, y); c.arcTo(x + w, y, x + w, y + r, r); c.lineTo(x + w, y + h - r); c.arcTo(x + w, y + h, x + w - r, y + h, r);
  c.lineTo(x + r, y + h); c.arcTo(x, y + h, x, y + h - r, r); c.lineTo(x, y + r); c.arcTo(x, y, x + r, y, r); c.closePath();
}
function mlElipse(c, x, y, rx, ry, rot) { c.beginPath(); c.ellipse(x, y, rx, ry, rot || 0, 0, Math.PI * 2); c.fill(); }
function mlMotivo(c, grupo, cx, cy, s, cor) {
  c.fillStyle = cor; c.strokeStyle = cor; c.lineCap = 'round';
  if (grupo === 'pata') {
    mlElipse(c, cx, cy + 0.25 * s, 0.55 * s, 0.45 * s);
    [[-0.7, -0.3], [-0.25, -0.65], [0.25, -0.65], [0.7, -0.3]].forEach(([dx, dy]) => mlElipse(c, cx + dx * s, cy + dy * s, 0.2 * s, 0.27 * s));
  } else if (grupo === 'asa') {
    for (let k = -2; k <= 2; k++) { c.save(); c.translate(cx, cy + 0.7 * s); c.rotate(k * 0.3); mlElipse(c, 0, -0.8 * s, 0.17 * s, 0.9 * s); c.restore(); }
  } else if (grupo === 'agua') {
    c.lineWidth = 0.12 * s;
    for (let r = -1; r <= 1; r++) {
      c.beginPath();
      for (let i = 0; i <= 40; i++) { const x = cx - s + (2 * s * i) / 40, y = cy + r * 0.5 * s + Math.sin((x - cx) / s * 3.2) * 0.18 * s; i ? c.lineTo(x, y) : c.moveTo(x, y); }
      c.stroke();
    }
  } else if (grupo === 'escama') {
    c.lineWidth = 0.08 * s;
    for (let row = 0; row < 4; row++) for (let col = -2; col <= 2; col++) {
      const x = cx + col * 0.64 * s + (row % 2 ? 0.32 * s : 0), y = cy - 0.7 * s + row * 0.42 * s;
      c.beginPath(); c.arc(x, y, 0.32 * s, 0, Math.PI); c.stroke();
    }
  } else {
    mlElipse(c, cx - 0.5 * s, cy - 0.3 * s, 0.5 * s, 0.75 * s, -0.5); mlElipse(c, cx + 0.5 * s, cy - 0.3 * s, 0.5 * s, 0.75 * s, 0.5);
    mlElipse(c, cx - 0.35 * s, cy + 0.5 * s, 0.3 * s, 0.45 * s, 0.4); mlElipse(c, cx + 0.35 * s, cy + 0.5 * s, 0.3 * s, 0.45 * s, -0.4);
    c.lineWidth = 0.1 * s; c.beginPath(); c.moveTo(cx, cy - 0.7 * s); c.lineTo(cx, cy + 0.9 * s); c.stroke();
  }
}

// ---------------------------------------------------------------- 1. Livro das respostas
MAIS.push({
  id: 'livro', nome: 'Livro das respostas',
  resumo: 'Pense numa pergunta, abra o livro ao acaso e leia a frase da página. São 100 frases abertas, para refletir.',
  acoes: [{ id: 'abrir', rotulo: 'Abrir o livro ao acaso', fazer: () => {
    const n = aleatorio(MAIS_LIVRO.length);
    return { titulo: 'Livro das respostas, página ' + (n + 1), partes: [MAIS_LIVRO[n]], dados: { n } };
  } }],
  desenhar(c, W, H, r) {
    c.fillStyle = '#3b2a55'; mlRetArred(c, 60, 60, W - 120, H - 120, 18); c.fill();
    c.fillStyle = '#f6eedc'; c.fillRect(90, 90, W / 2 - 96, H - 180); c.fillRect(W / 2 + 6, 90, W / 2 - 96, H - 180);
    c.strokeStyle = '#c8b98f'; c.lineWidth = 2;
    for (let i = 0; i < 9; i++) { const y = 180 + i * 52; c.beginPath(); c.moveTo(130, y); c.lineTo(W / 2 - 40, y); c.stroke(); }
    c.fillStyle = '#7a6a8a'; c.font = '28px serif'; c.textAlign = 'center'; c.fillText(String(r.dados.n * 2 + 1), W / 2 - 70, H - 115); c.fillText(String(r.dados.n * 2 + 2), W / 2 + 70, H - 115);
    c.fillStyle = '#2a2236'; c.font = 'italic 40px serif';
    maisTextoCentro(c, r.partes[0], W * 0.75 - 2, 280, W / 2 - 150, 40, 56, 9);
  },
  livreto: () => [{ titulo: 'As 100 frases', linhas: MAIS_LIVRO.map((f, i) => (i + 1) + '. ' + f) }]
});

// ---------------------------------------------------------------- 2. Omikuji
MAIS.push({
  id: 'omikuji', nome: 'Omikuji, sorte japonesa',
  resumo: 'Papel de sorte como nos templos do Japão: um grau de sorte e um conselho para seis assuntos. Os graus bons saem mais.',
  aviso: 'No Japão, quem tira uma sorte difícil costuma amarrar o papel num galho do templo, para deixá-la lá. Aqui, leia e deixe ir. ' + MAIS_AVISO,
  acoes: [{ id: 'tirar', rotulo: 'Tirar o papel da sorte', fazer: () => {
    const soma = MAIS_OMI_GRAUS.reduce((a, g) => a + g[4], 0);
    let k = aleatorio(soma), gi = 0;
    for (; gi < MAIS_OMI_GRAUS.length; gi++) { if (k < MAIS_OMI_GRAUS[gi][4]) break; k -= MAIS_OMI_GRAUS[gi][4]; }
    const g = MAIS_OMI_GRAUS[gi];
    const partes = [g[5]].concat(MAIS_OMI_TEMAS.map((t) => t[0] + ': ' + t[1][g[3]]));
    if (g[3] === 2) partes.push('Tradição: no Japão, quem tira uma sorte difícil deixa o papel preso num galho do templo. Aqui, leia e deixe ir.');
    return { titulo: 'Omikuji: ' + g[1] + ', ' + g[2], partes, dados: { g: gi } };
  } }],
  desenhar(c, W, H, r) {
    const g = MAIS_OMI_GRAUS[r.dados.g];
    c.fillStyle = '#f6eedc'; c.fillRect(W / 2 - 190, 10, 380, H - 20);
    c.strokeStyle = '#a93226'; c.lineWidth = 6; c.strokeRect(W / 2 - 176, 24, 352, H - 48);
    c.fillStyle = '#2a2236'; c.textAlign = 'center'; c.font = 'bold 150px serif';
    const kanji = Array.from(g[0]);
    kanji.forEach((k, i) => c.fillText(k, W / 2, 190 + i * 160));
    c.font = 'bold 40px sans-serif'; c.fillText(g[1], W / 2, 190 + kanji.length * 160 + 40);
    c.font = '30px sans-serif'; c.fillStyle = '#7a6a8a'; c.fillText(g[2], W / 2, H - 70);
    mlDisco(c, W / 2 + 120, 80, 36, '#a93226');
  },
  livreto: () => [
    { titulo: 'Os 12 graus de sorte', linhas: MAIS_OMI_GRAUS.map((g) => g[1] + ', ' + g[2] + ': ' + g[5]) },
    { titulo: 'Os 6 assuntos', linhas: MAIS_OMI_TEMAS.map((t) => t[0] + '. Quando a sorte é boa: ' + t[1][0] + ' Média: ' + t[1][1] + ' Difícil: ' + t[1][2]) }
  ]
});

// ---------------------------------------------------------------- 3. Astragalomancia
function mlOsso(c, x, y, v) {
  c.fillStyle = '#efe4c8'; mlRetArred(c, x, y, 150, 230, 40); c.fill();
  c.strokeStyle = '#8a6d3a'; c.lineWidth = 5; c.stroke();
  const pos = { 1: [[0.5, 0.5]], 3: [[0.25, 0.2], [0.5, 0.5], [0.75, 0.8]], 4: [[0.28, 0.25], [0.72, 0.25], [0.28, 0.75], [0.72, 0.75]], 6: [[0.28, 0.2], [0.72, 0.2], [0.28, 0.5], [0.72, 0.5], [0.28, 0.8], [0.72, 0.8]] }[v];
  pos.forEach(([px, py]) => mlDisco(c, x + px * 150, y + py * 230, 15, '#4a3a22'));
}
MAIS.push({
  id: 'astragalo', nome: 'Astragalomancia, ossos',
  resumo: 'Quatro ossinhos, como nos jogos antigos. Cada osso cai numa de quatro faces: um, três, quatro ou seis. As 35 combinações têm uma leitura.',
  acoes: [{ id: 'jogar', rotulo: 'Jogar os quatro ossos', fazer: () => {
    const f = [0, 0, 0, 0].map(() => MAIS_OSSOS_FACES[aleatorio(4)]).sort((a, b) => a - b);
    return { titulo: 'Ossos: ' + mlOrdem(f.map((v) => mlNum[v])), partes: [MAIS_OSSOS[f.join('')]], dados: { f } };
  } }],
  desenhar(c, W, H, r) {
    r.dados.f.forEach((v, i) => mlOsso(c, 90 + (i % 2) * 330, 80 + Math.floor(i / 2) * 330, v));
  },
  livreto: () => [{ titulo: 'As quatro faces', linhas: ['Um: começo ou solidão.', 'Três: movimento.', 'Quatro: firmeza.', 'Seis: plenitude.'] },
    { titulo: 'As 35 combinações', linhas: Object.keys(MAIS_OSSOS).map((k) => mlOrdem(k.split('').map((d) => mlNum[+d])) + ': ' + MAIS_OSSOS[k]) }]
});

// ---------------------------------------------------------------- 4. Chakras
const MLE = ['em equilíbrio', 'em excesso', 'em falta'];
MAIS.push({
  id: 'chakras', nome: 'Chakras',
  resumo: 'Os sete centros de energia, como símbolos para refletir sobre corpo, emoção e vida. Não é diagnóstico nem tratamento.',
  acoes: [
    { id: 'um', rotulo: 'Sortear um chakra', fazer: () => {
      const i = aleatorio(7), k = MAIS_CHAKRAS[i];
      return { titulo: 'Chakra ' + k[0] + ', ' + k[1], partes: ['Fica ' + k[2] + ', cor ' + (['vermelha', 'laranja', 'amarela', 'verde', 'azul', 'índigo', 'violeta'][i]) + '. Tema: ' + k[4] + '.',
        'Em equilíbrio: ' + k[5], 'Em excesso: ' + k[6], 'Em falta: ' + k[7], 'Para praticar: ' + k[8]], dados: { i, e: null } };
    } },
    { id: 'sete', rotulo: 'Leitura dos sete chakras', fazer: () => {
      const e = MAIS_CHAKRAS.map(() => [0, 0, 1, 2][aleatorio(4)]);
      const partes = MAIS_CHAKRAS.map((k, i) => k[0] + ', ' + MLE[e[i]] + '. ' + k[5 + e[i]]);
      const pede = e.map((v, i) => (v ? i : -1)).filter((i) => i >= 0);
      const foco = pede.length ? pede[aleatorio(pede.length)] : 0;
      partes.push(pede.length ? 'Para praticar, no ' + MAIS_CHAKRAS[foco][0] + ': ' + MAIS_CHAKRAS[foco][8] : 'Todos em equilíbrio hoje. Agradeça e mantenha o que faz bem.');
      return { titulo: 'Os sete chakras', partes, dados: { i: null, e } };
    } }
  ],
  desenhar(c, W, H, r) {
    const { i: sel, e } = r.dados;
    for (let k = 6; k >= 0; k--) {
      const y = 60 + (6 - k) * 105, apagado = sel !== null && sel !== k;
      c.globalAlpha = apagado ? 0.25 : 1;
      mlDisco(c, 230, y, 44, MAIS_CHAKRAS[k][3], e && e[k] === 1 ? '#fff' : '#f6eedc');
      if (e && e[k] === 2) mlDisco(c, 230, y, 26, '#241a3d');
      c.fillStyle = '#f6eedc'; c.textAlign = 'left'; c.font = 'bold 36px sans-serif'; c.fillText(MAIS_CHAKRAS[k][0], 310, y + 4);
      c.font = '28px sans-serif'; c.fillStyle = '#d4af37';
      c.fillText(e ? MLE[e[k]] : MAIS_CHAKRAS[k][1], 310, y + 40);
    }
    c.globalAlpha = 1;
  },
  livreto: () => MAIS_CHAKRAS.map((k) => ({ titulo: k[0] + ' (' + k[1] + ')', linhas: ['Fica ' + k[2] + '. Tema: ' + k[4] + '.', 'Em equilíbrio: ' + k[5], 'Em excesso: ' + k[6], 'Em falta: ' + k[7], 'Para praticar: ' + k[8]] }))
});

// ---------------------------------------------------------------- 5. Animais de poder
const mlPool = (sel) => MAIS_ANIMAIS.map((a, i) => i).filter((i) => sel !== 'brasil' || MAIS_ANIMAIS[i][1] === 'Brasil');
MAIS.push({
  id: 'animais', nome: 'Animais de poder',
  resumo: 'Animais como símbolos: um traz o dom, o desafio e o conselho; três mostram o guia, o desafio e o dom. Escolha só os do Brasil ou todos.',
  seletor: { id: 'origem', rotulo: 'Animais', opcoes: [['brasil', 'Só os animais do Brasil'], ['todos', 'Todos os animais (Brasil e mundo)']] },
  acoes: [
    { id: 'um', rotulo: 'Sortear um animal', fazer: (x) => {
      const p = mlPool(x.selecao), i = p[aleatorio(p.length)], a = MAIS_ANIMAIS[i];
      return { titulo: 'Animal de poder: ' + a[0], partes: ['Dom: ' + a[4], 'Desafio: ' + a[5], 'Conselho: ' + a[6]], dados: { idx: [i] } };
    } },
    { id: 'tres', rotulo: 'Três animais: guia, desafio e dom', fazer: (x) => {
      const p = mlPool(x.selecao), s = maisSortear(p.length, 3).map((k) => p[k]), A3 = s.map((i) => MAIS_ANIMAIS[i]);
      return { titulo: 'Três animais: ' + mlOrdem(A3.map((a) => a[0])), partes: ['Guia, ' + A3[0][0] + ': ' + A3[0][6], 'Desafio, ' + A3[1][0] + ': ' + A3[1][5], 'Dom, ' + A3[2][0] + ': ' + A3[2][4]], dados: { idx: s } };
    } }
  ],
  desenhar(c, W, H, r) {
    const idx = r.dados.idx, n = idx.length, alt = H / n, papeis = n === 1 ? [''] : ['Guia', 'Desafio', 'Dom'];
    idx.forEach((i, k) => {
      const a = MAIS_ANIMAIS[i], cy = alt * k + alt / 2, s = Math.min(alt * 0.32, 170);
      mlDisco(c, 200, cy, s * 1.25, 'rgba(255,255,255,0.08)');
      mlMotivo(c, a[2], 200, cy, s, a[3]);
      c.fillStyle = '#f6eedc'; c.textAlign = 'left'; c.font = 'bold ' + (n === 1 ? 54 : 42) + 'px sans-serif';
      if (papeis[k]) { c.fillStyle = '#d4af37'; c.font = '30px sans-serif'; c.fillText(papeis[k], 410, cy - 30); c.fillStyle = '#f6eedc'; c.font = 'bold 42px sans-serif'; }
      maisTextoCentro(c, a[0], 410, cy + 20, W - 450, 42, 52, 2);
      c.font = '28px sans-serif'; c.fillStyle = '#d4af37'; c.fillText(a[1] === 'Brasil' ? 'do Brasil' : 'do mundo', 410, cy + (n === 1 ? 110 : 90));
    });
  },
  livreto: () => [{ titulo: 'Animais do Brasil', linhas: [] }, { titulo: 'Animais do mundo', linhas: [] }].map((s, k) => {
    s.linhas = MAIS_ANIMAIS.filter((a) => a[1] === (k ? 'Mundo' : 'Brasil')).map((a) => a[0] + '. Dom: ' + a[4] + ' Desafio: ' + a[5] + ' Conselho: ' + a[6]); return s;
  })
});

// ---------------------------------------------------------------- 6. Cartas de afirmação
MAIS.push({
  id: 'afirmacao', nome: 'Cartas de afirmação',
  resumo: 'Uma frase curta no presente, para repetir ou escrever. Escolha um tema ou deixe ao acaso. São 40 frases em 8 temas.',
  seletor: { id: 'tema', rotulo: 'Tema', opcoes: [['acaso', 'Ao acaso']].concat(MAIS_AFIRMACOES.map((t, i) => [String(i), t[0]])) },
  acoes: [{ id: 'tirar', rotulo: 'Tirar uma afirmação', fazer: (x) => {
    const t = x.selecao === 'acaso' || x.selecao === '' ? aleatorio(MAIS_AFIRMACOES.length) : +x.selecao, f = aleatorio(5);
    return { titulo: 'Afirmação, ' + MAIS_AFIRMACOES[t][0], partes: [MAIS_AFIRMACOES[t][1][f]], dados: { t, f }, legenda: MAIS_AFIRMACOES[t][0] };
  } }],
  desenhar(c, W, H, r) {
    const tema = MAIS_AFIRMACOES[r.dados.t];
    c.strokeStyle = 'rgba(212,175,55,0.5)'; c.lineWidth = 3;
    for (let k = 0; k < 3; k++) { c.beginPath(); c.arc(W / 2, 120, 50 + k * 22, 0, Math.PI * 2); c.stroke(); }
    c.fillStyle = '#d4af37'; c.textAlign = 'center'; c.font = '34px sans-serif'; c.fillText(tema[0].toUpperCase(), W / 2, 260);
    c.fillStyle = '#f6eedc'; c.font = 'italic 56px serif'; maisTextoCentro(c, tema[1][r.dados.f], W / 2, 360, W - 180, 56, 76, 6);
  },
  livreto: () => MAIS_AFIRMACOES.map((t) => ({ titulo: t[0], linhas: t[1] }))
});

// ---------------------------------------------------------------- 7. Litomancia
MAIS.push({
  id: 'litomancia', nome: 'Litomancia, pedras',
  resumo: 'Doze pedras e doze casas da vida. A pedra que cai numa casa une o recado da pedra à pergunta daquela casa. Pedras são símbolos, sem poder de cura nem de previsão.',
  acoes: [
    { id: 'tres', rotulo: 'Lançar três pedras', fazer: () => mlLance(3) },
    { id: 'uma', rotulo: 'Lançar uma pedra', fazer: () => mlLance(1) }
  ],
  desenhar(c, W, H, r) {
    const cx = W / 2, cy = H / 2, R = 340;
    for (let k = 0; k < 12; k++) {
      const a0 = (-90 + 30 * k) * Math.PI / 180, a1 = (-90 + 30 * (k + 1)) * Math.PI / 180;
      c.beginPath(); c.moveTo(cx, cy); c.arc(cx, cy, R, a0, a1); c.closePath();
      c.fillStyle = k % 2 ? 'rgba(255,255,255,0.06)' : 'rgba(255,255,255,0.12)'; c.fill(); c.strokeStyle = 'rgba(212,175,55,0.5)'; c.lineWidth = 2; c.stroke();
      const am = (a0 + a1) / 2;
      c.fillStyle = '#d4af37'; c.font = '30px sans-serif'; c.textAlign = 'center'; c.textBaseline = 'middle';
      c.fillText(String(k + 1), cx + Math.cos(am) * (R - 34), cy + Math.sin(am) * (R - 34));
    }
    r.dados.p.forEach((p, k) => {
      const am = (-90 + 30 * (r.dados.c[k] + 0.5)) * Math.PI / 180, rr = 215 + (k % 2) * 30;
      mlDisco(c, cx + Math.cos(am) * rr, cy + Math.sin(am) * rr, 34, MAIS_PEDRAS[p][1], '#f6eedc');
    });
    c.textBaseline = 'alphabetic';
  },
  livreto: () => [
    { titulo: 'As 12 pedras', linhas: MAIS_PEDRAS.map((p) => p[0] + ', pedra de ' + p[2] + '. ' + p[3]) },
    { titulo: 'As 12 casas', linhas: MAIS_CASAS.map((h, i) => 'Casa ' + (i + 1) + ', ' + h[0] + '. ' + h[1]) }
  ]
});
function mlLance(n) {
  const p = maisSortear(MAIS_PEDRAS.length, n), h = maisSortear(MAIS_CASAS.length, n);
  const partes = p.map((pi, k) => MAIS_PEDRAS[pi][0] + ', pedra de ' + MAIS_PEDRAS[pi][2] + ', caiu na casa ' + (h[k] + 1) + ', ' + MAIS_CASAS[h[k]][0] + '. ' + MAIS_PEDRAS[pi][3] + ' Pergunta da casa: ' + MAIS_CASAS[h[k]][1]);
  return { titulo: 'Litomancia: ' + mlOrdem(p.map((pi) => MAIS_PEDRAS[pi][0])), partes, dados: { p, c: h } };
}

// ---------------------------------------------------------------- 8. Oráculo por palavra
function mlHash(s) { let h = 2166136261; for (let i = 0; i < s.length; i++) { h ^= s.charCodeAt(i); h = Math.imul(h, 16777619) >>> 0; } return h >>> 0; }
MAIS.push({
  id: 'palavra', nome: 'Oráculo por palavra',
  resumo: 'Escreva uma palavra, a que preocupa ou a que vem à cabeça. Ela vira duas camadas de leitura. A mesma palavra dá sempre a mesma leitura.',
  campo: { id: 'palavra', rotulo: 'Palavra' },
  acoes: [{ id: 'ler', rotulo: 'Ler a palavra', fazer: (x) => {
    const w = x.campo.replace(/\s+/g, ' ').trim();
    if (!w) { falar('Escreva uma palavra primeiro.', true); return null; }
    const h = mlHash(maisSemAcento(w)), n = MAIS_PALAVRAS.length;
    const i1 = h % n; let i2 = (Math.imul(h ^ (h >>> 13), 2654435761) >>> 0) % n; if (i2 === i1) i2 = (i2 + 1) % n;
    const letras = Array.from(w).filter((ch) => /\p{L}/u.test(ch)).length;
    return { titulo: 'Oráculo por palavra: ' + w, partes: ['A palavra ' + w + ' tem ' + letras + (letras === 1 ? ' letra.' : ' letras.'),
      'Primeira camada, ' + MAIS_PALAVRAS[i1][0] + ': ' + MAIS_PALAVRAS[i1][1], 'Segunda camada, ' + MAIS_PALAVRAS[i2][0] + ': ' + MAIS_PALAVRAS[i2][1]], dados: { w, i1, i2 } };
  } }],
  desenhar(c, W, H, r) {
    c.textAlign = 'center'; c.fillStyle = '#f6eedc'; c.font = 'bold 96px serif';
    maisTextoCentro(c, r.dados.w, W / 2, 230, W - 160, 96, 110, 3);
    c.strokeStyle = '#d4af37'; c.lineWidth = 3; c.beginPath(); c.moveTo(W / 2 - 160, 440); c.lineTo(W / 2 + 160, 440); c.stroke();
    c.fillStyle = '#d4af37'; c.font = '44px sans-serif';
    c.fillText(MAIS_PALAVRAS[r.dados.i1][0], W / 2, 540); c.fillText(MAIS_PALAVRAS[r.dados.i2][0], W / 2, 620);
  },
  livreto: () => [{ titulo: 'Os 60 temas', linhas: MAIS_PALAVRAS.map((t) => t[0] + ': ' + t[1]) }]
});

// ---------------------------------------------------------------- 9. Varetas chinesas
MAIS.push({
  id: 'varetas', nome: 'Varetas chinesas, kau cim',
  resumo: 'Cem varetas numeradas num tubo, cada uma com um poema curto. Aqui são poemas próprios do Ânima, no estilo do kau cim. Pense na pergunta, sacuda o tubo e tire uma vareta.',
  acoes: [{ id: 'tirar', rotulo: 'Sacudir o tubo e tirar uma vareta', fazer: () => {
    const n = aleatorio(MAIS_VARETAS.length), v = MAIS_VARETAS[n];
    return { titulo: 'Varetas chinesas, número ' + (n + 1) + ': ' + v[0], partes: ['Sorte: ' + v[1].toLowerCase() + '.', v[2], v[3], v[4], 'Conselho: ' + v[5]], dados: { n }, legenda: v[0] };
  } }],
  desenhar(c, W, H, r) {
    const n = r.dados.n, v = MAIS_VARETAS[n];
    c.fillStyle = '#b8844a'; c.fillRect(110, 40, 56, H - 80);
    mlDisco(c, 138, 110, 60, '#a93226', '#f6eedc');
    c.fillStyle = '#f6eedc'; c.textAlign = 'center'; c.font = 'bold 56px sans-serif'; c.textBaseline = 'middle'; c.fillText(String(n + 1), 138, 112); c.textBaseline = 'alphabetic';
    c.textAlign = 'left'; c.fillStyle = '#d4af37'; c.font = '30px sans-serif'; c.fillText('Sorte: ' + v[1].toLowerCase(), 240, 120);
    c.fillStyle = '#f6eedc'; c.font = 'italic 40px serif';
    let y = 200; [v[2], v[3], v[4]].forEach((l) => { y = maisTextoCentro(c, l, 240, y, W - 330, 40, 56, 4) + 26; });
    c.textAlign = 'center';
  },
  livreto: () => MAIS_VARETAS.map((v, i) => ({ titulo: (i + 1) + '. ' + v[0], linhas: ['Sorte: ' + v[1].toLowerCase() + '.', v[2] + ' ' + v[3] + ' ' + v[4], 'Conselho: ' + v[5]] }))
});
