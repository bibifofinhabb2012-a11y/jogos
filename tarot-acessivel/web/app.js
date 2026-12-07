// Tarot Acessível: tudo da página. Fonte da verdade da interface.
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
    ajustarFoto: (id, c, aj) => setTimeout(() => window.fotoPronta(id, c, JSON.stringify({ w: 600, h: 1000, v: Date.now(), auto: JSON.parse(aj).auto ? true : undefined }), ''), 30),
    exportarBaralho: (id, modo) => setTimeout(() => window.baralhoExportado(true, modo === 'guardar' ? 'Guardei na pasta Download.' : ''), 30),
    importarBaralho: () => setTimeout(() => window.baralhoImportado('', 'cancelado'), 30),
    temAcelerometro: () => true,
    sacudirLigar: () => {}, sacudirDesligar: () => {},
    vibrar: () => { window.__teste.vibrou++; },
    mandarImagem: (b64, texto, nome) => window.__teste.mandadas.push({ tamanho: b64.length, texto, nome, b64 }),
    guardarImagem: (b64, nome) => { window.__teste.guardadas.push({ tamanho: b64.length, nome }); setTimeout(() => window.imagemGuardada(true, 'Guardei na galeria.'), 30); },
    soloAbrir: () => { window.__teste.solo = 'aberta'; setTimeout(() => window.soloPronta(''), 30); },
    soloFechar: () => { window.__teste.solo = 'fechada'; },
    soloContinuar: () => { window.__teste.solo = 'continuar'; },
    soloTirar: () => setTimeout(() => { window.guiaCarta('{"estado":"foto"}'); window.soloFoto('{"w":600,"h":1000,"endireitada":true}'); }, 30),
    soloLanterna: () => true,
    lerCarta: (chave, modelo, nomes) => { window.__teste.lida = { chave, modelo, nomes: JSON.parse(nomes) }; setTimeout(() => window.cartaLida(window.__teste.respostaGemini || '{"nome":"O Louco","lista":"","giro":90,"legivel":true,"problema":""}', ''), 30); },
    guardarSolo: (id, c, giro) => setTimeout(() => { const o = ler(); o[id].fotos[c] = { v: Date.now(), w: 600, h: 1000 }; gravar(o); window.__teste.giro = giro; window.fotoPronta(id, c, JSON.stringify({ w: 600, h: 1000, v: Date.now(), solo: true }), ''); }, 30),
    colar: () => 'AIzaTESTE123'
  };
})();

// ---------------------------------------------------------------- Guardados
const guardado = (chave, padrao) => { try { const v = JSON.parse(localStorage.getItem(chave)); return v == null ? padrao : v; } catch (e) { return padrao; } };
const guardar = (chave, v) => localStorage.setItem(chave, JSON.stringify(v));

const CFG = Object.assign({
  fundo: 'escuro', nomes: true, numeros: true, titulo: true, data: true, assinatura: '', tamanho: '320',
  sensib: '2', som: true, vibrar: true, falarSacudidas: false, legenda: true, invertidas: false,
  semTexto: { lenormand: true }, chave: '', modelo: 'gemini-4-hydrogen',
  baralho: 'rws', tiragem: 'tres', livreQtd: 6, livrePorLinha: 6
}, guardado('tarot.cfg', {}));
const salvarCfg = () => guardar('tarot.cfg', CFG);

// nomes mudados nos baralhos que vêm no app: {baralho: {carta: nome}} (a 1.0 guardava só os do Rider-Waite-Smith)
let nomesEmbutidos = guardado('tarot.nomesEmbutidos', null) || { rws: guardado('tarot.nomesRWS', {}) };
let minhasTiragens = guardado('tarot.minhasTiragens', []);
let historico = guardado('tarot.historico', []);
let leitura = guardado('tarot.leitura', null); // a tiragem em andamento

// ---------------------------------------------------------------- Falar
let avisoRelogio = 0;
function falar(texto, urgente) {
  const r = urgente ? $('alerta') : $('avisos');
  r.textContent = '';
  // pequena espera para o leitor de tela perceber a mudança mesmo com o mesmo texto
  setTimeout(() => { r.textContent = texto; }, 60);
  if (!urgente) { clearTimeout(avisoRelogio); avisoRelogio = setTimeout(() => { if (r.textContent === texto) r.textContent = ''; }, 9000); }
}
window.aviso = (t) => falar(t);

