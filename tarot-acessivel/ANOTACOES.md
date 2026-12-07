# Ânima: anotações

Tarot virtual para quem atende com leitor de tela (TalkBack). Pedido: só as imagens das cartas com os nomes, sem significado nem palavra-chave; tiragens organizadas para virar uma imagem reta e alinhada que se manda ao cliente (as fotos de cartas físicas saíam tortas); baralhos próprios fotografados com ajuda de quem enxerga; embaralhar sacudindo o celular, com botão para parar e travar.

## Onde está cada coisa

- `web/index.html` (telas e estilo), `web/app.js` (toda a lógica), `web/dados.js` (nomes das cartas, modelos de baralho, desenho das tiragens). O app lê `web/` direto como assets, servido em https://tarot.local/.
- `web/rws/`: Rider-Waite-Smith (1909, Pamela Colman Smith, domínio público; ela morreu em 1951). Escaneamentos 350x600 do repositório metabismuth/tarot-json (MIT), vindos de data.totl.net. Atenção: são da edição U.S. Games de 1971 (há um "© 1971 U.S. Games" minúsculo no canto; as cores são dessa edição). Se ela quiser a versão sem dúvida de direito autoral, trocar pelos escaneamentos "Roses & Lilies" de 1909 do Wikimedia Commons (o Wikimedia devolveu 429 para esta máquina; dá para baixar pelo GitHub Actions). Os arquivos: m00–m21 maiores, w Paus, c Copas, s Espadas, p Ouros, 01–14 (11 Valete, 12 Cavaleiro, 13 Rainha, 14 Rei).
- `web/lenormand/` (versão 1.1): Petit Lenormand francês do fim do século XIX, BnF Gallica btv1b10529584r, pelo Wikimedia Commons (domínio público). l01–l36 na ordem tradicional (1 Cavalier … 36 Croix); frentes = imagens ímpares do escaneamento (01, 03 … 71), 516x760. Tem nome, número e um texto de significado em francês impressos na carta. Nomes em português = `CIGANO_36` (Monsieur = O Cigano, Dame = A Cigana).
- `web/lenormand-limpo/` (versão 1.2): o mesmo Lenormand com o texto de significado apagado e o número reescrito (Liberation Serif Bold), feito por `ferramentas/limpar_lenormand.py` a partir dos escaneamentos de 900 px (branch `imagens-candidatas`). Como apaga: acha a linha direita do quadro de naipe (coluna mais escura entre 42% e 62% da largura), a moldura direita e a de cima; o bloco de texto são as faixas de linhas com tinta seguidas (buraco < 3% da altura); apaga os pedaços pequenos de tinta escura e sem cor (as linhas longas da moldura ficam) e, numa segunda passada, marcas de lápis da biblioteca (mais claras, finas e altas); preenche com o papel em volta (convolução normalizada, sigma 14) e um pouco de grão. Conferido carta por carta; na 34 ficou um risco quase invisível junto da linha. O nome em francês embaixo (CAVALIER etc.) continua. É o padrão (`CFG.semTexto[baralho]`, liga e desliga na tela do baralho); `pastaSemTexto` em `EMBUTIDOS`.
- Baralhos embutidos em `EMBUTIDOS` (dados.js): id, pasta das imagens, proporção. Nomes mudados em `localStorage['tarot.nomesEmbutidos']` ({baralho: {carta: nome}}); a 1.0 usava `tarot.nomesRWS`, lido na primeira vez.
- Imagens do Wikimedia: fluxo `commons-imagens.yml` (o Commons dá 429 nesta máquina). `.github/commons/buscar.py` lista e baixa miniaturas de tudo que achar com o termo (`BUSCA`) na branch `imagens-candidatas`; `baixar.py` baixa em 900 px os baralhos escolhidos. Lá ficou também um Lenormand alemão (Ensslin & Laiblin, Reutlingen, btv1b105433047), sem texto, bonito, mas com cartas fora do padrão (gato, aperto de mãos; sem cruz nem coração).
- Java (`app/src/main/java/br/tarotacessivel/app/`):
  - `MainActivity`: WebView, serve `/meus/ID/CARTA.jpg` de `files/baralhos/`, câmera (`ACTION_IMAGE_CAPTURE` com FileProvider; o app não pede a permissão CAMERA de propósito, porque declarar a permissão obriga a pedir para usar a câmera de outro app), galeria (várias fotos), abrir .zip, recebe .zip por compartilhar/abrir com.
  - `Sacudir`: acelerômetro linear (ou o comum menos a gravidade). Acima do limiar (sensibilidade 1/2/3 = 7/4,5/2,6 m/s²), no máximo a cada 140 ms, chama `window.sacudida(forca)`.
  - `Fotos`: abre com giro do EXIF, guarda `CARTA-orig.jpg` (até 1600 px) e `CARTA.jpg` (até 1100 px). `ajustar` refaz a partir da original: giro, corte em % ou `auto` (cor do fundo = mediana das bordas; carta = maior faixa de linhas/colunas com mais de 35% de pixels diferentes). Fotos da galeria entram na ordem natural do nome do arquivo.
  - `Baralhos`: `baralho.json` ({nome, criado, prox, cartas: [{id, nome, ajuste}]}), as fotos existentes são descobertas listando a pasta. Exporta .zip (sem as originais) para compartilhar ou para Download; importa com novo id.
  - `Ponte`: `window.Android`. Imagem da tiragem chega em base64 JPEG: `mandarImagem` (compartilhar, com a lista das cartas como texto opcional) e `guardarImagem` (Imagens/Ânima).

