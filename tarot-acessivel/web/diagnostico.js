// Diagnóstico: lista de conferência por versão, com botões que alternam, nota por item,
// relatório em texto, guardado no aparelho e que dá para mandar.
// Usa: $, A, falar, ir, perguntar (app.js). A lista de cada versão fica em DIAG_LISTAS.
// Para uma versão nova: acrescente a chave da versão; a tela usa a lista da versão instalada
// ou, se não houver, a mais nova que existir.
// Cada item: [texto, aviso]. O aviso diz o que já foi conferido e onde.
const DIAG_LISTAS = {
  '1.59': [
    ['Baralhos na tela inicial (novo)', [
      ['A tela inicial tem o botão Baralhos. Nele, os seus vêm primeiro e os que vêm com o app ficam no fim, cada grupo com o seu título.', 'testado no navegador']
    ]],
    ['Baralho próprio no Claude', [
      ['Na tela inicial, Baralhos, abrir um baralho seu e tocar em Deixar disponível no Claude, logo depois de Adicionar fotos: o app fala o andamento e avisa quando termina. Anote na nota quanto tempo levou.', 'testado no navegador com servidor local'],
      ['No Claude, pedir a lista de baralhos: o seu aparece com o nome e o número de cartas.', 'testado com servidor local'],
      ['Pedir uma tiragem com ele: vêm cartas do seu baralho, com a descrição que você escreveu.', 'testado com servidor local'],
      ['Pedir o link da mesa e abrir: aparecem as fotos do seu baralho.', 'testado com mesa simulada'],
      ['Mudar o nome ou a foto de uma carta e tocar em Atualizar no Claude: a mudança aparece lá.', 'testado com servidor local'],
      ['Tocar em Tirar do Claude: o baralho some da lista de lá e continua no aparelho.', 'testado com servidor local']
    ]]
  ],
  '1.58': [
    ['Baralho próprio no Claude (novo)', [
      ['Num baralho seu, Ações do baralho, Deixar disponível no Claude: o app fala o andamento e avisa quando termina. Anote na nota quanto tempo levou.', 'testado no navegador com servidor local'],
      ['No Claude, pedir a lista de baralhos: o seu aparece com o nome e o número de cartas.', 'testado com servidor local'],
      ['Pedir uma tiragem com ele: vêm cartas do seu baralho, com a descrição que você escreveu.', 'testado com servidor local'],
      ['Pedir o link da mesa e abrir: aparecem as fotos do seu baralho.', 'testado com mesa simulada'],
      ['Mudar o nome ou a foto de uma carta e tocar em Atualizar no Claude: a mudança aparece lá.', 'testado com servidor local'],
      ['Tocar em Tirar do Claude: o baralho some da lista de lá e continua no aparelho.', 'testado com servidor local']
    ]]
  ],
  '1.57': [
    ['Conector do Claude (novo)', [
      ['Em Perfil e ajustes, abrir Conector do Claude e copiar o endereço: o app avisa que copiou.', 'testado no navegador'],
      ['Colar o endereço nos conectores do claude.ai e pedir para sortear três cartas.', 'não testado'],
      ['Numa consulta inventada, tocar em Revisar com o Claude: avisa que enviou.', 'testado no navegador com servidor local'],
      ['No Claude, ler a consulta, mudar um recado e dizer deixa pronta. Abrir a consulta no app: a revisão entra, é falada e vai no arquivo.', 'testado no navegador com servidor local'],
      ['Pedir ao Claude o link da mesa e abrir: as cartas sorteadas aparecem.', 'testado com servidor local'],
      ['Apagar do servidor do Claude e conferir que a consulta some da lista no Claude.', 'não testado']
    ]]
  ],
  '1.52': [
    ['Arquivo do consulente (novo)', [
      ['Em Ajustes, Arquivo do consulente: o resumo no alto diz o modelo e quantos itens estão marcados. Escolher Completo, Resumido ou Enxuto marca as caixas; mexer numa caixa passa o modelo para Personalizado.', 'testado no Chromium e pelo teste de acessibilidade; TalkBack não'],
      ['Cada grupo (Conteúdo, Fechamento) tem Marcar todos e Desmarcar todos. Guardar como Meu modelo e voltar a ele depois.', 'testado no Chromium'],
      ['Preencha nome, frase e contatos. Na ficha de uma pessoa, escolha a ordem própria das consultas.', 'testado só na lógica (Node)'],
      ['Mande o PDF de uma pessoa com consultas repetidas: a pergunta e o título aparecem uma vez; mapa, sinastria e numerologia uma vez só, antes do caderno; o aviso de reflexão só no fim; rodapé "Nome, página N de M"; sem página em branco; sem "Ânima" no PDF.', 'montagem testada no Chromium; o PDF final no celular não'],
      ['Nos oráculos (pêndulo, sim ou não, cabala, numerologia) o aviso "jogo de reflexão" não aparece mais. Na tiragem com clarificação, o campo do nome do espaço começa vazio.', 'testado no Chromium']
    ]]
  ],
  '1.51': [
    ['Descrição da carta (novo)', [
      ['Em Baralhos, abra um baralho seu e uma carta: depois de "Nome da carta" tem o campo "Descrição da carta (opcional)", com a dica de que é lida na tiragem. O campo de várias linhas é lido e editado sem travar? Nos baralhos que vêm no app o campo não aparece.', 'testado no Chromium; TalkBack não'],
      ['Escreva uma descrição e mude de carta, ou saia pelo Voltar, sem tocar em mais nada: ao voltar, o texto está lá. O mesmo vale para o nome da carta.', 'testado no Chromium; gesto de voltar do Android não'],
      ['Tire essa carta numa tiragem: o app fala o nome da carta e depois a descrição. Em Ajustes, desligar "Ler a descrição da carta" tira a descrição da fala e da lista.', 'testado no Chromium; fala no TalkBack não'],
      ['Mandar o baralho em zip e importar de novo: a descrição volta junto de cada carta.', 'não testado (a exportação é nativa)']
    ]]
  ],
  '1.50': [
    ['Bloqueio do diário (novo)', [
      ['Em Ajustes, Diário: bloqueio e cópia, Ligar o bloqueio com senha avisa que não há recuperação, pede a senha de 4 a 8 números duas vezes e liga. O campo é de senha: o TalkBack não lê os dígitos.', 'testado no Chromium com ponte de mentira; Cofre.java e TalkBack não testados'],
      ['Com o bloqueio ligado, fechar o app e abrir de novo: Tiragens guardadas, Consulentes e o arquivo pedem a senha. Sortear cartas e os oráculos abrem sem senha.', 'testado no Chromium; no aparelho não'],
      ['Senha errada fala "tentativa 2 de 5". No quinto erro fala quanto esperar (30 segundos) e não deixa tentar. Fechar e abrir o app durante a espera não zera a contagem.', 'contagem testada só na ponte de mentira; a real (Cofre.java) não testada'],
      ['Depois de 2 minutos com o app em segundo plano, o diário fecha e, se estava numa tela dele, volta para o início. Com Modo atendimento ligado, fica aberto até fechar o app.', 'testado só simulando o evento; voltar do segundo plano no aparelho não testado'],
      ['Mudar a senha pede a atual e a nova. Desligar o bloqueio pede a senha. Esqueci a senha: só apaga o diário se escrever APAGAR.', 'testado no Chromium']
    ]],
    ['Digital, rosto ou PIN (novo)', [
      ['Se o aparelho tem digital, rosto ou PIN, aparece a opção "Abrir com digital, rosto ou PIN". Ao ligar, o sistema pede a conferência na hora.', 'não testado no aparelho (BiometricPrompt)'],
      ['Com ela ligada, abrir o diário pede a digital ou o PIN do aparelho; se falhar ou cancelar, cai na senha do app.', 'não testado no aparelho'],
      ['A janela do sistema é lida com clareza pelo TalkBack e o foco volta ao app depois.', 'não testado no aparelho']
    ]],
    ['Cópia só do diário (novo)', [
      ['Guardar a cópia do diário cria "Diário do Ânima AAAA-MM-DD.json" na pasta Download e fala o tamanho.', 'testado no Chromium com ponte de mentira; gravar em Download não testado'],
      ['Mandar a cópia do diário abre a lista do Android para enviar o arquivo.', 'não testado no aparelho'],
      ['Importar uma cópia: o app diz quantos itens o arquivo tem, quantos já existem e quantos entram. Juntar não apaga nem repete; importar o mesmo arquivo duas vezes não muda nada.', 'testado no Chromium; escolher arquivo real não testado'],
      ['Substituir guarda o diário de antes dentro do app e Desfazer a última substituição devolve.', 'testado no Chromium'],
      ['Arquivo errado ou de outra coisa: o app diz o motivo e nada muda.', 'testado no Chromium']
    ]],
    ['Cópias com o diário fechado (novo)', [
      ['Com o bloqueio ligado e o diário fechado, mandar ou guardar o perfil, a cópia de segurança completa e a cópia do diário pedem a senha antes.', 'testado no Chromium; no aparelho não']
    ]]
  ],
  '1.49': [
    ['Seções que abrem e fecham (novo)', [
      ['Em Ajustes, Sons dos oráculos, cada oráculo é um botão. O TalkBack fala o nome e "recolhido" ou "expandido", sem falar "triângulo de divulgação".', 'testado no Chromium; TalkBack não testado'],
      ['Abrir um oráculo e mudar uma opção (Som, Som de ambiente) não fecha os outros que estavam abertos.', 'testado no Chromium'],
      ['Em Para mim e em cada consulta, cada resultado é um botão que abre e fecha. Dentro vêm o texto, as anotações, Mostrar a imagem, Mandar o texto e Tirar este resultado.', 'testado no Chromium; TalkBack não testado']
    ]],
    ['Montagem do baralho (corrigido)', [
      ['Na tela de edição da foto, Guardar sem passar para a próxima funciona e o foco vai para o título da edição, não para o da tela de Material.', 'testado só a estrutura da página; câmera e editor não testados no aparelho']
    ]],
    ['Nomes que o TalkBack fala (novo)', [
      ['Em Aparência e artes, cada botão diz de qual arte é: "Escolher imagem do celular para <arte>", "Mostrar a arte <arte>" e "Tirar a imagem do celular de <arte>".', 'testado no Chromium; TalkBack não testado'],
      ['No Diagnóstico, o botão de cada área diz "Marcar tudo de <área> como funcionou".', 'testado no Chromium']
    ]]
  ],
  '1.48': [
    ['Sibilla Italiana (novo)', [
      ['Em Consultar, na lista de baralhos, aparece "Sibilla Italiana, 52 cartas, vem com o app". Ao escolher, a tiragem usa as 52 cartas com a arte própria.', 'testado no navegador; TalkBack não testado'],
      ['Cada carta é lida com o nome italiano impresso e o valor de naipe, por exemplo "Conversazione (Ás de Copas)". As duas "L\'Amante" são Valete e Dama de Copas.', 'testado no navegador; leitura no TalkBack não testada'],
      ['O link da mesa para o consulente só mostra a Sibilla depois que o servidor da mesa for publicado.', 'conhecido, depende de publicar']
    ]],
    ['Aviso ao guardar na galeria (corrigido)', [
      ['Dentro do popup Ações da tiragem, ao tocar em Guardar a imagem, o TalkBack fala "Guardei na galeria." quando termina.', 'testado no navegador; TalkBack não testado'],
      ['Tocar de novo antes do aviso fala "Ainda estou guardando a imagem. Espere o aviso." e não guarda outra cópia.', 'testado no navegador']
    ]]
  ],
  '1.47': [
    ['Correções depois da 1.46 (novo)', [
      ['A tela inicial não tem mais o texto solto sobre Consultar: o TalkBack lê só os botões.', 'testado no navegador; TalkBack não testado'],
      ['Em Nova consulta, o botão e o popup dizem "Consulente" (antes saía "Consultente").', 'testado no navegador'],
      ['Apagar um consulente apaga de vez: feche e abra o app e ele não volta. As tiragens soltas dele continuam em Para mim.', 'testado no navegador, incluindo reabrir a página; no aparelho não'],
      ['Predefinições (combinações salvas de oráculos) não aparece mais em nenhuma tela.', 'testado no navegador']
    ]],
    ['Botões no lugar dos triângulos (novo)', [
      ['Mais opções, Mais ações, Anotações e recados, Dados da consulta, Cortar à mão e os 4 de gestos são botões que abrem e fecham, e o TalkBack diz aberto ou fechado, sem falar "triângulo de divulgação".', 'testado no navegador; leitura do TalkBack não conferida'],
      ['Ao abrir um desses botões, o conteúdo aparece logo abaixo e dá para fechar de novo com o mesmo botão.', 'testado no navegador'],
      ['Ainda ficam com o triângulo antigo: cada resultado dentro de uma consulta e a lista de sons por oráculo.', 'conhecido, ainda não arrumado']
    ]]
  ],
  '1.46': [
    ['Tela inicial mais curta (novo)', [
      ['A tela inicial tem só Consultar, Consulentes e Perfil e ajustes como botões fixos. Repetir só aparece se você ligar "Mostrar o botão Repetir na tela inicial" em Aparência e abertura, e só depois de jogar algo. Voltar para a consulta em andamento só aparece quando há uma, já na primeira tela aberta (antes só aparecia depois de navegar e voltar pra Início).', 'testado no navegador com Playwright, sem TalkBack'],
      ['O botão Atualizar o Ânima saiu da tela inicial. Avisos de versão nova e o botão Baixar e instalar agora ficam só em Perfil e ajustes, Bateria e atualização.', 'testado no navegador; a fala automática de versão nova não foi ouvida (precisa de uma versão nova de verdade no servidor)']
    ]],
    ['Jogar agora dentro de Consultar (novo)', [
      ['Jogar agora não é mais um botão da tela inicial: é um botão dentro da tela Consultar ("Jogar agora, sem ficha. O que sair fica em Para mim."), logo acima do botão Consultente.', 'testado no navegador']
    ]],
    ['Popup para escolher o consultente (novo)', [
      ['Na tela Consultar, o campo "Quem é" virou um botão "Consultente: <nome>" que abre um popup com a lista de consulentes e Novo consulente, no mesmo estilo do popup de oráculos logo abaixo.', 'testado no navegador: escolher um consulente existente e criar um novo pelo popup'],
      ['Ao usar Adicionar outro oráculo numa consulta já aberta, esse popup de consultente não aparece (só o de oráculos).', 'testado no navegador']
    ]],
    ['Mais oráculos em grupos (novo)', [
      ['A tela Mais oráculos tem os 9 oráculos em 4 grupos com título: Rápidos, Corpo e símbolos, Palavras e frases e Lançamentos, em vez de uma lista só.', 'testado no navegador']
    ]],
    ['Texto de ajuda corrigido em Jogar agora', [
      ['Depois do botão Cálculos, aparece só o texto dele. Depois do botão Mais oráculos, um texto mais curto só sobre ele (antes, o texto de Mais oráculos vinha junto com o de Cálculos, fora de ordem).', 'testado no navegador']
    ]]
  ],
  '1.42': [
    ['Entrada: Consultar e Jogar agora (novo)', [
      ['A tela inicial tem Consultar, Jogar agora, Consulentes e Perfil e ajustes. Repetir: <oráculo> aparece depois do primeiro uso. Voltar para a consulta em andamento só aparece quando há uma.', 'testado no navegador, sem TalkBack'],
      ['Consultar pede o consulente (escolher ou criar só com o nome) e mostra os oráculos numa lista plana, cada um com uma linha de descrição. Dá para começar sem marcar nenhum.', 'testado no navegador; leitura das caixas no TalkBack não testada'],
      ['Jogar agora abre a lista de oráculos sem pedir nome. O que sair fica em Para mim, que aparece também em Consulentes.', 'testado no navegador, sem TalkBack'],
      ['Cartas e baralhos: o botão Meus baralhos fica na tela Cartas: nova tiragem. Consulentes tem só a lista de pessoas, Para mim e as tiragens guardadas.', 'testado no navegador']
    ]],
    ['Mesa da consulta (novo)', [
      ['A consulta abre direto na mesa: oráculos como botões com pendente ou N jogadas, Adicionar outro oráculo, resultados, anotações e recados, ações.', 'testado no navegador; TalkBack não testado'],
      ['Jogar um oráculo guarda o resultado sozinho e fala Guardado na consulta. No oráculo há Outra jogada e Voltar à consulta, sem botão de guardar. Ao voltar, o último resultado vem aberto.', 'testado no navegador com I Ching e Cartas; os outros oráculos não foram jogados um a um'],
      ['Cada resultado tem a pergunta, o texto, o botão Mostrar a imagem, Anotação (só sua), Recado (vai no arquivo), Mandar o texto e Tirar da consulta.', 'testado no navegador'],
      ['Cartas: a pergunta escrita antes de tirar vira o título do resultado. O I Ching já vem com a pergunta da última jogada de cartas, e dá para trocar ou apagar.', 'testado no navegador'],
      ['Em Para a próxima consulta escreva um lembrete: na consulta seguinte com a mesma pessoa ele aparece no alto, com Apagar o lembrete.', 'testado no navegador'],
      ['Encerrar a consulta fica na mesa, o botão some e o arquivo continua disponível.', 'testado no navegador']
    ]],
    ['Arquivo do consulente (novo)', [
      ['Mandar o arquivo (na consulta e na ficha) gera um PDF com todas as consultas da pessoa, da mais nova para a mais antiga, com perguntas, imagens, textos e recados. Anotações nunca entram. Depois a fala diz folhas e megabytes.', 'PDF montado no navegador (3 folhas, 0,4 MB com uma tiragem); envio pelo Android não testado'],
      ['Outras opções do arquivo: tudo da pessoa ou só esta consulta, PDF ou texto, guardar ou mandar.', 'testado no navegador'],
      ['O link ao vivo continua só nas tiragens de cartas, criado na mesa das cartas como antes. Os outros oráculos nunca vão ao vivo.', 'servidor da mesa não mudou'],
      ['As imagens do I Ching, mapa, sinastria, cabala e mais oráculos ficam guardadas no aparelho (IndexedDB) e não entram na cópia de segurança.', 'não testado no aparelho']
    ]],
    ['Ações do resultado (novo)', [
      ['Em cada oráculo (I Ching, Cálculos, Mapa, Sinastria, Cabala, Oráculos rápidos, Mais oráculos), depois do resultado há o título Ações do resultado, com os botões sempre na mesma ordem: mandar o texto, mandar a imagem, guardar a imagem, e os extras.', 'testado no navegador; TalkBack não testado'],
      ['Não existe mais o botão Ouvir de novo. O resultado aparece em texto na tela e dá para percorrer com o TalkBack.', 'testado no navegador; TalkBack não testado']
    ]],
    ['Sons dos oráculos (novo)', [
      ['Ajustes, Sons dos oráculos e ambiente: ligar ou desligar, volume dos sons e do ambiente, e uma caixa por oráculo com som e ambiente. Tudo gerado pelo app, sem arquivo.', 'testado no navegador, sem som real ouvido'],
      ['I Ching: moedas (as de antes) e tigela ao fechar o hexagrama. Dados: batidas de madeira. Ossos, varetas, pedras, páginas e sacudir nos Mais oráculos. Cabala: uma nota por Sephirah. Mapa: três notas, Sol, Lua e Ascendente. Sinastria: duas notas, consonantes se predominar o fluxo e tensas se predominar a tensão. Consulta: sino ao abrir e encerrar.', 'sons não ouvidos por mim; avalie se agradam e se não cobrem a fala do TalkBack'],
      ['Ouvir o som de cada oráculo e Ouvir o ambiente por 7 segundos nos próprios Ajustes.', 'testado no navegador'],
      ['Som de ambiente por oráculo: tigelas, chuva, vento, lareira, floresta, ondas, sinos ou o seu arquivo. Entra e sai com fade de 2 segundos, volume inicial 15 por cento, desligado de fábrica. No topo da tela do oráculo, o botão Pausar o som de ambiente.', 'testado no navegador; o TalkBack baixar ou não o ambiente enquanto fala precisa de teste no aparelho'],
      ['O ambiente para ao ir para o segundo plano, com a tela apagada e ao entrar numa chamada.', 'segundo plano testado só no navegador; tela apagada e chamada não testadas'],
      ['Meu som por oráculo e meu ambiente: escolher um arquivo (MP3, M4A) ou gravar até 10 segundos, apagar a qualquer hora. Fica guardado no perfil.', 'código Java novo, não testado no aparelho'],
      ['Dados e ossos agora têm sons gravados (duas variações de cada, sorteadas a cada jogada). Moedas, varetas e pedras são feitos pelo app. A moeda do I Ching virou três cordas de guzheng dedilhadas, na escala pentatônica chinesa, no lugar do som antigo.', 'arquivos tocam no navegador; no aparelho não testado'],
      ['Cartas, runas e baralhos continuam só com o som das cartas.', 'testado no navegador']
    ]]
  ],
  '1.37': [
    ['Mapa astral melhorado (novo)', [
      ['Casas de Placidus por padrão. O seletor Sistema de casas escolhe entre Placidus, iguais, signo inteiro e Porfírio.', 'testado no navegador; conferido com o app Horos'],
      ['Depois dos planetas, a fala traz Descendente, Fundo do Céu, Nó Sul, Lilith, Quíron, Ceres, Palas, Juno, Vesta, Parte da Fortuna e Vértice.', 'testado no navegador'],
      ['Mapa sem hora: o seletor de casas some e a roda sai sem casas.', 'testado no navegador'],
      ['Botões Mandar a imagem da roda e Guardar a imagem da roda na galeria. A imagem na tela não é lida pelo TalkBack.', 'galeria e envio não testados no aparelho'],
      ['Mapas guardados reabrem com o sistema de casas escolhido.', 'testado no navegador']
    ]],
    ['Sinastria (novo)', [
      ['Na tela inicial, o botão Sinastria abre a tela e o foco vai ao título.', 'testado no navegador, sem TalkBack'],
      ['Com menos de dois mapas guardados, a tela avisa e o botão leva ao Mapa astral.', 'testado no navegador'],
      ['Escolher Pessoa 1 e Pessoa 2 nas listas e calcular. Escolher o mesmo mapa nas duas avisa.', 'testado no navegador; as listas no TalkBack não testadas'],
      ['O resumo, os contatos principais, as casas cruzadas, os elementos e o mapa composto são falados por itens.', 'testado no navegador'],
      ['Mapa de uma pessoa sem hora: a sinastria avisa o que falta.', 'testado no navegador'],
      ['Ler os contatos, com os significados, ouvir de novo e mandar.', 'textos para você revisar'],
      ['Mandar e guardar a imagem da roda dupla.', 'galeria e envio não testados no aparelho'],
      ['Sinastrias guardadas: reabrir e apagar.', 'testado no navegador']
    ]],
    ['Ainda sem teste no aparelho, de versões anteriores', [
      ['Mais oráculos, Cabala, Cálculos e I Ching: abrir e ouvir.', ''],
      ['Foco do TalkBack ao abrir telas e ao voltar.', '']
    ]]
  ],
  '1.36': [
    ['Mais oráculos (novo)', [
      ['Na tela inicial há um botão Mais oráculos e não há mais o botão Oráculos rápidos solto.', 'testado no navegador'],
      ['A lista abre com o foco no título e tem Oráculos rápidos, os nove oráculos e o Caderno do consulente.', 'testado no navegador, sem TalkBack'],
      ['Abrir um oráculo troca o conteúdo na mesma tela e leva o foco ao título dele.', 'testado no navegador, sem TalkBack'],
      ['Voltar à lista devolve o foco ao botão do oráculo. O botão Voltar do Android faz o mesmo.', 'Voltar do Android não testado'],
      ['Oráculos rápidos pela lista: abrir e voltar para a lista.', 'testado no navegador']
    ]],
    ['Os nove oráculos: sortear e ouvir (novo)', [
      ['Livro das respostas: abrir ao acaso e ouvir a frase.', 'testado no navegador'],
      ['Omikuji: ouvir o grau de sorte e os seis assuntos.', 'testado no navegador'],
      ['Astragalomancia: jogar os quatro ossos e ouvir a leitura.', 'testado no navegador'],
      ['Chakras: sortear um e a leitura dos sete.', 'testado no navegador'],
      ['Animais de poder: um e três animais, só do Brasil e todos.', 'testado no navegador'],
      ['Cartas de afirmação: ao acaso e por tema.', 'testado no navegador'],
      ['Litomancia: três pedras e uma pedra.', 'testado no navegador'],
      ['Oráculo por palavra: palavra vazia avisa; a mesma palavra dá a mesma leitura.', 'testado no navegador'],
      ['Varetas chinesas: tirar uma vareta e ouvir o poema.', 'testado no navegador'],
      ['A fala dos textos longos no TalkBack e o foco no título do resultado.', 'não testado'],
      ['Os cerca de 410 textos novos são para você revisar, em especial os 100 poemas das varetas.', 'não testado']
    ]],
    ['Imagem, lista e PDF (novo)', [
      ['Mandar a imagem e guardar a imagem na galeria.', 'só no navegador, a galeria não foi testada'],
      ['Guardar na minha lista, abrir em Minhas consultas e apagar.', 'testado no navegador'],
      ['Guardar a consulta em PDF e mandar o PDF.', 'PDF conferido no computador; guardar e mandar no aparelho não testados'],
      ['Livreto em PDF de um oráculo (o das varetas tem 20 folhas e cerca de 6 MB).', 'não testado no aparelho; pode demorar'],
      ['Caderno do consulente: marcar consultas, escrever o nome e gerar o PDF.', 'PDF conferido no computador'],
      ['Abrir o PDF no leitor de tela e ouvir o texto.', 'não testado']
    ]],
    ['Ainda sem teste no aparelho, de versões anteriores', [
      ['Mapa astral, Cabala, Cálculos e I Ching: abrir e ouvir.', ''],
      ['Oráculos rápidos: sim ou não com som, pêndulo sacudindo.', '']
    ]],
    ['Regressão', [
      ['Diagnóstico: abrir a lista, alternar um item e gerar o relatório.', ''],
      ['Foco do TalkBack ao abrir telas e ao voltar.', '']
    ]]
  ],
  '1.35': [
    ['Oráculos rápidos (novo)', [
      ['O botão Oráculos rápidos abre a tela.', 'testado no navegador'],
      ['Carta do dia: falada, e ao tocar de novo avisa que é a mesma de hoje.', 'testado no navegador'],
      ['Tirar outra carta do dia pergunta antes de trocar.', 'testado no navegador'],
      ['Sim ou não: som e vibração diferentes para sim, não e talvez.', 'som e vibração não testados'],
      ['Pêndulo por botão e sacudindo o celular.', 'sacudir não testado'],
      ['Ogham de uma e de três letras.', 'testado no navegador'],
      ['Os textos do Ogham e da carta do dia são para você revisar.', 'não testado']
    ]],
    ['Cabala e Mapa astral, ainda sem teste no aparelho', [
      ['Cabala: ouvir uma Sephirah, o nome pelas letras hebraicas e a tiragem de dez cartas.', ''],
      ['Mapa astral: calcular e ouvir a leitura.', '']
    ]],
    ['Regressão', [
      ['Cálculos, I Ching, Mapa astral e Cabala: abrir e ouvir.', ''],
      ['Diagnóstico: abrir a lista, alternar um item e gerar o relatório.', ''],
      ['Foco do TalkBack ao abrir telas e ao voltar.', '']
    ]]
  ],
  '1.34': [
    ['Cabala: árvore da vida (novo)', [
      ['O botão Cabala abre a tela e o foco vai para o título.', 'testado no navegador'],
      ['Ouvir uma Sephirah e um caminho: o foco vai para o título do resultado.', 'testado no navegador, sem TalkBack'],
      ['Numerologia do nome: nome vazio avisa e leva o foco ao campo.', 'testado no navegador'],
      ['Onde uma carta fica na árvore, maior, número e corte.', 'testado no navegador'],
      ['Tirar dez cartas na árvore e ouvir as posições.', 'testado no navegador, sem TalkBack'],
      ['Os textos e a correspondência (Golden Dawn) são para você revisar.', 'não testado']
    ]],
    ['Mapa astral, ainda sem teste no aparelho', [
      ['Calcular o mapa com data, hora e capital, e ouvir a leitura.', ''],
      ['Conferir Sol, Lua, Ascendente e casas com um mapa de referência.', '']
    ]],
    ['Regressão', [
      ['Cálculos, I Ching e Mapa astral: abrir e ouvir.', ''],
      ['Diagnóstico: abrir a lista, alternar um item e gerar o relatório.', ''],
      ['Foco do TalkBack ao abrir telas e ao voltar.', '']
    ]]
  ],
  '1.33': [
    ['Mapa astral (novo)', [
      ['O botão Mapa astral na tela inicial abre a tela.', 'testado no navegador'],
      ['Data, hora e capital: o resultado é falado e o foco vai para o título.', 'testado no navegador, sem TalkBack'],
      ['Data vazia ou hora inválida: o app avisa e o foco volta ao campo.', 'testado no navegador, sem TalkBack'],
      ['Não sei a hora: o resultado vem sem Ascendente, Meio do Céu e casas.', 'testado no navegador'],
      ['Outro lugar com latitude e longitude, e fuso automático ou digitado.', 'testado no navegador'],
      ['Conferir Sol, Lua, Ascendente e casas com um mapa que você já tenha de referência.', 'não testado'],
      ['Ler o mapa, com os significados: foco no título da leitura e fala dos textos longos.', 'testado no navegador, sem TalkBack'],
      ['Mandar o mapa e a leitura como texto.', 'não testado'],
      ['Mapas guardados: abrir um e apagar.', 'testado no navegador']
    ]],
    ['Regressão', [
      ['Cálculos e I Ching: abrir, calcular e ouvir.', ''],
      ['Diagnóstico: abrir a lista, alternar um item e gerar o relatório.', ''],
      ['Foco do TalkBack ao abrir telas e ao voltar.', '']
    ]]
  ],
  '1.32': [
    ['Cálculos (novo)', [
      ['O botão Cálculos na tela inicial abre a tela.', 'testado no navegador'],
      ['Numerologia, Tzolkin, signo chinês e biorritmo com uma data: o resultado é falado e o foco vai para o título.', 'testado no navegador, sem TalkBack'],
      ['Data inválida: o app avisa e o foco volta ao campo.', 'testado no navegador, sem TalkBack'],
      ['Lua do dia, gematria, runas do nome e dados oraculares.', 'testado no navegador'],
      ['Dicionário de sonhos: escrever uma palavra e ouvir a interpretação.', 'testado no navegador'],
      ['Nome e nascimento ficam guardados e o botão apaga.', 'testado no navegador'],
      ['A fala dos textos longos no TalkBack.', 'não testado']
    ]],
    ['I Ching: linhas que mudam (novo)', [
      ['Depois do hexagrama, cada linha que muda é falada como Linha N e o texto.', 'testado no navegador, sem TalkBack'],
      ['As linhas são claras de ouvir. Anote as que ficaram enigmáticas.', 'os textos são para você revisar']
    ]],
    ['I Ching e runas, ainda sem teste na 1.30 e na 1.31', [
      ['Jogar as moedas pelo botão seis vezes e ouvir cada linha.', ''],
      ['Sacudir o celular joga uma moeda.', ''],
      ['Depois da sexta linha, o foco do TalkBack vai para o resultado.', ''],
      ['Mandar a imagem e o texto do I Ching, e guardar a imagem na galeria.', ''],
      ['Runas: Três Nornes, invertidas e o TalkBack lendo só o nome e o significado.', ''],
      ['Imagem e link da mesa com runas.', '']
    ]],
    ['Regressão', [
      ['Diagnóstico: abrir a lista, alternar um item e gerar o relatório.', ''],
      ['Embaralhar sacudindo e tirar carta no Rider-Waite.', ''],
      ['Mandar a imagem de uma tiragem normal.', ''],
      ['Foco do TalkBack ao abrir telas e ao voltar.', '']
    ]]
  ],
  '1.31': [
    ['Diagnóstico (novo)', [
      ['O botão Diagnóstico na tela inicial abre a lista da 1.31.', 'testado no navegador'],
      ['Tocar duas vezes num item muda o estado, e o TalkBack fala o estado novo.', 'testado no navegador, sem TalkBack'],
      ['Escrever nota: a janela abre no campo, OK e Cancelar fecham e o foco volta ao mesmo botão.', 'testado no navegador, sem TalkBack'],
      ['Gerar relatório e Mandar o relatório abre o compartilhar do Android.', 'o compartilhar não foi testado'],
      ['Relatórios salvos: abrir e mandar um relatório antigo.', 'testado no navegador']
    ]],
    ['Runas, ainda sem teste na 1.30', [
      ['Texto curto, poético e só o nome: o app fala o certo em cada um.', ''],
      ['Três Nornes: a fala diz Urd, Verdandi e Skuld e o significado de cada runa.', ''],
      ['Com invertidas ligadas, as nove runas que não invertem saem sempre em pé.', ''],
      ['Mais Novo: tirar uma tiragem inteira e ouvir os textos.', ''],
      ['Imagem da tiragem com runas: mandar e guardar.', ''],
      ['Link da mesa com runas, aberto no navegador do consulente.', ''],
      ['O TalkBack lê só o nome e o significado, nunca o caractere da runa.', '']
    ]],
    ['I Ching, ainda sem teste na 1.30', [
      ['O botão I Ching na tela inicial abre a tela.', ''],
      ['Jogar as moedas pelo botão seis vezes e ouvir cada linha.', ''],
      ['Sacudir o celular joga uma moeda.', ''],
      ['Som das moedas e vibração.', ''],
      ['Depois da sexta linha, o foco do TalkBack vai para o resultado.', ''],
      ['Resultado falado: hexagrama, texto, linhas que mudam e hexagrama novo.', ''],
      ['Mandar a imagem e o texto, e guardar a imagem na galeria.', ''],
      ['Consultas anteriores: abrir uma e ouvir de novo.', '']
    ]],
    ['Regressão: o que já funcionou na 1.30', [
      ['Embaralhar sacudindo e tirar carta no Rider-Waite.', ''],
      ['Tiragem com o Lenormand.', ''],
      ['Mandar a imagem de uma tiragem normal.', ''],
      ['Link da mesa para o consulente.', ''],
      ['Foco do TalkBack ao abrir telas e ao voltar.', '']
    ]]
  ],
  '1.30': [
    ['Instalação', [
      ['Atualizou sozinho para a 1.30 e abriu sem travar.', 'não testado em nenhum lugar']
    ]],
    ['Runas', [
      ['Os baralhos de runas aparecem na lista: Elder Futhark e Futhark Mais Novo.', 'testado no navegador'],
      ['Texto curto, poético e só o nome: o app fala o certo em cada um.', 'testado no navegador, só o poético'],
      ['Três Nornes: a fala diz Urd, Verdandi e Skuld e o significado de cada runa.', 'testado no navegador'],
      ['Com invertidas ligadas, as nove runas que não invertem saem sempre em pé.', 'a regra foi conferida no código, não no sorteio da tela'],
      ['Mais Novo: tirar uma tiragem inteira e ouvir os textos.', 'não testado'],
      ['Imagem da tiragem com runas: mandar e guardar.', 'não testado com runas'],
      ['Link da mesa com runas, aberto no navegador do consulente.', 'não testado'],
      ['O TalkBack lê só o nome e o significado, nunca o caractere da runa.', 'não testado']
    ]],
    ['I Ching', [
      ['O botão I Ching na tela inicial abre a tela.', 'testado no navegador'],
      ['Jogar as moedas pelo botão seis vezes e ouvir cada linha.', 'testado no navegador'],
      ['Sacudir o celular joga uma moeda.', 'não testado em nenhum lugar'],
      ['Som das moedas e vibração.', 'não testado'],
      ['Depois da sexta linha, o foco do TalkBack vai para o resultado.', 'não testado'],
      ['Resultado falado: hexagrama, texto, linhas que mudam e hexagrama novo.', 'testado no navegador'],
      ['Mandar a imagem e o texto, e guardar a imagem na galeria.', 'mandar testado no navegador, guardar não'],
      ['Consultas anteriores: abrir uma e ouvir de novo.', 'não testado']
    ]],
    ['Regressão: o que já existia', [
      ['Embaralhar sacudindo e tirar carta no Rider-Waite.', ''],
      ['Tiragem com o Lenormand.', ''],
      ['Mandar a imagem de uma tiragem normal.', ''],
      ['Link da mesa para o consulente.', ''],
      ['Foco do TalkBack ao abrir telas e ao voltar.', '']
    ]]
  ]
};

