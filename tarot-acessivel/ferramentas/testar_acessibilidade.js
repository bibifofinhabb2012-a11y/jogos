// Teste de acessibilidade do Ânima (piloto): node tarot-acessivel/ferramentas/testar_acessibilidade.js
// Abre cada tela (função ir() da página) num Chromium sem janela e confere o que o TalkBack lê.
// Com A11Y_VERBOSO=1 lista também cada cenário conferido e quantos controles tinha.
// Saída: relatório em texto (também gravado em RELATORIO_A11Y.txt ao lado deste arquivo) e código 1 se houver falha.
// Não substitui o teste no aparelho: só pega erro estrutural (sem nome, sem alt, foco escondido, id repetido).
const fs = require('fs'), path = require('path');
const { chromium } = require('playwright');
const { servir, auditar, auditarDocumento } = require('../../_padroes/a11y/auditar.js');

const WEB = path.join(__dirname, '..', 'web');
const SAIDA = path.join(__dirname, 'RELATORIO_A11Y.txt');

// Roda dentro da página, uma vez: cria dados de mentira (baralho próprio, consulente, consultas, tiragem, material)
// para as telas que só abrem com estado. Nada disso é gravado fora do navegador do teste.
function semear() {
  const rws = BARALHOS.find((b) => b.embutido);
  const proprio = { id: 'meu-teste', nome: 'Baralho de teste', embutido: false, criado: 1, proporcao: 350 / 600,
    cartas: [{ id: 'c1', nome: 'Carta um' }, { id: 'c2', nome: 'Carta dois' }, { id: 'c3', nome: 'Carta três' }], fotos: { c1: { w: 350, h: 600, v: 1 } } };
  BARALHOS.push(proprio);
  const tiragem = TIRAGENS.find((t) => t.id === 'tres');
  novaLeitura(rws, tiragem, 'Pessoa Teste', false);
  leitura.cartas = leitura.cartas.map((_, i) => ({ id: rws.cartas[i].id, nome: rws.cartas[i].nome, inv: i === 1 }));
  window.__leitura = JSON.parse(JSON.stringify(leitura));
  consulentes.push({ id: 'c-teste', nome: 'Pessoa Teste', nasc: '1990-03-25', hora: '14:30', lugar: 'São Paulo', notas: 'nota', criado: 1 });
  const hoje = Date.now();
  const itens = [
    { id: 'i1', tipo: 'iching', titulo: 'Hexagrama 1', pergunta: 'Devo seguir?', texto: 'primeira linha\nsegunda linha', data: hoje - 2000, nota: 'minha nota', recado: 'um recado' },
    { id: 'i2', tipo: 'calculos', titulo: 'Numerologia', pergunta: '', texto: 'texto do cálculo', data: hoje - 1000 }
  ];
  consultas.push({ id: 'q1', consulenteId: 'c-teste', data: hoje - 5000, tema: 'Amor', oraculos: ['cartas', 'iching', 'calculos'], itens, encerrada: 0 });
  consultas.push({ id: 'q2', consulenteId: 'c-teste', data: hoje - 90000000, tema: '', oraculos: ['cartas'], itens: [], encerrada: hoje - 80000000 });
  consultas.push({ id: 'q-eu', eu: true, data: hoje, itens: JSON.parse(JSON.stringify(itens)) });
  const h = JSON.parse(JSON.stringify(__leitura)); h.consultaId = 'q1'; h.consulenteId = 'c-teste'; historico.unshift(h);
  const m = novoMaterial('Material de teste', __leitura);
  m.paginas.push({ tipo: 'tiragem', titulo: __leitura.tiragem.nome, texto: 'texto da tiragem', leitura: copiaDaLeitura(__leitura) });
  m.paginas.push({ tipo: 'carta', titulo: '', texto: '', carta: { baralhoId: rws.id, id: rws.cartas[0].id, nome: rws.cartas[0].nome, inv: false, posicao: 1, papel: '' } });
  m.paginas.push({ tipo: 'texto', titulo: 'Um texto', texto: 'palavras do texto' });
  window.__mat = m.id;
  window.__rws = rws.id;
}

