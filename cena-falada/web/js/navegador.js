'use strict';
// ---------- 4.3: listas longas (cenas e fotos) uma por vez, sempre com os mesmos cinco botões ----------
// Mostra só o item atual: o botão dele, o "Ações" ao lado, Anterior, Próxima e "Ir para o número". Com 3 ou com 300 itens
// a tela tem o mesmo tamanho. "Selecionar várias" (nas Ações do item) troca a tela por uma lista de caixas de marcar e
// ações para todas as marcadas de uma vez.

function criarNavegador(cfg) {
  const nav = { atualId: null, ultimo: 0, sel: null, proj: null };
  const pre = 'nav-' + cfg.nome;
  const mk = (id, texto, classe) => { const b = document.createElement('button'); b.id = id; b.textContent = texto; if (classe) b.className = classe; return b; };
  const itens = () => (P ? cfg.itens() : []);
  const achar = (its, id) => its.findIndex(x => x.id === id);
  const fala = (its, i) => cfg.titulo + ' ' + (i + 1) + ' de ' + its.length + ': ' + cfg.texto(its[i], i);

  nav.atual = id => { nav.atualId = id; };
  nav.idAtual = () => { const its = itens(), k = achar(its, nav.atualId); return k >= 0 ? cfg.idBotao(its[k]) : null; };
  nav.render = () => {
    const r = $(cfg.raiz); if (!r || !P) return;
    if (nav.proj !== P.id) { nav.proj = P.id; nav.sel = null; nav.atualId = null; nav.ultimo = 0; }
    const voltaFoco = guardarFoco();
    r.textContent = '';
    const its = itens(), n = its.length;
    if (!n) { nav.sel = null; const p = document.createElement('p'); p.className = 'ajuda'; p.textContent = cfg.vazio; r.appendChild(p); voltaFoco(); return; }
    if (nav.sel) { nav.sel = new Set([...nav.sel].filter(id => achar(its, id) >= 0)); desenharSelecao(r, its); } else desenharUma(r, its);
    voltaFoco();
  };

  function desenharUma(r, its) {
    let i = achar(its, nav.atualId);
    if (i < 0) i = Math.min(nav.ultimo, its.length - 1);
    nav.atualId = its[i].id; nav.ultimo = i;
    const it = its[i];
    const pos = document.createElement('p'); pos.className = 'nav-pos'; pos.id = pre + '-pos';
    pos.textContent = cfg.titulo + ' ' + (i + 1) + ' de ' + its.length;
    const b = mk(cfg.idBotao(it), cfg.texto(it, i));
    b.onclick = () => cfg.abrir(it);
    const bloco = itemComAcoes(b, cfg.quem(it, i), () => cfg.acoes(it));
    const linha = document.createElement('div'); linha.className = 'nav-linha';
    const ant = mk(pre + '-ant', 'Anterior'), prox = mk(pre + '-prox', 'Próxima'), ir = mk(pre + '-ir', 'Ir para o número');
    ant.setAttribute('aria-label', cfg.titulo + ' anterior'); prox.setAttribute('aria-label', 'Próxima ' + cfg.singular);
    ir.setAttribute('aria-label', 'Ir para ' + cfg.artigo + ' ' + cfg.singular + ' de um número');
    const andar = (d, botao) => () => {
      const lista = itens(), k = achar(lista, nav.atualId), j = k + d;
      if (j < 0 || j >= lista.length) { anunciar(d < 0 ? 'Já é ' + cfg.primeira : 'Já é ' + cfg.ultima); return; }
      nav.atualId = lista[j].id; nav.render(); focarId(botao, 30); anunciar(fala(lista, j));
    };
    ant.onclick = andar(-1, pre + '-ant'); prox.onclick = andar(1, pre + '-prox');
    ir.onclick = async () => {
      const lista = itens(), k = achar(lista, nav.atualId);
      const v = await perguntar('Ir para ' + cfg.artigo + ' ' + cfg.singular + ' número (de 1 a ' + lista.length + ')', String(k + 1), 'numeric');
      if (v === null) { focarId(pre + '-ir', 30); return; }
      const num = parseInt(String(v).replace(/\D/g, ''), 10);
      if (!num || num < 1 || num > lista.length) { anunciar('O número vai de 1 a ' + lista.length + '.'); focarId(pre + '-ir', 30); return; }
      nav.atualId = lista[num - 1].id; nav.render(); focarId(cfg.idBotao(lista[num - 1]), 30); anunciar(fala(lista, num - 1));
    };
    linha.append(ant, prox, ir);
    r.append(pos, bloco, linha);
  }

  // ----- selecionar várias -----
  nav.selecionar = id => {
    const its = itens(); if (!its.length) return;
    nav.sel = new Set(id ? [id] : []); nav.render();
    if (id) focarId(pre + '-chk-' + id, 60); else focarId(pre + '-selstatus', 60);
    anunciarDepois('Selecionar várias. ' + (id ? '1 marcada de ' : 'Nenhuma marcada de ') + its.length + '. Marque as ' + cfg.plural + ' e depois use Ações para as marcadas.', 500);
  };
  nav.sair = id => {
    nav.sel = null; if (id) nav.atualId = id; nav.render();
    const its = itens(), k = achar(its, nav.atualId);
    if (k >= 0) focarId(cfg.idBotao(its[k]), 60);
  };
  function desenharSelecao(r, its) {
    const st = document.createElement('p'); st.id = pre + '-selstatus'; st.tabIndex = -1; st.className = 'nav-pos';
    const atualizar = () => { st.textContent = 'Selecionar várias: ' + nav.sel.size + ' de ' + its.length + ' marcadas.'; };
    atualizar();
    const lista = document.createElement('div'); lista.className = 'nav-selecao';
    its.forEach((it, i) => {
      const l = document.createElement('label'); l.className = 'nav-chk';
      const c = document.createElement('input'); c.type = 'checkbox'; c.id = pre + '-chk-' + it.id; c.checked = nav.sel.has(it.id);
      c.onchange = () => { if (c.checked) nav.sel.add(it.id); else nav.sel.delete(it.id); atualizar(); anunciar(nav.sel.size + ' de ' + its.length + ' marcadas.'); };
      const t = document.createElement('span'); t.textContent = cfg.texto(it, i);
      l.append(c, t); lista.appendChild(l);
    });
    const todas = mk(pre + '-todas', 'Marcar todas'), nenhuma = mk(pre + '-nenhuma', 'Desmarcar todas'),
      acoes = mk(pre + '-acoes-grupo', 'Ações para as marcadas', 'grande'), sair = mk(pre + '-sair', 'Sair da seleção');
    todas.onclick = () => { for (const it of its) nav.sel.add(it.id); nav.render(); focarId(pre + '-todas', 30); anunciar('Todas marcadas: ' + its.length + '.'); };
    nenhuma.onclick = () => { nav.sel.clear(); nav.render(); focarId(pre + '-nenhuma', 30); anunciar('Nenhuma marcada.'); };
    sair.onclick = () => { nav.sair(); anunciar('Seleção encerrada.'); };
    acoes.onclick = () => {
      const ids = [...nav.sel];
      if (!ids.length) { anunciar('Nenhuma marcada. Marque ao menos ' + cfg.umaSo + '.'); return; }
      const lista = cfg.acoesGrupo(ids, its).map(([t, fn, perigosa]) => [t, () => {
        const antes = nav.sel; nav.sel = null;
        const res = fn();
        if (res && res.then) res.then(ok => { if (ok === false) { nav.sel = antes; nav.render(); focarId(pre + '-acoes-grupo', 60); } });
      }, perigosa]);
      janelaAcoes('Ações para ' + ids.length + (ids.length === 1 ? ' marcada' : ' marcadas'), lista, () => focarId(pre + '-acoes-grupo', 60));
    };
    r.append(st, todas, nenhuma, acoes, lista, sair);
  }
  return nav;
}

