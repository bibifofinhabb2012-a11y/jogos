'use strict';
// ---------- abas do projeto (3.6; 4.0 com seis abas; 4.1 até 6 faixas e tudo é faixa) ----------
// Um painel por vez. As faixas dividem um painel só (#painel-faixa), preenchido com a faixa da aba escolhida.
// Clicar numa aba leva o foco ao título do painel; no teclado (NVDA), as setas andam entre as abas.
const MAX_FAIXAS = 6;
let abaAtual = 'linha';
// 4.0: seis abas; nomes da 3.6 viram os novos
const ALIAS_ABA = { cenas: 'linha', fotos: 'midia', musica: 'audio', voz: 'audio' };
let abasGuardadas = {};
try { abasGuardadas = JSON.parse(localStorage.getItem('cena.abas') || '{}'); } catch (e) { abasGuardadas = {}; }

// 4.0: fontes e trechos. O projeto guarda cada áudio uma vez só (P.fontes: id, uri, nome, duracao); a faixa guarda
// trechos que apontam para a fonte (trechos: id, fonte, ini, fim, entra, repetir). O mesmo áudio pode estar em vários trechos.
function fontesDe(p) { if (!p.fontes) p.fontes = []; return p.fontes; }
function fonteDe(p, id) { return fontesDe(p).find(x => x.id === id) || null; }
/** A fonte desse arquivo no projeto; cria se ainda não tem (a: uri, nome, duracao). */
function fontePorArquivo(p, a) {
  let f = fontesDe(p).find(x => x.uri === a.uri);
  if (!f) { f = { id: novoId(), uri: a.uri, nome: (a.nome || 'áudio').replace(/\.[^.]+$/, ''), duracao: a.duracao || 0 }; p.fontes.push(f); }
  else if (!f.duracao && a.duracao) f.duracao = a.duracao;
  return f;
}
/** Faixa da 3.6 (um áudio só: uri, ini, fim, entra, repetir) vira faixa com um trecho. */
function migrarFaixa(p, f) {
  if (Array.isArray(f.trechos)) return;
  f.trechos = [];
  if (f.uri) {
    const fo = fontePorArquivo(p, { uri: f.uri, nome: f.arquivo, duracao: f.duracao });
    f.trechos.push({ id: novoId(), fonte: fo.id, ini: f.ini || 0, fim: f.fim || f.duracao || 0, entra: f.entra || 0, repetir: !!f.repetir });
  }
  for (const k of ['uri', 'arquivo', 'duracao', 'ini', 'fim', 'entra', 'repetir']) delete f[k];
}
function faixasDe(p) { migrarProjetoFaixas(p); for (const f of p.faixas) migrarFaixa(p, f); return p.faixas; }

// ---- 4.1: tudo é faixa ----
// A música de fundo (p.musica) e a narração dos slides (p.narracao) da 3.x viram faixas comuns, com um trecho só.
// origemLegado guarda o jeito de tocar que veio junto: 'musica' = toca como fundo (o Exportador abaixa nas falas e nas
// faixas marcadas, some no fim, batidas para os efeitos); 'narracao' = voz do começo do vídeo, que abaixa a música.
// Roda sempre que alguém pede as faixas: sem musica/narracao no projeto, não faz nada (pode repetir sem estragar).
const CAMPOS_FUNDO = ['sumir', 'batidas', 'periodo', 'bpm', 'animado'];
function migrarProjetoFaixas(p) {
  if (!p) return p;
  if (!Array.isArray(p.faixas)) p.faixas = [];
  if ('musica' in p) { const m = p.musica; delete p.musica; if (m && m.uri) porLegado(p, 'musica', m); }
  if ('narracao' in p) { const n = p.narracao; delete p.narracao; if (n && n.uri) porLegado(p, 'narracao', n); }
  if (p.versaoFaixas !== 41) p.versaoFaixas = 41;
  return p;
}
/**
 * Põe (ou troca) a faixa que faz o papel da música (tipo 'musica': uri, nome, duracao, volume, ini, sumir, batidas...)
 * ou da narração (tipo 'narracao': uri, nome, duracao, ini, fim, volume, galeria). a null tira essa faixa.
 * Devolve a faixa. Não confere o limite de faixas: quem chama confere (o projeto antigo nunca perde o áudio).
 */
function porLegado(p, tipo, a) {
  if (!Array.isArray(p.faixas)) p.faixas = [];
  const lista = p.faixas, musica = tipo === 'musica';
  let f = lista.find(x => x.origemLegado === tipo);
  if (!a || !a.uri) { if (f) lista.splice(lista.indexOf(f), 1); return null; }
  const fo = fontePorArquivo(p, { uri: a.uri, nome: a.nome || (musica ? 'música' : 'voz'), duracao: a.duracao || 0 });
  const ini = Math.max(0, Math.round(a.ini || 0));
  const fim = Math.round(musica ? (a.duracao || fo.duracao || 0) : (a.fim || a.duracao || fo.duracao || 0));
  if (!f) {
    // a narração abaixava a música enquanto tocava: a faixa dela vem com "abaixa" ligado
    f = { id: novoId(), nome: '', volume: 100, abaixar: !musica, trechos: [], origemLegado: tipo };
    lista.push(f);
  }
  f.trechos = [{ id: novoId(), fonte: fo.id, ini, fim, entra: 0, repetir: musica }];
  // volumes como o Exportador lia: música sem volume = 30; narração com 0 ou sem volume = 100
  f.volume = musica ? (a.volume === undefined || a.volume === null ? 30 : +a.volume) : (+a.volume || 100);
  if (musica) { for (const k of CAMPOS_FUNDO) { if (a[k] !== undefined) f[k] = a[k]; else delete f[k]; } }
  else if (a.galeria) f.galeria = a.galeria; else delete f.galeria;
  return f;
}
function faixaLegado(p, tipo) { return faixasDe(p).find(f => f.origemLegado === tipo && f.trechos.length) || null; }
function primeiroTrecho(f) { return f.trechos.slice().sort((x, y) => (x.entra || 0) - (y.entra || 0))[0]; }
/** A música como a 3.x lia (uri, nome, duracao, volume, ini, batidas...), tirada da faixa dela; null sem música. */
function musicaDe(p) {
  const f = faixaLegado(p, 'musica'); if (!f) return null;
  const t = primeiroTrecho(f), fo = fonteDe(p, t.fonte); if (!fo) return null;
  const m = { faixa: f, uri: fo.uri, nome: fo.nome, duracao: fo.duracao || 0, volume: f.volume === undefined ? 30 : f.volume, ini: t.ini || 0 };
  for (const k of CAMPOS_FUNDO) if (f[k] !== undefined) m[k] = f[k];
  return m;
}
/** A narração como a 3.x lia (uri, nome, duracao, ini, fim, volume, galeria), tirada da faixa dela; null sem narração. */
function narracaoDe(p) {
  const f = faixaLegado(p, 'narracao'); if (!f) return null;
  const t = primeiroTrecho(f), fo = fonteDe(p, t.fonte); if (!fo) return null;
  const n = { faixa: f, uri: fo.uri, nome: fo.nome, duracao: fo.duracao || 0, ini: t.ini || 0, fim: t.fim || 0, volume: f.volume || 100 };
  if (f.galeria) n.galeria = f.galeria;
  return n;
}
/**
 * A faixa ainda tem o formato antigo (um trecho só, do começo do vídeo)? Então ela vai para o Android pelo caminho
 * antigo (música com o volume que abaixa e some; narração), que também é o único que a exportação do PC mistura.
 * Mexida (mais trechos, entra depois, música cortada no fim ou sem repetir), vira faixa comum e perde o abaixar/sumir.
 */
