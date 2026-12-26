// Ânima: tudo da página. Fonte da verdade da interface.
'use strict';

const $ = (id) => document.getElementById(id);

// ---------------------------------------------------------------- Ponte com o Android
// No navegador (testes), uma ponte de mentira guarda os baralhos no localStorage.
const A = window.Android || (() => {
  const chave = 'teste.baralhos';
  const ler = () => JSON.parse(localStorage.getItem(chave) || '{}');
  const gravar = (o) => localStorage.setItem(chave, JSON.stringify(o));
  window.__teste = { mandadas: [], guardadas: [], vibrou: 0 };
  return {
    versao: () => 'teste',
    listarBaralhos: () => JSON.stringify(Object.entries(ler()).map(([id, b]) => Object.assign({}, b, { id, fotos: b.fotos || {} }))),
    salvarBaralho: (id, json) => { const o = ler(); const f = (o[id] && o[id].fotos) || {}; o[id] = Object.assign(JSON.parse(json), { fotos: f }); gravar(o); return true; },
    apagarBaralho: (id) => { const o = ler(); delete o[id]; gravar(o); return true; },
    apagarFoto: (id, c) => { const o = ler(); if (o[id]) delete o[id].fotos[c]; gravar(o); return true; },
    fotografar: (id, c) => setTimeout(() => { const o = ler(); o[id].fotos[c] = { v: Date.now(), w: 600, h: 1000 }; gravar(o); window.fotoPronta(id, c, JSON.stringify({ w: 600, h: 1000, v: Date.now() }), ''); }, 50),
    escolherFotos: (id, lista) => setTimeout(() => {
      const o = ler(); const feitas = JSON.parse(lista).map((c) => { o[id].fotos[c] = { v: Date.now(), w: 600, h: 1000 }; return { carta: c, arquivo: c + '.jpg' }; });
      gravar(o); window.fotosImportadas(JSON.stringify(feitas), '');
    }, 50),
    guardarEditada: (id, c, b64) => setTimeout(() => { const o = ler(); o[id].fotos[c] = { v: Date.now(), w: 600, h: 1000 }; gravar(o); window.__teste.editada = { id, c, tamanho: b64.length }; window.editadaGuardada(id, c, JSON.stringify({ w: 600, h: 1000, v: Date.now() }), ''); }, 30),
    conferirFoto: () => setTimeout(() => window.fotoConferida('{"inteira":true,"cortado":"","problema":"","descricao":"Carta inteira."}', ''), 30),
    ajustarFoto: (id, c, aj) => setTimeout(() => window.fotoPronta(id, c, JSON.stringify({ w: 600, h: 1000, v: Date.now(), auto: JSON.parse(aj).auto ? true : undefined }), ''), 30),
    exportarBaralho: (id, modo) => setTimeout(() => window.baralhoExportado(true, modo === 'guardar' ? 'Guardei na pasta Download.' : ''), 30),
    pdfBaralhoEscolher: () => setTimeout(() => window.pdfBaralhoLido(window.__teste.pdfLido || '', window.__teste.pdfLido ? '' : 'cancelado'), 50),
    pdfBaralhoImportar: (id, pedido) => setTimeout(() => {
      const p = JSON.parse(pedido); window.__teste.pdfPedido = p;
      const o = ler(); const feitas = p.cartas.map((c, k) => { o[id].fotos[c] = { v: Date.now(), w: 600, h: 1000 }; return { carta: c, arquivo: 'página ' + (k + 1) }; });
      gravar(o); window.fotosImportadas(JSON.stringify(feitas), '');
    }, 50),
    importarBaralho: () => setTimeout(() => window.baralhoImportado('', 'cancelado'), 30),
    temAcelerometro: () => true,
    sacudirLigar: () => {}, sacudirConfig: (j) => { window.__teste.sensor = JSON.parse(j); }, vibracaoIntensidade: (n) => { window.__teste.vibracao = n; }, sacudirDesligar: () => { window.__teste.sensor = ''; },
    vibrar: () => { window.__teste.vibrou++; },
    vibrarRitmo: (r) => { window.__teste.vibrou++; window.__teste.ritmo = r; },
    vibrarEfeito: (n) => { window.__teste.vibrou++; window.__teste.efeito = n; return true; },
    leitorDeTela: () => window.__teste.leitor !== false, telaEconomica: (b) => { window.__teste.economica = b; },
    mandarImagem: (b64, texto, nome) => window.__teste.mandadas.push({ tamanho: b64.length, texto, nome, b64 }),
    guardarImagem: (b64, nome) => { window.__teste.guardadas.push({ tamanho: b64.length, nome }); setTimeout(() => window.imagemGuardada(true, 'Guardei na galeria.'), 30); },
    soloAbrir: () => { window.__teste.solo = 'aberta'; setTimeout(() => window.soloPronta(''), 30); },
    soloAbrirModo: (modo) => { window.__teste.solo = 'aberta:' + modo; setTimeout(() => window.soloPronta(''), 30); },
    soloFoco: (x, y) => { window.__teste.foco = [x, y]; },
    soloVisor: (t, h) => { window.__teste.visor = [t, h]; },
    mandarTexto: (t) => { window.__teste.texto = t; },
    soloFechar: () => { window.__teste.solo = 'fechada'; },
    soloContinuar: () => { window.__teste.solo = 'continuar'; },
    soloTirar: () => setTimeout(() => { window.guiaCarta('{"estado":"foto"}'); window.soloFoto('{"w":600,"h":1000,"endireitada":true}'); }, 30),
    soloLanterna: () => true,
    lerCarta: (chave, modelo, nomes) => { window.__teste.lida = { chave, modelo, nomes: JSON.parse(nomes) }; setTimeout(() => window.cartaLida(window.__teste.respostaGemini || '{"nome":"O Louco","lista":"","giro":90,"legivel":true,"problema":""}', ''), 30); },
    guardarSolo: (id, c, giro) => setTimeout(() => { const o = ler(); o[id].fotos[c] = { v: Date.now(), w: 600, h: 1000 }; gravar(o); window.__teste.giro = giro; window.fotoPronta(id, c, JSON.stringify({ w: 600, h: 1000, v: Date.now(), solo: true, cantos: [0.1,0.1,0.9,0.1,0.9,0.9,0.1,0.9], folga: 3.5 }), ''); }, 30),
    colar: () => 'AIzaTESTE123',
    pdfComecar: (nome) => { window.__teste.pdf = { nome, partes: [] }; return true; },
    pdfParte: (b64) => { window.__teste.pdf.partes.push(b64); return true; },
    pdfFim: (acao) => { window.__teste.pdf.acao = acao; setTimeout(() => window.pdfPronto(true, acao === 'guardar' ? 'Guardei na pasta Download, em Ânima.' : ''), 30); },
    carrosselComecar: () => { window.__teste.carrossel = []; },
    carrosselParte: (b64, nome) => { window.__teste.carrossel.push({ nome, b64 }); return true; },
    carrosselMandar: (texto) => { window.__teste.carrosselMandado = texto; },
    carrosselGuardar: () => setTimeout(() => window.imagemGuardada(true, 'Guardei as imagens.'), 30)
  };
})();

// ---------------------------------------------------------------- Perfis de oraculista
// Cada perfil tem os seus ajustes, aparência, som, tiragens guardadas e materiais. O primeiro (p1) usa as chaves antigas,
// então quem já usava o app não perde nada; os outros guardam em "chave@id".
const CHAVES_DO_PERFIL = new Set(['tarot.cfg', 'tarot.historico', 'tarot.leitura', 'tarot.materiais', 'tarot.consulentes', 'tarot.consultas', 'tarot.consultaAtiva', 'tarot.predefinicoes']);
let perfis = (() => { try { return JSON.parse(localStorage.getItem('anima.perfis')); } catch (e) { return null; } })();
if (!Array.isArray(perfis) || !perfis.length) { perfis = [{ id: 'p1', nome: '', criado: Date.now() }]; localStorage.setItem('anima.perfis', JSON.stringify(perfis)); }
let perfilId = localStorage.getItem('anima.perfil') || perfis[0].id;
if (!perfis.some((p) => p.id === perfilId)) perfilId = perfis[0].id;
const chaveReal = (k, id) => { id = id || perfilId; return CHAVES_DO_PERFIL.has(k) && id !== 'p1' ? k + '@' + id : k; };
const salvarPerfis = () => localStorage.setItem('anima.perfis', JSON.stringify(perfis));
const perfilAtual = () => perfis.find((p) => p.id === perfilId);

// ---------------------------------------------------------------- Guardados
const guardado = (chave, padrao) => { try { const v = JSON.parse(localStorage.getItem(chaveReal(chave))); return v == null ? padrao : v; } catch (e) { return padrao; } };
const guardar = (chave, v) => { if (window.labAntes) window.labAntes(chave); localStorage.setItem(chaveReal(chave), JSON.stringify(v)); };

const CFG = Object.assign({
  fundo: 'escuro', nomes: true, numeros: true, titulo: true, data: true, assinatura: '', marcaDagua: 'discreta', tamanho: '320',
  sensib: '2', descricaoCartas: true, som: true, somCartas: 'gravado', volumeCartas: 100, vibrar: true, vibracao: 70,
  gestoEmbaralhar: 'lado', gestoCortar: 'batidas2', gestoTirar: 'virar', legenda: true, invertidas: false, estiloRunas: 'curto',
  semTexto: { lenormand: true }, chave: '', modelo: 'gemini-4-hydrogen',
  baralho: 'rws', tiragem: 'livre', livreQtd: 6, livrePorLinha: 6,
  menores: '1', porPosicao: '1', qtdMontes: '3', porMonte: '3', marca: 'cristais', sortearCristais: false, nomeCristal: true, formato: '45',
  // perfil: quem atende, abertura, aparência e artes (versão 1.9)
  oraculista: '', oraculistaImagem: true, oraculistaPdf: true,
  abertura: 'completa', somAbertura: 'tigela-eletronica', volumeAbertura: 80, falarBoasVindas: true, somMeu: null,
  tema: 'noite', fonteTitulo: 'cinzel', fonteTexto: 'sistema', letra: 'normal', botoes: 'brilho', icones: true, fundoTela: 'estrelas', animacoes: 'todas', simples: false,
  artes: {}, gestos: true, imagensAbertas: true, mostrarRepetir: false
}, guardado('tarot.cfg', {}));
const salvarCfg = () => guardar('tarot.cfg', CFG);
if (!['cristais', 'numeros'].includes(CFG.marca)) {
  if (['discreta', 'forte', 'nenhuma'].includes(CFG.marca) && !guardado('tarot.cfg', {}).marcaDagua) CFG.marcaDagua = CFG.marca;
  CFG.marca = 'cristais';
}

// nomes mudados nos baralhos que vêm no app: {baralho: {carta: nome}} (a 1.0 guardava só os do Rider-Waite-Smith)
let nomesEmbutidos = guardado('tarot.nomesEmbutidos', null) || { rws: guardado('tarot.nomesRWS', {}) };
let minhasTiragens = guardado('tarot.minhasTiragens', []);
let historico = guardado('tarot.historico', []);
let leitura = guardado('tarot.leitura', null); // a tiragem em andamento

// ---------------------------------------------------------------- Falar
let avisoRelogio = 0;
// O leitor de tela ouve #fala e #alerta (escondidos, sem papel de "status", para o TalkBack não dizer "status");
// eles se esvaziam logo depois, para não aparecerem ao passar o dedo pela tela. #avisos é só a faixa visível.
const falaRelogio = {};
function falar(texto, urgente) {
  const r = urgente ? $('alerta') : $('fala');
  r.textContent = '';
  // pequena espera para o leitor de tela perceber a mudança mesmo com o mesmo texto
  setTimeout(() => { r.textContent = texto; }, 60);
  clearTimeout(falaRelogio[r.id]);
  falaRelogio[r.id] = setTimeout(() => { r.textContent = ''; }, 2500 + texto.length * 60);
  if (!urgente) {
    $('avisos').textContent = texto;
    clearTimeout(avisoRelogio); avisoRelogio = setTimeout(() => { if ($('avisos').textContent === texto) $('avisos').textContent = ''; }, 9000);
  }
  falarNoPopup(texto, urgente);
}
// Com um popup (<dialog> modal) aberto, o resto da página fica inerte e o leitor de tela NÃO ouve #fala nem #alerta
// (foi o que calou o "Guardei na galeria" depois da 1.45). Por isso a fala também vai para uma região dentro do popup aberto.
function regiaoDoPopup(d, urgente) {
  const cls = urgente ? 'fala-popup-alerta' : 'fala-popup';
  let r = d.querySelector('.' + cls);
  if (!r) {
    r = document.createElement('div');
    r.className = 'so-leitor ' + cls;
    r.setAttribute('aria-live', urgente ? 'assertive' : 'polite');
    r.setAttribute('aria-atomic', 'true');
    d.appendChild(r);
  }
  return r;
}
function falarNoPopup(texto, urgente) {
  const d = document.querySelector('dialog[open]');
  if (!d) return;
  const r = regiaoDoPopup(d, urgente);
  r.textContent = '';
  setTimeout(() => { r.textContent = texto; }, 60);
  clearTimeout(r._relogio);
  r._relogio = setTimeout(() => { r.textContent = ''; }, 2500 + texto.length * 60);
}
// as regiões já existem antes de abrir o popup, para o leitor de tela perceber a primeira fala
document.querySelectorAll('dialog').forEach((d) => { regiaoDoPopup(d, false); regiaoDoPopup(d, true); });
window.aviso = (t) => falar(t);
/** Valor falado de um controle deslizante: só em aria-valuetext, nunca no nome. */
function valorFalado(id, texto) { $(id).setAttribute('aria-valuetext', texto($(id).value)); }
const porCento = (v) => v + ' por cento';

// ---------------------------------------------------------------- Diálogo (prompt e confirm não funcionam na WebView)
function perguntar(texto, opcoes) {
  opcoes = opcoes || {};
  return new Promise((resolver) => {
    const d = $('dialogo');
    const anterior = dialogoAberto;
    $('dlg-texto').textContent = texto;
    $('dlg-campo-caixa').hidden = !opcoes.campo;
    $('dlg-rotulo').textContent = opcoes.rotulo || 'Texto';
    $('dlg-campo').value = opcoes.valor || '';
    const campoId = opcoes.longo ? 'dlg-area' : 'dlg-campo';
    $('dlg-campo').hidden = !!opcoes.longo; $('dlg-area').hidden = !opcoes.longo;
    $('dlg-area').value = opcoes.valor || '';
    $('dlg-rotulo').htmlFor = campoId;
    // já aqui, antes do foco: a união de rótulos (mesa-ajustes.js) só chega depois
    $(campoId).setAttribute('aria-label', opcoes.rotulo || 'Texto');
    // com campo, a pergunta é o nome do diálogo; sem campo, o foco já vai para a pergunta e o nome não a repete
    if (opcoes.campo) { d.removeAttribute('aria-label'); d.setAttribute('aria-labelledby', 'dlg-texto'); } else { d.removeAttribute('aria-labelledby'); d.setAttribute('aria-label', 'Confirmação'); }
    $('dlg-sim').textContent = opcoes.sim || 'Confirmar';
    $('dlg-nao').textContent = opcoes.nao || 'Cancelar';
    d.returnValue = '';
    d.onclose = () => {
      dialogoAberto = anterior;
      if (d.returnValue !== 'sim') resolver(null);
      else resolver(opcoes.campo ? $(campoId).value.trim() : true);
    };
    dialogoAberto = d;
    d.showModal();
    setTimeout(() => (opcoes.campo ? $(campoId) : $('dlg-texto')).focus(), 50);
    if (!opcoes.campo) { $('dlg-texto').tabIndex = -1; }
  });
}
let dialogoAberto = null;

// ---------------------------------------------------------------- Telas
let telaAtual = 'inicio';
const pilha = [];
function ir(nome, semPilha) {
  if (telaAtual === 'carta') salvarCamposCarta(); // nome e descrição digitados e ainda não guardados
  if (window.diarioGate && window.diarioGate(nome, semPilha)) return; // diário bloqueado: pede a senha antes (diario-bloqueio.js)
  if (dialogoAberto) dialogoAberto.close();
  if (telaAtual === 'sozinha' && nome !== 'sozinha') soloSair();
  if (telaAtual === 'iching' && nome !== 'iching') pararSensor();
  if (telaAtual === 'oraculos' && nome !== 'oraculos') pararSensor();
  if (telaAtual === 'embaralhar' && nome !== 'embaralhar') { pararSensor(); if (monte && baralhoDoMonte) salvarMonte(baralhoDoMonte, monte); }
  if (telaAtual === 'mesa' && nome !== 'mesa') { pararSensor(); if (window.aoSairDaMesa) window.aoSairDaMesa(); }
  if (!semPilha && telaAtual !== nome) pilha.push(telaAtual);
  document.querySelectorAll('.tela').forEach((t) => { t.hidden = t.id !== 'tela-' + nome; });
  telaAtual = nome;
  window.scrollTo(0, 0);
  const preparar = PREPARAR[nome];
  if (preparar) preparar();
  const h = document.querySelector('#tela-' + nome + ' h1, #tela-' + nome + ' h2');
  if (h) setTimeout(() => h.focus(), 80);
}
function voltar() {
  if (dialogoAberto) { dialogoAberto.close('nao'); return true; }
  if (telaAtual === 'inicio') return false;
  let destino = pilha.pop() || 'inicio';
  ir(destino, true);
  return true;
}
window.voltarAndroid = voltar;
document.querySelectorAll('button.voltar').forEach((b) => b.addEventListener('click', voltar));

const PREPARAR = {};

// ---------------------------------------------------------------- Sorteio
function aleatorio(n) { // inteiro de 0 a n-1, sem viés
  if (n <= 1) return 0;
  const lim = Math.floor(0x100000000 / n) * n;
  const b = new Uint32Array(1);
  do { crypto.getRandomValues(b); } while (b[0] >= lim);
  return b[0] % n;
}
const moeda = () => aleatorio(2) === 1;

// ---------------------------------------------------------------- Baralhos
let BARALHOS = [];

function proporcaoDe(b) {
  if (b.embutido) return b.prop;
  const r = Object.values(b.fotos || {}).filter((f) => f.w > 0 && f.h > 0).map((f) => f.w / f.h).sort((x, y) => x - y);
  if (!r.length) return 350 / 600;
  const m = r[Math.floor(r.length / 2)];
  // foto deitada no meio de cartas em pé não manda: a carta é sempre de pé
  return m > 1 ? 1 / m : m;
}

function carregarBaralhos() {
  const embutidos = EMBUTIDOS.map((e) => {
    const nomes = nomesEmbutidos[e.id] || {};
    const limpa = e.pastaSemTexto && (CFG.semTexto || {})[e.id] !== false;
    return { id: e.id, nome: e.nome, embutido: true, temSemTexto: !!e.pastaSemTexto, pasta: limpa ? e.pastaSemTexto : e.pasta, prop: e.prop, cartas: e.cartas().map((c) => ({ id: c.id, nome: nomes[c.id] || c.nome })) };
  });
  let meus = [];
  try { meus = JSON.parse(A.listarBaralhos()) || []; } catch (e) { meus = []; }
  meus.sort((x, y) => (x.criado || 0) - (y.criado || 0));
  BARALHOS = embutidos.concat(meus);
  BARALHOS.forEach((b) => { b.proporcao = proporcaoDe(b); });
  if (!acharBaralho(CFG.baralho)) { CFG.baralho = 'rws'; salvarCfg(); }
}
const acharBaralho = (id) => BARALHOS.find((b) => b.id === id);
const acharCarta = (b, id) => b && b.cartas.find((c) => c.id === id);
/** O baralho de uma carta da mesa: a carta de clarificação (outro baralho, desde a 1.24) guarda o id dele em c.b. */
const baralhoDaCarta = (l, c) => acharBaralho(c && c.b ? c.b : l.baralhoId);

function urlCarta(b, c) {
  if (!b || !c) return '';
  if (b.embutido) return b.pasta + '/' + c.id + '.jpg';
  const f = b.fotos && b.fotos[c.id];
  return f ? 'meus/' + b.id + '/' + c.id + '.jpg?v=' + f.v : '';
}
const temFoto = (b, c) => b.embutido || !!(b.fotos && b.fotos[c.id]);

function salvarBaralho(b) {
  if (b.embutido) return true;
  const dados = { nome: b.nome, criado: b.criado, prox: b.prox, tiragem: b.tiragem || '', cartas: b.cartas.map((c) => ({ id: c.id, nome: c.nome, descricao: c.descricao || undefined, ajuste: c.ajuste, ajusteTirada: c.ajusteTirada, edicao: c.edicao, tamanhoFoto: c.tamanhoFoto })) };
  const ok = A.salvarBaralho(b.id, JSON.stringify(dados));
  if (!ok) falar(window.labMotivo ? window.labMotivo('Não consegui guardar o baralho.', 'Motivo provável: falta espaço no celular ou o Android recusou gravar na pasta do app. Libere espaço e tente de novo.') : 'Não consegui guardar o baralho.', true);
  return ok;
}

function descreverBaralho(b) {
  const n = b.cartas.length;
  if (b.embutido) return b.nome + ', ' + n + ' cartas, vem com o app';
  if (!n) return b.nome + ', ainda sem cartas';
  const f = b.cartas.filter((c) => temFoto(b, c)).length;
  return b.nome + ', ' + n + (n === 1 ? ' carta' : ' cartas') + ', ' + (f === n ? 'todas com foto' : f + ' com foto');
}

// ---------------------------------------------------------------- Arcanos maiores e menores, verso
const normal = (t) => String(t || '').normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLowerCase().replace(/[^a-z0-9]+/g, ' ').trim();
const semArtigo = (t) => t.replace(/^(o|a|os|as)\s+/, '');
const NOMES_MAIORES = new Set(ARCANOS_MAIORES.concat(MAIORES_OUTROS_NOMES).map((n) => semArtigo(normal(n))));
const NAIPES_RE = /\b(paus|copas|espadas|ouros|bastoes|bastos|varas|calices|tacas|pentaculos|pentagramas|moedas|discos)\b/;
/** A carta chamada "Verso" de um baralho próprio é a foto das costas das cartas: não entra no monte. */
const ehVerso = (c) => normal(c.nome) === 'verso';
/** 'maior', 'menor' ou '' (não é tarot, ou o nome não diz). */
function grupoDaCarta(b, c) {
  if (!b || !c) return '';
  if (b.embutido) return b.id === 'rws' ? (c.id[0] === 'm' ? 'maior' : 'menor') : '';
  // tira número na frente: "XIII A Morte", "13 - A Morte"
  const n = normal(c.nome).replace(/^([ivxl]+|\d+)\s+/, '');
  if (NAIPES_RE.test(n)) return 'menor';
  if (NOMES_MAIORES.has(semArtigo(n))) return 'maior';
  return '';
}
function contarGrupos(b) {
  const r = { maior: 0, menor: 0 };
  b.cartas.forEach((c) => { const g = grupoDaCarta(b, c); if (g) r[g]++; });
  return r;
}
const cartasDoMonte = (b) => b.cartas.filter((c) => !ehVerso(c));