// ---------- cenas (Linha do tempo) ----------
function textoCena(c, i) {
  const textos = c.textos.length ? ', ' + (c.textos.length === 1 ? '1 texto' : c.textos.length + ' textos') : '';
  const vol = c.volume !== 100 ? ', som em ' + c.volume + ' por cento' : '';
  const ef = resumoEfeitos(c);
  return 'Cena ' + (i + 1) + ': ' + falarTempo(duracaoFinal(c)) + (c.origem === 'galeria' ? ', da galeria' : c.origem === 'youtube' ? ', do YouTube' : c.origem === 'ia' ? ', criada por IA' : c.origem === 'foto' || (c.origem === 'montagem' && c.imagem) ? ', foto' : '') + textos + vol + (ef ? ', ' + ef : '') + '.' + descricaoCurta(c);
}
const navCenas = criarNavegador({
  nome: 'cenas', raiz: 'lista-clipes', titulo: 'Cena', singular: 'cena', plural: 'cenas', artigo: 'a', umaSo: 'uma cena',
  primeira: 'a primeira cena.', ultima: 'a última cena.', vazio: 'Nenhuma cena ainda. Na aba Vídeo, grave ou traga da galeria.',
  itens: () => P.clipes.map(c => ({ id: c.id, c })),
  texto: (it, i) => textoCena(it.c, i),
  idBotao: it => 'clipe-' + it.id,
  abrir: it => abrirClipe(P.clipes.indexOf(it.c)),
  quem: (it, i) => 'a cena ' + (i + 1),
  acoes: it => acoesDaCena(it.id),
  acoesGrupo: ids => acoesGrupoCenas(ids)
});

