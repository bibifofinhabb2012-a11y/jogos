// Dados fixos: nomes das cartas e desenhos das tiragens.
'use strict';

const ARCANOS_MAIORES = ['O Louco', 'O Mago', 'A Sacerdotisa', 'A Imperatriz', 'O Imperador', 'O Hierofante',
  'Os Enamorados', 'O Carro', 'A Força', 'O Eremita', 'A Roda da Fortuna', 'A Justiça', 'O Enforcado', 'A Morte',
  'A Temperança', 'O Diabo', 'A Torre', 'A Estrela', 'A Lua', 'O Sol', 'O Julgamento', 'O Mundo'];
const VALORES = ['Ás', 'Dois', 'Três', 'Quatro', 'Cinco', 'Seis', 'Sete', 'Oito', 'Nove', 'Dez', 'Valete', 'Cavaleiro', 'Rainha', 'Rei'];
// letra do arquivo de imagem do Rider-Waite-Smith e nome do naipe
const NAIPES = [['w', 'Paus'], ['c', 'Copas'], ['s', 'Espadas'], ['p', 'Ouros']];

function nomesTarot78() {
  const n = ARCANOS_MAIORES.slice();
  for (const [, naipe] of NAIPES) for (const v of VALORES) n.push(v + ' de ' + naipe);
  return n;
}

/** O baralho que vem no app: Rider-Waite-Smith (1909), domínio público. */
function cartasRWS() {
  const c = ARCANOS_MAIORES.map((nome, i) => ({ id: 'm' + String(i).padStart(2, '0'), nome }));
  for (const [letra, naipe] of NAIPES) VALORES.forEach((v, i) => c.push({ id: letra + String(i + 1).padStart(2, '0'), nome: v + ' de ' + naipe }));
  return c;
}

const CIGANO_36 = ['O Cavaleiro', 'O Trevo', 'O Navio', 'A Casa', 'A Árvore', 'As Nuvens', 'A Serpente', 'O Caixão',
  'O Buquê', 'A Foice', 'O Chicote', 'Os Pássaros', 'A Criança', 'A Raposa', 'O Urso', 'As Estrelas', 'A Cegonha',
  'O Cachorro', 'A Torre', 'O Jardim', 'A Montanha', 'Os Caminhos', 'Os Ratos', 'O Coração', 'O Anel', 'Os Livros',
  'A Carta', 'O Cigano', 'A Cigana', 'Os Lírios', 'O Sol', 'A Lua', 'A Chave', 'Os Peixes', 'A Âncora', 'A Cruz'];

// Sibilla Italiana (52 cartas, arte própria). Ordem das imagens s01–s52: Copas, Paus, Espadas e Ouros, de Ás a Rei.
// O nome impresso na carta (em italiano) vem primeiro; o valor e o naipe vêm depois, para o leitor de tela e para as duas
// cartas "L'Amante" (Valete e Dama de Copas) não ficarem iguais.
const SIBILLA_52 = [
  // Copas
  'Conversazione (Ás de Copas)', 'Casa (2 de Copas)', 'Belvedere (3 de Copas)', 'Amore (4 de Copas)',
  'Allegrezza al cuore (5 de Copas)', 'Denari (6 de Copas)', 'Letterato (7 de Copas)', 'Speranza (8 de Copas)',
  'Fedeltà (9 de Copas)', 'Costanza (10 de Copas)', "L'Amante (Valete de Copas)", "L'Amante (Dama de Copas)", 'Gran Signore (Rei de Copas)',
  // Paus
  'Imeneo (Ás de Paus)', 'Superbia (2 de Paus)', 'Viaggio (3 de Paus)', "L'Amica (4 de Paus)", 'Fortuna (5 de Paus)',
  'Consolante Sorpresa (6 de Paus)', 'Gran Consolazione (7 de Paus)', 'Riunione (8 de Paus)', 'Allegria (9 de Paus)',
  'Leggerezza (10 de Paus)', 'Domestico (Valete de Paus)', 'Giovine Fanciulla (Dama de Paus)', 'Dottore (Rei de Paus)',
  // Espadas
  'Dispiacere (Ás de Espadas)', 'Vecchia Signora (2 de Espadas)', 'Vedovo (3 de Espadas)', 'Ammalato (4 de Espadas)',
  'Morte (5 de Espadas)', 'Sospiri (6 de Espadas)', 'Disgrazia (7 de Espadas)', 'Disperato per Gelosia (8 de Espadas)',
  'Prigione (9 de Espadas)', 'Militare (10 de Espadas)', 'Il Nemico (Valete de Espadas)', 'La Nemica (Dama de Espadas)', 'Sacerdote (Rei de Espadas)',
  // Ouros
  'Stanza (Ás de Ouros)', 'Lettera (2 de Ouros)', 'Presente (3 de Ouros)', 'Falsità (4 de Ouros)', 'Malinconia (5 de Ouros)',
  'Pensiero (6 de Ouros)', 'Bambino (7 de Ouros)', 'Donna di Servizio (8 de Ouros)', 'I Deliranti (9 de Ouros)', 'Ladro (10 de Ouros)',
  'Messaggiere (Valete de Ouros)', 'Donna Maritata (Dama de Ouros)', 'Mercante (Rei de Ouros)'];

