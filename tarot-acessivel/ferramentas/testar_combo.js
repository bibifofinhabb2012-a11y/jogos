// Teste do Combo completo e da divulgação (Experimentos, chave "combo"): node tarot-acessivel/ferramentas/testar_combo.js [captura1.jpg captura2.jpg]
// Chromium sem janela. Cobre: chave desligada esconde o botão; combo com 2 perguntas (consulta, itens, leituras de cartas ligadas à consulta,
// sem item vazio nem repetido); ficha sem nascimento (pulos com motivo); modo completo com 5 perguntas; cancelar e continuar; divulgação
// (campos em branco sem "undefined" nem colchetes, preço entra quando preenchido, tons, lista só de quem aceitou).
// NÃO cobre: TalkBack, horário de verão antigo (depende do banco de fusos do aparelho), envio real pelo WhatsApp.
const path = require('path');
const assert = require('assert');
const { chromium } = require('playwright');
const { servir } = require('../../_padroes/a11y/auditar.js');
const WEB = path.join(__dirname, '..', 'web');
let feitos = 0;
const ok = (nome, fn) => Promise.resolve().then(fn).then(() => { feitos++; }).catch((e) => { console.log('FALHOU: ' + nome + '\n  ' + (e && e.message)); process.exitCode = 1; });

