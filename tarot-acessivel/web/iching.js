// I Ching (Ânima 1.31): consulta com três moedas, uma linha por toque ou sacudida, de baixo para cima.
// Soma de três moedas (cara 3, coroa 2): 6 yin que muda, 7 yang, 8 yin, 9 yang que muda.
// Carregado depois de app.js (usa $, A, CFG, falar, ir, aleatorio, guardar, guardado, ctxAudio, saidaCartas).
'use strict';

let icLinhas = [];          // [{ soma, caras }] de baixo para cima
let icSoLeitura = null;     // consulta antiga aberta só para ouvir
let icUltimoLance = 0;
const IC_CHAVE = 'tarot.iching';

const icTrig = (id) => IC_TRIGRAMAS[id];
const icYang = (soma) => soma === 7 || soma === 9;
const icMuda = (soma) => soma === 6 || soma === 9;
const icNomeLinha = (soma) => ({ 6: 'yin que muda', 7: 'yang', 8: 'yin', 9: 'yang que muda' })[soma];
const icMoedas = (caras) => ['três coroas', 'uma cara e duas coroas', 'duas caras e uma coroa', 'três caras'][caras];

/** Acha o hexagrama pelas seis linhas (1 yang, 0 yin) de baixo para cima. */
function icAcharHexagrama(bits) {
  const k = bits.join('');
  return IC_HEXAGRAMAS.find((h) => icTrig(h[1]).linhas.concat(icTrig(h[2]).linhas).join('') === k);
}
const icLista = (nums) => nums.length === 1 ? String(nums[0]) : nums.slice(0, -1).join(', ') + ' e ' + nums[nums.length - 1];

// Modo experimental "leitura em partes" (ideia do I Ching-VOX, do DOSVOX). Desligado, nada muda.
const icEmPartes = () => CFG.icPartes === true;
// Texto próprio para quando as seis linhas mudam nos hexagramas 1 e 2 (só no modo experimental).
const IC_TODAS = {
  1: 'As seis linhas mudam: toda a força vira acolhimento. Há muita capacidade junta e ninguém precisa mandar. Vai bem quem é forte sem querer ser o primeiro.',
  2: 'As seis linhas mudam: quem acolhia ganha força para conduzir. O que dá certo é a constância: mantenha a mesma lealdade agora que pode liderar.'
};

/** Tudo o que a consulta diz, pronto para falar e para mostrar. */
function icResultado(linhas) {
  const bits = linhas.map((l) => (icYang(l.soma) ? 1 : 0));
  const h = icAcharHexagrama(bits);
  const mudam = linhas.map((l, i) => (icMuda(l.soma) ? i + 1 : 0)).filter(Boolean);
  const r = { h, mudam, partes: [] };
  r.partes.push('Hexagrama ' + h[0] + ', ' + h[3] + '. ' + icTrig(h[2]).nome + ' sobre ' + icTrig(h[1]).nome + '.');
  r.partes.push(h[4]);
  if (!mudam.length) {
    r.partes.push('Nenhuma linha muda.');
  } else {
    const novo = icAcharHexagrama(linhas.map((l) => (icMuda(l.soma) ? 1 - (icYang(l.soma) ? 1 : 0) : (icYang(l.soma) ? 1 : 0))));
    r.novo = novo;
    r.partes.push((mudam.length === 1 ? 'A linha que muda é a ' : 'As linhas que mudam são a ') + icLista(mudam) + ', contando de baixo para cima.');
    mudam.forEach((n) => r.partes.push('Linha ' + n + ': ' + IC_LINHAS[h[0] - 1][n - 1]));
    if (icEmPartes() && mudam.length === 6 && IC_TODAS[h[0]]) r.partes.push(IC_TODAS[h[0]]);
    r.partes.push('Ele muda para o hexagrama ' + novo[0] + ', ' + novo[3] + '. ' + icTrig(novo[2]).nome + ' sobre ' + icTrig(novo[1]).nome + '. ' + novo[4]);
  }
  // o último item de partes, quando há mudança, é o segundo hexagrama
  r.sit = r.partes.slice(0, 2);
  r.cons = mudam.length ? r.partes.slice(2, -1) : ['Nenhuma linha muda: a situação fala por si.'];
  r.rumo = mudam.length ? r.partes.slice(-1) : ['Sem linha que muda, não há segundo hexagrama: o caminho é o da própria situação.'];
  return r;
}
/** O que se fala ao abrir o resultado: tudo, ou só o nome do hexagrama no modo em partes. */
const icFalaResultado = (r) => (icEmPartes() ? r.partes[0] + ' Escolha: Situação, Conselhos ou Para onde vai.' : r.partes.join(' '));
function icParagrafos(box, textos) {
  box.innerHTML = '';
  textos.forEach((p) => { const el = document.createElement('p'); el.textContent = p; box.appendChild(el); });
}
function icParte(qual) {
  const linhas = icSoLeitura ? icSoLeitura.linhas : icLinhas;
  if (linhas.length < 6) return;
  const r = icResultado(linhas), textos = qual === 'tudo' ? r.partes : r[qual];
  icParagrafos($('ic-parte-texto'), textos);
  falar(textos.join(' '));
}

