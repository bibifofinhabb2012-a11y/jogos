// Sinastria (Ânima), tela e textos. Cálculo em sinastria-motor.js, textos em sinastria-dados.js, imagem em sinastria-roda.js.
// Carregado depois de mapa.js (usa mptLer, mpCalcular, mptGraus, MPT_CHAVE e os globais de app.js: $, A, falar, ir, guardar, guardado, PREPARAR).
// Os mapas vêm dos mapas guardados em Mapa astral (o mapa é guardado sozinho quando é calculado). Para tirar o recurso, veja sinastria-motor.js.
'use strict';

const SNT_CHAVE = 'tarot.sinastrias';
let sntUltimo = null;

const sntPlural = (n, um, varios) => n + ' ' + (n === 1 ? um : varios);

/** Nome falado da pessoa: o nome do mapa guardado, ou "Pessoa 1" / "Pessoa 2". */
function sntNome(item, n) { return item.nome && item.nome.indexOf('Nascido em') !== 0 ? item.nome : 'Pessoa ' + n; }

function sntNomePonto(r, id) { const p = r.planetas.find((x) => x.id === id); return p ? p.nome : (id === 'asc' ? 'Ascendente' : 'Meio do Céu'); }

/** Texto de significado de um contato. */
function sntSignificado(a, nA, nB, rA, rB) {
  const par = [a.a, a.b].sort().join('|');
  const tipo = a.natureza === 'tensao' && a.nome === 'oposição' ? 'oposicao' : a.natureza;
  const saturno = (a.a === 'saturno' && SND_SATURNO_COM.indexOf(a.b) >= 0) || (a.b === 'saturno' && SND_SATURNO_COM.indexOf(a.a) >= 0);
  if (SND_PAR[par]) return SND_PAR[par][a.natureza];
  if (saturno) return a.natureza === 'fluxo' ? SND_SATURNO.fluxo : SND_SATURNO.resto;
  return SND_GENERICO[tipo](SND_PAPEL[a.a], SND_PAPEL[a.b], nA, nB);
}

function sntLinhaAspecto(a, nA, nB, rA, rB) {
  const dg = Math.floor(a.desvio), mn = Math.round((a.desvio - dg) * 60);
  return sntNomePonto(rA, a.a) + ' de ' + nA + ' em ' + a.nome + ' com ' + sntNomePonto(rB, a.b) + ' de ' + nB + ', a ' + dg + (dg === 1 ? ' grau' : ' graus') + ' e ' + mn + (mn === 1 ? ' minuto' : ' minutos') + ' do exato.';
}

