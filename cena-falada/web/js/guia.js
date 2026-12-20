// 4.2: guia para quem cria um projeto só com o TalkBack: projeto novo sem pergunta, "O que falta?", Exportar na barra,
// "Continuar de onde parei", "Fazer um vídeo" e dicas faladas na primeira vez em cada aba. Usa só dados do projeto.

/** Projeto novo com nome automático (a pergunta do nome virou a ação Renomear) que abre na aba Mídia, no primeiro botão. */
function criarProjetoRapido() {
  const p = novoProjeto();
  abasGuardadas[p.id] = 'midia';
  abrirProjeto(p, 'b-pr-importar');
  anunciar('Projeto ' + p.nome + ' criado, vazio. Você está na aba Mídia: traga fotos e vídeos, grave, ou use Fazer um vídeo. Para trocar o nome, use Ações do projeto, na barra de baixo.');
  return p;
}

// ---------- "O que falta?" ----------
const temTexto = p => p.clipes.some(c => (c.textos || []).length);
const fotosDe = p => p.clipes.filter(c => c.imagem).length;
/** Situação do projeto em uma frase e os próximos passos, do mais útil ao menos. [[rótulo, função]] */
function oQueFalta(p) {
  const n = p.clipes.length, dur = duracaoProjeto(p), fx = faixasDe(p), trs = fx.reduce((s, f) => s + f.trechos.length, 0);
  const passos = [], ir = (foco) => () => abrirProjeto(p, foco);
  const irFaixas = ir(fx.length >= (typeof MAX_FAIXAS === 'number' ? MAX_FAIXAS : 6) ? 'b-faixa-0' : 'b-musica');
  let faltaAlgo = false;
  const aviso = [];
  for (const f of fx) for (const v of vaosFaixa(f, dur)) if (v.ocupa <= 20 && dur > 0) aviso.push('o trecho ' + (v.i + 1) + ' da ' + nomeFaixa(f, fx.indexOf(f)) + ' não toca');
  let fala;
  if (!n) {
    fala = 'O projeto está vazio.';
    passos.push(['Trazer fotos e vídeos da galeria', () => { abrirProjeto(p, 'b-pr-importar'); $('b-pr-importar').click(); }]);
    passos.push(['Gravar uma cena', ir('b-pr-gravar')]);
    passos.push(['Montagem rápida: fotos e vídeos no ritmo da música', ir('b-pr-montagem')]);
  } else {
    fala = (n === 1 ? '1 cena' : n + ' cenas') + ', ' + falarTempo(dur) + ', ' + (trs ? (fx.length === 1 ? '1 faixa de áudio' : fx.length + ' faixas de áudio') : 'sem áudio nenhum') + (temTexto(p) ? '' : ', sem texto na tela') + '.';
    if (!trs) { faltaAlgo = true; passos.push(['Pôr uma música (vira uma faixa)', irFaixas]); }
    if (!temTexto(p)) { faltaAlgo = true; passos.push(['Pôr um texto numa cena', ir('b-ir-cenas')]); }
    if (n === 1) { faltaAlgo = true; passos.push(['Trazer mais cenas', ir('b-pr-importar')]); }
    if (aviso.length) { fala += ' Atenção: ' + aviso.join('; ') + '.'; faltaAlgo = true; passos.push(['Ver as faixas', irFaixas]); }
    passos.push(['Ouvir o projeto inteiro', () => { abrirProjeto(p, 'b-mini-tocar'); setTimeout(() => $('b-mini-tocar').click(), 200); }]);
    if (!faltaAlgo) fala += ' Está completo. O próximo passo é ouvir e exportar.';
  }
  passos.push(['Exportar o vídeo', () => abrirExportarDoProjeto(p)]);
  return { fala, passos };
}
function abrirExportarDoProjeto(p) {
  if (!p.clipes.length) { anunciar('O projeto está vazio: ponha pelo menos uma cena antes de exportar.'); return; }
  P = p; abrirExportar();
}
$('b-pr-faltando').onclick = () => {
  const r = oQueFalta(P);
  janelaAcoes('O que falta? ' + r.fala, r.passos, () => { const e = $('b-pr-faltando'); if (e) e.focus(); });
};
$('b-pr-exportar').onclick = () => abrirExportarDoProjeto(P);

