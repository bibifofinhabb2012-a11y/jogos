// Mapa astral, tela e entrada de dados (Ânima, Fase 7, etapa 2). O cálculo fica em mapa-motor.js (mpCalcular).
// Carregado depois de mapa-motor.js e de app.js (usa $, A, falar, ir, guardar, guardado, PREPARAR, clData, CL_MESES).
// Para tirar o recurso: apague este arquivo, mapa-motor.js, vendor/, o botão b-mapa e a seção tela-mapa do index.html.
'use strict';

const MPT_CHAVE = 'tarot.mapas';
// Capitais (a lista curta do seletor; as outras cidades vêm de mapa-cidades.js pela busca): nome, UF, latitude, longitude (leste positivo), fuso padrão em horas, zona do banco de fusos.
const MPT_LUGARES = [
  ['Rio Branco', 'AC', -9.97, -67.81, -5, 'America/Rio_Branco'], ['Maceió', 'AL', -9.67, -35.74, -3, 'America/Maceio'],
  ['Macapá', 'AP', 0.03, -51.07, -3, 'America/Belem'], ['Manaus', 'AM', -3.12, -60.02, -4, 'America/Manaus'],
  ['Salvador', 'BA', -12.97, -38.51, -3, 'America/Bahia'], ['Fortaleza', 'CE', -3.73, -38.52, -3, 'America/Fortaleza'],
  ['Brasília', 'DF', -15.78, -47.93, -3, 'America/Sao_Paulo'], ['Vitória', 'ES', -20.32, -40.34, -3, 'America/Sao_Paulo'],
  ['Goiânia', 'GO', -16.68, -49.25, -3, 'America/Sao_Paulo'], ['São Luís', 'MA', -2.53, -44.30, -3, 'America/Fortaleza'],
  ['Cuiabá', 'MT', -15.60, -56.10, -4, 'America/Cuiaba'], ['Campo Grande', 'MS', -20.47, -54.62, -4, 'America/Campo_Grande'],
  ['Belo Horizonte', 'MG', -19.92, -43.94, -3, 'America/Sao_Paulo'], ['Belém', 'PA', -1.46, -48.50, -3, 'America/Belem'],
  ['João Pessoa', 'PB', -7.12, -34.86, -3, 'America/Fortaleza'], ['Curitiba', 'PR', -25.43, -49.27, -3, 'America/Sao_Paulo'],
  ['Recife', 'PE', -8.05, -34.88, -3, 'America/Recife'], ['Teresina', 'PI', -5.09, -42.80, -3, 'America/Fortaleza'],
  ['Rio de Janeiro', 'RJ', -22.91, -43.17, -3, 'America/Sao_Paulo'], ['Natal', 'RN', -5.79, -35.21, -3, 'America/Fortaleza'],
  ['Porto Alegre', 'RS', -30.03, -51.23, -3, 'America/Sao_Paulo'], ['Porto Velho', 'RO', -8.76, -63.90, -4, 'America/Porto_Velho'],
  ['Boa Vista', 'RR', 2.82, -60.67, -4, 'America/Boa_Vista'], ['Florianópolis', 'SC', -27.60, -48.55, -3, 'America/Sao_Paulo'],
  ['São Paulo', 'SP', -23.55, -46.63, -3, 'America/Sao_Paulo'], ['Aracaju', 'SE', -10.91, -37.07, -3, 'America/Maceio'],
  ['Palmas', 'TO', -10.18, -48.33, -3, 'America/Araguaina']
];

/** "14:30", "14h30", "1430" ou "14". null = vazio, undefined = inválida. */
function mptHora(s) {
  const t = String(s || '').trim().toLowerCase();
  if (!t) return null;
  const m = t.match(/^(\d{1,2})\s*[:h.]\s*(\d{1,2})?$/) || t.match(/^(\d{1,2})(\d{2})$/) || t.match(/^(\d{1,2})$/);
  if (!m) return undefined;
  const h = +m[1], mi = m[2] ? +m[2] : 0;
  if (h > 23 || mi > 59) return undefined;
  return { h, mi };
}
/** Número com vírgula ou ponto. null = vazio, undefined = inválido. */
function mptNum(s, min, max) {
  const t = String(s || '').trim().replace(',', '.');
  if (!t) return null;
  if (!/^[-+]?\d+(\.\d+)?$/.test(t)) return undefined;
  const n = parseFloat(t);
  return n < min || n > max ? undefined : n;
}

