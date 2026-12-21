// Teste do arquivo do consulente: node tarot-acessivel/ferramentas/testar_consulta_texto.js
// Confere que pergunta e título aparecem uma vez, que os oráculos únicos não repetem, a ordem, o aviso e o fecho.
const vm = require('vm'), fs = require('fs'), path = require('path');
let falhas = 0;
const ok = (c, m) => { if (!c) { falhas++; console.log('FALHOU: ' + m); } };
const el = () => new Proxy(function () {}, { get: (t, k) => (k === 'style' ? {} : k === 'dataset' ? {} : el()), set: () => true, apply: () => el() });
const cfg = {};
let falado = [];
const q = (id, data, itens, extra) => Object.assign({ id, consulenteId: 'c1', data, itens }, extra || {});
const it = (id, tipo, titulo, pergunta, texto, data, extra) => Object.assign({ id, tipo, titulo, pergunta, texto, data, nota: '', recado: '' }, extra || {});
const consultas = [
  q('q1', Date.UTC(2026, 0, 10), [
    it('i1', 'mapa', 'Mapa astral de Sabrina', '', 'Sol em Peixes\nLua em Touro', 1),
    it('i2', 'oraculos', 'Pêndulo: Sim', 'Devo mudar?', 'Pergunta: Devo mudar?\nSim, com cuidado.', 2),
    it('i3', 'mais', 'Chakras: Cardíaco', 'E o amor?', 'Pergunta: E o amor?\nChakras: Cardíaco\nRespire fundo.', 3),
    it('i4', 'cartas', 'Cruz celta (Rider)', 'Carreira?', 'Cruz celta para Sabrina (10/01/2026)\n1. Passado: O Louco', 4)
  ]),
  q('q2', Date.UTC(2026, 5, 10), [
    it('i5', 'mapa', 'Mapa astral de Sabrina', '', 'Sol em Peixes\nLua em Touro (refeito)', 5),
    it('i6', 'calculos', 'Numerologia', '', 'Caminho 7', 6),
    it('i7', 'sinastria', 'Sinastria de Ana e Bia', '', 'Venus em Libra', 7),
    it('i8', 'oraculos', 'Sim ou não: Sim', 'Vou viajar?', 'Pergunta: Vou viajar?\nSim.', 8, { recado: 'Boa viagem' })
  ], { recado: 'Volte em breve' })
];
const ctx = {
  console, CFG: cfg, PREPARAR: {}, $: () => el(), document: { createElement: () => el(), createTextNode: () => ({}) },
  salvarCfg() {}, falar: (t) => falado.push(t), A: {}, csGravarCamposConsulta() {},
  csSemAcento: (s) => String(s || '').normalize('NFD').replace(/[̀-ͯ]/g, '').toLowerCase().replace(/\s+/g, ' ').trim(),
  csConsultasDe: () => consultas, csItensDe: (x) => x.itens, csTiragensAvulsas: () => [], csItemDeLeitura: () => ({}),
  csData: (t) => new Date(t).toLocaleDateString('pt-BR', { timeZone: 'UTC' }), csPlural: (n, a, b) => n + ' ' + (n === 1 ? a : b),
  csNomeOraculo: (id) => ({ mapa: 'Mapa astral', oraculos: 'Oráculos rápidos', mais: 'Mais oráculos', cartas: 'Cartas', calculos: 'Cálculos', sinastria: 'Sinastria' }[id] || id),
  csCanvasesDe: async () => [], csConsulente: () => ({ id: 'c1', nome: 'Sabrina' }), csVendoC: 'c1', csSalvarC() {}
};
vm.createContext(ctx);
vm.runInContext(fs.readFileSync(path.join(__dirname, '..', 'web', 'arquivo.js'), 'utf8') + '\nglobalThis.T = { csCorpo, csMontarArquivo, csTextoArquivo, csBlocosArquivo, arq, arqModeloAtual, arqResumoFalado, arqFecho, arqRodape, ARQ_MODELOS };', ctx);
const T = ctx.T, c = { id: 'c1', nome: 'Sabrina' };
const conta = (s, t) => s.split(t).length - 1;

// 1. csCorpo tira a repetição e é idempotente
const pend = consultas[0].itens[1], mais = consultas[0].itens[2], cartas = consultas[0].itens[3];
ok(!/Pergunta/.test(T.csCorpo(pend)) && /Sim, com cuidado/.test(T.csCorpo(pend)), 'pêndulo sem pergunta repetida');
ok(!/Pergunta/.test(T.csCorpo(mais)) && !/^Chakras: Cardíaco/m.test(T.csCorpo(mais)) && /Respire fundo/.test(T.csCorpo(mais)), 'mais oráculos sem pergunta nem título repetidos');
ok(!/Cruz celta/.test(T.csCorpo(cartas)) && /Passado: O Louco/.test(T.csCorpo(cartas)), 'cartas sem a linha do título');
const corpo = T.csCorpo(pend);
ok(T.csCorpo({ ...pend, texto: corpo }) === corpo, 'csCorpo é idempotente');
ok(T.csCorpo({ tipo: 'x', titulo: 'T', pergunta: '', texto: 'Pergunta: sozinha\nlinha' }).includes('Pergunta: sozinha'), 'sem campo pergunta, a linha fica');

