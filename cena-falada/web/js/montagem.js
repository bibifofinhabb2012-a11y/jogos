'use strict';
// ---------- montagem rápida: fotos e vídeos no ritmo da música ----------
// Cada estilo: batidas por troca, segundos por troca sem música, transições (em rodízio), duração delas,
// filtro, zoom no ritmo, movimentos das fotos (em rodízio), volumes, estilo das frases e do título, entrada e saída.
const ESTILOS = {
  animado: { nome: 'Animado', dica: 'trocas rápidas na batida, cores fortes, zoom pulando no ritmo e clarões', batidas: 2, seg: 1.5, trans: ['flash', 'zoom', 'nenhuma', 'giro'], durTrans: 300, filtro: 'vivo', pulso: true, movs: ['aproximar', 'afastar'], volMusica: 85, volVideo: 25,
    texto: { animacao: 'crescer', estilo: 'contorno', cor: 'amarelo', letra: 'forte' }, titulo: { animacao: 'crescer', estilo: 'contorno', cor: 'amarelo', letra: 'forte' }, entrada: 0, saida: 800 },
  calmo: { nome: 'Calmo', dica: 'trocas lentas, imagens se misturando devagar, cores suaves', batidas: 8, seg: 4, trans: ['misturar'], durTrans: 1200, filtro: 'suave', pulso: false, movs: ['aproximar', 'direita', 'afastar', 'esquerda'], volMusica: 80, volVideo: 0,
    texto: { animacao: 'aparecer', estilo: 'contorno', cor: 'branco', letra: 'classica' }, titulo: { animacao: 'aparecer', estilo: 'contorno', cor: 'branco', letra: 'classica' }, entrada: 1000, saida: 2000 },
  aniversario: { nome: 'Festa e aniversário', dica: 'alegre, cores quentes, frases saltando em etiquetas coloridas', batidas: 4, seg: 2.5, trans: ['misturar', 'esquerda', 'flash', 'zoom'], durTrans: 500, filtro: 'quente', pulso: true, movs: ['aproximar', 'afastar'], volMusica: 80, volVideo: 30,
    texto: { animacao: 'subir', estilo: 'etiqueta', cor: 'rosa', letra: 'forte' }, titulo: { animacao: 'crescer', estilo: 'neon', cor: 'rosa', letra: 'manuscrita' }, entrada: 500, saida: 1500 },
  viagem: { nome: 'Viagem e passeio', dica: 'imagens deslizando de um lado para o outro, cores vivas, texto digitando', batidas: 4, seg: 3, trans: ['esquerda', 'cima', 'direita', 'misturar'], durTrans: 500, filtro: 'vivo', pulso: false, movs: ['direita', 'esquerda', 'aproximar'], volMusica: 75, volVideo: 30,
    texto: { animacao: 'digitar', estilo: 'caixa', cor: 'branco', letra: 'forte' }, titulo: { animacao: 'digitar', estilo: 'contorno', cor: 'branco', letra: 'maquina' }, entrada: 500, saida: 1500 },
  lembrancas: { nome: 'Lembranças', dica: 'ritmo lento, tons de foto antiga, imagens se misturando, letra manuscrita', batidas: 8, seg: 4, trans: ['misturar'], durTrans: 1500, filtro: 'sepia', pulso: false, movs: ['aproximar', 'esquerda', 'afastar', 'direita'], volMusica: 85, volVideo: 0,
    texto: { animacao: 'aparecer', estilo: 'contorno', cor: 'branco', letra: 'manuscrita' }, titulo: { animacao: 'aparecer', estilo: 'contorno', cor: 'branco', letra: 'manuscrita' }, entrada: 1500, saida: 2500 },
  simples: { nome: 'Simples', dica: 'cortes secos na batida, sem filtro nem enfeite', batidas: 4, seg: 3, trans: ['nenhuma'], durTrans: 0, filtro: 'nenhum', pulso: false, movs: ['aproximar'], volMusica: 70, volVideo: 50,
    texto: { animacao: 'nenhuma', estilo: 'caixa', cor: 'branco', letra: 'forte' }, titulo: { animacao: 'nenhuma', estilo: 'caixa', cor: 'branco', letra: 'forte' }, entrada: 0, saida: 1000 }
};
const RITMO_BATIDAS = { rapido: 2, medio: 4, lento: 8 }, RITMO_SEG = { rapido: 1500, medio: 3000, lento: 5000 };
opcoes($('mt-estilo'), Object.entries(ESTILOS).map(([k, e]) => [k, e.nome + ': ' + e.dica]));
opcoesVolume($('mt-vol-musica'), 100);

var M = { projeto: null, itens: [], musica: null };
var mtPedido = 0, mtEsperando = null, mtOuvindo = false, mtPlanejando = null;
const estiloAgora = () => ESTILOS[$('mt-estilo').value] || ESTILOS.animado;

