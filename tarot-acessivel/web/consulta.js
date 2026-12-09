// Versão 1.17: dados da consulta (nome completo, nascimento, data da consulta, pergunta) e conversa por escrito
// com o consulente pelo link da mesa. As duas coisas ficam guardadas na tiragem (leitura) e podem ir para o material em PDF.

// ---------------------------------------------------------------- Guardar na tiragem que está na mesa
/** Grava na tiragem da mesa: a de agora (salvarLeitura) ou uma do histórico (direto no histórico). */
function guardarNaMesa(l) {
  if (!l) return;
  if (!mesaSoLeitura && leitura && leitura.id === l.id) { Object.assign(leitura, l === leitura ? {} : l); salvarLeitura(); return; }
  const i = historico.findIndex((h) => h.id === l.id);
  if (i >= 0) {
    ['nomeCompleto', 'nascimento', 'pergunta', 'data', 'chat', 'chatFechado', 'notas', 'cobrancas'].forEach((k) => { if (l[k] !== undefined) historico[i][k] = l[k]; });
    guardar('tarot.historico', historico);
  }
}
const dataBR = (iso) => { if (!iso) return ''; const [a, m, d] = iso.split('-'); return d && m && a ? d + '/' + m + '/' + a : iso; };
const isoDoDia = (t) => { const d = new Date(t); return d.getFullYear() + '-' + String(d.getMonth() + 1).padStart(2, '0') + '-' + String(d.getDate()).padStart(2, '0'); };

// ---------------------------------------------------------------- Dados da consulta
// Nova tiragem: os campos entram na leitura nova (não no modo Praticar, que esconde a caixa do consulente).
const novaLeituraAntesConsulta = novaLeitura;
novaLeitura = function (b, tiragem, cliente, invertidas) {
  novaLeituraAntesConsulta(b, tiragem, cliente, invertidas);
  if (!$('e-cliente-caixa').hidden) {
    const nome = $('e-nome-completo').value.trim(), nasc = $('e-nascimento').value, perg = $('e-pergunta').value.trim();
    if (nome) leitura.nomeCompleto = nome;
    if (nasc) leitura.nascimento = nasc;
    if (perg) leitura.pergunta = perg;
    guardar('tarot.leitura', leitura);
  }
};
const prepararEscolhaAntesConsulta = PREPARAR.escolha;
PREPARAR.escolha = () => {
  if (prepararEscolhaAntesConsulta) prepararEscolhaAntesConsulta();
  $('e-nome-completo').value = ''; $('e-nascimento').value = ''; $('e-pergunta').value = '';
};

// Mesa: ver e mudar
const prepararMesaAntesConsulta = PREPARAR.mesa;
PREPARAR.mesa = () => {
  if (prepararMesaAntesConsulta) prepararMesaAntesConsulta();
  const l = leituraNaMesa;
  if (!l) return;
  $('m-nome-completo').value = l.nomeCompleto || '';
  $('m-nascimento').value = l.nascimento || '';
  $('m-data-consulta').value = isoDoDia(l.data);
  $('m-pergunta').value = l.pergunta || '';
  $('m-pergunta-imagem').checked = !!CFG.perguntaNaImagem;
  $('m-consulta').open = false;
  mostrarConversaNoApp();
};
function campoDaConsulta(id, chave, limpar) {
  $(id).addEventListener('change', () => {
    const l = leituraNaMesa; if (!l) return;
    const v = limpar ? $(id).value.trim() : $(id).value;
    if (v) l[chave] = v; else delete l[chave];
    guardarNaMesa(l);
    if (chave === 'pergunta') { atualizarMesa(); if (window.agendarEnvio) agendarEnvio(l); }
  });
}
campoDaConsulta('m-nome-completo', 'nomeCompleto', true);
campoDaConsulta('m-nascimento', 'nascimento', false);
campoDaConsulta('m-pergunta', 'pergunta', true);
$('m-data-consulta').addEventListener('change', () => {
  const l = leituraNaMesa, v = $('m-data-consulta').value;
  if (!l || !v) return;
  const d = new Date(l.data), [a, m, dia] = v.split('-').map(Number);
  d.setFullYear(a, m - 1, dia);
  l.data = d.getTime();
  guardarNaMesa(l);
  atualizarMesa();
  if (window.agendarEnvio) agendarEnvio(l);
  falar('Data da consulta: ' + d.toLocaleDateString('pt-BR') + '.');
});
$('m-pergunta-imagem').onchange = () => { CFG.perguntaNaImagem = $('m-pergunta-imagem').checked; salvarCfg(); };

