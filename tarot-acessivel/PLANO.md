# Ânima: plano de outros oráculos

Planejado em 13/12/2026. **Feitas no código, sem compilar: Fase 1 (runas), Fase 5 (cálculos, 14/12/2026) e Fase 6 (I Ching, versão inicial).** Só se executa uma fase quando a pessoa mandar ("pode fazer"). Build só com ordem de compilação.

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
- Bem depois: mapa astral e astrologia horária (precisam de efemérides).
- **Fase 7, mapa astral (começou em 14/12/2026):** 1 motor e testes (feito, `web/mapa-motor.js`); 2 tela e entrada de data, hora, lugar e fuso (feito no código: capitais, latitude e longitude, fuso e horário de verão pelo `Intl` do aparelho; GPS fica para depois, exige permissão no Java); 3 Ascendente e casas na tela (feito junto com a 2); 4 leitura falada (feito no código: textos próprios em `web/mapa-dados.js`, a pessoa revisa); 5 compartilhar e imagem da roda. Casas iguais; sem Quíron nem asteroides.

### Fase 6: I Ching (tela própria, não é baralho) (versão inicial FEITA no código em 13/12/2026, falta aparelho)
Implementação: `web/iching.js`, `web/iching-dados.js`. Textos próprios dos 64 hexagramas (a pessoa revisa); só avisa quais linhas mudam e fala o hexagrama resultante. **As 384 linhas individuais estão em `web/iching-linhas.js` (rascunho próprio de 14/12/2026, a pessoa revisa).** Consultas guardadas em `tarot.iching` (até 100), fora do histórico das tiragens.
- Três moedas: cara 3, coroa 2; soma 6 (yin mutante), 7 (yang fixo), 8 (yin fixo), 9 (yang mutante). Uma linha por toque ou sacudida, de baixo para cima; o app fala cada linha.
- Resultado falado: hexagrama (número e nome), texto, linhas mutantes, hexagrama resultante. Imagem de seis traços por código.
- Textos: Wilhelm tem direito autoral. Legge (1899) provável domínio público (confirmar a edição) ou rascunho próprio. Pergunta aberta: começar só com o texto do hexagrama ou já com as 384 linhas mutantes.

### Fase 7: recursos para todos os oráculos (depois de 2 ou 3 prontos)
Ordem sugerida: diário de consultas (ligar a `web/anotacoes.js`) e backup/importação, depois o resto.
- Diário de consultas, backup e importação, pesquisa nas consultas antigas, aviso de padrões repetidos.
- Pergunta guiada, tiragens salvas por tema (amor, trabalho, decisão, mês), leitura resumida em sequência com pausas, exportar consulta em texto e áudio.
- Significado combinado por vizinhas (runas, Lenormand), modo estudo (molde em `web/praticar.js`), tutorial falado de cada oráculo, glossário falado (odu, ættir, hexagrama).
- Som de ambiente por oráculo (desligável; sons pela skill `freesound`), roda do ano, fichas de cristais e ervas, mesa com duas pessoas tirando, perfil de oraculista com oráculo preferido (`web/anima.js`).
- Modo atendimento: fila de consulentes. Não abrir `atendimento-mago-celular` sem ordem.
- Outras: tiragem combinada (tarot, runa e hexagrama na mesma consulta), feng shui e Ba Gua (ferramenta de consulta, fora da lógica de baralho), sonhos.

### Fase 9: teste de temperamentos (ideia de 15/12/2026, nada feito; espera o arquivo de perguntas da pessoa)
Baseada num PDF de resultado que a pessoa mandou (Colérico, Melancólico, Fleumático, Sanguíneo; 65 questões, nota 1 a 5, máximos 80/80/85/80). A pessoa vai mandar um arquivo com as perguntas; sem ele, escrever 65 afirmações próprias.
- Tela `Temperamentos` (`web/temperamento.js`, `web/temperamento-dados.js`): uma pergunta por vez, notas 1 a 5 em botões que alternam, voltar e pular, progresso falado, respostas guardadas para continuar depois.
- Resultado: dominante e secundário, pontuação e percentual por temperamento, pontos fortes, desafios, comportamento, aviso de que não é diagnóstico. Textos para os 4 temperamentos e as 6 combinações. Ouvir, mandar texto, guardar (até 20, com data, para comparar).
- Opcional: ligar ao mapa astral pelos elementos (fogo colérico, terra melancólico, ar sanguíneo, água fleumático), sem dizer que um confirma o outro. Imagem e PDF reaproveitam `mais-comum.js`.
- A decidir: onde fica o botão (Mais oráculos ou tela inicial) e a divisão das questões (16/16/16/17 como no PDF ou 16 de cada).

### Fase 10: sinastria (FEITA no código em 15/12/2026, falta aparelho)
Tela `Sinastria` com dois mapas guardados: contatos, casas cruzadas, elementos, composto, roda dupla. Falta PDF, mapa de Davison, aspectos do composto e a revisão dos textos de `sinastria-dados.js`.

### Fase 8: búzios
Ver "Decidido".

## A confirmar (propostas ainda sem resposta)
- Bloqueio por senha ou digital nas consultas (recomendado antes do diário, porque guarda coisas íntimas).
- Modo discreto, gravar a leitura em áudio junto da consulta, compartilhar só uma carta, avaliar a leitura, anotações por consulente.
- Última leva: entrar na carta (meditação falada de 2 minutos), cartas de enredo para quem escreve, tiragem de decisão, tarô sim ou não, tiragem lunar, trabalho de sombra (cuidado com o tom), cartas dos mitos.
- Poesia de domínio público (confirmar autor por autor), provérbios, oráculo de perguntas, elementos, oráculo da respiração, tasseografia guiada, baralho espanhol de 40, cartas de cor.
- Não escolhidas: tiragem à escolha do consulente por link, sala de espera, perguntas frequentes, tiragem em duas partes, modo professora, cartas favoritas, textos em três tamanhos, oráculos em outras línguas.

## Fontes da pesquisa (13/12/2026)
- Apps com vários oráculos: Dvn8 (I Ching, runas, tarot), Divination Cards (tarot, Lenormand), Wisdom of the Oracle Cards.
- Runas: Wikipedia (Elder Futhark, bloco Unicode Runic), BabelStone (fonte Runic).
- I Ching: Wikibooks (método das 3 moedas), Wikipedia (I Ching divination).
- DOSVOX: nada achado sobre jogo de I Ching nele; jogos ficam no Jogavox.
