# Lançador Acessível: anotações

## Resumo (memória rápida)
- **O que é:** tela inicial (launcher) do Android para quem usa TalkBack: telas, pastas, docas, mover/pegar/soltar pelas ações do leitor; assistente Ágata (várias IAs, conversa, resumo), Ajudante (serviço de acessibilidade), e integração funda com o Shizuku (central de controle, poder de dev, pausa nos apps de banco, autoliberar permissões).
- **Tecnologia:** **Java puro, sem WebView** (as ações do TalkBack precisam de views nativas); a única biblioteca é a do Shizuku. Código em `lancador/app/src/main/java/br/lancador/app/`.
- **Versão atual:** 2.28. APK no fluxo `lancador-apk.yml` (`lancador-apk`), assinado por `VOZ_FRASE`; link direto em `downloads/lancador.apk`. Usa-se no Poco X7 Pro (HyperOS, Android 15).
- **Convenções entre apps:** `../CONVENCOES.md` (aparência e barras do sistema nasceram aqui, em `Visual.aplicarBarras`).

Lançador (tela inicial) para Android feito para quem usa TalkBack: telas com apps e pastas, tudo organizável só com as ações do leitor de tela. Pedido: mover, soltar, reorganizar, criar pastas e pôr itens nelas, várias telas, pegar um item de um lugar e pôr em outro com ações do TalkBack. A pessoa usa no Poco X7 Pro (HyperOS, Android 15) como tela inicial do dia a dia, desde as primeiras versões.

## Histórico por versão

O que mudou em cada versão está em `lancador/HISTORICO.md` (fora deste arquivo, para economizar contexto). Não leia inteiro: ache a versão ou o assunto com `grep -n '^## ' lancador/HISTORICO.md` e leia só essa seção (`offset` e `limit`). Os fatos de hoje estão neste arquivo e no Resumo; o histórico só explica o porquê.

## Como funciona

- Java puro do Android, sem XML de tela (tudo montado em código); a única biblioteca é a do Shizuku: `MainActivity` (telas, pastas, Todos os apps, ações), `Dados` (o que fica guardado), `Apps` (apps instalados pelo `LauncherApps`, com aviso de instalar e remover).
- Nativo e não WebView de propósito: as ações próprias do TalkBack (`AccessibilityNodeInfo.AccessibilityAction`) só existem em views nativas. No TalkBack, aparecem ao deslizar para cima ou para baixo (ações) ou no menu de ações; tocar duas vezes e segurar (`ACTION_LONG_CLICK`) abre a lista em diálogo.
- Guardado em `files/telas.json`: `{colunas, tamanho, novosNaTela, mostrarNomes, formaIcone, tamDoca (4 a 11), doca: [a doca em uso, 11 comps, "" = vazio], docas: [[11 comps], ...], nomesDocas, docaAtual, telas: [{nome, itens: [{tipo: app, comp} | {tipo: pasta, nome, apps: [...]}]}], conhecidos}`. `comp` = componente `pacote/atividade` (desde a 2.7, app do perfil de trabalho termina com `#número do perfil`). Pasta não entra em pasta. Cada mudança guarda antes uma cópia para "Desfazer a última mudança" (até 30, só na memória).
- Primeira vez (desde a 1.1): uma tela vazia; a pessoa monta. App instalado só vai para a última tela se ligar a opção (`novosNaTela`, padrão falso desde a 1.1). App removido some de todo lugar, doca incluída (pasta vazia some). Quem veio da 1.0 (telas cheias) recebe uma pergunta, uma vez (`ajustes`/`perguntouEsvaziar`): esvaziar as telas ou manter. As Configurações também têm "Esvaziar todas as telas". `conhecidos` é a lista de apps já vistos; só se limpa com a lista de apps carregada.

## Montar as telas e a doca (1.1)

- Tela vazia mostra o botão "Inserir apps nesta tela" (também nas ações do título): abre Todos os apps no modo marcar (`modoGaveta` 1). Tocar marca e desmarca ("✓" e borda amarela; o leitor ouve "Marcado. N marcados."); a ordem de marcar é a ordem na tela. "Inserir N marcados" pergunta: fim de qualquer tela, tela nova, ou pasta nova na tela atual. App que já estava em outro lugar muda de lugar.
- Todos os apps normal também tem o botão "Marcar vários para inserir".
- Doca: lugares fixos embaixo, em todas as telas (some em pasta e em Todos os apps). Desde a 2.4 de 4 a 11 lugares (rola de lado com mais de 6) e grupo com título "Doca" para o TalkBack; desde a 2.6 várias docas com nome (veja as novidades). Lugar vazio: "+", tocar abre Todos os apps no modo escolher (`modoGaveta` 2). Ações: trocar o app, mover para a esquerda ou a direita, tirar da doca, informações. Item de tela e de Todos os apps tem "Inserir na doca" (primeiro lugar vazio; cheia, pergunta qual trocar). O mesmo app pode estar na doca e numa tela. Desfazer cobre a doca.
- Textos: "Inserir" no lugar de "Pôr" (pedido de quem usa).

