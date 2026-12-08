# Lançador Acessível: anotações

Lançador (tela inicial) para Android feito para quem usa TalkBack: telas com apps e pastas, tudo organizável só com as ações do leitor de tela. Pedido: mover, soltar, reorganizar, criar pastas e pôr itens nelas, várias telas, pegar um item de um lugar e pôr em outro com ações do TalkBack. Testar no Poco X7 Pro (HyperOS, Android 15).

## Como funciona

- Java puro do Android, sem bibliotecas e sem XML de tela (tudo montado em código): `MainActivity` (telas, pastas, Todos os apps, ações), `Dados` (o que fica guardado), `Apps` (apps instalados pelo `LauncherApps`, com aviso de instalar e remover).
- Nativo e não WebView de propósito: as ações próprias do TalkBack (`AccessibilityNodeInfo.AccessibilityAction`) só existem em views nativas. No TalkBack, aparecem ao deslizar para cima ou para baixo (ações) ou no menu de ações; tocar duas vezes e segurar (`ACTION_LONG_CLICK`) abre a lista em diálogo.
- Guardado em `files/telas.json`: `{colunas, tamanho, novosNaTela, mostrarNomes, telas: [{nome, itens: [{tipo: app, comp} | {tipo: pasta, nome, apps: [...]}]}], conhecidos}`. `comp` = componente `pacote/atividade`. Pasta não entra em pasta. Cada mudança guarda antes uma cópia para "Desfazer a última mudança" (até 30, só na memória).
- Primeira vez: todos os apps em ordem, 24 por tela. Depois, app instalado vai para o fim da última tela (opção) e app removido some de todo lugar (pasta vazia some). `conhecidos` é a lista de apps já vistos; só se limpa com a lista de apps carregada.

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

## Poco X7 Pro / Android 15

- targetSdk 35: no Android 15 o app desenha até as bordas; a raiz recebe barras + recorte da câmera + teclado como espaço interno (só `SDK_INT >= 35`).
- Para virar a tela inicial: Opções, "Tornar este o lançador do celular" (`Settings.ACTION_HOME_SETTINGS`). No HyperOS: Configurações, Apps, Apps padrão, Tela inicial (o nome pode variar).
- O HyperOS às vezes limita gestos de navegação em tela cheia com lançadores de terceiros (animação de voltar ao início, recentes). Conferir no aparelho.

## Não testado em aparelho

- Tudo. Só foi conferido que o Java compila contra o android.jar (a rede da sessão não deixou baixar o Android SDK para gerar o APK aqui).
- Conferir: ações aparecendo no TalkBack (deslizar para cima e para baixo), foco voltando ao item depois de mover, anúncios, arrastar com o TalkBack desligado, deslizar de dois dedos para trocar de tela, Desinstalar no HyperOS, lançador padrão no HyperOS.

## Publicar

- Fluxo `lancador-apk.yml` (item `lancador-apk`), assinatura fixa pelo segredo `VOZ_FRASE` (script com o sal próprio `lancador-assinatura-1`). App novo: o fluxo aceita qualquer chave fixa na primeira vez; depois, fixar a impressão digital de `chave.txt` no passo "Pôr o APK em downloads/", como nos outros apps.
- APK em `downloads/lancador.apk` e `downloads/lancador.json` (versão, tamanho, sha256, novidades de `novidades.txt`).

## Ideias para depois

- Atualização automática (como no Linear Video), doca fixa embaixo, widgets, perfil de trabalho, ações padrão de arrastar do Android 14 (`ACTION_DRAG_START`/`DROP`), cópia de segurança das telas, atalhos dos apps (`LauncherApps.getShortcuts`).
