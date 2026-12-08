/*
 * Celular como baralho do computador, e baralhos iguais nos dois (versão 1.23).
 * Este arquivo roda igual no celular e no Ânima para Windows (A.pc). O computador mostra um código de 9 números;
 * o celular, com esse código, se liga ao computador:
 *   - pelo Wi-Fi: o celular procura o computador na rede (A.remotoBuscar → window.remotoAchou) e conecta por TCP
 *     (A.remotoConectar → window.remotoEstado; linhas por A.remotoMandar e window.remotoChegou);
 *   - pela internet, se não achar: os dois entram na mesma sala do servidor da mesa (/api/par/SALA, WebSocket),
 *     com as mensagens cifradas por AES-GCM com uma chave tirada do código. O servidor só repassa.
 * Mensagens (JSON): ola, chamar (o computador usa o sensor e a vibração do celular), resp, aviso (o celular conta
 * as sacudidas, batidinhas e viradas), acao (botões do celular: travar, cortar, tirar), tela (o que o computador está
 * fazendo), fotografar / fotoFeita (tirar a foto de uma carta com a câmera do celular), e a sincronia:
 * manifesto, pedir, arq, recebi. Na sincronia vale o arquivo mais novo; o que foi apagado de um lado (A.remotoManifesto
 * traz os apagados) some do outro.
 */
