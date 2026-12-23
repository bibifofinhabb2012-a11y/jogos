// window.Android no computador: a página do Linear Video (a mesma do celular) chama estes métodos como chama
// a Ponte.java no celular. A câmera é a do celular (modo estúdio, pela rede); o resto roda aqui:
// arquivos pelo Windows, tocador, exportação e fotos com o FFmpeg e o canvas, IA pelo Gemini, voz pelo microfone do computador.
// As respostas chegam à página pelas mesmas funções (window.cameraPronta, window.exportou...), com os mesmos dados.
const { ipcRenderer } = require('electron');
const fs = require('fs'), path = require('path'), { pathToFileURL } = require('url'), crypto = require('crypto');
const M = require('./midia'), F = require('./foto'), IA = require('./ia'), B = require('./batidas');
const { Exportacao } = require('./exportar');

const INI = ipcRenderer.sendSync('pc:inicio');
M.configurar(INI);
const DADOS = INI.dados;
for (const p of ['gravacoes', 'fotos', 'audios', 'fundos']) fs.mkdirSync(path.join(DADOS, p), { recursive: true });

// ---------- utilidades ----------
const chamar = (nome, ...a) => {
  const f = window[nome];
  if (typeof f !== 'function') return;
  try { f(...a); } catch (e) { console.error(nome, e); }
};
const anunciar = t => { if (typeof window.anunciarDoAndroid === 'function') chamar('anunciarDoAndroid', t); };
const msg = e => String((e && e.message) || e);
const cel = (m, ...a) => ipcRenderer.invoke('pc:celular', m, a);
const celJa = (m, a, padrao) => ipcRenderer.sendSync('pc:celularJa', m, a, padrao);
const nada = () => {};
const AVISOS_EXTRA = {}; // avisos do celular que são só do computador (não vão para a página)
let celular = INI.celular || { conectado: false };
const estudio = () => celular.conectado && celular.versao >= 2;
const SEM_CELULAR = 'O celular não está conectado. No celular, abra o Linear Video e toque em "Usar o celular como webcam do computador". '
  + 'O computador conecta sozinho quando os dois estão no mesmo Wi-Fi. Para ver a conexão, aperte Control mais 2.';
const CELULAR_ANTIGO = 'O Linear Video do celular é antigo para o modo estúdio. Atualize o app do celular para a versão 3.0 e conecte de novo.';
const motivoSemCamera = () => (celular.conectado ? CELULAR_ANTIGO : SEM_CELULAR);
const versaoNumero = () => { const m = /(\d+)$/.exec(INI.versao || ''); return m ? +m[1] : 0; };

// ---------- quadro de imagem (dentro do #palco da página, que já é escondido do leitor de tela) ----------
let el = {};
function elementos() {
  if (el.palco && el.palco.isConnected) return el;
  const palco = document.getElementById('palco');
  if (!palco) return el;
  const css = 'position:absolute;inset:0;width:100%;height:100%;object-fit:contain;background:#000;';
  const camera = document.createElement('canvas'); camera.style.cssText = css; camera.hidden = true;
  const video = document.createElement('video'); video.style.cssText = css; video.hidden = true; video.playsInline = true; video.preload = 'auto';
  const projeto = document.createElement('video'); projeto.style.cssText = css; projeto.hidden = true; projeto.playsInline = true;
  for (const x of [camera, video, projeto]) { x.setAttribute('aria-hidden', 'true'); x.tabIndex = -1; palco.insertBefore(x, palco.firstChild); }
  el = { palco, camera, video, projeto };
  ligarTocador(video);
  ligarProjeto(projeto);
  return el;
}
let palcoQual = '';
function palco(qual) {
  const e = elementos();
  if (!e.palco) return;
  palcoQual = qual || '';
  e.camera.hidden = palcoQual !== 'camera' && palcoQual !== 'live';
  e.video.hidden = palcoQual !== 'video';
  e.projeto.hidden = palcoQual !== 'projeto';
  ipcRenderer.send('pc:previa', palcoQual === 'camera');
}
let desenhando = false;
ipcRenderer.on('pc:quadro', async (ev, jpeg, giro) => {
  const e = elementos();
  if (!e.camera || e.camera.hidden || desenhando) return;
  desenhando = true;
  try {
    const b = await createImageBitmap(new Blob([jpeg]));
    const deitado = giro % 2 === 1, w = deitado ? b.height : b.width, h = deitado ? b.width : b.height;
    if (e.camera.width !== w || e.camera.height !== h) { e.camera.width = w; e.camera.height = h; }
    const c = e.camera.getContext('2d');
    c.save(); c.translate(w / 2, h / 2); c.rotate(giro * Math.PI / 2); c.drawImage(b, -b.width / 2, -b.height / 2); c.restore();
    b.close();
  } catch (x) { /* quadro ruim */ }
  desenhando = false;
});

// ---------- tocador de clipe (como o Tocador.java: só o trecho entre início e fim, tempos contados do começo do clipe) ----------
const T = { uri: '', ini: 0, fim: 0, vol: 1, pararEm: -1, proxy: false, abrirEm: 0, avisouFim: false };
function ligarTocador(v) {
  v.addEventListener('ended', () => { if (!T.avisouFim) { T.avisouFim = true; chamar('clipeAcabou'); } });
  v.addEventListener('error', () => {
    if (!T.uri) return;
    if (!T.proxy) { T.proxy = true; copiaQueToca(T.uri).then(p => { if (p) { v.src = pathToFileURL(p).href; v.currentTime = (T.ini + T.abrirEm) / 1000; } else chamar('tocadorErro', 'o computador não conseguiu abrir esse vídeo'); }); return; }
    chamar('tocadorErro', (v.error && v.error.message) || 'o computador não conseguiu tocar esse arquivo');
  });
  setInterval(() => {
    if (v.paused || !T.uri) return;
    const pos = v.currentTime * 1000 - T.ini;
    if (T.pararEm >= 0 && pos >= T.pararEm) { T.pararEm = -1; v.pause(); chamar('trechoAcabou'); return; }
    if (T.fim > T.ini && v.currentTime * 1000 >= T.fim) { v.pause(); if (!T.avisouFim) { T.avisouFim = true; chamar('clipeAcabou'); } }
  }, 30);
}
/** Vídeo que o Chromium não toca (HEVC sem suporte, por exemplo): uma cópia leve em H.264, só para ouvir e ver aqui. */
const copias = {};
async function copiaQueToca(uri) {
  const orig = M.caminho(uri);
  if (copias[orig]) return copias[orig];
  const saida = path.join(INI.temp, 'toca-' + crypto.createHash('md5').update(orig).digest('hex').slice(0, 12) + '.mp4');
  if (!fs.existsSync(saida)) {
    anunciar('Preparando este vídeo para tocar no computador…');
    const r = await M.rodar(['-v', 'error', '-i', orig, '-vf', "scale='min(1280,iw)':-2", '-c:v', 'libx264', '-preset', 'ultrafast', '-crf', '26', '-c:a', 'aac', saida]);
    if (r.codigo !== 0) return '';
  }
  copias[orig] = saida;
  return saida;
}
function abrirTocador(uri, ini, fim, volume) {
  const v = elementos().video;
  if (!v) return;
  Object.assign(T, { uri, ini: Math.max(0, ini || 0), fim: fim || 0, vol: volume, pararEm: -1, proxy: false, abrirEm: 0, avisouFim: false });
  const orig = M.caminho(uri);
  const src = pathToFileURL(copias[orig] || orig).href;
  if (v.src !== src) v.src = src;
  v.volume = Math.max(0, Math.min(1, volume));
  const posicionar = () => { try { v.currentTime = T.ini / 1000; } catch (e) { /* ainda não */ } };
  if (v.readyState >= 1) posicionar(); else v.addEventListener('loadedmetadata', posicionar, { once: true });
  v.pause();
}
function tocadorPosicao() { const v = el.video; return v && T.uri ? Math.max(0, v.currentTime * 1000 - T.ini) : 0; }