/** Modelos de nomes para um baralho novo. */
const MODELOS = {
  tarot78: { nome: 'Tarot completo, 78 cartas (nomes já escritos)', nomes: nomesTarot78 },
  maiores22: { nome: 'Só os arcanos maiores, 22 cartas', nomes: () => ARCANOS_MAIORES.slice() },
  cigano36: { nome: 'Baralho cigano, 36 cartas', nomes: () => CIGANO_36.slice() },
  semnomes: { nome: 'Começar vazio: vou fotografando sem ajuda e o app lê o nome de cada carta', nomes: () => [] },
  vazio: { nome: 'Outro: eu digo quantas cartas e escrevo os nomes', nomes: null }
};

/*
 * Tiragens. Cada posição tem x e y em "casas" (uma casa = uma carta com o nome embaixo).
 * r: 90 = carta deitada; sobre: índice da carta que ela cruza (o nome vai junto com o dela).
 */
function emLinha(n) { return Array.from({ length: n }, (_, i) => ({ x: i, y: 0 })); }

function emGrade(n, porLinha) {
  porLinha = Math.max(1, Math.min(n, porLinha || n));
  return Array.from({ length: n }, (_, i) => ({ x: i % porLinha, y: Math.floor(i / porLinha) }));
}

function mandala(n) {
  // casa 1 à esquerda, seguindo para baixo, direita e cima (como o mapa astral)
  return Array.from({ length: n }, (_, i) => {
    const a = Math.PI + i * 2 * Math.PI / n;
    return { x: 3.2 + 3.2 * Math.cos(a), y: 2.1 - 2.1 * Math.sin(a) };
  });
}

const TIRAGENS = [
  { id: 'uma', nome: 'Uma carta', pos: emLinha(1) },
  { id: 'tres', nome: 'Três cartas em linha', titulo: 'Três cartas', pos: emLinha(3) },
  { id: 'nornes', nome: 'Três Nornes: passado, presente e futuro (runas)', titulo: 'Três Nornes',
    pos: emLinha(3).map((p, i) => Object.assign(p, { papel: ['Urd, o passado', 'Verdandi, o presente', 'Skuld, o futuro'][i] })),
    explica: 'Três cartas em linha: a 1 é Urd, o passado; a 2 é Verdandi, o presente; a 3 é Skuld, o futuro.' },
  { id: 'cinco', nome: 'Cinco cartas em linha', titulo: 'Cinco cartas', pos: emLinha(5) },
  { id: 'cruz', nome: 'Cruz, 5 cartas', titulo: 'Cruz', pos: [{ x: 1, y: 1 }, { x: 0, y: 1 }, { x: 2, y: 1 }, { x: 1, y: 0 }, { x: 1, y: 2 }],
    explica: '1 no meio, 2 à esquerda, 3 à direita, 4 em cima, 5 embaixo.' },
  { id: 'ferradura', nome: 'Ferradura, 7 cartas', titulo: 'Ferradura',
    pos: [0, 0.45, 0.85, 1.05, 0.85, 0.45, 0].map((y, x) => ({ x, y })),
    explica: 'Sete cartas em arco, da esquerda para a direita, a do meio mais baixa.' },
  { id: 'celta', nome: 'Cruz Celta, 10 cartas', titulo: 'Cruz Celta',
    pos: [{ x: 1, y: 1.5 }, { x: 1, y: 1.5, r: 90, sobre: 0 }, { x: 1, y: 2.5 }, { x: 0, y: 1.5 }, { x: 1, y: 0.5 }, { x: 2, y: 1.5 },
      { x: 3.35, y: 3 }, { x: 3.35, y: 2 }, { x: 3.35, y: 1 }, { x: 3.35, y: 0 }],
    explica: '1 no meio, 2 deitada sobre a 1, 3 embaixo, 4 à esquerda, 5 em cima, 6 à direita; 7 a 10 numa coluna à direita, de baixo para cima.' },
  { id: 'mandala', nome: 'Mandala astrológica, 12 cartas', titulo: 'Mandala astrológica', pos: mandala(12),
    explica: 'Doze cartas em círculo: a 1 à esquerda e seguindo para baixo, como as casas do mapa astral.' },
  { id: 'mandala13', nome: 'Mandala, 12 cartas e uma no centro', titulo: 'Mandala', pos: mandala(12).concat([{ x: 3.2, y: 2.1 }]),
    explica: 'Doze em círculo e a 13 no meio.' },
  { id: 'mesa-real', nome: 'Mesa Real, 36 cartas (9 por linha)', titulo: 'Mesa Real', pos: emGrade(36, 9) },
  { id: 'afrodite', nome: 'Templo de Afrodite, 7 ou 14 cartas (relacionamento, em forma de H)', titulo: 'Templo de Afrodite', afrodite: true },
  { id: 'europeu', nome: 'Método europeu: 1 arcano maior e 1 ou 2 menores (só tarot)', titulo: 'Método europeu', europeu: true },
  { id: 'montes', nome: 'Escolha um monte (carrossel do Instagram, com cristais ou números)', titulo: 'Escolha um monte', montes: true },
  { id: 'livre', nome: 'Livre: eu escolho quantas cartas e quantas por linha', livre: true }
];

