// Orfeu: a mesma página no Android (WebView, window.Orfeu é Java) e no Windows (Electron, window.Orfeu vem do preload).
'use strict';

// ---------------------------------------------------------------- ponte
let seq = 0;
const esperando = {};
function pedir(acao, args) {
  return new Promise((ok, erro) => {
    const id = 'p' + (++seq);
    esperando[id] = { ok, erro };
    window.Orfeu.pedir(id, acao, JSON.stringify(args || {}));
  });
}
window.orfeuVolta = (id, ok, dado) => {
  const e = esperando[id];
  if (!e) return;
  delete esperando[id];
  ok ? e.ok(dado) : e.erro(new Error(dado || 'erro'));
};
window.orfeuEvento = (tipo, d) => {
  if (tipo === 'baixar') {
    andamento[d.id] = d;
    const el = document.getElementById('and-' + d.id);
    if (el) el.textContent = textoAndamento(d);
    if (d.estado === 'pronto') { avisar('Pronto: ' + nomeMotor(d.id) + '. As vozes dele já estão em Minhas vozes.'); if (atual === 'motores') ir('motores', true); }
    else if (d.estado.startsWith('erro')) avisar(nomeMotor(d.id) + ': ' + d.estado);
  } else if (tipo === 'amostra') { amostra = d; ir('clonar'); avisar('Áudio recebido: ' + seg(d.segundos) + ' de fala. Escolha como clonar.'); }
  else if (tipo === 'voz') { vozTrazida(d); }
  else if (tipo === 'atualizacao') atualizacaoEvento(d);
  else if (tipo === 'pacote') { pacoteRecebido = d; ir('receber'); }
  else if (tipo === 'aviso') avisar(d.texto);
  else if (tipo === 'erro') avisar(d.texto);
};

// card de voz do Phonon que chegou (Compartilhar do WhatsApp ou o botão)
async function vozTrazida(v) {
  vozes = await pedir('vozes');
  catalogo = await pedir('catalogo');
  const m = catalogo.find(x => x.id === v.modelo);
  editando = vozes.find(x => x.id === v.id) || v;
  vozEscolhida = v.id;
  ir('editar');
  avisar('Pronto: ' + v.nome + ' está em Minhas vozes.' + (m && !m.baixado ? ' Para ouvir, baixe o ' + m.nome + ' em Baixar vozes.' : ' Toque em Ouvir.'));
}
async function trazerVozPhonon() {
  try {
    const v = await pedir('importarVoz');
    if (v && v.pacote) { pacoteRecebido = v.pacote; ir('receber'); }
    else if (v) vozTrazida(v);
  }
  catch (e) { if (!/nenhum arquivo/.test(e.message)) avisar('Não deu: ' + e.message); }
}

// ---------------------------------------------------------------- utilidades
const $ = (s, r = document) => r.querySelector(s);
const tela = $('#tela');
let pacoteRecebido = null;
let atual = 'inicio', catalogo = [], vozes = [], estado = {}, andamento = {}, amostra = null, editando = null;
const PC = window.Orfeu && window.Orfeu.plataforma && window.Orfeu.plataforma() === 'windows';

