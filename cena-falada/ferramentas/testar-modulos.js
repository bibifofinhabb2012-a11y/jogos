#!/usr/bin/env node
// Testes das funções puras do Linear Video, com casos de borda e entrada inválida: lerTempo, falarTempo, vaosFaixa,
// faixasParaMontar, migrarProjetoFaixas (idempotente, dados quebrados), normalizarProjeto, duplicarProjeto, apagar e
// desfazer, trechos com duração 0 e sobrepostos, limite de faixas, foco depois de refazer a lista (R4) e falas com "Cena".
// As funções rodam na própria página (ponte Android falsa), do jeito que o app usa.
// node cena-falada/ferramentas/testar-modulos.js
'use strict';
const { rodar } = require('./ajuda-teste.js');
const { projetos } = require('./fixtures.js');

rodar('Módulos', async t => {
  const pg = await t.abrir(projetos());
  const ev = (f, a) => pg.evaluate(f, a);
  const igual = (a, b) => JSON.stringify(a) === JSON.stringify(b);

  // ---- lerTempo ----
  const tempos = [
    ['1:30', 90000], ['1 30', 90000], [' 1:30 ', 90000], ['1:5', 65000], ['01:05', 65000], ['1:30,5', 90500], ['0:07,5', 7500],
    ['45', 45000], ['12,5', 12500], ['12.5', 12500], ['0', 0], ['0,04', 40], ['600', 600000], ['10:00', 600000],
    ['abc', null], ['', null], ['   ', null], ['-5', null], ['1:30:00', null], ['1,5,5', null], ['.5', null], ['5.', null],
    ['1:', null], [':30', null], ['1 : 30', 90000], ['１', null]
  ];
  const r1 = await ev(l => l.map(([x]) => lerTempo(x)), tempos);
  tempos.forEach(([x, esp], i) => t.conferir('lerTempo(' + JSON.stringify(x) + ')', r1[i] === esp, r1[i]));
  t.conferir('lerTempo(null)', await ev(() => lerTempo(null)) === null);
  t.conferir('lerTempo(undefined)', await ev(() => lerTempo(undefined)) === null);
  t.conferir('lerTempo(número 7)', await ev(() => lerTempo(7)) === 7000);

  // ---- falarTempo ----
  const falas = [
    [0, '0 segundos'], [40, '0 segundos'], [50, '0,1 segundos'], [999, '1 segundo'], [1000, '1 segundo'], [1500, '1,5 segundos'],
    [59940, '59,9 segundos'], [59950, '1 minuto'], [59999, '1 minuto'], [60000, '1 minuto'], [61000, '1 minuto e 1 segundo'],
    [90500, '1 minuto e 30,5 segundos'], [119960, '2 minutos'], [125000, '2 minutos e 5 segundos'], [3600000, '60 minutos'],
    [-5, '0 segundos'], [NaN, '0 segundos'], [undefined, '0 segundos'], [null, '0 segundos'], ['2500', '2,5 segundos'], [Infinity, '0 segundos']
  ];
  const r2 = await ev(l => l.map(([x]) => falarTempo(x === 'NaN' ? NaN : x === 'Inf' ? Infinity : x)), falas.map(([x, y]) => [Number.isNaN(x) ? 'NaN' : x === Infinity ? 'Inf' : x, y]));
  falas.forEach(([x, esp], i) => t.conferir('falarTempo(' + x + ')', r2[i] === esp, r2[i]));

  // ---- vaosFaixa ----
  const vaos = await ev(() => {
    const f = { trechos: [
      { id: 'b', ini: 0, fim: 4000, entra: 3000 },
      { id: 'a', ini: 0, fim: 4000, entra: 1000 },            // fora de ordem: vem primeiro
      { id: 'z', ini: 5000, fim: 5000, entra: 9000 },          // duração 0
      { id: 'r', ini: 0, fim: 1000, entra: 12000, repetir: true },
      { id: 'n', ini: 0, fim: 2000 }                           // sem "entra": começo
    ] };
    return vaosFaixa(f, 15000).map(v => [v.t.id, v.i, Math.round(v.ocupa), v.corte, v.ateProximo]);
  });
  t.conferir('vaos: ordem por entra', igual(vaos.map(v => v[0]), ['n', 'a', 'b', 'z', 'r']), vaos);
  t.conferir('vaos: sem entra toca até o próximo', igual(vaos[0], ['n', 0, 1000, 'proximo', true]), vaos[0]);
  t.conferir('vaos: sobreposto corta no próximo', igual(vaos[1], ['a', 1, 2000, 'proximo', true]), vaos[1]);
  t.conferir('vaos: inteiro quando cabe', igual(vaos[2], ['b', 2, 4000, '', true]), vaos[2]);
  t.conferir('vaos: duração 0 ocupa 0', vaos[3][2] === 0 && vaos[3][3] === '', vaos[3]);
  t.conferir('vaos: repetir enche até o fim', igual(vaos[4], ['r', 4, 3000, '', false]), vaos[4]);
  const vaos2 = await ev(() => [
    vaosFaixa({ trechos: [] }, 10000).length,
    vaosFaixa({ trechos: [{ ini: 0, fim: 5000, entra: 20000 }] }, 10000)[0].ocupa,
    vaosFaixa({ trechos: [{ ini: 0, fim: 5000, entra: 0 }] }, 0)[0].ocupa,
    vaosFaixa({ trechos: [{ ini: 0, fim: 5000, entra: 8000 }] }, 10000)[0].corte,
    vaosFaixa({ trechos: [{ ini: 3000, fim: 1000, entra: 0 }] }, 10000)[0].ocupa,   // fim antes do começo
    vaosFaixa({ trechos: [{ ini: 0, fim: 2000, entra: 0 }, { ini: 0, fim: 2000, entra: 0 }] }, 10000).map(v => v.ocupa)
  ]);
  t.conferir('vaos: faixa vazia', vaos2[0] === 0);
  t.conferir('vaos: entra depois do fim', vaos2[1] === 0);
  t.conferir('vaos: vídeo de 0 s', vaos2[2] === 0);
  t.conferir('vaos: cortado pelo fim', vaos2[3] === 'fim');
  t.conferir('vaos: fim antes do começo não fica negativo', vaos2[4] === 0, vaos2[4]);
  t.conferir('vaos: dois no mesmo momento, o primeiro não toca', igual(vaos2[5], [0, 2000]), vaos2[5]);

  // ---- faixasParaMontar ----
  const mont = await ev(() => {
    const p = JSON.parse(JSON.stringify(projetos.find(x => x.id === 'rico')));
    const r = faixasParaMontar(p);
    return { n: r.length, f1: r[0], f2: r[1], ate: r[0] && r[0].ate, total: Math.round(duracaoProjeto(p)) };
  });
  t.conferir('montar: faixa vazia fica de fora', mont.n === 2, mont);
  t.conferir('montar: ate = duração do vídeo', mont.ate === mont.total && mont.total === 16000, mont);
  t.conferir('montar: trecho de duração 0 fica de fora', mont.f1.trechos.length === 2, mont.f1);
  t.conferir('montar: sobreposto vem cortado', mont.f1.trechos[0].ocupa === 2000 && mont.f1.trechos[1].entra === 3000 && mont.f1.trechos[1].ocupa === 7000, mont.f1.trechos);
  t.conferir('montar: uri da fonte', mont.f1.trechos[0].uri === 'content://a/voz.m4a');
  t.conferir('montar: repetir enche o vídeo', mont.f2.trechos[0].ocupa === 16000 && mont.f2.volume === 30, mont.f2);
  const mont2 = await ev(() => [
    faixasParaMontar({ clipes: [], faixas: [] }).length,
    faixasParaMontar({ clipes: [{ ini: 0, fim: 5000 }] }).length,
    faixasParaMontar({ clipes: [{ ini: 0, fim: 5000 }], fontes: [], faixas: [{ id: 'x', trechos: [{ fonte: 'sumiu', ini: 0, fim: 3000, entra: 0 }] }] }).length,
    faixasParaMontar({ clipes: [{ ini: 0, fim: 5000 }], fontes: [{ id: 's', uri: 'u', duracao: 3000 }], faixas: [{ id: 'x', trechos: [{ fonte: 's', ini: 0, fim: 3000, entra: 0 }] }] })[0].volume
  ]);
  t.conferir('montar: projeto vazio', mont2[0] === 0);
  t.conferir('montar: projeto sem faixas', mont2[1] === 0);
  t.conferir('montar: fonte que sumiu não vai', mont2[2] === 0);
  t.conferir('montar: volume padrão 100', mont2[3] === 100);

  // ---- migrarProjetoFaixas ----
  const mig = await ev(() => {
    const r = {};
    const antigo = JSON.parse(JSON.stringify(projetos.find(x => x.id === 'antigo')));
    faixasDe(antigo); const a = JSON.stringify(antigo);
    migrarProjetoFaixas(antigo); faixasDe(antigo); faixasDe(antigo);
    r.idempotente = a === JSON.stringify(antigo);
    r.semLegado = !('musica' in antigo) && !('narracao' in antigo);
    r.nFaixas = antigo.faixas.length; r.nFontes = antigo.fontes.length;
    r.versao = antigo.versaoFaixas;
    const semFaixas = { id: 'x', clipes: [] }; migrarProjetoFaixas(semFaixas); r.semFaixas = Array.isArray(semFaixas.faixas) && semFaixas.faixas.length === 0;
    const textoNoLugar = { id: 'x', clipes: [], faixas: 'oi' }; migrarProjetoFaixas(textoNoLugar); r.faixasTexto = igual(textoNoLugar.faixas, []);
    const nulos = { id: 'x', clipes: [], faixas: [null, undefined, 3, 'a', { id: 'f', trechos: [null, { id: 't', fonte: 's', ini: 0, fim: 1, entra: 0 }] }] };
    const fx = faixasDe(nulos); r.nulos = fx.length === 1 && fx[0].trechos.length === 1;
    const nulos2 = JSON.stringify(nulos); faixasDe(nulos); r.nulosIdempotente = nulos2 === JSON.stringify(nulos);
    const musNula = { id: 'x', clipes: [], musica: null, narracao: { nome: 'sem uri' } }; faixasDe(musNula); r.legadoSemUri = musNula.faixas.length === 0 && !('musica' in musNula) && !('narracao' in musNula);
    r.nulo = migrarProjetoFaixas(null) === null && migrarProjetoFaixas(undefined) === undefined;
    const f36 = { id: 'x', clipes: [], faixas: [{ id: 'f', uri: 'a.mp3', arquivo: 'a.mp3', duracao: 5000, entra: 1000 }, { id: 'g' }] };
    faixasDe(f36); r.f36 = f36.faixas[0].trechos.length === 1 && f36.faixas[0].trechos[0].fim === 5000 && !('uri' in f36.faixas[0]) && f36.faixas[1].trechos.length === 0;
    return r;
    function igual(a, b) { return JSON.stringify(a) === JSON.stringify(b); }
  });
  for (const [k, v] of Object.entries(mig)) {
    if (k === 'nFaixas') t.conferir('migrar: 3 faixas no antigo', v === 3, v);
    else if (k === 'nFontes') t.conferir('migrar: 3 fontes no antigo', v === 3, v);
    else if (k === 'versao') t.conferir('migrar: versão 41', v === 41, v);
    else t.conferir('migrar: ' + k, v === true, v);
  }

  // ---- normalizarProjeto (carga com dados ruins) ----
  const norm = await ev(() => {
    const q = projetos.find(x => x.id === 'quebrado');
    const r = { textos: Array.isArray(q.clipes[0].textos) };
    const p1 = normalizarProjeto({}); r.vazio = !!p1.id && p1.nome === 'Projeto sem nome' && igual(p1.clipes, []);
    const p2 = normalizarProjeto({ id: 'x', nome: 'N', clipes: [null, { ini: '10', fim: 'x', volume: 'alto' }] });
    r.cenas = p2.clipes.length === 1 && p2.clipes[0].ini === 10 && p2.clipes[0].fim === 0 && p2.clipes[0].volume === 100;
    const bom = JSON.parse(JSON.stringify(projetos.find(x => x.id === 'rico'))), antes = JSON.stringify(bom);
    normalizarProjeto(bom); r.bomIgual = antes === JSON.stringify(bom);
    return r;
    function igual(a, b) { return JSON.stringify(a) === JSON.stringify(b); }
  });
  for (const [k, v] of Object.entries(norm)) t.conferir('normalizar: ' + k, v === true, v);

  // ---- duplicarProjeto ----
  const dup = await ev(() => {
    const p = projetos.find(x => x.id === 'rico'), i = projetos.indexOf(p);
    duplicarProjeto(p);
    const c = projetos[i + 1];
    const r = { lugar: c !== p && c.nome === 'Projeto rico (cópia)', id: c.id !== p.id, cenasIds: c.clipes.every((x, k) => x.id !== p.clipes[k].id) };
    c.faixas[0].trechos[0].ini = 999; c.clipes[0].textos[0].texto = 'mudou';
    r.independente = p.faixas[0].trechos[0].ini === 0 && p.clipes[0].textos[0].texto === 'Olá';
    const longo = { id: 'L', nome: 'x'.repeat(90), clipes: [] }; projetos.push(longo); duplicarProjeto(longo);
    r.nomeLimite = projetos[projetos.indexOf(longo) + 1].nome.length === 80;
    projetos.splice(projetos.indexOf(longo), 2); projetos.splice(i + 1, 1);
    return r;
  });
  for (const [k, v] of Object.entries(dup)) t.conferir('duplicar: ' + k, v === true, v);

  // ---- consertos da revisão (4.2e) ----
  const rev = await ev(() => {
    const r = {}; abrirProjeto(projetos.find(x => x.id === 'rico'));
    r.tempoRuim = lerTempo('1:75') === null && lerTempo('1:30') === 90000;
    r.nomesDistintos = typeof tirarTrecho === 'function' && tirarTrecho !== tirarTrechoDaFaixa;
    const n0 = (historico[P.id] || []).length;
    lembrar('teste'); descartarUltimoLembrete();
    r.descarta = (historico[P.id] || []).length === n0 && (rotulosHistorico[P.id] || []).length === n0;
    janelaAcoes('t', [['a', () => {}]]); janelaAcoes('t', [['b', () => {}]]);   // duas vezes: sem erro
    r.voltaFecha = $('acoes-projeto').open && window.voltarAndroid() === true && !$('acoes-projeto').open;
    return r;
  });
  for (const [k, v] of Object.entries(rev)) t.conferir('revisão: ' + k, v === true, v);

  // ---- apagar + desfazer ----
  const des = await ev(() => {
    const p = projetos.find(x => x.id === 'rico'); abrirProjeto(p);
    const r = {}, inicial = JSON.stringify(P);
    r.nada = desfazer() === false;
    apagarCena('c2'); r.apagou = P.clipes.length === 3 && !P.clipes.some(c => c.id === 'c2');
    desfazer(); r.cenaVolta = JSON.stringify(P) === inicial && P === p;
    tirarTrechoDaFaixa(P.faixas[0], P.faixas[0].trechos[1]); r.tirou = P.faixas[0].trechos.length === 2;
    desfazer(); r.trechoVolta = JSON.stringify(P) === inicial;
    tirarFaixa(1, false); r.tirouFaixa = P.faixas.length === 2;
    desfazer(); r.faixaVolta = JSON.stringify(P) === inicial;
    for (let k = 0; k < 45; k++) lembrar('passo ' + k);
    r.limite40 = historico[P.id].length === 40;
    historico[P.id].length = 0; rotulosHistorico[P.id].length = 0;
    // apagar projeto e restaurar no mesmo lugar
    P = null; mostrar('projetos');
    const pos = projetos.indexOf(p); apagarProjeto(p);
    r.projetoSaiu = !projetos.includes(p);
    $('b-restaurar-projeto').onclick(); r.projetoVolta = projetos.indexOf(p) === pos;
    return r;
  });
  for (const [k, v] of Object.entries(des)) t.conferir('desfazer: ' + k, v === true, v);
  const falaDesfazer = await ev(() => { abrirProjeto(projetos.find(x => x.id === 'rico')); apagarCena('c1'); desfazer(); return [$('status').textContent, capturaFala]; });
  await pg.waitForTimeout(80);
  t.conferir('desfazer diz o quê', /Desfeito: apagar a cena 1\./.test(await ev(() => $('status').textContent)), await ev(() => $('status').textContent));

  // ---- trecho com duração 0 e sobreposto ----
  const zero = await ev(() => {
    abrirProjeto(projetos.find(x => x.id === 'rico')); selecionarAba('faixa-0', false);
    const f = P.faixas[0], n = f.trechos.length, fo = fonteDe(P, 's1');
    porTrecho(f, fo, 1000, 1000, 0); const recusou0 = f.trechos.length === n;
    porTrecho(f, fo, 1000, 1040, 0); const recusou40 = f.trechos.length === n;
    porTrecho(f, null, 0, 5000, 0); const recusouSemFonte = f.trechos.length === n;
    const txt = textoTrecho(vaosFaixa(f, duracaoProjeto(P)).find(v => v.t.id === 't3'));
    const txtSob = textoTrecho(vaosFaixa(f, duracaoProjeto(P)).find(v => v.t.id === 't1'));
    return { recusou0, recusou40, recusouSemFonte, txt, txtSob };
  });
  t.conferir('trecho 0: recusa colocar vazio', zero.recusou0 && zero.recusou40);
  t.conferir('trecho sem fonte: recusa', zero.recusouSemFonte);
  t.conferir('trecho 0: diz que não toca', /Não toca/.test(zero.txt), zero.txt);
  t.conferir('sobreposto: diz que é cortado', /Cortado aos 2 segundos, porque o próximo trecho entra/.test(zero.txtSob), zero.txtSob);

  // ---- limite de faixas ----
  const lim = await ev(() => {
    abrirProjeto(projetos.find(x => x.id === 'vazio')); selecionarAba('audio', false);
    for (let k = 0; k < 8; k++) $('b-nova-faixa').onclick();
    const n = P.faixas.length;
    musicaNaFaixaNova({ uri: 'z.mp3', nome: 'z', duracao: 1000 });
    vozParaFaixa = 'nova'; vozNaFaixa(P, { uri: 'v.m4a', nome: 'v', duracao: 1000 });
    return { n, depois: P.faixas.length, max: MAX_FAIXAS, escondido: $('b-nova-faixa').hidden && $('b-musica').hidden && $('b-audio-gravar-voz').hidden };
  });
  t.conferir('limite: para em ' + lim.max, lim.n === lim.max && lim.depois === lim.max, lim);
  t.conferir('limite: botões somem', lim.escondido);

  // ---- foco depois de refazer a lista (R4) ----
  const r4 = await ev(async () => {
    const espera = ms => new Promise(ok => setTimeout(ok, ms));
    const r = {};
    // vídeo do YouTube chega com o foco numa cena
    abrirProjeto(projetos.find(x => x.id === 'rico')); selecionarAba('linha', false); await espera(100);
    navCenas.atual('c2'); desenharProjeto(); $('clipe-c2').focus();
    ytBaixando = { id: 'y1', para: 'projeto', projeto: P, tipo: 'video', titulo: 'T' };
    window.youtubeBaixou('y1', JSON.stringify({ uri: 'yt.mp4', nome: 'yt', duracao: 5000 }), '');
    await espera(50);
    r.cena = document.activeElement.id === 'clipe-c2' && document.activeElement.isConnected && P.clipes.length === 5;
    // botão Ações da cena também volta
    navCenas.atual('c3'); desenharProjeto(); $('clipe-c3-acoes').focus(); desenharProjeto(); r.acoes = document.activeElement.id === 'clipe-c3-acoes' && document.activeElement.isConnected;
    // som do YouTube chega com a faixa aberta e o foco num trecho
    selecionarAba('faixa-0', false); await espera(50);
    $('trecho-t2').focus();
    ytBaixando = { id: 'y2', para: 'projeto', projeto: P, tipo: 'audio', titulo: 'T' };
    window.youtubeBaixou('y2', JSON.stringify({ uri: 'yt.m4a', nome: 'som', duracao: 9000 }), '');
    await espera(50);
    r.trecho = document.activeElement.id === 'trecho-t2' && document.activeElement.isConnected;
    // na lista de faixas
    selecionarAba('audio', false); await espera(50);
    $('b-faixa-1').focus(); desenharProjeto();
    r.faixa = document.activeElement.id === 'b-faixa-1' && document.activeElement.isConnected;
    // elemento que sumiu de verdade: não inventa foco
    $('b-faixa-2').focus(); P.faixas.pop(); desenharProjeto();
    r.sumiu = document.activeElement === document.body || document.activeElement.id !== 'b-faixa-2';
    // foco em outra tela não é mexido
    $('b-ver-projeto').focus(); const e = document.activeElement; desenharProjeto(); r.fora = document.activeElement === e;
    return r;
  });
  for (const [k, v] of Object.entries(r4)) t.conferir('foco depois de refazer (R4): ' + k, v === true, v);

  // ---- R9: o que é falado ou escrito diz "cena", não "clipe" ----
  const r9 = await ev(() => {
    abrirProjeto(projetos.find(x => x.id === 'rico'));
    const textos = [];
    const vis = e => !e.closest('[hidden]') && !e.closest('script') && !e.closest('style');
    for (const id of ['tela-projeto', 'tela-clipe', 'tela-exportar', 'tela-projetos']) {
      if (id === 'tela-clipe') abrirClipe(0); else if (id === 'tela-exportar') abrirExportar(); else if (id === 'tela-projetos') { desenharInicio(); mostrar('projetos'); } else mostrar('projeto');
      for (const e of document.querySelectorAll('#' + id + ' *')) {
        if (!vis(e)) continue;
        for (const n of e.childNodes) if (n.nodeType === 3 && /\bclipes?\b/i.test(n.textContent)) textos.push(id + ': ' + n.textContent.trim().slice(0, 90));
        for (const a of ['aria-label', 'title', 'placeholder', 'alt']) if (e.getAttribute(a) && /\bclipes?\b/i.test(e.getAttribute(a))) textos.push(id + ' [' + a + ']: ' + e.getAttribute(a).slice(0, 90));
      }
    }
    // a página inteira, mesmo o que está escondido agora (outras telas, ajuda, opções de listas)
    for (const e of document.body.querySelectorAll('*')) {
      if (e.closest('script') || e.closest('style')) continue;
      for (const n of e.childNodes) if (n.nodeType === 3 && /\bclipes?\b/i.test(n.textContent)) textos.push('página: ' + n.textContent.trim().slice(0, 90));
      for (const a of ['aria-label', 'title', 'placeholder', 'alt']) if (e.getAttribute(a) && /\bclipes?\b/i.test(e.getAttribute(a))) textos.push('página [' + a + ']: ' + e.getAttribute(a).slice(0, 90));
    }
    return [...new Set(textos)];
  });
  t.conferir('R9: nenhuma tela de edição fala "clipe"', r9.length === 0, r9.slice(0, 12));
});
