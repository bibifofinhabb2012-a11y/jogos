// Ânima: sinos feitos na hora (sem arquivo de som). Usado pelo app e pela página do consulente (link da mesa).
// Uma tigela tibetana tem parciais que não são múltiplos exatos da nota de baixo; cada parcial vem em par,
// levemente desafinado, e o par "bate" (o uó-uó). A batida da baqueta é um ruído curto filtrado.
'use strict';
(function () {
  const SINOS = {
    // Tigela grave: fundo e cheio, uns 3 segundos
    'tigela-eletronica': {
      base: 196, dur: 3.4, ataque: 0.004, baqueta: { freq: 900, q: 0.7, vol: 0.35, dur: 0.05 },
      parciais: [
        { r: 1, vol: 0.55, decai: 2.6, bate: 1.3 },
        { r: 2.72, vol: 0.32, decai: 1.9, bate: 2.1 },
        { r: 5.12, vol: 0.16, decai: 1.2, bate: 3.0 },
        { r: 8.21, vol: 0.07, decai: 0.7, bate: 4.2 }
      ]
    },
    // Sino claro: agudo e brilhante, como um sininho de templo
    'sino-eletronico': {
      base: 1046, dur: 3.2, ataque: 0.002, baqueta: { freq: 5200, q: 1.2, vol: 0.18, dur: 0.02 },
      parciais: [
        { r: 1, vol: 0.45, decai: 2.4, bate: 5.5 },
        { r: 2.76, vol: 0.22, decai: 1.5, bate: 7.0 },
        { r: 5.4, vol: 0.1, decai: 0.8, bate: 9.0 },
        { r: 0.5, vol: 0.12, decai: 2.8, bate: 0.8 }
      ]
    }
  };

  /** Desenha o sino num AudioBuffer (renderização fora do tempo real: sai igual em todo aparelho). */
  async function renderizarSino(nome, taxa) {
    const s = SINOS[nome] || SINOS['tigela-eletronica'];
    taxa = taxa || 44100;
    const OAC = window.OfflineAudioContext || window.webkitOfflineAudioContext;
    const ac = new OAC(2, Math.ceil(taxa * s.dur), taxa);
    const mestre = ac.createGain();
    mestre.gain.setValueAtTime(1, 0);
    mestre.gain.setValueAtTime(1, s.dur - 0.6);
    mestre.gain.linearRampToValueAtTime(0, s.dur);
    mestre.connect(ac.destination);
    s.parciais.forEach((p, i) => {
      [-1, 1].forEach((lado) => {
        const o = ac.createOscillator(), g = ac.createGain(), pan = ac.createStereoPanner ? ac.createStereoPanner() : null;
        o.type = 'sine';
        o.frequency.value = s.base * p.r + lado * p.bate / 2;
        g.gain.setValueAtTime(0, 0);
        g.gain.linearRampToValueAtTime(p.vol / 2, s.ataque + i * 0.002);
        g.gain.setTargetAtTime(0, s.ataque, p.decai / 3);
        o.connect(g);
        if (pan) { pan.pan.value = lado * 0.25; g.connect(pan); pan.connect(mestre); } else g.connect(mestre);
        o.start(0); o.stop(s.dur);
      });
    });
    // a baqueta encostando
    const b = s.baqueta, n = Math.ceil(taxa * b.dur), buf = ac.createBuffer(1, n, taxa), d = buf.getChannelData(0);
    for (let i = 0; i < n; i++) d[i] = (Math.random() * 2 - 1) * Math.pow(1 - i / n, 3);
    const f = ac.createBufferSource(), filtro = ac.createBiquadFilter(), gb = ac.createGain();
    f.buffer = buf; filtro.type = 'bandpass'; filtro.frequency.value = b.freq; filtro.Q.value = b.q; gb.gain.value = b.vol;
    f.connect(filtro); filtro.connect(gb); gb.connect(mestre); f.start(0);
    return ac.startRendering();
  }

  const cache = {};
  /** Toca um AudioBuffer (ou o sino pelo nome) no contexto dado, com volume de 0 a 1. Devolve a duração. */
  async function tocarSino(ac, nomeOuBuffer, volume, destino) {
    let buf = nomeOuBuffer;
    if (typeof nomeOuBuffer === 'string') buf = cache[nomeOuBuffer] || (cache[nomeOuBuffer] = await renderizarSino(nomeOuBuffer, ac.sampleRate));
    const f = ac.createBufferSource(), g = ac.createGain();
    f.buffer = buf; g.gain.value = volume == null ? 0.8 : volume;
    f.connect(g); g.connect(destino || ac.destination);
    f.start();
    return buf.duration;
  }

  window.SINOS_ELETRONICOS = Object.keys(SINOS);
  window.renderizarSino = renderizarSino;
  window.tocarSino = tocarSino;
})();
