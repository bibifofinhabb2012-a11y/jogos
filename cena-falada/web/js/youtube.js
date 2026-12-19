'use strict';
// ---------- busca não oficial no YouTube (4.0, fase 2: tela) ----------
// O motor é o BuscaYoutube.java (NewPipe Extractor). Aqui: aviso dos riscos, busca, lista que fala tudo, detalhe e ouvir.
// Baixar para o projeto é a fase 3.
let ytOrigem = 'projetos';            // de onde abriu: 'projeto' (aba Mídia) ou 'projetos' (tela Projetos)
let ytPedido = 0, ytItens = [], ytTemMais = false, ytAberto = null, ytOuvindo = false, ytDetalhePedido = 0;

const REGEX_LINK_YT = /^\s*(https?:\/\/)?((www|m|music)\.)?(youtube\.com|youtu\.be)\/\S+\s*$/i;

// ---- textos em português ----
function ytViews(n) {
  if (n === undefined || n < 0) return '';
  const f = x => (Math.round(x * 10) / 10).toString().replace('.', ',');
  if (n < 1000) return n + (n === 1 ? ' visualização' : ' visualizações');
  if (n < 1e6) return f(n / 1000) + ' mil visualizações';
  if (n < 1e9) { const m = n / 1e6; return f(m) + (Math.round(m * 10) / 10 === 1 ? ' milhão' : ' milhões') + ' de visualizações'; }
  return f(n / 1e9) + ' bilhões de visualizações';
}
function ytQuando(ms) {
  if (!ms) return '';
  const d = (Date.now() - ms) / 1000;
  if (d < 0) return '';
  const un = (n, s, p) => 'há ' + n + ' ' + (n === 1 ? s : p);
  if (d < 3600) return un(Math.max(1, Math.round(d / 60)), 'minuto', 'minutos');
  if (d < 86400) return un(Math.round(d / 3600), 'hora', 'horas');
  if (d < 86400 * 30) return un(Math.round(d / 86400), 'dia', 'dias');
  if (d < 86400 * 365) return un(Math.round(d / (86400 * 30)), 'mês', 'meses');
  return un(Math.round(d / (86400 * 365)), 'ano', 'anos');
}
function ytTextoItem(it, n) {
  const p = [];
  if (n) p.push('Resultado ' + n);
  p.push(it.titulo);
  if (it.canal) p.push('de ' + it.canal);
  if (it.ao_vivo) p.push('ao vivo');
  else if (it.duracao > 0) p.push(falarTempo(it.duracao));
  if (it.curto) p.push('vídeo curto');
  const v = ytViews(it.views); if (v) p.push(v);
  const q = ytQuando(it.quando); if (q) p.push(q);
  return p.join(', ') + '.';
}

// ---- abrir e fechar ----
function abrirYoutube(origem) {
  ytOrigem = origem;
  mostrar('youtube');
  const viu = !!CFG.ytAviso;
  $('yt-aviso').hidden = viu;
  $('yt-busca').hidden = !viu;
  $('b-yt-riscos').hidden = !viu;
  const alvo = viu ? 'yt-texto' : 'h-yt-aviso';
  setTimeout(() => $(alvo).focus(), 80);
}
$('b-yt-abrir').onclick = () => abrirYoutube('projeto');
$('b-yt-abrir-hub').onclick = () => abrirYoutube('projetos');
$('b-yt-entendi').onclick = () => {
  CFG.ytAviso = true; salvar();
  $('yt-aviso').hidden = true; $('yt-busca').hidden = false; $('b-yt-riscos').hidden = false;
  anunciar('Certo. Digite o que buscar ou cole um link.');
  setTimeout(() => $('yt-texto').focus(), 80);
};
$('b-yt-riscos').onclick = () => {
  pararYoutube();
  $('yt-aviso').hidden = false; $('yt-busca').hidden = true; $('b-yt-riscos').hidden = true;
  setTimeout(() => $('h-yt-aviso').focus(), 80);
};
function pararYoutube() { if (ytOuvindo && A) A.fecharTocador(); ytOuvindo = false; $('b-yt-ouvir').textContent = 'Ouvir um pedaço, direto da internet'; }
$('b-voltar-youtube').onclick = () => {
  pararYoutube();
  if (ytOrigem === 'projeto' && P) abrirProjeto(P, 'b-yt-abrir');
  else { desenharInicio(); mostrar('projetos', 'b-yt-abrir-hub'); }
};
{
  // saindo da tela por qualquer caminho, o som para
  const antes = mostrar;
  mostrar = function (nome, foco) { if (nome !== 'youtube' && typeof pararYoutube === 'function') pararYoutube(); return antes(nome, foco); };
}

