// Mais oráculos: a tela única (lista, oráculo aberto e caderno do consulente). Os oráculos estão em mais-lista.js.
// Carregado depois de mais-comum.js e mais-lista.js (usa $, A, ir, falar, perguntar, PREPARAR, telaAtual, dialogoAberto).
'use strict';

let maisVisao = 'lista', maisDef = null, maisR = null, maisSalva = null;
const MAIS_GRUPOS = [
  ['Corpo e símbolos', ['chakras', 'animais']],
  ['Palavras e frases', ['afirmacao', 'livro', 'palavra']],
  ['Lançamentos', ['litomancia', 'astragalo', 'varetas', 'omikuji']]
];

function maisMostrar(visao) {
  maisVisao = visao;
  $('ms-lista').hidden = visao !== 'lista';
  $('ms-oraculo').hidden = visao !== 'oraculo';
  $('ms-caderno').hidden = visao !== 'caderno';
  $('ms-voltar').hidden = visao !== 'lista';
}
function maisFoco(el) { setTimeout(() => el.focus(), 120); }

function maisLista(focoId) {
  maisMostrar('lista'); maisDef = null; maisR = null; maisSalva = null;
  $('ms-titulo').textContent = 'Mais oráculos';
  const caixa = $('ms-botoes');
  if (!caixa.children.length) {
    MAIS_GRUPOS.forEach(([titulo, ids]) => {
      const h = document.createElement('h3'); h.textContent = titulo; caixa.appendChild(h);
      ids.forEach((id) => {
        const d = MAIS.find((x) => x.id === id);
        if (!d) return;
        const b = document.createElement('button'); b.id = 'ms-b-' + d.id; b.textContent = d.nome + '. ' + d.resumo.split('. ')[0].replace(/\.$/, '') + '.';
        b.onclick = () => maisAbrir(d); caixa.appendChild(b);
      });
    });
  }
  maisFoco(focoId && $('ms-b-' + focoId) ? $('ms-b-' + focoId) : $('ms-titulo'));
}

function maisAbrir(def) {
  maisDef = def; maisR = null; maisSalva = null;
  maisMostrar('oraculo');
  $('ms-titulo').textContent = def.nome;
  $('ms-resumo').textContent = def.resumo;
  $('ms-pergunta').value = '';
  $('ms-campo-caixa').hidden = !def.campo;
  if (def.campo) { $('ms-campo-rotulo').textContent = def.campo.rotulo; $('ms-campo').value = ''; }
  $('ms-seletor-caixa').hidden = !def.seletor;
  if (def.seletor) {
    $('ms-seletor-rotulo').textContent = def.seletor.rotulo;
    const s = $('ms-seletor'); s.innerHTML = '';
    def.seletor.opcoes.forEach(([v, t]) => { const o = document.createElement('option'); o.value = v; o.textContent = t; s.appendChild(o); });
  }
  const ac = $('ms-acoes'); ac.innerHTML = '';
  def.acoes.forEach((a, i) => { const b = document.createElement('button'); if (!i) b.className = 'principal'; b.textContent = a.rotulo; b.onclick = () => maisRodar(a); ac.appendChild(b); });
  $('ms-resultado').hidden = true; $('ms-minhas-lista').hidden = true;
  maisFoco($('ms-titulo'));
}

function maisRodar(a) {
  const x = { pergunta: $('ms-pergunta').value.trim(), campo: def_campo(), selecao: maisDef.seletor ? $('ms-seletor').value : '' };
  const r = a.fazer(x);
  if (!r) return;
  r.data = new Date().toISOString(); r.pergunta = x.pergunta; r.oraculo = maisDef.id;
  maisExibir(r, null);
}
const def_campo = () => (maisDef && maisDef.campo ? $('ms-campo').value : '');