function itemDeClipe(c) {
  return { id: novoId(), tipo: c.imagem ? 'foto' : 'video', uri: c.uri, nome: c.nome || '', ini: c.imagem ? 0 : c.ini, fim: c.imagem ? 0 : c.fim,
    fonteDur: c.fonteDur || c.fim, largura: c.largura, altura: c.altura, temAudio: !c.imagem && c.temAudio !== false, desc: c.desc || '' };
}
function abrirMontagem(projeto) {
  pararMusica(); pararOuvirMt();
  const mt = projeto && projeto.montagem;
  M = { projeto: projeto ? projeto.id : null, itens: [], musica: null };
  if (mt && mt.itens) M.itens = mt.itens.map(i => Object.assign({}, i));
  else if (projeto) M.itens = projeto.clipes.map(itemDeClipe);
  if (mt && mt.musica) M.musica = Object.assign({}, mt.musica);
  else if (projeto && projeto.musica) M.musica = { uri: projeto.musica.uri, nome: projeto.musica.nome, duracao: projeto.musica.duracao, ini: projeto.musica.ini || 0, batidas: projeto.musica.batidas, periodo: projeto.musica.periodo, bpm: projeto.musica.bpm, animado: projeto.musica.animado };
  const o = mt || {};
  $('mt-estilo').value = o.estilo || CFG.mtEstilo || 'animado';
  $('mt-ritmo').value = o.ritmo || CFG.mtRitmo || 'estilo';
  $('mt-duracao').value = o.duracao || CFG.mtDuracao || 'auto';
  $('mt-formato').value = o.formato || CFG.mtFormato || 'vertical';
  $('mt-som').value = o.som || CFG.mtSom || 'auto';
  $('mt-ia').value = o.ia || CFG.mtIa || (CFG.chave ? 'sim' : 'nao');
  $('mt-ocasiao').value = o.ocasiao || ''; $('mt-titulo').value = o.titulo || '';
  $('mt-vol-musica').value = String(o.volMusica || (projeto && projeto.musica ? projeto.musica.volume : estiloAgora().volMusica));
  $('mt-comeco').value = o.comeco || 'zero';
  $('mt-situacao').hidden = true;
  if (M.musica && !M.musica.batidas) analisarMusicaMt();
  desenharMontagem();
  mostrar('montagem');
}
function nomeItem(it, k) {
  const tipo = it.tipo === 'foto' ? 'Foto' : 'Vídeo de ' + falarTempo(it.fim - it.ini);
  const desc = it.desc ? ' ' + it.desc.replace(/\s+/g, ' ').slice(0, 160) : (it.nome ? ', ' + it.nome : '');
  return (k + 1) + '. ' + tipo + (it.preparando ? ', preparando' : it.erro ? ', não abriu' : '') + '.' + desc;
}
function desenharMontagem() {
  const l = $('mt-itens'); l.textContent = '';
  const n = M.itens.length, fotos = M.itens.filter(i => i.tipo === 'foto').length;
  $('mt-resumo-itens').textContent = n ? (fotos ? (fotos === 1 ? '1 foto' : fotos + ' fotos') : '') + (fotos && n - fotos ? ' e ' : '') + (n - fotos ? (n - fotos === 1 ? '1 vídeo' : (n - fotos) + ' vídeos') : '') + ', nesta ordem. Toque num item para ouvir o que aparece nele.' : 'Nenhum item ainda.';
  M.itens.forEach((it, k) => {
    const b = document.createElement('button');
    b.id = 'mt-item-' + it.id; b.textContent = nomeItem(it, k);
    b.onclick = () => descreverItemMt(it);
    const lado = document.createElement('div'); lado.className = 'lado';
    const sobe = document.createElement('button'); sobe.textContent = 'Subir o ' + (k + 1); sobe.disabled = k === 0;
    sobe.onclick = () => { [M.itens[k - 1], M.itens[k]] = [M.itens[k], M.itens[k - 1]]; desenharMontagem(); anunciar('Agora é o ' + k + '.'); setTimeout(() => { const x = $('mt-item-' + it.id); if (x) x.focus(); }, 80); };
    const tira = document.createElement('button'); tira.textContent = 'Tirar o ' + (k + 1);
    tira.onclick = () => { M.itens.splice(k, 1); desenharMontagem(); anunciar('Tirado. Ficaram ' + M.itens.length + '.'); const x = M.itens[Math.min(k, M.itens.length - 1)]; setTimeout(() => { const e = x ? $('mt-item-' + x.id) : $('b-mt-escolher'); if (e) e.focus(); }, 80); };
    lado.append(sobe, tira);
    l.append(b, lado);
  });
  $('b-mt-limpar').hidden = !n;
  const m = M.musica;
  $('mt-musica').textContent = m ? 'Música: ' + m.nome + ', ' + falarTempo(m.duracao || 0) + '. ' + (m.analisando ? 'Ouvindo as batidas…' : m.batidas ? ritmoTexto(m) + (m.ini ? ' Começa em ' + falarTempo(m.ini) + '.' : '') : m.erro ? m.erro : '') : 'Sem música: as trocas seguem o tempo do estilo.';
  $('b-mt-musica').textContent = m ? 'Trocar a música' : 'Escolher a música';
  $('b-mt-ouvir').hidden = $('b-mt-sem-musica').hidden = !m;
  $('mt-comeco').disabled = $('mt-vol-musica').disabled = !m;
  $('mt-ia-ajuda').textContent = CFG.chave ? 'A IA usa a sua chave do Gemini, no modelo de Configurações (o padrão é grátis). Ela vê as fotos e alguns quadros de cada vídeo.' : 'Para usar a IA, ponha a chave do Gemini em Configurações. Sem ela, a montagem segue a ordem da lista.';
  $('mt-previsao').textContent = previsaoMt();
  $('b-mt-montar').disabled = !n || !!mtPlanejando;
}
function ritmoTexto(m) {
  const bpm = Math.round(m.bpm || 0);
  const jeito = bpm < 85 ? 'lento' : bpm < 115 ? 'médio' : bpm < 140 ? 'animado' : 'bem rápido';
  return 'Ritmo ' + jeito + ', ' + bpm + ' batidas por minuto: uma batida a cada ' + falarTempo(m.periodo || 500) + '.';
}
function previsaoMt() {
  if (!M.itens.length) return 'Escolha as fotos e os vídeos para começar.';
  const r = cortesMontagem(M.itens.map(it => ({ item: it })), estiloAgora(), musicaMt(), $('mt-duracao').value, $('mt-ritmo').value);
  const n = r.cortes.length, sobra = M.itens.length - n;
  return 'Vai ficar com cerca de ' + falarTempo(r.total) + ': ' + n + (n === 1 ? ' item' : ' itens') + ', trocando a cada ' + falarTempo(r.porItemMs) + (M.musica && M.musica.batidas ? ' (' + r.bpc + (r.bpc === 1 ? ' batida' : ' batidas') + ')' : '') + '.'
    + (sobra > 0 ? ' Não cabem ' + sobra + (sobra === 1 ? ' item' : ' itens') + ' no tamanho escolhido.' : '')
    + ($('mt-ia').value !== 'nao' && CFG.chave ? ' A IA pode mudar a ordem e alongar os itens com fala ou frase.' : '');
}
/** A música como a montagem usa: batidas contadas do começo escolhido. */
function musicaMt() {
  const m = M.musica;
  if (!m) return null;
  return { periodo: m.periodo || 0, batidas: m.batidas || null, ini: m.ini || 0, duracao: m.duracao || 0 };
}

