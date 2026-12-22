'use strict';
// ---------- tirar o som de um vídeo ----------
let somPara = 'inicio', somFeito = null, somOuvindo = false, somPedido = 0;
// ---------- webcam do computador ----------
// O celular manda a imagem pelo Wi-Fi para o programa Cena Falada do Windows, que cria a câmera "Cena Falada".
let wcConectada = false, wcPc = '', wcEnderecos = [], wcNome = '', wcMedida = null, wcEscura = false, wcLenta = 0, wcRemoto = false;
if (!CFG.wcQualidade) CFG.wcQualidade = '720';
if (!CFG.wcEncaixe) CFG.wcEncaixe = 'preencher';
const WC_JPEG = { '480': 70, '720': 75, '1080': 80 };
function wcOpcoes() { if (A && A.webcamOpcoes) A.webcamOpcoes(WC_JPEG[CFG.wcQualidade] || 75, CFG.wcEncaixe !== 'inteira'); }
function abrirWebcam() {
  wcConectada = false; wcPc = ''; wcMedida = null; wcLenta = 0;
  $('wc-qualidade').value = CFG.wcQualidade; $('wc-encaixe').value = CFG.wcEncaixe;
  wcEscura = false; $('b-wc-escurecer').textContent = 'Apagar a luz da tela (a imagem continua indo)';
  $('wc-situacao').textContent = 'Ligando a webcam…';
  if (!A || !A.webcamLigar) return;
  wcOpcoes();
  A.webcamLigar();
}
function fecharWebcam() {
  if (A && A.webcamDesligar) A.webcamDesligar();
  wcConectada = false; wcEscura = false;
}
function textoEndereco() {
  if (!wcEnderecos.length) return 'Este celular não está em nenhuma rede Wi-Fi. Ligue o Wi-Fi, na mesma rede do computador.';
  const e = wcEnderecos.map(x => x.split('.').join(' ponto ')).join(', ou ');
  return 'Endereço deste celular: ' + e + '.';
}
function textoWebcam() {
  if (wcConectada && wcRemoto) return 'Estúdio: o Cena Falada do computador ' + wcPc + ' está comandando a câmera deste celular. Gravar, fotografar e os ajustes são feitos no computador; os vídeos vão para lá sozinhos. Deixe o celular nesta tela, ligado na tomada se puder.';
  if (wcConectada) return 'Conectado ao computador ' + wcPc + '. A imagem está indo. Nos programas de chamada, escolha a câmera Cena Falada.';
  if (!wcEnderecos.length) return textoEndereco();
  return 'Esperando o computador. Abra o programa Cena Falada no Windows: ele procura sozinho e mostra ' + wcNome + '. Se não achar, digite lá o endereço ' + wcEnderecos.join(' ou ') + '.';
}
window.webcamEstado = j => {
  if (modoCamera !== 'webcam') return;
  const antes = wcConectada, eraRemoto = wcRemoto;
  wcConectada = !!j.conectada; wcPc = j.pc || 'computador'; wcEnderecos = j.enderecos || []; wcNome = j.nome || 'o celular';
  wcRemoto = !!(j.conectada && j.remoto);
  const t = textoWebcam();
  $('wc-situacao').textContent = t;
  // o estúdio do computador acabou: a câmera volta a ser a webcam
  if (eraRemoto && !wcRemoto) { anunciar('O computador soltou a câmera.' + (wcConectada ? '' : ' Esperando o computador.')); if (telaAtual === 'gravar' && modoCamera === 'webcam') setTimeout(() => abrirCam(CFG.frente, CFG.wcQualidade), 800); return; }
  if (wcRemoto && !eraRemoto) { anunciar('Estúdio do computador ' + wcPc + ' conectado. A câmera agora é comandada pelo computador.'); if (A) A.vibrar('0,60,80,60,80,60'); return; }
  if (wcConectada && !antes) { anunciar('Computador ' + wcPc + ' conectado. A imagem está indo.'); if (A) A.vibrar('0,60,80,60'); }
  else if (!wcConectada && antes) { anunciar('O computador desconectou.'); if (A) A.vibrar('0,400'); }
  else if (!antes && !wcConectada) anunciar(t);
};
window.webcamMedida = m => {
  wcMedida = m;
  // imagem chegando devagar por um tempo: avisa uma vez
  if (m.qps < 8 && cameraAberta) { wcLenta++; if (wcLenta === 5) anunciar('A imagem está chegando devagar no computador, ' + Math.round(m.qps) + ' quadros por segundo. Tente a qualidade leve ou chegue o celular mais perto do roteador.'); }
  else wcLenta = 0;
};
window.webcamErro = t => { $('wc-situacao').textContent = t; anunciar(t); };
$('b-webcam-novo').onclick = () => abrirGravacao(null, 'webcam');
$('b-wc-endereco').onclick = () => {
  if (A && A.webcamEnderecos) { try { wcEnderecos = JSON.parse(A.webcamEnderecos()); } catch (e) { /* fica o que tinha */ } }
  anunciar(textoEndereco());
};
$('b-wc-medida').onclick = () => {
  if (!wcConectada) { anunciar('Nenhum computador conectado ainda. ' + textoWebcam()); return; }
  if (!cameraAberta) { anunciar('Conectado, mas a câmera está fechada.'); return; }
  if (!wcMedida) { anunciar('Conectado ao ' + wcPc + '. Ainda medindo.'); return; }
  const q = Math.round(wcMedida.qps);
  let t = q + ' quadros por segundo, ' + wcMedida.mbps.toFixed(1).replace('.', ',') + ' megabits.';
  t += q >= 24 ? ' Imagem fluida.' : q >= 15 ? ' Dá para chamada, um pouco travada.' : ' Imagem travando: tente a qualidade leve ou chegue o celular perto do roteador.';
  anunciar(t);
};
$('wc-qualidade').onchange = () => {
  CFG.wcQualidade = $('wc-qualidade').value; salvar(); wcOpcoes();
  anunciar('Trocando a qualidade. A imagem some por um instante.');
  if (A && cameraAberta) { calarCamera = true; abrirCam(CFG.frente, CFG.wcQualidade); }
};
$('wc-encaixe').onchange = () => { CFG.wcEncaixe = $('wc-encaixe').value; salvar(); wcOpcoes(); };
$('b-wc-escurecer').onclick = () => {
  wcEscura = !wcEscura;
  if (A && A.escurecerTela) A.escurecerTela(wcEscura);
  $('b-wc-escurecer').textContent = wcEscura ? 'Acender a luz da tela' : 'Apagar a luz da tela (a imagem continua indo)';
  anunciar(wcEscura ? 'Luz da tela no mínimo. Não bloqueie o celular.' : 'Luz da tela de volta.');
};
$('b-wc-mandar-link').onclick = () => {
  const url = $('wc-link-pc').href;
  if (A && A.mandarTexto) A.mandarTexto('Cena Falada para Windows (webcam): ' + url);
  else anunciar('O link é ' + url);
};