## Visual e papel de parede (1.2)

- Papel de parede (Configurações, Aparência): `menuPapel`. "Papéis de parede do HyperOS" abre a tela de SET_WALLPAPER do `com.android.thememanager` (ou do `com.miui.miwallpaper`; senão o Temas do começo; senão a lista do Android). Os dois pacotes e a ação estão em `<queries>`. Não dá para copiar os papéis do lançador antigo: o Lançador já mostra o papel do sistema (tema Wallpaper), e a coleção fica no Temas.
- `conferirPapel` (onResume) compara `WallpaperManager.getWallpaperId(FLAG_SYSTEM)` com `ajustes`/`papelId`: mudou, esquece `papelDesc` e avisa. Quando o próprio Lançador põe o papel, guarda o id novo (não avisa).
- Descrever o papel escolhido em outro app: `getDrawable()` no Android 13+ só funciona com MANAGE_EXTERNAL_STORAGE (Acesso a todos os arquivos). Está no manifesto e só é pedido em "Ouvir a descrição", com explicação. Sem ela, fica a opção de escolher a foto pelo Lançador.
- Formato dos ícones (`Dados.formaIcone`: 0 original, 1 redondo, 2 quadrado arredondado, padrão 2): `iconeDe` recorta AdaptiveIconDrawable (camadas com 1/4 de sobra de cada lado) ou põe o ícone antigo sobre fundo claro. Cache `cacheIcones`, limpo no onResume e ao trocar o formato. A pasta segue o formato (círculo com os 4 ícones mais para dentro).
- Ponto amarelo de "novo" (e ", novo" na descrição): instalado há até 3 dias, depois de `ajustes`/`desde` (primeira vez que a 1.2 rodou), e ainda não aberto pelo Lançador (`ajustes`/`abertos`, marcado em `abrirApp`).
- Animações (só com `ValueAnimator.areAnimatorsEnabled()`, então somem com Remover animações): troca de tela deslizando, pasta crescendo do ícone, Todos os apps subindo, e `pular` no item que recebe o foco depois de mover, soltar, fechar a pasta ou mexer na doca. Nada muda o foco do leitor.
- onResume agora sempre redesenha (ícones e pontos de novo).

## Ações de cada item (TalkBack)

- 2.29 (em código): **Editar esta tela** (`editando`, ação do título; `casas()` vale também com um item pego): cada item da tela diz "Linha L, coluna C: nome" e há uma casa vazia no fim (`vistaVazia`). Tocar num item pega (editando); com um item pego, tocar noutro chama `soltarNaCasa` (o pego fica na casa do alvo; os outros andam). Ações novas: Soltar aqui, Trocar de lugar com este (`trocar`, só entre itens de telas), Fixar neste lugar e Soltar a fixação. A lista continua sem buracos; `Item.fixo` guarda a casa (posição na lista) e `Dados.arrumarFixos()` (chamado em `salvar` e `desenhar`) põe os fixos nas casas e os outros em volta; sem itens bastantes, o fixo fica no fim. Item fixo não aceita ações de mover (`eMovimento`) nem soltar em cima. Fora da edição não há casas vazias.

- Parado: Mover (pegar); Mover uma casa para trás / para a frente; uma linha para cima / para baixo (pelas colunas); para o começo / o fim; para outra tela (ou tela nova); Pôr numa pasta (pasta existente ou nova); Tirar da pasta; Renomear e Desfazer a pasta; Tirar da tela; Informações do app; Desinstalar.
- Com um item pego (`pegado`): nos outros itens, Soltar antes deste, Soltar depois deste, Juntar com este numa pasta nova (ou Pôr dentro desta pasta), Abrir a pasta para escolher o lugar, Cancelar. Toque duplo num item com algo pego abre essas opções. O título da tela tem Próxima tela, Tela anterior, Soltar no fim e Cancelar; a barra laranja de cima também tem Soltar aqui e Cancelar. Dá para trocar de tela e abrir pastas segurando o item. Voltar cancela.
- Pasta em cima de pasta: os apps passam para a outra. Pasta em cima de app: o app entra na pasta, que fica no lugar dele.
- Depois de mexer, o foco do TalkBack volta para o item; mudanças de tela ou de pasta são anunciadas. A posição ("3 de 12") só é dita movendo um item ou com a opção ligada (2.4). Desde a 2.7 também há as ações padrão do Android 14 (Arrastar, Soltar, Cancelar o arrasto), ligadas ao mesmo pegar e soltar.
- Todos os apps: lista com busca (sem acento), cada app diz onde está e tem Pôr no fim da tela atual, Pegar e escolher o lugar, Pôr em outra tela, Pôr numa pasta, Ir até ele, Informações, Desinstalar.