// ---------- o projeto inteiro na tela: uma prévia leve feita pelo FFmpeg ----------
let previa = null, previaArq = '';
function ligarProjeto(v) {
  v.addEventListener('play', () => chamar('projetoTocando', true));
  v.addEventListener('pause', () => chamar('projetoTocando', false));
  v.addEventListener('ended', () => chamar('projetoAcabou'));
  v.addEventListener('timeupdate', () => { if (!v.paused) chamar('projetoPosicao', v.currentTime * 1000); });
  v.addEventListener('error', () => { if (v.getAttribute('src')) chamar('projetoErro', 'o computador não tocou a prévia'); });
}
async function tocarProjeto(pedido) {
  pararProjeto();
  const v = elementos().projeto;
  let p;
  try { p = JSON.parse(pedido); } catch (e) { chamar('projetoErro', 'pedido estranho'); return; }
  const exp = previa = new Exportacao(p, { maxLado: 720, preset: 'ultrafast', crf: 30, recorte: recortePara(p, 'previa') });
  const arq = path.join(INI.temp, 'previa-' + Date.now() + '.mp4');
  let falado = 0;
  setTimeout(() => { if (previa === exp && !previaArq) anunciar('Preparando a prévia do projeto inteiro. Eu aviso o andamento.'); }, 2500);
  try {
    await exp.fazer(arq, pct => { if (pct - falado >= 25 && pct < 100) { falado = pct; anunciar('Prévia: ' + pct + ' por cento.'); } });
  } catch (e) {
    try { fs.unlinkSync(arq); } catch (x) { /* nada */ }
    if (previa === exp && msg(e) !== 'Cancelado.') { previa = null; chamar('projetoErro', msg(e)); }
    return;
  }
  if (previa !== exp) { try { fs.unlinkSync(arq); } catch (x) { /* nada */ } return; }
  previaArq = arq;
  v.src = pathToFileURL(arq).href;
  if (p.inicio > 0) v.currentTime = p.inicio / 1000;   // tocar a partir da agulha
  v.play().catch(e => chamar('projetoErro', msg(e)));
}
function pararProjeto() {
  if (previa) { previa.cancelar(); previa = null; }
  const v = el.projeto;
  if (v) { v.pause(); v.removeAttribute('src'); v.load(); }
  if (previaArq) { const a = previaArq; previaArq = ''; setTimeout(() => { try { fs.unlinkSync(a); } catch (e) { /* nada */ } }, 500); }
}

// ---------- efeitos do clipe na imagem do tocador (aproximação com CSS: cor, brilho, contraste, zoom) ----------
function efeitosPrevia(pedido) {
  const v = elementos().video;
  if (!v) return;
  let f = '', z = 1;
  try {
    const ef = pedido ? (JSON.parse(pedido).clipe || {}).efeitos || {} : {};
    f = ({ pb: 'grayscale(1)', sepia: 'sepia(1)', quente: 'sepia(0.25) saturate(1.2)', frio: 'hue-rotate(15deg) saturate(0.9)', vivo: 'saturate(1.4)', suave: 'saturate(0.6)', noite: 'brightness(0.8) hue-rotate(20deg)' })[ef.filtro] || '';
    if (ef.brilho) f += ` brightness(${1 + ef.brilho / 100})`;
    if (ef.contraste) f += ` contrast(${1 + ef.contraste / 100})`;
    z = Math.max(1, (ef.zoom || 100) / 100);
  } catch (e) { /* sem efeitos */ }
  v.style.filter = f.trim();
  v.style.transform = z > 1.01 ? `scale(${z})` : '';
}

// ---------- som sozinho: tocar com a posição exata, gravar a voz ----------
let audio = null;
function tocarAudio(uri, desde, volume) {
  pararAudio();
  try {
    const a = new Audio(pathToFileURL(M.caminho(uri)).href);
    a.volume = Math.max(0, Math.min(1, volume));
    a.addEventListener('ended', () => chamar('audioAcabou'));
    a.addEventListener('loadedmetadata', () => { if (desde > 0) a.currentTime = desde / 1000; a.play().catch(nada); }, { once: true });
    a.addEventListener('error', () => anunciar('Não consegui tocar esse áudio no computador.'));
    audio = a;
    return '';
  } catch (e) { return 'Não consegui tocar: ' + msg(e); }
}
function pararAudio() { if (audio) { audio.pause(); audio.removeAttribute('src'); audio.load(); audio = null; } }

const V = { rec: null, fluxo: null, partes: [], comecou: 0, pausadoEm: 0, pausado: 0, pico: 0, medidor: 0, ctx: null };
async function gravarVozAgora() {
  try {
    const fluxo = await navigator.mediaDevices.getUserMedia({ audio: { echoCancellation: false, noiseSuppression: true, autoGainControl: true, channelCount: 1 } });
    V.fluxo = fluxo; V.partes = []; V.pico = 0;
    const rec = new MediaRecorder(fluxo, { mimeType: 'audio/webm;codecs=opus', audioBitsPerSecond: 160000 });
    rec.ondataavailable = e => { if (e.data && e.data.size) V.partes.push(e.data); };
    rec.start(500);
    V.rec = rec; V.comecou = Date.now(); V.pausadoEm = 0; V.pausado = 0;
    V.ctx = new AudioContext();
    const an = V.ctx.createAnalyser(); an.fftSize = 2048;
    V.ctx.createMediaStreamSource(fluxo).connect(an);
    const buf = new Float32Array(an.fftSize);
    V.medidor = setInterval(() => {
      an.getFloatTimeDomainData(buf);
      let m = 0; for (const x of buf) m = Math.max(m, Math.abs(x));
      const n = Math.round(Math.min(1, m) * 100);
      V.pico = Math.max(V.pico, n);
      if (!V.pausadoEm) chamar('nivelVoz', n);
    }, 250);
  } catch (e) {
    soltarVoz();
    chamar('vozGravada', JSON.stringify({ erro: 'Não consegui usar o microfone do computador: ' + msg(e) + '. Confira em Configurações do Windows, Privacidade, Microfone.' }));
  }
}
function soltarVoz() {
  clearInterval(V.medidor);
  if (V.fluxo) V.fluxo.getTracks().forEach(t => t.stop());
  if (V.ctx) V.ctx.close().catch(nada);
  V.fluxo = null; V.ctx = null;
}
function pararVoz(guardar) {
  const rec = V.rec;
  V.rec = null;
  if (!rec) return;
  rec.onstop = async () => {
    soltarVoz();
    if (!guardar) return;
    try {
      const webm = Buffer.from(await new Blob(V.partes, { type: 'audio/webm' }).arrayBuffer());
      if (webm.length < 1000) throw new Error('a gravação ficou vazia');
      const tmp = path.join(INI.temp, 'voz-' + Date.now() + '.webm');
      fs.writeFileSync(tmp, webm);
      const f = path.join(DADOS, 'audios', 'voz-' + Date.now() + '.m4a');
      const r = await M.rodar(['-v', 'error', '-i', tmp, '-c:a', 'aac', '-b:a', '160k', '-ar', '48000', f]);
      try { fs.unlinkSync(tmp); } catch (e) { /* nada */ }
      if (r.codigo !== 0) throw new Error(r.erro);
      const o = { caminho: f, nome: path.basename(f), duracao: M.duracao(f), pico: V.pico };
      try { fs.mkdirSync(INI.musica, { recursive: true }); const g = M.nomeLivre(INI.musica, o.nome.replace(/\.m4a$/, ''), '.m4a'); fs.copyFileSync(f, g); o.galeria = g; } catch (e) { o.avisoGaleria = msg(e); }
      chamar('vozGravada', JSON.stringify(o));
    } catch (e) { chamar('vozGravada', JSON.stringify({ erro: 'Não consegui guardar a gravação: ' + msg(e) })); }
  };
  try { rec.stop(); } catch (e) { soltarVoz(); }
}