$('b-som-novo').onclick = () => { somPara = 'inicio'; somFeito = null; desenharSom('Escolha o vídeo.'); mostrar('som'); if (A) A.escolherVideoParaSom(); };
$('b-som-outro').onclick = () => { somPara = 'inicio'; if (A) A.escolherVideoParaSom(); };
function desenharSom(t) {
  $('som-situacao').textContent = t;
  for (const id of ['b-som-ouvir', 'b-som-mandar', 'b-som-slides']) $(id).hidden = !somFeito;
  $('b-som-mandar').hidden = !somFeito || !somFeito.galeria;
}
function tirarSom(v) {
  if (!v || !A) return;
  if (v.temAudio === false) { anunciar('Esse vídeo não tem som.'); return; }
  const id = 'sx' + (++somPedido);
  esperandoSom[id] = somPara;
  if (somPara === 'inicio') desenharSom('Tirando o som de ' + (v.nome || 'o vídeo') + '…');
  anunciar('Tirando o som de ' + (v.nome || 'o vídeo') + '…');
  A.extrairAudio(id, v.uri, v.nome || '');
}
const esperandoSom = {};
window.extraindo = (id, pct) => { if (pct % 25 === 0 && pct > 0 && pct < 100) anunciar(pct + ' por cento.'); };
window.audioExtraido = (id, json, erro) => {
  const para = esperandoSom[id]; delete esperandoSom[id];
  if (erro || !json) { anunciar('Não consegui tirar o som: ' + erro); if (para === 'inicio') desenharSom('Não deu: ' + erro); return; }
  const o = JSON.parse(json);
  const a = { uri: o.caminho, nome: o.nome, duracao: o.duracao, ini: 0, fim: o.duracao, volume: 100, galeria: o.galeria || '' };
  if (para === 'estudio') { estudioUsarFonte(a); return; }
  if (para === 'slides' && S) { slUsarAudio(a); anunciar('Pronto: o som do vídeo, ' + falarTempo(o.duracao) + ', é a narração. Também ficou em Música, Linear Video.'); return; }
  somFeito = a;
  desenharSom('Pronto: ' + o.nome + ', ' + falarTempo(o.duracao) + (o.galeria ? '. Está em Música, Linear Video.' : '.'));
  anunciar($('som-situacao').textContent);
  if (telaAtual === 'som') $('b-som-ouvir').focus();
};
$('b-som-ouvir').onclick = () => {
  if (!A || !somFeito) return;
  if (somOuvindo) { A.pararAudio(); somOuvindo = false; $('b-som-ouvir').textContent = 'Ouvir'; return; }
  const e = A.tocarAudio(somFeito.uri, 0, 1);
  if (e) { anunciar(e); return; }
  somOuvindo = true; $('b-som-ouvir').textContent = 'Parar de ouvir';
};
$('b-som-mandar').onclick = () => { if (A && somFeito && somFeito.galeria) A.mandarAudio(somFeito.galeria); };
$('b-som-slides').onclick = () => {
  if (A && somOuvindo) { A.pararAudio(); somOuvindo = false; }
  const a = somFeito;
  abrirSlides(null, false);
  slUsarAudio(a);
  anunciar('Este áudio é a narração. Agora escolha as fotos.');
};
$('b-voltar-som').onclick = () => { if (A && somOuvindo) { A.pararAudio(); somOuvindo = false; $('b-som-ouvir').textContent = 'Ouvir'; } desenharInicio(); mostrar('inicio', 'b-som-novo'); };