// Cenários das telas que só abrem com estado: { rotulo, tela, preparo (roda na página), depois (opcional, roda depois de abrir) }.
const CENARIOS = [
  { rotulo: 'consulente', tela: 'consulente', preparo: "csVendoC = 'c-teste';" },
  { rotulo: 'consulta de consulente em andamento', tela: 'consulta', preparo: "csVendoQ = 'q1'; csDefinirAtiva('q1'); csUltimoItemId = 'i1';" },
  { rotulo: 'consulta encerrada', tela: 'consulta', preparo: "csVendoQ = 'q2'; csDefinirAtiva(null); csUltimoItemId = null;" },
  { rotulo: 'consulta Para mim', tela: 'consulta', preparo: "csVendoQ = 'q-eu'; csDefinirAtiva('q-eu'); csUltimoItemId = '*';" },
  { rotulo: 'embaralhar', tela: 'embaralhar', preparo: "leitura = JSON.parse(JSON.stringify(__leitura)); leitura.cartas = leitura.cartas.map(() => null); embaralhandoClar = null;" },
  { rotulo: 'mesa, tirando', tela: 'mesa', preparo: "leituraNaMesa = JSON.parse(JSON.stringify(__leitura)); mesaSoLeitura = false; baralhoDoMonte = acharBaralho(__rws); monte = monteSemAsDaMesa(baralhoDoMonte, leituraNaMesa);", abas: true },
  { rotulo: 'mesa, só leitura', tela: 'mesa', preparo: "leituraNaMesa = JSON.parse(JSON.stringify(__leitura)); leituraNaMesa.id += 'g'; mesaSoLeitura = true;", abas: true },
  { rotulo: 'material', tela: 'material', preparo: "matAberto = __mat;" },
  { rotulo: 'página, capa', tela: 'pagina', preparo: "matAberto = __mat; paginaAberta = 0;" },
  { rotulo: 'página, tiragem', tela: 'pagina', preparo: "matAberto = __mat; paginaAberta = 1;" },
  { rotulo: 'página, carta', tela: 'pagina', preparo: "matAberto = __mat; paginaAberta = 2;" },
  { rotulo: 'página, texto', tela: 'pagina', preparo: "matAberto = __mat; paginaAberta = 3;" },
  { rotulo: 'baralho embutido', tela: 'baralho', preparo: "baralhoAberto = __rws;" },
  { rotulo: 'baralho próprio', tela: 'baralho', preparo: "baralhoAberto = 'meu-teste';" },
  { rotulo: 'carta de baralho embutido', tela: 'carta', preparo: "baralhoAberto = __rws; cartaAberta = 0; emSequencia = false;" },
  { rotulo: 'carta própria com foto', tela: 'carta', preparo: "baralhoAberto = 'meu-teste'; cartaAberta = 0; emSequencia = false;" },
  { rotulo: 'carta própria sem foto', tela: 'carta', preparo: "baralhoAberto = 'meu-teste'; cartaAberta = 1; emSequencia = false;" },
  { rotulo: 'montagem, tirar foto', tela: 'montagem', preparo: "baralhoAberto = 'meu-teste'; MONTAGEM.comecar(); telaAtual === 'montagem' || ir('montagem', true);" },
  { rotulo: 'montagem, editor da foto', tela: 'montagem', preparo: "baralhoAberto = 'meu-teste'; MONTAGEM.editar('c1');" }
];

