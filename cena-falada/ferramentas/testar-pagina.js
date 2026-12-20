#!/usr/bin/env node
// Teste de varredura da página do Linear Video, sem aparelho: node cena-falada/ferramentas/testar-pagina.js
// Abre cada tela e cada aba do projeto com projetos de exemplo (fixtures.js), com uma ponte Android falsa que devolve ''
// para qualquer método, e clica em cada botão visível (e troca cada lista de opções) uma vez por estado. Quando o clique
// muda de tela, de aba ou abre uma janela, confere que o foco ficou num elemento visível (nunca no corpo da página) e
// recria a página para o próximo botão. Janelas de ações e perguntas também são varridas (cada botão delas uma vez).
// Captura erro de página, console.error e promessa rejeitada. Saída: 0 se tudo passou, 1 se algo falhou (com o motivo).
// Modos (argumento): telas (telas fora do projeto), abas (abas dos 4 projetos de exemplo), faixas (faixa e trechos),
// tudo (padrão). Ex.: node cena-falada/ferramentas/testar-pagina.js telas. Os estados rodam em paralelo (TESTE_PARALELO,
// padrão 4) e cada um que termina mostra o andamento. Cada modo leva menos de 100 s; tudo também, com 4 em paralelo.
// TESTE_VERBOSO=1 mostra cada clique. TESTE_SO=<filtro> roda só os estados cujo nome contém o filtro.
'use strict';
const path = require('path');
let chromium;
try { ({ chromium } = require('playwright')); } catch (e) { ({ chromium } = require('/opt/node22/lib/node_modules/playwright')); }
const { projetos } = require('./fixtures.js');

const WEB = path.join(__dirname, '..', 'web', 'index.html');
const URL = 'file://' + WEB;
const VERBOSO = !!process.env.TESTE_VERBOSO;
const SO = process.env.TESTE_SO || '';
const MODO = process.argv[2] || 'tudo';
const PARALELO = Math.max(1, +process.env.TESTE_PARALELO || 4);
const MODOS = {
  telas: n => !n.startsWith('projeto-'),
  abas: n => n.startsWith('projeto-') && !/-faixa/.test(n),
  faixas: n => /^projeto-.*-faixa/.test(n),
  tudo: () => true
};
if (!MODOS[MODO]) { console.log('Modo desconhecido: ' + MODO + '. Use telas, abas, faixas ou tudo.'); process.exit(1); }

// Estados de partida: nome e código que roda na página para chegar lá.
const abrir = id => "abrirProjeto(projetos.find(p => p.id === '" + id + "'));";
const ESTADOS = [
  ['inicio', ''],
  ['gravarmenu', "mostrar('gravarmenu');"],
  ['projetos', "desenharInicio(); mostrar('projetos');"],
  ['youtube', "abrirYoutube('projetos');"],
  ['youtube-aceito', "CFG.ytAviso = true; abrirYoutube('projetos');"],
  ['gravar', "abrirGravacao(null, 'video');"],
  ['ajustes', "abrirGravacao(null, 'video'); abrirAjustes('gravar');"],
  ['bipes', "abrirBipes('config');"],
  ['live', 'abrirLive();'],
  ['config', "mostrar('config');"],
  ['ajuda', "mostrar('ajuda');"],
  ['fotos', 'abrirFotos();'],
  ['som', abrir('rico') + " $('b-som-novo').onclick();"],
  ['audio', abrir('rico') + " $('b-audio-novo').onclick();"],
  ['som-sem-projeto', "mostrar('som');"],
  ['audio-sem-projeto', "mostrar('audio');"],
  ['montagem-nova', 'abrirMontagem(null);'],
  ['slides-novo', 'abrirSlides(null);'],
  ['ia', abrir('rico') + ' abrirIA();'],
  ['fundo', abrir('rico') + ' abrirFundo();'],
  ['exportar', abrir('rico') + ' abrirExportar();'],
  ['montagem-projeto', abrir('rico') + " abrirMontagem(P);"],
  ['slides-projeto', abrir('rico') + " abrirSlides(P, true);"],
  ['clipe-video', abrir('rico') + ' abrirClipe(0);'],
  ['clipe-foto', abrir('rico') + ' abrirClipe(1);'],
  ['clipe-youtube', abrir('rico') + ' abrirClipe(2);'],
  ['texto-novo', abrir('rico') + ' abrirClipe(0); abrirTexto(-1);'],
  ['texto-existente', abrir('rico') + ' abrirClipe(0); abrirTexto(0);']
];
for (const id of ['rico', 'vazio', 'antigo', 'quebrado']) {
  for (const aba of ['linha', 'midia', 'audio', 'texto', 'criar', 'resultado']) ESTADOS.push(['projeto-' + id + '-' + aba, abrir(id) + " selecionarAba('" + aba + "', false);"]);
}
ESTADOS.push(['projeto-rico-faixa1', abrir('rico') + " selecionarAba('faixa-0', false);"]);
ESTADOS.push(['projeto-rico-faixa1-trecho', abrir('rico') + " selecionarAba('faixa-0', false); abrirTrecho('t1');"]);
ESTADOS.push(['projeto-rico-faixa1-trecho-vazio', abrir('rico') + " selecionarAba('faixa-0', false); abrirTrecho('t3');"]);
ESTADOS.push(['projeto-rico-faixa2', abrir('rico') + " selecionarAba('faixa-1', false);"]);
ESTADOS.push(['projeto-rico-faixa3-vazia', abrir('rico') + " selecionarAba('faixa-2', false);"]);
ESTADOS.push(['projeto-antigo-faixa-musica', abrir('antigo') + " selecionarAba('faixa-1', false); abrirTrecho(P.faixas[1].trechos[0].id);"]);