// ---------- estúdio de áudio ----------
let audioPara = 'slides';       // para onde vai o áudio escolhido (slides, por padrão; 'estudio' quando o estúdio pede)
let audioFonte = null;          // {uri, nome, duracao, galeria}
let audioResultado = null;      // o áudio tratado
let audioOuvindo = '';          // '', 'original' ou 'resultado'
let estudioPedido = 0;
const esperandoEstudio = {};
let estudioFalouFaixa = 0;     // última faixa de 25% já falada (para não repetir)

function pararAudioEstudio() { if (A && audioOuvindo) { A.pararAudio(); audioOuvindo = ''; $('b-au-ouvir-orig').textContent = 'Ouvir o original'; $('b-au-ouvir').textContent = 'Ouvir o resultado'; } }

$('b-audio-novo').onclick = () => {
  audioFonte = null; audioResultado = null; audioOuvindo = '';
  $('au-origem').hidden = false; $('au-controles').hidden = true; $('b-au-outro').hidden = true;
  $('b-au-ouvir').hidden = true; $('b-au-mandar').hidden = true;
  $('au-situacao').textContent = 'Escolha de onde vem o áudio.';
  mostrar('audio');
};
$('b-au-video').onclick = () => { somPara = 'estudio'; $('au-situacao').textContent = 'Escolha o vídeo.'; if (A) A.escolherVideoParaSom(); };
$('b-au-audio').onclick = () => { audioPara = 'estudio'; $('au-situacao').textContent = 'Escolha o áudio.'; if (A) A.escolherAudio(); };

function estudioUsarFonte(a) {
  audioFonte = a; audioResultado = null; audioOuvindo = '';
  $('au-origem').hidden = true; $('au-controles').hidden = false; $('b-au-outro').hidden = false;
  $('b-au-ouvir').hidden = true; $('b-au-mandar').hidden = true;
  const dur = (a.duracao || 0) / 1000;
  $('au-ini').value = '0';
  $('au-fim').value = dur ? String(Math.ceil(dur * 10) / 10) : '0';   // para cima: arredondar para baixo comia o fim
  $('au-fim').max = dur ? String(Math.ceil(dur)) : '';
  $('au-volume').value = '100';
  $('au-situacao').textContent = 'Pronto: ' + (a.nome || 'áudio') + ', ' + falarTempo(a.duracao || 0) + '. Ajuste e toque em Tratar.';
  anunciar($('au-situacao').textContent);
  mostrar('audio', 't-audio');
}

function opcoesEstudio() {
  const seg = id => Math.max(0, Math.round((parseFloat($(id).value) || 0) * 1000));
  return {
    ini: seg('au-ini'),
    fim: seg('au-fim'),
    ruido: $('au-ruido').checked, ruidoNivel: $('au-ruido-nivel').value,
    silencio: $('au-silencio').checked, silencioNivel: $('au-silencio-nivel').value,
    normalizar: $('au-normalizar').checked, normalizarModo: $('au-normalizar-modo').value,
    cliques: $('au-cliques').checked, vozClara: $('au-voz-clara').checked,
    eqGraves: parseFloat($('au-eq-graves').value) || 0, eqMedios: parseFloat($('au-eq-medios').value) || 0, eqAgudos: parseFloat($('au-eq-agudos').value) || 0,
    efeito: $('au-efeito').value,
    volume: Math.max(0, Math.min(300, parseInt($('au-volume').value, 10) || 100)),
    aparecer: seg('au-aparecer'), sumir: seg('au-sumir'),
    ruidoPerfilIni: $('au-ruido-perfil').checked ? seg('au-perfil-ini') : 0, ruidoPerfilFim: $('au-ruido-perfil').checked ? seg('au-perfil-fim') : 0
  };
}

