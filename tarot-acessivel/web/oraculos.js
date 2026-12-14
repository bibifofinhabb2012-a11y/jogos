// Oráculos rápidos: Ogham, sim ou não, pêndulo e carta do dia. Dados em oraculos-dados.js.
// Carregado depois de app.js e dados.js (usa $, A, CFG, falar, ir, aleatorio, guardar, guardado, PREPARAR, ctxAudio, saidaCartas, nomesTarot78, ligarSensor, pararSensor).
'use strict';

const OR_CHAVE_DIA = 'tarot.cartaDia';
let orUltimo = null, orUltimoLance = 0;

const orPerg = () => { const q = $('or-pergunta').value.trim(); return q ? 'Pergunta: ' + q + (/[.?!]$/.test(q) ? '' : '.') : ''; };
function orSom(tipo) {
  if (!CFG.som) return;
  const ac = ctxAudio(); if (!ac) return;
  const t0 = ac.currentTime, saida = saidaCartas(ac);
  const nota = (f, t, d, v) => {
    const o = ac.createOscillator(), g = ac.createGain();
    o.type = 'sine'; o.frequency.value = f;
    g.gain.setValueAtTime(0.001, t); g.gain.exponentialRampToValueAtTime(v, t + 0.01); g.gain.exponentialRampToValueAtTime(0.001, t + d);
    o.connect(g); g.connect(saida); o.start(t); o.stop(t + d + 0.02);
  };
  if (tipo === 'sim') { nota(660, t0, 0.25, 0.25); nota(880, t0 + 0.14, 0.4, 0.25); }
  else if (tipo === 'nao') { nota(440, t0, 0.25, 0.25); nota(330, t0 + 0.14, 0.45, 0.25); }
  else { nota(520, t0, 0.5, 0.2); }
}
function orVibrar() { if (!CFG.vibrar) return; if (!(A.vibrarEfeito && A.vibrarEfeito('tique', 3, 40))) A.vibrar(40); }

function orMostrar(r, som) {
  orUltimo = r;
  $('or-res-titulo').textContent = r.titulo;
  const box = $('or-res-texto'); box.innerHTML = '';
  r.partes.forEach((p) => { const el = document.createElement('p'); el.textContent = p; box.appendChild(el); });
  $('or-resultado').hidden = false;
  if (som) { orSom(som); orVibrar(); }
  falar(r.titulo + '. ' + r.partes.join(' '));
  setTimeout(() => $('or-res-titulo').focus(), 120);
}

// ---------------------------------------------------------------- Ogham
function orOgham(qtd) {
  const ids = OG_LETRAS.map((_, i) => i);
  for (let i = ids.length - 1; i > 0; i--) { const j = aleatorio(i + 1); [ids[i], ids[j]] = [ids[j], ids[i]]; }
  const pos = qtd === 3 ? ['Passado', 'Presente', 'Futuro'] : [''];
  const partes = ids.slice(0, qtd).map((i, k) => {
    const l = OG_LETRAS[i];
    return (pos[k] ? pos[k] + ': ' : '') + l[0] + ', letra da árvore ' + l[1] + '. ' + l[2];
  });
  partes.push('É um jogo de reflexão, não uma previsão.');
  return { titulo: qtd === 3 ? 'Ogham, três letras' : 'Ogham, uma letra', partes };
}

// ---------------------------------------------------------------- sim ou não
function orSimNao() {
  const talvez = $('or-talvez').checked;
  const n = aleatorio(talvez ? 6 : 2);
  const r = talvez && n >= 4 ? 'Talvez' : n % 2 ? 'Sim' : 'Não';
  const partes = [r + '.'];
  if (orPerg()) partes.unshift(orPerg());
  if (r === 'Talvez') partes.push('Sem resposta clara: reformule a pergunta ou espere.');
  return { som: { Sim: 'sim', 'Não': 'nao' }[r] || 'talvez', titulo: 'Sim ou não: ' + r, partes };
}

