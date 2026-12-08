// Conversa com o Linear Video do celular (modo estúdio, versão 2 do protocolo da webcam).
// O PC manda "CENA-WEBCAM 2 nome\n"; o celular responde "CENA-OK 2 nome\n" (o app antigo responde "CENA-OK 1").
// Depois, tudo que vem do celular é pacote: 'C', tipo, dois bytes, tamanho (4 bytes, big-endian), dados.
//   F: quadro JPEG da câmera (giro e opções nos dois bytes) — vai para a câmera virtual e para a prévia na tela
//   J: JSON — resposta a um pedido {i, r} ou {i, erro}, ou aviso da câmera {f, s} (s = argumentos em JavaScript)
//   A, B, Z: um arquivo gravado vindo: começo {i, nome, tamanho}, pedaços, fim {i, ok, erro}
// O PC manda linhas: "R {i, m, a}" (chama o método m da câmera do celular) e "ping" a cada 2 s.
const net = require('net'), fs = require('fs'), path = require('path'), { EventEmitter } = require('events');

class Celular extends EventEmitter {
  constructor(nomePc) {
    super();
    this.nomePc = nomePc;
    this.s = null; this.versao = 0; this.nome = ''; this.ip = '';
    this.prox = 1; this.pedidos = new Map(); this.arquivos = new Map();
    this.buf = Buffer.alloc(0); this.saudou = false; this.relogio = null;
  }

  get conectado() { return !!(this.s && this.saudou); }
  get estudio() { return this.conectado && this.versao >= 2; }

  conectar(ip, porta) {
    this.desconectar(true);
    const s = net.connect({ host: ip, port: porta });
    this.s = s; this.ip = ip; this.saudou = false; this.buf = Buffer.alloc(0);
    s.setNoDelay(true);
    s.setKeepAlive(true, 3000);
    s.setTimeout(6000, () => { if (!this.saudou) s.destroy(new Error('o celular não respondeu')); });
    s.on('connect', () => s.write('CENA-WEBCAM 2 ' + this.nomePc + '\n'));
    s.on('data', d => { if (this.s === s) this.receber(d); });
    s.on('error', e => { if (this.s === s) this.motivo = e.message; });
    s.on('close', () => {
      if (this.s !== s) return;
      const estava = this.saudou;
      this.s = null; this.saudou = false;
      clearInterval(this.relogio);
      for (const p of this.pedidos.values()) p.nao(new Error('A conexão com o celular caiu.'));
      this.pedidos.clear();
      for (const a of this.arquivos.values()) { try { a.out.destroy(); fs.unlinkSync(a.tmp); } catch (e) { /* nada */ } a.nao(new Error('A conexão com o celular caiu no meio da cópia.')); }
      this.arquivos.clear();
      this.emit('caiu', { estava, motivo: this.motivo || '' });
      this.motivo = '';
    });
  }

  desconectar(calado) {
    const s = this.s;
    if (!s) return;
    if (calado) this.s = null;
    try { s.destroy(); } catch (e) { /* já foi */ }
  }

  receber(d) {
    this.buf = this.buf.length ? Buffer.concat([this.buf, d]) : d;
    if (!this.saudou) {
      const i = this.buf.indexOf(10);
      if (i < 0) { if (this.buf.length > 512) this.s.destroy(new Error('resposta estranha')); return; }
      const linha = this.buf.slice(0, i).toString('utf8').trim();
      this.buf = this.buf.slice(i + 1);
      const m = /^CENA-OK (\d+) ?(.*)$/.exec(linha);
      if (!m) { this.motivo = 'O aparelho não respondeu como o Linear Video.'; this.s.destroy(); return; }
      this.versao = +m[1]; this.nome = m[2] || 'celular'; this.saudou = true;
      this.s.setTimeout(0);
      this.relogio = setInterval(() => { if (this.s) this.s.write('ping\n'); }, 2000);
      this.emit('conectou', { nome: this.nome, ip: this.ip, versao: this.versao });
    }
    while (this.buf.length >= 8) {
      const b = this.buf;
      if (b[0] !== 0x43) { this.motivo = 'O celular mandou dados estranhos.'; this.s.destroy(); return; }
      const tam = b.readUInt32BE(4);
      if (tam > 64 << 20) { this.motivo = 'O celular mandou um pacote grande demais.'; this.s.destroy(); return; }
      if (b.length < 8 + tam) return;
      const tipo = String.fromCharCode(b[1]), dados = b.slice(8, 8 + tam);
      const inteiro = b.slice(0, 8 + tam);
      this.buf = b.slice(8 + tam);
      try { this.pacote(tipo, dados, b[2], b[3], inteiro); } catch (e) { /* pacote ruim: segue */ }
    }
  }