$('b-au-ouvir-orig').onclick = () => {
  if (!A || !audioFonte) return;
  if (audioOuvindo === 'original') { pararAudioEstudio(); return; }
  pararAudioEstudio();
  const e = A.tocarAudio(audioFonte.uri, 0, 1);
  if (e) { anunciar(e); return; }
  audioOuvindo = 'original'; $('b-au-ouvir-orig').textContent = 'Parar de ouvir';
};

$('b-au-tratar').onclick = () => {
  if (!audioFonte) { anunciar('Escolha um áudio primeiro.'); return; }
  if (!A || !A.processarAudio) { anunciar('O estúdio de áudio só funciona no aplicativo.'); return; }
  const op = opcoesEstudio();
  if (op.fim > 0 && op.fim <= op.ini) {
    anunciar('O começo tem que ser antes do fim. Ajuste "Começar em" ou "Terminar em".');
    $('au-situacao').textContent = 'O começo tem que ser antes do fim.';
    $('au-fim').focus();
    return;
  }
  const ep = typeof erroPerfilRuido === 'function' ? erroPerfilRuido(op) : '';
  if (ep) { anunciar(ep); $('au-situacao').textContent = ep; $('au-perfil-fim').focus(); return; }
  pararAudioEstudio();
  const id = 'es' + (++estudioPedido);
  esperandoEstudio[id] = true;
  estudioFalouFaixa = 0;
  $('au-situacao').textContent = 'Tratando o áudio…';
  anunciar('Tratando o áudio. Isso pode levar um instante.');
  $('au-situacao').focus();                 // tira o foco do botão antes de desligá-lo (senão o TalkBack o perde)
  $('b-au-tratar').disabled = true;
  A.processarAudio(id, audioFonte.uri, audioFonte.nome || '', JSON.stringify(op));
};

window.estudioAudio = (id, pct) => {
  if (!esperandoEstudio[id]) return;
  const faixa = Math.floor(pct / 25);                 // 1, 2 ou 3: fala 25, 50 e 75 por cento, cada uma uma vez só
  if (faixa > estudioFalouFaixa && faixa < 4) { estudioFalouFaixa = faixa; anunciar(faixa * 25 + ' por cento.'); }
};
window.audioProcessado = (id, json, erro) => {
  if (!esperandoEstudio[id]) return;
  delete esperandoEstudio[id];
  $('b-au-tratar').disabled = false;
  if (erro || !json) { $('au-situacao').textContent = 'Não deu: ' + erro; anunciar('Não consegui tratar o áudio: ' + erro); $('b-au-tratar').focus(); return; }
  const o = JSON.parse(json);
  audioResultado = { uri: o.caminho, nome: o.nome, duracao: o.duracao, galeria: o.galeria || '' };
  $('b-au-ouvir').hidden = false;
  $('b-au-mandar').hidden = !audioResultado.galeria;
  $('au-situacao').textContent = 'Pronto: ' + o.nome + ', ' + falarTempo(o.duracao) + (o.galeria ? '. Ficou em Música, Linear Video.' : '.') + (o.canaisOriginais > 2 ? ' O áudio tinha ' + o.canaisOriginais + ' canais e foi misturado em estéreo.' : '') + (o.cortadoMin ? ' Atenção: o áudio era longo demais para a memória do celular e foi cortado em ' + o.cortadoMin + ' minutos. Trate em partes.' : '');
  anunciar($('au-situacao').textContent);
  $('b-au-ouvir').focus();
};

$('b-au-ouvir').onclick = () => {
  if (!A || !audioResultado) return;
  if (audioOuvindo === 'resultado') { pararAudioEstudio(); return; }
  pararAudioEstudio();
  const e = A.tocarAudio(audioResultado.uri, 0, 1);
  if (e) { anunciar(e); return; }
  audioOuvindo = 'resultado'; $('b-au-ouvir').textContent = 'Parar de ouvir';
};
$('b-au-mandar').onclick = () => { if (A && audioResultado && audioResultado.galeria) A.mandarAudio(audioResultado.galeria); };
$('b-au-outro').onclick = () => { pararAudioEstudio(); $('b-audio-novo').onclick(); };
$('b-voltar-audio').onclick = () => { pararAudioEstudio(); desenharInicio(); mostrar('inicio', 'b-audio-novo'); };

// ---------- cursor de áudio (protótipo, tela nativa) ----------
// O protótipo em HTML (<input type="range">) saiu na 3.4: sob TalkBack o toque na barra é exploração de
// tela, não ajuste, então arrastar nunca deu precisão. Ver cena-falada/ANOTACOES.md.
$('b-ct-nativo').onclick = () => { if (A && A.abrirCursorNativo) A.abrirCursorNativo(); };

window.anunciarDoAndroid = t => anunciar(t);
