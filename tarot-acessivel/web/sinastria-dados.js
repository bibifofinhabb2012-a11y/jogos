// Sinastria (Ânima): textos. Rascunho próprio em pt-BR, para revisão da pessoa. Reflexão, não previsão: nada de
// porcentagem de compatibilidade. Sem gênero: usa os nomes (ou "a pessoa 1") e substantivos. Textos escritos para ouvir.
'use strict';

/** O que cada ponto representa numa relação. */
const SND_PAPEL = {
  sol: 'a identidade e o brilho', lua: 'as necessidades emocionais e o acolhimento', mercurio: 'a conversa e o entendimento',
  venus: 'o afeto e o que agrada', marte: 'o desejo e a iniciativa', jupiter: 'a confiança e o crescimento',
  saturno: 'o compromisso e os limites', urano: 'a novidade e a liberdade', netuno: 'o encantamento e a idealização',
  plutao: 'a intensidade e a transformação', no: 'o rumo em comum', asc: 'a primeira impressão e o jeito de chegar',
  mc: 'a imagem pública e os objetivos'
};

/** Contatos principais, escritos à mão: chave com os dois ids em ordem alfabética. */
const SND_PAR = {
  'lua|sol': {
    conjuncao: 'Sol e Lua juntos é um dos contatos mais citados nas relações: a identidade de um se encaixa nas necessidades emocionais do outro. Costuma dar sensação de se reconhecer e de acolhimento.',
    fluxo: 'Sol e Lua em harmonia: o jeito de ser de um acalma e sustenta o mundo emocional do outro. A convivência costuma ser fácil.',
    tensao: 'Sol e Lua em tensão: o que um precisa emocionalmente nem sempre combina com o que o outro é ou quer. Pede paciência, para ninguém sentir que é cobrado ou que não é percebido.'
  },
  'marte|venus': {
    conjuncao: 'Vênus e Marte juntos: afeto e desejo no mesmo lugar. A atração é forte e direta. Vale cuidar para a relação não ficar só nisso.',
    fluxo: 'Vênus e Marte em harmonia: afeto e desejo se completam com naturalidade. Há atração sem muito esforço.',
    tensao: 'Vênus e Marte em tensão: há faísca e também ruído entre querer e demonstrar afeto. A química pode ser grande e a convivência, intensa.'
  },
  'lua|lua': {
    conjuncao: 'Lua com Lua juntas: reações emocionais parecidas. Um entende o que o outro sente sem precisar explicar. Pode faltar quem equilibre quando os dois estão mal ao mesmo tempo.',
    fluxo: 'Lua com Lua em harmonia: os dois lidam com as emoções de jeitos compatíveis, e o dia a dia em casa tende a ser tranquilo.',
    tensao: 'Lua com Lua em tensão: cada um tem seu jeito de se acalmar e de pedir cuidado, e eles não combinam de primeira. Pede conversa sobre o que cada um precisa.'
  },
  'sol|sol': {
    conjuncao: 'Sol com Sol juntos: querem coisas parecidas da vida e se reconhecem um no outro. Dá afinidade e também disputa pelo mesmo lugar.',
    fluxo: 'Sol com Sol em harmonia: as direções de vida combinam e um apoia o brilho do outro.',
    tensao: 'Sol com Sol em tensão: vontades diferentes. Pode virar disputa ou admiração, conforme cada um cuida do próprio espaço.'
  },
  'mercurio|mercurio': {
    conjuncao: 'Mercúrio com Mercúrio juntos: pensam e falam de modo parecido. A conversa rende e o entendimento é rápido.',
    fluxo: 'Mercúrio com Mercúrio em harmonia: a conversa flui e as ideias se complementam.',
    tensao: 'Mercúrio com Mercúrio em tensão: jeitos diferentes de pensar e de falar. Há mal-entendido fácil, mas também troca que desafia.'
  },
  'venus|venus': {
    conjuncao: 'Vênus com Vênus juntas: gostos e valores afetivos muito próximos. Agradar um ao outro costuma ser simples.',
    fluxo: 'Vênus com Vênus em harmonia: o jeito de dar e receber carinho combina.',
    tensao: 'Vênus com Vênus em tensão: gostos e modos de demonstrar afeto diferentes. Pede atenção para não achar que o outro "não gosta".'
  },
  'lua|venus': {
    conjuncao: 'Lua com Vênus juntas: carinho e acolhimento andam juntos. Um faz o outro se sentir querido.',
    fluxo: 'Lua com Vênus em harmonia: o cuidado emocional de um combina com o jeito de amar do outro.',
    tensao: 'Lua com Vênus em tensão: o carinho que um dá nem sempre é o que o outro precisa. Pede perguntar, em vez de supor.'
  }
};

/** Saturno com um ponto pessoal: um texto para fluxo e outro para conjunção e tensão. */
const SND_SATURNO = {
  fluxo: 'Saturno em contato harmonioso: traz estabilidade, compromisso e firmeza, sem sufocar.',
  resto: 'Saturno em contato forte: traz seriedade e compromisso, e também pode pesar, como cobrança ou frieza. Com o tempo, costuma ensinar a construir.'
};
const SND_SATURNO_COM = ['sol', 'lua', 'venus', 'marte', 'asc'];

const SND_GENERICO = {
  conjuncao: (pa, pb, x, y) => `Contato direto: ${pa} de ${x} e ${pb} de ${y} se misturam. É um ponto de ligação forte, que pode ajudar muito ou pesar, conforme o resto dos mapas.`,
  fluxo: (pa, pb, x, y) => `Contato de fluxo: ${pa} de ${x} e ${pb} de ${y} se entendem com facilidade. Costuma ser um apoio natural, que não exige esforço.`,
  tensao: (pa, pb, x, y) => `Contato de tensão: ${pa} de ${x} e ${pb} de ${y} puxam para lados diferentes. Costuma gerar atrito e também movimento. Pede conversa e jogo de cintura.`,
  oposicao: (pa, pb, x, y) => `Contato de oposição: ${pa} de ${x} e ${pb} de ${y} se olham de frente, como espelho. Atrai e incomoda. Pede equilíbrio entre os dois lados.`
};

const SND_ELEMENTO = ['fogo', 'terra', 'ar', 'água'];
const SND_ELEMENTO_TEXTO = [
  'Fogo em destaque: a relação tem entusiasmo, iniciativa e pressa.',
  'Terra em destaque: a relação tem foco no concreto, na rotina e na segurança.',
  'Ar em destaque: a relação vive de conversa, ideias e troca.',
  'Água em destaque: a relação tem peso emocional, sensibilidade e intuição.'
];
const SND_MODO = ['cardinal', 'fixo', 'mutável'];
const SND_AVISO = 'Leitura para reflexão, não previsão. Nenhum mapa diz sozinho se uma relação dá certo: o que decide é o que as pessoas fazem com o que sentem.';
