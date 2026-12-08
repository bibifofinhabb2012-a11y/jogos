// Desenhos feitos num canvas da página: o texto na tela do vídeo (como o TextoNaTela do Android), em PNG transparente.
const CORES = { amarelo: [255, 214, 10], rosa: [255, 92, 168], azul: [64, 156, 255], verde: [60, 220, 120], laranja: [255, 140, 30], vermelho: [235, 50, 60], preto: [20, 20, 20], branco: [255, 255, 255] };
const LETRAS = {
  forte: '"Segoe UI", "Arial", sans-serif',
  classica: 'Georgia, "Times New Roman", serif',
  manuscrita: '"Segoe Script", "Comic Sans MS", cursive',
  maquina: 'Consolas, "Courier New", monospace'
};
const rgb = (c, a) => `rgba(${c[0]},${c[1]},${c[2]},${a === undefined ? 1 : a})`;
const escura = c => (c[0] * 299 + c[1] * 587 + c[2] * 114) / 1000 < 140;

/** Quebra o texto em linhas que cabem em `max` pixels (respeitando as quebras que a pessoa pôs). */
function linhas(ctx, texto, max) {
  const out = [];
  for (const par of String(texto).split('\n')) {
    const palavras = par.split(/\s+/).filter(Boolean);
    let l = '';
    for (const p of palavras) {
      const t = l ? l + ' ' + p : p;
      if (ctx.measureText(t).width <= max || !l) l = t; else { out.push(l); l = p; }
    }
    out.push(l);
  }
  return out;
}

/**
 * Prepara o desenho de um texto do vídeo. t: {texto, estilo, cor, letra, tamanho}; w, h: tamanho do vídeo.
 * Devolve {largura, altura, png(n)}: png(n) desenha só as n primeiras letras (as outras ocupam o lugar, invisíveis).
 */
function textoDoVideo(t, w, h) {
  const tam = t.tamanho || 'medio';
  const fator = tam === 'gigante' ? 0.11 : tam === 'grande' ? 0.085 : tam === 'pequeno' ? 0.045 : 0.062;
  let fonte = h * Math.min(w, h) / Math.max(w, h) * fator;
  fonte = Math.max(18, Math.min(fonte, w * 0.12));
  const cor = CORES[t.cor] || CORES.branco;
  const estilo = t.estilo || 'caixa';
  const letra = LETRAS[t.letra] || LETRAS.forte;
  const cv = document.createElement('canvas'), ctx = cv.getContext('2d');
  ctx.font = `bold ${fonte}px ${letra}`;
  const texto = String(t.texto || '');
  const ls = linhas(ctx, texto, w * 0.9);
  const lw = Math.max(1, Math.ceil(Math.max(...ls.map(l => ctx.measureText(l).width))));
  const alturaLinha = Math.ceil(fonte * 1.18);
  const pad = Math.round(fonte * (estilo === 'neon' ? 0.6 : 0.35));
  const W = lw + 2 * pad, H = ls.length * alturaLinha + 2 * pad;
  function png(n) {
    cv.width = W; cv.height = H;
    ctx.clearRect(0, 0, W, H);
    if ((estilo === 'caixa' || estilo === 'etiqueta') && (n > 0 || t.animacao !== 'digitar')) {
      ctx.fillStyle = estilo === 'etiqueta' ? rgb(cor) : 'rgba(0,0,0,0.59)';
      ctx.beginPath(); ctx.roundRect(0, 0, W, H, pad); ctx.fill();
    }
    ctx.font = `bold ${fonte}px ${letra}`;
    ctx.textAlign = 'center'; ctx.textBaseline = 'alphabetic'; ctx.lineJoin = 'round';
    let resta = n;
    ls.forEach((l, i) => {
      // quantas letras desta linha aparecem (as quebras contam como uma letra, como no texto original)
      const visivel = resta >= l.length ? l : l.slice(0, Math.max(0, resta));
      resta -= l.length + 1;
      if (!visivel) return;
      const largura = ctx.measureText(l).width;
      const x = W / 2 - largura / 2, y = pad + i * alturaLinha + fonte * 0.95;
      ctx.textAlign = 'left';
      let contorno = 0, corContorno = 'black', corLetra = rgb(cor);
      if (estilo === 'contorno') contorno = fonte * 0.14;
      else if (estilo === 'etiqueta') { corLetra = escura(cor) ? 'white' : 'black'; }
      else if (estilo === 'neon') { contorno = fonte * 0.05; corContorno = 'rgba(0,0,0,0.78)'; }
      else contorno = fonte * 0.08;
      if (contorno > 0) { ctx.lineWidth = contorno; ctx.strokeStyle = corContorno; ctx.strokeText(visivel, x, y); }
      if (estilo === 'neon') { ctx.shadowColor = rgb(cor); ctx.shadowBlur = fonte * 0.35; }
      ctx.fillStyle = corLetra; ctx.fillText(visivel, x, y);
      ctx.shadowBlur = 0;
    });
    return Buffer.from(cv.toDataURL('image/png').split(',')[1], 'base64');
  }
  return { largura: W, altura: H, letras: texto.length, png };
}

/** Uma cor lisa em PNG (fundo de cor). */
function corLisa(cor, w, h) {
  const cv = document.createElement('canvas'); cv.width = w; cv.height = h;
  const ctx = cv.getContext('2d'); ctx.fillStyle = cor || '#00a050'; ctx.fillRect(0, 0, w, h);
  return Buffer.from(cv.toDataURL('image/png').split(',')[1], 'base64');
}

module.exports = { textoDoVideo, corLisa, CORES, LETRAS };
