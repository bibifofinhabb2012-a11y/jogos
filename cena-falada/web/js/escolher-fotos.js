'use strict';
// ---------- 4.5: escolher fotos da galeria ouvindo a descrição de cada uma ----------
// O seletor do Android não diz o que tem em cada foto. Aqui as fotos mais recentes da galeria aparecem uma por vez, cada
// uma com a descrição (Gemini com a chave, ou análise local sem chave), e você escolhe pelo que ouviu. As descrições
// chegam em segundo plano, 8 fotos por chamada, as mais perto da que você está primeiro, e ficam guardadas no celular.

const EF_LOTE = 8, EF_POR_VEZ = 60, EF_MAX_CACHE = 2000;
let EF = null;
const efNorm = t => String(t || '').toLowerCase().normalize('NFD').replace(/[\u0300-\u036f]/g, '');

function efCacheLer() { try { const c = JSON.parse(localStorage.getItem('cena.descricoes') || '{}'); return c && typeof c === 'object' ? c : {}; } catch (e) { return {}; } }
function efCacheGravar(c) {
  const ks = Object.keys(c);
  if (ks.length > EF_MAX_CACHE) ks.slice(0, ks.length - EF_MAX_CACHE).forEach(k => delete c[k]);
  try { localStorage.setItem('cena.descricoes', JSON.stringify(c)); } catch (e) { /* tanto faz */ }
}
const efChave = f => f.uri + '|' + (f.mod || 0);
const efModo = () => (CFG.descricao === 'ia' && CFG.chave ? 'ia' : 'rapido');

function abrirEscolherFotos() {
  if (!P) return;
  if (!A) { anunciar('Escolher fotos só funciona no app.'); return; }
  const cache = efCacheLer();
  EF = { fotos: [], vis: [], i: 0, esc: new Set(), desc: {}, cache, fila: [], ocupado: false, pedido: '', filtro: '', feitas: 0, limite: EF_POR_VEZ, pausado: false, tent: {}, modo: efModo(), aviso: false, ativo: true };
  mostrar('escolher', 't-escolher');
  $('ef-resumo').textContent = 'Procurando as fotos da galeria…';
  $('ef-item').hidden = true; $('ef-previa').hidden = true;
  anunciar('Procurando as fotos da galeria…');
  A.listarGaleria(300);
}
$('b-ef-abrir').onclick = abrirEscolherFotos;

window.galeriaListada = (json, erro) => {
  if (!EF || telaAtual !== 'escolher') return;
  let lista = []; try { lista = JSON.parse(json); } catch (e) { lista = []; }
  if (erro || !lista.length) {
    // sem permissão ou galeria vazia: cai no seletor do Android, que sempre funciona
    anunciar((erro || 'Não achei fotos na galeria.') + ' Abrindo o seletor do Android.');
    EF.ativo = false; EF = null;
    albumEscolhendo = true;
    abrirProjeto(P, 'b-pr-album');
    setTimeout(() => { if (A) A.escolherSlides(); }, 1800);
    return;
  }
  EF.fotos = lista;
  let jaTinha = 0;
  for (const f of lista) { const c = EF.cache[efChave(f)]; if (c) { EF.desc[f.uri] = c.d; jaTinha++; } }
  EF.vis = lista.map((_, k) => k);
  EF.fila = lista.filter(f => !EF.desc[f.uri]).map(f => f.uri);
  EF.i = 0;
  const falta = EF.fila.length;
  $('ef-item').hidden = false;
  efDesenhar(true);
  const aviso = EF.modo === 'ia' ? '' : ' Sem a chave do Gemini a descrição é simples (luz, rostos, cores). Coloque a chave em Configurações para descrições melhores.';
  anunciar(lista.length + ' fotos, das mais novas para as mais antigas. ' + (falta ? 'Estou descrevendo em segundo plano.' : 'Todas já estavam descritas.') + aviso + ' ' + efFala());
  efProximoLote();
};

