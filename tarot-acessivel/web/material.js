// Ânima: material em PDF para o consulente (versão 1.6).
// Um material = páginas (capa, tiragem, carta com explicação, texto) + uma aparência (fontes, cores, fundo, moldura).
// Cada página vira uma ou mais folhas: o texto que não cabe continua na folha seguinte.
// As folhas são desenhadas em canvas e entram no PDF como JPEG; por cima vai o texto invisível (modo 3), para o PDF
// poder ser lido por leitor de tela e para dar para buscar e copiar o texto.
'use strict';

// ---------------------------------------------------------------- Fontes (OFL, em web/fontes, só letras latinas)
const FONTES = [
  { id: 'cormorant', nome: 'Cormorant Garamond: serifa fina e elegante, de livro antigo', familia: 'Cormorant Garamond', arquivo: 'CormorantGaramond.woff2', pesos: '300 700', negrito: 600 },
  { id: 'cinzel', nome: 'Cinzel: letras de templo romano, todas maiúsculas (bonita para títulos)', familia: 'Cinzel', arquivo: 'Cinzel.woff2', pesos: '400 900', negrito: 600 },
  { id: 'playfair', nome: 'Playfair Display: serifa de revista de moda, traços grossos e finos', familia: 'Playfair Display', arquivo: 'PlayfairDisplay.woff2', pesos: '400 900', negrito: 600 },
  { id: 'lora', nome: 'Lora: serifa confortável para textos longos', familia: 'Lora', arquivo: 'Lora.woff2', pesos: '400 700', negrito: 600 },
  { id: 'marcellus', nome: 'Marcellus: letras romanas suaves', familia: 'Marcellus', arquivo: 'Marcellus.woff2', pesos: '400', negrito: 400 },
  { id: 'greatvibes', nome: 'Great Vibes: letra cursiva de convite de casamento (só para títulos)', familia: 'Great Vibes', arquivo: 'GreatVibes.woff2', pesos: '400', negrito: 400, cursiva: true },
  { id: 'parisienne', nome: 'Parisienne: cursiva francesa delicada (só para títulos)', familia: 'Parisienne', arquivo: 'Parisienne.woff2', pesos: '400', negrito: 400, cursiva: true },
  { id: 'dancing', nome: 'Dancing Script: cursiva leve, como escrita à mão', familia: 'Dancing Script', arquivo: 'DancingScript.woff2', pesos: '400 700', negrito: 600, cursiva: true },
  { id: 'quicksand', nome: 'Quicksand: sem serifa, arredondada e moderna', familia: 'Quicksand', arquivo: 'Quicksand.woff2', pesos: '300 700', negrito: 600 },
  { id: 'sistema', nome: 'Letra comum do celular, sem serifa', familia: 'sans-serif', negrito: 700 }
];
const fonteDe = (id) => FONTES.find((f) => f.id === id) || FONTES[0];
const familiaCss = (f) => (f.arquivo ? '"' + f.familia + '"' : f.familia);
const fontesPedidas = {};
function carregarFonte(id) {
  const f = fonteDe(id);
  if (!f.arquivo || !window.FontFace) return Promise.resolve();
  if (!fontesPedidas[f.id]) {
    fontesPedidas[f.id] = new FontFace(f.familia, 'url(fontes/' + f.arquivo + ')', { weight: f.pesos })
      .load().then((ff) => { document.fonts.add(ff); }).catch(() => { /* sem a fonte, o canvas usa a do sistema */ });
  }
  return fontesPedidas[f.id];
}

// ---------------------------------------------------------------- Cores
const CORES = [
  { id: '#1d1530', nome: 'Roxo noite' }, { id: '#2d1b4e', nome: 'Roxo' }, { id: '#6a3fa0', nome: 'Lilás forte' }, { id: '#ece4f7', nome: 'Lavanda clara' },
  { id: '#0f1d3a', nome: 'Azul meia-noite' }, { id: '#24477a', nome: 'Azul' }, { id: '#c9d6f2', nome: 'Prata azulada' },
  { id: '#16352a', nome: 'Verde floresta' }, { id: '#3d0f1c', nome: 'Vinho' }, { id: '#b03a5b', nome: 'Rosa escuro' }, { id: '#fbe4ea', nome: 'Rosa clarinho' },
  { id: '#f3e7cf', nome: 'Pergaminho' }, { id: '#8a5a1c', nome: 'Marrom dourado' }, { id: '#3b2a17', nome: 'Marrom café' },
  { id: '#d4af37', nome: 'Dourado' }, { id: '#e8c56b', nome: 'Dourado claro' }, { id: '#c0c0c0', nome: 'Prata' },
  { id: '#ffffff', nome: 'Branco' }, { id: '#f6eedc', nome: 'Creme' }, { id: '#1b1b1b', nome: 'Preto suave' }, { id: '#000000', nome: 'Preto' }
];
const nomeCor = (hex) => (CORES.find((c) => c.id === hex) || { nome: hex }).nome;
const TEMAS = [
  { id: 'noite', nome: 'Noite mística: roxo escuro, texto creme, dourado', fundo: '#1d1530', texto: '#f6eedc', destaque: '#d4af37' },
  { id: 'preto', nome: 'Preto e dourado', fundo: '#000000', texto: '#f6eedc', destaque: '#d4af37' },
  { id: 'ceu', nome: 'Céu noturno: azul meia-noite e prata', fundo: '#0f1d3a', texto: '#ffffff', destaque: '#c9d6f2' },
  { id: 'vinho', nome: 'Vinho e dourado claro', fundo: '#3d0f1c', texto: '#f6eedc', destaque: '#e8c56b' },
  { id: 'floresta', nome: 'Verde floresta e dourado claro', fundo: '#16352a', texto: '#f6eedc', destaque: '#e8c56b' },
  { id: 'pergaminho', nome: 'Pergaminho: bege, texto café, marrom dourado', fundo: '#f3e7cf', texto: '#3b2a17', destaque: '#8a5a1c' },
  { id: 'rosa', nome: 'Rosa clarinho, vinho e rosa escuro', fundo: '#fbe4ea', texto: '#3d0f1c', destaque: '#b03a5b' },
  { id: 'lavanda', nome: 'Lavanda clara e lilás', fundo: '#ece4f7', texto: '#2d1b4e', destaque: '#6a3fa0' },
  { id: 'branco', nome: 'Branco limpo, texto preto suave, lilás', fundo: '#ffffff', texto: '#1b1b1b', destaque: '#6a3fa0' }
];

// ---------------------------------------------------------------- Dados
let materiais = guardado('tarot.materiais', []);
function salvarMateriais() {
  try { guardar('tarot.materiais', materiais); }
  catch (e) { falar('Não consegui guardar: o espaço do app acabou. Apague materiais ou tiragens antigas.', true); }
}
let matAberto = null, paginaAberta = -1, leituraParaPdf = null, escolhaTiragem = null;
const material = () => materiais.find((m) => m.id === matAberto);

