// IA e descrições (Descritor, Montador, VideoIA e Biblioteca do celular), com a chave de quem usa, que fica no computador.
// Pedidos pela internet saem do Node (https), sem as travas de origem do navegador.
const https = require('https'), fs = require('fs'), path = require('path');
const M = require('./midia');
const F = require('./foto');

// ---------- internet ----------
function pedir(url, op = {}) {
  return new Promise((ok, nao) => {
    const u = new URL(url);
    const corpo = op.corpo === undefined ? null : Buffer.from(typeof op.corpo === 'string' ? op.corpo : JSON.stringify(op.corpo));
    const cab = Object.assign({ 'User-Agent': 'LinearVideo/3.0 (Windows)' }, op.cabecalhos || {});
    if (corpo) { cab['Content-Type'] = cab['Content-Type'] || 'application/json; charset=utf-8'; cab['Content-Length'] = corpo.length; }
    const r = https.request({ hostname: u.hostname, path: u.pathname + u.search, method: op.metodo || (corpo ? 'POST' : 'GET'), headers: cab, timeout: op.espera || 60000 }, res => {
      if (res.statusCode >= 300 && res.statusCode < 400 && res.headers.location && (op.redirecoes || 0) < 5) {
        res.resume();
        pedir(new URL(res.headers.location, url).toString(), Object.assign({}, op, { redirecoes: (op.redirecoes || 0) + 1 })).then(ok, nao);
        return;
      }
      if (op.arquivo && res.statusCode < 400) {
        const total = +res.headers['content-length'] || 0;
        let feito = 0;
        const out = fs.createWriteStream(op.arquivo);
        res.on('data', d => { feito += d.length; if (op.andar) op.andar(feito, total); if (feito > (op.max || 300 << 20)) { r.destroy(new Error('Arquivo grande demais.')); } });
        res.pipe(out);
        out.on('finish', () => ok({ cod: res.statusCode, corpo: '' }));
        out.on('error', nao);
        return;
      }
      const partes = [];
      res.on('data', d => partes.push(d));
      res.on('end', () => ok({ cod: res.statusCode, corpo: Buffer.concat(partes).toString('utf8'), bytes: Buffer.concat(partes) }));
    });
    r.on('timeout', () => r.destroy(new Error('tempo esgotado')));
    r.on('error', e => nao(/ENOTFOUND|EAI_AGAIN|ENETUNREACH/.test(e.code || e.message) ? new Error('Sem internet.') : e));
    if (corpo) r.write(corpo);
    r.end();
  });
}
const dormir = ms => new Promise(r => setTimeout(r, ms));
function mensagem(resp) {
  try { const e = JSON.parse(resp).error; if (e) return e.message || resp; } catch (x) { /* não é JSON */ }
  return resp.length > 300 ? resp.slice(0, 300) : resp;
}
async function jpegDe(x, lado) {
  if (Buffer.isBuffer(x)) return x;
  let cv = x;
  const f = Math.min(1, (lado || 1024) / Math.max(cv.width, cv.height));
  if (f < 1) { const s = F.tela(Math.round(cv.width * f), Math.round(cv.height * f)); s.getContext('2d').drawImage(cv, 0, 0, s.width, s.height); cv = s; }
  return F.jpeg(cv, 0.75);
}

// ---------- Gemini ----------
const INSTRUCOES = 'Você descreve vídeo para uma pessoa cega que está editando este vídeo no computador com leitor de tela. '
  + 'Responda em português do Brasil, frases curtas e diretas, sem introdução e sem formatação (sem asteriscos, sem listas com símbolos). '
  + 'Diga o que importa para editar: quem aparece e o que faz, expressão do rosto, ambiente, texto escrito na imagem, '
  + 'e problemas de imagem (tela preta, escuro, estourado, tremido, desfocado, pessoa cortada pela borda, câmera apontando para o chão, dedo na lente). '
  + 'Não invente: se não der para ver algo, diga que não dá.';

