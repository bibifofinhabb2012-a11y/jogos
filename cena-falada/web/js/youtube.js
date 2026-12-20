'use strict';
// ---------- busca não oficial no YouTube (4.0, fase 2: tela) ----------
// O motor é o BuscaYoutube.java (NewPipe Extractor). Aqui: aviso dos riscos, busca, lista que fala tudo, detalhe e ouvir.
// Fase 3: baixar o som ou o vídeo (BaixarYoutube.java) e colocar no projeto.
let ytOrigem = 'projetos';            // de onde abriu: 'projeto' (aba Vídeo) ou 'projetos' (tela Projetos)
let ytCursor = null;                 // cursor aberto na internet: { a, b, pronto }
let ytBaixando = null;               // download em andamento: { id, tipo, para, projeto, titulo }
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


// ---- baixar (fase 3) ----
let ytBaixarN = 0;
$('yt-qualidade').value = String(CFG.ytAltura || 720);
$('yt-qualidade').onchange = () => { CFG.ytAltura = +$('yt-qualidade').value; salvar(); };
function ytBotoesBaixar(ligados) {
  for (const b of ['b-yt-baixar-audio', 'b-yt-baixar-video', 'b-yt-guardar-audio']) $(b).disabled = !ligados;
  $('b-yt-cancelar').hidden = ligados;
}
/** para: 'projeto' (entra num projeto) ou 'guardar' (só fica na pasta Música). */
async function baixarYoutube(tipo, para, pedaco) {
  if (!ytAberto) return;
  if (!A || !A.youtubeBaixar) { anunciar('Baixar só funciona no app instalado.'); return; }
  if (ytBaixando) { anunciar('Já tem um download em andamento. Espere ou cancele.'); return; }
  if (ytAberto.item && ytAberto.item.ao_vivo) { anunciar('É uma transmissão ao vivo, não dá para baixar.'); return; }
  let projeto = null;
  if (para === 'projeto') {
    if (ytOrigem === 'projeto' && P) projeto = P;
    else {
      const d = await escolherDestino();
      $(tipo === 'audio' ? 'b-yt-baixar-audio' : 'b-yt-baixar-video').focus();
      if (d === undefined) return;
      projeto = d;   // null: cria um projeto novo quando o download acabar
    }
  }
  pararYoutube();
  ytBaixarN++;
  const titulo = ytAberto.item ? ytAberto.item.titulo : 'YouTube';
  ytBaixando = { id: 'y' + ytBaixarN, tipo, para, projeto, titulo, pedaco: pedaco || null };
  ytBotoesBaixar(false);
  $('yt-baixando').hidden = false;
  $('yt-baixando').textContent = 'Começando…';
  anunciar('Baixando ' + (tipo === 'audio' ? 'o som' : 'o vídeo') + '. Pode sair desta tela, eu continuo e aviso quando acabar.');
  A.youtubeBaixar(ytBaixando.id, ytAberto.url, tipo, +$('yt-qualidade').value || 720, !!CFG.ytSoWifi);
}
$('b-yt-baixar-audio').onclick = () => baixarYoutube('audio', 'projeto');
$('b-yt-baixar-video').onclick = () => baixarYoutube('video', 'projeto');
$('b-yt-guardar-audio').onclick = () => baixarYoutube('audio', 'guardar');
$('b-yt-cancelar').onclick = () => { if (ytBaixando && A) { A.youtubeCancelar(ytBaixando.id); anunciar('Cancelando.'); } };

let ytUltimaFala = 0;
window.youtubeBaixando = (id, pct, texto) => {
  if (!ytBaixando || id !== ytBaixando.id) return;
  $('yt-baixando').textContent = (pct > 0 ? pct + ' por cento. ' : '') + texto;
  // fala o andamento de 25 em 25 por cento, sem atropelar o TalkBack
  const marco = Math.floor(pct / 25);
  if (pct > 0 && pct < 100 && marco > ytUltimaFala) { ytUltimaFala = marco; anunciar(pct + ' por cento.'); }
};
window.youtubeBaixou = (id, json, erro) => {
  if (!ytBaixando || id !== ytBaixando.id) return;
  const b = ytBaixando; ytBaixando = null; ytUltimaFala = 0;
  ytBotoesBaixar(true);
  const txt = $('yt-baixando');
  if (erro) {
    const f = erro === 'cancelado' ? 'Download cancelado.' : 'Não consegui baixar. ' + erro;
    txt.textContent = f; anunciar(f);
    return;
  }
  let a; try { a = JSON.parse(json); } catch (e) { txt.textContent = 'A resposta veio quebrada.'; anunciar(txt.textContent); return; }
  const origem = a.origem || { site: 'YouTube', titulo: b.titulo };
  let f;
  if (b.para === 'guardar') f = 'Pronto. ' + a.nome + ' está em Música, pasta Linear Video, YouTube.';
  else {
    let p = b.projeto && projetos.includes(b.projeto) ? b.projeto : null;
    if (!p) p = novoProjeto((origem.titulo || 'YouTube').slice(0, 60));
    if (P === p) lembrar();
    if (b.tipo === 'audio') {
      const fo = fontePorArquivo(p, { uri: a.uri, nome: a.nome, duracao: a.duracao });
      fo.origem = origem;
      // fica copiado inteiro: é só abrir uma faixa e Colar, ou abrir no cursor para pegar um pedaço
      let ped = b.pedaco;
      if (!(fo.duracao > 0)) {
        // sem duração o trecho não toca nem encaixa: não deixa copiado e diz o motivo (B3)
        salvar();
        f = 'O som foi baixado, mas o arquivo veio sem duração, e por isso não dá para usar como trecho. ' + (a.aviso || 'Tente baixar de novo; se repetir, me mande este aviso.');
        txt.textContent = f; anunciar(f);
        return;
      }
      if (ped) { ped = { a: Math.max(0, Math.min(ped.a, fo.duracao)), b: Math.min(ped.b, fo.duracao) }; if (ped.b - ped.a <= 50) ped = null; }
      trechoCopiado = { uri: fo.uri, nome: fo.nome, duracao: fo.duracao || 0, ini: ped ? ped.a : 0, fim: ped ? ped.b : fo.duracao || 0 };
      f = ped ? 'Pronto. O som está nos áudios do projeto ' + p.nome + ' e o pedaço que você marcou, de ' + falarTempo(ped.a) + ' a ' + falarTempo(ped.b) + ', já está copiado. Abra uma faixa e toque em Colar.'
        : 'Pronto. O som de ' + falarTempo(a.duracao || 0) + ' está nos áudios do projeto ' + p.nome + ' e já copiado. Abra uma faixa e toque em Colar.';
    } else {
      const c = clipeDe(a, 'youtube');
      c.origemWeb = origem;
      p.clipes.push(c);
      f = 'Pronto. O vídeo entrou como cena ' + p.clipes.length + ' do projeto ' + p.nome + '.' + (a.temAudio === false ? ' Atenção: veio sem som.' : '');
    }
    salvar();
    ytOrigem = 'projeto'; P = p; CFG.ultimoProjeto = p.id; salvar();
    if (telaAtual === 'projeto') desenharProjeto();
    f += ' O Voltar leva para o projeto.';
  }
  txt.textContent = f; anunciar(f);
};


