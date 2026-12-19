// Teste do bloqueio do diário e da cópia só do diário (versão 1.50): node tarot-acessivel/ferramentas/testar_diario.js
// Parte 1 (Node): montar, conferir e juntar sem duplicar (web/diario-juntar.js).
// Parte 2 (Chromium sem janela): a tela e o portão do bloqueio, com a ponte de mentira do navegador.
// NÃO cobre o que depende do aparelho: Cofre.java (PBKDF2 e contagem de erros reais), BiometricPrompt, arquivo real em Download,
// voltar do segundo plano e fala do TalkBack. Isso volta pelo diagnóstico (diag).
const path = require('path');
const assert = require('assert');
const { chromium } = require('playwright');
const { servir } = require('../../_padroes/a11y/auditar.js');
const WEB = path.join(__dirname, '..', 'web');

let feitos = 0;
const ok = (nome, fn) => Promise.resolve().then(fn).then(() => { feitos++; }).catch((e) => { console.log('FALHOU: ' + nome + '\n  ' + (e && e.message)); process.exitCode = 1; });

// ---------------------------------------------------------------- Parte 1
const { diarioMontar, diarioConferir, diarioJuntar, diarioFraseContagem } = require(path.join(WEB, 'diario-juntar.js'));
const h = (id) => ({ id, tiragem: { nome: 'Três cartas' }, cartas: [], data: 1 });
const c = (id, nome) => ({ id, nome });
const q = (id, itens) => ({ id, consulenteId: 'c1', itens: itens || [] });

async function parte1() {
  await ok('montar e conferir de ida e volta', () => {
    const d = diarioMontar({ id: 'p1', nome: 'Eu' }, [h('a')], [c('c1', 'Ana')], [q('q1')], '1.50', 5);
    const r = diarioConferir(JSON.stringify(d));
    assert(r.ok, r.erro);
    assert.deepStrictEqual(r.contagem, { historico: 1, consulentes: 1, consultas: 1 });
  });
  await ok('recusa arquivo sem a marca, estragado e de versão mais nova', () => {
    assert(!diarioConferir('{').ok);
    assert(!diarioConferir('{"formato":"outra"}').ok);
    assert(!diarioConferir('{"formato":"anima-diario","versao":2}').ok);
    assert(!diarioConferir('{"formato":"anima-diario","versao":1,"historico":{}}').ok);
    assert(!diarioConferir('{"formato":"anima-diario","versao":1,"historico":[{"nome":"sem id"}]}').ok);
    assert(!diarioConferir('null').ok);
  });
  await ok('arquivo sem uma das listas conta como vazia', () => {
    const r = diarioConferir('{"formato":"anima-diario","versao":1,"historico":[{"id":"a"}]}');
    assert(r.ok && r.contagem.consultas === 0 && r.contagem.consulentes === 0);
  });
  await ok('juntar não apaga e não duplica', () => {
    const atual = { historico: [h('a'), h('b')], consulentes: [c('c1', 'Ana')], consultas: [q('q1')] };
    const novo = { historico: [h('b'), h('z')], consulentes: [c('c1', 'Ana outra'), c('c2', 'Bia')], consultas: [q('q1'), q('q2')] };
    const j = diarioJuntar(atual, novo);
    assert.deepStrictEqual(j.resultado.historico.map((x) => x.id), ['a', 'b', 'z']);
    assert.deepStrictEqual(j.resultado.consulentes.map((x) => x.id), ['c1', 'c2']);
    assert.strictEqual(j.resultado.consulentes[0].nome, 'Ana', 'o que já existia fica como está');
    assert.deepStrictEqual(j.entraram, { historico: 1, consulentes: 1, consultas: 1 });
    assert.deepStrictEqual(j.jaTinha, { historico: 1, consulentes: 1, consultas: 1 });
  });
  await ok('juntar duas vezes seguidas não muda mais nada', () => {
    const atual = { historico: [h('a')], consulentes: [], consultas: [q('q-eu', [{ id: 'i1' }])] };
    const novo = { historico: [h('b')], consulentes: [c('c2', 'Bia')], consultas: [q('q-eu', [{ id: 'i1' }, { id: 'i2' }])] };
    const um = diarioJuntar(atual, novo);
    const dois = diarioJuntar(um.resultado, novo);
    assert.strictEqual(dois.entraram.historico + dois.entraram.consulentes + dois.entraram.consultas + dois.itensNovos, 0);
    assert.deepStrictEqual(dois.resultado, um.resultado);
  });
  await ok('consulta com o mesmo id (Para mim) ganha só os resultados novos e não mexe no original', () => {
    const atual = { historico: [], consulentes: [], consultas: [q('q-eu', [{ id: 'i1' }])] };
    const novo = { historico: [], consulentes: [], consultas: [q('q-eu', [{ id: 'i1' }, { id: 'i2' }])] };
    const j = diarioJuntar(atual, novo);
    assert.deepStrictEqual(j.resultado.consultas[0].itens.map((x) => x.id), ['i1', 'i2']);
    assert.strictEqual(j.itensNovos, 1);
    assert.strictEqual(atual.consultas[0].itens.length, 1, 'a lista de antes não foi alterada');
  });
  await ok('frase das contagens fala no singular e no plural', () => {
    assert.strictEqual(diarioFraseContagem({ historico: 3, consulentes: 1, consultas: 2 }), '3 tiragens, 1 consulente e 2 consultas');
    assert.strictEqual(diarioFraseContagem({ historico: 1, consulentes: 0, consultas: 1 }), '1 tiragem, 0 consulentes e 1 consulta');
  });
}