function legadoSimples(p, f) {
  if (!f || !f.origemLegado || f.trechos.length !== 1) return false;
  const t = f.trechos[0], fo = fonteDe(p, t.fonte);
  if (!fo || (t.entra || 0) > 20) return false;
  if (f.origemLegado === 'musica') return !!t.repetir && (!fo.duracao || (t.fim || 0) >= fo.duracao - 50);
  if (f.origemLegado === 'narracao') return !t.repetir;
  return false;
}
/** "Pôr música": o áudio escolhido vira uma faixa nova que repete até o fim do vídeo. A primeira faz o papel de fundo. */
function musicaNaFaixaNova(a) {
  if (!P || !a) return;
  const fx = faixasDe(P);
  if (fx.length >= MAX_FAIXAS) { anunciar('Já tem ' + MAX_FAIXAS + ' faixas, o máximo. Tire uma faixa antes de pôr outra música.'); return; }
  lembrar();
  const fundo = !fx.some(f => f.origemLegado === 'musica');
  let f;
  if (fundo) f = porLegado(P, 'musica', { uri: a.uri, nome: a.nome, duracao: a.duracao, volume: 30 });
  else {
    const fo = fontePorArquivo(P, a);
    f = { id: novoId(), nome: '', volume: 30, abaixar: false, trechos: [{ id: novoId(), fonte: fo.id, ini: 0, fim: fo.duracao || a.duracao || 0, entra: 0, repetir: true }] };
    fx.push(f);
  }
  const k = fx.indexOf(f);
  salvar(); desenharAbas();
  if (telaAtual === 'projeto') { selecionarAba('faixa-' + k, false); setTimeout(() => $('h-faixa').focus(), 60); }
  const fo = fonteDe(P, f.trechos[0].fonte);
  setTimeout(() => anunciar('Faixa ' + (k + 1) + ' criada com ' + fo.nome + ', ' + falarTempo(fo.duracao || 0) + ', repetindo até o fim do vídeo, volume 30 por cento.' +
    (fundo ? ' Ela toca como fundo: abaixa nas falas e some no fim.' : '')), 500);
  // as batidas servem para o zoom no ritmo e os textos que pulsam
  if (fundo && A && A.batidas) { const id = 'pb' + Date.now(); esperandoBatidas[id] = { para: 'projeto', projeto: P.id, uri: a.uri }; A.batidas(id, a.uri); }
}
const lenTrecho = t => Math.max(0, (t.fim || 0) - (t.ini || 0));
/**
 * Cada trecho em ordem, com quanto do vídeo ele cobre (ocupa): vai até o próximo trecho da mesma faixa ou até o fim
 * do vídeo; com repetir, as cópias enchem esse espaço. corte: 'proximo' ou 'fim' quando o trecho não cabe inteiro.
 */