/**
 * Onde cada item começa e termina. ordem: [{item, inicio (ms, no vídeo), fala, minMs}].
 * Com batidas, cada troca cai numa batida; sem, segue os segundos do estilo.
 */
function cortesMontagem(ordem, E, mus, alvo, ritmo) {
  const per = mus && mus.periodo && mus.batidas ? mus.periodo : 0;
  const B = per ? mus.batidas.map(b => b - mus.ini).filter(b => b > 0) : [];
  const batida = k => k < B.length ? B[k] : (B.length ? B[B.length - 1] : 0) + (k - B.length + 1) * per;
  const n = ordem.length;
  const T = alvo === 'musica' ? (mus && mus.duracao ? mus.duracao - mus.ini : 0) : (+alvo > 0 ? +alvo * 1000 : 0);
  let porItem;
  if (per) {
    porItem = RITMO_BATIDAS[ritmo] || E.batidas;
    while (porItem * per < 700) porItem *= 2;
    if (T > 0) { porItem = Math.max(1, Math.round(T / n / per)); while (porItem * per < 700) porItem++; }
    while (porItem > 1 && porItem * per > 8000) porItem--;
  } else {
    porItem = RITMO_SEG[ritmo] || E.seg * 1000;
    if (T > 0) porItem = Math.min(8000, Math.max(1000, T / n));
  }
  const cortes = [];
  let t = 0, idx = 0;
  for (const o of ordem) {
    if (T > 0 && t >= T - 400) break;
    const it = o.item;
    if (it.preparando || it.erro) continue;
    const disponivel = it.tipo === 'video' ? Math.max(0, it.fim - it.ini) : Infinity;
    if (disponivel < 400) continue;
    let dur;
    if (per) {
      while (batida(idx) <= t + 1) idx++;
      let quer = porItem * (o.fala && it.tipo === 'video' ? 2 : 1);
      if (o.minMs) while (batida(idx + quer - 1) - t < o.minMs && quer < 64) quer++;
      while (quer > 1 && batida(idx + quer - 1) - t > disponivel) quer--;
      let fim = batida(idx + quer - 1);
      if (fim - t > disponivel) fim = t + disponivel;
      if (T > 0 && fim > T + per / 2) fim = Math.max(t + 400, T);
      dur = Math.round(fim - t);
    } else {
      dur = Math.max(o.minMs || 0, porItem * (o.fala && it.tipo === 'video' ? 2 : 1));
      dur = Math.round(Math.min(disponivel, dur, T > 0 ? T - t : Infinity));
    }
    if (dur < 400) continue;
    let ini = 0;
    if (it.tipo === 'video') {
      const livre = disponivel - dur;
      const pref = o.inicio != null ? o.inicio : livre * 0.3;
      ini = it.ini + Math.round(Math.max(0, Math.min(livre, pref)));
    }
    cortes.push({ o, it, ini, dur, comeco: t });
    t += dur;
  }
  return { cortes, total: t, porItemMs: per ? porItem * per : porItem, bpc: porItem };
}

