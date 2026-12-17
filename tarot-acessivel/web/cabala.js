// Cabala, árvore da vida: tela e lógica (Ânima). Dados em cabala-dados.js.
// Carregado depois de app.js e dados.js (usa $, A, falar, ir, aleatorio, PREPARAR, ARCANOS_MAIORES, nomesTarot78, clLetras, clSemAcento).
// Para tirar o recurso: apague este arquivo, cabala-dados.js, o botão b-cabala e a seção tela-cabala do index.html.
'use strict';

let cbUltimo = null;
const cbNum = (n) => String(n);
const cbNomeSeph = (i) => CB_SEPHIROT[i][0];
const cbNomeArc = (c) => ARCANOS_MAIORES[c[3]];

function cbSephirah(i) {
  const s = CB_SEPHIROT[i];
  const saem = CB_CAMINHOS.filter((c) => c[5] === i || c[6] === i);
  const partes = [
    s[0] + ', ' + s[1] + '. Posição ' + (i + 1) + ' de 10, no pilar ' + s[2] + '. Esfera: ' + s[3] + '.',
    s[4],
    'Caminhos que passam por aqui, são ' + saem.length + ':'
  ];
  saem.forEach((c) => {
    const outro = c[5] === i ? c[6] : c[5];
    partes.push('Para ' + cbNomeSeph(outro) + ': letra ' + c[1] + ', carta ' + cbNomeArc(c) + '.');
  });
  return { titulo: 'Sephirah ' + s[0], partes, notas: [i] };
}

function cbCaminho(k) {
  const c = CB_CAMINHOS[k];
  return {
    titulo: 'Caminho ' + c[0] + ', letra ' + c[1],
    partes: [
      'Caminho ' + c[0] + ', entre ' + cbNomeSeph(c[5]) + ' e ' + cbNomeSeph(c[6]) + '.',
      'Letra hebraica ' + c[1] + ', valor ' + c[2] + '. Carta: ' + cbNomeArc(c) + '. Correspondência: ' + c[4] + '.',
      c[7]
    ],
    notas: [c[5], c[6]]
  };
}

/** Soma pelas letras hebraicas correspondentes e reduz a um número de 1 a 10. */
function cbReduzir(n) { while (n > 10) n = String(n).split('').reduce((a, d) => a + +d, 0); return n; }
function cbNome(nome) {
  const palavras = String(nome || '').trim().split(/\s+/).map(clLetras).filter(Boolean);
  if (!palavras.length) return { erro: 'Digite um nome, palavra ou frase.', campo: 'cb-nome' };
  const valor = (p) => p.split('').reduce((a, ch) => a + CB_TABELA[ch], 0);
  const total = palavras.reduce((a, p) => a + valor(p), 0), red = cbReduzir(total), s = CB_SEPHIROT[red - 1];
  const partes = ['Soma pelos valores hebraicos: ' + total + '. Reduzida a um número de 1 a 10: ' + red + '.'];
  if (palavras.length > 1 && palavras.length <= 10) partes.push('Palavra por palavra: ' + palavras.map((p) => p + ' ' + valor(p)).join('; ') + '.');
  partes.push('O ' + red + ' corresponde a ' + s[0] + ', ' + s[1] + '. ' + s[4]);
  const cam = CB_CAMINHOS.filter((c) => c[2] === total);
  if (cam.length) partes.push('O valor ' + total + ' é o da letra ' + cam[0][1] + ', carta ' + cbNomeArc(cam[0]) + '.');
  partes.push('As letras latinas foram trocadas pelas hebraicas de som parecido: A é Aleph, B é Beth, C e K são Kaph, D é Daleth, E é Heh, G é Gimel, H é Cheth, I e J e Y são Yod, L é Lamed, M é Mem, N é Nun, O é Ayin, P e F são Peh, Q é Qoph, R é Resh, S e X são Samekh, T é Teth, U e V e W são Vav, Z é Zayin. É uma convenção minha, existem outras. É um jogo de reflexão, não uma previsão.');
  return { titulo: 'Numerologia cabalística', partes };
}

/** Em que lugar da árvore fica uma carta: índice 0 a 77 de nomesTarot78. */
function cbLugarCarta(i, nomes) {
  const nome = nomes[i];
  if (i < 22) {
    const c = CB_CAMINHOS.find((x) => x[3] === i);
    return { arcano: true, c, texto: nome + ' é o caminho ' + c[0] + ', letra ' + c[1] + ', entre ' + cbNomeSeph(c[5]) + ' e ' + cbNomeSeph(c[6]) + '. Correspondência: ' + c[4] + '. ' + c[7] };
  }
  const v = (i - 22) % 14, naipe = ['Paus, fogo', 'Copas, água', 'Espadas, ar', 'Ouros, terra'][Math.floor((i - 22) / 14)];
  if (v < 10) {
    const s = CB_SEPHIROT[v];
    return { sephirah: v, texto: nome + ' pertence a ' + s[0] + ', ' + s[1] + ', no naipe de ' + naipe + '. ' + s[4] };
  }
  const nomeCorte = ['Valete', 'Cavaleiro', 'Rainha', 'Rei'][v - 10], k = CB_CORTE[nomeCorte];
  const s = CB_SEPHIROT[k[0]];
  return { sephirah: k[0], texto: nome + ', carta da corte, corresponde a ' + k[1] + ' do nome divino e fica em ' + s[0] + ', ' + s[1] + ', no naipe de ' + naipe + '.' };
}