/** partes: texto ou imagem (Buffer JPEG ou canvas). config: generationConfig (resposta em JSON, por exemplo). */
async function gemini(chave, modelo, partes, instrucoes, config) {
  if (!chave || !chave.trim()) throw new Error('Falta a chave do Gemini. Ponha em Configurações, ou use a descrição rápida, sem internet.');
  const ps = [];
  for (const o of partes) {
    if (typeof o === 'string') ps.push({ text: o });
    else ps.push({ inline_data: { mime_type: 'image/jpeg', data: (await jpegDe(o)).toString('base64') } });
  }
  const corpo = { system_instruction: { parts: [{ text: instrucoes || INSTRUCOES }] }, contents: [{ role: 'user', parts: ps }] };
  if (config) corpo.generationConfig = config;
  const url = 'https://generativelanguage.googleapis.com/v1beta/models/' + encodeURIComponent((modelo || 'gemini-2.5-flash').trim()) + ':generateContent';
  let r;
  for (let tentativa = 0; ; tentativa++) {
    r = await pedir(url, { corpo, cabecalhos: { 'x-goog-api-key': chave.trim() }, espera: 180000 });
    // o Gemini cheio (503) ou falha passageira (500): espera um pouco e tenta de novo
    if ((r.cod === 503 || r.cod === 500) && tentativa < 2) { await dormir(tentativa ? 4000 : 1500); continue; }
    break;
  }
  if (r.cod === 429) throw new Error('O Gemini pediu para esperar (limite do plano grátis). Tente daqui a um minuto. ' + mensagem(r.corpo));
  if (r.cod === 400 && r.corpo.includes('API_KEY_INVALID')) throw new Error('A chave do Gemini não é válida. Confira se colou a chave inteira.');
  if (r.cod === 404) throw new Error('O modelo ' + modelo + ' não foi encontrado. Troque o modelo em Configurações.');
  if (r.cod === 503) throw new Error('O Gemini está sobrecarregado agora (erro 503). Tente de novo daqui a pouco.');
  if (r.cod >= 400) throw new Error('O Gemini respondeu com erro ' + r.cod + ': ' + mensagem(r.corpo));
  const j = JSON.parse(r.corpo);
  const cand = j.candidates || [];
  if (!cand.length) throw new Error('O Gemini não respondeu' + (j.promptFeedback ? ' (' + (j.promptFeedback.blockReason || '') + ')' : '') + '.');
  const t = ((cand[0].content || {}).parts || []).filter(p => !p.thought && p.text).map(p => p.text).join('');
  const s = config ? t.trim() : t.replace(/\*/g, '').trim();
  if (!s) throw new Error('O Gemini respondeu vazio. Tente de novo.');
  return s;
}

// ---------- descrição sem internet ----------
const tempo = ms => { const s = Math.round(ms / 1000); return Math.floor(s / 60) + ':' + String(s % 60).padStart(2, '0'); };
async function canvasDe(jpeg) {
  const b = await createImageBitmap(new Blob([jpeg]));
  const c = F.tela(b.width, b.height); c.getContext('2d').drawImage(b, 0, 0); b.close();
  return c;
}
function pixels(cv, n) { const s = F.tela(n, n), c = s.getContext('2d'); c.drawImage(cv, 0, 0, n, n); return c.getImageData(0, 0, n, n).data; }
const cinza = (p, i) => (p[i] * 299 + p[i + 1] * 587 + p[i + 2] * 114) / 1000;
async function fatos(cv) {
  const f = { rostos: [], texto: '' };
  let p = pixels(cv, 24), s = 0;
  for (let i = 0; i < p.length; i += 4) s += cinza(p, i);
  f.luz = Math.round(s / 576);
  const n = 96; p = pixels(cv, n); s = 0;
  for (let y = 1; y < n - 1; y++) for (let x = 1; x < n - 1; x++) {
    const i = (y * n + x) * 4;
    s += Math.abs(4 * cinza(p, i) - cinza(p, i - 4) - cinza(p, i + 4) - cinza(p, i - n * 4) - cinza(p, i + n * 4));
  }
  f.nitidez = Math.round(s / ((n - 2) * (n - 2)));
  // cor que predomina
  p = pixels(cv, 16);
  const cont = new Array(9).fill(0), nomes = ['vermelho', 'laranja', 'amarelo', 'verde', 'azul-claro', 'azul', 'roxo', 'rosa', ''];
  for (let i = 0; i < p.length; i += 4) {
    const r = p[i] / 255, g = p[i + 1] / 255, b = p[i + 2] / 255, mx = Math.max(r, g, b), mn = Math.min(r, g, b), d = mx - mn;
    const sat = mx ? d / mx : 0;
    if (sat < 0.25 || mx < 0.2) { cont[8]++; continue; }
    let h = d === 0 ? 0 : mx === r ? 60 * (((g - b) / d) % 6) : mx === g ? 60 * ((b - r) / d + 2) : 60 * ((r - g) / d + 4);
    if (h < 0) h += 360;
    cont[h < 15 || h >= 345 ? 0 : h < 40 ? 1 : h < 70 ? 2 : h < 160 ? 3 : h < 200 ? 4 : h < 255 ? 5 : h < 290 ? 6 : 7]++;
  }
  let m = 0; for (let i = 1; i < 9; i++) if (cont[i] > cont[m]) m = i;
  f.cor = m === 8 || cont[m] < 40 ? '' : nomes[m];
  try {
    if (typeof FaceDetector !== 'undefined') for (const r of await new FaceDetector({ maxDetectedFaces: 10 }).detect(cv)) {
      const q = r.boundingBox, cx = (q.x + q.width / 2) / cv.width, tam = q.width / cv.width;
      let t = 'rosto ' + (cx < 0.36 ? 'à esquerda' : cx > 0.64 ? 'à direita' : 'no centro');
      if (tam > 0.45) t += ', bem perto'; else if (tam < 0.12) t += ', longe';
      f.rostos.push(t);
    }
  } catch (e) { /* sem detector de rostos */ }
  try {
    if (typeof TextDetector !== 'undefined') {
      const t = (await new TextDetector().detect(cv)).map(x => x.rawValue).join(' ').replace(/\s+/g, ' ').trim();
      if (t.length >= 3) f.texto = t.length > 160 ? t.slice(0, 160) + '…' : t;
    }
  } catch (e) { /* sem leitor de texto */ }
  const luzTexto = f.luz < 25 ? 'tela preta ou quase' : f.luz < 60 ? 'escuro' : f.luz > 225 ? 'claro demais, quase branco' : f.luz > 190 ? 'bem claro' : '';
  f.frase = () => {
    const ps = [];
    if (typeof FaceDetector !== 'undefined') ps.push(!f.rostos.length ? 'nenhum rosto' : f.rostos.length === 1 ? f.rostos[0] : f.rostos.length + ' rostos (' + f.rostos.join('; ') + ')');
    if (f.texto) ps.push('texto escrito: ' + f.texto);
    if (luzTexto) ps.push(luzTexto);
    if (f.luz >= 25 && f.nitidez < 12) ps.push('imagem tremida ou desfocada');
    if (f.luz >= 25 && f.cor) ps.push('cor que predomina: ' + f.cor);
    if (!ps.length) ps.push('imagem com luz normal, sem nada marcante');
    return ps.join('. ') + '.';
  };
  f.chave = () => f.rostos.length + '|' + (f.texto ? 't' : '') + '|' + luzTexto + '|' + (f.nitidez < 12 ? 'trem' : '');
  return f;
}