// ---------- Continuar de onde parei ----------
function projetoParaContinuar() { return projetos.find(x => x.id === CFG.ultimoProjeto && !x.exemplo) || null; }
function atualizarPortaContinuar() {
  const b = $('b-porta-continuar'), p = projetoParaContinuar();
  b.hidden = !p;
  if (p) b.innerHTML = '';
  if (p) { b.textContent = 'Continuar: ' + p.nome; const d = document.createElement('span'); d.className = 'porta-desc'; d.textContent = (p.clipes.length === 1 ? '1 cena' : p.clipes.length + ' cenas') + ', ' + falarTempo(duracaoProjeto(p)) + '. Abre na aba onde você parou.'; b.appendChild(d); }
}
$('b-porta-continuar').onclick = () => { const p = projetoParaContinuar(); if (p) abrirProjeto(p, focoParaContinuar(p)); };

// ---------- Fazer um vídeo ----------
$('b-porta-fazer').onclick = () => janelaAcoes('O que você tem?', [
  ['Fotos e vídeos do celular: monto o vídeo no ritmo da música', () => { const p = novoProjeto(); abrirMontagem(p); anunciar('Projeto ' + p.nome + ' criado. Escolha as fotos e os vídeos, escolha o estilo se quiser, e toque em Montar. Os ajustes já vêm marcados.'); setTimeout(() => { const e = $('b-mt-escolher'); if (e) e.focus(); }, 300); }],
  ['Gravar agora com a câmera', () => mostrar('gravarmenu')],
  ['Só uma ideia: criar com IA', () => $('b-ia-novo').click()],
  ['Ver o projeto de exemplo, para entender como é um vídeo pronto', () => { const p = projetos.find(ehExemplo); if (p) abrirProjeto(p); else { const q = restaurarExemplo(false); if (q) abrirProjeto(q); } }]
], () => $('b-porta-fazer').focus());

// ---------- Ouvir só as emendas, todas em fila ----------
// Para cada par de cenas: os últimos 2 s de uma e os primeiros 2 s da outra, com a transição de verdade, sem música e sem
// textos; as emendas vêm uma depois da outra (4 s cada) e a página fala "Emenda 2 de 5, entre a cena 2 e a 3".
let emendasFila = null;   // { total, falada }
function ouvirTodasEmendas() {
  if (!A || !A.tocarProjeto || !P) { anunciar('Ouvir as emendas só funciona no app instalado.'); return; }
  if (projetoTocandoAgora) { pararProjetoInteiro('Parado.'); return; }
  const n = P.clipes.length - 1;
  if (n < 1) { anunciar('É preciso ter pelo menos duas cenas para ter uma emenda.'); return; }
  const J = 2000, clipes = [];
  for (let i = 0; i < n; i++) {
    const a = P.clipes[i], b = P.clipes[i + 1];
    clipes.push(Object.assign({}, a, { ini: Math.max(a.ini, a.fim - Math.round(J * vel(a))), textos: [], transicao: i === 0 ? null : { tipo: 'nenhuma', dur: 0 }, efeitos: Object.assign({}, a.efeitos || {}, { entrada: 0, saida: 0, pulsoLigado: false }) }));
    clipes.push(Object.assign({}, b, { fim: Math.min(b.fim, b.ini + Math.round(J * vel(b))), textos: [], efeitos: Object.assign({}, b.efeitos || {}, { entrada: 0, saida: 0, pulsoLigado: false }) }));
  }
  let acum = 0; const limites = [];
  for (let i = 0; i < clipes.length; i += 2) { acum += duracaoFinal(clipes[i]) + duracaoFinal(clipes[i + 1]); limites.push(acum); }
  pararMusica(); pararFaixa();
  projetoTocandoAgora = true; emendaTocando = 'todas'; emendasFila = { total: n, falada: 0, limites };
  $('b-emendas').textContent = 'Parar as emendas';
  atualizarPalco();
  A.tocarProjeto(JSON.stringify({ formato: P.formato || 'original', altura: 720, clipes: clipesParaMontar({ clipes, musica: null }), musica: null, narracao: null, fundo: P.fundo || null }));
  anunciar('Tocando as ' + n + ' emendas, uma depois da outra. Cada uma dura uns 4 segundos. Toque de novo para parar.');
}
$('b-emendas').onclick = ouvirTodasEmendas;
{
  const posAntes = window.projetoPosicao, fimAntes = window.projetoAcabou, paraAntes = pararProjetoInteiro;
  window.projetoPosicao = ms => {
    posAntes(ms);
    if (!emendasFila) return;
    let k = emendasFila.limites.findIndex(l => ms < l) + 1; if (k <= 0) k = emendasFila.total;
    if (k > emendasFila.falada) { emendasFila.falada = k; anunciar('Emenda ' + k + ' de ' + emendasFila.total + ', entre a cena ' + k + ' e a ' + (k + 1) + '.'); }
  };
  pararProjetoInteiro = function (frase) {
    if (emendasFila) { emendasFila = null; $('b-emendas').textContent = 'Ouvir só as emendas, uma depois da outra'; }
    return paraAntes(frase);
  };
  window.projetoAcabou = () => pararProjetoInteiro(emendaTocando === 'todas' ? 'Fim das emendas.' : emendaTocando ? 'Fim da emenda.' : 'Fim do projeto.');
}