/** Resultado em frases curtas. */
function sntFrases(s, rA, rB, nA, nB) {
  const p = [];
  p.push('Sinastria entre ' + nA + ' e ' + nB + '.');
  const sem = [];
  if (!rA.temHora) sem.push(nA); if (!rB.temHora) sem.push(nB);
  if (sem.length) p.push('Sem a hora de nascimento de ' + sem.join(' e ') + ', não há Ascendente, Meio do Céu nem casas dessa pessoa. A Lua também pode mudar de signo no dia, então os contatos com ela são menos certos.');
  const r = s.resumo;
  p.push('Entre os dois mapas há ' + sntPlural(r.total, 'contato', 'contatos') + ': ' + sntPlural(r.fluxo, 'de fluxo', 'de fluxo') + ', ' + sntPlural(r.tensao, 'de tensão', 'de tensão') + ' e ' + sntPlural(r.conjuncao, 'conjunção', 'conjunções') + '. Contagem por quantidade: não mede a qualidade da relação.');
  p.push(r.fluxo > r.tensao * 1.5 ? 'Predomina o fluxo: há bastante apoio natural entre os dois.' : r.tensao > r.fluxo * 1.5 ? 'Predominam as tensões: há bastante atrito e movimento, que pedem conversa.' : 'Fluxo e tensão estão equilibrados.');
  const destaque = s.aspectos.slice(0, 8), resto = s.aspectos.slice(8, 40);
  if (destaque.length) p.push('Contatos principais, dos mais importantes aos menos:');
  destaque.forEach((a) => p.push(sntLinhaAspecto(a, nA, nB, rA, rB)));
  if (resto.length) p.push('Outros contatos:');
  resto.forEach((a) => p.push(sntLinhaAspecto(a, nA, nB, rA, rB)));
  if (s.aspectos.length > 40) p.push('Mais ' + (s.aspectos.length - 40) + ' contatos mais fracos não foram listados.');
  if (s.casasAemB) {
    p.push('Casas cruzadas: em que casa do mapa de um cai cada planeta do outro.');
    const nomes = { sol: 'Sol', lua: 'Lua', mercurio: 'Mercúrio', venus: 'Vênus', marte: 'Marte' };
    s.casasAemB.concat(s.casasBemA).forEach((c, i) => {
      if (!nomes[c.id]) return;
      const dono = i < s.casasAemB.length ? nA : nB, em = i < s.casasAemB.length ? nB : nA;
      p.push(nomes[c.id] + ' de ' + dono + ' cai na casa ' + c.casa + ' de ' + em + '.');
    });
  }
  const el = s.elementos;
  [[nA, el[0]], [nB, el[1]]].forEach(([n, e]) => p.push(n + ': fogo ' + e.el[0] + ', terra ' + e.el[1] + ', ar ' + e.el[2] + ', água ' + e.el[3] + '. Cardinal ' + e.mo[0] + ', fixo ' + e.mo[1] + ', mutável ' + e.mo[2] + '.'));
  p.push('Mapa composto, o ponto médio de cada par. Mostra a relação como um terceiro mapa.');
  s.composto.forEach((x) => p.push(x.nome + ' composto em ' + x.signoNome + ', ' + mptGraus(x) + '.'));
  return p;
}

/** Leitura com os significados. */
function sntLeitura(s, rA, rB, nA, nB) {
  const p = [SND_AVISO];
  const top = s.aspectos.slice(0, 12);
  if (top.length) p.push('Os contatos principais, com o significado de cada um:');
  top.forEach((a) => p.push(sntLinhaAspecto(a, nA, nB, rA, rB) + ' ' + sntSignificado(a, nA, nB, rA, rB)));
  if (s.casasAemB) {
    p.push('Casas cruzadas. O planeta de uma pessoa cai numa casa da outra, e é nessa área da vida que ele é sentido:');
    const nomes = { sol: 'Sol', lua: 'Lua', venus: 'Vênus', marte: 'Marte' };
    s.casasAemB.concat(s.casasBemA).forEach((c, i) => {
      if (!nomes[c.id]) return;
      const dono = i < s.casasAemB.length ? nA : nB, em = i < s.casasAemB.length ? nB : nA;
      p.push(nomes[c.id] + ' de ' + dono + ' na casa ' + c.casa + ' de ' + em + ': ' + MPD_CASA[c.casa - 1] + '.');
    });
  }
  const soma = [0, 1, 2, 3].map((k) => s.elementos[0].el[k] + s.elementos[1].el[k]);
  const max = Math.max.apply(null, soma);
  if (soma.filter((x) => x === max).length === 1) p.push(SND_ELEMENTO_TEXTO[soma.indexOf(max)]);
  else p.push('Os elementos estão repartidos, sem um que domine a relação.');
  const comp = s.composto.find((x) => x.id === 'sol'), lua = s.composto.find((x) => x.id === 'lua');
  p.push('No mapa composto, o Sol em ' + comp.signoNome + ' mostra para onde a relação aponta como um todo, e a Lua em ' + lua.signoNome + ' mostra o clima emocional que ela cria.');
  return p;
}

function sntItens() { return guardado(MPT_CHAVE, []); }

function sntPreencherListas() {
  const lista = sntItens();
  ['sn-a', 'sn-b'].forEach((id, k) => {
    const sel = $(id), antes = sel.value;
    sel.innerHTML = '';
    lista.forEach((it, i) => { const o = document.createElement('option'); o.value = String(i); o.textContent = it.nome + ', ' + it.data; sel.appendChild(o); });
    sel.value = antes && sel.querySelector('option[value="' + antes + '"]') ? antes : String(Math.min(k, lista.length - 1));
  });
  const poucos = lista.length < 2;
  $('sn-aviso').hidden = !poucos;
  $('sn-form').hidden = poucos;
}

