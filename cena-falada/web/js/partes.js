'use strict';
// ---------- partes: mexer num pedaço e nos vizinhos com fluidez ----------
// Ideia do Editor de áudio e vídeo (Coisas de Cego): cada pedaço é uma "parte" que se escolhe, se ouve sozinha,
// se ajusta pelo corte com um passo que a pessoa escolhe (de 100 milésimos a 1 minuto), se junta de volta e se
// duplica. Toda ação diz o que mudou, o que não mudou e como voltar. Vale para cenas (vídeo e foto) e para trechos de áudio.

const PASSOS_CORTE = [100, 1000, 10000, 30000, 60000];
let passoCorte = 1000;
function nomePassoCorte(ms) {
  if (ms < 1000) return ms + ' milésimos';
  if (ms === 60000) return '1 minuto';
  const s = ms / 1000; return s + (s === 1 ? ' segundo' : ' segundos');
}
/** Tempo com décimos quando o passo é fino ("0,3 segundo"). O falarTempo normal arredonda para segundos inteiros. */
function falarFino(ms) {
  const s = Math.max(0, ms) / 1000;
  if (s >= 59.95) return falarTempo(ms);
  const n = s.toFixed(1).replace('.0', '').replace('.', ',');
  return n + (s < 2 ? ' segundo' : ' segundos');
}
function ciclarPasso(botao, atualizar) {
  const i = PASSOS_CORTE.indexOf(passoCorte);
  passoCorte = PASSOS_CORTE[(i + 1) % PASSOS_CORTE.length];
  atualizar();
  anunciar('Passo de ' + nomePassoCorte(passoCorte) + '.');
}

// ---------- cenas ----------
function descreverCena(i) {
  const c = P.clipes[i], ini = inicioDaCena(P, i);
  return 'Cena ' + (i + 1) + ' de ' + P.clipes.length + ', ' + (c.imagem ? 'foto' : 'vídeo') + ', de ' + relogio(ini) + ' a ' + relogio(ini + duracaoFinal(c)) + ', ' + falarTempo(duracaoFinal(c));
}
/** Cenas que se encostam no mesmo arquivo: foram uma só antes de dividir. */
function encostam(a, b) {
  return !!(a && b && !a.imagem && !b.imagem && a.uri === b.uri && Math.abs(a.fim - b.ini) <= 50 && vel(a) === vel(b));
}
function atualizarPartes() {
  if (!P || iClipe < 0 || !C()) return;
  const c = C(), n = P.clipes.length, ant = P.clipes[iClipe - 1], prox = P.clipes[iClipe + 1];
  $('cl-partes').textContent = descreverCena(iClipe) + '. ' + (n === 1 ? 'É a única cena.' : '') +
    (ant ? ' Antes dela: cena ' + iClipe + ', ' + falarTempo(duracaoFinal(ant)) + '.' : '') + (prox ? ' Depois: cena ' + (iClipe + 2) + ', ' + falarTempo(duracaoFinal(prox)) + '.' : '');
  $('b-cena-ant').textContent = ant ? 'Ir para a cena anterior (cena ' + iClipe + ', ' + falarTempo(duracaoFinal(ant)) + ')' : 'Ir para a cena anterior (esta é a primeira)';
  $('b-cena-prox').textContent = prox ? 'Ir para a próxima cena (cena ' + (iClipe + 2) + ', ' + falarTempo(duracaoFinal(prox)) + ')' : 'Ir para a próxima cena (esta é a última)';
  $('b-juntar-ant').textContent = 'Juntar com a cena anterior' + (ant ? (encostam(ant, c) ? ' (volta a ser uma só)' : ' (não encostam)') : ' (não há)');
  $('b-juntar-prox').textContent = 'Juntar com a próxima cena' + (prox ? (encostam(c, prox) ? ' (volta a ser uma só)' : ' (não encostam)') : ' (não há)');
  const s = nomePassoCorte(passoCorte), viz = encostam(ant, c), vizP = encostam(c, prox);
  $('b-passo-corte').textContent = 'Passo do corte: ' + s + ' (trocar)';
  $('b-ini-menos').textContent = 'Começo da cena: ' + s + ' mais cedo' + (viz ? ' (o fim da cena anterior acompanha)' : ' (mostra mais do que vinha antes)');
  $('b-ini-mais').textContent = 'Começo da cena: ' + s + ' mais tarde' + (viz ? ' (o fim da cena anterior acompanha)' : ' (tira do começo)');
  $('b-fim-menos').textContent = 'Fim da cena: ' + s + ' mais cedo' + (vizP ? ' (o começo da próxima cena acompanha)' : ' (tira do fim)');
  $('b-fim-mais').textContent = 'Fim da cena: ' + s + ' mais tarde' + (vizP ? ' (o começo da próxima cena acompanha)' : ' (mostra mais do fim)');
  $('b-foto-menos').textContent = 'Menos tempo na tela (agora ' + falarTempo(duracaoClipe(c)) + ')';
  $('b-foto-mais').textContent = 'Mais tempo na tela (agora ' + falarTempo(duracaoClipe(c)) + ')';
}
$('b-passo-corte').onclick = () => ciclarPasso($('b-passo-corte'), atualizarPartes);

