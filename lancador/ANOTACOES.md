# Lançador Acessível: anotações

Lançador (tela inicial) para Android feito para quem usa TalkBack: telas com apps e pastas, tudo organizável só com as ações do leitor de tela. Pedido: mover, soltar, reorganizar, criar pastas e pôr itens nelas, várias telas, pegar um item de um lugar e pôr em outro com ações do TalkBack. Testar no Poco X7 Pro (HyperOS, Android 15).

## Como funciona

- Java puro do Android, sem bibliotecas e sem XML de tela (tudo montado em código): `MainActivity` (telas, pastas, Todos os apps, ações), `Dados` (o que fica guardado), `Apps` (apps instalados pelo `LauncherApps`, com aviso de instalar e remover).
- Nativo e não WebView de propósito: as ações próprias do TalkBack (`AccessibilityNodeInfo.AccessibilityAction`) só existem em views nativas. No TalkBack, aparecem ao deslizar para cima ou para baixo (ações) ou no menu de ações; tocar duas vezes e segurar (`ACTION_LONG_CLICK`) abre a lista em diálogo.
- Guardado em `files/telas.json`: `{colunas, tamanho, novosNaTela, mostrarNomes, doca: [5 comps, "" = vazio], telas: [{nome, itens: [{tipo: app, comp} | {tipo: pasta, nome, apps: [...]}]}], conhecidos}`. `comp` = componente `pacote/atividade`. Pasta não entra em pasta. Cada mudança guarda antes uma cópia para "Desfazer a última mudança" (até 30, só na memória).
- Primeira vez (desde a 1.1): uma tela vazia; a pessoa monta. App instalado só vai para a última tela se ligar a opção (`novosNaTela`, padrão falso desde a 1.1). App removido some de todo lugar, doca incluída (pasta vazia some). Quem veio da 1.0 (telas cheias) recebe uma pergunta, uma vez (`ajustes`/`perguntouEsvaziar`): esvaziar as telas ou manter. Opções também tem "Esvaziar todas as telas". `conhecidos` é a lista de apps já vistos; só se limpa com a lista de apps carregada.

## Montar as telas e a doca (1.1)

- Tela vazia mostra o botão "Inserir apps nesta tela" (também em Opções): abre Todos os apps no modo marcar (`modoGaveta` 1). Tocar marca e desmarca ("✓" e borda amarela; o leitor ouve "Marcado. N marcados."); a ordem de marcar é a ordem na tela. "Inserir N marcados" pergunta: fim de qualquer tela, tela nova, ou pasta nova na tela atual. App que já estava em outro lugar muda de lugar.
- Todos os apps normal também tem o botão "Marcar vários para inserir".
- Doca: 5 lugares fixos acima da barra de baixo, em todas as telas (some em pasta e em Todos os apps). Lugar vazio: "+", tocar abre Todos os apps no modo escolher (`modoGaveta` 2). Ações: trocar o app, mover para a esquerda ou a direita, tirar da doca, informações. Item de tela e de Todos os apps tem "Inserir na doca" (primeiro lugar vazio; cheia, pergunta qual trocar). O mesmo app pode estar na doca e numa tela. Desfazer cobre a doca.
- Textos: "Inserir" no lugar de "Pôr" (pedido de quem usa).

## Visual e papel de parede (1.2)