(() => {
  const PC = !!A.pc;
  const PAPEL = PC ? 'pc' : 'celular';
  const PEDACO = 192 * 1024;
  const AVISOS = ['sacudida', 'parouDeMexer', 'batidinhas', 'virouCarta', 'virouParaBaixo'];
  const CHAMADAS = ['sacudirLigar', 'sacudirModo', 'sacudirConfig', 'sacudirDesligar', 'vibrar', 'vibrarRitmo', 'vibrarEfeito', 'vibracaoIntensidade'];
  const R = { ligado: false, via: '', nome: '', caps: {}, ws: null, wsAberto: false, chave: null, sala: '', prox: 1, esperando: new Map(), tentando: false, desligado: false, tela: '' };
  const S = { ultimo: '', fila: [], enviando: null, esperados: new Set(), recebidos: 0, enviados: 0, mudou: false, relogio: 0 };
  const so = (n) => String(n || '').replace(/\D/g, '');
  const enc = (t) => new TextEncoder().encode(t);
  const hex = (b) => Array.from(new Uint8Array(b), (x) => x.toString(16).padStart(2, '0')).join('');
  function b64(bytes) {
    let s = '';
    for (let i = 0; i < bytes.length; i += 0x8000) s += String.fromCharCode.apply(null, bytes.subarray(i, i + 0x8000));
    return btoa(s);
  }
  const deB64 = (t) => Uint8Array.from(atob(t), (c) => c.charCodeAt(0));
  async function sha(t) { return hex(await crypto.subtle.digest('SHA-256', enc(t))); }
  const nomeDoAparelho = () => (PC ? 'computador' : 'celular') + (CFG.nomeAparelho ? ' ' + CFG.nomeAparelho : '');
  const codigoBonito = (c) => so(c).replace(/(\d{3})(?=\d)/g, '$1 ');

  // ------------------------------------------------------------ transporte
  async function prepararCodigo() {
    const c = so(CFG.parCodigo);
    if (c.length < 9) { R.chave = null; R.sala = ''; return false; }
    R.sala = (await sha('anima-par:' + c)).slice(0, 40);
    const d = await crypto.subtle.digest('SHA-256', enc('anima-chave:' + c));
    R.chave = await crypto.subtle.importKey('raw', d, 'AES-GCM', false, ['encrypt', 'decrypt']);
    R.hashLan = (await sha('anima-lan:' + c)).slice(0, 32);
    if (PC && A.remotoCodigo) A.remotoCodigo(R.hashLan);
    return true;
  }
  async function cifrar(texto) {
    const iv = crypto.getRandomValues(new Uint8Array(12));
    const ct = new Uint8Array(await crypto.subtle.encrypt({ name: 'AES-GCM', iv }, R.chave, enc(texto)));
    const tudo = new Uint8Array(12 + ct.length); tudo.set(iv); tudo.set(ct, 12);
    return b64(tudo);
  }
  async function decifrar(t) {
    const b = deB64(t);
    const p = await crypto.subtle.decrypt({ name: 'AES-GCM', iv: b.subarray(0, 12) }, R.chave, b.subarray(12));
    return new TextDecoder().decode(p);
  }
  let filaWs = Promise.resolve();
  function mandar(o, via) {
    const linha = JSON.stringify(o);
    via = via || R.via;
    if (via === 'wifi') { if (A.remotoMandar) A.remotoMandar(linha); return; }
    if (R.ws && R.wsAberto && R.chave) {
      const ws = R.ws;
      filaWs = filaWs.then(() => cifrar(linha)).then((t) => { if (ws.readyState === 1) ws.send(t); }).catch(() => {});
    }
  }

  // Internet: sala do servidor da mesa. O computador fica sempre nela (com código); o celular, só se o Wi-Fi não deu.
  let esperaWs = 0, ultimoPing = 0;
  function ligarSala() {
    if (!R.sala || R.desligado) return;
    if (R.ws && R.ws.readyState <= 1) return;
    const base = (typeof SERVIDOR_MESA === 'string' ? SERVIDOR_MESA : '').replace(/^http/, 'ws');
    if (!base) return;
    let ws;
    try { ws = new WebSocket(base + '/api/par/' + R.sala + '?papel=' + PAPEL); } catch (e) { return; }
    R.ws = ws; R.wsAberto = false;
    ws.onopen = () => { R.wsAberto = true; esperaWs = 0; };
    ws.onmessage = async (ev) => {
      const t = String(ev.data);
      if (t === 'pong') return;
      if (t.charAt(0) === '{') {
        let o = {}; try { o = JSON.parse(t); } catch (e) { return; }
        if (o._par === true) mandar({ t: 'ola', papel: PAPEL, nome: nomeDoAparelho(), caps: caps() }, 'internet');
        if (o._par === false && R.via === 'internet') caiu('O ' + (PC ? 'celular' : 'computador') + ' saiu.');
        return;
      }
      try { receber(JSON.parse(await decifrar(t)), 'internet'); } catch (e) { /* mensagem com outro código */ }
    };
    ws.onclose = () => {
      if (R.ws !== ws) return;
      R.ws = null; R.wsAberto = false;
      if (R.via === 'internet') caiu('A conexão pela internet caiu.');
      if (R.desligado || !R.sala) return;
      if (!PC && R.via === 'wifi') return;
      esperaWs = Math.min(60000, (esperaWs || 2000) * 2);
      setTimeout(ligarSala, esperaWs);
    };
  }
  function fecharSala() { const ws = R.ws; R.ws = null; R.wsAberto = false; if (ws) try { ws.close(); } catch (e) { /* já fechou */ } }
  setInterval(() => {
    if (R.ws && R.wsAberto && Date.now() - ultimoPing > 25000) { ultimoPing = Date.now(); try { R.ws.send('ping'); } catch (e) { /* caiu */ } }
    if (R.ligado) mandar({ t: 'ping' });
  }, 15000);

  // Wi-Fi (celular): procura o computador; se não achar em 2,5 s, vai pela internet.
  let esperaBusca = 0;
  function procurar() {
    if (PC || R.desligado || !R.hashLan || R.ligado) return;
    R.tentando = true;
    estado('Procurando o computador no Wi-Fi...');
    if (!A.remotoBuscar) { pelaInternet(); return; }
    A.remotoBuscar();
    clearTimeout(esperaBusca);
    esperaBusca = setTimeout(() => window.remotoAchou('[]'), 2500);
  }
  window.remotoAchou = (json) => {
    clearTimeout(esperaBusca);
    if (PC || !R.tentando || R.ligado) return;
    let lista = [];
    try { lista = JSON.parse(json) || []; } catch (e) { lista = []; }
    if (!lista.length) { pelaInternet(); return; }
    const c = lista[0];
    estado('Achei o computador ' + (c.nome || '') + ' no Wi-Fi. Ligando...');
    A.remotoConectar(c.ip, Number(c.porta) || 47830, R.hashLan, nomeDoAparelho());
  };
  function pelaInternet() {
    if (R.desligado) return;
    estado('Não achei o computador no Wi-Fi. Ligando pela internet...');
    ligarSala();
    setTimeout(() => { if (!R.ligado && !R.desligado && !PC) estado('Esperando o computador. Confira se o Ânima está aberto no computador e se o código é o mesmo.'); }, 8000);
  }
  /** Do Java (celular) ou do processo principal (computador): estado da conexão pelo Wi-Fi. */
  window.remotoEstado = (qual, texto) => {
    if (qual === 'ligou') { R.via = 'wifi'; fecharSala(); mandar({ t: 'ola', papel: PAPEL, nome: nomeDoAparelho(), caps: caps() }, 'wifi'); return; }
    if (qual === 'codigo') { R.tentando = false; estado('O código não confere com o do computador. Confira o código que aparece no Ânima do computador.', true); return; }
    if (qual === 'erro') { if (!PC && !R.ligado) pelaInternet(); return; }
    if (qual === 'caiu' && R.via === 'wifi') caiu(texto || 'A conexão pelo Wi-Fi caiu.');
  };
  window.remotoChegou = (linha) => { try { receber(JSON.parse(linha), 'wifi'); } catch (e) { /* linha estranha */ } };

  function caiu(motivo) {
    const estava = R.ligado;
    R.ligado = false; R.via = '';
    S.enviando = null; S.fila = []; S.esperados.clear();
    for (const p of R.esperando.values()) p(undefined);
    R.esperando.clear();
    mostrar();
    if (estava) estado(motivo + (R.desligado ? '' : ' Tento de novo sozinho.'), true);
    if (R.desligado) return;
    if (PC) ligarSala();
    else setTimeout(() => { if (!R.ligado && !R.desligado && telaAtual === 'remoto') procurar(); }, 3000);
  }

  // ------------------------------------------------------------ mensagens
  function caps() {
    if (PC) return {};
    let ac = false, gi = false;
    try { ac = !!A.temAcelerometro(); gi = !!(A.temGiroscopio && A.temGiroscopio()); } catch (e) { /* sem sensor */ }
    return { acelerometro: ac, giroscopio: gi };
  }
  function receber(o, via) {
    if (!o || !o.t) return;
    if (o.t === 'ola') {
      if (o.papel === PAPEL) return; // dois computadores ou dois celulares com o mesmo código
      const novo = !R.ligado;
      R.ligado = true; R.via = via; R.nome = o.nome || (PC ? 'celular' : 'computador'); R.caps = o.caps || {}; R.tentando = false;
      if (!o.resposta) mandar({ t: 'ola', resposta: true, papel: PAPEL, nome: nomeDoAparelho(), caps: caps() });
      if (novo) {
        mostrar();
        const por = via === 'wifi' ? 'pelo Wi-Fi' : 'pela internet';
        estado((PC ? 'Celular ligado ' : 'Ligado ao computador ') + por + '.', true);
        if (PC) { reenviarSensor(); mandarTela(); }
        S.ultimo = '';
        setTimeout(() => mandarManifesto(true), 300);
      }
      return;
    }
    if (o.t === 'ping') return;
    if (o.t === 'tchau') { caiu(PC ? 'O celular desligou.' : 'O computador desligou.'); return; }
    if (o.t === 'chamar' && !PC) {
      let r;
      try {
        if (o.m === 'fotografar') fotografarAqui(o.a[0], o.a[1]);
        else if (CHAMADAS.includes(o.m) && A[o.m]) r = A[o.m].apply(A, o.a || []);
      } catch (e) { r = undefined; }
      if (o.i) mandar({ t: 'resp', i: o.i, r: r === undefined ? null : r });
      return;
    }
    if (o.t === 'resp') { const p = R.esperando.get(o.i); if (p) { R.esperando.delete(o.i); p(o.r); } return; }
    if (o.t === 'aviso' && PC) {
      if (AVISOS.includes(o.f) && typeof window[o.f] === 'function') { try { window[o.f].apply(window, o.a || []); } catch (e) { /* tela mudou */ } }
      return;
    }
    if (o.t === 'acao' && PC) { acaoDoCelular(o.nome); return; }
    if (o.t === 'tela' && !PC) { R.tela = o.tela; R.telaTexto = o.texto || ''; mostrar(); if (o.texto && telaAtual === 'remoto') falar(o.texto); return; }
    if (o.t === 'fotoFeita' && PC) {
      carregarBaralhos();
      if (typeof window.fotoPronta === 'function') window.fotoPronta(o.b, o.c, o.info || '', o.erro || '');
      return;
    }
    if (o.t === 'manifesto') { compararManifesto(o.m); return; }
    if (o.t === 'pedir') { for (const c of o.caminhos || []) S.fila.push({ c }); enviarProximo(); return; }
    if (o.t === 'arq') { receberPedaco(o); return; }
    if (o.t === 'recebi') { pedacoChegou(o); return; }
  }

  // ------------------------------------------------------------ o celular como baralho
  if (PC) {
    // O computador usa o sensor e a vibração do celular. A ponte do computador (pc/ponte) chama estas funções.
    let ultimoSensor = null;
    window.REMOTO = {
      ligado: () => R.ligado,
      caps: () => (R.ligado ? R.caps : {}),
      chamar(m, a) {
        if (/^sacudir/.test(m)) ultimoSensor = m === 'sacudirDesligar' ? null : { m, a };
        if (!R.ligado) return;
        mandar({ t: 'chamar', m, a });
      },
      fotografar(b, c) {
        mandar({ t: 'chamar', m: 'fotografar', a: [b, c] });
        falar('Tire a foto da carta com o celular. A foto vem para cá sozinha.', true);
      },
      nome: () => R.nome,
      via: () => R.via
    };
    function reenviarSensor() { if (ultimoSensor) mandar({ t: 'chamar', m: ultimoSensor.m, a: ultimoSensor.a }); }
    window.__reenviarSensor = reenviarSensor;
    const clicar = (...ids) => {
      for (const id of ids) { const b = $(id); if (b && !b.disabled && b.offsetParent !== null) { b.click(); return true; } }
      return false;
    };
    function acaoDoCelular(nome) {
      const ok = nome === 'travar' ? clicar('emb-parar')
        : nome === 'cortar' ? clicar('emb-cortar-mexendo', 'emb-cortar')
        : nome === 'tirar' ? clicar('m-proxima')
        : nome === 'embaralhar' ? clicar('emb-uma') : false;
      if (!ok) mandar({ t: 'tela', tela: R.telaPc, texto: 'Agora não dá: o computador está em outra tela.' });
    }
    // conta ao celular o que o computador está fazendo, para ele mostrar os botões certos
    function mandarTela() {
      const t = telaAtual;
      R.telaPc = t;
      const texto = t === 'embaralhar' ? 'O computador está embaralhando: sacuda o celular para embaralhar.'
        : t === 'mesa' ? 'O computador está na mesa: tire as cartas com o gesto do celular ou com o botão.' : '';
      if (R.ligado) mandar({ t: 'tela', tela: t, texto });
    }
    const irAntes = window.ir;
    window.ir = function () { const r = irAntes.apply(this, arguments); setTimeout(mandarTela, 50); return r; };
  } else {
    // No celular: os avisos do sensor vão para o computador enquanto a tela do baralho do computador está aberta.
    let ultimoToque = 0;
    ['pointerdown', 'click', 'touchstart'].forEach((ev) => document.addEventListener(ev, () => { ultimoToque = performance.now(); }, true));
    for (const f of AVISOS) {
      const antes = window[f];
      window[f] = function () {
        if (R.ligado && telaAtual === 'remoto') {
          // batidinhas logo depois de um toque na tela (toque duplo do TalkBack) não contam
          if ((f === 'batidinhas' || f === 'virouCarta') && performance.now() - ultimoToque < 900) return;
          mandar({ t: 'aviso', f, a: Array.from(arguments) });
          return;
        }
        if (typeof antes === 'function') return antes.apply(this, arguments);
      };
    }
  }

  // ------------------------------------------------------------ foto com a câmera do celular, para o computador
  let fotoRemota = null;
  function fotografarAqui(b, c) {
    if (!/^[a-z0-9-]{1,60}$/.test(b || '') || !/^[a-z0-9-]{1,60}$/.test(c || '')) return;
    fotoRemota = { b, c };
    falar('O computador pediu a foto de uma carta. Abrindo a câmera.', true);
    A.fotografar(b, c);
  }
  if (!PC) {
    const fotoProntaAntes = window.fotoPronta;
    window.fotoPronta = function (b, c, info, erro) {
      if (fotoRemota && fotoRemota.b === b && fotoRemota.c === c) {
        fotoRemota = null;
        if (!info) { mandar({ t: 'fotoFeita', b, c, info: '', erro: erro || 'cancelada' }); falar(erro === 'cancelada' ? 'Foto cancelada.' : 'Não consegui tirar a foto: ' + erro); return; }
        // manda a original e a pronta, depois avisa
        S.fila.push({ c: b + '/' + c + '-orig.jpg' });
        S.fila.push({ c: b + '/' + c + '.jpg', depois: () => mandar({ t: 'fotoFeita', b, c, info, erro: '' }) });
        falar('Foto tirada. Mandando para o computador.', true);
        enviarProximo();
        return;
      }
      if (typeof fotoProntaAntes === 'function') return fotoProntaAntes.apply(this, arguments);
    };
  }

  // ------------------------------------------------------------ sincronia dos baralhos
  const manifesto = () => { try { return JSON.parse(A.remotoManifesto()); } catch (e) { return { baralhos: {}, apagados: {} }; } };
  function mandarManifesto(forcar) {
    if (!R.ligado || !A.remotoManifesto) return;
    let t;
    try { t = A.remotoManifesto(); } catch (e) { return; }
    if (!forcar && t === S.ultimo) return;
    S.ultimo = t;
    mandar({ t: 'manifesto', m: JSON.parse(t) });
  }
  const maisNovo = (arqs) => Math.max(0, ...Object.values(arqs || {}).map((a) => a.m || 0));
  function compararManifesto(dele) {
    const meu = manifesto();
    const ap = Object.assign({}, meu.apagados || {});
    for (const [k, t] of Object.entries(dele.apagados || {})) if (!(ap[k] >= t)) ap[k] = t;
    if (JSON.stringify(ap) !== JSON.stringify(meu.apagados || {}) && A.remotoApagados) A.remotoApagados(JSON.stringify(ap));
    let apagou = 0;
    for (const [d, arqs] of Object.entries(meu.baralhos || {})) {
      if (ap[d] && ap[d] > maisNovo(arqs)) { A.remotoApagar(d); apagou++; continue; }
      for (const [n, a] of Object.entries(arqs)) if (ap[d + '/' + n] && ap[d + '/' + n] > a.m) { A.remotoApagar(d + '/' + n); apagou++; }
    }
    const pedir = [];
    for (const [d, arqs] of Object.entries(dele.baralhos || {})) {
      if (ap[d] && ap[d] >= maisNovo(arqs)) continue;
      const meus = (meu.baralhos || {})[d] || {};
      for (const [n, a] of Object.entries(arqs)) {
        if (ap[d + '/' + n] && ap[d + '/' + n] >= a.m) continue;
        const m = meus[n];
        const diferente = !m || (a.h ? a.h !== m.h : a.s !== m.s);
        if (!m || (diferente && a.m > m.m + 2000)) pedir.push(d + '/' + n);
      }
    }
    if (apagou) depoisDeMudar();
    if (pedir.length) {
      for (const c of pedir) S.esperados.add(c);
      S.recebidos = 0;
      sinc('Recebendo ' + pedir.length + (pedir.length === 1 ? ' arquivo' : ' arquivos') + ' de baralhos do ' + (PC ? 'celular' : 'computador') + '...');
      mandar({ t: 'pedir', caminhos: pedir });
    } else if (!S.esperados.size) sinc('Baralhos iguais nos dois. Última conferência: ' + new Date().toLocaleTimeString('pt-BR', { hour: '2-digit', minute: '2-digit' }) + '.');
  }
  function enviarProximo() {
    if (S.enviando || !R.ligado) return;
    while (S.fila.length) {
      const item = S.fila.shift();
      let info = null;
      try { info = JSON.parse(A.remotoInfo(item.c) || 'null'); } catch (e) { info = null; }
      if (!info) { if (item.depois) item.depois(); continue; }
      S.enviando = { c: item.c, off: 0, s: info.s, m: info.m, depois: item.depois };
      enviarParte();
      return;
    }
  }
  function enviarParte() {
    const e = S.enviando;
    const n = Math.min(PEDACO, e.s - e.off);
    let dados = '';
    try { dados = n > 0 ? A.remotoLer(e.c, e.off, n) : ''; } catch (x) { dados = null; }
    if (dados === null) { S.enviando = null; enviarProximo(); return; }
    e.n = n;
    mandar({ t: 'arq', c: e.c, m: e.m, off: e.off, s: e.s, b64: dados });
  }
  function pedacoChegou(o) {
    const e = S.enviando;
    if (!e || e.c !== o.c || e.off !== o.off) return;
    e.off += e.n;
    if (e.off >= e.s) {
      S.enviando = null; S.enviados++;
      if (e.depois) e.depois();
      enviarProximo();
    } else enviarParte();
  }
  function receberPedaco(o) {
    if (!/^[a-z0-9-]{1,60}\/(baralho\.json|[a-z0-9-]{1,60}\.jpg)$/.test(o.c || '')) return;
    let n = 0;
    try { n = A.remotoEscrever(o.c, o.b64 || '', o.off === 0, o.off + Math.floor((o.b64 || '').length * 3 / 4) - ((o.b64 || '').endsWith('==') ? 2 : (o.b64 || '').endsWith('=') ? 1 : 0) >= o.s, o.m); } catch (e) { n = -1; }
    mandar({ t: 'recebi', c: o.c, off: o.off });
    if (n < 0) return;
    if (o.off + n >= o.s) {
      S.esperados.delete(o.c); S.recebidos++; S.mudou = true;
      clearTimeout(S.relogio);
      S.relogio = setTimeout(() => {
        if (!S.mudou) return;
        S.mudou = false;
        depoisDeMudar();
        if (!S.esperados.size) {
          sinc('Pronto: ' + S.recebidos + (S.recebidos === 1 ? ' arquivo chegou' : ' arquivos chegaram') + ' do ' + (PC ? 'celular' : 'computador') + '. Baralhos iguais nos dois.');
          if (telaAtual === 'remoto' || telaAtual === 'baralhos') falar('Baralhos sincronizados.');
          S.ultimo = '';
          mandarManifesto(true);
        }
      }, S.esperados.size ? 2500 : 600);
    }
  }
  function depoisDeMudar() {
    carregarBaralhos();
    if (['baralhos', 'baralho', 'inicio'].includes(telaAtual) && PREPARAR[telaAtual]) { try { PREPARAR[telaAtual](); } catch (e) { /* tela mudou */ } }
  }
  // confere de tempos em tempos e logo depois de guardar um baralho
  setInterval(() => { if (R.ligado && !S.enviando && !S.esperados.size) mandarManifesto(false); }, 20000);
  const salvarAntes = window.salvarBaralho;
  if (typeof salvarAntes === 'function') {
    let espera = 0;
    window.salvarBaralho = function () {
      const r = salvarAntes.apply(this, arguments);
      clearTimeout(espera);
      espera = setTimeout(() => { if (R.ligado && !S.enviando) mandarManifesto(false); }, 3000);
      return r;
    };
  }

  // ------------------------------------------------------------ tela
  function estado(t, falarJa) { $('rm-estado').textContent = t; if (falarJa && telaAtual === 'remoto') falar(t, true); else if (falarJa && PC) falar(t); }
  function sinc(t) { $('rm-sinc').textContent = t; }
  function mostrar() {
    $('rm-cel').hidden = PC; $('rm-pc').hidden = !PC;
    if (PC) $('rm-codigo-pc').textContent = CFG.parCodigo ? 'Código para o celular: ' + codigoBonito(CFG.parCodigo) + '.' : '';
    else {
      $('rm-ligado').hidden = !R.ligado;
      $('rm-ligar').hidden = R.ligado;
      $('rm-pc-tela').textContent = R.telaTexto || 'O computador está em outra tela. Quando ele for embaralhar ou tirar cartas, o celular vira o baralho.';
      $('rm-travar').hidden = R.tela !== 'embaralhar'; $('rm-cortar').hidden = R.tela !== 'embaralhar';
      $('rm-tirar').hidden = R.tela !== 'mesa';
    }
    $('rm-sincronizar').disabled = !R.ligado;
    $('rm-desligar').hidden = !R.ligado && (PC || !R.tentando);
    const b = $('b-remoto');
    if (b) b.textContent = PC ? 'Celular como baralho e baralhos sincronizados' + (R.ligado ? ' (celular ligado)' : '') : 'Usar o celular como baralho do computador' + (R.ligado ? ' (ligado)' : '');
  }
  PREPARAR.remoto = () => {
    mostrar();
    if (!PC) {
      $('rm-codigo').value = codigoBonito(CFG.parCodigo || '');
      if (A.telaAcesa) A.telaAcesa(true);
      if (!R.ligado && so(CFG.parCodigo).length === 9) { R.desligado = false; prepararCodigo().then(procurar); }
      else if (!R.ligado) estado('Digite o código que aparece no Ânima do computador, em Celular como baralho, e toque em Ligar ao computador.');
    } else {
      if (!R.ligado) estado(R.wsAberto ? 'Esperando o celular. No celular, abra o Ânima e toque em Usar o celular como baralho do computador.' : 'Esperando o celular.');
    }
  };
  const irAntes2 = window.ir;
  window.ir = function (nome) {
    if (!PC && telaAtual === 'remoto' && nome !== 'remoto' && A.telaAcesa) A.telaAcesa(false);
    return irAntes2.apply(this, arguments);
  };
  $('b-remoto').onclick = () => ir('remoto');
  $('rm-ligar').onclick = async () => {
    const c = so($('rm-codigo').value);
    if (c.length !== 9) { falar('O código tem 9 números. Confira no computador.', true); $('rm-codigo').focus(); return; }
    const mesmo = c === so(CFG.parCodigo || '');
    if (mesmo && R.ligado) { falar('Já está ligado ao computador.', true); return; }
    if (mesmo && R.tentando) { falar('Já estou tentando ligar. Espere um pouco.', true); return; }
    if (R.tentando) { fecharSala(); if (A.remotoDesligar) A.remotoDesligar(); }
    CFG.parCodigo = c; salvarCfg();
    R.desligado = false;
    await prepararCodigo();
    procurar();
  };
  $('rm-travar').onclick = () => { mandar({ t: 'acao', nome: 'travar' }); falar('Travar.'); };
  $('rm-cortar').onclick = () => { mandar({ t: 'acao', nome: 'cortar' }); };
  $('rm-tirar').onclick = () => { mandar({ t: 'acao', nome: 'tirar' }); };
  $('rm-sincronizar').onclick = () => { S.ultimo = ''; mandarManifesto(true); sinc('Conferindo os baralhos...'); falar('Conferindo os baralhos.'); };
  $('rm-desligar').onclick = () => {
    if (PC) { mandar({ t: 'tchau' }); if (A.remotoDesligar) A.remotoDesligar(); caiu('Desligado.'); estado('Desliguei o celular. Ele pode ligar de novo com o mesmo código.', true); return; }
    R.desligado = true; R.tentando = false;
    mandar({ t: 'tchau' });
    if (A.remotoDesligar) A.remotoDesligar();
    fecharSala();
    caiu('Desligado.');
    estado('Desligado do computador.', true);
  };
  $('rm-copiar').onclick = () => { if (A.copiarTexto && A.copiarTexto(codigoBonito(CFG.parCodigo))) falar('Código copiado.'); };
  $('rm-novo').onclick = async () => {
    const ok = await perguntar('Gerar outro código? O celular vai precisar do código novo para ligar.', { sim: 'Gerar outro', nao: 'Cancelar' });
    if (!ok) return;
    novoCodigo();
    if (R.ligado) { mandar({ t: 'tchau' }); if (A.remotoDesligar) A.remotoDesligar(); caiu('Código trocado.'); }
    fecharSala();
    await prepararCodigo();
    ligarSala();
    mostrar();
    falar('Código novo: ' + codigoBonito(CFG.parCodigo) + '.', true);
  };
  function novoCodigo() {
    const b = crypto.getRandomValues(new Uint32Array(3));
    CFG.parCodigo = Array.from(b, (x) => String(x % 1000).padStart(3, '0')).join('');
    salvarCfg();
  }

  // no computador: fica esperando o celular desde que abre
  if (PC) {
    if (so(CFG.parCodigo).length !== 9) novoCodigo();
    prepararCodigo().then(ligarSala);
  }
  mostrar();
})();
