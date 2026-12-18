'use strict';
// ---------- abas do projeto (3.6): Cenas, Fotos, Música, Voz, até 4 faixas de áudio e Resultado ----------
// Um painel por vez. As 4 faixas dividem um painel só (#painel-faixa), preenchido com a faixa da aba escolhida.
// Clicar numa aba leva o foco ao título do painel; no teclado (NVDA), as setas andam entre as abas.
const MAX_FAIXAS = 4;
let abaAtual = 'cenas';
let abasGuardadas = {};
try { abasGuardadas = JSON.parse(localStorage.getItem('cena.abas') || '{}'); } catch (e) { abasGuardadas = {}; }

function faixasDe(p) { if (!p.faixas) p.faixas = []; return p.faixas; }
function fotosDoAlbum(p) { if (!p.album) p.album = []; return p.album; }
const ehFotoClipe = c => c.imagem || c.origem === 'foto';
function idxFaixa(aba) { const m = /^faixa-(\d)$/.exec(aba || ''); return m ? +m[1] : -1; }
function faixaAberta() { const k = idxFaixa(abaAtual); return P && k >= 0 ? faixasDe(P)[k] || null : null; }

/** Tempo que a faixa ocupa no vídeo (já cortada no fim do vídeo). */
function duracaoNoVideo(f, total) {
  const ini = f.ini || 0, fim = f.fim || f.duracao || 0;
  const len = Math.max(0, fim - ini), livre = Math.max(0, total - (f.entra || 0));
  return f.repetir ? livre : Math.min(len, livre);
}
/** As faixas como o Android monta: só as que têm áudio e entram antes do fim do vídeo. */
function faixasParaMontar(p) {
  const total = Math.round(duracaoProjeto(p));
  return faixasDe(p).filter(f => f.uri && (f.entra || 0) < total && duracaoNoVideo(f, total) > 0).map(f => {
    const ini = f.ini || 0, fim = f.fim || f.duracao || 0;
    return { uri: f.uri, ini, fim, entra: Math.round(f.entra || 0), volume: f.volume === undefined ? 100 : f.volume, repetir: !!f.repetir, ate: total };
  });
}
/** Trechos do vídeo em que a música abaixa por causa das faixas marcadas com "Abaixa". */
function abaixarPelasFaixas(p) {
  const total = duracaoProjeto(p);
  return faixasDe(p).filter(f => f.uri && f.abaixar).map(f => [f.entra || 0, (f.entra || 0) + duracaoNoVideo(f, total)]).filter(a => a[1] > a[0]);
}

function textoFaixa(f, k) {
  if (!f.uri) return 'Faixa ' + (k + 1) + ': ainda sem áudio. Escolha um arquivo de áudio do celular.';
  const total = duracaoProjeto(P);
  const ini = f.ini || 0, fim = f.fim || f.duracao || 0;
  const semExt = (f.arquivo || '').replace(/\.[^.]+$/, '');
  const partes = [(f.nome && f.nome !== semExt ? f.nome + ': ' : '') + (f.arquivo || 'áudio') + ', trecho de ' + falarTempo(Math.max(0, fim - ini))];
  if (ini > 0 || (f.duracao && fim < f.duracao)) partes.push('do ' + falarTempo(ini) + ' ao ' + falarTempo(fim) + ' do arquivo');
  partes.push((f.entra ? 'entra aos ' + falarTempo(f.entra) : 'entra no começo') + ' do vídeo');
  partes.push('volume ' + (f.volume === undefined ? 100 : f.volume) + ' por cento');
  if (f.repetir) partes.push('repete até o fim');
  if (f.abaixar) partes.push('abaixa a música');
  let t = partes.join(', ') + '.';
  if ((f.entra || 0) >= total && total > 0) t += ' Atenção: o vídeo acaba antes de a faixa entrar, então ela não vai tocar.';
  else if (!f.repetir && (f.entra || 0) + Math.max(0, fim - ini) > total + 50) t += ' O vídeo acaba antes do áudio: ela é cortada aos ' + falarTempo(total) + '.';
  return t;
}

