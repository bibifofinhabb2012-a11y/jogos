'use strict';
// ---------- o pedido que o Android monta (exportar e tocar o projeto inteiro) ----------
/** Batidas da música que caem dentro de cada clipe, em ms do clipe (tempo original, antes da velocidade). */
function batidasPorClipe(p) {
  const m = musicaDe(p), saida = [];
  const B = m && m.batidas && m.batidas.length ? m.batidas.map(b => b - (m.ini || 0)).filter(b => b >= 0) : [];
  let t = 0;
  for (const c of p.clipes) {
    const d = duracaoFinal(c), v = vel(c);
    saida.push(B.filter(b => b >= t && b < t + d).map(b => Math.round((b - t) * v)));
    t += d;
  }
  return saida;
}
function clipesParaMontar(p) {
  const bat = batidasPorClipe(p);
  return p.clipes.map((c, i) => {
    const ef = Object.assign({}, c.efeitos || {});
    if (ef.pulsoLigado && bat[i].length) ef.pulso = bat[i];
    const textos = c.textos.map(t => t.animacao === 'batida' ? Object.assign({}, t, { batidas: bat[i].map(b => b - t.ini).filter(b => b >= 0) }) : t);
    return { uri: c.uri, ini: c.ini, fim: c.fim, volume: c.volume, textos, largura: c.largura, altura: c.altura, efeitos: ef, fundo: c.fundo !== false,
      imagem: !!c.imagem, movimento: c.movimento || 'aproximar', transicao: i > 0 && c.transicao ? c.transicao : null };
  });
}
function P_abaixarSuave(p) { return Math.max(0, Math.min(10000, +p.abaixarSuave || 350)); }
function P_abaixarNivel(p) { return Math.max(5, Math.min(100, +p.abaixarNivel || 25)); }
/** A música com o começo escolhido, os trechos em que ela abaixa e o fim suave. */
/** 4.1: a música é a faixa de fundo; vai por aqui só enquanto está como veio (senão vai em faixasParaMontar, sem abaixar). */
function musicaParaMontar(p) {
  const mf = faixasDe(p).find(x => x.origemLegado === 'musica');
  const mu = legadoSimples(p, mf) ? musicaDe(p) : null;
  if (!mu) return null;
  const m = { uri: mu.uri, volume: mu.volume, ini: mu.ini || 0 };
  const abaixar = []; let t = 0;
  for (const c of p.clipes) {
    const d = duracaoFinal(c);
    if (c.abaixarMusica) { const u = abaixar[abaixar.length - 1]; if (u && u[1] >= t - 1) u[1] = t + d; else abaixar.push([t, t + d]); }
    t += d;
  }
  // faixas marcadas com "abaixa" (a narração migrada vem com isso ligado, como era na 3.x)
  for (const a of abaixarPelasFaixas(p)) abaixar.push(a);
  abaixar.sort((x, y) => x[0] - y[0]);
  const juntos = [];
  for (const a of abaixar) { const u = juntos[juntos.length - 1]; if (u && a[0] <= u[1] + 800) u[1] = Math.max(u[1], a[1]); else juntos.push([a[0], a[1]]); }
  if (juntos.length) { m.abaixar = juntos.map(a => [Math.round(a[0]), Math.round(a[1])]); m.rampa = P_abaixarSuave(p); m.nivelAbaixado = P_abaixarNivel(p) / 100; }
  if (mu.sumir !== 0) { m.fim = Math.round(t); m.sumir = Math.min(mu.sumir || 2000, Math.round(t / 3)); }
  return m;
}

// ---------- 4.0: material do YouTube e créditos ----------
/** O que veio do YouTube e está de fato no vídeo: cenas baixadas e áudios que algum trecho usa. Sem repetir. */
function origensYoutube(p) {
  const achados = [], vistos = new Set();
  const por = (o, tipo) => {
    if (!o || !o.url || vistos.has(o.url + tipo)) return;
    vistos.add(o.url + tipo); achados.push({ tipo, titulo: o.titulo || 'sem título', canal: o.canal || '', url: o.url });
  };
  for (const c of p.clipes) por(c.origemWeb, 'vídeo');
  const usadas = new Set();
  for (const f of faixasDe(p)) for (const t of f.trechos) usadas.add(t.fonte);
  for (const fo of fontesDe(p)) if (usadas.has(fo.id)) por(fo.origem, 'som');
  return achados;
}
function textoCreditos(lista) {
  return 'Créditos:\n' + lista.map(o => (o.tipo === 'som' ? 'Som' : 'Vídeo') + ': ' + o.titulo + (o.canal ? ', de ' + o.canal : '') + ' (YouTube) ' + o.url).join('\n');
}
function desenharDireitos() {
  const l = origensYoutube(P);
  $('ex-direitos').hidden = !l.length;
  if (!l.length) return;
  $('ex-direitos-texto').textContent = (l.length === 1 ? 'Há 1 item' : 'Há ' + l.length + ' itens') + ' que você trouxe do YouTube: ' +
    l.map(o => (o.tipo === 'som' ? 'o som' : 'o vídeo') + ' "' + o.titulo + '"' + (o.canal ? ' de ' + o.canal : '')).join('; ') + '.';
}
$('b-ex-creditos').onclick = () => {
  const l = P ? origensYoutube(P) : [];
  if (!l.length || !A) return;
  A.copiar(textoCreditos(l));
  anunciar('Créditos copiados. Cole na descrição do vídeo quando publicar.');
};