// ---------------------------------------------------------------- Parte 2
async function parte2() {
  const srv = await servir(WEB);
  const url = 'http://127.0.0.1:' + srv.address().port + '/index.html';
  const b = await chromium.launch();
  const ctx = await b.newContext({ viewport: { width: 412, height: 915 }, deviceScaleFactor: 1, locale: 'pt-BR' });
  const p = await ctx.newPage();
  const errosJs = [];
  p.on('pageerror', (e) => errosJs.push(String(e).split('\n')[0]));
  await p.goto(url);
  await p.waitForTimeout(1200);

  // o que o leitor de tela ouve: #fala e #alerta (a fala entra 60 ms depois), mais as regiões dentro de popups
  const falaAtual = async () => { await p.waitForTimeout(130); return p.evaluate(() => [...document.querySelectorAll('#fala, #alerta, .fala-popup, .fala-popup-alerta')].map((e) => e.textContent).join(' ')); };
  const tela = () => p.evaluate(() => telaAtual);
  const semear = () => p.evaluate(() => {
    historico = [{ id: 'h1', tiragem: { nome: 'Três cartas' }, cartas: [], data: Date.now(), cliente: 'Ana' }];
    guardar('tarot.historico', historico);
    consulentes = [{ id: 'c1', nome: 'Ana', criado: 1 }]; csSalvarC();
    consultas = [{ id: 'q1', consulenteId: 'c1', data: Date.now(), oraculos: [], itens: [{ id: 'i1', tipo: 'iching', titulo: 'x', texto: 'y', data: 1 }] }]; csSalvarQ();
  });
  // abre o diálogo de senha com o texto e responde
  const responder = async (valor, botao) => {
    await p.waitForSelector('#dialogo[open]');
    if (valor != null) await p.fill('#dlg-campo', valor);
    await p.click(botao === 'nao' ? '#dlg-nao' : '#dlg-sim');
    await p.waitForTimeout(80);
  };
  const textoDlg = () => p.evaluate(() => document.getElementById('dlg-texto').textContent);
  const ligarBloqueio = async (senha) => {
    await p.evaluate(() => ir('aj-diario'));
    await p.click('#dbl-ligar');
    await responder(null);                 // aviso de que não há recuperação
    await responder(senha);                // senha
    await responder(senha);                // repetir
    await p.waitForTimeout(100);
  };

  await semear();

  await ok('a tela de bloqueio abre e mostra o estado desligado', async () => {
    await p.evaluate(() => ir('aj-diario'));
    assert.strictEqual(await tela(), 'aj-diario');
    assert(/Bloqueio desligado/.test(await p.textContent('#dbl-estado')));
    assert(await p.isVisible('#dbl-ligar') && !(await p.isVisible('#dbl-desligar')));
    assert(/1 tiragem, 1 consulente e 1 consulta/.test(await p.textContent('#dcp-estado')));
  });

  await ok('sem bloqueio, as telas do diário abrem direto', async () => {
    await p.evaluate(() => ir('historico'));
    assert.strictEqual(await tela(), 'historico');
  });

  await ok('ligar com senha curta, depois com senhas diferentes, depois certo', async () => {
    await p.evaluate(() => ir('aj-diario'));
    await p.click('#dbl-ligar');
    await responder(null);
    await responder('12');                                  // curta
    assert(/de 4 a 8 números/.test(await textoDlg()));
    await responder('1234');
    await responder('9999');                                // repetição diferente
    assert(/não são iguais/.test(await textoDlg()));
    await responder('4321'); await responder('4321');
    await p.waitForTimeout(100);
    assert(/Bloqueio ligado\. Abre com a senha/.test(await p.textContent('#dbl-estado')));
    assert(await p.isVisible('#dbl-desligar') && !(await p.isVisible('#dbl-ligar')));
  });

  await ok('o campo de senha é do tipo senha enquanto aberto e fica limpo depois', async () => {
    await p.evaluate(() => { dbl.abertoDe = ''; ir('inicio', true); });
    const aberta = p.evaluate(() => ir('historico'));
    await p.waitForSelector('#dialogo[open]');
    assert.strictEqual(await p.getAttribute('#dlg-campo', 'type'), 'password');
    await p.fill('#dlg-campo', '1');
    await p.click('#dlg-nao');
    await aberta; await p.waitForTimeout(80);
    assert.strictEqual(await p.getAttribute('#dlg-campo', 'type'), 'text');
    assert.strictEqual(await p.inputValue('#dlg-campo'), '', 'a senha digitada não fica no campo');
  });

  await ok('com o diário fechado, o histórico pede a senha e cancelar não abre', async () => {
    assert.strictEqual(await tela(), 'inicio');
    assert(/continua fechado/.test(await falaAtual()));
  });

  await ok('senha errada conta a tentativa; a certa abre a tela', async () => {
    await p.evaluate(() => ir('historico'));
    await responder('0000');
    assert(/tentativa 1 de 5/.test(await textoDlg()), await textoDlg());
    await responder('0001');
    assert(/tentativa 2 de 5/.test(await textoDlg()));
    await responder('4321');
    await p.waitForTimeout(150);
    assert.strictEqual(await tela(), 'historico');
  });

  await ok('depois de aberto, outras telas do diário abrem sem pedir de novo', async () => {
    await p.evaluate(() => ir('consulentes'));
    assert.strictEqual(await tela(), 'consulentes');
    assert(!(await p.isVisible('#dialogo[open]')));
  });

  await ok('Voltar para uma tela do diário fechada devolve a pilha', async () => {
    await p.evaluate(() => { dbl.abertoDe = ''; pilha.length = 0; pilha.push('inicio', 'historico'); ir('aj-diario', true); });
    const antes = await p.evaluate(() => pilha.length);
    await p.evaluate(() => voltar());
    await responder(null, 'nao');
    await p.waitForTimeout(100);
    assert.strictEqual(await tela(), 'aj-diario');
    assert.strictEqual(await p.evaluate(() => pilha.length), antes, 'a entrada que o Voltar tirou foi posta de volta');
  });

  await ok('5 erros seguidos travam e dizem quanto esperar; certa durante a espera continua travada', async () => {
    await p.evaluate(() => { dbl.abertoDe = ''; ir('inicio', true); });
    await p.evaluate(() => ir('historico'));
    for (let k = 0; k < 4; k++) await responder('1111');
    await responder('1111');
    await p.waitForTimeout(100);
    assert(/espere 30 segundos/.test(await falaAtual()), await falaAtual());
    await p.evaluate(() => ir('historico'));
    await p.waitForTimeout(150);
    assert(/Espere 30 segundos|Espere 29 segundos|espere 30 segundos/.test(await falaAtual()) || !(await p.isVisible('#dialogo[open]')), 'sem diálogo durante a espera');
    assert.strictEqual(await tela(), 'inicio');
    await p.evaluate(() => ir('aj-diario'));
    assert(/Travado por tentativas erradas/.test(await p.textContent('#dbl-estado')));
  });

  await ok('espera acabada: a senha certa volta a abrir', async () => {
    await p.evaluate(() => { const o = JSON.parse(localStorage.getItem('teste.cofre')); Object.values(o).forEach((x) => { x.ate = 0; }); localStorage.setItem('teste.cofre', JSON.stringify(o)); ir('inicio', true); });
    await p.evaluate(() => ir('historico'));
    await responder('4321');
    await p.waitForTimeout(150);
    assert.strictEqual(await tela(), 'historico');
  });

  await ok('digital: liga depois de conferir; com a digital certa abre sem senha; com a digital negada cai na senha', async () => {
    await p.evaluate(() => ir('aj-diario'));
    assert(await p.isVisible('#dbl-digital-caixa'));
    await p.check('#dbl-digital');
    await p.waitForTimeout(120);
    assert(/digital, rosto ou PIN/.test(await p.textContent('#dbl-estado')));
    await p.evaluate(() => { dbl.abertoDe = ''; ir('inicio', true); });
    await p.evaluate(() => ir('historico'));
    await p.waitForTimeout(150);
    assert.strictEqual(await tela(), 'historico', 'digital certa abriu');
    await p.evaluate(() => { __teste.digitalOk = false; dbl.abertoDe = ''; ir('inicio', true); });
    await p.evaluate(() => ir('historico'));
    await p.waitForTimeout(150);
    assert(/Use a senha/.test(await falaAtual()) || (await p.isVisible('#dialogo[open]')));
    await responder('4321'); await p.waitForTimeout(150);
    assert.strictEqual(await tela(), 'historico', 'a senha é a reserva');
    await p.evaluate(() => { __teste.digitalOk = true; });
  });

  await ok('digital que não passa na conferência não liga', async () => {
    await p.evaluate(() => { __teste.digitalOk = false; ir('aj-diario'); });
    await p.uncheck('#dbl-digital'); await p.waitForTimeout(80);
    await p.check('#dbl-digital'); await p.waitForTimeout(150);
    assert.strictEqual(await p.isChecked('#dbl-digital'), false);
    await p.evaluate(() => { __teste.digitalOk = true; });
  });

  await ok('sem digital no aparelho, a opção some', async () => {
    await p.evaluate(() => { __teste.biometria = false; ir('aj-diario'); });
    assert(!(await p.isVisible('#dbl-digital-caixa')));
    await p.evaluate(() => { __teste.biometria = true; });
  });

  await ok('fechar o diário depois de 2 minutos fora, a menos que o modo atendimento esteja ligado', async () => {
    await p.evaluate(() => { dbl.abertoDe = perfilId; ir('historico', true); });
    await p.evaluate(() => { dbl.saiuEm = Date.now() - 130000; Object.defineProperty(document, 'hidden', { configurable: true, get: () => false }); document.dispatchEvent(new Event('visibilitychange')); });
    await p.waitForTimeout(100);
    assert.strictEqual(await tela(), 'inicio', 'voltou ao início');
    assert.strictEqual(await p.evaluate(() => dbl.abertoDe), '');
    await p.evaluate(() => { CFG.diarioManter = true; dbl.abertoDe = perfilId; ir('historico', true); dbl.saiuEm = Date.now() - 130000; document.dispatchEvent(new Event('visibilitychange')); });
    await p.waitForTimeout(100);
    assert.strictEqual(await tela(), 'historico', 'modo atendimento mantém aberto');
    await p.evaluate(() => { CFG.diarioManter = false; });
  });

  await ok('menos de 2 minutos fora não fecha', async () => {
    await p.evaluate(() => { dbl.abertoDe = perfilId; ir('historico', true); dbl.saiuEm = Date.now() - 30000; document.dispatchEvent(new Event('visibilitychange')); });
    await p.waitForTimeout(100);
    assert.strictEqual(await tela(), 'historico');
  });

  await ok('copiar o diário fechado pede a senha; aberto, monta o arquivo certo', async () => {
    await p.evaluate(() => { dbl.abertoDe = ''; ir('aj-diario'); });
    await p.click('#dcp-guardar');
    await responder('4321');
    await p.waitForTimeout(200);
    const d = await p.evaluate(() => window.__teste.diario);
    assert(d && d.modo === 'guardar', 'mandou guardar');
    const o = JSON.parse(d.json);
    assert.strictEqual(o.formato, 'anima-diario');
    assert.deepStrictEqual([o.historico.length, o.consulentes.length, o.consultas.length], [1, 1, 1]);
    assert(!/senha|hash/i.test(d.json), 'o arquivo não leva senha');
  });

  await ok('copiar perfil e cópia completa também pedem a senha com o diário fechado', async () => {
    await p.evaluate(() => { dbl.abertoDe = ''; ir('aj-copia'); window.__teste.copia = null; });
    await p.click('#cs-mandar');
    await responder(null, 'nao');
    await p.waitForTimeout(100);
    assert.strictEqual(await p.evaluate(() => window.__teste.copia), null, 'não fez a cópia');
    assert(/não fiz a cópia/.test(await falaAtual()));
  });

  await ok('importar: juntar entra só o que falta e importar de novo não muda nada', async () => {
    await p.evaluate(() => { dbl.abertoDe = perfilId; ir('aj-diario'); });
    const arquivo = { formato: 'anima-diario', versao: 1, app: '1.50', data: 1, perfil: { id: 'p1', nome: 'Eu' },
      historico: [{ id: 'h1', tiragem: { nome: 'Três cartas' }, cartas: [], data: 1 }, { id: 'h2', tiragem: { nome: 'Cruz' }, cartas: [], data: 2 }],
      consulentes: [{ id: 'c1', nome: 'Ana', criado: 1 }, { id: 'c2', nome: 'Bia', criado: 2 }], consultas: [] };
    await p.evaluate((a) => { __teste.diarioArquivo = JSON.stringify(a); }, arquivo);
    await p.click('#dcp-importar');
    await responder(null);                                  // Juntar
    await p.waitForTimeout(100);
    let n = await p.evaluate(() => [historico.length, consulentes.length, consultas.length]);
    assert.deepStrictEqual(n, [2, 2, 1]);
    assert(/Entraram 2 itens novos/.test(await falaAtual()), await falaAtual());
    await p.evaluate((a) => { __teste.diarioArquivo = JSON.stringify(a); }, arquivo);
    await p.click('#dcp-importar');
    await responder(null); await p.waitForTimeout(100);
    n = await p.evaluate(() => [historico.length, consulentes.length, consultas.length]);
    assert.deepStrictEqual(n, [2, 2, 1], 'não duplicou');
    assert(/já tinha tudo/.test(await falaAtual()));
  });

  await ok('importar arquivo errado não muda nada e diz o motivo', async () => {
    await p.evaluate(() => { __teste.diarioArquivo = '{"formato":"outro"}'; });
    await p.click('#dcp-importar'); await p.waitForTimeout(150);
    assert(/Não importei: o arquivo não tem a marca/.test(await falaAtual()), await falaAtual());
    assert.deepStrictEqual(await p.evaluate(() => [historico.length, consulentes.length, consultas.length]), [2, 2, 1]);
  });

  await ok('importar e cancelar o arquivo não fala erro', async () => {
    await p.evaluate(() => { __teste.diarioArquivo = null; });
    await p.evaluate(() => { ['fala', 'alerta'].forEach((i) => { document.getElementById(i).textContent = ''; }); });
    await p.click('#dcp-importar'); await p.waitForTimeout(150);
    assert(!/Não importei/.test(await falaAtual()));
  });

  await ok('substituir guarda a cópia de antes e desfazer devolve', async () => {
    const arquivo = { formato: 'anima-diario', versao: 1, app: '1.50', data: 1, perfil: { id: 'p1', nome: 'Eu' }, historico: [{ id: 'hx', tiragem: { nome: 'Nova' }, cartas: [], data: 9 }], consulentes: [], consultas: [] };
    await p.evaluate((a) => { __teste.diarioArquivo = JSON.stringify(a); }, arquivo);
    await p.click('#dcp-importar');
    await responder(null, 'nao');                           // Outras opções
    await responder(null);                                  // Substituir
    await p.waitForTimeout(150);
    assert.deepStrictEqual(await p.evaluate(() => [historico.map((x) => x.id), consulentes.length, consultas.length]), [['hx'], 0, 0]);
    assert(await p.isVisible('#dcp-desfazer'));
    await p.click('#dcp-desfazer');
    await responder(null);
    await p.waitForTimeout(150);
    assert.deepStrictEqual(await p.evaluate(() => [historico.length, consulentes.length, consultas.length]), [2, 2, 1]);
    assert(!(await p.isVisible('#dcp-desfazer')));
  });

  await ok('substituir e cancelar na segunda pergunta não muda nada', async () => {
    const arquivo = { formato: 'anima-diario', versao: 1, app: '1.50', data: 1, perfil: { id: 'p1', nome: 'Eu' }, historico: [], consulentes: [], consultas: [] };
    await p.evaluate((a) => { __teste.diarioArquivo = JSON.stringify(a); }, arquivo);
    await p.click('#dcp-importar');
    await responder(null, 'nao'); await responder(null, 'nao'); await p.waitForTimeout(100);
    assert.deepStrictEqual(await p.evaluate(() => [historico.length, consulentes.length, consultas.length]), [2, 2, 1]);
    assert(!(await p.isVisible('#dcp-desfazer')));
  });

  await ok('mudar a senha pede a atual e a nova; a velha deixa de valer', async () => {
    await p.evaluate(() => ir('aj-diario'));
    await p.click('#dbl-trocar');
    await responder('4321');                                // atual
    await responder('5678'); await responder('5678');       // nova
    await p.waitForTimeout(150);
    assert(/Senha mudada/.test(await falaAtual()));
    await p.evaluate(() => { dbl.abertoDe = ''; ir('inicio', true); ir('historico'); });
    await responder('4321');
    assert(/tentativa 1 de 5/.test(await textoDlg()), 'senha velha não vale');
    await responder('5678'); await p.waitForTimeout(150);
    assert.strictEqual(await tela(), 'historico');
  });

  await ok('desligar o bloqueio pede a senha e libera tudo', async () => {
    await p.evaluate(() => ir('aj-diario'));
    await p.click('#dbl-desligar');
    await responder('5678'); await p.waitForTimeout(150);
    assert(/Bloqueio desligado/.test(await p.textContent('#dbl-estado')));
    await p.evaluate(() => { ir('inicio', true); ir('consulentes'); });
    assert.strictEqual(await tela(), 'consulentes');
  });

  await ok('esqueci a senha: só apaga se escrever APAGAR, e apaga o diário e o bloqueio', async () => {
    await ligarBloqueio('2468');
    await p.evaluate(() => { dbl.abertoDe = ''; });
    await p.click('#dbl-apagar');
    await responder('nao sei');                              // errado
    assert(/faltou escrever APAGAR/.test(await falaAtual()));
    assert.strictEqual(await p.evaluate(() => historico.length), 2, 'nada apagado');
    await p.click('#dbl-apagar');
    await responder('apagar');
    await p.waitForTimeout(150);
    assert.deepStrictEqual(await p.evaluate(() => [historico.length, consulentes.length, consultas.length, JSON.parse(localStorage.getItem('tarot.historico')).length]), [0, 0, 0, 0]);
    assert(/Bloqueio desligado/.test(await p.textContent('#dbl-estado')));
  });

  await ok('sem erro de JavaScript durante tudo', () => { assert.deepStrictEqual(errosJs, []); });

  await b.close(); srv.close();
}

(async () => {
  await parte1();
  await parte2();
  console.log(feitos + ' conferências passaram' + (process.exitCode ? ', mas houve falhas (veja acima)' : '.'));
})();