function maisExibir(r, indiceSalvo) {
  maisR = r; maisSalva = indiceSalvo;
  $('ms-res-titulo').textContent = r.titulo;
  const box = $('ms-res-texto'); box.innerHTML = '';
  if (r.pergunta) { const p = document.createElement('p'); p.textContent = 'Pergunta: ' + r.pergunta; box.appendChild(p); }
  r.partes.forEach((t) => { const p = document.createElement('p'); p.textContent = t; box.appendChild(p); });
  maisDesenhar($('ms-canvas'), maisDef, r);
  $('ms-guardar-lista').hidden = indiceSalvo !== null;
  $('ms-apagar').hidden = indiceSalvo === null;
  $('ms-resultado').hidden = false;
  falar(maisTexto(maisDef, r).join(' '));
  maisFoco($('ms-res-titulo'));
}

// ---------------------------------------------------------------- botões do resultado
const maisImg = () => $('ms-canvas').toDataURL('image/jpeg', 0.9);
$('ms-guardar-lista').onclick = () => {
  if (!maisR) return;
  maisGuardarConsulta(maisDef.id, maisR);
  maisSalva = 0; $('ms-guardar-lista').hidden = true; $('ms-apagar').hidden = false;
  falar('Guardei na sua lista de ' + maisDef.nome + '.');
};
$('ms-mandar-texto').onclick = () => { if (maisR) A.mandarTexto(maisDef.nome + '\n' + maisTexto(maisDef, maisR).join('\n')); };
$('ms-mandar-img').onclick = () => { if (maisR) A.mandarImagem(maisImg(), maisTexto(maisDef, maisR).join('\n'), maisNomeArquivo(maisDef.nome, maisR.data)); };
$('ms-guardar-img').onclick = () => { if (maisR) A.guardarImagem(maisImg(), maisNomeArquivo(maisDef.nome, maisR.data)); };
$('ms-guardar-pdf').onclick = () => { if (maisR) maisFazerPdf(maisNomeArquivo(maisDef.nome, maisR.data), maisBlocosConsulta(maisDef, maisR, true), 'guardar'); };
$('ms-mandar-pdf').onclick = () => { if (maisR) maisFazerPdf(maisNomeArquivo(maisDef.nome, maisR.data), maisBlocosConsulta(maisDef, maisR, true), 'mandar'); };
$('ms-apagar').onclick = async () => {
  if (maisSalva === null || !(await perguntar('Apagar esta consulta da sua lista?', { sim: 'Apagar', nao: 'Manter' }))) return;
  maisApagarConsulta(maisDef.id, maisSalva); maisSalva = null; $('ms-resultado').hidden = true;
  falar('Apaguei.'); maisFoco($('ms-minhas')); $('ms-minhas-lista').hidden = true;
};
$('ms-livreto-guardar').onclick = () => maisFazerPdf('Ânima - ' + maisDef.nome + ' - livreto', maisBlocosLivreto(maisDef), 'guardar');
$('ms-livreto-mandar').onclick = () => maisFazerPdf('Ânima - ' + maisDef.nome + ' - livreto', maisBlocosLivreto(maisDef), 'mandar');

$('ms-minhas').onclick = () => {
  const lista = $('ms-minhas-lista'), todas = maisConsultas(maisDef.id);
  lista.innerHTML = '';
  if (!todas.length) { lista.hidden = true; falar('Você ainda não guardou nenhuma consulta de ' + maisDef.nome + '.'); return; }
  todas.forEach((c, i) => {
    const li = document.createElement('li'), b = document.createElement('button');
    b.textContent = maisDataCurta(c.data) + ': ' + c.titulo + (c.pergunta ? '. ' + c.pergunta : '');
    b.onclick = () => { lista.hidden = true; maisExibir(c, i); };
    li.appendChild(b); lista.appendChild(li);
  });
  lista.hidden = false; lista.querySelector('button').focus();
};