function irParaCena(d, foco) {
  const j = iClipe + d;
  if (j < 0 || j >= P.clipes.length) { anunciar(d < 0 ? 'Esta é a primeira cena, não há anterior.' : 'Esta é a última cena, não há próxima.'); return; }
  if (typeof navCenas !== 'undefined') { navCenas.atual(P.clipes[j].id); navFotos.atual(P.clipes[j].id); }
  abrirClipe(j, foco);
  anunciarDepois(descreverCena(j) + '.', 400);
}
$('b-cena-ant').onclick = () => irParaCena(-1, 'b-cena-ant');
$('b-cena-prox').onclick = () => irParaCena(1, 'b-cena-prox');

/** Junta a cena i com a vizinha (d = -1 anterior, +1 próxima), se vieram do mesmo arquivo e se encostam. Devolve a frase, ou null se não deu. */
function juntarCenas(i, d) {
  const j = i + d;
  if (j < 0 || j >= P.clipes.length) { anunciar(d < 0 ? 'Não há cena anterior para juntar.' : 'Não há próxima cena para juntar.'); return null; }
  const ia = Math.min(i, j), a = P.clipes[ia], b = P.clipes[ia + 1];
  if (a.imagem || b.imagem) { anunciar('Não dá para juntar: foto não se junta. Cada foto é uma cena só.'); return null; }
  if (a.uri !== b.uri) { anunciar('Não dá para juntar: as duas cenas vêm de gravações diferentes. Nada foi alterado.'); return null; }
  if (vel(a) !== vel(b)) { anunciar('Não dá para juntar: as duas cenas têm velocidades diferentes. Nada foi alterado.'); return null; }
  if (Math.abs(a.fim - b.ini) > 50) {
    const lacuna = b.ini - a.fim;
    anunciar('Não dá para juntar: entre as duas cenas ' + (lacuna > 0 ? 'foram tirados ' + falarFino(lacuna) + ' do vídeo' : 'há ' + falarFino(-lacuna) + ' repetidos') + '. Elas não se encostam. Nada foi alterado.');
    return null;
  }
  lembrar('juntar as cenas ' + (ia + 1) + ' e ' + (ia + 2));
  const durA = duracaoClipe(a);
  for (const t of a.textos) if (!t.dur) t.dur = Math.max(100, durA - t.ini);
  for (const t of b.textos) a.textos.push(Object.assign({}, t, { ini: t.ini + durA }));
  a.fim = b.fim;
  if (a.efeitos || b.efeitos) a.efeitos = Object.assign({}, a.efeitos || {}, { saida: (b.efeitos && b.efeitos.saida) || 0 });
  a.desc = '';
  P.clipes.splice(ia + 1, 1);
  salvar();
  return 'Juntei as cenas ' + (ia + 1) + ' e ' + (ia + 2) + ' numa só, a cena ' + (ia + 1) + ', com ' + falarTempo(duracaoClipe(a)) + '. Ela voltou a ser o que era antes de dividir. Para separar de novo, use Desfazer.';
}
function juntarNaTela(d, foco) {
  const i = iClipe, ia = Math.min(i, i + d);
  const frase = juntarCenas(i, d); if (!frase) return;
  iClipe = ia; recarregarTocador(0); desenharClipe();
  if (typeof navCenas !== 'undefined') { navCenas.atual(P.clipes[ia].id); navFotos.atual(P.clipes[ia].id); }
  $('t-clipe').textContent = 'Cena ' + (iClipe + 1) + ' de ' + P.clipes.length;
  setTimeout(() => $(foco).focus(), 40);
  anunciarDepois(frase, 400);
}
$('b-juntar-ant').onclick = () => juntarNaTela(-1, 'b-juntar-ant');
$('b-juntar-prox').onclick = () => juntarNaTela(1, 'b-juntar-prox');