## Quem enxerga

- Papel de parede do sistema ao fundo (tema Wallpaper), textos com sombra, barras escuras translúcidas.
- Segurar e arrastar (`startDragAndDrop`, só com o TalkBack desligado): soltar no meio de um item junta (pasta), a 30% da borda fica antes ou depois; parado 0,65 s sobre Tela anterior / Próxima tela troca de tela; dentro da pasta, parado sobre Fechar a pasta leva para a tela. Soltar fora de item cancela; na área vazia, vai para o fim.
- Deslizar para os lados troca de tela (`Raiz.onInterceptTouchEvent`; com TalkBack, o deslizar de dois dedos chega como toque).

## Visual

- Relógio grande e data (`TextClock`, o leitor lê a hora), barra de atalhos (Procurar, Central, Chegou, Arquivos; grupo "Atalhos"), título da tela com pontos (● ○ ○, escondidos do leitor), ícones com sombra sobre o papel de parede, doca de vidro, efeito de vidro nos cartões e botões (1.9.1), cores que seguem o papel de parede (2.2), contorno colorido no foco, troca de tela com deslize, pastas com ícone de vidro e 4 miniaturas, aviso visível num balão.
- Desde a 1.4 não há barra de botões fixa (padrão): gestos de dois dedos e as ações do título fazem tudo; quem quiser liga os botões em Configurações, Gestos e botões.

## Leitores de tela

- TalkBack e Jieshuo (解说): `leitorLigado()` = exploração por toque ligada ou qualquer serviço de acessibilidade com retorno falado. Com leitor, segurar abre o menu de ações (tudo o que as ações fazem também está nesse menu, para leitores que mostram menos as ações próprias); sem leitor, segurar arrasta.

## IA (chave da pessoa; desde a 2.2 Gemini, Groq, Claude, GPT e Grok)

- `IA.java`: `generateContent` como no Linear Video; chave e modelo nas preferências "ia" (nunca no repositório). Modelos: gemini-4-hydrogen (padrão), gemini-3.5-flash-lite, gemini-3.8-flash.
- Antes da 2.2 havia um botão IA na barra de baixo; hoje isso fica na Ágata (ações do título e Configurações, IA e assistente): descrever foto da galeria, tirar foto e descrever (câmera grava em `cache/foto.jpg` pelo provedor `Arquivos`, sem AndroidX), ler o texto de uma foto, perguntar escrevendo ou falando (`RecognizerIntent` pt-BR), abrir o assistente do celular (`ACTION_VOICE_COMMAND`/`ACTION_ASSIST`), abrir o Google Lens, papel de parede (escolher foto, pôr na tela inicial ou também na de bloqueio por `WallpaperManager.setStream`, e a IA descreve; a descrição fica guardada em "ajustes"/papelDesc), chave e modelo.
- `Respostas.java`: janela "Pensando…", depois o texto (selecionável, o foco do leitor vai para ele), Copiar, Perguntar mais (mesma imagem, com a conversa) e Fechar.
- `DescreverActivity` (tema transparente): Compartilhar uma imagem → "Descrever com o Lançador"; um texto → "Explicar com o Lançador".
- Descrever a tela de qualquer app (o "circular para pesquisar" falado): bloco `BlocoDescrever` nos ajustes rápidos (Android 13+: "Pôr o bloco agora" pede ao sistema com `requestAddTileService`). Abre `DescreverActivity` (transparente), que pede a captura (`MediaProjection`; no Android 14+ com `createConfigForDefaultDisplay`, tela inteira), e `CapturaServico` (primeiro plano, tipo mediaProjection) tira uma foto a meia resolução 0,9 s depois e para. A foto vai para a IA.
- O HyperAI da Xiaomi e o Circular para pesquisar do Google não têm API para outros apps: não há como usar a IA deles. O papel de parede atual só pode ser lido em Android antigo (nas versões novas o sistema não deixa); por isso a descrição vem do papel escolhido pelo próprio lançador.

