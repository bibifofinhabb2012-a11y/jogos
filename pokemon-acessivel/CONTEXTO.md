# Pokémon Acessível

Pokemon Access (scripts Lua para VBA-ReRecording + NVDA, de terceiros, sem licença no pacote) rodando no Android com TalkBack. Só para uso de quem desenvolve: não distribuir.

Tecnologia: mGBA 0.10.5 + LuaJIT + Java, só arm64. `nativo/ponte.c` imita a API do VBA (memória, ganchos de execução e escrita), `nativo/vba.lua` troca Tolk, áudio e teclado sem mudar os scripts. `nativo/teste.c` roda tudo no computador.

Montagem: `bash pokemon-acessivel/montar.sh pacote.rar pasta-de-trabalho` (APK em `build/`, entregue em mão). O pacote (.rar) vem anexado na conversa. Scripts e jogos NUNCA entram no git (repositório público).

## Estado Atual
- 0.1: no computador, os quatro jogos do pacote (Cristal, Amarelo, Fire Red, Esmeralda, todos em espanhol) falam diálogos, menus, mapa, objetos, caminho e sons; salvar e voltar ponto funciona. App montado, nada testado em aparelho.

- 0.2: o 0.1 fechava ao abrir jogo no Poco (buffer do AudioTrack não era múltiplo de 4). Corrigido; app agora guarda o motivo e oferece copiar o relatório. Parte nativa conferida em ARM64 no qemu.

- 0.3: andar sozinho até o item (lógica em `vba.lua`), modo de gestos (`Gestos.java`), casas por toque, ações do TalkBack, vida na batalha, vibração, pausar e acelerar, voz do app, pontos com nome, mapear controle, ajuda, aparência. No computador: andar e renomear testados; batalha não. Interface não testada em aparelho.

- 0.4: falas do leitor todas em português nos quatro jogos (`nativo/mensagens-pt.lua`), botão "Sair dos gestos". No computador conferido; não testado em aparelho.

- 0.5: modo de gestos funciona com o TalkBack ligado (teste): um dedo devagar (hover) anda, dois toques A, segurando Start, dois dedos arrastados são o leitor, resto no menu de ações; fala o gesto detectado e copia relatório. Só compilado, não testado em aparelho.

## Próximo Passo
- Receber o relatório dos gestos do Poco e ajustar.
- Ideias pendentes: escrever nome pelo teclado do celular, controle num elemento só, tela grande, importar ROM e textos sem recompilar (tradução de diálogos: só o Cristal tem dados pt-br).