// ---------- arquivos do computador ----------
const EXT = { video: ['mp4', 'mov', 'm4v', 'mkv', 'webm', 'avi', '3gp', 'wmv', 'mts'], foto: ['jpg', 'jpeg', 'png', 'webp', 'heic', 'heif', 'bmp', 'gif'], audio: ['mp3', 'm4a', 'aac', 'wav', 'ogg', 'opus', 'flac', 'wma', 'webm'] };
const ehImagem = p => EXT.foto.includes(path.extname(p).slice(1).toLowerCase());
const ESCOLHA = {
  video: { titulo: 'Escolher vídeos', varios: true, tipos: [['Vídeos', EXT.video]] },
  foto: { titulo: 'Escolher uma foto', tipos: [['Fotos', EXT.foto]] },
  montagem: { titulo: 'Escolher fotos e vídeos', varios: true, tipos: [['Fotos e vídeos', EXT.foto.concat(EXT.video)]] },
  slides: { titulo: 'Escolher as fotos, na ordem', varios: true, tipos: [['Fotos', EXT.foto]] },
  somDoVideo: { titulo: 'Escolher o vídeo para tirar o som', tipos: [['Vídeos', EXT.video]] },
  audio: { titulo: 'Escolher um áudio', tipos: [['Áudios', EXT.audio]] },
  fundo: { titulo: 'Escolher o fundo: foto ou vídeo', tipos: [['Fotos e vídeos', EXT.foto.concat(EXT.video)]] },
  musica: { titulo: 'Escolher a música', tipos: [['Músicas e áudios', EXT.audio.concat(EXT.video)]] }
};
async function escolher(tipo) {
  const e = ESCOLHA[tipo] || ESCOLHA.musica;
  let lista = [];
  try {
    const caminhos = await ipcRenderer.invoke('pc:escolher', {
      title: e.titulo, properties: ['openFile'].concat(e.varios ? ['multiSelections'] : []),
      filters: e.tipos.map(([name, extensions]) => ({ name, extensions })).concat([{ name: 'Todos os arquivos', extensions: ['*'] }])
    });
    for (const c of caminhos) {
      try {
        let o;
        if (ehImagem(c)) { const [w, h] = await F.tamanho(c); o = { imagem: true, largura: w, altura: h }; }
        else o = M.info(c);
        o.uri = c; o.nome = path.basename(c);
        lista.push(o);
      } catch (x) { anunciar('Não consegui abrir ' + path.basename(c) + ': ' + msg(x)); }
    }
  } catch (x) { lista = []; }
  chamar('arquivosEscolhidos', tipo, JSON.stringify(lista));
}

// ---------- o que vem da câmera do celular ----------
let gravandoNoCelular = false, tempoCache = 0, relogioTempo = 0, ultimaCamera = null, ultimaLive = null;
function acompanharTempo(sim) {
  clearInterval(relogioTempo);
  if (!sim) return;
  relogioTempo = setInterval(() => { cel('tempoGravado').then(t => { tempoCache = +t || 0; }, nada); }, 400);
}
async function copiarDoCelular(caminho, pasta, aviso) {
  const destino = M.nomeLivre(path.join(DADOS, pasta), path.basename(caminho).replace(/\.[^.]+$/, ''), path.extname(caminho) || '.mp4');
  const id = 'c' + Date.now();
  let falado = 0, inicio = Date.now();
  const andar = (ev, qual, feito, total) => {
    if (qual !== id || !total) return;
    const pct = Math.floor(100 * feito / total);
    if (Date.now() - inicio > 3000 && pct - falado >= 25 && pct < 100) { falado = pct; anunciar(aviso + ': ' + pct + ' por cento.'); }
  };
  ipcRenderer.on('pc:arquivoAndar', andar);
  try { return (await ipcRenderer.invoke('pc:arquivo', caminho, destino, id)).caminho; }
  finally { ipcRenderer.removeListener('pc:arquivoAndar', andar); }
}
const AVISOS = {
  async gravacaoTerminou(json) {
    gravandoNoCelular = false; acompanharTempo(false);
    let o; try { o = JSON.parse(json); } catch (e) { o = {}; }
    if (!o.uri) { chamar('gravacaoTerminou', json); return; }
    anunciar('Copiando a gravação do celular para o computador…');
    try {
      const local = await copiarDoCelular(o.uri, 'gravacoes', 'Copiando a gravação');
      cel('apagarGravacao', o.uri).catch(nada); // o computador já tem a cópia: libera espaço no celular
      o.uri = local; o.nome = path.basename(local);
      chamar('gravacaoTerminou', JSON.stringify(o));
    } catch (e) {
      chamar('gravacaoTerminou', JSON.stringify({ erro: 'Gravou, mas não consegui copiar o vídeo do celular: ' + msg(e) + '. O vídeo continua no celular, no Linear Video.' }));
    }
  },
  async fotoTirada(json) {
    let o; try { o = JSON.parse(json); } catch (e) { o = {}; }
    if (!o.caminho) { chamar('fotoTirada', json); return; }
    try {
      const local = await copiarDoCelular(o.caminho, 'fotos', 'Copiando a foto');
      cel('apagarGravacao', o.caminho).catch(nada);
      o.caminho = local; o.nome = path.basename(local);
      try { fs.mkdirSync(INI.fotos, { recursive: true }); const g = M.nomeLivre(INI.fotos, o.nome.replace(/\.jpe?g$/i, ''), '.jpg'); fs.copyFileSync(local, g); o.galeria = g; } catch (e) { o.galeria = ''; }
      chamar('fotoTirada', JSON.stringify(o));
    } catch (e) { chamar('fotoTirada', JSON.stringify({ erro: 'A foto foi tirada, mas não consegui copiar do celular: ' + msg(e) })); }
  },
  async aoVivoTerminou(o) {
    if (o && o.uri) {
      anunciar('Copiando a cópia da live do celular para o computador…');
      try { const local = await copiarDoCelular(o.uri, 'gravacoes', 'Copiando a live'); cel('apagarGravacao', o.uri).catch(nada); o.uri = local; o.nome = path.basename(local); }
      catch (e) { delete o.uri; anunciar('Não consegui copiar a cópia da live: ' + msg(e) + '. Ela continua no celular.'); }
    }
    chamar('aoVivoTerminou', o || {});
  },
  gravacaoComecou() { gravandoNoCelular = true; tempoCache = 0; acompanharTempo(true); chamar('gravacaoComecou'); }
};
ipcRenderer.on('pc:aviso', (ev, f, a) => { if (AVISOS[f]) AVISOS[f](...a); else if (AVISOS_EXTRA[f]) AVISOS_EXTRA[f](...a); else chamar(f, ...a); });
ipcRenderer.on('aviso', (ev, t) => anunciar(t));
ipcRenderer.on('pc:celular', (ev, s) => {
  const antes = estudio();
  celular = s;
  if (!s.conectado) {
    if (gravandoNoCelular) { gravandoNoCelular = false; acompanharTempo(false); chamar('gravacaoTerminou', JSON.stringify({ erro: 'A conexão com o celular caiu durante a gravação. O vídeo ficou guardado no celular, no Linear Video.' })); }
    if (antes) chamar('cameraPronta', 'A conexão com o celular caiu. Quando ele voltar, a câmera abre de novo.');
    return;
  }
  // voltou: se a página estava esperando a câmera, abre de novo
  const telaGravar = document.getElementById('tela-gravar');
  if (estudio() && ultimaCamera && telaGravar && !telaGravar.hidden) {
    if (ultimaCamera.config) cel('configurarCamera', ultimaCamera.config).catch(nada);
    cel('abrirCamera', ultimaCamera.frente, ultimaCamera.qualidade).catch(e => chamar('cameraPronta', msg(e)));
  }
});

