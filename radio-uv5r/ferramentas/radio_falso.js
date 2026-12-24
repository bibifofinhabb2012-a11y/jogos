// Rádio de mentira para os testes: responde aos dois protocolos como o aparelho responderia.
// Uso direto em JS: novaPorta(tipo). Como processo (para o CHIRP): node radio_falso.js <tipo> < linhas em hexadecimal.
const Radio = require('../web/radio.js');

function memoria(tipo) {
  if (tipo === 'classico') {
    const m = new Uint8Array(0x2000).fill(0xFF);
    m.fill(0, 0x0E00, 0x1000);
    const escreve = (e, s) => m.set(Buffer.from(s, 'latin1'), e);
    escreve(0x1EC0 + 48, 'BFB297        ');
    m.set([1, 0x01, 0x36, 0x01, 0x74, 1, 0x04, 0x00, 0x04, 0x80], 0x1FC0); // VHF 136-174, UHF 400-480
    return m;
  }
  return new Uint8Array(0x10000).fill(0xFF);
}

function novoRadio(tipo, mem = memoria(tipo)) {
  let fila = [], fase = 'saudacao', magica = [], gravacoes = [];
  const chave = tipo === 'plus' ? 13 : 1;
  const saudacaoNova = tipo === 'mini' ? 'PROGRAMCOLORPROU' : 'PROGRAMBFNORMALU';

  function classico(d, baud) {
    if (baud !== 9600) return [];
    if (d.length === 1 && fase === 'saudacao') {
      magica.push(d[0]);
      if (magica.length > 7) magica.shift();
      if (magica.join(',') === '80,187,255,32,18,7,37') { fase = 'ident'; magica = []; return [6]; }
      return [];
    }
    if (fase === 'ident' && d[0] === 2) { fase = 'confirma'; return [0xAA, 0x30, 0x76, 0x04, 0x00, 0x05, 0x20, 0xDD]; }
    if (fase === 'confirma' && d[0] === 6) { fase = 'pronto'; return [6]; }
    if (d[0] === 0x53) { // ler
      const end = (d[1] << 8) | d[2], tam = d[3];
      const r = [0x58, d[1], d[2], tam, ...mem.slice(end, end + tam)];
      if (fase === 'lendo') r.unshift(6);
      fase = 'lendo';
      return r;
    }
    if (d[0] === 0x58) { const end = (d[1] << 8) | d[2]; mem.set(d.slice(4, 4 + d[3]), end); gravacoes.push(end); return [6]; }
    return []; // o ACK depois de cada bloco não tem resposta
  }

  function novo(d, baud) {
    if (baud !== 115200) return [];
    const s = String.fromCharCode(...d);
    if (s === saudacaoNova) { fase = 'pronto'; return [6]; }
    if (fase !== 'pronto') return [];
    if (d.length === 1 && d[0] === 0x46) return new Array(16).fill(1);
    if (d.length === 1 && d[0] === 0x4D) return new Array(15).fill(1);
    if (s.startsWith('SEND')) return [6];
    const end = (d[1] << 8) | d[2], tam = d[3];
    if (d[0] === 0x52) return [0x52, d[1], d[2], tam, ...Radio.embaralhar(chave, mem.slice(end, end + tam))];
    if (d[0] === 0x57) { mem.set(Radio.embaralhar(chave, Uint8Array.from(d.slice(4))), end); gravacoes.push(end); return [6]; }
    return [];
  }

  return {
    mem,
    gravacoes,
    // cada vez que o cabo abre, o aparelho esquece a conversa anterior
    reiniciar() { fase = 'saudacao'; magica = []; },
    receber: (d, baud) => (tipo === 'classico' ? classico(d, baud) : novo(d, baud)),
  };
}

function novaPorta(radio) {
  let baud = 0, fila = [];
  return {
    abrir: async (b) => { baud = b; fila = []; radio.reiniciar(); },
    escrever: async (u) => { fila.push(...radio.receber(Array.from(u), baud)); },
    ler: async (n) => Uint8Array.from(fila.splice(0, n)),
    limpar: async () => { fila = []; },
    fechar: async () => {},
    escolher: async () => {},
  };
}

module.exports = { novoRadio, novaPorta, memoria };

if (require.main === module) {
  const radio = novoRadio(process.argv[2]);
  const baud = process.argv[2] === 'classico' ? 9600 : 115200;
  require('readline').createInterface({ input: process.stdin }).on('line', (l) => {
    if (l === 'DUMP') process.stdout.write(Buffer.from(radio.mem).toString('hex') + '\n');
    else if (l.startsWith('LOAD ')) { radio.mem.set(Buffer.from(l.slice(5), 'hex')); process.stdout.write('\n'); }
    else process.stdout.write(Buffer.from(radio.receber(Array.from(Buffer.from(l, 'hex')), baud)).toString('hex') + '\n');
  });
}
