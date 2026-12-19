'use strict';
// ---------- gravar ----------
let gravando = false, pausado = false, cameraAberta = false, destinoGravacao = null, ultimoGuia = null, ultimaFalaGuia = '', ultimaVibra = 0, problemaAntes = false;
let modoCamera = 'video';
function abrirGravacao(projeto, modo) {
  destinoGravacao = projeto;
  modoCamera = modo === 'foto' || modo === 'webcam' ? modo : 'video';
  desenharModo();
  if (modoCamera === 'webcam') abrirWebcam();
  prepararPainel('gravar');
  mostrar('gravar');
  $('gr-situacao').textContent = 'Abrindo a câmera…';
  $('gr-alvo').value = CFG.alvo; $('gr-guia').value = CFG.guiaGravando;
  $('b-trocar-camera').textContent = CFG.frente ? 'Usar a câmera de trás' : 'Usar a câmera da frente';
  $('b-gravar').textContent = textoBotaoGravar(); $('b-pausar').hidden = true;
  if (!A) return;
  if (!A.temPermissoes()) { A.pedirPermissoes(); return; }
  abrirCam(CFG.frente, CFG.qualidade);
}
window.permissoesRespondidas = ok => {
  if (cam() === 'live') {
    if (ok) abrirCam(CFG.frente, '720');
    else situacaoLive('Sem permissão de câmera e microfone não dá para fazer live.');
    return;
  }
  if (cam() !== 'gravar') return;
  if (ok) abrirCam(CFG.frente, CFG.qualidade);
  else { $('gr-situacao').textContent = 'Sem permissão de câmera e microfone não dá para gravar.'; anunciar('Sem permissão de câmera e microfone não dá para gravar.'); }
};
window.cameraPronta = erro => {
  cameraAberta = !erro;
  if (!erro) setTimeout(montarAjustes, 300);
  if (calarCamera && !erro) { calarCamera = false; return; }
  calarCamera = false;
  const t = erro || ('Câmera ' + (CFG.frente ? 'da frente' : 'de trás') + ' pronta.');
  $(cam() === 'live' ? 'lv-situacao' : 'gr-situacao').textContent = t; anunciar(t);
};
window.semGuia = () => anunciar('Este celular não consegue gravar e analisar a imagem ao mesmo tempo. Vai gravar sem guia de enquadramento.');
function fecharCamera() {
  if (gravando) return false;
  if (A) A.fecharCamera();
  cameraAberta = false; ultimoGuia = null;
  return true;
}
function guiaTexto(g) {
  const problemas = [];
  let tipo = 'bom';
  if (g.deitado) { problemas.push('Celular deitado, apontando para o chão ou para o teto'); tipo = 'torto'; }
  else if (Math.abs(g.desvio) > 9) { problemas.push('Celular torto, endireite'); tipo = 'torto'; }
  if (g.luz < 35) { problemas.push('Muito escuro'); if (tipo === 'bom') tipo = 'escuro'; }
  else if (g.luz > 232) { problemas.push('Claro demais'); }
  if ((cam() === 'live' ? $('lv-alvo') : $('gr-alvo')).value === 'pessoas') {
    if (!g.rostos) { problemas.push('Nenhum rosto na imagem'); tipo = 'semrosto'; }
    else {
      const quem = g.rostos > 1 ? g.rostos + ' rostos. O maior' : 'Rosto';
      const partes = [];
      if (g.x < 0.33) partes.push(g.frente ? 'você está mais para a sua direita: vá um pouco para a sua esquerda' : 'está à esquerda da imagem: vire o celular um pouco para a esquerda');
      else if (g.x > 0.67) partes.push(g.frente ? 'você está mais para a sua esquerda: vá um pouco para a sua direita' : 'está à direita da imagem: vire o celular um pouco para a direita');
      if (g.y < 0.22) partes.push(g.frente ? 'muito em cima: levante um pouco o celular' : 'muito em cima: incline o celular para cima');
      else if (g.y > 0.72) partes.push(g.frente ? 'muito embaixo: abaixe um pouco o celular' : 'muito embaixo: incline o celular para baixo');
      if (g.tamanho > 0.55) partes.push('muito perto: afaste o celular');
      else if (g.tamanho < 0.1) partes.push('longe: chegue mais perto');
      if (partes.length) { problemas.push(quem + ' ' + partes.join('; ')); if (tipo === 'bom') tipo = 'fora'; }
      else problemas.unshift(quem + ' no centro' + (g.sorriso > 0.7 ? ', sorrindo' : ''));
    }
  }
  if (!problemas.length) problemas.push('Enquadramento bom');
  return { texto: problemas.join('. ') + '.', tipo };
}
const VIBRAR = { semrosto: '0,550', fora: '0,120,120,120', escuro: '0,70,70,70,70,70', torto: '0,280,160,280', bom: '0,35' };
/** Na tela de ajustes o guia fica calado (sem bipes nem fala), a não ser gravando ou ao vivo. */
const guiaCalado = () => telaAtual === 'ajustes' && !gravando && !liveNoAr && !liveComecando;
window.guia = g => {
  g.em = Date.now();
  ultimoGuia = g;
  desenharGuia(g);
  if (guiaCalado()) return;
  if (cam() === 'live') return guiaLive(g);
  if (cam() !== 'gravar') return;
  const { texto, tipo } = guiaTexto(g);
  const agora = Date.now();
  if ((g.gravando || (g.webcam && wcConectada)) && !pausado) {
    const modo = $('gr-guia').value;
    if (modo === 'vibracao' || modo === 'bipes') avisoDurante(tipo, modo, 3000);
    else if (modo === 'falado' && texto !== ultimaFalaGuia && agora - ultimaVibra > 3000) {
      anunciar(texto); ultimaFalaGuia = texto; ultimaVibra = agora;
    }
    return;
  }
  if (CFG.guiaAntes === 'falado' && texto !== ultimaFalaGuia && agora - ultimoAnuncio > 2500) {
    $('gr-situacao').textContent = texto;
    anunciar(texto); ultimaFalaGuia = texto;
  }
};
let contagem = null;
function textoBotaoGravar() { return modoCamera === 'foto' ? 'Tirar foto' : 'Começar a gravar'; }
function botaoGravar() {
  if (!A || modoCamera === 'webcam') return;
  if (contagem) { clearInterval(contagem); contagem = null; $('b-gravar').textContent = textoBotaoGravar(); anunciar('Temporizador cancelado.'); return; }
  if (!gravando && +CFG.camera.temporizador > 0) {
    if (!cameraAberta) { anunciar('A câmera ainda não está pronta.'); return; }
    let falta = +CFG.camera.temporizador;
    $('b-gravar').textContent = 'Cancelar o temporizador';
    anunciar((modoCamera === 'foto' ? 'Foto em ' : 'Gravando em ') + falta + ' segundos.');
    contagem = setInterval(() => {
      falta--;
      if (falta > 0) { if (falta <= 3) anunciar(String(falta)); A.vibrar('0,60'); return; }
      clearInterval(contagem); contagem = null;
      $('b-gravar').textContent = textoBotaoGravar();
      if (modoCamera === 'foto') tirarFoto(); else comecarAGravar();
    }, 1000);
    return;
  }
  if (modoCamera === 'foto') { tirarFoto(); return; }
  if (!gravando) comecarAGravar();
  else {
    A.pararGravacao();
    anunciar('Parando…');
  }
}
function comecarAGravar() {
  {
    if (!cameraAberta) { anunciar('A câmera ainda não está pronta.'); return; }
    const erro = A.gravar();
    if (erro) { anunciar(erro); return; }
    gravando = true; pausado = false;
    A.manterTela(true);
    $('b-gravar').textContent = 'Parar e guardar'; $('b-pausar').hidden = false; $('b-pausar').textContent = 'Pausar';
    $('b-trocar-camera').disabled = true;
    for (const id of ['aj-estabilizacao', 'aj-sessenta', 'aj-espelhar']) $(id).disabled = true;
  }
}
window.gravacaoComecou = () => { $('gr-situacao').textContent = 'Gravando.'; anunciar('Gravando.'); };
window.gravacaoTerminou = json => {
  gravando = false; pausado = false;
  if (A) A.manterTela(false);
  $('b-gravar').textContent = 'Começar a gravar'; $('b-pausar').hidden = true; $('b-trocar-camera').disabled = false;
  for (const id of ['aj-estabilizacao', 'aj-sessenta', 'aj-espelhar']) $(id).disabled = false;
  let o; try { o = JSON.parse(json); } catch (e) { o = { erro: 'Resposta estranha da câmera.' }; }
  const bloqueio = !!o.bloqueio;
  if (!o.uri) { anunciar('A gravação falhou. ' + (o.erro || '')); $('gr-situacao').textContent = 'A gravação falhou. ' + (o.erro || ''); return; }
  let p = destinoGravacao && projetos.includes(destinoGravacao) ? destinoGravacao : null;
  if (!p) { p = novoProjeto(); destinoGravacao = p; }
  P = p; lembrar();
  p.clipes.push(clipeDe(o, 'gravado')); salvar();
  const t = (bloqueio ? 'A tela bloqueou, então a gravação parou e a câmera desligou. ' : '') + 'Guardado: clipe ' + p.clipes.length + ', de ' + falarTempo(o.duracao) + ', no projeto ' + p.nome + '.' + (o.erro ? ' Aviso da câmera: ' + o.erro : '') + ' Pode gravar outro, ou voltar para editar.';
  $('gr-situacao').textContent = t; anunciar(t);
};
function botaoPausar() {
  if (!gravando || !A) return;
  if (!pausado) { A.pausarGravacao(); pausado = true; $('b-pausar').textContent = 'Continuar'; anunciar('Pausado. O que vier depois continua no mesmo clipe.'); }
  else { A.continuarGravacao(); pausado = false; $('b-pausar').textContent = 'Pausar'; anunciar('Gravando de novo.'); }
}
function sairDaGravacao() {
  if (gravando) { anunciar('Pare a gravação antes de sair.'); return; }
  if (contagem) { clearInterval(contagem); contagem = null; }
  luzTela(false);
  fecharCamera();
  if (modoCamera === 'webcam') { fecharWebcam(); modoCamera = 'video'; desenharModo(); desenharInicio(); mostrar('inicio', 'b-webcam-novo'); return; }
  if (modoCamera === 'foto' && !destinoGravacao) { if (fotosDaVez) { abrirFotos(); return; } desenharInicio(); mostrar('inicio', 'b-fotos-novo'); return; }
  if (destinoGravacao && destinoGravacao.clipes.length) abrirProjeto(destinoGravacao);
  else { if (destinoGravacao && !destinoGravacao.clipes.length) { projetos = projetos.filter(x => x !== destinoGravacao); salvar(); } desenharInicio(); mostrar('inicio', 'b-gravar-novo'); }
}

