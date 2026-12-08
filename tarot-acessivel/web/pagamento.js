// Cobrança pelo link da mesa (versão 1.17): entrada na mesa e perguntas extras, de dois jeitos, à escolha em cada cobrança:
//   pix: Pix "copia e cola" com o valor, feito aqui mesmo com a chave de quem atende; quem atende confere no banco e toca em
//        Pagamento recebido.
//   mp:  link de pagamento do Mercado Pago (Checkout Pro), criado com o token de quem atende (fica só no celular);
//        o app pergunta ao Mercado Pago a cada 8 segundos se já pagou, e libera sozinho.
// Com a entrada esperando pagamento, o link não recebe as cartas (o app manda a mesa vazia) e a chamada não convida.
// O valor e o jeito ficam lembrados para cada tiragem (CFG.cobrancaTiragens).

// no navegador (testes), um Mercado Pago de mentira: cria o link e diz "pago" na segunda pergunta
if (!A.mercadoPago && window.__teste) {
  const perguntas = {};
  A.mercadoPago = (pedido, metodo, caminho, corpo, token) => setTimeout(() => {
    window.__teste.mp = (window.__teste.mp || []).concat([{ metodo, caminho, corpo: corpo ? JSON.parse(corpo) : null, token }]);
    if (!token) { window.mpResposta(pedido, 0, 'falta o token do Mercado Pago nos Ajustes'); return; }
    if (caminho === '/users/me') { window.mpResposta(pedido, 200, JSON.stringify({ id: 1, nickname: 'TESTE' })); return; }
    if (caminho === '/checkout/preferences') { window.mpResposta(pedido, 201, JSON.stringify({ id: 'pref1', init_point: 'https://www.mercadopago.com.br/checkout/v1/redirect?pref_id=pref1' })); return; }
    perguntas[caminho] = (perguntas[caminho] || 0) + 1;
    window.mpResposta(pedido, 200, JSON.stringify({ results: perguntas[caminho] >= 2 ? [{ id: 9, status: 'approved' }] : [] }));
  }, 20);
  A.abrirNavegador = (u) => { window.__teste.navegador = u; };
}

// ---------------------------------------------------------------- Mercado Pago (pela ponte Java)
const MP = { esperando: {}, n: 0 };
function pedirMP(metodo, caminho, corpo) {
  return new Promise((ok) => {
    const pedido = 'mp' + Date.now().toString(36) + (++MP.n);
    MP.esperando[pedido] = ok;
    if (!A.mercadoPago) { delete MP.esperando[pedido]; ok({ status: 0, texto: 'esta versão do app não fala com o Mercado Pago' }); return; }
    A.mercadoPago(pedido, metodo, caminho, corpo ? JSON.stringify(corpo) : '', CFG.mpToken || '');
  });
}
window.mpResposta = (pedido, status, texto) => {
  const ok = MP.esperando[pedido]; delete MP.esperando[pedido];
  let json = null; try { json = JSON.parse(texto); } catch (e) { /* texto puro */ }
  if (ok) ok({ status: Number(status) || 0, texto, json });
};
const erroMP = (r) => r.status === 401 || r.status === 403 ? 'o Mercado Pago não aceitou o token. Confira nos Ajustes.' : r.status ? 'o Mercado Pago respondeu ' + r.status + ((r.json && r.json.message) ? ': ' + r.json.message : '') : r.texto;

// ---------------------------------------------------------------- Pix copia e cola (BR Code com valor)
function pixCampo(id, v) { return id + String(v.length).padStart(2, '0') + v; }
function pixCrc(s) {
  let c = 0xFFFF;
  for (let i = 0; i < s.length; i++) {
    c ^= s.charCodeAt(i) << 8;
    for (let k = 0; k < 8; k++) c = (c & 0x8000 ? (c << 1) ^ 0x1021 : c << 1) & 0xFFFF;
  }
  return c.toString(16).toUpperCase().padStart(4, '0');
}
const pixLimpo = (t, max) => String(t || '').normalize('NFD').replace(/[̀-ͯ]/g, '').replace(/[^A-Za-z0-9 .-]/g, '').trim().toUpperCase().slice(0, max);
/** A chave como o Pix espera: telefone +55..., CPF/CNPJ só números, e-mail e aleatória em minúsculas. */
function chavePixNormal() {
  const c = String(CFG.pixChave || '').trim(), tipo = CFG.pixTipo || 'aleatoria';
  if (!c) return '';
  if (tipo === 'cpf') return c.replace(/\D/g, '');
  if (tipo === 'telefone') { const d = c.replace(/\D/g, ''); return '+' + (d.startsWith('55') && d.length >= 12 ? d : '55' + d); }
  return c.toLowerCase();
}
function pixCopiaECola(valor, ref) {
  const chave = chavePixNormal();
  const conta = pixCampo('00', 'br.gov.bcb.pix') + pixCampo('01', chave);
  let p = pixCampo('00', '01') + pixCampo('26', conta) + pixCampo('52', '0000') + pixCampo('53', '986') +
    pixCampo('54', valor.toFixed(2)) + pixCampo('58', 'BR') + pixCampo('59', pixLimpo(CFG.pixNome, 25) || 'RECEBEDOR') +
    pixCampo('60', pixLimpo(CFG.pixCidade, 15) || 'BRASIL') + pixCampo('62', pixCampo('05', ref.replace(/[^A-Za-z0-9]/g, '').slice(0, 25) || '***')) + '6304';
  return p + pixCrc(p);
}