// ---------------------------------------------------------------- Diálogo (prompt e confirm não funcionam na WebView)
function perguntar(texto, opcoes) {
  opcoes = opcoes || {};
  return new Promise((resolver) => {
    const d = $('dialogo');
    $('dlg-texto').textContent = texto;
    $('dlg-campo-caixa').hidden = !opcoes.campo;
    $('dlg-rotulo').textContent = opcoes.rotulo || 'Texto';
    $('dlg-campo').value = opcoes.valor || '';
    $('dlg-sim').textContent = opcoes.sim || 'Confirmar';
    $('dlg-nao').textContent = opcoes.nao || 'Cancelar';
    d.returnValue = '';
    d.onclose = () => {
      dialogoAberto = null;
      if (d.returnValue !== 'sim') resolver(null);
      else resolver(opcoes.campo ? $('dlg-campo').value.trim() : true);
    };
    dialogoAberto = d;
    d.showModal();
    setTimeout(() => (opcoes.campo ? $('dlg-campo') : $('dlg-texto')).focus(), 50);
    if (!opcoes.campo) { $('dlg-texto').tabIndex = -1; }
  });
}
let dialogoAberto = null;

// ---------------------------------------------------------------- Telas
let telaAtual = 'inicio';
const pilha = [];
function ir(nome, semPilha) {
  if (telaAtual === 'sozinha' && nome !== 'sozinha') soloSair();
  if (telaAtual === 'embaralhar' && nome !== 'embaralhar') { pararSensor(); if (monte && baralhoDoMonte) salvarMonte(baralhoDoMonte, monte); }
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

function urlCarta(b, c) {
  if (!b || !c) return '';
  if (b.embutido) return b.pasta + '/' + c.id + '.jpg';
  const f = b.fotos && b.fotos[c.id];
  return f ? 'meus/' + b.id + '/' + c.id + '.jpg?v=' + f.v : '';
}
const temFoto = (b, c) => b.embutido || !!(b.fotos && b.fotos[c.id]);

function salvarBaralho(b) {
  if (b.embutido) return true;
  const dados = { nome: b.nome, criado: b.criado, prox: b.prox, cartas: b.cartas.map((c) => ({ id: c.id, nome: c.nome, ajuste: c.ajuste })) };
  const ok = A.salvarBaralho(b.id, JSON.stringify(dados));
  if (!ok) falar('Não consegui guardar o baralho.', true);
  return ok;
}

function descreverBaralho(b) {
  const n = b.cartas.length;
  if (b.embutido) return b.nome + ', ' + n + ' cartas, vem com o app';
  const f = b.cartas.filter((c) => temFoto(b, c)).length;
  return b.nome + ', ' + n + (n === 1 ? ' carta' : ' cartas') + ', ' + (f === n ? 'todas com foto' : f + ' com foto');
}

// ---------------------------------------------------------------- Monte (a ordem das cartas de cada baralho, guardada entre tiragens)
function monteDe(b) {
  const g = guardado('tarot.monte.' + b.id, null);
  const ids = b.cartas.map((c) => c.id);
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

// ---------------------------------------------------------------- Sons (feitos na hora, sem arquivos)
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
/** Cartas batendo umas nas outras, mais longo e mais forte quanto maior a sacudida. */
function somEmbaralhar(forca) {
  if (!CFG.som) return;
  const ac = ctxAudio(); if (!ac) return;
  const agora = ac.currentTime, dur = 0.18 + Math.min(0.35, forca / 60);
  const fonte = ac.createBufferSource(); fonte.buffer = ruido(ac, dur);
  const filtro = ac.createBiquadFilter(); filtro.type = 'bandpass'; filtro.frequency.value = 2600 + Math.random() * 1600; filtro.Q.value = 0.9;
  const g = ac.createGain(); g.gain.value = 0;
  // estalos: cada carta caindo
  const estalos = Math.round(8 + forca);
  for (let i = 0; i < estalos; i++) {
    const t = agora + (i / estalos) * dur * (0.8 + Math.random() * 0.2);
    const v = 0.25 + 0.35 * Math.random();
    g.gain.setValueAtTime(0, t); g.gain.linearRampToValueAtTime(v, t + 0.002); g.gain.exponentialRampToValueAtTime(0.01, t + 0.012);
  }
  fonte.connect(filtro); filtro.connect(g); g.connect(ac.destination);
  fonte.start(agora); fonte.stop(agora + dur + 0.05);
}
/** Monte batido na mesa (travar). */
function somBater() {
  if (!CFG.som) return;
  const ac = ctxAudio(); if (!ac) return;
  const t = ac.currentTime;
  for (const atraso of [0, 0.09]) {
    const o = ac.createOscillator(), g = ac.createGain();
    o.type = 'sine'; o.frequency.setValueAtTime(180, t + atraso); o.frequency.exponentialRampToValueAtTime(60, t + atraso + 0.12);
    g.gain.setValueAtTime(0.7, t + atraso); g.gain.exponentialRampToValueAtTime(0.001, t + atraso + 0.15);
    o.connect(g); g.connect(ac.destination); o.start(t + atraso); o.stop(t + atraso + 0.16);
  }
}
/** Carta deslizando para a mesa. */
function somTirar() {
  if (!CFG.som) return;
  const ac = ctxAudio(); if (!ac) return;
  const t = ac.currentTime, dur = 0.22;
  const f = ac.createBufferSource(); f.buffer = ruido(ac, dur);
  const filtro = ac.createBiquadFilter(); filtro.type = 'bandpass'; filtro.Q.value = 1.2;
  filtro.frequency.setValueAtTime(1200, t); filtro.frequency.exponentialRampToValueAtTime(4200, t + dur);
  const g = ac.createGain(); g.gain.setValueAtTime(0.001, t); g.gain.exponentialRampToValueAtTime(0.5, t + 0.05); g.gain.exponentialRampToValueAtTime(0.001, t + dur);
  f.connect(filtro); filtro.connect(g); g.connect(ac.destination); f.start(t); f.stop(t + dur);
}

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
$('b-baralhos').onclick = () => ir('baralhos');
$('b-ajustes').onclick = () => ir('ajustes');
$('b-como').onclick = () => ir('como');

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
  st.value = todasTiragens().some((t) => t.id === CFG.tiragem) ? CFG.tiragem : 'tres';
  $('e-qtd').value = CFG.livreQtd; $('e-porlinha').value = CFG.livrePorLinha;
  $('e-invertidas').checked = !!CFG.invertidas;
  $('e-cliente').value = '';
  atualizarEscolha();
};
function atualizarEscolha() {
  const t = todasTiragens().find((x) => x.id === $('e-tiragem').value) || TIRAGENS[1];
  $('e-livre').hidden = !t.livre;
  $('e-apagar-minha').hidden = !t.minha;
  const b = acharBaralho($('e-baralho').value);
  let ex = t.explica || '';
  const n = t.livre ? Number($('e-qtd').value) : t.pos.length;
  if (b && n > b.cartas.length) ex += ' Atenção: este baralho tem só ' + b.cartas.length + ' cartas.';
  $('e-explica').textContent = ex;
}
$('e-tiragem').onchange = () => { CFG.tiragem = $('e-tiragem').value; salvarCfg(); atualizarEscolha(); };
$('e-baralho').onchange = () => { CFG.baralho = $('e-baralho').value; salvarCfg(); atualizarEscolha(); };
$('e-qtd').onchange = atualizarEscolha;
$('e-invertidas').onchange = () => { CFG.invertidas = $('e-invertidas').checked; salvarCfg(); };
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
  CFG.tiragem = 'tres'; salvarCfg(); PREPARAR.escolha(); falar('Apagada.'); $('e-tiragem').focus();
};

