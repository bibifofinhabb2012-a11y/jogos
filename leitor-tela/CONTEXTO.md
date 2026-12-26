# Leitor de tela (ainda sem app nosso)

## Estado Atual (26/12/2026)
- Base escolhida para testar: TalkBack aberto (github.com/google/talkback, Apache 2.0, commit 229212f). Compila: APK de depuração, pacote com.android.talkback, arm. Não testado em celular.
- Jieshuo Max 20260417 (fechado e pago): só referência de ideias. Nada dele (código, som, modelo) entra no repositório.

## Próximo Passo
- Testar o APK no Poco: fala, foco, teclado braille. Deixar antes o atalho dos dois volumes apontando para o TalkBack do Google.
- Depois, decidir se vira app nosso (fork) e qual ideia entra primeiro.

## Como repetir a compilação
- Clonar o repositório, ter o SDK Android e rodar `gradle -I espelho.gradle assemblePhoneDebug` (o NDK 21.4 baixa sozinho).
- O espelho.gradle faz duas coisas: troca o Maven Central por maven-central.storage-download.googleapis.com/maven2 (o original deu erro 429) e força jvmTarget 17 nas tarefas Kotlin (o Java da máquina é 21).

## Como repetir a leitura do Jieshuo
- jadx 1.5.1 no APK. O serviço principal é com/nirenr/talkman/TalkManAccessibilityService.java (28 mil linhas, nomes embaralhados). Parte dos scripts Lua vem codificada.

## Ideias do Jieshuo
- Gestos e perfil por app; OCR offline para botão sem nome; apelido salvo por botão.
- Tela virtual e grade para app que o foco não alcança.
- Leitura automática de chat e legendas; caixa de notificações; "onde estou"; cortina de tela; modo jogo.
- Temas de som, backup de tudo, extensões em Lua.

## Ideias nossas
- Saída de emergência pelos volumes (antes de tudo).
- Histórico da fala; relatório "não leu isso"; tutorial de gestos; voz Dosvox.
- Treino de braille; atalhos em braille; perfis por momento; modo rua; descrever imagem com IA sob pedido; copiar código de verificação; voltar ao foco anterior; texto do PC para o celular; sugerir troca de gesto que falha.

## Referências guardadas
- elliphas/apps (privado), branch claude/friendly-tesla-cr3340, pasta referencias/leitor-tela/: fonte do TalkBack, código do Jieshuo e o espelho.gradle. O LEIAME de lá explica como abrir.
