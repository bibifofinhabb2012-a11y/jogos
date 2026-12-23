'use strict';
// ---------- cursor do projeto inteiro (tela nativa TelaCursorProjeto, 4.0) ----------
// A tela nativa dá a posição no tempo do vídeo; aqui ela vira cena + posição dentro do clipe (com a velocidade da cena)
// e o corte é feito direto nos dados, sem mexer no tocador da tela do clipe. Marcadores ficam no tempo do vídeo e
// andam junto quando um corte tira tempo antes deles.
function marcadoresDe(p) { if (!p.marcadores) p.marcadores = []; return p.marcadores; }
function inicioDaCena(p, i) { let t = 0; for (let k = 0; k < i; k++) t += duracaoFinal(p.clipes[k]); return t; }
/** Tempo do vídeo → { i: cena, dentro: ms do vídeo desde o começo da cena, q: ms do clipe (com a velocidade) }. */
function cenaNoTempo(p, pos) {
  let t = 0;
  for (let i = 0; i < p.clipes.length; i++) {
    const d = duracaoFinal(p.clipes[i]);
    if (pos < t + d || i === p.clipes.length - 1) { const dentro = Math.max(0, Math.min(d, pos - t)); return { i, dentro, q: Math.round(dentro * vel(p.clipes[i])), inicio: t, dur: d }; }
    t += d;
  }
  return null;
}
/** Tudo que soa além das cenas (música, narração e faixas), no tempo do vídeo, para o cursor tocar junto. */
function sonsDoCursor(p) {
  const total = Math.round(duracaoProjeto(p));
  const sons = faixasParaMontar(p).map(f => ({ volume: f.volume, trechos: f.trechos.map(t => Object.assign({}, t)) }));
  const mu = musicaParaMontar(p);
  if (mu) sons.push({ volume: mu.volume === undefined ? 30 : mu.volume, abaixar: mu.abaixar || [], nivel: mu.nivelAbaixado || 0.25,
    trechos: [{ uri: mu.uri, ini: mu.ini || 0, fim: musicaDe(p).duracao || 0, entra: 0, ocupa: total }] });
  const na = narracaoParaMontar(p);
  if (na) {
    const ini = na.ini || 0, fim = na.fim > ini ? na.fim : (narracaoDe(p).duracao || 0);
    sons.push({ volume: na.volume === undefined ? 100 : na.volume, trechos: [{ uri: na.uri, ini, fim, entra: 0, ocupa: Math.min(total, fim > ini ? fim - ini : total) }] });
  }
  return sons;
}
function estadoCursorProjeto(pos) {
  const total = Math.round(duracaoProjeto(P));
  return {
    nome: P.nome, pos: Math.max(0, Math.min(Math.round(pos), total)),
    cenas: P.clipes.map(c => ({ id: c.id, uri: c.uri || '', nome: c.nome || '', ini: c.ini, fim: c.fim, vel: vel(c), volume: c.volume === undefined ? 100 : c.volume, foto: !!ehFotoClipe(c), temAudio: c.temAudio !== false })),
    sons: sonsDoCursor(P),
    marcadores: marcadoresDe(P).map(m => ({ nome: m.nome, pos: m.pos }))
  };
}
/** Um corte tirou "tirado" ms do vídeo a partir de "de": o que vinha depois anda pra trás; o que estava dentro fica em "de". */
function puxarMarcadores(de, tirado) {
  for (const m of marcadoresDe(P)) {
    if (m.pos >= de + tirado) m.pos -= tirado;
    else if (m.pos > de) m.pos = de;
  }
}
let cursorProjetoFoco = 'b-cursor-projeto';
function abrirCursorProjeto(foco) {
  if (!A || !A.abrirCursorProjeto) { anunciar('O cursor do projeto só existe no app instalado.'); return; }
  if (!P || !P.clipes.length) { anunciar('O projeto ainda não tem cenas.'); return; }
  const pos = projetoTocandoAgora ? posProjeto : window.Visual && Visual.ligado() ? Visual.posicao() : 0;
  if (projetoTocandoAgora) pararProjetoInteiro();
  pararFaixa(); pararMusica();
  cursorProjetoFoco = foco || 'b-cursor-projeto';
  A.abrirCursorProjeto(JSON.stringify(estadoCursorProjeto(pos)));
}
$('b-cursor-projeto').onclick = () => abrirCursorProjeto('b-cursor-projeto');
$('b-mini-cursor').onclick = () => abrirCursorProjeto('b-mini-cursor');