- Papel de parede (Opções e IA): `menuPapel`. "Papéis de parede do HyperOS" abre a tela de SET_WALLPAPER do `com.android.thememanager` (ou do `com.miui.miwallpaper`; senão o Temas do começo; senão a lista do Android). Os dois pacotes e a ação estão em `<queries>`. Não dá para copiar os papéis do lançador antigo: o Lançador já mostra o papel do sistema (tema Wallpaper), e a coleção fica no Temas.
- `conferirPapel` (onResume) compara `WallpaperManager.getWallpaperId(FLAG_SYSTEM)` com `ajustes`/`papelId`: mudou, esquece `papelDesc` e avisa. Quando o próprio Lançador põe o papel, guarda o id novo (não avisa).
- Descrever o papel escolhido em outro app: `getDrawable()` no Android 13+ só funciona com MANAGE_EXTERNAL_STORAGE (Acesso a todos os arquivos). Está no manifesto e só é pedido em "Ouvir a descrição", com explicação. Sem ela, fica a opção de escolher a foto pelo Lançador.
- Formato dos ícones (`Dados.formaIcone`: 0 original, 1 redondo, 2 quadrado arredondado, padrão 2): `iconeDe` recorta AdaptiveIconDrawable (camadas com 1/4 de sobra de cada lado) ou põe o ícone antigo sobre fundo claro. Cache `cacheIcones`, limpo no onResume e ao trocar o formato. A pasta segue o formato (círculo com os 4 ícones mais para dentro).
- Ponto amarelo de "novo" (e ", novo" na descrição): instalado há até 3 dias, depois de `ajustes`/`desde` (primeira vez que a 1.2 rodou), e ainda não aberto pelo Lançador (`ajustes`/`abertos`, marcado em `abrirApp`).
- Animações (só com `ValueAnimator.areAnimatorsEnabled()`, então somem com Remover animações): troca de tela deslizando, pasta crescendo do ícone, Todos os apps subindo, e `pular` no item que recebe o foco depois de mover, soltar, fechar a pasta ou mexer na doca. Nada muda o foco do leitor.
- onResume agora sempre redesenha (ícones e pontos de novo).

## Ações de cada item (TalkBack)

- Parado: Mover (pegar); Mover uma casa para trás / para a frente; uma linha para cima / para baixo (pelas colunas); para o começo / o fim; para outra tela (ou tela nova); Pôr numa pasta (pasta existente ou nova); Tirar da pasta; Renomear e Desfazer a pasta; Tirar da tela; Informações do app; Desinstalar.
- Com um item pego (`pegado`): nos outros itens, Soltar antes deste, Soltar depois deste, Juntar com este numa pasta nova (ou Pôr dentro desta pasta), Abrir a pasta para escolher o lugar, Cancelar. Toque duplo num item com algo pego abre essas opções. O título da tela tem Próxima tela, Tela anterior, Soltar no fim e Cancelar; a barra laranja de cima também tem Soltar aqui e Cancelar. Dá para trocar de tela e abrir pastas segurando o item. Voltar cancela.
- Pasta em cima de pasta: os apps passam para a outra. Pasta em cima de app: o app entra na pasta, que fica no lugar dele.
- Depois de mexer, o foco do TalkBack volta para o item (posição nova na descrição: "3 de 12"); mudanças de tela ou de pasta são anunciadas.
- Todos os apps: lista com busca (sem acento), cada app diz onde está e tem Pôr no fim da tela atual, Pegar e escolher o lugar, Pôr em outra tela, Pôr numa pasta, Ir até ele, Informações, Desinstalar.

## Quem enxerga

- Papel de parede do sistema ao fundo (tema Wallpaper), textos com sombra, barras escuras translúcidas.
- Segurar e arrastar (`startDragAndDrop`, só com o TalkBack desligado): soltar no meio de um item junta (pasta), a 30% da borda fica antes ou depois; parado 0,65 s sobre Tela anterior / Próxima tela troca de tela; dentro da pasta, parado sobre Fechar a pasta leva para a tela. Soltar fora de item cancela; na área vazia, vai para o fim.
- Deslizar para os lados troca de tela (`Raiz.onInterceptTouchEvent`; com TalkBack, o deslizar de dois dedos chega como toque).

## Visual

- Relógio grande e data (`TextClock`, o leitor lê a hora), título da tela com pontos (● ○ ○, escondidos do leitor), ícones num cartão de vidro (fundo translúcido arredondado), doca de baixo em pílula com desenho e nome curto (◀ Anterior, ▦ Apps, ✦ IA, ⚙ Opções, Próxima ▶; o leitor ouve o nome completo pelo `contentDescription`), botões com contorno amarelo no foco, troca de tela com deslize e esmaecer de 180 ms, pastas com ícone de vidro claro e 4 miniaturas, aviso visível num balão.

## Leitores de tela

