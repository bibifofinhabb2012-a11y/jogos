// Ânima 1.19: baralho a partir de um PDF (o de imprimir, com várias cartas por folha, ou uma carta por página).
// O Android lê o PDF (PdfBaralho.java) e diz onde estão as cartas de cada página; aqui se escolhe o jeito,
// as páginas e para quais cartas vão as imagens. A gravação usa o mesmo retorno das fotos da galeria.
'use strict';

let PDF = null; // {paginas: [{w, h, caixas: [[x0,y0,x1,y1]], linhas}]}

function abrirPdfBaralho(escolherJa) {
  PDF = null;
  ir('pdf');
  if (escolherJa) setTimeout(escolherPdfBaralho, 400);
}
function escolherPdfBaralho() {
  if (!A.pdfBaralhoEscolher) { falar('Esta versão do app não lê PDF.', true); return; }
  $('pdf-estado').textContent = 'Escolha o arquivo PDF.';
  A.pdfBaralhoEscolher();
}
PREPARAR.pdf = () => {
  const b = acharBaralho(baralhoAberto);
  $('pdf-titulo').textContent = 'Cartas de um PDF para ' + (b ? b.nome : 'o baralho');
  $('pdf-opcoes').hidden = !PDF;
  if (!PDF) $('pdf-estado').textContent = 'Nenhum arquivo escolhido ainda.';
  else atualizarPdf();
  const semFoto = b ? b.cartas.filter((c) => !temFoto(b, c)).length : 0;
  $('pdf-criar').checked = !b || !b.cartas.length || semFoto === b.cartas.length;
};
$('bd-pdf').onclick = () => abrirPdfBaralho(true);
$('pdf-escolher').onclick = escolherPdfBaralho;

window.pdfBaralhoProgresso = (n, total) => { if (total > 5) falar('Lendo a página ' + n + ' de ' + total + '.'); };
window.pdfBaralhoLido = (json, erro) => {
  if (erro) {
    if (erro === 'cancelado') { falar('Nenhum arquivo escolhido.'); return; }
    $('pdf-estado').textContent = 'Não consegui ler o PDF: ' + erro + '.';
    falar($('pdf-estado').textContent, true);
    return;
  }
  try { PDF = JSON.parse(json); } catch (e) { PDF = null; }
  if (!PDF || !PDF.paginas || !PDF.paginas.length) { falar('O PDF veio vazio.', true); return; }
  const n = PDF.paginas.length;
  // começa sugerindo: do primeiro ao último com carta; uma por página se nenhuma página tiver mais de uma
  const comCarta = PDF.paginas.map((p, i) => (p.caixas.length ? i : -1)).filter((i) => i >= 0);
  $('pdf-de').max = $('pdf-ate').max = n;
  $('pdf-de').value = comCarta.length ? comCarta[0] + 1 : 1;
  $('pdf-ate').value = comCarta.length ? comCarta[comCarta.length - 1] + 1 : n;
  $('pdf-jeito').value = 'auto';
  $('pdf-versos').value = '';
  $('pdf-opcoes').hidden = false;
  const total = PDF.paginas.reduce((s, p) => s + p.caixas.length, 0);
  const resumo = 'O PDF tem ' + n + (n === 1 ? ' página' : ' páginas') + '. Achei ' + total + (total === 1 ? ' carta' : ' cartas') +
    (comCarta.length < n ? ', em ' + comCarta.length + (comCarta.length === 1 ? ' página' : ' páginas') : '') + '.';
  atualizarPdf();
  $('pdf-estado').textContent = resumo;
  falar(resumo + ' ' + $('pdf-conta').textContent, true);
};