function montarTiragem() {
  const t = todasTiragens().find((x) => x.id === $('e-tiragem').value) || TIRAGENS[1];
  if (t.livre) {
    const qtd = Math.max(1, Math.min(200, Math.round(Number($('e-qtd').value) || 1)));
    const porLinha = Math.max(1, Math.min(12, Math.round(Number($('e-porlinha').value) || qtd)));
    CFG.livreQtd = qtd; CFG.livrePorLinha = porLinha; salvarCfg();
    const nome = $('e-nome-livre').value.trim();
    return { id: 'livre', nome: nome || (qtd === 1 ? 'Uma carta' : qtd + ' cartas'), pos: emGrade(qtd, porLinha) };
  }
  return { id: t.id, nome: t.titulo || t.nome, pos: t.pos.map((p) => Object.assign({}, p)), explica: t.explica };
}

$('e-ir').onclick = () => {
  const b = acharBaralho($('e-baralho').value);
  if (!b) return;
  const t = montarTiragem();
  if (!b.cartas.length) { falar('Este baralho não tem cartas.', true); return; }
  if (t.pos.length > b.cartas.length) { falar('Esta tiragem pede ' + t.pos.length + ' cartas e o baralho tem ' + b.cartas.length + '.', true); return; }
  novaLeitura(b, t, $('e-cliente').value.trim(), $('e-invertidas').checked);
  ir('embaralhar');
};