// ---------------------------------------------------------------- Cobranças da tiragem
const reais = (v) => 'R$ ' + Number(v).toFixed(2).replace('.', ',');
const NOME_TIPO_COBRANCA = { entrada: 'Entrada na mesa', extra: 'Pergunta extra' };
const lerValor = (t) => { const n = Number(String(t || '').replace(/[^\d,.]/g, '').replace(/\.(?=\d{3}(\D|$))/g, '').replace(',', '.')); return isFinite(n) ? Math.round(n * 100) / 100 : 0; };
const entradaPendente = (l) => !!(l && (l.cobrancas || []).some((c) => c.tipo === 'entrada' && c.status === 'aguardando'));

function descreverCobranca(c) {
  return NOME_TIPO_COBRANCA[c.tipo] + (c.desc ? ' (' + c.desc + ')' : '') + ', ' + reais(c.valor) + ', ' + (c.jeito === 'mp' ? 'Mercado Pago' : 'Pix manual') + ': ' +
    (c.status === 'pago' ? 'pago em ' + new Date(c.paga).toLocaleString('pt-BR', { day: '2-digit', month: '2-digit', hour: '2-digit', minute: '2-digit' }) : c.status === 'cancelada' ? 'cancelada' : 'esperando o pagamento');
}
function mostrarCobrancas() {
  const l = leituraNaMesa;
  if (!l) return;
  const lista = l.cobrancas || [], cx = $('pg-lista');
  cx.innerHTML = '';
  lista.forEach((c) => {
    const p = document.createElement('p'); p.className = 'ajuda'; p.textContent = descreverCobranca(c); cx.appendChild(p);
    if (c.status !== 'aguardando') return;
    if (c.jeito === 'pix') {
      const b = document.createElement('button'); b.className = 'principal';
      b.textContent = 'Pagamento recebido: ' + NOME_TIPO_COBRANCA[c.tipo].toLowerCase() + ', ' + reais(c.valor) + ' (conferi no banco)';
      b.onclick = () => marcarPago(l, c, 'Pagamento marcado como recebido.');
      cx.appendChild(b);
    } else {
      const b = document.createElement('button');
      b.textContent = 'Ver agora se já pagou no Mercado Pago';
      b.onclick = () => conferirMP(l, c, true);
      cx.appendChild(b);
    }
    const x = document.createElement('button'); x.className = 'perigo';
    x.textContent = 'Cancelar a cobrança de ' + reais(c.valor);
    x.onclick = async () => {
      if (!(await perguntar('Cancelar a cobrança ' + descreverCobranca(c) + '?', { sim: 'Cancelar a cobrança', nao: 'Voltar' }))) return;
      c.status = 'cancelada'; guardarNaMesa(l); agendarEnvio(l); mostrarCobrancas(); liberarDepoisDaEntrada(l);
      falar('Cobrança cancelada.');
    };
    cx.appendChild(x);
  });
  $('pg-tipo').value = lista.some((c) => c.tipo === 'entrada' && c.status !== 'cancelada') ? 'extra' : $('pg-tipo').value;
  $('pg-desc-caixa').hidden = $('pg-tipo').value !== 'extra';
}
function prepararCobranca() {
  const l = leituraNaMesa;
  if (!l) return;
  const lembrada = (CFG.cobrancaTiragens || {})[l.tiragem.id] || {};
  $('pg-valor').value = lembrada.valor ? String(lembrada.valor).replace('.', ',') : '';
  $('pg-jeito').value = lembrada.jeito || CFG.cobrancaJeito || 'pix';
  $('pg-tipo').value = 'entrada';
  $('pg-desc').value = '';
  mostrarCobrancas();
}
$('pg-tipo').onchange = () => { $('pg-desc-caixa').hidden = $('pg-tipo').value !== 'extra'; };