- Erro 503 (Gemini sobrecarregado; apareceu na 1.0 com a mesma chave que funciona no Ânima e no Linear): desde a 1.1 `IA.gemini` tenta de novo (3 vezes no modelo escolhido, esperando 1,5 e 4 s) e depois os outros modelos da lista (2 vezes cada). 429 e 404 pulam direto para o próximo modelo. A mensagem final diz que é do lado da Google, não da chave.

## Atualização automática

- `Atualizar.java` igual ao do Linear Video 2.7 (json `downloads/lancador.json`, `apk`/`proximo` mudáveis por `lancador/atualizacao.json`, sha256, assinatura, `PackageInstaller` sem pergunta depois da primeira vez no Android 12+), com respostas para a tela nativa (`Atualizar.Ouvinte`).
- Configurações, Atualizações: sozinho (padrão: procura a cada 20 h ao voltar ao lançador, baixa no Wi-Fi e instala 15 s depois com o lançador parado na tela, sem nada pego nem pasta, lista ou janela aberta), só avisar, não procurar. Quando precisa de um toque, aparece no começo da tela "Atualizar o Lançador para a versão X". Depois de atualizar, o Android abre o lançador de novo (é a tela inicial) e ele fala as novidades (`novidades.txt`).

## Poco X7 Pro / Android 15

- targetSdk 35: no Android 15 o app desenha até as bordas; a raiz recebe barras + recorte da câmera + teclado como espaço interno (só `SDK_INT >= 35`).
- Para virar a tela inicial: Configurações, "Tornar este o lançador do celular" (`Settings.ACTION_HOME_SETTINGS`). No HyperOS: Configurações, Apps, Apps padrão, Tela inicial (o nome pode variar).
- O HyperOS às vezes limita gestos de navegação em tela cheia com lançadores de terceiros (animação de voltar ao início, recentes). Conferir no aparelho.

## O que ainda falta conferir no aparelho

- O Lançador é usado no dia a dia no Poco; o que segue é o que ainda não teve retorno.
- 1.3: Shizuku no HyperOS (comandos `svc` e `cmd`), lanterna, brilho, Não perturbe, números do WhatsApp, Responder pelo O que chegou, pacote de ícones, servidor no Wi-Fi (o HyperOS pode pausar o serviço).
- 1.7: atendimento com o WhatsApp de verdade (resposta pela notificação, id `conversation_contact_name`).
- 2.4: se o TalkBack do HyperOS fala o título dos grupos (Doca, Atalhos, Widgets) e o nome da pasta ao abrir antes de ir ao primeiro app.
- 2.5: se o toque dos seis dedos passa direto com o TalkBack (`setTouchExplorationPassthroughRegion` pelo Ajudante).
- 2.7: perfil de trabalho (o Poco precisa ter um; pausar só funciona sendo a tela inicial padrão), Arrastar e Soltar no menu do TalkBack, o interruptor do ponto de acesso no HyperOS (a página e o texto do interruptor podem mudar), áudio salvo com a voz escolhida.
- 2.8: pausa do Ajudante no Nubank e outros bancos (com o Shizuku pronto): se o banco deixa de bloquear, se o Ajudante volta sozinho ao sair, e se o `dumpsys activity activities` do HyperOS entrega o pacote da frente.
- 2.8: liberar as permissões sozinho pelo Shizuku ao abrir (se o `pm grant`/`appops`/`cmd` do HyperOS aceitam todos; alguns OEM barram um ou outro appop mesmo pelo shell).

## Publicar

- Fluxo `lancador-apk.yml` (item `lancador-apk`), assinatura fixa pelo segredo `VOZ_FRASE` (script com o sal próprio `lancador-assinatura-1`). Impressão digital SHA-256 do certificado, fixada no passo "Pôr o APK em downloads/" desde a 1.0: `bdf2ecfe43b1f669d40ef5b61f6dfbc5f40ce91481196383f2042a447012f3ba`.
- APK em `downloads/lancador.apk` e `downloads/lancador.json` (versão, tamanho, sha256, novidades de `novidades.txt`).

## Ideias para depois

- Ficam no `CADERNO.md` (seção Lançador). As técnicas antigas daqui (perfil de trabalho, arrastar do Android 14, ponto de acesso, resposta em áudio, busca nas pastas pelo computador) entraram na 2.7.
