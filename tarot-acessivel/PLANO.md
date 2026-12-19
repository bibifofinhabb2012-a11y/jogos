# Ânima: plano de outros oráculos

Planejado em 13/12/2026. **Feitas no código, sem compilar: Fase 1 (runas), Fase 4 (Mais oráculos), Fase 5 (cálculos), Fase 6 (I Ching), Fase 7 (mapa astral) e Fase 8 (sinastria).** Numeração revista em 16/12/2026. Só se executa uma fase quando a pessoa mandar ("pode fazer"). Build só com ordem de compilação.

## Princípios
- Cada oráculo novo entra como **baralho embutido** sempre que der (molde do Lenormand, 36 cartas em `web/lenormand`). Herda embaralhar, tiragens, invertidas, mesa, link do consulente e imagem para mandar.
- **TalkBack lê só o texto** (nome e significado). Letra rúnica, hexagrama e símbolos são só visual. Testar no aparelho.
- Imagem das cartas **desenhada por código** (sem baixar arte, sem direito autoral).
- Marcar quais tiragens servem a cada baralho (o bloqueio do método europeu, só tarot, está perto da linha 540 de `web/app.js`).
- Textos: curtos, em pt-BR, escritos aqui e **revisados pela pessoa**. Não copiar livros com direito autoral.

## Decidido
- Runas: duas opções, **Elder Futhark (24)** e **Futhark Mais Novo (16)**. Runa em branco **desligada**.
- Rascunho dos significados das runas: **pronto em `RUNAS-RASCUNHO.md`** (13/12/2026), em dois estilos, aguardando revisão da pessoa.
- Recusados: voz por oraculista; consulta por voz.
- Búzios: **por último**, quando houver tempo, conduzido pela pessoa (ela sabe jogar). Tradição religiosa: significados e regras vêm dela; não inventar nem copiar de livro. Antes de codar, levantar como joga (16 búzios, odus, leitura).
- Dicionário de sonhos: só interpretação, **sem número nem animal de aposta**.

## Fases, em ordem

### Fase 1: runas (FEITA no código em 13/12/2026, falta aparelho)
Implementação: `web/runas.js`, `web/runas-dados.js` (gerado), `ferramentas/gerar_runas.py` (imagens com a fonte GNU FreeMono, não a BabelStone). Estilo do texto escolhido na tela Nova tiragem (curto, poético ou só o nome). Tiragens: Uma carta, Três cartas e Três Nornes (`nornes` em `web/dados.js`).
- Baralho embutido "Runas", imagem por código com fonte Runic (BabelStone).
- Tiragens: uma runa, três runas, Três Nornes (passado, presente, futuro).
- Invertidas já existem no app, mas **nove runas não invertem** (regra em `RUNAS-RASCUNHO.md`).
- Textos: dois estilos prontos em `RUNAS-RASCUNHO.md` (curto e poético). O app traz os dois e a pessoa escolhe em um ajuste ("estilo do texto das runas"). Falta ela revisar.

### Fase 2: oráculos pequenos e rápidos
- Ogham (20 letras das árvores), mesmo molde das runas.
- Sim ou não (moeda, com som próprio) e pêndulo (acelerômetro, `Sacudir.java`).
- Carta do dia: uma por dia, falada ao abrir. Lembrete diário opcional, fácil de desligar.

### Fase 3: baralhos embutidos novos
- Marselha (domínio público), cartas Sibila (52), Petit Etteilla, tarô cigano (36), cartomancia com baralho comum de 52.
- Tiragens: conferir se há Cruz Celta e Ferradura; Grand Tableau do Lenormand (36 cartas, leitura por casas); roda do ano em 12 casas.
- Biblioteca de baralhos prontos de domínio público, baixados num toque.

### Fase 4: oráculos de conjunto pequeno (molde das runas) (FEITA no código em 15/12/2026 como telas próprias em `Mais oráculos`: chakras, animais, afirmação, litomancia, livro das respostas, palavra, ossos, varetas e omikuji, com PDF por consulta, livreto e caderno; falta aparelho e a revisão dos textos)
- Litomancia (pedras com símbolos, conjunto autoral), animais de poder, astragalomancia (dados de osso), varetas chinesas (kau cim, 100 poemas), omikuji (sorte japonesa), cartas de afirmação, livro das respostas, oráculo por palavra, Árvore da Vida (10 sefirot), chakras (7 cartas).