// ---------------------------------------------------------------- Monte (a ordem das cartas de cada baralho, guardada entre tiragens)
function monteDe(b) {
  const g = guardado('tarot.monte.' + b.id, null);
  const ids = cartasDoMonte(b).map((c) => c.id);
  let ordem = g && Array.isArray(g.ordem) ? g.ordem.filter((id) => ids.includes(id)) : [];
  const inv = new Set(g && Array.isArray(g.inv) ? g.inv.filter((id) => ids.includes(id)) : []);
  // cartas novas, ou que estavam numa tiragem, voltam por cima
  const fora = ids.filter((id) => !ordem.includes(id));
  ordem = fora.concat(ordem);
  return { ordem, inv };
}
function salvarMonte(b, m) { guardar('tarot.monte.' + b.id, { ordem: m.ordem, inv: Array.from(m.inv) }); }

/** Embaralhada de mão (riffle): corta perto do meio e intercala os dois montes caindo de um lado e do outro. */
function riffle(m, girarMetade) {
  const n = m.ordem.length;
  let k = 0;
  for (let i = 0; i < n; i++) if (moeda()) k++;
  let esq = m.ordem.slice(0, k), dir = m.ordem.slice(k);
  if (girarMetade) dir.forEach((id) => { if (m.inv.has(id)) m.inv.delete(id); else m.inv.add(id); });
  const saida = [];
  while (esq.length || dir.length) {
    if (aleatorio(esq.length + dir.length) < esq.length) saida.push(esq.shift()); else saida.push(dir.shift());
  }
  m.ordem = saida;
}
/** Embaralhada por cima (overhand): pequenos montes passam de uma mão para a outra. */
function overhand(m) {
  const n = m.ordem.length, saida = [];
  let i = 0;
  while (i < n) { const t = 1 + aleatorio(Math.max(2, Math.round(n / 8))); saida.unshift(...m.ordem.slice(i, i + t)); i += t; }
  m.ordem = saida;
}
function cortar(m) {
  const n = m.ordem.length;
  if (n < 3) return 0;
  const ponto = Math.round(n * 0.25) + aleatorio(Math.max(1, Math.round(n * 0.5)));
  m.ordem = m.ordem.slice(ponto).concat(m.ordem.slice(0, ponto));
  return ponto;
}

// ---------------------------------------------------------------- Sons
let audio = null;
function ctxAudio() {
  if (!audio) { try { audio = new (window.AudioContext || window.webkitAudioContext)(); } catch (e) { audio = null; } }
  if (audio && audio.state === 'suspended') audio.resume();
  return audio;
}
function ruido(ac, dur) {
  const b = ac.createBuffer(1, Math.ceil(ac.sampleRate * dur), ac.sampleRate);
  const d = b.getChannelData(0);
  for (let i = 0; i < d.length; i++) d[i] = Math.random() * 2 - 1;
  return b;
}
// Saídas com reforço (versão 1.14: os sons estavam baixos) e um limitador, para o reforço não estourar.
let saidaCartasNo = null, saidaAberturaNo = null;
function limitador(ac) {
  const c = ac.createDynamicsCompressor();
  c.threshold.value = -8; c.knee.value = 6; c.ratio.value = 12; c.attack.value = 0.002; c.release.value = 0.15;
  c.connect(ac.destination);
  return c;
}
const volumeDe = (v, padrao) => Math.max(0, Math.min(100, Number(v == null ? padrao : v))) / 100;
/** Sons das cartas: volume dos Ajustes (5 a 100), 100 é 1,8 vez o de antes. */
function saidaCartas(ac) {
  if (!saidaCartasNo) { saidaCartasNo = ac.createGain(); saidaCartasNo.connect(limitador(ac)); }
  saidaCartasNo.gain.value = 1.8 * volumeDe(CFG.volumeCartas, 100);
  return saidaCartasNo;
}
/** Som de abertura: o volume próprio dele vai no som; aqui, o reforço. */
function saidaAbertura(ac) {
  if (!saidaAberturaNo) { saidaAberturaNo = ac.createGain(); saidaAberturaNo.gain.value = 1.7; saidaAberturaNo.connect(limitador(ac)); }
  return saidaAberturaNo;
}
// Sons de cartas: gravados (Freesound, padrão) ou feitos pelo app (Ajustes, CFG.somCartas = 'feito').
const SONS_CARTAS = {
  riffle: ['sons/cartas-riffle-1.mp3', 'sons/cartas-riffle-2.mp3', 'sons/cartas-riffle-3.mp3', 'sons/cartas-riffle-4.mp3'],
  cortar: ['sons/cartas-cortar.mp3'], bater: ['sons/cartas-bater.mp3'], virar: ['sons/cartas-virar.mp3']
};
const buffersCartas = {};
function carregarSonsCartas() {
  const ac = ctxAudio(); if (!ac) return;
  Object.values(SONS_CARTAS).flat().forEach((url) => {
    if (buffersCartas[url]) return;
    buffersCartas[url] = 'carregando';
    fetch(url).then((r) => r.arrayBuffer()).then((d) => new Promise((ok, erro) => ac.decodeAudioData(d, ok, erro)))
      .then((buf) => { buffersCartas[url] = buf; }).catch(() => { delete buffersCartas[url]; });
  });
}
const somGravado = () => CFG.somCartas !== 'feito';
let ultimoRiffle = -1, riffleTocando = null, ladoDoRiffle = 1;
/** Toca um som gravado; devolve false se ainda não carregou (aí vai o feito pelo app). */
function tocarCarta(qual, o) {
  o = o || {};
  const ac = ctxAudio(); if (!ac) return false;
  const lista = SONS_CARTAS[qual];
  let i = 0;
  if (lista.length > 1) { do { i = Math.floor(Math.random() * lista.length); } while (i === ultimoRiffle); ultimoRiffle = i; }
  const buf = buffersCartas[lista[i]];
  if (!buf || buf === 'carregando') { carregarSonsCartas(); return false; }
  const t = ac.currentTime + (o.atraso || 0);
  const f = ac.createBufferSource(), g = ac.createGain();
  f.buffer = buf; f.playbackRate.value = o.velocidade || 1;
  g.gain.setValueAtTime(o.volume == null ? 0.9 : o.volume, t);
  let saida = g;
  if (ac.createStereoPanner && o.lado) { const p = ac.createStereoPanner(); p.pan.value = o.lado; g.connect(p); saida = p; }
  f.connect(g); saida.connect(saidaCartas(ac));
  const dur = buf.duration / (o.velocidade || 1);
  const fim = o.max ? Math.min(dur, o.max) : dur;
  if (fim < dur) { g.gain.setValueAtTime(o.volume == null ? 0.9 : o.volume, t + fim - 0.06); g.gain.linearRampToValueAtTime(0.0001, t + fim); }
  f.start(t); f.stop(t + fim + 0.02);
  return { f, g, fim: t + fim };
}
/** Um estalo de carta: ruído curtinho e agudo, num lado do som. */
function estalo(ac, t, v, lado, freq) {
  const f = ac.createBufferSource(); f.buffer = ruido(ac, 0.03);
  const filtro = ac.createBiquadFilter(); filtro.type = 'bandpass'; filtro.frequency.value = freq; filtro.Q.value = 1.4;
  const g = ac.createGain(); g.gain.setValueAtTime(0.0001, t); g.gain.linearRampToValueAtTime(v, t + 0.0015); g.gain.exponentialRampToValueAtTime(0.001, t + 0.018);
  f.connect(filtro); filtro.connect(g);
  if (ac.createStereoPanner) { const p = ac.createStereoPanner(); p.pan.value = lado; g.connect(p); p.connect(saidaCartas(ac)); }
  else g.connect(saidaCartas(ac));
  f.start(t); f.stop(t + 0.03);
}
/** Baque surdo: monte batendo na mesa. */
function baque(ac, t, v) {
  const o = ac.createOscillator(), g = ac.createGain();
  o.type = 'sine'; o.frequency.setValueAtTime(170, t); o.frequency.exponentialRampToValueAtTime(55, t + 0.12);
  g.gain.setValueAtTime(v, t); g.gain.exponentialRampToValueAtTime(0.001, t + 0.15);
  o.connect(g); g.connect(saidaCartas(ac)); o.start(t); o.stop(t + 0.16);
  const r = ac.createBufferSource(); r.buffer = ruido(ac, 0.05);
  const fr = ac.createBiquadFilter(); fr.type = 'lowpass'; fr.frequency.value = 900;
  const gr = ac.createGain(); gr.gain.setValueAtTime(v * 0.5, t); gr.gain.exponentialRampToValueAtTime(0.001, t + 0.05);
  r.connect(fr); fr.connect(gr); gr.connect(saidaCartas(ac)); r.start(t); r.stop(t + 0.06);
}
/**
 * Embaralhar: as duas metades do monte soltando as cartas intercaladas, uma da esquerda, uma da direita.
 * forca maior: mais alto e mais cartas; intervalo menor (balanço mais rápido): som mais rápido e mais curto.
 */
function somEmbaralhar(forca, intervalo) {
  if (!CFG.som) return;
  const ac = ctxAudio(); if (!ac) return;
  intervalo = Math.max(90, Math.min(1500, Number(intervalo) || 400));
  const rapidez = Math.max(0, Math.min(1, (500 - intervalo) / 380));
  const volume = Math.max(0.35, Math.min(1, 0.3 + forca / 22));
  ladoDoRiffle = -ladoDoRiffle;
  if (somGravado()) {
    // o som anterior some quando o próximo balanço começa
    if (riffleTocando) { try { const t = ac.currentTime; riffleTocando.g.gain.cancelScheduledValues(t); riffleTocando.g.gain.setValueAtTime(riffleTocando.g.gain.value, t); riffleTocando.g.gain.linearRampToValueAtTime(0.0001, t + 0.05); } catch (e) { } }
    const r = tocarCarta('riffle', { velocidade: 0.85 + rapidez * 0.6, volume, lado: ladoDoRiffle * 0.35, max: Math.max(0.25, intervalo / 1000 * 1.3) });
    if (r) { riffleTocando = r; return; }
  }
  const agora = ac.currentTime + 0.01;
  const dur = Math.max(0.14, Math.min(0.6, intervalo / 1000 * 0.8));
  const n = Math.round(10 + Math.min(30, forca * 1.5) + rapidez * 8);
  for (let i = 0; i < n; i++) {
    // as cartas caem cada vez mais juntas, como no fim de um riffle de verdade
    const p = i / n, t = agora + dur * (1 - Math.pow(1 - p, 1.6));
    const lado = (i % 2 ? 1 : -1) * (0.55 + Math.random() * 0.25);
    estalo(ac, t, volume * (0.35 + 0.35 * Math.random()), lado, 2600 + Math.random() * 1800);
  }
  // as metades se juntando no fim
  const tf = agora + dur + 0.02, f = ac.createBufferSource(); f.buffer = ruido(ac, 0.12);
  const fl = ac.createBiquadFilter(); fl.type = 'bandpass'; fl.frequency.value = 1800; fl.Q.value = 0.7;
  const g = ac.createGain(); g.gain.setValueAtTime(0.0001, tf); g.gain.linearRampToValueAtTime(volume * 0.3, tf + 0.02); g.gain.exponentialRampToValueAtTime(0.001, tf + 0.12);
  f.connect(fl); fl.connect(g); g.connect(saidaCartas(ac)); f.start(tf); f.stop(tf + 0.13);
}
/** Parou de balançar: o monte é ajeitado com uma batida leve. */
function somAjeitar() {
  if (!CFG.som) return;
  if (somGravado() && tocarCarta('bater', { volume: 0.55 })) return;
  const ac = ctxAudio(); if (ac) baque(ac, ac.currentTime, 0.35);
}
/** Monte batido na mesa (travar). */
function somBater() {
  if (!CFG.som) return;
  if (somGravado() && tocarCarta('bater', { volume: 1 })) return;
  const ac = ctxAudio(); if (!ac) return;
  baque(ac, ac.currentTime, 0.7); baque(ac, ac.currentTime + 0.09, 0.5);
}
/** Cortar: metade de cima sai deslizando para um lado e volta por baixo, duas batidas na mesa. */
function somCortar() {
  if (!CFG.som) return;
  if (somGravado() && tocarCarta('cortar', { volume: 1 })) return;
  const ac = ctxAudio(); if (!ac) return;
  const t = ac.currentTime, dur = 0.25;
  const f = ac.createBufferSource(); f.buffer = ruido(ac, dur);
  const filtro = ac.createBiquadFilter(); filtro.type = 'bandpass'; filtro.Q.value = 1.1;
  filtro.frequency.setValueAtTime(1500, t); filtro.frequency.exponentialRampToValueAtTime(3500, t + dur);
  const g = ac.createGain(); g.gain.setValueAtTime(0.001, t); g.gain.exponentialRampToValueAtTime(0.35, t + 0.05); g.gain.exponentialRampToValueAtTime(0.001, t + dur);
  f.connect(filtro); filtro.connect(g);
  if (ac.createStereoPanner) { const p = ac.createStereoPanner(); p.pan.setValueAtTime(-0.2, t); p.pan.linearRampToValueAtTime(0.7, t + dur); g.connect(p); p.connect(saidaCartas(ac)); }
  else g.connect(saidaCartas(ac));
  f.start(t); f.stop(t + dur);
  baque(ac, t + 0.28, 0.6); baque(ac, t + 0.5, 0.7);
}
/** Carta virada na mesa. */
function somTirar() {
  if (!CFG.som) return;
  if (somGravado() && tocarCarta('virar', { volume: 0.9 })) return;
  const ac = ctxAudio(); if (!ac) return;
  const t = ac.currentTime, dur = 0.22;
  const f = ac.createBufferSource(); f.buffer = ruido(ac, dur);
  const filtro = ac.createBiquadFilter(); filtro.type = 'bandpass'; filtro.Q.value = 1.2;
  filtro.frequency.setValueAtTime(1200, t); filtro.frequency.exponentialRampToValueAtTime(4200, t + dur);
  const g = ac.createGain(); g.gain.setValueAtTime(0.001, t); g.gain.exponentialRampToValueAtTime(0.5, t + 0.05); g.gain.exponentialRampToValueAtTime(0.001, t + dur);
  f.connect(filtro); filtro.connect(g); g.connect(saidaCartas(ac)); f.start(t); f.stop(t + dur);
}
// os gravados carregam no primeiro toque (o som só pode começar depois de um toque)
document.addEventListener('click', () => { if (CFG.som && somGravado()) carregarSonsCartas(); }, { once: true, capture: true });

// ---------------------------------------------------------------- Início
PREPARAR.inicio = () => {
  const b = acharBaralho(CFG.baralho);
  $('inicio-baralho').textContent = 'Baralho em uso: ' + (b ? b.nome : '—') + '.';
  const andamento = leitura && !leitura.guardadaSo && leitura.cartas.some(Boolean);
  $('b-continuar').hidden = !andamento;
  if (andamento) $('b-continuar').textContent = 'Voltar para a tiragem em andamento: ' + leitura.tiragem.nome + (leitura.cliente ? ', ' + leitura.cliente : '');
};
$('b-nova').onclick = () => ir('escolha');
$('b-continuar').onclick = () => { abrirMesa(leitura, false); };
$('b-historico').onclick = () => ir('historico');
$('b-baralhos').onclick = $('b-inicio-baralhos').onclick = () => ir('baralhos');
$('b-ajustes').onclick = () => ir('ajustes');
$('b-como').onclick = () => ir('como');
// Ajustes em categorias (1.29): cada uma é uma tela, e todas preenchem os campos pelo mesmo PREPARAR.ajustes
document.querySelectorAll('#aj-menu button[data-ir]').forEach((b) => { b.onclick = () => ir(b.dataset.ir); });
document.querySelectorAll('#aj-menu button[data-ir]').forEach((b) => { PREPARAR[b.dataset.ir] = () => { if (PREPARAR.ajustes) PREPARAR.ajustes(); }; });
const ehAjuste = (t) => t === 'ajustes' || String(t).startsWith('aj-');
$('hist-materiais').onclick = () => { leituraParaPdf = null; ir('materiais'); };

// ---------------------------------------------------------------- Escolher a tiragem
function todasTiragens() {
  const fixas = TIRAGENS.filter((t) => !t.livre);
  const minhas = minhasTiragens.map((t) => ({ id: t.id, nome: t.nome + ' (minha, ' + t.qtd + ' cartas)', titulo: t.nome, pos: emGrade(t.qtd, t.porLinha), minha: true }));
  return fixas.concat(minhas, TIRAGENS.filter((t) => t.livre));
}
PREPARAR.escolha = () => {
  const sb = $('e-baralho');
  sb.innerHTML = '';
  BARALHOS.forEach((b) => { const o = document.createElement('option'); o.value = b.id; o.textContent = descreverBaralho(b); sb.appendChild(o); });
  sb.value = CFG.baralho;
  const st = $('e-tiragem');
  st.innerHTML = '';
  todasTiragens().forEach((t) => { const o = document.createElement('option'); o.value = t.id; o.textContent = t.nome; st.appendChild(o); });
  st.value = todasTiragens().some((t) => t.id === CFG.tiragem) ? CFG.tiragem : 'livre';
  $('e-qtd').value = CFG.livreQtd; $('e-porlinha').value = CFG.livrePorLinha;
  $('e-todas').checked = CFG.livreTodas !== false;
  $('e-invertidas').checked = !!CFG.invertidas;
  $('e-estilo-runas').value = CFG.estiloRunas || 'curto';
  $('e-cliente').value = '';
  $('e-por-posicao').value = CFG.porPosicao;
  $('e-menores').value = CFG.menores; $('e-qtd-montes').value = CFG.qtdMontes; $('e-por-monte').value = CFG.porMonte;
  $('e-marca').value = CFG.marca; $('e-sortear').checked = !!CFG.sortearCristais; $('e-nome-cristal').checked = CFG.nomeCristal !== false;
  $('e-formato').value = CFG.formato;
  atualizarEscolha();
};
function atualizarEscolha() {
  const t = todasTiragens().find((x) => x.id === $('e-tiragem').value) || TIRAGENS[1];
  $('e-livre').hidden = !t.livre;
  $('e-estilo-runas-caixa').hidden = !ehRunas($('e-baralho').value);
  $('e-qtd-caixa').hidden = $('e-todas').checked;
  $('e-guardar-livre').hidden = $('e-todas').checked;
  $('e-apagar-minha').hidden = !t.minha;
  $('e-montes').hidden = !t.montes;
  $('e-afrodite').hidden = !t.afrodite;
  const europeuNoMonte = t.montes && $('e-por-monte').value === 'europeu';
  $('e-europeu').hidden = !(t.europeu || europeuNoMonte);
  const cristais = $('e-marca').value === 'cristais';
  $('e-sortear-caixa').hidden = !cristais; $('e-sortear-exp').hidden = !cristais; $('e-nome-cristal-caixa').hidden = !cristais;
  const b = acharBaralho($('e-baralho').value);
  const m = montarTiragem();
  let ex = m.explica || '';
  const erro = b && problemaDaTiragem(b, m);
  if (erro) ex += ' Atenção: ' + erro;
  $('e-explica').textContent = ex;
}
/** Diz por que esta tiragem não dá com este baralho (ou ''). */
function problemaDaTiragem(b, t) {
  const total = cartasDoMonte(b).length;
  if (!total) return 'este baralho não tem cartas.';
  const pede = { maior: 0, menor: 0 };
  t.pos.forEach((p) => { if (p.grupo) pede[p.grupo]++; });
  if (pede.maior || pede.menor) {
    const tem = contarGrupos(b);
    if (!tem.maior || !tem.menor) return 'o método europeu só funciona com tarot, e não achei ' + (!tem.maior ? 'arcanos maiores' : 'arcanos menores') + ' em ' + b.nome + '.' + (b.embutido ? '' : ' Nos baralhos próprios, o app reconhece pelo nome da carta: os maiores pelo nome (O Louco, A Morte...) e os menores pelo naipe (Paus, Copas, Espadas, Ouros).');
    if (pede.maior > tem.maior) return 'pede ' + pede.maior + ' arcanos maiores e ' + b.nome + ' tem ' + tem.maior + '.';
    if (pede.menor > tem.menor) return 'pede ' + pede.menor + ' arcanos menores e ' + b.nome + ' tem ' + tem.menor + '.';
  }
  if (t.pos.length > total) return 'esta tiragem pede ' + t.pos.length + ' cartas e ' + b.nome + ' tem ' + total + '.';
  return '';
}
$('e-tiragem').onchange = () => { CFG.tiragem = $('e-tiragem').value; salvarCfg(); atualizarEscolha(); };
$('e-baralho').onchange = () => { CFG.baralho = $('e-baralho').value; salvarCfg(); atualizarEscolha(); };
$('e-qtd').onchange = atualizarEscolha;
$('e-todas').onchange = () => { CFG.livreTodas = $('e-todas').checked; salvarCfg(); atualizarEscolha(); };
$('e-por-posicao').onchange = () => { CFG.porPosicao = $('e-por-posicao').value; salvarCfg(); atualizarEscolha(); };
$('e-pessoa1').onchange = atualizarEscolha; $('e-pessoa2').onchange = atualizarEscolha;
$('e-menores').onchange = () => { CFG.menores = $('e-menores').value; salvarCfg(); atualizarEscolha(); };
$('e-qtd-montes').onchange = () => { CFG.qtdMontes = $('e-qtd-montes').value; salvarCfg(); atualizarEscolha(); };
$('e-por-monte').onchange = () => { CFG.porMonte = $('e-por-monte').value; salvarCfg(); atualizarEscolha(); };
$('e-marca').onchange = () => { CFG.marca = $('e-marca').value; salvarCfg(); atualizarEscolha(); };
$('e-sortear').onchange = () => { CFG.sortearCristais = $('e-sortear').checked; salvarCfg(); };
$('e-nome-cristal').onchange = () => { CFG.nomeCristal = $('e-nome-cristal').checked; salvarCfg(); };
$('e-formato').onchange = () => { CFG.formato = $('e-formato').value; salvarCfg(); };
$('e-invertidas').onchange = () => { CFG.invertidas = $('e-invertidas').checked; salvarCfg(); };
$('e-estilo-runas').onchange = () => { CFG.estiloRunas = $('e-estilo-runas').value; salvarCfg(); };
$('e-guardar-livre').onclick = async () => {
  const qtd = Math.max(1, Math.min(200, Math.round(Number($('e-qtd').value) || 1)));
  const porLinha = Math.max(1, Math.min(12, Math.round(Number($('e-porlinha').value) || qtd)));
  let nome = $('e-nome-livre').value.trim();
  if (!nome) nome = await perguntar('Qual o nome desta tiragem?', { campo: true, rotulo: 'Nome da tiragem', sim: 'Guardar' });
  if (!nome) return;
  const t = { id: 'minha-' + Date.now().toString(36), nome, qtd, porLinha };
  minhasTiragens.push(t); guardar('tarot.minhasTiragens', minhasTiragens);
  CFG.tiragem = t.id; salvarCfg();
  PREPARAR.escolha();
  falar('Guardei a tiragem ' + nome + '. Ela já está escolhida na lista.');
  $('e-tiragem').focus();
};
$('e-apagar-minha').onclick = async () => {
  const id = $('e-tiragem').value;
  const t = minhasTiragens.find((x) => x.id === id);
  if (!t || !(await perguntar('Apagar a tiragem ' + t.nome + ' da lista?', { sim: 'Apagar' }))) return;
  minhasTiragens = minhasTiragens.filter((x) => x.id !== id); guardar('tarot.minhasTiragens', minhasTiragens);
  CFG.tiragem = 'livre'; salvarCfg(); PREPARAR.escolha(); falar('Apagada.'); $('e-tiragem').focus();
};

