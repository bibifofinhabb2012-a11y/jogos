// Voz e sons do rádio virtual. Os sons iguais aos do aparelho só existem se forem gravados dele.
'use strict';

const Sons = (() => {
  const nomes = [['bipe', 'Bipe de tecla'], ...[...'0123456789'].map((n) => ['d' + n, 'Número ' + n]),
    ['menu', 'Palavra Menu'], ['confirma', 'Confirmar'], ['cancela', 'Cancelar ou sair'], ['freq', 'Modo frequência'], ['canal', 'Modo canal'],
    ...Virtual.NOMES.map((n, i) => ['m' + i, `Menu ${i}: ${n}`])];
  const gravados = new Map();
  let ctx = null, tocando = null, vez = 0, ocupadoGravando = false;
  const audio = () => (ctx = ctx || new AudioContext());

  // guarda no próprio navegador; sem isso, os sons valem só até fechar
  const banco = new Promise((ok) => {
    try {
      const p = indexedDB.open('radio-sons', 1);
      p.onupgradeneeded = () => p.result.createObjectStore('sons');
      p.onsuccess = () => ok(p.result);
      p.onerror = () => ok(null);
    } catch (e) { ok(null); }
  });
  const guardar = async (id, som) => {
    const b = await banco;
    if (!b) return;
    const loja = b.transaction('sons', 'readwrite').objectStore('sons');
    if (som) loja.put(som, id); else loja.delete(id);
  };
  banco.then((b) => {
    if (!b) return;
    b.transaction('sons').objectStore('sons').openCursor().onsuccess = (e) => {
      const c = e.target.result;
      if (!c) { rotular(); return; }
      gravados.set(c.key, c.value);
      c.continue();
    };
  });

  const vozLigada = () => $('voz-propria').checked && 'speechSynthesis' in window && speechSynthesis.getVoices().length > 0;

  function calar() {
    vez++;
    if ('speechSynthesis' in window) speechSynthesis.cancel();
    if (tocando) { try { tocando.stop(); } catch (e) { /* já parou */ } tocando = null; }
  }
  function tocar(id) {
    const s = gravados.get(id);
    if (!s) return Promise.resolve(false);
    return new Promise((ok) => {
      const c = audio(), b = c.createBuffer(1, s.amostras.length, s.taxa), f = c.createBufferSource();
      b.copyToChannel(s.amostras, 0);
      f.buffer = b; f.connect(c.destination);
      f.onended = () => ok(true);
      tocando = f; f.start();
    });
  }
  function tom(hz, seg) {
    const c = audio(), o = c.createOscillator(), g = c.createGain();
    o.frequency.value = hz; g.gain.value = 0.08;
    o.connect(g).connect(c.destination);
    o.start(); o.stop(c.currentTime + seg);
  }

  // bipe, depois a palavra do rádio (se gravada), depois o texto em português
  async function dizer(texto, id, comBipe) {
    calar();
    const minha = vez;
    $('visor-virtual').textContent = texto;
    try {
      if (comBipe && !gravados.has(id) && !(await tocar('bipe'))) tom(1200, 0.05);
      if (id) await tocar(id);
    } catch (e) { /* sem áudio, segue só a fala */ }
    if (minha !== vez) return;
    if (!vozLigada()) { falar(texto); return; }
    const u = new SpeechSynthesisUtterance(texto);
    u.lang = 'pt-BR'; u.rate = 1.1;
    speechSynthesis.speak(u);
  }

  // corta o silêncio do começo e do fim
  function aparar(amostras, taxa) {
    let pico = 0;
    for (const x of amostras) pico = Math.max(pico, Math.abs(x));
    if (pico < 0.02) return null;
    const corte = pico * 0.08, folga = Math.round(taxa * 0.03);
    let de = 0, ate = amostras.length - 1;
    while (Math.abs(amostras[de]) < corte) de++;
    while (Math.abs(amostras[ate]) < corte) ate--;
    return amostras.slice(Math.max(de - folga, 0), ate + folga);
  }
  const esperar = (ms) => new Promise((ok) => setTimeout(ok, ms));
  async function gravar() {
    if (ocupadoGravando) return;
    ocupadoGravando = true;
    calar();
    const id = $('som-item').value;
    let fluxo = null;
    try {
      const entrada = $('entrada').value;
      fluxo = await navigator.mediaDevices.getUserMedia({ audio: { deviceId: entrada ? { exact: entrada } : undefined, echoCancellation: false, noiseSuppression: false, autoGainControl: false } });
      falar('Depois do bipe, faça o som no rádio.');
      await esperar(3000);
      tom(880, 0.15);
      await esperar(300);
      const g = new MediaRecorder(fluxo), partes = [];
      g.ondataavailable = (e) => partes.push(e.data);
      const fim = new Promise((ok) => { g.onstop = ok; });
      g.start(); await esperar(3000); g.stop(); await fim;
      const b = await audio().decodeAudioData(await new Blob(partes).arrayBuffer());
      const amostras = aparar(b.getChannelData(0), b.sampleRate);
      if (!amostras) { falar('Não ouvi nada. Aumente o volume do rádio ou confira a entrada de áudio e grave de novo.'); return; }
      const som = { amostras, taxa: b.sampleRate };
      gravados.set(id, som);
      await guardar(id, som);
      rotular();
      await tocar(id);
      const prox = nomes[nomes.findIndex((n) => n[0] === id) + 1];
      if (prox) $('som-item').value = prox[0];
      falar('Gravado.' + (prox ? ' Próximo: ' + prox[1] + '.' : ' Era o último.'));
    } catch (e) {
      falar('Não consegui gravar. Motivo provável: microfone bloqueado no navegador ou nenhuma entrada ligada. ' + e.message);
    } finally {
      if (fluxo) fluxo.getTracks().forEach((t) => t.stop());
      ocupadoGravando = false;
    }
  }

  function rotular() {
    const s = $('som-item'), atual = s.value;
    s.textContent = '';
    for (const [id, nome] of nomes) s.add(new Option(nome + (gravados.has(id) ? ', gravado' : ''), id));
    if (atual) s.value = atual;
    $('som-total').textContent = `${gravados.size} de ${nomes.length} sons gravados.`;
  }

  rotular();
  try { $('voz-propria').checked = localStorage.getItem('vozPropria') !== 'nao'; } catch (e) { /* sem armazenamento */ }
  $('voz-propria').addEventListener('change', () => {
    calar();
    try { localStorage.setItem('vozPropria', $('voz-propria').checked ? 'sim' : 'nao'); } catch (e) { /* sem armazenamento */ }
  });
  if (window.Cabo || !navigator.mediaDevices || !window.MediaRecorder) $('meus-sons').hidden = true;
  $('bt-meus-sons').addEventListener('click', () => {
    const abrir = $('painel-sons').hidden;
    $('painel-sons').hidden = !abrir;
    $('bt-meus-sons').setAttribute('aria-expanded', String(abrir));
  });
  $('bt-som-gravar').addEventListener('click', gravar);
  $('bt-som-ouvir').addEventListener('click', async () => { calar(); if (!(await tocar($('som-item').value))) falar('Esse ainda não foi gravado.'); });
  $('bt-som-apagar').addEventListener('click', async () => {
    const id = $('som-item').value;
    gravados.delete(id); await guardar(id, null); rotular(); falar('Som apagado.');
  });

  return { dizer, calar };
})();