(async () => {
  const srv = await servir(WEB);
  const url = 'http://127.0.0.1:' + srv.address().port + '/index.html';
  const b = await chromium.launch();
  const ctx = await b.newContext({ viewport: { width: 412, height: 915 }, deviceScaleFactor: 1, locale: 'pt-BR' });
  const p = await ctx.newPage();
  const erros = [];
  p.on('pageerror', (e) => erros.push(String(e).split('\n')[0]));
  await p.goto(url); await p.waitForTimeout(1200);
  const ligar = (o) => p.evaluate((o) => { CFG.lab = Object.assign(CFG.lab || {}, o); salvarCfg(); document.dispatchEvent(new Event('change')); }, o);
  const preencher = (d) => p.evaluate((d) => {
    Object.entries(d).forEach(([k, v]) => { const el = $('combo-' + k); el.value = v; el.dispatchEvent(new Event('change', { bubbles: true })); });
  }, d);
  const esperarFim = () => p.waitForSelector('#combo-fim:not([hidden])', { timeout: 60000 });
  const abrir = async () => { await p.evaluate(() => ir('combo')); await p.waitForTimeout(300); };
  const ultimaConsulta = () => p.evaluate(() => { const q = consultas[0]; return { q, leituras: historico.filter((h) => h.consultaId === q.id).length, nitens: q.itens.length }; });

  await ok('desligada: botão Combo completo escondido na tela inicial', async () => {
    await p.evaluate(() => ir('inicio')); await p.waitForTimeout(1400);
    assert(!(await p.isVisible('#b-combo')));
  });
  await ligar({ combo: true }); await p.waitForTimeout(1500);
  await ok('ligada: botão aparece e abre a tela', async () => {
    assert(await p.isVisible('#b-combo'));
    await p.click('#b-combo'); await p.waitForTimeout(300);
    assert(await p.isVisible('#tela-combo'));
    assert(/passos/.test(await p.textContent('#combo-conta')));
  });

  await ok('combo com 2 perguntas: cria consulta, itens e leituras ligadas', async () => {
    await abrir();
    await preencher({ nome: 'Ana Teste', nasc: '25/03/1990', hora: '14:30', lugar: 'Campinas SP', p1: 'Como vai meu trabalho?', p2: 'E o amor?' });
    await p.click('#combo-iniciar'); await esperarFim();
    const r = await ultimaConsulta();
    assert(r.q.combo && r.q.itens.length >= 14, 'itens ' + r.q.itens.length);
    assert.strictEqual(r.leituras, 2, 'leituras de cartas ' + r.leituras);
    const tipos = new Set(r.q.itens.map((i) => i.tipo));
    ['iching', 'mapa', 'calculos', 'cabala', 'mais'].forEach((t) => assert(tipos.has(t), 'faltou tipo ' + t));
    assert(r.q.itens.every((i) => i.texto && i.texto.length > 10 && i.titulo), 'item vazio');
    assert.strictEqual(new Set(r.q.itens.map((i) => i.id)).size, r.q.itens.length, 'id repetido');
    assert(r.q.oraculos.includes('cartas') && r.q.oraculos.includes('mapa'), r.q.oraculos.join());
    const c = await p.evaluate(() => csConsulente(consultas[0].consulenteId));
    assert.strictEqual(c.nasc, '1990-03-25'); assert.strictEqual(c.hora, '14:30'); assert.strictEqual(c.lugar, 'Campinas SP');
    assert(await p.isVisible('#combo-abrir') && await p.isVisible('#combo-divulgar'));
    assert.strictEqual(await p.evaluate(() => localStorage.getItem('tarot.combo.andamento')), 'null');
  });
  await ok('item de pergunta guarda a pergunta', async () => {
    const n = await p.evaluate(() => consultas[0].itens.filter((i) => i.pergunta === 'Como vai meu trabalho?').length);
    assert(n >= 2, 'itens com a pergunta 1: ' + n);
  });

  await ok('sem nascimento nem cidade: pula com motivo e termina', async () => {
    await abrir();
    await preencher({ consulente: '', nome: 'Beto Sem Data' });
    await p.click('#combo-iniciar'); await esperarFim();
    const motivos = await p.$$eval('#combo-pulos li', (l) => l.map((x) => x.textContent));
    assert(motivos.some((m) => /Mapa astral: faltou a data/.test(m)), motivos.join(' | '));
    assert(motivos.some((m) => /Biorritmo/.test(m)));
    const r = await ultimaConsulta();
    assert(r.q.itens.length >= 3 && r.leituras === 1, 'itens ' + r.q.itens.length + ' leituras ' + r.leituras);
    assert(!(await p.isHidden('#combo-pulos-titulo')));
  });

  await ok('modo completo com 5 perguntas', async () => {
    await abrir();
    await preencher({ nome: 'Ana Teste', nasc: '25/03/1990', hora: '', lugar: 'Campinas SP', modo: 'completo', p1: 'a', p2: 'b', p3: 'c', p4: 'd', p5: 'e' });
    await p.click('#combo-iniciar'); await esperarFim();
    const r = await ultimaConsulta();
    assert.strictEqual(r.leituras, 5);
    assert(r.q.itens.length >= 50, 'itens ' + r.q.itens.length);
    const t = new Set(r.q.itens.map((i) => i.tipo)); assert(t.has('oraculos'));
  });

  await ok('cancelar guarda o andamento e continuar termina sem repetir', async () => {
    await abrir();
    await preencher({ nome: 'Caio Pausa', nasc: '01/01/2000', modo: 'equilibrado', p1: 'x' });
    await p.click('#combo-iniciar');
    await p.waitForSelector('#combo-andamento:not([hidden])'); await p.waitForTimeout(150);
    await p.click('#combo-cancelar');
    await p.waitForSelector('#combo-form:not([hidden])', { timeout: 30000 });
    const parado = await p.evaluate(() => JSON.parse(localStorage.getItem('tarot.combo.andamento')));
    assert(parado && parado.feitos.length > 0 && parado.feitos.length < 20, 'feitos ' + (parado && parado.feitos.length));
    assert(await p.isVisible('#combo-continuar'));
    await p.click('#combo-continuar'); await esperarFim();
    const r = await ultimaConsulta();
    assert.strictEqual(r.leituras, 1, 'cartas repetidas: ' + r.leituras);
    assert.strictEqual(new Set(r.q.itens.map((i) => i.titulo + '|' + i.pergunta)).size >= r.q.itens.length - 1, true);
  });

  // ----------------------------------------------------- divulgação
  const textos = () => p.evaluate(() => ['zap', 'status', 'insta', 'roteiro'].map((k) => $('cd-t-' + k).value).join('\n=====\n'));
  await p.evaluate(() => { CFG.combo = {}; salvarCfg(); ir('combo-divulga'); }); await p.waitForTimeout(400);
  await ok('divulgação em branco: sem undefined, sem colchetes, sem linha de preço', async () => {
    const t = await textos();
    assert(!/undefined|\[|\]|null|NaN/.test(t), 'lixo no texto');
    assert(!/Valor:/.test(t));
    assert(/5 perguntas/.test(t) && /oráculos do Ânima/.test(t));
    assert(/Ainda em branco: nome do combo, preço, prazo/.test(await p.textContent('#cd-faltam')));
    assert(/sem garantia de resultado/.test(t));
  });
  await ok('preencher nome e preço: entram nos textos e no cartão', async () => {
    await p.fill('#cd-nomeCombo', 'Combo Luz'); await p.fill('#cd-preco', 'R$ 99'); await p.fill('#cd-prazo', '3 dias');
    await p.dispatchEvent('#cd-prazo', 'change'); await p.waitForTimeout(200);
    const t = await textos();
    assert(/o Combo Luz/.test(t) && /Valor: R\$ 99\./.test(t) && /Entrega: 3 dias\./.test(t));
    assert(/Combo Luz/.test(await p.getAttribute('#cd-cartao', 'alt')));
    assert((await p.getAttribute('#cd-cartao', 'src')).startsWith('data:image/jpeg'));
  });
  await ok('tom direto e misterioso mudam o texto; emoji liga e desliga', async () => {
    const a = await textos();
    await p.selectOption('#cd-tom', 'direto'); await p.waitForTimeout(200);
    const d = await textos(); assert(d !== a && /Olá\./.test(d));
    await p.selectOption('#cd-tom', 'misterioso'); await p.waitForTimeout(200);
    assert(/inquietas/.test(await textos()));
    assert(!/✨/.test(await textos()));
    await p.check('#cd-emojis'); await p.waitForTimeout(200);
    assert(/✨/.test(await textos()));
    await p.uncheck('#cd-emojis');
  });
  await ok('lista de reengajamento só tem quem aceitou, e mandar marca a data', async () => {
    await p.evaluate(() => { consultas.length && 0; const c = csPorNome('Ana Teste', false); c.aceita = true; csSalvarC(); ir('inicio'); ir('combo-divulga'); });
    await p.waitForTimeout(400);
    const bt = await p.$$eval('#cd-lista button', (l) => l.map((x) => x.textContent));
    assert.strictEqual(bt.length, 1, bt.join('|')); assert(/Mandar para Ana Teste/.test(bt[0]));
    await p.click('#cd-lista button'); await p.waitForTimeout(300);
    assert(await p.evaluate(() => !!csPorNome('Ana Teste', false).divulgadoEm));
    const enviado = await p.evaluate(() => (window.__teste.textos || window.__teste.enviados || []).join('\n'));
    if (enviado) assert(/Ana/.test(enviado) && !/Ana Teste/.test(enviado.split('\n')[0] + ''), 'primeiro nome');
  });
  await ok('ficha do consulente tem a caixa Aceita receber divulgação', async () => {
    await p.evaluate(() => { const c = csPorNome('Beto Sem Data', false); csAbrirConsulente(c.id); });
    await p.waitForTimeout(400);
    assert(await p.isVisible('#cn-aceita'));
    assert.strictEqual(await p.evaluate(() => $('cn-aceita-rotulo').textContent.trim()), 'Aceita receber mensagens de divulgação');
  });

  if (process.argv[2]) {
    await p.evaluate(() => { CFG.combo = { nomeCombo: 'Combo Luz', preco: 'R$ 99', prazo: '3 dias', contato: '@anima' }; salvarCfg(); ir('combo-divulga'); }); await p.waitForTimeout(400);
    await p.screenshot({ path: process.argv[3] || process.argv[2].replace(/\.jpg$/, '-div.jpg'), type: 'jpeg', quality: 70, fullPage: false });
    await p.evaluate(() => ir('combo')); await p.waitForTimeout(400);
    await p.screenshot({ path: process.argv[2], type: 'jpeg', quality: 70 });
  }

  await ok('sem erro de JavaScript', async () => assert.deepStrictEqual(erros, []));
  await b.close(); srv.close();
  console.log(process.exitCode ? 'Combo: FALHOU (' + feitos + ' ok)' : 'Combo: ' + feitos + ' verificações passaram');
})();
