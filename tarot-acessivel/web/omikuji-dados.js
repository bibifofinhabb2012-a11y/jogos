// Omikuji (papel de sorte japonês): 12 graus de sorte, 6 temas. Textos próprios do Ânima (rascunho, a pessoa revisa).
// Grau: [escrita japonesa, leitura, nome em português, classe (0 boa, 1 média, 2 difícil), peso do sorteio, frase]
// Os pesos favorecem os graus bons, como nos papéis de sorte de templos.
'use strict';
const MAIS_OMI_GRAUS = [
  ['大吉', 'Dai-kichi', 'grande sorte', 0, 3, 'Um bom tempo se abre. Agradeça e use bem.'],
  ['中吉', 'Chū-kichi', 'sorte média', 0, 3, 'A sorte vem com o seu esforço. Siga firme.'],
  ['小吉', 'Shō-kichi', 'pequena sorte', 0, 3, 'Boas coisas chegam em doses pequenas. Repare nelas.'],
  ['吉', 'Kichi', 'sorte', 0, 3, 'Há apoio ao seu redor. Aceite com humildade.'],
  ['半吉', 'Han-kichi', 'meia sorte', 1, 2, 'Metade do caminho está bom. Cuide da outra metade.'],
  ['末吉', 'Sue-kichi', 'sorte que vem depois', 1, 2, 'A sorte é tardia, mas vem. Persista.'],
  ['末小吉', 'Sue-shō-kichi', 'pequena sorte que vem depois', 1, 2, 'Calma. O que você espera ainda está a caminho.'],
  ['凶', 'Kyō', 'sorte difícil', 2, 1, 'Um tempo exigente. Evite decisões grandes e cuide do básico.'],
  ['小凶', 'Shō-kyō', 'pequena dificuldade', 2, 1, 'Pequenos tropeços. Vá com mais cuidado.'],
  ['半凶', 'Han-kyō', 'meia dificuldade', 2, 1, 'Parte do caminho está pesado. Peça ajuda.'],
  ['末凶', 'Sue-kyō', 'dificuldade que passa', 2, 1, 'O pior fica para trás. Aguente mais um pouco.'],
  ['大凶', 'Dai-kyō', 'grande dificuldade', 2, 1, 'Um aviso forte para ter cuidado. O que é lido aqui serve para você se preparar, não para temer.']
];
// Temas: [nome, [texto para classe boa, média, difícil]]
const MAIS_OMI_TEMAS = [
  ['Desejo', ['O que você quer se realiza, se continuar a cuidar dele.', 'Realiza-se, mas com paciência e ajuste do que você espera.', 'Agora pesa mais do que ajuda. Reveja o que você realmente quer.']],
  ['Trabalho', ['Boa fase. Faça o que for combinado e peça o reconhecimento que merece.', 'Mantenha a rotina e evite promessas grandes.', 'Evite conflitos e decisões grandes. Registre o que combinar por escrito.']],
  ['Amor', ['Vínculos fluem. Dê atenção e mostre afeto.', 'Converse em vez de supor. Há espaço para acertar.', 'Cuide de você antes de cuidar da relação. Não force respostas.']],
  ['Viagem', ['Boa para sair, planejar ou voltar para casa.', 'Boa com planejamento. Leve uma reserva de tempo.', 'Adie, se puder. Se for preciso ir, vá com calma e um plano B.']],
  ['Estudos', ['Boa fase para aprender, e o que você estudar fica.', 'Rende com constância. Fique no básico antes de avançar.', 'A cabeça não está leve. Divida em partes menores e descanse.']],
  ['Dinheiro', ['Há folga, mas sem exageros.', 'Estável. Anote o que entra e sai.', 'Evite gastos grandes e dívidas novas. Reorganize o que já existe.']]
];