function avisar(t) {
  const a = $('#aviso');
  a.textContent = '';
  setTimeout(() => { a.textContent = t; a.classList.add('visivel'); }, 60);
  clearTimeout(avisar.t);
  avisar.t = setTimeout(() => a.classList.remove('visivel'), 7000);
}
function esc(s) { return String(s == null ? '' : s).replace(/[&<>"]/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' }[c])); }
function seg(s) { s = Math.round(s); return s < 60 ? s + ' segundos' : Math.floor(s / 60) + ' min ' + (s % 60) + ' s'; }
function nomeMotor(id) { const m = catalogo.find(x => x.id === id); return m ? m.nome : id; }
function textoAndamento(d) { return d.pct >= 0 && d.pct < 100 ? (d.estado === 'preparando' ? 'Preparando: ' : 'Baixando: ') + d.pct + '%' : d.estado === 'pronto' ? 'Pronto' : d.estado; }
async function tentar(f, msgOk) {
  try { const r = await f(); if (msgOk) avisar(msgOk); return r; }
  catch (e) { avisar('Não deu: ' + e.message); return undefined; }
}
function botao(texto, f, cls) { const b = document.createElement('button'); b.textContent = texto; if (cls) b.className = cls; b.onclick = f; return b; }
// TalkBack lia o nome duas vezes ("Tom", depois "Tom, controle deslizante"): o rótulo visível fica escondido
// do leitor e o nome vai direto no controle.
function juntarRotulos(raiz = tela) {
  raiz.querySelectorAll('label[for]').forEach(l => {
    const c = document.getElementById(l.htmlFor);
    if (!c) return;
    c.setAttribute('aria-label', l.textContent.trim());
    l.setAttribute('aria-hidden', 'true');
  });
}
// barra de baixo (Ouvir e Parar): cada tela diz o que vai nela; vazia some
function rodape(...botoes) {
  const r = $('#rodape');
  r.innerHTML = '';
  botoes.filter(Boolean).forEach(b => r.append(b));
  r.hidden = !r.children.length;
  document.body.classList.toggle('com-rodape', !r.hidden);
}
function focarTitulo() { const h = tela.querySelector('h2'); if (h) { h.tabIndex = -1; h.focus(); } }

async function carregar() {
  [estado, catalogo, vozes] = await Promise.all([pedir('estado'), pedir('catalogo'), pedir('vozes')]);
}

// ---------------------------------------------------------------- navegação
const pilha = [];
async function ir(nome, semPilha) {
  if (!semPilha && nome !== atual) pilha.push(atual);
  atual = nome;
  document.querySelectorAll('nav button').forEach(b => { if (b.dataset.ir === nome) b.setAttribute('aria-current', 'page'); else b.removeAttribute('aria-current'); });
  await tentar(carregar);
  tela.innerHTML = '';
  rodape();
  await (TELAS[nome] || TELAS.inicio)();
  juntarRotulos();
  if (!semPilha) focarTitulo();
}
window.orfeuVoltar = () => { if (!pilha.length) return false; ir(pilha.pop(), true).then(focarTitulo); return true; };
document.querySelectorAll('nav button').forEach(b => b.onclick = () => ir(b.dataset.ir));

const TELAS = {};

// ---------------------------------------------------------------- início
TELAS.inicio = () => {
  const p = vozes.find(v => v.padrao);
  const baixados = catalogo.filter(m => m.baixado).length;
  tela.innerHTML = `<h2>Início</h2>
  <div class="cartao"><p>${p ? 'Voz principal: <strong>' + esc(p.nome) + '</strong>.' : 'Você ainda não tem voz. Comece em Baixar vozes: o Supertonic 3 é um bom começo.'}</p>
  <p class="suave">${baixados} ${baixados === 1 ? 'motor baixado' : 'motores baixados'}, ${vozes.length} ${vozes.length === 1 ? 'voz' : 'vozes'}.</p></div>
  <div class="cartao" id="c-at" hidden><h3>Atualização</h3><p id="at-and"></p><div class="linha" id="l-at"></div></div>
  <label for="t-teste">Texto para ouvir</label>
  <textarea id="t-teste">Olá! Eu sou o Orfeu. Esta é a voz que vai falar com você.</textarea>
  <div class="linha" id="l-ini"></div>
  ${PC ? '' : `<h2>Usar no TalkBack</h2><div class="cartao"><p>${estado.motorDoSistema ? 'O Orfeu já é o mecanismo de voz do Android.' : 'Para o TalkBack falar com o Orfeu: abra os ajustes de voz e escolha Orfeu em Mecanismo preferido. Depois, nas configurações do TalkBack, confira se o mecanismo é o Orfeu.'}</p><div class="linha" id="l-tts"></div></div>`}`;
  const l = $('#l-ini');
  if (p) {
    rodape(botao('Ouvir', () => tentar(() => pedir('ouvir', { id: p.id, texto: $('#t-teste').value })), 'principal'), botao('Parar', () => pedir('parar')));
    l.append(botao(PC ? 'Salvar como áudio' : 'Salvar como áudio e compartilhar', () => tentar(() => pedir('salvarAudio', { id: p.id, texto: $('#t-teste').value, arquivo: 'orfeu' }), 'Áudio pronto.')));
    l.append(botao('Ajustar esta voz', () => { editando = JSON.parse(JSON.stringify(p)); ir('editar'); }));
    if (!PC) l.append(botao('Figurinha com som', () => ir('figurinha')));
  } else l.append(botao('Baixar vozes', () => ir('motores'), 'principal'));
  const t = $('#l-tts');
  if (t) t.append(botao('Abrir ajustes de voz do Android', () => pedir('ajustesTts')));
  atualizacaoCartao();
};

// ---------------------------------------------------------------- minhas vozes
let vozEscolhida = '';
function marcasDa(v) {
  return [v.padrao ? 'principal' : '', v.padraoEn ? 'principal em inglês' : '', v.card ? 'card do Phonon' : (v.amostra || (v.falante || '').startsWith('g_') ? 'clonada' : ''), v.mistura ? 'desenhada' : '', v.pronta ? '' : 'motor não baixado'].filter(Boolean);
}
TELAS.vozes = () => {
  if (!vozes.length) {
    tela.innerHTML = `<h2>Minhas vozes</h2><p>Nenhuma voz ainda.</p><div class="linha" id="v-b"></div>`;
    $('#v-b').append(botao('Baixar vozes', () => ir('motores'), 'principal'), botao(PC ? 'Trazer voz do Phonon' : 'Trazer vozes (card ou pacote)', trazerVozPhonon));
    return;
  }
  if (!vozes.some(v => v.id === vozEscolhida)) vozEscolhida = (vozes.find(v => v.padrao) || vozes[0]).id;
  tela.innerHTML = `<h2>Minhas vozes</h2>
  <label for="v-sel">Escolha a voz</label>
  <select id="v-sel" class="escolha">${vozes.map(v => `<option value="${esc(v.id)}"${v.id === vozEscolhida ? ' selected' : ''}>${esc(v.nome)}${v.padrao ? ' (principal)' : ''}</option>`).join('')}</select>
  <p class="suave" id="v-info"></p>
  <div class="linha" id="v-b"></div>
  <label for="v-texto">Texto para ouvir</label><textarea id="v-texto">Olá! Esta é a minha voz.</textarea>
  <div class="linha" id="v-mais"></div>`;
  const escolhida = () => vozes.find(v => v.id === vozEscolhida);
  const mostrar = () => {
    const v = escolhida();
    const m = marcasDa(v);
    $('#v-info').textContent = v.motorNome + (m.length ? ', ' + m.join(', ') : '') + '.';
    const b = $('#v-b'); b.innerHTML = '';
    b.append(botao('Ajustes', () => { editando = JSON.parse(JSON.stringify(v)); ir('editar'); }));
    if (!v.padrao) b.append(botao('Usar como principal', async () => { await tentar(() => pedir('vozPadrao', { id: v.id }), v.nome + ' agora é a voz principal.'); ir('vozes', true); }));
    if (v.lingua === 'en' && !v.padraoEn) b.append(botao('Principal para inglês', async () => { await tentar(() => pedir('vozPadrao', { id: v.id, ingles: true }), 'Pronto.'); ir('vozes', true); }));
    if (!PC) b.append(botao('Compartilhar esta voz', () => tentar(() => pedir('vozCompartilhar', { id: v.id }))));
  };
  $('#v-sel').onchange = () => { vozEscolhida = $('#v-sel').value; mostrar(); };
  mostrar();
  $('#v-mais').append(botao(PC ? 'Trazer voz do Phonon (arquivo .safetensors)' : 'Trazer vozes (card ou pacote)', trazerVozPhonon));
  if (!PC) $('#v-mais').append(botao('Exportar vozes', () => ir('exportar')));
  rodape(botao('Ouvir', () => tentar(() => pedir('ouvir', { id: vozEscolhida, texto: $('#v-texto').value })), 'principal'), botao('Parar', () => pedir('parar')));
};

// ---------------------------------------------------------------- pacotes de vozes (exportar, receber, cópia)
function caixaVoz(id, rotulo, marcada) {
  const d = document.createElement('div'); d.className = 'marcar';
  d.innerHTML = `<input type="checkbox" id="${id}"${marcada ? ' checked' : ''}><label for="${id}">${esc(rotulo)}</label>`;
  return d;
}
TELAS.exportar = () => {
  tela.innerHTML = `<h2>Exportar vozes</h2>
  <label for="x-nome">Nome do pacote</label><input id="x-nome" type="text" value="Minhas vozes">
  <div class="linha" id="x-todas"></div><div id="x-lista"></div><div class="linha" id="x-b"></div>`;
  const l = $('#x-lista');
  vozes.forEach((v, i) => l.append(caixaVoz('x-' + i, v.nome + ', ' + (marcasDa(v).join(', ') || v.motorNome), !v.id.startsWith('p-'))));
  const caixas = () => [...l.querySelectorAll('input')];
  $('#x-todas').append(botao('Marcar todas', () => caixas().forEach(c => c.checked = true)), botao('Desmarcar todas', () => caixas().forEach(c => c.checked = false)));
  const exportar = (salvar) => {
    const ids = vozes.filter((v, i) => $('#x-' + i).checked).map(v => v.id);
    if (!ids.length) { avisar('Marque pelo menos uma voz.'); return; }
    tentar(() => pedir('pacoteExportar', { ids, nome: $('#x-nome').value.trim() || 'Minhas vozes', salvar }), salvar ? '' : 'Pacote pronto.');
  };
  $('#x-b').append(botao('Compartilhar', () => exportar(false), 'principal'), botao('Salvar no celular', () => exportar(true)));
};
TELAS.receber = () => {
  const p = pacoteRecebido;
  if (!p) return TELAS.vozes();
  tela.innerHTML = `<h2>Vozes recebidas</h2><div id="r-lista"></div><div id="r-extra"></div><div class="linha" id="r-b"></div>`;
  const l = $('#r-lista');
  p.vozes.forEach(v => {
    const rot = v.nome + ', ' + v.tipo + (v.jaTem ? ', você já tem' : '') + (v.motorBaixado ? '' : ', ' + v.motor + ' não baixado');
    l.append(caixaVoz('r-' + v.i, rot, !v.jaTem));
  });
  if (p.dicionario) $('#r-extra').append(caixaVoz('r-dic', 'Dicionário de pronúncia, ' + p.dicionario + (p.dicionario === 1 ? ' palavra' : ' palavras'), true));
  $('#r-b').append(botao('Trazer as marcadas', async () => {
    const escolhidas = p.vozes.filter(v => $('#r-' + v.i).checked).map(v => v.i);
    const dic = !!($('#r-dic') && $('#r-dic').checked);
    if (!escolhidas.length && !dic) { avisar('Marque pelo menos uma voz.'); return; }
    const r = await tentar(() => pedir('pacoteTrazer', { escolhidas, dicionario: dic }));
    if (!r) return;
    pacoteRecebido = null;
    const partes = [r.trazidas + (r.trazidas === 1 ? ' voz trazida' : ' vozes trazidas')];
    if (r.jaTinha) partes.push(r.jaTinha + ' você já tinha');
    if (r.palavras) partes.push(r.palavras + ' palavras no dicionário');
    if (r.erros) partes.push('não vieram: ' + r.erros);
    await ir('vozes', true); focarTitulo();
    avisar(partes.join('. ') + '.');
  }, 'principal'), botao('Cancelar', () => { pacoteRecebido = null; ir('vozes', true).then(focarTitulo); }));
};
TELAS.copia = () => {
  tela.innerHTML = `<h2>Cópia de segurança</h2><div class="linha" id="cp-b"></div>`;
  const tudo = (salvar) => vozes.length ? tentar(() => pedir('pacoteExportar', { ids: vozes.map(v => v.id), completo: true, nome: 'Orfeu cópia ' + new Date().toLocaleDateString('pt-BR').replace(/\//g, '-'), salvar }))
    : avisar('Ainda não há vozes.');
  $('#cp-b').append(botao('Salvar cópia no celular', () => tudo(true), 'principal'), botao('Compartilhar cópia', () => tudo(false)), botao('Restaurar de um arquivo', trazerVozPhonon));
};

// ---------------------------------------------------------------- editar uma voz (ajustes estilo Eloquence)
const AJUSTES = [
  { k: 'velocidade', nome: 'Velocidade', min: 30, max: 400, passo: 5, padrao: 100, fator: 100, txt: v => v + '%' },
  { k: 'tom', nome: 'Tom', min: -12, max: 12, passo: 0.5, padrao: 0, txt: v => (v > 0 ? '+' : '') + v + ' semitons' },
  { k: 'cabeca', nome: 'Tamanho da cabeça', min: -100, max: 100, passo: 5, padrao: 0, txt: v => v === 0 ? 'normal' : v < 0 ? 'maior, ' + (-v) : 'menor, ' + v },
  { k: 'variacao', nome: 'Variação do tom (expressividade)', min: 0, max: 250, passo: 5, padrao: 100, txt: v => v + '%' },
  { k: 'respiracao', nome: 'Respiração (sopro)', min: 0, max: 100, passo: 5, padrao: 0, txt: v => v + '%' },
  { k: 'aspereza', nome: 'Aspereza (rouquidão)', min: 0, max: 100, passo: 5, padrao: 0, txt: v => v + '%' },
  { k: 'pausas', nome: 'Pausas entre frases', min: 0, max: 300, passo: 10, padrao: 100, txt: v => v + '%' },
  { k: 'volume', nome: 'Volume', min: 10, max: 200, passo: 5, padrao: 100, txt: v => v + '%' },
];
const ESTILOS = {
  'Neutro': {},
  'Leitor rápido': { velocidade: 1.8, variacao: 60, pausas: 40 },
  'Grave e calma': { tom: -3, cabeca: -30, velocidade: 0.9 },
  'Aguda e alegre': { tom: 3, cabeca: 25, variacao: 140 },
  'Criança': { tom: 6, cabeca: 60, variacao: 130 },
  'Gigante': { tom: -7, cabeca: -80, velocidade: 0.85 },
  'Robótica': { variacao: 0 },
  'Sussurrada': { respiracao: 90, volume: 120 },
  'Rouca': { aspereza: 60, respiracao: 25 },
};
function valorDe(a, v) { const j = (editando.ajustes || {}); const x = j[a.k]; return x == null ? a.padrao : a.fator ? Math.round(x * a.fator) : x; }
TELAS.editar = () => {
  if (!editando) return TELAS.vozes();
  editando.ajustes = editando.ajustes || {};
  tela.innerHTML = `<h2>Ajustar ${esc(editando.nome)}</h2>
  <label for="e-nome">Nome da voz</label><input id="e-nome" type="text" value="${esc(editando.nome)}">
  <h3>Estilos prontos</h3><div class="linha" id="e-estilos"></div>
  <h3>Ajustes</h3><div id="e-aj"></div>
  <label for="e-texto">Texto para ouvir</label><textarea id="e-texto">Olá! Hoje é um ótimo dia para conversar. Como você está?</textarea>
  <div class="linha" id="e-acoes"></div>`;
  const es = $('#e-estilos');
  for (const [n, o] of Object.entries(ESTILOS)) es.append(botao(n, () => { editando.ajustes = Object.assign({}, o); desenharAjustes(); avisar('Estilo ' + n + '. Toque em Ouvir.'); }));
  desenharAjustes();
  const ac = $('#e-acoes');
  const coletar = () => { editando.nome = $('#e-nome').value.trim() || editando.nome; return editando; };
  rodape(botao('Ouvir', () => tentar(() => pedir('ouvir', { voz: coletar(), texto: $('#e-texto').value })), 'principal'), botao('Parar', () => pedir('parar')));
  ac.append(botao('Salvar', async () => { await tentar(() => pedir('vozSalvar', { voz: coletar() }), 'Voz salva.'); }));
  ac.append(botao('Salvar como voz nova (variante)', async () => { const v = Object.assign({}, coletar(), { id: '' }); v.nome = v.nome + ' variante'; const r = await tentar(() => pedir('vozSalvar', { voz: v }), 'Variante criada.'); if (r) editando = r; }));
  ac.append(botao('Desfazer tudo (neutro)', () => { editando.ajustes = {}; desenharAjustes(); avisar('Ajustes no neutro.'); }));
  ac.append(botao('Apagar esta voz', async () => { if (!confirm('Apagar a voz ' + editando.nome + '?')) return; await tentar(() => pedir('vozApagar', { id: editando.id }), 'Voz apagada.'); editando = null; ir('vozes'); }));
};
function desenharAjustes() {
  const d = $('#e-aj');
  d.innerHTML = '';
  for (const a of AJUSTES) {
    const id = 'aj-' + a.k, v = valorDe(a);
    const l = document.createElement('label'); l.htmlFor = id; l.textContent = a.nome;
    const r = document.createElement('input');
    Object.assign(r, { type: 'range', id, min: a.min, max: a.max, step: a.passo, value: v });
    r.setAttribute('aria-valuetext', a.txt(v));
    r.oninput = () => {
      const n = Number(r.value);
      r.setAttribute('aria-valuetext', a.txt(n));
      editando.ajustes[a.k] = a.fator ? n / a.fator : n;
    };
    d.append(l, r);
  }
  juntarRotulos(d);
}

// ---------------------------------------------------------------- baixar motores
TELAS.motores = () => {
  tela.innerHTML = `<h2>Baixar vozes</h2><p class="suave">Cada motor é baixado uma vez e funciona sem internet. O download continua com o app fechado.</p><div id="lista"></div>`;
  const l = $('#lista');
  for (const m of catalogo) {
    const c = document.createElement('div'); c.className = 'cartao';
    const d = andamento[m.id] || (m.naFila ? { pct: m.pct, estado: 'na fila' } : null);
    c.innerHTML = `<h3>${esc(m.nome)}</h3><p>${esc(m.descricao)}</p>
      <p class="suave" id="and-${m.id}">${m.fixo ? 'Já vem com o Orfeu, pronto para usar' : m.baixado ? (m.embutido ? 'Pronto, ocupa ' : 'Baixado, ocupa ') + m.ocupa + ' MB' : d ? textoAndamento(d) : m.embutido ? 'Já vem no app: é só preparar, sem internet' : 'Uns ' + m.mb + ' MB'}${m.disponivel ? '' : '. Este motor não veio nesta versão do app.'}</p>`;
    const linha = document.createElement('div'); linha.className = 'linha';
    if (!m.baixado && m.disponivel) linha.append(botao(m.embutido ? 'Preparar' : 'Baixar', async () => {
      if (!m.embutido && m.precisaToken && !estado.hf) { avisar('Este motor pede o código do Hugging Face. Ponha em Mais, Chaves.'); return; }
      await tentar(() => pedir('baixar', { id: m.id }), (m.embutido ? 'Preparando ' : 'Baixando ') + m.nome + '. Eu aviso quando terminar.');
    }, 'principal'));
    if (m.baixado && !m.fixo) linha.append(botao('Apagar do aparelho', async () => { if (!confirm('Apagar ' + m.nome + '? ' + (m.embutido ? 'Ele continua dentro do app e dá para preparar de novo sem internet.' : 'As vozes dele param de funcionar até baixar de novo.'))) return; await tentar(() => pedir('apagarModelo', { id: m.id }), 'Apagado.'); ir('motores', true); }));
    c.append(linha); l.append(c);
  }
};

// ---------------------------------------------------------------- clonar
TELAS.clonar = () => {
  const clonadores = catalogo.filter(m => m.clona);
  tela.innerHTML = `<h2>Clonar uma voz</h2>
  <p class="suave">Clone só a sua voz ou a de quem deixar. Uma amostra boa tem de 10 a 30 segundos de fala limpa, sem música nem barulho.</p>
  <div class="cartao"><h3>Recebeu um card de voz do Phonon?</h3><p>É o arquivo que termina em .safetensors (do app Phonon do iPhone ou do Gradium Studio). Ele já é a voz pronta: não precisa clonar. ${PC ? 'Escolha o arquivo.' : 'No WhatsApp, abra o arquivo, toque em Compartilhar e escolha Orfeu, ou escolha o arquivo aqui.'}</p><div class="linha" id="c-card"></div></div>
  <h3>1. A amostra</h3><div class="cartao"><p id="c-amostra">${amostra ? 'Amostra pronta: ' + seg(amostra.segundos) + ' de fala.' : 'Ainda sem amostra.'}</p>
  <p class="suave">Sugestão para ler: "Olá! Esta é a minha voz. Estou gravando com calma, num lugar quieto, para o Orfeu aprender como eu falo. Um, dois, três: o dia está bonito e o café está quentinho."</p>
  <div class="linha" id="c-am"></div></div>
  <h3>2. Como clonar</h3>
  <label for="c-metodo">Motor</label><select id="c-metodo">
    <option value="gradium">Phonon com a Gradium: o melhor em português (pede internet só para clonar)</option>
    ${clonadores.filter(m => m.motor !== 'phonon').map(m => `<option value="${m.id}">${esc(m.nome)}${m.baixado ? '' : ' (baixe antes)'}</option>`).join('')}
  </select>
  <div id="c-extra"></div>
  <label for="c-nome">Nome da voz</label><input id="c-nome" type="text" value="Minha voz">
  <div class="linha"><button class="principal" id="c-ir">Clonar</button></div>`;
  $('#c-card').append(botao('Trazer voz do Phonon', trazerVozPhonon));
  const am = $('#c-am');
  let gravando = false, timer = null;
  const bGravar = botao('Gravar agora', async () => {
    if (!gravando) {
      const ok = await tentar(() => pedir('gravarComecar'));
      if (ok === undefined) return;
      gravando = true; bGravar.textContent = 'Parar a gravação'; avisar('Gravando. Fale e toque em Parar a gravação.');
      timer = setInterval(async () => { const n = await pedir('gravarNivel'); bGravar.setAttribute('aria-description', Math.round(n.segundos) + ' segundos'); }, 1000);
    } else {
      clearInterval(timer); gravando = false; bGravar.textContent = 'Gravar agora';
      const r = await tentar(() => pedir('gravarParar'));
      if (r) { amostra = r; $('#c-amostra').textContent = 'Amostra pronta: ' + seg(r.segundos) + ' de fala.'; avisar('Amostra com ' + seg(r.segundos) + '.'); }
    }
  }, 'principal');
  am.append(bGravar);
  am.append(botao('Escolher um áudio ou vídeo (WhatsApp, gravador, galeria)', async () => {
    const r = await tentar(() => pedir('abrirAudio'));
    if (r) { amostra = r; $('#c-amostra').textContent = 'Amostra pronta: ' + seg(r.segundos) + ' de fala.'; avisar('Amostra com ' + seg(r.segundos) + '.'); }
  }));
  am.append(botao('Ouvir a amostra', () => amostra ? pedir('ouvirAmostra', { amostra: amostra.amostra }) : avisar('Ainda sem amostra.')));
  const sel = $('#c-metodo'), extra = $('#c-extra');
  const mudar = () => {
    const m = catalogo.find(x => x.id === sel.value);
    if (sel.value === 'gradium') {
      const ph = catalogo.filter(x => x.motor === 'phonon' && x.baixado);
      extra.innerHTML = `<p class="suave">${estado.gradium ? '' : 'Falta a chave da Gradium (de graça, no Gradium Studio): ponha em Mais, Chaves. '}${ph.length ? '' : 'Baixe também um Phonon em Baixar vozes: o Phonon 40m português é o indicado.'}</p>
        <label for="c-lingua">Língua da amostra</label><select id="c-lingua"><option value="pt">Português</option><option value="en">Inglês</option><option value="es">Espanhol</option><option value="fr">Francês</option><option value="de">Alemão</option></select>
        <label for="c-modelo">Falar com</label><select id="c-modelo">${catalogo.filter(x => x.motor === 'phonon').map(x => `<option value="${x.id}">${esc(x.nome)}${x.baixado ? '' : ' (não baixado)'}</option>`).join('')}</select>`;
      const pt = catalogo.find(x => x.id === 'phonon40pt' && x.baixado); if (pt) $('#c-modelo').value = 'phonon40pt';
    } else if (m && m.precisaTexto) {
      extra.innerHTML = `<label for="c-texto">O que foi falado na amostra (palavra por palavra)</label><textarea id="c-texto"></textarea>`;
    } else extra.innerHTML = m && m.lingua === 'en' ? '<p class="suave">Este motor foi treinado em inglês: em português a voz clonada sai com sotaque.</p>' : '';
  };
  sel.onchange = mudar; mudar();
  $('#c-ir').onclick = async () => {
    if (!amostra) { avisar('Primeiro grave ou escolha um áudio.'); return; }
    const args = { amostra: amostra.amostra, nome: $('#c-nome').value.trim() || 'Minha voz' };
    if (sel.value === 'gradium') { args.metodo = 'gradium'; args.lingua = $('#c-lingua').value; args.modelo = $('#c-modelo').value; }
    else { const m = catalogo.find(x => x.id === sel.value); if (!m.baixado) { avisar('Baixe o ' + m.nome + ' antes.'); return; } args.metodo = m.id; if (m.precisaTexto) args.textoAmostra = $('#c-texto').value.trim(); }
    avisar('Clonando. Isso pode levar até um minuto.');
    const v = await tentar(() => pedir('clonar', args), 'Voz clonada. Toque em Ouvir.');
    if (v) { editando = v; ir('editar'); }
  };
};

// ---------------------------------------------------------------- desenhar (misturar)
TELAS.desenhar = () => {
  const misturaveis = catalogo.filter(m => m.mistura && m.baixado);
  tela.innerHTML = `<h2>Desenhar uma voz</h2>
  <p class="suave">Crie uma voz que não é de ninguém: misture duas vozes prontas e depois acerte o tom, o tamanho da cabeça e o resto em Ajustar. Funciona com o Supertonic e o Kokoro.</p>
  <div id="d-corpo"></div>
  <h3>Também dá para</h3>
  <div class="cartao"><p>Desenhar pela descrição no Gradium Studio (site da Gradium, de graça): escreva como quer a voz, salve, e traga para cá.</p><div class="linha" id="d-gradium"></div></div>`;
  const corpo = $('#d-corpo');
  $('#d-gradium').append(botao('Trazer vozes da minha conta Gradium', () => ir('gradium')));
  if (!misturaveis.length) { corpo.innerHTML = '<p>Baixe o Supertonic 3 ou o Kokoro em Baixar vozes.</p>'; return; }
  corpo.innerHTML = `<label for="d-motor">Motor</label><select id="d-motor">${misturaveis.map(m => `<option value="${m.id}">${esc(m.nome)}</option>`).join('')}</select>
  <label for="d-a">Primeira voz</label><select id="d-a"></select>
  <label for="d-b">Segunda voz</label><select id="d-b"></select>
  <label for="d-peso">Quanto da primeira voz</label><input id="d-peso" type="range" min="0" max="100" step="5" value="50" aria-valuetext="50% da primeira, 50% da segunda">
  <label for="d-nome">Nome da voz nova</label><input id="d-nome" type="text" value="Voz desenhada">
  <div class="linha"><button class="principal" id="d-ir">Criar a voz</button></div>`;
  const mot = $('#d-motor'), a = $('#d-a'), b = $('#d-b'), peso = $('#d-peso');
  const preencher = () => {
    const m = catalogo.find(x => x.id === mot.value);
    const op = m.vozes.map(v => `<option value="${v.falante}">${esc(v.nome)}</option>`).join('');
    a.innerHTML = op; b.innerHTML = op; if (b.options.length > 1) b.selectedIndex = Math.min(5, b.options.length - 1);
  };
  mot.onchange = preencher; preencher();
  peso.oninput = () => peso.setAttribute('aria-valuetext', peso.value + '% da primeira, ' + (100 - peso.value) + '% da segunda');
  $('#d-ir').onclick = async () => {
    const p = Number(peso.value) / 100;
    const v = await tentar(() => pedir('misturar', { modelo: mot.value, falantes: [a.value, b.value], pesos: [p, 1 - p], nome: $('#d-nome').value.trim() || 'Voz desenhada' }), 'Voz criada. Ajuste e ouça.');
    if (v) { editando = v; ir('editar'); }
  };
};

TELAS.gradium = async () => {
  tela.innerHTML = `<h2>Vozes da conta Gradium</h2><p class="suave">As vozes que você clonou ou desenhou no Gradium Studio. Trazer uma baixa o arquivo da voz; depois ela funciona sem internet com o Phonon.</p><div id="g-lista">Carregando…</div>`;
  const l = $('#g-lista');
  const r = await tentar(() => pedir('gradiumLista'));
  if (!r) { l.textContent = 'Não consegui abrir a conta. Confira a chave em Mais, Chaves.'; return; }
  l.innerHTML = r.length ? '' : 'Nenhuma voz na conta ainda.';
  for (const v of r) {
    const c = document.createElement('div'); c.className = 'cartao';
    c.innerHTML = `<h3>${esc(v.nome)}</h3><p class="suave">${esc(v.lingua)} ${esc(v.descricao)}</p>`;
    const modelo = v.lingua && v.lingua !== 'pt' ? 'phonon40multi' : 'phonon40pt';
    c.append(botao('Trazer', async () => { const x = await tentar(() => pedir('gradiumBaixar', { uid: v.uid, nome: v.nome, modelo }), 'Voz trazida para Minhas vozes.'); if (x) { editando = x; ir('editar'); } }));
    l.append(c);
  }
};

// ---------------------------------------------------------------- refinar (estúdio de gravação e treino pago)
let frase = 0;
TELAS.refinar = async () => {
  const st = await tentar(() => pedir('treinoEstado', { voz: 'minha-voz' }));
  if (!st) return;
  if (frase >= st.frases.length) frase = 0;
  const f = st.frases[frase];
  tela.innerHTML = `<h2>Refinar: a voz de qualidade máxima</h2>
  <div class="cartao"><p>Aqui você grava frases guiadas para treinar uma voz só sua, que roda sem internet e vira voz do TalkBack. Com 30 minutos já fica boa; com 1 a 2 horas, ótima.</p>
  <p><strong>${st.feitas} de ${st.frases.length} frases gravadas, ${st.minutos} minutos.</strong></p><progress max="${st.frases.length}" value="${st.feitas}"></progress></div>
  <h3>Frase ${frase + 1} de ${st.frases.length}${f.gravada ? ', já gravada' : ''}</h3>
  <p id="r-frase" class="cartao" tabindex="-1">${esc(f.texto)}</p>
  <div class="linha" id="r-acoes"></div>
  <h3>Treinar</h3>
  <div class="cartao"><p>O treino precisa de uma placa de vídeo NVIDIA. O pacote exportado já leva o guia passo a passo (COMO-TREINAR.txt). Três jeitos:</p>
  <p>1. Pagando uma placa alugada, como RunPod, Vast.ai ou Google Colab: uns 1 a 5 dólares por voz, de 2 a 4 horas com 30 minutos de gravação.</p>
  <p>2. Num computador com placa NVIDIA de 8 GB ou mais. A RX 580 não serve para esse treino: as bibliotecas de treino da AMD deixaram de aceitar essa placa.</p>
  <p>3. Mandar o pacote para alguém treinar.</p>
  <p>A voz treinada volta como dois arquivos (.onnx e .onnx.json). O botão para trazê-la ao Orfeu chega na próxima versão.</p>
  <div class="linha" id="r-pacote"></div></div>
  <label for="r-nova">Acrescentar uma frase sua</label><input id="r-nova" type="text"><div class="linha" id="r-nova-b"></div>`;
  const ac = $('#r-acoes');
  let gravando = false;
  const bG = botao(f.gravada ? 'Gravar de novo' : 'Gravar', async () => {
    if (!gravando) {
      if (await tentar(() => pedir('treinoGravar')) === undefined) return;
      gravando = true; bG.textContent = 'Parar'; avisar('Gravando. Leia a frase e toque em Parar.');
    } else {
      gravando = false;
      let r = await tentar(() => pedir('treinoParar', { voz: 'minha-voz', i: frase }));
      if (!r) return;
      if (r.problema && r.segundos == null) {
        if (confirm('Problema: ' + r.problema + '. Guardar mesmo assim?')) { await tentar(() => pedir('treinoGravar')); avisar('Grave de novo, por favor.'); bG.textContent = 'Parar'; gravando = true; }
        else avisar(r.problema + '. Grave de novo.');
        return;
      }
      avisar('Guardada. Próxima frase.');
      frase++; TELAS.refinar().then(() => $('#r-frase') && $('#r-frase').focus());
    }
  }, 'principal');
  ac.append(bG);
  if (f.gravada) ac.append(botao('Ouvir a gravação', () => pedir('treinoOuvir', { voz: 'minha-voz', i: frase })));
  ac.append(botao('Anterior', () => { frase = Math.max(0, frase - 1); TELAS.refinar().then(() => $('#r-frase').focus()); }));
  ac.append(botao('Próxima', () => { frase = Math.min(st.frases.length - 1, frase + 1); TELAS.refinar().then(() => $('#r-frase').focus()); }));
  ac.append(botao('Próxima sem gravar', () => { const i = st.frases.findIndex((x, k) => k > frase && !x.gravada); frase = i < 0 ? frase : i; TELAS.refinar().then(() => $('#r-frase').focus()); }));
  $('#r-pacote').append(botao('Exportar o pacote de treino', () => tentar(() => pedir('treinoExportar', { voz: 'minha-voz' }), 'Pacote pronto para enviar.')));
  $('#r-nova-b').append(botao('Acrescentar', async () => { const t = $('#r-nova').value.trim(); if (!t) return; await tentar(() => pedir('treinoFraseNova', { texto: t }), 'Frase acrescentada no fim.'); }));
};

// ---------------------------------------------------------------- figurinha com som (0.6, só no celular)
const fig = { imagem: '', amostra: '', amostraSeg: 0, cor: 'roxo', pronta: false };
const CORES_FIG = [['roxo', 'Roxo'], ['azul', 'Azul'], ['verde', 'Verde'], ['vermelho', 'Vermelho'], ['laranja', 'Laranja'], ['rosa', 'Rosa'], ['preto', 'Preto'], ['branco', 'Branco']];
TELAS.figurinha = () => {
  if (!vozes.length && !fig.amostra) {
    tela.innerHTML = `<h2>Figurinha com som</h2><p>Primeiro baixe uma voz.</p><div class="linha" id="f-b"></div>`;
    $('#f-b').append(botao('Baixar vozes', () => ir('motores'), 'principal'));
    return;
  }
  if (!fig.voz || !vozes.some(v => v.id === fig.voz)) fig.voz = (vozes.find(v => v.padrao) || vozes[0] || {}).id;
  tela.innerHTML = `<h2>Figurinha com som</h2>
  <label for="f-fala">O que a voz fala</label><textarea id="f-fala">${esc(fig.fala || '')}</textarea>
  <label for="f-voz">Voz</label>
  <select id="f-voz" class="escolha">${vozes.map(v => `<option value="${esc(v.id)}"${v.id === fig.voz ? ' selected' : ''}>${esc(v.nome)}</option>`).join('')}</select>
  <p class="suave" id="f-som"></p>
  <div class="linha" id="f-sb"></div>
  <label for="f-esc">Escrito na figurinha</label><input id="f-esc" value="${esc(fig.escrito || '')}">
  <label for="f-cor">Cor do fundo</label>
  <select id="f-cor" class="escolha">${CORES_FIG.map(c => `<option value="${c[0]}"${c[0] === fig.cor ? ' selected' : ''}>${c[1]}</option>`).join('')}</select>
  <p class="suave" id="f-img"></p>
  <div class="linha" id="f-ib"></div>
  <div class="cartao" id="f-pronta" hidden><h3>Pronta</h3><p id="f-pt"></p><div class="linha" id="f-pb"></div></div>`;
  const guardar = () => { fig.fala = $('#f-fala').value; fig.voz = $('#f-voz').value; fig.escrito = $('#f-esc').value; fig.cor = $('#f-cor').value; };
  ['#f-fala', '#f-voz', '#f-esc', '#f-cor'].forEach(k => $(k).onchange = guardar);
  const desenharSom = () => {
    $('#f-som').textContent = fig.amostra ? 'Som: áudio escolhido, ' + seg(fig.amostraSeg) + '.' : 'Som: a voz falando o texto.';
    const b = $('#f-sb'); b.innerHTML = '';
    b.append(botao(fig.amostra ? 'Trocar o áudio' : 'Usar um áudio', async () => {
      const r = await tentar(() => pedir('abrirAudio'));
      if (r && r.amostra) { fig.amostra = r.amostra; fig.amostraSeg = r.segundos; desenharSom(); avisar('Áudio escolhido: ' + seg(r.segundos) + (r.segundos > 10 ? '. A figurinha usa os 10 primeiros segundos.' : '.')); }
    }));
    if (fig.amostra) b.append(botao('Usar a voz', () => { fig.amostra = ''; desenharSom(); avisar('A voz fala o texto.'); }));
  };
  const desenharImagem = () => {
    $('#f-img').textContent = fig.imagem ? 'Imagem: ' + fig.imagem + '.' : 'Sem imagem: cartão com a cor e o escrito.';
    const b = $('#f-ib'); b.innerHTML = '';
    b.append(botao(fig.imagem ? 'Trocar a imagem' : 'Escolher uma imagem', async () => {
      const r = await tentar(() => pedir('figurinhaImagem'));
      if (r) { fig.imagem = r.nome || 'escolhida'; desenharImagem(); avisar('Imagem escolhida.'); }
    }));
    if (fig.imagem) b.append(botao('Tirar a imagem', async () => { await pedir('figurinhaSemImagem'); fig.imagem = ''; desenharImagem(); }));
  };
  const mostrarPronta = (r) => {
    $('#f-pronta').hidden = false;
    $('#f-pt').textContent = 'Figurinha de ' + seg(r.segundos) + (r.cortou ? ' (o som foi cortado em 10 segundos)' : '') + '. '
      + (r.galeria === 'ok' ? 'O vídeo está na galeria, pasta Orfeu, e o som em Música, Orfeu.' : 'Não deu para pôr na galeria: use Compartilhar.')
      + ' No WhatsApp: figurinhas, Criar, escolha o vídeo; se pedir, adicione o som.';
    const b = $('#f-pb'); b.innerHTML = '';
    b.append(botao('Mandar o vídeo pro WhatsApp', () => tentar(() => pedir('figurinhaCompartilhar', { qual: 'video', whatsapp: true }))),
      botao('Compartilhar o vídeo', () => tentar(() => pedir('figurinhaCompartilhar', { qual: 'video' }))),
      botao('Compartilhar o som', () => tentar(() => pedir('figurinhaCompartilhar', { qual: 'som' }))));
  };
  desenharSom(); desenharImagem();
  rodape(
    botao('Ouvir', () => { guardar(); return fig.amostra ? tentar(() => pedir('ouvirAmostra', { amostra: fig.amostra })) : tentar(() => pedir('ouvir', { id: fig.voz, texto: fig.fala || fig.escrito })); }, 'principal'),
    botao('Criar', async () => {
      guardar();
      const texto = (fig.fala || '').trim() || (fig.escrito || '').trim();
      if (!fig.amostra && !texto) { avisar('Escreva o que a voz fala.'); $('#f-fala').focus(); return; }
      avisar('Criando a figurinha…');
      const r = await tentar(() => pedir('figurinha', { id: fig.voz, texto, escrito: fig.escrito || '', cor: fig.cor, amostra: fig.amostra }));
      if (r) { mostrarPronta(r); avisar('Figurinha pronta.'); const h = $('#f-pronta h3'); h.tabIndex = -1; h.focus(); }
    }),
    botao('Parar', () => pedir('parar')));
};

// ---------------------------------------------------------------- mais: chaves, dicionário, sobre
TELAS.mais = () => {
  tela.innerHTML = `<h2>Mais</h2><div class="linha" id="m-l"></div>
  <h2>Sobre</h2><div class="cartao"><p>Orfeu ${esc(estado.versao || '')}${PC ? ' para Windows' : ''}. Vozes que rodam no aparelho, clonagem e ajustes no estilo do Eloquence.</p>
  <p class="suave">Motores: Supertonic (Supertone), Piper (Rhasspy), Kokoro (hexgrad), Pocket TTS (Kyutai), ZipVoice (k2-fsa), pelo sherpa-onnx (k2-fsa, Apache 2.0); Phonon (Gradium, código MIT ou Apache 2.0, modelos 40m CC BY-NC 4.0: uso não comercial). Clone só vozes com permissão.</p></div>`;
  const l = $('#m-l');
  if (!PC) l.append(botao('Figurinha com som', () => ir('figurinha')), botao('Cópia de segurança', () => ir('copia')));
  l.append(botao('Procurar atualização', () => procurarAtualizacao(true)), botao('Chaves', () => ir('chaves')), botao('Dicionário de pronúncia', () => ir('dicionario')), botao('Vozes da conta Gradium', () => ir('gradium')));
  if (!PC) l.append(botao('Ajustes de voz do Android', () => pedir('ajustesTts')));
};

TELAS.chaves = () => {
  tela.innerHTML = `<h2>Chaves</h2>
  <div class="cartao"><h3>Hugging Face</h3><p>Para baixar o Phonon 40m (português). Crie uma conta de graça em huggingface.co, abra a página gradium/phonon-40m-pt, aceite os termos, e crie um código de acesso de leitura em Settings, Access Tokens.</p>
  <p class="suave">${estado.hf ? 'Já tem um código guardado.' : 'Nenhum código guardado.'}</p>
  <label for="k-hf">Código do Hugging Face</label><input id="k-hf" type="password" autocomplete="off"></div>
  <div class="cartao"><h3>Gradium</h3><p>Para clonar no Phonon e trazer vozes desenhadas. Crie de graça no Gradium Studio (studio.gradium.ai), em API keys.</p>
  <p class="suave">${estado.gradium ? 'Já tem uma chave guardada.' : 'Nenhuma chave guardada.'}</p>
  <label for="k-gr">Chave da Gradium</label><input id="k-gr" type="password" autocomplete="off"></div>
  <p class="suave">As chaves ficam só neste aparelho.</p>
  <div class="linha" id="k-b"></div>`;
  $('#k-b').append(botao('Salvar', async () => {
    const a = {}; if ($('#k-hf').value.trim()) a.hf = $('#k-hf').value; if ($('#k-gr').value.trim()) a.gradium = $('#k-gr').value;
    await tentar(() => pedir('chaves', a), 'Chaves salvas.'); ir('chaves', true);
  }, 'principal'), botao('Apagar as duas', async () => { await tentar(() => pedir('chaves', { hf: '', gradium: '' }), 'Chaves apagadas.'); ir('chaves', true); }));
};

TELAS.dicionario = async () => {
  const lista = (await tentar(() => pedir('dicionario'))) || [];
  tela.innerHTML = `<h2>Dicionário de pronúncia</h2><p class="suave">Ensine como falar uma palavra, sigla ou emoji. Vale para todas as vozes.</p>
  <label for="di-de">Escrito assim</label><input id="di-de" type="text">
  <label for="di-para">Falar assim</label><input id="di-para" type="text">
  <div class="linha" id="di-b"></div><div id="di-l"></div>`;
  $('#di-b').append(botao('Acrescentar', async () => {
    const de = $('#di-de').value.trim(), para = $('#di-para').value.trim(); if (!de) return;
    lista.push({ de, para }); await tentar(() => pedir('dicionarioSalvar', { lista }), 'Acrescentado.'); TELAS.dicionario();
  }, 'principal'));
  const l = $('#di-l');
  lista.forEach((e, i) => {
    const c = document.createElement('div'); c.className = 'cartao';
    c.innerHTML = `<p>${esc(e.de)}: fala ${esc(e.para)}</p>`;
    c.append(botao('Apagar', async () => { lista.splice(i, 1); await tentar(() => pedir('dicionarioSalvar', { lista }), 'Apagado.'); TELAS.dicionario(); }));
    l.append(c);
  });
};

// ---------------------------------------------------------------- atualização automática
// Ao abrir, o Orfeu procura versão nova. Baixa sozinho (no celular, se for Wi-Fi ou se for pequena) e instala sozinho
// quando dá (Windows sempre; Android 12 ou mais novo depois da primeira vez). Senão, aparece um cartão no Início.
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
  return 'Tem versão nova do Orfeu: ' + a.versionName + ' (' + mb(a.tamanho) + ').';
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
async function atualizacaoInstalar() {
  avisar(PC ? 'Instalando a versão ' + atualizacao.versionName + '. O Orfeu fecha e abre de novo sozinho.' : 'Instalando a versão ' + atualizacao.versionName + '. O Orfeu fecha; abra de novo depois.');
  setTimeout(() => tentar(() => pedir('atualizacaoInstalar')), 4000);
}
function atualizacaoEvento(d) {
  if (d.tipo === 'verificada') {
    const j = d.j;
    if (!j) { if (atualizacaoManual) avisar('Não deu para procurar atualização: ' + d.erro); return; }
    if (!(j.versionCode > j.instalada)) { atualizacao = null; atualizacaoCartao(); if (atualizacaoManual) avisar('O Orfeu já está na versão mais nova.'); return; }
    atualizacao = j;
    if (j.baixada) { atualizacao.baixada = true; atualizacaoCartao(); if (j.semPerguntar) atualizacaoInstalar(); else avisar(atualizacaoTexto() + ' Está no Início.'); return; }
    if (PC || j.redeLivre || (j.tamanho || 0) < 40 * 1048576) {
      atualizacao.pct = 0; pedir('atualizacaoBaixar');
      avisar('Tem versão nova do Orfeu: ' + j.versionName + '. Estou baixando sozinho.');
    } else avisar(atualizacaoTexto() + ' Você está no plano de dados: para baixar, vá ao Início.');
    atualizacaoCartao();
  } else if (d.tipo === 'progresso') { if (atualizacao) { atualizacao.pct = d.pct; atualizacaoCartao(); } }
  else if (d.tipo === 'baixada') {
    if (!atualizacao) return;
    delete atualizacao.pct;
    if (!d.ok) { atualizacao.erro = d.erro; atualizacaoCartao(); avisar(atualizacaoTexto()); return; }
    atualizacao.baixada = true; atualizacao.erro = ''; atualizacaoCartao();
    if (atualizacao.semPerguntar) atualizacaoInstalar();
    else avisar('A versão ' + atualizacao.versionName + ' está pronta. No Início, toque em Instalar atualização. Desta vez o Android pergunta; nas próximas, instala sozinho.');
  } else if (d.tipo === 'resultado') {
    const r = d.resultado;
    if (r === 'permissao') avisar('Permita que o Orfeu instale apps, volte aqui e toque em Instalar atualização de novo.');
    else if (r === 'perguntar') avisar('Confirme a instalação na janela do Android.');
    else if (r === 'cancelada') avisar('Instalação cancelada. Dá para instalar depois, no Início.');
    else avisar('A atualização não instalou: ' + (d.erro || 'erro'));
  }
}
async function atualizacaoAoAbrir() {
  try {
    let r = await pedir('atualizacaoAcabou');
    if (r) { r = typeof r === 'string' ? JSON.parse(r) : r; avisar('Orfeu atualizado para a versão ' + r.versao + '. ' + (r.novidades || '')); }
  } catch (e) { /* nada */ }
  setTimeout(() => procurarAtualizacao(false), 5000);
}

ir('inicio', true);
atualizacaoAoAbrir();