// ---------- Continuar no último item mexido ----------
{
  const abrirAntes = abrirClipe;
  abrirClipe = function (i, foco) {
    const r = abrirAntes(i, foco);
    if (P && P.clipes[i]) { CFG.ultimoItem = { p: P.id, foco: 'clipe-' + P.clipes[i].id }; salvar(); }
    return r;
  };
}
function focoParaContinuar(p) {
  const u = CFG.ultimoItem;
  return u && u.p === p.id && p.clipes.some(c => 'clipe-' + c.id === u.foco) ? u.foco : undefined;
}

// ---------- Dicas na primeira vez em cada aba ----------
const DICAS = {
  linha: 'Linha do tempo: aqui estão as cenas, na ordem do vídeo. Cada cena tem o botão Ações ao lado, para mover, duplicar ou apagar. Há também o cursor do projeto, para andar pelo vídeo ouvindo.',
  midia: 'Mídia: traga fotos e vídeos, grave mais uma cena ou busque no YouTube.',
  audio: 'Áudio: até seis faixas. Cada faixa guarda trechos de áudio postos em momentos do vídeo. Música e voz são faixas como as outras.',
  texto: 'Texto e efeitos: escolha uma cena para pôr texto, ou troque o fundo.',
  criar: 'Criar com ajuda: montagem rápida, IA e slides com a sua voz.',
  resultado: 'Resultado: ouça o projeto inteiro e exporte o vídeo. O botão Exportar também está na barra de baixo.'
};
{
  const original = selecionarAba;
  selecionarAba = function (nome, focar) {
    original(nome, focar);
    const aba = idxFaixa(abaAtual) >= 0 ? 'audio' : abaAtual;
    if (CFG.dicas === 'nao' || !DICAS[aba]) return;
    CFG.dicasVistas = CFG.dicasVistas || {};
    if (CFG.dicasVistas[aba] || !telaVisivelProjeto()) return;
    const antes = numAnuncio;
    setTimeout(() => {   // só conta como vista se a fala saiu de verdade
      if (numAnuncio !== antes || CFG.dicasVistas[aba] || !telaVisivelProjeto()) return;
      CFG.dicasVistas[aba] = true; salvar();
      anunciar(DICAS[aba] + ' Dá para desligar as dicas em Configurações.');
    }, 1200);
  };
}
function telaVisivelProjeto() { return !$('tela-projeto').hidden; }
$('cf-dicas').onchange = () => { CFG.dicas = $('cf-dicas').value; salvar(); anunciar(CFG.dicas === 'nao' ? 'Dicas desligadas.' : 'Dicas ligadas.'); };