(function () {
  const NOMES = ['não testado', 'funcionou', 'com problema'];
  let versao = '', areas = [], itens = [], dados = { itens: {}, obs: '' }, usadaDe = '';

  function chaveVersao(v) { return String(v).split('.').map((n) => String(parseInt(n, 10) || 0).padStart(4, '0')).join('.'); }
  function escolherLista() {
    versao = ''; try { versao = String(A.versao() || ''); } catch (e) {}
    const ks = Object.keys(DIAG_LISTAS).sort((a, b) => chaveVersao(a).localeCompare(chaveVersao(b)));
    let k = ks.filter((x) => x === versao)[0];
    if (!k) k = ks.filter((x) => chaveVersao(x) <= chaveVersao(versao || '0')).pop() || ks[ks.length - 1];
    usadaDe = k; areas = DIAG_LISTAS[k];
    itens = []; let n = 0;
    areas.forEach(([area, lista]) => lista.forEach(([texto, aviso]) => itens.push({ n: ++n, area, texto, aviso })));
  }
  const chaveGuardada = () => 'anima.diag.' + usadaDe;
  const guardar = () => { try { localStorage.setItem(chaveGuardada(), JSON.stringify(dados)); } catch (e) {} };
  function carregar() {
    dados = { itens: {}, obs: '' };
    try { const g = JSON.parse(localStorage.getItem(chaveGuardada())); if (g && g.itens) dados = g; } catch (e) {}
  }
  const ficha = (n) => (dados.itens[n] = dados.itens[n] || { s: 0, nota: '' });
  const maiuscula = (t) => t.charAt(0).toUpperCase() + t.slice(1);

  // ---- montar a tela
  const refs = {};
  function atualizar(n) {
    const r = refs[n], f = ficha(n);
    r.bs.dataset.s = f.s;
    r.bs.textContent = maiuscula(NOMES[f.s]);
    r.bs.setAttribute('aria-label', 'Item ' + n + ': ' + r.i.texto + (r.i.aviso ? ' (' + r.i.aviso + ')' : '') + '. Estado: ' + NOMES[f.s] + '. Toque duas vezes para mudar.');
    const rot = f.nota ? 'Editar nota' : 'Escrever nota';
    r.bn.textContent = rot; r.bn.setAttribute('aria-label', rot + ' do item ' + n);
    r.nt.hidden = !f.nota; r.nt.textContent = f.nota ? 'Nota: ' + f.nota : '';
  }
  function montar() {
    const raiz = $('dg-lista'); raiz.textContent = '';
    areas.forEach(([area]) => {
      const h = document.createElement('h3'); h.textContent = area; raiz.appendChild(h);
      const marcar = document.createElement('button'); marcar.textContent = 'Marcar tudo desta área como funcionou'; marcar.setAttribute('aria-label', 'Marcar tudo de ' + area + ' como funcionou');
      marcar.onclick = () => { itens.filter((i) => i.area === area).forEach((i) => { ficha(i.n).s = 1; atualizar(i.n); }); guardar(); falar('Tudo de ' + area + ' marcado como funcionou.'); };
      raiz.appendChild(marcar);
      const ul = document.createElement('ul'); ul.className = 'lista'; raiz.appendChild(ul);
      itens.filter((i) => i.area === area).forEach((i) => {
        const li = document.createElement('li');
        const p = document.createElement('p'); p.setAttribute('aria-hidden', 'true');
        p.textContent = i.n + '. ' + i.texto + (i.aviso ? ' (' + i.aviso + ')' : '');
        const bs = document.createElement('button');
        bs.onclick = () => { const f = ficha(i.n); f.s = (f.s + 1) % 3; atualizar(i.n); guardar(); falar(NOMES[f.s]); };
        const bn = document.createElement('button');
        bn.onclick = async () => {
          const v = await perguntar('Nota do item ' + i.n + ': ' + i.texto, { campo: true, longo: true, rotulo: 'Nota', valor: ficha(i.n).nota, sim: 'OK', nao: 'Cancelar' });
          if (v === null) { bn.focus(); return; }
          ficha(i.n).nota = v; atualizar(i.n); guardar(); falar(v ? 'Nota guardada.' : 'Nota apagada.'); bn.focus();
        };
        const nt = document.createElement('p'); nt.className = 'ajuda'; nt.hidden = true;
        li.append(p, bs, bn, nt); ul.appendChild(li);
        refs[i.n] = { bs, bn, nt, i }; atualizar(i.n);
      });
    });
    mostrarObs();
  }
  function mostrarObs() {
    $('dg-obs-texto').hidden = !dados.obs; $('dg-obs-texto').textContent = dados.obs ? 'Observações: ' + dados.obs : '';
    $('dg-obs').textContent = dados.obs ? 'Editar observações gerais' : 'Escrever observações gerais';
  }
  $('dg-obs').onclick = async () => {
    const v = await perguntar('Observações gerais', { campo: true, longo: true, rotulo: 'Observações', valor: dados.obs, sim: 'OK', nao: 'Cancelar' });
    if (v !== null) { dados.obs = v; mostrarObs(); guardar(); falar(v ? 'Observações guardadas.' : 'Observações apagadas.'); }
    $('dg-obs').focus();
  };

  // ---- relatório
  function textoRelatorio() {
    const d = new Date(), pad = (x) => String(x).padStart(2, '0');
    const L = ['# Diagnóstico Ânima ' + usadaDe,
      'Data: ' + pad(d.getDate()) + '/' + pad(d.getMonth() + 1) + '/' + d.getFullYear() + ' ' + pad(d.getHours()) + ':' + pad(d.getMinutes()),
      'Versão instalada: ' + (versao || 'desconhecida')];
    if (versao && versao !== usadaDe) L.push('Aviso: não há lista para a ' + versao + '; usei a da ' + usadaDe + '.');
    L.push('');
    const grupo = (titulo, s) => {
      const l = itens.filter((i) => ficha(i.n).s === s);
      L.push('## ' + titulo + ' (' + l.length + ')');
      if (!l.length) L.push('- nenhum');
      l.forEach((i) => { const nt = ficha(i.n).nota; L.push('- ' + i.n + '. [' + i.area + '] ' + i.texto + (nt ? ' | Nota: ' + nt.replace(/\n+/g, ' ') : '')); });
      L.push('');
    };
    grupo('Funcionou', 1); grupo('Com problema', 2); grupo('Não testado', 0);
    L.push('## Observações gerais', dados.obs ? '- ' + dados.obs.replace(/\n+/g, ' ') : '- nenhuma');
    return L.join('\n');
  }
  const salvos = () => { try { return JSON.parse(localStorage.getItem('anima.diag.relatorios')) || []; } catch (e) { return []; } };
  function guardarRelatorio(texto) {
    const l = salvos(); l.unshift({ quando: Date.now(), versao: usadaDe, texto });
    try { localStorage.setItem('anima.diag.relatorios', JSON.stringify(l.slice(0, 30))); } catch (e) {}
  }
  async function copiar(texto) {
    try { await navigator.clipboard.writeText(texto); falar('Relatório copiado.'); return; } catch (e) {}
    try { const t = $('dg-relatorio'); t.focus(); t.select(); if (document.execCommand('copy')) { falar('Relatório copiado.'); return; } } catch (e) {}
    falar('Não consegui copiar. Use Mandar o relatório.');
  }
  $('dg-gerar').onclick = () => {
    const t = textoRelatorio(); $('dg-relatorio').value = t; $('dg-saida').hidden = false;
    guardarRelatorio(t); listarSalvos(false);
    falar('Relatório pronto e guardado neste aparelho.');
    setTimeout(() => $('dg-saida-titulo').focus(), 100);
  };
  $('dg-mandar').onclick = () => A.mandarTexto($('dg-relatorio').value);
  $('dg-copiar').onclick = () => copiar($('dg-relatorio').value);

  // ---- relatórios guardados
  function listarSalvos(mostrar) {
    const l = salvos(), ul = $('dg-salvos');
    $('dg-salvos-botao').textContent = 'Relatórios salvos (' + l.length + ')';
    ul.textContent = '';
    l.forEach((r) => {
      const li = document.createElement('li'), d = new Date(r.quando), pad = (x) => String(x).padStart(2, '0');
      const quando = pad(d.getDate()) + '/' + pad(d.getMonth() + 1) + '/' + d.getFullYear() + ' ' + pad(d.getHours()) + ':' + pad(d.getMinutes());
      const p = document.createElement('p'); p.textContent = 'Versão ' + r.versao + ', ' + quando;
      const ver = document.createElement('button'); ver.textContent = 'Abrir este relatório';
      ver.onclick = () => { $('dg-relatorio').value = r.texto; $('dg-saida').hidden = false; falar('Relatório aberto.'); $('dg-saida-titulo').focus(); };
      const man = document.createElement('button'); man.textContent = 'Mandar este relatório';
      man.onclick = () => A.mandarTexto(r.texto);
      li.append(p, ver, man); ul.appendChild(li);
    });
    if (mostrar !== undefined) ul.hidden = !(mostrar && l.length);
    if (mostrar && !l.length) falar('Nenhum relatório guardado ainda.');
  }
  $('dg-salvos-botao').onclick = () => { const abrir = $('dg-salvos').hidden; listarSalvos(abrir); if (abrir && salvos().length) falar('Lista aberta, ' + salvos().length + ' relatórios.'); };

  $('dg-limpar').onclick = async () => {
    const ok = await perguntar('Limpar todas as marcações e notas da versão ' + usadaDe + '? Os relatórios já guardados continuam.', { sim: 'Limpar', nao: 'Cancelar' });
    if (!ok) { $('dg-limpar').focus(); return; }
    dados = { itens: {}, obs: '' }; guardar(); itens.forEach((i) => atualizar(i.n)); mostrarObs(); $('dg-saida').hidden = true; falar('Marcações limpas.');
    $('dg-limpar').focus();
  };

  PREPARAR.diagnostico = () => {
    escolherLista(); carregar(); montar();
    $('dg-saida').hidden = true; listarSalvos(false);
    $('dg-intro').textContent = 'Lista da versão ' + usadaDe + (versao && versao !== usadaDe ? ' (não há lista para a ' + versao + ')' : '') + '. Cada item é um botão: toque duas vezes para mudar entre não testado, funcionou e com problema. Escrever nota abre uma janela só para aquele item. Tudo fica guardado neste aparelho. No fim, Gerar relatório monta o texto para você mandar.';
  };
  $('b-diagnostico').onclick = () => ir('diagnostico');
})();
