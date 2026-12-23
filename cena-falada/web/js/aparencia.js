'use strict';
// ---------- aparência e imagem (para quem enxerga ou enxerga pouco) ----------
// A imagem vem do Android, por baixo da página. A página diz onde fica o quadro (#palco) e desenha por cima
// a moldura do guia; para o leitor de tela o quadro não existe, tudo continua dito em texto.
const leitorLigado = !!(A && A.leitorDeTela && A.leitorDeTela());
if (CFG.imagem === undefined) CFG.imagem = leitorLigado ? 'nao' : 'sim';
if (CFG.explicacoes === undefined) CFG.explicacoes = leitorLigado ? 'sim' : 'nao';
if (CFG.tema === undefined) CFG.tema = 'escuro';
if (CFG.letra === undefined) CFG.letra = '1';
if (CFG.icones === undefined) CFG.icones = 'sim';
if (CFG.economia === undefined) CFG.economia = true;
// sem leitor de tela, o guia padrão passa a ser o desenhado na tela (quem já escolheu outro fica com o seu)
if (!CFG.migrouVisual) { CFG.migrouVisual = true; if (!leitorLigado && !CFG.guiaEscolhido) { CFG.guiaGravando = 'tela'; CFG.liveGuia = 'tela'; CFG.guiaAntes = 'pedido'; } }
const ICONES = {
  'b-yt-abrir': '🔎', 'b-yt-abrir-hub': '🔎', 'b-yt-buscar': '🔎', 'b-yt-colar': '📋', 'b-yt-ouvir': '▶', 'b-yt-copiar': '📋', 'b-yt-mais': '➕', 'b-yt-cursor': '✂', 'b-yt-baixar-audio': '🎵', 'b-yt-baixar-video': '🎬', 'b-yt-guardar-audio': '💾', 'b-yt-cancelar': '✖',
  'b-cursor-projeto': '🎯', 'b-mini-cursor': '🎯', 'b-lista-falada': '📜',
  'b-porta-gravar': '⏺', 'b-porta-projetos': '🎞', 'b-projeto-criar': '➕',
  'b-slides-novo': '🎙', 'b-som-novo': '🎵', 'b-audio-novo': '🎚', 'b-obter-chave': '🔑', 'b-obter-pixabay': '🔑', 'b-obter-pexels': '🔑', 'b-atualizar': '⬇', 'at-procurar': '🔄',
  'b-gravar-novo': '⏺', 'b-importar-novo': '🖼', 'b-live-abrir': '📡', 'b-webcam-novo': '💻', 'b-wc-endereco': '📶', 'b-config': '⚙', 'b-ajuda': '❓',
  'b-gravar': '⏺', 'b-pausar': '⏸', 'b-enquadramento': '🎯', 'b-descrever-camera': '👁', 'b-tempo-gravado': '⏱', 'b-trocar-camera': '🔄', 'b-ajustes-gravar': '⚙',
  'b-img-gravar': '⛶', 'b-img-live': '⛶', 'b-img-clipe': '⛶', 'b-live': '🔴', 'b-live-camera': '🔄', 'b-ajustes-live': '⚙', 'b-live-descrever': '👁', 'b-live-enquadramento': '🎯',
  'b-pr-gravar': '⏺', 'b-pr-importar': '🖼', 'b-musica': '🎵', 'b-fundo': '🏞', 'b-exportar': '💾', 'b-desfazer': '↶', 'b-renomear': '✏', 'b-apagar-projeto': '🗑', 'b-ver-projeto': '▶',
  'b-tocar': '▶', 'b-v5': '⏪', 'b-a5': '⏩', 'b-v1': '◀', 'b-a1': '▶', 'b-onde': '📍', 'b-ir': '⤵', 'b-inicio-clipe': '⏮',
  'b-desc-momento': '👁', 'b-desc-clipe': '👁', 'b-comecar-aqui': '✂', 'b-terminar-aqui': '✂', 'b-dividir': '✂', 'b-marca-a': '⟦', 'b-marca-b': '⟧',
  'b-novo-texto': '🔤', 'b-mover-antes': '⬆', 'b-mover-depois': '⬇', 'b-apagar-clipe': '🗑', 'b-desfazer-clipe': '↶', 'b-tirar-efeitos': '✖',
  'b-fotos-novo': '📷', 'b-fotos-tirar': '📷', 'b-fotos-lista': '🖼', 'b-fotos-galeria': '🖼', 'b-modo': '🔁', 'b-ultima-foto': '🖼', 'b-ft-descrever': '👁', 'b-ft-girar': '↻', 'b-ft-espelhar': '⇋', 'b-ft-texto': '🔤', 'b-ft-limpar': '✖', 'b-ft-salvar': '💾', 'b-ft-mandar': '📤', 'b-ft-apagar': '🗑',
  'b-pr-foto': '🖼', 'b-pr-foto-galeria': '🖼', 'b-ia-novo': '✨', 'b-pr-ia': '✨', 'b-ia-criar': '✨', 'b-ia-cancelar': '✖', 'b-ia-colar': '📋', 'b-ia-foto': '🖼',
  'b-comecar-export': '💾', 'b-compartilhar': '📤', 'b-ouvir-pronto': '▶',
  'b-montagem-novo': '🎞', 'b-pr-montagem': '🎞', 'b-mt-escolher': '🖼', 'b-mt-musica': '🎵', 'b-mt-ouvir': '▶', 'b-mt-montar': '🎞', 'b-mt-limpar': '✖', 'b-mt-sem-musica': '✖',
  'b-nova-faixa': '➕', 'b-mini-tocar': '▶', 'b-mini-parar': '⏹', 'b-pr-album': '🖼', 'b-pr-album-todas': '🎞', 'b-fx-escolher': '🎚', 'b-tr-ouvir': '▶', 'b-tr-cursor': '🎯', 'b-tr-copiar': '📋', 'b-fx-colar': '📋', 'b-fx-gravar-voz': '🎙', 'b-tr-tirar': '🗑',
  'b-tr-entra': '⏱', 'b-tr-ini': '✂', 'b-tr-fim': '✂', 'b-fx-tirar': '🗑', 'b-audio-gravar-voz': '🎙', 'b-fx-renomear': '✏'
};
for (const [id, ic] of Object.entries(ICONES)) { const b = $(id); if (b) b.dataset.icone = ic; }
for (const b of document.querySelectorAll('button[id^="b-voltar"]')) b.dataset.icone = '←';
function aplicarAparencia() {
  document.documentElement.dataset.tema = CFG.tema;
  document.documentElement.style.setProperty('--letra', CFG.letra);
  document.body.classList.toggle('com-icones', CFG.icones === 'sim');
  document.body.classList.toggle('sem-explicacao', CFG.explicacoes === 'nao');
  document.body.classList.toggle('sem-imagem', CFG.imagem !== 'sim');
  document.body.classList.toggle('palco-grande', !!CFG.palcoGrande);
  for (const id of ['b-img-gravar', 'b-img-live', 'b-img-clipe']) $(id).textContent = CFG.palcoGrande ? 'Imagem menor' : 'Imagem maior';
  if (A && A.corDeFundo) A.corDeFundo(getComputedStyle(document.documentElement).getPropertyValue('--fundo').trim() || '#10131c');
  if (A && A.barrasClaras) A.barrasClaras(CFG.tema === 'claro');
  if (A && A.telaEconomica) A.telaEconomica(CFG.economia !== false);
  document.body.classList.toggle('economia', CFG.economia !== false);
  atualizarPalco();
}