$('b-duplicar-cena').onclick = () => {
  const i = iClipe; lembrar('duplicar a cena ' + (i + 1));
  const c = JSON.parse(JSON.stringify(C())); c.id = novoId();
  for (const t of c.textos || []) if (t.id) t.id = novoId();
  P.clipes.splice(i + 1, 0, c);
  iClipe = i + 1; salvar(); recarregarTocador(0); desenharClipe();
  if (typeof navCenas !== 'undefined') { navCenas.atual(c.id); navFotos.atual(c.id); }
  setTimeout(() => $('b-duplicar-cena').focus(), 40);
  anunciarDepois('Cena duplicada. Você está na cópia, a cena ' + (i + 2) + ' de ' + P.clipes.length + '. O original continua na cena ' + (i + 1) + '. Para desfazer, use Desfazer.', 400);
};

/** Mexe no começo ("ini") ou no fim ("fim") da cena, um passo para cedo (-1) ou para tarde (+1), com o vizinho acompanhando. */
function ajustarCorte(qual, sinal) {
  const c = C(), ant = P.clipes[iClipe - 1], prox = P.clipes[iClipe + 1], minimo = 200;
  const passo = passoCorte, dur = duracaoClipe(c);
  let alvo, limite, motivo = '';
  if (qual === 'ini') {
    alvo = c.ini + sinal * passo;
    if (sinal < 0) {
      limite = encostam(ant, c) ? ant.ini + minimo : 0;
      if (alvo < limite) { alvo = limite; motivo = encostam(ant, c) ? 'a cena anterior ficaria com menos de ' + falarFino(minimo) : 'chegou ao começo do vídeo original'; }
    } else {
      limite = c.fim - minimo;
      if (alvo > limite) { alvo = limite; motivo = 'a cena ficaria com menos de ' + falarFino(minimo); }
    }
    alvo = Math.round(alvo);
    if (alvo === c.ini) { anunciar('Não mexi: ' + motivo + '. O começo continua em ' + falarFino(c.ini) + ' do vídeo original.'); return; }
  } else {
    alvo = c.fim + sinal * passo;
    if (sinal > 0) {
      limite = encostam(c, prox) ? prox.fim - minimo : (c.fonteDur || c.fim);
      if (alvo > limite) { alvo = limite; motivo = encostam(c, prox) ? 'a próxima cena ficaria com menos de ' + falarFino(minimo) : 'chegou ao fim do vídeo original'; }
    } else {
      limite = c.ini + minimo;
      if (alvo < limite) { alvo = limite; motivo = 'a cena ficaria com menos de ' + falarFino(minimo); }
    }
    alvo = Math.round(alvo);
    if (alvo === c.fim) { anunciar('Não mexi: ' + motivo + '. O fim continua em ' + falarFino(c.fim) + ' do vídeo original.'); return; }
  }
  const delta = alvo - (qual === 'ini' ? c.ini : c.fim), nome = qual === 'ini' ? 'começo' : 'fim';
  lembrar('mexer no ' + nome + ' da cena ' + (iClipe + 1) + ' em ' + falarFino(Math.abs(delta)));
  const viz = qual === 'ini' ? (encostam(ant, c) ? ant : null) : (encostam(c, prox) ? prox : null);
  if (qual === 'ini') {
    c.ini = alvo; moverTextos(c, delta, duracaoClipe(c));
    if (viz) { viz.fim = alvo; moverTextos(viz, 0, duracaoClipe(viz)); }
  } else {
    c.fim = alvo; moverTextos(c, 0, duracaoClipe(c));
    if (viz) { viz.ini = alvo; moverTextos(viz, delta, duracaoClipe(viz)); }
  }
  salvar(); recarregarTocador(0); desenharClipe();
  const novaDur = duracaoClipe(c);
  let frase = (qual === 'ini' ? 'Começo ' : 'Fim ') + falarFino(Math.abs(delta)) + (delta < 0 ? ' mais cedo' : ' mais tarde') + (motivo ? ' (só deu isso, ' + motivo + ')' : '') +
    '. A cena ' + (iClipe + 1) + ' agora tem ' + falarFino(novaDur) + '.';
  if (viz) frase += ' A cena ' + (viz === ant ? iClipe : iClipe + 2) + ' acompanhou e ficou com ' + falarFino(duracaoClipe(viz)) + '.';
  else {
    const outro = qual === 'ini' ? ant : prox;
    if (outro && !outro.imagem && outro.uri === c.uri) {
      const sobra = qual === 'ini' ? outro.fim - c.ini : c.fim - outro.ini;
      if (sobra > 50) frase += ' Atenção: ' + falarFino(sobra) + ' dela repetem o que a cena ' + (qual === 'ini' ? iClipe : iClipe + 2) + ' já mostra.';
    }
  }
  anunciar(frase + ' Ouvindo ' + (qual === 'ini' ? 'o começo novo' : 'o fim novo') + '. Desfazer volta.');
  if (A && novaDur > 0) {
    const janela = Math.min(1500, novaDur);
    if (qual === 'ini') A.trecho(0, janela); else A.trecho(Math.max(0, novaDur - janela), novaDur);
  }
}
$('b-ini-menos').onclick = () => ajustarCorte('ini', -1);
$('b-ini-mais').onclick = () => ajustarCorte('ini', 1);
$('b-fim-menos').onclick = () => ajustarCorte('fim', -1);
$('b-fim-mais').onclick = () => ajustarCorte('fim', 1);

