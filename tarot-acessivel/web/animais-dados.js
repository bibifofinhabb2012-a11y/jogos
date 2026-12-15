// Animais de poder: textos próprios do Ânima (rascunho, a pessoa revisa). Lista de 12 do Brasil e 12 do mundo.
// Cada item: [nome, origem, grupo do desenho, cor, dom, desafio, conselho]
// Grupos do desenho: pata, asa, agua, escama, inseto.
'use strict';
const MAIS_ANIMAIS = [
  ['Onça-pintada', 'Brasil', 'pata', '#c9a227', 'Força tranquila e silêncio que decide.', 'Querer resolver tudo sem ajuda.', 'Observe de longe, escolha o momento e então avance sem hesitar.'],
  ['Arara-azul', 'Brasil', 'asa', '#1f5fbf', 'Fidelidade e alegria que se ouvem de longe.', 'Falar tão alto que acaba se cansando.', 'Fique perto de quem caminha com você e deixe a cor aparecer.'],
  ['Boto-cor-de-rosa', 'Brasil', 'agua', '#e88aa8', 'Encanto e mistério; uma presença que atrai.', 'Confundir sedução com vínculo verdadeiro.', 'Mostre-se por inteiro, sem máscara, mesmo que a correnteza puxe.'],
  ['Tatu', 'Brasil', 'pata', '#8d6e63', 'Proteção e limites claros.', 'Fechar-se na casca ao primeiro sinal de perigo.', 'Escolha o que deixa entrar. Depois, abra de novo.'],
  ['Capivara', 'Brasil', 'agua', '#a1887f', 'Convivência: faz paz com todos os bichos.', 'Aceitar demais e se calar.', 'Fique perto de quem acalma e diga o que incomoda com a mesma calma.'],
  ['Tamanduá-bandeira', 'Brasil', 'pata', '#6d6d6d', 'Foco paciente: um formigueiro de cada vez.', 'Achar que tudo precisa ser resolvido de uma vez.', 'Faça a tarefa pequena e constante; o resto vem.'],
  ['Jacaré', 'Brasil', 'escama', '#4a7c59', 'Paciência que espera e então age.', 'Ficar parado tempo demais.', 'Descanse na água, mas saiba a hora de sair dela.'],
  ['Beija-flor', 'Brasil', 'asa', '#16a085', 'Leveza, cuidado e muita energia com pouco.', 'Não parar nunca; viver de pressa.', 'Pouse um instante e beba o que é doce antes de partir.'],
  ['Lobo-guará', 'Brasil', 'pata', '#c0622d', 'Independência com elegância.', 'Isolamento que vira solidão.', 'Caminhe no seu passo, mas deixe um sinal de onde você está.'],
  ['Tucano', 'Brasil', 'asa', '#f39c12', 'Ousadia de ser visto e de ser diferente.', 'Dar importância demais à aparência e esquecer o essencial.', 'Use o que é seu, sem vergonha do tamanho que tem.'],
  ['Preguiça', 'Brasil', 'pata', '#8b7d5b', 'Ritmo próprio: nada vale a correria.', 'Usar a lentidão para fugir de decidir.', 'Vá devagar, mas vá: um galho de cada vez.'],
  ['Tartaruga-da-amazônia', 'Brasil', 'escama', '#2e7d6b', 'Resistência e longa jornada: sempre volta ao lugar de origem.', 'Carregar o peso de tudo nas costas.', 'Volte à sua origem para recomeçar e largue o que pesa.'],
  ['Lobo', 'Mundo', 'pata', '#6b7a8f', 'Lealdade ao grupo e instinto afiado.', 'Seguir a matilha mesmo quando você conhece outro caminho.', 'Confie no instinto e na companhia ao mesmo tempo: uivar também é pedir companhia.'],
  ['Águia', 'Mundo', 'asa', '#8d6e3f', 'Visão ampla e coragem de subir.', 'Olhar de tão alto que se perde o detalhe.', 'Suba para ver o todo e desça para agir.'],
  ['Urso', 'Mundo', 'pata', '#5d4037', 'Força de se recolher e renovar.', 'Adormecer diante do que pede ação.', 'Descanse de verdade, mas acorde na primavera.'],
  ['Coruja', 'Mundo', 'asa', '#7f8c8d', 'Sabedoria que enxerga no escuro.', 'Pensar demais à noite.', 'Observe o que está oculto antes de falar.'],
  ['Raposa', 'Mundo', 'pata', '#d35400', 'Astúcia gentil e adaptação.', 'Esperteza que vira desconfiança.', 'Use a inteligência para achar saída, não para enganar.'],
  ['Cervo', 'Mundo', 'pata', '#a1887f', 'Delicadeza e atenção ao que está em volta.', 'Paralisar de susto.', 'Mova-se com suavidade, mas mova-se.'],
  ['Corvo', 'Mundo', 'asa', '#2c3e50', 'Mensageiro de mudanças, atento aos sinais.', 'Prender-se a maus presságios.', 'Preste atenção ao que o dia traz: sinal não é sentença.'],
  ['Serpente', 'Mundo', 'escama', '#27ae60', 'Renovação: a troca de pele.', 'Resistir a largar a pele velha.', 'Largue o que já ficou pequeno.'],
  ['Borboleta', 'Mundo', 'inseto', '#9b59b6', 'Transformação e leveza.', 'Não suportar a fase do casulo.', 'Honre o tempo do casulo: ele não é atraso.'],
  ['Golfinho', 'Mundo', 'agua', '#3498db', 'Brincadeira inteligente e boa comunicação.', 'Dispersar-se em distrações.', 'Brinque, mas volte à superfície para respirar.'],
  ['Aranha', 'Mundo', 'inseto', '#5b2c6f', 'Paciência para tecer: cada fio conta.', 'Ficar preso à própria teia.', 'Teça devagar o que você quer construir.'],
  ['Cavalo', 'Mundo', 'pata', '#a0522d', 'Liberdade e força a serviço do caminho.', 'Correr sem rumo.', 'Escolha o destino antes de soltar as rédeas.']
];