// ---------- arquivos ----------
let destinoArquivos = null;
window.arquivosEscolhidos = (tipo, json) => {
  let lista; try { lista = JSON.parse(json); } catch (e) { lista = []; }
  if (tipo === 'foto') { const para = fotoPara; fotoPara = 'ia';
    if (para === 'projeto') { const o = lista[0]; if (o && o.imagem && P) fotoNoProjeto(P, { caminho: o.uri, nome: o.nome, edicao: {}, desc: '' }); else anunciar('Nenhuma foto escolhida.'); return; }
    if (para === 'editar') fotoDaGaleria(lista[0]); else fotoEscolhida(lista[0]); return; }
  if (tipo === 'fundo') {
    if (!lista.length || !P) { anunciar('Nada escolhido.'); return; }
    const f = lista[0];
    if (f.imagem) usarFundo({ tipo: 'imagem', arquivo: f.uri, nome: f.nome, origem: 'galeria' });
    else if (f.temVideo) usarFundo({ tipo: 'video', arquivo: f.uri, nome: f.nome, origem: 'galeria', duracao: f.duracao });
    else anunciar('Esse arquivo não é foto nem vídeo.');
    return;
  }
  if (tipo === 'montagem') { itensEscolhidosMt(lista); return; }
  if (tipo === 'slides') { if (albumEscolhendo) { fotosParaAlbum(lista); return; } if (S) slFotosEscolhidas(lista); return; }
  if (tipo === 'audio') {
    const a = lista[0];
    const paraAudio = audioPara; audioPara = 'slides';
    if (paraAudio === 'faixa') { audioDaFaixa(a || null); return; }
    if (!a) { anunciar('Nenhum áudio escolhido.'); return; }
    if (paraAudio === 'estudio') {
      estudioUsarFonte({ uri: a.uri, nome: a.nome, duracao: a.duracao || 0, ini: 0, fim: a.duracao || 0, volume: 100, galeria: a.uri });
      return;
    }
    if (!S) { anunciar('Nenhum áudio escolhido.'); return; }
    slUsarAudio({ uri: a.uri, nome: a.nome, duracao: a.duracao || 0, ini: 0, fim: a.duracao || 0, volume: 100, galeria: a.uri });
    anunciar('Narração: ' + a.nome + ', ' + falarTempo(a.duracao || 0) + '.');
    return;
  }
  if (tipo === 'somDoVideo') { const v = lista[0]; if (!v) { anunciar('Nenhum vídeo escolhido.'); if (telaAtual === 'som') desenharSom('Nenhum vídeo escolhido.'); return; } tirarSom(v); return; }
  if (tipo === 'musica') {
    const para = musicaPara; musicaPara = 'projeto';
    if (!lista.length) return;
    if (para === 'montagem') { musicaEscolhidaMt(lista[0]); return; }
    if (!P) return;
    const m = lista[0]; lembrar();
    P.musica = { uri: m.uri, nome: m.nome, duracao: m.duracao, volume: P.musica ? P.musica.volume : 30, ini: 0 };
    salvar(); desenharProjeto(); anunciar('Música: ' + m.nome + '.');
    // as batidas servem para o zoom no ritmo e os textos que pulsam
    if (A && A.batidas) { const id = 'pb' + Date.now(); esperandoBatidas[id] = { para: 'projeto', projeto: P.id, uri: m.uri }; A.batidas(id, m.uri); }
    return;
  }
  const videos = lista.filter(v => v.temVideo);
  if (!videos.length) { if (lista.length) anunciar('Esse arquivo não tem imagem de vídeo.'); else anunciar('Nenhum vídeo escolhido.'); return; }
  let p = destinoArquivos && projetos.includes(destinoArquivos) ? destinoArquivos : null;
  if (!p) p = novoProjeto(videos[0].nome ? videos[0].nome.replace(/\.[^.]+$/, '') : null);
  P = p; lembrar();
  for (const v of videos) p.clipes.push(clipeDe(v, 'galeria'));
  salvar();
  abrirProjeto(p);
  anunciar((videos.length === 1 ? '1 vídeo trazido' : videos.length + ' vídeos trazidos') + ' para o projeto ' + p.nome + '.');
};
window.videoRecebido = json => { destinoArquivos = null; window.arquivosEscolhidos('video', json); };

// ---------- efeitos ----------
const vezes = v => String(v).replace('.', ',') + (v >= 2 ? ' vezes' : ' vez');
const segundos = ms => String(ms / 1000).replace('.', ',') + (ms === 1000 ? ' segundo' : ' segundos');
const NOMES_FILTRO = { pb: 'preto e branco', sepia: 'sépia', quente: 'filtro quente', frio: 'filtro frio', vivo: 'cores vivas', suave: 'cores suaves', noite: 'filtro noite' };
const NOMES_TRANSICAO = { misturar: 'misturando', esquerda: 'deslizando para a esquerda', direita: 'deslizando para a direita', cima: 'deslizando para cima', baixo: 'deslizando para baixo', zoom: 'de zoom', giro: 'de giro', flash: 'de clarão' };
const NOMES_ANIMACAO = { aparecer: 'aparecendo devagar', subir: 'subindo', crescer: 'saltando', digitar: 'digitando', batida: 'pulsando na batida' };
const NOMES_ACESSORIO = { 'papai-noel': 'touca de Papai Noel', chifres: 'chifres de rena', coroa: 'coroa', oculos: 'óculos escuros' };
function resumoEfeitos(c) {
  const ef = c.efeitos || {}, r = [];
  if (ef.filtro && ef.filtro !== 'nenhum') r.push(NOMES_FILTRO[ef.filtro]);
  if (ef.mascara && ef.mascara !== 'nenhuma') r.push('máscara de ' + ef.mascara);
  if (ef.acessorio && ef.acessorio !== 'nenhum') r.push(NOMES_ACESSORIO[ef.acessorio]);
  if (ef.brilho) r.push('brilho ' + (ef.brilho > 0 ? 'mais ' : 'menos ') + Math.abs(ef.brilho));
  if (ef.contraste) r.push('contraste ' + (ef.contraste > 0 ? 'mais ' : 'menos ') + Math.abs(ef.contraste));
  if (ef.zoom && ef.zoom > 100) r.push('zoom de ' + vezes(ef.zoom / 100));
  if (ef.velocidade && ef.velocidade !== 1) r.push('velocidade ' + vezes(ef.velocidade));
  if (ef.entrada) r.push('entrada de ' + segundos(ef.entrada));
  if (ef.saida) r.push('saída de ' + segundos(ef.saida));
  if (P && P.fundo && c.fundo === false) r.push('sem trocar o fundo');
  if (ef.pulsoLigado) r.push('zoom no ritmo');
  if (c.transicao && c.transicao.tipo !== 'nenhuma') r.push('transição ' + NOMES_TRANSICAO[c.transicao.tipo]);
  if (c.abaixarMusica) r.push('música mais baixa');
  return r.join(', ');
}
function opcoesMaisMenos(sel) {
  sel.textContent = '';
  for (let v = 50; v >= -50; v -= 10) {
    const o = document.createElement('option'); o.value = v;
    o.textContent = v === 0 ? 'Normal' : (v > 0 ? 'Mais ' : 'Menos ') + Math.abs(v); sel.appendChild(o);
  }
}
function opcoesFade(sel) {
  sel.textContent = '';
  for (const [v, t] of [[0, 'Nenhuma, corte direto'], [500, 'Meio segundo'], [1000, '1 segundo'], [2000, '2 segundos'], [3000, '3 segundos']]) {
    const o = document.createElement('option'); o.value = v; o.textContent = t; sel.appendChild(o);
  }
}
opcoesMaisMenos($('cl-brilho')); opcoesMaisMenos($('cl-contraste'));
opcoesFade($('cl-entrada')); opcoesFade($('cl-saida'));
function mudarEfeito(nome, valor, frase) {
  const c = C(); lembrar();
  c.efeitos = Object.assign({}, c.efeitos || {});
  c.efeitos[nome] = valor;
  salvar();
  if (nome === 'velocidade' && A) A.velocidadeTocador(valor);
  desenharClipe();
  anunciar(frase);
}

