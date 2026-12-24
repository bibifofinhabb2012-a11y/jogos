# Pokémon com voz própria (TalkBack desligado)

Implementado, sem APK montado e sem teste em aparelho. Código: `TelaSonora.java` (tela e listas), `Gestos.java` (teste em `teste/GestosTeste.java`), `ModoVoz.java` (gestos no jogo), `Sons.java`, `Fala.java`.

Diferenças do plano: com três dedos (ou o voltar do Android) abre Mais opções; dois toques com dois dedos vai ao destino ou para; dois dedos para baixo lista destinos no mapa e os itens do menu nos outros momentos. A lista de itens (equipe, mochila) vem do texto na tela e só existe nos jogos de Game Boy; no Advance vale o deslizar. Sem TalkBack não há como digitar: ponto salvo ganha número e renomear fica desligado.

## Como fica
- Com o TalkBack desligado, todos os toques chegam ao app: não há conflito de gestos.
- O app não pode desligar o TalkBack. A pessoa usa o atalho do Android (segurar os dois botões de volume por 3 segundos, depois de ativar uma vez nos ajustes). Se o app abrir com o TalkBack ligado, ele explica isso.
- O modo atual, com TalkBack, continua existindo.

## Etapas
1. Voz: escolher qualquer motor e voz do Android (Kendra inclusive), velocidade e tom.
2. Gestos e sons: arrastar o dedo por uma lista fala cada item com um clique sonoro (altura e lado do som mostram a posição); som de selecionar, de voltar, de abrir menu e de fim de lista. Dois toques escolhe, dois dedos volta.
3. Menus do app (Mais opções, ajustes) feitos nesse formato, com a voz própria.
4. Menus do jogo, parte simples: deslizar aperta o direcional e o leitor fala o item sob o cursor. Vale em todos os menus dos quatro jogos.
5. Menus do jogo em lista: ler da memória equipe, mochila e golpes; tocar no nome faz o app apertar os botões até lá. Começar pelo Cristal.
6. Andar: arrastar e segurar anda; destinos viram a mesma lista sonora.

## Cuidados
- Gestos de voltar e início do Android nas bordas continuam do sistema: tela cheia e folga nas laterais.
- Fora do app (adicionar jogo, ligação) a pessoa precisa do TalkBack de volta.

## Decidido: navegar como no TalkBack, os três jeitos ao mesmo tempo
- Arrastar o dedo: fala o que está embaixo dele.
- Tocar direto num lugar lembrado: seleciona e fala aquele item.
- Deslizar para os lados: item anterior ou próximo.
- Dois toques em qualquer ponto ativa o item selecionado.
- Os itens ficam sempre no mesmo lugar, para a memória valer.

## Gestos no jogo (proposta, a confirmar)
Iguais em toda tela: dois toques é A; toque com dois dedos é B; deslizar dois dedos para cima é Start; segurar dois dedos repete a última fala.

- Mapa: arrastar e segurar anda, soltar para. Peteleco curto dá um passo ou só vira. Um toque diz onde estou. Dois dedos para baixo abre a lista de destinos; dois dedos para os lados, destino anterior e próximo.
- Explorar (quebra-cabeça): segurar um dedo parado entra. Cada deslizada move o cursor do leitor uma casa (teclas D, G, R, V) e fala o que há nela; dois toques traça o caminho até o cursor (F com shift); dois dedos volta ao personagem (F).
- Conversa: dois toques avança; deslizar move a escolha.
- Menu: deslizar é o direcional e ele fala o item.
- Batalha: quatro cantos fixos, Lutar, Mochila, Pokémon, Fugir; golpes nos mesmos cantos. Tocar fala, dois toques escolhe. Dois dedos para a esquerda, vida do inimigo; para a direita, a minha.

Evitar gestos de três dedos (o HyperOS usa para captura de tela). Os scripts já têm som de pedra e caminho usando golpes de campo (P com shift); no PC, quem testa confirma que quebra-cabeças funcionam bem (chegou à Liga no Fire Red).