// ---- cursor direto da internet (fase 4) ----
// Abre o cursor de áudio (tela nativa) com o endereço do som no lugar do arquivo. Marcar começo e fim funciona igual;
// "Copiar o trecho" avisa que o pedaço está marcado, e ao fechar o cursor o som é baixado já com o pedaço copiado.
function ytEstadoCursor(pos) {
  const a = ytAudioParaOuvir(), dur = ytAberto.item.duracao || 0;
  return { uri: a.url, ini: 0, fim: dur, volume: 100, vel: 1, clipe: 1, total: 1, nome: ytAberto.item.titulo, trecho: '',
    marcaA: ytCursor.a === null ? -1 : ytCursor.a, marcaB: ytCursor.b === null ? -1 : ytCursor.b, pos: Math.max(0, Math.min(pos, dur)) };
}
$('b-yt-cursor').onclick = () => {
  if (!A || !A.abrirCursorFonte) { anunciar('O cursor só existe no app instalado.'); return; }
  if (!ytAberto) return;
  const a = ytAudioParaOuvir();
  if (!a) { anunciar(ytAberto.audios ? 'Esse vídeo não tem som para o cursor.' : 'Ainda estou procurando o som. Espere um instante.'); return; }
  if (!ytAberto.item.duracao || ytAberto.item.ao_vivo) { anunciar('Não sei a duração desse vídeo, então o cursor não abre.'); return; }
  if (ytBaixando) { anunciar('Espere o download terminar.'); return; }
  pararYoutube(); pararMusica(); if (typeof pararFaixa === 'function') pararFaixa();
  ytCursor = { a: null, b: null, pronto: false };
  A.abrirCursorFonte(JSON.stringify(ytEstadoCursor(0)));
};
{
  const acaoAntes = window.cursorFonteAcao;
  window.cursorFonteAcao = (acao, p) => {
    if (!ytCursor) return acaoAntes(acao, p);
    if (!A) return;
    p = Math.round(+p || 0);
    let fala = '';
    if (acao === 'marcarA') { ytCursor.a = p; ytCursor.pronto = false; fala = 'Começo marcado em ' + falarTempo(p) + '.'; }
    else if (acao === 'marcarB') { ytCursor.b = p; ytCursor.pronto = false; fala = 'Fim marcado em ' + falarTempo(p) + '.'; }
    else if (acao === 'copiar') {
      const { a, b } = ytCursor;
      if (a === null || b === null) fala = 'Marque o começo e o fim do trecho primeiro.';
      else if (Math.abs(b - a) <= 50) fala = 'O trecho marcado está vazio.';
      else { ytCursor.pronto = true; fala = 'Pedaço de ' + falarTempo(Math.min(a, b)) + ' a ' + falarTempo(Math.max(a, b)) + ' marcado. Feche o cursor e eu baixo o som já com ele copiado.'; }
    } else if (acao === 'desfazer') {
      if (ytCursor.pronto) { ytCursor.pronto = false; fala = 'Pedaço desmarcado, as marcas continuam.'; }
      else if (ytCursor.b !== null) { ytCursor.b = null; fala = 'Fim desmarcado.'; }
      else if (ytCursor.a !== null) { ytCursor.a = null; fala = 'Começo desmarcado.'; }
      else fala = 'Nada para desfazer.';
    } else fala = 'Ação desconhecida: ' + acao + '.';
    A.cursorAtualizar(JSON.stringify(ytEstadoCursor(p)), fala);
  };
  const fechouAntes = window.cursorFonteFechou;
  window.cursorFonteFechou = () => {
    if (!ytCursor) return fechouAntes();
    const c = ytCursor; ytCursor = null;
    if (telaAtual !== 'youtube') return;
    if (c.pronto) { baixarYoutube('audio', 'projeto', { a: Math.min(c.a, c.b), b: Math.max(c.a, c.b) }); return; }
    anunciar('De volta ao vídeo.' + (c.a !== null || c.b !== null ? ' As marcas não foram guardadas: para baixar o pedaço, use Copiar o trecho no cursor.' : ''));
    setTimeout(() => $('b-yt-cursor').focus(), 350);
  };
}
