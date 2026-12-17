// Sinastria (Ânima 1.39), leitura por temas: comunicação, romance, segurança emocional, compromisso (casas cruzadas),
// apoios, desafios e "onde se opõem e se completam". Usa o resultado de snCalcular (sinastria-motor.js) e os textos de
// sinastria-dados.js / mapa-dados.js. Sem nota numérica de compatibilidade: cada tema tem um nível em palavras.
// Rascunho próprio em pt-BR, para revisão da pessoa. Sem gênero: usa os nomes.
// stmCalcular(s, rA, rB, nA, nB) devolve { resumo, temas: [{ id, titulo, nivel, rotulo, resumo, detalhe: [..], ajuda }] }.
// nivel: 'bom' | 'misto' | 'tenso' | 'quieto'. Para tirar o recurso: apague este arquivo e as chamadas stm* de sinastria.js.
'use strict';

const STM_NOME = { sol: 'Sol', lua: 'Lua', mercurio: 'Mercúrio', venus: 'Vênus', marte: 'Marte', jupiter: 'Júpiter', saturno: 'Saturno', urano: 'Urano', netuno: 'Netuno', plutao: 'Plutão', no: 'Nó Norte', asc: 'Ascendente', mc: 'Meio do Céu' };
const STM_COMUNICACAO = [['mercurio', 'mercurio'], ['mercurio', 'sol'], ['mercurio', 'lua'], ['mercurio', 'venus'], ['mercurio', 'marte'], ['mercurio', 'asc']];
const STM_ROMANCE = [['venus', 'marte'], ['venus', 'venus'], ['marte', 'marte'], ['sol', 'venus'], ['sol', 'marte'], ['lua', 'venus'], ['lua', 'marte'], ['venus', 'asc'], ['marte', 'asc']];
const STM_SEGURANCA = [['lua', 'lua'], ['lua', 'sol'], ['lua', 'venus'], ['lua', 'saturno'], ['lua', 'asc'], ['lua', 'jupiter'], ['lua', 'plutao']];
const STM_DURO = ['saturno', 'plutao', 'marte', 'urano', 'netuno'];

/** Casas que dizem respeito ao compromisso, e quais planetas pesam em cada uma (peso dobrado na 7). */
const STM_CASAS = { 7: ['sol', 'lua', 'venus', 'jupiter', 'saturno'], 4: ['sol', 'lua', 'venus', 'jupiter', 'saturno'], 5: ['sol', 'venus', 'marte', 'jupiter'], 8: ['lua', 'venus', 'marte', 'sol'], 10: ['sol', 'jupiter', 'saturno'] };

const STM_TEXTOS = {
  comunicacao: {
    titulo: 'Sintonia de comunicação',
    rotulo: ['Flui bem', 'Troca com ruídos', 'Pede paciência', 'Discreta'],
    resumo: ['Conversam no mesmo ritmo.', 'Se entendem, com alguns ruídos.', 'Pensam e falam de jeitos diferentes.', 'A conversa não é o ponto forte nem o fraco.'],
    ajuda: ['Aproveitem a boa conversa para decidir juntos as coisas importantes.', 'Combinem o momento de falar dos assuntos difíceis.', 'Antes de reagir, perguntem: "o que você quis dizer?".', 'O mapa não faz a conversa sozinho: criem o hábito de conversar.']
  },
  romance: {
    titulo: 'Química de romance',
    rotulo: ['Atração fácil', 'Faísca e atrito', 'Intensa e desafiadora', 'Discreta'],
    resumo: ['A atração vem com facilidade.', 'Atração forte, com faísca e atrito.', 'Química intensa, que também desafia.', 'Química discreta: cresce com a convivência.'],
    ajuda: ['Cuidem para a relação não ficar só na atração: conversem também.', 'Falem do que cada um quer e de como gosta de demonstrar afeto.', 'Deem tempo ao tempo: intensidade pede pausas.', 'Cultivem os momentos a dois, que é de onde a química nasce.']
  },
  seguranca: {
    titulo: 'Segurança emocional',
    rotulo: ['Acolhedora', 'Apoio e cobrança', 'Pede cuidado', 'Discreta'],
    resumo: ['Um acalma o mundo emocional do outro.', 'Acolhimento misturado com cobrança.', 'As necessidades emocionais pedem tradução.', 'A segurança vem mais do convívio que do mapa.'],
    ajuda: ['Deixem claro o que cada um faz para acolher o outro.', 'Falem do que sentem sem esperar que o outro adivinhe.', 'Perguntem do que o outro precisa para se sentir seguro.', 'Rotinas pequenas, repetidas, constroem a segurança.']
  }
};

