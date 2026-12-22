'use strict';
// ---------- 5.0: ideias do Editor de áudio e vídeo (Coisas de Cego) que faltavam ----------
// Desfazer que diz o quê, dica de gesto uma vez só, "Onde estou?", ouvir só uma faixa, música que abaixa com
// tempo e nível à escolha, várias cenas de uma vez, pontos marcados e teste de 8 segundos no estúdio de áudio.
// Toda ação diz o que mudou, o que não mudou e como voltar.

/** 0,35 s é o jeito antigo (rápido); os outros valores são segundos inteiros. */
function nomeSuave(ms) { return ms === 350 ? '0,35 segundo' : falarTempo(ms); }

// ---------- desfazer: o nome do botão diz o que ele desfaz ----------
function atualizarDesfazer() {
  const b = $('b-desfazer'); if (!b) return;
  const h = P && historico[P.id], r = P && rotulosHistorico[P.id];
  if (!h || !h.length) { b.setAttribute('aria-label', 'Desfazer, não há nada para desfazer'); return; }
  const rot = r && r[r.length - 1];
  b.setAttribute('aria-label', 'Desfazer: ' + (rot || 'a última mudança') + '. Ainda dá para desfazer ' + h.length + (h.length === 1 ? ' mudança.' : ' mudanças.'));
}
for (const nome of ['lembrar', 'desfazer', 'descartarUltimoLembrete', 'desenharProjeto']) {
  const antes = window[nome];
  if (typeof antes !== 'function') continue;
  window[nome] = function () { const r = antes.apply(this, arguments); atualizarDesfazer(); return r; };
}

// ---------- dica de gesto: falada só na primeira vez ----------
{
  const antes = window.janelaAcoes;
  window.janelaAcoes = function (titulo, acoes, aoFechar) {
    antes.call(this, titulo, acoes, aoFechar);
    let ouviu = true;
    try { ouviu = localStorage.getItem('dicaAcoes') === '1'; } catch (e) { /* sem armazenamento: não repete a dica */ }
    if (ouviu) return;
    try { localStorage.setItem('dicaAcoes', '1'); } catch (e) { return; }
    anunciarDepois('Dica, dita só desta vez: são ' + acoes.length + ' ações. Passe o dedo para a direita para ouvir uma por uma e toque duas vezes na que quiser. Para sair sem fazer nada, toque em Cancelar, no fim da lista.', 2200);
  };
}

// ---------- onde estou ----------
const NOMES_ABAS = { linha: 'Linha do tempo', audio: 'Áudio', fotos: 'Fotos', video: 'Vídeo' };
function ondeEstou() {
  const f = [];
  const t = document.querySelector('.tela:not([hidden]) h1');
  if (telaAtual === 'clipe' && P && iClipe >= 0 && P.clipes[iClipe]) f.push('Projeto ' + P.nome + '. ' + descreverCena(iClipe));
  else if (telaAtual === 'projeto' && P) {
    const aba = String(abaAtual || 'linha');
    f.push('Projeto ' + P.nome + ', aba ' + (aba.startsWith('faixa-') ? 'Áudio, faixa ' + (+aba.slice(6) + 1) : NOMES_ABAS[aba] || aba));
    if (aba.startsWith('faixa-') && trechoAberto) { const fx = faixasDe(P)[+aba.slice(6)], tr = fx && trechoDe(fx, trechoAberto); if (tr) f.push('trecho aberto, aos ' + relogio(tr.entra || 0)); }
    f.push(P.clipes.length + (P.clipes.length === 1 ? ' cena, ' : ' cenas, ') + falarTempo(duracaoProjeto(P)) + ' no total');
  } else if (telaAtual === 'audio') f.push('Estúdio de áudio' + (audioFonte ? ', com ' + (audioFonte.nome || 'um áudio') + ', ' + falarTempo(audioFonte.duracao || 0) : ', ainda sem áudio escolhido'));
  else f.push(t ? t.textContent : 'Tela ' + telaAtual);
  const h = P && historico[P.id];
  if (P && h) f.push(h.length ? 'dá para desfazer ' + h.length + (h.length === 1 ? ' mudança' : ' mudanças') : 'não há nada para desfazer');
  anunciar(f.join('. ') + '.');
}
document.addEventListener('keydown', e => { if (e.altKey && !e.ctrlKey && !e.metaKey && (e.key === 'o' || e.key === 'O')) { e.preventDefault(); ondeEstou(); } });