function estiloPadrao() {
  return { pagina: 'a4', tema: 'noite', fundo: '#1d1530', texto: '#f6eedc', destaque: '#d4af37', efeito: 'lua', moldura: 'cantos',
    fonteTitulo: 'cinzel', fonteTexto: 'cormorant', letra: 'm', alinhar: 'justificado', numeros: true, assinatura: true };
}
/** O que a página guarda da tiragem: uma cópia, para o material não depender do histórico. */
function copiaDaLeitura(l) {
  return JSON.parse(JSON.stringify({ id: l.id, data: l.data, cliente: l.cliente || '', baralhoId: l.baralhoId, baralhoNome: l.baralhoNome, tiragem: l.tiragem, cartas: l.cartas, extras: l.extras || 0 }));
}
function paginasDasCartas(l) {
  const lista = [];
  l.cartas.forEach((c, i) => {
    if (!c) return;
    const p = l.tiragem.pos[i] || {};
    const n = numeroNaMesa(l, i);
    lista.push({ tipo: 'carta', titulo: p.segundo ? papelClar(l, p) + ' ' + n : p.papel ? p.papel.replace(/ \(.*\)/, '') : 'Carta ' + n, texto: '',
      carta: { baralhoId: c.b || l.baralhoId, id: c.id, nome: c.nome, inv: !!c.inv, posicao: n, papel: p.segundo ? papelClar(l, p) + ' (' + baralhoDaPosClar(l, i) + ')' : p.papel || '', tiragem: l.tiragem.nome } });
  });
  return lista;
}
const paginaDaTiragem = (l) => ({ tipo: 'tiragem', titulo: l.tiragem.nome, texto: '', leitura: copiaDaLeitura(l) });
function novoMaterial(nome, l) {
  const m = { id: 'mat' + Date.now().toString(36), nome, criado: Date.now(), mudado: Date.now(), estilo: estiloPadrao(), paginas: [] };
  m.paginas.push({ tipo: 'capa', titulo: 'Leitura de Tarot', subtitulo: '', cliente: l ? l.cliente || '' : '', data: true });
  materiais.unshift(m);
  return m;
}
const quantasPalavras = (t) => (t || '').trim().split(/\s+/).filter(Boolean).length;
function descreverPagina(p, i) {
  const n = (i + 1) + '. ';
  const pal = quantasPalavras(p.texto);
  const txt = pal ? ', texto com ' + pal + (pal === 1 ? ' palavra' : ' palavras') : (p.tipo === 'capa' ? '' : ', sem texto ainda');
  if (p.tipo === 'capa') return n + 'Capa: ' + (p.titulo || 'sem título') + (p.cliente ? ', para ' + p.cliente : '');
  if (p.tipo === 'tiragem') return n + 'Tiragem: ' + (p.leitura ? p.leitura.tiragem.nome + (p.leitura.cliente ? ' de ' + p.leitura.cliente : '') : 'nenhuma') + txt;
  if (p.tipo === 'carta') return n + 'Carta: ' + (p.titulo ? p.titulo + ', ' : '') + p.carta.nome + (p.carta.inv ? ' invertida' : '') + txt;
  return n + 'Texto' + (p.titulo ? ': ' + p.titulo : '') + txt;
}
const NOME_TIPO = { capa: 'Capa', tiragem: 'Tiragem', carta: 'Carta com explicação', texto: 'Texto' };

// ---------------------------------------------------------------- Telas
$('m-pdf').onclick = () => {
  if (!leituraNaMesa || !leituraNaMesa.cartas.some(Boolean)) { falar('Tire pelo menos uma carta antes.'); return; }
  leituraParaPdf = copiaDaLeitura(leituraNaMesa);
  ir('materiais');
};

PREPARAR.materiais = () => {
  const ul = $('mat-lista');
  ul.innerHTML = '';
  $('mat-vazio').hidden = materiais.length > 0;
  $('mat-escolhendo').hidden = !leituraParaPdf;
  if (leituraParaPdf) $('mat-escolhendo').textContent = 'Escolha o material onde vai entrar a tiragem ' + leituraParaPdf.tiragem.nome + (leituraParaPdf.cliente ? ' de ' + leituraParaPdf.cliente : '') + ', ou crie um novo.';
  materiais.forEach((m) => {
    const li = document.createElement('li'), bt = document.createElement('button');
    bt.textContent = m.nome + ', ' + m.paginas.length + (m.paginas.length === 1 ? ' página' : ' páginas') + ', mudado em ' + new Date(m.mudado || m.criado).toLocaleDateString('pt-BR');
    bt.onclick = () => { matAberto = m.id; if (leituraParaPdf) pôrTiragem(m); else ir('material'); };
    li.appendChild(bt); ul.appendChild(li);
  });
};
async function pôrTiragem(m) {
  const l = leituraParaPdf; leituraParaPdf = null;
  m.paginas.push(paginaDaTiragem(l));
  const n = l.cartas.filter(Boolean).length;
  const cada = await perguntar('Criar também uma página para cada carta (' + n + (n === 1 ? ' página' : ' páginas') + '), para você escrever a explicação de cada uma?', { sim: 'Criar', nao: 'Não' });
  if (cada) m.paginas.push(...paginasDasCartas(l));
  m.mudado = Date.now(); salvarMateriais();
  ir('material');
  falar('Tiragem posta no material ' + m.nome + (cada ? ', com uma página para cada carta.' : '.'));
}
$('mat-novo').onclick = async () => {
  const l = leituraParaPdf;
  const sugestao = l && l.cliente ? 'Leitura de ' + l.cliente : 'Material de ' + new Date().toLocaleDateString('pt-BR');
  const nome = await perguntar('Nome do material (é o nome do arquivo PDF)', { campo: true, rotulo: 'Nome', valor: sugestao, sim: 'Criar' });
  if (!nome) return;
  const m = novoMaterial(nome, l);
  matAberto = m.id;
  if (l) { await pôrTiragem(m); return; }
  salvarMateriais();
  ir('material');
  falar('Material criado, com uma capa. Agora adicione as páginas.');
};