// ---------- Descritor ----------
async function momento(uri, ms, modo, chave, modelo) {
  const j = await M.quadro(uri, ms, 1024).catch(() => null);
  if (!j) throw new Error('Não consegui tirar a imagem deste ponto do vídeo.');
  if (modo === 'ia') return gemini(chave, modelo, ['Descreva esta imagem, um quadro de vídeo, em até 4 frases.', j]);
  return (await fatos(await canvasDe(j))).frase();
}
async function imagem(caminho, modo, chave, modelo) {
  const cv = await F.abrir(caminho, 1024);
  if (modo === 'ia') return gemini(chave, modelo, ['Esta imagem vai ser o fundo de um vídeo, atrás da pessoa. Descreva em até 4 frases: o lugar, as cores, a luz e o clima.', cv]);
  return (await fatos(cv)).frase();
}
async function foto(caminho, edicao, modo, chave, modelo) {
  const cv = await F.paraDescrever(caminho, edicao);
  if (modo === 'ia') return gemini(chave, modelo, ['Esta foto foi tirada por uma pessoa cega, que vai decidir se guarda, edita ou tira de novo. '
    + 'Em até 5 frases curtas, em português do Brasil, diga: o que e quem aparece, onde cada coisa está na foto, '
    + 'se tem gente cortada ou de olhos fechados, se está tremida ou fora de foco, se a luz está boa e se o enquadramento está torto. '
    + 'Seja direta, sem elogios.', cv]);
  return (await fatos(cv)).frase();
}
async function camera(jpeg, giro, modo, chave, modelo) {
  let cv = await canvasDe(jpeg);
  if (giro) { const tr = giro % 2 === 1, s = F.tela(tr ? cv.height : cv.width, tr ? cv.width : cv.height), c = s.getContext('2d'); c.translate(s.width / 2, s.height / 2); c.rotate(giro * Math.PI / 2); c.drawImage(cv, -cv.width / 2, -cv.height / 2); cv = s; }
  if (modo === 'ia') return gemini(chave, modelo, ['Esta é a imagem que a câmera do celular está vendo agora, antes ou durante uma gravação. '
    + 'Descreva em até 4 frases o que aparece e diga como melhorar o enquadramento, se precisar '
    + '(por exemplo: mover o celular para a esquerda, afastar, levantar, mais luz).', cv]);
  return (await fatos(cv)).frase();
}
async function clipe(uri, ini, fim, modo, chave, modelo, progresso) {
  const dur = Math.max(1, fim - ini);
  if (modo === 'ia') {
    const n = Math.max(2, Math.min(24, Math.floor(dur / 1500)));
    const partes = ['Estes são ' + n + ' quadros de um clipe de vídeo de ' + tempo(dur) + ', em ordem, cada um com o seu tempo. Faça uma linha do tempo do clipe: para cada trecho, o tempo de início '
      + '(minutos:segundos) e o que acontece. Junte quadros parecidos num trecho só. Aponte trechos ruins que valeria cortar '
      + '(tela preta, câmera no chão, tremido, desfocado, ninguém na imagem quando devia ter). No fim, uma frase com o resumo do clipe.'];
    for (let i = 0; i < n; i++) {
      const t = ini + dur * i / n + (i === 0 ? 100 : 0);
      const j = await M.quadro(uri, t, 512).catch(() => null);
      if (!j) continue;
      partes.push('Quadro em ' + tempo(t - ini) + ':', j);
      progresso('Juntando imagens: ' + (i + 1) + ' de ' + n + '.');
    }
    progresso('Mandando para a IA…');
    return gemini(chave, modelo, partes);
  }
  const n = Math.max(1, Math.min(60, Math.floor(dur / 2000)));
  const linhas = [];
  let anterior = null;
  for (let i = 0; i < n; i++) {
    const t = ini + dur * i / n + (i === 0 ? 100 : 0);
    const j = await M.quadro(uri, t, 640).catch(() => null);
    if (!j) continue;
    const f = await fatos(await canvasDe(j));
    if (f.chave() !== anterior) { linhas.push(tempo(t - ini) + ': ' + f.frase()); anterior = f.chave(); }
    if (i % 5 === 4) progresso('Olhando o clipe: ' + (i + 1) + ' de ' + n + ' imagens.');
  }
  return linhas.length ? linhas.join('\n') : 'Não consegui tirar imagens deste clipe.';
}