function montarTiragem() {
  const t = todasTiragens().find((x) => x.id === $('e-tiragem').value) || TIRAGENS[1];
  if (t.livre) {
    const porLinhaTodas = Math.max(1, Math.min(12, Math.round(Number($('e-porlinha').value) || 6)));
    if ($('e-todas').checked) {
      CFG.livreTodas = true; CFG.livrePorLinha = porLinhaTodas; salvarCfg();
      return { id: 'livre', nome: $('e-nome-livre').value.trim() || 'Tiragem livre', pos: [], ilimitada: true, porLinha: porLinhaTodas,
        explica: 'Sem número fixo: tire quantas cartas quiser, até acabar o baralho.' };
    }
    CFG.livreTodas = false;
    const qtd = Math.max(1, Math.min(200, Math.round(Number($('e-qtd').value) || 1)));
    const porLinha = Math.max(1, Math.min(12, Math.round(Number($('e-porlinha').value) || qtd)));
    CFG.livreQtd = qtd; CFG.livrePorLinha = porLinha; salvarCfg();
    const nome = $('e-nome-livre').value.trim();
    return { id: 'livre', nome: nome || (qtd === 1 ? 'Uma carta' : qtd + ' cartas'), pos: emGrade(qtd, porLinha) };
  }
  if (t.europeu) {
    const k = Number($('e-menores').value) === 2 ? 2 : 1;
    return { id: t.id, nome: t.titulo, pos: gruposEuropeu(k).map((grupo, x) => ({ x, y: 0, grupo })),
      explica: k === 1 ? 'A 1 é um arcano maior e a 2 um arcano menor. Os dois saem do mesmo monte embaralhado: o app pega o primeiro maior e o primeiro menor de cima.'
        : 'A 1 é um arcano maior; a 2 e a 3 são arcanos menores. Saem do mesmo monte embaralhado: o app pega os primeiros de cima de cada tipo.' };
  }
  if (t.afrodite) return tiragemAfrodite(t, Number($('e-por-posicao').value) === 2 ? 2 : 1, $('e-pessoa1').value.trim(), $('e-pessoa2').value.trim());
  if (t.montes) {
    const n = Math.max(2, Math.min(6, Number($('e-qtd-montes').value) || 3));
    const europeu = $('e-por-monte').value === 'europeu';
    const grupos = europeu ? gruposEuropeu(Number($('e-menores').value) === 2 ? 2 : 1) : Array.from({ length: Math.max(1, Math.min(6, Number($('e-por-monte').value) || 3)) }, () => '');
    const pos = [];
    for (let m = 0; m < n; m++) grupos.forEach((grupo, x) => { const p = { x, y: m, monte: m }; if (grupo) p.grupo = grupo; pos.push(p); });
    const marca = $('e-marca').value === 'numeros' ? 'numeros' : 'cristais';
    let cristais = CRISTAIS.map((c) => c.id);
    if ($('e-sortear').checked) for (let i = cristais.length - 1; i > 0; i--) { const j = aleatorio(i + 1); [cristais[i], cristais[j]] = [cristais[j], cristais[i]]; }
    cristais = cristais.slice(0, n);
    const titulo = $('e-titulo-car').value.trim();
    const quem = marca === 'numeros' ? 'números de 1 a ' + n : $('e-sortear').checked ? 'cristais sorteados' : 'os cristais ' + cristais.map(nomeCristal).join(', ');
    return { id: t.id, nome: titulo || t.titulo, pos,
      montes: { n, marca, cristais, titulo, formato: $('e-formato').value === '11' ? '11' : '45', nomeCristal: $('e-nome-cristal').checked },
      explica: n + ' montes, marcados com ' + quem + '. ' + (europeu ? 'Em cada monte, 1 arcano maior e ' + (grupos.length - 1) + (grupos.length === 2 ? ' menor' : ' menores') : grupos.length + (grupos.length === 1 ? ' carta' : ' cartas') + ' em cada monte') + '. As cartas saem do monte 1 primeiro, depois do 2, e assim por diante.' };
  }
  return { id: t.id, nome: t.titulo || t.nome, pos: t.pos.map((p) => Object.assign({}, p)), explica: t.explica };
}
/**
 * Templo de Afrodite: forma de H. Coluna da esquerda = pessoa 1 (pensamento, coração, atração sexual, de cima para baixo);
 * coluna da direita = pessoa 2 (pensamento, coração, desejo); no meio, na altura do coração, a síntese (futuro da relação).
 * k = cartas por posição (1 ou 2, lado a lado). Ordem de tirar: pessoa 1, pessoa 2, síntese.
 */
function tiragemAfrodite(t, k, n1, n2) {
  const p1 = n1 || 'Pessoa 1', p2 = n2 || 'Pessoa 2';
  const colE = 0, colM = k + 0.2, colD = 2 * k + 0.4; // um pouco de folga entre as colunas, para o H aparecer
  const pos = [];
  const pondo = (xBase, y, papel, curto) => { for (let j = 0; j < k; j++) pos.push({ x: xBase + j, y, papel: papel + (k === 2 ? ', carta ' + (j + 1) + ' de 2' : ''), curto: j === 0 ? curto : '' }); };
  pondo(colE, 0, p1 + ', pensamento (o que pensa)', p1 + ' · Pensamento');
  pondo(colE, 1, p1 + ', coração (o que sente)', p1 + ' · Coração');
  pondo(colE, 2, p1 + ', atração sexual', p1 + ' · Atração');
  pondo(colD, 0, p2 + ', pensamento (o que pensa)', p2 + ' · Pensamento');
  pondo(colD, 1, p2 + ', coração (o que sente)', p2 + ' · Coração');
  pondo(colD, 2, p2 + ', desejo', p2 + ' · Desejo');
  pondo(colM, 1, 'Síntese (o futuro da relação)', 'Síntese');
  const nomeT = t.titulo + (n1 && n2 ? ': ' + n1 + ' e ' + n2 : '');
  return { id: t.id, nome: nomeT, pos,
    explica: (k === 1 ? '7 cartas' : '14 cartas, 2 em cada posição, lado a lado') + ', em forma de H. Coluna da esquerda, ' + p1 + ': pensamento em cima, coração no meio, atração sexual embaixo. Coluna da direita, ' + p2 + ': pensamento, coração e desejo. No meio, entre as duas, a síntese, que mostra também o futuro da relação. Ordem de tirar: primeiro a coluna de ' + p1 + ', de cima para baixo, depois a de ' + p2 + ', e a síntese por último. Funciona com qualquer baralho.' };
}
const gruposEuropeu = (k) => ['maior'].concat(Array(k).fill('menor'));
const nomeCristal = (id) => (CRISTAIS.find((c) => c.id === id) || { nome: id }).nome;

$('e-ir').onclick = () => {
  const b = acharBaralho($('e-baralho').value);
  if (!b) return;
  const t = montarTiragem();
  const erro = problemaDaTiragem(b, t);
  if (erro) { falar('Não dá: ' + erro, true); return; }
  novaLeitura(b, t, $('e-cliente').value.trim(), $('e-invertidas').checked);
  ir('embaralhar');
};

// ---------------------------------------------------------------- Leitura (tiragem em andamento)
function novaLeitura(b, tiragem, cliente, invertidas) {
  leitura = {
    id: 't' + Date.now().toString(36), data: Date.now(), cliente, baralhoId: b.id, baralhoNome: b.nome,
    tiragem: { id: tiragem.id, nome: tiragem.nome, pos: tiragem.pos, explica: tiragem.explica || '', montes: tiragem.montes, ilimitada: !!tiragem.ilimitada, porLinha: tiragem.porLinha },
    cartas: tiragem.pos.map(() => null), extras: 0, invertidas: !!invertidas, embaralhadas: 0, travado: false
  };
  guardar('tarot.leitura', leitura);
}
function salvarLeitura() {
  guardar('tarot.leitura', leitura);
  if (!leitura.cartas.some(Boolean)) return;
  const copia = JSON.parse(JSON.stringify(leitura));
  delete copia.guardadaSo;
  const i = historico.findIndex((h) => h.id === leitura.id);
  if (i >= 0) historico[i] = copia; else historico.unshift(copia);
  if (historico.length > 300) historico.length = 300;
  guardar('tarot.historico', historico);
}

// ---------------------------------------------------------------- Embaralhar
let monte = null, baralhoDoMonte = null, sensorLigado = false;

let embaralhandoClar = null; // id do baralho de clarificação que está sendo embaralhado, com a tiragem na mesa
PREPARAR.embaralhar = () => {
  if (embaralhandoClar && !acharBaralho(embaralhandoClar)) embaralhandoClar = null;
  baralhoDoMonte = acharBaralho(embaralhandoClar || leitura.baralhoId);
  monte = embaralhandoClar ? monteSemAsDaMesa(baralhoDoMonte, leitura) : monteDe(baralhoDoMonte);
  document.querySelector('#tela-embaralhar h2').textContent = embaralhandoClar ? 'Embaralhar ' + baralhoDoMonte.nome + ' (clarificação)' : 'Embaralhar';
  $('emb-mesa').textContent = embaralhandoClar ? 'Voltar para a mesa e tirar a clarificação' : 'Ir para a mesa e tirar as cartas';
  leitura.embaralhadas = 0; leitura.travado = false;
  $('emb-contador').textContent = '0';
  mostrarEstadoEmbaralhar();
  const temSensor = A.temAcelerometro();
  $('emb-instrucao').textContent = temSensor
    ? instrucaoEmbaralhar(monte.ordem.length + ' cartas de ' + baralhoDoMonte.nome)
    : 'Este celular não tem o sensor de movimento. Toque em Embaralhar sem mexer quantas vezes quiser e depois em Travar o monte.';
  if (window.animacaoMonte) window.animacaoMonte('entrar');
  if (CFG.som && somGravado()) carregarSonsCartas();
  ligarSensor('embaralhar');
};
function mostrarEstadoEmbaralhar() {
  $('emb-mexendo').hidden = leitura.travado;
  $('emb-parado').hidden = !leitura.travado;
}
function ligarSensor(modo) {
  modo = modo || 'embaralhar';
  if (sensorLigado === modo) return;
  sensorLigado = modo;
  if (A.sacudirConfig) A.sacudirConfig(JSON.stringify(configGestos(modo)));
  else if (A.sacudirModo) A.sacudirModo(Number(CFG.sensib) || 2, modo);
  else if (modo === 'embaralhar') A.sacudirLigar(Number(CFG.sensib) || 2);
}
function pararSensor() {
  if (!sensorLigado) return;
  sensorLigado = false;
  A.sacudirDesligar();
}
/** forca: o pico do balanço; intervalo: milissegundos desde a última ida ou volta (menor é mais rápido). */
function embaralharUmaVez(forca, intervalo) {
  if (!monte || leitura.travado) return;
  intervalo = Number(intervalo) || 400;
  // rápido e forte mistura mais cartas de uma vez
  const vezes = Math.max(1, Math.min(4, Math.round((forca >= 14 ? 3 : forca >= 8 ? 2 : 1) + (intervalo < 220 ? 1 : 0))));
  for (let i = 0; i < vezes; i++) riffle(monte, leitura.invertidas && moeda());
  if (moeda()) overhand(monte);
  leitura.embaralhadas++;
  $('emb-contador').textContent = String(leitura.embaralhadas);
  if (window.animacaoMonte) window.animacaoMonte('mexer', forca, intervalo);
  somEmbaralhar(forca, intervalo);
  if (CFG.vibrar) vibrarEmbaralhar(forca, intervalo);
}
let sacudindoDesde = 0, ultimaSacudida = 0, idasSacudindo = 0, ultimoGestoMesa = 0;
window.sacudida = (forca, intervalo) => {
  if (telaAtual === 'oraculos') { if (window.orSacudida) window.orSacudida(forca); return; }
  if (telaAtual === 'iching') { if (window.icSacudida) window.icSacudida(forca); return; }
  if (telaAtual === 'embaralhar') { embaralharUmaVez(Number(forca) || 5, intervalo); return; }
  // na mesa: balançar sem parar por 4 segundos pergunta se recomeça a tiragem
  if (telaAtual !== 'mesa' || mesaSoLeitura || dialogoAberto || CFG.gestos === false) { sacudindoDesde = 0; return; }
  // só balanço de verdade: forte, sem pausa de mais de 600 ms, umas 2 idas ou voltas por segundo, e não logo depois de um gesto
  const agora = performance.now();
  if (agora - ultimoGestoMesa < 1500 || (Number(forca) || 0) < 6 || digitando()) return;
  if (!sacudindoDesde || agora - ultimaSacudida > 600) { sacudindoDesde = agora; idasSacudindo = 0; }
  ultimaSacudida = agora; idasSacudindo++;
  if (agora - sacudindoDesde >= 4000 && idasSacudindo >= 8) { sacudindoDesde = 0; perguntarRecomecar(); }
};
/** O gesto de trocar de baralho (1.26): o gesto de tirar passa para o próximo baralho da mesa (principal e os de clarificação). */
window.trocouBaralho = () => {
  if (telaAtual !== 'mesa' || CFG.gestos === false || mesaSoLeitura || dialogoAberto) return;
  if (String(CFG.gestoTrocar).startsWith('batidas')) {
    const quando = performance.now();
    setTimeout(() => { if (Math.abs(ultimoToqueNaTela - quando) >= 900) trocarBaralhoDoGesto(); }, 260);
    return;
  }
  trocarBaralhoDoGesto();
};
function trocarBaralhoDoGesto() {
  if (digitando()) return;
  const l = leituraNaMesa, cl = clarDe(l);
  ultimoGestoMesa = performance.now();
  if (!cl.baralhos.length) { falar('Só tem o baralho principal na mesa. Para trocar, adicione um baralho em Clarificação.', true); return; }
  const ordem = ['principal'].concat(cl.baralhos);
  const atual = deckDoGesto() || cl.gesto;
  cl.gesto = ordem[(Math.max(0, ordem.indexOf(atual)) + 1) % ordem.length];
  salvarLeitura();
  if (CFG.vibrar) vibrarFx('virou', 20);
  atualizarClar();
  const nome = cl.gesto === 'principal' ? 'baralho principal, ' + l.baralhoNome : acharBaralho(cl.gesto).nome;
  const resta = cl.gesto === 'principal' ? (monte ? monte.ordem.length : 0) : monteSemAsDaMesa(acharBaralho(cl.gesto), l).ordem.length;
  const aviso = cl.gesto === 'principal' && !faltaNaTiragem(l) ? ' A tiragem já está completa.' : !resta ? ' Não sobrou carta nele.' : ' ' + resta + (resta === 1 ? ' carta' : ' cartas') + ' no monte.';
  falar('O gesto tira do ' + nome + '.' + aviso, true);
  if (window.aoTrocarBaralho) window.aoTrocarBaralho();
}
let perguntandoRecomecar = false;
async function perguntarRecomecar() {
  if (telaAtual !== 'mesa' || mesaSoLeitura || dialogoAberto || perguntandoRecomecar) return;
  perguntandoRecomecar = true;
  if (CFG.vibrar) vibrarFx('travar', 60);
  const ok = await perguntar('Recomeçar a tiragem? As cartas da mesa voltam para os montes e você embaralha de novo.', { sim: 'Recomeçar', nao: 'Continuar' });
  perguntandoRecomecar = false;
  if (ok && telaAtual === 'mesa') $('m-nova').click();
}
/** Ritmo de vibração: um tiquezinho por carta que cai, mais juntos quanto mais rápido. */
function vibrarEmbaralhar(forca, intervalo) {
  const ticks = Math.max(2, Math.min(6, Math.round(2 + forca / 4)));
  const espaco = Math.max(18, Math.min(60, Math.round((intervalo || 400) * 0.6 / ticks)));
  if (A.vibrarEfeito && A.vibrarEfeito('tique', ticks, espaco)) return;
  if (!A.vibrarRitmo) { A.vibrar(Math.round(12 + Math.min(30, forca))); return; }
  const r = [0];
  for (let i = 0; i < ticks; i++) r.push(8, espaco);
  A.vibrarRitmo(r.slice(0, -1).join(','));
}
/** Efeito pronto do motor de vibração (toque seco, como carta); sem ele, a vibração comum de ms milissegundos. */
function vibrarFx(nome, ms) { if (!(A.vibrarEfeito && A.vibrarEfeito(nome, 0, 0))) A.vibrar(ms); }
function vibrarCorte() { if (!CFG.vibrar) return; if (A.vibrarEfeito && A.vibrarEfeito('corte', 0, 0)) return; if (A.vibrarRitmo) A.vibrarRitmo('0,45,110,45'); else { A.vibrar(40); setTimeout(() => A.vibrar(40), 150); } }
window.parouDeMexer = () => {
  if (telaAtual !== 'embaralhar' || !leitura || leitura.travado) return;
  if (window.animacaoMonte) window.animacaoMonte('parar');
  if (leitura.embaralhadas) somAjeitar();
  if (leitura.embaralhadas) falar('Parou. ' + leitura.embaralhadas + (leitura.embaralhadas === 1 ? ' vez.' : ' vezes.'));
};
// Toques na tela (o toque duplo do leitor de tela) também balançam o celular: batidinhas logo depois de um toque não cortam.
let ultimoToqueNaTela = 0;
['pointerdown', 'click', 'touchstart'].forEach((ev) => document.addEventListener(ev, () => { ultimoToqueNaTela = performance.now(); }, true));
/** Duas batidinhas nas costas do celular, parado, cortam o monte (enquanto o sensor está ligado, isto é, antes de travar). */
window.batidinhas = () => {
  const quando = performance.now();
  setTimeout(() => {
    if (telaAtual !== 'embaralhar' || CFG.gestos === false || !monte || dialogoAberto) return;
    if (Math.abs(ultimoToqueNaTela - quando) < 900) return;
    cortarMonte();
  }, 260);
};
/** Na mesa: virar o celular de tela para baixo e voltar tira a próxima carta, como quem vira a carta do monte. */
window.virouParaBaixo = () => {
  if (telaAtual !== 'mesa' || CFG.gestos === false || mesaSoLeitura || dialogoAberto) return;
  if (CFG.vibrar) vibrarFx('virou', 15);
};
window.virouCarta = () => {
  if (telaAtual !== 'mesa' || CFG.gestos === false || mesaSoLeitura || dialogoAberto) return;
  // batidinhas perto de um toque na tela (toque duplo do leitor de tela) não contam
  if (String(CFG.gestoTirar).startsWith('batidas')) {
    const quando = performance.now();
    setTimeout(() => { if (Math.abs(ultimoToqueNaTela - quando) >= 900) tirarPeloGesto(); }, 260);
    return;
  }
  tirarPeloGesto();
};
function tirarPeloGesto() {
  if (telaAtual !== 'mesa' || dialogoAberto || mesaSoLeitura || CFG.gestoTirar === 'nenhum' || digitando()) return;
  ultimoGestoMesa = performance.now();
  if (deckDoGesto()) { if (CFG.vibrar) vibrarFx('carta', 55); tirarDoGesto(); }
  else if (leituraNaMesa.tiragem.ilimitada) falar('Acabaram as cartas do baralho.');
  else falar('A tiragem já está completa. Para tirar mais pelo gesto, adicione e embaralhe um baralho de clarificação. Ou use Tirar mais uma carta.');
};
$('emb-uma').onclick = () => embaralharUmaVez(6 + aleatorio(8));
$('emb-parar').onclick = () => {
  leitura.travado = true;
  pararSensor();
  salvarMonte(baralhoDoMonte, monte);
  guardar('tarot.leitura', leitura);
  somBater();
  if (CFG.vibrar) vibrarFx('travar', 60);
  if (window.animacaoMonte) window.animacaoMonte('travar');
  mostrarEstadoEmbaralhar();
  const n = leitura.embaralhadas;
  falar('Monte travado. ' + (n === 0 ? 'Ainda não foi embaralhado.' : 'Embaralhado ' + n + (n === 1 ? ' vez.' : ' vezes.')), true);
  setTimeout(() => $('emb-mesa').focus(), 120);
};
$('emb-de-novo').onclick = () => {
  leitura.travado = false;
  if (window.animacaoMonte) window.animacaoMonte('destravar');
  mostrarEstadoEmbaralhar();
  ligarSensor('embaralhar');
  falar('Destravado. Pode mexer o celular de novo.');
  setTimeout(() => $('emb-parar').focus(), 120);
};
function cortarMonte() {
  const p = cortar(monte);
  salvarMonte(baralhoDoMonte, monte);
  somCortar();
  vibrarCorte();
  if (window.animacaoMonte) window.animacaoMonte('cortar');
  falar('Monte cortado: ' + p + ' cartas de cima foram para baixo.', true);
}
$('emb-cortar').onclick = cortarMonte;
$('emb-cortar-mexendo').onclick = cortarMonte;
$('emb-mesa').onclick = () => {
  const bid = embaralhandoClar;
  embaralhandoClar = null;
  if (bid && leitura.clar) {
    // o baralho embaralhado por último é o que o gesto de tirar usa
    if (leitura.clar.embaralhados.indexOf(bid) < 0) leitura.clar.embaralhados.push(bid);
    if (!faltaNaTiragem(leitura) || leitura.tiragem.ilimitada) leitura.clar.gesto = bid;
    salvarLeitura();
  }
  abrirMesa(leitura, false);
  if (bid) setTimeout(() => {
    const bot = document.querySelector('#m-seg-lista [data-tirar="' + bid + '"]');
    if (bot) bot.focus();
    const nome = (acharBaralho(bid) || {}).nome;
    falar('De volta à mesa. ' + nome + ' está pronto para a clarificação' + (CFG.gestos !== false && A.temAcelerometro() && CFG.gestoTirar !== 'nenhum' && leitura.cartas.indexOf(null) < 0 ? ', também pelo gesto de tirar.' : '.'));
  }, 200);
};