function efAtual() { return EF && EF.vis.length ? EF.fotos[EF.vis[EF.i]] : null; }
function efTexto(f, k, n) {
  const d = EF.desc[f.uri], esc = EF.esc.has(f.uri);
  return 'Foto ' + (k + 1) + ' de ' + n + ', ' + (f.quando ? dataCurta(f.quando) + '. ' : '') + (esc ? 'Escolhida. ' : 'Não escolhida. ')
    + (d ? d : 'Descrevendo…') + ' Toque para ' + (esc ? 'tirar a escolha.' : 'escolher.');
}
const efFala = () => { const f = efAtual(); return f ? efTexto(f, EF.i, EF.vis.length) : 'Nenhuma foto aparece com essa busca.'; };

function efDesenhar(foco) {
  if (!EF) return;
  const f = efAtual(), n = EF.vis.length;
  const total = EF.fotos.length, escN = EF.esc.size;
  $('ef-resumo').textContent = (EF.filtro ? 'Busca: "' + EF.filtro + '", ' + n + ' de ' + total + ' fotos. ' : total + ' fotos. ')
    + (escN ? escN + (escN === 1 ? ' escolhida.' : ' escolhidas.') : 'Nenhuma escolhida.') + ' ' + efSituacao();
  $('b-ef-mais').hidden = !EF.pausado;
  $('b-ef-mais').textContent = EF.pausado === 'erro' ? 'Tentar descrever de novo' : 'Descrever mais ' + EF_POR_VEZ + ' fotos';
  $('b-ef-todas').textContent = EF.filtro ? 'Escolher as ' + n + ' fotos da busca' : 'Escolher todas as ' + n + ' fotos';
  if (!f) {
    $('ef-pos').textContent = ''; $('ef-item').textContent = 'Nenhuma foto aparece com essa busca. Use Procurar pela descrição para mudar.'; $('ef-previa').hidden = true;
    return;
  }
  $('ef-pos').textContent = 'Foto ' + (EF.i + 1) + ' de ' + n;
  $('ef-item').textContent = efTexto(f, EF.i, n);
  $('ef-item').classList.toggle('escolhida', EF.esc.has(f.uri));
  const pv = $('ef-previa');
  let url = ''; try { url = A && A.miniaturaGaleria ? A.miniaturaGaleria(f.uri, 480) : ''; } catch (e) { url = ''; }
  if (url) { pv.src = url; pv.hidden = false; } else pv.hidden = true;
  if (foco) setTimeout(() => $('ef-item').focus(), 60);
}
function efSituacao() {
  const falta = EF.fotos.filter(f => !EF.desc[f.uri]).length;
  if (!falta) return 'Todas descritas.';
  return EF.pausado ? falta + ' ainda sem descrição.' : 'Descrevendo, faltam ' + falta + '.';
}