// ---- rótulos das abas, com o estado ----
/** estado é o que o leitor fala; curto, se vier, é o que aparece (cabe na aba). */
function rotuloAba(b, nome, estado, curto) {
  b.textContent = '';
  const n = document.createElement('span'); n.className = 'aba-nome'; n.textContent = nome;
  const e = document.createElement('span'); e.className = 'aba-estado'; e.textContent = curto || estado;
  b.append(n, e);
  b.setAttribute('aria-label', nome + ', ' + estado);
}
function desenharAbas() {
  if (!P) return;
  const fotosNoVideo = P.clipes.filter(ehFotoClipe).length, album = fotosDoAlbum(P).length;
  rotuloAba($('aba-cenas'), 'Cenas', P.clipes.length ? (P.clipes.length === 1 ? '1 clipe' : P.clipes.length + ' clipes') : 'vazia');
  rotuloAba($('aba-fotos'), 'Fotos', fotosNoVideo || album ? fotosNoVideo + ' no vídeo' + (album ? ', ' + album + ' no álbum' : '') : 'nenhuma',
    fotosNoVideo || album ? fotosNoVideo + ' no vídeo' + (album ? ' · ' + album + ' álbum' : '') : '');
  rotuloAba($('aba-musica'), 'Música', P.musica ? 'com música' : 'sem música');
  rotuloAba($('aba-voz'), 'Voz', P.narracao ? 'gravada' : 'vazia');
  const fx = faixasDe(P);
  for (let k = 0; k < MAX_FAIXAS; k++) {
    const b = $('aba-faixa-' + k), f = fx[k];
    b.hidden = !f;
    if (f) rotuloAba(b, 'Faixa ' + (k + 1), f.uri ? (f.nome || f.arquivo || 'com áudio') : 'vazia');
  }
  rotuloAba($('aba-resultado'), 'Resultado', P.clipes.length ? falarTempo(duracaoProjeto(P)) : 'sem vídeo');
  $('b-nova-faixa').hidden = fx.length >= MAX_FAIXAS;
  $('b-nova-faixa').textContent = 'Adicionar uma faixa de áudio (' + fx.length + ' de ' + MAX_FAIXAS + ')';
  if (idxFaixa(abaAtual) >= fx.length) abaAtual = 'resultado';
  selecionarAba(abaAtual, false);
}

function selecionarAba(nome, focar) {
  if (!$('aba-' + nome) || $('aba-' + nome).hidden) nome = 'cenas';
  abaAtual = nome;
  if (P) { abasGuardadas[P.id] = nome; try { localStorage.setItem('cena.abas', JSON.stringify(abasGuardadas)); } catch (e) { /* tanto faz */ } }
  const k = idxFaixa(nome);
  const painel = k >= 0 ? 'painel-faixa' : 'painel-' + nome;
  for (const t of document.querySelectorAll('#pr-abas [role=tab]')) {
    const sel = t.id === 'aba-' + nome;
    t.setAttribute('aria-selected', sel ? 'true' : 'false');
    t.tabIndex = sel ? 0 : -1;
  }
  for (const p of document.querySelectorAll('#tela-projeto .painel')) p.hidden = p.id !== painel;
  if (k >= 0) { $('painel-faixa').setAttribute('aria-labelledby', 'aba-faixa-' + k); desenharFaixa(); }
  if (nome === 'fotos') desenharFotosProjeto();
  if (nome === 'resultado') desenharResultado();
  document.body.dataset.aba = k >= 0 ? 'faixa' : nome;
  if (focar) {
    const h = k >= 0 ? $('h-faixa') : $('h-' + nome);
    setTimeout(() => h.focus(), 60);
  }
}
for (const t of document.querySelectorAll('#pr-abas [role=tab]')) {
  t.onclick = () => selecionarAba(t.id.slice(4), true);
}
$('pr-abas').addEventListener('keydown', ev => {
  const abas = [...document.querySelectorAll('#pr-abas [role=tab]')].filter(t => !t.hidden);
  const i = abas.indexOf(document.activeElement);
  if (i < 0) return;
  let j = -1;
  if (ev.key === 'ArrowRight' || ev.key === 'ArrowDown') j = (i + 1) % abas.length;
  else if (ev.key === 'ArrowLeft' || ev.key === 'ArrowUp') j = (i - 1 + abas.length) % abas.length;
  else if (ev.key === 'Home') j = 0;
  else if (ev.key === 'End') j = abas.length - 1;
  if (j < 0) return;
  ev.preventDefault();
  selecionarAba(abas[j].id.slice(4), false);
  abas[j].focus();
});
/** Ao abrir o projeto: a aba onde está o foco pedido, ou a última usada neste projeto. */
function abaAoAbrir(foco) {
  const el = foco && $(foco);
  const painel = el && el.closest && el.closest('#tela-projeto .painel');
  if (painel) {
    if (painel.id === 'painel-faixa') return idxFaixa(abaAtual) >= 0 ? abaAtual : 'faixa-0';
    return painel.id.slice(7);
  }
  return (P && abasGuardadas[P.id]) || 'cenas';
}