// ---------------------------------------------------------------- Mesa
let leituraNaMesa = null, mesaSoLeitura = false;

function abrirMesa(l, soLeitura) {
  leituraNaMesa = l; mesaSoLeitura = soLeitura;
  if (soLeitura) { ir('mesa'); return; }
  baralhoDoMonte = acharBaralho(l.baralhoId);
  monte = baralhoDoMonte ? monteSemAsDaMesa(baralhoDoMonte, l) : null;
  // da mesa, voltar leva ao início
  pilha.length = 0; pilha.push('inicio');
  ir('mesa', true);
}
/** O monte de agora, sem as cartas que já estão nesta mesa. */
function monteSemAsDaMesa(b, l) {
  const m = monteDe(b);
  const naMesa = new Set(l.cartas.filter((c) => c && (c.b || l.baralhoId) === b.id).map((c) => c.id));
  m.ordem = m.ordem.filter((id) => !naMesa.has(id));
  return m;
}

function nomeCartaNaMesa(c) { return c ? c.nome + (c.inv ? ', invertida' : '') : 'vazia'; }
/** "Monte 2, Ametista, arcano maior" — o que a posição é, além do número. */
function papelDaPosicao(l, i) {
  const p = l.tiragem.pos[i], M = l.tiragem.montes, partes = [];
  if (!p) return '';
  if (M && p.monte != null) {
    partes.push('monte ' + (p.monte + 1) + (M.marca === 'cristais' ? ', ' + nomeCristal(M.cristais[p.monte]) : ''));
    if (!p.grupo) partes.push('carta ' + (l.tiragem.pos.filter((q, k) => k <= i && q.monte === p.monte).length));
  }
  if (p.papel) partes.push(p.papel);
  if (p.grupo === 'maior') partes.push('arcano maior');
  if (p.grupo === 'menor') partes.push('arcano menor');
  return partes.join(', ');
}
/** Dois espaços na mesa (1.27): a tiragem e a clarificação, cada um com a sua contagem. */
const ehClar = (l, i) => !!(l.tiragem.pos[i] && l.tiragem.pos[i].segundo);
function numeroNaMesa(l, i) {
  const c = ehClar(l, i);
  let n = 0;
  for (let k = 0; k <= i; k++) if (ehClar(l, k) === c) n++;
  return n;
}
/** O nome do espaço de clarificação (o que as cartas respondem) e o baralho de uma carta dele. */
/** Tira o "Clarificação" que o campo antigo deixava colado no que a pessoa escrevia. */
const limparPapel = (t) => { const s = String(t || '').trim(), m = /^(.+?)\s*Clarificação$/.exec(s); return m ? m[1].trim() : s; };
const papelClar = (l, p) => (p && p.curto) || limparPapel(l.clar && l.clar.papel) || 'Clarificação';
function baralhoDaPosClar(l, i) {
  const p = l.tiragem.pos[i] || {}, c = l.cartas[i];
  if (p.nomeBaralho) return p.nomeBaralho;
  const b = c && c.b && acharBaralho(c.b);
  if (b) return b.nome;
  const m = /\((.*)\)$/.exec(p.papel || '');
  return m ? m[1] : '';
}
/** "Posição 3", "Extra, posição 6" ou "Clarificação 1, Petit Lenormand". */
function prefixoPosicao(l, i) {
  const p = l.tiragem.pos[i] || {}, n = numeroNaMesa(l, i);
  if (p.segundo) return papelClar(l, p) + ' ' + n + ', ' + baralhoDaPosClar(l, i);
  return (p.extra ? 'Extra, posição ' : 'Posição ') + n;
}
/** A descrição que a pessoa escreveu para a carta (só baralhos próprios), se a leitura dela estiver ligada. */
function descricaoDaCarta(l, c) {
  if (!c || CFG.descricaoCartas === false) return '';
  if (window.labTemVoz && window.labTemVoz(l, c)) return ''; // a voz gravada pela pessoa toma o lugar do texto
  const b = acharBaralho(c.b || l.baralhoId), k = b && acharCarta(b, c.id);
  return k && k.descricao ? k.descricao.replace(/[.\s]+$/, '') : '';
}
function textoPosicao(l, i) {
  const p = l.tiragem.pos[i];
  const papel = p && p.segundo ? '' : papelDaPosicao(l, i);
  let t = prefixoPosicao(l, i) + (papel ? ', ' + papel : '') + ': ' + nomeCartaNaMesa(l.cartas[i]);
  if (p && p.sobre != null) t += ' (deitada, cruzando a ' + (p.sobre + 1) + ')';
  const c = l.cartas[i], sig = c ? significadoDaCarta(c.b || l.baralhoId, c.id, !!c.inv, CFG.estiloRunas) : '';
  if (sig) t += '. ' + sig;
  const desc = descricaoDaCarta(l, c);
  if (desc) t += '. ' + desc;
  return t;
}

PREPARAR.mesa = () => {
  const l = leituraNaMesa;
  $('mesa-titulo').textContent = l.tiragem.nome + (l.cliente ? ', ' + l.cliente : '');
  $('mesa-tirar').hidden = mesaSoLeitura;
  $('m-nova').hidden = mesaSoLeitura;
  $('m-apagar').hidden = !mesaSoLeitura;
  $('m-cliente').value = l.cliente || '';
  $('m-legenda').checked = !!CFG.legenda;
  $('mesa-gesto').textContent = A.temAcelerometro() && !mesaSoLeitura ? instrucaoTirar() : '';
  $('mesa-gesto').hidden = !$('mesa-gesto').textContent;
  $('m-previa').hidden = true; $('m-car-previa').hidden = true; $('m-car-previa').innerHTML = '';
  if (!mesaSoLeitura && !baralhoDoMonte) {
    $('mesa-tirar').hidden = true;
    falar('O baralho desta tiragem não existe mais.', true);
  }
  sacudindoDesde = 0;
  // tiragem nova (ou outra guardada): começa na aba Cartas
  const chaveAba = l.id + (mesaSoLeitura ? ':g' : '');
  const leituraNova = chaveAba !== abaDaLeitura;
  if (leituraNova) { abaDaLeitura = chaveAba; novasConsulente = 0; mostrarAba('cartas'); }
  prepararClar();
  if (window.aoAbrirMesa) window.aoAbrirMesa(leituraNova);
  atualizarMesa();
  // na mesa o sensor fica ligado: o gesto tira cartas (do principal ou da clarificação) e balançar 4 segundos pergunta se recomeça
  if (!mesaSoLeitura && baralhoDoMonte && CFG.gestos !== false && A.temAcelerometro()) ligarSensor('mesa');
};
function atualizarMesa() {
  const l = leituraNaMesa;
  const feitas = l.cartas.filter(Boolean).length, total = l.cartas.length;
  const quando = new Date(l.data);
  let r = 'Baralho ' + l.baralhoNome + '. ' + (l.tiragem.ilimitada ? feitas + (feitas === 1 ? ' carta' : ' cartas') : feitas + ' de ' + total + ' cartas') + ' na mesa. ' + quando.toLocaleDateString('pt-BR') + ', ' + quando.toLocaleTimeString('pt-BR', { hour: '2-digit', minute: '2-digit' }) + '.';
  if (!mesaSoLeitura && monte) r += ' No monte: ' + monte.ordem.length + '.';
  if (l.tiragem.explica) r += ' ' + l.tiragem.explica;
  $('mesa-resumo').textContent = r;
  const ol = $('mesa-lista');
  ol.innerHTML = '';
  l.cartas.forEach((c, i) => {
    if (ehClar(l, i)) return;
    const li = document.createElement('li');
    li.textContent = textoPosicao(l, i);
    if (!c) li.className = 'vazia';
    ol.appendChild(li);
  });
  // espaço 2: as cartas de clarificação numa lista própria, com título
  const lc = $('mesa-lista-clar'), temClar = l.cartas.some((c, i) => ehClar(l, i));
  lc.innerHTML = '';
  l.cartas.forEach((c, i) => { if (!ehClar(l, i)) return; const li = document.createElement('li'); li.textContent = textoPosicao(l, i); lc.appendChild(li); });
  lc.hidden = $('mesa-clar-titulo').hidden = !temClar;
  if (temClar) $('mesa-clar-titulo').textContent = 'Espaço 2: ' + papelClar(l, l.tiragem.pos.find((p) => p.segundo));
  $('mesa-cartas-titulo').textContent = temClar ? 'Espaço 1: ' + l.tiragem.nome : 'Cartas na mesa';
  atualizarAbaConsulente();
  if (!mesaSoLeitura) {
    const falta = faltaNaTiragem(l);
    $('m-proxima').disabled = !falta || !monte || !monte.ordem.length;
    $('m-pelo-numero').disabled = $('m-proxima').disabled;
    $('m-todas').disabled = $('m-proxima').disabled;
    $('m-extra').disabled = falta || !monte || !monte.ordem.length;
    $('m-todas').hidden = !!l.tiragem.ilimitada;
    $('m-extra').hidden = !!l.tiragem.ilimitada;
    atualizarClar();
    $('m-desfazer').disabled = !l.cartas.some(Boolean);
    const el = monte ? elegiveis().length : 0, g = grupoDaVez();
    $('m-numero').max = Math.max(1, el);
    $('m-numero-rotulo').textContent = 'Tirar pelo número (quem consulta escolhe um número de 1 a ' + el + (g ? ', entre os arcanos ' + (g === 'maior' ? 'maiores' : 'menores') : '') + ')';
  }
  $('m-carrossel').hidden = !l.tiragem.montes;
  if (l.tiragem.montes) {
    $('m-car-explica').textContent = 'Capa com os ' + l.tiragem.montes.n + ' montes virados e depois uma imagem para cada monte, com as cartas abertas, no formato ' + (l.tiragem.montes.formato === '11' ? 'quadrado' : '4 por 5') + '.';
    const completo = l.cartas.indexOf(null) < 0;
    $('m-car-mandar').disabled = !completo; $('m-car-guardar').disabled = !completo; $('m-car-ver').disabled = !completo;
  }
  $('m-mandar').disabled = !l.cartas.some(Boolean);
  $('m-guardar').disabled = $('m-mandar').disabled;
  $('m-ver').disabled = $('m-mandar').disabled;
  if (window.aoAtualizarMesa) window.aoAtualizarMesa(l);
}

/** Ainda cabe carta do baralho principal: posição vazia ou, na tiragem livre sem número fixo, sempre (até o monte acabar). */
const faltaNaTiragem = (l) => l.tiragem.ilimitada || l.cartas.indexOf(null) >= 0;
/** Na tiragem sem número fixo, abre a próxima posição na grade (as linhas de clarificação descem se for preciso). */
function garantirVaga(l) {
  if (!l.tiragem.ilimitada || l.cartas.indexOf(null) >= 0) return;
  const ps = l.tiragem.pos, porLinha = l.tiragem.porLinha || 6;
  const n = ps.filter((p) => !p.extra).length;
  const x = n % porLinha, y = Math.floor(n / porLinha);
  const clar = ps.filter((p) => p.segundo);
  if (clar.length) {
    const menor = Math.min(...clar.map((p) => p.y));
    if (menor <= y) clar.forEach((p) => { p.y += y - menor + 1; });
  }
  ps.push({ x, y });
  l.cartas.push(null);
}
/** O tipo de carta que a próxima posição pede ('maior', 'menor' ou ''). */
function grupoDaVez() {
  const l = leituraNaMesa, pos = l.cartas.indexOf(null);
  return pos >= 0 && l.tiragem.pos[pos] ? l.tiragem.pos[pos].grupo || '' : '';
}
/** Índices, no monte, das cartas que podem sair agora. */
function elegiveis() {
  if (!monte) return [];
  const g = grupoDaVez();
  const r = [];
  monte.ordem.forEach((id, i) => { if (!g || grupoDaCarta(baralhoDoMonte, acharCarta(baralhoDoMonte, id)) === g) r.push(i); });
  return r;
}
/** Tira a k-ésima carta (de cima) entre as que podem sair agora. */
function tirar(k) {
  const l = leituraNaMesa, b = baralhoDoMonte;
  if (!monte || !monte.ordem.length) return null;
  const el = elegiveis();
  if (k < 0 || k >= el.length) return null;
  garantirVaga(l);
  const pos = l.cartas.indexOf(null);
  if (pos < 0) return null;
  const id = monte.ordem.splice(el[k], 1)[0];
  const carta = acharCarta(b, id);
  const inv = l.invertidas && monte.inv.has(id) && !naoInverteCarta(b.id, id);
  l.cartas[pos] = { id, nome: carta ? carta.nome : '?', inv };
  l.ordemTirada = (l.ordemTirada || []).concat([pos]);
  salvarMonteSemMesa();
  salvarLeitura();
  return pos;
}
/** O monte guardado tem todas as cartas: as da mesa vão por cima, na ordem em que saíram (voltam assim na próxima). */
function salvarMonteSemMesa() {
  const l = leituraNaMesa;
  const naMesa = l.cartas.filter((c) => c && !c.b).map((c) => c.id);
  salvarMonte(baralhoDoMonte, { ordem: naMesa.concat(monte.ordem), inv: monte.inv });
}