// ---- buscar ----
function ytSituacao(t) { $('yt-situacao').textContent = t; }
function buscarYoutube() {
  const t = $('yt-texto').value.trim();
  if (!t) { anunciar('Digite o que buscar.'); $('yt-texto').focus(); return; }
  if (!A || !A.youtubeBuscar) { ytSituacao('A busca só existe no app instalado.'); anunciar('A busca só existe no app instalado.'); return; }
  pararYoutube(); fecharDetalheYt(false);
  if (REGEX_LINK_YT.test(t)) { abrirLinkYt(t); return; }
  ytPedido++;
  ytItens = []; ytTemMais = false;
  $('yt-lista').textContent = ''; $('b-yt-mais').hidden = true; $('h-yt-res').hidden = true;
  ytSituacao('Buscando…'); anunciar('Buscando.');
  A.youtubeBuscar('b' + ytPedido, t, $('yt-filtro').value);
}
function abrirLinkYt(url) {
  if (!/^https?:\/\//i.test(url)) url = 'https://' + url.trim();
  ytDetalhePedido++;
  ytSituacao('Abrindo o link…'); anunciar('Abrindo o link.');
  A.youtubeDetalhes('d' + ytDetalhePedido, url.trim());
}
$('b-yt-buscar').onclick = buscarYoutube;
$('yt-texto').addEventListener('keydown', ev => { if (ev.key === 'Enter') { ev.preventDefault(); buscarYoutube(); } });
$('b-yt-colar').onclick = () => {
  const t = A ? A.colar() : '';
  if (!t) { anunciar('A área de transferência está vazia.'); return; }
  $('yt-texto').value = t.trim();
  anunciar('Colado. ' + (REGEX_LINK_YT.test(t) ? 'É um link do YouTube.' : 'Não parece um link do YouTube, vai ser uma busca.') + ' Toque em Buscar.');
  $('b-yt-buscar').focus();
};
$('b-yt-mais').onclick = () => {
  if (!A || !ytTemMais) return;
  ytPedido++;
  $('b-yt-mais').disabled = true;
  ytSituacao('Buscando mais…'); anunciar('Buscando mais resultados.');
  A.youtubeMais('m' + ytPedido);
};

/** Resposta da busca e de "ver mais" (id 'b…' ou 'm…'). Respostas de uma busca antiga são ignoradas. */
window.youtubeResultados = (id, json, erro) => {
  if (+id.slice(1) !== ytPedido) return;
  const mais = id[0] === 'm';
  $('b-yt-mais').disabled = false;
  if (erro) { ytSituacao(erro); anunciar(erro); return; }
  let o; try { o = JSON.parse(json); } catch (e) { ytSituacao('A resposta veio quebrada.'); return; }
  const antes = ytItens.length;
  ytItens = ytItens.concat(o.itens || []);
  ytTemMais = !!o.temMais;
  desenharResultadosYt(antes);
  const novos = ytItens.length - antes;
  if (!ytItens.length) { ytSituacao('Nenhum resultado. Tente outras palavras.'); anunciar('Nenhum resultado. Tente outras palavras.'); return; }
  const f = novos === 1 ? '1 resultado novo' : novos + ' resultados novos';
  ytSituacao(mais ? f + ', ' + ytItens.length + ' no total.' : ytItens.length + (ytItens.length === 1 ? ' resultado.' : ' resultados.'));
  anunciar(mais ? f + '.' : ytItens.length + ' resultados. O primeiro: ' + ytItens[0].titulo + '.');
  // depois da busca, o foco vai para o primeiro resultado; depois de "ver mais", para o primeiro novo
  setTimeout(() => { const b = $('yt-r-' + (mais ? antes : 0)); if (b) b.focus(); }, 120);
};
function desenharResultadosYt(desde) {
  const l = $('yt-lista');
  if (desde === 0) l.textContent = '';
  $('h-yt-res').hidden = !ytItens.length;
  for (let k = desde; k < ytItens.length; k++) {
    const it = ytItens[k], b = document.createElement('button');
    b.id = 'yt-r-' + k; b.className = 'yt-item';
    b.textContent = ytTextoItem(it, k + 1);
    b.onclick = () => abrirDetalheYt(k);
    l.appendChild(b);
  }
  $('b-yt-mais').hidden = !ytTemMais;
}

// ---- detalhe ----
function abrirDetalheYt(k) {
  const it = ytItens[k]; if (!it) return;
  pararYoutube();
  ytAberto = { k, url: it.url, item: it, audios: null };
  mostrarDetalheYt(ytTextoItem(it, 0).replace(/^, /, '') + ' Procurando o som e a imagem…');
  if (A && A.youtubeDetalhes) { ytDetalhePedido++; A.youtubeDetalhes('r' + ytDetalhePedido, it.url); }
}
function mostrarDetalheYt(texto) {
  $('yt-detalhe').hidden = false;
  $('yt-det-texto').textContent = texto;
  $('h-yt-det').textContent = ytAberto && ytAberto.item ? ytAberto.item.titulo : 'Vídeo';
  setTimeout(() => $('h-yt-det').focus(), 60);
}
function fecharDetalheYt(devolverFoco) {
  pararYoutube();
  const k = ytAberto ? ytAberto.k : -1;
  ytAberto = null;
  $('yt-detalhe').hidden = true;
  if (devolverFoco !== false) setTimeout(() => { const b = k >= 0 ? $('yt-r-' + k) : null; (b || $('yt-texto')).focus(); }, 60);
}
$('b-yt-fechar-det').onclick = () => fecharDetalheYt(true);
/** Resposta de youtubeDetalhes: id 'r…' (detalhe de um resultado) ou 'd…' (link colado). */
window.youtubeDetalhes = (id, json, erro) => {
  if (id[0] === 'd' && +id.slice(1) !== ytDetalhePedido) return;
  if (id[0] === 'r' && (+id.slice(1) !== ytDetalhePedido || !ytAberto)) return;
  if (erro) { ytSituacao(erro); anunciar(erro); if (ytAberto) $('yt-det-texto').textContent = erro; return; }
  let d; try { d = JSON.parse(json); } catch (e) { ytSituacao('A resposta veio quebrada.'); return; }
  const item = { url: d.url, titulo: d.titulo, canal: d.canal, duracao: d.duracao, views: d.views, quando: d.quando, ao_vivo: d.ao_vivo };
  if (id[0] === 'd') { ytAberto = { k: -1, url: d.url, item, audios: d.audios, videos: d.videos }; ytSituacao(''); }
  else { ytAberto.audios = d.audios; ytAberto.videos = d.videos; ytAberto.item = Object.assign(ytAberto.item, item); }
  const alturas = [...new Set((d.videos || []).map(v => v.altura).filter(Boolean))].sort((a, b) => a - b);
  const partes = [ytTextoItem(item, 0).replace(/^, /, '')];
  partes.push(d.audios && d.audios.length ? 'Som disponível, ' + d.audios.length + (d.audios.length === 1 ? ' versão.' : ' versões.') : 'Sem som disponível.');
  if (alturas.length) partes.push('Imagem em ' + alturas.map(a => a + 'p').join(', ') + '.');
  if (d.ao_vivo) partes.push('É uma transmissão ao vivo: dá para ouvir, mas não para baixar.');
  mostrarDetalheYt(partes.join(' '));
};

/** A melhor versão para ouvir: m4a de qualidade média (toca em todo aparelho); senão a primeira. */
function ytAudioParaOuvir() {
  const a = (ytAberto && ytAberto.audios) || [];
  return a.find(x => /m4a|mp4/i.test(x.ext || x.formato || '') && x.kbps >= 96) || a.find(x => /m4a|mp4/i.test(x.ext || x.formato || '')) || a[0] || null;
}
$('b-yt-ouvir').onclick = () => {
  if (!A) return;
  if (ytOuvindo) { pararYoutube(); anunciar('Parado.'); return; }
  const a = ytAudioParaOuvir();
  if (!a) { anunciar(ytAberto && ytAberto.audios ? 'Esse vídeo não tem som para ouvir.' : 'Ainda estou procurando o som. Espere um instante.'); return; }
  pararMusica(); if (typeof pararFaixa === 'function') pararFaixa();
  if (projetoTocandoAgora) pararProjetoInteiro();
  A.abrirTocador(a.url, 0, 0, 1); A.tocar();
  ytOuvindo = true;
  $('b-yt-ouvir').textContent = 'Parar de ouvir';
  anunciar('Tocando.');
};
{
  const antes = window.clipeAcabou;
  window.clipeAcabou = () => { if (ytOuvindo) { pararYoutube(); anunciar('Fim.'); return; } if (antes) antes(); };
  const erroAntes = window.tocadorErro;
  window.tocadorErro = m => { if (ytOuvindo) { pararYoutube(); anunciar('Não consegui tocar: ' + m); return; } if (erroAntes) erroAntes(m); };
}
$('b-yt-copiar').onclick = () => {
  if (!ytAberto || !A) return;
  A.copiar(ytAberto.url);
  anunciar('Link copiado.');
};
