// Testa a leitura, a edição e a gravação contra o rádio de mentira. Uso: node radio-uv5r/ferramentas/testar.js
const assert = require('assert');
const Radio = require('../web/radio.js');
const { novoRadio, novaPorta } = require('./radio_falso.js');
const Ajustes = require('../web/ajustes.js');
const Virtual = require('../web/virtual.js');
const Canais = require('../web/canais.js');
Radio.config.pausa = 0;

const canal = (x) => Object.assign({ nome: 'Teste', rx: 145500000, modoTx: 'igual', desloc: 0, tomTx: 'nenhum', tomRx: 'nenhum', potencia: 0, estreito: false, varrer: true }, x);
const CASOS = [
  canal({}),
  canal({ nome: 'RPT', rx: 439975000, modoTx: 'menos', desloc: 5000000, tomTx: '88.5', potencia: 1, estreito: true, varrer: false }),
  canal({ nome: 'DCS', rx: 146520000, modoTx: 'mais', desloc: 600000, tomTx: 'D023N', tomRx: 'D754I' }),
  canal({ nome: 'SPLIT', rx: 145000000, modoTx: 'outra', desloc: 435000000, tomRx: '254.1' }),
  canal({ nome: 'ESCUTA', rx: 162550000, modoTx: 'bloqueada' }),
];

async function testarAjustes() {
  const radio = novoRadio('classico'), porta = novaPorta(radio);
  const lido = await Radio.ler(porta, 'classico');
  const d = Radio.copia(lido);
  const P = Ajustes.porId;
  P.voice.por(d, 1); P.squelch.por(d, 5); P.recado0.por(d, 'olá'); P.anicode.por(d, '321'); P.freqa.por(d, '146,520');
  assert.throws(() => P.freqa.por(d, '100'), /fora/);
  assert.strictEqual(Ajustes.mudancas(lido, d).length, 5);
  const antes = radio.mem.slice();
  const r = await Radio.gravar(porta, d);
  assert.deepStrictEqual(Ajustes.mudancas(d, r.lido), [], 'ajustes relidos');
  // nada fora dos blocos mexidos (calibração em 0x1F60 e 0x1F80 intocada)
  assert.deepStrictEqual(radio.mem.slice(0x1F00, 0x2000), antes.slice(0x1F00, 0x2000));
  await assert.rejects(Radio.gravar(porta, Ajustes.demonstracao()), /demonstração/);

  // rádio ocupado depois de ler: ignora as primeiras tentativas de abrir a sessão de gravação
  const r2 = novoRadio('classico'), normal = novaPorta(r2);
  let aberturas = 0, surdo = false;
  const ocupada = { ...normal,
    abrir: async (b) => { aberturas++; surdo = aberturas === 2 || aberturas === 3; await normal.abrir(b); },
    escrever: async (u) => { if (!surdo) await normal.escrever(u); } };
  const d2 = await Radio.ler(normal, 'classico');
  Ajustes.porId.squelch.por(d2, 5);
  assert((await Radio.gravar(ocupada, d2)).mudou);
  assert(aberturas > 3);

  const demo = Ajustes.demonstracao(), v = Virtual.criar(() => demo);
  const teclas = (...t) => t.map((x) => v.tecla(x)).pop();
  assert.match(v.visor(), /canal 0, SIMPLEX/);
  assert.match(teclas('cima'), /canal 1, TEMPO/);
  assert.match(teclas('menu', '1', '4'), /Menu 14\. Voz.*Inglês/);
  assert.match(teclas('menu', 'cima', 'menu'), /Confirmado.*Chinês/);
  teclas('exit');
  assert.strictEqual(P.voice.ler(demo), 2);
  assert.match(teclas('menu', '0', 'menu', 'cima', 'exit'), /Sem mudar/);
  assert.strictEqual(P.squelch.ler(demo), 3);
  teclas('exit');
  assert.match(teclas('vfomr'), /Modo frequência.*146,52/);
  assert.match(teclas('1', '4', '5', '5', '0', '0'), /145,50/);
  assert.match(teclas('menu', '2', '7', 'menu', 'menu'), /Gravei 145,50.* no canal 3/);
  assert.strictEqual(Radio.lerCanal(demo, 3).rx, 145500000);
  teclas('exit', 'exit');
  for (let m = 0; m <= 40; m++) { teclas('menu', ...String(m).padStart(2, '0')); teclas('menu', 'cima', 'exit', 'exit'); }
  assert.strictEqual(Virtual.NOMES.length, 41);
  v.reiniciar();
  assert.match(v.tecla('visor'), /Lado A, ativo: frequência .*potência .*Lado B: /);
  assert.match(teclas('menu', '0', '0', 'ajuda'), /som abrir/);
  teclas('exit', 'exit');
  if (/frequência/.test(v.visor())) teclas('vfomr');
  assert.match(v.tecla('varrer'), /Varredura ligada/);
  assert.match(v.passoVarredura(), /canal \d/);
  assert.match(v.tecla('cima'), /Varredura parada/);
  assert.strictEqual(v.passoVarredura(), '');
  assert.match(v.tecla('call'), /98,5/);
  assert.match(teclas('1', '0', '1', '5'), /101,5/);
  assert.match(v.tecla('call'), /desligado/);
  console.log('ok ajustes e rádio virtual');
}