// ---------- fundo ----------
function textoFundo(f) {
  if (!f) return 'Sem troca de fundo.';
  if (f.tipo === 'desfocar') return 'Fundo: o real, desfocado.';
  if (f.tipo === 'cor') return 'Fundo: cor lisa, ' + f.nomeCor + '.';
  const tipo = f.tipo === 'video' ? 'vídeo' : 'foto';
  const de = f.origem === 'galeria' ? 'da galeria' : f.origem === 'ia' ? 'criada pela IA' : 'do ' + f.fonte + (f.autor ? ', de ' + f.autor : '');
  return 'Fundo: ' + tipo + ' ' + de + '.' + (f.desc ? ' ' + f.desc : '');
}
function usarFundo(f) {
  lembrar(); P.fundo = f; salvar(); desenharProjeto();
  const t = textoFundo(f) + ' Vale para todos os clipes; dá para desligar em cada clipe.';
  $('fu-atual').textContent = textoFundo(f);
  situacaoFundo(t);
  if ((f.tipo === 'imagem' || f.tipo === 'video') && !f.desc && CFG.descricao === 'ia' && CFG.chave) setTimeout(() => { if (P && P.fundo === f) descreverFundo(); }, 1500);
}
function situacaoFundo(t, focar) {
  const s = $('fu-situacao'); s.textContent = t; s.hidden = false;
  if (telaAtual === 'fundo' && focar) s.focus();
  anunciar(t);
}
let pedidoFundo = 0, buscaAtual = null, resultadosFundo = [];
function descreverFundo() {
  if (!A || !P || !P.fundo) return;
  const id = 'f' + (++pedidoFundo);
  const modo = CFG.descricao === 'ia' && CFG.chave ? 'ia' : 'rapido';
  esperando[id] = { tipo: 'fundo', projeto: P.id, arquivo: P.fundo.arquivo, modo };
  anunciar(modo === 'ia' ? 'Descrevendo o fundo com IA…' : 'Olhando o fundo…');
  if (P.fundo.tipo === 'video') A.descreverMomento(id, P.fundo.arquivo, 1000, modo, CFG.chave, CFG.modelo);
  else A.descreverImagem(id, P.fundo.arquivo, modo, CFG.chave, CFG.modelo);
}
function abrirFundo() {
  $('fu-atual').textContent = textoFundo(P.fundo);
  $('fu-fonte').value = CFG.fonteFundo;
  $('fu-situacao').hidden = true;
  mostrar('fundo');
}
function buscarFundos() {
  const termo = $('fu-termo').value.trim();
  if (!termo) { anunciar('Escreva o que procurar.'); $('fu-termo').focus(); return; }
  const fonte = $('fu-fonte').value, tipo = $('fu-tipo').value;
  const chave = fonte === 'pexels' ? CFG.pexels : CFG.pixabay;
  if (!chave) { situacaoFundo('Falta a chave do ' + (fonte === 'pexels' ? 'Pexels' : 'Pixabay') + '. Ponha em Configurações; lá explica onde pegar, é grátis.', true); return; }
  if (!A) return;
  const id = 'b' + (++pedidoFundo); buscaAtual = id;
  $('fu-resultados').textContent = ''; $('fu-creditos').hidden = true;
  const descrever = !!CFG.chave;
  situacaoFundo('Buscando ' + termo + ' no ' + (fonte === 'pexels' ? 'Pexels' : 'Pixabay') + (descrever ? '. A IA vai descrever cada resultado, leva uns segundos.' : '.'));
  A.buscarFundos(id, fonte, tipo, termo, chave, CFG.chave, CFG.modelo, descrever);
}
window.fundoProgresso = (id, t) => { if (id === buscaAtual || esperandoFundo[id]) anunciar(t); };
window.fundosEncontrados = (id, json, erro) => {
  if (id !== buscaAtual) return;
  buscaAtual = null;
  try { resultadosFundo = JSON.parse(json); } catch (e) { resultadosFundo = []; }
  const l = $('fu-resultados'); l.textContent = '';
  resultadosFundo.forEach((r, i) => {
    const b = document.createElement('button');
    const tipo = r.tipo === 'video' ? 'Vídeo' + (r.duracao ? ' de ' + falarTempo(r.duracao * 1000) : '') : 'Foto';
    const forma = r.largura && r.altura ? (r.altura > r.largura * 1.1 ? ', em pé' : r.largura > r.altura * 1.1 ? ', deitado' : ', quadrado') : '';
    const desc = r.desc || (r.etiquetas ? 'Etiquetas: ' + r.etiquetas : 'Sem descrição');
    b.textContent = (i + 1) + '. ' + desc + ' ' + tipo + forma + (r.autor ? ', de ' + r.autor : '') + ', ' + r.fonte + '. Usar este fundo.';
    b.onclick = () => baixarFundo(r);
    l.appendChild(b);
  });
  if (resultadosFundo.length) {
    const fontes = resultadosFundo[0].fonte;
    $('fu-creditos').textContent = fontes === 'Pexels' ? 'Fotos e vídeos fornecidos pelo Pexels.' : 'Imagens e vídeos do Pixabay.';
    $('fu-creditos').hidden = false;
    anunciar((resultadosFundo.length === 1 ? '1 resultado' : resultadosFundo.length + ' resultados') + '.' + (erro ? ' ' + erro : ''));
    setTimeout(() => l.firstChild && l.firstChild.focus(), 400);
  } else situacaoFundo(erro || 'Nada encontrado.', true);
};
const esperandoFundo = {};
function baixarFundo(r) {
  if (!A) return;
  const id = 'x' + (++pedidoFundo);
  esperandoFundo[id] = { tipo: r.tipo === 'video' ? 'video' : 'imagem', origem: 'busca', fonte: r.fonte, autor: r.autor || '', pagina: r.pagina || '', desc: r.desc || '', duracao: (r.duracao || 0) * 1000 };
  situacaoFundo('Baixando o fundo escolhido…');
  A.baixarFundo(id, r.arquivo, r.tipo === 'video' ? 'video' : 'foto');
}
function gerarFundo() {
  const pedido = $('fu-pedido').value.trim();
  if (!pedido) { anunciar('Descreva o fundo que você quer.'); $('fu-pedido').focus(); return; }
  if (!CFG.chave) { situacaoFundo('Falta a chave do Gemini. Ponha em Configurações.', true); return; }
  if (!A) return;
  const id = 'g' + (++pedidoFundo);
  esperandoFundo[id] = { tipo: 'imagem', origem: 'ia', fonte: 'Gemini', pedido };
  A.gerarFundo(id, pedido, $('fu-proporcao').value, CFG.chave, CFG.modeloImagem);
}
window.fundoBaixado = (id, caminho, erro) => {
  const e = esperandoFundo[id]; delete esperandoFundo[id];
  if (!e) return;
  if (erro) { situacaoFundo(erro, true); return; }
  const nome = caminho.split('/').pop();
  const f = { tipo: e.tipo, arquivo: caminho, nome, origem: e.origem, fonte: e.fonte, autor: e.autor || '', pagina: e.pagina || '', desc: e.desc || '' };
  if (!P) return;
  usarFundo(f);
};