function opcoesEm(sel, lista, valor) {
  sel.innerHTML = '';
  lista.forEach(([v, t]) => { const o = document.createElement('option'); o.value = v; o.textContent = t; sel.appendChild(o); });
  if (valor != null) {
    if (![...sel.options].some((o) => o.value === valor)) { const o = document.createElement('option'); o.value = valor; o.textContent = valor; sel.appendChild(o); }
    sel.value = valor;
  }
}
function resumir(m) {
  const e = m.estilo;
  $('mt-resumo').textContent = m.paginas.length + (m.paginas.length === 1 ? ' página' : ' páginas') + '. Letra dos títulos: ' + fonteDe(e.fonteTitulo).familia.replace('sans-serif', 'comum') + '; do texto: ' + fonteDe(e.fonteTexto).familia.replace('sans-serif', 'comum') + '. Fundo ' + nomeCor(e.fundo).toLowerCase() + ', texto ' + nomeCor(e.texto).toLowerCase() + ', títulos ' + nomeCor(e.destaque).toLowerCase() + '.';
}
PREPARAR.material = () => {
  const m = material();
  if (!m) { ir('materiais', true); return; }
  const e = m.estilo;
  $('mt-titulo').textContent = m.nome;
  resumir(m);
  const ol = $('mt-paginas');
  ol.innerHTML = '';
  m.paginas.forEach((p, i) => {
    const li = document.createElement('li'), bt = document.createElement('button');
    bt.textContent = descreverPagina(p, i);
    bt.onclick = () => { paginaAberta = i; ir('pagina'); };
    li.appendChild(bt); ol.appendChild(li);
  });
  $('mt-pagina').value = e.pagina;
  opcoesEm($('mt-tema'), [['', 'Escolher cores prontas…']].concat(TEMAS.map((t) => [t.id, t.nome])), '');
  for (const [id, k] of [['mt-cor-fundo', 'fundo'], ['mt-cor-texto', 'texto'], ['mt-cor-destaque', 'destaque']]) opcoesEm($(id), CORES.map((c) => [c.id, c.nome]), e[k]);
  $('mt-efeito').value = e.efeito; $('mt-moldura').value = e.moldura;
  opcoesEm($('mt-fonte-titulo'), FONTES.map((f) => [f.id, f.nome]), e.fonteTitulo);
  opcoesEm($('mt-fonte-texto'), FONTES.filter((f) => !f.cursiva || f.id === 'dancing').map((f) => [f.id, f.nome]), e.fonteTexto);
  $('mt-letra').value = e.letra; $('mt-alinhar').value = e.alinhar;
  $('mt-numeros').checked = !!e.numeros; $('mt-assinatura').checked = !!e.assinatura;
  $('mt-previa').hidden = true; $('mt-previa').innerHTML = '';
};
function mudarEstilo(k, v) {
  const m = material(); if (!m) return;
  m.estilo[k] = v; m.mudado = Date.now(); salvarMateriais();
  $('mt-previa').hidden = true; $('mt-previa').innerHTML = '';
  resumir(m);
}
const LIGA = { 'mt-pagina': 'pagina', 'mt-cor-fundo': 'fundo', 'mt-cor-texto': 'texto', 'mt-cor-destaque': 'destaque', 'mt-efeito': 'efeito', 'mt-moldura': 'moldura',
  'mt-fonte-titulo': 'fonteTitulo', 'mt-fonte-texto': 'fonteTexto', 'mt-letra': 'letra', 'mt-alinhar': 'alinhar' };
for (const [id, k] of Object.entries(LIGA)) $(id).onchange = () => mudarEstilo(k, $(id).value);
$('mt-numeros').onchange = () => mudarEstilo('numeros', $('mt-numeros').checked);
$('mt-assinatura').onchange = () => {
  mudarEstilo('assinatura', $('mt-assinatura').checked);
  if ($('mt-assinatura').checked && !(CFG.assinatura || '').trim()) falar('Ainda não há assinatura: escreva a sua em Ajustes da imagem, no início do app.');
};
$('mt-tema').onchange = () => {
  const t = TEMAS.find((x) => x.id === $('mt-tema').value);
  if (!t) return;
  const m = material();
  Object.assign(m.estilo, { tema: t.id, fundo: t.fundo, texto: t.texto, destaque: t.destaque });
  m.mudado = Date.now(); salvarMateriais(); resumir(m);
  $('mt-cor-fundo').value = t.fundo; $('mt-cor-texto').value = t.texto; $('mt-cor-destaque').value = t.destaque;
  $('mt-previa').hidden = true;
  falar('Cores trocadas: fundo ' + nomeCor(t.fundo).toLowerCase() + ', texto ' + nomeCor(t.texto).toLowerCase() + ', títulos e moldura ' + nomeCor(t.destaque).toLowerCase() + '.');
};

$('mt-add-abrir').onclick = () => {
  const d = $('mt-add-dialogo');
  d.onclose = () => { dialogoAberto = null; };
  dialogoAberto = d;
  d.showModal();
  setTimeout(() => $('mt-add-dialogo-titulo').focus(), 50);
};
$('mt-add-fechar').onclick = () => $('mt-add-dialogo').close();
$('mt-add-capa').onclick = () => adicionarPagina({ tipo: 'capa', titulo: 'Leitura de Tarot', subtitulo: '', cliente: '', data: true });
$('mt-add-texto').onclick = () => adicionarPagina({ tipo: 'texto', titulo: '', texto: '' });
$('mt-add-tiragem').onclick = () => abrirEscolhaTiragem('Escolha a tiragem para inserir no material', (h) => {
  adicionarPagina(paginaDaTiragem(h), true);
});
$('mt-add-cartas').onclick = () => abrirEscolhaTiragem('Escolha a tiragem: cada carta dela vira uma página', (h) => {
  const m = material(), novas = paginasDasCartas(h);
  m.paginas.push(...novas); m.mudado = Date.now(); salvarMateriais();
  PREPARAR.material();
  falar(novas.length + (novas.length === 1 ? ' página criada' : ' páginas criadas') + ', uma para cada carta. Estão no fim da lista de páginas.');
});
function adicionarPagina(p, semAbrir) {
  const m = material();
  m.paginas.push(p); m.mudado = Date.now(); salvarMateriais();
  if (semAbrir) { PREPARAR.material(); falar(NOME_TIPO[p.tipo] + ' adicionada no fim. Agora são ' + m.paginas.length + ' páginas.'); return; }
  paginaAberta = m.paginas.length - 1;
  ir('pagina');
}
function abrirEscolhaTiragem(titulo, depois) {
  escolhaTiragem = depois;
  $('et-titulo').textContent = titulo;
  ir('escolher-tiragem');
}
PREPARAR['escolher-tiragem'] = () => {
  const ul = $('et-lista');
  ul.innerHTML = '';
  const lista = historico.filter((h) => h.cartas.some(Boolean));
  $('et-vazio').hidden = lista.length > 0;
  lista.forEach((h) => {
    const li = document.createElement('li'), bt = document.createElement('button');
    const d = new Date(h.data), n = h.cartas.filter(Boolean).length;
    bt.textContent = (h.cliente ? h.cliente + ', ' : '') + h.tiragem.nome + ', ' + d.toLocaleDateString('pt-BR') + ' ' + d.toLocaleTimeString('pt-BR', { hour: '2-digit', minute: '2-digit' }) + ', ' + n + (n === 1 ? ' carta' : ' cartas');
    bt.onclick = () => { const f = escolhaTiragem; escolhaTiragem = null; voltar(); if (f) f(h.id === (leitura && leitura.id) ? leitura : h); };
    li.appendChild(bt); ul.appendChild(li);
  });
};