// ---------- Montador ----------
const INSTRUCOES_MONTAGEM = 'Você é editor de vídeos curtos para redes sociais e ajuda uma pessoa cega a montar um vídeo com fotos, vídeos e música, '
  + 'no estilo dos aplicativos de edição rápida. Escreva em português do Brasil. Não suponha o gênero de ninguém: prefira frases sem marca de gênero. '
  + 'Seja fiel ao que aparece nas imagens: não invente nomes, lugares ou acontecimentos que não dá para ver ou que não foram contados. '
  + 'Responda só com o JSON pedido, sem texto fora dele.';
function pedidoTexto(p, trecho) {
  const estilo = p.estiloNome || p.estilo || '', ocasiao = (p.ocasiao || '').trim(), titulo = (p.titulo || '').trim(), frases = p.frases !== false;
  return 'Vou montar um vídeo no estilo ' + estilo + (p.estiloDica ? ' (' + p.estiloDica + ')' : '') + '. '
    + (ocasiao ? 'Assunto contado pela pessoa: ' + ocasiao + '. ' : 'A pessoa não contou o assunto. ')
    + (titulo ? 'Título escolhido pela pessoa: ' + titulo + ' (use este). ' : '')
    + (p.musica ? 'Música de fundo: ' + p.musica + '. ' : 'Sem música. ')
    + 'Cada item vai aparecer por uns ' + tempo(trecho) + ', trocando na batida da música. '
    + 'Seguem os itens, cada um com o número dele; dos vídeos mando alguns quadros com o tempo de cada um.\n\n'
    + 'Devolva este JSON:\n'
    + '{"titulo": "título curto para o começo do vídeo, até 5 palavras' + (frases ? '' : ', ou vazio') + '",\n'
    + ' "itens": [{"n": número do item, "desc": "o que aparece, em até 12 palavras", '
    + '"inicio_s": para vídeo, o segundo (contado do começo dele) onde começa o melhor trecho, o mais bonito ou com mais ação, evitando tremido, escuro ou câmera no chão; para foto, 0, '
    + '"fala": true se no vídeo alguém fala para a câmera ou há uma fala importante (aí a música abaixa), senão false, '
    + '"legenda": ' + (frases ? '"frase curta (até 6 palavras) para escrever na tela neste item, ou vazio; ponha legenda em uns 30 a 50 por cento dos itens, não em todos"' : '""')
    + ', "descartar": true só se o item estiver muito ruim (tela preta, tudo borrado, sem nada visível)}],\n'
    + ' "frase_final": "' + (frases ? 'frase curta para o fim do vídeo, até 6 palavras, ou vazio' : '') + '",\n'
    + ' "resumo": "duas frases contando para a pessoa cega como o vídeo ficou: o começo, o meio e o fim"}\n'
    + 'Ponha os itens na ordem que conta melhor a história (abra com um item forte e feche com um que dê sensação de fim). '
    + 'Use todos os itens, cada um uma vez, a não ser os descartados.';
}
function limparJson(s) {
  let t = s.trim();
  if (t.startsWith('```')) { const a = t.indexOf('\n'), b = t.lastIndexOf('```'); if (a > 0 && b > a) t = t.slice(a + 1, b).trim(); }
  const i = t.indexOf('{'), j = t.lastIndexOf('}');
  return i >= 0 && j > i ? t.slice(i, j + 1) : t;
}
async function planejar(pedido, chave, modelo, progresso) {
  const p = JSON.parse(pedido), itens = p.itens || [];
  if (!itens.length) throw new Error('Escolha fotos ou vídeos primeiro.');
  const MAX = 48;
  const videos = itens.filter(i => i.tipo === 'video').length, fotos = itens.length - videos;
  const porVideo = videos ? Math.max(2, Math.min(5, Math.floor((MAX - Math.min(fotos, MAX / 2)) / videos))) : 0;
  const lado = itens.length > 20 ? 384 : 512, trecho = Math.max(1000, p.trecho || 3000);
  const partes = [pedidoTexto(p, trecho)];
  let imgs = 0;
  for (const [i, it] of itens.entries()) {
    const n = it.n || i + 1;
    progresso('Olhando o item ' + (i + 1) + ' de ' + itens.length + '.');
    if (it.tipo === 'foto') {
      partes.push('Item ' + n + ': foto' + (it.desc ? ' (descrição já feita: ' + it.desc + ')' : '') + '.');
      if (imgs < MAX) { try { partes.push(await F.abrir(it.uri, lado)); imgs++; } catch (e) { partes.push('(não consegui abrir esta foto)'); } }
      continue;
    }
    const ini = it.ini || 0, dur = Math.max(1, (it.fim || 0) - ini);
    partes.push('Item ' + n + ': vídeo de ' + tempo(dur) + (it.temAudio !== false ? ', com som' : ', sem som') + (it.desc ? ' (descrição já feita: ' + String(it.desc).replace(/\n/g, ' ') + ')' : '') + '. Quadros:');
    const k = Math.max(1, Math.min(porVideo, Math.floor(dur / 800)));
    for (let q = 0; q < k && imgs < MAX; q++) {
      const t = ini + dur * (2 * q + 1) / (2 * k);
      const j = await M.quadro(it.uri, t, lado).catch(() => null);
      if (!j) continue;
      partes.push('em ' + tempo(t - ini) + ':', j); imgs++;
    }
  }
  progresso('Mandando para a IA. Ela vai escolher a ordem, os trechos e as frases…');
  const r = await gemini(chave, modelo, partes, INSTRUCOES_MONTAGEM, { responseMimeType: 'application/json', temperature: 0.7 });
  return JSON.parse(limparJson(r));
}