// ---------- fotos (aba Fotos) ----------
function itensFotos() {
  const r = [];
  P.clipes.forEach(c => { if (ehFotoClipe(c) && !c.fotoAlbum) r.push({ id: c.id, tipo: 'cena', c }); });
  for (const f of fotosDoAlbum(P)) r.push({ id: 'alb-' + f.id, tipo: 'album', f });
  return r;
}
const cenaDaFoto = it => it.tipo === 'cena' ? it.c : (P.clipes.find(c => c.fotoAlbum === it.f.id) || null);
const navFotos = criarNavegador({
  nome: 'fotos', raiz: 'lista-fotos-projeto', titulo: 'Foto', singular: 'foto', plural: 'fotos', artigo: 'a', umaSo: 'uma foto',
  primeira: 'a primeira foto.', ultima: 'a última foto.', vazio: 'Nenhuma foto ainda. Use o botão Adicionar fotos.',
  itens: () => itensFotos(),
  texto: it => {
    if (it.tipo === 'cena') return 'No vídeo, cena ' + (P.clipes.indexOf(it.c) + 1) + ': ' + (it.c.nome || 'foto') + ', ' + falarTempo(duracaoFinal(it.c)) + '.' + descricaoCurta(it.c);
    const c = cenaDaFoto(it);
    return c ? 'Álbum: ' + it.f.nome + ', no vídeo, cena ' + (P.clipes.indexOf(c) + 1) + '. Toque para abrir a cena.' : 'Álbum: ' + it.f.nome + ', fora do vídeo. Toque para colocar no fim do vídeo.';
  },
  idBotao: it => it.tipo === 'cena' ? 'foto-video-' + it.id : 'album-' + it.f.id,
  abrir: it => { const c = cenaDaFoto(it); if (c) abrirClipe(P.clipes.indexOf(c)); else fotoDoAlbumNoVideo(it.f); },
  quem: it => 'a foto ' + (it.tipo === 'cena' ? (it.c.nome || '') : it.f.nome),
  acoes: it => { const c = cenaDaFoto(it); if (c) acoesDaFoto(c.id, navFotos_idBotao(it), it.id); else acoesDaFotoDoAlbum(it.f, it.id); },
  acoesGrupo: (ids, its) => {
    const sel = its.filter(x => ids.includes(x.id)), cenas = [], fora = [];
    for (const it of sel) { const c = cenaDaFoto(it); if (c) cenas.push(c.id); else fora.push(it.f); }
    const a = cenas.length ? acoesGrupoCenas(cenas, true) : [];
    if (fora.length) {
      a.push(['Colocar no fim do vídeo as ' + fora.length + ' fotos que estão fora', () => { filaAlbum = fora.slice(1); anunciar('Colocando ' + fora.length + ' fotos no fim do vídeo, uma de cada vez.'); fotoDoAlbumNoVideo(fora[0]); }]);
      a.push(['Tirar do álbum as ' + fora.length + ' fotos que estão fora', () => { lembrar('tirar fotos do álbum'); P.album = P.album.filter(f => !fora.includes(f)); salvar(); desenharAbas(); desenharFotosProjeto(); anunciarDepois(fora.length + ' fotos saíram do álbum. Para trazer de volta, use Desfazer.', 400); }, true]);
    }
    return a;
  }
});
function navFotos_idBotao(it) { return it.tipo === 'cena' ? 'foto-video-' + it.id : 'album-' + it.f.id; }