function icFalaLinha(l, n) { return 'Linha ' + n + ': ' + icMoedas(l.caras) + ', soma ' + l.soma + ', ' + icNomeLinha(l.soma) + '.'; }

// ---------------------------------------------------------------- som e vibração
function icSomMoedas() {
  if (!CFG.som) return;
  const ac = ctxAudio(); if (!ac) return;
  const t0 = ac.currentTime, saida = saidaCartas(ac);
  [0, 0.07, 0.15].forEach((atraso, k) => {
    const t = t0 + atraso + aleatorio(20) / 1000, f = 2300 + aleatorio(900) + k * 120;
    [f, f * 1.51].forEach((fr, j) => {
      const o = ac.createOscillator(), g = ac.createGain();
      o.type = 'sine'; o.frequency.value = fr;
      g.gain.setValueAtTime(0.001, t); g.gain.exponentialRampToValueAtTime(j ? 0.12 : 0.25, t + 0.004); g.gain.exponentialRampToValueAtTime(0.001, t + 0.28);
      o.connect(g); g.connect(saida); o.start(t); o.stop(t + 0.3);
    });
  });
}
function icVibrar() { if (!CFG.vibrar) return; if (!(A.vibrarEfeito && A.vibrarEfeito('tique', 3, 40))) A.vibrar(40); }

// ---------------------------------------------------------------- a tela
const icConsultas = () => guardado(IC_CHAVE, []);

function icMostrarLinhas(linhas) {
  const ol = $('ic-linhas'); ol.innerHTML = '';
  linhas.forEach((l, i) => { const li = document.createElement('li'); li.textContent = icFalaLinha(l, i + 1); ol.appendChild(li); });
  $('ic-linhas-titulo').hidden = !linhas.length;
}

function icAtualizar() {
  const linhas = icSoLeitura ? icSoLeitura.linhas : icLinhas, completa = linhas.length >= 6;
  icMostrarLinhas(linhas);
  $('ic-jogar').hidden = completa || !!icSoLeitura;
  $('ic-jogar').textContent = 'Jogar as moedas: linha ' + (linhas.length + 1) + ' de 6';
  $('ic-pergunta-caixa').hidden = completa || !!icSoLeitura;
  $('ic-resultado').hidden = !completa;
  $('ic-nova').hidden = !(completa || linhas.length || icSoLeitura);
  $('ic-nova').textContent = icSoLeitura || completa ? 'Nova consulta' : 'Recomeçar do zero';
  $('ic-sacudir-caixa').hidden = !A.temAcelerometro() || completa || !!icSoLeitura;
  if (completa) {
    const r = icResultado(linhas);
    $('ic-res-titulo').textContent = 'Hexagrama ' + r.h[0] + ', ' + r.h[3];
    icParagrafos($('ic-res-texto'), r.partes.slice(1));
    $('ic-res-texto').hidden = icEmPartes();
    $('ic-partes').hidden = !icEmPartes();
    $('ic-parte-texto').innerHTML = '';
    const q = icSoLeitura ? icSoLeitura.pergunta : $('ic-pergunta').value.trim();
    $('ic-res-pergunta').textContent = q ? 'Pergunta: ' + q : '';
    $('ic-res-pergunta').hidden = !q;
    icDesenhar(linhas, r);
  }
}