// ---------------------------------------------------------------- carta do dia
function orDescreverCarta(i) {
  const nomes = nomesTarot78(), nome = nomes[i];
  if (i < 22) return nome + ': ' + CD_MAIORES[i] + '.';
  const k = i - 22, naipe = CD_NAIPES[Math.floor(k / 14)], v = k % 14;
  if (v < 10) return nome + ': ' + CD_NUMEROS[v] + ', no campo de ' + naipe[1] + '.';
  return nome + ': ' + CD_CORTE[v - 10] + ', no campo de ' + naipe[1] + '.';
}
const orHoje = () => { const d = new Date(); return d.getFullYear() + '-' + (d.getMonth() + 1) + '-' + d.getDate(); };
function orCartaDia(refazer) {
  let g = guardado(OR_CHAVE_DIA, null);
  const novo = !g || g.dia !== orHoje();
  if (novo || refazer) { g = { dia: orHoje(), i: aleatorio(78) }; guardar(OR_CHAVE_DIA, g); }
  const partes = [orDescreverCarta(g.i), 'Carta de hoje: ela fica a mesma até amanhã. Pense em como o tema dela aparece no seu dia.'];
  return { titulo: 'Carta do dia', partes, nova: novo || refazer };
}

// ---------------------------------------------------------------- pêndulo
function orPendulo() {
  const n = aleatorio(10), k = n < 4 ? 0 : n < 8 ? 1 : n < 9 ? 2 : 3;
  const p = OR_PENDULO[k];
  return { titulo: 'Pêndulo: ' + p[0], partes: (orPerg() ? [orPerg()] : []).concat([p[1]]), som: ['sim', 'nao', 'talvez', 'talvez'][k] };
}
function orSensorLigar() { if (A.temAcelerometro() && $('or-sacudir').checked) ligarSensor('embaralhar'); }
window.orSacudida = (forca) => {
  if (telaAtual !== 'oraculos' || dialogoAberto || !$('or-sacudir').checked) return;
  if ((Number(forca) || 0) < 6 || performance.now() - orUltimoLance < 1600) return;
  orUltimoLance = performance.now();
  const r = orPendulo(); orMostrar(r, r.som);
};

PREPARAR.oraculos = () => {
  $('or-sacudir-caixa').hidden = !A.temAcelerometro();
  $('or-sacudir').checked = CFG.orSacudir !== false;
  $('or-resultado').hidden = true;
  orSensorLigar();
};

$('b-oraculos').onclick = () => ir('oraculos');
$('or-ogham1').onclick = () => orMostrar(orOgham(1));
$('or-ogham3').onclick = () => orMostrar(orOgham(3));
$('or-simnao').onclick = () => { const r = orSimNao(); orMostrar(r, r.som); };
$('or-pendulo').onclick = () => { orUltimoLance = performance.now(); const r = orPendulo(); orMostrar(r, r.som); };
$('or-carta').onclick = () => {
  const r = orCartaDia(false);
  if (!r.nova) r.partes.unshift('Você já tirou a carta de hoje.');
  orMostrar(r);
};
$('or-carta-nova').onclick = async () => {
  if (await perguntar('Tirar outra carta do dia? A de hoje será trocada.', { sim: 'Tirar outra', nao: 'Manter' })) orMostrar(orCartaDia(true));
};
$('or-sacudir').onchange = () => {
  CFG.orSacudir = $('or-sacudir').checked; salvarCfg();
  if ($('or-sacudir').checked) { orSensorLigar(); falar('Sacudir o celular consulta o pêndulo.'); } else { pararSensor(); falar('Sacudir desligado: use o botão.'); }
};
$('or-ouvir').onclick = () => { if (orUltimo) falar(orUltimo.titulo + '. ' + orUltimo.partes.join(' ')); };
$('or-mandar').onclick = () => { if (orUltimo) A.mandarTexto(orUltimo.titulo + '\n' + orUltimo.partes.join('\n')); };
