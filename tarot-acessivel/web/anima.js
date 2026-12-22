// Ânima 1.9: perfis de oraculista, abertura com logo e sino, aparência e artes, monte animado e link da mesa para o consulente.
// Carregado depois de app.js e material.js (usa CFG, A, falar, ir, perguntar, PREPARAR...).
'use strict';

// ---------------------------------------------------------------- Ponte de mentira (testes no navegador)
if (!window.Android) {
  Object.assign(A, {
    temGiroscopio: () => true,
    sacudirModo: (s, modo) => { window.__teste.sensor = modo; },
    escolherArte: (perfil, nome) => setTimeout(() => {
      const c = document.createElement('canvas'); c.width = 200; c.height = 300;
      const k = c.getContext('2d'); k.fillStyle = '#7a1f3d'; k.fillRect(0, 0, 200, 300); k.fillStyle = '#ffd400'; k.fillRect(40, 60, 120, 180);
      window.arteEscolhida(nome, c.toDataURL('image/png'), '');
    }, 30),
    escolherSom: () => setTimeout(() => window.somEscolhido('sons/tingsha.mp3', 'meu-sino.mp3', ''), 30),
    gravarSom: () => setTimeout(() => window.gravacaoComecou(''), 30),
    gravarSomDe: () => setTimeout(() => window.gravacaoComecou(''), 30),
    escolherSomDe: (perfil, nome) => setTimeout(() => window.somEscolhido('sons/tingsha.mp3', 'meu-sino.mp3', '', nome), 30),
    pararGravacao: () => setTimeout(() => window.gravacaoParou('sons/tigela-nepal.mp3', ''), 30),
    apagarArquivoPerfil: () => {}, apagarPerfil: () => {}, copiarPerfil: () => {},
    exportarPerfil: (id, json, nome, modo) => { window.__teste.perfilExportado = { id, json, nome, modo }; setTimeout(() => window.perfilExportado(true, modo === 'guardar' ? 'Guardei na pasta Download.' : ''), 30); },
    importarPerfil: () => {},
    mandarTexto: (t) => { window.__teste.texto = t; },
    copiarTexto: (t) => { window.__teste.copiado = t; return true; },
    recarregar: () => location.reload()
  });
}

// ---------------------------------------------------------------- Catálogos
const TEMAS_APP = {
  profunda: { nome: 'Noite profunda: preto e dourado (gasta menos bateria)', fundo: '#000000', fundo2: '#000000', texto: '#f6eedc', cartao: '#15101f', borda: '#d4af37', botao: '#2b1e47', botao2: '#140d22', botaoTexto: '#ffffff', principalTexto: '#000000', campo: '#130e1c', campoTexto: '#f6eedc', estrela: '#fff6d8' },
  noite: { nome: 'Noite mística: roxo e dourado', fundo: '#1d1530', fundo2: '#35225e', texto: '#f6eedc', cartao: '#2c2147', borda: '#d4af37', botao: '#4f3283', botao2: '#2c1b4d', botaoTexto: '#ffffff', principalTexto: '#1d1530', campo: '#2a1f44', campoTexto: '#f6eedc', estrela: '#fff6d8' },
  vinho: { nome: 'Vinho e ouro', fundo: '#220a11', fundo2: '#4d1526', texto: '#fbe9e7', cartao: '#3a1019', borda: '#e8c56b', botao: '#73223a', botao2: '#3e0f1b', botaoTexto: '#ffffff', principalTexto: '#2a0b13', campo: '#331019', campoTexto: '#fbe9e7', estrela: '#ffe9c4' },
  floresta: { nome: 'Floresta: verde e dourado', fundo: '#0c2016', fundo2: '#1f4d33', texto: '#eef7ee', cartao: '#163626', borda: '#e2c36a', botao: '#245c3d', botao2: '#123222', botaoTexto: '#ffffff', principalTexto: '#0c2016', campo: '#143224', campoTexto: '#eef7ee', estrela: '#f4f1c8' },
  ceu: { nome: 'Céu: azul e prata', fundo: '#0a1530', fundo2: '#1d3566', texto: '#eef3ff', cartao: '#14254a', borda: '#c4dbff', botao: '#26487f', botao2: '#142a52', botaoTexto: '#ffffff', principalTexto: '#0a1530', campo: '#13244a', campoTexto: '#eef3ff', estrela: '#ffffff' },
  pergaminho: { nome: 'Pergaminho: claro, cor de papel antigo', fundo: '#efe4cc', fundo2: '#fbf5e6', texto: '#2a1d10', cartao: '#fff8ea', borda: '#7a4b12', botao: '#ead9b5', botao2: '#d6bd8c', botaoTexto: '#2a1d10', principalTexto: '#fff8ea', campo: '#fffdf6', campoTexto: '#2a1d10', estrela: '#b08a4a' },
  contraste: { nome: 'Alto contraste: preto, branco e amarelo', fundo: '#000000', fundo2: '#000000', texto: '#ffffff', cartao: '#111111', borda: '#ffd400', botao: '#000000', botao2: '#000000', botaoTexto: '#ffffff', principalTexto: '#000000', campo: '#000000', campoTexto: '#ffffff', estrela: '#ffffff' }
};
const FONTES_TITULO = {
  cinzel: { nome: 'Cinzel: letras de inscrição antiga', css: "'Cinzel', Georgia, serif" },
  marcellus: { nome: 'Marcellus: clássica e suave', css: "'Marcellus', Georgia, serif" },
  playfair: { nome: 'Playfair Display: elegante, de revista', css: "'Playfair Display', Georgia, serif" },
  greatvibes: { nome: 'Great Vibes: cursiva, escrita à mão', css: "'Great Vibes', cursive" },
  sistema: { nome: 'A letra comum do celular', css: 'system-ui, sans-serif' }
};
const FONTES_TEXTO = {
  sistema: { nome: 'A letra comum do celular (a mais fácil de ler)', css: 'system-ui, sans-serif' },
  cormorant: { nome: 'Cormorant Garamond: clássica e fina', css: "'Cormorant Garamond', Georgia, serif" },
  lora: { nome: 'Lora: letra de livro', css: "'Lora', Georgia, serif" },
  quicksand: { nome: 'Quicksand: redonda e moderna', css: "'Quicksand', system-ui, sans-serif" }
};
const TAMANHOS_LETRA = { normal: '1.1rem', grande: '1.3rem', enorme: '1.55rem' };
const SONS_GRAVADOS = { 'tigela-nepal': 'sons/tigela-nepal.mp3', tingsha: 'sons/tingsha.mp3' };
const ARTES = [
  { id: 'logo', nome: 'Logo da abertura e do início', nenhuma: true },
  { id: 'fundo', nome: 'Fundo das telas' },
  { id: 'verso-rws', nome: 'Verso do Rider-Waite-Smith (no embaralhar e nas pilhas do carrossel)' },
  { id: 'verso-lenormand', nome: 'Verso do Petit Lenormand (no embaralhar e nas pilhas do carrossel)' }
];
const SERVIDOR_MESA = window.__servidorMesa || 'https://anima-mesa.vozinteira-5b829372.workers.dev';