// ---- itens ----
window.fotosPreparando = (id, feitas, total) => {
  if (id.startsWith('sl')) { if (feitas % 5 === 0 || feitas === total) anunciar('Preparando as fotos: ' + feitas + ' de ' + total + '.'); return; } if (mtEsperando === id && (feitas % 5 === 0 || feitas === total)) anunciar('Preparando as fotos: ' + feitas + ' de ' + total + '.'); };
window.fotosPreparadas = (id, json, erro) => {
  if (id.startsWith('sl')) { if (S && slEsperando === id) slFotosPreparadas(json, erro); return; }
  if (mtEsperando === id) mtEsperando = null;
  let lista = []; try { lista = JSON.parse(json); } catch (e) { /* nada */ }
  let ruins = 0;
  for (const o of lista) {
    const it = M.itens.find(i => i.preparando && i.origem === o.uri);
    if (!it) continue;
    it.preparando = false;
    if (o.erro || !o.caminho) { it.erro = true; ruins++; continue; }
    it.uri = o.caminho; it.largura = o.largura; it.altura = o.altura;
  }
  M.itens = M.itens.filter(i => !i.erro);
  if (telaAtual === 'montagem') desenharMontagem();
  anunciar(erro ? 'Não consegui preparar as fotos: ' + erro : 'Fotos prontas.' + (ruins ? ' ' + ruins + (ruins === 1 ? ' não abriu e saiu' : ' não abriram e saíram') + ' da lista.' : ''));
};
$('b-mt-fotos-app').onclick = () => {
  if (!fotos.length) { anunciar('Você ainda não tirou nem abriu fotos no app. Use Tirar fotos, ou escolha da galeria.'); return; }
  escolhendoPara = 'montagem'; abrirFotos();
};
/** Uma foto de "Minhas fotos" (com a edição que tem) entra no fim da lista da montagem e volta para ela. */
function fotoNaMontagem(f) {
  if (!A) return;
  const it = { id: novoId(), tipo: 'foto', uri: f.caminho, origem: f.caminho, nome: f.nome || '', largura: f.largura, altura: f.altura, preparando: true, desc: f.desc || '' };
  M.itens.push(it);
  const e = { uri: f.caminho }; if (f.edicao && temEdicao(f)) e.edicao = f.edicao;
  mtEsperando = 'fp' + (++mtPedido); A.prepararFotos(mtEsperando, JSON.stringify([e]));
  escolhendoPara = null;
  desenharMontagem(); mostrar('montagem', 'b-mt-fotos-app');
  anunciar('Foto posta na lista, que agora tem ' + M.itens.length + '. Preparando…');
}
function itensEscolhidosMt(lista) {
  const fotos = [];
  let videos = 0;
  for (const f of lista) {
    if (f.imagem) { const it = { id: novoId(), tipo: 'foto', uri: f.uri, origem: f.uri, nome: f.nome || '', largura: f.largura, altura: f.altura, preparando: true, desc: '' }; M.itens.push(it); fotos.push({ uri: f.uri }); }
    else if (f.temVideo) { videos++; M.itens.push({ id: novoId(), tipo: 'video', uri: f.uri, nome: f.nome || '', ini: 0, fim: f.duracao || 0, fonteDur: f.duracao || 0, largura: f.largura, altura: f.altura, temAudio: f.temAudio !== false, desc: '' }); }
  }
  if (!fotos.length && !videos) { anunciar('Nada escolhido.'); return; }
  if (fotos.length && A) { mtEsperando = 'fp' + (++mtPedido); A.prepararFotos(mtEsperando, JSON.stringify(fotos)); }
  desenharMontagem();
  anunciar((fotos.length ? (fotos.length === 1 ? '1 foto' : fotos.length + ' fotos') : '') + (fotos.length && videos ? ' e ' : '') + (videos ? (videos === 1 ? '1 vídeo' : videos + ' vídeos') : '') + ' na lista, que agora tem ' + M.itens.length + '.' + (fotos.length ? ' Preparando as fotos…' : ''));
}
function descreverItemMt(it) {
  if (it.desc) { anunciar(it.desc); return; }
  if (!A || it.preparando) { anunciar(it.preparando ? 'Ainda preparando esta foto.' : 'Sem descrição.'); return; }
  const id = 'mi' + (++pedidoDescricao), modo = CFG.descricao === 'ia' && CFG.chave ? 'ia' : 'rapido';
  esperando[id] = { tipo: 'mtItem', item: it.id, modo };
  anunciar(modo === 'ia' ? 'Descrevendo com IA…' : 'Olhando…');
  if (it.tipo === 'foto') A.descreverImagem(id, it.uri, modo, CFG.chave, CFG.modelo);
  else A.descreverMomento(id, it.uri, it.ini + Math.min(1500, (it.fim - it.ini) / 2), modo, CFG.chave, CFG.modelo);
}