/** Fuso, em horas, de uma zona do banco de fusos na hora civil dada (inclui horário de verão da época). null se o aparelho não souber. */
function mptFusoDaZona(zona, y, m, d, h, mi) {
  try {
    const f = new Intl.DateTimeFormat('en-US', { timeZone: zona, hourCycle: 'h23', year: 'numeric', month: 'numeric', day: 'numeric', hour: 'numeric', minute: 'numeric' });
    const desvioEm = (utc) => {
      const p = {}; f.formatToParts(new Date(utc)).forEach((x) => { p[x.type] = +x.value; });
      return Date.UTC(p.year, p.month - 1, p.day, p.hour, p.minute) - Math.floor(utc / 60000) * 60000;
    };
    const civil = Date.UTC(y, m - 1, d, h, mi);
    let off = 0;
    for (let i = 0; i < 3; i++) off = desvioEm(civil - off);
    const horas = off / 3600000;
    return Number.isFinite(horas) ? horas : null;
  } catch (e) { return null; }
}

/** Lugar escolhido: índice de capital ("24") ou "c" + código IBGE de uma cidade. Devolve [nome, UF, lat, lon, fuso padrão, zona] ou null. */
function mptLugarDe(sel) {
  if (typeof sel === 'string' && sel[0] === 'c' && typeof MPC_CIDADES !== 'undefined') {
    const c = MPC_CIDADES.find((x) => 'c' + x[0] === sel);
    if (!c) return null;
    const zona = MPC_ZONAS[c[5]];
    return [c[1], c[2], c[3], c[4], MPC_FUSO[zona] !== undefined ? MPC_FUSO[zona] : -3, zona];
  }
  return MPT_LUGARES[+sel] || null;
}
/** Garante que o seletor tenha a opção da cidade (para mapas guardados e para a busca). */
function mptOpcaoDe(sel) {
  const s = $('mp-lugar');
  if (!sel || sel === 'outro' || sel[0] !== 'c' || Array.from(s.options).some((o) => o.value === sel)) return;
  const L = mptLugarDe(sel); if (!L) return;
  const o = document.createElement('option'); o.value = sel; o.textContent = L[0] + ', ' + L[1];
  s.insertBefore(o, s.querySelector('option[value="outro"]'));
}
const mptSemAcento = (t) => String(t || '').normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLowerCase().replace(/[^a-z0-9 ]/g, ' ').replace(/\s+/g, ' ').trim();
/** Busca cidades pelo nome (sem acento), com a sigla do estado opcional: "campinas sp". */
function mptBuscarCidades(texto) {
  if (typeof MPC_CIDADES === 'undefined') return [];
  let t = mptSemAcento(texto), uf = '';
  const m = t.match(/^(.*?)\s+([a-z]{2})$/);
  if (m && MPC_CIDADES.some((c) => c[2].toLowerCase() === m[2])) { t = m[1]; uf = m[2]; }
  if (!t) return [];
  const ini = [], meio = [];
  MPC_CIDADES.forEach((c) => {
    if (uf && c[2].toLowerCase() !== uf) return;
    const n = mptSemAcento(c[1]);
    if (n === t || n.startsWith(t)) ini.push(c); else if (n.includes(t)) meio.push(c);
  });
  return ini.concat(meio);
}
function mptAcharCidade() {
  const q = $('mp-busca').value, lista = $('mp-achadas'); lista.innerHTML = '';
  if (!mptSemAcento(q)) { $('mp-busca-estado').textContent = 'Escreva o nome da cidade.'; falar('Escreva o nome da cidade.', true); return; }
  const r = mptBuscarCidades(q), mostra = r.slice(0, 25);
  mostra.forEach((c) => {
    const li = document.createElement('li'), b = document.createElement('button');
    b.textContent = c[1] + ', ' + c[2];
    b.onclick = () => {
      const v = 'c' + c[0]; mptOpcaoDe(v); $('mp-lugar').value = v; mptAlternarLugar();
      lista.innerHTML = ''; $('mp-busca').value = ''; $('mp-busca-estado').textContent = '';
      falar('Lugar escolhido: ' + c[1] + ', ' + c[2] + '.'); $('mp-lugar').focus();
    };
    li.appendChild(b); lista.appendChild(li);
  });
  const msg = !r.length ? 'Nenhuma cidade com esse nome. Confira a escrita, ou use Outro lugar, digitando latitude e longitude.'
    : r.length === 1 ? 'Uma cidade encontrada.'
    : r.length > mostra.length ? r.length + ' cidades encontradas. Mostrando as ' + mostra.length + ' primeiras; escreva mais letras ou a sigla do estado, por exemplo Campinas SP.'
    : r.length + ' cidades encontradas.';
  $('mp-busca-estado').textContent = msg; falar(msg);
  if (r.length) { const b = lista.querySelector('button'); if (b) setTimeout(() => b.focus(), 150); }
}

