// Litomancia: 12 pedras e 12 casas. Textos próprios do Ânima (rascunho, a pessoa revisa).
// As pedras são símbolos para a conversa; não têm poder de cura nem de previsão.
// Pedra: [nome, cor, ideia, mensagem]. Casa: [nome, pergunta].
'use strict';
const MAIS_PEDRAS = [
  ['Quartzo transparente', '#e8f1f5', 'clareza', 'Pare e veja o que é simples. A resposta é mais clara do que parece.'],
  ['Ametista', '#9b59b6', 'calma', 'Aquiete a mente antes de decidir. O descanso faz parte do caminho.'],
  ['Quartzo rosa', '#f5a9c0', 'afeto', 'Cuide e deixe-se cuidar. Comece por uma gentileza.'],
  ['Citrino', '#f4c542', 'ânimo', 'Mexa-se: há energia disponível para o que você adiou.'],
  ['Obsidiana', '#2b2b33', 'o que está escondido', 'Olhe para o que você evita. É ali que está a informação.'],
  ['Turmalina negra', '#1a1a1a', 'limite', 'Defina onde termina o que é seu e proteja o seu espaço.'],
  ['Lápis-lazúli', '#26418f', 'palavra', 'Diga a verdade com cuidado. Uma conversa pendente pede voz.'],
  ['Olho de tigre', '#b8860b', 'coragem e foco', 'Escolha uma coisa e vá até o fim dela.'],
  ['Pedra da lua', '#cfd8e8', 'ciclos', 'Há um tempo certo para tudo. Observe a fase em que você está.'],
  ['Malaquita', '#0e7c4a', 'transformação', 'Algo precisa mudar de forma. Deixe mudar.'],
  ['Água-marinha', '#7fd1d8', 'fluidez', 'Pare de resistir à correnteza e ajuste o rumo com suavidade.'],
  ['Jaspe vermelho', '#a93226', 'corpo e resistência', 'Volte ao corpo e ao concreto. Há força no que é simples e feito.']
];
const MAIS_CASAS = [
  ['Eu', 'Como você está se apresentando e se tratando?'],
  ['Dinheiro e valor', 'O que você valoriza, e como cuida do que tem?'],
  ['Comunicação', 'O que precisa ser dito, escrito ou escutado?'],
  ['Lar e raízes', 'O que sustenta você por baixo?'],
  ['Criação e prazer', 'Onde está a alegria que você vem negligenciando?'],
  ['Rotina', 'O que no seu dia a dia pede ajuste?'],
  ['Parceria', 'O que a relação com o outro está mostrando?'],
  ['Crise e transformação', 'O que está acabando para outra coisa começar?'],
  ['Caminho e sentido', 'Para onde você quer ir, e por quê?'],
  ['Trabalho e imagem pública', 'O que você quer construir de visível?'],
  ['Amigos e projetos', 'Quem está com você, e o que vocês constroem?'],
  ['O oculto', 'O que você não vê ou não quer ver?']
];