// 2. texto do arquivo, modelo completo
T.arq().ordem = 'recente'; T.arq().nome = 'Atendimento Lua'; T.arq().frase = 'Vá em paz.'; T.arq().contatos.instagram = '@lua';
const m = T.csMontarArquivo(c, null, 'tudo');
ok(m.unicos.length === 3, 'três oráculos únicos: ' + m.unicos.length);
ok(m.unicos.find((x) => x.tipo === 'mapa').id === 'i5', 'mapa: fica o mais recente');
ok(m.sec[0].data > m.sec[1].data, 'mais recente primeiro');
const t = T.csTextoArquivo(c, m);
ok(conta(t, 'Mapa astral de Sabrina') === 1, 'mapa uma vez só');
ok(conta(t, 'Pergunta: Devo mudar?') === 1, 'pergunta do pêndulo uma vez');
ok(conta(t, 'Pergunta: Vou viajar?') === 1, 'pergunta do sim ou não uma vez');
ok(conta(t, 'Pergunta: E o amor?') === 1, 'pergunta dos chakras uma vez');
ok(conta(t, 'Cruz celta') === 1, 'título da tiragem uma vez');
ok(conta(t, 'reflexão') === 1, 'aviso uma vez só');
ok(t.trim().split('\n').slice(-3).join('\n').includes('reflexão'), 'aviso no fim');
ok(/Vá em paz\./.test(t) && /Instagram: @lua/.test(t), 'frase e contato no fecho');
ok(t.indexOf('Sinastria de Ana e Bia') < t.indexOf('Consulta de'), 'únicos antes do caderno');
ok(/Recado: Boa viagem/.test(t) && /Recado da consulta: Volte em breve/.test(t), 'recados');
ok(!/nota|Gerado pelo/.test(t), 'sem anotação nem marca do app');

// 3. ordem antiga primeiro e ordem própria da pessoa
T.arq().ordem = 'antiga';
ok(T.csMontarArquivo(c, null, 'tudo').sec[0].data < T.csMontarArquivo(c, null, 'tudo').sec[1].data, 'mais antiga primeiro');
c.ordemArquivo = 'recente';
ok(T.csMontarArquivo(c, null, 'tudo').sec[0].data > T.csMontarArquivo(c, null, 'tudo').sec[1].data, 'a ordem da pessoa vale mais que a padrão');
delete c.ordemArquivo; T.arq().ordem = 'recente';

// 4. caixas desmarcadas
T.arq().itens.perguntas = false; T.arq().itens.mapa = false; T.arq().itens.aviso = false; T.arq().itens.dataConsulta = false;
const t2 = T.csTextoArquivo(c, T.csMontarArquivo(c, null, 'tudo'));
ok(!/Pergunta:/.test(t2), 'sem perguntas'); ok(!/Mapa astral de/.test(t2), 'sem mapa'); ok(!/reflexão/.test(t2), 'sem aviso'); ok(!/Consulta de/.test(t2) && /Consulta 1/.test(t2), 'sem data de consulta');
ok(T.arqModeloAtual() === 'personalizado', 'modelo vira personalizado ao mexer');
Object.assign(T.arq().itens, T.ARQ_MODELOS.enxuto.itens);
ok(T.arqModeloAtual() === 'enxuto', 'modelo enxuto reconhecido');
Object.assign(T.arq().itens, T.ARQ_MODELOS.completo.itens);

// 5. blocos do PDF: pergunta e título uma vez, sem página só com o rodapé forçado, fecho uma vez
(async () => {
  const b = await T.csBlocosArquivo(c, T.csMontarArquivo(c, null, 'tudo'));
  const s = b.map((x) => x.s || '').join('\n');
  ok(conta(s, 'Pergunta: Devo mudar?') === 1, 'PDF: pergunta uma vez');
  ok(conta(s, 'Mapa astral de Sabrina') >= 1 && conta(s, 'Mapa astral de Sabrina') <= 2, 'PDF: mapa só no índice e no corpo');
  ok(b[b.length - 1].t !== 'quebra', 'PDF: não termina em quebra de página');
  ok(!/Gerado pelo Ânima/.test(s), 'PDF: sem marca do app');
  const f = T.arqFecho().map((x) => x.s).join('\n');
  ok(conta(f, 'reflexão') === 1, 'fecho com o aviso uma vez');
  ok(T.arqRodape()(2, 5) === 'Atendimento Lua, página 2 de 5', 'rodapé: ' + T.arqRodape()(2, 5));
  T.arq().nome = ''; ok(T.arqRodape()(1, 3) === 'página 1 de 3', 'rodapé sem nome');
  ok(/Para Sabrina/.test(T.arqResumoFalado(c, null, 'tudo')), 'resumo falado');
  console.log(falhas ? falhas + ' falha(s)' : 'Tudo certo: arquivo do consulente');
  process.exit(falhas ? 1 : 0);
})();