// ---------- bipes ----------
let ctxSom = null, foneLigado = false;
function som() {
  if (!ctxSom) { try { ctxSom = new (window.AudioContext || window.webkitAudioContext)(); } catch (e) { return null; } }
  if (ctxSom.state === 'suspended') ctxSom.resume();
  return ctxSom;
}
document.addEventListener('click', () => som(), { once: true });
const VOL_BIPE = { baixo: 0.1, medio: 0.25, alto: 0.55 };
/** freq em Hz, dur em ms, quando em s, pan de -1 (esquerda) a 1 (direita) */
function tom(freq, dur, quando = 0, pan = 0, tipo = 'sine') {
  const c = som(); if (!c) return;
  const t0 = c.currentTime + quando + 0.01, t1 = t0 + dur / 1000;
  const v = VOL_BIPE[CFG.volumeBipes] || 0.25;
  const o = c.createOscillator(), g = c.createGain();
  o.type = tipo; o.frequency.value = freq;
  g.gain.setValueAtTime(0, t0); g.gain.linearRampToValueAtTime(tipo === 'square' ? v * 0.5 : v, t0 + 0.008);
  g.gain.setValueAtTime(tipo === 'square' ? v * 0.5 : v, Math.max(t0 + 0.009, t1 - 0.02)); g.gain.linearRampToValueAtTime(0, t1);
  o.connect(g);
  if (c.createStereoPanner) { const p = c.createStereoPanner(); p.pan.value = pan; g.connect(p); p.connect(c.destination); } else g.connect(c.destination);
  o.start(t0); o.stop(t1 + 0.02);
}
// os mesmos avisos que a vibração dava, em som
const BIPES = {
  semrosto: [[330, 300, 0], [247, 380, 0.34]],
  fora: [[880, 80, 0], [880, 80, 0.16]],
  escuro: [[392, 60, 0], [392, 60, 0.12], [392, 60, 0.24]],
  torto: [[660, 170, 0], [550, 170, 0.25]],
  bom: [[988, 70, 0], [1319, 110, 0.09]]
};
function alerta(tipo) { for (const [f, d, q] of BIPES[tipo] || []) tom(f, d, q); }
/** aviso durante a gravação ou a live, no modo escolhido */
function avisoDurante(tipo, modo, espera) {
  const agora = Date.now();
  // com fone e bipes de direção, a posição já vai pelos bipes de direção
  if (modo === 'bipes' && direcaoAtiva() && (tipo === 'fora' || tipo === 'semrosto')) { problemaAntes = true; return; }
  if (tipo !== 'bom' && agora - ultimaVibra > espera) {
    if (modo === 'bipes') alerta(tipo); else if (A) A.vibrar(VIBRAR[tipo]);
    ultimaVibra = agora; problemaAntes = true;
  } else if (tipo === 'bom' && problemaAntes) {
    if (modo === 'bipes') { if (!direcaoAtiva()) alerta('bom'); } else if (A) A.vibrar(VIBRAR.bom);
    problemaAntes = false;
  }
}
// bipes de direção: o som vem do lado para onde ir (câmera da frente: você; de trás: virar o celular);
// mais agudo = subir, mais grave = descer; rápido e áspero = saindo do quadro; duas notas subindo = no centro
function direcaoAtiva() {
  if (!foneLigado || CFG.bipesDirecao !== 'sim' || CFG.alvo !== 'pessoas' || guiaCalado()) return false;
  if (cam() === 'gravar') return cameraAberta && !pausado;
  if (cam() === 'live') return cameraAberta || liveNoAr;
  return false;
}
const direcao = { ultimo: 0, centrado: false, semRosto: 0 };
function bipeDirecao(g) {
  const dx = g.x - 0.5;
  const borda = g.x < 0.12 || g.x > 0.88 || g.y < 0.1 || g.y > 0.9;
  const pan = Math.max(-1, Math.min(1, dx * 2.4));
  const freq = 660 * Math.pow(2, Math.max(-1, Math.min(1, (0.47 - g.y) * 2.2)));
  tom(freq, borda ? 45 : 70, 0, pan, borda ? 'square' : 'sine');
  return borda;
}
setInterval(() => {
  if (!direcaoAtiva()) { direcao.centrado = false; return; }
  const g = ultimoGuia, agora = Date.now();
  if (!g || !g.em || agora - g.em > 2000) return;
  if (!g.rostos) {
    direcao.centrado = false;
    if (agora - direcao.semRosto > 2500) { direcao.semRosto = agora; alerta('semrosto'); }
    return;
  }
  const centro = g.x >= 0.33 && g.x <= 0.67 && g.y >= 0.22 && g.y <= 0.72;
  if (centro) { if (!direcao.centrado) { direcao.centrado = true; alerta('bom'); } return; }
  direcao.centrado = false;
  const borda = g.x < 0.12 || g.x > 0.88 || g.y < 0.1 || g.y > 0.9;
  if (agora - direcao.ultimo < (borda ? 260 : 650)) return;
  direcao.ultimo = agora;
  bipeDirecao(g);
}, 50);
function exemploBipe(v) {
  const ex = { esquerda: { x: 0.15, y: 0.47 }, direita: { x: 0.85, y: 0.47 }, subir: { x: 0.5, y: 0.12 }, descer: { x: 0.5, y: 0.85 }, borda: { x: 0.95, y: 0.47 } }[v];
  if (ex) { const n = v === 'borda' ? 6 : 3; for (let i = 0; i < n; i++) setTimeout(() => bipeDirecao(ex), i * (v === 'borda' ? 260 : 650)); return; }
  alerta(v === 'centro' ? 'bom' : v);
}
function textoFone() {
  return foneLigado
    ? 'Fone conectado: bipes e fala só no fone.' + (CFG.bipesDirecao === 'sim' ? ' Bipes de direção ligados.' : '')
    : 'Sem fone: os bipes saem no alto-falante e entram no vídeo. Os bipes de direção só tocam com fone.';
}
window.foneMudou = sim => {
  const mudou = sim !== foneLigado;
  foneLigado = !!sim;
  $('aj-fone').textContent = textoFone();
  if (mudou && (cam() === 'gravar' || cam() === 'live')) anunciar(foneLigado ? 'Fone conectado.' + (CFG.bipesDirecao === 'sim' ? ' Bipes de direção ligados.' : '') : 'Fone desconectado. Bipes de direção pausados.');
};
$('aj-direcao').onchange = () => { CFG.bipesDirecao = $('aj-direcao').value; salvar(); $('aj-fone').textContent = textoFone(); anunciar(CFG.bipesDirecao === 'sim' ? 'Bipes de direção ligados.' + (foneLigado ? '' : ' Tocam quando houver fone.') : 'Bipes de direção desligados.'); };
$('aj-volume-bipes').onchange = () => { CFG.volumeBipes = $('aj-volume-bipes').value; salvar(); alerta('bom'); };
// ---------- tela de ajustes e de bipes ----------
let origemAjustes = null, voltarBipes = 'inicio', surpresa = null, acertos = 0, tentativas = 0;
function abrirAjustes(onde) {
  origemAjustes = onde;
  $('lugar-ajustes').appendChild($('ajustes-camera')); prepararPainel(onde);
  $('aj-so-gravar').hidden = onde !== 'gravar';
  mostrar('ajustes');
  montarAjustes();
}
function voltarDosAjustes() {
  const o = origemAjustes; origemAjustes = null;
  if (o === 'live') { desenharLive(); mostrar('live', 'b-ajustes-live'); } else mostrar('gravar', 'b-ajustes-gravar');
}
$('b-ajustes-gravar').onclick = () => abrirAjustes('gravar');
$('b-ajustes-live').onclick = () => abrirAjustes('live');
$('b-voltar-ajustes').onclick = $('b-voltar-ajustes-topo').onclick = voltarDosAjustes;
$('b-diagnostico').onclick = () => anunciar(diagnosticoCamera().trim() || 'Sem diagnóstico fora do app.');
$('b-camera-normal').onclick = () => {
  if (gravando) { anunciar('Pare a gravação antes.'); return; }
  if (cam() === 'live') { anunciar('Isto vale só para a câmera de gravar.'); return; }
  if (A) A.cameraModoNormal();
  fecharCamera(); setTimeout(() => abrirCam(CFG.frente, CFG.qualidade), 500);
  anunciar('Reabrindo a câmera do jeito normal.');
};
const BIPES_INFO = [
  ['esquerda', 'Ir para a esquerda', 'bipe no ouvido esquerdo, um a cada pouco mais de meio segundo'],
  ['direita', 'Ir para a direita', 'bipe no ouvido direito, no mesmo ritmo'],
  ['subir', 'Subir', 'bipe agudo, no meio'],
  ['descer', 'Descer', 'bipe grave, no meio'],
  ['borda', 'Saindo do quadro pela direita', 'bipes rápidos e ásperos no ouvido direito; pela esquerda, no esquerdo'],
  ['centro', 'Ficou no centro', 'duas notas subindo, uma vez só'],
  ['semrosto', 'Nenhum rosto na imagem', 'duas notas graves descendo, a cada dois segundos e meio'],
  ['fora', 'Saindo do quadro (sem fone)', 'dois bipes agudos iguais'],
  ['escuro', 'Escuro demais', 'três bipes graves iguais'],
  ['torto', 'Celular torto', 'duas notas, a segunda mais grave']
];
function textoBipesFone() {
  if (A && A.temFone) foneLigado = A.temFone();
  return foneLigado ? 'Fone conectado: dá para ouvir os lados.' : 'Sem fone: os bipes de esquerda, direita e borda precisam de fone para se ouvir o lado. Conecte um fone para treinar esses.';
}
function abrirBipes(de) {
  voltarBipes = de;
  $('bp-fone').textContent = textoBipesFone();
  const l = $('bp-lista'); l.textContent = '';
  for (const [v, nome, som] of BIPES_INFO) {
    const b = document.createElement('button');
    b.textContent = nome + ': ' + som + '.';
    b.onclick = () => exemploBipe(v);
    l.appendChild(b);
  }
  surpresa = null; $('bp-respostas').textContent = ''; $('b-treino-repetir').hidden = true;
  $('bp-placar').textContent = tentativas ? placar() : '';
  mostrar('bipes');
}
const placar = () => acertos + (acertos === 1 ? ' acerto' : ' acertos') + ' em ' + tentativas + (tentativas === 1 ? ' tentativa.' : ' tentativas.');
$('b-bipes').onclick = () => abrirBipes('ajustes');
$('b-voltar-bipes').onclick = () => {
  if (voltarBipes === 'ajustes') mostrar('ajustes', 'b-bipes');
  else if (voltarBipes === 'ajuda') mostrar('ajuda', 'b-bipes-ajuda');
  else mostrar('inicio');
};
$('b-treino').onclick = () => {
  const opcoes = foneLigado ? BIPES_INFO : BIPES_INFO.filter(b => !['esquerda', 'direita', 'borda'].includes(b[0]));
  surpresa = opcoes[Math.floor(Math.random() * opcoes.length)][0];
  exemploBipe(surpresa);
  $('b-treino-repetir').hidden = false;
  const box = $('bp-respostas'); box.textContent = '';
  for (const [v, nome] of opcoes) {
    const b = document.createElement('button');
    b.textContent = nome;
    b.onclick = () => {
      if (!surpresa) return;
      tentativas++;
      const certo = v === surpresa, era = BIPES_INFO.find(x => x[0] === surpresa)[1];
      if (certo) acertos++;
      surpresa = null; box.textContent = ''; $('b-treino-repetir').hidden = true;
      anunciar((certo ? 'Acertou: ' + era + '.' : 'Não. Era ' + era + '.') + ' ' + placar());
      $('bp-placar').textContent = placar();
      $('b-treino').focus();
    };
    box.appendChild(b);
  }
  anunciar('Tocando. Escolha a resposta abaixo.');
};
$('b-treino-repetir').onclick = () => { if (surpresa) exemploBipe(surpresa); };