function testarCanais() {
  const d = Ajustes.demonstracao();
  assert(Canais.revisar(d).some((t) => /transmite/.test(t)) === false);
  const feitos = Canais.porPacote(d);
  assert.strictEqual(feitos.length, 12, feitos.join(';')); // o 146,520 já existia
  assert.strictEqual(Canais.porPacote(d).length, 0);
  Ajustes.porId.squelch.por(d, 7);
  assert(Canais.revisar(d).some((t) => /squelch 7 é alto/.test(t)));
  const um = Radio.lerCanal(d, 1), dois = Radio.lerCanal(d, 2);
  assert.throws(() => Canais.arrumar(d, [{ de: 1, para: 2 }]), /Não mudei nada/);
  assert.deepStrictEqual(Radio.lerCanal(d, 1), um);
  Canais.arrumar(d, [{ de: 1, para: 2, nome: 'NOVO' }, { de: 2, para: 1 }, { de: 0, para: 0, apagar: true }]);
  assert.deepStrictEqual(Radio.lerCanal(d, 1), dois);
  assert.deepStrictEqual(Radio.lerCanal(d, 2), Object.assign(um, { nome: 'NOVO' }));
  assert.strictEqual(Radio.lerCanal(d, 0), null);
  const csv = 'Location,Name,Frequency,Duplex,Offset,Tone,rToneFreq,cToneFreq,DtcsCode,DtcsPolarity,Mode,TStep,Skip\n1,"REP, UM",146.940000,-,0.600000,Tone,88.5,88.5,023,NN,NFM,5.00,\n2,LONGE,900.000000,,0.000000,,88.5,88.5,023,NN,FM,5.00,\n';
  const e = Ajustes.demonstracao();
  assert.deepStrictEqual(Canais.importarCSV(e, csv, false), { criados: 1, repetidos: 0, fora: 1, semLugar: 0 });
  assert.deepStrictEqual(Radio.lerCanal(e, 3), canal({ nome: 'REP, UM', rx: 146940000, modoTx: 'menos', desloc: 600000, tomTx: '88.5', estreito: true }));
  assert.strictEqual(Canais.importarCSV(e, csv, false).repetidos, 1);
  assert.throws(() => Canais.importarCSV(e, 'a,b', true), /não é uma lista/);
  for (const l of require('../web/listas.js')) assert(Canais.importarCSV(Ajustes.demonstracao(), l.csv, true).criados > 20, l.nome);
  console.log('ok revisão, canais prontos e arrumação');
}