// ---- música ----
let musicaPara = 'projeto';
function analisarMusicaMt() {
  if (!A || !A.batidas || !M.musica) return;
  M.musica.analisando = true; M.musica.erro = '';
  mtEsperando = 'mb' + (++mtPedido);
  esperandoBatidas[mtEsperando] = { para: 'montagem', uri: M.musica.uri };
  A.batidas(mtEsperando, M.musica.uri);
}
const esperandoBatidas = {};
window.batidasProgresso = (id, t) => { if (esperandoBatidas[id] && esperandoBatidas[id].para === 'montagem' && telaAtual === 'montagem') $('mt-musica').textContent = t; };
window.batidas = (id, json, erro) => {
  const e = esperandoBatidas[id]; delete esperandoBatidas[id];
  if (!e) return;
  let r = null; try { r = json ? JSON.parse(json) : null; } catch (x) { r = null; }
  if (e.para === 'projeto') {
    const p = projetos.find(x => x.id === e.projeto);
    if (!p || !p.musica || p.musica.uri !== e.uri) return;
    if (r) { Object.assign(p.musica, { batidas: r.batidas, periodo: r.periodo, bpm: r.bpm, animado: r.animado }); salvar(); if (P === p && telaAtual === 'projeto') desenharProjeto(); }
    return;
  }
  if (!M.musica || M.musica.uri !== e.uri) return;
  M.musica.analisando = false;
  if (!r) { M.musica.erro = erro || 'Não consegui ouvir as batidas: as trocas vão seguir o tempo do estilo.'; }
  else {
    Object.assign(M.musica, { batidas: r.batidas, periodo: r.periodo, bpm: r.bpm, animado: r.animado, duracao: M.musica.duracao || r.duracao });
    if ($('mt-comeco').value === 'animado') M.musica.ini = r.animado || 0;
  }
  if (telaAtual === 'montagem') { desenharMontagem(); anunciar(r ? ritmoTexto(M.musica) : M.musica.erro); }
};
function musicaEscolhidaMt(m) {
  pararOuvirMt();
  M.musica = { uri: m.uri, nome: m.nome, duracao: m.duracao, ini: 0 };
  $('mt-comeco').value = 'zero';
  desenharMontagem();
  anunciar('Música: ' + m.nome + '. Ouvindo as batidas…');
  analisarMusicaMt();
}
async function comecoMt() {
  const m = M.musica; if (!m) return;
  const v = $('mt-comeco').value;
  if (v === 'zero') m.ini = 0;
  else if (v === 'animado') { if (!m.batidas) { anunciar('Ainda ouvindo a música; o trecho animado aparece quando terminar.'); return; } m.ini = m.animado || 0; }
  else {
    const r = await perguntar('Em que segundo a música começa? Escreva minutos e segundos, como 1:05, ou só os segundos, como 40.', m.ini ? String(Math.round(m.ini / 1000)) : '', 'decimal');
    $('mt-comeco').focus();
    const ms = lerTempo(r);
    if (ms === null) { anunciar('Não entendi o tempo.'); return; }
    m.ini = Math.max(0, Math.min(ms, (m.duracao || ms + 1) - 5000));
  }
  // começar numa batida
  if (m.batidas && m.ini > 0) { const b = m.batidas.find(x => x >= m.ini - 150); if (b !== undefined) m.ini = b; }
  pararOuvirMt(); desenharMontagem();
  anunciar('A música começa em ' + falarTempo(m.ini) + '.');
}
function lerTempo(r) {
  if (r === null || r === undefined) return null;
  const x = /^\s*(?:(\d+)\s*[:.,h ]\s*)?(\d+(?:[.,]\d+)?)\s*$/.exec(r);
  if (!x) return null;
  return Math.round(((+x[1] || 0) * 60 + parseFloat(x[2].replace(',', '.'))) * 1000);
}
function pararOuvirMt() { if (mtOuvindo && A) { A.fecharTocador(); } mtOuvindo = false; $('b-mt-ouvir').textContent = 'Ouvir a música de onde ela vai começar'; }