// ---------- ouvir só uma faixa ----------
let soloFaixa = null;
{
  const antes = window.pararProjetoInteiro;
  window.pararProjetoInteiro = function (frase) {
    const era = soloFaixa; soloFaixa = null;
    $('b-fx-solo').textContent = 'Ouvir só esta faixa, o resto fica mudo';
    antes.call(this, era && frase === 'Parado.' ? 'Parado. Voltou ao normal, nada está mudo.' : frase);
  };
}
$('b-fx-solo').onclick = () => {
  const f = faixaAberta();
  if (!f || !P) return;
  if (!A || !A.tocarProjeto) { anunciar('Ouvir só uma faixa funciona no aplicativo instalado.'); return; }
  if (soloFaixa) { pararProjetoInteiro('Parado.'); return; }
  if (!P.clipes.length) { anunciar('O projeto ainda não tem cenas.'); return; }
  let musica = null, narracao = null, faixas = [];
  if (legadoSimples(P, f)) { if (f.origemLegado === 'musica') musica = musicaParaMontar(P); else narracao = narracaoParaMontar(P); }
  else faixas = faixasParaMontar(P, f.id);
  if (!musica && !narracao && !faixas.length) { anunciar('Esta faixa ainda está vazia, não há o que ouvir. Coloque um áudio nela primeiro.'); return; }
  const k = faixasDe(P).indexOf(f);
  pararMusica(); pararFaixa();
  projetoTocandoAgora = true; projetoPausado = false; posProjeto = 0; atualizarMini();
  soloFaixa = f.id; $('b-fx-solo').textContent = 'Parar de ouvir só esta faixa';
  limparErroTocar(); atualizarPalco();
  A.tocarProjeto(JSON.stringify({
    formato: P.formato || 'original', altura: 720,
    clipes: clipesParaMontar(P).map(c => Object.assign({}, c, { volume: 0 })), musica, narracao, faixas, fundo: null
  }));
  anunciar('Ouvindo só a faixa ' + (k + 1) + '. O som das cenas, a música e as outras faixas estão mudos. Toque no mesmo botão para parar. Nada foi mudado no projeto.');
};

// ---------- música que abaixa: tempo e nível ----------
$('fx-suave').onchange = () => {
  lembrar('tempo da música para abaixar'); P.abaixarSuave = +$('fx-suave').value; salvar();
  anunciar('A música leva ' + nomeSuave(P.abaixarSuave) + ' para abaixar e para voltar. Vale para o projeto todo. Ouça o projeto inteiro para conferir; Desfazer volta.');
};
$('fx-nivel').onchange = () => {
  lembrar('até onde a música abaixa'); P.abaixarNivel = +$('fx-nivel').value; salvar();
  anunciar('Enquanto uma faixa marcada com Abaixa fala, a música fica em ' + P.abaixarNivel + ' por cento do volume dela. Desfazer volta.');
};