PREPARAR.iching = () => {
  $('ic-sacudir').checked = CFG.icSacudir !== false;
  $('ic-modo-partes').checked = icEmPartes();
  icSoLeitura = null;
  $('ic-anteriores-lista').hidden = true; $('ic-anteriores').textContent = 'Resultados antigos (' + icConsultas().length + ')';
  $('ic-anteriores').hidden = !icConsultas().length;
  icAtualizar();
  icLigarSensor();
};
function icLigarSensor() { if (A.temAcelerometro() && $('ic-sacudir').checked && icLinhas.length < 6 && !icSoLeitura) ligarSensor('embaralhar'); }

function icJogar() {
  if (icSoLeitura || icLinhas.length >= 6) return;
  icUltimoLance = performance.now();
  let caras = 0;
  for (let i = 0; i < 3; i++) if (aleatorio(2) === 1) caras++;
  const soma = caras * 3 + (3 - caras) * 2;
  const l = { soma, caras };
  icLinhas.push(l);
  icSomMoedas(); icVibrar();
  if (icLinhas.length >= 6) pararSensor();
  icAtualizar();
  if (icLinhas.length < 6) { falar(icFalaLinha(l, icLinhas.length)); return; }
  guardarConsulta();
  const r = icResultado(icLinhas);
  falar(icFalaLinha(l, 6) + ' ' + icFalaResultado(r));
  setTimeout(() => $('ic-res-titulo').focus(), 120);
}
function guardarConsulta() {
  const lista = icConsultas();
  lista.unshift({ id: Date.now(), data: Date.now(), pergunta: $('ic-pergunta').value.trim(), linhas: icLinhas.map((l) => ({ soma: l.soma, caras: l.caras })) });
  if (lista.length > 100) lista.length = 100;
  guardar(IC_CHAVE, lista);
}
window.icSacudida = (forca) => {
  if (telaAtual !== 'iching' || icSoLeitura || icLinhas.length >= 6 || dialogoAberto || !$('ic-sacudir').checked) return;
  if ((Number(forca) || 0) < 6 || performance.now() - icUltimoLance < 1600) return;
  icJogar();
};

$('b-iching').onclick = () => ir('iching');
$('ic-jogar').onclick = icJogar;
$('ic-sacudir').onchange = () => {
  CFG.icSacudir = $('ic-sacudir').checked; salvarCfg();
  if ($('ic-sacudir').checked) { icLigarSensor(); falar('Sacudir o celular joga as moedas.'); } else { pararSensor(); falar('Sacudir desligado: use o botão.'); }
};
$('ic-modo-partes').onchange = () => {
  CFG.icPartes = $('ic-modo-partes').checked; salvarCfg();
  icAtualizar();
  falar(CFG.icPartes ? 'Leitura em partes ligada. É experimental.' : 'Leitura em partes desligada.');
};
$('ic-p-sit').onclick = () => icParte('sit');
$('ic-p-cons').onclick = () => icParte('cons');
$('ic-p-rumo').onclick = () => icParte('rumo');
$('ic-p-tudo').onclick = () => icParte('tudo');
$('ic-nova').onclick = () => {
  icLinhas = []; icSoLeitura = null; $('ic-pergunta').value = '';
  icAtualizar(); icLigarSensor();
  falar('Nova consulta. Pense na pergunta e jogue as moedas.');
  setTimeout(() => ($('ic-pergunta').offsetParent ? $('ic-pergunta') : $('ic-jogar')).focus(), 100);
};
$('ic-anteriores').onclick = () => {
  const lista = $('ic-anteriores-lista');
  if (!lista.hidden) { lista.hidden = true; return; }
  lista.innerHTML = '';
  icConsultas().forEach((c) => {
    const r = icResultado(c.linhas), li = document.createElement('li'), b = document.createElement('button');
    const d = new Date(c.data);
    b.textContent = d.toLocaleDateString('pt-BR') + ', ' + d.toLocaleTimeString('pt-BR', { hour: '2-digit', minute: '2-digit' }) + ': hexagrama ' + r.h[0] + ', ' + r.h[3] + (r.novo ? ', muda para ' + r.novo[0] : '') + (c.pergunta ? '. ' + c.pergunta : '');
    b.onclick = () => {
      pararSensor(); icSoLeitura = c; icAtualizar(); lista.hidden = true;
      falar(icFalaResultado(r));
      setTimeout(() => $('ic-res-titulo').focus(), 120);
    };
    li.appendChild(b); lista.appendChild(li);
  });
  lista.hidden = false;
  const primeiro = lista.querySelector('button'); if (primeiro) primeiro.focus();
};