// ---- montar ----
function montarMt() {
  if (!M.itens.length) { anunciar('Escolha as fotos e os vídeos primeiro.'); return; }
  if (M.itens.some(i => i.preparando)) { anunciar('Espere as fotos ficarem prontas.'); return; }
  if (M.musica && M.musica.analisando) { anunciar('Espere: ainda ouvindo as batidas da música.'); return; }
  pararOuvirMt();
  guardarOpcoesMt();
  const ia = $('mt-ia').value;
  if (ia !== 'nao' && CFG.chave && A && A.planejarMontagem) {
    const E = estiloAgora(), r = cortesMontagem(M.itens.map(it => ({ item: it })), E, musicaMt(), $('mt-duracao').value, $('mt-ritmo').value);
    const id = 'mp' + (++mtPedido);
    mtPlanejando = id;
    situacaoMt('A IA está olhando as ' + M.itens.length + ' fotos e vídeos. Leva de alguns segundos a um minuto.');
    desenharMontagem();
    A.planejarMontagem(id, JSON.stringify({
      itens: M.itens.map((it, k) => ({ n: k + 1, tipo: it.tipo, uri: it.uri, ini: it.ini || 0, fim: it.fim || 0, nome: it.nome, desc: it.desc || '', temAudio: it.temAudio !== false })),
      estilo: $('mt-estilo').value, estiloNome: E.nome, estiloDica: E.dica, ocasiao: $('mt-ocasiao').value, titulo: $('mt-titulo').value, frases: ia === 'sim',
      musica: M.musica ? M.musica.nome : '', trecho: r.porItemMs
    }), CFG.chave, CFG.modelo);
    return;
  }
  if (ia !== 'nao' && !CFG.chave) anunciar('Sem a chave do Gemini: montando sem IA.');
  construirMontagem(null);
}
window.montagemProgresso = (id, t) => { if (mtPlanejando === id) situacaoMt(t, false); };
window.montagemPlano = (id, json, erro) => {
  if (mtPlanejando !== id) return;
  mtPlanejando = null;
  let plano = null;
  if (!erro) { try { plano = JSON.parse(json); } catch (e) { erro = 'resposta estranha da IA'; } }
  if (erro) situacaoMt('A IA não conseguiu: ' + erro + ' Montando sem IA, na ordem da lista.');
  construirMontagem(plano);
};
function situacaoMt(t, falar) { const s = $('mt-situacao'); s.hidden = false; s.textContent = t; if (falar !== false) anunciar(t); }
function guardarOpcoesMt() {
  CFG.mtEstilo = $('mt-estilo').value; CFG.mtRitmo = $('mt-ritmo').value; CFG.mtDuracao = $('mt-duracao').value;
  CFG.mtFormato = $('mt-formato').value; CFG.mtSom = $('mt-som').value; CFG.mtIa = $('mt-ia').value;
  salvar();
}
function construirMontagem(plano) {
  const E = estiloAgora(), estilo = $('mt-estilo').value, som = $('mt-som').value, frases = $('mt-ia').value === 'sim';
  // ordem: a da IA (sem os descartados e com o que ela esqueceu no fim) ou a da lista
  let ordem = [], descartados = 0;
  if (plano && Array.isArray(plano.itens)) {
    const usados = new Set();
    for (const x of plano.itens) {
      const it = M.itens[(+x.n || 0) - 1];
      if (!it || usados.has(it)) continue;
      usados.add(it);
      if (x.descartar === true) { descartados++; continue; }
      if (x.desc && !it.desc) it.desc = String(x.desc);
      ordem.push({ item: it, inicio: it.tipo === 'video' && x.inicio_s != null && isFinite(+x.inicio_s) ? Math.max(0, +x.inicio_s * 1000) : null,
        fala: x.fala === true, legenda: frases ? String(x.legenda || '').trim() : '', desc: String(x.desc || '').trim() });
    }
    for (const it of M.itens) if (!usados.has(it)) ordem.push({ item: it });
    if (!ordem.length) { ordem = M.itens.map(it => ({ item: it })); descartados = 0; }
  } else ordem = M.itens.map(it => ({ item: it }));
  const titulo = ($('mt-titulo').value.trim() || (plano && frases ? String(plano.titulo || '').trim() : '')).slice(0, 80);
  const fraseFinal = plano && frases ? String(plano.frase_final || '').trim().slice(0, 80) : '';
  // itens com frase ficam mais tempo na tela, para dar tempo de ler
  if (titulo) ordem[0].minMs = 2600;
  for (const o of ordem) if (o.legenda) o.minMs = Math.max(o.minMs || 0, 2000);
  if (fraseFinal) ordem[ordem.length - 1].minMs = Math.max(ordem[ordem.length - 1].minMs || 0, 2800);

  const mus = musicaMt();
  const { cortes, total } = cortesMontagem(ordem, E, mus, $('mt-duracao').value, $('mt-ritmo').value);
  if (!cortes.length) { situacaoMt('Nenhum item serviu: os vídeos são curtos demais.'); return; }
  const comBatidas = !!(mus && mus.batidas);
  const tx = (texto, base, extra) => Object.assign({ texto: texto.slice(0, 120), posicao: 'base', tamanho: 'medio' }, base, extra);
  const clipes = cortes.map((x, i) => {
    const it = x.it, foto = it.tipo === 'foto', ultimo = i === cortes.length - 1;
    const c = { id: novoId(), uri: it.uri, nome: it.nome || '', ini: foto ? 0 : x.ini, fim: foto ? x.dur : x.ini + x.dur, fonteDur: foto ? x.dur : (it.fonteDur || it.fim),
      largura: it.largura || 0, altura: it.altura || 0, temAudio: !foto && it.temAudio !== false,
      volume: foto ? 100 : som === 'tirar' ? 0 : som === 'manter' ? 100 : (x.o.fala ? 100 : E.volVideo),
      textos: [], origem: 'montagem', quando: Date.now(), desc: x.o.desc || it.desc || '', efeitos: {} };
    if (foto) { c.imagem = true; c.movimento = E.movs[i % E.movs.length]; }
    if (E.filtro !== 'nenhum') c.efeitos.filtro = E.filtro;
    if (E.pulso && comBatidas && !x.o.fala) c.efeitos.pulsoLigado = true;
    if (i > 0 && E.durTrans > 0) { const tipo = E.trans[(i - 1) % E.trans.length]; if (tipo !== 'nenhuma') c.transicao = { tipo, dur: Math.min(E.durTrans, Math.round(x.dur / 2)) }; }
    if (x.o.fala && !foto && som !== 'tirar' && M.musica) c.abaixarMusica = true;
    if (i === 0 && E.entrada) c.efeitos.entrada = Math.min(E.entrada, Math.round(x.dur / 3));
    if (ultimo && E.saida) c.efeitos.saida = Math.min(E.saida, Math.round(x.dur / 2));
    if (i === 0 && titulo) c.textos.push(tx(titulo, E.titulo, { ini: 150, dur: Math.max(800, Math.min(x.dur - 300, 3500)), posicao: 'centro', tamanho: 'grande' }));
    else if (x.o.legenda && !(ultimo && fraseFinal)) c.textos.push(tx(x.o.legenda, E.texto, { ini: 120, dur: Math.max(600, x.dur - 250) }));
    if (ultimo && fraseFinal) c.textos.push(tx(fraseFinal, E.titulo, { ini: Math.max(0, x.dur - 2700), dur: 0, posicao: 'centro', tamanho: 'grande' }));
    return c;
  });

  let p = M.projeto ? projetos.find(x => x.id === M.projeto) : null;
  if (p) { P = p; lembrar(); }
  else { const d = new Date(); p = novoProjeto(titulo || 'Montagem de ' + d.getDate() + '/' + (d.getMonth() + 1)); P = p; }
  p.clipes = clipes;
  if (M.musica) {
    const m = M.musica;
    p.musica = { uri: m.uri, nome: m.nome, duracao: m.duracao, volume: +$('mt-vol-musica').value, ini: m.ini || 0, sumir: 2000, batidas: m.batidas, periodo: m.periodo, bpm: m.bpm, animado: m.animado };
  } else p.musica = null;
  p.formato = $('mt-formato').value;
  const resumoIA = plano && plano.resumo ? String(plano.resumo).trim() : '';
  const fala = clipes.filter(c => c.abaixarMusica).length;
  const resumo = 'Montagem no estilo ' + E.nome + ': ' + clipes.length + (clipes.length === 1 ? ' item' : ' itens') + ', ' + falarTempo(total)
    + (M.musica ? ', com ' + M.musica.nome + (M.musica.ini ? ' a partir de ' + falarTempo(M.musica.ini) : '') + (comBatidas ? ', trocando nas batidas' : '') : ', sem música') + '.'
    + (titulo ? ' Título: ' + titulo + '.' : '') + (fraseFinal ? ' No fim: ' + fraseFinal + '.' : '')
    + (fala ? ' ' + (fala === 1 ? 'Um vídeo tem fala: a música abaixa nele.' : fala + ' vídeos têm fala: a música abaixa neles.') : '')
    + (descartados ? ' A IA deixou de fora ' + descartados + (descartados === 1 ? ' item ruim' : ' itens ruins') + '.' : '')
    + (M.itens.length - descartados > clipes.length ? ' Não couberam ' + (M.itens.length - descartados - clipes.length) + ' itens no tamanho escolhido.' : '')
    + (resumoIA ? ' ' + resumoIA : '');
  p.montagem = { itens: M.itens.map(i => Object.assign({}, i)), musica: M.musica ? Object.assign({}, M.musica, { analisando: false }) : null,
    estilo, ritmo: $('mt-ritmo').value, duracao: $('mt-duracao').value, formato: p.formato, som, ia: $('mt-ia').value,
    ocasiao: $('mt-ocasiao').value, titulo: $('mt-titulo').value, comeco: $('mt-comeco').value, volMusica: +$('mt-vol-musica').value, resumo, quando: Date.now() };
  salvar();
  abrirProjeto(p, 'pr-montagem');
  anunciar('Pronto. ' + resumo + ' Use Tocar o projeto inteiro para ver e ouvir, ou abra cada clipe para mudar.');
}