/**
 * Uma ação no ponto p (ms do vídeo): dividir, comecar, terminar, marcar, tirarMarcador, abrirCena ou desfazer. Fala o que
 * fez e devolve { pos, fechar }. Usada pelo cursor nativo e pela linha do tempo desenhada (visual.js).
 */
function mexerNoCursor(acao, p) {
  p = Math.round(+p || 0);
  let posNova = p, fechar = false;
  const onde = cenaNoTempo(P, p), c = P.clipes[onde.i], n = onde.i + 1, falta = onde.dur - onde.dentro;
  if (acao === 'dividir') {
    if (onde.dentro < 100 || falta < 100) anunciar('Pare num ponto do meio da cena para dividir. Você está a ' + falarTempo(onde.dentro) + ' do começo da cena ' + n + '.');
    else {
      lembrar('dividir a cena ' + n);
      const b = dividirEm(c, onde.q);
      P.clipes.splice(onde.i + 1, 0, b);
      salvar();
      anunciar('Cena ' + n + ' dividida: ela ficou com ' + falarTempo(duracaoFinal(c)) + ' e a cena ' + (n + 1) + ' com ' + falarTempo(duracaoFinal(b)) + '.');
    }
  } else if (acao === 'comecar') {
    if (onde.dentro < 100) anunciar('Você está no começo da cena ' + n + '. Avance até onde ela deve começar.');
    else {
      lembrar('cortar o começo da cena ' + n);
      c.ini += onde.q; moverTextos(c, onde.q, duracaoClipe(c));
      puxarMarcadores(onde.inicio, onde.dentro);
      salvar(); posNova = onde.inicio;
      anunciar('Tirei ' + falarTempo(onde.dentro) + ' do começo da cena ' + n + '. Ela agora tem ' + falarTempo(duracaoFinal(c)) + '.');
    }
  } else if (acao === 'terminar') {
    if (falta < 100) anunciar('Você está no fim da cena ' + n + '. Volte até onde ela deve terminar.');
    else if (onde.dentro < 100) anunciar('Você está no começo: a cena ' + n + ' ficaria vazia. Para tirar a cena toda, abra ela no editor.');
    else {
      lembrar('cortar o fim da cena ' + n);
      c.fim = c.ini + onde.q; moverTextos(c, 0, onde.q);
      puxarMarcadores(p, falta);
      salvar();
      anunciar('Tirei ' + falarTempo(falta) + ' do fim da cena ' + n + '. Ela agora tem ' + falarTempo(duracaoFinal(c)) + '.');
    }
  } else if (acao === 'marcar') {
    const ms = marcadoresDe(P);
    if (ms.some(m => Math.abs(m.pos - p) < 300)) anunciar('Já tem um marcador aqui.');
    else {
      lembrar('colocar o marcador');
      const m = { id: novoId(), nome: 'Marcador ' + (ms.length + 1), pos: p };
      ms.push(m); ms.sort((a, b) => a.pos - b.pos); salvar();
      anunciar(m.nome + ' colocado aos ' + falarTempo(p) + ', na cena ' + n + '. Dá para dar um nome a ele na Linha do tempo.');
    }
  } else if (acao === 'tirarMarcador') {
    const ms = marcadoresDe(P);
    let perto = null;
    for (const m of ms) if (Math.abs(m.pos - p) <= 5000 && (!perto || Math.abs(m.pos - p) < Math.abs(perto.pos - p))) perto = m;
    if (!perto) anunciar('Nenhum marcador a menos de 5 segundos daqui.');
    else { lembrar(); P.marcadores = ms.filter(m => m !== perto); salvar(); anunciar(perto.nome + ' tirado.'); }
  } else if (acao === 'abrirCena') {
    fechar = true;
    const i = onde.i;
    setTimeout(() => { abrirClipe(i); anunciar('Cena ' + (i + 1) + ' aberta no editor.'); }, 400);
    anunciar('Abrindo a cena ' + n + ' no editor.');
  } else if (acao === 'desfazer') {
    desfazer();
  } else anunciar('Ação desconhecida: ' + acao + '.');
  return { pos: posNova, fechar };
}
window.cursorProjetoAcao = (acao, p) => {
  if (!A) return;
  if (!P || !P.clipes.length) { A.cursorProjetoAtualizar('', 'O projeto não está aberto no app. Feche o cursor e abra de novo pelo projeto.'); return; }
  capturaFala = [];
  let feito = { pos: Math.round(+p || 0), fechar: false };
  try { feito = mexerNoCursor(acao, p); } catch (e) { anunciar('Erro ao aplicar ' + acao + ': ' + e.message); }
  const fala = capturaFala.join(' ');
  capturaFala = null;
  if (telaAtual === 'projeto' && !feito.fechar) desenharProjeto();
  A.cursorProjetoAtualizar(JSON.stringify(feito.fechar ? { fechar: true } : estadoCursorProjeto(feito.pos)), fala);
};
window.cursorProjetoFechou = pos => {
  if (telaAtual !== 'projeto' || !P) return;
  desenharProjeto();
  if (window.Visual && Visual.ligado()) Visual.ir(+pos || 0);
  anunciar('De volta ao projeto. O cursor estava aos ' + falarTempo(+pos || 0) + '.');
  setTimeout(() => { const b = $(cursorProjetoFoco); if (b && !b.hidden) b.focus(); }, 350);
};