### Fase 5: cálculos por data ou nome (sem sorteio) (FEITA no código em 14/12/2026, falta aparelho)
Implementação: `web/calculos.js` (lógica e tela `calculos`), `web/calculos-dados.js` (textos próprios, a pessoa revisa). Feitos: numerologia, Tzolkin (tradicional, GMT 584283), signo chinês (datas de 21/01 a 20/02 mostram os dois anos), biorritmo, gematria simples, oráculo do nome em runas (sem ogham, que é da Fase 2), dados oraculares (planeta, signo, casa), lua falada (aproximada, ±1 dia) e dicionário de sonhos (~65 símbolos). Fora: mapa astral e astrologia horária.
- Numerologia, Tzolkin maia, signo chinês e elemento, biorritmo, gematria, oráculo do nome (letras viram runas ou ogham), dados oraculares (aproveitar `web/dados.js`), calendário lunar falado, dicionário de sonhos.
- Astrologia horária (precisa de efemérides): sem data.
- Mapa astral e sinastria: ver Fase 7 e Fase 8.

### Fase 6: I Ching (tela própria, não é baralho) (versão inicial FEITA no código em 13/12/2026, falta aparelho)
Implementação: `web/iching.js`, `web/iching-dados.js`. Textos próprios dos 64 hexagramas (a pessoa revisa); só avisa quais linhas mudam e fala o hexagrama resultante. **As 384 linhas individuais estão em `web/iching-linhas.js` (rascunho próprio de 14/12/2026, a pessoa revisa).** Consultas guardadas em `tarot.iching` (até 100), fora do histórico das tiragens.
- Três moedas: cara 3, coroa 2; soma 6 (yin mutante), 7 (yang fixo), 8 (yin fixo), 9 (yang mutante). Uma linha por toque ou sacudida, de baixo para cima; o app fala cada linha.
- Resultado falado: hexagrama (número e nome), texto, linhas mutantes, hexagrama resultante. Imagem de seis traços por código.
- Textos: Wilhelm tem direito autoral. Legge (1899) provável domínio público (confirmar a edição) ou rascunho próprio. Pergunta aberta: começar só com o texto do hexagrama ou já com as 384 linhas mutantes.

### Fase 7: mapa astral (FEITA no código; 1.37 compilada, falta aparelho)
Motor `web/mapa-motor.js` (astronomy-engine, testes em `ferramentas/testar_mapa.js`, conferido com o Horos), tela `web/mapa.js`, textos próprios em `web/mapa-dados.js` (a pessoa revisa), roda em imagem `web/mapa-roda.js`.
- Casas de Placidus por padrão, com seletor (iguais, signo inteiro, Porfírio). Placidus cai para casas iguais acima de 66° de latitude.
- Extras: Nó Sul, Lilith média, Quíron, Ceres, Palas, Juno, Vesta (tabela do JPL em `web/mapa-asteroides.js`, erro até 0,005°), Parte da Fortuna e Vértice. Ficam fora dos aspectos e da leitura por signo.
- Entrada de data, hora, lugar e fuso (capitais; horário de verão pelo `Intl`). Mapas guardados em `tarot.mapas`. Roda em imagem para mandar e guardar.
- Falta: GPS (exige permissão no Java), aspectos aos extras se a pessoa quiser, revisão dos textos.

### Fase 8: sinastria (FEITA no código em 15/12/2026, falta aparelho)
Tela `Sinastria` com dois mapas guardados: contatos, casas cruzadas, elementos, composto, roda dupla. Falta PDF, mapa de Davison, aspectos do composto e a revisão dos textos de `sinastria-dados.js`.

### Fase 9: recursos para todos os oráculos (depois de 2 ou 3 prontos)
Ordem sugerida: bloqueio (9a), diário de consultas (9b), backup e importação (9c), depois o resto. Detalhe abaixo.
- Diário de consultas, backup e importação, pesquisa nas consultas antigas, aviso de padrões repetidos.
- Pergunta guiada, tiragens salvas por tema (amor, trabalho, decisão, mês), leitura resumida em sequência com pausas, exportar consulta em texto e áudio.
- Significado combinado por vizinhas (runas, Lenormand), ~~modo estudo~~ (removido na 1.41), tutorial falado de cada oráculo, glossário falado (odu, ættir, hexagrama).
- Som de ambiente por oráculo (desligável; sons pela skill `freesound`), roda do ano, fichas de cristais e ervas, mesa com duas pessoas tirando, perfil de oraculista com oráculo preferido (`web/anima.js`).
- Modo atendimento: fila de consulentes. Não abrir `atendimento-mago-celular` sem ordem.
- Outras: tiragem combinada (tarot, runa e hexagrama na mesma consulta), feng shui e Ba Gua (ferramenta de consulta, fora da lógica de baralho), sonhos.