## Como funciona

- Monte por baralho em `localStorage['tarot.monte.ID']` ({ordem, inv}): a ordem continua entre tiragens, como um baralho de verdade; as cartas da mesa ficam guardadas por cima e voltam assim na tiragem seguinte.
- Cada sacudida: 1 a 3 embaralhadas riffle (modelo Gilbert-Shannon-Reeds: corte binomial, cartas caem de cada monte na proporção do tamanho), meia chance de overhand. Sorteio com `crypto.getRandomValues`. Com invertidas, metade das embaralhadas gira o monte da direita (inverte a orientação dessas cartas). Sons feitos na hora (estalos filtrados, batida grave ao travar, deslize ao tirar), vibração.
- Parar de embaralhar trava: sensor desligado, sacudidas ignoradas. Depois: cortar (25% a 75%), mesa, ou voltar a embaralhar.
- Mesa: próxima carta, pelo número do monte (1 = de cima), todas, extra (linha nova embaixo), devolver a última. Tiragem em andamento em `tarot.leitura`; histórico em `tarot.historico` (até 300), gravado a cada carta.
- Tiragens: posições em "casas" (x, y; uma casa = carta + nome embaixo), `r: 90` carta deitada, `sobre` a carta que ela cruza (o nome vai embaixo da cruzada). Tiragens próprias (grade) em `tarot.minhasTiragens`.
- Imagem: `desenharTiragem` num canvas; carta de largura 240/320/420 px (reduz para caber em ~3000 px), foto inteira dentro do retângulo (sem esticar), invertida girada 180°, título (tiragem, cliente, data), assinatura opcional, 7 cores de fundo.
- Nomes do Rider-Waite-Smith editáveis (`tarot.nomesRWS`).

## Testes aqui

- Página: `python3 -m http.server` em `web/` e Playwright; sem `window.Android` a página usa uma ponte de mentira (baralhos no localStorage, `window.__teste` guarda as imagens mandadas).
- Java: o Maven Central devolveu 429 nesta máquina; dá para checar com `javac` contra `android.jar` e um FileProvider de mentira. O APK sai no Actions.

## Publicar

- Suba `versionCode`/`versionName` em `app/build.gradle` (última: 9, versão 1.8).
- Fluxo `tarot-acessivel-apk.yml` (item `tarot-acessivel-apk`), assinatura fixa pela frase `VOZ_FRASE` (sal próprio: `tarot-acessivel-assinatura-1`). Confira `chave.txt`: certificado SHA-256 `baa835fb06f887fd88ad42227299c8edbd10b84fdaf76d48b3539fa4096951b8` (se vier outro, a frase mudou: não publicar). APK em `downloads/tarot-acessivel.apk`: o próprio fluxo põe lá (só com o certificado de sempre), na branch onde rodou.

## Não testado em aparelho

