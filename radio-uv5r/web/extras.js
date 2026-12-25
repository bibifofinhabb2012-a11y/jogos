// Telas de ajustes, rádio virtual e escuta. Usa o que app.js define (dados, falar, mostrar, carregar).
'use strict';

// ---------------------------------------------------------------- ajustes
function montarAjustes() {
  const caixa = $('lista-ajustes');
  caixa.textContent = '';
  const grupos = {};
  for (const a of Ajustes.lista) (grupos[a.grupo] = grupos[a.grupo] || []).push(a);
  for (const [nome, itens] of Object.entries(grupos)) {
    const h = document.createElement('h2');
    h.textContent = nome;
    caixa.appendChild(h);
    for (const a of itens) {
      const rotulo = document.createElement('label');
      rotulo.textContent = a.rotulo;
      rotulo.htmlFor = 'aj-' + a.id;
      const campo = document.createElement(a.texto ? 'input' : 'select');
      campo.id = 'aj-' + a.id;
      if (a.texto) {
        campo.maxLength = a.max;
        campo.autocomplete = 'off';
        campo.value = a.ler(dados);
      } else {
        Ajustes.opcoes(dados, a).forEach((o, i) => campo.add(new Option(o, i)));
        if (a.ler(dados) === null) campo.add(new Option('Desconhecido, não mexer', -1));
        campo.value = a.ler(dados) === null ? -1 : a.ler(dados);
      }
      campo.addEventListener('change', () => {
        try {
          if (a.texto) { a.por(dados, campo.value); campo.value = a.ler(dados); }
          else if (campo.value !== '-1') a.por(dados, Number(campo.value));
        } catch (e) { falar(e.message); campo.value = a.ler(dados); }
      });
      caixa.append(rotulo, campo);
    }
  }
}
$('bt-ajustes').addEventListener('click', () => { montarAjustes(); mostrar('ajustes'); });
$('bt-voltar-ajustes').addEventListener('click', () => { listar(); mostrar('radio', $('bt-ajustes')); });

// ---------------------------------------------------------------- rádio virtual
const virtual = Virtual.criar(() => dados);
let varredura = null;
function acompanharVarredura() {
  clearInterval(varredura);
  if (!virtual.varrendo()) return;
  varredura = setInterval(() => {
    if ($('tela-virtual').hidden) virtual.reiniciar();
    if (!virtual.varrendo()) { clearInterval(varredura); return; }
    Sons.dizer(virtual.passoVarredura(), null, true);
  }, 2500);
}
// qual palavra o rádio diria nesta tecla
function palavra(t, antes, depois) {
  if (/^\d$/.test(t)) return 'd' + t;
  if (t === 'menu') return antes.tela === 'valor' ? 'confirma' : antes.tela === 'espera' && depois.tela === 'menu' ? 'menu' : null;
  if ((t === 'cima' || t === 'baixo') && depois.tela === 'menu') return 'm' + depois.menu;
  if (t === 'exit') return 'cancela';
  if (t === 'vfomr') return depois.modoCanal ? 'canal' : 'freq';
  return null;
}
function apertar(t) {
  const antes = virtual.estado(), texto = virtual.tecla(t);
  Sons.dizer(texto, palavra(t, antes, virtual.estado()), virtual.bipe());
  acompanharVarredura();
}
$('bt-gravar-virtual').addEventListener('click', () => { virtual.reiniciar(); acompanharVarredura(); $('bt-gravar').click(); });
for (const b of document.querySelectorAll('#teclado button')) b.addEventListener('click', () => apertar(b.dataset.tecla));
$('teclado').addEventListener('keydown', (e) => {
  if (e.ctrlKey || e.altKey || e.metaKey) return;
  const mapa = { ArrowUp: 'cima', ArrowDown: 'baixo', Escape: 'exit', '#': 'potencia', '*': 'varrer', h: 'ajuda', H: 'ajuda', v: 'visor', V: 'visor', f: 'call', F: 'call' };
  // Enter num botão já clica nele; só vira MENU no teclado em si
  const t = /^\d$/.test(e.key) ? e.key : e.key === 'Enter' && e.target.id === 'teclado' ? 'menu' : mapa[e.key];
  if (!t) return;
  e.preventDefault();
  apertar(t);
});
$('bt-virtual').addEventListener('click', () => { virtual.reiniciar(); mostrar('virtual', $('teclado')); Sons.dizer(virtual.visor()); });
$('bt-voltar-virtual').addEventListener('click', () => { Sons.calar(); virtual.reiniciar(); acompanharVarredura(); listar(); mostrar('radio', $('bt-virtual')); });
$('bt-demo').addEventListener('click', () => {
  carregar(Ajustes.demonstracao());
  falar('Rádio de demonstração aberto, sem aparelho. Nada aqui é gravado.');
});