// ---------- várias cenas de uma vez ----------
let multiSel = new Set();
function cenasMarcadas() { return P.clipes.filter(c => multiSel.has(c.id)); }
function resumoMulti() {
  const m = cenasMarcadas(), total = m.reduce((s, c) => s + duracaoFinal(c), 0);
  const fotos = m.filter(c => c.imagem).length, videos = m.length - fotos;
  $('mu-resumo').textContent = m.length
    ? m.length + (m.length === 1 ? ' cena marcada' : ' cenas marcadas') + ' de ' + P.clipes.length + ', ' + falarTempo(total) + ' no total (' + videos + (videos === 1 ? ' vídeo' : ' vídeos') + ' e ' + fotos + (fotos === 1 ? ' foto' : ' fotos') + ').'
    : 'Nenhuma cena marcada, de ' + P.clipes.length + '.';
}
function desenharMulti() {
  const l = $('mu-lista');
  l.textContent = '';
  const lg = document.createElement('legend'); lg.textContent = 'Cenas, na ordem do vídeo'; l.appendChild(lg);
  P.clipes.forEach((c, i) => {
    const lab = document.createElement('label'), cb = document.createElement('input');
    cb.type = 'checkbox'; cb.checked = multiSel.has(c.id);
    cb.onchange = () => { if (cb.checked) multiSel.add(c.id); else multiSel.delete(c.id); resumoMulti(); };
    lab.append(cb, ' ' + descreverCena(i));
    l.appendChild(lab);
  });
  resumoMulti();
}
function abrirMulti() {
  if (!P || !P.clipes.length) { anunciar('O projeto ainda não tem cenas.'); return; }
  multiSel = new Set(); desenharMulti();
  const d = $('multi');
  d.onclose = () => { desenharProjeto(); focarId('b-multi-cenas'); };
  if (!d.open) d.showModal();
  setTimeout(() => $('mu-titulo').focus(), 60);
}
$('b-multi-cenas').onclick = abrirMulti;
$('mu-fechar').onclick = () => $('multi').close();
function marcarMulti(filtro, frase) {
  multiSel = new Set(P.clipes.filter(filtro).map(c => c.id)); desenharMulti();
  anunciar(frase + ' ' + $('mu-resumo').textContent);
}
$('mu-todas').onclick = () => marcarMulti(() => true, 'Todas marcadas.');
$('mu-nenhuma').onclick = () => marcarMulti(() => false, 'Todas desmarcadas.');
$('mu-fotos').onclick = () => { marcarMulti(c => c.imagem, 'Só as fotos marcadas.'); };
$('mu-videos').onclick = () => { marcarMulti(c => !c.imagem, 'Só os vídeos marcados.'); };
function pedirMarcadas(botao) {
  const m = cenasMarcadas();
  if (!m.length) { anunciar('Nenhuma cena marcada. Marque pelo menos uma na lista, acima, e tente de novo. Nada foi mudado.'); return null; }
  return m;
}
const plural = (n, um, varios) => n + ' ' + (n === 1 ? um : varios);
$('mu-volume').onclick = async () => {
  const m = pedirMarcadas(); if (!m) return;
  const v = await perguntar('Volume de ' + plural(m.length, 'cena', 'cenas') + ', de 0 a 200 por cento. 100 é o volume original.', '100', 'numeric');
  $('mu-volume').focus();
  if (v === null) { anunciar('Cancelado. Nada foi mudado.'); return; }
  const n = Math.round(parseFloat(String(v).replace(',', '.')) / 5) * 5;
  if (!Number.isFinite(n) || n < 0 || n > 200) { anunciar('Não entendi. Use um número de 0 a 200. Nada foi mudado.'); return; }
  lembrar('volume de ' + plural(m.length, 'cena', 'cenas') + ' para ' + n + ' por cento');
  m.forEach(c => { c.volume = n; }); salvar(); desenharMulti();
  anunciar('Volume de ' + plural(m.length, 'cena', 'cenas') + ': agora ' + (n === 0 ? 'mudo' : n + ' por cento') + '. As outras ' + (P.clipes.length - m.length) + ' ficaram como estavam. Para voltar, use Desfazer, aqui na janela.');
};
$('mu-velocidade').onclick = () => {
  const m = pedirMarcadas(); if (!m) return;
  const vids = m.filter(c => !c.imagem), fotos = m.length - vids.length;
  if (!vids.length) { anunciar('As cenas marcadas são só fotos, e foto não tem velocidade. Nada foi mudado.'); return; }
  const opcoes = [...$('cl-velocidade').options].map(o => [o.text, () => {
    lembrar('velocidade de ' + plural(vids.length, 'cena', 'cenas') + ': ' + o.text.toLowerCase());
    vids.forEach(c => { c.efeitos = Object.assign({}, c.efeitos || {}, { velocidade: +o.value }); }); salvar(); desenharMulti();
    anunciar('Velocidade de ' + plural(vids.length, 'vídeo', 'vídeos') + ': ' + o.text.toLowerCase() + '.' + (fotos ? ' ' + plural(fotos, 'foto marcada ficou', 'fotos marcadas ficaram') + ' como estava' + (fotos === 1 ? '' : 'm') + '.' : '') + ' O vídeo todo agora tem ' + falarTempo(duracaoProjeto(P)) + '. Desfazer volta.');
    focarId('mu-velocidade');
  }]);
  janelaAcoes('Velocidade de ' + plural(vids.length, 'vídeo marcado', 'vídeos marcados'), opcoes, () => focarId('mu-velocidade'));
};
$('mu-tempo').onclick = () => {
  const m = pedirMarcadas(); if (!m) return;
  const fotos = m.filter(c => c.imagem);
  if (!fotos.length) { anunciar('As cenas marcadas são só vídeos, e vídeo tem a duração do próprio vídeo. Para cortar, abra a cena. Nada foi mudado.'); return; }
  const opcoes = [...$('cl-foto-dur').options].map(o => [o.text + ' na tela', () => {
    const alvo = +o.value;
    lembrar('tempo de ' + plural(fotos.length, 'foto', 'fotos') + ' para ' + o.text);
    fotos.forEach(c => { c.fim = c.ini + alvo; c.fonteDur = c.fim; moverTextos(c, 0, alvo); }); salvar(); desenharMulti();
    anunciar(plural(fotos.length, 'foto fica', 'fotos ficam') + ' ' + o.text + ' na tela. O vídeo todo agora tem ' + falarTempo(duracaoProjeto(P)) + '. Os vídeos marcados não mudaram. Desfazer volta.');
    focarId('mu-tempo');
  }]);
  janelaAcoes('Tempo na tela de ' + plural(fotos.length, 'foto marcada', 'fotos marcadas'), opcoes, () => focarId('mu-tempo'));
};
$('mu-duplicar').onclick = () => {
  const m = pedirMarcadas(); if (!m) return;
  lembrar('duplicar ' + plural(m.length, 'cena', 'cenas'));
  for (const c of m) {
    const i = P.clipes.indexOf(c), copia = JSON.parse(JSON.stringify(c)); copia.id = novoId();
    for (const t of copia.textos || []) if (t.id) t.id = novoId();
    P.clipes.splice(i + 1, 0, copia);
  }
  salvar(); desenharMulti();
  anunciar(plural(m.length, 'cena duplicada', 'cenas duplicadas') + ', cada cópia logo depois da original. O vídeo agora tem ' + P.clipes.length + ' cenas, ' + falarTempo(duracaoProjeto(P)) + '. Desfazer volta.');
};
$('mu-apagar').onclick = () => {
  const m = pedirMarcadas(); if (!m) return;
  lembrar('apagar ' + plural(m.length, 'cena', 'cenas'));
  const fora = new Set(m.map(c => c.id));
  P.clipes = P.clipes.filter(c => !fora.has(c.id)); multiSel = new Set(); salvar();
  const resta = P.clipes.length;
  anunciar(plural(m.length, 'cena apagada', 'cenas apagadas') + '. ' + (resta ? 'Sobraram ' + plural(resta, 'cena', 'cenas') + ', ' + falarTempo(duracaoProjeto(P)) + '.' : 'O projeto ficou sem cenas.') + ' Os arquivos originais continuam no celular. Para trazer de volta, use Desfazer, aqui na janela.');
  if (!resta) { $('multi').close(); return; }
  desenharMulti(); $('mu-desfazer').focus();
};
$('mu-desfazer').onclick = () => {
  if (!desfazer()) return;
  const vivos = new Set(P.clipes.map(c => c.id)); multiSel = new Set([...multiSel].filter(id => vivos.has(id)));
  desenharMulti();
};