// ---------- vibração vira um toque grave no computador (o celular está parado no tripé) ----------
let somCtx = null;
function vibrar(padrao) {
  try {
    const p = String(padrao).split(',').map(x => +x.trim() || 0);
    if (!somCtx) somCtx = new AudioContext();
    let t = somCtx.currentTime + 0.02;
    p.forEach((ms, i) => {
      if (i % 2 === 1 && ms > 0) {
        const o = somCtx.createOscillator(), g = somCtx.createGain();
        o.type = 'sine'; o.frequency.value = 150;
        g.gain.setValueAtTime(0, t); g.gain.linearRampToValueAtTime(0.25, t + 0.01); g.gain.setValueAtTime(0.25, t + ms / 1000 - 0.01); g.gain.linearRampToValueAtTime(0, t + ms / 1000);
        o.connect(g).connect(somCtx.destination); o.start(t); o.stop(t + ms / 1000 + 0.02);
      }
      t += ms / 1000;
    });
  } catch (e) { /* sem som */ }
}

// ---------- recorte da pessoa e máscaras: no computador (padrão) ou no celular (computadores mais fracos) ----------
const R = require('./recorte');
const ONDE = 'pcProcessar';
const ondeProcessar = () => (localStorage.getItem(ONDE) === 'celular' ? 'celular' : 'computador');
let andarCelular = null;
AVISOS_EXTRA.estudioAndar = pct => { if (andarCelular) andarCelular(Math.max(0, Math.min(100, +pct || 0)) / 100); };

/** A função de recorte que a Exportacao chama para cada clipe com fundo ou máscara, ou null se o projeto não precisa. */
function recortePara(p, qual) {
  if (!(p.clipes || []).some(c => R.precisa(p, c))) return null;
  let onde = ondeProcessar();
  if (onde === 'celular' && !estudio()) {
    anunciar((qual === 'previa' ? 'Prévia: ' : '') + 'o celular não está conectado, então o fundo e as máscaras vão ser feitos no computador.');
    onde = 'computador';
  }
  if (qual !== 'previa') anunciar(onde === 'celular'
    ? 'O celular vai fazer o recorte da pessoa e as máscaras, clipe por clipe, e devolver para o computador. Deixe o Linear Video aberto no celular.'
    : 'O computador vai recortar a pessoa e pôr as máscaras quadro a quadro: demora mais que um vídeo comum.');
  return onde === 'celular' ? (c, o) => recorteNoCelular(p, c, o) : (c, o) => R.processarClipe(p, c, o);
}

/** Manda um arquivo do computador para o celular em pedaços. Devolve o caminho lá. */
async function mandarAoCelular(arq, nome, andar) {
  const tam = fs.statSync(arq).size, PEDACO = 192 * 1024;
  const fd = fs.openSync(arq, 'r');
  try {
    let feito = 0, caminho = '';
    const b = Buffer.alloc(PEDACO);
    do {
      const n = fs.readSync(fd, b, 0, PEDACO, feito);
      caminho = await cel('_receber', nome, b.subarray(0, n).toString('base64'), feito === 0, feito + n >= tam);
      feito += n;
      if (andar) andar(tam ? feito / tam : 1);
    } while (feito < tam);
    return caminho;
  } finally { fs.closeSync(fd); }
}

