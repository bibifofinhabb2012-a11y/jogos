// Telas do Rádio Acessível. O que fala com o rádio está em radio.js.
'use strict';

const $ = (id) => document.getElementById(id);
let dados = null;     // o que está sendo editado
let original = null;  // como estava quando foi lido ou aberto
let canalAtual = 0;
let ocupado = false;

function falar(t) {
  const s = $('status');
  s.textContent = '';
  setTimeout(() => { s.textContent = t; }, 60);
}

function mostrar(nome, foco) {
  document.querySelectorAll('section.tela').forEach((s) => { s.hidden = s.id !== 'tela-' + nome; });
  const alvo = foco || document.querySelector('#tela-' + nome + ' h1');
  if (alvo) setTimeout(() => alvo.focus(), 100);
  window.scrollTo(0, 0);
}

const mhz = (hz) => (hz / 1e6).toFixed(5).replace(/0{1,2}$/, '').replace('.', ',');
const hzDe = (s) => Math.round(Number(String(s).trim().replace(',', '.')) * 1e5) * 10;

// ---------------------------------------------------------------- operações demoradas
let ultimoAviso = 0;
function andamento(pct, oque) {
  $('barra').value = pct;
  const marco = Math.floor(pct / 25);
  const chave = (oque || '') + marco;
  if (chave !== andamento.chave && Date.now() - ultimoAviso > 800) {
    andamento.chave = chave; ultimoAviso = Date.now();
    falar(`${oque || 'Lendo o rádio'}: ${pct} por cento.`);
  }
}
async function demorado(fn) {
  if (ocupado) return;
  ocupado = true;
  $('barra').hidden = false; $('barra').value = 0;
  document.querySelectorAll('button').forEach((b) => { b.setAttribute('aria-disabled', 'true'); });
  try { await fn(); }
  catch (e) { falar('Não deu certo. ' + e.message); }
  finally {
    ocupado = false;
    $('barra').hidden = true;
    document.querySelectorAll('button').forEach((b) => b.removeAttribute('aria-disabled'));
  }
}

// enquanto conversa com o rádio, nenhum toque muda nada
for (const tipo of ['click', 'submit', 'change', 'input']) {
  document.addEventListener(tipo, (e) => {
    if (!ocupado || e.target.tagName === 'A') return;
    e.stopPropagation(); e.preventDefault();
    if (tipo === 'click') falar('Espere terminar.');
  }, true);
}

function salvarBackup(d, motivo) {
  const data = new Date().toISOString().slice(0, 19).replace(/[T:]/g, '-');
  const nome = `radio-backup-${motivo}-${data}.json`;
  const conteudo = Radio.backup(d);
  if (window.Cabo) {
    if (!window.Cabo.salvar(nome, conteudo)) throw new Radio.ErroRadio('Não consegui salvar o backup em Downloads, então parei aqui.');
    return nome;
  }
  const a = document.createElement('a');
  a.href = URL.createObjectURL(new Blob([conteudo], { type: 'application/json' }));
  a.download = nome;
  a.click();
  setTimeout(() => URL.revokeObjectURL(a.href), 5000);
  return nome;
}

function carregar(d) {
  original = d;
  dados = Radio.copia(d);
  $('resumo').textContent = `Modelo: ${d.modelo}.` + (d.versao ? ` Firmware: ${d.versao}.` : '') +
    (d.familia === 'novo' ? ' Este ouve aviação de 108 a 136 megahertz, sem desbloquear nada.' : ' Este não ouve aviação: só recebe em FM.');
  $('bt-aviao').hidden = d.familia !== 'novo';
  $('bt-limites').hidden = !Radio.limites(d);
  $('bt-virtual').hidden = $('bt-ajustes').hidden = d.familia !== 'classico';
  $('busca').value = '';
  listar();
  mostrar('radio');
}

// ---------------------------------------------------------------- lista
function descrever(n) {
  const c = Radio.lerCanal(dados, n);
  if (!c) return `Canal ${n + numeroBase()}: vazio`;
  return `Canal ${n + numeroBase()}: ${c.nome || 'sem nome'}, ${mhz(c.rx)}` + (c.modoTx === 'bloqueada' ? ', só escuta' : '');
}
// o clássico conta canais a partir do 0; os novos, a partir do 1
const numeroBase = () => (dados.familia === 'classico' ? 0 : 1);