// ---------- estúdio de áudio: pontos marcados ----------
let audioMarcas = [];
function nomeMarca(m, i) { return 'Ponto ' + (i + 1) + (m.nome ? ', ' + m.nome : '') + ', aos ' + falarFino(m.ms); }
function segundosTxt(ms) { return String(Math.round(ms / 100) / 10); }
function desenharMarcas() {
  const l = $('au-marcas'); l.textContent = '';
  audioMarcas.sort((a, b) => a.ms - b.ms);
  $('au-marcas-vazio').hidden = audioMarcas.length > 0;
  audioMarcas.forEach((m, i) => {
    const b = document.createElement('button'); b.id = 'au-marca-' + i; b.textContent = nomeMarca(m, i);
    b.setAttribute('aria-label', nomeMarca(m, i) + '. Toque para ver as ações.');
    b.onclick = () => acoesMarca(m);
    l.appendChild(b);
  });
}
function tocarDaqui(ms) {
  if (!A || !audioFonte) { anunciar('Ouvir só funciona no aplicativo instalado.'); return; }
  pararAudioEstudio();
  const e = A.tocarAudio(audioFonte.uri, ms, 1);
  if (e) { anunciar(e); return; }
  audioOuvindo = 'original'; $('b-au-ouvir-orig').textContent = 'Parar de ouvir';
  anunciar('Ouvindo a partir de ' + falarFino(ms) + '.');
}
function acoesMarca(m) {
  const volta = () => focarId('au-marca-' + audioMarcas.indexOf(m));
  const campo = (id, ms, frase, outro, ordem) => {
    const o = parseFloat($(outro).value) || 0;
    if (ordem === 'antes' && o > 0 && ms / 1000 >= o) { anunciar('Não mexi: o ponto (' + falarFino(ms) + ') fica depois de onde termina (' + falarFino(o * 1000) + '). Marque outro ponto ou mude o fim antes.'); volta(); return; }
    if (ordem === 'depois' && ms / 1000 <= o) { anunciar('Não mexi: o ponto (' + falarFino(ms) + ') fica antes de onde começa (' + falarFino(o * 1000) + '). Marque outro ponto ou mude o começo antes.'); volta(); return; }
    $(id).value = segundosTxt(ms);
    anunciar(frase + ' ' + falarFino(ms) + '. O áudio original não foi mexido: só vale quando você tocar em Tratar.');
    volta();
  };
  janelaAcoes(nomeMarca(m, audioMarcas.indexOf(m)), [
    ['Ouvir a partir daqui', () => { tocarDaqui(m.ms); volta(); }],
    ['Começar o corte aqui', () => campo('au-ini', m.ms, 'O corte agora começa em', 'au-fim', 'antes')],
    ['Terminar o corte aqui', () => campo('au-fim', m.ms, 'O corte agora termina em', 'au-ini', 'depois')],
    ['O ruído começa aqui', () => { $('au-ruido-perfil').checked = true; campo('au-perfil-ini', m.ms, 'O pedaço de ruído começa em', 'au-perfil-fim', 'antes'); }],
    ['O ruído termina aqui', () => { $('au-ruido-perfil').checked = true; campo('au-perfil-fim', m.ms, 'O pedaço de ruído termina em', 'au-perfil-ini', 'depois'); }],
    ['Dar um nome a este ponto', async () => {
      const v = await perguntar('Nome do ponto, em ' + falarFino(m.ms) + '.', m.nome || '', 'text');
      if (v !== null) { m.nome = v.trim(); desenharMarcas(); anunciar(m.nome ? 'Ponto chamado ' + m.nome + '.' : 'Nome tirado.'); }
      volta();
    }],
    ['Tirar este ponto', () => { audioMarcas.splice(audioMarcas.indexOf(m), 1); desenharMarcas(); anunciar('Ponto tirado. Sobraram ' + audioMarcas.length + '. O áudio não foi mexido.'); focarId(audioMarcas.length ? 'au-marca-0' : 'b-au-marcar'); }, true]
  ], volta);
}
$('b-au-marcar').onclick = async () => {
  if (!audioFonte) { anunciar('Escolha um áudio primeiro.'); return; }
  const dur = audioFonte.duracao || 0;
  let ms;
  if (A && audioOuvindo === 'original' && A.tocandoAudio()) {
    ms = Math.max(0, A.posicaoAudio() - 300);   // o toque chega um pouco depois do som: recua 0,3 s
  } else {
    ms = await perguntarTempo('Em que ponto do áudio? Se preferir, ouça o original e toque em Marcar na hora.', 0, dur || 3600000);
    $('b-au-marcar').focus();
    if (ms === null) { anunciar('Cancelado. Nenhum ponto foi marcado.'); return; }
  }
  if (audioMarcas.some(m => Math.abs(m.ms - ms) < 200)) { anunciar('Já existe um ponto aí, em ' + falarFino(ms) + '. Nada foi marcado.'); return; }
  const m = { ms, nome: '' }; audioMarcas.push(m); desenharMarcas();
  anunciar('Ponto ' + (audioMarcas.indexOf(m) + 1) + ' marcado em ' + falarFino(ms) + '. Ao todo, ' + audioMarcas.length + (audioMarcas.length === 1 ? ' ponto' : ' pontos') + '. O áudio continua tocando.');
};
{
  const antes = window.estudioUsarFonte;
  window.estudioUsarFonte = function (a) { audioMarcas = []; desenharMarcas(); previaPronta = null; esconderPrevia(); return antes.call(this, a); };
}

