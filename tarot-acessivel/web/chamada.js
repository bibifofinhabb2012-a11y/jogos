// Chamada de som (e vídeo, se quiser) com quem está no link da mesa (versão 1.14).
// WebRTC direto entre o app e o navegador de cada pessoa; o servidor da mesa só passa os sinais pelo WebSocket.
// Caminho de reserva (TURN): o mesmo do Voz Inteira, pedido ao servidor de nomes dele.

const TURN_CHAMADA = window.__turnChamada || 'https://voz-inteira-nomes.vozinteira-5b829372.workers.dev/turn';
const STUN_CHAMADA = [{ urls: ['stun:stun.l.google.com:19302', 'stun:stun.cloudflare.com:3478'] }];
// Versão 1.15: a conexão de quem atende fica aberta enquanto a mesa com link está na tela (conta quem está vendo),
// cada pessoa só entra na chamada com a sua aprovação, e a chamada aceita 1 pessoa (ou até 6, nos ajustes dela).
const MAX_NA_CHAMADA = 6;
const CH = { ativa: false, ws: null, local: null, video: false, pessoas: {}, fila: {}, tentativas: 0, turn: null, leitura: null, vendo: new Set(), aprovando: Promise.resolve() };
const limiteDaChamada = () => Math.max(1, Math.min(MAX_NA_CHAMADA, Number(CFG.chamadaMax) || 1));

async function iceDaChamada() {
  if (CH.turn && CH.turn.ate > Date.now()) return STUN_CHAMADA.concat(CH.turn.lista);
  try {
    const c = new AbortController(); setTimeout(() => c.abort(), 3000);
    const r = await fetch(TURN_CHAMADA, { signal: c.signal });
    if (r.ok) { const j = await r.json(); CH.turn = { lista: j.iceServers ? [].concat(j.iceServers) : [], ate: Date.now() + 3600e3 }; return STUN_CHAMADA.concat(CH.turn.lista); }
  } catch (e) { /* só STUN */ }
  return STUN_CHAMADA;
}

function mandarSinal(para, sinal) { if (CH.ws && CH.ws.readyState === 1) CH.ws.send(JSON.stringify({ para, sinal })); }
const conectadas = () => Object.values(CH.pessoas).filter((p) => p.conectada).length;

function mostrarChamadaNoApp() {
  const l = leituraNaMesa, cx = $('ch-caixa');
  if (!cx) return;
  const temLink = linkValido(l);
  cx.hidden = !temLink && !CH.ativa;
  const vendo = CH.vendo.size;
  $('m-link-vendo').hidden = !temLink;
  $('m-link-vendo').textContent = !CH.ws || CH.ws.readyState !== 1 ? '' : vendo === 0 ? 'Ninguém está com a mesa aberta agora.' : vendo === 1 ? 'Uma pessoa está com a mesa aberta.' : vendo + ' pessoas estão com a mesa aberta.';
  $('ch-max').hidden = CH.ativa; $('ch-max').previousElementSibling.hidden = CH.ativa;
  $('ch-ligar').hidden = CH.ativa;
  $('ch-camera').hidden = CH.ativa; $('ch-camera').previousElementSibling.hidden = CH.ativa;
  $('ch-mudo').hidden = !CH.ativa; $('ch-encerrar').hidden = !CH.ativa;
  if (!CH.ativa) {
    $('ch-estado').textContent = 'Ligue para o consulente ouvir você (e ver, se escolher uma câmera) pelo mesmo link da mesa, no navegador. Quem estiver no link recebe um aviso para atender, com o microfone ou só ouvindo, e só entra se você aceitar. Use fone de ouvido: assim o TalkBack não vai para a chamada.';
    return;
  }
  const n = conectadas();
  $('ch-estado').textContent = 'Chamada ligada' + (CH.video ? ', com câmera' : ', só som') + '. ' +
    (n === 0 ? 'Ninguém atendeu ainda. Quem abrir o link recebe o aviso para atender.' : n === 1 ? 'Uma pessoa na chamada.' : n + ' pessoas na chamada.');
  const mic = CH.local && CH.local.getAudioTracks()[0];
  $('ch-mudo').textContent = mic && !mic.enabled ? 'Ligar o meu microfone' : 'Silenciar o meu microfone';
}