function vaosFaixa(f, total) {
  const ts = f.trechos.slice().sort((x, y) => (x.entra || 0) - (y.entra || 0));
  return ts.map((t, i) => {
    const prox = i + 1 < ts.length ? ts[i + 1].entra || 0 : Infinity;
    const limite = Math.min(prox, total), livre = Math.max(0, limite - (t.entra || 0));
    const ocupa = t.repetir ? livre : Math.min(lenTrecho(t), livre);
    const corte = !t.repetir && lenTrecho(t) > livre + 50 ? (prox < total ? 'proximo' : 'fim') : '';
    return { t, i, ocupa, corte, ateProximo: prox < total };
  });
}
/** Onde acaba o último trecho da faixa (o lugar natural para pôr o próximo). */
/** Conta só o que toca de verdade (um áudio de 10 min cortado no fim do vídeo acaba no fim do vídeo). */
function fimDaFaixa(f, total) {
  if (total === undefined) total = duracaoProjeto(P);
  return vaosFaixa(f, total).reduce((m, v) => Math.max(m, (v.t.entra || 0) + v.ocupa), 0);
}
/** As faixas como o Android monta: cada uma com os trechos que tocam, em ordem e sem sobrepor. */
function faixasParaMontar(p) {
  const total = Math.round(duracaoProjeto(p));
  return faixasDe(p).filter(f => !legadoSimples(p, f)).map(f => ({
    volume: f.volume === undefined ? 100 : f.volume, ate: total,
    trechos: vaosFaixa(f, total).filter(v => v.ocupa > 20 && fonteDe(p, v.t.fonte)).map(v => ({
      uri: fonteDe(p, v.t.fonte).uri, ini: v.t.ini || 0, fim: v.t.fim || 0, entra: Math.round(v.t.entra || 0), ocupa: Math.round(v.ocupa)
    }))
  })).filter(f => f.trechos.length);
}
/** Trechos do vídeo em que a música abaixa por causa das faixas marcadas com "Abaixa". */
function abaixarPelasFaixas(p) {
  const total = duracaoProjeto(p), r = [];
  for (const f of faixasDe(p)) if (f.abaixar && f.origemLegado !== 'musica') for (const v of vaosFaixa(f, total)) if (v.ocupa > 0) r.push([v.t.entra || 0, (v.t.entra || 0) + v.ocupa]);
  return r;
}
function textoTrecho(v) {
  const t = v.t, fo = fonteDe(P, t.fonte);
  let s = 'Trecho ' + (v.i + 1) + ': ' + (fo ? fo.nome : 'áudio que sumiu') + ', ' + falarTempo(lenTrecho(t));
  if ((t.ini || 0) > 0 || (fo && fo.duracao && t.fim < fo.duracao - 50)) s += ', do ' + falarTempo(t.ini || 0) + ' ao ' + falarTempo(t.fim) + ' do áudio';
  s += ', entra ' + (t.entra ? 'aos ' + falarTempo(t.entra) : 'no começo') + ' do vídeo';
  if (t.repetir) s += ', repete até ' + (v.ateProximo ? 'o próximo trecho' : 'o fim do vídeo');
  s += '.';
  if (v.ocupa <= 20) s += ' Não toca: ' + ((t.entra || 0) >= duracaoProjeto(P) ? 'o vídeo acaba antes.' : 'o próximo trecho entra no mesmo momento.');
  else if (v.corte === 'proximo') s += ' Cortado aos ' + falarTempo(v.ocupa) + ', porque o próximo trecho entra.';
  else if (v.corte === 'fim') s += ' Cortado aos ' + falarTempo(v.ocupa) + ', porque o vídeo acaba.';
  return s;
}
/** Nome falado da faixa: "Faixa 2" ou "Faixa 2, Voz do Pedro" quando a pessoa deu nome. */
function nomeFaixa(f, k) { return 'Faixa ' + (k + 1) + (f.nome ? ', ' + f.nome : ''); }
/** O que a faixa faz além de tocar: fundo (a antiga música) ou abaixar a faixa de fundo. */
function papelFaixa(p, f) {
  if (f.origemLegado === 'musica' && f.trechos.length) {
    if (!legadoSimples(p, f)) return ', toca como faixa comum: com a faixa mexida, ela não abaixa sozinha nem some no fim';
    const m = musicaDe(p);
    return ', toca como fundo: abaixa nas falas e some no fim' + (m && m.batidas ? '. ' + ritmoTexto(m) : '');
  }
  return f.abaixar ? ', abaixa a faixa de fundo' : '';
}
function textoFaixa(f, k) {
  const n = f.trechos.length;
  if (!n) return nomeFaixa(f, k) + ': ainda sem áudio. Traga um áudio do celular, cole um trecho copiado ou grave a sua voz.';
  return nomeFaixa(f, k) + ': ' + (n === 1 ? '1 trecho' : n + ' trechos') + ', volume ' + (f.volume === undefined ? 100 : f.volume) + ' por cento' + papelFaixa(P, f) + '.';
}

function fotosDoAlbum(p) { if (!p.album) p.album = []; return p.album; }
const ehFotoClipe = c => c.imagem || c.origem === 'foto';
function idxFaixa(aba) { const m = /^faixa-(\d)$/.exec(aba || ''); return m ? +m[1] : -1; }
function faixaAberta() { const k = idxFaixa(abaAtual); return P && k >= 0 ? faixasDe(P)[k] || null : null; }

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
  rotuloAba($('aba-linha'), 'Linha do tempo', P.clipes.length ? (P.clipes.length === 1 ? '1 cena' : P.clipes.length + ' cenas') : 'vazia');
  const nFotos = fotosNoVideo === 1 ? '1 foto' : fotosNoVideo + ' fotos';
  rotuloAba($('aba-midia'), 'Mídia', fotosNoVideo || album ? nFotos + ' no vídeo' + (album ? ', ' + album + ' no álbum' : '') : 'vídeos e fotos',
    fotosNoVideo || album ? nFotos + (album ? ' · ' + album + ' álbum' : '') : 'vídeos e fotos');
  const fx = faixasDe(P), trs = fx.reduce((n, f) => n + f.trechos.length, 0);
  const partes = [fx.length ? (fx.length === 1 ? '1 faixa' : fx.length + ' faixas') : 'sem faixas'];
  rotuloAba($('aba-audio'), 'Áudio', partes.join(', ') + (trs ? ', ' + (trs === 1 ? '1 trecho' : trs + ' trechos') : ''), partes.join(' · '));
  rotuloAba($('aba-texto'), 'Texto e efeitos', P.fundo ? 'com fundo trocado' : 'textos e fundo', 'textos e fundo');
  rotuloAba($('aba-criar'), 'Criar com ajuda', 'montagem e IA', 'montagem, IA');
  rotuloAba($('aba-resultado'), 'Resultado', P.clipes.length ? falarTempo(duracaoProjeto(P)) : 'sem vídeo');
  $('b-nova-faixa').hidden = fx.length >= MAX_FAIXAS;
  $('b-nova-faixa').textContent = 'Adicionar uma faixa vazia (' + fx.length + ' de ' + MAX_FAIXAS + ')';
  $('b-musica').hidden = $('b-audio-gravar-voz').hidden = fx.length >= MAX_FAIXAS;
  if (idxFaixa(abaAtual) >= fx.length) abaAtual = 'audio';
  selecionarAba(abaAtual, false);
}
/** Aba Áudio: cada faixa é um botão que abre a faixa. */
function desenharListaFaixas() {
  const l = $('lista-faixas'); l.textContent = '';
  const fx = faixasDe(P);
  if (!fx.length) { const p = document.createElement('p'); p.className = 'ajuda'; p.textContent = 'Nenhuma faixa ainda. Uma faixa guarda trechos de áudio postos em momentos do vídeo: voz, música, efeitos.'; l.appendChild(p); }
  fx.forEach((f, k) => {
    const b = document.createElement('button');
    b.id = 'b-faixa-' + k;
    const n = f.trechos.length, fo = n ? fonteDe(P, primeiroTrecho(f).fonte) : null;
    // diz o que tem dentro (o áudio do primeiro trecho), sem virar o nome da faixa
    b.textContent = nomeFaixa(f, k) + ': ' + (n ? (n === 1 ? '1 trecho' : n + ' trechos') + (fo ? ', ' + fo.nome : '') : 'vazia') + papelFaixa(P, f) + '. Toque para abrir.';
    b.onclick = () => selecionarAba('faixa-' + k, true);
    l.appendChild(itemComAcoes(b, 'a faixa ' + (k + 1), () => acoesDaFaixa(f.id)));
  });
}
/** A linha do tempo inteira em texto, para ouvir de uma vez. */
function textoLinhaDoTempo(p) {
  const total = duracaoProjeto(p), r = [];
  r.push('Projeto ' + p.nome + ': ' + (p.clipes.length === 1 ? '1 cena' : p.clipes.length + ' cenas') + ', ' + falarTempo(total) + ' no total.');
  let t = 0;
  p.clipes.forEach((c, i) => {
    const d = duracaoFinal(c);
    r.push('Cena ' + (i + 1) + ': ' + (ehFotoClipe(c) ? 'foto' : 'vídeo') + (c.nome ? ' ' + c.nome : '') + ', de ' + falarTempo(t) + ' a ' + falarTempo(t + d) + (c.textos && c.textos.length ? ', com ' + (c.textos.length === 1 ? '1 texto' : c.textos.length + ' textos') : '') + '.');
    t += d;
  });
  const fx = faixasDe(p);
  if (!fx.length) r.push('Sem faixas de áudio.');
  fx.forEach((f, k) => {
    r.push(nomeFaixa(f, k) + ', volume ' + (f.volume === undefined ? 100 : f.volume) + ' por cento' + papelFaixa(p, f) + (f.trechos.length ? ':' : ': vazia.'));
    for (const v of vaosFaixa(f, total)) {
      const fo = fonteDe(p, v.t.fonte);
      r.push('  ' + (fo ? fo.nome : 'áudio que sumiu') + ', ' + falarTempo(lenTrecho(v.t)) + (v.t.ini ? ', a partir de ' + falarTempo(v.t.ini) + ' do áudio' : '') + ', toca de ' + falarTempo(v.t.entra || 0) + ' a ' + falarTempo((v.t.entra || 0) + v.ocupa) + (v.t.repetir ? ', repetindo' : '') + (v.ocupa <= 20 ? ', não toca' : '') + '.');
    }
  });
  return r.join('\n');
}
$('b-lista-falada').onclick = () => {
  const c = $('pr-lista-falada');
  c.hidden = false; c.textContent = textoLinhaDoTempo(P);
  setTimeout(() => c.focus(), 60);
};
$('b-ir-cenas').onclick = () => selecionarAba('linha', true);