function sntListarSalvas() {
  const ul = $('sn-salvos'), lista = guardado(SNT_CHAVE, []);
  ul.innerHTML = '';
  $('sn-salvos-titulo').hidden = !lista.length; ul.hidden = !lista.length; $('sn-apagar').hidden = !lista.length;
  lista.forEach((it, i) => {
    const li = document.createElement('li'), b = document.createElement('button');
    b.textContent = sntNome(it.a, 1) + ' e ' + sntNome(it.b, 2);
    b.onclick = () => sntCalcular(it.a, it.b, false);
    li.appendChild(b); ul.appendChild(li);
  });
}

/** Imagens da sinastria: a roda dupla e a capa (JPEG em data URL). */
async function sntRoda() {
  const cv = document.createElement('canvas');
  await snrBiroda(cv, sntUltimo.rA, sntUltimo.rB, sntUltimo.nA, sntUltimo.nB, sntUltimo.s.aspectos);
  return cv.toDataURL('image/jpeg', 0.9);
}
async function sntCapa() {
  const cv = document.createElement('canvas');
  await snrCapa(cv, sntUltimo.rA, sntUltimo.rB, sntUltimo.nA, sntUltimo.nB);
  return cv.toDataURL('image/jpeg', 0.9);
}

/** Cartões dos temas: título, nível em palavras, resumo e um botão que abre os detalhes. */
function sntMostrarTemas(temas) {
  const box = $('sn-temas'); box.innerHTML = '';
  temas.forEach((t, i) => {
    const cartao = document.createElement('div'); cartao.className = 'sn-cartao';
    const h = document.createElement('h3'); h.className = 'sn-cartao-titulo'; h.textContent = t.titulo;
    const nivel = document.createElement('span'); nivel.className = 'sn-nivel sn-' + t.nivel; nivel.textContent = t.rotulo;
    const resumo = document.createElement('p'); resumo.textContent = t.resumo;
    const corpo = document.createElement('div'); corpo.id = 'sn-tema-' + i; corpo.hidden = true;
    t.detalhe.forEach((d) => { const p = document.createElement('p'); p.textContent = d; corpo.appendChild(p); });
    const ajuda = document.createElement('p'); ajuda.className = 'sn-ajuda'; ajuda.textContent = 'O que ajuda: ' + t.ajuda; corpo.appendChild(ajuda);
    const b = document.createElement('button'); b.type = 'button'; b.className = 'topico';
    b.textContent = 'Detalhes: ' + t.titulo; b.setAttribute('aria-expanded', 'false'); b.setAttribute('aria-controls', corpo.id);
    b.onclick = () => { const abrir = b.getAttribute('aria-expanded') !== 'true'; b.setAttribute('aria-expanded', String(abrir)); corpo.hidden = !abrir; };
    h.appendChild(document.createTextNode(' ')); h.appendChild(nivel);
    cartao.appendChild(h); cartao.appendChild(resumo); cartao.appendChild(b); cartao.appendChild(corpo);
    box.appendChild(cartao);
  });
}

/** Imagens na tela, com descrição para o leitor de tela. */
async function sntMostrarImagens() {
  const u = sntUltimo, desc = snrDescricao(u.rA, u.rB, u.nA, u.nB);
  try { $('sn-capa').src = await sntCapa(); $('sn-capa').alt = desc; $('sn-capa').hidden = false; } catch (err) { $('sn-capa').hidden = true; }
  try { $('sn-roda').src = await sntRoda(); $('sn-roda').alt = 'Roda dupla da sinastria, com ' + u.nA + ' por dentro e ' + u.nB + ' por fora. O texto acima traz tudo.'; $('sn-roda').hidden = false; } catch (err) { $('sn-roda').hidden = true; }
}