- Sensibilidade da sacudida (limiares chutados), câmera de vários fabricantes, corte automático em fotos reais, tamanho do base64 passando pela ponte em tiragens grandes (Mesa Real deu ~3,5 MB).

## Pedidos que não dá para atender

- Oráculo Wicca da Editora Pensamento (Lo Scarabeo): baralho moderno, com direito autoral; não entra no app nem no repositório (público). Caminho: fotografar o baralho físico no próprio app.

## Ideias para depois

- Endireitar a foto inclinada (perspectiva) sozinho.
- Verso das cartas e animação de virar; tirar com a carta virada para baixo e revelar uma a uma.
- Posições com nome nas tiragens próprias.

## Versão 1.3 — Fotografar sem ajuda

Para quem não tem quem fotografe. Na tela do baralho próprio, botão "Fotografar sem ajuda" (tela `sozinha`). Também há o modelo "Começar vazio" em `MODELOS.semnomes` (baralho sem cartas; os nomes vão entrando conforme fotografa).

- `Sozinha.java`: CameraX (prévia em superfície invisível + ImageAnalysis 1920x1440). A cada quadro, grade de ~200 px; fundo = mediana da borda; carta = maior componente que difere do fundo (distância YUV > 45); cantos pelos extremos de x+y e x−y. Estados enviados a `window.guiaCarta` a cada 250 ms: nada, longe (área < 0.2), perto (encosta em 3 lados ou área > 0.82), cortada (lados), centro (desvio > 0.13), torta (preenchimento < 0.62), ok. Ok e parado por 900 ms → tira sozinha (estado "foto"), endireita pela perspectiva dos cantos e salva `cache/solo/foto.jpg` (servida em `/solo/foto.jpg`) → `window.soloFoto`. A análise pausa até `soloContinuar`.
- Na página: bipe com pan estéreo para o lado onde mover (cima da imagem = longe de quem segura), bipe agudo rápido quando ok, fala com intervalo mínimo de 1,8 s e repetição a cada 6 s.
- `Gemini.java`: se há chave nos Ajustes (`CFG.chave`, `CFG.modelo`, padrão `gemini-4-hydrogen`), manda a foto e a lista de nomes do baralho; resposta JSON {nome, lista, giro, legivel, problema} → `window.cartaLida`. Sem chave, a pessoa escolhe na lista ou escreve. Botão "Colar a chave copiada" usa `Ponte.colar`.
- Guardar: `Ponte.guardarSolo(baralho, carta, giro)` → `Fotos.guardarSolo` → `fotoPronta` com `info.solo`; a página volta para a câmera.
- A câmera é solta em `onStop` e reaberta em `telaVoltou`.
- Não testado em aparelho até a publicação da 1.3: os limiares de detecção vieram de testes com imagens sintéticas. Precisa de contraste (carta clara em pano escuro liso).

## Versão 1.4 — Método europeu e carrossel de montes

- Tiragens especiais em `TIRAGENS` (dados.js): `europeu` e `montes`. O `pos` delas é montado em `montarTiragem()` a partir dos campos da tela de escolha (`#e-menores`, `#e-montes`). As preferências ficam em `CFG.menores`, `qtdMontes`, `porMonte`, `marca`, `sortearCristais`, `nomeCristal` e `formato`.
- Uma posição pode ter `grupo: 'maior' | 'menor'`. Quem classifica é `grupoDaCarta`: no RWS, pelo id (`m..`); nos baralhos próprios, pelo nome (naipe → menor; nome de arcano maior, aceitando número na frente e os nomes alternativos de `MAIORES_OUTROS_NOMES` → maior). O Lenormand não tem grupo.
- O monte é um só. `tirar(k)` pega a k-ésima carta entre as `elegiveis()` do grupo da vez. `problemaDaTiragem` recusa baralhos sem maiores ou sem menores.
- Montes: posição com `monte: m` (uma linha por monte na imagem comum). `leitura.tiragem.montes` = {n, marca, cristais, titulo, formato '45' | '11', nomeCristal}. Os cristais (`CRISTAIS`) são desenhados em canvas (`desenharCristal`), sem imagem.
- Carrossel: `desenharCapa` (pilhas viradas, com o verso desenhado ou a foto da carta "Verso" do baralho próprio, que fica fora do monte por `ehVerso`) e `desenharMonteAberto`. São imagens de 1080x1350 ou 1080x1080.
- Java (Ponte): `carrosselComecar` / `carrosselParte(b64, nome)` gravam em `cache/carrossel`. `carrosselMandar(texto)` usa ACTION_SEND_MULTIPLE. `carrosselGuardar` grava na galeria da última para a capa, uma por segundo, para a capa ser a mais nova.

