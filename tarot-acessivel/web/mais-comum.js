// Mais oráculos: parte comum (consultas guardadas, imagem, PDF). Carregado depois de app.js e material.js.
// Usa: $, A, falar, guardar, guardado, aleatorio, montarPdf, jpegDoCanvas, base64De (material.js), TAMANHOS.
// Cada oráculo (mais-lista.js) se registra com MAIS.push({ id, nome, resumo, aviso, campo, seletor, acoes, desenhar, livreto }).
//   acoes: [{ id, rotulo, fazer(ctx) }]; ctx = { pergunta, campo, selecao }; fazer devolve { titulo, partes, dados, legenda? } ou null.
//   desenhar(c, W, H, r): arte na área W x H (o resto da imagem é moldura, nome e legenda).
//   livreto(): [{ titulo, linhas: [texto, ...] }] para o PDF de estudo.
'use strict';

const MAIS = [];
const MAIS_MAX = 100;
const maisChave = (id) => 'tarot.mais.' + id;
const maisConsultas = (id) => guardado(maisChave(id), []);
function maisGuardarConsulta(id, c) { const l = maisConsultas(id); l.unshift(c); guardar(maisChave(id), l.slice(0, MAIS_MAX)); }
function maisApagarConsulta(id, i) { const l = maisConsultas(id); l.splice(i, 1); guardar(maisChave(id), l); }

/** n itens distintos de 0 a total-1, sorteio sem viés. */
function maisSortear(total, n) {
  const ids = Array.from({ length: total }, (_, i) => i);
  for (let i = ids.length - 1; i > 0; i--) { const j = aleatorio(i + 1); [ids[i], ids[j]] = [ids[j], ids[i]]; }
  return ids.slice(0, n);
}
const maisSemAcento = (s) => String(s).normalize('NFD').replace(/[̀-ͯ]/g, '').toLowerCase();
const maisDataCurta = (iso) => { const d = new Date(iso); return d.toLocaleDateString('pt-BR') + ', ' + d.toLocaleTimeString('pt-BR', { hour: '2-digit', minute: '2-digit' }); };
const maisNomeArquivo = (nome, iso) => 'Ânima - ' + nome + ' - ' + (iso || new Date().toISOString()).slice(0, 10);
/** Camada de texto do PDF só aceita Latin-1: letras como ō viram a letra simples. */
const maisTextoPlano = (s) => Array.from(s).map((ch) => (ch.codePointAt(0) > 255 && !WIN_ANSI[ch] ? ch.normalize('NFD')[0] : ch)).join('');
const maisFim = (s) => (/[.!?]$/.test(s) ? s : s + '.');

/** Texto corrido de uma consulta (fala, mandar texto e PDF). */
function maisTexto(def, r) {
  const t = [];
  if (r.pergunta) t.push('Pergunta: ' + maisFim(r.pergunta));
  t.push(maisFim(r.titulo));
  r.partes.forEach((p) => t.push(p));
  return t;
}

// ---------------------------------------------------------------- texto em canvas
function maisQuebrar(ctx, texto, larg) {
  const linhas = [];
  for (const par of String(texto).split('\n')) {
    let atual = '';
    for (const p of par.split(/\s+/).filter(Boolean)) {
      const t = atual ? atual + ' ' + p : p;
      if (atual && ctx.measureText(t).width > larg) { linhas.push(atual); atual = p; } else atual = t;
    }
    linhas.push(atual);
  }
  return linhas;
}
/** Escreve texto centrado e quebrado; devolve o y depois da última linha. */
function maisTextoCentro(c, texto, x, y, larg, px, passo, maxLinhas) {
  let l = maisQuebrar(c, texto, larg);
  if (maxLinhas && l.length > maxLinhas) l = l.slice(0, maxLinhas);
  l.forEach((s, i) => c.fillText(s, x, y + i * passo));
  return y + l.length * passo;
}