const stmCap = (t) => t.charAt(0).toUpperCase() + t.slice(1);
const stmPrimeira = (t) => { const i = t.search(/[.!?](\s|$)/); return i < 0 ? t : t.slice(0, i + 1); };
const stmIdx = { bom: 0, misto: 1, tenso: 2, quieto: 3 };

function stmEm(a, lista) { return lista.some(([x, y]) => (a.a === x && a.b === y) || (a.a === y && a.b === x)); }

/** Peso de proximidade: 1,2 (exato) até 0,4 (no limite). */
function stmProx(a) { return Math.max(0.4, 1.2 - a.desvio / 8); }

/** Valor do contato para o tema. Em romance, a tensão também é faísca. */
function stmValor(a, romance) {
  const duro = STM_DURO.indexOf(a.a) >= 0 || STM_DURO.indexOf(a.b) >= 0;
  let v;
  if (a.natureza === 'fluxo') v = 1;
  else if (a.natureza === 'conjuncao') v = duro ? 0 : 0.7;
  else v = a.nome === 'oposição' ? -0.8 : -1;
  if (romance && v < 0) v = 0.3;
  return v * stmProx(a);
}

/** Linha curta de um contato (sem graus), para os detalhes. */
function stmLinha(a, nA, nB) {
  return STM_NOME[a.a] + ' de ' + nA + ' e ' + STM_NOME[a.b] + ' de ' + nB + ', em ' + a.nome + '.';
}

/** Tema que vive de contatos: devolve o nível pela soma dos valores e pela presença de contatos. */
function stmTemaContatos(id, lista, s, nA, nB, rA, rB) {
  const tx = STM_TEXTOS[id];
  const itens = s.aspectos.filter((a) => stmEm(a, lista));
  const soma = itens.reduce((t, a) => t + stmValor(a, id === 'romance'), 0);
  const nivel = !itens.length ? 'quieto' : soma >= 1.5 ? 'bom' : soma <= -1.5 ? 'tenso' : 'misto';
  const k = stmIdx[nivel];
  const detalhe = [];
  const top = itens.slice(0, 3);
  if (top.length) {
    detalhe.push(sntSignificado(top[0], nA, nB, rA, rB));
    if (top[1]) detalhe.push('Também pesa: ' + stmLinha(top[1], nA, nB) + (top[2] ? ' E ' + stmLinha(top[2], nA, nB) : ''));
  } else detalhe.push('Entre os pontos que contam para este tema, não há contato forte entre os dois mapas.');
  return { id, titulo: tx.titulo, nivel, rotulo: tx.rotulo[k], resumo: tx.resumo[k], detalhe, ajuda: tx.ajuda[k] };
}