// ---------- ajustes da câmera ----------
let painelEm = 'gravar', capsCamera = {};
const AJ_VIVOS = ['lanterna', 'forca', 'zoom', 'exposicao', 'foco', 'brancos', 'estilo', 'dataFoto', 'iso', 'obturador', 'distancia'];
// os da câmera profissional só valem na câmera de gravar e fotografar (a live usa outra câmera)
const AJ_PRO = ['estilo', 'dataFoto', 'iso', 'obturador', 'distancia'];
function abrirCam(frente, qualidade) {
  if (!A) return;
  const c = CFG.camera;
  const wc = cam() === 'gravar' && modoCamera === 'webcam';
  if (wc) qualidade = CFG.wcQualidade || '720';
  A.configurarCamera(JSON.stringify({ estabilizacao: c.estabilizacao === 'sim', sessenta: c.sessenta === 'sim', espelhar: c.espelhar === 'sim', foto: cam() === 'gravar' && modoCamera === 'foto', webcam: wc }));
  A.abrirCamera(frente, qualidade);
}
function ajustesDeAgora(live) {
  const c = CFG.camera, o = {};
  for (const k of AJ_VIVOS) if (c[k] !== '' && c[k] !== undefined && !(live && AJ_PRO.includes(k))) o[k] = k === 'foco' && c[k] !== 'travar' ? 'auto' : c[k];
  if (live) o.estabilizacao = c.estabilizacao;
  return o;
}
function opcoes(sel, lista) {
  sel.textContent = '';
  for (const [v, t] of lista) { const o = document.createElement('option'); o.value = v; o.textContent = t; sel.appendChild(o); }
}
const virg = n => String(Math.round(n * 10) / 10).replace('.', ',');
function mostrarCampo(id, sim) { $(id).hidden = !sim; const r = $('r-' + id); if (r) r.hidden = !sim; }
function prepararPainel(onde) {
  painelEm = onde;
  $('aj-controle').value = CFG.controle; $('aj-controle-live').value = CFG.controleLive;
  $('aj-direcao').value = CFG.bipesDirecao; $('aj-volume-bipes').value = CFG.volumeBipes;
  if (A && A.temFone) foneLigado = A.temFone();
  $('aj-fone').textContent = textoFone();
  mostrarCampo('aj-controle-live', onde === 'live');
  for (const id of ['aj-sessenta', 'aj-espelhar', 'aj-temporizador']) mostrarCampo(id, onde === 'gravar');
}
function montarAjustes() {
  if (!A || (cam() !== 'gravar' && cam() !== 'live')) return;
  let k; try { k = JSON.parse(A.opcoesCamera()); } catch (e) { k = {}; }
  if (!Object.keys(k).length) return;
  capsCamera = k;
  const c = CFG.camera, live = liveNoAr;
  // lanterna
  mostrarCampo('aj-lanterna', !!k.flash);
  $('aj-lanterna').value = k.flash ? c.lanterna : 'desligada';
  mostrarCampo('aj-forca', k.flash && k.forcaMax > 1);
  if (k.forcaMax > 1) {
    const l = [];
    for (let i = 1; i <= 5; i++) { const n = Math.max(1, Math.round(k.forcaMax * i / 5)); l.push([String(n), ['Bem fraca', 'Fraca', 'Média', 'Forte', 'Máxima'][i - 1]]); }
    opcoes($('aj-forca'), l); $('aj-forca').value = c.forca || String(k.forcaMax);
  }
  // zoom
  const zs = [];
  const zmin = k.zoomMin || 1, zmax = k.zoomMax || 1;
  if (zmin < 0.95) zs.push([String(zmin), virg(zmin) + ' vez: grande angular, pega mais coisa']);
  for (const z of [1, 1.5, 2, 3, 5, 10]) if (z <= zmax + 0.01) zs.push([String(z), z === 1 ? 'Normal (1 vez)' : virg(z) + ' vezes, mais perto']);
  if (zmax > 10.5) zs.push([String(zmax), virg(zmax) + ' vezes, o máximo']);
  opcoes($('aj-zoom'), zs);
  mostrarCampo('aj-zoom', zs.length > 1);
  if (!zs.some(z => z[0] === c.zoom)) c.zoom = '1';
  $('aj-zoom').value = c.zoom;
  // claridade
  const es = [];
  if (k.evMin !== undefined) for (let v = 2; v >= -2; v -= 0.5) if (v <= k.evMax + 0.01 && v >= k.evMin - 0.01) es.push([String(v), v === 0 ? 'Normal' : (v > 0 ? 'Mais clara, ' : 'Mais escura, ') + virg(Math.abs(v))]);
  opcoes($('aj-exposicao'), es); mostrarCampo('aj-exposicao', es.length > 1);
  if (!es.some(e => e[0] === c.exposicao)) c.exposicao = '0';
  $('aj-exposicao').value = c.exposicao;
  // foco
  opcoes($('aj-foco'), k.gravacao
    ? [['auto', 'Automático'], ['centro', 'Focar no centro agora'], ['rosto', 'Focar no rosto agora'], ['travar', 'Travar o foco e a luz no centro']]
    : [['auto', 'Automático'], ['travar', 'Travar o foco onde está']]);
  if (!['auto', 'travar'].includes(c.foco)) c.foco = 'auto';
  $('aj-foco').value = c.foco;
  $('aj-brancos').value = c.brancos;
  mostrarCampo('aj-estabilizacao', !!k.estabilizacao); $('aj-estabilizacao').value = c.estabilizacao;
  mostrarCampo('aj-sessenta', painelEm === 'gravar' && modoCamera !== 'foto' && !!k.sessenta); $('aj-sessenta').value = c.sessenta;
  mostrarCampo('aj-espelhar', painelEm === 'gravar' && !!k.frente); $('aj-espelhar').value = c.espelhar;
  $('aj-temporizador').value = c.temporizador; $('aj-luz-tela').value = c.luzTela;
  montarPro(k);
  luzTela(c.luzTela === 'sim');
  // aplica o que estava guardado
  const aj = ajustesDeAgora(live);
  for (const [n, v] of Object.entries(aj)) if (!(n === 'forca' && !(k.forcaMax > 1))) A.ajustarCamera(n, String(v));
  const tem = [];
  if (k.flash) tem.push('lanterna'); else tem.push('sem lanterna nesta câmera; para o rosto, use a luz da tela');
  if (zs.length > 1) tem.push('zoom de ' + virg(zmin) + ' a ' + virg(zmax) + ' vezes');
  if (k.estabilizacao) tem.push('estabilização');
  if (painelEm === 'gravar' && k.sessenta) tem.push('60 quadros');
  $('aj-resumo').textContent = 'Esta câmera tem: ' + tem.join(', ') + '.';
}
function luzTela(sim) {
  $('luz-tela').hidden = !sim;
  if (A) A.luzDaTela(sim);
}
window.cameraAviso = t => { anunciar(t); const s = $(cam() === 'live' ? 'lv-situacao' : 'gr-situacao'); if (s && cam() !== 'live') s.textContent = t; };
const diagnosticoCamera = () => (A && A.diagnosticoCamera ? ' ' + A.diagnosticoCamera() : '');
window.botaoControle = codigo => {
  if (telaAtual === 'slides') { slMarcar(); return; }
  if (A) A.vibrar('0,40');
  if (cam() === 'gravar') { botaoGravar(); return; }
  if (cam() !== 'live') return;
  if (!liveNoAr) { anunciar(liveComecando ? 'Entrando ao vivo.' : 'Não está ao vivo. Para entrar, use o botão Entrar ao vivo na tela.'); return; }
  if (CFG.controleLive === 'estado') comoEstaLive();
  else if (CFG.controleLive === 'mudo') $('b-live-mudo').click();
  else if (CFG.controleLive === 'comentario') $('b-live-ultimo').click();
};
let esperaAprender = null;
window.botaoAprendido = (codigo, nome) => {
  clearTimeout(esperaAprender); esperaAprender = null;
  $('b-aprender').textContent = 'Ensinar o botão do controle';
  if (TECLAS_CONTROLE.includes(codigo) || (CFG.teclasAprendidas || []).includes(codigo)) { anunciar('Esse botão (' + nome.toLowerCase().replace(/_/g, ' ') + ') já funciona como disparador.'); return; }
  CFG.teclasAprendidas = (CFG.teclasAprendidas || []).concat(codigo); salvar(); atualizarControle();
  anunciar('Aprendi o botão ' + nome.toLowerCase().replace(/_/g, ' ') + '. Agora ele dispara.');
};
$('b-aprender').onclick = () => {
  if (!A) return;
  if (esperaAprender) { clearTimeout(esperaAprender); esperaAprender = null; A.aprenderBotao(false); $('b-aprender').textContent = 'Ensinar o botão do controle'; anunciar('Cancelado.'); return; }
  A.aprenderBotao(true);
  $('b-aprender').textContent = 'Cancelar: esperando o botão do controle';
  anunciar('Aperte o botão do controle agora.');
  esperaAprender = setTimeout(() => { esperaAprender = null; A.aprenderBotao(false); $('b-aprender').textContent = 'Ensinar o botão do controle'; anunciar('Nenhum botão chegou em 15 segundos. Confira se o controle está ligado e pareado no Bluetooth do celular.'); }, 15000);
};
$('aj-controle').onchange = () => { CFG.controle = $('aj-controle').value; salvar(); atualizarControle(); anunciar(CFG.controle === 'sim' ? 'Controle ligado.' : 'Controle desligado.'); };
$('aj-controle-live').onchange = () => { CFG.controleLive = $('aj-controle-live').value; salvar(); anunciar('Guardado.'); };
function guardarAjuste(nome, valor, frase) {
  CFG.camera[nome] = valor; salvar();
  if (A && AJ_VIVOS.includes(nome) && !(liveNoAr && AJ_PRO.includes(nome))) A.ajustarCamera(nome, valor);
  if (frase) anunciar(frase);
}
const textoDe = id => $(id).options[$(id).selectedIndex].text;
$('aj-lanterna').onchange = () => guardarAjuste('lanterna', $('aj-lanterna').value, 'Lanterna ' + textoDe('aj-lanterna').split(':')[0].toLowerCase() + '.');
$('aj-forca').onchange = () => guardarAjuste('forca', $('aj-forca').value, 'Força ' + textoDe('aj-forca').toLowerCase() + '.' + (CFG.camera.lanterna === 'desligada' ? ' Ligue a lanterna para usar.' : ''));
$('aj-zoom').onchange = () => guardarAjuste('zoom', $('aj-zoom').value, 'Zoom ' + textoDe('aj-zoom').split(':')[0].toLowerCase() + '.');
$('aj-exposicao').onchange = () => guardarAjuste('exposicao', $('aj-exposicao').value, 'Claridade: ' + textoDe('aj-exposicao').toLowerCase() + '.');
$('aj-foco').onchange = () => {
  const v = $('aj-foco').value;
  if (v === 'centro' || v === 'rosto') {
    if (A) A.ajustarCamera('foco', v);
    anunciar(v === 'rosto' ? (ultimoGuia && ultimoGuia.rostos ? 'Focando no rosto. Depois de uns segundos, volta ao automático.' : 'Não estou vendo rosto; focando no centro.') : 'Focando no centro. Depois de uns segundos, volta ao automático.');
    $('aj-foco').value = CFG.camera.foco; return;
  }
  guardarAjuste('foco', v, v === 'travar' ? 'Foco travado: não muda mais até você voltar ao automático.' : 'Foco automático.');
};
// ---- câmera profissional ----
const OBTURADORES = [[4000, '1/4000: congela tudo, precisa de muita luz'], [2000, '1/2000'], [1000, '1/1000: esporte, criança correndo'], [500, '1/500'], [250, '1/250'], [125, '1/125: pessoa andando'],
  [60, '1/60: o comum dentro de casa'], [30, '1/30'], [15, '1/15: noite, com o celular apoiado'], [8, '1/8'], [4, '1/4'], [2, 'Meio segundo: rastro de luz, celular parado'], [1, '1 segundo']];