- TalkBack e Jieshuo (解说): `leitorLigado()` = exploração por toque ligada ou qualquer serviço de acessibilidade com retorno falado. Com leitor, segurar abre o menu de ações (tudo o que as ações fazem também está nesse menu, para leitores que mostram menos as ações próprias); sem leitor, segurar arrasta.

## IA (Gemini, chave da pessoa)

- `IA.java`: `generateContent` como no Linear Video; chave e modelo nas preferências "ia" (nunca no repositório). Modelos: gemini-4-hydrogen (padrão), gemini-3.5-flash-lite, gemini-3.8-flash.
- Botão IA da doca: descrever foto da galeria, tirar foto e descrever (câmera grava em `cache/foto.jpg` pelo provedor `Arquivos`, sem AndroidX), ler o texto de uma foto, perguntar escrevendo ou falando (`RecognizerIntent` pt-BR), abrir o assistente do celular (`ACTION_VOICE_COMMAND`/`ACTION_ASSIST`), abrir o Google Lens, papel de parede (escolher foto, pôr na tela inicial ou também na de bloqueio por `WallpaperManager.setStream`, e a IA descreve; a descrição fica guardada em "ajustes"/papelDesc), chave e modelo.
- `Respostas.java`: janela "Pensando…", depois o texto (selecionável, o foco do leitor vai para ele), Copiar, Perguntar mais (mesma imagem, com a conversa) e Fechar.
- `DescreverActivity` (tema transparente): Compartilhar uma imagem → "Descrever com o Lançador"; um texto → "Explicar com o Lançador".
- Descrever a tela de qualquer app (o "circular para pesquisar" falado): bloco `BlocoDescrever` nos ajustes rápidos (Android 13+: "Pôr o bloco agora" pede ao sistema com `requestAddTileService`). Abre `DescreverActivity` (transparente), que pede a captura (`MediaProjection`; no Android 14+ com `createConfigForDefaultDisplay`, tela inteira), e `CapturaServico` (primeiro plano, tipo mediaProjection) tira uma foto a meia resolução 0,9 s depois e para. A foto vai para a IA.
- O HyperAI da Xiaomi e o Circular para pesquisar do Google não têm API para outros apps: não há como usar a IA deles. O papel de parede atual só pode ser lido em Android antigo (nas versões novas o sistema não deixa); por isso a descrição vem do papel escolhido pelo próprio lançador.

- Erro 503 (Gemini sobrecarregado; apareceu na 1.0 com a mesma chave que funciona no Ânima e no Linear): desde a 1.1 `IA.gemini` tenta de novo (3 vezes no modelo escolhido, esperando 1,5 e 4 s) e depois os outros modelos da lista (2 vezes cada). 429 e 404 pulam direto para o próximo modelo. A mensagem final diz que é do lado da Google, não da chave.

## Novidades da 1.3.1

- Configuração restrita (Android 13+, app de fora da loja): o Acesso a notificações fica cinza até App info → ⋮ → Permitir configurações restritas. Em `ChegouActivity` há um botão para as informações do app (sem passo a passo: a pessoa achou sozinha e pediu para tirar) e, com Shizuku, `liberarPeloShizuku` (`appops set <pkg> ACCESS_RESTRICTED_SETTINGS allow` + `cmd notification allow_listener <pkg>/br.lancador.app.Avisos`). `CentralActivity.darPermissoes` roda os mesmos dois comandos.

## Novidades da 1.3

Pedido: Groq como IA paga, gerenciador de arquivos com conexão ao computador, central de controle sem root (Shizuku), seção de aparência; mais as sugestões aceitas (contadores de notificação, atalhos dos apps, cópia de segurança, widgets de texto, busca). A pessoa não tem root e usa o Groq.