$('pg-gerar').onclick = async () => {
  const l = leituraNaMesa;
  if (!l) return;
  const valor = lerValor($('pg-valor').value), jeito = $('pg-jeito').value, tipo = $('pg-tipo').value, desc = $('pg-desc').value.trim().slice(0, 80);
  if (!(valor >= 1)) { falar('Escreva o valor, de pelo menos 1 real.', true); $('pg-valor').focus(); return; }
  if (jeito === 'pix' && !chavePixNormal()) { falar('Falta a sua chave Pix: Ajustes, Pagamentos.', true); return; }
  if (jeito === 'mp' && !CFG.mpToken) { falar('Falta o token do Mercado Pago: Ajustes, Pagamentos.', true); return; }
  if (tipo === 'entrada' && entradaPendente(l)) { falar('Já há uma cobrança de entrada esperando pagamento.', true); return; }
  const c = { id: 'c' + Date.now().toString(36), tipo, valor, jeito, status: 'aguardando', criada: Date.now(), desc: tipo === 'extra' ? desc : '' };
  c.ref = 'anima-' + l.id + '-' + c.id;
  const titulo = NOME_TIPO_COBRANCA[tipo] + ': ' + l.tiragem.nome + (c.desc ? ' (' + c.desc + ')' : '') + ((CFG.oraculista || '').trim() ? ', com ' + CFG.oraculista.trim() : '');
  if (jeito === 'pix') {
    c.pix = pixCopiaECola(valor, c.id.toUpperCase());
  } else {
    falar('Criando o link de pagamento no Mercado Pago.');
    const r = await pedirMP('POST', '/checkout/preferences', {
      items: [{ title: titulo.slice(0, 250), quantity: 1, unit_price: valor, currency_id: 'BRL' }],
      external_reference: c.ref, payment_methods: { installments: 1 }, statement_descriptor: 'ANIMA'
    });
    if (!(r.status >= 200 && r.status < 300 && r.json && r.json.init_point)) { falar('Não criei a cobrança: ' + erroMP(r), true); return; }
    c.mpLink = r.json.init_point;
  }
  l.cobrancas = (l.cobrancas || []).concat([c]);
  CFG.cobrancaTiragens = Object.assign({}, CFG.cobrancaTiragens, { [l.tiragem.id]: { valor, jeito } });
  salvarCfg();
  guardarNaMesa(l); agendarEnvio(l); mostrarCobrancas();
  falar('Cobrança criada: ' + descreverCobranca(c) + '.' + (linkValido(l) ? ' Já aparece no link da mesa.' : ' Vai aparecer no link quando você mandar.') +
    (tipo === 'entrada' ? ' Até pagar, o link não mostra as cartas.' : ''), true);
};

function marcarPago(l, c, frase) {
  if (c.status === 'pago') return;
  c.status = 'pago'; c.paga = Date.now();
  guardarNaMesa(l); agendarEnvio(l);
  if (leituraNaMesa === l) mostrarCobrancas();
  if (CFG.vibrar) A.vibrarRitmo ? A.vibrarRitmo('0,60,100,60,100,120') : A.vibrar(150);
  falar(frase + ' ' + NOME_TIPO_COBRANCA[c.tipo] + ', ' + reais(c.valor) + '.' + (c.tipo === 'entrada' ? ' O link já mostra a mesa.' : ''), true);
  liberarDepoisDaEntrada(l);
}
/** Pago (ou cancelado) a entrada: quem está no link recebe o convite da chamada, se ela estiver ligada. */
function liberarDepoisDaEntrada(l) {
  if (!entradaPendente(l) && CH.ativa && CH.leitura === l) CH.vendo.forEach(convidar);
}
const convidarAntesPagamento = convidar;
convidar = function (id) { if (entradaPendente(CH.leitura)) return; return convidarAntesPagamento(id); };