// a pergunta no resumo da mesa (lido pelo TalkBack)
const aoAtualizarMesaAntesConsulta = window.aoAtualizarMesa;
window.aoAtualizarMesa = (l) => {
  if (aoAtualizarMesaAntesConsulta) aoAtualizarMesaAntesConsulta(l);
  if (l.pergunta) $('mesa-resumo').textContent += ' Pergunta: ' + l.pergunta;
};
// a pergunta no texto que vai junto com a imagem
const textoLegendaAntesConsulta = textoLegenda;
textoLegenda = function (l) {
  const t = textoLegendaAntesConsulta(l);
  if (!CFG.perguntaNaImagem || !l.pergunta) return t;
  const linhas = t.split('\n');
  linhas.splice(1, 0, 'Pergunta: ' + l.pergunta);
  return linhas.join('\n');
};
// e no link da mesa (só a pergunta; o nome completo e o nascimento não saem do celular)
const estadoParaClienteAntesConsulta = estadoParaCliente;
estadoParaCliente = function (l) {
  const e = estadoParaClienteAntesConsulta(l);
  if (l.pergunta) e.pergunta = l.pergunta;
  e.chat = !l.chatFechado;
  return e;
};

/** As linhas dos dados da consulta, para o material em PDF. */
function linhasDaConsulta(l) {
  const r = [];
  if (l.nomeCompleto) r.push('Consulente: ' + l.nomeCompleto);
  if (l.nascimento) r.push('Data de nascimento: ' + dataBR(l.nascimento));
  if (l.nomeCompleto || l.nascimento || l.pergunta) r.push('Data da consulta: ' + new Date(l.data).toLocaleDateString('pt-BR'));
  if (l.pergunta) r.push('Pergunta: ' + l.pergunta);
  return r;
}

// ---------------------------------------------------------------- Conversa por escrito
const quemAtendeAqui = () => (CFG.oraculista || '').trim() || 'Oraculista';
const quemConsulta = (l, m) => m.quem || (l && (l.cliente || (l.nomeCompleto || '').split(' ')[0])) || 'Consulente';
const horaMsg = (q) => new Date(q).toLocaleTimeString('pt-BR', { hour: '2-digit', minute: '2-digit' });

function mostrarConversaNoApp() {
  const l = leituraNaMesa, cx = $('chat-caixa');
  if (!l) return;
  cx.hidden = !linkValido(l);
  $('chat-aberto').checked = !l.chatFechado;
  const ol = $('chat-lista'); ol.innerHTML = '';
  const lista = l.chat || [];
  $('chat-vazio').hidden = lista.length > 0;
  lista.forEach((m) => {
    // balões (1.27): a sua mensagem à direita, a do consulente à esquerda; o leitor de tela lê "Você, 14:02: texto"
    const li = document.createElement('li');
    li.className = m.de === 'o' ? 'minha' : 'dele';
    const q = document.createElement('span'); q.className = 'quem';
    q.textContent = (m.de === 'o' ? 'Você' : quemConsulta(l, m)) + ', ' + horaMsg(m.quando) + ': ';
    li.append(q, document.createTextNode(m.t));
    ol.appendChild(li);
  });
  ol.hidden = !lista.length;
  ol.scrollTop = ol.scrollHeight;
}
/** Chega pelo WebSocket da mesa (chamada.js): {chatHist}, {chat}, ou avisos. */
window.chatChegou = (d) => {
  const l = CH.leitura;
  if (!l) return;
  if (d.chatCheio) { falar('A conversa desta mesa chegou ao limite de 300 mensagens.', true); return; }
  if (d.chatDevagar) { falar('Espere um instante e mande de novo.'); return; }
  if (d.chatFechado) return;
  l.chat = l.chat || [];
  const tinha = new Set(l.chat.map((m) => m.n));
  const novas = (d.chatHist || [d.chat]).filter((m) => m && typeof m.n === 'number' && !tinha.has(m.n));
  if (!novas.length) return;
  l.chat.push(...novas.map((m) => ({ n: m.n, de: m.de === 'o' ? 'o' : 'c', quem: String(m.quem || ''), t: String(m.t || ''), quando: Number(m.quando) || Date.now() })));
  l.chat.sort((a, b) => a.n - b.n);
  guardarNaMesa(l);
  if (leituraNaMesa === l && telaAtual === 'mesa') mostrarConversaNoApp();
  if (leituraNaMesa === l && window.avisarAbaConsulente) avisarAbaConsulente(novas.filter((m) => m.de === 'c').length || 0);
  // só as que chegaram agora, de quem consulta, são lidas em voz alta
  if (d.chat && d.chat.de === 'c') {
    if (CFG.vibrar) vibrarFx('virou', 30);
    if (window.somDeAviso) somDeAviso();
    falar('Mensagem de ' + quemConsulta(l, d.chat) + ': ' + d.chat.t, true);
  } else if (d.chatHist && novas.some((m) => m.de === 'c')) {
    const n = novas.filter((m) => m.de === 'c').length;
    falar(n === 1 ? 'Chegou uma mensagem do consulente na conversa por escrito.' : 'Chegaram ' + n + ' mensagens do consulente na conversa por escrito.');
  }
};
$('chat-mandar').onclick = () => {
  const t = $('chat-texto').value.trim();
  if (!t) { falar('Escreva a mensagem antes.'); $('chat-texto').focus(); return; }
  if (!CH.ws || CH.ws.readyState !== 1) { falar('Sem conexão com a mesa agora. Tente de novo em instantes.', true); return; }
  CH.ws.send(JSON.stringify({ chat: t }));
  $('chat-texto').value = '';
  falar('Mensagem mandada.');
};
$('chat-aberto').onchange = () => {
  const l = leituraNaMesa; if (!l) return;
  if ($('chat-aberto').checked) delete l.chatFechado; else l.chatFechado = true;
  guardarNaMesa(l);
  if (window.agendarEnvio) agendarEnvio(l);
  falar($('chat-aberto').checked ? 'O consulente pode escrever.' : 'Conversa fechada: o consulente não pode mais escrever.');
};
// o quadro aparece junto com o link
const atualizarLinkAntesConversa = atualizarLinkNaMesa;
atualizarLinkNaMesa = (l) => { atualizarLinkAntesConversa(l); mostrarConversaNoApp(); };