/** Baralhos que vêm no app. pasta: onde estão as imagens (ID.jpg); prop: largura / altura da carta. */
const EMBUTIDOS = [
  { id: 'rws', nome: 'Rider-Waite-Smith', pasta: 'rws', prop: 350 / 600, cartas: cartasRWS },
  { id: 'lenormand', nome: 'Petit Lenormand francês (século XIX)', pasta: 'lenormand', prop: 516 / 760,
    // a mesma carta com o texto em francês apagado e o número reescrito (ferramentas/limpar_lenormand.py)
    pastaSemTexto: 'lenormand-limpo',
    cartas: () => CIGANO_36.map((nome, i) => ({ id: 'l' + String(i + 1).padStart(2, '0'), nome })) },
  { id: 'sibilla', nome: 'Sibilla Italiana', pasta: 'sibilla', prop: 2 / 3,
    cartas: () => SIBILLA_52.map((nome, i) => ({ id: 's' + String(i + 1).padStart(2, '0'), nome })) }
];

/** Cristais que marcam os montes do carrossel: nome e cor (desenhados na hora, sem imagem). */
const CRISTAIS = [
  { id: 'ametista', nome: 'Ametista', cor: '#9b5fd6' },
  { id: 'quartzo-rosa', nome: 'Quartzo rosa', cor: '#f4a6c6' },
  { id: 'citrino', nome: 'Citrino', cor: '#f2b632' },
  { id: 'agua-marinha', nome: 'Água-marinha', cor: '#6fd6e3' },
  { id: 'esmeralda', nome: 'Esmeralda', cor: '#2fb36d' },
  { id: 'rubi', nome: 'Rubi', cor: '#e0304e' },
  { id: 'lapis-lazuli', nome: 'Lápis-lazúli', cor: '#3557d4' },
  { id: 'quartzo-branco', nome: 'Quartzo branco', cor: '#e9f1f8' },
  { id: 'olho-de-tigre', nome: 'Olho de tigre', cor: '#c07a2c' }
];

/** Outros nomes que os arcanos maiores costumam ter nos baralhos (para reconhecer as cartas dos baralhos próprios). */
const MAIORES_OUTROS_NOMES = ['os amantes', 'o enamorado', 'o papa', 'a papisa', 'a alta sacerdotisa', 'o pendurado', 'o juizo', 'o julgamento final',
  'o arcano sem nome', 'a roda', 'a forca', 'a temperanca', 'o mundo', 'o bobo', 'o tolo', 'o mago', 'o mágico', 'o louco'];

/**
 * Artes encomendadas que vêm no app (logo, fundo, verso-rws, verso-lenormand).
 * Para pôr uma: o arquivo em web/artes/ e uma linha aqui, por exemplo
 * logo: { arquivo: 'artes/logo.png', autor: 'Nome de quem fez', licenca: 'cedida para o Ânima' }
 */
const ARTES_ENCOMENDADAS = {};