// ---- editor de página
PREPARAR.pagina = () => {
  const m = material(), p = m && m.paginas[paginaAberta];
  if (!p) { ir('material', true); return; }
  $('pg-titulo-tela').textContent = 'Página ' + (paginaAberta + 1) + ' de ' + m.paginas.length + ': ' + NOME_TIPO[p.tipo];
  $('pg-campos-capa').hidden = p.tipo !== 'capa';
  $('pg-campos-tiragem').hidden = p.tipo !== 'tiragem';
  $('pg-campos-texto').hidden = p.tipo === 'capa';
  $('pg-titulo').value = p.titulo || '';
  $('pg-titulo').previousElementSibling.textContent = p.tipo === 'capa' ? 'Título da capa' : 'Título da página (pode deixar vazio)';
  $('pg-texto').value = p.texto || '';
  $('pg-texto-rotulo').textContent = p.tipo === 'carta' ? 'Explicação da carta' : p.tipo === 'tiragem' ? 'Texto embaixo da tiragem (pode deixar vazio)' : 'Texto';
  if (p.tipo === 'capa') { $('pg-subtitulo').value = p.subtitulo || ''; $('pg-cliente').value = p.cliente || ''; $('pg-data').checked = p.data !== false; }
  let sobre = '';
  if (p.tipo === 'tiragem') sobre = p.leitura ? 'Tiragem ' + p.leitura.tiragem.nome + (p.leitura.cliente ? ' de ' + p.leitura.cliente : '') + ', ' + new Date(p.leitura.data).toLocaleDateString('pt-BR') + ': ' + p.leitura.cartas.map((c, i) => c ? (i + 1) + '. ' + c.nome + (c.inv ? ' invertida' : '') : '').filter(Boolean).join('; ') + '.' : 'Nenhuma tiragem escolhida.';
  if (p.tipo === 'carta') sobre = 'Carta ' + p.carta.nome + (p.carta.inv ? ', invertida' : '') + ', posição ' + p.carta.posicao + (p.carta.papel ? ' (' + p.carta.papel + ')' : '') + ' da tiragem ' + p.carta.tiragem + '. A imagem da carta vai grande, com o nome embaixo, e a sua explicação depois.';
  if (p.tipo === 'capa') sobre = 'A capa leva o título grande no meio, a frase embaixo dele, o nome do consulente e a data.';
  if (p.tipo === 'texto') sobre = 'Página só de texto, com título opcional.';
  $('pg-sobre').textContent = sobre;
  $('pg-cima').disabled = paginaAberta === 0;
  $('pg-baixo').disabled = paginaAberta === m.paginas.length - 1;
  $('pg-previa').hidden = true; $('pg-previa').innerHTML = '';
};
function mudarPagina(k, v) {
  const m = material(), p = m && m.paginas[paginaAberta];
  if (!p) return;
  p[k] = v; m.mudado = Date.now(); salvarMateriais();
}
$('pg-titulo').oninput = () => mudarPagina('titulo', $('pg-titulo').value);
$('pg-texto').oninput = () => mudarPagina('texto', $('pg-texto').value);
$('pg-subtitulo').oninput = () => mudarPagina('subtitulo', $('pg-subtitulo').value);
$('pg-cliente').oninput = () => mudarPagina('cliente', $('pg-cliente').value);
$('pg-data').onchange = () => mudarPagina('data', $('pg-data').checked);
$('pg-trocar-tiragem').onclick = () => abrirEscolhaTiragem('Escolha a tiragem para esta página', (h) => {
  const m = material(), p = m.paginas[paginaAberta];
  const tituloEra = !p.titulo || (p.leitura && p.titulo === p.leitura.tiragem.nome);
  p.leitura = copiaDaLeitura(h);
  if (tituloEra) p.titulo = h.tiragem.nome;
  m.mudado = Date.now(); salvarMateriais();
  PREPARAR.pagina();
  falar('Tiragem trocada para ' + h.tiragem.nome + '.');
});
function moverPagina(d) {
  const m = material(), i = paginaAberta, j = i + d;
  if (j < 0 || j >= m.paginas.length) return;
  [m.paginas[i], m.paginas[j]] = [m.paginas[j], m.paginas[i]];
  paginaAberta = j; m.mudado = Date.now(); salvarMateriais();
  PREPARAR.pagina();
  falar('Agora é a página ' + (j + 1) + ' de ' + m.paginas.length + '.');
  setTimeout(() => (d < 0 && j > 0 ? $('pg-cima') : d > 0 && j < m.paginas.length - 1 ? $('pg-baixo') : $('pg-titulo-tela')).focus(), 100);
}
$('pg-cima').onclick = () => moverPagina(-1);
$('pg-baixo').onclick = () => moverPagina(1);
$('pg-duplicar').onclick = () => {
  const m = material();
  m.paginas.splice(paginaAberta + 1, 0, JSON.parse(JSON.stringify(m.paginas[paginaAberta])));
  paginaAberta++; m.mudado = Date.now(); salvarMateriais();
  PREPARAR.pagina();
  falar('Cópia criada: você está nela, página ' + (paginaAberta + 1) + '.');
};
$('pg-apagar').onclick = async () => {
  const m = material();
  if (!(await perguntar('Apagar a página ' + (paginaAberta + 1) + '?', { sim: 'Apagar' }))) return;
  m.paginas.splice(paginaAberta, 1); m.mudado = Date.now(); salvarMateriais();
  voltar();
  falar('Página apagada. Agora são ' + m.paginas.length + '.');
};
$('pg-ouvir').onclick = async () => {
  const m = material(), p = m.paginas[paginaAberta];
  let t = descreverPagina(p, paginaAberta) + '. ';
  if (p.texto && p.texto.trim()) t += 'Começo do texto: ' + p.texto.trim().slice(0, 280) + (p.texto.trim().length > 280 ? '…' : '') + ' ';
  try {
    const folhas = await desenharPagina(m, p, 0, null);
    t += 'No PDF, ' + (folhas === 1 ? 'cabe em uma folha.' : 'ocupa ' + folhas + ' folhas.');
  } catch (e) { /* só o texto */ }
  falar(t, true);
};

// ---- ações do material
$('mt-renomear').onclick = async () => {
  const m = material();
  const nome = await perguntar('Novo nome do material', { campo: true, rotulo: 'Nome', valor: m.nome, sim: 'Mudar' });
  if (!nome) return;
  m.nome = nome; m.mudado = Date.now(); salvarMateriais(); PREPARAR.material(); falar('Nome mudado.');
};
$('mt-duplicar').onclick = async () => {
  const m = material();
  const nome = await perguntar('Nome da cópia', { campo: true, rotulo: 'Nome', valor: m.nome + ' (cópia)', sim: 'Copiar' });
  if (!nome) return;
  const c = JSON.parse(JSON.stringify(m));
  c.id = 'mat' + Date.now().toString(36); c.nome = nome; c.criado = c.mudado = Date.now();
  materiais.unshift(c); salvarMateriais();
  matAberto = c.id; PREPARAR.material();
  falar('Cópia criada e aberta: ' + nome + '.');
};
$('mt-apagar').onclick = async () => {
  const m = material();
  if (!(await perguntar('Apagar o material ' + m.nome + ', com as ' + m.paginas.length + ' páginas? Os PDFs já mandados não somem.', { sim: 'Apagar' }))) return;
  materiais = materiais.filter((x) => x.id !== m.id); salvarMateriais();
  matAberto = null; voltar(); falar('Material apagado.');
};
$('mt-ver').onclick = async () => {
  const m = material(), caixa = $('mt-previa');
  if (ocupadoPdf) return; ocupadoPdf = true;
  caixa.innerHTML = ''; caixa.hidden = false;
  falar('Desenhando as páginas.');
  try {
    let n = 0;
    for (let i = 0; i < m.paginas.length; i++) {
      await desenharPagina(m, m.paginas[i], n, (cv, info) => {
        n++;
        const im = document.createElement('img');
        im.src = cv.toDataURL('image/jpeg', 0.7);
        im.alt = 'Folha ' + n + '. ' + info.textos.map((x) => x.txt).join(' ').slice(0, 600);
        caixa.appendChild(im);
      });
    }
    falar(n + (n === 1 ? ' folha desenhada' : ' folhas desenhadas') + ', logo abaixo do botão.');
  } catch (e) { falar('Não consegui desenhar: ' + e.message, true); }
  ocupadoPdf = false;
};
$('pg-ver').onclick = async () => {
  const m = material(), p = m.paginas[paginaAberta], caixa = $('pg-previa');
  caixa.innerHTML = ''; caixa.hidden = false;
  let n = 0;
  await desenharPagina(m, p, 0, (cv) => { n++; const im = document.createElement('img'); im.src = cv.toDataURL('image/jpeg', 0.7); im.alt = 'Folha ' + n + ' desta página'; caixa.appendChild(im); });
  falar(n === 1 ? 'A página está logo abaixo do botão.' : 'Esta página ocupa ' + n + ' folhas; estão logo abaixo do botão.');
};
let ocupadoPdf = false;
async function fazerPdf(acao) {
  const m = material();
  if (!m || ocupadoPdf) return;
  if (!m.paginas.length) { falar('O material não tem páginas.'); return; }
  ocupadoPdf = true;
  try {
    falar('Montando o PDF. Pode levar alguns segundos por página.', true);
    const folhas = [];
    let n = 0, ultimaFala = Date.now();
    for (let i = 0; i < m.paginas.length; i++) {
      const dentro = [];
      await desenharPagina(m, m.paginas[i], n, (cv, info) => { n++; dentro.push(jpegDoCanvas(cv).then((bytes) => ({ bytes, w: cv.width, h: cv.height, textos: info.textos }))); });
      folhas.push(...(await Promise.all(dentro)));
      if (Date.now() - ultimaFala > 6000) { ultimaFala = Date.now(); falar('Página ' + (i + 1) + ' de ' + m.paginas.length + '.'); }
    }
    const pdf = montarPdf(folhas, m);
    if (!A.pdfComecar(m.nome)) throw new Error('o celular não abriu o arquivo');
    const PEDACO = 3 * 262144;
    for (let i = 0; i < pdf.length; i += PEDACO) {
      if (!A.pdfParte(base64De(pdf.subarray(i, i + PEDACO)))) throw new Error('o celular não gravou o arquivo');
    }
    window.__pdfInfo = { folhas: folhas.length, bytes: pdf.length };
    A.pdfFim(acao);
    if (acao === 'guardar') falar('PDF de ' + folhas.length + (folhas.length === 1 ? ' folha' : ' folhas') + ' pronto. Guardando.');
  } catch (e) { falar('Não consegui montar o PDF: ' + e.message, true); }
  ocupadoPdf = false;
}
$('mt-mandar').onclick = () => fazerPdf('mandar');
$('mt-guardar').onclick = () => fazerPdf('guardar');
window.pdfPronto = (ok, msg) => { if (!ok) falar('Não deu: ' + msg, true); else if (msg) falar(msg, true); };