function montarPro(k) {
  const naLive = painelEm !== 'gravar', c = CFG.camera, fotosAgora = modoCamera === 'foto';
  mostrarCampo('aj-estilo', !naLive && fotosAgora); mostrarCampo('aj-data-foto', !naLive && fotosAgora);
  $('aj-estilo').value = c.estilo || 'nenhum'; $('aj-data-foto').value = c.dataFoto || 'estilo';
  const manual = !naLive && !!k.manual;
  const isos = [['auto', 'Automático']];
  if (manual && k.isoMax) for (const v of [50, 100, 200, 400, 800, 1600, 3200, 6400]) if (v >= k.isoMin && v <= k.isoMax) isos.push([String(v), 'ISO ' + v + (v <= 100 ? ': dia claro, imagem mais limpa' : v >= 1600 ? ': noite, mais granulado' : '')]);
  opcoes($('aj-iso'), isos); mostrarCampo('aj-iso', isos.length > 1);
  const obts = [['auto', 'Automático']];
  if (manual && k.obtMax) for (const [d, t] of OBTURADORES) { const ns = Math.round(1e9 / d); if (ns >= k.obtMin && ns <= k.obtMax) obts.push([String(ns), t]); }
  opcoes($('aj-obturador'), obts); mostrarCampo('aj-obturador', obts.length > 1);
  const dist = [['auto', 'Automático']];
  if (manual && k.focoMin > 0) {
    dist.push(['0', 'Infinito: paisagem, tudo longe']);
    for (const [m, t] of [[5, '5 metros: grupo de pessoas'], [2, '2 metros: uma pessoa inteira'], [1, '1 metro: rosto e ombros'], [0.5, 'Meio metro: rosto bem perto'], [0.25, '25 centímetros: objeto na mesa'], [0.1, '10 centímetros: bem de perto (macro)']])
      if (1 / m <= k.focoMin + 0.01) dist.push([String(Math.round(1000 / m) / 1000), t]);
  }
  opcoes($('aj-distancia'), dist); mostrarCampo('aj-distancia', dist.length > 1);
  for (const [id, n] of [['aj-iso', 'iso'], ['aj-obturador', 'obturador'], ['aj-distancia', 'distancia']]) {
    if (![...$(id).options].some(o => o.value === c[n])) c[n] = 'auto';
    $(id).value = c[n];
  }
  $('aj-pro').hidden = naLive;
  $('aj-pro-ajuda').textContent = 'Estilos de câmeras e filmes de verdade e os ajustes manuais das câmeras avulsas. ' + (fotosAgora ? 'O estilo vale para as fotos: a cópia da galeria já sai com ele; a original fica no app e pode trocar de estilo depois, em Minhas fotos.' : 'Os estilos aparecem no modo de fotos.')
    + (manual ? '' : ' Este celular não deixa a câmera no manual (ISO, obturador e foco ficam no automático).');
}
$('aj-estilo').onchange = () => guardarAjuste('estilo', $('aj-estilo').value, 'Estilo: ' + textoDe('aj-estilo').split(':')[0].toLowerCase() + '.');
$('aj-data-foto').onchange = () => guardarAjuste('dataFoto', $('aj-data-foto').value, 'Data: ' + textoDe('aj-data-foto').toLowerCase() + '.');
$('aj-iso').onchange = () => guardarAjuste('iso', $('aj-iso').value, textoDe('aj-iso').split(':')[0] + '.' + ($('aj-iso').value !== 'auto' && CFG.camera.obturador === 'auto' ? ' O obturador fica em 1/60 enquanto o ISO estiver no manual. O flash automático desliga.' : ''));
$('aj-obturador').onchange = () => guardarAjuste('obturador', $('aj-obturador').value, 'Obturador ' + textoDe('aj-obturador').split(':')[0].toLowerCase() + '.' + ($('aj-obturador').value !== 'auto' && CFG.camera.iso === 'auto' ? ' O ISO fica em 400 enquanto o obturador estiver no manual.' : '') + (+$('aj-obturador').value >= 1e8 ? ' Apoie o celular: com o obturador lento, qualquer tremida borra.' : ''));
$('aj-distancia').onchange = () => guardarAjuste('distancia', $('aj-distancia').value, 'Foco ' + textoDe('aj-distancia').split(':')[0].toLowerCase() + '.');
$('aj-brancos').onchange = () => guardarAjuste('brancos', $('aj-brancos').value, 'Cor da luz: ' + textoDe('aj-brancos').toLowerCase() + '.');
$('aj-luz-tela').onchange = () => { CFG.camera.luzTela = $('aj-luz-tela').value; salvar(); luzTela(CFG.camera.luzTela === 'sim'); anunciar(CFG.camera.luzTela === 'sim' ? 'Luz da tela ligada. A tela fica branca; o leitor de tela continua funcionando.' : 'Luz da tela desligada.'); };
$('aj-temporizador').onchange = () => { CFG.camera.temporizador = $('aj-temporizador').value; salvar(); anunciar(CFG.camera.temporizador === '0' ? 'Sem temporizador.' : 'Ao tocar em gravar, espera ' + CFG.camera.temporizador + ' segundos, contando os 3 últimos.'); };
for (const [id, nome] of [['aj-estabilizacao', 'estabilizacao'], ['aj-sessenta', 'sessenta'], ['aj-espelhar', 'espelhar']]) $(id).onchange = () => {
  CFG.camera[nome] = $(id).value; salvar();
  if (liveNoAr) { if (nome === 'estabilizacao' && A) A.ajustarCamera('estabilizacao', CFG.camera[nome]); anunciar('Estabilização ' + (CFG.camera[nome] === 'sim' ? 'ligada.' : 'desligada.')); return; }
  if (gravando) { anunciar('Pare a gravação para mudar isso.'); return; }
  anunciar(textoDe(id).split(':')[0] + '. Reabrindo a câmera…');
  calarCamera = false;
  abrirCam(CFG.frente, cam() === 'live' ? '720' : CFG.qualidade);
};
$('b-aj-normal').onclick = () => {
  const precisaReabrir = ['estabilizacao', 'sessenta', 'espelhar'].some(n => CFG.camera[n] !== CAMERA_PADRAO[n]);
  CFG.camera = { ...CAMERA_PADRAO }; salvar();
  if (A) for (const [n, v] of Object.entries(ajustesDeAgora(liveNoAr))) if (n !== 'forca') A.ajustarCamera(n, String(v));
  luzTela(false);
  if (precisaReabrir && !liveNoAr && !gravando) abrirCam(CFG.frente, cam() === 'live' ? '720' : CFG.qualidade);
  else montarAjustes();
  anunciar('Ajustes da câmera de volta ao normal.');
};