// ---------- foto: mais ou menos tempo na tela, pelos mesmos valores da lista ----------
function tempoFoto(sinal) {
  const c = C(), ops = [...$('cl-foto-dur').options].map(o => +o.value), atual = duracaoClipe(c);
  const alvo = sinal > 0 ? ops.find(v => v > atual + 1) : ops.slice().reverse().find(v => v < atual - 1);
  if (alvo === undefined) { anunciar('A foto já fica o ' + (sinal > 0 ? 'máximo, ' : 'mínimo, ') + falarTempo(atual) + '. Nada foi alterado.'); return; }
  lembrar('mudar o tempo da foto da cena ' + (iClipe + 1) + ' para ' + falarTempo(alvo));
  c.fim = c.ini + alvo; c.fonteDur = c.fim; moverTextos(c, 0, alvo); salvar(); desenharClipe();
  anunciar('A foto agora fica ' + falarTempo(alvo) + ' na tela, ' + (sinal > 0 ? falarTempo(alvo - atual) + ' a mais' : falarTempo(atual - alvo) + ' a menos') + '. O vídeo todo tem ' + falarTempo(duracaoProjeto(P)) + '. Desfazer volta.');
}
$('b-foto-menos').onclick = () => tempoFoto(-1);
$('b-foto-mais').onclick = () => tempoFoto(1);