// ---- o quadro ----
let palcoAgora = '', imagemRecusada = false, projetoTocandoAgora = false; let emendaTocando = null;
function qualPalco() {
  if (window.Visual && Visual.ligado()) return projetoTocandoAgora ? 'projeto' : 'cena';   // prévia fixa na tela do projeto
  if (CFG.imagem !== 'sim' || !A || !A.palco) return '';
  if ((telaAtual === 'projeto' || (telaAtual === 'clipe' && emendaTocando)) && projetoTocandoAgora) return 'projeto';
  if (telaAtual === 'clipe') return (P && C() && C().imagem) ? '' : 'video';
  const t = cam();
  if (t === 'live') return (liveNoAr || liveComecando) ? 'live' : (imagemRecusada ? '' : 'camera');
  if (t === 'gravar') return imagemRecusada ? '' : 'camera';
  return '';
}
function atualizarPalco() {
  const q = qualPalco();
  palcoAgora = q;
  document.documentElement.classList.toggle('com-palco', !!q);
  if (window.Visual) Visual.arrumar();
  $('palco').hidden = !q;
  if (!A || !A.palco) { if (q) montarQuadro(); return; }
  if (!q) { A.palco('', 0, 0, 0, 0); return; }
  const r = $('palco').getBoundingClientRect(), d = window.devicePixelRatio || 1;
  A.palco(q === 'cena' ? 'video' : q, r.left * d, r.top * d, r.width * d, r.height * d);
  montarQuadro();
}
/** Moldura do guia com a proporção da imagem: câmera 3:4 (4:3 deitado), live 9:16 ou 16:9. */
function montarQuadro() {
  const q = palcoAgora, quadro = $('pl-quadro');
  $('pl-play').hidden = q === 'cena' ? false : q === 'projeto' && window.Visual && Visual.ligado() ? !projetoPausado : q !== 'video' || (A && A.tocando());
  if (q !== 'camera' && q !== 'live') { quadro.hidden = true; $('pl-frase').textContent = ''; return; }
  const W = $('palco').clientWidth, H = $('palco').clientHeight;
  const emPe = innerWidth < innerHeight;
  const prop = q === 'live' ? (CFG.liveFormato === 'pe' ? 9 / 16 : 16 / 9) : (emPe ? 3 / 4 : 4 / 3);
  let w = W, h = W / prop;
  if (h > H) { h = H; w = H * prop; }
  Object.assign(quadro.style, { left: (W - w) / 2 + 'px', top: (H - h) / 2 + 'px', width: w + 'px', height: h + 'px' });
  quadro.hidden = false;
  if (!cameraAberta && q === 'camera') $('pl-frase').textContent = 'Abrindo a câmera…';
}
function desenharGuia(g) {
  if (palcoAgora !== 'camera' && palcoAgora !== 'live') return;
  const quadro = $('pl-quadro'), rosto = $('pl-rosto');
  const { texto, tipo } = guiaTexto(g);
  quadro.classList.toggle('fora', tipo === 'fora');
  quadro.classList.toggle('ruim', tipo !== 'bom' && tipo !== 'fora');
  $('pl-frase').textContent = texto;
  if (g.rostos && g.x !== undefined) {
    const W = quadro.clientWidth, H = quadro.clientHeight;
    const x = g.frente ? 1 - g.x : g.x; // a imagem da câmera da frente aparece espelhada
    const lw = g.tamanho * W, lh = lw * 1.25;
    Object.assign(rosto.style, { left: (x * W - lw / 2) + 'px', top: (g.y * H - lh / 2) + 'px', width: lw + 'px', height: lh + 'px' });
    rosto.hidden = false;
  } else rosto.hidden = true;
}
window.imagemRecusada = () => {
  imagemRecusada = true; atualizarPalco();
  anunciar('Este celular não aguentou mostrar a imagem junto com a gravação e o guia. A gravação e o guia continuam; só a imagem na tela ficou desligada.');
};
window.telaGirou = () => setTimeout(atualizarPalco, 350);
addEventListener('resize', () => setTimeout(atualizarPalco, 100));
function trocarTamanhoImagem() {
  CFG.palcoGrande = !CFG.palcoGrande; salvar(); aplicarAparencia();
  anunciar(CFG.palcoGrande ? 'Imagem maior.' : 'Imagem menor.');
}
for (const id of ['b-img-gravar', 'b-img-live', 'b-img-clipe']) $(id).onclick = trocarTamanhoImagem;

