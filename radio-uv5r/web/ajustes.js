// Ajustes da família clássica (UV-5R, F8HP, UV-82), posições portadas de chirp/drivers/uv5r.py. GPL v3.
// As posições são as da imagem (8 bytes de identificação na frente), iguais aos "seekto" do CHIRP.
// Calibração (squelch de serviço) fica de fora de propósito: mexer nela estraga a recepção.
(function (raiz) {
  'use strict';
  const Radio = raiz.Radio || require('./radio.js');

  const S = 0x0E28; // bloco de ajustes
  const VFO = { a: 0x0F10, b: 0x0F30 };
  const WM = { a: 0x0E7E, b: 0x0E7F };
  const RECADO = 0x1828; // mensagem ao ligar

  const faixa = (de, ate, f) => Array.from({ length: ate - de + 1 }, (_, i) => (f ? f(de + i) : String(de + i)));
  const NAO_SIM = ['Desligado', 'Ligado'];
  const CORES = ['Apagada', 'Azul', 'Laranja', 'Roxa'];
  const QUANDO = ['Desligado', 'Ao apertar o PTT', 'Ao soltar o PTT', 'Ao apertar e ao soltar'];
  const MOSTRA = ['Número do canal', 'Nome', 'Frequência'];
  const PASSOS = ['2,5', '5', '6,25', '10', '12,5', '20', '25', '50'].map((p) => p + ' quilohertz');

  // campo de um byte (ou de alguns bits dele); o valor é o índice na lista de opções
  function campo(id, grupo, rotulo, pos, opcoes, extra) {
    const x = Object.assign({ bit: 0, bits: 8, menu: null }, extra);
    const mascara = ((1 << x.bits) - 1) << x.bit;
    return {
      id, grupo, rotulo, opcoes, menu: x.menu,
      ler: (d) => { const v = (d.imagem[pos] & mascara) >> x.bit; return v < opcoes.length ? v : null; },
      por: (d, v) => {
        if (!(Number.isInteger(v) && v >= 0 && v < opcoes.length)) throw new Radio.ErroRadio('Valor fora da lista em ' + rotulo + '.');
        d.imagem[pos] = (d.imagem[pos] & ~mascara) | (v << x.bit);
      },
    };
  }

  const G = 'Uso geral', T = 'Tela e luz', TX = 'Transmissão', D = 'Códigos DTMF', V = 'Modo frequência';

  const lista = [
    campo('squelch', G, 'Squelch, silenciador', S, faixa(0, 9), { menu: 0 }),
    campo('voice', G, 'Voz do rádio', S + 14, ['Desligada', 'Inglês', 'Chinês'], { menu: 14 }),
    campo('beep', G, 'Bipe das teclas', S + 8, NAO_SIM, { menu: 8 }),
    campo('save', G, 'Economia de bateria', S + 3, ['Desligada', '1 para 1', '1 para 2', '1 para 3', '1 para 4'], { menu: 3 }),
    campo('vox', G, 'VOX, transmitir pela voz', S + 4, ['Desligado', ...faixa(1, 10)], { menu: 4 }),
    campo('tdr', G, 'Escuta dupla', S + 7, NAO_SIM, { menu: 7 }),
    campo('tdrab', TX, 'Lado que transmite na escuta dupla', S + 34, ['Desligado', 'A', 'B'], { menu: 34 }),
    campo('screv', G, 'Como a varredura continua', S + 18, ['Depois de um tempo', 'Quando o sinal some', 'Para no sinal'], { menu: 18, bits: 2 }),
    campo('autolk', G, 'Travar o teclado sozinho', S + 24, NAO_SIM, { menu: 24 }),
    campo('keylock', G, 'Teclado travado agora', S + 45, ['Não', 'Sim']),
    campo('fmradio', G, 'Rádio FM comercial', S + 42, ['Bloqueado', 'Permitido'], { bit: 4, bits: 1 }),
    campo('almod', G, 'Modo do alarme', S + 32, ['No próprio rádio', 'Tom no ar', 'Código'], { menu: 32 }),
    campo('reset', G, 'Menu de reset no rádio', S + 42, ['Escondido', 'Disponível'], { bit: 1, bits: 1 }),
    campo('menu', G, 'Todos os menus no rádio', S + 42, ['Escondidos', 'Disponíveis'], { bit: 0, bits: 1 }),
    campo('abr', T, 'Segundos de luz na tela', S + 6, ['Desligada', ...faixa(1, 24)], { menu: 6 }),
    campo('mdfa', T, 'Linha A mostra', S + 21, MOSTRA, { menu: 21 }),
    campo('mdfb', T, 'Linha B mostra', S + 22, MOSTRA, { menu: 22 }),
    campo('wtled', T, 'Cor em espera', S + 29, CORES, { menu: 29 }),
    campo('rxled', T, 'Cor ao receber', S + 30, CORES, { menu: 30 }),
    campo('txled', T, 'Cor ao transmitir', S + 31, CORES, { menu: 31 }),
    campo('ponmsg', T, 'Tela ao ligar', S + 38, ['Teste da tela', 'Mensagem'], { menu: 38 }),
    campo('timeout', TX, 'Tempo máximo transmitindo', S + 9, [...faixa(1, 40, (n) => n * 15 + ' segundos'), 'Sem limite'], { menu: 9 }),
    campo('bcl', TX, 'Bloquear transmissão em canal ocupado', S + 23, NAO_SIM, { menu: 23 }),
    campo('roger', TX, 'Roger beep, bipe no fim da fala', S + 39, NAO_SIM, { menu: 39 }),
    campo('ste', TX, 'Cortar chiado no fim, entre rádios', S + 35, NAO_SIM, { menu: 35 }),
    campo('rpste', TX, 'Cortar chiado no fim, pela repetidora', S + 36, ['Desligado', ...faixa(1, 10)], { menu: 36 }),
    campo('rptrl', TX, 'Atraso do corte de chiado na repetidora', S + 37, ['Desligado', ...faixa(1, 10, (n) => n * 100 + ' milissegundos')], { menu: 37 }),
    campo('dtmfst', D, 'Ouvir os tons DTMF no alto-falante', S + 16, ['Não', 'Do teclado', 'Da identificação', 'Os dois'], { menu: 16 }),
    campo('pttid', D, 'Enviar identificação', S + 19, QUANDO, { menu: 19 }),
    campo('pttlt', D, 'Atraso da identificação', S + 20, faixa(0, 50), { menu: 20 }),
    campo('aniid', D, 'Enviar o código ANI', 0x0CB7, QUANDO, { bits: 2 }),
    campo('dtmfon', D, 'Duração de cada tom', 0x0CBA, faixa(5, 200, (n) => n * 10 + ' milissegundos')),
    campo('dtmfoff', D, 'Pausa entre os tons', 0x0CBB, faixa(5, 200, (n) => n * 10 + ' milissegundos')),
    campo('workmode', V, 'Modo ao ligar', S + 44, ['Frequência', 'Canal']),
    campo('displayab', V, 'Linha ativa', S + 42, ['A', 'B'], { bit: 7, bits: 1 }),
  ];

  // ---- códigos DTMF
  const DTMF = '0123456789 *#ABCD';
  function codigo(id, rotulo, pos, tam, validos, menu) {
    return {
      id, grupo: D, rotulo, menu: menu === undefined ? null : menu, texto: true, max: tam,
      ler: (d) => Array.from(d.imagem.slice(pos, pos + tam), (x) => (x < DTMF.length ? DTMF[x] : '')).join('').trim(),
      por: (d, t) => {
        const s = String(t).trim().toUpperCase();
        if (s.length > tam || Array.from(s).some((c) => !validos.includes(c))) throw new Radio.ErroRadio(`${rotulo}: até ${tam} caracteres, entre ${validos.replace(' ', '')}.`);
        for (let k = 0; k < tam; k++) d.imagem[pos + k] = k < s.length ? DTMF.indexOf(s[k]) : 0xFF;
      },
    };
  }
  lista.push(codigo('anicode', 'Código ANI deste rádio', 0x0CB2, 5, '0123456789', 15));
  lista.push(codigo('alarmcode', 'Código de alarme', 0x0C92, 3, '0123456789*#ABCD'));
  for (let i = 0; i < 15; i++) lista.push(codigo('pttid' + i, `Código de identificação ${i + 1}`, 0x0B08 + i * 16, 5, '0123456789*#ABCD'));

  // ---- mensagem ao ligar
  for (const i of [0, 1]) {
    lista.push({
      id: 'recado' + i, grupo: T, rotulo: `Mensagem ao ligar, linha ${i + 1}`, menu: null, texto: true, max: 7,
      ler: (d) => Array.from(d.imagem.slice(RECADO + i * 7, RECADO + i * 7 + 7), (x) => (x >= 32 && x < 127 ? String.fromCharCode(x) : ' ')).join('').trimEnd(),
      por: (d, t) => {
        const s = String(t).normalize('NFD').replace(/[\u0300-\u036f]/g, '').replace(/[^\x20-\x7e]/g, '').toUpperCase().slice(0, 7);
        for (let k = 0; k < 7; k++) d.imagem[RECADO + i * 7 + k] = k < s.length ? s.charCodeAt(k) : 0xFF;
      },
    });
  }

  // ---- os dois lados do modo frequência
  const dentro = (d, hz) => Radio.faixas(d).some(([a, z]) => hz >= a * 1e6 && hz <= z * 1e6);
  function lerDigitos(b, i, n) {
    let v = 0;
    for (let k = 0; k < n; k++) { if (b[i + k] > 9) return null; v = v * 10 + b[i + k]; }
    return v;
  }
  function porDigitos(b, i, n, v) { for (let k = n - 1; k >= 0; k--) { b[i + k] = v % 10; v = Math.floor(v / 10); } }
  const mhz = (hz) => (hz / 1e6).toFixed(5).replace(/0{1,2}$/, '').replace('.', ',');
  const numero = (t) => Number(String(t).trim().replace(',', '.'));
  const lerTomEm = (b, i) => Radio.lerTom(b[i] | (b[i + 1] << 8));
  const porTomEm = (b, i, t) => { const v = Radio.numTom(t); b[i] = v & 0xFF; b[i + 1] = v >> 8; };
  const nomeTom = (t) => (t === 'nenhum' ? 'Nenhum' : t[0] === 'D' ? `DCS ${t.slice(1, 4)} ${t[4] === 'I' ? 'invertido' : 'normal'}` : `${t.replace('.', ',')} hertz`);
  const TONS = ['nenhum', ...Radio.TONS.map((t) => t.toFixed(1))];
  const DCS = ['nenhum', ...['N', 'I'].flatMap((p) => Radio.DTCS.map((c) => 'D' + String(c).padStart(3, '0') + p))];

  // lista cujos valores são os próprios textos de "valores"
  const escolha = (id, rotulo, menu, valores, nomes, ler, por) => ({
    id, grupo: V, rotulo, menu, opcoes: nomes,
    ler: (d) => { const k = valores.indexOf(ler(d)); return k < 0 ? null : k; },
    por: (d, v) => { if (valores[v] === undefined) throw new Radio.ErroRadio('Valor fora da lista em ' + rotulo + '.'); por(d, valores[v]); },
  });

  function doLado(l) {
    const p = VFO[l], L = 'Lado ' + l.toUpperCase() + ': ';
    const potencias = (d) => (Radio.potencias(d).length === 3 ? ['Alta', 'Média', 'Baixa'] : ['Alta', 'Baixa']);
    return [
      {
        id: 'freq' + l, grupo: V, rotulo: L + 'frequência, em megahertz', menu: null, texto: true, max: 10,
        ler: (d) => { const v = lerDigitos(d.imagem, p, 8); return v === null ? '' : mhz(v * 10); },
        por: (d, t) => {
          const hz = Math.round(numero(t) * 1e5) * 10;
          if (!dentro(d, hz)) throw new Radio.ErroRadio('Frequência fora do que o rádio alcança.');
          porDigitos(d.imagem, p, 8, hz / 10);
          d.imagem[p + 18] = (d.imagem[p + 18] & ~1) | (hz >= 400e6 ? 1 : 0);
        },
      },
      escolha('sftd' + l, L + 'repetidora', 25, [0, 1, 2], ['Desligado', 'Somar', 'Subtrair'],
        (d) => (d.imagem[p + 20] >> 4) & 3, (d, v) => { d.imagem[p + 20] = (d.imagem[p + 20] & ~0x30) | (v << 4); }),
      {
        id: 'offset' + l, grupo: V, rotulo: L + 'deslocamento, em megahertz', menu: 26, texto: true, max: 8,
        ler: (d) => { const v = lerDigitos(d.imagem, p + 8, 6); return v === null ? '' : String(v / 1000).replace('.', ','); },
        por: (d, t) => {
          const khz = Math.round(numero(t) * 1000);
          if (!(khz >= 0 && khz <= 999999)) throw new Radio.ErroRadio('Deslocamento precisa ficar entre 0 e 999,999 megahertz.');
          porDigitos(d.imagem, p + 8, 6, khz);
        },
      },
      escolha('rdcs' + l, L + 'código DCS para ouvir', 10, DCS, DCS.map(nomeTom), (d) => lerTomEm(d.imagem, p + 14), (d, t) => porTomEm(d.imagem, p + 14, t)),
      escolha('rctcs' + l, L + 'tom para ouvir', 11, TONS, TONS.map(nomeTom), (d) => lerTomEm(d.imagem, p + 14), (d, t) => porTomEm(d.imagem, p + 14, t)),
      escolha('tdcs' + l, L + 'código DCS ao transmitir', 12, DCS, DCS.map(nomeTom), (d) => lerTomEm(d.imagem, p + 16), (d, t) => porTomEm(d.imagem, p + 16, t)),
      escolha('tctcs' + l, L + 'tom ao transmitir', 13, TONS, TONS.map(nomeTom), (d) => lerTomEm(d.imagem, p + 16), (d, t) => porTomEm(d.imagem, p + 16, t)),
      campo('scode' + l, V, L + 'código de identificação', p + 20, faixa(1, 15), { menu: 17, bits: 4 }),
      campo('step' + l, V, L + 'passo de sintonia', p + 22, PASSOS, { menu: 1, bit: 4, bits: 3 }),
      campo('wn' + l, V, L + 'largura', p + 23, ['Larga', 'Estreita'], { menu: 5, bit: 6, bits: 1 }),
      {
        id: 'txp' + l, grupo: V, rotulo: L + 'potência', menu: 2, opcoes: potencias,
        ler: (d) => { const v = d.imagem[p + 23] & 3; return v < potencias(d).length ? v : null; },
        por: (d, v) => { if (!(v >= 0 && v < potencias(d).length)) throw new Radio.ErroRadio('Potência fora da lista.'); d.imagem[p + 23] = (d.imagem[p + 23] & ~3) | v; },
      },
    ];
  }
  lista.push(...doLado('a'), ...doLado('b'));
  for (const l of ['a', 'b']) {
    lista.push(campo('mr' + l, V, `Lado ${l.toUpperCase()}: canal escolhido`, WM[l], faixa(0, 127), { bits: 7 }));
  }

  const porId = Object.fromEntries(lista.map((a) => [a.id, a]));
  const opcoes = (d, a) => (typeof a.opcoes === 'function' ? a.opcoes(d) : a.opcoes);
  // o que se lê em voz alta
  function valor(d, a) {
    const v = a.ler(d);
    if (a.texto) return v || 'vazio';
    return v === null ? 'desconhecido' : opcoes(d, a)[v];
  }
  function mudancas(antes, depois) {
    if (depois.familia !== 'classico') return [];
    return lista.filter((a) => a.ler(antes) !== a.ler(depois)).map((a) => `${a.rotulo}: ${valor(depois, a)}`);
  }

  // rádio de brinquedo para mexer sem nenhum aparelho ligado; nunca é gravado
  function demonstracao() {
    const d = { familia: 'classico', demo: true, modelo: 'UV-5R de demonstração', versao: 'BFB297', ident: [0xAA, 0x30, 0x76, 0x04, 0x00, 0x05, 0x20, 0xDD], imagem: new Uint8Array(0x1948).fill(0xFF) };
    d.imagem.set(d.ident, 0);
    d.imagem.fill(0, 0x0E28, 0x0E80);
    d.imagem.fill(0, 0x0F10, 0x0F50);
    for (const [id, v] of [['squelch', '3'], ['beep', 'Ligado'], ['voice', 'Inglês'], ['abr', '5'], ['timeout', '120 segundos'], ['menu', 'Disponíveis'], ['workmode', 'Canal'], ['wtled', 'Azul'], ['fmradio', 'Permitido']]) {
      porId[id].por(d, porId[id].opcoes.indexOf(v));
    }
    porId.freqa.por(d, '146,520');
    porId.freqb.por(d, '446,000');
    const canal = (nome, rx) => ({ nome, rx, modoTx: 'bloqueada', desloc: 0, tomTx: 'nenhum', tomRx: 'nenhum', potencia: 0, estreito: false, varrer: true });
    Radio.porCanal(d, 0, canal('SIMPLEX', 146520000));
    Radio.porCanal(d, 1, canal('TEMPO', 162550000));
    Radio.porCanal(d, 2, canal('UHF', 446000000));
    d.imagem.set([1, 0x01, 0x36, 0x01, 0x74, 1, 0x04, 0x00, 0x04, 0x80], 0x1908);
    return d;
  }

  const Ajustes = { lista, porId, opcoes, valor, mudancas, demonstracao, mhz };
  if (typeof module !== 'undefined' && module.exports) module.exports = Ajustes;
  else raiz.Ajustes = Ajustes;
})(typeof window !== 'undefined' ? window : globalThis);