// ---------------------------------------------------------------- Desenho das folhas
const TAMANHOS = { a4: { w: 1654, h: 2339, pw: 595.28, ph: 841.89, base: 0.0205 }, celular: { w: 1080, h: 1920, pw: 405, ph: 720, base: 0.047 }, quadrado: { w: 1600, h: 1600, pw: 600, ph: 600, base: 0.029 } };
const LETRA = { p: 0.86, m: 1, g: 1.2, gg: 1.45 };

function claro(hex) { const n = parseInt(hex.slice(1), 16); return (0.299 * (n >> 16) + 0.587 * ((n >> 8) & 255) + 0.114 * (n & 255)) > 150; }
function misturar(a, b, t) {
  const x = parseInt(a.slice(1), 16), y = parseInt(b.slice(1), 16);
  const c = [16, 8, 0].map((s) => Math.round(((x >> s) & 255) * (1 - t) + ((y >> s) & 255) * t));
  return 'rgb(' + c.join(',') + ')';
}
function sorteador(semente) { let a = semente >>> 0; return () => { a = (a + 0x6D2B79F5) >>> 0; let t = a; t = Math.imul(t ^ (t >>> 15), t | 1); t ^= t + Math.imul(t ^ (t >>> 7), t | 61); return ((t ^ (t >>> 14)) >>> 0) / 4294967296; }; }

function desenharFundo(ctx, W, H, e, folha) {
  ctx.fillStyle = e.fundo; ctx.fillRect(0, 0, W, H);
  if (e.efeito !== 'liso') {
    const g = ctx.createRadialGradient(W / 2, H * 0.42, 0, W / 2, H * 0.42, Math.max(W, H) * 0.75);
    if (claro(e.fundo)) { g.addColorStop(0, misturar(e.fundo, '#ffffff', 0.5)); g.addColorStop(1, misturar(e.fundo, '#000000', 0.07)); }
    else { g.addColorStop(0, misturar(e.fundo, '#ffffff', 0.1)); g.addColorStop(1, misturar(e.fundo, '#000000', 0.25)); }
    ctx.fillStyle = g; ctx.fillRect(0, 0, W, H);
  }
  if (e.efeito === 'estrelas' || e.efeito === 'lua') {
    const r = sorteador(folha * 7919 + 17), n = Math.round(95 * (W * H) / (1654 * 2339));
    ctx.save(); ctx.fillStyle = e.destaque;
    for (let i = 0; i < n; i++) {
      const x = r() * W, y = r() * H, t = W * (0.0018 + r() * 0.004);
      ctx.globalAlpha = 0.18 + r() * 0.42;
      if (r() < 0.3) { // brilho de quatro pontas
        ctx.beginPath();
        ctx.moveTo(x, y - t * 2.6); ctx.quadraticCurveTo(x, y, x + t * 2.6, y); ctx.quadraticCurveTo(x, y, x, y + t * 2.6);
        ctx.quadraticCurveTo(x, y, x - t * 2.6, y); ctx.quadraticCurveTo(x, y, x, y - t * 2.6); ctx.fill();
      } else { ctx.beginPath(); ctx.arc(x, y, t * 0.6, 0, Math.PI * 2); ctx.fill(); }
    }
    ctx.restore();
  }
  if (e.efeito === 'lua') {
    const R = W * 0.03, c = document.createElement('canvas');
    c.width = c.height = Math.ceil(R * 2.4);
    const k = c.getContext('2d');
    k.fillStyle = e.destaque; k.beginPath(); k.arc(c.width / 2, c.height / 2, R, 0, Math.PI * 2); k.fill();
    k.globalCompositeOperation = 'destination-out';
    k.beginPath(); k.arc(c.width / 2 + R * 0.45, c.height / 2 - R * 0.2, R * 0.88, 0, Math.PI * 2); k.fill();
    ctx.drawImage(c, W / 2 - c.width / 2, H * 0.035);
  }
}
function desenharMoldura(ctx, W, H, e) {
  if (e.moldura === 'nenhuma') return;
  const m = W * 0.04, lw = Math.max(2, W * 0.0018);
  ctx.save(); ctx.strokeStyle = e.destaque; ctx.fillStyle = e.destaque; ctx.lineWidth = lw;
  ctx.strokeRect(m, m, W - 2 * m, H - 2 * m);
  if (e.moldura === 'dupla') ctx.strokeRect(m + lw * 4, m + lw * 4, W - 2 * m - lw * 8, H - 2 * m - lw * 8);
  if (e.moldura === 'cantos') {
    const s = W * 0.06;
    for (const [x, y, sx, sy] of [[m, m, 1, 1], [W - m, m, -1, 1], [m, H - m, 1, -1], [W - m, H - m, -1, -1]]) {
      ctx.save(); ctx.translate(x, y); ctx.scale(sx, sy);
      ctx.lineWidth = lw * 1.4;
      ctx.beginPath(); ctx.moveTo(s * 0.18, s * 0.18); ctx.lineTo(s * 1.25, s * 0.18); ctx.moveTo(s * 0.18, s * 0.18); ctx.lineTo(s * 0.18, s * 1.25); ctx.stroke();
      ctx.lineWidth = lw;
      ctx.beginPath(); ctx.arc(s * 0.55, s * 0.55, s * 0.28, Math.PI, Math.PI * 1.5); ctx.stroke();
      ctx.beginPath(); ctx.arc(s * 0.95, s * 0.36, s * 0.14, Math.PI * 0.9, Math.PI * 2.1); ctx.stroke();
      ctx.beginPath(); ctx.arc(s * 0.36, s * 0.95, s * 0.14, Math.PI * 1.4, Math.PI * 2.6); ctx.stroke();
      ctx.beginPath(); ctx.moveTo(0, -s * 0.14); ctx.lineTo(s * 0.14, 0); ctx.lineTo(0, s * 0.14); ctx.lineTo(-s * 0.14, 0); ctx.closePath(); ctx.fill();
      ctx.restore();
    }
  }
  ctx.restore();
}
function enfeite(ctx, x, y, w, cor, lw) {
  ctx.save(); ctx.strokeStyle = cor; ctx.fillStyle = cor; ctx.lineWidth = lw;
  const d = w * 0.035;
  ctx.beginPath(); ctx.moveTo(x - w / 2, y); ctx.lineTo(x - d * 2, y); ctx.moveTo(x + d * 2, y); ctx.lineTo(x + w / 2, y); ctx.stroke();
  ctx.beginPath(); ctx.moveTo(x, y - d); ctx.lineTo(x + d, y); ctx.lineTo(x, y + d); ctx.lineTo(x - d, y); ctx.closePath(); ctx.fill();
  ctx.restore();
}