function selecionarAba(nome, focar) {
  nome = ALIAS_ABA[nome] || nome;
  const k = idxFaixa(nome), aba = k >= 0 ? 'audio' : nome;   // a faixa aberta fica dentro da aba Áudio
  if (!$('aba-' + aba) || $('aba-' + aba).hidden) nome = 'linha';
  abaAtual = nome;
  if (P) { abasGuardadas[P.id] = nome; try { localStorage.setItem('cena.abas', JSON.stringify(abasGuardadas)); } catch (e) { /* tanto faz */ } }
  const painel = k >= 0 ? 'painel-faixa' : 'painel-' + nome;
  for (const t of document.querySelectorAll('#pr-abas [role=tab]')) {
    const sel = t.id === 'aba-' + (idxFaixa(nome) >= 0 ? 'audio' : nome);
    t.setAttribute('aria-selected', sel ? 'true' : 'false');
    t.tabIndex = sel ? 0 : -1;
  }
  for (const p of document.querySelectorAll('#tela-projeto .painel')) p.hidden = p.id !== painel;
  if (k >= 0) desenharFaixa();
  if (nome === 'audio') desenharListaFaixas();
  if (nome === 'midia') desenharFotosProjeto();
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
  return (P && abasGuardadas[P.id]) || 'linha';
}