const mptGraus = (p) => p.grau + (p.grau === 1 ? ' grau' : ' graus') + ' e ' + p.min + (p.min === 1 ? ' minuto' : ' minutos');
const mptFusoFala = (f) => (f === 0 ? 'zero' : (f < 0 ? 'menos ' : 'mais ') + String(Math.abs(f)).replace('.', ' vírgula ')) + (Math.abs(f) === 1 ? ' hora' : ' horas');
const MPT_SISTEMA = { placidus: 'Casas de Placidus.', iguais: 'Casas iguais, contadas a partir do Ascendente.', inteiras: 'Casas por signo inteiro: a casa 1 é o signo do Ascendente.', porfirio: 'Casas de Porfírio.' };
const mptSemZero = (n) => String(n).padStart(2, '0');
let mptUltimo = null;

/** Valores do formulário, no mesmo formato dos mapas guardados. */
function mptValores() {
  const g = (id) => $(id).value;
  return { nome: g('mp-nome'), data: g('mp-data'), hora: g('mp-hora'), semhora: $('mp-semhora').checked, lugar: g('mp-lugar'), lat: g('mp-lat'), lon: g('mp-lon'), fusoauto: g('mp-fusoauto'), fuso: g('mp-fuso'), casas: g('mp-casas') };
}

/** Lê os valores (do formulário ou de um mapa guardado). Devolve a entrada ou { erro, campo }. */
function mptLer(v) {
  v = v || mptValores();
  const nome = v.nome.trim();
  const dt = clData(v.data);
  if (!dt) return { erro: 'Escreva a data de nascimento: dia, mês e ano, por exemplo 25/03/1990.', campo: 'mp-data' };
  let hora = null, min = null;
  if (!v.semhora) {
    const h = mptHora(v.hora);
    if (h === null) return { erro: 'Escreva a hora de nascimento, por exemplo 14:30, ou marque que não sabe a hora.', campo: 'mp-hora' };
    if (h === undefined) return { erro: 'Não entendi a hora. Escreva assim: 14:30.', campo: 'mp-hora' };
    hora = h.h; min = h.mi;
  }
  let lat, lon, lugarNome, fuso, fusoNota = '';
  const sel = v.lugar;
  if (sel === 'outro') {
    lat = mptNum(v.lat, -90, 90); lon = mptNum(v.lon, -180, 180);
    if (lat == null || lat === undefined) return { erro: 'Escreva a latitude, de menos 90 a 90. Sul tem sinal de menos.', campo: 'mp-lat' };
    if (lon == null || lon === undefined) return { erro: 'Escreva a longitude, de menos 180 a 180. Oeste tem sinal de menos.', campo: 'mp-lon' };
    const fala = (n) => String(n).replace('-', 'menos ').replace('.', ' vírgula ');
    lugarNome = 'latitude ' + fala(lat) + ' e longitude ' + fala(lon);
    fuso = mptNum(v.fuso, -12, 14);
    if (fuso == null || fuso === undefined) return { erro: 'Escreva o fuso em horas em relação a Greenwich, por exemplo menos 3. Inclua o horário de verão, se estava valendo.', campo: 'mp-fuso' };
  } else {
    const L = mptLugarDe(sel);
    if (!L) return { erro: 'Não achei o lugar escolhido. Escolha de novo na lista de lugares.', campo: 'mp-lugar' };
    lat = L[2]; lon = L[3]; lugarNome = L[0] + ', ' + L[1];
    if (v.fusoauto === 'auto') {
      const f = mptFusoDaZona(L[5], dt.y, dt.m, dt.d, hora == null ? 12 : hora, min == null ? 0 : min);
      if (f == null) return { erro: 'Este aparelho não sabe o fuso desta data. Escolha digitar o fuso e informe.', campo: 'mp-fusoauto' };
      fuso = f;
      fusoNota = f !== L[4] ? ' Havia horário de verão nesse dia.' : '';
    } else {
      fuso = mptNum(v.fuso, -12, 14);
      if (fuso == null || fuso === undefined) return { erro: 'Escreva o fuso em horas em relação a Greenwich, por exemplo menos 3.', campo: 'mp-fuso' };
    }
  }
  return { nome, dt, hora, min, lat, lon, lugarNome, fuso, fusoNota, sel, casas: v.casas || 'placidus' };
}