// Botões que fecham o app ou abrem coisa de fora: o clique não diz nada sobre a página.
const PULAR = new Set(['#b-obter-chave', '#b-obter-pixabay', '#b-obter-pexels']);

async function novaPagina(browser, erros) {
  const ctx = await browser.newContext({ viewport: { width: 412, height: 915 }, locale: 'pt-BR' });
  // abrirSite troca location.href (no app a WebView manda para o navegador): aqui a navegação para fora é barrada
  await ctx.route(/^(https?|intent|market|mailto):/, r => r.abort());
  const pg = await ctx.newPage();
  pg.on('pageerror', e => erros.push('erro de página: ' + String(e.message || e).split('\n')[0]));
  pg.on('console', m => { if (m.type() === 'error') erros.push('console.error: ' + m.text().split('\n')[0]); });
  await pg.addInitScript(dados => {
    window.Android = new Proxy({}, { get: (o, k) => (k === 'then' ? undefined : () => '') });
    window.__rejeitadas = [];
    window.addEventListener('unhandledrejection', ev => window.__rejeitadas.push(String(ev.reason && ev.reason.message || ev.reason)));
    window.open = () => null;
    localStorage.clear();
    localStorage.setItem('cena.projetos', JSON.stringify(dados));
  }, projetos());
  await pg.goto(URL);
  await pg.waitForTimeout(150);
  return { ctx, pg };
}

// Na página: botões e listas visíveis e habilitados, com uma chave estável (id, ou texto + ordem).
function listarControles(escopo) {
  const raiz = escopo ? document.getElementById(escopo) : document;
  const dlg = [...document.querySelectorAll('dialog')].find(d => d.open);
  const vis = e => !!(e.offsetWidth || e.offsetHeight || e.getClientRects().length) && !e.closest('[hidden]') && !e.disabled;
  const r = [], vistos = {};
  for (const e of raiz.querySelectorAll('button, select')) {
    if (!vis(e)) continue;
    if (!escopo && dlg && !dlg.contains(e)) continue;
    if (!escopo && !dlg && e.closest('dialog')) continue;
    const txt = (e.getAttribute('aria-label') || e.textContent || '').trim().replace(/\s+/g, ' ').slice(0, 60);
    const base = e.id ? '#' + e.id : e.tagName.toLowerCase() + ':' + txt;
    vistos[base] = (vistos[base] || 0) + 1;
    r.push({ chave: base + (e.id ? '' : '@' + vistos[base]), tipo: e.tagName.toLowerCase(), txt });
  }
  return r;
}
// Na página: acha de novo o controle pela chave.
function acharControle(chave) {
  if (chave.startsWith('#')) return document.getElementById(chave.slice(1));
  const [base, n] = chave.split('@');
  const i = base.indexOf(':'), tag = base.slice(0, i), txt = base.slice(i + 1);
  const dlg = [...document.querySelectorAll('dialog')].find(d => d.open);
  const vis = e => !!(e.offsetWidth || e.offsetHeight || e.getClientRects().length) && !e.closest('[hidden]') && !e.disabled;
  const lista = [...document.querySelectorAll(tag)].filter(e => vis(e) && (!dlg || dlg.contains(e)) && (dlg || !e.closest('dialog')) &&
    (e.getAttribute('aria-label') || e.textContent || '').trim().replace(/\s+/g, ' ').slice(0, 60) === txt);
  return lista[+n - 1] || null;
}
function situacao() {
  const d = [...document.querySelectorAll('dialog')].find(x => x.open);
  return { tela: typeof telaAtual !== 'undefined' ? telaAtual : '', aba: typeof abaAtual !== 'undefined' ? abaAtual : '',
    janela: d ? d.id + ':' + (document.getElementById(d.id === 'pergunta' ? 'pg-titulo' : d.id === 'acoes-projeto' ? 'ap-titulo' : 'ds-titulo') || {}).textContent : '',
    trecho: typeof trechoAberto !== 'undefined' ? trechoAberto : null };
}
function focoBom() {
  const e = document.activeElement;
  if (!e || e === document.body || e === document.documentElement) return 'o foco ficou no corpo da página';
  if (!(e.offsetWidth || e.offsetHeight || e.getClientRects().length) || e.closest('[hidden]')) return 'o foco ficou num elemento escondido (' + (e.id || e.tagName) + ')';
  const d = [...document.querySelectorAll('dialog')].find(x => x.open);
  if (d && !d.contains(e)) return 'janela aberta, mas o foco ficou fora dela (' + (e.id || e.tagName) + ')';
  return '';
}