// ---------------------------------------------------------------- caderno do consulente
function maisTodasConsultas() {
  const t = [];
  MAIS.forEach((d) => maisConsultas(d.id).forEach((c) => t.push({ d, c })));
  return t.sort((a, b) => (a.c.data < b.c.data ? 1 : -1));
}
function maisAbrirCaderno() {
  maisMostrar('caderno');
  $('ms-titulo').textContent = 'Caderno do consulente';
  const lista = $('ms-cad-lista'); lista.innerHTML = '';
  const todas = maisTodasConsultas();
  $('ms-cad-vazio').hidden = todas.length > 0;
  $('ms-cad-acoes').hidden = !todas.length;
  todas.forEach((x, i) => {
    const li = document.createElement('li'), l = document.createElement('label'), k = document.createElement('input');
    l.className = 'marca'; k.type = 'checkbox'; k.dataset.i = i; k.checked = true;
    l.appendChild(k); l.appendChild(document.createTextNode(' ' + x.d.nome + ', ' + maisDataCurta(x.c.data) + ': ' + x.c.titulo));
    li.appendChild(l); lista.appendChild(li);
  });
  maisCadernoTodas = todas;
  maisFoco($('ms-titulo'));
}
let maisCadernoTodas = [];
function maisEscolhidas() {
  return Array.from($('ms-cad-lista').querySelectorAll('input:checked')).map((k) => maisCadernoTodas[+k.dataset.i]).reverse();
}
function maisBlocosCaderno(esc, nome) {
  const b = [{ t: 'h1', s: 'Caderno de consultas' }];
  if (nome) b.push({ t: 'h2', s: nome });
  b.push({ t: 'peq', s: esc.length + (esc.length === 1 ? ' consulta' : ' consultas') + ', de ' + new Date(esc[0].c.data).toLocaleDateString('pt-BR') + ' a ' + new Date(esc[esc.length - 1].c.data).toLocaleDateString('pt-BR') + '.' }, { t: 'sep' });
  b.push({ t: 'h2', s: 'Índice' });
  esc.forEach((x, i) => b.push({ t: 'p', s: (i + 1) + '. ' + x.d.nome + ', ' + maisDataCurta(x.c.data) + ': ' + x.c.titulo }));
  esc.forEach((x) => { b.push({ t: 'quebra' }); b.push(...maisBlocosConsulta(x.d, x.c, false)); });
  b.push({ t: 'quebra' }, { t: 'h2', s: 'Anotações do caderno' }, { t: 'linhas', n: 14 });
  return b;
}
function maisFazerCaderno(acao) {
  const esc = maisEscolhidas();
  if (!esc.length) { falar('Marque pelo menos uma consulta.', true); return; }
  const nome = $('ms-cad-nome').value.trim();
  maisFazerPdf('Ânima - caderno de consultas' + (nome ? ' - ' + nome : '') + ' - ' + new Date().toISOString().slice(0, 10), maisBlocosCaderno(esc, nome), acao);
}
$('ms-cad-guardar').onclick = () => maisFazerCaderno('guardar');
$('ms-cad-mandar').onclick = () => maisFazerCaderno('mandar');
$('ms-cad-todas').onclick = () => { $('ms-cad-lista').querySelectorAll('input').forEach((k) => { k.checked = true; }); falar('Todas marcadas.'); };
$('ms-cad-nenhuma').onclick = () => { $('ms-cad-lista').querySelectorAll('input').forEach((k) => { k.checked = false; }); falar('Todas desmarcadas.'); };
$('ms-caderno-abrir').onclick = maisAbrirCaderno;

// ---------------------------------------------------------------- navegação
PREPARAR.mais = () => maisLista();
$('b-mais').onclick = () => ir('mais');
$('ms-rapidos').onclick = () => ir('oraculos');
document.querySelectorAll('.ms-voltar-lista').forEach((b) => { b.onclick = () => maisLista(maisDef ? maisDef.id : null); });
const maisVoltarAndroid = window.voltarAndroid;
window.voltarAndroid = () => {
  if (telaAtual === 'mais' && maisVisao !== 'lista' && !dialogoAberto) { maisLista(maisDef ? maisDef.id : null); return true; }
  return maisVoltarAndroid();
};