/** Liga a conexão de quem atende para esta leitura (se tiver link); desliga para outra sem link. */
function vigiarLink(l) {
  if (CH.ativa) return; // durante a chamada, fica a da chamada
  if (CH.leitura === l && CH.ws && linkValido(l)) return;
  fecharSocket();
  CH.leitura = l; CH.vendo = new Set();
  if (linkValido(l)) abrirSocketDaChamada();
  mostrarChamadaNoApp();
}
function fecharSocket() {
  const ws = CH.ws; CH.ws = null;
  if (ws) { try { ws.close(); } catch (e) { /* já */ } }
}
function abrirSocketDaChamada() {
  const l = CH.leitura;
  if (!linkValido(l)) return;
  const url = SERVIDOR_MESA.replace(/^http/, 'ws') + '/api/mesa/' + l.link.id + '/ao-vivo?papel=oraculista&s=' + encodeURIComponent(l.link.segredo);
  let ws;
  try { ws = new WebSocket(url); } catch (e) { return; }
  CH.ws = ws;
  ws.onopen = () => { CH.tentativas = 0; mostrarChamadaNoApp(); };
  ws.onmessage = (m) => {
    if (m.data === 'pong') return;
    let d; try { d = JSON.parse(m.data); } catch (e) { return; }
    if (d.pessoas) { CH.vendo = new Set(d.pessoas); d.pessoas.forEach(convidar); mostrarChamadaNoApp(); }
    else if (d.chegou) {
      CH.vendo.add(d.chegou); convidar(d.chegou); mostrarChamadaNoApp();
      if (telaAtual === 'mesa') falar('Uma pessoa abriu a mesa pelo link.' + (CH.vendo.size > 1 ? ' Agora são ' + CH.vendo.size + '.' : ''));
    } else if (d.saiu) {
      CH.vendo.delete(d.saiu);
      const naChamada = !!(CH.pessoas[d.saiu] && CH.pessoas[d.saiu].conectada);
      fecharPessoa(d.saiu, true); mostrarChamadaNoApp();
      if (telaAtual === 'mesa' && !naChamada) falar('Uma pessoa fechou a mesa.' + (CH.vendo.size ? ' Ficaram ' + CH.vendo.size + '.' : ''));
    }
    else if (d.de && d.sinal) sinalDoCliente(d.de, d.sinal);
    else if (d.chatHist || d.chat || d.chatCheio || d.chatDevagar || d.chatFechado) { if (window.chatChegou) window.chatChegou(d); }
  };
  ws.onclose = () => {
    if (CH.ws !== ws) return;
    CH.ws = null;
    if (!linkValido(CH.leitura)) return;
    CH.tentativas++;
    setTimeout(abrirSocketDaChamada, Math.min(20000, 1000 * Math.pow(2, CH.tentativas)));
  };
}
setInterval(() => { if (CH.ws && CH.ws.readyState === 1) CH.ws.send('ping'); }, 25000);

function convidar(id) {
  if (!CH.ativa || CH.pessoas[id]) return;
  mandarSinal(id, { tipo: 'chamando', video: CH.video });
}

async function sinalDoCliente(id, s) {
  if (!CH.ativa) return;
  if (s.tipo === 'atender') {
    // uma pergunta de cada vez
    CH.aprovando = CH.aprovando.then(() => aprovar(id, s));
    return;
  }
  if (s.tipo === 'entrar-ok') return;
  return sinalDePessoa(id, s);
}