// ---------- trechos de áudio ----------
let previaCurta = false;
{
  const antes = window.clipeAcabou;
  window.clipeAcabou = () => { if (previaCurta) { previaCurta = false; pararFaixa(); return; } if (antes) antes(); };
}
function ouvirPedacoTrecho(f, t, a, b) {
  const fo = fonteDe(P, t.fonte); if (!A || !fo || b - a < 50) return;
  pararFaixa();
  if (typeof pararMusica === 'function') pararMusica();
  if (typeof projetoTocandoAgora !== 'undefined' && projetoTocandoAgora && typeof pararProjetoInteiro === 'function') pararProjetoInteiro();
  A.abrirTocador(fo.uri, Math.round(a), Math.round(b), Math.min(1, (f.volume === undefined ? 100 : f.volume) / 100)); A.tocar();
  ouvindoTrecho = true; previaCurta = true;
  $('b-tr-ouvir').textContent = 'Parar de ouvir';
}
function atualizarPartesTrecho() {
  const { t } = trechoAbertoAgora(); if (!t) return;
  const s = nomePassoCorte(passoCorte);
  $('b-tr-passo').textContent = 'Passo do corte: ' + s + ' (trocar)';
  $('b-tr-ini-menos').textContent = 'Começo do trecho: ' + s + ' mais cedo (mostra mais do áudio)';
  $('b-tr-ini-mais').textContent = 'Começo do trecho: ' + s + ' mais tarde (tira do começo)';
  $('b-tr-fim-menos').textContent = 'Fim do trecho: ' + s + ' mais cedo (tira do fim)';
  $('b-tr-fim-mais').textContent = 'Fim do trecho: ' + s + ' mais tarde (mostra mais do áudio)';
}
{
  const desenhar = desenharFaixa;
  desenharFaixa = function () { desenhar.apply(this, arguments); atualizarPartesTrecho(); };
}
$('b-tr-passo').onclick = () => ciclarPasso($('b-tr-passo'), atualizarPartesTrecho);

function ajustarTrecho(qual, sinal, botao) {
  const { f, t } = trechoAbertoAgora(), fo = t && fonteDe(P, t.fonte); if (!t) return;
  const minimo = 200, max = (fo && fo.duracao) || 36e5, passo = passoCorte;
  let alvo, motivo = '';
  if (qual === 'ini') {
    alvo = (t.ini || 0) + sinal * passo;
    if (alvo < 0) { alvo = 0; motivo = 'chegou ao começo do áudio'; }
    if (alvo > t.fim - minimo) { alvo = t.fim - minimo; motivo = 'o trecho ficaria com menos de ' + falarFino(minimo); }
    alvo = Math.round(alvo);
    if (alvo === (t.ini || 0)) { anunciar('Não mexi: ' + motivo + '. O trecho continua começando em ' + falarFino(t.ini || 0) + ' do áudio.'); return; }
  } else {
    alvo = (t.fim || max) + sinal * passo;
    if (alvo > max) { alvo = max; motivo = 'chegou ao fim do áudio'; }
    if (alvo < (t.ini || 0) + minimo) { alvo = (t.ini || 0) + minimo; motivo = 'o trecho ficaria com menos de ' + falarFino(minimo); }
    alvo = Math.round(alvo);
    if (alvo === (t.fim || max)) { anunciar('Não mexi: ' + motivo + '. O trecho continua terminando em ' + falarFino(t.fim || max) + ' do áudio.'); return; }
  }
  const delta = alvo - (qual === 'ini' ? (t.ini || 0) : (t.fim || max));
  lembrar('mexer no ' + (qual === 'ini' ? 'começo' : 'fim') + ' do trecho em ' + falarFino(Math.abs(delta)));
  if (qual === 'ini') t.ini = alvo; else t.fim = alvo;
  salvar(); desenharAbas(); desenharFaixa();
  setTimeout(() => $(botao).focus(), 40);
  const total = duracaoProjeto(P), v = vaosFaixa(f, total).find(x => x.t === t);
  let frase = (qual === 'ini' ? 'Começo ' : 'Fim ') + falarFino(Math.abs(delta)) + (delta < 0 ? ' mais cedo' : ' mais tarde') + (motivo ? ' (só deu isso, ' + motivo + ')' : '') +
    '. O trecho vai de ' + falarFino(t.ini) + ' a ' + falarFino(t.fim) + ' do áudio e dura ' + falarFino(lenTrecho(t)) + '. Entra no vídeo ' + (t.entra ? 'aos ' + falarTempo(t.entra) : 'no começo') + ', sem mudar.';
  if (v && v.corte) frase += ' Ele é cortado aos ' + falarTempo(v.ocupa) + (v.corte === 'proximo' ? ', porque o próximo trecho entra.' : ', porque o vídeo acaba.');
  anunciarDepois(frase + ' Ouvindo o ' + (qual === 'ini' ? 'começo novo' : 'fim novo') + '. Desfazer volta.', 300);
  const janela = 1500;
  if (qual === 'ini') ouvirPedacoTrecho(f, t, t.ini, Math.min(t.fim, t.ini + janela));
  else ouvirPedacoTrecho(f, t, Math.max(t.ini, t.fim - janela), t.fim);
}
$('b-tr-ini-menos').onclick = () => ajustarTrecho('ini', -1, 'b-tr-ini-menos');
$('b-tr-ini-mais').onclick = () => ajustarTrecho('ini', 1, 'b-tr-ini-mais');
$('b-tr-fim-menos').onclick = () => ajustarTrecho('fim', -1, 'b-tr-fim-menos');
$('b-tr-fim-mais').onclick = () => ajustarTrecho('fim', 1, 'b-tr-fim-mais');