## Versão 1.5 — Templo de Afrodite

- `TIRAGENS` ganha `afrodite` (tiragem especial, como europeu e montes). `tiragemAfrodite(t, k, nome1, nome2)` monta o `pos` em H: coluna da esquerda (pessoa 1: pensamento, coração, atração sexual), coluna da direita (pessoa 2: pensamento, coração, desejo), síntese no meio na altura do coração; k = 1 ou 2 cartas por posição (`CFG.porPosicao`, campos `#e-por-posicao`, `#e-pessoa1`, `#e-pessoa2`). Ordem: pessoa 1, pessoa 2, síntese.
- Posição pode ter `papel` (falado na mesa por `papelDaPosicao` e escrito na legenda de texto) e `curto` (linha a mais no rótulo da imagem, só na primeira carta da posição; aparece quando nomes ou números estão ligados).

## Versão 1.6 — Material em PDF para o cliente

- Código em `web/material.js` (carregado depois do `app.js`, usa as funções dele). Telas `materiais`, `material`, `pagina`, `escolher-tiragem` no `index.html`.
- Dados em `localStorage['tarot.materiais']`: `{id, nome, criado, mudado, estilo, paginas}`. Tipos de página: `capa`, `tiragem` (guarda uma cópia da leitura, não depende do histórico), `carta` (baralhoId, id, nome, inv, posição, papel) e `texto`. Sem limite de páginas; texto que não cabe continua em outra folha.
- Cada página é desenhada em canvas (A4 1654x2339, celular 1080x1920, quadrado 1600x1600). A tiragem reaproveita `desenharTiragem` com o CFG trocado por um instante (sem título, data e assinatura; fundo transparente `FUNDOS._pdf`).
- O PDF é escrito à mão em JS (`montarPdf`): uma imagem JPEG por folha e, por cima, o texto invisível (modo 3, Helvetica WinAnsi), para leitor de tela, busca e cópia. Vai ao Java em pedaços base64 (`pdfComecar`, `pdfParte`, `pdfFim('mandar'|'guardar')`, resposta em `window.pdfPronto`). Guardar: Download/Ânima.
- Fontes em `web/fontes/` (woff2 só com letras latinas, licença OFL junto de cada uma), carregadas com FontFace antes de desenhar. Créditos em "Como usar e créditos".
- No texto: `#` vira subtítulo, `- ` vira item com bolinha.

## Versão 1.7 — Marca d'água

- `marcaDagua(ctx, W, H, corTexto, corFundo)` no `app.js`: a assinatura dos Ajustes repetida na diagonal por cima de tudo, letra na cor do texto com contorno na cor do fundo (aparece no fundo e em cima das cartas). `CFG.marca`: `nenhuma`, `discreta` (padrão, 10% de opacidade, espaçada), `forte` (20%, mais junta). Sem assinatura, não desenha nada.
- Entra no fim de `desenharTiragem`, `desenharCapa`, `desenharMonteAberto` e de cada folha do PDF (`material.js`). No PDF, a tiragem é desenhada com assinatura vazia, então não sai marca dobrada. A camada de texto do PDF não leva a marca, para o leitor de tela não repetir o @.

## Versão 1.8 — O app passa a se chamar Ânima

- Pedido dela: o nome do app agora é "Ânima". Mudou o que aparece: nome no Android (`app_name`), título da página, avisos falados, pastas onde guarda (Imagens/Ânima e Download/Ânima; o que já estava em "Tarot Acessível" fica lá) e os dados do PDF.
- Não mudou, de propósito: pacote `br.tarotacessivel.app` e o nome no certificado (mudar qualquer um impede de instalar por cima), a pasta `tarot-acessivel/` no repositório, o fluxo `tarot-acessivel-apk.yml` e o link `downloads/tarot-acessivel.apk`.
- Baralhos exportados antes continuam abrindo (o .zip não leva o nome do app).