/** Compromisso: em que casa do outro cai cada planeta, com a casa 7 em destaque (e as casas 4, 5, 8 e 10). */
function stmTemaCompromisso(s, nA, nB, rA, rB) {
  const titulo = 'Compromisso: as casas';
  if (!s.casasAemB || !s.casasBemA) {
    const sat = s.aspectos.filter((a) => (a.a === 'saturno' || a.b === 'saturno' || a.a === 'jupiter' || a.b === 'jupiter') && SN_DEZ_PESSOAIS.indexOf(a.a === 'saturno' || a.a === 'jupiter' ? a.b : a.a) >= 0).slice(0, 3);
    const detalhe = ['As casas cruzadas precisam da hora de nascimento dos dois. Sem ela, olhe os contatos de Saturno (compromisso) e de Júpiter (confiança):'];
    detalhe.push(sat.length ? sat.map((a) => stmLinha(a, nA, nB)).join(' ') : 'Não há contato forte de Saturno nem de Júpiter com os pontos pessoais.');
    return { id: 'compromisso', titulo, nivel: 'quieto', rotulo: 'Sem a hora', resumo: 'Sem a hora dos dois, não dá para ver as casas.', detalhe, ajuda: 'Se puder, ponha a hora de nascimento nos dois mapas e calcule de novo.' };
  }
  const colocacoes = [];
  [[s.casasAemB, nA, nB], [s.casasBemA, nB, nA]].forEach(([lista, dono, em]) => {
    lista.forEach((c) => {
      const planetas = STM_CASAS[c.casa];
      if (planetas && planetas.indexOf(c.id) >= 0) colocacoes.push({ id: c.id, casa: c.casa, dono, em, peso: c.casa === 7 ? 2 : 1 });
    });
  });
  colocacoes.sort((x, y) => y.peso - x.peso);
  const pontos = colocacoes.reduce((t, c) => t + c.peso, 0);
  const nivel = pontos >= 5 ? 'bom' : pontos >= 2 ? 'misto' : 'quieto';
  const rotulo = { bom: 'Terreno firme', misto: 'Em construção', quieto: 'Pouco marcado' }[nivel];
  const resumo = { bom: 'Vários planetas caem nas casas da parceria e do lar.', misto: 'Parceria pede combinar o rumo.', quieto: 'As casas do compromisso quase não se tocam.' }[nivel];
  const detalhe = ['Casas cruzadas: o planeta de uma pessoa cai numa casa do mapa da outra, e é nessa área da vida que ele é sentido. A casa 7 é a da parceria; a 4, do lar; a 5, do amor; a 8, da intimidade; a 10, dos projetos em comum.'];
  colocacoes.slice(0, 5).forEach((c) => detalhe.push(stmCap(SND_PAPEL[c.id]) + ' de ' + c.dono + ' (' + STM_NOME[c.id] + ') cai na casa ' + c.casa + ' de ' + c.em + ', a área de ' + MPD_CASA[c.casa - 1] + '.'));
  if (!colocacoes.length) detalhe.push('Nenhum planeta pessoal de um cai nessas casas do outro. Isso não impede o compromisso: ele vem mais da escolha do que do mapa.');
  const ajuda = { bom: 'Aproveitem o que já está natural: planejar a vida em comum.', misto: 'Conversem sobre o que cada um espera da parceria e da casa.', quieto: 'O compromisso se constrói por escolha: combinem o que querem construir.' }[nivel];
  return { id: 'compromisso', titulo, nivel, rotulo, resumo, detalhe, ajuda };
}
const SN_DEZ_PESSOAIS = ['sol', 'lua', 'mercurio', 'venus', 'marte', 'asc'];

/** Contato que conta para apoios e desafios: entre pontos pessoais (sem os planetas lentos) e a até 4 graus do exato. */
const STM_PESSOAIS = ['sol', 'lua', 'mercurio', 'venus', 'marte', 'jupiter', 'saturno', 'asc', 'mc'];
const stmConta = (a) => a.desvio <= 4 && STM_PESSOAIS.indexOf(a.a) >= 0 && STM_PESSOAIS.indexOf(a.b) >= 0;

/** Apoios: sextis, trígonos e conjunções que ajudam. */
function stmTemaApoios(s, nA, nB, rA, rB) {
  const itens = s.aspectos.filter((a) => stmConta(a) && (a.natureza === 'fluxo' || (a.natureza === 'conjuncao' && STM_DURO.indexOf(a.a) < 0 && STM_DURO.indexOf(a.b) < 0)));
  const n = itens.length;
  const nivel = n >= 5 ? 'bom' : 'quieto';
  const detalhe = n ? ['Onde a relação anda sozinha, sem esforço:'].concat(itens.slice(0, 4).map((a) => stmLinha(a, nA, nB))) : ['Poucos contatos de fluxo. O apoio entre vocês vem mais do esforço de cada um do que do mapa.'];
  if (itens[0]) detalhe.push(stmPrimeira(sntSignificado(itens[0], nA, nB, rA, rB)));
  return { id: 'apoios', titulo: 'Aspectos de suporte', nivel, rotulo: n === 1 ? '1 contato' : n + ' contatos', resumo: n >= 9 ? 'Muito apoio natural entre os dois.' : n >= 5 ? 'Há apoio natural em vários pontos.' : 'Pouco apoio automático.', detalhe, ajuda: 'Lembrem destes pontos quando o resto estiver difícil: é de onde vem o fôlego.' };
}