(async () => {
  const srv = await servir(WEB);
  const url = 'http://127.0.0.1:' + srv.address().port + '/index.html';
  const t0 = Date.now();
  const b = await chromium.launch();
  const ctx = await b.newContext({ viewport: { width: 412, height: 915 }, deviceScaleFactor: 1, locale: 'pt-BR' });
  const p = await ctx.newPage();
  const errosJs = [];
  p.on('pageerror', (e) => errosJs.push(String(e).split('\n')[0]));
  await p.goto(url);
  await p.waitForTimeout(1200);
  await p.addScriptTag({ content: auditar.toString() + '\n' + auditarDocumento.toString() + '\n' + semear.toString() });
  await p.evaluate(() => semear());

  const out = [];
  let totalFalhas = 0, totalAvisos = 0;
  const doc = await p.evaluate(() => auditarDocumento());
  if (doc.length) { out.push('DOCUMENTO'); doc.forEach((f) => out.push('  FALHA: ' + f)); totalFalhas += doc.length; }

  const cobertas = new Set(CENARIOS.map((c) => c.tela));
  const todas = await p.evaluate(() => [...document.querySelectorAll('section.tela')].map((t) => t.id.replace(/^tela-/, '')));
  const telas = todas.filter((n) => !cobertas.has(n));
  const naoAbriu = [];
  for (const nome of telas) {
    const abriu = await p.evaluate((n) => {
      try { ir(n, true); return document.getElementById('tela-' + n).hidden ? 'a tela continuou escondida depois de ir()' : ''; }
      catch (e) { return 'ir() lançou: ' + e.message; }
    }, nome);
    if (abriu) { naoAbriu.push(nome + ': ' + abriu); continue; }
    await p.waitForTimeout(120);
    const r = await p.evaluate((n) => auditar('tela-' + n), nome);
    totalFalhas += r.falhas.length; totalAvisos += r.avisos.length;
    if (r.falhas.length || r.avisos.length) {
      out.push('TELA ' + nome + ' (' + r.controles + ' controles)');
      r.falhas.forEach((f) => out.push('  FALHA: ' + f));
      r.avisos.forEach((f) => out.push('  aviso: ' + f));
    }
  }
  // telas com estado: cada cenário prepara os dados e abre a tela; a mesa é conferida em todas as abas
  let cenariosOk = 0;
  const registrar = (rotulo, r, cont) => {
    totalFalhas += r.falhas.length; totalAvisos += r.avisos.length;
    if (process.env.A11Y_VERBOSO) out.push('conferida: ' + rotulo + ', ' + cont + ' controles');
    if (r.falhas.length || r.avisos.length) {
      out.push('TELA ' + rotulo + ' (' + cont + ' controles)');
      r.falhas.forEach((f) => out.push('  FALHA: ' + f));
      r.avisos.forEach((f) => out.push('  aviso: ' + f));
    }
  };
  for (const c of CENARIOS) {
    const abriu = await p.evaluate(({ preparo, tela }) => {
      try {
        (0, eval)(preparo);
        ir(tela, true);
        return document.getElementById('tela-' + tela).hidden ? 'a tela continuou escondida (o app voltou para outra tela)' : '';
      } catch (e) { return 'falhou: ' + e.message; }
    }, c);
    if (abriu) { naoAbriu.push(c.rotulo + ': ' + abriu); continue; }
    cenariosOk++;
    await p.waitForTimeout(150);
    if (c.abas) {
      const abas = await p.evaluate(() => ABAS_MESA.slice());
      for (const a of abas) {
        await p.evaluate((n) => mostrarAba(n), a);
        const r = await p.evaluate((n) => auditar('tela-' + n), c.tela);
        registrar(c.rotulo + ', aba ' + a, r, r.controles);
      }
    } else {
      const r = await p.evaluate((n) => auditar('tela-' + n), c.tela);
      registrar(c.rotulo, r, r.controles);
    }
  }
  await b.close(); srv.close();

  const cab = [
    'Teste de acessibilidade do Ânima (piloto), ' + new Date().toISOString().slice(0, 16).replace('T', ' ') + ' UTC',
    'Telas abertas: ' + (todas.length - naoAbriu.filter((m) => !CENARIOS.some((c) => m.startsWith(c.rotulo + ':'))).length) + ' de ' + todas.length + ', mais ' + cenariosOk + ' de ' + CENARIOS.length + ' cenários com estado. Falhas: ' + totalFalhas + '. Avisos: ' + totalAvisos + '. Tempo: ' + ((Date.now() - t0) / 1000).toFixed(1) + ' s.',
    'Falha = o TalkBack lê errado ou não lê. Aviso = vale olhar, mas pode ser intencional.',
    ''
  ];
  if (naoAbriu.length) { out.push('TELAS OU CENÁRIOS QUE NÃO ABRIRAM (ficaram sem teste):'); naoAbriu.forEach((m) => out.push('  ' + m)); }
  if (errosJs.length) { out.push('ERROS DE JAVASCRIPT DURANTE O TESTE:'); [...new Set(errosJs)].slice(0, 10).forEach((m) => out.push('  ' + m)); }
  const rel = cab.concat(out).join('\n') + '\n';
  fs.writeFileSync(SAIDA, rel);
  console.log(rel);
  process.exit(totalFalhas ? 1 : 0);
})().catch((e) => { console.log('O teste quebrou: ' + e.message); process.exit(2); });
