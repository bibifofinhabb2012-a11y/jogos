# Zelda Acessível (Ocarina of Time)

Ship of Harkinian no Android, para jogar com TalkBack. Uso pessoal: ROM própria; ROM e APK NUNCA entram no git (repositório público).

## Estado Atual
- Só plano, nenhum código e nada compilado. Pesquisado em 2026-12-24.
- Base: port https://github.com/JuanFunkin/ShipwrightAndroid (código inteiro, toque, APK arm64), e não emulador. No nosso git entram só as mudanças e um script de montagem.
- O leitor embutido fala diálogos, menus, nome da área e botão de ação, só em eng, fra e ger. No Android o código lido cai no SpeechLogger (mudo). Nada pronto de sons de navegação.
- Decidido: jogar com os dois, controle físico e só toque.

## Próximo Passo
Começar pela etapa 1. Cada etapa sai com um APK para testar.
1. Abrir o jogo: montar o port sem mudanças, escolher a ROM, ouvir o som do título.
2. Voz: sintetizador Android (TextToSpeech via JNI), ligado de fábrica, textos do leitor em português. Escolha da ROM e ajustes em telas nativas, porque o menu do jogo é desenhado (ImGui) e o TalkBack não lê.
3. Comandos: controle físico e toque. Com o TalkBack os botões desenhados não servem; o toque precisa de tela própria (no Pokémon o modo de gestos saiu na 0.6: rever o porquê antes).
4. Sentir o lugar: botão que fala o que está perto (direção e distância) e sons estéreo para parede, porta e beirada.
5. Ir até lá: lista de destinos e o Link anda sozinho; primeiro no plano, depois escada, pulo e cipó.
6. Luta e enigmas: mira travada falando o alvo, mira automática do estilingue, enigmas visuais caso a caso.

Riscos: a etapa 5 é a mais difícil (3D); algum chefe ou templo pode precisar de ajuda própria; diálogos em português dependem de tradução não testada no Android (https://github.com/GeraldoCruzeiro/Shipwright-PTBR, feita para PC).