/** Desafios: quadraturas, oposições e contatos duros, que pedem trabalho e fazem crescer. */
function stmTemaDesafios(s, nA, nB, rA, rB) {
  const itens = s.aspectos.filter((a) => stmConta(a) && (a.natureza === 'tensao' || (a.natureza === 'conjuncao' && (a.a === 'saturno' || a.b === 'saturno'))));
  const n = itens.length;
  const nivel = n >= 9 ? 'tenso' : n >= 5 ? 'misto' : 'bom';
  const rotulo = n === 0 ? 'Sem atritos fortes' : n === 1 ? '1 ponto' : n + ' pontos';
  const detalhe = n ? ['Onde pedem conversa e jogo de cintura, e onde a relação amadurece:'].concat(itens.slice(0, 4).map((a) => stmLinha(a, nA, nB))) : ['Não há contatos de tensão fortes entre os mapas. Os desafios vão vir da vida, não do encontro.'];
  if (itens[0]) detalhe.push(stmPrimeira(sntSignificado(itens[0], nA, nB, rA, rB)));
  return { id: 'desafios', titulo: 'Desafios e crescimento', nivel, rotulo, resumo: n >= 9 ? 'Bastante atrito, e muito a aprender.' : n >= 5 ? 'Atritos que ensinam.' : 'Poucos atritos entre os mapas.', detalhe, ajuda: 'Tratem cada atrito como assunto a resolver juntos, não como prova de que algo está errado.' };
}

const STM_ELEMENTO_NOME = ['fogo', 'terra', 'ar', 'água'];
/** Elemento que domina um mapa (empate: o do Sol). */
function stmDominante(cont, r) {
  const max = Math.max.apply(null, cont.el);
  const empatados = [0, 1, 2, 3].filter((k) => cont.el[k] === max);
  const sol = r.planetas.find((p) => p.id === 'sol').signo % 4;
  return empatados.indexOf(sol) >= 0 ? sol : empatados[0];
}
const STM_PAR_ELEMENTOS = {
  '0|0': ['falam a mesma língua', 'Os dois têm pressa e entusiasmo. Falta quem segure o freio.'],
  '1|1': ['falam a mesma língua', 'Os dois buscam o concreto e a segurança. Cuidado para não travar na rotina.'],
  '2|2': ['falam a mesma língua', 'Os dois vivem de ideias e conversa. Cuidado para não ficar só na cabeça.'],
  '3|3': ['falam a mesma língua', 'Os dois sentem fundo e se entendem sem palavras. Cuidado para não se afogar juntos.'],
  '0|2': ['se completam', 'O fogo dá a faísca e o ar dá o espaço: a ideia de um alimenta a ação do outro.'],
  '1|3': ['se completam', 'A terra dá forma e a água dá sentimento: um sustenta o que o outro sente.'],
  '0|1': ['se contrastam', 'Um quer ir e o outro quer firmar o pé. Juntos, a ação ganha direção, se houver paciência.'],
  '2|3': ['se contrastam', 'Um pensa e o outro sente. A conversa pede cuidado com a emoção, e a emoção pede palavras.'],
  '0|3': ['se opõem', 'O fogo ferve e a água apaga: o ritmo de um pode atropelar a sensibilidade do outro. Se cuidarem, um dá coragem e o outro dá profundidade.'],
  '1|2': ['se opõem', 'A terra quer o concreto e o ar quer a ideia: um tira o outro do mundo da lua ou da rotina. Se cuidarem, um dá os pés no chão e o outro dá asas.']
};
const STM_MODO_TEXTO = ['inicia as coisas', 'sustenta e não solta', 'se adapta e muda de rumo'];