$('b-tr-dividir').onclick = async () => {
  const { f, t } = trechoAbertoAgora(); if (!t) return;
  const ini = t.ini || 0, fim = t.fim || 0;
  if (fim - ini < 400) { anunciar('O trecho é curto demais para dividir. Nada foi alterado.'); return; }
  const ms = await perguntarTempo('Dividir o trecho em que ponto do áudio? O trecho vai de ' + falarTempo(ini) + ' a ' + falarTempo(fim) + '.', Math.round((ini + fim) / 2), fim);
  $('b-tr-dividir').focus();
  if (ms === null) { anunciar('Divisão cancelada. Nada foi alterado.'); return; }
  if (ms < ini + 100 || ms > fim - 100) { anunciar('Esse ponto fica fora do trecho, ou colado no começo ou no fim. Escolha entre ' + falarTempo(ini + 100) + ' e ' + falarTempo(fim - 100) + '. Nada foi alterado.'); return; }
  lembrar('dividir o trecho em ' + falarTempo(ms));
  const b = { id: novoId(), fonte: t.fonte, ini: ms, fim, entra: Math.round((t.entra || 0) + (ms - ini)), repetir: t.repetir };
  t.fim = ms; t.repetir = false;
  f.trechos.push(b); trechoAberto = b.id;
  mudouFaixa('Dividi o trecho em dois: o primeiro com ' + falarTempo(lenTrecho(t)) + ' e o segundo com ' + falarTempo(lenTrecho(b)) + ', que entra aos ' + falarTempo(b.entra) + '. O segundo está aberto. Para separar de novo, use Desfazer.', 'h-trecho');
};
$('b-tr-duplicar').onclick = () => {
  const { f, t } = trechoAbertoAgora(); if (!t) return;
  lembrar('duplicar o trecho');
  const total = duracaoProjeto(P), entra = Math.min(total, Math.round((t.entra || 0) + lenTrecho(t)));
  const b = Object.assign({}, t, { id: novoId(), entra, repetir: false });
  f.trechos.push(b); trechoAberto = b.id;
  const v = vaosFaixa(f, total).find(x => x.t === b);
  mudouFaixa('Trecho duplicado. A cópia entra aos ' + falarTempo(entra) + ', logo depois do original, e está aberta.' + (v && v.ocupa <= 20 ? ' Atenção: ela não toca, o vídeo acaba antes.' : '') + ' Para desfazer, use Desfazer.', 'h-trecho');
};