// ---------- exportar ----------
let exportado = null, exportandoAgora = false, inicioExport = null;
function abrirExportar() {
  if (!P.clipes.length) return;
  $('ex-nome').value = P.nome;
  if (P.formato) $('ex-formato').value = P.formato;
  $('ex-resumo').textContent = (P.clipes.length === 1 ? '1 cena' : P.clipes.length + ' cenas') + ', ' + falarTempo(duracaoProjeto(P)) + (n => n ? ', ' + (n === 1 ? '1 faixa de áudio' : n + ' faixas de áudio') : '')(faixasDe(P).filter(f => f.trechos.length).length) + '.';
  desenharDireitos();
  $('ex-progresso').hidden = true; $('b-compartilhar').hidden = $('b-ouvir-pronto').hidden = $('b-revisar-pronto').hidden = true; $('ex-revisao').hidden = true;
  $('b-comecar-export').hidden = false; $('b-cancelar-export').hidden = true;
  if (A) A.fecharTocador();
  mostrar('exportar');
}
$('ex-formato').addEventListener('change', () => { if (P) { P.formato = $('ex-formato').value; salvar(); } });
function comecarExport() {
  if (!A || exportandoAgora) return;
  const pedido = {
    nome: $('ex-nome').value.trim() || P.nome, formato: $('ex-formato').value, altura: +$('ex-altura').value,
    clipes: clipesParaMontar(P), musica: musicaParaMontar(P), narracao: narracaoParaMontar(P), faixas: faixasParaMontar(P), fundo: P.fundo || null
  };
  exportandoAgora = true; exportado = null;
  inicioExport = { quando: Date.now(), cenas: P.clipes.length, faixas: pedido.faixas.length, altura: pedido.altura, fotos: P.clipes.filter(c => c.imagem).length };
  // o botão tocado some: o foco vai para o Cancelar, que aparece no mesmo lugar (sem isso o TalkBack perde o foco)
  const tinhaFoco = document.activeElement === $('b-comecar-export');
  $('b-comecar-export').hidden = true; $('b-cancelar-export').hidden = false;
  if (tinhaFoco) $('b-cancelar-export').focus();
  $('ex-progresso').hidden = false; $('ex-progresso').textContent = 'Exportando…';
  anunciar('Exportando. Deixe o app aberto; eu aviso o andamento de 10 em 10 por cento.');
  A.exportar(JSON.stringify(pedido));
}
let ultimaDezena = -1;
window.exportando = pct => {
  $('ex-progresso').textContent = 'Exportando: ' + pct + ' por cento.';
  const d = Math.floor(pct / 10);
  if (d !== ultimaDezena && pct > 0) { ultimaDezena = d; anunciar(d * 10 + ' por cento.'); }
};
window.exportou = json => {
  exportandoAgora = false; ultimaDezena = -1;
  exportado = JSON.parse(json);
  const mb = (exportado.bytes / 1048576).toFixed(1).replace('.', ',');
  // tempo gasto: fica guardado para o diagnóstico de desempenho (as 10 últimas)
  let gasto = '';
  if (inicioExport) {
    const ms = Date.now() - inicioExport.quando;
    gasto = ' Levou ' + falarTempo(ms) + '.';
    CFG.desempenho = (CFG.desempenho || []).concat([Object.assign({}, inicioExport, { gastoMs: ms, videoMs: exportado.duracao, bytes: exportado.bytes })]).slice(-10);
    salvar(); inicioExport = null;
  }
  const t = 'Pronto: ' + exportado.nome + ', ' + falarTempo(exportado.duracao) + ', ' + mb + ' megabytes, na pasta Filmes, Linear Video.' + gasto;
  $('ex-progresso').textContent = t;
  $('b-cancelar-export').hidden = true; $('b-comecar-export').hidden = false; $('b-comecar-export').textContent = 'Exportar de novo';
  $('b-compartilhar').hidden = $('b-ouvir-pronto').hidden = false;
  $('b-revisar-pronto').hidden = !(A && A.revisarVideo); $('ex-revisao').hidden = true;
  anunciar(t + (CFG.revisar !== 'nao' && A && A.revisarVideo ? ' Vou revisar o vídeo agora.' : ''));
  setTimeout(() => $('b-compartilhar').focus(), 300);
  if (CFG.revisar !== 'nao') setTimeout(revisarPronto, 600);
};
window.exportErro = motivo => {
  exportandoAgora = false; ultimaDezena = -1; inicioExport = null;
  $('ex-progresso').textContent = motivo;
  const tinhaFoco = document.activeElement === $('b-cancelar-export');
  $('b-cancelar-export').hidden = true; $('b-comecar-export').hidden = false;
  if (tinhaFoco) $('b-comecar-export').focus();
  anunciar(motivo);
};