$('m-proxima').onclick = () => {
  const pos = tirar(0);
  if (pos == null) return;
  somTirar();
  atualizarMesa();
  falar(textoPosicao(leituraNaMesa, pos) + '.' + fimDaTiragem());
  if (window.labVozCarta) window.labVozCarta(leituraNaMesa, pos);
};
$('m-pelo-numero').onclick = () => {
  const n = Math.round(Number($('m-numero').value));
  const el = elegiveis().length;
  if (!monte || !(n >= 1 && n <= el)) { falar('Escolha um número de 1 a ' + el + '.', true); $('m-numero').focus(); return; }
  const pos = tirar(n - 1);
  if (pos == null) return;
  somTirar();
  $('m-numero').value = '';
  atualizarMesa();
  falar('Carta número ' + n + '. ' + textoPosicao(leituraNaMesa, pos) + '.' + fimDaTiragem());
  if (window.labVozCarta) window.labVozCarta(leituraNaMesa, pos);
};
$('m-numero').addEventListener('keydown', (e) => { if (e.key === 'Enter') $('m-pelo-numero').click(); });
$('m-todas').onclick = () => {
  const saiu = [];
  let pos;
  while ((pos = tirar(0)) != null) saiu.push(pos);
  if (!saiu.length) return;
  somTirar();
  atualizarMesa();
  falar(saiu.map((p) => textoPosicao(leituraNaMesa, p)).join('. ') + '.' + fimDaTiragem());
};
$('m-extra').onclick = () => {
  const l = leituraNaMesa;
  // a extra vai numa linha nova embaixo de tudo
  const maxY = Math.max(...l.tiragem.pos.map((p) => p.y));
  const extrasAntes = l.extras || 0;
  const ultima = l.tiragem.pos.filter((p) => p.extra && !p.segundo).pop();
  const linhaExtra = ultima ? ultima.y : Math.ceil(maxY + 1);
  const x = ultima ? ultima.x + 1 : 0;
  l.tiragem.pos.push({ x, y: linhaExtra, extra: true });
  l.cartas.push(null);
  l.extras = extrasAntes + 1;
  const pos = tirar(0);
  somTirar();
  atualizarMesa();
  falar(textoPosicao(l, pos) + '.');
  if (window.labVozCarta) window.labVozCarta(l, pos);
};
$('m-desfazer').onclick = () => {
  const l = leituraNaMesa;
  const ordem = l.ordemTirada && l.ordemTirada.length ? l.ordemTirada : l.cartas.map((c, i) => (c ? i : -1)).filter((i) => i >= 0);
  const pos = ordem[ordem.length - 1];
  if (pos == null || !l.cartas[pos]) return;
  const c = l.cartas[pos];
  if (c.b) {
    // carta de clarificação: volta para cima do monte do baralho dela
    const b2 = acharBaralho(c.b);
    if (b2) { const m2 = monteDe(b2); m2.ordem = [c.id].concat(m2.ordem.filter((x) => x !== c.id)); salvarMonte(b2, m2); }
  } else monte.ordem.unshift(c.id);
  l.cartas[pos] = null;
  l.ordemTirada = ordem.slice(0, -1);
  // a extra, a de clarificação e a da tiragem sem número fixo somem da mesa junto com a posição
  const p = l.tiragem.pos[pos];
  if (p && (p.extra || l.tiragem.ilimitada)) {
    l.cartas.splice(pos, 1); l.tiragem.pos.splice(pos, 1);
    if (p.extra) l.extras = Math.max(0, (l.extras || 0) - 1);
    l.ordemTirada = l.ordemTirada.map((i) => (i > pos ? i - 1 : i));
  }
  salvarMonteSemMesa();
  salvarLeitura();
  const vazia = !l.cartas.some(Boolean);
  if (vazia) { historico = historico.filter((h) => h.id !== l.id); guardar('tarot.historico', historico); }
  atualizarMesa();
  falar(c.nome + ' voltou para cima do monte.' + (vazia ? ' Não há mais cartas na mesa.' : ''));
  // sem nenhuma carta na mesa, de nenhum baralho: pergunta se recomeça a tiragem
  if (vazia) setTimeout(perguntarRecomecar, 900);
};
// ---------------------------------------------------------------- Clarificação: outros baralhos na mesa (1.24; vários e sem limite desde a 1.25)
/** l.clar = { papel, baralhos: [ids], embaralhados: [ids], gesto: 'principal' ou id }. A 1.24 guardava um só em l.segundo. */
function clarDe(l) {
  if (!l.clar) {
    const ids = [];
    if (l.segundo && l.segundo.baralhoId) ids.push(l.segundo.baralhoId);
    l.cartas.forEach((c) => { if (c && c.b && ids.indexOf(c.b) < 0) ids.push(c.b); });
    const papel = l.segundo && l.segundo.papel && l.segundo.papel !== 'Conselho' ? l.segundo.papel : 'Clarificação';
    l.clar = { papel, baralhos: ids, embaralhados: [], gesto: 'principal' };
    delete l.segundo;
  }
  if (!Array.isArray(l.clar.embaralhados)) l.clar.embaralhados = [];
  return l.clar;
}
function prepararClar() {
  const l = leituraNaMesa, cl = clarDe(l);
  $('m-seg-papel').value = limparPapel(cl.papel);
  atualizarClar();
}
/** A lista de baralhos de clarificação, com Embaralhar e Tirar de cada um, e o que dá para adicionar. */
function atualizarClar() {
  const l = leituraNaMesa;
  if (!l || mesaSoLeitura) return;
  const cl = clarDe(l);
  cl.baralhos = cl.baralhos.filter((id) => acharBaralho(id));
  const ul = $('m-seg-lista');
  const foco = document.activeElement && ul.contains(document.activeElement) ? document.activeElement.id : '';
  ul.innerHTML = '';
  cl.baralhos.forEach((id) => {
    const b = acharBaralho(id), resta = monteSemAsDaMesa(b, l).ordem.length;
    const naMesa = l.cartas.filter((c) => c && c.b === id).length;
    const li = document.createElement('li');
    const t = document.createElement('p');
    t.textContent = b.nome + ': ' + naMesa + (naMesa === 1 ? ' carta' : ' cartas') + ' na mesa, ' + resta + ' no monte' + (cl.embaralhados.indexOf(id) >= 0 ? ', embaralhado.' : '.');
    const be = document.createElement('button'); be.id = 'm-seg-emb-' + id; be.textContent = 'Embaralhar ' + b.nome;
    be.onclick = () => embaralharClar(id);
    const bt = document.createElement('button'); bt.id = 'm-seg-tirar-' + id; bt.dataset.tirar = id; bt.textContent = 'Tirar uma carta de ' + b.nome;
    bt.disabled = !resta;
    bt.onclick = () => tirarClar(id);
    const br = document.createElement('button'); br.id = 'm-seg-tirar-' + id + '-x'; br.textContent = 'Tirar ' + b.nome + ' da clarificação';
    br.hidden = naMesa > 0;
    br.onclick = () => { cl.baralhos = cl.baralhos.filter((x) => x !== id); if (cl.gesto === id) cl.gesto = 'principal'; salvarLeitura(); atualizarClar(); falar(b.nome + ' saiu da clarificação.'); $('m-seg-baralho').focus(); };
    li.append(t, be, bt, br);
    ul.appendChild(li);
  });
  ul.hidden = !cl.baralhos.length;
  // o gesto de tirar: do principal ou de um baralho de clarificação
  const sg = $('m-seg-gesto');
  sg.innerHTML = '';
  const op = (v, t) => { const o = document.createElement('option'); o.value = v; o.textContent = t; sg.appendChild(o); };
  op('principal', 'Baralho principal, ' + l.baralhoNome);
  cl.baralhos.forEach((id) => op(id, 'Clarificação, ' + acharBaralho(id).nome));
  if (cl.gesto !== 'principal' && cl.baralhos.indexOf(cl.gesto) < 0) cl.gesto = 'principal';
  sg.value = cl.gesto;
  sg.hidden = $('m-seg-gesto-rotulo').hidden = !cl.baralhos.length;
  // os que dá para adicionar
  const sel = $('m-seg-baralho'), antes = sel.value;
  const outros = BARALHOS.filter((b) => b.id !== l.baralhoId && cl.baralhos.indexOf(b.id) < 0 && b.cartas && cartasDoMonte(b).length);
  sel.innerHTML = '';
  for (const b of outros) { const o = document.createElement('option'); o.value = b.id; o.textContent = b.nome; sel.appendChild(o); }
  if (outros.some((b) => b.id === antes)) sel.value = antes;
  else if (outros.some((b) => b.id === CFG.segundoBaralho)) sel.value = CFG.segundoBaralho;
  sel.hidden = $('m-seg-baralho-rotulo').hidden = $('m-seg-adicionar').hidden = !outros.length;
  $('m-segundo').hidden = !outros.length && !cl.baralhos.length;
  if (foco && $(foco)) $(foco).focus();
}
$('m-seg-papel').onchange = () => { clarDe(leituraNaMesa).papel = $('m-seg-papel').value.trim() || 'Clarificação'; salvarLeitura(); };
$('m-seg-gesto').onchange = () => {
  const cl = clarDe(leituraNaMesa);
  cl.gesto = $('m-seg-gesto').value; salvarLeitura();
  falar(cl.gesto === 'principal' ? 'O gesto tira do baralho principal.' : 'Com a tiragem completa, o gesto tira de ' + acharBaralho(cl.gesto).nome + '.');
};
$('m-seg-adicionar').onclick = () => {
  const l = leituraNaMesa, b = acharBaralho($('m-seg-baralho').value);
  if (!b) return;
  const cl = clarDe(l);
  if (cl.baralhos.indexOf(b.id) < 0) cl.baralhos.push(b.id);
  CFG.segundoBaralho = b.id; salvarCfg();
  salvarLeitura();
  atualizarClar();
  falar(b.nome + ' entrou na clarificação. Embaralhe antes de tirar, ou tire do jeito que está.');
  const be = $('m-seg-emb-' + b.id); if (be) be.focus();
};
function embaralharClar(id) {
  const b = acharBaralho(id);
  if (!b) return;
  salvarLeitura();
  embaralhandoClar = id;
  leitura = leituraNaMesa;
  ir('embaralhar');
  falar('Clarificação: ' + b.nome + '. Embaralhe, trave o monte e volte para a mesa.', true);
}
/** Tira a carta de cima do baralho de clarificação id, numa linha só dele, embaixo da tiragem. */
function tirarClar(id) {
  const l = leituraNaMesa, b2 = acharBaralho(id), cl = clarDe(l);
  if (!b2) return null;
  const m2 = monteSemAsDaMesa(b2, l);
  if (!m2.ordem.length) { falar('Não sobrou carta em ' + b2.nome + '.', true); return null; }
  const cid = m2.ordem.shift(), carta = acharCarta(b2, cid);
  const inv = l.invertidas && m2.inv.has(cid) && !naoInverteCarta(b2.id, cid);
  salvarMonte(b2, m2);
  const ps = l.tiragem.pos;
  const doMesmo = [];
  l.cartas.forEach((c, i) => { if (c && c.b === id && ps[i]) doMesmo.push(ps[i]); });
  let x, y;
  if (doMesmo.length) { const u = doMesmo[doMesmo.length - 1]; x = u.x + 1; y = u.y; }
  else {
    const xs = ps.filter((p) => !p.segundo).map((p) => p.x);
    x = xs.length ? Math.min(...xs) : 0;
    y = ps.length ? Math.ceil(Math.max(...ps.map((p) => p.y)) + 1) : 0;
  }
  const papel = $('m-seg-papel').value.trim() || limparPapel(cl.papel) || 'Clarificação';
  cl.papel = papel;
  ps.push({ x, y, extra: true, segundo: true, papel: papel + ' (' + b2.nome + ')', curto: papel, nomeBaralho: b2.nome });
  l.cartas.push({ id: cid, nome: carta ? carta.nome : '?', inv, b: id });
  l.extras = (l.extras || 0) + 1;
  l.ordemTirada = (l.ordemTirada || []).concat([l.cartas.length - 1]);
  salvarLeitura();
  somTirar();
  atualizarMesa();
  falar(textoPosicao(l, l.cartas.length - 1) + '.');
  if (window.labVozCarta) window.labVozCarta(l, l.cartas.length - 1);
  return l.cartas.length - 1;
}
/** De onde o gesto de tirar (e o botão do celular remoto) tira agora: 'principal', o id de um baralho de clarificação, ou ''. */
function deckDoGesto() {
  const l = leituraNaMesa;
  if (!l || mesaSoLeitura) return '';
  const cl = clarDe(l);
  const clarOk = (id) => cl.baralhos.indexOf(id) >= 0 && acharBaralho(id) && monteSemAsDaMesa(acharBaralho(id), l).ordem.length > 0;
  // um baralho de clarificação escolhido (na lista ou pelo gesto de trocar) vale; senão, falta carta da tiragem: o principal
  if (cl.gesto !== 'principal' && clarOk(cl.gesto)) return cl.gesto;
  if (!l.tiragem.ilimitada && l.cartas.indexOf(null) >= 0) return monte && monte.ordem.length ? 'principal' : '';
  if (l.tiragem.ilimitada && monte && monte.ordem.length) return 'principal';
  // completa, com um baralho de clarificação já embaralhado: ele
  const emb = cl.embaralhados.filter(clarOk);
  return emb.length ? emb[emb.length - 1] : '';
}
function textoDoGesto() {
  const d = deckDoGesto();
  return !d ? '' : d === 'principal' ? 'Tirar a próxima carta' : 'Tirar uma carta de ' + acharBaralho(d).nome;
}
/** O gesto de tirar (ou o botão Tirar do celular remoto). Devolve verdadeiro se saiu carta. */
function tirarDoGesto() {
  const d = deckDoGesto();
  if (d === 'principal') { if ($('m-proxima').disabled) return false; $('m-proxima').click(); return true; }
  if (d) return tirarClar(d) != null;
  return false;
}
function fimDaTiragem() {
  if (leituraNaMesa.tiragem.ilimitada) return monte && !monte.ordem.length ? ' Acabaram as cartas do baralho.' : '';
  return leituraNaMesa.cartas.indexOf(null) < 0 ? ' Tiragem completa.' : '';
}
$('m-cliente').onchange = () => {
  leituraNaMesa.cliente = $('m-cliente').value.trim();
  if (mesaSoLeitura) {
    const i = historico.findIndex((h) => h.id === leituraNaMesa.id);
    if (i >= 0) { historico[i].cliente = leituraNaMesa.cliente; guardar('tarot.historico', historico); }
  } else salvarLeitura();
  $('mesa-titulo').textContent = leituraNaMesa.tiragem.nome + (leituraNaMesa.cliente ? ', ' + leituraNaMesa.cliente : '');
};
$('m-legenda').onchange = () => { CFG.legenda = $('m-legenda').checked; salvarCfg(); };
$('m-acoes-abrir').onclick = () => {
  const d = $('m-acoes-dialogo');
  d.onclose = () => { dialogoAberto = null; };
  dialogoAberto = d;
  d.showModal();
  setTimeout(() => $('m-acoes-dialogo-titulo').focus(), 50);
};
$('m-acoes-fechar').onclick = () => $('m-acoes-dialogo').close();
$('m-nova').onclick = () => {
  const l = leituraNaMesa, b = acharBaralho(l.baralhoId);
  if (!b) return;
  const t = { id: l.tiragem.id, nome: l.tiragem.nome, pos: l.tiragem.ilimitada ? [] : l.tiragem.pos.filter((p) => !p.extra), explica: l.tiragem.explica, montes: l.tiragem.montes, ilimitada: l.tiragem.ilimitada, porLinha: l.tiragem.porLinha };
  const cl = clarDe(l);
  novaLeitura(b, t, l.cliente || '', l.invertidas);
  // os baralhos de clarificação continuam escolhidos (as cartas deles voltam para os montes)
  leitura.clar = { papel: cl.papel, baralhos: cl.baralhos.slice(), embaralhados: [], gesto: 'principal' };
  guardar('tarot.leitura', leitura);
  pilha.length = 0; pilha.push('inicio');
  ir('embaralhar', true);
};
// ---------------------------------------------------------------- Abas da mesa (1.27): Cartas, Consulente, Cobrança
const ABAS_MESA = ['cartas', 'consulente', 'cobranca'];
let abaMesa = 'cartas', abaDaLeitura = '', novasConsulente = 0;
function mostrarAba(nome, focar) {
  abaMesa = nome;
  ABAS_MESA.forEach((a) => {
    const sel = a === nome;
    $('aba-' + a).setAttribute('aria-selected', String(sel));
    $('aba-' + a).tabIndex = sel ? 0 : -1;
    $('painel-' + a).hidden = !sel;
  });
  if (nome === 'consulente') novasConsulente = 0;
  rotularAbas();
  if (focar) $('aba-' + nome).focus();
}
function rotularAbas() {
  $('aba-consulente').textContent = 'Consulente' + (novasConsulente ? ', ' + novasConsulente + (novasConsulente === 1 ? ' mensagem nova' : ' mensagens novas') : '');
}
ABAS_MESA.forEach((a, k) => {
  $('aba-' + a).onclick = () => mostrarAba(a);
  // teclado (computador): setas e Home/End trocam de aba, como nas abas do Windows
  $('aba-' + a).onkeydown = (e) => {
    const vai = { ArrowRight: k + 1, ArrowLeft: k - 1, Home: 0, End: ABAS_MESA.length - 1 }[e.key];
    if (vai == null) return;
    e.preventDefault();
    mostrarAba(ABAS_MESA[(vai + ABAS_MESA.length) % ABAS_MESA.length], true);
  };
});
/** Mensagem do consulente chegando com a aba Consulente fechada: o nome da aba conta as novas. */
window.avisarAbaConsulente = (n) => { if (abaMesa !== 'consulente' && telaAtual === 'mesa') { novasConsulente += n; rotularAbas(); } };
/** Na aba Consulente, um botão para tirar sem trocar de aba, e a última carta tirada. */
function atualizarAbaConsulente() {
  const l = leituraNaMesa;
  if (!l) return;
  $('m-consulente-cartas').hidden = mesaSoLeitura || !baralhoDoMonte;
  if (mesaSoLeitura) return;
  const ord = l.ordemTirada || [], ult = ord.length ? ord[ord.length - 1] : -1;
  const n = l.cartas.filter(Boolean).length;
  $('m-ultima').textContent = (n === 1 ? '1 carta na mesa.' : n + ' cartas na mesa.') + (ult >= 0 && l.cartas[ult] ? ' A última: ' + textoPosicao(l, ult) + '.' : '');
  const t = textoDoGesto();
  $('m-tirar-aqui').hidden = !t;
  if (t) $('m-tirar-aqui').textContent = t;
}
$('m-tirar-aqui').onclick = () => { if (!tirarDoGesto()) falar('Não há carta para tirar agora.', true); };
$('pg-ajustes').onclick = () => ir('aj-pagamentos');
// enquanto a pessoa digita (teclado em braile do TalkBack, por exemplo), os gestos de movimento ficam parados
let ultimaDigitacao = 0;
document.addEventListener('input', (e) => { if (e.target && /^(TEXTAREA|INPUT)$/.test(e.target.tagName) && e.target.type !== 'range' && e.target.type !== 'checkbox') ultimaDigitacao = performance.now(); }, true);
const digitando = () => { const s = CFG.pausaDigitando == null ? 2.5 : Number(CFG.pausaDigitando); return s > 0 && performance.now() - ultimaDigitacao < s * 1000; };

$('m-apagar').onclick = async () => {
  if (!(await perguntar('Apagar esta tiragem guardada?', { sim: 'Apagar' }))) return;
  $('m-acoes-dialogo').close(); dialogoAberto = null;
  historico = historico.filter((h) => h.id !== leituraNaMesa.id); guardar('tarot.historico', historico);
  falar('Apagada.'); voltar();
};

// ---------------------------------------------------------------- Imagem da tiragem
const FUNDOS = {
  escuro: ['#1d1530', '#f6eedc', '#d4af37'], preto: ['#000000', '#ffffff', '#d4af37'], verde: ['#1f4d33', '#ffffff', '#f2d56b'],
  vinho: ['#4a1420', '#fbe9e7', '#e8c56b'], azul: ['#10213f', '#eef3ff', '#9cc3ff'], claro: ['#f5eedf', '#2a1d10', '#7a4b12'], branco: ['#ffffff', '#111111', '#555555']
};

function textoLegenda(l) {
  if (l.tiragem.montes) return textoLegendaMontes(l);
  const linhas = [l.tiragem.nome + (l.cliente ? ' para ' + l.cliente : '') + ' (' + new Date(l.data).toLocaleDateString('pt-BR') + ')'];
  l.cartas.forEach((c, i) => { const p = l.tiragem.pos[i]; if (c && !ehClar(l, i)) linhas.push(numeroNaMesa(l, i) + '. ' + (p && p.papel ? p.papel + ': ' : '') + c.nome + (c.inv ? ' (invertida)' : '')); });
  const clar = l.cartas.map((c, i) => (c && ehClar(l, i) ? i : -1)).filter((i) => i >= 0);
  if (clar.length) {
    linhas.push('', papelClar(l, l.tiragem.pos[clar[0]]) + ':');
    clar.forEach((i) => { const c = l.cartas[i]; linhas.push(numeroNaMesa(l, i) + '. ' + baralhoDaPosClar(l, i) + ': ' + c.nome + (c.inv ? ' (invertida)' : '')); });
  }
  return linhas.join('\n');
}

function carregarImagem(url) {
  return new Promise((ok) => {
    if (!url) { ok(null); return; }
    const im = new Image();
    im.onload = () => ok(im);
    im.onerror = () => ok(null);
    im.src = url;
  });
}

function quebrar(ctx, texto, largura) {
  const palavras = texto.split(' '), linhas = [];
  let atual = '';
  for (const p of palavras) {
    const tenta = atual ? atual + ' ' + p : p;
    if (ctx.measureText(tenta).width <= largura || !atual) atual = tenta; else { linhas.push(atual); atual = p; }
  }
  if (atual) linhas.push(atual);
  return linhas;
}

function caixaArredondada(ctx, x, y, w, h, r) {
  ctx.beginPath();
  ctx.moveTo(x + r, y); ctx.arcTo(x + w, y, x + w, y + h, r); ctx.arcTo(x + w, y + h, x, y + h, r);
  ctx.arcTo(x, y + h, x, y, r); ctx.arcTo(x, y, x + w, y, r); ctx.closePath();
}

/** Desenha a tiragem inteira, com as cartas retas na posição da tiragem e o nome embaixo. Devolve o canvas. */
async function desenharTiragem(l) {
  const b = acharBaralho(l.baralhoId);
  const prop = b ? b.proporcao : 350 / 600;
  const [corFundo, corTexto, corDestaque] = FUNDOS[CFG.fundo] || FUNDOS.escuro;
  const imagens = await Promise.all(l.cartas.map((c) => { const bc = baralhoDaCarta(l, c); return c && bc ? carregarImagem(urlCarta(bc, acharCarta(bc, c.id) || c)) : Promise.resolve(null); }));
  const pos = l.tiragem.pos;
  const xs = pos.map((p) => p.x), ys = pos.map((p) => p.y);
  const colunas = Math.max(...xs) - Math.min(...xs) + 1;

  let CW = Number(CFG.tamanho) || 320;
  // imagem até uns 3000 px de largura
  const largMax = 3000;
  if (colunas * CW * 1.2 > largMax) CW = Math.max(130, Math.floor(largMax / (colunas * 1.2)));
  const CH = Math.round(CW / prop);
  const fonte = Math.max(16, Math.round(CW * 0.105));
  const linhaH = Math.round(fonte * 1.22);
  const cv = $('tela-desenho'), ctx = cv.getContext('2d');
  ctx.font = '600 ' + fonte + 'px sans-serif';

  // textos embaixo de cada carta (a carta deitada escreve embaixo da que ela cruza)
  const temRotulo = CFG.nomes || CFG.numeros;
  const rotulos = pos.map(() => []);
  if (temRotulo) {
    pos.forEach((p, i) => {
      const c = l.cartas[i];
      let t = CFG.numeros ? String(numeroNaMesa(l, i)) + (CFG.nomes ? '. ' : '') : '';
      if (CFG.nomes) t += c ? c.nome + (c.inv ? ' (invertida)' : '') : '';
      const alvo = p.sobre != null ? p.sobre : i;
      // posição com nome (Templo de Afrodite): o nome curto vem antes; na clarificação, o nome do baralho (o espaço tem título)
      const curto = p.segundo ? baralhoDaPosClar(l, i) : p.curto;
      if (curto) rotulos[alvo].push(...quebrar(ctx, curto, CW * 1.12));
      rotulos[alvo].push(...quebrar(ctx, t, CW * 1.12));
    });
  }
  const maxLinhas = Math.max(0, ...rotulos.map((r) => r.length));
  const rotuloH = maxLinhas ? maxLinhas * linhaH + Math.round(fonte * 0.5) : 0;
  const gapX = Math.round(CW * 0.2), gapY = Math.round(CW * 0.16);
  const celW = CW + gapX, celH = CH + rotuloH + gapY;
  const minX = Math.min(...xs), minY = Math.min(...ys);
  // espaço 2 (clarificação): uma linha e o título entre a tiragem e as cartas dele
  const temClar = pos.some((p) => p.segundo) && pos.some((p) => !p.segundo);
  const tituloClarH = temClar ? Math.round(fonte * 2.6) : 0;
  const yClar = temClar ? Math.min(...pos.filter((p) => p.segundo).map((p) => p.y)) : Infinity;
  const topoDe = (p) => (p.y - minY) * celH + (p.segundo ? tituloClarH : 0);

  // limites de tudo
  let x0 = Infinity, x1 = -Infinity, y0 = Infinity, y1 = -Infinity;
  pos.forEach((p, i) => {
    const left = (p.x - minX) * celW, top = topoDe(p);
    const meiaRot = (CW * 1.12 - CW) / 2;
    x0 = Math.min(x0, left - meiaRot); x1 = Math.max(x1, left + CW + meiaRot);
    y0 = Math.min(y0, top); y1 = Math.max(y1, top + CH + (rotulos[i].length ? rotuloH : 0));
    if (p.r === 90) { const sobra = (CH - CW) / 2; x0 = Math.min(x0, left - sobra); x1 = Math.max(x1, left + CW + sobra); }
  });
  const margem = Math.round(CW * 0.3);
  const fonteTitulo = Math.round(fonte * 1.45);
  const quando = new Date(l.data).toLocaleDateString('pt-BR');
  const titulo = CFG.titulo ? [l.tiragem.nome, l.cliente].filter(Boolean).join(' · ') + (CFG.data ? ' · ' + quando : '') : (CFG.data ? quando : '');
  ctx.font = '700 ' + fonteTitulo + 'px sans-serif';
  const larguraConteudo = x1 - x0;
  const linhasTitulo = titulo ? quebrar(ctx, titulo, Math.max(larguraConteudo, CW * 3)) : [];
  const tituloH = linhasTitulo.length ? linhasTitulo.length * Math.round(fonteTitulo * 1.25) + Math.round(fonte * 0.9) : 0;
  const assinatura = (CFG.assinatura || '').trim();
  const oraculista = CFG.oraculistaImagem !== false ? (CFG.oraculista || '').trim() : '';
  const rodape = [oraculista ? 'Leitura de ' + oraculista : '', assinatura].filter((t, k, a) => t && a.indexOf(t) === k);
  const fonteAss = Math.round(fonte * 0.9);
  const assH = rodape.length ? Math.round(fonteAss * (0.6 + 1.4 * rodape.length)) : 0;

  const W = Math.ceil(Math.max(larguraConteudo, linhasTitulo.length ? Math.max(...linhasTitulo.map((t) => ctx.measureText(t).width)) : 0) + margem * 2);
  const H = Math.ceil(tituloH + (y1 - y0) + assH + margem * 2);
  cv.width = W; cv.height = H;
  ctx.fillStyle = corFundo; ctx.fillRect(0, 0, W, H);
  // centraliza o conteúdo na largura
  const dx = (W - larguraConteudo) / 2 - x0, dy = margem + tituloH - y0;

  ctx.textAlign = 'center'; ctx.textBaseline = 'top';
  if (linhasTitulo.length) {
    ctx.fillStyle = corDestaque; ctx.font = '700 ' + fonteTitulo + 'px sans-serif';
    linhasTitulo.forEach((t, k) => ctx.fillText(t, W / 2, margem + k * Math.round(fonteTitulo * 1.25)));
  }

  const raio = Math.round(CW * 0.045);
  const desenharCarta = (i) => {
    const p = pos[i], c = l.cartas[i], im = imagens[i];
    const left = (p.x - minX) * celW + dx, top = topoDe(p) + dy;
    const cx = left + CW / 2, cy = top + CH / 2;
    ctx.save();
    ctx.translate(cx, cy);
    if (p.r) ctx.rotate(p.r * Math.PI / 180);
    if (c && c.inv) ctx.rotate(Math.PI);
    if (c) {
      ctx.shadowColor = 'rgba(0,0,0,0.45)'; ctx.shadowBlur = CW * 0.05; ctx.shadowOffsetY = CW * 0.015;
      caixaArredondada(ctx, -CW / 2, -CH / 2, CW, CH, raio);
      ctx.fillStyle = '#ffffff'; ctx.fill();
      ctx.shadowColor = 'transparent';
      ctx.save(); caixaArredondada(ctx, -CW / 2, -CH / 2, CW, CH, raio); ctx.clip();
      if (im) {
        // a foto inteira dentro da carta, sem esticar
        const s = Math.min(CW / im.width, CH / im.height);
        const w = im.width * s, h = im.height * s;
        ctx.fillStyle = '#000'; ctx.fillRect(-CW / 2, -CH / 2, CW, CH);
        ctx.drawImage(im, -w / 2, -h / 2, w, h);
      } else {
        ctx.fillStyle = '#f4ead2'; ctx.fillRect(-CW / 2, -CH / 2, CW, CH);
        ctx.fillStyle = '#2a1d10'; ctx.font = '600 ' + fonte + 'px sans-serif'; ctx.textBaseline = 'middle';
        quebrar(ctx, c.nome, CW * 0.85).forEach((t, k, arr) => ctx.fillText(t, 0, (k - (arr.length - 1) / 2) * linhaH));
        ctx.textBaseline = 'top';
      }
      ctx.restore();
    } else {
      ctx.setLineDash([CW * 0.06, CW * 0.04]); ctx.lineWidth = Math.max(2, CW * 0.012); ctx.strokeStyle = corTexto;
      caixaArredondada(ctx, -CW / 2, -CH / 2, CW, CH, raio); ctx.stroke(); ctx.setLineDash([]);
      ctx.fillStyle = corTexto; ctx.font = '700 ' + Math.round(fonte * 1.6) + 'px sans-serif'; ctx.textBaseline = 'middle';
      ctx.fillText(String(i + 1), 0, 0); ctx.textBaseline = 'top';
    }
    ctx.restore();
    if (rotulos[i].length) {
      ctx.fillStyle = corTexto; ctx.font = '600 ' + fonte + 'px sans-serif';
      rotulos[i].forEach((t, k) => ctx.fillText(t, cx, top + CH + Math.round(fonte * 0.4) + k * linhaH));
    }
  };
  if (temClar) {
    const yLinha = (yClar - minY) * celH + dy - gapY / 2;
    ctx.strokeStyle = corDestaque; ctx.lineWidth = Math.max(2, CW * 0.008);
    ctx.beginPath(); ctx.moveTo(x0 + dx, yLinha); ctx.lineTo(x1 + dx, yLinha); ctx.stroke();
    ctx.fillStyle = corDestaque; ctx.font = '700 ' + Math.round(fonte * 1.2) + 'px sans-serif';
    ctx.fillText(papelClar(l, pos.find((p) => p.segundo)), W / 2, yLinha + Math.round(fonte * 0.5));
  }
  // as deitadas por último, por cima
  pos.forEach((p, i) => { if (!p.r) desenharCarta(i); });
  pos.forEach((p, i) => { if (p.r) desenharCarta(i); });

  if (rodape.length) {
    ctx.fillStyle = corDestaque; ctx.font = 'italic 600 ' + fonteAss + 'px sans-serif';
    rodape.forEach((t, k) => ctx.fillText(t, W / 2, H - margem - assH + Math.round(fonteAss * (0.5 + 1.4 * k))));
  }
  marcaDagua(ctx, W, H, corTexto, corFundo);
  return cv;
}