function stmTemaCompletam(s, nA, nB, rA, rB) {
  const dA = stmDominante(s.elementos[0], rA), dB = stmDominante(s.elementos[1], rB);
  const chave = Math.min(dA, dB) + '|' + Math.max(dA, dB);
  const par = STM_PAR_ELEMENTOS[chave];
  const detalhe = [nA + ' tem mais ' + STM_ELEMENTO_NOME[dA] + ' e ' + nB + ' tem mais ' + STM_ELEMENTO_NOME[dB] + ': ' + par[0] + '. ' + par[1]];
  const modo = (cont) => cont.mo.indexOf(Math.max.apply(null, cont.mo));
  const mA = modo(s.elementos[0]), mB = modo(s.elementos[1]);
  detalhe.push(mA === mB ? 'Os dois têm o mesmo jeito de agir: cada um ' + STM_MODO_TEXTO[mA] + '.' : nA + ' ' + STM_MODO_TEXTO[mA] + '; ' + nB + ' ' + STM_MODO_TEXTO[mB] + '. Um completa o outro.');
  // planetas pessoais em signos opostos (6 signos de distância)
  const opostos = [];
  const pessoais = ['sol', 'lua', 'venus', 'marte', 'mercurio'];
  pessoais.forEach((ia) => pessoais.forEach((ib) => {
    const pa = rA.planetas.find((p) => p.id === ia), pb = rB.planetas.find((p) => p.id === ib);
    if (Math.abs(pa.signo - pb.signo) === 6) opostos.push(STM_NOME[ia] + ' de ' + nA + ' em ' + pa.signoNome + ' e ' + STM_NOME[ib] + ' de ' + nB + ' em ' + pb.signoNome);
  }));
  if (opostos.length) detalhe.push('Signos opostos, que se atraem e se espelham: ' + opostos.slice(0, 3).join('; ') + '.');
  const rotulo = { 'falam a mesma língua': 'Mesma língua', 'se completam': 'Se completam', 'se contrastam': 'Contraste', 'se opõem': 'Opostos' }[par[0]];
  return { id: 'completam', titulo: 'Onde se opõem e se completam', nivel: par[0] === 'se opõem' ? 'misto' : 'bom', rotulo, resumo: nA + ' e ' + nB + ' ' + par[0] + '.', detalhe, ajuda: 'O que o outro tem de diferente é o que falta em você: troquem, em vez de disputar.' };
}

function stmCalcular(s, rA, rB, nA, nB) {
  const temas = [
    stmTemaContatos('comunicacao', STM_COMUNICACAO, s, nA, nB, rA, rB),
    stmTemaContatos('romance', STM_ROMANCE, s, nA, nB, rA, rB),
    stmTemaContatos('seguranca', STM_SEGURANCA, s, nA, nB, rA, rB),
    stmTemaCompromisso(s, nA, nB, rA, rB),
    stmTemaApoios(s, nA, nB, rA, rB),
    stmTemaDesafios(s, nA, nB, rA, rB),
    stmTemaCompletam(s, nA, nB, rA, rB)
  ];
  const r = s.resumo;
  const clima = r.fluxo > r.tensao * 1.5 ? 'Predomina o fluxo: há bastante apoio natural entre os dois.' : r.tensao > r.fluxo * 1.5 ? 'Predominam as tensões: há bastante atrito e movimento, que pedem conversa.' : 'Fluxo e tensão estão equilibrados.';
  const resumo = 'Entre os mapas de ' + nA + ' e ' + nB + ' há ' + r.total + ' contatos: ' + r.fluxo + ' de fluxo, ' + r.tensao + ' de tensão e ' + r.conjuncao + ' conjunções. ' + clima;
  return { resumo, temas };
}

/** Texto para falar e para a descrição da imagem: um tema por frase. */
function stmFalar(t) { return t.titulo + ': ' + t.rotulo + '. ' + t.resumo; }