async function esperarFoco(pg) {
  let m = '';
  for (let i = 0; i < 8; i++) { m = await pg.evaluate(focoBom); if (!m) return ''; await pg.waitForTimeout(100); }
  return m;
}

// Clica (ou troca a opção). Devolve o que mudou.
async function acionar(pg, chave, tipo) {
  return pg.evaluate(({ chave, tipo, f }) => {
    const achar = (0, eval)('(' + f + ')');
    const e = achar(chave);
    if (!e) return 'sumiu';
    if (tipo === 'select') {
      const ops = [...e.options].filter(o => !o.disabled);
      const outra = ops.find(o => o.value !== e.value);
      if (!outra) return 'sem outra opção';
      e.value = outra.value; e.dispatchEvent(new Event('input', { bubbles: true })); e.dispatchEvent(new Event('change', { bubbles: true }));
    } else { e.focus(); e.click(); }
    return '';
  }, { chave, tipo, f: acharControle.toString() });
}

async function fecharJanela(pg) {
  await pg.evaluate(() => {
    for (const d of document.querySelectorAll('dialog')) if (d.open) {
      const c = d.querySelector('#pg-cancelar, #ap-cancelar, #ds-cancelar');
      if (c) c.click(); else d.close();
    }
  });
  await pg.waitForTimeout(120);
}