/**
 * Marca d'água: a assinatura dos Ajustes repetida na diagonal por cima da imagem toda (cartas inclusive), bem clarinha.
 * Letra na cor do texto com um contorno na cor do fundo, para aparecer tanto no fundo quanto em cima das cartas.
 */
function marcaDagua(ctx, W, H, corTexto, corFundo) {
  const t = (CFG.assinatura || '').trim(), nivel = CFG.marcaDagua;
  if (!t || !nivel || nivel === 'nenhuma') return;
  const forte = nivel === 'forte';
  const px = Math.round(Math.max(W, H) * (forte ? 0.034 : 0.028));
  ctx.save();
  ctx.font = 'italic 600 ' + px + 'px sans-serif';
  ctx.textAlign = 'left'; ctx.textBaseline = 'middle';
  const passoX = ctx.measureText(t).width + px * (forte ? 2.5 : 4.5), passoY = px * (forte ? 3.2 : 5.5);
  ctx.translate(W / 2, H / 2); ctx.rotate(-Math.PI / 7);
  const R = Math.hypot(W, H) / 2 + passoX;
  ctx.lineJoin = 'round'; ctx.lineWidth = Math.max(1, px * 0.07);
  ctx.globalAlpha = forte ? 0.2 : 0.1;
  let linha = 0;
  for (let y = -R; y <= R; y += passoY, linha++) {
    for (let x = -R + (linha % 2) * passoX / 2; x <= R; x += passoX) {
      ctx.strokeStyle = corFundo; ctx.strokeText(t, x, y);
      ctx.fillStyle = corTexto; ctx.fillText(t, x, y);
    }
  }
  ctx.restore();
}

function nomeArquivo(l) {
  const d = new Date(l.data);
  const data = d.getFullYear() + '-' + String(d.getMonth() + 1).padStart(2, '0') + '-' + String(d.getDate()).padStart(2, '0');
  return [l.tiragem.nome, l.cliente, data].filter(Boolean).join(' - ');
}

let ocupado = false;
async function imagemDaMesa() {
  const cv = await desenharTiragem(leituraNaMesa);
  return cv.toDataURL('image/jpeg', 0.9);
}
$('m-mandar').onclick = async () => {
  if (ocupado) return; ocupado = true;
  try {
    falar('Montando a imagem.');
    const url = await imagemDaMesa();
    A.mandarImagem(url, CFG.legenda ? textoLegenda(leituraNaMesa) : '', nomeArquivo(leituraNaMesa));
  } catch (e) { falar('Não consegui montar a imagem: ' + e.message, true); }
  ocupado = false;
};
let guardandoImagem = 0; // quando mandou guardar; zera quando o app responde (evita guardar duas ou três vezes por toque repetido)
$('m-guardar').onclick = async () => {
  if (ocupado) return;
  if (guardandoImagem && Date.now() - guardandoImagem < 15000) { falar('Ainda estou guardando a imagem. Espere o aviso.', true); return; }
  ocupado = true;
  try {
    falar('Montando a imagem.');
    const img = await imagemDaMesa();
    guardandoImagem = Date.now();
    A.guardarImagem(img, nomeArquivo(leituraNaMesa));
  } catch (e) { guardandoImagem = 0; falar('Não consegui montar a imagem: ' + e.message, true); }
  ocupado = false;
};
window.imagemGuardada = (ok, msg) => { guardandoImagem = 0; falar(ok ? msg : 'Não consegui guardar: ' + msg, !ok); };
$('m-ver').onclick = async () => {
  const im = $('m-previa');
  im.src = await imagemDaMesa();
  im.alt = 'Imagem da tiragem. ' + textoLegenda(leituraNaMesa).replace(/\n/g, '. ');
  im.hidden = false;
  falar('A imagem está logo abaixo do botão.');
};

// ---------------------------------------------------------------- Carrossel dos montes
function nomeDoMonte(M, m) {
  return 'Monte ' + (m + 1) + (M.marca === 'cristais' ? ' · ' + nomeCristal(M.cristais[m]) : '');
}
function textoLegendaMontes(l) {
  const M = l.tiragem.montes, linhas = [l.tiragem.nome + (l.cliente ? ' para ' + l.cliente : '')];
  for (let m = 0; m < M.n; m++) {
    const cs = l.cartas.filter((c, i) => c && l.tiragem.pos[i].monte === m).map((c) => c.nome + (c.inv ? ' (invertida)' : ''));
    linhas.push(nomeDoMonte(M, m).replace(' · ', ', ') + ': ' + (cs.join(', ') || 'ainda sem cartas'));
  }
  return linhas.join('\n');
}

/** Cristal em ponta (prisma de 6 faces com a ponta para cima), centro em cx, cy e altura h. */
function desenharCristal(ctx, cx, cy, h, cor) {
  const w = h * 0.44, topo = cy - h / 2, base = cy + h / 2, ombro = cy - h * 0.1;
  const xL = cx - w / 2, xR = cx + w / 2, xA = cx - w * 0.14, xB = cx + w * 0.2, desce = h * 0.045;
  const tom = (f) => { // f > 0 clareia, f < 0 escurece
    const n = parseInt(cor.slice(1), 16), rgb = [n >> 16, (n >> 8) & 255, n & 255];
    return 'rgb(' + rgb.map((v) => Math.round(f > 0 ? v + (255 - v) * f : v * (1 + f))).join(',') + ')';
  };
  const face = (pts, fill) => { ctx.beginPath(); pts.forEach(([x, y], k) => (k ? ctx.lineTo(x, y) : ctx.moveTo(x, y))); ctx.closePath(); ctx.fillStyle = fill; ctx.fill(); ctx.stroke(); };
  ctx.save();
  ctx.lineJoin = 'round'; ctx.lineWidth = Math.max(1.5, h * 0.012); ctx.strokeStyle = tom(-0.55);
  ctx.shadowColor = 'rgba(0,0,0,0.35)'; ctx.shadowBlur = h * 0.08; ctx.shadowOffsetY = h * 0.03;
  face([[xL, ombro], [cx, topo], [xR, ombro], [xR, base - h * 0.03], [xB, base], [xA, base - h * 0.02], [xL, base]], tom(0));
  ctx.shadowColor = 'transparent';
  // faces do corpo
  face([[xL, ombro], [xA, ombro + desce], [xA, base - h * 0.02], [xL, base]], tom(0.35));
  face([[xA, ombro + desce], [xB, ombro + desce], [xB, base], [xA, base - h * 0.02]], tom(0.05));
  face([[xB, ombro + desce], [xR, ombro], [xR, base - h * 0.03], [xB, base]], tom(-0.3));
  // faces da ponta
  face([[xL, ombro], [cx, topo], [xA, ombro + desce]], tom(0.55));
  face([[xA, ombro + desce], [cx, topo], [xB, ombro + desce]], tom(0.25));
  face([[xB, ombro + desce], [cx, topo], [xR, ombro]], tom(-0.1));
  // brilho
  ctx.globalAlpha = 0.45; ctx.fillStyle = '#ffffff';
  ctx.beginPath(); ctx.moveTo(xA + w * 0.05, ombro + desce + h * 0.04); ctx.lineTo(xA + w * 0.13, ombro + desce + h * 0.04); ctx.lineTo(xA + w * 0.1, base - h * 0.12); ctx.lineTo(xA + w * 0.03, base - h * 0.12); ctx.closePath(); ctx.fill();
  ctx.globalAlpha = 1;
  // estrelinha perto da ponta
  const ex = cx + w * 0.42, ey = topo + h * 0.12, r = h * 0.07;
  ctx.fillStyle = '#ffffff';
  ctx.beginPath();
  for (let k = 0; k < 8; k++) { const a = k * Math.PI / 4, rr = k % 2 ? r * 0.22 : r; ctx.lineTo(ex + rr * Math.sin(a), ey - rr * Math.cos(a)); }
  ctx.closePath(); ctx.fill();
  ctx.restore();
}

/** Costas da carta: a foto da carta "Verso" do baralho próprio ou um verso desenhado. */
function desenharVerso(ctx, x, y, w, h, im) {
  const raio = w * 0.05;
  ctx.save();
  caixaArredondada(ctx, x, y, w, h, raio); ctx.clip();
  if (im) {
    const s = Math.max(w / im.width, h / im.height);
    ctx.drawImage(im, x + (w - im.width * s) / 2, y + (h - im.height * s) / 2, im.width * s, im.height * s);
  } else {
    const gr = ctx.createLinearGradient(x, y, x + w, y + h);
    gr.addColorStop(0, '#3b2a66'); gr.addColorStop(1, '#1c1238');
    ctx.fillStyle = gr; ctx.fillRect(x, y, w, h);
    const ouro = '#d9b44a', m = w * 0.07;
    ctx.strokeStyle = ouro; ctx.lineWidth = Math.max(1.5, w * 0.015);
    caixaArredondada(ctx, x + m, y + m, w - 2 * m, h - 2 * m, raio * 0.6); ctx.stroke();
    ctx.lineWidth = Math.max(1, w * 0.007);
    caixaArredondada(ctx, x + m * 1.5, y + m * 1.5, w - 3 * m, h - 3 * m, raio * 0.4); ctx.stroke();
    // estrela de oito pontas e lua no meio
    const cx = x + w / 2, cy = y + h / 2, r = w * 0.27;
    ctx.lineWidth = Math.max(1.5, w * 0.012);
    for (const giro of [0, Math.PI / 4]) {
      ctx.beginPath();
      for (let k = 0; k < 4; k++) { const a = giro + k * Math.PI / 2; ctx.lineTo(cx + r * Math.cos(a), cy + r * Math.sin(a)); }
      ctx.closePath(); ctx.stroke();
    }
    ctx.beginPath(); ctx.arc(cx, cy, r * 0.62, 0, Math.PI * 2); ctx.stroke();
    ctx.fillStyle = ouro;
    ctx.beginPath(); ctx.arc(cx, cy, r * 0.36, 0, Math.PI * 2); ctx.fill();
    ctx.fillStyle = '#2a1c4f';
    ctx.beginPath(); ctx.arc(cx + r * 0.14, cy - r * 0.06, r * 0.31, 0, Math.PI * 2); ctx.fill();
    ctx.fillStyle = ouro;
    [[0.5, 0.16], [0.5, 0.84], [0.2, 0.5], [0.8, 0.5]].forEach(([fx, fy]) => { ctx.beginPath(); ctx.arc(x + w * fx, y + h * fy, w * 0.02, 0, Math.PI * 2); ctx.fill(); });
  }
  ctx.restore();
  ctx.save();
  ctx.strokeStyle = 'rgba(255,255,255,0.85)'; ctx.lineWidth = Math.max(1.5, w * 0.01);
  caixaArredondada(ctx, x, y, w, h, raio); ctx.stroke();
  ctx.restore();
}

/** O cristal ou o número do monte, centrado em cx, cy, cabendo em tam. Devolve a altura ocupada pelo nome embaixo. */
function desenharMarca(ctx, M, m, cx, cy, tam, cores) {
  const [corFundo, corTexto, corDestaque] = cores;
  if (M.marca === 'numeros') {
    const r = tam * 0.42;
    ctx.save();
    ctx.shadowColor = 'rgba(0,0,0,0.35)'; ctx.shadowBlur = r * 0.2;
    ctx.fillStyle = corDestaque; ctx.beginPath(); ctx.arc(cx, cy, r, 0, Math.PI * 2); ctx.fill();
    ctx.shadowColor = 'transparent';
    ctx.strokeStyle = corFundo; ctx.lineWidth = r * 0.06; ctx.beginPath(); ctx.arc(cx, cy, r * 0.86, 0, Math.PI * 2); ctx.stroke();
    ctx.fillStyle = corFundo; ctx.font = '700 ' + Math.round(r * 1.15) + 'px serif'; ctx.textAlign = 'center'; ctx.textBaseline = 'middle';
    ctx.fillText(String(m + 1), cx, cy + r * 0.05);
    ctx.restore();
    return 0;
  }
  const cr = CRISTAIS.find((c) => c.id === M.cristais[m]) || CRISTAIS[m % CRISTAIS.length];
  desenharCristal(ctx, cx, cy, tam, cr.cor);
  if (M.nomeCristal === false) return 0;
  const f = Math.round(tam * 0.2);
  ctx.save();
  ctx.fillStyle = corTexto; ctx.font = '600 ' + f + 'px sans-serif'; ctx.textAlign = 'center'; ctx.textBaseline = 'top';
  ctx.fillText(cr.nome, cx, cy + tam / 2 + f * 0.35);
  ctx.restore();
  return f * 1.5;
}

function novaTela(W, H) {
  const cv = document.createElement('canvas'); cv.width = W; cv.height = H;
  const ctx = cv.getContext('2d');
  return [cv, ctx];
}
function fundoCarrossel(ctx, W, H, cores) {
  ctx.fillStyle = cores[0]; ctx.fillRect(0, 0, W, H);
  // moldura fina
  ctx.strokeStyle = cores[2]; ctx.globalAlpha = 0.6; ctx.lineWidth = 3;
  ctx.strokeRect(28, 28, W - 56, H - 56); ctx.globalAlpha = 1;
}
function rodapeCarrossel(ctx, W, H, cores) {
  const ass = (CFG.assinatura || '').trim();
  if (!ass) return 0;
  ctx.save();
  ctx.fillStyle = cores[2]; ctx.font = 'italic 600 34px sans-serif'; ctx.textAlign = 'center'; ctx.textBaseline = 'alphabetic';
  ctx.fillText(ass, W / 2, H - 58);
  ctx.restore();
  return 80;
}

async function imagemDoVerso(b) {
  if (!b || b.embutido) return null;
  const v = b.cartas.find((c) => ehVerso(c) && temFoto(b, c));
  return v ? carregarImagem(urlCarta(b, v)) : null;
}

/** Capa: os montes virados, cada um com o seu cristal ou número. */
async function desenharCapa(l) {
  const M = l.tiragem.montes, b = acharBaralho(l.baralhoId);
  const prop = b ? b.proporcao : 350 / 600;
  const W = 1080, H = M.formato === '11' ? 1080 : 1350;
  const cores = FUNDOS[CFG.fundo] || FUNDOS.escuro;
  const [cv, ctx] = novaTela(W, H);
  fundoCarrossel(ctx, W, H, cores);
  const verso = await imagemDoVerso(b);
  // título
  let y = 90;
  const titulo = M.titulo || l.tiragem.nome || 'Escolha um monte';
  ctx.fillStyle = cores[2]; ctx.textAlign = 'center'; ctx.textBaseline = 'top';
  let ft = 76;
  ctx.font = '700 ' + ft + 'px serif';
  let linhas = quebrar(ctx, titulo, W - 160);
  if (linhas.length > 2) { ft = 58; ctx.font = '700 ' + ft + 'px serif'; linhas = quebrar(ctx, titulo, W - 160); }
  linhas.slice(0, 3).forEach((t) => { ctx.fillText(t, W / 2, y); y += ft * 1.18; });
  if (M.titulo) { ctx.fillStyle = cores[1]; ctx.font = '500 38px sans-serif'; ctx.fillText('Escolha um monte', W / 2, y + 6); y += 60; }
  y += 20;
  const rodape = rodapeCarrossel(ctx, W, H, cores);
  // grade dos montes
  const n = M.n, porLinha = n <= (M.formato === '11' ? 4 : 3) ? n : Math.ceil(n / 2), nLinhas = Math.ceil(n / porLinha);
  const areaH = H - y - rodape - 70, areaW = W - 140;
  const temNome = M.marca === 'cristais' && M.nomeCristal !== false;
  // altura de um bloco: marca (0.55 cw) + nome + espaço + monte (ch + pilha)
  const blocoPorCw = (cw) => cw * 0.62 + (temNome ? cw * 0.62 * 0.3 : 0) + cw * 0.12 + cw / prop + cw * 0.1;
  let cw = Math.min(areaW / porLinha * 0.66, 300);
  while (cw > 60 && blocoPorCw(cw) * nLinhas + (nLinhas - 1) * 40 > areaH) cw -= 4;
  const blocoH = blocoPorCw(cw), ch = cw / prop;
  const totalH = blocoH * nLinhas + (nLinhas - 1) * 40;
  let topo = y + (areaH - totalH) / 2;
  for (let linha = 0; linha < nLinhas; linha++) {
    const nesta = Math.min(porLinha, n - linha * porLinha);
    const passo = areaW / porLinha;
    const x0 = W / 2 - (nesta * passo) / 2;
    for (let k = 0; k < nesta; k++) {
      const m = linha * porLinha + k, cx = x0 + passo * (k + 0.5);
      const tam = cw * 0.62;
      const nomeH = desenharMarca(ctx, M, m, cx, topo + tam / 2, tam, cores);
      const yMonte = topo + tam + (temNome ? tam * 0.3 : nomeH) + cw * 0.12;
      // a pilha: algumas cartas por baixo, deslocadas
      const camadas = 4;
      for (let c = camadas; c >= 0; c--) {
        ctx.save();
        ctx.shadowColor = 'rgba(0,0,0,0.4)'; ctx.shadowBlur = cw * 0.04; ctx.shadowOffsetY = cw * 0.01;
        const dx = c * cw * 0.018, dy = c * cw * 0.022;
        caixaArredondada(ctx, cx - cw / 2 + dx, yMonte + dy, cw, ch, cw * 0.05); ctx.fillStyle = '#ffffff'; ctx.fill();
        ctx.restore();
        desenharVerso(ctx, cx - cw / 2 + dx, yMonte + dy, cw, ch, verso);
      }
    }
    topo += blocoH + 40;
  }
  marcaDagua(ctx, W, H, cores[1], cores[0]);
  return cv;
}

/** Um monte aberto: a marca em cima e as cartas do monte, retas, com o nome embaixo. */
async function desenharMonteAberto(l, m) {
  const M = l.tiragem.montes, b = acharBaralho(l.baralhoId);
  const prop = b ? b.proporcao : 350 / 600;
  const W = 1080, H = M.formato === '11' ? 1080 : 1350;
  const cores = FUNDOS[CFG.fundo] || FUNDOS.escuro;
  const [cv, ctx] = novaTela(W, H);
  fundoCarrossel(ctx, W, H, cores);
  const idx = l.tiragem.pos.map((p, i) => i).filter((i) => l.tiragem.pos[i].monte === m);
  const cartas = idx.map((i) => l.cartas[i]);
  const imagens = await Promise.all(cartas.map((c) => (c && b ? carregarImagem(urlCarta(b, acharCarta(b, c.id) || c)) : Promise.resolve(null))));
  // cabeçalho: marca e "Monte 1"
  const tamMarca = M.formato === '11' ? 120 : 150;
  let y = 70;
  const nomeH = desenharMarca(ctx, M, m, W / 2, y + tamMarca / 2, tamMarca, cores);
  y += tamMarca + nomeH + 14;
  ctx.fillStyle = cores[2]; ctx.textAlign = 'center'; ctx.textBaseline = 'top';
  ctx.font = '700 52px serif';
  ctx.fillText('Monte ' + (m + 1), W / 2, y);
  y += 80;
  const rodape = rodapeCarrossel(ctx, W, H, cores);
  // cartas
  const k = cartas.length;
  const porLinha = k <= 3 ? k : k === 4 ? 2 : 3, nLinhas = Math.ceil(k / porLinha);
  const areaW = W - 120, areaH = H - y - rodape - 60;
  const fonte = (cw) => Math.max(22, Math.min(40, Math.round(cw * 0.11)));
  const rotH = (cw) => (CFG.nomes ? fonte(cw) * 2.6 : 0);
  let cw = Math.min(areaW / porLinha / 1.12, 420);
  while (cw > 60 && (cw / prop + rotH(cw)) * nLinhas + (nLinhas - 1) * cw * 0.1 > areaH) cw -= 4;
  const ch = cw / prop, f = fonte(cw), passo = cw * 1.12, linhaH = ch + rotH(cw) + cw * 0.1;
  let topo = y + (areaH - (linhaH * nLinhas - cw * 0.1)) / 2;
  for (let linha = 0; linha < nLinhas; linha++) {
    const nesta = Math.min(porLinha, k - linha * porLinha);
    const x0 = W / 2 - (nesta * passo) / 2;
    for (let j = 0; j < nesta; j++) {
      const q = linha * porLinha + j, c = cartas[q], im = imagens[q];
      const cx = x0 + passo * (j + 0.5), cy = topo + ch / 2;
      ctx.save();
      ctx.translate(cx, cy);
      if (c && c.inv) ctx.rotate(Math.PI);
      ctx.shadowColor = 'rgba(0,0,0,0.45)'; ctx.shadowBlur = cw * 0.05; ctx.shadowOffsetY = cw * 0.015;
      caixaArredondada(ctx, -cw / 2, -ch / 2, cw, ch, cw * 0.045); ctx.fillStyle = '#fff'; ctx.fill();
      ctx.shadowColor = 'transparent';
      ctx.save(); caixaArredondada(ctx, -cw / 2, -ch / 2, cw, ch, cw * 0.045); ctx.clip();
      if (im) {
        const s2 = Math.min(cw / im.width, ch / im.height);
        ctx.fillStyle = '#000'; ctx.fillRect(-cw / 2, -ch / 2, cw, ch);
        ctx.drawImage(im, -im.width * s2 / 2, -im.height * s2 / 2, im.width * s2, im.height * s2);
      } else {
        ctx.fillStyle = '#f4ead2'; ctx.fillRect(-cw / 2, -ch / 2, cw, ch);
        ctx.fillStyle = '#2a1d10'; ctx.font = '600 ' + f + 'px sans-serif'; ctx.textAlign = 'center'; ctx.textBaseline = 'middle';
        quebrar(ctx, c ? c.nome : '', cw * 0.85).forEach((t, z, arr) => ctx.fillText(t, 0, (z - (arr.length - 1) / 2) * f * 1.2));
      }
      ctx.restore(); ctx.restore();
      if (CFG.nomes && c) {
        ctx.fillStyle = cores[1]; ctx.font = '600 ' + f + 'px sans-serif'; ctx.textAlign = 'center'; ctx.textBaseline = 'top';
        quebrar(ctx, c.nome + (c.inv ? ' (invertida)' : ''), passo * 0.98).slice(0, 2).forEach((t, z) => ctx.fillText(t, cx, topo + ch + f * 0.45 + z * f * 1.15));
      }
    }
    topo += linhaH;
  }
  marcaDagua(ctx, W, H, cores[1], cores[0]);
  return cv;
}

