// Comunicação com rádios Baofeng pelo cabo de programação.
// Protocolo e formato de memória portados do CHIRP (https://chirpmyradio.com), GPL v3:
// chirp/drivers/uv5r.py e chirp/drivers/baofeng_uv17Pro.py. Este arquivo é GPL v3 (ver ../LICENSE).
//
// "porta" é quem fala com o cabo: abrir(baud), escrever(Uint8Array), ler(n, ms) -> Uint8Array (até n bytes), limpar(), fechar().
(function (raiz) {
  'use strict';

  const TONS = [67.0, 69.3, 71.9, 74.4, 77.0, 79.7, 82.5, 85.4, 88.5, 91.5, 94.8, 97.4, 100.0, 103.5, 107.2, 110.9, 114.8, 118.8,
    123.0, 127.3, 131.8, 136.5, 141.3, 146.2, 151.4, 156.7, 159.8, 162.2, 165.5, 167.9, 171.3, 173.8, 177.3, 179.9, 183.5, 186.2,
    189.9, 192.8, 196.6, 199.5, 203.5, 206.5, 210.7, 218.1, 225.7, 229.1, 233.6, 241.8, 250.3, 254.1];
  const DTCS = [23, 25, 26, 31, 32, 36, 43, 47, 51, 53, 54, 65, 71, 72, 73, 74, 114, 115, 116, 122, 125, 131, 132, 134, 143, 145,
    152, 155, 156, 162, 165, 172, 174, 205, 212, 223, 225, 226, 243, 244, 245, 246, 251, 252, 255, 261, 263, 265, 266, 271, 274,
    306, 311, 315, 325, 331, 332, 343, 346, 351, 356, 364, 365, 371, 411, 412, 413, 423, 431, 432, 445, 446, 452, 454, 455, 462,
    464, 465, 466, 503, 506, 516, 523, 526, 532, 546, 565, 606, 612, 624, 627, 631, 632, 645, 654, 662, 664, 703, 712, 723, 731,
    732, 734, 743, 754];

  const ACK = 0x06;
  const bytes = (...v) => Uint8Array.from(v);
  const texto = (s) => Uint8Array.from(s, (c) => c.charCodeAt(0));
  const hex = (b) => Array.from(b, (x) => x.toString(16).padStart(2, '0')).join(' ');
  const dormir = (ms) => new Promise((r) => setTimeout(r, ms));
  const config = { pausa: 1 }; // os testes põem 0 para não esperar

  const espera = (ms) => dormir(ms * config.pausa);

  class ErroRadio extends Error {}
  class Invalido extends ErroRadio {} // respondeu, mas não dá para confiar no que veio: não tentar outro modelo sozinho

  async function lerExato(porta, n, ms, oque) {
    const r = await porta.ler(n, ms);
    if (r.length !== n) throw new ErroRadio(`O rádio não respondeu ${oque} (vieram ${r.length} de ${n} bytes). Motivo provável: rádio desligado, plugue não encaixado até o fim ou bateria fraca.`);
    return r;
  }
  async function esperarAck(porta, oque) {
    const r = await lerExato(porta, 1, 1500, oque);
    if (r[0] !== ACK) throw new ErroRadio(`O rádio recusou ${oque} (respondeu ${hex(r)}).`);
  }

  // ---------------------------------------------------------------- família clássica (UV-5R, F8HP, UV-82): 9600

  const MAGICAS = [
    bytes(0x50, 0xBB, 0xFF, 0x20, 0x12, 0x07, 0x25), // UV-5R BFB291 em diante
    bytes(0x50, 0xBB, 0xFF, 0x01, 0x25, 0x98, 0x4D), // UV-5R original
    bytes(0x50, 0xBB, 0xFF, 0x20, 0x14, 0x04, 0x13), // BF-F8HP
    bytes(0x50, 0xBB, 0xFF, 0x20, 0x13, 0x01, 0x05), // UV-82
  ];
  const TAM_CLASSICO = 0x1948; // 8 de identificação + 0x1800 principal + 0x140 auxiliar

  async function identificarComMagica(porta, magica) {
    await porta.limpar();
    for (const b of magica) { await porta.escrever(bytes(b)); await espera(10); }
    await esperarAck(porta, 'à saudação');
    await porta.escrever(bytes(0x02));
    let r = [];
    for (let i = 0; i < 12; i++) {
      const b = await porta.ler(1, 1000);
      if (!b.length) break;
      r.push(b[0]);
      if (b[0] === 0xDD) break;
    }
    if (r.length !== 8 && r.length !== 12) throw new ErroRadio('Identificação estranha: ' + hex(r));
    if (r.length === 12) r = [r[0], r[3], r[5], ...r.slice(7)];
    await porta.escrever(bytes(ACK));
    await esperarAck(porta, 'entrar em programação');
    return Uint8Array.from(r);
  }

  async function identificarClassico(porta) {
    let ultimo;
    for (const m of MAGICAS) {
      try { return await identificarComMagica(porta, m); }
      catch (e) { if (!(e instanceof ErroRadio)) throw e; ultimo = e; await espera(1500); }
    }
    throw ultimo;
  }

  // primeiro: o primeiro pedido depois da identificação não vem com ACK na frente
  async function lerBloco(porta, end, tam, primeiro) {
    await porta.escrever(bytes(0x53, end >> 8, end & 0xFF, tam));
    if (!primeiro) await esperarAck(porta, 'o bloco ' + end.toString(16));
    const cab = await lerExato(porta, 4, 1500, 'o cabeçalho do bloco ' + end.toString(16));
    if (cab[0] !== 0x58 || ((cab[1] << 8) | cab[2]) !== end || cab[3] !== tam) throw new ErroRadio('Resposta trocada no bloco ' + end.toString(16) + ': ' + hex(cab));
    const d = await lerExato(porta, tam, 2000, 'o bloco ' + end.toString(16));
    await porta.escrever(bytes(ACK));
    await espera(50);
    return d;
  }

  async function baixarClassico(porta, progresso) {
    await porta.abrir(9600);
    const ident = await identificarClassico(porta);
    // a área auxiliar só responde certo depois de ler um bloco de fora dela
    await lerBloco(porta, 0x1E80, 0x40, true);
    const b1 = await lerBloco(porta, 0x1EC0, 0x40, false);
    const b2 = await lerBloco(porta, 0x1FC0, 0x40, false);
    const versao = Array.from(b1.slice(48, 62), (x) => (x >= 32 && x < 127 ? String.fromCharCode(x) : ' ')).join('').trim();
    const perdeByte = b2[15] === 0xFF;
    const img = new Uint8Array(TAM_CLASSICO);
    img.set(ident, 0);
    for (let e = 0; e < 0x1800; e += 0x40) {
      img.set(await lerBloco(porta, e, 0x40, false), 8 + e);
      progresso(Math.round(e * 95 / 0x1800));
    }
    const fim = perdeByte ? 0x1FC0 : 0x2000;
    for (let e = 0x1EC0; e < fim; e += 0x40) img.set(await lerBloco(porta, e, 0x40, false), 0x1808 + e - 0x1EC0);
    if (perdeByte) for (let e = 0x1FC0; e < 0x2000; e += 0x10) img.set(await lerBloco(porta, e, 0x10, false), 0x1808 + e - 0x1EC0);
    progresso(100);
    return { familia: 'classico', versao, ident: Array.from(ident), imagem: img };
  }

  async function enviarBlocoClassico(porta, end, dados) {
    const q = new Uint8Array(4 + dados.length);
    q.set([0x58, end >> 8, end & 0xFF, dados.length]);
    q.set(dados, 4);
    await porta.escrever(q);
    await espera(50);
    await esperarAck(porta, 'a gravação do bloco ' + end.toString(16));
  }

  const antigoBFB = (versao) => { const m = /BFB(\d{3})/.exec(versao); return !!m && Number(m[1]) < 291; };
  const tresPotencias = (versao) => ['N5R-3', 'N5R3', 'F5R3', 'BFT', 'BFP3V3 F'].some((t) => versao.includes(t));

  // Áreas que o app edita: canais, nomes, códigos, ajustes, modo frequência e limites. A calibração fica intocada.
  // Só vai para o rádio o bloco que mudou.
  const AREAS_AJUSTES = [[0x0B00, 0x0BF0], [0x0C80, 0x0CC0], [0x0E20, 0x0E80], [0x0F00, 0x0F50]]; // endereços do rádio: a imagem tem 8 bytes a mais na frente
  function blocosGravaveis(dados) {
    const l = [];
    for (let e = 0; e < 0x800; e += 0x10) l.push([e, 8 + e]);
    for (let e = 0x1000; e < 0x1800; e += 0x10) l.push([e, 8 + e]);
    for (const [ini, fim] of AREAS_AJUSTES) for (let e = ini; e < fim; e += 0x10) l.push([e, 8 + e]);
    l.push([0x1EE0, 0x1808 + 0x20]); // mensagem ao ligar
    const fimLim = antigoBFB(dados.versao) ? 0x1FE0 : 0x1FD0;
    for (let e = 0x1FC0; e < fimLim; e += 0x10) l.push([e, 0x1808 + e - 0x1EC0]);
    return l;
  }

  // ---------------------------------------------------------------- família nova (UV-5RM, 5RH, 5R Mini, 17Pro): 115200

  const envio = (...v) => [bytes(0x53, 0x45, 0x4E, 0x44, ...v), 1];
  const SEND_PADRAO = envio(0x21, 0x05, 0x0D, 0x01, 0x01, 0x01, 0x04, 0x11, 0x08, 0x05, 0x0D, 0x0D, 0x01, 0x11, 0x0F, 0x09, 0x12, 0x09, 0x10, 0x04, 0x00);
  const SEND_PLUS = envio(0x13, 0x0F, 0x0D, 0x13, 0x0E, 0x0E, 0x0E, 0x0D, 0x0A, 0x0E, 0x0E, 0x02, 0x0F, 0x08, 0x04, 0x11, 0x0C, 0x00, 0x0D, 0x0E, 0x00);
  const REGIOES = [[0x0000, 0x8040], [0x9000, 0x40], [0xA000, 0x2C0], [0xD000, 0x40]];
  const NOVOS = {
    rm: { nome: 'UV-5RM, 5RH ou 17Pro', magica: 'PROGRAMBFNORMALU', envio: SEND_PADRAO, chave: 1, canais: 1000, regioes: REGIOES },
    mini: { nome: 'UV-5R Mini', magica: 'PROGRAMCOLORPROU', envio: SEND_PADRAO, chave: 1, canais: 999, regioes: [[0x0000, 0x8040], [0x9000, 0x40], [0xA000, 0x1C0]] },
    plus: { nome: 'UV-5RM Plus', magica: 'PROGRAMBFNORMALU', envio: SEND_PLUS, chave: 13, canais: 1000, regioes: REGIOES },
  };

  const CHAVES = { 1: 'CO 7', 13: 'C SL' };
  // embaralhamento simples dos modelos novos; aplicar duas vezes devolve o original
  function embaralhar(chave, d) {
    const k = texto(CHAVES[chave]);
    return Uint8Array.from(d, (b, i) => {
      const s = k[i % 4];
      return (s !== 32 && b !== 0 && b !== 255 && b !== s && b !== (s ^ 255)) ? b ^ s : b;
    });
  }

  async function identificarNovo(porta, m) {
    await porta.limpar();
    await porta.escrever(texto(m.magica));
    await esperarAck(porta, 'à saudação');
    for (const [q, n] of [[bytes(0x46), 16], [bytes(0x4D), 15], m.envio]) {
      await porta.escrever(q);
      await lerExato(porta, n, 1500, 'a identificação');
    }
  }

  async function baixarNovo(porta, chaveModelo, progresso) {
    const m = NOVOS[chaveModelo];
    await porta.abrir(115200);
    await identificarNovo(porta, m);
    const total = m.regioes.reduce((s, r) => s + r[1], 0);
    const img = new Uint8Array(total);
    let feito = 0;
    for (const [ini, tam] of m.regioes) {
      for (let e = ini; e < ini + tam; e += 0x40) {
        await porta.escrever(bytes(0x52, e >> 8, e & 0xFF, 0x40));
        const r = await lerExato(porta, 0x44, 2000, 'o bloco ' + e.toString(16));
        img.set(embaralhar(m.chave, r.slice(4)), feito);
        feito += 0x40;
        progresso(Math.round(feito * 100 / total));
      }
    }
    return { familia: 'novo', modeloNovo: chaveModelo, versao: '', ident: [], imagem: img };
  }

  // Grava a memória inteira, como o CHIRP faz: nesta família não é seguro gravar só um pedaço.
  async function enviarNovo(porta, dados, progresso) {
    const m = NOVOS[dados.modeloNovo];
    await porta.abrir(115200);
    await identificarNovo(porta, m);
    let pos = 0;
    for (const [ini, tam] of m.regioes) {
      for (let e = ini; e < ini + tam; e += 0x40) {
        const q = new Uint8Array(0x44);
        q.set([0x57, e >> 8, e & 0xFF, 0x40]);
        q.set(embaralhar(m.chave, dados.imagem.slice(pos, pos + 0x40)), 4);
        await porta.escrever(q);
        await esperarAck(porta, 'a gravação do bloco ' + e.toString(16));
        pos += 0x40;
        progresso(Math.round(pos * 100 / dados.imagem.length));
      }
    }
  }

  // ---------------------------------------------------------------- ler e gravar o rádio

  // tipo: 'auto', 'classico', 'rm', 'mini' ou 'plus'
  async function ler(porta, tipo, progresso) {
    const p = progresso || (() => {});
    const tentativas = tipo && tipo !== 'auto' ? [tipo] : ['classico', 'rm', 'mini'];
    let ultimo;
    for (const t of tentativas) {
      try {
        const d = t === 'classico' ? await baixarClassico(porta, p) : await baixarNovo(porta, t, p);
        d.modelo = t === 'classico' ? 'UV-5R clássico ou parente' : NOVOS[t].nome;
        if (d.familia === 'novo' && ilegivel(d)) {
          throw new Invalido('Li o rádio, mas os canais vieram embaralhados. Escolha outro modelo na lista (tente UV-5RM Plus) e leia de novo.');
        }
        return d;
      } catch (e) {
        if (!(e instanceof ErroRadio) || e instanceof Invalido) throw e;
        ultimo = e;
      } finally {
        await porta.fechar();
      }
      await espera(500);
    }
    throw new ErroRadio((tentativas.length > 1 ? 'Nenhum modelo conhecido respondeu. ' : '') + ultimo.message);
  }

  const igual = (a, b) => a.length === b.length && a.every((v, i) => v === b[i]);

  // Logo depois de uma leitura o rádio pode ainda estar ocupado e ignorar a saudação: espera e insiste.
  async function insistir(fn) {
    for (let vez = 1; ; vez++) {
      await espera(3000);
      try { return await fn(); }
      catch (e) { if (vez === 3 || !(e instanceof ErroRadio) || e instanceof Invalido) throw e; }
    }
  }
  const naEtapa = (etapa, e) => (e instanceof ErroRadio ? new ErroRadio(`${etapa} ${e.message}`) : e);

  // Grava "novo" no rádio. Lê o rádio antes (é o backup do instante) e confere depois relendo.
  async function gravar(porta, novo, progresso, aoLer) {
    const p = progresso || (() => {});
    if (novo.demo) throw new ErroRadio('Este é o rádio de demonstração: não há o que gravar. Leia o seu rádio primeiro.');
    const tipo = novo.familia === 'classico' ? 'classico' : novo.modeloNovo;
    p(0, 'Lendo o rádio antes de gravar');
    const atual = await ler(porta, tipo, (n) => p(n, 'Lendo o rádio antes de gravar'));
    if (atual.familia !== novo.familia) throw new ErroRadio('O rádio ligado não é do mesmo tipo do que foi lido.');
    if (aoLer) aoLer(atual); // backup salvo ANTES de gravar qualquer byte
    let mudados = 0, enviados = 0;
    try {
      if (novo.familia === 'classico') {
        if (atual.versao !== novo.versao) throw new ErroRadio(`O rádio ligado tem outro firmware (${atual.versao}, e não ${novo.versao}). Leia o rádio de novo antes de gravar.`);
        const lista = blocosGravaveis(atual).filter(([, i]) => !igual(atual.imagem.slice(i, i + 16), novo.imagem.slice(i, i + 16)));
        mudados = lista.length;
        if (mudados) {
          p(0, 'Esperando o rádio ficar pronto para gravar');
          await insistir(async () => {
            await porta.fechar();
            await porta.abrir(9600);
            return identificarClassico(porta);
          });
          for (let k = 0; k < lista.length; k++) {
            const [end, i] = lista[k];
            await enviarBlocoClassico(porta, end, novo.imagem.slice(i, i + 16));
            enviados++;
            p(Math.round((k + 1) * 100 / mudados), 'Gravando. Não desligue o rádio');
          }
        }
      } else {
        // do "novo" só vêm os canais; os ajustes vão como estão agora no rádio
        const junto = copia(atual);
        junto.imagem.set(novo.imagem.subarray(0, quantos(novo) * 32));
        if (!igual(atual.imagem, junto.imagem)) {
          mudados = 1;
          novo = junto;
          await espera(3000);
          await enviarNovo(porta, junto, (n) => p(n, 'Gravando. Não desligue o rádio'));
        }
      }
    } catch (e) {
      throw naEtapa(enviados ? `Parei no meio da gravação, com ${enviados} blocos enviados. Desligue e ligue o rádio e grave de novo.` : 'Li o rádio, mas falhou na hora de gravar. Desligue e ligue o rádio e tente de novo.', e);
    } finally {
      await porta.fechar();
    }
    if (!mudados) return { mudou: false, anterior: atual };
    let depois;
    try { depois = await insistir(() => ler(porta, tipo, (n) => p(n, 'Conferindo o que foi gravado'))); }
    catch (e) { throw naEtapa('A gravação foi enviada, mas não consegui conferir. Desligue e ligue o rádio e leia de novo para ver se valeu.', e); }
    const difere = novo.familia === 'classico'
      ? blocosGravaveis(atual).some(([, i]) => !igual(depois.imagem.slice(i, i + 16), novo.imagem.slice(i, i + 16)))
      : !igual(depois.imagem.slice(0, 0x8000), novo.imagem.slice(0, 0x8000));
    if (difere) throw new ErroRadio('Gravei, mas a releitura veio diferente. Não desligue o app: abra o backup antes-de-gravar, em Downloads, e grave de novo.');
    return { mudou: true, anterior: atual, lido: depois };
  }

  // ---------------------------------------------------------------- canais

  const POSICAO = (d, n) => d.familia === 'classico' ? 8 + n * 16 : n * 32;
  const quantos = (d) => d.familia === 'classico' ? 128 : NOVOS[d.modeloNovo].canais;
  const tamNome = (d) => d.familia === 'classico' ? 7 : 12;

  function potencias(d) {
    if (d.familia === 'classico') return tresPotencias(d.versao) ? ['Alta', 'Média', 'Baixa'] : ['Alta', 'Baixa'];
    return d.modeloNovo === 'mini' ? ['Alta', 'Baixa'] : ['Alta', 'Baixa', 'Média'];
  }

  // faixas em MHz que o aparelho alcança (limite da peça, não da lei)
  function faixas(d) {
    if (d.familia === 'classico') return [d.ident[3] === 0x02 ? [220, 260] : [118, 176], [400, 520]].concat(d.ident[3] === 0x02 ? [[118, 176]] : []);
    return [[108, 136], [136, 174], [200, 260], [350, 390], [400, 520]];
  }
  const aviacao = (d, hz) => hz >= 108e6 && hz < 136e6;

  function lerFreq(b, i) { // BCD ao contrário, em dezenas de hertz
    let s = '';
    for (let k = 3; k >= 0; k--) s += b[i + k].toString(16).padStart(2, '0');
    return /^\d{8}$/.test(s) ? Number(s) * 10 : null;
  }
  function porFreq(b, i, hz) {
    const s = String(Math.round(hz / 10)).padStart(8, '0');
    for (let k = 0; k < 4; k++) b[i + k] = parseInt(s.substr(6 - 2 * k, 2), 16);
  }
  function lerTom(v) {
    if (v === 0 || v === 0xFFFF) return 'nenhum';
    if (v >= 0x0258) return (v / 10).toFixed(1);
    const invertido = v > 105;
    const c = DTCS[invertido ? v - 106 : v - 1];
    return c === undefined ? 'nenhum' : 'D' + String(c).padStart(3, '0') + (invertido ? 'I' : 'N');
  }
  function numTom(t) {
    if (!t || t === 'nenhum') return 0;
    const m = /^D(\d{3})([NI])$/.exec(t);
    if (!m) return Math.round(Number(t) * 10);
    return DTCS.indexOf(Number(m[1])) + 1 + (m[2] === 'I' ? 105 : 0);
  }

  function lerCanal(d, n) {
    const b = d.imagem, i = POSICAO(d, n);
    if (b[i] === 0xFF) return null;
    const rx = lerFreq(b, i);
    if (rx === null) return null;
    const semTx = [0, 0xFF].some((v) => b.slice(i + 4, i + 8).every((x) => x === v));
    const tx = semTx ? null : lerFreq(b, i + 4);
    let modoTx = 'bloqueada', desloc = 0;
    if (tx !== null) {
      if (tx === rx) modoTx = 'igual';
      else if (Math.abs(tx - rx) > 70e6) { modoTx = 'outra'; desloc = tx; }
      else { modoTx = tx > rx ? 'mais' : 'menos'; desloc = Math.abs(tx - rx); }
    }
    const iNome = d.familia === 'classico' ? 0x1008 + n * 16 : i + 20;
    let nome = '';
    for (let k = 0; k < tamNome(d); k++) {
      const c = b[iNome + k];
      nome += c === 0xFF || c === 0 || c > 126 ? ' ' : String.fromCharCode(c);
    }
    const c = {
      nome: nome.trimEnd(), rx, modoTx, desloc,
      // no rádio o tom de ouvir vem antes do tom de transmitir
      tomRx: lerTom(b[i + 8] | (b[i + 9] << 8)), tomTx: lerTom(b[i + 10] | (b[i + 11] << 8)),
      potencia: b[i + 14] & 3, varrer: !!(b[i + 15] & 0x04),
      // nas famílias o mesmo bit significa o contrário
      estreito: d.familia === 'classico' ? !(b[i + 15] & 0x40) : !!(b[i + 15] & 0x40),
    };
    if (c.potencia >= potencias(d).length) c.potencia = 0;
    return c;
  }

  // Confere o canal e devolve a mensagem do erro, ou '' se está certo.
  function conferir(d, c) {
    const dentro = (hz) => faixas(d).some(([a, z]) => hz >= a * 1e6 && hz <= z * 1e6);
    if (!Number.isFinite(c.rx) || !dentro(c.rx)) return 'A frequência de recepção está fora do que este rádio alcança: ' + faixas(d).map(([a, z]) => `${a} a ${z}`).join(', ') + ' megahertz.';
    if (c.modoTx !== 'bloqueada' && c.modoTx !== 'igual') {
      if (!(c.desloc > 0)) return 'Falta o valor da transmissão.';
      const tx = c.modoTx === 'outra' ? c.desloc : c.modoTx === 'mais' ? c.rx + c.desloc : c.rx - c.desloc;
      if (!dentro(tx)) return 'A frequência de transmissão ficou fora do que este rádio alcança.';
    }
    return '';
  }

  // canal null apaga. Bits que o app não mostra são preservados.
  function porCanal(d, n, c) {
    const b = d.imagem, i = POSICAO(d, n);
    const classico = d.familia === 'classico';
    const iNome = classico ? 0x1008 + n * 16 : i + 20;
    const tamReg = classico ? 16 : 32;
    if (!c) {
      b.fill(0xFF, i, i + tamReg);
      if (classico) b.fill(0xFF, iNome, iNome + 16);
      return;
    }
    if (b[i] === 0xFF) {
      b.fill(0, i, i + 16);
      if (!classico) b.fill(0xFF, i + 16, i + 32);
    }
    const bloqueia = c.modoTx === 'bloqueada' || aviacao(d, c.rx); // faixa de avião: nunca transmite
    porFreq(b, i, c.rx);
    if (bloqueia) b.fill(0xFF, i + 4, i + 8);
    else porFreq(b, i + 4, c.modoTx === 'igual' ? c.rx : c.modoTx === 'outra' ? c.desloc : c.modoTx === 'mais' ? c.rx + c.desloc : c.rx - c.desloc);
    const tt = numTom(c.tomTx), tr = numTom(c.tomRx);
    b[i + 8] = tr & 0xFF; b[i + 9] = tr >> 8; b[i + 10] = tt & 0xFF; b[i + 11] = tt >> 8;
    b[i + 14] = (b[i + 14] & ~3) | (c.potencia & 3);
    const largo = classico ? !c.estreito : c.estreito;
    b[i + 15] = (b[i + 15] & ~0x44) | (largo ? 0x40 : 0) | (c.varrer ? 0x04 : 0);
    let nome = String(c.nome || '').normalize('NFD').replace(/[\u0300-\u036f]/g, '').replace(/[^\x20-\x7e]/g, '');
    if (classico) nome = nome.toUpperCase();
    for (let k = 0; k < tamNome(d); k++) b[iNome + k] = k < nome.length ? nome.charCodeAt(k) : 0xFF;
  }

  // os bytes crus do canal, para mudar de lugar sem perder o que o app não mostra
  function pedacos(d, n) {
    const i = POSICAO(d, n);
    return d.familia === 'classico' ? [[i, 16], [0x1008 + n * 16, 16]] : [[i, 32]];
  }
  const tirarBruto = (d, n) => pedacos(d, n).map(([i, t]) => d.imagem.slice(i, i + t));
  const porBruto = (d, n, bruto) => pedacos(d, n).forEach(([i], k) => d.imagem.set(bruto[k], i));

  // chave errada de embaralhamento aparece como frequências que não são números
  function ilegivel(d) {
    let usados = 0, ruins = 0;
    for (let n = 0; n < quantos(d); n++) {
      if (d.imagem[n * 32] === 0xFF) continue;
      usados++;
      if (lerFreq(d.imagem, n * 32) === null) ruins++;
    }
    return ruins > usados / 2;
  }

  // ---------------------------------------------------------------- limites de transmissão (só família clássica)

  function posLimites(d) {
    const antigo = antigoBFB(d.versao);
    return antigo ? { vhf: 0x1912, uhf: 0x1922 } : { vhf: 0x1908, uhf: 0x190D };
  }
  const bcd2 = (b, i) => Number(b[i].toString(16).padStart(2, '0') + b[i + 1].toString(16).padStart(2, '0'));
  const porBcd2 = (b, i, v) => { const s = String(v).padStart(4, '0'); b[i] = parseInt(s.slice(0, 2), 16); b[i + 1] = parseInt(s.slice(2), 16); };

  function limites(d) {
    if (d.familia !== 'classico' || d.imagem.length < TAM_CLASSICO) return null;
    const r = {};
    for (const [banda, i] of Object.entries(posLimites(d))) {
      const de = bcd2(d.imagem, i + 1), ate = bcd2(d.imagem, i + 3);
      if (!(de > 0 && ate > de && ate < 1000)) return null; // formato que não reconheço: não mexo
      r[banda] = { de, ate, liga: !!d.imagem[i] };
    }
    return r;
  }
  function porLimites(d, l) {
    if (!limites(d)) throw new ErroRadio('Não reconheci os limites deste rádio, então não vou mexer neles.');
    const alcance = { vhf: d.ident[3] === 0x02 ? [220, 260] : [118, 176], uhf: [400, 520] };
    for (const [banda, i] of Object.entries(posLimites(d))) {
      const { de, ate, liga } = l[banda];
      const [min, max] = alcance[banda];
      if (!(Number.isInteger(de) && Number.isInteger(ate) && de >= min && ate <= max && de < ate)) throw new ErroRadio(`Limite de ${banda.toUpperCase()} precisa ficar entre ${min} e ${max}, em números inteiros.`);
      // abaixo de 136 MHz é aviação: o rádio escuta, mas a transmissão em VHF fica desligada
      const jaEstavaNaAviacao = bcd2(d.imagem, i + 1) < 136;
      d.imagem[i] = banda === 'vhf' && de < 136 ? 0 : (liga || (banda === 'vhf' && jaEstavaNaAviacao)) ? 1 : 0;
      porBcd2(d.imagem, i + 1, de);
      porBcd2(d.imagem, i + 3, ate);
    }
  }
  const limitesAbertos = (d) => ({ vhf: { de: d.ident[3] === 0x02 ? 220 : 130, ate: d.ident[3] === 0x02 ? 260 : 176, liga: true }, uhf: { de: 400, ate: 520, liga: true } });

  // ---------------------------------------------------------------- backup

  const paraB64 = (u) => { let s = ''; for (let i = 0; i < u.length; i += 0x8000) s += String.fromCharCode.apply(null, u.subarray(i, i + 0x8000)); return btoa(s); };
  const deB64 = (s) => Uint8Array.from(atob(s), (c) => c.charCodeAt(0));

  function backup(d) {
    return JSON.stringify({ formato: 'radio-acessivel-1', familia: d.familia, modeloNovo: d.modeloNovo, modelo: d.modelo, versao: d.versao, ident: d.ident, data: new Date().toISOString(), imagem: paraB64(d.imagem) });
  }
  function abrirBackup(s) {
    let j;
    try { j = JSON.parse(s); } catch (e) { throw new ErroRadio('Este arquivo não é um backup deste app.'); }
    if (j.formato !== 'radio-acessivel-1') throw new ErroRadio('Este arquivo não é um backup deste app.');
    const img = deB64(j.imagem);
    const esperado = j.familia === 'classico' ? TAM_CLASSICO : NOVOS[j.modeloNovo] && NOVOS[j.modeloNovo].regioes.reduce((t, r) => t + r[1], 0);
    if (img.length !== esperado) throw new ErroRadio('O backup está incompleto ou foi alterado.');
    return { familia: j.familia, modeloNovo: j.modeloNovo, modelo: j.modelo, versao: j.versao, ident: j.ident, data: j.data, imagem: img };
  }

  const copia = (d) => Object.assign({}, d, { imagem: d.imagem.slice() });

  const Radio = { TONS, DTCS, lerTom, numTom, tirarBruto, porBruto, config, ErroRadio, ler, gravar, lerCanal, porCanal, conferir, quantos, tamNome, potencias, faixas, aviacao,
    limites, porLimites, limitesAbertos, backup, abrirBackup, copia, embaralhar };
  if (typeof module !== 'undefined' && module.exports) module.exports = Radio;
  else raiz.Radio = Radio;
})(typeof window !== 'undefined' ? window : globalThis);