- **IA, Groq**: `IA.java` tem `provedor` ("gemini" ou "groq"), `chave_groq`, `modelo_groq` (texto, padrão `openai/gpt-oss-120b`) e `modelo_groq_visao` (padrão `meta-llama/llama-4-scout-17b-16e-instruct`). `IA.perguntar` escolhe o serviço; o Groq usa `chat/completions` no formato da OpenAI (imagem como `image_url` com data URL), tenta de novo e passa por outros modelos. "Escolher o modelo" lista os modelos da chave (`/models`). Colar uma chave `gsk_` troca sozinho para o Groq (e `AIza` para o Gemini). Chaves só nas preferências "ia", nunca no repositório nem na cópia de segurança.
- **Transcrever áudio**: `IA.transcrever` usa o Whisper do Groq (`whisper-large-v3-turbo`, `language=pt`, até 25 MB, multipart); sem chave do Groq, manda o áudio ao Gemini (`inline_data`, até 15 MB). Entradas: compartilhar um áudio → "Transcrever com o Lançador" (`DescreverActivity`, filtro `audio/*`), IA → Transcrever um áudio, e Arquivos → ação Transcrever. A resposta abre em `Respostas.mostrarTexto`, com Perguntar mais (resumir, por exemplo).
- **Telas novas** herdam `TelaBase`: título como cabeçalho, lista que rola, barra embaixo; cada linha é um botão com as ações no TalkBack (deslizar para cima ou para baixo) e no menu de segurar.
- **Central de controle** (`CentralActivity`, bloco `BlocoCentral` nos ajustes rápidos, botão ◎ Central no alto e em Opções): cada linha diz nome e estado ("Wi-Fi, ligado, rede Casa") e só troca o texto quando muda (o foco do leitor não pula). Direto: lanterna (`CameraManager.setTorchMode`), volumes (mídia, toque, notificação, alarme, chamada, leitor de tela), modo do toque, bateria, painéis (`Settings.Panel`). Com permissão: brilho, girar a tela e tempo da tela (`WRITE_SETTINGS`), Não perturbe (acesso à política). Pelo Shizuku (`Privilegio.java`): `svc wifi|data|nfc enable/disable`, `cmd connectivity airplane-mode`, `cmd bluetooth_manager` (Android 13+, senão `svc bluetooth`), `cmd location set-location-enabled`, `settings put global low_power`, `input keyevent 223` (bloquear), `svc power reboot|shutdown` (com confirmação); nome da rede por `cmd wifi status`. A linha do Shizuku ensina a instalar, iniciar (Depuração por Wi-Fi) e permitir, e dá ao Lançador as permissões de brilho e Não perturbe (`appops set … WRITE_SETTINGS allow`, `cmd notification allow_dnd`). `Shizuku.newProcess` é privado na API 13: chamado por reflexão. Biblioteca `dev.rikka.shizuku:api` e `provider` 13.1.5 (Maven Central); o provedor `rikka.shizuku.ShizukuProvider` está no manifesto; `android.useAndroidX=true` porque o provider puxa `androidx.annotation`.
- **O que chegou e contadores** (`Avisos`, NotificationListenerService; `ChegouActivity`): a pessoa dá o Acesso a notificações uma vez. Conta por pacote as notificações dispensáveis, sem o resumo de grupo (conversas contam as mensagens de `EXTRA_MESSAGES`). Ícones ganham bolinha vermelha com o número (Aparência pode esconder) e o leitor fala "WhatsApp, 3 notificações novas"; a atualização só troca descrição e ícone das vistas, sem redesenhar. O que chegou: lista da mais nova para a mais velha, com Abrir (`PendingIntent.send` com permissão de abrir atividade no Android 14+), Responder (`RemoteInput`, como no WhatsApp), as ações do próprio app, Ler tudo, Copiar, Dispensar; Dispensar todas. Com a lista aberta, notificação nova só é avisada (botão Atualizar), para o foco não pular. Ação "Ver as notificações do app" nos ícones abre filtrado (`pacote`).
- **Arquivos** (`ArquivosActivity`): Acesso a todos os arquivos (Android 11+) ou permissões antigas. Lugares: Downloads, WhatsApp (`Android/media/com.whatsapp/WhatsApp/Media` ou o antigo `WhatsApp/Media`), Fotos da câmera, Imagens, Documentos, Músicas, Gravações, Vídeos, tudo. Linha falada: nome, tipo, tamanho, data. Ações: abrir, compartilhar (provedor `Compartilhar`, só leitura, permissão por arquivo), descrever ou ler a imagem com a IA, transcrever áudio e vídeo, copiar, recortar, renomear, apagar (com confirmação), detalhes; Colar ou Mover aqui na barra; nome repetido vira "nome (2).ext". Voltar sobe uma pasta.
- **Conectar ao computador** (`ServidorArquivos`, serviço em primeiro plano tipo dataSync): site HTTP simples no Wi-Fi (porta 8080, ou 8081, 8090, 8888), código de 6 números falado e mostrado (5 erros = espera de 30 s), cookie com ficha aleatória. Páginas para o NVDA: caminho (nav), h1 da pasta, seções com h2 (Mandar arquivos, Pastas, Arquivos em tabela com cabeçalhos, Mais), região de estado que fala o andamento do envio. Faz: navegar, baixar arquivo, baixar pasta em .zip, abrir no navegador (com `Content-Security-Policy: sandbox`), mandar vários arquivos (um PUT por arquivo, gravado em `.nome.enviando` e renomeado no fim), criar pasta, apagar arquivo. Nunca sai da memória interna (caminho canônico; tentativa responde 403). Android 15 limita o tipo dataSync a 6 horas (`onTimeout` para). Testado aqui no Java do computador com curl e Chromium (entrar, código errado, listar, mandar 2 arquivos pelo botão, nomes com acento, zip, apagar, travessia).
- **Procurar** (`BuscaActivity`, botão ⌕ no alto e em Opções): grupos com título (Lançador, Apps, Contatos, Ajustes, Arquivos). Contatos pedem permissão na hora (ações Ligar, SMS, WhatsApp por wa.me); arquivos pelo `MediaStore.Files` (com Acesso a todos os arquivos acha tudo); ajustes do Android por uma lista de telas com nomes em português.
- **Atalhos dos apps** (`Apps.atalhos`, `LauncherApps.getShortcuts`, guardados 1 minuto): só com o Lançador como tela inicial. Os 4 primeiros viram ações do TalkBack ("Atalho: Nova conversa") nos ícones e na doca; mais de 4: "Todos os atalhos do app".
- **Aparência** (Opções, preferências "visual", `Visual.java`): papel da tela inicial (o menu antigo) e de bloqueio (`FLAG_LOCK`), modo escuro (atalho: escurecer bastante + cartão forte + doca escura), escurecer o papel, fundo do cartão, tamanho, formato e pacote de ícones (apps com `org.adw.launcher.THEMES`, `com.novalauncher.THEME` e outros; lê o `appfilter.xml` do pacote), colunas, nomes, tamanho das letras, relógio grande, pequeno ou escondido, estilo e cor da doca, cor do contorno de foco, animações (nenhuma, pulinho, aparecer devagar, deslizar) e velocidade, número nas notificações, barra de atalhos. Colunas, tamanho, nomes, formato e papel saíram da lista principal de Opções e ficaram aqui.
- **Widgets** (Opções, Widgets; preferências "widgets"): textos embaixo da data, lidos pelo leitor e com toque: bateria (atualiza sozinha), tempo pelo Open-Meteo sem chave (localização aproximada ou cidade digitada; guardado 30 min; toque abre a previsão de 3 dias), agenda (`CalendarContract.Instances`, hoje e amanhã, até 3). Permissões pedidas só ao ligar.
- **Cópia de segurança** (Opções, `Copia.java`): guarda `telas.json` e as preferências "ajustes", "visual", "widgets" e "ia" (sem as chaves) num .json escolhido pela pessoa (`ACTION_CREATE_DOCUMENT`); restaurar (`OPEN_DOCUMENT`) mostra quantas telas e a data, troca tudo e recria a tela.
- **Bateria** (pedido depois da primeira versão da 1.3, pensando no Poco X7 Pro, Moto G84 e Android 15+): ao voltar à tela inicial só troca números e descrições (`atualizarContagens`); recarregar apps e redesenhar tudo só quando um app é instalado ou removido (o `LauncherApps` avisa) ou a cada 6 horas (ponto de "novo"). Cache de ícones limitado a 600. Conectar ao computador desliga sozinho depois de 20 minutos sem pedidos (e avisa por notificação); durante baixar, ver, zip e enviar segura `PARTIAL_WAKE_LOCK` (até 1 hora) e `WifiLock` de alto desempenho, soltos no fim. Opções, "Bateria: deixar o Lançador sem restrições" (`ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`, ou a tela do app; no HyperOS fala de Início automático). Como usar explica os ajustes do HyperOS e da Motorola, para o Lançador e o Shizuku.
- Versão 1.3 (versionCode 4). Conferido aqui: compila contra o android-all 15 com as bibliotecas do Shizuku (sem o R gerado, que o Gradle cria).