function listar() {
  const ul = $('canais');
  ul.textContent = '';
  const termo = $('busca').value.trim().toLowerCase();
  let usados = 0, mostrados = 0;
  for (let n = 0; n < Radio.quantos(dados); n++) {
    if (!Radio.lerCanal(dados, n)) continue;
    usados++;
    const t = descrever(n);
    if (termo && !t.toLowerCase().includes(termo) && !t.includes(termo.replace('.', ','))) continue;
    mostrados++;
    const li = document.createElement('li');
    const b = document.createElement('button');
    b.type = 'button';
    b.textContent = t;
    b.dataset.canal = n;
    b.addEventListener('click', () => abrirCanal(n));
    li.appendChild(b);
    ul.appendChild(li);
  }
  $('contagem').textContent = `${usados} canais ocupados de ${Radio.quantos(dados)}.` + (termo ? ` ${mostrados} na busca.` : '');
}

// ---------------------------------------------------------------- um canal
const nomeTom = (t) => t === 'nenhum' ? 'Nenhum' : t[0] === 'D' ? `DCS ${t.slice(1, 4)} ${t[4] === 'I' ? 'invertido' : 'normal'}` : `CTCSS ${t.replace('.', ',')} hertz`;
function opcoesTom(sel) {
  if (sel.options.length) return;
  const todos = ['nenhum', ...Radio.TONS.map((t) => t.toFixed(1)), ...['N', 'I'].flatMap((p) => Radio.DTCS.map((c) => 'D' + String(c).padStart(3, '0') + p))];
  for (const t of todos) sel.add(new Option(nomeTom(t), t));
}
function escolher(sel, valor) {
  if (![...sel.options].some((o) => o.value === valor)) sel.add(new Option(nomeTom(valor), valor));
  sel.value = valor;
}

function ajustarDesloc() {
  const m = $('c-modo').value;
  $('campo-desloc').hidden = m === 'igual' || m === 'bloqueada';
  $('rotulo-desloc').textContent = m === 'outra' ? 'Frequência de transmissão, em megahertz' : 'Deslocamento, em megahertz';
}

function abrirCanal(n, sugestao) {
  canalAtual = n;
  const c = Radio.lerCanal(dados, n) || sugestao || { nome: '', rx: 0, modoTx: 'igual', desloc: 0, tomTx: 'nenhum', tomRx: 'nenhum', potencia: 0, estreito: false, varrer: true };
  $('titulo-canal').textContent = 'Canal ' + (n + numeroBase());
  $('c-nome').value = c.nome;
  $('c-nome').maxLength = Radio.tamNome(dados);
  $('c-rx').value = c.rx ? mhz(c.rx) : '';
  $('c-modo').value = c.modoTx;
  $('c-desloc').value = c.desloc ? mhz(c.desloc) : '';
  opcoesTom($('c-tomtx')); opcoesTom($('c-tomrx'));
  escolher($('c-tomtx'), c.tomTx); escolher($('c-tomrx'), c.tomRx);
  const p = $('c-potencia');
  p.textContent = '';
  Radio.potencias(dados).forEach((nome, i) => p.add(new Option(nome, i)));
  p.value = c.potencia;
  $('c-largura').value = c.estreito ? 'estreito' : 'largo';
  $('c-varrer').checked = c.varrer;
  ajustarDesloc();
  mostrar('canal');
}

function voltarAoRadio(n) {
  listar();
  mostrar('radio', document.querySelector(`#canais button[data-canal="${n}"]`));
}

$('form-canal').addEventListener('submit', (ev) => {
  ev.preventDefault();
  const c = {
    nome: $('c-nome').value.trim(), rx: hzDe($('c-rx').value), modoTx: $('c-modo').value, desloc: hzDe($('c-desloc').value || '0'),
    tomTx: $('c-tomtx').value, tomRx: $('c-tomrx').value, potencia: Number($('c-potencia').value),
    estreito: $('c-largura').value === 'estreito', varrer: $('c-varrer').checked,
  };
  if (Radio.aviacao(dados, c.rx)) c.modoTx = 'bloqueada';
  const erro = Radio.conferir(dados, c);
  if (erro) { falar(erro); return; }
  Radio.porCanal(dados, canalAtual, c);
  voltarAoRadio(canalAtual);
  falar('Canal guardado aqui no app. Para ir para o rádio, use Gravar no rádio.' + (Radio.aviacao(dados, c.rx) ? ' Faixa de aviação: transmissão bloqueada.' : ''));
});
$('c-modo').addEventListener('change', ajustarDesloc);
$('bt-cancelar').addEventListener('click', () => voltarAoRadio(canalAtual));
$('bt-apagar').addEventListener('click', () => {
  Radio.porCanal(dados, canalAtual, null);
  voltarAoRadio(canalAtual);
  falar('Canal apagado aqui no app. No rádio, só depois de gravar.');
});