// ---- faixas de áudio (4.0: trechos) ----
let faixaEscolhendo = null, ouvindoTrecho = false, trechoAberto = null, vozParaFaixa = null;
/** Trecho copiado: vale entre faixas e entre projetos (leva o arquivo junto). */
let trechoCopiado = null;
opcoesVolume($('fx-volume'), 200);
function trechoDe(f, id) { return f && f.trechos.find(t => t.id === id) || null; }
function desenharFaixa() {
  const k = idxFaixa(abaAtual), f = faixaAberta();
  if (!f) return;
  if (!trechoDe(f, trechoAberto)) trechoAberto = null;
  $('h-faixa').textContent = 'Faixa ' + (k + 1) + (f.nome ? ': ' + f.nome : '');
  $('b-fx-renomear').textContent = f.nome ? 'Renomear a faixa (agora: ' + f.nome + ')' : 'Dar um nome à faixa';
  $('fx-resumo').textContent = textoFaixa(f, k);
  const total = duracaoProjeto(P), vaos = vaosFaixa(f, total);
  const l = $('fx-trechos'); l.textContent = '';
  for (const v of vaos) {
    const b = document.createElement('button');
    b.id = 'trecho-' + v.t.id; b.className = 'trecho-item' + (v.t.id === trechoAberto ? ' aberto' : '');
    b.textContent = textoTrecho(v) + (v.t.id === trechoAberto ? ' Aberto, os controles estão logo abaixo.' : '');
    b.onclick = () => abrirTrecho(v.t.id);
    l.appendChild(itemComAcoes(b, 'o trecho ' + (v.i + 1), () => acoesDoTrecho(f, v.t.id)));
  }
  $('fx-sem-trechos').hidden = vaos.length > 0;
  // controles do trecho aberto
  const t = trechoDe(f, trechoAberto), caixa = $('fx-trecho');
  caixa.hidden = !t;
  if (t) {
    const v = vaos.find(x => x.t === t), fo = fonteDe(P, t.fonte);
    $('h-trecho').textContent = 'Trecho ' + (v.i + 1) + (fo ? ': ' + fo.nome : '') + (v.ocupa <= 20 ? ', não toca' : '');
    $('tr-resumo').textContent = textoTrecho(v);
    $('b-tr-ouvir').textContent = ouvindoTrecho ? 'Parar de ouvir' : 'Ouvir o trecho';
    $('b-tr-entra').textContent = 'Momento em que entra no vídeo: ' + (t.entra ? falarTempo(t.entra) : 'no começo');
    $('b-tr-ini').textContent = 'Onde o trecho começa no áudio: ' + falarTempo(t.ini || 0);
    $('b-tr-fim').textContent = 'Onde o trecho termina no áudio: ' + falarTempo(t.fim || 0);
    $('tr-repetir').value = t.repetir ? 'sim' : 'nao';
  }
  // colar
  const c = trechoCopiado;
  $('b-fx-colar').hidden = !c;
  if (c) $('b-fx-colar').textContent = 'Colar o trecho copiado: ' + c.nome + ', ' + falarTempo(c.fim - c.ini) + ' (do ' + falarTempo(c.ini) + ' ao ' + falarTempo(c.fim) + ')';
  // áudios do projeto
  const lf = $('fx-fontes'); lf.textContent = '';
  const fontes = fontesDe(P);
  $('fx-sem-fontes').hidden = fontes.length > 0;
  for (const fo of fontes) {
    const usos = faixasDe(P).reduce((n, x) => n + x.trechos.filter(t2 => t2.fonte === fo.id).length, 0);
    const b = document.createElement('button');
    b.id = 'fonte-' + fo.id; b.className = 'fonte-item';
    b.textContent = 'Abrir no cursor para marcar e copiar: ' + fo.nome + ', ' + falarTempo(fo.duracao || 0) + (fo.origem ? ', do YouTube' : '') + ', ' + (usos ? (usos === 1 ? 'usado em 1 trecho' : 'usado em ' + usos + ' trechos') : 'ainda sem uso') + '.';
    b.onclick = () => abrirCursorFonte(fo.id, null);
    const inteiro = document.createElement('button');
    inteiro.className = 'fonte-inteiro';
    inteiro.textContent = 'Pôr ' + fo.nome + ' inteiro nesta faixa';
    inteiro.onclick = () => porTrecho(f, fo, 0, fo.duracao || 0, fimDaFaixa(f), 'fonte-' + fo.id);
    lf.append(b, inteiro);
  }
  $('fx-volume').value = String(f.volume === undefined ? 100 : f.volume);
  $('fx-abaixar').value = f.abaixar ? 'sim' : 'nao';
  // a faixa de fundo não abaixa a si mesma
  $('fx-abaixar').hidden = document.querySelector('label[for=fx-abaixar]').hidden = f.origemLegado === 'musica';
}
function mudouFaixa(frase, foco) {
  salvar(); desenharAbas(); desenharFaixa();
  if (foco) setTimeout(() => { const e = $(foco); if (e) e.focus(); }, 60);
  // 4.1: a fala vem depois do foco, senão o leitor corta o aviso quando o foco muda
  if (frase) setTimeout(() => anunciar(frase), foco ? 500 : 0);
}
function abrirTrecho(id) {
  pararFaixa();
  trechoAberto = trechoAberto === id ? null : id;
  desenharFaixa();
  setTimeout(() => (trechoAberto ? $('h-trecho') : $('trecho-' + id)).focus(), 60);
}
/** Põe um trecho de uma fonte na faixa, no momento "entra" do vídeo, e abre ele. */
function porTrecho(f, fo, ini, fim, entra, foco, jaLembrou) {
  if (!fo || fim - ini <= 50) { anunciar('Esse trecho está vazio.'); return; }
  if (!jaLembrou) lembrar();
  const t = { id: novoId(), fonte: fo.id, ini: Math.round(ini), fim: Math.round(fim), entra: Math.round(entra), repetir: false };
  f.trechos.push(t);
  trechoAberto = t.id;
  const total = duracaoProjeto(P), v = vaosFaixa(f, total).find(x => x.t === t);
  let frase = 'Trecho ' + (v.i + 1) + ' posto: ' + fo.nome + ', ' + falarTempo(fim - ini) + ', entra ' + (entra ? 'aos ' + falarTempo(entra) : 'no começo') + '.';
  if (v.ocupa <= 20) frase += ' Atenção: ele não toca, ' + (entra >= total ? 'o vídeo acaba antes.' : 'outro trecho entra no mesmo momento.');
  else if (v.corte) frase += ' Ele é cortado aos ' + falarTempo(v.ocupa) + (v.corte === 'proximo' ? ', porque o próximo trecho entra.' : ', porque o vídeo acaba.');
  mudouFaixa(frase, foco || 'h-trecho');
}
$('b-fx-voltar').onclick = () => {
  const k = idxFaixa(abaAtual); pararFaixa(); trechoAberto = null;
  selecionarAba('audio', false);
  setTimeout(() => { const b = $('b-faixa-' + k); (b || $('h-audio')).focus(); }, 60);
};
$('b-nova-faixa').onclick = () => {
  const fx = faixasDe(P);
  if (fx.length >= MAX_FAIXAS) { anunciar('Já tem ' + MAX_FAIXAS + ' faixas, o máximo.'); return; }
  lembrar();
  fx.push({ id: novoId(), nome: '', volume: 100, abaixar: false, trechos: [] });
  salvar(); desenharAbas();
  selecionarAba('faixa-' + (fx.length - 1), false);
  setTimeout(() => $('b-fx-escolher').focus(), 60);
  anunciar('Faixa ' + fx.length + ' criada. Agora traga um áudio, cole um trecho ou grave a sua voz.');
};
$('b-fx-escolher').onclick = () => {
  const f = faixaAberta(); if (!f) return;
  pararFaixa();
  faixaEscolhendo = f.id; audioPara = 'faixa';
  if (A) A.escolherAudio(); else anunciar('Escolher áudio só funciona no app.');
};
/** Volta do seletor de arquivos (arquivosEscolhidos, tipo "audio"): o áudio vira fonte do projeto e entra inteiro depois do último trecho. */
function audioDaFaixa(a) {
  const id = faixaEscolhendo; faixaEscolhendo = null;
  const k = P ? faixasDe(P).findIndex(f => f.id === id) : -1;
  if (k < 0) return;
  if (!a) { anunciar('Nenhum áudio escolhido.'); return; }
  const f = P.faixas[k];
  const fo = fontePorArquivo(P, a);
  if (telaAtual === 'projeto') selecionarAba('faixa-' + k, false);
  porTrecho(f, fo, 0, fo.duracao || a.duracao || 0, fimDaFaixa(f));
}
$('b-fx-colar').onclick = async () => {
  const f = faixaAberta(), c = trechoCopiado; if (!f || !c) return;
  const total = duracaoProjeto(P);
  // com o projeto pausado, o lugar natural é onde ele parou; senão, depois do último trecho
  const sugestao = projetoTocandoAgora && projetoPausado ? posProjeto : fimDaFaixa(f);
  const ms = await perguntarTempo('Em que momento do vídeo o trecho entra?', Math.min(sugestao, total), Math.max(0, total));
  $('b-fx-colar').focus();
  if (ms === null) return;
  const fo = fontePorArquivo(P, { uri: c.uri, nome: c.nome, duracao: c.duracao });
  porTrecho(f, fo, c.ini, c.fim, ms);
};
$('b-audio-gravar-voz').onclick = () => {
  if (faixasDe(P).length >= MAX_FAIXAS) { anunciar('Já tem ' + MAX_FAIXAS + ' faixas, o máximo. Tire uma faixa antes.'); return; }
  pararFaixa();
  abrirSlides({ id: P.id, formato: P.formato }, true);
  vozParaFaixa = 'nova';
  anunciar('Gravando a sua voz para uma faixa nova. Quando terminar, use o botão de pôr no projeto.');
};
$('b-musica').onclick = () => { pararFaixa(); musicaPara = 'projeto'; if (A) A.escolherMusica(); else anunciar('Escolher música só funciona no app.'); };
$('b-fx-gravar-voz').onclick = () => {
  const f = faixaAberta(); if (!f) return;
  pararFaixa();
  abrirSlides({ id: P.id, formato: P.formato }, true);
  vozParaFaixa = f.id;
  anunciar('Gravando voz para a faixa ' + (idxFaixa(abaAtual) + 1) + '. Quando terminar, use o botão de pôr no projeto.');
};
/** A voz gravada na tela de narração (slides.js, modo só voz) entra como trecho da faixa. Devolve true se tratou. */
function vozNaFaixa(p, n) {
  const id = vozParaFaixa; vozParaFaixa = null;
  // 4.1: "Gravar a sua voz" da tela Áudio: a faixa só nasce quando a voz chega (cancelar não deixa faixa vazia)
  if (id === 'nova' && n && n.uri) {
    if (faixasDe(p).length >= MAX_FAIXAS) { anunciar('O projeto já tem ' + MAX_FAIXAS + ' faixas, o máximo. A voz ficou na tela de gravação.'); return true; }
    P = p; lembrar();
    faixasDe(p).push({ id: novoId(), nome: '', volume: 100, abaixar: true, trechos: [] });
    const k = p.faixas.length - 1, fo = fontePorArquivo(p, { uri: n.uri, nome: n.nome || 'Voz', duracao: n.duracao || 0 });
    abaAtual = 'faixa-' + k;
    abrirProjeto(p, 'h-faixa');
    porTrecho(p.faixas[k], fo, n.ini || 0, n.fim || n.duracao || 0, projetoTocandoAgora && projetoPausado ? posProjeto : 0, 'h-trecho', true);
    return true;
  }
  const k = id ? faixasDe(p).findIndex(f => f.id === id) : -1;
  if (k < 0 || !n || !n.uri) return false;
  P = p; abaAtual = 'faixa-' + k;
  const f = p.faixas[k], fo = fontePorArquivo(p, { uri: n.uri, nome: n.nome || 'Voz', duracao: n.duracao || 0 });
  abrirProjeto(p, 'b-fx-gravar-voz');
  porTrecho(f, fo, n.ini || 0, n.fim || n.duracao || 0, projetoTocandoAgora && projetoPausado ? posProjeto : fimDaFaixa(f));
  return true;
}
function pararFaixa() {
  if (ouvindoTrecho && A) A.fecharTocador();
  ouvindoTrecho = false;
  $('b-tr-ouvir').textContent = 'Ouvir o trecho';
}
function trechoAbertoAgora() { const f = faixaAberta(); return { f, t: trechoDe(f, trechoAberto) }; }
$('b-tr-ouvir').onclick = () => {
  const { f, t } = trechoAbertoAgora(), fo = t && fonteDe(P, t.fonte);
  if (!A || !fo) return;
  if (ouvindoTrecho) { pararFaixa(); anunciar('Parado.'); return; }
  pararMusica();
  if (projetoTocandoAgora) pararProjetoInteiro();
  A.abrirTocador(fo.uri, t.ini || 0, t.fim || 0, Math.min(1, (f.volume === undefined ? 100 : f.volume) / 100)); A.tocar();
  ouvindoTrecho = true;
  $('b-tr-ouvir').textContent = 'Parar de ouvir';
};
{
  const antes = window.clipeAcabou;
  window.clipeAcabou = () => { if (ouvindoTrecho) { pararFaixa(); anunciar('Fim do trecho.'); return; } if (antes) antes(); };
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
$('b-tr-entra').onclick = async () => {
  const { t } = trechoAbertoAgora(); if (!t) return;
  const ms = await perguntarTempo('Em que momento do vídeo o trecho entra?', t.entra || 0, Math.max(0, duracaoProjeto(P)));
  $('b-tr-entra').focus();
  if (ms === null) return;
  lembrar(); t.entra = ms;
  mudouFaixa(null);
  // fala o resumo já refeito (a ordem dos trechos pode ter mudado)
  anunciar('O trecho entra ' + (ms ? 'aos ' + falarTempo(ms) : 'no começo') + ' do vídeo. ' + $('tr-resumo').textContent);
};
$('b-tr-ini').onclick = async () => {
  const { t } = trechoAbertoAgora(); if (!t) return;
  const ms = await perguntarTempo('Onde o trecho começa no áudio?', t.ini || 0, Math.max(0, (t.fim || 0) - 100));
  $('b-tr-ini').focus();
  if (ms === null) return;
  lembrar(); t.ini = ms;
  const f = faixaAberta();
  if (f && f.origemLegado === 'musica' && f.batidas && t.ini > 0) { const b = f.batidas.find(x => x >= t.ini - 150); if (b !== undefined && b < (t.fim || Infinity) - 100) t.ini = b; }
  mudouFaixa('O trecho começa em ' + falarTempo(t.ini) + ' do áudio' + (t.ini !== ms ? ', na batida mais perto' : '') + ', ' + falarTempo(lenTrecho(t)) + '.');
};
$('b-tr-fim').onclick = async () => {
  const { t } = trechoAbertoAgora(), fo = t && fonteDe(P, t.fonte); if (!t) return;
  const max = (fo && fo.duracao) || 36e5;
  const ms = await perguntarTempo('Onde o trecho termina no áudio?', t.fim || max, max);
  $('b-tr-fim').focus();
  if (ms === null) return;
  if (ms <= (t.ini || 0)) { anunciar('O fim precisa vir depois do começo, ' + falarTempo(t.ini || 0) + '.'); return; }
  lembrar(); t.fim = ms;
  mudouFaixa('O trecho termina em ' + falarTempo(ms) + ' do áudio, ' + falarTempo(lenTrecho(t)) + '.');
};
$('tr-repetir').onchange = () => {
  const { t } = trechoAbertoAgora(); if (!t) return;
  lembrar(); t.repetir = $('tr-repetir').value === 'sim';
  mudouFaixa(t.repetir ? 'O trecho repete até o próximo trecho ou o fim do vídeo.' : 'Não repete.');
};
$('b-tr-copiar').onclick = () => {
  const { t } = trechoAbertoAgora(), fo = t && fonteDe(P, t.fonte); if (!fo) return;
  copiarTrecho(fo, t.ini || 0, t.fim || 0);
  desenharFaixa();
};
function copiarTrecho(fo, ini, fim) {
  trechoCopiado = { uri: fo.uri, nome: fo.nome, duracao: fo.duracao || 0, ini: Math.round(ini), fim: Math.round(fim) };
  anunciar('Trecho copiado: ' + fo.nome + ', ' + falarTempo(fim - ini) + '. Cole em qualquer faixa com Colar o trecho copiado.');
}
let confirmaTirarTrecho = 0;
$('b-tr-tirar').onclick = () => {
  const { f, t } = trechoAbertoAgora(); if (!t) return;
  if (Date.now() - confirmaTirarTrecho > 6000) { confirmaTirarTrecho = Date.now(); $('b-tr-tirar').textContent = 'Confirmar: tirar este trecho'; anunciar('Toque de novo para confirmar. O áudio continua no projeto.'); return; }
  confirmaTirarTrecho = 0; $('b-tr-tirar').textContent = 'Tirar este trecho';
  pararFaixa(); lembrar();
  f.trechos = f.trechos.filter(x => x !== t); trechoAberto = null;
  mudouFaixa('Trecho tirado. Dá para desfazer.', 'h-faixa');
};
$('b-tr-fechar').onclick = () => { const id = trechoAberto; pararFaixa(); trechoAberto = null; desenharFaixa(); setTimeout(() => { const b = $('trecho-' + id); (b || $('h-faixa')).focus(); }, 60); };
$('fx-volume').onchange = () => {
  const f = faixaAberta(); if (!f) return;
  lembrar(); f.volume = +$('fx-volume').value;
  if (ouvindoTrecho && A) A.volumeTocador(Math.min(1, f.volume / 100));
  mudouFaixa('Faixa em ' + f.volume + ' por cento.');
};
$('fx-abaixar').onchange = () => { const f = faixaAberta(); if (!f) return; lembrar(); f.abaixar = $('fx-abaixar').value === 'sim'; mudouFaixa(f.abaixar ? 'A faixa de fundo abaixa enquanto esta toca.' : 'A faixa de fundo fica no mesmo volume.'); };
/** 4.1: nome por botão e janela. Vazio volta a ser só "Faixa N". */
async function renomearFaixa(k, foco) {
  const f = P && faixasDe(P)[k]; if (!f) return;
  const v = await perguntar('Nome da faixa ' + (k + 1) + '. Deixe vazio para ela se chamar só Faixa ' + (k + 1) + '.', f.nome || '', 'text');
  if (foco && $(foco)) $(foco).focus();
  if (v === null) return;
  const nome = v.trim().slice(0, 40);
  if (nome === (f.nome || '')) return;
  lembrar(); f.nome = nome;
  mudouFaixa(nome ? 'A faixa ' + (k + 1) + ' agora se chama ' + nome + '.' : 'A faixa ' + (k + 1) + ' ficou sem nome.', foco);
}
$('b-fx-renomear').onclick = () => renomearFaixa(idxFaixa(abaAtual), 'b-fx-renomear');
let confirmaTirarFaixa = 0;
$('b-fx-tirar').onclick = () => {
  const k = idxFaixa(abaAtual), f = faixaAberta(); if (!f) return;
  if (Date.now() - confirmaTirarFaixa > 6000) { confirmaTirarFaixa = Date.now(); $('b-fx-tirar').textContent = 'Confirmar: tirar a faixa ' + (k + 1); anunciar('Toque de novo para confirmar. Os áudios continuam no projeto.'); return; }
  confirmaTirarFaixa = 0; $('b-fx-tirar').textContent = 'Tirar esta faixa';
  pararFaixa(); lembrar();
  P.faixas.splice(k, 1);
  // a narração dos slides tirada não volta quando os slides forem montados de novo
  if (f.origemLegado === 'narracao' && P.slides) P.slides.narracao = null;
  salvar();
  abaAtual = 'audio';
  desenharAbas();
  selecionarAba(abaAtual, true);
  anunciar('Faixa ' + (k + 1) + ' tirada.' + (P.faixas.length > k ? ' As de depois subiram um número.' : ''));
};

// ---- cursor num áudio inteiro (modo fonte da tela nativa, 4.0) ----
// Aberto por um trecho: marcar começo e fim muda o próprio trecho. Aberto pela lista de áudios: as marcas ficam só
// no cursor, até copiar.
let cursorFonte = null; // { fonte, faixa, trecho, a, b }
function estadoFonte(pos) {
  const fo = fonteDe(P, cursorFonte.fonte), f = faixasDe(P).find(x => x.id === cursorFonte.faixa), t = trechoDe(f, cursorFonte.trecho);
  const a = t ? t.ini || 0 : cursorFonte.a, b = t ? t.fim || 0 : cursorFonte.b;
  const v = t ? vaosFaixa(f, duracaoProjeto(P)).find(x => x.t === t) : null;
  return { uri: fo.uri, ini: 0, fim: fo.duracao, volume: 100, vel: 1, clipe: 1, total: 1, nome: fo.nome,
    trecho: v ? 'trecho ' + (v.i + 1) + ' da faixa ' + (faixasDe(P).indexOf(f) + 1) : '',
    marcaA: a === null ? -1 : a, marcaB: b === null ? -1 : b, pos: Math.max(0, Math.min(pos, fo.duracao)) };
}
function abrirCursorFonte(fonteId, trechoId) {
  if (!A || !A.abrirCursorFonte) { anunciar('O cursor só existe no app instalado.'); return; }
  const fo = fonteDe(P, fonteId), f = faixaAberta();
  if (!fo) return;
  if (!fo.duracao) { anunciar('Não sei a duração desse áudio, então o cursor não abre. Traga o arquivo de novo.'); return; }
  pararFaixa();
  cursorFonte = { fonte: fonteId, faixa: f ? f.id : null, trecho: trechoId, a: null, b: null, foco: trechoId ? 'b-tr-cursor' : 'fonte-' + fonteId };
  const t = trechoDe(f, trechoId);
  A.abrirCursorFonte(JSON.stringify(estadoFonte(t ? t.ini || 0 : 0)));
}
$('b-tr-cursor').onclick = () => { const { t } = trechoAbertoAgora(); if (t) abrirCursorFonte(t.fonte, t.id); };
window.cursorFonteAcao = (acao, p) => {
  if (!A) return;
  if (!P || !cursorFonte || !fonteDe(P, cursorFonte.fonte)) { A.cursorAtualizar('', 'O projeto não está aberto no app. Feche o cursor e abra de novo.'); return; }
  p = Math.round(+p || 0);
  const f = faixasDe(P).find(x => x.id === cursorFonte.faixa), fo = fonteDe(P, cursorFonte.fonte);
  let t = trechoDe(f, cursorFonte.trecho);
  capturaFala = [];
  try {
    if (acao === 'marcarA') {
      if (t) { if (p >= (t.fim || 0) - 50) anunciar('O começo precisa vir antes do fim do trecho, ' + falarTempo(t.fim) + '.'); else { lembrar(); t.ini = p; salvar(); anunciar('O trecho começa aqui. Agora tem ' + falarTempo(lenTrecho(t)) + '.'); } }
      else { cursorFonte.a = p; anunciar('Começo marcado em ' + falarTempo(p) + '.'); }
    } else if (acao === 'marcarB') {
      if (t) { if (p <= (t.ini || 0) + 50) anunciar('O fim precisa vir depois do começo do trecho, ' + falarTempo(t.ini || 0) + '.'); else { lembrar(); t.fim = p; salvar(); anunciar('O trecho termina aqui. Agora tem ' + falarTempo(lenTrecho(t)) + '.'); } }
      else { cursorFonte.b = p; anunciar('Fim marcado em ' + falarTempo(p) + '.'); }
    } else if (acao === 'copiar') {
      const a = t ? t.ini || 0 : cursorFonte.a, b = t ? t.fim || 0 : cursorFonte.b;
      if (a === null || b === null) anunciar('Marque o começo e o fim do trecho primeiro.');
      else if (Math.abs(b - a) <= 50) anunciar('O trecho marcado está vazio.');
      else copiarTrecho(fo, Math.min(a, b), Math.max(a, b));
    } else if (acao === 'desfazer') {
      if (t) { if (desfazer()) { const f2 = faixasDe(P).find(x => x.id === cursorFonte.faixa); if (!trechoDe(f2, cursorFonte.trecho)) cursorFonte.trecho = null; } }
      else if (cursorFonte.b !== null) { cursorFonte.b = null; anunciar('Fim desmarcado.'); }
      else if (cursorFonte.a !== null) { cursorFonte.a = null; anunciar('Começo desmarcado.'); }
      else anunciar('Nada para desfazer.');
    } else anunciar('Ação desconhecida: ' + acao + '.');
  } catch (e) { anunciar('Erro ao aplicar ' + acao + ': ' + e.message); }
  const fala = capturaFala.join(' ');
  capturaFala = null;
  if (telaAtual === 'projeto') { desenharAbas(); desenharFaixa(); }
  A.cursorAtualizar(JSON.stringify(estadoFonte(p)), fala);
};
window.cursorFonteFechou = () => {
  const c = cursorFonte; cursorFonte = null;
  if (telaAtual !== 'projeto' || !P || !c) return;
  desenharAbas(); desenharFaixa();
  anunciar(trechoCopiado ? 'De volta à faixa. Há um trecho copiado para colar.' : 'De volta à faixa.');
  setTimeout(() => { const b = $(c.foco); if (b && !b.hidden) b.focus(); }, 350);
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
      // quem pôs pelo álbum continua na aba Mídia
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
  const fx = faixasDe(P).filter(f => f.trechos.length).length;
  const partes = [(P.clipes.length === 1 ? '1 clipe' : P.clipes.length + ' clipes') + ', ' + falarTempo(duracaoProjeto(P))];
  partes.push(fx ? (fx === 1 ? '1 faixa de áudio' : fx + ' faixas de áudio') : 'sem áudio além do som das cenas');
  if (P.fundo) partes.push('com fundo trocado');
  $('pr-resultado').textContent = P.clipes.length ? 'O vídeo agora: ' + partes.join(', ') + '.' : 'Ainda não há vídeo: ponha clipes na Linha do tempo.';
}

// ---- mini tocador, embaixo, em todas as abas ----
let projetoPausado = false, posProjeto = 0;
function atualizarMini() {
  const total = P ? duracaoProjeto(P) : 0;
  $('b-mini-tocar').textContent = !projetoTocandoAgora ? 'Tocar o projeto' : projetoPausado ? 'Continuar' : 'Pausar';
  $('b-mini-parar').hidden = !projetoTocandoAgora;
  $('b-mini-tocar').disabled = $('b-mini-cursor').disabled = !P || !P.clipes.length;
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
  copia.fontes = [];
  const mus = musicaDe(base);
  if (mus) {
    const fo = fontePorArquivo(copia, { uri: mus.uri, nome: mus.nome, duracao: mus.duracao || 0 });
    for (let k = 0; k < MAX_FAIXAS; k++)
      copia.faixas.push({ id: novoId(), nome: 'Teste ' + (k + 1), volume: 20, abaixar: false,
        trechos: [{ id: novoId(), fonte: fo.id, ini: 0, fim: mus.duracao || 0, entra: k * 3000, repetir: true }] });
  }
  projetos.unshift(copia); salvar();
  abrirProjeto(copia);
  anunciar('Projeto de teste criado: 30 clipes, ' + falarTempo(duracaoProjeto(copia)) + (copia.faixas.length ? ', ' + copia.faixas.length + ' faixas com a música' : ', sem faixas, porque o projeto original não tem música') + '. Exporte e veja o tempo em Configurações.');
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