function mptFrases(r, e) {
  const dia = e.dt.d + ' de ' + CL_MESES[e.dt.m - 1] + ' de ' + e.dt.y;
  const partes = [];
  partes.push('Nascimento em ' + dia + (e.hora == null ? ', hora desconhecida' : ', às ' + e.hora + (e.hora === 1 ? ' hora' : ' horas') + (e.min ? ' e ' + e.min + (e.min === 1 ? ' minuto' : ' minutos') : '')) + ', em ' + e.lugarNome + '. Fuso: ' + mptFusoFala(e.fuso) + ' em relação a Greenwich.' + e.fusoNota);
  if (!r.temHora) partes.push('Sem a hora, não há Ascendente, Meio do Céu nem casas. Os planetas valem para o meio-dia; a Lua pode mudar de signo no dia.');
  else partes.push((MPT_SISTEMA[r.sistema] || 'Casas iguais, contadas a partir do Ascendente.') + ' O Nó é o Nó Norte médio da Lua e a Lilith é a média.');
  r.planetas.forEach((p) => {
    partes.push(p.nome + ' em ' + p.signoNome + ', ' + mptGraus(p) + (r.temHora ? ', casa ' + p.casa : '') + (p.retrogrado ? ', retrógrado' : '') + '.');
  });
  if (r.asc) {
    partes.push('Ascendente em ' + r.asc.signoNome + ', ' + mptGraus(r.asc) + '.');
    partes.push('Meio do Céu em ' + r.mc.signoNome + ', ' + mptGraus(r.mc) + '.');
    const ds = mpPosicao((r.asc.lon + 180) % 360), ic = mpPosicao((r.mc.lon + 180) % 360);
    partes.push('Descendente em ' + ds.signoNome + ', ' + mptGraus(ds) + '. Fundo do Céu em ' + ic.signoNome + ', ' + mptGraus(ic) + '.');
  }
  (r.extras || []).forEach((p) => {
    partes.push(p.nome + ' em ' + p.signoNome + ', ' + mptGraus(p) + (r.temHora ? ', casa ' + p.casa : '') + (p.retrogrado ? ', retrógrado' : '') + '.');
  });
  const nomeDe = (id) => (r.planetas.find((x) => x.id === id) || (r.asc && r.asc.id === id ? r.asc : r.mc)).nome;
  partes.push(r.aspectos.length ? 'Aspectos, são ' + r.aspectos.length + ':' : 'Nenhum aspecto dentro das margens.');
  r.aspectos.forEach((a) => {
    const dg = Math.floor(a.desvio), mn = Math.round((a.desvio - dg) * 60);
    partes.push(nomeDe(a.a) + ' em ' + a.nome + ' com ' + nomeDe(a.b) + ', a ' + dg + (dg === 1 ? ' grau' : ' graus') + ' e ' + mn + (mn === 1 ? ' minuto' : ' minutos') + ' do exato.');
  });
  return partes;
}

/** Leitura com os significados, a partir de mapa-dados.js. */
function mptLeitura(r) {
  const partes = [];
  const c = (id) => r.planetas.find((x) => x.id === id);
  partes.push('Cada trecho diz o que o corpo representa, o signo e, havendo hora, a casa.');
  r.planetas.forEach((p) => {
    let t = p.nome + ', que representa ' + MPD_FUNCAO[p.id] + ', em ' + p.signoNome + '. ' + MPD_SIGNO[p.id][p.signo];
    if (r.temHora && p.id !== 'no') t += ' Na casa ' + p.casa + ': ' + MPD_CASA[p.casa - 1] + '.';
    if (p.retrogrado && p.id !== 'no') t += ' ' + MPD_RETROGRADO;
    partes.push(t);
  });
  if (r.asc) {
    partes.push('Ascendente em ' + r.asc.signoNome + '. ' + MPD_ASC[r.asc.signo]);
    partes.push('Meio do Céu em ' + r.mc.signoNome + '. ' + MPD_MC[r.mc.signo]);
  }
  const dez = r.planetas.filter((x) => x.id !== 'no');
  const el = [0, 0, 0, 0], mo = [0, 0, 0];
  dez.forEach((p) => { el[p.signo % 4]++; mo[p.signo % 3]++; });
  partes.push('Elementos: fogo ' + el[0] + ', terra ' + el[1] + ', ar ' + el[2] + ', água ' + el[3] + '. Modos: cardinal ' + mo[0] + ', fixo ' + mo[1] + ', mutável ' + mo[2] + '.');
  const ie = el.indexOf(Math.max(...el)), im = mo.indexOf(Math.max(...mo));
  if (el.filter((n) => n === el[ie]).length === 1) partes.push(MPD_ELEMENTO[ie][1]);
  if (mo.filter((n) => n === mo[im]).length === 1) partes.push(MPD_MODALIDADE[im][1]);
  const nomeDe = (id) => (c(id) || (r.asc && r.asc.id === id ? r.asc : r.mc)).nome;
  r.aspectos.forEach((a) => partes.push(nomeDe(a.a) + ' em ' + a.nome + ' com ' + nomeDe(a.b) + '. ' + MPD_ASPECTO[a.nome]));
  return partes;
}