// ---------- clipe criado por IA (VideoIA) ----------
const API = 'https://generativelanguage.googleapis.com/v1beta/interactions';
let videoAtual = { id: '', interacao: '', chave: '', cancelado: false };
function achar(o, teste) {
  if (Array.isArray(o)) { for (const x of o) { const r = achar(x, teste); if (r) return r; } return null; }
  if (o && typeof o === 'object') { if (teste(o)) return o; for (const k of Object.keys(o)) { const r = achar(o[k], teste); if (r) return r; } }
  return null;
}
function motivoVideo(o) {
  let t = (o.errors || []).map(e => e && e.message).filter(Boolean).join(' ');
  if (!t) for (const s of o.steps || []) if (s && s.type === 'model_output') for (const c of s.content || []) if (c && c.type === 'text') t += c.text;
  t = t.trim();
  if (t.length > 300) t = t.slice(0, 300) + '…';
  return t ? ' O Google disse: ' + t : '';
}
async function criarVideo(id, json, chave, pastaDados, progresso) {
  const eu = videoAtual = { id, interacao: '', chave: (chave || '').trim(), cancelado: false };
  let revisao = true;
  const enviar = (metodo, url, corpo, espera) => pedir(url, { metodo, corpo: corpo === null ? undefined : corpo, espera, cabecalhos: Object.assign({ 'x-goog-api-key': eu.chave }, revisao ? { 'Api-Revision': '2026-05-20' } : {}) });
  const erroHttp = (r, modelo) => {
    if (r.cod < 400) return;
    const m = mensagem(r.corpo);
    if (r.cod === 400 && r.corpo.includes('API_KEY_INVALID')) throw new Error('A chave do Gemini não é válida.');
    if (r.cod === 429 || (r.cod === 403 && /billing/i.test(m))) throw new Error('O Google recusou: criar vídeo não entra no plano grátis do Gemini. Precisa ativar o faturamento na conta do Google AI Studio. ' + m);
    if (r.cod === 404) throw new Error('O modelo de vídeo ' + modelo + ' não foi encontrado. O Google pode ter trocado o nome.');
    if (r.cod === 400 && /safety/i.test(m)) throw new Error('O filtro de conteúdo do Google bloqueou o pedido. Descreva de outro jeito. ' + m);
    throw new Error('O Google respondeu com erro ' + r.cod + ': ' + m);
  };
  try {
    if (!eu.chave) throw new Error('Falta a chave do Gemini. Ponha em Configurações.');
    const p = JSON.parse(json);
    const modelo = p.modelo || 'gemini-omni-1.2-flash';
    const dur = Math.max(3, Math.min(15, p.duracao || 8));
    const formato = { type: 'video', aspect_ratio: p.proporcao === '16:9' ? '16:9' : '9:16', resolution: p.resolucao || '720p', duration: dur + 's' };
    let img = null;
    const c = p.comeco;
    if (c && c.tipo === 'clipe') img = await M.quadro(c.uri, Math.max(0, (c.ms || 0) - 80), 1280, 2);
    else if (c && c.tipo === 'foto') img = await jpegDe(await F.abrir(c.uri, 1280), 1280);
    const entrada = img ? [{ type: 'image', data: img.toString('base64'), mime_type: 'image/jpeg' }, { type: 'text', text: 'Use esta imagem como o primeiro quadro do vídeo e continue a cena a partir dela. ' + p.pedido }] : p.pedido;
    const corpo = { model: modelo, input: entrada, response_format: formato, store: true, background: true };
    progresso('Pedido enviado ao Google. Um clipe costuma levar de um a alguns minutos.');
    let r = await enviar('POST', API, corpo, 60000);
    if (r.cod === 400 && !r.corpo.includes('API_KEY_INVALID')) {
      revisao = false; delete corpo.background;
      progresso('Esperando o vídeo. Deixe o programa aberto.');
      r = await enviar('POST', API, corpo, 15 * 60000);
    }
    erroHttp(r, modelo);
    let o = JSON.parse(r.corpo);
    eu.interacao = o.id || '';
    const inicio = Date.now();
    let aviso = 0;
    while (o.status === 'in_progress' || o.status === 'requires_continuation') {
      if (eu.cancelado) throw new Error('Cancelado.');
      if (Date.now() - inicio > 20 * 60000) throw new Error('O Google demorou mais de 20 minutos e eu desisti de esperar. Pode tentar de novo.');
      await dormir(5000);
      const min = Math.floor((Date.now() - inicio) / 60000);
      if (min > aviso) { aviso = min; progresso('Ainda fazendo: ' + (min === 1 ? '1 minuto.' : min + ' minutos.')); }
      const g = await enviar('GET', API + '/' + eu.interacao, null, 120000);
      erroHttp(g, modelo);
      o = JSON.parse(g.corpo);
    }
    if (eu.cancelado) throw new Error('Cancelado.');
    if (['failed', 'cancelled', 'incomplete'].includes(o.status)) throw new Error('O Google não terminou o vídeo' + motivoVideo(o) + '.');
    const pasta = path.join(pastaDados, 'gravacoes'); fs.mkdirSync(pasta, { recursive: true });
    const f = path.join(pasta, 'ia-' + Date.now() + '.mp4');
    const v = achar(o, j => (j.type === 'video' || String(j.mime_type || j.mimeType || '').startsWith('video/')) && (j.data || j.uri));
    if (v && v.data && v.data.length > 100) fs.writeFileSync(f, Buffer.from(v.data, 'base64'));
    else if (v && /^https:\/\//.test(v.uri || '')) {
      const g = await pedir(v.uri, { arquivo: f, espera: 120000, cabecalhos: v.uri.startsWith('https://generativelanguage.googleapis.com/') ? { 'x-goog-api-key': eu.chave } : {} });
      if (g.cod >= 400) throw new Error('O vídeo ficou pronto, mas não consegui baixar (erro ' + g.cod + ').');
    } else throw new Error('O Google respondeu sem vídeo. Quase sempre é o filtro de conteúdo dele: pessoas famosas, violência, crianças, marcas ou coisa parecida no pedido. Descreva de outro jeito.' + motivoVideo(o));
    const info = M.info(f);
    return Object.assign(info, { uri: f, nome: path.basename(f) });
  } finally {
    if (eu.interacao) enviar('DELETE', API + '/' + eu.interacao, null, 20000).catch(() => {});
  }
}
function cancelarVideo() {
  const eu = videoAtual;
  eu.cancelado = true;
  if (eu.interacao) pedir(API + '/' + eu.interacao + '/cancel', { corpo: '{}', cabecalhos: { 'x-goog-api-key': eu.chave } }).catch(() => {});
}