// ---- toques no quadro: tocar foca (câmera) ou toca e pausa (vídeo); pinça dá zoom ----
const dedos = new Map();
let pinca = null, toqueIni = null, ultimoZoom = 0;
$('palco').addEventListener('pointerdown', e => {
  dedos.set(e.pointerId, { x: e.clientX, y: e.clientY });
  if (dedos.size === 1) toqueIni = { x: e.clientX, y: e.clientY, t: Date.now() };
  if (dedos.size === 2 && (palcoAgora === 'camera' || palcoAgora === 'live')) {
    const [a, b] = [...dedos.values()];
    pinca = { d: Math.hypot(a.x - b.x, a.y - b.y) || 1, z: A ? A.zoomAgora() : 1 };
    toqueIni = null;
  }
});
$('palco').addEventListener('pointermove', e => {
  if (!dedos.has(e.pointerId)) return;
  dedos.set(e.pointerId, { x: e.clientX, y: e.clientY });
  if (pinca && dedos.size === 2 && A) {
    const [a, b] = [...dedos.values()];
    const zMax = capsCamera.zoomMax || 8, zMin = capsCamera.zoomMin || 1;
    const z = Math.min(zMax, Math.max(zMin, pinca.z * Math.hypot(a.x - b.x, a.y - b.y) / pinca.d));
    if (Date.now() - ultimoZoom > 60) { ultimoZoom = Date.now(); A.ajustarCamera('zoom', String(Math.round(z * 100) / 100)); $('pl-frase').textContent = 'Zoom ' + virg(z) + ' vezes'; }
    pinca.ultimo = z;
  }
});
function soltarDedo(e) {
  dedos.delete(e.pointerId);
  if (pinca && dedos.size < 2) {
    if (pinca.ultimo) { CFG.camera.zoom = String(Math.round(pinca.ultimo * 100) / 100); salvar(); }
    pinca = null; toqueIni = null; return;
  }
  if (!toqueIni || dedos.size) return;
  const mexeu = Math.hypot(e.clientX - toqueIni.x, e.clientY - toqueIni.y);
  const ini = toqueIni; toqueIni = null;
  if (mexeu > 14 || Date.now() - ini.t > 600 || !A) return;
  if (palcoAgora === 'video') { $('b-tocar').click(); return; }
  if (palcoAgora !== 'camera' && palcoAgora !== 'live') return;
  const q = $('pl-quadro').getBoundingClientRect();
  const x = (e.clientX - q.left) / q.width, y = (e.clientY - q.top) / q.height;
  if (x < 0 || x > 1 || y < 0 || y > 1) return;
  A.focarEm(x, y);
  const f = $('pl-foco'), p = $('palco').getBoundingClientRect();
  f.style.left = (e.clientX - p.left) + 'px'; f.style.top = (e.clientY - p.top) + 'px';
  f.classList.add('agora'); setTimeout(() => f.classList.remove('agora'), 50);
}
$('palco').addEventListener('pointerup', soltarDedo);
$('palco').addEventListener('pointercancel', e => { dedos.delete(e.pointerId); pinca = null; toqueIni = null; });