function sntCalcular(itemA, itemB, salvar) {
  if (typeof snCalcular !== 'function' || typeof mpCalcular !== 'function' || typeof Astronomy === 'undefined') { falar('O cálculo não carregou. Feche e abra o Ânima.', true); return; }
  const eA = mptLer(itemA), eB = mptLer(itemB);
  const erro = eA.erro ? eA : eB.erro ? eB : null;
  if (erro) { falar('Um dos mapas guardados tem dado inválido: ' + erro.erro, true); return; }
  const calc = (e) => mpCalcular({ ano: e.dt.y, mes: e.dt.m, dia: e.dt.d, hora: e.hora, min: e.min, fuso: e.fuso, lat: e.lat, lon: e.lon, casas: e.casas });
  const rA = calc(eA), rB = calc(eB);
  let nA = sntNome(itemA, 1), nB = sntNome(itemB, 2);
  if (nA === nB) { nA += ' (1)'; nB += ' (2)'; }
  const s = snCalcular(rA, rB), partes = sntFrases(s, rA, rB, nA, nB), leit = stmCalcular(s, rA, rB, nA, nB);
  sntUltimo = { titulo: 'Sinastria de ' + nA + ' e ' + nB, partes, s, rA, rB, nA, nB, temas: leit.temas, resumo: leit.resumo };
  $('sn-leitura').hidden = true;
  $('sn-res-titulo').textContent = sntUltimo.titulo;
  $('sn-res-resumo').textContent = leit.resumo;
  sntMostrarTemas(leit.temas);
  const box = $('sn-res-texto'); box.innerHTML = '';
  partes.forEach((t) => { const el = document.createElement('p'); el.textContent = t; box.appendChild(el); });
  $('sn-todos').setAttribute('aria-expanded', 'false'); $('sn-todos-corpo').hidden = true;
  $('sn-resultado').hidden = false;
  sntMostrarImagens();
  if (salvar) {
    const lista = guardado(SNT_CHAVE, []).filter((x) => !(sntNome(x.a, 1) === sntNome(itemA, 1) && x.a.data === itemA.data && x.b.data === itemB.data && sntNome(x.b, 2) === sntNome(itemB, 2)));
    lista.unshift({ a: itemA, b: itemB });
    guardar(SNT_CHAVE, lista.slice(0, 20));
    sntListarSalvas();
  }
  falar(leit.resumo + ' ' + leit.temas.map(stmFalar).join(' ') + ' O resultado está na tela, por temas.');
  setTimeout(() => $('sn-res-titulo').focus(), 120);
}

PREPARAR.sinastria = () => { sntPreencherListas(); sntListarSalvas(); };

$('b-sinastria').onclick = () => ir('sinastria');
$('sn-ir-mapa').onclick = () => ir('mapa');
$('sn-calcular').onclick = () => {
  const lista = sntItens(), a = +$('sn-a').value, b = +$('sn-b').value;
  if (a === b) { falar('Escolha dois mapas diferentes.', true); $('sn-b').focus(); return; }
  sntCalcular(lista[a], lista[b], true);
};
$('sn-mandar').onclick = () => { if (sntUltimo) A.mandarTexto(sntUltimo.titulo + '\n' + sntUltimo.partes.join('\n')); };
$('sn-ler').onclick = () => {
  if (!sntUltimo) return;
  const partes = sntLeitura(sntUltimo.s, sntUltimo.rA, sntUltimo.rB, sntUltimo.nA, sntUltimo.nB);
  sntUltimo.leitura = partes;
  const box = $('sn-leitura-texto'); box.innerHTML = '';
  partes.forEach((t) => { const el = document.createElement('p'); el.textContent = t; box.appendChild(el); });
  $('sn-leitura').hidden = false;
  falar(partes.slice(0, 3).join(' ') + ' A leitura completa está na tela, por itens.');
  setTimeout(() => $('sn-leitura-titulo').focus(), 120);
};
$('sn-mandar-leitura').onclick = () => { if (sntUltimo && sntUltimo.leitura) A.mandarTexto(sntUltimo.titulo + '\n' + sntUltimo.partes.join('\n') + '\n\nLeitura\n' + sntUltimo.leitura.join('\n')); };
const sntNomeImg = (qual) => 'Ânima - ' + sntUltimo.titulo + ' - ' + qual;
/** Monta a imagem pedida e manda ou guarda. */
async function sntImagem(qual, acao) {
  if (!sntUltimo) return;
  try {
    falar('Montando a imagem.');
    const url = qual === 'capa' ? await sntCapa() : await sntRoda();
    if (acao === 'mandar') A.mandarImagem(url, '', sntNomeImg(qual)); else A.guardarImagem(url, sntNomeImg(qual));
  } catch (e) { falar('Não consegui montar a imagem: ' + e.message, true); }
}
$('sn-mandar-roda').onclick = () => sntImagem('roda', 'mandar');
$('sn-guardar-roda').onclick = () => sntImagem('roda', 'guardar');
$('sn-mandar-capa').onclick = () => sntImagem('capa', 'mandar');
$('sn-guardar-capa').onclick = () => sntImagem('capa', 'guardar');
$('sn-todos').onclick = () => { const abrir = $('sn-todos').getAttribute('aria-expanded') !== 'true'; $('sn-todos').setAttribute('aria-expanded', String(abrir)); $('sn-todos-corpo').hidden = !abrir; };

