// Divulgação do combo (Experimentos, chave "combo"): textos prontos para WhatsApp, status, Instagram e Facebook, roteiro
// de vídeo curto e um cartão de imagem. Tudo editável antes de copiar ou mandar. Nada é enviado sozinho:
// a mensagem para cada consulente sai uma por vez, pelo botão Mandar do app, só para quem aceitou receber.
// Preço, nome e prazo ficam em branco até você preencher; linha sem dado não entra no texto (nunca sai "[preço]").
// Carregado depois de combo.js (usa COMBO_INCLUI e comboResumoIncluso).
'use strict';

(() => {
  const lab = (k) => !!(window.labAtivo && window.labAtivo(k));
  const limpa = (s) => String(s || '').replace(/\s+/g, ' ').trim();
  const cfg = () => { if (!CFG.combo) CFG.combo = {}; return CFG.combo; };
  const CAMPOS = ['nomeCombo', 'preco', 'prazo', 'pagar', 'contato', 'validade'];
  const AVISO = 'Consulta de reflexão e autoconhecimento, sem garantia de resultado. Não substitui orientação médica, jurídica ou financeira.';
  const HASHTAGS = '#tarot #oraculos #iching #mapaastral #numerologia #cabala #autoconhecimento #consultaonline';

  const TONS = {
    acolhedor: { oi: (n) => (n ? 'Oi, ' + n + '! Tudo bem?' : 'Oi! Tudo bem?'), chamada: 'Preparei uma novidade com carinho:', fecho: 'Se fizer sentido para você, é só me responder aqui.', video: 'Oi, tudo bem? Hoje eu quero te apresentar uma coisa que preparei com muito carinho.' },
    direto: { oi: (n) => (n ? 'Olá, ' + n + '.' : 'Olá.'), chamada: 'Novidade:', fecho: 'Quer saber mais? Responda esta mensagem.', video: 'Olá. Vou direto ao ponto: abri uma consulta completa.' },
    misterioso: { oi: (n) => (n ? n + ', as cartas andaram inquietas.' : 'As cartas andaram inquietas.'), chamada: 'Abri uma consulta diferente:', fecho: 'Se sentiu o chamado, responda aqui.', video: 'Tem coisa nova na mesa, e eu quero te mostrar.' }
  };

  const dados = () => {
    const c = cfg();
    return { nome: limpa(c.nomeCombo), preco: limpa(c.preco), prazo: limpa(c.prazo), pagar: limpa(c.pagar), contato: limpa(c.contato), validade: limpa(c.validade), tom: TONS[c.tom] ? c.tom : 'acolhedor', emojis: !!c.emojis };
  };
  /** "o Combo Luz" / "o combo completo do Ânima": o nome só entra se foi preenchido. */
  const comoSeChama = (d) => (d.nome ? (/combo/i.test(d.nome) ? 'o ' + d.nome : 'o combo ' + d.nome) : 'o combo completo do Ânima');
  const assinatura = () => { try { return typeof perfilAtual === 'function' && typeof nomeDoPerfil === 'function' ? limpa(nomeDoPerfil(perfilAtual())) : ''; } catch (e) { return ''; } };
  const linhasDeDados = (d) => [
    d.preco ? 'Valor: ' + d.preco + '.' : '', d.prazo ? 'Entrega: ' + d.prazo + '.' : '', d.validade ? 'Valendo até ' + d.validade + '.' : '',
    d.pagar ? 'Pagamento: ' + d.pagar + '.' : '', d.contato ? 'Contato: ' + d.contato + '.' : ''
  ].filter(Boolean);

  /** Os textos. `nomeCliente` só vale para a mensagem individual. */
  function comboTextos(d, nomeCliente) {
    const t = TONS[d.tom], nc = comoSeChama(d), inc = comboResumoIncluso(), dados = linhasDeDados(d);
    const enf = (s) => (d.emojis ? '✨ ' + s : s);
    const sai = assinatura();
    const individual = [
      enf(t.oi(nomeCliente || '')), '',
      t.chamada + ' ' + nc + '. Você me manda até 5 perguntas e eu jogo em todos os oráculos do Ânima, com ' + inc + '. Tudo volta organizado num arquivo só.',
      ...(dados.length ? [dados.join(' ')] : []), t.fecho,
      'Se não quiser receber mensagens de divulgação, é só me avisar que eu paro.', sai
    ].filter((x, i, a) => x !== '' || (a[i - 1] !== '' && i > 0)).join('\n').replace(/\n{3,}/g, '\n\n').trim();
    const status = [
      enf(limpa(nc.charAt(0).toUpperCase() + nc.slice(1)) + ' está aberto.'),
      'Até 5 perguntas, jogadas em todos os oráculos do Ânima, num arquivo só.', dados.join(' '),
      'Chame no privado.', AVISO
    ].filter(Boolean).join('\n');
    const legenda = [
      enf(limpa(nc.charAt(0).toUpperCase() + nc.slice(1)) + ': uma consulta completa.'), '',
      'Você traz até 5 perguntas. Eu jogo em todos os oráculos do Ânima e entrego tudo organizado:',
      ...COMBO_INCLUI.map((x) => '- ' + x.txt), '',
      dados.join(' '), 'Para pedir, chame no privado ou comente aqui.', '', AVISO, '', HASHTAGS
    ].filter((x, i, a) => x !== '' || (a[i - 1] !== '' && i > 0)).join('\n').trim();
    const roteiro = [
      'Roteiro de 30 segundos (fale em voz natural, sem pressa)', '',
      'Abertura, 5 segundos: ' + t.video,
      'Apresentação, 10 segundos: Eu montei ' + nc + '. Você manda até 5 perguntas, e eu jogo em todos os oráculos do Ânima: ' + inc + '.',
      'Como funciona, 8 segundos: Tudo volta para você organizado num arquivo só, para ler com calma.',
      'Chamada, 7 segundos: ' + (dados.length ? dados.join(' ') + ' ' : '') + 'Chame no privado.',
      'Na legenda: ' + AVISO
    ].join('\n');
    return [
      { id: 'zap', titulo: 'Mensagem de WhatsApp para uma pessoa', texto: individual },
      { id: 'status', titulo: 'Status e lista de transmissão', texto: status },
      { id: 'insta', titulo: 'Legenda para Instagram e Facebook', texto: legenda },
      { id: 'roteiro', titulo: 'Roteiro de vídeo curto (stories ou reels)', texto: roteiro }
    ];
  }

  // ------------------------------------------------------------ cartão de imagem
  function quebrar(ctx, texto, larg) {
    const linhas = []; let atual = '';
    limpa(texto).split(' ').forEach((p) => { const t = atual ? atual + ' ' + p : p; if (ctx.measureText(t).width > larg && atual) { linhas.push(atual); atual = p; } else atual = t; });
    if (atual) linhas.push(atual);
    return linhas;
  }
  function desenharCartao(d) {
    const cv = document.createElement('canvas'); cv.width = 1080; cv.height = 1350;
    const ctx = cv.getContext('2d');
    const cs = getComputedStyle(document.documentElement);
    const cor = (v, p) => limpa(cs.getPropertyValue(v)) || p;
    const g = ctx.createLinearGradient(0, 0, 0, 1350); g.addColorStop(0, cor('--fundo2', '#2b1c4a')); g.addColorStop(1, cor('--fundo', '#1d1530'));
    ctx.fillStyle = g; ctx.fillRect(0, 0, 1080, 1350);
    const ouro = cor('--borda', '#d4af37'), texto = cor('--texto', '#f6eedc');
    ctx.strokeStyle = ouro; ctx.lineWidth = 6; ctx.strokeRect(40, 40, 1000, 1270);
    ctx.textAlign = 'center'; ctx.fillStyle = ouro; ctx.font = '600 44px Georgia, serif'; ctx.fillText('Ânima', 540, 140);
    ctx.fillStyle = texto; ctx.font = '700 78px Georgia, serif';
    let y = 270;
    quebrar(ctx, d.nome || 'Combo completo', 900).forEach((l) => { ctx.fillText(l, 540, y); y += 92; });
    ctx.font = '400 40px Georgia, serif'; ctx.fillStyle = ouro; ctx.fillText('Até 5 perguntas, todos os oráculos', 540, y + 10); y += 90;
    ctx.fillStyle = texto; ctx.font = '400 38px Georgia, serif'; ctx.textAlign = 'left';
    COMBO_INCLUI.forEach((x) => { const ls = quebrar(ctx, x.txt, 820); ls.forEach((l, i) => { ctx.fillText((i ? '   ' : '• ') + l, 100, y); y += 52; }); y += 14; });
    ctx.textAlign = 'center'; ctx.fillStyle = ouro; ctx.font = '600 44px Georgia, serif'; y = Math.max(y + 30, 1010);
    [d.preco ? 'Valor: ' + d.preco : '', d.prazo ? 'Entrega: ' + d.prazo : '', d.validade ? 'Até ' + d.validade : '', d.contato].filter(Boolean).forEach((l) => { quebrar(ctx, l, 900).forEach((x) => { ctx.fillText(x, 540, y); y += 58; }); });
    return cv.toDataURL('image/jpeg', 0.9);
  }
  const descricaoCartao = (d) => 'Cartão de divulgação: ' + (d.nome || 'Combo completo') + ', até 5 perguntas em todos os oráculos do Ânima, com ' + comboResumoIncluso() + '.' + (d.preco ? ' Valor ' + d.preco + '.' : '');

  // ------------------------------------------------------------ a tela
  function copiar(texto) {
    if (A.copiarTexto && A.copiarTexto(texto)) { falar('Copiado.'); return; }
    if (navigator.clipboard) navigator.clipboard.writeText(texto).then(() => falar('Copiado.')).catch(() => falar('Não consegui copiar. Use Mandar.', true));
    else falar('Não consegui copiar. Use Mandar.', true);
  }
  function desenharSaidas() {
    const d = dados(), box = $('cd-saidas'); box.innerHTML = '';
    comboTextos(d, '').forEach((s) => {
      const h = document.createElement('h3'); h.id = 'cd-h-' + s.id; h.textContent = s.titulo;
      const ta = document.createElement('textarea'); ta.id = 'cd-t-' + s.id; ta.rows = 9; ta.value = s.texto; ta.setAttribute('aria-labelledby', h.id);
      const mk = (rot, nomeCompleto, fn) => { const b = document.createElement('button'); b.type = 'button'; b.textContent = rot; b.setAttribute('aria-label', nomeCompleto + ': ' + s.titulo); b.onclick = fn; return b; };
      box.appendChild(h); box.appendChild(ta);
      box.appendChild(mk('Copiar', 'Copiar o texto', () => copiar(ta.value)));
      box.appendChild(mk('Mandar', 'Mandar o texto', () => A.mandarTexto(ta.value)));
      box.appendChild(mk('Ouvir', 'Ouvir o texto', () => falar(ta.value, true)));
    });
    const h = document.createElement('h3'); h.id = 'cd-h-cartao'; h.textContent = 'Cartão de imagem'; box.appendChild(h);
    const img = document.createElement('img'); img.id = 'cd-cartao'; img.className = 'previa'; img.alt = descricaoCartao(d); img.src = desenharCartao(d); box.appendChild(img);
    const bm = document.createElement('button'); bm.type = 'button'; bm.textContent = 'Mandar a imagem'; bm.onclick = () => A.mandarImagem(img.src, comboTextos(d, '')[1].texto, 'combo-anima.jpg'); box.appendChild(bm);
    const bg = document.createElement('button'); bg.type = 'button'; bg.textContent = 'Guardar a imagem na galeria'; bg.onclick = () => A.guardarImagem(img.src, 'combo-anima.jpg'); box.appendChild(bg);
    const faltam = [!d.nome && 'nome do combo', !d.preco && 'preço', !d.prazo && 'prazo'].filter(Boolean);
    $('cd-faltam').textContent = faltam.length ? 'Ainda em branco: ' + faltam.join(', ') + '. Os textos saem sem essas linhas.' : 'Todos os dados principais preenchidos.';
  }
  const diasDesde = (t) => Math.max(0, Math.floor((Date.now() - t) / 86400000));
  function desenharLista() {
    const ul = $('cd-lista'); ul.innerHTML = '';
    const aceitam = consulentes.filter((c) => c.aceita).map((c) => {
      const ultima = csConsultasDe(c.id).reduce((m, q) => Math.max(m, q.data || 0), 0);
      return { c, ultima };
    }).sort((a, b) => a.ultima - b.ultima);
    $('cd-lista-vazio').hidden = aceitam.length > 0;
    aceitam.forEach(({ c, ultima }) => {
      const li = document.createElement('li'), b = document.createElement('button'); b.type = 'button';
      const info = (ultima ? 'última consulta há ' + csPlural(diasDesde(ultima), 'dia', 'dias') : 'sem consulta ainda') + (c.divulgadoEm ? ', mensagem mandada em ' + csData(c.divulgadoEm) : '');
      b.textContent = 'Mandar para ' + c.nome + ' (' + info + ')';
      b.onclick = () => {
        const texto = comboTextos(dados(), c.nome.split(' ')[0])[0].texto;
        A.mandarTexto(texto);
        c.divulgadoEm = Date.now(); csSalvarC();
        falar('Escolha o app para mandar a ' + c.nome + '. Quando voltar, o próximo está na lista.');
        setTimeout(desenharLista, 400);
      };
      li.appendChild(b); ul.appendChild(li);
    });
  }

  PREPARAR['combo-divulga'] = () => {
    const c = cfg();
    CAMPOS.forEach((k) => { $('cd-' + k).value = c[k] || ''; });
    $('cd-tom').value = TONS[c.tom] ? c.tom : 'acolhedor';
    $('cd-emojis').checked = !!c.emojis;
    desenharSaidas(); desenharLista();
  };
  CAMPOS.forEach((k) => $('cd-' + k).addEventListener('change', () => { cfg()[k] = limpa($('cd-' + k).value); salvarCfg(); desenharSaidas(); }));
  $('cd-tom').onchange = () => { cfg().tom = $('cd-tom').value; salvarCfg(); desenharSaidas(); falar('Textos refeitos no tom ' + $('cd-tom').selectedOptions[0].textContent.toLowerCase() + '.'); };
  $('cd-emojis').onchange = () => { cfg().emojis = $('cd-emojis').checked; salvarCfg(); desenharSaidas(); };

  // caixa "aceita receber divulgação" na ficha do consulente (só com a chave ligada)
  const prepararFichaAntes = PREPARAR.consulente;
  PREPARAR.consulente = () => {
    if (prepararFichaAntes) prepararFichaAntes();
    let l = $('cn-aceita-rotulo');
    if (!l) {
      l = document.createElement('label'); l.className = 'marca'; l.id = 'cn-aceita-rotulo';
      l.innerHTML = '<input type="checkbox" id="cn-aceita"> Aceita receber mensagens de divulgação';
      const ref = $('cn-notas');
      ref.parentNode.insertBefore(l, ref.nextSibling);
      $('cn-aceita').onchange = () => { const x = csConsulente(csVendoC); if (x) { x.aceita = $('cn-aceita').checked; csSalvarC(); falar($('cn-aceita').checked ? 'Marcado: aceita divulgação.' : 'Desmarcado.'); } };
    }
    l.hidden = !lab('combo');
    const x = csConsulente(csVendoC); $('cn-aceita').checked = !!(x && x.aceita);
  };

  window.ComboDivulga = { textos: (nome) => comboTextos(dados(), nome || ''), dados };
})();