/**
 * Desenha uma página do material, que pode virar várias folhas. Para cada folha chama aoTerminar(canvas, {textos}).
 * Sem aoTerminar, só conta as folhas. Devolve quantas folhas a página ocupa. numeroInicial: folhas que vieram antes.
 */
async function desenharPagina(m, p, numeroInicial, aoTerminar) {
  const e = m.estilo, T = TAMANHOS[e.pagina] || TAMANHOS.a4, W = T.w, H = T.h;
  await Promise.all([carregarFonte(e.fonteTitulo), carregarFonte(e.fonteTexto)]);
  const fT = fonteDe(e.fonteTitulo), fX = fonteDe(e.fonteTexto);
  const base = Math.round(W * T.base * (LETRA[e.letra] || 1));
  const lh = Math.round(base * 1.5);
  const mx = Math.round(W * (e.pagina === 'celular' ? 0.085 : 0.11));
  const mt = Math.round(H * 0.06 + (e.efeito === 'lua' ? W * 0.07 : 0) + (e.moldura !== 'nenhuma' ? W * 0.02 : 0));
  const quemAtende = CFG.oraculistaPdf !== false ? (CFG.oraculista || '').trim() : '';
  const rodape = e.numeros || quemAtende || (e.assinatura && (CFG.assinatura || '').trim());
  const mb = Math.round(H * 0.06 + (rodape ? base * 2 : 0) + (e.moldura !== 'nenhuma' ? W * 0.02 : 0));
  const larg = W - 2 * mx;
  const fonteDoTexto = (px, peso, italico) => (italico ? 'italic ' : '') + (peso || 400) + ' ' + Math.round(px) + 'px ' + familiaCss(fX);
  const fonteDoTitulo = (px) => (fT.cursiva ? 400 : fT.negrito) + ' ' + Math.round(px) + 'px ' + familiaCss(fT);
  const tamTitulo = Math.round(base * (fT.cursiva ? 2.3 : 1.75));

  const cv = document.createElement('canvas'); cv.width = W; cv.height = H;
  const ctx = cv.getContext('2d');
  let folhas = 0, y = mt, textos = [], ops = [];
  // as operações de cada folha são guardadas e só desenhadas no fim dela (para o fundo ficar embaixo)
  const novaFolha = () => { ops = []; textos = []; y = mt; };
  const fecharFolha = () => {
    folhas++;
    if (!aoTerminar) return;
    desenharFundo(ctx, W, H, e, numeroInicial + folhas);
    desenharMoldura(ctx, W, H, e);
    for (const o of ops) o();
    marcaDagua(ctx, W, H, e.texto, e.fundo);
    if (rodape) {
      ctx.save(); ctx.globalAlpha = 0.8; ctx.fillStyle = e.texto; ctx.textAlign = 'center'; ctx.textBaseline = 'alphabetic';
      ctx.font = fonteDoTexto(base * 0.8);
      const t = [quemAtende, e.assinatura ? (CFG.assinatura || '').trim() : '', e.numeros ? String(numeroInicial + folhas) : ''].filter((x, k, a) => x && a.indexOf(x) === k).join('   ·   ');
      const yr = H - Math.round(H * 0.045) - (e.moldura !== 'nenhuma' ? W * 0.02 : 0);
      ctx.fillText(t, W / 2, yr);
      textos.push({ txt: t, x: W / 2 - ctx.measureText(t).width / 2, y: yr, px: base * 0.8 });
      ctx.restore();
    }
    aoTerminar(cv, { textos });
  };
  const cabe = (h) => y + h <= H - mb;
  /** texto numa linha: guarda a operação e a posição para a camada invisível do PDF */
  const linha = (txt, font, cor, alinhar, px, justificar) => {
    const yb = y + Math.round(px * 1.05);
    ctx.font = font;
    const largTxt = ctx.measureText(txt).width;
    const x0 = alinhar === 'centro' ? mx + (larg - largTxt) / 2 : alinhar === 'direita' ? mx + larg - largTxt : mx;
    textos.push({ txt, x: justificar ? mx : x0, y: yb, px });
    ops.push(() => {
      ctx.font = font; ctx.fillStyle = cor; ctx.textBaseline = 'alphabetic'; ctx.textAlign = 'left';
      const palavras = txt.split(' ');
      if (justificar && palavras.length > 1) {
        const soma = palavras.reduce((s, w) => s + ctx.measureText(w).width, 0);
        const vao = (larg - soma) / (palavras.length - 1);
        if (vao < ctx.measureText(' ').width * 5) {
          let x = mx;
          for (const w of palavras) { ctx.fillText(w, x, yb); x += ctx.measureText(w).width + vao; }
          return;
        }
      }
      ctx.fillText(txt, x0, yb);
    });
  };
  const titulo = (txt, px, alinhar) => {
    ctx.font = fonteDoTitulo(px);
    const lin = quebrar(ctx, txt, larg);
    const alt = Math.round(px * 1.3);
    for (const l of lin) { if (!cabe(alt)) { fecharFolha(); novaFolha(); } linha(l, fonteDoTitulo(px), e.destaque, alinhar || 'centro', px); y += alt; }
  };
  /** O texto corrido: parágrafos, subtítulos (#) e itens (-). Continua na folha seguinte quando não cabe. */
  const corrido = (texto) => {
    const alinhar = e.alinhar === 'centro' ? 'centro' : 'esquerda', just = e.alinhar === 'justificado';
    for (const bruta of String(texto || '').replace(/\r/g, '').split('\n')) {
      const l = bruta.trim();
      if (!l) { y += Math.round(lh * 0.5); continue; }
      if (/^#+\s*/.test(l)) {
        const t = l.replace(/^#+\s*/, ''), px = Math.round(base * 1.3);
        if (!cabe(px * 1.4 + lh * 2)) { fecharFolha(); novaFolha(); } else y += Math.round(lh * 0.4);
        ctx.font = fonteDoTitulo(px);
        for (const s of quebrar(ctx, t, larg)) { if (!cabe(px * 1.4)) { fecharFolha(); novaFolha(); } linha(s, fonteDoTitulo(px), e.destaque, alinhar, px); y += Math.round(px * 1.4); }
        y += Math.round(lh * 0.15);
        continue;
      }
      const item = /^[-•*]\s+/.test(l);
      const t = item ? l.replace(/^[-•*]\s+/, '') : l;
      const recuo = item ? Math.round(base * 1.4) : 0;
      ctx.font = fonteDoTexto(base);
      const lin = quebrar(ctx, t, larg - recuo);
      lin.forEach((s, k) => {
        if (!cabe(lh)) { fecharFolha(); novaFolha(); }
        const yAntes = y;
        if (recuo) {
          const xb = mx + recuo, font = fonteDoTexto(base), yb = y + Math.round(base * 1.05);
          if (k === 0) { const bx = mx + base * 0.3; ops.push(() => { ctx.font = font; ctx.fillStyle = e.destaque; ctx.fillText('•', bx, yb); }); }
          textos.push({ txt: (k === 0 ? '• ' : '') + s, x: xb, y: yb, px: base });
          ops.push(() => { ctx.font = font; ctx.fillStyle = e.texto; ctx.textAlign = 'left'; ctx.fillText(s, xb, yb); });
        } else linha(s, fonteDoTexto(base), e.texto, alinhar, base, just && k < lin.length - 1);
        y = yAntes + lh;
      });
      y += Math.round(lh * 0.35);
    }
  };
  const imagem = (desenho, w, h, legenda) => { // desenho(ctx, x, y, w, h)
    const x = mx + (larg - w) / 2, yy = y;
    ops.push(() => desenho(ctx, x, yy, w, h));
    if (legenda) textos.push({ txt: legenda, x, y: yy + h * 0.5, px: base * 0.5 });
    y += h;
  };

  novaFolha();
  if (p.tipo === 'capa') {
    // tudo centralizado na altura da folha
    const blocos = [];
    ctx.font = fonteDoTitulo(base * (fT.cursiva ? 4.2 : 3.1));
    const pxT = Math.round(base * (fT.cursiva ? 4.2 : 3.1));
    const linT = quebrar(ctx, p.titulo || '', larg);
    linT.forEach((l) => blocos.push({ h: Math.round(pxT * 1.25), f: () => linha(l, fonteDoTitulo(pxT), e.destaque, 'centro', pxT) }));
    const pxS = Math.round(base * 1.5);
    if (p.subtitulo) {
      blocos.push({ h: Math.round(lh * 0.6) });
      ctx.font = fonteDoTexto(pxS, 400, true);
      quebrar(ctx, p.subtitulo, larg * 0.9).forEach((l) => blocos.push({ h: Math.round(pxS * 1.4), f: () => linha(l, fonteDoTexto(pxS, 400, true), e.texto, 'centro', pxS) }));
    }
    blocos.push({ h: Math.round(lh * 1.6), f: () => { const yy = y + lh * 0.8; ops.push(() => enfeite(ctx, W / 2, yy, larg * 0.55, e.destaque, Math.max(2, W * 0.0018))); } });
    if (p.cliente) {
      const pxC = Math.round(base * 1.7);
      blocos.push({ h: Math.round(pxC * 1.4), f: () => linha('para ' + p.cliente, fonteDoTitulo(pxC), e.texto, 'centro', pxC) });
    }
    if (quemAtende) {
      const pxO = Math.round(base * 1.15);
      blocos.push({ h: Math.round(pxO * 1.6), f: () => linha('Leitura feita por ' + quemAtende, fonteDoTexto(pxO, 400, true), e.destaque, 'centro', pxO) });
    }
    if (p.data !== false) blocos.push({ h: Math.round(lh * 1.2), f: () => linha(new Date().toLocaleDateString('pt-BR', { day: 'numeric', month: 'long', year: 'numeric' }), fonteDoTexto(base), e.texto, 'centro', base) });
    const total = blocos.reduce((s, b) => s + b.h, 0);
    y = Math.max(mt, Math.round((H - total) / 2 - H * 0.03));
    for (const b of blocos) { if (b.f) b.f(); y += b.h; }
    fecharFolha();
    return folhas;
  }

  if (p.titulo) { titulo(p.titulo, tamTitulo); y += Math.round(lh * 0.5); }

  if (p.tipo === 'tiragem' && p.leitura) {
    const l = p.leitura;
    // a tiragem desenhada pelo próprio app, sem título e com o fundo transparente
    const salvo = { fundo: CFG.fundo, titulo: CFG.titulo, data: CFG.data, assinatura: CFG.assinatura, tamanho: CFG.tamanho, oraculistaImagem: CFG.oraculistaImagem };
    let tir;
    try {
      FUNDOS._pdf = ['rgba(0,0,0,0)', e.texto, e.destaque];
      Object.assign(CFG, { fundo: '_pdf', titulo: false, data: false, assinatura: '', tamanho: '420', oraculistaImagem: false });
      const c = await desenharTiragem(l);
      tir = document.createElement('canvas'); tir.width = c.width; tir.height = c.height;
      tir.getContext('2d').drawImage(c, 0, 0);
    } finally { Object.assign(CFG, salvo); delete FUNDOS._pdf; }
    const espaco = H - mb - y;
    const maxH = (p.texto && p.texto.trim()) ? Math.max(espaco * 0.62, H * 0.3) : espaco;
    let w = larg, h = w * tir.height / tir.width;
    if (h > maxH) { h = maxH; w = h * tir.width / tir.height; }
    if (!cabe(h)) { fecharFolha(); novaFolha(); }
    imagem((k, x, yy, ww, hh) => k.drawImage(tir, x, yy, ww, hh), w, h, 'Imagem da tiragem: ' + l.cartas.map((c, i) => c ? (i + 1) + '. ' + (l.tiragem.pos[i] && l.tiragem.pos[i].papel ? l.tiragem.pos[i].papel + ': ' : '') + c.nome + (c.inv ? ' (invertida)' : '') : '').filter(Boolean).join('; '));
    y += Math.round(lh * 0.6);
  }

  if (p.tipo === 'carta' && p.carta) {
    const c = p.carta, b = acharBaralho(c.baralhoId);
    const im = b ? await carregarImagem(urlCarta(b, acharCarta(b, c.id) || c)) : null;
    const prop = b ? b.proporcao : 350 / 600;
    let h = Math.round((H - mt - mb) * (e.pagina === 'quadrado' ? 0.42 : 0.4)), w = Math.round(h * prop);
    if (w > larg * 0.8) { w = Math.round(larg * 0.8); h = Math.round(w / prop); }
    if (!cabe(h)) { fecharFolha(); novaFolha(); }
    imagem((k, x, yy, ww, hh) => {
      k.save();
      k.translate(x + ww / 2, yy + hh / 2);
      if (c.inv) k.rotate(Math.PI);
      const r = ww * 0.045;
      k.shadowColor = 'rgba(0,0,0,0.45)'; k.shadowBlur = ww * 0.06; k.shadowOffsetY = ww * 0.02;
      caixaArredondada(k, -ww / 2, -hh / 2, ww, hh, r); k.fillStyle = '#fff'; k.fill();
      k.shadowColor = 'transparent';
      caixaArredondada(k, -ww / 2, -hh / 2, ww, hh, r); k.clip();
      if (im) { const s = Math.min(ww / im.width, hh / im.height); k.fillStyle = '#000'; k.fillRect(-ww / 2, -hh / 2, ww, hh); k.drawImage(im, -im.width * s / 2, -im.height * s / 2, im.width * s, im.height * s); }
      else { k.fillStyle = '#f2ead8'; k.fillRect(-ww / 2, -hh / 2, ww, hh); k.fillStyle = '#333'; k.font = '600 ' + Math.round(ww * 0.09) + 'px sans-serif'; k.textAlign = 'center'; k.fillText(c.nome, 0, 0); }
      k.restore();
    }, w, h, 'Imagem da carta ' + c.nome + (c.inv ? ', invertida' : ''));
    y += Math.round(lh * 0.5);
    const pxN = Math.round(base * 1.3);
    linha(c.nome + (c.inv ? ' (invertida)' : ''), fonteDoTitulo(pxN), e.destaque, 'centro', pxN); y += Math.round(pxN * 1.4);
    if (c.papel && c.papel.replace(/ \(.*\)/, '') !== p.titulo) { linha(c.papel, fonteDoTexto(base * 0.95, 400, true), e.texto, 'centro', base * 0.95); y += lh; }
    y += Math.round(lh * 0.5);
  }

  corrido(p.texto);
  fecharFolha();
  return folhas;
}

function jpegDoCanvas(cv) {
  return new Promise((ok, erro) => cv.toBlob((b) => {
    if (!b) { erro(new Error('a imagem da folha não saiu')); return; }
    b.arrayBuffer().then((buf) => ok(new Uint8Array(buf)), erro);
  }, 'image/jpeg', 0.9));
}

// ---------------------------------------------------------------- PDF (escrito à mão: imagens JPEG + texto invisível)
const WIN_ANSI = { '€': 0x80, '‚': 0x82, 'ƒ': 0x83, '„': 0x84, '…': 0x85, '†': 0x86, '‡': 0x87, 'ˆ': 0x88, '‰': 0x89, 'Š': 0x8A, '‹': 0x8B, 'Œ': 0x8C, 'Ž': 0x8E,
  '‘': 0x91, '’': 0x92, '“': 0x93, '”': 0x94, '•': 0x95, '–': 0x96, '—': 0x97, '˜': 0x98, '™': 0x99, 'š': 0x9A, '›': 0x9B, 'œ': 0x9C, 'ž': 0x9E, 'Ÿ': 0x9F };
function textoPdf(s) {
  let o = '';
  for (const ch of s) {
    let c = ch.codePointAt(0);
    if (WIN_ANSI[ch]) c = WIN_ANSI[ch];
    else if (c > 255 || (c >= 0x80 && c < 0xA0)) c = 0x3F;
    const x = String.fromCharCode(c);
    o += x === '(' || x === ')' || x === '\\' ? '\\' + x : x;
  }
  return o;
}
function bytesLatin1(s) { const b = new Uint8Array(s.length); for (let i = 0; i < s.length; i++) b[i] = s.charCodeAt(i) & 255; return b; }
function hexUtf16(s) { let h = 'FEFF'; for (let i = 0; i < s.length; i++) h += s.charCodeAt(i).toString(16).toUpperCase().padStart(4, '0'); return '<' + h + '>'; }
const num = (x) => (Math.round(x * 100) / 100).toString();

function montarPdf(folhas, m) {
  const T = TAMANHOS[m.estilo.pagina] || TAMANHOS.a4;
  const partes = [], offs = [];
  let pos = 0;
  const add = (x) => { const b = typeof x === 'string' ? bytesLatin1(x) : x; partes.push(b); pos += b.length; };
  const obj = (n, corpo) => { offs[n] = pos; add(n + ' 0 obj\n'); add(corpo); add('\nendobj\n'); };
  const total = 4 + folhas.length * 3;
  add('%PDF-1.4\n%\xE2\xE3\xCF\xD3\n');
  const kids = folhas.map((f, i) => (7 + i * 3) + ' 0 R').join(' ');
  obj(1, '<< /Type /Catalog /Pages 2 0 R /Lang (pt-BR) >>');
  obj(2, '<< /Type /Pages /Kids [' + kids + '] /Count ' + folhas.length + ' >>');
  obj(3, '<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>');
  obj(4, '<< /Title ' + hexUtf16(m.nome) + ' ' + (m.autor !== undefined ? '/Author ' + hexUtf16(m.autor) + ' ' : '') + '/Creator ' + hexUtf16(m.autor !== undefined ? m.autor : 'Ânima') + ' /Producer ' + hexUtf16(m.autor !== undefined ? m.autor : 'Ânima') + ' >>');
  folhas.forEach((f, i) => {
    const nImg = 5 + i * 3, nCont = 6 + i * 3, nPag = 7 + i * 3;
    const k = T.pw / f.w;
    offs[nImg] = pos;
    add(nImg + ' 0 obj\n<< /Type /XObject /Subtype /Image /Width ' + f.w + ' /Height ' + f.h + ' /ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode /Length ' + f.bytes.length + ' >>\nstream\n');
    add(f.bytes); add('\nendstream\nendobj\n');
    let c = 'q ' + num(T.pw) + ' 0 0 ' + num(T.ph) + ' 0 0 cm /Im Do Q\nBT 3 Tr\n';
    for (const t of f.textos) {
      if (!t.txt) continue;
      c += '/F1 ' + num(Math.max(1, t.px * k)) + ' Tf 1 0 0 1 ' + num(t.x * k) + ' ' + num(T.ph - t.y * k) + ' Tm (' + textoPdf(t.txt) + ') Tj\n';
    }
    c += 'ET';
    const cb = bytesLatin1(c);
    obj(nCont, '<< /Length ' + cb.length + ' >>\nstream\n' + c + '\nendstream');
    obj(nPag, '<< /Type /Page /Parent 2 0 R /MediaBox [0 0 ' + num(T.pw) + ' ' + num(T.ph) + '] /Resources << /XObject << /Im ' + nImg + ' 0 R >> /Font << /F1 3 0 R >> >> /Contents ' + nCont + ' 0 R >>');
  });
  const inicioXref = pos;
  let x = 'xref\n0 ' + (total + 1) + '\n0000000000 65535 f \n';
  for (let n = 1; n <= total; n++) x += String(offs[n]).padStart(10, '0') + ' 00000 n \n';
  add(x + 'trailer\n<< /Size ' + (total + 1) + ' /Root 1 0 R /Info 4 0 R >>\nstartxref\n' + inicioXref + '\n%%EOF\n');
  const tudo = new Uint8Array(pos);
  let o = 0;
  for (const p of partes) { tudo.set(p, o); o += p.length; }
  return tudo;
}
function base64De(bytes) {
  let s = '';
  for (let i = 0; i < bytes.length; i += 0x8000) s += String.fromCharCode.apply(null, bytes.subarray(i, i + 0x8000));
  return btoa(s);
}
