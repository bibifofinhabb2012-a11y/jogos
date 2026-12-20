'use strict';
const $ = id => document.getElementById(id);
const temAndroid = typeof window.Android !== 'undefined';
const A = temAndroid ? window.Android : null;

// ---------- falar ----------
let ultimoAnuncio = 0;
// Enquanto o cursor nativo aplica uma ação, o que seria falado vai junto na resposta (a página fica por baixo, sem voz).
let capturaFala = null;
// Sem role="status": com ele o TalkBack dizia a palavra "status" depois de cada aviso (2.8, como no Ânima 1.12).
// O texto some depois de lido, para não ser achado ao passar o dedo; quem enxerga vê o aviso numa faixa embaixo.
let relogioAnuncio = 0, relogioAviso = 0;
function anunciar(t) {
  if (capturaFala && t) capturaFala.push(String(t));
  const s = $('status');
  // muda o texto mesmo se for igual, para o leitor de tela falar de novo
  s.textContent = '';
  setTimeout(() => { s.textContent = t; }, 50);
  clearTimeout(relogioAnuncio);
  relogioAnuncio = setTimeout(() => { s.textContent = ''; }, 2500 + String(t).length * 60);
  const v = $('aviso-visivel');
  if (v && t) {
    v.textContent = t; v.hidden = false;
    clearTimeout(relogioAviso);
    relogioAviso = setTimeout(() => { v.hidden = true; }, Math.min(9000, 3500 + String(t).length * 45));
  }
  ultimoAnuncio = Date.now();
}
function falarTempo(ms) {
  const s = Math.max(0, ms) / 1000;
  const fmt = x => (Math.round(x * 10) / 10).toString().replace('.', ',');
  if (s < 59.95) return fmt(s) + (Math.round(s * 10) === 10 ? ' segundo' : ' segundos');
  const m = Math.floor(s / 60), r = s - m * 60;
  return m + (m === 1 ? ' minuto' : ' minutos') + (r >= 0.05 ? ' e ' + fmt(r) + ' segundos' : '');
}
function relogio(ms) { const s = Math.round(ms / 1000); return Math.floor(s / 60) + ':' + String(s % 60).padStart(2, '0'); }

// ---------- telas ----------
let telaAtual = 'inicio';
/** Tela dona da câmera: na tela de ajustes vale a de origem; na de bipes, nenhuma (o guia fica calado). */
function cam() { return telaAtual === 'ajustes' ? origemAjustes : telaAtual; }
// volume +, volume −, câmera, botão de fone, tocar/pausar, tocar
const TECLAS_CONTROLE = [24, 25, 27, 79, 85, 126];
function atualizarControle() {
  if (!A || !A.capturarControle) return;
  const quer = (((cam() === 'gravar' && modoCamera !== 'webcam') || cam() === 'live') && CFG.controle === 'sim') || (telaAtual === 'slides' && typeof slMarcando !== 'undefined' && slMarcando);
  A.capturarControle(quer ? TECLAS_CONTROLE.concat(CFG.teclasAprendidas || []).join(',') : '');
}
/**
 * Lê um tempo escrito: "1:30" ou "1 30" são minutos e segundos; "45", "12,5" e "12.5" são só segundos (a vírgula e o
 * ponto nunca separam minutos). Devolve milissegundos, ou null se não entender. Uma regra só para o app inteiro (4.1).
 */
function lerTempo(r) {
  if (r === null || r === undefined) return null;
  const x = /^\s*(?:(\d+)\s*[: ]\s*)?(\d+(?:[.,]\d+)?)\s*$/.exec(r);
  if (!x) return null;
  return Math.round(((+x[1] || 0) * 60 + parseFloat(x[2].replace(',', '.'))) * 1000);
}
/** Pergunta com campo de texto; devolve o texto, ou null se cancelar. */
function perguntar(titulo, valor, tipo) {
  return new Promise(ok => {
    const d = $('pergunta');
    $('pg-titulo').textContent = titulo;
    $('pg-valor').value = valor || ''; $('pg-valor').inputMode = tipo || 'text';
    const fim = v => { d.onclose = null; if (d.open) d.close(); ok(v); };
    $('pg-cancelar').onclick = () => fim(null);
    d.onclose = () => fim(d.returnValue === 'ok' ? $('pg-valor').value : null);
    d.returnValue = '';
    d.showModal();
    setTimeout(() => $('pg-valor').focus(), 60);
  });
}
function mostrar(nome, foco) {
  // 4.0: o início tem só 3 portas; quem pede 'inicio' com o foco num botão de outra tela (Gravar, Projetos) vai para a tela dele
  if (nome === 'inicio' && foco && $(foco)) { const t = $(foco).closest('.tela'); if (t && t.id !== 'tela-inicio') nome = t.id.slice(5); }
  for (const t of document.querySelectorAll('.tela')) t.hidden = t.id !== 'tela-' + nome;
  telaAtual = nome;
  atualizarControle();
  const alvo = foco ? $(foco) : $('t-' + nome);
  if (nome === 'projeto' && typeof abaAoAbrir === 'function') selecionarAba(abaAoAbrir(foco), false);
  if (nome !== 'projeto' && typeof pararFaixa === 'function') pararFaixa();
  if (nome !== 'projeto' && typeof pararProjetoInteiro === 'function') pararProjetoInteiro();
  if (nome !== 'montagem' && typeof pararOuvirMt === 'function') pararOuvirMt();
  if (nome !== 'slides' && typeof slPararTudo === 'function' && S) slPararTudo();
  if (typeof atualizarPalco === 'function') atualizarPalco();
  if (alvo) setTimeout(() => alvo.focus(), 60);
}

