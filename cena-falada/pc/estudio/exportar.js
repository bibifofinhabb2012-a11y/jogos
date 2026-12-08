// Exportação com o FFmpeg: o mesmo pedido que o Exportador.java do celular recebe.
// Cada clipe vira um pedaço (mesmo tamanho, 30 quadros por segundo, H.264 e AAC); os pedaços se juntam sem refazer
// e, no fim, a música (com o volume abaixando nas falas e sumindo no fim) e a narração entram por cima.
// Ordem dos efeitos de imagem, como no celular: zoom, movimento da foto e pulso nas batidas, fundo, filtros de cor,
// tamanho final, transição (a última imagem do clipe anterior saindo por cima), textos, escurecer e, por último, a velocidade.
const fs = require('fs'), path = require('path');
const M = require('./midia');
const D = require('./desenho');

const FPS = 30;
const par = n => Math.max(2, Math.round(n) & ~1);
const seg = ms => (Math.max(0, ms) / 1000).toFixed(3);
const num = n => (Math.round(n * 10000) / 10000).toString();

/** Tamanho final: o formato escolhido, ou o do primeiro clipe, na altura pedida (números pares). */
function tamanho(p, primeiro) {
  const alt = p.altura || 1080;
  let w, h;
  switch (p.formato || 'original') {
    case 'vertical': w = alt; h = Math.floor(alt * 16 / 9); break;
    case 'horizontal': w = Math.floor(alt * 16 / 9); h = alt; break;
    case 'quadrado': w = alt; h = alt; break;
    default: {
      const lw = Math.max(1, primeiro.largura || 1080), lh = Math.max(1, primeiro.altura || 1920);
      if (lw <= lh) { w = alt; h = Math.round(alt * lh / lw); } else { h = alt; w = Math.round(alt * lw / lh); }
    }
  }
  return [w & ~1, h & ~1];
}

/** Filtros de cor (os mesmos nomes do Efeitos.java). */
function filtrosDeCor(ef) {
  const f = [];
  switch (ef.filtro || 'nenhum') {
    case 'pb': f.push('hue=s=0'); break;
    case 'sepia': f.push('colorchannelmixer=.393:.769:.189:0:.349:.686:.168:0:.272:.534:.131:0'); break;
    case 'quente': f.push('colorchannelmixer=rr=1.12:gg=1.03:bb=0.85'); break;
    case 'frio': f.push('colorchannelmixer=rr=0.88:gg=1:bb=1.15'); break;
    case 'vivo': f.push('eq=saturation=1.4'); break;
    case 'suave': f.push('eq=saturation=0.6'); break;
    case 'noite': f.push('colorchannelmixer=rr=0.7:gg=0.85:bb=1.2', 'eq=brightness=-0.15'); break;
    default: break;
  }
  const b = Math.max(-1, Math.min(1, (ef.brilho || 0) / 100)), c = Math.max(-0.95, Math.min(0.95, (ef.contraste || 0) / 100));
  if (b || c) f.push(`eq=brightness=${num(b)}:contrast=${num((1 + c) / (1 - c))}`);
  return f;
}

/** (t) suavizado de 0 a 1 em D segundos: começa e termina devagar. */
const suave = (t, d) => `(min(1,max(0,(${t})/${num(d)}))*min(1,max(0,(${t})/${num(d)}))*(3-2*min(1,max(0,(${t})/${num(d)}))))`;

/** Pulo de zoom nas batidas: soma de janelas (sem if aninhado, cabe com centenas de batidas). */
function pulsoExpr(batidas, forca, t) {
  const b = (batidas || []).map(Number).filter(x => isFinite(x) && x >= 0).sort((x, y) => x - y);
  if (!b.length) return '';
  const f = Math.max(1, Math.min(30, forca || 6)) / 100;
  const termos = b.map((x, i) => {
    const a = x / 1000, z = i + 1 < b.length ? b[i + 1] / 1000 : 1e6;
    return `between(${t},${num(a)},${num(z)})*exp(-(${t}-${num(a)})/0.14)`;
  });
  return `(1+${num(f)}*(${termos.join('+')}))`;
}