## Atualização automática

- `Atualizar.java` igual ao do Linear Video 2.7 (json `downloads/lancador.json`, `apk`/`proximo` mudáveis por `lancador/atualizacao.json`, sha256, assinatura, `PackageInstaller` sem pergunta depois da primeira vez no Android 12+), com respostas para a tela nativa (`Atualizar.Ouvinte`).
- Opções, Atualizações: sozinho (padrão: procura a cada 20 h ao voltar ao lançador, baixa no Wi-Fi e instala 15 s depois com o lançador parado na tela, sem nada pego nem pasta, lista ou janela aberta), só avisar, não procurar. Quando precisa de um toque, aparece no começo da tela "Atualizar o Lançador para a versão X". Depois de atualizar, o Android abre o lançador de novo (é a tela inicial) e ele fala as novidades (`novidades.txt`).

## Poco X7 Pro / Android 15

- targetSdk 35: no Android 15 o app desenha até as bordas; a raiz recebe barras + recorte da câmera + teclado como espaço interno (só `SDK_INT >= 35`).
- Para virar a tela inicial: Opções, "Tornar este o lançador do celular" (`Settings.ACTION_HOME_SETTINGS`). No HyperOS: Configurações, Apps, Apps padrão, Tela inicial (o nome pode variar).
- O HyperOS às vezes limita gestos de navegação em tela cheia com lançadores de terceiros (animação de voltar ao início, recentes). Conferir no aparelho.

