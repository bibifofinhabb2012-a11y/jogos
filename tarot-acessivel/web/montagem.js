/*
 * Montagem do baralho (tirar fotos com ajuda visual).
 * Tirar foto abre o app de câmera do celular (A.fotografar, que guarda a foto inteira, sem corte). A foto volta para
 * o editor desta tela: recorte arrastando os cantos, formato e tamanho, girar, endireitar aos pouquinhos, embelezar
 * (brilho, contraste, cores, tom, nitidez, automático). O resultado vai para a foto pronta da carta por
 * A.guardarEditada; a original continua guardada, e as edições ficam em carta.edicao para editar de novo depois.
 */
(() => {
  const MT = { alvo: null, editando: null, criada: null, soEditar: false, img: null, ed: null, prev: null, prevAj: null, depois: '' };
  const PADRAO = () => ({ rot: 0, fino: 0, corte: { x: 0, y: 0, w: 1, h: 1 }, brilho: 0, contraste: 0, saturacao: 0, calor: 0, nitidez: 0, niveis: null, proporcao: 0, tamanho: 1600 });
  const PREVIA = 1000;
  const MINIMO = 0.05;
  const lim = (v, a, b) => Math.max(a, Math.min(b, v));
  const baralho = () => acharBaralho(baralhoAberto);
  const proximaSemFoto = (b) => b.cartas.find((c) => !temFoto(b, c));

  window.MONTAGEM = {
    comecar() { MT.soEditar = false; ir('montagem'); },
    editar(cartaId) { MT.soEditar = true; MT.alvo = cartaId; ir('montagem'); }
  };
  $('bd-visivel').onclick = () => window.MONTAGEM.comecar();
  $('ct-editor').onclick = () => { const c = cartaAtual(); if (c) window.MONTAGEM.editar(c.id); };

  const prepararCartaAntes = PREPARAR.carta;
  PREPARAR.carta = () => {
    if (prepararCartaAntes) prepararCartaAntes();
    const b = baralho(), c = cartaAtual();
    $('ct-editor').hidden = !b || b.embutido || !c || !temFoto(b, c);
  };

  PREPARAR.montagem = () => {
    const b = baralho();
    if (!b || b.embutido) { voltar(); return; }
    if (MT.soEditar && MT.alvo) { abrirEditor(MT.alvo); return; }
    mostrarCaptura();
    const prox = proximaSemFoto(b);
    falar('Montagem do baralho ' + b.nome + '. ' + $('mt-qual').textContent + (prox || !b.cartas.length ? ' Toque em Tirar foto.' : ''));
  };

  function mostrarCaptura(aviso) {
    const b = baralho();
    MT.editando = null; MT.img = null;
    $('mt-editor').hidden = true; $('mt-captura').hidden = false;
    const total = b.cartas.length, com = b.cartas.filter((c) => temFoto(b, c)).length;
    const prox = proximaSemFoto(b);
    MT.alvo = prox ? prox.id : null;
    $('mt-progresso').textContent = b.nome + ': ' + com + ' de ' + total + (total === 1 ? ' carta' : ' cartas') + ' com foto.';
    if (prox) {
      $('mt-qual').textContent = 'Agora: carta ' + (b.cartas.indexOf(prox) + 1) + ' de ' + total + ', ' + prox.nome + '.';
      $('mt-tirar').textContent = 'Tirar foto';
    } else if (total) {
      $('mt-qual').textContent = 'Todas as cartas têm foto. Se o baralho tem mais cartas, tire a foto de uma carta nova; se não, toque em Baralho concluído.';
      $('mt-tirar').textContent = 'Tirar foto de uma carta nova';
    } else {
      $('mt-qual').textContent = 'O baralho ainda não tem cartas. Tire a foto da primeira.';
      $('mt-tirar').textContent = 'Tirar foto';
    }
    $('mt-concluido').hidden = !(total && !prox);
    if (aviso) {
      falar(aviso, true);
      setTimeout(() => (prox || !total ? $('mt-tirar') : $('mt-concluido')).focus(), 150);
    }
  }

  function novaCarta(b) {
    b.prox = Math.max(b.prox || 1, b.cartas.length + 1);
    let id;
    do { id = 'k' + b.prox++; } while (b.cartas.some((c) => c.id === id));
    b.cartas.push({ id, nome: 'Carta ' + (b.cartas.length + 1) });
    return salvarBaralho(b) ? id : null;
  }
  function tirar(id) {
    MT.tirando = id;
    falar('Abrindo a câmera do celular.');
    A.fotografar(baralho().id, id);
  }
  $('mt-tirar').onclick = () => {
    const b = baralho();
    let id = MT.alvo;
    if (!id) { id = novaCarta(b); if (!id) return; MT.criada = id; }
    tirar(id);
  };
  $('mt-de-novo').onclick = () => { if (MT.editando) tirar(MT.editando); };

  // A foto do app de câmera volta por window.fotoPronta: na montagem, ela abre o editor.
  const fotoProntaAntes = window.fotoPronta;
  window.fotoPronta = (bid, cid, infoJson, erro) => {
    if (telaAtual !== 'montagem') { fotoProntaAntes(bid, cid, infoJson, erro); return; }
    carregarBaralhos();
    const b = baralho();
    if (!infoJson) {
      if (MT.criada === cid && b) { b.cartas = b.cartas.filter((c) => c.id !== cid); salvarBaralho(b); carregarBaralhos(); }
      MT.criada = null;
      const msg = erro === 'cancelada' ? 'Foto cancelada.' : 'Não consegui guardar a foto: ' + erro;
      if (MT.editando === cid) { falar(msg + ' A foto anterior continua.', true); return; }
      mostrarCaptura(msg);
      return;
    }
    MT.criada = null;
    const c = acharCarta(b, cid);
    if (c) {
      delete c.edicao; delete c.ajuste; delete c.ajusteTirada;
      try { const i = JSON.parse(infoJson); if (i.w && i.h) c.tamanhoFoto = i.w + ' por ' + i.h; } catch (e) { /* sem tamanho */ }
      salvarBaralho(b);
    }
    abrirEditor(cid, true);
  };

  // ------------------------------------------------------------ editor
  function abrirEditor(cid, novaFoto) {
    const b = baralho(), c = acharCarta(b, cid);
    if (!c) { mostrarCaptura(); return; }
    MT.editando = cid;
    $('mt-captura').hidden = true; $('mt-editor').hidden = false; $('mt-concluido').hidden = true;
    $('mt-nome').value = c.nome;
    MT.ed = Object.assign(PADRAO(), c.edicao ? JSON.parse(JSON.stringify(c.edicao)) : {});
    mostrarValores();
    const i = b.cartas.indexOf(c);
    $('mt-progresso').textContent = 'Carta ' + (i + 1) + ' de ' + b.cartas.length + '.';
    $('mt-proxima').textContent = MT.soEditar ? 'Guardar e voltar' : 'Próxima carta';
    $('mo-guardar').hidden = MT.soEditar;
    $('mt-sobre-foto').textContent = 'Abrindo a foto...';
    const f = b.fotos && b.fotos[c.id];
    const v = f ? f.v : Date.now();
    const img = new Image();
    let tentouPronta = false;
    img.onload = () => {
      MT.img = img;
      MT.amostraFundo = corDoCanto(img);
      refazerPrevia();
      $('mt-sobre-foto').textContent = 'Foto de ' + img.naturalWidth + ' por ' + img.naturalHeight + ' pontos.';
      falar((novaFoto ? 'Foto tirada. ' : '') + 'Editor da foto de ' + c.nome + '. Quem enxerga pode arrastar os cantos do quadro para recortar. O nome e o botão ' + $('mt-proxima').textContent + ' estão logo abaixo da foto.', true);
      setTimeout(() => $('mo-titulo').focus(), 100);
    };
    img.onerror = () => {
      if (!tentouPronta) { tentouPronta = true; img.src = 'meus/' + b.id + '/' + c.id + '.jpg?v=' + v; return; }
      $('mt-sobre-foto').textContent = 'Não consegui abrir a foto.';
      falar(window.labMotivo ? window.labMotivo('Não consegui abrir a foto.', 'Motivo provável: o arquivo da foto sumiu ou está corrompido. Tire a foto de novo.') : 'Não consegui abrir a foto. Tente tirar de novo.', true);
    };
    img.src = 'meus/' + b.id + '/' + c.id + '-orig.jpg?v=' + v;
  }

  function corDoCanto(img) {
    try {
      const cv = document.createElement('canvas'); cv.width = 4; cv.height = 4;
      const x = cv.getContext('2d');
      x.drawImage(img, 0, 0, Math.min(40, img.naturalWidth), Math.min(40, img.naturalHeight), 0, 0, 4, 4);
      const d = x.getImageData(0, 0, 4, 4).data;
      let r = 0, g = 0, bb = 0;
      for (let i = 0; i < d.length; i += 4) { r += d[i]; g += d[i + 1]; bb += d[i + 2]; }
      return 'rgb(' + Math.round(r / 16) + ',' + Math.round(g / 16) + ',' + Math.round(bb / 16) + ')';
    } catch (e) { return '#000'; }
  }

  /** A foto girada (90° em 90° e mais o ajuste fino), na escala pedida. */
  function rodado(escala) {
    const img = MT.img, e = MT.ed;
    const rad = (e.rot + e.fino) * Math.PI / 180;
    const w = img.naturalWidth * escala, h = img.naturalHeight * escala;
    const cos = Math.abs(Math.cos(rad)), sin = Math.abs(Math.sin(rad));
    const W = Math.max(1, Math.round(w * cos + h * sin)), H = Math.max(1, Math.round(w * sin + h * cos));
    const cv = document.createElement('canvas'); cv.width = W; cv.height = H;
    const x = cv.getContext('2d');
    x.fillStyle = MT.amostraFundo || '#000'; x.fillRect(0, 0, W, H);
    x.imageSmoothingQuality = 'high';
    x.translate(W / 2, H / 2); x.rotate(rad); x.drawImage(img, -w / 2, -h / 2, w, h);
    return cv;
  }
  function tamanhoRodado(escala) {
    const img = MT.img, rad = (MT.ed.rot + MT.ed.fino) * Math.PI / 180;
    const w = img.naturalWidth * escala, h = img.naturalHeight * escala;
    const cos = Math.abs(Math.cos(rad)), sin = Math.abs(Math.sin(rad));
    return { W: w * cos + h * sin, H: w * sin + h * cos };
  }

  /** Brilho, contraste, níveis, tom e cores numa tabela por canal; depois cores e nitidez pixel a pixel. */
  function aplicar(cv, e) {
    const x = cv.getContext('2d');
    const d = x.getImageData(0, 0, cv.width, cv.height), p = d.data;
    const lo = e.niveis ? e.niveis.lo : 0, hi = e.niveis ? e.niveis.hi : 255;
    const f = Math.pow(2, e.contraste / 50), br = e.brilho * 2;
    const tab = [new Uint8ClampedArray(256), new Uint8ClampedArray(256), new Uint8ClampedArray(256)];
    const tom = [e.calor, e.calor * 0.3, -e.calor];
    for (let v = 0; v < 256; v++) {
      let u = (v - lo) * 255 / Math.max(1, hi - lo);
      u = (u - 128) * f + 128 + br;
      for (let k = 0; k < 3; k++) tab[k][v] = u + tom[k];
    }
    const sat = 1 + e.saturacao / 50;
    const mexeCor = Math.abs(sat - 1) > 0.001;
    for (let i = 0; i < p.length; i += 4) {
      let r = tab[0][p[i]], g = tab[1][p[i + 1]], b = tab[2][p[i + 2]];
      if (mexeCor) {
        const l = 0.299 * r + 0.587 * g + 0.114 * b;
        r = l + (r - l) * sat; g = l + (g - l) * sat; b = l + (b - l) * sat;
      }
      p[i] = r; p[i + 1] = g; p[i + 2] = b;
    }
    if (e.nitidez > 0) nitidez(p, cv.width, cv.height, e.nitidez / 50);
    x.putImageData(d, 0, 0);
  }
  function nitidez(p, w, h, k) {
    const o = new Uint8ClampedArray(p);
    for (let y = 1; y < h - 1; y++) {
      for (let x = 1; x < w - 1; x++) {
        const i = (y * w + x) * 4;
        for (let c = 0; c < 3; c++) {
          const j = i + c;
          const media = (o[j - 4] + o[j + 4] + o[j - w * 4] + o[j + w * 4]) / 4;
          p[j] = o[j] + k * (o[j] - media);
        }
      }
    }
  }

  function refazerPrevia() {
    if (!MT.img) return;
    const esc = Math.min(1, PREVIA / Math.max(MT.img.naturalWidth, MT.img.naturalHeight));
    MT.prev = rodado(esc);
    refazerCores();
  }
  function refazerCores() {
    if (!MT.prev) return;
    const cv = document.createElement('canvas'); cv.width = MT.prev.width; cv.height = MT.prev.height;
    cv.getContext('2d').drawImage(MT.prev, 0, 0);
    aplicar(cv, MT.ed);
    MT.prevAj = cv;
    desenhar();
  }
  let pedido = 0;
  const depois = (fn) => { cancelAnimationFrame(pedido); pedido = requestAnimationFrame(fn); };

  function desenhar() {
    const cv = $('mt-canvas'), src = MT.prevAj;
    if (!src) return;
    const W = src.width, H = src.height;
    if (cv.width !== W || cv.height !== H) { cv.width = W; cv.height = H; }
    const larg = cv.parentElement.clientWidth || 320, alt = Math.max(240, window.innerHeight * 0.68);
    const esc = Math.min(larg / W, alt / H);
    cv.style.width = Math.round(W * esc) + 'px'; cv.style.height = Math.round(H * esc) + 'px'; cv.style.margin = '0 auto';
    const x = cv.getContext('2d');
    x.drawImage(src, 0, 0);
    const c = MT.ed.corte, r = { x: c.x * W, y: c.y * H, w: c.w * W, h: c.h * H };
    x.fillStyle = 'rgba(0,0,0,0.6)';
    x.fillRect(0, 0, W, r.y); x.fillRect(0, r.y + r.h, W, H - r.y - r.h);
    x.fillRect(0, r.y, r.x, r.h); x.fillRect(r.x + r.w, r.y, W - r.x - r.w, r.h);
    const lw = Math.max(2, W / 250) / Math.max(0.4, esc);
    x.strokeStyle = 'rgba(255,255,255,0.45)'; x.lineWidth = lw / 2;
    x.beginPath();
    for (let k = 1; k < 3; k++) { x.moveTo(r.x + r.w * k / 3, r.y); x.lineTo(r.x + r.w * k / 3, r.y + r.h); x.moveTo(r.x, r.y + r.h * k / 3); x.lineTo(r.x + r.w, r.y + r.h * k / 3); }
    x.stroke();
    x.strokeStyle = '#fff'; x.lineWidth = lw; x.strokeRect(r.x, r.y, r.w, r.h);
    const s = 22 / esc;
    x.fillStyle = '#ffcc00'; x.strokeStyle = '#000'; x.lineWidth = lw / 2;
    for (const [px, py] of [[r.x, r.y], [r.x + r.w, r.y], [r.x, r.y + r.h], [r.x + r.w, r.y + r.h]]) {
      x.fillRect(px - s / 2, py - s / 2, s, s); x.strokeRect(px - s / 2, py - s / 2, s, s);
    }
    for (const [px, py] of [[r.x + r.w / 2, r.y], [r.x + r.w / 2, r.y + r.h], [r.x, r.y + r.h / 2], [r.x + r.w, r.y + r.h / 2]]) {
      x.beginPath(); x.arc(px, py, s / 2.6, 0, Math.PI * 2); x.fill(); x.stroke();
    }
    cv.setAttribute('aria-label', 'Foto da carta. Recorte: ' + descreverCorte() + '.');
  }
  function descreverCorte() {
    const c = MT.ed.corte;
    if (c.x < 0.001 && c.y < 0.001 && c.w > 0.999 && c.h > 0.999) return 'a foto inteira';
    const pc = (v) => Math.round(v * 100);
    return 'tira ' + pc(c.x) + '% da esquerda, ' + pc(1 - c.x - c.w) + '% da direita, ' + pc(c.y) + '% de cima e ' + pc(1 - c.y - c.h) + '% de baixo';
  }

  // ------------------------------------------------------------ arrastar o recorte
  const cv = $('mt-canvas');
  let arrasto = null;
  function ponto(ev) {
    const r = cv.getBoundingClientRect();
    return { x: (ev.clientX - r.left) / r.width, y: (ev.clientY - r.top) / r.height, tx: 30 / r.width, ty: 30 / r.height };
  }
  function qual(p) {
    const c = MT.ed.corte, l = c.x, r = c.x + c.w, t = c.y, b = c.y + c.h;
    const perto = (a, v, tol) => Math.abs(a - v) <= tol;
    const cantos = { tl: [l, t], tr: [r, t], bl: [l, b], br: [r, b] };
    for (const k in cantos) if (perto(p.x, cantos[k][0], p.tx * 1.3) && perto(p.y, cantos[k][1], p.ty * 1.3)) return k;
    if (perto(p.x, l, p.tx) && p.y > t && p.y < b) return 'l';
    if (perto(p.x, r, p.tx) && p.y > t && p.y < b) return 'r';
    if (perto(p.y, t, p.ty) && p.x > l && p.x < r) return 't';
    if (perto(p.y, b, p.ty) && p.x > l && p.x < r) return 'b';
    if (p.x > l && p.x < r && p.y > t && p.y < b) return 'mover';
    return null;
  }
  /** Largura ÷ altura, em fração, para a proporção pedida na foto girada. */
  function razaoFracao() {
    const e = MT.ed;
    if (!e.proporcao || !MT.prev) return 0;
    return e.proporcao * MT.prev.height / MT.prev.width;
  }
  function mover(p) {
    const c0 = arrasto.corte, a = arrasto.alvo, rf = razaoFracao();
    const dx = p.x - arrasto.ini.x, dy = p.y - arrasto.ini.y;
    let { x, y, w, h } = c0;
    if (a === 'mover') {
      x = lim(c0.x + dx, 0, 1 - c0.w); y = lim(c0.y + dy, 0, 1 - c0.h);
    } else if (a.length === 2) {
      const ax = a[1] === 'l' ? c0.x + c0.w : c0.x, ay = a[0] === 't' ? c0.y + c0.h : c0.y;
      const nx = lim(p.x, 0, 1), ny = lim(p.y, 0, 1);
      w = Math.max(MINIMO, a[1] === 'l' ? ax - nx : nx - ax);
      h = Math.max(MINIMO, a[0] === 't' ? ay - ny : ny - ay);
      if (rf) { if (w / rf <= h) h = w / rf; else w = h * rf; }
      w = Math.min(w, a[1] === 'l' ? ax : 1 - ax); h = Math.min(h, a[0] === 't' ? ay : 1 - ay);
      x = a[1] === 'l' ? ax - w : ax; y = a[0] === 't' ? ay - h : ay;
    } else {
      if (a === 'l') { x = lim(p.x, 0, c0.x + c0.w - MINIMO); w = c0.x + c0.w - x; }
      if (a === 'r') { w = lim(p.x - c0.x, MINIMO, 1 - c0.x); }
      if (a === 't') { y = lim(p.y, 0, c0.y + c0.h - MINIMO); h = c0.y + c0.h - y; }
      if (a === 'b') { h = lim(p.y - c0.y, MINIMO, 1 - c0.y); }
      if (rf) {
        if (a === 'l' || a === 'r') { const cy = c0.y + c0.h / 2; h = Math.min(w / rf, 1); y = lim(cy - h / 2, 0, 1 - h); }
        else { const cx = c0.x + c0.w / 2; w = Math.min(h * rf, 1); x = lim(cx - w / 2, 0, 1 - w); }
      }
    }
    MT.ed.corte = { x, y, w, h };
  }
  cv.addEventListener('pointerdown', (ev) => {
    if (!MT.prevAj) return;
    const p = ponto(ev), alvo = qual(p);
    if (!alvo) return;
    arrasto = { alvo, ini: p, corte: Object.assign({}, MT.ed.corte) };
    try { cv.setPointerCapture(ev.pointerId); } catch (e) { /* sem captura */ }
    ev.preventDefault();
  });
  cv.addEventListener('pointermove', (ev) => { if (!arrasto) return; mover(ponto(ev)); depois(desenhar); ev.preventDefault(); });
  const soltar = () => { if (!arrasto) return; arrasto = null; desenhar(); };
  cv.addEventListener('pointerup', soltar);
  cv.addEventListener('pointercancel', soltar);

  // ------------------------------------------------------------ botões e controles
  function encaixarProporcao() {
    const rf = razaoFracao();
    if (!rf) return;
    const c = MT.ed.corte, cx = c.x + c.w / 2, cy = c.y + c.h / 2;
    let w = c.w, h = w / rf;
    if (h > c.h) { h = c.h; w = h * rf; }
    MT.ed.corte = { x: lim(cx - w / 2, 0, 1 - w), y: lim(cy - h / 2, 0, 1 - h), w, h };
  }
  // o número vai só no valor do controle; o nome fica fixo (data-rotulo no index.html)
  const comSinal = (v) => String(v).replace('-', 'menos ').replace('.', ',');
  function falarValor(k) {
    valorFalado('mt-' + k, (v) => k === 'fino' ? comSinal(v) + (Math.abs(v) > 0 && Math.abs(v) < 2 ? ' grau' : ' graus') : k === 'nitidez' ? v + ' de 100' : comSinal(v));
  }
  function mostrarValores() {
    const e = MT.ed;
    for (const k of ['brilho', 'contraste', 'saturacao', 'calor', 'nitidez', 'fino']) {
      $('mt-' + k).value = e[k];
      $('mt-' + k + '-valor').textContent = String(e[k]).replace('.', ',');
      falarValor(k);
    }
    $('mt-proporcao').value = String(e.proporcao || 0);
    $('mt-tamanho').value = String(e.tamanho === undefined ? 1600 : e.tamanho);
  }
  for (const k of ['brilho', 'contraste', 'saturacao', 'calor', 'nitidez']) {
    $('mt-' + k).addEventListener('input', () => { MT.ed[k] = +$('mt-' + k).value; $('mt-' + k + '-valor').textContent = MT.ed[k]; falarValor(k); depois(refazerCores); });
  }
  $('mt-fino').addEventListener('input', () => { MT.ed.fino = +$('mt-fino').value; $('mt-fino-valor').textContent = String(MT.ed.fino).replace('.', ','); falarValor('fino'); depois(refazerPrevia); });
  $('mt-proporcao').onchange = () => {
    MT.ed.proporcao = +$('mt-proporcao').value; encaixarProporcao(); desenhar();
    falar(MT.ed.proporcao ? 'Formato escolhido. O quadro de recorte segue esse formato.' : 'Recorte livre.');
  };
  $('mt-tamanho').onchange = () => { MT.ed.tamanho = +$('mt-tamanho').value; falar('Tamanho escolhido.'); };
  function girar(lado) {
    const e = MT.ed, c = e.corte;
    e.rot = ((e.rot + (lado > 0 ? 90 : -90)) % 360 + 360) % 360;
    e.corte = lado > 0 ? { x: 1 - c.y - c.h, y: c.x, w: c.h, h: c.w } : { x: c.y, y: 1 - c.x - c.w, w: c.h, h: c.w };
    refazerPrevia(); encaixarProporcao(); desenhar();
    falar(lado > 0 ? 'Girada para a direita.' : 'Girada para a esquerda.');
  }
  $('mt-girar-esq').onclick = () => girar(-1);
  $('mt-girar-dir').onclick = () => girar(1);
  $('mt-inteira').onclick = () => { MT.ed.corte = { x: 0, y: 0, w: 1, h: 1 }; MT.ed.proporcao = 0; $('mt-proporcao').value = '0'; desenhar(); falar('Usando a foto inteira.'); };
  $('mt-desfazer').onclick = () => {
    const t = MT.ed.tamanho;
    MT.ed = PADRAO(); MT.ed.tamanho = t;
    mostrarValores(); refazerPrevia();
    falar('Edições desfeitas: a foto está como foi tirada.');
  };

  /** Recorte automático: a cor do fundo é a média da borda; ficam as linhas e colunas com bastante coisa diferente. */
  $('mt-achar').onclick = () => {
    if (!MT.prev) return;
    const G = 220, esc = G / Math.max(MT.prev.width, MT.prev.height);
    const w = Math.max(8, Math.round(MT.prev.width * esc)), h = Math.max(8, Math.round(MT.prev.height * esc));
    const t = document.createElement('canvas'); t.width = w; t.height = h;
    const x = t.getContext('2d'); x.drawImage(MT.prev, 0, 0, w, h);
    const p = x.getImageData(0, 0, w, h).data;
    const borda = [[], [], []];
    for (let i = 0; i < w; i++) for (const j of [0, 1, h - 2, h - 1]) { const k = (j * w + i) * 4; for (let c = 0; c < 3; c++) borda[c].push(p[k + c]); }
    for (let j = 0; j < h; j++) for (const i of [0, 1, w - 2, w - 1]) { const k = (j * w + i) * 4; for (let c = 0; c < 3; c++) borda[c].push(p[k + c]); }
    const med = borda.map((a) => a.sort((m, n) => m - n)[a.length >> 1]);
    const dif = new Uint8Array(w * h);
    for (let i = 0; i < w * h; i++) {
      const k = i * 4;
      const d = Math.abs(p[k] - med[0]) + Math.abs(p[k + 1] - med[1]) + Math.abs(p[k + 2] - med[2]);
      dif[i] = d > 60 ? 1 : 0;
    }
    const faixa = (n, conta, total) => {
      let melhor = [0, -1], ini = -1;
      for (let i = 0; i <= n; i++) {
        const ok = i < n && conta(i) > total * 0.2;
        if (ok && ini < 0) ini = i;
        if (!ok && ini >= 0) { if (i - 1 - ini > melhor[1] - melhor[0]) melhor = [ini, i - 1]; ini = -1; }
      }
      return melhor;
    };
    const lin = faixa(h, (j) => { let s = 0; for (let i = 0; i < w; i++) s += dif[j * w + i]; return s; }, w);
    const col = faixa(w, (i) => { let s = 0; for (let j = lin[0]; j <= lin[1]; j++) s += dif[j * w + i]; return s; }, Math.max(1, lin[1] - lin[0] + 1));
    if (lin[1] - lin[0] < h * 0.15 || col[1] - col[0] < w * 0.15) { falar('Não achei a carta. Arraste os cantos do quadro com o dedo.', true); return; }
    const folga = 0.015;
    const x0 = lim(col[0] / w - folga, 0, 1), x1 = lim((col[1] + 1) / w + folga, 0, 1);
    const y0 = lim(lin[0] / h - folga, 0, 1), y1 = lim((lin[1] + 1) / h + folga, 0, 1);
    MT.ed.corte = { x: x0, y: y0, w: x1 - x0, h: y1 - y0 };
    MT.ed.proporcao = 0; $('mt-proporcao').value = '0';
    desenhar();
    falar('Achei a carta e pus o quadro em volta. Confira se nada ficou de fora; se ficou, arraste o canto.', true);
  };

  $('mt-embelezar').onclick = () => {
    if (!MT.prev) return;
    const x = MT.prev.getContext('2d'), c = MT.ed.corte;
    const W = MT.prev.width, H = MT.prev.height;
    const d = x.getImageData(Math.floor(c.x * W), Math.floor(c.y * H), Math.max(1, Math.floor(c.w * W)), Math.max(1, Math.floor(c.h * H))).data;
    const hist = new Uint32Array(256);
    let n = 0;
    for (let i = 0; i < d.length; i += 16) { hist[Math.round(0.299 * d[i] + 0.587 * d[i + 1] + 0.114 * d[i + 2])]++; n++; }
    const pct = (q) => { let s = 0; for (let v = 0; v < 256; v++) { s += hist[v]; if (s >= n * q) return v; } return 255; };
    const lo = pct(0.005), hi = pct(0.995);
    // níveis pela metade do caminho, para não estourar as cores
    MT.ed.niveis = hi - lo > 40 ? { lo: Math.round(Math.min(lo, 60) * 0.5), hi: Math.round(255 - (255 - Math.max(hi, 195)) * 0.5) } : null;
    MT.ed.brilho = 0; MT.ed.contraste = 6; MT.ed.saturacao = 12; MT.ed.calor = 0; MT.ed.nitidez = 35;
    mostrarValores(); refazerCores();
    falar('Foto embelezada: cores e contraste realçados e mais nitidez. Dá para ajustar cada um nos controles.');
  };

  // ------------------------------------------------------------ guardar
  function gerarFinal() {
    const e = MT.ed, c = e.corte;
    const t1 = tamanhoRodado(1);
    const maior = Math.max(c.w * t1.W, c.h * t1.H);
    const alvo = e.tamanho || 0;
    // o lado maior do recorte não passa de 4000 pontos, para caber na memória do celular
    const esc = Math.min(1, alvo ? alvo / maior : 1, 4000 / maior);
    const rod = rodado(esc);
    const cw = Math.max(1, Math.round(c.w * rod.width)), ch = Math.max(1, Math.round(c.h * rod.height));
    const out = document.createElement('canvas'); out.width = cw; out.height = ch;
    out.getContext('2d').drawImage(rod, -Math.round(c.x * rod.width), -Math.round(c.y * rod.height));
    rod.width = rod.height = 1;
    aplicar(out, e);
    return out.toDataURL('image/jpeg', 0.92);
  }
  function guardar(depoisDisso) {
    const b = baralho(), c = acharCarta(b, MT.editando);
    if (!c || !MT.img) { falar('A foto ainda não abriu.', true); return; }
    const nome = $('mt-nome').value.trim();
    if (!nome) { falar('Escreva o nome da carta.', true); $('mt-nome').focus(); return; }
    c.nome = nome;
    c.edicao = JSON.parse(JSON.stringify(MT.ed));
    delete c.ajuste; delete c.ajusteTirada;
    if (!salvarBaralho(b)) return;
    MT.depois = depoisDisso;
    for (const id of ['mt-proxima', 'mo-guardar']) $(id).disabled = true;
    falar('Guardando a foto.');
    setTimeout(() => {
      try { A.guardarEditada(b.id, c.id, gerarFinal()); }
      catch (err) { for (const id of ['mt-proxima', 'mo-guardar']) $(id).disabled = false; falar('Não consegui montar a foto: ' + err.message, true); }
    }, 50);
  }
  $('mt-proxima').onclick = () => guardar(MT.soEditar ? 'voltar' : 'proxima');
  $('mo-guardar').onclick = () => guardar('ficar');
  window.editadaGuardada = (bid, cid, infoJson, erro) => {
    for (const id of ['mt-proxima', 'mo-guardar']) $(id).disabled = false;
    if (!infoJson) { falar('Não consegui guardar a foto: ' + erro, true); return; }
    carregarBaralhos();
    const b = acharBaralho(bid), c = acharCarta(b, cid);
    try { const i = JSON.parse(infoJson); if (c && i.w && i.h) { c.tamanhoFoto = i.w + ' por ' + i.h; salvarBaralho(b); } } catch (e) { /* sem tamanho */ }
    const nome = c ? c.nome : 'a carta';
    if (MT.depois === 'voltar') { MT.soEditar = false; falar('Foto de ' + nome + ' guardada.', true); voltar(); return; }
    if (MT.depois === 'ficar') { falar('Foto de ' + nome + ' guardada. Pode continuar editando.', true); return; }
    const prox = proximaSemFoto(b);
    mostrarCaptura('Guardei ' + nome + '. ' + (prox ? 'Próxima: ' + prox.nome + '. Toque em Tirar foto.' : b.cartas.length ? 'Todas as cartas têm foto. Se acabou, toque em Baralho concluído; se o baralho tem mais cartas, tire a foto de uma carta nova.' : ''));
  };

  $('mt-concluido').onclick = () => {
    const b = baralho();
    falar('Baralho ' + b.nome + ' concluído, com ' + b.cartas.length + (b.cartas.length === 1 ? ' carta' : ' cartas') + '. Para usar nas tiragens, toque em Usar este baralho.', true);
    MT.soEditar = false;
    voltar();
  };

  window.addEventListener('resize', () => { if (telaAtual === 'montagem' && MT.prevAj) depois(desenhar); });
})();