class Exportacao {
  constructor(pedido, opcoes) {
    this.p = pedido;
    this.o = Object.assign({ maxLado: 0, preset: 'veryfast', crf: 20 }, opcoes || {});
    this.cancelada = false; this.proc = null;
  }

  cancelar() { this.cancelada = true; try { if (this.proc) this.proc.kill(); } catch (e) { /* já foi */ } }

  async rodar(args, andar) {
    if (this.cancelada) throw new Error('Cancelado.');
    const r = await M.rodar(args, { andar, guardar: p => { this.proc = p; } });
    this.proc = null;
    if (this.cancelada) throw new Error('Cancelado.');
    if (r.codigo !== 0) throw new Error(r.erro || 'o FFmpeg parou com erro ' + r.codigo);
  }

  /** Faz o vídeo em `saida`. aoAndar(0..100). Devolve {duracao (ms)}. */
  async fazer(saida, aoAndar) {
    const p = this.p, clipes = p.clipes || [];
    if (!clipes.length) throw new Error('O projeto não tem clipes.');
    let [W, H] = tamanho(p, clipes[0]);
    if (this.o.maxLado > 0 && Math.max(W, H) > this.o.maxLado) { const f = this.o.maxLado / Math.max(W, H); W = par(W * f); H = par(H * f); }
    this.W = W; this.H = H;
    const pasta = this.pasta = M.pastaTemp('exportar');
    try {
      const durs = clipes.map(c => Math.max(1, (c.fim || 0) - (c.ini || 0)) / Math.max(0.1, (c.efeitos && c.efeitos.velocidade) || 1));
      const total = durs.reduce((a, b) => a + b, 0) / 1000;
      const pesoFim = (p.musica && p.musica.uri) || (p.narracao && p.narracao.uri) ? 0.1 : 0.02;
      let feito = 0, inicioSeg = 0;
      const andar = x => { if (aoAndar) aoAndar(Math.min(99, Math.floor(100 * (1 - pesoFim) * (feito + x) / Math.max(0.001, total)))); };
      const pedacos = [];
      this.fundoImagem = await this.prepararFundo();
      for (let i = 0; i < clipes.length; i++) {
        const arq = path.join(pasta, 'p' + i + '.mp4');
        const c = clipes[i], dc = durs[i] / 1000;
        let pronto = null;
        if (this.o.recorte && precisaRecorte(p, c)) {
          // recorte da pessoa e máscaras: no computador (MediaPipe) ou no celular; leva a maior parte do tempo do clipe
          if (this.cancelada) throw new Error('Cancelado.');
          pronto = await this.o.recorte(c, { pasta, nome: 'r' + i, maxLado: Math.max(W, H), inicioSeg, andar: f => andar(0.7 * dc * f),
            guardar: pr => { this.proc = pr; }, cancelado: () => this.cancelada });
          if (this.cancelada) throw new Error('Cancelado.');
        }
        await this.pedaco(c, i, arq, inicioSeg, s => andar(pronto ? 0.7 * dc + 0.3 * s : s), pronto);
        pedacos.push(arq);
        feito += durs[i] / 1000; inicioSeg += durs[i] / 1000;
        andar(0);
        if (i + 1 < clipes.length && clipes[i + 1].transicao && (clipes[i + 1].transicao.tipo || 'nenhuma') !== 'nenhuma') {
          // a última imagem deste pedaço sai por cima do começo do próximo
          await this.rodar(['-v', 'error', '-sseof', '-0.2', '-i', arq, '-update', '1', '-frames:v', '1', path.join(pasta, 'fim' + i + '.png')]);
        }
      }
      const lista = path.join(pasta, 'lista.txt');
      fs.writeFileSync(lista, pedacos.map(a => "file '" + a.replace(/\\/g, '/').replace(/'/g, "'\\''") + "'").join('\n'));
      const juntos = path.join(pasta, 'juntos.mp4');
      await this.rodar(['-v', 'error', '-f', 'concat', '-safe', '0', '-i', lista, '-c', 'copy', juntos]);
      await this.trilha(juntos, saida, total, s => { if (aoAndar) aoAndar(Math.min(99, Math.floor(100 * (1 - pesoFim) + 100 * pesoFim * s / Math.max(0.001, total)))); });
      if (aoAndar) aoAndar(100);
      return { duracao: Math.round(total * 1000) };
    } finally {
      M.apagarPasta(pasta);
    }
  }

  /** Imagem do fundo (foto ou cor), já no tamanho do vídeo, cobrindo tudo. */
  async prepararFundo() {
    const f = this.p.fundo;
    if (!f) return '';
    if (f.tipo === 'cor') { const a = path.join(this.pasta, 'cor.png'); fs.writeFileSync(a, D.corLisa(f.cor || '#00a050', 64, 64)); return a; }
    if (f.tipo === 'imagem' && f.arquivo) return M.caminho(f.arquivo);
    return '';
  }

  /** Um clipe vira um pedaço do vídeo. */
  async pedaco(c, i, arq, inicioSeg, andar, pronto) {
    const W = this.W, H = this.H, p = this.p;
    const ef = c.efeitos || {};
    const ini = c.ini || 0, dur = Math.max(1, (c.fim || 0) - ini) / 1000;
    const vel = Math.max(0.1, Math.min(8, ef.velocidade || 1));
    const args = ['-v', 'error'];
    const filtros = [];
    let n = 0;
    // 0: o clipe (ou o já processado, com a pessoa recortada e as máscaras)
    let somIn = -1, mascaraIn = -1;
    if (c.imagem) args.push('-loop', '1', '-framerate', String(FPS), '-t', num(dur), '-i', M.caminho(pronto ? pronto.video : c.uri));
    else if (pronto && pronto.imagem) args.push('-loop', '1', '-framerate', String(FPS), '-t', num(dur), '-i', pronto.video);
    else if (pronto) args.push('-t', num(dur), '-i', pronto.video);
    else args.push('-ss', seg(ini), '-t', num(dur), '-i', M.caminho(c.uri));
    const clipe = n++;
    if (pronto && pronto.mascara) { args.push('-t', num(dur), '-i', pronto.mascara); mascaraIn = n++; }
    let somDoClipe = false;
    if (!c.imagem) { try { somDoClipe = M.info(c.uri).temAudio; } catch (e) { somDoClipe = false; } }
    if (somDoClipe && pronto) { args.push('-ss', seg(ini), '-t', num(dur), '-vn', '-i', M.caminho(c.uri)); somIn = n++; }
    else if (somDoClipe) somIn = clipe;
    // com a pessoa recortada (vídeo de fundo), a imagem do clipe tem transparência até juntar com o fundo
    const alfa = !!(pronto && (pronto.mascara || (pronto.transparente && pronto.imagem)));
    // fundo
    const tipoFundo = (p.fundo && p.fundo.tipo) || 'nenhum';
    const comFundo = tipoFundo !== 'nenhum' && c.fundo !== false;
    let fundoIn = -1;
    if (comFundo && tipoFundo === 'video' && p.fundo.arquivo) {
      let dBg = 0; try { dBg = M.info(p.fundo.arquivo).duracao / 1000; } catch (e) { dBg = 0; }
      const desde = dBg > 0.5 ? inicioSeg % dBg : 0;
      args.push('-stream_loop', '-1', '-ss', num(desde), '-i', M.caminho(p.fundo.arquivo)); fundoIn = n++;
    } else if (comFundo && this.fundoImagem) { args.push('-loop', '1', '-framerate', String(FPS), '-t', num(dur), '-i', this.fundoImagem); fundoIn = n++; }

    // ---- imagem do clipe ----
    const v = mascaraIn >= 0
      ? [`[${clipe}:v]setpts=PTS-STARTPTS,fps=${FPS}[cor${i}];[${mascaraIn}:v]setpts=PTS-STARTPTS,fps=${FPS},format=gray[alfa${i}];[cor${i}][alfa${i}]alphamerge`, 'format=yuva420p']
      : [`[${clipe}:v]setpts=PTS-STARTPTS`, `fps=${FPS}`, alfa ? 'format=yuva420p' : 'format=yuv420p'];
    const zoom = (ef.zoom || 100) / 100;
    if (zoom > 1.01) v.push(`crop=trunc(iw/${num(zoom)}/2)*2:trunc(ih/${num(zoom)}/2)*2`);
    // movimento da foto e pulso: um zoompan só (tempo = quadro/30)
    const T = `(on/${FPS})`;
    let esc = '1', tx = '0';
    if (c.imagem) {
      const s = suave(T, dur);
      switch (c.movimento || 'aproximar') {
        case 'aproximar': esc = `(1+0.18*${s})`; break;
        case 'afastar': esc = `(1.18-0.18*${s})`; break;
        case 'direita': esc = '1.15'; tx = `(0.13-0.26*${s})`; break;
        case 'esquerda': esc = '1.15'; tx = `(-0.13+0.26*${s})`; break;
        default: break;
      }
    }
    const pulso = pulsoExpr(ef.pulso, ef.forcaPulso, T);
    if (esc !== '1' || pulso) {
      // trabalha num tamanho que cabe no vídeo final, com folga para o zoom não pixelar
      const cw0 = Math.max(2, c.largura || W), ch0 = Math.max(2, c.altura || H);
      const f = Math.min(1.5 * W / cw0, 1.5 * H / ch0);
      const cw = par(cw0 * f / zoom), ch = par(ch0 * f / zoom);
      const z = pulso ? (esc === '1' ? pulso : `${esc}*${pulso}`) : esc;
      v.push(`scale=${cw}:${ch}`, `zoompan=z='${z}':x='iw/2*(1-(1+${tx})/zoom)':y='ih/2*(1-1/zoom)':d=1:s=${cw}x${ch}:fps=${FPS}`);
    }
    v.push(`scale=${W}:${H}:force_original_aspect_ratio=decrease:flags=bicubic`, 'setsar=1');
    filtros.push(v.join(',') + '[cl]');
    // fundo atrás: em volta do clipe (quando o formato é outro) e, com o recorte, também atrás da pessoa
    if (comFundo && tipoFundo === 'desfocar') {
      filtros.push(`[${clipe}:v]setpts=PTS-STARTPTS,fps=${FPS},scale=${W}:${H}:force_original_aspect_ratio=increase,crop=${W}:${H},boxblur=luma_radius=min(h\\,w)/20:luma_power=2,setsar=1[bg]`);
      filtros.push('[bg][cl]overlay=(W-w)/2:(H-h)/2:eof_action=endall[b0]');
    } else if (fundoIn >= 0) {
      filtros.push(`[${fundoIn}:v]setpts=PTS-STARTPTS,fps=${FPS},scale=${W}:${H}:force_original_aspect_ratio=increase,crop=${W}:${H},setsar=1,trim=duration=${num(dur)}[bg]`);
      filtros.push('[bg][cl]overlay=(W-w)/2:(H-h)/2:eof_action=endall:shortest=1[b0]');
    } else {
      filtros.push(`[cl]pad=${W}:${H}:(ow-iw)/2:(oh-ih)/2:black[b0]`);
    }
    let atual = 'b0', k = 0;
    const proximo = () => 'b' + (++k);
    // a cor vale para o quadro inteiro, com o fundo (como no celular, onde o filtro vem depois do fundo)
    const cores = filtrosDeCor(ef);
    if (cores.length) { const nx = proximo(); filtros.push(`[${atual}]${cores.join(',')}[${nx}]`); atual = nx; }

    // ---- transição: a última imagem do clipe anterior sai por cima ----
    const tr = c.transicao;
    const fimAnterior = path.join(this.pasta, 'fim' + (i - 1) + '.png');
    if (i > 0 && tr && (tr.tipo || 'nenhuma') !== 'nenhuma' && (tr.tipo === 'flash' || fs.existsSync(fimAnterior))) {
      const d = Math.min((tr.dur || 500), Math.max(100, (c.fim - c.ini) / 2)) / 1000;
      const s = suave('t', d);
      let o;
      if (tr.tipo === 'flash') { args.push('-f', 'lavfi', '-t', num(d), '-i', `color=white:s=${W}x${H}:r=${FPS}`); }
      else args.push('-loop', '1', '-framerate', String(FPS), '-t', num(d), '-i', fimAnterior);
      const ti = n++;
      const base = `[${ti}:v]format=rgba,setpts=PTS-STARTPTS`;
      let x = '0', y = '0';
      switch (tr.tipo) {
        case 'esquerda': o = base; x = `-W*${s}`; break;
        case 'direita': o = base; x = `W*${s}`; break;
        case 'cima': o = base; y = `-H*${s}`; break;
        case 'baixo': o = base; y = `H*${s}`; break;
        case 'zoom': o = `${base},scale=w='${W}*(1+0.7*${s})':h=-2:eval=frame,fade=t=out:st=0:d=${num(d)}:alpha=1`; x = '(W-w)/2'; y = '(H-h)/2'; break;
        case 'giro': o = `${base},rotate=a='-200*PI/180*${s}':c=none:ow=iw:oh=ih,scale=w='max(4,${W}*(1-0.9*${s}))':h=-2:eval=frame,fade=t=out:st=0:d=${num(d)}:alpha=1`; x = '(W-w)/2'; y = '(H-h)/2'; break;
        case 'flash': o = `${base},fade=t=out:st=0:d=${num(d)}:alpha=1`; break;
        default: o = `${base},fade=t=out:st=0:d=${num(d)}:alpha=1`; break; // misturar
      }
      filtros.push(o + '[tr]');
      const nx = proximo();
      filtros.push(`[${atual}][tr]overlay=x='${x}':y='${y}':eval=frame:enable='lt(t,${num(d)})':eof_action=pass[${nx}]`);
      atual = nx;
    }

    // ---- textos ----
    for (const [j, t] of (c.textos || []).entries()) {
      if (!t || !String(t.texto || '').trim()) continue;
      const a = Math.max(0, (t.ini || 0) / 1000);
      const durT = (t.dur === undefined ? 3000 : t.dur);
      const b = durT <= 0 ? dur + 1 : a + durT / 1000;
      if (a >= dur) continue;
      const des = D.textoDoVideo(t, W, H);
      const anim = t.animacao || 'nenhuma';
      let entrada;
      if (anim === 'digitar' && des.letras > 1) {
        // uma imagem por letra (ou por grupo de letras, em texto comprido), como um filminho que começa no tempo do texto
        const passo = Math.min(0.055, (durT <= 0 ? 2 : (b - a) / 2) / des.letras);
        const grupos = Math.min(des.letras, 60), porImagem = des.letras / grupos;
        const pastaT = path.join(this.pasta, 't' + i + '-' + j);
        fs.mkdirSync(pastaT, { recursive: true });
        for (let q = 0; q <= grupos; q++) fs.writeFileSync(path.join(pastaT, String(q).padStart(3, '0') + '.png'), des.png(Math.round(q * porImagem)));
        args.push('-framerate', num(1 / Math.max(0.02, passo * porImagem)), '-i', path.join(pastaT, '%03d.png'));
        const ti = n++;
        entrada = `[${ti}:v]format=rgba,setpts=PTS-STARTPTS+${num(a)}/TB,tpad=stop_mode=clone:stop_duration=${num(dur + 1)},fps=${FPS}`;
      } else {
        const arqT = path.join(this.pasta, 't' + i + '-' + j + '.png');
        fs.writeFileSync(arqT, des.png(des.letras));
        args.push('-loop', '1', '-framerate', String(FPS), '-t', num(dur + 0.5), '-i', arqT);
        const ti = n++;
        entrada = `[${ti}:v]format=rgba,setpts=PTS-STARTPTS`;
      }
      const pos = t.posicao || 'base';
      // âncora como no Media3: topo = borda de cima a 10% do alto; base = borda de baixo a 90%; centro = no meio
      let y = pos === 'topo' ? `${num(H * 0.1)}` : pos === 'centro' ? '(H-h)/2' : `${num(H * 0.9)}-h`;
      const x = '(W-w)/2';
      const fadeIn = s => `fade=t=in:st=${num(a)}:d=${num(s)}:alpha=1`;
      const fadeOut = s => (durT <= 0 ? '' : `,fade=t=out:st=${num(Math.max(a, b - s))}:d=${num(s)}:alpha=1`);
      let o = entrada;
      switch (anim) {
        case 'aparecer': o += ',' + fadeIn(0.35) + fadeOut(0.35); break;
        case 'subir': o += ',' + fadeIn(0.3) + fadeOut(0.3); y = `(${y})+${num(H * 0.09)}*(1-${suave(`(t-${num(a)})`, 0.45)})`; break;
        case 'crescer': {
          const pp = `min(1,max(0,(t-${num(a)})/0.38))`;
          const e = `if(lt(${pp},0.7),0.4+0.75*${pp}/0.7,1.15-0.15*(${pp}-0.7)/0.3)`;
          o += `,scale=w='max(4,${des.largura}*(${e}))':h=-2:eval=frame,` + fadeIn(0.2) + fadeOut(0.25);
          break;
        }
        case 'digitar': o += fadeOut(0.25); break;
        case 'batida': {
          const pul = pulsoExpr((t.batidas || []), 14, 't').replace(/0\.14\)/g, '0.11)');
          if (pul) o += `,scale=w='${des.largura}*${pul}':h=-2:eval=frame`;
          o += ',' + fadeIn(0.15) + fadeOut(0.2);
          break;
        }
        default: break;
      }
      filtros.push(o + `[tx${j}]`);
      const nx = proximo();
      filtros.push(`[${atual}][tx${j}]overlay=x='${x}':y='${y}':eval=frame:enable='between(t,${num(a)},${num(b)})':eof_action=pass[${nx}]`);
      atual = nx;
    }

    // ---- escurecer na entrada e na saída, velocidade por último ----
    const entrada = Math.min(ef.entrada || 0, dur * 500) / 1000, saidaEsc = Math.min(ef.saida || 0, dur * 500) / 1000;
    const fim = [];
    if (entrada > 0) fim.push(`fade=t=in:st=0:d=${num(entrada)}`);
    if (saidaEsc > 0) fim.push(`fade=t=out:st=${num(dur - saidaEsc)}:d=${num(saidaEsc)}`);
    if (Math.abs(vel - 1) > 0.01) fim.push(`setpts=PTS/${num(vel)}`);
    fim.push(`fps=${FPS}`, 'format=yuv420p', `trim=duration=${num(dur / vel)}`);
    filtros.push(`[${atual}]${fim.join(',')}[vout]`);

    // ---- som do clipe ----
    const durFinal = dur / vel;
    const a = [];
    if (somDoClipe) a.push(`[${somIn}:a]asetpts=PTS-STARTPTS,aresample=48000,aformat=sample_fmts=fltp:channel_layouts=stereo`);
    else { args.push('-f', 'lavfi', '-t', num(dur), '-i', 'anullsrc=r=48000:cl=stereo'); a.push(`[${n++}:a]asetpts=PTS-STARTPTS`); }
    if (entrada > 0) a.push(`afade=t=in:st=0:d=${num(entrada)}`);
    if (saidaEsc > 0) a.push(`afade=t=out:st=${num(dur - saidaEsc)}:d=${num(saidaEsc)}`);
    const vol = (c.volume === undefined ? 100 : c.volume) / 100;
    if (Math.abs(vol - 1) > 0.001) a.push(`volume=${num(vol)}`);
    if (Math.abs(vel - 1) > 0.01) {
      let r = vel;
      while (r > 2) { a.push('atempo=2'); r /= 2; }
      while (r < 0.5) { a.push('atempo=0.5'); r /= 0.5; }
      a.push(`atempo=${num(r)}`);
    }
    a.push('apad', `atrim=duration=${num(durFinal)}`);
    filtros.push(a.join(',') + '[aout]');

    const grafo = path.join(this.pasta, 'g' + i + '.txt');
    fs.writeFileSync(grafo, filtros.join(';\n'));
    args.push(M.opcaoGrafo(), grafo, '-map', '[vout]', '-map', '[aout]',
      '-c:v', 'libx264', '-preset', this.o.preset, '-crf', String(this.o.crf), '-pix_fmt', 'yuv420p', '-r', String(FPS),
      '-c:a', 'aac', '-b:a', '192k', '-ar', '48000', '-ac', '2', '-t', num(durFinal), arq);
    await this.rodar(args, andar);
  }

  /** Música e narração por cima do vídeo juntado. */
  async trilha(juntos, saida, total, andar) {
    const p = this.p, m = p.musica, nr = p.narracao;
    const temM = m && m.uri, temN = nr && nr.uri;
    if (!temM && !temN) { await this.rodar(['-v', 'error', '-i', juntos, '-c', 'copy', '-movflags', '+faststart', saida], andar); return; }
    const args = ['-v', 'error', '-i', juntos];
    const f = ['[0:a]aresample=48000,aformat=sample_fmts=fltp:channel_layouts=stereo[a0]'];
    const mix = ['[a0]'];
    let n = 1;
    if (temM) {
      args.push('-stream_loop', '-1', '-ss', seg(m.ini || 0), '-i', M.caminho(m.uri));
      const env = envelope(m);
      const vol = (m.volume === undefined ? 30 : m.volume) / 100;
      f.push(`[${n}:a]asetpts=PTS-STARTPTS,aresample=48000,aformat=sample_fmts=fltp:channel_layouts=stereo,atrim=duration=${num(total)},volume='${num(vol)}${env ? '*' + env : ''}':eval=frame[am]`);
      mix.push('[am]'); n++;
    }
    if (temN) {
      const a = Math.max(0, nr.ini || 0), b = nr.fim || 0;
      args.push('-ss', seg(a));
      if (b > a) args.push('-t', seg(b - a));
      args.push('-i', M.caminho(nr.uri));
      const vol = (nr.volume === undefined ? 100 : nr.volume) / 100;
      f.push(`[${n}:a]asetpts=PTS-STARTPTS,aresample=48000,aformat=sample_fmts=fltp:channel_layouts=stereo,volume=${num(vol)}[an]`);
      mix.push('[an]'); n++;
    }
    f.push(`${mix.join('')}amix=inputs=${mix.length}:duration=first:dropout_transition=0:normalize=0,alimiter=limit=0.98[aout]`);
    const grafo = path.join(this.pasta, 'trilha.txt');
    fs.writeFileSync(grafo, f.join(';\n'));
    args.push(M.opcaoGrafo(), grafo, '-map', '0:v', '-map', '[aout]', '-c:v', 'copy', '-c:a', 'aac', '-b:a', '192k', '-ar', '48000', '-movflags', '+faststart', '-t', num(total), saida);
    await this.rodar(args, andar);
  }
}

/**
 * Volume da música ao longo do vídeo (como o envelope do Exportador.java): mais baixa nos trechos de "abaixar"
 * ([[ms, ms]], tempo do vídeo pronto), com 350 ms para descer e para subir, e sumindo no fim. '' se não muda nada.
 */
function envelope(m) {
  const partes = [];
  const baixo = Math.max(0.05, Math.min(1, m.nivelAbaixado === undefined ? 0.25 : m.nivelAbaixado));
  const R = 0.35;
  for (const par of m.abaixar || []) {
    if (!par || par.length < 2) continue;
    const a = par[0] / 1000, b = par[1] / 1000, a0 = Math.max(0, a - R), sobe = Math.max(0.001, a - a0);
    partes.push(`if(lt(t,${num(a0)}),1,if(lt(t,${num(a)}),1-${num(1 - baixo)}*(t-${num(a0)})/${num(sobe)},if(lt(t,${num(b)}),${num(baixo)},if(lt(t,${num(b + R)}),${num(baixo)}+${num(1 - baixo)}*(t-${num(b)})/${num(R)},1))))`);
  }
  const fim = (m.fim || 0) / 1000, sumir = (m.sumir || 0) / 1000;
  if (fim > 0 && sumir > 0) partes.push(`if(lt(t,${num(fim - sumir)}),1,if(lt(t,${num(fim)}),(${num(fim)}-t)/${num(sumir)},0))`);
  return partes.length ? partes.map(x => '(' + x + ')').join('*') : '';
}

/** O clipe precisa do recorte da pessoa ou das máscaras no rosto? */
function precisaRecorte(p, c) {
  const ef = c.efeitos || {};
  const t = (p.fundo && p.fundo.tipo) || 'nenhum';
  return (t !== 'nenhum' && c.fundo !== false) || (ef.mascara && ef.mascara !== 'nenhuma') || (ef.acessorio && ef.acessorio !== 'nenhum');
}

module.exports = { Exportacao, tamanho, filtrosDeCor, precisaRecorte };