function mptAlternarLugar() {
  const outro = $('mp-lugar').value === 'outro';
  $('mp-c-lat').hidden = !outro; $('mp-c-lon').hidden = !outro; $('mp-c-busca').hidden = outro;
  $('mp-c-fusoauto').hidden = outro;
  const manual = outro || $('mp-fusoauto').value === 'manual';
  $('mp-c-fuso').hidden = !manual;
}

function mptCalcular(salvar) {
  const e = mptLer();
  if (e.erro) { falar(e.erro, true); const el = $(e.campo); if (el) el.focus(); return; }
  if (typeof Astronomy === 'undefined' || typeof mpCalcular !== 'function') { falar('O cálculo do mapa não carregou. Feche e abra o Ânima.', true); return; }
  const r = mpCalcular({ ano: e.dt.y, mes: e.dt.m, dia: e.dt.d, hora: e.hora, min: e.min, fuso: e.fuso, lat: e.lat, lon: e.lon, casas: e.casas });
  const partes = mptFrases(r, e);
  mptUltimo = { titulo: 'Mapa astral' + (e.nome ? ' de ' + e.nome : ''), partes, mapa: r };
  $('mp-leitura').hidden = true;
  $('mp-res-titulo').textContent = mptUltimo.titulo;
  const box = $('mp-res-texto'); box.innerHTML = '';
  partes.forEach((p) => { const el = document.createElement('p'); el.textContent = p; box.appendChild(el); });
  $('mp-resultado').hidden = false;
  $('mp-mandar-roda').hidden = $('mp-guardar-roda').hidden = typeof mprDesenhar !== 'function';
  if (typeof mprDesenhar === 'function') mptRoda().then((url) => { $('mp-roda').src = url; $('mp-roda').alt = mprDescricao(mptUltimo.mapa, mptUltimo.titulo); $('mp-roda').hidden = false; }).catch(() => { $('mp-roda').hidden = true; });
  if (salvar) mptGuardar(e);
  falar(partes.slice(0, 2).join(' ') + ' O mapa está na tela, por itens.');
  setTimeout(() => $('mp-res-titulo').focus(), 120);
}

function mptGuardar(e) {
  const lista = guardado(MPT_CHAVE, []);
  const item = {
    nome: e.nome || ('Nascido em ' + e.dt.d + '/' + e.dt.m + '/' + e.dt.y),
    data: $('mp-data').value.trim(), hora: $('mp-hora').value.trim(), semhora: $('mp-semhora').checked,
    lugar: $('mp-lugar').value, lat: $('mp-lat').value, lon: $('mp-lon').value, fusoauto: $('mp-fusoauto').value, fuso: $('mp-fuso').value, casas: $('mp-casas').value
  };
  const sem = lista.filter((x) => !(x.nome === item.nome && x.data === item.data));
  sem.unshift(item);
  guardar(MPT_CHAVE, sem.slice(0, 20));
  mptListarSalvos();
}