// ---------------------------------------------------------------- No material em PDF
/** Texto da conversa para uma página do material. */
function textoDaConversa(l) {
  return (l.chat || []).map((m) => (m.de === 'o' ? quemAtendeAqui() : quemConsulta(l, m)) + ' (' + new Date(m.quando).toLocaleDateString('pt-BR') + ', ' + horaMsg(m.quando) + '): ' + m.t).join('\n\n');
}
const pôrTiragemAntesConsulta = pôrTiragem;
pôrTiragem = async function (m) {
  const l = leituraParaPdf;
  const antes = m.paginas.length;
  // a pergunta e os dados da consulta vão no texto embaixo da tiragem (dá para mudar depois)
  const dados = l ? linhasDaConsulta(l) : [];
  const temConversa = !!(l && l.chat && l.chat.length);
  if (l && (dados.length || temConversa)) {
    const irAntes = ir;
    // segura a ida para o material até acrescentar as páginas daqui
    let pendente = null;
    ir = function (...a) { pendente = a; };
    try { await pôrTiragemAntesConsulta(m); } finally { ir = irAntes; }
    const pTir = m.paginas[antes];
    if (pTir && pTir.tipo === 'tiragem' && dados.length && !(pTir.texto || '').trim()) pTir.texto = dados.join('\n');
    if (temConversa) {
      const n = l.chat.length;
      const sim = await perguntar('Inserir também a conversa por escrito com o consulente (' + n + (n === 1 ? ' mensagem' : ' mensagens') + ') numa página do material?', { sim: 'Inserir', nao: 'Não' });
      if (sim) m.paginas.push({ tipo: 'texto', titulo: 'Conversa com ' + (l.cliente || (l.nomeCompleto || '').split(' ')[0] || 'o consulente'), texto: textoDaConversa(l) });
    }
    m.mudado = Date.now(); salvarMateriais();
    if (pendente) ir(...pendente);
    return;
  }
  return pôrTiragemAntesConsulta(m);
};
// na capa do material, o nome completo (quando houver)
const novoMaterialAntesConsulta = novoMaterial;
novoMaterial = function (nome, l) {
  const m = novoMaterialAntesConsulta(nome, l);
  if (l && l.nomeCompleto && m.paginas[0] && m.paginas[0].tipo === 'capa') m.paginas[0].cliente = l.nomeCompleto;
  return m;
};
// a cópia da tiragem que vai para o material leva também os dados da consulta e a conversa (as anotações não)
const copiaDaLeituraAntesConsulta = copiaDaLeitura;
copiaDaLeitura = function (l) {
  const c = copiaDaLeituraAntesConsulta(l);
  ['nomeCompleto', 'nascimento', 'pergunta'].forEach((k) => { if (l[k]) c[k] = l[k]; });
  if (l.chat && l.chat.length) c.chat = JSON.parse(JSON.stringify(l.chat));
  return c;
};
