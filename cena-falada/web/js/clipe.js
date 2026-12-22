'use strict';
// ---------- clipe ----------
let marcaA = null, marcaB = null;
function C() { return P.clipes[iClipe]; }
function abrirClipe(i, foco) {
  iClipe = i; marcaA = marcaB = null;
  const c = C();
  ultimaPrevia = null;
  desenharClipe();
  if (A && c.imagem) A.fecharTocador();
  else if (A) { A.abrirTocador(c.uri, c.ini, c.fim, Math.min(1, c.volume / 100)); A.velocidadeTocador(vel(c)); }
  $('cl-descricao').hidden = !c.desc; $('cl-descricao').textContent = c.desc || '';
  mostrar('clipe', foco);
}
function desenharClipe() {
  const c = C();
  $('t-clipe').textContent = 'Cena ' + (iClipe + 1) + ' de ' + P.clipes.length;
  $('cl-resumo').textContent = falarTempo(duracaoClipe(c)) + (vel(c) !== 1 ? ' de gravação, ' + falarTempo(duracaoFinal(c)) + ' no vídeo pela velocidade' : '') + (c.fonteDur && duracaoClipe(c) < c.fonteDur - 200 ? ', cortado de uma gravação de ' + falarTempo(c.fonteDur) : '') + '.';
  $('cl-volume').value = String(c.volume);
  const ef = c.efeitos || {};
  $('cl-filtro').value = ef.filtro || 'nenhum';
  $('cl-brilho').value = String(ef.brilho || 0);
  $('cl-contraste').value = String(ef.contraste || 0);
  $('cl-zoom').value = String(ef.zoom || 100);
  $('cl-mascara').value = ef.mascara || 'nenhuma';
  $('cl-acessorio').value = ef.acessorio || 'nenhum';
  $('cl-velocidade').value = String(ef.velocidade || 1);
  $('cl-entrada').value = String(ef.entrada || 0);
  $('cl-saida').value = String(ef.saida || 0);
  $('cl-usa-fundo').value = c.fundo === false ? 'nao' : 'sim';
  $('cl-abaixar').value = c.abaixarMusica ? 'sim' : 'nao';
  const mus = musicaDe(P);
  $('cl-abaixar').disabled = !mus;
  const temBatidas = !!(mus && mus.batidas && mus.batidas.length);
  $('cl-pulso').value = ef.pulsoLigado ? 'sim' : 'nao';
  $('cl-pulso').hidden = $('rot-pulso').hidden = !temBatidas;
  const tr = c.transicao || { tipo: 'nenhuma', dur: 500 };
  $('cl-transicao').value = tr.tipo; $('cl-trans-dur').value = String(tr.dur || 500);
  for (const id of ['t-transicao', 'rot-transicao', 'cl-transicao']) $(id).hidden = iClipe === 0;
  $('b-emenda-ant').hidden = iClipe <= 0; $('b-emenda-prox').hidden = iClipe >= P.clipes.length - 1;
  $('cl-trans-dur').hidden = $('rot-trans-dur').hidden = iClipe === 0 || tr.tipo === 'nenhuma';
  $('cl-usa-fundo').hidden = $('rot-usa-fundo').hidden = !P.fundo;
  const r = resumoEfeitos(c);
  $('cl-efeitos').textContent = r ? 'Nesta cena: ' + r + '.' : 'Sem efeitos.';
  $('b-ouvir-trecho').hidden = $('b-tirar-trecho').hidden = !(marcaA !== null && marcaB !== null);
  // 4.1: nada de disabled (o TalkBack perde o foco); no limite, a fala diz que já chegou
  $('b-mover-antes').disabled = $('b-mover-depois').disabled = false;
  const l = $('lista-textos'); l.textContent = '';
  c.textos.sort((a, b) => a.ini - b.ini).forEach((t, k) => {
    const b = document.createElement('button');
    const ate = t.dur ? ' a ' + relogio(t.ini + t.dur) : ' até o fim';
    const anim = t.animacao && NOMES_ANIMACAO[t.animacao] ? ', ' + NOMES_ANIMACAO[t.animacao] : '';
    const cor = t.cor && t.cor !== 'branco' ? ', ' + t.cor : '';
    b.textContent = 'Texto "' + t.texto + '", de ' + relogio(t.ini) + ate + ', ' + ({ base: 'embaixo', centro: 'no meio', topo: 'em cima' })[t.posicao] + anim + cor + '. Editar.';
    b.onclick = () => abrirTexto(k);
    l.appendChild(b);
  });
  $('tela-clipe').classList.toggle('e-foto', !!c.imagem);
  if (c.imagem) { $('cl-foto-dur').value = String(duracaoClipe(c)); $('cl-movimento').value = c.movimento || 'aproximar'; previaFotoClipe(); }
  else { enviarPrevia(); desenharLinha(); }
  if (typeof atualizarPartes === 'function') atualizarPartes();
}
function pos() { if (P && iClipe >= 0 && C() && C().imagem) return 0; return A ? Math.min(Math.max(0, A.posicao()), duracaoClipe(C())) : 0; }
function andar(ms) {
  const alvo = Math.min(Math.max(0, pos() + ms), duracaoClipe(C()));
  if (A) A.irPara(alvo);
  anunciar(falarTempo(alvo));
}
function recarregarTocador(posicaoNova) {
  const c = C();
  if (c.imagem) return;
  if (A) { A.abrirTocador(c.uri, c.ini, c.fim, Math.min(1, c.volume / 100)); A.velocidadeTocador(vel(c)); if (posicaoNova) A.irPara(posicaoNova); }
}
// textos acompanham os cortes
function moverTextos(c, desloc, limite) {
  c.textos = c.textos.map(t => Object.assign({}, t, { ini: t.ini - desloc }))
    .filter(t => t.ini + (t.dur || 1) > 0 && t.ini < limite)
    .map(t => {
      if (t.ini < 0) { if (t.dur) t.dur += t.ini; t.ini = 0; }
      return t;
    });
}
function comecarAqui(p = pos()) {
  const c = C();
  if (p < 100) { anunciar('Você está no começo da cena. Avance até o ponto onde ela deve começar.'); return; }
  lembrar('começar a cena ' + (iClipe + 1) + ' em ' + falarTempo(p));
  c.ini += p; moverTextos(c, p, duracaoClipe(c));
  salvar(); recarregarTocador(0); desenharClipe();
  anunciar('Cortado. Tirei ' + falarTempo(p) + ' do começo. A cena agora tem ' + falarTempo(duracaoClipe(c)) + '. Nada foi apagado do arquivo original, e Desfazer volta.');
}
function terminarAqui(p = pos()) {
  const c = C();
  if (duracaoClipe(c) - p < 100) { anunciar('Você está no fim da cena. Volte até o ponto onde ela deve terminar.'); return; }
  if (p < 100) { anunciar('Você está no começo: a cena ficaria vazia. Para tirar a cena toda, use Apagar esta cena.'); return; }
  lembrar('terminar a cena ' + (iClipe + 1) + ' em ' + falarTempo(p));
  const tirado = duracaoClipe(c) - p;
  c.fim = c.ini + p; moverTextos(c, 0, p);
  salvar(); recarregarTocador(Math.max(0, p - 3000)); desenharClipe();
  anunciar('Cortado. Tirei ' + falarTempo(tirado) + ' do fim. A cena agora tem ' + falarTempo(duracaoClipe(c)) + '. Nada foi apagado do arquivo original, e Desfazer volta.');
}
function dividirEm(c, p) {
  const b = Object.assign({}, c, { id: novoId(), ini: c.ini + p, textos: c.textos.map(t => Object.assign({}, t)), desc: '' });
  moverTextos(b, p, duracaoClipe(b));
  c.fim = c.ini + p; moverTextos(c, 0, p); c.desc = '';
  // a entrada fica no primeiro pedaço e a saída no segundo
  if (c.efeitos && (c.efeitos.entrada || c.efeitos.saida)) {
    b.efeitos = Object.assign({}, c.efeitos, { entrada: 0 });
    c.efeitos = Object.assign({}, c.efeitos, { saida: 0 });
  }
  return b;
}
function dividir(p = pos()) {
  const c = C();
  if (p < 100 || duracaoClipe(c) - p < 100) { anunciar('Pare num ponto do meio da cena para dividir.'); return; }
  lembrar('dividir a cena ' + (iClipe + 1) + ' em ' + falarTempo(p));
  const b = dividirEm(c, p);
  P.clipes.splice(iClipe + 1, 0, b);
  salvar(); recarregarTocador(0); desenharClipe();
  anunciar('Dividido. Esta cena ficou com ' + falarTempo(duracaoClipe(c)) + ', e a cena ' + (iClipe + 2) + ' com ' + falarTempo(duracaoClipe(b)) + '.');
}
function tirarTrecho() {
  if (marcaA === null || marcaB === null) return;
  let a = Math.min(marcaA, marcaB), b = Math.max(marcaA, marcaB);
  const c = C(), d = duracaoClipe(c);
  if (b - a < 100) { anunciar('O trecho marcado é curto demais.'); return; }
  lembrar('tirar o trecho marcado da cena ' + (iClipe + 1));
  const tirado = b - a;
  if (a < 100 && d - b < 100) { anunciar('O trecho é a cena inteira. Use Apagar esta cena.'); descartarUltimoLembrete(); return; }
  if (a < 100) { c.ini += b; moverTextos(c, b, duracaoClipe(c)); }
  else if (d - b < 100) { c.fim = c.ini + a; moverTextos(c, 0, a); }
  else {
    const resto = dividirEm(c, b);           // c = [0, b], resto = [b, fim]
    c.fim = c.ini + a; moverTextos(c, 0, a); // c = [0, a]
    P.clipes.splice(iClipe + 1, 0, resto);
  }
  marcaA = marcaB = null;
  salvar(); recarregarTocador(Math.max(0, Math.min(a, duracaoClipe(c)) - 3000)); desenharClipe();
  anunciar('Tirei ' + falarTempo(tirado) + '.' + (P.clipes[iClipe + 1] && a >= 100 && d - b >= 100 ? ' O que vinha depois do trecho virou a cena ' + (iClipe + 2) + ', logo em seguida.' : ''));
}