  pacote(tipo, dados, b2, b3, inteiro) {
    if (tipo === 'F') { this.emit('quadro', dados, b2, b3, inteiro); return; }
    if (tipo === 'B') { const a = this.arquivoAtual; if (a) { a.out.write(Buffer.from(dados)); a.feito += dados.length; if (a.andar) a.andar(a.feito, a.tamanho); } return; }
    const o = JSON.parse(dados.toString('utf8'));
    if (tipo === 'J') {
      if (o.f) { this.emit('aviso', o.f, o.s || ''); return; }
      const p = this.pedidos.get(o.i);
      if (!p) return;
      this.pedidos.delete(o.i); clearTimeout(p.t);
      if (o.erro !== undefined) p.nao(new Error(o.erro)); else p.sim(o.r);
    } else if (tipo === 'A') {
      const a = this.arquivos.get(o.i);
      if (!a) return;
      a.tamanho = o.tamanho; a.nome = o.nome; a.feito = 0;
      a.out = fs.createWriteStream(a.tmp);
      this.arquivoAtual = a;
    } else if (tipo === 'Z') {
      const a = this.arquivos.get(o.i);
      if (!a) return;
      this.arquivos.delete(o.i); this.arquivoAtual = null;
      if (!o.ok) { try { if (a.out) a.out.destroy(); fs.unlinkSync(a.tmp); } catch (e) { /* nada */ } a.nao(new Error(o.erro || 'o celular não mandou o arquivo')); return; }
      a.out.end(() => {
        try {
          if (fs.statSync(a.tmp).size !== a.tamanho) throw new Error('a cópia chegou incompleta');
          fs.renameSync(a.tmp, a.destino);
          a.sim({ caminho: a.destino, nome: a.nome, tamanho: a.tamanho });
        } catch (e) { a.nao(e); }
      });
    }
  }

  /** Chama um método da câmera do celular. Resposta: o que o método devolve. */
  chamar(m, a, espera) {
    return new Promise((sim, nao) => {
      if (!this.estudio) { nao(new Error(this.conectado ? 'O Linear Video do celular é antigo: atualize para a versão 3.0.' : 'O celular não está conectado.')); return; }
      const i = this.prox++;
      const t = setTimeout(() => { if (this.pedidos.delete(i)) nao(new Error('O celular demorou para responder.')); }, espera || 8000);
      this.pedidos.set(i, { sim, nao, t });
      this.s.write('R ' + JSON.stringify({ i, m, a: a || [] }) + '\n');
    });
  }

  /** Copia um arquivo gravado do celular para `destino`. andar(feito, total) a cada pedaço. */
  arquivo(caminho, destino, andar) {
    return new Promise((sim, nao) => {
      if (!this.estudio) { nao(new Error('O celular não está conectado.')); return; }
      const i = this.prox++;
      fs.mkdirSync(path.dirname(destino), { recursive: true });
      this.arquivos.set(i, { sim, nao, destino, tmp: destino + '.parte', andar, feito: 0 });
      this.s.write('R ' + JSON.stringify({ i, m: '_arquivo', a: [caminho] }) + '\n');
    });
  }
}

/** Lê os argumentos de uma chamada JavaScript simples ('texto', "texto", números, true/false/null, {JSON}, [JSON]) sem executar nada. */
function argumentos(s) {
  let i = 0;
  const fora = () => { while (i < s.length && /\s/.test(s[i])) i++; };
  function valor() {
    fora();
    const c = s[i];
    if (c === "'" || c === '"') return texto(c);
    if (c === '{') {
      i++; const o = {}; fora();
      if (s[i] === '}') { i++; return o; }
      while (i < s.length) {
        fora();
        let k;
        if (s[i] === '"' || s[i] === "'") k = texto(s[i]);
        else { const m = /^[A-Za-z_$][\w$]*/.exec(s.slice(i)); if (!m) throw new Error('chave'); k = m[0]; i += k.length; }
        fora(); if (s[i] !== ':') throw new Error(':'); i++;
        o[k] = valor(); fora();
        if (s[i] === ',') { i++; continue; }
        if (s[i] === '}') { i++; return o; }
        throw new Error('objeto');
      }
      throw new Error('fim');
    }
    if (c === '[') {
      i++; const a = []; fora();
      if (s[i] === ']') { i++; return a; }
      while (i < s.length) {
        a.push(valor()); fora();
        if (s[i] === ',') { i++; continue; }
        if (s[i] === ']') { i++; return a; }
        throw new Error('lista');
      }
      throw new Error('fim');
    }
    const m = /^(true|false|null|-?\d+(?:\.\d+)?(?:[eE][-+]?\d+)?)/.exec(s.slice(i));
    if (!m) throw new Error('valor');
    i += m[0].length;
    return m[0] === 'true' ? true : m[0] === 'false' ? false : m[0] === 'null' ? null : Number(m[0]);
  }
  function texto(q) {
    i++; let r = '';
    while (i < s.length && s[i] !== q) {
      if (s[i] === '\\') {
        i++; const e = s[i];
        if (e === 'n') r += '\n'; else if (e === 't') r += '\t'; else if (e === 'r') r += '\r'; else if (e === 'b') r += '\b'; else if (e === 'f') r += '\f';
        else if (e === 'u') { r += String.fromCharCode(parseInt(s.substr(i + 1, 4), 16)); i += 4; }
        else r += e;
        i++;
      } else r += s[i++];
    }
    i++;
    return r;
  }
  const lista = [];
  fora();
  while (i < s.length) { lista.push(valor()); fora(); if (s[i] === ',') i++; fora(); }
  return lista;
}

module.exports = { Celular, argumentos };