(async () => {
  testarCanais();
  await testarAjustes();
  let feitos = 0;
  for (const tipo of ['classico', 'rm', 'mini', 'plus']) {
    const radio = novoRadio(tipo), porta = novaPorta(radio);
    const lido = await Radio.ler(porta, tipo === 'plus' ? 'plus' : 'auto');
    assert.strictEqual(lido.familia, tipo === 'classico' ? 'classico' : 'novo', tipo);
    if (tipo === 'mini') assert.strictEqual(lido.modeloNovo, 'mini');

    const editado = Radio.copia(lido);
    CASOS.forEach((c, n) => { assert.strictEqual(Radio.conferir(editado, c), '', tipo + ' ' + c.nome); Radio.porCanal(editado, n + 1, c); });
    CASOS.forEach((c, n) => {
      const volta = Radio.lerCanal(editado, n + 1);
      assert.deepStrictEqual(volta, Object.assign({}, c, { nome: tipo === 'classico' ? c.nome.toUpperCase() : c.nome }), tipo + ' ' + c.nome);
    });

    let copiaSalva = null;
    const antes = radio.mem.slice();
    const r = await Radio.gravar(porta, editado, null, (a) => { copiaSalva = a; assert.strictEqual(radio.gravacoes.length, 0, 'backup antes de gravar'); });
    assert(r.mudou && copiaSalva, tipo);
    assert.deepStrictEqual(Radio.lerCanal(r.lido, 2), Radio.lerCanal(editado, 2), tipo);
    if (tipo === 'classico') {
      // ajustes e calibração intocados
      assert(radio.gravacoes.every((e) => e < 0x800 || (e >= 0x1000 && e < 0x1800) || (e >= 0x1FC0 && e < 0x1FD0)), 'gravou fora da área permitida');
      assert.deepStrictEqual(radio.mem.slice(0x800, 0x1000), antes.slice(0x800, 0x1000));
      assert.deepStrictEqual(Radio.limites(r.lido), { vhf: { de: 136, ate: 174, liga: true }, uhf: { de: 400, ate: 480, liga: true } });
      const aberto = Radio.copia(r.lido);
      Radio.porLimites(aberto, Radio.limitesAbertos(aberto));
      await Radio.gravar(porta, aberto);
      assert.deepStrictEqual(Array.from(radio.mem.slice(0x1FC0, 0x1FCA)), [0, 0x01, 0x30, 0x01, 0x76, 1, 0x04, 0x00, 0x05, 0x20]);
      const baixo = Radio.copia(aberto);
      Radio.porLimites(baixo, { vhf: { de: 118, ate: 176, liga: true }, uhf: { de: 400, ate: 520, liga: true } });
      assert.strictEqual(Radio.limites(baixo).vhf.liga, false, 'aviação sem transmitir');
      Radio.porLimites(baixo, { vhf: { de: 136, ate: 174, liga: false }, uhf: { de: 400, ate: 520, liga: true } });
      assert.strictEqual(Radio.limites(baixo).vhf.liga, true, 'volta a transmitir');
      Radio.porCanal(baixo, 9, canal({ rx: 121500000 }));
      assert.strictEqual(Radio.lerCanal(baixo, 9).modoTx, 'bloqueada');
      assert.throws(() => Radio.porLimites(aberto, { vhf: { de: 100, ate: 176, liga: true }, uhf: { de: 400, ate: 520, liga: true } }), /precisa ficar/);
    }

    // apagar e restaurar pelo backup
    const apagado = Radio.copia(r.lido);
    Radio.porCanal(apagado, 1, null);
    assert.strictEqual(Radio.lerCanal(apagado, 1), null);
    await Radio.gravar(porta, apagado);
    await Radio.gravar(porta, Radio.abrirBackup(Radio.backup(r.lido)));
    const fim = await Radio.ler(porta, tipo);
    assert.deepStrictEqual(Radio.lerCanal(fim, 1), Radio.lerCanal(editado, 1), tipo + ' restaurar');
    assert.strictEqual((await Radio.gravar(porta, fim)).mudou, false);
    feitos++;
    console.log('ok', tipo);
  }

  // ordem dos tons na memória (conferida com o CHIRP): ouvir primeiro, transmitir depois
  const t = await Radio.ler(novaPorta(novoRadio('classico')), 'classico');
  Radio.porCanal(t, 0, canal({ tomTx: '88.5', tomRx: '100.0' }));
  assert.deepStrictEqual(Array.from(t.imagem.slice(16, 20)), [0xE8, 0x03, 0x75, 0x03]);

  // avião: transmissão sempre bloqueada
  const d = await Radio.ler(novaPorta(novoRadio('rm')), 'rm');
  Radio.porCanal(d, 0, canal({ rx: 121500000 }));
  assert.strictEqual(Radio.lerCanal(d, 0).modoTx, 'bloqueada');
  assert.notStrictEqual(Radio.conferir(d, canal({ rx: 90000000 })), '');

  // ajuste mudado no rádio depois da leitura não é desfeito pela gravação
  const radio = novoRadio('rm'), porta = novaPorta(radio);
  const velho = await Radio.ler(porta, 'rm');
  radio.mem[0x9000] = 7;
  Radio.porCanal(velho, 0, canal({}));
  await Radio.gravar(porta, velho);
  assert.strictEqual(radio.mem[0x9000], 7);

  // modelo errado: canais embaralhados são recusados, não mostrados
  const cheio = novoRadio('plus');
  const bom = await Radio.ler(novaPorta(cheio), 'plus');
  for (let n = 0; n < 8; n++) Radio.porCanal(bom, n, canal({ rx: 145500000 + n * 12500 }));
  await Radio.gravar(novaPorta(cheio), bom);
  await assert.rejects(Radio.ler(novaPorta(cheio), 'auto'), /embaralhados/);

  // rádio desligado: erro que explica
  const mudo = novaPorta({ reiniciar() {}, receber: () => [] });
  await assert.rejects(Radio.ler(mudo, 'auto'), /Nenhum modelo conhecido.*desligado/);
  console.log(`Tudo certo: ${feitos} famílias, leitura, edição, gravação, faixas e restauração.`);
})().catch((e) => { console.error(e); process.exit(1); });