// ---- botões da montagem ----
$('b-montagem-novo').onclick = () => abrirMontagem(null);
$('b-pr-montagem').onclick = () => {
  if (!P.clipes.length && !(P.montagem && P.montagem.itens)) { anunciar('O projeto ainda não tem clipes. Use a Montagem rápida do início para escolher fotos e vídeos.'); return; }
  abrirMontagem(P);
};
$('b-mt-escolher').onclick = () => { if (A) A.escolherMontagem(); };
let confirmaLimparMt = 0;
$('b-mt-limpar').onclick = () => {
  if (Date.now() - confirmaLimparMt > 6000) { confirmaLimparMt = Date.now(); anunciar('Toque de novo para tirar todos da lista. Os arquivos continuam na galeria.'); return; }
  confirmaLimparMt = 0; M.itens = []; desenharMontagem(); anunciar('Lista vazia.'); $('b-mt-escolher').focus();
};
$('b-mt-musica').onclick = () => { musicaPara = 'montagem'; if (A) A.escolherMusica(); };
$('b-mt-sem-musica').onclick = () => { pararOuvirMt(); M.musica = null; desenharMontagem(); anunciar('Sem música.'); };
$('b-mt-ouvir').onclick = () => {
  if (!A || !M.musica) return;
  if (mtOuvindo) { pararOuvirMt(); return; }
  A.abrirTocador(M.musica.uri, M.musica.ini || 0, 0, +$('mt-vol-musica').value / 100); A.tocar();
  mtOuvindo = true; $('b-mt-ouvir').textContent = 'Parar a música';
};
$('mt-comeco').onchange = comecoMt;
$('mt-vol-musica').onchange = () => { if (mtOuvindo && A) A.volumeTocador(+$('mt-vol-musica').value / 100); };
$('mt-estilo').onchange = () => {
  const E = estiloAgora();
  if (M.musica) $('mt-vol-musica').value = String(E.volMusica);
  desenharMontagem(); anunciar(E.nome + ': ' + E.dica + '. ' + $('mt-previsao').textContent);
};
for (const id of ['mt-ritmo', 'mt-duracao']) $(id).onchange = () => { desenharMontagem(); anunciar($('mt-previsao').textContent); };
$('mt-ia').onchange = () => { if ($('mt-ia').value !== 'nao' && !CFG.chave) anunciar('Falta a chave do Gemini em Configurações. Sem ela, a montagem é feita sem IA.'); desenharMontagem(); };
$('b-mt-montar').onclick = montarMt;
$('b-voltar-montagem').onclick = () => {
  if (mtPlanejando) { mtPlanejando = null; anunciar('Montagem cancelada.'); }
  pararOuvirMt();
  const p = M.projeto && projetos.find(x => x.id === M.projeto);
  if (p) abrirProjeto(p, 'b-pr-montagem'); else { desenharInicio(); mostrar('inicio', 'b-montagem-novo'); }
};
$('b-musica-ini').onclick = async () => {
  if (!P.musica) return;
  const r = await perguntar('Em que segundo a música começa? Escreva minutos e segundos, como 1:05, ou só os segundos. Zero é o começo.', P.musica.ini ? String(Math.round(P.musica.ini / 1000)) : '0', 'decimal');
  $('b-musica-ini').focus();
  const ms = lerTempo(r);
  if (ms === null) { if (r !== null) anunciar('Não entendi o tempo.'); return; }
  lembrar(); P.musica.ini = Math.max(0, Math.min(ms, (P.musica.duracao || ms + 1) - 1000));
  if (P.musica.batidas && P.musica.ini > 0) { const b = P.musica.batidas.find(x => x >= P.musica.ini - 150); if (b !== undefined) P.musica.ini = b; }
  salvar(); desenharProjeto(); anunciar('A música começa em ' + falarTempo(P.musica.ini) + '.');
};