// ---- efeitos do clipe na imagem do tocador ----
let ultimaPrevia = null;
/** O pedido de efeitos de uma cena para o tocador da tela. */
function pedidoEfeitos(c) {
  return JSON.stringify({
    formato: P.formatoPrevia || 'original', altura: 720, fundo: P.fundo || null,
    clipe: { uri: c.uri, ini: c.ini, fim: c.fim, textos: c.textos, largura: c.largura, altura: c.altura, efeitos: c.efeitos || {}, fundo: c.fundo !== false }
  });
}
function enviarPrevia(forcar) {
  if (!A || !A.efeitosPrevia || !P || iClipe < 0 || !C()) return;
  const pedido = CFG.imagem === 'sim' ? pedidoEfeitos(C()) : '';
  if (pedido === ultimaPrevia && !forcar) return;
  ultimaPrevia = pedido;
  A.efeitosPrevia(pedido);
}
window.previaFalhou = m => {
  anunciar('Este celular não conseguiu mostrar os efeitos na imagem agora; eles continuam valendo na exportação.' + (m ? ' Motivo: ' + m : ''));
};

// ---- linha do tempo ----
const miniFotos = {};
let fotosPedidas = '', arrastando = false;
function chaveFotos(c) { return c.id + ':' + c.ini + ':' + c.fim; }
function desenharLinha() {
  if (CFG.imagem !== 'sim' || !P || iClipe < 0) return;
  const c = C(), d = duracaoClipe(c), total = Math.max(c.fonteDur || 0, c.fim);
  const posi = $('cl-posicao'), ini = $('cl-ini'), fim = $('cl-fim');
  posi.max = Math.max(100, d);
  ini.max = fim.max = Math.max(100, total);
  ini.value = c.ini; fim.value = c.fim;
  ini.setAttribute('aria-valuetext', 'Começa em ' + falarTempo(c.ini) + ' da gravação');
  fim.setAttribute('aria-valuetext', 'Termina em ' + falarTempo(c.fim) + ' da gravação');
  $('cl-ini-texto').textContent = relogio(c.ini); $('cl-fim-texto').textContent = relogio(c.fim);
  const k = chaveFotos(c);
  if (miniFotos[k]) pintarFotos(miniFotos[k]);
  else if (fotosPedidas !== k && A && A.miniaturas) { fotosPedidas = k; pintarFotos([]); A.miniaturas(k, c.uri, c.ini, c.fim, 8); }
}
function pintarFotos(lista) {
  const t = $('cl-tiras'), agulha = $('cl-agulha');
  t.textContent = '';
  for (const src of lista) { const i = document.createElement('img'); i.alt = ''; if (src) i.src = src; t.appendChild(i); }
  t.appendChild(agulha);
}
window.miniaturas = (k, lista) => {
  miniFotos[k] = lista;
  if (P && iClipe >= 0 && C() && chaveFotos(C()) === k) pintarFotos(lista);
};
$('cl-posicao').addEventListener('input', () => { arrastando = true; if (A) A.irPara(+$('cl-posicao').value); });
$('cl-posicao').addEventListener('change', () => { arrastando = false; if (A) A.irPara(+$('cl-posicao').value); });
/** Leva o começo ("ini") ou o fim ("fim") da cena c para o ponto v da gravação. Devolve false se nada mudou. */
function cortarBorda(c, qual, v) {
  const novoIni = qual === 'ini' ? Math.min(v, c.fim - 500) : c.ini;
  const novoFim = qual === 'fim' ? Math.max(v, c.ini + 500) : c.fim;
  if (novoIni === c.ini && novoFim === c.fim) return false;
  lembrar('cortar a cena ' + (P.clipes.indexOf(c) + 1) + ' pela borda');
  if (qual === 'ini') { moverTextos(c, novoIni - c.ini, novoFim - novoIni); c.ini = Math.max(0, novoIni); }
  else { c.fim = novoFim; moverTextos(c, 0, novoFim - c.ini); }
  c.desc = '';
  salvar();
  return true;
}
function cortarPelaLinha(qual) {
  const c = C();
  if (!cortarBorda(c, qual, +$(qual === 'ini' ? 'cl-ini' : 'cl-fim').value)) { desenharLinha(); return; }
  recarregarTocador(0); desenharClipe();
  anunciar('Cena de ' + falarTempo(c.ini) + ' a ' + falarTempo(c.fim) + ' da gravação: ' + falarTempo(duracaoClipe(c)) + '.');
}
$('cl-ini').onchange = () => cortarPelaLinha('ini');
$('cl-fim').onchange = () => cortarPelaLinha('fim');
$('cl-ini').oninput = () => { $('cl-ini-texto').textContent = relogio(+$('cl-ini').value); };
$('cl-fim').oninput = () => { $('cl-fim-texto').textContent = relogio(+$('cl-fim').value); };

