// Chamada de som (e vídeo, se quiser) com quem está no link da mesa (versão 1.14).
// WebRTC direto entre o app e o navegador de cada pessoa; o servidor da mesa só passa os sinais pelo WebSocket.
// Caminho de reserva (TURN): o mesmo do Voz Inteira, pedido ao servidor de nomes dele.

const TURN_CHAMADA = window.__turnChamada || 'https://voz-inteira-nomes.vozinteira-5b829372.workers.dev/turn';
const STUN_CHAMADA = [{ urls: ['stun:stun.l.google.com:19302', 'stun:stun.cloudflare.com:3478'] }];
const MAX_NA_CHAMADA = 6;
const CH = { ativa: false, ws: null, local: null, video: false, pessoas: {}, fila: {}, tentativas: 0, turn: null, leitura: null };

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
  $('ch-ligar').hidden = CH.ativa;
  $('ch-camera').hidden = CH.ativa; $('ch-camera').previousElementSibling.hidden = CH.ativa;
  $('ch-mudo').hidden = !CH.ativa; $('ch-encerrar').hidden = !CH.ativa;
  if (!CH.ativa) {
    $('ch-estado').textContent = 'Ligue para o cliente ouvir você (e ver, se escolher uma câmera) pelo mesmo link da mesa, no navegador. Quem estiver no link recebe um aviso para atender, com o microfone ou só ouvindo. Use fone de ouvido: assim o TalkBack não vai para a chamada.';
    return;
  }
  const n = conectadas();
  $('ch-estado').textContent = 'Chamada ligada' + (CH.video ? ', com câmera' : ', só som') + '. ' +
    (n === 0 ? 'Ninguém atendeu ainda. Quem abrir o link recebe o aviso para atender.' : n === 1 ? 'Uma pessoa na chamada.' : n + ' pessoas na chamada.');
  const mic = CH.local && CH.local.getAudioTracks()[0];
  $('ch-mudo').textContent = mic && !mic.enabled ? 'Ligar o meu microfone' : 'Silenciar o meu microfone';
}

function abrirSocketDaChamada() {
  const l = CH.leitura;
  if (!CH.ativa || !linkValido(l)) return;
  const url = SERVIDOR_MESA.replace(/^http/, 'ws') + '/api/mesa/' + l.link.id + '/ao-vivo?papel=oraculista&s=' + encodeURIComponent(l.link.segredo);
  let ws;
  try { ws = new WebSocket(url); } catch (e) { return; }
  CH.ws = ws;
  ws.onopen = () => { CH.tentativas = 0; };
  ws.onmessage = (m) => {
    if (m.data === 'pong') return;
    let d; try { d = JSON.parse(m.data); } catch (e) { return; }
    if (d.pessoas) d.pessoas.forEach(convidar);
    else if (d.chegou) convidar(d.chegou);
    else if (d.saiu) fecharPessoa(d.saiu, true);
    else if (d.de && d.sinal) sinalDoCliente(d.de, d.sinal);
  };
  ws.onclose = () => {
    if (CH.ws !== ws) return;
    CH.ws = null;
    if (!CH.ativa) return;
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
    if (Object.keys(CH.pessoas).length >= MAX_NA_CHAMADA) { falar('Mais uma pessoa quis atender, mas a chamada já está cheia.'); return; }
    fecharPessoa(id, false);
    const pc = new RTCPeerConnection({ iceServers: await iceDaChamada() });
    const pessoa = CH.pessoas[id] = { pc, mic: !!s.mic, conectada: false, audio: null };
    CH.local.getTracks().forEach((t) => pc.addTrack(t, CH.local));
    // sem o microfone do cliente, o som só vai; com ele, vai e volta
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
    return;
  }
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
  if (!linkValido(l)) { falar('Antes, mande o link da mesa para o cliente.', true); return; }
  const cam = $('ch-camera').value;
  CFG.cameraChamada = cam; salvarCfg();
  falar('Ligando.');
  try {
    CH.local = await navigator.mediaDevices.getUserMedia({
      audio: { echoCancellation: true, noiseSuppression: true, autoGainControl: true },
      video: cam === 'nenhuma' ? false : { facingMode: { ideal: cam === 'traseira' ? 'environment' : 'user' }, width: { ideal: 960 }, height: { ideal: 540 }, frameRate: { ideal: 20 } }
    });
  } catch (e) {
    falar('Não consegui usar o ' + (cam === 'nenhuma' ? 'microfone' : 'microfone ou a câmera') + ': ' + (e.message || e.name) + '.', true);
    return;
  }
  CH.video = CH.local.getVideoTracks().length > 0;
  CH.ativa = true; CH.leitura = l; CH.pessoas = {}; CH.fila = {};
  if (A.chamadaAtiva) A.chamadaAtiva(true);
  abrirSocketDaChamada();
  mostrarChamadaNoApp();
  falar('Chamada ligada' + (CH.video ? ' com a câmera ' + (cam === 'traseira' ? 'de trás' : 'da frente') : '') + '. Quem estiver no link recebe o aviso para atender. Eu aviso quando alguém entrar.', true);
  setTimeout(() => $('ch-encerrar').focus(), 150);
}

function encerrarChamadaDoApp(avisar) {
  if (!CH.ativa) return;
  mandarSinal('todos', { tipo: 'fim' });
  Object.keys(CH.pessoas).forEach((id) => fecharPessoa(id, false));
  CH.ativa = false;
  if (CH.local) CH.local.getTracks().forEach((t) => t.stop());
  CH.local = null;
  const ws = CH.ws; CH.ws = null;
  if (ws) setTimeout(() => { try { ws.close(); } catch (e) { /* já */ } }, 300);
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
  falar(t.enabled ? 'Microfone ligado.' : 'Microfone silenciado. O cliente não ouve você.');
  mostrarChamadaNoApp();
};

// o quadro da chamada aparece junto com o link da mesa
const atualizarLinkAntesDaChamada = atualizarLinkNaMesa;
atualizarLinkNaMesa = (l) => { atualizarLinkAntesDaChamada(l); mostrarChamadaNoApp(); };
$('ch-camera').value = CFG.cameraChamada || 'nenhuma';
// apagar o link encerra a chamada
$('m-link-apagar').addEventListener('click', () => setTimeout(() => { if (CH.ativa && !linkValido(CH.leitura)) encerrarChamadaDoApp(true); }, 1500));