// ---------------------------------------------------------------- imagem (só visual; o texto diz tudo)
function maisDesenhar(cv, def, r) {
  const W = 900, H = 1200;
  cv.width = W; cv.height = H;
  const c = cv.getContext('2d');
  const g = c.createLinearGradient(0, 0, 0, H); g.addColorStop(0, '#241a3d'); g.addColorStop(1, '#140e24');
  c.fillStyle = g; c.fillRect(0, 0, W, H);
  c.strokeStyle = '#d4af37'; c.lineWidth = 4; c.strokeRect(18, 18, W - 36, H - 36);
  c.strokeStyle = 'rgba(212,175,55,0.45)'; c.lineWidth = 1.5; c.strokeRect(34, 34, W - 68, H - 68);
  c.textAlign = 'center'; c.textBaseline = 'alphabetic';
  c.fillStyle = '#d4af37'; c.font = 'bold 44px sans-serif'; c.fillText(def.nome, W / 2, 98);
  c.save(); c.translate(0, 130); c.beginPath(); c.rect(40, 0, W - 80, 760); c.clip();
  try { def.desenhar(c, W, 760, r); } catch (e) { /* a arte é só enfeite */ }
  c.restore();
  c.fillStyle = '#f6eedc'; c.font = 'bold 40px sans-serif';
  const fim = maisTextoCentro(c, r.legenda || r.titulo, W / 2, 950, W - 140, 40, 54, 3);
  c.fillStyle = '#d4af37'; c.font = '28px sans-serif';
  c.fillText(maisDataCurta(r.data || new Date().toISOString()), W / 2, Math.min(H - 70, fim + 40));
}

// ---------------------------------------------------------------- PDF
const MAIS_PAG = { W: 1654, H: 2339, M: 130, FUNDO: '#fbf7ee', TEXTO: '#2a2236', DESTAQUE: '#8a6d1a', SUAVE: '#7a6a8a' };

/** Blocos: {t:'h1'|'h2'|'p'|'peq', s} {t:'img', cv} {t:'linhas', n} {t:'sep'} {t:'quebra'}. Devolve as folhas para montarPdf. */
async function maisPaginar(blocos, opc) {
  opc = opc || {};
  const { W, H, M } = MAIS_PAG, LARG = W - 2 * M, BASE = H - 190;
  const paginas = [];
  let cv, ctx, y, textos;
  const nova = () => {
    cv = document.createElement('canvas'); cv.width = W; cv.height = H; ctx = cv.getContext('2d');
    ctx.fillStyle = MAIS_PAG.FUNDO; ctx.fillRect(0, 0, W, H);
    ctx.strokeStyle = '#d9c9a0'; ctx.lineWidth = 3; ctx.strokeRect(50, 50, W - 100, H - 100);
    textos = []; paginas.push({ cv, textos }); y = M;
  };
  const ESTILO = { h1: [78, 'bold', MAIS_PAG.DESTAQUE, 1.3], h2: [54, 'bold', MAIS_PAG.TEXTO, 1.3], p: [40, '', MAIS_PAG.TEXTO, 1.45], peq: [32, '', MAIS_PAG.SUAVE, 1.4] };
  const escrever = (s, k) => {
    const [px, peso, cor, f] = ESTILO[k], passo = Math.round(px * f);
    const f2 = () => { ctx.font = (peso ? peso + ' ' : '') + px + 'px sans-serif'; ctx.fillStyle = cor; ctx.textAlign = 'left'; };
    f2();
    for (const l of maisQuebrar(ctx, s, LARG)) {
      if (y + passo > BASE) { nova(); f2(); }
      y += passo; ctx.fillText(l, M, y - Math.round(passo * 0.28)); textos.push({ txt: maisTextoPlano(l), px, x: M, y: y - Math.round(passo * 0.28) });
    }
  };
  nova();
  for (const b of blocos) {
    if (b.t === 'quebra') { if (y > M + 5) nova(); }
    else if (b.t === 'sep') y += 40;
    else if (b.t === 'img') {
      const w = b.w || 760, h = Math.round(b.cv.height * w / b.cv.width);
      if (y + h > BASE) nova();
      ctx.drawImage(b.cv, (W - w) / 2, y, w, h); y += h + 40;
    } else if (b.t === 'linhas') {
      for (let i = 0; i < b.n; i++) {
        if (y + 90 > BASE) nova();
        y += 90; ctx.strokeStyle = '#cdbf9a'; ctx.lineWidth = 2; ctx.beginPath(); ctx.moveTo(M, y); ctx.lineTo(W - M, y); ctx.stroke();
      }
      y += 30;
    } else { if (b.t === 'h1' || b.t === 'h2') y += 24; escrever(b.s, b.t); y += b.t === 'p' ? 18 : 8; }
  }
  if (opc.rodape) {
    paginas.forEach((p, i) => {
      const rod = opc.rodape(i + 1, paginas.length);
      if (!rod) return;
      const c2 = p.cv.getContext('2d');
      c2.font = '30px sans-serif'; c2.fillStyle = MAIS_PAG.SUAVE; c2.textAlign = 'left'; c2.textBaseline = 'alphabetic';
      const x = W / 2 - c2.measureText(rod).width / 2;
      c2.fillText(rod, x, H - 90); p.textos.push({ txt: rod, px: 30, x, y: H - 90 });
    });
  }
  const folhas = [];
  for (const p of paginas) folhas.push({ bytes: await jpegDoCanvas(p.cv), w: W, h: H, textos: p.textos });
  return folhas;
}