## Não testado em aparelho

- Tudo. Só foi conferido que o Java compila contra o android.jar (a rede da sessão não deixou baixar o Android SDK para gerar o APK aqui).
- IA: Descrever a tela (permissão de captura com TalkBack e Jieshuo, tempo de 0,9 s, se a janela transparente atrapalha), câmera gravando no provedor próprio, papel de parede no HyperOS, Google Lens pelo endereço googleapp://lens, assistente no Poco.
- 1.3: Shizuku no Poco (comandos `svc` e `cmd` no HyperOS, permissão do Lançador), lanterna, brilho, Não perturbe, contadores com o WhatsApp, Responder pelo O que chegou, atalhos dos apps, pacote de ícones, papel de bloqueio no HyperOS, servidor no Wi-Fi do Poco (o HyperOS pode pausar o serviço; conferir), tempo pela localização, agenda, transcrição de áudio do WhatsApp (.opus) pelo Groq.
- Conferir: ações aparecendo no TalkBack (deslizar para cima e para baixo), foco voltando ao item depois de mover, anúncios, arrastar com o TalkBack desligado, deslizar de dois dedos para trocar de tela, Desinstalar no HyperOS, lançador padrão no HyperOS.

## Publicar

- Fluxo `lancador-apk.yml` (item `lancador-apk`), assinatura fixa pelo segredo `VOZ_FRASE` (script com o sal próprio `lancador-assinatura-1`). Impressão digital SHA-256 do certificado, fixada no passo "Pôr o APK em downloads/" desde a 1.0: `bdf2ecfe43b1f669d40ef5b61f6dfbc5f40ce91481196383f2042a447012f3ba`.
- APK em `downloads/lancador.apk` e `downloads/lancador.json` (versão, tamanho, sha256, novidades de `novidades.txt`).

## Ideias para depois

- Perfil de trabalho, ações padrão de arrastar do Android 14 (`ACTION_DRAG_START`/`DROP`), ponto de acesso pelo Shizuku, gravar a resposta da IA em áudio, busca dentro de pastas no site do computador.