function cbNotasDaCarta(i, nomes) {
  const l = cbLugarCarta(i, nomes);
  if (l.arcano && l.c) return [l.c[5], l.c[6]];
  const v = (i - 22) % 14;
  return [v < 10 ? v : 1 + (v - 10) * 2];
}

function cbCarta(i) {
  const nomes = nomesTarot78();
  return { titulo: 'Carta na árvore: ' + nomes[i], partes: [cbLugarCarta(i, nomes).texto, 'Correspondência da Golden Dawn; outras escolas trocam algumas cartas.'], notas: cbNotasDaCarta(i, nomes) };
}

function cbTiragem() {
  const nomes = nomesTarot78(), ids = nomes.map((_, i) => i);
  for (let i = ids.length - 1; i > 0; i--) { const j = aleatorio(i + 1); [ids[i], ids[j]] = [ids[j], ids[i]]; }
  const partes = ['Tiragem da Árvore da Vida: dez cartas, uma em cada Sephirah, de Kether a Malkuth. Cada posição pergunta algo.'];
  for (let k = 0; k < 10; k++) {
    const s = CB_SEPHIROT[k], i = ids[k];
    partes.push((k + 1) + '. ' + s[0] + ', ' + s[1] + ': ' + CB_PERGUNTAS[k] + '. Carta: ' + nomes[i] + '.');
  }
  partes.push('É um jogo de reflexão, não uma previsão.');
  return { titulo: 'Tiragem da Árvore da Vida', partes, notas: [0, 1, 2, 3, 4, 5, 6, 7, 8, 9] };
}

function cbMostrar(r) {
  if (r.erro) { falar(r.erro, true); const el = $(r.campo); if (el) el.focus(); return; }
  cbUltimo = r;
  $('cb-res-titulo').textContent = r.titulo;
  const box = $('cb-res-texto'); box.innerHTML = '';
  r.partes.forEach((p) => { const el = document.createElement('p'); el.textContent = p; box.appendChild(el); });
  $('cb-resultado').hidden = false;
  cabMostrar(r.notas);
  falar(r.titulo + '. ' + r.partes.slice(0, 2).join(' ') + (r.partes.length > 2 ? ' O restante está na tela, por itens.' : ''));
  setTimeout(() => $('cb-res-titulo').focus(), 120);
}

/** Desenho da árvore com as esferas do resultado em destaque. */
async function cabImagem() { const cv = document.createElement('canvas'); await cabArvore(cv, cbUltimo ? cbUltimo.notas : []); return cv.toDataURL('image/jpeg', 0.9); }
function cabMostrar(notas) {
  cabImagem().then((url) => { $('cb-arvore').src = url; $('cb-arvore').alt = cabDescricao(notas); $('cb-arvore').hidden = false; }).catch(() => { $('cb-arvore').hidden = true; });
}

PREPARAR.cabala = () => {
  const preencher = (id, itens) => {
    const sel = $(id);
    if (sel.options.length) return;
    itens.forEach((t, i) => { const o = document.createElement('option'); o.value = String(i); o.textContent = t; sel.appendChild(o); });
  };
  preencher('cb-seph', CB_SEPHIROT.map((s, i) => (i + 1) + '. ' + s[0] + ', ' + s[1]));
  preencher('cb-cam', CB_CAMINHOS.map((c) => 'Caminho ' + c[0] + ', ' + c[1] + ', ' + ARCANOS_MAIORES[c[3]]));
  preencher('cb-carta', nomesTarot78());
};

$('b-cabala').onclick = () => ir('cabala');
$('cb-b-seph').onclick = () => cbMostrar(cbSephirah(+$('cb-seph').value));
$('cb-b-cam').onclick = () => cbMostrar(cbCaminho(+$('cb-cam').value));
$('cb-b-nome').onclick = () => cbMostrar(cbNome($('cb-nome').value));
$('cb-nome').addEventListener('keydown', (ev) => { if (ev.key === 'Enter') { ev.preventDefault(); cbMostrar(cbNome($('cb-nome').value)); } });
$('cb-b-carta').onclick = () => cbMostrar(cbCarta(+$('cb-carta').value));
$('cb-b-tiragem').onclick = () => cbMostrar(cbTiragem());
$('cb-ouvir').onclick = () => { if (cbUltimo) falar(cbUltimo.partes.join(' ')); };
$('cb-mandar').onclick = () => { if (cbUltimo) A.mandarTexto(cbUltimo.titulo + '\n' + cbUltimo.partes.join('\n')); };
const cabNome = () => 'Ânima - ' + (cbUltimo ? cbUltimo.titulo : 'Árvore da Vida');
$('cb-mandar-img').onclick = async () => { if (!cbUltimo) return; try { falar('Montando a imagem.'); A.mandarImagem(await cabImagem(), '', cabNome()); } catch (e) { falar('Não consegui montar a imagem: ' + e.message, true); } };
$('cb-guardar-img').onclick = async () => { if (!cbUltimo) return; try { falar('Montando a imagem.'); A.guardarImagem(await cabImagem(), cabNome()); } catch (e) { falar('Não consegui montar a imagem: ' + e.message, true); } };
