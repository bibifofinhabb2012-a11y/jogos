// Experimentos: ideias novas, cada uma atrás de uma chave em Ajustes, Experimentos. Tudo desligado por padrão,
// então quem não ligar nada continua com o app como estava. Carrega por último (depois de sons-oraculos.js,
// que também escuta a gravação). Ideias vindas do estudo de um editor de áudio e vídeo acessível.
(() => {
  const ITENS = [
    { k: 'passo', nome: 'Falar o valor a cada passo das barras', ajuda: 'Ao mexer numa barra de volume, força ou tempo, o app fala o valor novo a cada passo, sem esperar soltar. Se a Roda de ações estiver ligada, ela fala no lugar desta.' },
    { k: 'desfazer', nome: 'Desfazer a última ação no diário', ajuda: 'Guarda o que havia antes de cada mudança no diário, nas fichas e nos mapas. Aparece o botão Desfazer última ação nessas telas, e ele diz o que voltou. Vale até fechar o app.' },
    { k: 'rascunho', nome: 'Guardar rascunho da nova tiragem', ajuda: 'Se você sair da tela Nova tiragem com o nome do consulente preenchido, o app guarda e pergunta se quer continuar quando voltar.' },
    { k: 'dica', nome: 'Dica falada ao abrir cada tela', ajuda: 'Uma frase curta, uma vez por tela em cada vez que o app abre. Desligue quando já souber o caminho.' },
    { k: 'marcador', nome: 'Marcar tiragens no diário', ajuda: 'Cada tiragem guardada ganha o botão Marcar, e a lista ganha Ir para a próxima marcada. A marca é falada junto do nome.' },
    { k: 'vibraBotao', nome: 'Vibração leve ao tocar nos botões', ajuda: 'Uma vibração curta em todo botão tocado, separada da vibração das cartas.' },
    { k: 'gravarLeitura', nome: 'Gravar a leitura em áudio, com contagem', ajuda: 'Na mesa aparece Gravar a leitura em áudio: contagem de 3 até 1 que dá para cancelar, depois grava até você parar (no máximo 10 minutos). Ouvir e Apagar ficam ao lado.' },
    { k: 'erroMotivo', nome: 'Avisos de erro com o motivo provável', ajuda: 'Troca os avisos curtos de erro (guardar baralho, abrir foto, guardar senha) por versões que dizem a causa mais provável e o que fazer.' },
    { k: 'falaCarta', nome: 'Minha voz em cada carta do baralho próprio', ajuda: 'Na tela da carta aparece Gravar minha voz (até 10 segundos). Na tiragem, a gravação toca logo depois da fala do nome e a descrição escrita deixa de ser lida.' },
    { k: 'roda', nome: 'Roda de ações', ajuda: 'Um botão Ações em toda tela. Quem enxerga toca e vê a roda; no TalkBack, o botão Ações tem um menu de ações (passe o dedo para cima ou para baixo nele) com o que a tela faz. Nas barras: Avançar, Voltar, passo maior e menor, ir ao fim, e os botões de volume andam a barra enquanto ela tem o foco. O passo de cada barra fica guardado.' },
    { k: 'rodaEsconde', nome: 'Esconder os botões que já estão na roda', ajuda: 'Só vale com a Roda de ações ligada. Tira da tela os botões repetidos (desfazer, trocar o baralho do gesto, recomeçar a tiragem); eles continuam nas ações.' },
    { k: 'rodaEsquerda', nome: 'Botão Ações no lado esquerdo', ajuda: 'Só vale com a Roda de ações ligada. Troca o lado do botão Ações, para quem usa o celular com a mão esquerda.' },
    { k: 'combo', nome: 'Combo completo e divulgação', ajuda: 'Aparece o botão Combo completo na tela inicial: joga em todos os oráculos de uma vez para um consulente, com a ficha e até 5 perguntas, e guarda numa consulta. Também liga a tela Divulgar o combo (textos para WhatsApp e redes) e a caixa Aceita receber mensagens de divulgação na ficha do consulente.' },
    { k: 'comboMini', nome: 'Minitelas no combo', ajuda: 'No combo, o que você joga (cartas, I Ching e outros oráculos) aparece numa minitela dentro do próprio combo, com um botão Jogar, em vez de abrir a tela de cada oráculo. Só vale com o Combo completo ligado.' },
    { k: 'vozKendra', nome: 'Áudio da leitura com voz do Kendra', ajuda: 'No Android com o Kendra instalado. Na sinastria e no arquivo da consulta aparece Áudio da leitura: escolha a voz, gere, ouça e mande junto com o PDF.' },
    { k: 'atualiza', nome: 'Falar o que mudou depois de atualizar', ajuda: 'Na primeira abertura depois de atualizar, fala a versão nova e tenta ler as novidades. O aviso de versão nova também lê as novidades, quando o site as traz.' }
  ];
  const lab = (k) => !!(CFG.lab && CFG.lab[k]);
  window.labAtivo = lab;
  const estado = () => { if (!CFG.lab) CFG.lab = {}; return CFG.lab; };
  const dados = (k) => { const e = estado(); if (!e[k + 'Dados']) e[k + 'Dados'] = {}; return e[k + 'Dados']; };
  const vibrarBotao = () => { try { if (A.vibrar) A.vibrar(18); } catch (e) { /* sem vibrador */ } };
  const hash = (s) => { let h = 5381; for (let i = 0; i < s.length; i++) h = ((h * 33) ^ s.charCodeAt(i)) >>> 0; return h.toString(36); };

  // Erros com o motivo provável (usado também por app.js, montagem.js e diario-bloqueio.js)
  window.labMotivo = (texto, motivo) => (lab('erroMotivo') ? texto + ' ' + motivo : texto);

  // ------------------------------------------------------------ tela de Experimentos
  function montarTela() {
    const box = $('lab-lista');
    box.innerHTML = '';
    ITENS.forEach((it) => {
      const l = document.createElement('label'); l.className = 'marca';
      const c = document.createElement('input'); c.type = 'checkbox'; c.id = 'lab-' + it.k; c.checked = lab(it.k);
      c.setAttribute('aria-describedby', 'lab-' + it.k + '-d');
      c.onchange = () => {
        estado()[it.k] = c.checked; salvarCfg();
        falar(it.nome + (c.checked ? ', ligado.' : ', desligado.'));
        atualizarBotoes();
      };
      l.appendChild(c); l.appendChild(document.createTextNode(' ' + it.nome));
      const p = document.createElement('p'); p.className = 'ajuda'; p.id = 'lab-' + it.k + '-d'; p.textContent = it.ajuda;
      box.appendChild(l); box.appendChild(p);
    });
  }
  const prepararAntes = PREPARAR['aj-lab'];
  PREPARAR['aj-lab'] = () => { if (prepararAntes) prepararAntes(); montarTela(); };

  // ------------------------------------------------------------ 1. passo falado nas barras
  let passoRelogio = 0;
  document.addEventListener('input', (e) => {
    const el = e.target;
    if (!lab('passo') || lab('roda') || !el || el.type !== 'range') return;
    clearTimeout(passoRelogio);
    passoRelogio = setTimeout(() => falar(el.getAttribute('aria-valuetext') || (el.value + '')), 160);
  });

  // ------------------------------------------------------------ 6. vibração leve nos botões
  document.addEventListener('click', (e) => { if (lab('vibraBotao') && e.target.closest && e.target.closest('button')) vibrarBotao(); }, true);

  // ------------------------------------------------------------ 2. desfazer no diário
  const pilha = [];
  const SEGURAS = /^tarot\.(historico|consulent|mapas|material|diario|sinastria)/;
  const NOMES = { historico: 'as tiragens guardadas', consulent: 'as fichas dos consulentes', mapas: 'os mapas astrais', material: 'os materiais', diario: 'o diário', sinastria: 'as sinastrias' };
  const nomeDe = (chave) => { const m = Object.keys(NOMES).find((k) => chave.indexOf('tarot.' + k) === 0); return m ? NOMES[m] : 'os dados'; };
  window.labAntes = (chave) => {
    if (!lab('desfazer') || !SEGURAS.test(chave)) return;
    const real = chaveReal(chave), agora = Date.now(), topo = pilha[pilha.length - 1];
    if (topo && topo.real === real && agora - topo.t < 4000) { topo.t = agora; return; } // digitação seguida vira um passo só
    pilha.push({ real, chave, antigo: localStorage.getItem(real), t: agora });
    if (pilha.length > 15) pilha.shift();
    atualizarBotoes();
  };
  function desfazer() {
    const p = pilha.pop();
    if (!p) { falar('Nada para desfazer.', true); return; }
    if (p.antigo == null) localStorage.removeItem(p.real); else localStorage.setItem(p.real, p.antigo);
    if (p.chave === 'tarot.historico') historico = guardado('tarot.historico', []);
    const resto = pilha.length ? ' Ainda dá para desfazer mais ' + pilha.length + '.' : ' Nada mais para desfazer.';
    falar('Desfeito: voltaram ' + nomeDe(p.chave) + ' ao que eram antes.' + resto, true);
    atualizarBotoes();
    if (p.chave === 'tarot.historico') { if (telaAtual === 'historico') PREPARAR.historico(); return; }
    if (telaAtual !== 'ajustes' && !String(telaAtual).startsWith('aj-')) setTimeout(() => (A.recarregar ? A.recarregar() : location.reload()), 1800);
  }
  const TELAS_DESFAZER = ['historico', 'consulentes', 'consulente', 'aj-lab'];
  function atualizarBotoes() {
    TELAS_DESFAZER.forEach((t) => {
      const tela = $('tela-' + t); if (!tela) return;
      let b = tela.querySelector('.lab-desfazer');
      if (!b) {
        b = document.createElement('button'); b.className = 'lab-desfazer'; b.type = 'button'; b.onclick = desfazer;
        tela.insertBefore(b, tela.children[1] || null);
      }
      b.textContent = 'Desfazer última ação (' + pilha.length + ')';
      b.hidden = !(lab('desfazer') && pilha.length);
    });
    const g = $('tela-mesa') && $('tela-mesa').querySelector('.lab-gravacao'); if (g) g.hidden = !lab('gravarLeitura');
  }

  // ------------------------------------------------------------ 3. rascunho da nova tiragem
  const CAMPOS_ESCOLHA = ['e-baralho', 'e-tiragem', 'e-cliente', 'e-qtd', 'e-porlinha'];
  const guardarRascunho = () => {
    if (!lab('rascunho') || telaAtual !== 'escolha') return;
    const r = {}; CAMPOS_ESCOLHA.forEach((id) => { r[id] = $(id).value; });
    if (r['e-cliente'].trim()) localStorage.setItem('tarot.rascunho', JSON.stringify(r)); else localStorage.removeItem('tarot.rascunho');
  };
  CAMPOS_ESCOLHA.forEach((id) => { $(id).addEventListener('input', guardarRascunho); $(id).addEventListener('change', guardarRascunho); });
  const escolhaAntes = PREPARAR.escolha;
  PREPARAR.escolha = async () => {
    if (escolhaAntes) escolhaAntes();
    if (!lab('rascunho')) return;
    let r = null; try { r = JSON.parse(localStorage.getItem('tarot.rascunho')); } catch (e) { r = null; }
    if (!r || !r['e-cliente']) return;
    const sim = await perguntar('Continuar o rascunho salvo? Consulente: ' + r['e-cliente'] + '.', { sim: 'Continuar rascunho', nao: 'Apagar rascunho' });
    if (sim) {
      CAMPOS_ESCOLHA.forEach((id) => { const el = $(id); const ok = id === 'e-cliente' || [...(el.options || [])].some((o) => o.value === r[id]) || !el.options; if (ok) el.value = r[id]; });
      CAMPOS_ESCOLHA.forEach((id) => $(id).dispatchEvent(new Event('change')));
      falar('Rascunho de ' + r['e-cliente'] + ' de volta.');
      $('e-cliente').focus();
    } else { localStorage.removeItem('tarot.rascunho'); falar('Rascunho apagado.'); }
  };

  // ------------------------------------------------------------ 4. dica falada por tela (e limpeza do rascunho)
  const DICAS = {
    inicio: 'Dica: Nova tiragem escolhe baralho e tiragem. As novidades para testar ficam em Ajustes, Experimentos.',
    escolha: 'Dica: o nome do consulente é opcional; com ele preenchido, o app guarda um rascunho se você sair, se esse experimento estiver ligado.',
    mesa: 'Dica: toque em Tirar a carta, ou sacuda o celular se os gestos estiverem ligados. Cada carta tirada é falada na hora.',
    historico: 'Dica: cada tiragem guardada abre em leitura, sem mexer nas cartas.',
    carta: 'Dica: o nome é lido na tiragem; a descrição, se existir, vai junto, e minha voz pode substituir a descrição escrita.',
    ajustes: 'Dica: cada grupo de ajustes é uma tela. Experimentos liga e desliga as novidades.',
    baralhos: 'Dica: abra um baralho próprio para dar nome, descrição e foto a cada carta.',
    mapa: 'Dica: escolha a cidade na lista; para outra cidade do Brasil use o campo de busca.'
  };
  const vistas = new Set();
  const irAntes = ir;
  ir = function (nome, semPilha) {
    if (telaAtual === 'escolha' && ['mesa', 'embaralhar'].includes(nome)) localStorage.removeItem('tarot.rascunho');
    const r = irAntes(nome, semPilha);
    atualizarBotoes();
    if (lab('dica') && DICAS[nome] && !vistas.has(nome)) { vistas.add(nome); setTimeout(() => { if (telaAtual === nome) falar(DICAS[nome]); }, 2200); }
    return r;
  };

  // ------------------------------------------------------------ 5. marcadores no diário
  const historicoAntes = PREPARAR.historico;
  PREPARAR.historico = () => {
    historicoAntes();
    const antigoBloco = $('lab-marcas'); if (antigoBloco) antigoBloco.remove();
    if (!lab('marcador')) return;
    const ul = $('hist-lista');
    [...ul.children].forEach((li, i) => {
      const h = historico[i]; if (!h) return;
      const bt = li.querySelector('button');
      if (h.marcada) bt.textContent = 'Marcada. ' + bt.textContent;
      const m = document.createElement('button'); m.type = 'button'; m.className = 'lab-marcar';
      m.textContent = h.marcada ? 'Tirar a marca desta tiragem' : 'Marcar esta tiragem';
      m.setAttribute('aria-label', (h.marcada ? 'Tirar a marca da tiragem ' : 'Marcar a tiragem ') + bt.textContent.replace(/^Marcada\. /, ''));
      m.onclick = () => { h.marcada = !h.marcada; guardar('tarot.historico', historico); PREPARAR.historico(); falar(h.marcada ? 'Marcada.' : 'Marca tirada.'); const novo = $('hist-lista').children[i]; if (novo) novo.querySelector('.lab-marcar').focus(); };
      li.appendChild(m);
    });
    const total = historico.filter((h) => h.marcada).length;
    const prox = document.createElement('button'); prox.type = 'button'; prox.id = 'lab-marcas';
    prox.textContent = 'Ir para a próxima marcada (' + total + ')';
    prox.disabled = !total;
    prox.onclick = () => {
      const lis = [...$('hist-lista').children];
      const idx = lis.map((li, i) => (historico[i] && historico[i].marcada ? i : -1)).filter((i) => i >= 0);
      if (!idx.length) { falar('Nenhuma tiragem marcada.', true); return; }
      const pos = idx.find((i) => i > (window.labMarcaAtual == null ? -1 : window.labMarcaAtual));
      const alvo = pos == null ? idx[0] : pos; window.labMarcaAtual = alvo;
      const bt = lis[alvo].querySelector('button'); bt.focus();
      falar('Marcada ' + (idx.indexOf(alvo) + 1) + ' de ' + idx.length + '.');
    };
    $('tela-historico').insertBefore(prox, $('hist-lista'));
  };

  // ------------------------------------------------------------ 7. gravar a leitura em áudio (com contagem)
  let contagem = null, gravandoLeitura = false, pendenteLeitura = false, gravandoFala = null;
  const idLeitura = () => (leituraNaMesa && (leituraNaMesa.id || leituraNaMesa.data)) || 'atual';
  const tocar = (url) => { try { const a = new Audio(url); a.play().catch(() => falar('Não consegui tocar a gravação: o Android recusou abrir o arquivo.', true)); return a; } catch (e) { falar('Não consegui tocar a gravação.', true); return null; } };
  function montarGravacao() {
    const mesa = $('tela-mesa'); if (!mesa || mesa.querySelector('.lab-gravacao')) return;
    const box = document.createElement('div'); box.className = 'lab-gravacao'; box.hidden = !lab('gravarLeitura');
    box.innerHTML = '<button type="button" id="lab-grav"></button><button type="button" id="lab-ouvir-grav" hidden>Ouvir a gravação desta leitura</button><button type="button" id="lab-apagar-grav" hidden>Apagar a gravação desta leitura</button>';
    mesa.insertBefore(box, mesa.children[2] || null);
    $('lab-grav').onclick = gravarOuParar;
    $('lab-ouvir-grav').onclick = () => { const g = dados('leituras')[idLeitura()]; if (g) { falar('Tocando a gravação.'); tocar(g.url); } };
    $('lab-apagar-grav').onclick = async () => {
      const g = dados('leituras')[idLeitura()]; if (!g) return;
      if (!(await perguntar('Apagar a gravação desta leitura? Não dá para recuperar.', { sim: 'Apagar gravação' }))) { $('lab-apagar-grav').focus(); return; }
      A.apagarArquivoPerfil(perfilId, g.arq); delete dados('leituras')[idLeitura()]; salvarCfg(); rotuloGravacao(); falar('Gravação apagada.', true); $('lab-grav').focus();
    };
    rotuloGravacao();
  }
  function rotuloGravacao() {
    if (!$('lab-grav')) return;
    const tem = !!dados('leituras')[idLeitura()];
    $('lab-grav').textContent = gravandoLeitura ? 'Parar gravação' : contagem ? 'Cancelar contagem' : tem ? 'Gravar de novo a leitura em áudio' : 'Gravar a leitura em áudio';
    $('lab-ouvir-grav').hidden = !tem; $('lab-apagar-grav').hidden = !tem;
  }
  function gravarOuParar() {
    if (!A.gravarSomDe) { falar('Gravar a leitura precisa da versão nova do app no celular.', true); return; }
    if (gravandoLeitura) { A.pararGravacao(); return; }
    if (contagem) { clearTimeout(contagem); contagem = null; rotuloGravacao(); falar('Contagem cancelada. Nada foi gravado.', true); return; }
    if (gravandoFala) { falar('Já estou gravando uma voz de carta. Pare essa gravação primeiro.', true); return; }
    let n = 3;
    const passo = () => {
      if (n > 0) { falar(String(n), true); vibrarBotao(); n -= 1; contagem = setTimeout(passo, 1000); return; }
      contagem = null; pendenteLeitura = true;
      A.gravarSomDe(perfilId, 'som-leitura-' + Date.now().toString(36));
    };
    falar('Gravo em 3 segundos. Toque de novo para cancelar.', true);
    contagem = setTimeout(passo, 1800); rotuloGravacao();
  }
  const mesaAntes = PREPARAR.mesa;
  PREPARAR.mesa = () => { mesaAntes(); montarGravacao(); rotuloGravacao(); };

  // ------------------------------------------------------------ 9. minha voz em cada carta (baralho próprio)
  const chaveVoz = (bid, cid) => bid + '/' + cid;
  window.labTemVoz = (l, c) => lab('falaCarta') && !!c && !!dados('vozes')[chaveVoz(c.b || l.baralhoId, c.id)];
  window.labVozCarta = (l, pos) => {
    const c = l.cartas[pos]; if (!window.labTemVoz(l, c)) return;
    const v = dados('vozes')[chaveVoz(c.b || l.baralhoId, c.id)];
    const espera = 700 + textoPosicao(l, pos).length * 62; // a fala do nome termina antes da voz entrar
    setTimeout(() => tocar(v.url), Math.min(espera, 9000));
  };
  function montarVoz() {
    const tela = $('tela-carta'); if (!tela || tela.querySelector('.lab-voz')) return;
    const box = document.createElement('div'); box.className = 'lab-voz';
    box.innerHTML = '<h3>Minha voz nesta carta</h3><button type="button" id="lab-voz-grav">Gravar minha voz nesta carta</button><button type="button" id="lab-voz-ouvir" hidden>Ouvir minha voz desta carta</button><button type="button" id="lab-voz-apagar" hidden>Apagar minha voz desta carta</button><p class="ajuda" id="lab-voz-ajuda">Grava até 10 segundos. Na tiragem, a voz toca depois do nome e a descrição escrita deixa de ser lida.</p>';
    tela.insertBefore(box, $('ct-estado'));
    $('lab-voz-grav').onclick = () => {
      if (!A.gravarSomDe) { falar('Gravar a voz precisa da versão nova do app no celular.', true); return; }
      if (gravandoFala) { A.pararGravacao(); return; }
      if (gravandoLeitura || contagem) { falar('Já estou gravando a leitura. Pare essa gravação primeiro.', true); return; }
      gravandoFala = { chave: chaveVoz(ctEditando.b, ctEditando.c), arq: 'som-fala-' + hash(chaveVoz(ctEditando.b, ctEditando.c)), pendente: true };
      falar('Preparando o microfone.'); A.gravarSomDe(perfilId, gravandoFala.arq);
    };
    $('lab-voz-ouvir').onclick = () => { const v = dados('vozes')[chaveVoz(ctEditando.b, ctEditando.c)]; if (v) { falar('Tocando.'); tocar(v.url); } };
    $('lab-voz-apagar').onclick = async () => {
      const k = chaveVoz(ctEditando.b, ctEditando.c), v = dados('vozes')[k]; if (!v) return;
      if (!(await perguntar('Apagar a sua voz desta carta?', { sim: 'Apagar voz' }))) { $('lab-voz-apagar').focus(); return; }
      A.apagarArquivoPerfil(perfilId, v.arq); delete dados('vozes')[k]; salvarCfg(); estadoVoz(); falar('Voz apagada.', true); $('lab-voz-grav').focus();
    };
  }
  function estadoVoz() {
    const b = acharBaralho(baralhoAberto), box = $('tela-carta').querySelector('.lab-voz'); if (!box) return;
    box.hidden = !lab('falaCarta') || !b || !!b.embutido;
    const tem = !!dados('vozes')[chaveVoz(ctEditando.b, ctEditando.c)];
    $('lab-voz-grav').textContent = gravandoFala ? 'Parar gravação da voz' : tem ? 'Gravar de novo minha voz nesta carta' : 'Gravar minha voz nesta carta';
    $('lab-voz-ouvir').hidden = !tem; $('lab-voz-apagar').hidden = !tem;
  }
  const cartaAntes = PREPARAR.carta;
  PREPARAR.carta = () => { cartaAntes(); if (telaAtual === 'carta' && ctEditando) { montarVoz(); estadoVoz(); } };

  // retorno da gravação (a página de sons já escuta o mesmo retorno: cuidar para não deixar o dela pegar o nosso)
  const comecouAntes = window.gravacaoComecou, pAntes = window.gravacaoParou;
  window.gravacaoComecou = (erro) => {
    if (pendenteLeitura || (gravandoFala && gravandoFala.pendente)) {
      const fala = !!gravandoFala;
      if (erro) { pendenteLeitura = false; gravandoFala = null; falar(erro, true); rotuloGravacao(); if ($('lab-voz-grav')) estadoVoz(); return; }
      if (fala) { gravandoFala.pendente = false; falar('Gravando. Toque em Parar gravação da voz, ou espere 10 segundos.', true); estadoVoz(); }
      else { pendenteLeitura = false; gravandoLeitura = true; falar('Gravando. Toque em Parar gravação para terminar. Para sozinha em 10 minutos.', true); rotuloGravacao(); }
      return;
    }
    if (comecouAntes) comecouAntes(erro);
  };
  window.gravacaoParou = (url, erro, arq) => {
    if (gravandoLeitura && arq && arq.indexOf('som-leitura') === 0) {
      gravandoLeitura = false;
      if (erro) { falar(erro, true); rotuloGravacao(); return; }
      dados('leituras')[idLeitura()] = { url, arq, data: Date.now() }; salvarCfg(); rotuloGravacao();
      falar('Gravação guardada. Toque em Ouvir a gravação desta leitura para conferir.', true); return;
    }
    if (gravandoFala && arq && arq.indexOf('som-fala') === 0) {
      const g = gravandoFala; gravandoFala = null;
      if (erro) { falar(erro, true); estadoVoz(); return; }
      dados('vozes')[g.chave] = { url, arq: g.arq, data: Date.now() }; salvarCfg(); estadoVoz();
      falar('Voz guardada. Tocando como vai ficar.', true); setTimeout(() => tocar(url), 900); return;
    }
    if (pAntes) pAntes(url, erro, arq);
  };

  // ------------------------------------------------------------ 10. falar o que mudou ao atualizar
  const verificadaAntes = window.atualizacaoVerificada;
  if (verificadaAntes) window.atualizacaoVerificada = (json, erro) => {
    verificadaAntes(json, erro);
    if (!lab('atualiza') || !json) return;
    let j = {}; try { j = JSON.parse(json); } catch (e) { j = {}; }
    const nv = j.novidades || j.notas || j.changelog;
    if (nv && Number(j.versionCode) > Number(j.instalada || A.versaoNumero())) setTimeout(() => falar('O que muda na versão ' + j.versionName + ': ' + String(nv).slice(0, 600)), 3500);
  };
  function avisoDeVersaoNova() {
    if (!lab('atualiza')) return;
    const v = A.versao(), e = estado(), antes = e.ultimaVersao;
    e.ultimaVersao = v; salvarCfg();
    if (!antes || antes === v) return;
    setTimeout(() => {
      falar('O Ânima foi atualizado: saiu a ' + antes + ' e entrou a ' + v + '.');
      fetch('novidades.txt').then((r) => (r.ok ? r.text() : '')).then((t) => { if (t && t.trim()) setTimeout(() => falar('Novidades: ' + t.trim().replace(/\s+/g, ' ').slice(0, 600)), 4500); }).catch(() => {});
    }, 3000);
  }
  avisoDeVersaoNova();
  atualizarBotoes();
})();