/** O mesmo clipe, feito pelo Exportador do celular (ML Kit), com o fundo e a máscara. */
async function recorteNoCelular(p, c, o) {
  const pasta = o.pasta, nome = o.nome || 'clipe';
  const ef = c.efeitos || {};
  const parte = (de, ate) => f => { if (o.andar) o.andar(de + (ate - de) * f); };
  const [w, h] = R.tamanhoDe(c, Math.min(1920, o.maxLado || 1920));
  const dur = Math.max(1, (c.fim || 0) - (c.ini || 0));
  const rodar = async args => { const r = await M.rodar(args, { guardar: o.guardar }); if (r.codigo !== 0) throw new Error(r.erro || 'o FFmpeg parou'); };
  // 1. só o trecho usado, no tamanho de trabalho (menos coisa para passar pelo Wi-Fi)
  const envio = path.join(pasta, nome + '-envio' + (c.imagem ? '.jpg' : '.mp4'));
  if (c.imagem) await rodar(['-v', 'error', '-i', M.caminho(c.uri), '-frames:v', '1', '-vf', `scale=${w}:${h}`, '-q:v', '2', envio]);
  else await rodar(['-v', 'error', '-ss', ((c.ini || 0) / 1000).toFixed(3), '-t', (dur / 1000).toFixed(3), '-i', M.caminho(c.uri), '-an', '-vf', `scale=${w}:${h}`,
    '-c:v', 'libx264', '-preset', 'veryfast', '-crf', '17', '-pix_fmt', 'yuv420p', envio]);
  const tipo = R.tipoDoFundo(p, c);
  let fundo = { tipo: 'nenhum' }, envioFundo = '';
  if (tipo === 'cor' || tipo === 'desfocar') fundo = { tipo, cor: p.fundo.cor };
  else if (tipo === 'imagem' && p.fundo.arquivo) {
    envioFundo = path.join(pasta, nome + '-fundo.jpg');
    await rodar(['-v', 'error', '-i', M.caminho(p.fundo.arquivo), '-frames:v', '1', '-vf', "scale='min(1920,iw)':-2", '-q:v', '2', envioFundo]);
    fundo = { tipo };
  } else if (tipo === 'video' && p.fundo.arquivo) {
    // o pedaço do vídeo de fundo que fica atrás deste clipe (o vídeo de fundo continua de um clipe para o outro)
    let d = 0; try { d = M.info(p.fundo.arquivo).duracao / 1000; } catch (e) { d = 0; }
    const desde = d > 0.5 ? (o.inicioSeg || 0) % d : 0;
    envioFundo = path.join(pasta, nome + '-fundo.mp4');
    await rodar(['-v', 'error', '-stream_loop', '-1', '-ss', desde.toFixed(3), '-i', M.caminho(p.fundo.arquivo), '-t', (dur / 1000 + 0.5).toFixed(3), '-an',
      '-vf', "scale='min(1280,iw)':-2", '-c:v', 'libx264', '-preset', 'veryfast', '-crf', '20', '-pix_fmt', 'yuv420p', envioFundo]);
    fundo = { tipo };
  }
  if (o.cancelado && o.cancelado()) throw new Error('Cancelado.');
  // 2. manda ao celular
  const noCelular = await mandarAoCelular(envio, nome + path.extname(envio), parte(0, envioFundo ? 0.2 : 0.3));
  if (envioFundo) fundo.arquivo = await mandarAoCelular(envioFundo, nome + '-fundo' + path.extname(envioFundo), parte(0.2, 0.3));
  if (o.cancelado && o.cancelado()) throw new Error('Cancelado.');
  // 3. o celular faz (um projeto de um clipe só: o vídeo volta no mesmo tamanho)
  const pedido = {
    nome, formato: 'original', altura: Math.min(w, h), fundo,
    clipes: [{ uri: noCelular, ini: 0, fim: c.imagem ? 600 : dur, largura: w, altura: h, imagem: !!c.imagem, movimento: 'nenhum', volume: 0,
      efeitos: { mascara: ef.mascara || 'nenhuma', acessorio: ef.acessorio || 'nenhum' } }]
  };
  andarCelular = parte(0.3, 0.85);
  let pronto;
  try { pronto = await cel('_processar', JSON.stringify(pedido)); } finally { andarCelular = null; }
  // 4. traz de volta e apaga lá
  const volta = path.join(pasta, nome + '-celular.mp4');
  const id = 'r' + Date.now();
  const andarVolta = (ev, qual, feito, total) => { if (qual === id && total) parte(0.85, 1)(feito / total); };
  ipcRenderer.on('pc:arquivoAndar', andarVolta);
  try { await ipcRenderer.invoke('pc:arquivo', pronto, volta, id); }
  finally { ipcRenderer.removeListener('pc:arquivoAndar', andarVolta); cel('_limpar').catch(nada); }
  if (c.imagem) {
    const png = path.join(pasta, nome + '.png');
    await rodar(['-v', 'error', '-ss', '0.3', '-i', volta, '-frames:v', '1', png]);
    return { video: png, mascara: '', imagem: true, transparente: false, largura: w, altura: h };
  }
  return { video: volta, mascara: '', imagem: false, transparente: false, largura: w, altura: h };
}

/** Na tela de exportar: onde fazer o fundo e as máscaras (só no computador; o celular faz sempre sozinho). */
function escolhaDoRecorte() {
  const botao = document.getElementById('b-comecar-export');
  if (!botao || document.getElementById('ex-onde')) return;
  const rot = document.createElement('label');
  rot.htmlFor = 'ex-onde';
  rot.textContent = 'Recorte da pessoa no fundo e máscaras no rosto';
  const sel = document.createElement('select');
  sel.id = 'ex-onde';
  sel.innerHTML = '<option value="computador">Fazer no computador (padrão, mais rápido num computador bom)</option>'
    + '<option value="celular">Fazer no celular conectado (para computadores mais fracos; passa cada clipe pelo Wi-Fi)</option>';
  sel.value = ondeProcessar();
  sel.addEventListener('change', () => { localStorage.setItem(ONDE, sel.value); anunciar(sel.value === 'celular' ? 'O celular vai fazer o fundo e as máscaras.' : 'O computador vai fazer o fundo e as máscaras.'); });
  const ajuda = document.createElement('p');
  ajuda.className = 'ajuda';
  ajuda.textContent = 'Só vale para clipes com fundo trocado ou com máscara e acessório. No celular, ele precisa estar conectado, com o Linear Video aberto.';
  botao.before(rot, sel, ajuda);
}
document.addEventListener('DOMContentLoaded', escolhaDoRecorte);

// ---------- exportação ----------
let exportacao = null;
async function exportar(json) {
  if (exportacao) { chamar('exportErro', 'Já tem uma exportação em andamento.'); return; }
  let p;
  try { p = JSON.parse(json); } catch (e) { chamar('exportErro', 'Não consegui começar: pedido estranho.'); return; }
  const exp = exportacao = new Exportacao(p, { preset: 'veryfast', crf: 20, recorte: recortePara(p, 'exportar') });
  const saida = M.nomeLivre(INI.videos, p.nome || 'video', '.mp4');
  const tmp = path.join(INI.temp, 'exportando-' + Date.now() + '.mp4');
  let ultimo = -1;
  try {
    const r = await exp.fazer(tmp, pct => { if (pct !== ultimo) { ultimo = pct; chamar('exportando', pct); } });
    fs.renameSync(tmp, saida);
    exportacao = null;
    chamar('exportou', JSON.stringify({ uri: saida, nome: path.basename(saida), duracao: r.duracao, bytes: fs.statSync(saida).size }));
  } catch (e) {
    exportacao = null;
    try { fs.unlinkSync(tmp); } catch (x) { /* nada */ }
    if (msg(e) !== 'Cancelado.') chamar('exportErro', 'A exportação falhou: ' + msg(e));
  }
}