/** Quantas cartas cada página dá no jeito escolhido. */
function cartasDaPagina(p) {
  const j = $('pdf-jeito').value;
  if (j === 'pagina') return 1;
  if (j === 'grade') return numero('pdf-linhas', 1, 10) * numero('pdf-colunas', 1, 10);
  return p.caixas.length;
}
function numero(id, min, max) { return Math.max(min, Math.min(max, Math.round(Number($(id).value) || min))); }
function paginasEscolhidas() {
  const n = PDF.paginas.length, de = numero('pdf-de', 1, n), ate = numero('pdf-ate', de, n), v = $('pdf-versos').value;
  const lista = [];
  for (let i = de - 1; i < ate; i++) {
    if (v === 'pares' && (i + 1) % 2 === 0) continue;
    if (v === 'impares' && (i + 1) % 2 === 1) continue;
    lista.push(i);
  }
  return lista;
}
function destinoPdf(b, quantas) {
  const base = $('pdf-destino').value === 'todas' ? b.cartas : b.cartas.filter((c) => !temFoto(b, c));
  const ids = base.slice(0, quantas).map((c) => c.id);
  const novas = $('pdf-criar').checked ? Math.max(0, quantas - ids.length) : 0;
  return { ids, novas, sobram: quantas - ids.length - novas };
}
function descreverCaixas(p) {
  const n = p.caixas.length;
  if (!n) return 'nenhuma carta achada';
  if (n === 1) {
    const c = p.caixas[0];
    return (c[2] - c[0] > 0.9 && c[3] - c[1] > 0.9) ? '1 carta, a página inteira' : '1 carta';
  }
  const col = Math.round(n / (p.linhas || 1));
  return n + ' cartas' + (p.linhas > 1 && p.linhas * col === n ? ', ' + p.linhas + ' linhas de ' + col : '');
}
function atualizarPdf() {
  if (!PDF) return;
  const b = acharBaralho(baralhoAberto);
  $('pdf-grade').hidden = $('pdf-jeito').value !== 'grade';
  const pags = paginasEscolhidas();
  const quantas = pags.reduce((s, i) => s + cartasDaPagina(PDF.paginas[i]), 0);
  const d = destinoPdf(b, quantas);
  let t = 'Vão entrar ' + quantas + (quantas === 1 ? ' carta' : ' cartas') + ', de ' + pags.length + (pags.length === 1 ? ' página' : ' páginas') + '.';
  if (d.ids.length) {
    const primeira = acharCarta(b, d.ids[0]);
    t += ' A primeira vai para ' + primeira.nome + (d.ids.length > 1 ? ', a última para ' + acharCarta(b, d.ids[d.ids.length - 1]).nome : '') + '.';
  }
  if (d.novas) t += ' ' + d.novas + (d.novas === 1 ? ' carta nova vai ser criada.' : ' cartas novas vão ser criadas.');
  if (d.sobram > 0) t += ' ' + d.sobram + (d.sobram === 1 ? ' carta do PDF fica' : ' cartas do PDF ficam') + ' de fora: o baralho não tem lugar para elas.';
  const esperando = ($('pdf-destino').value === 'todas' ? b.cartas : b.cartas.filter((c) => !temFoto(b, c))).length;
  if (quantas && esperando > quantas * 1.5 && $('pdf-jeito').value === 'auto') t += ' O baralho tem ' + esperando + ' cartas esperando imagem, bem mais do que achei. Se as cartas estão encostadas umas nas outras no PDF, o app vê um bloco só: escolha Grade e diga as linhas e colunas.';
  if (!quantas) t = 'Nenhuma carta nas páginas escolhidas. Troque o jeito de achar as cartas ou as páginas.';
  $('pdf-conta').textContent = t;
  $('pdf-trazer').disabled = !quantas || !(d.ids.length + d.novas);
  const ol = $('pdf-paginas');
  ol.innerHTML = '';
  const usadas = new Set(pags);
  PDF.paginas.forEach((p, i) => {
    const li = document.createElement('li');
    li.textContent = 'Página ' + (i + 1) + ': ' + descreverCaixas(p) + (usadas.has(i) ? '' : ' (fica de fora)') + '.';
    ol.appendChild(li);
  });
}
for (const id of ['pdf-jeito', 'pdf-linhas', 'pdf-colunas', 'pdf-de', 'pdf-ate', 'pdf-versos', 'pdf-destino', 'pdf-criar']) {
  $(id).addEventListener('change', () => { atualizarPdf(); falar($('pdf-conta').textContent); });
}

$('pdf-trazer').onclick = () => {
  const b = acharBaralho(baralhoAberto);
  if (!PDF || !b) return;
  const pags = paginasEscolhidas();
  const quantas = pags.reduce((s, i) => s + cartasDaPagina(PDF.paginas[i]), 0);
  const d = destinoPdf(b, quantas);
  const ids = d.ids.slice();
  if (d.novas) {
    b.prox = Math.max(b.prox || 1, b.cartas.length + 1);
    for (let k = 0; k < d.novas; k++) {
      let id;
      do { id = 'k' + b.prox++; } while (b.cartas.some((c) => c.id === id));
      b.cartas.push({ id, nome: 'Carta ' + (b.cartas.length + 1) });
      ids.push(id);
    }
    if (!salvarBaralho(b)) return;
  }
  // trocar foto: o ajuste antigo (giro, corte) não vale para a imagem nova
  for (const id of ids) { const c = acharCarta(b, id); if (c && c.ajuste) delete c.ajuste; }
  salvarBaralho(b);
  falar('Trazendo ' + ids.length + (ids.length === 1 ? ' carta' : ' cartas') + ' do PDF. Pode levar um pouco.', true);
  A.pdfBaralhoImportar(b.id, JSON.stringify({ jeito: $('pdf-jeito').value, linhas: numero('pdf-linhas', 1, 10), colunas: numero('pdf-colunas', 1, 10), paginas: pags, cartas: ids }));
  // fotosImportadas (app.js) avisa o fim; depois volta para a tela do baralho
  const antes = window.fotosImportadas;
  window.fotosImportadas = (json, erro) => {
    window.fotosImportadas = antes;
    if (telaAtual === 'pdf') voltar();
    antes(json, erro);
  };
};
