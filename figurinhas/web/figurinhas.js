// Figurinhas Acessíveis (nome provisório): figurinhas de WhatsApp com descrição para leitor de tela.
// A descrição vai no texto de acessibilidade da figurinha (o TalkBack lê), não escrita na imagem.
'use strict';

// ---------------------------------------------------------------- ponte
let seq = 0;
const esperando = {};
function pedir(acao, args) {
  return new Promise((ok, erro) => {
    const id = 'p' + (++seq);
    esperando[id] = { ok, erro };
    window.Fig.pedir(id, acao, JSON.stringify(args || {}));
  });
}
window.figVolta = (id, ok, dado) => {
  const e = esperando[id];
  if (!e) return;
  delete esperando[id];
  ok ? e.ok(dado) : e.erro(new Error(dado || 'erro'));
};
window.figEvento = (tipo, d) => {
  if (tipo === 'chegou') aberto(d, 'Chegou ' + (d.tipo === 'video' ? 'um vídeo' : 'uma imagem') + (d.fila ? '. Depois dela, mais ' + d.fila + ' na fila' : '') + '.');
  else if (tipo === 'atualizacao') atualizacaoEvento(d);
  else if (tipo === 'erro' || tipo === 'aviso') avisar(d.texto);
};

// ---------------------------------------------------------------- utilidades
const $ = s => document.querySelector(s);
const tela = $('#tela');
let estado = {}, atual = 'inicio';
function avisar(t) {
  const a = $('#aviso');
  a.textContent = '';
  setTimeout(() => { a.textContent = t; a.classList.add('visivel'); }, 60);
  clearTimeout(avisar.t);
  avisar.t = setTimeout(() => a.classList.remove('visivel'), 8000);
}
function esc(s) { return String(s == null ? '' : s).replace(/[&<>"]/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' }[c])); }
async function tentar(f, msgOk) {
  try { const r = await f(); if (msgOk) avisar(msgOk); return r; }
  catch (e) { avisar('Não deu: ' + e.message); return undefined; }
}
function botao(texto, f, cls) { const b = document.createElement('button'); b.textContent = texto; if (cls) b.className = cls; b.onclick = f; return b; }
function juntarRotulos(raiz = tela) {
  raiz.querySelectorAll('label[for]').forEach(l => {
    const c = document.getElementById(l.htmlFor);
    if (!c) return;
    c.setAttribute('aria-label', l.textContent.trim());
    l.setAttribute('aria-hidden', 'true');
  });
}
function rodape(...botoes) {
  const r = $('#rodape');
  r.innerHTML = '';
  botoes.filter(Boolean).forEach(b => r.append(b));
  r.hidden = !r.children.length;
  document.body.classList.toggle('com-rodape', !r.hidden);
}
function focarTitulo() { const h = tela.querySelector('h2'); if (h) { h.tabIndex = -1; h.focus(); } }
function plural(n, um, varios) { return n + ' ' + (n === 1 ? um : varios); }
function seg(s) { s = Math.round(s * 10) / 10; return s < 60 ? String(s).replace('.', ',') + ' segundos' : Math.floor(s / 60) + ' min ' + Math.round(s % 60) + ' s'; }
// texto que o TalkBack lê, igual ao do Java (Pacotes.acessivel)
function acessivel(descricao, escrito) {
  let d = (descricao || '').trim(), e = (escrito || '').trim();
  if (!e) return d;
  if (!d) return 'Escrito: ' + e;
  return d.replace(/[.\s]+$/, '') + '. Escrito: ' + e;
}
function emojisDe(t) {
  t = (t || '').replace(/[\s,]+/g, '');
  const partes = window.Intl && Intl.Segmenter ? Array.from(new Intl.Segmenter('pt', { granularity: 'grapheme' }).segment(t), s => s.segment) : Array.from(t);
  return partes.filter(p => /\p{Extended_Pictographic}|\p{Regional_Indicator}/u.test(p)).slice(0, 3);
}

// ---------------------------------------------------------------- navegação
const pilha = [];
async function ir(nome, semPilha) {
  if (!semPilha && nome !== atual) pilha.push(atual);
  atual = nome;
  document.querySelectorAll('nav button').forEach(b => { if (b.dataset.ir === nome) b.setAttribute('aria-current', 'page'); else b.removeAttribute('aria-current'); });
  estado = (await tentar(() => pedir('estado'))) || estado;
  tela.innerHTML = '';
  rodape();
  await (TELAS[nome] || TELAS.inicio)();
  juntarRotulos();
  if (!semPilha) focarTitulo();
}
window.figVoltar = () => { if (!pilha.length) return false; ir(pilha.pop(), true).then(focarTitulo); return true; };
document.querySelectorAll('nav button').forEach(b => b.onclick = () => ir(b.dataset.ir));

const TELAS = {};

// ---------------------------------------------------------------- abrir imagens
// o que está sendo feito: {pacote, figurinha} quando muda uma figurinha que já existe; pacoteAlvo: onde salvar
let editando = null, pacoteAlvo = '', video = null, rasc = null;

async function escolher(de) {
  try {
    const r = await pedir(de === 'camera' ? 'camera' : 'escolher', { de });
    aberto(r, '');
  } catch (e) { if (!/nada escolhido|nenhuma foto/.test(e.message)) avisar('Não deu: ' + e.message); }
}
function aberto(r, msg) {
  editando = null;
  if (r.tipo === 'video') { video = r; ir('video'); avisar((msg ? msg + ' ' : '') + 'Vídeo de ' + seg(r.segundos) + '. Escolha um quadro para figurinha parada, ou um trecho para animada.'); return; }
  ir('criar');
  avisar((msg ? msg + ' ' : '') + ({ parada: 'Imagem aberta.', animada: 'Animação aberta.', importada: 'Figurinha animada aberta.' }[r.tipo] || 'Aberta.')
    + (estado.chave ? ' Toque em Descrever com IA, ou escreva a descrição.' : ' Escreva a descrição.'));
}
function botoesDeAbrir(l) {
  l.append(botao('Escolher da galeria', () => escolher('galeria'), 'principal'),
    botao('Tirar foto', () => escolher('camera')),
    botao('Escolher vídeo', () => escolher('video')));
}

// ---------------------------------------------------------------- início
TELAS.inicio = async () => {
  const ps = (await tentar(() => pedir('pacotes'))) || [];
  tela.innerHTML = `<h2>Início</h2>
  <div class="cartao"><p>Crie figurinhas para o WhatsApp com descrição: quem usa leitor de tela ouve o que tem na figurinha.</p>
  <p class="suave">${plural(ps.length, 'pacote', 'pacotes')}. ${estado.chave ? 'IA pronta para descrever.' : 'Sem chave de IA: você escreve as descrições, ou põe uma chave em Mais.'}${estado.whatsapp ? '' : ' Não achei o WhatsApp neste celular.'}</p></div>
  <div class="cartao" id="c-at" hidden><h3>Atualização</h3><p id="at-and"></p><div class="linha" id="l-at"></div></div>
  <h2>Nova figurinha</h2>
  <p class="suave">Foto, GIF, figurinha, ou um quadro ou trecho de vídeo. Também dá para compartilhar uma imagem de outro app para cá.</p>
  <div class="linha" id="l-novo"></div>
  ${ps.length ? '<h2>Seus pacotes</h2><div id="l-pac"></div>' : ''}`;
  pacoteAlvo = '';
  botoesDeAbrir($('#l-novo'));
  const l = $('#l-pac');
  if (l) ps.forEach(p => l.append(botaoPacote(p)));
  atualizacaoCartao();
};

function botaoPacote(p) {
  return botao(p.nome + ': ' + plural(p.quantas, 'figurinha', 'figurinhas') + (p.animado ? ', animadas' : '') + (p.noWhatsapp ? ', já no WhatsApp' : ''),
    () => { pacoteAberto = p.id; ir('pacote'); }, 'escolha');
}

// ---------------------------------------------------------------- vídeo
TELAS.video = async () => {
  if (!video) return TELAS.inicio();
  const max = Math.max(1, Math.floor(video.segundos));
  tela.innerHTML = `<h2>Vídeo</h2>
  <p>Vídeo de ${seg(video.segundos)}.</p>
  <h3>Um quadro: figurinha parada</h3>
  <p class="suave">Mostro 8 momentos do vídeo. Peça para a IA dizer o que tem em cada um, e use o que quiser.</p>
  <div class="linha" id="l-vq"></div><div id="quadros"></div>
  <h3>Um trecho: figurinha animada</h3>
  <p class="suave">Até 10 segundos. Trechos curtos, de 2 a 4 segundos, ficam mais leves e nítidos.</p>
  <label for="v-ini">Começa no segundo</label><input type="number" id="v-ini" min="0" max="${max}" step="0.5" value="0" inputmode="decimal">
  <label for="v-dur">Duração</label><select id="v-dur">${[1, 2, 3, 4, 5, 6, 8, 10].map(s => `<option value="${s}" ${s === 3 ? 'selected' : ''}>${plural(s, 'segundo', 'segundos')}</option>`).join('')}</select>
  <div class="linha" id="l-tr"></div>`;
  $('#l-vq').append(botao('Ver quadros', verQuadros, 'principal'));
  $('#l-tr').append(botao('Usar este trecho', async () => {
    const ini = Math.max(0, parseFloat(($('#v-ini').value || '0').replace(',', '.')) || 0);
    avisar('Preparando o trecho.');
    const r = await tentar(() => pedir('usarTrecho', { inicio: Math.round(ini * 1000), duracao: parseInt($('#v-dur').value, 10) * 1000 }));
    if (r) aberto(r, 'Trecho pronto.');
  }));
};
async function verQuadros() {
  avisar('Tirando os quadros do vídeo.');
  const qs = await tentar(() => pedir('quadros', { quantos: 8 }));
  if (!qs) return;
  const c = $('#quadros');
  c.innerHTML = '';
  qs.forEach((q, i) => {
    const d = document.createElement('div');
    d.className = 'cartao fig';
    d.innerHTML = `<img class="mini" alt="" src="${q.imagem}"><div><p id="q-${i}">Quadro em ${seg(q.ms / 1000)}.</p><div class="linha"></div></div>`;
    const l = d.querySelector('.linha');
    if (estado.chave) l.append(botao('O que tem neste quadro?', async () => {
      avisar('Perguntando para a IA.');
      const t = await tentar(() => pedir('descreverQuadro', { ms: q.ms }));
      if (t) { d.querySelector('p').textContent = 'Quadro em ' + seg(q.ms / 1000) + ': ' + t; avisar(t); }
    }));
    l.append(botao('Usar este quadro', async () => { const r = await tentar(() => pedir('usarQuadro', { ms: q.ms })); if (r) aberto(r, 'Quadro escolhido.'); }));
    c.append(d);
  });
  avisar(plural(qs.length, 'quadro', 'quadros') + ' prontos, abaixo do botão.');
}

// ---------------------------------------------------------------- criar ou mudar uma figurinha
TELAS.criar = async () => {
  rasc = await tentar(() => pedir('rascunho', editando ? { enquadrar: editando.enquadrar } : {}));
  if (!rasc) return TELAS.inicio();
  const f = editando || {};
  const importada = rasc.tipo === 'importada';
  const ps = ((await tentar(() => pedir('pacotes'))) || []).filter(p => p.animado === (rasc.tipo !== 'parada') && (p.quantas < 30 || (editando && p.id === editando.pacote)));
  const nomeTipo = { parada: 'Figurinha parada', animada: 'Figurinha animada', importada: 'Figurinha animada pronta' }[rasc.tipo];
  tela.innerHTML = `<h2>${editando ? 'Mudar figurinha' : 'Nova figurinha'}</h2>
  <p class="suave">${nomeTipo}${rasc.origem ? ', de ' + esc(rasc.origem) : ''}.</p>
  <img id="previa" class="previa" alt="" src="${rasc.previa}">
  <label for="f-desc">Descrição (o que o leitor de tela fala)</label>
  <textarea id="f-desc" placeholder="Por exemplo: O diabo sorrindo maliciosamente com uma caneca de chope na mão">${esc(f.descricao || '')}</textarea>
  <p id="f-cont" class="contador suave" aria-live="off"></p>
  <div class="linha" id="l-ia"></div>
  ${importada ? '' : `<label for="f-escr">Escrever na figurinha (opcional; também entra na descrição)</label>
  <input type="text" id="f-escr" value="${esc(f.escrito || '')}">
  <label for="f-pos">Onde escrever</label><select id="f-pos"><option value="baixo">Embaixo</option><option value="cima">Em cima</option><option value="meio">No meio</option></select>
  <label for="f-enq">Imagem</label><select id="f-enq"><option value="inteira">Inteira, com bordas transparentes</option><option value="preencher">Preencher o quadrado, cortando as sobras</option></select>`}
  <label for="f-emo">Emojis (de 1 a 3; o WhatsApp usa na busca)</label>
  <input type="text" id="f-emo" value="${esc((f.emojis || []).join(' '))}">
  ${editando ? '' : `<label for="f-pac">Pacote</label><select id="f-pac">${ps.map(p => `<option value="${esc(p.id)}">${esc(p.nome)} (${p.quantas})</option>`).join('')}<option value="">Novo pacote</option></select>
  <div id="c-novo"><label for="f-npac">Nome do pacote novo</label><input type="text" id="f-npac" value="${rasc.tipo === 'parada' ? 'Minhas figurinhas' : 'Minhas animadas'}"></div>`}`;
  if (!importada) {
    $('#f-pos').value = f.posicao || 'baixo';
    $('#f-enq').value = f.enquadrar || 'inteira';
    ['#f-pos', '#f-enq'].forEach(s => $(s).onchange = atualizarPrevia);
    $('#f-escr').onchange = atualizarPrevia;
    $('#f-escr').oninput = contar;
  }
  $('#f-desc').oninput = contar;
  const sel = $('#f-pac');
  if (sel) {
    if (pacoteAlvo && ps.some(p => p.id === pacoteAlvo)) sel.value = pacoteAlvo;
    const mostrar = () => { $('#c-novo').hidden = sel.value !== ''; };
    sel.onchange = mostrar; mostrar();
  }
  const l = $('#l-ia');
  if (estado.chave) l.append(botao('Descrever com IA', descreverIA, editando || f.descricao ? '' : 'principal'));
  l.append(botao('Ouvir como vai ficar', () => avisar(textoFinal() || 'Ainda sem descrição.')));
  if (estado.chave) l.append(botao('Encurtar com IA', encurtarIA));
  rodape(botao('Salvar', salvar, 'principal'), botao('Cancelar', () => { editando = null; figVoltar() || ir('inicio', true); }));
  contar();
  altPrevia();
};
function textoFinal() { return acessivel($('#f-desc').value, $('#f-escr') ? $('#f-escr').value : ''); }
function contar() {
  const n = textoFinal().length, lim = rasc ? rasc.limite : 125;
  const c = $('#f-cont');
  c.textContent = n + ' de ' + lim + ' letras' + (n > lim ? ': passou do limite do WhatsApp, encurte.' : '.');
  c.classList.toggle('passou', n > lim);
  altPrevia();
}
function altPrevia() { const p = $('#previa'); if (p) p.alt = 'Prévia: ' + (textoFinal() || 'sem descrição ainda'); }
async function atualizarPrevia() {
  const r = await tentar(() => pedir('previa', { enquadrar: $('#f-enq').value, escrito: $('#f-escr').value, posicao: $('#f-pos').value }));
  if (r) $('#previa').src = r;
}
async function descreverIA() {
  avisar('Descrevendo. Leva alguns segundos.');
  const r = await tentar(() => pedir('descrever', { enquadrar: $('#f-enq') ? $('#f-enq').value : 'inteira', escrito: $('#f-escr') ? $('#f-escr').value : '' }));
  if (!r) return;
  let d = (r.descricao || '').trim();
  const t = (r.texto_na_imagem || '').trim();
  const meu = $('#f-escr') ? $('#f-escr').value.trim() : '';
  if (t && t.toLowerCase() !== meu.toLowerCase()) d = d.replace(/[.\s]+$/, '') + '. Escrito: ' + t;
  $('#f-desc').value = d;
  if (!$('#f-emo').value.trim() && r.emojis && r.emojis.length) $('#f-emo').value = [].concat(r.emojis).join(' ');
  contar();
  avisar('Descrição: ' + textoFinal() + (textoFinal().length > rasc.limite ? '. Ficou grande demais; toque em Encurtar com IA.' : '. Pode mudar o texto se quiser.'));
}
async function encurtarIA() {
  const escrito = $('#f-escr') ? $('#f-escr').value.trim() : '';
  const lim = rasc.limite - (escrito ? escrito.length + 11 : 0);
  const d = $('#f-desc').value.trim();
  if (!d) { avisar('Ainda não tem descrição.'); return; }
  if (d.length <= lim) { avisar('Já cabe: ' + textoFinal().length + ' de ' + rasc.limite + ' letras.'); return; }
  avisar('Encurtando.');
  const r = await tentar(() => pedir('encurtar', { texto: d, limite: Math.max(30, lim) }));
  if (r) { $('#f-desc').value = r; contar(); avisar('Ficou: ' + textoFinal()); }
}
async function salvar() {
  const desc = $('#f-desc').value.trim(), escrito = $('#f-escr') ? $('#f-escr').value.trim() : '';
  if (!desc && !escrito) { avisar('Falta a descrição.'); $('#f-desc').focus(); return; }
  if (textoFinal().length > rasc.limite) { avisar('A descrição passou do limite: ' + textoFinal().length + ' de ' + rasc.limite + ' letras. Encurte.'); $('#f-desc').focus(); return; }
  const a = {
    descricao: desc, escrito, posicao: $('#f-pos') ? $('#f-pos').value : 'baixo', enquadrar: $('#f-enq') ? $('#f-enq').value : 'inteira',
    emojis: emojisDe($('#f-emo').value)
  };
  if (editando) { a.pacote = editando.pacote; a.figurinha = editando.id; }
  else { a.pacote = $('#f-pac').value; a.nomePacote = $('#f-npac').value.trim() || 'Minhas figurinhas'; }
  avisar('Salvando.');
  const r = await tentar(() => pedir('salvar', a));
  if (!r) return;
  pacoteAlvo = r.pacote;
  const eraEdicao = !!editando;
  editando = null;
  let msg = eraEdicao ? 'Figurinha mudada.' : 'Salva em ' + r.nome + ', que agora tem ' + plural(r.quantas, 'figurinha', 'figurinhas') + '.';
  if (!eraEdicao && r.quantas < 3) msg += ' O WhatsApp pede pelo menos 3 para adicionar o pacote.';
  if (r.fila) {
    const p = await tentar(() => pedir('proximaDaFila'));
    if (p) { aberto(p, msg + ' Próxima imagem' + (p.fila ? ', depois dela mais ' + p.fila : '') + '.'); return; }
  }
  pacoteAberto = r.pacote;
  pilha.length = 0;
  pilha.push('inicio');
  await ir('pacote', true);
  focarTitulo();
  avisar(msg);
}

// ---------------------------------------------------------------- pacotes
let pacoteAberto = '';
TELAS.pacotes = async () => {
  const ps = (await tentar(() => pedir('pacotes'))) || [];
  tela.innerHTML = `<h2>Pacotes</h2>
  <p class="suave">Cada pacote tem de 3 a 30 figurinhas, todas paradas ou todas animadas: é a regra do WhatsApp.</p>
  <div id="l-pac"></div><div class="linha" id="l-np"></div>`;
  ps.forEach(p => $('#l-pac').append(botaoPacote(p)));
  if (!ps.length) $('#l-pac').innerHTML = '<p>Nenhum pacote ainda. Salve a primeira figurinha e ele nasce.</p>';
  $('#l-np').append(botao('Novo pacote de figurinhas paradas', () => novoPacote(false)), botao('Novo pacote de animadas', () => novoPacote(true)));
};
async function novoPacote(animado) {
  const nome = prompt('Nome do pacote', animado ? 'Minhas animadas' : 'Minhas figurinhas');
  if (!nome) return;
  const p = await tentar(() => pedir('novoPacote', { nome, animado }));
  if (p) { pacoteAberto = p.id; ir('pacote'); }
}

TELAS.pacote = async () => {
  const p = await tentar(() => pedir('pacote', { id: pacoteAberto }));
  if (!p) return TELAS.pacotes();
  const fs = p.figurinhas;
  tela.innerHTML = `<h2>${esc(p.nome)}</h2>
  <p class="suave">${plural(fs.length, 'figurinha', 'figurinhas')} ${p.animado ? 'animadas' : 'paradas'}${p.autor ? ', de ' + esc(p.autor) : ''}. ${p.noWhatsapp ? 'Já está no WhatsApp: as mudanças chegam lá sozinhas.' : fs.length < 3 ? 'Faltam ' + (3 - fs.length) + ' para poder ir ao WhatsApp.' : 'Ainda não está no WhatsApp.'}</p>
  <div class="linha" id="l-pa"></div>
  <h3>Figurinhas</h3><div id="l-fig"></div>
  <h3>Pacote</h3><div class="linha" id="l-pb"></div>`;
  const a = $('#l-pa');
  if (fs.length < 30) a.append(botao('Nova figurinha neste pacote', () => { pacoteAlvo = p.id; ir('pacoteNova'); }, p.noWhatsapp || fs.length < 3 ? 'principal' : ''));
  if (!p.noWhatsapp) a.append(botao('Adicionar ao WhatsApp', () => adicionarWhatsapp(p), fs.length >= 3 ? 'principal' : ''));
  const l = $('#l-fig');
  if (!fs.length) l.innerHTML = '<p>Nenhuma ainda.</p>';
  fs.forEach((f, i) => {
    const d = document.createElement('div');
    d.className = 'cartao fig';
    d.innerHTML = `<img class="mini" alt="" src="${f.imagem || ''}"><div><p><strong>${i + 1}.</strong> ${esc(f.acessivel)}</p><p class="suave">${esc((f.emojis || []).join(' '))} ${Math.round((f.tamanho || 0) / 1024)} KB</p><div class="linha"></div></div>`;
    const b = d.querySelector('.linha');
    b.append(botao('Mudar', async () => {
      const r = await tentar(() => pedir('editar', { pacote: p.id, figurinha: f.id }));
      if (r) { editando = Object.assign({ pacote: p.id }, r); ir('criar'); }
    }));
    if (i > 0) b.append(botao('Subir', () => mover(p.id, f.id, -1, i)));
    if (i < fs.length - 1) b.append(botao('Descer', () => mover(p.id, f.id, 1, i)));
    b.append(botao('Apagar', async () => {
      if (!confirm('Apagar a figurinha ' + (i + 1) + ': ' + f.acessivel + '?')) return;
      if (await tentar(() => pedir('apagarFigurinha', { pacote: p.id, figurinha: f.id }), 'Apagada.') !== undefined) ir('pacote', true);
    }));
    l.append(d);
  });
  $('#l-pb').append(
    botao('Renomear', async () => {
      const nome = prompt('Nome do pacote', p.nome);
      if (nome == null) return;
      const autor = prompt('Autor (aparece no WhatsApp; pode deixar vazio)', p.autor || '');
      if (await tentar(() => pedir('renomear', { id: p.id, nome, autor: autor || '' }), 'Pronto.') !== undefined) ir('pacote', true);
    }),
    botao('Apagar pacote', async () => {
      if (!confirm('Apagar o pacote ' + p.nome + ' e as ' + plural(fs.length, 'figurinha', 'figurinhas') + '? Se estiver no WhatsApp, some de lá também.')) return;
      if (await tentar(() => pedir('apagarPacote', { id: p.id }), 'Pacote apagado.') !== undefined) { pilha.length = 0; ir('pacotes', true).then(focarTitulo); }
    }));
};
TELAS.pacoteNova = () => {
  tela.innerHTML = `<h2>Nova figurinha</h2><p class="suave">Ela vai para o pacote que estava aberto.</p><div class="linha" id="l-novo"></div>`;
  botoesDeAbrir($('#l-novo'));
};
async function mover(pac, fig, passo, i) {
  if (await tentar(() => pedir('mover', { pacote: pac, figurinha: fig, passo })) === undefined) return;
  await ir('pacote', true);
  avisar('Agora é a ' + (i + passo + 1) + '.');
}
async function adicionarWhatsapp(p) {
  if (p.figurinhas.length < 3) { avisar('O WhatsApp pede pelo menos 3 figurinhas. Este pacote tem ' + p.figurinhas.length + '.'); return; }
  const r = await tentar(() => pedir('adicionarWhatsapp', { id: p.id }));
  if (r === 'adicionado') { avisar('Pacote adicionado ao WhatsApp. Ele aparece nas figurinhas do teclado.'); ir('pacote', true); }
  else if (r === 'cancelado') avisar('O WhatsApp não adicionou. Se você confirmou e mesmo assim não foi, me conte.');
}

// ---------------------------------------------------------------- figurinhas recebidas
TELAS.recebidas = async () => {
  tela.innerHTML = `<h2>Recebidas</h2>
  <p class="suave">As figurinhas que chegaram no seu WhatsApp. Dá para a IA descrever cada uma, e trazer para cá para pôr num pacote seu com descrição.</p>
  <div class="linha" id="l-rp"></div><div id="l-rec"></div>`;
  if (!estado.pastaRecebidas) {
    tela.querySelector('.suave').insertAdjacentHTML('afterend', '<p>Para ler, o Android pede que você escolha a pasta uma vez. Ela já abre no lugar certo, "WhatsApp Stickers": toque em Usar esta pasta e depois em Permitir.</p>');
    $('#l-rp').append(botao('Escolher a pasta das figurinhas', async () => {
      if (await tentar(() => pedir('recebidasPasta')) !== undefined) ir('recebidas', true).then(focarTitulo);
    }, 'principal'));
    return;
  }
  const l = (await tentar(() => pedir('recebidas'))) || [];
  $('#l-rp').append(botao('Escolher outra pasta', async () => { if (await tentar(() => pedir('recebidasPasta')) !== undefined) ir('recebidas', true); }));
  const c = $('#l-rec');
  if (!l.length) { c.innerHTML = '<p>Nenhuma figurinha nessa pasta.</p>'; return; }
  c.insertAdjacentHTML('beforeend', `<p>${plural(l.length, 'figurinha', 'figurinhas')}, as mais novas primeiro.</p>`);
  l.forEach((f, i) => {
    const d = document.createElement('div');
    d.className = 'cartao';
    d.innerHTML = `<p><strong>${i + 1}.</strong> <span>${f.descricao ? esc(f.descricao) : 'Sem descrição'}</span></p><p class="suave">${new Date(f.data).toLocaleString('pt-BR', { dateStyle: 'short', timeStyle: 'short' })}</p><div class="linha"></div>`;
    const b = d.querySelector('.linha');
    if (estado.chave) b.append(botao(f.descricao ? 'Descrever de novo' : 'Descrever', async () => {
      avisar('Descrevendo.');
      const t = await tentar(() => pedir('descreverRecebida', { doc: f.doc }));
      if (t) { d.querySelector('span').textContent = t; avisar(t); }
    }));
    b.append(botao('Pôr num pacote', async () => { const r = await tentar(() => pedir('trazerRecebida', { doc: f.doc })); if (r) aberto(r, ''); }));
    c.append(d);
  });
};

// ---------------------------------------------------------------- mais
TELAS.mais = () => {
  tela.innerHTML = `<h2>Mais</h2>
  <div class="cartao"><h3>IA que descreve</h3>
  <p>${estado.chave ? 'Usando ' + esc(estado.servico) + '.' : 'Sem chave. Com uma chave gratuita do Gemini (Google) ou do Groq, a IA escreve as descrições para você.'}</p>
  <label for="k-chave">Chave</label><input type="password" id="k-chave" autocomplete="off">
  <div class="linha" id="l-k"></div>
  <p class="suave">A chave fica só neste celular. Para pegar uma: no site do Google AI Studio, Get API key; ou no console do Groq, API Keys.</p></div>
  <div class="cartao"><h3>Sobre</h3><p>Figurinhas Acessíveis, versão ${esc(estado.versao)}.</p><div class="linha" id="l-sobre"></div></div>
  <h2>Como usar</h2>
  <div class="cartao">
  <p>1. Em Início, escolha uma foto, GIF ou vídeo. Também dá para compartilhar uma imagem de outro app, como a Galeria ou o WhatsApp, para cá; várias de uma vez entram em fila.</p>
  <p>2. Toque em Descrever com IA, ou escreva a descrição. Se a imagem tem texto, ele entra na descrição depois de "Escrito:". Não precisa dizer "figurinha": o WhatsApp já fala.</p>
  <p>3. Escolha o pacote e salve. Com 3 figurinhas ou mais, abra o pacote e toque em Adicionar ao WhatsApp.</p>
  <p>4. Pacote que já está no WhatsApp se atualiza sozinho quando você muda ou acrescenta figurinhas.</p>
  <p>Limites do WhatsApp: descrição de até 125 letras nas paradas e 255 nas animadas; animadas de até 10 segundos; de 3 a 30 figurinhas por pacote.</p>
  <p>Quem recebe ouve a descrição se o WhatsApp dela ler o texto de acessibilidade. Ao encaminhar, a descrição costuma ir junto, mas isso depende do WhatsApp.</p>
  </div>`;
  const k = $('#l-k');
  k.append(botao('Colar e salvar', async () => {
    const t = await tentar(() => pedir('colar'));
    if (!t) { avisar('A área de transferência está vazia.'); return; }
    if (await tentar(() => pedir('chave', { chave: t }), 'Chave salva.') !== undefined) ir('mais', true);
  }, estado.chave ? '' : 'principal'));
  k.append(botao('Salvar o que digitei', async () => {
    const t = $('#k-chave').value.trim();
    if (!t) { avisar('Digite a chave primeiro.'); return; }
    if (await tentar(() => pedir('chave', { chave: t }), 'Chave salva.') !== undefined) ir('mais', true);
  }));
  if (estado.chave) k.append(botao('Apagar a chave', async () => { if (confirm('Apagar a chave?') && await tentar(() => pedir('apagarChave'), 'Chave apagada.') !== undefined) ir('mais', true); }));
  $('#l-sobre').append(botao('Procurar atualização', () => procurarAtualizacao(true)));
};

// ---------------------------------------------------------------- atualização automática
let atualizacao = null, atualizacaoManual = false;
async function procurarAtualizacao(manual) {
  atualizacaoManual = !!manual;
  try { await pedir('atualizacaoVerificar'); if (manual) avisar('Procurando atualização.'); }
  catch (e) { if (manual) avisar('Não deu para procurar: ' + e.message); }
}
function mb(b) { return Math.max(1, Math.round((b || 0) / 1048576)) + ' MB'; }
function atualizacaoTexto() {
  const a = atualizacao;
  if (!a) return '';
  if (a.erro) return 'A versão ' + a.versionName + ' não baixou: ' + a.erro;
  if (a.baixada) return 'A versão ' + a.versionName + ' está pronta para instalar.';
  if (a.pct != null) return 'Baixando a versão ' + a.versionName + ': ' + a.pct + '%';
  return 'Tem versão nova: ' + a.versionName + ' (' + mb(a.tamanho) + ').';
}
function atualizacaoCartao() {
  const c = $('#c-at');
  if (!c) return;
  if (!atualizacao) { c.hidden = true; return; }
  c.hidden = false;
  $('#at-and').textContent = atualizacaoTexto();
  const l = $('#l-at'); l.innerHTML = '';
  if (atualizacao.baixada) l.append(botao('Instalar atualização', () => atualizacaoInstalar(), 'principal'));
  else if (atualizacao.pct == null) l.append(botao('Baixar e instalar', () => { atualizacao.erro = ''; atualizacao.pct = 0; atualizacaoCartao(); pedir('atualizacaoBaixar'); }, 'principal'));
  if (atualizacao.novidades) l.append(botao('Ouvir as novidades', () => avisar(atualizacao.novidades)));
}
function atualizacaoInstalar() {
  avisar('Instalando a versão ' + atualizacao.versionName + '. O app fecha; abra de novo depois.');
  setTimeout(() => tentar(() => pedir('atualizacaoInstalar')), 4000);
}
function atualizacaoEvento(d) {
  if (d.tipo === 'verificada') {
    const j = d.j;
    if (!j) { if (atualizacaoManual) avisar('Não deu para procurar atualização: ' + d.erro); return; }
    if (!(j.versionCode > j.instalada)) { atualizacao = null; atualizacaoCartao(); if (atualizacaoManual) avisar('Já está na versão mais nova.'); return; }
    atualizacao = j;
    if (j.baixada) { atualizacao.baixada = true; atualizacaoCartao(); if (j.semPerguntar) atualizacaoInstalar(); else avisar(atualizacaoTexto() + ' Está no Início.'); return; }
    atualizacao.pct = 0; pedir('atualizacaoBaixar');
    avisar('Tem versão nova: ' + j.versionName + '. Estou baixando sozinho.');
    atualizacaoCartao();
  } else if (d.tipo === 'progresso') { if (atualizacao) { atualizacao.pct = d.pct; atualizacaoCartao(); } }
  else if (d.tipo === 'baixada') {
    if (!atualizacao) return;
    delete atualizacao.pct;
    if (!d.ok) { atualizacao.erro = d.erro; atualizacaoCartao(); avisar(atualizacaoTexto()); return; }
    atualizacao.baixada = true; atualizacao.erro = ''; atualizacaoCartao();
    if (atualizacao.semPerguntar) atualizacaoInstalar();
    else avisar('A versão ' + atualizacao.versionName + ' está pronta. No Início, toque em Instalar atualização.');
  } else if (d.tipo === 'resultado') {
    const r = d.resultado;
    if (r === 'permissao') avisar('Permita que o app instale apps, volte aqui e toque em Instalar atualização de novo.');
    else if (r === 'perguntar') avisar('Confirme a instalação na janela do Android.');
    else if (r === 'cancelada') avisar('Instalação cancelada. Dá para instalar depois, no Início.');
    else avisar('A atualização não instalou: ' + (d.erro || 'erro'));
  }
}
async function atualizacaoAoAbrir() {
  try {
    let r = await pedir('atualizacaoAcabou');
    if (r) { r = typeof r === 'string' ? JSON.parse(r) : r; avisar('Atualizado para a versão ' + r.versao + '. ' + (r.novidades || '')); }
  } catch (e) { /* nada */ }
  setTimeout(() => procurarAtualizacao(false), 5000);
}

ir('inicio', true);
atualizacaoAoAbrir();