#### Diário de consultas, detalhado (planejado em 16/12/2026, nada feito)
**O que já existe:** cada tiragem guardada fica em `tarot.historico` (`guardar`/`guardado`, por perfil: chave `tarot.historico@id`), com `data`, `tiragem`, `cartas`, `cliente`, `link` e `notas`. A anotação é editada na mesa (`web/anotacoes.js`, salva em 800 ms ou ao sair). A tela `historico` é só uma lista de botões, sem busca. Já há lembrete de cópia a cada 30 dias, cópia de perfil (`copiaFazer`, `exportarPerfil`) e `Apagar todas`.
**9a. Bloqueio (FEITO no código em 19/12/2026, versão 1.50 preparada; falta aparelho e TalkBack. Escolhas: senha de 4 a 8 dígitos e digital/rosto/PIN opcional, modo atendimento, telas protegidas = Tiragens guardadas, Consulentes, consulente e arquivo):** (texto original abaixo)
- Opções nos Ajustes: sem bloqueio (padrão), senha numérica de 4 a 8 dígitos, ou digital/rosto do aparelho com a senha como reserva.
- Protege só o diário (lista, mesa em modo leitura, anotações, cópia de perfil). Não trava o sorteio nem os outros oráculos. Por perfil.
- Senha: guardada só como hash com sal (PBKDF2 no Java, `Cofre.java` novo), nunca em texto. Digital: `BiometricPrompt` com `DEVICE_CREDENTIAL` como alternativa, chamado por uma função nova da ponte, `autenticar()`, com resposta por retorno em JS (`window.autenticou(ok, motivo)`).
- Esqueci a senha: não há recuperação, e a tela diz isso antes de ligar. Opção `Apagar o diário e remover o bloqueio`, com confirmação.
- Tentativas: 5 erradas seguidas, espera de 30 segundos e depois dobrando. Falar o tempo restante.
- Reabre o bloqueio ao sair do app ou depois de 2 minutos em segundo plano.
- TalkBack: campo de senha com rótulo, sem dica visual de dígitos; falar "senha errada, tentativa 2 de 5"; foco vai para o campo ao abrir; o prompt do sistema já é acessível.
- Texto do diário continua no `localStorage` sem cifra (o bloqueio é de acesso, não de criptografia). Dizer isso na tela de ajuda. Cifrar com chave do Android Keystore só se a pessoa pedir.
**9b. Diário:**
- A tela `Histórico` vira `Diário de consultas`, mantendo as chaves e o formato (nada migra, versões antigas continuam lendo).
- Campos novos em cada item, todos opcionais: `tema` (amor, trabalho, decisão, mês, outro), `pergunta`, `humor` antes e depois (1 a 5), `marcada` (favorita), `acompanhamento` (texto e data para voltar a olhar).
- Busca por texto (cliente, pergunta, anotação, nome de carta) e filtro por oráculo, tema, período e marcadas. Campo de busca com rótulo; resultado falado como "3 consultas encontradas".
- Ordem: mais recentes primeiro, com opção de agrupar por mês. Cada botão fala data, oráculo, cliente e se tem anotação.
- Padrões repetidos: carta, runa ou hexagrama que mais voltou nos últimos 30, 90 dias ou no ano, falado em frase curta. Sem interpretar, só contar.
- Acompanhamento: ao abrir o app, fala quantos retornos estão vencidos (sem notificação do sistema nesta etapa).
- Exportar uma consulta em texto, imagem ou áudio reaproveita `mandarTexto`, `mandarImagem` e a fala.
**9c. Backup e importação (FEITO no código em 19/12/2026 como Cópia só do diário, 1.50 preparada; ficou de fora: materiais e ajustes no arquivo, cifrar com a senha):**
- Um arquivo `.json` com versão, data, perfil, consultas, materiais e ajustes, pelo `exportarPerfil`/`importarPerfil` que já existem; botão novo `Cópia só do diário`.
- Importar: mostra quantas consultas entram, quantas já existem (mesmo `id`) e pergunta `Juntar` ou `Substituir`. Juntar nunca apaga; ao repetir, não duplica.
- Antes de substituir, o app guarda uma cópia automática do estado atual e avisa onde está.
- Aviso por som e fala no fim, com o motivo se falhar (arquivo inválido, versão mais nova, sem espaço).
- Cópia de um diário bloqueado exige desbloquear antes. O arquivo sai em texto simples; avisar a pessoa e oferecer protegê-lo com a senha do diário (cifra AES-GCM por `SubtleCrypto`) numa etapa posterior.
**Etapas e testes:** 9a, 9b e 9c são versões separadas. Testes em Node (junção sem duplicar, busca, contagem de padrões) e Playwright (telas e fala). Não dá para testar no computador: `BiometricPrompt`, segundo plano e arquivos reais; isso fica para o aparelho com TalkBack e volta em relatório (`diag`).
**Riscos:** perder o diário por reinstalação (por isso 9c vem junto, e o lembrete de cópia fica mais firme); senha esquecida; o bloqueio travar a pessoa fora do próprio diário em atendimento (por isso protege só o diário e tem modo "desbloqueado até fechar o app").