async function aprovar(id, s) {
  if (!CH.ativa || !CH.vendo.has(id)) return;
  if (Object.keys(CH.pessoas).length >= limiteDaChamada()) {
    mandarSinal(id, { tipo: 'recusado', cheia: true });
    falar('Mais uma pessoa quis atender, mas a chamada já tem ' + limiteDaChamada() + (limiteDaChamada() === 1 ? ' pessoa' : ' pessoas') + ', o limite escolhido.', true);
    return;
  }
  if (CFG.vibrar) A.vibrarRitmo ? A.vibrarRitmo('0,60,120,60') : A.vibrar(80);
  // espera outra pergunta que esteja aberta
  while (dialogoAberto) await new Promise((ok) => setTimeout(ok, 300));
  const n = Object.keys(CH.pessoas).length;
  const sim = await perguntar('Uma pessoa quer entrar na chamada' + (s.mic ? ', com o microfone dela' : ', só ouvindo') + '. ' +
    (n ? 'Já há ' + n + (n === 1 ? ' pessoa' : ' pessoas') + ' na chamada. ' : '') + CH.vendo.size + (CH.vendo.size === 1 ? ' pessoa está' : ' pessoas estão') + ' com a mesa aberta. Deixar entrar?',
    { sim: 'Deixar entrar', nao: 'Não deixar' });
  if (!CH.ativa || !CH.vendo.has(id)) return;
  if (!sim) { mandarSinal(id, { tipo: 'recusado' }); falar('Entrada recusada.'); return; }
  await entrarNaChamada(id, s);
}

async function entrarNaChamada(id, s) {
  {
    fecharPessoa(id, false);
    const pc = new RTCPeerConnection({ iceServers: await iceDaChamada() });
    const pessoa = CH.pessoas[id] = { pc, mic: !!s.mic, conectada: false, audio: null };
    CH.local.getTracks().forEach((t) => pc.addTrack(t, CH.local));
    // sem o microfone do consulente, o som só vai; com ele, vai e volta
    pc.onicecandidate = (e) => { if (e.candidate) mandarSinal(id, { tipo: 'ice', c: e.candidate.toJSON() }); };
    pc.ontrack = (e) => {
      if (!pessoa.audio) { pessoa.audio = new Audio(); pessoa.audio.autoplay = true; }
      pessoa.audio.srcObject = e.streams[0] || new MediaStream([e.track]);
      pessoa.audio.play().catch(() => { /* toca quando der */ });
    };
    pc.onconnectionstatechange = () => {
      if (CH.pessoas[id] !== pessoa) return;
      if (pc.connectionState === 'connected' && !pessoa.conectada) {
        pessoa.conectada = true;
        falar('Uma pessoa entrou na chamada' + (pessoa.mic ? ' e pode falar com você.' : ', só ouvindo.') + (conectadas() > 1 ? ' Agora são ' + conectadas() + '.' : ''), true);
        if (CFG.vibrar) A.vibrar(40);
        if (window.chamandoParar) chamandoParar();
        if (window.somDeAviso) somDeAviso();
        mostrarChamadaNoApp();
      }
      if (pc.connectionState === 'failed') {
        falar('Uma pessoa não conseguiu se conectar à chamada: a internet de um dos lados bloqueou. Ela pode tentar outra rede.', true);
        fecharPessoa(id, false);
      }
    };
    try {
      const oferta = await pc.createOffer();
      await pc.setLocalDescription(oferta);
      mandarSinal(id, { tipo: 'oferta', sdp: pc.localDescription.sdp });
    } catch (e) { fecharPessoa(id, false); }
  }
}

async function sinalDePessoa(id, s) {
  const pessoa = CH.pessoas[id];
  if (!pessoa) return;
  if (s.tipo === 'resposta') {
    try {
      await pessoa.pc.setRemoteDescription({ type: 'answer', sdp: s.sdp });
      for (const c of (CH.fila[id] || []).splice(0)) { try { await pessoa.pc.addIceCandidate(c); } catch (e) { /* velho */ } }
    } catch (e) { fecharPessoa(id, false); }
  } else if (s.tipo === 'ice' && s.c) {
    if (pessoa.pc.remoteDescription) { try { await pessoa.pc.addIceCandidate(s.c); } catch (e) { /* velho */ } }
    else (CH.fila[id] = CH.fila[id] || []).push(s.c);
  } else if (s.tipo === 'desligou') {
    fecharPessoa(id, true);
  } else if (s.tipo === 'mic') {
    falar(s.ligado ? 'Uma pessoa ligou o microfone.' : 'Uma pessoa desligou o microfone.');
  }
}

function fecharPessoa(id, avisar) {
  const p = CH.pessoas[id];
  if (!p) return;
  delete CH.pessoas[id]; delete CH.fila[id];
  try { p.pc.close(); } catch (e) { /* já */ }
  if (p.audio) { p.audio.srcObject = null; }
  if (avisar && p.conectada) falar('Uma pessoa saiu da chamada.' + (conectadas() ? ' Ficaram ' + conectadas() + '.' : ''));
  mostrarChamadaNoApp();
}