// ---------- descrever ----------
let pedidoDescricao = 0;
const esperando = {};
function descrever(tipo) {
  const id = 'd' + (++pedidoDescricao);
  const modo = CFG.descricao === 'ia' && CFG.chave ? 'ia' : 'rapido';
  if (CFG.descricao === 'ia' && !CFG.chave) anunciar('Sem chave do Gemini: usando a descrição rápida.');
  else anunciar(modo === 'ia' ? 'Descrevendo com IA…' : 'Olhando…');
  if (!A) return;
  if (tipo === 'momento') {
    const c = C(), p = pos();
    esperando[id] = { tipo, clipe: c.id, quando: p, modo };
    A.descreverMomento(id, c.uri, c.ini + p, modo, CFG.chave, CFG.modelo);
  } else if (tipo === 'clipe' && C().imagem) {
    const c = C();
    esperando[id] = { tipo, clipe: c.id, modo };
    A.descreverFoto(id, c.uri, '', modo, CFG.chave, CFG.modelo);
  } else if (tipo === 'clipe') {
    const c = C();
    esperando[id] = { tipo, clipe: c.id, modo };
    A.descreverClipe(id, c.uri, c.ini, c.fim, modo, CFG.chave, CFG.modelo);
  } else {
    esperando[id] = { tipo, modo };
    A.descreverCamera(id, modo, CFG.chave, CFG.modelo);
  }
}
window.descricaoProgresso = (id, texto) => { if (esperando[id]) anunciar(texto); };
window.descricao = (id, texto, erro) => {
  const e = esperando[id]; delete esperando[id];
  if (!e) return;
  if (erro) {
    // sem internet: tenta de novo sem IA
    if (e.modo === 'ia' && /internet/i.test(erro)) { anunciar(erro + ' Usando a descrição rápida.'); return redescrever(e); }
    anunciar(erro); return;
  }
  if (e.tipo === 'camera') { anunciar(texto); $('gr-situacao').textContent = texto; return; }
  if (e.tipo === 'foto') { fotoDescrita(e, texto); return; }
  if (e.tipo === 'slide') { const f = S && S.fotos.find(x => x.id === e.foto); if (f) { f.desc = texto.replace(/\s+/g, ' ').trim(); if (telaAtual === 'slides') desenharSlides(); } anunciar(texto); return; }
  if (e.tipo === 'mtItem') {
    const it = M.itens.find(x => x.id === e.item);
    if (it) { it.desc = texto.replace(/\s+/g, ' ').trim(); if (telaAtual === 'montagem') { const b = $('mt-item-' + it.id); if (b) b.textContent = nomeItem(it, M.itens.indexOf(it)); } }
    anunciar(texto); return;
  }
  if (e.tipo === 'fundo') {
    const p = projetos.find(x => x.id === e.projeto);
    if (!p || !p.fundo || p.fundo.arquivo !== e.arquivo) return;
    { p.fundo.desc = texto; salvar(); if (P === p) { desenharProjeto(); $('fu-atual').textContent = textoFundo(p.fundo); } }
    anunciar('Fundo: ' + texto); return;
  }
  const c = P && P.clipes.find(x => x.id === e.clipe);
  if (e.tipo === 'clipe' && c) { c.desc = texto; salvar(); }
  if (telaAtual === 'clipe' && c === C()) {
    const caixa = $('cl-descricao');
    caixa.textContent = (e.tipo === 'momento' ? 'Em ' + relogio(e.quando) + ': ' : '') + texto;
    caixa.hidden = false;
  }
  anunciar(texto);
};
function redescrever(e) {
  const salvo = CFG.descricao; CFG.descricao = 'rapido';
  if (e.tipo === 'fundo') descreverFundo(); else descrever(e.tipo);
  CFG.descricao = salvo;
}