function mptListarSalvos() {
  const ul = $('mp-salvos'), lista = guardado(MPT_CHAVE, []);
  ul.innerHTML = '';
  $('mp-salvos-titulo').hidden = !lista.length; ul.hidden = !lista.length; $('mp-apagar').hidden = !lista.length;
  lista.forEach((it) => {
    const li = document.createElement('li'), b = document.createElement('button');
    b.textContent = it.nome + ', ' + it.data;
    b.onclick = () => {
      $('mp-nome').value = it.nome.startsWith('Nascido em') ? '' : it.nome; $('mp-data').value = it.data; $('mp-hora').value = it.hora;
      $('mp-semhora').checked = !!it.semhora; mptOpcaoDe(it.lugar); $('mp-lugar').value = it.lugar; $('mp-lat').value = it.lat; $('mp-lon').value = it.lon;
      $('mp-fusoauto').value = it.fusoauto; $('mp-fuso').value = it.fuso; $('mp-casas').value = it.casas || 'placidus';
      mptSemHora(); mptAlternarLugar(); mptCalcular(false);
    };
    li.appendChild(b); ul.appendChild(li);
  });
}

function mptSemHora() { $('mp-c-hora').hidden = $('mp-semhora').checked; $('mp-c-casas').hidden = $('mp-semhora').checked; }

PREPARAR.mapa = () => {
  const sel = $('mp-lugar');
  if (!sel.options.length) {
    MPT_LUGARES.forEach((L, i) => { const o = document.createElement('option'); o.value = String(i); o.textContent = L[0] + ', ' + L[1]; sel.appendChild(o); });
    const o = document.createElement('option'); o.value = 'outro'; o.textContent = 'Outro lugar: digitar latitude e longitude'; sel.appendChild(o);
    sel.value = '24'; // São Paulo
  }
  mptSemHora(); mptAlternarLugar(); mptListarSalvos();
};

$('b-mapa').onclick = () => ir('mapa');
$('mp-lugar').onchange = mptAlternarLugar;
$('mp-buscar').onclick = mptAcharCidade;
$('mp-busca').addEventListener('keydown', (ev) => { if (ev.key === 'Enter') { ev.preventDefault(); mptAcharCidade(); } });
$('mp-fusoauto').onchange = mptAlternarLugar;
$('mp-semhora').onchange = mptSemHora;
$('mp-calcular').onclick = () => mptCalcular(true);
['mp-nome', 'mp-data', 'mp-hora', 'mp-lat', 'mp-lon', 'mp-fuso'].forEach((id) => $(id).addEventListener('keydown', (ev) => { if (ev.key === 'Enter') { ev.preventDefault(); mptCalcular(true); } }));
$('mp-ler').onclick = () => {
  if (!mptUltimo) return;
  const partes = mptLeitura(mptUltimo.mapa);
  mptUltimo.leitura = partes;
  const box = $('mp-leitura-texto'); box.innerHTML = '';
  partes.forEach((p) => { const el = document.createElement('p'); el.textContent = p; box.appendChild(el); });
  $('mp-leitura').hidden = false;
  falar(partes.slice(0, 2).join(' ') + ' A leitura completa está na tela, por itens.');
  setTimeout(() => $('mp-leitura-titulo').focus(), 120);
};
$('mp-mandar-leitura').onclick = () => { if (mptUltimo && mptUltimo.leitura) A.mandarTexto(mptUltimo.titulo + '\n' + mptUltimo.partes.join('\n') + '\n\nLeitura\n' + mptUltimo.leitura.join('\n')); };
const mptRoda = async () => {
  const cv = document.createElement('canvas');
  await mprDesenhar(cv, mptUltimo.mapa, mptUltimo.titulo, mptUltimo.partes[0].replace(/ Fuso:.*$/, ''));
  return cv.toDataURL('image/jpeg', 0.9);
};
const mptNomeRoda = () => 'Ânima - ' + mptUltimo.titulo + ' - roda';
$('mp-mandar-roda').onclick = async () => { if (!mptUltimo) return; try { falar('Montando a imagem.'); A.mandarImagem(await mptRoda(), '', mptNomeRoda()); } catch (e) { falar('Não consegui montar a imagem: ' + e.message, true); } };
$('mp-guardar-roda').onclick = async () => { if (!mptUltimo) return; try { falar('Montando a imagem.'); A.guardarImagem(await mptRoda(), mptNomeRoda()); } catch (e) { falar('Não consegui montar a imagem: ' + e.message, true); } };
$('mp-mandar').onclick = () => { if (mptUltimo) A.mandarTexto(mptUltimo.titulo + '\n' + mptUltimo.partes.join('\n')); };
$('mp-apagar').onclick = () => { guardar(MPT_CHAVE, []); mptListarSalvos(); falar('Apaguei os mapas guardados neste aparelho.'); };
