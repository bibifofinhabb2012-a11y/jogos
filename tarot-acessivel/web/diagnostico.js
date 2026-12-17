// Diagnóstico: lista de conferência por versão, com botões que alternam, nota por item,
// relatório em texto, guardado no aparelho e que dá para mandar.
// Usa: $, A, falar, ir, perguntar (app.js). A lista de cada versão fica em DIAG_LISTAS.
// Para uma versão nova: acrescente a chave da versão; a tela usa a lista da versão instalada
// ou, se não houver, a mais nova que existir.
// Cada item: [texto, aviso]. O aviso diz o que já foi conferido e onde.
const DIAG_LISTAS = {
  '1.41': [
    ['Telas mais simples (novo)', [
      ['A tela inicial tem Consultar, Consulentes e baralhos e Perfil e ajustes. Atualizar e Voltar para a consulta ou tiragem em andamento só aparecem quando valem.', 'testado no navegador, sem TalkBack'],
      ['Consultar tem dois caminhos: Um oráculo agora (lista por grupo, sem ficha) e Consulta com consulente.', 'testado no navegador, sem TalkBack'],
      ['Nova consulta: Passo 1, escolher ou criar o consulente (pergunta e tema ficam recolhidos). Passo 2, grupos de oráculos recolhidos, cada um diz quantos marcou. Predefinições recolhidas.', 'testado no navegador; leitura dos grupos recolhíveis no TalkBack não testada'],
      ['Consulentes e baralhos reúne os consulentes, as tiragens guardadas e os baralhos. Perfil e ajustes reúne Perfil, Ajustes, celular como baralho, Diagnóstico e Como usar.', 'testado no navegador'],
      ['Na ficha do consulente e na consulta, um botão Arquivo abre a tela com duas perguntas (para quem é: para mim ou para entregar; formato: PDF ou texto) e os botões Guardar e Mandar. Texto só aparece em Para entregar e só se manda.', 'testado no navegador; PDF no aparelho não testado'],
      ['Praticar (estudo e quiz) saiu do app.', 'conferido no navegador']
    ]]
  ],
  '1.40': [
    ['Visual novo (novo)', [
      ['Nos menus (início, Oráculos por grupo, Biblioteca, Mais oráculos, Ajustes) cada botão mostra o título em cima e a descrição embaixo. O TalkBack deve ler o texto inteiro, como antes, uma vez só.', 'nomes falados conferidos no navegador; TalkBack não testado'],
      ['Um traço dourado aparece sob o título de cada tela. Em Aparência e artes há três ajustes novos: traço sob os títulos, menus com título e descrição em linhas separadas e espaço entre os itens (confortável ou compacto). O modo simples tira o traço.', 'testado no navegador'],
      ['Resultados de Cabala, Cálculos, I Ching, Mapa astral e Mais oráculos aparecem em blocos de leitura, um por frase.', 'testado no navegador']
    ]],
    ['Imagens novas (novo)', [
      ['A roda do Mapa astral tem o estilo da Sinastria: signos com símbolos, casas em números romanos, aspectos coloridos e tabela embaixo. Mandar e guardar a roda continuam.', 'testado no Chromium; na WebView do celular não testado'],
      ['Cabala: depois de cada resultado aparece o desenho da Árvore da Vida, com as esferas do resultado em destaque. Há botões para mandar e guardar o desenho.', 'testado no Chromium; na WebView do celular não testado'],
      ['A imagem do I Ching usa o fundo estrelado e as letras do app.', 'testado no Chromium']
    ]]
  ],
  '1.39': [
    ['Sinastria por temas (novo)', [
      ['Depois de Calcular a sinastria aparecem a capa, um resumo e sete cartões: Sintonia de comunicação, Química de romance, Segurança emocional, Compromisso (casas), Aspectos de suporte, Desafios e crescimento, Onde se opõem e se completam. Cada um tem um nível em palavras (sem porcentagem) e um botão "Detalhes".', 'testado no navegador, sem TalkBack'],
      ['O botão Detalhes abre e fecha o texto e o TalkBack diz "expandido" ou "recolhido". A lista antiga de contatos fica em "Todos os contatos, casas e mapa composto".', 'testado no navegador; fala no TalkBack não testada'],
      ['Sem a hora de nascimento de uma das pessoas, o cartão Compromisso avisa que faltam as casas.', 'testado no navegador']
    ]],
    ['Imagens e PDF da sinastria (novo)', [
      ['A capa (duas rodas ligadas, com Sol, Lua e Ascendente) e a roda dupla (pessoa 1 por dentro em dourado, pessoa 2 por fora em prata, casas em números romanos) mandam e guardam na galeria. Os símbolos dos signos aparecem como símbolos, não como emoji colorido.', 'testado no Chromium; na WebView do celular não testado'],
      ['"Gerar o PDF e guardar em Download" e "Gerar o PDF e mandar" montam um PDF de cerca de 7 folhas: capa, resumo, roda dupla, os temas e todos os contatos, com texto legível por leitor de tela.', 'PDF conferido em imagem e texto; abrir no celular não testado']
    ]]
  ],
  '1.38': [
    ['Tela inicial reorganizada (novo)', [
      ['A tela inicial tem poucos botões: Nova consulta, Tiragem rápida, Consulentes e arquivos, Oráculos por grupo, Biblioteca, Perfil, Ajustes e Como usar.', 'testado no navegador, sem TalkBack'],
      ['Oráculos por grupo abre as telas de sempre (I Ching, mapa, sinastria, cálculos, cabala, mais oráculos, praticar) sob títulos de grupo. Biblioteca traz tiragens guardadas, baralhos, computador como baralho e diagnóstico.', 'testado no navegador; títulos no TalkBack não testados']
    ]],
    ['Consulentes (novo)', [
      ['Quem já tinha nome nas tiragens aparece sozinho em Consulentes e arquivos, sem apagar nada.', 'testado no navegador com um histórico de exemplo'],
      ['Ficha com nome, nascimento, hora, cidade e anotações só suas. Salva sozinha ao digitar.', 'testado no navegador'],
      ['Apagar o consulente mantém as tiragens em Tiragens guardadas, sem ligação com a pessoa.', 'testado no navegador']
    ]],
    ['Consulta com vários oráculos (novo)', [
      ['Nova consulta: escolher o consulente ou criar um, pergunta, tema e marcar os oráculos por grupo. A fala diz quantos estão marcados.', 'testado no navegador; caixas de seleção no TalkBack não testadas'],
      ['Predefinições: guardar os oráculos marcados com um nome, usar de novo e apagar.', 'testado no navegador'],
      ['Mesa da consulta: lista dos oráculos marcados, com Abrir em cada um. No fim de cada oráculo, Guardar este resultado na consulta e Voltar à consulta.', 'testado no navegador'],
      ['Tiragem de cartas aberta pela consulta já vem com nome e pergunta, e fica ligada a ela. Voltar na mesa leva à consulta.', 'testado no navegador'],
      ['Consulente com nascimento: o mapa astral abre com a data e a hora preenchidas.', 'testado no navegador'],
      ['Encerrar a consulta volta ao início e some o botão de voltar à consulta.', 'testado no navegador']
    ]],
    ['Ações do resultado (novo)', [
      ['Em cada oráculo (I Ching, Cálculos, Mapa, Sinastria, Cabala, Oráculos rápidos, Mais oráculos), depois do resultado há o título Ações do resultado, com os botões sempre na mesma ordem: mandar o texto, mandar a imagem, guardar a imagem, e os extras.', 'testado no navegador; TalkBack não testado'],
      ['Não existe mais o botão Ouvir de novo. O resultado aparece em texto na tela e dá para percorrer com o TalkBack.', 'testado no navegador; TalkBack não testado']
    ]],
    ['Arquivo do consulente (novo)', [
      ['Cada resultado tem a caixa Entregar, desmarcada de início. Anotações são só suas até marcar.', 'testado no navegador'],
      ['Arquivo completo em PDF (guardar ou mandar), para você. Arquivo para entregar em PDF ou texto, só com o que está marcado. Vale para uma consulta e para a pessoa toda.', 'montagem do PDF testada no navegador; guardar e mandar no aparelho não testados'],
      ['O link ao vivo continua só nas tiragens de cartas, criado na mesa como antes. Os outros oráculos nunca vão ao vivo.', 'servidor da mesa não mudou']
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
      const marcar = document.createElement('button'); marcar.textContent = 'Marcar tudo desta área como funcionou';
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
