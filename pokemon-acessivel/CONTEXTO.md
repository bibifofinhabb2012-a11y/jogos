# Pokémon Acessível

Pokemon Access (scripts Lua para VBA-ReRecording + NVDA, de terceiros, sem licença no pacote) rodando no Android com TalkBack. Só para uso de quem desenvolve: não distribuir.

Tecnologia: mGBA 0.10.5 + LuaJIT + Java, só arm64. `nativo/ponte.c` imita a API do VBA (memória, ganchos de execução e escrita), `nativo/vba.lua` troca Tolk, áudio e teclado sem mudar os scripts. `nativo/teste.c` roda tudo no computador.

Montagem: `bash pokemon-acessivel/montar.sh pacote.rar pasta-de-trabalho` (APK em `build/`, entregue em mão). O pacote (.rar) vem anexado na conversa. Scripts e jogos NUNCA entram no git (repositório público).

## Estado Atual
- Depois da 0.6, sem montar APK: Mais opções, Base de dados do jogo (o Shift+0 do PC) para ROM traduzida ou não reconhecida. Escolha por ROM, vai em `dados/base.txt`, aplicada em `nativo/vba.lua`. No computador (Cristal): trocar a base muda a leitura e uma ROM com código alterado passa a carregar. Nenhuma ROM traduzida testada.
- Voz própria (TalkBack desligado) implementada inteira, joystick desligado por padrão: `VOZ_PROPRIA.md`. Java compila; gestos testados em Java puro; lista de itens do menu testada no Cristal no computador. Entregue na 0.7 (APK em mão, mesma assinatura da 0.6). Nada testado em aparelho.
- 0.1: no computador, os quatro jogos do pacote (Cristal, Amarelo, Fire Red, Esmeralda, todos em espanhol) falam diálogos, menus, mapa, objetos, caminho e sons; salvar e voltar ponto funciona. App montado, nada testado em aparelho.

- 0.2: o 0.1 fechava ao abrir jogo no Poco (buffer do AudioTrack não era múltiplo de 4). Corrigido; app agora guarda o motivo e oferece copiar o relatório. Parte nativa conferida em ARM64 no qemu.

- 0.3: andar sozinho até o item (lógica em `vba.lua`), modo de gestos (`Gestos.java`), casas por toque, ações do TalkBack, vida na batalha, vibração, pausar e acelerar, voz do app, pontos com nome, mapear controle, ajuda, aparência. No computador: andar e renomear testados; batalha não. Interface não testada em aparelho.

- 0.4: falas do leitor todas em português nos quatro jogos (`nativo/mensagens-pt.lua`), botão "Sair dos gestos". No computador conferido; não testado em aparelho.

- 0.5: modo de gestos funciona com o TalkBack ligado (teste): um dedo devagar (hover) anda, dois toques A, segurando Start, dois dedos arrastados são o leitor, resto no menu de ações; fala o gesto detectado e copia relatório. Só compilado, não testado em aparelho.
- 0.6: modo de gestos removido. Tela por momentos (`Painel.java`; estado, destinos e rotas em `vba.lua`): destinos do mapa com favoritos, conversa, menu, batalha, ida a mapa já visitado, imagem em escala inteira, adicionar outro jogo de GB (sem narração). No computador: destinos nos 4 jogos, menu no Cristal e Amarelo, ida e volta entre mapas no Cristal. Sem teste: batalha e interface no aparelho.

## Próximo Passo
Antes de montar outro APK: pedir o anexo `chave-pokemon.keystore` (assinou da 0.6 em diante, fica fora do git) e copiar para `~/.android/debug.keystore`; sem ele a atualização não instala por cima.

Testar a 0.7 no Poco: abrir com o TalkBack desligado, escolher o jogo, arrastar/deslizar/tocar nas listas, três dedos abre Mais opções, andar arrastando, explorar, batalha, escolher a voz.

Faltou:
- Menu do jogo (equipe, mochila, salvar) e golpes por nome em lista: ler a memória de cada jogo.
- Menu do Advance detectado sozinho (hoje é o botão "Abrir menu").
- "Ir até lá" em escada lateral do Fire Red diz "Cheguei" sem subir.
- Resumo falado com a equipe.
- Nome digitado pelo teclado do celular.
- Diálogos em pt-br (o pacote só tem dados pt-br do Cristal).
- Zelda Ocarina of Time: virou projeto à parte, plano em `zelda-acessivel/CONTEXTO.md`.