// ---------- ações para várias cenas de uma vez ----------
function reordenarCenas(nova) { const tr = P.clipes.map(c => c.transicao); P.clipes = nova; nova.forEach((c, i) => { if (tr[i] !== undefined) c.transicao = tr[i]; else delete c.transicao; }); }
function depoisDoGrupo(frase, foco) {
  if (foco) { navCenas.atual(foco); navFotos.atual(foco); }
  salvar(); desenharProjeto();
  anunciarDepois(frase, 400);
}
function acoesGrupoCenas(ids, deFotos) {
  const em = c => ids.includes(c.id), n = ids.length, nome = deFotos ? (n === 1 ? 'foto' : 'fotos') : (n === 1 ? 'cena' : 'cenas');
  const a = [];
  a.push(['Mover para o começo do vídeo', () => {
    lembrar('mover ' + n + ' ' + nome); reordenarCenas([...P.clipes.filter(em), ...P.clipes.filter(c => !em(c))]);
    depoisDoGrupo(n + ' ' + nome + ' movidas para o começo, na mesma ordem.');
  }]);
  a.push(['Mover para o fim do vídeo', () => {
    lembrar('mover ' + n + ' ' + nome); reordenarCenas([...P.clipes.filter(c => !em(c)), ...P.clipes.filter(em)]);
    depoisDoGrupo(n + ' ' + nome + ' movidas para o fim, na mesma ordem.');
  }]);
  a.push(['Duplicar, cada cópia logo depois da original', () => {
    lembrar('duplicar ' + n + ' ' + nome);
    const novas = [];
    for (const c of P.clipes) {
      novas.push(c);
      if (em(c)) { const k = JSON.parse(JSON.stringify(c)); k.id = novoId(); for (const t of k.textos || []) if (t.id) t.id = novoId(); novas.push(k); }
    }
    P.clipes = novas;
    depoisDoGrupo(n + ' ' + nome + ' duplicadas.');
  }]);
  if (P.clipes.some(c => em(c) && c.imagem)) a.push(['Mudar a duração de cada foto', async () => {
    const v = await perguntar('Duração de cada foto, em segundos', '3', 'decimal');
    if (v === null) return false;
    const ms = lerTempo(v);
    if (!ms || ms < 500 || ms > 600000) { anunciar('Digite uma duração entre meio segundo e 10 minutos, por exemplo 4 ou 2,5.'); return false; }
    lembrar('mudar a duração das fotos');
    let k = 0;
    for (const c of P.clipes) if (em(c) && c.imagem) { c.fim = (c.ini || 0) + Math.round(ms * vel(c)); k++; }
    depoisDoGrupo('Duração de ' + k + (k === 1 ? ' foto' : ' fotos') + ' mudada para ' + falarTempo(ms) + ' cada.');
    return true;
  }]);
  a.push(['Tirar do vídeo (o botão Desfazer traz de volta)', () => {
    lembrar('apagar ' + n + ' ' + nome);
    const i0 = P.clipes.findIndex(em);
    P.clipes = P.clipes.filter(c => !em(c));
    const viz = P.clipes[Math.min(i0, P.clipes.length - 1)];
    depoisDoGrupo(n + ' ' + nome + ' tiradas do vídeo. Para trazer de volta, use Desfazer.', viz ? viz.id : null);
  }, true]);
  return a;
}