function efIr(k, botao) {
  if (!EF || !EF.vis.length) return;
  EF.i = Math.max(0, Math.min(k, EF.vis.length - 1));
  const f = efAtual(); efPrioridade(f.uri);
  efDesenhar(false);
  if (botao) setTimeout(() => $(botao).focus(), 30);
  anunciar(efFala());
}
$('ef-prox').onclick = () => { if (EF && EF.i >= EF.vis.length - 1) { anunciar('Já é a última foto.'); return; } efIr(EF.i + 1, 'ef-prox'); };
$('ef-ant').onclick = () => { if (EF && EF.i <= 0) { anunciar('Já é a primeira foto.'); return; } efIr(EF.i - 1, 'ef-ant'); };
$('ef-ir').onclick = async () => {
  if (!EF || !EF.vis.length) return;
  const v = await perguntar('Ir para a foto número (de 1 a ' + EF.vis.length + ')', String(EF.i + 1), 'numeric');
  if (v === null) { $('ef-ir').focus(); return; }
  const num = parseInt(String(v).replace(/\D/g, ''), 10);
  if (!num || num < 1 || num > EF.vis.length) { anunciar('O número vai de 1 a ' + EF.vis.length + '.'); $('ef-ir').focus(); return; }
  efIr(num - 1, 'ef-item');
};
$('ef-item').onclick = () => {
  const f = efAtual(); if (!f) return;
  if (EF.esc.has(f.uri)) EF.esc.delete(f.uri); else EF.esc.add(f.uri);
  efDesenhar(false);
  anunciar((EF.esc.has(f.uri) ? 'Foto ' + (EF.i + 1) + ' escolhida. ' : 'Foto ' + (EF.i + 1) + ' tirada da escolha. ') + EF.esc.size + (EF.esc.size === 1 ? ' escolhida no total.' : ' escolhidas no total.'));
};
$('b-ef-todas').onclick = () => {
  if (!EF || !EF.vis.length) return;
  for (const k of EF.vis) EF.esc.add(EF.fotos[k].uri);
  efDesenhar(false);
  anunciar(EF.vis.length + ' fotos escolhidas. ' + EF.esc.size + ' no total.');
};
$('b-ef-buscar').onclick = async () => {
  if (!EF) return;
  const v = await perguntar('Procurar pela descrição. Escreva uma ou mais palavras, por exemplo: praia, ou: pessoa camisa azul. Deixe vazio para ver todas.', EF.filtro);
  if (v === null) { $('b-ef-buscar').focus(); return; }
  EF.filtro = String(v).trim();
  const ps = efNorm(EF.filtro).split(/\s+/).filter(Boolean);
  EF.vis = EF.fotos.map((f, k) => k).filter(k => { const d = efNorm(EF.desc[EF.fotos[k].uri]); return ps.every(p => d.includes(p)); });
  EF.i = 0;
  const semDesc = EF.filtro ? EF.fotos.filter(f => !EF.desc[f.uri]).length : 0;
  efDesenhar(false);
  anunciar(EF.filtro ? (EF.vis.length ? EF.vis.length + (EF.vis.length === 1 ? ' foto' : ' fotos') + ' com "' + EF.filtro + '". ' + efFala() : 'Nenhuma foto descrita tem "' + EF.filtro + '".') + (semDesc ? ' ' + semDesc + ' ainda sem descrição, fora da busca.' : '') : 'Busca limpa. ' + EF.fotos.length + ' fotos. ' + efFala());
  if (EF.vis.length) { efPrioridade(efAtual().uri); setTimeout(() => $('ef-item').focus(), 60); } else $('b-ef-buscar').focus();
};
$('b-ef-mais').onclick = () => {
  if (!EF) return;
  EF.pausado = false; EF.limite = EF.feitas + EF_POR_VEZ; EF.tent = {};
  efDesenhar(false); anunciar('Descrevendo mais fotos.'); efProximoLote();
  setTimeout(() => $('ef-item').focus(), 60);
};