// ---------------------------------------------------------------- Leitura (tiragem em andamento)
function novaLeitura(b, tiragem, cliente, invertidas) {
  leitura = {
    id: 't' + Date.now().toString(36), data: Date.now(), cliente, baralhoId: b.id, baralhoNome: b.nome,
    tiragem: { id: tiragem.id, nome: tiragem.nome, pos: tiragem.pos, explica: tiragem.explica || '' },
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
let monte = null, baralhoDoMonte = null, sensorLigado = false, ultimaFalaContagem = 0;

PREPARAR.embaralhar = () => {
  baralhoDoMonte = acharBaralho(leitura.baralhoId);
  monte = monteDe(baralhoDoMonte);
  leitura.embaralhadas = 0; leitura.travado = false;
  $('emb-contador').textContent = '0';
  mostrarEstadoEmbaralhar();
  const temSensor = A.temAcelerometro();
  $('emb-instrucao').textContent = temSensor
    ? 'Sacuda o celular para embaralhar as ' + monte.ordem.length + ' cartas de ' + baralhoDoMonte.nome + '. Cada sacudida mexe o monte. Quando quiser, toque em Parar de embaralhar.'
    : 'Este celular não tem o sensor de movimento. Toque em Embaralhar sem sacudir quantas vezes quiser e depois em Parar de embaralhar.';
  ligarSensor();
};
function mostrarEstadoEmbaralhar() {
  $('emb-mexendo').hidden = leitura.travado;
  $('emb-parado').hidden = !leitura.travado;
}
function ligarSensor() {
  if (sensorLigado) return;
  sensorLigado = true;
  A.sacudirLigar(Number(CFG.sensib) || 2);
}
function pararSensor() {
  if (!sensorLigado) return;
  sensorLigado = false;
  A.sacudirDesligar();
}
function embaralharUmaVez(forca) {
  if (!monte || leitura.travado) return;
  const vezes = forca >= 14 ? 3 : forca >= 8 ? 2 : 1;
  for (let i = 0; i < vezes; i++) riffle(monte, leitura.invertidas && moeda());
  if (moeda()) overhand(monte);
  leitura.embaralhadas++;
  $('emb-contador').textContent = String(leitura.embaralhadas);
  const v = $('monte-visual');
  v.classList.add('mexendo'); setTimeout(() => v.classList.remove('mexendo'), 110);
  somEmbaralhar(forca);
  if (CFG.vibrar) A.vibrar(Math.round(12 + Math.min(30, forca)));
  if (CFG.falarSacudidas && leitura.embaralhadas % 10 === 0 && leitura.embaralhadas !== ultimaFalaContagem) {
    ultimaFalaContagem = leitura.embaralhadas;
    falar(leitura.embaralhadas + ' vezes');
  }
}
window.sacudida = (forca) => { if (telaAtual === 'embaralhar') embaralharUmaVez(Number(forca) || 5); };
$('emb-uma').onclick = () => embaralharUmaVez(6 + aleatorio(8));
$('emb-parar').onclick = () => {
  leitura.travado = true;
  pararSensor();
  salvarMonte(baralhoDoMonte, monte);
  guardar('tarot.leitura', leitura);
  somBater();
  if (CFG.vibrar) A.vibrar(60);
  mostrarEstadoEmbaralhar();
  const n = leitura.embaralhadas;
  falar('Monte travado. ' + (n === 0 ? 'Ainda não foi embaralhado.' : 'Embaralhado ' + n + (n === 1 ? ' vez.' : ' vezes.')), true);
  setTimeout(() => $('emb-mesa').focus(), 120);
};
$('emb-de-novo').onclick = () => {
  leitura.travado = false;
  mostrarEstadoEmbaralhar();
  ligarSensor();
  falar('Pode sacudir de novo.');
  setTimeout(() => $('emb-parar').focus(), 120);
};
$('emb-cortar').onclick = () => {
  const p = cortar(monte);
  salvarMonte(baralhoDoMonte, monte);
  somEmbaralhar(3);
  falar('Monte cortado: ' + p + ' cartas de cima foram para baixo.');
};
$('emb-mesa').onclick = () => { abrirMesa(leitura, false); };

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
  const naMesa = new Set(l.cartas.filter(Boolean).map((c) => c.id));
  m.ordem = m.ordem.filter((id) => !naMesa.has(id));
  return m;
}

function nomeCartaNaMesa(c) { return c ? c.nome + (c.inv ? ', invertida' : '') : 'vazia'; }
function textoPosicao(l, i) {
  const p = l.tiragem.pos[i];
  const extra = i >= l.tiragem.pos.length - (l.extras || 0);
  let t = (extra ? 'Extra, posição ' : 'Posição ') + (i + 1) + ': ' + nomeCartaNaMesa(l.cartas[i]);
  if (p && p.sobre != null) t += ' (deitada, cruzando a ' + (p.sobre + 1) + ')';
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
  $('m-previa').hidden = true;
  if (!mesaSoLeitura && !baralhoDoMonte) {
    $('mesa-tirar').hidden = true;
    falar('O baralho desta tiragem não existe mais.', true);
  }
  atualizarMesa();
};
function atualizarMesa() {
  const l = leituraNaMesa;
  const feitas = l.cartas.filter(Boolean).length, total = l.cartas.length;
  const quando = new Date(l.data);
  let r = 'Baralho ' + l.baralhoNome + '. ' + feitas + ' de ' + total + ' cartas na mesa. ' + quando.toLocaleDateString('pt-BR') + ', ' + quando.toLocaleTimeString('pt-BR', { hour: '2-digit', minute: '2-digit' }) + '.';
  if (!mesaSoLeitura && monte) r += ' No monte: ' + monte.ordem.length + '.';
  if (l.tiragem.explica) r += ' ' + l.tiragem.explica;
  $('mesa-resumo').textContent = r;
  const ol = $('mesa-lista');
  ol.innerHTML = '';
  l.cartas.forEach((c, i) => {
    const li = document.createElement('li');
    li.textContent = textoPosicao(l, i);
    if (!c) li.className = 'vazia';
    ol.appendChild(li);
  });
  if (!mesaSoLeitura) {
    const falta = l.cartas.indexOf(null) >= 0;
    $('m-proxima').disabled = !falta || !monte || !monte.ordem.length;
    $('m-pelo-numero').disabled = $('m-proxima').disabled;
    $('m-todas').disabled = $('m-proxima').disabled;
    $('m-extra').disabled = falta || !monte || !monte.ordem.length;
    $('m-desfazer').disabled = !l.cartas.some(Boolean);
    $('m-numero').max = monte ? monte.ordem.length : 1;
  }
  $('m-mandar').disabled = !l.cartas.some(Boolean);
  $('m-guardar').disabled = $('m-mandar').disabled;
  $('m-ver').disabled = $('m-mandar').disabled;
}

function tirar(indiceNoMonte) {
  const l = leituraNaMesa, b = baralhoDoMonte;
  const pos = l.cartas.indexOf(null);
  if (pos < 0 || !monte || !monte.ordem.length) return null;
  const id = monte.ordem.splice(indiceNoMonte, 1)[0];
  const carta = acharCarta(b, id);
  const inv = l.invertidas && monte.inv.has(id);
  l.cartas[pos] = { id, nome: carta ? carta.nome : '?', inv };
  l.ordemTirada = (l.ordemTirada || []).concat([pos]);
  salvarMonteSemMesa();
  salvarLeitura();
  return pos;
}
/** O monte guardado tem todas as cartas: as da mesa vão por cima, na ordem em que saíram (voltam assim na próxima). */
function salvarMonteSemMesa() {
  const l = leituraNaMesa;
  const naMesa = l.cartas.filter(Boolean).map((c) => c.id);
  salvarMonte(baralhoDoMonte, { ordem: naMesa.concat(monte.ordem), inv: monte.inv });
}

$('m-proxima').onclick = () => {
  const pos = tirar(0);
  if (pos == null) return;
  somTirar();
  atualizarMesa();
  falar(textoPosicao(leituraNaMesa, pos) + '.' + fimDaTiragem());
};
$('m-pelo-numero').onclick = () => {
  const n = Math.round(Number($('m-numero').value));
  if (!monte || !(n >= 1 && n <= monte.ordem.length)) { falar('Escolha um número de 1 a ' + (monte ? monte.ordem.length : 0) + '.', true); $('m-numero').focus(); return; }
  const pos = tirar(n - 1);
  if (pos == null) return;
  somTirar();
  $('m-numero').value = '';
  atualizarMesa();
  falar('Carta número ' + n + '. ' + textoPosicao(leituraNaMesa, pos) + '.' + fimDaTiragem());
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
  const linhaExtra = extrasAntes ? l.tiragem.pos[l.tiragem.pos.length - 1].y : Math.ceil(maxY + 1);
  const x = extrasAntes ? l.tiragem.pos[l.tiragem.pos.length - 1].x + 1 : 0;
  l.tiragem.pos.push({ x, y: linhaExtra, extra: true });
  l.cartas.push(null);
  l.extras = extrasAntes + 1;
  const pos = tirar(0);
  somTirar();
  atualizarMesa();
  falar(textoPosicao(l, pos) + '.');
};
$('m-desfazer').onclick = () => {
  const l = leituraNaMesa;
  const ordem = l.ordemTirada && l.ordemTirada.length ? l.ordemTirada : l.cartas.map((c, i) => (c ? i : -1)).filter((i) => i >= 0);
  const pos = ordem[ordem.length - 1];
  if (pos == null || !l.cartas[pos]) return;
  const c = l.cartas[pos];
  monte.ordem.unshift(c.id);
  l.cartas[pos] = null;
  l.ordemTirada = ordem.slice(0, -1);
  // a extra devolvida some da mesa
  if (l.tiragem.pos[pos] && l.tiragem.pos[pos].extra && pos === l.cartas.length - 1) { l.cartas.pop(); l.tiragem.pos.pop(); l.extras--; }
  salvarMonteSemMesa();
  salvarLeitura();
  if (!l.cartas.some(Boolean)) { historico = historico.filter((h) => h.id !== l.id); guardar('tarot.historico', historico); }
  atualizarMesa();
  falar(c.nome + ' voltou para cima do monte.');
};
function fimDaTiragem() {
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
$('m-nova').onclick = () => {
  const l = leituraNaMesa, b = acharBaralho(l.baralhoId);
  if (!b) return;
  const t = { id: l.tiragem.id, nome: l.tiragem.nome, pos: l.tiragem.pos.filter((p) => !p.extra), explica: l.tiragem.explica };
  novaLeitura(b, t, '', l.invertidas);
  pilha.length = 0; pilha.push('inicio');
  ir('embaralhar', true);
};
$('m-apagar').onclick = async () => {
  if (!(await perguntar('Apagar esta tiragem guardada?', { sim: 'Apagar' }))) return;
  historico = historico.filter((h) => h.id !== leituraNaMesa.id); guardar('tarot.historico', historico);
  falar('Apagada.'); voltar();
};

// ---------------------------------------------------------------- Imagem da tiragem
const FUNDOS = {
  escuro: ['#1d1530', '#f6eedc', '#d4af37'], preto: ['#000000', '#ffffff', '#d4af37'], verde: ['#1f4d33', '#ffffff', '#f2d56b'],
  vinho: ['#4a1420', '#fbe9e7', '#e8c56b'], azul: ['#10213f', '#eef3ff', '#9cc3ff'], claro: ['#f5eedf', '#2a1d10', '#7a4b12'], branco: ['#ffffff', '#111111', '#555555']
};

function textoLegenda(l) {
  const linhas = [l.tiragem.nome + (l.cliente ? ' para ' + l.cliente : '') + ' (' + new Date(l.data).toLocaleDateString('pt-BR') + ')'];
  l.cartas.forEach((c, i) => { if (c) linhas.push((i + 1) + '. ' + c.nome + (c.inv ? ' (invertida)' : '')); });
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
  const imagens = await Promise.all(l.cartas.map((c) => (c && b ? carregarImagem(urlCarta(b, acharCarta(b, c.id) || c)) : Promise.resolve(null))));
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
      let t = CFG.numeros ? String(i + 1) + (CFG.nomes ? '. ' : '') : '';
      if (CFG.nomes) t += c ? c.nome + (c.inv ? ' (invertida)' : '') : '';
      const alvo = p.sobre != null ? p.sobre : i;
      rotulos[alvo].push(...quebrar(ctx, t, CW * 1.12));
    });
  }
  const maxLinhas = Math.max(0, ...rotulos.map((r) => r.length));
  const rotuloH = maxLinhas ? maxLinhas * linhaH + Math.round(fonte * 0.5) : 0;
  const gapX = Math.round(CW * 0.2), gapY = Math.round(CW * 0.16);
  const celW = CW + gapX, celH = CH + rotuloH + gapY;
  const minX = Math.min(...xs), minY = Math.min(...ys);

  // limites de tudo
  let x0 = Infinity, x1 = -Infinity, y0 = Infinity, y1 = -Infinity;
  pos.forEach((p, i) => {
    const left = (p.x - minX) * celW, top = (p.y - minY) * celH;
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
  const fonteAss = Math.round(fonte * 0.9);
  const assH = assinatura ? Math.round(fonteAss * 2) : 0;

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
    const left = (p.x - minX) * celW + dx, top = (p.y - minY) * celH + dy;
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
  // as deitadas por último, por cima
  pos.forEach((p, i) => { if (!p.r) desenharCarta(i); });
  pos.forEach((p, i) => { if (p.r) desenharCarta(i); });

  if (assinatura) {
    ctx.fillStyle = corDestaque; ctx.font = 'italic 600 ' + fonteAss + 'px sans-serif';
    ctx.fillText(assinatura, W / 2, H - margem - assH + Math.round(fonteAss * 0.5));
  }
  return cv;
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
$('m-guardar').onclick = async () => {
  if (ocupado) return; ocupado = true;
  try {
    falar('Montando a imagem.');
    A.guardarImagem(await imagemDaMesa(), nomeArquivo(leituraNaMesa));
  } catch (e) { falar('Não consegui montar a imagem: ' + e.message, true); }
  ocupado = false;
};
window.imagemGuardada = (ok, msg) => falar(ok ? msg : 'Não consegui guardar: ' + msg, !ok);
$('m-ver').onclick = async () => {
  const im = $('m-previa');
  im.src = await imagemDaMesa();
  im.alt = 'Imagem da tiragem. ' + textoLegenda(leituraNaMesa).replace(/\n/g, '. ');
  im.hidden = false;
  falar('A imagem está logo abaixo do botão.');
};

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
    bt.textContent = (h.cliente ? h.cliente + ', ' : '') + h.tiragem.nome + ', ' + d.toLocaleDateString('pt-BR') + ' ' + d.toLocaleTimeString('pt-BR', { hour: '2-digit', minute: '2-digit' }) + ', ' + n + (n === 1 ? ' carta' : ' cartas');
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
  const ul = $('bar-lista');
  ul.innerHTML = '';
  BARALHOS.forEach((b) => {
    const li = document.createElement('li'), bt = document.createElement('button');
    bt.textContent = descreverBaralho(b) + (b.id === CFG.baralho ? ' (em uso)' : '');
    bt.onclick = () => { baralhoAberto = b.id; ir('baralho'); };
    li.appendChild(bt); ul.appendChild(li);
  });
};
$('bar-novo').onclick = () => ir('novo-baralho');
$('bar-importar').onclick = () => { falar('Escolha o arquivo .zip do baralho.'); A.importarBaralho(); };
window.baralhoImportado = (id, erro) => {
  if (!id) { if (erro !== 'cancelado') falar('Não consegui abrir o baralho: ' + erro, true); return; }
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
$('bd-usar').onclick = () => {
  CFG.baralho = baralhoAberto; salvarCfg();
  PREPARAR.baralho();
  falar('Pronto, as próximas tiragens usam este baralho.');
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
const SOLO = { ligada: false, ultimaFala: '', falouEm: 0, estado: '', estadoDesde: 0, bipeEm: 0, giro: 0, lanterna: false, esperando: false };

$('bd-sozinha').onclick = () => ir('sozinha');
PREPARAR.sozinha = () => {
  $('so-camera').hidden = false; $('so-confirmar').hidden = true;
  SOLO.esperando = false; SOLO.lanterna = false; $('so-lanterna').textContent = 'Ligar a lanterna';
  resumoSolo();
  falar('Abrindo a câmera.');
  A.soloAbrir();
  SOLO.ligada = true;
};
function resumoSolo() {
  const b = acharBaralho(baralhoAberto);
  if (!b) return;
  const sem = b.cartas.filter((c) => !temFoto(b, c)).length;
  $('so-resumo').textContent = b.nome + ': ' + b.cartas.length + (b.cartas.length === 1 ? ' carta' : ' cartas') + (b.cartas.length ? ', ' + sem + ' sem foto.' : '.') + (CFG.chave ? '' : ' Sem a chave do Gemini nos Ajustes, o app não lê o nome: você escolhe na lista ou escreve.');
}
function soloSair() {
  if (SOLO.ligada) A.soloFechar();
  SOLO.ligada = false;
}
window.telaApagou = () => { /* o Java já soltou a câmera */ };
window.telaVoltou = () => { if (telaAtual === 'sozinha' && SOLO.ligada && !SOLO.esperando) A.soloAbrir(); };
window.soloPronta = (erro) => {
  if (erro) { falar(erro, true); return; }
  falar('Câmera pronta. Ponha uma carta na mesa e segure o celular por cima, a uns 30 centímetros.');
};
window.soloErro = (msg) => falar(msg, true);
window.semPermissaoCamera = () => falar('Sem a permissão da câmera não dá para fotografar. Dá para liberar nas configurações do Android, em Apps, Tarot Acessível, Permissões.', true);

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
  // bipes: do lado para onde mover; agudo e rápido quando está bom
  if (CFG.som) {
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
  if (CFG.chave) {
    $('so-lido').textContent = 'Foto tirada. Lendo a carta...';
    $('so-guardar').disabled = true;
    falar('Foto tirada. Lendo a carta.', true);
    A.lerCarta(CFG.chave, CFG.modelo || 'gemini-4-hydrogen', JSON.stringify(b.cartas.map((c) => c.nome)));
  } else {
    $('so-lido').textContent = 'Foto tirada. Escolha qual carta é, ou escreva o nome.';
    falar('Foto tirada' + (info.endireitada ? '' : ', mas não achei a borda da carta') + '. Escolha qual carta é na lista, ou escreva o nome.', true);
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
function soloGuardada(baralhoId, cartaId, infoJson, erro) {
  $('so-guardar').disabled = false;
  if (!infoJson) { falar('Não consegui guardar: ' + erro, true); return; }
  carregarBaralhos();
  const b = acharBaralho(baralhoId), c = acharCarta(b, cartaId);
  const sem = b.cartas.filter((x) => !temFoto(b, x)).length;
  falar('Guardei ' + (c ? c.nome : 'a carta') + '. ' + (b.cartas.length ? (sem ? 'Faltam ' + sem + ' sem foto. ' : 'Todas as cartas têm foto. ') : '') + 'Pode pôr a próxima carta.', true);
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
PREPARAR.carta = () => {
  const b = acharBaralho(baralhoAberto);
  if (!b || !b.cartas[cartaAberta]) { voltar(); return; }
  const c = b.cartas[cartaAberta];
  $('ct-titulo').textContent = (emSequencia ? 'Foto da carta ' : 'Carta ') + (cartaAberta + 1) + ' de ' + b.cartas.length + ': ' + c.nome;
  $('ct-nome').value = c.nome;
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
  ['e', 'd', 'c', 'b'].forEach((k) => { $('ct-c-' + k).value = corte[k] || 0; $('ct-v-' + k).textContent = corte[k] || 0; });
  $('ct-tirar').textContent = tem ? 'Tirar outra foto desta carta' : 'Tirar foto desta carta';
};
function cartaAtual() { const b = acharBaralho(baralhoAberto); return b && b.cartas[cartaAberta]; }
function irParaCarta(i) { cartaAberta = i; ir('carta', true); }

$('ct-nome').onchange = () => {
  const b = acharBaralho(baralhoAberto), c = cartaAtual();
  const nome = $('ct-nome').value.trim();
  if (!nome) { $('ct-nome').value = c.nome; return; }
  c.nome = nome;
  if (b.embutido) { (nomesEmbutidos[b.id] = nomesEmbutidos[b.id] || {})[c.id] = nome; guardar('tarot.nomesEmbutidos', nomesEmbutidos); } else salvarBaralho(b);
  $('ct-titulo').textContent = 'Carta ' + (cartaAberta + 1) + ' de ' + b.cartas.length + ': ' + c.nome;
  falar('Nome guardado.');
};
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
  let msg = 'Foto de ' + (c ? c.nome : 'carta') + ' guardada.';
  if (info.auto === true) msg = 'Cortei a mesa em volta de ' + (c ? c.nome : 'carta') + '. Peça para alguém conferir.';
  if (info.auto === false) msg = 'Não achei a borda da carta na foto. A foto ficou como estava, só com o giro.';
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
function ajustar(mudar) {
  const b = acharBaralho(baralhoAberto), c = cartaAtual();
  const aj = Object.assign({ giro: 0, corte: { e: 0, d: 0, c: 0, b: 0 } }, c.ajuste || {});
  mudar(aj);
  c.ajuste = aj;
  salvarBaralho(b);
  A.ajustarFoto(b.id, c.id, JSON.stringify(aj));
}
$('ct-girar-e').onclick = () => { emSequencia = false; ajustar((a) => { a.giro = (a.giro + 270) % 360; }); falar('Girando.'); };
$('ct-girar-d').onclick = () => { emSequencia = false; ajustar((a) => { a.giro = (a.giro + 90) % 360; }); falar('Girando.'); };
$('ct-auto').onclick = () => { emSequencia = false; ajustar((a) => { a.auto = true; a.corte = { e: 0, d: 0, c: 0, b: 0 }; }); falar('Procurando a carta na foto.'); };
['e', 'd', 'c', 'b'].forEach((k) => { $('ct-c-' + k).oninput = () => { $('ct-v-' + k).textContent = $('ct-c-' + k).value; }; });
$('ct-aplicar').onclick = () => {
  emSequencia = false;
  ajustar((a) => { a.auto = false; a.corte = { e: +$('ct-c-e').value, d: +$('ct-c-d').value, c: +$('ct-c-c').value, b: +$('ct-c-b').value }; });
  falar('Cortando.');
};
$('ct-original').onclick = () => { emSequencia = false; ajustar((a) => { a.giro = 0; a.auto = false; a.corte = { e: 0, d: 0, c: 0, b: 0 }; }); falar('Voltando ao original.'); };
$('ct-sem-foto').onclick = async () => {
  const b = acharBaralho(baralhoAberto), c = cartaAtual();
  if (!(await perguntar('Apagar a foto de ' + c.nome + '?', { sim: 'Apagar' }))) return;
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
const CAMPOS_CFG = { 'cf-chave': 'chave', 'cf-modelo': 'modelo', 'cf-fundo': 'fundo', 'cf-tamanho': 'tamanho', 'cf-sensib': 'sensib', 'cf-assinatura': 'assinatura' };
const MARCAS_CFG = { 'cf-nomes': 'nomes', 'cf-numeros': 'numeros', 'cf-titulo': 'titulo', 'cf-data': 'data', 'cf-som': 'som', 'cf-vibrar': 'vibrar', 'cf-falar-sacudidas': 'falarSacudidas' };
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

PREPARAR.como = () => { $('como-versao').textContent = 'Versão ' + A.versao() + '.'; };

// ---------------------------------------------------------------- Começo
carregarBaralhos();
ir('inicio', true);
