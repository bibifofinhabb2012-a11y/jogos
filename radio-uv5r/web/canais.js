// Revisão falada, pacote de canais prontos e arrumação dos canais.
(function (raiz) {
  'use strict';
  const Radio = raiz.Radio || require('./radio.js');
  const Ajustes = raiz.Ajustes || require('./ajustes.js');

  const base = (d) => (d.familia === 'classico' ? 0 : 1); // o clássico conta a partir do 0
  const AMADOR = [[144e6, 148e6], [430e6, 440e6]];
  const amador = (hz) => AMADOR.some(([a, z]) => hz >= a && hz <= z);
  const transmite = (c) => (c.modoTx === 'bloqueada' ? null : c.modoTx === 'igual' ? c.rx : c.modoTx === 'outra' ? c.desloc : c.modoTx === 'mais' ? c.rx + c.desloc : c.rx - c.desloc);
  const ocupados = (d) => [...Array(Radio.quantos(d)).keys()].map((n) => ({ n, c: Radio.lerCanal(d, n) })).filter((x) => x.c);
  const vazio = (d) => { for (let n = base(d) ? 0 : 1; n < Radio.quantos(d); n++) if (!Radio.lerCanal(d, n)) return n; return -1; };

  // devolve frases; as que começam com "Atenção" pedem um olhar
  function revisar(d) {
    const l = [], canais = ocupados(d);
    l.push(`${d.modelo}${d.versao ? ', firmware ' + d.versao : ''}. ${canais.length} canais ocupados de ${Radio.quantos(d)}.`);
    const fora = canais.filter((x) => { const t = transmite(x.c); return t !== null && !amador(t); });
    if (fora.length) l.push('Atenção: estes canais transmitem fora das faixas de radioamador: ' + fora.map((x) => `canal ${x.n + base(d)}, ${Ajustes.mhz(transmite(x.c))}`).join('; ') + '. Em Arrumar canais você pode apagar ou deixar só escuta.');
    const semNome = canais.filter((x) => !x.c.nome);
    if (semNome.length) l.push(`${semNome.length} canais sem nome.`);
    const lim = Radio.limites(d);
    if (lim) {
      const aberto = lim.vhf.de < 144 || lim.vhf.ate > 148 || lim.uhf.de < 430 || lim.uhf.ate > 440;
      l.push(`${aberto ? 'Atenção: o rádio deixa transmitir além das faixas de radioamador. ' : ''}Limites: VHF ${lim.vhf.de} a ${lim.vhf.ate}, UHF ${lim.uhf.de} a ${lim.uhf.ate} megahertz.`);
    }
    if (d.familia === 'classico') {
      const v = (id) => Ajustes.porId[id].ler(d);
      const t = (id) => Ajustes.valor(d, Ajustes.porId[id]);
      if (v('squelch') > 5) l.push(`Atenção: squelch ${v('squelch')} é alto e pode engolir sinal fraco. De 3 a 5 costuma ser melhor.`);
      else if (v('squelch') === 0) l.push('Atenção: squelch 0 deixa o chiado aberto o tempo todo.');
      else l.push(`Squelch ${t('squelch')}.`);
      l.push(`Voz: ${t('voice')}. Bipe: ${t('beep')}. Tempo máximo transmitindo: ${t('timeout')}.`);
      if (v('keylock') === 1) l.push('Atenção: o teclado está travado.');
      l.push(`Liga em modo ${t('workmode').toLowerCase()}. Lado A: ${t('freqa')}. Lado B: ${t('freqb')}.`);
    }
    return l;
  }

  // tudo entra só para escuta: quem tem licença libera a transmissão canal por canal
  const PACOTE = [['CHAMADA', 146.52], ['APRS', 145.57], ['ISS', 145.8], ['MAR 16', 156.8], ['MAR 06', 156.3], ['MAR 13', 156.65],
    ...[462.5625, 462.5875, 462.6125, 462.6375, 462.6625, 462.6875, 462.7125].map((f, i) => ['TALK ' + (i + 1), f])];

  function porPacote(d) {
    const tem = new Set(ocupados(d).map((x) => x.c.rx));
    const feitos = [];
    for (const [nome, f] of PACOTE) {
      const rx = Math.round(f * 1e6), n = vazio(d);
      const c = { nome, rx, modoTx: 'bloqueada', desloc: 0, tomTx: 'nenhum', tomRx: 'nenhum', potencia: 0, estreito: false, varrer: true };
      if (tem.has(rx) || n < 0 || Radio.conferir(d, c)) continue;
      Radio.porCanal(d, n, c);
      feitos.push(`canal ${n + base(d)}, ${nome}, ${Ajustes.mhz(rx)}`);
    }
    return feitos;
  }

  function campos(linha) {
    const l = [];
    let atual = '', aspas = false;
    for (let i = 0; i < linha.length; i++) {
      const ch = linha[i];
      if (ch === '"') { if (aspas && linha[i + 1] === '"') { atual += '"'; i++; } else aspas = !aspas; }
      else if (ch === ',' && !aspas) { l.push(atual); atual = ''; }
      else atual += ch;
    }
    l.push(atual);
    return l.map((x) => x.trim());
  }

  // Lista de canais no formato CSV do CHIRP. Entram nos canais vazios: nada do que já está é trocado.
  function importarCSV(d, texto, soEscuta) {
    const linhas = String(texto).replace(/^\uFEFF/, '').split(/\r?\n/).filter((x) => x.trim());
    const cab = campos(linhas[0] || '');
    if (!cab.includes('Frequency')) throw new Radio.ErroRadio('Este arquivo não é uma lista de canais do CHIRP, em CSV.');
    const tom = (t) => { const n = Number(t); return Radio.TONS.includes(n) ? n.toFixed(1) : 'nenhum'; };
    const dcs = (c, p) => (Radio.DTCS.includes(Number(c)) ? 'D' + String(Number(c)).padStart(3, '0') + (p === 'R' ? 'I' : 'N') : 'nenhum');
    const tem = new Set(ocupados(d).map((x) => x.c.rx));
    const r = { criados: 0, repetidos: 0, fora: 0, semLugar: 0 };
    for (const linha of linhas.slice(1)) {
      const v = campos(linha), col = (n) => v[cab.indexOf(n)] || '';
      const rx = Math.round(Number(col('Frequency')) * 1e5) * 10, desloc = Math.round(Number(col('Offset')) * 1e5) * 10 || 0;
      const duplex = col('Duplex'), modoT = col('Tone');
      const c = {
        nome: col('Name').slice(0, Radio.tamNome(d)), rx,
        modoTx: soEscuta || duplex === 'off' ? 'bloqueada' : duplex === '+' ? 'mais' : duplex === '-' ? 'menos' : duplex === 'split' ? 'outra' : 'igual',
        desloc: duplex === '+' || duplex === '-' || duplex === 'split' ? desloc : 0,
        tomTx: modoT === 'Tone' ? tom(col('rToneFreq')) : modoT === 'TSQL' ? tom(col('cToneFreq')) : modoT === 'DTCS' ? dcs(col('DtcsCode'), col('DtcsPolarity')[0]) : 'nenhum',
        tomRx: modoT === 'TSQL' ? tom(col('cToneFreq')) : modoT === 'DTCS' ? dcs(col('DtcsCode'), col('DtcsPolarity')[1]) : 'nenhum',
        potencia: 0, estreito: col('Mode') === 'NFM', varrer: col('Skip') !== 'S',
      };
      if (!Number.isFinite(rx) || Radio.conferir(d, c)) { r.fora++; continue; }
      if (tem.has(rx)) { r.repetidos++; continue; }
      const n = vazio(d);
      if (n < 0) { r.semLugar++; continue; }
      Radio.porCanal(d, n, c);
      tem.add(rx);
      r.criados++;
    }
    return r;
  }

  // pedidos: [{de, para, nome, apagar, soEscuta}], com "para" no número de dentro (começa em 0).
  // Ou faz tudo, ou não muda nada.
  function arrumar(d, pedidos) {
    const ficam = pedidos.filter((p) => !p.apagar);
    const destinos = new Set();
    const mexidos = new Set(pedidos.map((p) => p.de));
    for (const p of ficam) {
      const nome = p.para + base(d);
      if (!(Number.isInteger(p.para) && p.para >= 0 && p.para < Radio.quantos(d))) throw new Radio.ErroRadio(`Número de canal fora da faixa: de ${base(d)} a ${Radio.quantos(d) - 1 + base(d)}.`);
      if (destinos.has(p.para) || (!mexidos.has(p.para) && Radio.lerCanal(d, p.para))) throw new Radio.ErroRadio(`Dois canais ficariam no número ${nome}. Não mudei nada.`);
      destinos.add(p.para);
    }
    const guardados = ficam.map((p) => Radio.tirarBruto(d, p.de));
    for (const p of pedidos) Radio.porCanal(d, p.de, null);
    ficam.forEach((p, i) => {
      Radio.porBruto(d, p.para, guardados[i]);
      const c = Radio.lerCanal(d, p.para);
      const nome = p.nome === undefined ? c.nome : p.nome;
      if (nome !== c.nome || (p.soEscuta && c.modoTx !== 'bloqueada')) Radio.porCanal(d, p.para, Object.assign(c, { nome }, p.soEscuta ? { modoTx: 'bloqueada' } : {}));
    });
  }

  const Canais = { revisar, porPacote, importarCSV, arrumar, ocupados, base, PACOTE };
  if (typeof module !== 'undefined' && module.exports) module.exports = Canais;
  else raiz.Canais = Canais;
})(typeof window !== 'undefined' ? window : globalThis);