// ---- o projeto inteiro na tela (e no som) ----
const TEXTO_EMENDA = { ant: 'Ouvir a emenda com a cena anterior', prox: 'Ouvir a emenda com a próxima cena' };
function pararProjetoInteiro(frase) {
  if (!projetoTocandoAgora) return;
  projetoTocandoAgora = false;
  if (A && A.pararProjeto) A.pararProjeto();
  if (emendaTocando) { emendaTocando = null; $('b-emenda-ant').textContent = TEXTO_EMENDA.ant; $('b-emenda-prox').textContent = TEXTO_EMENDA.prox; }
  $('b-ver-projeto').textContent = 'Tocar o projeto inteiro, com música, fundo e efeitos';
  projetoPausado = false; posProjeto = 0; atualizarMini();
  atualizarPalco();
  if (frase) anunciar(frase);
}
$('b-ver-projeto').onclick = () => {
  if (!A || !A.tocarProjeto || !P || !P.clipes.length) { anunciar('O projeto ainda não tem cenas.'); return; }
  if (projetoTocandoAgora) { pararProjetoInteiro('Parado.'); return; }
  pararMusica(); pararFaixa();
  const desde = tocarDesde; tocarDesde = 0;
  projetoTocandoAgora = true; projetoPausado = false; posProjeto = desde; atualizarMini();
  $('b-ver-projeto').textContent = 'Parar o projeto';
  limparErroTocar();
  atualizarPalco();
  A.tocarProjeto(JSON.stringify({
    formato: P.formato || 'original', altura: 720, inicio: Math.round(desde),
    clipes: clipesParaMontar(P), musica: musicaParaMontar(P), narracao: narracaoParaMontar(P), faixas: faixasParaMontar(P), fundo: P.fundo || null
  }));
  anunciar(desde ? 'Tocando a partir de ' + falarTempo(desde) + '.' : 'Tocando o projeto inteiro, ' + falarTempo(duracaoProjeto(P)) + '.');
};
window.projetoAcabou = () => pararProjetoInteiro(emendaTocando ? 'Fim da emenda.' : 'Fim do projeto.');
/**
 * Ouve só a emenda entre o clipe i e o seguinte: os últimos 2 segundos de um e os primeiros 2 do outro, com a
 * transição e os efeitos de saída e entrada de verdade (a mesma montagem do projeto inteiro), sem música e sem textos.
 */