(async () => {
  const t0 = Date.now();
  const browser = await chromium.launch();
  const falhas = [];
  let cliques = 0, estadosFeitos = 0, janelasVarridas = 0;
  const janelasVistas = new Set();
  const normal = s => s.replace(/\d+/g, 'N').replace(/:.*$/, m => m.slice(0, 40));

  const fila = ESTADOS.filter(([nome]) => MODOS[MODO](nome) && (!SO || nome.includes(SO)));
  const total = fila.length;
  let feitos = 0;
  async function rodarEstado(nome, prep) {
    const t1 = Date.now();
    const erros = [];
    const { ctx, pg } = await novaPagina(browser, erros);
    const preparar = async () => {
      const e = await pg.evaluate(c => { try { (0, eval)(c); return ''; } catch (x) { return x.message; } }, prep);
      await pg.waitForTimeout(130);
      // grupos de ferramentas escondíveis abertos, para alcançar os botões de dentro
      await pg.evaluate(() => { for (const b of document.querySelectorAll('button.alternar')) { const g = document.getElementById(b.dataset.alvo); if (g && g.hidden && !b.closest('[hidden]')) b.click(); } });
      await pg.waitForTimeout(60);
      return e;
    };
    const ePrep = await preparar();
    if (ePrep) { falhas.push(nome + ': não abriu (' + ePrep + ')'); await ctx.close(); return; }
    const marcarErros = (onde) => { while (erros.length) falhas.push(nome + ', ' + onde + ': ' + erros.shift()); };
    marcarErros('ao abrir');
    const base = await pg.evaluate(situacao);
    const controles = await pg.evaluate(listarControles, null);
    estadosFeitos++;
    let suja = false;
    // recriar = recarregar a mesma página (o script de início põe os projetos de exemplo de novo)
    const recriar = async () => { await pg.goto(URL); await preparar(); suja = false; };

    for (const c of controles) {
      if (PULAR.has(c.chave)) continue;
      if (suja) await recriar();
      const r = await acionar(pg, c.chave, c.tipo);
      if (r === 'sumiu') { suja = true; continue; }
      cliques++;
      await pg.waitForTimeout(c.tipo === 'select' ? 80 : 160);
      let s = await pg.evaluate(situacao);
      const rej = await pg.evaluate(() => window.__rejeitadas.splice(0));
      rej.forEach(m => erros.push('promessa rejeitada: ' + m));
      const mudou = s.tela !== base.tela || s.aba !== base.aba || s.janela !== '' || s.trecho !== base.trecho;
      if (VERBOSO) console.log(nome + ' > ' + c.chave + ' => ' + JSON.stringify(s));
      // o foco é conferido sempre: o botão tocado recebe o foco antes (como no TalkBack); se a lista for refeita e o
      // foco cair no corpo da página, o leitor de tela volta para o começo (achado R4)
      const m = await esperarFoco(pg);
      if (m) falhas.push(nome + ', ' + c.chave + ' (' + c.txt + '): ' + m + ' [tela ' + s.tela + ', aba ' + s.aba + (s.janela ? ', janela ' + s.janela.slice(0, 50) : '') + ']');
      if (mudou) suja = true;
      marcarErros(c.chave);
      // janela nova: varre os botões dela (uma vez por tipo de janela)
      if (s.janela) {
        const tipo = normal(s.janela);
        if (!janelasVistas.has(tipo)) {
          janelasVistas.add(tipo);
          const dentro = await pg.evaluate(listarControles, s.janela.split(':')[0]);
          for (const d of dentro) {
            if (d.chave === '#pg-valor') continue;
            await recriar();
            await acionar(pg, c.chave, c.tipo); await pg.waitForTimeout(160);
            if (s.janela.startsWith('pergunta')) await pg.fill('#pg-valor', '3').catch(() => {});
            const r2 = await acionar(pg, d.chave, d.tipo);
            if (r2) continue;
            cliques++; janelasVarridas++;
            await pg.waitForTimeout(200);
            const s2 = await pg.evaluate(situacao);
            const rej2 = await pg.evaluate(() => window.__rejeitadas.splice(0));
            rej2.forEach(m => erros.push('promessa rejeitada: ' + m));
            const m2 = await esperarFoco(pg);
            if (m2) falhas.push(nome + ', ' + c.chave + ' > ' + d.chave + ' (' + d.txt + '): ' + m2 + ' [tela ' + s2.tela + ', aba ' + s2.aba + (s2.janela ? ', janela ' + s2.janela.slice(0, 50) : '') + ']');
            marcarErros(c.chave + ' > ' + d.chave);
            if (VERBOSO) console.log('   janela > ' + d.chave + ' => ' + JSON.stringify(s2));
          }
          suja = true;
        } else await fecharJanela(pg);
      }
    }
    await pg.waitForTimeout(100);
    marcarErros('no fim');
    await ctx.close();
    feitos++;
    console.log('[' + feitos + ' de ' + total + '] ' + nome + ': ' + controles.length + ' controles, ' + ((Date.now() - t1) / 1000).toFixed(1) + ' s.');
  }
  // fila com PARALELO páginas ao mesmo tempo
  let prox = 0;
  const trabalhador = async () => { while (prox < fila.length) { const [nome, prep] = fila[prox++]; await rodarEstado(nome, prep); } };
  await Promise.all(Array.from({ length: Math.min(PARALELO, fila.length) }, trabalhador));
  await browser.close();
  const unicas = [...new Set(falhas)];
  console.log('Varredura da página (' + MODO + '): ' + estadosFeitos + ' estados, ' + cliques + ' cliques (' + janelasVarridas + ' dentro de janelas), ' + unicas.length + ' falhas, ' + ((Date.now() - t0) / 1000).toFixed(1) + ' s.');
  unicas.forEach(f => console.log('FALHA: ' + f));
  process.exit(unicas.length ? 1 : 0);
})().catch(e => { console.log('O teste quebrou: ' + (e && e.stack || e)); process.exit(1); });