// ---------- live ----------
const REDES = [
  { id: 'youtube', nome: 'YouTube', servidor: 'ytServidor', chave: 'ytChave' },
  { id: 'twitch', nome: 'Twitch', servidor: 'twServidor', chave: 'twChave' },
  { id: 'facebook', nome: 'Facebook', servidor: 'fbServidor', chave: 'fbChave' },
  { id: 'outro', nome: 'Outro', servidor: 'outroServidor', chave: 'outroChave' }
];
const naRede = nome => (/^(Twitch|Kick)$/i.test(nome) ? 'na ' : 'no ') + nome;
let calarCamera = false;
const nomeRede = r => r.id === 'outro' ? (CFG.outroNome || 'outro servidor') : r.nome;
let liveNoAr = false, liveComecando = false, liveInicio = 0, confirmaLive = 0, comentariosLive = [], publicoLive = {}, ultimoAvisoTaxa = 0, taxaBaixa = false, liveMudo = false;
function urlDe(r) {
  const serv = (CFG[r.servidor] || '').trim().replace(/\/+$/, ''), chave = (CFG[r.chave] || '').trim();
  return serv && chave ? serv + '/' + chave : '';
}
function desenharLive() {
  const faltam = [];
  for (const r of REDES) {
    const cx = $('lv-d-' + r.id), pronto = !!urlDe(r);
    cx.disabled = !pronto || liveNoAr || liveComecando;
    cx.checked = pronto && CFG.liveDestinos.includes(r.id);
    if (!pronto && r.id !== 'outro') faltam.push(r.nome);
  }
  $('lv-nome-outro').textContent = CFG.outroNome || 'Outro servidor';
  $('lv-d-outro').parentElement.hidden = !urlDe(REDES[3]);
  $('lv-destinos-aviso').textContent = faltam.length ? 'Sem chave de transmissão: ' + faltam.join(', ') + '. Ponha em Configurações, na parte Lives.' : '';
  $('lv-formato').value = CFG.liveFormato; $('lv-qualidade').value = CFG.liveQualidade; $('lv-filtro').value = CFG.liveFiltro;
  $('lv-alvo').value = CFG.alvo; $('lv-guia').value = CFG.liveGuia; $('lv-copia').value = CFG.liveCopia;
  $('lv-comentarios-modo').value = CFG.liveComentarios; $('lv-vel-voz').value = CFG.liveVelVoz;
  for (const id of ['lv-formato', 'lv-qualidade', 'lv-copia']) $(id).disabled = liveNoAr || liveComecando;
  $('b-live').textContent = liveNoAr || liveComecando ? 'Encerrar a live' : 'Entrar ao vivo';
  $('b-live-mudo').hidden = !liveNoAr;
  $('b-live-mudo').textContent = liveMudo ? 'Ligar o microfone' : 'Silenciar o microfone';
  $('b-live-camera').textContent = CFG.frente ? 'Usar a câmera de trás' : 'Usar a câmera da frente';
}
function abrirLive() {
  prepararPainel('live');
  mostrar('live');
  desenharLive(); desenharComentarios();
  if (liveNoAr) return;
  $('lv-situacao').textContent = 'Abrindo a câmera…';
  if (!A) return;
  if (!A.temPermissoes()) { A.pedirPermissoes(); return; }
  abrirCam(CFG.frente, '720');
}
function situacaoLive(t, falar = true) { $('lv-situacao').textContent = t; if (falar) anunciar(t); }
function entrarAoVivo() {
  const destinos = REDES.filter(r => $('lv-d-' + r.id).checked && urlDe(r)).map(r => ({ nome: nomeRede(r), url: urlDe(r), id: r.id }));
  if (!destinos.length) { anunciar(REDES.some(r => urlDe(r)) ? 'Marque pelo menos uma rede.' : 'Falta pôr a chave de transmissão em Configurações, na parte Lives.'); return; }
  if (!A) return;
  liveComecando = true; liveInicio = Date.now(); comentariosLive = []; publicoLive = {}; taxaBaixa = false; liveMudo = false;
  desenharLive(); desenharComentarios();
  cameraAberta = false;
  situacaoLive('Entrando ao vivo em ' + destinos.map(d => d.nome).join(', ') + '…');
  A.comecarLive(JSON.stringify({ ajustes: ajustesDeAgora(true), destinos, emPe: CFG.liveFormato === 'pe', qualidade: CFG.liveQualidade, frente: CFG.frente, copia: CFG.liveCopia === 'sim', filtro: CFG.liveFiltro }));
  const yt = destinos.some(d => d.id === 'youtube') ? CFG.ytCanal : '', tw = destinos.some(d => d.id === 'twitch') ? CFG.twCanal : '';
  if (CFG.liveComentarios !== 'nao' && (yt || tw)) A.lerComentarios(tw, yt, CFG.ytApi);
}
function encerrarLive() {
  if (Date.now() - confirmaLive > 6000) {
    confirmaLive = Date.now(); $('b-live').textContent = 'Confirmar: encerrar a live';
    anunciar('Toque de novo para encerrar a live.'); return;
  }
  confirmaLive = 0;
  situacaoLive('Encerrando…');
  if (A) A.pararLive();
}
window.aoVivoEvento = o => {
  const r = o.rede ? o.rede + ': ' : '';
  const motivo = o.motivo ? ' (' + o.motivo + ')' : '';
  switch (o.estado) {
    case 'conectando': situacaoLive('Conectando ' + naRede(o.rede).replace(/^no /, 'ao ').replace(/^na /, 'à ') + '…', false); break;
    case 'no ar':
      if (!liveNoAr) { liveNoAr = true; liveComecando = false; desenharLive(); if (A) A.vibrar('0,300'); setTimeout(montarAjustes, 3000); }
      situacaoLive('Ao vivo ' + naRede(o.rede) + '.'); break;
    case 'reconectando': situacaoLive(r + 'a conexão caiu, tentando voltar.' + motivo); if (A) A.vibrar('0,200,100,200,100,200'); break;
    case 'caiu': situacaoLive(r + 'não consegui reconectar.' + motivo); break;
    case 'chave recusada': situacaoLive(o.rede + ' recusou a chave de transmissão. Confira em Configurações; no Facebook a chave pode ter mudado.'); break;
    case 'copia': situacaoLive(o.motivo); break;
    case 'todas caíram': situacaoLive('Nenhuma rede ficou no ar. A live acabou.'); break;
    case 'erro':
      liveNoAr = liveComecando = false; desenharLive();
      situacaoLive('Não consegui começar a live: ' + o.motivo);
      if (A) { A.pararLive(); if (cam() === 'live') abrirCam(CFG.frente, '720'); }
      break;
    default: break;
  }
};
window.aoVivoTaxa = kbps => {
  if (!liveNoAr) return;
  const max = { '480': 1200, '720': 2500, '1080': 4500 }[CFG.liveQualidade] || 2500;
  const agora = Date.now();
  if (!taxaBaixa && kbps < max * 0.6 && agora - ultimoAvisoTaxa > 30000) { taxaBaixa = true; ultimoAvisoTaxa = agora; anunciar('Internet fraca: baixei a qualidade da imagem.'); }
  else if (taxaBaixa && kbps > max * 0.85 && agora - ultimoAvisoTaxa > 30000) { taxaBaixa = false; ultimoAvisoTaxa = agora; anunciar('A qualidade voltou ao normal.'); }
};
window.aoVivoTerminou = o => {
  const estava = liveNoAr || liveComecando;
  liveNoAr = liveComecando = false; confirmaLive = 0;
  if (A) A.pararComentarios();
  let t = 'Live encerrada' + (o.tempo ? ', depois de ' + falarTempo(o.tempo) : '') + '.';
  if (o.uri) {
    const d = new Date(liveInicio || Date.now());
    const p = novoProjeto('Live de ' + d.getDate() + '/' + (d.getMonth() + 1) + ' às ' + d.getHours() + 'h' + String(d.getMinutes()).padStart(2, '0'));
    p.clipes.push(clipeDe(o, 'gravado')); salvar(); desenharInicio();
    t += ' A cópia virou o projeto ' + p.nome + ', com ' + falarTempo(o.duracao || 0) + '.';
  }
  desenharLive();
  if (estava || o.uri) situacaoLive(t);
  // reabre a câmera do guia sem atropelar o aviso do fim
  if (cam() === 'live' && A) { calarCamera = true; setTimeout(() => { if (cam() === 'live' && !liveNoAr && !liveComecando) abrirCam(CFG.frente, '720'); }, 1500); }
};
function guiaLive(g) {
  if (!g.aoVivo) {
    // antes de entrar: igual à gravação
    if (liveNoAr || liveComecando) return;
    const { texto } = guiaTexto(g);
    if (CFG.guiaAntes === 'falado' && texto !== ultimaFalaGuia && Date.now() - ultimoAnuncio > 2500) { $('lv-situacao').textContent = texto; anunciar(texto); ultimaFalaGuia = texto; }
    return;
  }
  const { texto, tipo } = guiaTexto(g), agora = Date.now(), modo = CFG.liveGuia;
  if (modo === 'vibracao' || modo === 'bipes') avisoDurante(tipo, modo, 4000);
  else if (modo === 'falado' && texto !== ultimaFalaGuia && agora - ultimaVibra > 4000) { anunciar(texto); ultimaFalaGuia = texto; ultimaVibra = agora; }
}
function comoEstaLive() {
  if (!A) return;
  let e; try { e = JSON.parse(A.estadoLive()); } catch (x) { e = { ativo: false }; }
  if (!e.ativo) { anunciar(liveComecando ? 'Ainda entrando ao vivo.' : 'Não está ao vivo.'); return; }
  const partes = ['No ar há ' + falarTempo(e.tempo) + '.'];
  for (const d of e.destinos) partes.push(d.rede + ': ' + d.estado + (d.estado === 'no ar' && d.enviando ? ', enviando ' + d.enviando + ' kilobits por segundo' : '') + '.');
  partes.push('Qualidade da imagem: ' + Math.round(100 * e.taxa / e.taxaMax) + ' por cento do máximo.');
  partes.push(e.mudo ? 'Microfone silenciado.' : 'Microfone ligado.');
  partes.push(comentariosLive.length === 1 ? '1 comentário.' : comentariosLive.length + ' comentários.');
  for (const [rede, n] of Object.entries(publicoLive)) partes.push(n + (n === 1 ? ' pessoa assistindo ' : ' pessoas assistindo ') + naRede(rede) + '.');
  if (!e.copia && CFG.liveCopia === 'sim') partes.push('Sem cópia no celular.');
  anunciar(partes.join(' '));
}
window.aoVivoPublico = (rede, n) => { publicoLive[rede] = n; };
function textoComentario(c) {
  const varias = new Set(comentariosLive.map(x => x.rede)).size > 1;
  return (c.autor || 'Alguém') + (varias ? ', ' + naRede(c.rede) : '') + ': ' + c.texto;
}
function desenharComentarios() {
  const l = $('lv-comentarios'); l.textContent = '';
  for (const c of comentariosLive.slice(-30).reverse()) { const p = document.createElement('p'); p.textContent = textoComentario(c); l.appendChild(p); }
  if (!comentariosLive.length) { const p = document.createElement('p'); p.textContent = 'Nenhum comentário ainda.'; l.appendChild(p); }
}
window.comentario = c => {
  comentariosLive.push(c);
  if (comentariosLive.length > 500) comentariosLive.shift();
  if (cam() === 'live') desenharComentarios();
  const t = textoComentario(c);
  if (CFG.liveComentarios === 'voz' && A) A.falar(t, +CFG.liveVelVoz);
  else if (CFG.liveComentarios === 'leitor') anunciar(t);
  else if (CFG.liveComentarios === 'vibrar' && A) A.vibrar('0,40,60,40');
};
window.comentariosEstado = (rede, t) => { situacaoLive(t); };
const CAMPOS_LIVE = [
  { t: 'YouTube' },
  { c: 'ytChave', r: 'Chave de transmissão do YouTube', senha: true },
  { c: 'ytServidor', r: 'Servidor do YouTube (já vem certo; só troque se o YouTube mostrar outro)' },
  { c: 'ytCanal', r: 'Seu canal do YouTube, como @nome, ou o link da live, para ler o chat' },
  { c: 'ytApi', r: 'Chave da API do YouTube, para ler o chat', senha: true },
  { t: 'Twitch' },
  { c: 'twChave', r: 'Chave de transmissão da Twitch', senha: true },
  { c: 'twServidor', r: 'Servidor da Twitch' },
  { c: 'twCanal', r: 'Nome do seu canal na Twitch, para ler o chat' },
  { t: 'Facebook' },
  { c: 'fbChave', r: 'Chave de transmissão do Facebook', senha: true },
  { c: 'fbServidor', r: 'Servidor do Facebook (se o Live Producer mostrar outro, cole o de lá)' },
  { t: 'Outro servidor (Instagram, Kick, X ou qualquer RTMP)' },
  { c: 'outroNome', r: 'Nome para chamar' },
  { c: 'outroServidor', r: 'Servidor (começa com rtmp:// ou rtmps://)' },
  { c: 'outroChave', r: 'Chave de transmissão', senha: true }
];
function montarCamposLive() {
  const div = $('cf-lives');
  for (const f of CAMPOS_LIVE) {
    if (f.t) { const h = document.createElement('h3'); h.textContent = f.t; div.appendChild(h); continue; }
    const l = document.createElement('label'); l.htmlFor = 'cf-' + f.c; l.textContent = f.r; div.appendChild(l);
    const i = document.createElement('input'); i.type = f.senha ? 'password' : 'text'; i.id = 'cf-' + f.c; i.autocomplete = 'off';
    i.onchange = () => { CFG[f.c] = i.value.trim(); salvar(); anunciar(CFG[f.c] ? 'Guardado.' : 'Apagado.'); };
    div.appendChild(i);
    const b = document.createElement('button'); b.textContent = 'Colar: ' + f.r.split(' (')[0].split(',')[0].toLowerCase();
    b.onclick = () => {
      const t = A ? A.colar().trim() : '';
      if (!t) { anunciar('A área de transferência está vazia.'); return; }
      CFG[f.c] = t; i.value = t; salvar(); anunciar('Colado e guardado.');
    };
    div.appendChild(b);
  }
}
montarCamposLive();
$('lugar-ajustes').appendChild($('ajustes-camera'));