// ---- faixas de áudio ----
let faixaEscolhendo = null, ouvindoFaixa = false;
opcoesVolume($('fx-volume'), 200);
function desenharFaixa() {
  const k = idxFaixa(abaAtual), f = faixaAberta();
  if (!f) return;
  $('h-faixa').textContent = 'Faixa ' + (k + 1) + (f.nome ? ': ' + f.nome : '');
  $('fx-resumo').textContent = textoFaixa(f, k);
  $('b-fx-escolher').textContent = f.uri ? 'Trocar o áudio da faixa' : 'Escolher o áudio';
  for (const id of ['b-fx-ouvir', 'b-fx-entra', 'b-fx-ini', 'b-fx-fim']) $(id).hidden = !f.uri;
  for (const id of ['fx-volume', 'fx-repetir', 'fx-abaixar', 'fx-nome']) { $(id).disabled = !f.uri; }
  $('b-fx-ouvir').textContent = ouvindoFaixa ? 'Parar de ouvir' : 'Ouvir a faixa';
  $('b-fx-entra').textContent = 'Momento em que entra no vídeo: ' + (f.entra ? falarTempo(f.entra) : 'no começo');
  $('b-fx-ini').textContent = 'Onde o áudio começa: ' + falarTempo(f.ini || 0);
  $('b-fx-fim').textContent = 'Onde o áudio termina: ' + falarTempo(f.fim || f.duracao || 0);
  $('fx-volume').value = String(f.volume === undefined ? 100 : f.volume);
  $('fx-repetir').value = f.repetir ? 'sim' : 'nao';
  $('fx-abaixar').value = f.abaixar ? 'sim' : 'nao';
  if (document.activeElement !== $('fx-nome')) $('fx-nome').value = f.nome || '';
}
function mudouFaixa(frase, foco) {
  salvar(); desenharAbas(); desenharFaixa();
  if (frase) anunciar(frase);
  if (foco) setTimeout(() => $(foco).focus(), 60);
}
$('b-nova-faixa').onclick = () => {
  const fx = faixasDe(P);
  if (fx.length >= MAX_FAIXAS) { anunciar('Já tem ' + MAX_FAIXAS + ' faixas, o máximo.'); return; }
  lembrar();
  fx.push({ id: novoId(), uri: null, nome: '', volume: 100, entra: 0, ini: 0, fim: 0, repetir: false, abaixar: false });
  salvar(); desenharAbas();
  selecionarAba('faixa-' + (fx.length - 1), false);
  setTimeout(() => $('b-fx-escolher').focus(), 60);
  anunciar('Faixa ' + fx.length + ' criada. Agora escolha o áudio.');
};
$('b-fx-escolher').onclick = () => {
  const f = faixaAberta(); if (!f) return;
  pararFaixa();
  faixaEscolhendo = f.id; audioPara = 'faixa';
  if (A) A.escolherAudio(); else anunciar('Escolher áudio só funciona no app.');
};
/** Volta do seletor de arquivos (arquivosEscolhidos, tipo "audio"). */
function audioDaFaixa(a) {
  const id = faixaEscolhendo; faixaEscolhendo = null;
  const k = P ? faixasDe(P).findIndex(f => f.id === id) : -1;
  if (k < 0) return;
  if (!a) { anunciar('Nenhum áudio escolhido.'); return; }
  const f = P.faixas[k];
  lembrar();
  Object.assign(f, { uri: a.uri, arquivo: a.nome, duracao: a.duracao || 0, ini: 0, fim: a.duracao || 0 });
  if (!f.nome) f.nome = (a.nome || '').replace(/\.[^.]+$/, '').slice(0, 40);
  if (telaAtual === 'projeto') selecionarAba('faixa-' + k, false);
  mudouFaixa('Faixa ' + (k + 1) + ': ' + a.nome + ', ' + falarTempo(a.duracao || 0) + '.', 'b-fx-escolher');
}
function pararFaixa() {
  if (ouvindoFaixa && A) A.fecharTocador();
  ouvindoFaixa = false;
  $('b-fx-ouvir').textContent = 'Ouvir a faixa';
}
$('b-fx-ouvir').onclick = () => {
  const f = faixaAberta();
  if (!A || !f || !f.uri) return;
  if (ouvindoFaixa) { pararFaixa(); anunciar('Parado.'); return; }
  pararMusica();
  if (projetoTocandoAgora) pararProjetoInteiro();
  const vol = Math.min(1, (f.volume === undefined ? 100 : f.volume) / 100);
  A.abrirTocador(f.uri, f.ini || 0, f.fim || 0, vol); A.tocar();
  ouvindoFaixa = true;
  $('b-fx-ouvir').textContent = 'Parar de ouvir';
};
{
  const antes = window.clipeAcabou;
  window.clipeAcabou = () => { if (ouvindoFaixa) { pararFaixa(); anunciar('Fim da faixa.'); return; } if (antes) antes(); };
}
/** Pergunta um tempo em segundos (aceita "1:30", "90" ou "12,5"). */
async function perguntarTempo(titulo, atualMs, maxMs) {
  const v = await perguntar(titulo + ' Em segundos, ou minutos e segundos como 1:30.', String(Math.round(atualMs / 100) / 10).replace('.', ','), 'decimal');
  if (v === null || !v.trim()) return null;
  let ms;
  const m = /^\s*(\d+)\s*:\s*(\d+(?:[.,]\d+)?)\s*$/.exec(v);
  if (m) ms = (+m[1] * 60 + parseFloat(m[2].replace(',', '.'))) * 1000;
  else ms = parseFloat(v.replace(',', '.')) * 1000;
  if (!isFinite(ms) || ms < 0) { anunciar('Não entendi o tempo.'); return null; }
  return Math.round(Math.min(ms, maxMs));
}
$('b-fx-entra').onclick = async () => {
  const f = faixaAberta(); if (!f) return;
  const total = duracaoProjeto(P);
  const ms = await perguntarTempo('Em que momento do vídeo a faixa entra?', f.entra || 0, Math.max(0, total));
  $('b-fx-entra').focus();
  if (ms === null) return;
  lembrar(); f.entra = ms;
  mudouFaixa('A faixa entra ' + (ms ? 'aos ' + falarTempo(ms) : 'no começo') + ' do vídeo.');
};
$('b-fx-ini').onclick = async () => {
  const f = faixaAberta(); if (!f) return;
  const fim = f.fim || f.duracao || 0;
  const ms = await perguntarTempo('Onde o áudio começa?', f.ini || 0, Math.max(0, fim - 100));
  $('b-fx-ini').focus();
  if (ms === null) return;
  lembrar(); f.ini = ms;
  mudouFaixa('O áudio começa em ' + falarTempo(ms) + '. Trecho de ' + falarTempo(fim - ms) + '.');
};
$('b-fx-fim').onclick = async () => {
  const f = faixaAberta(); if (!f) return;
  const max = f.duracao || 0;
  const ms = await perguntarTempo('Onde o áudio termina?', f.fim || max, max || 36e5);
  $('b-fx-fim').focus();
  if (ms === null) return;
  if (ms <= (f.ini || 0)) { anunciar('O fim precisa vir depois do começo, ' + falarTempo(f.ini || 0) + '.'); return; }
  lembrar(); f.fim = ms;
  mudouFaixa('O áudio termina em ' + falarTempo(ms) + '. Trecho de ' + falarTempo(ms - (f.ini || 0)) + '.');
};
$('fx-volume').onchange = () => {
  const f = faixaAberta(); if (!f) return;
  lembrar(); f.volume = +$('fx-volume').value;
  if (ouvindoFaixa && A) A.volumeTocador(Math.min(1, f.volume / 100));
  mudouFaixa('Faixa em ' + f.volume + ' por cento.');
};
$('fx-repetir').onchange = () => { const f = faixaAberta(); if (!f) return; lembrar(); f.repetir = $('fx-repetir').value === 'sim'; mudouFaixa(f.repetir ? 'Repete até o fim do vídeo.' : 'Não repete.'); };
$('fx-abaixar').onchange = () => { const f = faixaAberta(); if (!f) return; lembrar(); f.abaixar = $('fx-abaixar').value === 'sim'; mudouFaixa(f.abaixar ? 'A música abaixa enquanto a faixa toca.' : 'A música fica no mesmo volume.'); };
$('fx-nome').onchange = () => {
  const f = faixaAberta(); if (!f) return;
  lembrar(); f.nome = $('fx-nome').value.trim().slice(0, 40);
  mudouFaixa('Nome da faixa: ' + (f.nome || 'sem nome') + '.');
};
let confirmaTirarFaixa = 0;
$('b-fx-tirar').onclick = () => {
  const k = idxFaixa(abaAtual), f = faixaAberta(); if (!f) return;
  if (Date.now() - confirmaTirarFaixa > 6000) { confirmaTirarFaixa = Date.now(); $('b-fx-tirar').textContent = 'Confirmar: tirar a faixa ' + (k + 1); anunciar('Toque de novo para confirmar. O arquivo de áudio não é apagado.'); return; }
  confirmaTirarFaixa = 0; $('b-fx-tirar').textContent = 'Tirar esta faixa';
  pararFaixa(); lembrar();
  P.faixas.splice(k, 1); salvar();
  abaAtual = P.faixas.length ? 'faixa-' + Math.min(k, P.faixas.length - 1) : 'musica';
  desenharAbas();
  selecionarAba(abaAtual, true);
  anunciar('Faixa ' + (k + 1) + ' tirada.' + (P.faixas.length > k ? ' As de depois subiram um número.' : ''));
};