/** O texto que vai para a consulta: o mesmo do PDF (resumo, temas explicados e contatos), mais a leitura se foi aberta. */
function sntTextoCompleto(u) {
  const l = [u.resumo, '', 'Resumo da relação'];
  u.temas.forEach((t) => l.push(t.titulo + ': ' + t.rotulo + '. ' + t.resumo));
  u.temas.forEach((t) => l.push('', t.titulo + ': ' + t.rotulo, ...t.detalhe, 'O que ajuda: ' + t.ajuda));
  l.push('', 'Todos os contatos', ...u.partes);
  if (u.leitura) l.push('', 'Leitura', ...u.leitura);
  return l.join('\n');
}

// ---------------------------------------------------------------- PDF (usa maisFazerPdf e maisPaginar, de mais-comum.js)
/** Blocos do PDF: capa, resumo, roda dupla, um bloco por tema, todos os contatos e o aviso. */
async function sntBlocosPdf() {
  const u = sntUltimo, desc = snrDescricao(u.rA, u.rB, u.nA, u.nB);
  const capa = document.createElement('canvas'), roda = document.createElement('canvas');
  await snrCapa(capa, u.rA, u.rB, u.nA, u.nB); await snrBiroda(roda, u.rA, u.rB, u.nA, u.nB, u.s.aspectos);
  const b = [{ t: 'h1', s: u.titulo }, { t: 'peq', s: new Date().toLocaleDateString('pt-BR') }, { t: 'img', cv: capa, w: 1394 }, { t: 'peq', s: desc }, { t: 'p', s: u.resumo }];
  b.push({ t: 'h2', s: 'Resumo da relação' });
  u.temas.forEach((t) => b.push({ t: 'p', s: t.titulo + ': ' + t.rotulo + '. ' + t.resumo }));
  b.push({ t: 'quebra' }, { t: 'img', cv: roda, w: 1000 }, { t: 'peq', s: 'Roda dupla: ' + u.nA + ' por dentro e ' + u.nB + ' por fora. Linhas douradas são fluxo e conjunção; prateadas, tensão.' });
  u.temas.forEach((t) => {
    b.push({ t: 'h2', s: t.titulo + ': ' + t.rotulo });
    t.detalhe.forEach((d) => b.push({ t: 'p', s: d }));
    b.push({ t: 'p', s: 'O que ajuda: ' + t.ajuda });
  });
  b.push({ t: 'h2', s: 'Todos os contatos' });
  u.partes.forEach((t) => b.push({ t: 'peq', s: t }));
  b.push({ t: 'sep' }, { t: 'peq', s: SND_AVISO });
  return b;
}
async function sntPdf(acao) {
  if (!sntUltimo) return;
  try {
    const blocos = await sntBlocosPdf();
    await maisFazerPdf('Ânima - ' + sntUltimo.titulo, blocos, acao);
  } catch (e) { falar('Não consegui montar o PDF: ' + e.message, true); }
}
$('sn-pdf-guardar').onclick = () => sntPdf('guardar');
$('sn-pdf-mandar').onclick = () => sntPdf('mandar');
$('sn-apagar').onclick = () => { guardar(SNT_CHAVE, []); sntListarSalvas(); falar('Apaguei as sinastrias guardadas neste aparelho.'); };