// ---------------------------------------------------------------- ouvir pela entrada de áudio
let escuta = null;
function parar() {
  if (!escuta) return;
  escuta.fluxo.getTracks().forEach((t) => t.stop());
  escuta.som.srcObject = null;
  escuta = null;
  $('bt-escutar').textContent = 'Começar a ouvir';
}
async function listarEntradas(atual) {
  const todas = (await navigator.mediaDevices.enumerateDevices()).filter((x) => x.kind === 'audioinput');
  const s = $('entrada');
  s.textContent = '';
  todas.forEach((x, i) => s.add(new Option(x.label || 'Entrada ' + (i + 1), x.deviceId)));
  if (atual) s.value = atual;
}
async function ouvir() {
  const id = $('entrada').value;
  parar();
  try {
    const fluxo = await navigator.mediaDevices.getUserMedia({ audio: { deviceId: id ? { exact: id } : undefined, echoCancellation: false, noiseSuppression: false, autoGainControl: false } });
    const audio = new Audio();
    audio.srcObject = fluxo;
    await audio.play();
    escuta = { fluxo, som: audio };
    $('bt-escutar').textContent = 'Parar de ouvir';
    const usada = fluxo.getAudioTracks()[0];
    await listarEntradas(usada.getSettings().deviceId);
    falar('Ouvindo pela entrada: ' + (usada.label || 'padrão') + '.');
  } catch (e) { falar('Não consegui abrir a entrada de áudio. Motivo provável: permissão negada no navegador ou nenhuma entrada ligada. ' + e.message); }
}
if (!window.Cabo && navigator.mediaDevices) $('bt-ouvir').hidden = false;
$('bt-ouvir').addEventListener('click', () => { listarEntradas().catch(() => {}); mostrar('ouvir'); });
$('bt-escutar').addEventListener('click', () => { if (escuta) { parar(); falar('Parei.'); } else ouvir(); });
$('entrada').addEventListener('change', () => { if (escuta) ouvir(); });
$('bt-voltar-ouvir').addEventListener('click', () => { parar(); mostrar('inicio', $('bt-ouvir')); });

// ---------------------------------------------------------------- revisão, canais prontos e arrumação
$('bt-revisar').addEventListener('click', () => {
  const ul = $('revisao');
  ul.textContent = '';
  const linhas = Canais.revisar(dados);
  for (const t of linhas) { const li = document.createElement('li'); li.textContent = t; ul.appendChild(li); }
  mostrar('revisao');
  const n = linhas.filter((t) => t.startsWith('Atenção')).length;
  falar(n ? `Revisão pronta, com ${n} ${n === 1 ? 'ponto' : 'pontos'} de atenção.` : 'Revisão pronta, nada preocupante.');
});
$('bt-voltar-revisao').addEventListener('click', () => mostrar('radio', $('bt-revisar')));

$('bt-pacote').addEventListener('click', () => {
  const feitos = Canais.porPacote(dados);
  listar();
  falar(feitos.length ? `Criei ${feitos.length} canais, só para escuta: ${feitos.join('; ')}. Falta gravar no rádio.` : 'Os canais prontos já estão aí.');
});

$('bt-arrumar').addEventListener('click', () => {
  const caixa = $('lista-arrumar'), base = Canais.base(dados);
  caixa.textContent = '';
  for (const { n, c } of Canais.ocupados(dados)) {
    const bloco = document.createElement('div');
    bloco.className = 'arrumar';
    bloco.dataset.canal = n;
    const num = n + base;
    bloco.innerHTML = `<h2></h2>
      <label>Nome do canal ${num}<input class="nome" autocomplete="off" maxlength="${Radio.tamNome(dados)}"></label>
      <label>Número do canal ${num}<input class="numero" inputmode="numeric" autocomplete="off" value="${num}"></label>
      <label class="caixa"><input type="checkbox" class="escuta">Deixar o canal ${num} só escuta</label>
      <label class="caixa"><input type="checkbox" class="apagar">Apagar o canal ${num}</label>`;
    bloco.querySelector('h2').textContent = descrever(n);
    bloco.querySelector('.nome').value = c.nome;
    bloco.querySelector('.escuta').checked = c.modoTx === 'bloqueada';
    bloco.querySelector('.escuta').disabled = c.modoTx === 'bloqueada';
    caixa.appendChild(bloco);
  }
  mostrar('arrumar');
});
$('bt-voltar-arrumar').addEventListener('click', () => mostrar('radio', $('bt-arrumar')));
$('form-arrumar').addEventListener('submit', (ev) => {
  ev.preventDefault();
  const base = Canais.base(dados);
  const pedidos = [...document.querySelectorAll('#lista-arrumar .arrumar')].map((b) => {
    const q = (s) => b.querySelector(s);
    const num = q('.numero').value.trim();
    return { de: Number(b.dataset.canal), para: num === '' ? NaN : Number(num) - base, nome: q('.nome').value.trim(), soEscuta: q('.escuta').checked, apagar: q('.apagar').checked };
  });
  try { Canais.arrumar(dados, pedidos); } catch (e) { falar(e.message); return; }
  listar();
  mostrar('radio', $('bt-arrumar'));
  const apagados = pedidos.filter((p) => p.apagar).length;
  falar(`Canais arrumados${apagados ? `, ${apagados} apagados` : ''}. Falta gravar no rádio.`);
});

function importar(texto) {
  try {
    const r = Canais.importarCSV(dados, texto, $('csv-escuta').checked);
    listar();
    falar(`Importei ${r.criados} canais.` + (r.repetidos ? ` ${r.repetidos} já existiam.` : '') + (r.fora ? ` ${r.fora} fora do que o rádio alcança.` : '') +
      (r.semLugar ? ` ${r.semLugar} ficaram sem lugar.` : '') + (r.criados ? ' Falta gravar no rádio.' : ''));
  } catch (e) { falar(e.message); }
}
for (const l of Listas) $('lista-pronta').add(new Option(l.nome, l.id));
$('bt-lista').addEventListener('click', () => importar(Listas.find((l) => l.id === $('lista-pronta').value).csv));
$('bt-importar').addEventListener('click', () => $('arquivo-csv').click());
$('arquivo-csv').addEventListener('change', async () => {
  const f = $('arquivo-csv').files[0];
  $('arquivo-csv').value = '';
  if (f) importar(await f.text());
});