// ---------- atualização do programa (downloads/cena-falada-pc.json do repositório público) ----------
const AT = { ultima: null, arquivo: path.join(INI.temp, 'LinearVideo-instalar.exe') };
const ENDERECO_AT = 'https://raw.githubusercontent.com/bibifofinhabb2012-a11y/jogos/main/downloads/cena-falada-pc.json';
async function atualizacaoVerificar() {
  try {
    const r = await IA.pedir(ENDERECO_AT + '?t=' + Date.now(), { espera: 20000 });
    if (r.cod >= 400) throw new Error('o servidor respondeu ' + r.cod);
    const j = JSON.parse(r.corpo);
    j.instalada = versaoNumero(); j.redeLivre = true; j.semPerguntar = true; j.podeInstalar = INI.plataforma === 'win32' && INI.empacotado;
    j.baixada = fs.existsSync(AT.arquivo) && localStorage.getItem('pcBaixada') === String(j.versionCode);
    AT.ultima = j;
    chamar('atualizacaoVerificada', JSON.stringify(j), '');
  } catch (e) { chamar('atualizacaoVerificada', '', msg(e)); }
}
async function atualizacaoBaixar() {
  const j = AT.ultima;
  if (!j || !j.url) { chamar('atualizacaoBaixada', false, 'não sei de onde baixar'); return; }
  try {
    let ultimo = 0;
    const r = await IA.pedir(j.url, { arquivo: AT.arquivo + '.parte', espera: 120000, max: 1 << 30, andar: (f, t) => { const p = t ? Math.floor(100 * f / t) : 0; if (p - ultimo >= 10) { ultimo = p; chamar('atualizacaoProgresso', p); } } });
    if (r.cod >= 400) throw new Error('o servidor respondeu ' + r.cod);
    const h = crypto.createHash('sha256').update(fs.readFileSync(AT.arquivo + '.parte')).digest('hex');
    if (j.sha256 && h !== j.sha256) throw new Error('o arquivo baixado não confere (pode ter vindo pela metade). Tente de novo.');
    fs.renameSync(AT.arquivo + '.parte', AT.arquivo);
    localStorage.setItem('pcBaixada', String(j.versionCode));
    chamar('atualizacaoBaixada', true, '');
  } catch (e) { try { fs.unlinkSync(AT.arquivo + '.parte'); } catch (x) { /* nada */ } chamar('atualizacaoBaixada', false, msg(e)); }
}
function atualizacaoInstalar() {
  if (!fs.existsSync(AT.arquivo)) { chamar('atualizacaoResultado', 'erro', 'o instalador sumiu; baixe de novo'); return; }
  localStorage.setItem('pcAtualizandoPara', JSON.stringify({ versao: AT.ultima ? AT.ultima.versionName : '', novidades: AT.ultima ? AT.ultima.novidades || '' : '', de: INI.versao }));
  ipcRenderer.send('pc:instalar', AT.arquivo);
}
function atualizacaoAcabou() {
  const s = localStorage.getItem('pcAtualizandoPara');
  if (!s) return '';
  try {
    const o = JSON.parse(s);
    if (o.de === INI.versao) return ''; // ainda não instalou
    localStorage.removeItem('pcAtualizandoPara');
    try { fs.unlinkSync(AT.arquivo); } catch (e) { /* nada */ }
    return JSON.stringify({ versao: INI.versao.replace(/\.\d+$/, ''), novidades: o.novidades });
  } catch (e) { return ''; }
}

// ---------- respostas no formato do celular ----------
const resp = (f, id, fazer) => Promise.resolve().then(fazer).then(r => chamar(f, id, r, ''), e => chamar(f, id, '', msg(e)));

