// Cabala, árvore da vida (Ânima). Dados e textos próprios, em palavras minhas; a pessoa revisa.
// Correspondências da Golden Dawn (a escola ligada ao Tarot). Outras escolas trocam algumas cartas.
// Para tirar o recurso: apague este arquivo, cabala.js, o botão b-cabala e a seção tela-cabala do index.html.
'use strict';

// id, nome, significado do nome, pilar, planeta ou esfera, tema
const CB_SEPHIROT = [
  ['Kether', 'a Coroa', 'do equilíbrio', 'o ponto antes de tudo', 'A origem e a unidade: o desejo de existir antes de qualquer forma. Pede silêncio e entrega.'],
  ['Chokmah', 'a Sabedoria', 'da misericórdia', 'o zodíaco, as estrelas fixas', 'O impulso criador: a ideia como faísca, a energia que se lança para fora e abre caminho.'],
  ['Binah', 'o Entendimento', 'da severidade', 'Saturno', 'A forma que recebe o impulso: limite, tempo, silêncio e a mãe que dá contorno ao que nasce.'],
  ['Chesed', 'a Misericórdia', 'da misericórdia', 'Júpiter', 'A generosidade que sustenta: abundância, ordem benevolente, a autoridade que cuida.'],
  ['Geburah', 'a Força, ou o Rigor', 'da severidade', 'Marte', 'A poda necessária: coragem, julgamento, corte do que não serve, disciplina.'],
  ['Tiphareth', 'a Beleza', 'do equilíbrio', 'o Sol', 'O centro da árvore: harmonia entre dar e limitar, o coração, o eu verdadeiro.'],
  ['Netzach', 'a Vitória', 'da misericórdia', 'Vênus', 'O desejo e a arte: emoção que persiste, atração, o que move e encanta.'],
  ['Hod', 'a Glória', 'da severidade', 'Mercúrio', 'A mente que nomeia e organiza: palavra, estudo, técnica, ritual e lógica.'],
  ['Yesod', 'o Fundamento', 'do equilíbrio', 'a Lua', 'O mundo das imagens e do inconsciente: sonhos, ritmos e o que filtra tudo antes de se tornar real.'],
  ['Malkuth', 'o Reino', 'do equilíbrio', 'a Terra', 'A matéria e o cotidiano: o corpo, o lugar, o resultado concreto de tudo o que veio acima.']
];

// número do caminho, letra, valor, arcano (índice em ARCANOS_MAIORES), correspondência, de, para (índices de CB_SEPHIROT), tema
const CB_CAMINHOS = [
  [11, 'Aleph', 1, 0, 'o ar', 0, 1, 'O sopro do começo, a liberdade de dar o primeiro passo sem garantia.'],
  [12, 'Beth', 2, 1, 'Mercúrio', 0, 2, 'A vontade que vira palavra e ferramenta: a casa onde a ideia ganha forma.'],
  [13, 'Gimel', 3, 2, 'a Lua', 0, 5, 'A ponte longa e silenciosa entre a origem e o coração: intuição e mistério.'],
  [14, 'Daleth', 4, 3, 'Vênus', 1, 2, 'A porta fértil: o que foi pensado passa a poder ser gerado e cultivado.'],
  [15, 'Heh', 5, 4, 'Áries', 1, 5, 'A estrutura que dá direção à ideia: decisão, comando, a janela para o que vem.'],
  [16, 'Vav', 6, 5, 'Touro', 1, 3, 'O elo que ensina: a tradição, o ensino que liga a sabedoria à generosidade.'],
  [17, 'Zayin', 7, 6, 'Gêmeos', 2, 5, 'A escolha entre dois caminhos: o discernimento que o amor pede.'],
  [18, 'Cheth', 8, 7, 'Câncer', 2, 4, 'O cercado que protege e conduz: o esforço de levar adiante, com um escudo.'],
  [19, 'Teth', 9, 8, 'Leão', 3, 4, 'A coragem calma: a força que doma o impulso sem destruí-lo.'],
  [20, 'Yod', 10, 9, 'Virgem', 3, 5, 'A mão que acende a lanterna: a busca solitária que traz luz ao centro.'],
  [21, 'Kaph', 20, 10, 'Júpiter', 3, 6, 'A roda que gira: ciclos, sorte, o convite para aceitar a mudança.'],
  [22, 'Lamed', 30, 11, 'Libra', 4, 5, 'O fiel da balança: o equilíbrio entre a causa e o efeito, a conta que se acerta.'],
  [23, 'Mem', 40, 12, 'a água', 4, 7, 'A pausa suspensa: ver de cabeça para baixo, entregar-se, mudar de ponto de vista.'],
  [24, 'Nun', 50, 13, 'Escorpião', 5, 6, 'O fim que abre espaço: transformação, deixar morrer o que já cumpriu o seu papel.'],
  [25, 'Samekh', 60, 14, 'Sagitário', 5, 8, 'A flecha temperada: a mistura de opostos que aponta para longe.'],
  [26, 'Ayin', 70, 15, 'Capricórnio', 5, 7, 'O olho que vê as amarras: o apego e a ilusão que se podem reconhecer e soltar.'],
  [27, 'Peh', 80, 16, 'Marte', 6, 7, 'A boca que rompe a torre: a ruptura súbita que derruba o que era falso.'],
  [28, 'Tzaddi', 90, 17, 'Aquário', 6, 8, 'A esperança serena: a água derramada, a fé de que há recomeço depois da queda.'],
  [29, 'Qoph', 100, 18, 'Peixes', 6, 9, 'A noite que revela: o inconsciente, a imaginação e o que ainda não tem nome.'],
  [30, 'Resh', 200, 19, 'o Sol', 7, 8, 'A clareza que alegra: vitalidade, consciência, a luz que mostra tudo como é.'],
  [31, 'Shin', 300, 20, 'o fogo', 7, 9, 'O chamado que desperta: o juízo, a renovação, atender ao que nos convoca.'],
  [32, 'Tav', 400, 21, 'Saturno', 8, 9, 'O mundo completo: a realização, o ciclo que se fecha e a matéria que recebe tudo.']
];

// Letras do alfabeto latino para letras hebraicas (convenção desta tela; não há uma só).
const CB_TABELA = { A: 1, B: 2, C: 20, D: 4, E: 5, F: 80, G: 3, H: 8, I: 10, J: 10, K: 20, L: 30, M: 40, N: 50, O: 70, P: 80, Q: 100, R: 200, S: 60, T: 9, U: 6, V: 6, W: 6, X: 60, Y: 10, Z: 7 };

// Cartas da corte: o nome hebraico do Tetragrama decide a Sephirah.
const CB_CORTE = { 'Rei': [1, 'Yod, o pai, o fogo'], 'Rainha': [2, 'Heh, a mãe, a água'], 'Cavaleiro': [5, 'Vav, o filho, o ar'], 'Valete': [9, 'Heh final, a filha, a terra'] };

// Posição de cada Sephirah na tiragem da árvore: pergunta que a posição faz.
const CB_PERGUNTAS = [
  'o que é o propósito maior desta questão',
  'qual é o impulso criador por trás dela',
  'que forma ou limite ela pede',
  'o que ela pode receber com generosidade',
  'o que precisa ser cortado ou enfrentado',
  'onde está o equilíbrio e o centro verdadeiro',
  'o que o desejo e o afeto pedem',
  'o que a mente e a palavra precisam esclarecer',
  'o que o inconsciente guarda e mostra em sonho',
  'como isso se concretiza no cotidiano'
];