/** As imagens do carrossel, na ordem: capa e um monte por imagem. */
async function imagensDoCarrossel(l, soCapa) {
  const M = l.tiragem.montes, base = nomeArquivo(l);
  const r = [{ url: (await desenharCapa(l)).toDataURL('image/jpeg', 0.92), nome: base + ' - capa', alt: 'Capa: ' + (M.titulo || 'Escolha um monte') + '. ' + M.n + ' montes virados, ' + Array.from({ length: M.n }, (_, m) => nomeDoMonte(M, m)).join(', ') + '.' }];
  if (soCapa) return r;
  for (let m = 0; m < M.n; m++) {
    const cs = l.cartas.filter((c, i) => c && l.tiragem.pos[i].monte === m).map((c) => c.nome + (c.inv ? ', invertida' : ''));
    r.push({ url: (await desenharMonteAberto(l, m)).toDataURL('image/jpeg', 0.92), nome: base + ' - monte ' + (m + 1), alt: nomeDoMonte(M, m).replace(' · ', ', ') + ': ' + cs.join(', ') + '.' });
  }
  return r;
}
async function prepararCarrossel(soCapa) {
  const imgs = await imagensDoCarrossel(leituraNaMesa, soCapa);
  A.carrosselComecar();
  for (const im of imgs) if (!A.carrosselParte(im.url, im.nome)) throw new Error('o Android não aceitou a imagem');
  return imgs;
}
async function comCarrossel(fazer) {
  if (ocupado) return; ocupado = true;
  try { await fazer(); } catch (e) { falar('Não consegui montar o carrossel: ' + e.message, true); }
  ocupado = false;
}
$('m-car-mandar').onclick = () => comCarrossel(async () => {
  falar('Montando as imagens do carrossel.');
  const imgs = await prepararCarrossel(false);
  A.carrosselMandar(CFG.legenda ? textoLegenda(leituraNaMesa) : '');
  falar(imgs.length + ' imagens prontas: a capa e ' + (imgs.length - 1) + ' montes.');
});
$('m-car-guardar').onclick = () => comCarrossel(async () => {
  falar('Montando as imagens do carrossel.');
  const imgs = await prepararCarrossel(false);
  A.carrosselGuardar();
  falar('Guardando ' + imgs.length + ' imagens. Leva uns ' + imgs.length + ' segundos, uma por vez, para a galeria ficar na ordem.');
});
$('m-car-capa').onclick = () => comCarrossel(async () => {
  falar('Montando a capa.');
  await prepararCarrossel(true);
  A.carrosselMandar('');
});
$('m-car-ver').onclick = () => comCarrossel(async () => {
  const imgs = await imagensDoCarrossel(leituraNaMesa, false);
  const d = $('m-car-previa');
  d.innerHTML = '';
  imgs.forEach((im, k) => { const e = document.createElement('img'); e.className = 'previa'; e.src = im.url; e.alt = 'Imagem ' + (k + 1) + ' de ' + imgs.length + '. ' + im.alt; d.appendChild(e); });
  d.hidden = false;
  falar('As ' + imgs.length + ' imagens estão logo abaixo do botão.');
});

// ---------------------------------------------------------------- Histórico
PREPARAR.historico = () => {
  const ul = $('hist-lista');
  ul.innerHTML = '';
  $('hist-vazio').hidden = historico.length > 0;
  $('hist-apagar-tudo').hidden = !historico.length;
  historico.forEach((h) => {
    const li = document.createElement('li'), bt = document.createElement('button');
    const d = new Date(h.data);
    const n = h.cartas.filter(Boolean).length;
    bt.textContent = (h.cliente || h.nomeCompleto ? (h.cliente || h.nomeCompleto) + ', ' : '') + h.tiragem.nome + ', ' + d.toLocaleDateString('pt-BR') + ' ' + d.toLocaleTimeString('pt-BR', { hour: '2-digit', minute: '2-digit' }) + ', ' + n + (n === 1 ? ' carta' : ' cartas');
    bt.onclick = () => { if (leitura && leitura.id === h.id) abrirMesa(leitura, false); else abrirMesa(JSON.parse(JSON.stringify(h)), true); };
    li.appendChild(bt); ul.appendChild(li);
  });
};
$('hist-apagar-tudo').onclick = async () => {
  if (!(await perguntar('Apagar todas as ' + historico.length + ' tiragens guardadas?', { sim: 'Apagar todas' }))) return;
  historico = []; guardar('tarot.historico', historico);
  PREPARAR.historico(); falar('Apagadas.');
};

// ---------------------------------------------------------------- Baralhos
let baralhoAberto = null, cartaAberta = -1, emSequencia = false;

PREPARAR.baralhos = () => {
  $('bar-lista').innerHTML = $('bar-lista-app').innerHTML = '';
  $('bar-nenhum').hidden = BARALHOS.some((b) => !b.embutido);
  BARALHOS.forEach((b) => {
    const li = document.createElement('li'), bt = document.createElement('button');
    bt.textContent = descreverBaralho(b) + (b.id === CFG.baralho ? ' (em uso)' : '');
    bt.onclick = () => { baralhoAberto = b.id; ir('baralho'); };
    li.appendChild(bt); $(b.embutido ? 'bar-lista-app' : 'bar-lista').appendChild(li);
  });
};
$('bar-novo').onclick = () => ir('novo-baralho');
$('bar-importar').onclick = () => { falar('Escolha o arquivo .zip do baralho.'); A.importarBaralho(); };
window.baralhoImportado = (id, erro) => {
  if (!id) { if (erro !== 'cancelado' && erro !== 'perfil') falar('Não consegui abrir o baralho: ' + erro, true); return; }
  carregarBaralhos();
  const b = acharBaralho(id);
  falar('Baralho ' + (b ? b.nome : '') + ' recebido, com ' + (b ? b.cartas.length : 0) + ' cartas.', true);
  baralhoAberto = id;
  ir('baralho');
};

PREPARAR['novo-baralho'] = () => {
  const s = $('nb-modelo');
  if (!s.options.length) Object.entries(MODELOS).forEach(([id, m]) => { const o = document.createElement('option'); o.value = id; o.textContent = m.nome; s.appendChild(o); });
  $('nb-nome').value = '';
  $('nb-vazio').hidden = s.value !== 'vazio';
};
$('nb-modelo').onchange = () => { $('nb-vazio').hidden = $('nb-modelo').value !== 'vazio'; };
$('nb-criar').onclick = () => {
  const nome = $('nb-nome').value.trim();
  if (!nome) { falar('Escreva o nome do baralho.', true); $('nb-nome').focus(); return; }
  const m = MODELOS[$('nb-modelo').value];
  const qtd = Math.max(1, Math.min(200, Math.round(Number($('nb-qtd').value) || 1)));
  const nomes = m.nomes ? m.nomes() : Array.from({ length: qtd }, (_, i) => 'Carta ' + (i + 1));
  const b = { id: 'b' + Date.now().toString(36), nome, criado: Date.now(), prox: nomes.length + 1, cartas: nomes.map((n, i) => ({ id: 'k' + (i + 1), nome: n })), fotos: {} };
  if (!salvarBaralho(b)) return;
  carregarBaralhos();
  baralhoAberto = b.id;
  ir('baralho', true); // sem passar de novo pelo formulário ao voltar
  falar('Baralho ' + nome + ' criado com ' + nomes.length + ' cartas, ainda sem fotos.');
};

PREPARAR.baralho = () => {
  const b = acharBaralho(baralhoAberto);
  if (!b) { voltar(); return; }
  emSequencia = false;
  $('bd-titulo').textContent = b.nome;
  $('bd-resumo').textContent = descreverBaralho(b) + '.' + (b.id === CFG.baralho ? ' É o baralho em uso.' : '');
  $('bd-meu').hidden = !!b.embutido;
  $('bd-embutido').hidden = !b.embutido;
  $('bd-sem-texto-caixa').hidden = !b.temSemTexto;
  $('bd-sem-texto').checked = !!b.temSemTexto && (CFG.semTexto || {})[b.id] !== false;
  $('bd-usar').disabled = b.id === CFG.baralho;
  const semFoto = b.cartas.filter((c) => !temFoto(b, c)).length;
  $('bd-sequencia').disabled = !semFoto;
  $('bd-sozinha').hidden = !!b.embutido;
  $('bd-galeria').disabled = !semFoto;
  const ol = $('bd-cartas');
  ol.innerHTML = '';
  b.cartas.forEach((c, i) => {
    const li = document.createElement('li'), bt = document.createElement('button');
    bt.textContent = (i + 1) + '. ' + c.nome + (b.embutido ? '' : temFoto(b, c) ? ', com foto' : ', sem foto');
    bt.onclick = () => { cartaAberta = i; ir('carta'); };
    li.appendChild(bt); ol.appendChild(li);
  });
};
$('bd-fotos-abrir').onclick = () => {
  const d = $('bd-fotos-dialogo');
  d.onclose = () => { dialogoAberto = null; };
  dialogoAberto = d;
  d.showModal();
  setTimeout(() => $('bd-fotos-dialogo-titulo').focus(), 50);
};
$('bd-fotos-fechar').onclick = () => $('bd-fotos-dialogo').close();
$('bd-acoes-abrir').onclick = () => {
  const d = $('bd-acoes-dialogo');
  d.onclose = () => { dialogoAberto = null; };
  dialogoAberto = d;
  d.showModal();
  setTimeout(() => $('bd-acoes-dialogo-titulo').focus(), 50);
};
$('bd-acoes-fechar').onclick = () => $('bd-acoes-dialogo').close();
$('bd-usar').onclick = () => {
  CFG.baralho = baralhoAberto; salvarCfg();
  PREPARAR.baralho();
  falar('Pronto, as próximas tiragens usam este baralho.');
};
$('so-endireitar').onchange = () => {
  CFG.endireitarFoto = $('so-endireitar').checked; salvarCfg();
  if (A.soloEndireitar) A.soloEndireitar(!!CFG.endireitarFoto);
  falar(CFG.endireitarFoto ? 'O app vai recortar e endireitar a carta.' : 'A foto vai ficar como sair da câmera, sem recorte.');
};
$('so-app-camera').onclick = () => {
  const b = acharBaralho(baralhoAberto);
  if (!b || !b.cartas.some((c) => !temFoto(b, c))) { falar('Todas as cartas deste baralho já têm foto. Para trocar uma, abra a carta e toque em Tirar outra foto.', true); return; }
  $('bd-sequencia').onclick();
};
$('bd-sequencia').onclick = () => {
  const b = acharBaralho(baralhoAberto);
  const i = b.cartas.findIndex((c) => !temFoto(b, c));
  if (i < 0) return;
  emSequencia = true;
  cartaAberta = i;
  ir('carta');
  emSequencia = true;
};
$('bd-galeria').onclick = () => {
  const b = acharBaralho(baralhoAberto);
  const lista = b.cartas.filter((c) => !temFoto(b, c)).map((c) => c.id);
  falar('Escolha as fotos. Elas vão para as ' + lista.length + ' cartas sem foto, na ordem do nome do arquivo.');
  A.escolherFotos(b.id, JSON.stringify(lista));
};
window.fotosProgresso = (n, total) => { if (n % 5 === 0 || n === total) falar('Foto ' + n + ' de ' + total + '.'); };
window.fotosImportadas = (json, erro) => {
  let feitas = [];
  try { feitas = JSON.parse(json); } catch (e) { feitas = []; }
  carregarBaralhos();
  const ok = feitas.filter((f) => !f.erro).length;
  let msg = ok ? ok + (ok === 1 ? ' foto guardada.' : ' fotos guardadas.') : 'Nenhuma foto guardada.';
  if (ok) {
    const b = acharBaralho(baralhoAberto);
    const primeira = feitas.find((f) => !f.erro), ultima = feitas.filter((f) => !f.erro).pop();
    const nome = (f) => { const c = acharCarta(b, f.carta); return c ? c.nome : f.carta; };
    msg += ' A primeira foi para ' + nome(primeira) + (ok > 1 ? ', a última para ' + nome(ultima) : '') + '.';
  }
  const falhas = feitas.filter((f) => f.erro).length;
  if (falhas) msg += ' ' + falhas + ' não abriram.';
  if (erro) msg += ' ' + erro.charAt(0).toUpperCase() + erro.slice(1) + '.';
  falar(msg, true);
  if (telaAtual === 'baralho') PREPARAR.baralho();
  else if (telaAtual === 'carta') PREPARAR.carta();
};
$('bd-renomear').onclick = async () => {
  const b = acharBaralho(baralhoAberto);
  const nome = await perguntar('Novo nome do baralho', { campo: true, rotulo: 'Nome', valor: b.nome, sim: 'Mudar' });
  if (!nome) return;
  b.nome = nome; salvarBaralho(b); PREPARAR.baralho(); falar('Nome mudado.');
};
$('bd-adicionar').onclick = async () => {
  const b = acharBaralho(baralhoAberto);
  const nome = await perguntar('Nome da carta nova', { campo: true, rotulo: 'Nome', valor: 'Carta ' + (b.cartas.length + 1), sim: 'Adicionar' });
  if (!nome) return;
  b.prox = Math.max(b.prox || 1, b.cartas.length + 1);
  let id;
  do { id = 'k' + b.prox++; } while (b.cartas.some((c) => c.id === id));
  b.cartas.push({ id, nome });
  salvarBaralho(b);
  cartaAberta = b.cartas.length - 1;
  ir('carta');
  falar('Carta ' + nome + ' adicionada.');
};
$('bd-mandar').onclick = () => { falar('Preparando o arquivo do baralho.'); A.exportarBaralho(baralhoAberto, 'mandar'); };
$('bd-download').onclick = () => { falar('Preparando o arquivo do baralho.'); A.exportarBaralho(baralhoAberto, 'guardar'); };
window.baralhoExportado = (ok, msg) => { if (!ok) falar('Não consegui: ' + msg, true); else if (msg) falar(msg, true); };
$('bd-apagar').onclick = async () => {
  const b = acharBaralho(baralhoAberto);
  if (!(await perguntar('Apagar o baralho ' + b.nome + ' com todas as fotos? Não dá para desfazer.', { sim: 'Apagar' }))) return;
  $('bd-acoes-dialogo').close(); dialogoAberto = null;
  A.apagarBaralho(b.id);
  localStorage.removeItem('tarot.monte.' + b.id);
  if (CFG.baralho === b.id) { CFG.baralho = 'rws'; salvarCfg(); }
  carregarBaralhos();
  falar('Baralho apagado.');
  voltar();
};
$('bd-restaurar').onclick = async () => {
  if (!(await perguntar('Voltar todos os nomes de ' + acharBaralho(baralhoAberto).nome + ' aos originais?', { sim: 'Voltar' }))) return;
  nomesEmbutidos[baralhoAberto] = {}; guardar('tarot.nomesEmbutidos', nomesEmbutidos);
  carregarBaralhos(); PREPARAR.baralho(); falar('Nomes originais de volta.');
};

$('bd-sem-texto').onchange = () => {
  CFG.semTexto = Object.assign({}, CFG.semTexto, { [baralhoAberto]: $('bd-sem-texto').checked });
  salvarCfg();
  carregarBaralhos();
  falar($('bd-sem-texto').checked ? 'Pronto: as cartas aparecem sem o texto.' : 'Pronto: as cartas aparecem com o texto original.');
};

// ---------------------------------------------------------------- Fotografar sem ajuda
// A câmera (Java, Sozinha) manda window.guiaCarta umas 4 vezes por segundo; aqui viram bipes e falas.
const SOLO = { modo: 'sozinha', ligada: false, ultimaFala: '', falouEm: 0, estado: '', estadoDesde: 0, bipeEm: 0, giro: 0, lanterna: false, esperando: false };

$('bd-sozinha').onclick = () => ir('sozinha');
PREPARAR.sozinha = () => {
  $('so-endireitar').checked = !!CFG.endireitarFoto;
  if (A.soloEndireitar) A.soloEndireitar(!!CFG.endireitarFoto);
  $('so-camera').hidden = false; $('so-confirmar').hidden = true;
  SOLO.esperando = false; SOLO.lanterna = false; $('so-lanterna').textContent = 'Ligar a lanterna';
  resumoSolo();
  falar('Abrindo a câmera.');
  abrirCameraSolo();
  SOLO.ligada = true;
};
function resumoSolo() {
  const b = acharBaralho(baralhoAberto);
  if (!b) return;
  const sem = b.cartas.filter((c) => !temFoto(b, c)).length;
  $('so-resumo').textContent = b.nome + ': ' + b.cartas.length + (b.cartas.length === 1 ? ' carta' : ' cartas') + (b.cartas.length ? ', ' + sem + ' sem foto.' : '.') + (CFG.chave ? '' : ' Sem a chave ID da IA (Ajustes, IA), o app não lê o nome: você escolhe na lista ou escreve.');
}
/** Sem ajuda visual: câmera escondida e foto automática. Visível: a câmera aparece no visor e a foto é no botão. */
function abrirCameraSolo() {
  if (SOLO.modo === 'visivel' && A.soloAbrirModo) A.soloAbrirModo('visivel');
  else A.soloAbrir();
}
function soloSair() {
  document.documentElement.classList.remove('camera-na-tela'); document.body.classList.remove('camera-na-tela');
  if (SOLO.ligada) A.soloFechar();
  SOLO.ligada = false;
}
window.telaApagou = () => { /* o Java já soltou a câmera */ };
window.telaVoltou = () => { if (telaAtual === 'sozinha' && SOLO.ligada && !SOLO.esperando) abrirCameraSolo(); };
window.soloPronta = (erro) => {
  if (erro) { falar(erro, true); return; }
  falar('Câmera pronta. Ponha uma carta na mesa e segure o celular por cima, a uns 30 centímetros.');
};
window.soloErro = (msg) => falar(msg, true);
window.semPermissaoCamera = () => falar('Sem a permissão da câmera não dá para fotografar. Dá para liberar nas configurações do Android, em Apps, Ânima, Permissões.', true);

function bipe(freq, dur, pan, volume) {
  const ac = ctxAudio(); if (!ac) return;
  const t = ac.currentTime, o = ac.createOscillator(), g = ac.createGain();
  o.type = 'sine'; o.frequency.value = freq;
  g.gain.setValueAtTime(0.0001, t); g.gain.exponentialRampToValueAtTime(volume || 0.35, t + 0.01); g.gain.exponentialRampToValueAtTime(0.0001, t + dur);
  let saida = g;
  if (ac.createStereoPanner) { const p = ac.createStereoPanner(); p.pan.value = Math.max(-1, Math.min(1, pan || 0)); g.connect(p); saida = p; }
  o.connect(g); saida.connect(ac.destination); o.start(t); o.stop(t + dur + 0.02);
}
function somFoto() {
  if (!CFG.som) return;
  bipe(880, 0.08, 0, 0.4); setTimeout(() => bipe(1320, 0.14, 0, 0.4), 90);
}

const LADO = { esquerda: 'para a esquerda', direita: 'para a direita', cima: 'para a frente, para longe de você', baixo: 'para trás, para perto de você' };
function falaDoGuia(g) {
  switch (g.estado) {
    case 'nada': return 'Não vejo a carta. Ponha a carta sobre um pano escuro e liso, e o celular por cima dela.';
    case 'longe': return 'Aproxime o celular da carta.';
    case 'perto': return 'Afaste o celular da carta.';
    case 'cortada': return 'A carta está saindo do quadro. Mova o celular ' + (g.lados || []).map((l) => LADO[l]).join(' e ') + '.';
    case 'centro': {
      const partes = [];
      if (Math.abs(g.dx) > 0.26) partes.push(g.dx > 0 ? LADO.direita : LADO.esquerda);
      if (Math.abs(g.dy) > 0.26) partes.push(g.dy > 0 ? LADO.baixo : LADO.cima);
      return 'Mova o celular ' + (partes.join(' e ') || 'um pouco') + '.';
    }
    case 'torta': return 'A carta está torta. Gire a carta para ela ficar reta.';
    case 'ok': return 'Assim. Segure parado.';
    default: return '';
  }
}
window.guiaCarta = (json) => {
  if (telaAtual !== 'sozinha' || SOLO.esperando) return;
  let g; try { g = JSON.parse(json); } catch (e) { return; }
  const agora = Date.now();
  if (g.estado !== SOLO.estado) { SOLO.estado = g.estado; SOLO.estadoDesde = agora; }
  if (g.estado === 'foto') { somFoto(); if (CFG.vibrar) A.vibrar(40); return; }
  // câmera na tela: a moldura fica verde quando a carta está bem; bipes não, e fala só com as dicas ligadas
  const visivel = SOLO.modo === 'visivel';
  if (visivel) { $('so-moldura').classList.toggle('ok', g.estado === 'ok'); if (!$('so-dicas').checked) return; }
  // bipes: do lado para onde mover; agudo e rápido quando está bom
  if (CFG.som && !visivel) {
    if (g.estado === 'ok' && agora - SOLO.bipeEm > 240) { SOLO.bipeEm = agora; bipe(1046, 0.05, 0, 0.25); }
    else if ((g.estado === 'centro' || g.estado === 'cortada') && agora - SOLO.bipeEm > 520) { SOLO.bipeEm = agora; bipe(660, 0.07, (g.dx || 0) * 2.4, 0.3); }
    else if ((g.estado === 'longe' || g.estado === 'perto') && agora - SOLO.bipeEm > 700) { SOLO.bipeEm = agora; bipe(g.estado === 'longe' ? 440 : 330, 0.09, 0, 0.3); }
    else if (g.estado === 'nada' && agora - SOLO.bipeEm > 1600) { SOLO.bipeEm = agora; bipe(220, 0.12, 0, 0.3); }
  }
  // fala: só depois que o estado se firmou um pouco, e sem repetir a mesma frase toda hora
  const frase = falaDoGuia(g);
  const firme = agora - SOLO.estadoDesde > (g.estado === 'ok' ? 200 : 700);
  if (frase && firme && ((frase !== SOLO.ultimaFala && agora - SOLO.falouEm > 1800) || agora - SOLO.falouEm > 6000)) {
    SOLO.ultimaFala = frase; SOLO.falouEm = agora;
    falar(frase);
  }
};
$('so-tirar').onclick = () => { falar('Tirando.'); A.soloTirar(); };
$('so-lanterna').onclick = () => {
  SOLO.lanterna = !SOLO.lanterna;
  if (!A.soloLanterna(SOLO.lanterna)) { SOLO.lanterna = false; falar('Este celular não tem lanterna na câmera de trás.'); return; }
  $('so-lanterna').textContent = SOLO.lanterna ? 'Desligar a lanterna' : 'Ligar a lanterna';
  falar(SOLO.lanterna ? 'Lanterna ligada.' : 'Lanterna desligada.');
};