// ---- fotos: álbum do projeto e fotos que já estão no vídeo ----
let albumEscolhendo = false;
function desenharFotosProjeto() {
  if (!P) return;
  const l = $('lista-fotos-projeto'); l.textContent = '';
  const noVideo = [];
  // as que vieram do álbum aparecem só lá, uma vez
  P.clipes.forEach((c, i) => { if (ehFotoClipe(c) && !c.fotoAlbum) noVideo.push([c, i]); });
  const album = fotosDoAlbum(P);
  const fora = album.filter(f => !P.clipes.some(c => c.fotoAlbum === f.id));
  $('pr-fotos-resumo').textContent = (noVideo.length ? (noVideo.length === 1 ? '1 foto no vídeo' : noVideo.length + ' fotos no vídeo') : 'Nenhuma foto no vídeo') +
    (album.length ? '; ' + (album.length === 1 ? '1 no álbum' : album.length + ' no álbum') + (fora.length ? ', ' + fora.length + ' fora do vídeo' : ', todas no vídeo') : '') + '.';
  for (const [c, i] of noVideo) {
    const b = document.createElement('button');
    b.className = 'foto-item no-video';
    b.textContent = 'No vídeo, clipe ' + (i + 1) + ': ' + (c.nome || 'foto') + ', ' + falarTempo(duracaoFinal(c)) + '.' + descricaoCurta(c);
    b.onclick = () => abrirClipe(i);
    l.appendChild(b);
  }
  for (const f of album) {
    const dentro = P.clipes.findIndex(c => c.fotoAlbum === f.id);
    const b = document.createElement('button');
    b.className = 'foto-item';
    b.id = 'album-' + f.id;
    if (dentro >= 0) { b.textContent = 'Álbum: ' + f.nome + ', no vídeo, clipe ' + (dentro + 1) + '. Toque para abrir o clipe.'; b.onclick = () => abrirClipe(dentro); }
    else { b.textContent = 'Álbum: ' + f.nome + ', fora do vídeo. Toque para pôr no fim do vídeo.'; b.onclick = () => fotoDoAlbumNoVideo(f); }
    l.appendChild(b);
    if (dentro < 0) {
      const t = document.createElement('button');
      t.className = 'foto-tirar';
      t.textContent = 'Tirar ' + f.nome + ' do álbum';
      t.onclick = () => { lembrar(); P.album = P.album.filter(x => x !== f); salvar(); desenharAbas(); desenharFotosProjeto(); anunciar(f.nome + ' saiu do álbum. O arquivo continua na galeria.'); setTimeout(() => $('h-fotos').focus(), 60); };
      l.appendChild(t);
    }
  }
  $('b-pr-album-todas').hidden = fora.length < 2;
  $('b-pr-album-todas').textContent = 'Pôr no vídeo as ' + fora.length + ' fotos do álbum que estão fora';
}
let filaAlbum = [];
function fotoDoAlbumNoVideo(f) {
  if (!A) { anunciar('Só funciona no app.'); return; }
  if (fotoClipePedido) { anunciar('Ainda estou preparando a foto anterior.'); return; }
  fotoAlbumPendente = f.id;
  fotoNoProjeto(P, { caminho: f.uri, nome: f.nome, edicao: {}, desc: f.desc || '' });
}
let fotoAlbumPendente = null;
// marca a cena criada com a foto do álbum de onde veio e segue a fila do "pôr todas"
{
  const antes = window.fotoClipe;
  window.fotoClipe = (id, json, erro) => {
    const alb = fotoAlbumPendente; fotoAlbumPendente = null;
    const qtd = P ? P.clipes.length : 0;
    antes(id, json, erro);
    if (alb && P && P.clipes.length > qtd) {
      P.clipes[P.clipes.length - 1].fotoAlbum = alb; salvar(); desenharAbas();
      // quem pôs pelo álbum continua na aba Fotos
      selecionarAba('fotos', false);
      setTimeout(() => { const b = $('album-' + alb); if (b) b.focus(); }, 120);
    }
    if (filaAlbum.length && !erro) {
      const prox = filaAlbum.shift();
      setTimeout(() => fotoDoAlbumNoVideo(prox), 200);
      if (!filaAlbum.length) setTimeout(() => anunciar('Todas as fotos do álbum estão no vídeo.'), 1500);
    } else if (erro) filaAlbum = [];
  };
}
$('b-pr-album').onclick = () => { albumEscolhendo = true; if (A) A.escolherSlides(); else anunciar('Escolher fotos só funciona no app.'); };
$('b-pr-album-todas').onclick = () => {
  const fora = fotosDoAlbum(P).filter(f => !P.clipes.some(c => c.fotoAlbum === f.id));
  if (!fora.length) return;
  filaAlbum = fora.slice(1);
  anunciar('Pondo ' + fora.length + ' fotos no fim do vídeo, uma de cada vez.');
  fotoDoAlbumNoVideo(fora[0]);
};
/** Volta do seletor de várias fotos (arquivosEscolhidos, tipo "slides"). */
function fotosParaAlbum(lista) {
  albumEscolhendo = false;
  const imgs = (lista || []).filter(o => o.imagem !== false);
  if (!P || !imgs.length) { anunciar('Nenhuma foto escolhida.'); return; }
  lembrar();
  const album = fotosDoAlbum(P);
  let novas = 0;
  for (const o of imgs) if (!album.some(f => f.uri === o.uri)) { album.push({ id: novoId(), uri: o.uri, nome: (o.nome || 'foto').replace(/\.[^.]+$/, ''), desc: '' }); novas++; }
  salvar(); desenharAbas();
  if (telaAtual === 'projeto') { selecionarAba('fotos', false); desenharFotosProjeto(); }
  anunciar(novas === 1 ? '1 foto no álbum. Ela ainda não está no vídeo.' : novas + ' fotos no álbum. Elas ainda não estão no vídeo.' + (imgs.length > novas ? ' ' + (imgs.length - novas) + ' já estavam.' : ''));
  setTimeout(() => $('h-fotos').focus(), 80);
}