function ouvirEmenda(i, qual) {
  if (!A || !A.tocarProjeto || !P) { anunciar('Ouvir a emenda só funciona no app instalado.'); return; }
  if (projetoTocandoAgora) { const era = emendaTocando; pararProjetoInteiro('Parado.'); if (era) return; }
  const a = P.clipes[i], b = P.clipes[i + 1];
  if (!a || !b) { anunciar('Não há cena do outro lado.'); return; }
  const J = 2000;
  const ca = Object.assign({}, a, { ini: Math.max(a.ini, a.fim - Math.round(J * vel(a))), textos: [], transicao: null, efeitos: Object.assign({}, a.efeitos || {}, { entrada: 0, pulsoLigado: false }) });
  const cb = Object.assign({}, b, { fim: Math.min(b.fim, b.ini + Math.round(J * vel(b))), textos: [], efeitos: Object.assign({}, b.efeitos || {}, { saida: 0, pulsoLigado: false }) });
  pararMusica();
  projetoTocandoAgora = true; emendaTocando = qual;
  $('b-emenda-' + qual).textContent = 'Parar a emenda';
  atualizarPalco();
  A.tocarProjeto(JSON.stringify({ formato: P.formato || 'original', altura: 720, clipes: clipesParaMontar({ clipes: [ca, cb], musica: null }), musica: null, narracao: null, fundo: P.fundo || null }));
  const tr = b.transicao && b.transicao.tipo !== 'nenhuma' ? ' com transição ' + NOMES_TRANSICAO[b.transicao.tipo] : ', corte seco';
  anunciar('Tocando a emenda entre a cena ' + (i + 1) + ' e a ' + (i + 2) + tr + ': ' + falarTempo(duracaoFinal(ca) + duracaoFinal(cb)) + '.');
}
$('b-emenda-ant').onclick = () => ouvirEmenda(iClipe - 1, 'ant');
$('b-emenda-prox').onclick = () => ouvirEmenda(iClipe, 'prox');
window.projetoTocando = () => {};
window.projetoErro = m => {
  pararProjetoInteiro();
  mostrarErroTocar(m);
};