async function conferirMP(l, c, falarSempre) {
  if (c.status !== 'aguardando' || c.jeito !== 'mp' || c.conferindo) return;
  c.conferindo = true;
  try {
    const r = await pedirMP('GET', '/v1/payments/search?external_reference=' + encodeURIComponent(c.ref) + '&sort=date_created&criteria=desc');
    if (r.status === 200 && r.json && Array.isArray(r.json.results)) {
      if (r.json.results.some((p) => p.status === 'approved')) marcarPago(l, c, 'Pagamento recebido pelo Mercado Pago.');
      else if (falarSempre) falar(r.json.results.some((p) => p.status === 'pending' || p.status === 'in_process') ? 'O pagamento começou, mas ainda não foi aprovado.' : 'Ainda não pagou.');
    } else if (falarSempre) falar('Não consegui ver: ' + erroMP(r), true);
  } finally { delete c.conferindo; }
}
// a cada 8 segundos, enquanto houver cobrança do Mercado Pago esperando na mesa aberta
setInterval(() => {
  const l = leituraNaMesa;
  if (!l || !l.cobrancas) return;
  l.cobrancas.filter((c) => c.jeito === 'mp' && c.status === 'aguardando').forEach((c) => conferirMP(l, c, false));
}, 8000);

// ---------------------------------------------------------------- O que vai para o link
const estadoParaClienteAntesPagamento = estadoParaCliente;
estadoParaCliente = function (l) {
  const e = estadoParaClienteAntesPagamento(l);
  const lista = (l.cobrancas || []).filter((c) => c.status !== 'cancelada');
  if (lista.length) {
    e.cobrancas = lista.map((c) => ({ id: c.id, tipo: c.tipo, valor: c.valor, jeito: c.jeito, status: c.status, desc: c.desc || '', pix: c.pix || '', mpLink: c.mpLink || '' }));
    e.recebedor = pixLimpo(CFG.pixNome, 25);
  }
  if (entradaPendente(l)) {
    // sem pagar a entrada, as cartas não saem do celular
    e.bloqueada = true;
    e.cartas = e.cartas.map(() => null);
  }
  return e;
};

// ---------------------------------------------------------------- Mesa e Ajustes
const prepararMesaAntesPagamento = PREPARAR.mesa;
PREPARAR.mesa = () => { if (prepararMesaAntesPagamento) prepararMesaAntesPagamento(); prepararCobranca(); };

const CAMPOS_PAGAMENTO = { 'cf-pix-tipo': 'pixTipo', 'cf-pix-chave': 'pixChave', 'cf-pix-nome': 'pixNome', 'cf-pix-cidade': 'pixCidade', 'cf-mp-token': 'mpToken', 'cf-cobranca-jeito': 'cobrancaJeito' };
const prepararAjustesAntesPagamento = PREPARAR.ajustes;
PREPARAR.ajustes = () => {
  if (prepararAjustesAntesPagamento) prepararAjustesAntesPagamento();
  Object.entries(CAMPOS_PAGAMENTO).forEach(([id, k]) => { $(id).value = CFG[k] || $(id).dataset.padrao || ''; });
};
Object.entries(CAMPOS_PAGAMENTO).forEach(([id, k]) => { $(id).addEventListener('change', () => { CFG[k] = $(id).value.trim(); salvarCfg(); }); });
$('cf-mp-testar').onclick = async () => {
  CFG.mpToken = $('cf-mp-token').value.trim(); salvarCfg();
  if (!CFG.mpToken) { falar('Cole o token antes.', true); return; }
  falar('Testando o token.');
  const r = await pedirMP('GET', '/users/me');
  if (r.status === 200 && r.json) falar('O token funciona. Conta do Mercado Pago: ' + (r.json.nickname || r.json.email || r.json.id) + '.' + (/^TEST-/.test(CFG.mpToken) ? ' É um token de teste: os pagamentos não são de verdade.' : ''), true);
  else falar('O token não funcionou: ' + erroMP(r), true);
};
$('cf-mp-obter').onclick = () => A.abrirNavegador ? A.abrirNavegador('https://www.mercadopago.com.br/developers/panel/app') : null;
$('cf-pix-testar').onclick = () => {
  if (!chavePixNormal()) { falar('Escreva a chave Pix antes.', true); return; }
  const c = pixCopiaECola(1, 'TESTE');
  if (A.copiarTexto) A.copiarTexto(c); else if (navigator.clipboard) navigator.clipboard.writeText(c).catch(() => {});
  window.__pixTeste = c;
  falar('Copiei um Pix de teste de 1 real para a sua chave. Cole no app do banco em Pix copia e cola e confira o nome e o valor, sem pagar.', true);
};
