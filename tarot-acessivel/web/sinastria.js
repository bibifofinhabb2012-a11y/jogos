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

function sntRoda() {
  const cv = document.createElement('canvas');
  snrDesenhar(cv, sntUltimo.rA, sntUltimo.rB, sntUltimo.nA, sntUltimo.nB, sntUltimo.s.aspectos);
  return cv.toDataURL('image/jpeg', 0.9);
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
  const s = snCalcular(rA, rB), partes = sntFrases(s, rA, rB, nA, nB);
  sntUltimo = { titulo: 'Sinastria de ' + nA + ' e ' + nB, partes, s, rA, rB, nA, nB };
  $('sn-leitura').hidden = true;
  $('sn-res-titulo').textContent = sntUltimo.titulo;
  const box = $('sn-res-texto'); box.innerHTML = '';
  partes.forEach((t) => { const el = document.createElement('p'); el.textContent = t; box.appendChild(el); });
  $('sn-resultado').hidden = false;
  try { $('sn-roda').src = sntRoda(); $('sn-roda').hidden = false; } catch (err) { $('sn-roda').hidden = true; }
  if (salvar) {
    const lista = guardado(SNT_CHAVE, []).filter((x) => !(sntNome(x.a, 1) === sntNome(itemA, 1) && x.a.data === itemA.data && x.b.data === itemB.data && sntNome(x.b, 2) === sntNome(itemB, 2)));
    lista.unshift({ a: itemA, b: itemB });
    guardar(SNT_CHAVE, lista.slice(0, 20));
    sntListarSalvas();
  }
  falar(partes.slice(0, 4).join(' ') + ' O resultado está na tela, por itens.');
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
$('sn-ouvir').onclick = () => { if (sntUltimo) falar(sntUltimo.partes.join(' ')); };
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
$('sn-ouvir-leitura').onclick = () => { if (sntUltimo && sntUltimo.leitura) falar(sntUltimo.leitura.join(' ')); };
$('sn-mandar-leitura').onclick = () => { if (sntUltimo && sntUltimo.leitura) A.mandarTexto(sntUltimo.titulo + '\n' + sntUltimo.partes.join('\n') + '\n\nLeitura\n' + sntUltimo.leitura.join('\n')); };
const sntNomeImg = () => 'Ânima - ' + sntUltimo.titulo + ' - roda';
$('sn-mandar-roda').onclick = () => { if (!sntUltimo) return; try { falar('Montando a imagem.'); A.mandarImagem(sntRoda(), '', sntNomeImg()); } catch (e) { falar('Não consegui montar a imagem: ' + e.message, true); } };
$('sn-guardar-roda').onclick = () => { if (!sntUltimo) return; try { falar('Montando a imagem.'); A.guardarImagem(sntRoda(), sntNomeImg()); } catch (e) { falar('Não consegui montar a imagem: ' + e.message, true); } };
$('sn-apagar').onclick = () => { guardar(SNT_CHAVE, []); sntListarSalvas(); falar('Apaguei as sinastrias guardadas neste aparelho.'); };
