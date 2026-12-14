// Oráculos rápidos (Ânima, Fase 2): Ogham, sim ou não, pêndulo e carta do dia. Textos próprios, a pessoa revisa.
// Para tirar o recurso: apague este arquivo, oraculos.js, o botão b-oraculos, a seção tela-oraculos do index.html
// e as duas linhas "oraculos" em app.js (ir e sacudida).
'use strict';

// letra, árvore, significado
const OG_LETRAS = [
  ['Beith', 'bétula', 'Recomeço. Limpar o terreno e dar o primeiro passo, mesmo pequeno.'],
  ['Luis', 'sorbeira', 'Proteção. Atenção ao que chega e discernimento sobre o que deixar entrar.'],
  ['Fearn', 'amieiro', 'Escolha firme. Defender uma decisão e confiar em quem guia.'],
  ['Sail', 'salgueiro', 'Fluir. Acompanhar o ritmo das emoções e da lua em vez de forçar.'],
  ['Nion', 'freixo', 'Conexão. Tudo está ligado, e um pequeno gesto mexe no conjunto.'],
  ['Uath', 'abrunheiro', 'Prova. Um obstáculo que ensina limites e pede paciência.'],
  ['Dair', 'carvalho', 'Firmeza. Força tranquila, porta que se abre e raiz profunda.'],
  ['Tinne', 'azevinho', 'Disputa. Coragem para enfrentar o que é preciso, sem raiva à toa.'],
  ['Coll', 'aveleira', 'Sabedoria. Conhecimento que vem do estudo e da escuta, aos poucos.'],
  ['Ceirt', 'macieira brava', 'Escolha. Pesar valores e ficar com o que é coerente com você.'],
  ['Muin', 'videira', 'Colheita e excesso. Prazer e franqueza, com cuidado para não passar do ponto.'],
  ['Gort', 'hera', 'Perseverança. Crescer devagar, agarrando-se ao que sustenta.'],
  ['Ngetal', 'junco', 'Cura. Reorganizar e reparar o que ficou quebrado, passo a passo.'],
  ['Straif', 'abrunheiro-bravo', 'Rompimento. O inevitável chega, e resistir só aumenta o desgaste.'],
  ['Ruis', 'sabugueiro', 'Ciclo que fecha. Fim digno que prepara o renascimento.'],
  ['Ailm', 'abeto', 'Visão ampla. Subir um degrau para ver o quadro todo e a longa data.'],
  ['Onn', 'tojo', 'Impulso. Dourado e espinhoso: ânimo para ir, com cuidado ao agarrar.'],
  ['Ur', 'urze', 'Cuidado e calor. Cura pelo toque, pela terra e pelo abrigo.'],
  ['Edad', 'álamo', 'Resistência. Ouvir o vento e continuar de pé diante da dúvida.'],
  ['Idad', 'teixo', 'Renovação. Algo muito antigo termina e volta transformado.']
];

// Carta do dia: sentido breve para cada carta, em palavras próprias.
const CD_MAIORES = [
  'recomeço, risco leve e confiança no primeiro passo', 'vontade, habilidade e usar bem as ferramentas que tem', 'escuta interior, silêncio e o que ainda não foi dito',
  'fartura, cuidado e criar com generosidade', 'estrutura, firmeza e responsabilidade', 'ensinamento, tradição e buscar um conselho',
  'escolha de coração, vínculo e coerência com os valores', 'direção, determinação e avançar com foco', 'coragem calma e domínio sem violência',
  'recolhimento, busca interior e a luz de quem já andou', 'ciclo que muda, sorte e aceitar o movimento', 'equilíbrio, verdade e consequência dos atos',
  'pausa, mudar de ponto de vista e entregar', 'fim de um ciclo, transformação e deixar ir', 'moderação, mistura certa e paciência',
  'apego, tentação e reconhecer o que prende', 'ruptura súbita e queda do que era falso', 'esperança, cura e confiança no recomeço',
  'intuição, sonho e o que ainda está na sombra', 'clareza, vitalidade e alegria simples', 'chamado, renovação e atender ao que desperta',
  'realização, ciclo completo e integração'
];
const CD_NAIPES = [
  ['Paus', 'ação, vontade e criatividade'], ['Copas', 'emoção, vínculo e intuição'], ['Espadas', 'pensamento, verdade e decisão'], ['Ouros', 'corpo, trabalho e bens']
];
const CD_NUMEROS = [
  'o começo, a semente', 'o par, a escolha ou o equilíbrio', 'o primeiro crescimento, a cooperação', 'a base firme, a pausa',
  'o conflito ou a mudança', 'a harmonia e a ajuda', 'o teste, a avaliação', 'o movimento, o domínio do ofício', 'quase lá, a reserva', 'o ciclo completo, o peso'
];
const CD_CORTE = [
  'um jovem, uma mensagem ou um aprendizado novo', 'a ação e a busca, com pressa ou entusiasmo', 'o domínio interior e o cuidado', 'o domínio exterior e a liderança'
];

const OR_PENDULO = [
  ['Sim', 'O pêndulo balança para a frente e para trás: sim.'], ['Não', 'O pêndulo gira de um lado ao outro: não.'],
  ['Talvez', 'O pêndulo gira em círculo: talvez, ainda não está claro.'], ['Pergunte de outro jeito', 'O pêndulo para: reformule a pergunta ou espere.']
];