// ---- marcadores na Linha do tempo ----
function desenharMarcadores() {
  if (!P) return;
  const voltaFoco = guardarFoco();
  const l = $('lista-marcadores'); l.textContent = '';
  const ms = marcadoresDe(P);
  $('sem-marcadores').hidden = ms.length > 0;
  for (const m of ms) {
    const onde = cenaNoTempo(P, m.pos);
    const b = document.createElement('button');
    b.id = 'marcador-' + m.id; b.className = 'marcador-item';
    b.textContent = m.nome + ', aos ' + falarTempo(m.pos) + (onde ? ', na cena ' + (onde.i + 1) : '') + '. Toque para dar outro nome.';
    b.onclick = async () => {
      const n = await perguntar('Nome do marcador', m.nome);
      b.focus();
      if (n === null || !n.trim()) return;
      lembrar(); m.nome = n.trim().slice(0, 40); salvar(); desenharMarcadores();
      anunciar('Marcador agora se chama ' + m.nome + '.');
      setTimeout(() => $('marcador-' + m.id).focus(), 60);
    };
    const t = document.createElement('button');
    t.className = 'marcador-tirar'; t.id = 'marcador-tirar-' + m.id;
    t.textContent = 'Tirar ' + m.nome;
    t.onclick = () => { lembrar(); P.marcadores = ms.filter(x => x !== m); salvar(); desenharMarcadores(); anunciar(m.nome + ' tirado.'); setTimeout(() => $('h-marcadores').focus(), 60); };
    l.append(b, t);
  }
  voltaFoco();
}
{
  // a lista de marcadores acompanha o desenho do projeto
  const antes = desenharProjeto;
  desenharProjeto = function () { antes(); desenharMarcadores(); };
}