async function ligarChamada() {
  const l = leituraNaMesa;
  if (!linkValido(l)) { falar('Antes, mande o link da mesa para o consulente.', true); return; }
  const cam = $('ch-camera').value;
  CFG.cameraChamada = cam; salvarCfg();
  falar('Ligando.');
  try {
    CH.local = await navigator.mediaDevices.getUserMedia({
      audio: { echoCancellation: true, noiseSuppression: true, autoGainControl: true },
      video: cam === 'nenhuma' ? false : { facingMode: { ideal: cam === 'traseira' ? 'environment' : 'user' }, width: { ideal: CFG.economia !== false ? 640 : 960 }, height: { ideal: CFG.economia !== false ? 360 : 540 }, frameRate: { ideal: CFG.economia !== false ? 15 : 20 } }
    });
  } catch (e) {
    falar('Não consegui usar o ' + (cam === 'nenhuma' ? 'microfone' : 'microfone ou a câmera') + ': ' + (e.message || e.name) + '.', true);
    return;
  }
  CH.video = CH.local.getVideoTracks().length > 0;
  if (CH.leitura !== l || !CH.ws) { fecharSocket(); CH.leitura = l; CH.vendo = new Set(); abrirSocketDaChamada(); }
  CH.ativa = true; CH.pessoas = {}; CH.fila = {};
  if (A.chamadaAtiva) A.chamadaAtiva(true);
  if (window.somAmbParar) somAmbParar(0.3); // o ambiente não toca por cima da chamada
  // quem já está com a mesa aberta recebe o aviso agora
  CH.vendo.forEach(convidar);
  mostrarChamadaNoApp();
  falar('Chamada ligada' + (CH.video ? ' com a câmera ' + (cam === 'traseira' ? 'de trás' : 'da frente') : '') + '. Quem estiver no link recebe o aviso para atender. Eu aviso quando alguém entrar.', true);
  setTimeout(() => $('ch-encerrar').focus(), 150);
  // o som de chamando, até alguém entrar
  if (window.chamandoComecar && !conectadas()) chamandoComecar();
}

function encerrarChamadaDoApp(avisar) {
  if (!CH.ativa) return;
  if (window.chamandoParar) chamandoParar();
  mandarSinal('todos', { tipo: 'fim' });
  Object.keys(CH.pessoas).forEach((id) => fecharPessoa(id, false));
  CH.ativa = false;
  if (CH.local) CH.local.getTracks().forEach((t) => t.stop());
  CH.local = null;
  if (A.chamadaAtiva) A.chamadaAtiva(false);
  mostrarChamadaNoApp();
  if (avisar) falar('Chamada encerrada.', true);
}

$('ch-ligar').onclick = ligarChamada;
$('ch-encerrar').onclick = () => { encerrarChamadaDoApp(true); setTimeout(() => $('ch-ligar').focus(), 150); };
$('ch-mudo').onclick = () => {
  const t = CH.local && CH.local.getAudioTracks()[0];
  if (!t) return;
  t.enabled = !t.enabled;
  falar(t.enabled ? 'Microfone ligado.' : 'Microfone silenciado. O consulente não ouve você.');
  mostrarChamadaNoApp();
};

// o quadro da chamada aparece junto com o link da mesa
const atualizarLinkAntesDaChamada = atualizarLinkNaMesa;
atualizarLinkNaMesa = (l) => { atualizarLinkAntesDaChamada(l); vigiarLink(l); mostrarChamadaNoApp(); };
$('ch-camera').value = CFG.cameraChamada || 'nenhuma';
$('ch-max').value = String(limiteDaChamada());
$('ch-max').onchange = () => { CFG.chamadaMax = Number($('ch-max').value); salvarCfg(); };
// apagar o link encerra a chamada
$('m-link-apagar').addEventListener('click', () => setTimeout(() => {
  if (linkValido(CH.leitura)) return;
  if (CH.ativa) encerrarChamadaDoApp(true);
  fecharSocket(); CH.vendo = new Set(); mostrarChamadaNoApp();
}, 1500));