function primeiroVazio(desde) {
  for (let n = desde; n < Radio.quantos(dados); n++) if (!Radio.lerCanal(dados, n)) return n;
  return -1;
}
$('bt-novo').addEventListener('click', () => {
  const n = primeiroVazio(numeroBase() ? 0 : 1);
  if (n < 0) falar('Não há canal vazio.'); else abrirCanal(n);
});

// frequências internacionais; as do aeroporto da sua cidade você acrescenta como canal novo
const AVIACAO = [['EMERG', 121.5], ['AR-AR', 123.45]];
$('bt-aviao').addEventListener('click', () => {
  const feitos = [];
  for (const [nome, f] of AVIACAO) {
    const existe = [...Array(Radio.quantos(dados)).keys()].some((n) => (Radio.lerCanal(dados, n) || {}).rx === f * 1e6);
    const n = primeiroVazio(0);
    if (existe || n < 0) continue;
    Radio.porCanal(dados, n, { nome, rx: f * 1e6, modoTx: 'bloqueada', desloc: 0, tomTx: 'nenhum', tomRx: 'nenhum', potencia: 1, estreito: false, varrer: true });
    feitos.push(`${nome} ${mhz(f * 1e6)} no canal ${n + numeroBase()}`);
  }
  listar();
  falar(feitos.length ? 'Criados, só para escuta: ' + feitos.join('; ') + '. Falta gravar no rádio.' : 'Esses canais de aviação já existem.');
});

// ---------------------------------------------------------------- faixas
function preencherLimites(l) {
  $('v-de').value = l.vhf.de; $('v-ate').value = l.vhf.ate;
  $('u-de').value = l.uhf.de; $('u-ate').value = l.uhf.ate;
}
$('bt-limites').addEventListener('click', () => { preencherLimites(Radio.limites(dados)); mostrar('limites'); });
$('bt-abrirfaixas').addEventListener('click', () => { preencherLimites(Radio.limitesAbertos(dados)); falar('Preenchido com o máximo. Falta guardar.'); });
$('bt-fabrica').addEventListener('click', () => { preencherLimites(Radio.limites(original)); falar('Preenchido com o que estava no rádio. Falta guardar.'); });
$('bt-voltar-limites').addEventListener('click', () => mostrar('radio', $('bt-limites')));
$('form-limites').addEventListener('submit', (ev) => {
  ev.preventDefault();
  const n = (id) => Number($(id).value.trim());
  try {
    const antes = Radio.limites(dados);
    Radio.porLimites(dados, { vhf: { de: n('v-de'), ate: n('v-ate'), liga: antes.vhf.liga }, uhf: { de: n('u-de'), ate: n('u-ate'), liga: antes.uhf.liga } });
  } catch (e) { falar(e.message); return; }
  mostrar('radio', $('bt-limites'));
  falar('Faixas guardadas aqui no app. Para valer no rádio, grave.' + (Radio.limites(dados).vhf.de < 136 ? ' Como o VHF começa abaixo de 136, a transmissão em VHF ficará desligada.' : ''));
});

// ---------------------------------------------------------------- ler, abrir, gravar
$('bt-ler').addEventListener('click', () => demorado(async () => {
  await Porta.escolher();
  const cabo = Porta.nome ? Porta.nome() : '';
  falar(`Lendo o rádio${cabo ? ' pelo ' + cabo : ''}. Pode levar um minuto.`);
  let d;
  try { d = await Radio.ler(Porta, $('modelo').value, andamento); }
  catch (e) {
    if (cabo && /saudação/.test(e.message)) e.message += ` O computador está vendo o ${cabo}, então confira o plugue no rádio. Se você tiver outro aparelho USB de porta serial ligado, use Escolher outra porta.`;
    throw e;
  }
  const nome = salvarBackup(d, 'leitura');
  carregar(d);
  falar(`Li o rádio: ${d.modelo}. Backup salvo em Downloads com o nome ${nome}.`);
}));