let maisOcupado = false;
async function maisFazerPdf(nome, blocos, acao, opc) {
  opc = Object.assign(typeof arqOpcoesPdf === 'function' ? arqOpcoesPdf() : {}, opc || {});
  if (maisOcupado) { falar('Ainda montando o PDF anterior.'); return; }
  maisOcupado = true;
  try {
    falar('Montando o PDF. Pode levar alguns segundos.', true);
    const fecho = opc.fecho && opc.fecho.length ? [{ t: 'sep' }].concat(opc.fecho) : [];
    const folhas = await maisPaginar(blocos.concat(fecho), opc);
    const pdf = montarPdf(folhas, { nome, autor: opc.autor, estilo: { pagina: 'a4' } });
    if (!A.pdfComecar(nome)) throw new Error('o celular não abriu o arquivo');
    const PEDACO = 3 * 262144;
    for (let i = 0; i < pdf.length; i += PEDACO) {
      if (!A.pdfParte(base64De(pdf.subarray(i, i + PEDACO)))) throw new Error('o celular não gravou o arquivo');
    }
    window.__pdfInfo = { folhas: folhas.length, bytes: pdf.length, nome };
    A.pdfFim(acao);
    if (acao === 'guardar') falar('PDF de ' + folhas.length + (folhas.length === 1 ? ' folha' : ' folhas') + ' pronto. Guardando.');
  } catch (e) { falar('Não consegui montar o PDF: ' + e.message, true); }
  maisOcupado = false;
}

function maisBlocosConsulta(def, r, comTitulo) {
  const cv = document.createElement('canvas'); maisDesenhar(cv, def, r);
  const b = [];
  if (comTitulo) b.push({ t: 'h1', s: def.nome }, { t: 'peq', s: maisDataCurta(r.data) });
  else b.push({ t: 'h2', s: def.nome + ', ' + maisDataCurta(r.data) });
  if (r.pergunta) b.push({ t: 'p', s: 'Pergunta: ' + r.pergunta });
  b.push({ t: 'img', cv }, { t: 'h2', s: r.titulo });
  r.partes.forEach((p) => b.push({ t: 'p', s: p }));
  b.push({ t: 'sep' }, { t: 'p', s: 'Minhas anotações:' }, { t: 'linhas', n: 6 });
  return b;
}
function maisBlocosLivreto(def) {
  const b = [{ t: 'h1', s: def.nome }, { t: 'p', s: def.resumo }];
  if (def.aviso) b.push({ t: 'peq', s: def.aviso });
  def.livreto().forEach((s) => { b.push({ t: 'h2', s: s.titulo }); s.linhas.forEach((l) => b.push({ t: 'p', s: l })); });
  return b;
}
