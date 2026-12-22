// Teste do Combo completo e da divulgação (Experimentos, chave "combo"): node tarot-acessivel/ferramentas/testar_combo.js [captura1.jpg captura2.jpg]
// Chromium sem janela. Cobre: chave desligada esconde o botão; modelos de combo (criar, editar, apagar); combo automático com 2 perguntas (consulta, itens, leituras de cartas ligadas à consulta,
// sem item vazio nem repetido); ficha sem nascimento (pulos com motivo); modo completo com 5 perguntas; cancelar e continuar; divulgação
// (campos em branco sem "undefined" nem colchetes, preço entra quando preenchido, tons, lista só de quem aceitou).
// NÃO cobre: TalkBack, horário de verão antigo (depende do banco de fusos do aparelho), envio real pelo WhatsApp.
const path = require('path');
const assert = require('assert');
const { chromium } = require('playwright');
const { servir } = require('../../_padroes/a11y/auditar.js');
const WEB = path.join(__dirname, '..', 'web');
let feitos = 0;
const TEMPO = !!process.env.TEMPO; // TEMPO=1 mostra quanto cada caso levou
const ok = (nome, fn) => { const t0 = Date.now(); return Promise.resolve().then(fn).then(() => { feitos++; if (TEMPO) console.log(((Date.now() - t0) / 1000).toFixed(1) + ' s  ' + nome); }).catch((e) => { console.log('FALHOU: ' + nome + '\n  ' + (e && e.message)); process.exitCode = 1; }); };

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
  const abrir = async () => { await p.evaluate(() => ir('combo')); await p.waitForTimeout(300); if (await p.isVisible('#combo-outro')) { await p.click('#combo-outro'); await p.waitForTimeout(200); } };
  const ultimaConsulta = () => p.evaluate(() => { const q = consultas[0]; return { q, leituras: historico.filter((h) => h.consultaId === q.id).length, nitens: q.itens.length }; });

  const fim = () => p.isVisible('#combo-fim');
  // anda por todas as minitelas: Jogar e Guardar em cada uma (ou pula, se não deu para jogar)
  const andarMinis = async () => {
    for (let i = 0; i < 200 && !(await fim()); i++) {
      if (await p.isVisible('#mini-jogar')) {
        await p.click('#mini-jogar'); await p.waitForTimeout(30);
        if (await p.isVisible('#mini-guardar')) await p.click('#mini-guardar'); else await p.click('#mini-pular');
      } else await p.waitForTimeout(60);
    }
  };

  await ok('desligada: botão Combo completo escondido na tela inicial', async () => {
    await p.evaluate(() => ir('inicio')); await p.waitForTimeout(1400);
    assert(!(await p.isVisible('#b-combo')));
  });
  await ligar({ combo: true }); await p.waitForTimeout(1500);
  await ok('ligada: botão aparece e abre a tela com os 3 combos prontos', async () => {
    assert(await p.isVisible('#b-combo'));
    await p.click('#b-combo'); await p.waitForTimeout(300);
    assert(await p.isVisible('#tela-combo'));
    const ops = await p.$$eval('#combo-modelo option', (l) => l.map((x) => x.value));
    assert.deepStrictEqual(ops, ['padrao', 'todos', 'automatico']);
    assert(/passos/.test(await p.textContent('#combo-conta')));
  });

  await ok('combo automático com 2 perguntas: cria consulta, itens e leituras ligadas', async () => {
    await abrir();
    await preencher({ modelo: 'automatico', nome: 'Ana Teste', nasc: '25/03/1990', hora: '14:30', lugar: 'Campinas SP', p1: 'Como vai meu trabalho?', p2: 'E o amor?' });
    await p.click('#combo-iniciar'); await esperarFim();
    const r = await ultimaConsulta();
    assert(r.q.combo && r.q.itens.length >= 25, 'itens ' + r.q.itens.length);
    assert.strictEqual(r.leituras, 2, 'leituras de cartas ' + r.leituras);
    const tipos = new Set(r.q.itens.map((i) => i.tipo));
    ['iching', 'mapa', 'calculos', 'cabala', 'mais', 'oraculos'].forEach((t) => assert(tipos.has(t), 'faltou tipo ' + t));
    assert(r.q.itens.every((i) => i.texto && i.texto.length > 10 && i.titulo), 'item vazio');
    assert.strictEqual(new Set(r.q.itens.map((i) => i.id)).size, r.q.itens.length, 'id repetido');
    assert(r.q.oraculos.includes('cartas') && r.q.oraculos.includes('mapa'), r.q.oraculos.join());
    const c = await p.evaluate(() => csConsulente(consultas[0].consulenteId));
    assert.strictEqual(c.nasc, '1990-03-25'); assert.strictEqual(c.hora, '14:30'); assert.strictEqual(c.lugar, 'Campinas SP');
    assert(await p.isVisible('#combo-abrir-lista button') && await p.isVisible('#combo-divulgar'));
    assert.strictEqual(await p.evaluate(() => localStorage.getItem('tarot.combo.andamento')), 'null');
    const n = await p.evaluate(() => consultas[0].itens.filter((i) => i.pergunta === 'Como vai meu trabalho?').length);
    assert(n >= 5, 'itens com a pergunta 1: ' + n);
  });

  await ok('sem nascimento nem cidade: pula com motivo e termina', async () => {
    await abrir();
    await preencher({ consulente: '', modelo: 'automatico', nome: 'Beto Sem Data' });
    await p.click('#combo-iniciar'); await esperarFim();
    const motivos = await p.$$eval('#combo-pulos li', (l) => l.map((x) => x.textContent));
    assert(motivos.some((m) => /Mapa astral: faltou a data/.test(m)), motivos.join(' | '));
    assert(motivos.some((m) => /Biorritmo/.test(m)));
    const r = await ultimaConsulta();
    assert(r.q.itens.length >= 5 && r.leituras === 1, 'itens ' + r.q.itens.length + ' leituras ' + r.leituras);
  });

  await ok('criar combo: some na lista, salva os modos e o combo roda só o que foi pedido', async () => {
    await abrir();
    await p.click('#combo-criar'); await p.waitForTimeout(300);
    assert(await p.isVisible('#tela-combo-modelo'));
    assert.strictEqual(await p.inputValue('#cm-nome'), '');
    await p.fill('#cm-nome', 'So cartas e I Ching');
    await p.evaluate(() => { document.querySelectorAll('#tela-combo-modelo select[id^="cm-sel-"]').forEach((s) => { s.value = 'pula'; }); $('cm-sel-cartas').value = 'auto'; $('cm-sel-iching').value = 'auto'; $('cm-sel-numerologia').value = 'auto'; });
    assert(!(await p.$('#cm-sel-mapa >> option[value="guiado"]')), 'mapa não pode ser guiado');
    await p.click('#cm-salvar'); await p.waitForTimeout(300);
    assert(await p.isVisible('#tela-combo'));
    const nomes = await p.$$eval('#combo-modelo option', (l) => l.map((x) => x.textContent));
    assert(nomes.includes('So cartas e I Ching'), nomes.join());
    assert.strictEqual(await p.inputValue('#combo-modelo'), await p.evaluate(() => CFG.combo.modeloId));
    await preencher({ consulente: '', nome: 'Dani Pouca', nasc: '10/10/1985', p1: 'x', p2: 'y' });
    await p.click('#combo-iniciar'); await esperarFim();
    const r = await ultimaConsulta();
    assert.strictEqual(r.leituras, 2); assert.strictEqual(r.q.itens.length, 3, 'itens ' + r.q.itens.map((i) => i.tipo).join());
  });
  await ok('editar combo próprio e apagar', async () => {
    await abrir();
    await p.click('#combo-editar'); await p.waitForTimeout(300);
    assert.strictEqual(await p.inputValue('#cm-nome'), 'So cartas e I Ching');
    await p.fill('#cm-nome', 'Renomeado'); await p.click('#cm-salvar'); await p.waitForTimeout(300);
    assert((await p.$$eval('#combo-modelo option', (l) => l.map((x) => x.textContent))).includes('Renomeado'));
    await p.click('#combo-editar'); await p.waitForTimeout(300);
    await p.click('#cm-apagar'); await p.waitForTimeout(200); await p.click('#dlg-sim'); await p.waitForTimeout(300);
    assert(!(await p.$$eval('#combo-modelo option', (l) => l.map((x) => x.textContent))).includes('Renomeado'));
  });
  await ok('editar um combo pronto abre como cópia com outro nome', async () => {
    await abrir(); await p.selectOption('#combo-modelo', 'todos'); await p.click('#combo-editar'); await p.waitForTimeout(300);
    assert(/^Cópia de/.test(await p.inputValue('#cm-nome')));
    assert.strictEqual(await p.inputValue('#cm-sel-cartas'), 'guiado');
    await p.evaluate(() => voltar()); await p.waitForTimeout(200);
  });

  await ok('jogar eu mesmo, telas reais: abre cada tela com a pergunta, barra do combo, terminei e pular', async () => {
    await abrir();
    await preencher({ consulente: '', modelo: 'padrao', nome: 'Edu Real', nasc: '02/02/1992', lugar: 'Campinas SP', p1: 'Minha pergunta real' });
    await p.click('#combo-iniciar');
    await p.waitForSelector('#combo-barra:not([hidden])', { timeout: 30000 });
    const ordem = [];
    for (let i = 0; i < 12; i++) {
      await p.waitForSelector('#combo-barra:not([hidden])', { timeout: 8000 }).catch(() => {});
      if (await fim()) break;
      const st = await p.evaluate(() => ({ tela: telaAtual, titulo: $('combo-barra-titulo').textContent, txt: $('combo-barra-txt').textContent, noSec: $('combo-barra').closest('.tela') && $('combo-barra').closest('.tela').id }));
      ordem.push(st.tela);
      assert(/^Combo de Edu Real: passo \d+ de \d+/.test(st.titulo), st.titulo);
      assert.strictEqual(st.noSec, 'tela-' + st.tela, 'a barra tem que estar na tela do oráculo');
      if (st.tela === 'escolha') { assert.strictEqual(await p.inputValue('#e-pergunta'), 'Minha pergunta real'); }
      if (st.tela === 'iching') { assert.strictEqual(await p.inputValue('#ic-pergunta'), 'Minha pergunta real'); }
      if (i === 1) { // simula o resultado que a tela real guarda sozinha
        await p.evaluate(() => { consultas[0].itens.push({ id: csId('i'), tipo: 'iching', titulo: 'Hexagrama 1, X', pergunta: '', texto: 'texto de teste da jogada', data: Date.now(), nota: '', recado: '' }); });
        await p.click('#combo-barra-prox');
      } else if (i === 2) {
        await p.click('#combo-barra-prox'); await p.waitForTimeout(200); await p.click('#dlg-sim'); // nada guardado: confirma e segue
      } else if (i === 5) { await p.click('#combo-barra-pausa'); break; } else await p.click('#combo-barra-pular');
      await p.waitForTimeout(250);
    }
    assert(ordem.includes('mais') && ordem.includes('escolha') && ordem.includes('iching'), ordem.join());
    await p.waitForTimeout(400);
    assert(await p.isVisible('#tela-combo') && await p.isVisible('#combo-continuar'), 'pausa tem que voltar ao combo com Continuar');
    const parado = await p.evaluate(() => JSON.parse(localStorage.getItem('tarot.combo.andamento')));
    assert(parado && parado.fila[0].feitos.length >= 3);
    await p.click('#combo-continuar');
    for (let i = 0; i < 30 && !(await fim()); i++) { await p.waitForTimeout(150); if (await p.isVisible('#combo-barra')) await p.click('#combo-barra-pular'); }
    assert(await fim());
    const motivos = await p.$$eval('#combo-pulos li', (l) => l.map((x) => x.textContent));
    assert(motivos.some((m) => /você pulou/.test(m)) && motivos.some((m) => /nada foi jogado/.test(m)), motivos.join(' | '));
  });

  await ok('voltar da tela do oráculo pausa o combo', async () => {
    await abrir();
    await preencher({ consulente: '', modelo: 'padrao', nome: 'Edu Voltar', p1: 'z' });
    await p.click('#combo-iniciar'); await p.waitForSelector('#combo-barra:not([hidden])', { timeout: 30000 });
    await p.evaluate(() => voltar()); await p.waitForTimeout(500);
    assert(await p.isVisible('#tela-combo') && await p.isVisible('#combo-continuar'));
    await p.click('#combo-descartar'); await p.waitForTimeout(200); await p.click('#dlg-sim'); await p.waitForTimeout(300);
    assert(!(await p.isVisible('#combo-continuar')));
  });

  await ligar({ comboMini: true });
  await ok('minitelas: Jogar mostra o resultado, Guardar segue, e termina com tudo guardado', async () => {
    await abrir();
    await preencher({ consulente: '', modelo: 'padrao', nome: 'Fabi Mini', nasc: '03/03/1993', lugar: 'Campinas SP', p1: 'Pergunta mini', p2: 'Outra mini' });
    await p.click('#combo-iniciar');
    await p.waitForSelector('#combo-mini:not([hidden])', { timeout: 30000 });
    assert(/Pergunta mini/.test(await p.textContent('#mini-sub')) || /Chakras|Animais|afirmação/i.test(await p.textContent('#mini-titulo')));
    assert(!(await p.isVisible('#mini-guardar')), 'guardar só depois de jogar');
    await p.click('#mini-jogar'); await p.waitForTimeout(100);
    assert(await p.isVisible('#mini-guardar') && (await p.textContent('#mini-texto')).length > 10);
    assert.strictEqual(await p.textContent('#mini-jogar'), 'Jogar de novo');
    const antes = await p.evaluate(() => consultas[0].itens.length + historico.filter((h) => h.consultaId === consultas[0].id).length);
    await p.click('#mini-guardar'); await p.waitForTimeout(100);
    const depois = await p.evaluate(() => consultas[0].itens.length + historico.filter((h) => h.consultaId === consultas[0].id).length);
    assert.strictEqual(depois, antes + 1, 'guardar tem que guardar exatamente um');
    await p.click('#mini-pausa'); await p.waitForTimeout(300);
    assert(await p.isVisible('#combo-continuar'), 'pausar volta com Continuar');
    await p.click('#combo-continuar');
    await p.waitForSelector('#combo-mini:not([hidden])'); await andarMinis();
    assert(await fim());
    const r = await ultimaConsulta();
    assert.strictEqual(r.leituras, 2, 'cartas ' + r.leituras);
    const tipos = new Set(r.q.itens.map((i) => i.tipo)); ['iching', 'mais', 'mapa'].forEach((t) => assert(tipos.has(t), 'faltou ' + t));
    assert.strictEqual(new Set(r.q.itens.map((i) => i.titulo + '|' + i.pergunta + '|' + i.texto)).size, r.q.itens.length, 'repetido');
  });
  await ligar({ comboMini: false });

  await ok('lote: várias pessoas só com perguntas, tudo automático', async () => {
    await abrir();
    await p.evaluate(() => { csPorNome('Gabi Lote', true).nasc = '1991-05-05'; csSalvarC(); });
    await abrir();
    await p.selectOption('#combo-modelo', 'automatico');
    await p.click('#combo-lote-mais'); await p.click('#combo-lote-mais'); await p.click('#combo-lote-mais');
    const gabi = await p.evaluate(() => csPorNome('Gabi Lote', false).id);
    await p.selectOption('#lote-c-1', gabi);
    await p.fill('#lote-p-1', 'primeira\nsegunda');
    await p.fill('#lote-n-2', 'Hugo Novo'); await p.fill('#lote-p-2', 'só uma');
    await p.fill('#lote-n-3', 'Ivo Sem Pergunta');
    const antes = await p.evaluate(() => consultas.length);
    await p.click('#combo-lote-rodar'); await esperarFim();
    const r = await p.evaluate((antes) => ({ novas: consultas.length - antes, ultimas: consultas.slice(0, 3).map((q) => ({ n: csNomeDe(q), leituras: historico.filter((h) => h.consultaId === q.id).length })) }), antes);
    assert.strictEqual(r.novas, 3);
    const mapa = Object.fromEntries(r.ultimas.map((x) => [x.n, x.leituras]));
    assert.strictEqual(mapa['Gabi Lote'], 2); assert.strictEqual(mapa['Hugo Novo'], 1); assert.strictEqual(mapa['Ivo Sem Pergunta'], 1);
    assert.strictEqual((await p.$$('#combo-abrir-lista button')).length, 3);
    assert(/Lote de 3 pessoas/.test(await p.textContent('#combo-fim-txt')));
    assert.strictEqual(await p.evaluate(() => localStorage.getItem('tarot.combo.lote')), '[]');
  });
  await ok('lote: pessoa sem consulente nem nome é recusada, e mais de 5 perguntas também', async () => {
    await p.click('#combo-outro'); await p.waitForTimeout(200);
    await p.click('#combo-lote-mais'); await p.click('#combo-lote-rodar'); await p.waitForTimeout(200);
    assert(/sem consulente e sem nome/.test(await p.evaluate(() => [...document.querySelectorAll('#fala, #alerta')].map((e) => e.textContent).join(' '))));
    await p.fill('#lote-n-1', 'Jo'); await p.fill('#lote-p-1', '1\n2\n3\n4\n5\n6'); await p.click('#combo-lote-rodar'); await p.waitForTimeout(200);
    assert(/6 perguntas/.test(await p.evaluate(() => [...document.querySelectorAll('#fala, #alerta')].map((e) => e.textContent).join(' '))));
    assert(!(await p.isVisible('#combo-fim')));
    await p.evaluate(() => { guardar('tarot.combo.lote', []); });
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