// ---------- descrição em segundo plano ----------
function efPrioridade(uri) {
  if (!EF) return;
  const k = EF.fila.indexOf(uri);
  if (k > 0) { EF.fila.splice(k, 1); EF.fila.unshift(uri); }
  // as vizinhas logo depois
  const pos = EF.vis.findIndex(x => EF.fotos[x].uri === uri);
  for (let j = 1; j <= 4; j++) { const x = EF.vis[pos + j]; if (x === undefined) break; const u = EF.fotos[x].uri, q = EF.fila.indexOf(u); if (q > j) { EF.fila.splice(q, 1); EF.fila.splice(j, 0, u); } }
}
function efProximoLote() {
  if (!EF || !EF.ativo || EF.ocupado || EF.pausado || !A) return;
  EF.fila = EF.fila.filter(u => !EF.desc[u]);
  if (!EF.fila.length) { efDesenhar(false); return; }
  if (EF.modo === 'ia' && EF.feitas >= EF.limite) {
    EF.pausado = true; efDesenhar(false);
    anunciar('Descrevi ' + EF.feitas + ' fotos. Para continuar, use o botão Descrever mais fotos.');
    return;
  }
  const lote = EF.fila.slice(0, EF_LOTE);
  EF.ocupado = true; EF.pedido = 'lt' + Date.now() + Math.random().toString(36).slice(2, 5);
  EF.modo = efModo();
  A.descreverLote(EF.pedido, JSON.stringify(lote), EF.modo, CFG.chave, CFG.modelo);
}
window.descricaoLote = (id, json, erro) => {
  if (!EF || id !== EF.pedido) return;
  EF.ocupado = false;
  let lista = []; try { lista = JSON.parse(json); } catch (e) { lista = []; }
  const atual = efAtual(); let chegouDaAtual = false;
  for (const r of lista) {
    const f = EF.fotos.find(x => x.uri === r.uri); if (!f) continue;
    EF.tent[r.uri] = (EF.tent[r.uri] || 0) + 1;
    if (r.desc) {
      EF.desc[r.uri] = r.desc; EF.cache[efChave(f)] = { d: r.desc }; EF.feitas++;
      EF.fila = EF.fila.filter(u => u !== r.uri);
      if (atual && atual.uri === r.uri) chegouDaAtual = true;
    } else if (EF.tent[r.uri] >= 2) EF.fila = EF.fila.filter(u => u !== r.uri);   // duas tentativas sem texto: desiste desta
  }
  efCacheGravar(EF.cache);
  if (erro) {
    if (EF.modo === 'ia' && /internet/i.test(erro)) { EF.modo = 'rapido'; anunciar(erro + ' Descrevendo só com a análise simples.'); }
    else { EF.pausado = 'erro'; anunciar('Parei de descrever: ' + erro); }
  }
  if (chegouDaAtual && telaAtual === 'escolher') {
    const f = efAtual(); efDesenhar(false);
    anunciar('Descrição da foto ' + (EF.i + 1) + ': ' + EF.desc[f.uri]);
  } else efDesenhar(false);
  if (!erro || (EF.modo === 'rapido' && !EF.pausado)) setTimeout(efProximoLote, EF.modo === 'ia' ? 700 : 50);
};

// ---------- terminar ----------
$('b-ef-pronto').onclick = () => {
  if (!EF) return;
  const lista = EF.fotos.filter(f => EF.esc.has(f.uri));
  if (!lista.length) { anunciar('Nenhuma foto escolhida ainda. Toque na foto para escolher.'); return; }
  const n = lista.length, nome = n === 1 ? '1 foto' : n + ' fotos';
  janelaAcoes(nome + (n === 1 ? ' escolhida' : ' escolhidas') + ': o que fazer?', [
    ['Colocar no álbum do projeto', () => efConcluir(lista, false)],
    ['Colocar no álbum e no fim do vídeo', () => efConcluir(lista, true)],
    ['Continuar escolhendo', () => $('ef-item').focus()]
  ], () => $('b-ef-pronto').focus());
};
function efConcluir(lista, noVideo) {
  const uris = lista.map(f => f.uri), descs = EF.desc;
  const itens = lista.map(f => ({ uri: f.uri, nome: f.nome, imagem: true, largura: f.largura, altura: f.altura, desc: descs[f.uri] || '' }));
  EF.ativo = false; EF = null;
  albumEscolhendo = true;
  abrirProjeto(P, 'b-pr-album');
  fotosParaAlbum(itens);
  if (noVideo) {
    setTimeout(() => {
      const fora = fotosDoAlbum(P).filter(f => uris.includes(f.uri) && !P.clipes.some(c => c.fotoAlbum === f.id));
      if (!fora.length) return;
      filaAlbum = fora.slice(1);
      anunciar('Colocando ' + fora.length + (fora.length === 1 ? ' foto' : ' fotos') + ' no fim do vídeo.');
      fotoDoAlbumNoVideo(fora[0]);
    }, 900);
  }
}
$('b-voltar-escolher').onclick = () => {
  if (!EF) { abrirProjeto(P, 'b-fo-adicionar'); return; }
  const n = EF.esc.size;
  const sair = () => { EF.ativo = false; EF = null; abrirProjeto(P, 'b-fo-adicionar'); };
  if (!n) { sair(); return; }
  janelaAcoes('Sair sem colocar as ' + n + (n === 1 ? ' foto escolhida?' : ' fotos escolhidas?'), [
    ['Sair e esquecer a escolha', sair, true], ['Continuar escolhendo', () => $('ef-item').focus()]
  ], () => $('b-voltar-escolher').focus());
};