// ---------------------------------------------------------------- imagem (só visual; o texto diz tudo)
function icDesenhar(linhas, r) {
  const cv = $('ic-canvas'), dois = !!r.novo, W = dois ? 960 : 520, H = 700;
  cv.width = W; cv.height = H;
  const ctx = cv.getContext('2d');
  if (typeof snrFundo === 'function') snrFundo(ctx, W, H, true); else { ctx.fillStyle = '#1d1530'; ctx.fillRect(0, 0, W, H); }
  ctx.strokeStyle = '#d4af37'; ctx.lineWidth = 3; ctx.strokeRect(14, 14, W - 28, H - 28);
  ctx.strokeStyle = 'rgba(212,175,55,0.4)'; ctx.lineWidth = 1.5; ctx.strokeRect(24, 24, W - 48, H - 48);
  const hexa = (cx, bits, marcas, titulo) => {
    const larg = 300, alt = 46, passo = 76, topo = 120;
    for (let i = 0; i < 6; i++) {
      const y = topo + (5 - i) * passo;
      ctx.fillStyle = '#f6eedc';
      if (bits[i]) ctx.fillRect(cx - larg / 2, y, larg, alt);
      else { ctx.fillRect(cx - larg / 2, y, larg * 0.42, alt); ctx.fillRect(cx + larg / 2 - larg * 0.42, y, larg * 0.42, alt); }
      if (marcas && marcas[i]) {
        ctx.strokeStyle = '#d4af37'; ctx.lineWidth = 6; const mx = cx + larg / 2 + 34, my = y + alt / 2;
        ctx.beginPath();
        if (bits[i]) ctx.arc(mx, my, 14, 0, Math.PI * 2);
        else { ctx.moveTo(mx - 13, my - 13); ctx.lineTo(mx + 13, my + 13); ctx.moveTo(mx + 13, my - 13); ctx.lineTo(mx - 13, my + 13); }
        ctx.stroke();
      }
    }
    ctx.fillStyle = '#d4af37'; ctx.font = '700 40px Cinzel, serif'; ctx.textAlign = 'center';
    ctx.fillText(titulo[0], cx, 70); ctx.font = '32px "Cormorant Garamond", serif'; ctx.fillStyle = '#f6eedc'; ctx.fillText(titulo[1], cx, topo + 6 * passo + 40);
  };
  const bits = linhas.map((l) => (icYang(l.soma) ? 1 : 0)), marcas = linhas.map((l) => icMuda(l.soma));
  hexa(dois ? 250 : W / 2 - 20, bits, marcas, [String(r.h[0]), r.h[3]]);
  if (dois) {
    const bits2 = linhas.map((l) => (icMuda(l.soma) ? 1 - (icYang(l.soma) ? 1 : 0) : (icYang(l.soma) ? 1 : 0)));
    ctx.fillStyle = '#d4af37'; ctx.font = '700 60px Cinzel, serif'; ctx.textAlign = 'center'; ctx.fillText('→', W / 2, H / 2);
    hexa(710, bits2, null, [String(r.novo[0]), r.novo[3]]);
  }
}
function icTextoCompartilhar() {
  const linhas = icSoLeitura ? icSoLeitura.linhas : icLinhas, q = icSoLeitura ? icSoLeitura.pergunta : $('ic-pergunta').value.trim();
  return 'I Ching' + (q ? ' — ' + q : '') + '\n' + icResultado(linhas).partes.join('\n');
}
const icNomeArquivo = () => 'I Ching - ' + new Date().toISOString().slice(0, 10);
$('ic-mandar').onclick = () => { A.mandarImagem($('ic-canvas').toDataURL('image/jpeg', 0.9), icTextoCompartilhar(), icNomeArquivo()); };
$('ic-guardar').onclick = () => { A.guardarImagem($('ic-canvas').toDataURL('image/jpeg', 0.9), icNomeArquivo()); };