if (Porta.trocar) $('bt-porta').hidden = false;
$('bt-porta').addEventListener('click', () => demorado(async () => {
  await Porta.trocar();
  falar(`Porta escolhida${Porta.nome() ? ': ' + Porta.nome() : ''}. Agora toque em Ler o rádio.`);
}));

$('bt-abrir').addEventListener('click', () => $('arquivo').click());
$('arquivo').addEventListener('change', async () => {
  const f = $('arquivo').files[0];
  $('arquivo').value = '';
  if (!f) return;
  try {
    const d = Radio.abrirBackup(await f.text());
    carregar(d);
    falar('Backup aberto. Para devolver ao rádio, use Gravar no rádio.');
  } catch (e) { falar(e.message); }
});
$('bt-salvar').addEventListener('click', () => {
  try { falar('Backup salvo: ' + salvarBackup(dados, 'editado')); } catch (e) { falar(e.message); }
});
$('bt-inicio').addEventListener('click', () => mostrar('inicio'));
$('busca').addEventListener('input', listar);

function mudancas() {
  const l = [];
  for (let n = 0; n < Radio.quantos(dados); n++) {
    const a = JSON.stringify(Radio.lerCanal(original, n)), b = JSON.stringify(Radio.lerCanal(dados, n));
    if (a === b) continue;
    l.push(b === 'null' ? `Apagar o canal ${n + numeroBase()}` : (a === 'null' ? 'Criar. ' : 'Mudar. ') + descrever(n));
  }
  const a = Radio.limites(original), b = Radio.limites(dados);
  if (a && JSON.stringify(a) !== JSON.stringify(b)) l.push(`Faixas: VHF ${b.vhf.de} a ${b.vhf.ate}, UHF ${b.uhf.de} a ${b.uhf.ate}`);
  l.push(...Ajustes.mudancas(original, dados));
  return l;
}
$('bt-gravar').addEventListener('click', () => {
  const l = mudancas();
  if (!l.length) l.push('Nada mudou desde a leitura. Se você abriu um backup, gravar devolve ao rádio o que está nele.');
  $('mudancas').textContent = '';
  for (const t of l) { const li = document.createElement('li'); li.textContent = t; $('mudancas').appendChild(li); }
  mostrar('confirmar');
});
$('bt-nao').addEventListener('click', () => mostrar('radio', $('bt-gravar')));
$('bt-sim').addEventListener('click', () => demorado(async () => {
  if (dados.demo) { falar('Este é o rádio de demonstração: não há o que gravar. Leia o seu rádio primeiro.'); return; }
  await Porta.escolher();
  const r = await Radio.gravar(Porta, dados, andamento, (atual) => salvarBackup(atual, 'antes-de-gravar'));
  if (!r.mudou) { mostrar('radio'); falar('O rádio já estava igual. Não gravei nada.'); return; }
  r.lido.modelo = dados.modelo;
  carregar(r.lido);
  falar('Gravado e conferido. Desligue e ligue o rádio.');
}));

// Voltar do Android: devolve true se havia tela para fechar
window.appVoltar = () => {
  if (ocupado) { falar('Espere terminar.'); return true; }
  if (!$('tela-canal').hidden) { voltarAoRadio(canalAtual); return true; }
  if (['limites', 'confirmar', 'ajustes', 'virtual', 'revisao', 'arrumar'].some((t) => !$('tela-' + t).hidden)) { mostrar('radio'); return true; }
  if (!$('tela-radio').hidden || !$('tela-ouvir').hidden) { mostrar('inicio'); return true; }
  return false;
};

const tema = (t) => { document.documentElement.dataset.tema = t; if (window.Cabo) window.Cabo.tema(t); };
$('tema').value = localStorage.getItem('tema') || 'escuro';
tema($('tema').value);
$('tema').addEventListener('change', () => { localStorage.setItem('tema', $('tema').value); tema($('tema').value); });

window.atualizacao = (j) => {
  if (j.erro) { falar('Atualização: ' + j.erro); return; }
  if (j.progresso !== undefined) { falar(`Baixando: ${j.progresso} por cento.`); return; }
  $('novidade').hidden = false;
  $('novidade-texto').textContent = `Versão nova ${j.versao}. ${j.novidades}`;
  falar('Há uma versão nova do app, na tela inicial.');
};
$('bt-atualizar').addEventListener('click', () => window.Cabo && window.Cabo.atualizar());