// ---------- revisão do vídeo pronto ----------
let revisaoPedido = null;
/** Qual clipe do projeto está tocando naquele instante do vídeo pronto (0 se não der para saber). */
function clipeNaHora(ms) {
  if (!P) return 0;
  let t = 0;
  for (let i = 0; i < P.clipes.length; i++) { t += duracaoFinal(P.clipes[i]); if (ms < t) return i + 1; }
  return P.clipes.length;
}
function textoRevisao(r) {
  const L = [], db = x => 'menos ' + Math.abs(Math.round(x)) + ' decibéis';
  const onde = (de, ate) => 'de ' + falarTempo(de) + ' a ' + falarTempo(ate) + (clipeNaHora(de + 1) ? ', na cena ' + clipeNaHora(de + 1) : '');
  if (r.semSom) L.push('O vídeo não tem trilha de som.');
  if (r.mudoTodo) L.push('O som está mudo do começo ao fim.');
  if (r.escuroTodo) L.push('A imagem está escura o tempo todo.');
  const por = tipo => (r.achados || []).filter(a => a.tipo === tipo);
  const lista = (tipo, frase) => {
    const l = por(tipo);
    if (!l.length) return;
    L.push(l.length === 1 ? frase.um + ' ' + onde(l[0].de, l[0].ate) + '.' : frase.varios.replace('N', l.length) + ' ' + l.slice(0, 4).map(a => onde(a.de, a.ate)).join('; ') + (l.length > 4 ? '; e mais ' + (l.length - 4) : '') + '.');
  };
  lista('preto', { um: 'Tela preta', varios: 'Tela preta em N trechos:' });
  lista('mudo', { um: 'Sem nenhum som', varios: 'Sem nenhum som em N trechos:' });
  lista('estourado', { um: 'Som estourado, cortado no máximo,', varios: 'Som estourado em N trechos:' });
  if (!r.semSom && !r.mudoTodo && r.mediaDb < -30) L.push('O volume está baixo, média de ' + db(r.mediaDb) + '. Dá para subir o volume das cenas ou da música.');
  if (!L.length) return 'Revisão: não achei tela preta, trechos mudos nem som estourado. Volume médio ' + db(r.mediaDb) + ', pico ' + db(r.picoDb) + '.';
  const tem = (r.achados || []).some(a => a.tipo === 'preto');
  return 'Revisão: ' + L.join(' ') + (tem ? ' Se a tela preta é de uma entrada ou saída que você colocou, está certo.' : '');
}
function revisarPronto() {
  if (!A || !A.revisarVideo || !exportado) { anunciar('A revisão só funciona no app, com o vídeo já exportado.'); return; }
  if (revisaoPedido) { anunciar('Ainda estou revisando.'); return; }
  revisaoPedido = 'rv' + Date.now();
  $('b-revisar-pronto').disabled = true;
  $('ex-revisao').hidden = false; $('ex-revisao').textContent = 'Revisando o vídeo pronto: imagem e som…';
  anunciar('Revisando o vídeo pronto: imagem e som.');
  A.revisarVideo(revisaoPedido, exportado.uri);
}
$('b-revisar-pronto').onclick = revisarPronto;
window.revisaoProgresso = (id, t) => { if (id === revisaoPedido) $('ex-revisao').textContent = t; };
window.revisao = (id, json, erro) => {
  if (id !== revisaoPedido) return;
  revisaoPedido = null; $('b-revisar-pronto').disabled = false;
  let r = null; try { r = json ? JSON.parse(json) : null; } catch (e) { r = null; }
  const t = erro || !r ? (erro || 'A revisão voltou vazia.') : textoRevisao(r);
  $('ex-revisao').hidden = false; $('ex-revisao').textContent = t;
  anunciar(t);
};

// ---------- configurações ----------
function desenharConfig() {
  desenharAparencia();
  $('cf-destino').value = CFG.destino || 'perguntar';
  $('cf-dicas').value = CFG.dicas || 'sim';
  $('cf-yt-wifi').checked = !!CFG.ytSoWifi;
  $('cf-descricao').value = CFG.descricao; $('cf-chave').value = CFG.chave; $('cf-modelo').value = CFG.modelo;
  $('cf-qualidade').value = CFG.qualidade; $('cf-revisar').value = CFG.revisar === 'nao' ? 'nao' : 'sim'; $('cf-guia-antes').value = CFG.guiaAntes;
  for (const f of CAMPOS_LIVE) if (f.c) $('cf-' + f.c).value = CFG[f.c] || '';
  $('cf-modelo-imagem').value = CFG.modeloImagem; $('cf-pixabay').value = CFG.pixabay; $('cf-pexels').value = CFG.pexels;
}