// desenhos dos botões (traço de 24 por 24)
const ICONES = {
  cartas: '<rect x="3" y="5" width="11" height="15" rx="2" transform="rotate(-10 8 12)"/><rect x="10" y="4" width="11" height="15" rx="2" transform="rotate(8 15 11)"/>',
  mesa: '<rect x="3" y="4" width="7" height="10" rx="1"/><rect x="14" y="4" width="7" height="10" rx="1"/><path d="M2 19h20"/>',
  livro: '<path d="M4 5a2 2 0 0 1 2-2h13v16H6a2 2 0 0 0-2 2z"/><path d="M4 21V5M8 7h8"/>',
  pergaminho: '<path d="M6 3h11a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H7"/><path d="M8 5v14a2 2 0 0 1-4 0v-1h3M6 3a2 2 0 0 0-2 2v2h4M11 8h5M11 12h5M11 16h3"/>',
  baralho: '<rect x="6" y="3" width="13" height="17" rx="2"/><path d="M4 6v13a2 2 0 0 0 2 2h10M12.5 8l1.2 2.5 2.6.3-1.9 1.8.5 2.6-2.4-1.3-2.4 1.3.5-2.6-1.9-1.8 2.6-.3z"/>',
  perfil: '<circle cx="12" cy="8" r="4"/><path d="M4 21c1-4 4.5-6 8-6s7 2 8 6"/>',
  engrenagem: '<circle cx="12" cy="12" r="3"/><path d="M12 2v3M12 19v3M2 12h3M19 12h3M4.9 4.9 7 7M17 17l2.1 2.1M4.9 19.1 7 17M17 7l2.1-2.1"/>',
  ajuda: '<circle cx="12" cy="12" r="9"/><path d="M9.5 9a2.5 2.5 0 1 1 3.5 2.3c-.7.3-1 .9-1 1.7v.5M12 17h.01"/>',
  cadeado: '<rect x="5" y="11" width="14" height="10" rx="2"/><path d="M8 11V7a4 4 0 0 1 8 0v4"/>',
  link: '<path d="M10 14a4 4 0 0 0 5.7 0l3-3a4 4 0 0 0-5.7-5.7l-1 1M14 10a4 4 0 0 0-5.7 0l-3 3a4 4 0 0 0 5.7 5.7l1-1"/>',
  pincel: '<path d="M18 3l3 3-9 9-3-3zM9 12c-3 0-5 2-5 5 0 1-1 2-2 2 2 2 6 2 8 0 1.5-1.5 2-3.5 2-4"/>',
  som: '<path d="M4 9h4l5-4v14l-5-4H4zM16 9a4 4 0 0 1 0 6M18.5 6.5a8 8 0 0 1 0 11"/>',
  microfone: '<rect x="9" y="3" width="6" height="11" rx="3"/><path d="M5 11a7 7 0 0 0 14 0M12 18v3"/>',
  mais: '<path d="M12 5v14M5 12h14"/>',
  voltar: '<path d="M15 5l-7 7 7 7"/>',
  seta: '<path d="M12 3v13M6 10l6 6 6-6M4 21h16"/>'
};
(function estiloDosIcones() {
  const css = Object.entries(ICONES).map(([n, d]) => {
    const svg = '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24" fill="none" stroke="#000" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">' + d + '</svg>';
    return 'button[data-icone="' + n + '"]{--ic:url("data:image/svg+xml,' + encodeURIComponent(svg).replace(/'/g, '%27') + '")}';
  }).join('\n');
  const st = document.createElement('style'); st.textContent = css; document.head.appendChild(st);
  document.querySelectorAll('button.voltar').forEach((b) => { b.dataset.icone = 'voltar'; });
})();

// ---------------------------------------------------------------- Logo
let logoSeq = 0;
/** Lua crescente abraçando uma estrela de oito pontas, em degradê da cor de destaque do tema. */
function logoSvg(cor) {
  const n = ++logoSeq, c = cor || '#d4af37';
  const pts = [];
  for (let k = 0; k < 16; k++) {
    const a = -Math.PI / 2 + k * Math.PI / 8, r = k % 2 ? 9 : (k % 4 ? 20 : 27);
    pts.push((126 + r * Math.cos(a)).toFixed(1) + ',' + (92 + r * Math.sin(a)).toFixed(1));
  }
  return '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 200 200">' +
    '<defs><linearGradient id="og' + n + '" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#fff6d6"/><stop offset=".45" stop-color="' + c + '"/><stop offset="1" stop-color="' + c + '" stop-opacity=".75"/></linearGradient>' +
    '<mask id="lua' + n + '"><rect width="200" height="200" fill="#fff"/><circle cx="132" cy="84" r="62" fill="#000"/></mask>' +
    '<filter id="br' + n + '"><feGaussianBlur stdDeviation="3"/></filter></defs>' +
    '<circle cx="100" cy="100" r="92" fill="none" stroke="url(#og' + n + ')" stroke-width="1.5" opacity=".55"/>' +
    '<circle cx="100" cy="100" r="76" fill="url(#og' + n + ')" mask="url(#lua' + n + ')"/>' +
    '<polygon points="' + pts.join(' ') + '" fill="url(#og' + n + ')" filter="url(#br' + n + ')" opacity=".55"/>' +
    '<polygon points="' + pts.join(' ') + '" fill="url(#og' + n + ')"/>' +
    '<circle cx="64" cy="150" r="2.2" fill="' + c + '"/><circle cx="160" cy="146" r="1.6" fill="' + c + '"/><circle cx="52" cy="58" r="1.4" fill="' + c + '"/></svg>';
}

// ---------------------------------------------------------------- Artes
CFG.artes = CFG.artes || {};
const arte = (id) => CFG.artes[id] || { modo: 'padrao' };
/** URL da imagem da arte, ou '' (usa o desenho do app), ou null (nenhuma). */
function urlDaArte(id) {
  const a = arte(id);
  if (a.modo === 'nenhuma') return null;
  if (a.modo === 'celular' && a.url) return a.url;
  if (a.modo === 'encomendada' && ARTES_ENCOMENDADAS[id]) return ARTES_ENCOMENDADAS[id].arquivo;
  return '';
}
function htmlDoLogo() {
  const u = urlDaArte('logo');
  if (u === null) return '';
  if (u) return '<img src="' + u.replace(/"/g, '&quot;') + '" alt="">';
  return logoSvg(temaAtual().borda);
}

// o verso dos baralhos que vêm no app pode ser uma arte; o dos baralhos próprios continua sendo a carta "Verso"
const imagemDoVersoOriginal = imagemDoVerso;
imagemDoVerso = async function (b) {
  if (b && b.embutido) {
    const u = urlDaArte('verso-' + b.id);
    return u ? carregarImagem(u) : null;
  }
  return imagemDoVersoOriginal(b);
};

// ---------------------------------------------------------------- Aparência
const reduzirMovimento = () => window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches;
const temaAtual = () => TEMAS_APP[CFG.tema] || TEMAS_APP.noite;
/** Nível de animação de verdade: o modo simples e o "remover animações" do Android desligam tudo. */
function nivelAnimacao() {
  if (CFG.simples || reduzirMovimento()) return 'nenhuma';
  return CFG.animacoes || 'todas';
}

function aplicarAparencia() {
  const t = temaAtual(), r = document.documentElement.style, simples = !!CFG.simples;
  const vars = { fundo: t.fundo, fundo2: simples ? t.fundo : t.fundo2, texto: t.texto, cartao: t.cartao, borda: t.borda, botao: t.botao, botao2: t.botao2,
    'botao-texto': t.botaoTexto, 'principal-texto': t.principalTexto, campo: t.campo, 'campo-texto': t.campoTexto };
  Object.entries(vars).forEach(([k, v]) => r.setProperty('--' + k, v));
  r.setProperty('--letra-titulo', (FONTES_TITULO[CFG.fonteTitulo] || FONTES_TITULO.cinzel).css);
  r.setProperty('--letra-texto', (FONTES_TEXTO[CFG.fonteTexto] || FONTES_TEXTO.sistema).css);
  r.setProperty('--tamanho', TAMANHOS_LETRA[CFG.letra] || TAMANHOS_LETRA.normal);
  const nivel = nivelAnimacao(), corpo = document.body.classList;
  corpo.toggle('animado', nivel === 'todas');
  corpo.toggle('anima-baralho', nivel !== 'nenhuma');
  ['botoes-brilho', 'botoes-liso', 'botoes-contorno'].forEach((c) => corpo.remove(c));
  corpo.add('botoes-' + (simples ? 'liso' : (CFG.botoes || 'brilho')));
  corpo.toggle('com-icones', !simples && CFG.icones !== false);
  ['ceu-estrelas', 'ceu-paradas'].forEach((c) => corpo.remove(c));
  const fundo = simples ? 'liso' : (CFG.fundoTela || 'estrelas');
  if (fundo !== 'liso') corpo.add(fundo === 'paradas' ? 'ceu-paradas' : 'ceu-estrelas');
  desenharCeu(t.estrela);
  const uf = simples ? '' : urlDaArte('fundo');
  corpo.toggle('com-arte-fundo', !!uf);
  if (uf) r.setProperty('--arte-fundo', 'url("' + uf.replace(/"/g, '%22') + '")');
  document.querySelector('meta[name=theme-color]') || document.head.insertAdjacentHTML('beforeend', '<meta name="theme-color">');
  document.querySelector('meta[name=theme-color]').content = t.fundo;
  if (A.barras) A.barras(t.fundo); // faixas de cima e de baixo com a cor do tema (Android 15)
  $('logo-topo').innerHTML = simples ? '' : htmlDoLogo();
}

let ceuFeito = '';
function desenharCeu(cor) {
  const ceu = $('ceu');
  if (ceuFeito === cor) return;
  ceuFeito = cor;
  let h = '';
  // estrelas sorteadas uma vez; a posição não importa para ninguém, então Math.random basta
  for (let i = 0; i < 70; i++) {
    const tam = Math.random() < 0.15 ? 3 : 2;
    // só algumas piscam: animação sem fim gasta bateria e esquenta o celular
    h += '<i' + (i % 6 === 0 ? ' class="pisca"' : '') + ' style="left:' + (Math.random() * 100).toFixed(2) + '%;top:' + (Math.random() * 100).toFixed(2) + '%;width:' + tam + 'px;height:' + tam + 'px;background:' + cor +
      ';animation-delay:' + (Math.random() * 4).toFixed(2) + 's;animation-duration:' + (3 + Math.random() * 3).toFixed(2) + 's"></i>';
  }
  ceu.innerHTML = h;
}

// ---------------------------------------------------------------- Sons de abertura
const buffersCarregados = {};
async function bufferDeUrl(url) {
  if (buffersCarregados[url]) return buffersCarregados[url];
  const ac = ctxAudio();
  const r = await fetch(url);
  if (!r.ok) throw new Error('não achei o som');
  const dados = await r.arrayBuffer();
  const buf = await new Promise((ok, erro) => ac.decodeAudioData(dados, ok, erro));
  buffersCarregados[url] = buf;
  return buf;
}
/** Toca o som de abertura escolhido. Devolve a duração (0 se não tocou). */
async function tocarSomAbertura(qual) {
  qual = qual || CFG.somAbertura;
  const volume = Math.max(0, Math.min(100, Number(CFG.volumeAbertura))) / 100;
  if (qual === 'nenhum' || volume === 0) return 0;
  const ac = ctxAudio();
  if (!ac) return 0;
  try {
    if (SINOS_ELETRONICOS.includes(qual)) return await tocarSino(ac, qual, volume, saidaAbertura(ac));
    let url = SONS_GRAVADOS[qual];
    if (qual === 'meu') url = CFG.somMeu && CFG.somMeu.url;
    if (!url) return await tocarSino(ac, 'tigela-eletronica', volume, saidaAbertura(ac));
    const buf = await bufferDeUrl(url);
    // o meu som: no máximo 10 segundos, sumindo no fim
    const dur = Math.min(buf.duration, 10);
    const f = ac.createBufferSource(), g = ac.createGain(), t = ac.currentTime;
    f.buffer = buf; g.gain.setValueAtTime(volume, t);
    if (buf.duration > 10) { g.gain.setValueAtTime(volume, t + 8.5); g.gain.linearRampToValueAtTime(0, t + 10); }
    f.connect(g); g.connect(saidaAbertura(ac)); f.start(t); f.stop(t + dur);
    return dur;
  } catch (e) {
    return 0;
  }
}

// ---------------------------------------------------------------- Abertura
function fraseBoasVindas() {
  const nome = (CFG.oraculista || '').trim();
  return 'Bem-vindo(a) ao Ânima' + (nome ? ', ' + nome : '') + '.';
}
let aberturaFeita = false;
/** Fim da abertura: o foco vai para o título, menos se a pessoa já estiver num controle ou num popup. */
function focarInicio() {
  const h = document.querySelector('#tela-inicio h1'), f = document.activeElement;
  if (telaAtual !== 'inicio' || !h || dialogoAberto) return;
  if (f && f.matches('button, input, select, textarea, a[href], [role="button"]') && f.getClientRects().length) return;
  h.focus();
}
async function abertura() {
  const modo = CFG.abertura || 'completa';
  const visual = modo === 'completa' && !CFG.simples && !reduzirMovimento();
  const ab = $('abertura');
  if (modo === 'nada') { aberturaFeita = true; if (CFG.falarBoasVindas) falar(fraseBoasVindas()); return; }
  if (visual) {
    $('ab-logo').innerHTML = htmlDoLogo();
    $('ab-frase').textContent = fraseBoasVindas().replace(/\.$/, '');
    ab.hidden = false;
  }
  const terminar = () => {
    if (aberturaFeita) return;
    aberturaFeita = true;
    if (!visual) return;
    ab.classList.add('saindo');
    setTimeout(() => { ab.hidden = true; ab.classList.remove('saindo', 'tocando'); focarInicio(); }, 700);
  };
  ab.onpointerdown = terminar;
  // a animação começa junto com o toque do sino
  requestAnimationFrame(() => ab.classList.add('tocando'));
  const dur = await tocarSomAbertura();
  if (CFG.falarBoasVindas) setTimeout(() => falar(fraseBoasVindas()), 900);
  setTimeout(terminar, Math.max(3000, Math.min(4200, (dur || 0) * 1000)));
}
// sem toque nenhum ainda, alguns Android seguram o som: o primeiro toque solta
document.addEventListener('pointerdown', () => { if (audio && audio.state === 'suspended') { audio.resume(); if (window.agendarSonoDoAudio) agendarSonoDoAudio(); } }, { capture: true });

// ---------------------------------------------------------------- Início
const prepararInicioOriginal = PREPARAR.inicio;
PREPARAR.inicio = () => {
  prepararInicioOriginal();
  $('inicio-boas-vindas').textContent = fraseBoasVindas().replace(/\.$/, '');
  const p = perfilAtual();
  $('b-perfil').textContent = 'Perfil: ' + (nomeDoPerfil(p)) + '. Trocar ou criar';
  $('b-perfil').hidden = false;
};
$('b-perfil').onclick = () => ir('perfis');
$('b-ajustes').onclick = () => ir('ajustes');

// ---------------------------------------------------------------- Ajustes (as partes novas)
const prepararAjustesOriginal = PREPARAR.ajustes;
PREPARAR.ajustes = () => {
  prepararAjustesOriginal();
  $('cf-oraculista-nome').textContent = 'Nome do(a) oraculista: ' + (CFG.oraculista || nomeDoPerfil(perfilAtual())) + '. Ele vai nos PDFs e, se quiser, na imagem da tiragem.';
  $('cf-oraculista-imagem').checked = CFG.oraculistaImagem !== false;
  $('cf-oraculista-pdf').checked = CFG.oraculistaPdf !== false;
  $('cf-abertura').value = CFG.abertura || 'completa';
  $('cf-som-abertura').value = CFG.somAbertura || 'tigela-eletronica';
  $('cf-volume-abertura').value = CFG.volumeAbertura; valorFalado('cf-volume-abertura', porCento);
  $('cf-falar-boas-vindas').checked = CFG.falarBoasVindas !== false;
  $('cf-gestos').checked = CFG.gestos !== false;
  estadoMeuSom();
};
$('cf-oraculista-imagem').onchange = () => { CFG.oraculistaImagem = $('cf-oraculista-imagem').checked; salvarCfg(); };
$('cf-oraculista-pdf').onchange = () => { CFG.oraculistaPdf = $('cf-oraculista-pdf').checked; salvarCfg(); };
$('cf-abertura').onchange = () => { CFG.abertura = $('cf-abertura').value; salvarCfg(); };
$('cf-som-abertura').onchange = () => {
  CFG.somAbertura = $('cf-som-abertura').value; salvarCfg(); estadoMeuSom();
  if (CFG.somAbertura === 'meu' && !(CFG.somMeu && CFG.somMeu.url)) falar('Ainda não há som seu. Grave um ou escolha um arquivo logo abaixo.');
  else tocarSomAbertura();
};
$('cf-ouvir-abertura').onclick = async () => {
  const d = await tocarSomAbertura();
  if (!d) falar(CFG.somAbertura === 'nenhum' ? 'Está escolhido Nenhum som.' : Number(CFG.volumeAbertura) === 0 ? 'O volume está em zero.' : 'Não consegui tocar este som.', true);
};
$('cf-volume-abertura').oninput = () => valorFalado('cf-volume-abertura', porCento);
$('cf-volume-abertura').onchange = () => { CFG.volumeAbertura = Number($('cf-volume-abertura').value); salvarCfg(); tocarSomAbertura(); };
$('cf-falar-boas-vindas').onchange = () => { CFG.falarBoasVindas = $('cf-falar-boas-vindas').checked; salvarCfg(); };
$('cf-gestos').onchange = () => { CFG.gestos = $('cf-gestos').checked; salvarCfg(); };
$('cf-perfis').onclick = () => ir('perfis');
$('cf-aparencia').onclick = () => ir('aparencia');

function estadoMeuSom() {
  const m = CFG.somMeu;
  $('cf-meu-som').hidden = CFG.somAbertura !== 'meu';
  $('cf-meu-som-estado').textContent = m && m.url ? 'Som guardado: ' + (m.nome || 'gravação') + '.' : 'Ainda não há som seu.';
  $('cf-apagar-som').hidden = !(m && m.url);
}
let gravandoAgora = false;
$('cf-gravar').onclick = () => {
  if (gravandoAgora) { A.pararGravacao(); return; }
  falar('Preparando o microfone.');
  A.gravarSom(perfilId);
};
window.gravacaoComecou = (erro) => {
  if (erro) { falar(erro, true); return; }
  gravandoAgora = true;
  $('cf-gravar').textContent = 'Parar a gravação';
  falar('Gravando. Toque de novo no botão para parar. Para sozinho em 10 segundos.', true);
};
window.gravacaoParou = (url, erro) => {
  gravandoAgora = false;
  $('cf-gravar').textContent = 'Gravar um som (até 10 segundos)';
  if (erro) { falar(erro, true); return; }
  delete buffersCarregados[url];
  CFG.somMeu = { url, nome: 'gravação de ' + new Date().toLocaleDateString('pt-BR') }; CFG.somAbertura = 'meu'; salvarCfg();
  $('cf-som-abertura').value = 'meu'; estadoMeuSom();
  falar('Gravado. Tocando como vai ficar.', true);
  setTimeout(() => tocarSomAbertura('meu'), 600);
};
$('cf-escolher-som').onclick = () => { falar('Escolha o arquivo de som.'); A.escolherSom(perfilId); };
window.somEscolhido = (url, nome, erro) => {
  if (!url) { if (erro !== 'cancelado') falar('Não consegui usar este som: ' + erro, true); return; }
  delete buffersCarregados[url];
  CFG.somMeu = { url, nome: nome || 'arquivo escolhido' }; CFG.somAbertura = 'meu'; salvarCfg();
  $('cf-som-abertura').value = 'meu'; estadoMeuSom();
  bufferDeUrl(url).then(() => { falar('Som guardado. Tocando como vai ficar.', true); tocarSomAbertura('meu'); })
    .catch(() => falar('Guardei o arquivo, mas o Android não conseguiu tocar este formato. Tente um MP3 ou M4A.', true));
};
$('cf-apagar-som').onclick = async () => {
  if (!(await perguntar('Apagar o seu som de abertura?', { sim: 'Apagar' }))) return;
  A.apagarArquivoPerfil(perfilId, 'som');
  CFG.somMeu = null; CFG.somAbertura = 'tigela-eletronica'; salvarCfg();
  $('cf-som-abertura').value = CFG.somAbertura; estadoMeuSom();
  falar('Apagado. Voltou o sino eletrônico 1.');
};

// ---------------------------------------------------------------- Aparência e artes
function preencherSelect(sel, mapa, valor) {
  sel.innerHTML = '';
  Object.entries(mapa).forEach(([k, v]) => { const o = document.createElement('option'); o.value = k; o.textContent = v.nome; sel.appendChild(o); });
  sel.value = valor;
}
PREPARAR.aparencia = () => {
  $('ap-explica').textContent = 'Vale para o perfil ' + nomeDoPerfil(perfilAtual()) + '. O leitor de tela lê tudo igual em qualquer aparência: os desenhos ficam escondidos dele.';
  $('ap-simples').checked = !!CFG.simples;
  preencherSelect($('ap-tema'), TEMAS_APP, CFG.tema || 'noite');
  preencherSelect($('ap-fonte-titulo'), FONTES_TITULO, CFG.fonteTitulo || 'cinzel');
  preencherSelect($('ap-fonte-texto'), FONTES_TEXTO, CFG.fonteTexto || 'sistema');
  $('ap-letra').value = CFG.letra || 'normal';
  $('ap-botoes').value = CFG.botoes || 'brilho';
  $('ap-icones').checked = CFG.icones !== false;
  $('ap-fundo').value = CFG.fundoTela || 'estrelas';
  $('ap-animacoes').value = CFG.animacoes || 'todas';
  montarArtes();
  $('ap-previa').hidden = true;
};
const CAMPOS_APARENCIA = { 'ap-tema': 'tema', 'ap-fonte-titulo': 'fonteTitulo', 'ap-fonte-texto': 'fonteTexto', 'ap-letra': 'letra', 'ap-botoes': 'botoes', 'ap-fundo': 'fundoTela', 'ap-animacoes': 'animacoes' };
Object.entries(CAMPOS_APARENCIA).forEach(([id, k]) => { $(id).onchange = () => { CFG[k] = $(id).value; salvarCfg(); aplicarAparencia(); }; });
$('ap-icones').onchange = () => { CFG.icones = $('ap-icones').checked; salvarCfg(); aplicarAparencia(); };
$('ap-simples').onchange = () => {
  CFG.simples = $('ap-simples').checked; salvarCfg(); aplicarAparencia();
  falar(CFG.simples ? 'Modo simples ligado: sem enfeites nem animações. O som de abertura e a fala continuam, se estiverem ligados.' : 'Modo simples desligado.');
};

function montarArtes() {
  const caixa = $('ap-artes');
  caixa.innerHTML = '';
  ARTES.forEach((a) => {
    const atual = arte(a.id);
    const fs = document.createElement('fieldset'); fs.className = 'arte';
    const lg = document.createElement('legend'); lg.textContent = a.nome; fs.appendChild(lg);
    const idSel = 'ar-' + a.id;
    const rot = document.createElement('label'); rot.htmlFor = idSel; rot.textContent = 'Qual arte usar em ' + a.nome; fs.appendChild(rot);
    const sel = document.createElement('select'); sel.id = idSel;
    const opcoes = [['padrao', a.id === 'fundo' ? 'A do app: as cores do tema' : 'A do app']];
    if (ARTES_ENCOMENDADAS[a.id]) opcoes.push(['encomendada', 'Arte encomendada: ' + ARTES_ENCOMENDADAS[a.id].autor]);
    opcoes.push(['celular', atual.url ? 'Imagem escolhida do celular' : 'Imagem do celular (escolha no botão abaixo)']);
    if (a.nenhuma) opcoes.push(['nenhuma', 'Nenhuma']);
    opcoes.forEach(([v, t]) => { const o = document.createElement('option'); o.value = v; o.textContent = t; sel.appendChild(o); });
    sel.value = atual.modo === 'encomendada' && !ARTES_ENCOMENDADAS[a.id] ? 'padrao' : atual.modo;
    sel.onchange = () => {
      if (sel.value === 'celular' && !atual.url) { sel.value = atual.modo; falar('Primeiro escolha a imagem no botão Escolher imagem do celular.', true); return; }
      CFG.artes[a.id] = Object.assign({}, arte(a.id), { modo: sel.value }); salvarCfg(); aplicarAparencia();
      falar('Pronto.');
    };
    fs.appendChild(sel);
    const bEsc = document.createElement('button'); bEsc.textContent = 'Escolher imagem do celular'; bEsc.setAttribute('aria-label', 'Escolher imagem do celular para ' + a.nome); bEsc.dataset.icone = 'pincel';
    bEsc.onclick = () => { falar('Escolha a imagem.'); A.escolherArte(perfilId, a.id); };
    fs.appendChild(bEsc);
    const bVer = document.createElement('button'); bVer.textContent = 'Mostrar esta arte (para quem enxerga conferir)'; bVer.setAttribute('aria-label', 'Mostrar a arte ' + a.nome + ' (para quem enxerga conferir)');
    bVer.onclick = () => mostrarArte(a.id);
    fs.appendChild(bVer);
    if (atual.url) {
      const bTirar = document.createElement('button'); bTirar.className = 'perigo'; bTirar.textContent = 'Tirar a imagem do celular'; bTirar.setAttribute('aria-label', 'Tirar a imagem do celular de ' + a.nome);
      bTirar.onclick = () => {
        A.apagarArquivoPerfil(perfilId, a.id);
        CFG.artes[a.id] = { modo: 'padrao', credito: arte(a.id).credito || '' }; salvarCfg(); aplicarAparencia(); montarArtes(); $(idSel).focus();
        falar('Imagem tirada. Voltou a arte do app.');
      };
      fs.appendChild(bTirar);
    }
    const idCred = 'arc-' + a.id;
    const rc = document.createElement('label'); rc.htmlFor = idCred; rc.dataset.rotulo = 'Arte por, ' + a.nome; rc.textContent = 'Arte por ';
    const rce = document.createElement('span'); rce.id = idCred + '-exp'; rce.textContent = '(nome de quem fez; aparece nos créditos)'; rc.appendChild(rce); fs.appendChild(rc);
    const cred = document.createElement('input'); cred.type = 'text'; cred.id = idCred; cred.setAttribute('aria-label', rc.dataset.rotulo); cred.setAttribute('aria-describedby', rce.id); cred.autocomplete = 'off'; cred.value = atual.credito || '';
    cred.onchange = () => { CFG.artes[a.id] = Object.assign({}, arte(a.id), { credito: cred.value.trim() }); salvarCfg(); };
    fs.appendChild(cred);
    caixa.appendChild(fs);
  });
}
window.arteEscolhida = (nome, url, erro) => {
  if (!url) { if (erro !== 'cancelado') falar('Não consegui usar esta imagem: ' + erro, true); return; }
  CFG.artes[nome] = Object.assign({}, arte(nome), { modo: 'celular', url }); salvarCfg();
  aplicarAparencia();
  if (telaAtual === 'aparencia') { montarArtes(); const s = $('ar-' + nome); if (s) s.focus(); }
  falar('Imagem guardada e já em uso.', true);
};
async function mostrarArte(id) {
  const p = $('ap-previa');
  const u = urlDaArte(id);
  p.innerHTML = '';
  if (u === null) { falar('Está escolhida Nenhuma.'); return; }
  let src = u;
  if (!u) {
    if (id === 'logo') src = 'data:image/svg+xml,' + encodeURIComponent(logoSvg(temaAtual().borda));
    else if (id === 'fundo') { falar('O fundo do app é o das cores do tema.'); return; }
    else {
      const c = document.createElement('canvas'); c.width = 350; c.height = 600;
      desenharVerso(c.getContext('2d'), 0, 0, 350, 600, null); src = c.toDataURL();
    }
  }
  const im = document.createElement('img'); im.src = src; im.alt = '';
  p.appendChild(im); p.hidden = false;
  falar('A arte está logo abaixo dos botões.');
}

// ---------------------------------------------------------------- Perfis
const nomeDoPerfil = (p) => (p && (p.nome || '').trim()) || (p && p.id === 'p1' ? 'Principal' : 'Sem nome');
let perfisEscolhendo = false; // aberta na abertura do app, para dizer quem vai atender

PREPARAR.perfis = () => {
  const ul = $('pf-lista');
  ul.innerHTML = '';
  perfis.forEach((p) => {
    const li = document.createElement('li');
    const b = document.createElement('button'); b.dataset.icone = 'perfil';
    const emUso = p.id === perfilId;
    b.textContent = nomeDoPerfil(p) + (emUso ? ' (em uso)' : '. Usar este perfil') + (p.senha ? ', com senha' : '');
    if (emUso) b.className = 'principal';
    b.onclick = () => { if (emUso) { if (perfisEscolhendo) { perfisEscolhendo = false; ir('inicio', true); } else falar('Este perfil já está em uso.'); } else trocarPerfil(p.id); };
    li.appendChild(b); ul.appendChild(li);
  });
  $('pf-titulo-uso').textContent = 'Perfil em uso: ' + nomeDoPerfil(perfilAtual());
  $('pf-apagar').hidden = perfis.length < 2;
  $('pf-perguntar').checked = localStorage.getItem('anima.perguntar') === '1';
};
$('pf-perguntar').onchange = () => localStorage.setItem('anima.perguntar', $('pf-perguntar').checked ? '1' : '0');
$('pf-acoes-abrir').onclick = () => {
  const d = $('pf-acoes-dialogo');
  d.onclose = () => { dialogoAberto = null; };
  dialogoAberto = d;
  d.showModal();
  setTimeout(() => $('pf-acoes-dialogo-titulo').focus(), 50);
};
$('pf-acoes-fechar').onclick = () => $('pf-acoes-dialogo').close();

async function conferirSenha(p) {
  if (!p.senha) return true;
  for (let tentativa = 0; tentativa < 3; tentativa++) {
    const s = await perguntar((tentativa ? 'Senha errada. ' : '') + 'Senha do perfil ' + nomeDoPerfil(p) + ':', { campo: true, rotulo: 'Senha (4 números)', sim: 'Entrar' });
    if (s == null) return false;
    if (s === p.senha) return true;
  }
  falar('Senha errada três vezes.', true);
  return false;
}
async function trocarPerfil(id) {
  const p = perfis.find((x) => x.id === id);
  if (!p || !(await conferirSenha(p))) return;
  localStorage.setItem('anima.perfil', id);
  sessionStorage.setItem('anima.trocou', '1');
  falar('Carregando o perfil ' + nomeDoPerfil(p) + '.', true);
  setTimeout(() => A.recarregar ? A.recarregar() : location.reload(), 400);
}
const novoIdPerfil = () => 'p' + Date.now().toString(36);
$('pf-novo').onclick = async () => {
  const nome = await perguntar('Nome do(a) oraculista do perfil novo:', { campo: true, rotulo: 'Nome', sim: 'Criar' });
  if (nome == null) return;
  if (!nome) { falar('Escreva um nome.', true); return; }
  const id = novoIdPerfil();
  perfis.push({ id, nome, criado: Date.now() }); salvarPerfis();
  localStorage.setItem(chaveReal('tarot.cfg', id), JSON.stringify({ oraculista: nome }));
  PREPARAR.perfis();
  if (await perguntar('Perfil ' + nome + ' criado, com a aparência e o som do app. Usar agora?', { sim: 'Usar agora', nao: 'Depois' })) trocarPerfil(id);
};
$('pf-renomear').onclick = async () => {
  const p = perfilAtual();
  const nome = await perguntar('Nome do(a) oraculista:', { campo: true, rotulo: 'Nome', valor: p.nome || '', sim: 'Mudar' });
  if (!nome) return;
  p.nome = nome; salvarPerfis(); CFG.oraculista = nome; salvarCfg();
  PREPARAR.perfis(); falar('Nome mudado para ' + nome + '.');
};
/** Troca o endereço dos arquivos de um perfil para o de outro (cópia, importação). */
function trocarEnderecos(cfg, de, para) {
  return JSON.parse(JSON.stringify(cfg).split('perfil/' + de + '/').join('perfil/' + para + '/'));
}
$('pf-duplicar').onclick = async () => {
  const p = perfilAtual();
  const nome = await perguntar('Nome do perfil novo (a cópia leva a aparência, as artes, o som e os ajustes; as tiragens guardadas e os materiais não vão):', { campo: true, rotulo: 'Nome', valor: (p.nome || '') + ' (cópia)', sim: 'Copiar' });
  if (!nome) return;
  const id = novoIdPerfil();
  A.copiarPerfil(perfilId, id);
  const cfg = trocarEnderecos(CFG, perfilId, id); cfg.oraculista = nome;
  localStorage.setItem(chaveReal('tarot.cfg', id), JSON.stringify(cfg));
  perfis.push({ id, nome, criado: Date.now() }); salvarPerfis();
  PREPARAR.perfis(); falar('Cópia criada: ' + nome + '.');
};
$('pf-senha').onclick = async () => {
  const p = perfilAtual();
  const s = await perguntar(p.senha ? 'Escreva a senha nova, ou deixe vazio e confirme para tirar a senha.' : 'Escreva uma senha de 4 números. Ela é pedida ao abrir o app e ao trocar para este perfil. Serve para ninguém entrar no seu perfil sem querer; não protege contra quem mexe nos arquivos do celular.', { campo: true, rotulo: 'Senha (4 números)', sim: 'Guardar' });
  if (s == null) return;
  if (!s) { delete p.senha; salvarPerfis(); falar('Senha tirada.'); PREPARAR.perfis(); return; }
  if (!/^\d{4}$/.test(s)) { falar('A senha precisa ter 4 números.', true); return; }
  const de2 = await perguntar('Repita a senha:', { campo: true, rotulo: 'Senha (4 números)', sim: 'Confirmar' });
  if (de2 !== s) { falar('As duas senhas não ficaram iguais. Nada mudou.', true); return; }
  p.senha = s; salvarPerfis(); PREPARAR.perfis(); falar('Senha guardada.');
};
function jsonDoPerfil() {
  const cfg = JSON.parse(JSON.stringify(CFG));
  delete cfg.chave; // a chave do Gemini não viaja
  return JSON.stringify({ app: 'anima', versao: 1, origem: perfilId, nome: nomeDoPerfil(perfilAtual()), cfg });
}
$('pf-mandar').onclick = () => { falar('Preparando o arquivo do perfil.'); A.exportarPerfil(perfilId, jsonDoPerfil(), nomeDoPerfil(perfilAtual()), 'mandar'); };
$('pf-guardar').onclick = () => { falar('Preparando o arquivo do perfil.'); A.exportarPerfil(perfilId, jsonDoPerfil(), nomeDoPerfil(perfilAtual()), 'guardar'); };
window.perfilExportado = (ok, msg) => { if (!ok) falar('Não consegui: ' + msg, true); else if (msg) falar(msg, true); };
$('pf-importar').onclick = () => { falar('Escolha o arquivo .zip do perfil.'); A.importarPerfil(); };
window.perfilImportado = (id, json, erro) => {
  if (!id) { falar('Não consegui abrir o perfil: ' + erro, true); return; }
  let d;
  try { d = JSON.parse(json); } catch (e) { falar('O arquivo do perfil veio estragado.', true); return; }
  const cfg = trocarEnderecos(d.cfg || {}, d.origem || 'x', id);
  localStorage.setItem(chaveReal('tarot.cfg', id), JSON.stringify(cfg));
  const nome = d.nome || cfg.oraculista || 'Perfil recebido';
  perfis.push({ id, nome, criado: Date.now() }); salvarPerfis();
  if (telaAtual === 'perfis') PREPARAR.perfis();
  falar('Perfil ' + nome + ' recebido. Ele está na lista de perfis.', true);
};
$('pf-apagar').onclick = async () => {
  const p = perfilAtual();
  if (perfis.length < 2) return;
  if (!(await perguntar('Apagar o perfil ' + nomeDoPerfil(p) + ', com as tiragens guardadas, os materiais, as artes e o som dele? Não dá para desfazer.', { sim: 'Apagar' }))) return;
  if (!(await conferirSenha(p))) return;
  CHAVES_DO_PERFIL.forEach((k) => localStorage.removeItem(chaveReal(k, p.id)));
  A.apagarPerfil(p.id);
  perfis = perfis.filter((x) => x.id !== p.id); salvarPerfis();
  // p1 usa as chaves antigas: se ele sai, as chaves sem sufixo ficam sem dono e são limpas acima
  const prox = perfis[0];
  localStorage.setItem('anima.perfil', prox.id);
  sessionStorage.setItem('anima.trocou', '1');
  falar('Perfil apagado. Abrindo o perfil ' + nomeDoPerfil(prox) + '.', true);
  setTimeout(() => A.recarregar ? A.recarregar() : location.reload(), 600);
};

// ---------------------------------------------------------------- Monte animado (só desenho; o som e a vibração contam o mesmo)
const MONTE = { estado: 'parado', inicio: 0, ultimoMexer: 0, verso: null, baralhoId: '', faiscas: [], quadro: 0, cadeado: 0 };
async function prepararMonteAnimado(b) {
  MONTE.baralhoId = b ? b.id : '';
  MONTE.prop = b ? b.proporcao : 0.6;
  MONTE.verso = b ? await imagemDoVerso(b) : null;
  MONTE.estado = 'parado'; MONTE.cadeado = 0; MONTE.faiscas = [];
  desenharMonte(performance.now());
}
window.animacaoMonte = (evento, forca, intervalo) => {
  const agora = performance.now();
  if (evento === 'entrar') { prepararMonteAnimado(baralhoDoMonte || acharBaralho(leitura && leitura.baralhoId)); return; }
  if (evento === 'mexer') {
    // cada ida ou volta do balanço é um riffle inteiro, mais curto quanto mais rápido
    MONTE.estado = 'mexendo'; MONTE.inicio = agora;
    MONTE.dur = Math.max(200, Math.min(700, Number(intervalo) || 450));
    MONTE.caem = Math.round(8 + Math.min(14, (forca || 5) * 0.8));
    MONTE.lado = -(MONTE.lado || 1);
    MONTE.ultimoMexer = agora;
    if (nivelAnimacao() !== 'nenhuma') for (let i = 0; i < Math.min(6, 2 + (forca || 5) / 4); i++) MONTE.faiscas.push({ x: 0.5 + (Math.random() - 0.5) * 0.5, y: 0.55, vx: (Math.random() - 0.5) * 0.004, vy: -0.002 - Math.random() * 0.004, vida: 1 });
  } else if (evento === 'parar') { MONTE.estado = 'parado'; }
  else if (evento === 'cortar') { MONTE.estado = 'cortando'; MONTE.inicio = agora; }
  else if (evento === 'travar') { MONTE.estado = 'parado'; MONTE.cadeado = agora; }
  else if (evento === 'destravar') { MONTE.cadeado = 0; }
  laçoDoMonte();
};
let laçoLigado = false;
function laçoDoMonte() {
  if (laçoLigado) return;
  laçoLigado = true;
  let ultimoQuadro = 0;
  const passo = (t) => {
    if (telaAtual !== 'embaralhar') { laçoLigado = false; return; }
    // economia: no máximo 60 desenhos por segundo, mesmo com a tela a 120
    if (CFG.economia !== false && t - ultimoQuadro < 15) { requestAnimationFrame(passo); return; }
    ultimoQuadro = t;
    if (MONTE.estado === 'mexendo' && t - MONTE.inicio > (MONTE.dur || 450) + 120) MONTE.estado = 'parado';
    if (MONTE.estado === 'cortando' && t - MONTE.inicio > 900) MONTE.estado = 'parado';
    desenharMonte(t);
    const seguir = MONTE.estado !== 'parado' || MONTE.faiscas.length || (MONTE.cadeado && t - MONTE.cadeado < 900);
    if (seguir && nivelAnimacao() !== 'nenhuma') requestAnimationFrame(passo);
    else { laçoLigado = false; desenharMonte(t); }
  };
  requestAnimationFrame(passo);
}
function desenharMonte(t) {
  const cv = $('emb-canvas');
  if (!cv) return;
  const ctx = cv.getContext('2d'), W = cv.width, H = cv.height;
  ctx.clearRect(0, 0, W, H);
  const anima = nivelAnimacao() !== 'nenhuma';
  const ch = H * 0.62, cw = Math.min(W * 0.3, ch * (MONTE.prop || 0.6));
  const cx = W / 2, cy = H * 0.52;
  const carta = (x, y, giro, alpha) => {
    ctx.save(); ctx.globalAlpha = alpha == null ? 1 : alpha;
    ctx.translate(x, y); ctx.rotate(giro || 0);
    ctx.shadowColor = 'rgba(0,0,0,0.45)'; ctx.shadowBlur = 10; ctx.shadowOffsetY = 3;
    caixaArredondada(ctx, -cw / 2, -ch / 2, cw, ch, cw * 0.05); ctx.fillStyle = '#000'; ctx.fill();
    ctx.shadowColor = 'transparent';
    desenharVerso(ctx, -cw / 2, -ch / 2, cw, ch, MONTE.verso);
    ctx.lineWidth = 1.5; ctx.strokeStyle = 'rgba(255,255,255,0.25)'; caixaArredondada(ctx, -cw / 2, -ch / 2, cw, ch, cw * 0.05); ctx.stroke();
    ctx.restore();
  };
  const pilha = (x, y, n, giro, curva) => { for (let k = 0; k < n; k++) carta(x - k * 0.6, y - k * 1.1, (giro || 0) * (1 + (curva || 0) * k / n), 1); };
  const suave = (p) => p < 0 ? 0 : p > 1 ? 1 : p * p * (3 - 2 * p);
  if (MONTE.estado === 'mexendo' && anima) {
    // riffle: o monte se abre em duas metades, os polegares soltam as cartas intercaladas no meio, e as metades se juntam empurradas
    const p = Math.min(1, (t - MONTE.inicio) / (MONTE.dur || 450));
    const abre = suave(p / 0.22) * (1 - suave((p - 0.82) / 0.18));
    const balanco = (MONTE.lado || 1) * cw * 0.08 * Math.sin(p * Math.PI);
    const dx = cw * 0.78 * abre, n = MONTE.caem || 12;
    const soltas = Math.floor(suave((p - 0.2) / 0.62) * n);
    const resto = Math.max(1, Math.round((n - soltas) / 2 / 1.5));
    // no centro, as cartas que já caíram, uma de cada lado, um pouco desencontradas
    for (let k = 0; k < soltas; k++) carta(cx + balanco + (k % 2 ? 1 : -1) * cw * 0.06 * (1 - suave((p - 0.82) / 0.18)), cy + 4 - k * 0.9, (k % 2 ? 0.03 : -0.03), 1);
    // as metades, curvadas pelos polegares
    pilha(cx + balanco - dx, cy - soltas * 0.9 - 6 * abre, resto, -0.2 * abre, 0.6);
    pilha(cx + balanco + dx, cy - soltas * 0.9 - 6 * abre, resto, 0.2 * abre, 0.6);
    // a carta caindo agora, de um lado ou do outro
    if (p > 0.2 && p < 0.82 && soltas < n) {
      const fr = (suave((p - 0.2) / 0.62) * n) % 1, lado = soltas % 2 ? 1 : -1;
      carta(cx + balanco + lado * dx * (1 - fr), cy - soltas * 0.9 - 8 * (1 - fr), lado * 0.2 * (1 - fr), 1);
    }
  } else if (MONTE.estado === 'cortando' && anima) {
    // corte: a metade de cima vai para a direita e desce na mesa; a de baixo sobe por cima dela; o monte volta ao centro
    const p = Math.min(1, (t - MONTE.inicio) / 900);
    const a1 = suave(p / 0.4), a2 = suave((p - 0.4) / 0.35), a3 = suave((p - 0.78) / 0.22);
    const direita = cx + cw * 0.95 * (1 - a3), esquerda = cx - cw * 0.0;
    // metade de cima: sobe, vai para a direita, desce
    const xCima = cx + (direita - cx) * a1, yCima = cy - 7 - Math.sin(a1 * Math.PI) * ch * 0.18 + 7 * a1;
    // metade de baixo: depois, sobe e pousa em cima da outra
    const xBaixo = esquerda + (direita - esquerda) * a2, yBaixo = cy - Math.sin(a2 * Math.PI) * ch * 0.2 - 7 * a2;
    if (a2 > 0.5) { pilha(xCima, yCima, 5, 0.05 * (1 - a1)); pilha(xBaixo, yBaixo, 5, -0.12 * Math.sin(a2 * Math.PI)); }
    else { pilha(xBaixo, yBaixo, 5, -0.12 * Math.sin(a2 * Math.PI)); pilha(xCima, yCima, 5, 0.15 * Math.sin(a1 * Math.PI)); }
  } else {
    for (let k = 0; k < 10; k++) carta(cx - k * 0.7, cy - k * 1.1, (k % 3 - 1) * 0.006, 1);
  }
  // faíscas douradas
  const ouro = temaAtual().borda;
  MONTE.faiscas = MONTE.faiscas.filter((f) => f.vida > 0);
  MONTE.faiscas.forEach((f) => {
    f.x += f.vx; f.y += f.vy; f.vida -= 0.025;
    ctx.globalAlpha = Math.max(0, f.vida); ctx.fillStyle = ouro;
    ctx.beginPath(); ctx.arc(f.x * W, f.y * H, 2.2, 0, Math.PI * 2); ctx.fill();
  });
  ctx.globalAlpha = 1;
  if (leitura && leitura.travado) {
    // cadeado dourado em cima do monte
    const s = MONTE.cadeado && anima ? Math.max(0.05, Math.min(1, (t - MONTE.cadeado) / 300)) : 1;
    const x = cx + cw * 0.62, y = cy - ch * 0.55, r = 16 * s;
    ctx.strokeStyle = ouro; ctx.fillStyle = ouro; ctx.lineWidth = 4;
    ctx.beginPath(); ctx.arc(x, y - r * 0.4, r * 0.6, Math.PI, 0); ctx.stroke();
    caixaArredondada(ctx, x - r, y - r * 0.4, r * 2, r * 1.5, 4); ctx.fill();
  }
}

// ---------------------------------------------------------------- Mesa: a carta tirada aparece virando
let ultimaVista = '';
window.aoAtualizarMesa = (l) => {
  const ordem = l.ordemTirada || [];
  const pos = ordem.length ? ordem[ordem.length - 1] : -1;
  const c = pos >= 0 ? l.cartas[pos] : null;
  const chave = l.id + ':' + ordem.length + ':' + (c ? c.id : '');
  const caixa = $('mesa-visual');
  if (chave !== ultimaVista) {
    ultimaVista = chave;
    caixa.innerHTML = '';
    const b = baralhoDaCarta(l, c);
    const u = c && b ? urlCarta(b, acharCarta(b, c.id) || c) : '';
    if (u && !CFG.simples) {
      const im = document.createElement('img'); im.className = 'carta-virando'; im.alt = ''; im.src = u;
      if (c.inv) im.style.rotate = '180deg';
      caixa.appendChild(im);
    }
  }
  atualizarLinkNaMesa(l);
  if (l.link) agendarEnvio(l);
};

// ---------------------------------------------------------------- Link da mesa para o consulente
const linkValido = (l) => l && l.link && l.link.expira > Date.now();
function atualizarLinkNaMesa(l) {
  const est = $('m-link-estado');
  if (!est) return;
  const ok = linkValido(l);
  est.textContent = ok
    ? 'Link ativo até ' + new Date(l.link.expira).toLocaleDateString('pt-BR') + '. O consulente vê cada carta aparecer na hora em que você tira, e ouve o sino do seu perfil ao entrar.'
    : 'Ainda não há link desta tiragem. O consulente abre no navegador, sem instalar nada.';
  $('m-link-mandar').textContent = ok ? 'Mandar o link da mesa de novo' : 'Criar e mandar o link da mesa para o consulente';
  $('m-link-copiar').hidden = !ok; $('m-link-apagar').hidden = !ok;
  $('m-link-dias').value = String(CFG.linkDias || 7);
  $('m-link-dias').parentElement && ($('m-link-dias').hidden = ok, $('m-link-dias').previousElementSibling.hidden = ok);
}
$('m-link-dias').onchange = () => { CFG.linkDias = Number($('m-link-dias').value); salvarCfg(); };

async function chamar(metodo, caminho, corpo, segredo, tipo) {
  const cab = {};
  if (segredo) cab.Authorization = 'Bearer ' + segredo;
  if (corpo != null && !tipo) cab['Content-Type'] = 'application/json';
  if (tipo) cab['Content-Type'] = tipo;
  const r = await fetch(SERVIDOR_MESA + caminho, { method: metodo, headers: cab, body: corpo == null ? undefined : (tipo ? corpo : JSON.stringify(corpo)) });
  if (!r.ok) throw new Error('o servidor respondeu ' + r.status);
  const t = r.headers.get('content-type') || '';
  return t.includes('json') ? r.json() : r.text();
}
/** Foto de carta de baralho próprio, reduzida (o servidor guarda pouco). */
async function blobDaImagem(url, lado) {
  const im = await carregarImagem(url);
  if (!im) return null;
  const s = Math.min(1, lado / Math.max(im.width, im.height));
  const c = document.createElement('canvas'); c.width = Math.round(im.width * s); c.height = Math.round(im.height * s);
  c.getContext('2d').drawImage(im, 0, 0, c.width, c.height);
  return new Promise((ok) => c.toBlob(ok, 'image/jpeg', 0.85));
}
async function enviarArquivosDaMesa(l) {
  const L = l.link, b = acharBaralho(l.baralhoId);
  L.enviados = L.enviados || {};
  // som do perfil (só o "meu som": os outros o consulente já tem)
  if (CFG.somAbertura === 'meu' && CFG.somMeu && CFG.somMeu.url && L.enviados.som !== CFG.somMeu.url) {
    try {
      const r = await fetch(CFG.somMeu.url); const blob = await r.blob();
      if (blob.size <= 1800000) { await chamar('PUT', '/api/mesa/' + L.id + '/arquivo/som', blob, L.segredo, blob.type || 'audio/mpeg'); L.enviados.som = CFG.somMeu.url; }
    } catch (e) { /* o consulente ouve a tigela */ }
  }
  const ul = urlDaArte('logo');
  if (ul && L.enviados.logo !== ul) {
    try { const blob = await blobDaImagem(ul, 512); if (blob) { await chamar('PUT', '/api/mesa/' + L.id + '/arquivo/logo', blob, L.segredo, 'image/jpeg'); L.enviados.logo = ul; } } catch (e) { /* fica o logo do app */ }
  }
  for (const c of l.cartas) {
    const bc = baralhoDaCarta(l, c);
    if (!c || !bc || bc.embutido || L.enviados[nomeArqCarta(c)]) continue;
    const cc = acharCarta(bc, c.id);
    const u = cc ? urlCarta(bc, cc) : '';
    if (!u) continue;
    try { const blob = await blobDaImagem(u, 700); if (blob) { await chamar('PUT', '/api/mesa/' + L.id + '/arquivo/' + nomeArqCarta(c), blob, L.segredo, 'image/jpeg'); L.enviados[nomeArqCarta(c)] = 1; } } catch (e) { /* a carta aparece só com o nome */ }
  }
}
/** Nome do arquivo da carta no servidor da mesa (a de clarificação leva o baralho junto, para não trocar com outra do mesmo id). */
const nomeArqCarta = (c) => ('c-' + (c.b ? c.b.slice(-10) + '-' : '') + c.id).slice(0, 60);
function estadoParaCliente(l) {
  const b = acharBaralho(l.baralhoId), t = temaAtual(), L = l.link;
  const img = (c) => {
    if (!c) return '';
    const bc = baralhoDaCarta(l, c);
    if (bc && bc.embutido) return '/carta/' + bc.pasta + '/' + c.id + '.jpg';
    return L.enviados && L.enviados[nomeArqCarta(c)] ? '/api/mesa/' + L.id + '/arquivo/' + nomeArqCarta(c) : '';
  };
  const ul = urlDaArte('logo');
  return {
    titulo: l.tiragem.nome, cliente: l.cliente || '', oraculista: (CFG.oraculista || '').trim(), data: l.data,
    baralho: l.baralhoNome, prop: b ? b.proporcao : 0.6, explica: l.tiragem.explica || '',
    pos: l.tiragem.pos.map((p, i) => ({ x: p.x, y: p.y, r: p.r || 0, sobre: p.sobre, papel: p.segundo ? '' : papelDaPosicao(l, i), extra: !!p.extra, rot: prefixoPosicao(l, i), segundo: !!p.segundo, espaco: p.segundo ? papelClar(l, p) : '' })),
    cartas: l.cartas.map((c) => (c ? { nome: c.nome, inv: !!c.inv, img: img(c) } : null)),
    som: CFG.somAbertura === 'meu' ? (L.enviados && L.enviados.som ? 'meu' : 'tigela-eletronica') : CFG.somAbertura,
    volume: Number(CFG.volumeAbertura) / 100,
    tema: { fundo: t.fundo, fundo2: t.fundo2, texto: t.texto, borda: t.borda, cartao: t.cartao },
    logo: ul === null ? 'nenhum' : (ul && L.enviados && L.enviados.logo ? 'arquivo' : 'padrao'),
    expira: L.expira
  };
}
let envioRelogio = 0, enviando = false, enviarDeNovo = false;
function agendarEnvio(l) {
  if (!linkValido(l)) return;
  clearTimeout(envioRelogio);
  envioRelogio = setTimeout(() => enviarEstado(l), 350);
}
async function enviarEstado(l) {
  if (enviando) { enviarDeNovo = true; return; }
  enviando = true;
  try {
    await enviarArquivosDaMesa(l);
    await chamar('PUT', '/api/mesa/' + l.link.id + '/estado', estadoParaCliente(l), l.link.segredo);
    l.link.falhou = false;
  } catch (e) {
    if (!l.link.falhou) falar('O link do consulente não recebeu a última carta: sem internet? Tento de novo na próxima carta.', false);
    l.link.falhou = true;
  } finally {
    enviando = false;
    if (enviarDeNovo) { enviarDeNovo = false; enviarEstado(l); }
  }
}
function guardarLeituraDaMesa(l) {
  if (mesaSoLeitura) {
    const i = historico.findIndex((h) => h.id === l.id);
    if (i >= 0) { historico[i].link = l.link; guardar('tarot.historico', historico); }
  } else salvarLeitura();
}
$('m-link-mandar').onclick = async () => {
  const l = leituraNaMesa;
  try {
    if (!linkValido(l)) {
      falar('Criando o link.');
      const dias = Number(CFG.linkDias || 7);
      const r = await chamar('POST', '/api/mesa', { dias });
      l.link = { id: r.id, segredo: r.segredo, url: SERVIDOR_MESA + '/m/' + r.id, expira: r.expira || Date.now() + dias * 864e5, enviados: {} };
      guardarLeituraDaMesa(l);
    }
    await enviarEstado(l);
    guardarLeituraDaMesa(l);
    atualizarLinkNaMesa(l);
    const quem = (CFG.oraculista || '').trim();
    const texto = 'Acompanhe a sua leitura' + (quem ? ' com ' + quem : '') + ' ao vivo, pelo navegador: ' + l.link.url;
    A.mandarTexto(texto);
  } catch (e) {
    falar('Não consegui criar o link: ' + (e.message || 'sem internet') + '. Confira a internet e tente de novo.', true);
  }
};
$('m-link-copiar').onclick = () => {
  const l = leituraNaMesa;
  if (!linkValido(l)) return;
  falar(A.copiarTexto(l.link.url) ? 'Link copiado.' : 'Não consegui copiar.');
};
$('m-link-apagar').onclick = async () => {
  const l = leituraNaMesa;
  if (!l.link) return;
  if (!(await perguntar('Apagar o link? O consulente deixa de ver a mesa na hora.', { sim: 'Apagar' }))) return;
  try { await chamar('DELETE', '/api/mesa/' + l.link.id, null, l.link.segredo); } catch (e) { /* se não deu, ele some sozinho no prazo */ }
  delete l.link; guardarLeituraDaMesa(l); atualizarLinkNaMesa(l);
  falar('Link apagado.');
};

// ---------------------------------------------------------------- Créditos das artes e dos sons
const prepararComoOriginal = PREPARAR.como;
PREPARAR.como = () => {
  prepararComoOriginal();
  const cx = $('como-creditos-artes');
  if (!cx) return;
  cx.innerHTML = '';
  ARTES.forEach((a) => {
    const at = arte(a.id);
    let quem = '';
    if (at.modo === 'encomendada' && ARTES_ENCOMENDADAS[a.id]) quem = ARTES_ENCOMENDADAS[a.id].autor + (ARTES_ENCOMENDADAS[a.id].licenca ? ' (' + ARTES_ENCOMENDADAS[a.id].licenca + ')' : '');
    if (at.credito) quem = at.credito;
    if (!quem) return;
    const p = document.createElement('p'); p.textContent = a.nome.replace(/ \(.*\)$/, '') + ': arte de ' + quem + '.';
    cx.appendChild(p);
  });
};

// ---------------------------------------------------------------- Começo
(async function comecar() {
  aplicarAparencia();
  // PREPARAR.inicio() só é chamado depois, em consulta-mesa.js (o último arquivo que o envolve)
  const trocou = sessionStorage.getItem('anima.trocou') === '1';
  sessionStorage.removeItem('anima.trocou');
  const p = perfilAtual();
  if (!trocou && p.senha) {
    // a senha vem antes da abertura; quem não sabe a senha escolhe outro perfil
    const ok = await conferirSenha(p);
    if (!ok) { perfisEscolhendo = true; ir('perfis', true); falar('Escolha o perfil.', true); return; }
  }
  await abertura();
  if (!trocou && localStorage.getItem('anima.perguntar') === '1' && perfis.length > 1) {
    setTimeout(() => { perfisEscolhendo = true; ir('perfis'); falar('Quem vai atender? Escolha o perfil.', true); }, 3300);
  }
})();