### Fase 10: teste de temperamentos (ideia de 15/12/2026, nada feito; espera o arquivo de perguntas da pessoa)
Baseada num PDF de resultado que a pessoa mandou (Colérico, Melancólico, Fleumático, Sanguíneo; 65 questões, nota 1 a 5, máximos 80/80/85/80). A pessoa vai mandar um arquivo com as perguntas; sem ele, escrever 65 afirmações próprias.
- Tela `Temperamentos` (`web/temperamento.js`, `web/temperamento-dados.js`): uma pergunta por vez, notas 1 a 5 em botões que alternam, voltar e pular, progresso falado, respostas guardadas para continuar depois.
- Resultado: dominante e secundário, pontuação e percentual por temperamento, pontos fortes, desafios, comportamento, aviso de que não é diagnóstico. Textos para os 4 temperamentos e as 6 combinações. Ouvir, mandar texto, guardar (até 20, com data, para comparar).
- Opcional: ligar ao mapa astral pelos elementos (fogo colérico, terra melancólico, ar sanguíneo, água fleumático), sem dizer que um confirma o outro. Imagem e PDF reaproveitam `mais-comum.js`.
- A decidir: onde fica o botão (Mais oráculos ou tela inicial) e a divisão das questões (16/16/16/17 como no PDF ou 16 de cada).

### Fase 11: búzios (por último, conduzido pela pessoa)
Ver "Decidido".

### Fase 12: consulentes e tela inicial por grupos (FEITA no código em 16/12/2026, versão 1.38 preparada, falta aparelho)
Início enxuto, consulentes com ficha, consulta com vários oráculos marcados por grupo, predefinições, arquivo completo e arquivo para entregar. Detalhe em `HISTORICO.md`, seção "Versão 1.38". A Fase 9 (diário) passa a ser a visão por consulente: busca, padrões e acompanhamento dentro da ficha. O bloqueio (9a) deve proteger também Consulentes e arquivos.
Falta: link ao vivo por consulta (exige mudar o servidor `mesa/` e a página do consulente; hoje só cartas vão ao vivo), arquivo com imagens das tiragens, abrir o consulente a partir do mapa guardado, revisar os textos.

### Fase 13: sons por oráculo (FEITA no código em 16/12/2026, na versão 1.38, falta aparelho e ouvido)
S1 módulo e ajustes, S2 arquivo opcional, S3 ambiente por oráculo com pausa, S4 meu som por oráculo. Tudo sintetizado pelo app.
FEITO em 16/12/2026: dados (2) e ossos (2) gravados, CC0, em `web/sons/oraculos/` (dados.mp3, dados-2.mp3, ossos.mp3, ossos-2.mp3; variações nome-2 a nome-4 são sorteadas). Moedas de bronze e varetas de bambu de 1 s não achados em CC0: seguem sintetizados (opção: refinar a síntese de moeda de bronze). Créditos em Como usar. O app já usa, se existirem, `web/sons/oraculos/moedas.mp3`, `dados.mp3`, `ossos.mp3`, `varetas.mp3` e `pedras.mp3` (síntese de reserva). Busca feita em 16/12/2026 na branch `sons-candidatos` (grupos moedas-bronze, dados, ossos, varetas, pedras2). Falta: a pessoa ouvir e escolher, e registrar autor e licença nos créditos.
Falta também: ajustar volumes e receitas depois de ouvir; ambiente gravado de verdade; ambiente por consulta (hoje é por oráculo).

## A confirmar (propostas ainda sem resposta)
- Bloqueio por senha ou digital nas consultas: detalhado na Fase 9 (9a), falta a pessoa confirmar as opções.
- Modo discreto, gravar a leitura em áudio junto da consulta, compartilhar só uma carta, avaliar a leitura, anotações por consulente.
- Última leva: entrar na carta (meditação falada de 2 minutos), cartas de enredo para quem escreve, tiragem de decisão, tarô sim ou não, tiragem lunar, trabalho de sombra (cuidado com o tom), cartas dos mitos.
- Poesia de domínio público (confirmar autor por autor), provérbios, oráculo de perguntas, elementos, oráculo da respiração, tasseografia guiada, baralho espanhol de 40, cartas de cor.
- Não escolhidas: tiragem à escolha do consulente por link, sala de espera, perguntas frequentes, tiragem em duas partes, modo professora, cartas favoritas, textos em três tamanhos, oráculos em outras línguas.

## Fontes da pesquisa (13/12/2026)
- Apps com vários oráculos: Dvn8 (I Ching, runas, tarot), Divination Cards (tarot, Lenormand), Wisdom of the Oracle Cards.
- Runas: Wikipedia (Elder Futhark, bloco Unicode Runic), BabelStone (fonte Runic).
- I Ching: Wikibooks (método das 3 moedas), Wikipedia (I Ching divination).
- DOSVOX: nada achado sobre jogo de I Ching nele; jogos ficam no Jogavox.