// ---- relógio da tela: gravação, posição do vídeo e mudanças de quadro ----
setInterval(() => {
  if (qualPalco() !== palcoAgora) atualizarPalco();
  if (!palcoAgora) return;
  $('pl-rec').hidden = !(palcoAgora === 'camera' && gravando && !pausado) && !(palcoAgora === 'live' && liveNoAr);
  $('pl-rec').textContent = palcoAgora === 'live' ? 'AO VIVO' : 'REC ' + relogio(A ? A.tempoGravado() : 0);
  if (ultimoGuia && Date.now() - ultimoGuia.em > 2000) $('pl-rosto').hidden = true;
  if (palcoAgora === 'video' && P && iClipe >= 0 && C()) {
    const p = pos(), d = Math.max(1, duracaoClipe(C()));
    $('pl-play').hidden = A && A.tocando();
    $('cl-agulha').style.left = (100 * p / d) + '%';
    $('cl-pos-texto').textContent = relogio(p) + ' de ' + relogio(d);
    if (!arrastando) { $('cl-posicao').value = p; $('cl-posicao').setAttribute('aria-valuetext', falarTempo(p) + ' de ' + falarTempo(d)); }
  }
}, 250);

// ---- configurações de aparência ----
function desenharAparencia() {
  $('cf-imagem').value = CFG.imagem; $('cf-tema').value = CFG.tema; $('cf-letra').value = CFG.letra;
  $('cf-explicacoes').value = CFG.explicacoes; $('cf-icones').value = CFG.icones;
  $('cf-economia').checked = CFG.economia !== false;
}
$('cf-imagem').onchange = () => {
  CFG.imagem = $('cf-imagem').value; salvar(); imagemRecusada = false;
  if (A && A.imagemCamera) A.imagemCamera(CFG.imagem === 'sim');
  aplicarAparencia();
  anunciar(CFG.imagem === 'sim' ? 'Imagem ligada: aparece na câmera, nas cenas e na live.' : 'Imagem desligada.');
};
$('cf-economia').onchange = () => { CFG.economia = $('cf-economia').checked; salvar(); aplicarAparencia(); anunciar(CFG.economia ? 'Economia ligada: tela a 60 quadros por segundo.' : 'Economia desligada: a tela usa o máximo do celular.'); };
$('cf-tema').onchange = () => { CFG.tema = $('cf-tema').value; salvar(); aplicarAparencia(); anunciar('Cores trocadas.'); };
$('cf-letra').onchange = () => { CFG.letra = $('cf-letra').value; salvar(); aplicarAparencia(); anunciar('Letra ' + textoDe('cf-letra').toLowerCase() + '.'); };
$('cf-explicacoes').onchange = () => { CFG.explicacoes = $('cf-explicacoes').value; salvar(); aplicarAparencia(); anunciar(CFG.explicacoes === 'sim' ? 'Explicações aparecendo.' : 'Explicações escondidas.'); };
$('cf-icones').onchange = () => { CFG.icones = $('cf-icones').value; salvar(); aplicarAparencia(); anunciar(CFG.icones === 'sim' ? 'Desenhos nos botões.' : 'Botões só com texto.'); };
if (A && A.imagemCamera) A.imagemCamera(CFG.imagem === 'sim');
salvar();