/** Confere o pedaço de ruído do perfil. Devolve a frase do problema, ou '' se está tudo certo (ou se a opção está desligada). */
function erroPerfilRuido(op) {
  if (!$('au-ruido-perfil').checked) return '';
  const dur = op.ruidoPerfilFim - op.ruidoPerfilIni;
  if (op.ruidoPerfilFim <= op.ruidoPerfilIni) return 'Marque onde o pedaço de ruído começa e onde termina. O fim tem que vir depois do começo. Nada foi tratado.';
  if (dur < 500) return 'O pedaço de ruído tem só ' + falarFino(dur) + '. Precisa de pelo menos meio segundo. Nada foi tratado.';
  if (dur > 10000) return 'O pedaço de ruído tem ' + falarFino(dur) + ', demais. Use no máximo 10 segundos. Nada foi tratado.';
  if (audioFonte && audioFonte.duracao && op.ruidoPerfilIni >= audioFonte.duracao) return 'O ruído começa depois do fim do áudio. Nada foi tratado.';
  return '';
}

// ---------- estúdio de áudio: teste de 8 segundos, antes e depois ----------
let previaPronta = null, previaId = '', previaIni = 0, previaRelogio = 0;
function esconderPrevia() {
  $('b-au-previa-antes').hidden = $('b-au-previa-depois').hidden = true;
}
function resetarBotoesPrevia() {
  clearTimeout(previaRelogio);
  $('b-au-previa-antes').textContent = 'Ouvir o teste, antes (sem os efeitos)';
  $('b-au-previa-depois').textContent = 'Ouvir o teste, depois (com os efeitos)';
}
{
  const antes = window.pararAudioEstudio;
  window.pararAudioEstudio = function () { resetarBotoesPrevia(); return antes.apply(this, arguments); };
}
$('b-au-previa').onclick = () => {
  if (!audioFonte) { anunciar('Escolha um áudio primeiro.'); return; }
  if (!A || !A.processarAudio) { anunciar('O teste só funciona no aplicativo instalado.'); return; }
  const op = opcoesEstudio();
  if (op.fim > 0 && op.fim <= op.ini) { anunciar('O começo tem que ser antes do fim. Ajuste "Começar em" ou "Terminar em". Nada foi tratado.'); $('au-fim').focus(); return; }
  const ep = erroPerfilRuido(op); if (ep) { anunciar(ep); $('au-perfil-fim').focus(); return; }
  op.previa = true;
  pararAudioEstudio(); esconderPrevia();
  previaId = 'es' + (++estudioPedido); previaIni = op.ini;
  esperandoEstudio[previaId] = true; estudioFalouFaixa = 4;   // no teste não fala 25, 50 e 75 por cento
  $('au-situacao').textContent = 'Fazendo o teste de 8 segundos…';
  anunciar('Fazendo um teste de 8 segundos a partir de ' + falarFino(op.ini) + '. É rápido, e nada é guardado.');
  $('au-situacao').focus();
  $('b-au-previa').disabled = true; $('b-au-tratar').disabled = true;
  A.processarAudio(previaId, audioFonte.uri, audioFonte.nome || '', JSON.stringify(op));
};
{
  const antes = window.audioProcessado;
  window.audioProcessado = function (id, json, erro) {
    if (id !== previaId || !esperandoEstudio[id]) return antes.apply(this, arguments);
    delete esperandoEstudio[id]; previaId = '';
    $('b-au-previa').disabled = false; $('b-au-tratar').disabled = false;
    if (erro || !json) { $('au-situacao').textContent = 'O teste não deu: ' + erro; anunciar('Não consegui fazer o teste: ' + erro); $('b-au-previa').focus(); return; }
    previaPronta = JSON.parse(json).caminho;
    $('b-au-previa-antes').hidden = $('b-au-previa-depois').hidden = false;
    $('au-situacao').textContent = 'Teste pronto. Ouça primeiro o antes, depois o depois.';
    anunciar('Teste pronto, com 8 segundos. Toque em "Ouvir o teste, antes" e depois em "Ouvir o teste, depois" para comparar. Se não gostar, mude os efeitos e teste de novo; nada foi guardado.');
    $('b-au-previa-antes').focus();
  };
}
function tocarPrevia(qual) {
  const btn = $(qual === 'antes' ? 'b-au-previa-antes' : 'b-au-previa-depois');
  if (audioOuvindo === 'previa-' + qual) { pararAudioEstudio(); anunciar('Parado.'); return; }
  if (!A || !audioFonte || !previaPronta) return;
  pararAudioEstudio();
  const e = qual === 'antes' ? A.tocarAudio(audioFonte.uri, previaIni, 1) : A.tocarAudio(previaPronta, 0, 1);
  if (e) { anunciar(e); return; }
  audioOuvindo = 'previa-' + qual; btn.textContent = 'Parar de ouvir';
  // o teste dura 8 segundos: depois disso para sozinho e fala o fim
  previaRelogio = setTimeout(() => { if (audioOuvindo === 'previa-' + qual) { pararAudioEstudio(); anunciar('Fim do ' + (qual === 'antes' ? 'antes' : 'depois') + '.'); btn.focus(); } }, 8200);
}
$('b-au-previa-antes').onclick = () => tocarPrevia('antes');
$('b-au-previa-depois').onclick = () => tocarPrevia('depois');

atualizarDesfazer();