// ---------- dados ----------
const CFG_LIVE = {
  ytServidor: 'rtmps://a.rtmps.youtube.com:443/live2', ytChave: '', ytCanal: '', ytApi: '',
  twServidor: 'rtmps://ingest.global-contribute.live-video.net:443/app', twChave: '', twCanal: '',
  fbServidor: 'rtmps://live-api-s.facebook.com:443/rtmp/', fbChave: '',
  outroNome: '', outroServidor: '', outroChave: '',
  liveDestinos: [], liveFormato: 'pe', liveQualidade: '720', liveComentarios: 'voz', liveVelVoz: '1.3', liveCopia: 'sim', liveGuia: 'bipes', liveFiltro: 'nenhum'
};
const CAMERA_PADRAO = { lanterna: 'desligada', forca: '', zoom: '1', exposicao: '0', foco: 'auto', brancos: 'auto', estabilizacao: 'nao', sessenta: 'nao', espelhar: 'nao', temporizador: '0', luzTela: 'nao',
  estilo: 'nenhum', dataFoto: 'estilo', iso: 'auto', obturador: 'auto', distancia: 'auto' };
const CFG_PADRAO = { controle: 'sim', controleLive: 'estado', teclasAprendidas: [], ...CFG_LIVE, camera: { ...CAMERA_PADRAO }, descricao: 'rapido', chave: '', modelo: 'gemini-4-hydrogen', modeloImagem: 'gemini-nano-banana-2.1', pixabay: '', pexels: '', fonteFundo: 'pixabay', qualidade: '1080', guiaAntes: 'falado', guiaGravando: 'bipes', bipesDirecao: 'sim', volumeBipes: 'medio', alvo: 'pessoas', frente: false };
let CFG = Object.assign({}, CFG_PADRAO);
let projetos = [];
try { CFG = Object.assign(CFG, JSON.parse(localStorage.getItem('cena.config') || '{}')); } catch (e) { /* padrão */ }
CFG.camera = Object.assign({ ...CAMERA_PADRAO }, CFG.camera || {});
// 1.5: vibração deu lugar aos bipes (celular no suporte)
if (!CFG.migrouBipes) { if (CFG.guiaGravando === 'vibracao') CFG.guiaGravando = 'bipes'; if (CFG.liveGuia === 'vibracao') CFG.liveGuia = 'bipes'; CFG.migrouBipes = true; }
try { projetos = JSON.parse(localStorage.getItem('cena.projetos') || '[]'); } catch (e) { projetos = []; }
function salvar() {
  try {
    localStorage.setItem('cena.config', JSON.stringify(CFG));
    localStorage.setItem('cena.projetos', JSON.stringify(projetos));
  } catch (e) { anunciar('Não consegui guardar: a memória do app está cheia.'); }
}
const novoId = () => Date.now().toString(36) + Math.random().toString(36).slice(2, 6);

let P = null;        // projeto aberto
let iClipe = -1;     // clipe aberto
const historico = {}; // desfazer, por projeto
function lembrar(frase) {
  if (!P) return;
  const h = historico[P.id] = historico[P.id] || [], r = rotulosHistorico[P.id] = rotulosHistorico[P.id] || [];
  h.push(JSON.stringify(P)); r.push(frase || '');
  if (h.length > 40) { h.shift(); r.shift(); }
}
const rotulosHistorico = {};
function desfazer() {
  const h = P && historico[P.id];
  if (!h || !h.length) { anunciar('Nada para desfazer.'); return false; }
  const antigo = JSON.parse(h.pop());
  const rot = (rotulosHistorico[P.id] || []).pop();
  Object.keys(P).forEach(k => delete P[k]);
  Object.assign(P, antigo);
  salvar();
  anunciar(rot ? 'Desfeito: ' + rot + '.' : 'Desfeito.');
  return true;
}

function duracaoClipe(c) { return Math.max(0, c.fim - c.ini); }
function vel(c) { return (c.efeitos && c.efeitos.velocidade) || 1; }
function duracaoFinal(c) { return duracaoClipe(c) / vel(c); }
function duracaoProjeto(p) { return p.clipes.reduce((s, c) => s + duracaoFinal(c), 0); }
function novoProjeto(nome) {
  const d = new Date();
  const p = { id: novoId(), nome: nome || 'Vídeo de ' + d.getDate() + '/' + (d.getMonth() + 1) + ' às ' + d.getHours() + 'h' + String(d.getMinutes()).padStart(2, '0'), criado: Date.now(), clipes: [], faixas: [], versaoFaixas: 41 };
  projetos.unshift(p); salvar();
  return p;
}
function clipeDe(info, origem) {
  return {
    id: novoId(), uri: info.uri, nome: info.nome || '', ini: 0, fim: info.duracao || 0, fonteDur: info.duracao || 0,
    largura: info.largura || 0, altura: info.altura || 0, temAudio: info.temAudio !== false,
    volume: 100, textos: [], origem, quando: Date.now(), desc: ''
  };
}

// ---------- início ----------
function desenharInicio() {
  const l = $('lista-projetos'); l.textContent = '';
  for (const p of projetos) l.appendChild(itemProjeto(p));
  $('sem-projetos').hidden = projetos.length > 0;
  $('porta-projetos-desc').textContent = projetos.length ? 'Você tem ' + (projetos.length === 1 ? '1 projeto' : projetos.length + ' projetos') + '. Abra um ou crie outro.' : 'Crie o primeiro projeto. Aqui ficam todos os seus vídeos em edição.';
}