// ---- resultado ----
function desenharResultado() {
  if (!P) return;
  const fx = faixasParaMontar(P).length;
  const partes = [(P.clipes.length === 1 ? '1 clipe' : P.clipes.length + ' clipes') + ', ' + falarTempo(duracaoProjeto(P))];
  partes.push(P.musica ? 'com música' : 'sem música');
  partes.push(P.narracao ? 'com narração' : 'sem narração');
  if (fx) partes.push(fx === 1 ? '1 faixa de áudio' : fx + ' faixas de áudio');
  if (P.fundo) partes.push('com fundo trocado');
  $('pr-resultado').textContent = P.clipes.length ? 'O vídeo agora: ' + partes.join(', ') + '.' : 'Ainda não há vídeo: ponha clipes na aba Cenas.';
}

// ---- mini tocador, embaixo, em todas as abas ----
let projetoPausado = false, posProjeto = 0;
function atualizarMini() {
  const total = P ? duracaoProjeto(P) : 0;
  $('b-mini-tocar').textContent = !projetoTocandoAgora ? 'Tocar o projeto' : projetoPausado ? 'Continuar' : 'Pausar';
  $('b-mini-parar').hidden = !projetoTocandoAgora;
  $('b-mini-tocar').disabled = !P || !P.clipes.length;
  $('mini-pos').textContent = relogio(projetoTocandoAgora ? posProjeto : 0);
  $('mini-total').textContent = relogio(total);
  $('mini-feito').style.width = (total && projetoTocandoAgora ? Math.min(100, posProjeto / total * 100) : 0) + '%';
  $('pr-barra').classList.toggle('tocando', projetoTocandoAgora && !projetoPausado);
}
$('b-mini-tocar').onclick = () => {
  if (!projetoTocandoAgora) { pararFaixa(); posProjeto = 0; projetoPausado = false; $('b-ver-projeto').onclick(); atualizarMini(); return; }
  projetoPausado = !projetoPausado;
  if (A && A.pausarProjeto) A.pausarProjeto(projetoPausado);
  atualizarMini();
  anunciar(projetoPausado ? 'Pausado em ' + falarTempo(posProjeto) + '.' : 'Continuando.');
};
$('b-mini-parar').onclick = () => { pararProjetoInteiro('Parado.'); setTimeout(() => $('b-mini-tocar').focus(), 60); };
window.projetoPosicao = ms => { posProjeto = ms; if (telaAtual === 'projeto') atualizarMini(); };