/** Lista de escolha: cartas do baralho (as sem foto primeiro) e "carta nova". */
function montarListaSolo(escolhida) {
  const b = acharBaralho(baralhoAberto), sel = $('so-lista');
  sel.innerHTML = '';
  const nova = document.createElement('option'); nova.value = '_nova'; nova.textContent = 'Carta nova (escrever o nome)';
  const sem = b.cartas.filter((c) => !temFoto(b, c)), com = b.cartas.filter((c) => temFoto(b, c));
  sem.concat(com).forEach((c) => {
    const o = document.createElement('option'); o.value = c.id;
    o.textContent = c.nome + (temFoto(b, c) ? ' (já tem foto: troca)' : '');
    sel.appendChild(o);
  });
  sel.appendChild(nova);
  sel.value = escolhida || (sem.length ? sem[0].id : '_nova');
  $('so-nome-caixa').hidden = sel.value !== '_nova';
}
$('so-lista').onchange = () => { $('so-nome-caixa').hidden = $('so-lista').value !== '_nova'; };

window.soloFoto = (json) => {
  if (telaAtual !== 'sozinha') return;
  SOLO.esperando = true;
  let info = {}; try { info = JSON.parse(json); } catch (e) { info = {}; }
  SOLO.giro = 0;
  $('so-camera').hidden = true; $('so-confirmar').hidden = false;
  $('so-foto').src = 'solo/foto.jpg?v=' + Date.now();
  $('so-nome').value = '';
  const b = acharBaralho(baralhoAberto);
  montarListaSolo(b.cartas.length ? null : '_nova');
  if (CFG.chave && $('so-ia').checked) {
    $('so-lido').textContent = 'Foto tirada. Lendo a carta...';
    $('so-guardar').disabled = true;
    falar('Foto tirada. Lendo a carta.', true);
    A.lerCarta(CFG.chave, CFG.modelo || 'gemini-4-hydrogen', JSON.stringify(b.cartas.map((c) => c.nome)));
  } else {
    $('so-lido').textContent = 'Foto tirada. Escolha qual carta é, ou escreva o nome.';
    falar('Foto tirada' + (info.endireitada || info.cantos ? '' : ', mas não achei a borda da carta; a foto ficou inteira') + '. Escolha qual carta é na lista, ou escreva o nome.', true);
    setTimeout(() => $('so-lista').focus(), 150);
  }
};
const semAcento = (t) => String(t || '').normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLowerCase().replace(/[^a-z0-9]+/g, ' ').trim();
window.cartaLida = (json, erro) => {
  if (telaAtual !== 'sozinha') return;
  $('so-guardar').disabled = false;
  if (!json) {
    $('so-lido').textContent = 'Não consegui ler a carta: ' + erro + '. Escolha na lista ou escreva o nome.';
    falar('Não consegui ler a carta: ' + erro + '. Escolha na lista ou escreva o nome.', true);
    setTimeout(() => $('so-lista').focus(), 150);
    return;
  }
  let r = {}; try { r = JSON.parse(json); } catch (e) { r = {}; }
  const g = Number(r.giro); SOLO.giro = [0, 90, 180, 270].includes(g) ? g : 0;
  const b = acharBaralho(baralhoAberto);
  const alvo = semAcento(r.lista) || semAcento(r.nome);
  const c = alvo ? b.cartas.find((x) => semAcento(x.nome) === alvo) : null;
  let msg;
  if (c) {
    montarListaSolo(c.id);
    msg = 'É ' + c.nome + (temFoto(b, c) ? ', que já tem foto: guardar troca a foto.' : '.');
  } else {
    montarListaSolo('_nova');
    $('so-nome').value = r.nome || '';
    msg = b.cartas.length ? 'Li ' + (r.nome || 'nada') + ', que não está na lista do baralho. Vai como carta nova, ou escolha na lista.' : 'Li ' + (r.nome || 'nada') + '.';
  }
  if (r.legivel === false || r.problema) msg += ' Atenção: ' + (r.problema || 'a carta não ficou legível') + '. Talvez seja melhor tirar de novo.';
  else msg += ' Toque em Guardar para confirmar.';
  $('so-lido').textContent = msg;
  falar(msg, true);
  setTimeout(() => $('so-guardar').focus(), 200);
};
$('so-guardar').onclick = () => {
  const b = acharBaralho(baralhoAberto);
  let id = $('so-lista').value;
  if (id === '_nova') {
    const nome = $('so-nome').value.trim();
    if (!nome) { falar('Escreva o nome da carta nova.', true); $('so-nome').focus(); return; }
    b.prox = Math.max(b.prox || 1, b.cartas.length + 1);
    do { id = 'k' + b.prox++; } while (b.cartas.some((c) => c.id === id));
    b.cartas.push({ id, nome });
    if (!salvarBaralho(b)) return;
  }
  $('so-guardar').disabled = true;
  A.guardarSolo(b.id, id, SOLO.giro);
};
$('so-guardar-editar').onclick = () => { SOLO.editarDepois = true; $('so-guardar').onclick(); };
function soloGuardada(baralhoId, cartaId, infoJson, erro) {
  $('so-guardar').disabled = false;
  if (!infoJson) { SOLO.editarDepois = false; falar('Não consegui guardar: ' + erro, true); return; }
  let info = {}; try { info = JSON.parse(infoJson); } catch (e) { info = {}; }
  carregarBaralhos();
  const b = acharBaralho(baralhoId), c = acharCarta(b, cartaId);
  guardarInfoDaFoto(b, c, info);
  if (SOLO.editarDepois) {
    SOLO.editarDepois = false;
    SOLO.esperando = false;
    $('so-confirmar').hidden = true; $('so-camera').hidden = false;
    cartaAberta = b.cartas.findIndex((x) => x.id === cartaId);
    ir('carta');
    falar('Guardei ' + (c ? c.nome : 'a carta') + '. Editar a foto: as opções estão nesta tela. Para voltar à câmera, use Voltar.', true);
    return;
  }
  const sem = b.cartas.filter((x) => !temFoto(b, x)).length;
  falar('Guardei ' + (c ? c.nome : 'a carta') + '. ' + (b.cartas.length ? (sem ? 'Faltam ' + sem + ' sem foto. ' : 'Todas as cartas têm foto. ') : '') + 'Pode inserir a próxima carta.', true);
  voltarACamera();
}
function voltarACamera() {
  SOLO.esperando = false; SOLO.estado = ''; SOLO.ultimaFala = '';
  $('so-confirmar').hidden = true; $('so-camera').hidden = false;
  resumoSolo();
  A.soloContinuar();
  setTimeout(() => $('so-tirar').focus(), 150);
}
$('so-de-novo').onclick = () => { falar('Pode ajeitar a carta.'); voltarACamera(); };

// ---------------------------------------------------------------- Uma carta do baralho
let ctEditando = null; // a carta que está nos campos da tela Carta (muda antes de o campo perder o foco)
PREPARAR.carta = () => {
  const b = acharBaralho(baralhoAberto);
  if (!b || !b.cartas[cartaAberta]) { voltar(); return; }
  const c = b.cartas[cartaAberta];
  $('ct-titulo').textContent = (emSequencia ? 'Foto da carta ' : 'Carta ') + (cartaAberta + 1) + ' de ' + b.cartas.length + ': ' + c.nome;
  $('ct-nome').value = c.nome;
  $('ct-descricao').value = c.descricao || '';
  $('ct-descricao-bloco').hidden = !!b.embutido;
  ctEditando = { b: b.id, c: c.id };
  const tem = temFoto(b, c);
  const semFotoRestantes = b.cartas.filter((x) => !temFoto(b, x)).length;
  $('ct-estado').textContent = b.embutido ? '' : (tem ? 'Tem foto.' : 'Ainda sem foto.') + (semFotoRestantes ? ' Faltam fotos em ' + semFotoRestantes + (semFotoRestantes === 1 ? ' carta.' : ' cartas.') : ' Todas as cartas têm foto.');
  const im = $('ct-foto');
  if (tem) { im.src = urlCarta(b, c); im.alt = 'Foto de ' + c.nome; im.hidden = false; } else { im.hidden = true; im.removeAttribute('src'); }
  $('ct-fotos').hidden = !!b.embutido;
  $('ct-ordem').hidden = !!b.embutido;
  $('ct-ajustes').hidden = !tem;
  $('ct-anterior').disabled = cartaAberta === 0;
  $('ct-proxima').disabled = cartaAberta === b.cartas.length - 1;
  $('ct-proxima-sem').hidden = !!b.embutido || !semFotoRestantes;
  $('ct-subir').disabled = cartaAberta === 0;
  $('ct-descer').disabled = cartaAberta === b.cartas.length - 1;
  const aj = c.ajuste || {};
  const corte = aj.corte || {};
  ['e', 'd', 'c', 'b'].forEach((k) => { $('ct-c-' + k).value = corte[k] || 0; $('ct-v-' + k).textContent = corte[k] || 0; valorFalado('ct-c-' + k, porCento); });
  $('ct-folga').value = String(aj.folga === undefined ? 3.5 : aj.folga);
  if (!$('ct-folga').value) $('ct-folga').value = '3.5';
  $('ct-brilho').value = String(aj.brilho || 0); if (!$('ct-brilho').value) $('ct-brilho').value = '0';
  $('ct-contraste').value = String(aj.contraste || 0); if (!$('ct-contraste').value) $('ct-contraste').value = '0';
  $('ct-conferir').hidden = !CFG.chave;
  $('ct-foto-info').textContent = !tem ? '' : (aj.inteira ? 'Agora: a foto inteira, sem corte.' : aj.cantos ? 'Agora: a carta endireitada, com folga em volta.' : 'Agora: a foto como foi tirada.')
    + (c.tamanhoFoto ? ' A foto pronta tem ' + c.tamanhoFoto + ' pontos.' : '');
  $('ct-tirar').textContent = tem ? 'Tirar outra foto desta carta' : 'Tirar foto desta carta';
};
function cartaAtual() { const b = acharBaralho(baralhoAberto); return b && b.cartas[cartaAberta]; }
function irParaCarta(i) { cartaAberta = i; ir('carta', true); }

/** Guarda o nome e a descrição que estão nos campos. Devolve true se algo mudou. Também roda ao sair da tela. */
function salvarCamposCarta() {
  if (!ctEditando) return false;
  const b = acharBaralho(ctEditando.b), c = b && acharCarta(b, ctEditando.c);
  if (!c) return false;
  let mudou = false;
  const nome = $('ct-nome').value.trim();
  if (nome && nome !== c.nome) {
    c.nome = nome; mudou = true;
    if (b.embutido) { (nomesEmbutidos[b.id] = nomesEmbutidos[b.id] || {})[c.id] = nome; guardar('tarot.nomesEmbutidos', nomesEmbutidos); }
  }
  if (!b.embutido) {
    const desc = $('ct-descricao').value.trim();
    if (desc !== (c.descricao || '')) { if (desc) c.descricao = desc; else delete c.descricao; mudou = true; }
  }
  if (mudou && !b.embutido) salvarBaralho(b);
  return mudou;
}
$('ct-nome').onchange = () => {
  const c = cartaAtual(), b = acharBaralho(baralhoAberto);
  if (!$('ct-nome').value.trim()) { $('ct-nome').value = c.nome; return; }
  salvarCamposCarta();
  $('ct-titulo').textContent = 'Carta ' + (cartaAberta + 1) + ' de ' + b.cartas.length + ': ' + c.nome;
  falar('Nome guardado.');
};
$('ct-descricao').onchange = () => { if (salvarCamposCarta()) falar($('ct-descricao').value.trim() ? 'Descrição guardada.' : 'Descrição apagada.'); };
$('ct-tirar').onclick = () => { falar('Abrindo a câmera.'); A.fotografar(baralhoAberto, cartaAtual().id); };
$('ct-galeria').onclick = () => { falar('Escolha uma foto.'); A.escolherFotos(baralhoAberto, JSON.stringify([cartaAtual().id])); };
window.fotoPronta = (baralhoId, cartaId, infoJson, erro) => {
  if (telaAtual === 'sozinha') { soloGuardada(baralhoId, cartaId, infoJson, erro); return; }
  if (!infoJson) { if (erro !== 'cancelada') falar('Não consegui guardar a foto: ' + erro, true); else falar('Foto cancelada.'); return; }
  let info = {};
  try { info = JSON.parse(infoJson); } catch (e) { info = {}; }
  carregarBaralhos();
  const b = acharBaralho(baralhoId);
  const c = acharCarta(b, cartaId);
  guardarInfoDaFoto(b, c, info);
  if (editando) { info.editada = true; editando = false; }
  let msg = 'Foto de ' + (c ? c.nome : 'carta') + ' guardada.';
  if (info.editada) msg = 'Pronto: foto de ' + (c ? c.nome : 'carta') + ' editada.';
  if (info.auto === true) msg = 'Achei a carta e endireitei, com folga em volta. Se quiser, confira com a IA.';
  if (info.auto === false) msg = 'Não achei a borda da carta na foto. A foto ficou inteira, só com o giro.';
  if (info.w && info.h && info.w > info.h * 1.15) msg += ' A foto está deitada: talvez precise girar.';
  if (emSequencia && b && telaAtual === 'carta' && info.auto === undefined) {
    const prox = b.cartas.findIndex((x) => !temFoto(b, x));
    if (prox >= 0) {
      irParaCarta(prox);
      falar(msg + ' Próxima: ' + b.cartas[prox].nome + '.', true);
      setTimeout(() => $('ct-tirar').focus(), 150);
      return;
    }
    emSequencia = false;
    msg += ' Todas as cartas têm foto agora.';
  }
  if (telaAtual === 'carta') PREPARAR.carta();
  falar(msg, true);
};
/** Guarda no baralho o que a foto nova trouxe: os cantos achados (para editar depois sem perder nada) e o tamanho. */
function guardarInfoDaFoto(b, c, info) {
  if (!b || !c || b.embutido) return;
  let mudou = false;
  if (info.solo) { c.ajuste = { giro: SOLO.giro || 0, corte: { e: 0, d: 0, c: 0, b: 0 }, folga: info.folga === undefined ? 3.5 : info.folga }; if (info.cantos) c.ajuste.cantos = info.cantos; if (info.inteira) c.ajuste.inteira = true; c.ajusteTirada = JSON.parse(JSON.stringify(c.ajuste)); mudou = true; }
  else if (info.cantos && c.ajuste) { c.ajuste.cantos = info.cantos; c.ajuste.auto = false; mudou = true; }
  else if (info.auto === false && c.ajuste) { c.ajuste.auto = false; c.ajuste.inteira = true; mudou = true; }
  if (info.w && info.h) { c.tamanhoFoto = info.w + ' por ' + info.h; mudou = true; }
  if (mudou) salvarBaralho(b);
}
function ajustar(mudar) {
  const b = acharBaralho(baralhoAberto), c = cartaAtual();
  const aj = Object.assign({ giro: 0, corte: { e: 0, d: 0, c: 0, b: 0 } }, c.ajuste || {});
  mudar(aj);
  c.ajuste = aj;
  salvarBaralho(b);
  editando = true;
  A.ajustarFoto(b.id, c.id, JSON.stringify(aj));
}
let editando = false;
$('ct-inteira').onclick = () => { emSequencia = false; ajustar((a) => { a.inteira = true; a.auto = false; a.corte = { e: 0, d: 0, c: 0, b: 0 }; }); falar('Usando a foto inteira.'); };
$('ct-folga').onchange = () => {
  const c = cartaAtual();
  if (!c.ajuste || !c.ajuste.cantos) { falar('Esta foto ainda não tem a carta achada. Use antes o botão Achar a carta na foto e endireitar.', true); return; }
  emSequencia = false; ajustar((a) => { a.folga = +$('ct-folga').value; a.inteira = false; }); falar('Mudando a folga.');
};
$('ct-ajustes-abrir').onclick = () => {
  const d = $('ct-ajustes-dialogo');
  d.onclose = () => { dialogoAberto = null; };
  dialogoAberto = d;
  d.showModal();
  setTimeout(() => $('ct-ajustes-dialogo-titulo').focus(), 50);
};
$('ct-ajustes-fechar').onclick = () => $('ct-ajustes-dialogo').close();
$('ct-brilho').onchange = () => { emSequencia = false; ajustar((a) => { a.brilho = +$('ct-brilho').value; }); falar('Mudando o brilho.'); };
$('ct-contraste').onchange = () => { emSequencia = false; ajustar((a) => { a.contraste = +$('ct-contraste').value; }); falar('Mudando o contraste.'); };
$('ct-conferir').onclick = () => {
  const b = acharBaralho(baralhoAberto), c = cartaAtual();
  if (!CFG.chave) { falar('Para conferir, ponha a chave em Ajustes, IA.', true); return; }
  $('ct-conferir').disabled = true;
  falar('Mandando a foto para a IA conferir.');
  A.conferirFoto(b.id, c.id, CFG.chave, CFG.modelo || 'gemini-4-hydrogen');
};
window.fotoConferida = (json, erro) => {
  $('ct-conferir').disabled = false;
  if (!json) { falar('Não consegui conferir: ' + erro, true); return; }
  let r = {}; try { r = JSON.parse(json); } catch (e) { r = {}; }
  let msg = r.inteira ? 'A carta está inteira na foto.' : 'A IA acha que falta um pedaço da carta' + (r.cortado ? ': ' + r.cortado : '') + '.';
  if (r.problema) msg += ' ' + r.problema + '.';
  if (r.descricao) msg += ' ' + r.descricao;
  if (!r.inteira) msg += ' Experimente mais folga em volta, ou usar a foto inteira.';
  $('ct-foto-info').textContent = msg;
  falar(msg, true);
};
$('ct-girar-e').onclick = () => { emSequencia = false; ajustar((a) => { a.giro = (a.giro + 270) % 360; }); falar('Girando.'); };
$('ct-girar-d').onclick = () => { emSequencia = false; ajustar((a) => { a.giro = (a.giro + 90) % 360; }); falar('Girando.'); };
$('ct-auto').onclick = () => { emSequencia = false; ajustar((a) => { a.auto = true; a.inteira = false; a.corte = { e: 0, d: 0, c: 0, b: 0 }; }); falar('Procurando a carta na foto.'); };
['e', 'd', 'c', 'b'].forEach((k) => { $('ct-c-' + k).oninput = () => { $('ct-v-' + k).textContent = $('ct-c-' + k).value; valorFalado('ct-c-' + k, porCento); }; });
$('ct-aplicar').onclick = () => {
  emSequencia = false;
  ajustar((a) => { a.auto = false; a.corte = { e: +$('ct-c-e').value, d: +$('ct-c-d').value, c: +$('ct-c-c').value, b: +$('ct-c-b').value }; });
  falar('Cortando.');
};
$('ct-original').onclick = () => {
  emSequencia = false;
  const t = (cartaAtual() || {}).ajusteTirada;
  ajustar((a) => {
    for (const k of Object.keys(a)) delete a[k];
    Object.assign(a, t ? JSON.parse(JSON.stringify(t)) : { giro: 0, auto: false, corte: { e: 0, d: 0, c: 0, b: 0 } });
  });
  falar('Voltando ao jeito que foi tirada.');
};
$('ct-sem-foto').onclick = async () => {
  const b = acharBaralho(baralhoAberto), c = cartaAtual();
  if (!(await perguntar('Apagar a foto de ' + c.nome + '?', { sim: 'Apagar' }))) return;
  $('ct-ajustes-dialogo').close(); dialogoAberto = null;
  A.apagarFoto(b.id, c.id);
  delete c.ajuste; salvarBaralho(b);
  carregarBaralhos(); PREPARAR.carta(); falar('Foto apagada.');
};
$('ct-anterior').onclick = () => { emSequencia = false; irParaCarta(cartaAberta - 1); };
$('ct-proxima').onclick = () => { emSequencia = false; irParaCarta(cartaAberta + 1); };
$('ct-proxima-sem').onclick = () => {
  const b = acharBaralho(baralhoAberto);
  let i = b.cartas.findIndex((x, k) => k > cartaAberta && !temFoto(b, x));
  if (i < 0) i = b.cartas.findIndex((x) => !temFoto(b, x));
  if (i >= 0) irParaCarta(i);
};
function moverCarta(d) {
  const b = acharBaralho(baralhoAberto), i = cartaAberta, j = i + d;
  if (j < 0 || j >= b.cartas.length) return;
  [b.cartas[i], b.cartas[j]] = [b.cartas[j], b.cartas[i]];
  salvarBaralho(b);
  cartaAberta = j;
  PREPARAR.carta();
  falar('Agora é a carta ' + (j + 1) + '.');
}
$('ct-subir').onclick = () => moverCarta(-1);
$('ct-descer').onclick = () => moverCarta(1);
$('ct-apagar').onclick = async () => {
  const b = acharBaralho(baralhoAberto), c = cartaAtual();
  if (!(await perguntar('Tirar a carta ' + c.nome + ' do baralho, com a foto?', { sim: 'Tirar' }))) return;
  A.apagarFoto(b.id, c.id);
  b.cartas.splice(cartaAberta, 1);
  salvarBaralho(b);
  carregarBaralhos();
  falar(c.nome + ' saiu do baralho.');
  voltar();
};

// ---------------------------------------------------------------- Ajustes
const CAMPOS_CFG = { 'cf-marca': 'marcaDagua', 'cf-chave': 'chave', 'cf-modelo': 'modelo', 'cf-fundo': 'fundo', 'cf-tamanho': 'tamanho', 'cf-assinatura': 'assinatura' };
CAMPOS_CFG['cf-som-cartas'] = 'somCartas';
const MARCAS_CFG = { 'cf-nomes': 'nomes', 'cf-numeros': 'numeros', 'cf-titulo': 'titulo', 'cf-data': 'data', 'cf-som': 'som', 'cf-vibrar': 'vibrar', 'cf-descricao': 'descricaoCartas' };
PREPARAR.ajustes = () => {
  Object.entries(CAMPOS_CFG).forEach(([id, k]) => { $(id).value = CFG[k]; });
  Object.entries(MARCAS_CFG).forEach(([id, k]) => { $(id).checked = !!CFG[k]; });
};
Object.entries(CAMPOS_CFG).forEach(([id, k]) => { $(id).onchange = () => { CFG[k] = $(id).value; salvarCfg(); }; });
Object.entries(MARCAS_CFG).forEach(([id, k]) => { $(id).onchange = () => { CFG[k] = $(id).checked; salvarCfg(); }; });

$('cf-colar').onclick = () => {
  const t = (A.colar ? A.colar() : '').trim();
  if (!t) { falar('Não há nada copiado.', true); return; }
  CFG.chave = t; salvarCfg(); $('cf-chave').value = t;
  falar('Chave colada, com ' + t.length + ' letras.');
};

$('cf-obter-chave').onclick = () => {
  falar('Abrindo o Google AI Studio no navegador. Depois de copiar a chave, volte e toque em Colar a chave.', true);
  setTimeout(() => { location.href = 'https://aistudio.google.com/apikey'; }, 900);
};

PREPARAR.como = () => { $('como-versao').textContent = 'Versão ' + A.versao() + '.'; };

// ---------------------------------------------------------------- Começo
carregarBaralhos();
ir('inicio', true);