// ---------- fundos: Pixabay, Pexels e imagem gerada ----------
const INSTRUCOES_LOTE = 'Você descreve imagens para uma pessoa cega que está escolhendo um fundo para o vídeo dela. '
  + 'Responda em português do Brasil, sem formatação. Para cada imagem numerada, uma linha começando pelo número e dois-pontos, '
  + 'com uma ou duas frases: o lugar, as cores, a luz, o clima, e se tem pessoas ou texto. Não invente.';
async function getJson(url, autorizacao, nome) {
  const r = await pedir(url, { cabecalhos: autorizacao ? { Authorization: autorizacao } : {} });
  if ([400, 401, 403].includes(r.cod)) throw new Error('O ' + nome + ' recusou a chave. Confira em Configurações se ela foi colada inteira.');
  if (r.cod === 429) throw new Error('O ' + nome + ' pediu para esperar: muitas buscas seguidas. Tente daqui a pouco.');
  if (r.cod >= 400) throw new Error('O ' + nome + ' respondeu com erro ' + r.cod + '.');
  return JSON.parse(r.corpo);
}
async function buscarFundos(fonte, tipo, termo, chave, chaveGemini, modelo, descrever, progresso) {
  if (!chave || !chave.trim()) throw new Error('Falta a chave do ' + (fonte === 'pexels' ? 'Pexels' : 'Pixabay') + '. Ponha em Configurações.');
  progresso('Buscando…');
  const video = tipo === 'video', q = encodeURIComponent(String(termo || '').trim().slice(0, 100)), MAX = 12;
  const out = [];
  if (fonte === 'pexels') {
    const r = await getJson('https://api.pexels.com/v1/' + (video ? 'videos/' : '') + 'search?query=' + q + '&locale=pt-BR&per_page=' + MAX, chave.trim(), 'Pexels');
    for (const h of (video ? r.videos : r.photos) || []) {
      const o = { fonte: 'Pexels', tipo, pagina: h.url };
      if (video) {
        o.autor = (h.user || {}).name || ''; o.duracao = h.duration; o.miniatura = h.image;
        let esc = null, dist = 1e9;
        for (const f of h.video_files || []) { if (f.file_type !== 'video/mp4') continue; const l = Math.max(f.width || 0, f.height || 0); if (l > 0 && Math.abs(l - 1280) < dist) { dist = Math.abs(l - 1280); esc = f; } }
        if (!esc) continue;
        Object.assign(o, { arquivo: esc.link, largura: esc.width, altura: esc.height });
      } else {
        const s = h.src; if (!s) continue;
        Object.assign(o, { autor: h.photographer, etiquetas: h.alt, arquivo: s.large2x || s.large, miniatura: s.medium, largura: h.width, altura: h.height });
      }
      out.push(o);
    }
  } else {
    const r = await getJson('https://pixabay.com/api/' + (video ? 'videos/' : '') + '?key=' + encodeURIComponent(chave.trim()) + '&q=' + q + '&lang=pt&safesearch=true&per_page=' + MAX + (video ? '' : '&image_type=photo'), null, 'Pixabay');
    for (const h of r.hits || []) {
      const o = { fonte: 'Pixabay', tipo, autor: h.user, pagina: h.pageURL, etiquetas: h.tags };
      if (video) {
        const vs = h.videos || {}; const v = ['small', 'medium', 'tiny'].map(k => vs[k]).find(x => x && x.url && (x.size === undefined || x.size > 0));
        if (!v) continue;
        Object.assign(o, { arquivo: v.url, largura: v.width, altura: v.height, miniatura: v.thumbnail, duracao: h.duration });
      } else Object.assign(o, { arquivo: h.largeImageURL, largura: h.imageWidth || h.webformatWidth, altura: h.imageHeight || h.webformatHeight, miniatura: String(h.webformatURL || '').replace('_640', '_340') });
      out.push(o);
    }
  }
  if (!out.length) return { lista: out, erro: 'Nada encontrado para "' + termo + '". Tente outras palavras.' };
  let aviso = '';
  if (descrever && chaveGemini && chaveGemini.trim()) {
    try {
      progresso('Achei ' + out.length + '. A IA está olhando cada um…');
      const partes = [], indices = [];
      for (const [i, o] of out.entries()) {
        try { const r = await pedir(o.miniatura, { espera: 20000 }); if (r.cod < 400 && r.bytes.length) { indices.push(i); partes.push('Imagem ' + indices.length + ':', r.bytes); } } catch (e) { /* sem miniatura */ }
      }
      if (indices.length) {
        partes.push('Descreva as ' + indices.length + ' imagens acima, uma linha para cada, no formato "número: descrição".');
        const resp = await gemini(chaveGemini, modelo, partes, INSTRUCOES_LOTE);
        for (const l of resp.split('\n')) {
          const m = /^\s*(?:Imagem\s*)?(\d+)\s*[:.)\-–]\s*(.+)$/.exec(l);
          if (m && +m[1] - 1 < indices.length && +m[1] >= 1) out[indices[+m[1] - 1]].desc = m[2].trim();
        }
      }
    } catch (e) { aviso = 'Achei os fundos, mas a IA não descreveu: ' + e.message; }
  }
  return { lista: out, erro: aviso };
}
async function baixarFundo(url, tipo, pastaDados, progresso) {
  const pasta = path.join(pastaDados, 'fundos'); fs.mkdirSync(pasta, { recursive: true });
  let h = 0; for (const c of url) h = (h * 31 + c.charCodeAt(0)) | 0;
  const f = path.join(pasta, 'fundo-' + (h >>> 0).toString(16) + (tipo === 'video' ? '.mp4' : '.jpg'));
  if (fs.existsSync(f) && fs.statSync(f).size > 0) return f;
  let ultimo = 0;
  const r = await pedir(url, { arquivo: f + '.parte', espera: 120000, max: 200 << 20, andar: (feito, total) => { if (total && feito - ultimo > total / 5) { ultimo = feito; progresso('Baixando, ' + Math.round(feito * 100 / total) + ' por cento'); } } });
  if (r.cod >= 400) { try { fs.unlinkSync(f + '.parte'); } catch (e) { /* nada */ } throw new Error('O servidor respondeu com erro ' + r.cod + ' ao baixar.'); }
  fs.renameSync(f + '.parte', f);
  return f;
}
async function gerarFundo(pedido, proporcao, chave, modelo, pastaDados, progresso) {
  if (!chave || !chave.trim()) throw new Error('Falta a chave do Gemini. Ponha em Configurações.');
  progresso('Pedindo a imagem à IA. Pode levar meio minuto…');
  const corpo = { model: (modelo || '').trim() || 'gemini-nano-banana-2.1', input: 'Crie uma foto para ser o fundo de um vídeo, sem pessoas na frente e sem texto escrito: ' + pedido,
    response_format: { type: 'image', mime_type: 'image/jpeg', aspect_ratio: proporcao || '9:16', image_size: '1K' } };
  const r = await pedir(API, { corpo, cabecalhos: { 'x-goog-api-key': chave.trim() }, espera: 240000 });
  if (r.cod === 429) throw new Error('O Gemini recusou por limite. Gerar imagem não entra no plano grátis do Gemini: precisa de faturamento ativado na conta do Google AI Studio. ' + mensagem(r.corpo));
  if (r.cod === 400 && r.corpo.includes('API_KEY_INVALID')) throw new Error('A chave do Gemini não é válida.');
  if (r.cod === 404) throw new Error('O modelo de imagem ' + modelo + ' não foi encontrado. Troque em Configurações.');
  if (r.cod >= 400) throw new Error('O Gemini respondeu com erro ' + r.cod + ': ' + mensagem(r.corpo));
  const img = achar(JSON.parse(r.corpo), j => typeof j.data === 'string' && j.data.length > 1000 && (j.type === 'image' || String(j.mime_type || j.mimeType || '').startsWith('image/')));
  if (!img) throw new Error('A IA respondeu, mas sem imagem. Tente descrever de outro jeito.');
  const pasta = path.join(pastaDados, 'fundos'); fs.mkdirSync(pasta, { recursive: true });
  const f = path.join(pasta, 'gerado-' + Date.now() + '.jpg');
  fs.writeFileSync(f, Buffer.from(img.data, 'base64'));
  return f;
}

module.exports = { pedir, gemini, momento, imagem, foto, camera, clipe, planejar, criarVideo, cancelarVideo, buscarFundos, baixarFundo, gerarFundo, mensagem };