// ---- teste de desempenho (Configurações) ----
$('b-teste-pesado').onclick = () => {
  const base = P || projetos[0];
  if (!base || !base.clipes.length) { anunciar('Abra antes um projeto com clipes.'); return; }
  const copia = JSON.parse(JSON.stringify(base));
  copia.id = novoId(); copia.nome = 'Teste pesado de ' + base.nome; copia.criado = Date.now();
  const orig = base.clipes;
  copia.clipes = [];
  for (let i = 0; copia.clipes.length < 30; i++) copia.clipes.push(Object.assign(JSON.parse(JSON.stringify(orig[i % orig.length])), { id: novoId() }));
  copia.faixas = [];
  if (base.musica) for (let k = 0; k < MAX_FAIXAS; k++)
    copia.faixas.push({ id: novoId(), uri: base.musica.uri, arquivo: base.musica.nome, duracao: base.musica.duracao || 0, ini: 0, fim: base.musica.duracao || 0,
      nome: 'Teste ' + (k + 1), entra: k * 3000, volume: 20, repetir: true, abaixar: false });
  projetos.unshift(copia); salvar();
  abrirProjeto(copia);
  anunciar('Projeto de teste criado: 30 clipes, ' + falarTempo(duracaoProjeto(copia)) + (copia.faixas.length ? ', 4 faixas com a música' : ', sem faixas, porque o projeto original não tem música') + '. Exporte e veja o tempo em Configurações.');
};
function textoDesempenho() {
  const l = CFG.desempenho || [];
  if (!l.length) return 'Nenhuma exportação medida ainda.';
  return l.slice().reverse().map((d, i) => (i === 0 ? 'Última: ' : '') + falarTempo(d.videoMs || 0) + ' de vídeo em ' + falarTempo(d.gastoMs) + ', ' + d.cenas + ' clipes, ' + (d.fotos || 0) + ' fotos, ' + d.faixas + ' faixas, ' + d.altura + 'p, ' +
    (d.videoMs ? 'velocidade ' + String(Math.round(d.videoMs / d.gastoMs * 10) / 10).replace('.', ',') + ' vezes o tempo real' : '') + '.').join('\n');
}
$('b-ver-desempenho').onclick = () => {
  const t = textoDesempenho();
  $('cf-desempenho').textContent = t; $('cf-desempenho').hidden = false;
  setTimeout(() => $('cf-desempenho').focus(), 60);
};