// ---------- textos ----------
let iTexto = -1, textoEm = 0;
function abrirTexto(k) {
  const c = C(); iTexto = k;
  if (k < 0) {
    textoEm = pos();
    $('tx-texto').value = ''; $('tx-dur').value = '3000'; $('tx-pos').value = 'base'; $('tx-tam').value = 'medio';
    const u = CFG.ultimoTexto || {};
    $('tx-animacao').value = u.animacao || 'nenhuma'; $('tx-estilo').value = u.estilo || 'caixa'; $('tx-cor').value = u.cor || 'branco'; $('tx-letra').value = u.letra || 'forte';
    $('tx-quando').textContent = 'Começa em ' + falarTempo(textoEm) + ' da cena.';
  } else {
    const t = c.textos[k]; textoEm = t.ini;
    $('tx-texto').value = t.texto; $('tx-dur').value = String(t.dur); $('tx-pos').value = t.posicao; $('tx-tam').value = t.tamanho;
    $('tx-animacao').value = t.animacao || 'nenhuma'; $('tx-estilo').value = t.estilo || 'caixa'; $('tx-cor').value = t.cor || 'branco'; $('tx-letra').value = t.letra || 'forte';
    // durações que não estão na lista (as da montagem) entram como opção
    if ($('tx-dur').value !== String(t.dur)) { const o = document.createElement('option'); o.value = t.dur; o.textContent = falarTempo(t.dur); $('tx-dur').appendChild(o); $('tx-dur').value = String(t.dur); }
    $('tx-quando').textContent = 'Começa em ' + falarTempo(t.ini) + ' da cena.';
  }
  $('b-apagar-texto').hidden = k < 0;
  if (A) A.pausar();
  mostrar('texto', 'tx-texto');
}
function guardarTexto() {
  const texto = $('tx-texto').value.trim();
  if (!texto) { anunciar('Escreva o texto primeiro.'); $('tx-texto').focus(); return; }
  const c = C(); lembrar();
  const t = { texto: texto.slice(0, 200), ini: textoEm, dur: +$('tx-dur').value, posicao: $('tx-pos').value, tamanho: $('tx-tam').value,
    animacao: $('tx-animacao').value, estilo: $('tx-estilo').value, cor: $('tx-cor').value, letra: $('tx-letra').value };
  CFG.ultimoTexto = { animacao: t.animacao, estilo: t.estilo, cor: t.cor, letra: t.letra };
  if (iTexto < 0) c.textos.push(t); else c.textos[iTexto] = t;
  salvar(); desenharClipe(); mostrar('clipe', 'b-novo-texto');
  anunciar('Texto guardado.');
}