// ---------- a ponte ----------
const Android = {
  pc: true,
  versao: () => INI.versao.replace(/\.\d+$/, ''),
  versaoNumero,
  atualizacaoVerificar: () => { atualizacaoVerificar(); },
  atualizacaoBaixar: () => { atualizacaoBaixar(); },
  atualizacaoInstalar,
  atualizacaoPermitir: nada,
  atualizacaoPodeInstalar: () => INI.plataforma === 'win32' && INI.empacotado,
  atualizacaoRedeLivre: () => true,
  atualizacaoAcabou,

  temPermissoes: () => true,
  pedirPermissoes: () => setTimeout(() => chamar('permissoesRespondidas', true), 50),
  videoRecebido: () => '',
  escolherVideos: () => { escolher('video'); },
  escolherMusica: () => { escolher('musica'); },
  escolherFundo: () => { escolher('fundo'); },
  escolherFoto: () => { escolher('foto'); },
  escolherMontagem: () => { escolher('montagem'); },
  escolherAudio: () => { escolher('audio'); },
  escolherSlides: () => { escolher('slides'); },
  escolherVideoParaSom: () => { escolher('somDoVideo'); },
  info(uri) {
    try { return JSON.stringify(ehImagem(M.caminho(uri)) ? Object.assign(M.info(uri), { temVideo: false }) : M.info(uri)); }
    catch (e) { return JSON.stringify({ erro: msg(e) }); }
  },

  // ---- câmera: a do celular ----
  abrirCamera(frente, qualidade) {
    ultimaCamera = Object.assign(ultimaCamera || {}, { frente, qualidade });
    if (!estudio()) { setTimeout(() => chamar('cameraPronta', motivoSemCamera()), 200); return; }
    cel('abrirCamera', frente, qualidade).catch(e => chamar('cameraPronta', msg(e)));
  },
  fecharCamera: () => { if (estudio()) cel('fecharCamera').catch(nada); },
  diagnosticoCamera: () => (estudio() ? celJa('diagnosticoCamera', [], '') : motivoSemCamera()),
  cameraModoNormal: () => { if (estudio()) cel('cameraModoNormal').catch(nada); },
  configurarCamera(json) { ultimaCamera = Object.assign(ultimaCamera || {}, { config: json }); if (estudio()) cel('configurarCamera', json).catch(nada); },
  opcoesCamera: () => (estudio() ? celJa('opcoesCamera', [], '{}') : '{}'),
  ajustarCamera: (n, v) => { if (estudio()) cel('ajustarCamera', String(n), String(v)).catch(nada); },
  luzDaTela: sim => { if (estudio()) cel('luzDaTela', !!sim).catch(nada); },
  gravar() {
    if (!estudio()) return motivoSemCamera();
    const r = celJa('gravar', [], 'O celular não respondeu.');
    if (!r) { gravandoNoCelular = true; tempoCache = 0; acompanharTempo(true); }
    return r;
  },
  pausarGravacao: () => { cel('pausarGravacao').catch(nada); },
  continuarGravacao: () => { cel('continuarGravacao').catch(nada); },
  pararGravacao: () => { cel('pararGravacao').catch(e => anunciar('Não consegui parar: ' + msg(e))); },
  tempoGravado: () => tempoCache,
  tirarFoto: () => { if (!estudio()) { setTimeout(() => chamar('fotoTirada', JSON.stringify({ erro: motivoSemCamera() })), 50); return; } cel('tirarFoto').catch(e => chamar('fotoTirada', JSON.stringify({ erro: msg(e) }))); },
  imagemCamera: sim => { if (estudio()) cel('imagemCamera', !!sim).catch(nada); },
  focarEm: (x, y) => { if (estudio()) cel('focarEm', x, y).catch(nada); },
  zoomAgora: () => (estudio() ? +celJa('zoomAgora', [], 1) || 1 : 1),
  escurecerTela: sim => { if (estudio()) cel('escurecerTela', !!sim).catch(nada); },
  capturarControle: lista => { if (estudio()) cel('capturarControle', String(lista || '')).catch(nada); },
  aprenderBotao: sim => { if (estudio()) cel('aprenderBotao', !!sim).catch(nada); },
  apagarGravacao(caminho) {
    // só arquivos do próprio programa (nunca os escolhidos do computador)
    const c = path.resolve(M.caminho(caminho));
    if (!c.startsWith(path.resolve(DADOS) + path.sep)) return false;
    try { fs.unlinkSync(c); return true; } catch (e) { return false; }
  },

  // ---- webcam do modo antigo: no computador ela é a janela da conexão ----
  webcamLigar: () => ipcRenderer.send('pc:conexao'),
  webcamDesligar: nada,
  webcamOpcoes: nada,
  webcamEnderecos: () => '[]',

  // ---- live: sai do próprio celular, comandada daqui ----
  comecarLive(pedido) {
    ultimaLive = pedido;
    if (!estudio()) { setTimeout(() => chamar('aoVivoTerminou', { erro: motivoSemCamera() }), 100); anunciar(motivoSemCamera()); return; }
    cel('comecarLive', pedido).catch(e => { anunciar('Não consegui começar a live: ' + msg(e)); chamar('aoVivoTerminou', {}); });
  },
  pararLive: () => { if (estudio()) cel('pararLive').catch(nada); calar(); },
  estadoLive: () => (estudio() ? celJa('estadoLive', [], '{}') : '{}'),
  liveAtiva: () => (estudio() ? !!celJa('liveAtiva', [], false) : false),
  microfoneMudo: mudo => { cel('microfoneMudo', !!mudo).catch(nada); },
  trocarCameraLive: () => { cel('trocarCameraLive').catch(nada); },
  lanternaLive: () => (estudio() ? !!celJa('lanternaLive', [], false) : false),
  filtroLive: nome => { cel('filtroLive', String(nome)).catch(nada); },
  lerComentarios: (t, y, k) => { if (estudio()) cel('lerComentarios', String(t || ''), String(y || ''), String(k || '')).catch(nada); },
  pararComentarios: () => { if (estudio()) cel('pararComentarios').catch(nada); },
  falar(texto, velocidade) {
    try {
      const u = new SpeechSynthesisUtterance(String(texto));
      u.lang = 'pt-BR'; u.rate = Math.max(0.5, Math.min(2.5, velocidade || 1));
      const v = speechSynthesis.getVoices().find(x => /pt[-_]BR/i.test(x.lang));
      if (v) u.voice = v;
      speechSynthesis.speak(u);
    } catch (e) { /* sem voz */ }
  },
  calar: () => calar(),

  // ---- tocador ----
  abrirTocador: (uri, ini, fim, volume) => abrirTocador(uri, ini, fim, volume),
  tocar() {
    const v = elementos().video;
    if (!v || !T.uri) return;
    if ((T.fim > T.ini && v.currentTime * 1000 >= T.fim - 30) || v.ended) v.currentTime = T.ini / 1000;
    T.pararEm = -1; T.avisouFim = false;
    v.play().catch(e => chamar('tocadorErro', msg(e)));
  },
  pausar: () => { if (el.video) el.video.pause(); },
  irPara(ms) { const v = el.video; if (!v || !T.uri) return; T.abrirEm = Math.max(0, ms); T.avisouFim = false; v.currentTime = (T.ini + Math.max(0, ms)) / 1000; },
  volumeTocador: v => { if (el.video) el.video.volume = Math.max(0, Math.min(1, v)); },
  velocidadeTocador: v => { if (el.video) { el.video.playbackRate = Math.max(0.25, Math.min(4, v || 1)); el.video.preservesPitch = true; } },
  trecho(a, b) { const v = el.video; if (!v || !T.uri) return; v.currentTime = (T.ini + Math.max(0, a)) / 1000; T.pararEm = b; T.avisouFim = false; v.play().catch(nada); },
  posicao: () => tocadorPosicao(),
  tocando: () => !!(el.video && T.uri && !el.video.paused),
  fecharTocador() { const v = el.video; T.uri = ''; pararProjeto(); if (v) { v.pause(); v.removeAttribute('src'); v.load(); } },
  efeitosPrevia: pedido => efeitosPrevia(pedido),
  tocarProjeto: pedido => { tocarProjeto(pedido); },
  pausarProjeto: pausa => { const v = el.projeto; if (v && v.getAttribute('src')) { if (pausa) v.pause(); else v.play().catch(nada); } },
  pararProjeto: () => pararProjeto(),
  projetoIrPara: ms => { const v = el.projeto; if (v && v.getAttribute('src')) v.currentTime = Math.max(0, ms) / 1000; },
  miniaturas(id, uri, ini, fim, n) {
    (async () => {
      const lista = [], q = Math.max(1, Math.min(12, n)), dur = Math.max(1, fim - ini);
      for (let i = 0; i < q; i++) {
        try { lista.push(M.dataUrl(await M.quadro(uri, ini + dur * (2 * i + 1) / (2 * q), 160, 6))); } catch (e) { lista.push(''); }
      }
      chamar('miniaturas', id, lista);
    })();
  },

  // ---- descrever ----
  descreverMomento: (id, uri, ms, modo, chave, modelo) => { resp('descricao', id, () => IA.momento(uri, ms, modo, chave, modelo)); },
  descreverClipe: (id, uri, ini, fim, modo, chave, modelo) => { resp('descricao', id, () => IA.clipe(uri, ini, fim, modo, chave, modelo, t => chamar('descricaoProgresso', id, t))); },
  descreverCamera(id, modo, chave, modelo) {
    resp('descricao', id, async () => {
      const q = await ipcRenderer.invoke('pc:ultimoQuadro');
      if (!q) throw new Error('A câmera do celular ainda não mandou imagem. ' + (estudio() ? 'Abra a câmera na tela de gravar.' : motivoSemCamera()));
      return IA.camera(Buffer.from(q.jpeg), q.giro, modo, chave, modelo);
    });
  },
  descreverImagem: (id, caminho, modo, chave, modelo) => { resp('descricao', id, () => IA.imagem(caminho, modo, chave, modelo)); },
  descreverFoto: (id, caminho, edicao, modo, chave, modelo) => { resp('descricao', id, () => IA.foto(caminho, edicao, modo, chave, modelo)); },

  // ---- fundos ----
  buscarFundos(id, fonte, tipo, termo, chaveB, chaveG, modelo, descrever) {
    IA.buscarFundos(fonte, tipo, termo, chaveB, chaveG, modelo, descrever, t => chamar('fundoProgresso', id, t))
      .then(r => chamar('fundosEncontrados', id, JSON.stringify(r.lista), r.erro || ''), e => chamar('fundosEncontrados', id, '[]', msg(e)));
  },
  baixarFundo: (id, url, tipo) => { resp('fundoBaixado', id, () => IA.baixarFundo(url, tipo, DADOS, t => chamar('fundoProgresso', id, t))); },
  gerarFundo: (id, pedido, proporcao, chave, modelo) => { resp('fundoBaixado', id, () => IA.gerarFundo(pedido, proporcao, chave, modelo, DADOS, t => chamar('fundoProgresso', id, t))); },

  // ---- exportar e mandar ----
  exportar: json => { exportar(json); },
  cancelarExportacao: () => { if (exportacao) { exportacao.cancelar(); exportacao = null; } },
  compartilhar: uri => { ipcRenderer.send('pc:mostrarArquivo', M.caminho(uri)); anunciar('Abri a pasta com o vídeo selecionado. Dali dá para arrastar para o WhatsApp Web, o e-mail ou outro programa.'); },
  mandarTexto: texto => { ipcRenderer.send('pc:copiar', texto); anunciar('Copiei para a área de transferência. Cole onde quiser mandar, com Control mais V.'); },
  compartilharFoto: uri => { ipcRenderer.send('pc:mostrarArquivo', M.caminho(uri)); anunciar('Abri a pasta com a foto selecionada.'); },
  mandarAudio: caminho => { ipcRenderer.send('pc:mostrarArquivo', M.caminho(caminho)); anunciar('Abri a pasta com o áudio selecionado.'); },

  // ---- fotos ----
  fotoParaClipe: (id, caminho, edicao) => { resp('fotoClipe', id, async () => JSON.stringify(await F.paraClipe(caminho, edicao, DADOS))); },
  fotoPrevia(id, caminho, edicao) {
    F.previa(caminho, edicao).then(r => chamar('fotoPrevia', id, r.url, r.largura, r.altura, ''), e => chamar('fotoPrevia', id, '', 0, 0, msg(e)));
  },
  salvarFoto: (id, caminho, edicao, nome) => { resp('fotoSalva', id, () => F.salvar(caminho, edicao, nome, INI.fotos)); },
  prepararFotos(id, lista) {
    (async () => {
      let ent; try { ent = JSON.parse(lista); } catch (e) { chamar('fotosPreparadas', id, '[]', 'lista estranha'); return; }
      const saida = [];
      for (const [i, it] of ent.entries()) {
        let o;
        try { o = await F.paraClipe(it.uri, '', DADOS); } catch (e) { o = { erro: msg(e) }; }
        o.uri = it.uri; saida.push(o);
        chamar('fotosPreparando', id, i + 1, ent.length);
      }
      chamar('fotosPreparadas', id, JSON.stringify(saida), '');
    })();
  },

  // ---- IA ----
  criarVideoIA(id, pedido, chave) {
    IA.criarVideo(id, pedido, chave, DADOS, t => chamar('videoIAProgresso', id, t))
      .then(o => chamar('videoIA', id, JSON.stringify(o), ''), e => chamar('videoIA', id, '', msg(e)));
  },
  cancelarVideoIA: () => IA.cancelarVideo(),
  planejarMontagem(id, pedido, chave, modelo) {
    IA.planejar(pedido, chave, modelo, t => chamar('montagemProgresso', id, t))
      .then(o => chamar('montagemPlano', id, JSON.stringify(o), ''), e => chamar('montagemPlano', id, '', msg(e)));
  },
  batidas(id, uri) {
    B.analisar(INI.ffmpeg, uri, t => chamar('batidasProgresso', id, t))
      .then(r => chamar('batidas', id, JSON.stringify(r), ''), e => chamar('batidas', id, '', 'Não consegui ouvir as batidas da música: ' + msg(e)));
  },

  // ---- áudio ----
  gravarVoz() { if (V.rec) pararVoz(false); gravarVozAgora(); return ''; },
  pausarVoz() { if (!V.rec || V.pausadoEm) return false; try { V.rec.pause(); V.pausadoEm = Date.now(); return true; } catch (e) { return false; } },
  continuarVoz() { if (!V.rec || !V.pausadoEm) return false; try { V.rec.resume(); V.pausado += Date.now() - V.pausadoEm; V.pausadoEm = 0; return true; } catch (e) { return false; } },
  tempoVoz: () => (V.rec ? (V.pausadoEm || Date.now()) - V.comecou - V.pausado : 0),
  pararVoz: guardar => pararVoz(!!guardar),
  tocarAudio: (uri, desde, volume) => tocarAudio(uri, desde, volume),
  posicaoAudio: () => (audio ? Math.round(audio.currentTime * 1000) : -1),
  tocandoAudio: () => !!(audio && !audio.paused),
  pausarAudio: () => { if (audio) audio.pause(); },
  continuarAudio: () => { if (audio) audio.play().catch(nada); },
  pularAudio: ms => { if (audio) audio.currentTime = Math.max(0, ms) / 1000; },
  pararAudio: () => pararAudio(),
  extrairAudio(id, uri, nome) {
    (async () => {
      try {
        const base = String(nome || 'audio').replace(/\.[^.]+$/, '').replace(/[\\/:*?"<>|]/g, '-').trim() || 'audio';
        const f = path.join(DADOS, 'audios', base + ' (som) ' + (Date.now() % 100000) + '.m4a');
        const total = M.duracao(uri) / 1000;
        const r = await M.rodar(['-v', 'error', '-i', M.caminho(uri), '-vn', '-c:a', 'aac', '-b:a', '192k', f], { andar: s => { if (total) chamar('extraindo', id, Math.min(99, Math.floor(100 * s / total))); } });
        if (r.codigo !== 0) throw new Error(/does not contain any stream|matches no streams|Output file.*does not contain/i.test(r.erro) ? 'esse vídeo parece não ter som' : r.erro);
        const o = { caminho: f, nome: path.basename(f), duracao: M.duracao(f) };
        try { fs.mkdirSync(INI.musica, { recursive: true }); const g = M.nomeLivre(INI.musica, o.nome.replace(/\.m4a$/, ''), '.m4a'); fs.copyFileSync(f, g); o.galeria = g; } catch (e) { o.avisoGaleria = msg(e); }
        chamar('audioExtraido', id, JSON.stringify(o), '');
      } catch (e) { chamar('audioExtraido', id, '', msg(e)); }
    })();
  },

  // ---- tela ----
  palco: (qual) => palco(qual),
  corDeFundo: cor => { document.documentElement.style.background = cor; document.body && (document.body.style.background = cor); },
  leitorDeTela: () => ipcRenderer.sendSync('pc:leitor'),
  barrasClaras: nada,
  telaEconomica: nada,
  manterTela: nada,
  temFone: () => true,
  vibrar: padrao => vibrar(padrao),
  colar: () => ipcRenderer.sendSync('pc:colar')
};
function calar() { try { speechSynthesis.cancel(); } catch (e) { /* nada */ } }

window.Android = Android;

// ---------- ajustes da página para o computador ----------
window.addEventListener('DOMContentLoaded', () => {
  document.documentElement.classList.add('no-computador');
  const css = document.createElement('style');
  // no computador não há o celular por baixo da página: o quadro de imagem é desenhado aqui dentro
  css.textContent = '#palco{background:#000}';
  document.head.appendChild(css);
  // a webcam do modo antigo não existe no computador: a janela da conexão faz esse papel
  const b = document.getElementById('b-webcam-novo');
  if (b) { b.textContent = 'Conexão com o celular e câmera para chamadas (Control mais 2)'; b.onclick = ev => { ev.stopImmediatePropagation(); ipcRenderer.send('pc:conexao'); }; }
  // o "voltar" do Android: Alt mais seta para a esquerda (e Esc, fora das caixas de texto)
  document.addEventListener('keydown', ev => {
    const emTexto = /^(INPUT|TEXTAREA|SELECT)$/.test((ev.target && ev.target.tagName) || '');
    const voltar = (ev.altKey && ev.key === 'ArrowLeft') || (ev.key === 'Escape' && !emTexto && !document.querySelector('dialog[open]'));
    if (voltar && typeof window.voltarAndroid === 'function' && window.voltarAndroid()) { ev.preventDefault(); ev.stopPropagation(); }
  }, true);
});
